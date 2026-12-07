package de.modernarms.client.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.client.ModKeys;
import de.modernarms.network.DroneInputPayload;
import de.modernarms.network.VehicleActionPayload;
import de.modernarms.network.VehicleActionPayload.Action;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Flying a drone from its terminal: the view moves to the drone's camera (the mouse aims it), the keys fly the drone,
 * the body stays at the desk. The server simulates the drone; this side only sends the keys and draws the picture.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class DroneClient {
    private static int droneId = -1;
    private static CameraType cameraBefore;
    private static boolean fireSent;
    private static int missing;
    /** Ticks since the link came up (the help line fades out). */
    private static int linkedTicks;

    private DroneClient() {}

    /** From the server: now flying drone id (-1: link ended). */
    public static void link(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (id < 0) {
            release(mc);
            return;
        }
        if (droneId < 0) cameraBefore = mc.options.getCameraType();
        droneId = id;
        missing = 0;
        linkedTicks = 0;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    /** Where the operator stands at the terminal: held there while the land round them may not be loaded. */
    private static net.minecraft.world.phys.Vec3 standing;

    /** The operator stays put (no falling through land the client has dropped while the view is out at the drone). */
    private static void holdOperator(Minecraft mc) {
        if (standing == null) standing = mc.player.position();
        mc.player.setNoGravity(true);
        mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        mc.player.fallDistance = 0;
        if (mc.player.position().distanceToSqr(standing) > 1e-4) mc.player.setPos(standing);
    }

    private static void release(Minecraft mc) {
        if (droneId < 0) return;
        droneId = -1;
        if (mc.player != null && standing != null) mc.player.setNoGravity(false);
        standing = null;
        if (fireSent) PacketDistributor.sendToServer(new VehicleActionPayload(Action.FIRE, false));
        fireSent = false;
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (cameraBefore != null) mc.options.setCameraType(cameraBefore);
        cameraBefore = null;
    }

    public static boolean active() {
        return droneId >= 0;
    }

    /** The drone being flown, if the client has it. */
    public static VehicleEntity drone() {
        Minecraft mc = Minecraft.getInstance();
        return droneId >= 0 && mc.level != null && mc.level.getEntity(droneId) instanceof VehicleEntity v ? v : null;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (!active()) return;
        if (mc.player == null || mc.level == null) {
            droneId = -1;
            return;
        }
        holdOperator(mc);
        VehicleEntity d = drone();
        if (d == null) {
            // not here yet (or gone): give up after a few seconds
            if (++missing > 200) {
                PacketDistributor.sendToServer(new DroneInputPayload(0, 0, mc.player.getYRot(), mc.player.getXRot(), false, false, true));
                release(mc);
            }
            return;
        }
        missing = 0;
        linkedTicks++;
        if (mc.getCameraEntity() != d) mc.setCameraEntity(d);
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.FIRST_PERSON);
        boolean free = mc.screen == null;
        var o = mc.options;
        float fwd = free ? (o.keyUp.isDown() ? 1f : 0f) - (o.keyDown.isDown() ? 1f : 0f) : 0f;
        float steer = free ? (o.keyLeft.isDown() ? 1f : 0f) - (o.keyRight.isDown() ? 1f : 0f) : 0f;
        boolean exit = free && o.keyShift.isDown();
        PacketDistributor.sendToServer(new DroneInputPayload(fwd, steer, mc.player.getYRot(), mc.player.getXRot(), free && o.keyJump.isDown(), free && o.keySprint.isDown(), exit));
        if (exit) {
            release(mc);
            return;
        }
        boolean fire = free && o.keyAttack.isDown();
        if (fire != fireSent) {
            PacketDistributor.sendToServer(new VehicleActionPayload(Action.FIRE, fire));
            fireSent = fire;
        }
        // the controller stays in hand: no switching hotbar slots while flying
        for (var k : o.keyHotbarSlots) while (k.consumeClick()) ;
        while (o.keySwapOffhand.consumeClick()) ;
        while (o.keyDrop.consumeClick()) ;
        while (ModKeys.ABILITY.consumeClick()) PacketDistributor.sendToServer(new VehicleActionPayload(Action.ABILITY, true));
        while (ModKeys.FLASHLIGHT.consumeClick()) PacketDistributor.sendToServer(new VehicleActionPayload(Action.LIGHT, true));
        while (ModKeys.FIRE_MODE.consumeClick()) PacketDistributor.sendToServer(new VehicleActionPayload(Action.SWITCH_WEAPON, true));
    }

    /** The body at the terminal does not walk off while the keys fly the drone. */
    @SubscribeEvent
    public static void onMovement(MovementInputUpdateEvent e) {
        if (!active()) return;
        var in = e.getInput();
        in.forwardImpulse = in.leftImpulse = 0f;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    /** The camera looks where the mouse points, not along the drone's nose. */
    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (!active() || mc.player == null || mc.getCameraEntity() != drone()) return;
        float pt = (float) e.getPartialTick();
        e.setYaw(mc.player.getViewYRot(pt));
        e.setPitch(mc.player.getViewXRot(pt));
        e.setRoll(0f);
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        if (active()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        if (active()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered e) {
        if (active()) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    /** Right mouse button: the camera zooms in. */
    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent e) {
        if (active() && Minecraft.getInstance().options.keyUse.isDown()) e.setNewFovModifier(e.getNewFovModifier() / 4f);
    }

    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre e) {
        if (!active()) return;
        var n = e.getName();
        if (n.equals(VanillaGuiLayers.CROSSHAIR) || n.equals(VanillaGuiLayers.HOTBAR) || n.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || n.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || n.equals(VanillaGuiLayers.SELECTED_ITEM_NAME)
                || n.equals(VanillaGuiLayers.FOOD_LEVEL) || n.equals(VanillaGuiLayers.ARMOR_LEVEL)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        droneId = -1;
        standing = null;
        cameraBefore = null;
        fireSent = false;
    }

    // ------------------------------------------------------------------ the operator's screen

    private static final int GREEN = 0xFF8CF08C, AMBER = 0xFFFFC040, RED = 0xFFFF5040;

    public static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        VehicleEntity d = drone();
        if (d == null || mc.options.hideGui || mc.player == null) return;
        if (d.thermalOn()) de.modernarms.client.GearClient.thermalScreen(g, mc);
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        // reticle: a box with a gapped cross, range marks along the edges of the picture
        int col = 0xD0E8FFE8;
        g.fill(cx - 22, cy - 1, cx - 6, cy, col);
        g.fill(cx + 6, cy - 1, cx + 22, cy, col);
        g.fill(cx - 1, cy - 22, cx, cy - 6, col);
        g.fill(cx - 1, cy + 6, cx, cy + 22, col);
        box(g, cx - 34, cy - 34, 68, 68, 0x90E8FFE8);
        for (int i = 1; i < 10; i++) {
            g.fill(w * i / 10, 0, w * i / 10 + 1, 5, 0x80E8FFE8);
            g.fill(w * i / 10, h - 5, w * i / 10 + 1, h, 0x80E8FFE8);
        }
        // what is under the crosshair, as the camera sees it
        float pt = dt.getGameTimeDeltaPartialTick(true);
        Vec3 eye = d.getEyePosition(pt);
        Vec3 look = Vec3.directionFromRotation(mc.player.getViewXRot(pt), mc.player.getViewYRot(pt));
        HitResult hit = mc.level.clip(new ClipContext(eye, eye.add(look.scale(400)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, d));
        Component target = hit.getType() == HitResult.Type.MISS ? Component.translatable("hud.modernarms.drone.no_target")
                : Component.translatable("hud.modernarms.drone.target", Math.round(hit.getLocation().distanceTo(eye)));
        g.drawCenteredString(font, target, cx, cy + 40, GREEN);

        // flight data, top left
        int x = 8, y = 10;
        double stall = d.stallSpeed();
        int kmh = Math.round((float) d.measuredSpeed * 20f * 3.6f);
        int heading = Math.floorMod(Math.round(d.getYRot() + 180f), 360);
        boolean fpv = d.type.handheld;
        int link = fpv ? (int) Math.hypot(mc.player.getX() - d.getX(), mc.player.getZ() - d.getZ())
                : d.terminal == null ? -1 : (int) Math.hypot(d.terminal.getX() + 0.5 - d.getX(), d.terminal.getZ() + 0.5 - d.getZ());
        double range = d.linkRange();
        line(g, font, x, y, Component.translatable("item.modernarms." + d.type.itemId()).getString().toUpperCase(java.util.Locale.ROOT), GREEN);
        line(g, font, x, y += 12, Component.translatable("hud.modernarms.drone.alt", Math.round(d.altitude)).getString(), GREEN);
        boolean stalling = !fpv && !d.onGround() && d.measuredSpeed < stall;
        line(g, font, x, y += 10, Component.translatable("hud.modernarms.drone.speed", kmh).getString(), stalling ? RED : GREEN);
        line(g, font, x, y += 10, Component.translatable("hud.modernarms.drone.heading", heading).getString(), GREEN);
        if (!fpv) line(g, font, x, y += 10, Component.translatable("hud.modernarms.drone.throttle", Math.round(d.throttle * 100)).getString(), GREEN);
        float fuel = d.getFuel() / d.fuelCapacity();
        line(g, font, x, y += 10, fpv ? Component.translatable("hud.modernarms.fpv.battery", Math.round(fuel * 100)).getString()
                : Component.translatable("hud.modernarms.drone.fuel", Math.round(d.getFuel())).getString(), fuel > 0.15f ? GREEN : RED);
        if (link >= 0) line(g, font, x, y += 10, Component.translatable("hud.modernarms.drone.link", link).getString(),
                link > range ? RED : link > range * 0.8 ? AMBER : GREEN);
        float hp = d.getHealth() / d.maxHealth();
        line(g, font, x, y += 10, Component.translatable("hud.modernarms.drone.hull", Math.round(hp * 100)).getString(),
                hp > 0.5f ? GREEN : hp > 0.25f ? AMBER : RED);

        // modes, top right
        int ry = 10;
        if (d.orbiting()) ry = right(g, font, w, ry, Component.translatable("hud.modernarms.drone.orbit").getString(), GREEN);
        if (d.thermalOn()) ry = right(g, font, w, ry, Component.translatable("hud.modernarms.drone.thermal").getString(), GREEN);
        if (mc.options.keyUse.isDown()) ry = right(g, font, w, ry, Component.translatable("hud.modernarms.drone.zoom").getString(), GREEN);

        // weapons, bottom centre
        VehicleWeapon wpn = d.currentWeapon();
        int ammo = d.getAmmo(wpn);
        String ws = Component.translatable("vehicle_weapon.modernarms." + wpn.id).getString().toUpperCase(java.util.Locale.ROOT)
                + (wpn.recon() ? "" : "  " + ammo + " / " + wpn.capacity);
        g.drawCenteredString(font, ws, cx, h - 46, ammo > 0 ? GREEN : RED);
        int reload = d.reloadTicks();
        if (reload > 0) {
            float frac = 1f - reload / wpn.ticksPerShot();
            g.fill(cx - 40, h - 35, cx + 40, h - 33, 0xFF203020);
            g.fill(cx - 40, h - 35, cx - 40 + Math.round(80 * Mth.clamp(frac, 0f, 1f)), h - 33, AMBER);
        }
        // warnings, centre
        int wy = cy - 56;
        boolean blink = (d.tickCount / 6) % 2 == 0;
        if (!fpv && !d.onGround() && d.measuredSpeed < stall * 0.95 && blink)
            g.drawCenteredString(font, Component.translatable("hud.modernarms.drone.stall"), cx, wy -= 12, RED);
        if (link > range && blink)
            g.drawCenteredString(font, Component.translatable("hud.modernarms.drone.range"), cx, wy -= 12, RED);
        if (d.getFuel() <= 0) g.drawCenteredString(font, Component.translatable(fpv ? "hud.modernarms.fpv.empty" : "hud.modernarms.vehicle.no_fuel"), cx, wy -= 12, RED);
        else if (fpv && fuel < 0.15f && blink) g.drawCenteredString(font, Component.translatable("hud.modernarms.fpv.low"), cx, wy -= 12, RED);
        if (d.onGround() && (fpv ? d.rotor < 0.95f || linkedTicks < 100 : d.throttle < 0.05f) && linkedTicks < 400)
            g.drawCenteredString(font, Component.translatable(fpv ? "hud.modernarms.fpv.takeoff" : "hud.modernarms.drone.takeoff"), cx, cy + 56, AMBER);
        // controls, fading after a while
        if (linkedTicks < 300) {
            int a = Mth.clamp((300 - linkedTicks) * 4, 0, 255);
            g.drawCenteredString(font, Component.translatable(fpv ? "hud.modernarms.fpv.help" : "hud.modernarms.drone.help"), cx, h - 20, (a << 24) | 0xBBBBBB);
        }
    }

    private static void line(GuiGraphics g, Font font, int x, int y, String s, int color) {
        g.drawString(font, s, x, y, color, true);
    }

    private static int right(GuiGraphics g, Font font, int w, int y, String s, int color) {
        g.drawString(font, s, w - 8 - font.width(s), y, color, true);
        return y + 10;
    }

    private static void box(GuiGraphics g, int x, int y, int bw, int bh, int col) {
        int l = 8;
        g.fill(x, y, x + l, y + 1, col);
        g.fill(x, y, x + 1, y + l, col);
        g.fill(x + bw - l, y, x + bw, y + 1, col);
        g.fill(x + bw - 1, y, x + bw, y + l, col);
        g.fill(x, y + bh - 1, x + l, y + bh, col);
        g.fill(x, y + bh - l, x + 1, y + bh, col);
        g.fill(x + bw - l, y + bh - 1, x + bw, y + bh, col);
        g.fill(x + bw - 1, y + bh - l, x + bw, y + bh, col);
    }
}
