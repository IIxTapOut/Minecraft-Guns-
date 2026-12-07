package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.logistics.AmmoCrateBlockEntity;
import de.modernarms.logistics.AmmoCrateItem;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModItems;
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
}
