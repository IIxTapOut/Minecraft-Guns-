package de.modernarms.vehicle;

import de.modernarms.entity.SoldierEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Works a vehicle's controls for a computer-controlled driver ({@link VehicleCrew}): sets the same inputs a player's
 * keys would, so the vehicle moves by exactly the rules it moves by for a player. Server side only.
 * <ul>
 *     <li>Ground vehicles and boats drive to the goal, slow down for it, steer round walls, water (or land, for a
 *     boat) and drops, wait for friends in the way and back out when they get stuck.</li>
 *     <li>Helicopters lift off, keep well clear of the ground and of the hills ahead, fly to the goal and hover over
 *     it, or set down there.</li>
 *     <li>Aeroplanes take off straight ahead, then circle the goal (or the spot where they were left without one) to
 *     the left, high above the terrain. They do not land by themselves.</li>
 * </ul>
 */
public final class AutoDriver {
    /** Height a helicopter keeps over the ground and the hills ahead (blocks). */
    public static final double HELI_HEIGHT = 16;
    /** Height an aeroplane keeps over the terrain ahead (blocks). */
    public static final double PLANE_HEIGHT = 45;
    /** An aeroplane on the ground takes off only for a goal at least this far away (blocks). */
    public static final double TAKEOFF_DISTANCE = 48;

    private final VehicleEntity v;
    private int stuck, reverse;
    private float reverseSteer;
    /** Where an aeroplane left without a goal keeps circling. */
    @Nullable
    private Vec3 loiter;

    AutoDriver(VehicleEntity v) {
        this.v = v;
    }

    /** Sets the vehicle's inputs for this tick. */
    void tick(VehicleCrew crew, LivingEntity driver) {
        VehicleCrew.DriveGoal goal = crew.driveGoal(v);
        if (goal != null) loiter = null;
        if (v.type.fixedWing) plane(goal);
        else if (v.type.aircraft) heli(goal);
        else ground(goal, crew, driver);
    }

    // ------------------------------------------------------------------ ground

    private void ground(@Nullable VehicleCrew.DriveGoal goal, VehicleCrew crew, LivingEntity driver) {
        v.inputDown = false;
        double dist = goal == null ? 0 : flat(goal.at());
        if (goal == null || dist < goal.arrive()) {
            stop();
            stuck = reverse = 0;
            return;
        }
        if (reverse > 0 && blocked(v.getYRot() + 180f, v.type.length / 2 + 2.5)) reverse = 0; // nothing to back into
        if (reverse > 0) {
            // backing out of where it got stuck, wheels turned to come out at an angle
            reverse--;
            v.inputForward = -1f;
            v.inputSteer = reverseSteer;
            v.inputBrake = false;
            return;
        }
        float yaw = v.getYRot();
        float want = bearing(goal.at());
        // something in the way: the nearest free heading to the wanted one
        // looking no farther than the goal: a wall behind it is no obstacle
        double probe = Math.min(v.type.length / 2 + 2.5 + Math.abs(v.speed()) * 12, Math.max(dist, v.type.length / 2 + 1.5));
        boolean boxedIn = false;
        if (blocked(want, probe)) {
            float best = Float.NaN;
            for (float off : new float[]{30, -30, 60, -60, 90, -90, 135, -135}) {
                if (!blocked(want + off, probe)) {
                    best = want + off;
                    break;
                }
            }
            if (!Float.isNaN(best)) want = best;
            else boxedIn = !blocked(v.getYRot() + 180f, v.type.length / 2 + 2.5);
        }
        if (boxedIn) {
            // no way on from here: back out (and try again from a little way back)
            reverse = 25;
            reverseSteer = v.getRandom().nextBoolean() ? 1f : -1f;
        }
        float diff = Mth.wrapDegrees(want - yaw);
        float steer = Mth.clamp(-diff / 25f, -1f, 1f);
        float forward;
        if (v.type.tracked && Math.abs(diff) > 60) forward = 0f; // turn on the spot first
        else if (Math.abs(diff) > 50) forward = 0.45f;
        else forward = 1f;
        // slow down coming in
        double slowFrom = 12 + v.maxSpeed() * 60;
        if (!goal.pass() && dist - goal.arrive() < slowFrom) forward *= (float) Mth.clamp((dist - goal.arrive()) / slowFrom, 0.3, 1);
        boolean brake = false;
        if (forward < 1f && v.speed() > v.maxSpeed() * forward + 0.02) {
            forward = 0f;
            brake = true;
        }
        // a friend (or the commander) in front: wait for them
        if (friendAhead(crew, driver)) {
            forward = 0f;
            brake = true;
        }
        v.inputForward = forward;
        v.inputSteer = steer;
        v.inputBrake = brake;
        // stuck against something it did not see: back off and try again at an angle
        if (forward > 0.3f && v.measuredSpeed < 0.015 && !v.type.boat) {
            if (++stuck > 40) {
                stuck = 0;
                reverse = 30;
                reverseSteer = v.getRandom().nextBoolean() ? 1f : -1f;
            }
        } else stuck = Math.max(0, stuck - 2);
    }

    private void stop() {
        v.inputForward = 0;
        v.inputSteer = 0;
        v.inputBrake = true;
        v.inputDown = false;
    }

    /** Is the way along this heading, this far ahead, impassable (a wall, a drop, water for a land vehicle)? */
    private boolean blocked(float yaw, double dist) {
        Vec3 dir = VehicleEntity.forward(yaw);
        Level level = v.level();
        double y = v.getY();
        for (double d = Math.min(dist, v.type.length / 2 + 1.5); d <= dist; d += 1.5) {
            for (double side : new double[]{-v.type.width * 0.4, 0, v.type.width * 0.4}) {
                double x = v.getX() + dir.x * d - dir.z * side, z = v.getZ() + dir.z * d + dir.x * side;
                BlockPos col = BlockPos.containing(x, y, z);
                // the ground at that spot: the first solid block or water surface from a little above down
                BlockPos ground = null;
                for (int dy = 3; dy >= -4; dy--) {
                    BlockPos p = col.above(dy);
                    if (level.getBlockState(p).blocksMotion() || level.getFluidState(p).is(FluidTags.WATER)) {
                        ground = p;
                        break;
                    }
                }
                if (ground == null) return true; // a drop
                boolean water = level.getFluidState(ground).is(FluidTags.WATER) && !level.getBlockState(ground).blocksMotion();
                if (v.type.boat) {
                    // a boat needs water to float in
                    if (!water) return true;
                    continue;
                }
                if (ground.getY() == col.getY() + 3) return true; // a wall higher than the probe
                if (water && v.type.draft <= 0) return true;
                if (!water && ground.getY() + 1 - y > v.type.stepHeight + 0.6) return true;
            }
        }
        return false;
    }

    private boolean friendAhead(VehicleCrew crew, LivingEntity driver) {
        Vec3 f = VehicleEntity.forward(v.getYRot());
        double reach = v.type.length / 2 + 1.5 + Math.max(0, v.speed()) * 15;
        Vec3 c = v.position().add(f.scale(v.type.length / 4 + reach / 2));
        AABB box = new AABB(c, c).inflate(Math.max(v.type.width, reach) / 2 + 0.5, 2, Math.max(v.type.width, reach) / 2 + 0.5);
        for (Entity e : v.level().getEntities(v, box, e -> e instanceof LivingEntity && e.isAlive() && !v.hasPassenger(e))) {
            Vec3 to = e.position().subtract(v.position());
            if (to.dot(f) < v.type.length * 0.3) continue;
            if (Math.abs(to.x * f.z - to.z * f.x) > v.type.width / 2 + 1.0) continue;
            if (crew.friendly(e) || SoldierEntity.allied(driver, e)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ helicopter

    private void heli(@Nullable VehicleCrew.DriveGoal goal) {
        double ground = terrain(v.position());
        double alt = v.getY() - ground;
        Vec3 fwd = VehicleEntity.forward(v.getYRot());
        double vf = v.getDeltaMovement().x * fwd.x + v.getDeltaMovement().z * fwd.z;
        boolean landing = goal != null && goal.land();
        double dist = goal == null ? 0 : flat(goal.at());
        boolean there = goal == null || dist < goal.arrive();
        // the height to hold: clear of the ground here and of the hills ahead
        double hold = ground;
        if (!there) for (int d = 15; d <= 45; d += 15) hold = Math.max(hold, terrain(v.position().add(fwd.scale(d))));
        double wantY = hold + HELI_HEIGHT * Math.max(1, v.type.scale * 0.8);
        if (v.onGround() && there) {
            // on the ground with nowhere to go: stay put
            v.inputForward = v.inputSteer = 0;
            v.inputBrake = v.inputDown = false;
            return;
        }
        if (landing && there) wantY = ground - 2; // sets down; the ground stops it
        double err = wantY - v.getY();
        boolean up = err > 1.5, down = err < -1.5;
        // descend gently near the ground
        if (down && alt < 6 && v.getDeltaMovement().y < -0.25) down = false;
        float forward = 0, turn = 0;
        if (!there && alt > 6) {
            float diff = Mth.wrapDegrees(bearing(goal.at()) - v.getYRot());
            turn = Mth.clamp(-diff / 20f, -1f, 1f);
            double stopDist = vf > 0 ? vf * vf / (2 * v.accel() * 0.8) * 1.4 + vf * 10 : 0;
            if (!goal.pass() && dist - goal.arrive() < stopDist) forward = vf > 0.03 ? -1f : 0f;
            else if (Math.abs(diff) < 35) forward = 1f;
            else if (vf > v.maxSpeed() * 0.5) forward = -0.5f;
        } else if (vf > 0.03) forward = -1f; // there: bleed off the speed and hover
        else if (vf < -0.03) forward = 0.6f;
        v.inputForward = forward;
        v.inputSteer = turn;
        v.inputBrake = up;
        v.inputDown = down;
    }

    // ------------------------------------------------------------------ aeroplane

    private void plane(@Nullable VehicleCrew.DriveGoal goal) {
        double stall = v.stallSpeed();
        float wantThrottle;
        float steer = 0, stick = 0;
        if (v.onGround()) {
            // only a goal well away is worth taking off for
            if (goal == null || flat(goal.at()) < TAKEOFF_DISTANCE) {
                // parked: engines down, brakes on
                v.inputForward = -1f;
                v.inputSteer = 0;
                v.inputBrake = v.inputDown = false;
                return;
            }
            // the take-off run, straight ahead; rotate once there is flying speed
            wantThrottle = 1f;
            if (v.speed() >= stall) stick = 1f;
        } else {
            Vec3 centre = goal != null ? goal.at() : loiter != null ? loiter : (loiter = v.position());
            double speed = Math.max(v.speed(), stall);
            double r = Math.max(50, speed / Math.toRadians(v.type.turnRate * 0.55));
            double dist = flat(centre);
            float bearing = bearing(centre);
            // a left-hand circle round the centre: far out it heads in, close in it heads out to the circle
            float want = bearing + 90f - (float) Mth.clamp((dist - r) / r * 60, -45, 80);
            float diff = Mth.wrapDegrees(want - v.getYRot());
            steer = Mth.clamp(-diff / 20f, -1f, 1f);
            // the height: well over the highest ground ahead
            Vec3 fwd = VehicleEntity.forward(v.getYRot());
            double hold = terrain(v.position());
            for (int d = 30; d <= 120; d += 30) hold = Math.max(hold, terrain(v.position().add(fwd.scale(d))));
            double wantY = hold + PLANE_HEIGHT + (v.type.ability == VehicleType.Ability.ORBIT ? 20 : 0);
            double vy = v.getDeltaMovement().y;
            stick = Mth.clamp((float) ((wantY - v.getY()) / 20 - vy * 3), -1f, 1f);
            // keep the speed up: more power when slow or climbing hard
            wantThrottle = v.speed() < stall * 1.3 || stick > 0.6f ? 1f : 0.75f;
        }
        v.inputForward = Mth.clamp((wantThrottle - v.throttle) / FixedWing.THROTTLE_RATE, -1f, 1f);
        v.inputSteer = steer;
        v.inputBrake = v.inputDown = false;
        v.aiStick = stick;
    }

    // ------------------------------------------------------------------ geometry

    private double flat(Vec3 p) {
        return Math.hypot(p.x - v.getX(), p.z - v.getZ());
    }

    private float bearing(Vec3 p) {
        return (float) Math.toDegrees(Math.atan2(-(p.x - v.getX()), p.z - v.getZ()));
    }

    /** Height of the top of the ground (trees, buildings and water included) at this spot. */
    private double terrain(Vec3 p) {
        return v.level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z));
    }
}
