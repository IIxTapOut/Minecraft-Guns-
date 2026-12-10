package de.modernarms.silo;

import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.world.SeeThroughClip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.UUID;

/**
 * The cruise missile from the base's silo, in flight. It climbs out of the shaft on its booster, pitches over towards
 * the target, throws the booster off, swings its wings out and goes on on its turbofan, low and level some sixty
 * blocks over the land. Out of everyone's sight, and still far from the target, it hands over to {@link CruiseStrikes}
 * (the long middle of the flight is not simulated block by block); a few hundred blocks short of the target it comes
 * back, flies the last stretch in, pops up and dives onto the point. What it hits gets the biggest blast in the arsenal
 * (see {@link CruiseStrikes#impact}).
 */
public class CruiseMissileEntity extends Entity {
    /** Climb speed at the end of the boost, cruise speed, speed in the dive (blocks per tick). */
    public static final double BOOST_TOP = 2.4, CRUISE = 4.0, DIVE = 4.6;
    /** Height above the shaft at which it pitches over; cruise height over the land and over the shaft. */
    public static final double PITCH_OVER = 32, OVER_LAND = 45, OVER_SILO = 45;
    /** Turn rate (degrees per tick) in the pitch-over and the cruise, in the terminal dive. */
    public static final double TURN = 3.2, TURN_BOOST = 5.0, TURN_DIVE = 7.0;
    /** Horizontal distance to the target where it pops up and dives. */
    public static final double DIVE_AT = 70;
    /** It leaves the simulation when it is this far from the silo and further than HANDOVER from the target. */
    public static final double LEAVE = 200, HANDOVER = 600;
    /** Where it comes back: this far short of the target, along its course. */
    public static final double REENTRY = 320;
    /** Speed on the part of the flight nobody sees (blocks per tick, about 720 km/h). */
    public static final double VIRTUAL = 10;
    /** Distance from the middle to the nose and to the tail (blocks), to place the trail and the fuze. */
    public static final double NOSE = 4.4, TAIL = 2.8, BOOSTER_TAIL = 4.9;
    /** Gives up after this long (a missile that never finds its target blows up where it is). */
    public static final int MAX_LIFE = 20 * 240;

    /** 0 boost (booster on, burning), 1 cruise (wings out), 2 the dive. */
    private static final EntityDataAccessor<Byte> STAGE = SynchedEntityData.defineId(CruiseMissileEntity.class, EntityDataSerializers.BYTE);
    private static final TicketType<ChunkPos> FLIGHT = TicketType.create("modernarms_cruise", Comparator.comparingLong(ChunkPos::toLong), 60);

    private Vec3 target = Vec3.ZERO, origin = Vec3.ZERO;
    @Nullable
    private UUID owner;
    private int life;
    /** Came back from the unseen middle of the flight: it does not leave again. */
    private boolean back;
    private int deployed;

    public CruiseMissileEntity(EntityType<? extends CruiseMissileEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** A missile lifting off the stand at `at` (its middle), for the point `to` (x, z; the ground is found later). */
    public CruiseMissileEntity(Level level, Vec3 at, Vec3 to, @Nullable UUID owner) {
        this(ModEntities.CRUISE_MISSILE.get(), level);
        setPos(at.x, at.y, at.z);
        origin = at;
        target = to;
        this.owner = owner;
        setDeltaMovement(0, 0.04, 0);
        setXRot(-90f);
        xRotO = -90f;
    }

    /** The missile back over the land near its target, flying in (see CruiseStrikes). */
    public static CruiseMissileEntity reentry(ServerLevel level, Vec3 at, Vec3 to, Vec3 vel, @Nullable UUID owner) {
        CruiseMissileEntity m = new CruiseMissileEntity(ModEntities.CRUISE_MISSILE.get(), level);
        m.setPos(at.x, at.y, at.z);
        m.origin = at;
        m.target = to;
        m.owner = owner;
        m.back = true;
        m.life = 200;
        m.deployed = 20;
        m.setDeltaMovement(vel);
        m.entityData.set(STAGE, (byte) 1);
        m.face(vel);
        m.xRotO = m.getXRot();
        m.yRotO = m.getYRot();
        return m;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(STAGE, (byte) 0);
    }

    public int stage() {
        return entityData.get(STAGE);
    }

    /** How far the wings have swung out (0..1, for the renderer). */
    public float wings(float partial) {
        return stage() == 0 ? 0 : Mth.clamp((deployed + partial) / 10f, 0, 1);
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public Vec3 target() {
        return target;
    }

    /** Total flight time in ticks over a distance (for the console and the message). */
    public static int flightTicks(double d) {
        double climb = 70;
        if (d <= HANDOVER + LEAVE) return (int) Math.round(climb + d / CRUISE + 25);
        return (int) Math.round(climb + LEAVE / CRUISE + (d - LEAVE - REENTRY) / VIRTUAL + REENTRY / CRUISE + 25);
    }

    private void face(Vec3 v) {
        double h = v.horizontalDistance();
        setYRot((float) Math.toDegrees(Math.atan2(-v.x, v.z)));
        setXRot((float) -Math.toDegrees(Math.atan2(v.y, h)));
    }

    /** The direction it points (nose). */
    public Vec3 heading() {
        return Vec3.directionFromRotation(getXRot(), getYRot());
    }

    @Override
    public void tick() {
        xRotO = getXRot();
        yRotO = getYRot();
        xo = getX();
        yo = getY();
        zo = getZ();
        super.tick();
        life++;
        if (stage() > 0 && deployed < 10) deployed++;
        if (level().isClientSide) {
            trail();
            return;
        }
        ServerLevel sl = (ServerLevel) level();
        Vec3 v = steer(sl);
        setDeltaMovement(v);
        face(v);
        if (life % 4 == 0) {
            // keep the land along the course alive, or it would hang at the edge of the simulated area; the chunks
            // well ahead are asked for early, so that land nobody has seen yet is generated by the time it gets there
            // (a wider ring and further ahead than strictly needed: on a busy server the land takes a few ticks to
            // come alive, and a missile that flies into land that is not simulated stops there for good)
            for (int k : new int[]{0, 8, 16, 24, 32, 48, 64}) {
                ChunkPos cp = new ChunkPos(BlockPos.containing(position().add(v.scale(k))));
                sl.getChunkSource().addRegionTicket(FLIGHT, cp, 3, cp);
            }
        }
        // the fuze: whatever is in front of the nose on this tick's stretch
        Vec3 nose = position().add(heading().scale(NOSE));
        Vec3 next = nose.add(v);
        if (life > 8) {
            BlockHitResult hit = sl.clip(new SeeThroughClip(nose, next, ClipContext.Fluid.ANY, this));
            Entity struck = struck(sl, nose, hit.getType() == HitResult.Type.MISS ? next : hit.getLocation());
            if (struck != null) {
                CruiseStrikes.impact(sl, struck.getBoundingBox().getCenter(), this, owner);
                discard();
                return;
            }
            if (hit.getType() != HitResult.Type.MISS) {
                CruiseStrikes.impact(sl, hit.getLocation().subtract(v.normalize().scale(0.5)), this, owner);
                discard();
                return;
            }
        }
        if (life > MAX_LIFE || getY() < level().getMinBuildHeight()) {
            CruiseStrikes.impact(sl, position(), this, owner);
            discard();
            return;
        }
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        if (stage() == 1 && life % 30 == 0) sl.playSound(null, getX(), getY(), getZ(), ModSounds.CRUISE_ENGINE.get(), SoundSource.NEUTRAL, 6f, 1f);
        handOver(sl);
    }

    /** Something solid in the way of the nose: a vehicle or a living thing (not the missile's own trail). */
    @Nullable
    private Entity struck(ServerLevel sl, Vec3 from, Vec3 to) {
        AABB box = new AABB(from, to).inflate(0.6);
        for (Entity e : sl.getEntities(this, box, e -> e.isAlive() && (e instanceof LivingEntity || e instanceof VehicleEntity))) {
            if (e.getBoundingBox().inflate(0.4).clip(from, to).isPresent()) return e;
        }
        return null;
    }

    /** The flight: boost, pitch-over, cruise at its height over the land, pop-up and dive. */
    private Vec3 steer(ServerLevel sl) {
        Vec3 v = getDeltaMovement();
        int st = stage();
        Vec3 flat = new Vec3(target.x - getX(), 0, target.z - getZ());
        double dist = flat.length();
        Vec3 course = dist > 1e-3 ? flat.scale(1 / dist) : heading().multiply(1, 0, 1).normalize();
        if (st == 0) {
            double climbed = getY() - origin.y;
            if (climbed < PITCH_OVER) {
                // straight up out of the shaft, faster and faster
                double up = Math.min(BOOST_TOP, v.y + (life < 6 ? 0.03 : 0.07));
                return new Vec3(0, up, 0);
            }
            // pitch over towards the target; the booster burns out once it is nearly level
            Vec3 want = course.add(0, 0.12, 0).normalize();
            double speed = Math.min(CRUISE, v.length() + 0.06);
            Vec3 dir = turn(v.normalize(), want, TURN_BOOST);
            if (dir.y < 0.25) separate(sl);
            return dir.scale(speed);
        }
        if (st == 1 && dist < DIVE_AT) {
            entityData.set(STAGE, (byte) 2);
            Vec3 g = ground(sl);
            sl.playSound(null, g.x, g.y + 8, g.z, ModSounds.MORTAR_WHISTLE.get(), SoundSource.NEUTRAL, 10f, 0.55f);
            st = 2;
        }
        if (st == 2) {
            // pop up a little, then straight down onto the point
            Vec3 g = ground(sl);
            Vec3 to = g.subtract(position().add(heading().scale(NOSE)));
            Vec3 want = dist > DIVE_AT * 0.6 ? course.add(0, 0.35, 0).normalize() : to.normalize();
            return turn(v.normalize(), want, TURN_DIVE).scale(Math.min(DIVE, v.length() + 0.08));
        }
        // cruise: hold the height over the land ahead (and never below the height it left the silo at)
        double h = Math.max(origin.y + OVER_SILO, groundAhead(sl, course) + OVER_LAND);
        double climb = Mth.clamp((h - getY()) * 0.06, -0.9, 0.6);
        Vec3 want = new Vec3(course.x, climb, course.z).normalize();
        return turn(v.normalize(), want, TURN).scale(CRUISE);
    }

    /** The booster has burnt out: it falls away in a puff of smoke, the wings swing out, the turbofan takes over. */
    private void separate(ServerLevel sl) {
        entityData.set(STAGE, (byte) 1);
        deployed = 0;
        Vec3 tail = position().subtract(heading().scale(BOOSTER_TAIL - 1));
        sl.sendParticles(ParticleTypes.CLOUD, tail.x, tail.y, tail.z, 30, 0.6, 0.6, 0.6, 0.04);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, tail.x, tail.y, tail.z, 20, 0.5, 0.5, 0.5, 0.02);
        sl.playSound(null, tail.x, tail.y, tail.z, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.NEUTRAL, 6f, 0.5f);
    }

    /** The highest land a little ahead on the course (the missile's own height if that land is not loaded). */
    private double groundAhead(ServerLevel sl, Vec3 course) {
        double top = -1e9;
        for (int k : new int[]{0, 20, 40, 70}) {
            int x = Mth.floor(getX() + course.x * k), z = Mth.floor(getZ() + course.z * k);
            if (!sl.hasChunk(x >> 4, z >> 4)) continue;
            top = Math.max(top, sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
        }
        return top > -1e8 ? top : getY() - OVER_LAND;
    }

    /** The point it dives onto: the ground (or the top of what stands there) under the target. */
    private Vec3 ground(ServerLevel sl) {
        int x = Mth.floor(target.x), z = Mth.floor(target.z);
        double y = sl.hasChunk(x >> 4, z >> 4) ? sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) : getY() - 60;
        return new Vec3(target.x, y, target.z);
    }

    /** Turns a direction towards another by at most `deg` degrees. */
    static Vec3 turn(Vec3 from, Vec3 to, double deg) {
        double cos = Mth.clamp(from.dot(to), -1, 1);
        double ang = Math.acos(cos);
        double max = Math.toRadians(deg);
        if (ang <= max || ang < 1e-6) return to;
        double t = max / ang;
        return from.scale(Math.sin((1 - t) * ang)).add(to.scale(Math.sin(t * ang))).scale(1 / Math.sin(ang)).normalize();
    }

    /**
     * Far from the silo, far from the target and nobody near enough to see it: the middle of the flight goes on out of
     * sight (CruiseStrikes brings it back short of the target).
     */
    /**
     * A missile on its way in that the land unloads under (a busy server that did not keep up with its course) would
     * be stuck there for good: its warhead goes off on the target all the same (see {@link CruiseStrikes#lost}).
     */
    @Override
    public void remove(RemovalReason reason) {
        if (back && reason == RemovalReason.UNLOADED_TO_CHUNK && level() instanceof ServerLevel sl && target != null)
            CruiseStrikes.lost(sl, target, owner, getUUID());
        super.remove(reason);
    }

    private void handOver(ServerLevel sl) {
        if (back || stage() != 1) return;
        double fromSilo = position().subtract(origin).horizontalDistance();
        double toTarget = new Vec3(target.x - getX(), 0, target.z - getZ()).length();
        if (fromSilo < LEAVE || toTarget < HANDOVER) return;
        for (var p : sl.players()) if (p.position().distanceToSqr(position()) < 160 * 160) return;
        double left = toTarget - REENTRY;
        float bearing = (float) Math.toDegrees(Math.atan2(-(target.x - getX()), target.z - getZ()));
        CruiseStrikes.schedule(sl, target, owner, (int) Math.ceil(left / VIRTUAL), bearing, getY() - groundAhead(sl, getDeltaMovement().multiply(1, 0, 1).normalize()));
        discard();
    }

    /** Fire and smoke behind it (client). */
    private void trail() {
        RandomSource r = random;
        Vec3 dir = heading();
        Vec3 now = position(), before = new Vec3(xo, yo, zo);
        if (stage() == 0) {
            // the booster: a long, bright flame and a thick column of pale smoke that hangs in the sky
            for (int i = 0; i < 4; i++) {
                Vec3 p = before.lerp(now, i / 4.0).subtract(dir.scale(BOOSTER_TAIL + 0.3));
                de.modernarms.client.fx.ExplosionFx.particle(de.modernarms.registry.ModParticles.AFTERBURNER.get(), p.x, p.y, p.z,
                        -dir.x * 0.6, -dir.y * 0.6, -dir.z * 0.6, 2.2f);
                de.modernarms.client.fx.ExplosionFx.particle(de.modernarms.registry.ModParticles.FIREBALL.get(), p.x + r.nextGaussian() * 0.15,
                        p.y, p.z + r.nextGaussian() * 0.15, -dir.x * 0.25, -dir.y * 0.25, -dir.z * 0.25, 1.4f);
                de.modernarms.client.fx.ExplosionFx.particle(de.modernarms.registry.ModParticles.SCREEN_SMOKE.get(), p.x + r.nextGaussian() * 0.3,
                        p.y + r.nextGaussian() * 0.3, p.z + r.nextGaussian() * 0.3, r.nextGaussian() * 0.02, 0.01, r.nextGaussian() * 0.02, 1.3f);
            }
        } else if (life % 2 == 0) {
            // the turbofan: a faint hot haze
            Vec3 p = now.subtract(dir.scale(TAIL + 0.4));
            de.modernarms.client.fx.ExplosionFx.particle(de.modernarms.registry.ModParticles.EXHAUST.get(), p.x, p.y, p.z,
                    -dir.x * 0.1, 0, -dir.z * 0.1, 1.2f);
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 640 * 640;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(6);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        target = new Vec3(tag.getDouble("tx"), tag.getDouble("ty"), tag.getDouble("tz"));
        origin = new Vec3(tag.getDouble("ox"), tag.getDouble("oy"), tag.getDouble("oz"));
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        life = tag.getInt("life");
        back = tag.getBoolean("back");
        entityData.set(STAGE, tag.getByte("stage"));
        deployed = 10;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putDouble("tx", target.x);
        tag.putDouble("ty", target.y);
        tag.putDouble("tz", target.z);
        tag.putDouble("ox", origin.x);
        tag.putDouble("oy", origin.y);
        tag.putDouble("oz", origin.z);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putInt("life", life);
        tag.putBoolean("back", back);
        tag.putByte("stage", (byte) stage());
    }
}
