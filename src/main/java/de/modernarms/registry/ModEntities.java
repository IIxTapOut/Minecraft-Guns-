package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> REGISTER = DeferredRegister.create(Registries.ENTITY_TYPE, ModernArms.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.entity.GrenadeEntity>> GRENADE = REGISTER.register("grenade",
            () -> EntityType.Builder.<de.modernarms.entity.GrenadeEntity>of(de.modernarms.entity.GrenadeEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("grenade"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.entity.MercenaryEntity>> MERCENARY = REGISTER.register("mercenary",
            () -> EntityType.Builder.<de.modernarms.entity.MercenaryEntity>of(de.modernarms.entity.MercenaryEntity::new, MobCategory.MONSTER)
                    .sized(0.6f, 1.95f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("mercenary"));

    public static final DeferredHolder<EntityType<?>, EntityType<BulletEntity>> BULLET = REGISTER.register("bullet",
            () -> EntityType.Builder.<BulletEntity>of(BulletEntity::new, MobCategory.MISC)
                    .sized(0.1f, 0.1f)
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .noSave()
                    .noSummon()
                    .build("bullet"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.supply.SupplyDropEntity>> SUPPLY_DROP = REGISTER.register("supply_drop",
            () -> EntityType.Builder.<de.modernarms.supply.SupplyDropEntity>of(de.modernarms.supply.SupplyDropEntity::new, MobCategory.MISC)
                    .sized(0.98f, 0.98f)
                    .clientTrackingRange(16)
                    .updateInterval(2)
                    .build("supply_drop"));

    private ModEntities() {}
}
