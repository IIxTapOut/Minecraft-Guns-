package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import de.modernarms.registry.ModBlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The hinge post of a drop-arm barrier (Schranke). The striped arm swings down across the road in the direction the
 * post faces - lowered it stops vehicles - and up again, like the real thing. Right-click the post (or the arm) to
 * raise or lower it; sneak and right-click with an empty hand to change the length of the arm.
 */
public class BoomBarrierBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<BoomBarrierBlock> CODEC = simpleCodec(BoomBarrierBlock::new);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** The longest arm: a road seven wide plus a block to spare. */
    public static final int MAX_ARM = 9;

    public BoomBarrierBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, OPEN);
    }

    /** Placed by hand the arm points to the right of the player; it starts raised. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getClockWise()).setValue(OPEN, true);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BoomBarrierBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlocks.BOOM_BARRIER_BE.get() ? (l, p, s, be) -> ((BoomBarrierBlockEntity) be).step() : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            if (player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof BoomBarrierBlockEntity be) {
                int n = be.armLength() >= MAX_ARM ? 3 : be.armLength() + 1;
                be.setLength(n);
                player.displayClientMessage(Component.translatable("message.modernarms.barrier.length", n), true);
            } else {
                toggle(level, pos, state);
                level.gameEvent(player, state.getValue(OPEN) ? GameEvent.BLOCK_CLOSE : GameEvent.BLOCK_OPEN, pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!state.is(now.getBlock())) {
            Direction f = state.getValue(FACING);
            for (int j = 1; j <= MAX_ARM; j++) {
                BlockPos q = pos.relative(f, j);
                if (level.getBlockState(q).getBlock() instanceof BoomArmBlock) level.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        super.onRemove(state, level, pos, now, moving);
    }

    /** Raises a lowered arm or lowers a raised one (it swings there over a second and a half); returns the new state. */
    public static BlockState toggle(Level level, BlockPos pos, BlockState state) {
        boolean up = !state.getValue(OPEN);
        BlockState now = state.setValue(OPEN, up);
        level.setBlock(pos, now, 3);
        if (level.getBlockEntity(pos) instanceof BoomBarrierBlockEntity be) be.started(up);
        level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5f, up ? 0.7f : 0.6f);
        return now;
    }

    /** Whether the arm is down all the way and laid across the road (for the tests). */
    public static boolean down(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BoomBarrierBlockEntity be && be.angle(1) == 0
                && level.getBlockState(pos.relative(level.getBlockState(pos).getValue(FACING))).getBlock() instanceof BoomArmBlock;
    }
}
