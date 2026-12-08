package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Alarm at the base: sounded at the situation table, or by itself when an attack is reported. The siren on the command
 * post wails, the rotating lights on the gates turn, and every soldier of the base who is not on guard already runs to
 * a battle station - a free guard post first (the towers, the booth, the back gate), then the fighting positions and
 * the line behind the main gate. All clear (at the table, or by itself once the attack is beaten off and it has been
 * quiet a while): they go back to what they were doing.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobAlarm {
    public static final int INTERVAL = 20;
    /** Ticks between two wails of the siren (the sound is four seconds long). */
    public static final int WAIL = 80;
    /** An automatic alarm sounds all clear this long after the attack is over. */
    public static final int CLEAR_AFTER = 600;

    /** What a soldier sent to a station was doing before: following (pos null) or holding pos. */
    private record Before(Vec3 pos) {}

    private static final Map<UUID, Before> SENT = new HashMap<>();
    private static boolean on, auto;
    private static long since, quietSince;
    private static MercenaryRaids.Raid raid;

    private FobAlarm() {}

    public static boolean on(ServerLevel level) {
        return on;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (!on || e.getServer().getTickCount() % INTERVAL != 0) return;
        ServerLevel level = e.getServer().overworld();
        if (!FobManager.data(level).founded) {
            stop(level, false);
            return;
        }
        long now = level.getGameTime();
        if ((now - since) % WAIL < INTERVAL) wail(level);
        lights(level, true);
        man(level);
        if (auto) {
            boolean fighting = raid != null && !raid.finished && raid.alive() > 0;
            if (fighting) quietSince = now;
            else if (now - quietSince > CLEAR_AFTER) stop(level, true);
        }
    }

    /** Sounds the alarm (automatic: it ends by itself once this attack is over). Public for the attacks and the tests. */
    public static void start(ServerLevel level, boolean automatic, MercenaryRaids.Raid attack) {
        if (!FobManager.data(level).founded) return;
        if (on && !automatic) auto = false;
        if (attack != null) raid = attack;
        if (on) return;
        on = true;
        auto = automatic;
        since = level.getGameTime();
        quietSince = since;
        wail(level);
        lights(level, true);
        man(level);
        tellAll(level, Component.translatable("message.modernarms.fob.alarm.on").withStyle(ChatFormatting.RED));
    }

    /** All clear: the siren stops, the lights go out, the soldiers sent to stations go back. */
    public static void stop(ServerLevel level, boolean tell) {
        if (!on) return;
        on = false;
        auto = false;
        raid = null;
        lights(level, false);
        for (SoldierEntity s : soldiers(level, null)) {
            Before b = SENT.get(s.getUUID());
            if (b == null) continue;
            if (b.pos() == null) s.orderFollow();
            else s.orderHold(b.pos());
        }
        SENT.clear();
        if (tell) tellAll(level, Component.translatable("message.modernarms.fob.alarm.off").withStyle(ChatFormatting.GREEN));
    }

    /** The alarm button at the table: on, or all clear. */
    public static void toggle(ServerLevel level) {
        if (on) stop(level, true);
        else start(level, false, null);
    }

    /** One wail of the siren on the command post, heard far round the base. */
    private static void wail(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        if (plan.siren == null) return;
        BlockPos at = FobManager.world(level, plan.siren[0], plan.siren[1], plan.siren[2]);
        level.playSound(null, at, ModSounds.SIREN.get(), SoundSource.BLOCKS, 8f, 1f);
    }

    /** Switches the rotating lights on the gates. */
    private static void lights(ServerLevel level, boolean lit) {
        for (int[] l : FobPlan.get(level.getServer()).alarmLights) {
            BlockPos at = FobManager.world(level, l[0], l[1], l[2]);
            if (!level.isLoaded(at)) continue;
            BlockState st = level.getBlockState(at);
            if (st.getBlock() instanceof WarningLightBlock && st.getValue(WarningLightBlock.LIT) != lit)
                level.setBlock(at, st.setValue(WarningLightBlock.LIT, lit), 3);
        }
    }

    /**
     * Sends whoever is not at a station yet: free guard posts first, then the battle stations of the plan, nearest
     * soldier first. Soldiers in vehicles, wounded or on guard already are left alone.
     */
    static void man(ServerLevel level) {
        List<SoldierEntity> free = new ArrayList<>();
        for (SoldierEntity s : soldiers(level, null))
            if (s.guardPost() == null && !s.isPassenger() && !s.wounded() && !SENT.containsKey(s.getUUID())) free.add(s);
        if (free.isEmpty()) return;
        List<FobPlan.Post> posts = new ArrayList<>(FobGuards.usable(level));
        for (SoldierEntity g : FobGuards.guards(level)) posts.removeIf(x -> x.id().equals(g.guardPost()));
        for (FobPlan.Post post : posts) {
            if (free.isEmpty()) return;
            Vec3 at = FobGuards.standAt(level, post);
            SoldierEntity s = nearest(free, at);
            SENT.put(s.getUUID(), before(s));
            s.orderGuard(post.id(), at);
        }
        List<Vec3> stations = new ArrayList<>();
        for (int[] st : FobPlan.get(level.getServer()).stations)
            stations.add(Vec3.atBottomCenterOf(FobManager.world(level, st[0], st[1], st[2])));
        for (SoldierEntity s : soldiers(level, null)) if (SENT.containsKey(s.getUUID()) && s.guardPost() == null && s.holdPosition() != null)
            stations.removeIf(v -> v.distanceToSqr(s.holdPosition()) < 1);
        for (Vec3 at : stations) {
            if (free.isEmpty()) return;
            SoldierEntity s = nearest(free, at);
            SENT.put(s.getUUID(), before(s));
            s.orderHold(at);
        }
    }

    private static Before before(SoldierEntity s) {
        return new Before(s.order() == SoldierEntity.Order.HOLD ? s.holdPosition() : null);
    }

    private static SoldierEntity nearest(List<SoldierEntity> pool, Vec3 at) {
        SoldierEntity best = null;
        for (SoldierEntity s : pool) if (best == null || s.distanceToSqr(at) < best.distanceToSqr(at)) best = s;
        pool.remove(best);
        return best;
    }

    /** The soldiers of the base: those of every player standing inside it (or of one player). */
    static List<SoldierEntity> soldiers(ServerLevel level, ServerPlayer only) {
        FobPlan plan = FobPlan.get(level.getServer());
        AABB box = null;
        for (int[] z : plan.zones.values()) {
            BlockPos a = FobManager.world(level, z[0], -4, z[1]), b = FobManager.world(level, z[2], 20, z[3]);
            AABB bb = new AABB(Vec3.atLowerCornerOf(a), Vec3.atLowerCornerOf(b));
            box = box == null ? bb : box.minmax(bb);
        }
        if (box == null) return List.of();
        return level.getEntitiesOfClass(SoldierEntity.class, box, s -> s.isAlive() && s.owner() != null
                && (only == null || s.commandedBy(only)) && FobPeace.inBase(level, s.blockPosition()));
    }

    private static void tellAll(ServerLevel level, Component msg) {
        for (ServerPlayer p : level.players())
            if (FobPeace.inBase(level, p.blockPosition()) || p.distanceToSqr(Vec3.atCenterOf(FobManager.world(level, 95, 0, 42))) < 200 * 200)
                p.displayClientMessage(msg, false);
    }

    /** For tests: everything off and forgotten. */
    public static void reset() {
        on = false;
        auto = false;
        raid = null;
        SENT.clear();
    }
}
