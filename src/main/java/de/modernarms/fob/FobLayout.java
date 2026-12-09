package de.modernarms.fob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * What the situation table shows beyond the build list: the plan of the base (where each building stands, in cells
 * of 4 x 4 blocks, worked out from its pieces), where the guards, the defence posts and the player are on it, and what
 * the depot's chests and barrels hold - which building also draws on.
 */
public final class FobLayout {
    private FobLayout() {}

    /** Blocks per cell of the plan. */
    public static final int CELL = 4;
    /** building id -> its cells (x * 1000 + z), from its pieces; worked out once per server. */
    private static final Map<String, int[]> CELLS = new HashMap<>();
    private static MinecraftServer cached;

    static synchronized Map<String, int[]> cells(MinecraftServer server) {
        if (cached != server) {
            CELLS.clear();
            cached = server;
        }
        if (!CELLS.isEmpty()) return CELLS;
        FobPlan plan = FobPlan.get(server);
        Map<String, java.util.List<String>> byBuilding = new LinkedHashMap<>();
        byBuilding.put("found", plan.stages.getOrDefault("found", java.util.List.of()));
        for (FobPlan.Building b : plan.buildings) byBuilding.put(b.id(), plan.stages.getOrDefault(b.id(), java.util.List.of(b.id())));
        for (var e : byBuilding.entrySet()) {
            TreeSet<Integer> set = new TreeSet<>();
            for (String piece : e.getValue()) {
                String name = piece.contains("@") ? piece.substring(0, piece.indexOf('@')) : piece;
                if (name.endsWith("_ground")) continue;   // the levelled ground under everything
                FobPiece p = FobPiece.get(server, name);
                for (int i = 0; i < p.size(); i++) {
                    int y = p.blocks[i * 4 + 1];
                    if (y < 0 || p.palette.length == 0 || p.palette[p.blocks[i * 4 + 3]].isAir()) continue;
                    set.add(Math.floorDiv(p.blocks[i * 4], CELL) * 1000 + Math.floorDiv(p.blocks[i * 4 + 2], CELL));
                }
            }
            CELLS.put(e.getKey(), set.stream().mapToInt(Integer::intValue).toArray());
        }
        return CELLS;
    }

    /** World point to plan point (x, z) of the base. */
    public static double[] plan(FobManager.Data d, Vec3 at) {
        double dx = at.x - d.origin.getX(), dz = at.z - d.origin.getZ();
        Rotation r = d.rot;
        return switch (r) {
            case NONE -> new double[]{dx, dz};
            case CLOCKWISE_90 -> new double[]{dz, -dx};
            case CLOCKWISE_180 -> new double[]{-dx, -dz};
            case COUNTERCLOCKWISE_90 -> new double[]{-dz, dx};
        };
    }

    /** The plan for the menu: size, the buildings' cells, the guards, the defence posts and the player. */
    public static CompoundTag layout(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        FobManager.Data d = FobManager.data(level);
        FobPlan plan = FobPlan.get(level.getServer());
        CompoundTag t = new CompoundTag();
        int w = plan.width, dep = plan.depth;
        for (int[] z : plan.zones.values()) {
            w = Math.max(w, z[2]);
            dep = Math.max(dep, z[3]);
        }
        t.putInt("w", w);
        t.putInt("d", dep);
        t.putInt("cell", CELL);
        CompoundTag cells = new CompoundTag();
        cells(level.getServer()).forEach((id, c) -> cells.putIntArray(id, c));
        t.put("cells", cells);
        // guards, posts and the player as plan points
        ListTag guards = new ListTag();
        for (var g : FobGuards.guards(level)) guards.add(point(d, g.position()));
        t.put("guards", guards);
        ListTag posts = new ListTag();
        for (FobPlan.Defense df : plan.defenses) {
            if (!d.stages.contains(df.stage())) continue;
            CompoundTag c = new CompoundTag();
            c.putInt("x", df.pos()[0]);
            c.putInt("z", df.pos()[2]);
            BlockPos at = FobManager.world(level, df.pos()[0], df.pos()[1], df.pos()[2]);
            var type = FobDefense.type(df.type());
            c.putBoolean("up", type == null || !level.isLoaded(at) || FobDefense.standing(level, at, type) != null);
            posts.add(c);
        }
        t.put("posts", posts);
        t.put("you", point(d, p.position()));
        return t;
    }

    private static CompoundTag point(FobManager.Data d, Vec3 at) {
        double[] q = plan(d, at);
        CompoundTag c = new CompoundTag();
        c.putFloat("x", (float) q[0]);
        c.putFloat("z", (float) q[1]);
        return c;
    }

    // ------------------------------------------------------------------ the depot as a store

    /** What the depot holds, by item (empty without a depot). */
    public static Map<Item, Integer> store(ServerLevel level) {
        Map<Item, Integer> out = new LinkedHashMap<>();
        for (Container c : FobRepair.depot(level))
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack st = c.getItem(i);
                if (!st.isEmpty()) out.merge(st.getItem(), st.getCount(), Integer::sum);
            }
        return out;
    }

    /** The depot's stock for the menu, the most first. */
    public static ListTag storeTag(ServerLevel level) {
        ListTag l = new ListTag();
        store(level).entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> {
            CompoundTag c = new CompoundTag();
            c.putString("item", BuiltInRegistries.ITEM.getKey(e.getKey()).toString());
            c.putInt("n", e.getValue());
            l.add(c);
        });
        return l;
    }

    /** How many of an item the depot holds. */
    public static int inStore(ServerLevel level, Item item) {
        int n = 0;
        for (Container c : FobRepair.depot(level))
            for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    /** Takes up to n of an item out of the depot; returns how many it took. */
    public static int takeFromStore(ServerLevel level, Item item, int n) {
        int took = 0;
        for (Container c : FobRepair.depot(level)) {
            for (int i = 0; i < c.getContainerSize() && took < n; i++) {
                ItemStack st = c.getItem(i);
                if (!st.is(item)) continue;
                int k = Math.min(n - took, st.getCount());
                st.shrink(k);
                took += k;
                c.setChanged();
            }
            if (took >= n) break;
        }
        return took;
    }
}
