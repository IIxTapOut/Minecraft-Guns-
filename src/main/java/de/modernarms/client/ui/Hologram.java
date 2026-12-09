package de.modernarms.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.modernarms.fob.FobPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * A building that is not built yet, drawn where it would stand as a glowing, see-through hologram. The blocks come
 * from the server (FobPayloads.Preview); they are baked into one vertex buffer the first time they are drawn.
 */
public final class Hologram {
    private Hologram() {}

    /** Ticks the hologram fades out over once the preview is closed. */
    private static final int FADE = 30;

    private static BlockPos origin;
    private static int[] pending;
    private static VertexBuffer vbo;
    private static AABB box;
    private static int blocks;
    private static int fade = -1, age;

    /** Shows these blocks (positions relative to min, see FobPayloads.Preview) until cleared or faded out. */
    public static void show(BlockPos min, int[] data) {
        clear();
        origin = min;
        pending = data;
        blocks = data.length / 2;
        int x1 = 0, y1 = 0, z1 = 0;
        for (int i = 0; i < data.length; i += 2) {
            int p = data[i];
            x1 = Math.max(x1, p & 1023);
            y1 = Math.max(y1, p >> 10 & 1023);
            z1 = Math.max(z1, p >> 20 & 1023);
        }
        box = blocks == 0 ? null : new AABB(min.getX(), min.getY(), min.getZ(), min.getX() + x1 + 1, min.getY() + y1 + 1, min.getZ() + z1 + 1);
        fade = -1;
        age = 0;
    }

    /** Starts fading out (the preview was closed). */
    public static void fade() {
        if (origin != null && fade < 0) fade = FADE;
    }

    public static void clear() {
        if (vbo != null) {
            VertexBuffer v = vbo;
            RenderSystem.recordRenderCall(v::close);
        }
        vbo = null;
        pending = null;
        origin = null;
        box = null;
        blocks = 0;
        fade = -1;
    }

    public static int blocks() {
        return blocks;
    }

    /** The space the hologram takes up (null if there is nothing to show). */
    public static AABB box() {
        return box;
    }

    public static void tick() {
        if (origin == null) return;
        age++;
        if (fade > 0 && --fade == 0) clear();
    }

    /** A vertex sink that lights every vertex fully: a hologram glows, whatever the light where it stands. */
    private record Bright(VertexConsumer d) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            d.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            d.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            d.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            d.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            d.setUv2(240, 240);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            d.setNormal(x, y, z);
            return this;
        }
    }

    private static void bake() {
        Minecraft mc = Minecraft.getInstance();
        int[] data = pending;
        pending = null;
        if (data == null || data.length == 0 || mc.level == null) return;
        var dispatcher = mc.getBlockRenderer();
        RandomSource r = RandomSource.create();
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(Math.max(4096, data.length / 2 * 256))) {
            BufferBuilder bb = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            VertexConsumer out = new Bright(bb);
            PoseStack ps = new PoseStack();
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int i = 0; i < data.length; i += 2) {
                BlockState s = Block.stateById(data[i + 1]);
                if (s.getRenderShape() != RenderShape.MODEL) continue;
                int p = data[i], x = p & 1023, y = p >> 10 & 1023, z = p >> 20 & 1023;
                m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                ps.pushPose();
                ps.translate(x, y, z);
                r.setSeed(s.getSeed(m));
                try {
                    dispatcher.renderBatched(s, m, mc.level, ps, out, false, r, ModelData.EMPTY, RenderType.translucent());
                } catch (RuntimeException ignored) {
                    // a block that will not draw outside the world: leave it out of the picture
                }
                ps.popPose();
            }
            MeshData mesh = bb.build();
            if (mesh == null) return;
            vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vbo.bind();
            vbo.upload(mesh);
            VertexBuffer.unbind();
        }
    }

    public static void render(RenderLevelStageEvent e) {
        if (origin == null) return;
        if (pending != null) bake();
        if (vbo == null) return;
        Vec3 cam = e.getCamera().getPosition();
        float pulse = 0.5f + 0.5f * Mth.sin((age + e.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.12f);
        float alpha = (0.42f + 0.18f * pulse) * (fade < 0 ? 1f : fade / (float) FADE);
        RenderType rt = RenderType.translucent();
        rt.setupRenderState();
        var shader = RenderSystem.getShader();
        if (shader != null) {
            RenderSystem.setShaderColor(0.55f, 0.92f, 1.0f, alpha);
            if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
            Matrix4f mv = new Matrix4f(e.getModelViewMatrix()).translate(
                    (float) (origin.getX() - cam.x), (float) (origin.getY() - cam.y), (float) (origin.getZ() - cam.z));
            vbo.bind();
            vbo.drawWithShader(mv, e.getProjectionMatrix(), shader);
            VertexBuffer.unbind();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        rt.clearRenderState();
    }
}
