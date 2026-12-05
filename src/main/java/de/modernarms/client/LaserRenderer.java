package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Visible laser: a bright red dot where the gun points (for everyone holding a gun with a laser), plus a faint beam
 * for other players' lasers so you can see who is aiming at you.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class LaserRenderer {
    private static final double RANGE = 96.0;

    private LaserRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = ps.last().pose();
        for (Player p : level.players()) {
            if (p.isSpectator() || p.distanceToSqr(cam) > 128 * 128) continue;
            var held = p.getMainHandItem();
            if (GunHelper.stats(held) == null || !GunHelper.data(held).has(AttachmentType.LASER)) continue;
            boolean self = p == mc.player;
            // the local player's dot would just sit on the crosshair while aiming: only show it from the hip
            if (self && mc.options.getCameraType() == CameraType.FIRST_PERSON && ClientGunState.aim(partial) > 0.6f) continue;
            Vec3 eye = p.getEyePosition(partial);
            Vec3 dir = p.getViewVector(partial);
            Vec3 end = eye.add(dir.scale(RANGE));
            BlockHitResult bh = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            Vec3 hit = bh.getType() == HitResult.Type.MISS ? null : bh.getLocation();
            Vec3 limit = hit != null ? hit : end;
            EntityHitResult eh = ProjectileUtil.getEntityHitResult(level, p, eye, limit,
                    new AABB(eye, limit).inflate(1.0), en -> en != p && !en.isSpectator() && en.isPickable(), 0f);
            if (eh != null) hit = eh.getLocation();
            if (vc == null) vc = buffers.getBuffer(RenderType.lightning());
            if (hit != null) {
                Vec3 n = cam.subtract(hit).normalize();
                dot(vc, m, hit.add(n.scale(0.02)), cam, 0.035f + (float) hit.distanceTo(cam) * 0.0015f);
            }
            if (!self) {
                Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
                Vec3 from = eye.add(dir.scale(0.9)).add(right.scale(0.2)).add(0, -0.2, 0);
                beam(vc, m, from, hit != null ? hit : end, cam);
            }
        }
        if (vc != null) buffers.endBatch(RenderType.lightning());
        ps.popPose();
    }

    private static void dot(VertexConsumer vc, Matrix4f m, Vec3 c, Vec3 cam, float r) {
        Vec3 view = c.subtract(cam).normalize();
        Vec3 u = view.cross(Math.abs(view.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 v = view.cross(u).normalize();
        for (float[] layer : new float[][]{{1f, 1f, 0.15f, 0.15f, 1f}, {2.6f, 1f, 0.05f, 0.05f, 0.35f}}) {
            Vec3 a = u.scale(r * layer[0]), b = v.scale(r * layer[0]);
            Vec3[] q = {c.subtract(a).subtract(b), c.add(a).subtract(b), c.add(a).add(b), c.subtract(a).add(b)};
            for (int i = 0; i < 4; i++) {
                vc.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(layer[1], layer[2], layer[3], layer[4]);
            }
            for (int i = 3; i >= 0; i--) {
                vc.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(layer[1], layer[2], layer[3], layer[4]);
            }
        }
    }

    private static void beam(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 cam) {
        Vec3 d = b.subtract(a);
        Vec3 side = d.cross(cam.subtract(a)).normalize().scale(0.008);
        Vec3[] q = {a.subtract(side), a.add(side), b.add(side), b.subtract(side)};
        float[] alpha = {0.35f, 0.35f, 0.05f, 0.05f};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(1f, 0.1f, 0.1f, alpha[i]);
        }
        for (int i = 3; i >= 0; i--) {
            vc.addVertex(m, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(1f, 0.1f, 0.1f, alpha[i]);
        }
    }
}
