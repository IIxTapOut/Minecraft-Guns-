package de.modernarms.fob;

import net.minecraft.ChatFormatting;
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
 * Outpost planner: stand where the entrance of an outpost is to go, look in, right-click to survey (an outline shows
 * the ground it takes), right-click again on the same spot to build it - paid from the inventory. Sneak + right-click
 * cancels. Needs a founded base, far enough away from it and from the other outposts.
 */
public class OutpostPlannerItem extends Item {
    public OutpostPlannerItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) Outposts.plannerUsed(sp, player.isSecondaryUseActive());
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.outpost_planner").withStyle(ChatFormatting.GRAY));
    }
}
