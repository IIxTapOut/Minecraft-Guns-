package de.modernarms.record;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** The record book and the guide between server and client. */
public final class RecordPayloads {
    private RecordPayloads() {}

    /** Client to server: "open" the record book, "guide" shows or hides the guide. */
    public record Request(String action) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ModernArms.id("record_request"));
        public static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Request::action, Request::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: the record, to show in the book. */
    public record View(CompoundTag data) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ModernArms.id("record_view"));
        public static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, View::data, View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: where the guide stands (for the corner of the screen). */
    public record GuideSync(CompoundTag data) implements CustomPacketPayload {
        public static final Type<GuideSync> TYPE = new Type<>(ModernArms.id("guide_sync"));
        public static final StreamCodec<ByteBuf, GuideSync> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, GuideSync::data, GuideSync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void handle(ServerPlayer p, Request r) {
        if ("guide".equals(r.action())) Guide.toggle(p);
        de.modernarms.network.ModNetwork.sendTo(p, new View(ServiceRecord.view(p)));
    }
}
