package de.modernarms.gun;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The space round a sound, for the acoustics (client/Acoustics): whether it is inside (a roof and walls on most
 * sides) and how big the room is, which slopes and walls round about throw an echo back, whether a wall stands between
 * the sound and the ear. Only blocks are looked at, so it works on either side.
 */
public final class AcousticSpace {
    /** How far the echo rays go, how near a slope may be to throw an echo, how many echoes one shot gets. */
    public static final int REACH = 128, MIN_ECHO = 18, ECHOES = 3, RAYS = 16;
    public static final double SPEED = 343.0;

    /** A face that throws an echo back: where, how far from the sound, how much (a high cliff more than a bump). */
    public record Wall(Vec3 at, double dist, float size) {}

    public record Geometry(long tick, boolean enclosed, double room, List<Wall> walls) {}

    /** Worked out once per source block and kept for a moment (a machine gun fires many times from one spot). */
    private static final Map<Long, Geometry> CACHE = new HashMap<>();

    private AcousticSpace() {}

    /** The loudest few echoes, from different directions (nearest first: the first to come back is the clearest). */
    public static List<Wall> pick(List<Wall> walls) {
        List<Wall> sorted = new ArrayList<>(walls);
        sorted.sort((a, b) -> Double.compare(a.dist / a.size, b.dist / b.size));
        List<Wall> out = new ArrayList<>();
        for (Wall w : sorted) {
            boolean apart = true;
            for (Wall o : out) {
                Vec3 x = w.at.subtract(o.at);
                if (x.horizontalDistanceSqr() < 24 * 24) apart = false;
            }
            if (apart) out.add(w);
            if (out.size() >= ECHOES) break;
        }
        return out;
    }

    public static boolean occluded(Level level, Vec3 ear, Vec3 src) {
        double d = ear.distanceTo(src);
        if (d < 3 || d > 96) return false;
        BlockHitResult hit = level.clip(new ClipContext(ear, src, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(src) > 1.5;
    }

    /** The blocks round a sound: is it inside (a roof and walls on most sides), how big is the room, which slopes and walls are about. */
    public static Geometry geometry(Level level, Vec3 src, long now) {
        long key = BlockPos.containing(src).asLong();
        Geometry g = CACHE.get(key);
        if (g != null && now - g.tick < 40) return g;
        if (CACHE.size() > 256) CACHE.clear();
        Vec3 o = src.add(0, 0.3, 0);
        double up = ray(level, o, new Vec3(0, 1, 0), 16);
        int walls = 0;
        double sum = 0;
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            double d = ray(level, o, new Vec3(Math.cos(a), 0, Math.sin(a)), 20);
            if (d < 20) {
                walls++;
                sum += d;
            } else sum += 20;
        }
        boolean enclosed = up < 16 && walls >= 6;
        List<Wall> found = new ArrayList<>();
        if (!enclosed) {
            Vec3 from = src.add(0, 1.5, 0);
            for (int k = 0; k < RAYS; k++) {
                double a = k * Math.PI * 2 / RAYS;
                Vec3 dir = new Vec3(Math.cos(a), 0.07, Math.sin(a)).normalize();
                BlockHitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(REACH)), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() != HitResult.Type.BLOCK) continue;
                double d = hit.getLocation().distanceTo(from);
                if (d < MIN_ECHO) continue;
                // how high the face is (a cliff or a big building throws more back than a little bump)
                BlockPos b = hit.getBlockPos();
                int high = 0;
                for (int y = 1; y <= 8; y++) if (!level.getBlockState(b.above(y)).getCollisionShape(level, b.above(y)).isEmpty()) high++;
                found.add(new Wall(hit.getLocation(), d, 0.45f + high * 0.07f));
            }
        }
        g = new Geometry(now, enclosed, sum / 8.0, found);
        CACHE.put(key, g);
        return g;
    }

    private static double ray(Level level, Vec3 from, Vec3 dir, double len) {
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(len)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                CollisionContext.empty()));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(from) : len + 1;
    }
}
