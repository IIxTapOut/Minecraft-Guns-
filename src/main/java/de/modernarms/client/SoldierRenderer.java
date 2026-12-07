package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

/** Recruited soldiers: a uniform per role, the gun shouldered in a fight. */
public class SoldierRenderer extends HumanoidMobRenderer<SoldierEntity, SoldierRenderer.Model> {
    private static final ResourceLocation[] TEX = new ResourceLocation[SoldierRole.values().length];

    static {
        for (SoldierRole r : SoldierRole.values()) TEX[r.ordinal()] = ModernArms.id("textures/entity/soldier_" + r.id() + ".png");
    }

    public SoldierRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE_INNER_ARMOR)),
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE_OUTER_ARMOR)), ctx.getModelManager()));
    }

    /** Crouched: drawn lower, like a sneaking player. */
    @Override
    public net.minecraft.world.phys.Vec3 getRenderOffset(SoldierEntity e, float pt) {
        return e.isCrouching() ? new net.minecraft.world.phys.Vec3(0, -0.125, 0) : super.getRenderOffset(e, pt);
    }

    /** Down wounded: lying on his back on the ground. */
    @Override
    protected void setupRotations(SoldierEntity e, com.mojang.blaze3d.vertex.PoseStack pose, float bob, float bodyYaw, float pt, float scale) {
        super.setupRotations(e, pose, bob, bodyYaw, pt, scale);
        if (e.wounded() && e.deathTime <= 0) {
            pose.translate(0f, 0.15f, 0f);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90f));
        }
    }

    @Override
    public ResourceLocation getTextureLocation(SoldierEntity e) {
        return TEX[e.role().ordinal()];
    }

    public static class Model extends HumanoidModel<SoldierEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void prepareMobModel(SoldierEntity e, float limbSwing, float limbSwingAmount, float partial) {
            rightArmPose = ArmPose.EMPTY;
            leftArmPose = ArmPose.EMPTY;
            if (e.gun() != null) rightArmPose = e.isAggressive() ? ArmPose.CROSSBOW_HOLD : ArmPose.ITEM;
            crouching = e.isCrouching();
            super.prepareMobModel(e, limbSwing, limbSwingAmount, partial);
            if (e.wounded()) {
                // lying still on his back, not crawling
                swimAmount = 0f;
                rightArmPose = ArmPose.EMPTY;
            }
        }
    }
}
