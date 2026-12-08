package de.modernarms.vehicle;

import de.modernarms.registry.ModItems;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Field modifications. Each one is a craftable kit that is installed by right-clicking the vehicle, is visible on the
 * model (the listed model parts are only drawn while it is installed) and changes how the vehicle plays.
 * Sneak-right-click with a toolkit removes the most recent one again. Some kits (searchlight, smoke launcher,
 * camouflage net) fit several vehicles.
 */
public enum VehicleUpgrade {
    /** Steel door plates, armoured windscreen frame and a gun shield: stops rifle fire, protects the crew, a bit slower. */
    JEEP_ARMOR(VehicleType.JEEP, 0, "jeep_armor_kit", List.of("upg_armor", "upg_shield"), 40f, 0.6f, 0.7f),
    /** Mk 19 automatic grenade launcher replaces the .50 on the ring mount. */
    JEEP_GRENADE_LAUNCHER(VehicleType.JEEP, 1, "grenade_launcher_mount", List.of("alt_gl")),
    /** Roof searchlight (toggle with the flashlight key): lights up the road ahead at night. */
    JEEP_SEARCHLIGHT(VehicleType.JEEP, 2, "searchlight", List.of("upg_light")),
    /** Jerry can rack on the tailgate: +40 litres range. */
    JEEP_FUEL_RACK(VehicleType.JEEP, 3, "fuel_rack", List.of("upg_fuel")),
    /** Bull bar: harder rams, no crash damage, clears leaves out of the way. */
    JEEP_BULLBAR(VehicleType.JEEP, 4, "bullbar", List.of("upg_bullbar")),

    /** Explosive reactive armour bricks on skirts, glacis and turret: shells and missiles lose most of their punch. */
    TANK_ERA(VehicleType.TANK, 0, "era_kit", List.of("upg_era", "upg_era_t"), 80f, 0f, 0.75f),
    /** Remote weapon station with a .50 cal on the turret roof: a second machine gun against infantry and light vehicles. */
    TANK_RWS(VehicleType.TANK, 1, "rws_mount", List.of("upg_rws")),
    /** Smoke grenade dischargers (smoke key): a screen in front of the turret breaks enemy line of sight. */
    TANK_SMOKE(VehicleType.TANK, 2, "smoke_launcher", List.of("upg_smoke")),
    /** Camouflage net: standing still or crawling, the crew is spotted much later. */
    TANK_CAMO(VehicleType.TANK, 3, "camo_net", List.of("upg_camo", "upg_camo_t")),
    /** Uprated power pack with extra air filters: faster and quicker off the mark, but thirstier. */
    TANK_ENGINE(VehicleType.TANK, 4, "power_pack", List.of("upg_engine")),

    /** Slat armour cage: detonates missiles and rockets before they reach the hull. */
    IFV_SLAT(VehicleType.IFV, 0, "slat_armor", List.of("upg_slat"), 40f, 0f, 0.8f),
    /** Twin anti-tank missile launcher on the turret side. */
    IFV_ATGM(VehicleType.IFV, 1, "atgm_launcher", List.of("upg_atgm")),
    IFV_SMOKE(VehicleType.IFV, 2, "smoke_launcher", List.of("upg_smoke")),
    /** Turret searchlight: follows the gun. */
    IFV_SEARCHLIGHT(VehicleType.IFV, 3, "searchlight", List.of("upg_light")),
    IFV_CAMO(VehicleType.IFV, 4, "camo_net", List.of("upg_camo", "upg_camo_t")),

    /** Armoured cab: plates on doors and roof, grilles over the windows - stops rifle fire, the crew sits safe. */
    TRUCK_ARMOR(VehicleType.ROCKET_TRUCK, 0, "cab_armor_kit", List.of("upg_armor"), 60f, 0.6f, 0.75f),
    /** Fire control computer with a laser rangefinder: half the dispersion, the impact point is marked. */
    TRUCK_FCS(VehicleType.ROCKET_TRUCK, 1, "fire_control", List.of("upg_fcs")),
    /** Loading crane on the deck: the pod is reloaded twice as fast. */
    TRUCK_CRANE(VehicleType.ROCKET_TRUCK, 2, "loading_crane", List.of("upg_crane")),
    TRUCK_CAMO(VehicleType.ROCKET_TRUCK, 3, "camo_net", List.of("upg_camo", "upg_camo_t")),
    /** Jerry can rack behind the cab: +60 litres. */
    TRUCK_FUEL(VehicleType.ROCKET_TRUCK, 4, "fuel_rack", List.of("upg_fuel")),

    /** Armour plates around the cockpits, nacelles and belly: stops heavy machine gun fire, a little slower. */
    HELI_ARMOR(VehicleType.HELICOPTER, 0, "cockpit_armor", List.of("upg_armor"), 60f, 0.9f, 0.8f),
    /** Four-round missile launchers on the outer pylons: guided anti-tank missiles as an extra weapon. */
    HELI_ATGM(VehicleType.HELICOPTER, 1, "missile_rails", List.of("upg_atgm")),
    /** Mast-mounted sight with a thermal camera: night vision for the pilot, warm bodies in view are marked. */
    HELI_SIGHT(VehicleType.HELICOPTER, 2, "mast_sight", List.of("upg_flir")),
    /** Decoy flare dispensers (reload key): guided missiles in the air lose their lock. */
    HELI_FLARES(VehicleType.HELICOPTER, 3, "flare_dispenser", List.of("upg_flares")),
    /** Fuel cells along the fuselage: +120 litres. */
    HELI_FUEL(VehicleType.HELICOPTER, 4, "sponson_tanks", List.of("upg_fuel")),
    /** Flare dispensers on the tail boom of the Little Bird. */
    LITTLE_BIRD_FLARES(VehicleType.LITTLE_BIRD, 0, "flare_dispenser", List.of("upg_flares")),
    /** Flare dispensers on the Osprey's sponsons. */
    OSPREY_FLARES(VehicleType.OSPREY, 0, "flare_dispenser", List.of("upg_flares_r", "upg_flares_l")),
    /** Flare dispensers either side of the transport helicopter's tail boom. */
    TRANSPORT_FLARES(VehicleType.TRANSPORT_HELICOPTER, 0, "flare_dispenser", List.of("upg_flares")),

    /** Smoke dischargers on the roof corners. */
    MRAP_SMOKE(VehicleType.MRAP, 0, "smoke_launcher", List.of("upg_smoke")),
    /** Searchlight on the roof (light key). */
    MRAP_SEARCHLIGHT(VehicleType.MRAP, 1, "searchlight", List.of("upg_light")),
    /** Camouflage net: hard to spot while it stands still. */
    FENNEK_CAMO(VehicleType.FENNEK, 0, "camo_net", List.of("upg_camo")),
    FENNEK_SMOKE(VehicleType.FENNEK, 1, "smoke_launcher", List.of("upg_smoke")),
    WIESEL_CAMO(VehicleType.WIESEL, 0, "camo_net", List.of("upg_camo")),
    WIESEL_SMOKE(VehicleType.WIESEL, 1, "smoke_launcher", List.of("upg_smoke")),
    /** FLW 200 remote weapon station with a .50 cal on the loader's side of the turret. */
    LEOPARD_RWS(VehicleType.LEOPARD2, 0, "rws_mount", List.of("upg_rws")),
    LEOPARD_SMOKE(VehicleType.LEOPARD2, 1, "smoke_launcher", List.of("upg_smoke")),
    LEOPARD_CAMO(VehicleType.LEOPARD2, 2, "camo_net", List.of("upg_camo", "upg_camo_t")),
    /** Twin missile launcher on the left side of the Puma's turret. */
    PUMA_ATGM(VehicleType.PUMA, 0, "atgm_launcher", List.of("upg_atgm")),
    PUMA_SMOKE(VehicleType.PUMA, 1, "smoke_launcher", List.of("upg_smoke")),
    PUMA_CAMO(VehicleType.PUMA, 2, "camo_net", List.of("upg_camo", "upg_camo_t")),
    /** Slat cage: rockets and missiles burst on the bars. */
    STRYKER_SLAT(VehicleType.STRYKER_MGS, 0, "slat_armor", List.of("upg_slat"), 40f, 0f, 0.8f),
    STRYKER_SMOKE(VehicleType.STRYKER_MGS, 1, "smoke_launcher", List.of("upg_smoke")),
    GEPARD_SMOKE(VehicleType.GEPARD, 0, "smoke_launcher", List.of("upg_smoke")),
    GEPARD_CAMO(VehicleType.GEPARD, 1, "camo_net", List.of("upg_camo", "upg_camo_t")),
    /** Laser rangefinder and ballistic computer: half the spread. */
    PZH_FCS(VehicleType.PZH2000, 0, "fire_control", List.of("upg_fcs")),
    PZH_CAMO(VehicleType.PZH2000, 1, "camo_net", List.of("upg_camo", "upg_camo_t")),
    M270_FCS(VehicleType.M270, 0, "fire_control", List.of("upg_fcs")),
    /** Navigation set and data link: the missiles land in a circle half as wide. */
    MISSILE_FCS(VehicleType.MISSILE_TRUCK, 0, "fire_control", List.of("upg_fcs")),
    MISSILE_CAMO(VehicleType.MISSILE_TRUCK, 1, "camo_net", List.of("upg_camo", "upg_camo_t")),
    M270_CAMO(VehicleType.M270, 1, "camo_net", List.of("upg_camo", "upg_camo_t")),
    /** Reload crane on the launcher box: the pods are swapped twice as fast. */
    M270_CRANE(VehicleType.M270, 2, "loading_crane", List.of("upg_crane")),
    AAV_SMOKE(VehicleType.AAV, 0, "smoke_launcher", List.of("upg_smoke")),
    AAV_SEARCHLIGHT(VehicleType.AAV, 1, "searchlight", List.of("upg_light")),
    /** Steel shields around the bow mount and the helm: stops rifle fire, a bit slower. */
    PATROL_ARMOR(VehicleType.PATROL_BOAT, 0, "boat_armor_kit", List.of("upg_armor", "upg_armor_t"), 30f, 0.6f, 0.85f),
    PATROL_SEARCHLIGHT(VehicleType.PATROL_BOAT, 1, "searchlight", List.of("upg_light")),
    PATROL_SMOKE(VehicleType.PATROL_BOAT, 2, "smoke_launcher", List.of("upg_smoke")),
    LANDING_SEARCHLIGHT(VehicleType.LANDING_CRAFT, 0, "searchlight", List.of("upg_light")),
    LANDING_SMOKE(VehicleType.LANDING_CRAFT, 1, "smoke_launcher", List.of("upg_smoke")),
    /** Gun shield and armoured helm: the stern crew is safe from rifle fire. */
    LANDING_ARMOR(VehicleType.LANDING_CRAFT, 2, "boat_armor_kit", List.of("upg_armor", "upg_armor_t"), 40f, 0.7f, 0.85f),

    // ---- the later vehicles brought up to four or five kits each, like the first five
    /** Add-on armour packs on the rear skirts. */
    LEOPARD_ERA(VehicleType.LEOPARD2, 3, "era_kit", List.of("upg_era"), 60f, 0f, 0.8f),
    /** Uprated power pack: extra air filters on the rear deck, bigger outlets. */
    LEOPARD_ENGINE(VehicleType.LEOPARD2, 4, "power_pack", List.of("upg_engine")),
    PUMA_SLAT(VehicleType.PUMA, 3, "slat_armor", List.of("upg_slat"), 40f, 0f, 0.8f),
    /** Searchlight on the turret: follows the gun. */
    PUMA_SEARCHLIGHT(VehicleType.PUMA, 4, "searchlight", List.of("upg_light")),
    /** Plates on the cab sides, grille over the sloped windows. */
    M270_ARMOR(VehicleType.M270, 3, "cab_armor_kit", List.of("upg_armor"), 50f, 0.7f, 0.8f),
    M270_SMOKE(VehicleType.M270, 4, "smoke_launcher", List.of("upg_smoke")),
    MISSILE_ARMOR(VehicleType.MISSILE_TRUCK, 2, "cab_armor_kit", List.of("upg_armor"), 60f, 0.6f, 0.75f),
    MISSILE_FUEL(VehicleType.MISSILE_TRUCK, 3, "fuel_rack", List.of("upg_fuel")),
    MISSILE_SMOKE(VehicleType.MISSILE_TRUCK, 4, "smoke_launcher", List.of("upg_smoke")),
    SUPPLY_ARMOR(VehicleType.SUPPLY_TRUCK, 0, "cab_armor_kit", List.of("upg_armor"), 60f, 0.6f, 0.75f),
    /** Jerry cans on the tailgate. */
    SUPPLY_FUEL(VehicleType.SUPPLY_TRUCK, 1, "fuel_rack", List.of("upg_fuel")),
    SUPPLY_CAMO(VehicleType.SUPPLY_TRUCK, 2, "camo_net", List.of("upg_camo")),
    SUPPLY_SEARCHLIGHT(VehicleType.SUPPLY_TRUCK, 3, "searchlight", List.of("upg_light")),
    SUPPLY_BULLBAR(VehicleType.SUPPLY_TRUCK, 4, "bullbar", List.of("upg_bullbar")),
    MRAP_SLAT(VehicleType.MRAP, 2, "slat_armor", List.of("upg_slat"), 30f, 0f, 0.85f),
    MRAP_FUEL(VehicleType.MRAP, 3, "fuel_rack", List.of("upg_fuel")),
    MRAP_BULLBAR(VehicleType.MRAP, 4, "bullbar", List.of("upg_bullbar")),
    FENNEK_FUEL(VehicleType.FENNEK, 2, "fuel_rack", List.of("upg_fuel")),
    FENNEK_BULLBAR(VehicleType.FENNEK, 3, "bullbar", List.of("upg_bullbar")),
    STRYKER_CAMO(VehicleType.STRYKER_MGS, 2, "camo_net", List.of("upg_camo", "upg_camo_t")),
    STRYKER_SEARCHLIGHT(VehicleType.STRYKER_MGS, 3, "searchlight", List.of("upg_light")),
    STRYKER_FUEL(VehicleType.STRYKER_MGS, 4, "fuel_rack", List.of("upg_fuel")),
    GEPARD_ENGINE(VehicleType.GEPARD, 2, "power_pack", List.of("upg_engine")),
    GEPARD_FUEL(VehicleType.GEPARD, 3, "fuel_rack", List.of("upg_fuel")),
    WIESEL_ENGINE(VehicleType.WIESEL, 2, "power_pack", List.of("upg_engine")),
    WIESEL_FUEL(VehicleType.WIESEL, 3, "fuel_rack", List.of("upg_fuel")),
    PZH_SMOKE(VehicleType.PZH2000, 2, "smoke_launcher", List.of("upg_smoke")),
    PZH_ENGINE(VehicleType.PZH2000, 3, "power_pack", List.of("upg_engine")),
    AAV_SLAT(VehicleType.AAV, 2, "slat_armor", List.of("upg_slat"), 40f, 0f, 0.8f),
    AAV_CAMO(VehicleType.AAV, 3, "camo_net", List.of("upg_camo")),
    PATROL_FUEL(VehicleType.PATROL_BOAT, 3, "fuel_rack", List.of("upg_fuel")),
    LANDING_FUEL(VehicleType.LANDING_CRAFT, 3, "fuel_rack", List.of("upg_fuel")),
    LITTLE_BIRD_ARMOR(VehicleType.LITTLE_BIRD, 1, "cockpit_armor", List.of("upg_armor"), 30f, 0.5f, 0.85f),
    LITTLE_BIRD_FUEL(VehicleType.LITTLE_BIRD, 2, "sponson_tanks", List.of("upg_fuel")),
    /** Thermal ball under the nose. */
    LITTLE_BIRD_SIGHT(VehicleType.LITTLE_BIRD, 3, "mast_sight", List.of("upg_flir")),
    TRANSPORT_ARMOR(VehicleType.TRANSPORT_HELICOPTER, 1, "cockpit_armor", List.of("upg_armor"), 50f, 0.6f, 0.85f),
    /** External tanks on stub pylons over the cabin doors. */
    TRANSPORT_FUEL(VehicleType.TRANSPORT_HELICOPTER, 2, "sponson_tanks", List.of("upg_fuel")),
    TRANSPORT_SIGHT(VehicleType.TRANSPORT_HELICOPTER, 3, "mast_sight", List.of("upg_flir")),
    OSPREY_ARMOR(VehicleType.OSPREY, 1, "cockpit_armor", List.of("upg_armor"), 50f, 0.6f, 0.85f),
    OSPREY_FUEL(VehicleType.OSPREY, 2, "sponson_tanks", List.of("upg_fuel")),
    OSPREY_SIGHT(VehicleType.OSPREY, 3, "mast_sight", List.of("upg_flir"));

    public final VehicleType type;
    public final int index;
    public final String itemId;
    /** Model parts that are only visible with this upgrade. */
    public final List<String> parts;

    /** Hit points added, armour class it raises the vehicle to (0 = unchanged) and share of blast damage let through. */
    public final float extraHealth, armorClass, blastFactor;

    VehicleUpgrade(VehicleType type, int index, String itemId, List<String> parts) {
        this(type, index, itemId, parts, 0f, 0f, 1f);
    }

    VehicleUpgrade(VehicleType type, int index, String itemId, List<String> parts, float extraHealth, float armorClass, float blastFactor) {
        this.extraHealth = extraHealth;
        this.armorClass = armorClass;
        this.blastFactor = blastFactor;
        this.type = type;
        this.index = index;
        this.itemId = itemId;
        this.parts = parts;
    }

    public int bit() {
        return 1 << index;
    }

    public Item item() {
        return ModItems.UPGRADES.get(itemId).get();
    }

    public boolean in(int mask) {
        return (mask & bit()) != 0;
    }

    public static VehicleUpgrade forItem(VehicleType type, String kitId) {
        for (VehicleUpgrade u : values()) if (u.type == type && u.itemId.equals(kitId)) return u;
        return null;
    }

    /** Upgrades installed by a kit item (one per vehicle it fits). */
    public static List<VehicleUpgrade> forKit(String kitId) {
        List<VehicleUpgrade> out = new ArrayList<>();
        for (VehicleUpgrade u : values()) if (u.itemId.equals(kitId)) out.add(u);
        return out;
    }

    /** Distinct kit item ids in declaration order. */
    public static Set<String> kitIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (VehicleUpgrade u : values()) ids.add(u.itemId);
        return ids;
    }
}
