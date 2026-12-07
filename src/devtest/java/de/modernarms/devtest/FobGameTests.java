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
}
