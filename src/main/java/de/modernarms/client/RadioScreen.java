package de.modernarms.client;

import de.modernarms.fob.OutpostPayloads;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The radio of an outpost, drawn as a field radio: an olive set with a dark green screen. It shows how the outpost
 * stands (garrison, MG posts, reconnaissance round it, the aid corner), when the next supply run goes and what has gone
 * so far, lets one choose what the outpost sends (balanced, fuel, ammunition - three cards) and whether to come back
 * in here after dying.
 */
public class RadioScreen extends Screen {
    private static final int W = 372, H = 252;
    private static final int OLIVE = 0xFF4B5320, OLIVE_DARK = 0xFF2E3318, OLIVE_LIGHT = 0xFF6B7536, SCREEN = 0xFF0C1A0F,
            SCREEN_LINE = 0xFF1C3320, GREEN = 0xFF8CFF8C, GREEN_DIM = 0xFF4FA35A, AMBER = 0xFFFFC14D, RED = 0xFFFF6B5B,
            DIESEL = 0xFFE0A040, AMMO_C = 0xFFB0C060;
    private static final String[] FOCI = {"BALANCED", "FUEL", "AMMO"};
    private static final int CARD_W = 108, CARD_H = 64;

    private final BlockPos radio;
    private CompoundTag data;
    private long opened;
    private boolean asked;

    public RadioScreen(BlockPos radio, CompoundTag data) {
        super(Component.translatable("screen.modernarms.radio"));
        this.radio = radio;
        this.data = data;
        this.opened = Util.getMillis();
    }

    /** Opens the menu, or refreshes it if it is open already at this radio. */
    public static void open(BlockPos radio, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RadioScreen r && r.radio.equals(radio)) {
            r.data = data;
            r.opened = Util.getMillis();
            r.asked = false;
            r.rebuildWidgets();
            return;
        }
        mc.setScreen(new RadioScreen(radio, data));
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(4, (height - H) / 2);
    }

    private void send(String action) {
        PacketDistributor.sendToServer(new OutpostPayloads.Action(radio, action));
    }

    @Override
    protected void init() {
        int l = left(), t = top();
        boolean here = data.getBoolean("respawn");
        Button respawn = Button.builder(Component.translatable("screen.modernarms.radio.respawn",
                        Component.translatable(here ? "screen.modernarms.radio.on" : "screen.modernarms.radio.off")), b -> send("respawn"))
                .bounds(l + 12, t + H - 28, 200, 20).build();
        respawn.setTooltip(Tooltip.create(Component.translatable("screen.modernarms.radio.respawn.tip")));
        addRenderableWidget(respawn);
        addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.radio.close"), b -> onClose())
                .bounds(l + W - 92, t + H - 28, 80, 20).build());
    }

    @Override
    public void tick() {
        // fresh figures every few seconds (garrison, reconnaissance, the countdown)
        if (!asked && Util.getMillis() - opened > 4000) {
            asked = true;
            send("refresh");
        }
    }

    private int cardX(int i) {
        return left() + 12 + i * (CARD_W + 6);
    }

    private int cardY() {
        return top() + 150;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && data.getBoolean("supplyOn") && data.getBoolean("mayCommand")) {
            for (int i = 0; i < FOCI.length; i++) {
                int x = cardX(i), y = cardY();
                if (mx >= x && mx < x + CARD_W && my >= y && my < y + CARD_H) {
                    if (!FOCI[i].equals(data.getString("focus"))) {
                        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
                        data.putString("focus", FOCI[i]); // shown at once; the server confirms
                        send("focus:" + FOCI[i]);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private Component name() {
        String[] p = data.getString("name").split("\\|", -1);
        return Component.translatable(p[0], p.length > 1 ? p[1] : "");
    }

    /** The set itself goes under the buttons. */
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int l = left(), t = top();
        // the set: olive casing with a darker rim, screws in the corners, a handle on top
        g.fill(l + W / 2 - 50, t - 6, l + W / 2 + 50, t, OLIVE_DARK);
        g.fill(l + W / 2 - 46, t - 4, l + W / 2 + 46, t, OLIVE);
        g.fill(l - 2, t - 2, l + W + 2, t + H + 2, 0xFF1A1D0E);
        g.fill(l, t, l + W, t + H, OLIVE);
        g.fill(l, t, l + W, t + 1, OLIVE_LIGHT);
        g.fill(l, t, l + 1, t + H, OLIVE_LIGHT);
        for (int[] c : new int[][]{{l + 4, t + 4}, {l + W - 7, t + 4}, {l + 4, t + H - 7}, {l + W - 7, t + H - 7}}) {
            g.fill(c[0], c[1], c[0] + 3, c[1] + 3, OLIVE_DARK);
            g.fill(c[0] + 1, c[1], c[0] + 2, c[1] + 3, 0xFF8A9150);
        }
        // the aerial socket
        g.fill(l + W - 26, t - 14, l + W - 22, t, 0xFF222222);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int l = left(), t = top();
        g.drawString(font, Component.translatable("screen.modernarms.radio").getString().toUpperCase(java.util.Locale.ROOT), l + 12, t + 8, 0xFFE8E0B0, false);
        g.drawString(font, name(), l + 12, t + 20, 0xFFFFFFFF, true);
        badge(g, l + W - 12, t + 9);

        // the screen
        int sx = l + 10, sy = t + 34, sw = W - 20, sh = 106;
        g.fill(sx - 1, sy - 1, sx + sw + 1, sy + sh + 1, 0xFF050805);
        g.fill(sx, sy, sx + sw, sy + sh, SCREEN);
        for (int y = sy + 1; y < sy + sh; y += 3) g.fill(sx, y, sx + sw, y + 1, 0x30000000);
        int col2 = sx + sw / 2 + 4;
        g.fill(col2 - 5, sy + 4, col2 - 4, sy + sh - 4, SCREEN_LINE);
        situation(g, sx + 6, sy + 5, sw / 2 - 14);
        supply(g, col2, sy + 5, sw / 2 - 10);

        // the choice of what goes to the base
        g.drawString(font, Component.translatable("screen.modernarms.radio.focus"), l + 12, cardY() - 11, AMBER, false);
        g.drawString(font, Component.translatable("screen.modernarms.radio.focus.hint"), l + 12 + font.width(
                Component.translatable("screen.modernarms.radio.focus")) + 8, cardY() - 11, 0xFFCFD0A8, false);
        for (int i = 0; i < FOCI.length; i++) card(g, i, mx, my);
    }

    private void badge(GuiGraphics g, int right, int y) {
        String st = data.getString("state");
        boolean ok = "working".equals(st);
        Component c = Component.translatable("outpost.modernarms.state." + st);
        int w = font.width(c) + 16;
        g.fill(right - w, y - 3, right, y + 10, 0xFF1A1D0E);
        boolean blink = ok || (Util.getMillis() / 500) % 2 == 0;
        g.fill(right - w + 4, y + 1, right - w + 9, y + 6, blink ? (ok ? 0xFF55FF55 : RED) : 0xFF402020);
        g.drawString(font, c, right - w + 12, y, ok ? GREEN : RED, false);
    }

    /** Left half of the screen: the garrison, the reconnaissance, the aid corner. */
    private void situation(GuiGraphics g, int x, int y, int w) {
        g.drawString(font, Component.translatable("screen.modernarms.radio.situation"), x, y, AMBER, false);
        y += 13;
        if (data.getBoolean("defense")) {
            row(g, x, y, w, Component.translatable("screen.modernarms.radio.guards"), data.getInt("guards"), data.getInt("guardsAll"));
            y += 11;
            int replace = data.getInt("replace");
            if (replace >= 0 && data.getInt("guards") < data.getInt("guardsAll")) {
                g.drawString(font, Component.translatable("screen.modernarms.radio.replace", clock(replace - seconds())), x + 6, y, GREEN_DIM, false);
                y += 10;
            }
            row(g, x, y, w, Component.translatable("screen.modernarms.radio.posts"), data.getInt("posts"), data.getInt("postsAll"));
            y += 11;
            g.drawString(font, Component.translatable("screen.modernarms.radio.range", data.getInt("range")), x + 6, y, GREEN_DIM, false);
            y += 13;
        } else {
            g.drawString(font, Component.translatable("screen.modernarms.radio.defense_off"), x, y, GREEN_DIM, false);
            y += 13;
        }
        if (data.getBoolean("reconOn")) {
            float r = data.getFloat("recon");
            g.drawString(font, Component.translatable("screen.modernarms.radio.recon"), x, y, GREEN, false);
            String pct = Math.round(r * 100) + " %";
            bar(g, x + w - 70 - font.width(pct) - 4, y + 1, 70, r, GREEN);
            g.drawString(font, pct, x + w - font.width(pct), y, GREEN, false);
            y += 11;
            g.drawString(font, Component.translatable("screen.modernarms.radio.recon_area", data.getInt("reconRadius")), x + 6, y, GREEN_DIM, false);
            y += 13;
        }
        g.fill(x + 2, y, x + 5, y + 7, RED);
        g.fill(x, y + 2, x + 7, y + 5, RED);
        g.drawString(font, Component.translatable("screen.modernarms.radio.medic"), x + 10, y, GREEN, false);
    }

    private void row(GuiGraphics g, int x, int y, int w, Component label, int n, int all) {
        g.drawString(font, label, x, y, GREEN, false);
        String s = n + " / " + all;
        int bx = x + w - font.width(s) - 6 - all * 8;
        for (int i = 0; i < all; i++) g.fill(bx + i * 8, y + 1, bx + i * 8 + 6, y + 7, i < n ? GREEN : 0xFF2A4030);
        g.drawString(font, s, x + w - font.width(s), y, n < all ? AMBER : GREEN, false);
    }

    private void bar(GuiGraphics g, int x, int y, int w, float f, int c) {
        g.fill(x, y, x + w, y + 7, 0xFF1C3320);
        g.fill(x + 1, y + 1, x + 1 + Math.round((w - 2) * Mth.clamp(f, 0, 1)), y + 6, c);
    }

    private int seconds() {
        return (int) ((Util.getMillis() - opened) / 1000);
    }

    private static String clock(int s) {
        s = Math.max(0, s);
        return s / 60 + ":" + String.format("%02d", s % 60);
    }

    /** Right half: the next supply run and what has gone so far. */
    private void supply(GuiGraphics g, int x, int y, int w) {
        g.drawString(font, Component.translatable("screen.modernarms.radio.supply"), x, y, AMBER, false);
        y += 13;
        if (!data.getBoolean("supplyOn")) {
            g.drawString(font, Component.translatable("screen.modernarms.radio.supply_off"), x, y, GREEN_DIM, false);
            return;
        }
        if (!"working".equals(data.getString("state"))) {
            g.drawString(font, Component.translatable("screen.modernarms.radio.silent"), x, y, RED, false);
            return;
        }
        int left = Math.max(0, data.getInt("next") - seconds());
        g.drawString(font, Component.translatable("screen.modernarms.radio.next"), x, y, GREEN, false);
        String c = clock(left);
        g.drawString(font, c, x + w - font.width(c), y, AMBER, false);
        y += 11;
        bar(g, x, y, w, 1f - left / 300f, AMBER);
        y += 13;
        String f = data.getString("focus");
        g.drawString(font, Component.translatable("screen.modernarms.radio.per_run"), x, y, GREEN, false);
        y += 11;
        drum(g, x + 2, y);
        g.drawString(font, Component.translatable("screen.modernarms.radio.litres", data.getInt("fuel_" + f)), x + 14, y + 1,
                data.getBoolean("dieselOn") ? GREEN : GREEN_DIM, false);
        crate(g, x + w / 2, y + 1);
        g.drawString(font, Component.translatable("screen.modernarms.radio.points", data.getInt("ammo_" + f)), x + w / 2 + 13, y + 1,
                data.getBoolean("ammoOn") ? GREEN : GREEN_DIM, false);
        y += 16;
        g.drawString(font, Component.translatable("screen.modernarms.radio.sofar", data.getInt("runs")), x, y, GREEN_DIM, false);
        y += 10;
        g.drawString(font, Component.translatable("screen.modernarms.radio.sofar2", data.getInt("fuelSent"), data.getInt("ammoSent")), x, y, GREEN_DIM, false);
    }

    /** One card of the choice: name, icons, what goes each run, the part of each. */
    private void card(GuiGraphics g, int i, int mx, int my) {
        int x = cardX(i), y = cardY();
        String f = FOCI[i];
        boolean on = f.equals(data.getString("focus")), hover = mx >= x && mx < x + CARD_W && my >= y && my < y + CARD_H;
        boolean usable = data.getBoolean("supplyOn") && data.getBoolean("mayCommand");
        g.fill(x - 1, y - 1, x + CARD_W + 1, y + CARD_H + 1, on ? AMBER : hover && usable ? 0xFFB8C080 : 0xFF1A1D0E);
        g.fill(x, y, x + CARD_W, y + CARD_H, on ? 0xFF33402A : hover && usable ? 0xFF2C3520 : 0xFF222914);
        g.drawCenteredString(font, Component.translatable("outpost.modernarms.focus." + f.toLowerCase(java.util.Locale.ROOT)),
                x + CARD_W / 2, y + 5, on ? AMBER : 0xFFE8E0B0);
        int fuel = data.getInt("fuel_" + f), ammo = data.getInt("ammo_" + f);
        // icons: as many drums and crates as the share is big
        int drums = Math.max(1, Math.round(fuel / 80f)), crates = Math.max(1, Math.round(ammo / 30f));
        int iy = y + 18, ix = x + 8;
        for (int k = 0; k < drums; k++) drum(g, ix + k * 10, iy);
        int cx = x + CARD_W - 8 - crates * 12;
        for (int k = 0; k < crates; k++) crate(g, cx + k * 12, iy + 1);
        // the bars: diesel against the most any focus sends, ammunition the same
        int maxF = 1, maxA = 1;
        for (String o : FOCI) {
            maxF = Math.max(maxF, data.getInt("fuel_" + o));
            maxA = Math.max(maxA, data.getInt("ammo_" + o));
        }
        bar(g, x + 8, y + 36, CARD_W - 16, fuel / (float) maxF, DIESEL);
        bar(g, x + 8, y + 45, CARD_W - 16, ammo / (float) maxA, AMMO_C);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.radio.card", fuel, ammo), x + CARD_W / 2, y + 54, 0xFFCFD0A8);
        if (on) g.drawString(font, "✔", x + CARD_W - 11, y + 4, AMBER, false);
    }

    /** A diesel drum, 8 x 12. */
    private static void drum(GuiGraphics g, int x, int y) {
        g.fill(x, y + 1, x + 8, y + 11, 0xFF2F5A2A);
        g.fill(x + 1, y, x + 7, y + 12, 0xFF3D7035);
        g.fill(x, y + 4, x + 8, y + 5, 0xFF1E3A1B);
        g.fill(x, y + 8, x + 8, y + 9, 0xFF1E3A1B);
        g.fill(x + 2, y + 1, x + 3, y + 11, 0x40FFFFFF);
    }

    /** An ammunition crate, 10 x 9. */
    private static void crate(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 10, y + 9, 0xFF3F4A22);
        g.fill(x + 1, y + 1, x + 9, y + 8, 0xFF5C6B31);
        g.fill(x + 1, y + 4, x + 9, y + 5, 0xFF2E3618);
        g.fill(x + 4, y + 2, x + 6, y + 3, 0xFFE0C060);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
