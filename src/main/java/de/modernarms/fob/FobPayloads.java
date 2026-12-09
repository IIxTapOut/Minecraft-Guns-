package de.modernarms.fob;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The build menu on the situation table: the state of the base goes to the client, a build order comes back. */
public final class FobPayloads {
    private FobPayloads() {}

    /**
     * Server to client: open (or refresh) the build menu at the table. data: founded, busy, baseY, and "b", a list of
     * buildings {id, name, state (0 built, 1 can be built, 2 needs another first, 3 planned), cost: [{item, n}]}.
     */
    public record Menu(BlockPos table, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Menu> TYPE = new Type<>(ModernArms.id("fob_menu"));
        public static final StreamCodec<ByteBuf, Menu> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Menu::table, ByteBufCodecs.COMPOUND_TAG, Menu::data, Menu::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: show me this building where it would stand (the build preview). */
    public record PreviewRequest(BlockPos table, String id) implements CustomPacketPayload {
        public static final Type<PreviewRequest> TYPE = new Type<>(ModernArms.id("fob_preview_request"));
        public static final StreamCodec<ByteBuf, PreviewRequest> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, PreviewRequest::table, ByteBufCodecs.STRING_UTF8, PreviewRequest::id, PreviewRequest::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server to client: the blocks of a building that are not standing yet, as a hologram. {@code blocks} holds two
     * ints per block: the position relative to {@code min} (x | y << 10 | z << 20) and the block state id.
     */
    public record Preview(BlockPos table, String id, BlockPos min, int[] blocks) implements CustomPacketPayload {
        public static final Type<Preview> TYPE = new Type<>(ModernArms.id("fob_preview"));
        public static final StreamCodec<net.minecraft.network.FriendlyByteBuf, Preview> CODEC = StreamCodec.of(
                (buf, v) -> {
                    buf.writeBlockPos(v.table);
                    buf.writeUtf(v.id);
                    buf.writeBlockPos(v.min);
                    buf.writeVarIntArray(v.blocks);
                },
                buf -> new Preview(buf.readBlockPos(), buf.readUtf(), buf.readBlockPos(), buf.readVarIntArray()));

        public static int pack(int x, int y, int z) {
            return x | y << 10 | z << 20;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: build this building (paid from the inventory). */
    public record Build(BlockPos table, String id) implements CustomPacketPayload {
        public static final Type<Build> TYPE = new Type<>(ModernArms.id("fob_build"));
        public static final StreamCodec<ByteBuf, Build> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Build::table, ByteBufCodecs.STRING_UTF8, Build::id, Build::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
