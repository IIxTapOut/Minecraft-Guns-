package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.nation.Diplomacy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** The diplomacy menu at the radio desk: what the server tells about the nations, what the player does. */
public final class NationPayloads {
    private NationPayloads() {}

    /**
     * One nation as the menu shows it: relation (-100..100), standing (0 war, 1 neutral, 2 ally), the base's stage
     * (0..7), whether it was found, how far and in which direction (degrees, 0 north, clockwise) it lies, which
     * nations it is at war with (bits by ordinal); for an ally its mission - "" none, "offer:<kind>" one to take on,
     * "active:<kind>" one under way - and what it pays.
     */
    public record Entry(int nation, int relation, int standing, int stage, boolean known, int dist, int bearing, int wars,
                        String mission, int reward) {
        public static final StreamCodec<ByteBuf, Entry> CODEC = new StreamCodec<>() {
            @Override
            public Entry decode(ByteBuf b) {
                return new Entry(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.BOOL.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                        ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.STRING_UTF8.decode(b),
                        ByteBufCodecs.VAR_INT.decode(b));
            }

            @Override
            public void encode(ByteBuf b, Entry e) {
                ByteBufCodecs.VAR_INT.encode(b, e.nation);
                ByteBufCodecs.VAR_INT.encode(b, e.relation);
                ByteBufCodecs.VAR_INT.encode(b, e.standing);
                ByteBufCodecs.VAR_INT.encode(b, e.stage);
                ByteBufCodecs.BOOL.encode(b, e.known);
                ByteBufCodecs.VAR_INT.encode(b, e.dist);
                ByteBufCodecs.VAR_INT.encode(b, e.bearing);
                ByteBufCodecs.VAR_INT.encode(b, e.wars);
                ByteBufCodecs.STRING_UTF8.encode(b, e.mission);
                ByteBufCodecs.VAR_INT.encode(b, e.reward);
            }
        };
    }

    /** Server to client: open (or refresh) the menu. */
    public record View(List<Entry> nations, int emeralds, boolean open) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ModernArms.id("nation_view"));
        public static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.composite(
                Entry.CODEC.apply(ByteBufCodecs.list(8)), View::nations, ByteBufCodecs.VAR_INT, View::emeralds, ByteBufCodecs.BOOL, View::open, View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: an act of diplomacy ({@link Diplomacy}'s actions) towards a nation. */
    public record Act(int nation, int action) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(ModernArms.id("nation_act"));
        public static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Act::nation, ByteBufCodecs.VAR_INT, Act::action, Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
