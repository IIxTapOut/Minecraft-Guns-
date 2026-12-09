package de.modernarms.client.ui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Map;

/**
 * Turnable 3D views inside menus: a whole vehicle (a stand-in that never enters the world) and an item model drawn
 * large, turned and zoomed onto a point of it (the gunsmith's view of the gun).
 */
public final class Preview3D {
    private Preview3D() {}

    private static final Map<VehicleType, VehicleEntity> DUMMIES = new EnumMap<>(VehicleType.class);
    private static Level dummiesOf;

    /** A vehicle of this type for drawing and for reading its numbers; not in the world. */
    public static VehicleEntity dummy(VehicleType t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (dummiesOf != mc.level) {
            DUMMIES.clear();
            dummiesOf = mc.level;
        }
        return DUMMIES.computeIfAbsent(t, k -> {
            var holder = ModEntities.VEHICLES.get(k);
            return holder == null ? null : holder.get().create(mc.level);
        });
    }

    /**
     * Draws a vehicle centred on (cx, cy) so that its widest extent spans {@code box} pixels, turned by yaw (degrees,
     * about the vertical) and tipped towards the viewer by pitch.
     */
    public static void vehicle(GuiGraphics g, VehicleEntity v, float cx, float cy, float box, float yaw, float pitch) {
        if (v == null) return;
        Minecraft mc = Minecraft.getInstance();
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(cx, cy, 200);
        float s = box / (float) Math.max(1.0, v.type.span);
        // depth squeezed: the picture is the same, but it stays clear of what the menu draws in front of it
        ps.scale(s, s, -s * 0.3f);
        ps.mulPose(Axis.ZP.rotationDegrees(180f));
        ps.mulPose(Axis.XP.rotationDegrees(-pitch));
        ps.mulPose(Axis.YP.rotationDegrees(yaw));
        ps.translate(0, -v.type.height / 2f, 0);
        Lighting.setupForEntityInInventory();
        var d = mc.getEntityRenderDispatcher();
        d.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> d.render(v, 0, 0, 0, 0f, 1f, ps, g.bufferSource(), LightTexture.FULL_BRIGHT));
        g.flush();
        d.setRenderShadow(true);
        Lighting.setupFor3DItems();
        ps.popPose();
    }

    /**
     * Draws an item model large: {@code size} pixels for what fills a 16 pixel slot, turned by yaw and pitch, and
     * moved so that {@code focus} (a point in the model's GUI space, see {@link #guiPoint}) sits at (cx, cy).
     */
    public static void item(GuiGraphics g, ItemStack stack, BakedModel model, float cx, float cy, float size,
                            float yaw, float pitch, Vector3f focus) {
        Minecraft mc = Minecraft.getInstance();
        if (model == null) model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(cx, cy, 60);
        ps.scale(size, -size, size * 0.3f);
        ps.mulPose(Axis.XP.rotationDegrees(pitch));
        ps.mulPose(Axis.YP.rotationDegrees(yaw));
        if (focus != null) ps.translate(-focus.x, -focus.y, -focus.z);
        Lighting.setupFor3DItems();
        mc.getItemRenderer().render(stack, ItemDisplayContext.GUI, false, ps, g.bufferSource(), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, model);
        g.flush();
        ps.popPose();
    }

    /** Where a point of the model (block units, 0..1 across the model's 16 pixel grid) ends up in its GUI view. */
    public static Vector3f guiPoint(BakedModel model, Vector3f modelPoint) {
        PoseStack ps = new PoseStack();
        model.applyTransform(ItemDisplayContext.GUI, ps, false);
        ps.translate(-0.5f, -0.5f, -0.5f);
        return ps.last().pose().transformPosition(new Vector3f(modelPoint));
    }

    /** Centre of everything a baked model draws (block units), or null if it draws nothing. */
    public static Vector3f centre(BakedModel model) {
        if (model == null) return null;
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE}, max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        RandomSource r = RandomSource.create(42);
        boolean any = false;
        for (Direction dir : new Direction[]{null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            for (var q : model.getQuads(null, dir, r)) {
                int[] v = q.getVertices();
                int stride = v.length / 4;
                for (int i = 0; i < 4; i++) {
                    for (int a = 0; a < 3; a++) {
                        float f = Float.intBitsToFloat(v[i * stride + a]);
                        min[a] = Math.min(min[a], f);
                        max[a] = Math.max(max[a], f);
                    }
                    any = true;
                }
            }
        }
        if (!any) return null;
        return new Vector3f((min[0] + max[0]) / 2f, (min[1] + max[1]) / 2f, (min[2] + max[2]) / 2f);
    }
}
