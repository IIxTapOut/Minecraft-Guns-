package de.modernarms.client.map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import de.modernarms.client.ModKeys;
import de.modernarms.client.vehicle.DroneClient;
import de.modernarms.map.MapMarker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The military map: surveyed land (see {@link MapTiles}) under a coordinate grid, the player and what the server
 * reports (see {@link de.modernarms.map.MapIntel}). Drag to pan, wheel to zoom, right-click to set or clear the
 * target point, space to centre on yourself.
 */
public class MilitaryMapScreen extends Screen {
    private static final float[] ZOOMS = {0.125f, 0.25f, 0.5f, 1f, 2f, 4f, 8f};
    private static final int[] GRIDS = {50, 100, 250, 500, 1000};
    private static final int FRAME = 0xFF262B1E, PAPER = 0xFFB4AE8E, PAPER_LINE = 0x22302A18, GRID = 0x553A3422;
    private static final int FRIEND = 0xFF2E6BD8, FOE = 0xFFD8322A, INK = 0xFF1E1E18;

    protected double cx, cz;
    protected int zoom = 3;
    private boolean dragged;
    protected int x0, y0, x1, y1;

    public MilitaryMapScreen() {
        super(Component.translatable("screen.modernarms.military_map"));
        Minecraft mc = Minecraft.getInstance();
        var at = DroneClient.active() && DroneClient.drone() != null ? DroneClient.drone() : mc.player;
        cx = at.getX();
        cz = at.getZ();
    }

    /** A map with another title, centred elsewhere (the silo's fire control). */
    protected MilitaryMapScreen(Component title, double cx, double cz, int zoom) {
        super(title);
        this.cx = cx;
        this.cz = cz;
        this.zoom = zoom;
    }

    @Override
    protected void init() {
        x0 = 8;
        y0 = 20;
        x1 = width - 8 - panel();
        y1 = height - 30;
    }

    /** Width of a panel to the right of the map (none here). */
    protected int panel() {
        return 0;
    }

    /** Drawn over the map, under the markers (inside the map's frame). */
    protected void drawOver(GuiGraphics g, int mx, int my) {}

    /** The point distances and bearings are measured from (you). */
    protected double fromX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? cx : mc.player.getX();
    }

    protected double fromZ() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? cz : mc.player.getZ();
    }

    /** A right-click on the map at x/z: sets or clears the map's target point. */
    protected void rightClick(double mx, double my, int wx, int wz) {
        MapMarker old = null;
        for (MapMarker m : MapClient.markers()) if (m.kind() == MapMarker.Kind.TARGET) old = m;
        boolean clear = old != null && Math.abs(sx(old.x() + 0.5) - mx) < 8 && Math.abs(sy(old.z() + 0.5) - my) < 8;
        MapClient.request(clear ? 2 : 1, wx, wz);
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, clear ? 0.8f : 1.2f));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    protected float scale() {
        return ZOOMS[zoom];
    }

    protected double sx(double wx) {
        return (x0 + x1) / 2.0 + (wx - cx) * scale();
    }

    protected double sy(double wz) {
        return (y0 + y1) / 2.0 + (wz - cz) * scale();
    }

    protected double wx(double sx) {
        return cx + (sx - (x0 + x1) / 2.0) / scale();
    }

    protected double wz(double sy) {
        return cz + (sy - (y0 + y1) / 2.0) / scale();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, FRAME);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF0E100A);
        g.fill(x0, y0, x1, y1, PAPER);
        g.enableScissor(x0, y0, x1, y1);
        // surveyed land
        float s = scale();
        int rx0 = Math.floorDiv((int) Math.floor(wx(x0)), MapTiles.REGION), rx1 = Math.floorDiv((int) Math.floor(wx(x1)), MapTiles.REGION);
        int rz0 = Math.floorDiv((int) Math.floor(wz(y0)), MapTiles.REGION), rz1 = Math.floorDiv((int) Math.floor(wz(y1)), MapTiles.REGION);
        RenderSystem.enableBlend();
        for (int rx = rx0; rx <= rx1; rx++) {
            for (int rz = rz0; rz <= rz1; rz++) {
                MapTiles.Region r = MapTiles.region(rx, rz, false);
                if (r == null) continue;
                ResourceLocation tex = r.texture();
                var pose = g.pose();
                pose.pushPose();
                pose.translate(sx(rx * MapTiles.REGION), sy(rz * MapTiles.REGION), 0);
                pose.scale(s, s, 1);
                g.blit(tex, 0, 0, 0, 0, MapTiles.REGION, MapTiles.REGION, MapTiles.REGION, MapTiles.REGION);
                pose.popPose();
            }
        }
        // grid: about 60 px between lines
        int grid = GRIDS[GRIDS.length - 1];
        for (int gs : GRIDS) if (gs * s >= 56) { grid = gs; break; }
        long gx0 = Math.floorDiv((long) Math.floor(wx(x0)), grid), gx1 = Math.floorDiv((long) Math.floor(wx(x1)), grid) + 1;
        long gz0 = Math.floorDiv((long) Math.floor(wz(y0)), grid), gz1 = Math.floorDiv((long) Math.floor(wz(y1)), grid) + 1;
        for (long i = gx0; i <= gx1; i++) {
            int x = (int) Math.round(sx(i * grid));
            g.fill(x, y0, x + 1, y1, i == 0 ? 0x99402818 : GRID);
            g.drawString(font, Long.toString(i * grid), x + 2, y0 + 2, 0xFF3A3422, false);
        }
        for (long i = gz0; i <= gz1; i++) {
            int y = (int) Math.round(sy(i * grid));
            g.fill(x0, y, x1, y + 1, i == 0 ? 0x99402818 : GRID);
            g.drawString(font, Long.toString(i * grid), x0 + 2, y + 2, 0xFF3A3422, false);
        }
        drawOver(g, mx, my);
        // markers, then the player on top
        MapMarker hover = null;
        double best = 7 * 7;
        for (MapMarker m : MapClient.markers()) {
            int x = (int) Math.round(sx(m.x() + 0.5)), y = (int) Math.round(sy(m.z() + 0.5));
            drawMarker(g, m, x, y);
            double d = (x - mx) * (x - mx) + (y - my) * (y - my);
            if (d < best) {
                best = d;
                hover = m;
            }
        }
        int px = (int) Math.round(sx(mc.player.getX())), py = (int) Math.round(sy(mc.player.getZ()));
        drawArrow(g, px, py, mc.player.getYRot(), 0xFFFFFFFF);
        g.disableScissor();

        // title, scale bar, compass
        g.drawString(font, title, x0, 6, 0xFFE8E2C8, false);
        int barBlocks = grid, barPx = Math.round(grid * s);
        int bx = x1 - barPx - 4, by = 9;
        g.fill(bx, by, bx + barPx, by + 2, 0xFFE8E2C8);
        g.fill(bx, by - 3, bx + 1, by + 2, 0xFFE8E2C8);
        g.fill(bx + barPx - 1, by - 3, bx + barPx, by + 2, 0xFFE8E2C8);
        String sc = barBlocks + " m";
        g.drawString(font, sc, bx - font.width(sc) - 4, 5, 0xFFE8E2C8, false);
        String north = "N ↑";
        g.drawString(font, north, x1 - font.width(north) - 2, y0 + 3, INK, false);

        // footer: cursor position, distance and bearing from you; the help line
        boolean inside = mx >= x0 && mx < x1 && my >= y0 && my < y1;
        String info;
        if (inside) {
            int wx = Mth.floor(wx(mx)), wz = Mth.floor(wz(my));
            double dx = wx + 0.5 - fromX(), dz = wz + 0.5 - fromZ();
            int brg = Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(-dx, dz)) + 180f), 360);
            info = Component.translatable("screen.modernarms.military_map.cursor", wx, wz, Math.round(Math.sqrt(dx * dx + dz * dz)),
                    String.format("%03d", brg)).getString();
        } else {
            info = Component.translatable("screen.modernarms.military_map.you", Mth.floor(mc.player.getX()), Mth.floor(mc.player.getZ())).getString();
        }
        g.drawString(font, info, x0, y1 + 5, 0xFFE8E2C8, false);
        g.drawString(font, Component.translatable("screen.modernarms.military_map.help"), x0, y1 + 16, 0xFF9C9880, false);
        if (hover != null && inside) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.translatable("map.modernarms." + hover.kind().name().toLowerCase(java.util.Locale.ROOT)));
            double dx = hover.x() + 0.5 - mc.player.getX(), dz = hover.z() + 0.5 - mc.player.getZ();
            tip.add(Component.translatable("screen.modernarms.military_map.at", hover.x(), hover.z(), Math.round(Math.sqrt(dx * dx + dz * dz)))
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
            g.renderComponentTooltip(font, tip, mx, my);
        }
    }

    protected void drawMarker(GuiGraphics g, MapMarker m, int x, int y) {
        switch (m.kind()) {
            case SOLDIER -> box(g, x, y, 2, FRIEND);
            case TEAMMATE -> box(g, x, y, 2, 0xFF3FA83A);
            case VEHICLE -> {
                g.fill(x - 5, y - 4, x + 5, y + 4, 0xFFFFFFFF);
                g.fill(x - 4, y - 3, x + 4, y + 3, FRIEND);
            }
            case DRONE -> drawArrow(g, x, y, m.yaw(), 0xFF5CE0E8);
            case ENEMY -> {
                g.fill(x - 1, y - 4, x + 2, y + 5, INK);
                g.fill(x - 4, y - 1, x + 5, y + 2, INK);
                g.fill(x - 3, y - 2, x + 4, y + 3, FOE);
                g.fill(x - 2, y - 3, x + 3, y + 4, FOE);
            }
            case ENEMY_VEHICLE -> {
                g.fill(x - 5, y - 4, x + 5, y + 4, INK);
                g.fill(x - 4, y - 3, x + 4, y + 3, FOE);
            }
            case FLAG_NEUTRAL, FLAG_PLAYERS, FLAG_MERCENARIES -> {
                int c = m.kind() == MapMarker.Kind.FLAG_PLAYERS ? FRIEND : m.kind() == MapMarker.Kind.FLAG_MERCENARIES ? FOE : 0xFFF0F0E8;
                g.fill(x - 1, y - 9, x, y + 1, INK);
                g.fill(x, y - 9, x + 7, y - 4, INK);
                g.fill(x, y - 8, x + 6, y - 5, c);
                g.fill(x - 3, y, x + 2, y + 1, INK);
            }
            case BASE, BASE_TAKEN -> {
                int c = m.kind() == MapMarker.Kind.BASE ? FOE : FRIEND;
                g.fill(x - 7, y - 7, x + 7, y + 7, c);
                g.fill(x - 5, y - 5, x + 5, y + 5, PAPER);
                for (int i = -4; i <= 4; i++) {
                    g.fill(x + i, y + i, x + i + 1, y + i + 1, c);
                    g.fill(x + i, y - i, x + i + 1, y - i + 1, c);
                }
            }
            case TARGET -> {
                g.fill(x - 8, y, x - 2, y + 1, FOE);
                g.fill(x + 3, y, x + 9, y + 1, FOE);
                g.fill(x, y - 8, x + 1, y - 2, FOE);
                g.fill(x, y + 3, x + 1, y + 9, FOE);
                g.fill(x - 5, y - 5, x + 6, y - 4, FOE);
                g.fill(x - 5, y + 5, x + 6, y + 6, FOE);
                g.fill(x - 5, y - 5, x - 4, y + 6, FOE);
                g.fill(x + 5, y - 5, x + 6, y + 6, FOE);
            }
            case MISSION -> {
                // a gold diamond with an exclamation mark
                for (int i = 0; i <= 7; i++) {
                    g.fill(x - i, y - 7 + i, x + i + 1, y - 6 + i, INK);
                    g.fill(x - i, y + 7 - i, x + i + 1, y + 8 - i, INK);
                }
                for (int i = 0; i <= 5; i++) {
                    g.fill(x - i, y - 5 + i, x + i + 1, y - 4 + i, 0xFFE8B030);
                    g.fill(x - i, y + 5 - i, x + i + 1, y + 6 - i, 0xFFE8B030);
                }
                g.fill(x, y - 3, x + 1, y + 2, INK);
                g.fill(x, y + 3, x + 1, y + 4, INK);
            }
        }
    }

    private static void box(GuiGraphics g, int x, int y, int r, int c) {
        g.fill(x - r - 1, y - r - 1, x + r + 2, y + r + 2, 0xFFFFFFFF);
        g.fill(x - r, y - r, x + r + 1, y + r + 1, c);
    }

    /** A pointed marker turned to a yaw (Minecraft degrees: 0 faces +z, down the map). */
    private static void drawArrow(GuiGraphics g, int x, int y, float yaw, int c) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + 0.5, y + 0.5, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(yaw + 180f));
        for (int i = 0; i < 7; i++) {
            int half = i / 2 + 1;
            g.fill(-half - 1, -5 + i, half + 1, -4 + i, INK);
        }
        for (int i = 0; i < 6; i++) {
            int half = i / 2;
            g.fill(-half, -4 + i, half + 1, -3 + i, c);
        }
        pose.popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (mx < x0 || mx >= x1 || my < y0 || my >= y1) return super.mouseClicked(mx, my, button);
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            rightClick(mx, my, Mth.floor(wx(mx)), Mth.floor(wz(my)));
            return true;
        }
        dragged = false;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            cx -= dx / scale();
            cz -= dy / scale();
            dragged = true;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sxAmount, double syAmount) {
        int z = Mth.clamp(zoom + (syAmount > 0 ? 1 : syAmount < 0 ? -1 : 0), 0, ZOOMS.length - 1);
        if (z != zoom) {
            // keep the point under the cursor where it is
            double wx = wx(mx), wz = wz(my);
            zoom = z;
            cx = wx - (mx - (x0 + x1) / 2.0) / scale();
            cz = wz - (my - (y0 + y1) / 2.0) / scale();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        Minecraft mc = Minecraft.getInstance();
        if (key == GLFW.GLFW_KEY_SPACE && mc.player != null) {
            cx = mc.player.getX();
            cz = mc.player.getZ();
            return true;
        }
        if (ModKeys.MAP.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
