package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> shooter: a shot was fired, apply camera recoil. */
public record RecoilPayload(float pitch, float yaw) implements CustomPacketPayload {
    public static final Type<RecoilPayload> TYPE = new Type<>(ModernArms.id("recoil"));
    public static final StreamCodec<ByteBuf, RecoilPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, RecoilPayload::pitch,
            ByteBufCodecs.FLOAT, RecoilPayload::yaw,
            RecoilPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
