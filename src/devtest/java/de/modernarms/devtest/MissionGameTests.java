package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryCamps;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.Missions;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The convoy, airdrop and village missions, and the mercenaries' new camps. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class MissionGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    private static Missions.Mission mission(GameTestHelper h, Missions.Type type, BlockPos target, int squad, ServerPlayer p) {
        var m = new Missions.Mission();
        m.type = type;
        m.target = target;
        m.squad = squad;
        m.emeralds = 9;
        m.player = p.getUUID();
        m.deadline = h.getLevel().getGameTime() + Missions.TIME;
        Missions.data(h.getLevel()).active = m;
        return m;
    }

    private static void sweep(ServerLevel level, BlockPos at, int r) {
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(at).inflate(r),
                e -> e instanceof SoldierEntity || e instanceof VehicleEntity || e instanceof MercenaryEntity || e instanceof Villager)) e.discard();
    }

    /**
     * The convoy: two trucks with a driver and a gunner each (the mission's, not the player's); without an escort
     * they wait, with one they head for the next waypoint; past halfway the ambush comes; a truck at the goal ends it
     * and pays.
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "mission_convoy")
    public static void convoyDrivesWithAnEscort(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(0.5, 2, 0.5));
        // far from the other tests (and their players)
        BlockPos from0 = h.absolutePos(new BlockPos(2, 1, 2)).offset(0, 0, 7000);
        for (int x = -6; x <= 10; x++)
            for (int z = -6; z <= 6; z++) level.getChunk((from0.getX() >> 4) + x, (from0.getZ() >> 4) + z);
        BlockPos from = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, from0), to = from.offset(60, 0, 0);
        var d = Missions.data(level);
        var m = mission(h, Missions.Type.CONVOY, to, 3, p);
        m.from = from;
        try {
            p.moveTo(from.getX() - 200, p.getY(), from.getZ());
            Missions.spawn(level, d, m);
            h.assertTrue(m.spawned && m.trucks.size() == 2 && m.crew.size() == 4, "two trucks, four crew: " + m.trucks + " " + m.crew);
            for (var id : m.crew) {
                var s = (SoldierEntity) level.getEntity(id);
                h.assertTrue(s != null && s.isPassenger() && s.garrison() == Missions.CREW && !s.commandedBy(p), "crew aboard, not the player's");
            }
            h.assertTrue(SoldierEntity.squad(p).isEmpty(), "not in the player's squad");
            var lead = (VehicleEntity) level.getEntity(m.trucks.getFirst());
            var driver = (SoldierEntity) lead.getFirstPassenger();
            Missions.update(level);
            h.assertTrue(driver.post() == null || driver.post().distanceTo(lead.position()) < 2, "waits without an escort: " + driver.post());
            p.moveTo(lead.getX() + 10, lead.getY(), lead.getZ());
            Missions.update(level);
            h.assertTrue(driver.post() != null && driver.post().x > lead.getX() + 5, "sets off for the next waypoint: " + driver.post());
            // past halfway: the ambush
            for (int i = 0; i < m.leg.length; i++) m.leg[i] = 2;
            Missions.update(level);
            h.assertTrue(m.ambushed && m.members.size() == 3, "ambushed: " + m.members);
            // a truck there: done (the other one lost on the way)
            level.getEntity(m.trucks.get(1)).discard();
            lead.teleportTo(to.getX() + 0.5, lead.getY(), to.getZ() + 0.5);
            p.moveTo(to.getX() + 4, lead.getY(), to.getZ());
            Missions.update(level);
            h.assertTrue(d.active == null, "the convoy got there: done");
            h.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) >= 9, "paid");
            h.assertTrue(d.leftover.containsAll(m.crew), "the crew leaves later");
        } finally {
            d.active = null;
            sweep(level, from.offset(50, 0, 0), 120);
            p.discard();
        }
        h.succeed();
    }

    /**
     * The airdrop: three packages handed out; the patrol and the mercenaries are put there; packages only drop from
     * an aircraft; two landing with the patrol end it.
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "mission_airdrop")
    public static void airdropNeedsTwoPackages(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(0.5, 2, 0.5));
        BlockPos zone = h.absolutePos(new BlockPos(6, 1, 8));
        var d = Missions.data(level);
        var m = mission(h, Missions.Type.AIRDROP, zone, 2, p);
        try {
            p.getInventory().add(new net.minecraft.world.item.ItemStack(ModItems.SUPPLY_BUNDLE.get(), 3));
            // on foot it does not drop
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, p.getInventory().getItem(p.getInventory().findSlotMatchingItem(
                    new net.minecraft.world.item.ItemStack(ModItems.SUPPLY_BUNDLE.get()))).copyWithCount(1));
            var r = ModItems.SUPPLY_BUNDLE.get().use(level, p, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(r.getResult() == net.minecraft.world.InteractionResult.FAIL, "not dropped on foot");
            Missions.spawn(level, d, m);
            h.assertTrue(m.crew.size() == Missions.PATROL && m.members.size() == 2, "the patrol and the mercenaries: " + m.crew + " " + m.members);
            h.assertFalse(Missions.packageLanded(level, zone.offset(80, 0, 0)), "far off: lost");
            h.assertTrue(Missions.packageLanded(level, zone.offset(3, 0, 2)), "with the patrol: counts");
            Missions.update(level);
            h.assertTrue(d.active == m, "one is not enough");
            h.assertTrue(Missions.packageLanded(level, zone.offset(-4, 0, 1)), "the second");
            Missions.update(level);
            h.assertTrue(d.active == null, "two: done");
            h.assertTrue(p.getInventory().countItem(ModItems.SUPPLY_BUNDLE.get()) == 0, "the packages left over go back");
        } finally {
            d.active = null;
            sweep(level, zone, 60);
            p.discard();
        }
        h.succeed();
    }

    /**
     * The village: nothing before the time; nobody there when it comes: failed; somebody there: the waves come one
     * after the other, and with the villagers still there it is done.
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "mission_village")
    public static void villageWavesComeOneAfterTheOther(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(0.5, 2, 0.5));
        BlockPos village = h.absolutePos(new BlockPos(6, 1, 8));
        var d = Missions.data(level);
        var m = mission(h, Missions.Type.VILLAGE, village, 2, p);
        try {
            for (int i = 0; i < 4; i++) {
                Villager v = EntityType.VILLAGER.create(level);
                v.moveTo(village.getX() + i, village.getY(), village.getZ() + 2, 0, 0);
                v.finalizeSpawn(level, level.getCurrentDifficultyAt(village), MobSpawnType.EVENT, null);
                level.addFreshEntity(v);
            }
            m.arrival = level.getGameTime() + 100;
            Missions.update(level);
            h.assertTrue(!m.spawned && m.members.isEmpty(), "nothing before the time");
            m.arrival = level.getGameTime() - 1;
            Missions.update(level);
            h.assertTrue(m.spawned && m.wave == 1 && m.members.size() == 2 && m.villagers == 4, "the first wave: " + m.members + " " + m.villagers);
            for (var id : java.util.List.copyOf(m.members)) if (level.getEntity(id) != null) level.getEntity(id).discard();
            Missions.update(level);
            h.assertTrue(m.wave == 2 && m.members.size() == 3, "the second wave, a man more: " + m.members);
            int waves = level.getDifficulty() == net.minecraft.world.Difficulty.HARD ? 3 : 2;
            while (m.wave < waves) {
                for (var id : java.util.List.copyOf(m.members)) if (level.getEntity(id) != null) level.getEntity(id).discard();
                Missions.update(level);
            }
            for (var id : java.util.List.copyOf(m.members)) if (level.getEntity(id) != null) level.getEntity(id).discard();
            Missions.update(level);
            h.assertTrue(d.active == null && p.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) >= 9, "beaten off, villagers there: done");
            // nobody there when the time comes: failed
            var m2 = mission(h, Missions.Type.VILLAGE, village.offset(5000, 0, 0), 2, p);
            m2.arrival = level.getGameTime() - 1;
            Missions.update(level);
            h.assertTrue(d.active == null && !m2.spawned, "nobody there: failed");
        } finally {
            d.active = null;
            for (var r : java.util.List.copyOf(de.modernarms.entity.MercenaryRaids.active())) r.bar.removeAllPlayers();
            de.modernarms.entity.VillageAllies.get(level).allies.removeIf(a -> a.centre.closerThan(village, 200));
            sweep(level, village, 80);
            p.discard();
        }
        h.succeed();
    }

    /**
     * New camps: the place is picked away from the base (450 to 1100 blocks), reported on the map; the camp goes up
     * once its ground is loaded and nobody watches, as a real camp (registered, so the map finds it; mercenaries
     * living there).
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "new_camps")
    public static void mercenariesSetUpNewCamps(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        var d = MercenaryCamps.get(level);
        int before = d.camps.size();
        try {
            var c = MercenaryCamps.plan(level, d);
            h.assertTrue(c != null, "a place found");
            BlockPos base = de.modernarms.fob.Outposts.baseCentre(level);
            double dist = Math.hypot(c.site.getX() - base.getX(), c.site.getZ() - base.getZ());
            h.assertTrue(dist >= MercenaryCamps.MIN_RANGE - 1 && dist <= MercenaryCamps.MAX_RANGE + 1, "450 to 1100 out: " + dist);
            h.assertTrue(MapIntel.kindAt(level, c.site) == MapMarker.Kind.CAMP, "reported on the map");
            // build one where the test can load the ground
            var camp = new MercenaryCamps.Camp();
            camp.site = home.offset(6000, 0, 0);
            for (int x = -4; x <= 4; x++)
                for (int z = -4; z <= 4; z++) level.getChunk((camp.site.getX() >> 4) + x, (camp.site.getZ() >> 4) + z);
            MapIntel.note(level, camp.site, MapMarker.Kind.CAMP);
            h.assertTrue(MercenaryCamps.build(level, camp), "put up");
            h.assertTrue(camp.built && camp.mid != null, "built: " + camp.mid);
            h.assertTrue(MapIntel.kindAt(level, camp.mid) == MapMarker.Kind.CAMP && MapIntel.kindAt(level, camp.site) == null,
                    "the map knows it by its middle");
            var starts = level.getChunk(camp.site).getAllStarts();
            h.assertTrue(!starts.isEmpty(), "registered as a structure");
            int mercs = level.getEntitiesOfClass(MercenaryEntity.class, new AABB(camp.mid).inflate(32)).size();
            h.assertTrue(mercs >= 4, "mercenaries living there: " + mercs);
            sweep(level, camp.mid, 40);
            MapIntel.forget(level, camp.mid);
            MapIntel.forget(level, c.site);
        } finally {
            while (d.camps.size() > before) d.camps.removeLast();
            FobManager.restoreBase(level, old);
        }
        h.succeed();
    }
}
