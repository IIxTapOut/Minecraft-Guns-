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
        return spawn(h, VehicleType.JEEP, rel, yaw);
    }

    private static VehicleEntity spawn(GameTestHelper h, VehicleType type, Vec3 rel, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        v.moveTo(p.x, p.y, p.z, yaw, 0f);
        v.initNew();
        h.getLevel().addFreshEntity(v);
        return v;
    }

    /** Obsidian wall across the far end of the range: live rounds must not fly into the neighbouring tests. */
    private static void backstop(GameTestHelper h) {
        for (int x = 0; x < 9; x++)
            for (int y = 1; y < 6; y++) h.setBlock(new BlockPos(x, y, 12), net.minecraft.world.level.block.Blocks.OBSIDIAN);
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

    /** Every ground vehicle, boat and helicopter has four or five kits now; the shared kits work on the new ones. */
    @GameTest(template = RANGE)
    public static void laterVehiclesHaveTheirKitsAndTheKitsWork(GameTestHelper h) {
        for (VehicleType t : VehicleType.values()) {
            if (t.fixedWing || t.remote || t.handheld || t.emplacement || t.nation != null) continue;
            long n = java.util.Arrays.stream(de.modernarms.vehicle.VehicleUpgrade.values()).filter(u -> u.type == t).count();
            h.assertTrue(n >= 4, t + " has only " + n + " kits");
            java.util.Set<Integer> idx = new java.util.HashSet<>();
            for (var u : de.modernarms.vehicle.VehicleUpgrade.values())
                if (u.type == t) h.assertTrue(idx.add(u.index), t + ": two kits on slot " + u.index);
        }
        VehicleEntity mrap = spawn(h, VehicleType.MRAP, new Vec3(3.5, 2, 4.5), 0f);
        float fuel = mrap.fuelCapacity();
        double speed = mrap.maxSpeed();
        h.assertTrue(mrap.fitUpgrade(de.modernarms.vehicle.VehicleUpgrade.MRAP_FUEL), "the jerry cans go on");
        h.assertTrue(Math.abs(mrap.fuelCapacity() - fuel - 60f) < 0.01f, "+60 L: " + mrap.fuelCapacity());
        h.assertTrue(mrap.fitUpgrade(de.modernarms.vehicle.VehicleUpgrade.MRAP_SLAT), "the slat cage goes on");
        h.assertTrue(mrap.maxSpeed() < speed, "the cage slows it a little");
        VehicleEntity leo = spawn(h, VehicleType.LEOPARD2, new Vec3(8.5, 2, 9.5), 0f);
        double ls = leo.maxSpeed();
        float hp = leo.maxHealth();
        leo.fitUpgrade(de.modernarms.vehicle.VehicleUpgrade.LEOPARD_ENGINE);
        leo.fitUpgrade(de.modernarms.vehicle.VehicleUpgrade.LEOPARD_ERA);
        h.assertTrue(leo.maxSpeed() > ls, "the power pack makes it faster");
        h.assertTrue(leo.maxHealth() >= hp + 60f - 0.01f, "the add-on armour adds hit points");
        VehicleEntity truck = spawn(h, VehicleType.SUPPLY_TRUCK, new Vec3(12.5, 2, 3.5), 0f);
        truck.fitUpgrade(de.modernarms.vehicle.VehicleUpgrade.SUPPLY_SEARCHLIGHT);
        h.assertTrue(truck.hasLight(), "the supply truck has a working searchlight");
        mrap.discard();
        leo.discard();
        truck.discard();
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void paintKitRepaintsLandVehiclesAndThePaintIsSaved(GameTestHelper h) {
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(tank.camo() == de.modernarms.vehicle.Camo.STANDARD && tank.paintable(), "a new tank wears factory paint");
        ItemStack kit = new ItemStack(ModItems.PAINT_KIT.get());
        de.modernarms.vehicle.PaintKitItem.setScheme(kit, de.modernarms.vehicle.Camo.DESERT);
        use(tank, p, kit);
        h.assertTrue(tank.camo() == de.modernarms.vehicle.Camo.DESERT && kit.getDamageValue() == 1, "painted desert, one use spent");
        use(tank, p, kit);
        h.assertTrue(kit.getDamageValue() == 1, "same scheme again costs nothing");
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tank.saveWithoutId(tag);
        VehicleEntity copy = ModEntities.VEHICLES.get(VehicleType.TANK).get().create(h.getLevel());
        copy.load(tag);
        h.assertTrue(copy.camo() == de.modernarms.vehicle.Camo.DESERT, "paint survives save and load: " + copy.camo());
        VehicleEntity heli = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 2.5), 0f);
        use(heli, p, kit);
        h.assertTrue(heli.camo() == de.modernarms.vehicle.Camo.STANDARD && kit.getDamageValue() == 1, "aircraft keep their paint");
        VehicleEntity merc = spawn(h, VehicleType.IFV, new Vec3(1.5, 2, 9.5), 0f);
        merc.setFaction(VehicleEntity.MERCENARY);
        h.assertTrue(merc.camo() == de.modernarms.vehicle.Camo.forBiome(h.getLevel(), merc.blockPosition())
                && merc.camo() != de.modernarms.vehicle.Camo.STANDARD, "mercenaries paint to suit the land: " + merc.camo());
        h.succeed();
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
        use(v, p, new ItemStack(VehicleUpgrade.JEEP_ARMOR.item()));
        h.assertTrue(v.has(VehicleUpgrade.JEEP_ARMOR), "armour installed");
        h.assertTrue(Math.abs(v.maxHealth() - 120f) < 0.01f && Math.abs(v.getHealth() - 60f) < 0.01f, "health scaled: " + v.getHealth());
        h.assertTrue(v.maxSpeed() < VehicleType.JEEP.maxSpeed, "armour slows it down");
        // grenade launcher replaces the HMG
        use(v, p, new ItemStack(VehicleUpgrade.JEEP_GRENADE_LAUNCHER.item()));
        h.assertTrue(v.currentWeapon() == VehicleWeapon.GL40, "GL mounted");
        use(v, p, new ItemStack(ModItems.GRENADE_40MM.get(), 20));
        h.assertTrue(v.getAmmo(VehicleWeapon.GL40) == 20, "grenades loaded");
        // fuel rack: more capacity
        use(v, p, new ItemStack(VehicleUpgrade.JEEP_FUEL_RACK.item()));
        h.assertTrue(v.fuelCapacity() == 100f, "fuel rack adds 40 L");
        // toolkit + sneak removes the newest one (fuel rack), then the GL with its grenades
        p.setShiftKeyDown(true);
        use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
        h.assertFalse(v.has(VehicleUpgrade.JEEP_FUEL_RACK), "fuel rack removed");
        use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
        h.assertTrue(v.currentWeapon() == VehicleWeapon.HMG, "back to the HMG");
        h.assertTrue(p.getInventory().countItem(ModItems.GRENADE_40MM.get()) == 20, "grenades handed back");
        h.assertTrue(p.getInventory().countItem(VehicleUpgrade.JEEP_GRENADE_LAUNCHER.item()) == 1, "kit handed back");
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
        use(armoured, p, new ItemStack(VehicleUpgrade.JEEP_ARMOR.item()));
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
        ItemStack P = new ItemStack(ModItems.ARMOR_PLATE.get()), C = new ItemStack(ModItems.CANNON_BARREL.get()),
                T = new ItemStack(ModItems.TRACK_SEGMENT.get()), Z = new ItemStack(ModItems.BLUEPRINTS.get(de.modernarms.gun.Blueprint.ARMOR).get());
        var tankIn = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(P, C, P, T, E, T, P, ItemStack.EMPTY, P));
        var builder = h.makeMockServerPlayerInLevel();
        builder.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        de.modernarms.gun.Blueprints.forget(builder);
        try {
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(builder);
            h.assertTrue(level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, tankIn, level)
                    .map(x -> !x.value().assemble(tankIn, level.registryAccess()).is(ModItems.VEHICLES.get(VehicleType.TANK).get())).orElse(true),
                    "no tank before the armour blueprint is known");
            de.modernarms.gun.Blueprints.learn(builder, de.modernarms.gun.Blueprint.ARMOR);
            var tr = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, tankIn, level);
            h.assertTrue(tr.isPresent() && tr.get().value().assemble(tankIn, level.registryAccess()).is(ModItems.VEHICLES.get(VehicleType.TANK).get()),
                    "tank recipe");
        } finally {
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
        }
        h.assertTrue(Z.getItem() instanceof de.modernarms.item.BlueprintItem, "armour blueprint");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void tankSwitchesRoundsAndReloads(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        use(v, p, new ItemStack(ModItems.TANK_SHELL_AP.get(), 4));
        use(v, p, new ItemStack(ModItems.TANK_SHELL_HE.get(), 3));
        use(v, p, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C762X51).get(), 50));
        h.assertTrue(v.getAmmo(VehicleWeapon.CANNON_AP) == 4 && v.getAmmo(VehicleWeapon.CANNON_HE) == 3
                && v.getAmmo(VehicleWeapon.COAX) == 50, "three ammo stores loaded");
        h.assertTrue(v.weapons().equals(java.util.List.of(VehicleWeapon.CANNON_AP, VehicleWeapon.CANNON_HE, VehicleWeapon.COAX)), "tank weapons");
        p.startRiding(v, true);
        h.assertTrue(v.getControllingPassenger() == p && v.enclosed(p), "commander sits inside the turret");
        v.setFiring(true);
        h.runAfterDelay(30, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.CANNON_AP) == 3, "one AP round per trigger pull: " + v.getAmmo(VehicleWeapon.CANNON_AP));
            h.assertTrue(v.reloadTicks() > 40, "loader is ramming the next round: " + v.reloadTicks());
            v.setFiring(true);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.CANNON_AP) == 3, "cannot fire while loading");
            v.cycleWeapon(p);
            h.assertTrue(v.currentWeapon() == VehicleWeapon.CANNON_HE && v.reloadTicks() >= 0, "switched to HE");
        });
        h.runAfterDelay(160, () -> {
            v.setFiring(true);
        });
        h.runAfterDelay(165, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.CANNON_HE) == 2, "HE fired after reloading: " + v.getAmmo(VehicleWeapon.CANNON_HE));
            v.cycleWeapon(p);
            h.assertTrue(v.currentWeapon() == VehicleWeapon.COAX, "coax next");
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void armourDecidesWhatPenetrates(GameTestHelper h) {
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        var level = h.getLevel();
        ShellEntity probe = new ShellEntity(level, null, ShellEntity.Kind.AP_120, tank.position(), Vec3.ZERO);
        float hp = tank.getHealth();
        tank.shellHit(probe, ShellEntity.Kind.AP_120, null);
        float ap = hp - tank.getHealth();
        h.assertTrue(Math.abs(ap - ShellEntity.Kind.AP_120.directDamage) < 0.01f, "sabot goes through: " + ap);
        hp = tank.getHealth();
        tank.shellHit(probe, ShellEntity.Kind.HE_120, null);
        float he = hp - tank.getHealth();
        h.assertTrue(he > 0 && he < 10, "HE mostly splashes off heavy armour: " + he);
        hp = tank.getHealth();
        tank.shellHit(probe, ShellEntity.Kind.HE_25MM, null);
        h.assertTrue(hp - tank.getHealth() < 4, "25 mm barely scratches a tank");
        // reactive armour takes the edge off the sabot
        ServerPlayer p = player(h);
        use(tank, p, new ItemStack(VehicleUpgrade.TANK_ERA.item()));
        h.assertTrue(tank.has(VehicleUpgrade.TANK_ERA), "ERA fitted");
        hp = tank.getHealth();
        tank.shellHit(probe, ShellEntity.Kind.AP_120, null);
        h.assertTrue(hp - tank.getHealth() < ap * 0.6f, "ERA: " + (hp - tank.getHealth()));
        // 25 mm goes through an IFV's sides, slat armour stops missiles
        VehicleEntity ifv = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 6.5), 90f);
        hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.HE_25MM, null);
        h.assertTrue(Math.abs(hp - ifv.getHealth() - ShellEntity.Kind.HE_25MM.directDamage) < 0.01f, "autocannon defeats light armour");
        hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.ATGM, null);
        float atgm = hp - ifv.getHealth();
        use(ifv, p, new ItemStack(VehicleUpgrade.IFV_SLAT.item()));
        hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.ATGM, null);
        h.assertTrue(hp - ifv.getHealth() < atgm * 0.5f, "slat cage defeats the missile");
        probe.discard();
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void ifvCarriesTroopsUnderArmour(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer driver = player(h), trooper = player(h);
        driver.startRiding(v, true);
        trooper.startRiding(v, true);
        h.assertTrue(v.getPassengers().size() == 2 && v.enclosed(trooper), "trooper inside");
        Mob zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 2));
        float hp = trooper.getHealth(), vhp = v.getHealth();
        trooper.hurt(h.getLevel().damageSources().mobAttack(zombie), 5f);
        h.assertTrue(trooper.getHealth() == hp, "a zombie cannot reach the troops inside");
        trooper.hurt(h.getLevel().damageSources().explosion(null, null), 10f);
        h.assertTrue(trooper.getHealth() == hp, "a blast outside does not reach them either");
        h.assertTrue(v.getHealth() <= vhp, "the hull takes it");
        h.assertTrue(v.weapons().equals(java.util.List.of(VehicleWeapon.AUTOCANNON, VehicleWeapon.COAX)), "IFV weapons");
        use(v, player(h), new ItemStack(VehicleUpgrade.IFV_ATGM.item()));
        h.assertTrue(v.weapons().contains(VehicleWeapon.ATGM), "missile launcher adds a weapon");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 120)
    public static void smokeScreenBreaksLineOfSight(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        use(v, p, new ItemStack(ModItems.SMOKE_CANISTER.get()));
        h.assertTrue(v.smokeSalvos() == 0, "no dischargers yet: canister not taken");
        use(v, p, new ItemStack(VehicleUpgrade.TANK_SMOKE.item()));
        use(v, p, new ItemStack(ModItems.SMOKE_CANISTER.get(), 5));
        h.assertTrue(v.smokeSalvos() == 1, "one salvo loaded");
        p.startRiding(v, true);
        v.launchSmoke(p);
        h.assertTrue(v.smokeSalvos() == 0, "salvo fired");
        int grenades = h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(4)).size();
        h.assertTrue(grenades == 6, "six smoke grenades: " + grenades);
        // (they would land in the neighbouring tests)
        h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(4)).forEach(e -> e.discard());
        // a cloud between a skeleton and its prey hides the prey
        Mob skeleton = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(1, 2, 1));
        Mob villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(7, 2, 11));
        de.modernarms.vehicle.SmokeScreenEntity cloud = new de.modernarms.vehicle.SmokeScreenEntity(h.getLevel(),
                skeleton.position().add(villager.position()).scale(0.5).add(0, 1.5, 0));
        h.getLevel().addFreshEntity(cloud);
        h.runAfterDelay(40, () -> {
            skeleton.setTarget(villager);
            // (gunfire noise from the tank tests running alongside may give it another target; not the villager)
            h.assertTrue(skeleton.getTarget() != villager, "cannot target through the smoke: cloud " + cloud.position()
                    + " removed=" + cloud.isRemoved() + " r=" + cloud.radius() + " hides=" + cloud.hides(skeleton.getEyePosition(), villager.getEyePosition())
                    + " blocks=" + de.modernarms.vehicle.SmokeScreenEntity.blocksSight(h.getLevel(), skeleton.getEyePosition(), villager.getEyePosition())
                    + " skel=" + skeleton.getEyePosition() + " alive=" + skeleton.isAlive() + " vill=" + villager.getEyePosition() + " alive=" + villager.isAlive());
            // clear every cloud, including the ones from the tank's salvo
            h.getLevel().getEntitiesOfClass(de.modernarms.vehicle.SmokeScreenEntity.class, v.fullBounds().inflate(40)).forEach(e -> e.discard());
            skeleton.setTarget(villager);
            h.assertTrue(skeleton.getTarget() == villager, "clear view again");
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void tankKitsChangeHowItDrives(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        double base = v.maxSpeed();
        use(v, p, new ItemStack(VehicleUpgrade.TANK_ENGINE.item()));
        h.assertTrue(v.maxSpeed() > base * 1.15, "power pack is faster");
        use(v, p, new ItemStack(VehicleUpgrade.TANK_RWS.item()));
        h.assertTrue(v.weapons().contains(VehicleWeapon.HMG), "roof .50");
        use(v, p, new ItemStack(VehicleUpgrade.TANK_CAMO.item()));
        h.assertTrue(v.hasCamo() && v.hidden(), "standing still under the net");
        use(v, p, new ItemStack(VehicleUpgrade.JEEP_ARMOR.item()));
        h.assertTrue(!v.has(VehicleUpgrade.JEEP_ARMOR), "jeep kit does not fit");
        // the searchlight and the smoke dischargers are shared kits: the same item fits the IFV
        VehicleEntity ifv = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 6.5), 90f);
        use(ifv, p, new ItemStack(VehicleUpgrade.JEEP_SEARCHLIGHT.item()));
        h.assertTrue(ifv.has(VehicleUpgrade.IFV_SEARCHLIGHT) && ifv.hasLight(), "searchlight fits the IFV");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void swordsAndArrowsDoNothingToVehicles(GameTestHelper h) {
        ServerPlayer p = player(h);
        var level = h.getLevel();
        for (VehicleType t : VehicleType.values()) {
            VehicleEntity v = spawn(h, t, new Vec3(4.5, 2, 6.5), 0f);
            float hp = v.getHealth();
            v.hurt(level.damageSources().playerAttack(p), 12f);
            var zombie = new net.minecraft.world.entity.monster.Zombie(level);
            v.hurt(level.damageSources().mobAttack(zombie), 8f);
            var arrow = new net.minecraft.world.entity.projectile.Arrow(net.minecraft.world.entity.EntityType.ARROW, level);
            v.hurt(level.damageSources().arrow(arrow, p), 9f);
            var trident = new net.minecraft.world.entity.projectile.ThrownTrident(net.minecraft.world.entity.EntityType.TRIDENT, level);
            v.hurt(level.damageSources().trident(trident, p), 8f);
            h.assertTrue(v.getHealth() == hp, t.id + " ignores swords, claws, arrows and tridents: " + v.getHealth());
            // explosions still do
            v.hurt(level.damageSources().explosion(null, null), 20f);
            h.assertTrue(v.getHealth() < hp, t.id + " hurt by a blast");
            v.discard();
        }
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void eachVehicleHasItsOwnArmour(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity jeep = spawn(h, VehicleType.JEEP, new Vec3(4.5, 2, 6.5), 0f);
        VehicleEntity ifv = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 6.5), 0f);
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        h.assertTrue(jeep.maxHealth() < ifv.maxHealth() && ifv.maxHealth() < tank.maxHealth(), "hit points rise with weight");
        h.assertTrue(jeep.armorClass() < ifv.armorClass() && ifv.armorClass() < tank.armorClass(), "armour rises with weight");
        h.assertTrue(jeep.explosionFactor() > ifv.explosionFactor() && ifv.explosionFactor() > tank.explosionFactor(), "blast resistance");
        // 5.56 (pen 0.3): soft truck takes it, the IFV does not; a .50 cal (0.9) still hurts the IFV, never the tank
        h.assertTrue(jeep.bulletFactor(0.3f) > 0.3f && ifv.bulletFactor(0.3f) == 0f && tank.bulletFactor(0.3f) == 0f, "rifle");
        h.assertTrue(ifv.bulletFactor(0.9f) > 0f && tank.bulletFactor(0.9f) == 0f, "heavy MG");
        // the armour kits make each of them tougher
        float jHp = jeep.maxHealth(), jBlast = jeep.explosionFactor();
        use(jeep, p, new ItemStack(VehicleUpgrade.JEEP_ARMOR.item()));
        h.assertTrue(jeep.maxHealth() > jHp && jeep.explosionFactor() < jBlast, "truck armour: hit points and blast");
        h.assertTrue(jeep.bulletFactor(0.3f) < 0.05f && jeep.bulletFactor(0.85f) > 0f, "plates stop rifles, not a Barrett");
        float tHp = tank.maxHealth(), tBlast = tank.explosionFactor();
        use(tank, p, new ItemStack(VehicleUpgrade.TANK_ERA.item()));
        h.assertTrue(tank.maxHealth() > tHp && tank.explosionFactor() < tBlast, "ERA");
        float iHp = ifv.maxHealth(), iBlast = ifv.explosionFactor();
        use(ifv, p, new ItemStack(VehicleUpgrade.IFV_SLAT.item()));
        h.assertTrue(ifv.maxHealth() > iHp && ifv.explosionFactor() < iBlast, "slat cage");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 160)
    public static void firingGivesTheCamouflageAway(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        use(v, p, new ItemStack(VehicleUpgrade.TANK_CAMO.item()));
        use(v, p, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C762X51).get(), 20));
        p.startRiding(v, true);
        v.cycleWeapon(p);
        v.cycleWeapon(p);
        h.assertTrue(v.currentWeapon() == VehicleWeapon.COAX && v.hidden(), "hidden under the net, coax selected");
        v.setFiring(true);
        h.runAfterDelay(10, () -> {
            v.setFiring(false);
            h.assertTrue(v.getAmmo(VehicleWeapon.COAX) < 20 && !v.hidden(), "coax ready at once, muzzle flash gives the tank away");
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(v.hidden(), "hidden again after a while");
            h.succeed();
        });
    }

    /** (Own batch: a helicopter dropping flares in a neighbouring test would lure the missile away.) */
    @GameTest(template = RANGE, timeoutTicks = 80, batch = "guidance")
    public static void guidedMissileFollowsTheAim(GameTestHelper h) {
        ServerPlayer gunner = player(h);
        Vec3 eye = h.absoluteVec(new Vec3(4.5, 2, 1.5));
        gunner.moveTo(eye.x, eye.y, eye.z, 0f, 0f);
        Vec3 from = h.absoluteVec(new Vec3(4.5, 3.6, 2.5));
        ShellEntity m = new ShellEntity(h.getLevel(), gunner, ShellEntity.Kind.ATGM, from, new Vec3(0, 0, 0.9));
        h.getLevel().addFreshEntity(m);
        // the gunner turns 40 degrees to the left (yaw -40 = towards +x)
        gunner.setYRot(-40f);
        gunner.setYHeadRot(-40f);
        h.runAfterDelay(4, () -> {
            Vec3 vel = m.getDeltaMovement();
            h.assertTrue(vel.x > 0.15 && vel.length() > 0.9, "missile turned towards the aim and sped up: " + vel);
            m.discard();
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ infantry anti-tank weapons

    /** A shooter holding the given launcher (loaded), driven through the real server weapon logic. */
    private static ServerPlayer gunner(GameTestHelper h, String gun, Vec3 rel, float yaw) {
        ServerPlayer p = player(h);
        Vec3 pos = h.absoluteVec(rel);
        p.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        p.setYHeadRot(yaw);
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, ModItems.GUNS.get(gun).get().createFull());
        return p;
    }

    private static void tick(ServerPlayer p) {
        de.modernarms.gun.GunServerHandler.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
    }

    private static void pull(ServerPlayer p, boolean down) {
        de.modernarms.gun.GunServerHandler.handleAction(p, de.modernarms.network.GunActionPayload.Action.TRIGGER, down);
    }

    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void rpgKnocksOutTanksAndReloads(GameTestHelper h) {
        backstop(h);
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 7.5), 90f);
        ServerPlayer p = gunner(h, "rpg7", new Vec3(4.5, 2, 1.5), 0f);
        p.getInventory().setItem(1, new ItemStack(ModItems.ROCKET_PG7.get(), 2));
        float hp = tank.getHealth();
        int[] t = {0};
        h.onEachTick(() -> {
            t[0]++;
            tick(p);
            if (t[0] == 12) pull(p, true);
            if (t[0] == 13) {
                pull(p, false);
                h.assertTrue(de.modernarms.gun.GunHelper.data(p.getMainHandItem()).ammo() == 0, "rocket away");
            }
            if (t[0] == 30) h.assertTrue(hp - tank.getHealth() >= 100f, "shaped charge goes through tank armour: " + (hp - tank.getHealth()));
            if (t[0] == 32) de.modernarms.gun.GunServerHandler.handleAction(p, de.modernarms.network.GunActionPayload.Action.RELOAD, true);
            if (t[0] == 32 + de.modernarms.gun.Guns.RPG7.reloadTicks() + 4) {
                h.assertTrue(de.modernarms.gun.GunHelper.data(p.getMainHandItem()).ammo() == 1, "new rocket in the tube");
                h.assertTrue(p.getInventory().countItem(ModItems.ROCKET_PG7.get()) == 1, "one rocket used");
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 260)
    public static void panzerfaustHitsHarderThanTheRpg(GameTestHelper h) {
        backstop(h);
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 7.5), 90f);
        ServerPlayer p = gunner(h, "pzf3", new Vec3(4.5, 2, 1.5), 0f);
        p.getInventory().setItem(1, new ItemStack(ModItems.ROCKET_PZF3.get(), 2));
        float hp = tank.getHealth();
        int[] t = {0};
        h.onEachTick(() -> {
            t[0]++;
            tick(p);
            if (t[0] == 12) pull(p, true);
            if (t[0] == 13) pull(p, false);
            if (t[0] == 30) h.assertTrue(hp - tank.getHealth() >= 120f, "the 110 mm warhead goes deeper than the PG-7V: " + (hp - tank.getHealth()));
            if (t[0] == 32) de.modernarms.gun.GunServerHandler.handleAction(p, de.modernarms.network.GunActionPayload.Action.RELOAD, true);
            if (t[0] == 32 + de.modernarms.gun.Guns.PZF3.reloadTicks() + 4) {
                h.assertTrue(de.modernarms.gun.GunHelper.data(p.getMainHandItem()).ammo() == 1, "a new warhead on the tube");
                h.assertTrue(p.getInventory().countItem(ModItems.ROCKET_PZF3.get()) == 1, "one warhead used");
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 100)
    public static void backblastHurtsWhoeverIsBehind(GameTestHelper h) {
        backstop(h);
        ServerPlayer p = gunner(h, "m72_law", new Vec3(4.5, 2, 5.5), 0f);
        Mob behind = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 2));
        float hp = behind.getHealth();
        int[] t = {0};
        h.onEachTick(() -> {
            t[0]++;
            tick(p);
            if (t[0] == 12) pull(p, true);
            if (t[0] == 13) {
                pull(p, false);
                h.assertTrue(behind.getHealth() < hp, "the zombie behind the tube caught the backblast");
                h.assertTrue(p.getMainHandItem().isEmpty(), "the empty M72 tube is thrown away");
            }
            if (t[0] == 30) {
                // a wall right behind the shooter throws the blast back
                h.setBlock(new BlockPos(4, 3, 4), Blocks.STONE);
                h.setBlock(new BlockPos(4, 2, 4), Blocks.STONE);
                p.getInventory().setItem(0, ModItems.GUNS.get("m72_law").get().createFull());
                p.setHealth(p.getMaxHealth());
            }
            if (t[0] == 60) pull(p, true); // (after the 40 tick cycle time)
            if (t[0] == 61) {
                pull(p, false);
                h.assertTrue(p.getHealth() < p.getMaxHealth(), "firing with a wall at your back hurts: hp " + p.getHealth()
                        + " hand " + p.getMainHandItem() + " eye " + p.getEyePosition() + " wall " + h.absolutePos(new BlockPos(4, 3, 4)));
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 120)
    public static void grenadeLauncherLobsHeRounds(GameTestHelper h) {
        backstop(h);
        ServerPlayer p = gunner(h, "m320", new Vec3(4.5, 2, 1.5), 0f);
        Mob zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 8));
        int[] t = {0};
        h.onEachTick(() -> {
            t[0]++;
            tick(p);
            if (t[0] == 12) pull(p, true);
            if (t[0] == 13) {
                pull(p, false);
                var shells = h.getLevel().getEntitiesOfClass(ShellEntity.class, p.getBoundingBox().inflate(4));
                h.assertTrue(shells.size() == 1 && shells.get(0).kind() == ShellEntity.Kind.HE_40MM, "40 mm grenade in the air");
            }
            if (t[0] == 60) {
                h.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "the grenade landed by the zombie");
                h.succeed();
            }
        });
    }

    /** The revolving M32 empties its six chambers as fast as the trigger goes, then feeds them back one by one. */
    @GameTest(template = RANGE, timeoutTicks = 260)
    public static void m32FiresSixAndReloadsRoundByRound(GameTestHelper h) {
        backstop(h);
        ServerPlayer p = gunner(h, "m32", new Vec3(4.5, 2, 1.5), 0f);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().setItem(1, new ItemStack(ModItems.GRENADE_40MM.get(), 16));
        h.assertTrue(de.modernarms.gun.Blueprint.forGun("m32") != null, "the M32 needs the launcher blueprint");
        int[] t = {0}, fired = {0}, loaded = {-1};
        h.onEachTick(() -> {
            t[0]++;
            tick(p);
            if (t[0] >= 10 && t[0] < 90 && t[0] % 2 == 0) pull(p, true);
            if (t[0] >= 10 && t[0] < 90 && t[0] % 2 == 1) pull(p, false);
            if (t[0] == 90) {
                int ammo = de.modernarms.gun.GunHelper.data(p.getMainHandItem()).ammo();
                h.assertTrue(ammo == 0, "six grenades out in four seconds, " + ammo + " left");
                h.assertTrue(p.getInventory().getItem(1).getCount() == 16, "nothing reloaded yet");
                de.modernarms.gun.GunServerHandler.handleAction(p, de.modernarms.network.GunActionPayload.Action.RELOAD, true);
            }
            if (t[0] == 110) {
                loaded[0] = de.modernarms.gun.GunHelper.data(p.getMainHandItem()).ammo();
                h.assertTrue(loaded[0] >= 1 && loaded[0] < 6, "the cylinder fills a grenade at a time: " + loaded[0]);
            }
            if (t[0] == 230) {
                int ammo = de.modernarms.gun.GunHelper.data(p.getMainHandItem()).ammo();
                h.assertTrue(ammo == 6 && p.getInventory().getItem(1).getCount() == 10, "full cylinder from the pouch: " + ammo);
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE)
    public static void slatAndReactiveArmourBlunTheRockets(GameTestHelper h) {
        ServerPlayer p = player(h);
        var level = h.getLevel();
        ShellEntity probe = new ShellEntity(level, null, ShellEntity.Kind.RPG, Vec3.ZERO, Vec3.ZERO);
        VehicleEntity ifv = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 6.5), 0f);
        float hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.RPG, null);
        float bare = hp - ifv.getHealth();
        use(ifv, p, new ItemStack(VehicleUpgrade.IFV_SLAT.item()));
        hp = ifv.getHealth();
        ifv.shellHit(probe, ShellEntity.Kind.RPG, null);
        h.assertTrue(hp - ifv.getHealth() < bare * 0.5f, "slat cage sets the RPG off early");
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 6.5), 0f);
        hp = tank.getHealth();
        tank.shellHit(probe, ShellEntity.Kind.LAW, null);
        float law = hp - tank.getHealth();
        use(tank, p, new ItemStack(VehicleUpgrade.TANK_ERA.item()));
        hp = tank.getHealth();
        tank.shellHit(probe, ShellEntity.Kind.LAW, null);
        h.assertTrue(hp - tank.getHealth() < law * 0.6f, "ERA against the LAW");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void artilleryFireControlSolvesItsOwnArc(GameTestHelper h) {
        for (double d = 45; d <= 225; d += 15) {
            for (double dy : new double[]{-12, 0, 8}) {
                if (de.modernarms.vehicle.Artillery.tooClose(d, dy)) continue;
                double e = de.modernarms.vehicle.Artillery.solve(d, dy);
                h.assertTrue(!Double.isNaN(e), "solution for " + d + " / " + dy);
                double r = de.modernarms.vehicle.Artillery.range(e, dy);
                h.assertTrue(Math.abs(r - d) < 0.3, "lands where aimed: " + d + " / " + dy + " -> " + r);
            }
        }
        double max = de.modernarms.vehicle.Artillery.maxRange(0);
        h.assertTrue(max > 220 && max < 280, "reach about 250 blocks: " + max);
        h.assertTrue(Double.isNaN(de.modernarms.vehicle.Artillery.solve(max + 20, 0)), "beyond reach");
        h.assertTrue(!de.modernarms.vehicle.Artillery.tooClose(50, 0) && de.modernarms.vehicle.Artillery.tooClose(50, 0, 9),
                "over the cab the shortest range is much longer");
        h.assertTrue(de.modernarms.vehicle.Artillery.tooClose(40, -12), "a target far below needs negative elevation");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 60, batch = "artillery_arc")
    public static void artilleryRocketFliesTheComputedArc(GameTestHelper h) {
        // a steep shot above the test's barrier roof; the rocket must follow the very steps the fire control computes with
        ServerPlayer p = player(h);
        Vec3 start = h.absoluteVec(new Vec3(4.5, 10, 6.5));
        double elev = 80;
        Vec3 dir = Vec3.directionFromRotation((float) -elev, 0f);
        var forced = GroundVehicleGameTests.forceChunks(h, start, 2);
        ShellEntity[] r = new ShellEntity[1];
        h.runAfterDelay(10, () -> {
            r[0] = new ShellEntity(h.getLevel(), p, ShellEntity.Kind.ARTY, start, dir.scale(de.modernarms.vehicle.Artillery.SPEED));
            h.getLevel().addFreshEntity(r[0]);
        });
        h.runAfterDelay(30, () -> {
            ShellEntity rocket = r[0];
            GroundVehicleGameTests.unforce(h, forced);
            int t = rocket.tickCount;
            double[] want = de.modernarms.vehicle.Artillery.position(elev, t);
            double horiz = Math.hypot(rocket.getX() - start.x, rocket.getZ() - start.z), up = rocket.getY() - start.y;
            rocket.discard();
            h.assertTrue(t > 10, "rocket ticked: " + t);
            h.assertTrue(Math.abs(horiz - want[0]) < 0.05 && Math.abs(up - want[1]) < 0.05,
                    "after " + t + " ticks at " + horiz + " / " + up + ", computed " + want[0] + " / " + want[1]);
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 200, batch = "artillery")
    public static void rocketPodRipplesAndReloads(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.ROCKET_TRUCK, new Vec3(4.5, 2, 5.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(v.weapons().equals(java.util.List.of(VehicleWeapon.ROCKETS)), "rocket truck weapons");
        use(v, p, new ItemStack(ModItems.ARTILLERY_ROCKET.get(), 12));
        use(v, p, new ItemStack(ModItems.ARTILLERY_ROCKET.get(), 2));
        h.assertTrue(v.getAmmo(VehicleWeapon.ROCKETS) == 14 && v.podRounds() == 12, "14 rockets aboard, 12 in the pod: "
                + v.getAmmo(VehicleWeapon.ROCKETS));
        p.startRiding(v, true);
        // (they would come down in the neighbouring tests)
        h.onEachTick(() -> h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(40)).forEach(ShellEntity::discard));
        v.setFiring(true);
        h.runAfterDelay(15, () -> {
            int left = v.getAmmo(VehicleWeapon.ROCKETS);
            h.assertTrue(left < 14 && left > 2, "rippling: " + left);
            h.assertTrue(v.podFired() == 14 - left, "tubes count down: " + v.podFired());
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.ROCKETS) == 2, "twelve rockets, then the pod is empty: " + v.getAmmo(VehicleWeapon.ROCKETS));
            h.assertTrue(v.podFired() == 0 && v.podRounds() == 2, "pod swung back for reloading");
            h.assertTrue(v.reloadTicks() > 150, "reloading the pod takes a while: " + v.reloadTicks());
            v.setFiring(true);
        });
        h.runAfterDelay(70, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.ROCKETS) == 2, "nothing fires while the pod reloads");
            // the loading crane halves the time
            v.setFiring(false);
            use(v, p, new ItemStack(VehicleUpgrade.TRUCK_CRANE.item()));
            h.assertTrue(v.podReloadTicks() == VehicleEntity.POD_RELOAD / 2, "crane");
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 100)
    public static void rocketLauncherAimsAtTheGround(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.ROCKET_TRUCK, new Vec3(4.5, 2, 3.5), 0f);
        ServerPlayer p = player(h);
        use(v, p, new ItemStack(ModItems.ARTILLERY_ROCKET.get(), 12));
        p.startRiding(v, true);
        // a target on the floor of the range, too close for the rockets
        Vec3 target = h.absoluteVec(new Vec3(4.5, 2, 11.5));
        Vec3 eye = p.getEyePosition();
        Vec3 d = target.subtract(eye);
        p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        h.runAfterDelay(4, () -> {
            h.assertTrue(v.aimPoint != null && v.aimPoint.distanceTo(target) < 0.6 && v.aimState == VehicleEntity.AimState.TOO_CLOSE,
                    "aim point found, too close: " + v.aimPoint + " " + v.aimState + " " + v.aimDistance);
            h.assertTrue(v.gunPitch <= -8.9f || v.gunPitch < -1f, "pod lifts over the cab: " + v.gunPitch);
            // a point off to the right: the turntable swings round to it
            Vec3 side = h.absoluteVec(new Vec3(8.5, 2, 4.5));
            Vec3 e2 = side.subtract(p.getEyePosition());
            p.setYRot((float) Math.toDegrees(Math.atan2(-e2.x, e2.z)));
            p.setXRot((float) -Math.toDegrees(Math.atan2(e2.y, Math.hypot(e2.x, e2.z))));
        });
        h.runAfterDelay(80, () -> {
            Vec3 ring = v.position();
            h.assertTrue(v.aimPoint != null, "new aim point");
            float want = (float) Math.toDegrees(Math.atan2(-(v.aimPoint.x - v.getX()), v.aimPoint.z - v.getZ()));
            h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(v.turretYaw - v.getYRot())) > 20f,
                    "turned away from the nose: " + v.turretYaw + " want ~" + want);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ emplacements

    @GameTest(template = RANGE)
    public static void mortarFireControlSolvesItsOwnArc(GameTestHelper h) {
        var m = de.modernarms.vehicle.Artillery.MORTAR;
        for (double d = 20; d <= 100; d += 5) {
            for (double dy : new double[]{-8, 0, 6}) {
                if (m.tooClose(d, dy, m.minElevation())) continue;
                double e = m.solve(d, dy);
                h.assertTrue(!Double.isNaN(e) && e >= 45 && e <= 85, "high-angle solution for " + d + " / " + dy + ": " + e);
                double r = m.range(e, dy);
                h.assertTrue(Math.abs(r - d) < 0.3, "lands where aimed: " + d + " / " + dy + " -> " + r);
            }
        }
        double max = m.maxRange(0), min = m.minRange(0);
        h.assertTrue(max > 100 && max < 120, "reach about 110 blocks: " + max);
        h.assertTrue(min > 10 && min < 20, "shortest about 15 blocks: " + min);
        h.assertTrue(Double.isNaN(m.solve(max + 5, 0)), "beyond reach");
        h.assertTrue(m.tooClose(8, 0, m.minElevation()), "under the shortest range");
        h.assertTrue(m.solve(30, 0) > m.solve(80, 0), "closer targets need a steeper tube");
        // the rocket truck keeps its low arc
        h.assertTrue(de.modernarms.vehicle.Artillery.of(VehicleWeapon.ROCKETS) == de.modernarms.vehicle.Artillery.ROCKET
                && de.modernarms.vehicle.Artillery.of(VehicleWeapon.MORTAR) == m, "profiles");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 60, batch = "mortar_arc")
    public static void mortarBombFliesTheComputedArc(GameTestHelper h) {
        ServerPlayer p = player(h);
        Vec3 start = h.absoluteVec(new Vec3(4.5, 10, 6.5));
        double elev = 84;
        Vec3 dir = Vec3.directionFromRotation((float) -elev, 0f);
        ShellEntity bomb = new ShellEntity(h.getLevel(), p, ShellEntity.Kind.MORTAR_81, start,
                dir.scale(de.modernarms.vehicle.Artillery.MORTAR_SPEED));
        h.getLevel().addFreshEntity(bomb);
        h.runAfterDelay(20, () -> {
            int t = bomb.tickCount;
            double[] want = de.modernarms.vehicle.Artillery.MORTAR.position(elev, t);
            double horiz = Math.hypot(bomb.getX() - start.x, bomb.getZ() - start.z), up = bomb.getY() - start.y;
            bomb.discard();
            h.assertTrue(t > 10, "bomb ticked: " + t);
            h.assertTrue(Math.abs(horiz - want[0]) < 0.05 && Math.abs(up - want[1]) < 0.05,
                    "after " + t + " ticks at " + horiz + " / " + up + ", computed " + want[0] + " / " + want[1]);
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 120)
    public static void heavyMgStaysPutAndSwingsWithTheGunner(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.HMG_TRIPOD, new Vec3(4.5, 2, 3.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(v.getFuel() == 0f && v.weapons().equals(java.util.List.of(VehicleWeapon.HMG)), "no fuel, one .50 cal");
        use(v, p, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C50BMG).get(), 40));
        h.assertTrue(v.getAmmo(VehicleWeapon.HMG) == 40, ".50 loaded");
        p.stopRiding();
        p.startRiding(v, true);
        p.setYRot(0f);
        p.setXRot(-60f);
        Vec3 placed = v.position();
        h.runAfterDelay(10, () -> {
            h.assertTrue(!v.engineRunning(), "no engine");
            h.assertTrue(v.gunPitch >= -30.01f, "elevation stops at 30 degrees: " + v.gunPitch);
            p.setXRot(0f);
            v.setFiring(true);
        });
        h.runAfterDelay(25, () -> {
            v.setFiring(false);
            int left = v.getAmmo(VehicleWeapon.HMG);
            h.assertTrue(left < 40 && left > 20, "fires bursts: " + left);
            // swing round: the gun follows the view and the gunner moves round behind it
            p.setYRot(90f);
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(v.turretYaw - 90f)) < 1f, "turned to the gunner's view: " + v.turretYaw);
            h.assertTrue(v.position().subtract(placed).horizontalDistance() < 0.01, "the tripod did not move");
            v.positionRider(p);
            Vec3 off = p.position().subtract(v.position());
            Vec3 aim = v.gunDirection();
            double along = off.x * aim.x + off.z * aim.z;
            h.assertTrue(along < -0.8, "gunner sits behind the gun: " + off + " aim " + aim);
            h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(p.yBodyRot - 90f)) < 2f, "body faces along the gun: " + p.yBodyRot);
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 200, batch = "mortar")
    public static void mortarLaysItselfAndFiresOneBombAPull(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.MORTAR, new Vec3(4.5, 2, 3.5), 0f);
        ServerPlayer p = player(h);
        h.runAfterDelay(3, () -> h.assertTrue(Math.abs(v.gunPitch + 45f) < 0.01f, "unmanned the tube rests at 45 degrees: " + v.gunPitch));
        h.runAfterDelay(4, () -> {
            use(v, p, new ItemStack(ModItems.MORTAR_SHELL.get(), 3));
            h.assertTrue(v.getAmmo(VehicleWeapon.MORTAR) == 3, "bombs loaded");
            p.stopRiding();
            p.startRiding(v, true);
            // a spot on the floor of the range: much too close for a mortar
            Vec3 target = h.absoluteVec(new Vec3(4.5, 2, 10.5));
            Vec3 d = target.subtract(p.getEyePosition());
            p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        });
        // (the bombs would come down in the neighbouring tests)
        java.util.List<ShellEntity> seen = new java.util.ArrayList<>();
        h.onEachTick(() -> h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(60)).forEach(sh -> {
            if (!seen.contains(sh)) seen.add(sh);
            sh.discard();
        }));
        h.runAfterDelay(40, () -> {
            h.assertTrue(v.aimState == VehicleEntity.AimState.TOO_CLOSE, "too close: " + v.aimState + " " + v.aimDistance);
            h.assertTrue(v.gunPitch < -84f, "tube stands as steep as it goes: " + v.gunPitch);
            v.setFiring(true);
        });
        h.runAfterDelay(44, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.MORTAR) == 2, "one bomb per pull: " + v.getAmmo(VehicleWeapon.MORTAR));
            h.assertTrue(seen.size() == 1 && seen.get(0).kind() == ShellEntity.Kind.MORTAR_81, "a mortar bomb left the tube");
            h.assertTrue(v.reloadTicks() > 40, "the next one takes a few seconds: " + v.reloadTicks());
            v.setFiring(true);
        });
        h.runAfterDelay(60, () -> h.assertTrue(v.getAmmo(VehicleWeapon.MORTAR) == 2, "nothing until the crew has reloaded"));
        h.runAfterDelay(110, () -> {
            v.setFiring(true);
        });
        h.runAfterDelay(114, () -> {
            h.assertTrue(v.getAmmo(VehicleWeapon.MORTAR) == 1, "second bomb: " + v.getAmmo(VehicleWeapon.MORTAR));
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void emplacementRecipesNeedTheirBlueprints(GameTestHelper h) {
        var level = h.getLevel();
        ItemStack I = new ItemStack(Items.IRON_INGOT), H = new ItemStack(ModItems.HEAVY_BARREL.get()),
                R = new ItemStack(ModItems.RECEIVER.get()), E = ItemStack.EMPTY,
                ZL = new ItemStack(ModItems.BLUEPRINTS.get(de.modernarms.gun.Blueprint.LMG).get()),
                ZR = new ItemStack(ModItems.BLUEPRINTS.get(de.modernarms.gun.Blueprint.LAUNCHER).get()),
                S = new ItemStack(Items.HEAVY_WEIGHTED_PRESSURE_PLATE);
        var builder = h.makeMockServerPlayerInLevel();
        builder.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        de.modernarms.gun.Blueprints.forget(builder);
        net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(builder);
        var hmgIn = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(R, H, H, I, E, I, I, E, I));
        var mIn = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(I, H, I, E, H, E, S, E, S));
        try {
        h.assertTrue(level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, hmgIn, level).isEmpty()
                && level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, mIn, level).isEmpty(),
                "neither without its blueprint");
        de.modernarms.gun.Blueprints.learn(builder, de.modernarms.gun.Blueprint.LMG);
        h.assertTrue(level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, mIn, level).isEmpty(),
                "the MG blueprint does not teach the mortar");
        de.modernarms.gun.Blueprints.learn(builder, de.modernarms.gun.Blueprint.LAUNCHER);
        var hr = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, hmgIn, level);
        h.assertTrue(hr.isPresent() && hr.get().value().assemble(hmgIn, level.registryAccess()).is(ModItems.VEHICLES.get(VehicleType.HMG_TRIPOD).get()),
                "heavy MG recipe");
        var mr = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, mIn, level);
        h.assertTrue(mr.isPresent() && mr.get().value().assemble(mIn, level.registryAccess()).is(ModItems.VEHICLES.get(VehicleType.MORTAR).get()),
                "mortar recipe");
        } finally {
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
        }
        h.assertTrue(ZL.getItem() != ZR.getItem(), "two blueprints");
        h.succeed();
    }

    // ------------------------------------------------------------------ attack helicopter

    @GameTest(template = RANGE)
    public static void helicopterFlightModel(GameTestHelper h) {
        var F = de.modernarms.vehicle.Flight.class;
        double max = VehicleType.HELICOPTER.maxSpeed, acc = VehicleType.HELICOPTER.accel;
        de.modernarms.vehicle.Flight.Input up = new de.modernarms.vehicle.Flight.Input(0, 0, true, false);
        // a rotor that is not up to speed cannot lift the aircraft off the ground
        Vec3 v = de.modernarms.vehicle.Flight.step(Vec3.ZERO, 0f, up, true, 0.5f, max, acc, true);
        h.assertTrue(v.y <= 0 && v.horizontalDistance() < 1e-6, "no lift-off at half rotor speed: " + v);
        // full rotor: climbs at the set rate, holds its height once the collective is let go
        for (int i = 0; i < 20; i++) v = de.modernarms.vehicle.Flight.step(v, 0f, up, true, 1f, max, acc, false);
        h.assertTrue(Math.abs(v.y - de.modernarms.vehicle.Flight.CLIMB) < 1e-6, "climb rate: " + v.y);
        for (int i = 0; i < 20; i++) v = de.modernarms.vehicle.Flight.step(v, 0f, de.modernarms.vehicle.Flight.Input.NONE, true, 1f, max, acc, false);
        h.assertTrue(Math.abs(v.y) < 1e-6, "hovers: " + v.y);
        // forwards: reaches a good speed along the heading, never more than the maximum
        de.modernarms.vehicle.Flight.Input fwd = new de.modernarms.vehicle.Flight.Input(1, 0, false, false);
        for (int i = 0; i < 300; i++) v = de.modernarms.vehicle.Flight.step(v, 90f, fwd, true, 1f, max, acc, false);
        Vec3 heading = VehicleEntity.forward(90f);
        h.assertTrue(v.dot(heading) > max * 0.6 && v.horizontalDistance() <= max + 1e-6, "cruise speed: " + v.dot(heading));
        // turning: the drift sideways dies away, the speed follows the new heading
        Vec3 turned = v;
        for (int i = 0; i < 30; i++) turned = de.modernarms.vehicle.Flight.step(turned, 0f, fwd, true, 1f, max, acc, false);
        h.assertTrue(turned.dot(VehicleEntity.forward(0f)) > turned.horizontalDistance() * 0.95, "speed carried round the turn");
        // engine out: autorotation limits the sink rate, the collective cushions the landing
        Vec3 fall = Vec3.ZERO;
        for (int i = 0; i < 40; i++) fall = de.modernarms.vehicle.Flight.step(fall, 0f, de.modernarms.vehicle.Flight.Input.NONE, false, 0.8f, max, acc, false);
        h.assertTrue(Math.abs(fall.y + de.modernarms.vehicle.Flight.AUTOROTATION) < 1e-6, "autorotation: " + fall.y);
        Vec3 flare = de.modernarms.vehicle.Flight.step(fall, 0f, up, false, 0.8f, max, acc, false);
        for (int i = 0; i < 10; i++) flare = de.modernarms.vehicle.Flight.step(flare, 0f, up, false, 0.8f, max, acc, false);
        h.assertTrue(flare.y >= -de.modernarms.vehicle.Flight.FLARE - 1e-6, "flare: " + flare.y);
        // a stopped rotor: it simply drops
        Vec3 drop = Vec3.ZERO;
        for (int i = 0; i < 20; i++) drop = de.modernarms.vehicle.Flight.step(drop, 0f, de.modernarms.vehicle.Flight.Input.NONE, false, 0f, max, acc, false);
        h.assertTrue(drop.y < -1.0, "falls like a stone: " + drop.y);
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 200, batch = "helicopter")
    public static void helicopterRotorSpinsUpAndCrewStaysAboard(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(v.isNoGravity(), "flies itself");
        p.startRiding(v, true);
        h.assertTrue(v.engineRunning(), "engine starts with a pilot and fuel");
        h.runAfterDelay(30, () -> h.assertTrue(v.rotor > 0.2f && v.rotor < de.modernarms.vehicle.Flight.LIFT_ROTOR,
                "spinning up: " + v.rotor));
        h.runAfterDelay(100, () -> {
            h.assertTrue(v.rotor >= de.modernarms.vehicle.Flight.LIFT_ROTOR, "rotor at flight speed: " + v.rotor);
            // hanging 2 blocks above the floor: sneaking does not get the pilot out
            v.setPos(v.getX(), h.absoluteVec(new Vec3(0, 4.1, 0)).y, v.getZ());
            p.setShiftKeyDown(true);
            p.stopRiding();
            h.assertTrue(p.getVehicle() == v, "cannot step out in mid-air");
            // back down on the floor
            v.setPos(v.getX(), h.absoluteVec(new Vec3(0, 2, 0)).y, v.getZ());
            p.stopRiding();
            p.setShiftKeyDown(false);
            h.assertTrue(p.getVehicle() == null, "landed: out");
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(!v.engineRunning() && v.rotor < 0.9f, "winds down without the pilot: " + v.rotor);
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 80, batch = "helicopter_guns")
    public static void helicopterGunsAndRockets(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 4.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(v.weapons().equals(java.util.List.of(VehicleWeapon.CHAIN_GUN, VehicleWeapon.HYDRA)), "chain gun and rockets");
        use(v, p, new ItemStack(ModItems.AUTOCANNON_30MM.get(), 40));
        use(v, p, new ItemStack(ModItems.ROCKET_70MM.get(), 6));
        h.assertTrue(v.getAmmo(VehicleWeapon.CHAIN_GUN) == 40 && v.getAmmo(VehicleWeapon.HYDRA) == 6, "loaded");
        p.startRiding(v, true);
        p.setYRot(0f);
        p.setXRot(10f);
        // the chin turret cannot swing round behind the aircraft
        p.setYRot(180f);
        h.runAfterDelay(40, () -> h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(v.turretYaw - v.getYRot()))
                <= VehicleType.HELICOPTER.traverseLimit + 0.01f, "turret stops at its limit: " + v.turretYaw));
        h.runAfterDelay(41, () -> {
            p.setYRot(0f);
            v.setFiring(true);
        });
        h.runAfterDelay(50, () -> {
            v.setFiring(false);
            int left = v.getAmmo(VehicleWeapon.CHAIN_GUN);
            h.assertTrue(left < 40 && left > 25, "chain gun fires about ten rounds a second: " + left);
            v.cycleWeapon(p);
            h.assertTrue(v.currentWeapon() == VehicleWeapon.HYDRA, "rockets selected");
        });
        java.util.List<Vec3> launches = new java.util.ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            for (ShellEntity sh : h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(3))) {
                if (sh.kind() == ShellEntity.Kind.ROCKET_70MM && seen.add(sh.getId())) launches.add(sh.position());
            }
        });
        h.runAfterDelay(60, () -> v.setFiring(true));
        h.runAfterDelay(66, () -> {
            v.setFiring(false);
            h.assertTrue(launches.size() >= 2, "two rockets: " + launches.size());
            Vec3 a = launches.get(0).subtract(v.position()), b = launches.get(1).subtract(v.position());
            h.assertTrue(a.x * b.x < 0 && Math.abs(Math.abs(a.x) - Math.abs(b.x)) < 0.3, "left pod, then right pod: " + a + " " + b);
            h.assertTrue(v.getAmmo(VehicleWeapon.HYDRA) < 6, "rockets used");
            // missile rails add the guided missiles
            use(v, p, new ItemStack(VehicleUpgrade.HELI_ATGM.item()));
            h.assertTrue(v.weapons().contains(VehicleWeapon.ATGM), "missiles on the rails");
            h.succeed();
        });
    }

    /**
     * AH-6: six aboard (two pilots, four on the benches), no gunner - the pilot has both weapons and switches between
     * them; miniguns and rockets leave their own stations either side, in turn. Flare dispensers fit.
     */
    @GameTest(template = RANGE, timeoutTicks = 80, batch = "little_bird")
    public static void littleBirdPilotFiresMinigunsAndRocketsFromBothSides(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.LITTLE_BIRD, new Vec3(4.5, 2, 4.5), 0f);
        ServerPlayer p = player(h);
        h.assertTrue(VehicleType.LITTLE_BIRD.seats.size() == 6 && VehicleType.LITTLE_BIRD.gunnerSeat < 0, "six seats, the pilot shoots");
        h.assertTrue(VehicleType.LITTLE_BIRD.sight == VehicleType.Sight.NONE, "the pilot keeps the cockpit view");
        h.assertTrue(v.weapons().equals(java.util.List.of(VehicleWeapon.MINIGUN, VehicleWeapon.HYDRA)), "miniguns and rockets");
        use(v, p, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C762X51).get(), 64));
        use(v, p, new ItemStack(ModItems.ROCKET_70MM.get(), 6));
        h.assertTrue(v.getAmmo(VehicleWeapon.MINIGUN) == 64 && v.getAmmo(VehicleWeapon.HYDRA) == 6, "loaded: " + v.getAmmo(VehicleWeapon.MINIGUN));
        use(v, p, new ItemStack(VehicleUpgrade.LITTLE_BIRD_FLARES.item()));
        h.assertTrue(v.hasFlares(), "flare dispensers fit");
        p.startRiding(v, true);
        p.setYRot(0f);
        p.setXRot(5f);
        h.runAfterDelay(5, () -> v.setFiring(true));
        h.runAfterDelay(15, () -> {
            v.setFiring(false);
            int left = v.getAmmo(VehicleWeapon.MINIGUN);
            h.assertTrue(left <= 64 - 8 && left >= 64 - 12, "twenty rounds a second: " + left);
            v.cycleWeapon(p);
            h.assertTrue(v.currentWeapon() == VehicleWeapon.HYDRA, "the pilot switches to the rockets");
        });
        java.util.List<Vec3> launches = new java.util.ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        h.onEachTick(() -> {
            for (ShellEntity sh : h.getLevel().getEntitiesOfClass(ShellEntity.class, v.fullBounds().inflate(4))) {
                if (sh.kind() == ShellEntity.Kind.ROCKET_70MM && seen.add(sh.getId())) launches.add(sh.position());
            }
        });
        h.runAfterDelay(20, () -> v.setFiring(true));
        h.runAfterDelay(26, () -> {
            v.setFiring(false);
            h.assertTrue(launches.size() >= 2, "two rockets: " + launches.size());
            Vec3 a = launches.get(0).subtract(v.position()), b = launches.get(1).subtract(v.position());
            h.assertTrue(a.x * b.x < 0 && Math.abs(a.x) > 1.5 && Math.abs(b.x) > 1.5, "outboard pods, left then right: " + a + " " + b);
            h.succeed();
        });
    }

    /**
     * V-22: troops leave over the rear ramp on the ground; the nacelles only swing forward with room under the rotors,
     * as an aeroplane it is much faster; forward nacelles touching the ground break the blades.
     */
    @GameTest(template = RANGE, timeoutTicks = 80, batch = "osprey")
    public static void ospreySwingsItsNacellesAndUnloadsOverTheRamp(GameTestHelper h) {
        backstop(h);
        var level = h.getLevel();
        var r = level.getRecipeManager().byKey(ModernArms.id("v22"));
        h.assertTrue(r.isPresent() && r.get().value().getResultItem(level.registryAccess()).is(ModItems.VEHICLES.get(VehicleType.OSPREY).get()), "recipe");
        VehicleType t = VehicleType.OSPREY;
        h.assertTrue(t.tiltrotor && t.aircraft && t.rearRamp && t.rearGun && t.seats.size() == 11, "tilt-rotor, eleven aboard");
        VehicleEntity v = spawn(h, t, new Vec3(4.5, 2, 12.5), 0f);
        v.setFuel(100f);
        ServerPlayer p = player(h);
        Mob[] crew = new Mob[4];
        // let it settle on its wheels first (with a player at the controls the server leaves the flying to his client)
        h.runAfterDelay(10, () -> {
            h.assertTrue(v.onGround(), "standing on its wheels");
            p.startRiding(v, true);
            for (int i = 0; i < crew.length; i++) {
                crew[i] = EntityType.VILLAGER.create(level);
                crew[i].moveTo(v.position());
                level.addFreshEntity(crew[i]);
                crew[i].startRiding(v, true);
            }
            h.assertTrue(v.getPassengers().size() == 5, "pilot, co-pilot, ramp gunner, two troops: " + v.getPassengers().size());
            // on the ground the ability key opens the ramp: the troops walk out behind, the crew stays
            v.ability(p, false);
            h.assertTrue(v.rampDown(), "the ramp is down");
            h.assertTrue(crew[0].isPassenger() && crew[1].isPassenger(), "the crew stays aboard");
            for (int i = 2; i < 4; i++) {
                h.assertTrue(!crew[i].isPassenger(), "troop " + i + " is out");
                double back = crew[i].getZ() - v.getZ();
                h.assertTrue(back < -t.length / 2, "out of the back: " + back);
            }
            h.assertTrue(!v.tiltForward(), "the ramp key does not swing the nacelles on the ground");
            // airborne, but too low: the nacelles stay up
            v.setOnGround(false);
            v.altitude = 3;
            v.ability(p, false);
            h.assertTrue(!v.tiltForward(), "too low for the swing");
            v.altitude = 20;
            v.ability(p, false);
            h.assertTrue(v.tiltForward(), "nacelles going forward");
            h.assertTrue(!v.planeMode(), "not at once");
            double heli = v.maxSpeed();
            v.nacelle = 1f;
            h.assertTrue(v.planeMode() && v.maxSpeed() > heli * 1.4, "as an aeroplane: " + v.maxSpeed() + " vs " + heli);
            float hp = v.getHealth();
            // still on its wheels: the blades hit the ground (the pilot gets out so the server moves it)
            p.stopRiding();
            h.runAfterDelay(35, () -> {
                h.assertTrue(v.getHealth() <= hp - t.maxHealth * 0.2f, "rotor strike: " + (hp - v.getHealth()));
                h.assertTrue(!v.tiltForward(), "nacelles back up");
                h.succeed();
            });
        });
    }

    /**
     * UH-60: the door gunner takes up the gun on the side he looks to (neither reaches across the nose), and the
     * troops leave through the side doors - on the ground beside the cabin, in the air only those who can jump.
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "transport_heli")
    public static void transportHelicopterDoorGunsAndTroops(GameTestHelper h) {
        backstop(h);
        var level = h.getLevel();
        var r = level.getRecipeManager().byKey(ModernArms.id("transport_helicopter"));
        VehicleType t = VehicleType.TRANSPORT_HELICOPTER;
        h.assertTrue(r.isPresent() && r.get().value().getResultItem(level.registryAccess()).is(ModItems.VEHICLES.get(t).get()), "recipe");
        h.assertTrue(t.aircraft && t.doorGuns && t.seats.size() == 11 && t.gunnerSeat == 1 && t.crewSeats == 3, "two pilots, a door gunner, eight troops");
        // nose to the west: the left door looks at the backstop
        VehicleEntity v = spawn(h, t, new Vec3(4.5, 2, 4.5), 90f);
        v.setFuel(100f);
        ServerPlayer pilot = player(h), gunner = player(h), stowaway = player(h);
        use(v, pilot, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C762X51).get(), 64));
        h.assertTrue(v.getAmmo(VehicleWeapon.DOOR_GUN) > 0, "7.62 for the door guns");
        int[] start = {0};
        Mob[] troops = new Mob[5];
        h.runAfterDelay(10, () -> {
            pilot.startRiding(v, true);
            gunner.startRiding(v, true);
            Mob copilot = EntityType.VILLAGER.create(level);
            copilot.moveTo(v.position());
            level.addFreshEntity(copilot);
            copilot.startRiding(v, true);
            for (int i = 0; i < 4; i++) {
                troops[i] = EntityType.VILLAGER.create(level);
                troops[i].moveTo(v.position());
                level.addFreshEntity(troops[i]);
                troops[i].startRiding(v, true);
            }
            h.assertTrue(v.gunner() == gunner && v.weaponOf(gunner) == VehicleWeapon.DOOR_GUN, "the gunner has the door guns");
            // looking out of the right door
            gunner.setYRot(90f + 90f);
            gunner.setXRot(20f);
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(v.doorSide() == 1, "right gun in use: " + net.minecraft.util.Mth.wrapDegrees(v.turretYaw - v.getYRot()));
            Vec3 m = v.muzzlePos(VehicleWeapon.DOOR_GUN).subtract(v.position());
            h.assertTrue(m.z < -1.0, "muzzle out of the right door (north): " + m);
            // straight ahead: neither gun reaches across the nose, the trigger does nothing
            gunner.setYRot(90f);
            start[0] = v.getAmmo(VehicleWeapon.DOOR_GUN);
            v.setFiring(gunner, true);
        });
        h.runAfterDelay(32, () -> {
            v.setFiring(gunner, false);
            float rel = net.minecraft.util.Mth.wrapDegrees(v.turretYaw - v.getYRot());
            h.assertTrue(Math.abs(rel) >= VehicleEntity.DOOR_MIN - 0.01f, "the gun stops short of the nose: " + rel);
            h.assertTrue(v.getAmmo(VehicleWeapon.DOOR_GUN) == start[0], "no shots across the nose");
            // over to the left door, down at the ground in front of the backstop
            gunner.setYRot(0f);
            gunner.setXRot(25f);
        });
        h.runAfterDelay(45, () -> {
            h.assertTrue(v.doorSide() == -1, "left gun in use");
            Vec3 m = v.muzzlePos(VehicleWeapon.DOOR_GUN).subtract(v.position());
            h.assertTrue(m.z > 1.0, "muzzle out of the left door (south): " + m);
            v.setFiring(gunner, true);
        });
        h.runAfterDelay(52, () -> {
            v.setFiring(gunner, false);
            h.assertTrue(v.getAmmo(VehicleWeapon.DOOR_GUN) < start[0], "the left gun fired: " + v.getAmmo(VehicleWeapon.DOOR_GUN));
            // on the ground: the four troops step out beside the cabin, pilots and gunner stay
            v.ability(pilot, false);
            for (int i = 0; i < 4; i++) {
                h.assertTrue(!troops[i].isPassenger(), "troop " + i + " out");
                double side = Math.abs(troops[i].getZ() - v.getZ());
                h.assertTrue(side > t.width / 2, "out of a side door: " + side);
            }
            h.assertTrue(gunner.isPassenger() && pilot.isPassenger(), "crew stays");
            // in the air: a soldier jumps, a player without a parachute stays aboard
            troops[4] = EntityType.VILLAGER.create(level);
            troops[4].moveTo(v.position());
            level.addFreshEntity(troops[4]);
            troops[4].startRiding(v, true);
            stowaway.startRiding(v, true);
            // high up (above the rope limit): parachutes
            v.setPos(v.getX(), v.getY() + VehicleEntity.ROPE_MAX + 16, v.getZ());
            v.setOnGround(false);
            h.assertTrue(!v.landed() && v.groundClearance() > VehicleEntity.ROPE_MAX, "airborne, high: " + v.groundClearance());
            String before = "clearance " + v.groundClearance() + " aboard " + v.getPassengers();
            v.ability(pilot, false);
            h.assertTrue(!troops[4].isPassenger() && stowaway.isPassenger(), "the troop jumped, the player without a chute did not: "
                    + before + " -> " + v.getPassengers());
            h.assertTrue(troops[4].getY() > v.getY() - 1, "jumped from the door, high up");
            stowaway.getInventory().add(new ItemStack(ModItems.PARACHUTE.get()));
            v.ability(pilot, false);
            h.assertTrue(!stowaway.isPassenger(), "with a parachute he jumps");
            h.succeed();
        });
    }

    /**
     * UH-60 hovering low: the troops slide down the ropes on both sides, one after the other on each rope, a player
     * without a parachute included, and land unhurt.
     */
    @GameTest(template = RANGE, timeoutTicks = 300, batch = "transport_heli")
    public static void transportHelicopterFastRope(GameTestHelper h) {
        var level = h.getLevel();
        VehicleEntity v = spawn(h, VehicleType.TRANSPORT_HELICOPTER, new Vec3(4.5, 2, 5.5), 90f);
        ServerPlayer pilot = player(h), rider = player(h);
        Mob[] aboard = new Mob[5];
        h.runAfterDelay(5, () -> {
            pilot.startRiding(v, true);
            for (int i = 0; i < aboard.length; i++) {
                aboard[i] = EntityType.VILLAGER.create(level);
                aboard[i].moveTo(v.position());
                level.addFreshEntity(aboard[i]);
                aboard[i].startRiding(v, true);
            }
            rider.startRiding(v, true);
            h.assertTrue(v.getPassengers().size() == 7, "pilot, gunner, co-pilot, three troops and a player");
            v.setPos(v.getX(), v.getY() + 10, v.getZ());
            v.setNoGravity(true);
            v.setOnGround(false);
            h.assertTrue(!v.landed() && v.groundClearance() < VehicleEntity.ROPE_MAX, "hovering low");
            v.ability(pilot, false);
            h.assertTrue(v.ropesOut(), "ropes out");
            // two go at once, one on each rope; the next waits for the rope to clear
            h.assertTrue(!aboard[2].isPassenger() && !aboard[3].isPassenger() && aboard[4].isPassenger(), "first pair on the ropes");
            h.assertTrue(rider.getVehicle() == v, "the player waits his turn");
            h.assertTrue(aboard[0].isPassenger() && aboard[1].isPassenger() && pilot.isPassenger(), "crew stays");
            double side = (aboard[2].getZ() - v.getZ()) * (aboard[3].getZ() - v.getZ());
            h.assertTrue(side < 0, "one rope on each side");
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(!aboard[4].isPassenger() && !rider.isPassenger(), "everyone out, the player too (no parachute needed)");
            h.assertTrue(!de.modernarms.gear.Parachute.isOpen(rider), "on the rope, not under a canopy");
        });
        h.runAfterDelay(26, () -> h.succeedWhen(() -> {
            for (int i = 2; i < 5; i++) {
                h.assertTrue(aboard[i].onGround(), "troop " + i + " down");
                h.assertTrue(aboard[i].getHealth() == aboard[i].getMaxHealth(), "landed unhurt: " + aboard[i].getHealth());
                h.assertTrue(!de.modernarms.vehicle.FastRope.onRope(aboard[i]), "let go of the rope");
            }
            h.assertTrue(rider.getHealth() == rider.getMaxHealth(), "the player unhurt");
        }));
    }

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void helicopterUpgradesAndFlares(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 6.5), 0f);
        ServerPlayer p = player(h);
        use(v, p, new ItemStack(VehicleUpgrade.HELI_FUEL.item()));
        h.assertTrue(v.fuelCapacity() == VehicleType.HELICOPTER.fuelCapacity + 120f, "sponson tanks: " + v.fuelCapacity());
        float hp = v.maxHealth();
        use(v, p, new ItemStack(VehicleUpgrade.HELI_ARMOR.item()));
        h.assertTrue(v.maxHealth() == hp + 60f && v.armorClass() >= 0.9f && v.maxSpeed() < VehicleType.HELICOPTER.maxSpeed, "cockpit armour");
        h.assertTrue(v.bulletFactor(0.85f) <= 0.03f && v.bulletFactor(0.5f) == 0f, "stops rifle rounds, barely feels the .50 cal");
        use(v, p, new ItemStack(VehicleUpgrade.HELI_FLARES.item()));
        h.assertTrue(v.hasFlares() && v.smokeCapacity() == VehicleEntity.FLARE_SALVOS, "flare dispensers");
        ItemStack flares = new ItemStack(ModItems.DECOY_FLARE.get(), 8);
        for (int i = 0; i < 8; i++) use(v, p, flares);
        h.assertTrue(v.smokeSalvos() == VehicleEntity.FLARE_SALVOS && flares.getCount() == 2, "six salvos loaded: " + v.smokeSalvos());
        p.stopRiding();
        p.startRiding(v, true);
        // a guided missile coming in: with the flares out it loses its lock
        ServerPlayer gunner = player(h);
        ShellEntity missile = new ShellEntity(h.getLevel(), gunner, ShellEntity.Kind.ATGM, h.absoluteVec(new Vec3(4.5, 4, 0.5)), new Vec3(0, 0, 0.5));
        v.launchSmoke(p);
        h.assertTrue(v.flaresActive() && v.smokeSalvos() == VehicleEntity.FLARE_SALVOS - 1, "flares out");
        h.getLevel().addFreshEntity(missile);
        h.runAfterDelay(4, () -> {
            h.assertTrue(missile.isRemoved() || missile.decoyed(), "missile decoyed");
            missile.discard();
            // removing the dispensers (after the sponson tanks, the newer kit) hands the remaining flares back
            p.stopRiding();
            p.getInventory().clearContent();
            p.setShiftKeyDown(true);
            use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
            h.assertTrue(!v.has(VehicleUpgrade.HELI_FUEL) && v.hasFlares(), "tanks off first");
            use(v, p, new ItemStack(ModItems.TOOLKIT.get()));
            p.setShiftKeyDown(false);
            h.assertTrue(!v.hasFlares() && p.getInventory().countItem(ModItems.DECOY_FLARE.get()) == VehicleEntity.FLARE_SALVOS - 1,
                    "flares back: " + p.getInventory().countItem(ModItems.DECOY_FLARE.get()));
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ crew stations

    /** Pilot and gunner: the gunner aims the chin turret and fires the cannon, the pilot keeps the rockets. */
    @GameTest(template = RANGE, timeoutTicks = 80)
    public static void gunnerWorksTheTurretPilotTheRockets(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 4.5), 0f);
        ServerPlayer pilot = player(h), gunner = player(h);
        use(v, pilot, new ItemStack(ModItems.AUTOCANNON_30MM.get(), 40));
        use(v, pilot, new ItemStack(ModItems.ROCKET_70MM.get(), 6));
        pilot.startRiding(v, true);
        h.assertTrue(!v.crewed() && v.weaponOf(pilot) == VehicleWeapon.CHAIN_GUN, "alone the pilot has everything");
        gunner.startRiding(v, true);
        h.assertTrue(v.crewed() && v.gunner() == gunner, "gunner aboard");
        h.assertTrue(v.weaponOf(gunner) == VehicleWeapon.CHAIN_GUN && v.weaponOf(pilot) == VehicleWeapon.HYDRA, "stations split");
        v.cycleWeapon(gunner);
        h.assertTrue(v.currentWeapon() == VehicleWeapon.CHAIN_GUN, "the gunner has nothing else to switch to");
        pilot.setYRot(0f);
        pilot.setXRot(0f);
        gunner.setYRot(60f);
        gunner.setXRot(10f);
        h.runAfterDelay(30, () -> {
            float rel = net.minecraft.util.Mth.wrapDegrees(v.turretYaw - v.getYRot());
            h.assertTrue(Math.abs(rel - 60f) < 2f, "turret follows the gunner, not the pilot: " + rel);
            gunner.setYRot(0f);
            v.setFiring(gunner, true);
        });
        h.runAfterDelay(40, () -> {
            v.setFiring(gunner, false);
            h.assertTrue(v.getAmmo(VehicleWeapon.CHAIN_GUN) < 40 && v.getAmmo(VehicleWeapon.HYDRA) == 6,
                    "gunner's trigger fires the cannon only");
            v.setFiring(pilot, true);
        });
        h.runAfterDelay(46, () -> {
            v.setFiring(pilot, false);
            h.assertTrue(v.getAmmo(VehicleWeapon.HYDRA) < 6, "pilot's trigger fires rockets: " + v.getAmmo(VehicleWeapon.HYDRA));
            gunner.stopRiding();
            h.assertTrue(!v.crewed() && v.weaponOf(pilot) == VehicleWeapon.CHAIN_GUN,
                    "pilot alone again");
            h.succeed();
        });
    }

    /** In the tank the commander drives and the gunner has the cannon and the coax. */
    @GameTest(template = RANGE)
    public static void tankGunnerHasTheGuns(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.TANK, new Vec3(4.5, 1, 5.5), 0f);
        ServerPlayer driver = player(h), gunner = player(h), rider = player(h);
        driver.startRiding(v, true);
        gunner.startRiding(v, true);
        rider.startRiding(v, true);
        h.assertTrue(v.weaponOf(driver) == null && v.weaponOf(gunner) == VehicleWeapon.CANNON_AP && v.weaponOf(rider) == null,
                "driver drives, gunner shoots, rider rides");
        v.setFiring(driver, true);
        v.cycleWeapon(driver);
        h.assertTrue(v.currentWeapon() == VehicleWeapon.CANNON_AP, "the driver cannot switch the gunner's weapon");
        v.cycleWeapon(gunner);
        h.assertTrue(v.currentWeapon() == VehicleWeapon.CANNON_HE, "the gunner can");
        h.assertTrue(v.enclosed(gunner) && !v.enclosed(rider), "gunner under armour, rider on the deck");
        h.succeed();
    }

    // ------------------------------------------------------------------ abilities

    /** The jeep hitches up an empty mortar behind it, pulls it along, nobody can sit on it meanwhile, and lets go. */
    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void jeepTowsTheMortar(GameTestHelper h) {
        VehicleEntity jeep = jeep(h, new Vec3(4.5, 2, 7.5), 0f);
        VehicleEntity mortar = spawn(h, VehicleType.MORTAR, new Vec3(4.5, 2, 4.0), 0f);
        ServerPlayer driver = player(h), other = player(h);
        driver.startRiding(jeep, true);
        jeep.ability(driver, false);
        h.assertTrue(mortar.tower() == jeep && jeep.towed() == mortar, "hitched up");
        h.runAfterDelay(3, () -> {
            double bar = mortar.position().subtract(jeep.towHook()).horizontalDistance();
            h.assertTrue(Math.abs(bar - (VehicleType.MORTAR.length / 2 + VehicleEntity.TOW_BAR)) < 0.15, "on the tow bar: " + bar);
            use(mortar, other, ItemStack.EMPTY);
            h.assertTrue(!other.isPassenger(), "nobody gets on a towed mortar");
            Vec3 p = jeep.position();
            jeep.setPos(p.x + 1.0, p.y, p.z + 1.5); // the driver's client moves the jeep
        });
        h.runAfterDelay(15, () -> {
            h.assertTrue(jeep.isTowing() && jeep.maxSpeed() < VehicleType.JEEP.maxSpeed * 0.75, "towing slows the jeep");
            double bar = mortar.position().subtract(jeep.towHook()).horizontalDistance();
            h.assertTrue(Math.abs(bar - (VehicleType.MORTAR.length / 2 + VehicleEntity.TOW_BAR)) < 0.15, "followed: " + bar);
            h.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(mortar.getYRot() - 33.7f)) < 6f
                    || Math.abs(mortar.getYRot()) < 40f, "turned towards the hook: " + mortar.getYRot());
            jeep.ability(driver, false);
            h.assertTrue(mortar.tower() == null, "unhitched");
            use(mortar, other, ItemStack.EMPTY);
            h.assertTrue(other.getVehicle() == mortar, "free to man again");
            h.succeed();
        });
    }

    /** The tank gunner's thermal sight: night vision, a mob in the sight line lights up; it goes with the seat. */
    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void tankThermalSightLightsUpMobs(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.TANK, new Vec3(4.5, 2, 3.5), 0f);
        Mob pig = EntityType.PIG.create(h.getLevel());
        Vec3 pp = h.absoluteVec(new Vec3(4.5, 2, 10.5));
        pig.moveTo(pp.x, pp.y, pp.z);
        pig.setNoAi(true);
        h.getLevel().addFreshEntity(pig);
        ServerPlayer driver = player(h), gunner = player(h);
        driver.startRiding(v, true);
        gunner.startRiding(v, true);
        v.ability(driver, false);
        h.assertTrue(!v.thermalOn(), "the commander has no thermal sight");
        v.ability(gunner, true);
        h.assertTrue(v.thermalOn(), "gunner switches it on");
        h.runAfterDelay(2, () -> gunner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, pig.position().add(0, 0.45, 0)));
        h.runAfterDelay(25, () -> {
            h.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "the pig glows in the sight");
            h.assertTrue(gunner.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION), "night vision through the sight");
            h.assertTrue(!driver.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION), "only for the gunner");
            gunner.stopRiding();
            h.assertTrue(!gunner.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION), "gone with the seat");
            h.succeed();
        });
    }

    /** IFV: the squad in the back gets out over the ramp, driver and gunner stay. */
    @GameTest(template = RANGE)
    public static void ifvDismountsTheSquad(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.IFV, new Vec3(4.5, 2, 8.0), 0f);
        ServerPlayer driver = player(h), gunner = player(h), a = player(h), b = player(h);
        for (ServerPlayer p : new ServerPlayer[]{driver, gunner, a, b}) p.startRiding(v, true);
        h.assertTrue(v.getPassengers().size() == 4, "all aboard");
        v.ability(driver, false);
        h.assertTrue(driver.getVehicle() == v && gunner.getVehicle() == v, "crew stays");
        h.assertTrue(!a.isPassenger() && !b.isPassenger(), "squad out");
        for (ServerPlayer p : new ServerPlayer[]{a, b})
            h.assertTrue(p.getZ() < v.getZ() - VehicleType.IFV.length / 2, "behind the vehicle: " + (p.getZ() - v.getZ()));
        h.succeed();
    }

    /** Helicopter gunner: the ability key marks what the sight is on. */
    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void heliGunnerMarksTargets(GameTestHelper h) {
        VehicleEntity v = spawn(h, VehicleType.HELICOPTER, new Vec3(4.5, 2, 3.5), 0f);
        Mob pig = EntityType.PIG.create(h.getLevel());
        Vec3 pp = h.absoluteVec(new Vec3(4.5, 2, 9.5));
        pig.moveTo(pp.x, pp.y, pp.z);
        pig.setNoAi(true);
        h.getLevel().addFreshEntity(pig);
        ServerPlayer pilot = player(h), gunner = player(h);
        pilot.startRiding(v, true);
        gunner.startRiding(v, true);
        h.runAfterDelay(2, () -> {
            gunner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, pig.position().add(0, 0.45, 0));
            v.ability(gunner, true);
            h.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "pig marked");
            h.assertTrue(gunner.getPersistentData().contains(de.modernarms.gear.GearEvents.MARK_TAG), "point remembered");
            h.succeed();
        });
    }

    /** The .50 cal pins down what it narrowly misses. */
    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void hmgSuppressesWhatItMisses(GameTestHelper h) {
        backstop(h);
        VehicleEntity v = spawn(h, VehicleType.HMG_TRIPOD, new Vec3(3.5, 2, 1.5), 0f);
        Mob pig = EntityType.PIG.create(h.getLevel());
        Vec3 pp = h.absoluteVec(new Vec3(5.2, 2, 9.5));
        pig.moveTo(pp.x, pp.y, pp.z);
        pig.setNoAi(true);
        h.getLevel().addFreshEntity(pig);
        ServerPlayer gunner = player(h);
        use(v, gunner, new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C50BMG).get(), 20));
        use(v, gunner, ItemStack.EMPTY);
        gunner.setYRot(0f);
        gunner.setXRot(0f);
        h.runAfterDelay(5, () -> v.setFiring(gunner, true));
        h.runAfterDelay(15, () -> v.setFiring(gunner, false));
        h.runAfterDelay(30, () -> {
            h.assertTrue(pig.getHealth() == pig.getMaxHealth(), "missed the pig: " + pig.getHealth());
            h.assertTrue(BulletEntity.suppressed(pig), "but it keeps its head down: ammo " + v.getAmmo(VehicleWeapon.HMG) + " pig=" + pig.position().subtract(v.muzzlePos()) + " fx=" + pig.getActiveEffects());
            h.assertTrue(!BulletEntity.suppressed(gunner), "not the gunner");
            h.succeed();
        });
    }

    /** Smoke and illumination bombs: loaded and switched like the HE bomb; a screen of smoke, a flare that lights the ground. */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "illumination")
    public static void mortarSmokeAndIlluminationRounds(GameTestHelper h) {
        VehicleEntity m = spawn(h, VehicleType.MORTAR, new Vec3(1.5, 1, 1.5), 0f);
        ServerPlayer p = player(h);
        use(m, p, new ItemStack(ModItems.MORTAR_SMOKE.get(), 3));
        use(m, p, new ItemStack(ModItems.MORTAR_FLARE.get(), 2));
        h.assertTrue(m.getAmmo(VehicleWeapon.MORTAR_SMOKE) == 3 && m.getAmmo(VehicleWeapon.MORTAR_FLARE) == 2, "both loaded");
        use(m, p, ItemStack.EMPTY);
        m.cycleWeapon(p);
        h.assertTrue(m.currentWeapon() == VehicleWeapon.MORTAR_SMOKE && m.currentWeapon().artillery(), "smoke next, same fire control");
        var level = h.getLevel();
        Vec3 c = h.absoluteVec(new Vec3(4.5, 4, 8.5));
        level.addFreshEntity(new ShellEntity(level, p, ShellEntity.Kind.MORTAR_SMOKE, c, new Vec3(0, -1.5, 0)));
        Vec3 f = h.absoluteVec(new Vec3(4.5, 5.5, 4.5));
        level.addFreshEntity(new ShellEntity(level, p, ShellEntity.Kind.MORTAR_FLARE, f, new Vec3(0.2, -1.0, 0)));
        h.runAfterDelay(20, () -> {
            var box = new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(16);
            int clouds = level.getEntitiesOfClass(de.modernarms.vehicle.SmokeScreenEntity.class, box).size();
            h.assertTrue(clouds >= 5, "a broad smoke screen: " + clouds);
            var flares = level.getEntitiesOfClass(de.modernarms.vehicle.IllumFlareEntity.class, box);
            h.assertTrue(flares.size() == 1, "the flare is out: " + flares.size());
            var fl = flares.get(0);
            h.assertTrue(fl.getDeltaMovement().y > -0.1, "under its parachute");
            h.assertTrue(!fl.lights().isEmpty(), "lights the ground");
            for (BlockPos lp : fl.lights()) h.assertTrue(level.getBlockState(lp).is(Blocks.LIGHT), "light at " + lp);
            java.util.List<BlockPos> lit = new java.util.ArrayList<>(fl.lights());
            fl.discard();
            for (BlockPos lp : lit) h.assertTrue(!level.getBlockState(lp).is(Blocks.LIGHT), "cleaned up " + lp);
            h.succeed();
        });
    }
}
