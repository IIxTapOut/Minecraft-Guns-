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
                if (!de.modernarms.fob.VehicleWorkshop.builds(f.kind(), t)) continue;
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
            if (!de.modernarms.fob.VehicleWorkshop.builds("ground", t)) continue;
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
}
