package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * T-wall (Bremer wall): a precast concrete blast wall panel, thin in the FACING direction. The base block carries the
 * wide foot that keeps the real thing standing; stack plain panels on it. Placed facing you, so it runs across your
 * view.
 */
public class TWallBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TWallBlock> CODEC = simpleCodec(p -> new TWallBlock(p, false));
    private static final VoxelShape PANEL_Z = Block.box(0, 0, 5, 16, 16, 11), PANEL_X = Block.box(5, 0, 0, 11, 16, 16);
    private static final VoxelShape BASE_Z = Shapes.or(PANEL_Z, Block.box(0, 0, 1, 16, 4, 15)),
            BASE_X = Shapes.or(PANEL_X, Block.box(1, 0, 0, 15, 4, 16));
    private final boolean base;

    public TWallBlock(Properties p, boolean base) {
        super(p);
        this.base = base;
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
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        boolean z = s.getValue(FACING).getAxis() == Direction.Axis.Z;
        return base ? (z ? BASE_Z : BASE_X) : (z ? PANEL_Z : PANEL_X);
    }
}
