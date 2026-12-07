package de.modernarms.gear;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Carried anywhere in the inventory, it opens with the jump key in mid-air (or a right-click with it in hand). It
 * also lets you jump out of a helicopter in flight. Each landing costs a point of durability.
 */
public class ParachuteItem extends Item {
    public ParachuteItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack st = p.getItemInHand(hand);
        if (!Parachute.canOpen(p)) return InteractionResultHolder.pass(st);
        Parachute.open(p);
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.parachute").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
