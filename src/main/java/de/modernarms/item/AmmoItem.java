package de.modernarms.item;

import de.modernarms.gun.Caliber;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class AmmoItem extends Item {
    private final Caliber caliber;

    public AmmoItem(Properties props, Caliber caliber) {
        super(props);
        this.caliber = caliber;
    }

    public Caliber caliber() {
        return caliber;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.modernarms.caliber", caliber.display()).withStyle(ChatFormatting.GRAY));
    }
}
