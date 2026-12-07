package de.modernarms.fob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * A chain-link gate leaf in a steel frame. A whole gate is a row of them (and two high): opening or closing one leaf
 * moves every leaf of the same gate, so a vehicle gate opens with a single click.
 */
public class ChainLinkGateBlock extends FenceGateBlock {
    private static final int MAX_LEAVES = 32;

    public ChainLinkGateBlock(Properties p) {
        super(p, SoundEvents.IRON_DOOR_OPEN, SoundEvents.IRON_DOOR_CLOSE);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        boolean open = !state.getValue(OPEN);
        if (!level.isClientSide) {
            setOpen(level, pos, open);
            level.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Opens or closes the whole gate the leaf at pos belongs to (nothing if there is no leaf). */
    public static void setOpen(Level level, BlockPos pos, boolean open) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChainLinkGateBlock self)) return;
        Direction along = state.getValue(FACING).getClockWise();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(pos);
        seen.add(pos);
        while (!todo.isEmpty() && seen.size() <= MAX_LEAVES) {
            BlockPos p = todo.poll();
            BlockState s = level.getBlockState(p);
            level.setBlock(p, s.setValue(OPEN, open), 10);
            for (BlockPos n : new BlockPos[]{p.relative(along), p.relative(along.getOpposite()), p.above(), p.below()}) {
                if (!seen.contains(n) && level.getBlockState(n).is(self)
                        && level.getBlockState(n).getValue(FACING).getAxis() == state.getValue(FACING).getAxis()) {
                    seen.add(n);
                    todo.add(n);
                }
            }
        }
        level.playSound(null, pos, open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS,
                1f, 0.7f + level.getRandom().nextFloat() * 0.1f);
    }

    public static boolean isOpen(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.getBlock() instanceof ChainLinkGateBlock && s.getValue(OPEN);
    }
}
