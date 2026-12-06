package de.modernarms.mixin;

import de.modernarms.vehicle.DroneView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Particles and explosions near a player's drone are shown to them. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Redirect(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos modernarms$particleViewPoint(ServerPlayer player) {
        return DroneView.remote(player) ? BlockPos.containing(DroneView.pos(player)) : player.blockPosition();
    }

    @Redirect(method = "explode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;distanceToSqr(DDD)D"))
    private double modernarms$explosionViewPoint(ServerPlayer player, double x, double y, double z) {
        return DroneView.remote(player) ? DroneView.pos(player).distanceToSqr(x, y, z) : player.distanceToSqr(x, y, z);
    }
}
