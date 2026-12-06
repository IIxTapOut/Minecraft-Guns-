package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.vehicle.VehicleEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Crew input that is not movement (driver or gunner): trigger, weapon switch, searchlight, smoke - and crashes, which only the driver's client sees. */
public record VehicleActionPayload(Action action, boolean state, float value) implements CustomPacketPayload {
    public enum Action { FIRE, SWITCH_WEAPON, LIGHT, CRASH, SMOKE, ABILITY, THROTTLE }

    public VehicleActionPayload(Action action, boolean state) {
        this(action, state, 0f);
    }

    public static final Type<VehicleActionPayload> TYPE = new Type<>(ModernArms.id("vehicle_action"));
    public static final StreamCodec<ByteBuf, VehicleActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.max(0, Math.min(Action.values().length - 1, i))], Action::ordinal),
            VehicleActionPayload::action,
            ByteBufCodecs.BOOL, VehicleActionPayload::state,
            ByteBufCodecs.FLOAT, VehicleActionPayload::value,
            VehicleActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerPlayer sp, VehicleActionPayload p) {
        // aboard, or at the terminal of a drone
        VehicleEntity v = sp.getVehicle() instanceof VehicleEntity ve ? ve : VehicleEntity.droneOf(sp);
        if (v == null) return;
        boolean remote = !(sp.getVehicle() instanceof VehicleEntity);
        boolean driver = remote || v.getControllingPassenger() == sp;
        boolean gunner = !remote && v.gunnerSeatOccupant() == sp;
        if (!driver && !gunner) return;
        switch (p.action()) {
            case FIRE -> v.setFiring(sp, p.state());
            case SWITCH_WEAPON -> v.cycleWeapon(sp);
            case LIGHT -> {
                if (driver) v.toggleLight(sp);
            }
            case SMOKE -> v.launchSmoke(sp);
            case ABILITY -> v.ability(sp, gunner && v.crewed());
            case CRASH -> {
                if (driver && Float.isFinite(p.value()) && p.value() > 0.3f) v.crash(p.value());
            }
            case THROTTLE -> {
                if (driver) v.reportThrottle(p.value());
            }
        }
    }
}
