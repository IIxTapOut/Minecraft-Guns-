package de.modernarms.entity;

import de.modernarms.gun.FireMode;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Ranged combat with a gun: distance keeping, strafing, line-of-sight checks, a short reaction time, bursts, reloads
 * and the occasional grenade. Mobs with a post stay near it; mobs that take cover duck out of sight to reload.
 */
public class GunAttackGoal extends Goal {
    /** How far a mob with a post may move away from it. */
    public static final double POST_RADIUS = 5.0;
    private final ArmedMob armed;
    private final PathfinderMob mob;
    private LivingEntity target;
    private int seeTime, unseenTime, cooldown, burstLeft, reload, reloadTotal, grenadeCooldown, strafeTime;
    /** Under fire: ticks still keeping low after the last near miss, running for cover, until it may look again. */
    private int keepLow, coverRun, coverCooldown;
    /** Each fighter carries one smoke grenade per fight, for when it is pinned down in the open. */
    private boolean smokeUsed;
    /** Ticks a pinned-down mob keeps low after the last round cracked past. */
    public static final int KEEP_LOW = 40;
    private boolean strafeLeft, strafeBack;
    /** Flanking: where it is heading to get a shot at a target that hides from the rest, ticks left, and when it may try again. */
    @org.jetbrains.annotations.Nullable
    private Vec3 flankTo;
    private int flankTime, flankCooldown;
    /** When it was last hurt (to dive for cover after a hit). */
    private int lastHurt;
    /** Out of sight this long (ticks) while a friend fights the same target: one of them works round its flank. */
    public static final int FLANK_AFTER = 12;
    /** While a friend flanks, the others hold the front this long (ticks of not seeing the target) before closing in. */
    public static final int HOLD_FRONT = 140;
    /** One flanker per target at a time. */
    private static final java.util.Map<LivingEntity, PathfinderMob> FLANKERS = new java.util.WeakHashMap<>();

    public GunAttackGoal(ArmedMob armed) {
        this.armed = armed;
        this.mob = armed.self();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive() && armed.gun() != null && usable();
    }

    /** A rider fights from an open seat only (not from inside a hull, not from a gun station). */
    private boolean usable() {
        if (!(mob.getVehicle() instanceof de.modernarms.vehicle.VehicleEntity v)) return !mob.isPassenger();
        return !v.enclosed(mob) && v.gunner() != mob;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        target = mob.getTarget();
        if (target != null) armed.engaged(target);
        mob.setAggressive(true);
        cooldown = 12 + mob.getRandom().nextInt(10); // reaction time
        smokeUsed = false;
        grenadeCooldown = 60;
    }

    @Override
    public void stop() {
        endFlank();
        crouch(false);
        keepLow = coverRun = 0;
        mob.setAggressive(false);
        mob.getMoveControl().strafe(0, 0);
        mob.getNavigation().stop();
        seeTime = unseenTime = 0;
        target = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /** The reload in progress (ticks left), for tests and the cover logic. */
    public int reloading() {
        return reload;
    }

    @Override
    public void tick() {
        target = mob.getTarget();
        GunStats st = armed.gun();
        if (target == null || st == null) return;
        double dist = mob.distanceTo(target);
        boolean sees = mob.getSensing().hasLineOfSight(target);
        if (sees) {
            seeTime++;
            unseenTime = 0;
        } else {
            seeTime = 0;
            unseenTime++;
        }
        float[] band = armed.band(st);
        mob.getLookControl().setLookAt(target, 30f, 30f);
        // under fire: keep low, and when it gets heavy, dash for cover before fighting on
        int pinned = de.modernarms.infantry.Infantry.suppression(mob);
        if (pinned >= 0) keepLow = KEEP_LOW;
        else if (keepLow > 0) keepLow--;
        crouch(keepLow > 0 && !mob.isPassenger() && coverRun <= 0);
        if (coverCooldown > 0) coverCooldown--;
        if (coverRun > 0) coverRun--;
        if (pinned >= 1 && coverCooldown <= 0 && coverRun <= 0 && !mob.isPassenger()) {
            coverCooldown = 120 + mob.getRandom().nextInt(60);
            if (seekCover()) coverRun = 30;
            else if (pinned >= 2 && !smokeUsed && dist > 6) {
                // pinned down in the open: smoke between us, then fall back through it
                smokeUsed = true;
                Vec3 to = target.position().subtract(mob.position());
                ArmedMob.lob(mob, mob.position().add(to.normalize().scale(Math.min(8, dist * 0.35))), armed.soundSource(),
                        GrenadeEntity.Kind.SMOKE);
                cooldown = Math.max(cooldown, 15);
            }
        }
        // hit while fighting in the open: off the line of fire first, then fight on
        if (mob.getLastHurtByMobTimestamp() != lastHurt) {
            lastHurt = mob.getLastHurtByMobTimestamp();
            if (mob.tickCount - lastHurt < 2 && coverCooldown <= 0 && coverRun <= 0 && flankTo == null && !mob.isPassenger()
                    && armed.takesCover() && mob.getHealth() < mob.getMaxHealth() * 0.7f) {
                coverCooldown = 100 + mob.getRandom().nextInt(60);
                if (seekCover()) coverRun = 30;
            }
        }
        if (flankCooldown > 0) flankCooldown--;
        if (flank(sees, dist)) {
            // working round the side: no shooting from the hip on the run, it fires once it has the target in view
        } else if (!mob.isPassenger() && reload <= 0 && coverRun <= 0) move(dist, sees, band);
        if (coverRun > 0 && mob.getNavigation().isDone()) coverRun = 0;

        // grenade: flush out a target hiding behind cover, or now and then at a group
        if (grenadeCooldown > 0) grenadeCooldown--;
        if (armed.grenades() > 0 && grenadeCooldown <= 0 && dist > 6 && dist < 18
                && (unseenTime > 30 || (sees && mob.getRandom().nextInt(300) == 0)) && armed.mayGrenade(target.position())) {
            armed.setGrenades(armed.grenades() - 1);
            ArmedMob.lob(mob, target.position(), armed.soundSource());
            grenadeCooldown = 200 + mob.getRandom().nextInt(200);
            cooldown = Math.max(cooldown, 15);
        }

        // reloading
        if (reload > 0) {
            reload--;
            if (st.singleShellReload()) {
                if (reload % 12 == 0 && armed.ammo() < st.magazine()) {
                    armed.setAmmo(armed.ammo() + 1);
                    armed.sound(ModSounds.SHELL_INSERT.get(), 1f);
                }
                if (armed.ammo() >= st.magazine()) reload = 0;
                if (reload == 0 && st.pumpAction()) armed.sound(ModSounds.PUMP.get(), 1f);
            } else {
                if (reload == reloadTotal / 2) armed.sound(st.breakAction() ? ModSounds.SHELL_INSERT.get() : ModSounds.MAG_IN.get(), 1f);
                if (reload == 0) {
                    armed.setAmmo(GunHelper.capacity(st, GunHelper.data(mob.getMainHandItem())));
                    armed.sound(st.breakAction() ? ModSounds.BREAK_CLOSE.get()
                            : st.boltAction() ? ModSounds.BOLT.get() : ModSounds.CHARGE.get(), 1f);
                }
            }
            return;
        }
        if (armed.ammo() <= 0) {
            reloadTotal = reload = st.singleShellReload() ? 12 * st.magazine() : st.reloadTicks() + 10;
            if (!st.singleShellReload()) armed.sound(st.breakAction() ? ModSounds.BREAK_OPEN.get() : ModSounds.MAG_OUT.get(), 1f);
            burstLeft = 0;
            if (armed.takesCover() && sees && !mob.isPassenger()) seekCover();
            return;
        }

        // firing
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        boolean sniper = armed.sniper();
        if (sniper && sees && seeTime < 30 && seeTime % 6 == 0 && mob.level() instanceof ServerLevel sl) {
            // scope glint: the tell that someone is lining up a shot
            Vec3 g = mob.getEyePosition().add(target.getEyePosition().subtract(mob.getEyePosition()).normalize().scale(0.5));
            sl.sendParticles(ParticleTypes.END_ROD, g.x, g.y, g.z, 1, 0, 0, 0, 0);
        }
        double maxRange = sniper ? 72 : Math.min(40, st.effectiveRange() * 1.4);
        if (!sees || seeTime < (sniper ? 30 : 5) || dist > maxRange) return;
        boolean moving = mob.getDeltaMovement().horizontalDistanceSqr() > 0.002;
        armed.shoot(target, moving);
        int interval = Math.max(2, Math.round(1200f / st.rpm()));
        boolean auto = st.fireModes().contains(FireMode.AUTO);
        if (auto) {
            if (burstLeft <= 0) burstLeft = armed.burst(mob.getRandom());
            burstLeft--;
            cooldown = burstLeft > 0 ? interval : 14 + mob.getRandom().nextInt(16);
            // pinned down: shorter bursts, longer pauses with the head down
            if (pinned >= 2) {
                burstLeft = Math.min(burstLeft, 1);
                if (burstLeft <= 0) cooldown += 10 * pinned;
            }
        } else if (st.boltAction() || st.pumpAction()) {
            cooldown = Math.max(interval, 22) + mob.getRandom().nextInt(8);
            armed.sound(st.pumpAction() ? ModSounds.PUMP.get() : ModSounds.BOLT.get(), 1f);
        } else {
            cooldown = Math.max(interval, 7) + mob.getRandom().nextInt(7);
        }
    }

    /** Close in, back off, or strafe inside the preferred band - within reach of the post, if there is one. */
    private void move(double dist, boolean sees, float[] band) {
        Vec3 post = armed.post();
        if (post != null) {
            if (mob.position().distanceToSqr(post) > armed.postRadius() * armed.postRadius()) {
                mob.getMoveControl().strafe(0, 0);
                mob.getNavigation().moveTo(post.x, post.y, post.z, 1.1);
                return;
            }
            if (!sees || dist > band[1] || armed.postRadius() < 2) {
                mob.getNavigation().stop();
                mob.getMoveControl().strafe(0, 0);
                return;
            }
        }
        if (!sees && unseenTime < HOLD_FRONT && friendFlanking()) {
            // a friend is working round the side: hold the front, keep low and wait for the target to show
            mob.getNavigation().stop();
            mob.getMoveControl().strafe(0, 0);
            crouch(true);
        } else if (!sees || dist > band[1]) {
            mob.getMoveControl().strafe(0, 0);
            mob.getNavigation().moveTo(target, 1.0);
        } else if (dist < band[0]) {
            mob.getNavigation().stop();
            Vec3 away = DefaultRandomPos.getPosAway(mob, 8, 4, target.position());
            if (away != null && (post == null || away.distanceToSqr(post) < armed.postRadius() * armed.postRadius()))
                mob.getNavigation().moveTo(away.x, away.y, away.z, 1.1);
        } else {
            mob.getNavigation().stop();
            if (--strafeTime <= 0) {
                strafeTime = 20 + mob.getRandom().nextInt(30);
                strafeLeft = mob.getRandom().nextBoolean();
                strafeBack = mob.getRandom().nextFloat() < 0.3f;
            }
            mob.getMoveControl().strafe(strafeBack ? -0.3f : 0.1f, strafeLeft ? 0.45f : -0.45f);
        }
    }

    /**
     * The target has gone to ground and a friend is still on it: one of them (only one per target) works round to
     * the side, to a spot from which it can see the target, while the others keep it busy from the front.
     * @return whether it is flanking right now (then it moves itself)
     */
    private boolean flank(boolean sees, double dist) {
        if (flankTo != null) {
            if (sees || --flankTime <= 0 || mob.position().distanceToSqr(flankTo) < 2.0 * 2.0 || mob.isPassenger()) {
                endFlank();
                flankCooldown = 160 + mob.getRandom().nextInt(80);
                return false;
            }
            if (mob.getNavigation().isDone() && !mob.getNavigation().moveTo(flankTo.x, flankTo.y, flankTo.z, 1.2)) {
                endFlank();
                flankCooldown = 100;
                return false;
            }
            return true;
        }
        if (!de.modernarms.Config.FLANKING.get()) return false;
        if (sees || unseenTime < FLANK_AFTER || flankCooldown > 0 || reload > 0 || coverRun > 0 || mob.isPassenger()
                || armed.post() != null || armed.sniper() || dist > 40) return false;
        PathfinderMob other = FLANKERS.get(target);
        if (other != null && other != mob && other.isAlive() && other.getTarget() == target) return false;
        if (!friendOnTarget()) return false;
        Vec3 to = flankPoint(dist);
        flankCooldown = 60;
        if (to == null || !mob.getNavigation().moveTo(to.x, to.y, to.z, 1.2)) return false;
        mob.getMoveControl().strafe(0, 0);
        crouch(false);
        flankTo = to;
        flankTime = 200;
        FLANKERS.put(target, mob);
        return true;
    }

    private void endFlank() {
        if (target != null && FLANKERS.get(target) == mob) FLANKERS.remove(target);
        if (flankTo != null) mob.getNavigation().stop();
        flankTo = null;
    }

    private boolean friendFlanking() {
        PathfinderMob f = FLANKERS.get(target);
        return f != null && f != mob && f.isAlive() && f.getTarget() == target;
    }

    /** Ticks the target has been out of sight (for tests). */
    public int unseen() {
        return unseenTime;
    }

    /** Heading round a target's flank right now (for tests). */
    public boolean flanking() {
        return flankTo != null;
    }

    /** Another fighter of its own kind is engaging the same target. */
    private boolean friendOnTarget() {
        for (PathfinderMob m : mob.level().getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(32),
                m -> m != mob && m.getClass() == mob.getClass() && m.isAlive() && m.getTarget() == target))
            return true;
        return false;
    }

    /** A spot off to one side of the target, at fighting distance, on open ground, with a clear view of it. */
    private Vec3 flankPoint(double dist) {
        Vec3 t = target.position();
        Vec3 dir = mob.position().subtract(t).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) return null;
        dir = dir.normalize();
        double r = net.minecraft.util.Mth.clamp(dist, 5, 16);
        int first = mob.getRandom().nextBoolean() ? 1 : -1;
        Vec3 eye = target.getEyePosition();
        for (double rr : new double[] {r, r * 0.65}) {
            for (int side : new int[] {first, -first}) {
                for (double deg : new double[] {75, 100, 50}) {
                    double a = Math.toRadians(deg * side);
                    Vec3 d = new Vec3(dir.x * Math.cos(a) - dir.z * Math.sin(a), 0, dir.x * Math.sin(a) + dir.z * Math.cos(a));
                    Vec3 spot = ground(t.add(d.scale(rr)));
                    if (spot == null) continue;
                    var hit = mob.level().clip(new ClipContext(spot.add(0, mob.getEyeHeight(), 0), eye, ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, mob));
                    if (hit.getType() == HitResult.Type.MISS) return spot;
                }
            }
        }
        return null;
    }

    /** Somewhere to stand at this spot, not far above or below the mob: solid ground with room for it to stand. */
    @org.jetbrains.annotations.Nullable
    private Vec3 ground(Vec3 at) {
        var level = mob.level();
        int x = net.minecraft.util.Mth.floor(at.x), z = net.minecraft.util.Mth.floor(at.z), y0 = net.minecraft.util.Mth.floor(mob.getY());
        for (int dy = 3; dy >= -5; dy--) {
            net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(x, y0 + dy, z);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) continue;
            if (!level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) continue;
            net.minecraft.core.BlockPos below = p.below();
            var floor = level.getBlockState(below);
            if (floor.isFaceSturdy(level, below, net.minecraft.core.Direction.UP) && !floor.is(net.minecraft.world.level.block.Blocks.BARRIER))
                return new Vec3(x + 0.5, p.getY(), z + 0.5);
        }
        return null;
    }

    /** Keeps low (crouched: a smaller target, a steadier aim) or stands up again. */
    private void crouch(boolean low) {
        net.minecraft.world.entity.Pose want = low ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING;
        if (mob.getPose() != want && (mob.getPose() == net.minecraft.world.entity.Pose.STANDING
                || mob.getPose() == net.minecraft.world.entity.Pose.CROUCHING)) mob.setPose(want);
    }

    /** Running to cover right now (for tests). */
    public boolean takingCover() {
        return coverRun > 0;
    }

    /** A spot nearby the target cannot see (a wall, a tree, a rise in the ground), to reload behind. */
    private boolean seekCover() {
        Vec3 eye = target.getEyePosition();
        Vec3 post = armed.post();
        for (int i = 0; i < 14; i++) {
            Vec3 p = DefaultRandomPos.getPosAway(mob, 7, 3, target.position());
            if (p == null) continue;
            if (post != null && p.distanceToSqr(post) > armed.postRadius() * armed.postRadius()) continue;
            Vec3 head = p.add(0, mob.getEyeHeight(), 0);
            var hit = mob.level().clip(new ClipContext(eye, head, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
            if (hit.getType() == HitResult.Type.MISS) continue;
            mob.getMoveControl().strafe(0, 0);
            mob.getNavigation().moveTo(p.x, p.y, p.z, 1.25);
            return true;
        }
        return false;
    }
}
