package de.modernarms.silo;

import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The silo door's drive: the door is two heavy halves lying on rails over the shaft, one block above the apron. To
 * open, the halves slide apart, each {@link #TRAVEL} blocks to its side; to close they slide back until they meet over
 * the middle of the shaft. The drive puts up the (invisible, solid) door blocks wherever a half covers most of a
 * column and takes them away behind it; its renderer draws the halves gliding. Nobody gets shut in: a column with
 * someone standing in it stays open until they have stepped away.
 * <p>
 * In the drive's frame "along" is its FACING (the door's rows 1..{@link #ROWS} lie that way) and "across" the axis
 * the halves slide on (counter-clockwise of FACING); across positions are measured from the middle of the drive.
 */
public class SiloHatchBlockEntity extends BlockEntity {
    /** Rows of the door along FACING (the first next to the drive), half its width across, how far each half slides. */
    public static final int ROWS = 9;
    public static final float HALF = 4.5f, TRAVEL = 4f;
    /** Blocks per tick: open in five seconds. */
    public static final float SPEED = 0.04f;
    /** Columns either side of the middle that the door can lie over. */
    public static final int REACH = 9;

    /** How far each half has slid out (0 shut, TRAVEL open); -1 until it has taken the state it was saved with. */
    private float open = -1, prev = -1;
    private boolean want;
    private int moving;
    /** The columns that held door blocks at the last update (bit per column -REACH..REACH). */
    private int columns = -1;

    public SiloHatchBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SILO_HATCH_BE.get(), pos, state);
    }

    public Direction along() {
        return getBlockState().getValue(HorizontalDirectionalBlock.FACING);
    }

    public Direction across() {
        return along().getCounterClockWise();
    }

    /** How far the halves have slid out, between two ticks. */
    public float open(float partial) {
        if (open < 0) return want ? TRAVEL : 0;
        return Mth.lerp(partial, prev < 0 ? open : prev, open);
    }

    public boolean isOpen() {
        return open >= TRAVEL - 1e-4f;
    }

    public boolean isShut() {
        return open >= 0 && open <= 1e-4f && !want;
    }

    public boolean moving() {
        return open >= 0 && open != (want ? TRAVEL : 0);
    }

    /** Sets the door moving (or back): open or shut. */
    public void setOpen(boolean o) {
        if (want == o || level == null) return;
        want = o;
        moving = 0;
        level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.5f, 0.4f);
        sync();
    }

    public void step() {
        if (level == null) return;
        boolean server = !level.isClientSide;
        prev = open;
        float target = want ? TRAVEL : 0;
        if (open < 0) {
            open = prev = target;
            if (server) {
                lay();
                sync();
            }
            return;
        }
        if (open == target) {
            if (server && level.getGameTime() % 20 == 0) lay(); // somebody stood in the way: close the gap now
            return;
        }
        open = open < target ? Math.min(target, open + SPEED) : Math.max(target, open - SPEED);
        if (!server) {
            if (moving++ % 3 == 0) dust();
            return;
        }
        lay();
        if (moving++ % 16 == 0)
            level.playSound(null, worldPosition.above(), ModSounds.SILO_HATCH.get(), SoundSource.BLOCKS, 3f, 0.9f + level.random.nextFloat() * 0.1f);
        if (open == target) {
            level.playSound(null, worldPosition.above(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 3f, 0.4f);
            level.playSound(null, worldPosition.above(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.8f, 0.5f);
            sync();
        }
        setChanged();
    }

    /** Dust and grit off the rails under the moving halves (client). */
    private void dust() {
        float o = open;
        Direction al = along(), ac = across();
        for (int s : new int[]{-1, 1}) {
            double a = s * (o + HALF);
            for (int j : new int[]{1, ROWS}) {
                double x = worldPosition.getX() + 0.5 + ac.getStepX() * a + al.getStepX() * j;
                double z = worldPosition.getZ() + 0.5 + ac.getStepZ() * a + al.getStepZ() * j;
                level.addParticle(ParticleTypes.POOF, x, worldPosition.getY() + 1.1, z, 0, 0.02, 0);
            }
        }
    }

    /** How much of column i (across, -REACH..REACH) the halves cover now (0..1). */
    public static float cover(float open, int i) {
        float a0 = i - 0.5f, a1 = i + 0.5f;
        float left = Math.max(0, Math.min(a1, -open) - Math.max(a0, -HALF - open));
        float right = Math.max(0, Math.min(a1, HALF + open) - Math.max(a0, open));
        return left + right;
    }

    /** Puts up the door blocks where a half covers most of a column, takes them away where none does. */
    private void lay() {
        int mask = 0;
        for (int i = -REACH; i <= REACH; i++) {
            boolean shut = cover(Math.max(0, open), i) >= 0.5f;
            if (shut && !column(i, true)) shut = false;
            if (!shut) column(i, false);
            if (shut) mask |= 1 << (i + REACH);
        }
        columns = mask;
    }

    private BlockPos cell(int i, int j) {
        return worldPosition.relative(across(), i).relative(along(), j).above();
    }

    /** Fills (or clears) one column of the door; false if somebody stands in it and it was left open. */
    private boolean column(int i, boolean shut) {
        BlockState lid = ModBlocks.SILO_LID.get().defaultBlockState();
        if (shut) {
            BlockPos a = cell(i, 1), b = cell(i, ROWS);
            AABB box = new AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()),
                    Math.max(a.getX(), b.getX()) + 1, a.getY() + 1, Math.max(a.getZ(), b.getZ()) + 1);
            boolean blocked = !level.getEntities((Entity) null, box, e -> e.isAlive() && !e.isSpectator() && !(e instanceof CruiseMissileEntity)
                    && (e instanceof net.minecraft.world.entity.LivingEntity || e.isPickable())).isEmpty();
            for (int j = 1; j <= ROWS; j++) {
                BlockPos p = cell(i, j);
                BlockState s = level.getBlockState(p);
                if (s.is(lid.getBlock())) continue;
                if (blocked) return false;
                if (s.isAir() || s.canBeReplaced()) level.setBlock(p, lid, 3);
            }
            return true;
        }
        for (int j = 1; j <= ROWS; j++) {
            BlockPos p = cell(i, j);
            if (level.getBlockState(p).is(lid.getBlock())) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
        return true;
    }

    /** Takes the door blocks away (the drive is gone). */
    void clearLid() {
        if (level == null || level.isClientSide) return;
        for (int i = -REACH; i <= REACH; i++) column(i, false);
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (open >= 0) tag.putFloat("open", open);
        tag.putBoolean("want", want);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        float o = tag.contains("open") ? tag.getFloat("open") : -1;
        if (level != null && level.isClientSide && open >= 0 && o >= 0 && Math.abs(o - open) < 1f) prev = open;
        else prev = o;
        open = o;
        want = tag.getBoolean("want");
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
