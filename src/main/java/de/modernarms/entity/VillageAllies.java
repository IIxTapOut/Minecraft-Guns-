package de.modernarms.entity;

import de.modernarms.ModernArms;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.map.Recon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Allied villages: a village whose attack was beaten off (a raid, or the village mission) stands by you from then on.
 * <ul>
 *     <li>Its people know the land: the enemy sites within 300 blocks go onto the map at once.</li>
 *     <li>Its villagers trade cheaper with whoever comes (the gunsmith too) - a lasting good word, as for a cured
 *     villager, only half as strong.</li>
 *     <li>A militia of three keeps watch in the middle of the village (the village's, not yours to command); one who
 *     falls is replaced after two days.</li>
 *     <li>Mercenaries coming near (96 blocks) are reported over the radio.</li>
 *     <li>On the map it is marked as allied.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class VillageAllies extends SavedData {
    private static final String NAME = "modernarms_allies";
    /** The garrison id of a village militia. */
    public static final int MILITIA = -2;
    public static final int MILITIA_SIZE = 3, KNOWS = 300, REPORT_RANGE = 96;
    public static final long REPLACE = 48000, REPORT_COOLDOWN = 2400;
    /** The good word each villager keeps for a visitor (a cured villager gives 20). */
    public static final int GOOD_WORD = 10;

    public static final class Ally {
        public BlockPos centre;
        @Nullable public UUID friend;
        boolean armed;
        long missingSince, reported;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("centre", centre.asLong());
            if (friend != null) t.putUUID("friend", friend);
            t.putBoolean("armed", armed);
            t.putLong("missing", missingSince);
            t.putLong("reported", reported);
            return t;
        }

        static Ally load(CompoundTag t) {
            Ally a = new Ally();
            a.centre = BlockPos.of(t.getLong("centre"));
            if (t.hasUUID("friend")) a.friend = t.getUUID("friend");
            a.armed = t.getBoolean("armed");
            a.missingSince = t.getLong("missing");
            a.reported = t.getLong("reported");
            return a;
        }
    }

    public final List<Ally> allies = new ArrayList<>();

    public static VillageAllies get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(VillageAllies::new, VillageAllies::load, null), NAME);
    }

    @Nullable
    public static Ally at(ServerLevel level, BlockPos pos, double r) {
        for (Ally a : get(level).allies) if (Math.hypot(a.centre.getX() - pos.getX(), a.centre.getZ() - pos.getZ()) <= r) return a;
        return null;
    }

    /** The village round centre becomes an ally (once): intel, militia, prices, reports. Returns whether it is new. */
    public static boolean ally(ServerLevel level, BlockPos centre, @Nullable ServerPlayer by) {
        if (level.dimension() != Level.OVERWORLD || !de.modernarms.Config.VILLAGE_ALLIES.get() || at(level, centre, 96) != null) return false;
        VillageAllies d = get(level);
        Ally a = new Ally();
        a.centre = centre.atY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre.getX(), centre.getZ()));
        a.friend = by == null ? null : by.getUUID();
        d.allies.add(a);
        d.setDirty();
        MapIntel.note(level, a.centre, MapMarker.Kind.VILLAGE_ALLY);
        int found = Recon.sites(level, new Recon.Area("ally", a.centre.getX(), a.centre.getZ(), KNOWS, Component.empty(), null));
        Component msg = Component.translatable("message.modernarms.ally.new", found);
        for (ServerPlayer p : level.players())
            if (p == by || p.position().distanceTo(Vec3.atCenterOf(a.centre)) < 160) RadioCalls.say(p, msg, RadioCalls.Kind.GOOD);
        if (level.isLoaded(a.centre)) goodWord(level, a);
        return true;
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 200 != 13) return;
        VillageAllies d = get(level);
        long now = level.getGameTime();
        for (Ally a : d.allies) {
            if (!level.isLoaded(a.centre) || !level.areEntitiesLoaded(ChunkPos.asLong(a.centre))) continue;
            if (now % 1200 < 200) goodWord(level, a);
            d.setDirty();
            militia(level, a, now);
            report(level, a, now);
        }
    }

    /** Every villager keeps a good word for the players about (cheaper trades). */
    static void goodWord(ServerLevel level, Ally a) {
        AABB area = new AABB(a.centre).inflate(64, 32, 64);
        List<ServerPlayer> near = level.getEntitiesOfClass(ServerPlayer.class, area.inflate(32));
        if (near.isEmpty()) return;
        for (Villager v : level.getEntitiesOfClass(Villager.class, area))
            for (ServerPlayer p : near) {
                int have = v.getGossips().getReputation(p.getUUID(), t -> t == GossipType.MAJOR_POSITIVE);
                if (have < GOOD_WORD * GossipType.MAJOR_POSITIVE.weight)
                    v.getGossips().add(p.getUUID(), GossipType.MAJOR_POSITIVE, GOOD_WORD - have / GossipType.MAJOR_POSITIVE.weight);
            }
    }

    public static List<SoldierEntity> militia(ServerLevel level, Ally a) {
        return level.getEntitiesOfClass(SoldierEntity.class, new AABB(a.centre).inflate(96, 32, 96), s -> s.isAlive() && s.garrison() == MILITIA);
    }

    static Vec3 post(Ally a, int i) {
        double ang = i * Math.PI * 2 / MILITIA_SIZE;
        return new Vec3(a.centre.getX() + 0.5 + Math.cos(ang) * 6, a.centre.getY(), a.centre.getZ() + 0.5 + Math.sin(ang) * 6);
    }

    /** The militia: all three the first time, then one replacement two days after a loss. */
    public static void militia(ServerLevel level, Ally a, long now) {
        List<SoldierEntity> there = militia(level, a);
        for (SoldierEntity s : there)
            if (s.position().distanceTo(Vec3.atCenterOf(a.centre)) > 48 && s.getTarget() == null) s.orderHold(Vec3.atBottomCenterOf(a.centre));
        int missing = MILITIA_SIZE - there.size();
        if (missing <= 0) {
            a.missingSince = 0;
            return;
        }
        if (a.armed) {
            if (a.missingSince == 0) {
                a.missingSince = now;
                return;
            }
            if (now - a.missingSince < REPLACE) return;
            missing = 1;
            a.missingSince = MILITIA_SIZE - there.size() > 1 ? now : 0;
        }
        for (int i = 0; i < missing; i++) {
            Vec3 p = post(a, there.size() + i);
            BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p));
            SoldierEntity s = SoldierEntity.garrison(level, a.friend, MILITIA, SoldierRole.RIFLEMAN, new Vec3(p.x, g.getY(), p.z),
                    level.random.nextFloat() * 360f);
            s.setCustomName(Component.translatable("entity.modernarms.militia"));
            s.setPersistenceRequired();
            s.orderHold(s.position());
        }
        a.armed = true;
    }

    /** Mercenaries near the village: a radio call to whoever is about (or the friend), now and then. */
    static void report(ServerLevel level, Ally a, long now) {
        if (now - a.reported < REPORT_COOLDOWN) return;
        var mercs = level.getEntitiesOfClass(MercenaryEntity.class, new AABB(a.centre).inflate(REPORT_RANGE, 48, REPORT_RANGE), m -> m.isAlive());
        if (mercs.isEmpty()) return;
        a.reported = now;
        Vec3 m = mercs.getFirst().position();
        int dist = (int) Math.round(Math.hypot(m.x - a.centre.getX(), m.z - a.centre.getZ()) / 10) * 10;
        Component msg = Component.translatable("message.modernarms.ally.mercs", mercs.size(), dist,
                Component.translatable("direction.modernarms." + Outposts.direction(m.x - a.centre.getX(), m.z - a.centre.getZ())));
        for (ServerPlayer p : level.players())
            if (p.getUUID().equals(a.friend) || p.position().distanceTo(Vec3.atCenterOf(a.centre)) < 500)
                RadioCalls.say(p, msg, RadioCalls.Kind.CONTACT);
    }

    private static VillageAllies load(CompoundTag t, HolderLookup.Provider reg) {
        VillageAllies d = new VillageAllies();
        t.getList("allies", Tag.TAG_COMPOUND).forEach(x -> d.allies.add(Ally.load((CompoundTag) x)));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        allies.forEach(a -> l.add(a.save()));
        t.put("allies", l);
        return t;
    }
}
