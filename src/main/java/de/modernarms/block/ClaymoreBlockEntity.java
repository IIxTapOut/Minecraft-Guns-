package de.modernarms.block;

import de.modernarms.entity.BulletEntity;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Watches a 60 degree cone up to {@link #RANGE} blocks in front. Hostile mobs, mercenaries and other players set it off;
 * its owner and creative players do not. It then throws its fragments forward in that cone (and a little behind).
 */
public class ClaymoreBlockEntity extends BlockEntity {
    public static final int ARM_TICKS = 60, FRAGMENTS = 80;
    public static final double RANGE = 5.0;
    private static final double HALF_ANGLE_COS = Math.cos(Math.toRadians(32));

    private @Nullable UUID owner;
    private int age;
    private boolean fired;

    public ClaymoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CLAYMORE_BE.get(), pos, state);
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    public boolean armed() {
        return age >= ARM_TICKS;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ClaymoreBlockEntity be) {
        if (be.age < ARM_TICKS) {
            be.age++;
            if (be.age == ARM_TICKS) level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.6f, 1.6f);
            return;
        }
        if ((level.getGameTime() + pos.asLong()) % 3 != 0 || !(level instanceof ServerLevel sl)) return;
        Direction f = state.getValue(HorizontalDirectionalBlock.FACING);
        Vec3 c = Vec3.atBottomCenterOf(pos).add(0, 0.3, 0);
        Vec3 fwd = Vec3.atLowerCornerOf(f.getNormal());
        AABB box = new AABB(c, c).inflate(RANGE, 2.5, RANGE).move(fwd.scale(RANGE * 0.5));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!be.triggeredBy(e)) continue;
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.4, 0).subtract(c);
            Vec3 flat = new Vec3(to.x, 0, to.z);
            double dist = flat.length();
            if (dist > RANGE || dist < 0.3 || flat.normalize().dot(fwd) < HALF_ANGLE_COS) continue;
            var hit = level.clip(new ClipContext(c.add(fwd.scale(0.3)), e.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos)) continue;
            be.detonate(sl, e);
            return;
        }
    }

    public boolean triggeredBy(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator()) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.getUUID().equals(owner);
        return e instanceof Enemy || e instanceof MercenaryEntity || de.modernarms.nation.NationHostility.enemy(e);
    }

    public void detonate(ServerLevel sl, @Nullable LivingEntity trigger) {
        if (fired) return;
        fired = true;
        BlockPos pos = getBlockPos();
        Direction f = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        sl.removeBlock(pos, false);
        Vec3 c = Vec3.atBottomCenterOf(pos).add(0, 0.35, 0);
        Player ownerPlayer = owner == null ? null : sl.getPlayerByUUID(owner);
        sl.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_OFF, SoundSource.BLOCKS, 1f, 2f);
        sl.explode(null, c.x, c.y, c.z, 1.2f, Level.ExplosionInteraction.NONE);
        de.modernarms.world.Effects.explosion(sl, c, 1.6f);
        sl.playSound(null, pos, ModSounds.GRENADE_EXPLOSION.get(), SoundSource.BLOCKS, 4f, 1.1f);
        double base = Math.atan2(f.getStepZ(), f.getStepX());
        var rnd = sl.getRandom();
        for (int i = 0; i < FRAGMENTS; i++) {
            double yaw = base + (rnd.nextDouble() - 0.5) * Math.toRadians(64);
            double pitch = Math.toRadians(-3 + rnd.nextDouble() * 14);
            Vec3 dir = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch));
            BulletEntity frag = new BulletEntity(sl, ownerPlayer, 6f, 0.2f, 1f, 8f, 0.08f);
            frag.setDiameter(4f);
            frag.setFragment(24);
            frag.launch(c.add(dir.scale(0.25)), dir, 500f + rnd.nextFloat() * 300f);
            sl.addFreshEntity(frag);
        }
        Vec3 fwd = Vec3.atLowerCornerOf(f.getNormal());
        for (int i = 0; i < 12; i++) {
            Vec3 p = c.add(fwd.scale(i * 0.35));
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 2, 0.2, 0.2, 0.2, 0.02);
        }
        de.modernarms.gun.NoiseHandler.noise(sl, ownerPlayer, c, 48);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putInt("Age", age);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        age = tag.getInt("Age");
    }
}
