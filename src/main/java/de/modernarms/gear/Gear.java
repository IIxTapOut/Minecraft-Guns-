package de.modernarms.gear;

import de.modernarms.registry.ModComponents;
import de.modernarms.registry.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a soldier carries besides guns: night vision (on its own or mounted on the ballistic helmet), magazine
 * pouches on the plate carrier, the ghillie suit and the backpack. Mounted gear is a bit set on the helmet / carrier.
 */
public final class Gear {
    /** Bits of {@link ModComponents#GEAR}. */
    public static final int NVG = 1, NVG_ON = 2, POUCHES = 4;
    /** Reload time with magazine pouches. */
    public static final float POUCH_RELOAD = 0.8f;
    /** Ticks a shot gives a ghillie-suited sniper away. */
    public static final int REVEAL_TICKS = 100;
    private static final Map<UUID, Long> FIRED = new ConcurrentHashMap<>();

    private Gear() {}

    public static int bits(ItemStack st) {
        Integer b = st.get(ModComponents.GEAR.get());
        return b == null ? 0 : b;
    }

    public static void setBits(ItemStack st, int bits) {
        if (bits == 0) st.remove(ModComponents.GEAR.get());
        else st.set(ModComponents.GEAR.get(), bits);
    }

    /** Goggles on the head: worn on their own, or on a ballistic helmet. */
    public static boolean hasNvg(LivingEntity e) {
        ItemStack head = e.getItemBySlot(EquipmentSlot.HEAD);
        return head.is(ModItems.NIGHT_VISION_GOGGLES.get()) || (bits(head) & NVG) != 0;
    }

    /** Goggles flipped down in front of the eyes. */
    public static boolean nvgOn(LivingEntity e) {
        return hasNvg(e) && (bits(e.getItemBySlot(EquipmentSlot.HEAD)) & NVG_ON) != 0;
    }

    /** Flips the goggles up or down; false if there are none. */
    public static boolean toggleNvg(LivingEntity e) {
        if (!hasNvg(e)) return false;
        ItemStack head = e.getItemBySlot(EquipmentSlot.HEAD);
        setBits(head, bits(head) ^ NVG_ON);
        return true;
    }

    public static boolean pouches(LivingEntity e) {
        return (bits(e.getItemBySlot(EquipmentSlot.CHEST)) & POUCHES) != 0;
    }

    public static boolean ghillie(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.GHILLIE_SUIT.get());
    }

    /** Whether the player carries a backpack anywhere in the inventory (drawn on the back). */
    public static boolean carriesBackpack(Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).getItem() instanceof BackpackItem) return true;
        return false;
    }

    /** A shot: the muzzle flash gives a camouflaged shooter away for a few seconds. */
    public static void fired(LivingEntity shooter) {
        if (shooter != null) FIRED.put(shooter.getUUID(), shooter.level().getGameTime());
    }

    public static boolean revealed(LivingEntity e) {
        Long t = FIRED.get(e.getUUID());
        return t != null && e.level().getGameTime() - t < REVEAL_TICKS;
    }

    /**
     * How much of a ghillie-suited body a mob can make out (multiplies the range at which it notices you):
     * a lot less than in the open, even less lying still in the grass, nothing of it right after a shot.
     */
    public static double ghillieVisibility(LivingEntity e) {
        if (!ghillie(e) || revealed(e)) return 1.0;
        double v = 0.5;
        if (e.isCrouching()) v *= 0.6;
        if (e.getDeltaMovement().horizontalDistanceSqr() < 1e-4) v *= 0.7;
        var below = e.level().getBlockState(e.blockPosition().below());
        var at = e.level().getBlockState(e.blockPosition());
        if (below.is(net.minecraft.tags.BlockTags.DIRT) || at.is(net.minecraft.tags.BlockTags.REPLACEABLE_BY_TREES)
                || at.is(net.minecraft.tags.BlockTags.LEAVES)) v *= 0.75;
        return v;
    }
}
