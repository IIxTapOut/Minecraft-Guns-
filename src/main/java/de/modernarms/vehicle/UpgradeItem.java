package de.modernarms.vehicle;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A vehicle modification kit; installed by right-clicking a matching vehicle. */
public class UpgradeItem extends Item {
    public final VehicleUpgrade upgrade;

    public UpgradeItem(Properties p, VehicleUpgrade upgrade) {
        super(p);
        this.upgrade = upgrade;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.upgrade.for",
                Component.translatable("item.modernarms." + upgrade.type.itemId())).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.modernarms.upgrade." + upgrade.itemId).withStyle(ChatFormatting.DARK_GREEN));
    }
}
