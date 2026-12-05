package de.modernarms.vehicle;

/**
 * Fire control for the rocket launcher: the artillery rocket flies a fixed, repeatable arc (the same steps as
 * {@link ShellEntity#tick()}: motor boost, move, air drag, gravity), so the launcher can work out the elevation that
 * puts it down on the point the driver is looking at.
 */
public final class Artillery {
    /** Launch speed and motor thrust in blocks per tick, burn time in ticks, gravity per tick. */
    public static final double SPEED = 2.0, BOOST = 0.15, GRAVITY = 0.03;
    public static final int BURN = 15;
    /** Lowest elevation the launcher fires at, and the elevation that gives the longest range. */
    public static final double MIN_ELEVATION = 0.0, MAX_ELEVATION = 40.0;
    private static final double DRAG = 0.99;

    private Artillery() {}

    /**
     * Horizontal distance at which a rocket launched at the given elevation (degrees) comes back down to the height
     * {@code dy} (relative to the launch point), or -1 if it never does within its flight time.
     */
    public static double range(double elevation, double dy) {
        double r = Math.toRadians(elevation);
        double vx = SPEED * Math.cos(r), vy = SPEED * Math.sin(r), x = 0, y = 0;
        for (int life = 0; life < 400; life++) {
            if (life < BURN) {
                double s = Math.sqrt(vx * vx + vy * vy);
                double f = (s + BOOST) / s;
                vx *= f;
                vy *= f;
            }
            double nx = x + vx, ny = y + vy;
            // (coming down through the target height - a rocket that never climbed above it never gets there)
            if (vy < 0 && y > dy && ny <= dy) return x + (nx - x) * (y - dy) / (y - ny);
            x = nx;
            y = ny;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
        }
        return -1;
    }

    /** Ticks a rocket launched at this elevation is in the air until it comes down to height {@code dy}. */
    public static int flightTicks(double elevation, double dy) {
        double r = Math.toRadians(elevation);
        double vx = SPEED * Math.cos(r), vy = SPEED * Math.sin(r), y = 0;
        for (int life = 0; life < 400; life++) {
            if (life < BURN) {
                double s = Math.sqrt(vx * vx + vy * vy);
                double f = (s + BOOST) / s;
                vx *= f;
                vy *= f;
            }
            double ny = y + vy;
            if (vy < 0 && y > dy && ny <= dy) return life + 1;
            y = ny;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
        }
        return -1;
    }

    /** Where the rocket is after the given number of ticks: {horizontal distance, height} from the launch point. */
    public static double[] position(double elevation, int ticks) {
        double r = Math.toRadians(elevation);
        double vx = SPEED * Math.cos(r), vy = SPEED * Math.sin(r), x = 0, y = 0;
        for (int life = 0; life < ticks; life++) {
            if (life < BURN) {
                double s = Math.sqrt(vx * vx + vy * vy);
                double f = (s + BOOST) / s;
                vx *= f;
                vy *= f;
            }
            x += vx;
            y += vy;
            vx *= DRAG;
            vy = vy * DRAG - GRAVITY;
        }
        return new double[]{x, y};
    }

    /** Longest reach (blocks) for a target at height {@code dy}. */
    public static double maxRange(double dy) {
        return range(MAX_ELEVATION, dy);
    }

    /**
     * Low-arc elevation in degrees that brings the rocket down {@code dist} blocks away at height {@code dy}.
     * Returns {@link Double#NaN} beyond the maximum range and {@link #MIN_ELEVATION} for targets that are too close
     * (the rockets will overshoot those).
     */
    public static double solve(double dist, double dy) {
        return solve(dist, dy, MIN_ELEVATION);
    }

    /** As {@link #solve(double, double)}, with a higher lowest elevation (firing over the cab). */
    public static double solve(double dist, double dy, double minElevation) {
        double lo = minElevation, hi = MAX_ELEVATION;
        if (range(hi, dy) < dist) return Double.NaN;
        if (range(lo, dy) >= dist) return lo;
        double floor = lo;
        for (int i = 0; i < 22; i++) {
            double mid = (lo + hi) * 0.5;
            if (range(mid, dy) < dist) lo = mid;
            else hi = mid;
        }
        // a target above the launcher that the low arc only reaches on its way up cannot be lobbed onto
        return Math.abs(range(hi, dy) - dist) < 1.0 ? hi : floor;
    }

    /** Whether a target at this distance is closer than the rockets can come down. */
    public static boolean tooClose(double dist, double dy) {
        return tooClose(dist, dy, MIN_ELEVATION);
    }

    public static boolean tooClose(double dist, double dy, double minElevation) {
        double e = solve(dist, dy, minElevation);
        return !Double.isNaN(e) && Math.abs(range(e, dy) - dist) > 4;
    }
}
