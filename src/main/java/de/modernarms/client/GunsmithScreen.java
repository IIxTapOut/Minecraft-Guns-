package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.menu.GunsmithMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** Gunsmith table screen: gun + attachment slots on the left, live weapon stats (with attachments) on the right. */
public class GunsmithScreen extends AbstractContainerScreen<GunsmithMenu> {
    private static final ResourceLocation TEX = ModernArms.id("textures/gui/gunsmith.png");
    private static final int STATS_X = 112, STATS_RIGHT = 246, STATS_Y = 9, ROW = 9;
    private static final int GOOD = 0x1E6B22, BAD = 0x9A1C1C, NEUTRAL = 0x3A3A3A, LABEL = 0x555555;

    public GunsmithScreen(GunsmithMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = GunsmithMenu.WIDTH;
        imageHeight = GunsmithMenu.HEIGHT;
        inventoryLabelX = GunsmithMenu.INV_X;
        inventoryLabelY = GunsmithMenu.INV_Y - 11;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
        if (hoveredSlot instanceof GunsmithMenu.AttSlot s && !s.hasItem() && menu.getCarried().isEmpty()) {
            Component name = Component.translatable("tooltip.modernarms.slot." + s.position.name().toLowerCase(Locale.ROOT));
            Component hint = !s.available()
                    ? Component.translatable(menu.gun().isEmpty() ? "gui.modernarms.gunsmith.insert_gun" : "gui.modernarms.gunsmith.unavailable")
                    .withStyle(ChatFormatting.RED)
                    : Component.translatable("gui.modernarms.gunsmith.fits", fitting(s.position)).withStyle(ChatFormatting.GRAY);
            g.renderComponentTooltip(font, List.of(name, hint), mx, my);
        } else if (hoveredSlot != null && hoveredSlot.index == 0 && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            g.renderTooltip(font, Component.translatable("gui.modernarms.gunsmith.insert_gun"), mx, my);
        }
    }

    private Component fitting(AttachmentSlot pos) {
        GunStats st = menu.gunStats();
        StringBuilder sb = new StringBuilder();
        for (AttachmentType t : AttachmentType.values()) {
            if (t.slot() != pos || st == null || !t.fits(st)) continue;
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(Component.translatable("item.modernarms." + t.id()).getString());
        }
        return Component.literal(sb.toString());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        g.blit(TEX, x, y, 0, 0, imageWidth, imageHeight);
        // gun slot ghost icon
        if (menu.gun().isEmpty()) g.blit(TEX, x + GunsmithMenu.GUN_X, y + GunsmithMenu.GUN_Y, 80, 220, 16, 16);
        boolean hasGun = !menu.gun().isEmpty();
        for (Slot sl : menu.slots) {
            if (!(sl instanceof GunsmithMenu.AttSlot s)) continue;
            boolean avail = s.available();
            g.blit(TEX, x + s.x - 1, y + s.y - 1, avail || !hasGun ? 0 : 18, 200, 18, 18);
            if (!s.hasItem() && (avail || !hasGun)) {
                g.blit(TEX, x + s.x, y + s.y, s.position.ordinal() * 16, 220, 16, 16);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
        ItemStack gun = menu.gun();
        GunStats st = GunHelper.stats(gun);
        if (st == null) {
            List<FormattedCharSequence> lines = font.split(Component.translatable("gui.modernarms.gunsmith.help"), STATS_RIGHT - STATS_X - 4);
            int ty = STATS_Y + 2;
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, STATS_X + 2, ty, LABEL, false);
                ty += 10;
            }
            return;
        }
        GunData d = GunHelper.data(gun);
        GunData base = d.withoutAttachments();
        int row = 0;
        // damage
        float dmg = GunHelper.damage(st, d), dmg0 = GunHelper.damage(st, base);
        String dmgS = st.pellets() > 1 ? st.pellets() + "×" + fmt(dmg, 1) : fmt(dmg, 1);
        stat(g, row++, "damage", dmgS, cmp(dmg, dmg0, true));
        stat(g, row++, "rpm", st.rpm() + "/min", NEUTRAL);
        int cap = GunHelper.capacity(st, d), cap0 = GunHelper.capacity(st, base);
        stat(g, row++, "magazine", String.valueOf(cap), cmp(cap, cap0, true));
        float rec = GunHelper.recoilMultiplier(d, false);
        stat(g, row++, "recoil", Math.round(rec * 100) + "%", cmp(rec, 1f, false));
        float hip = GunHelper.spread(st, d, 0f, false, false, false, false);
        float hip0 = GunHelper.spread(st, base, 0f, false, false, false, false);
        stat(g, row++, "hip_spread", fmt(hip, 1) + "°", cmp(hip, hip0, false));
        float ads = GunHelper.spread(st, d, 1f, false, false, false, false);
        float ads0 = GunHelper.spread(st, base, 1f, false, false, false, false);
        stat(g, row++, "ads_spread", fmt(ads, 2) + "°", cmp(ads, ads0, false));
        float zoom = GunHelper.zoom(st, d), zoom0 = GunHelper.zoom(st, base);
        String zoomS = d.has(AttachmentType.VARIABLE_SCOPE) ? "2–8×" : fmt(zoom, zoom >= 2 ? 0 : 2) + "×";
        stat(g, row++, "zoom", zoomS, cmp(zoom, zoom0, true));
        int aim = GunHelper.aimTicks(st, d), aim0 = GunHelper.aimTicks(st, base);
        stat(g, row++, "aim_time", fmt(aim / 20f, 2) + " s", cmp(aim, aim0, false));
        int rl = GunHelper.reloadTicks(st, d, false), rl0 = GunHelper.reloadTicks(st, base, false);
        String rlS = st.singleShellReload() ? fmt(rl / 20f, 2) + " s/" + Component.translatable("gui.modernarms.gunsmith.shell").getString()
                : fmt(rl / 20f, 1) + " s";
        stat(g, row++, "reload", rlS, cmp(rl, rl0, false));
        boolean quiet = d.has(AttachmentType.SUPPRESSOR);
        stat(g, row, "volume", Component.translatable("gui.modernarms.gunsmith." + (quiet ? "quiet" : "loud")).getString(),
                quiet ? GOOD : NEUTRAL);
    }

    private void stat(GuiGraphics g, int row, String key, String value, int color) {
        int ty = STATS_Y + row * ROW;
        g.drawString(font, Component.translatable("gui.modernarms.gunsmith.stat." + key), STATS_X + 2, ty, LABEL, false);
        g.drawString(font, value, STATS_RIGHT - 2 - font.width(value), ty, color, false);
    }

    private static int cmp(float v, float base, boolean higherIsBetter) {
        if (Math.abs(v - base) < 1e-4f) return NEUTRAL;
        return (v > base) == higherIsBetter ? GOOD : BAD;
    }

    private static String fmt(float v, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", v);
    }
}
