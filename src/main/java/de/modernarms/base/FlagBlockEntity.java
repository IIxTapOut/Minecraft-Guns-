package de.modernarms.base;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A flag point. Whoever holds the ground round it alone raises their flag: players (and their soldiers) a blue one,
 * mercenaries a red one; an enemy flag has to come down first. Both sides there: contested, nothing moves. A point
 * the players hold gives them a place to come back to after a death, and draws mercenary counter-attacks while a
 * player is about.
 */
public class FlagBlockEntity extends BlockEntity {
    /** Standing this close (flat) counts as holding the ground. */
    public static final double RADIUS = 8;
    /** Players this close see how the fight for the point goes. */
    public static final double BAR_RANGE = 32;
    /** Counter-attacks come only while a player is this close. */
    public static final double ATTACK_RANGE = 96;
    /** How far one man moves the flag in half a second; up to three count. */
    public static final float RATE = 0.04f;
    public static final int NEUTRAL = 0, PLAYERS = 1, MERCENARIES = 2;

    private int owner;
    /** -1 (the mercenaries' flag at the top) .. 1 (the players'). */
    private float progress;
    private int attackTimer, waves;
    private boolean contested;
    private ServerBossEvent bar;

    public FlagBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.FLAG_BE.get(), pos, state);
    }

    public int owner() {
        return owner;
    }

    public float progress() {
        return progress;
    }

    public int waves() {
        return waves;
    }

    /** Starts as the given side's point, its flag at the top (structures, tests). */
    public void setOwner(int side) {
        owner = side;
        progress = side == PLAYERS ? 1f : side == MERCENARIES ? -1f : 0f;
        if (side == PLAYERS) attackTimer = firstAttack();
        if (level != null) showCloth();
        setChanged();
    }

    /** Time to the next counter-attack (ticks), so the next one comes now. */
    public void attackNow() {
        attackTimer = 0;
    }

    // ------------------------------------------------------------------ ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, FlagBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        if (sl.getGameTime() % 10 != Math.floorMod(pos.asLong(), 10)) return;
        be.tick(sl);
        if (sl.getGameTime() % 100 < 10) de.modernarms.map.MapIntel.note(sl, pos, de.modernarms.map.MapIntel.flagKind(be.owner()));
    }

    private boolean inside(LivingEntity e) {
        return Math.hypot(e.getX() - (worldPosition.getX() + 0.5), e.getZ() - (worldPosition.getZ() + 0.5)) <= RADIUS
                && Math.abs(e.getY() - worldPosition.getY()) < 6 && e.isAlive();
    }

    private void tick(ServerLevel sl) {
        AABB box = new AABB(worldPosition).inflate(RADIUS, 6, RADIUS);
        int ours = 0, theirs = 0;
        for (Player p : sl.players()) if (!p.isSpectator() && inside(p)) ours++;
        for (SoldierEntity s : sl.getEntitiesOfClass(SoldierEntity.class, box, this::inside)) ours++;
        for (MercenaryEntity m : sl.getEntitiesOfClass(MercenaryEntity.class, box, this::inside)) theirs++;
        contested = ours > 0 && theirs > 0;
        float before = progress;
        if (ours > 0 && theirs == 0) progress += RATE * Math.min(ours, 3);
        else if (theirs > 0 && ours == 0) progress -= RATE * Math.min(theirs, 3);
        else if (ours == 0) {
            // nobody there: the flag drifts back to where its holder left it
            float rest = owner == PLAYERS ? 1f : owner == MERCENARIES ? -1f : 0f;
            progress += Mth.clamp(rest - progress, -0.01f, 0.01f);
        }
        progress = Mth.clamp(progress, -1f, 1f);
        if (progress >= 1f && owner != PLAYERS) taken(sl, PLAYERS);
        else if (progress <= -1f && owner != MERCENARIES) taken(sl, MERCENARIES);
        else if ((owner == PLAYERS && progress <= 0f) || (owner == MERCENARIES && progress >= 0f)) lost(sl);
        if (before != progress) {
            showCloth();
            setChanged();
        }
        FlagBlock.raisePole(sl, worldPosition, getBlockState());
        updateBar(sl);
        counterAttack(sl);
    }

    private void taken(ServerLevel sl, int side) {
        int was = owner;
        owner = side;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        if (side == PLAYERS) {
            attackTimer = firstAttack();
            sl.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1.2f);
            ExperienceOrb.award(sl, c.add(0, 1, 0), 30);
            var adv = sl.getServer().getAdvancements().get(ModernArms.id("flag_raised"));
            for (ServerPlayer p : players(sl, RADIUS * 3)) {
                p.displayClientMessage(Component.translatable("message.modernarms.flag.taken"), true);
                if (adv != null) p.getAdvancements().award(adv, "raised");
            }
        } else {
            sl.playSound(null, worldPosition, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2f, 1.3f);
            if (was != MERCENARIES)
                for (ServerPlayer p : players(sl, ATTACK_RANGE))
                    p.displayClientMessage(Component.translatable("message.modernarms.flag.lost"), true);
        }
        setChanged();
    }

    private void lost(ServerLevel sl) {
        if (owner == PLAYERS)
            for (ServerPlayer p : players(sl, ATTACK_RANGE)) p.displayClientMessage(Component.translatable("message.modernarms.flag.falling"), true);
        owner = NEUTRAL;
        setChanged();
    }

    private List<ServerPlayer> players(ServerLevel sl, double range) {
        Vec3 c = Vec3.atCenterOf(worldPosition);
        return sl.players().stream().filter(p -> !p.isSpectator() && p.distanceToSqr(c) < range * range).toList();
    }

    // ------------------------------------------------------------------ counter-attacks

    private int firstAttack() {
        return 2400 + (level == null ? 0 : level.getRandom().nextInt(2400));
    }

    private void counterAttack(ServerLevel sl) {
        if (owner != PLAYERS || sl.getDifficulty() == Difficulty.PEACEFUL) return;
        if (players(sl, ATTACK_RANGE).isEmpty()) return;
        attackTimer -= 10;
        if (attackTimer > 0) return;
        attackTimer = 6000 + sl.getRandom().nextInt(6000);
        int n = 3 + Math.min(3, waves / 2);
        double a = sl.getRandom().nextDouble() * Math.PI * 2;
        int spawned = 0;
        for (int i = 0; i < n * 4 && spawned < n; i++) {
            double ang = a + (sl.getRandom().nextDouble() - 0.5) * 0.6, r = 40 + sl.getRandom().nextDouble() * 16;
            int x = Mth.floor(worldPosition.getX() + 0.5 + Math.cos(ang) * r), z = Mth.floor(worldPosition.getZ() + 0.5 + Math.sin(ang) * r);
            if (!sl.hasChunkAt(new BlockPos(x, 0, z))) continue;
            int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos at = new BlockPos(x, y, z);
            if (!sl.getFluidState(at.below()).isEmpty() || !sl.getBlockState(at).isAir()) continue;
            MercenaryEntity m = ModEntities.MERCENARY.get().create(sl);
            if (m == null) continue;
            m.moveTo(x + 0.5, y, z + 0.5, sl.getRandom().nextFloat() * 360f, 0f);
            m.setRole(spawned == 0 && waves > 0 ? MercenaryRole.OFFICER : MercenaryRole.random(sl.getRandom()));
            m.finalizeSpawn(sl, sl.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            m.setPersistenceRequired();
            m.setRaidCenter(worldPosition);
            sl.addFreshEntity(m);
            spawned++;
        }
        if (spawned == 0) return;
        waves++;
        for (ServerPlayer p : players(sl, ATTACK_RANGE)) p.displayClientMessage(Component.translatable("message.modernarms.flag.attack"), false);
        sl.playSound(null, worldPosition, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 4f, 1f);
        setChanged();
    }

    // ------------------------------------------------------------------ the flag and the bar

    /** Where the flag flies: its side's colours, as high up the pole as it has got. */
    private void showCloth() {
        if (level == null) return;
        FlagPoleBlock.Cloth cloth = Math.abs(progress) < 0.02f ? FlagPoleBlock.Cloth.NEUTRAL
                : progress > 0 ? FlagPoleBlock.Cloth.PLAYERS : FlagPoleBlock.Cloth.MERCENARIES;
        int at = 1 + Math.round(Math.abs(progress) * (FlagBlock.HEIGHT - 1));
        for (int i = 1; i <= FlagBlock.HEIGHT; i++) {
            BlockPos p = worldPosition.above(i);
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof FlagPoleBlock)) continue;
            BlockState want = s.setValue(FlagPoleBlock.CLOTH, i == at ? cloth : FlagPoleBlock.Cloth.NONE)
                    .setValue(FlagPoleBlock.FACING, getBlockState().getValue(HorizontalDirectionalBlock.FACING));
            if (want != s) level.setBlock(p, want, 2);
        }
    }

    private Component state() {
        String k = contested ? "contested" : owner == PLAYERS ? (progress < 1f ? "falling" : "held")
                : owner == MERCENARIES ? (progress > -1f ? "rising" : "enemy") : progress > 0.02f ? "rising" : progress < -0.02f ? "falling" : "neutral";
        return Component.translatable("event.modernarms.flag", Component.translatable("event.modernarms.flag." + k));
    }

    private void updateBar(ServerLevel sl) {
        if (bar == null) bar = new ServerBossEvent(state(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);
        bar.setName(state());
        bar.setColor(contested ? BossEvent.BossBarColor.YELLOW : progress > 0.02f ? BossEvent.BossBarColor.BLUE
                : progress < -0.02f ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.WHITE);
        bar.setProgress(Mth.clamp(Math.abs(progress), 0f, 1f));
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer p : sl.players()) {
            boolean near = !p.isSpectator() && Math.hypot(p.getX() - c.x, p.getZ() - c.z) < BAR_RANGE && Math.abs(p.getY() - c.y) < 24;
            if (near && !bar.getPlayers().contains(p)) bar.addPlayer(p);
            if (!near && bar.getPlayers().contains(p)) bar.removePlayer(p);
        }
    }

    void removed() {
        if (bar != null) bar.removeAllPlayers();
        if (level instanceof ServerLevel sl) de.modernarms.map.MapIntel.forget(sl, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        removed();
    }

    // ------------------------------------------------------------------ use

    /** A held point: comes back here after a death. Otherwise: how it stands. */
    public void use(ServerLevel sl, Player player) {
        if (owner == PLAYERS && player instanceof ServerPlayer sp) {
            BlockPos spot = respawnSpot(sl);
            if (spot != null) {
                sp.setRespawnPosition(sl.dimension(), spot, sp.getYRot(), true, false);
                sp.displayClientMessage(Component.translatable("message.modernarms.flag.respawn"), true);
                sl.playSound(null, worldPosition, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 0.9f);
                return;
            }
        }
        player.displayClientMessage(state(), true);
    }

    /** Two free blocks beside the foot of the pole. */
    private BlockPos respawnSpot(ServerLevel sl) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int dy = 0; dy <= 1; dy++) {
                BlockPos p = worldPosition.relative(d).above(dy);
                if (!sl.getBlockState(p).blocksMotion() && !sl.getBlockState(p.above()).blocksMotion()
                        && sl.getFluidState(p).isEmpty() && sl.getBlockState(p.below()).blocksMotion()) return p;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ data

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putInt("Owner", owner);
        tag.putFloat("Progress", progress);
        tag.putInt("AttackTimer", attackTimer);
        tag.putInt("Waves", waves);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        owner = tag.getInt("Owner");
        progress = tag.contains("Progress") ? tag.getFloat("Progress") : owner == PLAYERS ? 1f : owner == MERCENARIES ? -1f : 0f;
        attackTimer = tag.getInt("AttackTimer");
        waves = tag.getInt("Waves");
    }
}
