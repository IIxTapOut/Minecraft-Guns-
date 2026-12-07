package de.modernarms.infantry;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: how a player stands (lying flat, leaning left/right). */
public record StanceSyncPayload(int entity, boolean prone, byte lean) implements CustomPacketPayload {
    public static final Type<StanceSyncPayload> TYPE = new Type<>(ModernArms.id("stance_sync"));
    public static final StreamCodec<ByteBuf, StanceSyncPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StanceSyncPayload::entity,
            ByteBufCodecs.BOOL, StanceSyncPayload::prone,
            ByteBufCodecs.BYTE, StanceSyncPayload::lean,
            StanceSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
