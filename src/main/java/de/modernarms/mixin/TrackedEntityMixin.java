package de.modernarms.mixin;

import de.modernarms.vehicle.DroneView;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Entities near a player's drone are sent to them (by distance from the drone); the drone itself always is. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackedEntityMixin {
    @Shadow
    @Final
    Entity entity;

    @Redirect(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 modernarms$viewPoint(ServerPlayer player) {
        return DroneView.pos(player);
    }

    /** The land under a fast drone may still be on its way to the operator: the drone they fly is not dropped meanwhile. */
    @Redirect(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"))
    private boolean modernarms$tracked(ChunkMap map, ServerPlayer player, int x, int z) {
        if (entity instanceof VehicleEntity v && VehicleEntity.droneOf(player) == v) return true;
        return ((ChunkMapAccessor) map).modernarms$isChunkTracked(player, x, z);
    }
}
