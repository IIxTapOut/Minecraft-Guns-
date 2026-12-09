package de.modernarms.entity;

import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunClass;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.gun.GunStats;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A mob that fights with one of the mod's guns (mercenaries, soldiers). {@link GunAttackGoal} drives it; the mob says
 * how far it likes to fight from, how long its bursts are, and whether it may leave its post.
 */
public interface ArmedMob {
    PathfinderMob self();

    @Nullable
    default GunStats gun() {
        return GunHelper.stats(self().getMainHandItem());
    }

    int ammo();

    void setAmmo(int n);

    int grenades();

    void setGrenades(int n);

    /** Fires one shot (all pellets) at the target. */
    void shoot(LivingEntity target, boolean moving);

    /** Preferred distance to the target: {closest, farthest}. */
    float[] band(GunStats st);

    /** Waits for a steady aim (and glints) before firing, fights from far away. */
    default boolean sniper() {
        return false;
    }

    /** Rounds in a burst from an automatic weapon. */
    default int burst(RandomSource rnd) {
        return 3 + rnd.nextInt(4);
    }

    /** First sight of a new target (an officer radios it around). */
    default void engaged(LivingEntity target) {
    }

    /** A post the mob must not stray far from while fighting (null: free to chase). */
    @Nullable
    default Vec3 post() {
        return null;
    }

    /** How far it may move from its post in a fight (a guard on a tower stays where it stands). */
    default double postRadius() {
        return GunAttackGoal.POST_RADIUS;
    }

    /** Ducks behind cover while reloading. */
    default boolean takesCover() {
        return false;
    }

    /** Whether a grenade may land here (soldiers do not throw at their own people). */
    default boolean mayGrenade(Vec3 at) {
        return true;
    }

    default SoundSource soundSource() {
        return SoundSource.HOSTILE;
    }

    default void sound(SoundEvent s, float pitch) {
        PathfinderMob m = self();
        m.level().playSound(null, m.getX(), m.getY(), m.getZ(), s, soundSource(), 0.8f, pitch);
    }

    /**
     * The shot itself: aim error, pellets, sound and muzzle flash. Returns false without a gun.
     *
     * @param spread aim error in degrees (before the pellet spread)
     */
    static boolean fire(PathfinderMob mob, LivingEntity target, float spread, float damageFactor, boolean suppressive) {
        return fireAt(mob, target.getEyePosition().add(0, -0.35, 0), spread, damageFactor, suppressive, true);
    }

    /** Fires one shot (all pellets) at a point; brass: the cases fall where the shooter stands. */
    static boolean fireAt(PathfinderMob mob, Vec3 aim, float spread, float damageFactor, boolean suppressive, boolean brass) {
        GunStats st = GunHelper.stats(mob.getMainHandItem());
        if (st == null || !(mob.level() instanceof ServerLevel sl)) return false;
        ItemStack stack = mob.getMainHandItem();
        GunData d = GunHelper.data(stack);
        RandomSource rnd = mob.getRandom();
        Vec3 eye = mob.getEyePosition();
        Vec3 look = aim.subtract(eye).normalize();
        if (st.gunClass() == GunClass.SHOTGUN) spread = Math.max(spread, st.adsSpread());
        float damage = GunHelper.damage(st, d) * damageFactor;
        for (int i = 0; i < Math.max(1, st.pellets()); i++) {
            Vec3 dir = GunServerHandler.applySpread(look, st.pellets() > 1 ? st.adsSpread() + 1.5f : spread, rnd);
            if (st.pellets() > 1 && i == 0) dir = GunServerHandler.applySpread(look, spread * 0.5f, rnd);
            BulletEntity b = new BulletEntity(sl, mob, damage, st.armorPenetration(), st.headshotMultiplier(), st.effectiveRange(), st.knockback());
            b.setDiameter(st.caliber().diameterMm());
            if (suppressive) b.setSuppressive();
            b.launch(eye.add(look.scale(0.6)), dir, st.muzzleVelocity());
            sl.addFreshEntity(b);
        }
        boolean quiet = de.modernarms.gun.GunHelper.suppressed(st, d);
        SoundEvent sound = quiet ? (st.gunClass() == GunClass.PISTOL || st.gunClass() == GunClass.SMG
                ? ModSounds.SUPPRESSED_PISTOL.get() : ModSounds.SUPPRESSED_RIFLE.get()) : ModSounds.shot(st);
        GunServerHandler.playShotSound(sl, mob, st, sound, quiet ? 1f : st.soundVolume(), quiet, 0.96f + rnd.nextFloat() * 0.08f);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 muzzle = eye.add(look.scale(1.1)).add(right.scale(0.3)).add(0, -0.25, 0);
        if (!quiet) sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.02, 0.02, 0.02, 0.005);
        sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.03, 0.03, 0.03, 0.01);
        // after a firefight the brass lies where the shooters stood
        if (brass) de.modernarms.reload.Reloading.eject(sl, mob, st.caliber(), eye.add(right.scale(0.3)).add(0, -0.3, 0),
                right.scale(0.15).add(0, 0.12, 0), 0.35f);
        return true;
    }

    /** Lobs a frag grenade so it lands near the given point. */
    static void lob(PathfinderMob mob, Vec3 at, SoundSource src) {
        lob(mob, at, src, GrenadeEntity.Kind.FRAG);
    }

    /** Lobs a grenade of the given kind so it lands near the given point. */
    static void lob(PathfinderMob mob, Vec3 at, SoundSource src, GrenadeEntity.Kind kind) {
        if (!(mob.level() instanceof ServerLevel sl)) return;
        GrenadeEntity g = new GrenadeEntity(sl, mob, kind, kind == GrenadeEntity.Kind.SMOKE ? 20 : 45 + mob.getRandom().nextInt(20));
        Vec3 from = mob.getEyePosition().add(0, -0.1, 0);
        g.setPos(from.x, from.y, from.z);
        Vec3 d = at.subtract(from);
        double horiz = d.horizontalDistance();
        int t = Mth.clamp((int) (horiz * 1.6), 12, 34);
        double drag = (1 - Math.pow(0.985, t)) / 0.015;
        double vy = (d.y + 0.025 * t * (t + 1)) / t;
        g.setDeltaMovement(d.x / drag, vy, d.z / drag);
        sl.addFreshEntity(g);
        mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), ModSounds.GRENADE_PIN.get(), src, 0.8f, 1f);
        mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.SNOWBALL_THROW, src, 0.6f, 0.6f);
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }
}
