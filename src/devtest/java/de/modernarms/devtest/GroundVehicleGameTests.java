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

    @GameTest(template = RANGE)
    public static void newVehiclesCraftAndCarryTheirKit(GameTestHelper h) {
        var level = h.getLevel();
        for (VehicleType t : new VehicleType[]{VehicleType.MRAP, VehicleType.FENNEK, VehicleType.STRYKER_MGS, VehicleType.GEPARD, VehicleType.PATROL_BOAT, VehicleType.LANDING_CRAFT}) {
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
}
