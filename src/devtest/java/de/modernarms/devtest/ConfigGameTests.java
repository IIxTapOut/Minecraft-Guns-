package de.modernarms.devtest;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The switches in the settings that change how the game plays. Each test flips its switch for its own run only (a
 * batch of its own, so no other test sees it) and puts it back afterwards.
 */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class ConfigGameTests {
    private static final String RANGE = "range";

    /** Fuel off: an empty jeep's tank fills up by itself; ammo for everyone: a survival player needs none. */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "config_switches")
    public static void fuelAndAmmoSwitches(GameTestHelper h) {
        VehicleEntity v = ModEntities.VEHICLES.get(VehicleType.JEEP).get().create(h.getLevel());
        Vec3 a = h.absoluteVec(new Vec3(4.5, 2, 5.5));
        v.moveTo(a.x, a.y, a.z, 0f, 0f);
        v.initNew();
        v.setFuel(0f);
        h.getLevel().addFreshEntity(v);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        h.assertTrue(!GunServerHandler.infiniteAmmo(p), "a survival player needs ammo by default");
        Config.VEHICLE_FUEL.set(false);
        Config.INFINITE_AMMO.set(true);
        h.runAfterDelay(5, () -> {
            try {
                h.assertTrue(v.getFuel() >= v.fuelCapacity() - 0.01f, "fuel off: the tank stays full: " + v.getFuel());
                h.assertTrue(GunServerHandler.infiniteAmmo(p), "infinite ammo for everyone");
            } finally {
                Config.VEHICLE_FUEL.set(true);
                Config.INFINITE_AMMO.set(false);
            }
            h.succeed();
        });
    }

    /** Wounded soldiers off: shot down to a few hit points, a soldier stays on his feet. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "config_wounded")
    public static void woundedSwitch(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Mob husk = EntityType.HUSK.create(h.getLevel());
        Vec3 hp = h.absoluteVec(new Vec3(4.5, 2, 10.5));
        husk.moveTo(hp.x, hp.y, hp.z);
        husk.setNoAi(true);
        h.getLevel().addFreshEntity(husk);
        SoldierEntity s = SoldierEntity.recruit(p, SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        Config.WOUNDED_SOLDIERS.set(false);
        try {
            s.setHealth(8f);
            s.hurt(h.getLevel().damageSources().mobAttack(husk), 2f);
            h.assertTrue(s.isAlive() && !s.wounded(), "stays up with the switch off");
        } finally {
            Config.WOUNDED_SOLDIERS.set(true);
        }
        h.succeed();
    }

    /** The settings menu shows every game setting once, on a page, with a German name and explanation. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "config_menu")
    public static void settingsMenuCoversEverything(GameTestHelper h) {
        var entries = de.modernarms.settings.Settings.ENTRIES;
        java.util.Map<String, String> german, en;
        try (var in = ConfigGameTests.class.getResourceAsStream("/assets/modernarms/lang/de_de.json");
             var in2 = ConfigGameTests.class.getResourceAsStream("/assets/modernarms/lang/en_us.json")) {
            var type = new com.google.gson.reflect.TypeToken<java.util.Map<String, String>>() {}.getType();
            german = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8), type);
            en = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in2, java.nio.charset.StandardCharsets.UTF_8), type);
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        int values = 0;
        for (var f : Config.class.getFields()) {
            if (!net.neoforged.neoforge.common.ModConfigSpec.ConfigValue.class.isAssignableFrom(f.getType())) continue;
            Object v;
            try {
                v = f.get(null);
            } catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
            if (v == Config.PRESET) continue;
            values++;
            long n = entries.stream().filter(e -> e.value() == v).count();
            h.assertTrue(n == 1, f.getName() + " is in the menu once, not " + n + " times");
        }
        h.assertTrue(values == entries.size(), "nothing else in the menu: " + values + " / " + entries.size());
        for (var t : de.modernarms.settings.Settings.Tab.values()) {
            h.assertTrue(entries.stream().anyMatch(e -> e.tab() == t), t + " has settings");
            h.assertTrue(german.containsKey("screen.modernarms.settings.tab." + t.name().toLowerCase()), t + " has a name");
        }
        for (var e : entries) {
            String k = "modernarms.configuration." + e.key();
            h.assertTrue(german.containsKey(k) && german.containsKey(k + ".tooltip") && en.containsKey(k), e.key() + " has a name and explanation");
            Object d = e.value().getDefault();
            if (d instanceof Number) h.assertTrue(e.value().getSpec().getRange() != null, e.key() + " has a range for its slider");
            if (d instanceof Enum<?> en2)
                for (Object c : en2.getDeclaringClass().getEnumConstants())
                    h.assertTrue(german.containsKey(k + "." + ((Enum<?>) c).name().toLowerCase()), e.key() + " names " + c);
        }
        for (var v : Config.presetValues(Config.Preset.HARD).keySet())
            h.assertTrue(entries.stream().anyMatch(e -> e.value() == v && e.preset()), "the preset's " + v.getPath() + " is marked");
        for (var p : Config.Preset.values())
            h.assertTrue(german.containsKey("screen.modernarms.settings.preset." + p.name().toLowerCase()), p + " has a name");
        h.succeed();
    }

    /**
     * Saving from the menu: values come in corrected into their range, a preset puts its values in, the multipliers
     * change what building, the workshop and outposts cost and what traders ask; someone who is no operator changes
     * nothing. Done and undone within one tick, so no other test sees it.
     */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "config_menu_save")
    public static void settingsSaveFromTheMenu(GameTestHelper h) {
        net.minecraft.nbt.CompoundTag old = de.modernarms.settings.Settings.snapshot();
        var level = h.getLevel();
        var plan = de.modernarms.fob.FobPlan.get(level.getServer());
        var b = plan.buildings.stream().filter(x -> !x.planned() && !x.cost().isEmpty()).findFirst().orElseThrow();
        var jeep = de.modernarms.registry.ModItems.VEHICLES.get(de.modernarms.vehicle.VehicleType.JEEP).get();
        int jeepFull = de.modernarms.fob.VehicleWorkshop.costOf(level, jeep).stream().mapToInt(c -> c.n()).sum();
        try {
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            h.assertFalse(de.modernarms.settings.Settings.mayEdit(p), "a mock player is no operator");
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putDouble("buildCostMultiplier", 0.5);
            de.modernarms.settings.Settings.saved(p, tag);
            h.assertTrue(Config.BUILD_COST.get() == 1.0, "no operator, no change: " + Config.BUILD_COST.get());

            tag.putString(de.modernarms.settings.Settings.PRESET, "CUSTOM");
            tag.putDouble("tradePriceMultiplier", 2.0);
            tag.putDouble("damageMultiplier", 99.0);
            tag.putInt("soldierLimit", 20);
            tag.putString("baseAttackStrength", "LIGHT");
            int changed = de.modernarms.settings.Settings.apply(tag);
            h.assertTrue(changed >= 4, "changed " + changed);
            h.assertTrue(Config.DAMAGE_MULTIPLIER.get() == 10.0, "corrected into its range: " + Config.DAMAGE_MULTIPLIER.get());
            h.assertTrue(Config.SOLDIER_LIMIT.get() == 20 && Config.BASE_ATTACK_STRENGTH.get() == de.modernarms.fob.FobAttacks.Intensity.LIGHT,
                    "whole numbers and choices");
            for (var c : b.cost().entrySet())
                h.assertTrue(de.modernarms.fob.FobManager.cost(b).get(c.getKey()) == (c.getValue() + 1) / 2,
                        b.id() + " costs half " + c.getKey() + ": " + de.modernarms.fob.FobManager.cost(b));
            int jeepHalf = de.modernarms.fob.VehicleWorkshop.costOf(level, jeep).stream().mapToInt(c -> c.n()).sum();
            h.assertTrue(jeepHalf < jeepFull, "the workshop is cheaper: " + jeepHalf + " < " + jeepFull);
            h.assertTrue(de.modernarms.fob.Outposts.cost().get("minecraft:cobblestone") == 192, "an outpost costs half");
            h.assertTrue(Config.price(10) == 20 && de.modernarms.nation.NationTrade.price(10, 50) == 20, "traders ask double");

            tag = new net.minecraft.nbt.CompoundTag();
            tag.putDouble("buildCostMultiplier", 0.0);
            de.modernarms.settings.Settings.apply(tag);
            h.assertTrue(de.modernarms.fob.FobManager.cost(b).isEmpty() && de.modernarms.fob.VehicleWorkshop.costOf(level, jeep).isEmpty(),
                    "0 = building is free");

            tag = new net.minecraft.nbt.CompoundTag();
            tag.putString(de.modernarms.settings.Settings.PRESET, "RELAXED");
            de.modernarms.settings.Settings.apply(tag);
            h.assertTrue(Config.PRESET.get() == Config.Preset.RELAXED && Config.MERCENARY_DAMAGE.get() == 0.4 && Config.BUILD_COST.get() == 0.75
                    && Config.MISSION_REWARD.get() == 1.25 && Config.SOLDIER_LIMIT.get() == 12, "relaxed puts its values in");
            h.assertTrue(de.modernarms.settings.Settings.snapshot().getString(de.modernarms.settings.Settings.PRESET).equals("RELAXED"),
                    "the menu sees the preset");
        } finally {
            de.modernarms.settings.Settings.apply(old);
        }
        h.assertTrue(Config.BUILD_COST.get() == 1.0 && Config.DAMAGE_MULTIPLIER.get() == 1.0, "put back");
        h.succeed();
    }
}
