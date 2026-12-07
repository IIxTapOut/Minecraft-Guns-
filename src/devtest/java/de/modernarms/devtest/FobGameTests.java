package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.fob.FobPiece;
import de.modernarms.fob.FobPlan;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The forward operating base: its plan and pieces load cleanly. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class FobGameTests {
    /** Every piece of every stage reads with all its block states known, and the core zone and gate are in the plan. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void fobPlanAndPiecesLoad(GameTestHelper h) {
        var server = h.getLevel().getServer();
        FobPlan plan = FobPlan.get(server);
        h.assertTrue(plan.zones.containsKey("core") && plan.zones.containsKey("airfield"), "zones in the plan");
        h.assertTrue(plan.stages.containsKey("found") && !plan.stages.get("found").isEmpty(), "founding stage");
        for (var stage : plan.stages.values()) {
            for (String name : stage) {
                FobPiece p = FobPiece.get(server, name);
                h.assertTrue(p.size() > 0, name + " has blocks");
                h.assertTrue(p.bad == 0, name + " has " + p.bad + " unknown block states");
            }
        }
        // the build menu: every building that can be bought has pieces, real items as cost and known prerequisites
        h.assertTrue(!plan.buildings.isEmpty(), "buildings in the plan");
        for (FobPlan.Building b : plan.buildings) {
            for (String r : b.requires()) h.assertTrue(plan.stages.containsKey(r), b.id() + " needs unknown " + r);
            if (b.planned()) continue;
            h.assertTrue(plan.stages.containsKey(b.id()) && !plan.stages.get(b.id()).isEmpty(), b.id() + " has pieces");
            h.assertTrue(!b.cost().isEmpty(), b.id() + " costs something");
            for (var c : b.cost().entrySet()) {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(c.getKey()));
                h.assertTrue(item != net.minecraft.world.item.Items.AIR && c.getValue() > 0, b.id() + " cost " + c.getKey());
            }
        }
        h.succeed();
    }

    /** The vehicle terminal: light and heavy ground vehicles can be built from their recipe parts, kits from theirs. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void workshopCosts(GameTestHelper h) {
        var level = h.getLevel();
        int light = 0, heavy = 0;
        for (var t : de.modernarms.vehicle.VehicleType.values()) {
            if (!de.modernarms.fob.VehicleWorkshop.buildsHere(t) || !de.modernarms.registry.ModItems.VEHICLES.containsKey(t)) continue;
            var cost = de.modernarms.fob.VehicleWorkshop.costOf(level, de.modernarms.registry.ModItems.VEHICLES.get(t).get());
            if (cost.isEmpty()) continue;
            for (var c : cost) h.assertTrue(c.n() > 0 && c.ingredient().getItems().length > 0, t.id + " cost line");
            if (de.modernarms.fob.VehicleWorkshop.levelFor(t) == 1) light++;
            else heavy++;
        }
        h.assertTrue(light >= 3 && heavy >= 3, "buildable vehicles: " + light + " light, " + heavy + " heavy");
        int kits = 0;
        for (var u : de.modernarms.vehicle.VehicleUpgrade.values())
            if (!de.modernarms.fob.VehicleWorkshop.costOf(level, u.item()).isEmpty()) kits++;
        h.assertTrue(kits > 0, "upgrade kits with a recipe");
        h.succeed();
    }

    /** Every vehicle a terminal builds fits on at least one place of its facility (fully built): rotors, wings and all. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void workshopPlacesFit(GameTestHelper h) {
        var plan = FobPlan.get(h.getLevel().getServer());
        h.assertTrue(plan.facilities.keySet().containsAll(java.util.List.of("motor", "heli", "air")), "facilities in the plan");
        for (var f : plan.facilities.values()) {
            var places = plan.spots.getOrDefault(f.stages().get(f.stages().size() - 1), java.util.List.of());
            h.assertTrue(!places.isEmpty(), f.id() + " has places");
            for (var t : de.modernarms.vehicle.VehicleType.values()) {
                if (!de.modernarms.fob.VehicleWorkshop.builds(f.kind(), t) || de.modernarms.fob.VehicleWorkshop.crated(t)) continue;
                boolean any = false;
                for (int[] s : places) {
                    int sx = s[2] - s[0] + 1, sz = s[3] - s[1] + 1;
                    var spot = new de.modernarms.fob.VehicleWorkshop.Spot(new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1), 0f,
                            s[5] != 0 ? sz : sx, s[5] != 0 ? sx : sz, s[6] / 10.0, s[7], 1);
                    any |= spot.fits(t);
                }
                h.assertTrue(any, t.id + " fits somewhere at " + f.id());
            }
        }
        h.succeed();
    }

    /** Every ground vehicle fits a stall of the vehicle park too. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void vehicleParkFits(GameTestHelper h) {
        var plan = FobPlan.get(h.getLevel().getServer());
        var motor = plan.facilities.get("motor");
        h.assertTrue(motor.extras().contains("vehicle_park_1"), "the park counts for the motor pool");
        var stalls = plan.spots.get("vehicle_park_1");
        h.assertTrue(stalls != null && stalls.size() == 12, "twelve stalls");
        h.assertTrue(motor.contains(10, 40) && motor.contains(26, 12), "the park and its dispatch hut are motor pool ground");
        for (var t : de.modernarms.vehicle.VehicleType.values()) {
            if (!de.modernarms.fob.VehicleWorkshop.builds("ground", t) || de.modernarms.fob.VehicleWorkshop.crated(t)) continue;
            int[] s = stalls.get(0);
            var spot = new de.modernarms.fob.VehicleWorkshop.Spot(new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1), 0f,
                    s[2] - s[0] + 1, s[3] - s[1] + 1, s[6] / 10.0, s[7], 1);
            h.assertTrue(spot.fits(t), t.id + " fits a park stall");
        }
        h.succeed();
    }

    /** A gate of chain-link leaves opens and closes all together, along x and along z; the drop arm goes up and down. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void gatesAndBarrier(GameTestHelper h) {
        var gate = de.modernarms.registry.ModBlocks.CHAIN_LINK_GATE.get();
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        for (var facing : new net.minecraft.core.Direction[]{net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.EAST}) {
            var along = facing.getClockWise();
            net.minecraft.core.BlockPos base = new net.minecraft.core.BlockPos(facing == net.minecraft.core.Direction.SOUTH ? 1 : 7, 2, 1);
            for (int i = 0; i < 5; i++)
                for (int y = 0; y < 2; y++)
                    h.setBlock(base.relative(along, i).above(y), gate.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, facing));
            var abs = h.absolutePos(base.relative(along, 2));
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs),
                    net.minecraft.core.Direction.UP, abs, false);
            h.getLevel().getBlockState(abs).useWithoutItem(h.getLevel(), player, hit);
            for (int i = 0; i < 5; i++)
                for (int y = 0; y < 2; y++)
                    h.assertTrue(h.getBlockState(base.relative(along, i).above(y))
                            .getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "leaf open, gate facing " + facing);
            h.getLevel().getBlockState(abs).useWithoutItem(h.getLevel(), player, hit);
            h.assertTrue(!h.getBlockState(base).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "gate closed again");
        }
        // the drop arm: raised (three rods up here), lowered across, raised again
        var post = new net.minecraft.core.BlockPos(6, 2, 10);
        h.setBlock(post, de.modernarms.registry.ModBlocks.BOOM_BARRIER.get().defaultBlockState()
                .setValue(de.modernarms.fob.BoomBarrierBlock.FACING, net.minecraft.core.Direction.WEST)
                .setValue(de.modernarms.fob.BoomBarrierBlock.OPEN, true));
        for (int y = 1; y <= 3; y++)
            h.setBlock(post.above(y), net.minecraft.world.level.block.Blocks.END_ROD.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.EndRodBlock.FACING, net.minecraft.core.Direction.UP));
        var ap = h.absolutePos(post);
        de.modernarms.fob.BoomBarrierBlock.toggle(h.getLevel(), ap, h.getLevel().getBlockState(ap));
        for (int i = 1; i <= 3; i++) {
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.END_ROD, post.west(i));
            h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.END_ROD, post.above(i));
        }
        h.assertTrue(!h.getBlockState(post).getValue(de.modernarms.fob.BoomBarrierBlock.OPEN), "arm down");
        de.modernarms.fob.BoomBarrierBlock.toggle(h.getLevel(), ap, h.getLevel().getBlockState(ap));
        for (int i = 1; i <= 3; i++) {
            h.assertBlockPresent(net.minecraft.world.level.block.Blocks.END_ROD, post.above(i));
            h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.END_ROD, post.west(i));
        }
        h.succeed();
    }

    /** The places of the base serve what stands in them: repair, fuel and arms come back step by step. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void baseServicesTopUp(GameTestHelper h) {
        var v = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.TANK).get().create(h.getLevel());
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(4, 2, 6));
        v.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(v);
        v.setHealth(v.maxHealth() * 0.5f);
        v.setFuel(0);
        for (var w : v.weapons()) if (!w.recon()) v.setAmmo(w, 0);
        var all = java.util.List.of("repair", "fuel", "arm");
        de.modernarms.fob.FobServices.service(v, all);
        h.assertTrue(v.getHealth() > v.maxHealth() * 0.5f, "repaired a little");
        h.assertTrue(v.getFuel() > 0, "fuelled a little");
        boolean armed = false;
        for (var w : v.weapons()) if (!w.recon() && v.getAmmo(w) > 0) armed = true;
        h.assertTrue(armed, "re-armed a little");
        for (int k = 0; k < 30; k++) de.modernarms.fob.FobServices.service(v, all);
        h.assertTrue(v.getHealth() >= v.maxHealth() - 0.01f && v.getFuel() >= v.fuelCapacity() - 0.6f, "full again");
        for (var w : v.weapons()) if (!w.recon() && w.capacity > 0) h.assertTrue(v.getAmmo(w) == w.capacity, "full load " + w.ammoItem);
        // a place that only fuels does not repair
        v.setHealth(v.maxHealth() * 0.5f);
        de.modernarms.fob.FobServices.service(v, java.util.List.of("fuel"));
        h.assertTrue(v.getHealth() == v.maxHealth() * 0.5f, "the fuel point does not repair");
        var plan = FobPlan.get(h.getLevel().getServer());
        h.assertTrue(plan.services.size() >= 9, "services in the plan");
        v.discard();
        h.succeed();
    }

    /** Guards: posts in the plan; a guard holds its post; the gate guard works the drop arm and shuts the gate. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void guardsWorkTheGate(GameTestHelper h) {
        var plan = FobPlan.get(h.getLevel().getServer());
        h.assertTrue(plan.posts.size() >= 13 && "ecp".equals(plan.posts.get(0).kind()), "guard posts in the plan");
        h.assertTrue(plan.ecpBarrier != null && plan.ecpGate != null, "entry control point in the plan");
        de.modernarms.fob.FobGuards.reset();
        var lvl = h.getLevel();
        var boss = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var guard = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
        var gp = h.absoluteVec(new net.minecraft.world.phys.Vec3(12.5, 2, 12.5));
        guard.moveTo(gp.x, gp.y, gp.z, 0, 0);
        guard.setOwner(boss);
        lvl.addFreshEntity(guard);
        guard.orderGuard("ecp", gp);
        h.assertTrue("ecp".equals(guard.guardPost()) && guard.postRadius() < 2, "on guard, stays put");
        // the drop arm (raised) and a gate (open)
        var post = new net.minecraft.core.BlockPos(6, 2, 10);
        h.setBlock(post, de.modernarms.registry.ModBlocks.BOOM_BARRIER.get().defaultBlockState()
                .setValue(de.modernarms.fob.BoomBarrierBlock.FACING, net.minecraft.core.Direction.WEST)
                .setValue(de.modernarms.fob.BoomBarrierBlock.OPEN, true));
        for (int y = 1; y <= 3; y++)
            h.setBlock(post.above(y), net.minecraft.world.level.block.Blocks.END_ROD.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.EndRodBlock.FACING, net.minecraft.core.Direction.UP));
        var leaf = new net.minecraft.core.BlockPos(1, 2, 1);
        for (int i = 0; i < 4; i++)
            h.setBlock(leaf.east(i), de.modernarms.registry.ModBlocks.CHAIN_LINK_GATE.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.FenceGateBlock.FACING, net.minecraft.core.Direction.SOUTH)
                    .setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true));
        var arm = h.absolutePos(post);
        var gate = h.absolutePos(leaf);
        // nobody about: the arm comes down
        de.modernarms.fob.FobGuards.workTheGate(lvl, guard, arm, gate, 8);
        h.assertTrue(!h.getBlockState(post).getValue(de.modernarms.fob.BoomBarrierBlock.OPEN), "arm down with nobody about");
        h.assertTrue(h.getBlockState(leaf).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "gate open while quiet");
        // a comrade walks up: the arm goes up
        var mate = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
        var mp = h.absoluteVec(new net.minecraft.world.phys.Vec3(7.5, 2, 11.5));
        mate.moveTo(mp.x, mp.y, mp.z, 0, 0);
        mate.setOwner(boss);
        lvl.addFreshEntity(mate);
        de.modernarms.fob.FobGuards.workTheGate(lvl, guard, arm, gate, 8);
        h.assertTrue(h.getBlockState(post).getValue(de.modernarms.fob.BoomBarrierBlock.OPEN), "arm up for a friend");
        // an enemy at the gate: it is shut
        var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(lvl);
        var zp = h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2, 4.5));
        z.moveTo(zp.x, zp.y, zp.z, 0, 0);
        z.setNoAi(true);
        lvl.addFreshEntity(z);
        de.modernarms.fob.FobGuards.workTheGate(lvl, guard, arm, gate, 8);
        for (int i = 0; i < 4; i++)
            h.assertTrue(!h.getBlockState(leaf.east(i)).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN), "gate shut for the enemy");
        // stood down: follows again, free to fight anywhere
        guard.orderFollow();
        h.assertTrue(guard.guardPost() == null && guard.postRadius() > 2, "stood down");
        z.discard();
        mate.discard();
        guard.discard();
        de.modernarms.fob.FobGuards.reset();
        h.succeed();
    }

    /** Attacks on the base grow with it; an attack brings its squad and crewed enemy vehicles, tracked as a raid. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void baseAttackSquad(GameTestHelper h) {
        var small = de.modernarms.fob.FobAttacks.strength(1, net.minecraft.world.Difficulty.NORMAL);
        var big = de.modernarms.fob.FobAttacks.strength(14, net.minecraft.world.Difficulty.HARD);
        h.assertTrue(small.vehicles().isEmpty() && small.infantry() >= 3, "a young base: a few men on foot");
        h.assertTrue(big.vehicles().size() == 3 && big.infantry() <= 12 && big.infantry() > small.infantry(), "a big base: more, with vehicles");
        var lvl = h.getLevel();
        var r = de.modernarms.fob.FobAttacks.launch(lvl, h.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4)),
                h.absolutePos(new net.minecraft.core.BlockPos(12, 2, 12)), h.absoluteVec(new net.minecraft.world.phys.Vec3(12, 2, 4)),
                new de.modernarms.fob.FobAttacks.Strength(3, java.util.List.of(de.modernarms.vehicle.VehicleType.JEEP)));
        h.assertTrue(r.onBase && r.total == 5, "three on foot and a jeep crew of two: " + r.total);
        var cars = lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(
                net.minecraft.core.BlockPos.ZERO)).inflate(40), v -> v.hostile());
        h.assertTrue(cars.size() == 1 && cars.get(0).getPassengers().size() == 2, "a hostile jeep with its crew");
        for (var id : r.members) {
            var e = lvl.getEntity(id);
            if (e != null) e.discard();
        }
        cars.forEach(net.minecraft.world.entity.Entity::discard);
        h.succeed();
    }

    /** A floodlight mast: the lamp lights and lights the ground in front of it, and goes dark again. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void floodlightSwitches(GameTestHelper h) {
        var lvl = h.getLevel();
        var foot = h.absolutePos(new net.minecraft.core.BlockPos(3, 2, 6));
        de.modernarms.fob.FobLights.mast(lvl, foot, net.minecraft.core.Direction.EAST);
        var head = foot.above(de.modernarms.fob.FobLights.MAST);
        h.assertTrue(lvl.getBlockState(head).getBlock() instanceof de.modernarms.fob.FloodlightBlock, "lamp on the mast");
        de.modernarms.fob.FobLights.set(lvl, head, true);
        var glow = head.east(de.modernarms.fob.FobLights.REACH).below(de.modernarms.fob.FobLights.MAST - de.modernarms.fob.FobLights.GLOW_Y);
        h.assertTrue(lvl.getBlockState(head).getValue(de.modernarms.fob.FloodlightBlock.LIT), "lamp lit");
        h.assertTrue(lvl.getBlockState(head).getLightEmission(lvl, head) == 15, "lamp shines");
        h.assertTrue(lvl.getBlockState(glow).is(net.minecraft.world.level.block.Blocks.LIGHT), "ground lit");
        de.modernarms.fob.FobLights.set(lvl, head, false);
        h.assertTrue(!lvl.getBlockState(head).getValue(de.modernarms.fob.FloodlightBlock.LIT), "lamp dark");
        h.assertTrue(lvl.getBlockState(glow).isAir(), "ground dark");
        var plan = FobPlan.get(lvl.getServer());
        h.assertTrue(plan.masts.size() >= 18 && plan.generators.size() == 2, "masts and generators in the plan");
        h.succeed();
    }
}
