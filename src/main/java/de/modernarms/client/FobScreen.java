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
 * The situation table, in tabs:
 * <ul>
 *     <li>Build: every building of the master plan with what it does, what it costs (what you carry or the depot
 *     holds in green, what is missing in red) and a button to build it - up at once.</li>
 *     <li>Situation: the plan of the base (built, buildable, planned; guards, defence posts, you) and how the base
 *     stands (diesel, ammunition, defences, outposts, damage).</li>
 *     <li>Guard: posting guards, attacks on and off and how strong, the alarm.</li>
 *     <li>Missions (its own screen, with the same tabs).</li>
 *     <li>Depot: what the depot's chests and barrels hold - building takes from there what you do not carry.</li>
 * </ul>
 */
public class FobScreen extends Screen {
    private static final int ROW = 40, W = 380;
    /** Below the list: the page line and the help line. */
    private static final int BELOW = 30 + 14;
    private static final String[] INTENSITY = {"light", "normal", "heavy", "extreme"};
    public static final String[] TABS = {"build", "situation", "guard", "missions", "depot"};
    /** The tab last open (kept while the game runs). */
    public static int lastTab;
    private final BlockPos table;
    private final CompoundTag data;
    private final List<CompoundTag> rows = new ArrayList<>();
    private final java.util.Map<Item, Integer> store = new java.util.HashMap<>();
    private int page;
    private int tab;

    public FobScreen(BlockPos table, CompoundTag data, int page) {
        super(Component.translatable("screen.modernarms.fob"));
        this.table = table;
        this.data = data;
        ListTag l = data.getList("b", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) rows.add(l.getCompound(i));
        ListTag st = data.getList("store", Tag.TAG_COMPOUND);
        for (int i = 0; i < st.size(); i++) store.merge(item(st.getCompound(i).getString("item")), st.getCompound(i).getInt("n"), Integer::sum);
        this.page = Math.max(0, page);
        this.tab = data.getBoolean("founded") ? Math.max(0, Math.min(TABS.length - 1, lastTab)) : 0;
        if (this.tab == 3) this.tab = 0;
    }

    /** The tab bar along the top of the table's screens; the missions tab opens the missions screen. */
    static void tabs(Screen s, java.util.function.Consumer<Button> add, BlockPos table, CompoundTag data, int current, int top) {
        if (!data.getBoolean("founded")) return;
        int w = 74, x0 = s.width / 2 - (TABS.length * (w + 2)) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int idx = i;
            String key = "screen.modernarms.fob.tab." + TABS[i];
            Component label = idx == 3 && data.getCompound("missions").contains("active")
                    ? Component.translatable(key).append(" ▶") : Component.translatable(key);
            Button b = Button.builder(label, btn -> {
                if (idx == 3) Minecraft.getInstance().setScreen(new MissionScreen(table, data));
                else {
                    lastTab = idx;
                    Minecraft.getInstance().setScreen(new FobScreen(table, data, 0));
                }
            }).bounds(x0 + i * (w + 2), top, w, 18).build();
            b.active = idx != current;
            add.accept(b);
        }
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

    /** Buildings on a page: up to seven, fewer in a small window so the lines below stay on the screen. */
    private int perPage() {
        return Math.max(2, Math.min(7, (height - 70 - BELOW) / ROW));
    }

    /** Where the tab's content starts (under the title, the subtitle and the tab bar). */
    private int top() {
        return Math.max(62, (height - (perPage() * ROW + BELOW)) / 2 + 24);
    }

    private int left() {
        return width / 2 - W / 2;
    }

    @Override
    protected void init() {
        page = Math.min(page, pages() - 1);
        tabs(this, this::addRenderableWidget, table, data, tab, top() - 24);
        if (tab == 0) initBuild();
        else if (tab == 2) initGuard();
    }

    private void initBuild() {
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
            b.active = (state == 1 || renew) && affordable(r, store) && !data.getBoolean("busy");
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

    private void initGuard() {
        int left = left();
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
        }
    }

    /** The row of the guard buttons, under the help line. */
    private static final String[] FACTORY_STATES = {"none", "running", "no_powder", "no_metal", "no_diesel", "full"};

    private int guardsY() {
        return top() + 6;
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

    /** What you carry and the depot holds of an item. */
    private int haveWithStore(Item item) {
        return have(item) + store.getOrDefault(item, 0);
    }

    public static boolean creative() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getAbilities().instabuild;
    }

    public static boolean affordable(CompoundTag r) {
        return affordable(r, java.util.Map.of());
    }

    public static boolean affordable(CompoundTag r, java.util.Map<Item, Integer> store) {
        if (creative()) return true;
        ListTag cost = r.getList("cost", Tag.TAG_COMPOUND);
        for (int i = 0; i < cost.size(); i++) {
            CompoundTag c = cost.getCompound(i);
            Item it = item(c.getString("item"));
            if (have(it) + store.getOrDefault(it, 0) < c.getInt("n")) return false;
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int top = top();
        g.drawCenteredString(font, Component.translatable("screen.modernarms.fob.title." + TABS[tab]), width / 2, top - 52, 0xFFE8C547);
        Component sub = !data.getBoolean("founded") ? Component.translatable("screen.modernarms.fob.none")
                : data.getBoolean("busy") ? Component.translatable("screen.modernarms.fob.busy")
                : Component.translatable("screen.modernarms.fob.state", data.getInt("baseY"));
        g.drawCenteredString(font, sub, width / 2, top - 39, 0xFF9FCF9F);
        switch (tab) {
            case 1 -> renderSituation(g, mx, my);
            case 2 -> renderGuard(g);
            case 4 -> renderDepot(g, mx, my);
            default -> renderBuild(g, mx, my);
        }
    }

    private void renderBuild(GuiGraphics g, int mx, int my) {
        int left = left(), top = top();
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
                int need = ct.getInt("n"), got = haveWithStore(it);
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
    }

    private void renderGuard(GuiGraphics g) {
        int left = left();
        if (!data.getBoolean("founded")) return;
        g.drawString(font, Component.translatable("screen.modernarms.fob.guards", data.getInt("guards"), data.getInt("posts")),
                left, guardsY() + 6, 0xFFE8C547);
        float days = data.getFloat("nextDays");
        Component next = !data.getBoolean("attacks") ? Component.translatable("screen.modernarms.fob.attacks.none")
                : days < 0 ? Component.translatable("screen.modernarms.fob.attacks.soon")
                : Component.translatable("screen.modernarms.fob.attacks.next", String.format(java.util.Locale.ROOT, "%.1f", days));
        g.drawString(font, next, left, guardsY() + 30, 0xFFE07B5F);
        g.drawString(font, Component.translatable(data.getBoolean("alarm") ? "screen.modernarms.fob.alarm.state_on" : "screen.modernarms.fob.alarm.state_off"),
                left, guardsY() + 54, data.getBoolean("alarm") ? 0xFFFF5555 : 0xFF8FC97A);
        int y = guardsY() + 84;
        for (String line : new String[]{"guard.help1", "guard.help2", "guard.help3"}) {
            g.drawString(font, Component.translatable("screen.modernarms.fob." + line), left, y, 0xFF9A9A9A);
            y += 12;
        }
        if (data.getInt("defAll") > 0) {
            int up = data.getInt("defUp"), all = data.getInt("defAll");
            g.drawString(font, Component.translatable("screen.modernarms.fob.defense", up, all), left, y + 6, up < all ? 0xFFFF6B6B : 0xFF8FC97A);
        }
    }

    /** The plan of the base on the left, how it stands on the right. */
    private void renderSituation(GuiGraphics g, int mx, int my) {
        int left = left(), top = top();
        if (!data.getBoolean("founded")) return;
        CompoundTag lay = data.getCompound("layout");
        int pw = 200, ph = Math.max(80, Math.min(170, height - top - 40));
        int pw2 = lay.getInt("w"), pd = lay.getInt("d");
        float sc = Math.min(pw / (float) Math.max(1, pw2), ph / (float) Math.max(1, pd));
        int ox = left, oy = top;
        int dw = Math.round(pw2 * sc), dh = Math.round(pd * sc);
        g.fill(ox - 2, oy - 2, ox + dw + 2, oy + dh + 2, 0xFF2A2E20);
        g.fill(ox, oy, ox + dw, oy + dh, 0xFF56633A);
        int cell = Math.max(1, lay.getInt("cell"));
        CompoundTag cells = lay.getCompound("cells");
        String hover = null;
        for (String id : cells.getAllKeys()) {
            int state = "found".equals(id) ? 0 : stateOf(id);
            int col = switch (state) {
                case 0 -> "found".equals(id) ? 0xFF8B8F7A : 0xFF6FBF5A;
                case 1 -> 0xFFD9B44A;
                default -> 0x55A0A0A0;
            };
            for (int c : cells.getIntArray(id)) {
                int cx = c / 1000, cz = c % 1000;
                int x0 = ox + Math.round(cx * cell * sc), z0 = oy + Math.round(cz * cell * sc);
                int x1 = ox + Math.round((cx + 1) * cell * sc), z1 = oy + Math.round((cz + 1) * cell * sc);
                g.fill(x0, z0, Math.max(x1, x0 + 1), Math.max(z1, z0 + 1), col);
                if (mx >= x0 && mx < x1 && my >= z0 && my < z1 && !"found".equals(id)) hover = id;
            }
        }
        // the main gate
        g.fill(ox + Math.round(93 * sc), oy - 3, ox + Math.round(98 * sc), oy, 0xFFE8C547);
        for (var t : lay.getList("posts", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            int x = ox + Math.round(c.getInt("x") * sc), z = oy + Math.round(c.getInt("z") * sc);
            g.fill(x - 2, z - 2, x + 2, z + 2, c.getBoolean("up") ? 0xFF2E7D32 : 0xFFD32F2F);
            g.fill(x - 1, z - 1, x + 1, z + 1, 0xFFFFFFFF);
        }
        for (var t : lay.getList("guards", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            int x = ox + Math.round(c.getFloat("x") * sc), z = oy + Math.round(c.getFloat("z") * sc);
            if (x >= ox && x < ox + dw && z >= oy && z < oy + dh) g.fill(x - 1, z - 1, x + 2, z + 2, 0xFF4F8DF5);
        }
        CompoundTag you = lay.getCompound("you");
        int yx = ox + Math.round(you.getFloat("x") * sc), yz = oy + Math.round(you.getFloat("z") * sc);
        if (yx >= ox && yx < ox + dw && yz >= oy && yz < oy + dh && (net.minecraft.Util.getMillis() / 400) % 2 == 0)
            g.fill(yx - 2, yz - 2, yx + 3, yz + 3, 0xFFFFFFFF);
        // legend
        int ly = oy + dh + 6;
        int lx = ox;
        for (Object[] e : new Object[][]{{0xFF6FBF5A, "legend.built"}, {0xFFD9B44A, "legend.buildable"}, {0x55A0A0A0, "legend.planned"},
                {0xFF4F8DF5, "legend.guard"}, {0xFF2E7D32, "legend.post"}, {0xFFFFFFFF, "legend.you"}}) {
            g.fill(lx, ly + 1, lx + 6, ly + 7, (Integer) e[0]);
            Component c = Component.translatable("screen.modernarms.fob." + e[1]);
            g.drawString(font, c, lx + 9, ly, 0xFFBBBBBB, false);
            lx += 14 + font.width(c);
            if (lx > ox + dw - 30) {
                lx = ox;
                ly += 10;
            }
        }
        if (hover != null)
            g.renderTooltip(font, Component.translatable("fob.modernarms.building." + nameOf(hover)), mx, my);
        // how the base stands
        int sx = left + dw + 12, line = top;
        int room = left + W - sx;
        {
            Component fuel = !data.getBoolean("dieselOn") ? Component.translatable("screen.modernarms.fob.diesel.off")
                    : Component.translatable(data.getBoolean("refinery") ? "screen.modernarms.fob.diesel.refinery" : "screen.modernarms.fob.diesel",
                    data.getInt("diesel"), data.getInt("dieselCap"));
            int lowFuel = data.getInt("diesel") < 100 && data.getBoolean("dieselOn") ? 0xFFFF6B6B : 0xFFD9B44A;
            line = wrapped(g, fuel, sx, line, room, lowFuel);
            Component ammo = !data.getBoolean("ammoOn") ? Component.translatable("screen.modernarms.fob.ammo.off")
                    : Component.translatable("screen.modernarms.fob.ammo", data.getInt("ammo"), data.getInt("ammoCap"), data.getInt("ammoCrates"))
                    .append(Component.translatable(data.getBoolean("factory")
                            ? "screen.modernarms.fob.factory." + FACTORY_STATES[Math.min(FACTORY_STATES.length - 1, data.getInt("factoryState"))]
                            : "screen.modernarms.fob.factory.none"));
            int lowAmmo = data.getInt("ammo") + data.getInt("ammoCrates") < 30 && data.getBoolean("ammoOn") ? 0xFFFF6B6B : 0xFFC9A86A;
            line = wrapped(g, ammo, sx, line + 4, room, lowAmmo);
            if (data.getInt("defAll") > 0) {
                int up = data.getInt("defUp"), all = data.getInt("defAll");
                line = wrapped(g, Component.translatable("screen.modernarms.fob.defense", up, all), sx, line + 4, room, up < all ? 0xFFFF6B6B : 0xFF8FC97A);
            }
            if (data.getInt("outposts") > 0) {
                int sec = data.getInt("outpostRun");
                line = wrapped(g, Component.translatable("screen.modernarms.fob.outposts", data.getInt("outpostsWorking"), data.getInt("outposts"),
                        sec / 60, String.format("%02d", sec % 60)), sx, line + 4, room, 0xFF7FC8E8);
            }
            line = wrapped(g, Component.translatable("screen.modernarms.fob.guards", data.getInt("guards"), data.getInt("posts")), sx, line + 4, room, 0xFFE8C547);
            if (data.getInt("damage") > 0)
                line = wrapped(g, Component.translatable("screen.modernarms.fob.damage", data.getInt("damage"), data.getInt("engineers")),
                        sx, line + 4, room, 0xFFFF9F43);
            if (data.getBoolean("alarm")) wrapped(g, Component.translatable("screen.modernarms.fob.alarm.state_on"), sx, line + 4, room, 0xFFFF5555);
        }
    }

    /** A line, broken to fit; returns where the next one goes. */
    private int wrapped(GuiGraphics g, Component c, int x, int y, int w, int col) {
        for (var l : font.split(c, w)) {
            g.drawString(font, l, x, y, col, false);
            y += 10;
        }
        return y;
    }

    private int stateOf(String id) {
        for (CompoundTag r : rows) if (r.getString("id").equals(id)) return r.getInt("state");
        return 3;
    }

    private String nameOf(String id) {
        for (CompoundTag r : rows) if (r.getString("id").equals(id)) return r.getString("name");
        return id;
    }

    /** What the depot holds, as a grid of items with counts. */
    private void renderDepot(GuiGraphics g, int mx, int my) {
        int left = left(), top = top();
        if (!data.getBoolean("depot")) {
            g.drawString(font, Component.translatable("screen.modernarms.fob.depot.none"), left, top + 4, 0xFFAAAAAA);
            return;
        }
        g.drawString(font, Component.translatable("screen.modernarms.fob.depot.help"), left, top, 0xFF9FCF9F);
        ListTag st = data.getList("store", Tag.TAG_COMPOUND);
        if (st.isEmpty()) g.drawString(font, Component.translatable("screen.modernarms.fob.depot.empty"), left, top + 18, 0xFFAAAAAA);
        int cols = W / 46, x0 = left, y0 = top + 16;
        for (int i = 0; i < st.size(); i++) {
            CompoundTag c = st.getCompound(i);
            int x = x0 + (i % cols) * 46, y = y0 + (i / cols) * 22;
            if (y > height - 30) break;
            g.fill(x - 1, y - 1, x + 44, y + 19, 0x60000000);
            ItemStack is = new ItemStack(item(c.getString("item")));
            g.renderItem(is, x + 1, y + 1);
            g.drawString(font, compact(c.getInt("n")), x + 19, y + 6, 0xFFFFFFFF);
            if (mx >= x && mx < x + 44 && my >= y && my < y + 18)
                g.renderTooltip(font, Component.translatable("screen.modernarms.fob.depot.item", is.getHoverName(), c.getInt("n")), mx, my);
        }
    }

    private static String compact(int n) {
        return n >= 10000 ? (n / 1000) + "k" : String.valueOf(n);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
