package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.vehicle.VehicleEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The commander aboard tells the soldier at the wheel what to do: drive (or fly) to a point, stop (a helicopter lands,
 * an aeroplane circles where it is), or swap seats with them.
 */
public record CrewOrderPayload(Action action, double x, double y, double z) implements CustomPacketPayload {
    public enum Action { DRIVE, HALT, SWAP }

    public static final Type<CrewOrderPayload> TYPE = new Type<>(ModernArms.id("crew_order"));
    public static final StreamCodec<ByteBuf, CrewOrderPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.max(0, Math.min(Action.values().length - 1, i))], Action::ordinal),
            CrewOrderPayload::action,
            ByteBufCodecs.DOUBLE, CrewOrderPayload::x,
            ByteBufCodecs.DOUBLE, CrewOrderPayload::y,
            ByteBufCodecs.DOUBLE, CrewOrderPayload::z,
            CrewOrderPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerPlayer sp, CrewOrderPayload p) {
        if (!(sp.getVehicle() instanceof VehicleEntity v)) return;
        Vec3 at = new Vec3(p.x(), p.y(), p.z());
        if (!Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z)) return;
        v.crewOrder(sp, p.action(), at);
    }
}
