package de.modernarms.client;

import de.modernarms.fob.VehicleWorkshop;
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
 * The vehicle terminal of the motor pool. Tab "Bauen": every ground vehicle with its bill of materials, built straight
 * into a free bay. Tab "Aufrüsten": the vehicles standing in the bays and the upgrade kits that fit them.
 */
public class WorkshopScreen extends Screen {
    private static final int ROW = 38, PER_PAGE = 5, W = 380;
    private final BlockPos pos;
    private final CompoundTag data;
    private final List<CompoundTag> build = new ArrayList<>(), veh = new ArrayList<>();
    private int tab, page, sel;
    /** The paint scheme picked for the selected vehicle (upgrade tab), -1 = the one it wears. */
    private int paintSel = -1;

    public WorkshopScreen(BlockPos pos, CompoundTag data, int tab, int page, int sel) {
        super(Component.translatable("screen.modernarms.workshop"));
        this.pos = pos;
        this.data = data;
        ListTag l = data.getList("build", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) build.add(l.getCompound(i));
        l = data.getList("veh", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) veh.add(l.getCompound(i));
        this.tab = tab;
        this.sel = Math.max(0, Math.min(sel, veh.size() - 1));
        this.page = Math.max(0, Math.min(page, pages() - 1));
    }

    public static void open(BlockPos pos, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof WorkshopScreen s) mc.setScreen(new WorkshopScreen(pos, data, s.tab, s.page, s.sel));
        else mc.setScreen(new WorkshopScreen(pos, data, 0, 0, 0));
    }

    /** Switches the open terminal to a tab (0 build, 1 upgrade). */
    public static void showTab(int tab) {
        if (Minecraft.getInstance().screen instanceof WorkshopScreen s) {
            s.tab = tab;
            s.page = 0;
            s.rebuildWidgets();
        }
    }

    private List<CompoundTag> rows() {
        if (tab == 0) return build;
        if (veh.isEmpty()) return List.of();
        ListTag l = veh.get(sel).getList("upg", Tag.TAG_COMPOUND);
        List<CompoundTag> out = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) out.add(l.getCompound(i));
        return out;
    }

    private int pages() {
        return Math.max(1, (rows().size() + PER_PAGE - 1) / PER_PAGE);
    }

    private int top() {
        return Math.max(64, height / 2 - (PER_PAGE * ROW) / 2 + 10);
    }

    private int left() {
        return width / 2 - W / 2;
    }

    @Override
    protected void init() {
        int left = left(), top = top();
        Button tBuild = Button.builder(Component.translatable("screen.modernarms.workshop.tab_build"), b -> {
            tab = 0;
            page = 0;
            rebuildWidgets();
        }).bounds(width / 2 - 102, top - 40, 100, 20).build();
        Button tUp = Button.builder(Component.translatable("screen.modernarms.workshop.tab_upgrade"), b -> {
            tab = 1;
            page = 0;
            rebuildWidgets();
        }).bounds(width / 2 + 2, top - 40, 100, 20).build();
        tBuild.active = tab != 0;
        tUp.active = tab != 1;
        addRenderableWidget(tBuild);
        addRenderableWidget(tUp);
        if (tab == 1 && veh.size() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                sel = (sel + veh.size() - 1) % veh.size();
                page = 0;
                paintSel = -1;
                rebuildWidgets();
            }).bounds(left, top - 16, 14, 12).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                sel = (sel + 1) % veh.size();
                page = 0;
                paintSel = -1;
                rebuildWidgets();
            }).bounds(left + W - 18, top - 16, 14, 12).build());
        }
        List<CompoundTag> rows = rows();
        int level = data.getInt("level");
        for (int k = 0; k < PER_PAGE; k++) {
            int i = page * PER_PAGE + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            Button b;
            if (tab == 0) {
                boolean locked = r.getInt("need") > level, big = !r.getBoolean("fits");
                b = Button.builder(Component.translatable(locked ? "screen.modernarms.workshop.needs_hall2"
                                        : big ? "screen.modernarms.workshop.too_big"
                                        : r.getBoolean("crate") ? "screen.modernarms.workshop.crate" : "screen.modernarms.workshop.build"),
                                btn -> PacketDistributor.sendToServer(new VehicleWorkshop.Action(pos, 0, r.getString("type"), 0, 0)))
                        .bounds(left + W - 84, top + k * ROW + 8, 80, 20).build();
                b.active = !locked && !big && affordable(r.getList("cost", Tag.TAG_COMPOUND));
            } else {
                boolean has = r.getBoolean("has");
                int eid = veh.get(sel).getInt("eid");
                b = Button.builder(Component.translatable(has ? "screen.modernarms.workshop.fitted" : "screen.modernarms.workshop.fit"),
                                btn -> PacketDistributor.sendToServer(new VehicleWorkshop.Action(pos, 1, "", eid, r.getInt("u"))))
                        .bounds(left + W - 84, top + k * ROW + 8, 80, 20).build();
                b.active = !has && (have(item(r.getString("kit"))) > 0 || affordable(r.getList("cost", Tag.TAG_COMPOUND)));
            }
            addRenderableWidget(b);
        }
        if (tab == 1 && !veh.isEmpty() && veh.get(sel).getBoolean("paintable")) {
            // paint: pick a scheme, then paint it on (dye from the bag)
            CompoundTag v = veh.get(sel);
            int eid = v.getInt("eid"), wears = v.getInt("camo");
            de.modernarms.vehicle.Camo pick = de.modernarms.vehicle.Camo.of(paintSel < 0 ? wears : paintSel);
            int y = top + PER_PAGE * ROW + (pages() > 1 ? 44 : 20);
            addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.workshop.paint_pick", Component.translatable(pick.key())), b -> {
                paintSel = pick.next().ordinal();
                rebuildWidgets();
            }).bounds(left + 4, y, 200, 20).build());
            Button paint = Button.builder(pick.dye == null ? Component.translatable("screen.modernarms.workshop.paint_free")
                            : Component.translatable("screen.modernarms.workshop.paint", de.modernarms.vehicle.Camo.DYES,
                            Component.translatable(pick.dye.getDescriptionId())),
                    b -> PacketDistributor.sendToServer(new VehicleWorkshop.Action(pos, 2, "", eid, pick.ordinal())))
                    .bounds(left + 208, y, W - 212, 20).build();
            paint.active = pick.ordinal() != wears && (pick.dye == null || creative() || have(pick.dye) >= de.modernarms.vehicle.Camo.DYES);
            addRenderableWidget(paint);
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

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static boolean creative() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getAbilities().instabuild;
    }

    private static int have(Item item) {
        var p = Minecraft.getInstance().player;
        int n = 0;
        if (p != null) for (ItemStack st : p.getInventory().items) if (st.is(item)) n += st.getCount();
        return n;
    }

    /** How many of any of the listed items the player carries. */
    private static int have(ListTag items) {
        var p = Minecraft.getInstance().player;
        int n = 0;
        if (p == null) return 0;
        for (ItemStack st : p.getInventory().items) {
            if (st.isEmpty()) continue;
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            for (int i = 0; i < items.size(); i++) if (items.getString(i).equals(id)) n += st.getCount();
        }
        return n;
    }

    private static boolean affordable(ListTag cost) {
        if (creative()) return true;
        if (cost.isEmpty()) return false;
        for (int i = 0; i < cost.size(); i++) {
            CompoundTag c = cost.getCompound(i);
            if (have(c.getList("items", Tag.TAG_STRING)) < c.getInt("n")) return false;
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int left = left(), top = top();
        long tick = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
        g.drawCenteredString(font, title, width / 2, top - 62, 0xFFE8C547);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop." + data.getString("fac") + data.getInt("level")),
                width / 2, top - 52, 0xFF9FCF9F);
        if (tab == 1) {
            if (veh.isEmpty()) {
                g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop.empty"), width / 2, top + 20, 0xFFAAAAAA);
            } else {
                CompoundTag v = veh.get(sel);
                Component name = Component.translatable("screen.modernarms.workshop.vehicle",
                        Component.translatable("screen.modernarms.workshop.spot" + v.getInt("kind"), v.getInt("bay")),
                        new ItemStack(item(v.getString("item"))).getHoverName(), sel + 1, veh.size());
                g.drawCenteredString(font, name, width / 2, top - 14, 0xFFFFFFFF);
            }
        }
        List<CompoundTag> rows = rows();
        for (int k = 0; k < PER_PAGE; k++) {
            int i = page * PER_PAGE + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            int y = top + k * ROW;
            boolean done = tab == 1 && r.getBoolean("has");
            boolean locked = tab == 0 && (r.getInt("need") > data.getInt("level") || !r.getBoolean("fits"));
            g.fill(left - 4, y - 2, left + W, y + ROW - 4, done ? 0x80203820 : 0x80000000);
            ItemStack icon = new ItemStack(item(r.getString(tab == 0 ? "item" : "kit")));
            g.renderItem(icon, left, y + 2);
            g.drawString(font, icon.getHoverName(), left + 20, y + 2, locked ? 0xFF888888 : 0xFFFFFFFF);
            if (tab == 1 && !done && have(icon.getItem()) > 0) {
                g.drawString(font, Component.translatable("screen.modernarms.workshop.kit_in_bag"), left + 20, y + 12, 0xFF7FDF7F);
                continue;
            }
            if (done) continue;
            ListTag cost = r.getList("cost", Tag.TAG_COMPOUND);
            int x = left + 20;
            for (int c = 0; c < cost.size(); c++) {
                CompoundTag ct = cost.getCompound(c);
                ListTag items = ct.getList("items", Tag.TAG_STRING);
                if (items.isEmpty()) continue;
                Item it = item(items.getString((int) (tick / 20 % items.size())));
                int need = ct.getInt("n"), got = have(items);
                String txt = need + "";
                if (x + 22 + font.width(txt) > left + W - 90) break;
                g.renderItem(new ItemStack(it), x, y + 13);
                g.drawString(font, txt, x + 17, y + 18, creative() || got >= need ? 0xFF7FDF7F : 0xFFFF6B6B);
                if (mx >= x && mx < x + 18 + font.width(txt) && my >= y + 13 && my < y + 29)
                    g.renderTooltip(font, Component.translatable("screen.modernarms.fob.cost", new ItemStack(it).getHoverName(), got, need), mx, my);
                x += 22 + font.width(txt);
            }
        }
        if (pages() > 1)
            g.drawCenteredString(font, (page + 1) + " / " + pages(), width / 2, top + PER_PAGE * ROW + 10, 0xFFCCCCCC);
        g.drawCenteredString(font, Component.translatable(tab == 0 ? "screen.modernarms.workshop.help_build" : "screen.modernarms.workshop.help_upgrade"),
                width / 2, top + PER_PAGE * ROW + (pages() > 1 ? 30 : 6), 0xFF999999);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
