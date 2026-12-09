package de.modernarms.client;

import de.modernarms.client.map.MapClient;
import de.modernarms.client.map.MilitaryMapScreen;
import de.modernarms.map.MapMarker;
import de.modernarms.silo.CruiseMissileEntity;
import de.modernarms.silo.SiloPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The fire control at the silo's launch console: the military map centred on the silo with its least and greatest
 * range drawn in, right-click to put the target, the course line to it; beside the map the state of the silo
 * (missile, door, sequence), distance and flight time, and the launch - made safe until it is armed, and armed only
 * for a few seconds.
 */
public class SiloScreen extends MilitaryMapScreen {
    private static final int PANEL = 168, RED = 0xFFD8322A, GREEN = 0xFF5BC46A, AMBER = 0xFFE8B030, TEXT = 0xFFE8E2C8, DIM = 0xFF9C9880;
    /** Ticks the launch stays armed after arming. */
    private static final int ARMED = 100;
    private final BlockPos console;
    private CompoundTag data;
    private Integer tx, tz;
    private int armed, poll;
    private Button arm, launch, abort, take;

    public SiloScreen(BlockPos console, CompoundTag data) {
        super(Component.translatable("screen.modernarms.silo"), data.getInt("sx"), data.getInt("sz"), 0);
        this.console = console;
        this.data = data;
    }

    /** Opens the fire control, or refreshes it in place (keeping the target and the view). */
    public static void open(BlockPos console, CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof SiloScreen s && s.console.equals(console)) {
            s.data = data;
            s.update();
            return;
        }
        mc.setScreen(new SiloScreen(console, data));
    }

    @Override
    protected boolean showsPlaces() {
        return false;
    }

    @Override
    protected int panel() {
        return PANEL;
    }

    @Override
    protected void init() {
        super.init();
        int px = width - PANEL - 2, w = PANEL - 8;
        int by = height - 30 - 4 * 22;
        take = addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.silo.take"), b -> takeMapTarget())
                .bounds(px, by, w, 20).build());
        arm = addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.silo.arm"), b -> {
            armed = ARMED;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, 0.6f));
            update();
        }).bounds(px, by + 22, w, 20).build());
        launch = addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.silo.launch").withStyle(net.minecraft.ChatFormatting.RED),
                b -> {
                    if (tx == null) return;
                    PacketDistributor.sendToServer(new SiloPayloads.Order(console, 1, tx, tz));
                    armed = 0;
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.STONE_BUTTON_CLICK_ON, 0.5f));
                    update();
                }).bounds(px, by + 44, w, 20).build());
        abort = addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.silo.abort"),
                b -> PacketDistributor.sendToServer(new SiloPayloads.Order(console, 2, 0, 0))).bounds(px, by + 66, w, 20).build());
        update();
    }

    private String phase() {
        return data.getString("phase");
    }

    private boolean idle() {
        return phase().isEmpty() || phase().equals("IDLE");
    }

    private double distance() {
        if (tx == null) return 0;
        return Math.hypot(tx + 0.5 - data.getInt("sx"), tz + 0.5 - data.getInt("sz"));
    }

    private boolean inRange() {
        double d = distance();
        return tx != null && d >= data.getInt("min") && d <= data.getInt("max");
    }

    private void update() {
        if (arm == null) return;
        boolean ready = data.getBoolean("found") && data.getBoolean("loaded") && idle() && inRange();
        take.active = idle();
        arm.active = ready && armed <= 0;
        launch.active = ready && armed > 0;
        launch.visible = true;
        abort.active = phase().equals("OPENING");
    }

    /** Puts the target (as a right-click on the map would). */
    public void aim(int x, int z) {
        tx = x;
        tz = z;
        update();
    }

    private void takeMapTarget() {
        for (MapMarker m : MapClient.markers()) {
            if (m.kind() != MapMarker.Kind.TARGET) continue;
            tx = m.x();
            tz = m.z();
            armed = 0;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.2f));
            update();
            return;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (armed > 0 && --armed == 0) update();
        if (++poll % 10 == 0) PacketDistributor.sendToServer(new SiloPayloads.Order(console, 0, 0, 0));
    }

    @Override
    protected double fromX() {
        return data.getInt("sx") + 0.5;
    }

    @Override
    protected double fromZ() {
        return data.getInt("sz") + 0.5;
    }

    @Override
    protected void rightClick(double mx, double my, int wx, int wz) {
        if (!idle()) return;
        tx = wx;
        tz = wz;
        armed = 0;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.2f));
        update();
    }

    @Override
    protected void drawOver(GuiGraphics g, int mx, int my) {
        double sxs = sx(fromX()), sys = sy(fromZ());
        // the least and the greatest range
        ring(g, sxs, sys, data.getInt("min") * scale(), 0xAAD8322A);
        ring(g, sxs, sys, data.getInt("max") * scale(), 0xCC2A4A8A);
        // the silo
        g.fill((int) sxs - 4, (int) sys - 4, (int) sxs + 5, (int) sys + 5, 0xFF1E1E18);
        g.fill((int) sxs - 3, (int) sys - 3, (int) sxs + 4, (int) sys + 4, 0xFF2E6BD8);
        Integer x = tx, z = tz;
        if (!idle()) {
            x = data.getInt("tx");
            z = data.getInt("tz");
        }
        if (x == null) return;
        double ex = sx(x + 0.5), ey = sy(z + 0.5);
        // the course, dashed, and the target cross
        double len = Math.hypot(ex - sxs, ey - sys);
        int c = inRange() || !idle() ? 0xFFB8202A : 0xFF6A6A6A;
        for (double t = 0; t < len; t += 6) {
            double a = t / Math.max(1, len), b = Math.min(1, (t + 3) / Math.max(1, len));
            int x0 = (int) Mth.lerp(a, sxs, ex), y0 = (int) Mth.lerp(a, sys, ey);
            int x1 = (int) Mth.lerp(b, sxs, ex), y1 = (int) Mth.lerp(b, sys, ey);
            g.fill(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1) + 1, Math.max(y0, y1) + 1, c);
        }
        int cx = (int) ex, cy = (int) ey;
        g.fill(cx - 10, cy, cx - 3, cy + 1, c);
        g.fill(cx + 4, cy, cx + 11, cy + 1, c);
        g.fill(cx, cy - 10, cx + 1, cy - 3, c);
        g.fill(cx, cy + 4, cx + 1, cy + 11, c);
        ring(g, cx + 0.5, cy + 0.5, 6, c);
    }

    /** A circle of dots. */
    private static void ring(GuiGraphics g, double x, double y, double r, int color) {
        if (r < 2) return;
        int n = (int) Mth.clamp(r * 1.2, 24, 720);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int px = (int) Math.round(x + Math.cos(a) * r), py = (int) Math.round(y + Math.sin(a) * r);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int px = width - PANEL - 2, y = 22;
        g.fill(px - 4, 18, width - 4, height - 30 - 4 * 22 - 6, 0xFF1A1E14);
        g.drawString(font, Component.translatable("screen.modernarms.silo.panel"), px, y, AMBER, false);
        y += 14;
        if (!data.getBoolean("found")) {
            g.drawWordWrap(font, Component.translatable("screen.modernarms.silo.nosilo"), px, y, PANEL - 10, RED);
            return;
        }
        boolean loaded = data.getBoolean("loaded");
        line(g, px, y, "screen.modernarms.silo.missile", Component.translatable(loaded ? "screen.modernarms.silo.missile.yes"
                : "screen.modernarms.silo.missile.no"), loaded ? GREEN : RED);
        y += 11;
        int door = data.getInt("door");
        line(g, px, y, "screen.modernarms.silo.door", Component.translatable("screen.modernarms.silo.door." + Math.max(0, door)),
                door == 2 ? AMBER : door == 1 ? AMBER : TEXT);
        y += 11;
        String ph = idle() ? "idle" : phase().toLowerCase(java.util.Locale.ROOT);
        line(g, px, y, "screen.modernarms.silo.state", Component.translatable("screen.modernarms.silo.phase." + ph),
                idle() ? (loaded ? GREEN : DIM) : RED);
        y += 16;
        if (tx == null && idle()) {
            g.drawWordWrap(font, Component.translatable("screen.modernarms.silo.pick"), px, y, PANEL - 10, DIM);
            y += 30;
        } else {
            int x = idle() ? tx : data.getInt("tx"), z = idle() ? tz : data.getInt("tz");
            double d = Math.hypot(x + 0.5 - fromX(), z + 0.5 - fromZ());
            line(g, px, y, "screen.modernarms.silo.target", Component.literal(x + " / " + z), TEXT);
            y += 11;
            boolean ok = d >= data.getInt("min") && d <= data.getInt("max");
            line(g, px, y, "screen.modernarms.silo.distance", Component.literal(Math.round(d) + " m"), ok ? TEXT : RED);
            y += 11;
            line(g, px, y, "screen.modernarms.silo.time", Component.literal("~" + Math.round(CruiseMissileEntity.flightTicks(d) / 20f) + " s"), TEXT);
            y += 11;
            if (!ok && idle()) {
                g.drawWordWrap(font, Component.translatable(d < data.getInt("min") ? "screen.modernarms.silo.close" : "screen.modernarms.silo.far"),
                        px, y, PANEL - 10, RED);
                y += 20;
            }
        }
        y += 6;
        g.drawString(font, Component.translatable("screen.modernarms.silo.range", data.getInt("min"), data.getInt("max")), px, y, DIM, false);
        y += 11;
        g.drawString(font, Component.translatable("screen.modernarms.silo.diesel", Math.round(data.getDouble("diesel"))), px, y, DIM, false);
        y += 11;
        if (armed > 0) {
            boolean blink = (armed / 5) % 2 == 0;
            g.drawString(font, Component.translatable("screen.modernarms.silo.armed", (armed + 19) / 20), px, y + 4, blink ? RED : AMBER, false);
        }
    }

    private void line(GuiGraphics g, int x, int y, String key, Component value, int color) {
        Component k = Component.translatable(key);
        g.drawString(font, k, x, y, DIM, false);
        g.drawString(font, value, x + font.width(k) + 4, y, color, false);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // the map key does not close the fire control
        if (ModKeys.MAP.matches(key, scan)) return true;
        return super.keyPressed(key, scan, mods);
    }
}
