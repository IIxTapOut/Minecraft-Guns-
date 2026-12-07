package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/** A housing stacked on a sliding gate drive: each one makes the gate a block higher (up to four). */
public class GateHousingBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<GateHousingBlock> CODEC = simpleCodec(GateHousingBlock::new);

    public GateHousingBlock(Properties p) {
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

    /** Takes the way of the drive below, if any. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState below = ctx.getLevel().getBlockState(ctx.getClickedPos().below());
        if (below.getBlock() instanceof SlidingGateBlock || below.getBlock() instanceof GateHousingBlock)
            return defaultBlockState().setValue(FACING, below.getValue(FACING));
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos drive = SlidingGateBlock.driveOf(level, pos);
        if (drive == null) return InteractionResult.PASS;
        return level.getBlockState(drive).useWithoutItem(level, player, hit.withPosition(drive));
    }
}
