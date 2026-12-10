package de.modernarms.client;

import de.modernarms.nation.Diplomacy;
import de.modernarms.nation.Nation;
import de.modernarms.network.NationPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Diplomacy (at the radio desk): a card per great power - its flag, how it stands with you (a bar from war to
 * alliance), where its base lies and how far it has grown, whom it is at war with - and what you can do: send a
 * gift, offer an alliance or peace, end an alliance, declare war (asked twice).
 */
public class DiplomacyScreen extends Screen {
    private static final int W = 420, H = 232, CARD = 62;
    private static final int PAPER = 0xFFE9E4D2, INK = 0xFF2C2A22, DIM = 0xFF6E6650, FRAME = 0xFF3B4628, FRAME_D = 0xFF262E1A;
    private List<NationPayloads.Entry> nations;
    private int emeralds;
    /** The nation whose "declare war" was pressed once (asks again). */
    private int confirmWar = -1;

    public DiplomacyScreen(NationPayloads.View v) {
        super(Component.translatable("screen.modernarms.diplomacy"));
        nations = v.nations();
        emeralds = v.emeralds();
    }

    public static void view(NationPayloads.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DiplomacyScreen s) {
            s.nations = v.nations();
            s.emeralds = v.emeralds();
            s.rebuildWidgets();
        } else if (v.open()) mc.setScreen(new DiplomacyScreen(v));
    }

    private int x() {
        return (width - W) / 2;
    }

    private int y() {
        return (height - H) / 2;
    }

    @Override
    protected void init() {
        int x = x(), y = y();
        for (int i = 0; i < nations.size(); i++) {
            NationPayloads.Entry e = nations.get(i);
            int cy = y + 30 + i * (CARD + 4);
            int bx = x + W - 142, bw = 132;
            int row = 0;
            switch (e.standing()) {
                case 0 -> button(e, Diplomacy.PEACE, Component.translatable("screen.modernarms.diplomacy.peace", Diplomacy.PEACE_COST), bx, cy + 6 + row++ * 20, bw, true);
                case 1 -> {
                    button(e, Diplomacy.GIFT, Component.translatable("screen.modernarms.diplomacy.gift", Diplomacy.GIFT_COST), bx, cy + 2 + row++ * 20, bw, true);
                    button(e, Diplomacy.ALLIANCE, Component.translatable("screen.modernarms.diplomacy.alliance", Diplomacy.ALLIANCE_COST), bx, cy + 2 + row++ * 20,
                            bw, e.relation() >= Diplomacy.ALLIANCE_NEEDS);
                    warButton(e, bx, cy + 2 + row * 20, bw);
                }
                default -> {
                    // an ally: four rows, a little narrower
                    button(e, Diplomacy.TRADE, Component.translatable("screen.modernarms.diplomacy.trade").withStyle(ChatFormatting.GREEN), bx, cy + 1 + row++ * 15, bw, 14, true);
                    missionButton(e, bx, cy + 1 + row++ * 15, bw);
                    button(e, Diplomacy.GIFT, Component.translatable("screen.modernarms.diplomacy.gift", Diplomacy.GIFT_COST), bx, cy + 1 + row++ * 15, bw, 14, true);
                    button(e, Diplomacy.END_ALLIANCE, Component.translatable("screen.modernarms.diplomacy.end_alliance"), bx, cy + 1 + row * 15, bw, 14, true);
                }
            }
        }
    }

    private void button(NationPayloads.Entry e, int action, Component label, int bx, int by, int bw, boolean active) {
        button(e, action, label, bx, by, bw, 18, active);
    }

    private Button button(NationPayloads.Entry e, int action, Component label, int bx, int by, int bw, int bh, boolean active) {
        Button b = Button.builder(label, btn -> {
            confirmWar = -1;
            PacketDistributor.sendToServer(new NationPayloads.Act(e.nation(), action));
        }).bounds(bx, by, bw, bh).build();
        b.active = active;
        addRenderableWidget(b);
        return b;
    }

    /** An ally's mission: take it on (its kind and pay in the tooltip), the one under way, or none today. */
    private void missionButton(NationPayloads.Entry e, int bx, int by, int bw) {
        String m = e.mission();
        if (m.startsWith("offer:")) {
            Component kind = Component.translatable("mission.modernarms." + m.substring(6));
            Button b = button(e, Diplomacy.MISSION, Component.translatable("screen.modernarms.diplomacy.mission", e.reward()).withStyle(ChatFormatting.GOLD),
                    bx, by, bw, 14, true);
            b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.modernarms.diplomacy.mission_tip", kind, e.reward())));
        } else if (m.startsWith("active:")) {
            button(e, Diplomacy.MISSION, Component.translatable("screen.modernarms.diplomacy.mission_active",
                    Component.translatable("mission.modernarms." + m.substring(7))), bx, by, bw, 14, false);
        } else {
            button(e, Diplomacy.MISSION, Component.translatable("screen.modernarms.diplomacy.mission_none"), bx, by, bw, 14, false);
        }
    }

    private void warButton(NationPayloads.Entry e, int bx, int by, int bw) {
        boolean asked = confirmWar == e.nation();
        Component label = Component.translatable(asked ? "screen.modernarms.diplomacy.war_sure" : "screen.modernarms.diplomacy.war")
                .withStyle(ChatFormatting.RED);
        addRenderableWidget(Button.builder(label, btn -> {
            if (confirmWar == e.nation()) {
                confirmWar = -1;
                PacketDistributor.sendToServer(new NationPayloads.Act(e.nation(), Diplomacy.DECLARE_WAR));
            } else {
                confirmWar = e.nation();
                rebuildWidgets();
            }
        }).bounds(bx, by, bw, 18).build());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = x(), y = y();
        g.fill(x - 5, y - 5, x + W + 5, y + H + 5, FRAME_D);
        g.fill(x - 4, y - 4, x + W + 4, y + H + 4, FRAME);
        g.fill(x, y, x + W, y + H, PAPER);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int x = x(), y = y();
        g.drawString(font, title.copy().withStyle(s -> s.withBold(true)), x + 10, y + 10, 0xFF3E5226, false);
        Component em = Component.translatable("screen.modernarms.diplomacy.emeralds", emeralds);
        g.drawString(font, em, x + W - 10 - font.width(em), y + 10, 0xFF2E7D32, false);
        for (int i = 0; i < nations.size(); i++) card(g, nations.get(i), x + 8, y + 30 + i * (CARD + 4));
    }

    private void card(GuiGraphics g, NationPayloads.Entry e, int x, int y) {
        Nation n = Nation.values()[e.nation()];
        g.fill(x, y, x + W - 16, y + CARD, 0x18000000);
        g.fill(x, y, x + 3, y + CARD, n.colour);
        flag(g, n, x + 8, y + 7);
        Component name = n.title().copy().withStyle(s -> s.withBold(true));
        g.drawString(font, name, x + 40, y + 6, INK, false);
        String[] st = {"war", "neutral", "ally"};
        int[] stc = {0xFFC62828, 0xFF8D6E00, 0xFF2E7D32};
        Component standing = Component.translatable("screen.modernarms.diplomacy.standing." + st[e.standing()]);
        g.drawString(font, standing, x + 40 + font.width(name) + 8, y + 6, stc[e.standing()], false);
        // the bar: -100 (war) .. 100 (alliance), the thresholds marked
        int bx = x + 40, by = y + 19, bw = 140;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + 6, 0xFF3A3A30);
        g.fill(bx, by, bx + bw * 25 / 100, by + 5, 0xFFB85450);
        g.fill(bx + bw * 25 / 100, by, bx + bw * 75 / 100, by + 5, 0xFFC9B878);
        g.fill(bx + bw * 75 / 100, by, bx + bw, by + 5, 0xFF6FA86A);
        int mark = bx + (e.relation() + 100) * bw / 200;
        g.fill(mark - 1, by - 3, mark + 2, by + 8, INK);
        // the base
        String dir = compass(e.bearing());
        Component base = e.dist() == 0 ? Component.translatable("screen.modernarms.diplomacy.base_none")
                : Component.translatable(e.known() ? "screen.modernarms.diplomacy.base_known" : "screen.modernarms.diplomacy.base_rumour",
                e.stage() + 1, de.modernarms.nation.NationBases.LAST + 1, e.dist(), Component.translatable("screen.modernarms.dir." + dir));
        // wrapped to the room left of the buttons (a long line goes on to a second one)
        int room = W - 142 - 8 - 40 - 6, line = y + 30;
        for (var part : font.split(base, room)) {
            g.drawString(font, part, x + 40, line, DIM, false);
            line += 10;
        }
        // their wars
        Component wars = Component.translatable("screen.modernarms.diplomacy.at_peace");
        StringBuilder ids = new StringBuilder();
        for (Nation o : Nation.values()) if ((e.wars() & (1 << o.ordinal())) != 0) ids.append(ids.isEmpty() ? "" : ", ").append(o.title().getString());
        if (!ids.isEmpty()) wars = Component.translatable("screen.modernarms.diplomacy.at_war", ids.toString());
        g.drawString(font, wars, x + 40, Math.max(y + 42, line + 1), ids.isEmpty() ? DIM : 0xFFB03A2E, false);
    }

    /** The flag, drawn small: the same design as the banners on their bases. */
    public static void flag(GuiGraphics g, Nation n, int x, int y) {
        int w = 26, h = 18;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF202020);
        switch (n) {
            case WEST -> {
                g.fill(x, y, x + w, y + h, 0xFF2D4F9E);
                g.fill(x + w / 2 - 1, y + 2, x + w / 2 + 1, y + h - 2, 0xFFF0F0F0);
                g.fill(x + 3, y + h / 2 - 1, x + w - 3, y + h / 2 + 1, 0xFFF0F0F0);
                g.fill(x + w / 2 - 3, y + h / 2 - 3, x + w / 2 + 3, y + h / 2 + 3, 0xFF2D4F9E);
                g.fill(x + w / 2 - 1, y + h / 2 - 1, x + w / 2 + 1, y + h / 2 + 1, 0xFFF0F0F0);
            }
            case EAST -> {
                g.fill(x, y, x + w, y + h / 3, 0xFFF0F0F0);
                g.fill(x, y + h / 3, x + w, y + 2 * h / 3, 0xFF2D4F9E);
                g.fill(x, y + 2 * h / 3, x + w, y + h, 0xFFC62828);
            }
            case PEOPLES -> {
                g.fill(x, y, x + w, y + h, 0xFFC62828);
                g.fill(x + 3, y + 3, x + 9, y + 9, 0xFFF2C230);
                g.fill(x + 11, y + 2, x + 13, y + 4, 0xFFF2C230);
                g.fill(x + 13, y + 5, x + 15, y + 7, 0xFFF2C230);
                g.fill(x + 11, y + 8, x + 13, y + 10, 0xFFF2C230);
            }
        }
    }

    static String compass(int bearing) {
        String[] d = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return d[Math.floorMod(Math.round(bearing / 45f), 8)];
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
