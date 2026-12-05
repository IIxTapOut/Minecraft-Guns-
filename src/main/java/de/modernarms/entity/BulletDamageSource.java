package de.modernarms.entity;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** Damage source that carries the armour penetration value of the round. */
public class BulletDamageSource extends DamageSource {
    private final float armorPenetration;
    private final boolean armorPiercing;

    public BulletDamageSource(Holder<DamageType> type, Entity bullet, @Nullable Entity shooter, float armorPenetration) {
        this(type, bullet, shooter, armorPenetration, false);
    }

    public BulletDamageSource(Holder<DamageType> type, Entity bullet, @Nullable Entity shooter, float armorPenetration, boolean armorPiercing) {
        super(type, bullet, shooter);
        this.armorPenetration = armorPenetration;
        this.armorPiercing = armorPiercing;
    }

    /** Fired with AP ammunition (gets through ballistic plates more often). */
    public boolean armorPiercing() {
        return armorPiercing;
    }

    public float armorPenetration() {
        return armorPenetration;
    }
}
