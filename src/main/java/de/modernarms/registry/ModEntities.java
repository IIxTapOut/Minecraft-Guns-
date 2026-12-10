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
                    .ridingOffset(-0.6f) // (sit in a seat like a player does, not half a block above it)
                    .clientTrackingRange(10)
                    .build("mercenary"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.entity.NationSoldierEntity>> NATION_SOLDIER = REGISTER.register("nation_soldier",
            () -> EntityType.Builder.<de.modernarms.entity.NationSoldierEntity>of(de.modernarms.entity.NationSoldierEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("nation_soldier"));
    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.dealer.ArmsDealerEntity>> ARMS_DEALER = REGISTER.register("arms_dealer",
            () -> EntityType.Builder.<de.modernarms.dealer.ArmsDealerEntity>of(de.modernarms.dealer.ArmsDealerEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("arms_dealer"));
    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.entity.SoldierEntity>> SOLDIER = REGISTER.register("soldier",
            () -> EntityType.Builder.<de.modernarms.entity.SoldierEntity>of(de.modernarms.entity.SoldierEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .eyeHeight(1.62f)
                    .ridingOffset(-0.6f) // (sit in a seat like a player does, not half a block above it)
                    .clientTrackingRange(10)
                    .build("soldier"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.entity.SeatEntity>> SEAT = REGISTER.register("seat",
            () -> EntityType.Builder.<de.modernarms.entity.SeatEntity>of(de.modernarms.entity.SeatEntity::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f)
                    .clientTrackingRange(8)
                    .noSave()
                    .build("seat"));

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

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.silo.CruiseMissileEntity>> CRUISE_MISSILE = REGISTER.register("cruise_missile",
            () -> EntityType.Builder.<de.modernarms.silo.CruiseMissileEntity>of(de.modernarms.silo.CruiseMissileEntity::new, MobCategory.MISC)
                    .sized(0.8f, 0.8f)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .build("cruise_missile"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.vehicle.ShellEntity>> SHELL = REGISTER.register("shell",
            () -> EntityType.Builder.<de.modernarms.vehicle.ShellEntity>of(de.modernarms.vehicle.ShellEntity::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("shell"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.explosive.C4Entity>> C4 = REGISTER.register("c4",
            () -> EntityType.Builder.<de.modernarms.explosive.C4Entity>of(de.modernarms.explosive.C4Entity::new, MobCategory.MISC)
                    .sized(0.4f, 0.25f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .build("c4"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.vehicle.SmokeScreenEntity>> SMOKE_SCREEN = REGISTER.register("smoke_screen",
            () -> EntityType.Builder.<de.modernarms.vehicle.SmokeScreenEntity>of(de.modernarms.vehicle.SmokeScreenEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .clientTrackingRange(10)
                    .updateInterval(10)
                    .noSave()
                    .build("smoke_screen"));

    public static final DeferredHolder<EntityType<?>, EntityType<de.modernarms.vehicle.IllumFlareEntity>> ILLUM_FLARE = REGISTER.register("illumination_flare",
            () -> EntityType.Builder.<de.modernarms.vehicle.IllumFlareEntity>of(de.modernarms.vehicle.IllumFlareEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .clientTrackingRange(12)
                    .updateInterval(4)
                    .noSave()
                    .build("illumination_flare"));

    public static final java.util.Map<de.modernarms.vehicle.VehicleType, DeferredHolder<EntityType<?>, EntityType<de.modernarms.vehicle.VehicleEntity>>> VEHICLES =
            new java.util.EnumMap<>(de.modernarms.vehicle.VehicleType.class);

    static {
        for (de.modernarms.vehicle.VehicleType t : de.modernarms.vehicle.VehicleType.values()) {
            VEHICLES.put(t, REGISTER.register(t.id, () -> EntityType.Builder.<de.modernarms.vehicle.VehicleEntity>of(
                            (type, level) -> new de.modernarms.vehicle.VehicleEntity(type, level, t), MobCategory.MISC)
                    .sized(t.width, t.height)
                    .clientTrackingRange(t.aircraft ? 16 : 10)
                    .updateInterval(t.aircraft ? 1 : 2)
                    .build(t.id)));
        }
    }

    private ModEntities() {}
}
