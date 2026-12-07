package de.modernarms.vehicle;

import de.modernarms.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A drifting cloud of thick smoke from a vehicle's smoke dischargers. It hides whatever is behind it: mobs lose a
 * target they can only see through the smoke and cannot pick up a new one through it.
 */
public class SmokeScreenEntity extends Entity {
    public static final int LIFE = 400;
    public static final float RADIUS = 4.2f;
    private static final Set<SmokeScreenEntity> ACTIVE = Collections.newSetFromMap(new WeakHashMap<>());
    private int age;

    public SmokeScreenEntity(EntityType<? extends SmokeScreenEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public SmokeScreenEntity(Level level, Vec3 at) {
        this(ModEntities.SMOKE_SCREEN.get(), level);
        setPos(at.x, at.y, at.z);
    }

    /** Current radius: billows out over the first second and a half, thins out at the end. */
    public float radius() {
        float grow = Mth.clamp(age / 30f, 0.25f, 1f);
        float fade = Mth.clamp((LIFE - age) / 80f, 0f, 1f);
        return RADIUS * grow * (0.4f + 0.6f * fade);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        // drift with a light breeze and settle onto the ground
        Vec3 drift = new Vec3(0.012, 0, 0.006);
        double floor = groundBelow() + 1.4;
        setPos(getX() + drift.x, getY() > floor ? Math.max(floor, getY() - 0.12) : floor, getZ() + drift.z);
        if (level().isClientSide) {
            // a wall from the ground up: denser low down, thinning towards the top
            int n = age < 40 ? 4 : age < LIFE - 80 ? 2 : (age % 2 == 0 ? 1 : 0);
            float r = radius();
            for (int i = 0; i < n; i++) {
                double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * r;
                double h = random.nextDouble() * random.nextDouble() * r * 0.9;
                level().addParticle(de.modernarms.registry.ModParticles.SCREEN_SMOKE.get(), getX() + Math.cos(a) * d,
                        getY() - 1.1 + h, getZ() + Math.sin(a) * d,
                        (random.nextDouble() - 0.5) * 0.02, 0.002 + random.nextDouble() * 0.004, (random.nextDouble() - 0.5) * 0.02);
            }
            return;
        }
        if (!level().isClientSide) ACTIVE.add(this); // (cheap: a set)
        if (age % 5 == 0) blindMobs((ServerLevel) level());
        if (age >= LIFE) discard();
    }

    private double groundBelow() {
        int y = (int) Math.floor(getY());
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos((int) Math.floor(getX()), y, (int) Math.floor(getZ()));
        for (int i = 0; i < 24; i++) {
            if (!level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) return pos.getY() + 1;
            pos.move(0, -1, 0);
        }
        return getY() - 24;
    }

    private void blindMobs(ServerLevel sl) {
        for (Mob m : sl.getEntitiesOfClass(Mob.class, new AABB(position(), position()).inflate(48))) {
            LivingEntity t = m.getTarget();
            if (t != null && hides(m.getEyePosition(), t.getEyePosition())) {
                m.setTarget(null);
                m.getNavigation().stop();
            }
        }
    }

    /** Whether the line of sight from a to b passes through this cloud (being inside it counts too). */
    public boolean hides(Vec3 a, Vec3 b) {
        if (isRemoved()) return false;
        Vec3 c = position();
        double r = radius();
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        double t = len2 < 1e-6 ? 0 : Mth.clamp(c.subtract(a).dot(ab) / len2, 0, 1);
        Vec3 closest = a.add(ab.scale(t));
        // a target standing right next to its attacker is felt, not seen
        return closest.distanceToSqr(c) < r * r && a.distanceToSqr(b) > 9;
    }

    /** Any smoke screen in this level between the two points. */
    public static boolean blocksSight(Level level, Vec3 a, Vec3 b) {
        for (SmokeScreenEntity s : ACTIVE) if (s.level() == level && s.isAlive() && s.hides(a, b)) return true;
        return false;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) ACTIVE.add(this);
    }

    @Override
    public void remove(RemovalReason reason) {
        // server copies only: in single player the client copy has the same id, and entities compare by id
        if (!level().isClientSide) ACTIVE.remove(this);
        super.remove(reason);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 128 * 128;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
    }
}
