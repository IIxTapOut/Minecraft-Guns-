package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.network.CrewOrderPayload;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Soldiers at the wheel: they drive and fly where they are sent, the commander rides along or swaps seats. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class CrewGameTests {
    private static final String RANGE = "range";

    private static VehicleEntity spawn(GameTestHelper h, VehicleType type, Vec3 rel, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        v.moveTo(p.x, p.y, p.z, yaw, 0f);
        v.initNew();
        h.getLevel().addFreshEntity(v);
        return v;
    }

    private static ServerPlayer commander(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    /** The commander gets in beside the soldier at the wheel (sneak + use). */
    private static void boardBeside(VehicleEntity v, ServerPlayer p) {
        p.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        p.setShiftKeyDown(true);
        v.interact(p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
    }

    /** Sent down the range, the soldier drives the jeep there and stops; the commander rides as gunner. */
    @GameTest(template = RANGE, timeoutTicks = 300, batch = "crew_drive")
    public static void soldierDrivesTheJeepWhereItIsSent(GameTestHelper h) {
        for (int x = 0; x < 9; x++)
            for (int y = 1; y < 6; y++) h.setBlock(new BlockPos(x, y, 12), Blocks.OBSIDIAN);
        VehicleEntity jeep = spawn(h, VehicleType.JEEP, new Vec3(4.5, 2, 2.5), 0f);
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        SoldierEntity s = SoldierEntity.recruit(p, SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(6.5, 2, 1.5)));
        s.orderHold(s.position());
        s.startRiding(jeep, true);
        Vec3 start = jeep.position();
        h.runAfterDelay(20, () -> {
            h.assertTrue(jeep.getControllingPassenger() == s, "the soldier has the wheel");
            h.assertTrue(jeep.position().distanceTo(start) < 0.5, "holding: it stays where it was boarded");
            boardBeside(jeep, p);
            h.assertTrue(jeep.getFirstPassenger() == s && jeep.gunner() == p,
                    "commander on the gun, soldier at the wheel: " + jeep.getPassengers());
            jeep.crewOrder(p, CrewOrderPayload.Action.DRIVE, h.absoluteVec(new Vec3(4.5, 2, 10.5)));
        });
        h.runAfterDelay(40, () -> h.assertTrue(jeep.position().z > start.z + 0.5, "under way: " + (jeep.position().z - start.z)));
        h.runAfterDelay(180, () -> {
            double moved = jeep.position().z - start.z;
            h.assertTrue(moved > 3.0, "drove down the range: " + moved);
            h.assertTrue(jeep.getZ() < h.absoluteVec(new Vec3(0, 0, 11)).z - jeep.type.length / 2, "stopped short of the wall");
            h.assertTrue(jeep.measuredSpeed < 0.01, "and stands: " + jeep.measuredSpeed);
            // hold the key: commander and soldier swap seats, and back
            jeep.crewOrder(p, CrewOrderPayload.Action.SWAP, Vec3.ZERO);
            h.assertTrue(jeep.getControllingPassenger() == p && jeep.gunnerSeatOccupant() == s, "commander drives: " + jeep.getPassengers());
            h.assertTrue(jeep.aiDriver() == null, "no AI at the wheel");
            jeep.crewOrder(p, CrewOrderPayload.Action.SWAP, Vec3.ZERO);
            h.assertTrue(jeep.getControllingPassenger() == s, "soldier drives again: " + jeep.getPassengers());
            h.succeed();
        });
    }

    /** A soldier does not run down its own side: the jeep waits for the commander standing in the way. */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "crew_wait")
    public static void soldierWaitsForFriendsInTheWay(GameTestHelper h) {
        VehicleEntity jeep = spawn(h, VehicleType.JEEP, new Vec3(4.5, 2, 1.5), 0f);
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 7.5));
        SoldierEntity s = SoldierEntity.recruit(p, SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(6.5, 2, 1.5)));
        s.startRiding(jeep, true);
        s.orderHold(h.absoluteVec(new Vec3(4.5, 2, 11.5)));
        float hp = p.getHealth();
        h.runAfterDelay(120, () -> {
            h.assertTrue(p.getHealth() >= hp, "commander not run over: " + p.getHealth());
            h.assertTrue(jeep.getZ() + jeep.type.length / 2 < p.getZ(), "the jeep stopped in front of them");
            h.succeed();
        });
    }

    /** A soldier pilot: waits on the ground, lifts off when sent, flies there high over the ground, lands when told. */
    @GameTest(template = RANGE, timeoutTicks = 700, batch = "crew_heli", skyAccess = true)
    public static void soldierFliesTheHelicopter(GameTestHelper h) {
        Vec3 base = h.absoluteVec(new Vec3(4.5, 2, 6.5));
        var forced = GroundVehicleGameTests.forceChunks(h, base, 2);
        forced.addAll(GroundVehicleGameTests.forceChunks(h, base.add(0, 0, 48), 2));
        VehicleEntity heli = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        SoldierEntity s = SoldierEntity.recruit(p, SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(7.5, 2, 1.5)));
        s.startRiding(heli, true);
        double y0 = heli.getY();
        float[] hpAloft = {0};
        Vec3 target = base.add(0, 0, 48);
        h.runAfterDelay(40, () -> {
            h.assertTrue(heli.onGround() && Math.abs(heli.getY() - y0) < 0.2, "parked: the pilot waits for orders");
            boardBeside(heli, p);
            h.assertTrue(heli.getFirstPassenger() == s && heli.gunnerSeatOccupant() == p, "commander in the front seat: " + heli.getPassengers());
            heli.crewOrder(p, CrewOrderPayload.Action.DRIVE, target);
        });
        h.runAfterDelay(260, () -> {
            h.assertTrue(heli.getY() > y0 + 10, "up and away: " + (heli.getY() - y0));
            h.assertTrue(heli.getZ() > base.z + 8, "heading for the target: " + (heli.getZ() - base.z));
        });
        h.runAfterDelay(450, () -> {
            double off = Math.hypot(heli.getX() - target.x, heli.getZ() - target.z);
            h.assertTrue(off < 12, "hovering over the target: " + off);
            h.assertTrue(heli.getY() > y0 + 10, "still well up: " + (heli.getY() - y0));
            hpAloft[0] = heli.getHealth();
            heli.crewOrder(p, CrewOrderPayload.Action.HALT, Vec3.ZERO);
        });
        h.runAfterDelay(640, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(heli.onGround(), "landed: " + (heli.getY() - y0));
            h.assertTrue(heli.getHealth() >= hpAloft[0], "softly: " + heli.getHealth() + " / " + hpAloft[0]);
            heli.ejectPassengers();
            heli.discard();
            s.discard();
            h.succeed();
        });
    }

    /** A soldier at the controls of an aeroplane in flight circles the point it was told to, high over the ground. */
    @GameTest(template = RANGE, timeoutTicks = 500, batch = "crew_plane", skyAccess = true)
    public static void soldierCirclesTheGunship(GameTestHelper h) {
        Vec3 centre = h.absoluteVec(new Vec3(4.5, 2, 6.5));
        var forced = GroundVehicleGameTests.forceChunks(h, centre, 8);
        VehicleEntity[] g = {null};
        SoldierEntity[] s = {null};
        double[] lowest = {Double.MAX_VALUE}, farthest = {0};
        h.runAfterDelay(5, () -> {
            g[0] = spawn(h, VehicleType.AC130, new Vec3(4.5, 50, 6.5), 0f);
            g[0].setFuel(200f);
            g[0].launch(g[0].maxSpeed() * 0.8, 0.8f);
            ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
            s[0] = SoldierEntity.recruit(p, SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(7.5, 2, 1.5)));
            s[0].startRiding(g[0], true);
            s[0].orderHold(centre);
        });
        for (int t = 40; t < 440; t += 10) {
            h.runAfterDelay(t, () -> {
                VehicleEntity v = g[0];
                lowest[0] = Math.min(lowest[0], v.getY() - centre.y);
                farthest[0] = Math.max(farthest[0], Math.hypot(v.getX() - centre.x, v.getZ() - centre.z));
            });
        }
        h.runAfterDelay(440, () -> {
            VehicleEntity v = g[0];
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(v.getControllingPassenger() == s[0], "the soldier flies it");
            h.assertTrue(!v.onGround() && lowest[0] > 25, "kept well up: lowest " + lowest[0]);
            h.assertTrue(farthest[0] < 130, "stayed round the point: farthest " + farthest[0]);
            h.assertTrue(v.speed() > v.stallSpeed(), "flying speed: " + v.speed());
            v.ejectPassengers();
            v.discard();
            s[0].discard();
            h.succeed();
        });
    }
}
