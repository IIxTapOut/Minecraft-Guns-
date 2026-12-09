package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.network.GunActionPayload;
import de.modernarms.network.GunActionPayload.Action;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class ClientGunHandler {
    private static int lastSlot = -1;

    private ClientGunHandler() {}

    private static void send(Action a, boolean v) {
        PacketDistributor.sendToServer(new GunActionPayload(a, v));
    }

    public static GunStats heldGun() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null ? null : GunHelper.stats(p.getMainHandItem());
    }

    /** Ticks G is held before the quick attachment menu opens (a shorter tap strips the gun). */
    private static final int WHEEL_HOLD = 5;
    private static int stripHeld;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientGunState.prevAim = ClientGunState.aim;
        ClientGunState.prevKick = ClientGunState.kick;
        if (player == null) {
            ClientGunState.reset();
            ClientGunState.triggerSent = ClientGunState.aimSent = false;
            return;
        }
        ItemStack held = player.getMainHandItem();
        GunStats st = GunHelper.stats(held);
        GunData data = GunHelper.data(held);

        if (player.getInventory().selected != lastSlot) {
            lastSlot = player.getInventory().selected;
            ClientGunState.reloadLeft = 0;
            ClientGunState.attachLeft = ClientGunState.attachHold = 0;
            ClientGunState.aim = ClientGunState.prevAim = 0;
        }

        boolean usable = st != null && mc.screen == null && !player.isSpectator() && mc.getOverlay() == null
                && de.modernarms.client.vehicle.VehicleClient.operated() == null;
        boolean reloading = ClientGunState.reloadLeft > 0;
        boolean trigger = usable && mc.options.keyAttack.isDown();
        boolean aim = usable && mc.options.keyUse.isDown() && !(reloading && st.singleShellReload() == false)
                && ClientGunState.attachLeft <= 0;
        ClientGunState.aimHeld = aim;

        if (trigger != ClientGunState.triggerSent) {
            send(Action.TRIGGER, trigger);
            ClientGunState.triggerSent = trigger;
        }
        if (aim != ClientGunState.aimSent) {
            send(Action.AIM, aim);
            ClientGunState.aimSent = aim;
        }
        if ((trigger || aim) && player.isSprinting()) {
            player.setSprinting(false);
        }

        if (de.modernarms.client.vehicle.VehicleClient.operated() == null) { // the driver's keys belong to the vehicle
            while (ModKeys.RELOAD.consumeClick()) if (usable) send(Action.RELOAD, true);
            while (ModKeys.FIRE_MODE.consumeClick()) if (usable) send(Action.FIRE_MODE, true);
            // G: a tap takes every attachment off, holding it opens the quick attachment menu
            boolean clicked = false;
            while (ModKeys.STRIP.consumeClick()) clicked = true;
            if (usable && ModKeys.STRIP.isDown()) {
                if (++stripHeld == WHEEL_HOLD) AttachmentWheelScreen.open();
            } else {
                if (usable && (stripHeld > 0 && stripHeld < WHEEL_HOLD || stripHeld == 0 && clicked)) send(Action.STRIP_ATTACHMENTS, true);
                stripHeld = 0;
            }
            while (ModKeys.AMMO_TYPE.consumeClick()) if (usable) send(Action.AMMO_TYPE, true);
            while (ModKeys.FLASHLIGHT.consumeClick()) if (usable) send(Action.FLASHLIGHT, true);
        }
        while (ModKeys.ARMS_MODE.consumeClick()) {
            var mode = de.modernarms.ClientConfig.toggleArmsMode();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.modernarms.arms_mode." + mode.name().toLowerCase(java.util.Locale.ROOT)), true);
        }

        // aim-down-sights interpolation
        if (st != null) {
            float step = 1f / Math.max(1, GunHelper.aimTicks(st, data));
            float target = aim && !player.isSprinting() ? 1f : 0f;
            ClientGunState.aim = target > ClientGunState.aim
                    ? Math.min(target, ClientGunState.aim + step)
                    : Math.max(target, ClientGunState.aim - step * 2f);
        } else {
            ClientGunState.aim = 0;
        }

        // recoil: camera climbs over ~2 ticks (smoothly interpolated by the renderer)
        if (ClientGunState.pendingPitch != 0 || ClientGunState.pendingYaw != 0) {
            float dp = ClientGunState.pendingPitch * 0.65f;
            float dy = ClientGunState.pendingYaw * 0.65f;
            if (Math.abs(ClientGunState.pendingPitch) < 0.05f) dp = ClientGunState.pendingPitch;
            if (Math.abs(ClientGunState.pendingYaw) < 0.05f) dy = ClientGunState.pendingYaw;
            player.setXRot(Mth.clamp(player.getXRot() - dp, -90f, 90f));
            player.setYRot(player.getYRot() + dy);
            ClientGunState.pendingPitch -= dp;
            ClientGunState.pendingYaw -= dy;
        }
        ClientGunState.kick *= 0.55f;
        if (ClientGunState.kick < 0.01f) ClientGunState.kick = 0;

        if (ClientGunState.reloadLeft > 0) ClientGunState.reloadLeft--;
        if (ClientGunState.attachLeft > 0) {
            if (--ClientGunState.attachLeft == 0 && ClientGunState.attachInstall) ClientGunState.attachHold = 12;
        } else if (ClientGunState.attachHold > 0) {
            ClientGunState.attachHold--;
        }
        if (ClientGunState.hitMarker > 0) ClientGunState.hitMarker--;

        // visual spread for the dynamic crosshair
        if (st != null) {
            boolean moving = player.getDeltaMovement().horizontalDistanceSqr() > 0.001;
            float target = GunHelper.spread(st, data, ClientGunState.aim, moving, player.isSprinting(),
                    !player.onGround(), player.isCrouching())
                    * de.modernarms.infantry.Infantry.spreadFactor(player, st.gunClass() == de.modernarms.gun.GunClass.LMG);
            ClientGunState.spreadVisual += (target + ClientGunState.kick * 2f - ClientGunState.spreadVisual) * 0.4f;
        }
    }

    /** Left click shoots and right click aims while a gun is held: suppress vanilla attack/use. */
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered e) {
        if (heldGun() != null && de.modernarms.client.vehicle.VehicleClient.operated() == null && (e.isAttack() || e.isUseItem())) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || e.getPlayer() != p) return;
        GunStats st = GunHelper.stats(p.getMainHandItem());
        if (st == null || ClientGunState.aim <= 0) return;
        float zoom = zoom(st, GunHelper.data(p.getMainHandItem()));
        float eased = ease(ClientGunState.aim);
        e.setNewFovModifier(e.getNewFovModifier() / Mth.lerp(eased, 1f, zoom));
    }

    @SubscribeEvent
    public static void onTurn(CalculatePlayerTurnEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        GunStats st = GunHelper.stats(p.getMainHandItem());
        if (st == null || ClientGunState.aim <= 0) return;
        float zoom = Mth.lerp(ClientGunState.aim, 1f, zoom(st, GunHelper.data(p.getMainHandItem())));
        if (zoom <= 1.05f) return;
        double s = e.getMouseSensitivity();
        double base = s * 0.6 + 0.2;
        double scaled = base / Math.cbrt(zoom);
        e.setMouseSensitivity((scaled - 0.2) / 0.6);
    }

    /** Magnification incl. the player's choice on a variable scope. */
    public static float zoom(GunStats st, GunData d) {
        if (d.has(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE)) return ClientGunState.variableZoom;
        return GunHelper.zoom(st, d);
    }

    /** Mouse wheel while aiming through a variable scope changes the magnification instead of the hotbar slot. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || Minecraft.getInstance().screen != null) return;
        GunStats st = GunHelper.stats(p.getMainHandItem());
        if (st == null || ClientGunState.aim < 0.5f) return;
        if (!GunHelper.data(p.getMainHandItem()).has(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE)) return;
        ClientGunState.variableZoom = Mth.clamp(ClientGunState.variableZoom + (e.getScrollDeltaY() > 0 ? 1f : -1f), 2f, 8f);
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent e) {
        if (GunHud.isScopedView(e.getPartialTick())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGuiLayer(RenderGuiLayerEvent.Pre e) {
        if (e.getName().equals(VanillaGuiLayers.CROSSHAIR) && heldGun() != null
                && Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON) {
            e.setCanceled(true); // replaced by the dynamic gun crosshair
        }
    }

    public static float ease(float t) {
        return t * t * (3f - 2f * t);
    }
}
