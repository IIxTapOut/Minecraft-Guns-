package de.modernarms.infantry;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: the stance the player wants (lie flat or not, lean -1/0/1). */
public record StancePayload(boolean prone, byte lean) implements CustomPacketPayload {
    public static final Type<StancePayload> TYPE = new Type<>(ModernArms.id("stance"));
    public static final StreamCodec<ByteBuf, StancePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StancePayload::prone,
            ByteBufCodecs.BYTE, StancePayload::lean,
            StancePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
