package de.modernarms.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.item.AttachmentItem;
import de.modernarms.network.AttachPayloads;
import de.modernarms.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Quick attachment menu (hold G with a gun in hand): a ring of what can be done right now - fit an attachment you
 * carry (it replaces what is in that slot), take one off, take everything off. Point at one and let go of G (or
 * click); the hands then do it in the view, which takes a moment.
 */
public class AttachmentWheelScreen extends Screen {
    private static final int R_IN = 34, R_OUT = 92;

    /** One choice on the ring: an attachment to fit (install) or take off; null type = take everything off. */
    private record Choice(AttachmentType type, boolean install) {
        ItemStack icon() {
            return type == null ? new ItemStack(ModItems.TOOLKIT.get()) : new ItemStack(ModItems.ATTACHMENTS.get(type).get());
        }
    }

    private final List<Choice> choices = new ArrayList<>();
    private final ItemStack gun;
    private int hovered = -1;
    private int age;

    private AttachmentWheelScreen(ItemStack gun) {
        super(Component.translatable("screen.modernarms.wheel"));
        this.gun = gun;
        GunStats st = GunHelper.stats(gun);
        GunData d = GunHelper.data(gun);
        var p = Minecraft.getInstance().player;
        if (st == null || p == null) return;
        Set<AttachmentType> carried = new LinkedHashSet<>();
        boolean creative = p.getAbilities().instabuild;
        for (ItemStack it : p.getInventory().items) if (it.getItem() instanceof AttachmentItem a) carried.add(a.type());
        for (AttachmentType t : AttachmentType.values()) {
            if (!t.fits(st)) continue;
            if (d.has(t)) choices.add(new Choice(t, false));
            else if (carried.contains(t) || creative) choices.add(new Choice(t, true));
        }
        if (d.attachments().size() > 1) choices.add(new Choice(null, false));
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        ItemStack held = mc.player.getMainHandItem();
        if (GunHelper.stats(held) == null) return;
        mc.setScreen(new AttachmentWheelScreen(held));
    }

    @Override
    protected void init() {
        // start with the cursor in the middle of the ring
        Minecraft mc = Minecraft.getInstance();
        double gx = mc.getWindow().getScreenWidth() / 2.0, gy = mc.getWindow().getScreenHeight() / 2.0;
        org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), gx, gy);
    }

    @Override
    public void tick() {
        age++;
        var p = Minecraft.getInstance().player;
        if (p == null || p.getMainHandItem() != gun) onClose();
    }

    /** A choice pointed at without the mouse (the scene shots), -1 none. */
    public static int forced = -1;

    private void pick(double mx, double my) {
        hovered = -1;
        if (choices.isEmpty()) return;
        if (forced >= 0) {
            hovered = forced % choices.size();
            return;
        }
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (dx * dx + dy * dy < 18 * 18) return;
        double a = Math.atan2(dx, -dy); // 0 at the top, clockwise
        if (a < 0) a += Math.PI * 2;
        double seg = Math.PI * 2 / choices.size();
        hovered = (int) Math.floor((a + seg / 2) / seg) % choices.size();
    }

    private void execute() {
        if (hovered >= 0 && hovered < choices.size()) {
            Choice c = choices.get(hovered);
            PacketDistributor.sendToServer(new AttachPayloads.Order(c.type == null ? "*" : c.type.id(), c.install));
        }
        onClose();
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (ModKeys.STRIP.matches(key, scan)) {
            execute();
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        pick(mx, my);
        if (button == 0) {
            execute();
            return true;
        }
        if (button == 1) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        // the world stays visible, a little darker
        g.fill(0, 0, width, height, 0x50000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        pick(mx, my);
        int cx = width / 2, cy = height / 2;
        float open = Mth.clamp((age + pt) / 4f, 0f, 1f);
        float rIn = R_IN * (0.6f + 0.4f * open), rOut = R_OUT * (0.6f + 0.4f * open);
        if (choices.isEmpty()) {
            ring(g, cx, cy, rIn, rOut, 0, Mth.TWO_PI, 0xA0101418);
            g.drawCenteredString(font, Component.translatable("screen.modernarms.wheel.none"), cx, cy - 4, 0xFFB0BEC5);
            return;
        }
        float seg = Mth.TWO_PI / choices.size();
        for (int i = 0; i < choices.size(); i++) {
            float a0 = i * seg - seg / 2 + 0.02f, a1 = (i + 1) * seg - seg / 2 - 0.02f;
            Choice c = choices.get(i);
            int col = i == hovered ? 0xE0E8C547 : c.install ? 0xB0203040 : 0xB0302020;
            ring(g, cx, cy, rIn, rOut + (i == hovered ? 6 : 0), a0, a1, col);
        }
        for (int i = 0; i < choices.size(); i++) {
            Choice c = choices.get(i);
            float a = i * seg;
            float r = (rIn + rOut) / 2f + (i == hovered ? 3 : 0);
            int ix = Math.round(cx + Mth.sin(a) * r), iy = Math.round(cy - Mth.cos(a) * r);
            g.pose().pushPose();
            g.pose().translate(ix, iy, 0);
            float s = i == hovered ? 1.6f : 1.3f;
            g.pose().scale(s, s, 1f);
            g.renderItem(c.icon(), -8, -10);
            g.pose().popPose();
            String mark = c.type == null ? "×" : c.install ? "+" : "−";
            g.drawCenteredString(font, mark, ix, iy + 10, c.install ? 0xFF7FDF7F : 0xFFFF8A80);
        }
        // in the middle: the gun, and what the choice under the mouse does
        g.drawCenteredString(font, gun.getHoverName(), cx, Math.round(cy - rOut - 22), 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.modernarms.wheel.help"), cx, Math.round(cy + rOut + 14), 0xFF90A4AE);
        if (hovered >= 0) {
            // the choice large in the middle, what it does under the ring
            Choice c = choices.get(hovered);
            ring(g, cx, cy, 0f, rIn - 5f, 0f, Mth.TWO_PI, 0xB0182028);
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().scale(2.4f, 2.4f, 1f);
            g.renderItem(c.icon(), -8, -8);
            g.pose().popPose();
            Component what = c.type == null ? Component.translatable("screen.modernarms.wheel.strip")
                    : Component.translatable(c.install ? "screen.modernarms.wheel.fit" : "screen.modernarms.wheel.remove",
                    Component.translatable("item.modernarms." + c.type.id()));
            int ey = Math.round(cy + rOut + 28);
            g.drawCenteredString(font, what, cx, ey, 0xFFE8C547);
            if (c.type != null) {
                for (FormattedCharSequence l : font.split(Component.translatable("tooltip.modernarms.attachment." + c.type.id()), 240)) {
                    ey += 10;
                    g.drawString(font, l, cx - font.width(l) / 2, ey, 0xFFCFD8DC);
                }
            }
        }
    }

    /** A filled ring segment from angle a0 to a1 (radians, 0 at the top, clockwise). */
    private static void ring(GuiGraphics g, float cx, float cy, float r0, float r1, float a0, float a1, int argb) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int steps = Math.max(2, (int) Math.ceil((a1 - a0) / 0.08f));
        for (int i = 0; i <= steps; i++) {
            float a = a0 + (a1 - a0) * i / steps;
            float sx = Mth.sin(a), sy = -Mth.cos(a);
            bb.addVertex(m, cx + sx * r1, cy + sy * r1, 0).setColor(argb);
            bb.addVertex(m, cx + sx * r0, cy + sy * r0, 0).setColor(argb);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.disableBlend();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
