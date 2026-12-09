package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The quick attachment menu: an order to fit or take off one attachment, and the hand work it starts. */
public final class AttachPayloads {
    private AttachPayloads() {}

    /** Client to server: fit (install) or take off this attachment on the gun in hand; "*" takes off all of them. */
    public record Order(String attachment, boolean install) implements CustomPacketPayload {
        public static final Type<Order> TYPE = new Type<>(ModernArms.id("attach_order"));
        public static final StreamCodec<ByteBuf, Order> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Order::attachment, ByteBufCodecs.BOOL, Order::install, Order::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: the hands are at it for this many ticks (0: stopped), so the view can show it. */
    public record Work(int ticks, String attachment, boolean install) implements CustomPacketPayload {
        public static final Type<Work> TYPE = new Type<>(ModernArms.id("attach_work"));
        public static final StreamCodec<ByteBuf, Work> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Work::ticks, ByteBufCodecs.STRING_UTF8, Work::attachment, ByteBufCodecs.BOOL, Work::install, Work::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
