package de.modernarms.gear;

import de.modernarms.menu.BackpackMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

import java.util.List;

/** Field pack: 27 slots, opened with right click. Carried anywhere in the inventory it shows on your back. */
public class BackpackItem extends Item {
    public BackpackItem(Properties p) {
        super(p.stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            int slot = hand == InteractionHand.MAIN_HAND ? sp.getInventory().selected : 40;
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new BackpackMenu(id, inv, st, slot), st.getHoverName()),
                    buf -> buf.writeVarInt(slot));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER,
                    player.getSoundSource(), 0.8f, 0.9f);
        }
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        ItemContainerContents c = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        long used = c.nonEmptyStream().count();
        tip.add(Component.translatable("tooltip.modernarms.backpack", used, BackpackMenu.SIZE).withStyle(ChatFormatting.GRAY));
        c.nonEmptyStream().limit(5).forEach(s -> tip.add(Component.literal("  " + s.getCount() + "× ")
                .append(s.getHoverName()).withStyle(ChatFormatting.DARK_GRAY)));
    }
}
