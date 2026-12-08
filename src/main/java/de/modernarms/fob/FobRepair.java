package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Engineers (Pioniere) mend the base. Whatever a blast, a shell, a vehicle or a bullet breaks inside the base is noted
 * with what stood there; engineers of the base who have nothing better to do walk over and put it back, block by block,
 * with material from the depot's chests and barrels - the very block, or plain stock for it (cobblestone for stone and
 * concrete, planks for wood, glass for glass). What the depot lacks they report. What the player takes down himself is
 * left alone. During an alarm they fight; when all is mended they go back to what they were doing.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobRepair {
    public static final int INTERVAL = 10;
    /** Blocks an engineer puts back per interval, how close he must be, how long he tries to reach a spot. */
    public static final int PER_ROUND = 2;
    public static final double REACH = 5.5, FAR_REACH = 11;
    public static final int GIVE_UP = 600;
    /** At most this many broken blocks are remembered. */
    public static final int MAX = 8192;
    /** Ticks between two reports of the same missing material. */
    public static final int TELL_EVERY = 2400;

    private record Before(@Nullable Vec3 pos) {}

    private static final class Task {
        BlockPos spot;
        /** When it last got on (or was sent to a new spot); when it was sent to this one. */
        long since, asked;
        Before before;
    }

    private static final Map<UUID, Task> TASKS = new HashMap<>();
    /** Spots no one could reach or mend for want of material: left alone until then. */
    private static final Map<BlockPos, Long> SKIP = new HashMap<>();
    private static final Map<Item, Long> TOLD = new HashMap<>();
    private static int mended;
    @Nullable private static List<int[]> depotPlan;

    private FobRepair() {}

    // ------------------------------------------------------------------ noting what breaks

    /** A block of the base is about to go: remember what stood there. */
    public static void lost(ServerLevel level, BlockPos pos, BlockState s) {
        if (!Config.BASE_REPAIR.get() || s.isAir() || !worth(s)) return;
        FobManager.Data d = FobManager.data(level);
        if (!d.founded || d.damage.size() >= MAX || !FobPeace.inBase(level, pos)) return;
        d.damage.putIfAbsent(pos.immutable(), s);
        d.setDirty();
    }

    private static boolean worth(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof FireBlock || b instanceof GateLeafBlock || b instanceof BoomArmBlock) return false;
        if (s.is(BlockTags.LEAVES) || s.is(BlockTags.REPLACEABLE) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS)) return false;
        return b.asItem() != Items.AIR || s.is(BlockTags.WALL_SIGNS);
    }

    /** Vanilla blasts (creepers, TNT, mods) inside the base. */
    @SubscribeEvent
    public static void detonate(ExplosionEvent.Detonate e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        if (!FobManager.data(level).founded) return;
        for (BlockPos p : e.getAffectedBlocks()) lost(level, p, level.getBlockState(p));
    }

    // ------------------------------------------------------------------ mending

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % INTERVAL != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded || !Config.BASE_REPAIR.get()) {
            if (!TASKS.isEmpty()) release(level);
            return;
        }
        if (d.damage.isEmpty() || FobAlarm.on(level)) {
            if (!TASKS.isEmpty()) {
                release(level);
                if (d.damage.isEmpty() && mended > 0) tell(level, Component.translatable("message.modernarms.fob.repair.done", mended)
                        .withStyle(ChatFormatting.GREEN));
                if (d.damage.isEmpty()) mended = 0;
            }
            return;
        }
        long now = level.getGameTime();
        SKIP.values().removeIf(t -> t < now);
        // drop what someone else has put back or built over
        for (Iterator<Map.Entry<BlockPos, BlockState>> it = d.damage.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (level.isLoaded(en.getKey()) && !open(level.getBlockState(en.getKey()))) {
                it.remove();
                d.setDirty();
            }
        }
        for (SoldierEntity s : engineers(level)) work(level, d, s, now);
        // engineers who are gone (dead, sent off) are forgotten
        TASKS.keySet().removeIf(id -> !(level.getEntity(id) instanceof SoldierEntity s) || !s.isAlive());
    }

    private static void work(ServerLevel level, FobManager.Data d, SoldierEntity s, long now) {
        Task t = TASKS.get(s.getUUID());
        if (t == null || !d.damage.containsKey(t.spot) && nearestNear(d, t.spot, REACH * 2) == null) {
            BlockPos spot = nearest(d, s.position(), p -> !SKIP.containsKey(p) && !taken(p, s.getUUID()));
            if (spot == null) {
                if (t != null) sendBack(s, t);
                TASKS.remove(s.getUUID());
                return;
            }
            if (t == null) {
                t = new Task();
                t.before = new Before(s.order() == SoldierEntity.Order.HOLD ? s.holdPosition() : null);
                TASKS.put(s.getUUID(), t);
            }
            t.spot = spot;
            t.since = now;
            t.asked = now;
            s.orderHold(standAt(level, spot));
        }
        double reach = REACH, dist = Math.sqrt(s.distanceToSqr(Vec3.atCenterOf(t.spot)));
        if (dist > REACH) {
            // stuck short of it (a wall, a ring of HESCO in the way): close enough is good enough, he climbs or leans over
            if (dist < FAR_REACH && (s.getNavigation().isDone() && now - t.asked > 40 || now - t.asked > 60)) reach = dist + 1.5;
            else {
                if (now - t.since > GIVE_UP) {
                    SKIP.put(t.spot, now + GIVE_UP * 4L);
                    t.spot = BlockPos.ZERO;
                }
                return;
            }
        }
        // in reach: put back what is near, lowest first (walls stand on something)
        int done = 0;
        for (int k = 0; k < PER_ROUND; k++) {
            BlockPos p = nearestNear(d, s.blockPosition(), reach);
            if (p == null && d.damage.containsKey(t.spot) && !SKIP.containsKey(t.spot)) p = t.spot;
            if (p == null) break;
            BlockState want = d.damage.get(p);
            Item stock = take(level, want);
            if (stock == null) {
                SKIP.put(p, now + GIVE_UP * 2L);
                short_(level, want);
                continue;
            }
            level.setBlock(p, want, Block.UPDATE_ALL);
            d.damage.remove(p);
            d.setDirty();
            mended++;
            s.swing(InteractionHand.MAIN_HAND);
            s.getLookControl().setLookAt(Vec3.atCenterOf(p));
            level.playSound(null, p, want.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.8f, 0.9f);
            if (level.random.nextInt(3) == 0) level.playSound(null, p, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.25f, 1.6f);
            level.sendParticles(ParticleTypes.CRIT, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.05);
            done++;
        }
        if (done > 0) {
            t.since = now;
            return;
        }
        // nothing left within reach of where he stands: on to the next broken block (the spot itself may be mended)
        BlockPos next = nearest(d, s.position(), p -> !SKIP.containsKey(p) && !taken(p, s.getUUID()));
        if (next == null) return;
        if (!next.equals(t.spot)) {
            t.spot = next;
            t.asked = now;
            s.orderHold(standAt(level, next));
        } else if (now - t.since > GIVE_UP) {
            SKIP.put(t.spot, now + GIVE_UP * 4L);
            t.spot = BlockPos.ZERO;
        }
    }

    /** Where to stand to mend a spot: on the ground beside it, below it if it is high up. */
    private static Vec3 standAt(ServerLevel level, BlockPos spot) {
        BlockPos p = spot;
        for (int i = 0; i < 6 && open(level.getBlockState(p.below())); i++) p = p.below();
        return Vec3.atBottomCenterOf(p);
    }

    private static boolean taken(BlockPos p, UUID by) {
        for (var en : TASKS.entrySet())
            if (!en.getKey().equals(by) && en.getValue().spot != null && en.getValue().spot.distSqr(p) < 16) return true;
        return false;
    }

    @Nullable
    private static BlockPos nearest(FobManager.Data d, Vec3 from, Predicate<BlockPos> ok) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : d.damage.keySet()) {
            if (!ok.test(p)) continue;
            double dd = Vec3.atCenterOf(p).distanceToSqr(from);
            if (dd < bd) {
                bd = dd;
                best = p;
            }
        }
        return best;
    }

    /** The lowest broken block within r of a spot that is not being skipped. */
    @Nullable
    private static BlockPos nearestNear(FobManager.Data d, BlockPos at, double r) {
        BlockPos best = null;
        for (BlockPos p : d.damage.keySet()) {
            if (SKIP.containsKey(p) || p.distSqr(at) > r * r) continue;
            if (best == null || p.getY() < best.getY() || p.getY() == best.getY() && p.distSqr(at) < best.distSqr(at)) best = p;
        }
        return best;
    }

    /** Whether a block can be put where this stands (nothing solid there now). */
    private static boolean open(BlockState s) {
        return s.isAir() || s.canBeReplaced() || s.getBlock() instanceof FireBlock;
    }

    // ------------------------------------------------------------------ material from the depot

    /** Takes what mending this block costs from the depot; returns what was taken (AIR: free), null if nothing fits. */
    @Nullable
    public static Item take(ServerLevel level, BlockState want) {
        Item exact = want.getBlock().asItem();
        if (exact == Items.AIR) return Items.AIR;
        List<Predicate<ItemStack>> tries = new ArrayList<>();
        tries.add(st -> st.is(exact));
        if (want.is(Tags.Blocks.GLASS_BLOCKS) || want.is(Tags.Blocks.GLASS_PANES)) tries.add(st -> st.is(Items.GLASS));
        else if (want.is(BlockTags.MINEABLE_WITH_PICKAXE)) tries.add(st -> st.is(Items.COBBLESTONE));
        else if (want.is(BlockTags.MINEABLE_WITH_AXE)) tries.add(st -> st.is(ItemTags.PLANKS));
        else if (want.is(BlockTags.MINEABLE_WITH_SHOVEL)) tries.add(st -> st.is(Items.DIRT) || st.is(Items.GRAVEL) || st.is(Items.SAND));
        else if (want.is(BlockTags.WOOL) || want.is(BlockTags.WOOL_CARPETS)) tries.add(st -> st.is(ItemTags.WOOL));
        List<Container> depot = depot(level);
        for (Predicate<ItemStack> ok : tries)
            for (Container c : depot)
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack st = c.getItem(i);
                    if (st.isEmpty() || !ok.test(st)) continue;
                    Item it = st.getItem();
                    st.shrink(1);
                    c.setChanged();
                    return it;
                }
        return null;
    }

    /** The chests and barrels of the depot, if it stands. */
    public static List<Container> depot(ServerLevel level) {
        List<Container> out = new ArrayList<>();
        if (!FobManager.stages(level).contains("depot_1")) return out;
        if (depotPlan == null) {
            List<int[]> l = new ArrayList<>();
            FobPiece piece = FobPiece.get(level.getServer(), "depot_1");
            for (int b = 0; b < piece.blocks.length; b += 4) {
                BlockState s = piece.palette[piece.blocks[b + 3]];
                if (s.is(Tags.Blocks.CHESTS) || s.is(Tags.Blocks.BARRELS))
                    l.add(new int[]{piece.blocks[b], piece.blocks[b + 1], piece.blocks[b + 2]});
            }
            depotPlan = l;
        }
        for (int[] c : depotPlan) {
            BlockPos at = FobManager.world(level, c[0], c[1], c[2]);
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof Container con) out.add(con);
        }
        return out;
    }

    /** For the tests: what is broken, what is skipped, where the engineers are and what they are after. */
    public static String describe(ServerLevel level) {
        StringBuilder sb = new StringBuilder();
        FobManager.Data d = FobManager.data(level);
        for (var en : d.damage.entrySet())
            sb.append(en.getKey().toShortString()).append('=').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(en.getValue().getBlock()).getPath())
                    .append(SKIP.containsKey(en.getKey()) ? "(skip)" : "").append(' ');
        for (SoldierEntity s : FobAlarm.soldiers(level, null)) {
            Task t = TASKS.get(s.getUUID());
            sb.append("| ").append(s.role()).append(" at ").append(s.blockPosition().toShortString()).append(" post ").append(s.guardPost())
                    .append(" target ").append(s.getTarget()).append(" wounded ").append(s.wounded()).append(" order ").append(s.order())
                    .append(" task ").append(t == null ? "-" : t.spot.toShortString()).append(" nav ").append(s.getNavigation().isDone());
        }
        return sb.toString();
    }

    private static void short_(ServerLevel level, BlockState want) {
        Item it = want.getBlock().asItem();
        long now = level.getGameTime();
        Long last = TOLD.get(it);
        if (last != null && now - last < TELL_EVERY) return;
        TOLD.put(it, now);
        tell(level, Component.translatable(depot(level).isEmpty() ? "message.modernarms.fob.repair.no_depot"
                : "message.modernarms.fob.repair.short", it.getDescription()).withStyle(ChatFormatting.GOLD));
    }

    // ------------------------------------------------------------------ the engineers

    /** Engineers of the base free to mend: not on guard, not in a vehicle, not wounded, not fighting. */
    static List<SoldierEntity> engineers(ServerLevel level) {
        List<SoldierEntity> out = new ArrayList<>();
        for (SoldierEntity s : FobAlarm.soldiers(level, null))
            if (s.role() == SoldierRole.ENGINEER && s.guardPost() == null && !s.isPassenger() && !s.wounded() && s.getTarget() == null)
                out.add(s);
        return out;
    }

    private static void sendBack(SoldierEntity s, Task t) {
        if (t.before.pos() == null) s.orderFollow();
        else s.orderHold(t.before.pos());
    }

    private static void release(ServerLevel level) {
        for (var en : TASKS.entrySet())
            if (level.getEntity(en.getKey()) instanceof SoldierEntity s && s.isAlive() && s.guardPost() == null) sendBack(s, en.getValue());
        TASKS.clear();
    }

    private static void tell(ServerLevel level, Component msg) {
        for (ServerPlayer p : level.players())
            if (FobPeace.inBase(level, p.blockPosition()) || p.distanceToSqr(Vec3.atCenterOf(FobManager.world(level, 95, 0, 42))) < 300 * 300)
                p.displayClientMessage(msg, false);
    }

    /** Broken blocks waiting to be mended (for the table and the tests). */
    public static int broken(ServerLevel level) {
        return FobManager.data(level).damage.size();
    }

    /** For tests: everything forgotten. */
    public static void reset(ServerLevel level) {
        TASKS.clear();
        SKIP.clear();
        TOLD.clear();
        mended = 0;
        FobManager.data(level).damage.clear();
    }
}
