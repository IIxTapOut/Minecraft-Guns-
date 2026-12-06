package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.gear.GearEvents;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Client -> server: flip the night vision goggles, mark what the binoculars look at. */
public record GearActionPayload(Action action) implements CustomPacketPayload {
    public enum Action { TOGGLE_NVG, MARK }

    public static final Type<GearActionPayload> TYPE = new Type<>(ModernArms.id("gear_action"));
    public static final StreamCodec<ByteBuf, GearActionPayload> CODEC = ByteBufCodecs.VAR_INT.map(
            i -> new GearActionPayload(Action.values()[Math.max(0, Math.min(Action.values().length - 1, i))]), p -> p.action().ordinal());

    public static void handle(ServerPlayer sp, GearActionPayload p) {
        switch (p.action()) {
            case TOGGLE_NVG -> GearEvents.toggleNvg(sp);
            case MARK -> GearEvents.mark(sp);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
