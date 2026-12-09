package de.modernarms.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import de.modernarms.ModernArms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * The land of the military map, kept on the client: every chunk the client receives (round the player, or round a
 * drone flown far out) is drawn into 512x512 block regions, one pixel per block, in muted survey colours with
 * contour lines every 8 blocks of height. Regions are saved as PNGs per world and dimension, so the map remembers.
 */
public final class MapTiles {
    private MapTiles() {}

    public static final int REGION = 512;
    /** Unknown land: fully transparent; the screen draws its own paper underneath. */
    private static final int UNKNOWN = 0;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final Map<Long, Region> REGIONS = new HashMap<>();
    private static String worldKey;

    public static final class Region {
        final int rx, rz;
        final NativeImage img;
        DynamicTexture tex;
        ResourceLocation id;
        boolean upload = true, unsaved;

        Region(int rx, int rz, NativeImage img) {
            this.rx = rx;
            this.rz = rz;
            this.img = img;
        }

        /** The texture to draw (uploaded lazily, on the render thread). */
        public ResourceLocation texture() {
            if (tex == null) {
                tex = new DynamicTexture(img);
                id = ModernArms.id("military_map/" + (rx + "_" + rz).replace('-', 'm'));
                Minecraft.getInstance().getTextureManager().register(id, tex);
                upload = false;
            } else if (upload) {
                tex.upload();
                upload = false;
            }
            return id;
        }
    }

    private static long key(int rx, int rz) {
        return ((long) rx << 32) ^ (rz & 0xffffffffL);
    }

    /** Which world (and dimension) the cache belongs to; switching drops the old one after saving it. */
    private static String currentKey(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        String world;
        if (mc.getSingleplayerServer() != null) {
            world = "sp_" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        } else if (mc.getCurrentServer() != null) {
            world = "mp_" + mc.getCurrentServer().ip;
        } else {
            world = "unknown";
        }
        return (world + "/" + level.dimension().location().getNamespace() + "_" + level.dimension().location().getPath())
                .replaceAll("[^A-Za-z0-9_./-]", "_");
    }

    private static Path dir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("modernarms").resolve("maps").resolve(worldKey);
    }

    private static void ensureWorld(ClientLevel level) {
        String k = currentKey(level);
        if (!k.equals(worldKey)) {
            saveAll();
            clear();
            worldKey = k;
        }
    }

    /** The region at these region coordinates, loaded from disk or new; null when no level is loaded. */
    public static Region region(int rx, int rz, boolean create) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        ensureWorld(level);
        Region r = REGIONS.get(key(rx, rz));
        if (r != null) return r;
        Path f = dir().resolve("r." + rx + "." + rz + ".png");
        NativeImage img = null;
        if (Files.isRegularFile(f)) {
            try (var in = Files.newInputStream(f)) {
                img = NativeImage.read(in);
                if (img.getWidth() != REGION || img.getHeight() != REGION) {
                    img.close();
                    img = null;
                }
            } catch (IOException e) {
                LOG.warn("Military map region {} unreadable: {}", f, e.toString());
            }
        }
        if (img == null) {
            if (!create) {
                REGIONS.put(key(rx, rz), null);
                return null;
            }
            img = new NativeImage(REGION, REGION, true);
            img.fillRect(0, 0, REGION, REGION, UNKNOWN);
        }
        r = new Region(rx, rz, img);
        REGIONS.put(key(rx, rz), r);
        return r;
    }

    /** Draws one chunk the client has into its region. */
    public static void survey(ClientLevel level, LevelChunk chunk) {
        ChunkPos cp = chunk.getPos();
        int rx = Math.floorDiv(cp.getMinBlockX(), REGION), rz = Math.floorDiv(cp.getMinBlockZ(), REGION);
        Region r = REGIONS.get(key(rx, rz));
        if (r == null) {
            REGIONS.remove(key(rx, rz)); // a cached "nothing on disk" gives way to a new region
            r = region(rx, rz, true);
            if (r == null) return;
        }
        int ox = cp.getMinBlockX() - rx * REGION, oz = cp.getMinBlockZ() - rz * REGION;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean changed = false;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int wx = cp.getMinBlockX() + x, wz = cp.getMinBlockZ() + z;
                int h = surface(level, chunk, wx, wz);
                if (h < level.getMinBuildHeight()) continue;
                int c = colour(level, chunk, pos, wx, wz, h);
                if (r.img.getPixelRGBA(ox + x, oz + z) != c) {
                    r.img.setPixelRGBA(ox + x, oz + z, c);
                    changed = true;
                }
            }
        }
        if (changed) {
            r.upload = true;
            r.unsaved = true;
        }
    }

    private static int surface(ClientLevel level, LevelChunk chunk, int wx, int wz) {
        LevelChunk c = chunk;
        if ((wx >> 4) != chunk.getPos().x || (wz >> 4) != chunk.getPos().z) {
            c = level.getChunkSource().getChunk(wx >> 4, wz >> 4, false);
            if (c == null) return Integer.MIN_VALUE;
        }
        return c.getHeight(Heightmap.Types.WORLD_SURFACE, wx & 15, wz & 15);
    }

    private static int colour(ClientLevel level, LevelChunk chunk, BlockPos.MutableBlockPos pos, int wx, int wz, int h) {
        int y = h; // ChunkAccess.getHeight is the top block itself
        BlockState st = chunk.getBlockState(pos.set(wx, y, wz));
        MapColor mc = st.getMapColor(level, pos);
        for (int i = 0; mc == MapColor.NONE && i < 6 && y > level.getMinBuildHeight(); i++) {
            st = chunk.getBlockState(pos.set(wx, --y, wz));
            mc = st.getMapColor(level, pos);
        }
        if (!st.getFluidState().isEmpty()) {
            // water: deeper is darker, like a sea chart
            int depth = 0;
            while (depth < 12 && y - depth > level.getMinBuildHeight() && !chunk.getBlockState(pos.set(wx, y - depth - 1, wz)).getFluidState().isEmpty()) depth++;
            MapColor.Brightness b = depth > 7 ? MapColor.Brightness.LOW : depth > 2 ? MapColor.Brightness.NORMAL : MapColor.Brightness.HIGH;
            return tint(mc.calculateRGBColor(b), 0.18f);
        }
        int north = surface(level, chunk, wx, wz - 1), west = surface(level, chunk, wx - 1, wz);
        MapColor.Brightness b = MapColor.Brightness.NORMAL;
        if (north != Integer.MIN_VALUE) b = h > north ? MapColor.Brightness.HIGH : h < north ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
        int c = tint(mc.calculateRGBColor(b), 0.28f);
        // contour line where the ground crosses a multiple of 8 blocks
        boolean contour = (north != Integer.MIN_VALUE && Math.floorDiv(north, 8) != Math.floorDiv(h, 8))
                || (west != Integer.MIN_VALUE && Math.floorDiv(west, 8) != Math.floorDiv(h, 8));
        return contour ? darken(c, Math.floorMod(Math.floorDiv(h, 8), 4) == 0 ? 0.55f : 0.72f) : c;
    }

    /**
     * A tile of reconnaissance from the server (heights and kinds of ground every few blocks): drawn into the land
     * nobody has seen yet, a little rougher; land already seen keeps its own colours.
     */
    public static void recon(int tx, int tz, byte[] packed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        byte[] raw = de.modernarms.map.Recon.unpackRaw(packed);
        if (raw == null) return;
        int n = de.modernarms.map.Recon.TILE, cell = de.modernarms.map.Recon.CELL;
        short[] h = new short[n * n];
        for (int i = 0; i < h.length; i++) h[i] = (short) ((raw[i * 3] << 8) | (raw[i * 3 + 1] & 0xff));
        int sea = level.getSeaLevel();
        for (int cz = 0; cz < n; cz++) {
            for (int cx = 0; cx < n; cx++) {
                int i = cz * n + cx;
                if (h[i] == Short.MIN_VALUE) continue;
                int north = cz > 0 && h[i - n] != Short.MIN_VALUE ? h[i - n] : h[i];
                int west = cx > 0 && h[i - 1] != Short.MIN_VALUE ? h[i - 1] : h[i];
                int c = reconColour(raw[i * 3 + 2], h[i], north, west, sea);
                int bx = (tx * n + cx) * cell, bz = (tz * n + cz) * cell;
                Region r = region(Math.floorDiv(bx, REGION), Math.floorDiv(bz, REGION), true);
                if (r == null) return;
                boolean changed = false;
                for (int dz = 0; dz < cell; dz++) {
                    for (int dx = 0; dx < cell; dx++) {
                        int px = Math.floorMod(bx + dx, REGION), pz = Math.floorMod(bz + dz, REGION);
                        if (r.img.getPixelRGBA(px, pz) != UNKNOWN) continue;
                        r.img.setPixelRGBA(px, pz, c);
                        changed = true;
                    }
                }
                if (changed) {
                    r.upload = true;
                    r.unsaved = true;
                }
            }
        }
    }

    private static int reconColour(byte kind, int h, int north, int west, int sea) {
        MapColor mc = switch (kind) {
            case de.modernarms.map.Recon.FOREST -> MapColor.PLANT;
            case de.modernarms.map.Recon.SAND -> MapColor.SAND;
            case de.modernarms.map.Recon.SNOW -> MapColor.SNOW;
            case de.modernarms.map.Recon.STONE -> MapColor.STONE;
            case de.modernarms.map.Recon.BADLANDS -> MapColor.TERRACOTTA_ORANGE;
            case de.modernarms.map.Recon.SWAMP -> MapColor.TERRACOTTA_GREEN;
            case de.modernarms.map.Recon.WATER -> MapColor.WATER;
            default -> MapColor.GRASS;
        };
        if (kind == de.modernarms.map.Recon.WATER) {
            int depth = sea - 1 - h;
            MapColor.Brightness b = depth > 7 ? MapColor.Brightness.LOW : depth > 2 ? MapColor.Brightness.NORMAL : MapColor.Brightness.HIGH;
            return tint(mc.calculateRGBColor(b), 0.18f);
        }
        MapColor.Brightness b = h > north ? MapColor.Brightness.HIGH : h < north ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
        int c = tint(mc.calculateRGBColor(b), 0.34f);
        boolean contour = Math.floorDiv(north, 8) != Math.floorDiv(h, 8) || Math.floorDiv(west, 8) != Math.floorDiv(h, 8);
        return contour ? darken(c, Math.floorMod(Math.floorDiv(h, 8), 4) == 0 ? 0.6f : 0.78f) : c;
    }

    /** Blends towards the paper tone of a printed survey map (colours in NativeImage ABGR). */
    private static int tint(int abgr, float k) {
        int r = abgr & 0xff, g = abgr >> 8 & 0xff, b = abgr >> 16 & 0xff;
        r = (int) (r + (214 - r) * k);
        g = (int) (g + (204 - g) * k);
        b = (int) (b + (166 - b) * k);
        return 0xff000000 | b << 16 | g << 8 | r;
    }

    private static int darken(int abgr, float k) {
        int r = (int) ((abgr & 0xff) * k), g = (int) ((abgr >> 8 & 0xff) * k), b = (int) ((abgr >> 16 & 0xff) * k);
        return 0xff000000 | b << 16 | g << 8 | r;
    }

    /** Colour of the map at a block (ABGR, 0 = unknown). */
    public static int at(int wx, int wz) {
        Region r = region(Math.floorDiv(wx, REGION), Math.floorDiv(wz, REGION), false);
        return r == null ? 0 : r.img.getPixelRGBA(Math.floorMod(wx, REGION), Math.floorMod(wz, REGION));
    }

    public static void saveAll() {
        if (worldKey == null) return;
        for (Region r : REGIONS.values()) {
            if (r == null || !r.unsaved) continue;
            try {
                Files.createDirectories(dir());
                r.img.writeToFile(dir().resolve("r." + r.rx + "." + r.rz + ".png"));
                r.unsaved = false;
            } catch (IOException e) {
                LOG.warn("Military map region not saved: {}", e.toString());
            }
        }
    }

    public static void clear() {
        for (Region r : REGIONS.values()) {
            if (r == null) continue;
            if (r.tex != null) Minecraft.getInstance().getTextureManager().release(r.id);
            else r.img.close();
        }
        REGIONS.clear();
        worldKey = null;
    }
}
