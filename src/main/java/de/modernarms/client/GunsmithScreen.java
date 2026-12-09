package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.client.model.GunModels;
import de.modernarms.client.ui.Preview3D;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.item.AttachmentItem;
import de.modernarms.menu.GunsmithMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Gunsmith table: the gun large in the middle, turning slowly (drag to turn it), with lines from the attachment slots
 * round it to where each attachment sits on the gun. Pointing at a slot - or at an attachment in the inventory -
 * zooms onto that place, and the stats on the right show what the attachment would change before it is fitted
 * (green better, red worse).
 */
public class GunsmithScreen extends AbstractContainerScreen<GunsmithMenu> {
    private static final ResourceLocation TEX = ModernArms.id("textures/gui/gunsmith.png");
    private static final int STATS_X = 222, STATS_RIGHT = 332, STATS_Y = 22, ROW = 10;
    private static final int GOOD = 0xFF7FDF7F, BAD = 0xFFFF6B6B, NEUTRAL = 0xFFCFD8DC, LABEL = 0xFF90A4AE;
    private static final int PANEL = 0xFF1B2228, FRAME = 0xFF3C4A54;

    /** Where each slot's attachment sits on each gun, in the gun model's GUI space. */
    private static final Map<String, Map<AttachmentSlot, Vector3f>> POINTS = new HashMap<>();

    /** The view sways a little about a side-on look (muzzle to the right, where its slot is); dragging turns it. */
    private float yaw = -18f, pitch = 12f;
    private int age;
    private boolean dragging;
    private float zoom = 1f, prevZoom = 1f;
    private Vector3f focus = new Vector3f(), prevFocus = new Vector3f();

    public GunsmithScreen(GunsmithMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = GunsmithMenu.WIDTH;
        imageHeight = GunsmithMenu.HEIGHT;
        inventoryLabelX = GunsmithMenu.INV_X;
        inventoryLabelY = GunsmithMenu.INV_Y - 11;
    }

    // ------------------------------------------------------------------ what is pointed at

    /** An attachment shown as if pointed at, without the mouse (the scene shots); null none. */
    public static AttachmentType showcase;

    /** The attachment under the mouse or on the cursor, if it fits the gun in the table. */
    private AttachmentType pointedAttachment() {
        GunStats st = menu.gunStats();
        if (st == null) return null;
        if (showcase != null && hoveredSlot == null && menu.getCarried().isEmpty()) return showcase.fits(st) ? showcase : null;
        ItemStack s = !menu.getCarried().isEmpty() ? menu.getCarried() : hoveredSlot != null ? hoveredSlot.getItem() : ItemStack.EMPTY;
        if (s.getItem() instanceof AttachmentItem a && a.type().fits(st)) return a.type();
        return null;
    }

    /** The mount the view zooms onto: the slot under the mouse, or the slot of the attachment pointed at. */
    private AttachmentSlot focusSlot() {
        if (menu.gunStats() == null) return null;
        if (hoveredSlot instanceof GunsmithMenu.AttSlot s && s.available()) return s.position;
        AttachmentType t = pointedAttachment();
        return t == null ? null : t.slot();
    }

    private static Map<AttachmentSlot, Vector3f> points(GunStats st, BakedModel gunModel) {
        return POINTS.computeIfAbsent(st.id(), id -> {
            Map<AttachmentSlot, Vector3f> out = new EnumMap<>(AttachmentSlot.class);
            GunModels.Parts parts = GunModels.parts(id);
            if (parts == null) return out;
            for (AttachmentType t : AttachmentType.values()) {
                if (out.containsKey(t.slot())) continue;
                Vector3f c = Preview3D.centre(parts.attachments().get(t));
                if (c != null) out.put(t.slot(), Preview3D.guiPoint(gunModel, c));
            }
            return out;
        });
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        prevZoom = zoom;
        prevFocus = new Vector3f(focus);
        AttachmentSlot fs = focusSlot();
        GunStats st = menu.gunStats();
        Vector3f target = new Vector3f();
        float z = 1f;
        if (fs != null && st != null) {
            BakedModel m = Minecraft.getInstance().getItemRenderer().getModel(menu.gun(), null, null, 0);
            Vector3f p = points(st, m).get(fs);
            if (p != null) {
                target = p;
                z = 1.75f;
            }
        }
        zoom += (z - zoom) * 0.3f;
        focus.lerp(target, 0.3f);
        age++;
    }

    // ------------------------------------------------------------------ mouse

    private boolean overView(double mx, double my) {
        int[] v = GunsmithMenu.VIEW;
        return mx >= leftPos + v[0] && mx < leftPos + v[0] + v[2] && my >= topPos + v[1] && my < topPos + v[1] + v[3];
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && overView(mx, my) && hoveredSlot == null && menu.getCarried().isEmpty() && !menu.gun().isEmpty()) {
            dragging = true;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            yaw += (float) dx * 1.2f;
            pitch = Mth.clamp(pitch + (float) dy * 0.8f, -60f, 60f);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    // ------------------------------------------------------------------ drawing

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
        int[] v = GunsmithMenu.VIEW;
        // body, the view of the gun, the stats panel, the inventory
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        g.renderOutline(x, y, imageWidth, imageHeight, FRAME);
        g.fillGradient(x + v[0], y + v[1], x + v[0] + v[2], y + v[1] + v[3], 0xFF2B3942, 0xFF12181C);
        g.renderOutline(x + v[0], y + v[1], v[2], v[3], FRAME);
        g.fill(x + STATS_X - 4, y + v[1], x + STATS_RIGHT + 2, y + v[1] + v[3], 0xFF141A1E);
        g.renderOutline(x + STATS_X - 4, y + v[1], STATS_RIGHT + 6 - STATS_X, v[3], FRAME);
        g.fill(x + GunsmithMenu.INV_X - 3, y + GunsmithMenu.INV_Y - 3, x + GunsmithMenu.INV_X + 165, y + GunsmithMenu.INV_Y + 79, 0xFF141A1E);
        for (Slot sl : menu.slots) {
            if (sl instanceof GunsmithMenu.AttSlot || sl.index == 0) continue;
            g.fill(x + sl.x - 1, y + sl.y - 1, x + sl.x + 17, y + sl.y + 17, 0xFF263238);
            g.fill(x + sl.x, y + sl.y, x + sl.x + 16, y + sl.y + 16, 0xFF37474F);
        }

        ItemStack gun = menu.gun();
        GunStats st = GunHelper.stats(gun);
        float z = Mth.lerp(partial, prevZoom, zoom);
        Vector3f f = new Vector3f(prevFocus).lerp(focus, partial);
        float cx = x + v[0] + v[2] / 2f, cy = y + v[1] + v[3] / 2f;
        float size = v[2] * 0.82f * z;
        float yy = yaw + (dragging ? 0f : Mth.sin((age + partial) * 0.035f) * 16f);
        if (st != null) {
            // an attachment pointed at is shown on the gun already
            AttachmentType t = pointedAttachment();
            GunData d = GunHelper.data(gun);
            ItemStack show = gun;
            if (t != null && !d.has(t)) {
                show = gun.copy();
                GunHelper.setData(show, d.withAttachment(t));
            }
            BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(show, null, null, 0);
            g.enableScissor(x + v[0] + 1, y + v[1] + 1, x + v[0] + v[2] - 1, y + v[1] + v[3] - 1);
            Preview3D.item(g, show, model, cx, cy, size, yy, pitch, f);
            g.disableScissor();
            callouts(g, st, model, cx, cy, size, yy, f);
        } else {
            List<FormattedCharSequence> lines = font.split(Component.translatable("gui.modernarms.gunsmith.help"), v[2] - 60);
            int ty = (int) cy - lines.size() * 5;
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, (int) cx + 14 - font.width(l) / 2, ty, LABEL, false);
                ty += 10;
            }
        }
        // the gun's own slot and the attachment slots round the view
        g.fill(x + GunsmithMenu.GUN_X - 2, y + GunsmithMenu.GUN_Y - 2, x + GunsmithMenu.GUN_X + 18, y + GunsmithMenu.GUN_Y + 18, 0xFFE8C547);
        g.fill(x + GunsmithMenu.GUN_X - 1, y + GunsmithMenu.GUN_Y - 1, x + GunsmithMenu.GUN_X + 17, y + GunsmithMenu.GUN_Y + 17, 0xFF263238);
        if (gun.isEmpty()) g.blit(TEX, x + GunsmithMenu.GUN_X, y + GunsmithMenu.GUN_Y, 80, 220, 16, 16);
        AttachmentSlot fs = focusSlot();
        for (Slot sl : menu.slots) {
            if (!(sl instanceof GunsmithMenu.AttSlot s)) continue;
            boolean avail = s.available();
            int col = s.position == fs ? 0xFFE8C547 : avail ? 0xFF607D8B : 0xFF3A2A2A;
            g.fill(x + s.x - 2, y + s.y - 2, x + s.x + 18, y + s.y + 18, col);
            g.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, avail || st == null ? 0xF0263238 : 0xF0301C1C);
            if (!s.hasItem() && (avail || st == null)) g.blit(TEX, x + s.x, y + s.y, s.position.ordinal() * 16, 220, 16, 16);
        }
    }

    /** Thin lines from each usable slot to where its attachment sits on the gun, with a dot there. */
    private void callouts(GuiGraphics g, GunStats st, BakedModel model, float cx, float cy, float size, float yy, Vector3f f) {
        Map<AttachmentSlot, Vector3f> pts = points(st, model);
        Matrix4f m = new Matrix4f().translate(cx, cy, 0).scale(size, -size, size)
                .rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yy)).translate(-f.x, -f.y, -f.z);
        GunData d = GunHelper.data(menu.gun());
        AttachmentSlot fs = focusSlot();
        int[] v = GunsmithMenu.VIEW;
        for (Slot sl : menu.slots) {
            if (!(sl instanceof GunsmithMenu.AttSlot s) || !s.available()) continue;
            Vector3f p = pts.get(s.position);
            if (p == null) continue;
            Vector3f q = m.transformPosition(new Vector3f(p));
            int px = Mth.clamp(Math.round(q.x), leftPos + v[0] + 2, leftPos + v[0] + v[2] - 3);
            int py = Mth.clamp(Math.round(q.y), topPos + v[1] + 2, topPos + v[1] + v[3] - 3);
            int sx = leftPos + s.x + 8, sy = topPos + s.y + 8;
            boolean fitted = d.inSlot(s.position) != null;
            int col = s.position == fs ? 0xFFE8C547 : fitted ? 0xC0A5D6A7 : 0x80B0BEC5;
            // from the slot edge straight towards the mount, then across to it
            int ex = sx, ey = py;
            if (Math.abs(py - sy) > 9) {
                int from = sy + (py > sy ? 9 : -9);
                g.vLine(sx, Math.min(from, py), Math.max(from, py), col);
            } else {
                ex = sx + (px > sx ? 9 : -9);
                ey = sy;
            }
            g.hLine(Math.min(ex, px), Math.max(ex, px), ey, col);
            if (ey != py) g.vLine(px, Math.min(ey, py), Math.max(ey, py), col);
            g.fill(px - 1, py - 1, px + 2, py + 2, col | 0xFF000000);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, 0xFFE8C547, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
        ItemStack gun = menu.gun();
        GunStats st = GunHelper.stats(gun);
        if (st == null) return;
        GunData d = GunHelper.data(gun);
        AttachmentType t = pointedAttachment();
        boolean trying = t != null && !d.has(t);
        Component head = trying ? Component.translatable("gui.modernarms.gunsmith.with", Component.translatable("item.modernarms." + t.id()))
                : gun.getHoverName();
        g.drawString(font, font.plainSubstrByWidth(head.getString(), STATS_RIGHT - STATS_X + 4), STATS_X - 2, 6,
                trying ? 0xFFE8C547 : 0xFFFFFFFF, false);
        // with an attachment pointed at: what it would be compared with now; otherwise now compared with bare
        GunData shown = trying ? d.withAttachment(t) : d;
        GunData ref = trying ? d : d.withoutAttachments();
        int row = 0;
        float dmg = GunHelper.damage(st, shown), dmg0 = GunHelper.damage(st, ref);
        String dmgS = st.pellets() > 1 ? st.pellets() + "×" + fmt(dmg, 1) : fmt(dmg, 1);
        stat(g, row++, "damage", dmgS, cmp(dmg, dmg0, true), dmg, dmg0, dmg * 1.6f, true);
        stat(g, row++, "rpm", st.rpm() + "/min", NEUTRAL, st.rpm(), st.rpm(), 1000f, true);
        int cap = GunHelper.capacity(st, shown), cap0 = GunHelper.capacity(st, ref);
        stat(g, row++, "magazine", String.valueOf(cap), cmp(cap, cap0, true), cap, cap0, Math.max(cap, cap0) * 1.3f, true);
        float rec = GunHelper.recoilMultiplier(shown, false), rec0 = GunHelper.recoilMultiplier(ref, false);
        stat(g, row++, "recoil", Math.round(rec * 100) + "%", cmp(rec, rec0, false), rec, rec0, 1.3f, false);
        float hip = GunHelper.spread(st, shown, 0f, false, false, false, false);
        float hip0 = GunHelper.spread(st, ref, 0f, false, false, false, false);
        stat(g, row++, "hip_spread", fmt(hip, 1) + "°", cmp(hip, hip0, false), hip, hip0, Math.max(hip, hip0) * 1.3f, false);
        float ads = GunHelper.spread(st, shown, 1f, false, false, false, false);
        float ads0 = GunHelper.spread(st, ref, 1f, false, false, false, false);
        stat(g, row++, "ads_spread", fmt(ads, 2) + "°", cmp(ads, ads0, false), ads, ads0, Math.max(ads, ads0) * 1.3f, false);
        float zm = GunHelper.zoom(st, shown), zm0 = GunHelper.zoom(st, ref);
        String zoomS = shown.has(AttachmentType.VARIABLE_SCOPE) ? "2–8×" : fmt(zm, zm >= 2 ? 0 : 2) + "×";
        stat(g, row++, "zoom", zoomS, cmp(zm, zm0, true), zm, zm0, 8f, true);
        int aim = GunHelper.aimTicks(st, shown), aim0 = GunHelper.aimTicks(st, ref);
        stat(g, row++, "aim_time", fmt(aim / 20f, 2) + " s", cmp(aim, aim0, false), aim, aim0, Math.max(aim, aim0) * 1.3f, false);
        int rl = GunHelper.reloadTicks(st, shown, false), rl0 = GunHelper.reloadTicks(st, ref, false);
        String rlS = st.singleShellReload() ? fmt(rl / 20f, 2) + " s/" + Component.translatable("gui.modernarms.gunsmith.shell").getString()
                : fmt(rl / 20f, 1) + " s";
        stat(g, row++, "reload", rlS, cmp(rl, rl0, false), rl, rl0, Math.max(rl, rl0) * 1.3f, false);
        boolean quiet = GunHelper.suppressed(st, shown), quiet0 = GunHelper.suppressed(st, ref);
        stat(g, row, "volume", Component.translatable("gui.modernarms.gunsmith." + (quiet ? "quiet" : "loud")).getString(),
                quiet && !quiet0 ? GOOD : !quiet && quiet0 ? BAD : NEUTRAL, quiet ? 0.3f : 1f, quiet0 ? 0.3f : 1f, 1f, false);
    }

    /**
     * One stat: name, value, and a thin bar under it - grey for the value compared with, green or red for how much the
     * shown value is better or worse ({@code higherBetter} says which way is better).
     */
    private void stat(GuiGraphics g, int row, String key, String value, int color, float shown, float ref, float full, boolean higherBetter) {
        int ty = STATS_Y + row * ROW;
        g.drawString(font, Component.translatable("gui.modernarms.gunsmith.stat." + key), STATS_X, ty, LABEL, false);
        g.drawString(font, value, STATS_RIGHT - font.width(value), ty, color, false);
        int bx = STATS_X, bl = STATS_RIGHT - STATS_X, by = ty + 9;
        if (full <= 0) return;
        int a = Math.round(bl * Mth.clamp(ref / full, 0f, 1f)), b = Math.round(bl * Mth.clamp(shown / full, 0f, 1f));
        g.fill(bx, by, bx + bl, by + 1, 0xFF263238);
        g.fill(bx, by, bx + Math.min(a, b), by + 1, 0xFF78909C);
        if (b != a) {
            boolean better = (b > a) == higherBetter;
            g.fill(bx + Math.min(a, b), by, bx + Math.max(a, b), by + 1, better ? 0xFF66BB6A : 0xFFE53935);
        }
    }

    private static int cmp(float v, float base, boolean higherIsBetter) {
        if (Math.abs(v - base) < 1e-4f) return NEUTRAL;
        return (v > base) == higherIsBetter ? GOOD : BAD;
    }

    private static String fmt(float v, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", v);
    }
}
