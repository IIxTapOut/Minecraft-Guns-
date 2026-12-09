package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mercenary raids: while a player stays in a village, now and then a squad (led by an officer, with a machine
 * gunner, a medic and, in bigger squads, a sniper) moves in from outside and attacks villagers, golems and players.
 * A boss bar tracks the squad; wiping it out earns Hero of the Village for everyone who stayed to defend.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class MercenaryRaids {
    public static final String COOLDOWN_TAG = "modernarms_raid_cooldown";
    public static final int CHECK_INTERVAL = 600, COOLDOWN = 72000, TIMEOUT = 12000;
    private static final List<Raid> ACTIVE = new ArrayList<>();

    public static final class Raid {
        public final ServerLevel level;
        public final BlockPos center;
        public final List<UUID> members = new ArrayList<>();
        public final ServerBossEvent bar;
        public final int total;
        /** An attack on the player's base (not a village): a wider area, no Hero of the Village. */
        public final boolean onBase;
        public int age;
        public boolean finished, won;
        /** One wave of a village mission (the mission counts and rewards it). */
        public boolean forMission;
        /** Where the attackers fell and what they fired (for the spoils crate). */
        public final List<BlockPos> fallen = new ArrayList<>();
        public final List<de.modernarms.gun.Caliber> calibers = new ArrayList<>();
        /** Where the spoils crate was left (after a won base attack). */
        public BlockPos spoils;

        Raid(ServerLevel level, BlockPos center, List<MercenaryEntity> squad) {
            this(level, center, squad, false);
        }

        public Raid(ServerLevel level, BlockPos center, List<MercenaryEntity> squad, boolean onBase) {
            this.level = level;
            this.center = center;
            this.onBase = onBase;
            bar = new ServerBossEvent(Component.translatable(onBase ? "event.modernarms.base_attack" : "event.modernarms.raid"),
                    BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
            for (MercenaryEntity m : squad) members.add(m.getUUID());
            this.total = squad.size();
        }

        /** How far from the centre players see the boss bar. */
        public int reach() {
            return onBase ? 192 : 96;
        }

        public int alive() {
            int n = 0;
            for (UUID id : members) {
                var e = level.getEntity(id);
                if (e != null && e.isAlive()) n++;
            }
            return n;
        }

        void tick() {
            age++;
            AABB area = new AABB(center).inflate(reach());
            for (ServerPlayer p : level.players()) {
                boolean near = area.contains(p.position());
                if (near && !bar.getPlayers().contains(p)) bar.addPlayer(p);
                if (!near && bar.getPlayers().contains(p)) bar.removePlayer(p);
            }
            if (age % 10 != 0) return;
            // members that are not loaded count as alive until the timeout
            int alive = 0, loaded = 0;
            for (UUID id : members) {
                var e = level.getEntity(id);
                if (e == null) alive++;
                else {
                    loaded++;
                    if (e.isAlive()) alive++;
                }
            }
            bar.setProgress(total == 0 ? 0 : alive / (float) total);
            if (alive == 0 && loaded >= 0) finish(true);
            else if (age > TIMEOUT) finish(false);
        }

        void finish(boolean victory) {
            finished = true;
            won = victory;
            // a wave of a village mission counts with the mission, not on its own
            if (!forMission) {
                for (ServerPlayer p : victory ? bar.getPlayers() : java.util.List.<ServerPlayer>of())
                    de.modernarms.record.ServiceRecord.add(p, onBase ? de.modernarms.record.ServiceRecord.ATTACKS : de.modernarms.record.ServiceRecord.VILLAGES, 1);
                if (victory && !onBase) VillageAllies.ally(level, center, bar.getPlayers().isEmpty() ? null : bar.getPlayers().iterator().next());
            }
            if (victory && onBase) {
                spoils = de.modernarms.fob.BattleLoot.leaveCrate(this);
                for (ServerPlayer p : bar.getPlayers()) {
                    p.displayClientMessage(Component.translatable("event.modernarms.base_attack.victory").withStyle(ChatFormatting.GREEN), false);
                    level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1f);
                }
            } else if (victory) {
                for (ServerPlayer p : bar.getPlayers()) {
                    p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 48000, 0, false, false, true));
                    p.displayClientMessage(Component.translatable("event.modernarms.raid.victory").withStyle(ChatFormatting.GREEN), false);
                    level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1f);
                }
            } else {
                // stragglers stop raiding and become ordinary mercenaries again
                for (UUID id : members) {
                    if (level.getEntity(id) instanceof MercenaryEntity m) m.setRaidCenter(null);
                }
            }
            bar.removeAllPlayers();
        }
    }

    public static List<Raid> active() {
        return ACTIVE;
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        for (Raid r : new ArrayList<>(ACTIVE)) {
            if (r.level != level) continue;
            r.tick();
            if (r.finished) ACTIVE.remove(r);
        }
        if (level.dimension() != Level.OVERWORLD || level.getGameTime() % CHECK_INTERVAL != 0) return;
        if (!Config.MERCENARY_RAIDS.get() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (level.getDayTime() / 24000L < 3) return;   // give a new world a few quiet days
        for (ServerPlayer p : level.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            var data = p.getPersistentData();
            if (level.getGameTime() < data.getLong(COOLDOWN_TAG)) continue;
            if (!inVillage(level, p.blockPosition())) continue;
            if (level.random.nextFloat() >= Config.RAID_CHANCE.get()) continue;
            if (ACTIVE.stream().anyMatch(r -> r.center.closerThan(p.blockPosition(), 128))) continue;
            data.putLong(COOLDOWN_TAG, level.getGameTime() + COOLDOWN);
            start(level, p.blockPosition());
        }
    }

    public static boolean inVillage(ServerLevel level, BlockPos pos) {
        return level.isVillage(pos) && level.getEntitiesOfClass(AbstractVillager.class, new AABB(pos).inflate(48)).size() >= 3;
    }

    /** Spawns a squad outside the village at {@code center} and starts the raid. */
    public static Raid start(ServerLevel level, BlockPos center) {
        var rnd = level.random;
        long days = level.getDayTime() / 24000L;
        int size = Math.min(8, 3 + level.getDifficulty().getId() + (int) Math.min(3, days / 10));
        List<MercenaryRole> roles = roles(size);
        double angle = rnd.nextDouble() * Math.PI * 2;
        double dist = 36 + rnd.nextInt(12);
        BlockPos base = center.offset((int) (Math.cos(angle) * dist), 0, (int) (Math.sin(angle) * dist));
        List<MercenaryEntity> squad = squad(level, base, roles, center);
        Raid raid = new Raid(level, center, squad);
        ACTIVE.add(raid);
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(center, 96)) {
                raid.bar.addPlayer(p);
                p.displayClientMessage(Component.translatable("event.modernarms.raid.start").withStyle(ChatFormatting.RED), false);
                // distant shots from the direction the squad comes from
                var dir = net.minecraft.world.phys.Vec3.atCenterOf(base).subtract(p.position()).normalize().scale(16);
                level.playSound(null, p.getX() + dir.x, p.getY(), p.getZ() + dir.z, ModSounds.DISTANT_RIFLE.get(), SoundSource.HOSTILE, 3f, 1f);
            }
        }
        return raid;
    }

    /** The roles of a squad of this size: an officer and a machine gunner always, a medic and a sniper in bigger ones. */
    public static List<MercenaryRole> roles(int size) {
        List<MercenaryRole> roles = new ArrayList<>();
        roles.add(MercenaryRole.OFFICER);
        roles.add(MercenaryRole.HEAVY);
        if (size >= 5) roles.add(MercenaryRole.MEDIC);
        if (size >= 6) roles.add(MercenaryRole.SNIPER);
        while (roles.size() < size) roles.add(MercenaryRole.RIFLEMAN);
        return roles;
    }

    /** Spawns a squad around {@code at} on the ground; it moves in on {@code center}. */
    public static List<MercenaryEntity> squad(ServerLevel level, BlockPos at0, List<MercenaryRole> roles, BlockPos center) {
        var rnd = level.random;
        List<MercenaryEntity> squad = new ArrayList<>();
        for (MercenaryRole role : roles) {
            BlockPos at = at0.offset(rnd.nextInt(7) - 3, 0, rnd.nextInt(7) - 3);
            at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
            MercenaryEntity m = ModEntities.MERCENARY.get().create(level);
            if (m == null) continue;
            m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rnd.nextFloat() * 360f, 0f);
            m.setRole(role);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
            m.setPersistenceRequired();
            m.setRaidCenter(center);
            level.addFreshEntity(m);
            squad.add(m);
        }
        return squad;
    }

    /** Starts tracking a raid made elsewhere (an attack on the base). */
    public static void track(Raid r) {
        ACTIVE.add(r);
    }

    private MercenaryRaids() {}
}
