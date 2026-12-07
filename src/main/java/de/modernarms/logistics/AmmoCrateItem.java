package de.modernarms.logistics;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** The crate as an item: shows how much is left in it (a freshly made one is full). */
public class AmmoCrateItem extends BlockItem {
    public AmmoCrateItem(Block block, Properties props) {
        super(block, props);
    }

    public static int supplies(ItemStack stack) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data == null || !data.contains("Supplies")) return AmmoCrateBlockEntity.MAX;
        return data.copyTag().getInt("Supplies");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.modernarms.ammo_crate.stock", supplies(stack), AmmoCrateBlockEntity.MAX)
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.modernarms.ammo_crate.use").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
