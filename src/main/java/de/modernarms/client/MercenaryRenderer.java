package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

public class MercenaryRenderer extends HumanoidMobRenderer<MercenaryEntity, MercenaryRenderer.Model> {
    private static final ResourceLocation[] TEX = new ResourceLocation[de.modernarms.entity.MercenaryRole.values().length];

    static {
        for (var r : de.modernarms.entity.MercenaryRole.values()) {
            TEX[r.ordinal()] = ModernArms.id("textures/entity/mercenary" + (r == de.modernarms.entity.MercenaryRole.RIFLEMAN ? "" : "_" + r.id()) + ".png");
        }
    }

    public MercenaryRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE_INNER_ARMOR)),
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE_OUTER_ARMOR)), ctx.getModelManager()));
    }

    /** Crouched: drawn lower, like a sneaking player. */
    @Override
    public net.minecraft.world.phys.Vec3 getRenderOffset(MercenaryEntity e, float pt) {
        return e.isCrouching() ? new net.minecraft.world.phys.Vec3(0, -0.125, 0) : super.getRenderOffset(e, pt);
    }

    @Override
    public ResourceLocation getTextureLocation(MercenaryEntity e) {
        return TEX[e.role().ordinal()];
    }

    /** Holds the gun with both hands, shouldered while in a fight. */
    public static class Model extends HumanoidModel<MercenaryEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void prepareMobModel(MercenaryEntity e, float limbSwing, float limbSwingAmount, float partial) {
            rightArmPose = ArmPose.EMPTY;
            leftArmPose = ArmPose.EMPTY;
            if (e.gun() != null) rightArmPose = e.isAggressive() ? ArmPose.CROSSBOW_HOLD : ArmPose.ITEM;
            crouching = e.isCrouching();
            super.prepareMobModel(e, limbSwing, limbSwingAmount, partial);
        }
    }
}
