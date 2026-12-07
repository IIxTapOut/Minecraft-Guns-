package de.modernarms.explosive;

import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A C4 charge stuck to a block face or to a vehicle. It sits there until its owner's detonator sets it off (or another
 * blast does); punched, it comes off again as an item. On a vehicle it rides along at the spot it was put.
 */
public class C4Entity extends Entity {
    /** Damage to the vehicle it is stuck to: armour does not help against a charge on the hull. */
    public static final float VEHICLE_DAMAGE = 150f;
    public static final double CRATER_RADIUS = 2.3, CRATER_POWER = 10;
    public static final float BLAST = 3.5f;
    /** Server side only: the charges in the loaded world, for the detonators. */
    private static final Set<C4Entity> ACTIVE = Collections.newSetFromMap(new WeakHashMap<>());

    private static final EntityDataAccessor<Vector3f> NORMAL = SynchedEntityData.defineId(C4Entity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> OFFSET = SynchedEntityData.defineId(C4Entity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> VEHICLE = SynchedEntityData.defineId(C4Entity.class, EntityDataSerializers.INT);

    private @Nullable UUID owner;
    private @Nullable UUID vehicleId;
    private @Nullable BlockPos support;
    private int lostVehicle, fuse = -1;
    private boolean fired;

    public C4Entity(EntityType<? extends C4Entity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Stuck to the face of {@code support} with the given (world) normal. */
    public static C4Entity onBlock(Level level, @Nullable Player owner, Vec3 at, Vec3 normal, BlockPos support) {
        C4Entity c = new C4Entity(ModEntities.C4.get(), level);
        c.owner = owner == null ? null : owner.getUUID();
        c.support = support.immutable();
        c.entityData.set(NORMAL, normal.toVector3f());
        Vec3 p = at.add(normal.scale(0.02));
        c.setPos(p.x, p.y - (normal.y < -0.5 ? 0.2 : normal.y > 0.5 ? 0 : 0.1), p.z);
        return c;
    }

    /** Stuck to a vehicle at {@code at} on its hull with the normal {@code normal}, both in the hull's design space. */
    public static C4Entity onVehicle(VehicleEntity v, @Nullable Player owner, Vec3 at, Vec3 normal) {
        C4Entity c = new C4Entity(ModEntities.C4.get(), v.level());
        c.owner = owner == null ? null : owner.getUUID();
        c.vehicleId = v.getUUID();
        c.entityData.set(OFFSET, at.toVector3f());
        c.entityData.set(NORMAL, normal.toVector3f());
        c.entityData.set(VEHICLE, v.getId());
        Vec3 p = v.worldPoint(at);
        c.setPos(p.x, p.y, p.z);
        return c;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(NORMAL, new Vector3f(0, 1, 0));
        b.define(OFFSET, new Vector3f());
        b.define(VEHICLE, -1);
    }

    public @Nullable UUID owner() { return owner; }

    /** The vehicle it rides on, if any (either side). */
    public @Nullable VehicleEntity vehicle() {
        int id = entityData.get(VEHICLE);
        return id >= 0 && level().getEntity(id) instanceof VehicleEntity v ? v : null;
    }

    /** The surface normal in the world: on a vehicle it turns with the hull. */
    public Vec3 normal(float hullYaw) {
        Vec3 n = new Vec3(entityData.get(NORMAL));
        return entityData.get(VEHICLE) >= 0 ? VehicleEntity.rotate(n, hullYaw) : n;
    }

    public Vec3 offset() { return new Vec3(entityData.get(OFFSET)); }

    @Override
    public void tick() {
        super.tick();
        VehicleEntity v = vehicle();
        if (v == null && vehicleId != null && level() instanceof ServerLevel sl && sl.getEntity(vehicleId) instanceof VehicleEntity found) {
            entityData.set(VEHICLE, found.getId());
            v = found;
        }
        if (v != null) {
            Vec3 p = v.worldPoint(offset());
            setPos(p.x, p.y, p.z);
            lostVehicle = 0;
        }
        if (level().isClientSide) return;
        ACTIVE.add(this);
        if (fuse > 0 && --fuse == 0) {
            detonate((ServerLevel) level());
            return;
        }
        if (vehicleId != null && v == null && ++lostVehicle > 40) {
            // the vehicle is gone (blown up or picked up): the charge falls off
            dropAsItem();
            return;
        }
        if (support != null && tickCount % 10 == 0 && level().getBlockState(support).isAir()) dropAsItem();
    }

    private void dropAsItem() {
        spawnAtLocation(new ItemStack(ModItems.C4.get()));
        discard();
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || fired) return false;
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            // another blast next to it sets it off (a moment later, not inside that explosion)
            if (fuse < 0) fuse = 2;
            return true;
        }
        if (source.getDirectEntity() instanceof Player p) {
            // pulled off by hand
            playSound(SoundEvents.SLIME_BLOCK_BREAK, 0.8f, 1.2f);
            if (!p.getAbilities().instabuild) spawnAtLocation(new ItemStack(ModItems.C4.get()));
            discard();
            return true;
        }
        return false;
    }

    public void detonate(ServerLevel sl) {
        if (fired || isRemoved()) return;
        fired = true;
        Player ownerPlayer = owner == null ? null : sl.getPlayerByUUID(owner);
        VehicleEntity v = vehicle();
        Vec3 c = position().add(normal(v == null ? 0 : v.getYRot()).scale(0.15));
        discard();
        if (v != null) v.chargeHit(this, ownerPlayer, VEHICLE_DAMAGE, false);
        sl.explode(this, null, null, c.x, c.y, c.z, BLAST, false, Level.ExplosionInteraction.NONE,
                de.modernarms.registry.ModParticles.FIREBALL.get(), de.modernarms.registry.ModParticles.FIREBALL.get(), ModSounds.GRENADE_EXPLOSION);
        de.modernarms.world.TerrainDamage.crater(sl, c, CRATER_RADIUS, CRATER_POWER, this, ownerPlayer);
        de.modernarms.world.Effects.explosion(sl, c, 2.4f);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 6f, 0.7f);
        de.modernarms.gun.NoiseHandler.noise(sl, ownerPlayer, c, 64);
    }

    /** The owner's charges within {@code range} of {@code from}, in the same world. */
    public static List<C4Entity> charges(ServerLevel sl, UUID owner, Vec3 from, double range) {
        List<C4Entity> out = new ArrayList<>();
        synchronized (ACTIVE) {
            for (C4Entity c : ACTIVE)
                if (!c.isRemoved() && c.level() == sl && owner.equals(c.owner) && c.distanceToSqr(from) <= range * range) out.add(c);
        }
        return out;
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (!level().isClientSide) ACTIVE.remove(this);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (owner != null) tag.putUUID("Owner", owner);
        if (vehicleId != null) tag.putUUID("Vehicle", vehicleId);
        if (support != null) tag.putLong("Support", support.asLong());
        Vector3f n = entityData.get(NORMAL), o = entityData.get(OFFSET);
        tag.putFloat("NX", n.x);
        tag.putFloat("NY", n.y);
        tag.putFloat("NZ", n.z);
        tag.putFloat("OX", o.x);
        tag.putFloat("OY", o.y);
        tag.putFloat("OZ", o.z);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        vehicleId = tag.hasUUID("Vehicle") ? tag.getUUID("Vehicle") : null;
        support = tag.contains("Support") ? BlockPos.of(tag.getLong("Support")) : null;
        entityData.set(NORMAL, new Vector3f(tag.getFloat("NX"), tag.getFloat("NY"), tag.getFloat("NZ")));
        entityData.set(OFFSET, new Vector3f(tag.getFloat("OX"), tag.getFloat("OY"), tag.getFloat("OZ")));
    }
}
