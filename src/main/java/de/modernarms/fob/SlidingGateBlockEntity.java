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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The moving part of a sliding gate: how far the gate stands out of its housing (in blocks, 0 = all in, open). It
 * moves on both sides alike so the gate glides; the server puts up the leaves the gate closes over (a column once
 * the gate covers more than half of it) and takes them away behind it as it opens. Something in a column the gate is
 * about to close over stops it there until the way is clear.
 */
public class SlidingGateBlockEntity extends BlockEntity {
    public static final int MAX_LENGTH = 16, MAX_HEIGHT = 4;
    /** Blocks a tick: an eleven-block gate takes about four and a half seconds. */
    public static final float SPEED = 0.125f;

    /** -1 until it has taken the position its state says (a gate just built stands, it does not glide there). */
    private float progress = -1, prev = -1;
    private int length;
    private boolean blocked;
    private int moving;

    public SlidingGateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SLIDING_GATE_BE.get(), pos, state);
    }

    public Direction out() {
        return getBlockState().getValue(SlidingGateBlock.FACING);
    }

    private boolean wantOpen() {
        return getBlockState().getValue(SlidingGateBlock.OPEN);
    }

    /** How far out the gate is, between two ticks. */
    public float progress(float partial) {
        if (progress < 0) return wantOpen() ? 0 : length;
        return Mth.lerp(partial, prev < 0 ? progress : prev, progress);
    }

    public int length() {
        return length;
    }

    public boolean blocked() {
        return blocked;
    }

    /** At rest where its state says. */
    public boolean settled() {
        return progress >= 0 && progress == (wantOpen() ? 0 : length);
    }

    /** The drive and the housings on it. */
    public int height() {
        if (level == null) return 2;
        int h = 1;
        while (h < MAX_HEIGHT && level.getBlockState(worldPosition.above(h)).getBlock() instanceof GateHousingBlock) h++;
        return h;
    }

    /** Free run out of the housing to the next solid block (or the leaves of this gate). */
    int measure() {
        Direction out = out();
        int n = 0;
        while (n < MAX_LENGTH) {
            BlockState s = level.getBlockState(worldPosition.relative(out, n + 1));
            if (!(s.isAir() || s.canBeReplaced() || s.getBlock() instanceof GateLeafBlock)) break;
            n++;
        }
        return n;
    }

    /** Set moving by the drive. */
    void started(boolean open) {
        if (open == false && (length <= 0 || progress <= 0)) length = measure();
        moving = 0;
        level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.7f, 0.5f);
        sync();
    }

    public void step() {
        if (level == null) return;
        boolean server = !level.isClientSide;
        prev = progress;
        if (server && length <= 0 && progress < 0) length = measure();
        int len = length;
        float target = wantOpen() ? 0 : len;
        if (progress < 0) {
            progress = prev = target;
            if (server) {
                for (int j = 1; j <= len; j++) column(j, progress >= j - 0.5f);
                sync();
            }
            return;
        }
        if (progress == target) return;
        float next = progress < target ? Math.min(target, progress + SPEED) : Math.max(target, progress - SPEED);
        if (!server) {
            if (!blocked) progress = next;
            return;
        }
        boolean was = blocked;
        blocked = false;
        if (next > progress) {
            for (int j = 1; j <= len; j++) {
                if (next < j - 0.5f) break;
                if (isLeaf(j)) continue;
                if (free(j)) column(j, true);
                else {
                    next = Math.max(progress, Math.min(next, j - 0.5f - 0.001f));
                    blocked = true;
                    break;
                }
            }
        } else {
            for (int j = len; j >= 1; j--) if (next < j - 0.5f && isLeaf(j)) column(j, false);
        }
        progress = next;
        if (!blocked && moving++ % 8 == 0) {
            BlockPos edge = worldPosition.relative(out(), Math.max(1, Math.round(progress)));
            level.playSound(null, edge, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.8f, 0.6f);
        }
        if (progress == target)
            level.playSound(null, worldPosition, wantOpen() ? SoundEvents.PISTON_CONTRACT : SoundEvents.IRON_DOOR_CLOSE,
                    SoundSource.BLOCKS, 0.8f, 0.6f);
        if (blocked != was || progress == target) sync();
        setChanged();
    }

    private BlockPos at(int j, int y) {
        return worldPosition.relative(out(), j).above(y);
    }

    private boolean isLeaf(int j) {
        return level.getBlockState(at(j, 0)).getBlock() instanceof GateLeafBlock;
    }

    /** Nothing in the column that the gate would shut on: no block, nobody standing there. */
    private boolean free(int j) {
        int h = height();
        for (int y = 0; y < h; y++) {
            BlockState s = level.getBlockState(at(j, y));
            if (!(s.isAir() || s.canBeReplaced() || s.getBlock() instanceof GateLeafBlock)) return false;
        }
        BlockPos b = at(j, 0);
        AABB box = new AABB(b.getX(), b.getY(), b.getZ(), b.getX() + 1, b.getY() + h, b.getZ() + 1);
        return level.getEntities((Entity) null, box, e -> e.isAlive() && !e.isSpectator()
                && (e instanceof LivingEntity || e.isPickable())).isEmpty();
    }

    private void column(int j, boolean shut) {
        int h = height();
        BlockState leaf = ModBlocks.GATE_LEAF.get().defaultBlockState().setValue(GateLeafBlock.FACING, out());
        for (int y = 0; y < h; y++) {
            BlockPos p = at(j, y);
            BlockState s = level.getBlockState(p);
            if (shut && (s.isAir() || s.canBeReplaced())) level.setBlock(p, leaf, 3);
            else if (!shut && s.getBlock() instanceof GateLeafBlock) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** Takes away the leaves of a gate whose drive is gone. */
    static void clearLeaves(Level level, BlockPos drive, Direction out) {
        for (int j = 1; j <= MAX_LENGTH; j++) {
            boolean any = false;
            for (int y = 0; y < MAX_HEIGHT; y++) {
                BlockPos p = drive.relative(out, j).above(y);
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof GateLeafBlock && s.getValue(GateLeafBlock.FACING) == out) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    any = true;
                }
            }
            if (!any) break;
        }
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (progress >= 0) tag.putFloat("progress", progress);
        tag.putInt("length", length);
        tag.putBoolean("blocked", blocked);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        float p = tag.contains("progress") ? tag.getFloat("progress") : -1;
        // on the client a fresh value is taken over smoothly
        if (level != null && level.isClientSide && progress >= 0 && p >= 0 && Math.abs(p - progress) < 1.5f) prev = progress;
        else prev = p;
        progress = p;
        length = tag.getInt("length");
        blocked = tag.getBoolean("blocked");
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
