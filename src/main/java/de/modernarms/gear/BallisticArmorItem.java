package de.modernarms.gear;

import de.modernarms.ModernArms;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.List;

/** Ballistic helmet / plate carrier. The bullet protection itself lives in {@link BallisticProtection}. */
public class BallisticArmorItem extends ArmorItem {
    private final float speedPenalty;
    private ItemAttributeModifiers modifiers;

    public BallisticArmorItem(Holder<ArmorMaterial> material, Type type, Properties props, float speedPenalty) {
        super(material, type, props);
        this.speedPenalty = speedPenalty;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        if (modifiers == null) {
            ItemAttributeModifiers base = super.getDefaultAttributeModifiers();
            modifiers = speedPenalty <= 0 ? base : base.withModifierAdded(Attributes.MOVEMENT_SPEED,
                    new AttributeModifier(ModernArms.id("armor.weight." + getType().getName()), -speedPenalty,
                            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), EquipmentSlotGroup.bySlot(getEquipmentSlot()));
        }
        return modifiers;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        String key = getType() == Type.HELMET ? "helmet" : "carrier";
        tip.add(Component.translatable("tooltip.modernarms.ballistic." + key).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.modernarms.ballistic.ap").withStyle(ChatFormatting.DARK_GRAY));
        int bits = Gear.bits(stack);
        if ((bits & Gear.NVG) != 0) tip.add(Component.literal("+ ").append(Component.translatable("item.modernarms.night_vision_goggles"))
                .withStyle(ChatFormatting.DARK_GREEN));
        if ((bits & Gear.POUCHES) != 0) tip.add(Component.literal("+ ").append(Component.translatable("item.modernarms.ammo_pouches"))
                .withStyle(ChatFormatting.DARK_GREEN));
    }
}
