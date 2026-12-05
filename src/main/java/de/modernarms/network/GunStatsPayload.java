package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.HashMap;
import java.util.Map;

/** The server's data-pack gun stats (JSON per gun id), so clients show and predict the same values. */
public record GunStatsPayload(Map<String, String> json) implements CustomPacketPayload {
    public static final Type<GunStatsPayload> TYPE = new Type<>(ModernArms.id("gun_stats"));
    public static final StreamCodec<ByteBuf, GunStatsPayload> CODEC =
            ByteBufCodecs.map(HashMap<String, String>::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8, 256)
                    .map(GunStatsPayload::new, p -> new HashMap<>(p.json()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
