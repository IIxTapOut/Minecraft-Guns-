package de.modernarms.world;

import de.modernarms.gun.GunClass;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import de.modernarms.registry.ModItems;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** What hidden caches, wrecks and crash sites hold. */
public final class FieldLoot {
    private FieldLoot() {}

    /** A gun worth looking for (rifle, marksman/sniper, machine gun), full, with ammunition for it. */
    public static List<ItemStack> rareGun(RandomSource rnd) {
        List<GunStats> pool = new ArrayList<>();
        for (GunStats s : Guns.ALL.values())
            if (!s.disposable() && (s.gunClass() == GunClass.RIFLE || s.gunClass() == GunClass.SNIPER || s.gunClass() == GunClass.LMG)
                    && ModItems.GUNS.containsKey(s.id())) pool.add(s);
        List<ItemStack> out = new ArrayList<>();
        if (pool.isEmpty()) return out;
        GunStats s = pool.get(rnd.nextInt(pool.size()));
        out.add(ModItems.GUNS.get(s.id()).get().createFull());
        if (ModItems.AMMO.containsKey(s.caliber())) out.add(new ItemStack(ModItems.AMMO.get(s.caliber()).get(), 40 + rnd.nextInt(41)));
        return out;
    }

    /** A hidden weapons cache: a gun, an attachment, emeralds, often a blueprint and grenades. */
    public static List<ItemStack> cache(RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>(rareGun(rnd));
        var atts = new ArrayList<>(ModItems.ATTACHMENTS.values());
        if (!atts.isEmpty()) out.add(new ItemStack(atts.get(rnd.nextInt(atts.size())).get()));
        out.add(new ItemStack(Items.EMERALD, 6 + rnd.nextInt(9)));
        if (rnd.nextFloat() < 0.4f) {
            var all = de.modernarms.gun.Blueprint.values();
            out.add(new ItemStack(ModItems.BLUEPRINTS.get(all[rnd.nextInt(all.length)]).get()));
        }
        if (rnd.nextFloat() < 0.6f) out.add(new ItemStack(ModItems.FRAG_GRENADE.get(), 2 + rnd.nextInt(3)));
        return out;
    }

    /** A sunken wreck: like a cache, wetter - gold, diving gear now and then. */
    public static List<ItemStack> wreck(RandomSource rnd) {
        List<ItemStack> out = cache(rnd);
        out.add(new ItemStack(Items.GOLD_INGOT, 2 + rnd.nextInt(6)));
        if (rnd.nextFloat() < 0.3f) out.add(new ItemStack(ModItems.OXYGEN_TANK.get()));
        if (rnd.nextFloat() < 0.5f) out.add(new ItemStack(Items.NAUTILUS_SHELL));
        return out;
    }

    /** Fills a chest (or crate), spread over its slots. */
    public static void fill(Container c, List<ItemStack> loot, RandomSource rnd) {
        int n = c.getContainerSize();
        for (ItemStack st : loot) {
            for (int tries = 0; tries < 20; tries++) {
                int slot = rnd.nextInt(n);
                if (c.getItem(slot).isEmpty()) {
                    c.setItem(slot, st);
                    break;
                }
            }
        }
    }
}
