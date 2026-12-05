package de.modernarms.supply;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Airdrops: every couple of in-game days a transport plane drops a crate under a parachute somewhere near a player
 * (or where a signal flare was fired). The crate lands with red signal smoke; often a mercenary team goes for it too.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class SupplyDrops {
    public static final String NEXT_TAG = "modernarms_next_drop";
    public static final int DROP_HEIGHT = 70;
    private record Pending(ServerLevel level, BlockPos target, long at, boolean contested) {}
    private static final List<Pending> PENDING = new ArrayList<>();

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        for (Pending p : new ArrayList<>(PENDING)) {
            if (p.level == level && now >= p.at) {
                PENDING.remove(p);
                drop(level, p.target, p.contested);
            }
        }
        if (level.dimension() != Level.OVERWORLD || now % 200 != 0 || !Config.SUPPLY_DROPS.get()) return;
        long days = Config.SUPPLY_DROP_DAYS.get();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            var data = p.getPersistentData();
            long next = data.getLong(NEXT_TAG);
            if (next == 0) {
                data.putLong(NEXT_TAG, now + 24000L * days / 2 + level.random.nextInt(12000));
                continue;
            }
            if (now < next) continue;
            data.putLong(NEXT_TAG, now + 24000L * days + level.random.nextInt(24000));
            double a = level.random.nextDouble() * Math.PI * 2, d = 50 + level.random.nextInt(60);
            BlockPos target = p.blockPosition().offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
            schedule(level, target, 0, level.getDifficulty() != Difficulty.PEACEFUL && level.random.nextFloat() < 0.5f);
        }
    }

    /** Announces the plane now and drops the crate after {@code delay} ticks. */
    public static void schedule(ServerLevel level, BlockPos target, int delay, boolean contested) {
        PENDING.add(new Pending(level, target, level.getGameTime() + delay, contested));
        for (ServerPlayer p : level.players()) {
            if (!p.blockPosition().closerThan(target, 400)) continue;
            int dx = target.getX() - p.getBlockX(), dz = target.getZ() - p.getBlockZ();
            String dir = direction(dx, dz);
            p.displayClientMessage(Component.translatable("event.modernarms.supply_drop",
                    target.getX(), target.getZ(), (int) Math.sqrt(dx * dx + dz * dz), Component.translatable("direction.modernarms." + dir))
                    .withStyle(ChatFormatting.GOLD), false);
            level.playSound(null, p.getX(), p.getY() + 20, p.getZ(), ModSounds.PLANE.get(), SoundSource.AMBIENT, 4f, 1f);
        }
    }

    static String direction(int dx, int dz) {
        double deg = (Math.toDegrees(Math.atan2(dx, -dz)) + 360) % 360;   // 0 = north
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return names[(int) Math.round(deg / 45) % 8];
    }

    public static SupplyDropEntity drop(ServerLevel level, BlockPos target, boolean contested) {
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, target);
        SupplyDropEntity e = ModEntities.SUPPLY_DROP.get().create(level);
        if (e == null) return null;
        e.moveTo(ground.getX() + 0.5, Math.min(level.getMaxBuildHeight() - 4, ground.getY() + DROP_HEIGHT), ground.getZ() + 0.5, 0, 0);
        e.setContested(contested);
        level.addFreshEntity(e);
        return e;
    }

    /** Two to four mercenaries move in on the crate from 25-35 blocks away. */
    public static void sendContestingSquad(ServerLevel level, BlockPos crate) {
        var rnd = level.random;
        double a = rnd.nextDouble() * Math.PI * 2, d = 25 + rnd.nextInt(10);
        BlockPos base = crate.offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
        int n = 2 + rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.offset(rnd.nextInt(5) - 2, 0, rnd.nextInt(5) - 2));
            MercenaryEntity m = ModEntities.MERCENARY.get().create(level);
            if (m == null) continue;
            m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rnd.nextFloat() * 360, 0);
            if (i == 0) m.setRole(MercenaryRole.OFFICER);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            m.setRaidCenter(crate);
            level.addFreshEntity(m);
        }
    }

    private SupplyDrops() {}
}
