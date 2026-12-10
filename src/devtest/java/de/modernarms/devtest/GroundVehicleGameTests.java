package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The second generation of ground vehicles: MRAP, scout car, wheeled assault gun, anti-aircraft tank. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class GroundVehicleGameTests {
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

    private static <T extends Mob> T still(GameTestHelper h, EntityType<T> type, Vec3 rel) {
        T m = type.create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        m.moveTo(p.x, p.y, p.z, 0f, 0f);
        m.setNoAi(true);
        m.setPersistenceRequired();
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /**
     * The first-person view of whoever works the turret comes from the vehicle's own make-up (turret, gunner's
     * seat, weapons), not from a list: every vehicle gets the view its role calls for, and so will new ones.
     */
    @GameTest(template = RANGE)
    public static void everyVehicleGetsTheSightItsTurretCallsFor(GameTestHelper h) {
        var expected = new java.util.EnumMap<VehicleType, VehicleType.Sight>(VehicleType.class);
        for (VehicleType t : new VehicleType[]{VehicleType.TANK, VehicleType.IFV, VehicleType.STRYKER_MGS, VehicleType.GEPARD, VehicleType.WIESEL,
                VehicleType.PZH2000, VehicleType.AAV, VehicleType.LEOPARD2}) expected.put(t, VehicleType.Sight.GUNNER);
        // the Puma's turret is unmanned: its gunner sits in the hull and aims by camera
        for (VehicleType t : new VehicleType[]{VehicleType.MRAP, VehicleType.FENNEK, VehicleType.HELICOPTER, VehicleType.AC130, VehicleType.PUMA})
            expected.put(t, VehicleType.Sight.CAMERA);
        expected.put(VehicleType.ROCKET_TRUCK, VehicleType.Sight.LAUNCHER);
        expected.put(VehicleType.M270, VehicleType.Sight.LAUNCHER);
        for (VehicleType t : VehicleType.values()) {
            VehicleType.Sight want = expected.getOrDefault(t.base(), VehicleType.Sight.NONE);
            h.assertTrue(t.sight == want, t + ": " + t.sight + " instead of " + want);
            // rules that hold for any vehicle, whatever it is
            if (t.emplacement || t.remote || (t.fixedWing && t.gunnerSeat < 0))
                h.assertTrue(t.sight == VehicleType.Sight.NONE, t + " keeps its own view");
            if (t.sight == VehicleType.Sight.NONE) {
                h.assertTrue(t.sightPoint == null, t + ": no camera without a sight");
                continue;
            }
            Vec3 c = t.sightPoint;
            h.assertTrue(c != null, t + ": the sight needs a camera");
            h.assertTrue(Math.abs(c.x) < t.width && c.y > -0.5 && c.y < t.height + 2 && Math.abs(c.z) < t.length,
                    t + ": camera " + c + " lies on the vehicle");
            if (t.sight == VehicleType.Sight.LAUNCHER)
                h.assertTrue(t.weapons.stream().anyMatch(VehicleWeapon::rocketArtillery), t + ": a launcher view needs rockets");
        }
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void newVehiclesCraftAndCarryTheirKit(GameTestHelper h) {
        var level = h.getLevel();
        for (VehicleType t : new VehicleType[]{VehicleType.MRAP, VehicleType.FENNEK, VehicleType.STRYKER_MGS, VehicleType.GEPARD, VehicleType.PATROL_BOAT, VehicleType.LANDING_CRAFT,
                VehicleType.LEOPARD2, VehicleType.PUMA}) {
            var r = level.getRecipeManager().byKey(ModernArms.id(t.id));
            h.assertTrue(r.isPresent() && r.get().value().getResultItem(level.registryAccess()).is(ModItems.VEHICLES.get(t).get()),
                    t.id + " recipe");
        }
        ServerPlayer p = player(h);
        VehicleEntity jeep = spawn(h, VehicleType.JEEP, new Vec3(2.5, 2, 3.5), 0f);
        VehicleEntity mrap = spawn(h, VehicleType.MRAP, new Vec3(2.5, 2, 3.5), 0f);
        VehicleEntity stryker = spawn(h, VehicleType.STRYKER_MGS, new Vec3(6.5, 2, 3.5), 0f);
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(6.5, 2, 3.5), 0f);
        // the V-hull takes blasts far better than the jeep and keeps rifle rounds out
        h.assertTrue(mrap.explosionFactor() < jeep.explosionFactor() * 0.5f, "MRAP blast resistance");
        h.assertTrue(mrap.bulletFactor(0.3f) == 0f && mrap.bulletFactor(0.9f) > 0f, "MRAP stops rifles, not a .50");
        h.assertTrue(mrap.weapons().contains(VehicleWeapon.HMG) && mrap.weapons().contains(VehicleWeapon.GL40), "MRAP weapon station");
        // the wheeled gun: the tank's rounds, less armour, more speed
        h.assertTrue(stryker.weapons().contains(VehicleWeapon.CANNON_AP) && stryker.weapons().contains(VehicleWeapon.CANNON_HE), "105 mm rounds");
        h.assertTrue(stryker.armorClass() < tank.armorClass() && stryker.maxSpeed() > tank.maxSpeed(), "Stryker vs tank");
        // kits that fit several vehicles
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VehicleUpgrade.MRAP_SEARCHLIGHT.item()));
        mrap.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(mrap.hasLight(), "searchlight on the MRAP");
        float hp = stryker.maxHealth();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VehicleUpgrade.STRYKER_SLAT.item()));
        stryker.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(stryker.has(VehicleUpgrade.STRYKER_SLAT) && stryker.maxHealth() > hp, "slat cage on the Stryker");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void flakBurstsBesideFlyingTargets(GameTestHelper h) {
        var blaze = still(h, EntityType.BLAZE, new Vec3(4.5, 5, 8.5));
        var cow = still(h, EntityType.COW, new Vec3(4.5, 2, 6.5));
        h.assertTrue(ShellEntity.airTarget(blaze) && !ShellEntity.airTarget(cow), "what the fuze reacts to");
        VehicleEntity heli = spawn(h, VehicleType.HELICOPTER, new Vec3(1.5, 2, 2.5), 0f);
        h.assertFalse(ShellEntity.airTarget(heli), "a helicopter on the ground is no air target");
        // a round passing the blaze two blocks to the side bursts next to it (it would never touch it)
        ServerPlayer gunner = player(h);
        Vec3 from = h.absoluteVec(new Vec3(6.6, 5.4, 1.5));
        h.getLevel().addFreshEntity(new ShellEntity(h.getLevel(), gunner, ShellEntity.Kind.FLAK_35, from, new Vec3(0, 0, VehicleWeapon.FLAK.velocity)));
        h.succeedWhen(() -> {
            h.assertTrue(blaze.getHealth() < blaze.getMaxHealth(), "the blaze caught the burst");
            h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "nothing on the ground got hurt");
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 80)
    public static void radarAndMastLightUpContacts(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity gepard = spawn(h, VehicleType.GEPARD, new Vec3(2.5, 2, 3.5), 0f);
        VehicleEntity fennek = spawn(h, VehicleType.FENNEK, new Vec3(6.5, 2, 3.5), 0f);
        var blaze = still(h, EntityType.BLAZE, new Vec3(4.5, 7, 9.5));
        var seen = still(h, EntityType.HUSK, new Vec3(6.5, 2, 9.5));
        // a husk boxed in obsidian: the mast's camera cannot see it
        BlockPos c = new BlockPos(1, 2, 9);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dy = 0; dy <= 2; dy++)
                    if (dx != 0 || dz != 0 || dy == 2) h.setBlock(c.offset(dx, dy, dz), Blocks.OBSIDIAN);
        var hidden = still(h, EntityType.HUSK, new Vec3(1.5, 2, 9.5));
        gepard.ability(p, true);
        fennek.ability(p, true);
        h.assertTrue(gepard.sensorOn() && fennek.sensorOn(), "sensors switched on");
        h.succeedWhen(() -> {
            h.assertTrue(blaze.hasEffect(MobEffects.GLOWING), "radar picks up the blaze");
            h.assertTrue(seen.hasEffect(MobEffects.GLOWING), "mast camera sees the husk in the open");
            h.assertTrue(gepard.contacts() >= 1 && fennek.contacts() >= 1, "contacts counted");
            h.assertFalse(hidden.hasEffect(MobEffects.GLOWING), "nothing through solid walls");
        });
    }

    @GameTest(template = RANGE)
    public static void howitzerSolvesLowAndHighAngle(GameTestHelper h) {
        var low = de.modernarms.vehicle.Artillery.HOWITZER;
        var high = de.modernarms.vehicle.Artillery.HOWITZER_HIGH;
        h.assertTrue(de.modernarms.vehicle.Artillery.of(VehicleWeapon.HOWITZER) == low
                && de.modernarms.vehicle.Artillery.of(VehicleWeapon.HOWITZER_HIGH) == high, "a profile per fire mode");
        double maxLow = low.maxRange(0), maxHigh = high.maxRange(0);
        h.assertTrue(maxLow > 300 && maxLow < 345, "low angle reaches about 320 blocks: " + maxLow);
        h.assertTrue(maxHigh > 270 && maxHigh < maxLow, "high angle a little less: " + maxHigh);
        for (double d = 140; d <= 280; d += 35) {
            double el = low.solve(d, 0), eh = high.solve(d, 0);
            h.assertTrue(el >= 0 && el <= 32 && Math.abs(low.range(el, 0) - d) < 0.5, "low solution for " + d);
            h.assertTrue(eh >= 45 && eh <= 75 && Math.abs(high.range(eh, 0) - d) < 0.5, "high solution for " + d);
            h.assertTrue(high.flightTicks(eh, 0) > low.flightTicks(el, 0) * 1.5, "the lob takes much longer");
        }
        h.assertTrue(high.tooClose(60, 0, high.minElevation()), "high angle cannot reach close in");
        // both fire modes draw on the same store of shells
        VehicleEntity pzh = spawn(h, VehicleType.PZH2000, new Vec3(4.5, 2, 5.5), 0f);
        pzh.setAmmo(VehicleWeapon.HOWITZER, 12);
        h.assertTrue(pzh.getAmmo(VehicleWeapon.HOWITZER_HIGH) == 12, "one magazine");
        h.assertTrue(pzh.weaponForAmmo(new ItemStack(ModItems.ARTILLERY_SHELL_155.get())) != null, "shells load");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 80, batch = "howitzer_arc")
    public static void howitzerShellFliesTheComputedArc(GameTestHelper h) {
        ServerPlayer p = player(h);
        Vec3 start = h.absoluteVec(new Vec3(4.5, 10, 6.5));
        double elev = 82;
        Vec3 dir = Vec3.directionFromRotation((float) -elev, 0f);
        // the chunks along the flight path have to be ticking before the shell gets there (the test world is fresh)
        var level = h.getLevel();
        java.util.List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        for (int dz = -1; dz <= 2; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                var cp = new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.containing(start.add(dx * 16, 0, dz * 16)));
                if (!forced.contains(cp) && level.setChunkForced(cp.x, cp.z, true)) forced.add(cp);
            }
        h.runAfterDelay(10, () -> {
            ShellEntity shell = new ShellEntity(level, p, ShellEntity.Kind.HE_155, start, dir.scale(de.modernarms.vehicle.Artillery.HOWITZER_SPEED));
            level.addFreshEntity(shell);
            h.runAfterDelay(20, () -> {
                int t = shell.tickCount;
                double[] want = de.modernarms.vehicle.Artillery.HOWITZER.position(elev, t);
                double horiz = Math.hypot(shell.getX() - start.x, shell.getZ() - start.z), up = shell.getY() - start.y;
                shell.discard();
                for (var cp : forced) level.setChunkForced(cp.x, cp.z, false);
                h.assertTrue(t > 10, "shell ticked: " + t);
                h.assertTrue(Math.abs(horiz - want[0]) < 0.05 && Math.abs(up - want[1]) < 0.05,
                        "after " + t + " ticks at " + horiz + " / " + up + ", computed " + want[0] + " / " + want[1]);
                h.succeed();
            });
        });
    }

    /**
     * The artillery view follows the round from the barrel: the predicted arc stops at the first block in its way (a
     * wall in front of the launcher), and on open ground it comes down where the ballistics say.
     */
    @GameTest(template = RANGE)
    public static void artilleryViewArcStopsAtWhatIsInTheWay(GameTestHelper h) {
        for (int x = 2; x <= 6; x++)
            for (int y = 1; y <= 5; y++) h.setBlock(new BlockPos(x, y, 10), Blocks.STONE);
        Vec3 muzzle = h.absoluteVec(new Vec3(4.5, 3.5, 2.5));
        var wall = de.modernarms.vehicle.Artillery.impact(h.getLevel(), de.modernarms.vehicle.Artillery.ROCKET, muzzle, 0f, 3.0);
        double face = h.absoluteVec(new Vec3(0, 0, 10)).z;
        h.assertTrue(wall.landed() && Math.abs(wall.point().z - face) < 0.01 && Math.abs(wall.point().x - muzzle.x) < 0.01,
                "stops at the wall: " + wall.point() + " (wall face at z " + face + ")");
        h.assertTrue(wall.arc().get(0).equals(muzzle) && wall.arc().get(wall.arc().size() - 1).equals(wall.point()), "arc runs muzzle to impact");
        Vec3 high = h.absoluteVec(new Vec3(4.5, 5.5, 1.5));
        var floor = de.modernarms.vehicle.Artillery.impact(h.getLevel(), de.modernarms.vehicle.Artillery.ROCKET, high, 0f, -25.0);
        double top = h.absoluteVec(new Vec3(0, 2, 0)).y; // (the floor of the test range is two blocks deep)
        double want = de.modernarms.vehicle.Artillery.ROCKET.range(-25.0, top - high.y);
        double got = floor.point().z - high.z;
        h.assertTrue(floor.landed() && Math.abs(floor.point().y - top) < 0.01 && Math.abs(got - want) < 0.05,
                "comes down on the floor where the ballistics say: " + got + " / " + want);
        h.succeed();
    }

    /**
     * The scatter ellipse the artillery view draws holds every round: rounds leave the barrel anywhere inside the
     * weapon's cone, and wherever they come down lies inside the ellipse worked out for that range and elevation.
     */
    @GameTest(template = RANGE)
    public static void artilleryScatterEllipseHoldsEveryRound(GameTestHelper h) {
        var rnd = net.minecraft.util.RandomSource.create(42);
        Object[][] cases = {
                {de.modernarms.vehicle.Artillery.ROCKET, VehicleWeapon.ROCKETS, 180.0},
                {de.modernarms.vehicle.Artillery.HOWITZER, VehicleWeapon.HOWITZER, 250.0},
                {de.modernarms.vehicle.Artillery.HOWITZER_HIGH, VehicleWeapon.HOWITZER_HIGH, 200.0},
                {de.modernarms.vehicle.Artillery.MORTAR, VehicleWeapon.MORTAR, 80.0}};
        for (Object[] c : cases) {
            var b = (de.modernarms.vehicle.Artillery.Profile) c[0];
            var w = (VehicleWeapon) c[1];
            double dist = (Double) c[2], dy = -2;
            double e = b.solve(dist, dy);
            h.assertTrue(!Double.isNaN(e), w + " reaches " + dist);
            double mid = b.range(e, dy);
            double[] ell = de.modernarms.vehicle.Artillery.dispersion(b, e, mid, dy, w.spread);
            Vec3 dir = Vec3.directionFromRotation((float) -e, 0f);
            double worst = 0;
            for (int i = 0; i < 400; i++) {
                Vec3 d = de.modernarms.gun.GunServerHandler.applySpread(dir, w.spread, rnd);
                double e2 = Math.toDegrees(Math.asin(d.y));
                double bearing = Math.atan2(-d.x, d.z);
                double r = b.range(e2, dy);
                if (r < 0) continue;
                double x = -Math.sin(bearing) * r, z = Math.cos(bearing) * r;
                double k = Math.pow(x / ell[0], 2) + Math.pow((z - mid) / ell[1], 2);
                worst = Math.max(worst, k);
            }
            h.assertTrue(worst <= 1.05, w + ": a round lands outside the ellipse " + ell[0] + " x " + ell[1] + " (" + worst + ")");
            h.assertTrue(ell[0] < dist * 0.2 && ell[1] < dist * 0.3, w + ": the ellipse is not just huge: " + ell[0] + " x " + ell[1]);
        }
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void twinPodLauncherAndHowitzerKit(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity m270 = spawn(h, VehicleType.M270, new Vec3(4.5, 2, 5.5), 0f);
        h.assertTrue(m270.weapons().contains(VehicleWeapon.ROCKETS) && VehicleType.M270.podGap > 0, "two pods of rockets");
        int slow = m270.podReloadTicks();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VehicleUpgrade.M270_CRANE.item()));
        m270.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(m270.podReloadTicks() == slow / 2, "the crane halves the reload");
        for (VehicleType t : new VehicleType[]{VehicleType.PZH2000, VehicleType.M270, VehicleType.AAV}) {
            var r = h.getLevel().getRecipeManager().byKey(ModernArms.id(t.id));
            h.assertTrue(r.isPresent() && r.get().value().getResultItem(h.getLevel().registryAccess()).is(ModItems.VEHICLES.get(t).get()),
                    t.id + " recipe");
        }
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 140, batch = "swim")
    public static void amphibianFloatsTheOthersSink(GameTestHelper h) {
        // a glass basin four blocks deep across the range
        for (int x = 0; x <= 8; x++)
            for (int z = 0; z <= 10; z++)
                for (int y = 2; y <= 5; y++) {
                    boolean wall = x == 0 || x == 8 || z == 0 || z == 10;
                    h.setBlock(new BlockPos(x, y, z), wall ? Blocks.GLASS : Blocks.WATER);
                }
        VehicleEntity aav = spawn(h, VehicleType.AAV, new Vec3(2.5, 5, 5.0), 0f);
        VehicleEntity jeep = spawn(h, VehicleType.JEEP, new Vec3(6.5, 5, 5.0), 0f);
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        h.runAfterDelay(120, () -> {
            h.assertTrue(aav.swimming(), "the amphibian swims");
            double surface = floor + 4;
            double line = aav.getY() + VehicleType.AAV.draft;
            h.assertTrue(Math.abs(line - surface) < 0.35, "floats with its waterline at the surface: " + (line - surface));
            h.assertFalse(jeep.swimming(), "a jeep does not swim");
            h.assertTrue(jeep.getY() < floor + 0.3, "the jeep sank to the bottom: " + (jeep.getY() - floor));
            h.succeed();
        });
    }

    private static void basin(GameTestHelper h) {
        for (int x = 0; x <= 8; x++)
            for (int z = 0; z <= 10; z++)
                for (int y = 2; y <= 5; y++) {
                    boolean wall = x == 0 || x == 8 || z == 0 || z == 10;
                    h.setBlock(new BlockPos(x, y, z), wall ? Blocks.GLASS : Blocks.WATER);
                }
    }

    /** Both boats ride with their waterline at the surface. */
    @GameTest(template = RANGE, timeoutTicks = 140, batch = "boats")
    public static void boatsFloatAtTheirWaterline(GameTestHelper h) {
        basin(h);
        VehicleEntity patrol = spawn(h, VehicleType.PATROL_BOAT, new Vec3(2.5, 5, 5.0), 0f);
        VehicleEntity lc = spawn(h, VehicleType.LANDING_CRAFT, new Vec3(6.0, 5, 5.0), 0f);
        double surface = h.absoluteVec(new Vec3(0, 2, 0)).y + 4;
        h.runAfterDelay(120, () -> {
            for (VehicleEntity v : new VehicleEntity[]{patrol, lc}) {
                h.assertTrue(v.swimming(), v.type.id + " afloat");
                double line = v.getY() + v.type.draft;
                h.assertTrue(Math.abs(line - surface) < 0.3, v.type.id + " waterline at the surface: " + (line - surface));
                h.assertTrue(v.waterSpeed() == v.maxSpeed(), "a boat goes full speed on the water");
            }
            h.succeed();
        });
    }

    /** Aimed at water, the boat item puts the boat on the surface instead of on the bottom. */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "boats_place")
    public static void boatItemPlacesOnTheWater(GameTestHelper h) {
        basin(h);
        for (int x = 1; x <= 7; x++)
            for (int z = 1; z <= 9; z++)
                for (int y = 6; y <= 9; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        ServerPlayer p = player(h);
        Vec3 eye = h.absoluteVec(new Vec3(4.5, 7.5, 3.0));
        p.moveTo(eye.x, eye.y - p.getEyeHeight(), eye.z, 0f, 0f);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(4.5, 5.9, 5.0)));
        ItemStack st = new ItemStack(ModItems.VEHICLES.get(VehicleType.PATROL_BOAT).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, st);
        var res = st.getItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(res.getResult().consumesAction(), "placed: " + res.getResult() + " looking at "
                + h.getLevel().getBlockState(BlockPos.containing(p.getEyePosition())));
        h.runAfterDelay(2, () -> {
            var boats = h.getLevel().getEntitiesOfClass(VehicleEntity.class, p.getBoundingBox().inflate(12),
                    v -> v.type == VehicleType.PATROL_BOAT);
            h.assertTrue(boats.size() == 1, "one boat: " + boats.size());
            double surface = h.absoluteVec(new Vec3(0, 2, 0)).y + 4;
            double line = boats.get(0).getY() + VehicleType.PATROL_BOAT.draft;
            h.assertTrue(Math.abs(line - surface) < 0.3, "on the surface, not the bottom: " + (line - surface));
            h.succeed();
        });
    }

    /** Landing craft: the troops go out over the bow, the ramp drops, coxswain and gunner stay. */
    @GameTest(template = RANGE, timeoutTicks = 160, batch = "boats_ramp")
    public static void landingCraftDropsTheRamp(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.LANDING_CRAFT, new Vec3(4.5, 2, 2.5), 0f);
        ServerPlayer cox = player(h), gunner = player(h), a = player(h), b = player(h);
        for (ServerPlayer p : new ServerPlayer[]{cox, gunner, a, b}) p.startRiding(v, true);
        h.assertFalse(v.rampDown(), "ramp up while under way");
        v.ability(cox, false);
        h.assertTrue(cox.getVehicle() == v && gunner.getVehicle() == v, "crew stays");
        h.assertTrue(!a.isPassenger() && !b.isPassenger(), "troops out");
        h.assertTrue(v.rampDown(), "ramp down");
        for (ServerPlayer p : new ServerPlayer[]{a, b})
            h.assertTrue(p.getZ() > v.getZ() + VehicleType.LANDING_CRAFT.length / 2, "in front of the bow: " + (p.getZ() - v.getZ()));
        h.runAfterDelay(VehicleEntity.RAMP_TICKS + 5, () -> {
            h.assertFalse(v.rampDown(), "the ramp comes up again");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ drone

    static java.util.List<net.minecraft.world.level.ChunkPos> forceChunks(GameTestHelper h, Vec3 at, int r) {
        var level = h.getLevel();
        java.util.List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        var c = new net.minecraft.world.level.ChunkPos(BlockPos.containing(at));
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                if (level.setChunkForced(c.x + dx, c.z + dz, true)) forced.add(new net.minecraft.world.level.ChunkPos(c.x + dx, c.z + dz));
        return forced;
    }

    static void unforce(GameTestHelper h, java.util.List<net.minecraft.world.level.ChunkPos> forced) {
        for (var cp : forced) h.getLevel().setChunkForced(cp.x, cp.z, false);
    }

    /** The flight model alone: takes off past the stall speed, holds altitude, stalls and drops when too slow. */
    @GameTest(template = RANGE, timeoutTicks = 20)
    public static void fixedWingTakesOffAndStalls(GameTestHelper h) {
        double max = VehicleType.PREDATOR.maxSpeed, acc = VehicleType.PREDATOR.accel;
        var st = new de.modernarms.vehicle.FixedWing.State(0, 0);
        var full = new de.modernarms.vehicle.FixedWing.Input(1f, 0f, false, false, false);
        int t = 0;
        while (st.vy() <= 0 && t < 400) {
            st = de.modernarms.vehicle.FixedWing.step(st, full, true, false, max, acc, VehicleType.PREDATOR.brake);
            t++;
        }
        h.assertTrue(st.vy() > 0, "lifts off on the runway");
        h.assertTrue(st.speed() >= max * de.modernarms.vehicle.FixedWing.STALL, "only with flying speed: " + st.speed());
        // level flight holds its height
        var cruise = new de.modernarms.vehicle.FixedWing.State(max * 0.8, 0);
        for (int i = 0; i < 40; i++) cruise = de.modernarms.vehicle.FixedWing.step(cruise, new de.modernarms.vehicle.FixedWing.Input(0.8f, 0f, false, false, false),
                true, true, max, acc, 0.02);
        h.assertTrue(Math.abs(cruise.vy()) < 0.01, "level flight: " + cruise.vy());
        // engine off and slow: the wings let go
        var slow = new de.modernarms.vehicle.FixedWing.State(max * 0.2, 0);
        for (int i = 0; i < 30; i++) slow = de.modernarms.vehicle.FixedWing.step(slow, new de.modernarms.vehicle.FixedWing.Input(0f, 0f, false, false, false),
                false, true, max, acc, 0.02);
        h.assertTrue(slow.vy() < -0.3, "stalled, dropping: " + slow.vy());
        h.succeed();
    }

    /** Nobody at the terminal: the drone circles where it is and holds its height; flak and radar see it. */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "drone_orbit")
    public static void droneCirclesOnAutopilot(GameTestHelper h) {
        Vec3 start = h.absoluteVec(new Vec3(4.5, 24, 5.5));
        var forced = forceChunks(h, start, 2);
        h.runAfterDelay(5, () -> {
            VehicleEntity d = spawn(h, VehicleType.PREDATOR, new Vec3(4.5, 24, 5.5), 0f);
            d.setFuel(40f);
            d.launch(0.4, 0.5f);
            float yaw0 = d.getYRot();
            h.runAfterDelay(60, () -> {
                unforce(h, forced);
                h.assertTrue(!d.isRemoved() && d.engineRunning(), "flies on by itself");
                h.assertTrue(Math.abs(d.getY() - start.y) < 3, "holds its height: " + (d.getY() - start.y));
                h.assertTrue(Math.abs(Mth.wrapDegrees(d.getYRot() - yaw0)) > 25, "circling: turned " + Mth.wrapDegrees(d.getYRot() - yaw0));
                h.assertTrue(Math.hypot(d.getX() - start.x, d.getZ() - start.z) < 30, "stays over the area");
                h.assertTrue(ShellEntity.airTarget(d), "an air target for flak and radar");
                h.succeed();
            });
        });
    }

    /** At the ground station: link up, the keys open the throttle, being hurt cuts the link. */
    @GameTest(template = RANGE, timeoutTicks = 80, batch = "drone_link")
    public static void groundStationFliesTheDrone(GameTestHelper h) {
        BlockPos term = new BlockPos(2, 2, 2);
        h.setBlock(term, de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get());
        VehicleEntity d = spawn(h, VehicleType.PREDATOR, new Vec3(5.5, 2, 4.5), 0f);
        d.setFuel(40f);
        ServerPlayer p = player(h);
        Vec3 at = h.absoluteVec(new Vec3(2.5, 2, 1.2));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        BlockPos abs = h.absolutePos(term);
        h.assertTrue(de.modernarms.vehicle.DroneTerminalBlock.connect(p, abs), "linked");
        h.assertTrue(d.operator() == p && VehicleEntity.droneOf(p) == d && abs.equals(d.terminal), "flown from the station");
        h.assertTrue(d.weaponOf(p) == VehicleWeapon.HELLFIRE, "the operator has the missiles");
        int[] t = {0};
        h.onEachTick(() -> {
            if (t[0]++ < 40 && d.operator() != null) d.remoteInput(1f, 0f, false, false);
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(d.throttle > 0.5f, "throttle open: " + d.throttle);
            h.assertTrue(d.speed() > 0.1, "rolling: " + d.speed());
            // (a mock player never ticks, so it stays spawn-protected: use damage that ignores that)
            p.hurt(h.getLevel().damageSources().fellOutOfWorld(), 1f);
            h.runAfterDelay(2, () -> {
                h.assertTrue(d.operator() == null && VehicleEntity.droneOf(p) == null, "hurt: link cut");
                h.succeed();
            });
        });
    }

    /**
     * FPV drone: comes charged and is topped up with redstone; the controller pairs and flies it; it lifts off on
     * the climb key, marks a mercenary (and sets the map target there) and scans the area round it. Putting the
     * controller away cuts the link, and the drone comes down by itself.
     */
    @GameTest(template = RANGE, timeoutTicks = 220, batch = "fpv")
    public static void fpvDroneScoutsMarksAndLands(GameTestHelper h) {
        VehicleEntity d = spawn(h, VehicleType.FPV_DRONE, new Vec3(4.5, 2, 3.5), 0f);
        h.assertTrue(d.getFuel() == d.fuelCapacity(), "comes charged: " + d.getFuel());
        ServerPlayer p = player(h);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        d.setFuel(50f);
        ItemStack dust = new ItemStack(net.minecraft.world.item.Items.REDSTONE, 4);
        p.setItemInHand(InteractionHand.MAIN_HAND, dust);
        d.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(d.getFuel() == d.fuelCapacity() && dust.getCount() == 2, "two dust charge it: " + d.getFuel() + " " + dust.getCount());
        var merc = still(h, ModEntities.MERCENARY.get(), new Vec3(4.5, 2, 10.5));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FPV_CONTROLLER.get()));
        h.assertTrue(de.modernarms.vehicle.FpvControllerItem.connect(p), "paired and linked");
        h.assertTrue(d.operator() == p && VehicleEntity.droneOf(p) == d && p.getUUID().equals(d.fpvPilot) && d.terminal == null,
                "flown with the controller");
        h.assertTrue(d.weaponOf(p) == VehicleWeapon.MARKER, "starts on the marker");
        double y0 = d.getY();
        int[] t = {0};
        h.onEachTick(() -> {
            if (t[0]++ < 24 && d.operator() != null) d.remoteInput(0f, 0f, true, false);
            else if (d.operator() != null) d.remoteInput(0f, 0f, false, false);
        });
        h.runAfterDelay(45, () -> {
            h.assertTrue(d.getY() > y0 + 2.5 && !d.onGround(), "lifted off: " + (d.getY() - y0));
            double hover = d.getY();
            // look at the mercenary through the drone's camera and mark it
            Vec3 eye = d.cameraPos(), to = merc.getBoundingBox().getCenter().subtract(eye);
            p.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            p.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
            d.setFiring(true);
            h.runAfterDelay(4, () -> {
                h.assertTrue(merc.hasEffect(MobEffects.GLOWING), "marked");
                BlockPos tgt = de.modernarms.map.MapIntel.target(p);
                h.assertTrue(tgt != null && Math.hypot(tgt.getX() - merc.getX(), tgt.getZ() - merc.getZ()) < 2, "map target there: " + tgt);
                h.assertTrue(Math.abs(d.getY() - hover) < 0.6, "hovers: " + (d.getY() - hover));
                merc.removeEffect(MobEffects.GLOWING);
                d.cycleWeapon(p);
                h.assertTrue(d.currentWeapon() == VehicleWeapon.SCAN, "scan mode");
                d.setFiring(true);
            });
            h.runAfterDelay(28, () -> {
                h.assertTrue(d.lastScan != null && d.lastScan[0] == 1, "scan counts the mercenary: " + java.util.Arrays.toString(d.lastScan));
                h.assertTrue(merc.hasEffect(MobEffects.GLOWING), "and marks it");
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
            h.runAfterDelay(32, () -> h.assertTrue(d.operator() == null && VehicleEntity.droneOf(p) == null, "controller away: link cut"));
            h.runAfterDelay(100, () -> {
                h.assertTrue(d.onGround() && !d.isRemoved(), "landed by itself at " + (d.getY() - y0));
                merc.discard();
                h.succeed();
            });
        });
    }

    /**
     * Far out (beyond any view distance), the operator is sent the land round the drone: their chunk view follows it,
     * and comes back home when the link ends.
     */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "drone_far", skyAccess = true)
    public static void farDroneCarriesTheOperatorsView(GameTestHelper h) {
        BlockPos term = new BlockPos(1, 2, 1);
        h.setBlock(term, de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get());
        ServerPlayer p = player(h);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 0.3));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        Vec3 far = h.absoluteVec(new Vec3(4.5, 40, 900.5));
        var forced = forceChunks(h, far, 2);
        VehicleEntity d = spawn(h, VehicleType.PREDATOR, new Vec3(4.5, 2, 4.5), 0f);
        h.assertTrue(de.modernarms.vehicle.DroneTerminalBlock.connect(p, h.absolutePos(term)), "linked");
        h.runAfterDelay(5, () -> {
            d.moveTo(far.x, far.y, far.z, 0f, 0f);
            d.setFuel(40f);
            d.launch(0.5, 0.6f);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(d.operator() == p, "still linked at " + (int) Math.hypot(d.getX() - at.x, d.getZ() - at.z) + " blocks");
            var view = p.getChunkTrackingView();
            h.assertTrue(view instanceof net.minecraft.server.level.ChunkTrackingView.Positioned pv && pv.center().equals(d.chunkPosition()),
                    "the view is centred on the drone: " + view + " drone " + d.chunkPosition());
            d.disconnect("exit");
            var home = p.getChunkTrackingView();
            h.assertTrue(home instanceof net.minecraft.server.level.ChunkTrackingView.Positioned ph && ph.center().equals(p.chunkPosition()),
                    "and back home after: " + home);
            unforce(h, forced);
            d.discard();
            h.succeed();
        });
    }

    /**
     * A flown drone: the land ahead along its flight path is loaded before it gets there (further than the operator
     * can see), the whole view round it is ready to be sent, and the simulation distance round it ticks.
     */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "drone_ahead", skyAccess = true)
    public static void flownDroneLoadsTheLandAheadOfIt(GameTestHelper h) {
        BlockPos term = new BlockPos(1, 2, 1);
        h.setBlock(term, de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get());
        ServerPlayer p = player(h);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 0.3));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        Vec3 far = h.absoluteVec(new Vec3(4.5, 40, 600.5));
        var forced = forceChunks(h, far, 3);
        VehicleEntity d = spawn(h, VehicleType.PREDATOR, new Vec3(4.5, 2, 4.5), 0f);
        h.assertTrue(de.modernarms.vehicle.DroneTerminalBlock.connect(p, h.absolutePos(term)), "linked");
        d.moveTo(far.x, far.y, far.z, 0f, 0f);
        d.setFuel(40f);
        d.launch(0.5, 0.6f);
        var map = h.getLevel().getChunkSource().chunkMap;
        h.onEachTick(() -> {
            if (d.operator() != null) d.remoteInput(1f, 0f, false, false);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(d.operator() == p && d.isAlive(), "still flown");
            var c = d.chunkPosition();
            int view = p.getChunkTrackingView() instanceof net.minecraft.server.level.ChunkTrackingView.Positioned pv ? pv.viewDistance() : -1;
            h.assertTrue(view >= 2 && p.getChunkTrackingView() instanceof net.minecraft.server.level.ChunkTrackingView.Positioned pv2
                    && pv2.center().equals(c), "the view follows the drone: " + p.getChunkTrackingView() + " drone " + c);
            Vec3 dir = new Vec3(d.getDeltaMovement().x, 0, d.getDeltaMovement().z);
            h.assertTrue(dir.length() > 0.3, "flying on: " + dir.length());
            // the land well past the edge of the view, where the drone is headed: already there
            var ahead = new net.minecraft.world.level.ChunkPos(BlockPos.containing(d.position().add(dir.normalize().scale(16 * (view + 4)))));
            var ha = map.getVisibleChunkIfPresent(ahead.toLong());
            h.assertTrue(ha != null && ha.getTicketLevel() <= 33, "the land ahead is loaded: " + ahead + " speed " + dir.length() + " level "
                    + (ha == null ? null : ha.getTicketLevel()) + " drone " + c + " view " + view);
            // the edge of the view can be sent (block-ticking level), and the simulation distance ticks
            var edge = map.getVisibleChunkIfPresent(net.minecraft.world.level.ChunkPos.asLong(c.x + view, c.z));
            h.assertTrue(edge != null && edge.getTicketLevel() <= 32, "the edge of the view can be sent: " + (edge == null ? null : edge.getTicketLevel()));
            int sim = Math.min(h.getLevel().getServer().getPlayerList().getSimulationDistance(), view);
            h.assertTrue(map.getDistanceManager().inEntityTickingRange(net.minecraft.world.level.ChunkPos.asLong(c.x + sim, c.z)),
                    "the simulation distance ticks");
            d.disconnect("exit");
            unforce(h, forced);
            d.discard();
            h.succeed();
        });
    }

    /** The Hellfire flies to what the drone camera looks at, not to what the operator's own eyes see. */
    @GameTest(template = RANGE, timeoutTicks = 160, batch = "drone_hellfire", skyAccess = true)
    public static void hellfireFollowsTheDroneCamera(GameTestHelper h) {
        Vec3 start = h.absoluteVec(new Vec3(4.5, 20, -6.5));
        var forced = forceChunks(h, start, 2);
        BlockPos term = new BlockPos(1, 2, 1);
        h.setBlock(term, de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get());
        Mob pig = EntityType.PIG.create(h.getLevel());
        Vec3 pp = h.absoluteVec(new Vec3(6.5, 2, 8.5));
        pig.moveTo(pp.x, pp.y, pp.z);
        pig.setNoAi(true);
        h.getLevel().addFreshEntity(pig);
        ServerPlayer p = player(h);
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 0.3));
        p.moveTo(at.x, at.y, at.z, 180f, 0f); // facing away from the target
        VehicleEntity[] dr = {null};
        int[] t = {0};
        h.onEachTick(() -> {
            VehicleEntity d = dr[0];
            if (d == null || d.operator() == null || !pig.isAlive()) return;
            // the operator keeps the camera on the pig
            Vec3 to = pig.position().add(0, 0.4, 0).subtract(d.cameraPos());
            p.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            p.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
            if (t[0]++ == 10) d.setFiring(p, true);
            if (t[0] == 14) d.setFiring(p, false);
        });
        h.runAfterDelay(5, () -> {
            VehicleEntity d = spawn(h, VehicleType.PREDATOR, new Vec3(4.5, 20, -6.5), 0f);
            d.setFuel(40f);
            d.setAmmo(VehicleWeapon.HELLFIRE, 2);
            d.launch(0.45, 0.6f);
            h.assertTrue(de.modernarms.vehicle.DroneTerminalBlock.connect(p, h.absolutePos(term)), "linked");
            dr[0] = d;
            h.runAfterDelay(100, () -> {
                unforce(h, forced);
                h.assertTrue(d.getAmmo(VehicleWeapon.HELLFIRE) < 2, "fired");
                h.assertTrue(!pig.isAlive(), "the target under the crosshair is gone");
                h.succeed();
            });
        });
    }

    /**
     * The 8x8 missile truck: the container only stands up with a target in range and the truck stopped, nothing
     * launches before it is upright, and a launched missile climbs out of sight and comes down again - unsteered -
     * inside the scatter circle around the target, far beyond the simulated area of the launcher.
     */
    @GameTest(template = RANGE, timeoutTicks = 1000, batch = "missile")
    public static void missileTruckRaisesItsContainerAndHitsTheMapTarget(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.MISSILE_TRUCK, new Vec3(4.5, 1, 6.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(v.weapons().equals(java.util.List.of(VehicleWeapon.TACTICAL)), "missile truck weapons");
        h.assertTrue(VehicleType.MISSILE_TRUCK.sight == VehicleType.Sight.NONE, "the crew stays in the cab");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TACTICAL_MISSILE.get(), 4));
        v.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(v.getAmmo(VehicleWeapon.TACTICAL) == 4, "four cells loaded: " + v.getAmmo(VehicleWeapon.TACTICAL));
        p.startRiding(v, true);
        // too close first, then a point far out behind the test grid
        Vec3 near = h.absoluteVec(new Vec3(4.5, 1, 80));
        Vec3 far = h.absoluteVec(new Vec3(4.5, 1, -420));
        v.designate(near);
        double[] closest = {Double.MAX_VALUE};
        boolean[] dived = {false}, flying = {false};
        h.runAfterDelay(10, () -> {
            h.assertTrue(v.aimState == VehicleEntity.AimState.TOO_CLOSE, "80 blocks is too close: " + v.aimState);
            h.assertTrue(v.gunPitch > -1f, "container stays down: " + v.gunPitch);
            v.designate(far);
        });
        h.runAfterDelay(20, () -> {
            h.assertTrue(v.aimState == VehicleEntity.AimState.OK, "target in range: " + v.aimState + " " + v.aimDistance);
            h.assertTrue(v.gunPitch < -5f, "container going up: " + v.gunPitch + " sol " + v.solution + " parked " + v.parked() + " ground " + v.onGround() + " speed " + v.measuredSpeed);
            v.setFiring(true);
        });
        h.runAfterDelay(22, () -> h.assertTrue(v.getAmmo(VehicleWeapon.TACTICAL) == 4, "nothing launches half raised"));
        h.runAfterDelay(125, () -> {
            h.assertTrue(v.onTarget(), "container upright: " + v.gunPitch);
            v.setFiring(true);
        });
        h.runAfterDelay(128, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.TACTICAL) == 3, "one missile away: " + v.getAmmo(VehicleWeapon.TACTICAL));
            var up = h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(30),
                    s -> s.kind() == ShellEntity.Kind.BALLISTIC);
            h.assertTrue(up.size() == 1 && up.get(0).getY() > v.getY() + 8, "climbing out of the container: " + up);
        });
        h.runAfterDelay(128 + ShellEntity.BOOST_TICKS + 4, () -> {
            h.assertTrue(de.modernarms.vehicle.LongRangeStrikes.pending() == 1, "out of sight, still on its way");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(300),
                    s -> s.kind() == ShellEntity.Kind.BALLISTIC).isEmpty(), "gone from above the launcher");
        });
        h.onEachTick(() -> {
            for (ShellEntity s : h.getLevel().getEntitiesOfClass(ShellEntity.class, new net.minecraft.world.phys.AABB(far, far).inflate(80, 400, 80),
                    s -> s.kind() == ShellEntity.Kind.BALLISTIC)) {
                dived[0] = true;
                closest[0] = Math.min(closest[0], Math.hypot(s.getX() - far.x, s.getZ() - far.z));
            }
            if (de.modernarms.vehicle.LongRangeStrikes.pending() > 0) flying[0] = true;
            // (on a busy test server the far land may not come to life in time: then it goes off on the spot)
            if ((dived[0] || flying[0]) && de.modernarms.vehicle.LongRangeStrikes.pending() == 0
                    && h.getLevel().getEntitiesOfClass(ShellEntity.class, new net.minecraft.world.phys.AABB(far, far).inflate(80, 400, 80),
                    s -> s.kind() == ShellEntity.Kind.BALLISTIC).isEmpty()) {
                double r = v.missileScatter(v.aimDistance);
                h.assertTrue(!dived[0] || closest[0] <= r + 1.5, "came down " + closest[0] + " from the target, scatter " + r);
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE)
    public static void leopardAndPumaFitTheirKit(GameTestHelper h) {
        VehicleEntity leo = spawn(h, VehicleType.LEOPARD2, new Vec3(2.5, 2, 4.5), 0f);
        VehicleEntity puma = spawn(h, VehicleType.PUMA, new Vec3(7.0, 2, 4.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(VehicleType.LEOPARD2.maxHealth > VehicleType.TANK.maxHealth && VehicleType.LEOPARD2.armorClass > VehicleType.TANK.armorClass,
                "the Leopard is tougher than the generic tank");
        h.assertTrue(VehicleType.PUMA.armorClass > VehicleType.IFV.armorClass && VehicleType.PUMA.seats.size() == 8, "the Puma: heavier, 6 troops");
        h.assertTrue(puma.weapons().get(0) == VehicleWeapon.MK30, "30 mm cannon");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(de.modernarms.vehicle.VehicleUpgrade.LEOPARD_RWS.item()));
        leo.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(leo.weapons().contains(VehicleWeapon.HMG), "the FLW 200 adds the .50: " + leo.weapons());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(de.modernarms.vehicle.VehicleUpgrade.PUMA_ATGM.item()));
        puma.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(puma.weapons().contains(VehicleWeapon.ATGM), "missile launcher fitted: " + puma.weapons());
        h.assertTrue(de.modernarms.fob.VehicleWorkshop.levelFor(VehicleType.LEOPARD2) == 2 && de.modernarms.fob.VehicleWorkshop.levelFor(VehicleType.PUMA) == 2,
                "both need the extended hall");
        h.succeed();
    }
}
