package de.modernarms.client.ui;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * A camera that leaves the player and circles something to look at - a vehicle on its bay in the configurator, a
 * building site from the air in the build preview - and flies back when done. The player stays where they are;
 * only the view moves (see CameraMixin).
 */
public final class ShowroomCamera {
    private ShowroomCamera() {}

    /** Ticks of the flight out and back. */
    private static final float FLIGHT = 14f;

    private static boolean active, closing;
    private static float blend, prevBlend;
    private static Vec3 focus = Vec3.ZERO, focusTarget = Vec3.ZERO, prevFocus = Vec3.ZERO;
    private static double dist = 10, distTarget = 10, prevDist = 10, minDist = 3, maxDist = 60;
    private static float yaw, prevYaw, pitch = 25f, prevPitch = 25f;
    /** Degrees per tick it turns on its own until the player takes over. */
    private static float spin;
    /** Sideways shift of the look point (fraction of the distance): makes room for a panel on one side of the screen. */
    private static float shift, shiftTarget;

    public static boolean active() {
        return active;
    }

    /** True while the view is away from the player (the hand and the HUD are hidden then). */
    public static boolean away() {
        return active && (blend > 0f || prevBlend > 0f);
    }

    /**
     * Flies to an orbit around {@code at}: {@code d} blocks out, looking from {@code yawDeg} (the direction the camera
     * stands in, Minecraft yaw) and {@code pitchDeg} down. If already out, glides over to the new point.
     */
    public static void open(Vec3 at, double d, double min, double max, float yawDeg, float pitchDeg, float sideShift) {
        boolean fresh = !active || closing;
        active = true;
        closing = false;
        focusTarget = at;
        distTarget = d;
        minDist = min;
        maxDist = max;
        shiftTarget = sideShift;
        spin = 0.25f;
        if (fresh) {
            focus = prevFocus = at;
            dist = prevDist = d;
            yaw = prevYaw = yawDeg;
            pitch = prevPitch = pitchDeg;
            shift = sideShift;
        }
    }

    public static void close() {
        if (active) closing = true;
    }

    /** Mouse drag in the free part of the screen: turn around the point and tip up or down. */
    public static void drag(double dx, double dy) {
        if (!active) return;
        spin = 0f;
        yaw += (float) dx * 0.6f;
        pitch = Mth.clamp(pitch + (float) dy * 0.4f, -5f, 80f);
    }

    public static void zoom(double scroll) {
        if (!active) return;
        distTarget = Mth.clamp(distTarget * (scroll > 0 ? 0.88 : 1.0 / 0.88), minDist, maxDist);
    }

    public static void tick() {
        prevBlend = blend;
        prevFocus = focus;
        prevDist = dist;
        prevYaw = yaw;
        prevPitch = pitch;
        if (!active) return;
        if (closing) {
            blend = Math.max(0f, blend - 1f / FLIGHT);
            if (blend <= 0f && prevBlend <= 0f) {
                active = false;
                closing = false;
            }
            return;
        }
        blend = Math.min(1f, blend + 1f / FLIGHT);
        focus = focus.add(focusTarget.subtract(focus).scale(0.25));
        dist += (distTarget - dist) * 0.25;
        shift += (shiftTarget - shift) * 0.25f;
        yaw += spin;
    }

    private static float ease(float t) {
        return t * t * (3f - 2f * t);
    }

    /** Where the camera is and where it looks, for this frame; null while it is with the player. */
    public static float[] view(Vec3 eye, float eyeYaw, float eyePitch, float pt) {
        if (!active) return null;
        float b = ease(Mth.lerp(pt, prevBlend, blend));
        if (b <= 0f) return null;
        Vec3 f = prevFocus.lerp(focus, pt);
        double d = Mth.lerp(pt, prevDist, dist);
        float y = Mth.lerp(pt, prevYaw, yaw), p = Mth.lerp(pt, prevPitch, pitch);
        // the camera stands on the far side of the look direction: yaw/pitch are the direction it looks in
        Vec3 look = Vec3.directionFromRotation(p, y);
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        Vec3 pos = f.subtract(look.scale(d)).add(side.scale(d * shift));
        Vec3 at = eye.lerp(pos, b);
        float yy = eyeYaw + Mth.wrapDegrees(y - eyeYaw) * b;
        float pp = Mth.lerp(b, eyePitch, p);
        return new float[]{(float) at.x, (float) at.y, (float) at.z, yy, pp};
    }

    /** The point it circles right now. */
    public static Vec3 focus() {
        return focus;
    }

    public static void reset() {
        active = closing = false;
        blend = prevBlend = 0f;
    }
}
