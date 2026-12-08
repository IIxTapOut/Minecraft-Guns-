package de.modernarms.silo;

import de.modernarms.ModernArms;
import de.modernarms.map.MapIntel;
import de.modernarms.network.MapPayloads;
import de.modernarms.network.ModNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * The fire control at the launch console: the server sends the state of the silo (and what the map knows), the
 * client asks for it again, launches, or calls a launch off.
 */
public final class SiloPayloads {
    private SiloPayloads() {}

    /** How close the player has to stand to the console to work it. */
    public static final double REACH = 8;

    /**
     * Server to client: open (or refresh) the fire control. data: found, loaded, phase, door (0 shut, 1 moving,
     * 2 open), sx/sz (the silo), tx/tz (the target of the launch under way), min/max (range), diesel.
     */
    public record State(BlockPos console, CompoundTag data) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(ModernArms.id("silo_state"));
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, State::console, ByteBufCodecs.COMPOUND_TAG, State::data, State::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: action 0 ask for the state, 1 launch at x/z, 2 call the launch off. */
    public record Order(BlockPos console, int action, int x, int z) implements CustomPacketPayload {
        public static final Type<Order> TYPE = new Type<>(ModernArms.id("silo_order"));
        public static final StreamCodec<ByteBuf, Order> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Order::console, ByteBufCodecs.VAR_INT, Order::action, ByteBufCodecs.VAR_INT, Order::x,
                ByteBufCodecs.VAR_INT, Order::z, Order::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Opens the fire control for a player at the console: the map's markers first, then the silo's state. */
    public static void open(ServerPlayer sp, BlockPos console) {
        ModNetwork.sendTo(sp, new MapPayloads.Intel(MapIntel.markersFor(sp)));
        ModNetwork.sendTo(sp, new State(console, state(sp, console)));
    }

    static CompoundTag state(ServerPlayer sp, BlockPos console) {
        CompoundTag t = new CompoundTag();
        SiloBlockEntity s = SiloBlockEntity.near(sp.level(), console);
        t.putBoolean("found", s != null);
        t.putInt("min", SiloBlockEntity.MIN_RANGE);
        t.putInt("max", SiloBlockEntity.MAX_RANGE);
        t.putDouble("diesel", SiloBlockEntity.DIESEL);
        if (s == null) return t;
        t.putBoolean("loaded", s.loaded());
        t.putString("phase", s.phase().name());
        SiloHatchBlockEntity door = s.door();
        t.putInt("door", door == null ? -1 : door.isOpen() ? 2 : door.isShut() ? 0 : 1);
        t.putInt("sx", s.getBlockPos().getX());
        t.putInt("sz", s.getBlockPos().getZ());
        t.putInt("tx", s.targetX());
        t.putInt("tz", s.targetZ());
        return t;
    }

    public static void handle(ServerPlayer sp, Order o) {
        if (sp.position().distanceToSqr(o.console().getCenter()) > REACH * REACH
                || !(sp.level().getBlockState(o.console()).getBlock() instanceof LaunchConsoleBlock)) return;
        SiloBlockEntity s = SiloBlockEntity.near(sp.level(), o.console());
        if (s != null && o.action() == 1) {
            String err = s.launch(sp, o.x(), o.z());
            if (err != null)
                sp.displayClientMessage(Component.translatable("message.modernarms.silo." + err).withStyle(ChatFormatting.RED), false);
            else
                sp.displayClientMessage(Component.translatable("message.modernarms.silo.sequence", o.x(), o.z())
                        .withStyle(ChatFormatting.GOLD), false);
        } else if (s != null && o.action() == 2) {
            if (s.abort())
                sp.displayClientMessage(Component.translatable("message.modernarms.silo.aborted").withStyle(ChatFormatting.YELLOW), false);
        }
        ModNetwork.sendTo(sp, new State(o.console(), state(sp, o.console())));
    }
}
