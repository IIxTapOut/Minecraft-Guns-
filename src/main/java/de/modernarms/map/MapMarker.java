package de.modernarms.map;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Something drawn on the military map: what it is, where, which way it faces (degrees, entities only). */
public record MapMarker(Kind kind, int x, int z, float yaw) {
    public enum Kind {
        /** One of the player's own soldiers, on foot or crewing a vehicle. */
        SOLDIER,
        /** A vehicle the player or one of their soldiers is in. */
        VEHICLE,
        /** Another player on the same team. */
        TEAMMATE,
        /** The drone the player is flying from a terminal. */
        DRONE,
        /** A hostile marked by binoculars, radio, sensor mast or thermal sight (glowing). */
        ENEMY,
        /** A spotted enemy vehicle. */
        ENEMY_VEHICLE,
        FLAG_NEUTRAL, FLAG_PLAYERS, FLAG_MERCENARIES,
        /** A mercenary base still held, and one taken. */
        BASE, BASE_TAKEN,
        /** The target point the player set on the map. */
        TARGET,
        /** Where the mission taken on at the situation table leads. */
        MISSION;

        public boolean entity() {
            return ordinal() <= ENEMY_VEHICLE.ordinal();
        }
    }

    public static final StreamCodec<ByteBuf, MapMarker> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Kind.values()[Math.floorMod(i, Kind.values().length)], Kind::ordinal), MapMarker::kind,
            ByteBufCodecs.VAR_INT, MapMarker::x,
            ByteBufCodecs.VAR_INT, MapMarker::z,
            ByteBufCodecs.FLOAT, MapMarker::yaw,
            MapMarker::new);
}
