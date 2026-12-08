package de.modernarms.vehicle;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Paint kit: repaints a land vehicle in the field. Sneak + use in the air picks the scheme; right-click a vehicle paints
 * it (one use of the kit).
 */
public class PaintKitItem extends Item {
    public PaintKitItem(Properties p) {
        super(p);
    }

    public static Camo scheme(ItemStack st) {
        CustomData d = st.get(DataComponents.CUSTOM_DATA);
        Camo c = d == null ? Camo.NATO : Camo.of(d.copyTag().getString("Camo"));
        return c == Camo.STANDARD && (d == null || !d.copyTag().contains("Camo")) ? Camo.NATO : c;
    }

    public static void setScheme(ItemStack st, Camo c) {
        CompoundTag t = new CompoundTag();
        t.putString("Camo", c.name());
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive()) return InteractionResultHolder.pass(st);
        if (!level.isClientSide) {
            Camo next = scheme(st).next();
            setScheme(st, next);
            player.displayClientMessage(Component.translatable("message.modernarms.paint_kit.scheme", Component.translatable(next.key()))
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    /** Paints the vehicle (server side); true if it took the paint. */
    public static boolean paint(VehicleEntity v, Player player, ItemStack st, InteractionHand hand) {
        if (!v.paintable()) {
            player.displayClientMessage(Component.translatable("message.modernarms.paint_kit.cannot").withStyle(ChatFormatting.RED), true);
            return false;
        }
        Camo c = scheme(st);
        if (v.camo() == c) {
            player.displayClientMessage(Component.translatable("message.modernarms.paint_kit.same").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        v.setCamo(c);
        v.level().playSound(null, v.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 0.8f, 1.2f);
        if (!player.getAbilities().instabuild) st.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND
                ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        player.displayClientMessage(Component.translatable("message.modernarms.vehicle.painted", Component.translatable(c.key()))
                .withStyle(ChatFormatting.GREEN), true);
        return true;
    }

    @Override
    public Component getName(ItemStack st) {
        return Component.translatable(getDescriptionId(st)).append(" (").append(Component.translatable(scheme(st).key())).append(")");
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.paint_kit").withStyle(ChatFormatting.GRAY));
    }
}
