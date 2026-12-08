package de.modernarms.vehicle;

import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * The burning flare of a mortar illumination round, coming down slowly under its parachute. It lights the ground
 * beneath it in a wide circle (light blocks on the surface that follow it as it drifts) for about half a minute.
 */
public class IllumFlareEntity extends Entity {
    public static final int LIFE = 640;
    /** Blocks per tick under the parachute. */
    public static final double SINK = 0.055;
    /** Rings of light on the ground: radius and light level. */
    private static final double[][] RINGS = {{0, 15, 1}, {7, 14, 6}, {14, 13, 10}, {21, 11, 12}};
    private final Map<BlockPos, Integer> lights = new HashMap<>();
    private Vec3 litAt;
    private int age;
    private boolean landed;

    public IllumFlareEntity(EntityType<? extends IllumFlareEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public IllumFlareEntity(Level level, Vec3 at, Vec3 drift) {
        this(ModEntities.ILLUM_FLARE.get(), level);
        setPos(at.x, at.y, at.z);
        setDeltaMovement(drift);
    }

    /** A hand flare thrown on the ground: it lies where it fell from the start. */
    public IllumFlareEntity(Level level, Vec3 at, Vec3 drift, boolean onGround) {
        this(level, at, drift);
        landed = onGround;
    }

    public boolean burning() {
        return age < LIFE;
    }

    /** Positions of the light blocks it keeps on the ground (for tests). */
    public java.util.Set<BlockPos> lights() {
        return lights.keySet();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        // the parachute opens: the bomb's speed bleeds off into a slow drift with the breeze
        Vec3 v = getDeltaMovement();
        Vec3 wind = new Vec3(0.02, 0, 0.012);
        v = new Vec3(v.x + (wind.x - v.x) * 0.05, -SINK, v.z + (wind.z - v.z) * 0.05);
        BlockPos below = BlockPos.containing(getX(), getY() - 0.2, getZ());
        if (landed || !level().getBlockState(below).getCollisionShape(level(), below).isEmpty()) {
            landed = true;
            v = Vec3.ZERO;
        }
        setDeltaMovement(v);
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        if (level().isClientSide) {
            if (!burning()) return;
            level().addAlwaysVisibleParticle(ParticleTypes.END_ROD, true, getX(), getY() - 0.1, getZ(),
                    (random.nextDouble() - 0.5) * 0.04, -0.03, (random.nextDouble() - 0.5) * 0.04);
            if (age % 2 == 0) level().addAlwaysVisibleParticle(ParticleTypes.FLAME, true, getX(), getY() - 0.15, getZ(), 0, -0.01, 0);
            if (age % 3 == 0) level().addAlwaysVisibleParticle(ParticleTypes.WHITE_SMOKE, true, getX(), getY() + 0.2, getZ(), 0, 0.02, 0);
            return;
        }
        if (!burning() || (landed && age > LIFE - 100 && random.nextInt(60) == 0)) {
            discard();
            return;
        }
        if (age % 40 == 1) level().playSound(null, getX(), getY(), getZ(), SoundEvents.FIRE_AMBIENT, SoundSource.NEUTRAL, 2.5f, 0.6f);
        if (age % 10 == 1 && (litAt == null || litAt.distanceToSqr(position()) > 2.0 * 2.0)) relight((ServerLevel) level());
    }

    /** Brightest below it, and brighter the lower it hangs. */
    private void relight(ServerLevel sl) {
        litAt = position();
        Map<BlockPos, Integer> want = new HashMap<>();
        int ground = sl.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(getX()), Mth.floor(getZ()));
        double height = getY() - ground;
        int dim = height > 45 ? 3 : height > 30 ? 1 : 0;
        for (double[] ring : RINGS) {
            int n = (int) ring[2];
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + ring[0] * 0.1;
                int x = Mth.floor(getX() + Math.cos(a) * ring[0]), z = Mth.floor(getZ() + Math.sin(a) * ring[0]);
                BlockPos p = new BlockPos(x, sl.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                if (p.getY() > getY() || !sl.isLoaded(p)) continue;
                want.put(p, Math.max(1, (int) ring[1] - dim));
            }
        }
        lights.entrySet().removeIf(e -> {
            if (want.containsKey(e.getKey())) return false;
            clear(sl, e.getKey());
            return true;
        });
        for (var e : want.entrySet()) {
            var state = sl.getBlockState(e.getKey());
            boolean ours = lights.containsKey(e.getKey());
            if (!state.isAir() && !(ours && state.is(Blocks.LIGHT))) continue;
            sl.setBlock(e.getKey(), Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, e.getValue()), 3);
            lights.put(e.getKey(), e.getValue());
        }
    }

    private static void clear(ServerLevel sl, BlockPos p) {
        if (sl.isLoaded(p) && sl.getBlockState(p).is(Blocks.LIGHT)) sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel sl) {
            for (BlockPos p : lights.keySet()) clear(sl, p);
            lights.clear();
        }
        super.remove(reason);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 256 * 256;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
