package de.modernarms.entity;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** Damage source that carries the armour penetration value of the round. */
public class BulletDamageSource extends DamageSource {
    private final float armorPenetration;

    public BulletDamageSource(Holder<DamageType> type, Entity bullet, @Nullable Entity shooter, float armorPenetration) {
        super(type, bullet, shooter);
        this.armorPenetration = armorPenetration;
    }

    public float armorPenetration() {
        return armorPenetration;
    }
}
