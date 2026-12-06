package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import de.modernarms.ModernArms;
import de.modernarms.gear.Gear;
import de.modernarms.registry.ModItems;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Draws worn gear over a humanoid: ghillie suit, magazine pouches, backpack and the night vision goggles. */
public class GearLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    public static final ModelLayerLocation GEAR = new ModelLayerLocation(ModernArms.id("gear"), "main");
    public static final ModelLayerLocation GHILLIE = new ModelLayerLocation(ModernArms.id("ghillie"), "main");
    private static final ResourceLocation GEAR_TEX = ModernArms.id("textures/entity/gear.png");
    private static final ResourceLocation GHILLIE_TEX = ModernArms.id("textures/entity/ghillie.png");
    /** Goggles flipped up onto the helmet. */
    private static final float NVG_UP = -1.45f;

    private final ModelPart nvg, strap, pouches, backpack;
    private final HumanoidModel<T> ghillie;

    public GearLayer(RenderLayerParent<T, M> parent, EntityModelSet models) {
        super(parent);
        ModelPart root = models.bakeLayer(GEAR);
        nvg = root.getChild("nvg");
        strap = root.getChild("strap");
        pouches = root.getChild("pouches");
        backpack = root.getChild("backpack");
        ghillie = new HumanoidModel<>(models.bakeLayer(GHILLIE));
    }

    public static LayerDefinition ghillieMesh() {
        return LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(1.2f), 0f), 64, 32);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T e, float limbSwing, float limbAmount, float pt,
                       float age, float headYaw, float headPitch) {
        if (e.isInvisible()) return;
        M parent = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(e, 0f);
        if (Gear.ghillie(e)) {
            parent.copyPropertiesTo(ghillie);
            ghillie.setAllVisible(true);
            ghillie.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(GHILLIE_TEX)), light, overlay);
        }
        // (fetched after the ghillie's: asking for another render type ends the previous buffer)
        var gearBuf = buffers.getBuffer(RenderType.entityCutoutNoCull(GEAR_TEX));
        if (Gear.pouches(e)) {
            pose.pushPose();
            parent.body.translateAndRotate(pose);
            pouches.render(pose, gearBuf, light, overlay);
            pose.popPose();
        }
        if (e instanceof Player p && Gear.carriesBackpack(p)) {
            pose.pushPose();
            parent.body.translateAndRotate(pose);
            backpack.render(pose, gearBuf, light, overlay);
            pose.popPose();
        }
        if (Gear.hasNvg(e)) {
            pose.pushPose();
            parent.head.translateAndRotate(pose);
            nvg.xRot = Gear.nvgOn(e) ? 0f : NVG_UP;
            nvg.render(pose, gearBuf, light, overlay);
            if (e.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.NIGHT_VISION_GOGGLES.get())) strap.render(pose, gearBuf, light, overlay);
            pose.popPose();
        }
    }
}
