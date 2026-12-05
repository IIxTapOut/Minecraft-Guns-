package de.modernarms.supply;

import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Fires a red flare into the sky and calls in a supply drop about 20 blocks ahead, 20 seconds later. */
public class SignalFlareItem extends Item {
    public static final int DELAY = 400;

    public SignalFlareItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.canSeeSky(player.blockPosition().above())) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.modernarms.flare_sky"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel sl) {
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            rocket.set(DataComponents.FIREWORKS, new Fireworks(3, List.of(new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL,
                    IntList.of(0xE02020), IntList.of(0xFF8040), true, true))));
            sl.addFreshEntity(new FireworkRocketEntity(sl, player.getX(), player.getEyeY(), player.getZ(), rocket));
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z).normalize().scale(20);
            BlockPos target = BlockPos.containing(player.position().add(flat));
            SupplyDrops.schedule(sl, target, DELAY, false);
            player.getCooldowns().addCooldown(this, 1200);
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.signal_flare").withStyle(ChatFormatting.GRAY));
    }
}
