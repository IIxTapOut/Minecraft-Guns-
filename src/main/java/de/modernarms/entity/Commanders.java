package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.map.Recon;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A high-value target: now and then (on average every {@link Config#COMMANDER_DAYS} days, once there is a base) a
 * mercenary commander with a bodyguard of four moves through the land, from one place to the next, for three days.
 * Radio intercepts report roughly where - a circle of 150 blocks on the map, renewed every five minutes; close up
 * (64 blocks) he is marked where he is. He walks on even when nobody is near (as a point on the map); within 96 blocks
 * he and his guard are there in the world. Taken out: his kit (emeralds, a blueprint, grenades) and his papers,
 * which give away the enemy sites within 900 blocks of where he fell.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Commanders extends SavedData {
    private static final String NAME = "modernarms_commanders";
    public static final int MIN_RANGE = 500, MAX_RANGE = 1200, GUARDS = 4, NEAR = 96, GONE = 160, SEEN = 64, HINT = 150, PAPERS = 900;
    public static final long STAY = 72000, HINT_EVERY = 6000;
    /** Blocks he covers per second while nobody is near. */
    public static final double PACE = 1.0;
    private static final String[] NAMES = {"Volkhov", "Rask", "Morane", "Draganov", "Kessler", "Saber", "Vance", "Orlik"};

    // the commander under way (active), where he is as a point, where he goes, his bodyguard left
    public boolean active;
    public double x, z, toX, toZ;
    public long until, next, hinted;
    public double hintX, hintZ;
    public int guards = GUARDS;
    public String name = "";
    @Nullable public UUID commander;
    public final List<UUID> guard = new ArrayList<>();

    public static Commanders get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(Commanders::new, Commanders::load, null), NAME);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 11) return;
        if (!Config.COMMANDERS.get() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        BlockPos base = Outposts.baseCentre(level);
        if (base == null) return;
        Commanders d = get(level);
        long now = level.getGameTime();
        if (!d.active) {
            if (d.next == 0) d.next = now + interval(level.random);
            if (now >= d.next) start(level, d, base);
            d.setDirty();
            return;
        }
        update(level, d, now);
        d.setDirty();
    }

    static long interval(RandomSource rnd) {
        return (long) (Config.COMMANDER_DAYS.get() * 24000L * (0.7 + rnd.nextDouble() * 0.6));
    }

    /** A commander comes into the land: somewhere 500 to 1200 blocks from the base, on land. */
    public static boolean start(ServerLevel level, Commanders d, BlockPos base) {
        RandomSource rnd = level.random;
        for (int tries = 0; tries < 30; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = MIN_RANGE + rnd.nextDouble() * (MAX_RANGE - MIN_RANGE);
            double x = base.getX() + Math.cos(a) * r, z = base.getZ() + Math.sin(a) * r;
            var biome = level.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome((int) x >> 2, level.getSeaLevel() >> 2, (int) z >> 2,
                    level.getChunkSource().randomState().sampler());
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER)) continue;
            d.active = true;
            d.x = x;
            d.z = z;
            d.until = level.getGameTime() + STAY;
            d.guards = GUARDS;
            d.commander = null;
            d.guard.clear();
            d.name = NAMES[rnd.nextInt(NAMES.length)];
            destination(level, d, base);
            hint(level, d, true);
            d.setDirty();
            return true;
        }
        d.next = level.getGameTime() + 24000;
        return false;
    }

    /** Where he goes next: a known enemy site now and then, else a point 200 to 400 blocks on, staying off the base. */
    static void destination(ServerLevel level, Commanders d, BlockPos base) {
        RandomSource rnd = level.random;
        List<BlockPos> sites = new ArrayList<>();
        for (BlockPos s : MapIntel.sites(level)) {
            MapMarker.Kind k = MapIntel.kindAt(level, s);
            if (k != null && !k.cleared() && (k == MapMarker.Kind.CAMP || k == MapMarker.Kind.CHECKPOINT || k == MapMarker.Kind.BUNKER
                    || k == MapMarker.Kind.BASE || k == MapMarker.Kind.BASE_SPOTTED) && Math.hypot(s.getX() - d.x, s.getZ() - d.z) < 800)
                sites.add(s);
        }
        if (!sites.isEmpty() && rnd.nextFloat() < 0.6f) {
            BlockPos s = sites.get(rnd.nextInt(sites.size()));
            d.toX = s.getX();
            d.toZ = s.getZ();
            return;
        }
        for (int tries = 0; tries < 20; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = 200 + rnd.nextDouble() * 200;
            double tx = d.x + Math.cos(a) * r, tz = d.z + Math.sin(a) * r;
            if (Math.hypot(tx - base.getX(), tz - base.getZ()) < MIN_RANGE * 0.8) continue;
            d.toX = tx;
            d.toZ = tz;
            return;
        }
        d.toX = d.x;
        d.toZ = d.z;
    }

    /** The commander under way: walks on as a point, is put into the world when someone comes near, taken out again. */
    static void update(ServerLevel level, Commanders d, long now) {
        BlockPos base = Outposts.baseCentre(level);
        MercenaryEntity cmd = d.commander == null ? null : level.getEntity(d.commander) instanceof MercenaryEntity m && m.isAlive() ? m : null;
        if (cmd != null) {
            d.x = cmd.getX();
            d.z = cmd.getZ();
            d.guard.removeIf(id -> !(level.getEntity(id) instanceof Entity g) || !g.isAlive());
            d.guards = d.guard.size();
            // his guard keeps round him; he walks on while not fighting
            for (UUID id : d.guard) if (level.getEntity(id) instanceof MercenaryEntity g) g.setHome(cmd.blockPosition());
            if (cmd.getTarget() == null && (now / 20) % 2 == 0) cmd.getNavigation().moveTo(d.toX, cmd.getY(), d.toZ, 0.7);
            if (Math.hypot(d.toX - d.x, d.toZ - d.z) < 12 && base != null) destination(level, d, base);
            if (nearest(level, d.x, d.z) > GONE) despawn(level, d, cmd);
        } else {
            if (d.commander != null && level.isLoaded(BlockPos.containing(d.x, 64, d.z)) && level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.containing(d.x, 64, d.z)))) {
                // he was in the world and is not any more: killed outside the death event (a command); he is gone
                d.commander = null;
            }
            if (now > d.until) {
                end(level, d, Component.translatable("message.modernarms.commander.left", d.name), RadioCalls.Kind.INFO);
                return;
            }
            double dx = d.toX - d.x, dz = d.toZ - d.z, len = Math.hypot(dx, dz);
            if (len < 12 && base != null) destination(level, d, base);
            else if (len > 0) {
                d.x += dx / len * PACE;
                d.z += dz / len * PACE;
            }
            BlockPos at = BlockPos.containing(d.x, 64, d.z);
            if (nearest(level, d.x, d.z) < NEAR && level.isLoaded(at) && level.areEntitiesLoaded(ChunkPos.asLong(at))) spawn(level, d);
        }
        if (now - d.hinted >= HINT_EVERY) hint(level, d, false);
    }

    static double nearest(ServerLevel level, double x, double z) {
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) if (!p.isSpectator()) best = Math.min(best, Math.hypot(p.getX() - x, p.getZ() - z));
        return best;
    }

    /** He and what is left of his guard, where he is. */
    public static void spawn(ServerLevel level, Commanders d) {
        BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(d.x, 64, d.z));
        MercenaryEntity c = ModEntities.MERCENARY.get().create(level);
        if (c == null) return;
        c.moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
        c.setRole(MercenaryRole.OFFICER);
        c.finalizeSpawn(level, level.getCurrentDifficultyAt(g), MobSpawnType.EVENT, null);
        c.getAttribute(Attributes.MAX_HEALTH).setBaseValue(c.getMaxHealth() * 3);
        c.setHealth(c.getMaxHealth());
        c.setCustomName(Component.translatable("entity.modernarms.commander", d.name));
        c.setCustomNameVisible(true);
        c.setPersistenceRequired();
        c.setRaidCenter(null);
        c.addTag("modernarms_commander");
        level.addFreshEntity(c);
        d.commander = c.getUUID();
        d.guard.clear();
        List<MercenaryRole> roles = new ArrayList<>(List.of(MercenaryRole.HEAVY, MercenaryRole.SNIPER, MercenaryRole.RIFLEMAN, MercenaryRole.RIFLEMAN));
        for (MercenaryEntity m : MercenaryRaids.squad(level, g, roles.subList(0, Math.max(0, Math.min(roles.size(), d.guards))), g)) {
            m.setRaidCenter(null);
            m.setHome(g);
            m.addTag("modernarms_guard");
            d.guard.add(m.getUUID());
        }
    }

    /** Out of the world again (nobody near): he goes on as a point. */
    static void despawn(ServerLevel level, Commanders d, MercenaryEntity cmd) {
        for (UUID id : d.guard) if (level.getEntity(id) instanceof Entity g) g.discard();
        d.guards = d.guard.size();
        d.guard.clear();
        cmd.discard();
        d.commander = null;
    }

    /** A new rough fix: a circle round a point near him; a radio call the first time and when asked to. */
    static void hint(ServerLevel level, Commanders d, boolean call) {
        double a = level.random.nextDouble() * Math.PI * 2, r = level.random.nextDouble() * (HINT - 30);
        d.hintX = d.x + Math.cos(a) * r;
        d.hintZ = d.z + Math.sin(a) * r;
        d.hinted = level.getGameTime();
        BlockPos base = Outposts.baseCentre(level);
        if (!call || base == null) return;
        double dx = d.hintX - base.getX(), dz = d.hintZ - base.getZ();
        Component msg = Component.translatable("message.modernarms.commander.new", d.name, Math.round(Math.hypot(dx, dz) / 50.0) * 50,
                Component.translatable("direction.modernarms." + Outposts.direction(dx, dz)));
        for (ServerPlayer p : level.players()) RadioCalls.say(p, msg, RadioCalls.Kind.INFO);
    }

    static void end(ServerLevel level, Commanders d, Component msg, RadioCalls.Kind kind) {
        d.active = false;
        d.commander = null;
        d.guard.clear();
        d.next = level.getGameTime() + interval(level.random);
        for (ServerPlayer p : level.players()) RadioCalls.say(p, msg, kind);
        d.setDirty();
    }

    /** The map: the rough circle, and him where he is if somebody is close. */
    public static void markers(ServerLevel level, ServerPlayer p, List<MapMarker> out) {
        Commanders d = get(level);
        if (!d.active) return;
        out.add(new MapMarker(MapMarker.Kind.HVT_AREA, (int) d.hintX, (int) d.hintZ, 0f, "entity.modernarms.commander|" + d.name));
        if (d.commander != null && level.getEntity(d.commander) instanceof MercenaryEntity c && p.distanceTo(c) < SEEN)
            out.add(new MapMarker(MapMarker.Kind.HVT, c.getBlockX(), c.getBlockZ(), 0f, "entity.modernarms.commander|" + d.name));
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel level) || !e.getEntity().getTags().contains("modernarms_commander")) return;
        Commanders d = get(level);
        if (!d.active || !e.getEntity().getUUID().equals(d.commander)) return;
        Vec3 at = e.getEntity().position();
        // his kit
        List<ItemStack> kit = new ArrayList<>(List.of(new ItemStack(Items.EMERALD, 24), new ItemStack(ModItems.FRAG_GRENADE.get(), 4)));
        var all = de.modernarms.gun.Blueprint.values();
        kit.add(new ItemStack(ModItems.BLUEPRINTS.get(all[level.random.nextInt(all.length)]).get()));
        for (ItemStack st : kit) level.addFreshEntity(new ItemEntity(level, at.x, at.y + 0.5, at.z, st));
        // his papers
        int found = Recon.sites(level, new Recon.Area("papers", (int) at.x, (int) at.z, PAPERS, Component.empty(), null));
        if (e.getSource().getEntity() instanceof ServerPlayer p) ServiceRecord.add(p, ServiceRecord.COMMANDERS, 1);
        else for (ServerPlayer p : level.players()) if (p.position().distanceTo(at) < 64) ServiceRecord.add(p, ServiceRecord.COMMANDERS, 1);
        end(level, d, Component.translatable("message.modernarms.commander.down", d.name, found), RadioCalls.Kind.GOOD);
    }

    private static Commanders load(CompoundTag t, HolderLookup.Provider reg) {
        Commanders d = new Commanders();
        d.active = t.getBoolean("active");
        d.x = t.getDouble("x");
        d.z = t.getDouble("z");
        d.toX = t.getDouble("toX");
        d.toZ = t.getDouble("toZ");
        d.until = t.getLong("until");
        d.next = t.getLong("next");
        d.hinted = t.getLong("hinted");
        d.hintX = t.getDouble("hintX");
        d.hintZ = t.getDouble("hintZ");
        d.guards = t.getInt("guards");
        d.name = t.getString("name");
        // in the world at saving: he comes back as a point (the entities were saved with the chunks and are dropped)
        if (t.hasUUID("commander")) d.commander = t.getUUID("commander");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        t.putBoolean("active", active);
        t.putDouble("x", x);
        t.putDouble("z", z);
        t.putDouble("toX", toX);
        t.putDouble("toZ", toZ);
        t.putLong("until", until);
        t.putLong("next", next);
        t.putLong("hinted", hinted);
        t.putDouble("hintX", hintX);
        t.putDouble("hintZ", hintZ);
        t.putInt("guards", guards);
        t.putString("name", name);
        if (commander != null) t.putUUID("commander", commander);
        return t;
    }
}
