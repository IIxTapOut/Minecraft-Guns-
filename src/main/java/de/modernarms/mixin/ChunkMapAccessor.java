package de.modernarms.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Re-centres a player's chunk view (when their drone moves on, or the link ends). */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    @Invoker("updateChunkTracking")
    void modernarms$updateChunkTracking(ServerPlayer player);

    @Invoker("isChunkTracked")
    boolean modernarms$isChunkTracked(ServerPlayer player, int x, int z);
}
