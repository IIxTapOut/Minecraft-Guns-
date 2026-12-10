package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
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
 * Soldiers on guard at the base: sent from the situation table to the booth at the entry control point and the
 * platforms of the guard towers. A guard holds its post (it does not run off to fight; whoever cannot get there on foot -
 * up a tower ladder, say - climbs up). The guard in the booth works the entry control point: it raises the drop arm for
 * friends and lowers it behind them, and it shuts the main gate when enemies come near (opening it again for a friendly
 * vehicle, and for good once it has been quiet for a while).
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobGuards {
    /** Ticks between two looks at the posts and the gate. */
    public static final int INTERVAL = 10;
    /** A friend this close to the drop arm (vehicle / on foot) gets it raised; it stays up this many ticks after. */
    public static final double ARM_VEHICLE = 14, ARM_FOOT = 5;
    public static final int ARM_HOLD = 60;
    /** A friendly vehicle this close to the gate gets it opened even with enemies about. */
    public static final double GATE_FRIEND = 16;
    /** Quiet this long after the guard shut the gate, it opens it again. */
    public static final int GATE_QUIET = 600;
    /** A guard further than this from its post for this many looks climbs / walks straight there. */
    public static final double OFF_POST = 1.5;
    public static final int STUCK_LOOKS = 30;

    private static final Map<UUID, Integer> STUCK = new HashMap<>();
    private static long armUntil, quietSince;
    private static boolean gateShutByGuard;

    private FobGuards() {}

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % INTERVAL != 0) return;
        ServerLevel level = e.getServer().overworld();
        if (!FobManager.data(level).founded) return;
        watch(level);
    }

    /** One look at all posts: guards back on their posts, the entry control point worked. Public for the tests. */
    public static void watch(ServerLevel level) {
        List<SoldierEntity> guards = guards(level);
        SoldierEntity ecp = null, back = null;
        for (SoldierEntity s : guards) {
            Vec3 post = s.holdPosition();
            if (post == null || s.isPassenger() || s.wounded()) continue;
            double d = s.position().distanceTo(post);
            if (d > OFF_POST) {
                int n = STUCK.merge(s.getUUID(), 1, Integer::sum);
                boolean belowIt = s.position().subtract(post).horizontalDistance() < 4 && Math.abs(s.getY() - post.y) > 1.5;
                if (belowIt || n > STUCK_LOOKS) {
                    s.teleportTo(post.x, post.y, post.z);
                    s.getNavigation().stop();
                    STUCK.remove(s.getUUID());
                } else if (s.getNavigation().isDone() && s.getTarget() == null) {
                    s.getNavigation().moveTo(post.x, post.y, post.z, 1.1);
                }
            } else {
                STUCK.remove(s.getUUID());
                if ("ecp".equals(s.guardPost())) ecp = s;
                if ("back".equals(s.guardPost())) back = s;
            }
        }
        if (ecp != null) workTheGate(level, ecp);
        if (back != null) {
            FobPlan plan = FobPlan.get(level.getServer());
            if (plan.backGate != null)
                workTheBackGate(level, back, FobManager.world(level, plan.backGate[0], plan.backGate[1], plan.backGate[2]), plan.ecpWatch);
        }
    }

    private static long backFriendUntil;
    private static boolean backOpenedByGuard;

    /**
     * The guard at the back gate: the gate stays shut, he opens it for a friendly vehicle coming up and shuts it behind
     * it; with enemies about it stays shut (unless a friend is right at it). Public for the tests.
     */
    public static void workTheBackGate(ServerLevel level, SoldierEntity guard, BlockPos gate, double w) {
        if (!(level.getBlockState(gate).getBlock() instanceof SlidingGateBlock)) return;
        long now = level.getGameTime();
        Vec3 c = Vec3.atCenterOf(gate);
        boolean friendCar = !level.getEntitiesOfClass(VehicleEntity.class, new AABB(c, c).inflate(GATE_FRIEND, 6, GATE_FRIEND),
                v -> friendly(guard, v)).isEmpty();
        boolean enemy = !level.getEntitiesOfClass(Entity.class, new AABB(c, c).inflate(w, 12, w),
                e -> hostile(e) && e.distanceToSqr(c) < w * w).isEmpty();
        boolean open = SlidingGateBlock.isOpen(level, gate);
        if (friendCar) backFriendUntil = now + ARM_HOLD * 2;
        if (friendCar && !open) {
            SlidingGateBlock.setOpen(level, gate, true);
            backOpenedByGuard = true;
        } else if (open && !friendCar && (enemy || (backOpenedByGuard && now > backFriendUntil))) {
            SlidingGateBlock.setOpen(level, gate, false);
            backOpenedByGuard = false;
            if (enemy) tell(level, guard, "message.modernarms.fob.guard.shut_back", ChatFormatting.RED);
        }
    }

    /** Every soldier on guard at this base. */
    public static List<SoldierEntity> guards(ServerLevel level) {
        AABB box = area(level);
        return box == null ? List.of() : level.getEntitiesOfClass(SoldierEntity.class, box, s -> s.isAlive() && s.guardPost() != null);
    }

    /** Around every post of the plan, with room to spare. */
    private static AABB area(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        AABB box = null;
        for (FobPlan.Post p : plan.posts) {
            AABB b = new AABB(FobManager.world(level, p.pos()[0], p.pos()[1], p.pos()[2]));
            box = box == null ? b : box.minmax(b);
        }
        return box == null ? null : box.inflate(48, 24, 48);
    }

    /** Where a soldier on this post stands. */
    public static Vec3 standAt(ServerLevel level, FobPlan.Post p) {
        return Vec3.atBottomCenterOf(FobManager.world(level, p.pos()[0], p.pos()[1], p.pos()[2]));
    }

    /** The posts that can be manned now: their stage built, the floor under them still there, room to stand. */
    public static List<FobPlan.Post> usable(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        var built = FobManager.stages(level);
        List<FobPlan.Post> out = new ArrayList<>();
        for (FobPlan.Post p : plan.posts) {
            if (!built.contains(p.stage())) continue;
            BlockPos at = FobManager.world(level, p.pos()[0], p.pos()[1], p.pos()[2]);
            if (!level.getBlockState(at.below()).isSolid() || level.getBlockState(at).isSolid()
                    || level.getBlockState(at.above()).isSolid()) continue;
            out.add(p);
        }
        return out;
    }

    /** Sends the player's free soldiers nearby to the free posts, the entry control point first. Returns how many went. */
    public static int assign(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<FobPlan.Post> free = new ArrayList<>(usable(level));
        for (SoldierEntity g : guards(level)) free.removeIf(x -> x.id().equals(g.guardPost()));
        AABB box = area(level);
        if (box == null) return 0;
        List<SoldierEntity> pool = new ArrayList<>(level.getEntitiesOfClass(SoldierEntity.class, box.inflate(32),
                s -> s.isAlive() && s.commandedBy(p) && s.guardPost() == null && !s.isPassenger() && !s.wounded()));
        int sent = 0;
        for (FobPlan.Post post : free) {
            if (pool.isEmpty()) break;
            Vec3 at = standAt(level, post);
            SoldierEntity best = null;
            for (SoldierEntity s : pool) if (best == null || s.distanceToSqr(at) < best.distanceToSqr(at)) best = s;
            pool.remove(best);
            best.orderGuard(post.id(), at);
            sent++;
        }
        return sent;
    }

    /** Calls the player's guards off their posts: they follow again. Returns how many. */
    public static int recall(ServerPlayer p) {
        int n = 0;
        for (SoldierEntity s : guards(p.serverLevel())) {
            if (!s.commandedBy(p)) continue;
            s.orderFollow();
            n++;
        }
        return n;
    }

    /** The guard in the booth: the drop arm up for friends, down otherwise; the main gate shut with enemies about. */
    static void workTheGate(ServerLevel level, SoldierEntity guard) {
        FobPlan plan = FobPlan.get(level.getServer());
        workTheGate(level, guard,
                plan.ecpBarrier == null ? null : FobManager.world(level, plan.ecpBarrier[0], plan.ecpBarrier[1], plan.ecpBarrier[2]),
                plan.ecpGate == null ? null : FobManager.world(level, plan.ecpGate[0], plan.ecpGate[1], plan.ecpGate[2]),
                plan.ecpWatch);
    }

    /** The same for a given drop arm and gate (either may be null), watching this far: public for the tests. */
    public static void workTheGate(ServerLevel level, SoldierEntity guard, BlockPos arm, BlockPos gate, double w) {
        long now = level.getGameTime();
        if (arm != null) {
            BlockState st = level.getBlockState(arm);
            if (st.getBlock() instanceof BoomBarrierBlock) {
                Vec3 c = Vec3.atCenterOf(arm);
                boolean friend = !level.getEntitiesOfClass(Entity.class, new AABB(c, c).inflate(ARM_VEHICLE, 4, ARM_VEHICLE),
                        e -> friendly(guard, e) && e.distanceToSqr(c) < (e instanceof VehicleEntity ? ARM_VEHICLE * ARM_VEHICLE
                                : ARM_FOOT * ARM_FOOT)).isEmpty();
                if (friend) armUntil = now + ARM_HOLD;
                boolean up = now < armUntil;
                if (st.getValue(BoomBarrierBlock.OPEN) != up) BoomBarrierBlock.toggle(level, arm, st);
            }
        }
        if (gate != null) {
            if (!(level.getBlockState(gate).getBlock() instanceof SlidingGateBlock)) return;
            Vec3 c = Vec3.atCenterOf(gate);
            AABB look = new AABB(c, c).inflate(w, 12, w);
            boolean enemy = !level.getEntitiesOfClass(Entity.class, look, e -> hostile(e) && e.distanceToSqr(c) < w * w).isEmpty();
            boolean friendCar = !level.getEntitiesOfClass(VehicleEntity.class, new AABB(c, c).inflate(GATE_FRIEND, 6, GATE_FRIEND),
                    v -> friendly(guard, v)).isEmpty();
            boolean open = SlidingGateBlock.isOpen(level, gate);
            if (enemy) quietSince = now;
            if (enemy && !friendCar && open) {
                SlidingGateBlock.setOpen(level, gate, false);
                gateShutByGuard = true;
                tell(level, guard, "message.modernarms.fob.guard.shut", ChatFormatting.RED);
            } else if (!open && gateShutByGuard && (friendCar || now - quietSince > GATE_QUIET)) {
                SlidingGateBlock.setOpen(level, gate, true);
                if (!friendCar) {
                    gateShutByGuard = false;
                    tell(level, guard, "message.modernarms.fob.guard.open", ChatFormatting.GREEN);
                }
            }
        }
    }

    /** A friend of the guard: its commander, its comrades, a vehicle one of them sits in. */
    static boolean friendly(SoldierEntity guard, Entity e) {
        if (e == guard || !e.isAlive()) return false;
        if (e instanceof VehicleEntity v) {
            if (v.foreign()) return false;
            for (Entity r : v.getPassengers()) if (friendly(guard, r)) return true;
            return false;
        }
        if (e instanceof Player pl) return !pl.isSpectator() && guard.commandedBy(pl);
        return e instanceof SoldierEntity && SoldierEntity.allied(guard, e);
    }

    /** What the guard shuts the gate for: monsters, mercenaries, vehicles of the enemy. */
    static boolean hostile(Entity e) {
        if (!e.isAlive()) return false;
        if (e instanceof VehicleEntity v) return v.hostile() && (v.enemyCrewAboard() || v.getControllingPassenger() != null);
        return e instanceof Enemy && !(e instanceof SoldierEntity) || de.modernarms.nation.NationHostility.enemy(e);
    }

    private static void tell(ServerLevel level, SoldierEntity guard, String key, ChatFormatting color) {
        if (guard.owner() instanceof ServerPlayer sp && sp.level() == level && sp.distanceToSqr(guard) < 256 * 256)
            sp.displayClientMessage(Component.translatable(key).withStyle(color), true);
    }

    /** For tests: forget what the gate guard remembers. */
    public static void reset() {
        armUntil = 0;
        quietSince = 0;
        gateShutByGuard = false;
        backFriendUntil = 0;
        backOpenedByGuard = false;
        STUCK.clear();
    }
}
