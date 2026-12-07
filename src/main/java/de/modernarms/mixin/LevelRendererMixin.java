package de.modernarms.mixin;

import de.modernarms.client.vehicle.DroneClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The block sections the client builds and draws are centred on the player; while a drone is flown from a terminal
 * they follow the drone instead, so the land under it is drawn however far it has flown.
 * <p>
 * Not applied next to Sodium or Embeddium (see {@link ModernArmsMixinPlugin}): they replace {@code setupRender} and
 * centre their sections on the camera themselves - and while flying the drone, the camera is the drone.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    private static Entity modernarms$centre(LocalPlayer player) {
        if (DroneClient.active()) {
            Entity cam = Minecraft.getInstance().getCameraEntity();
            if (cam != null && cam == DroneClient.drone()) return cam;
        }
        return player;
    }

    @Redirect(method = "setupRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"))
    private double modernarms$x(LocalPlayer player) {
        return modernarms$centre(player).getX();
    }

    @Redirect(method = "setupRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getY()D"))
    private double modernarms$y(LocalPlayer player) {
        return modernarms$centre(player).getY();
    }

    @Redirect(method = "setupRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"))
    private double modernarms$z(LocalPlayer player) {
        return modernarms$centre(player).getZ();
    }
}
