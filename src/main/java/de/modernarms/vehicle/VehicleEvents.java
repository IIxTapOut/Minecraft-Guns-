package de.modernarms.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletDamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Crew protection: armoured vehicles catch part of the fire aimed at the people inside. */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class VehicleEvents {
    private VehicleEvents() {}

    @SubscribeEvent
    public static void onRiderHurt(LivingIncomingDamageEvent e) {
        LivingEntity rider = e.getEntity();
        if (!(rider.getVehicle() instanceof VehicleEntity v) || rider.level().isClientSide) return;
        Entity attacker = e.getSource().getEntity();
        if (attacker != null && attacker.getRootVehicle() == v) return; // own crew
        float cover = v.crewCover(rider);
        if (cover <= 0f) return;
        boolean bullet = e.getSource() instanceof BulletDamageSource;
        boolean blast = e.getSource().is(DamageTypeTags.IS_EXPLOSION);
        if (bullet && rider.getRandom().nextFloat() < cover) {
            // the round hits the door plate / gun shield instead
            v.hurt(e.getSource(), e.getAmount());
            e.setCanceled(true);
        } else if (blast) {
            e.setAmount(e.getAmount() * (1f - cover * 0.6f));
        }
    }
}
