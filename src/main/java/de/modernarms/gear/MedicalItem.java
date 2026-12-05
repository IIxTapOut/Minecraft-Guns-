package de.modernarms.gear;

import de.modernarms.registry.ModGear;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** Bandage / medkit: takes a moment to apply (you walk slowly meanwhile), then heals and stops bleeding. */
public class MedicalItem extends Item {
    private final float heal;
    private final int useTicks;
    private final boolean full;

    public MedicalItem(Properties props, float heal, int useTicks, boolean full) {
        super(props);
        this.heal = heal;
        this.useTicks = useTicks;
        this.full = full;
    }

    public static boolean needsTreatment(LivingEntity e, boolean full) {
        return e.getHealth() < e.getMaxHealth() || e.hasEffect(ModGear.BLEEDING)
                || (full && (e.hasEffect(MobEffects.POISON) || e.hasEffect(MobEffects.WITHER)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!needsTreatment(player, full)) return InteractionResultHolder.fail(stack);
        player.startUsingItem(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8f, 1.1f);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!level.isClientSide) {
            treat(user);
            if (user instanceof net.minecraft.server.level.ServerPlayer sp) {
                net.minecraft.advancements.CriteriaTriggers.CONSUME_ITEM.trigger(sp, stack);
            }
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1f, 0.9f);
            if (user instanceof Player p) {
                p.getCooldowns().addCooldown(this, 20);
                if (!p.getAbilities().instabuild) stack.shrink(1);
            } else {
                stack.shrink(1);
            }
        }
        return stack;
    }

    /** Applies the treatment (public for tests and future medic NPCs). */
    public void treat(LivingEntity user) {
        user.heal(heal);
        user.removeEffect(ModGear.BLEEDING);
        if (full) {
            user.removeEffect(MobEffects.POISON);
            user.removeEffect(MobEffects.WITHER);
            user.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0));
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return useTicks;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms." + (full ? "medkit" : "bandage"), (int) heal / 2, useTicks / 20.0)
                .withStyle(ChatFormatting.GRAY));
    }
}
