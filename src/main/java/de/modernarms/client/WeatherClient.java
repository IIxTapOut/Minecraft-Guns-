package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ClientConfig;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.world.WeatherEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Weather and night, as one sees it: fog on some mornings (dawn until a while after sunrise, not over dry land and
 * not in rain); sandstorms (rain over a desert or the badlands) as a thick sandy haze with blowing dust and wind; and
 * at night the mercenaries' flashlights - a pale cone from the head where they look, and a spot where it falls.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class WeatherClient {
    /** How near the fog closes in: morning fog, sandstorm. */
    public static final float MORNING_FAR = 36f, STORM_FAR = 20f;
    /** Mornings with fog (a share of all days, picked by the day). */
    public static final float FOGGY_DAYS = 0.6f;
    private static final float[] MORNING_COLOUR = {0.78f, 0.80f, 0.83f}, STORM_COLOUR = {0.86f, 0.71f, 0.49f};
    private static final Vector3f DUST = new Vector3f(0.95f, 0.82f, 0.60f);

    /** Smoothed strength (0..1) of the morning fog and of the sandstorm where the camera is. */
    static float morning, storm;

    private WeatherClient() {}

    /** Is the morning of this day a foggy one? */
    public static boolean foggyDay(long dayTime) {
        long day = Math.floorDiv(dayTime + 2000, 24000);
        long h = day * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        return (h & 0xFFFF) / 65536f < FOGGY_DAYS;
    }

    /** How much morning fog the time of day calls for: from 22500 thick by sunrise (0) until 1000, gone by 2500. */
    public static float morningAt(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        if (t >= 22500) return (t - 22500) / 1500f;
        if (t < 1000) return 1f;
        if (t < 2500) return 1f - (t - 1000) / 1500f;
        return 0f;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;
        float mTarget = 0f, sTarget = 0f;
        if (ClientConfig.atmosphere() && level.dimension() == Level.OVERWORLD) {
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            BlockPos at = BlockPos.containing(cam);
            boolean dry = WeatherEvents.dry(level.getBiome(at));
            float rain = level.getRainLevel(1f);
            if (dry) sTarget = rain;
            else if (rain < 0.2f && foggyDay(level.getDayTime()) && cam.y > level.getSeaLevel() - 8 && level.canSeeSky(at.above(2)))
                mTarget = morningAt(level.getDayTime()) * (1f - rain * 5f);
        }
        morning += (mTarget - morning) * 0.02f;
        storm += (sTarget - storm) * 0.03f;
        if (morning < 0.002f) morning = 0f;
        if (storm < 0.002f) storm = 0f;
        if (storm > 0.25f) dust(mc, level);
    }

    /** Blowing sand round the camera, and now and then the wind. */
    static void dust(Minecraft mc, ClientLevel level) {
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 w = WeatherEvents.wind(level);
        int n = (int) (storm * 40);
        for (int i = 0; i < n; i++) {
            double x = cam.x - w.x * 10 + (level.random.nextDouble() - 0.5) * 28;
            double y = cam.y - 2 + level.random.nextDouble() * 8;
            double z = cam.z - w.z * 10 + (level.random.nextDouble() - 0.5) * 28;
            level.addParticle(new DustParticleOptions(DUST, 0.8f + level.random.nextFloat() * 0.9f), x, y, z,
                    w.x * (5 + level.random.nextDouble() * 3), (level.random.nextDouble() - 0.4) * 0.6, w.z * (5 + level.random.nextDouble() * 3));
        }
        if (level.getGameTime() % 70 == 0)
            level.playLocalSound(cam.x, cam.y, cam.z, SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, 0.12f + storm * 0.2f, 0.55f + level.random.nextFloat() * 0.1f, false);
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog e) {
        // a diving mask: clear water, the view reaches much further
        if (e.getType() == FogType.WATER && Minecraft.getInstance().player != null && de.modernarms.gear.Diving.mask(Minecraft.getInstance().player)) {
            e.setFarPlaneDistance(e.getFarPlaneDistance() * 2.6f);
            e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(), -4f));
            e.setCanceled(true);
            return;
        }
        if (e.getType() != FogType.NONE || (morning <= 0f && storm <= 0f)) return;
        float far = e.getFarPlaneDistance(), near = e.getNearPlaneDistance();
        float f = far, n = near;
        if (morning > 0f) {
            f = Math.min(f, Mth.lerp(morning, far, MORNING_FAR));
            n = Math.min(n, Mth.lerp(morning, near, -8f));
        }
        if (storm > 0f) {
            f = Math.min(f, Mth.lerp(storm, far, STORM_FAR));
            n = Math.min(n, Mth.lerp(storm, near, -4f));
        }
        e.setFarPlaneDistance(f);
        e.setNearPlaneDistance(n);
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void colour(ViewportEvent.ComputeFogColor e) {
        float r = e.getRed(), g = e.getGreen(), b = e.getBlue();
        if (morning > 0f) {
            float k = morning * 0.55f;
            r = Mth.lerp(k, r, MORNING_COLOUR[0]);
            g = Mth.lerp(k, g, MORNING_COLOUR[1]);
            b = Mth.lerp(k, b, MORNING_COLOUR[2]);
        }
        if (storm > 0f) {
            float k = storm * 0.92f;
            r = Mth.lerp(k, r, STORM_COLOUR[0]);
            g = Mth.lerp(k, g, STORM_COLOUR[1]);
            b = Mth.lerp(k, b, STORM_COLOUR[2]);
        }
        e.setRed(r);
        e.setGreen(g);
        e.setBlue(b);
    }

    // ------------------------------------------------------------------ flashlights

    public static final double LIGHT_RANGE = 14, LIGHT_SEEN = 96;

    @SubscribeEvent
    public static void flashlights(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !ClientConfig.atmosphere() || !WeatherEvents.night(level)) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        for (MercenaryEntity merc : level.getEntitiesOfClass(MercenaryEntity.class, new net.minecraft.world.phys.AABB(cam, cam).inflate(LIGHT_SEEN))) {
            if (!merc.isAlive() || merc.isInvisible() || merc.isPassenger()) continue;
            Vec3 eye = merc.getEyePosition(pt);
            Vec3 dir = Vec3.directionFromRotation(Mth.lerp(pt, merc.xRotO, merc.getXRot()) + 12f, Mth.rotLerp(pt, merc.yHeadRotO, merc.yHeadRot));
            Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 from = eye.add(dir.scale(0.45)).add(right.scale(0.22)).add(0, -0.25, 0);
            BlockHitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(LIGHT_RANGE)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, merc));
            Vec3 to = hit.getType() == HitResult.Type.MISS ? from.add(dir.scale(LIGHT_RANGE)) : hit.getLocation();
            if (vc == null) vc = buffers.getBuffer(RenderType.lightning());
            cone(vc, m, from, to, dir);
            if (hit.getType() != HitResult.Type.MISS) spot(vc, m, hit, (float) (0.6 + from.distanceTo(to) * 0.16));
        }
        if (vc != null) buffers.endBatch(RenderType.lightning());
        ps.popPose();
    }

    /** A soft cone of light: bright at the lamp, fading out at the far end. */
    static void cone(VertexConsumer vc, Matrix4f m, Vec3 from, Vec3 to, Vec3 dir) {
        double len = from.distanceTo(to);
        float radius = (float) (0.15 + len * 0.17);
        Vec3 u = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = dir.cross(u).normalize();
        int seg = 12;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 p0 = to.add(u.scale(Math.cos(a0) * radius)).add(v.scale(Math.sin(a0) * radius));
            Vec3 p1 = to.add(u.scale(Math.cos(a1) * radius)).add(v.scale(Math.sin(a1) * radius));
            quad(vc, m, from, 0.22f, p1, p0);
        }
    }

    /** The patch of light where it falls. */
    static void spot(VertexConsumer vc, Matrix4f m, BlockHitResult hit, float r) {
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        Vec3 c = hit.getLocation().add(n.scale(0.02));
        Vec3 u = n.cross(Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = n.cross(u).normalize();
        int seg = 10;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            quad(vc, m, c, 0.3f, c.add(u.scale(Math.cos(a1) * r)).add(v.scale(Math.sin(a1) * r)), c.add(u.scale(Math.cos(a0) * r)).add(v.scale(Math.sin(a0) * r)));
        }
    }

    /** A triangle (as a quad with the tip twice), seen from both sides. */
    static void quad(VertexConsumer vc, Matrix4f m, Vec3 tip, float alpha, Vec3 a, Vec3 b) {
        vertex(vc, m, tip, alpha);
        vertex(vc, m, tip, alpha);
        vertex(vc, m, a, 0f);
        vertex(vc, m, b, 0f);
        vertex(vc, m, tip, alpha);
        vertex(vc, m, tip, alpha);
        vertex(vc, m, b, 0f);
        vertex(vc, m, a, 0f);
    }

    static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, float alpha) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(1f, 0.95f, 0.78f, alpha);
    }
}
