package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Something blew up at x, y, z: the client draws the fire, smoke, dust and sparks (size about the blast power). */
public record ExplosionFxPayload(double x, double y, double z, float size) implements CustomPacketPayload {
    public static final Type<ExplosionFxPayload> TYPE = new Type<>(ModernArms.id("explosion_fx"));
    public static final StreamCodec<ByteBuf, ExplosionFxPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, ExplosionFxPayload::x, ByteBufCodecs.DOUBLE, ExplosionFxPayload::y,
            ByteBufCodecs.DOUBLE, ExplosionFxPayload::z, ByteBufCodecs.FLOAT, ExplosionFxPayload::size, ExplosionFxPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
