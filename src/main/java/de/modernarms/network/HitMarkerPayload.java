package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record HitMarkerPayload(boolean headshot, boolean kill) implements CustomPacketPayload {
    public static final Type<HitMarkerPayload> TYPE = new Type<>(ModernArms.id("hit_marker"));
    public static final StreamCodec<ByteBuf, HitMarkerPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, HitMarkerPayload::headshot,
            ByteBufCodecs.BOOL, HitMarkerPayload::kill,
            HitMarkerPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
