package de.modernarms.item;

import de.modernarms.ModernArms;
import de.modernarms.gun.Blueprint;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Weapon blueprint: needed in the recipe of the guns it covers and handed back after crafting. */
public class BlueprintItem extends Item {
    private final Blueprint blueprint;

    public BlueprintItem(Properties props, Blueprint blueprint) {
        super(props);
        this.blueprint = blueprint;
    }

    public Blueprint blueprint() {
        return blueprint;
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return stack.copyWithCount(1);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.blueprint.for").withStyle(ChatFormatting.GRAY));
        for (String gun : blueprint.guns()) {
            Item item = BuiltInRegistries.ITEM.get(ModernArms.id(gun));
            tip.add(Component.literal(" • ").append(item.getDescription()).withStyle(ChatFormatting.BLUE));
        }
        tip.add(Component.translatable("tooltip.modernarms.blueprint.kept").withStyle(ChatFormatting.DARK_GRAY));
    }
}
