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

    /** The medic patches up its wounded commander and stops the bleeding. */
    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void medicTreatsTheCommander(GameTestHelper h) {
        ServerPlayer p = commander(h, new Vec3(4.5, 2, 6.5));
        p.setHealth(6f);
        p.addEffect(new MobEffectInstance(ModGear.BLEEDING, 600, 0));
        SoldierEntity m = soldier(h, p, SoldierRole.MEDIC, new Vec3(4.5, 2, 2.5));
        m.orderHold(m.position());
        h.succeedWhen(() -> {
            h.assertTrue(p.getHealth() > 10f, "healed: " + p.getHealth());
            h.assertTrue(!p.hasEffect(ModGear.BLEEDING), "bleeding stopped");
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
