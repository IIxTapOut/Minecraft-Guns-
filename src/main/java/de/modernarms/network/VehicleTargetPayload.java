package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.vehicle.VehicleEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The gunner picked a target point on the map view (artillery): fire control lays the launcher on it. */
public record VehicleTargetPayload(boolean active, double x, double y, double z) implements CustomPacketPayload {
    public static final Type<VehicleTargetPayload> TYPE = new Type<>(ModernArms.id("vehicle_target"));
    public static final StreamCodec<ByteBuf, VehicleTargetPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, VehicleTargetPayload::active,
            ByteBufCodecs.DOUBLE, VehicleTargetPayload::x,
            ByteBufCodecs.DOUBLE, VehicleTargetPayload::y,
            ByteBufCodecs.DOUBLE, VehicleTargetPayload::z,
            VehicleTargetPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerPlayer sp, VehicleTargetPayload p) {
        if (!(sp.getVehicle() instanceof VehicleEntity v) || v.gunner() != sp) return;
        if (!p.active() || !Double.isFinite(p.x()) || !Double.isFinite(p.y()) || !Double.isFinite(p.z())) {
            v.designate(null);
            return;
        }
        if (Math.hypot(p.x() - v.getX(), p.z() - v.getZ()) > VehicleEntity.MAP_RANGE) return;
        // the ground there as the server knows it (the client may not have that far out loaded)
        int y = sp.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                net.minecraft.util.Mth.floor(p.x()), net.minecraft.util.Mth.floor(p.z()));
        v.designate(new Vec3(p.x(), y, p.z()));
    }
}
