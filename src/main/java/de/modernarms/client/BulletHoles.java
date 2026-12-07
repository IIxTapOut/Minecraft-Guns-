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

    /** Blast marks: one tile per block top under the mark, all cut from the same picture. */
    private static final ResourceLocation SCORCH_TEX = ModernArms.id("textures/misc/scorch.png");
    private static final int SCORCH_MAX = 800;
    private static final long SCORCH_LIFE_MS = 180_000, SCORCH_FADE_MS = 30_000;

    /** One block top of a blast mark: centre and radius of the whole mark, how the picture is turned (0..7). */
    private record Scorch(BlockPos block, BlockState state, double cx, double cz, double r, int turn, float shade, long born) {}

    private static final ArrayDeque<Scorch> SCORCH = new ArrayDeque<>();

    /** Blackens the ground around a detonation: radius grows with the blast, only on block tops near its height. */
    public static void scorch(double x, double y, double z, float size) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || size < 0.6f) return;
        double r = Math.min(5.0, 0.9 + size * 0.8);
        int turn = level.random.nextInt(8);
        float shade = 0.8f + level.random.nextFloat() * 0.2f;
        long now = System.currentTimeMillis();
        int y0 = (int) Math.floor(y + 0.5);
        for (int bx = (int) Math.floor(x - r); bx <= (int) Math.floor(x + r); bx++)
            for (int bz = (int) Math.floor(z - r); bz <= (int) Math.floor(z + r); bz++) {
                // nearest point of this column to the centre: skip columns the circle doesn't reach
                double nx = Math.clamp(x, bx, bx + 1), nz = Math.clamp(z, bz, bz + 1);
                if ((nx - x) * (nx - x) + (nz - z) * (nz - z) > r * r) continue;
                for (int by = y0 + 1; by >= y0 - 3; by--) {
                    BlockPos bp = new BlockPos(bx, by, bz);
                    BlockState st = level.getBlockState(bp);
                    if (st.isAir() || !st.getFluidState().isEmpty()) continue;
                    if (!st.isFaceSturdy(level, bp, Direction.UP)) break;
                    if (level.getBlockState(bp.above()).isFaceSturdy(level, bp.above(), Direction.DOWN)) break;
                    if (SCORCH.size() >= SCORCH_MAX) SCORCH.pollFirst();
                    SCORCH.addLast(new Scorch(bp, st, x, z, r, turn, shade, now));
                    break;
                }
            }
    }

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
        SCORCH.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || (HOLES.isEmpty() && SCORCH.isEmpty())) return;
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
        if (!SCORCH.isEmpty()) {
            VertexConsumer vc = null;
            for (Iterator<Scorch> it = SCORCH.iterator(); it.hasNext(); ) {
                Scorch sc = it.next();
                long age = now - sc.born();
                if (age > SCORCH_LIFE_MS || level.getBlockState(sc.block()) != sc.state()) {
                    it.remove();
                    continue;
                }
                if (sc.block().distToCenterSqr(cam) > 96 * 96) continue;
                if (vc == null) vc = buffers.getBuffer(RenderType.entityTranslucentCull(SCORCH_TEX));
                float alpha = age > SCORCH_LIFE_MS - SCORCH_FADE_MS ? (SCORCH_LIFE_MS - age) / (float) SCORCH_FADE_MS : 1f;
                scorchTile(vc, m, pose, sc, alpha, LevelRenderer.getLightColor(level, sc.block().above()));
            }
            if (vc != null) buffers.endBatch(RenderType.entityTranslucentCull(SCORCH_TEX));
        }
        ps.popPose();
    }

    /** The part of the mark that lies on this block top: clipped to the mark's square so the picture never repeats. */
    private static void scorchTile(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Scorch sc, float alpha, int light) {
        BlockPos b = sc.block();
        double x0 = Math.max(b.getX(), sc.cx() - sc.r()), x1 = Math.min(b.getX() + 1, sc.cx() + sc.r());
        double z0 = Math.max(b.getZ(), sc.cz() - sc.r()), z1 = Math.min(b.getZ() + 1, sc.cz() + sc.r());
        if (x1 <= x0 || z1 <= z0) return;
        float y = b.getY() + 1.004f;
        double[][] pts = {{x0, z1}, {x1, z1}, {x1, z0}, {x0, z0}};
        for (double[] p : pts) {
            float u = (float) ((p[0] - sc.cx()) / (2 * sc.r()) + 0.5), v = (float) ((p[1] - sc.cz()) / (2 * sc.r()) + 0.5);
            // eight ways to lay the picture down, so neighbouring marks don't look alike
            if ((sc.turn() & 1) != 0) u = 1 - u;
            if ((sc.turn() & 2) != 0) v = 1 - v;
            if ((sc.turn() & 4) != 0) { float t = u; u = v; v = t; }
            vc.addVertex(m, (float) p[0], y, (float) p[1])
                    .setColor(sc.shade(), sc.shade(), sc.shade(), alpha)
                    .setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, 0, 1, 0);
        }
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
