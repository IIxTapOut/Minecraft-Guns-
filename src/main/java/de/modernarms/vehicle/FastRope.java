package de.modernarms.vehicle;

import de.modernarms.ModernArms;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Fast-roping out of a hovering helicopter: whoever is on a rope slides straight down it at a steady pace, held to the
 * rope, and lands without hurting himself - no parachute needed.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FastRope {
    /** Sliding speed, blocks per tick (about 7 blocks a second). */
    public static final double SPEED = 0.35;
    /** Give up after this long on the rope (ticks), whatever happens. */
    private static final int MAX_TICKS = 400;

    private FastRope() {}

    private static final class Rope {
        final Vec3 at;
        int ticks;
        Rope(Vec3 at) { this.at = at; }
    }

    private static final Map<Entity, Rope> SLIDING = new WeakHashMap<>();

    /** Server: e goes down the rope hanging at (x, z) of {@code at}. */
    public static void start(LivingEntity e, Vec3 at) {
        SLIDING.put(e, new Rope(at));
        e.fallDistance = 0;
        if (e instanceof Mob m) de.modernarms.gear.Parachute.disarm(m);
    }

    public static boolean onRope(Entity e) {
        return SLIDING.containsKey(e);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Pre ev) {
        if (SLIDING.isEmpty()) return;
        for (Iterator<Map.Entry<Entity, Rope>> it = SLIDING.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Entity e = en.getKey();
            Rope r = en.getValue();
            e.fallDistance = 0;
            if (!e.isAlive() || e.isRemoved() || e.isPassenger() || e.onGround() || e.isInWaterOrBubble() || ++r.ticks > MAX_TICKS) {
                it.remove();
                continue;
            }
            // down the rope, pulled back to it if anything nudges him off
            e.setDeltaMovement((r.at.x - e.getX()) * 0.3, -SPEED, (r.at.z - e.getZ()) * 0.3);
            e.hurtMarked = true;
        }
    }
}
