package de.modernarms;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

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
            .comment("Damage multiplier for guns fired by mercenaries (they aim worse than players, this keeps them fair)")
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
            .comment("Players hit by bullets or shrapnel can start bleeding (stopped by bandages and medkits)")
            .define("bleeding", true);

    public static final ModConfigSpec.BooleanValue MERCENARY_RAIDS = BUILDER
            .comment("Squads of mercenaries now and then attack the village a player is staying in")
            .define("mercenaryRaids", true);
    public static final ModConfigSpec.DoubleValue RAID_CHANCE = BUILDER
            .comment("Chance per 30 seconds spent in a village that a raid starts (at most one per player every 3 days)")
            .defineInRange("raidChance", 0.04, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue BASE_ATTACKS = BUILDER
            .comment("Mercenaries now and then attack your base (only while you are there)")
            .define("baseAttacks", true);
    public static final ModConfigSpec.IntValue BASE_ATTACK_DAYS = BUILDER
            .comment("Average in-game days between two attacks on the base")
            .defineInRange("baseAttackDays", 3, 1, 30);
    public static final ModConfigSpec.EnumValue<de.modernarms.fob.FobAttacks.Intensity> BASE_ATTACK_STRENGTH = BUILDER
            .comment("How strong the attacks on the base are: LIGHT = fewer men, vehicles only for a big base,",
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
    public static final ModConfigSpec.BooleanValue RADIO_CALLS = BUILDER
            .comment("Messages of the base, the outposts and the missions come in as radio calls (with a short radio sound)")
            .define("radioCalls", true);
    public static final ModConfigSpec.BooleanValue NEW_CAMPS = BUILDER
            .comment("Mercenaries slowly set up new camps out in the land, away from the base and the outposts (they do not attack from there)")
            .define("newCamps", true);
    public static final ModConfigSpec.IntValue NEW_CAMP_DAYS = BUILDER
            .comment("Average in-game days between two new mercenary camps")
            .defineInRange("newCampDays", 3, 1, 30);
    public static final ModConfigSpec.BooleanValue OUTPOST_DEFENSE = BUILDER
            .comment("Outposts have two MG posts and two guards of their own")
            .define("outpostDefense", true);

    public static final ModConfigSpec.BooleanValue SUPPLY_DROPS = BUILDER
            .comment("A supply crate is airdropped near each player every few in-game days")
            .define("supplyDrops", true);
    public static final ModConfigSpec.IntValue SUPPLY_DROP_DAYS = BUILDER
            .comment("Average in-game days between airdrops for a player")
            .defineInRange("supplyDropDays", 2, 1, 30);

    public static final ModConfigSpec.IntValue SOLDIER_LIMIT = BUILDER
            .comment("How many recruited soldiers a player can command at once")
            .defineInRange("soldierLimit", 8, 0, 64);
    public static final ModConfigSpec.DoubleValue SOLDIER_DAMAGE = BUILDER
            .comment("Damage multiplier for guns fired by recruited soldiers")
            .defineInRange("soldierDamageMultiplier", 0.8, 0.0, 5.0);
    public static final ModConfigSpec.BooleanValue WOUNDED_SOLDIERS = BUILDER
            .comment("Badly hit soldiers go down wounded until a comrade drags them out and patches them up")
            .define("woundedSoldiers", true);
    public static final ModConfigSpec.BooleanValue FLANKING = BUILDER
            .comment("Soldiers and mercenaries work round the flank of an enemy that holds out behind cover")
            .define("flanking", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}
}
