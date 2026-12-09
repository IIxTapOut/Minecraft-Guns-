package de.modernarms.client.ui;

import de.modernarms.client.FobScreen;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Build preview from the situation table: the camera flies up over the building site and circles it while the building
 * stands there as a hologram - only what is not built yet. Drag to turn, scroll to zoom; build it from here or go back.
 */
public class BuildPreviewScreen extends Screen {
    private final BlockPos table;
    private final CompoundTag row;
    private final Screen back;
    private boolean dragging;

    public BuildPreviewScreen(BlockPos table, CompoundTag row, Screen back) {
        super(Component.translatable("screen.modernarms.preview"));
        this.table = table;
        this.row = row;
        this.back = back;
    }

    /** Asks the server for the building's blocks; the screen opens when they arrive. */
    public static void request(BlockPos table, CompoundTag row, Screen back) {
        pendingRow = row;
        pendingBack = back;
        PacketDistributor.sendToServer(new FobPayloads.PreviewRequest(table, row.getString("id")));
    }

    private static CompoundTag pendingRow;
    private static Screen pendingBack;

    public static void received(FobPayloads.Preview p) {
        Minecraft mc = Minecraft.getInstance();
        CompoundTag row = pendingRow != null && pendingRow.getString("id").equals(p.id()) ? pendingRow : null;
        if (row == null) return;
        if (p.blocks().length == 0) {
            if (mc.player != null)
                mc.player.displayClientMessage(Component.translatable("message.modernarms.preview.complete",
                        Component.translatable("fob.modernarms.building." + row.getString("name"))), true);
            return;
        }
        show(p, row, pendingBack);
    }

    /** Puts up the hologram and flies out to it. */
    public static void show(FobPayloads.Preview p, CompoundTag row, Screen back) {
        Hologram.show(p.min(), p.blocks());
        Minecraft.getInstance().setScreen(new BuildPreviewScreen(p.table(), row, back));
    }

    @Override
    protected void init() {
        AABB b = Hologram.box();
        if (b != null) {
            double size = Math.max(b.getXsize(), Math.max(b.getYsize() * 1.5, b.getZsize()));
            Vec3 c = b.getCenter();
            var p = Minecraft.getInstance().player;
            float yaw = p == null ? 0f : (float) Math.toDegrees(Math.atan2(-(c.x - p.getX()), c.z - p.getZ()));
            ShowroomCamera.open(c, size * 0.95 + 12, 8, size * 2.5 + 40, yaw, 38f, 0f);
        }
        int y = height - 28;
        boolean canBuild = row.getInt("state") == 1 && FobScreen.affordable(row);
        Button build = Button.builder(Component.translatable("screen.modernarms.preview.build"), btn -> {
            PacketDistributor.sendToServer(new FobPayloads.Build(table, row.getString("id")));
            Hologram.clear();
        }).bounds(width / 2 + 4, y, 100, 20).build();
        build.active = canBuild;
        addRenderableWidget(build);
        addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.preview.back"), btn -> onClose())
                .bounds(width / 2 - 104, y, 100, 20).build());
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(back);
    }

    @Override
    public void removed() {
        ShowroomCamera.close();
        Hologram.fade();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        dragging = button == 0;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            ShowroomCamera.drag(dx, dy);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        ShowroomCamera.zoom(sy);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // the world stays in view: only a band at the top and one at the bottom for the text
        g.fillGradient(0, 0, width, 44, 0xC0000000, 0x00000000);
        g.fillGradient(0, height - 64, width, height, 0x00000000, 0xC0000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        String name = row.getString("name");
        g.drawCenteredString(font, Component.translatable("fob.modernarms.building." + name), width / 2, 8, 0xFFE8C547);
        g.drawCenteredString(font, Component.translatable("fob.modernarms.building." + name + ".desc"), width / 2, 20, 0xFFCCCCCC);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.preview.help", Hologram.blocks()), width / 2, 32, 0xFF8FB8C8);
        // what it costs, in a line above the buttons
        ListTag cost = row.getList("cost", Tag.TAG_COMPOUND);
        int total = 0;
        for (int c = 0; c < cost.size(); c++) total += 22 + font.width(cost.getCompound(c).getInt("n") + "");
        int x = width / 2 - total / 2, y = height - 50;
        for (int c = 0; c < cost.size(); c++) {
            CompoundTag ct = cost.getCompound(c);
            Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ct.getString("item")));
            int need = ct.getInt("n"), got = FobScreen.have(it);
            g.renderItem(new ItemStack(it), x, y);
            String txt = need + "";
            g.drawString(font, txt, x + 17, y + 5, FobScreen.creative() || got >= need ? 0xFF7FDF7F : 0xFFFF6B6B);
            if (mx >= x && mx < x + 18 + font.width(txt) && my >= y && my < y + 16)
                g.renderTooltip(font, Component.translatable("screen.modernarms.fob.cost", new ItemStack(it).getHoverName(), got, need), mx, my);
            x += 22 + font.width(txt);
        }
        int state = row.getInt("state");
        if (state != 1) {
            Component why = Component.translatable(state == 0 ? "screen.modernarms.fob.built" : state == 2 ? "screen.modernarms.fob.locked"
                    : "screen.modernarms.fob.planned");
            g.drawString(font, why, width / 2 + 110, height - 22, 0xFFAAAAAA);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
