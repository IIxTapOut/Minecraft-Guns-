package de.modernarms.map;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.Outposts;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Reconnaissance from the base and the outposts: the land round them is surveyed - 500 blocks round the base, 250
 * round each working outpost - and goes onto the military map before anybody has been there, and the enemy sites in
 * it (mercenary camps, checkpoints, bunkers, mercenary bases) are found. The survey reads the land from the world
 * generator (height and biome, every 4 blocks) without generating it - on a thread of its own, from the middle
 * outwards, so the game does not wait for it;
 * the map draws it a little rougher than land seen up close, which takes its place once somebody gets there. The
 * sites are found where the generator places them. What is surveyed is kept in the world save and sent to every
 * player in the overworld.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Recon extends SavedData {
    private static final String NAME = "modernarms_recon";
    /** Survey radius round the base and round an outpost (blocks). */
    public static final int BASE_RADIUS = 500, OUTPOST_RADIUS = 250;
    /** Blocks per cell of the survey; cells per tile side (a tile is 256 blocks square). */
    public static final int CELL = 4, TILE = 64;
    /** Cells handed to the survey thread at a time. */
    private static final int BATCH = 256;
    /** The survey thread: reads the generator (which its own worker threads use the same way), one batch at a time. */
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ModernArms reconnaissance");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    /** A batch of cells surveyed: x, z pairs (cells), heights, kinds. */
    private record Batch(int[] cells, short[] h, byte[] k) {}
    private static final java.util.concurrent.ConcurrentLinkedQueue<Batch> DONE = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static volatile boolean busy;
    /** Kinds of ground. */
    public static final byte NONE = 0, GRASS = 1, FOREST = 2, SAND = 3, SNOW = 4, STONE = 5, BADLANDS = 6, SWAMP = 7, WATER = 8;

    /** One tile: height and kind of ground per cell (Short.MIN_VALUE: not surveyed yet). */
    static final class Tile {
        final short[] h = new short[TILE * TILE];
        final byte[] k = new byte[TILE * TILE];

        Tile() {
            java.util.Arrays.fill(h, Short.MIN_VALUE);
        }

        byte[] pack() {
            byte[] raw = new byte[TILE * TILE * 3];
            for (int i = 0; i < h.length; i++) {
                raw[i * 3] = (byte) (h[i] >> 8);
                raw[i * 3 + 1] = (byte) h[i];
                raw[i * 3 + 2] = k[i];
            }
            Deflater d = new Deflater(Deflater.BEST_SPEED);
            d.setInput(raw);
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
            byte[] buf = new byte[8192];
            while (!d.finished()) out.write(buf, 0, d.deflate(buf));
            d.end();
            return out.toByteArray();
        }

        static Tile unpack(byte[] packed) {
            Tile t = new Tile();
            byte[] raw = unpackRaw(packed);
            if (raw == null) return t;
            for (int i = 0; i < t.h.length; i++) {
                t.h[i] = (short) ((raw[i * 3] << 8) | (raw[i * 3 + 1] & 0xff));
                t.k[i] = raw[i * 3 + 2];
            }
            return t;
        }
    }

    /** Raw cells of a packed tile: 3 bytes each (height high, low, kind); null if broken. */
    @Nullable
    public static byte[] unpackRaw(byte[] packed) {
        Inflater inf = new Inflater();
        inf.setInput(packed);
        byte[] raw = new byte[TILE * TILE * 3];
        try {
            int n = 0;
            while (n < raw.length && !inf.finished()) {
                int got = inf.inflate(raw, n, raw.length - n);
                if (got == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                n += got;
            }
            return n == raw.length ? raw : null;
        } catch (DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }

    /** How far the survey of one area has got. */
    static final class Progress {
        int cursor;
        boolean sites;
        int found;
        boolean told;
    }

    /** An area to survey: round the base or an outpost. */
    public record Area(String key, int x, int z, int radius, Component name, @Nullable UUID owner) {}

    final Map<Long, Tile> tiles = new HashMap<>();
    final Map<String, Progress> areas = new LinkedHashMap<>();
    /** Tiles changed since they were last sent. */
    private final Set<Long> unsent = new HashSet<>();
    private long lastSave;

    public static Recon get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(Recon::new, Recon::load, null), NAME);
    }

    private static long key(int tx, int tz) {
        return ((long) tx << 32) ^ (tz & 0xffffffffL);
    }

    // ------------------------------------------------------------------ the areas

    public static List<Area> areas(ServerLevel level) {
        List<Area> out = new ArrayList<>();
        BlockPos base = Outposts.baseCentre(level);
        if (base != null)
            out.add(new Area("base:" + base.getX() + ":" + base.getZ(), base.getX(), base.getZ(), BASE_RADIUS,
                    Component.translatable("map.modernarms.hq"), null));
        for (Outposts.Outpost o : Outposts.all(level)) {
            if (!o.works()) continue;
            BlockPos c = o.centre();
            out.add(new Area("outpost:" + o.id + ":" + c.getX() + ":" + c.getZ(), c.getX(), c.getZ(), OUTPOST_RADIUS, o.name(), o.owner));
        }
        return out;
    }

    /** Cell offsets within a radius (in cells), nearest first: the survey spreads from the middle outwards. */
    private static final Map<Integer, int[]> RINGS = new HashMap<>();

    static int[] ring(int r) {
        return RINGS.computeIfAbsent(r, rr -> {
            List<int[]> l = new ArrayList<>();
            for (int dx = -rr; dx <= rr; dx++)
                for (int dz = -rr; dz <= rr; dz++)
                    if (dx * dx + dz * dz <= rr * rr) l.add(new int[]{dx, dz, dx * dx + dz * dz});
            l.sort((a, b) -> Integer.compare(a[2], b[2]));
            int[] out = new int[l.size() * 2];
            for (int i = 0; i < l.size(); i++) {
                out[i * 2] = l.get(i)[0];
                out[i * 2 + 1] = l.get(i)[1];
            }
            return out;
        });
    }

    /** How far the survey round this area is (0..1). */
    public static float progress(ServerLevel level, Area a) {
        Progress p = get(level).areas.get(a.key());
        if (p == null) return 0f;
        int all = ring(a.radius() / CELL).length / 2;
        return p.sites ? 1f : Math.min(0.99f, p.cursor / (float) all);
    }

    /** The area of an outpost, if it works. */
    @Nullable
    public static Area of(ServerLevel level, Outposts.Outpost o) {
        for (Area a : areas(level)) if (a.key().startsWith("outpost:" + o.id + ":")) return a;
        return null;
    }

    // ------------------------------------------------------------------ surveying

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (!Config.RECON.get()) return;
        ServerLevel level = e.getServer().overworld();
        long now = level.getGameTime();
        Recon r = get(level);
        for (Batch b; (b = DONE.poll()) != null; ) r.take(b);
        if (!busy) next(level, r);
        if (now % 20 == 5 && !r.unsent.isEmpty()) {
            for (long k : r.unsent) {
                Tile t = r.tiles.get(k);
                if (t == null) continue;
                TilePayload p = new TilePayload((int) (k >> 32), (int) k, t.pack());
                for (ServerPlayer sp : level.players()) de.modernarms.network.ModNetwork.sendTo(sp, p);
            }
            r.unsent.clear();
        }
        if (now - r.lastSave > 1200) {
            r.lastSave = now;
            r.setDirty();
        }
    }

    /** Hands the next batch of the first area not done yet to the survey thread; an area all surveyed gets its sites. */
    private static void next(ServerLevel level, Recon r) {
        for (Area a : areas(level)) {
            Progress p = r.areas.computeIfAbsent(a.key(), k -> new Progress());
            if (p.sites) continue;
            int[] ring = ring(a.radius() / CELL);
            int cx = Math.floorDiv(a.x(), CELL), cz = Math.floorDiv(a.z(), CELL);
            int[] cells = new int[BATCH * 2];
            int n = 0;
            while (n < BATCH && p.cursor < ring.length / 2) {
                int x = cx + ring[p.cursor * 2], z = cz + ring[p.cursor * 2 + 1];
                p.cursor++;
                if (r.known(x, z)) continue;
                cells[n * 2] = x;
                cells[n * 2 + 1] = z;
                n++;
            }
            if (n > 0) {
                int[] job = java.util.Arrays.copyOf(cells, n * 2);
                busy = true;
                var server = level.getServer();
                WORKER.execute(() -> {
                    try {
                        if (!server.isRunning()) return;
                        short[] h = new short[job.length / 2];
                        byte[] k = new byte[job.length / 2];
                        for (int i = 0; i < h.length; i++) {
                            int[] hk = read(level, job[i * 2], job[i * 2 + 1]);
                            h[i] = (short) hk[0];
                            k[i] = (byte) hk[1];
                        }
                        DONE.add(new Batch(job, h, k));
                    } catch (Throwable t) {
                        ModernArms.LOGGER.warn("Reconnaissance batch failed: {}", t.toString());
                    } finally {
                        busy = false;
                    }
                });
                return;
            }
            // the land is surveyed: now the sites in it
            p.found = sites(level, a);
            p.sites = true;
            r.setDirty();
            tell(level, a, p);
            return;
        }
    }

    /** Whether a cell is surveyed. */
    boolean known(int cx, int cz) {
        Tile t = tiles.get(key(Math.floorDiv(cx, TILE), Math.floorDiv(cz, TILE)));
        return t != null && t.h[Math.floorMod(cz, TILE) * TILE + Math.floorMod(cx, TILE)] != Short.MIN_VALUE;
    }

    /** A batch back from the survey thread goes into the tiles. */
    private void take(Batch b) {
        for (int i = 0; i < b.h().length; i++) put(b.cells()[i * 2], b.cells()[i * 2 + 1], b.h()[i], b.k()[i]);
    }

    private void put(int cx, int cz, short h, byte k) {
        long key = key(Math.floorDiv(cx, TILE), Math.floorDiv(cz, TILE));
        Tile t = tiles.computeIfAbsent(key, kk -> new Tile());
        int i = Math.floorMod(cz, TILE) * TILE + Math.floorMod(cx, TILE);
        if (t.h[i] != Short.MIN_VALUE) return;
        t.h[i] = h;
        t.k[i] = k;
        unsent.add(key);
    }

    /** Height and kind of ground of one cell, from the world generator (any thread). */
    static int[] read(ServerLevel level, int cx, int cz) {
        int x = cx * CELL + CELL / 2, z = cz * CELL + CELL / 2;
        var source = level.getChunkSource();
        int h = source.getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) - 1;
        Holder<Biome> b = source.getGenerator().getBiomeSource().getNoiseBiome(x >> 2, Math.max(h, level.getSeaLevel()) >> 2, z >> 2,
                source.randomState().sampler());
        // a flat world has no sea, whatever its sea level says
        boolean seas = !(source.getGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource);
        return new int[]{h, kind(b, h, level.getSeaLevel(), seas)};
    }

    /** Surveys on this thread until the deadline (System.nanoTime): the first area not done yet. For the tests. */
    public static void work(ServerLevel level, Recon r, long deadline) {
        if (level.dimension() != Level.OVERWORLD) return;
        for (Area a : areas(level)) {
            Progress p = r.areas.computeIfAbsent(a.key(), k -> new Progress());
            if (p.sites) continue;
            int[] ring = ring(a.radius() / CELL);
            int cx = Math.floorDiv(a.x(), CELL), cz = Math.floorDiv(a.z(), CELL);
            int n = 0;
            while (p.cursor < ring.length / 2) {
                int x = cx + ring[p.cursor * 2], z = cz + ring[p.cursor * 2 + 1];
                p.cursor++;
                r.survey(level, x, z);
                if ((++n & 7) == 0 && System.nanoTime() > deadline) return;
            }
            // the land is surveyed: now the sites in it
            p.found = sites(level, a);
            p.sites = true;
            r.setDirty();
            tell(level, a, p);
            if (System.nanoTime() > deadline) return;
        }
    }

    /** One cell, on this thread. */
    void survey(ServerLevel level, int cx, int cz) {
        if (known(cx, cz)) return;
        int[] hk = read(level, cx, cz);
        put(cx, cz, (short) hk[0], (byte) hk[1]);
    }

    /** The kind of ground of a biome at a height. */
    public static byte kind(Holder<Biome> b, int h, int sea) {
        return kind(b, h, sea, true);
    }

    /** The same; seas: whether ground below sea level is under water (not in a flat world). */
    public static byte kind(Holder<Biome> b, int h, int sea, boolean seas) {
        if (seas && h < sea - 1) return WATER;
        String path = b.unwrapKey().map(k -> k.location().getPath()).orElse("");
        if (path.contains("snow") || path.contains("frozen") || path.contains("ice") || path.contains("jagged") || path.contains("grove"))
            return SNOW;
        if (path.contains("badlands")) return BADLANDS;
        if (path.contains("desert") || path.contains("beach")) return SAND;
        if (path.contains("swamp") || path.contains("mangrove")) return SWAMP;
        if (path.contains("peaks") || path.contains("stony") || path.contains("gravelly") || h > sea + 100) return STONE;
        if (path.contains("forest") || path.contains("jungle") || path.contains("taiga") || path.contains("dark") || path.contains("birch")
                || path.contains("cherry")) return FOREST;
        return GRASS;
    }

    /**
     * The enemy sites in an area, where the generator puts them (their starts looked up as the locate command does);
     * the ones not known yet go onto the map. Returns how many were new.
     */
    public static int sites(ServerLevel level, Area a) {
        var source = level.getChunkSource();
        var state = source.getGeneratorState();
        long seed = state.getLevelSeed();
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        int found = 0;
        Set<Long> looked = new HashSet<>();
        for (var e : sets.entrySet()) {
            if (!e.getKey().location().getNamespace().equals(ModernArms.MODID)) continue;
            if (!(e.getValue().placement() instanceof RandomSpreadStructurePlacement rsp)) continue;
            int sp = rsp.spacing();
            int c0x = Math.floorDiv(a.x() - a.radius(), 16), c1x = Math.floorDiv(a.x() + a.radius(), 16);
            int c0z = Math.floorDiv(a.z() - a.radius(), 16), c1z = Math.floorDiv(a.z() + a.radius(), 16);
            for (int rx = Math.floorDiv(c0x, sp); rx <= Math.floorDiv(c1x, sp); rx++) {
                for (int rz = Math.floorDiv(c0z, sp); rz <= Math.floorDiv(c1z, sp); rz++) {
                    ChunkPos cp = rsp.getPotentialStructureChunk(seed, rx * sp, rz * sp);
                    if (Math.hypot(cp.getMiddleBlockX() - a.x(), cp.getMiddleBlockZ() - a.z()) > a.radius()) continue;
                    if (!rsp.isStructureChunk(state, cp.x, cp.z) || !looked.add(cp.toLong())) continue;
                    ChunkAccess ch = level.getChunk(cp.x, cp.z, ChunkStatus.STRUCTURE_STARTS, true);
                    if (ch == null) continue;
                    for (Map.Entry<Structure, StructureStart> se : ch.getAllStarts().entrySet()) {
                        StructureStart start = se.getValue();
                        if (start == null || !start.isValid()) continue;
                        ResourceLocation id = structures.getKey(se.getKey());
                        MapMarker.Kind kind = MapDiscovery.kindOf(id);
                        if (kind == null && id != null && id.getNamespace().equals(ModernArms.MODID) && id.getPath().startsWith("mercenary_base"))
                            kind = MapMarker.Kind.BASE_SPOTTED;
                        if (kind == null) continue;
                        var box = start.getBoundingBox();
                        BlockPos mid = new BlockPos(box.getCenter().getX(), box.minY(), box.getCenter().getZ());
                        if (Math.hypot(mid.getX() - a.x(), mid.getZ() - a.z()) > a.radius()) continue;
                        if (MapIntel.known(level, mid) || kind == MapMarker.Kind.BASE_SPOTTED && !MapIntel.basesNear(level, mid, 96).isEmpty())
                            continue;
                        MapIntel.note(level, mid, kind);
                        found++;
                    }
                }
            }
        }
        return found;
    }

    private static void tell(ServerLevel level, Area a, Progress p) {
        if (p.told) return;
        p.told = true;
        Component msg = Component.translatable("message.modernarms.recon.done", a.name(), a.radius(), p.found).withStyle(ChatFormatting.AQUA);
        for (ServerPlayer sp : level.players())
            if (a.owner() == null || a.owner().equals(sp.getUUID())) de.modernarms.fob.RadioCalls.say(sp, msg, de.modernarms.fob.RadioCalls.Kind.INFO);
    }

    // ------------------------------------------------------------------ to the players

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) sendAll(sp);
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp && e.getTo() == Level.OVERWORLD) sendAll(sp);
    }

    /** Everything surveyed so far, to one player (who keeps it with their map). */
    public static void sendAll(ServerPlayer sp) {
        if (!Config.RECON.get()) return;
        Recon r = get(sp.serverLevel());
        r.tiles.forEach((k, t) -> de.modernarms.network.ModNetwork.sendTo(sp, new TilePayload((int) (k >> 32), (int) (long) k, t.pack())));
    }

    /** Server to client: one surveyed tile (TILE x TILE cells of CELL blocks), packed. */
    public record TilePayload(int tx, int tz, byte[] data) implements CustomPacketPayload {
        public static final Type<TilePayload> TYPE = new Type<>(ModernArms.id("recon_tile"));
        public static final StreamCodec<ByteBuf, TilePayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, TilePayload::tx, ByteBufCodecs.VAR_INT, TilePayload::tz,
                ByteBufCodecs.byteArray(1 << 16), TilePayload::data, TilePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ------------------------------------------------------------------ save

    private static Recon load(CompoundTag tag, HolderLookup.Provider reg) {
        Recon r = new Recon();
        CompoundTag tiles = tag.getCompound("tiles");
        for (String k : tiles.getAllKeys()) {
            try {
                r.tiles.put(Long.parseLong(k), Tile.unpack(tiles.getByteArray(k)));
            } catch (NumberFormatException ignored) {
            }
        }
        CompoundTag areas = tag.getCompound("areas");
        for (String k : areas.getAllKeys()) {
            CompoundTag c = areas.getCompound(k);
            Progress p = new Progress();
            p.cursor = c.getInt("cursor");
            p.sites = c.getBoolean("sites");
            p.found = c.getInt("found");
            p.told = c.getBoolean("told");
            r.areas.put(k, p);
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        CompoundTag tiles = new CompoundTag();
        this.tiles.forEach((k, t) -> tiles.putByteArray(Long.toString(k), t.pack()));
        tag.put("tiles", tiles);
        CompoundTag areas = new CompoundTag();
        this.areas.forEach((k, p) -> {
            CompoundTag c = new CompoundTag();
            c.putInt("cursor", p.cursor);
            c.putBoolean("sites", p.sites);
            c.putInt("found", p.found);
            c.putBoolean("told", p.told);
            areas.put(k, c);
        });
        tag.put("areas", areas);
        return tag;
    }

    /** For the tests: the surveyed height at a block (Short.MIN_VALUE: not surveyed). */
    public static short height(ServerLevel level, int x, int z) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        Tile t = get(level).tiles.get(key(Math.floorDiv(cx, TILE), Math.floorDiv(cz, TILE)));
        return t == null ? Short.MIN_VALUE : t.h[Math.floorMod(cz, TILE) * TILE + Math.floorMod(cx, TILE)];
    }

    /** For the tests: an area counted as done without surveying it. */
    public static void markDone(ServerLevel level, Area a) {
        Progress p = get(level).areas.computeIfAbsent(a.key(), k -> new Progress());
        p.sites = true;
        p.told = true;
    }

    /** For the tests: forget everything surveyed. */
    public static void reset(ServerLevel level) {
        Recon r = get(level);
        r.tiles.clear();
        r.areas.clear();
        r.unsent.clear();
        r.setDirty();
    }
}
