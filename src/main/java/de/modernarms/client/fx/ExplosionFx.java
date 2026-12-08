package de.modernarms.client.fx;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What a detonation looks like: a flash, a ball of rolling fire, glowing fragments, earth and debris thrown up, a ring
 * of dust rolling out along the ground and a column of dark smoke that keeps rising for a few seconds afterwards.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class ExplosionFx {
    private ExplosionFx() {}

    /** Smoke columns still feeding: where, how big, ticks left. */
    private record Plume(Vec3 at, float size, int[] left) {}

    private static final List<Plume> PLUMES = new ArrayList<>();

    /** The mushroom of a very big blast (a cruise missile's warhead): where it stands, the ground there, ticks gone. */
    private record Mushroom(Vec3 at, double ground, float size, int[] age) {}

    private static final List<Mushroom> MUSHROOMS = new ArrayList<>();
    /** Size from which a blast throws up a mushroom of fire and smoke and a shock wave along the ground. */
    public static final float MUSHROOM = 8f;
    private static final int MUSHROOM_TICKS = 260;

    public static void spawn(double x, double y, double z, float size) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        ParticleEngine pe = mc.particleEngine;
        RandomSource r = level.random;
        // the first burst stops growing at the size of a 155 mm shell's; past that the mushroom carries the size
        float s = Math.min(Math.max(0.5f, size), 11f);
        Vec3 c = new Vec3(x, y, z);
        // the ground under the blast (within a few blocks): what is thrown up, and whether dust rolls out
        BlockState ground = null;
        double gy = y;
        for (int i = 0; i <= 3; i++) {
            BlockPos bp = BlockPos.containing(x, y - 0.3 - i, z);
            BlockState st = level.getBlockState(bp);
            if (!st.isAir() && st.getFluidState().isEmpty()) {
                ground = st;
                gy = bp.getY() + 1.0;
                break;
            }
        }

        if (ground != null) de.modernarms.client.BulletHoles.scorch(x, gy - 1, z, s);
        add(pe, ParticleTypes.FLASH, x, y + 0.3, z, 0, 0, 0, 1f);
        // fire: a cluster of balls pushed outwards and upwards
        int fire = Math.round(3 + s * s * 1.4f);
        double base = Math.max(y, gy) + 0.3 + s * 0.2;
        for (int i = 0; i < fire; i++) {
            Vec3 d = randomDir(r, 0.45);
            double sp = (0.05 + r.nextDouble() * 0.12) * (0.6 + s * 0.3);
            Vec3 at = new Vec3(x, base, z).add(d.scale(r.nextDouble() * 0.35 * s));
            add(pe, ModParticles.FIREBALL.get(), at.x, at.y, at.z, d.x * sp, d.y * sp + 0.04, d.z * sp, 0.7f + s * 0.4f);
        }
        if (s >= 3f) {
            // a big one throws a column of fire straight up that rolls into the smoke
            for (int i = 0; i < Math.round(s * 2); i++)
                add(pe, ModParticles.FIREBALL.get(), x + r.nextGaussian() * 0.4, base + r.nextDouble() * s * 0.4, z + r.nextGaussian() * 0.4,
                        r.nextGaussian() * 0.03, 0.25 + r.nextDouble() * 0.15 * s / 3, r.nextGaussian() * 0.03, 0.6f + s * 0.3f);
        }
        // glowing fragments
        int sparks = Math.round(4 + s * 8);
        for (int i = 0; i < sparks; i++) {
            Vec3 d = randomDir(r, 0.35);
            double sp = (0.35 + r.nextDouble() * 0.55) * (0.7 + s * 0.15);
            add(pe, ModParticles.SPARK.get(), x, y + 0.3, z, d.x * sp, d.y * sp, d.z * sp, 1f);
        }
        if (ground != null && y - gy < 2.5) {
            // earth and debris thrown up in a cone
            BlockParticleOption block = new BlockParticleOption(ParticleTypes.BLOCK, ground);
            int chunks = Math.round(6 + s * 10);
            for (int i = 0; i < chunks; i++) {
                Vec3 d = randomDir(r, 0.6);
                double sp = (0.25 + r.nextDouble() * 0.45) * (0.7 + s * 0.2);
                Particle p = pe.createParticle(block, x + d.x * 0.5, gy + 0.2, z + d.z * 0.5, 0, 0, 0);
                if (p != null) {
                    p.setParticleSpeed(d.x * sp * 0.6, Math.abs(d.y) * sp + 0.15, d.z * sp * 0.6);
                    p.setLifetime(30 + r.nextInt(30));
                    p.scale(1.5f + r.nextFloat() * 1.5f);
                }
            }
            // dust rolling out along the ground
            int ring = s < 1.5f ? 0 : Math.round(10 + s * 5);
            for (int i = 0; i < ring; i++) {
                double a = i * Math.PI * 2 / ring + r.nextDouble() * 0.3;
                double sp = 0.18 + s * 0.06 + r.nextDouble() * 0.05;
                add(pe, ModParticles.DUST.get(), x + Math.cos(a) * 0.6, gy + 0.3, z + Math.sin(a) * 0.6,
                        Math.cos(a) * sp, 0.01 + r.nextDouble() * 0.02, Math.sin(a) * sp, 0.5f + s * 0.3f);
            }
            // a fountain of dirt straight up
            for (int i = 0; i < Math.round(s * 2 - 1); i++)
                add(pe, ModParticles.DUST.get(), x + r.nextGaussian() * 0.3, gy + 0.4, z + r.nextGaussian() * 0.3,
                        r.nextGaussian() * 0.02, 0.15 + r.nextDouble() * 0.1 * s, r.nextGaussian() * 0.02, 0.5f + s * 0.2f);
        }
        if (size >= MUSHROOM) {
            // the very big ones: the mushroom does the fire and the smoke (see mushroom())
            MUSHROOMS.add(new Mushroom(c, gy, size, new int[]{0}));
            return;
        }
        // smoke: an immediate cloud, then a column that keeps feeding for a while
        for (int i = 0; i < Math.round(1 + s * 2); i++) {
            Vec3 d = randomDir(r, 0.2);
            add(pe, ModParticles.SMOKE.get(), x + d.x * s * 0.3, base + 0.3 + r.nextDouble() * s * 0.4, z + d.z * s * 0.3,
                    d.x * 0.04, 0.03 + r.nextDouble() * 0.04, d.z * 0.04, 0.5f + s * 0.3f);
        }
        if (s >= 1.5f) PLUMES.add(new Plume(c, s, new int[]{Math.round(10 + s * 8)}));
    }

    /** A particle of the mod's effects at a scale (for the missiles' trails). */
    public static void particle(ParticleOptions type, double x, double y, double z, double vx, double vy, double vz, float scale) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) add(mc.particleEngine, type, x, y, z, vx, vy, vz, scale);
    }

    /**
     * One tick of a mushroom: first a shock wave of dust racing out along the ground and a pillar of fire rising, the
     * fire turning to a dark stem; at its top the cap rolls outwards and keeps rising, then slowly drifts and thins.
     */
    private static void mushroom(Minecraft mc, Mushroom m, RandomSource r) {
        int t = m.age()[0];
        ParticleEngine pe = mc.particleEngine;
        Vec3 c = m.at();
        double g = m.ground();
        float k = m.size() / 10f;
        // a bigger mushroom needs more of everything, or it reads as thin wisps; up to twice the cruise missile's old one
        float more = Mth.clamp(k / 1.1f, 1f, 2.2f);
        // the puffs themselves grow slower than the mushroom (more of them instead), so the shape stays crisp
        float kp = (float) Math.sqrt(k * 1.1f);
        if (t < 14) {
            // the shock wave: a ring of dust thrown out along the ground, faster than anything else
            double rad = 2 + t * 3.4 * k;
            int n = (int) (24 + rad * 2 * Math.min(1f, 1.6f / k));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + r.nextDouble() * 0.1;
                add(pe, ModParticles.DUST.get(), c.x + Math.cos(a) * rad, g + 0.4 + r.nextDouble() * 0.8, c.z + Math.sin(a) * rad,
                        Math.cos(a) * 0.5, 0.03, Math.sin(a) * 0.5, 2.6f + r.nextFloat());
            }
        }
        // the fireball: a white-hot ball swelling and rolling upwards in the first second
        if (t < 22) {
            double rr = (2 + t * 0.55) * k;
            double cy = g + rr * 0.8 + t * 0.35 * k;
            for (int i = 0; i < Math.round((t < 8 ? 26 : 12) * more); i++) {
                Vec3 d = randomDir(r, 0.0);
                add(pe, ModParticles.FIREBALL.get(), c.x + d.x * rr * r.nextDouble(), cy + d.y * rr * r.nextDouble(), c.z + d.z * rr * r.nextDouble(),
                        d.x * 0.08, 0.12 + d.y * 0.05, d.z * 0.08, (5f + r.nextFloat() * 3f) * kp);
            }
        }
        // the column rises and its top rolls out into the cap
        double top = g + Math.min(52 * k, 6 + t * 0.6 * k);
        if (t >= 6 && t < 50) {
            for (int i = 0; i < Math.round(4 * more); i++) {
                double y = g + 2 + r.nextDouble() * (top - g - 2);
                add(pe, ModParticles.FIREBALL.get(), c.x + r.nextGaussian() * 1.4 * k, y, c.z + r.nextGaussian() * 1.4 * k,
                        r.nextGaussian() * 0.03, 0.3 + r.nextDouble() * 0.2, r.nextGaussian() * 0.03, (3.5f + r.nextFloat() * 2) * kp);
            }
        }
        if (t >= 8 && t < 180) {
            // the stem: dust and smoke drawn up into the cap, a thick column, a little wider at the top
            for (int i = 0; i < Math.round((t < 60 ? 6 : 3) * more); i++) {
                double y = g + 1 + r.nextDouble() * (top - g - 4);
                double w = (2.2 + (y - g) * 0.05) * k;
                var type = i % 3 == 0 ? ModParticles.DUST.get() : ModParticles.SMOKE.get();
                add(pe, type, c.x + r.nextGaussian() * w * 0.45, y, c.z + r.nextGaussian() * w * 0.45,
                        r.nextGaussian() * 0.015, 0.14 + r.nextDouble() * 0.06, r.nextGaussian() * 0.015, (3.2f + r.nextFloat() * 1.5f) * kp);
            }
        }
        if (t > 12 && t < 220) {
            // the cap: a ring rolling outwards round the top, glowing from inside at first, then pale grey and brown
            double capR = Math.min(20 * k, 4 + (t - 12) * 0.24 * k);
            int n = Math.round((t < 70 ? 14 : t < 140 ? 7 : 3) * more);
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                // a flat, rolling ring: most of it out at the rim, curling down at the edge
                double rr = capR * (0.55 + r.nextDouble() * 0.55);
                double y = top + r.nextGaussian() * 1.4 * k - Math.max(0, rr / capR - 0.8) * 8 * k;
                boolean fire = t < 45 && r.nextFloat() < 0.35f;
                // paler than the stem, so the cap stands out against it
                var type = fire ? ModParticles.FIREBALL.get() : r.nextFloat() < 0.55f ? ModParticles.DUST.get() : ModParticles.SMOKE.get();
                add(pe, type, c.x + Math.cos(a) * rr, y, c.z + Math.sin(a) * rr,
                        Math.cos(a) * 0.05, 0.04 + r.nextDouble() * 0.03, Math.sin(a) * 0.05, ((fire ? 4f : 3.4f) + r.nextFloat() * 2) * kp);
            }
        }
        for (int i = 0; t < 100 && t % 2 == 0 && i < Math.round(more); i++) {
            // burning debris raining down round the crater
            double a = r.nextDouble() * Math.PI * 2, d = 4 + r.nextDouble() * 16 * k;
            add(pe, ModParticles.SPARK.get(), c.x + Math.cos(a) * d, g + 6 + r.nextDouble() * (top - g) * 0.6, c.z + Math.sin(a) * d,
                    r.nextGaussian() * 0.12, -0.2, r.nextGaussian() * 0.12, 1.6f);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PLUMES.clear();
            MUSHROOMS.clear();
            return;
        }
        if (mc.isPaused()) return;
        RandomSource r = mc.level.random;
        for (Iterator<Mushroom> it = MUSHROOMS.iterator(); it.hasNext(); ) {
            Mushroom m = it.next();
            mushroom(mc, m, r);
            if (++m.age()[0] > MUSHROOM_TICKS) it.remove();
        }
        for (Iterator<Plume> it = PLUMES.iterator(); it.hasNext(); ) {
            Plume p = it.next();
            if (--p.left()[0] < 0) {
                it.remove();
                continue;
            }
            if (p.left()[0] % 2 != 0) continue;
            Vec3 c = p.at();
            add(mc.particleEngine, ModParticles.SMOKE.get(), c.x + r.nextGaussian() * 0.3 * p.size(), c.y + 0.8 + p.size() * 0.3,
                    c.z + r.nextGaussian() * 0.3 * p.size(), 0, 0.12 + 0.03 * p.size() + r.nextDouble() * 0.05, 0, 0.4f + p.size() * 0.25f);
        }
    }

    private static void add(ParticleEngine pe, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz, float scale) {
        Particle p = pe.createParticle(type, x, y, z, vx, vy, vz);
        if (p != null && scale != 1f) p.scale(scale);
    }

    /** A random direction, tipped upwards by lift (0: any, 1: straight up). */
    private static Vec3 randomDir(RandomSource r, double lift) {
        double y = r.nextDouble() * 2 - 1;
        double a = r.nextDouble() * Math.PI * 2;
        double h = Math.sqrt(1 - y * y);
        return new Vec3(Math.cos(a) * h, y * (1 - lift) + lift, Math.sin(a) * h).normalize();
    }
}
