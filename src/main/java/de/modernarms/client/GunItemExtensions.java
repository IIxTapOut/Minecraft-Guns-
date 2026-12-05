package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunClass;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.GunHelper;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** First person hip / aim-down-sights / recoil / reload transforms and third person arm pose. */
public class GunItemExtensions implements IClientItemExtensions {
    /** Hand position while aiming: the model sight line is centred on screen. */
    public static float ADS_X = 0.0f, ADS_Y = 0.0f, ADS_Z = -0.62f;
    /** Hip position of the sight point (long guns / pistols). */
    public static float HIP_X = 0.27f, HIP_Y = -0.20f, HIP_Z = -0.66f;
    public static float PISTOL_HIP_X = 0.24f, PISTOL_HIP_Y = -0.17f, PISTOL_HIP_Z = -0.58f;

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        if (hand != InteractionHand.MAIN_HAND) return null;
        return HumanoidModel.ArmPose.CROSSBOW_HOLD;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        GunStats st = GunHelper.stats(stack);
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        boolean mainHand = player.getMainHandItem() == stack;
        float a = mainHand ? ClientGunHandler.ease(ClientGunState.aim(partial)) : 0f;

        float adsY = ADS_Y, adsZ = ADS_Z;
        if (st != null) {
            GunData d = GunHelper.data(stack);
            GunModelInfo.Info info = GunModelInfo.get(st.id());
            if (d.has(AttachmentType.VARIABLE_SCOPE)) {
                adsY -= info.varY();
                adsZ -= info.varZ();
            } else if (d.has(AttachmentType.ACOG)) {
                adsY -= info.acogY();
                adsZ -= info.acogZ();
            } else if (d.has(AttachmentType.RED_DOT)) {
                adsY -= info.redDotY();
                adsZ -= info.redDotZ();
            }
        }
        boolean pistol = st != null && st.gunClass() == GunClass.PISTOL;
        float hx = pistol ? PISTOL_HIP_X : HIP_X, hy = pistol ? PISTOL_HIP_Y : HIP_Y, hz = pistol ? PISTOL_HIP_Z : HIP_Z;
        float x = Mth.lerp(a, side * hx, ADS_X);
        float y = Mth.lerp(a, hy, adsY) + equip * -0.6f;
        float z = Mth.lerp(a, hz, adsZ);
        pose.translate(x, y, z);
        // at the hip the muzzle converges slightly towards the crosshair
        pose.mulPose(Axis.YP.rotationDegrees(side * 4f * (1f - a)));
        pose.mulPose(Axis.XP.rotationDegrees(1.5f * (1f - a)));

        if (!mainHand) return true;

        // sprint: gun lowered and angled
        if (player.isSprinting() && a < 0.01f) {
            pose.translate(-side * 0.08f, -0.05f, 0.05f);
            pose.mulPose(Axis.YP.rotationDegrees(side * 40f));
            pose.mulPose(Axis.XP.rotationDegrees(-12f));
        }

        // recoil kick
        float k = ClientGunState.kick(partial);
        if (k > 0) {
            float strength = st != null && st.gunClass() == GunClass.SNIPER ? 1.6f : 1f;
            pose.translate(0, k * 0.015f * strength, k * 0.09f * strength);
            pose.mulPose(Axis.XP.rotationDegrees(k * 6f * strength * (1f - 0.5f * a)));
        }

        // reload: bring the weapon towards the middle and roll it so the magazine well / loading port faces the
        // support hand and stays in view
        float r = ClientGunState.reloadProgress(partial);
        if (r > 0) {
            float t = Mth.sin(Mth.clamp(r, 0f, 1f) * Mth.PI);
            float tilt = Math.min(1f, t * 2.2f);
            pose.translate(-side * 0.12f * tilt, 0.03f * tilt, 0.06f * tilt);
            pose.mulPose(Axis.YP.rotationDegrees(side * 12f * tilt));
            pose.mulPose(Axis.ZP.rotationDegrees(-side * 30f * tilt));
            pose.mulPose(Axis.XP.rotationDegrees(10f * tilt));
        }
        return true;
    }
}
