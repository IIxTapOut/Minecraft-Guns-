package de.modernarms.client;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.settings.Settings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Difficulty and game rules in one menu: the difficulty at the top (relaxed, normal, hard or own), below it a page
 * each for combat, enemies, base, resources, nations and the world with a slider or switch per setting. Values the
 * difficulty sets are gold; changing one of them by hand makes the difficulty "own". Opened from the pause menu, the
 * mods list or a key; in a world the values come from the server and only operators may save them.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public class SettingsScreen extends Screen {
    private static final int ROW = 22;
    private static final int FRAME = 0xFF3B4628, FRAME_D = 0xFF1C2214, PANEL = 0xF0161A12, GOLD = 0xFFE8B030, TEXT = 0xFFE4E2D4,
            DIM = 0xFF8A8C78;

    private final Screen parent;
    /** Whether the values live on a server (sent there) or here (main menu: put in directly). */
    private final boolean remote;
    private CompoundTag original, edits;
    private boolean editable, waiting;
    private Settings.Tab tab = Settings.Tab.COMBAT;
    private int scroll;
    /** The rows of the page in view: entry, its widget, its reset button. */
    private final List<Row> rows = new ArrayList<>();

    private record Row(Settings.Entry entry, AbstractWidget widget, Button reset) {}

    private SettingsScreen(Screen parent, CompoundTag values, boolean editable, boolean remote) {
        super(Component.translatable("screen.modernarms.settings"));
        this.parent = parent;
        this.remote = remote;
        this.original = values.copy();
        this.edits = values.copy();
        this.editable = editable;
    }

    /** The menu over the given screen: in a world it asks the server for the values first. */
    public static Screen open(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        boolean remote = mc.getConnection() != null && mc.level != null;
        SettingsScreen s = new SettingsScreen(parent, Settings.snapshot(), !remote, remote);
        if (remote) {
            s.waiting = true;
            PacketDistributor.sendToServer(new Settings.Request());
        }
        return s;
    }

    public static void view(Settings.View v) {
        if (Minecraft.getInstance().screen instanceof SettingsScreen s && s.remote) {
            s.original = v.values().copy();
            s.edits = v.values().copy();
            s.editable = v.editable();
            s.waiting = false;
            s.rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ layout

    private int pw() {
        return Math.min(460, width - 16);
    }

    private int ph() {
        return Math.min(330, height - 12);
    }

    private int px() {
        return (width - pw()) / 2;
    }

    private int py() {
        return (height - ph()) / 2;
    }

    private int listTop() {
        return py() + 66;
    }

    private int listBottom() {
        return py() + ph() - 42;
    }

    private int visibleRows() {
        return Math.max(1, (listBottom() - listTop()) / ROW);
    }

    private List<Settings.Entry> page() {
        List<Settings.Entry> out = new ArrayList<>();
        for (Settings.Entry e : Settings.ENTRIES) if (e.tab() == tab) out.add(e);
        return out;
    }

    @Override
    protected void init() {
        rows.clear();
        int x = px(), y = py(), w = pw();
        boolean live = editable && !waiting;

        // difficulty
        Config.Preset current = Settings.preset(edits);
        int pbw = Math.min(84, (w - 120) / 4);
        int pbx = x + w - 10 - 4 * (pbw + 3) + 3;
        for (Config.Preset p : new Config.Preset[]{Config.Preset.RELAXED, Config.Preset.NORMAL, Config.Preset.HARD, Config.Preset.CUSTOM}) {
            MutableComponent label = Component.translatable("screen.modernarms.settings.preset." + p.name().toLowerCase());
            if (p == current) label = Component.literal("▶ ").append(label).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            Button b = Button.builder(label, btn -> choosePreset(p)).bounds(pbx, y + 22, pbw, 18)
                    .tooltip(Tooltip.create(Component.translatable("screen.modernarms.settings.preset." + p.name().toLowerCase() + ".tip")))
                    .build();
            b.active = live;
            addRenderableWidget(b);
            pbx += pbw + 3;
        }

        // pages
        Settings.Tab[] tabs = Settings.Tab.values();
        int tw = (w - 20 - (tabs.length - 1) * 2) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            Settings.Tab t = tabs[i];
            MutableComponent label = Component.translatable("screen.modernarms.settings.tab." + t.name().toLowerCase());
            if (t == tab) label = label.withStyle(ChatFormatting.GOLD, ChatFormatting.UNDERLINE);
            addRenderableWidget(Button.builder(label, btn -> {
                tab = t;
                scroll = 0;
                rebuildWidgets();
            }).bounds(x + 10 + i * (tw + 2), y + 44, tw, 16).build());
        }

        // the settings of the page
        List<Settings.Entry> page = page();
        scroll = Mth.clamp(scroll, 0, Math.max(0, page.size() - visibleRows()));
        int ww = Math.min(130, w / 3);
        int wx = x + w - 16 - 22 - ww;
        for (int i = 0; i < page.size(); i++) {
            int slot = i - scroll;
            if (slot < 0 || slot >= visibleRows()) continue;
            Settings.Entry e = page.get(i);
            int ry = listTop() + slot * ROW + 2;
            AbstractWidget widget = widget(e, wx, ry, ww);
            widget.active = live;
            widget.setTooltip(Tooltip.create(tip(e)));
            addRenderableWidget(widget);
            Button reset = Button.builder(Component.empty(), b -> {
                set(e, e.value().getDefault());
                rebuildWidgets();
            }).bounds(wx + ww + 2, ry, 20, 18).tooltip(Tooltip.create(Component.translatable("screen.modernarms.settings.reset_one",
                    shown(e, e.value().getDefault())))).build();
            reset.active = live && !Objects.equals(value(e), e.value().getDefault());
            addRenderableWidget(reset);
            rows.add(new Row(e, widget, reset));
        }

        // bottom row
        int by = y + ph() - 26, bw = (w - 20 - 9) / 4;
        Button defaults = Button.builder(Component.translatable("screen.modernarms.settings.defaults"), b -> {
            for (Settings.Entry e : page()) set(e, e.value().getDefault());
            rebuildWidgets();
        }).bounds(x + 10, by, bw, 20).tooltip(Tooltip.create(Component.translatable("screen.modernarms.settings.defaults.tip"))).build();
        defaults.active = live;
        addRenderableWidget(defaults);
        addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.settings.more"),
                        b -> minecraft.setScreen(new net.neoforged.neoforge.client.gui.ConfigurationScreen(
                                net.neoforged.fml.ModList.get().getModContainerById(ModernArms.MODID).orElseThrow(), this)))
                .bounds(x + 13 + bw, by, bw, 20)
                .tooltip(Tooltip.create(Component.translatable("screen.modernarms.settings.more.tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x + 16 + 2 * bw, by, bw, 20).build());
        Button save = Button.builder(Component.translatable("screen.modernarms.settings.save"), b -> save())
                .bounds(x + 19 + 3 * bw, by, bw, 20).build();
        save.active = live && !edits.equals(original);
        addRenderableWidget(save);
    }

    /** A switch, a choice or a slider for the setting. */
    private AbstractWidget widget(Settings.Entry e, int x, int y, int w) {
        Object v = value(e);
        if (v instanceof Boolean b) {
            return Button.builder(Component.translatable(b ? "options.on" : "options.off").withStyle(b ? ChatFormatting.GREEN : ChatFormatting.RED),
                    btn -> {
                        set(e, !(Boolean) value(e));
                        rebuildWidgets();
                    }).bounds(x, y, w, 18).build();
        }
        if (v instanceof Enum<?> en) {
            return Button.builder(shown(e, v), btn -> {
                Object[] all = en.getDeclaringClass().getEnumConstants();
                set(e, all[(((Enum<?>) value(e)).ordinal() + 1) % all.length]);
                rebuildWidgets();
            }).bounds(x, y, w, 18).build();
        }
        return new Slider(e, x, y, w);
    }

    /** A slider over the setting's range, in sensible steps. */
    private class Slider extends AbstractSliderButton {
        private final Settings.Entry e;
        private final double min, max, step;

        Slider(Settings.Entry e, int x, int y, int w) {
            super(x, y, w, 18, Component.empty(), 0);
            this.e = e;
            ModConfigSpec.Range<?> r = e.value().getSpec().getRange();
            min = ((Number) r.getMin()).doubleValue();
            max = ((Number) r.getMax()).doubleValue();
            boolean whole = e.value().getDefault() instanceof Integer;
            double span = max - min;
            step = whole ? (span > 1000 ? 100 : 1) : span <= 1.01 ? 0.01 : 0.05;
            value = (((Number) value(e)).doubleValue() - min) / span;
            updateMessage();
        }

        private double current() {
            double v = min + value * (max - min);
            v = Math.round(v / step) * step;
            return Mth.clamp(v, min, max);
        }

        @Override
        protected void updateMessage() {
            setMessage(shown(e, e.value().getDefault() instanceof Integer ? (Object) (int) Math.round(current()) : (Object) current()));
        }

        @Override
        protected void applyValue() {
            double v = current();
            set(e, e.value().getDefault() instanceof Integer ? (Object) (int) Math.round(v) : (Object) (Math.round(v * 100) / 100.0));
            for (Row r : rows) if (r.entry() == e) r.reset().active = !Objects.equals(value(e), e.value().getDefault());
        }

        @Override
        public void onRelease(double mx, double my) {
            super.onRelease(mx, my);
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ values

    private Object value(Settings.Entry e) {
        return Settings.get(edits, e.value(), e.key());
    }

    private void set(Settings.Entry e, Object v) {
        if (Objects.equals(value(e), v)) return;
        Settings.put(edits, e.key(), v);
        if (e.preset()) {
            Config.Preset p = Settings.preset(edits);
            if (p != Config.Preset.CUSTOM && !Objects.equals(Config.presetValues(p).get(e.value()), v))
                edits.putString(Settings.PRESET, Config.Preset.CUSTOM.name());
        }
    }

    private void choosePreset(Config.Preset p) {
        edits.putString(Settings.PRESET, p.name());
        for (var v : Config.presetValues(p).entrySet())
            for (Settings.Entry e : Settings.ENTRIES) if (e.value() == v.getKey()) Settings.put(edits, e.key(), v.getValue());
        rebuildWidgets();
    }

    private void save() {
        if (remote) PacketDistributor.sendToServer(new Settings.Save(edits.copy()));
        else Settings.apply(edits);
        original = edits.copy();
        onClose();
    }

    private static Component label(Settings.Entry e) {
        return Component.translatable("modernarms.configuration." + e.key());
    }

    private static Component tip(Settings.Entry e) {
        String comment = e.value().getSpec().getComment();
        comment = comment == null ? "" : comment.replace("[preset] ", "").replace("\n", " ");
        MutableComponent c = Component.translatableWithFallback("modernarms.configuration." + e.key() + ".tooltip", comment).copy();
        if (e.preset()) c.append("\n").append(Component.translatable("screen.modernarms.settings.from_preset").withStyle(ChatFormatting.GOLD));
        return c;
    }

    /** How a value reads: on/off, the choice, a factor, a share in percent, days, minutes or blocks. */
    static Component shown(Settings.Entry e, Object v) {
        String key = e.key();
        if (v instanceof Boolean b) return Component.translatable(b ? "options.on" : "options.off");
        if (v instanceof Enum<?> en) return Component.translatable("modernarms.configuration." + key + "." + en.name().toLowerCase());
        if (v instanceof Double d) {
            if (key.equals("raidChance")) return Component.literal(number(d * 100, 0) + " %");
            return Component.literal("×" + number(d, 2));
        }
        int n = ((Number) v).intValue();
        if (key.endsWith("Days")) return Component.translatable("screen.modernarms.settings.days", n);
        if (key.endsWith("Minutes")) return Component.translatable("screen.modernarms.settings.minutes", n);
        if (key.equals("nationDistance")) return Component.translatable("screen.modernarms.settings.blocks", n);
        if (key.equals("nationAttackSize")) return Component.translatable("screen.modernarms.settings.men", n);
        if (n == 0 && key.equals("outposts")) return Component.translatable("options.off");
        return Component.literal(Integer.toString(n));
    }

    private static String number(double d, int places) {
        String s = String.format(java.util.Locale.ROOT, "%." + places + "f", d);
        String lang = Minecraft.getInstance().options.languageCode;
        return lang != null && lang.startsWith("de") ? s.replace('.', ',') : s;
    }

    // ------------------------------------------------------------------ drawing and input

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int x = px(), y = py(), w = pw();
        g.drawCenteredString(font, title.copy().withStyle(ChatFormatting.BOLD), width / 2, y + 7, GOLD);
        g.drawString(font, Component.translatable("screen.modernarms.settings.difficulty"), x + 12, y + 27, TEXT, false);

        List<Settings.Entry> page = page();
        for (Row r : rows) {
            int ry = r.widget().getY();
            boolean hover = my >= ry - 2 && my < ry + ROW - 2 && mx >= x + 6 && mx < x + w - 6;
            if (hover) g.fill(x + 6, ry - 2, x + w - 8, ry + ROW - 2, 0x30FFFFFF);
            int color = r.entry().preset() ? GOLD : TEXT;
            Component l = label(r.entry());
            boolean changed = !Objects.equals(value(r.entry()), Settings.get(original, r.entry().value(), r.entry().key()));
            if (changed) l = Component.literal("• ").append(l);
            g.drawString(font, font.substrByWidth(l, r.widget().getX() - x - 22).getString(), x + 14, ry + 5, color, false);
        }
        // the reset buttons' arrow, drawn larger than the font's own
        for (Row r : rows) {
            Button b = r.reset();
            g.pose().pushPose();
            g.pose().translate(b.getX() + b.getWidth() / 2f, b.getY() + b.getHeight() / 2f + 0.5f, 0);
            g.pose().scale(1.7f, 1.7f, 1f);
            g.drawCenteredString(font, "↺", 0, -4, b.active ? 0xFFFFFFFF : 0xFF707070);
            g.pose().popPose();
        }
                // scroll bar
        int vis = visibleRows();
        if (page.size() > vis) {
            int top = listTop(), h = vis * ROW;
            int bar = Math.max(12, h * vis / page.size());
            int by = top + (h - bar) * scroll / (page.size() - vis);
            g.fill(x + w - 12, top, x + w - 9, top + h, 0x40FFFFFF);
            g.fill(x + w - 12, by, x + w - 9, by + bar, 0xFFB0A880);
        }

        // what is going on
        Component status;
        int sc = DIM;
        if (waiting) status = Component.translatable("screen.modernarms.settings.loading");
        else if (!editable) {
            status = Component.translatable("screen.modernarms.settings.read_only");
            sc = 0xFFE05A4A;
        } else if (Settings.preset(edits) != Config.Preset.CUSTOM) status = Component.translatable("screen.modernarms.settings.hint_preset");
        else status = Component.translatable("screen.modernarms.settings.hint_custom");
        g.drawCenteredString(font, status, width / 2, y + ph() - 38, sc);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = px(), y = py(), w = pw(), h = ph();
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, FRAME_D);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, FRAME);
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x + 6, y + 18, x + w - 6, y + 19, 0x60E8B030);
        g.fill(x + 6, listTop() - 3, x + w - 6, listTop() - 2, 0x40FFFFFF);
        g.fill(x + 6, listBottom() + 1, x + w - 6, listBottom() + 2, 0x40FFFFFF);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int max = Math.max(0, page().size() - visibleRows());
        int to = Mth.clamp(scroll - (int) Math.signum(dy), 0, max);
        if (to != scroll && my >= listTop() && my < listBottom()) {
            scroll = to;
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    // ------------------------------------------------------------------ ways in

    @SubscribeEvent
    public static void pauseMenu(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof PauseScreen ps) || !ps.showsPauseMenu()) return;
        // under the menu's own buttons, as wide as the widest of them
        int bottom = 0, left = ps.width / 2 - 102, w = 204;
        for (var c : e.getListenersList()) {
            if (!(c instanceof Button wd) || !wd.visible || wd.getWidth() > 260) continue;
            if (wd.getY() + wd.getHeight() > bottom) bottom = wd.getY() + wd.getHeight();
            if (wd.getWidth() >= w) {
                w = wd.getWidth();
                left = wd.getX();
            }
        }
        int y = Math.min(bottom + 4, ps.height - 24);
        e.addListener(Button.builder(Component.translatable("screen.modernarms.settings.open").withStyle(ChatFormatting.GOLD),
                        b -> Minecraft.getInstance().setScreen(open(ps)))
                .bounds(left, y, w, 20).tooltip(Tooltip.create(Component.translatable("screen.modernarms.settings.open.tip"))).build());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        while (ModKeys.SETTINGS.consumeClick()) if (mc.screen == null) mc.setScreen(open(null));
    }
}
