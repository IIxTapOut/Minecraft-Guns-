package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A flashbang went off near the player: strength 0..1 (distance, line of sight and where they were looking). */
public record FlashPayload(float strength) implements CustomPacketPayload {
    public static final Type<FlashPayload> TYPE = new Type<>(ModernArms.id("flash"));
    public static final StreamCodec<ByteBuf, FlashPayload> CODEC = ByteBufCodecs.FLOAT.map(FlashPayload::new, FlashPayload::strength);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
