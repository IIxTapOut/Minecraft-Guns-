package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Missions from the situation table: three offers a day, somewhere 150 to 350 blocks out from the base. One can be
 * taken on at a time; the enemy is put there when someone comes near, and the reward goes to whoever took it on.
 * <ul>
 *     <li>CAMP: a mercenary squad camps out there - take it out.</li>
 *     <li>CRASH: a supply helicopter came down; mercenaries go through the wreck - drive them off and reach the crate.</li>
 *     <li>RESCUE: they hold a downed pilot - free them and bring them back into the base alive.</li>
 *     <li>CONVOY: two supply trucks (a driver and a gunner each) set off from the main gate for a village or an
 *     outpost; they drive while someone escorts them, and halfway there mercenaries lie in ambush. At least one truck
 *     has to get there.</li>
 *     <li>AIRDROP: a patrol is cut off out there and mercenaries close in - drop it three supply packages from an
 *     aircraft (from at least 15 blocks up); two have to land with the patrol before it falls.</li>
 *     <li>VILLAGE: a village reports mercenaries coming - be there when they arrive (the time is set) and beat off the
 *     waves (two, three on hard), with at least half the villagers alive.</li>
 * </ul>
 * Trucks, crews and patrols left over after a mission leave once nobody is near enough to see it.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Missions {
    public static final String NAME = "modernarms_missions";
    public static final int OFFERS = 4, MIN_RANGE = 150, MAX_RANGE = 350;
    /** How near someone must come before the enemy is put there (the chunks are loaded by then). */
    public static final int SPAWN_RANGE = 96;
    /** Two in-game days to get it done. */
    public static final long TIME = 48000;
    /** New offers once a day (while none is taken on). */
    public static final long REFRESH = 24000;

    /** Soldiers of a mission (truck crews, the cut-off patrol): not the player's to command, not in their squad. */
    public static final int CREW = -1;
    /** Convoy: waypoints this far apart; how near the escort has to stay; how near the goal counts as there. */
    public static final int LEG = 20, ESCORT = 64, ARRIVE = 16;
    /** Airdrop: packages handed out, needed with the patrol, how near the patrol counts, from how high to drop. */
    public static final int PACKAGES = 3, NEEDED = 2, DROP_ZONE = 32, DROP_HEIGHT = 15, PATROL = 4;
    /** Village: the next wave comes when the one before is down to this many or after this long. */
    public static final int WAVE_LEFT = 1, WAVE_TIME = 2400;
    /** Recon: points, how far apart, how near a mark (binoculars, drone, gunner) or a drone flying over must come, how near the guards appear, intel radius. */
    public static final int POINTS = 3, POINT_MIN = 120, POINT_MAX = 200, MARK_NEAR = 24, OVERFLY = 40, POINT_GUARD = 160, POINT_INTEL = 200;

    public enum Type {
        CAMP(5, 7, 12, MIN_RANGE, MAX_RANGE), CRASH(4, 5, 8, MIN_RANGE, MAX_RANGE), RESCUE(4, 5, 10, MIN_RANGE, MAX_RANGE),
        CONVOY(4, 6, 14, 200, 900), AIRDROP(3, 5, 12, 350, 700), VILLAGE(4, 6, 14, 150, 900),
        /** Reconnaissance: squad is the mercenaries at each of the three points. */
        RECON(2, 3, 12, 250, 500);
        public final int minSquad, maxSquad, emeralds, minRange, maxRange;

        Type(int minSquad, int maxSquad, int emeralds, int minRange, int maxRange) {
            this.minSquad = minSquad;
            this.maxSquad = maxSquad;
            this.emeralds = emeralds;
            this.minRange = minRange;
            this.maxRange = maxRange;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Mission {
        public Type type;
        public BlockPos target;
        public int squad, emeralds;
        public boolean blueprint;
        // once taken on
        @Nullable public UUID player;
        public long deadline;
        public boolean spawned, freed;
        public final List<UUID> members = new ArrayList<>();
        @Nullable public UUID pilot;
        @Nullable public BlockPos crate;
        /** What the place is called on the table ("village", or an outpost's label). */
        public String place = "";
        /** A great power the mission is done for (an ally asked for it at the radio desk), or empty. */
        public String patron = "";
        /** Convoy: where it sets off; the trucks, their last places and waypoints; the ambush sprung. */
        @Nullable public BlockPos from;
        public final List<UUID> trucks = new ArrayList<>();
        public long[] truckAt = new long[0];
        public int[] leg = new int[0], stuck = new int[0];
        public boolean ambushed;
        /** Crews and patrols: soldiers of the mission. */
        public final List<UUID> crew = new ArrayList<>();
        /** Airdrop: packages dropped, landed with the patrol. */
        public int dropped, delivered;
        /** Village: when the mercenaries get there, waves sent, villagers when the first came. */
        public long arrival;
        public int wave, villagers = -1;
        public long waveAt;
        /** Recon: the points; which are marked, which have their guards. */
        public long[] points = new long[0];
        public int marked, guarded;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("type", type.ordinal());
            t.putLong("target", target.asLong());
            t.putInt("squad", squad);
            t.putInt("emeralds", emeralds);
            t.putBoolean("blueprint", blueprint);
            if (player != null) t.putUUID("player", player);
            t.putLong("deadline", deadline);
            t.putBoolean("spawned", spawned);
            t.putBoolean("freed", freed);
            ListTag m = new ListTag();
            for (UUID u : members) {
                CompoundTag c = new CompoundTag();
                c.putUUID("id", u);
                m.add(c);
            }
            t.put("members", m);
            if (pilot != null) t.putUUID("pilot", pilot);
            if (crate != null) t.putLong("crate", crate.asLong());
            t.putString("place", place);
            t.putString("patron", patron);
            if (from != null) t.putLong("from", from.asLong());
            t.put("trucks", ids(trucks));
            t.putLongArray("truckAt", truckAt);
            t.putIntArray("leg", leg);
            t.putIntArray("stuck", stuck);
            t.putBoolean("ambushed", ambushed);
            t.put("crew", ids(crew));
            t.putInt("dropped", dropped);
            t.putInt("delivered", delivered);
            t.putLong("arrival", arrival);
            t.putInt("wave", wave);
            t.putInt("villagers", villagers);
            t.putLong("waveAt", waveAt);
            t.putLongArray("points", points);
            t.putInt("marked", marked);
            t.putInt("guarded", guarded);
            return t;
        }

        static Mission load(CompoundTag t) {
            Mission m = new Mission();
            m.type = Type.values()[Mth.clamp(t.getInt("type"), 0, Type.values().length - 1)];
            m.target = BlockPos.of(t.getLong("target"));
            m.squad = t.getInt("squad");
            m.emeralds = t.getInt("emeralds");
            m.blueprint = t.getBoolean("blueprint");
            if (t.hasUUID("player")) m.player = t.getUUID("player");
            m.deadline = t.getLong("deadline");
            m.spawned = t.getBoolean("spawned");
            m.freed = t.getBoolean("freed");
            t.getList("members", Tag.TAG_COMPOUND).forEach(x -> m.members.add(((CompoundTag) x).getUUID("id")));
            if (t.hasUUID("pilot")) m.pilot = t.getUUID("pilot");
            if (t.contains("crate")) m.crate = BlockPos.of(t.getLong("crate"));
            m.place = t.getString("place");
            m.patron = t.getString("patron");
            if (t.contains("from")) m.from = BlockPos.of(t.getLong("from"));
            m.trucks.addAll(ids(t.getList("trucks", Tag.TAG_COMPOUND)));
            m.truckAt = t.getLongArray("truckAt");
            m.leg = t.getIntArray("leg");
            m.stuck = t.getIntArray("stuck");
            if (m.leg.length != m.trucks.size()) m.leg = new int[m.trucks.size()];
            if (m.stuck.length != m.trucks.size()) m.stuck = new int[m.trucks.size()];
            if (m.truckAt.length != m.trucks.size()) m.truckAt = new long[m.trucks.size()];
            m.ambushed = t.getBoolean("ambushed");
            m.crew.addAll(ids(t.getList("crew", Tag.TAG_COMPOUND)));
            m.dropped = t.getInt("dropped");
            m.delivered = t.getInt("delivered");
            m.arrival = t.getLong("arrival");
            m.wave = t.getInt("wave");
            m.villagers = t.contains("villagers") ? t.getInt("villagers") : -1;
            m.waveAt = t.getLong("waveAt");
            m.points = t.getLongArray("points");
            m.marked = t.getInt("marked");
            m.guarded = t.getInt("guarded");
            return m;
        }
    }

    static ListTag ids(List<UUID> list) {
        ListTag m = new ListTag();
        for (UUID u : list) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", u);
            m.add(c);
        }
        return m;
    }

    static List<UUID> ids(ListTag l) {
        List<UUID> out = new ArrayList<>();
        l.forEach(x -> out.add(((CompoundTag) x).getUUID("id")));
        return out;
    }

    public static final class Data extends SavedData {
        public final List<Mission> offers = new ArrayList<>();
        @Nullable public Mission active;
        long nextRefresh;
        int done;
        /** Trucks, crews and patrols of missions that are over: they leave once nobody is near. */
        public final List<UUID> leftover = new ArrayList<>();

        static Data load(CompoundTag t, HolderLookup.Provider reg) {
            Data d = new Data();
            d.leftover.addAll(ids(t.getList("leftover", Tag.TAG_COMPOUND)));
            t.getList("offers", Tag.TAG_COMPOUND).forEach(x -> d.offers.add(Mission.load((CompoundTag) x)));
            if (t.contains("active")) d.active = Mission.load(t.getCompound("active"));
            d.nextRefresh = t.getLong("nextRefresh");
            d.done = t.getInt("done");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
            ListTag l = new ListTag();
            offers.forEach(m -> l.add(m.save()));
            t.put("offers", l);
            if (active != null) t.put("active", active.save());
            t.putLong("nextRefresh", nextRefresh);
            t.putInt("done", done);
            t.put("leftover", ids(leftover));
            return t;
        }
    }

    public static Data data(ServerLevel level) {
        ServerLevel ow = level.getServer().overworld();
        return ow.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), NAME);
    }

    // ------------------------------------------------------------------ offers

    /** Fresh offers if the day is over (or there are none) and nothing is under way. */
    public static void refresh(ServerLevel level, boolean force) {
        Data d = data(level);
        FobManager.Data base = FobManager.data(level);
        if (!base.founded || d.active != null) return;
        long now = level.getGameTime();
        if (!force && !d.offers.isEmpty() && now < d.nextRefresh) return;
        d.offers.clear();
        RandomSource rnd = level.random;
        // places for convoys and village defence: villages round the base (where the generator put them), outposts
        List<BlockPos> villages = Villages.near(level, base.origin, Type.VILLAGE.minRange, Type.VILLAGE.maxRange);
        List<Type> types = new ArrayList<>(List.of(Type.values()));
        java.util.Collections.shuffle(types, new java.util.Random(rnd.nextLong()));
        for (Type type : types) {
            if (d.offers.size() >= OFFERS) break;
            Mission m = new Mission();
            m.type = type;
            if (!place(level, base.origin, m, villages, rnd)) continue;
            m.squad = type.minSquad + rnd.nextInt(type.maxSquad - type.minSquad + 1);
            double dist = Math.sqrt(m.target.distSqr(new BlockPos(base.origin.getX(), m.target.getY(), base.origin.getZ())));
            m.emeralds = Math.max(1, (int) Math.round((type.emeralds + m.squad + (int) (dist / 60)) * de.modernarms.Config.MISSION_REWARD.get()));
            m.blueprint = type == Type.CAMP || rnd.nextFloat() < 0.35f;
            d.offers.add(m);
        }
        d.nextRefresh = now + REFRESH;
        d.setDirty();
    }

    /** Where a mission goes: its target (and for a convoy where it sets off). False if there is no place for it. */
    static boolean place(ServerLevel level, BlockPos origin, Mission m, List<BlockPos> villages, RandomSource rnd) {
        switch (m.type) {
            case CONVOY -> {
                // to a village or an outpost, far enough to be a drive
                List<Object[]> to = new ArrayList<>();
                for (BlockPos v : villages)
                    if (dist(v, origin) >= Type.CONVOY.minRange && dist(v, origin) <= Type.CONVOY.maxRange) to.add(new Object[]{v, "village"});
                for (Outposts.Outpost o : Outposts.all(level))
                    if (o.works() && dist(o.centre(), origin) >= Type.CONVOY.minRange) to.add(new Object[]{o.centre(), o.label()});
                if (to.isEmpty()) return false;
                Object[] pick = to.get(rnd.nextInt(to.size()));
                m.target = (BlockPos) pick[0];
                m.place = (String) pick[1];
                m.from = FobManager.world(level, 95, 0, -12);
                return true;
            }
            case VILLAGE -> {
                if (villages.isEmpty()) return false;
                m.target = villages.get(rnd.nextInt(villages.size()));
                m.place = "village";
                return true;
            }
            case RECON -> {
                // three points round a spot, 120 to 200 blocks apart, each on land
                m.target = site(level, origin, rnd, m.type.minRange, m.type.maxRange);
                List<Long> pts = new ArrayList<>();
                double a0 = rnd.nextDouble() * Math.PI * 2;
                for (int i = 0; i < POINTS; i++) {
                    double r = (POINT_MIN + rnd.nextDouble() * (POINT_MAX - POINT_MIN)) / Math.sqrt(3);
                    double a = a0 + i * Math.PI * 2 / POINTS + (rnd.nextDouble() - 0.5) * 0.4;
                    BlockPos c = new BlockPos(m.target.getX() + (int) (Math.cos(a) * r), level.getSeaLevel(), m.target.getZ() + (int) (Math.sin(a) * r));
                    pts.add(site(level, c, rnd, 0, 24).asLong());
                }
                m.points = pts.stream().mapToLong(Long::longValue).toArray();
                return true;
            }
            default -> {
                m.target = site(level, origin, rnd, m.type.minRange, m.type.maxRange);
                return true;
            }
        }
    }

    static double dist(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** A spot out in the land (not on the sea or a river) in a random direction from the base. */
    static BlockPos site(ServerLevel level, BlockPos origin, RandomSource rnd) {
        return site(level, origin, rnd, MIN_RANGE, MAX_RANGE);
    }

    static BlockPos site(ServerLevel level, BlockPos origin, RandomSource rnd, int min, int max) {
        BlockPos best = null;
        for (int tries = 0; tries < 24; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = min + rnd.nextDouble() * (max - min);
            BlockPos p = new BlockPos(origin.getX() + (int) (Math.cos(a) * r), level.getSeaLevel(), origin.getZ() + (int) (Math.sin(a) * r));
            if (best == null) best = p;
            var biome = level.getChunkSource().getGenerator().getBiomeSource()
                    .getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2, level.getChunkSource().randomState().sampler());
            if (!biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_DEEP_OCEAN) && !biome.is(BiomeTags.IS_RIVER)) return p;
        }
        return best;
    }

    // ------------------------------------------------------------------ for an ally (at the radio desk)

    /** The kinds of mission an ally asks for: clear a camp, escort a convoy, hold a village. */
    public static final java.util.Set<Type> PATRON_TYPES = java.util.EnumSet.of(Type.CAMP, Type.CONVOY, Type.VILLAGE);
    /** An ally's mission pays this much more; done, it raises the relation by this much; failed, lowers it. */
    public static final float PATRON_PAY = 1.5f;
    public static final int PATRON_THANKS = 10, PATRON_LETDOWN = 4;

    /**
     * The offer an ally has for the players (index among the offers), or -1: one of today's camp, convoy or village
     * missions that no other power has asked for yet is given to it - it pays half as much again.
     */
    public static int patronOffer(ServerLevel level, de.modernarms.nation.Nation n) {
        Data d = data(level);
        refresh(level, false);
        for (int i = 0; i < d.offers.size(); i++) if (n.id.equals(d.offers.get(i).patron)) return i;
        if (d.active != null) return -1;
        for (int i = 0; i < d.offers.size(); i++) {
            Mission m = d.offers.get(i);
            if (!m.patron.isEmpty() || !PATRON_TYPES.contains(m.type)) continue;
            m.patron = n.id;
            m.emeralds = Math.round(m.emeralds * PATRON_PAY);
            d.setDirty();
            return i;
        }
        return -1;
    }

    /** The mission under way, if it is one an ally asked for. */
    @Nullable
    public static Mission activeFor(ServerLevel level, de.modernarms.nation.Nation n) {
        Mission m = data(level).active;
        return m != null && n.id.equals(m.patron) ? m : null;
    }

    @Nullable
    public static Mission offer(ServerLevel level, int index) {
        Data d = data(level);
        return index < 0 || index >= d.offers.size() ? null : d.offers.get(index);
    }

    // ------------------------------------------------------------------ taking one on

    public static boolean accept(ServerPlayer p, int index) {
        ServerLevel level = p.serverLevel();
        Data d = data(level);
        if (d.active != null || index < 0 || index >= d.offers.size()) return false;
        Mission m = d.offers.remove(index);
        m.player = p.getUUID();
        m.deadline = level.getGameTime() + TIME;
        if (m.type == Type.AIRDROP) {
            ItemStack pk = new ItemStack(ModItems.SUPPLY_BUNDLE.get(), PACKAGES);
            if (!p.getInventory().add(pk)) p.drop(pk, false);
        }
        if (m.type == Type.VILLAGE) {
            // time to get there at a brisk drive, a minute to dig in, at least three minutes
            double dist = dist(m.target, FobManager.data(level).origin);
            m.arrival = level.getGameTime() + Math.max(3600, (long) ((dist / 5 + 60) * 20));
        }
        d.active = m;
        d.setDirty();
        p.displayClientMessage(Component.translatable("message.modernarms.mission.accepted",
                Component.translatable("mission.modernarms." + m.type.key()), m.target.getX(), m.target.getZ()).withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
        return true;
    }

    public static void abandon(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Data d = data(level);
        if (d.active == null) return;
        end(level, d, false, Component.translatable("message.modernarms.mission.abandoned"));
    }

    // ------------------------------------------------------------------ under way

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) return;
        if (!FobManager.data(level).founded) return;
        refresh(level, false);
        update(level);
        leave(level, data(level));
    }

    /** Leftovers of missions that are over leave once nobody is within sight. */
    static void leave(ServerLevel level, Data d) {
        if (d.leftover.isEmpty()) return;
        boolean changed = d.leftover.removeIf(id -> {
            Entity e = level.getEntity(id);
            if (e == null) return false;
            if (!e.isAlive()) return true;
            if (nearest(level, e.position(), 48, false) != null) return false;
            e.ejectPassengers();
            e.discard();
            return true;
        });
        while (d.leftover.size() > 64) {
            d.leftover.removeFirst();
            changed = true;
        }
        if (changed) d.setDirty();
    }

    /** Moves the mission under way along: puts the enemy there, counts the fallen, frees the pilot, pays. */
    public static void update(ServerLevel level) {
        Data d = data(level);
        Mission m = d.active;
        if (m == null) return;
        if (level.getGameTime() > m.deadline) {
            end(level, d, false, Component.translatable("message.modernarms.mission.timeout"));
            return;
        }
        if (m.type == Type.RECON) {
            recon(level, d, m);
            return;
        }
        if (!m.spawned) {
            if (m.type == Type.VILLAGE) {
                village(level, d, m);
                return;
            }
            BlockPos at = m.type == Type.CONVOY ? m.from : m.target;
            int range = m.type == Type.AIRDROP ? 160 : SPAWN_RANGE;
            if (at != null && level.isLoaded(at) && nearest(level, Vec3.atCenterOf(at), range, false) != null) spawn(level, d, m);
            return;
        }
        // fallen or gone (killed with a command, fell into the void)
        m.members.removeIf(id -> level.getEntity(id) instanceof Entity en && !en.isAlive());
        switch (m.type) {
            case CAMP -> {
                if (m.members.isEmpty()) end(level, d, true, null);
            }
            case CRASH -> {
                BlockPos c = m.crate != null ? m.crate : m.target;
                if (m.members.isEmpty() && nearest(level, Vec3.atCenterOf(c), 6, true) != null) end(level, d, true, null);
            }
            case RESCUE -> {
                if (!(m.pilot != null && level.getEntity(m.pilot) instanceof SoldierEntity pilot)) {
                    // the pilot is out of reach (unloaded chunk): wait; dead pilots end it in the death event
                    return;
                }
                if (!m.freed) {
                    if (!m.members.isEmpty()) return;
                    Player near = nearest(level, pilot.position(), 5, true);
                    if (near == null) return;
                    pilot.setInvulnerable(false);
                    pilot.setOwner(near);
                    pilot.orderFollow();
                    pilot.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ModItems.GUNS.get("glock_17").get().createFull());
                    m.freed = true;
                    d.setDirty();
                    near.displayClientMessage(Component.translatable("message.modernarms.mission.freed").withStyle(ChatFormatting.GREEN), false);
                } else if (FobPeace.inBase(level, pilot.blockPosition())) {
                    end(level, d, true, null);
                }
            }
            case CONVOY -> convoy(level, d, m);
            case AIRDROP -> {
                m.crew.removeIf(id -> gone(level, id, m.target));
                if (m.crew.isEmpty()) {
                    end(level, d, false, Component.translatable("message.modernarms.mission.patrol_lost"));
                    return;
                }
                if (m.delivered >= NEEDED) {
                    end(level, d, true, null);
                    return;
                }
                // all dropped, not enough there, nothing still in the air: failed
                if (m.dropped >= PACKAGES && level.getEntitiesOfClass(de.modernarms.supply.SupplyDropEntity.class,
                        new net.minecraft.world.phys.AABB(m.target).inflate(400, 400, 400), de.modernarms.supply.SupplyDropEntity::mission).isEmpty())
                    end(level, d, false, Component.translatable("message.modernarms.mission.drop_missed"));
            }
            case VILLAGE -> village(level, d, m);
        }
    }

    // ------------------------------------------------------------------ reconnaissance

    public static BlockPos point(Mission m, int i) {
        return BlockPos.of(m.points[i]);
    }

    /** Recon under way: guards appear at a point when someone comes near; a drone flying over a point marks it. */
    static void recon(ServerLevel level, Data d, Mission m) {
        for (int i = 0; i < m.points.length; i++) {
            BlockPos pt = point(m, i);
            if ((m.guarded & 1 << i) == 0 && level.isLoaded(pt) && nearest(level, Vec3.atCenterOf(pt), POINT_GUARD, false) != null) {
                BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pt);
                m.points[i] = ground.asLong();
                for (MercenaryEntity merc : MercenaryRaids.squad(level, ground, MercenaryRaids.roles(m.squad), ground)) {
                    merc.setRaidCenter(null);
                    merc.setHome(ground);
                    m.members.add(merc.getUUID());
                }
                m.guarded |= 1 << i;
                m.spawned = true;
                d.setDirty();
            }
        }
        for (ServerPlayer p : level.players()) {
            de.modernarms.vehicle.VehicleEntity drone = de.modernarms.vehicle.VehicleEntity.droneOf(p);
            if (drone != null) mark(level, p, drone.position(), OVERFLY);
        }
    }

    /** Something seen and marked at "at" (binoculars, a drone's camera, a gunner): a recon point near it counts. */
    public static void marked(ServerLevel level, ServerPlayer p, Vec3 at) {
        mark(level, p, at, MARK_NEAR);
    }

    static void mark(ServerLevel level, ServerPlayer p, Vec3 at, double near) {
        if (level.dimension() != Level.OVERWORLD) return;
        Data d = data(level);
        Mission m = d.active;
        if (m == null || m.type != Type.RECON) return;
        for (int i = 0; i < m.points.length; i++) {
            if ((m.marked & 1 << i) != 0) continue;
            BlockPos pt = point(m, i);
            if (Math.hypot(pt.getX() + 0.5 - at.x, pt.getZ() + 0.5 - at.z) > near) continue;
            m.marked |= 1 << i;
            d.setDirty();
            int n = Integer.bitCount(m.marked);
            int found = de.modernarms.map.Recon.sites(level, new de.modernarms.map.Recon.Area("recon", pt.getX(), pt.getZ(), POINT_INTEL, Component.empty(), null));
            de.modernarms.record.ServiceRecord.add(p, de.modernarms.record.ServiceRecord.RECON, 1);
            RadioCalls.say(p, Component.translatable("message.modernarms.mission.recon_mark", n, m.points.length, found), RadioCalls.Kind.GOOD);
            if (n >= m.points.length) {
                end(level, d, true, null);
                return;
            }
        }
    }

    /** Where the map shows the mission under way: its target, or the recon points still to mark. */
    public static List<BlockPos> activeTargets(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return List.of();
        Mission m = data(level).active;
        if (m == null) return List.of();
        if (m.type != Type.RECON) return List.of(m.target);
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < m.points.length; i++) if ((m.marked & 1 << i) == 0) out.add(point(m, i));
        return out;
    }

    // ------------------------------------------------------------------ convoy

    /** The waypoint i of the convoy's route (flat). */
    static Vec3 waypoint(Mission m, int i) {
        BlockPos a = m.from, b = m.target;
        int n = legs(m);
        double f = Math.min(1, i / (double) n);
        return new Vec3(a.getX() + 0.5 + (b.getX() - a.getX()) * f, 0, a.getZ() + 0.5 + (b.getZ() - a.getZ()) * f);
    }

    static int legs(Mission m) {
        return Math.max(1, (int) Math.ceil(dist(m.from, m.target) / LEG));
    }

    /** Two trucks at the gate, a driver and a gunner in each, facing the way. */
    static void spawnConvoy(ServerLevel level, Mission m) {
        float yaw = (float) Math.toDegrees(Math.atan2(-(m.target.getX() - m.from.getX()), m.target.getZ() - m.from.getZ()));
        Vec3 dir = Vec3.atLowerCornerOf(m.target.subtract(m.from)).multiply(1, 0, 1).normalize();
        for (int i = 0; i < 2; i++) {
            Vec3 at = Vec3.atBottomCenterOf(m.from).subtract(dir.scale(i * 12));
            BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
            de.modernarms.vehicle.VehicleEntity v = ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.SUPPLY_TRUCK).get().create(level);
            if (v == null) continue;
            v.moveTo(at.x, g.getY() + 0.1, at.z, yaw, 0f);
            v.initNew();
            v.setFuel(v.fuelCapacity());
            for (var w : de.modernarms.vehicle.VehicleType.SUPPLY_TRUCK.weapons) v.setAmmo(w, w.capacity);
            level.addFreshEntity(v);
            m.trucks.add(v.getUUID());
            for (SoldierRole role : new SoldierRole[]{SoldierRole.RIFLEMAN, SoldierRole.MACHINE_GUNNER}) {
                SoldierEntity s = SoldierEntity.garrison(level, m.player, CREW, role, v.position(), yaw);
                s.startRiding(v, true);
                s.orderHold(v.position());
                m.crew.add(s.getUUID());
            }
        }
        m.leg = new int[m.trucks.size()];
        m.stuck = new int[m.trucks.size()];
        m.truckAt = new long[m.trucks.size()];
        for (int i = 0; i < m.trucks.size(); i++) {
            m.leg[i] = 1;
            if (level.getEntity(m.trucks.get(i)) instanceof Entity e) m.truckAt[i] = e.blockPosition().asLong();
        }
    }

    /** The convoy on its way: drives while escorted, the ambush halfway, there when a truck reaches the goal. */
    static void convoy(ServerLevel level, Data d, Mission m) {
        int n = legs(m);
        int alive = 0, there = 0;
        de.modernarms.vehicle.VehicleEntity lead = null;
        int leadLeg = -1;
        for (int i = 0; i < m.trucks.size(); i++) {
            Entity e = level.getEntity(m.trucks.get(i));
            BlockPos last = BlockPos.of(m.truckAt[i]);
            if (e == null) {
                // out of reach: alive if its chunk is not loaded, destroyed if it is
                if (!level.isLoaded(last)) alive++;
                continue;
            }
            if (!e.isAlive() || !(e instanceof de.modernarms.vehicle.VehicleEntity v)) continue;
            alive++;
            if (dist(v.blockPosition(), m.target) <= ARRIVE) {
                there++;
                continue;
            }
            if (m.leg[i] > leadLeg) {
                leadLeg = m.leg[i];
                lead = v;
            }
        }
        if (alive == 0) {
            end(level, d, false, Component.translatable("message.modernarms.mission.convoy_lost"));
            return;
        }
        if (there == alive) {
            end(level, d, true, null);
            return;
        }
        Player escort = lead == null ? null : nearest(level, lead.position(), ESCORT, false);
        for (int i = 0; i < m.trucks.size(); i++) {
            if (!(level.getEntity(m.trucks.get(i)) instanceof de.modernarms.vehicle.VehicleEntity v) || !v.isAlive()) continue;
            BlockPos now = v.blockPosition();
            boolean moved = now.distSqr(BlockPos.of(m.truckAt[i])) > 2;
            m.truckAt[i] = now.asLong();
            SoldierEntity driver = v.getFirstPassenger() instanceof SoldierEntity s && m.crew.contains(s.getUUID()) ? s : null;
            if (dist(now, m.target) <= ARRIVE) {
                if (driver != null) driver.orderHold(v.position());
                continue;
            }
            Vec3 wp = waypoint(m, m.leg[i]);
            if (Math.hypot(wp.x - v.getX(), wp.z - v.getZ()) < 8 && m.leg[i] < n) m.leg[i]++;
            wp = waypoint(m, m.leg[i]);
            // the second truck keeps its distance behind the first
            boolean tooClose = v != lead && lead != null && v.distanceTo(lead) < 14 && m.leg[i] <= leadLeg;
            boolean go = escort != null && !tooClose;
            if (driver != null) driver.orderHold(go ? new Vec3(wp.x, v.getY(), wp.z) : v.position());
            // stuck on the way with nobody watching: the driver finds a way round (a few blocks on)
            if (go && driver != null && !moved) {
                if (++m.stuck[i] >= 15 && nearest(level, v.position(), 24, false) == null) {
                    BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(wp.x, 0, wp.z));
                    if (level.isLoaded(g)) v.teleportTo(wp.x, g.getY() + 0.2, wp.z);
                    m.stuck[i] = 0;
                }
            } else m.stuck[i] = 0;
        }
        // the ambush: a little past halfway, from one side of the road
        if (!m.ambushed && lead != null && leadLeg >= n * 55 / 100) {
            Vec3 at = waypoint(m, Math.min(n, leadLeg + 3));
            Vec3 side = Vec3.atLowerCornerOf(m.target.subtract(m.from)).multiply(1, 0, 1).normalize().yRot((float) Math.PI / 2 * (level.random.nextBoolean() ? 1 : -1));
            BlockPos spot = BlockPos.containing(at.x + side.x * 28, 0, at.z + side.z * 28);
            if (level.isLoaded(spot)) {
                BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spot);
                BlockPos road = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at.x, 0, at.z));
                for (MercenaryEntity merc : MercenaryRaids.squad(level, ground, MercenaryRaids.roles(m.squad), road)) m.members.add(merc.getUUID());
                m.ambushed = true;
                if (level.getServer().getPlayerList().getPlayer(m.player) instanceof ServerPlayer p)
                    RadioCalls.say(p, Component.translatable("message.modernarms.mission.ambush"), RadioCalls.Kind.CONTACT);
            }
        }
        d.setDirty();
    }

    // ------------------------------------------------------------------ airdrop

    /** A package of the airdrop landed: with the patrol it counts (and patches them up), elsewhere it is lost. */
    public static boolean packageLanded(ServerLevel level, BlockPos at) {
        Data d = data(level);
        Mission m = d.active;
        if (m == null || m.type != Type.AIRDROP || dist(at, m.target) > DROP_ZONE) return false;
        m.delivered++;
        d.setDirty();
        for (UUID id : m.crew)
            if (level.getEntity(id) instanceof SoldierEntity s) s.heal(s.getMaxHealth());
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5,
                20, 1, 0.5, 1, 0);
        if (level.getServer().getPlayerList().getPlayer(m.player) instanceof ServerPlayer p)
            RadioCalls.say(p, Component.translatable("message.modernarms.mission.package_in", m.delivered, NEEDED), RadioCalls.Kind.GOOD);
        return true;
    }

    /** A package dropped from an aircraft (the item): counted, falls under its parachute. */
    public static void packageDropped(ServerLevel level) {
        Data d = data(level);
        if (d.active == null || d.active.type != Type.AIRDROP) return;
        d.active.dropped++;
        d.setDirty();
    }

    // ------------------------------------------------------------------ village

    /** The village: the countdown, then the waves, then whether the villagers are still there. */
    static void village(ServerLevel level, Data d, Mission m) {
        long now = level.getGameTime();
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(m.player);
        if (!m.spawned) {
            long left = m.arrival - now;
            if (owner != null && left > 0 && left <= 1200 && left % 400 < 20)
                owner.displayClientMessage(Component.translatable("message.modernarms.mission.village_soon", left / 20).withStyle(ChatFormatting.GOLD), true);
            if (left > 0) return;
            if (!level.isLoaded(m.target) || nearest(level, Vec3.atCenterOf(m.target), 128, false) == null) {
                end(level, d, false, Component.translatable("message.modernarms.mission.village_lost"));
                return;
            }
            m.target = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.target);
            m.villagers = villagers(level, m.target);
            m.spawned = true;
            wave(level, d, m);
            return;
        }
        m.members.removeIf(id -> gone(level, id, m.target));
        int waves = level.getDifficulty() == net.minecraft.world.Difficulty.HARD ? 3 : 2;
        if (m.wave < waves && (m.members.size() <= WAVE_LEFT || now - m.waveAt >= WAVE_TIME)) {
            wave(level, d, m);
            return;
        }
        if (m.wave >= waves && m.members.isEmpty()) {
            int left = villagers(level, m.target);
            if (m.villagers > 0 && left * 2 < m.villagers) end(level, d, false, Component.translatable("message.modernarms.mission.village_fell", left, m.villagers));
            else end(level, d, true, null);
        }
    }

    /** Dead, or not there although the place it fights at is loaded. */
    static boolean gone(ServerLevel level, UUID id, BlockPos at) {
        Entity e = level.getEntity(id);
        return e == null ? level.isLoaded(at) : !e.isAlive();
    }

    static int villagers(ServerLevel level, BlockPos at) {
        return level.getEntitiesOfClass(net.minecraft.world.entity.npc.AbstractVillager.class, new net.minecraft.world.phys.AABB(at).inflate(64, 32, 64)).size();
    }

    /** One wave from a new direction, 40 to 50 blocks out, with a boss bar. */
    static void wave(ServerLevel level, Data d, Mission m) {
        double a = level.random.nextDouble() * Math.PI * 2;
        BlockPos at = m.target.offset((int) (Math.cos(a) * (40 + level.random.nextInt(10))), 0, (int) (Math.sin(a) * (40 + level.random.nextInt(10))));
        if (!level.isLoaded(at)) at = m.target.offset(20, 0, 0);
        int size = m.squad + m.wave;
        List<MercenaryEntity> squad = MercenaryRaids.squad(level, at, MercenaryRaids.roles(size), m.target);
        for (MercenaryEntity merc : squad) m.members.add(merc.getUUID());
        MercenaryRaids.Raid raid = new MercenaryRaids.Raid(level, m.target, squad, false);
        raid.forMission = true;
        MercenaryRaids.track(raid);
        m.wave++;
        m.waveAt = level.getGameTime();
        d.setDirty();
        for (ServerPlayer p : level.players())
            if (p.blockPosition().closerThan(m.target, 128))
                RadioCalls.say(p, Component.translatable("message.modernarms.mission.wave", m.wave,
                        level.getDifficulty() == net.minecraft.world.Difficulty.HARD ? 3 : 2,
                        Component.translatable("direction.modernarms." + Outposts.direction(at.getX() - m.target.getX(), at.getZ() - m.target.getZ()))),
                        RadioCalls.Kind.CONTACT);
    }

    /** Puts the enemy (and the wreck, the pilot; the convoy; the patrol) at the site. */
    public static void spawn(ServerLevel level, Data d, Mission m) {
        if (m.type == Type.CONVOY) {
            spawnConvoy(level, m);
            m.spawned = true;
            d.setDirty();
            return;
        }
        if (m.type == Type.VILLAGE) {
            m.arrival = level.getGameTime();
            village(level, d, m);
            return;
        }
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.target);
        if (m.type == Type.AIRDROP) {
            // the patrol behind sandbags, the mercenaries closing in from 40 blocks
            m.target = ground;
            for (int i = 0; i < PATROL; i++) {
                double a = i * Math.PI * 2 / PATROL;
                BlockPos at = BattleLoot.spot(level, ground.offset((int) Math.round(Math.cos(a) * 2), 0, (int) Math.round(Math.sin(a) * 2)));
                if (at == null) at = ground;
                SoldierEntity s = SoldierEntity.garrison(level, m.player, CREW, i == 0 ? SoldierRole.RADIO : i == 1 ? SoldierRole.MEDIC : SoldierRole.RIFLEMAN,
                        Vec3.atBottomCenterOf(at), (float) Math.toDegrees(a));
                s.orderHold(s.position());
                s.setHealth(s.getMaxHealth() * 0.6f);
                m.crew.add(s.getUUID());
                BlockPos bag = BattleLoot.spot(level, ground.offset((int) Math.round(Math.cos(a) * 4), 0, (int) Math.round(Math.sin(a) * 4)));
                if (bag != null) level.setBlockAndUpdate(bag, ModBlocks.SANDBAGS.get().defaultBlockState());
            }
            double a = level.random.nextDouble() * Math.PI * 2;
            BlockPos from = ground.offset((int) (Math.cos(a) * 40), 0, (int) (Math.sin(a) * 40));
            if (!level.isLoaded(from)) from = ground.offset(24, 0, 0);
            for (MercenaryEntity merc : MercenaryRaids.squad(level, from, MercenaryRaids.roles(m.squad), ground)) m.members.add(merc.getUUID());
            m.spawned = true;
            d.setDirty();
            return;
        }
        m.target = ground;
        List<MercenaryEntity> squad = MercenaryRaids.squad(level, ground, MercenaryRaids.roles(m.squad), ground);
        for (MercenaryEntity merc : squad) {
            merc.setRaidCenter(null);
            merc.setHome(ground);
            m.members.add(merc.getUUID());
        }
        if (m.type == Type.CRASH) {
            BlockPos at = BattleLoot.spot(level, ground.offset(2, 0, 2));
            if (at == null) at = ground;
            level.setBlockAndUpdate(at, ModBlocks.SUPPLY_CRATE.get().defaultBlockState());
            if (level.getBlockEntity(at) instanceof de.modernarms.supply.SupplyCrateBlockEntity be) {
                List<ItemStack> loot = crashLoot(level.random);
                for (int i = 0; i < loot.size() && i < be.getContainerSize(); i++) be.setItem(i, loot.get(i));
                be.startSmoke();
            }
            m.crate = at;
            // scattered wreckage and a small fire
            for (int i = 0; i < 5; i++) {
                BlockPos w = BattleLoot.spot(level, at.offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4));
                if (w == null) continue;
                level.setBlockAndUpdate(w, (i == 0 ? net.minecraft.world.level.block.Blocks.CAMPFIRE
                        : i % 2 == 0 ? net.minecraft.world.level.block.Blocks.IRON_BARS : net.minecraft.world.level.block.Blocks.IRON_TRAPDOOR).defaultBlockState());
            }
        }
        if (m.type == Type.RESCUE) {
            SoldierEntity pilot = ModEntities.SOLDIER.get().create(level);
            if (pilot != null) {
                BlockPos at = BattleLoot.spot(level, ground.offset(1, 0, -1));
                if (at == null) at = ground;
                pilot.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
                pilot.setRole(SoldierRole.RIFLEMAN);
                pilot.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
                pilot.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                pilot.setCustomName(Component.translatable("entity.modernarms.pilot"));
                pilot.setPersistenceRequired();
                // a captive: nobody shoots at them until they are freed
                pilot.setInvulnerable(true);
                level.addFreshEntity(pilot);
                pilot.orderHold(pilot.position());
                m.pilot = pilot.getUUID();
            }
        }
        m.spawned = true;
        d.setDirty();
    }

    static List<ItemStack> crashLoot(RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        BattleLoot.add(out, new ItemStack(ModItems.FRAG_GRENADE.get(), 2 + rnd.nextInt(2)));
        BattleLoot.add(out, new ItemStack(ModItems.SMOKE_GRENADE.get(), 2));
        BattleLoot.add(out, new ItemStack(ModItems.BANDAGE.get(), 4));
        for (int i = 0; i < 3; i++) BattleLoot.add(out, new ItemStack(ModItems.PARTS.get(rnd.nextInt(ModItems.PARTS.size())).get()));
        de.modernarms.gun.Caliber[] cals = {de.modernarms.gun.Caliber.C556, de.modernarms.gun.Caliber.C762X39,
                de.modernarms.gun.Caliber.C762X51, de.modernarms.gun.Caliber.C9X19, de.modernarms.gun.Caliber.G12};
        for (int i = 0; i < 3; i++) BattleLoot.add(out, new ItemStack(ModItems.AMMO.get(cals[rnd.nextInt(cals.length)]).get(), 20 + rnd.nextInt(20)));
        return out;
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel level)) return;
        Data d = data(level);
        Mission m = d.active;
        if (m == null || !m.spawned) return;
        UUID id = e.getEntity().getUUID();
        if (m.members.remove(id)) d.setDirty();
        else if (id.equals(m.pilot)) end(level, d, false, Component.translatable("message.modernarms.mission.pilot_lost"));
    }

    /** Done or failed: the reward to whoever took it on (or whoever is nearest), and fresh offers. */
    public static void end(ServerLevel level, Data d, boolean success, @Nullable Component why) {
        Mission m = d.active;
        d.active = null;
        d.nextRefresh = 0;
        if (m == null) return;
        ServerPlayer p = m.player != null && level.getServer().getPlayerList().getPlayer(m.player) instanceof ServerPlayer sp ? sp : null;
        if (!success && m.pilot != null && !m.freed && level.getEntity(m.pilot) instanceof SoldierEntity pilot) pilot.discard();
        // trucks, crews and the patrol leave when nobody looks; unused packages go back
        d.leftover.addAll(m.trucks);
        d.leftover.addAll(m.crew);
        for (UUID id : m.crew)
            if (level.getEntity(id) instanceof SoldierEntity s) s.orderHold(s.position());
        if (p != null) p.getInventory().clearOrCountMatchingItems(st -> st.is(ModItems.SUPPLY_BUNDLE.get()), -1, p.inventoryMenu.getCraftSlots());
        if (success) {
            d.done++;
            if (p == null) p = (ServerPlayer) nearest(level, Vec3.atCenterOf(m.target), 256, true);
            if (p != null) {
                de.modernarms.record.ServiceRecord.add(p, de.modernarms.record.ServiceRecord.MISSIONS, 1);
                de.modernarms.record.ServiceRecord.add(p, "missions_" + m.type.key(), 1);
                if (m.type == Type.VILLAGE) {
                    de.modernarms.record.ServiceRecord.add(p, de.modernarms.record.ServiceRecord.VILLAGES, 1);
                    de.modernarms.entity.VillageAllies.ally(level, m.target, p);
                }
                for (ItemStack st : reward(m, level.random))
                    if (!p.getInventory().add(st)) p.drop(st, false);
                RadioCalls.say(p, Component.translatable("message.modernarms.mission.done",
                        Component.translatable("mission.modernarms." + m.type.key()), m.emeralds), RadioCalls.Kind.GOOD);
                de.modernarms.nation.Nation patron = de.modernarms.nation.Nation.byId(m.patron);
                if (patron != null) {
                    de.modernarms.nation.Nations.get(level).change(level, patron, PATRON_THANKS);
                    RadioCalls.say(p, Component.translatable("message.modernarms.mission.patron_done", patron.title()), RadioCalls.Kind.GOOD);
                }
                level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
        } else if (p != null && why != null) {
            RadioCalls.say(p, why, RadioCalls.Kind.CONTACT);
        }
        de.modernarms.nation.Nation patron = de.modernarms.nation.Nation.byId(m.patron);
        if (!success && patron != null) de.modernarms.nation.Nations.get(level).change(level, patron, -PATRON_LETDOWN);
        refresh(level, true);
        d.setDirty();
    }

    static List<ItemStack> reward(Mission m, RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        BattleLoot.add(out, new ItemStack(Items.EMERALD, m.emeralds));
        switch (m.type) {
            case CAMP -> BattleLoot.add(out, new ItemStack(ModItems.FRAG_GRENADE.get(), 3));
            case CRASH -> BattleLoot.add(out, new ItemStack(Items.IRON_INGOT, 6 + rnd.nextInt(5)));
            case RESCUE -> BattleLoot.add(out, new ItemStack(ModItems.BANDAGE.get(), 4));
            case CONVOY -> BattleLoot.add(out, new ItemStack(Items.IRON_INGOT, 8 + rnd.nextInt(6)));
            case AIRDROP -> BattleLoot.add(out, new ItemStack(ModItems.PARACHUTE.get(), 1));
            case VILLAGE -> BattleLoot.add(out, new ItemStack(Items.BREAD, 16));
            case RECON -> BattleLoot.add(out, new ItemStack(ModItems.SMOKE_GRENADE.get(), 3));
        }
        if (m.blueprint) {
            var all = de.modernarms.gun.Blueprint.values();
            BattleLoot.add(out, new ItemStack(ModItems.BLUEPRINTS.get(all[rnd.nextInt(all.length)]).get()));
        }
        return out;
    }

    @Nullable
    static Player nearest(ServerLevel level, Vec3 at, double range, boolean full3d) {
        Player best = null;
        double bd = range * range;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double dx = p.getX() - at.x, dz = p.getZ() - at.z, dy = full3d ? p.getY() - at.y : 0;
            double dd = dx * dx + dy * dy + dz * dz;
            if (dd <= bd) {
                bd = dd;
                best = p;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ the table

    /** What the mission page shows: the offers and the mission under way. */
    public static CompoundTag menu(ServerLevel level) {
        refresh(level, false);
        Data d = data(level);
        BlockPos o = FobManager.data(level).origin;
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (Mission m : d.offers) l.add(row(m, o));
        t.put("offers", l);
        t.putInt("done", d.done);
        Mission m = d.active;
        if (m != null) {
            CompoundTag a = row(m, o);
            a.putFloat("days", Math.max(0, (m.deadline - level.getGameTime()) / 24000f));
            String phase = switch (m.type) {
                case CONVOY -> !m.spawned ? "convoy_start" : "convoy";
                case AIRDROP -> !m.spawned ? "drop_fly" : "drop";
                case VILLAGE -> !m.spawned ? "village_wait" : "village";
                case RECON -> "recon";
                default -> !m.spawned ? "approach"
                        : !m.members.isEmpty() ? "fight"
                        : m.type == Type.CRASH ? "crate"
                        : m.type == Type.RESCUE ? (m.freed ? "escort" : "free") : "fight";
            };
            a.putString("phase", phase);
            a.putInt("left", m.members.size());
            switch (m.type) {
                case CONVOY -> {
                    int best = 0, alive = 0;
                    for (int i = 0; i < m.trucks.size(); i++) {
                        if (level.getEntity(m.trucks.get(i)) instanceof Entity e && e.isAlive()) {
                            alive++;
                            best = Math.max(best, (int) dist(e.blockPosition(), m.target));
                        }
                    }
                    a.putInt("a1", alive == 0 && !m.spawned ? 2 : alive);
                    a.putInt("a2", m.spawned ? best : (int) dist(m.from, m.target));
                }
                case AIRDROP -> {
                    a.putInt("a1", m.delivered);
                    a.putInt("a2", PACKAGES - m.dropped);
                }
                case VILLAGE -> {
                    a.putInt("a1", (int) Math.max(0, (m.arrival - level.getGameTime()) / 20));
                    a.putInt("a2", m.wave);
                }
                case RECON -> {
                    a.putInt("a1", Integer.bitCount(m.marked));
                    a.putInt("a2", m.points.length);
                }
                default -> {}
            }
            t.put("active", a);
        }
        return t;
    }

    private static CompoundTag row(Mission m, BlockPos o) {
        CompoundTag c = new CompoundTag();
        c.putString("type", m.type.key());
        c.putString("patron", m.patron);
        c.putInt("x", m.target.getX());
        c.putInt("z", m.target.getZ());
        int dx = m.target.getX() - o.getX(), dz = m.target.getZ() - o.getZ();
        c.putInt("dist", (int) Math.round(Math.hypot(dx, dz)));
        // compass direction from the base: 0 N, 1 NE ... 7 NW
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        c.putInt("dir", Math.floorMod((int) Math.round(deg / 45.0), 8));
        c.putInt("squad", m.squad);
        c.putInt("emeralds", m.emeralds);
        c.putBoolean("blueprint", m.blueprint);
        c.putString("place", m.place);
        return c;
    }

    /** The mission under way, for the map (null: none, or not in this level). */
    @Nullable
    public static BlockPos activeTarget(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return null;
        Mission m = data(level).active;
        return m == null ? null : m.target;
    }

    private Missions() {}
}
