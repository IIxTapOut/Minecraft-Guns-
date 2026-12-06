package de.modernarms.map;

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
 * Military map case: right-click (or the map key while it is anywhere in the inventory) opens the map. The land
 * shows wherever you, or your drone, have been; markers come from the server (see {@link MapIntel}).
 */
public class MilitaryMapItem extends Item {
    public MilitaryMapItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) de.modernarms.client.map.MapClient.open();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.military_map").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
