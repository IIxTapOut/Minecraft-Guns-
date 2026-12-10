package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.map.MapMarker;
import de.modernarms.registry.ModBlocks;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Outposts (Außenposten): small fortified posts of their own, away from the base, built with the outpost planner.
 * Each has two vehicle halls (repair, fuel and ammunition for what stands in them), a helicopter pad (the same for
 * helicopters), a barracks (room for two more soldiers) and a supply yard: every few minutes the outposts send diesel
 * and ammunition to the base. They show on the military map, and the map leads the way to them. An outpost works
 * while its radio stands; with the radio broken it is lost until one is put back in its place.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Outposts {
    private Outposts() {}

    // ------------------------------------------------------------------ the plan (must match tools/gen_fob.py)

    public static final String PIECE = "outpost_1";
    public static final int OW = 64, OD = 56, GATE_X = 32;
    /** Where the player stands when surveying: just outside the entrance. */
    static final int STAND_Z = -3;
    /** Blocks over which the levelled ground runs out into the land round it. */
    static final int BLEND = 8;
    static final int[][] HALLS = {{4, 11, 19, 23}, {4, 27, 19, 39}};
    static final int[] PAD = {42, 8, 56, 22};
    public static final int[] RADIO = {56, 0, 42};
    /** The MG posts: beside the entrance on a raised pad, on the watchtower's platform (plan points, facing out). */
    static final double[][] MG = {{40.5, 3, 5.5, 0, -1}, {57.75, 6, 49.75, 0, 1}};
    /** Where the two guards stand. */
    static final int[][] GUARDS = {{27, 0, 4}, {52, 0, 50}};
    /** Inside the barracks (the aid corner heals all of it); where one comes back in after dying. */
    static final int[] BARRACKS_IN = {41, 32, 57, 43};
    static final int[] SPAWN = {42, 0, 37};

    // ------------------------------------------------------------------ rules

    /** Least distance from the base and from another outpost, most from the base (blocks, centre to centre). */
    public static final double FROM_BASE = 300, APART = 200, MAX_FROM_BASE = 4000;
    /** Ticks between two supply runs; what one outpost sends each run (litres, ammunition points). */
    public static final int SUPPLY_TICKS = 6000;
    public static final double FUEL = 150, AMMO = 60;

    /** What an outpost sends each run, set at its radio: litres of diesel and ammunition points. */
    public enum Focus {
        BALANCED(150, 60), FUEL(250, 20), AMMO(50, 100);

        public final double fuel, ammo;

        Focus(double fuel, double ammo) {
            this.fuel = fuel;
            this.ammo = ammo;
        }
    }
    /** More soldiers the player may have per working outpost (its barracks). */
    public static final int SOLDIERS = 2;
    /** What an outpost costs (besides the planner). */
    public static final Map<String, Integer> COST = new LinkedHashMap<>();

    static {
        COST.put("minecraft:cobblestone", 384);
        COST.put("minecraft:iron_ingot", 64);
        COST.put("minecraft:oak_planks", 96);
        COST.put("minecraft:glass", 16);
        COST.put("minecraft:redstone", 8);
    }

    private static final int TERRAFORM_PER_TICK = 48, BLOCKS_PER_TICK = 2500, PREVIEW_TICKS = 1200;
    private static final double MAX_WATER = 0.2;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    // ------------------------------------------------------------------ data

    public enum State { LEVELLING, BUILDING, WORKING, LOST }

    public static final class Outpost {
        public int id;
        /** Compass direction from the base ("n", "ne" ...) and the number among the outposts there (names). */
        public String dir = "n";
        public int number = 1;
        public BlockPos origin = BlockPos.ZERO;
        public Rotation rot = Rotation.NONE;
        public int baseY;
        public State state = State.LEVELLING;
        public UUID owner;
        public int cursor;
        public int[] ground = new int[0];
        public double fuelSent, ammoSent;
        public int runs;
        public Focus focus = Focus.BALANCED;
        /** Garrison: whether it was ever manned; since when it has been short of guards; posts put up, missing since. */
        public boolean manned;
        public long guardsShort;
        public int postsPut;
        public long[] postMissing = new long[MG.length];

        /** Plan point to world, with fractions (where entities stand). */
        public net.minecraft.world.phys.Vec3 worldVec(double px, double py, double pz) {
            BlockPos a = world(0, 0, 0), bx = world(1, 0, 0), bz = world(0, 0, 1);
            double ux = px - 0.5, uz = pz - 0.5;
            return new net.minecraft.world.phys.Vec3(a.getX() + 0.5 + (bx.getX() - a.getX()) * ux + (bz.getX() - a.getX()) * uz,
                    baseY + 1 + py, a.getZ() + 0.5 + (bx.getZ() - a.getZ()) * ux + (bz.getZ() - a.getZ()) * uz);
        }

        /** The heading (degrees) of a direction in the plan. */
        public float yaw(double ox, double oz) {
            BlockPos a = world(0, 0, 0), bx = world(1, 0, 0), bz = world(0, 0, 1);
            double dx = (bx.getX() - a.getX()) * ox + (bz.getX() - a.getX()) * oz, dz = (bx.getZ() - a.getZ()) * ox + (bz.getZ() - a.getZ()) * oz;
            return (float) Math.toDegrees(Math.atan2(-dx, dz));
        }

        /** The whole outpost as a box, from below its ground to above the tower. */
        public AABB area() {
            return box(this, new int[]{0, 0, OW - 1, OD - 1}).expandTowards(0, 4, 0);
        }

        /** Plan point to world. */
        public BlockPos world(int px, int py, int pz) {
            return new BlockPos(FobManager.wx(origin, rot, px, pz), baseY + 1 + py, FobManager.wz(origin, rot, px, pz));
        }

        public BlockPos centre() {
            return world(OW / 2, -1, OD / 2);
        }

        public BlockPos radio() {
            return world(RADIO[0], RADIO[1], RADIO[2]);
        }

        /** The name as a translation with its number ("Außenposten Nord", "Außenposten Nord 2"). */
        public MutableComponent name() {
            return Component.translatable("outpost.modernarms.name." + dir, number > 1 ? " " + number : "");
        }

        /** The name for the map: key|suffix, put together by the client. */
        public String label() {
            return "outpost.modernarms.name." + dir + "|" + (number > 1 ? " " + number : "");
        }

        public boolean works() {
            return state == State.WORKING;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            t.putString("dir", dir);
            t.putInt("number", number);
            t.putLong("origin", origin.asLong());
            t.putInt("rot", rot.ordinal());
            t.putInt("baseY", baseY);
            t.putInt("state", state.ordinal());
            if (owner != null) t.putUUID("owner", owner);
            t.putInt("cursor", cursor);
            t.putIntArray("ground", ground);
            t.putDouble("fuelSent", fuelSent);
            t.putDouble("ammoSent", ammoSent);
            t.putInt("runs", runs);
            t.putInt("focus", focus.ordinal());
            t.putBoolean("manned", manned);
            t.putLong("guardsShort", guardsShort);
            t.putInt("postsPut", postsPut);
            t.putLongArray("postMissing", postMissing);
            return t;
        }

        static Outpost load(CompoundTag t) {
            Outpost o = new Outpost();
            o.id = t.getInt("id");
            o.dir = t.getString("dir");
            o.number = Math.max(1, t.getInt("number"));
            o.origin = BlockPos.of(t.getLong("origin"));
            o.rot = Rotation.values()[Mth.clamp(t.getInt("rot"), 0, 3)];
            o.baseY = t.getInt("baseY");
            o.state = State.values()[Mth.clamp(t.getInt("state"), 0, State.values().length - 1)];
            if (t.hasUUID("owner")) o.owner = t.getUUID("owner");
            o.cursor = t.getInt("cursor");
            o.ground = t.getIntArray("ground");
            o.fuelSent = t.getDouble("fuelSent");
            o.ammoSent = t.getDouble("ammoSent");
            o.runs = t.getInt("runs");
            o.focus = Focus.values()[Mth.clamp(t.getInt("focus"), 0, Focus.values().length - 1)];
            o.manned = t.getBoolean("manned");
            o.guardsShort = t.getLong("guardsShort");
            o.postsPut = t.getInt("postsPut");
            long[] pm = t.getLongArray("postMissing");
            if (pm.length == MG.length) o.postMissing = pm;
            return o;
        }
    }

    public static final class Data extends SavedData {
        public final List<Outpost> list = new ArrayList<>();
        int nextId = 1;
        /** Game time of the next supply run. */
        long nextRun;

        static Data load(CompoundTag t, HolderLookup.Provider reg) {
            Data d = new Data();
            for (Tag e : t.getList("outposts", Tag.TAG_COMPOUND)) d.list.add(Outpost.load((CompoundTag) e));
            d.nextId = Math.max(1, t.getInt("nextId"));
            d.nextRun = t.getLong("nextRun");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
            ListTag l = new ListTag();
            for (Outpost o : list) l.add(o.save());
            t.put("outposts", l);
            t.putInt("nextId", nextId);
            t.putLong("nextRun", nextRun);
            return t;
        }
    }

    public static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), "modernarms_outposts");
    }

    public static List<Outpost> all(ServerLevel level) {
        return data(level).list;
    }

    /** Outposts that work (radio standing, built). */
    public static int working(ServerLevel level) {
        int n = 0;
        for (Outpost o : all(level)) if (o.works()) n++;
        return n;
    }

    @Nullable
    public static Outpost at(ServerLevel level, BlockPos pos) {
        for (Outpost o : all(level)) {
            BlockPos c = o.centre();
            if (Math.abs(c.getX() - pos.getX()) <= OW && Math.abs(c.getZ() - pos.getZ()) <= OW) return o;
        }
        return null;
    }

    @Nullable
    public static Outpost byId(ServerLevel level, int id) {
        for (Outpost o : all(level)) if (o.id == id) return o;
        return null;
    }

    /** The working outpost whose ground (and NEAR blocks round it) holds this point. */
    @Nullable
    public static Outpost working(ServerLevel level, BlockPos pos, double near) {
        for (Outpost o : all(level)) if (o.works() && o.area().inflate(near, 8, near).contains(net.minecraft.world.phys.Vec3.atCenterOf(pos))) return o;
        return null;
    }

    /** Where the base is on the map: the middle of its command post. */
    @Nullable
    public static BlockPos baseCentre(ServerLevel level) {
        FobManager.Data d = FobManager.data(level);
        if (!d.founded) return null;
        int[] hq = FobPlan.get(level.getServer()).plots.getOrDefault("hq", new int[]{101, 40, 125, 58});
        return FobManager.world(level, (hq[0] + hq[2]) / 2, -1, (hq[1] + hq[3]) / 2);
    }

    // ------------------------------------------------------------------ the planner

    /** A survey waiting for the second right-click. */
    private record Preview(BlockPos origin, Rotation rot, int baseY, int[] ground, double water, int spread, long until) {}

    private static final Map<UUID, Preview> PREVIEWS = new HashMap<>();

    static BlockPos originFor(BlockPos stand, Rotation rot) {
        BlockPos o = new BlockPos(stand.getX(), 0, stand.getZ());
        return new BlockPos(stand.getX() - (FobManager.wx(o, rot, GATE_X, STAND_Z) - stand.getX()), 0,
                stand.getZ() - (FobManager.wz(o, rot, GATE_X, STAND_Z) - stand.getZ()));
    }

    /** Why an outpost cannot go here (a message), or null if it can. */
    @Nullable
    public static Component unfit(ServerLevel level, BlockPos origin, Rotation rot) {
        if (level.dimension() != Level.OVERWORLD) return Component.translatable("message.modernarms.outpost.overworld");
        BlockPos base = baseCentre(level);
        if (base == null) return Component.translatable("message.modernarms.outpost.no_base");
        Data d = data(level);
        int count = 0;
        for (Outpost o : d.list) if (o.state != State.LOST) count++;
        if (count >= Config.OUTPOSTS.get()) return Component.translatable("message.modernarms.outpost.max", Config.OUTPOSTS.get());
        for (Outpost o : d.list)
            if (o.state == State.LEVELLING || o.state == State.BUILDING) return Component.translatable("message.modernarms.outpost.busy", o.name());
        Outpost probe = new Outpost();
        probe.origin = origin;
        probe.rot = rot;
        BlockPos c = probe.centre();
        double fromBase = Math.hypot(c.getX() - base.getX(), c.getZ() - base.getZ());
        if (fromBase < FROM_BASE) return Component.translatable("message.modernarms.outpost.near_base", Math.round(fromBase), Math.round(FROM_BASE));
        if (fromBase > MAX_FROM_BASE) return Component.translatable("message.modernarms.outpost.far", Math.round(fromBase), Math.round(MAX_FROM_BASE));
        for (Outpost o : d.list) {
            BlockPos oc = o.centre();
            double apart = Math.hypot(c.getX() - oc.getX(), c.getZ() - oc.getZ());
            if (apart < APART) return Component.translatable("message.modernarms.outpost.near_other", o.name(), Math.round(apart), Math.round(APART));
        }
        return null;
    }

    public static void plannerUsed(ServerPlayer p, boolean sneaking) {
        ServerLevel level = p.serverLevel();
        if (sneaking) {
            if (PREVIEWS.remove(p.getUUID()) != null) p.displayClientMessage(Component.translatable("message.modernarms.outpost.cancelled"), true);
            return;
        }
        Rotation rot = FobManager.rotationFor(p.getDirection());
        BlockPos origin = originFor(p.blockPosition(), rot);
        Component why = unfit(level, origin, rot);
        if (why != null) {
            p.displayClientMessage(why.copy().withStyle(ChatFormatting.RED), false);
            return;
        }
        Preview prev = PREVIEWS.get(p.getUUID());
        if (prev != null && prev.rot == rot && Math.abs(prev.origin.getX() - origin.getX()) <= 3
                && Math.abs(prev.origin.getZ() - origin.getZ()) <= 3 && level.getGameTime() <= prev.until) {
            if (prev.water > MAX_WATER) {
                p.displayClientMessage(Component.translatable("message.modernarms.outpost.water", Math.round(prev.water * 100))
                        .withStyle(ChatFormatting.RED), false);
                return;
            }
            if (!p.getAbilities().instabuild) {
                List<Component> missing = missing(p);
                if (!missing.isEmpty()) {
                    p.displayClientMessage(Component.translatable("message.modernarms.outpost.cost_missing",
                            joined(missing)).withStyle(ChatFormatting.RED), false);
                    return;
                }
                pay(p);
                p.getMainHandItem().shrink(1);
            }
            PREVIEWS.remove(p.getUUID());
            Outpost o = found(level, prev.origin, prev.rot, prev.baseY, prev.ground, p.getUUID());
            level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 0.8f);
            p.displayClientMessage(Component.translatable("message.modernarms.outpost.founding", o.name()).withStyle(ChatFormatting.GREEN), false);
            return;
        }
        int[] ground = survey(level, origin, rot);
        int baseY = median(level, origin, rot, ground);
        double water = waterShare(level, origin, rot, ground);
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int i = 0; i < ground.length; i++) {
            if (!inside(i)) continue;
            lo = Math.min(lo, ground[i]);
            hi = Math.max(hi, ground[i]);
        }
        PREVIEWS.put(p.getUUID(), new Preview(origin, rot, baseY, ground, water, hi - lo, level.getGameTime() + PREVIEW_TICKS));
        List<Component> cost = new ArrayList<>();
        cost().forEach((id, n) -> cost.add(Component.literal(n + "× ").append(item(id).getDescription())));
        p.displayClientMessage(Component.translatable("message.modernarms.outpost.surveyed", baseY, hi - lo, Math.round(water * 100),
                joined(cost)).withStyle(water > MAX_WATER ? ChatFormatting.RED : ChatFormatting.GOLD), false);
    }

    /** The cost as it is now, with the build cost multiplier. */
    public static Map<String, Integer> cost() {
        Map<String, Integer> m = new LinkedHashMap<>();
        COST.forEach((id, n) -> {
            int k = de.modernarms.Config.scaled(n, de.modernarms.Config.BUILD_COST.get());
            if (k > 0) m.put(id, k);
        });
        return m;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
    }

    private static Component joined(List<Component> parts) {
        MutableComponent c = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) c.append(", ");
            c.append(parts.get(i));
        }
        return c;
    }

    private static List<Component> missing(ServerPlayer p) {
        List<Component> out = new ArrayList<>();
        cost().forEach((id, n) -> {
            Item it = item(id);
            int have = p.getInventory().countItem(it);
            if (have < n) out.add(Component.literal((n - have) + "× ").append(it.getDescription()));
        });
        return out;
    }

    private static void pay(ServerPlayer p) {
        cost().forEach((id, n) -> {
            Item it = item(id);
            int left = n;
            for (ItemStack st : p.getInventory().items) {
                if (left <= 0) break;
                if (!st.is(it)) continue;
                int k = Math.min(left, st.getCount());
                st.shrink(k);
                left -= k;
            }
        });
    }

    // ------------------------------------------------------------------ survey and levelling

    private static int gw() {
        return OW + 2 * BLEND;
    }

    private static int gh() {
        return OD + 2 * BLEND;
    }

    private static int px(int i) {
        return i % gw() - BLEND;
    }

    private static int pz(int i) {
        return i / gw() - BLEND;
    }

    private static boolean inside(int i) {
        int x = px(i), z = pz(i);
        return x >= 0 && x < OW && z >= 0 && z < OD;
    }

    /** Ground height of every column of the site and its margin (the top of the real ground, under trees and water). */
    static int[] survey(ServerLevel level, BlockPos origin, Rotation rot) {
        int[] g = new int[gw() * gh()];
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < g.length; i++) {
            int x = FobManager.wx(origin, rot, px(i), pz(i)), z = FobManager.wz(origin, rot, px(i), pz(i));
            level.getChunk(x >> 4, z >> 4); // the whole site loaded (and generated), not only where the player stands
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            while (y > level.getMinBuildHeight() && FobManager.notGround(level.getBlockState(m.set(x, y, z)))) y--;
            g[i] = y;
        }
        return g;
    }

    private static int median(ServerLevel level, BlockPos origin, Rotation rot, int[] ground) {
        List<Integer> in = new ArrayList<>();
        for (int i = 0; i < ground.length; i++) if (inside(i)) in.add(ground[i]);
        in.sort(Integer::compare);
        return in.isEmpty() ? level.getSeaLevel() : in.get(in.size() / 2);
    }

    private static double waterShare(ServerLevel level, BlockPos origin, Rotation rot, int[] ground) {
        int wet = 0, all = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < ground.length; i++) {
            if (!inside(i)) continue;
            all++;
            int x = FobManager.wx(origin, rot, px(i), pz(i)), z = FobManager.wz(origin, rot, px(i), pz(i));
            if (!level.getBlockState(m.set(x, ground[i] + 1, z)).getFluidState().isEmpty()) wet++;
        }
        return all == 0 ? 0 : wet / (double) all;
    }

    /** Starts an outpost: levelled, then built, column by column and block by block over the next ticks. */
    public static Outpost found(ServerLevel level, BlockPos origin, Rotation rot, int baseY, int[] ground, @Nullable UUID owner) {
        Data d = data(level);
        Outpost o = new Outpost();
        o.id = d.nextId++;
        o.origin = origin;
        o.rot = rot;
        o.baseY = baseY;
        o.ground = ground;
        o.owner = owner;
        if (owner != null) de.modernarms.record.Achievements.award(level.getServer().getPlayerList().getPlayer(owner), "outpost_built");
        BlockPos base = baseCentre(level), c = o.centre();
        o.dir = base == null ? "n" : direction(c.getX() - base.getX(), c.getZ() - base.getZ());
        for (Outpost other : d.list) if (other.dir.equals(o.dir)) o.number = Math.max(o.number, other.number + 1);
        d.list.add(o);
        d.setDirty();
        return o;
    }

    /** Eight-way compass direction of an offset (z grows to the south). */
    public static String direction(double dx, double dz) {
        double a = Math.toDegrees(Math.atan2(dx, -dz)); // 0 north, 90 east
        String[] dirs = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        return dirs[Math.floorMod((int) Math.round(a / 45.0), 8)];
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    /** Levels a few columns: the site flat at baseY, the margin running out into the land; trees and water cleared. */
    private static void terraform(ServerLevel level, Outpost o) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int n = o.ground.length;
        for (int k = 0; k < TERRAFORM_PER_TICK && o.cursor < n; k++, o.cursor++) {
            int i = o.cursor, px = px(i), pz = pz(i);
            int dx = Math.max(Math.max(-px, 0), px - (OW - 1)), dz = Math.max(Math.max(-pz, 0), pz - (OD - 1));
            int dist = Math.max(dx, dz);
            int g = o.ground[i];
            int h = dist == 0 ? o.baseY : Math.round(Mth.lerp(smooth(dist / (float) (BLEND + 1)), o.baseY, g));
            int x = FobManager.wx(o.origin, o.rot, px, pz), z = FobManager.wz(o.origin, o.rot, px, pz);
            int top = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), h + (dist == 0 ? 12 : 2));
            for (int y = Math.min(g, h) + 1; y <= h; y++) level.setBlock(m.set(x, y, z), y == h ? Blocks.GRASS_BLOCK.defaultBlockState()
                    : Blocks.DIRT.defaultBlockState(), FLAGS);
            if (g > h || level.getBlockState(m.set(x, h, z)).isAir()) level.setBlock(m.set(x, h, z), Blocks.GRASS_BLOCK.defaultBlockState(), FLAGS);
            for (int y = h + 1; y <= top; y++) {
                BlockState s = level.getBlockState(m.set(x, y, z));
                if (!s.isAir()) level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
        if (o.cursor >= n) {
            o.state = State.BUILDING;
            o.cursor = 0;
        }
    }

    /** Lays a share of the outpost's blocks. */
    private static void build(ServerLevel level, Outpost o) {
        FobPiece piece = FobPiece.get(level.getServer(), PIECE);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int n = piece.size();
        for (int k = 0; k < BLOCKS_PER_TICK && o.cursor < n; k++, o.cursor++) {
            int b = o.cursor * 4;
            int px = piece.blocks[b], py = piece.blocks[b + 1], pz = piece.blocks[b + 2];
            BlockState s = piece.palette[piece.blocks[b + 3]].rotate(o.rot);
            m.set(FobManager.wx(o.origin, o.rot, px, pz), o.baseY + 1 + py, FobManager.wz(o.origin, o.rot, px, pz));
            level.setBlock(m, s, FLAGS);
            CompoundTag tag = piece.nbt.get(o.cursor);
            if (tag != null) {
                var be = level.getBlockEntity(m);
                if (be != null) {
                    be.loadWithComponents(tag, level.registryAccess());
                    be.setChanged();
                    level.sendBlockUpdated(m, s, s, Block.UPDATE_CLIENTS);
                }
            }
        }
        if (o.cursor >= n) {
            o.state = State.WORKING;
            o.cursor = 0;
            o.ground = new int[0];
            ServerPlayer p = o.owner == null ? null : level.getServer().getPlayerList().getPlayer(o.owner);
            if (p != null) {
                p.displayClientMessage(Component.translatable("message.modernarms.outpost.built", o.name()).withStyle(ChatFormatting.GREEN), false);
                level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 0.9f);
            }
            Data d = data(level);
            if (d.nextRun <= level.getGameTime()) d.nextRun = level.getGameTime() + SUPPLY_TICKS;
        }
    }

    /** Builds a whole outpost at once (the tests and scenes). */
    public static Outpost buildNow(ServerLevel level, BlockPos stand, Rotation rot) {
        BlockPos origin = originFor(stand, rot);
        int[] ground = survey(level, origin, rot);
        Outpost o = found(level, origin, rot, median(level, origin, rot, ground), ground, null);
        while (o.state == State.LEVELLING) terraform(level, o);
        while (o.state == State.BUILDING) build(level, o);
        data(level).setDirty();
        return o;
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        ServerLevel level = e.getServer().overworld();
        long now = level.getGameTime();
        // the survey outline for whoever has one open
        if (now % 10 == 0 && !PREVIEWS.isEmpty()) {
            PREVIEWS.entrySet().removeIf(en -> {
                ServerPlayer p = e.getServer().getPlayerList().getPlayer(en.getKey());
                if (p == null || now > en.getValue().until) return true;
                outline(level, p, en.getValue());
                return false;
            });
        }
        Data d = data(level);
        if (d.list.isEmpty()) return;
        boolean dirty = false;
        for (Outpost o : d.list) {
            if (o.state == State.LEVELLING) {
                terraform(level, o);
                dirty = true;
            } else if (o.state == State.BUILDING) {
                build(level, o);
                dirty = true;
            }
            if ((o.state == State.LEVELLING || o.state == State.BUILDING) && now % 20 == 0 && o.owner != null) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(o.owner);
                if (p != null) {
                    int pct = o.state == State.LEVELLING ? o.cursor * 100 / Math.max(1, o.ground.length)
                            : o.cursor * 100 / Math.max(1, FobPiece.get(level.getServer(), PIECE).size());
                    p.displayClientMessage(Component.translatable(o.state == State.LEVELLING ? "message.modernarms.outpost.levelling"
                            : "message.modernarms.outpost.building", o.name(), pct).withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
        if (now % 20 == 0) dirty |= checkRadios(level, d);
        if (now % FobServices.INTERVAL == 0) serve(level, d);
        if (now % OutpostGarrison.CHECK == 0 && Config.OUTPOST_DEFENSE.get()) dirty |= OutpostGarrison.tick(level, d, now);
        if (now >= d.nextRun && d.nextRun > 0) {
            supplyRun(level, d);
            d.nextRun = now + SUPPLY_TICKS;
            dirty = true;
        }
        if (dirty) d.setDirty();
    }

    /** A loaded outpost whose radio is gone is lost; one whose radio is back works again. */
    public static boolean checkRadios(ServerLevel level, Data d) {
        boolean changed = false;
        for (Outpost o : d.list) {
            if (o.state != State.WORKING && o.state != State.LOST) continue;
            BlockPos r = o.radio();
            if (!level.isLoaded(r)) continue;
            boolean stands = level.getBlockState(r).is(ModBlocks.OUTPOST_RADIO.get());
            if (o.state == State.WORKING && !stands) {
                o.state = State.LOST;
                tell(level, Component.translatable("message.modernarms.outpost.lost", o.name()).withStyle(ChatFormatting.RED));
                changed = true;
            } else if (o.state == State.LOST && stands) {
                o.state = State.WORKING;
                tell(level, Component.translatable("message.modernarms.outpost.back", o.name()).withStyle(ChatFormatting.GREEN));
                changed = true;
            }
        }
        return changed;
    }

    private static void tell(ServerLevel level, Component msg) {
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) RadioCalls.say(p, msg, RadioCalls.Kind.INFO);
    }

    /** Repairs, fuel and ammunition in the halls; the same for helicopters on the pad (out of the base's stock). */
    public static void serve(ServerLevel level, Data d) {
        for (Outpost o : d.list) {
            if (!o.works() || !level.isLoaded(o.centre())) continue;
            List<int[]> places = new ArrayList<>();
            for (int[] h : HALLS) places.add(new int[]{h[0] + 1, h[1] + 1, h[2] - 1, h[3] - 1});
            places.add(PAD);
            FobServices.heal(level, box(o, BARRACKS_IN), 0);
            for (int[] r : places) {
                for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, box(o, r), x -> x.isAlive() && !x.foreign()))
                    FobServices.service(v, List.of("repair", "fuel", "arm"));
            }
        }
    }

    /** A plan rectangle of an outpost as a box in the world, ten blocks high. */
    public static AABB box(Outpost o, int[] r) {
        BlockPos a = o.world(r[0], -1, r[1]), b = o.world(r[2], 10, r[3]);
        return new AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, b.getY(), Math.max(a.getZ(), b.getZ()) + 1);
    }

    /** The halls of an outpost (inside, as boxes): for the tests. */
    public static List<AABB> halls(Outpost o) {
        List<AABB> out = new ArrayList<>();
        for (int[] h : HALLS) out.add(box(o, new int[]{h[0] + 1, h[1] + 1, h[2] - 1, h[3] - 1}));
        return out;
    }

    /**
     * The supply run: every working outpost sends its share of diesel and ammunition to the base (what the base has
     * room for). Public for the tests. Returns {litres, points} that came in.
     */
    public static double[] supplyRun(ServerLevel level, Data d) {
        if (!Config.OUTPOST_SUPPLY.get() || !FobManager.data(level).founded) return new double[]{0, 0};
        double fuel = 0, ammo = 0;
        int from = 0;
        for (Outpost o : d.list) {
            if (!o.works()) continue;
            from++;
            double f = FobFuel.needed() ? FobFuel.put(level, o.focus.fuel) : 0;
            double a = FobAmmo.needed() ? FobAmmo.put(level, o.focus.ammo) : 0;
            o.fuelSent += f;
            o.ammoSent += a;
            o.runs++;
            fuel += f;
            ammo += a;
        }
        d.setDirty();
        if (from > 0 && (fuel >= 1 || ammo >= 1)) {
            BlockPos base = baseCentre(level);
            Component msg = Component.translatable("message.modernarms.outpost.delivery", from, Math.round(fuel), Math.round(ammo))
                    .withStyle(ChatFormatting.AQUA);
            for (ServerPlayer p : level.players())
                if (base != null && p.blockPosition().closerThan(base, 250)) RadioCalls.say(p, msg, RadioCalls.Kind.GOOD);
            if (base != null) level.playSound(null, base, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1f, 0.7f);
        }
        return new double[]{fuel, ammo};
    }

    /** Ticks until the next supply run (for the radio and the situation table). */
    public static long untilRun(ServerLevel level) {
        return Math.max(0, data(level).nextRun - level.getGameTime());
    }

    /** Particles along the edge of the surveyed ground, shown to the player who surveyed it. */
    private static void outline(ServerLevel level, ServerPlayer p, Preview pv) {
        for (int i = 0; i < 2 * (OW + OD); i += 2) {
            int px, pz;
            if (i < OW) { px = i; pz = 0; }
            else if (i < OW + OD) { px = OW - 1; pz = i - OW; }
            else if (i < 2 * OW + OD) { px = OW - 1 - (i - OW - OD); pz = OD - 1; }
            else { px = 0; pz = OD - 1 - (i - 2 * OW - OD); }
            int x = FobManager.wx(pv.origin, pv.rot, px, pz), z = FobManager.wz(pv.origin, pv.rot, px, pz);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            level.sendParticles(p, ParticleTypes.HAPPY_VILLAGER, true, x + 0.5, y + 0.4, z + 0.5, 1, 0, 0.2, 0, 0);
        }
        BlockPos e = new BlockPos(FobManager.wx(pv.origin, pv.rot, GATE_X, 0), pv.baseY + 1, FobManager.wz(pv.origin, pv.rot, GATE_X, 0));
        level.sendParticles(p, ParticleTypes.FLAME, true, e.getX() + 0.5, e.getY() + 1.5, e.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0);
    }

    // ------------------------------------------------------------------ the map

    /** The base and the outposts, for the military map (always, however far). */
    public static List<MapMarker> markers(ServerLevel level) {
        List<MapMarker> out = new ArrayList<>();
        BlockPos base = baseCentre(level);
        if (base != null) out.add(new MapMarker(MapMarker.Kind.HQ, base.getX(), base.getZ(), 0f, "map.modernarms.hq|"));
        for (Outpost o : all(level)) {
            BlockPos c = o.centre();
            MapMarker.Kind k = o.state == State.LOST ? MapMarker.Kind.OUTPOST_LOST
                    : o.works() ? MapMarker.Kind.OUTPOST : MapMarker.Kind.OUTPOST_BUILDING;
            out.add(new MapMarker(k, c.getX(), c.getZ(), 0f, o.label()));
        }
        return out;
    }

    /** For the tests: forgets every outpost. */
    public static void clear(ServerLevel level) {
        Data d = data(level);
        d.list.clear();
        d.nextRun = 0;
        d.setDirty();
        PREVIEWS.clear();
    }
}
