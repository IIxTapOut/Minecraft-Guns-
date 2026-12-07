package de.modernarms.client;

import de.modernarms.fob.FobPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The build menu of the situation table: every building of the master plan with what it does, what it costs (what
 * you carry in green, what is missing in red) and a button to build it - paid from the inventory, up at once.
 */
public class FobScreen extends Screen {
    private static final int ROW = 40, PER_PAGE = 5, W = 380;
    private final BlockPos table;
    private final CompoundTag data;
    private final List<CompoundTag> rows = new ArrayList<>();
    private int page;

    public FobScreen(BlockPos table, CompoundTag data, int page) {
        super(Component.translatable("screen.modernarms.fob"));
        this.table = table;
        this.data = data;
        ListTag l = data.getList("b", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) rows.add(l.getCompound(i));
        this.page = Math.max(0, Math.min(page, pages() - 1));
    }

    /** Opens the menu, or refreshes it in place (same page) if it is already open. */
    public static void open(BlockPos table, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        int page = mc.screen instanceof FobScreen s ? s.page : 0;
        mc.setScreen(new FobScreen(table, data, page));
    }

    private int pages() {
        return Math.max(1, (rows.size() + PER_PAGE - 1) / PER_PAGE);
    }

    private int top() {
        return Math.max(40, height / 2 - (PER_PAGE * ROW) / 2);
    }

    private int left() {
        return width / 2 - W / 2;
    }

    @Override
    protected void init() {
        int left = left(), top = top();
        for (int k = 0; k < PER_PAGE; k++) {
            int i = page * PER_PAGE + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            int state = r.getInt("state");
            Component label = switch (state) {
                case 0 -> Component.translatable("screen.modernarms.fob.built");
                case 1 -> Component.translatable("screen.modernarms.fob.build");
                case 2 -> Component.translatable("screen.modernarms.fob.locked");
                default -> Component.translatable("screen.modernarms.fob.planned");
            };
            Button b = Button.builder(label, btn -> PacketDistributor.sendToServer(new FobPayloads.Build(table, r.getString("id"))))
                    .bounds(left + W - 84, top + k * ROW + 9, 80, 20).build();
            b.active = state == 1 && affordable(r) && !data.getBoolean("busy");
            addRenderableWidget(b);
        }
        if (data.getBoolean("founded")) {
            int y = guardsY();
            Button send = Button.builder(Component.translatable("screen.modernarms.fob.guards.send"),
                    b -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#guards")))
                    .bounds(left + W - 84 - 124, y, 120, 20).build();
            send.active = data.getInt("guards") < data.getInt("posts");
            Button off = Button.builder(Component.translatable("screen.modernarms.fob.guards.recall"),
                    b -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#recall")))
                    .bounds(left + W - 84, y, 80, 20).build();
            off.active = data.getInt("guards") > 0;
            addRenderableWidget(send);
            addRenderableWidget(off);
        }
        if (pages() > 1) {
            int y = top + PER_PAGE * ROW + 4;
            Button prev = Button.builder(Component.literal("<"), b -> {
                page--;
                rebuildWidgets();
            }).bounds(width / 2 - 50, y, 20, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> {
                page++;
                rebuildWidgets();
            }).bounds(width / 2 + 30, y, 20, 20).build();
            prev.active = page > 0;
            next.active = page < pages() - 1;
            addRenderableWidget(prev);
            addRenderableWidget(next);
        }
    }

    /** The row of the guard buttons, under the help line. */
    private int guardsY() {
        return top() + PER_PAGE * ROW + (pages() > 1 ? 30 : 6) + 14;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static int have(Item item) {
        var p = Minecraft.getInstance().player;
        int n = 0;
        if (p != null) for (ItemStack st : p.getInventory().items) if (st.is(item)) n += st.getCount();
        return n;
    }

    private static boolean creative() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getAbilities().instabuild;
    }

    private static boolean affordable(CompoundTag r) {
        if (creative()) return true;
        ListTag cost = r.getList("cost", Tag.TAG_COMPOUND);
        for (int i = 0; i < cost.size(); i++) {
            CompoundTag c = cost.getCompound(i);
            if (have(item(c.getString("item"))) < c.getInt("n")) return false;
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int left = left(), top = top();
        g.drawCenteredString(font, title, width / 2, top - 30, 0xFFE8C547);
        Component sub = !data.getBoolean("founded") ? Component.translatable("screen.modernarms.fob.none")
                : data.getBoolean("busy") ? Component.translatable("screen.modernarms.fob.busy")
                : Component.translatable("screen.modernarms.fob.state", data.getInt("baseY"));
        g.drawCenteredString(font, sub, width / 2, top - 17, 0xFF9FCF9F);
        for (int k = 0; k < PER_PAGE; k++) {
            int i = page * PER_PAGE + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            int y = top + k * ROW, state = r.getInt("state");
            g.fill(left - 4, y - 2, left + W, y + ROW - 4, state == 0 ? 0x80203820 : 0x80000000);
            String name = r.getString("name");
            g.drawString(font, Component.translatable("fob.modernarms.building." + name), left, y + 1,
                    state == 3 ? 0xFF888888 : 0xFFFFFFFF);
            String desc = Component.translatable("fob.modernarms.building." + name + ".desc").getString();
            int room = W - 96;
            if (font.width(desc) > room) desc = font.plainSubstrByWidth(desc, room - font.width("…")) + "…";
            g.drawString(font, desc, left, y + 11, 0xFFAAAAAA);
            ListTag cost = r.getList("cost", Tag.TAG_COMPOUND);
            int x = left;
            for (int c = 0; c < cost.size() && state != 0; c++) {
                CompoundTag ct = cost.getCompound(c);
                Item it = item(ct.getString("item"));
                int need = ct.getInt("n"), got = have(it);
                g.renderItem(new ItemStack(it), x, y + 20);
                String txt = need + "";
                g.drawString(font, txt, x + 17, y + 25, creative() || got >= need ? 0xFF7FDF7F : 0xFFFF6B6B);
                x += 22 + font.width(txt);
                if (mx >= x - 22 - font.width(txt) && mx < x - 4 && my >= y + 20 && my < y + 36)
                    g.renderTooltip(font, Component.translatable("screen.modernarms.fob.cost", new ItemStack(it).getHoverName(), got, need), mx, my);
            }
        }
        if (pages() > 1)
            g.drawCenteredString(font, (page + 1) + " / " + pages(), width / 2, top + PER_PAGE * ROW + 10, 0xFFCCCCCC);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.fob.help"), width / 2,
                top + PER_PAGE * ROW + (pages() > 1 ? 30 : 6), 0xFF999999);
        if (data.getBoolean("founded"))
            g.drawString(font, Component.translatable("screen.modernarms.fob.guards", data.getInt("guards"), data.getInt("posts")),
                    left, guardsY() + 6, 0xFFE8C547);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
