package de.modernarms.client;

import com.mojang.blaze3d.systems.RenderSystem;
import de.modernarms.ModernArms;
import de.modernarms.gun.Caliber;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.item.AmmoItem;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class GunHud {
    private static final ResourceLocation SCOPE = ModernArms.id("textures/misc/scope.png");
    private static final ResourceLocation RED_DOT = ModernArms.id("textures/misc/red_dot.png");

    private GunHud() {}

    private static boolean firstPerson() {
        return Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON;
    }

    public static boolean isScopedView(float partial) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !firstPerson()) return false;
        GunStats st = GunHelper.stats(p.getMainHandItem());
        return st != null && GunHelper.scoped(st, GunHelper.data(p.getMainHandItem())) && ClientGunState.aim(partial) > 0.85f;
    }

    public static void renderScope(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        float partial = dt.getGameTimeDeltaPartialTick(true);
        int w = g.guiWidth(), h = g.guiHeight();
        LocalPlayer p = mc.player;
        if (p == null || !firstPerson()) return;
        GunStats st = GunHelper.stats(p.getMainHandItem());
        if (st == null) return;
        GunData d = GunHelper.data(p.getMainHandItem());
        float aim = ClientGunState.aim(partial);
        if (isScopedView(partial)) {
            int size = (int) (Math.min(w, h) * (1.0f + (1f - aim) * 1.5f));
            int x = (w - size) / 2, y = (h - size) / 2;
            RenderSystem.enableBlend();
            g.blit(SCOPE, x, y, size, size, 0, 0, 256, 256, 256, 256);
            g.fill(0, 0, w, Math.max(0, y), 0xFF000000);
            g.fill(0, y + size, w, h, 0xFF000000);
            g.fill(0, Math.max(0, y), Math.max(0, x), Math.min(h, y + size), 0xFF000000);
            g.fill(x + size, Math.max(0, y), w, Math.min(h, y + size), 0xFF000000);
            RenderSystem.disableBlend();
            if (d.has(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE)) {
                String z = Math.round(ClientGunState.variableZoom) + "×";
                g.drawString(mc.font, z, w / 2 + size / 4, h / 2 + size / 4, 0xFFE8C547, true);
            }
        } else if (d.has(de.modernarms.attachment.AttachmentType.RED_DOT) && aim > 0.8f) {
            RenderSystem.enableBlend();
            g.blit(RED_DOT, w / 2 - 8, h / 2 - 8, 16, 16, 0, 0, 16, 16, 16, 16);
            RenderSystem.disableBlend();
        }
    }

    public static void renderCrosshair(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !firstPerson()) return;
        LocalPlayer p = mc.player;
        if (p == null) return;
        GunStats st = GunHelper.stats(p.getMainHandItem());
        if (st == null) return;
        float partial = dt.getGameTimeDeltaPartialTick(true);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        float aim = ClientGunState.aim(partial);

        if (aim < 0.5f) {
            int alpha = (int) (255 * (1f - aim * 2f));
            int color = (alpha << 24) | 0xFFFFFF;
            // gap grows with the real spread cone (scaled to screen)
            double fov = mc.options.fov().get();
            float px = (float) (ClientGunState.spreadVisual * 0.5f / fov * g.guiHeight());
            int gap = Math.max(2, Math.round(px));
            int len = 4;
            g.fill(cx - gap - len, cy, cx - gap, cy + 1, color);
            g.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, color);
            g.fill(cx, cy - gap - len, cx + 1, cy - gap, color);
            g.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, color);
            g.fill(cx, cy, cx + 1, cy + 1, color);
        }

        // hit marker
        if (ClientGunState.hitMarker > 0) {
            float f = ClientGunState.hitMarker / (float) ClientGunState.hitMarkerMax;
            int a = (int) (255 * Math.min(1f, f * 1.5f));
            int rgb = ClientGunState.hitKill ? 0xFF3030 : ClientGunState.hitHeadshot ? 0xFFD040 : 0xFFFFFF;
            int col = (a << 24) | rgb;
            for (int i = 3; i < 8; i++) {
                g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, col);
                g.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, col);
                g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, col);
                g.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, col);
            }
        }

        // reload bar
        float r = ClientGunState.reloadProgress(partial);
        if (r > 0) {
            int bw = 50;
            int x0 = cx - bw / 2, y0 = cy + 14;
            g.fill(x0 - 1, y0 - 1, x0 + bw + 1, y0 + 3, 0x90000000);
            g.fill(x0, y0, x0 + Math.round(bw * r), y0 + 2, 0xFFE8C547);
            Component txt = Component.translatable("hud.modernarms.reloading");
            g.drawString(mc.font, txt, cx - mc.font.width(txt) / 2, y0 + 5, 0xE0FFFFFF, true);
        }
    }

    public static void renderAmmo(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator()) return;
        if (de.modernarms.client.vehicle.VehicleClient.operated() != null) return;
        ItemStack stack = p.getMainHandItem();
        GunStats st = GunHelper.stats(stack);
        if (st == null) return;
        GunData d = GunHelper.data(stack);
        int cap = GunHelper.capacity(st, d);
        int reserve = countReserve(p.getInventory(), st.caliber(), d.ammoKind());
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();

        int right = w - 10;
        int bottom = h - 10;
        g.fill(right - 150, bottom - 38, right + 4, bottom + 4, 0x70000000);

        // big magazine count
        String mag = String.valueOf(d.ammo());
        int ammoColor = d.ammo() == 0 ? 0xFFFF4040 : d.ammo() <= cap / 4 ? 0xFFFFB030 : 0xFFFFFFFF;
        g.pose().pushPose();
        g.pose().translate(right - 60, bottom - 30, 0);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, mag, -font.width(mag), 0, ammoColor, true);
        g.pose().popPose();
        String res = "/ " + (p.getAbilities().instabuild ? "∞" : String.valueOf(reserve));
        g.drawString(font, res, right - 56, bottom - 22, 0xFFBBBBBB, true);

        Component name = stack.getHoverName();
        g.drawString(font, name, right - font.width(name), bottom - 8, 0xFFFFFFFF, true);
        Component mode = Component.translatable("firemode.modernarms." + d.fireMode().id());
        g.drawString(font, mode, right - font.width(mode), bottom - 36, 0xFFE8C547, true);
        String cal = st.caliber().display();
        g.drawString(font, cal, right - 146, bottom - 8, 0xFF888888, false);
        if (d.ammoKind() != de.modernarms.gun.AmmoKind.BALL) {
            Component kind = Component.translatable("ammo_kind.modernarms." + d.ammoKind().key());
            int col = switch (d.ammoKind()) {
                case AP -> 0xFF8FB8FF;
                case TRACER -> 0xFFFF7A3A;
                default -> 0xFFC8C8C8;
            };
            g.drawString(font, kind, right - 146, bottom - 36, col, true);
        }
    }

    private static int countReserve(Inventory inv, Caliber cal, de.modernarms.gun.AmmoKind kind) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack is = inv.getItem(i);
            if (is.getItem() instanceof AmmoItem a && a.caliber() == cal && a.kind() == kind) n += is.getCount();
        }
        return n;
    }
}
