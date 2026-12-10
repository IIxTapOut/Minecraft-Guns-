package de.modernarms.nation;

import de.modernarms.Config;
import de.modernarms.entity.NationSoldierEntity;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.FobPiece;
import de.modernarms.fob.RadioCalls;
import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The bases of the nations. Each stands {@link Config#NATION_DISTANCE} blocks from the world spawn, a third of the
 * way round from the next, on the flattest dry ground near that point, its gate towards the spawn. It is the
 * player's own base plan (the core and the vehicle park, without airfield and east wing) in the nation's colours, and
 * it grows the same way: a new stage every few days, eight in all - from a fenced camp with its headquarters to a
 * fortress with barracks, motor pools, helipads, depot, walls, air defence.
 * <p>
 * The growing runs on the clock wherever the players are; the blocks are only laid when someone comes near (the
 * ground levelled and the stages put up within a minute or two, catching up all that was built in the meantime), so
 * far-off bases cost nothing. A garrison that grows with the base keeps it.
 */
public final class NationBases {
    /** The plan's core and vehicle park: x 0..165, z 0..86; the levelled ground runs out over BLEND blocks. */
    public static final int W = 166, D = 87, BLEND = 18;
    /** Middle of the plan (where the base "is"). */
    public static final int MID_X = 95, MID_Z = 44;
    /** A player this near makes the blocks appear; this near, the base is found (on the map). */
    public static final double REALISE = 320, DISCOVER = 220, GARRISON_RANGE = 200;
    private static final int COLUMNS_PER_TICK = 64, BLOCKS_PER_TICK = 900;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** What each stage puts up (pieces of the player's base plan). */
    public static final List<List<String>> STAGES = List.of(
            List.of("core_ground", "core_perimeter", "core_ecp", "hq_1"),
            List.of("barracks_1"),
            List.of("motor_pool_1", "defense_mg_1"),
            List.of("helipads_1", "medical_1"),
            List.of("depot_1", "ammo_1", "power_1"),
            List.of("retrofit_1", "defense_at_1"),
            List.of("barracks_2", "motor_pool_2"),
            List.of("vehicle_park_1", "retrofit_2", "retrofit_3", "retrofit_3_ammo", "retrofit_3_depot", "retrofit_3_power",
                    "retrofit_3_park", "defense_sam_1", "defense_cram_1", "defense_flank_1"));
    public static final int LAST = STAGES.size() - 1;
    /** The stage a base has on the first day. */
    public static final int START = 1;

    private NationBases() {}

    public enum State { WAITING, LEVELLING, BUILDING, READY }

    public static final class Base {
        public final Nation nation;
        public final BlockPos origin;
        public final Rotation rot;
        public final int baseY;
        /** Stage reached (by the clock); stages laid in blocks (0: nothing yet). */
        public int stage, laid;
        public long nextStage;
        public State state = State.WAITING;
        /** Columns levelled / blocks of the current piece laid; which piece of the stage being laid. */
        public int cursor, piece;
        public boolean discovered;
        /** Fallen to the players until this game time (0: standing); how far its command post is taken (0-1). */
        public long defeatedUntil;
        public float capture;
        /** When it was last scouted (-1: never) and what was seen then (see {@link NationRecon}). */
        public long scoutedAt = -1;
        public int[] intel;
        long nextSpawn;
        /** The vehicles of the base, by slot (see {@link #SLOTS}). */
        final java.util.Map<String, Fielded> fielded = new java.util.HashMap<>();

        Base(Nation nation, BlockPos origin, Rotation rot, int baseY) {
            this.nation = nation;
            this.origin = origin;
            this.rot = rot;
            this.baseY = baseY;
        }

        public BlockPos world(int px, int py, int pz) {
            return new BlockPos(FobManager.wx(origin, rot, px, pz), baseY + 1 + py, FobManager.wz(origin, rot, px, pz));
        }

        public BlockPos centre() {
            return world(MID_X, 0, MID_Z);
        }

        /** The base from its levelled ground up, as a box. */
        public AABB box() {
            BlockPos a = world(0, -1, 0), b = world(W - 1, 24, D - 1);
            return new AABB(Vec3.atLowerCornerOf(a), Vec3.atLowerCornerOf(b)).inflate(1);
        }

        /** Soldiers it keeps at this size. */
        public int garrisonTarget() {
            return laid == 0 ? 0 : 4 + 2 * (laid - 1);
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("origin", origin.asLong());
            t.putString("rot", rot.name());
            t.putInt("baseY", baseY);
            t.putInt("stage", stage);
            t.putInt("laid", laid);
            t.putLong("nextStage", nextStage);
            t.putString("state", state.name());
            t.putInt("cursor", cursor);
            t.putInt("piece", piece);
            t.putBoolean("discovered", discovered);
            t.putLong("defeatedUntil", defeatedUntil);
            t.putFloat("capture", capture);
            t.putLong("scoutedAt", scoutedAt);
            if (intel != null) t.putIntArray("intel", intel);
            CompoundTag v = new CompoundTag();
            fielded.forEach((k, f) -> v.put(k, f.save()));
            t.put("vehicles", v);
            return t;
        }

        static Base load(Nation n, CompoundTag t) {
            Base b = new Base(n, BlockPos.of(t.getLong("origin")), Rotation.valueOf(t.getString("rot")), t.getInt("baseY"));
            b.stage = t.getInt("stage");
            b.laid = t.getInt("laid");
            b.nextStage = t.getLong("nextStage");
            b.state = State.valueOf(t.getString("state"));
            b.cursor = t.getInt("cursor");
            b.piece = t.getInt("piece");
            b.discovered = t.getBoolean("discovered");
            b.defeatedUntil = t.getLong("defeatedUntil");
            b.capture = t.getFloat("capture");
            b.scoutedAt = t.contains("scoutedAt") ? t.getLong("scoutedAt") : -1;
            if (t.contains("intel")) b.intel = t.getIntArray("intel");
            CompoundTag v = t.getCompound("vehicles");
            for (String k : v.getAllKeys()) b.fielded.put(k, Fielded.load(v.getCompound(k)));
            return b;
        }
    }

    // ------------------------------------------------------------------ the clock

    static void tick(ServerLevel level, Nations d, long now) {
        if (d.bases.size() < Nation.values().length) {
            for (Nation n : Nation.values()) if (!d.bases.containsKey(n)) d.bases.put(n, chooseSite(level, n, now));
            d.setDirty();
        }
        for (Base b : d.bases.values()) {
            if (now % 20 == 11) NationSiege.tick(level, b, now);
            if (b.stage < LAST && now >= b.nextStage && !NationSiege.defeated(b, now)) {
                b.stage++;
                b.nextStage = now + Config.NATION_GROWTH_DAYS.get() * Nations.DAY;
                if (b.state == State.READY) b.state = State.BUILDING;
                if (b.discovered)
                    RadioCalls.all(level, Component.translatable("message.modernarms.nation.grows", b.nation.title()), RadioCalls.Kind.INFO);
                d.setDirty();
            }
            ServerPlayer near = nearest(level, b.centre(), REALISE);
            if (near == null) continue;
            if (!b.discovered && near.position().distanceTo(Vec3.atCenterOf(b.centre())) < DISCOVER) {
                b.discovered = true;
                RadioCalls.say(near, Component.translatable("message.modernarms.nation.found", b.nation.title()), RadioCalls.Kind.INFO);
                d.setDirty();
            }
            work(level, b, false);
            if (now % 20 == 3) garrison(level, b, now);
            d.setDirty();
        }
    }

    static ServerPlayer nearest(ServerLevel level, BlockPos at, double r) {
        ServerPlayer best = null;
        double bd = r * r;
        for (ServerPlayer p : level.players()) {
            double dd = p.distanceToSqr(Vec3.atCenterOf(at));
            if (dd < bd && !p.isSpectator()) {
                best = p;
                bd = dd;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ where

    /** The flattest dry ground near this nation's point, from the generator's own heights (no chunk is made for it). */
    public static Base chooseSite(ServerLevel level, Nation n, long now) {
        BlockPos spawn = level.getSharedSpawnPos();
        double a0 = (level.getSeed() & 0xFFFF) / 65536.0 * Math.PI * 2;
        double a = a0 + n.ordinal() * Math.PI * 2 / 3;
        int dist = Config.NATION_DISTANCE.get();
        int tx = spawn.getX() + (int) (Math.cos(a) * dist), tz = spawn.getZ() + (int) (Math.sin(a) * dist);
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        int sea = level.getSeaLevel();
        int bestX = tx, bestZ = tz, bestSpread = Integer.MAX_VALUE, bestY = sea;
        for (int r = 0; r <= 8 && bestSpread > 6; r++)
            for (int k = 0; k < Math.max(1, r * 8); k++) {
                double b = k * Math.PI * 2 / Math.max(1, r * 8);
                int cx = tx + (int) (Math.cos(b) * r * 72), cz = tz + (int) (Math.sin(b) * r * 72);
                int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                boolean wet = false;
                List<Integer> hs = new ArrayList<>();
                for (int i = 0; i <= 4 && !wet; i++)
                    for (int j = 0; j <= 4; j++) {
                        int x = cx - (W / 2 + BLEND) + i * (W + 2 * BLEND) / 4, z = cz - (D / 2 + BLEND) + j * (D + 2 * BLEND) / 4;
                        int top = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, rs);
                        int floor = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
                        if (top <= sea || floor < top - 1) {
                            wet = true;
                            break;
                        }
                        lo = Math.min(lo, top);
                        hi = Math.max(hi, top);
                        hs.add(top);
                    }
                if (wet || hs.isEmpty()) continue;
                if (hi - lo < bestSpread) {
                    bestSpread = hi - lo;
                    bestX = cx;
                    bestZ = cz;
                    hs.sort(Integer::compare);
                    bestY = hs.get(hs.size() / 2) - 1;
                }
            }
        if (bestSpread == Integer.MAX_VALUE) bestY = Math.max(sea, gen.getBaseHeight(tx, tz, Heightmap.Types.WORLD_SURFACE_WG, level, rs) - 1);
        // the gate (plan z = 0) towards the spawn
        Direction facing = Direction.getNearest(bestX - spawn.getX(), 0, bestZ - spawn.getZ());
        Rotation rot = FobManager.rotationFor(facing);
        Base base = place(n, new BlockPos(bestX, bestY, bestZ), rot, bestY);
        base.stage = START;
        base.nextStage = now + Config.NATION_GROWTH_DAYS.get() * Nations.DAY;
        return base;
    }

    /** A base whose middle is at this point. */
    public static Base place(Nation n, BlockPos centre, Rotation rot, int baseY) {
        int ox = centre.getX() - FobManager.wx(BlockPos.ZERO, rot, MID_X, MID_Z);
        int oz = centre.getZ() - FobManager.wz(BlockPos.ZERO, rot, MID_X, MID_Z);
        return new Base(n, new BlockPos(ox, baseY, oz), rot, baseY);
    }

    // ------------------------------------------------------------------ building

    /** Levels and builds a share (or, now = true, everything up to its stage). */
    public static void work(ServerLevel level, Base b, boolean all) {
        do {
            switch (b.state) {
                case WAITING -> {
                    if (b.laid > b.stage) return;
                    b.state = State.LEVELLING;
                    b.cursor = 0;
                }
                case LEVELLING -> level(level, b, all ? Integer.MAX_VALUE : COLUMNS_PER_TICK);
                case BUILDING -> build(level, b, all ? Integer.MAX_VALUE : BLOCKS_PER_TICK);
                case READY -> {
                    if (b.laid <= b.stage) b.state = State.BUILDING;
                    else return;
                }
            }
        } while (all && !(b.state == State.READY && b.laid > b.stage));
    }

    /** The world columns of the site and its margin, chunk by chunk (one chunk loaded at a time). */
    private static int[] bounds(Base b) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] c : new int[][]{{-BLEND, -BLEND}, {W + BLEND - 1, -BLEND}, {-BLEND, D + BLEND - 1}, {W + BLEND - 1, D + BLEND - 1}}) {
            int x = FobManager.wx(b.origin, b.rot, c[0], c[1]), z = FobManager.wz(b.origin, b.rot, c[0], c[1]);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        return new int[]{minX >> 4, minZ >> 4, (maxX >> 4) - (minX >> 4) + 1, (maxZ >> 4) - (minZ >> 4) + 1};
    }

    /** World column to plan (the inverse of FobManager.wx/wz). */
    static int[] toPlan(Base b, int x, int z) {
        int dx = x - b.origin.getX(), dz = z - b.origin.getZ();
        return switch (b.rot) {
            case NONE -> new int[]{dx, dz};
            case CLOCKWISE_90 -> new int[]{dz, -dx};
            case CLOCKWISE_180 -> new int[]{-dx, -dz};
            case COUNTERCLOCKWISE_90 -> new int[]{-dz, dx};
        };
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void level(ServerLevel level, Base b, int budget) {
        int[] bd = bounds(b);
        int total = bd[2] * bd[3] * 256;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int done = 0;
        while (done < budget && b.cursor < total) {
            int k = b.cursor / 256, local = b.cursor % 256;
            int x = ((bd[0] + k % bd[2]) << 4) + (local & 15), z = ((bd[1] + k / bd[2]) << 4) + (local >> 4);
            b.cursor++;
            int[] p = toPlan(b, x, z);
            int dx = Math.max(Math.max(-p[0], 0), p[0] - (W - 1)), dz = Math.max(Math.max(-p[1], 0), p[1] - (D - 1));
            int dist = Math.max(dx, dz);
            if (dist > BLEND) continue;
            done++;
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            int surfaceTop = y;
            while (y > level.getMinBuildHeight() && FobManager.notGround(level.getBlockState(m.set(x, y, z)))) y--;
            int g = y;
            int h = dist == 0 ? b.baseY : Math.round(Mth.lerp(smooth(dist / (float) (BLEND + 1)), b.baseY, g));
            int top = Math.max(surfaceTop, h + (dist == 0 ? 14 : 3));
            for (int yy = Math.min(g, h) + 1; yy <= h; yy++)
                level.setBlock(m.set(x, yy, z), yy == h ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), FLAGS);
            if (g > h || level.getBlockState(m.set(x, h, z)).isAir()) level.setBlock(m.set(x, h, z), Blocks.GRASS_BLOCK.defaultBlockState(), FLAGS);
            for (int yy = h + 1; yy <= top; yy++) {
                BlockState s = level.getBlockState(m.set(x, yy, z));
                if (!s.isAir()) level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
        if (b.cursor >= total) {
            b.state = State.BUILDING;
            b.cursor = 0;
            b.piece = 0;
        }
    }

    private static void build(ServerLevel level, Base b, int budget) {
        if (b.laid > b.stage) {
            b.state = State.READY;
            return;
        }
        List<String> pieces = STAGES.get(b.laid);
        if (b.piece >= pieces.size()) {
            b.laid++;
            b.piece = 0;
            b.cursor = 0;
            if (b.laid > b.stage) b.state = State.READY;
            return;
        }
        FobPiece piece = FobPiece.get(level.getServer(), pieces.get(b.piece));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int n = piece == null ? 0 : piece.size();
        for (int k = 0; k < budget && b.cursor < n; k++, b.cursor++) {
            int i = b.cursor * 4;
            int px = piece.blocks[i], py = piece.blocks[i + 1], pz = piece.blocks[i + 2];
            BlockState s = b.nation.remap(piece.palette[piece.blocks[i + 3]]).rotate(b.rot);
            m.set(FobManager.wx(b.origin, b.rot, px, pz), b.baseY + 1 + py, FobManager.wz(b.origin, b.rot, px, pz));
            level.setBlock(m, s, FLAGS);
            if (s.getBlock() instanceof AbstractBannerBlock && level.getBlockEntity(m) instanceof BannerBlockEntity banner) {
                banner.applyComponents(DataComponentMap.builder().set(DataComponents.BANNER_PATTERNS, b.nation.flag(level.registryAccess())).build(),
                        DataComponentPatch.EMPTY);
                banner.setChanged();
                level.sendBlockUpdated(m, s, s, Block.UPDATE_CLIENTS);
            }
        }
        if (b.cursor >= n) {
            b.piece++;
            b.cursor = 0;
        }
    }

    // ------------------------------------------------------------------ the garrison

    public static List<NationSoldierEntity> soldiers(ServerLevel level, Base b) {
        return level.getEntitiesOfClass(NationSoldierEntity.class, b.box().inflate(48, 16, 48), s -> s.nation() == b.nation && s.isAlive() && !s.isPassenger());
    }

    static void garrison(ServerLevel level, Base b, long now) {
        if (b.laid == 0 || now < b.nextSpawn || NationSiege.defeated(b, now) || nearest(level, b.centre(), GARRISON_RANGE) == null) return;
        b.nextSpawn = now + 200;
        motorPool(level, b, now);
        posts(level, b, now);
        if (soldiers(level, b).size() >= b.garrisonTarget()) return;
        spawnSoldier(level, b);
    }

    /** One more soldier somewhere on the ground of the base (in a hall, on the parade ground...). */
    public static NationSoldierEntity spawnSoldier(ServerLevel level, Base b) {
        RandomSource rnd = level.random;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int tries = 0; tries < 30; tries++) {
            BlockPos p = b.world(32 + rnd.nextInt(125), 0, 8 + rnd.nextInt(72));
            m.set(p);
            if (!level.getBlockState(m).isAir() || !level.getBlockState(m.above()).isAir() || level.getBlockState(m.below()).isAir()) continue;
            NationSoldierEntity s = ModEntities.NATION_SOLDIER.get().create(level);
            if (s == null) return null;
            s.setNation(b.nation);
            s.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, rnd.nextFloat() * 360, 0);
            s.setHome(b.centre(), 70);
            s.finalizeSpawn(level, level.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
            level.addFreshEntity(s);
            return s;
        }
        return null;
    }


    // ------------------------------------------------------------------ the posts

    /**
     * The base's defence posts, on the pads its plan has for them - but only half of them (every other machine gun,
     * one anti-aircraft and one anti-tank post) and no close-in defence: a power's base is meant to be weaker than the
     * players'. Their fire control is {@code FobDefense}'s, toned down for them. A destroyed one comes back after a
     * while, like the vehicles.
     */
    public static void posts(ServerLevel level, Base b, long now) {
        java.util.Set<String> laid = new java.util.HashSet<>();
        for (int i = 0; i < b.laid && i < STAGES.size(); i++) laid.addAll(STAGES.get(i));
        java.util.Map<String, Integer> seen = new java.util.HashMap<>();
        boolean spawned = false;
        for (de.modernarms.fob.FobPlan.Defense df : de.modernarms.fob.FobPlan.get(level.getServer()).defenses) {
            int k = seen.merge(df.type(), 1, Integer::sum) - 1;
            if (!laid.contains(df.stage()) || !postKept(df.type(), k)) continue;
            de.modernarms.vehicle.VehicleType type = de.modernarms.fob.FobDefense.type(df.type());
            if (type == null) continue;
            BlockPos at = b.world(df.pos()[0], df.pos()[1], df.pos()[2]);
            if (!level.isLoaded(at) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at))) continue;
            Fielded f = b.fielded.computeIfAbsent("post:" + df.id(), x -> new Fielded());
            de.modernarms.vehicle.VehicleEntity v = de.modernarms.fob.FobDefense.standing(level, at, type);
            if (v != null) {
                // one left behind when the base fell: taken back, unless somebody sits at it
                if (v.nation() != b.nation && !v.isVehicle()) v.setNation(b.nation);
                f.id = v.getUUID();
                f.due = 0;
                continue;
            }
            if (f.id != null && f.due <= 0) f.due = now + REPLACE;
            if (f.id != null && now < f.due || spawned) continue;
            v = ModEntities.VEHICLES.get(type).get().create(level);
            if (v == null) continue;
            BlockPos o = b.world(0, 0, 0), dir = b.world(df.out()[0], 0, df.out()[1]);
            float yaw = (float) Math.toDegrees(Math.atan2(-(dir.getX() - o.getX()), dir.getZ() - o.getZ()));
            v.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0f);
            v.turretYaw = v.prevTurretYaw = yaw;
            v.initNew();
            for (de.modernarms.vehicle.VehicleWeapon w : type.weapons) v.setAmmo(w, w.capacity);
            v.setNation(b.nation);
            level.addFreshEntity(v);
            f.id = v.getUUID();
            f.due = 0;
            spawned = true;
        }
    }

    /** Which of the plan's posts of a kind a power's base keeps: every other one, and no close-in defence. */
    public static boolean postKept(String type, int index) {
        return !type.equals("defense_cram") && index % 2 == 0;
    }

    // ------------------------------------------------------------------ the vehicles

    /**
     * A place in the base where one of its vehicles stands: plan corners of the lot, bay or pad, the way the nose
     * points, the stage (laid) from which it is there, and whether its crew drives a patrol round the base.
     */
    public record Slot(String name, Nation.Kind kind, int x0, int z0, int x1, int z1, int dx, int dz, int from, boolean patrol) {}

    /** The base's vehicles as it grows: a jeep on patrol, then helicopters, tanks and more as their halls go up. */
    public static final List<Slot> SLOTS = List.of(
            new Slot("jeep", Nation.Kind.JEEP, 39, 39, 50, 45, 1, 0, 3, true),
            new Slot("light_heli", Nation.Kind.LIGHT_HELI, 135, 40, 149, 54, 0, 1, 4, false),
            new Slot("light_tank", Nation.Kind.LIGHT_TANK, 52, 39, 62, 45, 1, 0, 5, false),
            new Slot("heavy_tank", Nation.Kind.HEAVY_TANK, 39, 16, 47, 27, 0, 1, 6, false),
            new Slot("heavy_heli", Nation.Kind.HEAVY_HELI, 135, 56, 149, 70, 0, 1, 7, false),
            new Slot("jeep_2", Nation.Kind.JEEP, 4, 6, 15, 10, 1, 0, 8, true),
            new Slot("light_tank_2", Nation.Kind.LIGHT_TANK, 4, 12, 15, 16, 1, 0, 8, false),
            new Slot("heavy_tank_2", Nation.Kind.HEAVY_TANK, 49, 16, 57, 27, 0, 1, 8, false));
    /** Radius of the ring the patrol jeeps drive round the base; of the ring a helicopter flies on a sortie. */
    public static final double PATROL_RING = 110, HELI_RING = 95;
    /** A vehicle the base has lost is replaced after this long (ticks). */
    public static final long REPLACE = 6000;
    /** How long a helicopter's sortie lasts, and the chance per garrison check that one goes up. */
    public static final int SORTIE = 1400;
    public static final float SORTIE_CHANCE = 0.12f;

    /** One slot's vehicle: who it is, where it was last seen, when a lost one is replaced (0: not yet fielded). */
    static final class Fielded {
        java.util.UUID id;
        BlockPos last;
        long due;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            if (id != null) t.putUUID("id", id);
            if (last != null) t.putLong("last", last.asLong());
            t.putLong("due", due);
            return t;
        }

        static Fielded load(CompoundTag t) {
            Fielded f = new Fielded();
            if (t.hasUUID("id")) f.id = t.getUUID("id");
            if (t.contains("last")) f.last = BlockPos.of(t.getLong("last"));
            f.due = t.getLong("due");
            return f;
        }
    }

    /** Where a slot's vehicle stands (middle of the lot, at the base's ground) and the way it faces. */
    public static Vec3 slotPos(Base b, Slot s) {
        BlockPos a = b.world(s.x0(), 0, s.z0()), c = b.world(s.x1(), 0, s.z1());
        return new Vec3((a.getX() + c.getX()) / 2.0 + 0.5, a.getY(), (a.getZ() + c.getZ()) / 2.0 + 0.5);
    }

    public static float slotYaw(Base b, Slot s) {
        BlockPos o = b.world(0, 0, 0), d = b.world(s.dx(), 0, s.dz());
        return (float) Math.toDegrees(Math.atan2(-(d.getX() - o.getX()), d.getZ() - o.getZ()));
    }

    /** The base's vehicles that are about (loaded) now. */
    public static List<de.modernarms.vehicle.VehicleEntity> vehicles(ServerLevel level, Base b) {
        return level.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, b.box().inflate(PATROL_RING + 40, 64, PATROL_RING + 40),
                v -> v.isAlive() && v.nation() == b.nation);
    }

    /**
     * Keeps the slots of the base filled: a vehicle that is gone (destroyed, captured) is replaced after a while, one
     * at a time; one somewhere out of reach (an unloaded patrol) is left alone. Now and then a helicopter flies a
     * sortie round the base.
     */
    public static void motorPool(ServerLevel level, Base b, long now) {
        boolean spawned = false;
        for (Slot s : SLOTS) {
            if (b.laid < s.from()) continue;
            Fielded f = b.fielded.computeIfAbsent(s.name(), k -> new Fielded());
            Entity e = f.id == null ? null : level.getEntity(f.id);
            if (e instanceof de.modernarms.vehicle.VehicleEntity v && v.isAlive() && v.nation() == b.nation) {
                f.last = v.blockPosition();
                sortie(level, b, s, v);
                continue;
            }
            // not to be found: if where it was last seen is not loaded, it is probably still there
            if (f.id != null && f.last != null && !level.isLoaded(f.last)) continue;
            if (f.id != null && f.due <= 0) f.due = now + REPLACE;   // lost: a new one comes in a while
            if (f.id != null && now < f.due || spawned) continue;
            de.modernarms.vehicle.VehicleEntity v = field(level, b, s);
            if (v == null) continue;
            f.id = v.getUUID();
            f.last = v.blockPosition();
            f.due = 0;
            spawned = true;
        }
    }

    private static void sortie(ServerLevel level, Base b, Slot s, de.modernarms.vehicle.VehicleEntity v) {
        if (!v.type.aircraft || !(v.getFirstPassenger() instanceof NationSoldierEntity pilot) || pilot.patrolling() || pilot.getTarget() != null) return;
        if (level.random.nextFloat() < SORTIE_CHANCE) pilot.setPatrol(Vec3.atBottomCenterOf(b.centre()), HELI_RING, SORTIE);
    }

    /** Puts a slot's vehicle on its place, fuelled and armed, with its crew aboard. */
    @org.jetbrains.annotations.Nullable
    public static de.modernarms.vehicle.VehicleEntity field(ServerLevel level, Base b, Slot s) {
        de.modernarms.vehicle.VehicleType t = b.nation.vehicle(s.kind());
        de.modernarms.vehicle.VehicleEntity v = ModEntities.VEHICLES.get(t).get().create(level);
        if (v == null) return null;
        Vec3 at = slotPos(b, s);
        // stand on whatever the lot has (a pad, a curb)
        BlockPos.MutableBlockPos m = BlockPos.containing(at).mutable();
        for (int i = 0; i < 4 && !level.getBlockState(m).getCollisionShape(level, m).isEmpty(); i++) m.move(0, 1, 0);
        float yaw = slotYaw(b, s);
        v.moveTo(at.x, m.getY(), at.z, yaw, 0f);
        v.turretYaw = v.prevTurretYaw = yaw;
        v.initNew();
        v.setFuel(t.fuelCapacity);
        for (de.modernarms.vehicle.VehicleWeapon w : v.weapons()) v.setAmmo(w, w.capacity);
        v.setNation(b.nation);
        level.addFreshEntity(v);
        Vec3 parked = v.position();
        int crew = t.gunnerSeat >= 0 ? t.gunnerSeat + 1 : 1;
        for (int i = 0; i < crew; i++) {
            NationSoldierEntity c = ModEntities.NATION_SOLDIER.get().create(level);
            if (c == null) break;
            c.setNation(b.nation);
            c.moveTo(v.getX(), v.getY(), v.getZ(), yaw, 0);
            c.finalizeSpawn(level, level.getCurrentDifficultyAt(v.blockPosition()), MobSpawnType.STRUCTURE, null);
            c.setHome(b.centre(), 70);
            c.setParked(parked);
            if (i == 0 && s.patrol()) c.setPatrol(Vec3.atBottomCenterOf(b.centre()), PATROL_RING, 0);
            level.addFreshEntity(c);
            c.startRiding(v, true);
        }
        return v;
    }

    // ------------------------------------------------------------------ for tests and scenes

    /** Puts a nation's base here and builds it at once up to this stage. */
    public static Base buildNow(ServerLevel level, Nation n, BlockPos centre, Rotation rot, int stage) {
        Nations d = Nations.get(level);
        Base b = place(n, centre, rot, centre.getY() - 1);
        b.stage = stage;
        b.nextStage = level.getGameTime() + Config.NATION_GROWTH_DAYS.get() * Nations.DAY;
        d.bases.put(n, b);
        work(level, b, true);
        d.setDirty();
        return b;
    }

    /** Makes this the nation's base without building anything (tests). */
    public static void adopt(ServerLevel level, Base b) {
        Nations.get(level).bases.put(b.nation, b);
    }

    /** Forgets a nation's base (tests). */
    public static void forget(ServerLevel level, Nation n) {
        Nations.get(level).bases.remove(n);
    }
}
