package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.modernarms.entity.BulletEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Only tracer rounds are visible: a glowing streak behind the projectile that always faces the camera. */
public class BulletRenderer extends EntityRenderer<BulletEntity> {
    public BulletRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(BulletEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        if (!e.isTracer() || e.tickCount < 1) return;
        Vec3 v = e.getDeltaMovement();
        double len = Math.min(v.length() * 0.8, 14.0);
        if (len < 0.05) return;
        Vec3 dir = v.normalize();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 pos = e.getPosition(partial);
        Vec3 toCam = cam.subtract(pos).normalize();
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1e-6) return;
        double dist = cam.distanceTo(pos);
        // keep it visible far away: width grows with distance, like a real tracer's glow
        side = side.normalize().scale(0.025 + dist * 0.0012);
        Vec3 tail = dir.scale(-len);
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        // core (bright) and glow (wider, fainter)
        quad(vc, m, side, tail, 1.0f, 0.42f, 0.12f, 0.95f);
        quad(vc, m, side.scale(2.6), tail.scale(0.9), 0.9f, 0.12f, 0.02f, 0.4f);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 side, Vec3 tail, float r, float g, float b, float a) {
        // head is at the entity origin, the tail fades out
        vc.addVertex(m, (float) side.x, (float) side.y, (float) side.z).setColor(r, g, b, a);
        vc.addVertex(m, (float) -side.x, (float) -side.y, (float) -side.z).setColor(r, g, b, a);
        vc.addVertex(m, (float) (tail.x - side.x * 0.3), (float) (tail.y - side.y * 0.3), (float) (tail.z - side.z * 0.3)).setColor(r, g * 0.6f, b * 0.4f, 0f);
        vc.addVertex(m, (float) (tail.x + side.x * 0.3), (float) (tail.y + side.y * 0.3), (float) (tail.z + side.z * 0.3)).setColor(r, g * 0.6f, b * 0.4f, 0f);
        // back side so it is visible from both sides regardless of winding
        vc.addVertex(m, (float) (tail.x + side.x * 0.3), (float) (tail.y + side.y * 0.3), (float) (tail.z + side.z * 0.3)).setColor(r, g * 0.6f, b * 0.4f, 0f);
        vc.addVertex(m, (float) (tail.x - side.x * 0.3), (float) (tail.y - side.y * 0.3), (float) (tail.z - side.z * 0.3)).setColor(r, g * 0.6f, b * 0.4f, 0f);
        vc.addVertex(m, (float) -side.x, (float) -side.y, (float) -side.z).setColor(r, g, b, a);
        vc.addVertex(m, (float) side.x, (float) side.y, (float) side.z).setColor(r, g, b, a);
    }

    @Override
    public ResourceLocation getTextureLocation(BulletEntity e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
