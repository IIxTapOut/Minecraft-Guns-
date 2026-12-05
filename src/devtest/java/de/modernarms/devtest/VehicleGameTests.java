package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.JerryCanItem;
import de.modernarms.vehicle.RefineryBlockEntity;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class VehicleGameTests {
    private static final String RANGE = "range";

    private static VehicleEntity jeep(GameTestHelper h, Vec3 rel, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(VehicleType.JEEP).get().create(h.getLevel());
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

    private static void use(VehicleEntity v, ServerPlayer p, ItemStack st) {
        p.setItemInHand(InteractionHand.MAIN_HAND, st);
        v.interact(p, InteractionHand.MAIN_HAND);
    }

    @GameTest(template = RANGE)
    public static void jeepRefuelsLoadsUpgradesAndPacksUp(GameTestHelper h) {
        VehicleEntity v = jeep(h, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(v.getFuel() == 10f && v.getAmmo(VehicleWeapon.HMG) == 0, "fresh jeep: 10 L, no ammo");
        // refuel from a full can
        ItemStack can = JerryCanItem.full();
        use(v, p, can);
        h.assertTrue(v.getFuel() == 30f && JerryCanItem.fuel(can) == 0, "can emptied into the tank: " + v.getFuel());
        // ammunition
        ItemStack ammo = new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C50BMG).get(), 64);
        use(v, p, ammo);
        h.assertTrue(v.getAmmo(VehicleWeapon.HMG) == 64 && ammo.isEmpty(), "64 rounds loaded");
        ItemStack rifle = new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C556).get(), 10);
        use(v, p, rifle);
        h.assertTrue(rifle.getCount() == 10, "5.56 does not fit the .50");
        p.stopRiding(); // (any other item just gets you in)
        // armour kit: tougher and the health keeps its share
        v.setHealth(v.maxHealth() * 0.5f);
        use(v, p, new ItemStack(ModItems.UPGRADES.get(VehicleUpgrade.JEEP_ARMOR).get()));
        h.assertTrue(v.has(VehicleUpgrade.JEEP_ARMOR), "armour installed");
        h.assertTrue(Math.abs(v.maxHealth() - 104f) < 0.01f && Math.abs(v.getHealth() - 52f) < 0.01f, "health scaled: " + v.getHealth());
        h.assertTrue(v.maxSpeed() < VehicleType.JEEP.maxSpeed, "armour slows it down");
        // grenade launcher replaces the HMG
        use(v, p, new ItemStack(ModItems.UPGRADES.get(VehicleUpgrade.JEEP_GRENADE_LAUNCHER).get()));
        h.assertTrue(v.currentWeapon() == VehicleWeapon.GL40, "GL mounted");
        use(v, p, new ItemStack(ModItems.GRENADE_40MM.get(), 20));
        h.assertTrue(v.getAmmo(VehicleWeapon.GL40) == 20, "grenades loaded");
        // fuel rack: more capacity
        use(v, p, new ItemStack(ModItems.UPGRADES.get(VehicleUpgrade.JEEP_FUEL_RACK).get()));
        h.assertTrue(v.fuelCapacity() == 100f, "fuel rack adds 40 L");
        // toolkit + sneak removes the newest one (fuel rack), then the GL with its grenades
        p.setShiftKeyDown(true);
        use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
        h.assertFalse(v.has(VehicleUpgrade.JEEP_FUEL_RACK), "fuel rack removed");
        use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
        h.assertTrue(v.currentWeapon() == VehicleWeapon.HMG, "back to the HMG");
        h.assertTrue(p.getInventory().countItem(ModItems.GRENADE_40MM.get()) == 20, "grenades handed back");
        h.assertTrue(p.getInventory().countItem(ModItems.UPGRADES.get(VehicleUpgrade.JEEP_GRENADE_LAUNCHER).get()) == 1, "kit handed back");
        // repair, then pick up and place again: everything is kept
        p.setShiftKeyDown(false);
        use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
        h.assertTrue(v.getHealth() > 52f, "repaired");
        v.setHealth(v.maxHealth());
        p.getInventory().clearContent();
        p.setShiftKeyDown(true);
        use(v, p, ItemStack.EMPTY);
        h.assertTrue(v.isRemoved(), "picked up " + v.getHealth() + "/" + v.maxHealth() + " " + v.getPassengers() + " " + p.isSecondaryUseActive());
        ItemStack item = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(ModItems.VEHICLES.get(VehicleType.JEEP).get())) item = p.getInventory().getItem(i);
        }
        h.assertTrue(item.has(DataComponents.CUSTOM_DATA), "state stored in the item");
        p.setShiftKeyDown(false);
        BlockPos ground = h.absolutePos(new BlockPos(4, 1, 6));
        p.setItemInHand(InteractionHand.MAIN_HAND, item);
        item.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
        VehicleEntity placed = h.getLevel().getEntitiesOfClass(VehicleEntity.class, new net.minecraft.world.phys.AABB(ground).inflate(4)).stream().findFirst().orElse(null);
        h.assertTrue(placed != null && placed.has(VehicleUpgrade.JEEP_ARMOR) && placed.getAmmo(VehicleWeapon.HMG) == 64
                && placed.getFuel() == 30f, "placed again with armour, ammo and fuel");
        h.succeed();
    }

    /** Ordinary rifle rounds go through the soft-skinned jeep but bounce off the armour kit; .50 cal still hurts. */
    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void jeepArmourStopsRifleRounds(GameTestHelper h) {
        VehicleEntity soft = jeep(h, new Vec3(2.0, 2, 6.5), 0f);
        VehicleEntity armoured = jeep(h, new Vec3(6.8, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        use(armoured, p, new ItemStack(ModItems.UPGRADES.get(VehicleUpgrade.JEEP_ARMOR).get()));
        float soft0 = soft.getHealth(), arm0 = armoured.getHealth();
        h.assertTrue(armoured.bulletFactor(0.3f) == 0.03f && armoured.bulletFactor(0.1f) == 0f, "rifle ball barely scratches it");
        h.assertTrue(armoured.bulletFactor(0.85f) > 0.2f && soft.bulletFactor(0.1f) > 0.5f, ".50 penetrates, soft jeep takes pistol fire");
        // shoot both from the side through the door area (front box of the long hull)
        for (VehicleEntity v : new VehicleEntity[]{soft, armoured}) {
            Vec3 from = h.absoluteVec(new Vec3(v.getX() - h.absoluteVec(Vec3.ZERO).x, 2.3, 1.0));
            Vec3 target = v.position().add(0, 1.0, 1.2);
            BulletEntity b = new BulletEntity(h.getLevel(), null, 8f, 0.3f, 1f, 100f, 0f);
            b.launch(from, target.subtract(from), 800f);
            h.getLevel().addFreshEntity(b);
        }
        h.runAfterDelay(10, () -> {
            h.assertTrue(soft.getHealth() < soft0, "soft jeep was hit: " + soft.getHealth());
            h.assertTrue(armoured.getHealth() > arm0 - 0.5f, "armoured jeep shrugged it off: " + armoured.getHealth());
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void passengerCannotShootOwnVehicle(GameTestHelper h) {
        VehicleEntity v = jeep(h, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        p.startRiding(v, true);
        h.assertTrue(p.getVehicle() == v, "seated");
        float hp = v.getHealth();
        // shot from the seat straight forward through the windscreen frame
        Vec3 from = p.getEyePosition();
        BulletEntity b = new BulletEntity(h.getLevel(), p, 8f, 0.3f, 1f, 100f, 0f);
        b.launch(from, new Vec3(0, -0.2, 1), 800f);
        h.getLevel().addFreshEntity(b);
        h.runAfterDelay(8, () -> {
            h.assertTrue(v.getHealth() == hp, "own vehicle not hit");
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void jeepFallsAndSettlesOnGround(GameTestHelper h) {
        VehicleEntity v = jeep(h, new Vec3(4.5, 4.5, 6.5), 90f);
        h.runAfterDelay(40, () -> {
            h.assertTrue(v.onGround(), "on the ground");
            h.assertTrue(Math.abs(v.getY() - h.absoluteVec(new Vec3(0, 2, 0)).y) < 0.05, "resting on the floor: " + v.getY() + " vs " + h.absoluteVec(new Vec3(0, 1, 0)).y + " bb " + v.getBoundingBox());
            h.assertTrue(v.getHealth() == v.maxHealth(), "a short drop does no damage");
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void grenadeShellExplodesOnImpact(GameTestHelper h) {
        Mob zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 10));
        float hp = zombie.getHealth();
        Vec3 from = h.absoluteVec(new Vec3(4.5, 2.8, 1.5));
        ShellEntity s = new ShellEntity(h.getLevel(), null, ShellEntity.Kind.HE_40MM, from, new Vec3(0, 0.12, 2.5));
        h.getLevel().addFreshEntity(s);
        h.runAfterDelay(30, () -> {
            h.assertTrue(s.isRemoved(), "shell detonated");
            h.assertTrue(!zombie.isAlive() || zombie.getHealth() < hp - 5, "zombie caught in the blast: " + zombie.getHealth());
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 400)
    public static void refineryTurnsBiomassIntoDiesel(GameTestHelper h) {
        BlockPos fire = new BlockPos(4, 2, 6);
        BlockPos still = fire.above();
        h.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        h.setBlock(still, ModBlocks.REFINERY.get().defaultBlockState());
        RefineryBlockEntity be = (RefineryBlockEntity) h.getBlockEntity(still);
        ServerPlayer p = player(h);
        ItemStack wheat = new ItemStack(Items.WHEAT, 20);
        be.feed(p, wheat);
        h.assertTrue(wheat.isEmpty() && be.biomass() == 20, "wheat taken");
        // a cold still does nothing: no coal and no fire under the second one
        BlockPos cold = new BlockPos(7, 2, 6);
        h.setBlock(cold, ModBlocks.REFINERY.get().defaultBlockState());
        RefineryBlockEntity coldBe = (RefineryBlockEntity) h.getBlockEntity(cold);
        coldBe.feed(p, new ItemStack(Items.HAY_BLOCK, 2));
        h.assertTrue(coldBe.biomass() == 18, "a hay bale counts nine");
        h.runAfterDelay(RefineryBlockEntity.TICKS_PER_LITRE * 6 + 10, () -> {
            h.assertTrue(be.diesel() == 6, "6 L from 18 biomass: " + be.diesel());
            h.assertTrue(coldBe.diesel() == 0, "cold still makes nothing");
            h.assertTrue(h.getBlockState(still).getValue(de.modernarms.vehicle.RefineryBlock.LEVEL) > 0, "sight glass shows fuel");
            ItemStack can = new ItemStack(ModItems.JERRY_CAN.get());
            be.fillCan(p, can);
            h.assertTrue(JerryCanItem.fuel(can) == 6 && be.diesel() == 0, "tapped into the can");
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void vehicleRecipesCraft(GameTestHelper h) {
        var level = h.getLevel();
        ItemStack W = new ItemStack(ModItems.WHEEL.get()), I = new ItemStack(Items.IRON_INGOT), X = new ItemStack(Items.IRON_BLOCK),
                E = new ItemStack(ModItems.ENGINE.get());
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(W, I, W, X, E, X, W, I, W));
        var r = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, level);
        h.assertTrue(r.isPresent() && r.get().value().assemble(input, level.registryAccess()).is(ModItems.VEHICLES.get(VehicleType.JEEP).get()),
                "jeep recipe");
        h.succeed();
    }
}
