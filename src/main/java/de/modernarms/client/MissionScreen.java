package de.modernarms.client;

import de.modernarms.fob.FobPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The mission page of the situation table: the offers of the day (what, where from the base, how many, the pay) and
 * the mission under way with how it stands.
 */
public class MissionScreen extends Screen {
    private static final int W = 380, ROW = 46, ACTIVE = 62;
    private static final String[] DIRS = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
    private final BlockPos table;
    private final CompoundTag data, missions;

    public MissionScreen(BlockPos table, CompoundTag data) {
        super(Component.translatable("screen.modernarms.missions"));
        this.table = table;
        this.data = data;
        this.missions = data.getCompound("missions");
    }

    /** The offers (none shown while a mission is under way: they cannot be taken on then). */
    private ListTag offers() {
        return busy() ? new ListTag() : missions.getList("offers", Tag.TAG_COMPOUND);
    }

    private boolean busy() {
        return missions.contains("active");
    }

    private int left() {
        return width / 2 - W / 2;
    }

    private int top() {
        int h = 20 + (busy() ? ACTIVE + 16 : 0) + offers().size() * ROW + 30;
        return Math.max(50, (height - h) / 2 + 12);
    }

    private int offersTop() {
        return top() + 20 + (busy() ? ACTIVE + 16 : 0);
    }

    @Override
    protected void init() {
        int left = left();
        FobScreen.tabs(this, this::addRenderableWidget, table, data, 3, top() - 26);
        if (busy()) {
            addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.missions.abandon"),
                    b -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#mission:abandon")))
                    .bounds(left + W - 84, top() + 20 + ACTIVE - 24, 80, 20).build());
        }
        ListTag l = offers();
        for (int i = 0; i < l.size(); i++) {
            int idx = i;
            Button b = Button.builder(Component.translatable("screen.modernarms.missions.accept"),
                    x -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#mission:accept:" + idx)))
                    .bounds(left + W - 84, offersTop() + i * ROW + 20, 80, 20).build();
            b.active = !busy();
            addRenderableWidget(b);
        }
    }

    private Component where(CompoundTag m) {
        Component w = Component.translatable("screen.modernarms.missions.where", m.getInt("dist"),
                Component.translatable("screen.modernarms.dir." + DIRS[Math.floorMod(m.getInt("dir"), 8)]), m.getInt("x"), m.getInt("z"));
        String place = m.getString("place");
        if (place.isEmpty()) return w;
        return w.copy().append(" · ").append(placeName(place));
    }

    /** The place of a mission: a village, or an outpost ("key|suffix"). */
    static Component placeName(String place) {
        if ("village".equals(place)) return Component.translatable("mission.modernarms.place.village");
        String[] p = place.split("\\|", -1);
        return Component.translatable(p[0], p.length > 1 ? p[1] : "");
    }

    private Component pay(CompoundTag m) {
        Component pay = Component.translatable(m.getBoolean("blueprint") ? "screen.modernarms.missions.pay_bp" : "screen.modernarms.missions.pay",
                m.getInt("emeralds"));
        // an ally's mission: for whom
        var patron = de.modernarms.nation.Nation.byId(m.getString("patron"));
        return patron == null ? pay : pay.copy().append(" · ").append(Component.translatable("screen.modernarms.missions.patron", patron.title()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int left = left(), top = top();
        g.drawCenteredString(font, Component.translatable("screen.modernarms.missions.title", missions.getInt("done")), width / 2, top - 40, 0xFFE8C547);
        if (busy()) {
            CompoundTag a = missions.getCompound("active");
            int y = top + 20;
            g.fill(left - 4, y - 2, left + W, y + ACTIVE, 0x90302810);
            String type = a.getString("type");
            g.drawString(font, Component.translatable("screen.modernarms.missions.active",
                    Component.translatable("mission.modernarms." + type)), left, y + 1, 0xFFE8B030);
            g.drawString(font, where(a), left, y + 13, 0xFFCCCCCC);
            String phase = a.getString("phase");
            Object a2 = phase.startsWith("village") ? String.format(java.util.Locale.ROOT, "%d:%02d", a.getInt("a1") / 60, a.getInt("a1") % 60) : a.getInt("a1");
            g.drawString(font, Component.translatable("screen.modernarms.missions.phase." + phase, a.getInt("left"), a2, a.getInt("a2")), left, y + 25, 0xFFFFD27F);
            g.drawString(font, Component.translatable("screen.modernarms.missions.days",
                    String.format(java.util.Locale.ROOT, "%.1f", a.getFloat("days"))), left, y + 37, 0xFFE07B5F);
            g.drawString(font, pay(a), left, y + 49, 0xFF7FD27F);
        }
        ListTag l = offers();
        int oy = offersTop();
        if (l.isEmpty())
            g.drawCenteredString(font, Component.translatable(busy() ? "screen.modernarms.missions.after" : "screen.modernarms.missions.none"),
                    width / 2, oy + 6, 0xFF999999);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag m = l.getCompound(i);
            int y = oy + i * ROW;
            g.fill(left - 4, y - 2, left + W, y + ROW - 4, 0x80000000);
            String type = m.getString("type");
            g.drawString(font, Component.translatable("mission.modernarms." + type), left, y + 1, busy() ? 0xFF999999 : 0xFFFFFFFF);
            g.drawString(font, Component.translatable("mission.modernarms." + type + ".desc"), left, y + 11, 0xFFAAAAAA);
            g.drawString(font, Component.translatable("screen.modernarms.missions.enemy", m.getInt("squad")).append("  ").append(where(m)),
                    left, y + 21, 0xFFCCCCCC);
            g.drawString(font, pay(m), left, y + 31, 0xFF7FD27F);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
