package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.network.HitMarkerPayload;
import de.modernarms.network.ImpactPayload;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.TintedGlassBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.Optional;

/**
 * A fired round. Simulated server side only with continuous ray casting, so even
 * a .50 BMG travelling 40+ blocks per tick never tunnels through targets.
 * Real ballistic behaviour: gravity drop, air drag, slowdown in water,
 * damage falloff beyond the effective range, headshots and armour penetration.
 */
public class BulletEntity extends Projectile {
    /** Real muzzle velocity in m/s is scaled by this to get blocks per tick. */
    public static final double VELOCITY_SCALE = 1.0 / 20.0 * 0.55;
    private static final double GRAVITY = 0.045;
    private static final double DRAG = 0.992;
    private static final int MAX_LIFE = 120;

    private float damage = 4f;
    private float armorPen = 0f;
    /** Extra damage of AP rounds against a fully armoured target. */
    public static final float AP_ARMOR_BONUS = 0.35f;
    private float headshotMult = 1.5f;
    private float effectiveRange = 40f;
    private float knockback = 0.05f;
    private Vec3 origin = Vec3.ZERO;
    private float diameterMm = 8f;
    private de.modernarms.gun.AmmoKind kind = de.modernarms.gun.AmmoKind.BALL;
    private boolean penetrated;
    /** Grenade fragment: own damage type, may hit the thrower, short range. */
    private boolean fragment;
    private double maxDistance = Double.MAX_VALUE;
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> TRACER =
            net.minecraft.network.syncher.SynchedEntityData.defineId(BulletEntity.class, net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    /** Full velocity; the vanilla spawn packet clamps velocity to 3.9 blocks/tick, far below a bullet's. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Vector3f> VELOCITY =
            net.minecraft.network.syncher.SynchedEntityData.defineId(BulletEntity.class, net.minecraft.network.syncher.EntityDataSerializers.VECTOR3);
    private int life;
    private final it.unimi.dsi.fastutil.ints.IntOpenHashSet flewBy = new it.unimi.dsi.fastutil.ints.IntOpenHashSet(2);

    public BulletEntity(EntityType<? extends BulletEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public BulletEntity(Level level, LivingEntity shooter, float damage, float armorPen, float headshotMult,
                        float effectiveRange, float knockback) {
        this(ModEntities.BULLET.get(), level);
        setOwner(shooter);
        this.damage = damage;
        this.armorPen = armorPen;
        this.headshotMult = headshotMult;
        this.effectiveRange = effectiveRange;
        this.knockback = knockback;
    }

    public void setFragment(double maxDistance) {
        this.fragment = true;
        this.maxDistance = maxDistance;
    }

    public void setDiameter(float mm) {
        this.diameterMm = mm;
    }

    /** Heavy machine gun fire: whatever it passes close to is pinned down (slowed, weakened). */
    private boolean suppressive;
    public static final double SUPPRESS_RADIUS = 2.5, SUPPRESS_RADIUS_LIGHT = 2.0;
    /** Each round pins somebody down once, however many ticks it takes to pass them. */
    private final java.util.Set<Integer> suppressedBy = new java.util.HashSet<>();
    public static final int SUPPRESS_TICKS = 50;

    public void setSuppressive() {
        this.suppressive = true;
    }

    /** Pinned down by heavy fire: shoots wide (see MercenaryEntity). */
    public static boolean suppressed(LivingEntity e) {
        return de.modernarms.infantry.Infantry.suppression(e) >= 0;
    }

    public void launch(Vec3 from, Vec3 direction, float muzzleVelocity) {
        setPos(from);
        origin = from;
        Vec3 v = direction.normalize().scale(muzzleVelocity * VELOCITY_SCALE);
        setDeltaMovement(v);
        entityData.set(VELOCITY, new Vector3f((float) v.x, (float) v.y, (float) v.z));
        double h = v.horizontalDistance();
        setYRot((float) (Math.atan2(v.x, v.z) * (180F / Math.PI)));
        setXRot((float) (Math.atan2(v.y, h) * (180F / Math.PI)));
        yRotO = getYRot();
        xRotO = getXRot();
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        builder.define(TRACER, false);
        builder.define(VELOCITY, new Vector3f());
    }

    public boolean isTracer() {
        return entityData.get(TRACER);
    }

    public void setKind(de.modernarms.gun.AmmoKind kind) {
        this.kind = kind;
        entityData.set(TRACER, kind == de.modernarms.gun.AmmoKind.TRACER);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        // the client simulates the flight itself (tracers); ignore the coarse server position updates
    }

    @Override
    public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (VELOCITY.equals(key) && level().isClientSide) {
            Vector3f v = entityData.get(VELOCITY);
            setDeltaMovement(v.x, v.y, v.z);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            // visual flight only (tracer rendering): same ballistics, no collision
            xo = getX();
            yo = getY();
            zo = getZ();
            Vec3 v = getDeltaMovement();
            setPos(position().add(v));
            setDeltaMovement(v.scale(DRAG).add(0, -GRAVITY, 0));
            if (++life > MAX_LIFE) discard();
            return;
        }
        if (++life > MAX_LIFE) {
            discard();
            return;
        }
        if (position().distanceToSqr(origin) > maxDistance * maxDistance) {
            discard();
            return;
        }
        // Up to 3 sub-steps per tick to allow passing through shattered glass
        Vec3 vel = getDeltaMovement();
        Vec3 start = position();
        Vec3 end = start.add(vel);
        if (!level().isLoaded(BlockPos.containing(end))) {
            discard();
            return;
        }
        for (int pass = 0; pass < 4; pass++) {
            // chain-link and barbed wire are mesh: the bullet goes through
            BlockHitResult blockHit = level().clip(new de.modernarms.world.SeeThroughClip(start, end, this));
            Vec3 blockEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;

            EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level(), this, start, blockEnd,
                    new AABB(start, blockEnd).inflate(1.0), this::canHitEntity, 0.15f);
            suppress(start, entityHit != null ? entityHit.getLocation() : blockEnd);
            if (entityHit != null) {
                hitEntity(entityHit.getEntity(), start, blockEnd);
                discard();
                return;
            }
            if (blockHit.getType() == HitResult.Type.BLOCK) {
                if (tryShatter(blockHit.getBlockPos())) {
                    start = blockHit.getLocation();
                    damage *= 0.85f;
                    continue;
                }
                Vec3 exit = tryPenetrate(blockHit, vel);
                if (exit != null) {
                    hitBlock(blockHit);
                    start = exit;
                    continue;
                }
                hitBlock(blockHit);
                discard();
                return;
            }
            break;
        }
        flyby(start, end);
        setPos(end);
        // ballistics
        double drag = DRAG;
        if (level().getFluidState(blockPosition()).is(FluidTags.WATER)) {
            drag = 0.55; // rounds lose energy extremely fast in water
            damage *= 0.7f;
            if (vel.lengthSqr() < 0.25) {
                discard();
                return;
            }
        }
        setDeltaMovement(vel.scale(drag).add(0, -GRAVITY, 0));
    }

    /**
     * Suppression: anything alive within a couple of blocks of the round's path is pinned down for a moment, even when
     * the round misses (see {@link de.modernarms.infantry.Infantry#suppress}). Machine gun bursts reach further and
     * pin harder. The shooter's own side (riders of the same vehicle, allies) is spared.
     */
    private void suppress(Vec3 a, Vec3 b) {
        Entity owner = getOwner();
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return;
        double radius = suppressive ? SUPPRESS_RADIUS : SUPPRESS_RADIUS_LIGHT;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(radius),
                e -> e.isAlive() && e != owner && (owner == null || (e.getRootVehicle() != owner.getRootVehicle()
                        && !owner.isAlliedTo(e) && !e.isAlliedTo(owner)))
                        && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))) {
            Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0);
            double t = Math.max(0, Math.min(1, c.subtract(a).dot(ab) / len2));
            double miss = Math.sqrt(a.add(ab.scale(t)).distanceToSqr(c));
            if (miss > radius || !suppressedBy.add(e.getId())) continue;
            // a heavy burst counts as close anywhere inside its reach
            de.modernarms.infantry.Infantry.suppress(e, suppressive ? Math.min(miss, 1.0) : miss, owner);
        }
    }

    /** Whether a round at this speed (blocks a tick) is faster than sound (343 m/s). */
    public static boolean supersonic(double blocksPerTick) {
        return blocksPerTick / VELOCITY_SCALE > 343.0;
    }

    /** Players the round passes close to hear it crack past them (only they hear it). */
    private void flyby(Vec3 a, Vec3 b) {
        ServerLevel sl = (ServerLevel) level();
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return;
        // faster than sound: a sharp snap, heard a little further off; slower rounds whiz past
        boolean supersonic = supersonic(getDeltaMovement().length());
        double reach = supersonic ? 5.0 : 3.0;
        for (ServerPlayer p : sl.players()) {
            if (p == getOwner() || flewBy.contains(p.getId())) continue;
            Vec3 eye = p.getEyePosition();
            double t = Math.max(0, Math.min(1, eye.subtract(a).dot(ab) / len2));
            Vec3 closest = a.add(ab.scale(t));
            double d2 = closest.distanceToSqr(eye);
            if (d2 < reach * reach && t > 0 && t < 1) {
                flewBy.add(p.getId());
                float vol = supersonic ? (float) (1.1 - Math.sqrt(d2) / reach * 0.5) : 0.9f;
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                        net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(
                                supersonic ? ModSounds.BULLET_CRACK.get() : ModSounds.FLYBY.get()),
                        SoundSource.PLAYERS, closest.x, closest.y, closest.z, vol, 0.9f + random.nextFloat() * 0.25f,
                        random.nextLong()));
            }
        }
    }

    /** AP rounds punch through one block of wood or soft material; returns the exit point. */
    private Vec3 tryPenetrate(BlockHitResult hit, Vec3 vel) {
        if (kind != de.modernarms.gun.AmmoKind.AP || penetrated) return null;
        BlockState state = level().getBlockState(hit.getBlockPos());
        ImpactPayload.Surface surface = ImpactPayload.Surface.of(state);
        float hardness = state.getDestroySpeed(level(), hit.getBlockPos());
        if (hardness < 0 || hardness > 3.0f || !(surface == ImpactPayload.Surface.WOOD || surface == ImpactPayload.Surface.SOFT)) {
            return null;
        }
        Vec3 dir = vel.normalize();
        Vec3 far = hit.getLocation().add(dir.scale(2.0));
        var exit = new AABB(hit.getBlockPos()).clip(far, hit.getLocation());
        if (exit.isEmpty()) return null;
        penetrated = true;
        damage *= 0.6f;
        return exit.get().add(dir.scale(0.01));
    }

    private boolean tryShatter(BlockPos pos) {
        BlockState state = level().getBlockState(pos);
        if (de.modernarms.world.TerrainDamage.bulletInLeaves(level(), pos, state, damage, getOwner())) return true;
        if (!Config.BREAK_GLASS.get()) return false;
        // the great powers' soldiers (and their vehicles) never break anything
        if (getOwner() instanceof NationSoldierEntity || getOwner() instanceof de.modernarms.vehicle.VehicleEntity v && v.nation() != null) return false;
        boolean glass = state.is(net.neoforged.neoforge.common.Tags.Blocks.GLASS_BLOCKS)
                || state.is(net.neoforged.neoforge.common.Tags.Blocks.GLASS_PANES)
                || state.getBlock() instanceof StainedGlassBlock
                || (state.getBlock() instanceof IronBarsBlock && !state.is(Blocks.IRON_BARS))
                || state.getBlock() instanceof TransparentBlock && !(state.getBlock() instanceof TintedGlassBlock);
        if (state.is(BlockTags.ICE) || state.is(Blocks.GLOWSTONE)) glass = true;
        if (glass && !state.is(Blocks.TINTED_GLASS) && state.getDestroySpeed(level(), pos) >= 0) {
            if (level() instanceof net.minecraft.server.level.ServerLevel sl) de.modernarms.fob.FobRepair.lost(sl, pos, state);
            level().destroyBlock(pos, false, getOwner());
            return true;
        }
        return false;
    }

    private void hitBlock(BlockHitResult hit) {
        ServerLevel sl = (ServerLevel) level();
        BlockPos pos = hit.getBlockPos();
        BlockState state = sl.getBlockState(pos);
        Vec3 p = hit.getLocation();
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        if (!fragment && state.getBlock() instanceof de.modernarms.fob.RangeTargetBlock)
            de.modernarms.fob.RangeTargetBlock.hit(sl, pos, state, p, origin, getOwner());
        ImpactPayload.Surface surface = ImpactPayload.Surface.of(state);
        double speed = getDeltaMovement().length();
        int debris = surface == ImpactPayload.Surface.SOFT ? 12 : 8;
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), p.x, p.y, p.z, debris,
                n.x * 0.1, n.y * 0.1, n.z * 0.1, 0.15);
        switch (surface) {
            case METAL -> {
                // sparks: glowing lava sparks fly off, plus a white flash
                sl.sendParticles(ParticleTypes.LAVA, p.x + n.x * 0.05, p.y + n.y * 0.05, p.z + n.z * 0.05,
                        1 + random.nextInt(2), 0.02, 0.02, 0.02, 0.0);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x + n.x * 0.05, p.y + n.y * 0.05, p.z + n.z * 0.05,
                        6, n.x * 0.2 + 0.05, n.y * 0.2 + 0.05, n.z * 0.2 + 0.05, 0.25);
            }
            case STONE -> {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x + n.x * 0.05, p.y + n.y * 0.05, p.z + n.z * 0.05,
                        speed > 15 ? 3 : 1, 0.05, 0.05, 0.05, 0.15);
                sl.sendParticles(new DustParticleOptions(new Vector3f(0.62f, 0.6f, 0.56f), 0.8f),
                        p.x + n.x * 0.1, p.y + n.y * 0.1, p.z + n.z * 0.1, 4, 0.06, 0.06, 0.06, 0.0);
            }
            case SOFT -> sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), p.x, p.y + 0.05, p.z,
                    8, 0.05, 0.1, 0.05, 0.3);
            default -> {
            }
        }
        sl.sendParticles(ParticleTypes.SMOKE, p.x + n.x * 0.05, p.y + n.y * 0.05, p.z + n.z * 0.05, 2, 0.02, 0.02, 0.02, 0.01);
        sl.playSound(null, p.x, p.y, p.z, ModSounds.IMPACT.get(), SoundSource.PLAYERS, 0.6f, 0.85f + random.nextFloat() * 0.3f);
        var hitSound = state.getSoundType(sl, pos, this).getHitSound();
        sl.playSound(null, p.x, p.y, p.z, hitSound, SoundSource.BLOCKS, 0.5f, 0.8f + random.nextFloat() * 0.3f);
        // bullet hole decal for everyone nearby
        if (surface.decal) {
            ImpactPayload decal = new ImpactPayload(p, pos, (byte) hit.getDirection().get3DDataValue(),
                    0.07f + diameterMm * 0.0075f, (byte) surface.ordinal());
            for (ServerPlayer pl : sl.players()) {
                if (pl.distanceToSqr(p) < 96 * 96) de.modernarms.network.ModNetwork.sendTo(pl, decal);
            }
        }
        // tracers can start fires on flammable blocks
        if (kind == de.modernarms.gun.AmmoKind.TRACER && random.nextFloat() < 0.15f
                && state.isFlammable(sl, pos, hit.getDirection())) {
            BlockPos firePos = pos.relative(hit.getDirection());
            if (sl.isEmptyBlock(firePos) && sl.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOFIRETICK)) {
                sl.setBlockAndUpdate(firePos, net.minecraft.world.level.block.BaseFireBlock.getState(sl, firePos));
            }
        }
        // ring bells, trigger buttons/targets like an arrow would
        state.onProjectileHit(sl, state, hit, this);
    }

    private void hitEntity(Entity target, Vec3 start, Vec3 end) {
        ServerLevel sl = (ServerLevel) level();
        Optional<Vec3> exact = target.getBoundingBox().inflate(0.15).clip(start, end);
        Vec3 hitPos = exact.orElse(target.position().add(0, target.getBbHeight() * 0.5, 0));

        float dist = (float) origin.distanceTo(hitPos);
        float falloff = 1f;
        if (dist > effectiveRange) {
            falloff = Math.max(0.5f, 1f - (dist - effectiveRange) / (effectiveRange * 2f));
        }
        boolean headshot = false;
        if (!fragment && Config.HEADSHOTS.get() && target instanceof LivingEntity living) {
            double headBottom = living.getEyeY() - living.getBbHeight() * 0.13;
            headshot = hitPos.y >= headBottom && living.getBbHeight() > 0.6f;
        }
        float dmg = (float) (damage * falloff * (headshot ? headshotMult : 1f) * Config.DAMAGE_MULTIPLIER.get());
        // armour piercing: the hardened core gains damage against armoured targets (up to +35% at full diamond / netherite)
        int armor = target instanceof LivingEntity l ? l.getArmorValue() : 0;
        boolean apVsArmor = kind == de.modernarms.gun.AmmoKind.AP && armor > 0;
        if (apVsArmor) dmg *= 1f + AP_ARMOR_BONUS * Math.min(1f, armor / 20f);

        var type = sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(fragment ? ModDamageTypes.SHRAPNEL : headshot ? ModDamageTypes.HEADSHOT : ModDamageTypes.BULLET);
        BulletDamageSource source = new BulletDamageSource(type, this, getOwner(), armorPen, kind == de.modernarms.gun.AmmoKind.AP);

        Vec3 prevMotion = target.getDeltaMovement();
        boolean wasAlive = target.isAlive();
        boolean hurt = target.hurt(source, dmg);
        if (hurt) {
            if (kind == de.modernarms.gun.AmmoKind.TRACER && random.nextFloat() < 0.25f) {
                target.igniteForSeconds(2);
            }
            if (apVsArmor && target instanceof LivingEntity living) {
                // ...and wears the armour down twice as fast (vanilla already applies one round of wear)
                int wear = Math.max(1, (int) (dmg / 4f));
                for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
                        net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                        net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                    var piece = living.getItemBySlot(slot);
                    if (!piece.isEmpty() && piece.isDamageableItem()) piece.hurtAndBreak(wear, living, slot);
                }
            }
            if (target instanceof net.minecraft.world.entity.player.Player player && Config.BLEEDING.get() && !player.isCreative()) {
                // a round that got past the plates (or a fragment) may open a wound; it takes a bandage to stop it
                boolean covered = !headshot && !fragment && de.modernarms.gear.BallisticProtection.wears(player,
                        net.minecraft.world.entity.EquipmentSlot.CHEST, de.modernarms.registry.ModItems.PLATE_CARRIER.get());
                float chance = (fragment ? 0.35f : 0.3f) * (covered ? 0.3f : 1f) * Math.min(1f, dmg / 4f);
                if (random.nextFloat() < chance) {
                    player.addEffect(new net.minecraft.world.effect.MobEffectInstance(de.modernarms.registry.ModGear.BLEEDING, 200, 0));
                }
            }
            if (target instanceof LivingEntity living) {
                double resist = living.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
                Vec3 push = getDeltaMovement().normalize().scale(knockback * (1 - resist));
                target.setDeltaMovement(prevMotion.add(push.x, Math.max(0, push.y) + (living.onGround() ? 0.02 : 0), push.z));
                target.hurtMarked = true;
                sl.sendParticles(new DustParticleOptions(new Vector3f(0.55f, 0f, 0f), 1.2f),
                        hitPos.x, hitPos.y, hitPos.z, headshot ? 14 : 6, 0.1, 0.1, 0.1, 0.0);
            }
            if (getOwner() instanceof ServerPlayer sp) {
                boolean kill = wasAlive && !target.isAlive();
                de.modernarms.network.ModNetwork.sendTo(sp, new HitMarkerPayload(headshot, kill));
            }
        } else {
            sl.sendParticles(ParticleTypes.CRIT, hitPos.x, hitPos.y, hitPos.z, 4, 0.1, 0.1, 0.1, 0.1);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (target == getOwner() && life < 5 && !fragment) return false;
        if (getOwner() instanceof MercenaryEntity && target instanceof MercenaryEntity && !fragment) return false; // no friendly fire
        if (getOwner() instanceof NationSoldierEntity a && target instanceof NationSoldierEntity b && a.nation() == b.nation() && !fragment) return false;
        if (!fragment && SoldierEntity.allied(getOwner(), target)) return false; // soldiers and their commander
        if (!fragment && getOwner() instanceof de.modernarms.vehicle.VehicleEntity dv && dv.type.defense) {
            // the base's own guns: only the attackers, their vehicles and monsters, never the post itself
            Entity t = target instanceof net.neoforged.neoforge.entity.PartEntity<?> part ? part.getParent() : target;
            if (t == dv || !de.modernarms.fob.FobDefense.target(t)) return false;
        }
        // never the shooter's own vehicle (or its extra hitboxes) or the people riding along
        Entity owner = getOwner();
        if (owner != null && owner.isPassenger() && !fragment) {
            Entity t = target instanceof net.neoforged.neoforge.entity.PartEntity<?> part ? part.getParent() : target;
            if (t.getRootVehicle() == owner.getRootVehicle()) return false;
        }
        return super.canHitEntity(target) && !(target instanceof BulletEntity);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double dist) {
        return isTracer() && dist < 300 * 300;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }
}
