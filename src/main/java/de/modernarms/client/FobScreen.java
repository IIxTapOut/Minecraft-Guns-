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
    private static final int ROW = 40, W = 380;
    /** Rows below the list: the page line, the help line, the guard, attack and alarm rows and the status lines. */
    private static final int BELOW = 30 + 14 + 24 + 24 + 20 + 26;
    private static final String[] INTENSITY = {"light", "normal", "heavy", "extreme"};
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
        this.page = Math.max(0, page);
    }

    /** Opens the menu, or refreshes it in place (same page) if it is already open. */
    public static void open(BlockPos table, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MissionScreen) {
            mc.setScreen(new MissionScreen(table, data));
            return;
        }
        int page = mc.screen instanceof FobScreen s ? s.page : 0;
        mc.setScreen(new FobScreen(table, data, page));
    }

    private int pages() {
        return Math.max(1, (rows.size() + perPage() - 1) / perPage());
    }

    /** Buildings on a page: five, fewer in a small window so the lines below stay on the screen. */
    private int perPage() {
        return Math.max(2, Math.min(5, (height - 40 - BELOW) / ROW));
    }

    private int top() {
        // the rows, the page line, the help line, the guard row, the attack row and the alarm row below them
        return Math.max(36, (height - (perPage() * ROW + BELOW)) / 2 + 12);
    }

    private int left() {
        return width / 2 - W / 2;
    }

    @Override
    protected void init() {
        page = Math.min(page, pages() - 1);
        int left = left(), top = top();
        for (int k = 0; k < perPage(); k++) {
            int i = page * perPage() + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            int state = r.getInt("state");
            boolean renew = state == 0 && r.getBoolean("renew");
            Component label = switch (state) {
                case 0 -> Component.translatable(renew ? "screen.modernarms.fob.renew" : "screen.modernarms.fob.built");
                case 1 -> Component.translatable("screen.modernarms.fob.build");
                case 2 -> Component.translatable("screen.modernarms.fob.locked");
                default -> Component.translatable("screen.modernarms.fob.planned");
            };
            String id = (renew ? "#renew:" : "") + r.getString("id");
            Button b = Button.builder(label, btn -> PacketDistributor.sendToServer(new FobPayloads.Build(table, id)))
                    .bounds(left + W - 84, top + k * ROW + 9, 80, 20)
                    .tooltip(renew ? net.minecraft.client.gui.components.Tooltip.create(
                            Component.translatable("screen.modernarms.fob.renew.tip")) : null).build();
            b.active = (state == 1 || renew) && affordable(r) && !data.getBoolean("busy");
            addRenderableWidget(b);
            if (data.getBoolean("founded")) {
                // see it first: the building as a hologram where it will stand
                Button look = Button.builder(Component.translatable("screen.modernarms.fob.preview"),
                                btn -> de.modernarms.client.ui.BuildPreviewScreen.request(table, r, this))
                        .bounds(left + W - 84 - 62, top + k * ROW + 9, 58, 20)
                        .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.modernarms.fob.preview.tip")))
                        .build();
                addRenderableWidget(look);
            }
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
            // attacks on the base: on / off and how strong
            int ay = y + 24;
            boolean on = data.getBoolean("attacks");
            Button att = Button.builder(Component.translatable(on ? "screen.modernarms.fob.attacks.on" : "screen.modernarms.fob.attacks.off"),
                    b -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#attacks")))
                    .bounds(left + W - 84 - 124, ay, 120, 20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.modernarms.fob.attacks.tip"))).build();
            String in = INTENSITY[Math.max(0, Math.min(INTENSITY.length - 1, data.getInt("intensity")))];
            Button str = Button.builder(Component.translatable("screen.modernarms.fob.intensity",
                            Component.translatable("fob.modernarms.intensity." + in)),
                    b -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#intensity")))
                    .bounds(left + W - 84, ay, 80, 20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.modernarms.fob.intensity.tip"))).build();
            att.active = str.active = data.getBoolean("mayset");
            addRenderableWidget(att);
            addRenderableWidget(str);
            // alarm: everyone to their battle stations, the siren; again: all clear
            boolean alarm = data.getBoolean("alarm");
            Button al = Button.builder(Component.translatable(alarm ? "screen.modernarms.fob.alarm.off" : "screen.modernarms.fob.alarm.on"),
                    b -> PacketDistributor.sendToServer(new FobPayloads.Build(table, "#alarm")))
                    .bounds(left + W - 84 - 124, ay + 24, 120, 20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.modernarms.fob.alarm.tip"))).build();
            addRenderableWidget(al);
            // the missions page
            CompoundTag ms = data.getCompound("missions");
            Button mi = Button.builder(Component.translatable(ms.contains("active") ? "screen.modernarms.fob.missions.busy" : "screen.modernarms.fob.missions"),
                    b -> Minecraft.getInstance().setScreen(new MissionScreen(table, data)))
                    .bounds(left + W - 84, ay + 24, 80, 20).build();
            addRenderableWidget(mi);
        }
        if (pages() > 1) {
            int y = top + perPage() * ROW + 4;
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
    private static final String[] FACTORY_STATES = {"none", "running", "no_powder", "no_metal", "no_diesel", "full"};

    private int guardsY() {
        return top() + perPage() * ROW + (pages() > 1 ? 30 : 6) + 14;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    public static int have(Item item) {
        var p = Minecraft.getInstance().player;
        int n = 0;
        if (p != null) for (ItemStack st : p.getInventory().items) if (st.is(item)) n += st.getCount();
        return n;
    }

    public static boolean creative() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getAbilities().instabuild;
    }

    public static boolean affordable(CompoundTag r) {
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
        for (int k = 0; k < perPage(); k++) {
            int i = page * perPage() + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            int y = top + k * ROW, state = r.getInt("state");
            g.fill(left - 4, y - 2, left + W, y + ROW - 4, state == 0 ? 0x80203820 : 0x80000000);
            String name = r.getString("name");
            g.drawString(font, Component.translatable("fob.modernarms.building." + name), left, y + 1,
                    state == 3 ? 0xFF888888 : 0xFFFFFFFF);
            String desc = Component.translatable("fob.modernarms.building." + name + ".desc").getString();
            int room = W - (data.getBoolean("founded") ? 158 : 96);
            if (font.width(desc) > room) desc = font.plainSubstrByWidth(desc, room - font.width("…")) + "…";
            g.drawString(font, desc, left, y + 11, 0xFFAAAAAA);
            ListTag cost = r.getList("cost", Tag.TAG_COMPOUND);
            int x = left;
            for (int c = 0; c < cost.size() && (state != 0 || r.getBoolean("renew")); c++) {
                CompoundTag ct = cost.getCompound(c);
                Item it = item(ct.getString("item"));
                int need = ct.getInt("n"), got = have(it);
                String txt = need + "";
                if (x + 18 + font.width(txt) > left + W - (data.getBoolean("founded") ? 150 : 88)) {
                    g.drawString(font, "…", x, y + 25, 0xFFAAAAAA);
                    break;
                }
                g.renderItem(new ItemStack(it), x, y + 20);
                g.drawString(font, txt, x + 17, y + 25, creative() || got >= need ? 0xFF7FDF7F : 0xFFFF6B6B);
                x += 22 + font.width(txt);
                if (mx >= x - 22 - font.width(txt) && mx < x - 4 && my >= y + 20 && my < y + 36)
                    g.renderTooltip(font, Component.translatable("screen.modernarms.fob.cost", new ItemStack(it).getHoverName(), got, need), mx, my);
            }
        }
        if (pages() > 1)
            g.drawCenteredString(font, (page + 1) + " / " + pages(), width / 2, top + perPage() * ROW + 10, 0xFFCCCCCC);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.fob.help"), width / 2,
                top + perPage() * ROW + (pages() > 1 ? 30 : 6), 0xFF999999);
        if (data.getBoolean("founded")) {
            g.drawString(font, Component.translatable("screen.modernarms.fob.guards", data.getInt("guards"), data.getInt("posts")),
                    left, guardsY() + 6, 0xFFE8C547);
            float days = data.getFloat("nextDays");
            Component next = !data.getBoolean("attacks") ? Component.translatable("screen.modernarms.fob.attacks.none")
                    : days < 0 ? Component.translatable("screen.modernarms.fob.attacks.soon")
                    : Component.translatable("screen.modernarms.fob.attacks.next", String.format(java.util.Locale.ROOT, "%.1f", days));
            g.drawString(font, next, left, guardsY() + 30, 0xFFE07B5F);
            Component fuel = !data.getBoolean("dieselOn") ? Component.translatable("screen.modernarms.fob.diesel.off")
                    : Component.translatable(data.getBoolean("refinery") ? "screen.modernarms.fob.diesel.refinery" : "screen.modernarms.fob.diesel",
                    data.getInt("diesel"), data.getInt("dieselCap"));
            int lowFuel = data.getInt("diesel") < 100 && data.getBoolean("dieselOn") ? 0xFFFF6B6B : 0xFFD9B44A;
            g.drawString(font, fuel, left, guardsY() + 74, lowFuel);
            Component ammo = !data.getBoolean("ammoOn") ? Component.translatable("screen.modernarms.fob.ammo.off")
                    : Component.translatable("screen.modernarms.fob.ammo", data.getInt("ammo"), data.getInt("ammoCap"), data.getInt("ammoCrates"))
                    .append(Component.translatable(data.getBoolean("factory")
                            ? "screen.modernarms.fob.factory." + FACTORY_STATES[Math.min(FACTORY_STATES.length - 1, data.getInt("factoryState"))]
                            : "screen.modernarms.fob.factory.none"));
            int lowAmmo = data.getInt("ammo") + data.getInt("ammoCrates") < 30 && data.getBoolean("ammoOn") ? 0xFFFF6B6B : 0xFFC9A86A;
            g.drawString(font, ammo, left, guardsY() + 86, lowAmmo);
            int line = guardsY() + 98;
            if (data.getInt("defAll") > 0) {
                int up = data.getInt("defUp"), all = data.getInt("defAll");
                g.drawString(font, Component.translatable("screen.modernarms.fob.defense", up, all), left, line, up < all ? 0xFFFF6B6B : 0xFF8FC97A);
                line += 12;
            }
            if (data.getInt("outposts") > 0) {
                int sec = data.getInt("outpostRun");
                g.drawString(font, Component.translatable("screen.modernarms.fob.outposts", data.getInt("outpostsWorking"), data.getInt("outposts"),
                        sec / 60, String.format("%02d", sec % 60)), left, line, 0xFF7FC8E8);
                line += 12;
            }
            if (data.getInt("damage") > 0)
                g.drawString(font, Component.translatable("screen.modernarms.fob.damage", data.getInt("damage"), data.getInt("engineers")),
                        left, line, 0xFFFF9F43);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
