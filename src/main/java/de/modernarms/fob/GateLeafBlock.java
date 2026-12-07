package de.modernarms.fob;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where a sliding gate stands shut: it holds back whatever comes (one and a half blocks high, so nothing jumps it).
 * Not drawn itself - the drive draws the moving gate - and put up and taken away by the drive. END marks the model
 * of the leading edge with its upright.
 */
public class GateLeafBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<GateLeafBlock> CODEC = simpleCodec(GateLeafBlock::new);
    public static final BooleanProperty END = BooleanProperty.create("end");
    private static final VoxelShape ALONG_Z = Block.box(6, 0, 0, 10, 24, 16), ALONG_X = Block.box(0, 0, 6, 16, 24, 10);
    private static final VoxelShape OUTLINE_Z = Block.box(7, 0, 0, 9, 16, 16), OUTLINE_X = Block.box(0, 0, 7, 16, 16, 9);

    public GateLeafBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(END, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, END);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? OUTLINE_Z : OUTLINE_X;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG_Z : ALONG_X;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos drive = SlidingGateBlock.driveOf(level, pos);
        if (drive == null) return InteractionResult.PASS;
        return level.getBlockState(drive).useWithoutItem(level, player, hit.withPosition(drive));
    }
}
