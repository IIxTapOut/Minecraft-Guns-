package de.modernarms.gear;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Ghillie suit: worn in the leg slot, drapes over the whole body. Mobs notice you much later (see Gear#ghillieVisibility). */
public class GhillieSuitItem extends ArmorItem {
    public GhillieSuitItem(Holder<ArmorMaterial> material, Properties p) {
        super(material, Type.LEGGINGS, p);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.ghillie").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.modernarms.ghillie.shot").withStyle(ChatFormatting.DARK_GRAY));
    }
}
