package de.modernarms.silo;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A cruise missile for the base's silo: loaded at the launch console (with it in hand, right-click the console). */
public class CruiseMissileItem extends Item {
    public CruiseMissileItem(Properties p) {
        super(p);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.cruise_missile").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.modernarms.cruise_missile.range", SiloBlockEntity.MIN_RANGE, SiloBlockEntity.MAX_RANGE)
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
