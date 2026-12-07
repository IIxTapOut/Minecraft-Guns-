package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.explosive.AtMineBlockEntity;
import de.modernarms.explosive.C4Entity;
import de.modernarms.explosive.C4Item;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** C4 charges and anti-tank mines. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class ExplosivesGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel, float yaw, float pitch) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(rel);
        p.moveTo(pos.x, pos.y, pos.z, yaw, pitch);
        p.setYHeadRot(yaw);
        return p;
    }

    private static VehicleEntity vehicle(GameTestHelper h, VehicleType type, Vec3 rel) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 pos = h.absoluteVec(rel);
        v.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        v.initNew();
        h.getLevel().addFreshEntity(v);
        return v;
    }

    /**
     * The mine arms after three seconds; a zombie walking over it and its owner's own jeep do not set it off, an
     * empty tank rolling onto it does, and the tank loses its belly damage through the armour. The MRAP takes half.
     */
    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void antiTankMineWaitsForAVehicle(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 2, 4), rel2 = new BlockPos(4, 2, 9);
        h.setBlock(rel, ModBlocks.AT_MINE.get());
        h.setBlock(rel2, ModBlocks.AT_MINE.get());
        var mine = (AtMineBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        var mine2 = (AtMineBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel2));
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5), 0f, 0f);
        mine.setOwner(p.getUUID());
        mine2.setOwner(p.getUUID());
        var zombie = h.spawn(EntityType.ZOMBIE, new Vec3(4.5, 2, 4.5));
        zombie.setNoAi(true);
        VehicleEntity jeep = vehicle(h, VehicleType.JEEP, new Vec3(4.5, 2, 9.5));
        p.startRiding(jeep, true);
        h.runAfterDelay(AtMineBlockEntity.ARM_TICKS + 10, () -> {
            h.assertTrue(mine.armed(), "armed");
            h.assertBlockPresent(ModBlocks.AT_MINE.get(), rel);
            h.assertBlockPresent(ModBlocks.AT_MINE.get(), rel2);
            h.assertTrue(jeep.getHealth() == jeep.maxHealth(), "its owner's jeep rolls over it");
            zombie.discard();
            p.stopRiding();
            jeep.discard();
            VehicleEntity tank = vehicle(h, VehicleType.TANK, new Vec3(4.5, 2, 4.5));
            VehicleEntity mrap = vehicle(h, VehicleType.MRAP, new Vec3(4.5, 2, 9.5));
            h.runAfterDelay(6, () -> {
                h.assertBlockNotPresent(ModBlocks.AT_MINE.get(), rel);
                h.assertBlockNotPresent(ModBlocks.AT_MINE.get(), rel2);
                float tankLost = tank.maxHealth() - tank.getHealth();
                h.assertTrue(tankLost >= AtMineBlockEntity.VEHICLE_DAMAGE, "the tank's belly: " + tankLost);
                float mrapLost = mrap.isRemoved() ? mrap.maxHealth() : mrap.maxHealth() - mrap.getHealth();
                h.assertTrue(mrapLost >= AtMineBlockEntity.VEHICLE_DAMAGE * 0.5f && mrapLost < AtMineBlockEntity.VEHICLE_DAMAGE,
                        "the MRAP's V hull takes about half: " + mrapLost);
                tank.discard();
                mrap.discard();
                p.discard();
                h.succeed();
            });
        });
    }

    /**
     * A charge stuck to a tank rides along with it; another player's detonator does nothing, the owner's sets it off
     * through the armour. A charge on a block falls off as an item when the block goes, one pulled off comes back.
     */
    @GameTest(template = RANGE, timeoutTicks = 120)
    public static void c4StaysOnAndGoesOffOnCommand(GameTestHelper h) {
        VehicleEntity tank = vehicle(h, VehicleType.TANK, new Vec3(4.5, 2, 8.5));
        // standing south of it, looking north at the hull
        ServerPlayer p = player(h, new Vec3(4.5, 2, 3.0), 0f, 10f);
        ServerPlayer other = player(h, new Vec3(1.5, 2, 1.5), 0f, 0f);
        ItemStack c4 = new ItemStack(ModItems.C4.get(), 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, c4);
        tank.interact(p, InteractionHand.MAIN_HAND);
        h.assertValueEqual(c4.getCount(), 2, "one charge used");
        var charges = h.getLevel().getEntitiesOfClass(C4Entity.class, tank.getBoundingBox().inflate(4));
        h.assertTrue(charges.size() == 1, "a charge on the hull: " + charges.size());
        C4Entity charge = charges.get(0);
        h.assertTrue(charge.vehicle() == tank && charge.getZ() < tank.getZ(), "on the near side: " + charge.position().subtract(tank.position()));
        // on a block: the stone under it goes, it falls off
        BlockPos wall = new BlockPos(1, 2, 6);
        h.setBlock(wall, Blocks.STONE);
        BlockPos wallAbs = h.absolutePos(wall);
        C4Entity onWall = C4Entity.onBlock(h.getLevel(), p, Vec3.atCenterOf(wallAbs).add(0.5, 0, 0), new Vec3(1, 0, 0), wallAbs);
        h.getLevel().addFreshEntity(onWall);
        h.runAfterDelay(2, () -> {
            Vec3 before = charge.position().subtract(tank.position());
            tank.setPos(tank.getX() + 2, tank.getY(), tank.getZ());
            h.setBlock(wall, Blocks.AIR);
            h.runAfterDelay(12, () -> {
                Vec3 after = charge.position().subtract(tank.position());
                h.assertTrue(after.distanceTo(before) < 0.05, "rides along: " + before + " -> " + after);
                h.assertTrue(onWall.isRemoved(), "falls off when its block goes");
                var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(wallAbs).inflate(2),
                        e -> e.getItem().is(ModItems.C4.get()));
                h.assertTrue(dropped.size() == 1, "and lies there as an item: " + dropped.size());
                dropped.forEach(ItemEntity::discard);
                // someone else's detonator
                ItemStack det = new ItemStack(ModItems.DETONATOR.get());
                other.setItemInHand(InteractionHand.MAIN_HAND, det);
                det.use(h.getLevel(), other, InteractionHand.MAIN_HAND);
                h.assertFalse(charge.isRemoved(), "not someone else's");
                h.assertTrue(tank.getHealth() == tank.maxHealth(), "tank untouched");
                ItemStack mine = new ItemStack(ModItems.DETONATOR.get());
                p.setItemInHand(InteractionHand.MAIN_HAND, mine);
                mine.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                h.assertTrue(charge.isRemoved(), "the owner's detonator sets it off");
                float lost = tank.maxHealth() - tank.getHealth();
                h.assertTrue(lost >= C4Entity.VEHICLE_DAMAGE, "through the armour: " + lost);
                tank.discard();
                p.discard();
                other.discard();
                h.succeed();
            });
        });
    }
}
