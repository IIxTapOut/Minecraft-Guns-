package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.base.BaseCommandBlock;
import de.modernarms.base.BaseCommandBlockEntity;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Mercenary bases: the command post, the garrison manning its guns, capture. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class BaseGameTests {
    private static final String RANGE = "range";

    private static MercenaryEntity merc(GameTestHelper h, Vec3 rel, MercenaryRole role) {
        MercenaryEntity m = ModEntities.MERCENARY.get().create(h.getLevel());
        Vec3 a = h.absoluteVec(rel);
        m.moveTo(a.x, a.y, a.z, 0f, 0f);
        m.setRole(role);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    private static VehicleEntity hostile(GameTestHelper h, VehicleType type, Vec3 rel, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        v.moveTo(p.x, p.y, p.z, yaw, 0f);
        v.initNew();
        for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.capacity);
        v.setFaction(VehicleEntity.MERCENARY);
        h.getLevel().addFreshEntity(v);
        return v;
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    /** The command post takes over the garrison; once it is down the base falls, spoils and all. */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "base_capture")
    public static void baseFallsWhenTheGarrisonIsDown(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 2, 4);
        h.setBlock(rel, ModBlocks.BASE_COMMAND.get().defaultBlockState());
        BlockPos pos = h.absolutePos(rel);
        BaseCommandBlockEntity be = (BaseCommandBlockEntity) h.getLevel().getBlockEntity(pos);
        MercenaryEntity m = merc(h, new Vec3(2.5, 2, 8.5), MercenaryRole.RIFLEMAN);
        m.setNoAi(true);
        ServerPlayer p = player(h, new Vec3(6.5, 2, 1.5));
        var forced = GroundVehicleGameTests.forceChunks(h, Vec3.atCenterOf(pos), 3); // the patrol starts out beyond the gate
        be.wake(h.getLevel(), 1);
        h.assertTrue(pos.equals(m.home()), "the mercenary joins the garrison");
        // and its jeep patrol: driver and gunner, on the road round the base
        var patrol = h.getLevel().getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(48), v -> v.type == VehicleType.JEEP && v.getFirstPassenger() instanceof MercenaryEntity d && d.patrolling());
        h.assertTrue(patrol.size() == 1 && patrol.get(0).getPassengers().size() == 2 && patrol.get(0).hostile(), "a patrol: " + patrol);
        h.assertTrue(patrol.get(0).getFirstPassenger() instanceof MercenaryEntity d && d.patrolling(), "on its route");
        h.assertTrue(be.defenders(h.getLevel()).size() == 3, "three defenders: " + be.defenders(h.getLevel()).size());
        float hardness = p.getDigSpeed(ModBlocks.BASE_COMMAND.get().defaultBlockState(), pos);
        h.assertTrue(h.getLevel().getBlockState(pos).getDestroyProgress(p, h.getLevel(), pos) == 0f, "cannot be broken while defended: " + hardness);
        h.runAfterDelay(25, () -> {
            h.assertTrue(!be.captured(), "still holds");
            for (MercenaryEntity d : be.defenders(h.getLevel())) d.kill();
        });
        h.runAfterDelay(70, () -> {
            h.assertTrue(be.captured(), "taken");
            h.assertTrue(h.getLevel().getBlockState(pos).getValue(BaseCommandBlock.CAPTURED), "the lamp shows it");
            h.assertTrue(!h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).isEmpty(), "spoils at the radio");
            GroundVehicleGameTests.unforce(h, forced);
            h.succeed();
        });
    }

    /**
     * The bases come in three layouts and three looks; woken far out they still bring only light vehicles - wheeled
     * ones and the Wiesel, the Little Bird from the helipad - never a main battle tank, an attack helicopter or a jet.
     */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "base_layouts")
    public static void baseLayoutsKeepToLightVehicles(GameTestHelper h) {
        var level = h.getLevel();
        var structures = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        for (String st : new String[]{"mercenary_base", "mercenary_base_desert", "mercenary_base_snow",
                "mercenary_camp", "mercenary_camp_desert", "mercenary_camp_snow"})
            h.assertTrue(structures.containsKey(ModernArms.id(st)), "structure " + st);
        var allowed = java.util.EnumSet.of(VehicleType.JEEP, VehicleType.MRAP, VehicleType.FENNEK, VehicleType.WIESEL,
                VehicleType.LITTLE_BIRD, VehicleType.MORTAR, VehicleType.HMG_TRIPOD);
        String[] names = {"mercenary_base", "mercenary_base_heli_desert", "mercenary_base_shed_snow"};
        BlockPos origin = h.absolutePos(BlockPos.ZERO).above(100);
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            var template = level.getStructureManager().get(ModernArms.id(name)).orElse(null);
            h.assertTrue(template != null, "template " + name);
            BlockPos pos = origin.offset(i * 160, 0, 0);
            var forced = GroundVehicleGameTests.forceChunks(h, Vec3.atCenterOf(pos), 7);
            var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setFinalizeEntities(true);
            template.placeInWorld(level, pos, pos, settings, level.getRandom(), 2);
            BaseCommandBlockEntity be = null;
            for (BlockPos b : BlockPos.betweenClosed(pos, pos.offset(template.getSize()).offset(-1, -1, -1)))
                if (level.getBlockEntity(b) instanceof BaseCommandBlockEntity c) be = c;
            h.assertTrue(be != null, name + " has its command post");
            be.wake(level, 3);
            // the jeep patrol starts out beyond the gate, down on the ground of the test world: take all of it in
            AABB area = new AABB(be.getBlockPos()).inflate(140, 200, 140);
            var vehicles = level.getEntitiesOfClass(VehicleEntity.class, area);
            for (VehicleEntity v : vehicles) if (v.mercenary()) h.assertTrue(allowed.contains(v.type), name + " brings only light vehicles, not " + v.type);
            long birds = vehicles.stream().filter(v -> v.type == VehicleType.LITTLE_BIRD && !v.getPassengers().isEmpty()).count();
            long wiesels = vehicles.stream().filter(v -> v.type == VehicleType.WIESEL).count();
            h.assertTrue(birds == (name.contains("heli") ? 1 : 0), name + " light helicopter from the pad: " + birds);
            h.assertTrue(wiesels == (name.contains("shed") ? 2 : 1), name + " Wiesel in the park (and the shed): " + wiesels);
            if (name.endsWith("_desert"))
                h.assertTrue(level.getBlockState(pos.offset(10, 0, 10)).is(net.minecraft.tags.BlockTags.SAND)
                        || level.getBlockState(pos.offset(10, 0, 10)).is(net.minecraft.world.level.block.Blocks.SMOOTH_SANDSTONE)
                        || level.getBlockState(pos.offset(10, 0, 10)).is(net.minecraft.world.level.block.Blocks.SANDSTONE)
                        || level.getBlockState(pos.offset(10, 0, 10)).is(net.minecraft.world.level.block.Blocks.RED_SAND),
                        "desert ground: " + level.getBlockState(pos.offset(10, 0, 10)));
            for (VehicleEntity v : vehicles) {
                v.ejectPassengers();
                v.discard();
            }
            for (MercenaryEntity m : level.getEntitiesOfClass(MercenaryEntity.class, area)) m.discard();
            // take the base down again: an awake command post left standing would meddle with later tests
            for (BlockPos b : BlockPos.betweenClosed(pos, pos.offset(template.getSize()).offset(-1, -1, -1)))
                if (!level.getBlockState(b).isAir()) level.setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, area, e -> !(e instanceof ServerPlayer)))
                e.discard();
            GroundVehicleGameTests.unforce(h, forced);
        }
        h.succeed();
    }

    /** Garrison mercenaries get on their base's machine gun; a player cannot board while they sit there. */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "base_gun")
    public static void garrisonMansTheMachineGun(GameTestHelper h) {
        VehicleEntity hmg = hostile(h, VehicleType.HMG_TRIPOD, new Vec3(4.5, 2, 6.5), 0f);
        VehicleEntity own = ModEntities.VEHICLES.get(VehicleType.HMG_TRIPOD).get().create(h.getLevel());
        Vec3 o = h.absoluteVec(new Vec3(1.5, 2, 10.5));
        own.moveTo(o.x, o.y, o.z, 0f, 0f);
        own.initNew();
        own.setAmmo(VehicleWeapon.HMG, 400);
        h.getLevel().addFreshEntity(own);
        MercenaryEntity m = merc(h, new Vec3(6.5, 2, 2.5), MercenaryRole.RIFLEMAN);
        m.setHome(h.absolutePos(new BlockPos(4, 2, 4)));
        h.succeedWhen(() -> {
            h.assertTrue(m.getVehicle() == hmg, "on the base's gun, not on a player's: " + m.getVehicle());
            h.assertTrue(hmg.gunner() == m, "works it");
            ServerPlayer p = player(h, new Vec3(4.5, 2, 3.5));
            hmg.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(p.getVehicle() == null, "no boarding with the enemy at the gun");
            h.assertTrue(own.getPassengers().isEmpty(), "player gun left alone");
            p.discard();
        });
    }

    /** An empty enemy vehicle changes sides when a player gets in. */
    @GameTest(template = RANGE, batch = "base_loot")
    public static void emptyEnemyVehicleIsCaptured(GameTestHelper h) {
        VehicleEntity jeep = hostile(h, VehicleType.JEEP, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h, new Vec3(4.5, 2, 2.5));
        jeep.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(!jeep.hostile(), "no longer the enemy's");
        h.assertTrue(p.getVehicle() == jeep, "and the player drives it");
        h.succeed();
    }

    /** A mortar crew lays its tube on a target out in the open and fires; it holds fire with friends near the target. */
    @GameTest(template = RANGE, timeoutTicks = 260, batch = "base_mortar", skyAccess = true)
    public static void mercenaryMortarCrewFires(GameTestHelper h) {
        VehicleEntity mortar = hostile(h, VehicleType.MORTAR, new Vec3(4.5, 2, 2.5), 0f);
        MercenaryEntity m = merc(h, new Vec3(4.5, 2, 4.5), MercenaryRole.RIFLEMAN);
        m.startRiding(mortar, true);
        IronGolem golem = EntityType.IRON_GOLEM.create(h.getLevel());
        Vec3 g = h.absoluteVec(new Vec3(4.5, 2, 30.5));
        golem.moveTo(g.x, g.y, g.z, 0f, 0f);
        golem.setNoAi(true);
        golem.setInvulnerable(true);
        h.getLevel().addFreshEntity(golem);
        int start = mortar.getAmmo(VehicleWeapon.MORTAR);
        // stand-in players other tests leave lying about would draw its fire
        for (ServerPlayer o : h.getLevel().getEntitiesOfClass(ServerPlayer.class, mortar.getBoundingBox().inflate(100))) o.discard();
        h.runAfterDelay(5, () -> m.setTarget(golem));
        h.runAfterDelay(200, () -> {
            h.assertTrue(mortar.getAmmo(VehicleWeapon.MORTAR) < start, "rounds out: " + mortar.getAmmo(VehicleWeapon.MORTAR)
                    + " aim " + mortar.aimState + " sol " + mortar.solution + " yaw " + mortar.turretYaw + "/" + mortar.aimBearing
                    + " pitch " + mortar.gunPitch + " target " + m.getTarget());
            golem.discard();
            h.succeed();
        });
    }

    /**
     * A beaten attack on the base leaves its spoils: once the last attacker is down, a crate with their ammunition,
     * grenades and pay stands where they fell.
     */
    @GameTest(template = RANGE, timeoutTicks = 80, batch = "spoils")
    public static void beatenBaseAttackLeavesASpoilsCrate(GameTestHelper h) {
        MercenaryEntity a = merc(h, new Vec3(3.5, 2, 6.5), MercenaryRole.RIFLEMAN);
        MercenaryEntity b = merc(h, new Vec3(5.5, 2, 7.5), MercenaryRole.RIFLEMAN);
        var raid = new de.modernarms.entity.MercenaryRaids.Raid(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 2)), java.util.List.of(a, b), true);
        de.modernarms.entity.MercenaryRaids.track(raid);
        ServerPlayer p = player(h, new Vec3(4.5, 2, 1.5));
        h.runAtTickTime(2, () -> {
            h.assertTrue(de.modernarms.fob.BattleLoot.baseAttackOf(a) == raid, "the attacker belongs to the base attack");
            a.hurt(h.getLevel().damageSources().playerAttack(p), 1000f);
            b.hurt(h.getLevel().damageSources().playerAttack(p), 1000f);
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(raid.finished && raid.won, "the attack is beaten");
            h.assertTrue(raid.fallen.size() == 2, "both counted as fallen: " + raid.fallen.size());
            BlockPos crate = null;
            for (BlockPos q : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 1, 2)), h.absolutePos(new BlockPos(9, 5, 12))))
                if (h.getLevel().getBlockState(q).is(ModBlocks.SUPPLY_CRATE.get())) crate = q.immutable();
            h.assertTrue(crate != null, "a spoils crate stands among the fallen: " + raid.spoils + " fallen " + raid.fallen
                    + " box " + h.absolutePos(new BlockPos(0, 1, 2)));
            var be = (de.modernarms.supply.SupplyCrateBlockEntity) h.getLevel().getBlockEntity(crate);
            boolean ammo = false, emeralds = false;
            for (int i = 0; i < be.getContainerSize(); i++) {
                var st = be.getItem(i);
                if (st.getItem() instanceof de.modernarms.item.AmmoItem) ammo = true;
                if (st.is(net.minecraft.world.item.Items.EMERALD)) emeralds = true;
            }
            h.assertTrue(ammo && emeralds, "ammunition and the pay chest inside");
            h.getLevel().removeBlock(crate, false);
            h.succeed();
        });
    }
    private static de.modernarms.fob.Missions.Mission mission(GameTestHelper h, de.modernarms.fob.Missions.Type type, BlockPos rel, int squad, ServerPlayer p) {
        var m = new de.modernarms.fob.Missions.Mission();
        m.type = type;
        m.target = h.absolutePos(rel);
        m.squad = squad;
        m.emeralds = 9;
        m.player = p.getUUID();
        m.deadline = h.getLevel().getGameTime() + de.modernarms.fob.Missions.TIME;
        de.modernarms.fob.Missions.data(h.getLevel()).active = m;
        return m;
    }

    /** A squad-raid mission: the squad is put there when someone comes near, and once it is down the pay is handed out. */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "mission_camp")
    public static void campMissionPaysOnceTheSquadIsDown(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(4.5, 2, 1.5));
        var d = de.modernarms.fob.Missions.data(h.getLevel());
        var m = mission(h, de.modernarms.fob.Missions.Type.CAMP, new BlockPos(4, 2, 7), 2, p);
        de.modernarms.fob.Missions.spawn(h.getLevel(), d, m);
        h.assertTrue(m.spawned && m.members.size() == 2, "the squad stands there: " + m.members);
        h.runAtTickTime(3, () -> {
            for (var id : java.util.List.copyOf(m.members))
                if (h.getLevel().getEntity(id) instanceof MercenaryEntity merc) merc.hurt(h.getLevel().damageSources().playerAttack(p), 1000f);
        });
        h.runAtTickTime(10, () -> {
            h.assertTrue(m.members.isEmpty(), "the fallen are counted: " + m.members);
            de.modernarms.fob.Missions.update(h.getLevel());
            h.assertTrue(d.active == null, "the mission is done");
            h.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) >= 9, "paid in emeralds");
            h.succeed();
        });
    }

    /** A rescue: the pilot is a captive until the guards are down, then follows whoever reaches them. */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "mission_rescue")
    public static void rescuedPilotFollowsTheirRescuer(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(4.5, 2, 3.5));
        var d = de.modernarms.fob.Missions.data(h.getLevel());
        var m = mission(h, de.modernarms.fob.Missions.Type.RESCUE, new BlockPos(4, 2, 7), 1, p);
        de.modernarms.fob.Missions.spawn(h.getLevel(), d, m);
        var pilot = (de.modernarms.entity.SoldierEntity) h.getLevel().getEntity(m.pilot);
        h.assertTrue(pilot != null && pilot.isInvulnerable() && pilot.getOwnerUUID() == null, "a captive pilot, nobody's yet");
        h.runAtTickTime(3, () -> {
            for (var id : java.util.List.copyOf(m.members))
                if (h.getLevel().getEntity(id) instanceof MercenaryEntity merc) merc.hurt(h.getLevel().damageSources().playerAttack(p), 1000f);
        });
        h.runAtTickTime(10, () -> {
            p.moveTo(pilot.getX() + 1, pilot.getY(), pilot.getZ());
            de.modernarms.fob.Missions.update(h.getLevel());
            h.assertTrue(m.freed && p.getUUID().equals(pilot.getOwnerUUID()) && !pilot.isInvulnerable(), "freed, follows the rescuer");
            h.assertTrue(d.active == m, "not done until the pilot is in the base");
            d.active = null;
            pilot.discard();
            h.succeed();
        });
    }
}
