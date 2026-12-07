package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The drive of a sliding gate (Schiebetor): a steel housing at one gate post. FACING is the way the gate runs out of
 * it across the opening, as far as the next solid block (the post opposite, at most 16 blocks); it is as high as the
 * drive plus the gate housings stacked on it. Opened, the gate slides back into the housing and disappears in it;
 * closed, it slides out again. Right-click the drive, a housing or the gate itself, or give the drive a redstone
 * pulse. Something in the way stops it until the way is clear.
 */
public class SlidingGateBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<SlidingGateBlock> CODEC = simpleCodec(SlidingGateBlock::new);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public SlidingGateBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, true).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, OPEN, POWERED);
    }

    /** Placed standing in the opening, looking at the post: the gate runs out towards the player. Starts open. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SlidingGateBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlocks.SLIDING_GATE_BE.get()
                ? (l, p, s, be) -> ((SlidingGateBlockEntity) be).step() : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            boolean open = !state.getValue(OPEN);
            setOpen(level, pos, open);
            level.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
            player.displayClientMessage(Component.translatable(open ? "message.modernarms.gate.opening" : "message.modernarms.gate.closing"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A redstone pulse opens a shut gate and shuts an open one. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, BlockPos fromPos, boolean moving) {
        if (level.isClientSide) return;
        boolean power = level.hasNeighborSignal(pos);
        if (power == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, power), 3);
        if (power) setOpen(level, pos, !state.getValue(OPEN));
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!state.is(now.getBlock())) SlidingGateBlockEntity.clearLeaves(level, pos, state.getValue(FACING));
        super.onRemove(state, level, pos, now, moving);
    }

    /** Sets the gate of the drive at pos moving open or shut (nothing if there is no drive). */
    public static void setOpen(Level level, BlockPos pos, boolean open) {
        BlockState st = level.getBlockState(pos);
        if (!(st.getBlock() instanceof SlidingGateBlock) || st.getValue(OPEN) == open) return;
        level.setBlock(pos, st.setValue(OPEN, open), 3);
        if (level.getBlockEntity(pos) instanceof SlidingGateBlockEntity be) be.started(open);
    }

    /** Whether the gate of the drive at pos is open or opening. */
    public static boolean isOpen(Level level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return st.getBlock() instanceof SlidingGateBlock && st.getValue(OPEN);
    }

    /** Whether the gate of the drive at pos stands fully shut. */
    public static boolean isShut(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SlidingGateBlockEntity be && !isOpen(level, pos) && be.settled();
    }

    /** The drive of the gate a leaf or housing at pos belongs to, or null. */
    @Nullable
    public static BlockPos driveOf(Level level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof SlidingGateBlock) return pos;
        if (st.getBlock() instanceof GateHousingBlock) {
            for (int dy = 1; dy < SlidingGateBlockEntity.MAX_HEIGHT; dy++)
                if (level.getBlockState(pos.below(dy)).getBlock() instanceof SlidingGateBlock) return pos.below(dy);
            return null;
        }
        if (!(st.getBlock() instanceof GateLeafBlock)) return null;
        Direction out = st.getValue(GateLeafBlock.FACING);
        for (int k = 1; k <= SlidingGateBlockEntity.MAX_LENGTH; k++) {
            BlockPos q = pos.relative(out, -k);
            for (int dy = 0; dy < SlidingGateBlockEntity.MAX_HEIGHT; dy++) {
                BlockState s = level.getBlockState(q.below(dy));
                if (s.getBlock() instanceof SlidingGateBlock && s.getValue(FACING) == out) return q.below(dy);
            }
        }
        return null;
    }
}
