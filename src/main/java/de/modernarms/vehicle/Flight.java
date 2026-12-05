package de.modernarms.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Helicopter flight model, one step per tick. Deliberately arcade-like: the collective (space / sprint key) sets a
 * climb or sink rate and the aircraft holds its height when neither is pressed, W/S tilt it forwards and back, A/D
 * turn it. Sideways drift dies away quickly, so a turn carries the speed round with it. Without engine power the
 * windmilling rotor brakes the fall (autorotation), and pulling the collective just before touching down trades the
 * rotor's speed for a soft landing.
 */
public final class Flight {
    /** Climb and sink rate (blocks per tick) and how quickly the vertical speed follows the collective. */
    public static final double CLIMB = 0.4, SINK = 0.45, VERTICAL_ACCEL = 0.04;
    /** Rotor speed (0..1) needed to lift off. */
    public static final float LIFT_ROTOR = 0.9f;
    /** Steady descent in autorotation, and with the collective pulled (while the rotor still has speed to give). */
    public static final double AUTOROTATION = 0.45, FLARE = 0.12;
    /** Forward speed kept per tick, sideways drift kept per tick. */
    public static final double DRAG = 0.985, SLIP = 0.85;
    /** Backwards flight is slow. */
    public static final double REVERSE = 0.3;

    private Flight() {}

    public record Input(float forward, float turn, boolean up, boolean down) {
        public static final Input NONE = new Input(0, 0, false, false);
    }

    /** Whether the rotor is turning fast enough (and driven) to carry the aircraft. */
    public static boolean lift(boolean power, float rotor) {
        return power && rotor >= LIFT_ROTOR;
    }

    /**
     * New velocity after one tick.
     *
     * @param vel      current velocity (world, blocks per tick)
     * @param yaw      heading
     * @param power    engine running (fuel, crew)
     * @param rotor    rotor speed 0..1
     * @param onGround wheels on the ground
     */
    public static Vec3 step(Vec3 vel, float yaw, Input in, boolean power, float rotor, double maxSpeed, double accel, boolean onGround) {
        Vec3 fwd = VehicleEntity.forward(yaw);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        double vf = vel.x * fwd.x + vel.z * fwd.z, vs = vel.x * side.x + vel.z * side.z, vy = vel.y;
        boolean lift = lift(power, rotor);
        boolean planted = onGround && !(lift && in.up());
        if (lift && !planted) {
            if (in.forward() > 0) vf += accel * in.forward() * (1.0 - 0.5 * Math.max(0, vf) / maxSpeed);
            else if (in.forward() < 0) vf += accel * 0.8 * in.forward();
        }
        vf *= DRAG;
        vs *= SLIP;
        vf = Mth.clamp(vf, -maxSpeed * REVERSE, maxSpeed);
        if (planted) {
            // standing on its wheels: rolls to a stop, sits on the ground
            vf *= 0.6;
            vs = 0;
            vy = -0.04;
        } else if (lift) {
            double target = in.up() ? CLIMB : in.down() ? -SINK : 0;
            vy = approach(vy, target, VERTICAL_ACCEL);
        } else if (rotor > 0.3f) {
            vy = Math.max(vy - 0.04, in.up() ? -FLARE : -AUTOROTATION);
        } else {
            vy = (vy - 0.08) * 0.98;
        }
        return fwd.scale(vf).add(side.scale(vs)).add(0, vy, 0);
    }

    /** Degrees per tick the aircraft turns with full pedal (slower at speed, none while it sits on the ground unpowered). */
    public static float turnRate(float rate, Input in, boolean power, float rotor, boolean onGround, double speedShare) {
        if (!lift(power, rotor) && onGround) return 0f;
        return -in.turn() * rate * (float) (1.0 - 0.35 * Mth.clamp(speedShare, 0, 1));
    }

    private static double approach(double v, double target, double step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }
}
