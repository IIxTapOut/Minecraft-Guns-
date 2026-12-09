package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.SeatEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Life in the base: soldiers left standing in the base (told to hold there, not on guard) keep a day of their own.
 * At six reveille, then they fall in at the flag of the barracks; in the morning and afternoon they are on duty - at
 * the firing points of the range, at the workbenches of the motor pool, or in the day room; at noon they eat in the
 * day room; after duty they sit about; from ten at night they sleep in the bunks of the barracks. At six in the
 * morning and in the evening the watch changes: a soldier off duty takes over each post, the guard goes off duty.
 * The alarm (or a fight) ends all of it at once. Where there is no bunk, seat or bench for someone, he waits at his
 * place. Soldiers sleeping or sitting slowly get their health back.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobLife {
    public enum Phase { WAKE, MUSTER, DUTY, MEAL, FREE, NIGHT }
    public enum Kind { MUSTER, RANGE, WORK, SEAT, BED }

    /** What one soldier is to do now: where to stand, where to look, the bunk or seat. */
    public record Duty(Kind kind, Vec3 stand, Vec3 look, BlockPos block) {}

    private static final Map<UUID, Duty> DUTIES = new HashMap<>();
    private static Phase lastPhase;
    private static long lastDay = -1;
    /** Doors we opened, and until when they stay open. */
    private static final Map<BlockPos, Long> OPENED = new HashMap<>();

    private FobLife() {}

    public static Phase phase(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        if (t < 300) return Phase.WAKE;
        if (t < 1200) return Phase.MUSTER;
        if (t < 5500) return Phase.DUTY;
        if (t < 7000) return Phase.MEAL;
        if (t < 11000) return Phase.DUTY;
        if (t < 16000) return Phase.FREE;
        return Phase.NIGHT;
    }

    @Nullable
    public static Duty duty(SoldierEntity s) {
        return DUTIES.get(s.getUUID());
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % 20 != 3) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded) {
            DUTIES.clear();
            return;
        }
        update(level);
    }

    /** One look: the phase of the day, announcements and the change of the watch at its turn, who does what. */
    public static void update(ServerLevel level) {
        long time = level.getDayTime();
        Phase ph = phase(time);
        long t = Math.floorMod(time, 24000L);
        long day = Math.floorDiv(time, 24000L) * 2 + (t >= 12000 ? 1 : 0);
        if (lastPhase != null && ph != lastPhase && Config.BASE_LIFE.get()) FobRadio.announcePhase(level, ph);
        // the watch changes at six in the morning and in the evening
        if (lastDay >= 0 && day != lastDay && Config.BASE_LIFE.get() && !FobAlarm.on(level)) changeWatch(level);
        lastPhase = ph;
        lastDay = day;
        closeDoors(level);
        if (!Config.BASE_LIFE.get() || FobAlarm.on(level)) {
            DUTIES.clear();
            return;
        }
        assign(level, ph, Math.floorDiv(time, 24000L));
    }

    /** The soldiers who keep the base's day: told to hold in the base, not on guard, not hurt, not fighting. */
    public static List<SoldierEntity> offDuty(ServerLevel level) {
        AABB box = area(level);
        if (box == null) return List.of();
        List<SoldierEntity> out = new ArrayList<>(level.getEntitiesOfClass(SoldierEntity.class, box, s -> s.isAlive() && s.garrison() == 0
                && s.guardPost() == null && s.order() == SoldierEntity.Order.HOLD && !s.wounded() && s.getTarget() == null
                && s.holdPosition() != null && (!s.isPassenger() || s.getVehicle() instanceof SeatEntity)
                && FobPeace.inBase(level, BlockPos.containing(s.holdPosition()))));
        out.sort(Comparator.comparing(SoldierEntity::getUUID));
        return out;
    }

    @Nullable
    static AABB area(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        AABB box = null;
        for (int[] z : plan.zones.values()) {
            AABB b = new AABB(Vec3.atLowerCornerOf(FobManager.world(level, z[0], -8, z[1])), Vec3.atLowerCornerOf(FobManager.world(level, z[2], 24, z[3])));
            box = box == null ? b : box.minmax(b);
        }
        return box;
    }

    /** The places of a kind whose building stands (of the highest level of it built). */
    public static List<FobPlan.LifeSpot> spots(ServerLevel level, String kind) {
        var built = FobManager.stages(level);
        List<FobPlan.LifeSpot> all = FobPlan.get(level.getServer()).life.getOrDefault(kind, List.of());
        Set<String> stages = new HashSet<>();
        for (FobPlan.LifeSpot s : all) stages.add(s.stage());
        List<FobPlan.LifeSpot> out = new ArrayList<>();
        for (FobPlan.LifeSpot s : all) {
            if (!built.contains(s.stage())) continue;
            // a building rebuilt at a higher level (barracks_2 over barracks_1): its spots replace those of the lower one
            int u = s.stage().lastIndexOf('_');
            String up = u < 0 ? "" : s.stage().substring(0, u + 1) + (parse(s.stage().substring(u + 1)) + 1);
            if (stages.contains(up) && built.contains(up)) continue;
            out.add(s);
        }
        return out;
    }

    private static int parse(String n) {
        try {
            return Integer.parseInt(n);
        } catch (NumberFormatException e) {
            return -9;
        }
    }

    static Duty duty(ServerLevel level, Kind k, FobPlan.LifeSpot s) {
        BlockPos at = FobManager.world(level, s.pos()[0], s.pos()[1], s.pos()[2]);
        BlockPos look = FobManager.world(level, s.look()[0], s.look()[1], s.look()[2]);
        return new Duty(k, Vec3.atBottomCenterOf(at), Vec3.atCenterOf(look), at);
    }

    /** Who does what in this phase. */
    static void assign(ServerLevel level, Phase ph, long day) {
        List<SoldierEntity> men = offDuty(level);
        Set<UUID> keep = new HashSet<>();
        List<FobPlan.LifeSpot> beds = spots(level, "beds"), seats = spots(level, "seats"), work = spots(level, "work"),
                range = spots(level, "range"), muster = spots(level, "muster");
        int seat = 0, bench = 0, lane = 0;
        for (int i = 0; i < men.size(); i++) {
            SoldierEntity s = men.get(i);
            Duty d = null;
            switch (ph) {
                case MUSTER -> {
                    if (i < muster.size()) d = duty(level, Kind.MUSTER, muster.get(i));
                }
                case NIGHT -> {
                    if (i < beds.size()) d = duty(level, Kind.BED, beds.get(i));
                }
                case MEAL, FREE -> {
                    if (seat < seats.size()) d = duty(level, Kind.SEAT, seats.get(seat++));
                }
                case DUTY -> {
                    // the duties turn day by day: range, motor pool, day room
                    for (int k = 0; k < 3 && d == null; k++) {
                        switch ((int) Math.floorMod(i + day + k, 3)) {
                            case 0 -> {
                                if (lane < range.size() && s.gun() != null) d = duty(level, Kind.RANGE, range.get(lane++));
                            }
                            case 1 -> {
                                if (bench < work.size()) d = duty(level, Kind.WORK, work.get(bench++));
                            }
                            default -> {
                                if (seat < seats.size()) d = duty(level, Kind.SEAT, seats.get(seat++));
                            }
                        }
                    }
                }
                default -> {}
            }
            if (d == null) continue;
            DUTIES.put(s.getUUID(), d);
            keep.add(s.getUUID());
            // the barracks doors open while someone goes in or out
            if ((d.kind() == Kind.BED || d.kind() == Kind.SEAT) && s.position().distanceToSqr(d.stand()) > 4) openDoors(level);
        }
        DUTIES.keySet().retainAll(keep);
    }

    /** The change of the watch: each guard is relieved by a soldier off duty of the same commander, if there is one. */
    public static int changeWatch(ServerLevel level) {
        List<SoldierEntity> free = new ArrayList<>(offDuty(level));
        int n = 0;
        for (SoldierEntity g : FobGuards.guards(level)) {
            if (g.garrison() != 0 || g.holdPosition() == null) continue;
            SoldierEntity best = null;
            for (SoldierEntity s : free)
                if (java.util.Objects.equals(s.getOwnerUUID(), g.getOwnerUUID()) && (best == null || s.distanceToSqr(g) < best.distanceToSqr(g))) best = s;
            if (best == null) continue;
            free.remove(best);
            Vec3 home = best.holdPosition(), post = g.holdPosition();
            String id = g.guardPost();
            if (best.getVehicle() instanceof SeatEntity) best.stopRiding();
            if (best.isSleeping()) best.stopSleeping();
            DUTIES.remove(best.getUUID());
            best.orderGuard(id, post);
            g.orderHold(home);
            n++;
        }
        if (n > 0) FobRadio.announce(level, "watch", n);
        return n;
    }

    static void openDoors(ServerLevel level) {
        long until = level.getGameTime() + 160;
        for (FobPlan.LifeSpot s : spots(level, "doors")) {
            BlockPos at = FobManager.world(level, s.pos()[0], s.pos()[1], s.pos()[2]);
            BlockState st = level.getBlockState(at);
            if (!(st.getBlock() instanceof DoorBlock door)) continue;
            if (!st.getValue(DoorBlock.OPEN)) {
                door.setOpen(null, level, st, at, true);
                OPENED.put(at, until);
            } else if (OPENED.containsKey(at)) OPENED.put(at, until);
        }
    }

    static void closeDoors(ServerLevel level) {
        long now = level.getGameTime();
        OPENED.entrySet().removeIf(en -> {
            if (now < en.getValue()) return false;
            BlockState st = level.getBlockState(en.getKey());
            if (st.getBlock() instanceof DoorBlock door && st.getValue(DoorBlock.OPEN)) door.setOpen(null, level, st, en.getKey(), false);
            return true;
        });
    }

    /** The soldier's side: goes to the place of its duty and does what is done there. */
    private static final net.minecraft.resources.ResourceLocation REACH = ModernArms.id("base_life_reach");

    public static class LifeGoal extends Goal {
        private final SoldierEntity s;
        private int next;

        public LifeGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return !s.level().isClientSide && duty(s) != null && s.getTarget() == null && s.order() == SoldierEntity.Order.HOLD;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            next = 0;
            // the base is big: they find their way across all of it while on their round of the day
            var range = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
            if (range != null && !range.hasModifier(REACH)) range.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                    REACH, 112, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        }

        @Override
        public void stop() {
            var range = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
            if (range != null) range.removeModifier(REACH);
            if (s.isSleeping()) s.stopSleeping();
            if (s.getVehicle() instanceof SeatEntity) s.stopRiding();
            s.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            Duty d = duty(s);
            if (d == null) return;
            if (d.kind() != Kind.BED && s.isSleeping()) s.stopSleeping();
            if (d.kind() != Kind.SEAT && s.getVehicle() instanceof SeatEntity) s.stopRiding();
            // a bunk is near enough from beside it on the same floor (the upper ones are awkward to walk onto)
            boolean there = s.isSleeping() || s.getVehicle() instanceof SeatEntity
                    || s.position().distanceToSqr(d.stand()) < (d.kind() == Kind.SEAT ? 2.6 : d.kind() == Kind.BED ? 0 : 0.8)
                    || d.kind() == Kind.BED && Math.abs(s.getY() - d.stand().y) < 1.6
                    && s.position().multiply(1, 0, 1).distanceToSqr(d.stand().multiply(1, 0, 1)) < 10;
            if (!there) {
                if (--next <= 0 || s.getNavigation().isDone()) {
                    s.getNavigation().moveTo(d.stand().x, d.stand().y, d.stand().z, 0.85);
                    next = 40;
                }
                return;
            }
            s.getNavigation().stop();
            s.getLookControl().setLookAt(d.look().x, d.look().y, d.look().z, 30f, 30f);
            if (!(s.level() instanceof ServerLevel level)) return;
            switch (d.kind()) {
                case BED -> {
                    BlockState st = level.getBlockState(d.block());
                    if (!s.isSleeping() && st.getBlock() instanceof BedBlock && !st.getValue(BedBlock.OCCUPIED)) s.startSleeping(d.block());
                    if (s.isSleeping() && s.tickCount % 100 == 0 && s.getHealth() < s.getMaxHealth()) s.heal(1f);
                }
                case SEAT -> {
                    if (!(s.getVehicle() instanceof SeatEntity)) {
                        SeatEntity seat = ModEntities.SEAT.get().create(level);
                        if (seat == null) return;
                        seat.moveTo(d.block().getX() + 0.5, d.block().getY() + 0.35, d.block().getZ() + 0.5,
                                (float) Math.toDegrees(Math.atan2(-(d.look().x - d.stand().x), d.look().z - d.stand().z)), 0f);
                        level.addFreshEntity(seat);
                        s.startRiding(seat, true);
                    }
                    if (s.tickCount % 100 == 0 && s.getHealth() < s.getMaxHealth()) s.heal(1f);
                }
                case WORK -> {
                    if (s.getRandom().nextInt(30) == 0) {
                        s.swing(InteractionHand.MAIN_HAND);
                        if (s.getRandom().nextInt(3) == 0)
                            level.playSound(null, d.look().x, d.look().y, d.look().z, s.getRandom().nextBoolean() ? SoundEvents.ANVIL_USE
                                    : SoundEvents.SMITHING_TABLE_USE, SoundSource.NEUTRAL, 0.25f, 0.9f + s.getRandom().nextFloat() * 0.3f);
                    }
                }
                case RANGE -> {
                    // practice: single shots at the target every two to four seconds, no ammunition used, no brass
                    if (s.tickCount % 20 == 0 && s.getRandom().nextInt(3) == 0)
                        de.modernarms.entity.ArmedMob.fireAt(s, d.look(), 1.2f, 0f, false, false);
                }
                case MUSTER -> {}
            }
        }
    }

    /** For tests and scenes. */
    public static void clear() {
        DUTIES.clear();
        lastPhase = null;
        lastDay = -1;
    }
}
