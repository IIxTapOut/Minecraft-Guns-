package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.vehicle.VehicleEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

/**
 * Client to server, every tick while flying a drone: the operator's keys (or that they let go of the controls) and
 * where the camera looks. The look has to travel here because the game only reports the player's own rotation while
 * the player is the camera; the missiles and the sensor ball follow it.
 */
public record DroneInputPayload(float forward, float steer, float yaw, float pitch, byte keys) implements CustomPacketPayload {
    public static final Type<DroneInputPayload> TYPE = new Type<>(ModernArms.id("drone_input"));
    public static final StreamCodec<ByteBuf, DroneInputPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, DroneInputPayload::forward,
            ByteBufCodecs.FLOAT, DroneInputPayload::steer,
            ByteBufCodecs.FLOAT, DroneInputPayload::yaw,
            ByteBufCodecs.FLOAT, DroneInputPayload::pitch,
            ByteBufCodecs.BYTE, DroneInputPayload::keys,
            DroneInputPayload::new);

    private static final int UP = 1, DOWN = 2, EXIT = 4;

    public DroneInputPayload(float forward, float steer, float yaw, float pitch, boolean up, boolean down, boolean exit) {
        this(forward, steer, yaw, pitch, (byte) ((up ? UP : 0) | (down ? DOWN : 0) | (exit ? EXIT : 0)));
    }

    public boolean up() { return (keys & UP) != 0; }
    public boolean down() { return (keys & DOWN) != 0; }
    public boolean exit() { return (keys & EXIT) != 0; }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerPlayer sp, DroneInputPayload p) {
        VehicleEntity d = VehicleEntity.droneOf(sp);
        if (d == null) return;
        if (p.exit()) {
            d.disconnect("exit");
            return;
        }
        if (Float.isFinite(p.yaw()) && Float.isFinite(p.pitch())) {
            sp.setYRot(Mth.wrapDegrees(p.yaw()));
            sp.setXRot(Mth.clamp(p.pitch(), -90f, 90f));
            sp.setYHeadRot(sp.getYRot());
        }
        if (Float.isFinite(p.forward()) && Float.isFinite(p.steer())) d.remoteInput(p.forward(), p.steer(), p.up(), p.down());
    }
}
