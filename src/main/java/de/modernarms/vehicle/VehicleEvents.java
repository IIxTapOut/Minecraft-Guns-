package de.modernarms.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletDamageSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Crew protection (armoured vehicles catch part or all of the fire aimed at the people inside), camouflage nets and
 * smoke screens.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class VehicleEvents {
    private VehicleEvents() {}

    @SubscribeEvent
    public static void onRiderHurt(LivingIncomingDamageEvent e) {
        LivingEntity rider = e.getEntity();
        if (!(rider.getVehicle() instanceof VehicleEntity v) || rider.level().isClientSide) return;
        Entity attacker = e.getSource().getEntity();
        if (attacker != null && attacker.getRootVehicle() == v) return; // own crew
        boolean bullet = e.getSource() instanceof BulletDamageSource;
        boolean blast = e.getSource().is(DamageTypeTags.IS_EXPLOSION);
        if (v.enclosed(rider)) {
            // inside the hull: whatever hits from outside hits the vehicle instead
            if (bullet || blast || e.getSource().getDirectEntity() != null || attacker != null) {
                if (!blast) v.hurt(e.getSource(), e.getAmount());
                e.setCanceled(true);
            }
            return;
        }
        float cover = v.crewCover(rider);
        if (cover <= 0f) return;
        if (bullet && rider.getRandom().nextFloat() < cover) {
            // the round hits the door plate / gun shield instead
            v.hurt(e.getSource(), e.getAmount());
            e.setCanceled(true);
        } else if (blast) {
            e.setAmount(e.getAmount() * (1f - cover * 0.6f));
        }
    }

    /** Sneaking out of a helicopter in mid-air is not an exit: land first (a jet's pilot ejects instead). */
    @SubscribeEvent
    public static void onDismount(net.neoforged.neoforge.event.entity.EntityMountEvent e) {
        if (!e.isDismounting() || !(e.getEntityBeingMounted() instanceof VehicleEntity v) || !v.type.aircraft) return;
        if (!(e.getEntityMounting() instanceof net.minecraft.world.entity.player.Player p) || !p.isAlive() || !p.isShiftKeyDown()) return;
        if (v.isRemoved() || v.getHealth() <= 0f || v.landed()) return;
        if (v.type.jet()) {
            // ejection seat: out and up, then down under the seat's own parachute
            if (!p.level().isClientSide) {
                p.getServer().tell(new net.minecraft.server.TickTask(p.getServer().getTickCount() + 8, () -> {
                    if (p.isAlive() && !p.onGround() && !p.isPassenger()) de.modernarms.gear.Parachute.open(p);
                }));
                p.level().playSound(null, v.getX(), v.getY() + 1, v.getZ(), net.minecraft.sounds.SoundEvents.FIRECHARGE_USE,
                        net.minecraft.sounds.SoundSource.PLAYERS, 2f, 0.7f);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.modernarms.jet.eject"), true);
            }
            return;
        }
        if (!de.modernarms.gear.Parachute.carried(p).isEmpty()) {
            // with a parachute on you, out you go
            if (!p.level().isClientSide)
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.modernarms.parachute.jump"), true);
            return;
        }
        e.setCanceled(true);
        if (!p.level().isClientSide) p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.modernarms.vehicle.land_first"), true);
    }

    /** A camouflaged vehicle that stands still is spotted at a fraction of the usual distance. */
    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent e) {
        if (e.getEntity().getVehicle() instanceof VehicleEntity v && v.hidden()) e.modifyVisibility(0.3);
    }

    /** Mobs do not pick targets they can only see through a smoke screen. */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent e) {
        LivingEntity mob = e.getEntity();
        LivingEntity target = e.getNewAboutToBeSetTarget();
        if (target == null || mob.level().isClientSide) return;
        if (SmokeScreenEntity.blocksSight(mob.level(), mob.getEyePosition(), target.getEyePosition())) e.setCanceled(true);
    }
}
