package de.modernarms.vehicle;

import de.modernarms.Config;
import de.modernarms.entity.BulletEntity;
import de.modernarms.gun.NoiseHandler;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/** Explosive projectile fired by vehicle weapons: flies a ballistic arc and detonates on impact. */
public class ShellEntity extends ThrowableItemProjectile {
    public enum Kind {
        /** 40 mm grenade: small blast and a ring of fragments. */
        HE_40MM(2.0f, 14, 6f, 0.03f);

        public final float blast;
        public final int fragments;
        /** Extra damage to whatever the round hits directly, gravity per tick. */
        public final float directDamage, gravity;

        Kind(float blast, int fragments, float directDamage, float gravity) {
            this.blast = blast;
            this.fragments = fragments;
            this.directDamage = directDamage;
            this.gravity = gravity;
        }
    }

    private Kind kind = Kind.HE_40MM;
    private int life;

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
        setItem(new ItemStack(getDefaultItem()));
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.GRENADE_40MM.get();
    }

    @Override
    protected double getDefaultGravity() {
        return kind.gravity;
    }

    @Override
    public void tick() {
        super.tick();
        if (++life > 400) discard();
        if (level().isClientSide && life > 1) {
            Vec3 p = position();
            level().addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (target instanceof BulletEntity || target instanceof ShellEntity || !super.canHitEntity(target)) return false;
        Entity owner = getOwner();
        if (owner != null && owner.isPassenger()) {
            Entity t = target instanceof PartEntity<?> part ? part.getParent() : target;
            if (t.getRootVehicle() == owner.getRootVehicle()) return false;
        }
        return true;
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        Entity owner = getOwner();
        hit.getEntity().hurt(damageSources().explosion(this, owner), kind.directDamage);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!(level() instanceof ServerLevel sl) || isRemoved()) return;
        Vec3 c = result.getLocation();
        // pull back a little so the blast happens in front of the wall, not inside it
        Vec3 back = getDeltaMovement().normalize().scale(-0.25);
        c = c.add(back);
        sl.explode(this, null, null, c.x, c.y, c.z, kind.blast, false,
                Config.GRENADE_BLOCK_DAMAGE.get() ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE,
                ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, ModSounds.GRENADE_EXPLOSION);
        LivingEntity shooter = getOwner() instanceof LivingEntity le ? le : null;
        for (int i = 0; i < kind.fragments; i++) {
            double y = random.nextDouble() * 1.2 - 0.2;
            double r = Math.sqrt(Math.max(0, 1 - y * y));
            double a = random.nextDouble() * Math.PI * 2;
            Vec3 dir = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            BulletEntity frag = new BulletEntity(sl, shooter, 4.5f, 0.2f, 1f, 4f, 0.05f);
            frag.setDiameter(4f);
            frag.setFragment(14);
            frag.launch(c.add(dir.scale(0.2)), dir, 350f + random.nextFloat() * 200f);
            sl.addFreshEntity(frag);
        }
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 0.3, c.z, 12, 0.5, 0.3, 0.5, 0.02);
        NoiseHandler.noise(sl, shooter, c, 56);
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Kind", kind.name());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        try {
            kind = Kind.valueOf(tag.getString("Kind"));
        } catch (IllegalArgumentException ignored) {
        }
    }
}
