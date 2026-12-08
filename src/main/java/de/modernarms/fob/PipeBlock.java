package de.modernarms.fob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Steel pipe for the pipe racks of the refinery: a round run along its axis, flanged at the ends. */
public class PipeBlock extends RotatedPillarBlock {
    private static final VoxelShape X = Block.box(0, 5, 5, 16, 11, 11), Y = Block.box(5, 0, 5, 11, 16, 11),
            Z = Block.box(5, 5, 0, 11, 11, 16);

    public PipeBlock(Properties p) {
        super(p);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (s.getValue(AXIS)) {
            case X -> X;
            case Y -> Y;
            case Z -> Z;
        };
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s, BlockGetter level, BlockPos pos) {
        return true;
    }

    static Direction.Axis axis(BlockState s) {
        return s.getValue(AXIS);
    }
}
