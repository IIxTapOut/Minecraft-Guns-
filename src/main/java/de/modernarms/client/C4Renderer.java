package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import de.modernarms.explosive.C4Entity;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The charge's item model lying flat against the surface it sticks to; on a vehicle it moves and turns with the hull. */
public class C4Renderer extends EntityRenderer<C4Entity> {
    private final ItemRenderer items;
    private ItemStack stack;

    public C4Renderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.items = ctx.getItemRenderer();
        this.shadowRadius = 0f;
    }

    @Override
    public void render(C4Entity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        if (stack == null) stack = new ItemStack(ModItems.C4.get());
        VehicleEntity v = e.vehicle();
        float hullYaw = 0f;
        ps.pushPose();
        if (v != null) {
            // follow the hull exactly this frame rather than the charge's own (a tick behind) position
            hullYaw = Mth.rotLerp(partial, v.yRotO, v.getYRot());
            Vec3 hull = new Vec3(Mth.lerp(partial, v.xo, v.getX()), Mth.lerp(partial, v.yo, v.getY()), Mth.lerp(partial, v.zo, v.getZ()));
            Vec3 at = hull.add(VehicleEntity.rotate(e.offset(), hullYaw));
            Vec3 self = new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            Vec3 d = at.subtract(self);
            ps.translate(d.x, d.y, d.z);
        }
        Vec3 n = e.normal(hullYaw);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), n.toVector3f().normalize()));
        // along the hull, the brick lies lengthways
        if (v != null && Math.abs(n.y) > 0.5) ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-hullYaw));
        // (the item renderer centres the model by -0.5 on every axis: lift it so its underside sits on the surface)
        ps.translate(0, 0.5, 0);
        items.renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, ps, buf, e.level(), e.getId());
        ps.popPose();
        super.render(e, yaw, partial, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(C4Entity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
