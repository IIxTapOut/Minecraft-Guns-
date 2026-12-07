package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModGear;
import de.modernarms.registry.ModItems;
import de.modernarms.soldier.RadioItem;
import de.modernarms.soldier.RecruitPayload;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class SoldierGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer commander(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    private static SoldierEntity soldier(GameTestHelper h, ServerPlayer owner, SoldierRole role, Vec3 rel) {
        return SoldierEntity.recruit(owner, role, h.absoluteVec(rel));
    }

    private static Mob husk(GameTestHelper h, Vec3 rel) {
        Mob m = EntityType.HUSK.create(h.getLevel());
        Vec3 a = h.absoluteVec(rel);
        m.moveTo(a.x, a.y, a.z, 180f, 0f);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    private static void backstop(GameTestHelper h) {
        for (int x = 0; x < 9; x++)
            for (int y = 1; y < 6; y++) h.setBlock(new BlockPos(x, y, 12), net.minecraft.world.level.block.Blocks.OBSIDIAN);
    }

    /** Hiring at the barracks: costs emeralds, the soldier reports at the door, armed and kitted out. */
    @GameTest(template = RANGE)
    public static void recruitAtTheBarracks(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 2, 4);
        h.setBlock(rel, ModBlocks.BARRACKS.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        BlockPos pos = h.absolutePos(rel);
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 7.5));
        p.getInventory().add(new ItemStack(Items.EMERALD, 20));
        SoldierEntity s = RecruitPayload.recruit(p, pos, SoldierRole.RIFLEMAN);
        h.assertTrue(s != null && p.getUUID().equals(s.getOwnerUUID()), "recruited, ours");
        h.assertTrue(RecruitPayload.emeralds(p) == 20 - SoldierRole.RIFLEMAN.cost, "paid: " + RecruitPayload.emeralds(p));
        h.assertTrue(s.gun() != null && s.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.BALLISTIC_HELMET.get()), "kitted out");
        h.assertTrue(s.blockPosition().equals(pos.south()), "at the door: " + s.blockPosition().subtract(pos));
        h.assertTrue(RecruitPayload.recruit(p, pos, SoldierRole.MACHINE_GUNNER) == null && RecruitPayload.emeralds(p) == 12,
                "12 emeralds are not enough for a machine gunner");
        h.assertTrue(SoldierEntity.squad(p).size() == 1, "one in the squad");
        h.succeed();
    }

    /** A soldier fights a hostile mob - shooting straight past its commander, whose body the rounds go through. */
    @GameTest(template = RANGE, timeoutTicks = 400)
    public static void soldierShootsPastItsCommander(GameTestHelper h) {
        backstop(h);
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 5.5));
        SoldierEntity s = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(4.5, 2, 1.5));
        s.orderHold(s.position());
        Mob husk = husk(h, new Vec3(4.5, 2, 10.5));
        s.orderAttack(husk);
        h.succeedWhen(() -> {
            h.assertTrue(!husk.isAlive(), "husk still standing: " + husk.getHealth());
            h.assertTrue(p.getHealth() == p.getMaxHealth(), "the commander took a round: " + p.getHealth());
        });
    }

    /** Hostile mobs are engaged without an order. */
    @GameTest(template = RANGE, timeoutTicks = 400)
    public static void soldierEngagesHostilesOnItsOwn(GameTestHelper h) {
        backstop(h);
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        SoldierEntity s = soldier(h, p, SoldierRole.MACHINE_GUNNER, new Vec3(4.5, 2, 2.5));
        s.orderHold(s.position());
        Mob husk = husk(h, new Vec3(5.5, 2, 10.5));
        h.succeedWhen(() -> h.assertTrue(!husk.isAlive(), "husk still standing: " + husk.getHealth()));
    }

    /** Radio: hold, follow, advance to the point looked at, attack what is looked at. */
    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void radioOrders(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 1.5));
        SoldierEntity a = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(2.5, 2, 2.5));
        SoldierEntity b = soldier(h, p, SoldierRole.MEDIC, new Vec3(6.5, 2, 2.5));
        h.assertTrue(a.order() == SoldierEntity.Order.FOLLOW, "new soldiers follow");
        h.assertTrue(RadioItem.give(p, RadioItem.Command.HOLD) == 2, "both hear it");
        h.assertTrue(a.order() == SoldierEntity.Order.HOLD && a.holdPosition() != null, "holding");
        p.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(4.5, 1.0, 9.5)));
        RadioItem.give(p, RadioItem.Command.ADVANCE);
        Vec3 spot = h.absoluteVec(new Vec3(4.5, 1.0, 9.5));
        h.assertTrue(a.holdPosition() != null && a.holdPosition().distanceTo(spot) < 3.5 && b.holdPosition().distanceTo(spot) < 3.5,
                "sent to the spot: " + a.holdPosition() + " / " + spot);
        Mob pig = EntityType.PIG.create(h.getLevel());
        Vec3 pp = h.absoluteVec(new Vec3(4.5, 2, 8.5));
        pig.moveTo(pp.x, pp.y, pp.z);
        pig.setNoAi(true);
        h.getLevel().addFreshEntity(pig);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, pig.position().add(0, 0.4, 0));
        RadioItem.give(p, RadioItem.Command.ATTACK);
        h.assertTrue(a.getTarget() == pig && b.getTarget() == pig, "attack the pig");
        RadioItem.give(p, RadioItem.Command.FOLLOW);
        h.assertTrue(a.order() == SoldierEntity.Order.FOLLOW && a.holdPosition() == null, "follow again");
        ItemStack radio = new ItemStack(ModItems.RADIO.get());
        RadioItem.setCommand(radio, RadioItem.Command.MOUNT);
        h.assertTrue(RadioItem.command(radio) == RadioItem.Command.MOUNT, "radio remembers the order");
        h.succeed();
    }

    /** Mount up: the soldier gets into the jeep behind its commander, takes the MG and works it. */
    @GameTest(template = RANGE, timeoutTicks = 400)
    public static void soldierMansTheJeepGun(GameTestHelper h) {
        backstop(h);
        VehicleEntity jeep = ModEntities.VEHICLES.get(VehicleType.JEEP).get().create(h.getLevel());
        Vec3 jp = h.absoluteVec(new Vec3(4.5, 2, 3.5));
        jeep.moveTo(jp.x, jp.y, jp.z, 0f, 0f);
        jeep.initNew();
        h.getLevel().addFreshEntity(jeep);
        ServerPlayer p = commander(h, new Vec3(2.5, 2, 1.5));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C50BMG).get(), 64));
        jeep.interact(p, InteractionHand.MAIN_HAND);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        SoldierEntity s = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(1.5, 2, 6.5));
        // the soldier gets in first, then the commander takes the wheel: the soldier moves to the gun
        s.orderBoard(jeep);
        h.runAfterDelay(40, () -> {
            h.assertTrue(s.getVehicle() == jeep, "soldier aboard");
            jeep.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(jeep.getFirstPassenger() == p && jeep.gunner() == s, "commander drives, soldier on the gun: " + jeep.getPassengers());
            Mob husk = husk(h, new Vec3(4.5, 2, 10.5));
            s.orderAttack(husk);
        });
        h.runAfterDelay(41, () -> h.succeedWhen(() -> {
            h.assertTrue(jeep.getAmmo(VehicleWeapon.HMG) < 64, "the MG fired");
            h.assertTrue(h.getLevel().getEntitiesOfClass(Mob.class, jeep.getBoundingBox().inflate(16), e -> e.getType() == EntityType.HUSK && e.isAlive()).isEmpty(),
                    "husk down");
        }));
    }

    /**
     * UH-60 with the commander at the controls: the soldier who climbs in after him takes the door guns (not the
     * co-pilot's seat) and works them on his own - the left gun at a husk to the south, then the right one at a husk
     * to the north.
     */
    @GameTest(template = RANGE, timeoutTicks = 400)
    public static void soldierWorksTheDoorGuns(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = ModEntities.VEHICLES.get(VehicleType.TRANSPORT_HELICOPTER).get().create(h.getLevel());
        Vec3 vp = h.absoluteVec(new Vec3(4.5, 2, 5.5));
        v.moveTo(vp.x, vp.y, vp.z, 90f, 0f);   // nose to the west: left door faces south
        v.initNew();
        h.getLevel().addFreshEntity(v);
        ServerPlayer p = commander(h, new Vec3(2.5, 2, 1.5));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C762X51).get(), 64));
        v.interact(p, InteractionHand.MAIN_HAND);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        int ammo = v.getAmmo(VehicleWeapon.DOOR_GUN);
        h.assertTrue(ammo > 0, "door gun ammo loaded");
        p.startRiding(v, true);
        SoldierEntity s = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(4.5, 2, 8.5));
        s.startRiding(v, true);
        h.assertTrue(v.getControllingPassenger() == p && v.gunner() == s && v.weaponOf(s) == VehicleWeapon.DOOR_GUN,
                "commander flies, the soldier is on the door guns: " + v.getPassengers());
        h.assertTrue(!v.enclosed(s), "the door gunner sits at his open window");
        Mob south = husk(h, new Vec3(4.5, 2, 10.5));
        s.orderAttack(south);
        int[] phase = {0};
        int[] left = {0};
        h.succeedWhen(() -> {
            if (phase[0] == 0) {
                h.assertTrue(!south.isAlive(), "south husk down");
                h.assertTrue(v.doorSide() == -1, "with the left gun");
                left[0] = v.getAmmo(VehicleWeapon.DOOR_GUN);
                h.assertTrue(left[0] < ammo, "fired");
                Mob north = husk(h, new Vec3(4.5, 2, 0.5));
                s.orderAttack(north);
                phase[0] = 1;
            }
            h.assertTrue(v.doorSide() == 1, "turned to the right gun");
            h.assertTrue(v.getAmmo(VehicleWeapon.DOOR_GUN) < left[0], "the right gun fired");
            h.assertTrue(h.getLevel().getEntitiesOfClass(Mob.class, v.getBoundingBox().inflate(12),
                    e -> e.getType() == EntityType.HUSK && e.isAlive()).isEmpty(), "north husk down");
        });
    }

    /**
     * Shot down to a third of his health in a fight, a soldier goes down wounded and lies still; a comrade runs over,
     * drags him away from the husk that hit him and patches him up, and he gets back on his feet.
     */
    @GameTest(template = RANGE, timeoutTicks = 500)
    public static void woundedSoldierIsDraggedOutAndPatchedUp(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        Mob husk = husk(h, new Vec3(4.5, 2, 10.5));
        husk.setInvulnerable(true);
        SoldierEntity casualty = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(4.5, 2, 7.5));
        SoldierEntity buddy = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(2.5, 2, 2.5));
        casualty.setHealth(10f);
        casualty.hurt(h.getLevel().damageSources().mobAttack(husk), 3f);
        casualty.setDeltaMovement(Vec3.ZERO); // (no knock-back slide: the test watches him lie still)
        h.assertTrue(casualty.wounded() && casualty.getPose() == net.minecraft.world.entity.Pose.SWIMMING, "down wounded: " + casualty.getHealth());
        h.assertTrue(casualty.getBbHeight() < 1f, "lying flat");
        double startGap = casualty.distanceTo(husk);
        Vec3 start = casualty.position();
        boolean[] dragged = {false};
        h.onEachTick(() -> {
            if (casualty.wounded() && casualty.position().distanceTo(start) > 1.5) dragged[0] = true;
        });
        h.runAfterDelay(4, () -> h.assertTrue(casualty.wounded() && casualty.position().distanceTo(start) < 0.5,
                "lies still where he fell until someone gets to him"));
        h.runAfterDelay(5, () -> h.succeedWhen(() -> {
            h.assertTrue(dragged[0], "dragged out");
            h.assertTrue(!casualty.wounded() && casualty.getPose() != net.minecraft.world.entity.Pose.SWIMMING, "back on his feet");
            h.assertTrue(casualty.getHealth() >= casualty.getMaxHealth() * SoldierEntity.RECOVERED_AT - 0.01f, "patched up: " + casualty.getHealth());
            h.assertTrue(casualty.distanceTo(husk) > startGap + 1.5, "further from the husk: " + casualty.distanceTo(husk) + " vs " + startGap);
        }));
    }

    /** Down with nobody to fetch him: once it has been quiet for a while he bandages himself and gets up. */
    @GameTest(template = RANGE, timeoutTicks = SoldierEntity.SELF_AID + 60)
    public static void woundedSoldierAloneBandagesHimself(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        Mob husk = husk(h, new Vec3(4.5, 2, 10.5));
        SoldierEntity s = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(4.5, 2, 5.5));
        husk.discard();
        s.setHealth(8f);
        s.hurt(h.getLevel().damageSources().mobAttack(husk), 1f);
        h.assertTrue(s.wounded(), "down");
        h.runAfterDelay(SoldierEntity.SELF_AID - 20, () -> h.assertTrue(s.wounded(), "still down before"));
        h.runAfterDelay(SoldierEntity.SELF_AID - 19, () -> h.succeedWhen(() -> {
            h.assertTrue(!s.wounded(), "up again");
            h.assertTrue(s.getHealth() >= s.getMaxHealth() * SoldierEntity.RECOVERED_AT - 0.01f, "bandaged");
        }));
    }

    /**
     * A husk behind a wall: of two soldiers on it, one (only one) works round the side of the wall to get a shot,
     * the other stays on the front.
     */
    @GameTest(template = RANGE, timeoutTicks = 300)
    public static void soldiersFlankATargetBehindCover(GameTestHelper h) {
        for (int x = 1; x < 8; x++)
            for (int y = 2; y < 5; y++) h.setBlock(new BlockPos(x, y, 8), net.minecraft.world.level.block.Blocks.OBSIDIAN);
        ServerPlayer p = commander(h, new Vec3(0.5, 2, 0.5));
        Mob husk = husk(h, new Vec3(4.5, 2, 9.5));
        husk.setInvulnerable(true);
        SoldierEntity a = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(3.5, 2, 3.5));
        SoldierEntity b = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(5.5, 2, 3.5));
        a.orderAttack(husk);
        b.orderAttack(husk);
        boolean[] seen = {false};
        Vec3 startA = a.position(), startB = b.position();
        double[] frontMoved = {0};
        int[] maxUnseen = {0};
        long[] firstUnseen = {-1};
        h.onEachTick(() -> {
            boolean fa = a.attackGoal().flanking(), fb = b.attackGoal().flanking();
            h.assertTrue(!(fa && fb), "never both at once");
            if (fa || fb) seen[0] = true;
            maxUnseen[0] = Math.max(maxUnseen[0], Math.max(a.attackGoal().unseen(), b.attackGoal().unseen()));
            if (maxUnseen[0] >= 12 && firstUnseen[0] < 0) firstUnseen[0] = h.getTick();
            // the one not flanking holds the front meanwhile
            if (fa) frontMoved[0] = Math.max(frontMoved[0], b.position().distanceTo(startB));
            if (fb) frontMoved[0] = Math.max(frontMoved[0], a.position().distanceTo(startA));
        });
        h.succeedWhen(() -> {
            h.assertTrue(frontMoved[0] < 2.5, "the other one held the front: moved " + frontMoved[0]);
            h.assertTrue(seen[0], "one of them goes round the flank: a " + a.position() + " sees " + a.getSensing().hasLineOfSight(husk)
                    + " target " + (a.getTarget() == husk) + ", b " + b.position() + " sees " + b.getSensing().hasLineOfSight(husk) + " t" + h.getTick() + " max unseen " + maxUnseen[0] + " at " + firstUnseen[0]);
            SoldierEntity f = a.getZ() > b.getZ() ? a : b;
            h.assertTrue(Math.abs(f.getX() - 4.5) > 3 || f.getZ() > 8, "round the end of the wall: " + f.position());
        });
    }

    /** The medic patches up its wounded commander and stops the bleeding. */
    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void medicTreatsTheCommander(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 6.5));
        p.setHealth(6f);
        p.addEffect(new MobEffectInstance(ModGear.BLEEDING, 600, 0));
        SoldierEntity m = soldier(h, p, SoldierRole.MEDIC, new Vec3(4.5, 2, 2.5));
        m.orderHold(m.position());
        long[] healedAt = {-1};
        h.succeedWhen(() -> {
            h.assertTrue(p.getHealth() > 10f, "healed: " + p.getHealth());
            h.assertTrue(!p.hasEffect(ModGear.BLEEDING), "bleeding stopped");
            // keep the medic ticking a while after the treatment: its goal used to run on with no patient and crash
            if (healedAt[0] < 0) healedAt[0] = h.getTick();
            h.assertTrue(h.getTick() >= healedAt[0] + 12 && m.isAlive(), "medic carries on after treating");
        });
    }

    private static VehicleEntity vehicle(GameTestHelper h, VehicleType type, Vec3 rel, boolean hostile) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 a = h.absoluteVec(rel);
        v.moveTo(a.x, a.y, a.z, 0f, 0f);
        v.initNew();
        if (hostile) v.setFaction(VehicleEntity.MERCENARY);
        h.getLevel().addFreshEntity(v);
        return v;
    }

    /**
     * Anti-tank soldier: shoulders the RPG and puts a rocket into a crewed enemy jeep, then has his carbine back in
     * hand. An empty enemy vehicle is not worth a rocket.
     */
    @GameTest(template = RANGE, timeoutTicks = 160, batch = "anti_tank") // alone: it would rocket other tests' enemy vehicles
    public static void antiTankSoldierRocketsACrewedEnemyVehicle(GameTestHelper h) {
        backstop(h);
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        VehicleEntity jeep = vehicle(h, VehicleType.JEEP, new Vec3(4.5, 2, 10.5), true);
        SoldierEntity at = soldier(h, p, SoldierRole.ANTI_TANK, new Vec3(4.5, 2, 1.5));
        at.orderHold(at.position());
        h.assertTrue(at.rockets() == SoldierEntity.MAX_ROCKETS, "three rockets");
        h.assertTrue(at.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.PLATE_CARRIER.get()), "plate carrier");
        h.assertTrue(at.antiTankTarget() == null, "nobody aboard: not worth a rocket");
        Mob crew = EntityType.VILLAGER.create(h.getLevel());
        crew.moveTo(jeep.position());
        crew.setNoAi(true);
        h.getLevel().addFreshEntity(crew);
        crew.startRiding(jeep, true);
        float hp = jeep.getHealth();
        boolean[] shouldered = {false};
        h.onEachTick(() -> {
            if (at.getMainHandItem().is(ModItems.GUNS.get("rpg7").get())) shouldered[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(at.rockets() == SoldierEntity.MAX_ROCKETS - 1, "one rocket fired: " + at.rockets());
            h.assertTrue(shouldered[0], "with the RPG on the shoulder");
            h.assertTrue(!jeep.isAlive() || jeep.getHealth() < hp - 40, "the jeep is hit hard: " + jeep.getHealth() + " of " + hp);
            h.assertTrue(!at.getMainHandItem().is(ModItems.GUNS.get("rpg7").get()), "carbine back in hand");
            h.assertTrue(p.getHealth() == p.getMaxHealth(), "the commander is fine");
        });
    }

    /** Engineer: walks over to a damaged jeep of his side and repairs it fully; an enemy vehicle he leaves alone. */
    @GameTest(template = RANGE, timeoutTicks = 500, batch = "engineer") // alone: it would mend other tests' vehicles
    public static void engineerRepairsADamagedVehicle(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(1.5, 2, 1.5));
        VehicleEntity jeep = vehicle(h, VehicleType.JEEP, new Vec3(4.5, 2, 8.5), false);
        jeep.setHealth(jeep.maxHealth() * 0.4f);
        VehicleEntity enemy = vehicle(h, VehicleType.JEEP, new Vec3(1.5, 2, 8.5), true);
        enemy.setHealth(enemy.maxHealth() * 0.3f);
        SoldierEntity e = soldier(h, p, SoldierRole.ENGINEER, new Vec3(6.5, 2, 2.5));
        h.assertTrue(e.repairJob() == jeep, "our jeep, not theirs");
        h.succeedWhen(() -> {
            h.assertTrue(jeep.getHealth() >= jeep.maxHealth() * 0.99f, "repaired: " + jeep.getHealth() / jeep.maxHealth()
                    + " gap " + SoldierEntity.gapTo(e, jeep) + " at " + e.position().subtract(jeep.position()) + " box " + jeep.getBoundingBox()
                    + " nav " + e.getNavigation().isDone());
            h.assertTrue(enemy.getHealth() <= enemy.maxHealth() * 0.3f + 0.01f, "the enemy jeep stays broken");
        });
    }

    /**
     * Radio operator: calls a mortar barrage down on a target 40 blocks off - four rounds out of the sky on and
     * around it - but never with a friend near the target.
     */
    @GameTest(template = RANGE, timeoutTicks = 300, batch = "radio_strike", skyAccess = true)
    public static void radioOperatorCallsInMortars(GameTestHelper h) {
        // outside the test structure (its barrier shell): open ground with a clear view
        Vec3 start = h.absoluteVec(new Vec3(4.5, 2, 18.5));
        var forced = GroundVehicleGameTests.forceChunks(h, start.add(0, 0, 20), 4);
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 4.5));
        SoldierEntity r = SoldierEntity.recruit(p, SoldierRole.RADIO, start);
        r.orderHold(start);
        Mob husk = EntityType.HUSK.create(h.getLevel());
        husk.moveTo(start.x, start.y, start.z + 40, 180f, 0f);
        husk.setNoAi(true);
        h.getLevel().addFreshEntity(husk);
        h.assertTrue(!r.clearOfFriends(p.position(), SoldierEntity.DANGER_CLOSE), "the commander counts as a friend");
        h.assertTrue(r.clearOfFriends(husk.position(), SoldierEntity.DANGER_CLOSE), "nobody of ours near the husk");
        java.util.Set<Integer> shells = new java.util.HashSet<>();
        java.util.List<Vec3> falls = new java.util.ArrayList<>();
        h.runAfterDelay(5, () -> r.orderAttack(husk));
        h.onEachTick(() -> {
            for (var sh : h.getLevel().getEntitiesOfClass(de.modernarms.vehicle.ShellEntity.class, husk.getBoundingBox().inflate(16, 60, 16)))
                if (sh.kind() == de.modernarms.vehicle.ShellEntity.Kind.MORTAR_81 && shells.add(sh.getId())) falls.add(sh.position());
        });
        h.runAfterDelay(40, () -> h.assertTrue(r.strikeUnderWay(), "fire mission called"));
        h.runAfterDelay(200, () -> {
            GroundVehicleGameTests.unforce(h, forced);
            h.assertTrue(shells.size() >= 3, "shells came down: " + shells.size());
            for (Vec3 f : falls) h.assertTrue(Math.hypot(f.x - husk.getX(), f.z - husk.getZ()) < 14, "on the target: " + f.subtract(husk.position()));
            h.assertTrue(!r.strikeUnderWay() && r.radioCooldown() > 0, "one mission, then a wait");
            // both stand outside the structure: the test framework would leave them behind for the next tests
            if (husk.isAlive()) husk.discard();
            r.discard();
            h.succeed();
        });
    }

    /** Commanders and their soldiers are on one side; a stranger is not. */
    @GameTest(template = RANGE)
    public static void sidesAndFriendlyFire(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(2.5, 2, 2.5)), other = commander(h, new Vec3(6.5, 2, 2.5));
        SoldierEntity a = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(2.5, 2, 5.5));
        SoldierEntity b = soldier(h, p, SoldierRole.RIFLEMAN, new Vec3(4.5, 2, 5.5));
        SoldierEntity c = soldier(h, other, SoldierRole.RIFLEMAN, new Vec3(6.5, 2, 5.5));
        h.assertTrue(SoldierEntity.allied(a, b) && SoldierEntity.allied(a, p) && a.isAlliedTo(p), "same side");
        h.assertTrue(!SoldierEntity.allied(a, c) && !SoldierEntity.allied(a, other), "other side");
        h.assertTrue(!SoldierEntity.allied(p, other), "players alone are not allied by this");
        h.assertTrue(!a.canAttack(p) && !a.canAttack(b), "never at its own side");
        h.succeed();
    }
}
