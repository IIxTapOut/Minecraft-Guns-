package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Attacks on the base: every few days, while a player is at the base, mercenaries come at it from the front - a squad
 * on foot that makes for the main gate and, the bigger the base has grown, vehicles that drive up in front of the gate
 * and fight there (a jeep, then an armoured car, then a tank). A boss bar counts them; the guards on the towers and in
 * the booth fight from their posts, and the gate guard shuts the gate.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobAttacks {
    /** Ticks between two looks; how far from the middle of the camp a player counts as at the base. */
    public static final int CHECK = 600;
    public static final double AT_BASE = 160;
    /**
     * Where they come from: this far from the middle of the camp, within this angle either side of the front - well
     * outside the wire, yet close enough that they move (entities far from every player are not ticked).
     */
    public static final int FROM_MIN = 78, FROM_MAX = 90;
    public static final double SPREAD = Math.toRadians(40);
    /**
     * The camp in plan coordinates: its middle, the assault position in the open before the gate the squad makes for
     * (from there it fights what it sees: the guards, the gate, whoever comes out), where the vehicles circle.
     */
    static final int[] MIDDLE = {95, 42}, OBJECTIVE = {95, -14}, FRONT = {95, -26};
    public static final double FRONT_RING = 22;

    private FobAttacks() {}

    /** What an attack brings: men on foot, and the vehicles (each with its crew). */
    public record Strength(int infantry, List<VehicleType> vehicles) {}

    /**
     * How strong attacks are, set in the settings or at the situation table: a factor on the men, how much sooner
     * (or later) the vehicles come as the base grows, and the most men on foot.
     */
    public enum Intensity {
        LIGHT(0.6, -3, 8), NORMAL(1.0, 0, 12), HEAVY(1.5, 2, 18), EXTREME(2.0, 4, 24);

        public final double men;
        public final int sooner, most;

        Intensity(double men, int sooner, int most) {
            this.men = men;
            this.sooner = sooner;
            this.most = most;
        }

        public Intensity next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** Bigger with every building of the base and with the difficulty, at the strength set in the settings. */
    public static Strength strength(int stages, Difficulty difficulty) {
        return strength(stages, difficulty, Config.BASE_ATTACK_STRENGTH.get());
    }

    public static Strength strength(int stages, Difficulty difficulty, Intensity in) {
        int d = difficulty.getId();   // 1 easy .. 3 hard
        int inf = Math.max(2, Math.min(in.most, (int) Math.round((2 + d + stages / 2) * in.men)));
        int s = stages + in.sooner;
        boolean hard = in.ordinal() >= Intensity.HEAVY.ordinal();
        List<VehicleType> v = new ArrayList<>();
        if (s >= 4) v.add(VehicleType.JEEP);
        if (s >= 8 && (d >= 2 || hard)) v.add(VehicleType.MRAP);
        if (s >= 11) v.add(d >= 3 || in == Intensity.EXTREME ? VehicleType.TANK : VehicleType.IFV);
        if (hard && s >= 14) v.add(VehicleType.JEEP);
        if (in == Intensity.EXTREME && s >= 15) v.add(VehicleType.MRAP);
        return new Strength(inf, v);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % CHECK != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded || d.job != null || !Config.BASE_ATTACKS.get() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        long now = level.getGameTime();
        if (d.nextAttack == 0) {
            // a new base (or one from before attacks existed) gets a day's grace
            d.nextAttack = now + 24000;
            d.setDirty();
            return;
        }
        if (now < d.nextAttack) return;
        Vec3 mid = Vec3.atBottomCenterOf(FobManager.world(level, MIDDLE[0], 0, MIDDLE[1]));
        boolean someone = false;
        for (ServerPlayer p : level.players())
            if (!p.isCreative() && !p.isSpectator() && p.position().distanceTo(mid) < AT_BASE) someone = true;
        if (!someone) return;
        if (MercenaryRaids.active().stream().anyMatch(r -> r.onBase && !r.finished)) return;
        attack(level);
        double days = Config.BASE_ATTACK_DAYS.get() * (0.6 + level.random.nextDouble() * 0.8);
        d.nextAttack = now + (long) (days * 24000);
        d.setDirty();
    }

    /** The four sides an attack can come from, in plan terms: outward along x / z. */
    public enum Side {
        NORTH(0, -1), SOUTH(0, 1), WEST(-1, 0), EAST(1, 0);

        public final int dx, dz;

        Side(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }
    }

    /** How far out the assault position lies from the wire, the vehicles' ring, the mortar and the snipers. */
    public static final int ASSAULT = 14, RING_OUT = 12, MORTAR_OUT = 52, SNIPER_OUT = 58;
    /** Ticks between two mortar bombs; most bombs per attack; ticks between two illumination flares at night. */
    public static final int MORTAR_EVERY = 200, MORTAR_ROUNDS = 16, FLARE_EVERY = 700;

    /** What is going on in an attack besides the squads: the mortar, the flares. */
    static final class Extras {
        final MercenaryRaids.Raid raid;
        final List<java.util.UUID> mortarTeam = new ArrayList<>();
        java.util.UUID mortar;
        Vec3 mortarAt, flareFrom;
        int rounds;
        long nextBomb, nextFlare;

        Extras(MercenaryRaids.Raid raid) {
            this.raid = raid;
        }
    }

    private static final List<Extras> EXTRAS = new ArrayList<>();
    /** For the scenes and tests: every extra (pincer, mortar, snipers, helicopter) in each attack. */
    public static boolean allExtras;

    /** The levelled ground of the base in plan coordinates: {x0, z0, x1, z1}. */
    static int[] box(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        int[] b = null;
        for (String zone : FobManager.data(level).levelled) {
            int[] z = plan.zones.get(zone);
            if (z == null) continue;
            if (b == null) b = new int[]{z[0], z[1], z[2], z[3]};
            else b = new int[]{Math.min(b[0], z[0]), Math.min(b[1], z[1]), Math.max(b[2], z[2]), Math.max(b[3], z[3])};
        }
        return b != null ? b : plan.zones.getOrDefault("core", new int[]{25, 0, 165, 84});
    }

    /** The assault position before a side (plan x, z): before the main gate, the back gate, or the middle of the flank. */
    static int[] assault(ServerLevel level, Side side) {
        int[] b = box(level);
        FobPlan plan = FobPlan.get(level.getServer());
        return switch (side) {
            case NORTH -> new int[]{OBJECTIVE[0], b[1] + OBJECTIVE[1]};
            case SOUTH -> new int[]{plan.backGate != null ? plan.backGate[0] : MIDDLE[0], b[3] + ASSAULT};
            case WEST -> new int[]{b[0] - ASSAULT, MIDDLE[1]};
            case EAST -> new int[]{b[2] + ASSAULT, MIDDLE[1]};
        };
    }

    /** A spot on the ground out from a side: {@code out} blocks beyond the assault position, up to {@code lateral} to the side. */
    static BlockPos outFrom(ServerLevel level, Side side, int out, int lateral) {
        int[] a = assault(level, side);
        for (int i = 0; i < 12; i++) {
            int l = lateral == 0 ? 0 : level.random.nextInt(lateral * 2 + 1) - lateral;
            int px = a[0] + side.dx * out + (side.dz != 0 ? l : 0), pz = a[1] + side.dz * out + (side.dx != 0 ? l : 0);
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FobManager.world(level, px, 0, pz));
            if (level.getFluidState(p).isEmpty() && level.getFluidState(p.below()).isEmpty()) return p;
        }
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                FobManager.world(level, a[0] + side.dx * out, 0, a[1] + side.dz * out));
    }

    /** Mostly from the front; now and then from the back or a flank. */
    static Side pickSide(ServerLevel level) {
        int r = level.random.nextInt(10);
        return r < 4 ? Side.NORTH : r < 6 ? Side.SOUTH : r < 8 ? Side.WEST : Side.EAST;
    }

    /** An attack now, sized to the base. Public for the tests and the scenes. */
    public static MercenaryRaids.Raid attack(ServerLevel level) {
        return attack(level, pickSide(level), null);
    }

    /**
     * An attack from a side; {@code pincer} a second side for part of the men (null: chosen by the strength - from
     * heavy on, now and then).
     */
    public static MercenaryRaids.Raid attack(ServerLevel level, Side side, Side pincer) {
        Intensity in = Config.BASE_ATTACK_STRENGTH.get();
        int stages = FobManager.stages(level).size();
        Strength s = strength(stages, level.getDifficulty(), in);
        var rnd = level.random;
        boolean hard = in.ordinal() >= Intensity.HEAVY.ordinal();
        if (pincer == null && (allExtras || hard && s.infantry() >= 8 && rnd.nextInt(2) == 0)) {
            List<Side> others = new ArrayList<>(List.of(Side.values()));
            others.remove(side);
            pincer = others.get(rnd.nextInt(others.size()));
        }
        if (pincer == side) pincer = null;
        BlockPos from = outFrom(level, side, FROM_MIN - 20 + rnd.nextInt(FROM_MAX - FROM_MIN + 1), 24);
        int[] a = assault(level, side);
        BlockPos objective = FobManager.world(level, a[0], 0, a[1]);
        Vec3 front = Vec3.atBottomCenterOf(FobManager.world(level, a[0] + side.dx * RING_OUT, 0, a[1] + side.dz * RING_OUT));
        int second = pincer == null ? 0 : s.infantry() * 2 / 5;
        List<VehicleType> vehicles = new ArrayList<>(s.vehicles());
        if (allExtras || in == Intensity.EXTREME && stages >= 10) vehicles.add(VehicleType.HELICOPTER);
        List<MercenaryEntity> all = new ArrayList<>(spawn(level, from, objective, front, new Strength(s.infantry() - second, vehicles)));
        Component pincerDir = null;
        if (pincer != null) {
            BlockPos from2 = outFrom(level, pincer, FROM_MIN - 20 + rnd.nextInt(FROM_MAX - FROM_MIN + 1), 24);
            int[] a2 = assault(level, pincer);
            all.addAll(MercenaryRaids.squad(level, from2, MercenaryRaids.roles(second), FobManager.world(level, a2[0], 0, a2[1])));
            pincerDir = Component.translatable("fob.modernarms.dir." + compass(level, pincer));
        }
        // the mortar: from the fourth building on, sometimes (more often the harder the attacks)
        Extras x = new Extras(null);
        boolean mortar = allExtras || stages >= 5 && in != Intensity.LIGHT && rnd.nextInt(4) < (hard ? 3 : 2);
        if (mortar) {
            BlockPos at = outFrom(level, side, MORTAR_OUT, 16);
            VehicleEntity m = ModEntities.VEHICLES.get(VehicleType.MORTAR).get().create(level);
            if (m != null) {
                m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
                m.initNew();
                m.setFaction(VehicleEntity.MERCENARY);
                level.addFreshEntity(m);
                x.mortar = m.getUUID();
                x.mortarAt = m.position();
                for (MercenaryEntity t : MercenaryRaids.squad(level, at, List.of(MercenaryRole.RIFLEMAN, MercenaryRole.RIFLEMAN), at)) {
                    t.setRaidCenter(null);
                    t.setPatrol(x.mortarAt, 3);
                    x.mortarTeam.add(t.getUUID());
                    all.add(t);
                }
            }
        }
        // snipers on the ground further out: from heavy attacks on, or once the base is big
        int snipers = in == Intensity.EXTREME || allExtras ? 2 : hard || stages >= 9 ? 1 : 0;
        for (int i = 0; i < snipers; i++) {
            BlockPos at = high(level, side);
            for (MercenaryEntity t : MercenaryRaids.squad(level, at, List.of(MercenaryRole.SNIPER), at)) {
                t.setRaidCenter(null);
                t.setPatrol(Vec3.atBottomCenterOf(at), 2);
                all.add(t);
            }
        }
        MercenaryRaids.Raid r = new MercenaryRaids.Raid(level, objective, all, true);
        MercenaryRaids.track(r);
        Extras e = new Extras(r);
        e.mortar = x.mortar;
        e.mortarAt = x.mortarAt;
        e.mortarTeam.addAll(x.mortarTeam);
        e.flareFrom = Vec3.atBottomCenterOf(from);
        long now = level.getGameTime();
        e.nextBomb = now + 400;
        e.nextFlare = now + 100;
        EXTRAS.add(e);
        FobAlarm.start(level, true, r);
        ModernArms.LOGGER.info("Attack on the base from {} (pincer {}): {} on foot, vehicles {}, mortar {}, snipers {}", side, pincer,
                s.infantry(), vehicles, e.mortar != null, snipers);
        Vec3 mid = Vec3.atBottomCenterOf(FobManager.world(level, MIDDLE[0], 0, MIDDLE[1]));
        Component dir = Component.translatable("fob.modernarms.dir." + compass(level, side));
        for (ServerPlayer p : level.players()) {
            if (p.position().distanceTo(mid) > r.reach()) continue;
            r.bar.addPlayer(p);
            p.displayClientMessage(Component.translatable("event.modernarms.base_attack.start", dir, s.infantry() + snipers
                    + e.mortarTeam.size(), vehicles.size()).withStyle(ChatFormatting.RED), false);
            if (pincerDir != null) p.displayClientMessage(Component.translatable("event.modernarms.base_attack.pincer", pincerDir)
                    .withStyle(ChatFormatting.RED), false);
            if (e.mortar != null) p.displayClientMessage(Component.translatable("event.modernarms.base_attack.mortar", dir)
                    .withStyle(ChatFormatting.GOLD), false);
            if (snipers > 0) p.displayClientMessage(Component.translatable("event.modernarms.base_attack.snipers", dir)
                    .withStyle(ChatFormatting.GOLD), false);
            if (vehicles.contains(VehicleType.HELICOPTER)) p.displayClientMessage(
                    Component.translatable("event.modernarms.base_attack.heli").withStyle(ChatFormatting.DARK_RED), false);
            Vec3 toward = Vec3.atCenterOf(from).subtract(p.position()).normalize().scale(16);
            level.playSound(null, p.getX() + toward.x, p.getY(), p.getZ() + toward.z, ModSounds.DISTANT_RIFLE.get(), SoundSource.HOSTILE, 3f, 1f);
        }
        return r;
    }

    /** The highest of a few spots out from a side: where a sniper lies. */
    private static BlockPos high(ServerLevel level, Side side) {
        BlockPos best = null;
        for (int i = 0; i < 8; i++) {
            BlockPos p = outFrom(level, side, SNIPER_OUT - 10 + level.random.nextInt(20), 40);
            if (best == null || p.getY() > best.getY()) best = p;
        }
        return best;
    }

    /** Spawns an attack at {@code from} (the squad and the vehicles), not tracked as a raid yet. */
    private static List<MercenaryEntity> spawn(ServerLevel level, BlockPos from, BlockPos objective, Vec3 front, Strength s) {
        return crew(level, from, objective, front, s);
    }

    // ------------------------------------------------------------------ during an attack: mortar and flares

    @SubscribeEvent
    public static void extras(ServerTickEvent.Post e) {
        if (EXTRAS.isEmpty() || e.getServer().getTickCount() % 20 != 0) return;
        ServerLevel level = e.getServer().overworld();
        long now = level.getGameTime();
        EXTRAS.removeIf(x -> x.raid == null || x.raid.finished);
        for (Extras x : EXTRAS) {
            if (x.mortar != null && x.rounds < MORTAR_ROUNDS && now >= x.nextBomb) {
                MercenaryEntity crew = alive(level, x.mortarTeam, x.mortarAt, 8);
                if (level.getEntity(x.mortar) instanceof VehicleEntity m && m.isAlive() && crew != null) {
                    bomb(level, crew, m.position().add(0, 1.2, 0), de.modernarms.vehicle.ShellEntity.Kind.MORTAR_81, target(level, m.position()), 5);
                    x.rounds++;
                    x.nextBomb = now + MORTAR_EVERY + level.random.nextInt(80);
                } else x.nextBomb = now + 100;
            }
            if (night(level) && now >= x.nextFlare) {
                MercenaryEntity by = alive(level, x.raid.members, null, 0);
                if (by != null) {
                    Vec3 from = x.mortarAt != null && x.mortar != null && level.getEntity(x.mortar) instanceof VehicleEntity m && m.isAlive()
                            ? x.mortarAt.add(0, 1.2, 0) : by.position().add(0, 1.6, 0);
                    Vec3 over = Vec3.atBottomCenterOf(FobManager.world(level, MIDDLE[0] + level.random.nextInt(61) - 30, 0,
                            MIDDLE[1] + level.random.nextInt(41) - 20));
                    if (over.distanceTo(from) > 105) over = from.add(over.subtract(from).normalize().scale(100));
                    bomb(level, by, from, de.modernarms.vehicle.ShellEntity.Kind.MORTAR_FLARE, over.add(0, -8, 0), 3);
                }
                x.nextFlare = now + FLARE_EVERY + level.random.nextInt(200);
            }
        }
    }

    private static boolean night(ServerLevel level) {
        long t = level.getDayTime() % 24000;
        return t > 12800 && t < 23200;
    }

    /** A member of the list still alive (near {@code at}, if given). */
    private static MercenaryEntity alive(ServerLevel level, List<java.util.UUID> ids, Vec3 at, double r) {
        for (java.util.UUID id : ids)
            if (level.getEntity(id) instanceof MercenaryEntity m && m.isAlive() && (at == null || m.position().distanceTo(at) < r)) return m;
        return null;
    }

    /** A random spot inside the base within reach of the mortar. */
    private static Vec3 target(ServerLevel level, Vec3 from) {
        int[] b = box(level);
        Vec3 best = null;
        for (int i = 0; i < 24; i++) {
            int px = b[0] + level.random.nextInt(b[2] - b[0] + 1), pz = b[1] + level.random.nextInt(b[3] - b[1] + 1);
            Vec3 at = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FobManager.world(level, px, 0, pz)));
            double d = at.distanceTo(from);
            if (d > 25 && d < 105) return at;
            if (best == null || Math.abs(d - 70) < Math.abs(best.distanceTo(from) - 70)) best = at;
        }
        return best;
    }

    /** Lobs a mortar round from {@code from} to land near {@code at} (scattered by up to {@code scatter} blocks). */
    static void bomb(ServerLevel level, MercenaryEntity by, Vec3 from, de.modernarms.vehicle.ShellEntity.Kind kind, Vec3 at, double scatter) {
        Vec3 aim = at.add((level.random.nextDouble() * 2 - 1) * scatter, 0, (level.random.nextDouble() * 2 - 1) * scatter);
        double dx = aim.x - from.x, dz = aim.z - from.z, dist = Math.sqrt(dx * dx + dz * dz);
        double el = de.modernarms.vehicle.Artillery.MORTAR.solve(dist, aim.y - from.y);
        if (Double.isNaN(el)) return;
        double r = Math.toRadians(el), sp = de.modernarms.vehicle.Artillery.MORTAR_SPEED;
        Vec3 vel = new Vec3(dx / dist * sp * Math.cos(r), sp * Math.sin(r), dz / dist * sp * Math.cos(r));
        level.addFreshEntity(new de.modernarms.vehicle.ShellEntity(level, by, kind, from, vel));
        level.playSound(null, from.x, from.y, from.z, ModSounds.MORTAR_FIRE.get(), SoundSource.HOSTILE, 4f, 1f);
    }

    /** For tests: forgets the attacks under way. */
    public static void reset() {
        EXTRAS.clear();
    }

    /** N, E, S or W for a side of the base, as it lies in the world. */
    static String compass(ServerLevel level, Side side) {
        BlockPos a = FobManager.world(level, MIDDLE[0], 0, MIDDLE[1]);
        BlockPos b = FobManager.world(level, MIDDLE[0] + side.dx * 10, 0, MIDDLE[1] + side.dz * 10);
        return compass(Vec3.atCenterOf(b).subtract(Vec3.atCenterOf(a)));
    }

    /**
     * Spawns the attack at {@code from}: the squad makes for {@code objective}, the vehicles (crewed) circle
     * {@code front} and fight what they see. Tracked as a raid with a boss bar.
     */
    public static MercenaryRaids.Raid launch(ServerLevel level, BlockPos from, BlockPos objective, Vec3 front, Strength s) {
        MercenaryRaids.Raid r = new MercenaryRaids.Raid(level, objective, crew(level, from, objective, front, s), true);
        MercenaryRaids.track(r);
        return r;
    }

    private static List<MercenaryEntity> crew(ServerLevel level, BlockPos from, BlockPos objective, Vec3 front, Strength s) {
        List<MercenaryEntity> all = new ArrayList<>(MercenaryRaids.squad(level, from, MercenaryRaids.roles(s.infantry()), objective));
        Vec3 f = Vec3.atBottomCenterOf(from);
        Vec3 ahead = front.subtract(f).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        float yaw = (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
        int k = 0;
        for (VehicleType t : s.vehicles()) {
            Vec3 at = f.add(side.scale((k % 2 == 0 ? 1 : -1) * (8 + 6 * (k / 2)))).add(ahead.scale(-4));
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
            VehicleEntity v = ModEntities.VEHICLES.get(t).get().create(level);
            if (v == null) continue;
            v.moveTo(at.x, y, at.z, yaw, 0f);
            v.turretYaw = v.prevTurretYaw = yaw;
            v.initNew();
            v.setFuel(t.fuelCapacity * 0.5f);
            for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.mainGun() ? Math.min(w.capacity, 12) : w.capacity);
            v.setFaction(VehicleEntity.MERCENARY);
            level.addFreshEntity(v);
            List<MercenaryRole> crew = t.aircraft ? List.of(MercenaryRole.RIFLEMAN, MercenaryRole.HEAVY)
                    : t == VehicleType.JEEP ? List.of(MercenaryRole.RIFLEMAN, MercenaryRole.HEAVY)
                    : List.of(MercenaryRole.RIFLEMAN, MercenaryRole.HEAVY, MercenaryRole.RIFLEMAN);
            for (MercenaryEntity m : MercenaryRaids.squad(level, BlockPos.containing(v.position()), crew, objective)) {
                m.setRaidCenter(null);
                m.setPatrol(front, FRONT_RING);
                m.moveTo(v.getX(), v.getY(), v.getZ());
                m.startRiding(v, true);
                all.add(m);
            }
            k++;
        }
        return all;
    }

    /** N, E, S or W for a direction in the world. */
    static String compass(Vec3 d) {
        if (Math.abs(d.x) > Math.abs(d.z)) return d.x > 0 ? "east" : "west";
        return d.z > 0 ? "south" : "north";
    }
}
