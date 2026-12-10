package de.modernarms.fob;

import de.modernarms.ModernArms;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.*;

/**
 * The player's forward operating base. Founding it surveys the ground under the master plan, levels the core zone
 * to one height and lets the ground run out into the terrain over {@link FobPlan#blend} blocks (hills cut back,
 * hollows filled, trees on the site felled), then lays the fence, the gate and the command post block by block.
 * The work runs a few hundred blocks per tick and is saved with the world, so quitting half way just resumes.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobManager {
    private static final String NAME = "modernarms_fob";
    /** Columns surveyed / levelled and blocks laid per tick. */
    private static final int SURVEY_PER_TICK = 600, COLUMNS_PER_TICK = 48, BLOCKS_PER_TICK = 500;
    /** More water than this in the core zone and the site is refused. */
    private static final double MAX_WATER = 0.15;
    private static final int PREVIEW_TICKS = 1200;
    /** Where the player stands when founding, in plan coordinates (just outside the gate). */
    private static final int STAND_Z = -4;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final Map<UUID, Job> PREVIEWS = new HashMap<>();

    private FobManager() {}

    // ------------------------------------------------------------------ saved state

    public static final class Data extends SavedData {
        boolean founded;
        BlockPos origin = BlockPos.ZERO;

        public boolean founded() {
            return founded;
        }
        Rotation rot = Rotation.NONE;
        int baseY;
        final Set<String> stages = new LinkedHashSet<>();
        final Set<String> levelled = new LinkedHashSet<>();
        @Nullable Job job;
        /** Game time from which the next attack on the base may come (0: not set yet). */
        long nextAttack;
        /** Floodlight masts put up so far (FobLights): a mast taken down is not put up again. */
        final Set<String> masts = new LinkedHashSet<>();
        /** Defence posts put up so far (FobDefense): one gone missing after that was destroyed and is rebuilt. */
        final Set<String> defenses = new LinkedHashSet<>();
        /** Litres of diesel in the tank farm (FobFuel); below 0: not filled yet (a base from before diesel). */
        double diesel = -1;
        /** Whether the generators already said that the diesel has run out (said once until there is some again). */
        boolean dryTold;
        /** Supply points in the ammunition store (FobAmmo); below 0: not filled yet (a base from before). */
        double ammo = -1;
        /** What the factory did last round (FobAmmo.State), for the situation table. */
        int factoryState;
        /** Gunpowder and metal the factory has taken out of its chests but not used up yet. */
        double powder, metal;
        /** Blocks of the base broken by blasts and shots, with what stood there (FobRepair). */
        final java.util.Map<BlockPos, BlockState> damage = new java.util.LinkedHashMap<>();

        static Data load(CompoundTag t, HolderLookup.Provider reg) {
            Data d = new Data();
            d.founded = t.getBoolean("founded");
            d.origin = BlockPos.of(t.getLong("origin"));
            d.rot = Rotation.values()[t.getInt("rot")];
            d.baseY = t.getInt("baseY");
            t.getList("stages", Tag.TAG_STRING).forEach(s -> d.stages.add(s.getAsString()));
            t.getList("levelled", Tag.TAG_STRING).forEach(s -> d.levelled.add(s.getAsString()));
            if (t.contains("job")) d.job = Job.load(t.getCompound("job"));
            d.nextAttack = t.getLong("nextAttack");
            t.getList("masts", Tag.TAG_STRING).forEach(x -> d.masts.add(x.getAsString()));
            t.getList("defenses", Tag.TAG_STRING).forEach(x -> d.defenses.add(x.getAsString()));
            d.diesel = t.contains("diesel") ? t.getDouble("diesel") : -1;
            d.dryTold = t.getBoolean("dryTold");
            d.ammo = t.contains("ammo") ? t.getDouble("ammo") : -1;
            d.factoryState = t.getInt("factoryState");
            d.powder = t.getDouble("powder");
            d.metal = t.getDouble("metal");
            var blocks = reg.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
            t.getList("damage", Tag.TAG_COMPOUND).forEach(x -> {
                CompoundTag c = (CompoundTag) x;
                d.damage.put(BlockPos.of(c.getLong("pos")), net.minecraft.nbt.NbtUtils.readBlockState(blocks, c.getCompound("state")));
            });
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
            t.putBoolean("founded", founded);
            t.putLong("origin", origin.asLong());
            t.putInt("rot", rot.ordinal());
            t.putInt("baseY", baseY);
            ListTag s = new ListTag();
            stages.forEach(x -> s.add(StringTag.valueOf(x)));
            t.put("stages", s);
            ListTag l = new ListTag();
            levelled.forEach(x -> l.add(StringTag.valueOf(x)));
            t.put("levelled", l);
            if (job != null) t.put("job", job.save());
            t.putLong("nextAttack", nextAttack);
            ListTag m = new ListTag();
            masts.forEach(x -> m.add(StringTag.valueOf(x)));
            t.put("masts", m);
            ListTag df = new ListTag();
            defenses.forEach(x -> df.add(StringTag.valueOf(x)));
            t.put("defenses", df);
            t.putDouble("diesel", diesel);
            t.putBoolean("dryTold", dryTold);
            t.putDouble("ammo", ammo);
            t.putInt("factoryState", factoryState);
            t.putDouble("powder", powder);
            t.putDouble("metal", metal);
            ListTag dm = new ListTag();
            damage.forEach((pos, st) -> {
                CompoundTag c = new CompoundTag();
                c.putLong("pos", pos.asLong());
                c.put("state", net.minecraft.nbt.NbtUtils.writeBlockState(st));
                dm.add(c);
            });
            t.put("damage", dm);
            return t;
        }
    }

    public static Data data(ServerLevel level) {
        ServerLevel ow = level.getServer().overworld();
        return ow.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), NAME);
    }

    // ------------------------------------------------------------------ a job: survey, level, build

    enum Phase { SURVEY, PREVIEW, TERRAFORM, BUILD, DONE }

    static final class Job {
        Phase phase = Phase.SURVEY;
        boolean found;
        UUID owner;
        BlockPos origin;
        Rotation rot;
        int baseY;
        String stage = "found";
        List<String> level = new ArrayList<>(), keep = new ArrayList<>();
        // survey grid in plan coordinates
        int gx0, gz0, gw, gh;
        int[] ground = new int[0], clear = new int[0], top = new int[0], sub = new int[0], deep = new int[0];
        byte[] water = new byte[0];
        /** A building bought on the situation table: laid in one go. */
        boolean instant;
        /** A later stage that levels more ground (the airfield): the base keeps its height. */
        boolean extend;
        int cursor;
        int piece, block;
        /** What was in the chests a rebuilt building replaced, and the containers it put up (not saved: a rebuild is instant). */
        final List<net.minecraft.world.item.ItemStack> salvage = new ArrayList<>();
        final List<BlockPos> containers = new ArrayList<>();
        BlockPos salvageAt;
        long expires;
        // report
        long cut, fill;
        int maxDiff;
        double waterShare;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("phase", phase.ordinal());
            t.putBoolean("found", found);
            if (owner != null) t.putUUID("owner", owner);
            t.putLong("origin", origin.asLong());
            t.putInt("rot", rot.ordinal());
            t.putInt("baseY", baseY);
            t.putString("stage", stage);
            t.putString("level", String.join(",", level));
            t.putString("keep", String.join(",", keep));
            t.putIntArray("grid", new int[]{gx0, gz0, gw, gh});
            t.putIntArray("ground", ground);
            t.putIntArray("clear", clear);
            t.putIntArray("top", top);
            t.putIntArray("sub", sub);
            t.putIntArray("deep", deep);
            t.putByteArray("water", water);
            t.putInt("cursor", cursor);
            t.putInt("piece", piece);
            t.putInt("block", block);
            t.putBoolean("instant", instant);
            t.putBoolean("extend", extend);
            return t;
        }

        static Job load(CompoundTag t) {
            Job j = new Job();
            j.phase = Phase.values()[t.getInt("phase")];
            j.found = t.getBoolean("found");
            if (t.hasUUID("owner")) j.owner = t.getUUID("owner");
            j.origin = BlockPos.of(t.getLong("origin"));
            j.rot = Rotation.values()[t.getInt("rot")];
            j.baseY = t.getInt("baseY");
            j.stage = t.getString("stage");
            j.level = split(t.getString("level"));
            j.keep = split(t.getString("keep"));
            int[] g = t.getIntArray("grid");
            j.gx0 = g[0];
            j.gz0 = g[1];
            j.gw = g[2];
            j.gh = g[3];
            j.ground = t.getIntArray("ground");
            j.clear = t.getIntArray("clear");
            j.top = t.getIntArray("top");
            j.sub = t.getIntArray("sub");
            j.deep = t.getIntArray("deep");
            j.water = t.getByteArray("water");
            j.cursor = t.getInt("cursor");
            j.piece = t.getInt("piece");
            j.block = t.getInt("block");
            j.instant = t.getBoolean("instant");
            j.extend = t.getBoolean("extend");
            return j;
        }

        private static List<String> split(String s) {
            return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(List.of(s.split(",")));
        }

        int columns() {
            return gw * gh;
        }
    }

    // ------------------------------------------------------------------ plan <-> world

    public static Rotation rotationFor(Direction facing) {
        return switch (facing) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public static int wx(BlockPos origin, Rotation rot, int px, int pz) {
        return origin.getX() + switch (rot) {
            case NONE -> px;
            case CLOCKWISE_90 -> -pz;
            case CLOCKWISE_180 -> -px;
            case COUNTERCLOCKWISE_90 -> pz;
        };
    }

    public static int wz(BlockPos origin, Rotation rot, int px, int pz) {
        return origin.getZ() + switch (rot) {
            case NONE -> pz;
            case CLOCKWISE_90 -> px;
            case CLOCKWISE_180 -> -pz;
            case COUNTERCLOCKWISE_90 -> -px;
        };
    }

    // ------------------------------------------------------------------ the planner

    /** Planner used: survey this spot (looking into the base), or found the base on a spot surveyed before. */
    public static void plannerUsed(ServerPlayer p, boolean sneaking) {
        ServerLevel level = p.serverLevel();
        if (level.dimension() != Level.OVERWORLD) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.overworld").withStyle(ChatFormatting.RED), true);
            return;
        }
        Data d = data(level);
        if (sneaking) {
            if (PREVIEWS.remove(p.getUUID()) != null)
                p.displayClientMessage(Component.translatable("message.modernarms.fob.cancelled"), true);
            return;
        }
        if (d.founded || d.job != null) {
            BlockPos at = d.job != null ? d.job.origin : d.origin;
            p.displayClientMessage(Component.translatable(d.founded ? "message.modernarms.fob.exists" : "message.modernarms.fob.busy",
                    at.getX(), at.getZ()).withStyle(ChatFormatting.YELLOW), false);
            return;
        }
        FobPlan plan = FobPlan.get(level.getServer());
        Rotation rot = rotationFor(p.getDirection());
        BlockPos stand = p.blockPosition();
        Job prev = PREVIEWS.get(p.getUUID());
        if (prev != null && prev.rot == rot && prev.phase == Phase.PREVIEW
                && Math.abs(standX(prev, plan) - stand.getX()) <= 3 && Math.abs(standZ(prev, plan) - stand.getZ()) <= 3) {
            if (prev.waterShare > MAX_WATER) {
                p.displayClientMessage(Component.translatable("message.modernarms.fob.water", Math.round(prev.waterShare * 100))
                        .withStyle(ChatFormatting.RED), false);
                return;
            }
            // found it
            PREVIEWS.remove(p.getUUID());
            prev.found = true;
            prev.phase = Phase.TERRAFORM;
            prev.cursor = 0;
            d.job = prev;
            d.setDirty();
            if (!p.isCreative()) p.getMainHandItem().shrink(1);
            level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 0.8f);
            p.displayClientMessage(Component.translatable("message.modernarms.fob.founding").withStyle(ChatFormatting.GREEN), false);
            return;
        }
        if (prev != null && prev.phase == Phase.SURVEY && prev.rot == rot) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.surveying"), true);
            return;
        }
        Job j = new Job();
        j.owner = p.getUUID();
        j.rot = rot;
        int sx = stand.getX(), sz = stand.getZ();
        // the origin is where plan (0, 0) lands; the player stands at (gateX, STAND_Z)
        BlockPos o = new BlockPos(sx, 0, sz);
        j.origin = new BlockPos(sx - (wx(o, rot, plan.gateX, STAND_Z) - sx), 0, sz - (wz(o, rot, plan.gateX, STAND_Z) - sz));
        j.level.add("core");
        int[] c = plan.zones.get("core");
        j.gx0 = c[0] - plan.blend;
        j.gz0 = c[1] - plan.blend;
        j.gw = c[2] - c[0] + 2 * plan.blend;
        j.gh = c[3] - c[1] + 2 * plan.blend;
        int n = j.columns();
        j.ground = new int[n];
        j.clear = new int[n];
        j.top = new int[n];
        j.sub = new int[n];
        j.deep = new int[n];
        j.water = new byte[n];
        PREVIEWS.put(p.getUUID(), j);
        p.displayClientMessage(Component.translatable("message.modernarms.fob.surveying"), true);
    }

    private static int standX(Job j, FobPlan plan) {
        return wx(j.origin, j.rot, plan.gateX, STAND_Z);
    }

    private static int standZ(Job j, FobPlan plan) {
        return wz(j.origin, j.rot, plan.gateX, STAND_Z);
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        FobPlan plan = FobPlan.get(level.getServer());
        for (Iterator<Map.Entry<UUID, Job>> it = PREVIEWS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Job j = en.getValue();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(en.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (j.phase == Phase.SURVEY) {
                survey(level, plan, j);
                if (j.phase == Phase.PREVIEW) report(p, plan, j);
            } else if (level.getGameTime() > j.expires) {
                it.remove();
                p.displayClientMessage(Component.translatable("message.modernarms.fob.expired"), true);
            } else if (level.getGameTime() % 10 == 0) {
                outline(level, p, plan, j);
            }
        }
        Data d = data(level);
        Job j = d.job;
        if (j == null) return;
        if (j.phase == Phase.SURVEY) survey(level, plan, j);
        else if (j.phase == Phase.TERRAFORM) terraform(level, plan, j);
        else if (j.phase == Phase.BUILD) build(level, plan, j);
        if (j.phase == Phase.DONE) complete(level, plan, d, j);
        d.setDirty();
        if (level.getGameTime() % 20 == 0 && j.owner != null && j.phase != Phase.DONE && !j.instant) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(j.owner);
            if (p != null) {
                int pct = progress(level.getServer(), plan, j);
                p.displayClientMessage(Component.translatable(j.phase == Phase.BUILD ? "message.modernarms.fob.progress_build"
                        : "message.modernarms.fob.progress_level", pct).withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    private static void complete(ServerLevel level, FobPlan plan, Data d, Job j) {
        d.job = null;
        d.founded = true;
        d.origin = j.origin;
        d.rot = j.rot;
        d.baseY = j.baseY;
        d.levelled.addAll(j.level);
        d.stages.add(j.stage);
        if (j.found) d.stages.addAll(plan.withFound);
        if (j.found && j.owner != null)
            de.modernarms.record.Achievements.award(level.getServer().getPlayerList().getPlayer(j.owner), "fob_founded");
        restoreSalvage(level, j);
        ServerPlayer p = j.owner == null ? null : level.getServer().getPlayerList().getPlayer(j.owner);
        if (p != null) {
            FobPlan.Building b = plan.building(j.stage);
            p.displayClientMessage((j.found || b == null ? Component.translatable("message.modernarms.fob.founded")
                    : Component.translatable("message.modernarms.fob.built", Component.translatable("fob.modernarms.building." + b.name())))
                    .withStyle(ChatFormatting.GREEN), false);
            level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 0.9f);
        }
        d.setDirty();
    }

    private static int progress(net.minecraft.server.MinecraftServer server, FobPlan plan, Job j) {
        if (j.phase == Phase.TERRAFORM) return j.cursor * 100 / Math.max(1, j.columns());
        if (j.phase == Phase.SURVEY) return 0;
        if (j.phase != Phase.BUILD) return 0;
        List<String> pieces = plan.stages.getOrDefault(j.stage, List.of());
        int total = 0, done = 0;
        for (int i = 0; i < pieces.size(); i++) {
            String name = pieceFor(server.overworld(), pieces.get(i));
            int s = name == null ? 0 : FobPiece.get(server, name).size();
            total += s;
            if (i < j.piece) done += s;
            else if (i == j.piece) done += j.block;
        }
        return done * 100 / Math.max(1, total);
    }

    // ------------------------------------------------------------------ survey

    private static void survey(ServerLevel level, FobPlan plan, Job j) {
        int n = j.columns();
        for (int k = 0; k < SURVEY_PER_TICK && j.cursor < n; k++, j.cursor++) {
            int i = j.cursor;
            int px = j.gx0 + i % j.gw, pz = j.gz0 + i / j.gw;
            int x = wx(j.origin, j.rot, px, pz), z = wz(j.origin, j.rot, px, pz);
            int surf = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, surf, z);
            int y = surf;
            boolean wet = false;
            while (y > level.getMinBuildHeight()) {
                BlockState s = level.getBlockState(m.setY(y));
                if (!s.getFluidState().isEmpty()) wet = true;
                if (!notGround(s)) break;
                y--;
            }
            j.ground[i] = y;
            j.clear[i] = surf;
            j.water[i] = (byte) (wet ? 1 : 0);
            j.top[i] = Block.getId(level.getBlockState(m.setY(y)));
            j.sub[i] = Block.getId(level.getBlockState(m.setY(y - 2)));
            j.deep[i] = Block.getId(level.getBlockState(m.setY(y - 6)));
        }
        if (j.cursor < n) return;
        // the level of the base: the median ground of the zones to level, so as little as possible is moved
        List<Integer> hs = new ArrayList<>();
        int wet = 0;
        for (int i = 0; i < n; i++) {
            int px = j.gx0 + i % j.gw, pz = j.gz0 + i / j.gw;
            if (distance(plan, j, px, pz) > 0) continue;
            hs.add(j.ground[i]);
            if (j.water[i] != 0) wet++;
        }
        Collections.sort(hs);
        if (!j.extend) j.baseY = hs.isEmpty() ? level.getSeaLevel() : Math.max(level.getSeaLevel(), hs.get(hs.size() / 2));
        j.waterShare = hs.isEmpty() ? 0 : wet / (double) hs.size();
        j.cut = j.fill = 0;
        j.maxDiff = 0;
        for (int i = 0; i < n; i++) {
            int t = target(plan, j, i);
            if (t == Integer.MIN_VALUE) continue;
            j.cut += Math.max(0, j.ground[i] - t);
            j.fill += Math.max(0, t - j.ground[i]);
            j.maxDiff = Math.max(j.maxDiff, Math.abs(j.ground[i] - t));
        }
        j.cursor = 0;
        j.phase = j.found || j.extend ? Phase.TERRAFORM : Phase.PREVIEW;
        j.expires = level.getGameTime() + PREVIEW_TICKS;
    }

    /** Above the ground proper: air, water, plants, trees, snow. */
    public static boolean notGround(BlockState s) {
        return s.isAir() || !s.getFluidState().isEmpty() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)
                || s.canBeReplaced() || s.is(Blocks.BAMBOO) || s.is(Blocks.CACTUS) || s.is(Blocks.SUGAR_CANE)
                || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.MUSHROOM_STEM)
                || s.is(BlockTags.FLOWERS) || s.is(Blocks.SNOW) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.KELP_PLANT)
                || s.is(Blocks.KELP) || s.is(Blocks.SEAGRASS) || s.is(Blocks.TALL_SEAGRASS) || s.is(BlockTags.CORAL_PLANTS)
                || s.is(Blocks.VINE) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON)
                || s.is(Blocks.BEE_NEST) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.LILY_PAD);
    }

    /** How far (plan blocks) a column lies outside the zones being levelled and those levelled before. */
    private static double distance(FobPlan plan, Job j, int px, int pz) {
        double best = Double.MAX_VALUE;
        for (List<String> names : List.of(j.level, j.keep)) {
            for (String name : names) {
                int[] r = plan.zones.get(name);
                if (r == null) continue;
                double dx = Math.max(0, Math.max(r[0] - px, px - (r[2] - 1)));
                double dz = Math.max(0, Math.max(r[1] - pz, pz - (r[3] - 1)));
                best = Math.min(best, Math.hypot(dx, dz));
            }
        }
        return best;
    }

    /** Height the ground of column i is to have, or MIN_VALUE where it stays as it is. */
    private static int target(FobPlan plan, Job j, int i) {
        int px = j.gx0 + i % j.gw, pz = j.gz0 + i / j.gw;
        // ground levelled before (the camp, when the airfield is added) stays exactly as it is, buildings and all
        for (String name : j.keep) {
            int[] r = plan.zones.get(name);
            if (r != null && px >= r[0] && px < r[2] && pz >= r[1] && pz < r[3]) return Integer.MIN_VALUE;
        }
        double d = distance(plan, j, px, pz);
        if (d <= 0) return j.baseY;
        if (d >= plan.blend || j.water[i] != 0) return Integer.MIN_VALUE;
        double t = d / plan.blend, s = t * t * (3 - 2 * t);
        double wobble = noise(px, pz) * 2.5 * 4 * s * (1 - s);
        return (int) Math.round(j.baseY + (j.ground[i] - j.baseY) * s + wobble);
    }

    private static double noise(int x, int z) {
        double fx = x / 9.0, fz = z / 9.0;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double ux = fx - ix, uz = fz - iz;
        ux = ux * ux * (3 - 2 * ux);
        uz = uz * uz * (3 - 2 * uz);
        double a = hash(ix, iz), b = hash(ix + 1, iz), c = hash(ix, iz + 1), dd = hash(ix + 1, iz + 1);
        return (a + (b - a) * ux) + ((c + (dd - c) * ux) - (a + (b - a) * ux)) * uz;
    }

    private static double hash(int x, int z) {
        long h = x * 374761393L + z * 668265263L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xffff) / 32767.5 - 1;
    }

    // ------------------------------------------------------------------ report and outline

    private static void report(ServerPlayer p, FobPlan plan, Job j) {
        p.displayClientMessage(Component.translatable("message.modernarms.fob.report", j.baseY, j.cut, j.fill, j.maxDiff,
                Math.round(j.waterShare * 100)).withStyle(ChatFormatting.AQUA), false);
        if (j.waterShare > MAX_WATER)
            p.displayClientMessage(Component.translatable("message.modernarms.fob.water", Math.round(j.waterShare * 100))
                    .withStyle(ChatFormatting.RED), false);
        else
            p.displayClientMessage(Component.translatable("message.modernarms.fob.confirm").withStyle(ChatFormatting.GREEN), false);
    }

    private static final DustParticleOptions GREEN = new DustParticleOptions(new Vector3f(0.2f, 1f, 0.3f), 3f),
            YELLOW = new DustParticleOptions(new Vector3f(1f, 0.85f, 0.2f), 3f),
            WHITE = new DustParticleOptions(new Vector3f(0.95f, 0.95f, 0.95f), 2.5f);

    private static void outline(ServerLevel level, ServerPlayer p, FobPlan plan, Job j) {
        int[] core = plan.zones.get("core"), air = plan.zones.get("airfield");
        rect(level, p, j, core[0], core[1], core[2], core[3], GREEN, 2);
        if (air != null) rect(level, p, j, air[0], air[1], air[2], air[3], YELLOW, 3);
        rect(level, p, j, core[0] - plan.blend, core[1] - plan.blend, core[2] + plan.blend, core[3] + plan.blend, WHITE, 4);
    }

    private static void rect(ServerLevel level, ServerPlayer p, Job j, int x0, int z0, int x1, int z1, DustParticleOptions dust, int step) {
        List<int[]> pts = new ArrayList<>();
        for (int x = x0; x <= x1; x += step) {
            pts.add(new int[]{x, z0});
            pts.add(new int[]{x, z1});
        }
        for (int z = z0; z <= z1; z += step) {
            pts.add(new int[]{x0, z});
            pts.add(new int[]{x1, z});
        }
        for (int[] q : pts) {
            int x = wx(j.origin, j.rot, q[0], q[1]), z = wz(j.origin, j.rot, q[0], q[1]);
            if (Math.abs(x - p.getX()) > 200 || Math.abs(z - p.getZ()) > 200) continue;
            // on top of the trees, so the line shows through a forest
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            level.sendParticles(p, dust, true, x + 0.5, y + 0.6, z + 0.5, 1, 0, 0.3, 0, 0);
        }
        // the corners as tall posts of light
        for (int[] q : new int[][]{{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            int x = wx(j.origin, j.rot, q[0], q[1]), z = wz(j.origin, j.rot, q[0], q[1]);
            if (Math.abs(x - p.getX()) > 200 || Math.abs(z - p.getZ()) > 200) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            for (int k = 0; k < 16; k++) level.sendParticles(p, dust, true, x + 0.5, y + 0.5 + k, z + 0.5, 1, 0, 0, 0, 0);
        }
    }

    // ------------------------------------------------------------------ levelling

    private static void terraform(ServerLevel level, FobPlan plan, Job j) {
        int n = j.columns();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int k = 0; k < COLUMNS_PER_TICK && j.cursor < n; j.cursor++) {
            int i = j.cursor;
            int t = target(plan, j, i);
            if (t == Integer.MIN_VALUE) continue;
            k++;
            int px = j.gx0 + i % j.gw, pz = j.gz0 + i / j.gw;
            int x = wx(j.origin, j.rot, px, pz), z = wz(j.origin, j.rot, px, pz);
            int g = j.ground[i];
            boolean inside = distance(plan, j, px, pz) <= 0;
            // clear everything above the new ground: earth, trees (whole trees go), plants, water
            for (int y = Math.max(j.clear[i], g); y > t; y--) {
                BlockState s = level.getBlockState(m.set(x, y, z));
                if (s.isAir()) continue;
                if (s.is(BlockTags.LOGS)) fell(level, m.immutable());
                level.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
            }
            // a steep stretch shows bare rock, a gentle one keeps the land's own surface
            boolean steep = false;
            for (int[] dd : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int nx = i % j.gw + dd[0], nz = i / j.gw + dd[1];
                if (nx < 0 || nz < 0 || nx >= j.gw || nz >= j.gh) continue;
                int ni = nz * j.gw + nx;
                int nt = target(plan, j, ni);
                if (Math.abs((nt == Integer.MIN_VALUE ? j.ground[ni] : nt) - t) >= 2) steep = true;
            }
            BlockState top = surface(Block.stateById(j.top[i])), sub = subsoil(Block.stateById(j.sub[i]), top),
                    deep = rock(Block.stateById(j.deep[i]));
            level.setBlock(m.set(x, t, z), steep && !inside ? deep : top, FLAGS);
            for (int y = t - 1; y >= t - 3; y--) level.setBlock(m.set(x, y, z), steep && !inside ? deep : sub, FLAGS);
            for (int y = t - 4; y > g; y--) level.setBlock(m.set(x, y, z), t - y > 5 ? deep : sub, FLAGS);
            if (inside) {
                // fill caves and pockets right under the site
                for (int y = t - 4; y >= t - 9; y--) {
                    BlockState s = level.getBlockState(m.set(x, y, z));
                    if (s.isAir() || !s.getFluidState().isEmpty()) level.setBlock(m, deep, FLAGS);
                }
            }
        }
        // nobody gets buried: anyone stuck in the new ground is lifted onto it
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.isInWall()) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ());
                p.teleportTo(p.getX(), top + 0.1, p.getZ());
            }
        }
        if (j.cursor >= n) {
            j.phase = Phase.BUILD;
            j.piece = 0;
            j.block = 0;
        }
    }

    /** Fells a whole tree from one of its logs: connected logs, and the leaves hanging on them. */
    private static void fell(ServerLevel level, BlockPos start) {
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Map<BlockPos, Integer> seen = new HashMap<>();
        q.add(start);
        seen.put(start, 0);
        while (!q.isEmpty() && seen.size() < 2500) {
            BlockPos at = q.poll();
            int depth = seen.get(at);
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = at.offset(dx, dy, dz);
                        if (seen.containsKey(n)) continue;
                        BlockState s = level.getBlockState(n);
                        int nd;
                        if (s.is(BlockTags.LOGS)) nd = 0;
                        else if (s.is(BlockTags.LEAVES) && !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT))
                                && depth < 6) nd = depth + 1;
                        else continue;
                        seen.put(n, nd);
                        q.add(n);
                        level.setBlock(n, Blocks.AIR.defaultBlockState(), FLAGS);
                    }
        }
    }

    private static BlockState surface(BlockState s) {
        // (plain dirt is what lies under a tree trunk: the land around is grass)
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) return s.getBlock().defaultBlockState();
        if (s.is(BlockTags.SAND) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.GRAVEL) || s.is(Blocks.COARSE_DIRT)
                || s.is(Blocks.MUD) || s.is(Blocks.MOSS_BLOCK) || s.is(BlockTags.TERRACOTTA)) return s;
        return Blocks.GRASS_BLOCK.defaultBlockState();
    }

    private static BlockState subsoil(BlockState s, BlockState top) {
        if (s.is(BlockTags.SAND) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.CLAY) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT)) return s;
        if (top.is(BlockTags.SAND)) return top.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
        return Blocks.DIRT.defaultBlockState();
    }

    private static BlockState rock(BlockState s) {
        if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(BlockTags.TERRACOTTA)) return s;
        return Blocks.STONE.defaultBlockState();
    }

    // ------------------------------------------------------------------ building

    /**
     * The piece an entry of a stage lays: "name", or "name@stage" for a part of a retrofit that only applies where that
     * building stands (null then).
     */
    @Nullable
    static String pieceFor(ServerLevel level, String entry) {
        int at = entry.indexOf('@');
        if (at < 0) return entry;
        return data(level).stages.contains(entry.substring(at + 1)) ? entry.substring(0, at) : null;
    }

    private static void build(ServerLevel level, FobPlan plan, Job j) {
        List<String> pieces = plan.stages.getOrDefault(j.stage, List.of());
        int budget = j.instant ? Integer.MAX_VALUE : BLOCKS_PER_TICK;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (budget > 0 && j.piece < pieces.size()) {
            String name = pieceFor(level, pieces.get(j.piece));
            if (name == null) {
                j.piece++;
                j.block = 0;
                continue;
            }
            FobPiece piece = FobPiece.get(level.getServer(), name);
            int n = piece.size();
            for (; budget > 0 && j.block < n; j.block++, budget--) {
                int b = j.block * 4;
                int px = piece.blocks[b], py = piece.blocks[b + 1], pz = piece.blocks[b + 2];
                BlockState s = piece.palette[piece.blocks[b + 3]].rotate(j.rot);
                m.set(wx(j.origin, j.rot, px, pz), j.baseY + 1 + py, wz(j.origin, j.rot, px, pz));
                // a chest, barrel or the like being built over: keep what is in it (it would spill and despawn)
                List<ItemStack> kept = null;
                if (!j.found && level.getBlockEntity(m) instanceof net.minecraft.world.Container c && !c.isEmpty()) {
                    kept = new ArrayList<>();
                    for (int k = 0; k < c.getContainerSize(); k++) {
                        ItemStack st = c.removeItemNoUpdate(k);
                        if (!st.isEmpty()) kept.add(st);
                    }
                    if (j.salvageAt == null) j.salvageAt = m.immutable();
                }
                level.setBlock(m, s, FLAGS);
                if (!j.found && level.getBlockEntity(m) instanceof net.minecraft.world.Container c) {
                    j.containers.add(m.immutable());
                    if (kept != null) kept = putInto(c, kept);
                }
                if (kept != null) j.salvage.addAll(kept);
                CompoundTag tag = piece.nbt.get(j.block);
                if (tag != null) {
                    var be = level.getBlockEntity(m);
                    if (be != null) {
                        be.loadWithComponents(tag, level.registryAccess());
                        be.setChanged();
                        level.sendBlockUpdated(m, s, s, Block.UPDATE_CLIENTS);
                    }
                }
            }
            if (j.block >= n) {
                j.piece++;
                j.block = 0;
            }
        }
        if (j.piece >= pieces.size()) j.phase = Phase.DONE;
    }

    /** Puts what it can into the container; returns what did not fit. */
    private static List<ItemStack> putInto(net.minecraft.world.Container c, List<ItemStack> items) {
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack st : items) {
            for (int k = 0; k < c.getContainerSize() && !st.isEmpty(); k++) {
                if (!c.canPlaceItem(k, st)) continue;
                ItemStack in = c.getItem(k);
                if (in.isEmpty()) {
                    c.setItem(k, st.copy());
                    st.setCount(0);
                } else if (ItemStack.isSameItemSameComponents(in, st) && in.getCount() < in.getMaxStackSize()) {
                    int n = Math.min(st.getCount(), in.getMaxStackSize() - in.getCount());
                    in.grow(n);
                    st.shrink(n);
                }
            }
            if (!st.isEmpty()) left.add(st);
        }
        c.setChanged();
        return left;
    }

    /**
     * After a rebuild: what the old chests held and the new ones at the same places could not take goes into the
     * building's other containers; anything still left is set down where the first chest stood and does not despawn.
     */
    private static void restoreSalvage(ServerLevel level, Job j) {
        List<ItemStack> left = new ArrayList<>(j.salvage);
        j.salvage.clear();
        for (BlockPos pos : j.containers) {
            if (left.isEmpty()) break;
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container c) left = putInto(c, left);
        }
        if (left.isEmpty() || j.salvageAt == null) return;
        for (ItemStack st : left) {
            var e = new net.minecraft.world.entity.item.ItemEntity(level, j.salvageAt.getX() + 0.5, j.salvageAt.getY() + 0.5,
                    j.salvageAt.getZ() + 0.5, st);
            e.setUnlimitedLifetime();
            level.addFreshEntity(e);
        }
    }

    // ------------------------------------------------------------------ status

    public static void status(ServerPlayer p) {
        Data d = data(p.serverLevel());
        if (d.job != null) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.busy", d.job.origin.getX(), d.job.origin.getZ()), false);
            return;
        }
        if (!d.founded) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.none"), false);
            return;
        }
        p.displayClientMessage(Component.translatable("message.modernarms.fob.status", d.baseY, String.join(", ", d.stages))
                .withStyle(ChatFormatting.GREEN), false);
    }

    // ------------------------------------------------------------------ the build menu (situation table)

    /** How far from the table a build order is accepted. */
    private static final double TABLE_REACH = 8.0;

    /** Opens (or refreshes) the build menu at the situation table for this player. */
    public static void openMenu(ServerPlayer p, BlockPos table) {
        ServerLevel level = p.serverLevel();
        Data d = data(level);
        FobPlan plan = FobPlan.get(level.getServer());
        CompoundTag t = new CompoundTag();
        t.putBoolean("founded", d.founded);
        t.putBoolean("busy", d.job != null);
        t.putInt("baseY", d.baseY);
        if (d.founded) {
            int mine = 0;
            for (var g : FobGuards.guards(level)) if (g.commandedBy(p)) mine++;
            t.putInt("guards", mine);
            t.putInt("posts", FobGuards.usable(level).size());
            t.putBoolean("attacks", de.modernarms.Config.BASE_ATTACKS.get());
            t.putInt("intensity", de.modernarms.Config.BASE_ATTACK_STRENGTH.get().ordinal());
            t.putBoolean("mayset", maySet(p));
            long left = d.nextAttack - level.getGameTime();
            t.putFloat("nextDays", d.nextAttack == 0 ? -1 : Math.max(0, left / 24000f));
            t.putBoolean("dieselOn", FobFuel.needed());
            t.putBoolean("refinery", FobFuel.refinery(level));
            t.putInt("diesel", (int) Math.round(FobFuel.stock(level)));
            t.putInt("dieselCap", (int) Math.round(FobFuel.capacity(level)));
            t.putBoolean("ammoOn", FobAmmo.needed());
            t.putBoolean("factory", FobAmmo.factory(level));
            t.putInt("ammo", (int) Math.floor(FobAmmo.stock(level)));
            t.putInt("ammoCap", (int) Math.round(FobAmmo.capacity(level)));
            t.putInt("ammoCrates", FobAmmo.inCrates(level));
            t.putInt("factoryState", d.factoryState);
            int[] def = FobDefense.status(level);
            t.putInt("defUp", def[0]);
            t.putInt("defAll", def[1]);
            t.putBoolean("alarm", FobAlarm.on(level));
            t.putInt("damage", FobRepair.broken(level));
            t.putInt("engineers", FobRepair.engineers(level).size());
            t.putInt("outposts", Outposts.all(level).size());
            t.putInt("outpostsWorking", Outposts.working(level));
            t.putInt("outpostRun", (int) (Outposts.untilRun(level) / 20));
            t.put("missions", Missions.menu(level));
            t.put("layout", FobLayout.layout(p));
            t.put("store", FobLayout.storeTag(level));
            t.putBoolean("depot", !FobRepair.depot(level).isEmpty());
        }
        ListTag list = new ListTag();
        for (FobPlan.Building b : plan.buildings) {
            CompoundTag e = new CompoundTag();
            e.putString("id", b.id());
            e.putString("name", b.name());
            int st = state(d, b);
            e.putInt("state", st);
            boolean renew = st == 0 && renewable(plan, d, b);
            e.putBoolean("renew", renew);
            ListTag cost = new ListTag();
            for (var c : (renew ? renewCost(b) : cost(b)).entrySet()) {
                CompoundTag ct = new CompoundTag();
                ct.putString("item", c.getKey());
                ct.putInt("n", c.getValue());
                cost.add(ct);
            }
            e.put("cost", cost);
            list.add(e);
        }
        t.put("b", list);
        de.modernarms.network.ModNetwork.sendTo(p, new FobPayloads.Menu(table, t));
    }

    /** Who may change the attack settings at the table: the owner of a single-player world, or an operator. */
    static boolean maySet(ServerPlayer p) {
        return p.hasPermissions(2) || p.getServer().isSingleplayerOwner(p.getGameProfile());
    }

    /** 0 built, 1 can be built, 2 needs something else first, 3 only planned so far. */
    private static int state(Data d, FobPlan.Building b) {
        if (d.stages.contains(b.id())) return 0;
        if (b.planned()) return 3;
        return d.founded && d.stages.containsAll(b.requires()) ? 1 : 2;
    }

    /**
     * Whether a building that stands can be put up anew (repaired, or brought to the latest plan after an update):
     * not the retrofit, and not a level that a higher level of the same building has been built over.
     */
    static boolean renewable(FobPlan plan, Data d, FobPlan.Building b) {
        return renewable(plan, d.stages, b);
    }

    public static boolean renewable(FobPlan plan, java.util.Set<String> built, FobPlan.Building b) {
        if (!built.contains(b.id()) || b.name().startsWith("retrofit")) return false;
        String kind = kind(b.id());
        for (FobPlan.Building o : plan.buildings)
            if (built.contains(o.id()) && o.requires().contains(b.id()) && kind(o.id()).equals(kind)) return false;
        return true;
    }

    /** motor_pool_2 -> motor_pool */
    private static String kind(String id) {
        int i = id.lastIndexOf('_');
        return i < 0 ? id : id.substring(0, i);
    }

    /** What a building costs now, with the build cost multiplier (empty if building is free). */
    public static java.util.Map<String, Integer> cost(FobPlan.Building b) {
        java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>();
        double f = de.modernarms.Config.BUILD_COST.get();
        for (var c : b.cost().entrySet()) {
            int n = de.modernarms.Config.scaled(c.getValue(), f);
            if (n > 0) m.put(c.getKey(), n);
        }
        return m;
    }

    /** Putting a building up anew costs half of what it cost to build. */
    static java.util.Map<String, Integer> renewCost(FobPlan.Building b) {
        java.util.Map<String, Integer> m = new java.util.LinkedHashMap<>();
        for (var c : cost(b).entrySet()) m.put(c.getKey(), Math.max(1, (c.getValue() + 1) / 2));
        return m;
    }

    /** Puts a standing building up anew on its levelled ground (no levelling, half the cost). */
    private static void renewRequested(ServerPlayer p, ServerLevel level, Data d, String id) {
        FobPlan plan = FobPlan.get(level.getServer());
        FobPlan.Building b = plan.building(id);
        if (b == null || !renewable(plan, d, b)) return;
        if (d.job != null) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.busy", d.job.origin.getX(), d.job.origin.getZ()), true);
            return;
        }
        if (!pay(p, renewCost(b))) return;
        startBuilding(level, p, b.id());
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 0.8f);
    }

    /**
     * Takes the cost from the inventory and, for what is not there, from the depot's chests and barrels (nothing in
     * creative); false and a message if it is not all there.
     */
    static boolean pay(ServerPlayer p, java.util.Map<String, Integer> cost) {
        if (p.getAbilities().instabuild) return true;
        ServerLevel level = p.serverLevel();
        for (var c : cost.entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.getKey()));
            if (count(p, item) + FobLayout.inStore(level, item) < c.getValue()) {
                p.displayClientMessage(Component.translatable("message.modernarms.fob.too_poor").withStyle(ChatFormatting.RED), true);
                return false;
            }
        }
        int fromStore = 0;
        for (var c : cost.entrySet()) {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.getKey()));
            int own = Math.min(count(p, item), c.getValue());
            take(p, item, own);
            if (c.getValue() > own) fromStore += FobLayout.takeFromStore(level, item, c.getValue() - own);
        }
        if (fromStore > 0)
            p.displayClientMessage(Component.translatable("message.modernarms.fob.from_depot", fromStore).withStyle(ChatFormatting.GRAY), false);
        return true;
    }

    /** A build order from the menu: checks the table, pays from the inventory (free in creative) and builds. */
    /** Most blocks a build preview shows (the biggest building has fewer than this once the hidden ones are left out). */
    public static final int PREVIEW_MAX = 60000;

    /** The build preview: what of this building is not standing yet, sent to the player as a hologram. */
    public static void previewRequested(ServerPlayer p, BlockPos table, String id) {
        ServerLevel level = p.serverLevel();
        if (!level.getBlockState(table).is(de.modernarms.registry.ModBlocks.FOB_COMMAND.get())
                || p.position().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(table)) > TABLE_REACH * TABLE_REACH) return;
        FobPayloads.Preview pv = preview(level, table, id);
        if (pv != null) de.modernarms.network.ModNetwork.sendTo(p, pv);
    }

    /**
     * The blocks this building would set that differ from what stands there now, without the ones buried inside it
     * (all six sides covered by more of the building), or null if there is no base or no such building.
     */
    public static FobPayloads.Preview preview(ServerLevel level, BlockPos table, String id) {
        Data d = data(level);
        if (!d.founded) return null;
        return preview(level, table, id, d.origin, d.rot, d.baseY);
    }

    /** The same for a base laid out at this origin, turn and height (the tests use it without founding one). */
    public static FobPayloads.Preview preview(ServerLevel level, BlockPos table, String id, BlockPos origin, Rotation rot, int baseY) {
        FobPlan plan = FobPlan.get(level.getServer());
        if (plan.building(id) == null) return null;
        java.util.Map<Long, BlockState> blocks = new java.util.LinkedHashMap<>();
        for (String entry : plan.stages.getOrDefault(id, List.of())) {
            String name = pieceFor(level, entry);
            if (name == null) continue;
            FobPiece piece = FobPiece.get(level.getServer(), name);
            for (int i = 0; i < piece.size(); i++) {
                int b = i * 4;
                int px = piece.blocks[b], py = piece.blocks[b + 1], pz = piece.blocks[b + 2];
                BlockState s = piece.palette[piece.blocks[b + 3]].rotate(rot);
                long key = BlockPos.asLong(wx(origin, rot, px, pz), baseY + 1 + py, wz(origin, rot, px, pz));
                if (s.isAir()) blocks.remove(key);
                else blocks.put(key, s);
            }
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        List<long[]> shown = new ArrayList<>();
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE;
        for (var e : blocks.entrySet()) {
            m.set(e.getKey());
            BlockState s = e.getValue();
            if (level.getBlockState(m) == s) continue;
            boolean buried = true;
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
                BlockState n = blocks.get(BlockPos.offset(e.getKey(), dir));
                if (n == null || !n.isSolidRender(level, m)) {
                    buried = false;
                    break;
                }
            }
            if (buried) continue;
            shown.add(new long[]{e.getKey(), net.minecraft.world.level.block.Block.getId(s)});
            x0 = Math.min(x0, m.getX());
            y0 = Math.min(y0, m.getY());
            z0 = Math.min(z0, m.getZ());
            if (shown.size() >= PREVIEW_MAX) break;
        }
        BlockPos min = shown.isEmpty() ? table : new BlockPos(x0, y0, z0);
        int[] out = new int[shown.size() * 2];
        for (int i = 0; i < shown.size(); i++) {
            m.set(shown.get(i)[0]);
            int rx = m.getX() - min.getX(), ry = m.getY() - min.getY(), rz = m.getZ() - min.getZ();
            if (rx > 1023 || ry > 1023 || rz > 1023) continue;
            out[i * 2] = FobPayloads.Preview.pack(rx, ry, rz);
            out[i * 2 + 1] = (int) shown.get(i)[1];
        }
        return new FobPayloads.Preview(table, id, min, out);
    }

    public static void buildRequested(ServerPlayer p, BlockPos table, String id) {
        ServerLevel level = p.serverLevel();
        if (!level.getBlockState(table).is(de.modernarms.registry.ModBlocks.FOB_COMMAND.get())
                || p.position().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(table)) > TABLE_REACH * TABLE_REACH) return;
        Data d = data(level);
        if (id.startsWith("#")) {
            if (!d.founded) return;
            if (id.startsWith("#renew:")) {
                renewRequested(p, level, d, id.substring(7));
                openMenu(p, table);
                return;
            }
            if ("#attacks".equals(id) || "#intensity".equals(id)) {
                if (maySet(p)) {
                    if ("#attacks".equals(id)) de.modernarms.Config.BASE_ATTACKS.set(!de.modernarms.Config.BASE_ATTACKS.get());
                    else de.modernarms.Config.BASE_ATTACK_STRENGTH.set(de.modernarms.Config.BASE_ATTACK_STRENGTH.get().next());
                    de.modernarms.Config.SPEC.save();
                    p.displayClientMessage(Component.translatable("message.modernarms.fob.attacks."
                            + (de.modernarms.Config.BASE_ATTACKS.get() ? "on" : "off"),
                            Component.translatable("fob.modernarms.intensity." + de.modernarms.Config.BASE_ATTACK_STRENGTH.get().name().toLowerCase(java.util.Locale.ROOT)))
                            .withStyle(ChatFormatting.GOLD), true);
                }
                openMenu(p, table);
                return;
            }
            if (id.startsWith("#mission:")) {
                if ("#mission:abandon".equals(id)) Missions.abandon(p);
                else if (id.startsWith("#mission:accept:")) {
                    try {
                        Missions.accept(p, Integer.parseInt(id.substring(16)));
                    } catch (NumberFormatException ignored) {
                    }
                }
                openMenu(p, table);
                return;
            }
            if ("#alarm".equals(id)) {
                FobAlarm.toggle(level);
                openMenu(p, table);
                return;
            }
            if (!"#guards".equals(id) && !"#recall".equals(id)) return;
            int n = "#guards".equals(id) ? FobGuards.assign(p) : FobGuards.recall(p);
            p.displayClientMessage(Component.translatable("message.modernarms.fob.guard." + id.substring(1), n), true);
            openMenu(p, table);
            return;
        }
        FobPlan plan = FobPlan.get(level.getServer());
        FobPlan.Building b = plan.building(id);
        if (b == null) return;
        if (d.job != null) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.busy", d.job.origin.getX(), d.job.origin.getZ()), true);
            return;
        }
        if (state(d, b) != 1) return;
        if (!pay(p, cost(b))) return;
        if (!b.level().isEmpty() && !d.levelled.contains(b.level())) startLevelling(level, p, b.id(), b.level());
        else startBuilding(level, p, b.id());
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 0.8f);
        openMenu(p, table);
    }

    /**
     * A building on ground not levelled yet (the airfield): survey, level and blend that zone - the camp stays as it
     * is - then lay the building. Takes a while, like the founding; the base keeps its height.
     */
    private static void startLevelling(ServerLevel level, @Nullable ServerPlayer p, String stage, String zone) {
        Data d = data(level);
        FobPlan plan = FobPlan.get(level.getServer());
        int[] c = plan.zones.get(zone);
        if (c == null) return;
        Job j = new Job();
        j.owner = p == null ? null : p.getUUID();
        j.origin = d.origin;
        j.rot = d.rot;
        j.baseY = d.baseY;
        j.stage = stage;
        j.extend = true;
        j.level.add(zone);
        j.keep.addAll(d.levelled);
        j.gx0 = c[0] - plan.blend;
        j.gz0 = c[1] - plan.blend;
        j.gw = c[2] - c[0] + 2 * plan.blend;
        j.gh = c[3] - c[1] + 2 * plan.blend;
        int n = j.columns();
        j.ground = new int[n];
        j.clear = new int[n];
        j.top = new int[n];
        j.sub = new int[n];
        j.deep = new int[n];
        j.water = new byte[n];
        j.phase = Phase.SURVEY;
        d.job = j;
        d.setDirty();
        if (p != null) p.displayClientMessage(Component.translatable("message.modernarms.fob.levelling",
                Component.translatable("fob.modernarms.building." + plan.building(stage).name())).withStyle(ChatFormatting.GREEN), false);
    }

    private static void startBuilding(ServerLevel level, @Nullable ServerPlayer p, String stage) {
        Data d = data(level);
        Job j = new Job();
        j.owner = p == null ? null : p.getUUID();
        j.origin = d.origin;
        j.rot = d.rot;
        j.baseY = d.baseY;
        j.stage = stage;
        j.phase = Phase.BUILD;
        j.instant = true;
        d.job = j;
        // no build time: the whole building goes up now
        FobPlan plan = FobPlan.get(level.getServer());
        build(level, plan, j);
        complete(level, plan, d, j);
    }

    private static int count(ServerPlayer p, Item item) {
        int n = 0;
        for (ItemStack st : p.getInventory().items) if (st.is(item)) n += st.getCount();
        return n;
    }

    private static void take(ServerPlayer p, Item item, int n) {
        for (ItemStack st : p.getInventory().items) {
            if (n <= 0) break;
            if (!st.is(item)) continue;
            int k = Math.min(n, st.getCount());
            st.shrink(k);
            n -= k;
        }
    }

    /** Soldiers per player: the configured number, four more for each level of the barracks. */
    public static int soldierLimit(ServerLevel level) {
        var st = data(level).stages;
        int lv = st.contains("barracks_2") ? 2 : st.contains("barracks_1") ? 1 : 0;
        return de.modernarms.Config.SOLDIER_LIMIT.get() + 4 * lv + Outposts.SOLDIERS * Outposts.working(level);
    }

    /** For tests: put up a building of the plan right away, without paying (levelling first where it needs to). */
    public static void buildNow(ServerLevel level, String stage) {
        FobPlan.Building b = FobPlan.get(level.getServer()).building(stage);
        if (b != null && !b.level().isEmpty() && !data(level).levelled.contains(b.level())) startLevelling(level, null, stage, b.level());
        else startBuilding(level, null, stage);
    }

    /** Plan coordinates (x, z) of a world position, the inverse of {@link #world}. */
    public static int[] toPlan(ServerLevel level, BlockPos pos) {
        Data d = data(level);
        int ox = wx(d.origin, d.rot, 0, 0), oz = wz(d.origin, d.rot, 0, 0);
        int ax = wx(d.origin, d.rot, 1, 0) - ox, az = wz(d.origin, d.rot, 1, 0) - oz;
        int bx = wx(d.origin, d.rot, 0, 1) - ox, bz = wz(d.origin, d.rot, 0, 1) - oz;
        int rx = pos.getX() - ox, rz = pos.getZ() - oz;
        return new int[]{rx * ax + rz * az, rx * bx + rz * bz};
    }

    /** For tests: the stages finished so far. */
    public static java.util.Set<String> stages(ServerLevel level) {
        return java.util.Collections.unmodifiableSet(data(level).stages);
    }

    /** For tests: pretends a stage finished (or not); returns whether it was before. */
    public static boolean pretendStage(ServerLevel level, String id, boolean done) {
        Data d = data(level);
        boolean was = d.stages.contains(id);
        if (done) d.stages.add(id);
        else d.stages.remove(id);
        return was;
    }

    /** For tests: found instantly at the player's position looking the way they do (no survey preview). */
    public static void foundNow(ServerPlayer p) {
        plannerUsed(p, false);
        Job j = PREVIEWS.get(p.getUUID());
        if (j == null) return;
        PREVIEWS.remove(p.getUUID());
        j.found = true;
        Data d = data(p.serverLevel());
        d.job = j;
        d.setDirty();
    }

    /**
     * For tests: pretends a base was founded at this origin (nothing is built), and returns what was there before for
     * {@link #restoreBase}. Use it within one tick: the base's own tickers would act on it otherwise.
     */
    public static Object[] pretendBase(ServerLevel level, BlockPos origin, int baseY) {
        Data d = data(level);
        Object[] old = {d.founded, d.origin, d.rot, d.baseY};
        d.founded = true;
        d.origin = origin;
        d.rot = Rotation.NONE;
        d.baseY = baseY;
        return old;
    }

    /** How many buildings of the master plan stand (besides what founding put up). */
    public static int buildings(ServerLevel level) {
        Data d = data(level);
        int n = 0;
        for (FobPlan.Building b : FobPlan.get(level.getServer()).buildings) if (d.stages.contains(b.id())) n++;
        return n;
    }

    /** For tests: turns the pretend base. */
    public static void pretendRotation(ServerLevel level, Rotation r) {
        data(level).rot = r;
    }

    public static void restoreBase(ServerLevel level, Object[] old) {
        Data d = data(level);
        d.founded = (Boolean) old[0];
        d.origin = (BlockPos) old[1];
        d.rot = (Rotation) old[2];
        d.baseY = (Integer) old[3];
    }

    /** For tests: whether the base is still being laid. */
    public static boolean busy(ServerLevel level) {
        return data(level).job != null;
    }

    /** For tests: plan point to world (ground level + 1 + y). */
    public static BlockPos world(ServerLevel level, int px, int py, int pz) {
        Data d = data(level);
        return new BlockPos(wx(d.origin, d.rot, px, pz), d.baseY + 1 + py, wz(d.origin, d.rot, px, pz));
    }
}
