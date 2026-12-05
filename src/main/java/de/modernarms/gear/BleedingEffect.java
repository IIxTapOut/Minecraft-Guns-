package de.modernarms.gear;

import de.modernarms.ModernArms;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** Loses half a heart every two seconds (faster at higher levels) until bandaged. */
public class BleedingEffect extends MobEffect {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, ModernArms.id("bleeding"));

    public BleedingEffect() {
        super(MobEffectCategory.HARMFUL, 0x8A0E0E);
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        var type = entity.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE);
        entity.hurt(new DamageSource(type), 1.0f);
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        int interval = 40 >> amplifier;
        return interval <= 0 || duration % interval == 0;
    }
}
