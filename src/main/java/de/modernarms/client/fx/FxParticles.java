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
        /** How long it takes to fade in, as a share of its life. */
        private float fadeIn = 0.1f;
        /** Swells steadily over its life instead of puffing up at once. */
        private boolean linear;
        /** Thins out close to the camera, so a trail doesn't fog the chase view of the jet laying it. */
        private boolean nearFade;

        Cloud(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, boolean dust, boolean exhaust) {
            this(level, x, y, z, vx, vy, vz, sprites, dust ? 1 : exhaust ? 2 : 0);
        }

        /** kind: 0 smoke, 1 dust, 2 exhaust, 3 contrail, 4 wingtip vapour, 5 smoke screen. */
        Cloud(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, int kind) {
            super(level, x, y, z);
            this.dust = kind == 1;
            boolean exhaust = kind == 2;
            xd = vx; yd = vy; zd = vz;
            pickSprite(sprites);
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            hasPhysics = false;
            if (kind == 3) {
                // starts as a tight white line right behind the nozzle, then spreads into a soft band and thins away
                lifetime = 220 + random.nextInt(80);
                quadSize = 0.22f + random.nextFloat() * 0.06f;
                grow = 6f;
                linear = true;
                nearFade = true;
                maxAlpha = 0.55f;
                fadeIn = 0.01f;
                friction = 0.99f;
                gravity = 0f;
                float g = 0.95f + random.nextFloat() * 0.05f;
                setColor(g, g, g);
            } else if (kind == 5) {
                // a smoke screen: big pale billows that hang where they are, thick enough to hide a man
                lifetime = 110 + random.nextInt(70);
                quadSize = 1.3f + random.nextFloat() * 0.7f;
                grow = 2.2f;
                maxAlpha = 0.85f;
                fadeIn = 0.15f;
                friction = 0.9f;
                gravity = -0.0008f;
                float g = 0.74f + random.nextFloat() * 0.14f;
                setColor(g, g, g * 0.98f);
            } else if (kind == 4) {
                lifetime = 8 + random.nextInt(6);
                quadSize = 0.25f + random.nextFloat() * 0.1f;
                grow = 2.5f;
                maxAlpha = 0.3f;
                fadeIn = 0.05f;
                friction = 0.9f;
                gravity = 0f;
                setColor(1f, 1f, 1f);
            } else if (exhaust) {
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
            alpha = maxAlpha * Math.min(1f, t / fadeIn) * (t > 0.6f ? (1f - t) / 0.4f : 1f);
            if (nearFade) {
                double d = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(new net.minecraft.world.phys.Vec3(x, y, z));
                alpha *= (float) Mth.clamp((d - 4.0) / 10.0, 0.0, 1.0);
            }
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
            return quadSize * (1f + (grow - 1f) * (linear ? t : (float) Math.sqrt(t)));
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

    public record ContrailProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Cloud(l, x, y, z, vx, vy, vz, sprites, 3);
        }
    }

    public record ScreenSmokeProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Cloud(l, x, y, z, vx, vy, vz, sprites, 5);
        }
    }

    public record VapourProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
            return new Cloud(l, x, y, z, vx, vy, vz, sprites, 4);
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
