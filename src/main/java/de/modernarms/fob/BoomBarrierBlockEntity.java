package de.modernarms.fob;

import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The arm of a drop-arm barrier: swung up (90 degrees) or down across the road (0), turning on the post at a steady
 * pace on both sides so it moves smoothly. Lowered all the way it lays the blocks that stop vehicles; it lifts them
 * the moment it starts up. Its length is the free run to the next obstacle or rest post, or what was set by hand.
 */
public class BoomBarrierBlockEntity extends BlockEntity {
    /** Degrees a tick: up or down in a second and a half. */
    public static final float SPEED = 3f;
    public static final int DEFAULT_ARM = 7;

    private float angle = -1, prev = -1;
    private int length;
    private int lay;

    public BoomBarrierBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.BOOM_BARRIER_BE.get(), pos, state);
    }

    public Direction out() {
        return getBlockState().getValue(BoomBarrierBlock.FACING);
    }

    private boolean wantUp() {
        return getBlockState().getValue(BoomBarrierBlock.OPEN);
    }

    /** 0 lowered .. 90 raised, between two ticks. */
    public float angle(float partial) {
        if (angle < 0) return wantUp() ? 90 : 0;
        return Mth.lerp(partial, prev < 0 ? angle : prev, angle);
    }

    public int armLength() {
        return length > 0 ? length : DEFAULT_ARM;
    }

    /** Sets the length by hand (3 .. MAX_ARM); a lowered arm is laid again. */
    public void setLength(int n) {
        lift();
        length = Mth.clamp(n, 3, BoomBarrierBlock.MAX_ARM);
        sync();
    }

    /** The free run along the arm: up to the first block in the way, or short of a rest post (a wall or fence below). */
    int measure() {
        Direction f = out();
        for (int j = 1; j <= BoomBarrierBlock.MAX_ARM; j++) {
            BlockPos q = worldPosition.relative(f, j);
            BlockState s = level.getBlockState(q);
            boolean free = s.isAir() || s.canBeReplaced() || s.getBlock() instanceof BoomArmBlock || s.is(Blocks.END_ROD);
            BlockState under = level.getBlockState(q.below());
            boolean rest = j > 2 && (under.is(BlockTags.WALLS) || under.is(BlockTags.FENCES));
            if (!free || rest) return j > 1 ? j - 1 : DEFAULT_ARM;
        }
        return DEFAULT_ARM;
    }

    /** Set moving by the post. */
    void started(boolean up) {
        clearRods();
        if (up) lift();
        else if (length <= 0) length = measure();
        lay = 0;
        sync();
    }

    public void step() {
        if (level == null) return;
        boolean server = !level.isClientSide;
        prev = angle;
        float target = wantUp() ? 90 : 0;
        if (angle < 0) {
            angle = prev = target;
            if (server) {
                clearRods();
                if (length <= 0) length = measure();
                sync();
            }
        }
        if (angle != target) angle = angle < target ? Math.min(target, angle + SPEED) : Math.max(target, angle - SPEED);
        if (!server) return;
        if (prev != angle && angle == target)
            level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 0.7f);
        // down: the arm is laid (again, until it is whole: something may have stood in the way)
        if (!wantUp() && angle == 0 && lay++ % 5 == 0) layArm();
    }

    private void layArm() {
        Direction f = out();
        BlockState arm = ModBlocks.BOOM_ARM.get().defaultBlockState().setValue(BoomArmBlock.FACING, f);
        for (int j = 1; j <= armLength(); j++) {
            BlockPos q = worldPosition.relative(f, j);
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof BoomArmBlock) continue;
            if (!(s.isAir() || s.canBeReplaced())) break;
            boolean someone = !level.getEntities((Entity) null, new AABB(q), e -> e.isAlive() && !e.isSpectator()
                    && (e instanceof LivingEntity || e.isPickable())).isEmpty();
            if (!someone) level.setBlock(q, arm, 3);
        }
    }

    /** Takes the arm's blocks off the road. */
    void lift() {
        Direction f = out();
        for (int j = 1; j <= BoomBarrierBlock.MAX_ARM; j++) {
            BlockPos q = worldPosition.relative(f, j);
            if (level.getBlockState(q).getBlock() instanceof BoomArmBlock) level.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** The arm of end rods the barrier had before (across the road or straight up) comes away. */
    void clearRods() {
        for (Direction d : new Direction[]{out(), Direction.UP})
            for (int j = 1; j <= BoomBarrierBlock.MAX_ARM; j++) {
                BlockPos q = worldPosition.relative(d, j);
                if (!level.getBlockState(q).is(Blocks.END_ROD)) break;
                level.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
            }
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (angle >= 0) tag.putFloat("angle", angle);
        tag.putInt("length", length);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        float a = tag.contains("angle") ? tag.getFloat("angle") : -1;
        // the client keeps its own swing; it only takes over the angle when it has none yet
        if (!(level != null && level.isClientSide && angle >= 0)) angle = prev = a;
        length = tag.getInt("length");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        return saveWithoutMetadata(reg);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
