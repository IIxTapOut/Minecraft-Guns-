package de.modernarms.map;

import de.modernarms.base.BaseCommandBlockEntity;
import de.modernarms.base.FlagBlockEntity;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the military map knows beyond the land itself, per dimension: every flag point and mercenary base that has
 * been loaded once (kept in the world save), plus, gathered fresh for each player who looks: their soldiers and the
 * vehicles they ride, the drone they fly, team mates, hostiles somebody marked, and the target point they set.
 */
public class MapIntel extends SavedData {
    private static final String NAME = "modernarms_map_intel";
    /** Fixed points (flags, bases) and marked hostiles further than this are left off. */
    public static final double RANGE = 2048;
    private static final double SPOT_RANGE = 512;
    private static final String TARGET_KEY = "modernarms_map_target", TARGET_NAME = "modernarms_map_target_name";

    private final Map<BlockPos, MapMarker.Kind> sites = new HashMap<>();

    public static MapIntel get(ServerLevel sl) {
        return sl.getDataStorage().computeIfAbsent(new SavedData.Factory<>(MapIntel::new, MapIntel::load, null), NAME);
    }

    /** A flag or base reports in (from its ticker): remembered with its current state. */
    public static void note(ServerLevel sl, BlockPos pos, MapMarker.Kind kind) {
        MapIntel m = get(sl);
        if (m.sites.put(pos.immutable(), kind) != kind) m.setDirty();
    }

    /** Where the known sites are (enemy and own: camps, checkpoints, bunkers, bases, flags). */
    public static java.util.Set<BlockPos> sites(ServerLevel sl) {
        return java.util.Collections.unmodifiableSet(get(sl).sites.keySet());
    }

    public static boolean known(ServerLevel sl, BlockPos pos) {
        return get(sl).sites.containsKey(pos);
    }

    @Nullable
    public static MapMarker.Kind kindAt(ServerLevel sl, BlockPos pos) {
        return get(sl).sites.get(pos);
    }

    public static void forget(ServerLevel sl, BlockPos pos) {
        MapIntel m = get(sl);
        if (m.sites.remove(pos) != null) m.setDirty();
    }

    /** A mercenary base found by reconnaissance near pos (its post reporting in replaces it): where it was noted. */
    @Nullable
    public static BlockPos spottedNear(ServerLevel sl, BlockPos pos, double r) {
        for (var e : get(sl).sites.entrySet())
            if (e.getValue() == MapMarker.Kind.BASE_SPOTTED && Math.hypot(e.getKey().getX() - pos.getX(), e.getKey().getZ() - pos.getZ()) <= r)
                return e.getKey();
        return null;
    }

    /** Known mercenary bases (held or taken) within r blocks of pos. */
    public static List<BlockPos> basesNear(ServerLevel sl, BlockPos pos, double r) {
        List<BlockPos> out = new ArrayList<>();
        get(sl).sites.forEach((at, kind) -> {
            if ((kind == MapMarker.Kind.BASE || kind == MapMarker.Kind.BASE_TAKEN)
                    && Math.hypot(at.getX() - pos.getX(), at.getZ() - pos.getZ()) <= r) out.add(at);
        });
        return out;
    }

    public static MapMarker.Kind flagKind(int owner) {
        return owner == FlagBlockEntity.PLAYERS ? MapMarker.Kind.FLAG_PLAYERS
                : owner == FlagBlockEntity.MERCENARIES ? MapMarker.Kind.FLAG_MERCENARIES : MapMarker.Kind.FLAG_NEUTRAL;
    }

    // ------------------------------------------------------------------ target point

    @Nullable
    public static BlockPos target(ServerPlayer p) {
        CompoundTag d = p.getPersistentData();
        if (!d.contains(TARGET_KEY, Tag.TAG_LONG)) return null;
        return BlockPos.of(d.getLong(TARGET_KEY));
    }

    /** Sets (or with null clears) the player's map target; ground height as the server knows it. */
    public static void setTarget(ServerPlayer p, @Nullable BlockPos at) {
        setTarget(p, at, "");
    }

    /** The same with the name of the place it is on (a base, an outpost, a camp ...): the way there shows it. */
    public static void setTarget(ServerPlayer p, @Nullable BlockPos at, String label) {
        if (label.isEmpty()) p.getPersistentData().remove(TARGET_NAME);
        else p.getPersistentData().putString(TARGET_NAME, label);
        if (at == null) {
            p.getPersistentData().remove(TARGET_KEY);
            if (p.getVehicle() instanceof VehicleEntity v && v.gunner() == p && v.currentWeapon().ballistic()) v.designate(null);
            return;
        }
        int y = p.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
        BlockPos t = new BlockPos(at.getX(), y, at.getZ());
        p.getPersistentData().putLong(TARGET_KEY, t.asLong());
        // an artillery gunner gets the point laid on straight away, as if picked in the fire control view
        if (p.getVehicle() instanceof VehicleEntity v && v.gunner() == p && (v.currentWeapon().artillery() || v.currentWeapon().ballistic())
                && Math.hypot(t.getX() + 0.5 - v.getX(), t.getZ() + 0.5 - v.getZ()) <= v.mapRange())
            v.designate(Vec3.atBottomCenterOf(t));
    }

    // ------------------------------------------------------------------ what one player sees

    public static List<MapMarker> markersFor(ServerPlayer p) {
        ServerLevel sl = p.serverLevel();
        List<MapMarker> out = new ArrayList<>();
        Vec3 at = p.position();
        MapIntel m = get(sl);
        var it = m.sites.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            BlockPos pos = e.getKey();
            if (sl.isLoaded(pos) && !e.getValue().discovered()) {
                // still there? (a flag or base broken while nobody had the map open)
                var be = sl.getBlockEntity(pos);
                if (!(be instanceof FlagBlockEntity) && !(be instanceof BaseCommandBlockEntity)) {
                    it.remove();
                    m.setDirty();
                    continue;
                }
            }
            if (Math.hypot(pos.getX() - at.x, pos.getZ() - at.z) <= RANGE) out.add(new MapMarker(e.getValue(), pos.getX(), pos.getZ(), 0f));
        }
        java.util.Set<Entity> seen = new java.util.HashSet<>();
        for (Entity e : sl.getAllEntities()) {
            if (e == p || !e.isAlive()) continue;
            if (e instanceof SoldierEntity s && p.getUUID().equals(s.getOwnerUUID()) && s.garrison() == 0) {
                out.add(of(MapMarker.Kind.SOLDIER, e));
                if (e.getVehicle() instanceof VehicleEntity v && seen.add(v)) out.add(of(MapMarker.Kind.VEHICLE, v));
            }
        }
        if (p.getVehicle() instanceof VehicleEntity v && seen.add(v)) out.add(of(MapMarker.Kind.VEHICLE, v));
        VehicleEntity drone = VehicleEntity.droneOf(p);
        if (drone != null) out.add(of(MapMarker.Kind.DRONE, drone));
        for (ServerPlayer o : sl.players()) {
            if (o != p && o.getTeam() != null && o.isAlliedTo(p) && !o.isSpectator()) out.add(of(MapMarker.Kind.TEAMMATE, o));
        }
        // hostiles that somebody marked; spotted enemy vehicles
        Vec3 eye = drone != null ? drone.position() : at;
        for (Entity e : sl.getEntities((Entity) null, new AABB(eye, eye).inflate(SPOT_RANGE, 256, SPOT_RANGE), e -> e.isAlive())) {
            if (e instanceof VehicleEntity v) {
                if (v.isCurrentlyGlowing() && !seen.contains(v) && v.getFirstPassenger() instanceof MercenaryEntity) out.add(of(MapMarker.Kind.ENEMY_VEHICLE, v));
            } else if (e instanceof LivingEntity le && (le instanceof Enemy || le instanceof MercenaryEntity || de.modernarms.nation.NationHostility.enemy(le))
                    && (le.hasEffect(MobEffects.GLOWING) || le.isCurrentlyGlowing()) && !(le.getVehicle() instanceof VehicleEntity)) {
                out.add(of(MapMarker.Kind.ENEMY, le));
            }
        }
        // the base and the outposts, however far
        if (sl.dimension() == net.minecraft.world.level.Level.OVERWORLD) out.addAll(de.modernarms.fob.Outposts.markers(sl));
        // the great powers' bases: once found, or shown by an ally
        if (sl.dimension() == net.minecraft.world.level.Level.OVERWORLD && de.modernarms.Config.NATIONS.get()) {
            var nd = de.modernarms.nation.Nations.get(sl);
            for (var n : de.modernarms.nation.Nation.values()) {
                var b = nd.base(n);
                if (b != null && (b.discovered || nd.standing(n) == de.modernarms.nation.Nations.Standing.ALLY)) {
                    BlockPos c = b.centre();
                    out.add(new MapMarker(MapMarker.Kind.NATION_BASE, c.getX(), c.getZ(), 0f,
                            "map.modernarms.nation_base_" + n.id + "|" + de.modernarms.nation.NationRecon.note(sl, b)));
                }
            }
        }
        BlockPos t = target(p);
        if (t != null) out.add(new MapMarker(MapMarker.Kind.TARGET, t.getX(), t.getZ(), 0f, p.getPersistentData().getString(TARGET_NAME)));
        if (sl.dimension() == net.minecraft.world.level.Level.OVERWORLD) de.modernarms.entity.Commanders.markers(sl, p, out);
        if (sl.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            de.modernarms.world.Caches.markers(sl, out);
            de.modernarms.world.WorldEvents.markers(sl, out);
            de.modernarms.world.Wrecks.markers(sl, out);
        }
        for (BlockPos mission : de.modernarms.fob.Missions.activeTargets(sl))
            out.add(new MapMarker(MapMarker.Kind.MISSION, mission.getX(), mission.getZ(), 0f));
        return out;
    }

    /** The named place at exactly x/z among what this player's map shows, if any (for a target set onto it). */
    @Nullable
    public static MapMarker siteAt(ServerPlayer p, int x, int z) {
        for (MapMarker m : markersFor(p)) if (m.kind().site() && m.x() == x && m.z() == z) return m;
        return null;
    }

    private static MapMarker of(MapMarker.Kind k, Entity e) {
        return new MapMarker(k, net.minecraft.util.Mth.floor(e.getX()), net.minecraft.util.Mth.floor(e.getZ()), e.getYRot());
    }

    // ------------------------------------------------------------------ save

    private static MapIntel load(CompoundTag tag, HolderLookup.Provider reg) {
        MapIntel m = new MapIntel();
        for (Tag t : tag.getList("Sites", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            int k = c.getInt("Kind");
            if (k >= 0 && k < MapMarker.Kind.values().length) m.sites.put(BlockPos.of(c.getLong("Pos")), MapMarker.Kind.values()[k]);
        }
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
        ListTag list = new ListTag();
        sites.forEach((pos, kind) -> {
            CompoundTag c = new CompoundTag();
            c.putLong("Pos", pos.asLong());
            c.putInt("Kind", kind.ordinal());
            list.add(c);
        });
        tag.put("Sites", list);
        return tag;
    }
}
