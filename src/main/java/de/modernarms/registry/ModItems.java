package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.AmmoKind;
import de.modernarms.gun.Caliber;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import de.modernarms.item.AmmoItem;
import de.modernarms.item.AttachmentItem;
import de.modernarms.item.GunItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister.Items REGISTER = DeferredRegister.createItems(ModernArms.MODID);

    public static final Map<String, DeferredItem<GunItem>> GUNS = new LinkedHashMap<>();
    public static final Map<Caliber, DeferredItem<AmmoItem>> AMMO = new EnumMap<>(Caliber.class);
    /** Every ammo item incl. variants, by caliber and kind. */
    public static final Map<Caliber, Map<AmmoKind, DeferredItem<AmmoItem>>> AMMO_KINDS = new EnumMap<>(Caliber.class);
    /** Empty cases (the shotgun's: hulls) to reload at the press. */
    public static final Map<Caliber, DeferredItem<Item>> CASINGS = new EnumMap<>(Caliber.class);
    public static final Map<AttachmentType, DeferredItem<AttachmentItem>> ATTACHMENTS = new EnumMap<>(AttachmentType.class);
    public static final List<DeferredItem<Item>> PARTS = new ArrayList<>();

    static {
        for (GunStats s : Guns.ALL.values()) {
            Rarity rarity = switch (s.gunClass()) {
                case SNIPER, LMG, LAUNCHER -> Rarity.RARE;
                case RIFLE -> Rarity.UNCOMMON;
                default -> Rarity.COMMON;
            };
            GunData base = GunData.EMPTY.withFireMode(s.fireModes().getLast());
            GunData def = s.disposable() ? base.withAmmo(s.magazine()) : base; // single-shot tubes leave the factory loaded
            GUNS.put(s.id(), REGISTER.register(s.id(), () -> new GunItem(new Item.Properties().stacksTo(1).rarity(rarity)
                    .component(ModComponents.GUN_DATA.get(), def)
                    .attributes(GunItem.createAttributes(s)), s)));
        }
        for (Caliber c : Caliber.values()) {
            Map<AmmoKind, DeferredItem<AmmoItem>> kinds = new EnumMap<>(AmmoKind.class);
            for (AmmoKind k : AmmoKind.values()) {
                if (!k.availableFor(c)) continue;
                int stack = switch (c) {
                    case PG7, PZF3 -> 8;
                    case R66 -> 16;
                    case G40 -> 32;
                    default -> 64;
                };
                kinds.put(k, REGISTER.registerItem(k.itemId(c), p -> new AmmoItem(p, c, k), new Item.Properties().stacksTo(stack)));
            }
            AMMO.put(c, kinds.get(AmmoKind.BALL));
            AMMO_KINDS.put(c, kinds);
            if (!c.explosive())
                CASINGS.put(c, REGISTER.registerSimpleItem("casing_" + c.itemId().substring("ammo_".length()), new Item.Properties()));
        }
        for (AttachmentType t : AttachmentType.values()) {
            ATTACHMENTS.put(t, REGISTER.registerItem(t.id(), p -> new AttachmentItem(p, t), new Item.Properties().stacksTo(16)));
        }
    }

    public static final Map<de.modernarms.gun.Blueprint, DeferredItem<de.modernarms.item.BlueprintItem>> BLUEPRINTS =
            new EnumMap<>(de.modernarms.gun.Blueprint.class);

    static {
        for (de.modernarms.gun.Blueprint b : de.modernarms.gun.Blueprint.values()) {
            BLUEPRINTS.put(b, REGISTER.registerItem(b.itemId(), p -> new de.modernarms.item.BlueprintItem(p, b),
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));
        }
    }

    public static final DeferredItem<Item> SHORT_BARREL = part("short_barrel");
    public static final DeferredItem<Item> BARREL = part("barrel");
    public static final DeferredItem<Item> LONG_BARREL = part("long_barrel");
    public static final DeferredItem<Item> HEAVY_BARREL = part("heavy_barrel");
    public static final DeferredItem<Item> TRIGGER_GROUP = part("trigger_group");
    public static final DeferredItem<Item> RECEIVER = part("receiver");
    public static final DeferredItem<Item> GAS_SYSTEM = part("gas_system");
    public static final DeferredItem<Item> WOODEN_STOCK = part("wooden_stock");
    public static final DeferredItem<Item> POLYMER_STOCK = part("polymer_stock");

    public static final DeferredItem<net.minecraft.world.item.BlockItem> GUNSMITH_TABLE =
            REGISTER.registerSimpleBlockItem(ModBlocks.GUNSMITH_TABLE);
    public static final DeferredItem<de.modernarms.gear.BallisticArmorItem> BALLISTIC_HELMET = REGISTER.registerItem("ballistic_helmet",
            p -> new de.modernarms.gear.BallisticArmorItem(ModGear.BALLISTIC, net.minecraft.world.item.ArmorItem.Type.HELMET, p, 0f),
            new Item.Properties().durability(net.minecraft.world.item.ArmorItem.Type.HELMET.getDurability(18)));
    public static final DeferredItem<de.modernarms.gear.BallisticArmorItem> PLATE_CARRIER = REGISTER.registerItem("plate_carrier",
            p -> new de.modernarms.gear.BallisticArmorItem(ModGear.BALLISTIC, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, p, 0.05f),
            new Item.Properties().durability(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE.getDurability(18)));
    public static final DeferredItem<de.modernarms.gear.NightVisionItem> NIGHT_VISION_GOGGLES = REGISTER.registerItem("night_vision_goggles",
            de.modernarms.gear.NightVisionItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<de.modernarms.gear.BinocularsItem> BINOCULARS = REGISTER.registerItem("binoculars",
            de.modernarms.gear.BinocularsItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<de.modernarms.map.MilitaryMapItem> MILITARY_MAP = REGISTER.registerItem("military_map",
            de.modernarms.map.MilitaryMapItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<de.modernarms.item.FieldManualItem> FIELD_MANUAL = REGISTER.registerItem("field_manual",
            de.modernarms.item.FieldManualItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<de.modernarms.gear.GhillieSuitItem> GHILLIE_SUIT = REGISTER.registerItem("ghillie_suit",
            p -> new de.modernarms.gear.GhillieSuitItem(ModGear.GHILLIE, p),
            new Item.Properties().durability(net.minecraft.world.item.ArmorItem.Type.LEGGINGS.getDurability(8)));
    public static final DeferredItem<de.modernarms.gear.BackpackItem> BACKPACK = REGISTER.registerItem("backpack",
            de.modernarms.gear.BackpackItem::new, new Item.Properties());
    public static final DeferredItem<de.modernarms.gear.PouchesItem> AMMO_POUCHES = REGISTER.registerItem("ammo_pouches",
            de.modernarms.gear.PouchesItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> BALLISTIC_PLATE = REGISTER.registerSimpleItem("ballistic_plate", new Item.Properties().stacksTo(16));
    public static final DeferredItem<de.modernarms.gear.MedicalItem> BANDAGE = REGISTER.registerItem("bandage",
            p -> new de.modernarms.gear.MedicalItem(p, 4f, 30, false), new Item.Properties().stacksTo(16));
    public static final DeferredItem<de.modernarms.gear.MedicalItem> MEDKIT = REGISTER.registerItem("medkit",
            p -> new de.modernarms.gear.MedicalItem(p, 12f, 80, true), new Item.Properties().stacksTo(4).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BARBED_WIRE = REGISTER.registerSimpleBlockItem(ModBlocks.BARBED_WIRE);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> CLAYMORE = REGISTER.registerSimpleBlockItem(ModBlocks.CLAYMORE);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> AT_MINE = REGISTER.registerSimpleBlockItem(ModBlocks.AT_MINE);
    /** The base furniture's items. */
    public static final java.util.List<DeferredItem<net.minecraft.world.item.BlockItem>> DECO_ITEMS = ModBlocks.DECO.stream()
            .map(b -> REGISTER.registerSimpleBlockItem(b)).toList();
    /** Abandoned installations: the keycard to a vault, secret files out of it; lamps and the generator as blocks. */
    public static final DeferredItem<Item> KEYCARD = REGISTER.registerSimpleItem("keycard", new Item.Properties().stacksTo(16));
    public static final DeferredItem<de.modernarms.ruin.IntelFileItem> INTEL_FILE = REGISTER.registerItem("intel_file",
            de.modernarms.ruin.IntelFileItem::new, new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> FACILITY_LAMP = REGISTER.registerSimpleBlockItem(ModBlocks.FACILITY_LAMP);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> EMERGENCY_GENERATOR = REGISTER.registerSimpleBlockItem(ModBlocks.EMERGENCY_GENERATOR);
    /** A note off a mercenary: where a weapons cache is buried. */
    public static final DeferredItem<de.modernarms.world.CacheNoteItem> CACHE_NOTE = REGISTER.registerItem("cache_note",
            de.modernarms.world.CacheNoteItem::new, new Item.Properties().stacksTo(1));
    /** Diving gear: mask, oxygen tank, fins. */
    public static final DeferredItem<net.minecraft.world.item.ArmorItem> DIVING_MASK = REGISTER.registerItem("diving_mask",
            p -> de.modernarms.gear.Diving.mask(ModGear.DIVING, p), new Item.Properties().durability(200));
    public static final DeferredItem<de.modernarms.gear.Diving.Tank> OXYGEN_TANK = REGISTER.registerItem("oxygen_tank",
            p -> new de.modernarms.gear.Diving.Tank(ModGear.DIVING, p), new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.ArmorItem> SWIM_FINS = REGISTER.registerItem("swim_fins",
            p -> de.modernarms.gear.Diving.fins(ModGear.DIVING, p), new Item.Properties().durability(200));
    public static final DeferredItem<de.modernarms.supply.SupplyBundleItem> SUPPLY_BUNDLE = REGISTER.registerItem("supply_bundle",
            de.modernarms.supply.SupplyBundleItem::new, new Item.Properties().stacksTo(8));
    public static final DeferredItem<de.modernarms.gear.ParachuteItem> PARACHUTE = REGISTER.registerItem("parachute",
            de.modernarms.gear.ParachuteItem::new, new Item.Properties().durability(16));
    public static final DeferredItem<de.modernarms.explosive.C4Item> C4 = REGISTER.registerItem("c4",
            de.modernarms.explosive.C4Item::new, new Item.Properties().stacksTo(8));
    public static final DeferredItem<de.modernarms.explosive.DetonatorItem> DETONATOR = REGISTER.registerItem("detonator",
            de.modernarms.explosive.DetonatorItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SUPPLY_CRATE = REGISTER.registerSimpleBlockItem(ModBlocks.SUPPLY_CRATE);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> AMMO_CRATE = REGISTER.registerItem("ammo_crate",
            p -> new de.modernarms.logistics.AmmoCrateItem(ModBlocks.AMMO_CRATE.get(), p));
    public static final DeferredItem<de.modernarms.supply.SignalFlareItem> SIGNAL_FLARE = REGISTER.registerItem("signal_flare",
            de.modernarms.supply.SignalFlareItem::new, new Item.Properties().stacksTo(4).rarity(Rarity.RARE));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BARRACKS =
            REGISTER.registerSimpleBlockItem(ModBlocks.BARRACKS);
    public static final DeferredItem<de.modernarms.vehicle.FpvControllerItem> FPV_CONTROLLER = REGISTER.registerItem("fpv_controller",
            de.modernarms.vehicle.FpvControllerItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> DRONE_TERMINAL =
            REGISTER.registerSimpleBlockItem(ModBlocks.DRONE_TERMINAL);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BASE_COMMAND =
            REGISTER.registerSimpleBlockItem(ModBlocks.BASE_COMMAND);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> FLAG =
            REGISTER.registerSimpleBlockItem(ModBlocks.FLAG);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> RELOADING_PRESS =
            REGISTER.registerSimpleBlockItem(ModBlocks.RELOADING_PRESS);
    public static final DeferredItem<de.modernarms.soldier.RadioItem> RADIO = REGISTER.registerItem("radio",
            de.modernarms.soldier.RadioItem::new, new Item.Properties().stacksTo(1));
    public static final java.util.List<DeferredItem<net.minecraft.world.item.BlockItem>> FOB_BLOCKS = java.util.List.of(
            REGISTER.registerSimpleBlockItem(ModBlocks.CHAIN_LINK_FENCE), REGISTER.registerSimpleBlockItem(ModBlocks.CHAIN_LINK_FENCE_TOP),
            REGISTER.registerSimpleBlockItem(ModBlocks.HESCO_BARRIER), REGISTER.registerSimpleBlockItem(ModBlocks.CORRUGATED_METAL),
            REGISTER.registerSimpleBlockItem(ModBlocks.CORRUGATED_METAL_SLAB), REGISTER.registerSimpleBlockItem(ModBlocks.CORRUGATED_METAL_STAIRS),
            REGISTER.registerSimpleBlockItem(ModBlocks.OLIVE_METAL), REGISTER.registerSimpleBlockItem(ModBlocks.OLIVE_METAL_SLAB),
            REGISTER.registerSimpleBlockItem(ModBlocks.OLIVE_METAL_STAIRS), REGISTER.registerSimpleBlockItem(ModBlocks.ASPHALT),
            REGISTER.registerSimpleBlockItem(ModBlocks.ASPHALT_LINE), REGISTER.registerSimpleBlockItem(ModBlocks.CONCRETE_PLATE),
            REGISTER.registerSimpleBlockItem(ModBlocks.PAVING_STONES), REGISTER.registerSimpleBlockItem(ModBlocks.PLYWOOD),
            REGISTER.registerSimpleBlockItem(ModBlocks.SITUATION_BOARD), REGISTER.registerSimpleBlockItem(ModBlocks.FOB_COMMAND),
            REGISTER.registerSimpleBlockItem(ModBlocks.T_WALL), REGISTER.registerSimpleBlockItem(ModBlocks.T_WALL_BASE),
            REGISTER.registerSimpleBlockItem(ModBlocks.CHAIN_LINK_GATE), REGISTER.registerSimpleBlockItem(ModBlocks.VEHICLE_TERMINAL),
            REGISTER.registerSimpleBlockItem(ModBlocks.BOOM_BARRIER), REGISTER.registerSimpleBlockItem(ModBlocks.FLOODLIGHT),
            REGISTER.registerSimpleBlockItem(ModBlocks.GENERATOR), REGISTER.registerSimpleBlockItem(ModBlocks.SLIDING_GATE),
            REGISTER.registerSimpleBlockItem(ModBlocks.GATE_HOUSING), REGISTER.registerSimpleBlockItem(ModBlocks.FUEL_PUMP),
            REGISTER.registerSimpleBlockItem(ModBlocks.RANGE_TARGET), REGISTER.registerSimpleBlockItem(ModBlocks.PIPE),
            REGISTER.registerSimpleBlockItem(ModBlocks.WARNING_LIGHT), REGISTER.registerSimpleBlockItem(ModBlocks.SIREN), REGISTER.registerSimpleBlockItem(ModBlocks.LOUDSPEAKER),
            REGISTER.registerSimpleBlockItem(ModBlocks.LAUNCH_CONSOLE), REGISTER.registerSimpleBlockItem(ModBlocks.OUTPOST_RADIO));
    public static final DeferredItem<de.modernarms.fob.FobPlannerItem> FOB_PLANNER = REGISTER.registerItem("fob_planner",
            de.modernarms.fob.FobPlannerItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<de.modernarms.fob.OutpostPlannerItem> OUTPOST_PLANNER = REGISTER.registerItem("outpost_planner",
            de.modernarms.fob.OutpostPlannerItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SANDBAGS =
            REGISTER.registerSimpleBlockItem(ModBlocks.SANDBAGS);

    public static final DeferredItem<de.modernarms.item.GrenadeItem> FRAG_GRENADE = REGISTER.registerItem("frag_grenade",
            p -> new de.modernarms.item.GrenadeItem(p, de.modernarms.entity.GrenadeEntity.Kind.FRAG, 80), new Item.Properties().stacksTo(8));
    public static final DeferredItem<de.modernarms.item.GrenadeItem> FLASHBANG = REGISTER.registerItem("flashbang",
            p -> new de.modernarms.item.GrenadeItem(p, de.modernarms.entity.GrenadeEntity.Kind.FLASH, 40), new Item.Properties().stacksTo(8));
    public static final DeferredItem<de.modernarms.item.GrenadeItem> SMOKE_GRENADE = REGISTER.registerItem("smoke_grenade",
            p -> new de.modernarms.item.GrenadeItem(p, de.modernarms.entity.GrenadeEntity.Kind.SMOKE, 40), new Item.Properties().stacksTo(8));
    public static final DeferredItem<de.modernarms.item.GrenadeItem> ILLUM_GRENADE = REGISTER.registerItem("illum_grenade",
            p -> new de.modernarms.item.GrenadeItem(p, de.modernarms.entity.GrenadeEntity.Kind.ILLUM, 20), new Item.Properties().stacksTo(8));
    public static final DeferredItem<de.modernarms.item.GrenadeItem> INCENDIARY_GRENADE = REGISTER.registerItem("incendiary_grenade",
            p -> new de.modernarms.item.GrenadeItem(p, de.modernarms.entity.GrenadeEntity.Kind.INCENDIARY, 40), new Item.Properties().stacksTo(8));

    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> MERCENARY_SPAWN_EGG = REGISTER.registerItem("mercenary_spawn_egg",
            p -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.MERCENARY, 0x5C5A3E, 0x1E1E1E, p), new Item.Properties());

    // ------------------------------------------------------------------ vehicles
    public static final DeferredItem<Item> ENGINE = REGISTER.registerSimpleItem("engine", new Item.Properties().stacksTo(4));
    public static final DeferredItem<Item> WHEEL = REGISTER.registerSimpleItem("wheel", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> TOOLKIT = REGISTER.registerSimpleItem("toolkit", new Item.Properties().durability(40));
    public static final DeferredItem<de.modernarms.vehicle.PaintKitItem> PAINT_KIT = REGISTER.register("paint_kit",
            () -> new de.modernarms.vehicle.PaintKitItem(new Item.Properties().durability(6)));
    public static final DeferredItem<de.modernarms.vehicle.JerryCanItem> JERRY_CAN = REGISTER.register("jerry_can",
            () -> new de.modernarms.vehicle.JerryCanItem(new Item.Properties().stacksTo(1).component(ModComponents.FUEL.get(), 0)));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> REFINERY = REGISTER.registerSimpleBlockItem(ModBlocks.REFINERY);
    public static final Map<de.modernarms.vehicle.VehicleType, DeferredItem<de.modernarms.vehicle.VehicleItem>> VEHICLES =
            new EnumMap<>(de.modernarms.vehicle.VehicleType.class);

    static {
        for (de.modernarms.vehicle.VehicleType t : de.modernarms.vehicle.VehicleType.values()) {
            VEHICLES.put(t, REGISTER.registerItem(t.itemId(), p -> new de.modernarms.vehicle.VehicleItem(p, t),
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
        }
    }

    public static final DeferredItem<Item> ARMOR_PLATE = REGISTER.registerSimpleItem("armor_plate", new Item.Properties().stacksTo(16));
    /** 40 mm grenades are ammunition for the M320 and the vehicle grenade launcher alike. */
    public static final DeferredItem<AmmoItem> GRENADE_40MM = AMMO.get(Caliber.G40);
    public static final DeferredItem<AmmoItem> ROCKET_PG7 = AMMO.get(Caliber.PG7);
    public static final DeferredItem<AmmoItem> ROCKET_66MM = AMMO.get(Caliber.R66);
    public static final DeferredItem<AmmoItem> ROCKET_PZF3 = AMMO.get(Caliber.PZF3);
    public static final DeferredItem<Item> TRACK_SEGMENT = REGISTER.registerSimpleItem("track_segment", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> CANNON_BARREL = REGISTER.registerSimpleItem("cannon_barrel", new Item.Properties().stacksTo(4));
    public static final DeferredItem<Item> TANK_SHELL_AP = REGISTER.registerSimpleItem("tank_shell_ap", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> TANK_SHELL_HE = REGISTER.registerSimpleItem("tank_shell_he", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> AUTOCANNON_25MM = REGISTER.registerSimpleItem("autocannon_25mm", new Item.Properties().stacksTo(64));
    public static final DeferredItem<Item> ATGM_MISSILE = REGISTER.registerSimpleItem("atgm_missile", new Item.Properties().stacksTo(4));
    public static final DeferredItem<Item> HELLFIRE_MISSILE = REGISTER.registerSimpleItem("hellfire_missile", new Item.Properties().stacksTo(8));
    public static final DeferredItem<Item> AAM_MISSILE = REGISTER.registerSimpleItem("aam_missile", new Item.Properties().stacksTo(8));
    public static final DeferredItem<Item> AIRCRAFT_BOMB = REGISTER.registerSimpleItem("aircraft_bomb", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> SMOKE_CANISTER = REGISTER.registerSimpleItem("smoke_canister", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> ARTILLERY_ROCKET = REGISTER.registerSimpleItem("artillery_rocket", new Item.Properties().stacksTo(36));
    public static final DeferredItem<Item> TACTICAL_MISSILE = REGISTER.registerSimpleItem("tactical_missile", new Item.Properties().stacksTo(4));
    /** Cruise missile for the base's silo. */
    public static final DeferredItem<de.modernarms.silo.CruiseMissileItem> CRUISE_MISSILE = REGISTER.registerItem("cruise_missile",
            de.modernarms.silo.CruiseMissileItem::new, new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<Item> ROTOR_BLADE = REGISTER.registerSimpleItem("rotor_blade", new Item.Properties().stacksTo(4));
    public static final DeferredItem<Item> JET_ENGINE = REGISTER.registerSimpleItem("jet_engine", new Item.Properties().stacksTo(2));
    public static final DeferredItem<Item> AUTOCANNON_30MM = REGISTER.registerSimpleItem("autocannon_30mm", new Item.Properties().stacksTo(64));
    public static final DeferredItem<Item> AUTOCANNON_35MM = REGISTER.registerSimpleItem("autocannon_35mm", new Item.Properties().stacksTo(64));
    public static final DeferredItem<Item> AUTOCANNON_40MM = REGISTER.registerSimpleItem("autocannon_40mm", new Item.Properties().stacksTo(32));
    public static final DeferredItem<Item> HOWITZER_SHELL_105 = REGISTER.registerSimpleItem("howitzer_shell_105", new Item.Properties().stacksTo(24));
    public static final DeferredItem<Item> ARTILLERY_SHELL_155 = REGISTER.registerSimpleItem("artillery_shell_155", new Item.Properties().stacksTo(30));
    public static final DeferredItem<Item> ROCKET_70MM = REGISTER.registerSimpleItem("rocket_70mm", new Item.Properties().stacksTo(38));
    public static final DeferredItem<Item> DECOY_FLARE = REGISTER.registerSimpleItem("decoy_flare", new Item.Properties().stacksTo(32));
    public static final DeferredItem<Item> MORTAR_SHELL = REGISTER.registerSimpleItem("mortar_shell", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> MORTAR_SMOKE = REGISTER.registerSimpleItem("mortar_smoke", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> MORTAR_FLARE = REGISTER.registerSimpleItem("mortar_flare", new Item.Properties().stacksTo(16));
    /** Upgrade kits by kit id (a kit can fit several vehicles). */
    public static final Map<String, DeferredItem<Item>> UPGRADES = new java.util.LinkedHashMap<>();

    static {
        for (String kit : de.modernarms.vehicle.VehicleUpgrade.kitIds()) {
            UPGRADES.put(kit, REGISTER.registerItem(kit, p -> new de.modernarms.vehicle.UpgradeItem(p, kit),
                    new Item.Properties().stacksTo(1)));
        }
    }

    private static DeferredItem<Item> part(String name) {
        DeferredItem<Item> item = REGISTER.registerSimpleItem(name, new Item.Properties());
        PARTS.add(item);
        return item;
    }

    public static Item ammo(Caliber c, AmmoKind k) {
        DeferredItem<AmmoItem> item = AMMO_KINDS.get(c).get(k);
        return item == null ? AMMO.get(c).get() : item.get();
    }

    private ModItems() {}
}
