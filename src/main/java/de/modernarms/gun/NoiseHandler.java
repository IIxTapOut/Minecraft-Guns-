package de.modernarms.gun;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Gunfire and explosions are loud: hostile mobs in earshot walk over to investigate, and the ones close by go
 * straight for the shooter. A suppressor shrinks the radius to a few blocks, which is what makes it worth fitting.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class NoiseHandler {
    public static final String TAG = "modernarms_noise";
    /** How long a mob keeps walking towards a noise (ticks). */
    private static final int INVESTIGATE_TICKS = 600;
    /** How often an investigating mob looks at its path (ticks). */
    private static final int CHECK_EVERY = 10;
    /** Noises closer together than this (blocks) count as the same place: no new path. */
    private static final double SAME_SPOT = 8;

    private NoiseHandler() {}

    /** Hearing distance of a shot in blocks. */
    public static double shotRadius(GunStats st, boolean suppressed) {
        if (suppressed) return st.gunClass() == GunClass.PISTOL || st.gunClass() == GunClass.SMG ? 6 : 10;
        if (st.caliber() == Caliber.C50BMG) return 80;
        return switch (st.gunClass()) {
            case PISTOL, SMG -> 32;
            case SHOTGUN -> 40;
            case RIFLE -> 48;
            case LMG -> 56;
            case SNIPER -> 64;
            case LAUNCHER -> st.caliber() == Caliber.G40 ? 32 : 72;
        };
    }

    public static void gunshot(ServerLevel level, LivingEntity shooter, GunStats st, boolean suppressed) {
        de.modernarms.gear.Gear.fired(shooter);
        noise(level, shooter, shooter.getEyePosition(), shotRadius(st, suppressed));
        de.modernarms.world.Wildlife.shot(level, shooter, shooter.getEyePosition(), shotRadius(st, suppressed));
    }

    /**
     * Makes a noise at {@code pos}. Hostile mobs without a target within {@code radius} investigate it; within 40 %
     * of the radius they target the player who made it (if it is a player in survival).
     */
    public static void noise(ServerLevel level, LivingEntity source, Vec3 pos, double radius) {
        if (!Config.GUNSHOT_NOISE.get()) return;
        radius *= Config.NOISE_RANGE.get();
        if (radius <= 0) return;
        Player player = source instanceof Player p && !p.isCreative() && !p.isSpectator() ? p : null;
        double r2 = radius * radius;
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(radius),
                m -> m instanceof Enemy && !(m instanceof NeutralMob) && m.isAlive() && !m.isNoAi() && m != source)) {
            if (m.getTarget() != null) continue;
            double d2 = m.distanceToSqr(pos);
            if (d2 > r2) continue;
            if (player != null && d2 <= r2 * 0.16 && m.canAttack(player)) {
                m.setTarget(player);
                continue;
            }
            CompoundTag old = m.getPersistentData().getCompound(TAG);
            // already on its way to (nearly) the same spot: a burst of fire only keeps it going
            if (!old.isEmpty() && pos.distanceToSqr(old.getDouble("x"), old.getDouble("y"), old.getDouble("z")) < SAME_SPOT * SAME_SPOT) {
                old.putInt("t", INVESTIGATE_TICKS);
                continue;
            }
            CompoundTag t = new CompoundTag();
            t.putDouble("x", pos.x);
            t.putDouble("y", pos.y);
            t.putDouble("z", pos.z);
            t.putInt("t", INVESTIGATE_TICKS);
            // the path is found on the mob's own next check (spread over the ticks), not here for every mob at once
            t.putBoolean("new", true);
            m.getPersistentData().put(TAG, t);
        }
    }

    /**
     * Sets investigating mobs walking and keeps them at it (their idle goals would otherwise overwrite the path).
     * Each mob checks twice a second, on its own tick, so a firefight does not make every mob in earshot find a new
     * path on every shot.
     */
    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof Mob m) || m.level().isClientSide || ((m.tickCount + m.getId()) % CHECK_EVERY) != 0) return;
        CompoundTag data = m.getPersistentData();
        if (!data.contains(TAG)) return;
        CompoundTag t = data.getCompound(TAG);
        int left = t.getInt("t") - CHECK_EVERY;
        Vec3 pos = new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
        if (left <= 0 || m.getTarget() != null || m.distanceToSqr(pos) < 9) {
            data.remove(TAG);
            return;
        }
        t.putInt("t", left);
        if (t.getBoolean("new") || m.getNavigation().isDone()) {
            t.remove("new");
            m.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0);
        }
    }
}
