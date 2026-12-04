package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: reload started (total ticks) or ended (0). */
public record ReloadStatePayload(int totalTicks) implements CustomPacketPayload {
    public static final Type<ReloadStatePayload> TYPE = new Type<>(ModernArms.id("reload_state"));
    public static final StreamCodec<ByteBuf, ReloadStatePayload> CODEC =
            ByteBufCodecs.VAR_INT.map(ReloadStatePayload::new, ReloadStatePayload::totalTicks);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
