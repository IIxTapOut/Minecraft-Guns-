package de.modernarms.vehicle;

import net.minecraft.util.Mth;

/**
 * Aeroplane flight model, kept apart from the entity so it can be tested on its own (see {@link Flight} for the
 * helicopter). The aircraft always flies along its nose: the throttle lever sets the airspeed it settles at, space
 * climbs and the sprint key dives (holding altitude in between), A/D bank it into a turn. Below the stall speed the
 * wings stop carrying it and it drops. On the ground it rolls on its wheels and lifts off once it is fast enough.
 */
public final class FixedWing {
    private FixedWing() {}

    /** Share of top speed below which the wings stop lifting. */
    public static final double STALL = 0.45;
    /** How fast W/S move the throttle lever (per tick). */
    public static final float THROTTLE_RATE = 0.02f;
    /** Drone autopilot: the gentle left bank it holds while circling. */
    public static final float ORBIT_STEER = 0.4f;
    /** Climb and dive rates as shares of top speed (a fast jet climbs faster), and how fast a stalled wing drops. */
    public static final double CLIMB = 0.2, DIVE = 0.375, DROP = 0.55;
    /** Mouse flying: degrees between the nose and the view for full bank / full climb. */
    public static final float AIM_YAW = 20f, AIM_PITCH = 15f;
    /** Speed lost to drag per tick when the engine gives less than the airspeed (more on the ground with brakes). */
    public static final double AIR_DRAG = 0.004;

    /** Forward airspeed and vertical speed (blocks per tick). */
    public record State(double speed, double vy) {}

    /**
     * Throttle lever, bank (-1..1, positive = left), stick (-1 full dive .. 1 full climb) and the wheel brakes (on the
     * ground only).
     */
    public record Input(float throttle, float steer, float pitch, boolean brake) {
        /** With the climb and dive keys. */
        public Input(float throttle, float steer, boolean climb, boolean dive, boolean brake) {
            this(throttle, steer, climb ? 1f : dive ? -1f : 0f, brake);
        }
    }

    /** Mouse flying: bank and stick that bring the nose round to where the pilot looks. */
    public static float[] aim(float noseYaw, float viewYaw, float viewPitch) {
        float steer = Mth.clamp(-Mth.wrapDegrees(viewYaw - noseYaw) / AIM_YAW, -1f, 1f);
        float stick = Mth.clamp(-viewPitch / AIM_PITCH, -1f, 1f);
        // a little dead zone so level flight stays level
        if (Math.abs(stick) < 0.08f) stick = 0f;
        return new float[]{steer, stick};
    }

    /** How far the wings carry the aircraft at this speed (0 = stalled, 1 = flying). */
    public static double lift(double speed, double stall) {
        return Mth.clamp((speed - stall * 0.7) / (stall * 0.3), 0, 1);
    }

    /** One tick of flight (or of rolling on the runway). */
    public static State step(State s, Input in, boolean power, boolean air, double maxSpeed, double accel, double brake) {
        double stall = maxSpeed * STALL;
        double target = power ? in.throttle() * maxSpeed : 0;
        double v = s.speed();
        if (v < target) v = Math.min(target, v + accel * (air ? 1.0 : 1.4));
        else if (air) v = Math.max(target, v - AIR_DRAG);
        else v = Math.max(0, v - (in.brake() ? brake : target <= 0 ? brake * 0.3 : AIR_DRAG));
        double vy = s.vy();
        if (air) {
            double lift = lift(v, stall);
            double want = in.pitch() > 0 ? CLIMB * maxSpeed * in.pitch() * (0.5 + 0.5 * Math.min(1, v / maxSpeed))
                    : DIVE * maxSpeed * in.pitch();
            // stalled: it drops, and the dive picks up speed again
            want = want * lift - DROP * (1 - lift);
            vy += (want - vy) * 0.1;
            if (vy < -0.05) v = Math.min(maxSpeed * 1.2, v + (-vy) * 0.012);
            else if (vy > 0.05) v = Math.max(0, v - vy * 0.008);
        } else {
            // rotate and lift off once there is flying speed (space pulls it off a little earlier)
            if (v >= stall * (in.pitch() > 0.3f ? 1.0 : 1.2)) vy = 0.12;
            else vy = -0.08;
        }
        return new State(v, vy);
    }

    /** Heading change in degrees for this tick (positive steer = left = yaw decreasing). */
    public static float turnRate(float rate, float steer, double speed, double stall, boolean air) {
        if (air) return -rate * steer * (float) Mth.clamp(speed / stall, 0, 1);
        // taxiing: nose wheel steering, only when rolling
        return -rate * 0.6f * steer * (float) Mth.clamp(speed / 0.08, 0, 1);
    }

    /** Radius of the autopilot's circle (blocks) at this airspeed. */
    public static double orbitRadius(double speed, float rate) {
        double degPerTick = rate * ORBIT_STEER;
        return speed / Math.toRadians(degPerTick);
    }
}
