package de.modernarms.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import de.modernarms.ModernArms;
import de.modernarms.gear.BinocularsItem;
import de.modernarms.gear.Gear;
import de.modernarms.network.GearActionPayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Random;

/** Client side of the gear: the NVG key, binoculars (zoom, rangefinder, marking) and the two screen overlays. */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class GearClient {
    private static final ResourceLocation BINO_MASK = ModernArms.id("textures/gui/binoculars_mask.png");
    private static final ResourceLocation NVG_MASK = ModernArms.id("textures/gui/nvg_mask.png");
    private static final ResourceLocation WHITE = ModernArms.id("textures/gui/white.png");
    private static final Random NOISE = new Random();
    private static double range = -1;
    private static Component rangeName;

    private GearClient() {}

    private static boolean firstPerson() {
        return Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON;
    }

    public static boolean binoculars() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && BinocularsItem.using(p) && firstPerson();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        while (ModKeys.NVG.consumeClick()) PacketDistributor.sendToServer(new GearActionPayload(GearActionPayload.Action.TOGGLE_NVG));
        if (BinocularsItem.using(p) && mc.screen == null) {
            // (vanilla swallows attack clicks while an item is in use)
            boolean mark = false;
            while (mc.options.keyAttack.consumeClick()) mark = true;
            if (mark) PacketDistributor.sendToServer(new GearActionPayload(GearActionPayload.Action.MARK));
            measure(mc, p);
        } else {
            range = -1;
        }
    }

    /** Laser rangefinder: distance to whatever is under the crosshair. */
    private static void measure(Minecraft mc, LocalPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Vec3 end = eye.add(look.scale(BinocularsItem.RANGE));
        HitResult block = p.pick(BinocularsItem.RANGE, 1f, false);
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        var ent = ProjectileUtil.getEntityHitResult(p, eye, end, new AABB(eye, end).inflate(1), en -> en.isAlive() && !en.isSpectator(),
                eye.distanceToSqr(end));
        if (ent != null) {
            range = eye.distanceTo(ent.getLocation());
            rangeName = ent.getEntity().getDisplayName();
        } else if (block.getType() != HitResult.Type.MISS) {
            range = eye.distanceTo(block.getLocation());
            rangeName = null;
        } else {
            range = -1;
        }
    }

    @SubscribeEvent
    public static void fov(ComputeFovModifierEvent e) {
        if (e.getPlayer() == Minecraft.getInstance().player && binoculars())
            e.setNewFovModifier(e.getNewFovModifier() / BinocularsItem.ZOOM);
    }

    @SubscribeEvent
    public static void turn(CalculatePlayerTurnEvent e) {
        if (!binoculars()) return;
        double base = e.getMouseSensitivity() * 0.6 + 0.2;
        e.setMouseSensitivity((base / Math.cbrt(BinocularsItem.ZOOM) - 0.2) / 0.6);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        if (binoculars()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void guiLayer(RenderGuiLayerEvent.Pre e) {
        if (e.getName().equals(VanillaGuiLayers.CROSSHAIR) && binoculars()) e.setCanceled(true);
    }

    // ------------------------------------------------------------------ overlays

    /** Looking through the binoculars: two round fields of view, a mil scale and the rangefinder reading. */
    public static void renderBinoculars(GuiGraphics g, DeltaTracker dt) {
        if (!binoculars()) return;
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        int mh = h, mw = mh * 2;
        int x0 = (w - mw) / 2;
        RenderSystem.enableBlend();
        g.blit(BINO_MASK, x0, 0, 0, 0, mw, mh, mw, mh);
        if (x0 > 0) {
            g.fill(0, 0, x0, h, 0xFF000000);
            g.fill(x0 + mw, 0, w, h, 0xFF000000);
        }
        int cx = w / 2, cy = h / 2;
        int col = 0xD0101010;
        g.fill(cx - 60, cy, cx - 6, cy + 1, col);
        g.fill(cx + 6, cy, cx + 60, cy + 1, col);
        for (int i = -5; i <= 5; i++) {
            if (i == 0) continue;
            int x = cx + i * 11;
            g.fill(x, cy - (i % 5 == 0 ? 4 : 2), x + 1, cy + 1, col);
        }
        g.fill(cx, cy + 6, cx + 1, cy + 40, col);
        g.fill(cx - 2, cy - 1, cx + 3, cy + 2, 0xE0E03020);
        var font = mc.font;
        String r = range < 0 ? "---- m" : String.format(java.util.Locale.ROOT, "%d m", Math.round(range));
        g.drawString(font, r, cx + 24, cy + 8, 0xFFE03020, false);
        if (rangeName != null && range >= 0) g.drawString(font, rangeName, cx + 24, cy + 18, 0xFFE0E0E0, false);
        g.drawCenteredString(font, Component.translatable("hud.modernarms.binoculars.hint"), cx, h - 46, 0xFFBBBBBB);
    }

    /** Goggles down: everything turns phosphor green, grainy, with a dark rim; bright light washes the picture out. */
    public static void renderNightVision(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !firstPerson() || !Gear.nvgOn(p) || binoculars()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        int light = mc.level.getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition()), mc.level.getSkyDarken());
        float wash = Mth.clamp((light - 10) / 5f, 0f, 1f) * 0.55f;
        // multiply: everything turns phosphor green, keeping the contrast
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShaderColor(0.20f, 0.82f, 0.30f, 1f);
        g.blit(WHITE, 0, 0, w, h, 0f, 0f, 16, 16, 16, 16);
        // add: the glow of the tube lifts the blacks; too much light floods it
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor(0.03f + wash * 0.6f, 0.10f + wash, 0.04f + wash * 0.65f, 1f);
        g.blit(WHITE, 0, 0, w, h, 0f, 0f, 16, 16, 16, 16);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        // grain
        for (int i = 0; i < 220; i++) {
            int x = NOISE.nextInt(w), y = NOISE.nextInt(h);
            g.fill(x, y, x + 1, y + 1, 0x40A0FFB0);
        }
        // the rim of the tubes
        g.blit(NVG_MASK, 0, 0, 0, 0, w, h, w, h);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /**
     * The tank gunner's thermal sight: a dull grey picture with the blacks lifted, warm bodies glow white (they get the
     * glowing outline from the server, see VehicleEntity#thermalSight).
     */
    public static void renderThermal(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !firstPerson() || de.modernarms.client.vehicle.ArtilleryView.active()) return;
        if (!(p.getVehicle() instanceof de.modernarms.vehicle.VehicleEntity v) || !v.thermalOn() || v.gunner() != p) return;
        thermalScreen(g, mc);
    }

    /** Grey thermal picture with sensor noise and the sight's corner brackets (also the drone camera). */
    public static void thermalScreen(GuiGraphics g, Minecraft mc) {
        int w = g.guiWidth(), h = g.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShaderColor(0.50f, 0.54f, 0.52f, 1f);
        g.blit(WHITE, 0, 0, w, h, 0f, 0f, 16, 16, 16, 16);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderColor(0.13f, 0.14f, 0.14f, 1f);
        g.blit(WHITE, 0, 0, w, h, 0f, 0f, 16, 16, 16, 16);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        for (int i = 0; i < 160; i++) {
            int x = NOISE.nextInt(w), y = NOISE.nextInt(h);
            g.fill(x, y, x + 1, y + 1, 0x30FFFFFF);
        }
        // corner brackets of the sight's field of view
        int bx = w / 2 - h * 2 / 5, by = h / 10, bw = h * 4 / 5, bh = h * 4 / 5, l = 14, col = 0xC0E0E0E0;
        for (int[] c : new int[][]{{bx, by, 1, 1}, {bx + bw, by, -1, 1}, {bx, by + bh, 1, -1}, {bx + bw, by + bh, -1, -1}}) {
            g.fill(Math.min(c[0], c[0] + c[2] * l), c[1], Math.max(c[0], c[0] + c[2] * l), c[1] + 1, col);
            g.fill(c[0], Math.min(c[1], c[1] + c[3] * l), c[0] + 1, Math.max(c[1], c[1] + c[3] * l), col);
        }
        g.drawCenteredString(mc.font, net.minecraft.network.chat.Component.translatable("hud.modernarms.vehicle.thermal"), w / 2, by + 4, 0xFFE8E8E8);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }
}
