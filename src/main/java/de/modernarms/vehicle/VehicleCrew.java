package de.modernarms.vehicle;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * A computer-controlled crew member that can drive or fly a vehicle from its first seat (a soldier, a mercenary). The
 * vehicle asks it every tick where to go; {@link AutoDriver} works the controls.
 */
public interface VehicleCrew {
    /**
     * Where the vehicle this crew member drives should go.
     *
     * @return null to stop where it is (aloft: a helicopter hovers, an aeroplane circles)
     */
    @Nullable
    DriveGoal driveGoal(VehicleEntity v);

    /** Someone on this crew member's side: the vehicle waits for them instead of running them down. */
    default boolean friendly(Entity e) {
        return false;
    }

    /** Takes orders from this player (their own soldier). */
    default boolean commandedBy(Player p) {
        return false;
    }

    /**
     * The commander aboard sends the vehicle somewhere.
     *
     * @param to the point, or null to stop here (a helicopter lands, an aeroplane circles)
     */
    default void orderDrive(VehicleEntity v, @Nullable Vec3 to) {}

    /** Called when this crew member has just taken the driver's seat. */
    default void tookTheWheel(VehicleEntity v) {}

    /**
     * A place to drive to.
     *
     * @param at     the point
     * @param arrive how close counts as there (blocks, measured flat)
     * @param land   a helicopter sets down there instead of hovering over it
     * @param pass   a waypoint on a route: the vehicle keeps its speed instead of slowing down to stop there
     */
    record DriveGoal(Vec3 at, double arrive, boolean land, boolean pass) {
        public DriveGoal(Vec3 at, double arrive, boolean land) {
            this(at, arrive, land, false);
        }
    }
}
