package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ring target of the shooting range: a board with ten rings, its face towards the firing line. A bullet that hits it
 * is scored - the ring, the distance it was fired from - and shown to the shooter; five hits make a series, summed up
 * with the rings, the group (the widest spread of the hits on the board) and the time taken.
 */
public class RangeTargetBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<RangeTargetBlock> CODEC = simpleCodec(RangeTargetBlock::new);
    private static final VoxelShape NS = Block.box(0, 0, 7, 16, 16, 9), EW = Block.box(7, 0, 0, 9, 16, 16);
    /** Hits in a series; a pause this long (ticks) starts a new one. */
    public static final int SERIES = 5, PAUSE = 400;

    private record Hit(int ring, double u, double v, long time, int dist) {}

    private static final Map<UUID, List<Hit>> SERIES_OF = new HashMap<>();
    /** The ring of the last hit on any target (for the tests). */
    public static int lastRing = -1;

    public RangeTargetBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return s.getValue(FACING).getAxis() == Direction.Axis.Z ? NS : EW;
    }

    /** The ring for a hit this far (blocks) from the middle of the board: 10 in the middle, 1 at the edge, 0 off it. */
    public static int ring(double r) {
        if (r > 0.5) return 0;
        return Math.max(1, 10 - (int) Math.floor(r / 0.05));
    }

    /** A bullet hit the board at {@code at}, fired from {@code from} by {@code shooter}. Returns the ring. */
    public static int hit(ServerLevel level, BlockPos pos, BlockState state, Vec3 at, Vec3 from, Entity shooter) {
        Direction f = state.getValue(FACING);
        Vec3 c = Vec3.atCenterOf(pos);
        double u = f.getAxis() == Direction.Axis.Z ? at.x - c.x : at.z - c.z, v = at.y - c.y;
        int ring = ring(Math.hypot(u, v));
        lastRing = ring;
        int dist = (int) Math.round(from.distanceTo(at));
        level.playSound(null, pos, ring >= 9 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.WOOD_HIT, SoundSource.BLOCKS,
                0.7f, ring >= 9 ? 1.6f : 1f);
        if (!(shooter instanceof ServerPlayer p)) return ring;
        long now = level.getGameTime();
        List<Hit> s = SERIES_OF.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        if (!s.isEmpty() && (now - s.get(s.size() - 1).time() > PAUSE || s.size() >= SERIES)) s.clear();
        s.add(new Hit(ring, u, v, now, dist));
        p.displayClientMessage(Component.translatable("message.modernarms.range.hit", ring, dist, s.size(), SERIES,
                s.stream().mapToInt(Hit::ring).sum()).withStyle(ring >= 8 ? ChatFormatting.GREEN : ring >= 5 ? ChatFormatting.YELLOW
                : ChatFormatting.GOLD), true);
        if (s.size() == SERIES) {
            double group = 0;
            for (Hit a : s) for (Hit b : s) group = Math.max(group, Math.hypot(a.u() - b.u(), a.v() - b.v()));
            double secs = (s.get(s.size() - 1).time() - s.get(0).time()) / 20.0;
            p.displayClientMessage(Component.translatable("message.modernarms.range.series", s.stream().mapToInt(Hit::ring).sum(),
                    SERIES * 10, Math.round(group * 100), String.format(java.util.Locale.ROOT, "%.1f", secs), dist)
                    .withStyle(ChatFormatting.AQUA), false);
        }
        return ring;
    }

    /** For tests: forget the series. */
    public static void reset() {
        SERIES_OF.clear();
    }
}
