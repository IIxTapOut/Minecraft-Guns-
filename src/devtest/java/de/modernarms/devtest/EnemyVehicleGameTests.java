package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Mercenary crews at the wheel: a jeep patrol on its ring, a sortie and the way back, the helicopter. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class EnemyVehicleGameTests {
    private static final String RANGE = "range";

    private static VehicleEntity hostile(GameTestHelper h, VehicleType type, Vec3 abs, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        v.moveTo(abs.x, abs.y, abs.z, yaw, 0f);
        v.initNew();
        v.setFuel(type.fuelCapacity);
        for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.capacity);
        v.setFaction(VehicleEntity.MERCENARY);
        h.getLevel().addFreshEntity(v);
        return v;
    }

    private static MercenaryEntity crewman(GameTestHelper h, VehicleEntity v) {
        MercenaryEntity m = ModEntities.MERCENARY.get().create(h.getLevel());
        m.moveTo(v.getX(), v.getY(), v.getZ(), 0f, 0f);
        m.setRole(MercenaryRole.RIFLEMAN);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null);
        h.getLevel().addFreshEntity(m);
        m.startRiding(v, true);
        return m;
    }

    private static IronGolem dummy(GameTestHelper h, Vec3 abs) {
        IronGolem g = EntityType.IRON_GOLEM.create(h.getLevel());
        g.moveTo(abs.x, abs.y, abs.z, 0f, 0f);
        g.setNoAi(true);
        g.setInvulnerable(true);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    /** Flat grass {@code halfWidth} to either side of {@code start} and {@code length} on in +z, clear above. */
    static void levelStrip(GameTestHelper h, Vec3 start, int halfWidth, int length) {
        var level = h.getLevel();
        // the vehicle stands on the world's own ground, one block under the structure's floor level
        int top = net.minecraft.core.BlockPos.containing(start).getY() - 3;
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dx = -halfWidth; dx <= halfWidth; dx++)
            for (int dz = -1; dz <= length; dz++)
                for (int y = top - 2; y <= top + 8; y++) {
                    p.set(Math.floor(start.x) + dx, y, Math.floor(start.z) + dz);
                    var want = y < top ? net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()
                            : y == top ? net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()
                            : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
                    if (level.getBlockState(p) != want) level.setBlock(p, want, 2);
                }
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** A jeep patrol drives round its ring at speed, driver and gunner aboard. */
    @GameTest(template = RANGE, timeoutTicks = 700, batch = "enemy_patrol", skyAccess = true)
    public static void jeepPatrolDrivesItsRing(GameTestHelper h) {
        Vec3 c = h.absoluteVec(new Vec3(4.5, 2, 30.5));
        var forced = GroundVehicleGameTests.forceChunks(h, c, 3);
        double ring = 16;
        VehicleEntity jeep = hostile(h, VehicleType.JEEP, c.add(ring, 0, 0), 0f);
        MercenaryEntity driver = crewman(h, jeep), gunner = crewman(h, jeep);
        driver.setPatrol(c, ring);
        gunner.setPatrol(c, ring);
        double[] turned = {0}, last = {Double.NaN}, top = {0}, worst = {0};
        for (int t = 60; t < 640; t += 5) {
            h.runAfterDelay(t, () -> {
                double a = Math.atan2(jeep.getZ() - c.z, jeep.getX() - c.x);
                if (!Double.isNaN(last[0])) turned[0] += Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(a - last[0])));
                last[0] = a;
                top[0] = Math.max(top[0], jeep.measuredSpeed);
                worst[0] = Math.max(worst[0], Math.abs(flat(jeep.position(), c) - ring));
            });
        }
        h.runAfterDelay(650, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(jeep.getControllingPassenger() == driver && jeep.gunner() == gunner, "crewed: " + jeep.getPassengers());
            h.assertTrue(turned[0] > 270, "went round: " + turned[0] + " degrees");
            h.assertTrue(top[0] > jeep.maxSpeed() * 0.5, "at speed: " + top[0]);
            h.assertTrue(worst[0] < 9, "on the ring: off by " + worst[0]);
            jeep.ejectPassengers();
            jeep.discard();
            driver.discard();
            gunner.discard();
            h.succeed();
        });
    }

    /** A crewman in a parked jeep drives out at a target until in range of the gun, and back to its place after. */
    @GameTest(template = RANGE, timeoutTicks = 800, batch = "enemy_sortie", skyAccess = true)
    public static void crewDrivesOutAndBack(GameTestHelper h) {
        // outside the test structure (its barrier shell): open ground
        Vec3 start = h.absoluteVec(new Vec3(4.5, 2, 18.5));
        var forced = GroundVehicleGameTests.forceChunks(h, start.add(0, 0, 36), 5);
        // earlier tests' shells can leave craters out here: level the strip it drives on
        levelStrip(h, start, 8, 76);
        VehicleEntity jeep = hostile(h, VehicleType.JEEP, start, 0f);
        MercenaryEntity m = crewman(h, jeep);
        IronGolem[] g = {null};
        double[] closest = {Double.MAX_VALUE};
        int[] shots = {0};
        StringBuilder trace = new StringBuilder();
        h.runAfterDelay(20, () -> {
            h.assertTrue(flat(jeep.position(), start) < 0.5, "waits at its place: " + jeep.position().subtract(start) + " " + m.getTarget());
            g[0] = dummy(h, start.add(0, 0, 70));
            m.setTarget(g[0]);
        });
        for (int t = 30; t < 400; t += 5) {
            h.runAfterDelay(t, () -> {
                closest[0] = Math.min(closest[0], flat(jeep.position(), g[0].position()));
                if (h.getTick() % 20 == 0) {
                    var ahead = net.minecraft.core.BlockPos.containing(jeep.position().add(jeep.getLookAngle().multiply(3, 0, 3)));
                    trace.append(String.format(" [%d: %.1f,%.1f,%.1f yaw %.0f v %.2f goal %s block %s]", h.getTick(),
                            jeep.getX() - start.x, jeep.getY() - start.y, jeep.getZ() - start.z, jeep.getYRot(), jeep.measuredSpeed,
                            m.goalSelector.getAvailableGoals().stream().filter(x -> x.isRunning()).map(x -> x.getGoal().getClass().getSimpleName()).toList(),
                            h.getLevel().getBlockState(ahead).getBlock().getName().getString()));
                }
                // mock players other tests leave behind in the world can catch its eye; when that target goal lets go
                // it clears the target too - keep it on the golem
                if (m.getTarget() != g[0]) m.setTarget(g[0]);
            });
        }
        h.runAfterDelay(400, () -> {
            double d = flat(jeep.position(), g[0].position());
            h.assertTrue(closest[0] < 40, "drove out at it: " + closest[0] + " target " + m.getTarget() + " riding " + m.isPassenger()
                    + " driver " + jeep.getControllingPassenger() + " fuel " + jeep.getFuel() + " golem " + g[0].isAlive() + " " + g[0].position().subtract(start)
                    + " ground " + h.getLevel().getBlockState(net.minecraft.core.BlockPos.containing(start.add(0, -1, 20))) + trace);
            h.assertTrue(d > 10, "stood off: " + d);
            h.assertTrue(jeep.measuredSpeed < 0.05, "stands and fights: " + jeep.measuredSpeed);
            shots[0] = jeep.getAmmo(VehicleWeapon.HMG);
            Vec3 muzzle = jeep.muzzlePos(VehicleWeapon.HMG), aim = g[0].position().add(0, 1.5, 0);
            var clip = h.getLevel().clip(new net.minecraft.world.level.ClipContext(muzzle, aim, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, m));
            h.assertTrue(shots[0] < VehicleWeapon.HMG.capacity, "the driver works the gun: " + shots[0] + " gunner " + jeep.gunner()
                    + " weapon " + jeep.currentWeapon() + " target " + m.getTarget() + " dist " + d + " clip " + clip.getType() + " at "
                    + net.minecraft.core.BlockPos.containing(clip.getLocation()).subtract(net.minecraft.core.BlockPos.containing(start)) + " "
                    + h.getLevel().getBlockState(clip.getBlockPos()) + " gunDir " + jeep.gunDirection() + " want " + aim.subtract(muzzle).normalize()
                    + " goals " + m.goalSelector.getAvailableGoals().stream().filter(x -> x.isRunning()).map(x -> x.getGoal().getClass().getSimpleName()).toList());
            g[0].discard();
            m.setTarget(null);
        });
        h.runAfterDelay(780, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            double home = flat(jeep.position(), start);
            h.assertTrue(home < 4, "back at its place: " + home);
            jeep.ejectPassengers();
            jeep.discard();
            m.discard();
            h.succeed();
        });
    }

    /** The helicopter comes in aloft, goes for the target and hovers off it with the gunner firing. */
    @GameTest(template = RANGE, timeoutTicks = 600, batch = "enemy_heli", skyAccess = true)
    public static void mercenaryHelicopterAttacks(GameTestHelper h) {
        Vec3 target = h.absoluteVec(new Vec3(4.5, 2, 6.5));
        var forced = GroundVehicleGameTests.forceChunks(h, target, 3);
        forced.addAll(GroundVehicleGameTests.forceChunks(h, target.add(0, 0, 60), 2));
        VehicleEntity[] heli = {null};
        MercenaryEntity[] crew = {null, null};
        IronGolem golem = dummy(h, target);
        double[] lowest = {Double.MAX_VALUE};
        h.runAfterDelay(5, () -> {
            heli[0] = hostile(h, VehicleType.HELICOPTER, target.add(0, 30, 60), 180f);
            heli[0].rotor = heli[0].prevRotor = 1f;
            crew[0] = crewman(h, heli[0]);
            crew[1] = crewman(h, heli[0]);
            for (MercenaryEntity m : crew) {
                m.setPatrol(target, 26);
                m.setTarget(golem);
            }
        });
        for (int t = 20; t < 520; t += 10) h.runAfterDelay(t, () -> lowest[0] = Math.min(lowest[0], heli[0].getY() - target.y));
        h.runAfterDelay(520, () -> {
            VehicleEntity v = heli[0];
            GroundVehicleGameTests.unforce(h, forced);
            double off = flat(v.position(), target);
            h.assertTrue(lowest[0] > 6, "never came down: lowest " + lowest[0]);
            h.assertTrue(off < 32, "came for the target: " + off);
            h.assertTrue(v.getAmmo(VehicleWeapon.CHAIN_GUN) < VehicleWeapon.CHAIN_GUN.capacity,
                    "the gunner fires: " + v.getAmmo(VehicleWeapon.CHAIN_GUN));
            v.ejectPassengers();
            v.discard();
            for (MercenaryEntity m : crew) m.discard();
            golem.discard();
            h.succeed();
        });
    }
}
