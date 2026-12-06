package de.modernarms.client.vehicle;

import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Pilot's head-up display of a jet, drawn over the vehicle panel: throttle and afterburner, stall and pull-up
 * warnings, where a dropped bomb would land, and the heat seeker's lock.
 */
public final class JetHud {
    private JetHud() {}

    private static final int GREEN = 0xFF7CFF8C, AMBER = 0xFFFFC040, RED = 0xFFFF5040;
    /** Seconds of flight ahead that the pull-up warning looks for the ground. */
    private static final int PULL_UP_TICKS = 50;

    /** Where the bomb would land (computed once per client tick) and what the seeker sees. */
    private static Vec3 bombImpact;
    private static Entity lock;
    private static int lastTick = -1;

    public static void render(GuiGraphics g, Minecraft mc, VehicleEntity v, float pt, int w, int h) {
        Font font = mc.font;
        int cx = w / 2, cy = h / 2;
        if (v.tickCount != lastTick) {
            lastTick = v.tickCount;
            update(mc, v);
        }
        // throttle and modes, right of the crosshair
        int tx = cx + 60, ty = cy - 20;
        g.drawString(font, Component.translatable("hud.modernarms.jet.throttle", Math.round(v.throttle * 100)), tx, ty, GREEN, true);
        int bar = Math.round(40 * v.throttle);
        g.fill(tx, ty + 11, tx + 40, ty + 13, 0x80203020);
        g.fill(tx, ty + 11, tx + bar, ty + 13, v.afterburning() ? AMBER : GREEN);
        if (v.afterburning()) g.drawString(font, Component.translatable("hud.modernarms.jet.afterburner"), tx, ty + 17, AMBER, true);
        else if (v.afterburnerOn()) g.drawString(font, Component.translatable("hud.modernarms.jet.afterburner"), tx, ty + 17, 0x80FFC040, true);
        // speed and altitude, left of the crosshair
        int kmh = Math.round((float) v.measuredSpeed * 20f * 3.6f);
        String spd = Component.translatable("hud.modernarms.jet.speed", kmh).getString();
        g.drawString(font, spd, cx - 60 - font.width(spd), cy - 20, GREEN, true);
        String alt = Component.translatable("hud.modernarms.vehicle.altitude", Math.round(v.altitude)).getString();
        g.drawString(font, alt, cx - 60 - font.width(alt), cy - 8, GREEN, true);

        // warnings above the crosshair
        boolean blink = (v.tickCount / 5) % 2 == 0;
        int wy = cy - 44;
        boolean air = !v.onGround();
        if (air && v.measuredSpeed < v.stallSpeed() * 0.95 && blink)
            g.drawCenteredString(font, Component.translatable("hud.modernarms.jet.stall"), cx, wy -= 12, RED);
        if (air && pullUp(mc, v) && blink)
            g.drawCenteredString(font, Component.translatable("hud.modernarms.jet.pull_up"), cx, wy -= 12, RED);
        if (air && v.gearDown() && v.altitude > 2)
            g.drawString(font, Component.translatable("hud.modernarms.jet.gear"), tx, ty + 29, 0xC0BBBBBB, true);
        if (!air && v.measuredSpeed < v.stallSpeed() * 0.5)
            g.drawCenteredString(font, Component.translatable("hud.modernarms.jet.takeoff",
                    Math.round((float) v.stallSpeed() * 1.2f * 20f * 3.6f)), cx, cy + 40, AMBER);
        if (v.tickCount < 400 || !air && v.measuredSpeed < 0.05)
            g.drawCenteredString(font, Component.translatable("hud.modernarms.jet.help"), cx, h - 88, 0xC0BBBBBB);

        VehicleWeapon wpn = v.weaponOf(mc.player);
        if (v.type.sideGuns) {
            if (v.orbiting()) g.drawString(font, Component.translatable("message.modernarms.drone.orbit.on"), tx, ty + 41, GREEN, true);
            if (wpn != null && !v.bears(mc.player))
                g.drawCenteredString(font, Component.translatable("hud.modernarms.gunship.left"), cx, cy + 24, AMBER);
        }
        if (wpn != null && wpn.dropped() && bombImpact != null) {
            // continuously computed impact point: a circle with a line down from the nose
            int[] s = project(mc, bombImpact, w, h);
            if (s != null && s[1] < h - 30) {
                circle(g, s[0], s[1], 7, AMBER);
                g.fill(s[0], s[1] - 7, s[0] + 1, s[1] - 28, 0x80FFC040);
                g.fill(s[0] - 1, s[1] - 1, s[0] + 2, s[1] + 2, AMBER);
            } else {
                // below the picture: an arrow at the bottom edge, nose down to bring the point into view
                int x = s != null ? Mth.clamp(s[0], 20, w - 20) : cx;
                g.drawCenteredString(font, "▼", x, h - 112, AMBER);
                g.drawCenteredString(font, Math.round(bombImpact.distanceTo(v.position())) + " m", x, h - 102, AMBER);
            }
        }
        if (wpn == VehicleWeapon.AAM) {
            // the seeker's field of view, and a box on whatever it locks onto
            int r = (int) Math.round(Math.tan(Math.acos(ShellEntity.SEEKER_COS)) * scale(mc, h));
            circle(g, cx, cy, r, 0x60FFFFFF);
            if (lock != null) {
                int[] s = project(mc, lock.getBoundingBox().getCenter(), w, h);
                if (s != null) {
                    int c = blink ? RED : AMBER;
                    box(g, s[0] - 9, s[1] - 9, 18, 18, c);
                    g.drawCenteredString(font, Component.translatable("hud.modernarms.jet.lock"), s[0], s[1] + 12, c);
                }
            }
        }
    }

    private static void update(Minecraft mc, VehicleEntity v) {
        VehicleWeapon wpn = v.weaponOf(mc.player);
        bombImpact = wpn != null && wpn.dropped() ? bombImpact(mc, v, wpn) : null;
        lock = wpn == VehicleWeapon.AAM ? ShellEntity.seekerLock(mc.level, mc.player, mc.player.getEyePosition(), mc.player.getLookAngle()) : null;
    }

    /** Follows a bomb dropped now: the aircraft's velocity, drag and gravity, until it meets the ground. */
    private static Vec3 bombImpact(Minecraft mc, VehicleEntity v, VehicleWeapon wpn) {
        Vec3 at = v.worldPoint(v.type.mountFor(wpn).pivot());
        // the pilot's client flies the aircraft; anyone else sees it move by how far it got since last tick
        Vec3 vel = v.isControlledByLocalInstance() ? v.getDeltaMovement() : new Vec3(v.getX() - v.xo, v.getY() - v.yo, v.getZ() - v.zo);
        return ShellEntity.predictImpact(mc.level, at, vel, ShellEntity.Kind.BOMB, v, 300);
    }

    /** The ground ahead along the present flight path within a couple of seconds. */
    private static boolean pullUp(Minecraft mc, VehicleEntity v) {
        Vec3 vel = v.getDeltaMovement();
        if (vel.y > -0.1) return false;
        Vec3 from = v.position();
        Vec3 to = from.add(vel.scale(PULL_UP_TICKS));
        return mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, v)).getType() != HitResult.Type.MISS;
    }

    private static double scale(Minecraft mc, int h) {
        double fov = Math.toRadians(mc.options.fov().get() * 0.5);
        return (h / 2.0) / Math.tan(fov);
    }

    /** Screen position of a point in the world (null when it is behind the camera). */
    private static int[] project(Minecraft mc, Vec3 p, int w, int h) {
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 d = p.subtract(cam.getPosition());
        Vector3f f = cam.getLookVector(), up = cam.getUpVector(), left = cam.getLeftVector();
        double z = d.x * f.x() + d.y * f.y() + d.z * f.z();
        if (z < 0.5) return null;
        double x = d.x * left.x() + d.y * left.y() + d.z * left.z();
        double y = d.x * up.x() + d.y * up.y() + d.z * up.z();
        double s = scale(mc, h);
        int sx = (int) Math.round(w / 2.0 - x / z * s), sy = (int) Math.round(h / 2.0 - y / z * s);
        if (sx < -50 || sx > w + 50 || sy < -50 || sy > h * 4) return null;
        return new int[]{sx, sy};
    }

    private static void circle(GuiGraphics g, int cx, int cy, int r, int col) {
        int n = Mth.clamp(r * 2, 12, 64);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, col);
        }
    }

    private static void box(GuiGraphics g, int x, int y, int bw, int bh, int col) {
        g.fill(x, y, x + bw, y + 1, col);
        g.fill(x, y + bh - 1, x + bw, y + bh, col);
        g.fill(x, y, x + 1, y + bh, col);
        g.fill(x + bw - 1, y, x + bw, y + bh, col);
    }
}
