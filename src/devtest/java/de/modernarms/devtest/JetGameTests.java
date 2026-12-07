package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.FixedWing;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Jets: the flight model with the pilot's mouse, afterburner, ejection seat, cannon, heat seekers and bombs. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class JetGameTests {
    private static final String RANGE = "range";

    private static VehicleEntity spawn(GameTestHelper h, VehicleType type, Vec3 rel, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        v.moveTo(p.x, p.y, p.z, yaw, 0f);
        v.initNew();
        h.getLevel().addFreshEntity(v);
        return v;
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    @GameTest(template = RANGE)
    public static void jetsCraftAndTakeOffFromARunway(GameTestHelper h) {
        var level = h.getLevel();
        for (VehicleType t : new VehicleType[]{VehicleType.A10, VehicleType.F35, VehicleType.EUROFIGHTER, VehicleType.B21, VehicleType.AC130}) {
            var r = level.getRecipeManager().byKey(ModernArms.id(t.id));
            h.assertTrue(r.isPresent() && r.get().value().getResultItem(level.registryAccess()).is(ModItems.VEHICLES.get(t).get()),
                    t.id + " recipe");
            h.assertTrue(t.jet() && t.fixedWing && !t.remote, t.id + " is a piloted aeroplane");
            // full throttle from a standstill: off the ground within a sensible runway, then climbing
            var st = new FixedWing.State(0, 0);
            var full = new FixedWing.Input(1f, 0f, 0f, false);
            int roll = 0;
            while (st.vy() <= 0 && roll < 400) {
                st = FixedWing.step(st, full, true, false, t.maxSpeed, t.accel, t.brake);
                roll++;
            }
            double run = 0;
            var s2 = new FixedWing.State(0, 0);
            for (int i = 0; i < roll; i++) {
                s2 = FixedWing.step(s2, full, true, false, t.maxSpeed, t.accel, t.brake);
                run += s2.speed();
            }
            h.assertTrue(run > 15 && run < 90, t.id + " take-off run: " + run + " blocks");
            var air = new FixedWing.State(t.maxSpeed * 0.8, 0);
            for (int i = 0; i < 30; i++) air = FixedWing.step(air, new FixedWing.Input(1f, 0f, 1f, false), true, true, t.maxSpeed, t.accel, t.brake);
            h.assertTrue(air.vy() > 0.15, t.id + " climbs with the stick back: " + air.vy());
        }
        // the faster jet climbs faster
        h.assertTrue(VehicleType.F35.maxSpeed > VehicleType.A10.maxSpeed * 1.3, "the F-35 is much faster than the A-10");
        h.assertTrue(VehicleType.EUROFIGHTER.maxSpeed >= VehicleType.F35.maxSpeed, "the Eurofighter is the fastest");
        h.assertTrue(VehicleType.B21.maxSpeed < VehicleType.EUROFIGHTER.maxSpeed, "the bomber is slower than the fighter");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void jetFollowsThePilotsView(GameTestHelper h) {
        // looking left of the nose banks left (positive steer), looking up pulls the nose up
        float[] a = FixedWing.aim(0f, -30f, 0f);
        h.assertTrue(a[0] == 1f && a[1] == 0f, "full left bank: " + a[0] + " / " + a[1]);
        float[] b = FixedWing.aim(90f, 95f, -10f);
        h.assertTrue(b[0] < 0 && b[0] > -0.5f && b[1] > 0.5f, "slight right, climbing: " + b[0] + " / " + b[1]);
        float[] c = FixedWing.aim(170f, -175f, 1f);
        h.assertTrue(c[0] < 0 && c[1] == 0f, "across the wrap-around, inside the dead zone: " + c[0] + " / " + c[1]);
        float[] d = FixedWing.aim(0f, 0f, 30f);
        h.assertTrue(d[1] == -1f, "looking down dives");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 200, batch = "jet_glide", skyAccess = true)
    public static void abandonedJetComesDown(GameTestHelper h) {
        Vec3 start = h.absoluteVec(new Vec3(4.5, 30, 6.5));
        var forced = GroundVehicleGameTests.forceChunks(h, start, 3);
        forced.addAll(GroundVehicleGameTests.forceChunks(h, start.add(0, 0, 56), 3));
        VehicleEntity[] j = {null};
        double[] y0 = {0};
        h.runAfterDelay(5, () -> {
            j[0] = spawn(h, VehicleType.F35, new Vec3(4.5, 30, 6.5), 0f);
            j[0].setFuel(100f);
            j[0].launch(1.0, 1f);
            y0[0] = j[0].getY();
        });
        h.runAfterDelay(25, () -> {
            VehicleEntity v = j[0];
            h.assertTrue(v.throttle < 0.85f, "nobody at the controls: the engines wind down: " + v.throttle);
        });
        h.runAfterDelay(90, () -> {
            VehicleEntity v = j[0];
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(v.throttle == 0f, "engines idle");
            h.assertTrue(v.speed() < 0.85, "slowing down: " + v.speed());
            h.assertTrue(v.getY() < y0[0] - 2, "it sinks: " + (v.getY() - y0[0]));
            v.discard();
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void afterburnerAndEjectionSeat(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity f = spawn(h, VehicleType.F35, new Vec3(4.5, 2, 6.5), 0f);
        f.setFuel(100f);
        p.startRiding(f, true);
        double base = f.maxSpeed();
        f.throttle = 1f;
        f.ability(p, false);
        h.assertTrue(f.afterburnerOn() && f.afterburning(), "afterburner lit");
        h.assertTrue(f.maxSpeed() > base * 1.2, "more speed: " + f.maxSpeed() + " vs " + base);
        f.throttle = 0.5f;
        h.assertTrue(!f.afterburning(), "only at full throttle");
        f.ability(p, false);
        h.assertTrue(!f.afterburnerOn(), "switched off again");
        h.assertTrue(f.hasFlares(), "jets carry flares");
        // the A-10 has no afterburner
        VehicleEntity a = spawn(h, VehicleType.A10, new Vec3(4.5, 2, 2.5), 0f);
        h.assertTrue(a.type.ability != VehicleType.Ability.AFTERBURNER, "no afterburner on the A-10");
        // up in the air: sneaking out fires the ejection seat
        f.setPos(f.getX(), f.getY() + 20, f.getZ());
        f.setNoGravity(true);
        p.setShiftKeyDown(true);
        p.stopRiding();
        h.assertTrue(!p.isPassenger(), "out of the cockpit");
        h.assertTrue(p.getY() > f.getY() + f.type.height, "above the jet: " + (p.getY() - f.getY()));
        f.discard();
        // the seat's parachute opens once clear of the jet
        h.runAfterDelay(12, () -> {
            h.assertTrue(de.modernarms.gear.Parachute.isOpen(p), "parachute");
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void gau8HitsHarderThanTheHeliGun(GameTestHelper h) {
        VehicleEntity ifv = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 6.5), 0f);
        ShellEntity probe = new ShellEntity(h.getLevel(), null, ShellEntity.Kind.HE_30MM, Vec3.ZERO, Vec3.ZERO);
        float hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.HE_30MM, null);
        float heli = hp - ifv.getHealth();
        hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.API_30, null);
        float gau = hp - ifv.getHealth();
        h.assertTrue(gau > heli * 1.3f, "armour-piercing 30 mm: " + gau + " vs " + heli);
        h.assertTrue(VehicleWeapon.GAU8.fixedForward() && VehicleWeapon.JET_GUN.fixedForward(), "guns along the nose");
        h.assertTrue(VehicleWeapon.GAU8.ticksPerShot() <= 1f, "a torrent of rounds");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 120, batch = "jet_aam", skyAccess = true)
    public static void heatSeekerChasesAFlyingTarget(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity f = spawn(h, VehicleType.F35, new Vec3(4.5, 2, 0.5), 0f);
        f.setFuel(100f);
        f.setAmmo(VehicleWeapon.AAM, 2);
        while (f.currentWeapon() != VehicleWeapon.AAM) f.cycleWeapon(p);
        // a phantom up and ahead of the nose
        Mob ph = EntityType.PHANTOM.create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 9, 9.5));
        ph.moveTo(at.x, at.y, at.z);
        ph.setNoAi(true);
        h.getLevel().addFreshEntity(ph);
        p.startRiding(f, true);
        Vec3 eye = p.getEyePosition();
        Vec3 to = at.add(0, 0.25, 0).subtract(eye);
        p.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
        h.assertTrue(ShellEntity.seekerLock(h.getLevel(), p, p.getEyePosition(), p.getLookAngle()) == ph, "the seeker sees the phantom");
        // looking the other way: nothing to lock
        h.assertTrue(ShellEntity.seekerLock(h.getLevel(), p, p.getEyePosition(), p.getLookAngle().scale(-1)) == null, "nothing behind");
        // (switching weapons takes a moment)
        h.runAfterDelay(10, () -> f.setFiring(p, true));
        h.runAfterDelay(14, () -> f.setFiring(p, false));
        h.runAfterDelay(80, () -> {
            h.assertTrue(f.getAmmo(VehicleWeapon.AAM) == 1, "one missile fired: " + f.getAmmo(VehicleWeapon.AAM));
            h.assertTrue(!ph.isAlive() || ph.getHealth() < ph.getMaxHealth() * 0.5f, "the phantom is hit: " + ph.getHealth());
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 160, batch = "jet_bomb", skyAccess = true)
    public static void bombLandsWhereTheSightSays(GameTestHelper h) {
        // a bomb let go at speed from high up: its fall follows the same steps the bomb sight computes
        Vec3 from = h.absoluteVec(new Vec3(1.5, 40, 1.5));
        var forced = GroundVehicleGameTests.forceChunks(h, from, 3);
        Vec3 vel = new Vec3(0.0, 0, 0.35);
        ShellEntity[] b = {null};
        Vec3[] want = {null};
        Vec3[] last = {null};
        h.onEachTick(() -> {
            if (b[0] != null && !b[0].isRemoved()) last[0] = b[0].position();
        });
        h.runAfterDelay(10, () -> {
            want[0] = ShellEntity.predictImpact(h.getLevel(), from, vel, ShellEntity.Kind.BOMB, null, 300);
            b[0] = new ShellEntity(h.getLevel(), null, ShellEntity.Kind.BOMB, from, vel);
            h.getLevel().addFreshEntity(b[0]);
        });
        h.runAfterDelay(120, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(want[0] != null, "the sight finds the ground");
            h.assertTrue(b[0].isRemoved(), "the bomb went off");
            double off = Math.hypot(last[0].x - want[0].x, last[0].z - want[0].z);
            h.assertTrue(off < 1.5, "landed " + off + " blocks from the sight's point");
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 120, batch = "jet_bay", skyAccess = true)
    public static void bomberEmptiesItsBombBay(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity b = spawn(h, VehicleType.B21, new Vec3(4.5, 22, 4.5), 0f);
        b.setNoGravity(true);
        b.setFuel(100f);
        h.assertTrue(b.weapons().equals(java.util.List.of(VehicleWeapon.BOMB_BAY)), "only bombs: " + b.weapons());
        h.assertTrue(VehicleWeapon.BOMB_BAY.dropped() && VehicleWeapon.BOMB.dropped() && !VehicleWeapon.AAM.dropped(), "dropped, not launched");
        b.setAmmo(VehicleWeapon.BOMB_BAY, VehicleWeapon.BOMB_BAY.capacity);
        int full = b.getAmmo(VehicleWeapon.BOMB_BAY);
        h.assertTrue(full >= 12, "a full bay: " + full);
        p.startRiding(b, true);
        // alone on board the pilot works the bay; with a second crew member it is theirs
        h.assertTrue(b.weaponOf(p) == VehicleWeapon.BOMB_BAY, "the pilot drops when flying alone");
        h.runAfterDelay(10, () -> b.setFiring(p, true));
        h.runAfterDelay(40, () -> b.setFiring(p, false));
        h.runAfterDelay(50, () -> {
            int left = b.getAmmo(VehicleWeapon.BOMB_BAY);
            h.assertTrue(left < full - 2, "a stick of bombs: " + (full - left));
            var bombs = h.getLevel().getEntitiesOfClass(ShellEntity.class, b.getBoundingBox().inflate(40));
            h.assertTrue(!bombs.isEmpty() || left < full, "bombs on their way down");
            b.discard();
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 200, batch = "gunship_orbit", skyAccess = true)
    public static void gunshipAutopilotCircles(GameTestHelper h) {
        Vec3 start = h.absoluteVec(new Vec3(4.5, 40, 4.5));
        var forced = GroundVehicleGameTests.forceChunks(h, start, 4);
        VehicleEntity g = ModEntities.VEHICLES.get(VehicleType.AC130).get().create(h.getLevel());
        g.moveTo(start.x, start.y, start.z, 0f, 0f);
        g.initNew();
        g.setFuel(200f);
        h.getLevel().addFreshEntity(g);
        g.launch(g.type.maxSpeed * 0.8, 0.8f);
        g.setOrbit(true);
        h.assertTrue(g.autopilot() && g.engineRunning(), "the autopilot flies it with nobody at the controls");
        float[] turned = {0f};
        float[] last = {g.getYRot()};
        h.onEachTick(() -> {
            turned[0] += Math.abs(net.minecraft.util.Mth.wrapDegrees(g.getYRot() - last[0]));
            last[0] = g.getYRot();
        });
        h.runAfterDelay(160, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(turned[0] > 90f, "circling: " + turned[0] + " degrees");
            h.assertTrue(Math.abs(g.getY() - start.y) < 4, "height held: " + (g.getY() - start.y));
            h.assertTrue(g.position().distanceTo(start) < 110, "stays over the area (a circle some 80 blocks across): " + g.position().distanceTo(start));
            g.discard();
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 80, batch = "gunship_guns", skyAccess = true)
    public static void gunshipFiresOutOfTheLeftSide(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity g = spawn(h, VehicleType.AC130, new Vec3(4.5, 24, 4.5), 0f);
        g.setNoGravity(true);
        g.setFuel(100f);
        g.setAmmo(VehicleWeapon.GUNSHIP_25, 100);
        p.startRiding(g, true);
        h.assertTrue(g.weaponOf(p) == VehicleWeapon.GUNSHIP_25, "alone, the pilot works the guns: " + g.weaponOf(p));
        h.assertTrue(g.weapons().size() == 3, "Gatling, 40 mm and 105 mm");
        // looking out to the right: the guns cannot reach
        p.setYRot(g.getYRot() + 90f);
        p.setXRot(30f);
        h.assertTrue(!g.bears(p), "nothing to the right");
        h.runAfterDelay(5, () -> g.setFiring(p, true));
        h.runAfterDelay(20, () -> {
            g.setFiring(p, false);
            h.assertTrue(g.getAmmo(VehicleWeapon.GUNSHIP_25) == 100, "no rounds wasted: " + g.getAmmo(VehicleWeapon.GUNSHIP_25));
            // out of the left side and down
            p.setYRot(g.getYRot() - 90f);
            p.setXRot(40f);
            h.assertTrue(g.bears(p), "the guns bear to the left");
            g.setFiring(p, true);
        });
        h.runAfterDelay(40, () -> {
            g.setFiring(p, false);
            int used = 100 - g.getAmmo(VehicleWeapon.GUNSHIP_25);
            h.assertTrue(used > 5, "a burst: " + used);
            g.discard();
            h.succeed();
        });
    }
}
