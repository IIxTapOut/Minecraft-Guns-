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
            for (String entry : stage) {
                String name = entry.contains("@") ? entry.substring(0, entry.indexOf('@')) : entry;
                if (entry.contains("@")) h.assertTrue(plan.stages.containsKey(entry.substring(entry.indexOf('@') + 1)),
                        entry + " depends on a known stage");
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
        // putting a building up anew: the top level of a building, not one built over, not the retrofits
        var built = java.util.Set.of("found", "motor_pool_1", "motor_pool_2", "vehicle_park_1", "ammo_1", "retrofit_1");
        h.assertTrue(de.modernarms.fob.FobManager.renewable(plan, built, plan.building("motor_pool_2")), "motor pool 2 renewable");
        h.assertTrue(!de.modernarms.fob.FobManager.renewable(plan, built, plan.building("motor_pool_1")), "not under level 2");
        h.assertTrue(de.modernarms.fob.FobManager.renewable(plan, built, plan.building("ammo_1")), "ammunition store renewable");
        h.assertTrue(!de.modernarms.fob.FobManager.renewable(plan, built, plan.building("retrofit_1")), "no retrofit again");
        h.assertTrue(!de.modernarms.fob.FobManager.renewable(plan, built, plan.building("barracks_1")), "not built, not renewable");
        // the ammunition store stands on concrete behind HESCO: no earth, no grass
        FobPiece ammo = FobPiece.get(server, "ammo_1");
        for (var st : ammo.palette)
            h.assertTrue(!st.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && !st.is(net.minecraft.world.level.block.Blocks.DIRT),
                    "ammunition store without earth: " + st);
        // the gates of the camp are sliding gates now, the drop arm swings
        FobPiece per = FobPiece.get(server, "core_perimeter");
        boolean drives = false;
        for (var st : per.palette) {
            h.assertTrue(!st.is(de.modernarms.registry.ModBlocks.CHAIN_LINK_GATE.get()), "no chain-link leaves at the camp gates");
            if (st.is(de.modernarms.registry.ModBlocks.SLIDING_GATE.get())) drives = true;
        }
        h.assertTrue(drives, "sliding gate drives in the perimeter");
        h.assertTrue(plan.withFound.contains("retrofit_2") && plan.withFound.contains("retrofit_3"), "new bases come with the retrofits");
        // the east annex: range and refinery level the same ground; the refinery feeds, flares, a fuel service
        h.assertTrue(plan.zones.containsKey("east") && "east".equals(plan.building("range_1").level())
                && "east".equals(plan.building("refinery_1").level()), "east annex levelled for range and refinery");
        h.assertTrue(!plan.fuelFeeds.isEmpty() && !plan.fuelFlares.isEmpty() && "refinery_1".equals(plan.fuelStage), "refinery in the plan");
        h.assertTrue(plan.services.stream().anyMatch(s -> s.stage().equals("refinery_1") && s.does().contains("fuel")), "loading rack fuels");
        // the alarm: a siren, lights on the gates, battle stations; a guard post at the back gate
        h.assertTrue(plan.siren != null && plan.alarmLights.size() >= 4 && plan.stations.size() >= 8, "alarm in the plan");
        h.assertTrue(plan.backGate != null && plan.posts.stream().anyMatch(p -> p.id().equals("back")), "back gate guarded");
        int targets = 0;
        for (var st : FobPiece.get(server, "range_1").palette) if (st.is(de.modernarms.registry.ModBlocks.RANGE_TARGET.get())) targets++;
        h.assertTrue(targets == 1, "ring targets on the range");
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

    /** A gate of chain-link leaves opens and closes all together, along x and along z. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void chainLinkGateOpensWhole(GameTestHelper h) {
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
        h.succeed();
    }

    /**
     * The sliding gate: shut, it glides out of its housing to the post opposite, two high; something in the way stops
     * it until it is gone; opened, it glides back in and the way is free. A click on the gate works it.
     */
    @GameTest(template = "range", timeoutTicks = 400)
    public static void slidingGateGlides(GameTestHelper h) {
        var drive = new net.minecraft.core.BlockPos(1, 2, 1);
        var east = net.minecraft.core.Direction.EAST;
        h.setBlock(drive, de.modernarms.registry.ModBlocks.SLIDING_GATE.get().defaultBlockState()
                .setValue(de.modernarms.fob.SlidingGateBlock.FACING, east));
        h.setBlock(drive.above(), de.modernarms.registry.ModBlocks.GATE_HOUSING.get().defaultBlockState()
                .setValue(de.modernarms.fob.GateHousingBlock.FACING, east));
        for (int x = 2; x <= 6; x++) for (int y = 2; y <= 4; y++) h.setBlock(new net.minecraft.core.BlockPos(x, y, 1),
                net.minecraft.world.level.block.Blocks.AIR);
        h.setBlock(new net.minecraft.core.BlockPos(7, 2, 1), net.minecraft.world.level.block.Blocks.STONE);
        h.setBlock(new net.minecraft.core.BlockPos(7, 3, 1), net.minecraft.world.level.block.Blocks.STONE);
        var lvl = h.getLevel();
        var ad = h.absolutePos(drive);
        var leaf = de.modernarms.registry.ModBlocks.GATE_LEAF.get();
        net.minecraft.world.entity.Entity[] stand = new net.minecraft.world.entity.Entity[1];
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    h.assertTrue(de.modernarms.fob.SlidingGateBlock.isOpen(lvl, ad), "starts open");
                    h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(2, 2, 1));
                    de.modernarms.fob.SlidingGateBlock.setOpen(lvl, ad, false);
                })
                .thenExecuteAfter(10, () -> h.assertTrue(!de.modernarms.fob.SlidingGateBlock.isShut(lvl, ad), "still moving"))
                .thenWaitUntil(() -> h.assertTrue(de.modernarms.fob.SlidingGateBlock.isShut(lvl, ad), "shut"))
                .thenExecute(() -> {
                    var be = (de.modernarms.fob.SlidingGateBlockEntity) lvl.getBlockEntity(ad);
                    h.assertTrue(be.length() == 5 && be.height() == 2, "five long, two high: " + be.length() + "/" + be.height());
                    for (int x = 2; x <= 6; x++) for (int y = 2; y <= 3; y++) h.assertBlockPresent(leaf, new net.minecraft.core.BlockPos(x, y, 1));
                    h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(4, 4, 1));
                    // a click on the gate opens it
                    var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
                    var at = h.absolutePos(new net.minecraft.core.BlockPos(4, 2, 1));
                    lvl.getBlockState(at).useWithoutItem(lvl, p, new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
                    h.assertTrue(de.modernarms.fob.SlidingGateBlock.isOpen(lvl, ad), "opened by a click on the gate");
                })
                .thenWaitUntil(() -> h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(2, 2, 1)))
                .thenExecute(() -> {
                    for (int x = 2; x <= 6; x++) h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(x, 2, 1));
                    // someone stands in the way: the gate stops short of them
                    stand[0] = h.spawn(net.minecraft.world.entity.EntityType.ARMOR_STAND, new net.minecraft.world.phys.Vec3(4.5, 2, 1.5));
                    de.modernarms.fob.SlidingGateBlock.setOpen(lvl, ad, false);
                })
                .thenExecuteAfter(80, () -> {
                    // out of the housing at x 1: x 2 and 3 are shut, it waits at the stand at x 4
                    h.assertBlockPresent(leaf, new net.minecraft.core.BlockPos(2, 2, 1));
                    h.assertBlockPresent(leaf, new net.minecraft.core.BlockPos(3, 2, 1));
                    h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(4, 2, 1));
                    h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(5, 2, 1));
                    h.assertTrue(((de.modernarms.fob.SlidingGateBlockEntity) lvl.getBlockEntity(ad)).blocked(), "stopped short");
                    stand[0].discard();
                })
                .thenWaitUntil(() -> h.assertTrue(de.modernarms.fob.SlidingGateBlock.isShut(lvl, ad), "shut once the way is clear"))
                .thenExecute(() -> {
                    // the drive broken: the gate is gone with it
                    lvl.setBlock(ad, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                    h.assertBlockNotPresent(leaf, new net.minecraft.core.BlockPos(3, 2, 1));
                })
                .thenSucceed();
    }

    /** The drop arm swings down across the road to the rest post, laying its barrier, and up again, clearing it. */
    @GameTest(template = "range", timeoutTicks = 200)
    public static void barrierSwings(GameTestHelper h) {
        var post = new net.minecraft.core.BlockPos(6, 2, 10);
        for (int x = 1; x <= 5; x++) h.setBlock(new net.minecraft.core.BlockPos(x, 2, 10), net.minecraft.world.level.block.Blocks.AIR);
        h.setBlock(post, de.modernarms.registry.ModBlocks.BOOM_BARRIER.get().defaultBlockState()
                .setValue(de.modernarms.fob.BoomBarrierBlock.FACING, net.minecraft.core.Direction.WEST)
                .setValue(de.modernarms.fob.BoomBarrierBlock.OPEN, true));
        // an old arm of end rods (raised) comes away
        for (int y = 1; y <= 3; y++)
            h.setBlock(post.above(y), net.minecraft.world.level.block.Blocks.END_ROD.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.EndRodBlock.FACING, net.minecraft.core.Direction.UP));
        // rest post four blocks off
        h.setBlock(new net.minecraft.core.BlockPos(2, 1, 10), net.minecraft.world.level.block.Blocks.STONE_BRICK_WALL);
        var lvl = h.getLevel();
        var ap = h.absolutePos(post);
        var arm = de.modernarms.registry.ModBlocks.BOOM_ARM.get();
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.END_ROD, post.above());
                    de.modernarms.fob.BoomBarrierBlock.toggle(lvl, ap, lvl.getBlockState(ap));
                    h.assertTrue(!h.getBlockState(post).getValue(de.modernarms.fob.BoomBarrierBlock.OPEN), "going down");
                })
                .thenExecuteAfter(5, () -> {
                    var be = (de.modernarms.fob.BoomBarrierBlockEntity) lvl.getBlockEntity(ap);
                    h.assertTrue(be.angle(1) > 0 && be.angle(1) < 90, "swinging: " + be.angle(1));
                    h.assertBlockNotPresent(arm, post.west());
                })
                .thenWaitUntil(() -> h.assertTrue(de.modernarms.fob.BoomBarrierBlock.down(lvl, ap), "down"))
                .thenExecute(() -> {
                    var be = (de.modernarms.fob.BoomBarrierBlockEntity) lvl.getBlockEntity(ap);
                    h.assertTrue(be.armLength() == 3, "arm to the rest post: " + be.armLength());
                    for (int i = 1; i <= 3; i++) h.assertBlockPresent(arm, post.west(i));
                    h.assertBlockNotPresent(arm, post.west(4));
                    de.modernarms.fob.BoomBarrierBlock.toggle(lvl, ap, lvl.getBlockState(ap));
                    for (int i = 1; i <= 3; i++) h.assertBlockNotPresent(arm, post.west(i));
                })
                .thenWaitUntil(() -> h.assertTrue(((de.modernarms.fob.BoomBarrierBlockEntity) lvl.getBlockEntity(ap)).angle(1) == 90, "up"))
                .thenSucceed();
    }

    /** The places of the base serve what stands in them: repair, fuel and arms come back step by step. */
    /**
     * The helipads' maintenance stand (level 2): built after the pads, it has its blocks, and its service repairs
     * on both pads (the pads themselves only fuel and re-arm). A damaged helicopter standing on one gets mended.
     */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void helipadMaintenance(GameTestHelper h) {
        var plan = de.modernarms.fob.FobPlan.get(h.getLevel().getServer());
        var b = plan.buildings.stream().filter(x -> x.id().equals("helipads_2")).findFirst().orElse(null);
        h.assertTrue(b != null && b.requires().contains("helipads_1"), "built after the pads");
        h.assertTrue(plan.stages.get("helipads_2").contains("helipads_2"), "its piece");
        h.assertTrue(de.modernarms.fob.FobPiece.get(h.getLevel().getServer(), "helipads_2") != null, "the piece is there");
        var pads = plan.services.stream().filter(x -> x.stage().equals("helipads_1")).findFirst().orElseThrow();
        var stand = plan.services.stream().filter(x -> x.stage().equals("helipads_2")).findFirst().orElse(null);
        h.assertTrue(!pads.does().contains("repair"), "the pads alone do not repair");
        h.assertTrue(stand != null && stand.does().contains("repair") && java.util.Arrays.equals(stand.area(), pads.area()), "the stand repairs on the pads");
        var heli = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.HELICOPTER).get().create(h.getLevel());
        heli.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 4.5)));
        heli.initNew();
        h.getLevel().addFreshEntity(heli);
        heli.setHealth(heli.maxHealth() * 0.5f);
        float before = heli.getHealth();
        de.modernarms.fob.FobServices.service(heli, stand.does());
        h.assertTrue(heli.getHealth() > before, "mended: " + before + " -> " + heli.getHealth());
        heli.discard();
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 20)
    public static void baseServicesTopUp(GameTestHelper h) {
        de.modernarms.fob.FobFuel.set(h.getLevel(), 1000);
        de.modernarms.fob.FobAmmo.set(h.getLevel(), 1000);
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

    /** The tank farm: the fuel point fills from it and stops when it is dry; jerry cans fill from it and pour into it. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void dieselTankFarm(GameTestHelper h) {
        var lvl = h.getLevel();
        de.modernarms.fob.FobFuel.set(lvl, 12);
        var v = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.TANK).get().create(lvl);
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(4, 2, 6));
        v.moveTo(at.x, at.y, at.z, 0, 0);
        lvl.addFreshEntity(v);
        v.setFuel(0);
        de.modernarms.fob.FobServices.service(v, java.util.List.of("fuel"));
        h.assertTrue(Math.abs(v.getFuel() - 12) < 0.01f && de.modernarms.fob.FobFuel.stock(lvl) < 0.01, "took the last 12 L: " + v.getFuel());
        de.modernarms.fob.FobServices.service(v, java.util.List.of("fuel"));
        h.assertTrue(Math.abs(v.getFuel() - 12) < 0.01f, "nothing more from a dry tank farm");
        // a full jerry can poured in, then drawn again
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var can = de.modernarms.vehicle.JerryCanItem.full();
        de.modernarms.fob.FobFuel.pourCan(lvl, p, can);
        h.assertTrue(de.modernarms.vehicle.JerryCanItem.fuel(can) == 0 && Math.abs(de.modernarms.fob.FobFuel.stock(lvl) - 20) < 0.01,
                "can poured in: " + de.modernarms.fob.FobFuel.stock(lvl));
        de.modernarms.fob.FobFuel.fillCan(lvl, p, can);
        h.assertTrue(de.modernarms.vehicle.JerryCanItem.fuel(can) == 20 && de.modernarms.fob.FobFuel.stock(lvl) < 0.01, "can filled again");
        h.assertTrue(de.modernarms.fob.FobFuel.put(lvl, 1e6) <= de.modernarms.fob.FobFuel.capacity(lvl), "no more than the tanks hold");
        de.modernarms.fob.FobFuel.set(lvl, 600);
        v.discard();
        h.succeed();
    }

    /**
     * The ammunition store: re-arming takes supply points out of it (a quarter of a load per point) and stops when it
     * is empty; the factory's raw materials are worth what they should be.
     */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void ammoStoreFeedsRearming(GameTestHelper h) {
        var lvl = h.getLevel();
        var v = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.TANK).get().create(lvl);
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(4, 2, 6));
        v.moveTo(at.x, at.y, at.z, 0, 0);
        lvl.addFreshEntity(v);
        for (var w : v.weapons()) if (!w.recon()) v.setAmmo(w, 0);
        de.modernarms.fob.FobAmmo.set(lvl, 0.7);
        de.modernarms.fob.FobServices.service(v, java.util.List.of("arm"));
        int armed = 0;
        for (var w : v.weapons()) if (!w.recon() && w.capacity > 0 && v.getAmmo(w) > 0) armed++;
        double left = de.modernarms.fob.FobAmmo.stock(lvl);
        h.assertTrue(armed == 1, "only one weapon re-armed out of 0.7 points: " + armed);
        h.assertTrue(left < 0.7 && left >= 0, "points taken: " + left);
        de.modernarms.fob.FobAmmo.set(lvl, 0);
        int[] before = new int[v.weapons().size()];
        for (int i = 0; i < before.length; i++) before[i] = v.getAmmo(v.weapons().get(i));
        de.modernarms.fob.FobServices.service(v, java.util.List.of("arm"));
        for (int i = 0; i < before.length; i++) h.assertTrue(v.getAmmo(v.weapons().get(i)) == before[i], "nothing from an empty store");
        // raw materials of the factory
        h.assertTrue(de.modernarms.fob.FobAmmo.powderValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GUNPOWDER)) == 1, "gunpowder");
        h.assertTrue(de.modernarms.fob.FobAmmo.metalValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT)) == 1, "iron");
        h.assertTrue(de.modernarms.fob.FobAmmo.metalValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COPPER_BLOCK)) == 9, "copper block");
        h.assertTrue(de.modernarms.fob.FobAmmo.metalValue(new net.minecraft.world.item.ItemStack(
                de.modernarms.registry.ModItems.CASINGS.values().iterator().next().get())) == 0.5, "fired casings");
        h.assertTrue(de.modernarms.fob.FobAmmo.metalValue(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GUNPOWDER)) == 0, "powder is no metal");
        h.assertTrue(de.modernarms.fob.FobAmmo.put(lvl, 1e6) <= de.modernarms.fob.FobAmmo.capacity(lvl), "no more than the store holds");
        var plan = FobPlan.get(lvl.getServer());
        h.assertTrue(plan.factoryFeeds.size() == 3 && plan.factoryStack != null && plan.building("factory_1") != null
                && "east".equals(plan.building("factory_1").level()), "factory in the plan");
        de.modernarms.fob.FobAmmo.set(lvl, 1000);
        v.discard();
        h.succeed();
    }

    /** The ring target scores where a bullet hits it: the middle is a ten, the edge a one, off the board nothing. */
    @GameTest(template = "range", timeoutTicks = 60)
    public static void rangeTargetScores(GameTestHelper h) {
        h.assertTrue(de.modernarms.fob.RangeTargetBlock.ring(0) == 10 && de.modernarms.fob.RangeTargetBlock.ring(0.06) == 9
                && de.modernarms.fob.RangeTargetBlock.ring(0.49) == 1 && de.modernarms.fob.RangeTargetBlock.ring(0.6) == 0, "rings");
        var t = new net.minecraft.core.BlockPos(4, 2, 9);
        h.setBlock(t, de.modernarms.registry.ModBlocks.RANGE_TARGET.get().defaultBlockState()
                .setValue(de.modernarms.fob.RangeTargetBlock.FACING, net.minecraft.core.Direction.NORTH));
        // straight from the north side wall: a hit off-centre by 0.3 (the fourth ring) scored by the block itself
        var st = h.getBlockState(t);
        var c = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(t));
        int r = de.modernarms.fob.RangeTargetBlock.hit(h.getLevel(), h.absolutePos(t), st, c.add(0.32, 0, -0.06),
                c.add(0, 0, -25), null);
        h.assertTrue(r == 4, "0.32 off the middle is a four: " + r);
        // a real round dead centre
        de.modernarms.fob.RangeTargetBlock.lastRing = -1;
        var from = h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2.5, 1.5));
        var to = h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2.5, 9.5));
        var b = new de.modernarms.entity.BulletEntity(h.getLevel(), null, 4f, 0f, 1f, 100f, 0f);
        b.launch(from, to.subtract(from), 800f);
        h.getLevel().addFreshEntity(b);
        h.succeedWhen(() -> h.assertTrue(de.modernarms.fob.RangeTargetBlock.lastRing == 10, "bullseye: " + de.modernarms.fob.RangeTargetBlock.lastRing));
    }

    /** The back gate guard: opens for a friendly vehicle, shuts behind it, keeps it shut with an enemy about. */
    @GameTest(template = "range", timeoutTicks = 20)
    public static void backGateGuard(GameTestHelper h) {
        de.modernarms.fob.FobGuards.reset();
        var lvl = h.getLevel();
        var boss = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var guard = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
        var gp = h.absoluteVec(new net.minecraft.world.phys.Vec3(12.5, 2, 12.5));
        guard.moveTo(gp.x, gp.y, gp.z, 0, 0);
        guard.setOwner(boss);
        lvl.addFreshEntity(guard);
        guard.orderGuard("back", gp);
        var drive = new net.minecraft.core.BlockPos(1, 2, 1);
        h.setBlock(drive, de.modernarms.registry.ModBlocks.SLIDING_GATE.get().defaultBlockState()
                .setValue(de.modernarms.fob.SlidingGateBlock.FACING, net.minecraft.core.Direction.EAST)
                .setValue(de.modernarms.fob.SlidingGateBlock.OPEN, false));
        var gate = h.absolutePos(drive);
        de.modernarms.fob.FobGuards.workTheBackGate(lvl, guard, gate, 8);
        h.assertTrue(!de.modernarms.fob.SlidingGateBlock.isOpen(lvl, gate), "stays shut with nobody about");
        // a jeep of ours with a comrade at the wheel comes up
        var jeep = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.JEEP).get().create(lvl);
        var jp = h.absoluteVec(new net.minecraft.world.phys.Vec3(6, 2, 4));
        jeep.moveTo(jp.x, jp.y, jp.z, 0, 0);
        lvl.addFreshEntity(jeep);
        var mate = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
        mate.moveTo(jp.x, jp.y, jp.z, 0, 0);
        mate.setOwner(boss);
        lvl.addFreshEntity(mate);
        mate.startRiding(jeep, true);
        de.modernarms.fob.FobGuards.workTheBackGate(lvl, guard, gate, 8);
        h.assertTrue(de.modernarms.fob.SlidingGateBlock.isOpen(lvl, gate), "opened for a friend");
        // it has gone through: an enemy shows up, the gate is shut
        mate.stopRiding();
        mate.discard();
        jeep.discard();
        var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(lvl);
        var zp = h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2, 4.5));
        z.moveTo(zp.x, zp.y, zp.z, 0, 0);
        z.setNoAi(true);
        lvl.addFreshEntity(z);
        de.modernarms.fob.FobGuards.workTheBackGate(lvl, guard, gate, 8);
        h.assertTrue(!de.modernarms.fob.SlidingGateBlock.isOpen(lvl, gate), "shut with an enemy about");
        z.discard();
        guard.discard();
        de.modernarms.fob.FobGuards.reset();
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
        h.setBlock(leaf, de.modernarms.registry.ModBlocks.SLIDING_GATE.get().defaultBlockState()
                .setValue(de.modernarms.fob.SlidingGateBlock.FACING, net.minecraft.core.Direction.EAST));
        var arm = h.absolutePos(post);
        var gate = h.absolutePos(leaf);
        // nobody about: the arm comes down
        de.modernarms.fob.FobGuards.workTheGate(lvl, guard, arm, gate, 8);
        h.assertTrue(!h.getBlockState(post).getValue(de.modernarms.fob.BoomBarrierBlock.OPEN), "arm down with nobody about");
        h.assertTrue(de.modernarms.fob.SlidingGateBlock.isOpen(lvl, gate), "gate open while quiet");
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
        h.assertTrue(!de.modernarms.fob.SlidingGateBlock.isOpen(lvl, gate), "gate shutting for the enemy");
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
        var N = de.modernarms.fob.FobAttacks.Intensity.NORMAL;
        var small = de.modernarms.fob.FobAttacks.strength(1, net.minecraft.world.Difficulty.NORMAL, N);
        var big = de.modernarms.fob.FobAttacks.strength(14, net.minecraft.world.Difficulty.HARD, N);
        // the strength set at the table: lighter and heavier attacks on the same base
        var light = de.modernarms.fob.FobAttacks.strength(8, net.minecraft.world.Difficulty.NORMAL, de.modernarms.fob.FobAttacks.Intensity.LIGHT);
        var heavy = de.modernarms.fob.FobAttacks.strength(8, net.minecraft.world.Difficulty.NORMAL, de.modernarms.fob.FobAttacks.Intensity.HEAVY);
        var extreme = de.modernarms.fob.FobAttacks.strength(14, net.minecraft.world.Difficulty.HARD, de.modernarms.fob.FobAttacks.Intensity.EXTREME);
        h.assertTrue(light.infantry() < heavy.infantry() && light.vehicles().size() < heavy.vehicles().size(),
                "light " + light + " < heavy " + heavy);
        h.assertTrue(extreme.vehicles().size() >= 4 && extreme.infantry() <= 24 && extreme.infantry() > big.infantry(), "extreme " + extreme);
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
