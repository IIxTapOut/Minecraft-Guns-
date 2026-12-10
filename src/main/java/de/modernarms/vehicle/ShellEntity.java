package de.modernarms.vehicle;

import de.modernarms.Config;
import de.modernarms.entity.BulletEntity;
import de.modernarms.gun.NoiseHandler;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

import java.util.function.Supplier;

/**
 * Projectile fired by vehicle weapons: flies a ballistic arc (or, for the missile, follows the gunner's aim) and hits
 * with a direct-hit damage that armour may or may not stop, plus a blast for the explosive kinds.
 */
public class ShellEntity extends ThrowableItemProjectile {
    public enum Kind {
        /** 40 mm grenade: small blast and a ring of fragments. */
        HE_40MM(2.0f, 14, 6f, 0.03f, 0.3f, 0, () -> ModItems.GRENADE_40MM.get()),
        /** 120 mm APFSDS: no explosive, all kinetic energy - goes through any armour. */
        AP_120(0f, 0, 110f, 0.004f, 2.0f, 0, () -> ModItems.TANK_SHELL_AP.get()),
        /** 120 mm HE: house-clearing blast and fragments, bounces off heavy armour. */
        HE_120(3.6f, 28, 40f, 0.008f, 0.6f, 0, () -> ModItems.TANK_SHELL_HE.get()),
        /** 25 mm HE-T: small blast, enough to defeat light armour. */
        HE_25MM(1.2f, 5, 14f, 0.006f, 0.9f, 0, () -> ModItems.AUTOCANNON_25MM.get()),
        /** Guided anti-tank missile with a shaped charge. */
        ATGM(2.2f, 6, 150f, 0f, 2.6f, 0, () -> ModItems.ATGM_MISSILE.get()),
        /** Hellfire: laser-guided from a drone, a bigger warhead than the ATGM. */
        HELLFIRE(3.2f, 16, 160f, 0f, 2.6f, 0, () -> ModItems.HELLFIRE_MISSILE.get()),
        /** RPG-7 rocket: shaped charge that beats tank armour, the motor kicks in after a few metres. */
        RPG(2.2f, 8, 120f, 0.012f, 1.6f, 0, () -> ModItems.ROCKET_PG7.get()),
        /** Panzerfaust 3: 110 mm tandem charge with a standoff probe - beats reactive armour and walls alike, no motor. */
        PZF3(2.6f, 8, 150f, 0.010f, 1.9f, 0, () -> ModItems.ROCKET_PZF3.get()),
        /** M72 rocket: lighter shaped charge, still enough for a tank's flank. */
        LAW(1.8f, 6, 90f, 0.012f, 1.25f, 0, () -> ModItems.ROCKET_66MM.get()),
        /** Smoke grenade from a vehicle discharger: bursts into a smoke screen after a short flight. */
        SMOKE(0f, 0, 0f, 0.035f, 0f, 14, () -> ModItems.SMOKE_CANISTER.get()),
        /** Unguided artillery rocket: a big high-explosive warhead and a shower of fragments, meant for areas. */
        ARTY(3.2f, 16, 45f, (float) Artillery.GRAVITY, 0.8f, 0, () -> ModItems.ARTILLERY_ROCKET.get()),
        /** 30 mm HEDP from the helicopter's chain gun: a small blast that also gets through light armour. */
        HE_30MM(1.3f, 5, 16f, 0.006f, 0.95f, 0, () -> ModItems.AUTOCANNON_30MM.get()),
        /** 70 mm unguided rocket: the motor keeps pushing for a moment, a decent blast for soft targets and IFVs. */
        ROCKET_70MM(2.2f, 8, 55f, 0.012f, 0.95f, 0, () -> ModItems.ROCKET_70MM.get()),
        /** 81 mm mortar bomb: falls almost straight down, a wide shower of fragments. */
        MORTAR_81(2.6f, 22, 30f, (float) Artillery.MORTAR_GRAVITY, 0.5f, 0, () -> ModItems.MORTAR_SHELL.get()),
        /** 81 mm smoke: no blast, a broad smoke screen where it lands. */
        MORTAR_SMOKE(0f, 0, 8f, (float) Artillery.MORTAR_GRAVITY, 0f, 0, () -> ModItems.MORTAR_SMOKE.get()),
        /** 155 mm high-explosive shell: the biggest blast and the widest shower of fragments. */
        HE_155(4.6f, 36, 60f, (float) Artillery.HOWITZER_GRAVITY, 0.9f, 0, () -> ModItems.ARTILLERY_SHELL_155.get()),
        /** 35 mm anti-aircraft round: bursts next to aircraft and flying monsters, or after its flight time. */
        FLAK_35(1.1f, 7, 12f, 0.006f, 0.8f, 0, () -> ModItems.AUTOCANNON_35MM.get()),
        /** 81 mm illumination: pops some 30 blocks above the ground, the flare comes down slowly on its parachute. */
        MORTAR_FLARE(0f, 0, 8f, (float) Artillery.MORTAR_GRAVITY, 0f, 0, () -> ModItems.MORTAR_FLARE.get()),
        /** GAU-8 armour-piercing incendiary: hits hard enough for light and medium armour, a small burst. */
        API_30(1.1f, 3, 24f, 0.006f, 1.7f, 0, () -> ModItems.AUTOCANNON_30MM.get()),
        /** Air-to-air missile: a fragmentation warhead with a proximity fuze. */
        AAM(2.4f, 12, 60f, 0f, 0.8f, 0, () -> ModItems.AAM_MISSILE.get()),
        /** 500 lb bomb: the biggest blast in the arsenal. */
        BOMB(5.0f, 32, 90f, 0.045f, 1.2f, 0, () -> ModItems.AIRCRAFT_BOMB.get()),
        /** 40 mm cannon round from a gunship: flatter and harder-hitting than the grenade launcher's. */
        HE_40_GUN(2.2f, 12, 16f, 0.012f, 0.8f, 0, () -> ModItems.AUTOCANNON_40MM.get()),
        /** 105 mm howitzer shell from a gunship: a blast almost as big as the tank's HE round. */
        HE_105(3.4f, 26, 45f, 0.012f, 0.7f, 0, () -> ModItems.HOWITZER_SHELL_105.get()),
        /** Tactical missile: a conventional warhead far heavier than any shell, and a wide shower of fragments. */
        BALLISTIC(7.0f, 48, 180f, 0f, 1.6f, 0, () -> ModItems.TACTICAL_MISSILE.get()),
        /** Round of the base's close-in defence gun: bursts next to incoming projectiles, harmless puff otherwise. */
        CRAM(0f, 0, 4f, 0.004f, 0.3f, 0, () -> ModItems.AUTOCANNON_25MM.get());

        public final float blast;
        public final int fragments;
        /** Damage to whatever the round hits directly, gravity per tick, armour penetration. */
        public final float directDamage, gravity, penetration;
        /** Bursts after this many ticks in flight (0 = on impact only). */
        public final int fuse;
        private final Supplier<Item> item;

        Kind(float blast, int fragments, float directDamage, float gravity, float penetration, int fuse, Supplier<Item> item) {
            this.blast = blast;
            this.fragments = fragments;
            this.directDamage = directDamage;
            this.gravity = gravity;
            this.penetration = penetration;
            this.fuse = fuse;
            this.item = item;
        }

        public Item item() {
            return item.get();
        }

        /** Rockets and missiles: what slat armour is made for. */
        public boolean rocket() {
            return this == ATGM || this == HELLFIRE || this == RPG || this == LAW || this == PZF3 || this == ROCKET_70MM || this == AAM;
        }

        /** Shaped charges and penetrators: what reactive armour is made for. */
        public boolean antiTank() {
            return this == AP_120 || this == HE_120 || this == ATGM || this == HELLFIRE || this == RPG || this == LAW || this == PZF3;
        }

        /** Indirect fire: flies further than the simulation distance, so it keeps the chunks along its path loaded. */
        public boolean indirect() {
            return this == ARTY || this == HE_155 || this == BALLISTIC || mortar();
        }

        /** Heard whistling down for the last seconds of the flight. */
        public boolean whistles() {
            return this == HE_155 || this == MORTAR_81 || this == MORTAR_SMOKE || this == BOMB;
        }

        /** What the close-in defence gun can shoot down: bombs, rockets, missiles and grenades in flight. */
        public boolean interceptable() {
            return mortar() || this == ARTY || this == HE_155 || this == ROCKET_70MM || this == RPG || this == LAW || this == PZF3
                    || this == HE_40MM || this == ATGM || this == HELLFIRE || this == BOMB;
        }

        /** Fired from the 81 mm tube (keeps the chunks loaded, whistles on the way down). */
        public boolean mortar() {
            return this == MORTAR_81 || this == MORTAR_SMOKE || this == MORTAR_FLARE;
        }
    }

    private Kind kind = Kind.HE_40MM;
    private int life;
    private static final int WHISTLE_TICKS = 50;

    /** Follows the round's arc ahead (drag, gravity) and returns where it hits a block within the given ticks. */
    private Vec3 impactWithin(int ticks) {
        Vec3 p = position(), v = getDeltaMovement();
        for (int i = 0; i < ticks; i++) {
            Vec3 next = p.add(v);
            BlockHitResult hit = level().clip(new ClipContext(p, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
            if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
            p = next;
            v = new Vec3(v.x * 0.99, v.y * 0.99 - kind.gravity, v.z * 0.99);
        }
        return null;
    }

    /** Guided missile lured away by decoy flares: no longer follows the gunner. */
    private boolean decoyed;
    /**
     * Share of its damage the round does (direct hit, blast, fragments): an enemy's vehicle or post fires at the
     * mercenaries' damage factor, like their guns (see {@link #setDamageScale}).
     */
    private float damageScale = 1f;
    /** Heat seeker: what it locked onto at launch (null: flies straight on). */
    private Entity seekerTarget;
    /** Mortar bomb past the top of its arc (whistle played). */
    private boolean whistled;
    /** Soft blocks a kinetic penetrator has gone through. */
    private int pierced;
    private Vec3 decoyDir = Vec3.ZERO;
    /**
     * Artillery rockets fly further than the usual simulation distance: they keep the chunks along their path ticking
     * for a moment (otherwise they would hang in the air at the edge of the simulated area).
     */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> FLIGHT =
            net.minecraft.server.level.TicketType.create("modernarms_rocket", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong), 60);

    public ShellEntity(EntityType<? extends ShellEntity> type, Level level) {
        super(type, level);
    }

    public ShellEntity(Level level, LivingEntity shooter, Kind kind, Vec3 from, Vec3 velocity) {
        super(ModEntities.SHELL.get(), level);
        this.kind = kind;
        setOwner(shooter);
        setPos(from.x, from.y, from.z);
        setDeltaMovement(velocity);
        double h = velocity.horizontalDistance();
        setYRot((float) Math.toDegrees(Math.atan2(velocity.x, velocity.z)));
        setXRot((float) Math.toDegrees(Math.atan2(velocity.y, h)));
        yRotO = getYRot();
        xRotO = getXRot();
        setItem(new ItemStack(kind.item()));
    }

    /** Tactical missile on its way up: where it is going, how long the rest of the flight takes and from where. */
    private Vec3 strikeAt;
    private int strikeTicks;
    private float strikeBearing;
    /** Boost phase of the tactical missile: ticks before it is out of sight, top climb speed. */
    public static final int BOOST_TICKS = 36;
    private static final double BOOST_TOP = 4.5;

    /** Sends a tactical missile off to a point it will come down on after the boost and `ticks` more of flight. */
    public void launchTo(Vec3 at, int ticks, float bearing) {
        strikeAt = at;
        strikeTicks = ticks;
        strikeBearing = bearing;
    }

    /** Lured away by decoy flares. */
    public boolean decoyed() {
        return decoyed;
    }

    /** The kind travels to the client as the displayed item. */
    public void setDamageScale(float f) {
        damageScale = f;
    }

    public float damageScale() {
        return damageScale;
    }

    public Kind kind() {
        if (level().isClientSide) {
            Item it = getItem().getItem();
            for (Kind k : Kind.values()) if (k.item() == it) return k;
        }
        return kind;
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.GRENADE_40MM.get();
    }

    @Override
    protected double getDefaultGravity() {
        return kind == null ? 0.03 : kind.gravity;
    }

    @Override
    public void tick() {
        Vec3 before = position();
        if (!level().isClientSide && (kind == Kind.ATGM || kind == Kind.HELLFIRE)) guide();
        if (!level().isClientSide && kind == Kind.AAM) seek();
        if (kind.indirect() && life % 4 == 0 && level() instanceof ServerLevel sl) {
            var cache = sl.getChunkSource();
            for (int k : new int[]{0, 12}) {
                var cp = new net.minecraft.world.level.ChunkPos(net.minecraft.core.BlockPos.containing(position().add(getDeltaMovement().scale(k))));
                cache.addRegionTicket(FLIGHT, cp, 2, cp);
            }
        }
        if (kind == Kind.BALLISTIC && strikeAt != null && level() instanceof ServerLevel sl) {
            // boost: straight up out of the container, faster and faster, until it is out of sight in the clouds
            double up = Math.min(BOOST_TOP, getDeltaMovement().y + (life < 4 ? 0.08 : 0.28));
            setDeltaMovement(0, up, 0);
            if (life >= BOOST_TICKS) {
                LongRangeStrikes.schedule(sl, strikeAt, getOwner(), strikeTicks, strikeBearing);
                discard();
                return;
            }
        }
        if (kind() == Kind.ARTY && life < Artillery.BURN) {
            // motor burn: the same thrust the fire control computes with (see Artillery.range)
            Vec3 v = getDeltaMovement();
            double speed = v.length();
            if (speed > 1e-4) setDeltaMovement(v.scale((speed + Artillery.BOOST) / speed));
        }
        if (!level().isClientSide && kind == Kind.ROCKET_70MM && life >= 1) {
            // the motor burns for a moment longer after leaving the pod
            Vec3 v = getDeltaMovement();
            double speed = v.length();
            if (speed < 8.0) setDeltaMovement(v.scale(Math.min(8.0, speed + 0.8) / speed));
        }
        if (!level().isClientSide && kind == Kind.RPG && life >= 2) {
            // sustainer motor: accelerates to ~300 m/s and flattens the arc
            Vec3 v = getDeltaMovement();
            double speed = v.length();
            if (speed < 14.5) setDeltaMovement(v.scale(Math.min(14.5, speed + 1.2) / speed));
        }
        super.tick();
        if (isRemoved()) return;
        life++;
        if (!level().isClientSide && kind == Kind.MORTAR_FLARE && getDeltaMovement().y < 0 && impactWithin(12) != null) {
            popFlare();
            return;
        }
        if (!level().isClientSide && kind.whistles() && !whistled && getDeltaMovement().y < 0 && life % 2 == 0) {
            // coming down: the whistle is heard where the bomb is going to land, for its last two and a half seconds
            Vec3 at = impactWithin(WHISTLE_TICKS);
            if (at != null) {
                whistled = true;
                level().playSound(null, at.x, at.y + 6, at.z, ModSounds.MORTAR_WHISTLE.get(), SoundSource.NEUTRAL, 4f,
                        0.95f + random.nextFloat() * 0.1f);
            }
        }
        if (!level().isClientSide && (kind == Kind.FLAK_35 || kind == Kind.AAM && life > 3)) {
            Entity near = proximityTarget(before);
            if (near != null) {
                // burst at the point of the last stretch of flight that came closest to the target
                Vec3 c = near.getBoundingBox().getCenter(), seg = position().subtract(before);
                double t = seg.lengthSqr() < 1e-6 ? 1 : Mth.clamp(c.subtract(before).dot(seg) / seg.lengthSqr(), 0, 1);
                Vec3 closest = before.add(seg.scale(t));
                detonate(closest.lerp(c, 0.4));
                discard();
                return;
            }
        }
        if (!level().isClientSide && kind == Kind.CRAM) {
            ShellEntity threat = interceptTarget(before);
            if (threat != null) {
                intercept(threat);
                return;
            }
            LivingEntity beast = monsterTarget(before);
            if (beast != null) {
                // a flying monster: the round bursts beside it
                if (level() instanceof ServerLevel sl) {
                    Vec3 c = beast.getBoundingBox().getCenter();
                    sl.sendParticles(ParticleTypes.SMALL_FLAME, c.x, c.y, c.z, 4, 0.3, 0.3, 0.3, 0.05);
                    sl.sendParticles(ParticleTypes.SMOKE, c.x, c.y, c.z, 3, 0.2, 0.2, 0.2, 0.02);
                    beast.hurt(damageSources().explosion(this, getOwner()), CRAM_BURST);
                }
                discard();
                return;
            }
            if (life > CRAM_LIFE) {
                // self-destruct at the end of its flight: a small grey puff high up, nothing comes down
                if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.SMOKE, getX(), getY(), getZ(), 3, 0.1, 0.1, 0.1, 0.01);
                discard();
                return;
            }
        }
        // the RPG's warhead self-destructs after ~900 m, flak rounds burst at the end of their flight time
        if (life > (kind == Kind.AAM ? 200 : kind == Kind.HELLFIRE ? 400 : kind == Kind.ATGM ? 240 : kind == Kind.RPG ? 70 : kind == Kind.ROCKET_70MM ? 120 : kind == Kind.FLAK_35 ? 70 : 400)) {
            if (!level().isClientSide && kind.blast > 0) detonate(position());
            discard();
            return;
        }
        if (!level().isClientSide && kind.fuse > 0 && life >= kind.fuse) {
            burstSmoke();
            return;
        }
        if (level().isClientSide && life > 1) trail(before);
    }

    /** Flight time of a close-in defence round before it destroys itself (ticks: some 100 blocks). */
    public static final int CRAM_LIFE = 14;
    /** Reach of its proximity fuze against projectiles (blocks). */
    public static final double CRAM_REACH = 2.2;

    /** An incoming projectile of the other side that this close-in defence round passed close enough to. */
    private ShellEntity interceptTarget(Vec3 before) {
        AABB area = getBoundingBox().expandTowards(before.subtract(position())).inflate(CRAM_REACH + 1);
        Vec3 seg = position().subtract(before);
        for (ShellEntity s : level().getEntitiesOfClass(ShellEntity.class, area, ShellEntity::threat)) {
            Vec3 c = s.position();
            double t = seg.lengthSqr() < 1e-6 ? 1 : Mth.clamp(c.subtract(before).dot(seg) / seg.lengthSqr(), 0, 1);
            if (before.add(seg.scale(t)).distanceToSqr(c) <= CRAM_REACH * CRAM_REACH) return s;
        }
        return null;
    }

    /** Damage of a close-in defence round bursting next to a flying monster. */
    public static final float CRAM_BURST = 5f;

    /** A flying monster that this close-in defence round passed close enough to (only rounds of the base's own gun). */
    private LivingEntity monsterTarget(Vec3 before) {
        if (!(getOwner() instanceof VehicleEntity dv && dv.type.defense) || !de.modernarms.Config.DEFENSE_MONSTERS.get()) return null;
        AABB area = getBoundingBox().expandTowards(before.subtract(position())).inflate(CRAM_REACH + 1);
        Vec3 seg = position().subtract(before);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, area, x -> de.modernarms.fob.FobDefense.monster(x) && airTarget(x))) {
            Vec3 c = e.getBoundingBox().getCenter();
            double t = seg.lengthSqr() < 1e-6 ? 1 : Mth.clamp(c.subtract(before).dot(seg) / seg.lengthSqr(), 0, 1);
            if (e.getBoundingBox().inflate(CRAM_REACH * 0.6).contains(before.add(seg.scale(t)))) return e;
        }
        return null;
    }

    /** Whether this is an incoming bomb, rocket or missile of the mercenaries (the base's close-in gun shoots those). */
    public boolean threat() {
        return isAlive() && kind.interceptable() && de.modernarms.fob.FobDefense.enemy(getOwner());
    }

    /** The close-in defence round bursts by the incoming projectile: both are gone, a small flash high in the air. */
    private void intercept(ShellEntity threat) {
        if (level() instanceof ServerLevel sl) {
            Vec3 c = threat.position();
            sl.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 6, 0.3, 0.3, 0.3, 0.02);
            sl.playSound(null, c.x, c.y, c.z, ModSounds.SHELL_IMPACT.get(), SoundSource.NEUTRAL, 4f, 1.3f);
            de.modernarms.fob.FobDefense.intercepted(sl, threat);
        }
        threat.discard();
        discard();
    }

    /** Proximity fuze reach (blocks from the round to the target's box). */
    public static final double PROXIMITY = 2.5;

    /** Something flying within reach of the proximity fuze (not the gun that fired it, nor anything on the ground). */
    private Entity proximityTarget(Vec3 before) {
        Entity owner = getOwner();
        Entity ownVehicle = owner == null ? null : owner.getRootVehicle();
        AABB area = getBoundingBox().expandTowards(before.subtract(position())).inflate(PROXIMITY);
        for (Entity found : level().getEntities(this, area)) {
            Entity e = found instanceof PartEntity<?> pe ? pe.getParent() : found;
            if (e == owner || e == ownVehicle || !airTarget(e)) continue;
            if (owner instanceof VehicleEntity dv && dv.type.defense && !de.modernarms.fob.FobDefense.target(e)) continue;
            // the closest the round came to the target on its last stretch of flight
            Vec3 c = e.getBoundingBox().getCenter(), seg = position().subtract(before);
            double t = seg.lengthSqr() < 1e-6 ? 1 : Mth.clamp(c.subtract(before).dot(seg) / seg.lengthSqr(), 0, 1);
            if (e.getBoundingBox().inflate(PROXIMITY).contains(before.add(seg.scale(t)))) return e;
        }
        return null;
    }

    /** What the anti-aircraft fuze reacts to: aircraft off the ground, flying monsters, players gliding on elytra. */
    public static boolean airTarget(Entity e) {
        if (e instanceof VehicleEntity v) return v.type.aircraft && !v.landed();
        if (!(e instanceof LivingEntity le) || !le.isAlive()) return false;
        if (le instanceof net.minecraft.world.entity.FlyingMob || le instanceof net.minecraft.world.entity.monster.Blaze
                || le instanceof net.minecraft.world.entity.monster.Vex || le instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || le instanceof net.minecraft.world.entity.boss.wither.WitherBoss) return true;
        return le.isFallFlying();
    }

    private void trail(Vec3 before) {
        Vec3 now = position();
        switch (kind()) {
            case ATGM, RPG, LAW, PZF3, ARTY, ROCKET_70MM -> {
                level().addParticle(ParticleTypes.FLAME, before.x, before.y, before.z, 0, 0, 0);
                for (int i = 0; i < 3; i++) {
                    Vec3 p = before.lerp(now, i / 3.0);
                    level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y, p.z, 0, 0.004, 0);
                }
            }
            case BALLISTIC -> {
                // a thick column of smoke under a long flame
                Vec3 back = now.subtract(before).normalize();
                for (int i = 0; i < 8; i++) {
                    Vec3 p = before.lerp(now, i / 8.0);
                    level().addParticle(ParticleTypes.FLAME, true, p.x, p.y, p.z, -back.x * 0.3 + (random.nextDouble() - 0.5) * 0.1,
                            -back.y * 0.3, -back.z * 0.3 + (random.nextDouble() - 0.5) * 0.1);
                    level().addParticle(ParticleTypes.LARGE_SMOKE, true, p.x, p.y, p.z, (random.nextDouble() - 0.5) * 0.06, 0.02,
                            (random.nextDouble() - 0.5) * 0.06);
                    if (i % 2 == 0) level().addParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, p.x, p.y, p.z,
                            (random.nextDouble() - 0.5) * 0.04, 0.01, (random.nextDouble() - 0.5) * 0.04);
                }
            }
            case SMOKE -> level().addParticle(ParticleTypes.WHITE_SMOKE, now.x, now.y, now.z, 0, 0, 0);
            case FLAK_35 -> level().addParticle(ParticleTypes.SMALL_FLAME, now.x, now.y, now.z, 0, 0, 0);
            case AP_120, HE_120 -> {
                for (int i = 0; i < 4; i++) {
                    Vec3 p = before.lerp(now, i / 4.0);
                    level().addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0, 0);
                }
                level().addParticle(ParticleTypes.SMALL_FLAME, now.x, now.y, now.z, 0, 0, 0);
            }
            default -> level().addParticle(ParticleTypes.SMOKE, now.x, now.y, now.z, 0, 0, 0);
        }
    }

    /**
     * Where a round of this kind let go at `from` with velocity `vel` meets a block (null: not within `ticks`): the same
     * steps as its flight (move, then drag and gravity). The bomb sight shows this point.
     */
    public static Vec3 predictImpact(Level level, Vec3 from, Vec3 vel, Kind kind, Entity ignore, int ticks) {
        Vec3 p = from;
        for (int i = 0; i < ticks; i++) {
            Vec3 next = p.add(vel);
            HitResult hit = level.clip(ignore != null ? new ClipContext(p, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, ignore)
                    : new ClipContext(p, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
            p = next;
            vel = new Vec3(vel.x * 0.99, vel.y * 0.99 - kind.gravity, vel.z * 0.99);
        }
        return null;
    }

    /** Heat seeker's field of view (cosine of the half angle) and reach. */
    public static final double SEEKER_COS = Math.cos(Math.toRadians(18)), SEEKER_RANGE = 180;
    /** Air-to-air missile: top speed and turn per tick (degrees). */
    public static final double AAM_SPEED = 3.6, AAM_TURN = 7;

    /**
     * What a heat seeker looking along `look` from `eye` locks onto: the flying target closest to the middle of its
     * field of view that it can see (not the shooter's own aircraft).
     */
    public static Entity seekerLock(Level level, Entity shooter, Vec3 eye, Vec3 look) {
        Entity own = shooter == null ? null : shooter.getRootVehicle();
        AABB area = new AABB(eye, eye.add(look.scale(SEEKER_RANGE))).inflate(SEEKER_RANGE * 0.35);
        Entity best = null;
        double bestCos = SEEKER_COS;
        for (Entity e : level.getEntities(own, area, e -> !(e instanceof PartEntity<?>) && airTarget(e))) {
            if (e == shooter || e == own) continue;
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d < 4 || d > SEEKER_RANGE) continue;
            double cos = to.scale(1 / d).dot(look);
            if (cos <= bestCos) continue;
            HitResult wall = level.clip(new ClipContext(eye, e.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    shooter != null ? shooter : e));
            if (wall.getType() != HitResult.Type.MISS) continue;
            best = e;
            bestCos = cos;
        }
        return best;
    }

    /** Locks the seeker onto this target before launch. */
    public void lockOn(Entity target) {
        seekerTarget = target;
    }

    /** Heat seeker: accelerates and turns towards where its target will be, unless flares lure it away. */
    private void seek() {
        Vec3 v = getDeltaMovement();
        double speed = Math.min(AAM_SPEED, v.length() + 0.18);
        Vec3 dir = v.normalize();
        if (!decoyed && seekerTarget != null && life % 2 == 0) {
            for (VehicleEntity heli : level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(VehicleEntity.FLARE_RADIUS),
                    VehicleEntity::flaresActive)) {
                decoyed = true;
                decoyDir = new Vec3(dir.x + random.nextGaussian() * 0.4, dir.y - 0.3, dir.z + random.nextGaussian() * 0.4).normalize();
                break;
            }
        }
        if (decoyed) {
            setDeltaMovement(slerp(dir, decoyDir, 0.25).scale(speed));
            return;
        }
        Entity t = seekerTarget;
        if (t != null && (t.isRemoved() || !airTarget(t))) seekerTarget = t = null;
        if (t != null) {
            Vec3 c = t.getBoundingBox().getCenter();
            double eta = Math.min(20, c.distanceTo(position()) / speed);
            // (a piloted aircraft is moved by its pilot's client: its velocity shows in how far it moved since last tick)
            Vec3 vel = new Vec3(t.getX() - t.xo, t.getY() - t.yo, t.getZ() - t.zo);
            Vec3 lead = c.add(vel.scale(eta * 0.8));
            Vec3 want = lead.subtract(position()).normalize();
            double angle = Math.acos(Mth.clamp(dir.dot(want), -1, 1));
            double max = Math.toRadians(AAM_TURN);
            dir = angle <= max ? want : slerp(dir, want, max / angle);
        }
        setDeltaMovement(dir.scale(speed));
    }

    /** Wire guidance: turn towards whatever the gunner is looking at, accelerating to full speed after launch. */
    private void guide() {
        Vec3 v = getDeltaMovement();
        double speed = Math.min(2.4, v.length() + 0.09);
        Vec3 dir = v.normalize();
        if (!decoyed && life % 2 == 0) {
            // a helicopter dropping flares nearby: the seeker locks onto the flares and the missile wanders off
            for (VehicleEntity heli : level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(VehicleEntity.FLARE_RADIUS),
                    VehicleEntity::flaresActive)) {
                decoyed = true;
                Vec3 off = heli.position().subtract(position()).normalize();
                decoyDir = new Vec3(dir.x - off.x + random.nextGaussian() * 0.3, dir.y - 0.4, dir.z - off.z + random.nextGaussian() * 0.3).normalize();
                break;
            }
        }
        if (decoyed) {
            dir = slerp(dir, decoyDir, 0.25);
            setDeltaMovement(dir.scale(speed));
            return;
        }
        if (!(getOwner() instanceof LivingEntity) && seekerTarget != null) {
            // fired by a base defence post: its sight stays on the target and the missile follows the sight line
            if (seekerTarget.isRemoved()) seekerTarget = null;
            else {
                Vec3 want = seekerTarget.getBoundingBox().getCenter().subtract(position());
                if (want.lengthSqr() > 1) {
                    want = want.normalize();
                    double angle = Math.acos(Mth.clamp(dir.dot(want), -1, 1));
                    double max = Math.toRadians(5);
                    dir = angle <= max ? want : slerp(dir, want, max / angle);
                }
            }
            setDeltaMovement(dir.scale(speed));
            return;
        }
        // the sight: the gunner's own eyes, or the camera of the drone they fly from a terminal
        VehicleEntity drone = getOwner() instanceof LivingEntity op ? VehicleEntity.droneOf(op) : null;
        Vec3 sight = drone != null ? drone.cameraPos() : getOwner() != null ? getOwner().getEyePosition() : null;
        if (getOwner() instanceof LivingEntity gunner && gunner.isAlive() && sight.distanceTo(position()) < 260) {
            Vec3 eye = sight;
            Vec3 look = gunner.getLookAngle();
            BlockHitResult hit = level().clip(new ClipContext(eye, eye.add(look.scale(260)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, drone != null ? drone : gunner));
            Vec3 aim = hit.getLocation();
            Vec3 want = aim.subtract(position());
            if (want.lengthSqr() > 1) {
                want = want.normalize();
                double cos = Mth.clamp(dir.dot(want), -1, 1);
                double angle = Math.acos(cos);
                double max = Math.toRadians(5);
                dir = angle <= max ? want : slerp(dir, want, max / angle);
            }
        }
        setDeltaMovement(dir.scale(speed));
    }

    private static Vec3 slerp(Vec3 a, Vec3 b, double t) {
        return a.scale(1 - t).add(b.scale(t)).normalize();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (target instanceof BulletEntity || target instanceof ShellEntity || target instanceof SmokeScreenEntity
                || !super.canHitEntity(target)) return false;
        if (kind.fuse > 0) return false; // smoke grenades just fly through
        Entity owner = getOwner();
        if (owner instanceof VehicleEntity dv && dv.type.defense) {
            // the base's own guns: they fly past friends and their own post
            Entity t = target instanceof PartEntity<?> part ? part.getParent() : target;
            return t != dv && kind != Kind.CRAM && de.modernarms.fob.FobDefense.target(t);
        }
        if (owner instanceof LivingEntity op && VehicleEntity.droneOf(op) != null
                && (target instanceof PartEntity<?> part ? part.getParent() : target) == VehicleEntity.droneOf(op)) return false;
        if (owner != null && owner.isPassenger()) {
            Entity t = target instanceof PartEntity<?> part ? part.getParent() : target;
            if (t.getRootVehicle() == owner.getRootVehicle()) return false;
        }
        return true;
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        Entity owner = getOwner();
        Entity target = hit.getEntity() instanceof PartEntity<?> part ? part.getParent() : hit.getEntity();
        if (target instanceof VehicleEntity v) v.shellHit(this, kind, owner);
        else if (kind.directDamage > 0) target.hurt(damageSources().explosion(this, owner), kind.directDamage * damageScale);
    }

    @Override
    protected void onHit(HitResult result) {
        if (result instanceof BlockHitResult bh && result.getType() == HitResult.Type.BLOCK
                && de.modernarms.world.SeeThroughClip.mesh(level().getBlockState(bh.getBlockPos()))) {
            // wire mesh (a chain-link fence, barbed wire) does not stop a round: on to whatever lies behind it
            BlockHitResult past = level().clip(new de.modernarms.world.SeeThroughClip(position(), position().add(getDeltaMovement()),
                    ClipContext.Fluid.NONE, this));
            if (past.getType() == HitResult.Type.MISS) return;
            result = past;
        }
        super.onHit(result);
        if (!(level() instanceof ServerLevel sl) || isRemoved()) return;
        if (kind.fuse > 0) {
            if (result.getType() == HitResult.Type.BLOCK) burstSmoke();
            return;
        }
        if (kind == Kind.MORTAR_SMOKE) {
            smokeScreen(sl, result.getLocation().add(getDeltaMovement().normalize().scale(-0.4)));
            return;
        }
        if (kind == Kind.MORTAR_FLARE) {
            popFlare();
            return;
        }
        if (kind == Kind.CRAM) {
            Vec3 at = result.getLocation();
            sl.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.01);
            discard();
            return;
        }
        Vec3 c = result.getLocation();
        // pull back a little so the blast happens in front of the wall, not inside it
        c = c.add(getDeltaMovement().normalize().scale(-0.25));
        if (kind.blast > 0) {
            detonate(c);
        } else {
            // kinetic penetrator: a cloud of dust and debris, a crack - and a gouge in soft blocks
            if (result instanceof BlockHitResult bh) {
                var state = sl.getBlockState(bh.getBlockPos());
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), c.x, c.y, c.z, 30, 0.3, 0.3, 0.3, 0.2);
                // straight through dirt, wood and the like, a few blocks deep - and on to whatever is behind them
                Vec3 dir = getDeltaMovement().normalize();
                Vec3 end = position().add(getDeltaMovement());
                BlockHitResult at = bh;
                boolean through = false;
                while (pierced < AP_PIERCE
                        && de.modernarms.world.TerrainDamage.pierce(sl, at.getBlockPos(), AP_PIERCE_RESISTANCE, this, getOwner())) {
                    pierced++;
                    var next = sl.clip(new net.minecraft.world.level.ClipContext(at.getLocation().add(dir.scale(0.01)), end,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this));
                    if (next.getType() == HitResult.Type.MISS) {
                        through = true;
                        break;
                    }
                    at = next;
                }
                if (through) {
                    setDeltaMovement(getDeltaMovement().scale(0.8));
                    sl.playSound(null, c.x, c.y, c.z, ModSounds.SHELL_IMPACT.get(), SoundSource.NEUTRAL, 2f, 1.1f + random.nextFloat() * 0.2f);
                    return;
                }
                c = at.getLocation().add(dir.scale(-0.25));
            }
            sl.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            sl.playSound(null, c.x, c.y, c.z, ModSounds.SHELL_IMPACT.get(), SoundSource.NEUTRAL, 3f, 0.9f + random.nextFloat() * 0.2f);
            NoiseHandler.noise(sl, getOwner() instanceof LivingEntity le ? le : null, c, 40);
        }
        discard();
    }

    /** Most a 120 mm penetrator goes through, and the toughest block it smashes (planks 3, logs 2, dirt 0.5). */
    public static final int AP_PIERCE = 4;
    public static final double AP_PIERCE_RESISTANCE = 3.5;

    /** What the burst does to the ground and walls (see {@link de.modernarms.world.TerrainDamage}). */
    private void terrain(ServerLevel sl, Vec3 c) {
        Entity owner = getOwner();
        if (owner instanceof VehicleEntity dv && dv.type.defense) return; // the base's own guns leave the ground alone
        Vec3 dir = getDeltaMovement();
        switch (kind) {
            case HE_25MM, HE_30MM -> de.modernarms.world.TerrainDamage.crater(sl, c, 1.1, 2.2, this, owner);
            case HE_40MM, HE_40_GUN -> de.modernarms.world.TerrainDamage.crater(sl, c, 1.8, 3.5, this, owner);
            case HE_105 -> de.modernarms.world.TerrainDamage.crater(sl, c, 2.5, 6.5, this, owner);
            case LAW -> {
                de.modernarms.world.TerrainDamage.punch(sl, c, dir, 2.2, 7, this, owner);
                de.modernarms.world.TerrainDamage.crater(sl, c, 1.0, 2.5, this, owner);
            }
            case PZF3 -> {
                de.modernarms.world.TerrainDamage.punch(sl, c, dir, 3.6, 11, this, owner);
                de.modernarms.world.TerrainDamage.crater(sl, c, 1.3, 2.8, this, owner);
            }
            case RPG -> {
                de.modernarms.world.TerrainDamage.punch(sl, c, dir, 3.0, 9, this, owner);
                de.modernarms.world.TerrainDamage.crater(sl, c, 1.2, 2.5, this, owner);
            }
            case ATGM -> {
                de.modernarms.world.TerrainDamage.punch(sl, c, dir, 3.5, 10, this, owner);
                de.modernarms.world.TerrainDamage.crater(sl, c, 1.3, 3, this, owner);
            }
            case ROCKET_70MM -> de.modernarms.world.TerrainDamage.crater(sl, c, 2.0, 5, this, owner);
            case BALLISTIC -> de.modernarms.world.TerrainDamage.crater(sl, c, 5.4, 11, this, owner);
            case HE_155 -> de.modernarms.world.TerrainDamage.crater(sl, c, 4.2, 9.5, this, owner);
            case BOMB -> de.modernarms.world.TerrainDamage.crater(sl, c, 4.3, 9.5, this, owner);
            case HE_120 -> de.modernarms.world.TerrainDamage.crater(sl, c, 2.6, 7, this, owner);
            case MORTAR_81 -> de.modernarms.world.TerrainDamage.crater(sl, c, 2.8, 6.5, this, owner);
            case ARTY -> de.modernarms.world.TerrainDamage.crater(sl, c, 3.6, 8.5, this, owner);
            default -> {
            }
        }
    }

    /** Goes off right here without flying there (a long-range warhead coming down where the land isn't running). */
    public void detonateNow(Vec3 c) {
        detonate(c);
    }

    private void detonate(Vec3 c) {
        if (!(level() instanceof ServerLevel sl)) return;
        sl.explode(this, null, null, c.x, c.y, c.z, kind.blast, false, Level.ExplosionInteraction.NONE,
                de.modernarms.registry.ModParticles.FIREBALL.get(), de.modernarms.registry.ModParticles.FIREBALL.get(), ModSounds.GRENADE_EXPLOSION);
        de.modernarms.world.Effects.explosion(sl, c, kind.blast);
        terrain(sl, c);
        LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
        for (int i = 0; i < kind.fragments; i++) {
            double y = random.nextDouble() * 1.2 - 0.2;
            double r = Math.sqrt(Math.max(0, 1 - y * y));
            double a = random.nextDouble() * Math.PI * 2;
            Vec3 dir = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            BulletEntity frag = new BulletEntity(sl, shooter, 4.5f * damageScale, 0.2f, 1f, 4f, 0.05f);
            frag.setDiameter(4f);
            frag.setFragment(14);
            frag.launch(c.add(dir.scale(0.2)), dir, 350f + random.nextFloat() * 200f);
            sl.addFreshEntity(frag);
        }
        NoiseHandler.noise(sl, shooter, c, kind.blast >= 3 ? 80 : 56);
    }

    /** Smoke bomb: a ring of clouds around the point of impact, wider than a vehicle's screen. */
    private void smokeScreen(ServerLevel sl, Vec3 c) {
        sl.addFreshEntity(new SmokeScreenEntity(sl, c.add(0, 0.5, 0)));
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + random.nextDouble() * 0.6;
            sl.addFreshEntity(new SmokeScreenEntity(sl, c.add(Math.cos(a) * 4.5, 0.5, Math.sin(a) * 4.5)));
        }
        sl.sendParticles(ParticleTypes.POOF, c.x, c.y + 0.3, c.z, 20, 0.6, 0.2, 0.6, 0.08);
        sl.playSound(null, c.x, c.y, c.z, ModSounds.SMOKE_LAUNCH.get(), SoundSource.NEUTRAL, 2f, 0.7f);
        discard();
    }

    /** Illumination bomb: the expelling charge pops, the flare under its parachute takes over. */
    private void popFlare() {
        if (level() instanceof ServerLevel sl) {
            Vec3 at = position();
            sl.addFreshEntity(new IllumFlareEntity(sl, at, getDeltaMovement().multiply(0.15, 0, 0.15)));
            sl.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.05);
            sl.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 4f, 0.7f);
        }
        discard();
    }

    private void burstSmoke() {
        if (level() instanceof ServerLevel sl) {
            SmokeScreenEntity cloud = new SmokeScreenEntity(sl, position());
            sl.addFreshEntity(cloud);
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.GRENADE_BOUNCE.get(), SoundSource.NEUTRAL, 1f, 0.6f);
        }
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Kind", kind.name());
        tag.putInt("Life", life);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        try {
            kind = Kind.valueOf(tag.getString("Kind"));
        } catch (IllegalArgumentException ignored) {
        }
        life = tag.getInt("Life");
    }
}
