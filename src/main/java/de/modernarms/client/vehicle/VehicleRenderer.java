package de.modernarms.client.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.client.model.VehicleModels;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Draws a vehicle from its generated mesh (see tools/gen_vehicles.py): hull tilted to the terrain, turret and gun
 * aimed, wheels spinning and steering, upgrade parts shown only when installed.
 */
public class VehicleRenderer extends EntityRenderer<VehicleEntity> {
    public static final ModelLayerLocation JEEP = new ModelLayerLocation(ModernArms.id("jeep"), "main");

    private final VehicleType type;
    private final ModelPart root, turret, gun;
    private final ModelPart[] wheels;
    /** Parts that are only drawn in some configurations. */
    private final List<Toggle> toggles = new ArrayList<>();
    private final ResourceLocation texture;

    private record Toggle(ModelPart part, Predicate<VehicleEntity> visible) {}

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(JEEP, VehicleModels::jeep);
    }

    public VehicleRenderer(EntityRendererProvider.Context ctx, VehicleType type) {
        super(ctx);
        this.type = type;
        this.shadowRadius = type.width * 0.55f;
        this.texture = ModernArms.id("textures/entity/vehicle/" + type.id + ".png");
        ModelPart mesh = ctx.bakeLayer(JEEP);
        root = mesh.getChild("root");
        turret = root.getChild("turret");
        gun = turret.getChild("gun");
        wheels = new ModelPart[]{root.getChild("wheel_fl"), root.getChild("wheel_fr"), root.getChild("wheel_rl"), root.getChild("wheel_rr")};
        for (VehicleUpgrade u : VehicleUpgrade.values()) {
            if (u.type != type) continue;
            for (String name : u.parts) {
                ModelPart p = find(name);
                if (p != null) toggles.add(new Toggle(p, v -> v.has(u)));
            }
        }
        ModelPart mg = find("alt_mg");
        if (mg != null) toggles.add(new Toggle(mg, v -> v.currentWeapon() == VehicleWeapon.HMG));
    }

    private ModelPart find(String name) {
        if (root.hasChild(name)) return root.getChild(name);
        if (gun.hasChild(name)) return gun.getChild(name);
        if (turret.hasChild(name)) return turret.getChild(name);
        return null;
    }

    @Override
    public void render(VehicleEntity v, float entityYaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        // glide over the block steps instead of jumping up 1/2 block at a time
        double y = Mth.lerp(pt, v.yOld, v.getY());
        double vy = Mth.lerp(pt, v.prevVisualY, v.visualY);
        if (Math.abs(vy - y) < 2.5) pose.translate(0, vy - y, 0);
        float yaw = Mth.rotLerp(pt, v.yRotO, v.getYRot());
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        float pitch = Mth.lerp(pt, v.prevTiltPitch, v.tiltPitch);
        float roll = Mth.lerp(pt, v.prevTiltRoll, v.tiltRoll);
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        int hurt = v.hurtTicks();
        if (hurt > 0) pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin((hurt - pt) * 2.2f) * hurt * 0.12f));
        pose.scale(-0.5f, -0.5f, 0.5f); // mesh units are 1/32 block, ModelPart works in 1/16

        float turretYaw = Mth.rotLerp(pt, v.prevTurretYaw, v.turretYaw);
        turret.yRot = Mth.wrapDegrees(turretYaw - yaw) * Mth.DEG_TO_RAD;
        gun.xRot = -Mth.lerp(pt, v.prevGunPitch, v.gunPitch) * Mth.DEG_TO_RAD;
        float spin = Mth.lerp(pt, v.prevWheelSpin, v.wheelSpin) * Mth.DEG_TO_RAD;
        float steer = Mth.lerp(pt, v.prevSteer, v.steer) * Mth.DEG_TO_RAD;
        for (int i = 0; i < wheels.length; i++) {
            wheels[i].xRot = -spin;
            wheels[i].yRot = i < 2 ? steer : 0f;
        }
        for (Toggle t : toggles) t.part.visible = t.visible.test(v);

        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(hurt > 4));
        root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, overlay);
        pose.popPose();
        super.render(v, entityYaw, pt, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(VehicleEntity v) {
        return texture;
    }
}
