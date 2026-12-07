package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.logistics.AmmoCrateBlockEntity;
import de.modernarms.logistics.AmmoCrateItem;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Logistics: ammunition crates, the supply truck. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class LogisticsGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(rel);
        p.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        return p;
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (p.getInventory().getItem(i).is(item)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    /**
     * A player takes two magazines' worth for the gun they carry and a grenade, again while short, then no more;
     * gunpowder tops the crate up; soldiers next to it take grenades and rockets; broken, it keeps its stock.
     */
    @GameTest(template = RANGE, timeoutTicks = 100)
    public static void ammoCrateResuppliesPlayersAndSoldiers(GameTestHelper h) {
        BlockPos rel = new BlockPos(4, 2, 4);
        h.setBlock(rel, ModBlocks.AMMO_CRATE.get());
        BlockPos pos = h.absolutePos(rel);
        var crate = (AmmoCrateBlockEntity) h.getLevel().getBlockEntity(pos);
        h.assertTrue(crate != null && crate.supplies() == AmmoCrateBlockEntity.MAX, "a new crate is full");
        ServerPlayer p = player(h, new Vec3(4.5, 2, 2.5));
        ItemStack gun = ModItems.GUNS.get("m4a1").get().getDefaultInstance();
        p.getInventory().setItem(0, gun);
        var st = de.modernarms.gun.GunHelper.stats(gun);
        int mag = de.modernarms.gun.GunHelper.capacity(st, de.modernarms.gun.GunHelper.data(gun));
        var ammo = ModItems.ammo(st.caliber(), de.modernarms.gun.GunHelper.data(gun).ammoKind());
        crate.resupply(p);
        h.assertValueEqual(count(p, ammo), 2 * mag, "two magazines' worth");
        h.assertValueEqual(count(p, ModItems.FRAG_GRENADE.get()), 1, "and a grenade");
        h.assertValueEqual(crate.supplies(), AmmoCrateBlockEntity.MAX - 2, "two points taken");
        crate.resupply(p);
        h.assertValueEqual(count(p, ammo), 4 * mag, "still short: two more");
        crate.resupply(p);
        h.assertValueEqual(count(p, ammo), 4 * mag, "enough now: nothing more");
        h.assertValueEqual(crate.supplies(), AmmoCrateBlockEntity.MAX - 3, "three points in all");
        // gunpowder tops it up
        ItemStack powder = new ItemStack(Items.GUNPOWDER, 4);
        p.setItemInHand(InteractionHand.MAIN_HAND, powder);
        crate.refill(p, powder);
        h.assertValueEqual(crate.supplies(), AmmoCrateBlockEntity.MAX - 1, "gunpowder refills");
        h.assertValueEqual(powder.getCount(), 3, "one gunpowder used");
        // a soldier out of grenades and rockets steps up to it
        SoldierEntity s = SoldierEntity.recruit(p, SoldierRole.ANTI_TANK, h.absoluteVec(new Vec3(6.5, 2, 4.5)));
        s.setNoAi(true);
        s.setGrenades(0);
        s.setRockets(0);
        h.runAfterDelay(AmmoCrateBlockEntity.SOLDIER_INTERVAL + 2, () -> {
            h.assertTrue(s.grenades() == 1 && s.rockets() == SoldierEntity.MAX_ROCKETS,
                    "soldier restocked: " + s.grenades() + " grenades, " + s.rockets() + " rockets");
            h.assertValueEqual(crate.supplies(), AmmoCrateBlockEntity.MAX - 3, "two more points");
            // broken by hand it keeps what is left
            boolean broke = p.gameMode.destroyBlock(pos);
            h.assertTrue(broke, "broken: " + h.getLevel().getBlockState(pos));
            var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2),
                    e -> e.getItem().is(ModItems.AMMO_CRATE.get()));
            h.assertTrue(drops.size() == 1, "the crate drops: " + drops.size());
            h.assertValueEqual(AmmoCrateItem.supplies(drops.get(0).getItem()), AmmoCrateBlockEntity.MAX - 3, "with its stock");
            drops.forEach(ItemEntity::discard);
            s.discard();
            p.discard();
            h.succeed();
        });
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
     * The supply truck opens only standing still; open, it hands out to a player, a soldier and a tank next to it -
     * rounds, a grenade, rockets, a quarter of each short weapon's load and of the tank's diesel - and its stock goes
     * down; gunpowder and an ammunition crate refill it; driving off closes the load.
     */
    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void supplyTruckResuppliesWhatStandsAroundIt(GameTestHelper h) {
        VehicleEntity truck = vehicle(h, VehicleType.SUPPLY_TRUCK, new Vec3(4.5, 2, 4.5));
        h.assertValueEqual(truck.supplies(), VehicleEntity.SUPPLY_MAX, "a new truck is full");
        ServerPlayer p = player(h, new Vec3(7.5, 2, 2.5));
        ItemStack gun = ModItems.GUNS.get("m4a1").get().getDefaultInstance();
        p.getInventory().setItem(0, gun);
        var st = de.modernarms.gun.GunHelper.stats(gun);
        int mag = de.modernarms.gun.GunHelper.capacity(st, de.modernarms.gun.GunHelper.data(gun));
        var ammo = ModItems.ammo(st.caliber(), de.modernarms.gun.GunHelper.data(gun).ammoKind());
        SoldierEntity s = SoldierEntity.recruit(p, SoldierRole.ANTI_TANK, h.absoluteVec(new Vec3(1.5, 2, 4.5)));
        s.setNoAi(true);
        s.setGrenades(0);
        s.setRockets(0);
        VehicleEntity tank = vehicle(h, VehicleType.TANK, new Vec3(9.5, 2, 9.5));
        VehicleWeapon main = tank.weapons().get(0);
        tank.setAmmo(main, 0);
        tank.setFuel(0f);
        // moving, it will not open
        truck.measuredSpeed = 0.3;
        truck.ability(p, false);
        h.assertFalse(truck.supplyOpen(), "opens only standing still");
        truck.measuredSpeed = 0;
        truck.ability(p, false);
        h.assertTrue(truck.supplyOpen(), "open");
        h.runAfterDelay(VehicleEntity.SUPPLY_INTERVAL * 2 + 2, () -> {
            // two hand-outs: two magazines' worth each while still short of three
            h.assertValueEqual(count(p, ammo), 4 * mag, "player: twice two magazines' worth");
            h.assertValueEqual(count(p, ModItems.FRAG_GRENADE.get()), 1, "and a grenade");
            h.assertTrue(s.grenades() == 1 && s.rockets() == SoldierEntity.MAX_ROCKETS,
                    "soldier restocked: " + s.grenades() + " grenades, " + s.rockets() + " rockets");
            h.assertTrue(tank.getAmmo(main) > 0 && tank.getAmmo(main) <= main.capacity, "tank re-armed: " + tank.getAmmo(main));
            h.assertTrue(tank.getFuel() > 0f, "tank refuelled: " + tank.getFuel());
            int left = truck.supplies();
            h.assertTrue(left < VehicleEntity.SUPPLY_MAX - 5, "stock went down: " + left);
            // gunpowder and a crate refill it
            truck.setSupplies(10);
            ItemStack powder = new ItemStack(Items.GUNPOWDER, 3);
            p.setItemInHand(InteractionHand.MAIN_HAND, powder);
            truck.interact(p, InteractionHand.MAIN_HAND);
            h.assertValueEqual(truck.supplies(), 10 + VehicleEntity.SUPPLY_POWDER, "gunpowder refills");
            h.assertValueEqual(powder.getCount(), 2, "one gunpowder used");
            ItemStack crate = new ItemStack(ModItems.AMMO_CRATE.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, crate);
            truck.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(truck.supplies() > 10 + VehicleEntity.SUPPLY_POWDER && crate.isEmpty(),
                    "a whole crate goes in: " + truck.supplies());
            // driving off closes it
            truck.setPos(truck.getX() + 0.3, truck.getY(), truck.getZ());
            h.runAfterDelay(2, () -> {
                h.assertFalse(truck.supplyOpen(), "closed when it drives off");
                s.discard();
                tank.discard();
                truck.discard();
                p.discard();
                h.succeed();
            });
        });
    }
}
