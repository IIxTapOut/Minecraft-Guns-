package de.modernarms.silo;

import de.modernarms.fob.FobFuel;
import de.modernarms.fob.WarningLightBlock;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The silo: the launch stand at the foot of the shaft holds (at most) one cruise missile and runs a launch. A launch
 * goes: the warning lights turn and the horn sounds while the door slides open; then ignition - smoke and fire fill
 * the shaft and pour out of it - and the missile climbs out on its booster; a while later the door shuts again. The
 * stand draws the missile while it is loaded (see the renderer). Its door drive lies {@link #DOOR_UP} blocks up and
 * {@link #DOOR_BACK} back against FACING.
 */
public class SiloBlockEntity extends BlockEntity {
    public static final int DOOR_UP = 14, DOOR_BACK = 5;
    /** Shortest and longest distance to a target (blocks). */
    public static final int MIN_RANGE = 200, MAX_RANGE = 8000;
    /** Diesel a launch takes for the door, the pumps and the launch electrics. */
    public static final double DIESEL = 20;
    /** Ticks from the door being open to lift-off, after lift-off until the door shuts, before giving up waiting. */
    public static final int IGNITION = 50, AWAY = 160, DOOR_WAIT = 400;
    /** How high the missile's middle stands above the launch stand's top. */
    public static final double MISSILE_UP = 4.8;

    public enum Phase { IDLE, OPENING, IGNITION, AWAY }

    private boolean loaded;
    private Phase phase = Phase.IDLE;
    private int timer;
    private int tx, tz;
    @Nullable
    private UUID owner;
    /** Warning lights round the silo (found at the start of a launch). */
    private final List<BlockPos> lights = new ArrayList<>();

    public SiloBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SILO_BE.get(), pos, state);
    }

    public Direction facing() {
        return getBlockState().getValue(HorizontalDirectionalBlock.FACING);
    }

    public boolean loaded() {
        return loaded;
    }

    public Phase phase() {
        return phase;
    }

    public int timer() {
        return timer;
    }

    public int targetX() {
        return tx;
    }

    public int targetZ() {
        return tz;
    }

    public BlockPos doorPos() {
        return worldPosition.above(DOOR_UP).relative(facing().getOpposite(), DOOR_BACK);
    }

    @Nullable
    public SiloHatchBlockEntity door() {
        return level != null && level.getBlockEntity(doorPos()) instanceof SiloHatchBlockEntity h ? h : null;
    }

    /** Where the missile's middle is while it stands on the stand. */
    public Vec3 missileAt() {
        return Vec3.atBottomCenterOf(worldPosition).add(0, 1 + MISSILE_UP, 0);
    }

    /** The top of the shaft (the door's middle, one below it). */
    public Vec3 shaftTop() {
        return Vec3.atBottomCenterOf(worldPosition).add(0, DOOR_UP + 1, 0);
    }

    /** Puts a missile on the stand; false if there is one already or a launch is under way. */
    public boolean load() {
        if (loaded || phase != Phase.IDLE || level == null) return false;
        loaded = true;
        level.playSound(null, worldPosition.above(4), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.5f, 0.5f);
        level.playSound(null, worldPosition.above(4), SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.5f, 0.6f);
        sync();
        return true;
    }

    /** For tests and the scenes: take the missile off the stand. */
    public void unload() {
        loaded = false;
        sync();
    }

    public double distanceTo(int x, int z) {
        return Math.hypot(x + 0.5 - (worldPosition.getX() + 0.5), z + 0.5 - (worldPosition.getZ() + 0.5));
    }

    /**
     * Starts a launch on the point x/z. Returns null when it is under way, otherwise why not (a message key's last
     * part).
     */
    @Nullable
    public String launch(@Nullable ServerPlayer by, int x, int z) {
        if (!(level instanceof ServerLevel sl)) return "busy";
        if (phase != Phase.IDLE) return "busy";
        if (!loaded) return "empty";
        double d = distanceTo(x, z);
        if (d < MIN_RANGE) return "close";
        if (d > MAX_RANGE) return "far";
        SiloHatchBlockEntity door = door();
        if (door == null) return "door";
        if (FobFuel.needed() && FobFuel.take(sl, DIESEL) < DIESEL * 0.99) return "diesel";
        tx = x;
        tz = z;
        owner = by == null ? null : by.getUUID();
        phase = Phase.OPENING;
        timer = 0;
        door.setOpen(true);
        findLights();
        lights(true);
        Vec3 top = shaftTop();
        sl.playSound(null, top.x, top.y, top.z, ModSounds.SILO_KLAXON.get(), SoundSource.BLOCKS, 8f, 1f);
        sync();
        if (by != null) de.modernarms.record.Achievements.award(by, "cruise_launch");
        return null;
    }

    /** Calls the launch off before ignition (the door shuts again, the missile stays). */
    public boolean abort() {
        if (phase != Phase.OPENING) return false;
        finish();
        return true;
    }

    public void tick() {
        if (level == null) return;
        if (level.isClientSide) {
            clientTick();
            return;
        }
        ServerLevel sl = (ServerLevel) level;
        Vec3 top = shaftTop();
        switch (phase) {
            case IDLE -> {
                return;
            }
            case OPENING -> {
                timer++;
                if (timer % 40 == 0) sl.playSound(null, top.x, top.y, top.z, ModSounds.SILO_KLAXON.get(), SoundSource.BLOCKS, 8f, 1f);
                SiloHatchBlockEntity door = door();
                if (door == null || timer > DOOR_WAIT) {
                    tell(Component.translatable("message.modernarms.silo.aborted").withStyle(ChatFormatting.RED));
                    finish();
                    return;
                }
                if (door.isOpen()) {
                    phase = Phase.IGNITION;
                    timer = 0;
                    Vec3 m = missileAt();
                    sl.playSound(null, m.x, m.y + 6, m.z, ModSounds.SILO_LAUNCH.get(), SoundSource.BLOCKS, 24f, 1f);
                    sync();
                }
            }
            case IGNITION -> {
                timer++;
                if (timer == IGNITION) liftOff(sl);
            }
            case AWAY -> {
                timer++;
                if (timer == AWAY) finish();
            }
        }
        setChanged();
    }

    private void liftOff(ServerLevel sl) {
        Vec3 m = missileAt();
        CruiseMissileEntity missile = new CruiseMissileEntity(sl, m, new Vec3(tx + 0.5, 0, tz + 0.5), owner);
        sl.addFreshEntity(missile);
        loaded = false;
        phase = Phase.AWAY;
        timer = 0;
        de.modernarms.gun.NoiseHandler.noise(sl, null, shaftTop(), 192);
        int secs = Math.round(CruiseMissileEntity.flightTicks(distanceTo(tx, tz)) / 20f);
        tell(Component.translatable("message.modernarms.silo.launched", tx, tz, Math.round(distanceTo(tx, tz)), secs)
                .withStyle(ChatFormatting.GOLD));
        sync();
    }

    private void finish() {
        SiloHatchBlockEntity door = door();
        if (door != null) door.setOpen(false);
        lights(false);
        phase = Phase.IDLE;
        timer = 0;
        sync();
    }

    private void tell(Component c) {
        if (!(level instanceof ServerLevel sl)) return;
        ServerPlayer p = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        if (p != null) p.displayClientMessage(c, false);
        Vec3 top = shaftTop();
        for (ServerPlayer o : sl.players())
            if (o != p && o.position().distanceToSqr(top) < 48 * 48) o.displayClientMessage(c, false);
    }

    private void findLights() {
        lights.clear();
        BlockPos c = doorPos();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -16; x <= 16; x++)
            for (int z = -16; z <= 16; z++)
                for (int y = -DOOR_UP - 2; y <= 4; y++) {
                    m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
                    if (level.getBlockState(m).getBlock() instanceof WarningLightBlock) lights.add(m.immutable());
                }
    }

    private void lights(boolean on) {
        for (BlockPos p : lights) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof WarningLightBlock && s.hasProperty(WarningLightBlock.LIT) && s.getValue(WarningLightBlock.LIT) != on)
                level.setBlock(p, s.setValue(WarningLightBlock.LIT, on), 3);
        }
    }

    /** What the launch looks like from close by: the shaft filling with smoke and fire, then belching it out. */
    private void clientTick() {
        if (phase != Phase.IGNITION && phase != Phase.AWAY) return;
        timer++;
        RandomSource r = level.random;
        Vec3 base = Vec3.atBottomCenterOf(worldPosition).add(0, 1, 0);
        Vec3 top = shaftTop();
        if (phase == Phase.IGNITION) {
            // the booster lights: fire and white smoke boil up at the foot of the shaft
            for (int i = 0; i < 6; i++) {
                level.addParticle(ParticleTypes.FLAME, base.x + r.nextGaussian() * 0.8, base.y + r.nextDouble(), base.z + r.nextGaussian() * 0.8,
                        r.nextGaussian() * 0.08, 0.05, r.nextGaussian() * 0.08);
                level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, base.x + r.nextGaussian() * 1.4, base.y + r.nextDouble() * timer * 0.25,
                        base.z + r.nextGaussian() * 1.4, r.nextGaussian() * 0.05, 0.08 + timer * 0.004, r.nextGaussian() * 0.05);
            }
            if (timer > IGNITION / 2) for (int i = 0; i < 4; i++)
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, top.x + r.nextGaussian() * 1.5, top.y,
                        top.z + r.nextGaussian() * 1.5, r.nextGaussian() * 0.04, 0.1 + r.nextDouble() * 0.05, r.nextGaussian() * 0.04);
        } else if (timer < 120) {
            // after lift-off the shaft belches smoke and the last flames for a while, rolling out over the apron
            int n = timer < 30 ? 10 : 4;
            for (int i = 0; i < n; i++) {
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, top.x + r.nextGaussian() * 1.8, top.y + r.nextDouble(),
                        top.z + r.nextGaussian() * 1.8, r.nextGaussian() * 0.06, 0.12 + r.nextDouble() * 0.08, r.nextGaussian() * 0.06);
                if (timer < 30) {
                    double a = r.nextDouble() * Math.PI * 2, sp = 0.25 + r.nextDouble() * 0.2;
                    level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, top.x + Math.cos(a) * 3.5, top.y + 0.3, top.z + Math.sin(a) * 3.5,
                            Math.cos(a) * sp, 0.01, Math.sin(a) * sp);
                    level.addParticle(ParticleTypes.LAVA, top.x + r.nextGaussian(), top.y, top.z + r.nextGaussian(), 0, 0, 0);
                }
            }
        }
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putBoolean("loaded", loaded);
        tag.putString("phase", phase.name());
        tag.putInt("timer", timer);
        tag.putInt("tx", tx);
        tag.putInt("tz", tz);
        if (owner != null) tag.putUUID("owner", owner);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        loaded = tag.getBoolean("loaded");
        try {
            phase = Phase.valueOf(tag.getString("phase"));
        } catch (IllegalArgumentException e) {
            phase = Phase.IDLE;
        }
        timer = tag.getInt("timer");
        tx = tag.getInt("tx");
        tz = tag.getInt("tz");
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        return saveWithoutMetadata(reg);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The silo a console at this place belongs to: the nearest launch stand within 32 blocks. */
    @Nullable
    public static SiloBlockEntity near(Level level, BlockPos at) {
        SiloBlockEntity best = null;
        double bestD = 32 * 32;
        int r = 2;
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                if (!level.hasChunk(x, z)) continue;
                for (BlockEntity be : level.getChunk(x, z).getBlockEntities().values()) {
                    if (!(be instanceof SiloBlockEntity s)) continue;
                    double d = s.getBlockPos().distSqr(at);
                    if (d < bestD) {
                        bestD = d;
                        best = s;
                    }
                }
            }
        return best;
    }
}
