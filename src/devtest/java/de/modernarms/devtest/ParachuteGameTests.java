package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.gear.Parachute;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Parachutes: soldiers jumping from a helicopter, a player's jump permission, landing. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class ParachuteGameTests {
    private static final String RANGE = "range";

    private static VehicleEntity heli(GameTestHelper h, Vec3 rel) {
        VehicleEntity v = ModEntities.VEHICLES.get(VehicleType.HELICOPTER).get().create(h.getLevel());
        Vec3 pos = h.absoluteVec(rel);
        v.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        v.initNew();
        v.rotor = v.prevRotor = 1f;
        v.setNoGravity(true);
        h.getLevel().addFreshEntity(v);
        return v;
    }

    /**
     * A soldier (here a mercenary) leaving a helicopter twenty blocks up opens a canopy after a short drop, comes down at parachute
     * speed and lands unhurt; on the ground the canopy is gone.
     */
    @GameTest(template = RANGE, timeoutTicks = 400, skyAccess = true)
    public static void soldierJumpsFromAHelicopter(GameTestHelper h) {
        VehicleEntity v = heli(h, new Vec3(4.5, 22, 6.5));
        // (a mercenary: a recruited soldier would teleport back to its commander)
        var s = ModEntities.MERCENARY.get().create(h.getLevel());
        s.moveTo(v.getX(), v.getY(), v.getZ(), 0f, 0f);
        s.setRole(de.modernarms.entity.MercenaryRole.RIFLEMAN);
        h.getLevel().addFreshEntity(s);
        s.startRiding(v, true);
        float full = s.getHealth();
        double[] fastest = {0};
        boolean[] opened = {false};
        int[] open = {0};
        StringBuilder trace = new StringBuilder();
        h.runAfterDelay(5, () -> {
            h.assertTrue(!v.landed(), "the helicopter is in the air");
            s.stopRiding();
            v.discard();
            trace.append(" ready=" + s.getPersistentData().getBoolean("ModernArmsChuteReady") + " passenger=" + s.isPassenger());
        });
        h.runAfterDelay(15, () -> trace.append(" t15 fall=" + s.fallDistance + " y=" + (s.getY() - h.absoluteVec(Vec3.ZERO).y)
                + " vy=" + s.getDeltaMovement().y + " ready=" + s.getPersistentData().getBoolean("ModernArmsChuteReady")));
        h.onEachTick(() -> {
            if (Parachute.isOpen(s)) {
                opened[0] = true;
                // after the canopy has filled
                if (++open[0] > 10) fastest[0] = Math.min(fastest[0], s.getDeltaMovement().y);
            }
        });
        h.runAfterDelay(380, () -> {
            h.assertTrue(opened[0], "the canopy opened" + trace);
            h.assertTrue(fastest[0] > -0.4, "a slow descent under it: " + fastest[0]);
            h.assertTrue(s.onGround() && !Parachute.isOpen(s), "down, and the canopy gone: y " + (s.getY() - h.absoluteVec(Vec3.ZERO).y));
            h.assertTrue(s.getHealth() >= full, "unhurt: " + s.getHealth() + " / " + full);
            s.discard();
            h.succeed();
        });
    }

    /**
     * Without a parachute a player cannot get out of a helicopter in flight, with one they can; asked for in the air
     * it opens; on the ground it closes and loses a point of durability.
     */
    @GameTest(template = RANGE, timeoutTicks = 100, skyAccess = true)
    public static void playerJumpsWithAParachute(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        VehicleEntity v = heli(h, new Vec3(4.5, 22, 6.5));
        p.startRiding(v, true);
        h.runAfterDelay(3, () -> {
            p.setShiftKeyDown(true);
            p.stopRiding();
            h.assertTrue(p.getVehicle() == v, "no parachute: stays in");
            ItemStack chute = new ItemStack(ModItems.PARACHUTE.get());
            p.getInventory().setItem(5, chute);
            p.stopRiding();
            h.assertTrue(p.getVehicle() == null, "with a parachute: out");
            p.setShiftKeyDown(false);
            v.discard();
            Vec3 air = h.absoluteVec(new Vec3(4.5, 15, 6.5));
            p.teleportTo(air.x, air.y, air.z);
            p.setOnGround(false);
            Parachute.requestOpen(p);
            h.assertTrue(Parachute.isOpen(p), "opens in the air");
            Vec3 ground = h.absoluteVec(new Vec3(4.5, 2, 6.5));
            p.teleportTo(ground.x, ground.y, ground.z);
            p.setOnGround(true);
            h.runAfterDelay(3, () -> {
                h.assertFalse(Parachute.isOpen(p), "closed on the ground");
                h.assertValueEqual(chute.getDamageValue(), 1, "a point of wear");
                p.discard();
                h.succeed();
            });
        });
    }
}
