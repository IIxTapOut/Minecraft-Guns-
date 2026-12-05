package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.modernarms.entity.GrenadeEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

/** Renders the grenade's 3D item model, tumbling while it flies and lying on its side when it rests. */
public class GrenadeRenderer extends EntityRenderer<GrenadeEntity> {
    private final ItemRenderer items;

    public GrenadeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.items = ctx.getItemRenderer();
        this.shadowRadius = 0.12f;
    }

    @Override
    public void render(GrenadeEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.translate(0, 0.08, 0);
        ps.scale(0.6f, 0.6f, 0.6f);
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(partial, e.yRotO, e.getYRot())));
        ps.mulPose(Axis.XP.rotationDegrees(e.spin(partial)));
        items.renderStatic(e.getItem(), ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, ps, buf, e.level(), e.getId());
        ps.popPose();
        super.render(e, yaw, partial, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(GrenadeEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
