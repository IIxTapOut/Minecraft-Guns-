package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.NationSoldierEntity;
import de.modernarms.nation.Nation;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

/** A nation's soldier: its nation's uniform (one look per role), the gun held in both hands. */
public class NationSoldierRenderer extends HumanoidMobRenderer<NationSoldierEntity, NationSoldierRenderer.Model> {
    private static final ResourceLocation[][] TEX = new ResourceLocation[Nation.values().length][MercenaryRole.values().length];

    static {
        for (Nation n : Nation.values())
            for (MercenaryRole r : MercenaryRole.values())
                TEX[n.ordinal()][r.ordinal()] = ModernArms.id("textures/entity/nation_" + n.id + "_" + r.id() + ".png");
    }

    public NationSoldierRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE_INNER_ARMOR)),
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE_OUTER_ARMOR)), ctx.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(NationSoldierEntity e) {
        return TEX[e.nation().ordinal()][e.role().ordinal()];
    }

    public static class Model extends HumanoidModel<NationSoldierEntity> {
        public Model(ModelPart root) {
            super(root);
        }

        @Override
        public void prepareMobModel(NationSoldierEntity e, float limbSwing, float limbSwingAmount, float partial) {
            rightArmPose = ArmPose.EMPTY;
            leftArmPose = ArmPose.EMPTY;
            if (e.gun() != null) rightArmPose = e.isAggressive() ? ArmPose.CROSSBOW_HOLD : ArmPose.ITEM;
            crouching = e.isCrouching();
            super.prepareMobModel(e, limbSwing, limbSwingAmount, partial);
        }
    }
}
