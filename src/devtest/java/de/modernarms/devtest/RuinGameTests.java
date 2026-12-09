package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.dealer.ArmsDealerEntity;
import de.modernarms.dealer.DealerVisits;
import de.modernarms.deco.MapTableBlock;
import de.modernarms.deco.StorageDecoBlockEntity;
import de.modernarms.deco.VariantDecoBlock;
import de.modernarms.entity.SeatEntity;
import de.modernarms.fob.FobManager;
import de.modernarms.map.MapDiscovery;
import de.modernarms.map.MapMarker;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModItems;
import de.modernarms.ruin.EmergencyGeneratorBlock;
import de.modernarms.ruin.FacilityLampBlock;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Abandoned installations (vault door, generator, files, the templates), furniture for the base, the arms dealer. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class RuinGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
    }

    /** A 3x3 vault door: without a card it stays shut; with one it opens (all nine blocks), the card is used up, it is counted. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "ruins")
    public static void vaultDoorNeedsKeycard(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(3.5, 2, 1.5));
        List<BlockPos> door = new ArrayList<>();
        for (int x = 2; x <= 4; x++)
            for (int y = 2; y <= 4; y++) {
                BlockPos at = h.absolutePos(new BlockPos(x, y, 3));
                level.setBlock(at, ModBlocks.VAULT_DOOR.get().defaultBlockState(), 3);
                door.add(at);
            }
        BlockPos mid = door.get(4);
        level.getBlockState(mid).useWithoutItem(level, p, hit(mid));
        h.assertTrue(door.stream().allMatch(b -> level.getBlockState(b).is(ModBlocks.VAULT_DOOR.get())), "shut without a card");
        level.getBlockState(mid).useItemOn(new ItemStack(Items.STICK), level, p, InteractionHand.MAIN_HAND, hit(mid));
        h.assertTrue(level.getBlockState(mid).is(ModBlocks.VAULT_DOOR.get()), "a stick is no card");
        h.assertTrue(level.getBlockState(mid).getDestroySpeed(level, mid) < 0, "cannot be broken");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.KEYCARD.get(), 2));
        level.getBlockState(mid).useItemOn(p.getMainHandItem(), level, p, InteractionHand.MAIN_HAND, hit(mid));
        h.assertTrue(door.stream().allMatch(level::isEmptyBlock), "all nine open");
        h.assertTrue(p.getMainHandItem().getCount() == 1, "card used up");
        h.assertTrue(ServiceRecord.get(p, ServiceRecord.RUINS) == 1, "counted");
        h.succeed();
    }

    /** The emergency generator lights the dead lamps round it (not those far away), and only once. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "ruins")
    public static void generatorLightsLamps(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        BlockPos gen = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(gen, ModBlocks.EMERGENCY_GENERATOR.get().defaultBlockState(), 3);
        BlockPos[] lamps = {h.absolutePos(new BlockPos(5, 4, 5)), h.absolutePos(new BlockPos(1, 4, 7)), gen.offset(30, 3, -20)};
        BlockPos far = gen.offset(EmergencyGeneratorBlock.REACH + 6, 0, 0);
        level.getChunk(far);
        for (BlockPos b : lamps) level.setBlock(b, ModBlocks.FACILITY_LAMP.get().defaultBlockState(), 3);
        level.setBlock(far, ModBlocks.FACILITY_LAMP.get().defaultBlockState(), 3);
        h.assertTrue(level.getBlockState(lamps[0]).getLightEmission(level, lamps[0]) == 0, "dark before");
        level.getBlockState(gen).useWithoutItem(level, p, hit(gen));
        for (BlockPos b : lamps) h.assertTrue(level.getBlockState(b).getValue(FacilityLampBlock.LIT), "lit at " + b);
        h.assertTrue(level.getBlockState(lamps[0]).getLightEmission(level, lamps[0]) > 10, "bright");
        h.assertTrue(!level.getBlockState(far).getValue(FacilityLampBlock.LIT), "too far");
        h.assertTrue(level.getBlockState(gen).getValue(EmergencyGeneratorBlock.LIT), "running");
        for (BlockPos b : lamps) level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(far, Blocks.AIR.defaultBlockState(), 3);
        h.succeed();
    }

    /** A secret file: read, it is used up. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "ruins")
    public static void intelFileIsRead(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.INTEL_FILE.get()));
        p.getMainHandItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getMainHandItem().isEmpty(), "read and gone");
        h.succeed();
    }

    /** The three installations: each has a vault door, a generator, dead lamps, the office chest with the keycard, vault chests; on the map they are RUIN. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "ruins")
    public static void installationTemplates(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String n : new String[]{"ruin_radar", "ruin_missile", "ruin_sub_pen"}) {
            ResourceLocation id = ModernArms.id(n);
            StructureTemplate t = level.getStructureManager().get(id).orElse(null);
            h.assertTrue(t != null, n + " exists");
            StructurePlaceSettings s = new StructurePlaceSettings();
            h.assertTrue(t.filterBlocks(BlockPos.ZERO, s, ModBlocks.VAULT_DOOR.get()).size() == 9, n + ": a 3x3 vault door");
            h.assertTrue(t.filterBlocks(BlockPos.ZERO, s, ModBlocks.EMERGENCY_GENERATOR.get()).size() == 1, n + ": a generator");
            h.assertTrue(t.filterBlocks(BlockPos.ZERO, s, ModBlocks.FACILITY_LAMP.get()).size() >= 6, n + ": lamps");
            int office = 0, vault = 0;
            for (Block b : new Block[]{Blocks.CHEST, Blocks.BARREL})
                for (StructureTemplate.StructureBlockInfo i : t.filterBlocks(BlockPos.ZERO, s, b)) {
                    CompoundTag nbt = i.nbt();
                    String loot = nbt == null ? "" : nbt.getString("LootTable");
                    if (loot.endsWith("ruin_office")) office++;
                    if (loot.endsWith("ruin_vault")) vault++;
                }
            h.assertTrue(office >= 1 && vault == 3, n + ": office " + office + ", vault " + vault);
            h.assertTrue(MapDiscovery.kindOf(id) == MapMarker.Kind.RUIN, n + " on the map");
        }
        h.succeed();
    }

    /** Furniture: locker keeps things, a chair seats you, a sign changes its picture, a map table counts as carrying a map. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "ruins")
    public static void baseFurniture(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        BlockPos locker = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlock(locker, ModBlocks.LOCKER.get().defaultBlockState(), 3);
        h.assertTrue(level.getBlockEntity(locker) instanceof StorageDecoBlockEntity, "locker holds things");
        StorageDecoBlockEntity be = (StorageDecoBlockEntity) level.getBlockEntity(locker);
        h.assertTrue(be.getContainerSize() == 27, "27 slots");
        be.setItem(0, new ItemStack(Items.DIAMOND, 3));
        level.setBlock(locker, Blocks.AIR.defaultBlockState(), 3);
        h.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(locker).inflate(2),
                e -> e.getItem().is(Items.DIAMOND)).isEmpty(), "broken: its things drop");

        BlockPos sign = h.absolutePos(new BlockPos(5, 2, 3));
        level.setBlock(sign, ModBlocks.PICTOGRAM_SIGN.get().defaultBlockState(), 3);
        level.getBlockState(sign).useWithoutItem(level, p, hit(sign));
        h.assertTrue(level.getBlockState(sign).getValue(VariantDecoBlock.SIGN) == 1, "next picture");

        BlockPos chair = h.absolutePos(new BlockPos(2, 2, 5));
        level.setBlock(chair, ModBlocks.FOLDING_CHAIR.get().defaultBlockState(), 3);
        level.getBlockState(chair).useWithoutItem(level, p, hit(chair));
        h.assertTrue(p.getVehicle() instanceof SeatEntity, "seated");
        p.stopRiding();

        h.assertTrue(!MapTableBlock.near(p), "no table yet");
        BlockPos table = h.absolutePos(new BlockPos(1, 2, 3));
        level.setBlock(table, ModBlocks.MAP_TABLE.get().defaultBlockState(), 3);
        h.assertTrue(MapTableBlock.near(p), "at the map table");
        for (BlockPos b : new BlockPos[]{sign, chair, table}) level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(locker).inflate(6), e -> e instanceof SeatEntity
                || e instanceof net.minecraft.world.entity.item.ItemEntity)) e.discard();
        h.succeed();
    }

    /** The dealer: comes to the gate with his truck (no fuel), has six or more wares for emeralds, cannot be hurt, leaves with it all; the next visit brings other wares. */
    @GameTest(template = RANGE, timeoutTicks = 30, batch = "dealer")
    public static void armsDealerVisits(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos t0 = h.absolutePos(BlockPos.ZERO);
        // plan (103, -9), where he parks, lands on the test at (2, 2)
        Object[] old = FobManager.pretendBase(level, t0.offset(2 - DealerVisits.PX, 0, 2 - DealerVisits.PZ), t0.getY());
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        try {
            ArmsDealerEntity a = DealerVisits.arrive(level);
            h.assertTrue(a != null && DealerVisits.get(level).here(), "arrived");
            BlockPos gate = h.absolutePos(new BlockPos(2, 2, 2));
            double dx = a.getX() - gate.getX() - 0.5, dz = a.getZ() - gate.getZ() - 0.5;
            h.assertTrue(dx * dx + dz * dz < 16, "at the gate: " + a.blockPosition() + " / " + gate);
            List<VehicleEntity> truck = level.getEntitiesOfClass(VehicleEntity.class, a.getBoundingBox().inflate(8), v -> v.getTags().contains("dealer_truck"));
            h.assertTrue(truck.size() == 1 && truck.get(0).getFuel() == 0f, "his truck, tank empty");
            var offers = a.getOffers();
            h.assertTrue(offers.size() >= 6, "wares: " + offers.size());
            for (MerchantOffer o : offers)
                h.assertTrue(o.getBaseCostA().is(Items.EMERALD) || o.getBaseCostA().is(Items.EMERALD_BLOCK), "paid in emeralds");
            List<String> first = new ArrayList<>();
            for (MerchantOffer o : offers) first.add(o.getResult().getItem() + "x" + o.getResult().getCount() + "@" + o.getBaseCostA().getCount());
            h.assertTrue(!a.hurt(level.damageSources().playerAttack(p), 10f) && a.getHealth() == a.getMaxHealth(), "cannot be hurt");
            // a trade: emeralds for the first ware
            MerchantOffer o = offers.get(0);
            h.assertTrue(o.satisfiedBy(new ItemStack(o.getBaseCostA().getItem(), 64), ItemStack.EMPTY), "can be bought");
            DealerVisits.leave(level);
            h.assertTrue(!DealerVisits.get(level).here() && a.isRemoved() && truck.get(0).isRemoved(), "gone, truck and all");
            ArmsDealerEntity b = DealerVisits.arrive(level);
            List<String> second = new ArrayList<>();
            for (MerchantOffer x : b.getOffers()) second.add(x.getResult().getItem() + "x" + x.getResult().getCount() + "@" + x.getBaseCostA().getCount());
            h.assertTrue(!first.equals(second), "other wares");
            DealerVisits.leave(level);
            h.succeed();
        } finally {
            if (DealerVisits.get(level).here()) DealerVisits.leave(level);
            FobManager.restoreBase(level, old);
        }
    }
}
