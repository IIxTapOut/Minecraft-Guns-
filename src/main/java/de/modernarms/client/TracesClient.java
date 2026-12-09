package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ClientConfig;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Traces in the world, drawn by the client only: footprints of people on sand, snow and mud, tyre and track marks of
 * vehicles on soft ground and earth (they fade after a minute or two), and birds flying up from the trees at a shot.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class TracesClient {
    private static final ResourceLocation FOOT = ModernArms.id("textures/misc/footprint.png"),
            TYRE = ModernArms.id("textures/misc/tyre_track.png"), TRACK = ModernArms.id("textures/misc/track_mark.png");
    private static final int MAX = 1600;
    private static final long FOOT_LIFE = 45_000, TRACK_LIFE = 90_000, FADE = 12_000;

    /** A mark lying on the ground: centre, the way it points (unit, flat), half width, half length. */
    record Mark(ResourceLocation tex, double x, double y, double z, double fx, double fz, float hw, float hl, float shade, long born, long life) {}

    private static final ArrayDeque<Mark> MARKS = new ArrayDeque<>();
    private static final Map<Integer, double[]> LAST = new HashMap<>();
    private static final Map<Integer, Integer> STEP = new HashMap<>();

    /** One bird of a flock. */
    static final class Bird {
        double x, y, z, vx, vy, vz;
        float phase, rate;
        int age, life;
    }

    private static final List<Bird> BIRDS = new ArrayList<>();

    private TracesClient() {}

    /** Ground that takes a footprint (and the shade of it), or 0 if none. */
    static float soft(ClientLevel level, BlockPos under, boolean vehicle) {
        BlockState st = level.getBlockState(under);
        BlockState in = level.getBlockState(under.above());
        if (in.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK) || st.is(Blocks.POWDER_SNOW)) return 0.55f;
        if (st.is(BlockTags.SAND)) return 0.62f;
        if (st.is(Blocks.MUD) || st.is(Blocks.SOUL_SAND) || st.is(Blocks.SOUL_SOIL)) return 0.5f;
        if (vehicle && (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT) || st.is(Blocks.COARSE_DIRT) || st.is(Blocks.PODZOL)
                || st.is(Blocks.ROOTED_DIRT) || st.is(Blocks.FARMLAND) || st.is(Blocks.DIRT_PATH) || st.is(Blocks.GRAVEL) || st.is(Blocks.MYCELIUM)))
            return 0.7f;
        return 0f;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;
        birdsTick(level);
        if (!ClientConfig.tracks()) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        long now = System.currentTimeMillis();
        for (Entity en : level.getEntities((Entity) null, new AABB(cam, cam).inflate(64, 32, 64),
                x -> x instanceof Player || x instanceof SoldierEntity || x instanceof MercenaryEntity || x instanceof VehicleEntity)) {
            if (en.isPassenger() || !en.onGround() || en.isInWater()) {
                LAST.remove(en.getId());
                continue;
            }
            boolean vehicle = en instanceof VehicleEntity v && !v.type.aircraft && !v.type.boat && !v.type.emplacement;
            if (en instanceof VehicleEntity && !vehicle) continue;
            double[] last = LAST.get(en.getId());
            double x = en.getX(), z = en.getZ();
            if (last == null) {
                LAST.put(en.getId(), new double[]{x, z});
                continue;
            }
            double dx = x - last[0], dz = z - last[1], d = Math.sqrt(dx * dx + dz * dz);
            double step = vehicle ? 0.6 : 0.72;
            if (d < step) continue;
            LAST.put(en.getId(), new double[]{x, z});
            if (d > 4) continue;                                          // a jump or a teleport: no trail
            float shade = soft(level, BlockPos.containing(x, en.getY() - 0.2, z), vehicle);
            if (shade <= 0) continue;
            double fx = dx / d, fz = dz / d, rx = -fz, rz = fx;
            double y = en.getY() + 0.012;
            if (vehicle) {
                VehicleEntity v = (VehicleEntity) en;
                double half = Math.max(0.5, v.getBbWidth() * 0.36);
                float w = v.type.tracked ? 0.42f : 0.24f;
                for (int s = -1; s <= 1; s += 2)
                    add(new Mark(v.type.tracked ? TRACK : TYRE, x - dx / 2 + rx * half * s, y, z - dz / 2 + rz * half * s, fx, fz, w,
                            (float) d / 2 + 0.05f, shade, now, TRACK_LIFE));
            } else {
                int side = STEP.merge(en.getId(), 1, Integer::sum) % 2 == 0 ? 1 : -1;
                add(new Mark(FOOT, x + rx * 0.14 * side, y, z + rz * 0.14 * side, fx, fz, 0.12f, 0.2f, shade, now, FOOT_LIFE));
            }
        }
        if (level.getGameTime() % 200 == 0) LAST.keySet().removeIf(id -> level.getEntity(id) == null);
    }

    static void add(Mark m) {
        if (MARKS.size() >= MAX) MARKS.pollFirst();
        MARKS.addLast(m);
    }

    // ------------------------------------------------------------------ birds

    /** Flocks fly up from these treetops (from the server, at a shot). */
    public static void birds(List<BlockPos> from) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        var rnd = level.random;
        for (BlockPos p : from) {
            int n = 5 + rnd.nextInt(8);
            double away = rnd.nextDouble() * Math.PI * 2;
            for (int i = 0; i < n; i++) {
                Bird b = new Bird();
                b.x = p.getX() + 0.5 + (rnd.nextDouble() - 0.5) * 3;
                b.y = p.getY() + rnd.nextDouble();
                b.z = p.getZ() + 0.5 + (rnd.nextDouble() - 0.5) * 3;
                double a = away + (rnd.nextDouble() - 0.5) * 1.2, sp = 0.22 + rnd.nextDouble() * 0.12;
                b.vx = Math.cos(a) * sp;
                b.vz = Math.sin(a) * sp;
                b.vy = 0.18 + rnd.nextDouble() * 0.12;
                b.phase = rnd.nextFloat() * 6f;
                b.rate = 0.9f + rnd.nextFloat() * 0.4f;
                b.life = 120 + rnd.nextInt(60);
                BIRDS.add(b);
            }
            level.playLocalSound(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, ModSounds.BIRDS.get(), SoundSource.AMBIENT, 1f,
                    0.9f + rnd.nextFloat() * 0.2f, false);
        }
        while (BIRDS.size() > 300) BIRDS.removeFirst();
    }

    static void birdsTick(ClientLevel level) {
        for (Iterator<Bird> it = BIRDS.iterator(); it.hasNext(); ) {
            Bird b = it.next();
            if (++b.age > b.life) {
                it.remove();
                continue;
            }
            b.x += b.vx;
            b.y += b.vy;
            b.z += b.vz;
            b.vy = Mth.lerp(0.04, b.vy, 0.04);                       // climbing, then levelling off
            b.phase += b.rate;
        }
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        MARKS.clear();
        LAST.clear();
        BIRDS.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || (MARKS.isEmpty() && BIRDS.isEmpty())) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        long now = System.currentTimeMillis();
        Vec3 cam = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        PoseStack.Pose pose = ps.last();
        for (ResourceLocation tex : new ResourceLocation[]{FOOT, TYRE, TRACK}) {
            VertexConsumer vc = null;
            for (Iterator<Mark> it = MARKS.iterator(); it.hasNext(); ) {
                Mark k = it.next();
                long age = now - k.born();
                if (age > k.life()) {
                    it.remove();
                    continue;
                }
                if (k.tex() != tex || (k.x() - cam.x) * (k.x() - cam.x) + (k.z() - cam.z) * (k.z() - cam.z) > 72 * 72) continue;
                if (vc == null) vc = buffers.getBuffer(RenderType.entityTranslucentCull(tex));
                float alpha = (age > k.life() - FADE ? (k.life() - age) / (float) FADE : 1f) * 0.85f;
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(k.x(), k.y() + 0.1, k.z()));
                mark(vc, m, pose, k, alpha, light);
            }
            if (vc != null) buffers.endBatch(RenderType.entityTranslucentCull(tex));
        }
        if (!BIRDS.isEmpty()) {
            VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
            for (Bird b : BIRDS) bird(vc, m, b, pt);
            buffers.endBatch(RenderType.debugQuads());
        }
        ps.popPose();
    }

    private static void mark(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose, Mark k, float alpha, int light) {
        double ax = k.fx() * k.hl(), az = k.fz() * k.hl();           // along
        double bx = -k.fz() * k.hw(), bz = k.fx() * k.hw();          // across
        float y = (float) k.y();
        double[][] pts = {{k.x() - ax - bx, k.z() - az - bz}, {k.x() - ax + bx, k.z() - az + bz},
                {k.x() + ax + bx, k.z() + az + bz}, {k.x() + ax - bx, k.z() + az - bz}};
        float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
        // both windings: seen from above whichever way the mark points
        int[] order = {0, 3, 2, 1, 0, 1, 2, 3};
        for (int i : order) {
            vc.addVertex(m, (float) pts[i][0], y, (float) pts[i][1])
                    .setColor(k.shade(), k.shade(), k.shade(), alpha)
                    .setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(pose, 0, 1, 0);
        }
    }

    /** A bird: two dark wings beating. */
    private static void bird(VertexConsumer vc, Matrix4f m, Bird b, float pt) {
        double x = b.x + b.vx * pt, y = b.y + b.vy * pt, z = b.z + b.vz * pt;
        double len = Math.sqrt(b.vx * b.vx + b.vz * b.vz) + 1e-6;
        double fx = b.vx / len, fz = b.vz / len, rx = -fz, rz = fx;
        float flap = Mth.sin(b.phase + pt * b.rate) * 0.22f;
        double span = 0.32, body = 0.09;
        for (int s = -1; s <= 1; s += 2) {
            double tx = x + rx * span * s, tz = z + rz * span * s, ty = y + flap;
            vc.addVertex(m, (float) (x - fx * body), (float) y, (float) (z - fz * body)).setColor(0.13f, 0.12f, 0.11f, 1f);
            vc.addVertex(m, (float) (x + fx * body), (float) y, (float) (z + fz * body)).setColor(0.13f, 0.12f, 0.11f, 1f);
            vc.addVertex(m, (float) (tx + fx * 0.02), (float) ty, (float) (tz + fz * 0.02)).setColor(0.18f, 0.17f, 0.15f, 1f);
            vc.addVertex(m, (float) (tx - fx * 0.1), (float) ty, (float) (tz - fz * 0.1)).setColor(0.18f, 0.17f, 0.15f, 1f);
        }
    }

    /** For scenes: how many marks and birds there are. */
    public static int marks() {
        return MARKS.size();
    }

    public static int birdCount() {
        return BIRDS.size();
    }
}
