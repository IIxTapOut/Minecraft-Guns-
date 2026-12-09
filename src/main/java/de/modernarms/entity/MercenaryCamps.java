package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The mercenaries spread slowly: every few in-game days (on average {@link Config#NEW_CAMP_DAYS}) they set up a new
 * camp out in the land - 450 to 1100 blocks from the base, well away from the outposts and the other enemy sites, not
 * on water. Radio intercepts report it at once (a call, a mark on the map); the camp itself goes up when its ground
 * is loaded and nobody is close enough to watch it appear. A new camp is a real one (the same buildings, the same
 * finding and clearing on the map, mercenaries living there) - it holds its ground and does not attack from there. At
 * most {@link #MAX} new camps stand that are not cleared yet.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class MercenaryCamps extends SavedData {
    private static final String NAME = "modernarms_new_camps";
    public static final int MIN_RANGE = 450, MAX_RANGE = 1100, FROM_OUTPOST = 300, FROM_SITE = 250, MAX = 4;
    /** How often the camps are looked at (ticks); how near a player may be while one goes up. */
    private static final int CHECK = 200, WATCHED = 64;
    /** The kinds of camp, chosen by the ground's biome. */
    private static final String[] VARIANTS = {"mercenary_camp_desert", "mercenary_camp_snow", "mercenary_camp"};

    /** One new camp: where it was reported; once built, the middle of its ground (as the map knows it). */
    public static final class Camp {
        public BlockPos site;
        public boolean built;
        @Nullable public BlockPos mid;
        int tries;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("site", site.asLong());
            t.putBoolean("built", built);
            if (mid != null) t.putLong("mid", mid.asLong());
            t.putInt("tries", tries);
            return t;
        }

        static Camp load(CompoundTag t) {
            Camp c = new Camp();
            c.site = BlockPos.of(t.getLong("site"));
            c.built = t.getBoolean("built");
            if (t.contains("mid")) c.mid = BlockPos.of(t.getLong("mid"));
            c.tries = t.getInt("tries");
            return c;
        }
    }

    public final List<Camp> camps = new ArrayList<>();
    public long next;

    public static MercenaryCamps get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(MercenaryCamps::new, MercenaryCamps::load, null), NAME);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % CHECK != 0) return;
        if (!Config.NEW_CAMPS.get() || level.getDifficulty() == Difficulty.PEACEFUL || Outposts.baseCentre(level) == null) return;
        MercenaryCamps d = get(level);
        long now = level.getGameTime();
        if (d.next == 0) {
            d.next = now + interval(level.random);
            d.setDirty();
        }
        if (now >= d.next) {
            d.next = now + interval(level.random);
            if (standing(level, d) < MAX) plan(level, d);
            d.setDirty();
        }
        for (Camp c : d.camps) if (!c.built && build(level, c)) d.setDirty();
    }

    static long interval(RandomSource rnd) {
        return (long) (Config.NEW_CAMP_DAYS.get() * 24000L * (0.7 + rnd.nextDouble() * 0.6));
    }

    /** New camps not cleared yet (planned, or built with the map not showing them cleared). */
    public static int standing(ServerLevel level, MercenaryCamps d) {
        int n = 0;
        for (Camp c : d.camps) {
            if (!c.built) n++;
            else if (c.mid != null && MapIntel.kindAt(level, c.mid) != MapMarker.Kind.CAMP_CLEARED) n++;
        }
        return n;
    }

    /** Picks the place of the next camp and reports it; null if there is none. */
    @Nullable
    public static Camp plan(ServerLevel level, MercenaryCamps d) {
        BlockPos base = Outposts.baseCentre(level);
        if (base == null) return null;
        RandomSource rnd = level.random;
        for (int tries = 0; tries < 40; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = MIN_RANGE + rnd.nextDouble() * (MAX_RANGE - MIN_RANGE);
            BlockPos p = new BlockPos(base.getX() + (int) (Math.cos(a) * r), level.getSeaLevel(), base.getZ() + (int) (Math.sin(a) * r));
            if (!fits(level, d, p)) continue;
            Camp c = new Camp();
            c.site = p;
            d.camps.add(c);
            d.setDirty();
            MapIntel.note(level, p, MapMarker.Kind.CAMP);
            int dx = p.getX() - base.getX(), dz = p.getZ() - base.getZ();
            Component msg = Component.translatable("message.modernarms.camps.new", Math.round(Math.hypot(dx, dz) / 50.0) * 50,
                    Component.translatable("direction.modernarms." + Outposts.direction(dx, dz)));
            for (ServerPlayer sp : level.players()) RadioCalls.say(sp, msg, RadioCalls.Kind.INFO);
            return c;
        }
        return null;
    }

    /** A place for a camp: on land, away from the outposts, the known sites and the other new camps. */
    static boolean fits(ServerLevel level, MercenaryCamps d, BlockPos p) {
        var biome = level.getChunkSource().getGenerator().getBiomeSource()
                .getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2, level.getChunkSource().randomState().sampler());
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER)) return false;
        for (Outposts.Outpost o : Outposts.all(level)) if (flat(o.centre(), p) < FROM_OUTPOST) return false;
        for (Camp c : d.camps) if (flat(c.site, p) < FROM_SITE) return false;
        for (BlockPos s : MapIntel.sites(level)) if (flat(s, p) < FROM_SITE) return false;
        return true;
    }

    static double flat(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /**
     * Puts the camp up if its ground is loaded and nobody is close by: the camp's buildings (as the world generator
     * makes them, registered so the map finds and clears it the usual way) and its mercenaries. Rough or wet ground
     * moves the site a little (a few times). Returns whether anything changed.
     */
    public static boolean build(ServerLevel level, Camp c) {
        if (!level.isLoaded(c.site)) return false;
        for (ServerPlayer p : level.players())
            if (!p.isSpectator() && Math.hypot(p.getX() - c.site.getX(), p.getZ() - c.site.getZ()) < WATCHED) return false;
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.site);
        if (!level.getFluidState(ground.below()).isEmpty() || rough(level, ground)) {
            if (++c.tries > 6) {
                c.built = true;   // gives up here: the mark goes
                MapIntel.forget(level, c.site);
                return true;
            }
            BlockPos moved = c.site.offset(level.random.nextInt(65) - 32, 0, level.random.nextInt(65) - 32);
            MapIntel.forget(level, c.site);
            c.site = moved;
            MapIntel.note(level, moved, MapMarker.Kind.CAMP);
            return true;
        }
        var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var biome = level.getBiome(ground);
        for (String v : VARIANTS) {
            var holder = reg.getHolder(ModernArms.id(v));
            if (holder.isEmpty()) continue;
            Structure s = holder.get().value();
            if (!s.biomes().contains(biome) && !"mercenary_camp".equals(v)) continue;
            var gen = level.getChunkSource().getGenerator();
            StructureStart start = s.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                    level.getStructureManager(), level.getSeed(), new ChunkPos(ground), 0, level, b -> true);
            if (!start.isValid()) continue;
            BoundingBox box = start.getBoundingBox();
            ChunkPos c0 = new ChunkPos(SectionPos.blockToSectionCoord(box.minX()), SectionPos.blockToSectionCoord(box.minZ()));
            ChunkPos c1 = new ChunkPos(SectionPos.blockToSectionCoord(box.maxX()), SectionPos.blockToSectionCoord(box.maxZ()));
            for (ChunkPos cp : ChunkPos.rangeClosed(c0, c1).toList())
                if (!level.hasChunk(cp.x, cp.z)) return false;
            ChunkPos home = new ChunkPos(ground);
            for (ChunkPos cp : ChunkPos.rangeClosed(c0, c1).toList()) {
                start.placeInChunk(level, level.structureManager(), gen, level.getRandom(),
                        new BoundingBox(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxBuildHeight(),
                                cp.getMaxBlockZ()), cp);
                level.getChunk(cp.x, cp.z).addReferenceForStructure(s, home.toLong());
            }
            level.getChunk(home.x, home.z).setStartForStructure(s, start);
            // the map knows it by the middle of its ground, as when it is found
            BlockPos mid = new BlockPos(box.getCenter().getX(), box.minY(), box.getCenter().getZ());
            MapIntel.forget(level, c.site);
            MapIntel.note(level, mid, MapMarker.Kind.CAMP);
            c.mid = mid;
            c.built = true;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mid);
            int size = 4 + level.random.nextInt(3);
            for (MercenaryEntity m : MercenaryRaids.squad(level, at, MercenaryRaids.roles(size), at)) {
                m.setRaidCenter(null);
                m.setHome(at);
            }
            return true;
        }
        return false;
    }

    /** Ground too uneven for a camp: more than 5 blocks between the highest and lowest of nine points round it. */
    static boolean rough(ServerLevel level, BlockPos g) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int dx = -12; dx <= 12; dx += 12)
            for (int dz = -12; dz <= 12; dz += 12) {
                int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.getX() + dx, g.getZ() + dz);
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        return hi - lo > 5;
    }

    private static MercenaryCamps load(CompoundTag t, HolderLookup.Provider reg) {
        MercenaryCamps d = new MercenaryCamps();
        t.getList("camps", Tag.TAG_COMPOUND).forEach(x -> d.camps.add(Camp.load((CompoundTag) x)));
        d.next = t.getLong("next");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        camps.forEach(c -> l.add(c.save()));
        t.put("camps", l);
        t.putLong("next", next);
        return t;
    }
}
