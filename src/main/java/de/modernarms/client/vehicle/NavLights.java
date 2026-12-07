package de.modernarms.client.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ModernArms;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Position lights of aircraft while their engines run: red on the left, green on the right, white at the tail, a red
 * beacon blinking on top and white strobes flashing at the wingtips. They glow, so they stand out at night and are
 * only faint in daylight.
 */
final class NavLights {
    private NavLights() {}

    private static final ResourceLocation GLOW = ModernArms.id("textures/misc/nav_glow.png");
    private static final float[] RED = {1f, 0.12f, 0.08f}, GREEN = {0.15f, 1f, 0.3f}, WHITE = {1f, 1f, 0.95f};

    static boolean has(VehicleType t) {
        return (t.aircraft || t.fixedWing) && !t.handheld;
    }

    /** Draws the lights; the pose stands at the vehicle's origin, upright (before its yaw and tilt). */
    static void render(VehicleEntity v, float yaw, float pitch, float roll, float pt, PoseStack pose, MultiBufferSource buffers) {
        if (!has(v.type) || !(v.type.aircraft ? v.rotor > 0.05f : v.engineRunning())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // bright by day they would only look like white specks: dim them with the light around the aircraft
        BlockPos at = v.blockPosition();
        int sky = Math.max(0, mc.level.getBrightness(LightLayer.SKY, at) - mc.level.getSkyDarken());
        int block = mc.level.getBrightness(LightLayer.BLOCK, at);
        float day = Math.max(sky, block) / 15f;
        float power = 1f - 0.75f * day;
        VehicleType t = v.type;
        double half, wingY, wingZ;
        if (t.fixedWing) {
            half = t.span / 2 * 0.97;
            wingY = t.exhaust != null ? t.exhaust.y + 0.1 : t.height * 0.4;
            wingZ = -t.length * 0.12;
        } else {
            half = t.width / 2 + 0.05;
            wingY = t.height * 0.45;
            wingZ = t.length * 0.1;
        }
        float size = (float) Math.max(0.3, t.scale * 0.36);
        long time = v.level().getGameTime();
        float ticks = time + pt + (v.getId() % 20);
        VertexConsumer vc = buffers.getBuffer(RenderType.eyes(GLOW));
        dot(vc, pose, v, yaw, pitch, roll, new Vec3(-half, wingY, wingZ), RED, size, power);
        dot(vc, pose, v, yaw, pitch, roll, new Vec3(half, wingY, wingZ), GREEN, size, power);
        dot(vc, pose, v, yaw, pitch, roll, new Vec3(0, t.height * 0.55, -t.length / 2 - 0.05), WHITE, size * 0.8f, power);
        // beacon: a red pulse about once a second, top and bottom of the fuselage
        float beat = ticks % 20f;
        if (beat < 4f) {
            float b = power * (1f - beat / 4f);
            dot(vc, pose, v, yaw, pitch, roll, new Vec3(0, t.height + 0.02, 0), RED, size * 1.1f, b);
            dot(vc, pose, v, yaw, pitch, roll, new Vec3(0, 0.05, 0), RED, size * 1.1f, b);
        }
        // strobes: a double flash at the wingtips every second and a half
        float flash = ticks % 30f;
        if (flash < 1.2f || (flash > 3f && flash < 4.2f)) {
            dot(vc, pose, v, yaw, pitch, roll, new Vec3(-half, wingY, wingZ - 0.1), WHITE, size * 1.6f, power);
            dot(vc, pose, v, yaw, pitch, roll, new Vec3(half, wingY, wingZ - 0.1), WHITE, size * 1.6f, power);
        }
    }

    private static void dot(VertexConsumer vc, PoseStack pose, VehicleEntity v, float yaw, float pitch, float roll, Vec3 design,
                            float[] rgb, float size, float power) {
        Vec3 o = VehicleEntity.rotate(VehicleEntity.pitchAndRoll(design, pitch, roll), yaw);
        pose.pushPose();
        pose.translate(o.x, o.y, o.z);
        Quaternionf cam = Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        pose.mulPose(cam);
        Matrix4f m = pose.last().pose();
        float r = rgb[0] * power, g = rgb[1] * power, b = rgb[2] * power;
        float[][] c = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (float[] k : c)
            vc.addVertex(m, k[0] * size, k[1] * size, 0).setColor(r, g, b, 1f).setUv(k[2], k[3])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 1, 0);
        pose.popPose();
    }

}
