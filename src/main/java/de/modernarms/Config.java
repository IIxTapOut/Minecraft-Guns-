package de.modernarms;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** Difficulty presets: they set the values marked [preset] below; CUSTOM leaves every value as it is. */
    public enum Preset { CUSTOM, RELAXED, NORMAL, HARD }

    public static final ModConfigSpec.EnumValue<Preset> PRESET = BUILDER
            .comment("Difficulty preset: RELAXED, NORMAL or HARD set the values marked [preset] (mercenary damage, raids, base attacks,",
                    "new camps, airdrops, soldiers, building costs, mission pay); CUSTOM leaves them as they are set below")
            .defineEnum("difficultyPreset", Preset.CUSTOM);

    public static final ModConfigSpec.DoubleValue DAMAGE_MULTIPLIER = BUILDER
            .comment("Global multiplier for all bullet damage (1.0 = default balance)")
            .defineInRange("damageMultiplier", 1.0, 0.0, 10.0);
    public static final ModConfigSpec.BooleanValue HEADSHOTS = BUILDER
            .comment("Enable headshot damage multipliers")
            .define("headshots", true);
    public static final ModConfigSpec.BooleanValue BREAK_GLASS = BUILDER
            .comment("Bullets shatter glass blocks and panes")
            .define("bulletsBreakGlass", true);
    public static final ModConfigSpec.BooleanValue CREATIVE_INFINITE_AMMO = BUILDER
            .comment("Players in creative mode don't need ammunition to reload")
            .define("creativeInfiniteAmmo", true);
    public static final ModConfigSpec.BooleanValue INFINITE_AMMO = BUILDER
            .comment("Nobody needs ammunition: guns reload and vehicle weapons, smoke and flares fire without using any, in survival too",
                    "(magazines still have to be reloaded)")
            .define("infiniteAmmo", false);
    public static final ModConfigSpec.BooleanValue VEHICLE_FUEL = BUILDER
            .comment("Vehicles burn fuel and must be refuelled; off = every tank stays full")
            .define("vehicleFuel", true);
    public static final ModConfigSpec.EnumValue<de.modernarms.world.TerrainDamage.Mode> TERRAIN_DAMAGE = BUILDER
            .comment("What projectiles and explosions do to blocks: OFF = nothing (bullets still break glass if enabled),",
                    "LIGHT = only glass, leaves and plants, FULL = craters and holes depending on the round",
                    "(blocks in the tag modernarms:bulletproof and blocks with contents such as chests are never touched)")
            .defineEnum("terrainDamage", de.modernarms.world.TerrainDamage.Mode.FULL);
    public static final ModConfigSpec.DoubleValue MERCENARY_DAMAGE = BUILDER
            .comment("[preset] " + "Damage multiplier for guns fired by mercenaries and the great powers' soldiers, and for the weapons of",
                    "their vehicles and posts (they aim worse than players, this keeps them fair)")
            .defineInRange("mercenaryDamageMultiplier", 0.6, 0.0, 5.0);
    public static final ModConfigSpec.BooleanValue MERCENARY_SPAWNS = BUILDER
            .comment("Armed mercenaries spawn naturally in the overworld")
            .define("mercenarySpawns", true);
    public static final ModConfigSpec.BooleanValue GUNSHOT_NOISE = BUILDER
            .comment("Gunshots and explosions attract hostile mobs (suppressors reduce the range to a few blocks)")
            .define("gunshotNoise", true);
    public static final ModConfigSpec.DoubleValue NOISE_RANGE = BUILDER
            .comment("Multiplier for how far gunfire is heard by mobs (pistol 32, rifle 48, sniper 64, .50 BMG 80 blocks)")
            .defineInRange("noiseRangeMultiplier", 1.0, 0.0, 4.0);

    public static final ModConfigSpec.BooleanValue BLEEDING = BUILDER
            .comment("[preset] " + "Players hit by bullets or shrapnel can start bleeding (stopped by bandages and medkits)")
            .define("bleeding", true);

    public static final ModConfigSpec.BooleanValue MERCENARY_RAIDS = BUILDER
            .comment("Squads of mercenaries now and then attack the village a player is staying in")
            .define("mercenaryRaids", true);
    public static final ModConfigSpec.DoubleValue RAID_CHANCE = BUILDER
            .comment("[preset] " + "Chance per 30 seconds spent in a village that a raid starts (at most one per player every 3 days)")
            .defineInRange("raidChance", 0.04, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue BASE_ATTACKS = BUILDER
            .comment("Mercenaries now and then attack your base (only while you are there)")
            .define("baseAttacks", true);
    public static final ModConfigSpec.IntValue BASE_ATTACK_DAYS = BUILDER
            .comment("[preset] " + "Average in-game days between two attacks on the base")
            .defineInRange("baseAttackDays", 3, 1, 30);
    public static final ModConfigSpec.EnumValue<de.modernarms.fob.FobAttacks.Intensity> BASE_ATTACK_STRENGTH = BUILDER
            .comment("[preset] " + "How strong the attacks on the base are: LIGHT = fewer men, vehicles only for a big base,",
                    "NORMAL, HEAVY = more men and vehicles sooner, EXTREME = a lot of both (they still grow with the base)")
            .defineEnum("baseAttackStrength", de.modernarms.fob.FobAttacks.Intensity.NORMAL);
    public static final ModConfigSpec.BooleanValue BASE_NO_MONSTERS = BUILDER
            .comment("No monsters spawn on their own inside your base (zombies, skeletons, creepers and the like)")
            .define("noMonstersInBase", true);
    public static final ModConfigSpec.BooleanValue BASE_DIESEL = BUILDER
            .comment("The base runs on diesel from its tank farm: the generators burn it at night and the fuel points",
                    "fill vehicles from it (the refinery and jerry cans refill it); off = generators and fuel points need none")
            .define("baseDiesel", true);
    public static final ModConfigSpec.BooleanValue BASE_AMMO = BUILDER
            .comment("The base keeps a stock of ammunition in its ammunition store: rearming vehicles takes from it and it",
                    "fills the ammunition crates of the store; the ammunition factory makes more out of gunpowder and metal;",
                    "off = rearming is free and the factory stands idle")
            .define("baseAmmo", true);
    public static final ModConfigSpec.BooleanValue BASE_REPAIR = BUILDER
            .comment("Engineers of the base put back what blasts and shots broke inside it, with material from the depot")
            .define("baseRepair", true);
    public static final ModConfigSpec.BooleanValue DEFENSE_MONSTERS = BUILDER
            .comment("The base's fixed defences also shoot at monsters that come close to the base, without an alarm")
            .define("defenseMonsters", true);
    public static final ModConfigSpec.IntValue OUTPOSTS = BUILDER
            .comment("How many outposts (built with the outpost planner, away from the base) there may be; 0 = none")
            .defineInRange("outposts", 4, 0, 12);
    public static final ModConfigSpec.BooleanValue OUTPOST_SUPPLY = BUILDER
            .comment("Outposts send diesel and ammunition to the base every few minutes")
            .define("outpostSupply", true);
    public static final ModConfigSpec.BooleanValue MAP_DISCOVERY = BUILDER
            .comment("Mercenary camps, checkpoints, bunkers and bases go onto the military map once someone has come near them",
                    "(or flown the drone over them); off = bases show as soon as their area is loaded, the rest not at all")
            .define("mapDiscovery", true);
    public static final ModConfigSpec.BooleanValue RECON = BUILDER
            .comment("Reconnaissance: the base surveys the land 500 blocks round it, each outpost 250 - the terrain goes onto the",
                    "military map and the enemy sites in it are found")
            .define("recon", true);
    public static final ModConfigSpec.BooleanValue VILLAGE_ALLIES = BUILDER
            .comment("A village whose attack was beaten off becomes an ally: militia, cheaper trades, reports of mercenaries, what it knows on the map")
            .define("villageAllies", true);
    public static final ModConfigSpec.BooleanValue COMMANDERS = BUILDER
            .comment("Now and then a mercenary commander with a bodyguard moves through the land - a high-value target")
            .define("commanders", true);
    public static final ModConfigSpec.IntValue COMMANDER_DAYS = BUILDER
            .comment("[preset] " + "Average in-game days between two mercenary commanders")
            .defineInRange("commanderDays", 4, 1, 30);
    public static final ModConfigSpec.BooleanValue WEATHER = BUILDER
            .comment("Weather and night: sandstorms (rain over deserts and badlands) push and wear down drones; at night the",
                    "mercenary camps light campfires and their guards walk wider rounds with flashlights")
            .define("weather", true);
    public static final ModConfigSpec.BooleanValue BASE_LIFE = BUILDER
            .comment("Life in the base: soldiers left standing in the base keep a day - reveille, falling in, duty at the range and in the",
                    "motor pool, meals, sleep in the barracks, the change of the watch - with announcements over the loudspeakers")
            .define("baseLife", true);
    public static final ModConfigSpec.BooleanValue BASE_RADIO = BUILDER
            .comment("The loudspeakers on the floodlight masts of the base play music (switch a speaker on and off with a right-click)")
            .define("baseRadio", true);
    public static final ModConfigSpec.BooleanValue CACHES = BUILDER
            .comment("Mercenaries now and then carry a note pointing to a buried weapons cache")
            .define("caches", true);
    public static final ModConfigSpec.BooleanValue WORLD_EVENTS = BUILDER
            .comment("Things happen out in the land: a plane crash, an abandoned jeep, a soldier calling for help")
            .define("worldEvents", true);
    public static final ModConfigSpec.IntValue WORLD_EVENT_MINUTES = BUILDER
            .comment("Average minutes (of play) between two of those")
            .defineInRange("worldEventMinutes", 25, 5, 240);
    public static final ModConfigSpec.BooleanValue WRECKS = BUILDER
            .comment("Wrecks with loot on the sea bed (found by diving)")
            .define("wrecks", true);
    public static final ModConfigSpec.BooleanValue TRACES = BUILDER
            .comment("Animals run from gunfire, birds fly up from the trees")
            .define("wildlife", true);
    public static final ModConfigSpec.BooleanValue DEALER = BUILDER
            .comment("A travelling arms dealer comes to the gate of the base now and then")
            .define("dealer", true);
    public static final ModConfigSpec.IntValue DEALER_DAYS = BUILDER
            .comment("Days between two visits of the arms dealer (about)")
            .defineInRange("dealerDays", 4, 1, 30);
    public static final ModConfigSpec.BooleanValue NATIONS = BUILDER
            .comment("The three great powers (Western Alliance, Eastern Bloc, People's Republic): big bases that grow, relations, wars among themselves")
            .define("nations", true);
    public static final ModConfigSpec.IntValue NATION_DISTANCE = BUILDER
            .comment("How far from the world spawn the bases of the nations stand (blocks)")
            .defineInRange("nationDistance", 1500, 400, 6000);
    public static final ModConfigSpec.IntValue NATION_GROWTH_DAYS = BUILDER
            .comment("Days between two building stages of a nation's base (it has eight)")
            .defineInRange("nationGrowthDays", 2, 1, 30);
    public static final ModConfigSpec.BooleanValue NATION_ATTACKS = BUILDER
            .comment("A nation at war with you now and then sends a small squad against your base or against you (never breaks blocks)")
            .define("nationAttacks", true);
    public static final ModConfigSpec.IntValue NATION_ATTACK_DAYS = BUILDER
            .comment("Days at least between two attacks of the same nation")
            .defineInRange("nationAttackDays", 3, 1, 30);
    public static final ModConfigSpec.IntValue NATION_ATTACK_SIZE = BUILDER
            .comment("Soldiers in such a squad (a jeep may come along)")
            .defineInRange("nationAttackSize", 4, 1, 10);
    public static final ModConfigSpec.IntValue NATION_RECOVERY_DAYS = BUILDER
            .comment("Days a nation's base stays empty after you have taken its command post")
            .defineInRange("nationRecoveryDays", 3, 1, 30);
    public static final ModConfigSpec.BooleanValue NATION_ALLY_HELP = BUILDER
            .comment("Your allies send a squad to help when another nation attacks you")
            .define("nationAllyHelp", true);
    public static final ModConfigSpec.BooleanValue NATION_BATTLES = BUILDER
            .comment("Nations at war attack each other's bases while a player is near (and can be heard from farther off)")
            .define("nationBattles", true);
    public static final ModConfigSpec.BooleanValue GUIDE = BUILDER
            .comment("The beginner's guide: ten short goals with small rewards, shown in a corner of the screen")
            .define("guide", true);
    public static final ModConfigSpec.BooleanValue RADIO_CALLS = BUILDER
            .comment("Messages of the base, the outposts and the missions come in as radio calls (with a short radio sound)")
            .define("radioCalls", true);
    public static final ModConfigSpec.BooleanValue NEW_CAMPS = BUILDER
            .comment("Mercenaries slowly set up new camps out in the land, away from the base and the outposts (they do not attack from there)")
            .define("newCamps", true);
    public static final ModConfigSpec.IntValue NEW_CAMP_DAYS = BUILDER
            .comment("[preset] " + "Average in-game days between two new mercenary camps")
            .defineInRange("newCampDays", 3, 1, 30);
    public static final ModConfigSpec.BooleanValue OUTPOST_DEFENSE = BUILDER
            .comment("Outposts have two MG posts and two guards of their own")
            .define("outpostDefense", true);

    public static final ModConfigSpec.BooleanValue SUPPLY_DROPS = BUILDER
            .comment("A supply crate is airdropped near each player every few in-game days")
            .define("supplyDrops", true);
    public static final ModConfigSpec.IntValue SUPPLY_DROP_DAYS = BUILDER
            .comment("[preset] " + "Average in-game days between airdrops for a player")
            .defineInRange("supplyDropDays", 2, 1, 30);

    public static final ModConfigSpec.IntValue SOLDIER_LIMIT = BUILDER
            .comment("[preset] " + "How many recruited soldiers a player can command at once")
            .defineInRange("soldierLimit", 8, 0, 64);
    public static final ModConfigSpec.DoubleValue SOLDIER_DAMAGE = BUILDER
            .comment("[preset] " + "Damage multiplier for guns fired by recruited soldiers")
            .defineInRange("soldierDamageMultiplier", 1.0, 0.0, 5.0);
    public static final ModConfigSpec.BooleanValue WOUNDED_SOLDIERS = BUILDER
            .comment("Badly hit soldiers go down wounded until a comrade drags them out and patches them up")
            .define("woundedSoldiers", true);
    public static final ModConfigSpec.BooleanValue FLANKING = BUILDER
            .comment("Soldiers and mercenaries work round the flank of an enemy that holds out behind cover")
            .define("flanking", true);

    public static final ModConfigSpec.DoubleValue BUILD_COST = BUILDER
            .comment("[preset] " + "Multiplier for what buildings of the base, outposts and the vehicle workshop cost (0 = free)")
            .defineInRange("buildCostMultiplier", 1.0, 0.0, 4.0);
    public static final ModConfigSpec.DoubleValue FUEL_USE = BUILDER
            .comment("Multiplier for how much fuel vehicles burn")
            .defineInRange("fuelUseMultiplier", 1.0, 0.0, 4.0);
    public static final ModConfigSpec.DoubleValue MISSION_REWARD = BUILDER
            .comment("[preset] " + "Multiplier for the emeralds missions pay")
            .defineInRange("missionRewardMultiplier", 1.0, 0.25, 4.0);
    public static final ModConfigSpec.DoubleValue TRADE_PRICES = BUILDER
            .comment("Multiplier for the prices of the arms dealer and the nations' traders")
            .defineInRange("tradePriceMultiplier", 1.0, 0.25, 4.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    /**
     * Puts the values of the chosen preset in (on loading and on every change of the file); saves only if something
     * changed. Returns whether it did.
     */
    public static boolean applyPreset() {
        Preset p = PRESET.get();
        if (p == Preset.CUSTOM) return false;
        boolean changed = false;
        for (var e : presetValues(p).entrySet()) changed |= setRaw(e.getKey(), e.getValue());
        if (changed) SPEC.save();
        return changed;
    }

    /** What a preset sets, value by value (empty for CUSTOM); the settings menu shows it before it is saved. */
    public static java.util.Map<ModConfigSpec.ConfigValue<?>, Object> presetValues(Preset p) {
        java.util.Map<ModConfigSpec.ConfigValue<?>, Object> m = new java.util.LinkedHashMap<>();
        if (p == Preset.CUSTOM) return m;
        boolean relaxed = p == Preset.RELAXED, hard = p == Preset.HARD;
        m.put(MERCENARY_DAMAGE, relaxed ? 0.4 : hard ? 0.9 : 0.6);
        m.put(RAID_CHANCE, relaxed ? 0.02 : hard ? 0.08 : 0.04);
        m.put(BASE_ATTACK_DAYS, relaxed ? 5 : hard ? 2 : 3);
        m.put(BASE_ATTACK_STRENGTH, relaxed ? de.modernarms.fob.FobAttacks.Intensity.LIGHT
                : hard ? de.modernarms.fob.FobAttacks.Intensity.HEAVY : de.modernarms.fob.FobAttacks.Intensity.NORMAL);
        m.put(NEW_CAMP_DAYS, relaxed ? 5 : hard ? 2 : 3);
        m.put(COMMANDER_DAYS, relaxed ? 6 : hard ? 3 : 4);
        m.put(SUPPLY_DROP_DAYS, relaxed ? 1 : hard ? 3 : 2);
        m.put(SOLDIER_LIMIT, relaxed ? 12 : hard ? 6 : 8);
        m.put(SOLDIER_DAMAGE, relaxed ? 1.2 : hard ? 0.8 : 1.0);
        m.put(BLEEDING, !relaxed);
        m.put(BUILD_COST, relaxed ? 0.75 : hard ? 1.25 : 1.0);
        m.put(MISSION_REWARD, relaxed ? 1.25 : hard ? 0.8 : 1.0);
        return m;
    }

    /** Whether the preset sets this value. */
    public static boolean inPreset(ModConfigSpec.ConfigValue<?> v) {
        return presetValues(Preset.NORMAL).containsKey(v);
    }

    /** A whole number of something scaled by a multiplier: rounded up, 0 only for a multiplier of 0. */
    public static int scaled(int n, double factor) {
        if (factor <= 0 || n <= 0) return 0;
        return Math.max(1, (int) Math.ceil(n * factor - 1e-9));
    }

    /** A price scaled by the trade multiplier, 1..64. */
    public static int price(int emeralds) {
        return Math.max(1, Math.min(64, (int) Math.round(emeralds * TRADE_PRICES.get())));
    }

    @SuppressWarnings("unchecked")
    private static boolean setRaw(ModConfigSpec.ConfigValue<?> v, Object to) {
        return set((ModConfigSpec.ConfigValue<Object>) v, to);
    }

    private static <T> boolean set(ModConfigSpec.ConfigValue<T> v, T to) {
        if (java.util.Objects.equals(v.get(), to)) return false;
        v.set(to);
        return true;
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = ModernArms.MODID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
    public static final class Events {
        @net.neoforged.bus.api.SubscribeEvent
        public static void loaded(net.neoforged.fml.event.config.ModConfigEvent.Loading e) {
            if (e.getConfig().getSpec() == SPEC) applyPreset();
        }

        @net.neoforged.bus.api.SubscribeEvent
        public static void reloaded(net.neoforged.fml.event.config.ModConfigEvent.Reloading e) {
            if (e.getConfig().getSpec() == SPEC) applyPreset();
        }
    }

    private Config() {}
}
