package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The hinge post of a drop-arm barrier (Schranke). The arm is a row of end rods: lowered it lies across the road in
 * the direction the post faces and stops vehicles, raised it stands straight up above the post. Right-click the post
 * to raise or lower it.
 */
public class BoomBarrierBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<BoomBarrierBlock> CODEC = simpleCodec(BoomBarrierBlock::new);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** The longest arm moved: a road seven wide plus a block to spare. */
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

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            toggle(level, pos, state);
            level.gameEvent(player, state.getValue(OPEN) ? GameEvent.BLOCK_CLOSE : GameEvent.BLOCK_OPEN, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Raises a lowered arm or lowers a raised one; returns the new state of the post. */
    public static BlockState toggle(Level level, BlockPos pos, BlockState state) {
        Direction out = state.getValue(FACING);
        boolean open = state.getValue(OPEN);
        Direction from = open ? Direction.UP : out, to = open ? out : Direction.UP;
        // the arm as it is now
        int n = 0;
        while (n < MAX_ARM && level.getBlockState(pos.relative(from, n + 1)).is(Blocks.END_ROD)) n++;
        if (n == 0) n = 7;
        // as far as there is room the other way
        int room = 0;
        while (room < n) {
            BlockState s = level.getBlockState(pos.relative(to, room + 1));
            if (!(s.isAir() || s.canBeReplaced() || s.is(Blocks.END_ROD))) break;
            room++;
        }
        for (int i = 1; i <= n; i++) {
            BlockPos q = pos.relative(from, i);
            if (level.getBlockState(q).is(Blocks.END_ROD)) level.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        }
        BlockState rod = Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, to);
        for (int i = 1; i <= room; i++) level.setBlock(pos.relative(to, i), rod, 3);
        BlockState now = state.setValue(OPEN, !open);
        level.setBlock(pos, now, 3);
        level.playSound(null, pos, open ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS,
                1f, 0.8f);
        return now;
    }
}
