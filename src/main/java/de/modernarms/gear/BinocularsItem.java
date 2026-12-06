package de.modernarms.gear;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** Binoculars: 6x magnification with a laser rangefinder; left click while looking through them marks the target. */
public class BinocularsItem extends Item {
    public static final float ZOOM = 6f;
    public static final double RANGE = 320;

    public BinocularsItem(Properties p) {
        super(p);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPYGLASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.playSound(SoundEvents.SPYGLASS_USE, 1f, 0.8f);
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity e, int timeLeft) {
        e.playSound(SoundEvents.SPYGLASS_STOP_USING, 1f, 0.8f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.binoculars").withStyle(ChatFormatting.GRAY));
    }

    public static boolean using(LivingEntity e) {
        return e.isUsingItem() && e.getUseItem().getItem() instanceof BinocularsItem;
    }
}
