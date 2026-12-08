package de.modernarms.logistics;

import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.gun.Caliber;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.EnumSet;
import java.util.Set;

/**
 * Handing out supplies from a stock of points (an ammunition crate, a supply truck). One point buys two magazines
 * for one gun, a frag grenade, a soldier's grenade or rockets, a share of a vehicle weapon's load (a quarter of an MG
 * belt, a twelfth of a rocket rack: {@link VehicleWeapon#loadPoints()}), a quarter of its fuel, or one smoke salvo.
 */
public final class Supplies {
    private Supplies() {}

    /** A gun is only topped up while its owner carries less than this many magazines of rounds for it. */
    public static final int TOP_UP_MAGS = 3, MAGS_PER_POINT = 2;
    /** A vehicle gets this share of a weapon's load, or of its tank, per point. */
    public static final float VEHICLE_SHARE = 0.25f;

    /** Where the points come from. */
    public interface Stock {
        int left();

        void take();
    }

    /** Rounds for each gun the player carries, and a grenade if they have none. Returns the points spent. */
    public static int player(Player p, Stock stock) {
        int given = 0;
        Inventory inv = p.getInventory();
        Set<Caliber> done = EnumSet.noneOf(Caliber.class);
        for (int i = 0; i < inv.getContainerSize() && stock.left() > 0; i++) {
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
            stock.take();
            given++;
        }
        if (stock.left() > 0 && count(inv, ModItems.FRAG_GRENADE.get()) == 0) {
            if (!inv.add(new ItemStack(ModItems.FRAG_GRENADE.get()))) p.drop(new ItemStack(ModItems.FRAG_GRENADE.get()), false);
            stock.take();
            given++;
        }
        return given;
    }

    /** A soldier takes a grenade, the anti-tank soldier its rockets. Returns the points spent. */
    public static int soldier(SoldierEntity s, Stock stock) {
        int given = 0;
        if (stock.left() > 0 && s.grenades() < 1) {
            s.setGrenades(1);
            stock.take();
            given++;
        }
        if (stock.left() > 0 && s.role() == SoldierRole.ANTI_TANK && s.rockets() < SoldierEntity.MAX_ROCKETS) {
            s.setRockets(SoldierEntity.MAX_ROCKETS);
            stock.take();
            given++;
        }
        return given;
    }

    /**
     * A vehicle is topped up: a share of each weapon's load that is short, a quarter of its tank, a smoke salvo -
     * each for a point, at most {@code maxPoints} at a time; a tank under half full is filled first. Returns the points spent.
     */
    public static int vehicle(VehicleEntity v, Stock stock, int maxPoints, boolean fuel) {
        int given = 0;
        // a nearly dry tank comes first: without diesel it cannot drive off to fight
        boolean thirsty = fuel && !v.type.handheld && v.getFuel() < v.fuelCapacity() * 0.5f;
        if (thirsty && stock.left() > 0 && maxPoints > 0) {
            v.setFuel(v.getFuel() + v.fuelCapacity() * VEHICLE_SHARE);
            stock.take();
            given++;
        }
        for (VehicleWeapon w : v.weapons()) {
            if (given >= maxPoints || stock.left() <= 0) break;
            if (w.recon() || w.capacity <= 0) continue;
            int have = v.getAmmo(w);
            if (have >= w.capacity) continue;
            v.setAmmo(w, Math.min(w.capacity, have + w.perPoint()));
            stock.take();
            given++;
        }
        if (fuel && !thirsty && given < maxPoints && stock.left() > 0 && v.getFuel() < v.fuelCapacity() - 1f && !v.type.handheld) {
            v.setFuel(v.getFuel() + v.fuelCapacity() * VEHICLE_SHARE);
            stock.take();
            given++;
        }
        if (given < maxPoints && stock.left() > 0 && (v.hasSmoke() || v.hasFlares()) && v.smokeSalvos() < v.smokeCapacity()) {
            v.addSmokeSalvo();
            stock.take();
            given++;
        }
        return given;
    }

    static int count(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }
}
