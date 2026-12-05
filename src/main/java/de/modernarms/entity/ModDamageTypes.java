package de.modernarms.entity;

import de.modernarms.ModernArms;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

public final class ModDamageTypes {
    public static final ResourceKey<DamageType> BULLET = ResourceKey.create(Registries.DAMAGE_TYPE, ModernArms.id("bullet"));
    public static final ResourceKey<DamageType> SHRAPNEL = ResourceKey.create(Registries.DAMAGE_TYPE, ModernArms.id("shrapnel"));
    public static final ResourceKey<DamageType> HEADSHOT = ResourceKey.create(Registries.DAMAGE_TYPE, ModernArms.id("headshot"));

    public static final ResourceKey<DamageType> BACKBLAST = ResourceKey.create(Registries.DAMAGE_TYPE, ModernArms.id("backblast"));
    public static final ResourceKey<DamageType> RUN_OVER = ResourceKey.create(Registries.DAMAGE_TYPE, ModernArms.id("run_over"));

    private ModDamageTypes() {}
}
