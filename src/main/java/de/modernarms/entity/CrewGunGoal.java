package de.modernarms.entity;

import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.BiPredicate;

/**
 * A mob works the gun station of the vehicle it sits in (soldiers, mercenaries): turns the turret onto its target with
 * a little holdover for shells and fires once the gun is on and the line of fire is clear. With {@code indirect} it
 * also lays a mortar or howitzer on the target's position and lobs rounds onto it - unless friends stand close by.
 */
public class CrewGunGoal extends Goal {
    /** Mortar crews scatter their aim point by up to this much around the target (blocks), more for the first rounds. */
    public static final double SCATTER = 3.0;

    private final Mob mob;
    private final boolean indirect;
    private final BiPredicate<Mob, LivingEntity> friend;
    private int rounds;
    private LivingEntity lastTarget;

    public CrewGunGoal(Mob mob, boolean indirect, BiPredicate<Mob, LivingEntity> friend) {
        this.mob = mob;
        this.indirect = indirect;
        this.friend = friend;
        setFlags(EnumSet.of(Flag.LOOK));
    }

    private VehicleEntity station() {
        return mob.getVehicle() instanceof VehicleEntity v && v.gunner() == mob ? v : null;
    }

    @Override
    public boolean canUse() {
        VehicleEntity v = station();
        return v != null && (indirect || !v.currentWeapon().artillery()) && !v.currentWeapon().ballistic();
    }

    @Override
    public void stop() {
        if (mob.getVehicle() instanceof VehicleEntity v && v.gunner() == mob) {
            v.setFiring(mob, false);
            v.designate(null);
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    public static double range(VehicleWeapon w) {
        return w.shell == null ? Math.max(48, w.range) : w.mainGun() ? 120 : 80;
    }

    @Override
    public void tick() {
        VehicleEntity v = station();
        if (v == null) return;
        VehicleWeapon w = v.currentWeapon();
        LivingEntity t = mob.getTarget();
        if (w.artillery()) {
            lay(v, t);
            return;
        }
        Vec3 muzzle = v.muzzlePos(w);
        if (t == null || !t.isAlive() || v.getAmmo(w) <= 0 || t.distanceToSqr(muzzle) > range(w) * range(w)) {
            v.setFiring(mob, false);
            return;
        }
        Vec3 aim = t.position().add(0, t.getBbHeight() * 0.55, 0);
        Vec3 d = aim.subtract(muzzle);
        double dist = d.length();
        if (w.shell != null && w.velocity > 0) {
            // the shell drops on the way: aim a little high
            double ticks = dist / w.velocity;
            aim = aim.add(0, 0.5 * w.shell.gravity * ticks * ticks, 0);
            d = aim.subtract(muzzle);
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setXRot(pitch);
        Vec3 eye = mob.getEyePosition();
        mob.getLookControl().setLookAt(eye.x + d.x / dist * 10, eye.y + d.y / dist * 10, eye.z + d.z / dist * 10, 360f, 90f);
        var hit = mob.level().clip(new ClipContext(muzzle, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        boolean clear = hit.getType() == HitResult.Type.MISS;
        double off = Math.toDegrees(Math.acos(Mth.clamp(v.gunDirection().dot(d.normalize()), -1, 1)));
        v.setFiring(mob, clear && off < (w.singleShot() ? 1.5 : 4.0));
    }

    /** Indirect fire: the tube lays itself on the designated point; the crew fires once it is there. */
    private void lay(VehicleEntity v, LivingEntity t) {
        VehicleWeapon w = v.currentWeapon();
        if (t == null || !t.isAlive() || v.getAmmo(w) <= 0 || dangerClose(t)) {
            v.setFiring(mob, false);
            v.designate(null);
            return;
        }
        if (t != lastTarget) {
            lastTarget = t;
            rounds = 0;
        }
        // a new aim point for each round: wide at first, tighter as the crew walks the rounds in
        if (v.designated() == null || v.reloadTicks() > 0) {
            if (v.designated() == null || v.reloadTicks() == 1) {
                double spread = SCATTER * Math.max(0.4, 1.6 - rounds * 0.3);
                double a = mob.getRandom().nextDouble() * Math.PI * 2, r = mob.getRandom().nextDouble() * spread;
                Vec3 at = t.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                v.designate(at);
                rounds++;
            }
            v.setFiring(mob, false);
            return;
        }
        boolean laid = v.aimState == VehicleEntity.AimState.OK
                && Math.abs(Mth.wrapDegrees(v.turretYaw - v.aimBearing)) < 1.5f
                && Math.abs(v.gunPitch + (float) v.solution) < 1.5f;
        v.setFiring(mob, laid);
    }

    /** No rounds onto a spot where friends stand. */
    private boolean dangerClose(LivingEntity t) {
        for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, t.getBoundingBox().inflate(8)))
            if (e == mob || friend.test(mob, e)) return true;
        return false;
    }
}
