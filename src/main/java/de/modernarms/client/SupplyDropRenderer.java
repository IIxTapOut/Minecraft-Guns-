package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.registry.ModBlocks;
import de.modernarms.supply.SupplyDropEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The supply crate with a round, striped parachute canopy and its rigging lines. */
public class SupplyDropRenderer extends EntityRenderer<SupplyDropEntity> {
    private static final ResourceLocation TEX = ModernArms.id("textures/entity/parachute.png");
    private static final int SEGMENTS = 16, RINGS = 5;
    private static final float RADIUS = 2.7f, SQUASH = 0.55f, BASE = 3.6f, MAX_ANGLE = (float) Math.toRadians(72);
    private final BlockRenderDispatcher blocks;

    public SupplyDropRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.blocks = ctx.getBlockRenderDispatcher();
        this.shadowRadius = 0.6f;
    }

    @Override
    public void render(SupplyDropEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buf, int light) {
        float t = e.tickCount + partial;
        pose.pushPose();
        // the load swings under the canopy: pivot at the canopy
        pose.translate(0, BASE, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.05f) * 5f));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(t * 0.043f) * 4f));
        pose.mulPose(Axis.YP.rotationDegrees(t * 0.6f));
        pose.translate(0, -BASE, 0);

        pose.pushPose();
        pose.translate(-0.5, 0, -0.5);
        blocks.renderSingleBlock(ModBlocks.SUPPLY_CRATE.get().defaultBlockState(), pose, buf, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();

        // canopy: a squashed spherical cap, alternating panels
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
        float breathe = 1f + Mth.sin(t * 0.21f) * 0.015f;
        for (int r = 0; r < RINGS; r++) {
            float a0 = MAX_ANGLE * r / RINGS, a1 = MAX_ANGLE * (r + 1) / RINGS;
            for (int s = 0; s < SEGMENTS; s++) {
                float p0 = Mth.TWO_PI * s / SEGMENTS, p1 = Mth.TWO_PI * (s + 1) / SEGMENTS;
                float u0 = (s % 2) * 0.5f, u1 = u0 + 0.5f;
                float v0 = r / (float) RINGS, v1 = (r + 1) / (float) RINGS;
                vertex(vc, pose, a0, p0, breathe, u0, v0, light);
                vertex(vc, pose, a1, p0, breathe, u0, v1, light);
                vertex(vc, pose, a1, p1, breathe, u1, v1, light);
                vertex(vc, pose, a0, p1, breathe, u1, v0, light);
            }
        }
        // rigging lines from every second panel seam down to the crate corners
        VertexConsumer lines = buf.getBuffer(RenderType.lines());
        var last = pose.last();
        for (int s = 0; s < SEGMENTS; s += 2) {
            float p = Mth.TWO_PI * s / SEGMENTS;
            float rx = Mth.sin(MAX_ANGLE) * RADIUS * breathe * Mth.cos(p), rz = Mth.sin(MAX_ANGLE) * RADIUS * breathe * Mth.sin(p);
            float ry = BASE + Mth.cos(MAX_ANGLE) * RADIUS * SQUASH;
            float cx = Mth.cos(p) >= 0 ? 0.45f : -0.45f, cz = Mth.sin(p) >= 0 ? 0.45f : -0.45f;
            float dx = cx - rx, dy = 1f - ry, dz = cz - rz;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            lines.addVertex(last, rx, ry, rz).setColor(50, 48, 40, 255).setNormal(last, dx / len, dy / len, dz / len);
            lines.addVertex(last, cx, 1f, cz).setColor(50, 48, 40, 255).setNormal(last, dx / len, dy / len, dz / len);
        }
        pose.popPose();
        super.render(e, yaw, partial, pose, buf, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack pose, float a, float p, float scale, float u, float v, int light) {
        float sx = Mth.sin(a) * Mth.cos(p), sy = Mth.cos(a), sz = Mth.sin(a) * Mth.sin(p);
        vc.addVertex(pose.last(), sx * RADIUS * scale, BASE + sy * RADIUS * SQUASH, sz * RADIUS * scale)
                .setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose.last(), sx, sy, sz);
    }

    @Override
    public ResourceLocation getTextureLocation(SupplyDropEntity e) {
        return TEX;
    }
}
