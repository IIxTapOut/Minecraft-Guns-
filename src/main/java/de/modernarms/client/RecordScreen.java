package de.modernarms.client;

import de.modernarms.record.RecordPayloads;
import de.modernarms.record.ServiceRecord;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;

/**
 * The record book (key U): an olive service book, open on two pages - on the left what you have done, on the right
 * the decorations (ribbons, earned ones in colour; the mouse shows what each is for). Below, where the beginner's guide
 * stands, and a button to show or hide it.
 */
public class RecordScreen extends Screen {
    private static final int W = 360, H = 226;
    private static final int PAPER = 0xFFEDE6D0, INK = 0xFF2C2A22, TITLE = 0xFF3E5226, COVER = 0xFF3B4628, COVER_D = 0xFF262E1A;
    private static final String[][] STATS = {
            {ServiceRecord.KILLS, ""}, {ServiceRecord.MONSTERS, ""}, {ServiceRecord.HEADSHOTS, ""}, {ServiceRecord.LONGEST, "m"},
            {ServiceRecord.MISSIONS, ""}, {ServiceRecord.CAMPS, ""}, {ServiceRecord.BASES, ""}, {ServiceRecord.VILLAGES, ""},
            {ServiceRecord.ATTACKS, ""}, {ServiceRecord.COMMANDERS, ""}, {ServiceRecord.RECON, ""},
            {ServiceRecord.CACHES, ""}, {ServiceRecord.WRECKS, ""}, {ServiceRecord.EVENTS, ""}, {ServiceRecord.RUINS, ""},
            {ServiceRecord.FOOT, "km"}, {ServiceRecord.ROAD, "km"}, {ServiceRecord.AIR, "km"}};
    private final CompoundTag data;
    private final Set<String> earned = new HashSet<>();

    public RecordScreen(CompoundTag data) {
        super(Component.translatable("screen.modernarms.record"));
        this.data = data;
        for (Tag t : data.getList("medals", Tag.TAG_STRING)) earned.add(t.getAsString());
    }

    public static void open(CompoundTag data) {
        Minecraft.getInstance().setScreen(new RecordScreen(data));
    }

    private int x() {
        return (width - W) / 2;
    }

    private int y() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        CompoundTag g = data.getCompound("guide");
        if (g.getBoolean("on") && g.getInt("step") < g.getInt("total")) {
            Component label = Component.translatable(g.getBoolean("hidden") ? "screen.modernarms.record.guide_show" : "screen.modernarms.record.guide_hide");
            int bw = Math.max(100, font.width(label) + 12);
            addRenderableWidget(Button.builder(label, b -> PacketDistributor.sendToServer(new RecordPayloads.Request("guide")))
                    .bounds(x() + W - 12 - bw, y() + H - 26, bw, 18).build());
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = x(), y = y();
        g.fill(x - 5, y - 5, x + W + 5, y + H + 5, COVER_D);
        g.fill(x - 4, y - 4, x + W + 4, y + H + 4, COVER);
        g.fill(x, y, x + W, y + H, PAPER);
        g.fillGradient(x + W / 2 - 8, y, x + W / 2, y + H - 32, 0x00000000, 0x30000000);
        g.fillGradient(x + W / 2, y, x + W / 2 + 8, y + H - 32, 0x30000000, 0x00000000);
        g.fill(x + 8, y + H - 32, x + W - 8, y + H - 31, 0x603E5226);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int x = x(), y = y();
        var name = Minecraft.getInstance().player == null ? Component.empty() : Minecraft.getInstance().player.getName();
        // left page: what was done
        g.drawString(font, Component.translatable("screen.modernarms.record").withStyle(s -> s.withBold(true)), x + 12, y + 10, TITLE, false);
        g.drawString(font, name, x + 12, y + 21, 0xFF6E6650, false);
        int ly = y + 34;
        int step = Math.min(11, (H - 64) / STATS.length);
        for (String[] s : STATS) {
            int v = data.getInt(s[0]);
            String val = "km".equals(s[1]) ? String.format(java.util.Locale.ROOT, "%.1f km", v / 1000.0) : v + ("m".equals(s[1]) ? " m" : "");
            g.drawString(font, Component.translatable("record.modernarms.stat." + s[0]), x + 12, ly, INK, false);
            g.drawString(font, val, x + W / 2 - 14 - font.width(val), ly, TITLE, false);
            ly += step;
        }
        // right page: the decorations
        int rx = x + W / 2 + 12;
        g.drawString(font, Component.translatable("screen.modernarms.record.medals", earned.size(), ServiceRecord.MEDALS.size())
                .withStyle(s -> s.withBold(true)), rx, y + 10, TITLE, false);
        Component tip = null;
        for (int i = 0; i < ServiceRecord.MEDALS.size(); i++) {
            var m = ServiceRecord.MEDALS.get(i);
            int cx = rx + (i % 5) * 31, cy = y + 30 + (i / 5) * 40;
            boolean on = earned.contains(m.id());
            ribbon(g, cx, cy, on ? m.ribbon() : 0xFFB8B2A0, on ? m.stripe() : 0xFFD0CABA);
            int disc = on ? 0xFFD9B44A : 0xFFC4BEAC;
            g.fill(cx + 8, cy + 10, cx + 18, cy + 20, on ? 0xFF8A6A1E : 0xFFAAA490);
            g.fill(cx + 9, cy + 11, cx + 17, cy + 19, disc);
            g.fill(cx + 12, cy + 13, cx + 14, cy + 17, on ? 0xFFFFF0A0 : 0xFFD6D0BE);
            g.fill(cx + 11, cy + 14, cx + 15, cy + 16, on ? 0xFFFFF0A0 : 0xFFD6D0BE);
            if (mx >= cx && mx < cx + 26 && my >= cy && my < cy + 22) {
                int have = Math.min(data.getInt(m.stat()), m.mark());
                tip = Component.translatable("record.modernarms.medal." + m.id()).withStyle(s -> s.withBold(true)).append("\n")
                        .append(Component.translatable("record.modernarms.medal." + m.id() + ".desc")).append("\n")
                        .append(Component.translatable(on ? "screen.modernarms.record.earned" : "screen.modernarms.record.progress", have, m.mark()));
            }
        }
        // the guide
        CompoundTag gd = data.getCompound("guide");
        int gy = y + H - 22;
        if (!gd.getBoolean("on")) g.drawString(font, Component.translatable("screen.modernarms.record.guide_off"), x + 12, gy, 0xFF8A8470, false);
        else if (gd.getInt("step") >= gd.getInt("total"))
            g.drawString(font, Component.translatable("screen.modernarms.record.guide_done"), x + 12, gy, TITLE, false);
        else {
            // room up to the button
            int room = W - 24;
            for (var w : children()) if (w instanceof Button b) room = b.getX() - x - 18;
            var line = font.split(Component.translatable("screen.modernarms.record.guide", gd.getInt("step") + 1, gd.getInt("total"),
                    Component.translatable("guide.modernarms." + gd.getString("id"))), room);
            for (int i = 0; i < Math.min(2, line.size()); i++)
                g.drawString(font, line.get(i), x + 12, gy - (line.size() > 1 ? 5 : 0) + i * 10, INK, false);
        }
        if (tip != null) g.renderTooltip(font, font.split(tip, 200), mx, my);
    }

    /** A ribbon bar: its colour, a stripe down the middle, a thin edge. */
    private static void ribbon(GuiGraphics g, int x, int y, int col, int stripe) {
        g.fill(x, y, x + 26, y + 8, 0xFF2C2A22);
        g.fill(x + 1, y + 1, x + 25, y + 7, col);
        g.fill(x + 11, y + 1, x + 15, y + 7, stripe);
        g.fill(x + 4, y + 1, x + 5, y + 7, stripe);
        g.fill(x + 21, y + 1, x + 22, y + 7, stripe);
        g.fill(x + 12, y + 8, x + 14, y + 10, 0xFF8A6A1E);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ModKeys.RECORD.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
