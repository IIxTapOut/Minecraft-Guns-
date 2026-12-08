package de.modernarms.world;

import de.modernarms.block.BarbedWireBlock;
import de.modernarms.fob.ChainLinkFenceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A line of sight or of flight that goes through wire mesh: the chain-link fence and the barbed wire stop a man but
 * not a bullet, a shell or the eye. Everything else solid blocks it as usual.
 */
public class SeeThroughClip extends ClipContext {
    public SeeThroughClip(Vec3 from, Vec3 to, Entity entity) {
        this(from, to, Fluid.NONE, entity);
    }

    public SeeThroughClip(Vec3 from, Vec3 to, Fluid fluid, Entity entity) {
        super(from, to, Block.COLLIDER, fluid, entity);
    }

    /** Wire mesh: no obstacle for anything that flies. */
    public static boolean mesh(BlockState s) {
        return s.getBlock() instanceof ChainLinkFenceBlock || s.getBlock() instanceof BarbedWireBlock;
    }

    @Override
    public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
        return mesh(state) ? Shapes.empty() : super.getBlockShape(state, level, pos);
    }
}
