package de.modernarms.map;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Something drawn on the military map: what it is, where, which way it faces (degrees, entities only), and a name for
 * places that have one ("translation.key|suffix", put together on the client; empty: the kind's own name).
 */
public record MapMarker(Kind kind, int x, int z, float yaw, String label) {
    public MapMarker(Kind kind, int x, int z, float yaw) {
        this(kind, x, z, yaw, "");
    }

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
        MISSION,
        /** Enemy sites found by coming near them (or flying the drone over), and the same once nobody holds them. */
        CAMP, CAMP_CLEARED, CHECKPOINT, CHECKPOINT_CLEARED, BUNKER, BUNKER_CLEARED,
        /** The player's base, and the outposts (working, being built, lost). */
        HQ, OUTPOST, OUTPOST_BUILDING, OUTPOST_LOST,
        /** A mercenary base found by reconnaissance from the base or an outpost (where its ground is, not yet its post). */
        BASE_SPOTTED,
        /** A village that stands by you. */
        VILLAGE_ALLY,
        /** Where a mercenary commander was last reported (roughly, a circle); where he is (seen). */
        HVT_AREA, HVT,
        /** The search area of a weapons cache (from a note); something happening out in the land; a wreck on the sea bed. */
        CACHE_AREA, EVENT, WRECK,
        /** An abandoned military installation, and one whose vault has been opened. */
        RUIN, RUIN_EXPLORED,
        /** The base of a great power (its nation in the label: "map.modernarms.nation_base_ID|"). */
        NATION_BASE;

        /** A place one can go to (the map snaps its target onto it). */
        public boolean site() {
            return ordinal() >= FLAG_NEUTRAL.ordinal() && this != TARGET && this != MISSION;
        }

        /** Found by coming near: a structure, no block that reports in. */
        public boolean discovered() {
            return ordinal() >= CAMP.ordinal() && ordinal() <= BUNKER_CLEARED.ordinal() || this == BASE_SPOTTED || this == VILLAGE_ALLY
                    || this == RUIN || this == RUIN_EXPLORED;
        }

        public boolean cleared() {
            return this == CAMP_CLEARED || this == CHECKPOINT_CLEARED || this == BUNKER_CLEARED;
        }

        public Kind clearedTo(boolean cleared) {
            return switch (this) {
                case CAMP, CAMP_CLEARED -> cleared ? CAMP_CLEARED : CAMP;
                case CHECKPOINT, CHECKPOINT_CLEARED -> cleared ? CHECKPOINT_CLEARED : CHECKPOINT;
                case BUNKER, BUNKER_CLEARED -> cleared ? BUNKER_CLEARED : BUNKER;
                default -> this;
            };
        }

        public boolean entity() {
            return ordinal() <= ENEMY_VEHICLE.ordinal();
        }
    }

    public static final StreamCodec<ByteBuf, MapMarker> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Kind.values()[Math.floorMod(i, Kind.values().length)], Kind::ordinal), MapMarker::kind,
            ByteBufCodecs.VAR_INT, MapMarker::x,
            ByteBufCodecs.VAR_INT, MapMarker::z,
            ByteBufCodecs.FLOAT, MapMarker::yaw,
            ByteBufCodecs.STRING_UTF8, MapMarker::label,
            MapMarker::new);
}
