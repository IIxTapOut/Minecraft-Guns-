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

    public static void spawn(double x, double y, double z, float size) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        ParticleEngine pe = mc.particleEngine;
        RandomSource r = level.random;
        float s = Math.max(0.5f, size);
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
        // smoke: an immediate cloud, then a column that keeps feeding for a while
        for (int i = 0; i < Math.round(1 + s * 2); i++) {
            Vec3 d = randomDir(r, 0.2);
            add(pe, ModParticles.SMOKE.get(), x + d.x * s * 0.3, base + 0.3 + r.nextDouble() * s * 0.4, z + d.z * s * 0.3,
                    d.x * 0.04, 0.03 + r.nextDouble() * 0.04, d.z * 0.04, 0.5f + s * 0.3f);
        }
        if (s >= 1.5f) PLUMES.add(new Plume(c, s, new int[]{Math.round(10 + s * 8)}));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PLUMES.clear();
            return;
        }
        if (mc.isPaused()) return;
        RandomSource r = mc.level.random;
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
