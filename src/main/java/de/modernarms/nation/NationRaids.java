package de.modernarms.nation;

import de.modernarms.Config;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.NationSoldierEntity;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.RadioCalls;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The fighting of the great powers, kept small and occasional:
 * <ul>
 * <li><b>Attacks on the players</b> ({@link Config#NATION_ATTACKS}): a nation at war with the players sends a squad of
 * a few soldiers (sometimes with a jeep) every {@link Config#NATION_ATTACK_DAYS} days or so - against the base when
 * someone is there, otherwise against a player out in the open. The radio warns from which side it comes. Its men
 * never break blocks; what is left of it goes home after a few minutes.</li>
 * <li><b>Battles among them</b> ({@link Config#NATION_BATTLES}): while a player is near the base of a nation at war,
 * its enemy now and then attacks it with a squad (the garrison fights back); from farther off the fighting is heard,
 * and every day the radio brings a front report - the side that lost ground builds its base more slowly.</li>
 * </ul>
 */
public final class NationRaids {
    /** How far off a squad starts from what it attacks. */
    public static final double APPROACH = 70;
    /** How long a squad stays (ticks) before what is left of it withdraws. */
    public static final int RAID_TICKS = 6000;
    /** A player this near a nation's base sees the battles there; this near, hears them. */
    public static final double WATCH = 260, HEAR = 700;
    /** Ticks between two attacks on the same base by its enemies (and a random part on top). */
    public static final int BATTLE_EVERY = 3600, BATTLE_RANDOM = 2400;

    /**
     * A squad on its way: who sent it, whom it attacks (null: the players), where to, where from, its men, and those
     * of them still alive (struck off as they die - a man out of reach in unloaded land still counts).
     */
    public record Raid(Nation by, @Nullable Nation against, BlockPos target, BlockPos from, List<UUID> men, java.util.Set<UUID> alive,
                       long until, boolean relief) {}

    /** An ally's squad on its way to help against a raid, due at this game time. */
    record Relief(Nation ally, Raid raid, long at) {}

    static final List<Relief> RELIEF = new ArrayList<>();
    /** How long an ally takes to send help (and a random part on top). */
    public static final int RELIEF_DELAY = 300, RELIEF_RANDOM = 400;

    static final List<Raid> ACTIVE = new ArrayList<>();
    /** Next battle per base (game time, transient). */
    private static final Map<Nation, Long> NEXT_BATTLE = new EnumMap<>(Nation.class);

    private NationRaids() {}

    public static List<Raid> active() {
        return ACTIVE;
    }

    /** Once a second, from {@link Nations#slow}. */
    public static void tick(ServerLevel level, Nations d, long now) {
        if (Config.NATION_ATTACKS.get()) attacks(level, d, now);
        if (Config.NATION_BATTLES.get()) {
            battles(level, d, now);
            sounds(level, d);
        }
        for (var it = RELIEF.iterator(); it.hasNext(); ) {
            Relief h = it.next();
            if (now < h.at) continue;
            it.remove();
            relieve(level, h.ally, h.raid);
        }
        track(level, now);
    }

    // ------------------------------------------------------------------ attacks on the players

    private static void attacks(ServerLevel level, Nations d, long now) {
        RandomSource rnd = level.random;
        for (Nation n : Nation.values()) {
            if (!d.atWarWithPlayers(n)) {
                d.nextAttack.remove(n);
                continue;
            }
            long next = d.nextAttack.getOrDefault(n, 0L);
            if (next == 0) {
                // a war starts: the first squad comes after a day's grace
                d.nextAttack.put(n, now + Nations.DAY + rnd.nextInt((int) Nations.DAY / 2));
                d.setDirty();
                continue;
            }
            if (now < next || busy(n)) continue;
            // a nation whose base has fallen sends nobody until it is back
            NationBases.Base own = d.base(n);
            if (own != null && NationSiege.defeated(own, now)) continue;
            Raid r = attackPlayers(level, n);
            d.nextAttack.put(n, r == null ? now + 1200
                    : now + Config.NATION_ATTACK_DAYS.get() * Nations.DAY + rnd.nextInt((int) Nations.DAY));
            d.setDirty();
        }
    }

    private static boolean busy(Nation n) {
        for (Raid r : ACTIVE) if (r.by == n && r.against == null) return true;
        return false;
    }

    /**
     * Sends a squad against the players: their base if someone is there, otherwise a player out in the open.
     *
     * @return the squad, or null if there was nobody to attack (it tries again a little later)
     */
    @Nullable
    public static Raid attackPlayers(ServerLevel level, Nation n) {
        BlockPos target = null;
        boolean atBase = false;
        if (FobManager.data(level).founded()) {
            BlockPos core = FobManager.world(level, NationBases.MID_X, 0, NationBases.MID_Z);
            if (survivorNear(level, Vec3.atCenterOf(core), 160) != null) {
                target = core;
                atBase = true;
            }
        }
        if (target == null) {
            List<ServerPlayer> out = new ArrayList<>();
            for (ServerPlayer p : level.players())
                if (fair(p) && outdoors(level, p) && !nearAnyBase(level, p.position(), 160)) out.add(p);
            if (out.isEmpty()) return null;
            target = out.get(level.random.nextInt(out.size())).blockPosition();
        }
        BlockPos home = Nations.centre(level, n);
        Vec3 dir = home == null ? Vec3.directionFromRotation(0, level.random.nextFloat() * 360) : Vec3.atCenterOf(home).subtract(Vec3.atCenterOf(target));
        BlockPos from = approach(level, target, dir, APPROACH);
        if (from == null) return null;
        NationBases.Base base = Nations.get(level).base(n);
        boolean jeep = base != null && base.laid >= 3 && level.random.nextBoolean();
        Raid r = launch(level, n, null, target, from, Config.NATION_ATTACK_SIZE.get(), jeep);
        Component side = Component.translatable("fob.modernarms.dir." + compass(Vec3.atCenterOf(from).subtract(Vec3.atCenterOf(target))));
        Component msg = Component.translatable(atBase ? "message.modernarms.nation.attack_base" : "message.modernarms.nation.attack", n.title(), side);
        for (ServerPlayer p : level.players())
            if (p.position().distanceTo(Vec3.atCenterOf(target)) < 250) RadioCalls.say(p, msg, RadioCalls.Kind.CONTACT);
        if (Config.NATION_ALLY_HELP.get()) {
            Nations d = Nations.get(level);
            long now = level.getGameTime();
            for (Nation a : Nation.values()) {
                NationBases.Base ab = d.base(a);
                if (a != n && d.standing(a) == Nations.Standing.ALLY && !(ab != null && NationSiege.defeated(ab, now)))
                    RELIEF.add(new Relief(a, r, now + RELIEF_DELAY + level.random.nextInt(RELIEF_RANDOM)));
            }
        }
        return r;
    }

    /**
     * An ally's squad comes to help against a raid on the players: it starts from the side of the ally's base and
     * fights the raiders whether or not the two powers are at war (and they fight it).
     */
    @Nullable
    public static Raid relieve(ServerLevel level, Nation ally, Raid raid) {
        if (raid.alive.isEmpty() || !ACTIVE.contains(raid)) return null;
        BlockPos home = Nations.centre(level, ally);
        Vec3 dir = home == null ? Vec3.atCenterOf(raid.target).subtract(Vec3.atCenterOf(raid.from)).scale(-1)
                : Vec3.atCenterOf(home).subtract(Vec3.atCenterOf(raid.target));
        BlockPos from = approach(level, raid.target, dir, 50);
        if (from == null) from = approach(level, raid.target, dir, 16);
        if (from == null) return null;
        Raid help = launch(level, ally, raid.by, raid.target, from, 3, false, true);
        for (UUID id : help.men) if (level.getEntity(id) instanceof NationSoldierEntity s) s.setFoe(raid.by);
        for (UUID id : raid.men) if (level.getEntity(id) instanceof NationSoldierEntity s) s.setFoe(ally);
        Component msg = Component.translatable("message.modernarms.nation.relief", ally.title());
        for (ServerPlayer p : level.players())
            if (p.position().distanceTo(Vec3.atCenterOf(raid.target)) < 250) RadioCalls.say(p, msg, RadioCalls.Kind.GOOD);
        return help;
    }

    /** Out under the sky (a wood counts, a cave or a house does not). */
    private static boolean outdoors(ServerLevel level, ServerPlayer p) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) <= p.getBlockY() + 1;
    }

    private static boolean fair(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.getAbilities().instabuild;
    }

    @Nullable
    private static ServerPlayer survivorNear(ServerLevel level, Vec3 at, double r) {
        for (ServerPlayer p : level.players()) if (fair(p) && p.position().distanceTo(at) < r) return p;
        return null;
    }

    private static boolean nearAnyBase(ServerLevel level, Vec3 at, double r) {
        for (Nation n : Nation.values()) {
            BlockPos c = Nations.centre(level, n);
            if (c != null && Vec3.atCenterOf(c).distanceTo(at) < r) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ battles among the powers

    private static void battles(ServerLevel level, Nations d, long now) {
        RandomSource rnd = level.random;
        for (Nation x : Nation.values()) {
            NationBases.Base b = d.base(x);
            if (b == null || b.laid < 2 || NationSiege.defeated(b, now)) continue;
            Nation enemy = null;
            for (Nation o : Nation.values()) {
                NationBases.Base ob = d.base(o);
                if (o != x && d.atWar(x, o) && !(ob != null && NationSiege.defeated(ob, now)) && (enemy == null || rnd.nextBoolean())) enemy = o;
            }
            if (enemy == null) continue;
            Vec3 c = Vec3.atCenterOf(b.centre());
            if (nearest(level, c, WATCH) == null) continue;
            long next = NEXT_BATTLE.getOrDefault(x, 0L);
            if (next == 0) {
                NEXT_BATTLE.put(x, now + 600 + rnd.nextInt(1200));
                continue;
            }
            if (now < next) continue;
            NEXT_BATTLE.put(x, now + BATTLE_EVERY + rnd.nextInt(BATTLE_RANDOM));
            if (attackBase(level, enemy, b) == null) continue;
        }
    }

    /** One power's squad against another's base (the side facing its own base). */
    @Nullable
    public static Raid attackBase(ServerLevel level, Nation by, NationBases.Base b) {
        BlockPos home = Nations.centre(level, by);
        Vec3 c = Vec3.atCenterOf(b.centre());
        Vec3 dir = home == null ? Vec3.directionFromRotation(0, level.random.nextFloat() * 360) : Vec3.atCenterOf(home).subtract(c);
        BlockPos from = approach(level, b.centre(), dir, 100);
        if (from == null) return null;
        NationBases.Base own = Nations.get(level).base(by);
        Raid r = launch(level, by, b.nation, b.centre(), from, 3 + level.random.nextInt(3), own != null && own.laid >= 3 && level.random.nextFloat() < 0.4f);
        // a big base sends armour along, a bigger one now and then a gunship
        if (own != null && own.laid >= 6) escort(level, r, level.random.nextBoolean() ? Nation.Kind.HEAVY_TANK : Nation.Kind.LIGHT_TANK);
        if (own != null && own.laid >= 7 && level.random.nextFloat() < 0.35f) escort(level, r, Nation.Kind.HEAVY_HELI);
        Component msg = Component.translatable("message.modernarms.nation.battle", by.title(), b.nation.title());
        for (ServerPlayer p : level.players()) if (p.position().distanceTo(c) < WATCH + 60) RadioCalls.say(p, msg, RadioCalls.Kind.INFO);
        return r;
    }

    /** Fighting heard from afar: shots and blasts from the direction of a base under attack. */
    private static void sounds(ServerLevel level, Nations d) {
        RandomSource rnd = level.random;
        for (Raid r : ACTIVE) {
            if (r.against == null || rnd.nextInt(4) != 0) continue;
            Vec3 c = Vec3.atCenterOf(r.target);
            for (ServerPlayer p : level.players()) {
                double dist = p.position().distanceTo(c);
                if (dist < 120 || dist > HEAR) continue;
                Vec3 at = p.getEyePosition().add(c.subtract(p.getEyePosition()).normalize().scale(48));
                var sound = rnd.nextInt(5) == 0 ? ModSounds.DISTANT_HEAVY.get() : ModSounds.DISTANT_RIFLE.get();
                float vol = (float) Mth.clampedMap(dist, 120, HEAR, 3.5, 1.2);
                p.connection.send(new ClientboundSoundPacket(net.minecraft.core.Holder.direct(sound), SoundSource.HOSTILE, at.x, at.y, at.z,
                        vol, 0.85f + rnd.nextFloat() * 0.3f, rnd.nextLong()));
            }
        }
    }

    /** Each day, for every war among the powers: who gained ground. The loser builds a little more slowly. */
    public static void frontReport(ServerLevel level, Nations d) {
        if (!Config.NATION_BATTLES.get()) return;
        RandomSource rnd = level.random;
        for (Nation a : Nation.values())
            for (Nation b : Nation.values()) {
                if (a.ordinal() >= b.ordinal() || !d.atWar(a, b)) continue;
                // the bigger base has the better odds
                NationBases.Base ba = d.base(a), bb = d.base(b);
                int sa = 2 + (ba == null ? 0 : ba.stage), sb = 2 + (bb == null ? 0 : bb.stage);
                boolean aWins = rnd.nextInt(sa + sb) < sa;
                Nation win = aWins ? a : b, lose = aWins ? b : a;
                NationBases.Base lb = d.base(lose);
                if (lb != null && lb.stage < NationBases.LAST) lb.nextStage += Nations.DAY / 2;
                RadioCalls.all(level, Component.translatable("message.modernarms.nation.front", win.title(), lose.title()), RadioCalls.Kind.INFO);
            }
        d.setDirty();
    }

    // ------------------------------------------------------------------ squads

    /**
     * Puts a squad down at "from" and sends it on "target": soldiers (riflemen, a machine gunner, a medic) and maybe a
     * jeep whose crew circles the target.
     */
    public static Raid launch(ServerLevel level, Nation by, @Nullable Nation against, BlockPos target, BlockPos from, int size, boolean jeep) {
        return launch(level, by, against, target, from, size, jeep, false);
    }

    public static Raid launch(ServerLevel level, Nation by, @Nullable Nation against, BlockPos target, BlockPos from, int size, boolean jeep,
                              boolean relief) {
        long until = level.getGameTime() + RAID_TICKS;
        List<UUID> men = new ArrayList<>();
        RandomSource rnd = level.random;
        for (int i = 0; i < size; i++) {
            BlockPos at = ground(level, from.offset(rnd.nextInt(7) - 3, 0, rnd.nextInt(7) - 3));
            NationSoldierEntity s = soldier(level, by, at, target, until);
            if (s == null) continue;
            if (i == 1) s.setRole(MercenaryRole.HEAVY);
            men.add(s.getUUID());
        }
        if (jeep) {
            VehicleType t = by.vehicle(Nation.Kind.JEEP);
            VehicleEntity v = ModEntities.VEHICLES.get(t).get().create(level);
            if (v != null) {
                BlockPos at = ground(level, from.offset(6, 0, 0));
                Vec3 to = Vec3.atCenterOf(target).subtract(Vec3.atCenterOf(at));
                float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
                v.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0f);
                v.turretYaw = v.prevTurretYaw = yaw;
                v.initNew();
                v.setFuel(t.fuelCapacity * 0.6f);
                for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.capacity);
                v.setNation(by);
                level.addFreshEntity(v);
                for (int i = 0; i < 2; i++) {
                    NationSoldierEntity c = soldier(level, by, at, target, until);
                    if (c == null) break;
                    c.setPatrol(Vec3.atBottomCenterOf(target), 24, RAID_TICKS);
                    c.startRiding(v, true);
                    men.add(c.getUUID());
                }
            }
        }
        Raid r = new Raid(by, against, target, from, men, new java.util.HashSet<>(men), until, relief);
        ACTIVE.add(r);
        return r;
    }

    /**
     * A crewed vehicle along with a squad (battles among the powers): it starts beside the squad and circles the target
     * (a helicopter higher up), and its crew withdraws with the squad.
     */
    @Nullable
    public static VehicleEntity escort(ServerLevel level, Raid r, Nation.Kind kind) {
        VehicleType t = r.by.vehicle(kind);
        VehicleEntity v = ModEntities.VEHICLES.get(t).get().create(level);
        if (v == null) return null;
        BlockPos at = ground(level, r.from.offset(-8, 0, 5));
        Vec3 to = Vec3.atCenterOf(r.target).subtract(Vec3.atCenterOf(at));
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        v.moveTo(at.getX() + 0.5, at.getY() + (t.aircraft ? 1 : 0), at.getZ() + 0.5, yaw, 0f);
        v.turretYaw = v.prevTurretYaw = yaw;
        v.initNew();
        v.setFuel(t.fuelCapacity * 0.6f);
        for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.capacity);
        v.setNation(r.by);
        level.addFreshEntity(v);
        int crew = t.gunnerSeat >= 0 ? t.gunnerSeat + 1 : 1;
        for (int i = 0; i < crew; i++) {
            NationSoldierEntity c = soldier(level, r.by, at, r.target, r.until);
            if (c == null) break;
            c.setPatrol(Vec3.atBottomCenterOf(r.target), t.aircraft ? 45 : 30, RAID_TICKS);
            c.startRiding(v, true);
            r.men.add(c.getUUID());
            r.alive.add(c.getUUID());
        }
        return v;
    }

    @Nullable
    private static NationSoldierEntity soldier(ServerLevel level, Nation by, BlockPos at, BlockPos target, long until) {
        NationSoldierEntity s = ModEntities.NATION_SOLDIER.get().create(level);
        if (s == null) return null;
        s.setNation(by);
        s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        s.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        s.setHome(target, 14);
        s.setGrenades(0);
        s.setRaid(until);
        level.addFreshEntity(s);
        return s;
    }

    /** Squads wiped out are reported; those whose time is up are forgotten (their men withdraw by themselves). */
    public static void track(ServerLevel level, long now) {
        ACTIVE.removeIf(r -> {
            if (r.relief) return r.alive.isEmpty() || now > r.until;
            if (r.alive.isEmpty()) {
                Component msg = r.against == null ? Component.translatable("message.modernarms.nation.attack_beaten", r.by.title())
                        : Component.translatable("message.modernarms.nation.battle_beaten", r.by.title(), r.against.title());
                Vec3 c = Vec3.atCenterOf(r.target);
                for (ServerPlayer p : level.players())
                    if (p.position().distanceTo(c) < WATCH) RadioCalls.say(p, msg, r.against == null ? RadioCalls.Kind.GOOD : RadioCalls.Kind.INFO);
                return true;
            }
            return now > r.until;
        });
    }

    /** One of a squad's men has died. */
    public static void died(UUID id) {
        for (Raid r : ACTIVE) r.alive.remove(id);
    }

    // ------------------------------------------------------------------ places

    /**
     * Dry, loaded ground about "dist" from the target in the direction "dir" (or up to 60 degrees to either side of
     * it, and a little nearer), or null.
     */
    @Nullable
    public static BlockPos approach(ServerLevel level, BlockPos target, Vec3 dir, double dist) {
        double a0 = Math.atan2(dir.z, dir.x);
        for (double r : new double[]{dist, dist * 0.8, dist * 0.6})
            for (int k = 0; k < 9; k++) {
                double a = a0 + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.toRadians(15);
                int x = Mth.floor(target.getX() + Math.cos(a) * r), z = Mth.floor(target.getZ() + Math.sin(a) * r);
                BlockPos col = new BlockPos(x, target.getY(), z);
                if (!level.isLoaded(col) || !level.isPositionEntityTicking(col)) continue;
                BlockPos g = ground(level, col);
                if (!level.getFluidState(g).isEmpty() || !level.getFluidState(g.below()).isEmpty()) continue;
                if (Math.abs(g.getY() - target.getY()) > 20) continue;
                return g;
            }
        return null;
    }

    private static BlockPos ground(ServerLevel level, BlockPos p) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        return new BlockPos(p.getX(), y, p.getZ());
    }

    @Nullable
    private static ServerPlayer nearest(ServerLevel level, Vec3 at, double r) {
        ServerPlayer best = null;
        double bd = r;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double dd = p.position().distanceTo(at);
            if (dd < bd) {
                bd = dd;
                best = p;
            }
        }
        return best;
    }

    static String compass(Vec3 d) {
        if (Math.abs(d.x) > Math.abs(d.z)) return d.x > 0 ? "east" : "west";
        return d.z > 0 ? "south" : "north";
    }
}
