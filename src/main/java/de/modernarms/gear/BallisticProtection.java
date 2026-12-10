package de.modernarms.gear;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletDamageSource;
import de.modernarms.entity.ModDamageTypes;
import de.modernarms.registry.ModItems;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Ballistic gear stops a share of the damage of the hits it covers, on top of its normal armour value:
 * helmet = headshots, plate carrier = body hits, both = shrapnel and blasts. Armour piercing rounds
 * get through more often. Every stopped round costs the piece extra durability.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class BallisticProtection {
    public static final float HELMET_STOP = 0.5f, CARRIER_STOP = 0.4f, AP_FACTOR = 0.5f;
    public static final float BLAST_STOP_CARRIER = 0.25f, BLAST_STOP_HELMET = 0.1f;
    /**
     * A player's own plates and helmet do more than the same on a mercenary (the game is meant to go the player's
     * way): a third more stopped, and armour-piercing rounds take away only a quarter of it instead of half.
     */
    public static final float PLAYER_BONUS = 1.35f, PLAYER_AP_FACTOR = 0.75f;

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity e = event.getEntity();
        var src = event.getSource();
        // the blast of a round from an enemy's vehicle or post: at their damage factor
        if (src.getDirectEntity() instanceof de.modernarms.vehicle.ShellEntity sh && sh.damageScale() != 1f && src.is(DamageTypeTags.IS_EXPLOSION))
            event.setAmount(event.getAmount() * sh.damageScale());
        boolean ap = src instanceof BulletDamageSource b && b.armorPiercing();
        float stop = 0f;
        EquipmentSlot worn = null;
        if (src.is(ModDamageTypes.HEADSHOT)) {
            if (wears(e, EquipmentSlot.HEAD, ModItems.BALLISTIC_HELMET.get())) {
                stop = HELMET_STOP;
                worn = EquipmentSlot.HEAD;
            }
        } else if (src.is(ModDamageTypes.BULLET)) {
            if (wears(e, EquipmentSlot.CHEST, ModItems.PLATE_CARRIER.get())) {
                stop = CARRIER_STOP;
                worn = EquipmentSlot.CHEST;
            }
        } else if (src.is(ModDamageTypes.SHRAPNEL) || src.is(DamageTypeTags.IS_EXPLOSION)) {
            if (wears(e, EquipmentSlot.CHEST, ModItems.PLATE_CARRIER.get())) {
                stop += BLAST_STOP_CARRIER;
                worn = EquipmentSlot.CHEST;
            }
            if (wears(e, EquipmentSlot.HEAD, ModItems.BALLISTIC_HELMET.get())) stop += BLAST_STOP_HELMET;
        }
        if (stop <= 0f) return;
        if (ap) stop *= e instanceof net.minecraft.world.entity.player.Player ? PLAYER_AP_FACTOR : AP_FACTOR;
        if (e instanceof net.minecraft.world.entity.player.Player) stop = Math.min(0.85f, stop * PLAYER_BONUS);
        float amount = event.getAmount();
        event.setAmount(amount * (1f - stop));
        if (worn != null) {
            ItemStack piece = e.getItemBySlot(worn);
            piece.hurtAndBreak(Math.max(1, (int) (amount * stop)), e, worn);
        }
    }

    public static boolean wears(LivingEntity e, EquipmentSlot slot, net.minecraft.world.item.Item item) {
        return e.getItemBySlot(slot).is(item);
    }

    private BallisticProtection() {}
}
