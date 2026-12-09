package de.modernarms.client;

import de.modernarms.client.ui.Preview3D;
import de.modernarms.client.ui.ShowroomCamera;
import de.modernarms.client.vehicle.VehicleRenderer;
import de.modernarms.fob.VehicleWorkshop;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleItem;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The vehicle terminal. Tab "Bauen": every vehicle this place builds with its bill of materials, and the one under the
 * mouse turning in 3D beside the list with its numbers. Tab "Aufrüsten", the configurator: the camera flies out to
 * the vehicle on its bay and circles it; the kits are listed on the left, the one under the mouse shows on the vehicle
 * as a see-through ghost, and bars show what it changes (green better, red worse).
 */
public class WorkshopScreen extends Screen {
    private static final int ROW = 38, PER_PAGE = 5, W = 380;
    /** Configurator: rows of the kit list and their height, width of the panel. */
    private static final int UROW = 34;
    private final BlockPos pos;
    private final CompoundTag data;
    private final List<CompoundTag> build = new ArrayList<>(), veh = new ArrayList<>();
    private int tab, page, sel;
    /** The paint scheme picked for the selected vehicle (upgrade tab), -1 = the one it wears. */
    private int paintSel = -1;
    /** Build tab: the row shown in 3D (clicked), and how far the view was turned by dragging. */
    private int buildSel;
    private float spinYaw = 30f, spinPitch = 18f;
    private boolean draggingPreview, draggingWorld;
    /** Upgrade row under the mouse (index into the rows), -1 none. */
    private int hoverUpgrade = -1;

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
        if (mc.screen instanceof WorkshopScreen s) {
            WorkshopScreen n = new WorkshopScreen(pos, data, s.tab, s.page, s.sel);
            n.buildSel = s.buildSel;
            n.spinYaw = s.spinYaw;
            n.spinPitch = s.spinPitch;
            mc.setScreen(n);
        } else mc.setScreen(new WorkshopScreen(pos, data, 0, 0, 0));
    }

    /** Kit row tried on without the mouse (the scene shots), -1 none. */
    private static int forcedTry = -1;

    /** Shows this build row in 3D, or tries on this kit row in the configurator, as if pointed at (scene shots). */
    public static void point(int row) {
        if (Minecraft.getInstance().screen instanceof WorkshopScreen s) {
            if (s.tab == 0) s.buildSel = row;
            else forcedTry = row;
        }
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

    private int perPage() {
        if (tab == 0) return PER_PAGE;
        return Math.max(2, Math.min(5, (height - 150) / UROW));
    }

    private int pages() {
        return Math.max(1, (rows().size() + perPage() - 1) / perPage());
    }

    // ------------------------------------------------------------------ layout

    /** Build tab: width of the 3D panel beside the list (0 if the window is too narrow for it). */
    private int previewWidth() {
        int room = width - W - 28;
        return room < 150 ? 0 : Math.min(250, room);
    }

    private int top() {
        if (tab == 1) return 62;
        return Math.max(64, height / 2 - (PER_PAGE * ROW) / 2 + 10);
    }

    private int left() {
        if (tab == 1) return 10;
        int pw = previewWidth();
        return pw == 0 ? width / 2 - W / 2 : (width - W - pw - 12) / 2;
    }

    /** Width of the list: the full row in the build tab, the side panel in the configurator. */
    private int listW() {
        return tab == 1 ? Math.min(250, Math.max(200, width * 2 / 5)) : W;
    }

    private int tabsX() {
        return tab == 1 ? left() + listW() / 2 : width / 2;
    }

    // ------------------------------------------------------------------ vehicles

    private static VehicleType typeOf(String id) {
        for (VehicleType t : VehicleType.values()) if (t.id.equals(id)) return t;
        return null;
    }

    private static VehicleType typeOfItem(String itemId) {
        Item it = item(itemId);
        for (VehicleType t : VehicleType.values()) {
            var h = de.modernarms.registry.ModItems.VEHICLES.get(t);
            if (h != null && h.get() == it) return t;
        }
        return null;
    }

    /** The selected vehicle on its bay, if this client can see it. */
    private VehicleEntity selected() {
        if (veh.isEmpty() || Minecraft.getInstance().level == null) return null;
        return Minecraft.getInstance().level.getEntity(veh.get(sel).getInt("eid")) instanceof VehicleEntity v ? v : null;
    }

    /** Kits fitted to the selected vehicle, as the terminal reported them. */
    private int fittedMask() {
        int m = 0;
        for (CompoundTag r : rows()) if (r.getBoolean("has")) m |= VehicleUpgrade.values()[r.getInt("u")].bit();
        return m;
    }

    private void aimCamera() {
        VehicleEntity v = selected();
        if (tab != 1 || v == null) {
            ShowroomCamera.close();
            return;
        }
        double span = v.type.span;
        Vec3 at = v.position().add(0, v.type.height * 0.45, 0);
        ShowroomCamera.open(at, span * 1.05 + 5, span * 0.5 + 2, span * 2.5 + 12, v.getYRot() + 145f, 20f, -0.22f);
    }

    // ------------------------------------------------------------------ widgets

    @Override
    protected void init() {
        int left = left(), top = top(), lw = listW();
        Button tBuild = Button.builder(Component.translatable("screen.modernarms.workshop.tab_build"), b -> {
            tab = 0;
            page = 0;
            rebuildWidgets();
        }).bounds(tabsX() - 102, top - (tab == 1 ? 34 : 40), 100, 20).build();
        Button tUp = Button.builder(Component.translatable("screen.modernarms.workshop.tab_upgrade"), b -> {
            tab = 1;
            page = 0;
            rebuildWidgets();
        }).bounds(tabsX() + 2, top - (tab == 1 ? 34 : 40), 100, 20).build();
        tBuild.active = tab != 0;
        tUp.active = tab != 1;
        addRenderableWidget(tBuild);
        addRenderableWidget(tUp);
        aimCamera();
        if (tab == 1 && veh.size() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                sel = (sel + veh.size() - 1) % veh.size();
                page = 0;
                paintSel = -1;
                rebuildWidgets();
            }).bounds(left, top - 12, 14, 12).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                sel = (sel + 1) % veh.size();
                page = 0;
                paintSel = -1;
                rebuildWidgets();
            }).bounds(left + lw - 14, top - 12, 14, 12).build());
        }
        List<CompoundTag> rows = rows();
        int level = data.getInt("level");
        for (int k = 0; k < perPage(); k++) {
            int i = page * perPage() + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            Button b;
            if (tab == 0) {
                boolean locked = r.getInt("need") > level, big = !r.getBoolean("fits");
                int row = i;
                b = Button.builder(Component.translatable(locked ? "screen.modernarms.workshop.needs_hall2"
                                        : big ? "screen.modernarms.workshop.too_big"
                                        : r.getBoolean("crate") ? "screen.modernarms.workshop.crate" : "screen.modernarms.workshop.build"),
                                btn -> {
                                    buildSel = row;
                                    PacketDistributor.sendToServer(new VehicleWorkshop.Action(pos, 0, r.getString("type"), 0, 0));
                                })
                        .bounds(left + W - 84, top + k * ROW + 8, 80, 20).build();
                b.active = !locked && !big && affordable(r.getList("cost", Tag.TAG_COMPOUND));
            } else {
                boolean has = r.getBoolean("has");
                int eid = veh.get(sel).getInt("eid");
                b = Button.builder(Component.translatable(has ? "screen.modernarms.workshop.fitted" : "screen.modernarms.workshop.fit"),
                                btn -> PacketDistributor.sendToServer(new VehicleWorkshop.Action(pos, 1, "", eid, r.getInt("u"))))
                        .bounds(left + lw - 66, top + k * UROW + 7, 62, 20).build();
                b.active = !has && (have(item(r.getString("kit"))) > 0 || affordable(r.getList("cost", Tag.TAG_COMPOUND)));
            }
            addRenderableWidget(b);
        }
        if (tab == 1 && !veh.isEmpty() && veh.get(sel).getBoolean("paintable")) {
            // paint: pick a scheme, then paint it on (dye from the bag)
            CompoundTag v = veh.get(sel);
            int eid = v.getInt("eid"), wears = v.getInt("camo");
            de.modernarms.vehicle.Camo pick = de.modernarms.vehicle.Camo.of(paintSel < 0 ? wears : paintSel);
            int y = top + perPage() * UROW + (pages() > 1 ? 26 : 4);
            addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.workshop.paint_pick", Component.translatable(pick.key())), b -> {
                paintSel = pick.next().ordinal();
                rebuildWidgets();
            }).bounds(left, y, lw, 20).build());
            Button paint = Button.builder(pick.dye == null ? Component.translatable("screen.modernarms.workshop.paint_free")
                            : Component.translatable("screen.modernarms.workshop.paint", de.modernarms.vehicle.Camo.DYES,
                            Component.translatable(pick.dye.getDescriptionId())),
                    b -> PacketDistributor.sendToServer(new VehicleWorkshop.Action(pos, 2, "", eid, pick.ordinal())))
                    .bounds(left, y + 22, lw, 20).build();
            paint.active = pick.ordinal() != wears && (pick.dye == null || creative() || have(pick.dye) >= de.modernarms.vehicle.Camo.DYES);
            addRenderableWidget(paint);
        }
        if (pages() > 1) {
            int y = tab == 0 ? top + PER_PAGE * ROW + 4 : top + perPage() * UROW + 2;
            int cx = tab == 0 ? left + W / 2 : left + lw / 2;
            Button prev = Button.builder(Component.literal("<"), b -> {
                page--;
                rebuildWidgets();
            }).bounds(cx - 50, y, 20, 20).build();
            Button next = Button.builder(Component.literal(">"), b -> {
                page++;
                rebuildWidgets();
            }).bounds(cx + 30, y, 20, 20).build();
            prev.active = page > 0;
            next.active = page < pages() - 1;
            addRenderableWidget(prev);
            addRenderableWidget(next);
        }
    }

    @Override
    public void removed() {
        forcedTry = -1;
        ShowroomCamera.close();
        VehicleRenderer.ghostEntity = -1;
        VehicleRenderer.ghostUpgrade = null;
    }

    // ------------------------------------------------------------------ inventory helpers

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

    // ------------------------------------------------------------------ mouse

    private boolean overPreview(double mx, double my) {
        int pw = previewWidth();
        if (tab != 0 || pw == 0) return false;
        int x0 = left() + W + 12, y0 = top() - 2;
        return mx >= x0 && mx < x0 + pw && my >= y0 && my < y0 + PER_PAGE * ROW;
    }

    private boolean overPanel(double mx, double my) {
        return tab == 1 && mx < left() + listW() + 6;
    }

    /** Index of the row under the mouse in the build tab (outside its button), -1 none. */
    private int buildRowAt(double mx, double my) {
        if (tab != 0) return -1;
        int left = left(), top = top();
        if (mx < left - 4 || mx >= left + W - 88) return -1;
        int k = (int) Math.floor((my - top + 2) / ROW);
        if (my < top - 2 || k < 0 || k >= PER_PAGE) return -1;
        int i = page * PER_PAGE + k;
        return i < build.size() ? i : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int r = buildRowAt(mx, my);
        if (r >= 0) {
            buildSel = r;
            return true;
        }
        if (button == 0 && overPreview(mx, my)) {
            draggingPreview = true;
            return true;
        }
        if (button == 0 && tab == 1 && !overPanel(mx, my)) {
            draggingWorld = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        draggingPreview = draggingWorld = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingPreview) {
            spinYaw += (float) dx * 1.2f;
            spinPitch = Mth.clamp(spinPitch + (float) dy * 0.8f, -10f, 75f);
            return true;
        }
        if (draggingWorld) {
            ShowroomCamera.drag(dx, dy);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (tab == 1 && !overPanel(mx, my)) {
            ShowroomCamera.zoom(sy);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void tick() {
        if (!draggingPreview) spinYaw += 0.8f;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        if (tab == 1 && selected() != null) {
            // the configurator looks out at the vehicle: only the panel is shaded
            int lw = listW();
            g.fillGradient(0, 0, width, 40, 0xB0000000, 0x00000000);
            g.fill(0, 0, left() + lw + 6, height, 0xA0101418);
            g.fillGradient(0, height - 30, width, height, 0x00000000, 0xA0000000);
            return;
        }
        super.renderBackground(g, mx, my, pt);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        if (tab == 0) renderBuild(g, mx, my, pt);
        else renderUpgrade(g, mx, my, pt);
    }

    private void costLine(GuiGraphics g, ListTag cost, int x, int y, int right, int mx, int my, long tick) {
        for (int c = 0; c < cost.size(); c++) {
            CompoundTag ct = cost.getCompound(c);
            ListTag items = ct.getList("items", Tag.TAG_STRING);
            if (items.isEmpty()) continue;
            Item it = item(items.getString((int) (tick / 20 % items.size())));
            int need = ct.getInt("n"), got = have(items);
            String txt = need + "";
            if (x + 22 + font.width(txt) > right) {
                g.drawString(font, "…", x, y + 5, 0xFFAAAAAA);
                break;
            }
            g.renderItem(new ItemStack(it), x, y);
            g.drawString(font, txt, x + 17, y + 5, creative() || got >= need ? 0xFF7FDF7F : 0xFFFF6B6B);
            if (mx >= x && mx < x + 18 + font.width(txt) && my >= y && my < y + 16)
                g.renderTooltip(font, Component.translatable("screen.modernarms.fob.cost", new ItemStack(it).getHoverName(), got, need), mx, my);
            x += 22 + font.width(txt);
        }
    }

    private void renderBuild(GuiGraphics g, int mx, int my, float pt) {
        int left = left(), top = top();
        long tick = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
        g.drawCenteredString(font, title, width / 2, top - 62, 0xFFE8C547);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop." + data.getString("fac") + data.getInt("level")),
                width / 2, top - 52, 0xFF9FCF9F);
        int hover = buildRowAt(mx, my);
        int shown = hover >= 0 ? hover : Math.min(buildSel, build.size() - 1);
        for (int k = 0; k < PER_PAGE; k++) {
            int i = page * PER_PAGE + k;
            if (i >= build.size()) break;
            CompoundTag r = build.get(i);
            int y = top + k * ROW;
            boolean locked = r.getInt("need") > data.getInt("level") || !r.getBoolean("fits");
            g.fill(left - 4, y - 2, left + W, y + ROW - 4, i == shown ? 0x90304050 : 0x80000000);
            ItemStack icon = new ItemStack(item(r.getString("item")));
            g.renderItem(icon, left, y + 2);
            g.drawString(font, icon.getHoverName(), left + 20, y + 2, locked ? 0xFF888888 : 0xFFFFFFFF);
            costLine(g, r.getList("cost", Tag.TAG_COMPOUND), left + 20, y + 13, left + W - 90, mx, my, tick);
        }
        if (pages() > 1)
            g.drawCenteredString(font, (page + 1) + " / " + pages(), left + W / 2, top + PER_PAGE * ROW + 10, 0xFFCCCCCC);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop.help_build"),
                width / 2, top + PER_PAGE * ROW + (pages() > 1 ? 30 : 6), 0xFF999999);
        if (previewWidth() > 0 && shown >= 0) renderBuildPreview(g, build.get(shown), pt);
    }

    /** The 3D view beside the build list: the vehicle turning slowly, its numbers below. */
    private void renderBuildPreview(GuiGraphics g, CompoundTag r, float pt) {
        int pw = previewWidth(), x0 = left() + W + 12, y0 = top() - 2, h = PER_PAGE * ROW - 4;
        g.fill(x0, y0, x0 + pw, y0 + h, 0x90000000);
        g.renderOutline(x0, y0, pw, h, 0x60708090);
        VehicleType t = typeOf(r.getString("type"));
        if (t == null) return;
        VehicleEntity v = Preview3D.dummy(t);
        if (v == null) return;
        v.previewUpgrades(0);
        int viewH = h - 74;
        g.enableScissor(x0 + 1, y0 + 1, x0 + pw - 1, y0 + viewH);
        Preview3D.vehicle(g, v, x0 + pw / 2f, y0 + viewH / 2f + 4, pw * 0.78f, spinYaw + (draggingPreview ? 0 : pt * 0.8f), spinPitch);
        g.disableScissor();
        int ty = y0 + viewH + 4;
        g.drawCenteredString(font, new ItemStack(item(r.getString("item"))).getHoverName(), x0 + pw / 2, ty, 0xFFE8C547);
        ty += 12;
        for (Component line : numbers(v)) {
            g.drawString(font, line, x0 + 6, ty, 0xFFCFD8DC);
            ty += 10;
        }
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop.drag"), x0 + pw / 2, y0 + 3, 0xFF708090);
    }

    /** Hull and armour, top speed and tank, seats and guns of a vehicle as it is fitted. */
    private static List<Component> numbers(VehicleEntity v) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("screen.modernarms.workshop.n_hull", Math.round(v.maxHealth()),
                Component.translatable("armor_class.modernarms." + VehicleItem.armorClassName(v.armorClass()))));
        out.add(Component.translatable("screen.modernarms.workshop.n_speed", Math.round(v.maxSpeed() * 72), Math.round(v.fuelCapacity())));
        StringBuilder w = new StringBuilder();
        for (VehicleWeapon wp : v.type.weapons) {
            if (!w.isEmpty()) w.append(", ");
            w.append(Component.translatable("vehicle_weapon.modernarms." + wp.id).getString());
        }
        out.add(Component.translatable("screen.modernarms.workshop.n_seats", v.type.seats.size()));
        if (!w.isEmpty()) out.add(Component.translatable("screen.modernarms.workshop.n_guns", w.toString()));
        return out;
    }

    private void renderUpgrade(GuiGraphics g, int mx, int my, float pt) {
        int left = left(), top = top(), lw = listW();
        long tick = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
        g.drawCenteredString(font, title, left + lw / 2, 6, 0xFFE8C547);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop." + data.getString("fac") + data.getInt("level")),
                left + lw / 2, 16, 0xFF9FCF9F);
        if (veh.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop.empty"), width / 2, top + 20, 0xFFAAAAAA);
            return;
        }
        CompoundTag v = veh.get(sel);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop.spot" + v.getInt("kind"), v.getInt("bay"))
                .append("  ").append(new ItemStack(item(v.getString("item"))).getHoverName()), left + lw / 2, top - 10, 0xFFFFFFFF);
        List<CompoundTag> rows = rows();
        hoverUpgrade = -1;
        for (int k = 0; k < perPage(); k++) {
            int i = page * perPage() + k;
            if (i >= rows.size()) break;
            CompoundTag r = rows.get(i);
            int y = top + k * UROW;
            boolean done = r.getBoolean("has");
            boolean over = mx >= left - 2 && mx < left + lw && my >= y - 2 && my < y + UROW - 4;
            if (over) hoverUpgrade = i;
            g.fill(left - 2, y - 2, left + lw, y + UROW - 4, done ? 0x80203820 : over ? 0x90304858 : 0x80000000);
            ItemStack icon = new ItemStack(item(r.getString("kit")));
            g.renderItem(icon, left, y + 1);
            String name = font.plainSubstrByWidth(icon.getHoverName().getString(), lw - 92);
            g.drawString(font, name, left + 19, y + 1, 0xFFFFFFFF);
            if (done) {
                g.drawString(font, Component.translatable("screen.modernarms.workshop.fitted"), left + 19, y + 13, 0xFF7FDF7F);
            } else if (have(icon.getItem()) > 0) {
                g.drawString(font, Component.translatable("screen.modernarms.workshop.kit_short"), left + 19, y + 13, 0xFF7FDF7F);
            } else {
                costLine(g, r.getList("cost", Tag.TAG_COMPOUND), left + 19, y + 10, left + lw - 70, mx, my, tick);
            }
        }
        if (pages() > 1)
            g.drawCenteredString(font, (page + 1) + " / " + pages(), left + lw / 2, top + perPage() * UROW + 8, 0xFFCCCCCC);
        if (hoverUpgrade < 0 && forcedTry >= 0 && forcedTry < rows.size()) hoverUpgrade = forcedTry;

        VehicleUpgrade try_ = hoverUpgrade >= 0 ? VehicleUpgrade.values()[rows.get(hoverUpgrade).getInt("u")] : null;
        VehicleEntity live = selected();
        VehicleType type = typeOfItem(v.getString("item"));
        VehicleEntity view = type == null ? null : Preview3D.dummy(type);
        int mask = fittedMask();
        if (live == null && view != null) {
            // the vehicle is out of sight of this client: show it turning in the free part of the screen instead
            view.previewUpgrades(mask);
            int fx = left + lw + 6, fw = width - fx;
            Preview3D.vehicle(g, view, fx + fw / 2f, height * 0.42f, Math.min(fw * 0.7f, height * 0.6f), spinYaw + pt * 0.8f, 20f);
        }
        boolean ghost = try_ != null && (mask & try_.bit()) == 0;
        VehicleRenderer.ghostEntity = !ghost ? -1 : live != null ? live.getId() : view != null ? view.getId() : -1;
        VehicleRenderer.ghostUpgrade = try_;
        if (view != null) renderBars(g, view, mask, try_);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.workshop.help_config"), (left + lw + 6 + width) / 2, height - 12, 0xFFB0BEC5);
    }

    /** Before / after bars for what a kit changes, and what it does in words. */
    private void renderBars(GuiGraphics g, VehicleEntity view, int mask, VehicleUpgrade try_) {
        boolean trying = try_ != null && (mask & try_.bit()) == 0;
        view.previewUpgrades(mask);
        float[] now = {view.maxHealth(), view.armorClass(), 1f - view.explosionFactor(), (float) view.maxSpeed() * 72f, view.fuelCapacity()};
        float[] then = now.clone();
        if (trying) {
            view.previewUpgrades(mask | try_.bit());
            then = new float[]{view.maxHealth(), view.armorClass(), 1f - view.explosionFactor(), (float) view.maxSpeed() * 72f, view.fuelCapacity()};
            view.previewUpgrades(mask);
        }
        String[] keys = {"hull", "armor", "blast", "speed", "fuel"};
        float[] scale = {Math.max(now[0], then[0]) * 1.25f, 1.2f, 1f, Math.max(now[3], then[3]) * 1.25f, Math.max(now[4], then[4]) * 1.25f};
        int bw = Math.min(200, width - listW() - 40), x0 = width - bw - 12, rowH = 14;
        int lines = trying ? 3 : 0;
        int y0 = 30;
        g.fill(x0 - 6, y0 - 18, x0 + bw + 6, y0 + keys.length * rowH + lines * 10 + 6, 0xA0101418);
        g.drawString(font, Component.translatable(trying ? "screen.modernarms.workshop.with" : "screen.modernarms.workshop.now",
                trying ? Component.translatable(try_.item().getDescriptionId()) : Component.empty()), x0, y0 - 13, 0xFFE8C547);
        for (int i = 0; i < keys.length; i++) {
            int y = y0 + i * rowH;
            g.drawString(font, Component.translatable("screen.modernarms.workshop.bar_" + keys[i]), x0, y, 0xFFB0BEC5);
            int bx = x0 + 70, bl = bw - 70 - 42;
            g.fill(bx, y + 1, bx + bl, y + 8, 0xFF263238);
            int a = Math.round(bl * Mth.clamp(now[i] / scale[i], 0f, 1f)), b = Math.round(bl * Mth.clamp(then[i] / scale[i], 0f, 1f));
            g.fill(bx, y + 1, bx + Math.min(a, b), y + 8, 0xFF90A4AE);
            if (b > a) g.fill(bx + a, y + 1, bx + b, y + 8, 0xFF66BB6A);
            if (b < a) g.fill(bx + b, y + 1, bx + a, y + 8, 0xFFE53935);
            String val = value(keys[i], then[i]);
            int col = then[i] > now[i] + 1e-3f ? 0xFF7FDF7F : then[i] < now[i] - 1e-3f ? 0xFFFF6B6B : 0xFFCFD8DC;
            g.drawString(font, val, x0 + bw - font.width(val), y, col);
        }
        if (trying) {
            int y = y0 + keys.length * rowH + 2;
            List<FormattedCharSequence> desc = font.split(Component.translatable("tooltip.modernarms.upgrade." + try_.itemId), bw);
            for (int i = 0; i < Math.min(3, desc.size()); i++) g.drawString(font, desc.get(i), x0, y + i * 10, 0xFF9CCC65);
        }
    }

    private static String value(String key, float v) {
        return switch (key) {
            case "armor" -> Component.translatable("screen.modernarms.workshop.armor_" + VehicleItem.armorClassName(v)).getString();
            case "blast" -> Math.round(v * 100) + " %";
            case "speed" -> Math.round(v) + " km/h";
            case "fuel" -> Math.round(v) + " l";
            default -> String.format(Locale.ROOT, "%d", Math.round(v));
        };
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
