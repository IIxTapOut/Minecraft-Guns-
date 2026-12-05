package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ModernArms;
import de.modernarms.network.ImpactPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Bullet hole decals on blocks. Purely visual and client side: they fade out after a while, disappear when the
 * block is broken or changed, and there are never more than {@link #MAX} of them.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class BulletHoles {
    private static final int MAX = 400;
    private static final long LIFE_MS = 60_000;
    private static final long FADE_MS = 8_000;
    private static final ResourceLocation[] TEX = {
            ModernArms.id("textures/misc/bullet_hole_metal.png"),
            ModernArms.id("textures/misc/bullet_hole_stone.png"),
            ModernArms.id("textures/misc/bullet_hole_wood.png"),
            ModernArms.id("textures/misc/bullet_hole_stone.png"),
            ModernArms.id("textures/misc/bullet_hole_stone.png"),
    };

    private record Hole(Vec3 pos, BlockPos block, BlockState state, Direction face, float size, float angle, int surface,
                        long born) {}

    private static final ArrayDeque<Hole> HOLES = new ArrayDeque<>();

    private BulletHoles() {}

    public static void add(ImpactPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (HOLES.size() >= MAX) HOLES.pollFirst();
        float angle = (float) (level.random.nextFloat() * Math.PI * 2);
        HOLES.addLast(new Hole(p.pos(), p.block(), level.getBlockState(p.block()), Direction.from3DDataValue(p.face()),
                Math.max(0.05f, p.size()), angle, p.surface(), System.currentTimeMillis()));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        HOLES.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || HOLES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        long now = System.currentTimeMillis();
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        PoseStack.Pose pose = ps.last();
        for (int t = 0; t < TEX.length; t++) {
            VertexConsumer vc = null;
            for (Iterator<Hole> it = HOLES.iterator(); it.hasNext(); ) {
                Hole h = it.next();
                long age = now - h.born();
                if (age > LIFE_MS || level.getBlockState(h.block()) != h.state()) {
                    it.remove();
                    continue;
                }
                if (h.surface() != t || h.pos().distanceToSqr(cam) > 64 * 64) continue;
                if (vc == null) vc = buffers.getBuffer(RenderType.entityTranslucentCull(TEX[t]));
                float alpha = age > LIFE_MS - FADE_MS ? (LIFE_MS - age) / (float) FADE_MS : 1f;
                int light = LevelRenderer.getLightColor(level, h.block().relative(h.face()));
                quad(vc, m, pose, h, alpha, light);
            }
            if (vc != null) buffers.endBatch(RenderType.entityTranslucentCull(TEX[t]));
        }
        ps.popPose();
    }

    private static void quad(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Hole h, float alpha, int light) {
        Direction f = h.face();
        Vec3 n = new Vec3(f.getStepX(), f.getStepY(), f.getStepZ());
        // two axes in the face plane, rotated by a random angle so the holes don't all look alike
        Vec3 a = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 b = n.cross(a);
        double c = Math.cos(h.angle()), s = Math.sin(h.angle());
        Vec3 u = a.scale(c).add(b.scale(s)).scale(h.size() / 2);
        Vec3 v = n.cross(u);
        Vec3 o = h.pos().add(n.scale(0.003));
        // counter-clockwise seen from the front (along -n), so back-face culling keeps it
        Vec3[] pts = {o.subtract(u).subtract(v), o.add(u).subtract(v), o.add(u).add(v), o.subtract(u).add(v)};
        float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, (float) pts[i].x, (float) pts[i].y, (float) pts[i].z)
                    .setColor(1f, 1f, 1f, alpha)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
        }
    }
}
