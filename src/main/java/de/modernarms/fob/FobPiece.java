package de.modernarms.fob;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.modernarms.ModernArms;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * One piece of the base as tools/gen_fob.py wrote it: blocks in plan coordinates (x across, y above the levelled
 * ground, z in from the gate), bottom layer first, with a palette of block states and NBT for the odd sign.
 */
public final class FobPiece {
    private static final Map<String, FobPiece> CACHE = new HashMap<>();

    public final String name;
    public final BlockState[] palette;
    /** x, y, z, palette index - four ints per block. */
    public final int[] blocks;
    public final Map<Integer, CompoundTag> nbt = new HashMap<>();
    /** Palette entries that could not be read (for the tests: must stay 0). */
    public int bad;

    private FobPiece(String name, BlockState[] palette, int[] blocks) {
        this.name = name;
        this.palette = palette;
        this.blocks = blocks;
    }

    public int size() {
        return blocks.length / 4;
    }

    public static synchronized FobPiece get(MinecraftServer server, String name) {
        FobPiece p = CACHE.get(name);
        if (p == null) {
            p = load(server, name);
            CACHE.put(name, p);
        }
        return p;
    }

    private static FobPiece load(MinecraftServer server, String name) {
        var res = server.getResourceManager().getResource(ModernArms.id("fob/" + name + ".json.gz"));
        if (res.isEmpty()) {
            ModernArms.LOGGER.error("FOB piece {} missing", name);
            return new FobPiece(name, new BlockState[0], new int[0]);
        }
        try (var in = new InputStreamReader(new GZIPInputStream(res.get().open()), StandardCharsets.UTF_8)) {
            JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
            var lookup = server.registryAccess().lookupOrThrow(Registries.BLOCK);
            JsonArray pal = o.getAsJsonArray("palette");
            BlockState[] palette = new BlockState[pal.size()];
            int bad = 0;
            for (int i = 0; i < pal.size(); i++) {
                try {
                    palette[i] = BlockStateParser.parseForBlock(lookup, pal.get(i).getAsString(), false).blockState();
                } catch (Exception e) {
                    ModernArms.LOGGER.error("FOB piece {}: bad block state {}", name, pal.get(i).getAsString(), e);
                    palette[i] = Blocks.AIR.defaultBlockState();
                    bad++;
                }
            }
            JsonArray b = o.getAsJsonArray("blocks");
            int[] blocks = new int[b.size()];
            for (int i = 0; i < blocks.length; i++) blocks[i] = b.get(i).getAsInt();
            FobPiece p = new FobPiece(name, palette, blocks);
            p.bad = bad;
            if (o.has("nbt")) {
                for (var e : o.getAsJsonObject("nbt").entrySet()) {
                    try {
                        p.nbt.put(Integer.parseInt(e.getKey()), TagParser.parseTag(e.getValue().getAsString()));
                    } catch (Exception ex) {
                        ModernArms.LOGGER.error("FOB piece {}: bad nbt", name, ex);
                    }
                }
            }
            return p;
        } catch (Exception e) {
            ModernArms.LOGGER.error("FOB piece {} unreadable", name, e);
            return new FobPiece(name, new BlockState[0], new int[0]);
        }
    }
}
