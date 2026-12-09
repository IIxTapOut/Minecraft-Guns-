package de.modernarms.devtest;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.Commanders;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.VillageAllies;
import de.modernarms.fob.Missions;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.record.Guide;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModItems;
import de.modernarms.world.WeatherEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Depth: the service record and its decorations, the guide, allied villages, commanders, the recon mission, weather and night. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class DepthGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    private static void sweep(ServerLevel level, BlockPos at, int r) {
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(r),
                e -> e instanceof SoldierEntity || e instanceof MercenaryEntity || e instanceof ItemEntity)) e.discard();
    }

    /** Stats add up; a decoration comes exactly when its mark is reached, once; the longest kill only goes up. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "depth")
    public static void serviceRecordAwardsDecorations(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        ServiceRecord.add(p, ServiceRecord.MISSIONS, 1);
        h.assertTrue(ServiceRecord.get(p, ServiceRecord.MISSIONS) == 1 && ServiceRecord.has(p, "first_mission"), "first mission");
        h.assertFalse(ServiceRecord.has(p, "mission_veteran"), "not a veteran yet");
        ServiceRecord.add(p, ServiceRecord.HEADSHOTS, 24);
        h.assertFalse(ServiceRecord.has(p, "sharpshooter"), "24 headshots are not 25");
        ServiceRecord.add(p, ServiceRecord.HEADSHOTS, 1);
        h.assertTrue(ServiceRecord.has(p, "sharpshooter"), "25");
        ServiceRecord.add(p, ServiceRecord.HEADSHOTS, 5);
        h.assertTrue(ServiceRecord.of(p).getList("medals", 8).size() == 2, "each once: " + ServiceRecord.of(p).getList("medals", 8));
        ServiceRecord.max(p, ServiceRecord.LONGEST, 120);
        ServiceRecord.max(p, ServiceRecord.LONGEST, 80);
        h.assertTrue(ServiceRecord.get(p, ServiceRecord.LONGEST) == 120, "the longest stays");
        var view = ServiceRecord.view(p);
        h.assertTrue(view.getInt(ServiceRecord.MISSIONS) == 1 && view.contains("guide"), "the book's view: " + view);
        p.discard();
        h.succeed();
    }

    /** The guide: one goal at a time, paid when met; hiding it keeps the step. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "depth")
    public static void guideStepsPay(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        Guide.check(p);
        h.assertTrue(Guide.step(p) == 0, "nothing done yet");
        p.getInventory().add(new ItemStack(ModItems.GUNSMITH_TABLE.get()));
        Guide.check(p);
        h.assertTrue(Guide.step(p) == 1 && p.getInventory().countItem(Items.IRON_INGOT) == 8, "workbench: paid in iron");
        Guide.check(p);
        h.assertTrue(Guide.step(p) == 1, "the next one is not met by the same");
        Guide.toggle(p);
        h.assertTrue(Guide.view(p).getBoolean("hidden") && Guide.step(p) == 1 && "first_gun".equals(Guide.view(p).getString("id")), "hidden, kept");
        p.discard();
        h.succeed();
    }

    /** An allied village: on the map, its militia of three (the friend's, not in his squad), a report of mercenaries near. */
    @GameTest(template = RANGE, timeoutTicks = 60, batch = "depth")
    public static void alliedVillageHasMilitiaAndReports(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        BlockPos centre = h.absolutePos(new BlockPos(8, 1, 8));
        try {
            h.assertTrue(VillageAllies.ally(level, centre, p), "new ally");
            h.assertFalse(VillageAllies.ally(level, centre.offset(20, 0, 0), p), "the same village twice");
            var a = VillageAllies.at(level, centre, 10);
            h.assertTrue(a != null && MapIntel.kindAt(level, a.centre) == MapMarker.Kind.VILLAGE_ALLY, "on the map");
            VillageAllies.militia(level, a, level.getGameTime());
            var militia = VillageAllies.militia(level, a);
            h.assertTrue(militia.size() == VillageAllies.MILITIA_SIZE, "militia: " + militia.size());
            h.assertTrue(militia.stream().allMatch(s -> s.garrison() == VillageAllies.MILITIA && p.getUUID().equals(s.getOwnerUUID())), "garrison of the friend");
            h.assertTrue(SoldierEntity.squad(p).isEmpty(), "not in the squad");
            militia.getFirst().discard();
            VillageAllies.militia(level, a, level.getGameTime());
            h.assertTrue(VillageAllies.militia(level, a).size() == 2, "a loss is not replaced at once");
        } finally {
            VillageAllies.get(level).allies.removeIf(x -> x.centre.closerThan(centre, 200));
            MapIntel.forget(level, centre.atY(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre.getX(), centre.getZ())));
            sweep(level, centre, 64);
            p.discard();
        }
        h.succeed();
    }

    /**
     * A commander: a rough circle on the map; put into the world with his guard of four; marked where he is close up;
     * taken out: his kit drops, the stat counts, he is gone.
     */
    @GameTest(template = RANGE, timeoutTicks = 60, batch = "depth")
    public static void commanderWithGuardDropsHisPapers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        Commanders d = Commanders.get(level);
        BlockPos at = h.absolutePos(new BlockPos(10, 1, 10));
        try {
            d.active = true;
            d.x = at.getX() + 0.5;
            d.z = at.getZ() + 0.5;
            d.toX = d.x;
            d.toZ = d.z;
            d.name = "Rask";
            d.guards = Commanders.GUARDS;
            d.until = level.getGameTime() + Commanders.STAY;
            d.hintX = d.x + 40;
            d.hintZ = d.z;
            Commanders.spawn(level, d);
            h.assertTrue(level.getEntity(d.commander) instanceof MercenaryEntity, "he is there");
            MercenaryEntity c = (MercenaryEntity) level.getEntity(d.commander);
            h.assertTrue(c.getMaxHealth() >= 60, "tough: " + c.getMaxHealth());
            h.assertTrue(d.guard.size() == Commanders.GUARDS, "his guard: " + d.guard.size());
            List<MapMarker> marks = new ArrayList<>();
            Commanders.markers(level, p, marks);
            h.assertTrue(marks.stream().anyMatch(m -> m.kind() == MapMarker.Kind.HVT_AREA && m.x() == (int) d.hintX), "the rough circle");
            h.assertTrue(marks.stream().anyMatch(m -> m.kind() == MapMarker.Kind.HVT), "close up: where he is");
            c.kill();
            h.assertFalse(d.active, "gone");
            h.assertTrue(ServiceRecord.get(p, ServiceRecord.COMMANDERS) == 1 && ServiceRecord.has(p, "hunter"), "counted, decorated");
            var loot = level.getEntitiesOfClass(ItemEntity.class, new AABB(c.blockPosition()).inflate(3));
            h.assertTrue(loot.stream().anyMatch(i -> i.getItem().is(Items.EMERALD) && i.getItem().getCount() >= 24), "his kit");
            h.assertTrue(loot.stream().anyMatch(i -> i.getItem().getItem() instanceof de.modernarms.item.BlueprintItem), "a blueprint");
            marks.clear();
            Commanders.markers(level, p, marks);
            h.assertTrue(marks.isEmpty(), "off the map");
        } finally {
            d.active = false;
            d.commander = null;
            d.guard.clear();
            sweep(level, at, 48);
            p.discard();
        }
        h.succeed();
    }

    /** Recon: guards at each point once someone is near; a mark near a point counts it (not one far off); all three: done, paid. */
    @GameTest(template = RANGE, timeoutTicks = 60, batch = "depth")
    public static void reconMissionMarksThreePoints(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        var d = Missions.data(level);
        BlockPos o = h.absolutePos(new BlockPos(0, 1, 0));
        var m = new Missions.Mission();
        m.type = Missions.Type.RECON;
        m.target = o;
        m.squad = 2;
        m.emeralds = 9;
        m.player = p.getUUID();
        m.deadline = level.getGameTime() + Missions.TIME;
        m.points = new long[]{o.offset(40, 0, 4).asLong(), o.offset(4, 0, 40).asLong(), o.offset(40, 0, 40).asLong()};
        d.active = m;
        try {
            Missions.update(level);
            h.assertTrue(m.guarded == 7 && m.members.size() == 6, "guards at all three: " + m.members.size());
            h.assertTrue(Missions.activeTargets(level).size() == 3, "three on the map");
            Missions.marked(level, p, Vec3.atCenterOf(o.offset(-30, 0, -30)));
            h.assertTrue(m.marked == 0, "too far off");
            Missions.marked(level, p, Vec3.atCenterOf(Missions.point(m, 0)).add(5, 0, 5));
            h.assertTrue(Integer.bitCount(m.marked) == 1 && Missions.activeTargets(level).size() == 2, "one marked: " + m.marked);
            Missions.marked(level, p, Vec3.atCenterOf(Missions.point(m, 1)));
            Missions.marked(level, p, Vec3.atCenterOf(Missions.point(m, 2)));
            h.assertTrue(d.active == null && p.getInventory().countItem(Items.EMERALD) >= 9, "done, paid");
            h.assertTrue(ServiceRecord.get(p, ServiceRecord.RECON) == 3, "three points counted");
        } finally {
            d.active = null;
            sweep(level, o.offset(20, 0, 20), 64);
            p.discard();
        }
        h.succeed();
    }

    /** Night: a campfire at a camp (once), wider rounds; by day the usual ones. Sandstorms only over dry land, in rain. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "depth")
    public static void nightCampfiresAndRounds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos home = h.absolutePos(new BlockPos(10, 1, 10));
        long time = level.getDayTime();
        Config.WEATHER.set(true);
        List<BlockPos> fires = new ArrayList<>();
        try {
            h.assertTrue(WeatherEvents.campfire(level, home), "a campfire");
            for (BlockPos b : BlockPos.betweenClosed(home.offset(-8, -3, -8), home.offset(8, 3, 8)))
                if (level.getBlockState(b).getBlock() instanceof CampfireBlock) fires.add(b.immutable());
            h.assertTrue(fires.size() == 1 && level.getBlockState(fires.getFirst()).getValue(CampfireBlock.LIT), "one, lit");
            h.assertFalse(WeatherEvents.campfire(level, home), "not a second");
            level.setDayTime(18000);
            h.assertTrue(WeatherEvents.night(level) && WeatherEvents.roundRange(level, 22) > 30, "wider rounds at night");
            level.setDayTime(6000);
            h.assertTrue(!WeatherEvents.night(level) && WeatherEvents.roundRange(level, 22) == 22, "by day as ever");
            h.assertFalse(WeatherEvents.sandstorm(level, home), "no storm here");
            h.assertTrue(Math.abs(WeatherEvents.wind(level).length() - 1) < 1e-6, "the wind");
        } finally {
            for (BlockPos b : fires) level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
            level.setDayTime(time);
            Config.WEATHER.set(false);
        }
        h.succeed();
    }
}
