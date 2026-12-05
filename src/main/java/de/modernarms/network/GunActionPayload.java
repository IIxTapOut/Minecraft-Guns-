package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server input. */
public record GunActionPayload(Action action, boolean state) implements CustomPacketPayload {
    public enum Action { TRIGGER, AIM, RELOAD, FIRE_MODE, STRIP_ATTACHMENTS, AMMO_TYPE, FLASHLIGHT }

    public static final Type<GunActionPayload> TYPE = new Type<>(ModernArms.id("gun_action"));
    public static final StreamCodec<ByteBuf, GunActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[Math.max(0, Math.min(Action.values().length - 1, i))], Action::ordinal),
            GunActionPayload::action,
            ByteBufCodecs.BOOL, GunActionPayload::state,
            GunActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
