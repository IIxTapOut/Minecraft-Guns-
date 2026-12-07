package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * No monsters spawn by themselves inside the base: the ground of the plan (camp, vehicle park, airfield) and a strip
 * round it is kept clear of zombies, skeletons, creepers and the like - in the open and in the dark halls alike.
 * Attackers that come with an attack on the base, and spawners and eggs, are not affected (nor what the world
 * generator puts down once, off the main thread).
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobPeace {
    /** Blocks round the plan that are kept clear as well, and how far below the base level it reaches. */
    public static final int MARGIN = 12, BELOW = 12;

    private FobPeace() {}

    @SubscribeEvent
    public static void spawn(FinalizeSpawnEvent e) {
        if (!(e.getEntity() instanceof Enemy) || !Config.BASE_NO_MONSTERS.get()) return;
        MobSpawnType t = e.getSpawnType();
        if (t != MobSpawnType.NATURAL && t != MobSpawnType.PATROL
                && t != MobSpawnType.REINFORCEMENT && t != MobSpawnType.JOCKEY) return;
        ServerLevel level = e.getLevel().getLevel();
        if (level != level.getServer().overworld()) return;
        if (inBase(level, BlockPos.containing(e.getX(), e.getY(), e.getZ()))) e.setSpawnCancelled(true);
    }

    /** Whether a position lies on the ground of the base (with the strip round it). */
    public static boolean inBase(ServerLevel level, BlockPos pos) {
        FobManager.Data d = FobManager.data(level);
        if (!d.founded || pos.getY() < d.baseY - BELOW) return false;
        FobPlan plan = FobPlan.get(level.getServer());
        int[] p = FobManager.toPlan(level, pos);
        for (int[] z : plan.zones.values())
            if (p[0] >= z[0] - MARGIN && p[0] <= z[2] + MARGIN && p[1] >= z[1] - MARGIN && p[1] <= z[3] + MARGIN) return true;
        return false;
    }
}
