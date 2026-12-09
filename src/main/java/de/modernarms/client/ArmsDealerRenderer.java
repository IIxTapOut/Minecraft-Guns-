package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.dealer.ArmsDealerEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** The arms dealer: dark suit, open collar, sunglasses, a gold chain. */
public class ArmsDealerRenderer extends HumanoidMobRenderer<ArmsDealerEntity, HumanoidModel<ArmsDealerEntity>> {
    private static final ResourceLocation TEX = ModernArms.id("textures/entity/arms_dealer.png");

    public ArmsDealerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(ArmsDealerEntity e) {
        return TEX;
    }
}
