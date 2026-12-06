package de.modernarms.vehicle;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Where the server looks from for a player: the drone they fly from a terminal, or themselves. The chunks, entities,
 * particles, explosions and sounds a player is sent are picked by this point (see the mixins in
 * {@code de.modernarms.mixin}), so a drone can be flown far beyond the player's own view distance.
 */
public final class DroneView {
    private DroneView() {}

    public static boolean remote(ServerPlayer p) {
        VehicleEntity d = VehicleEntity.droneOf(p);
        return d != null && d.level() == p.level();
    }

    public static Vec3 pos(ServerPlayer p) {
        VehicleEntity d = VehicleEntity.droneOf(p);
        return d != null && d.level() == p.level() ? d.cameraPos() : p.position();
    }

    public static ChunkPos chunk(ServerPlayer p) {
        VehicleEntity d = VehicleEntity.droneOf(p);
        return d != null && d.level() == p.level() ? d.chunkPosition() : p.chunkPosition();
    }
}
