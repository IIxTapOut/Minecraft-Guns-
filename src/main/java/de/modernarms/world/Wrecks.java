package de.modernarms.world;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapMarker;
import de.modernarms.record.ServiceRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Wrecks on the sea bed: where someone is out at sea, now and then a wreck lies on the bottom a little way off - a
 * helicopter that went down, a patrol boat, shipping containers - with a chest (guns, ammunition, gold, emeralds,
 * sometimes an oxygen tank). Never built in sight of anyone; never two within 400 blocks. Found (a diver within 24
 * blocks), it goes onto the map; opening its chest counts it in the service record.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Wrecks extends SavedData {
    private static final String NAME = "modernarms_wrecks";
    public enum Kind { HELICOPTER, BOAT, CONTAINERS }
    public static final int MIN = 60, MAX = 140, APART = 400, UNSEEN = 40, FOUND = 24, DEPTH = 6;

    public static final class Wreck {
        public Kind kind;
        public BlockPos pos;
        @Nullable public BlockPos chest;
        public boolean seen, looted;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("kind", kind.ordinal());
            t.putLong("pos", pos.asLong());
            if (chest != null) t.putLong("chest", chest.asLong());
            t.putBoolean("seen", seen);
            t.putBoolean("looted", looted);
            return t;
        }

        static Wreck load(CompoundTag t) {
            Wreck w = new Wreck();
            w.kind = Kind.values()[Math.min(t.getInt("kind"), Kind.values().length - 1)];
            w.pos = BlockPos.of(t.getLong("pos"));
            if (t.contains("chest")) w.chest = BlockPos.of(t.getLong("chest"));
            w.seen = t.getBoolean("seen");
            w.looted = t.getBoolean("looted");
            return w;
        }
    }

    public final List<Wreck> wrecks = new ArrayList<>();

    public static Wrecks get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Wrecks::new, Wrecks::load, null), NAME);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 100 != 41) return;
        if (!Config.WRECKS.get()) return;
        Wrecks d = get(level);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            for (Wreck w : d.wrecks)
                if (!w.seen && p.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(w.pos)) < FOUND) {
                    w.seen = true;
                    d.setDirty();
                    RadioCalls.say(p, Component.translatable("message.modernarms.wreck.found",
                            Component.translatable("wreck.modernarms." + w.kind.name().toLowerCase(java.util.Locale.ROOT))), RadioCalls.Kind.INFO);
                }
            if (!level.getBiome(p.blockPosition()).is(BiomeTags.IS_OCEAN) || level.random.nextInt(6) != 0) continue;
            tryPlace(level, d, p, level.random);
        }
    }

    /** A wreck somewhere off the player, out of sight, on a sea bed deep enough. */
    @Nullable
    public static Wreck tryPlace(ServerLevel level, Wrecks d, ServerPlayer p, RandomSource rnd) {
        double a = rnd.nextDouble() * Math.PI * 2, r = MIN + rnd.nextDouble() * (MAX - MIN);
        BlockPos col = new BlockPos(p.getBlockX() + (int) (Math.cos(a) * r), 0, p.getBlockZ() + (int) (Math.sin(a) * r));
        for (Wreck w : d.wrecks) if (Math.hypot(w.pos.getX() - col.getX(), w.pos.getZ() - col.getZ()) < APART) return null;
        if (!level.isLoaded(col) || !level.areEntitiesLoaded(ChunkPos.asLong(col))) return null;
        for (ServerPlayer o : level.players()) if (Math.hypot(o.getX() - col.getX(), o.getZ() - col.getZ()) < UNSEEN) return null;
        if (!level.getBiome(col.atY(level.getSeaLevel())).is(BiomeTags.IS_OCEAN)) return null;
        BlockPos bed = level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, col);
        BlockPos top = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, col);
        if (top.getY() - bed.getY() < DEPTH || !level.getFluidState(bed).isSource()) return null;
        Wreck w = new Wreck();
        w.kind = Kind.values()[rnd.nextInt(Kind.values().length)];
        w.pos = bed;
        build(level, w, rnd);
        d.wrecks.add(w);
        d.setDirty();
        return w;
    }

    /** Builds the wreck at its place on the sea bed (blocks into the water, the water kept round them). */
    public static void build(ServerLevel level, Wreck w, RandomSource rnd) {
        BlockPos b = w.pos;
        Direction along = rnd.nextBoolean() ? Direction.EAST : Direction.SOUTH;
        Direction side = along.getClockWise();
        switch (w.kind) {
            case HELICOPTER -> {
                BlockState skin = Blocks.GREEN_CONCRETE.defaultBlockState(), dark = Blocks.BLACK_CONCRETE.defaultBlockState();
                for (int i = 0; i < 6; i++)
                    for (int s = -1; s <= 1; s++)
                        for (int y = 0; y < 3; y++) {
                            BlockPos at = b.relative(along, i).relative(side, s).above(y);
                            boolean shell = Math.abs(s) == 1 || y == 0 || y == 2 || i == 0 || i == 5;
                            if (shell && rnd.nextFloat() < 0.12f) continue;           // torn open
                            put(level, at, shell ? (i == 5 && y == 1 ? Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState() : skin) : Blocks.WATER.defaultBlockState());
                        }
                for (int i = 1; i <= 6; i++) put(level, b.relative(along, -i).above(1), i < 6 ? skin : dark);
                put(level, b.relative(along, -6).above(2), dark);
                // the rotor blades lie on the bottom
                for (int i = -4; i <= 4; i++) {
                    BlockPos at = bed(level, b.relative(along, 2).relative(side, i + 3));
                    put(level, at, Blocks.IRON_BARS.defaultBlockState());
                }
                w.chest = b.relative(along, 2).above(1);
            }
            case BOAT -> {
                BlockState hull = Blocks.GRAY_CONCRETE.defaultBlockState(), deck = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
                for (int i = 0; i < 11; i++)
                    for (int s = -2; s <= 2; s++)
                        for (int y = 0; y < 3; y++) {
                            int half = i < 2 || i > 9 ? 1 : 2;                       // narrower at bow and stern
                            if (Math.abs(s) > half) continue;
                            BlockPos at = b.relative(along, i).relative(side, s).above(y);
                            boolean shell = Math.abs(s) == half || y == 0;
                            if (shell && rnd.nextFloat() < 0.1f) continue;
                            put(level, at, shell ? hull : Blocks.WATER.defaultBlockState());
                        }
                // the wheelhouse
                for (int i = 4; i < 7; i++)
                    for (int s = -1; s <= 1; s++)
                        for (int y = 3; y < 6; y++) {
                            boolean wall = Math.abs(s) == 1 || i == 4 || i == 6 || y == 5;
                            put(level, b.relative(along, i).relative(side, s).above(y),
                                    wall ? (y == 4 && Math.abs(s) == 1 ? Blocks.GLASS_PANE.defaultBlockState() : deck) : Blocks.WATER.defaultBlockState());
                        }
                put(level, b.relative(along, 5).above(6), Blocks.IRON_BARS.defaultBlockState());
                w.chest = b.relative(along, 5).above(3);
            }
            case CONTAINERS -> {
                BlockState[] walls = {Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.BLUE_TERRACOTTA.defaultBlockState()};
                for (int c = 0; c < 2; c++) {
                    BlockPos o = c == 0 ? b : bed(level, b.relative(side, 5).relative(along, 2));
                    for (int i = 0; i < 6; i++)
                        for (int s = 0; s < 3; s++)
                            for (int y = 0; y < 3; y++) {
                                boolean shell = s == 0 || s == 2 || y == 0 || y == 2 || i == 0 || i == 5;
                                BlockState st = !shell ? Blocks.WATER.defaultBlockState() : i == 0 ? Blocks.IRON_BARS.defaultBlockState() : walls[c];
                                if (i == 0 && y == 1 && s == 1) st = Blocks.WATER.defaultBlockState();   // the doors stand open
                                put(level, o.relative(along, i).relative(side, s).above(y), st);
                            }
                }
                w.chest = b.relative(along, 3).relative(side, 1).above(1);
            }
        }
        level.setBlock(w.chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, along.getOpposite())
                .setValue(ChestBlock.WATERLOGGED, true), 3);
        if (level.getBlockEntity(w.chest) instanceof ChestBlockEntity be) FieldLoot.fill(be, FieldLoot.wreck(rnd), rnd);
    }

    static BlockPos bed(ServerLevel level, BlockPos at) {
        return level.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR, at);
    }

    static void put(ServerLevel level, BlockPos at, BlockState st) {
        if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                && !level.getFluidState(at).isEmpty())
            st = st.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true);
        level.setBlock(at, st, 2);
    }

    @SubscribeEvent
    public static void opened(PlayerInteractEvent.RightClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && p.level().dimension() == Level.OVERWORLD) open(p, e.getPos());
    }

    /** Someone opens what is at pos: if it is ours, it counts. */
    public static void open(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        Wrecks d = get(level);
        for (Wreck w : d.wrecks) {
            if (w.looted || w.chest == null || !w.chest.equals(pos)) continue;
            w.looted = true;
            w.seen = true;
            d.setDirty();
            ServiceRecord.add(p, ServiceRecord.WRECKS, 1);
        }
    }

    public static void markers(ServerLevel level, List<MapMarker> out) {
        for (Wreck w : get(level).wrecks)
            if (w.seen) out.add(new MapMarker(MapMarker.Kind.WRECK, w.pos.getX(), w.pos.getZ(), 0f,
                    "wreck.modernarms." + w.kind.name().toLowerCase(java.util.Locale.ROOT)));
    }

    private static Wrecks load(CompoundTag t, HolderLookup.Provider reg) {
        Wrecks d = new Wrecks();
        for (Tag x : t.getList("wrecks", Tag.TAG_COMPOUND)) d.wrecks.add(Wreck.load((CompoundTag) x));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        for (Wreck w : wrecks) l.add(w.save());
        t.put("wrecks", l);
        return t;
    }
}
