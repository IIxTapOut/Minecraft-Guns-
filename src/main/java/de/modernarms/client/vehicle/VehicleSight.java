package de.modernarms.client.vehicle;

import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType.Sight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * First person for whoever works a turret, the way it is done in the big military shooters: the view is not
 * from the seat but through the gunner's sight - a camera on the gun that turns with the turret (at the
 * turret's own speed, the mouse only says where it should go) and elevates with the gun, the hull hidden,
 * a sight reticle over the picture and right-click to zoom. Weapon stations, the helicopter's chin turret and
 * the gunship's sensor give a TV picture instead; rocket launchers a camera over the launcher looking along it.
 * F5 still switches to the chase camera.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class VehicleSight {
    private VehicleSight() {}

    /** The camera: an entity of our own that never joins the world, moved to the sight every tick. */
    private static Entity cam;
    private static VehicleEntity on;
    private static float zoom = 1f, zoomO = 1f;

    /** The vehicle whose sight the local player looks through, or null. */
    public static VehicleEntity active() {
        Minecraft mc = Minecraft.getInstance();
        return cam != null && mc.getCameraEntity() == cam ? on : null;
    }

    /** Hide the vehicle: the gunner looks out of the sight, not at the inside of the turret. */
    public static boolean hidesHull(VehicleEntity v) {
        return v == active() && v.type.sight != Sight.LAUNCHER;
    }

    static boolean operates(VehicleEntity v, Player p) {
        if (v.type.sight == Sight.NONE || v.type.emplacement) return false;
        // an aircraft's pilot flies from the cockpit: the camera is the gunner's
        return v.type.aircraft ? v.gunnerSeatOccupant() == p : v.gunner() == p;
    }

    private static float baseZoom(VehicleEntity v) {
        return switch (v.type.sight) {
            case GUNNER -> 1.35f;
            case CAMERA -> 1.2f;
            default -> 1f;
        };
    }

    private static float fullZoom(VehicleEntity v) {
        return switch (v.type.sight) {
            case GUNNER -> 3.5f;
            case CAMERA -> 4.5f;
            default -> 2f;
        };
    }

    /** Elevation of the view: the gun's - but artillery elevates for range, there the view stays where the player looks. */
    static float pitch(VehicleEntity v, Player p, float pt) {
        if (v.type.sight == Sight.LAUNCHER || v.currentWeapon().artillery())
            return Mth.clamp(p.getViewXRot(pt), -60f, 45f);
        return Mth.lerp(pt, v.prevGunPitch, v.gunPitch);
    }

    static float yaw(VehicleEntity v, float pt) {
        return Mth.rotLerp(pt, v.prevTurretYaw, v.turretYaw);
    }

    private static void place(VehicleEntity v, Player p) {
        Vec3 at = v.turretPoint(v.type.sightPoint);
        cam.setPos(at.x, at.y, at.z);
        cam.setYRot(v.turretYaw);
        cam.setXRot(pitch(v, p, 1f));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        VehicleEntity v = p != null && p.getVehicle() instanceof VehicleEntity ve ? ve : null;
        boolean want = v != null && mc.level != null && mc.options.getCameraType().isFirstPerson() && operates(v, p)
                && !ArtilleryView.active() && !DroneClient.active();
        if (!want) {
            release(mc);
            return;
        }
        if (cam == null || cam.level() != mc.level || on != v) {
            cam = EntityType.MARKER.create(mc.level);
            on = v;
            place(v, p);
            zoom = zoomO = baseZoom(v);
        }
        cam.setOldPosAndRot();
        place(v, p);
        if (mc.getCameraEntity() != cam) mc.setCameraEntity(cam);
        zoomO = zoom;
        float target = mc.screen == null && mc.options.keyUse.isDown() ? fullZoom(v) : baseZoom(v);
        zoom += (target - zoom) * 0.4f;
    }

    private static void release(Minecraft mc) {
        if (cam == null) return;
        if (mc.getCameraEntity() == cam && mc.player != null) mc.setCameraEntity(mc.player);
        cam = null;
        on = null;
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        VehicleEntity v = active();
        Minecraft mc = Minecraft.getInstance();
        if (v == null || mc.player == null) return;
        float pt = (float) e.getPartialTick();
        e.setYaw(yaw(v, pt));
        e.setPitch(pitch(v, mc.player, pt));
        e.setRoll(0f);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (active() == null || !e.usedConfiguredFov()) return;
        e.setFOV(e.getFOV() / Mth.lerp((float) e.getPartialTick(), zoomO, zoom));
    }

    /** Zoomed in, the mouse turns the turret more gently. */
    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent e) {
        if (active() != null) e.setMouseSensitivity(e.getMouseSensitivity() / Math.pow(zoom, 0.6));
    }

    /** No arms holding nothing in front of a vehicle's controls. */
    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof VehicleEntity) e.setCanceled(true);
    }

    /** The own body stays at the seat: not in the picture of the sight. */
    @SubscribeEvent
    public static void onPlayer(RenderPlayerEvent.Pre e) {
        if (active() != null && e.getEntity() == Minecraft.getInstance().player) e.setCanceled(true);
    }

    // ------------------------------------------------------------------ overlay

    private static final int WHITE = 0xE8F0F0F0, DIM = 0x90F0F0F0;

    public static void renderOverlay(GuiGraphics g, Minecraft mc, VehicleEntity v, float pt, int w, int h) {
        LocalPlayer p = mc.player;
        int cx = w / 2, cy = h / 2;
        float camYaw = yaw(v, pt), camPitch = pitch(v, p, pt);
        float z = Mth.lerp(pt, zoomO, zoom);
        switch (v.type.sight) {
            case GUNNER -> gunnerSight(g, mc, cx, cy, w, h, z);
            case CAMERA -> tvCamera(g, mc, v, cx, cy, w, h, z, camYaw, camPitch);
            default -> launcherView(g, mc, v, cx, cy);
        }
        hullIndicator(g, cx, h - 34, Mth.wrapDegrees(Mth.rotLerp(pt, v.yRotO, v.getYRot()) - camYaw));
        // where the mouse wants the turret: the gun follows at its own pace
        double fov = Math.toRadians(mc.options.fov().get() / z * 0.5);
        double scale = (h / 2.0) / Math.tan(fov);
        float dy = Mth.wrapDegrees(p.getViewYRot(pt) - camYaw);
        float dp = v.type.sight == Sight.LAUNCHER || v.currentWeapon().artillery() ? 0f : p.getViewXRot(pt) - camPitch;
        if (Math.abs(dy) > 0.8f || Math.abs(dp) > 0.8f) {
            int mx = cx + (int) Math.round(Math.tan(Math.toRadians(Mth.clamp(dy, -75, 75))) * scale);
            int my = cy + (int) Math.round(Math.tan(Math.toRadians(Mth.clamp(dp, -75, 75))) * scale);
            mx = Mth.clamp(mx, 8, w - 8);
            my = Mth.clamp(my, 8, h - 8);
            for (int i = 0; i <= 4; i++) {
                g.fill(mx - 4 + i, my - i, mx - 3 + i, my - i + 1, 0xD0FFB030);
                g.fill(mx + 4 - i, my - i, mx + 5 - i, my - i + 1, 0xD0FFB030);
                g.fill(mx - 4 + i, my + i, mx - 3 + i, my + i + 1, 0xD0FFB030);
                g.fill(mx + 4 - i, my + i, mx + 5 - i, my + i + 1, 0xD0FFB030);
            }
        }
    }

    /** Main gun sight: round field of view, a chevron on the aim point, stadia lines and range marks below. */
    private static void gunnerSight(GuiGraphics g, Minecraft mc, int cx, int cy, int w, int h, float z) {
        int r = (int) (h * 0.48f);
        for (int y = 0; y < h; y++) {
            int d = y - cy;
            if (Math.abs(d) >= r) {
                g.fill(0, y, w, y + 1, 0xF2080A08);
                continue;
            }
            int half = (int) Math.sqrt((double) r * r - (double) d * d);
            g.fill(0, y, cx - half, y + 1, 0xF2080A08);
            g.fill(cx + half, y, w, y + 1, 0xF2080A08);
            // a soft dark rim just inside the glass
            g.fill(cx - half, y, cx - half + 3, y + 1, 0x60000000);
            g.fill(cx + half - 3, y, cx + half, y + 1, 0x60000000);
        }
        // chevron: its tip is where the gun points
        for (int i = 0; i < 7; i++) {
            g.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, WHITE);
            g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, WHITE);
        }
        // horizontal stadia with ticks
        int len = (int) (r * 0.85f);
        g.fill(cx - len, cy, cx - 14, cy + 1, WHITE);
        g.fill(cx + 14, cy, cx + len, cy + 1, WHITE);
        for (int k = 1; k * 18 + 14 < len; k++) {
            int t = k % 2 == 0 ? 5 : 3;
            g.fill(cx - 14 - k * 18, cy - t, cx - 13 - k * 18, cy, WHITE);
            g.fill(cx + 13 + k * 18, cy - t, cx + 14 + k * 18, cy, WHITE);
        }
        // range marks under the chevron (hundreds of metres)
        Font font = mc.font;
        for (int k = 1; k <= 4; k++) {
            int y = cy + 10 + k * 11;
            g.fill(cx - (k % 2 == 0 ? 6 : 3), y, cx + (k % 2 == 0 ? 7 : 4), y + 1, DIM);
            if (k % 2 == 0) g.drawString(font, String.valueOf(k * 2), cx + 10, y - 3, DIM, false);
        }
        g.drawString(font, String.format("%.1f×", z * 2.5f), cx + r / 2, cy + r / 2 + 10, DIM, false);
    }

    /** Remote weapon / sensor camera: a TV picture with corner brackets, a gapped cross and the bearing. */
    private static void tvCamera(GuiGraphics g, Minecraft mc, VehicleEntity v, int cx, int cy, int w, int h, float z,
                                 float yaw, float pitch) {
        g.fill(0, 0, w, h, 0x1A203828);
        int bx = (int) (w * 0.3f), by = (int) (h * 0.3f), b = 14;
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2) {
                int x = cx + sx * bx, y = cy + sy * by;
                g.fill(Math.min(x, x - sx * b), y, Math.max(x, x - sx * b) + 1, y + 1, WHITE);
                g.fill(x, Math.min(y, y - sy * b), x + 1, Math.max(y, y - sy * b) + 1, WHITE);
            }
        g.fill(cx - 22, cy, cx - 6, cy + 1, WHITE);
        g.fill(cx + 7, cy, cx + 23, cy + 1, WHITE);
        g.fill(cx, cy - 22, cx + 1, cy - 6, WHITE);
        g.fill(cx, cy + 7, cx + 1, cy + 23, WHITE);
        g.fill(cx - 2, cy - 2, cx + 3, cy - 1, WHITE);
        g.fill(cx - 2, cy + 2, cx + 3, cy + 3, WHITE);
        g.fill(cx - 2, cy - 2, cx - 1, cy + 3, WHITE);
        g.fill(cx + 2, cy - 2, cx + 3, cy + 3, WHITE);
        Font font = mc.font;
        boolean narrow = z > 2.5f;
        g.drawString(font, (v.type.aircraft ? "TV  " : "") + (narrow ? "NFOV  " : "WFOV  ") + String.format("%.1f×", z * 2f),
                cx - bx, cy - by - 12, WHITE, false);
        g.drawString(font, String.format("AZ %03d°  EL %+d°", Math.floorMod(Math.round(yaw + 180f), 360), Math.round(-pitch)),
                cx + bx - 100, cy - by - 12, WHITE, false);
    }

    /** Over the launcher: a light cross; the fire control shows range and whether the pod is on target. */
    private static void launcherView(GuiGraphics g, Minecraft mc, VehicleEntity v, int cx, int cy) {
        g.fill(cx - 8, cy, cx - 2, cy + 1, WHITE);
        g.fill(cx + 3, cy, cx + 9, cy + 1, WHITE);
        g.fill(cx, cy - 8, cx + 1, cy - 2, WHITE);
        g.fill(cx, cy + 3, cx + 1, cy + 9, WHITE);
        if (v.currentWeapon().artillery()) {
            boolean on = v.onTarget();
            VehicleClient.drawFireControl(g, mc, v, cx, cy, on);
            int col = on ? 0xE060FF60 : 0xE0FFB030;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                int px = cx + (int) Math.round(Math.cos(a) * 7), py = cy + (int) Math.round(Math.sin(a) * 7);
                g.fill(px, py, px + 1, py + 1, col);
            }
        }
    }

    /** Small plan view at the bottom: the hull as it lies, the turret (gun up) as the view looks. */
    private static void hullIndicator(GuiGraphics g, int x, int y, float rel) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(rel));
        g.fill(-6, -10, 6, -9, WHITE);
        g.fill(-6, 9, 6, 10, WHITE);
        g.fill(-6, -10, -5, 10, WHITE);
        g.fill(5, -10, 6, 10, WHITE);
        g.fill(-2, -13, 3, -10, DIM); // the front of the hull
        g.pose().popPose();
        g.fill(x - 3, y - 3, x + 4, y + 4, WHITE);
        g.fill(x, y - 14, x + 1, y - 3, WHITE);
    }
}
