package de.modernarms.mixin;

import de.modernarms.vehicle.DroneView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Chunks waiting to be sent go out nearest first - nearest to the drone a player flies, not to where they stand at
 * the terminal (or the land right under the drone would come last).
 */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
    @Redirect(method = "sendNextChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private ChunkPos modernarms$sendOrderCentre(ServerPlayer player) {
        return DroneView.chunk(player);
    }
}
