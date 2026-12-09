package de.modernarms.fob;

import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps track of the loudspeakers loaded (on the client: which one the music comes from; on the server: the chimes). */
public class LoudspeakerBlockEntity extends BlockEntity {
    public static final Set<BlockPos> CLIENT = ConcurrentHashMap.newKeySet(), SERVER = ConcurrentHashMap.newKeySet();

    public LoudspeakerBlockEntity(BlockPos pos, BlockState st) {
        super(ModBlocks.LOUDSPEAKER_BE.get(), pos, st);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        (level != null && level.isClientSide ? CLIENT : SERVER).add(worldPosition.immutable());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        (level != null && level.isClientSide ? CLIENT : SERVER).remove(worldPosition);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        (level != null && level.isClientSide ? CLIENT : SERVER).remove(worldPosition);
    }
}
