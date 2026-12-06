package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.base.FlagBlock;
import de.modernarms.base.FlagBlockEntity;
import de.modernarms.base.FlagPoleBlock;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Flag points: raised by whoever holds the ground, hauled down by the enemy, counter-attacked. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class FlagGameTests {
    private static final String RANGE = "range";

    private static FlagBlockEntity flag(GameTestHelper h, BlockPos rel) {
        h.setBlock(rel, ModBlocks.FLAG.get().defaultBlockState());
        BlockPos pos = h.absolutePos(rel);
        FlagBlock.raisePole(h.getLevel(), pos, h.getLevel().getBlockState(pos));
        return (FlagBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    private static MercenaryEntity merc(GameTestHelper h, Vec3 rel) {
        MercenaryEntity m = ModEntities.MERCENARY.get().create(h.getLevel());
        Vec3 a = h.absoluteVec(rel);
        m.moveTo(a.x, a.y, a.z, 0f, 0f);
        m.setRole(MercenaryRole.RIFLEMAN);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /** Which segment the flag flies on, and whose it is. */
    private static String cloth(GameTestHelper h, FlagBlockEntity be) {
        for (int i = 1; i <= FlagBlock.HEIGHT; i++) {
            BlockState s = h.getLevel().getBlockState(be.getBlockPos().above(i));
            if (s.getBlock() instanceof FlagPoleBlock && s.getValue(FlagPoleBlock.CLOTH) != FlagPoleBlock.Cloth.NONE)
                return i + ":" + s.getValue(FlagPoleBlock.CLOTH).getSerializedName();
        }
        return "none";
    }

    /** A player alone at a neutral pole raises the flag to the top, and may come back here after a death. */
    @GameTest(template = RANGE, timeoutTicks = 400, batch = "flag_raise", skyAccess = true)
    public static void playerRaisesTheFlag(GameTestHelper h) {
        FlagBlockEntity be = flag(h, new BlockPos(4, 2, 6));
        h.assertTrue(cloth(h, be).equals("1:neutral"), "a white flag at the foot: " + cloth(h, be));
        ServerPlayer p = player(h, new Vec3(6.5, 2, 6.5));
        h.runAfterDelay(140, () -> {
            h.assertTrue(be.progress() > 0.3f && be.progress() < 1f, "on the way up: " + be.progress());
            String c = cloth(h, be);
            h.assertTrue(c.endsWith("players") && !c.startsWith("1") && !c.startsWith("5"), "half way up: " + c);
        });
        h.runAfterDelay(320, () -> {
            h.assertTrue(be.owner() == FlagBlockEntity.PLAYERS, "taken: " + be.owner() + " " + be.progress());
            h.assertTrue(cloth(h, be).equals("5:players"), "at the top: " + cloth(h, be));
            be.use(h.getLevel(), p);
            h.assertTrue(p.getRespawnPosition() != null && p.getRespawnPosition().closerThan(be.getBlockPos(), 3), "respawn here: " + p.getRespawnPosition());
            p.discard();
            h.succeed();
        });
    }

    /** Mercenaries alone at a held pole haul the flag down; with a player there too it is contested and stays put. */
    @GameTest(template = RANGE, timeoutTicks = 400, batch = "flag_lose", skyAccess = true)
    public static void mercenariesHaulTheFlagDown(GameTestHelper h) {
        FlagBlockEntity be = flag(h, new BlockPos(4, 2, 6));
        be.setOwner(FlagBlockEntity.PLAYERS);
        MercenaryEntity m = merc(h, new Vec3(6.5, 2, 6.5));
        float[] mark = {0};
        h.runAfterDelay(100, () -> {
            h.assertTrue(be.progress() < 0.8f && be.owner() == FlagBlockEntity.PLAYERS, "coming down: " + be.progress());
            mark[0] = be.progress();
            player(h, new Vec3(2.5, 2, 6.5));
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(Math.abs(be.progress() - mark[0]) < 0.001f, "contested: " + be.progress() + " / " + mark[0]);
            for (ServerPlayer p : h.getLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(be.getBlockPos()).inflate(12))) p.discard();
        });
        h.runAfterDelay(380, () -> {
            h.assertTrue(be.owner() != FlagBlockEntity.PLAYERS, "lost: " + be.owner() + " " + be.progress());
            h.assertTrue(be.progress() < 0f && cloth(h, be).endsWith("mercenaries"), "their flag going up: " + cloth(h, be));
            m.discard();
            h.succeed();
        });
    }

    /** A held point with a player about draws a counter-attack: mercenaries out in the open, making for the flag. */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "flag_attack", skyAccess = true)
    public static void heldFlagIsCounterAttacked(GameTestHelper h) {
        FlagBlockEntity be = flag(h, new BlockPos(4, 2, 6));
        Vec3 c = Vec3.atCenterOf(be.getBlockPos());
        var forced = GroundVehicleGameTests.forceChunks(h, c, 4);
        be.setOwner(FlagBlockEntity.PLAYERS);
        ServerPlayer p = player(h, new Vec3(4.5, 2, 3.5));
        be.attackNow();
        h.runAfterDelay(30, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            var raiders = h.getLevel().getEntitiesOfClass(MercenaryEntity.class, new AABB(be.getBlockPos()).inflate(64),
                    m -> be.getBlockPos().equals(m.raidCenter()));
            h.assertTrue(raiders.size() >= 3, "a squad: " + raiders.size());
            for (MercenaryEntity m : raiders) {
                double d = Math.hypot(m.getX() - c.x, m.getZ() - c.z);
                h.assertTrue(d > 35 && d < 60, "from out in the open: " + d);
                m.discard();
            }
            h.assertTrue(be.waves() == 1, "one wave");
            p.discard();
            h.succeed();
        });
    }
}
