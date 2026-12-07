package de.modernarms.item;

import de.modernarms.entity.GrenadeEntity;
import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Hold use to pull the pin - from then on the fuse burns ("cooking"). Release to throw: the longer you held (up to
 * 0.75 s) the farther it flies; sneaking rolls it underhand. Hold too long and it goes off in your hand.
 */
public class GrenadeItem extends Item {
    private static final int USE = 72000;
    private static final int FULL_POWER_TICKS = 15;
    private final GrenadeEntity.Kind kind;
    private final int fuse;

    public GrenadeItem(Properties props, GrenadeEntity.Kind kind, int fuseTicks) {
        super(props);
        this.kind = kind;
        this.fuse = fuseTicks;
    }

    public GrenadeEntity.Kind kind() {
        return kind;
    }

    public int fuseTicks() {
        return fuse;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.GRENADE_PIN.get(), SoundSource.PLAYERS, 0.8f, 1f);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        int held = USE - remaining;
        if (!level.isClientSide && held >= fuse) {
            // cooked too long
            GrenadeEntity g = new GrenadeEntity(level, entity, kind, kind == GrenadeEntity.Kind.SMOKE ? 1 : 0);
            g.setPos(entity.getX(), entity.getY() + 1.0, entity.getZ());
            // smoke just drops at your feet and starts pouring; the others go off in the hand
            if (kind == GrenadeEntity.Kind.SMOKE) level.addFreshEntity(g);
            else g.detonate();
            entity.stopUsingItem();
            consume(entity, stack);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        int held = USE - timeLeft;
        if (held >= fuse) return;
        if (!level.isClientSide) {
            float power = Math.max(0.35f, Math.min(1f, held / (float) FULL_POWER_TICKS));
            boolean underhand = entity.isShiftKeyDown();
            float speed = (underhand ? 0.65f : 1.45f) * power;
            float pitch = underhand ? Math.max(entity.getXRot(), 10f) : entity.getXRot() - 8f;
            GrenadeEntity g = new GrenadeEntity(level, entity, kind, fuse - held);
            g.setPos(entity.getX(), entity.getEyeY() - (underhand ? 0.9 : 0.15), entity.getZ());
            g.shootFromRotation(entity, pitch, entity.getYRot(), 0f, speed, 0.8f);
            level.addFreshEntity(g);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS,
                    0.6f, 0.55f + level.random.nextFloat() * 0.1f);
            if (entity instanceof Player p) {
                p.awardStat(Stats.ITEM_USED.get(this));
                p.getCooldowns().addCooldown(this, 12);
            }
            consume(entity, stack);
        }
        entity.swing(entity.getUsedItemHand());
    }

    private static void consume(LivingEntity entity, ItemStack stack) {
        if (!(entity instanceof Player p && p.getAbilities().instabuild)) stack.shrink(1);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.modernarms.grenade." + kind.name().toLowerCase(java.util.Locale.ROOT))
                .withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.modernarms.grenade.use").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
