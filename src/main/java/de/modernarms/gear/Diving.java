package de.modernarms.gear;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

/**
 * Diving gear. The mask: a clear view under water (the client's fog reaches much further). The oxygen tank: under
 * water you breathe from it instead of holding your breath - six minutes of air, filled again at the surface (about a
 * minute from empty). The fins: much faster swimming, clumsy on land.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Diving {
    /** Seconds of air in a full tank; seconds of air refilled per second at the surface. */
    public static final int TANK = 360, REFILL = 6;

    private Diving() {}

    public static boolean mask(Player p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.DIVING_MASK.get());
    }

    public static int air(ItemStack tank) {
        CustomData cd = tank.get(DataComponents.CUSTOM_DATA);
        return cd == null || !cd.copyTag().contains("air") ? TANK : cd.copyTag().getInt("air");
    }

    public static void setAir(ItemStack tank, int air) {
        CompoundTag t = tank.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        t.putInt("air", Mth.clamp(air, 0, TANK));
        tank.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && p.tickCount % 20 == 0) breathe(p);
    }

    /** One second with the tank on: breathing from it under water, filling it at the surface. */
    public static void breathe(ServerPlayer p) {
        ItemStack tank = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!tank.is(ModItems.OXYGEN_TANK.get())) return;
        int air = air(tank);
        if (p.level().getFluidState(net.minecraft.core.BlockPos.containing(p.getEyePosition())).is(net.minecraft.tags.FluidTags.WATER)) {
            if (air > 0) {
                p.setAirSupply(p.getMaxAirSupply());
                setAir(tank, air - 1);
                if (air - 1 == 30) p.displayClientMessage(Component.translatable("message.modernarms.diving.low").withStyle(ChatFormatting.GOLD), true);
                if (air - 1 == 0) p.displayClientMessage(Component.translatable("message.modernarms.diving.empty").withStyle(ChatFormatting.RED), true);
                if (p.getRandom().nextInt(3) == 0)
                    p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.PLAYERS, 0.3f, 1.4f);
            }
        } else if (air < TANK) setAir(tank, air + REFILL);
    }

    /** Mask (helmet) and fins (boots): plain pieces of the diving material; the fins with their swimming. */
    public static ArmorItem mask(Holder<ArmorMaterial> m, ArmorItem.Properties p) {
        return new ArmorItem(m, ArmorItem.Type.HELMET, p) {
            @Override
            public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag f) {
                tip.add(Component.translatable("tooltip.modernarms.diving_mask").withStyle(ChatFormatting.GRAY));
            }
        };
    }

    public static ArmorItem fins(Holder<ArmorMaterial> m, ArmorItem.Properties p) {
        return new ArmorItem(m, ArmorItem.Type.BOOTS, p.attributes(ItemAttributeModifiers.builder()
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, new AttributeModifier(ModernArms.id("fins_water"), 0.75, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.FEET)
                .add(Attributes.MOVEMENT_SPEED, new AttributeModifier(ModernArms.id("fins_land"), -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                        EquipmentSlotGroup.FEET)
                .add(Attributes.ARMOR, new AttributeModifier(ModernArms.id("fins_armor"), 1, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.FEET).build())) {
            @Override
            public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag f) {
                tip.add(Component.translatable("tooltip.modernarms.swim_fins").withStyle(ChatFormatting.GRAY));
            }
        };
    }

    /** The oxygen tank: worn on the back (chest slot), its air shown as a bar. */
    public static class Tank extends ArmorItem {
        public Tank(Holder<ArmorMaterial> m, Properties p) {
            super(m, Type.CHESTPLATE, p);
        }

        @Override
        public boolean isBarVisible(ItemStack st) {
            return air(st) < TANK;
        }

        @Override
        public int getBarWidth(ItemStack st) {
            return Math.round(13f * air(st) / TANK);
        }

        @Override
        public int getBarColor(ItemStack st) {
            return 0x4FB3E8;
        }

        @Override
        public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag f) {
            int a = air(st);
            tip.add(Component.translatable("tooltip.modernarms.oxygen_tank", a / 60, String.format("%02d", a % 60)).withStyle(ChatFormatting.AQUA));
            tip.add(Component.translatable("tooltip.modernarms.oxygen_tank.use").withStyle(ChatFormatting.GRAY));
        }
    }
}
