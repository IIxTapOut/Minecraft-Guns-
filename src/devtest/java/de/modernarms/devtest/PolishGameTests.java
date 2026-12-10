package de.modernarms.devtest;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.FobLayout;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.OutpostPayloads;
import de.modernarms.fob.Outposts;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The finish: the situation table's plan, difficulty presets, who may command an outpost. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class PolishGameTests {
    private static final String RANGE = "range";

    /** The table's plan: every building has its cells, the core too; a world point comes back to its plan point. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "polish")
    public static void tablePlanHasEveryBuilding(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var plan = de.modernarms.fob.FobPlan.get(level.getServer());
        var cells = FobLayout.layout(h.makeMockServerPlayerInLevel()).getCompound("cells");
        for (var b : plan.buildings)
            if (!b.planned()) h.assertTrue(cells.getIntArray(b.id()).length > 0, "cells of " + b.id());
        h.assertTrue(cells.getIntArray("found").length > 50, "the core: " + cells.getIntArray("found").length);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        try {
            var d = FobManager.data(level);
            for (Rotation r : Rotation.values()) {
                FobManager.pretendRotation(level, r);
                BlockPos w = FobManager.world(level, 37, 0, 81);
                double[] q = FobLayout.plan(d, Vec3.atLowerCornerOf(w));
                h.assertTrue(Math.abs(q[0] - 37) < 1.01 && Math.abs(q[1] - 81) < 1.01, r + ": " + q[0] + " " + q[1]);
            }
        } finally {
            FobManager.restoreBase(level, old);
        }
        h.succeed();
    }

    /** A preset sets its values (and saves); CUSTOM leaves them alone. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "polish")
    public static void difficultyPresetsSetTheirValues(GameTestHelper h) {
        var oldPreset = Config.PRESET.get();
        double dmg = Config.MERCENARY_DAMAGE.get();
        int limit = Config.SOLDIER_LIMIT.get(), camps = Config.NEW_CAMP_DAYS.get();
        var strength = Config.BASE_ATTACK_STRENGTH.get();
        try {
            Config.PRESET.set(Config.Preset.HARD);
            Config.applyPreset();
            h.assertTrue(Config.MERCENARY_DAMAGE.get() == 0.9 && Config.SOLDIER_LIMIT.get() == 6 && Config.NEW_CAMP_DAYS.get() == 2
                    && Config.BASE_ATTACK_STRENGTH.get() == de.modernarms.fob.FobAttacks.Intensity.HEAVY && Config.COMMANDER_DAYS.get() == 3, "hard");
            h.assertFalse(Config.applyPreset(), "nothing changed the second time (no saving round and round)");
            Config.PRESET.set(Config.Preset.RELAXED);
            Config.applyPreset();
            h.assertTrue(Config.MERCENARY_DAMAGE.get() == 0.4 && Config.SOLDIER_LIMIT.get() == 12 && !Config.BLEEDING.get()
                    && Config.BUILD_COST.get() == 0.75 && Config.MISSION_REWARD.get() == 1.25, "relaxed");
            Config.PRESET.set(Config.Preset.CUSTOM);
            Config.SOLDIER_LIMIT.set(9);
            h.assertFalse(Config.applyPreset(), "custom leaves it");
            h.assertTrue(Config.SOLDIER_LIMIT.get() == 9, "as set");
        } finally {
            Config.PRESET.set(oldPreset);
            Config.MERCENARY_DAMAGE.set(dmg);
            Config.SOLDIER_LIMIT.set(limit);
            Config.NEW_CAMP_DAYS.set(camps);
            Config.BASE_ATTACK_STRENGTH.set(strength);
            Config.BLEEDING.set(true);
            Config.RAID_CHANCE.set(0.04);
            Config.BASE_ATTACK_DAYS.set(3);
            Config.SUPPLY_DROP_DAYS.set(2);
            Config.SOLDIER_DAMAGE.set(1.0);
            Config.COMMANDER_DAYS.set(4);
            Config.BUILD_COST.set(1.0);
            Config.MISSION_REWARD.set(1.0);
            Config.SPEC.save();
        }
        h.succeed();
    }

    /** In multiplayer: only the founder (or an operator) sets what an outpost sends; anyone may come back in there. */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "outposts")
    public static void onlyTheFounderCommandsAnOutpost(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Outposts.clear(level);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        ServerPlayer founder = h.makeMockServerPlayerInLevel(), other = h.makeMockServerPlayerInLevel();
        try {
            BlockPos stand = home.offset(5200, 0, 0);
            level.getChunk(stand);
            stand = new BlockPos(stand.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    stand.getX(), stand.getZ()), stand.getZ());
            var o = Outposts.buildNow(level, stand, Rotation.NONE);
            o.owner = founder.getUUID();
            Vec3 r = Vec3.atCenterOf(o.radio());
            other.teleportTo(r.x + 1, r.y, r.z);
            boolean op = other.hasPermissions(2) || level.getServer().isSingleplayerOwner(other.getGameProfile());
            OutpostPayloads.handle(other, new OutpostPayloads.Action(o.radio(), "focus:FUEL"));
            h.assertTrue(op || o.focus == Outposts.Focus.BALANCED, "someone else cannot change it");
            OutpostPayloads.handle(other, new OutpostPayloads.Action(o.radio(), "respawn"));
            h.assertTrue(OutpostPayloads.persisted(other).getInt(OutpostPayloads.RESPAWN_KEY) == o.id, "but may come back in there");
            founder.teleportTo(r.x + 1, r.y, r.z);
            OutpostPayloads.handle(founder, new OutpostPayloads.Action(o.radio(), "focus:FUEL"));
            h.assertTrue(o.focus == Outposts.Focus.FUEL, "the founder can");
        } finally {
            founder.discard();
            other.discard();
            Outposts.clear(level);
            FobManager.restoreBase(level, old);
        }
        h.succeed();
    }
}
