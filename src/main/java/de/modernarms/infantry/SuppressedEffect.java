package de.modernarms.infantry;

import de.modernarms.ModernArms;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Pinned down by close fire: each level slows the step by 8% and widens the spread of one's own shots
 * (see {@link Infantry#spreadFactor}); the screen edges darken for a player.
 */
public class SuppressedEffect extends MobEffect {
    public SuppressedEffect() {
        super(MobEffectCategory.HARMFUL, 0x5A5A48);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, ModernArms.id("suppressed"), -0.08,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
