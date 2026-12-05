package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * First-person pose for grenades: normally held low in the hand; while the pin is pulled the hand draws back and up
 * a little, ready to throw (the vanilla spear pose would lift the grenade into the middle of the view).
 */
public class GrenadeItemExtensions implements IClientItemExtensions {
    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float draw = 0f;
        if (player.isUsingItem() && player.getUseItem() == stack) {
            float held = stack.getUseDuration(player) - (player.getUseItemRemainingTicks() - partial + 1f);
            draw = Mth.clamp(held / 8f, 0f, 1f);
        }
        float sw = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        pose.translate(side * 0.56f, -0.52f + equip * -0.6f + draw * 0.12f + sw * 0.1f, -0.72f + draw * 0.18f - sw * 0.35f);
        pose.mulPose(Axis.XP.rotationDegrees(draw * 25f - sw * 40f));
        pose.mulPose(Axis.ZP.rotationDegrees(side * draw * -8f));
        return true;
    }
}
