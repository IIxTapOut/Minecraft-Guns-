package de.modernarms.registry;

import de.modernarms.ModernArms;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> REGISTER = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ModernArms.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = REGISTER.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.modernarms"))
            .icon(() -> new ItemStack(ModItems.GUNS.get("ak47").get()))
            .displayItems((params, out) -> {
                out.accept(ModItems.GUNSMITH_TABLE);
                out.accept(ModItems.RELOADING_PRESS);
                out.accept(ModItems.SANDBAGS);
                out.accept(ModItems.BARRACKS);
                out.accept(ModItems.FOB_PLANNER);
                out.accept(ModItems.OUTPOST_PLANNER);
                ModItems.FOB_BLOCKS.forEach(out::accept);
                ModItems.DECO_ITEMS.forEach(out::accept);
                out.accept(ModItems.FACILITY_LAMP);
                out.accept(ModItems.EMERGENCY_GENERATOR);
                out.accept(ModItems.KEYCARD);
                out.accept(ModItems.INTEL_FILE);
                out.accept(ModItems.DRONE_TERMINAL);
                out.accept(ModItems.FPV_CONTROLLER);
                out.accept(ModItems.BASE_COMMAND);
                out.accept(ModItems.FLAG);
                out.accept(ModItems.RADIO);
                out.accept(ModItems.BARBED_WIRE);
                out.accept(ModItems.CLAYMORE);
                out.accept(ModItems.AT_MINE);
                out.accept(ModItems.C4);
                out.accept(ModItems.DETONATOR);
                out.accept(ModItems.SUPPLY_CRATE);
                out.accept(ModItems.AMMO_CRATE);
                out.accept(ModItems.SIGNAL_FLARE);
                out.accept(ModItems.BALLISTIC_HELMET);
                out.accept(ModItems.PLATE_CARRIER);
                out.accept(ModItems.BALLISTIC_PLATE);
                out.accept(ModItems.AMMO_POUCHES);
                out.accept(ModItems.NIGHT_VISION_GOGGLES);
                out.accept(ModItems.BINOCULARS);
                out.accept(ModItems.MILITARY_MAP);
                out.accept(ModItems.FIELD_MANUAL);
                out.accept(ModItems.GHILLIE_SUIT);
                out.accept(ModItems.PARACHUTE);
                out.accept(ModItems.DIVING_MASK);
                out.accept(ModItems.OXYGEN_TANK);
                out.accept(ModItems.SWIM_FINS);
                out.accept(ModItems.BACKPACK);
                out.accept(ModItems.BANDAGE);
                out.accept(ModItems.MEDKIT);
                ModItems.GUNS.values().forEach(g -> out.accept(g.get().createFull()));
                ModItems.AMMO_KINDS.values().forEach(m -> m.values().forEach(out::accept));
                ModItems.CASINGS.values().forEach(out::accept);
                ModItems.ATTACHMENTS.values().forEach(out::accept);
                out.accept(ModItems.FRAG_GRENADE);
                out.accept(ModItems.FLASHBANG);
                out.accept(ModItems.SMOKE_GRENADE);
                out.accept(ModItems.ILLUM_GRENADE);
                out.accept(ModItems.INCENDIARY_GRENADE);
                out.accept(ModItems.MERCENARY_SPAWN_EGG);
                ModItems.PARTS.forEach(out::accept);
                ModItems.BLUEPRINTS.values().forEach(out::accept);
                out.accept(ModItems.REFINERY);
                out.accept(ModItems.JERRY_CAN);
                out.accept(de.modernarms.vehicle.JerryCanItem.full());
                out.accept(ModItems.TOOLKIT);
                out.accept(ModItems.PAINT_KIT);
                out.accept(ModItems.ENGINE);
                out.accept(ModItems.WHEEL);
                out.accept(ModItems.ARMOR_PLATE);
                out.accept(ModItems.TRACK_SEGMENT);
                out.accept(ModItems.CANNON_BARREL);
                out.accept(ModItems.GRENADE_40MM);
                out.accept(ModItems.TANK_SHELL_AP);
                out.accept(ModItems.TANK_SHELL_HE);
                out.accept(ModItems.AUTOCANNON_25MM);
                out.accept(ModItems.ATGM_MISSILE);
                out.accept(ModItems.HELLFIRE_MISSILE);
                out.accept(ModItems.AAM_MISSILE);
                out.accept(ModItems.AIRCRAFT_BOMB);
                out.accept(ModItems.SMOKE_CANISTER);
                out.accept(ModItems.ARTILLERY_ROCKET);
                out.accept(ModItems.TACTICAL_MISSILE);
                out.accept(ModItems.CRUISE_MISSILE);
                out.accept(ModItems.ROTOR_BLADE);
                out.accept(ModItems.JET_ENGINE);
                out.accept(ModItems.AUTOCANNON_30MM);
                out.accept(ModItems.AUTOCANNON_35MM);
                out.accept(ModItems.AUTOCANNON_40MM);
                out.accept(ModItems.HOWITZER_SHELL_105);
                out.accept(ModItems.ARTILLERY_SHELL_155);
                out.accept(ModItems.ROCKET_70MM);
                out.accept(ModItems.DECOY_FLARE);
                out.accept(ModItems.MORTAR_SHELL);
                out.accept(ModItems.MORTAR_SMOKE);
                out.accept(ModItems.MORTAR_FLARE);
                ModItems.VEHICLES.values().forEach(out::accept);
                ModItems.UPGRADES.values().forEach(out::accept);
            })
            .build());

    private ModTabs() {}
}
