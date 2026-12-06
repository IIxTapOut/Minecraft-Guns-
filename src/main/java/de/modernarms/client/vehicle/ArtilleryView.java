package de.modernarms.client.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.client.ModKeys;
import de.modernarms.network.VehicleTargetPayload;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Map view for indirect fire: the gunner of a rocket truck or mortar looks straight down on the target area from high
 * above, moves the target point with the mouse (or WASD), changes the height with the mouse wheel - and the launcher
 * lays itself on the point in the middle of the screen. The ability key (H) switches it on and off.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class ArtilleryView {
    private static final double MIN_HEIGHT = 30, MAX_HEIGHT = 160;
    private static Marker camera;
    private static VehicleEntity vehicle;
    private static double tx, tz, height = 70;
    private static float upYaw, holdYaw, holdPitch;
    private static CameraType cameraBefore;
    private static int sendTimer;

    private ArtilleryView() {}

    public static boolean active() {
        return camera != null;
    }

    /** The vehicle the local player works the indirect-fire weapon of. */
    private static VehicleEntity artillery(LocalPlayer p) {
        if (p != null && p.getVehicle() instanceof VehicleEntity v && v.gunner() == p && v.currentWeapon().artillery()) return v;
        return null;
    }

    /** The ability key: map view on artillery, otherwise the vehicle's own ability on the server. */
    public static boolean toggle(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (active()) {
            stop(mc);
            return true;
        }
        VehicleEntity v = artillery(p);
        if (v == null) return false;
        start(mc, p, v);
        return true;
    }

    private static void start(Minecraft mc, LocalPlayer p, VehicleEntity v) {
        vehicle = v;
        upYaw = holdYaw = p.getYRot();
        holdPitch = p.getXRot();
        // start over where the gunner was looking (or a little way ahead)
        Vec3 aim = v.aimPoint != null ? v.aimPoint : p.position().add(Vec3.directionFromRotation(0, upYaw).scale(60));
        tx = aim.x;
        tz = aim.z;
        camera = new Marker(EntityType.MARKER, mc.level);
        place(true);
        cameraBefore = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
        send(true);
    }

    public static void stop(Minecraft mc) {
        if (camera == null) return;
        camera = null;
        if (mc.player != null) {
            mc.setCameraEntity(mc.player);
            mc.player.setYRot(holdYaw);
            mc.player.setXRot(holdPitch);
        }
        if (cameraBefore != null) mc.options.setCameraType(cameraBefore);
        cameraBefore = null;
        send(false);
        vehicle = null;
    }

    private static double ground(double x, double z) {
        var level = Minecraft.getInstance().level;
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
    }

    private static void place(boolean jump) {
        double y = ground(tx, tz) + height;
        if (jump) camera.moveTo(tx, y, tz, upYaw, 90f);
        camera.setOldPosAndRot();
        camera.setPos(tx, y, tz);
        camera.setYRot(upYaw);
        camera.setXRot(90f);
    }

    private static void send(boolean on) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new VehicleTargetPayload(on, tx, on ? ground(tx, tz) : 0, tz));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (camera == null) return;
        if (p == null || artillery(p) != vehicle || vehicle.isRemoved()) {
            stop(mc);
            return;
        }
        // the mouse moves the map instead of the gunner's head
        float dYaw = Mth.wrapDegrees(p.getYRot() - holdYaw), dPitch = p.getXRot() - holdPitch;
        p.setYRot(holdYaw);
        p.setXRot(holdPitch);
        p.yRotO = holdYaw;
        p.xRotO = holdPitch;
        double k = height * 0.025;
        double fwd = -dPitch * k + p.input.forwardImpulse * height * 0.03;
        double right = dYaw * k - p.input.leftImpulse * height * 0.03;
        double r = Math.toRadians(upYaw);
        tx += -Math.sin(r) * fwd - Math.cos(r) * right;
        tz += Math.cos(r) * fwd - Math.sin(r) * right;
        // keep the map within reach of the radio
        Vec3 off = new Vec3(tx - vehicle.getX(), 0, tz - vehicle.getZ());
        if (off.length() > VehicleEntity.MAP_RANGE - 1) {
            off = off.normalize().scale(VehicleEntity.MAP_RANGE - 1);
            tx = vehicle.getX() + off.x;
            tz = vehicle.getZ() + off.z;
        }
        place(false);
        if (++sendTimer % 2 == 0 || fwd != 0 || right != 0) send(true);
    }

    @SubscribeEvent
    public static void hand(net.neoforged.neoforge.client.event.RenderHandEvent e) {
        if (camera != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent e) {
        if (camera == null) return;
        height = Mth.clamp(height * (e.getScrollDeltaY() > 0 ? 0.85 : 1.18), MIN_HEIGHT, MAX_HEIGHT);
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void guiLayer(RenderGuiLayerEvent.Pre e) {
        if (camera != null && (e.getName().equals(VanillaGuiLayers.CROSSHAIR) || e.getName().equals(VanillaGuiLayers.EXPERIENCE_BAR)))
            e.setCanceled(true);
    }

    /** Reticle on the target point, the circle the rounds scatter in, range and state of the fire control. */
    public static void render(GuiGraphics g, DeltaTracker dt) {
        if (camera == null || vehicle == null) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        // a little vignette so the map reads as a sight picture
        g.fill(0, 0, w, 18, 0x80000000);
        g.fill(0, h - 18, w, h, 0x80000000);
        boolean ok = vehicle.aimState == VehicleEntity.AimState.OK;
        boolean on = ok && vehicle.onTarget();
        int col = on ? 0xFF60FF60 : ok ? 0xFFFFC040 : 0xFFFF6040;
        // scatter circle: ~6 blocks, on screen at this height
        double fov = Math.toRadians(mc.options.fov().get() * 0.5);
        double px = (h / 2.0) / Math.tan(fov) / height;
        int rad = Math.max(6, (int) Math.round(6 * px));
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            int x = cx + (int) Math.round(Math.cos(a) * rad), y = cy + (int) Math.round(Math.sin(a) * rad);
            g.fill(x, y, x + 1, y + 1, col);
        }
        g.fill(cx - 12, cy, cx - 3, cy + 1, col);
        g.fill(cx + 4, cy, cx + 13, cy + 1, col);
        g.fill(cx, cy - 12, cx + 1, cy - 3, col);
        g.fill(cx, cy + 4, cx + 1, cy + 13, col);
        // the launcher's own position, as an arrow at the screen edge if it is off the map
        double r = Math.toRadians(upYaw);
        double dx = vehicle.getX() - tx, dz = vehicle.getZ() - tz;
        double sx = (-dx * Math.cos(r) - dz * Math.sin(r)) * px;
        double sy = (dx * Math.sin(r) - dz * Math.cos(r)) * px;
        int vx = cx + (int) Mth.clamp(sx, -cx + 8, cx - 8), vy = cy + (int) Mth.clamp(sy, -cy + 24, cy - 24);
        g.fill(vx - 3, vy - 3, vx + 4, vy + 4, 0xFF3070FF);
        g.fill(vx - 2, vy - 2, vx + 3, vy + 3, 0xFFFFFFFF);
        Component state = switch (vehicle.aimState) {
            case NONE -> Component.translatable("hud.modernarms.artillery.no_target");
            case OUT_OF_RANGE -> Component.translatable("hud.modernarms.artillery.out_of_range", Math.round(vehicle.aimDistance),
                    Math.round(vehicle.ballistics().maxRange(vehicle.aimHeight)));
            case TOO_CLOSE -> Component.translatable("hud.modernarms.artillery.too_close", Math.round(vehicle.aimDistance));
            case OK -> Component.translatable("hud.modernarms.artillery.range_fcs", Math.round(vehicle.aimDistance),
                    String.format(java.util.Locale.ROOT, "%.1f", vehicle.ballistics().flightTicks(vehicle.solution, vehicle.aimHeight) / 20f));
        };
        g.drawCenteredString(font, state, cx, cy + rad + 8, col);
        if (vehicle.reloadTicks() > 8) g.drawCenteredString(font, Component.translatable(
                vehicle.currentWeapon() == de.modernarms.vehicle.VehicleWeapon.ROCKETS ? "hud.modernarms.vehicle.pod_loading" : "hud.modernarms.vehicle.loading"),
                cx, cy + rad + 20, 0xFFE0A030);
        g.drawCenteredString(font, Component.translatable("hud.modernarms.map.title"), cx, 5, 0xFFE8C547);
        g.drawCenteredString(font, Component.translatable("hud.modernarms.map.controls", ModKeys.ABILITY.getTranslatedKeyMessage()),
                cx, h - 13, 0xFFCCCCCC);
    }
}
