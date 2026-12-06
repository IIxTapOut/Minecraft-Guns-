package de.modernarms.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** The particles behind explosions and jet engines. */
public final class FxParticles {
    private FxParticles() {}

    private static final int FULL_BRIGHT = 0xF000F0;

    /** Fire of a detonation: grows fast, rolls upwards, burns through its frames from white-hot to soot. */
    public static final class Fireball extends TextureSheetParticle {
        private final SpriteSet sprites;
        private final float grow;

        Fireball(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            xd = vx; yd = vy; zd = vz;
            lifetime = 18 + random.nextInt(14);
            quadSize = 0.9f + random.nextFloat() * 0.5f;
            grow = 1.6f + random.nextFloat() * 0.8f;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            hasPhysics = false;
            friction = 0.82f;
            gravity = -0.02f;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            if (!removed) setSpriteFromAge(sprites);
            oRoll = roll;
            roll += 0.02f;
        }

        @Override
        public float getQuadSize(float pt) {
            float t = Mth.clamp((age + pt) / lifetime, 0f, 1f);
            return quadSize * (1f + (grow - 1f) * (1f - (1f - t) * (1f - t)));
        }

        @Override
        protected int getLightColor(float pt) {
            return age < lifetime * 0.55f ? FULL_BRIGHT : super.getLightColor(pt);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Smoke and dust: fades in, swells, drifts up (smoke) or rolls out and settles (dust), then thins away. */
    public static final class Cloud extends TextureSheetParticle {
        private final float grow, maxAlpha;
        private final boolean dust;

        Cloud(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, boolean dust, boolean exhaust) {
            super(level, x, y, z);
            this.dust = dust;
            xd = vx; yd = vy; zd = vz;
            pickSprite(sprites);
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            hasPhysics = false;
            if (exhaust) {
                // a short plume of hot haze that keeps up with the jet, not a cloud hanging in front of the chase camera
                lifetime = 7 + random.nextInt(5);
                quadSize = 0.3f + random.nextFloat() * 0.15f;
                grow = 2.4f;
                maxAlpha = 0.12f;
                friction = 0.97f;
                gravity = -0.002f;
                float g = 0.78f + random.nextFloat() * 0.1f;
                setColor(g, g, g * 1.02f);
            } else if (dust) {
                lifetime = 50 + random.nextInt(40);
                quadSize = 0.9f + random.nextFloat() * 0.6f;
                grow = 2.6f;
                maxAlpha = 0.75f;
                friction = 0.9f;
                gravity = 0.004f;
                float b = 0.85f + random.nextFloat() * 0.15f;
                setColor(0.62f * b, 0.53f * b, 0.40f * b);
            } else {
                lifetime = 90 + random.nextInt(90);
                quadSize = 1.0f + random.nextFloat() * 0.8f;
                grow = 3.2f;
                maxAlpha = 1f;
                friction = 0.95f;
                gravity = -0.004f;
                float g = 0.16f + random.nextFloat() * 0.12f;
                setColor(g, g * 0.97f, g * 0.94f);
            }
            alpha = 0f;
        }

        @Override
        public void tick() {
            super.tick();
            float t = (float) age / lifetime;
            alpha = maxAlpha * Math.min(1f, t * 10f) * (t > 0.6f ? (1f - t) / 0.4f : 1f);
            if (!dust && yd > 0.08) yd *= 0.9;
            // a breath of wind
            xd += 0.0006;
            oRoll = roll;
            roll += (random.nextFloat() - 0.5f) * 0.01f;
            if (dust && onGround) { xd *= 0.8; zd *= 0.8; }
        }

        @Override
        public float getQuadSize(float pt) {
            float t = Mth.clamp((age + pt) / lifetime, 0f, 1f);
            return quadSize * (1f + (grow - 1f) * (float) Math.sqrt(t));
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Glowing fragment: falls, bounces off the ground, cools from yellow to dull red. */
    public static final class Spark extends TextureSheetParticle {
        Spark(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            xd = vx; yd = vy; zd = vz;
            pickSprite(sprites);
            lifetime = 12 + random.nextInt(18);
            quadSize = 0.06f + random.nextFloat() * 0.06f;
            gravity = 0.9f;
            friction = 0.96f;
            hasPhysics = true;
        }

        @Override
        public void tick() {
            super.tick();
            float t = (float) age / lifetime;
            setColor(1f, 0.9f - 0.6f * t, 0.5f - 0.45f * t);
            if (onGround) { yd = -yd * 0.0; xd *= 0.6; zd *= 0.6; }
            alpha = t > 0.7f ? (1f - t) / 0.3f : 1f;
        }

        @Override
        protected int getLightColor(float pt) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Afterburner flame: a short-lived glowing puff that shrinks as it leaves the nozzle. */
    public static final class Flame extends TextureSheetParticle {
        private final SpriteSet sprites;

        Flame(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            xd = vx; yd = vy; zd = vz;
            lifetime = 4 + random.nextInt(3);
            quadSize = 0.45f + random.nextFloat() * 0.15f;
            hasPhysics = false;
            friction = 1f;
            gravity = 0f;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            if (!removed) setSpriteFromAge(sprites);
            float t = (float) age / lifetime;
            alpha = 0.9f * (1f - t);
            // the hot core is bluish-white, the tail orange
            setColor(1f - 0.1f * (1 - t), 0.85f + 0.1f * (1 - t), 0.7f + 0.3f * (1 - t));
        }

        @Override
        public float getQuadSize(float pt) {
            return quadSize * (1f - 0.5f * Mth.clamp((age + pt) / lifetime, 0f, 1f));
        }

        @Override
        protected int getLightColor(float pt) {
            return FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    public record FireballProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Fireball(l, x, y, z, vx, vy, vz, sprites);
        }
    }

    public record SmokeProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Cloud(l, x, y, z, vx, vy, vz, sprites, false, false);
        }
    }

    public record DustProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Cloud(l, x, y, z, vx, vy, vz, sprites, true, false);
        }
    }

    public record ExhaustProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Cloud(l, x, y, z, vx, vy, vz, sprites, false, true);
        }
    }

    public record SparkProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Spark(l, x, y, z, vx, vy, vz, sprites);
        }
    }

    public record FlameProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Flame(l, x, y, z, vx, vy, vz, sprites);
        }
    }
}
