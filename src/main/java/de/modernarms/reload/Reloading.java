package de.modernarms.reload;

import de.modernarms.gun.Caliber;
import de.modernarms.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Brass: every shot throws its empty case out of the ejection port, where it can be picked up again. At the
 * reloading press a case takes a fresh primer and powder charge and a new bullet - the copper of a factory round
 * is saved, only gunpowder and iron are needed.
 */
public final class Reloading {
    private Reloading() {}

    /**
     * One batch at the press: as many rounds as the factory recipe yields, for its gunpowder and iron nuggets
     * (the copper is in the cases already).
     */
    public record Batch(int rounds, int gunpowder, int nuggets) {}

    public static Batch batch(Caliber c) {
        return switch (c) {
            case C9X19 -> new Batch(24, 1, 1);
            case C45ACP -> new Batch(20, 1, 2);
            case C357 -> new Batch(16, 1, 2);
            case C50AE -> new Batch(12, 1, 2);
            case C57X28, C46X30 -> new Batch(30, 1, 1);
            case C556, C545X39 -> new Batch(24, 2, 1);
            case C762X39 -> new Batch(20, 2, 2);
            case C762X54R -> new Batch(16, 2, 2);
            case C762X51 -> new Batch(16, 2, 3);
            case C338LM -> new Batch(10, 3, 3);
            case G12 -> new Batch(12, 1, 3);
            case C50BMG -> new Batch(8, 3, 6);
            default -> null;
        };
    }

    /** The empty case of a caliber, or null (rockets and grenades leave none). */
    public static Item casing(Caliber c) {
        var item = ModItems.CASINGS.get(c);
        return item == null ? null : item.get();
    }

    public static Caliber caliberOf(ItemStack stack) {
        for (var e : ModItems.CASINGS.entrySet()) if (stack.is(e.getValue().get())) return e.getKey();
        return null;
    }

    /** The heap of brass each shooter is building at his feet: new cases join it instead of lying about one by one. */
    private static final Map<Entity, ItemEntity> PILES = new WeakHashMap<>();

    /**
     * An empty case flies out of the gun and lands near the shooter. Not every case is found again (chance), and in
     * creative mode they are not left lying around at all.
     */
    public static void eject(ServerLevel level, Entity shooter, Caliber cal, Vec3 port, Vec3 velocity, float chance) {
        Item item = casing(cal);
        if (item == null || level.random.nextFloat() >= chance) return;
        if (shooter instanceof Player p && p.getAbilities().instabuild) return;
        ItemEntity pile = PILES.get(shooter);
        if (pile != null && pile.isAlive() && pile.getItem().is(item) && pile.getItem().getCount() < pile.getItem().getMaxStackSize()
                && pile.distanceToSqr(shooter) < 3.5 * 3.5) {
            pile.getItem().grow(1);
            pile.setItem(pile.getItem().copy());   // sync the new count
            return;
        }
        ItemEntity e = new ItemEntity(level, port.x, port.y, port.z, new ItemStack(item));
        e.setDeltaMovement(velocity);
        e.setPickUpDelay(30);
        level.addFreshEntity(e);
        PILES.put(shooter, e);
    }
}
