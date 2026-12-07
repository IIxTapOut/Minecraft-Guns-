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
        h.succeed();
    }
}
