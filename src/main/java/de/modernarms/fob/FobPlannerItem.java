package de.modernarms.fob;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Base planner: stand where the main gate is to go and look into the base, right-click to survey the site
 * (an outline shows the fence line, the airfield to come and the margin where the ground is blended into the
 * terrain), right-click again on the same spot to found the base. Sneak + right-click cancels.
 */
public class FobPlannerItem extends Item {
    public FobPlannerItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) FobManager.plannerUsed(sp, player.isSecondaryUseActive());
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.fob_planner").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
