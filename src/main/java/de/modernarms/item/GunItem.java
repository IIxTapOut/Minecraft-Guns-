package de.modernarms.item;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.FireMode;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Locale;

public class GunItem extends Item {
    private final GunStats stats;

    public GunItem(Properties props, GunStats stats) {
        super(props);
        this.stats = stats;
    }

    /** Effective stats (data-pack overrides applied). */
    public GunStats stats() {
        return de.modernarms.gun.GunStatsManager.get(stats);
    }

    public static ItemAttributeModifiers createAttributes(GunStats s) {
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();
        if (s.moveSpeedPenalty() > 0) {
            b.add(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(ModernArms.id("gun_weight"), -s.moveSpeedPenalty(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                    EquipmentSlotGroup.MAINHAND);
        }
        return b.build();
    }

    /** A gun with a full magazine (creative tab). */
    public ItemStack createFull() {
        ItemStack stack = new ItemStack(this);
        GunData d = GunHelper.data(stack);
        GunHelper.setData(stack, d.withAmmo(GunHelper.capacity(stats(), d)));
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // right click = aim down sights, handled client side
        return InteractionResultHolder.fail(player.getItemInHand(hand));
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return false;
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        return true;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return false; // guns never wear out; the rounds left are shown as a number in the slot instead
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        GunData d = GunHelper.data(stack);
        return Math.round(13f * d.ammo() / Math.max(1, GunHelper.capacity(stats(), d)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        GunData d = GunHelper.data(stack);
        float f = (float) d.ammo() / Math.max(1, GunHelper.capacity(stats(), d));
        return Mth.hsvToRgb(f / 3f * 0.9f + 0.05f, 0.85f, 1f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        GunStats stats = stats();
        GunData d = GunHelper.data(stack);
        int cap = GunHelper.capacity(stats(), d);
        tip.add(Component.translatable("tooltip.modernarms.class." + stats.gunClass().name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.DARK_AQUA));
        tip.add(line("caliber", stats.caliber().display()));
        tip.add(line("ammo", d.ammo() + " / " + cap));
        if (d.ammoKind() != de.modernarms.gun.AmmoKind.BALL) {
            tip.add(Component.translatable("tooltip.modernarms.stat.ammo_kind").withStyle(ChatFormatting.GRAY).append(": ")
                    .append(Component.translatable("ammo_kind.modernarms." + d.ammoKind().key()).withStyle(ChatFormatting.BLUE)));
        }
        if (stats.gunClass() == de.modernarms.gun.GunClass.LAUNCHER) {
            // what the warhead does matters, not a bullet's numbers
            String w = stats.caliber().name().toLowerCase(Locale.ROOT);
            tip.add(Component.translatable("tooltip.modernarms.warhead." + w).withStyle(ChatFormatting.GOLD));
            tip.add(line("velocity", (int) stats.muzzleVelocity() + " m/s"));
            tip.add(line("range", (int) stats.effectiveRange() + " m"));
            if (stats.caliber() != de.modernarms.gun.Caliber.G40)
                tip.add(Component.translatable("tooltip.modernarms.backblast").withStyle(ChatFormatting.RED));
            if (stats.disposable())
                tip.add(Component.translatable("tooltip.modernarms.disposable").withStyle(ChatFormatting.GRAY));
        } else {
            String dmg = stats.pellets() > 1
                    ? stats.pellets() + " × " + fmt(GunHelper.damage(stats, d))
                    : fmt(GunHelper.damage(stats, d));
            tip.add(line("damage", dmg));
            tip.add(line("rpm", String.valueOf(stats.rpm())));
            tip.add(line("velocity", (int) stats.muzzleVelocity() + " m/s"));
            tip.add(line("range", (int) stats.effectiveRange() + " m"));
            tip.add(line("armor_pen", Math.round(stats.armorPenetration() * 100) + " %"));
        }
        MutableComponent modes = Component.empty();
        for (int i = 0; i < stats.fireModes().size(); i++) {
            FireMode m = stats.fireModes().get(i);
            if (i > 0) modes.append(" / ");
            MutableComponent c = Component.translatable("firemode.modernarms." + m.id());
            modes.append(m == d.fireMode() ? c.withStyle(ChatFormatting.YELLOW) : c.withStyle(ChatFormatting.GRAY));
        }
        tip.add(Component.translatable("tooltip.modernarms.stat.modes").withStyle(ChatFormatting.GRAY).append(": ").append(modes));
        if (!d.attachments().isEmpty()) {
            tip.add(Component.translatable("tooltip.modernarms.installed").withStyle(ChatFormatting.GREEN));
            for (AttachmentType t : d.attachments()) {
                tip.add(Component.literal("  • ").append(Component.translatable("item.modernarms." + t.id())).withStyle(ChatFormatting.GREEN));
            }
        }
        if (flag.hasShiftDown()) {
            MutableComponent slots = Component.empty();
            boolean first = true;
            for (AttachmentSlot s : stats.slots()) {
                if (!first) slots.append(", ");
                slots.append(Component.translatable("tooltip.modernarms.slot." + s.name().toLowerCase(Locale.ROOT)));
                first = false;
            }
            if (first) slots.append(Component.translatable("tooltip.modernarms.none"));
            tip.add(Component.translatable("tooltip.modernarms.slots").withStyle(ChatFormatting.DARK_GRAY).append(": ").append(slots));
            tip.add(Component.translatable("tooltip.modernarms.controls").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        } else {
            tip.add(Component.translatable("tooltip.modernarms.shift").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    private static Component line(String key, String value) {
        return Component.translatable("tooltip.modernarms.stat." + key).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(": " + value).withStyle(ChatFormatting.WHITE));
    }

    private static String fmt(float f) {
        return f == (int) f ? String.valueOf((int) f) : String.format(Locale.ROOT, "%.1f", f);
    }
}
