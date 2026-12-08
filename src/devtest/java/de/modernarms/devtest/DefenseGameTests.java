package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.fob.FobDefense;
import de.modernarms.fob.FobPlan;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The fixed defences of the base: MG posts, the close-in defence gun, the air defence battery, the anti-tank posts. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class DefenseGameTests {
    private static final String RANGE = "range";

    /** A post standing at a place of the range, facing +z, with a full load. */
    private static VehicleEntity post(GameTestHelper h, VehicleType type, Vec3 rel) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 at = h.absoluteVec(rel);
        v.moveTo(at.x, at.y, at.z, 0f, 0f);
        v.turretYaw = v.prevTurretYaw = 0f;
        v.initNew();
        for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.capacity);
        h.getLevel().addFreshEntity(v);
        return v;
    }

    private static MercenaryEntity mercenary(GameTestHelper h, Vec3 rel) {
        MercenaryEntity m = ModEntities.MERCENARY.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(rel);
        m.moveTo(at.x, at.y, at.z, 180f, 0f);
        m.setRole(MercenaryRole.RIFLEMAN);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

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

    private static boolean spent(VehicleEntity v) {
        VehicleWeapon w = v.type.weapons.get(0);
        return v.getAmmo(w) < w.capacity;
    }

    /** Ten posts in the plan on four buildings, each of a kind the fire control knows; a post cannot be picked up. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "defense_plan")
    public static void defencesInThePlan(GameTestHelper h) {
        var plan = FobPlan.get(h.getLevel().getServer());
        h.assertTrue(plan.defenses.size() == 10, "ten posts: " + plan.defenses.size());
        java.util.Set<String> stages = new java.util.HashSet<>();
        for (var d : plan.defenses) {
            stages.add(d.stage());
            h.assertTrue(plan.building(d.stage()) != null && plan.stages.containsKey(d.stage()), d.id() + " on a building");
            VehicleType t = null;
            for (VehicleType x : VehicleType.values()) if (x.id.equals(d.type())) t = x;
            h.assertTrue(t != null && t.defense && t.emplacement && FobDefense.Role.of(t) != null, d.id() + " a known post");
            h.assertTrue(Math.abs(d.out()[0]) + Math.abs(d.out()[1]) == 1, d.id() + " faces out");
        }
        h.assertTrue(stages.size() == 4, "four kinds of post to build");
        // not a thing to carry off
        VehicleEntity v = post(h, VehicleType.DEFENSE_MG, new Vec3(4.5, 2, 4.5));
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.setShiftKeyDown(true);
        v.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(v.isAlive() && !v.isRemoved() && p.getInventory().isEmpty(), "the post stays where it is");
        // mercenaries and their vehicles are the enemy, a post or a vehicle of ours is not
        h.assertTrue(!FobDefense.enemy(v), "a post is no enemy");
        v.discard();
        h.succeed();
    }

    /**
     * The MG post: quiet outside a base on alarm; holds its fire while a soldier of ours stands in the line; then
     * fires on the mercenary.
     */
    @GameTest(template = RANGE, timeoutTicks = 260, batch = "defense_mg", skyAccess = true)
    public static void mgPostFiresOnMercenary(GameTestHelper h) {
        VehicleEntity mg = post(h, VehicleType.DEFENSE_MG, new Vec3(4.5, 2, 1.5));
        MercenaryEntity m = mercenary(h, new Vec3(4.5, 2, 11.5));
        var mate = ModEntities.SOLDIER.get().create(h.getLevel());
        h.startSequence()
                .thenExecuteAfter(30, () -> h.assertTrue(!spent(mg) && !mg.sentryActive(), "quiet without the alarm"))
                .thenExecute(() -> {
                    Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 6.5));
                    mate.moveTo(at.x, at.y, at.z, 0f, 0f);
                    mate.setNoAi(true);
                    mate.setInvulnerable(true);
                    h.getLevel().addFreshEntity(mate);
                    FobDefense.DRILL.add(mg);
                })
                .thenExecuteAfter(40, () -> h.assertTrue(!spent(mg) && m.isAlive(), "holds fire with a soldier in the way"))
                .thenExecute(mate::discard)
                .thenWaitUntil(() -> h.assertTrue(spent(mg) && (!m.isAlive() || m.getHealth() < m.getMaxHealth()), "fires on the mercenary"))
                .thenExecute(() -> {
                    FobDefense.DRILL.remove(mg);
                    mg.discard();
                    m.discard();
                })
                .thenSucceed();
    }

    /** The post is topped up out of the base's ammunition store. */
    @GameTest(template = RANGE, timeoutTicks = 160, batch = "defense_mg")
    public static void postRearmsFromTheStore(GameTestHelper h) {
        var lvl = h.getLevel();
        VehicleEntity mg = post(h, VehicleType.DEFENSE_MG, new Vec3(4.5, 2, 4.5));
        VehicleWeapon w = mg.type.weapons.get(0);
        mg.setAmmo(w, 0);
        de.modernarms.fob.FobAmmo.set(lvl, 10);
        FobDefense.DRILL.add(mg);
        h.succeedWhen(() -> {
            h.assertTrue(mg.getAmmo(w) > 0, "re-armed");
            if (de.modernarms.fob.FobAmmo.needed())
                h.assertTrue(de.modernarms.fob.FobAmmo.stock(lvl) < 10, "out of the store: " + de.modernarms.fob.FobAmmo.stock(lvl));
            FobDefense.DRILL.remove(mg);
            mg.discard();
            de.modernarms.fob.FobAmmo.set(lvl, 1000);
        });
    }

    /** The close-in defence gun shoots a mercenary mortar bomb out of the air. */
    @GameTest(template = RANGE, timeoutTicks = 260, batch = "defense_cram", skyAccess = true)
    public static void closeInDefenceInterceptsMortar(GameTestHelper h) {
        Vec3 c = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        var forced = GroundVehicleGameTests.forceChunks(h, c, 3);
        VehicleEntity gun = post(h, VehicleType.DEFENSE_CRAM, new Vec3(4.5, 2, 4.5));
        FobDefense.DRILL.add(gun);
        MercenaryEntity m = mercenary(h, new Vec3(4.5, 2, 11.5));
        m.setInvulnerable(true);
        int before = FobDefense.intercepts;
        ShellEntity[] bomb = new ShellEntity[1];
        h.startSequence()
                .thenExecuteAfter(10, () -> {
                    // a bomb coming down out of the north onto the post
                    bomb[0] = new ShellEntity(h.getLevel(), m, ShellEntity.Kind.MORTAR_81, c.add(0, 45, 40), new Vec3(0, 0.6, -0.9));
                    h.getLevel().addFreshEntity(bomb[0]);
                })
                .thenWaitUntil(() -> h.assertTrue(FobDefense.intercepts > before, "shot down"))
                .thenExecute(() -> {
                    h.assertTrue(bomb[0].isRemoved(), "the bomb is gone");
                    FobDefense.DRILL.remove(gun);
                    gun.discard();
                    m.discard();
                    GroundVehicleGameTests.unforce(h, forced);
                })
                .thenSucceed();
    }

    /** The air defence battery launches at a mercenary helicopter in the air. */
    @GameTest(template = RANGE, timeoutTicks = 260, batch = "defense_sam", skyAccess = true)
    public static void airDefenceEngagesHelicopter(GameTestHelper h) {
        Vec3 c = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        var forced = GroundVehicleGameTests.forceChunks(h, c.add(0, 0, 30), 3);
        VehicleEntity sam = post(h, VehicleType.DEFENSE_SAM, new Vec3(4.5, 2, 4.5));
        FobDefense.DRILL.add(sam);
        VehicleEntity[] heli = new VehicleEntity[1];
        h.startSequence()
                .thenExecuteAfter(5, () -> {
                    heli[0] = hostile(h, VehicleType.LITTLE_BIRD, c.add(0, 40, 45), 180f);
                    heli[0].setNoGravity(true);
                })
                .thenWaitUntil(() -> h.assertTrue(spent(sam), "a missile away"))
                .thenExecute(() -> {
                    FobDefense.DRILL.remove(sam);
                    sam.discard();
                    if (heli[0] != null) heli[0].discard();
                    GroundVehicleGameTests.unforce(h, forced);
                })
                .thenSucceed();
    }

    /** The anti-tank post fires at a mercenary vehicle, the air defence does not bother with it. */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "defense_at", skyAccess = true)
    public static void antiTankPostEngagesVehicle(GameTestHelper h) {
        VehicleEntity at = post(h, VehicleType.DEFENSE_AT, new Vec3(4.5, 2, 1.5));
        VehicleEntity sam = post(h, VehicleType.DEFENSE_SAM, new Vec3(1.5, 2, 1.5));
        FobDefense.DRILL.add(at);
        FobDefense.DRILL.add(sam);
        VehicleEntity jeep = hostile(h, VehicleType.JEEP, h.absoluteVec(new Vec3(4.5, 2, 11.5)), 180f);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(spent(at), "a missile away"))
                .thenExecute(() -> {
                    h.assertTrue(!spent(sam), "no air defence missile at a car");
                    FobDefense.DRILL.remove(at);
                    FobDefense.DRILL.remove(sam);
                    at.discard();
                    sam.discard();
                    jeep.discard();
                })
                .thenSucceed();
    }
}
