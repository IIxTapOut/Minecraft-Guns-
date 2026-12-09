package de.modernarms.world;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.fob.FobPeace;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapMarker;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Things that happen out in the land, not from the situation table: a light aircraft crashes (a column of smoke,
 * wreckage, a crate with red smoke - scavengers on their way), an abandoned jeep stands somewhere with half a tank,
 * a cut-off soldier calls for help (mercenaries search for him; reach him and he joins you). Each comes as a radio
 * call with distance and direction and as a yellow mark on the map; it is put into the world once someone comes
 * near, and after a day nobody went to see, it is over.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class WorldEvents extends SavedData {
    private static final String NAME = "modernarms_world_events";
    public enum Type { CRASH, JEEP, DISTRESS }
    public static final int MIN = 150, MAX = 300, NEAR = 96;
    public static final long STAY = 24000;

    public static final class Event {
        public int id;
        public Type type;
        public BlockPos pos;
        public long until;
        public boolean placed, done;
        @Nullable public BlockPos crate;
        public final List<UUID> entities = new ArrayList<>();

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id);
            t.putInt("type", type.ordinal());
            t.putLong("pos", pos.asLong());
            t.putLong("until", until);
            t.putBoolean("placed", placed);
            t.putBoolean("done", done);
            if (crate != null) t.putLong("crate", crate.asLong());
            ListTag l = new ListTag();
            for (UUID u : entities) {
                CompoundTag c = new CompoundTag();
                c.putUUID("id", u);
                l.add(c);
            }
            t.put("entities", l);
            return t;
        }

        static Event load(CompoundTag t) {
            Event e = new Event();
            e.id = t.getInt("id");
            e.type = Type.values()[Math.min(t.getInt("type"), Type.values().length - 1)];
            e.pos = BlockPos.of(t.getLong("pos"));
            e.until = t.getLong("until");
            e.placed = t.getBoolean("placed");
            e.done = t.getBoolean("done");
            if (t.contains("crate")) e.crate = BlockPos.of(t.getLong("crate"));
            for (Tag x : t.getList("entities", Tag.TAG_COMPOUND)) e.entities.add(((CompoundTag) x).getUUID("id"));
            return e;
        }
    }

    public final List<Event> events = new ArrayList<>();
    long next;
    int nextId = 1;

    public static WorldEvents get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(WorldEvents::new, WorldEvents::load, null), NAME);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 9) return;
        if (!Config.WORLD_EVENTS.get()) return;
        WorldEvents d = get(level);
        long now = level.getGameTime();
        if (d.next == 0) d.next = now + interval(level.random);
        if (now >= d.next && d.events.stream().noneMatch(x -> !x.done)) {
            d.next = now + interval(level.random);
            ServerPlayer p = pick(level);
            if (p != null) start(level, p, Type.values()[level.random.nextInt(Type.values().length)]);
        }
        for (Event ev : d.events) update(level, d, ev, now);
        d.events.removeIf(ev -> ev.done && now > ev.until + 2400);
        d.setDirty();
    }

    static long interval(RandomSource rnd) {
        return (long) (Config.WORLD_EVENT_MINUTES.get() * 1200L * (0.6 + rnd.nextDouble() * 0.8));
    }

    /** Someone out in the land (not in the base, on the ground of the overworld). */
    @Nullable
    static ServerPlayer pick(ServerLevel level) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players())
            if (!p.isSpectator() && !FobPeace.inBase(level, p.blockPosition()) && p.getY() > level.getSeaLevel() - 20) out.add(p);
        return out.isEmpty() ? null : out.get(level.random.nextInt(out.size()));
    }

    /** An event 150 to 300 blocks from the player, on land; the radio call. */
    @Nullable
    public static Event start(ServerLevel level, ServerPlayer p, Type type) {
        WorldEvents d = get(level);
        RandomSource rnd = level.random;
        for (int tries = 0; tries < 24; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = MIN + rnd.nextDouble() * (MAX - MIN);
            int x = p.getBlockX() + (int) (Math.cos(a) * r), z = p.getBlockZ() + (int) (Math.sin(a) * r);
            var biome = level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(x >> 2, level.getSeaLevel() >> 2, z >> 2,
                    level.getChunkSource().randomState().sampler());
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER)) continue;
            if (FobPeace.inBase(level, new BlockPos(x, level.getSeaLevel(), z))) continue;
            Event ev = new Event();
            ev.id = d.nextId++;
            ev.type = type;
            ev.pos = new BlockPos(x, level.getSeaLevel(), z);
            ev.until = level.getGameTime() + STAY;
            d.events.add(ev);
            d.setDirty();
            double dx = x - p.getX(), dz = z - p.getZ();
            Component msg = Component.translatable("message.modernarms.event." + type.name().toLowerCase(java.util.Locale.ROOT),
                    Math.round(Math.hypot(dx, dz) / 10.0) * 10, Component.translatable("direction.modernarms." + Outposts.direction(dx, dz)));
            for (ServerPlayer o : level.players())
                if (o == p || o.distanceTo(p) < 200) RadioCalls.say(o, msg, type == Type.DISTRESS ? RadioCalls.Kind.CONTACT : RadioCalls.Kind.INFO);
            return ev;
        }
        return null;
    }

    public static void update(ServerLevel level, WorldEvents d, Event ev, long now) {
        if (ev.done) return;
        if (now > ev.until) {
            // nobody came: what was put there goes when nobody looks
            ev.done = true;
            for (UUID id : ev.entities)
                if (level.getEntity(id) instanceof Entity en && en.isAlive() && nearest(level, en.position()) > 64
                        && !(en instanceof SoldierEntity s && s.getOwnerUUID() != null)) {
                    en.ejectPassengers();
                    en.discard();
                }
            return;
        }
        BlockPos at = ev.pos;
        if (!ev.placed) {
            if (level.isLoaded(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)) && nearest(level, Vec3.atCenterOf(at)) < NEAR) place(level, ev);
            return;
        }
        switch (ev.type) {
            case JEEP -> {
                // over once someone gets in
                for (UUID id : ev.entities)
                    if (level.getEntity(id) instanceof VehicleEntity v && v.getPassengers().stream().anyMatch(x -> x instanceof ServerPlayer)) {
                        ev.done = true;
                        if (v.getFirstPassenger() instanceof ServerPlayer p) ServiceRecord.add(p, ServiceRecord.EVENTS, 1);
                    }
            }
            case DISTRESS -> {
                SoldierEntity s = null;
                for (UUID id : ev.entities) if (level.getEntity(id) instanceof SoldierEntity x && x.isAlive()) s = x;
                if (s == null) {
                    // was he killed? (loaded but not there)
                    if (level.isLoaded(at) && level.areEntitiesLoaded(ChunkPos.asLong(at)) && !ev.entities.isEmpty()
                            && level.getEntity(ev.entities.getFirst()) == null) {
                        ev.done = true;
                        for (ServerPlayer p : level.players())
                            if (p.position().distanceTo(Vec3.atCenterOf(at)) < 160) RadioCalls.say(p, Component.translatable("message.modernarms.event.distress_lost"), RadioCalls.Kind.CONTACT);
                    }
                    return;
                }
                if (s.getOwnerUUID() != null) return;
                ServerPlayer p = null;
                for (ServerPlayer o : level.players()) if (o.distanceTo(s) < 4 && !o.isSpectator()) p = o;
                if (p == null) return;
                boolean enemies = !level.getEntitiesOfClass(MercenaryEntity.class, s.getBoundingBox().inflate(16), Entity::isAlive).isEmpty();
                if (enemies) {
                    p.displayClientMessage(Component.translatable("message.modernarms.event.distress_enemies"), true);
                    return;
                }
                s.setInvulnerable(false);
                s.setOwner(p);
                s.orderFollow();
                ev.done = true;
                ServiceRecord.add(p, ServiceRecord.EVENTS, 1);
                RadioCalls.say(p, Component.translatable("message.modernarms.event.distress_saved", s.getDisplayName()), RadioCalls.Kind.GOOD);
            }
            default -> {}
        }
    }

    static double nearest(ServerLevel level, Vec3 at) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) if (!p.isSpectator()) best = Math.min(best, Math.hypot(p.getX() - at.x, p.getZ() - at.z));
        return best;
    }

    /** Puts the event into the world. */
    public static void place(ServerLevel level, Event ev) {
        BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ev.pos);
        ev.pos = g;
        ev.placed = true;
        RandomSource rnd = level.random;
        switch (ev.type) {
            case CRASH -> {
                crashSite(level, ev, g, rnd);
                if (rnd.nextFloat() < 0.65f) {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    BlockPos from = g.offset((int) (Math.cos(a) * 30), 0, (int) (Math.sin(a) * 30));
                    if (!level.isLoaded(from)) from = g.offset(12, 0, 0);
                    for (MercenaryEntity m : MercenaryRaids.squad(level, from, MercenaryRaids.roles(2 + rnd.nextInt(2)), g)) {
                        m.setRaidCenter(null);
                        m.setHome(g);
                        ev.entities.add(m.getUUID());
                    }
                }
            }
            case JEEP -> {
                VehicleEntity v = ModEntities.VEHICLES.get(VehicleType.JEEP).get().create(level);
                if (v != null) {
                    v.moveTo(g.getX() + 0.5, g.getY() + 0.1, g.getZ() + 0.5, rnd.nextFloat() * 360f, 0f);
                    v.initNew();
                    v.setFuel(v.fuelCapacity() * (0.35f + rnd.nextFloat() * 0.3f));
                    v.setHealth(v.maxHealth() * (0.55f + rnd.nextFloat() * 0.3f));
                    level.addFreshEntity(v);
                    ev.entities.add(v.getUUID());
                }
                // the crew's things lying about
                BlockPos bag = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.offset(3, 0, 1));
                level.setBlock(bag, ModBlocks.SANDBAGS.get().defaultBlockState(), 3);
            }
            case DISTRESS -> {
                SoldierEntity s = ModEntities.SOLDIER.get().create(level);
                if (s != null) {
                    s.moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, rnd.nextFloat() * 360f, 0f);
                    s.setRole(rnd.nextBoolean() ? SoldierRole.RIFLEMAN : SoldierRole.RADIO);
                    s.finalizeSpawn(level, level.getCurrentDifficultyAt(g), MobSpawnType.EVENT, null);
                    s.setHealth(s.getMaxHealth() * 0.4f);
                    s.setPersistenceRequired();
                    s.setCustomName(Component.translatable("entity.modernarms.stranded"));
                    // pinned down in cover: they cannot get at him, but he cannot get away either
                    s.setInvulnerable(true);
                    level.addFreshEntity(s);
                    s.orderHold(s.position());
                    ev.entities.add(s.getUUID());
                }
                double a = rnd.nextDouble() * Math.PI * 2;
                BlockPos from = g.offset((int) (Math.cos(a) * 22), 0, (int) (Math.sin(a) * 22));
                if (!level.isLoaded(from)) from = g.offset(14, 0, 0);
                for (MercenaryEntity m : MercenaryRaids.squad(level, from, MercenaryRaids.roles(3), from)) {
                    m.setRaidCenter(null);
                    m.setHome(from);
                    ev.entities.add(m.getUUID());
                }
            }
        }
    }

    /** A light aircraft come down: the fuselage in the ground, a wing torn off, the tail, smoke and a crate. */
    static void crashSite(ServerLevel level, Event ev, BlockPos g, RandomSource rnd) {
        boolean along = rnd.nextBoolean();
        BlockState body = Blocks.WHITE_CONCRETE.defaultBlockState(), dark = Blocks.GRAY_CONCRETE.defaultBlockState();
        for (int i = -3; i <= 3; i++) {
            BlockPos p = along ? g.offset(i, 0, 0) : g.offset(0, 0, i);
            p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            level.setBlock(p.below(), Blocks.COARSE_DIRT.defaultBlockState(), 3);
            level.setBlock(p, i == 3 ? dark : body, 3);
            if (Math.abs(i) < 2) level.setBlock(p.above(), i == 0 ? Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState() : body, 3);
        }
        // the tail up, a wing beside the fuselage
        BlockPos tail = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, along ? g.offset(-4, 0, 0) : g.offset(0, 0, -4));
        level.setBlock(tail, body, 3);
        level.setBlock(tail.above(), Blocks.RED_CONCRETE.defaultBlockState(), 3);
        for (int k = 1; k <= 4; k++) {
            BlockPos w = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, along ? g.offset(rnd.nextInt(3) - 1, 0, 2 + k) : g.offset(2 + k, 0, rnd.nextInt(3) - 1));
            level.setBlock(w, Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), 3);
        }
        // the engine burns: a smoke column to find it by
        BlockPos fire = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, along ? g.offset(4, 0, 0) : g.offset(0, 0, 4));
        level.setBlock(fire, Blocks.HAY_BLOCK.defaultBlockState(), 3);
        level.setBlock(fire.above(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, true).setValue(CampfireBlock.LIT, true), 3);
        for (int k = 0; k < 4; k++) {
            BlockPos debris = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.offset(rnd.nextInt(11) - 5, 0, rnd.nextInt(11) - 5));
            if (level.getBlockState(debris).isAir()) level.setBlock(debris, (k % 2 == 0 ? Blocks.IRON_BARS : Blocks.IRON_TRAPDOOR).defaultBlockState(), 3);
        }
        // the cargo: a crate with red smoke
        BlockPos crate = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, along ? g.offset(0, 0, -2) : g.offset(-2, 0, 0));
        level.setBlock(crate, ModBlocks.SUPPLY_CRATE.get().defaultBlockState(), 3);
        if (level.getBlockEntity(crate) instanceof de.modernarms.supply.SupplyCrateBlockEntity be) {
            List<net.minecraft.world.item.ItemStack> loot = new ArrayList<>(FieldLoot.rareGun(rnd));
            loot.add(new net.minecraft.world.item.ItemStack(de.modernarms.registry.ModItems.BANDAGE.get(), 3));
            loot.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 4 + rnd.nextInt(6)));
            loot.add(new net.minecraft.world.item.ItemStack(de.modernarms.registry.ModItems.PARACHUTE.get()));
            FieldLoot.fill(be, loot, rnd);
            be.startSmoke();
        }
        ev.crate = crate;
    }

    /** The crash site's crate opened: done. */
    @SubscribeEvent
    public static void opened(PlayerInteractEvent.RightClickBlock e) {
        if (e.getEntity() instanceof ServerPlayer p && p.level().dimension() == Level.OVERWORLD) open(p, e.getPos());
    }

    /** Someone opens what is at pos: if it is ours, it counts. */
    public static void open(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        WorldEvents d = get(level);
        for (Event ev : d.events) {
            if (ev.done || ev.crate == null || !ev.crate.equals(pos)) continue;
            ev.done = true;
            d.setDirty();
            ServiceRecord.add(p, ServiceRecord.EVENTS, 1);
        }
    }

    /** The map: open events. */
    public static void markers(ServerLevel level, List<MapMarker> out) {
        for (Event ev : get(level).events)
            if (!ev.done) out.add(new MapMarker(MapMarker.Kind.EVENT, ev.pos.getX(), ev.pos.getZ(), 0f,
                    "event.modernarms." + ev.type.name().toLowerCase(java.util.Locale.ROOT)));
    }

    private static WorldEvents load(CompoundTag t, HolderLookup.Provider reg) {
        WorldEvents d = new WorldEvents();
        for (Tag x : t.getList("events", Tag.TAG_COMPOUND)) d.events.add(Event.load((CompoundTag) x));
        d.next = t.getLong("next");
        d.nextId = Math.max(1, t.getInt("nextId"));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        for (Event ev : events) l.add(ev.save());
        t.put("events", l);
        t.putLong("next", next);
        t.putInt("nextId", nextId);
        return t;
    }
}
