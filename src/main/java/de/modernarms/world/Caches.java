package de.modernarms.world;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapMarker;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Hidden weapons caches. A mercenary taken out by a player now and then carries a note: "box buried under a cairn,
 * about 250 m north-east of here, in the savanna". Reading it (right-click) gives the hint again and puts a search
 * area (40 blocks round) on the military map. The box is dug in where the note says once someone comes near: a cairn
 * of cobblestone beside a patch of coarse dirt, the chest under it, with a rare gun, an attachment, emeralds, often
 * a blueprint and grenades. Opening it counts it as found.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Caches extends SavedData {
    private static final String NAME = "modernarms_caches";
    public static final int MIN = 120, MAX = 320, AREA = 40, NEAR = 64, KEEP = 24;
    public static final float NOTE_CHANCE = 0.08f;

    public static final class Cache {
        public int id;
        public int x, z;
        /** Where the note was found (the hint counts from there), the biome there, the centre of the search area. */
        public int fromX, fromZ, areaX, areaZ;
        public String biome = "";
        public boolean placed, read, found;
        @Nullable public BlockPos chest;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            t.putInt("x", x);
            t.putInt("z", z);
            t.putInt("fx", fromX);
            t.putInt("fz", fromZ);
            t.putInt("ax", areaX);
            t.putInt("az", areaZ);
            t.putString("biome", biome);
            t.putBoolean("placed", placed);
            t.putBoolean("read", read);
            t.putBoolean("found", found);
            if (chest != null) t.putLong("chest", chest.asLong());
            return t;
        }

        static Cache load(CompoundTag t) {
            Cache c = new Cache();
            c.id = t.getInt("id");
            c.x = t.getInt("x");
            c.z = t.getInt("z");
            c.fromX = t.getInt("fx");
            c.fromZ = t.getInt("fz");
            c.areaX = t.getInt("ax");
            c.areaZ = t.getInt("az");
            c.biome = t.getString("biome");
            c.placed = t.getBoolean("placed");
            c.read = t.getBoolean("read");
            c.found = t.getBoolean("found");
            if (t.contains("chest")) c.chest = BlockPos.of(t.getLong("chest"));
            return c;
        }
    }

    public final List<Cache> caches = new ArrayList<>();
    int nextId = 1;

    public static Caches get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Caches::new, Caches::load, null), NAME);
    }

    @Nullable
    public Cache byId(int id) {
        for (Cache c : caches) if (c.id == id) return c;
        return null;
    }

    /** A mercenary taken out by a player: now and then he had a note on him. */
    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof MercenaryEntity m) || !(m.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!Config.CACHES.get() || !(e.getSource().getEntity() instanceof ServerPlayer) || level.random.nextFloat() >= NOTE_CHANCE) return;
        Cache c = create(level, m.blockPosition(), level.random);
        if (c == null) return;
        level.addFreshEntity(new ItemEntity(level, m.getX(), m.getY() + 0.5, m.getZ(), note(c)));
    }

    /** A new cache 120 to 320 blocks from where the note turns up, on land. */
    @Nullable
    public static Cache create(ServerLevel level, BlockPos from, RandomSource rnd) {
        Caches d = get(level);
        for (int tries = 0; tries < 24; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = MIN + rnd.nextDouble() * (MAX - MIN);
            int x = from.getX() + (int) (Math.cos(a) * r), z = from.getZ() + (int) (Math.sin(a) * r);
            var biome = level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(x >> 2, level.getSeaLevel() >> 2, z >> 2,
                    level.getChunkSource().randomState().sampler());
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)) continue;
            Cache c = new Cache();
            c.id = d.nextId++;
            c.x = x;
            c.z = z;
            c.fromX = from.getX();
            c.fromZ = from.getZ();
            double ja = rnd.nextDouble() * Math.PI * 2, jr = rnd.nextDouble() * (AREA - 12);
            c.areaX = x + (int) (Math.cos(ja) * jr);
            c.areaZ = z + (int) (Math.sin(ja) * jr);
            c.biome = biome.unwrapKey().map(k -> "biome." + k.location().getNamespace() + "." + k.location().getPath()).orElse("");
            d.caches.add(c);
            // only so many open at once: the oldest unread ones go
            while (d.caches.stream().filter(x0 -> !x0.found).count() > KEEP) {
                Cache old = d.caches.stream().filter(x0 -> !x0.found && !x0.placed).findFirst().orElse(null);
                if (old == null) break;
                d.caches.remove(old);
            }
            d.setDirty();
            return c;
        }
        return null;
    }

    /** The note to a cache. */
    public static ItemStack note(Cache c) {
        ItemStack st = new ItemStack(ModItems.CACHE_NOTE.get());
        CompoundTag t = new CompoundTag();
        t.putInt("cache", c.id);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return st;
    }

    /** The hint on a note, counted from where it was found. */
    public static Component hint(Cache c) {
        int dx = c.x - c.fromX, dz = c.z - c.fromZ;
        int dist = (int) Math.round(Math.hypot(dx, dz) / 50.0) * 50;
        Component biome = c.biome.isEmpty() ? Component.literal("?") : Component.translatable(c.biome);
        return Component.translatable("message.modernarms.cache.hint", dist, Component.translatable("direction.modernarms." + Outposts.direction(dx, dz)),
                biome, c.fromX, c.fromZ);
    }

    /** Reading a note: the hint, and the search area onto the map. */
    public static void read(ServerPlayer p, ItemStack note) {
        ServerLevel level = p.serverLevel();
        CustomData cd = note.get(DataComponents.CUSTOM_DATA);
        Cache c = cd == null ? null : get(level).byId(cd.copyTag().getInt("cache"));
        if (c == null) {
            p.displayClientMessage(Component.translatable("message.modernarms.cache.unreadable").withStyle(ChatFormatting.GRAY), false);
            return;
        }
        if (c.found) {
            p.displayClientMessage(Component.translatable("message.modernarms.cache.emptied").withStyle(ChatFormatting.GRAY), false);
            return;
        }
        p.displayClientMessage(hint(c).copy().withStyle(ChatFormatting.GOLD), false);
        if (!c.read) {
            c.read = true;
            get(level).setDirty();
            p.displayClientMessage(Component.translatable("message.modernarms.cache.on_map").withStyle(ChatFormatting.GRAY), false);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.1f);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 40 != 23) return;
        Caches d = get(level);
        for (Cache c : d.caches) {
            if (c.placed || c.found) continue;
            BlockPos at = new BlockPos(c.x, 64, c.z);
            if (!level.isLoaded(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at))) continue;
            boolean near = false;
            for (ServerPlayer p : level.players()) if (Math.hypot(p.getX() - c.x, p.getZ() - c.z) < NEAR) near = true;
            if (near) {
                bury(level, c);
                d.setDirty();
            }
        }
    }

    /** Digs the box in: the chest a block down under coarse dirt, a cairn of cobblestone beside it. */
    public static void bury(ServerLevel level, Cache c) {
        BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(c.x, 64, c.z));
        // not into water or onto a tree: look round for dry ground
        for (int r = 0; r < 6 && (!level.getFluidState(g.below()).isEmpty() || level.getBlockState(g.below()).is(net.minecraft.tags.BlockTags.LOGS)); r++)
            g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.offset(3, 0, 2));
        BlockPos chest = g.below(2);
        level.setBlock(g.below(), Blocks.COARSE_DIRT.defaultBlockState(), 3);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), 3);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity be) FieldLoot.fill(be, FieldLoot.cache(level.random), level.random);
        BlockPos cairn = g.east();
        cairn = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cairn);
        level.setBlock(cairn, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(cairn.above(), Blocks.COBBLESTONE_WALL.defaultBlockState(), 3);
        c.placed = true;
        c.chest = chest;
    }

    /** Opening the box: found. */
    @SubscribeEvent
    public static void opened(PlayerInteractEvent.RightClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && p.level().dimension() == Level.OVERWORLD) open(p, e.getPos());
    }

    /** Someone opens what is at pos: if it is ours, it counts. */
    public static void open(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        Caches d = get(level);
        for (Cache c : d.caches) {
            if (c.found || c.chest == null || !c.chest.equals(pos)) continue;
            c.found = true;
            d.setDirty();
            ServiceRecord.add(p, ServiceRecord.CACHES, 1);
            RadioCalls.say(p, Component.translatable("message.modernarms.cache.found"), RadioCalls.Kind.GOOD);
        }
    }

    /** The map: search areas of the notes read, not yet found. */
    public static void markers(ServerLevel level, List<MapMarker> out) {
        for (Cache c : get(level).caches)
            if (c.read && !c.found) out.add(new MapMarker(MapMarker.Kind.CACHE_AREA, c.areaX, c.areaZ, 0f, ""));
    }

    private static Caches load(CompoundTag t, HolderLookup.Provider reg) {
        Caches d = new Caches();
        for (Tag x : t.getList("caches", Tag.TAG_COMPOUND)) d.caches.add(Cache.load((CompoundTag) x));
        d.nextId = Math.max(1, t.getInt("next"));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        for (Cache c : caches) l.add(c.save());
        t.put("caches", l);
        t.putInt("next", nextId);
        return t;
    }
}
