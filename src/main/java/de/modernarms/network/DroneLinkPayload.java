package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: the player now flies this drone from a terminal (entity id), or no longer (-1). */
public record DroneLinkPayload(int drone) implements CustomPacketPayload {
    public static final Type<DroneLinkPayload> TYPE = new Type<>(ModernArms.id("drone_link"));
    public static final StreamCodec<ByteBuf, DroneLinkPayload> CODEC = ByteBufCodecs.VAR_INT.map(DroneLinkPayload::new, DroneLinkPayload::drone)
            .cast();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
