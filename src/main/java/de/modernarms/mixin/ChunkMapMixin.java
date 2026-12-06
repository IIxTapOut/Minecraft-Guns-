package de.modernarms.mixin;

import de.modernarms.vehicle.DroneView;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The chunks a player is sent are centred on the drone they fly, not on themselves. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Redirect(method = "updateChunkTracking", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"))
    private ChunkPos modernarms$viewCentre(ServerPlayer player) {
        return DroneView.chunk(player);
    }
}
