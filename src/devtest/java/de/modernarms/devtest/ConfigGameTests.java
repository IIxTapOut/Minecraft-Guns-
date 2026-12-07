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
}
