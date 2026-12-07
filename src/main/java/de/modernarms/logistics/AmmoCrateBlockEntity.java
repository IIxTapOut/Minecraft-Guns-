package de.modernarms.logistics;

import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.gun.Caliber;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.item.AmmoItem;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;
import java.util.Set;

/**
 * The stock of an {@link AmmoCrateBlock}, in supply points. A fresh crate is full. One point buys two magazines for
 * one gun, a frag grenade, or a soldier's grenade or rocket.
 */
public class AmmoCrateBlockEntity extends BlockEntity {
    public static final int MAX = 24;
    /** A gun is only topped up while its owner carries less than this many magazines of rounds for it. */
    public static final int TOP_UP_MAGS = 3, MAGS_PER_POINT = 2;
    /** Points per gunpowder; soldiers within this many blocks take what they lack, every this many ticks. */
    public static final int POWDER_POINTS = 2, SOLDIER_RANGE = 6, SOLDIER_INTERVAL = 40;

    private int supplies = MAX;

    public AmmoCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.AMMO_CRATE_BE.get(), pos, state);
    }

    public int supplies() {
        return supplies;
    }

    public void setSupplies(int n) {
        supplies = Math.max(0, Math.min(MAX, n));
        setChanged();
    }

    /** A player helps themselves: rounds for each gun they carry, and a grenade if they have none. */
    public void resupply(Player p) {
        Level level = getLevel();
        if (level == null) return;
        if (supplies <= 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.ammo_crate.empty"), true);
            return;
        }
        int given = 0;
        Inventory inv = p.getInventory();
        Set<Caliber> done = EnumSet.noneOf(Caliber.class);
        for (int i = 0; i < inv.getContainerSize() && supplies > 0; i++) {
            ItemStack gun = inv.getItem(i);
            GunStats st = GunHelper.stats(gun);
            if (st == null || !ModItems.AMMO.containsKey(st.caliber()) || !done.add(st.caliber())) continue;
            GunData d = GunHelper.data(gun);
            int mag = Math.max(1, GunHelper.capacity(st, d));
            var item = ModItems.ammo(st.caliber(), d.ammoKind());
            if (count(inv, item) >= mag * TOP_UP_MAGS) continue;
            int n = mag * MAGS_PER_POINT;
            while (n > 0) {
                ItemStack s = new ItemStack(item, Math.min(n, item.getDefaultMaxStackSize()));
                n -= s.getCount();
                if (!inv.add(s)) p.drop(s, false);
            }
            supplies--;
            given++;
        }
        if (supplies > 0 && count(inv, ModItems.FRAG_GRENADE.get()) == 0) {
            if (!inv.add(new ItemStack(ModItems.FRAG_GRENADE.get()))) p.drop(new ItemStack(ModItems.FRAG_GRENADE.get()), false);
            supplies--;
            given++;
        }
        setChanged();
        if (given == 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.ammo_crate.full", supplies), true);
            return;
        }
        level.playSound(null, worldPosition, SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 0.9f, 0.8f);
        p.displayClientMessage(Component.translatable("message.modernarms.ammo_crate.taken", supplies, MAX), true);
    }

    private static int count(Inventory inv, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    /** Gunpowder tops the crate up. */
    public void refill(Player p, ItemStack powder) {
        if (supplies >= MAX) {
            p.displayClientMessage(Component.translatable("message.modernarms.ammo_crate.stocked", supplies, MAX), true);
            return;
        }
        setSupplies(supplies + POWDER_POINTS);
        if (!p.getAbilities().instabuild) powder.shrink(1);
        if (getLevel() != null) getLevel().playSound(null, worldPosition, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.7f, 1.2f);
        p.displayClientMessage(Component.translatable("message.modernarms.ammo_crate.stocked", supplies, MAX), true);
    }

    /** Soldiers next to the crate take a grenade, the anti-tank soldier its rockets. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, AmmoCrateBlockEntity be) {
        if (be.supplies <= 0 || level.getGameTime() % SOLDIER_INTERVAL != Math.floorMod(pos.asLong(), SOLDIER_INTERVAL)) return;
        boolean any = false;
        for (SoldierEntity s : level.getEntitiesOfClass(SoldierEntity.class, new AABB(pos).inflate(SOLDIER_RANGE))) {
            if (be.supplies <= 0) break;
            if (s.grenades() < 1) {
                s.setGrenades(1);
                be.supplies--;
                any = true;
            }
            if (be.supplies > 0 && s.role() == SoldierRole.ANTI_TANK && s.rockets() < SoldierEntity.MAX_ROCKETS) {
                s.setRockets(SoldierEntity.MAX_ROCKETS);
                be.supplies--;
                any = true;
            }
        }
        if (any) {
            be.setChanged();
            level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 0.6f, 0.9f);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putInt("Supplies", supplies);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        if (tag.contains("Supplies")) supplies = Math.max(0, Math.min(MAX, tag.getInt("Supplies")));
    }
}
