package de.modernarms.mixin;

import de.modernarms.client.InfantryClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaning round a corner: the first-person eye slides sideways with the body (never into a wall); the showroom camera. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private Vec3 position;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    private boolean detached;

    /** The configurator's and the build preview's camera: away from the player, circling what is shown. */
    @Inject(method = "setup", at = @At("TAIL"))
    private void modernarms$showroom(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float pt, CallbackInfo ci) {
        if (entity != net.minecraft.client.Minecraft.getInstance().player) return;
        float[] v = de.modernarms.client.ui.ShowroomCamera.view(entity.getEyePosition(pt), entity.getViewYRot(pt), entity.getViewXRot(pt), pt);
        if (v == null) return;
        setRotation(v[3], v[4]);
        setPosition(new Vec3(v[0], v[1], v[2]));
        this.detached = true;
    }

    @Inject(method = "setup", at = @At("TAIL"))
    private void modernarms$lean(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float pt, CallbackInfo ci) {
        if (detached || de.modernarms.client.ui.ShowroomCamera.away() || !(entity instanceof Player p)
                || p != net.minecraft.client.Minecraft.getInstance().player) return;
        Vec3 off = InfantryClient.cameraOffset(p, pt);
        if (off != Vec3.ZERO) setPosition(position.add(off));
    }
}
