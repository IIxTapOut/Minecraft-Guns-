package de.modernarms.entity;

import de.modernarms.ModernArms;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Mobs hit by a flashbang: lose their target and stagger around until the stun wears off. */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class GrenadeEvents {
    private GrenadeEvents() {}

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Pre e) {
        if (!(e.getEntity() instanceof Mob m) || m.level().isClientSide) return;
        var tag = m.getPersistentData();
        if (!tag.contains(GrenadeEntity.STUN_TAG)) return;
        int left = tag.getInt(GrenadeEntity.STUN_TAG) - 1;
        if (left <= 0) {
            tag.remove(GrenadeEntity.STUN_TAG);
            return;
        }
        tag.putInt(GrenadeEntity.STUN_TAG, left);
        m.setTarget(null);
        m.getNavigation().stop();
        if (m.getRandom().nextInt(8) == 0) m.setYHeadRot(m.getYHeadRot() + (m.getRandom().nextFloat() - 0.5f) * 120f);
    }
}
