package de.modernarms.vehicle;

/**
 * Fire control for indirect fire: artillery rockets and mortar bombs fly a fixed, repeatable arc (the same steps as
 * {@link ShellEntity#tick()}: motor boost, move, air drag, gravity), so the launcher can work out the elevation that
 * puts the round down on the point the gunner is looking at.
 * <p>
 * The static methods are the rocket truck's (low arc, rocket motor); {@link #MORTAR} is the high-arc mortar.
 */
public final class Artillery {
    /** Launch speed and motor thrust in blocks per tick, burn time in ticks, gravity per tick. */
    public static final double SPEED = 2.0, BOOST = 0.15, GRAVITY = 0.03;
    public static final int BURN = 15;
    /** Lowest elevation the launcher fires at, and the elevation that gives the longest range. */
    public static final double MIN_ELEVATION = 0.0, MAX_ELEVATION = 40.0;
    private static final double DRAG = 0.99;

    /**
     * One kind of round and launcher. A low-arc profile goes further the higher it aims (up to {@code maxElevation});
     * a high-arc profile (the mortar) fires above 45 degrees, where steeper means shorter.
     */
    public record Profile(double speed, double boost, int burn, double gravity, double minElevation,
                          double maxElevation, boolean highArc) {

        public double range(double elevation, double dy) {
            double r = Math.toRadians(elevation);
            double vx = speed * Math.cos(r), vy = speed * Math.sin(r), x = 0, y = 0;
            for (int life = 0; life < 400; life++) {
                if (life < burn) {
                    double s = Math.sqrt(vx * vx + vy * vy);
                    double f = (s + boost) / s;
                    vx *= f;
                    vy *= f;
                }
                double nx = x + vx, ny = y + vy;
                // (coming down through the target height - a round that never climbed above it never gets there)
                if (vy < 0 && y > dy && ny <= dy) return x + (nx - x) * (y - dy) / (y - ny);
                x = nx;
                y = ny;
                vx *= DRAG;
                vy = vy * DRAG - gravity;
            }
            return -1;
        }

        public int flightTicks(double elevation, double dy) {
            double r = Math.toRadians(elevation);
            double vx = speed * Math.cos(r), vy = speed * Math.sin(r), y = 0;
            for (int life = 0; life < 400; life++) {
                if (life < burn) {
                    double s = Math.sqrt(vx * vx + vy * vy);
                    double f = (s + boost) / s;
                    vx *= f;
                    vy *= f;
                }
                double ny = y + vy;
                if (vy < 0 && y > dy && ny <= dy) return life + 1;
                y = ny;
                vx *= DRAG;
                vy = vy * DRAG - gravity;
            }
            return -1;
        }

        public double[] position(double elevation, int ticks) {
            double r = Math.toRadians(elevation);
            double vx = speed * Math.cos(r), vy = speed * Math.sin(r), x = 0, y = 0;
            for (int life = 0; life < ticks; life++) {
                if (life < burn) {
                    double s = Math.sqrt(vx * vx + vy * vy);
                    double f = (s + boost) / s;
                    vx *= f;
                    vy *= f;
                }
                x += vx;
                y += vy;
                vx *= DRAG;
                vy = vy * DRAG - gravity;
            }
            return new double[]{x, y};
        }

        /** Elevation that reaches furthest. */
        public double longestElevation() {
            return highArc ? minElevation : maxElevation;
        }

        public double maxRange(double dy) {
            return range(longestElevation(), dy);
        }

        /** Shortest distance the rounds can be brought down at (high arc only; a low arc reaches down to zero). */
        public double minRange(double dy) {
            return highArc ? Math.max(0, range(maxElevation, dy)) : 0;
        }

        /**
         * Elevation in degrees that brings the round down {@code dist} blocks away at height {@code dy}.
         * Returns {@link Double#NaN} beyond the maximum range; for targets that are too close the elevation that
         * comes nearest ({@link #tooClose} says so).
         */
        public double solve(double dist, double dy, double lowest) {
            if (highArc) {
                // range falls as the barrel rises: bisect between the longest reach and the steepest lob
                double lo = lowest, hi = maxElevation;
                if (range(lo, dy) < dist) return Double.NaN;
                if (range(hi, dy) >= dist) return hi;
                for (int i = 0; i < 22; i++) {
                    double mid = (lo + hi) * 0.5;
                    if (range(mid, dy) >= dist) lo = mid;
                    else hi = mid;
                }
                return lo;
            }
            double lo = lowest, hi = maxElevation;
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

        public double solve(double dist, double dy) {
            return solve(dist, dy, minElevation);
        }

        public boolean tooClose(double dist, double dy, double lowest) {
            double e = solve(dist, dy, lowest);
            return !Double.isNaN(e) && Math.abs(range(e, dy) - dist) > 4;
        }
    }

    /** 227 mm artillery rocket from the truck's pod. */
    public static final Profile ROCKET = new Profile(SPEED, BOOST, BURN, GRAVITY, MIN_ELEVATION, MAX_ELEVATION, false);
    /** 81 mm mortar bomb: no motor, lobbed between 45 and 85 degrees, about 15 to 110 blocks. */
    public static final double MORTAR_SPEED = 2.9, MORTAR_GRAVITY = 0.05;
    public static final Profile MORTAR = new Profile(MORTAR_SPEED, 0, 0, MORTAR_GRAVITY, 45.0, 85.0, true);

    /** 155 mm shell: no motor, a fast and flat round. Low-angle fire up to 32 degrees (about 320 blocks). */
    public static final double HOWITZER_SPEED = 5.0, HOWITZER_GRAVITY = 0.03;
    public static final Profile HOWITZER = new Profile(HOWITZER_SPEED, 0, 0, HOWITZER_GRAVITY, 0.0, 32.0, false);
    /** High-angle fire: 45 to 75 degrees, plunges onto targets behind cover, about 120 to 300 blocks. */
    public static final Profile HOWITZER_HIGH = new Profile(HOWITZER_SPEED, 0, 0, HOWITZER_GRAVITY, 45.0, 75.0, true);

    private Artillery() {}

    /** The ballistics a weapon fires with. */
    public static Profile of(VehicleWeapon w) {
        if (w.mortar()) return MORTAR;
        if (w == VehicleWeapon.HOWITZER) return HOWITZER;
        if (w == VehicleWeapon.HOWITZER_HIGH) return HOWITZER_HIGH;
        return ROCKET;
    }

    /**
     * Horizontal distance at which a rocket launched at the given elevation (degrees) comes back down to the height
     * {@code dy} (relative to the launch point), or -1 if it never does within its flight time.
     */
    public static double range(double elevation, double dy) {
        return ROCKET.range(elevation, dy);
    }

    /** Ticks a rocket launched at this elevation is in the air until it comes down to height {@code dy}. */
    public static int flightTicks(double elevation, double dy) {
        return ROCKET.flightTicks(elevation, dy);
    }

    /** Where the rocket is after the given number of ticks: {horizontal distance, height} from the launch point. */
    public static double[] position(double elevation, int ticks) {
        return ROCKET.position(elevation, ticks);
    }

    /** Longest reach (blocks) for a target at height {@code dy}. */
    public static double maxRange(double dy) {
        return ROCKET.maxRange(dy);
    }

    /**
     * Low-arc elevation in degrees that brings the rocket down {@code dist} blocks away at height {@code dy}.
     * Returns {@link Double#NaN} beyond the maximum range and {@link #MIN_ELEVATION} for targets that are too close
     * (the rockets will overshoot those).
     */
    public static double solve(double dist, double dy) {
        return ROCKET.solve(dist, dy, MIN_ELEVATION);
    }

    /** As {@link #solve(double, double)}, with a higher lowest elevation (firing over the cab). */
    public static double solve(double dist, double dy, double minElevation) {
        return ROCKET.solve(dist, dy, minElevation);
    }

    /** Whether a target at this distance is closer than the rockets can come down. */
    public static boolean tooClose(double dist, double dy) {
        return ROCKET.tooClose(dist, dy, MIN_ELEVATION);
    }

    public static boolean tooClose(double dist, double dy, double minElevation) {
        return ROCKET.tooClose(dist, dy, minElevation);
    }
}
