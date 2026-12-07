package de.modernarms.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The out-of-sight part of a tactical missile's flight. Once the boost has carried it up into the clouds the missile
 * itself is gone; what is left is the point it will come down on and when. Shortly before that the land around the
 * point is loaded, and the warhead comes down out of the sky there on a steep, straight dive - from the direction of
 * the launcher - so whoever stands nearby sees and hears it come.
 * <p>
 * Nothing is steered: the impact point (target plus scatter) was fixed at launch.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class LongRangeStrikes {
    /** How high above the impact point the warhead reappears, its speed on the way down and the dive angle. */
    public static final double DIVE_HEIGHT = 150, DIVE_SPEED = 5.0, DIVE_ANGLE = 76;
    /** Ticks before the dive that the land around the impact point is loaded. */
    private static final int PRELOAD = 60;
    /** Gives up waiting for the land to load after this long and lets the warhead fall anyway. */
    private static final int MAX_WAIT = 300;
    private static final TicketType<ChunkPos> STRIKE = TicketType.create("modernarms_strike", Comparator.comparingLong(ChunkPos::toLong), 100);

    private record Strike(ResourceKey<Level> dim, Vec3 at, UUID owner, long dive, float bearing) {}

    private static final List<Strike> PENDING = new ArrayList<>();

    private LongRangeStrikes() {}

    /**
     * Total flight time in ticks for a given distance: boost, then a fast arc through the upper air, then the dive.
     * About 7 seconds at the shortest range and 20 at the longest.
     */
    public static int flightTicks(double distance) {
        return ShellEntity.BOOST_TICKS + cruiseTicks(distance) + diveTicks();
    }

    static int cruiseTicks(double distance) {
        return (int) Math.round(80 + distance * 0.11);
    }

    static int diveTicks() {
        double path = DIVE_HEIGHT / Math.sin(Math.toRadians(DIVE_ANGLE));
        return (int) Math.ceil(path / DIVE_SPEED);
    }

    /** Called when the boost is over: the missile comes down at `at` after `cruise` ticks plus the dive. */
    static void schedule(ServerLevel level, Vec3 at, Entity owner, int cruise, float bearing) {
        PENDING.add(new Strike(level.dimension(), at, owner == null ? null : owner.getUUID(),
                level.getGameTime() + cruise, bearing));
    }

    /** Strikes still in the air (for tests). */
    public static int pending() {
        return PENDING.size();
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (PENDING.isEmpty()) return;
        MinecraftServer server = e.getServer();
        for (Iterator<Strike> it = PENDING.iterator(); it.hasNext(); ) {
            Strike s = it.next();
            ServerLevel level = server.getLevel(s.dim());
            if (level == null) {
                it.remove();
                continue;
            }
            long now = level.getGameTime();
            if (now < s.dive() - PRELOAD) continue;
            Vec3 start = diveStart(s);
            BlockPos impact = BlockPos.containing(s.at());
            if (now % 20 == 0 || now == s.dive() - PRELOAD) {
                // keep the impact area and the start of the dive loaded until the warhead is down
                ChunkPos a = new ChunkPos(impact), b = new ChunkPos(BlockPos.containing(start));
                level.getChunkSource().addRegionTicket(STRIKE, a, 3, a);
                level.getChunkSource().addRegionTicket(STRIKE, b, 3, b);
            }
            if (now < s.dive()) continue;
            boolean ready = level.isPositionEntityTicking(impact) && level.isPositionEntityTicking(BlockPos.containing(start));
            if (!ready && now < s.dive() + MAX_WAIT) continue;
            it.remove();
            dive(level, s, start, ready);
        }
    }

    /** Where the warhead reappears: high above the impact point, a little back towards the launcher. */
    private static Vec3 diveStart(Strike s) {
        double back = DIVE_HEIGHT / Math.tan(Math.toRadians(DIVE_ANGLE));
        Vec3 dir = Vec3.directionFromRotation(0, s.bearing());
        return s.at().add(dir.scale(-back)).add(0, DIVE_HEIGHT, 0);
    }

    private static void dive(ServerLevel level, Strike s, Vec3 start, boolean ready) {
        // the ground under the scattered point (it may not have been loaded when the missile was launched)
        Vec3 at = s.at();
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
        if (ground > level.getMinBuildHeight()) at = new Vec3(at.x, ground, at.z);
        start = at.add(start.subtract(s.at()));
        Entity owner = s.owner() == null ? null : level.getEntity(s.owner());
        if (owner == null && s.owner() != null) owner = level.getServer().getPlayerList().getPlayer(s.owner());
        Vec3 vel = at.subtract(start).normalize().scale(DIVE_SPEED);
        ShellEntity warhead = new ShellEntity(level, owner instanceof LivingEntity le ? le : null, ShellEntity.Kind.BALLISTIC, start, vel);
        if (!ready) {
            // the land never came to life in time (a busy server): a warhead dropped into it would hang in the air
            // for good, so it goes off on the spot instead - if the ground there is loaded at all
            if (level.hasChunkAt(BlockPos.containing(at))) warhead.detonateNow(at);
            return;
        }
        level.addFreshEntity(warhead);
        // a rising howl where it is going to land, for the last seconds
        level.playSound(null, at.x, at.y + 8, at.z, ModSounds.MORTAR_WHISTLE.get(), SoundSource.NEUTRAL, 8f, 0.5f);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        PENDING.clear();
    }
}
