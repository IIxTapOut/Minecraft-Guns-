package de.modernarms.explosive;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Radio detonator: sets off all of its owner's C4 charges within range, one after the other in quick order. */
public class DetonatorItem extends Item {
    public static final double RANGE = 256;

    public DetonatorItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack st = p.getItemInHand(hand);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.8f, 1.6f);
        p.getCooldowns().addCooldown(this, 10);
        if (level instanceof ServerLevel sl) {
            var charges = C4Entity.charges(sl, p.getUUID(), p.position(), RANGE);
            if (charges.isEmpty()) p.displayClientMessage(Component.translatable("message.modernarms.detonator.none"), true);
            else {
                p.displayClientMessage(Component.translatable("message.modernarms.detonator.fired", charges.size()), true);
                for (C4Entity c : charges) c.detonate(sl);
            }
        }
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.detonator", (int) RANGE).withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
