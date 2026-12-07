package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ModernArms;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A round parachute canopy (a squashed spherical cap in striped panels) with rigging lines down to its load. */
public final class Canopy {
    private Canopy() {}

    public static final ResourceLocation TEX = ModernArms.id("textures/entity/parachute.png");
    private static final int SEGMENTS = 16, RINGS = 5;
    private static final float SQUASH = 0.55f, MAX_ANGLE = (float) Math.toRadians(72);

    /**
     * Draws the canopy with its centre {@code base} above the pose origin and lines from every second seam to the
     * nearest of the {@code anchors} (points in the same pose space).
     */
    public static void render(PoseStack pose, MultiBufferSource buf, int light, float t, float radius, float base, Vec3... anchors) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
        float breathe = 1f + Mth.sin(t * 0.21f) * 0.015f;
        for (int r = 0; r < RINGS; r++) {
            float a0 = MAX_ANGLE * r / RINGS, a1 = MAX_ANGLE * (r + 1) / RINGS;
            for (int s = 0; s < SEGMENTS; s++) {
                float p0 = Mth.TWO_PI * s / SEGMENTS, p1 = Mth.TWO_PI * (s + 1) / SEGMENTS;
                float u0 = (s % 2) * 0.5f, u1 = u0 + 0.5f;
                float v0 = r / (float) RINGS, v1 = (r + 1) / (float) RINGS;
                vertex(vc, pose, a0, p0, radius * breathe, base, u0, v0, light);
                vertex(vc, pose, a1, p0, radius * breathe, base, u0, v1, light);
                vertex(vc, pose, a1, p1, radius * breathe, base, u1, v1, light);
                vertex(vc, pose, a0, p1, radius * breathe, base, u1, v0, light);
            }
        }
        VertexConsumer lines = buf.getBuffer(RenderType.lines());
        var last = pose.last();
        for (int s = 0; s < SEGMENTS; s += 2) {
            float p = Mth.TWO_PI * s / SEGMENTS;
            float rx = Mth.sin(MAX_ANGLE) * radius * breathe * Mth.cos(p), rz = Mth.sin(MAX_ANGLE) * radius * breathe * Mth.sin(p);
            float ry = base + Mth.cos(MAX_ANGLE) * radius * SQUASH;
            Vec3 to = anchors[0];
            for (Vec3 a : anchors) if (a.distanceToSqr(rx, ry, rz) < to.distanceToSqr(rx, ry, rz)) to = a;
            float dx = (float) to.x - rx, dy = (float) to.y - ry, dz = (float) to.z - rz;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            lines.addVertex(last, rx, ry, rz).setColor(50, 48, 40, 255).setNormal(last, dx / len, dy / len, dz / len);
            lines.addVertex(last, (float) to.x, (float) to.y, (float) to.z).setColor(50, 48, 40, 255).setNormal(last, dx / len, dy / len, dz / len);
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack pose, float a, float p, float radius, float base, float u, float v, int light) {
        float sx = Mth.sin(a) * Mth.cos(p), sy = Mth.cos(a), sz = Mth.sin(a) * Mth.sin(p);
        vc.addVertex(pose.last(), sx * radius, base + sy * radius * SQUASH, sz * radius)
                .setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose.last(), sx, sy, sz);
    }
}
