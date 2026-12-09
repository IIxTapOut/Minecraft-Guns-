package de.modernarms.fob;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.modernarms.ModernArms;
import net.minecraft.server.MinecraftServer;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The master plan of the base (data/modernarms/fob/plan.json, written by tools/gen_fob.py). */
public final class FobPlan {
    private static FobPlan cached;

    public int width = 190, depth = 165, blend = 25, gateX = 95;
    /** name -> x0, z0, x1, z1 (end exclusive) in plan coordinates. */
    public final Map<String, int[]> zones = new LinkedHashMap<>();
    public final Map<String, int[]> plots = new LinkedHashMap<>();
    /** stage -> pieces laid in that order. */
    public final Map<String, List<String>> stages = new LinkedHashMap<>();
    /**
     * building stage -> where the vehicle terminal puts what it builds: x0, z0, x1, z1 (inclusive), the way the nose
     * points (dx, dz), the most height that fits in tenths of a block (0: open sky), the kind (1 hall bay, 0 outside).
     */
    public final Map<String, List<int[]>> spots = new LinkedHashMap<>();
    /** The buildings offered on the situation table, in menu order. */
    public final List<Building> buildings = new ArrayList<>();

    /** A building: its stage id, its name (lang key fob.modernarms.building.NAME), what must stand first, its cost. */
    public record Building(String id, String name, List<String> requires, Map<String, Integer> cost, boolean planned,
                           String level) {}

    /**
     * What a vehicle terminal builds where it stands: its stages (lowest first), the kind of vehicle, its area (one or
     * more rectangles x0, z0, x1, z1 inclusive) and extra buildings whose places it fills too, once they stand.
     */
    public record Facility(String id, List<String> stages, String kind, int[] area, List<String> extras) {
        public boolean contains(int px, int pz) {
            for (int i = 0; i + 3 < area.length; i += 4)
                if (px >= area[i] && px <= area[i + 2] && pz >= area[i + 1] && pz <= area[i + 3]) return true;
            return false;
        }
    }

    public final Map<String, Facility> facilities = new LinkedHashMap<>();
    /** What a place of the base does for what stands in it (repair, fuel, arm, heal), once its stage is built. */
    public record Service(String stage, List<String> does, int[] area) {}

    public final List<Service> services = new ArrayList<>();

    /** A guard post: where a soldier on guard stands (plan x, y, z), once its stage is built; kind ecp or tower. */
    public record Post(String id, String stage, String kind, int[] pos) {}

    /** A place of life in the base (FobLife): a bed, a seat, a workbench, a firing point, a place in the ranks. */
    public record LifeSpot(String stage, int[] pos, int[] look) {}

    /** beds, seats, work, range, muster. */
    public final Map<String, List<LifeSpot>> life = new HashMap<>();

    public final List<Post> posts = new ArrayList<>();
    /** The entry control point: the post of the drop arm and a leaf of the main gate (plan x, y, z), how far it looks. */
    public int[] ecpBarrier, ecpGate;
    public int ecpWatch = 32;

    /** A floodlight mast: plan x, z, the way its lamp points, the stage whose ground it stands on. */
    public record Mast(String id, String stage, int x, int z, String facing) {}

    /** The power supply: its stage, the generator sets (plan x, y, z), the floodlight masts. */
    public String powerStage = "power_1";
    public final List<int[]> generators = new ArrayList<>();
    public final List<Mast> masts = new ArrayList<>();

    /** The refinery: its stage, its feed chests and the tops of its flare stacks (plan x, y, z). */
    public String fuelStage = "refinery_1";
    public final List<int[]> fuelFeeds = new ArrayList<>();
    public final List<int[]> fuelFlares = new ArrayList<>();

    /** The ammunition factory: its stage, its raw material chests and the top of its chimney (plan x, y, z). */
    public String factoryStage = "factory_1";
    public final List<int[]> factoryFeeds = new ArrayList<>();
    /** A base defence post: its pad (plan x, y, z of the gun's foot) and the side it faces (dx, dz). */
    public record Defense(String id, String stage, String type, int[] pos, int[] out) {}
    public final List<Defense> defenses = new ArrayList<>();
    public int[] factoryStack;

    /** The alarm: the siren (plan x, y, z), the rotating lights on the gates, the battle stations beyond the guard posts. */
    public int[] siren;
    public final List<int[]> alarmLights = new ArrayList<>();
    public final List<int[]> stations = new ArrayList<>();
    /** The back gate: the drive of the gate the guard on the back post works. */
    public int[] backGate;

    /** Stages a base founded now has from the start (retrofits that bring older bases up to date). */
    public final List<String> withFound = new ArrayList<>();

    public Building building(String id) {
        for (Building b : buildings) if (b.id().equals(id)) return b;
        return null;
    }

    public static synchronized FobPlan get(MinecraftServer server) {
        if (cached != null) return cached;
        FobPlan p = new FobPlan();
        var res = server.getResourceManager().getResource(ModernArms.id("fob/plan.json"));
        if (res.isPresent()) {
            try (var in = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
                JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
                p.width = o.getAsJsonArray("size").get(0).getAsInt();
                p.depth = o.getAsJsonArray("size").get(1).getAsInt();
                p.blend = o.get("blend").getAsInt();
                p.gateX = o.getAsJsonArray("gate").get(0).getAsInt();
                for (var e : o.getAsJsonObject("zones").entrySet()) p.zones.put(e.getKey(), ints(e.getValue().getAsJsonArray()));
                for (var e : o.getAsJsonObject("plots").entrySet()) p.plots.put(e.getKey(), ints(e.getValue().getAsJsonArray()));
                for (var e : o.getAsJsonObject("stages").entrySet()) {
                    List<String> l = new ArrayList<>();
                    e.getValue().getAsJsonArray().forEach(j -> l.add(j.getAsString()));
                    p.stages.put(e.getKey(), l);
                }
                if (o.has("spots")) for (var e : o.getAsJsonObject("spots").entrySet()) {
                    List<int[]> l = new ArrayList<>();
                    e.getValue().getAsJsonArray().forEach(j -> l.add(ints(j.getAsJsonArray())));
                    p.spots.put(e.getKey(), l);
                }
                if (o.has("services")) for (var el : o.getAsJsonArray("services")) {
                    JsonObject sv = el.getAsJsonObject();
                    List<String> does = new ArrayList<>();
                    sv.getAsJsonArray("does").forEach(j -> does.add(j.getAsString()));
                    p.services.add(new Service(sv.get("stage").getAsString(), does, ints(sv.getAsJsonArray("area"))));
                }
                if (o.has("life")) for (var e : o.getAsJsonObject("life").entrySet()) {
                    List<LifeSpot> l = new ArrayList<>();
                    for (var el : e.getValue().getAsJsonArray()) {
                        JsonObject sp = el.getAsJsonObject();
                        int[] pos = ints(sp.getAsJsonArray("pos"));
                        l.add(new LifeSpot(sp.get("stage").getAsString(), pos, sp.has("look") ? ints(sp.getAsJsonArray("look")) : pos));
                    }
                    p.life.put(e.getKey(), l);
                }
                if (o.has("posts")) for (var el : o.getAsJsonArray("posts")) {
                    JsonObject po = el.getAsJsonObject();
                    p.posts.add(new Post(po.get("id").getAsString(), po.get("stage").getAsString(),
                            po.get("kind").getAsString(), ints(po.getAsJsonArray("pos"))));
                }
                if (o.has("ecp")) {
                    JsonObject e = o.getAsJsonObject("ecp");
                    p.ecpBarrier = ints(e.getAsJsonArray("barrier"));
                    p.ecpGate = ints(e.getAsJsonArray("gate"));
                    p.ecpWatch = e.get("watch").getAsInt();
                }
                if (o.has("power")) {
                    JsonObject pw = o.getAsJsonObject("power");
                    p.powerStage = pw.get("stage").getAsString();
                    pw.getAsJsonArray("generators").forEach(j -> p.generators.add(ints(j.getAsJsonArray())));
                    for (var el : pw.getAsJsonArray("masts")) {
                        JsonObject m = el.getAsJsonObject();
                        int[] xz = ints(m.getAsJsonArray("pos"));
                        p.masts.add(new Mast(m.get("id").getAsString(), m.get("stage").getAsString(), xz[0], xz[1],
                                m.get("facing").getAsString()));
                    }
                }
                if (o.has("fuel")) {
                    JsonObject fu = o.getAsJsonObject("fuel");
                    p.fuelStage = fu.get("stage").getAsString();
                    fu.getAsJsonArray("feeds").forEach(j -> p.fuelFeeds.add(ints(j.getAsJsonArray())));
                    fu.getAsJsonArray("flares").forEach(j -> p.fuelFlares.add(ints(j.getAsJsonArray())));
                }
                if (o.has("factory")) {
                    JsonObject fa = o.getAsJsonObject("factory");
                    p.factoryStage = fa.get("stage").getAsString();
                    fa.getAsJsonArray("feeds").forEach(j -> p.factoryFeeds.add(ints(j.getAsJsonArray())));
                    p.factoryStack = ints(fa.getAsJsonArray("stack"));
                }
                if (o.has("defenses")) for (var j : o.getAsJsonArray("defenses")) {
                    JsonObject df = j.getAsJsonObject();
                    p.defenses.add(new Defense(df.get("id").getAsString(), df.get("stage").getAsString(), df.get("type").getAsString(),
                            ints(df.getAsJsonArray("pos")), ints(df.getAsJsonArray("out"))));
                }
                if (o.has("alarm")) {
                    JsonObject al = o.getAsJsonObject("alarm");
                    p.siren = ints(al.getAsJsonArray("siren"));
                    al.getAsJsonArray("lights").forEach(j -> p.alarmLights.add(ints(j.getAsJsonArray())));
                    al.getAsJsonArray("stations").forEach(j -> p.stations.add(ints(j.getAsJsonArray())));
                }
                if (o.has("back_gate")) p.backGate = ints(o.getAsJsonArray("back_gate"));
                if (o.has("with_found")) o.getAsJsonArray("with_found").forEach(j -> p.withFound.add(j.getAsString()));
                if (o.has("buildings")) for (var el : o.getAsJsonArray("buildings")) {
                    JsonObject b = el.getAsJsonObject();
                    List<String> req = new ArrayList<>();
                    b.getAsJsonArray("requires").forEach(j -> req.add(j.getAsString()));
                    Map<String, Integer> cost = new LinkedHashMap<>();
                    for (var c : b.getAsJsonObject("cost").entrySet()) cost.put(c.getKey(), c.getValue().getAsInt());
                    p.buildings.add(new Building(b.get("id").getAsString(), b.get("name").getAsString(), req, cost,
                            b.has("planned") && b.get("planned").getAsBoolean(), b.has("level") ? b.get("level").getAsString() : ""));
                }
                if (o.has("facilities")) for (var e : o.getAsJsonObject("facilities").entrySet()) {
                    JsonObject f = e.getValue().getAsJsonObject();
                    List<String> st = new ArrayList<>();
                    f.getAsJsonArray("stages").forEach(j -> st.add(j.getAsString()));
                    List<String> ex = new ArrayList<>();
                    if (f.has("extras")) f.getAsJsonArray("extras").forEach(j -> ex.add(j.getAsString()));
                    p.facilities.put(e.getKey(), new Facility(e.getKey(), st, f.get("kind").getAsString(),
                            ints(f.getAsJsonArray("area")), ex));
                }
            } catch (Exception e) {
                ModernArms.LOGGER.error("FOB plan unreadable", e);
            }
        } else {
            ModernArms.LOGGER.error("FOB plan missing");
        }
        cached = p;
        return p;
    }

    private static int[] ints(com.google.gson.JsonArray a) {
        int[] r = new int[a.size()];
        for (int i = 0; i < r.length; i++) r[i] = a.get(i).getAsInt();
        return r;
    }
}
