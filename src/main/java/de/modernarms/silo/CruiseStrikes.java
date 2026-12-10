package de.modernarms.silo;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.registry.ModParticles;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.world.Effects;
import de.modernarms.world.TerrainDamage;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * The part of a cruise missile's flight nobody sees, and what it does when it arrives. Once the missile is far from
 * the silo and out of everyone's sight it is only a point on its course and the time it will be back: shortly before,
 * the land round the target is loaded, and the missile reappears {@link CruiseMissileEntity#REENTRY} blocks short of
 * it, flying in at its cruise height - whoever waits there sees and hears it come.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class CruiseStrikes {
    /** Blast power of the warhead (a tactical missile has 7), its crater, how far it wrecks vehicles. */
    public static final float POWER = 18f;
    public static final double CRATER = 15, CRATER_POWER = 34, VEHICLE_REACH = 32;
    /** Damage to a vehicle at the point of impact, past its armour (less further out). */
    public static final float VEHICLE_DAMAGE = 900f;
    public static final int FRAGMENTS = 128;
    /** Size of the blast as the clients draw it (a mushroom from {@link de.modernarms.client.fx.ExplosionFx#MUSHROOM}). */
    public static final float FX_SIZE = 22f;
    /** Ticks before it is back that the land is loaded; how long to wait for it at most. */
    private static final int PRELOAD = 80, MAX_WAIT = 300;
    private static final TicketType<ChunkPos> STRIKE = TicketType.create("modernarms_cruise_strike", Comparator.comparingLong(ChunkPos::toLong), 100);

    private record Strike(ResourceKey<Level> dim, Vec3 target, @Nullable UUID owner, long back, float bearing, double height) {}

    private static final List<Strike> PENDING = new ArrayList<>();
    /** For the tests: warheads gone off so far, and where the last one did. */
    public static int impacts;
    @Nullable
    public static Vec3 lastImpact;
    public static long lastImpactTime;

    private CruiseStrikes() {}

    /** A missile goes out of sight: it will be back near `target` in `ticks`, flying on `bearing` at `height` over the land. */
    static void schedule(ServerLevel level, Vec3 target, @Nullable UUID owner, int ticks, float bearing, double height) {
        PENDING.add(new Strike(level.dimension(), target, owner, level.getGameTime() + ticks, bearing, Math.max(30, height)));
    }

    /** A missile back in the world, and when it should have arrived at the latest. */
    private record Watch(UUID missile, Strike strike) {}

    private static final List<Watch> WATCH = new ArrayList<>();
    /** Missiles that went off (or were unloaded and handed back): no longer watched. */
    private static final java.util.Set<UUID> DONE = new java.util.HashSet<>();
    /** Ticks a missile back in the world may take to arrive before its warhead goes off on the target anyway. */
    private static final int IN_TIME = (int) (CruiseMissileEntity.REENTRY / CruiseMissileEntity.CRUISE) * 4 + 200;

    /** Warheads whose missile the land unloaded under on the way in: they go off on the target next tick. */
    private static final List<Strike> LOST = new ArrayList<>();
    /** For the tests: how many went that way. */
    public static int lostOnTheWay;

    /** A missile on its way in was unloaded with the land (see {@link CruiseMissileEntity#remove}). */
    static void lost(ServerLevel level, Vec3 target, @Nullable UUID owner, UUID missile) {
        if (!WATCH.isEmpty()) DONE.add(missile);
        LOST.add(new Strike(level.dimension(), target, owner, level.getGameTime(), 0f, 0));
        lostOnTheWay++;
    }

    /** Missiles out of sight just now (for tests). */
    public static int pending() {
        return PENDING.size();
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (!LOST.isEmpty()) {
            List<Strike> lost = new ArrayList<>(LOST);
            LOST.clear();
            for (Strike s : lost) {
                ServerLevel level = server.getLevel(s.dim());
                if (level == null) continue;
                level.getChunk(BlockPos.containing(s.target()));
                impact(level, groundAt(level, s.target()), null, s.owner());
            }
        }
        for (Iterator<Watch> it = WATCH.iterator(); it.hasNext(); ) {
            Watch w = it.next();
            ServerLevel level = server.getLevel(w.strike().dim());
            if (level == null || DONE.remove(w.missile())) {
                it.remove();
                continue;
            }
            if (level.getGameTime() < w.strike().back()) continue;
            // not gone off in time: hanging somewhere the land is not simulated
            it.remove();
            net.minecraft.world.entity.Entity m = level.getEntity(w.missile());
            if (m != null) m.discard();
            lostOnTheWay++;
            level.getChunk(BlockPos.containing(w.strike().target()));
            impact(level, groundAt(level, w.strike().target()), null, w.strike().owner());
        }
        if (PENDING.isEmpty()) return;
        for (Iterator<Strike> it = PENDING.iterator(); it.hasNext(); ) {
            Strike s = it.next();
            ServerLevel level = server.getLevel(s.dim());
            if (level == null) {
                it.remove();
                continue;
            }
            long now = level.getGameTime();
            if (now < s.back() - PRELOAD) continue;
            Vec3 dir = Vec3.directionFromRotation(0, s.bearing());
            Vec3 at = s.target().subtract(dir.scale(CruiseMissileEntity.REENTRY));
            BlockPos a = BlockPos.containing(at), t = BlockPos.containing(s.target());
            if (now % 20 == 0 || now == s.back() - PRELOAD) {
                ChunkPos ca = new ChunkPos(a), ct = new ChunkPos(t);
                level.getChunkSource().addRegionTicket(STRIKE, ca, 3, ca);
                level.getChunkSource().addRegionTicket(STRIKE, ct, 3, ct);
                // and the land in between, so that it is there (generated, if nobody has been there, and simulated) when it flies over
                for (int d = 32; d < CruiseMissileEntity.REENTRY; d += 32) {
                    ChunkPos cp = new ChunkPos(BlockPos.containing(at.add(dir.scale(d))));
                    level.getChunkSource().addRegionTicket(STRIKE, cp, 2, cp);
                }
            }
            if (now < s.back()) continue;
            boolean ready = level.isPositionEntityTicking(a) && level.isPositionEntityTicking(t);
            if (!ready && now < s.back() + MAX_WAIT) continue;
            it.remove();
            if (!ready) {
                // the land never came to life (a busy server): the warhead goes off where it was aimed all the same
                level.getChunk(t);
                impact(level, groundAt(level, s.target()), null, s.owner());
                continue;
            }
            double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, a.getX(), a.getZ());
            Vec3 from = new Vec3(at.x, Math.max(ground, groundAt(level, s.target()).y) + s.height(), at.z);
            CruiseMissileEntity m = CruiseMissileEntity.reentry(level, from, s.target(), dir.scale(CruiseMissileEntity.CRUISE), s.owner());
            level.addFreshEntity(m);
            // watched until it goes off: should the land ahead of it fall behind (a server that is far behind), it
            // would hang where the simulation ends - then its warhead goes off on the target all the same
            WATCH.add(new Watch(m.getUUID(), new Strike(s.dim(), s.target(), s.owner(), now + IN_TIME, s.bearing(), s.height())));
        }
    }

    static Vec3 groundAt(ServerLevel level, Vec3 p) {
        int x = Mth.floor(p.x), z = Mth.floor(p.z);
        return new Vec3(p.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), p.z);
    }

    /**
     * The warhead goes off at c: the biggest blast in the arsenal, a deep crater, vehicles nearby wrecked past their
     * armour, a shower of fragments, fires round the point, a mushroom of fire and smoke, a bang heard far off.
     */
    public static void impact(ServerLevel sl, Vec3 c, @Nullable Entity source, @Nullable UUID owner) {
        impacts++;
        if (source instanceof CruiseMissileEntity && !WATCH.isEmpty()) DONE.add(source.getUUID());
        lastImpact = c;
        lastImpactTime = sl.getGameTime();
        long t0 = System.nanoTime();
        ServerPlayer shooter = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        LivingEntity by = shooter;
        sl.explode(source, null, null, c.x, c.y, c.z, POWER, false, Level.ExplosionInteraction.NONE,
                ModParticles.FIREBALL.get(), ModParticles.FIREBALL.get(), ModSounds.GRENADE_EXPLOSION);
        Effects.explosion(sl, c, FX_SIZE);
        int blocks = TerrainDamage.crater(sl, c, CRATER, CRATER_POWER, source, by);
        for (VehicleEntity v : sl.getEntitiesOfClass(VehicleEntity.class, new AABB(c, c).inflate(VEHICLE_REACH))) {
            double d = v.getBoundingBox().getCenter().distanceTo(c);
            double f = 1 - d / VEHICLE_REACH;
            if (f > 0) v.chargeHit(source, by, (float) (VEHICLE_DAMAGE * f * f + 40 * f), false);
            ModernArms.LOGGER.debug("cruise missile: {} {} blocks off, {} left", v.type.id, Math.round(d), v.getHealth());
        }
        var r = sl.random;
        for (int i = 0; i < FRAGMENTS; i++) {
            double y = r.nextDouble() * 1.2 - 0.2;
            double rr = Math.sqrt(Math.max(0, 1 - y * y));
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 dir = new Vec3(Math.cos(a) * rr, y, Math.sin(a) * rr);
            BulletEntity frag = new BulletEntity(sl, by, 6f, 0.3f, 1f, 4f, 0.05f);
            frag.setDiameter(5f);
            frag.setFragment(14);
            frag.launch(c.add(dir.scale(0.3)), dir, 380f + r.nextFloat() * 220f);
            sl.addFreshEntity(frag);
        }
        if (TerrainDamage.mode(sl, by) == TerrainDamage.Mode.FULL) {
            // burning wreckage round the crater
            for (int i = 0; i < 60; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 5 + r.nextDouble() * 17;
                int x = Mth.floor(c.x + Math.cos(a) * d), z = Mth.floor(c.z + Math.sin(a) * d);
                BlockPos top = new BlockPos(x, sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                if (sl.isEmptyBlock(top) && BaseFireBlock.canBePlacedAt(sl, top, net.minecraft.core.Direction.UP))
                    sl.setBlockAndUpdate(top, BaseFireBlock.getState(sl, top));
            }
        }
        sl.playSound(null, c.x, c.y, c.z, ModSounds.CRUISE_IMPACT.get(), SoundSource.NEUTRAL, 32f, 0.9f + r.nextFloat() * 0.1f);
        for (ServerPlayer p : sl.players()) {
            double d = p.position().distanceTo(c);
            if (d < 300 || d > 3000) continue;
            // far off: a deep thud from that direction, a moment later
            Vec3 at = p.getEyePosition().add(c.subtract(p.getEyePosition()).normalize().scale(24));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(ModSounds.CRUISE_FAR, SoundSource.NEUTRAL,
                    at.x, at.y, at.z, (float) Mth.clamp(2.2 - d / 1500, 0.4, 2), 1f, r.nextLong()));
        }
        de.modernarms.gun.NoiseHandler.noise(sl, by, c, 320);
        if (shooter != null)
            shooter.displayClientMessage(Component.translatable("message.modernarms.silo.impact", Mth.floor(c.x), Mth.floor(c.z),
                    Math.round(shooter.position().distanceTo(c))).withStyle(ChatFormatting.GOLD), false);
        ModernArms.LOGGER.info("cruise missile impact at {} {} {}: {} blocks, {} ms", Mth.floor(c.x), Mth.floor(c.y), Mth.floor(c.z),
                blocks, (System.nanoTime() - t0) / 1_000_000);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        PENDING.clear();
        WATCH.clear();
        DONE.clear();
        LOST.clear();
    }
}
