package de.modernarms.mixin;

import de.modernarms.vehicle.DroneView;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Sounds and level events near a player's drone reach them. */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Redirect(method = "broadcast", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getX()D"))
    private double modernarms$x(ServerPlayer p) {
        return DroneView.remote(p) ? DroneView.pos(p).x : p.getX();
    }

    @Redirect(method = "broadcast", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getY()D"))
    private double modernarms$y(ServerPlayer p) {
        return DroneView.remote(p) ? DroneView.pos(p).y : p.getY();
    }

    @Redirect(method = "broadcast", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getZ()D"))
    private double modernarms$z(ServerPlayer p) {
        return DroneView.remote(p) ? DroneView.pos(p).z : p.getZ();
    }
}
