package de.modernarms.network;

import de.modernarms.ModernArms;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.registry.ModItems;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** The military map: the client asks for what is known (and may set or clear its target point), the server answers. */
public final class MapPayloads {
    private MapPayloads() {}

    /** action 0: just ask; 1: set the target at x/z; 2: clear the target; 3: set the target on the place shown at x/z. */
    public record Request(int action, int x, int z) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ModernArms.id("map_request"));
        public static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Request::action, ByteBufCodecs.VAR_INT, Request::x, ByteBufCodecs.VAR_INT, Request::z, Request::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(ServerPlayer sp, Request r) {
            if (!carriesMap(sp)) return;
            if (r.action() == 1 && Math.hypot(r.x() - sp.getX(), r.z() - sp.getZ()) <= MapIntel.RANGE) MapIntel.setTarget(sp, new BlockPos(r.x(), 0, r.z()));
            else if (r.action() == 2) MapIntel.setTarget(sp, null);
            else if (r.action() == 3) {
                // onto a base, an outpost, a camp: its name goes with it, and it may lie beyond the map's reach
                var site = MapIntel.siteAt(sp, r.x(), r.z());
                if (site != null) MapIntel.setTarget(sp, new BlockPos(r.x(), 0, r.z()), site.label().isEmpty()
                        ? "map.modernarms." + site.kind().name().toLowerCase(java.util.Locale.ROOT) + "|" : site.label());
            }
            ModNetwork.sendTo(sp, new Intel(MapIntel.markersFor(sp)));
        }
    }

    public record Intel(List<MapMarker> markers) implements CustomPacketPayload {
        public static final Type<Intel> TYPE = new Type<>(ModernArms.id("map_intel"));
        public static final StreamCodec<ByteBuf, Intel> CODEC = MapMarker.CODEC.apply(ByteBufCodecs.list(4096)).map(Intel::new, Intel::markers);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static boolean carriesMap(net.minecraft.world.entity.player.Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.MILITARY_MAP.get())) return true;
        return de.modernarms.deco.MapTableBlock.near(p);
    }
}
