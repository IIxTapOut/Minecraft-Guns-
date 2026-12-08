package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.network.FlashPayload;
import de.modernarms.network.ModNetwork;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/**
 * Thrown grenade. Bounces and rolls with simple rigid-body physics (no sticking to walls) and goes off when its fuse
 * has burnt down - the fuse starts when the pin is pulled, not when it lands.
 * <ul>
 *     <li>FRAG: a modest blast (lethal within ~2-3 blocks) plus real fragments that use the bullet system, so cover
 *     protects and fragments hit whatever they reach, including the thrower.</li>
 *     <li>FLASH: blinds players depending on distance, line of sight and whether they looked at it; mobs lose their
 *     target and are stunned for a few seconds. No damage.</li>
 *     <li>SMOKE: the canister lies there hissing for {@link #SMOKE_TICKS} ticks and builds a thick cloud nobody sees
 *     through - mobs lose a target behind it and cannot pick one through it. No damage.</li>
 *     <li>ILLUM: a flare that burns on the ground for half a minute and lights up a wide circle around it.</li>
 *     <li>INCENDIARY: burning filler that lies there for {@link #FIRE_TICKS} ticks and sets everything close by alight;
 *     with full terrain damage it also starts fires around it.</li>
 * </ul>
 */
public class GrenadeEntity extends ThrowableItemProjectile {
    public enum Kind { FRAG, FLASH, SMOKE, ILLUM, INCENDIARY }

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(GrenadeEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BURNING = SynchedEntityData.defineId(GrenadeEntity.class, EntityDataSerializers.BOOLEAN);
    /** How long a smoke canister keeps pouring out smoke, and how often it adds to the cloud. */
    public static final int SMOKE_TICKS = 300, SMOKE_PUFF = 70;
    /** How long an incendiary keeps burning, and how far its flames reach. */
    public static final int FIRE_TICKS = 200;
    public static final double FIRE_RADIUS = 3.0;
    private int smoking;
    public static final int FRAGMENTS = 40;
    public static final String STUN_TAG = "modernarms_stun";

    private int fuse = 80;
    private float spin;

    public GrenadeEntity(EntityType<? extends GrenadeEntity> type, Level level) {
        super(type, level);
    }

    public GrenadeEntity(Level level, LivingEntity thrower, Kind kind, int fuse) {
        super(ModEntities.GRENADE.get(), level);
        if (thrower != null) {
            setOwner(thrower);
            setPos(thrower.getX(), thrower.getEyeY() - 0.1, thrower.getZ());
        }
        this.fuse = fuse;
        entityData.set(KIND, (byte) kind.ordinal());
        setItem(new net.minecraft.world.item.ItemStack(getDefaultItem()));
    }

    public Kind kind() {
        return Kind.values()[Mth.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
    }

    public int fuse() {
        return fuse;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(KIND, (byte) 0);
        b.define(BURNING, false);
    }

    @Override
    protected Item getDefaultItem() {
        if (entityData == null) return ModItems.FRAG_GRENADE.get();
        return switch (kind()) {
            case FLASH -> ModItems.FLASHBANG.get();
            case SMOKE -> ModItems.SMOKE_GRENADE.get();
            case ILLUM -> ModItems.ILLUM_GRENADE.get();
            case INCENDIARY -> ModItems.INCENDIARY_GRENADE.get();
            default -> ModItems.FRAG_GRENADE.get();
        };
    }

    public float spin(float partial) {
        return spin + (onGround() ? 0 : partial * 25f);
    }

    @Override
    public void tick() {
        baseTick();
        Vec3 v = getDeltaMovement();
        if (!isNoGravity()) v = v.add(0, -0.05, 0);
        if (isInWater()) v = v.scale(0.8);

        // bounce off entities in the way (server decides, clients follow the position updates)
        if (!level().isClientSide && v.lengthSqr() > 0.01) {
            Vec3 from = position(), to = from.add(v);
            EntityHitResult eh = ProjectileUtil.getEntityHitResult(level(), this, from, to,
                    getBoundingBox().expandTowards(v).inflate(0.3), this::canHitEntity, 0.1f);
            if (eh != null && !(tickCount < 6 && eh.getEntity() == getOwner())) {
                v = v.scale(-0.25).add(0, 0.05, 0);
                playBounce(0.4f);
            }
        }

        Vec3 before = position();
        move(MoverType.SELF, v);
        Vec3 moved = position().subtract(before);
        boolean hitX = Math.abs(moved.x - v.x) > 1e-5, hitZ = Math.abs(moved.z - v.z) > 1e-5;
        double nx = hitX ? -v.x * 0.35 : v.x;
        double nz = hitZ ? -v.z * 0.35 : v.z;
        double ny = v.y;
        if (verticalCollision) {
            ny = Math.abs(v.y) < 0.14 ? 0 : -v.y * 0.3;
            if (v.y < -0.14) playBounce((float) Math.min(1, -v.y));
        }
        if ((hitX || hitZ) && v.horizontalDistanceSqr() > 0.02) playBounce((float) Math.min(1, v.horizontalDistance()));
        double friction = onGround() ? 0.72 : 0.985;
        setDeltaMovement(nx * friction, ny * (onGround() ? 1 : 0.985), nz * friction);
        if (!onGround()) spin += 25f;

        if (level().isClientSide) {
            if (kind() == Kind.FRAG && tickCount % 3 == 0) {
                level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.15, getZ(), 0, 0.01, 0);
            }
            if (smokingNow()) {
                if (kind() == Kind.INCENDIARY) flames();
                else canisterSmoke();
            }
            return;
        }
        if (kind() == Kind.SMOKE && smokingNow()) {
            smokeTick((ServerLevel) level());
            return;
        }
        if (kind() == Kind.INCENDIARY && smokingNow()) {
            fireTick((ServerLevel) level());
            return;
        }
        if (--fuse <= 0) {
            detonate();
            if (kind() != Kind.SMOKE && kind() != Kind.INCENDIARY) discard();
        }
    }

    private void playBounce(float strength) {
        if (level().isClientSide || strength < 0.08f) return;
        level().playSound(null, getX(), getY(), getZ(), ModSounds.GRENADE_BOUNCE.get(), SoundSource.NEUTRAL,
                0.4f + strength * 0.6f, 0.9f + random.nextFloat() * 0.2f);
    }

    // ------------------------------------------------------------------ detonation

    public void detonate() {
        if (!(level() instanceof ServerLevel sl)) return;
        if (kind() == Kind.SMOKE) {
            // no bang: the canister pops and starts to hiss
            entityData.set(BURNING, true);
            smoking = 0;
            sl.playSound(null, getX(), getY(), getZ(), ModSounds.SMOKE_LAUNCH.get(), SoundSource.NEUTRAL, 0.7f, 1.4f);
            return;
        }
        if (kind() == Kind.ILLUM) {
            // the flare pops and lies there burning: the illumination round's flare, on the ground
            sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 0.8f, 1.3f);
            sl.addFreshEntity(new de.modernarms.vehicle.IllumFlareEntity(sl, position().add(0, 0.2, 0), Vec3.ZERO, true));
            return;
        }
        if (kind() == Kind.INCENDIARY) {
            entityData.set(BURNING, true);
            smoking = 0;
            sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 1.2f, 0.8f);
            sl.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 40, 1.0, 0.3, 1.0, 0.08);
            sl.sendParticles(ParticleTypes.LAVA, getX(), getY() + 0.3, getZ(), 12, 0.6, 0.2, 0.6, 0.1);
            if (TerrainDamage_full(sl)) ignite(sl);
            de.modernarms.gun.NoiseHandler.noise(sl, getOwner() instanceof LivingEntity le ? le : null, position(), 24);
            return;
        }
        if (kind() == Kind.FLASH) flash(sl);
        else frag(sl);
        de.modernarms.gun.NoiseHandler.noise(sl, getOwner() instanceof LivingEntity le ? le : null, position(), kind() == Kind.FLASH ? 40 : 56);
    }

    private boolean TerrainDamage_full(ServerLevel sl) {
        return de.modernarms.world.TerrainDamage.mode(sl, getOwner()) == de.modernarms.world.TerrainDamage.Mode.FULL;
    }

    /** Starts fires on the ground around it (only with full terrain damage): vanilla fire, which may spread. */
    private void ignite(ServerLevel sl) {
        BlockPos c = blockPosition();
        int r = (int) Math.ceil(FIRE_RADIUS - 0.5);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > (FIRE_RADIUS - 0.5) * (FIRE_RADIUS - 0.5) || random.nextInt(3) == 0) continue;
                for (int dy = 2; dy >= -2; dy--) {
                    BlockPos p = c.offset(dx, dy, dz);
                    if (sl.getBlockState(p).isAir() && net.minecraft.world.level.block.BaseFireBlock.canBePlacedAt(sl, p, net.minecraft.core.Direction.UP)) {
                        sl.setBlockAndUpdate(p, net.minecraft.world.level.block.BaseFireBlock.getState(sl, p));
                        break;
                    }
                }
            }
    }

    /** The incendiary burning: everything within reach catches fire, the filler hisses and crackles. */
    private void fireTick(ServerLevel sl) {
        if (smoking % 10 == 0 && smoking < FIRE_TICKS) {
            AABB box = new AABB(position(), position()).inflate(FIRE_RADIUS, 1.5, FIRE_RADIUS);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator()
                    && e.distanceToSqr(this) <= FIRE_RADIUS * FIRE_RADIUS && !e.fireImmune())) {
                if (e.isInWaterRainOrBubble()) continue;
                e.igniteForSeconds(6);
                e.hurt(sl.damageSources().inFire(), 1.5f);
            }
        }
        if (smoking % 20 == 0 && smoking < FIRE_TICKS)
            sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.FIRE_AMBIENT, SoundSource.NEUTRAL, 1.5f, 0.8f);
        if (isInWater() || ++smoking >= FIRE_TICKS) discard();
    }

    /** Client: a pool of flames around the canister. */
    private void flames() {
        for (int i = 0; i < 3; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * (FIRE_RADIUS - 0.4);
            level().addParticle(ParticleTypes.FLAME, getX() + Math.cos(a) * d, getY() + 0.1, getZ() + Math.sin(a) * d,
                    0, 0.02 + random.nextDouble() * 0.03, 0);
        }
        if (tickCount % 3 == 0) level().addParticle(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.4, getZ(), 0, 0.06, 0);
        if (tickCount % 5 == 0) level().addParticle(ParticleTypes.LAVA, getX(), getY() + 0.2, getZ(), 0, 0, 0);
    }

    /** A smoke canister going: pouring out smoke (the clouds that block sight are added every few seconds). */
    public boolean smokingNow() {
        return entityData.get(BURNING);
    }

    private void smokeTick(ServerLevel sl) {
        if (smoking % SMOKE_PUFF == 0 && smoking < SMOKE_TICKS) {
            // each new cloud starts where the canister lies and drifts off with the breeze
            sl.addFreshEntity(new de.modernarms.vehicle.SmokeScreenEntity(sl, position().add(0, 1.0, 0)));
        }
        if (smoking % 20 == 0 && smoking < SMOKE_TICKS)
            sl.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL,
                    0.35f, 0.55f + random.nextFloat() * 0.1f);
        if (++smoking >= SMOKE_TICKS + 40) discard();
    }

    /** Client: a thick jet of smoke from the canister. */
    private void canisterSmoke() {
        if (tickCount % 2 != 0) return;
        level().addParticle(de.modernarms.registry.ModParticles.SCREEN_SMOKE.get(), getX(), getY() + 0.3, getZ(),
                (random.nextDouble() - 0.5) * 0.12, 0.05 + random.nextDouble() * 0.05, (random.nextDouble() - 0.5) * 0.12);
    }

    private void frag(ServerLevel sl) {
        Vec3 c = position().add(0, 0.15, 0);
        sl.explode(this, null, null, c.x, c.y, c.z, 2.5f, false, Level.ExplosionInteraction.NONE,
                de.modernarms.registry.ModParticles.FIREBALL.get(), de.modernarms.registry.ModParticles.FIREBALL.get(), ModSounds.GRENADE_EXPLOSION);
        de.modernarms.world.Effects.explosion(sl, c, 2.0f);
        de.modernarms.world.TerrainDamage.crater(sl, c, 1.9, 3.2, this, getOwner());
        LivingEntity owner = getOwner() instanceof LivingEntity le ? le : null;
        for (int i = 0; i < FRAGMENTS; i++) {
            // roughly uniform on the sphere, but the ground reflects most of the downward half
            double y = random.nextDouble() * 1.3 - 0.3;
            double r = Math.sqrt(Math.max(0, 1 - y * y));
            double a = random.nextDouble() * Math.PI * 2;
            Vec3 dir = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            BulletEntity frag = new BulletEntity(sl, owner, 5f, 0.2f, 1f, 4f, 0.05f);
            frag.setDiameter(4f);
            frag.setFragment(18);
            frag.launch(c.add(dir.scale(0.2)), dir, 350f + random.nextFloat() * 250f);
            sl.addFreshEntity(frag);
        }
    }

    private void flash(ServerLevel sl) {
        Vec3 c = position().add(0, 0.2, 0);
        sl.playSound(null, c.x, c.y, c.z, ModSounds.FLASHBANG.get(), SoundSource.NEUTRAL, 5f, 1f);
        sl.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        sl.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 30, 0.1, 0.1, 0.1, 0.25);
        sl.sendParticles(ParticleTypes.WHITE_SMOKE, c.x, c.y, c.z, 25, 0.5, 0.3, 0.5, 0.02);
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator()) continue;
            float s = flashStrength(sl, p, c, 24.0);
            if (s <= 0.02f) continue;
            ModNetwork.sendTo(p, new FlashPayload(s));
            if (s > 0.6f) p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, (int) (60 + 80 * s), 0, false, false));
            if (s > 0.4f) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, (int) (60 * s), 0, false, false));
        }
        for (Mob m : sl.getEntitiesOfClass(Mob.class, new AABB(c, c).inflate(16))) {
            if (m.getType().is(Tags.EntityTypes.BOSSES)) continue;
            float s = flashStrength(sl, m, c, 16.0);
            if (s <= 0.1f) continue;
            int ticks = (int) (40 + 100 * s);
            m.getPersistentData().putInt(STUN_TAG, Math.max(m.getPersistentData().getInt(STUN_TAG), ticks));
            m.setTarget(null);
            m.getNavigation().stop();
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 2, false, true));
        }
    }

    /**
     * 0..1: closer is stronger; full strength needs a clear line of sight, and looking at the flash matters
     * (facing away still gets a little).
     */
    public static float flashStrength(Level level, LivingEntity e, Vec3 c, double radius) {
        Vec3 eye = e.getEyePosition();
        double dist = eye.distanceTo(c);
        if (dist > radius) return 0f;
        float near = (float) Mth.clamp(1.25 * (1 - dist / radius), 0, 1);
        boolean los = level.clip(new ClipContext(eye, c, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS;
        if (!los) return dist < 4 ? near * 0.35f : 0f; // concussion only, around a corner
        double dot = e.getViewVector(1f).dot(c.subtract(eye).normalize());
        float view = dot > 0.5 ? 1f : dot > 0 ? 0.65f : 0.3f;
        return near * view;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return target.isAlive() && target.isPickable() && !(target instanceof GrenadeEntity) && !(target instanceof BulletEntity) && !target.isSpectator();
    }

    @Override
    protected void onHit(HitResult result) {
        // impacts are handled by the physics in tick()
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Fuse", fuse);
        tag.putByte("Kind", (byte) kind().ordinal());
        tag.putBoolean("Burning", smokingNow());
        tag.putInt("Smoking", smoking);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        fuse = tag.getInt("Fuse");
        entityData.set(KIND, tag.contains("Kind") ? tag.getByte("Kind") : (byte) (tag.getBoolean("Flash") ? 1 : 0));
        entityData.set(BURNING, tag.getBoolean("Burning"));
        smoking = tag.getInt("Smoking");
    }
}
