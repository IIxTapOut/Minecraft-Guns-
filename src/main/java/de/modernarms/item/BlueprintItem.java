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

/**
 * Weapon blueprint: once it has been in a player's bag (or is read with a right-click) the guns and vehicles it covers
 * are unlocked for that player for good. The item stays, to hand on or copy (the copy recipe hands it back).
 */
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
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
                                                                      net.minecraft.world.InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && !de.modernarms.gun.Blueprints.learn(sp, blueprint))
            sp.displayClientMessage(Component.translatable("message.modernarms.blueprint.already").withStyle(ChatFormatting.GRAY), true);
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.blueprint.for").withStyle(ChatFormatting.GRAY));
        for (String gun : blueprint.guns()) {
            Item item = BuiltInRegistries.ITEM.get(ModernArms.id(gun));
            tip.add(Component.literal(" • ").append(item.getDescription()).withStyle(ChatFormatting.BLUE));
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            boolean known = de.modernarms.gun.Blueprints.clientKnows(blueprint);
            tip.add(Component.translatable(known ? "tooltip.modernarms.blueprint.known" : "tooltip.modernarms.blueprint.unknown")
                    .withStyle(known ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        }
        tip.add(Component.translatable("tooltip.modernarms.blueprint.kept").withStyle(ChatFormatting.DARK_GRAY));
    }
}
