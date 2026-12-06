package de.modernarms.client.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ModernArms;
import de.modernarms.client.ModKeys;
import de.modernarms.network.VehicleTargetPayload;
import de.modernarms.vehicle.Artillery;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Artillery view for every indirect-fire weapon (rocket launchers, howitzers, mortars): the camera hangs high and
 * steep over the target area, turned along the line of fire, and the gunner moves the target point with the mouse.
 * The launcher lays itself on it; on the ground an ellipse shows where the rounds would come down with the barrel
 * where it is right now - it slides onto the target as the turret swings round and the barrel comes up, and goes
 * green once it sits there. The arc of the round is drawn, and if it runs into a hill or a wall on the way the view
 * says so.
 * <p>
 * It is the gunner's main view: it opens by itself when he takes the gun (in the gunner's seat or at a mortar).
 * The ability key (H) switches to the direct view - the launcher camera or the gunner's sight, for firing straight
 * at what is in front - and back. A driver working the launcher alone opens it with H once he has stopped.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class ArtilleryView {
    private static final double MIN_HEIGHT = 25, MAX_HEIGHT = 170;
    /** Camera pitch: steep, but not straight down, so the ground keeps some depth. */
    private static final float PITCH = 62f;
    private static Marker camera;
    private static VehicleEntity vehicle;
    private static double tx, tz, height = 70;
    private static float upYaw, holdYaw, holdPitch;
    private static CameraType cameraBefore;
    private static int sendTimer;
    /** The vehicle the view was last opened on by itself (it opens once per taking the gun). */
    private static int autoFor = -1;
    /** Prediction for the barrel as it lies: arc, impact, scatter (across, along the line of fire), bearing. */
    private static List<Vec3> arc = List.of();
    private static Vec3 impact;
    private static boolean landed, blocked;
    private static double across, along;
    private static float impactBearing;

    private ArtilleryView() {}

    public static boolean active() {
        return camera != null;
    }

    /** The vehicle the local player works the indirect-fire weapon of. */
    private static VehicleEntity artillery(LocalPlayer p) {
        if (p != null && p.getVehicle() instanceof VehicleEntity v && v.gunner() == p && v.currentWeapon().artillery()) return v;
        return null;
    }

    /** Whether the view opens by itself: for a gunner of his own, or at a mortar - not for a driver who also drives. */
    static boolean opensItself(VehicleEntity v, LocalPlayer p) {
        return v.type.emplacement || (v.gunnerSeatOccupant() == p && v.type.gunnerSeat >= 0);
    }

    /** The ability key: switches between the artillery view and the direct view; otherwise the vehicle's own ability. */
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
        holdYaw = p.getYRot();
        holdPitch = p.getXRot();
        // start over where the gunner was looking, or some way out along the launcher
        Vec3 aim = v.designated() != null ? v.designated() : v.aimPoint;
        if (aim == null || aim.distanceTo(v.position()) < 20 || v.aimState != VehicleEntity.AimState.OK) {
            // somewhere in the middle of what the weapon can reach
            Artillery.Profile b = v.ballistics();
            double lo = Math.max(b.minRange(0), v.type.cabClearance ? b.range(12, 0) : 0), hi = b.maxRange(0);
            double reach = Mth.clamp(lo + (hi - lo) * 0.55, 30, VehicleEntity.MAP_RANGE * 0.6);
            aim = v.position().add(Vec3.directionFromRotation(0, holdYaw).scale(reach));
        }
        tx = aim.x;
        tz = aim.z;
        upYaw = bearingTo(v, tx, tz, holdYaw);
        height = Mth.clamp(v.ballistics().maxRange(0) * 0.28, 35, 95);
        camera = new Marker(EntityType.MARKER, mc.level);
        place(true);
        cameraBefore = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
        autoFor = v.getId();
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
        arc = List.of();
        impact = null;
    }

    private static float bearingTo(VehicleEntity v, double x, double z, float fallback) {
        double dx = x - v.getX(), dz = z - v.getZ();
        if (dx * dx + dz * dz < 100) return fallback;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static double ground(double x, double z) {
        var level = Minecraft.getInstance().level;
        if (!loaded(x, z)) return fallbackGround();
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
    }

    private static boolean loaded(double x, double z) {
        // (a client level answers hasChunk with true for anything; ask for the chunk itself)
        return Minecraft.getInstance().level.getChunkSource().getChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4,
                net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null;
    }

    /** Beyond the terrain the client has loaded: the height of the target the fire control works with. */
    private static double fallbackGround() {
        VehicleEntity v = vehicle;
        if (v == null) return Minecraft.getInstance().player.getY();
        return v.aimState != VehicleEntity.AimState.NONE ? v.muzzlePos().y + v.aimHeight : v.getY();
    }

    /** Camera high above and behind the target point, looking down on it along the line of fire. */
    private static void place(boolean jump) {
        double back = height / Math.tan(Math.toRadians(PITCH));
        double r = Math.toRadians(upYaw);
        double x = tx + Math.sin(r) * back, z = tz - Math.cos(r) * back;
        double y = ground(tx, tz) + height;
        if (jump) camera.moveTo(x, y, z, upYaw, PITCH);
        camera.setOldPosAndRot();
        camera.setPos(x, y, z);
        camera.setYRot(upYaw);
        camera.setXRot(PITCH);
    }

    private static void send(boolean on) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new VehicleTargetPayload(on, tx, on ? ground(tx, tz) : 0, tz));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (camera == null) {
            VehicleEntity v = artillery(p);
            if (v == null) autoFor = -1;
            else if (autoFor != v.getId() && opensItself(v, p) && mc.screen == null && !DroneClient.active()) start(mc, p, v);
            return;
        }
        if (p == null || artillery(p) != vehicle || vehicle.isRemoved()) {
            stop(mc);
            return;
        }
        // the mouse moves the target instead of the gunner's head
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
        // keep the target within reach of the radio
        Vec3 off = new Vec3(tx - vehicle.getX(), 0, tz - vehicle.getZ());
        if (off.length() > VehicleEntity.MAP_RANGE - 1) {
            off = off.normalize().scale(VehicleEntity.MAP_RANGE - 1);
            tx = vehicle.getX() + off.x;
            tz = vehicle.getZ() + off.z;
        }
        // the view turns slowly with the line of fire, so "up" stays "away from the launcher"
        upYaw = Mth.approachDegrees(upYaw, bearingTo(vehicle, tx, tz, upYaw), 1.5f);
        place(false);
        if (++sendTimer % 2 == 0 || fwd != 0 || right != 0) send(true);
        predict(mc);
    }

    /** Follows the round from the barrel as it lies now: where it comes down, how widely, and whether it gets there. */
    private static void predict(Minecraft mc) {
        VehicleEntity v = vehicle;
        VehicleWeapon w = v.currentWeapon();
        Artillery.Profile b = v.ballistics();
        Vec3 muzzle = v.muzzlePos(w);
        double elevation = -v.gunPitch;
        Artillery.Impact hit = Artillery.impact(mc.level, b, muzzle, v.turretYaw, elevation);
        arc = hit.arc();
        impact = hit.point();
        landed = hit.landed();
        if (!landed) {
            // the arc ran on into terrain the client has not loaded: it comes down at the target's height
            double gy = fallbackGround();
            for (int i = 1; i < arc.size(); i++) {
                Vec3 a = arc.get(i - 1), c = arc.get(i);
                if (c.y < a.y && a.y >= gy && c.y < gy) {
                    impact = a.lerp(c, (a.y - gy) / (a.y - c.y));
                    var cut = new java.util.ArrayList<>(arc.subList(0, i));
                    cut.add(impact);
                    arc = cut;
                    landed = true;
                    break;
                }
            }
        }
        impactBearing = v.turretYaw;
        double dist = Math.hypot(impact.x - muzzle.x, impact.z - muzzle.z);
        double[] s = Artillery.dispersion(b, elevation, dist, impact.y - muzzle.y, v.spread(w));
        across = s[0];
        along = s[1];
        // laid on the target, but the round comes down well short of it: something is in the way
        blocked = landed && v.onTarget() && dist < v.aimDistance - Math.max(6, along * 1.5);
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

    /** Colour of the impact marks: green on target, amber while the launcher lays, red if it cannot get there. */
    private static float[] colour() {
        VehicleEntity v = vehicle;
        if (blocked || v.aimState == VehicleEntity.AimState.OUT_OF_RANGE || v.aimState == VehicleEntity.AimState.TOO_CLOSE)
            return new float[]{1f, 0.3f, 0.2f};
        return v.onTarget() ? new float[]{0.35f, 1f, 0.35f} : new float[]{1f, 0.75f, 0.2f};
    }

    /** The arc of the round, the scatter ellipse on the ground and a marker over the launcher, drawn into the world. */
    @SubscribeEvent
    public static void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || camera == null || vehicle == null || impact == null) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        float[] c = colour();
        double scale = Math.max(1, height / 50);
        // the arc, dashed, fading in from the muzzle
        for (int i = 0; i + 1 < arc.size(); i += 2) {
            float a = (float) Math.min(0.7, 0.15 + i * 0.03);
            ribbon(vc, m, arc.get(i), arc.get(i + 1), cam, 0.09 * scale, 1f, 0.9f, 0.6f, a);
        }
        // the scatter ellipse where the rounds would land, lying on the ground
        double rad = Math.toRadians(impactBearing);
        Vec3 f = new Vec3(-Math.sin(rad), 0, Math.cos(rad)), side = new Vec3(Math.cos(rad), 0, Math.sin(rad));
        Vec3 prev = null;
        for (int i = 0; i <= 64; i++) {
            double t = i * Math.PI * 2 / 64;
            Vec3 p = impact.add(f.scale(Math.cos(t) * along)).add(side.scale(Math.sin(t) * across));
            p = new Vec3(p.x, Math.max(ground(p.x, p.z), impact.y - 3) + 0.12, p.z);
            if (prev != null) flat(vc, m, prev, p, 0.3 * scale, c[0], c[1], c[2], 0.85f);
            prev = p;
        }
        // centre of the impact: a small cross
        Vec3 ic = new Vec3(impact.x, impact.y + 0.12, impact.z);
        flat(vc, m, ic.add(f.scale(-1.2 * scale)), ic.add(f.scale(1.2 * scale)), 0.14 * scale, c[0], c[1], c[2], 0.9f);
        flat(vc, m, ic.add(side.scale(-1.2 * scale)), ic.add(side.scale(1.2 * scale)), 0.14 * scale, c[0], c[1], c[2], 0.9f);
        // target area beyond the terrain the client has: a map grid at the target's height to aim by
        if (!loaded(tx, tz)) {
            double gy = fallbackGround() + 0.05, step = 10, half = 80;
            double x0 = Math.floor((tx - half) / step) * step, z0 = Math.floor((tz - half) / step) * step;
            for (double gx = x0; gx <= tx + half; gx += step)
                flat(vc, m, new Vec3(gx, gy, z0), new Vec3(gx, gy, z0 + 2 * half), 0.12 * scale, 0.55f, 0.75f, 0.55f, 0.45f);
            for (double gz = z0; gz <= tz + half; gz += step)
                flat(vc, m, new Vec3(x0, gy, gz), new Vec3(x0 + 2 * half, gy, gz), 0.12 * scale, 0.55f, 0.75f, 0.55f, 0.45f);
        }
        // the launcher's own position: a blue post that shows from far off
        Vec3 base = vehicle.position();
        ribbon(vc, m, base, base.add(0, 14, 0), cam, 0.25 * scale, 0.3f, 0.55f, 1f, 0.55f);
        buffers.endBatch(RenderType.debugQuads());
        ps.popPose();
    }

    /** A strip facing the camera (for the arc). */
    private static void ribbon(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 cam, double width,
                               float r, float g, float bl, float alpha) {
        Vec3 d = b.subtract(a);
        Vec3 s = d.cross(cam.subtract(a));
        if (s.lengthSqr() < 1e-8) return;
        quad(vc, m, a, b, s.normalize().scale(width * 0.5), r, g, bl, alpha);
    }

    /** A strip lying flat (for the marks on the ground). */
    private static void flat(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, double width, float r, float g, float bl, float alpha) {
        Vec3 d = b.subtract(a);
        Vec3 s = new Vec3(-d.z, 0, d.x);
        if (s.lengthSqr() < 1e-8) return;
        quad(vc, m, a, b, s.normalize().scale(width * 0.5), r, g, bl, alpha);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 s, float r, float g, float bl, float alpha) {
        Vec3[] q = {a.subtract(s), a.add(s), b.add(s), b.subtract(s)};
        for (int i = 0; i < 4; i++) vc.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(r, g, bl, alpha);
        for (int i = 3; i >= 0; i--) vc.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(r, g, bl, alpha);
    }

    /** Target reticle, the fire control's state, laying and scatter, mode and controls. */
    public static void render(GuiGraphics g, DeltaTracker dt) {
        if (camera == null || vehicle == null) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        VehicleEntity v = vehicle;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        g.fill(0, 0, w, 18, 0x80000000);
        g.fill(0, h - 18, w, h, 0x80000000);
        // the target point: an open reticle at the centre (the ellipse on the ground shows where the rounds go)
        int col = 0xFFFFFFFF;
        g.fill(cx - 14, cy, cx - 4, cy + 1, col);
        g.fill(cx + 5, cy, cx + 15, cy + 1, col);
        g.fill(cx, cy - 14, cx + 1, cy - 4, col);
        g.fill(cx, cy + 5, cx + 1, cy + 15, col);
        g.fill(cx, cy, cx + 1, cy + 1, col);
        boolean ok = v.aimState == VehicleEntity.AimState.OK;
        int stateCol = !ok || blocked ? 0xFFFF6040 : v.onTarget() ? 0xFF60FF60 : 0xFFFFC040;
        Component state = switch (v.aimState) {
            case NONE -> Component.translatable("hud.modernarms.artillery.no_target");
            case OUT_OF_RANGE -> Component.translatable("hud.modernarms.artillery.out_of_range", Math.round(v.aimDistance),
                    Math.round(v.ballistics().maxRange(v.aimHeight)));
            case TOO_CLOSE -> Component.translatable("hud.modernarms.artillery.too_close", Math.round(v.aimDistance));
            case OK -> Component.translatable("hud.modernarms.artillery.range_fcs", Math.round(v.aimDistance),
                    String.format(java.util.Locale.ROOT, "%.1f", v.ballistics().flightTicks(v.solution, v.aimHeight) / 20f));
        };
        int y = cy + 24;
        g.drawCenteredString(font, state, cx, y, stateCol);
        y += 12;
        if (ok) {
            Component lay = blocked ? Component.translatable("hud.modernarms.artyview.blocked")
                    : v.onTarget() ? Component.translatable("hud.modernarms.artyview.on_target")
                    : Component.translatable("hud.modernarms.artyview.laying");
            g.drawCenteredString(font, lay, cx, y, stateCol);
            y += 12;
        }
        if (!loaded(tx, tz)) {
            g.drawCenteredString(font, Component.translatable("hud.modernarms.artyview.blind"), cx, y, 0xFFB0D0B0);
            y += 12;
        }
        if (v.reloadTicks() > 8) g.drawCenteredString(font, Component.translatable(
                v.currentWeapon() == VehicleWeapon.ROCKETS ? "hud.modernarms.vehicle.pod_loading" : "hud.modernarms.vehicle.loading"),
                cx, y, 0xFFE0A030);
        g.drawCenteredString(font, Component.translatable("hud.modernarms.artyview.title",
                Component.translatable("vehicle_weapon.modernarms." + v.currentWeapon().id)), cx, 5, 0xFFE8C547);
        g.drawString(font, Component.translatable("hud.modernarms.artyview.scatter", Math.round(across), Math.round(along)),
                w - 8 - font.width(Component.translatable("hud.modernarms.artyview.scatter", Math.round(across), Math.round(along))), 24, 0xFFDDDDDD);
        g.drawCenteredString(font, Component.translatable("hud.modernarms.artyview.controls",
                ModKeys.FIRE_MODE.getTranslatedKeyMessage(), ModKeys.ABILITY.getTranslatedKeyMessage()), cx, h - 13, 0xFFCCCCCC);
    }

    /** Hint for the direct view of an indirect-fire weapon: the key back to the artillery view. */
    public static void directHint(GuiGraphics g, Minecraft mc, VehicleEntity v, int w, int h) {
        if (mc.player == null || artillery(mc.player) != v) return;
        g.drawCenteredString(mc.font, Component.translatable("hud.modernarms.artyview.hint", ModKeys.ABILITY.getTranslatedKeyMessage()),
                w / 2, h - 72, 0xFFE8C547);
    }
}
