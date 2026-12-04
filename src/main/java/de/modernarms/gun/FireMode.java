package de.modernarms.gun;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public enum FireMode {
    SEMI("semi"), BURST("burst"), AUTO("auto");

    public static final Codec<FireMode> CODEC = Codec.STRING.xmap(FireMode::byName, FireMode::id);
    public static final StreamCodec<ByteBuf, FireMode> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(i -> values()[Math.max(0, Math.min(values().length - 1, i))], FireMode::ordinal);

    private final String id;

    FireMode(String id) { this.id = id; }

    public String id() { return id; }

    public static FireMode byName(String name) {
        for (FireMode m : values()) if (m.id.equals(name)) return m;
        return SEMI;
    }
}
