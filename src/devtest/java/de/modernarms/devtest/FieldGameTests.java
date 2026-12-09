package de.modernarms.devtest;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.fob.FobGuards;
import de.modernarms.fob.FobLife;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.FobRadio;
import de.modernarms.gear.Diving;
import de.modernarms.item.GunItem;
import de.modernarms.map.MapMarker;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.world.Caches;
import de.modernarms.world.Wildlife;
import de.modernarms.world.WorldEvents;
import de.modernarms.world.Wrecks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Out in the field and in the base: caches, events, wrecks, diving, wildlife, the day of the base and its loudspeakers. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class FieldGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 a = h.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0f, 0f);
        return p;
    }

    private static void sweep(ServerLevel level, BlockPos at, int r) {
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(at).inflate(r), e -> e instanceof SoldierEntity
                || e instanceof MercenaryEntity || e instanceof ItemEntity || e instanceof VehicleEntity)) {
            e.ejectPassengers();
            e.discard();
        }
    }

    private static boolean holds(Container c, java.util.function.Predicate<ItemStack> p) {
        for (int i = 0; i < c.getContainerSize(); i++) if (p.test(c.getItem(i))) return true;
        return false;
    }

    /** A note: the cache lies 120-320 blocks off; read, its search area is on the map; dug in: chest under coarse dirt with a gun; opened: found. */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "field")
    public static void cacheNoteLeadsToBuriedChest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        BlockPos from = h.absolutePos(new BlockPos(2, 1, 2));
        Caches d = Caches.get(level);
        Caches.Cache c = Caches.create(level, from, level.random);
        try {
            h.assertTrue(c != null, "a cache");
            double dist = Math.hypot(c.x - from.getX(), c.z - from.getZ());
            h.assertTrue(dist >= Caches.MIN - 1 && dist <= Caches.MAX + 1, "how far: " + dist);
            h.assertTrue(Math.hypot(c.areaX - c.x, c.areaZ - c.z) <= Caches.AREA, "the search area round it");
            ItemStack note = Caches.note(c);
            List<MapMarker> marks = new ArrayList<>();
            Caches.markers(level, marks);
            h.assertTrue(marks.stream().noneMatch(m -> m.x() == c.areaX && m.z() == c.areaZ), "unread: not on the map");
            Caches.read(p, note);
            Caches.markers(level, marks);
            h.assertTrue(c.read && marks.stream().anyMatch(m -> m.kind() == MapMarker.Kind.CACHE_AREA && m.x() == c.areaX), "read: on the map");
            h.assertTrue(Caches.hint(c).getString().contains("m"), "a hint: " + Caches.hint(c).getString());
            // dig it in here instead of out there
            BlockPos here = h.absolutePos(new BlockPos(8, 1, 8));
            c.x = here.getX();
            c.z = here.getZ();
            Caches.bury(level, c);
            h.assertTrue(c.placed && c.chest != null && level.getBlockState(c.chest).is(Blocks.CHEST), "a chest");
            h.assertTrue(level.getBlockState(c.chest.above()).is(Blocks.COARSE_DIRT), "under coarse dirt");
            Container box = (Container) level.getBlockEntity(c.chest);
            h.assertTrue(holds(box, st -> st.getItem() instanceof GunItem), "a gun in it");
            Caches.open(p, c.chest);
            h.assertTrue(c.found && ServiceRecord.get(p, ServiceRecord.CACHES) == 1, "found, counted");
            marks.clear();
            Caches.markers(level, marks);
            h.assertTrue(marks.stream().noneMatch(m -> m.kind() == MapMarker.Kind.CACHE_AREA && m.x() == c.areaX), "off the map");
            for (BlockPos b : BlockPos.betweenClosed(c.chest.offset(-2, -1, -2), c.chest.offset(3, 4, 3)))
                if (b.getY() > h.absolutePos(BlockPos.ZERO).getY()) level.setBlock(b, Blocks.AIR.defaultBlockState(), 2 | 16);
        } finally {
            if (c != null) d.caches.remove(c);
            p.discard();
        }
        h.succeed();
    }

    /** Events: the call; a crash site (smoke, a crate with a gun, opened: over); a jeep with half a tank; a cut-off soldier freed. */
    @GameTest(template = RANGE, timeoutTicks = 60, batch = "field")
    public static void worldEventsCrashJeepRescue(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        WorldEvents d = WorldEvents.get(level);
        List<WorldEvents.Event> made = new ArrayList<>();
        BlockPos o = h.absolutePos(new BlockPos(10, 1, 10));
        try {
            WorldEvents.Event far = WorldEvents.start(level, p, WorldEvents.Type.CRASH);
            h.assertTrue(far != null, "an event");
            made.add(far);
            double dist = Math.hypot(far.pos.getX() - p.getX(), far.pos.getZ() - p.getZ());
            h.assertTrue(dist >= WorldEvents.MIN - 2 && dist <= WorldEvents.MAX + 2, "how far: " + dist);
            List<MapMarker> marks = new ArrayList<>();
            WorldEvents.markers(level, marks);
            h.assertTrue(marks.stream().anyMatch(m -> m.kind() == MapMarker.Kind.EVENT), "on the map");
            // the crash, here
            far.pos = o;
            WorldEvents.place(level, far);
            h.assertTrue(far.crate != null && level.getBlockState(far.crate).is(ModBlocks.SUPPLY_CRATE.get()), "the crate");
            h.assertTrue(holds((Container) level.getBlockEntity(far.crate), st -> st.getItem() instanceof GunItem), "a gun in it");
            boolean smoke = false;
            for (BlockPos b : BlockPos.betweenClosed(o.offset(-6, -2, -6), o.offset(6, 14, 6)))
                if (level.getBlockState(b).is(Blocks.CAMPFIRE)) smoke = true;
            h.assertTrue(smoke, "the smoke column");
            WorldEvents.open(p, far.crate);
            h.assertTrue(far.done && ServiceRecord.get(p, ServiceRecord.EVENTS) == 1, "opened: over");
            sweep(level, o, 48);
            // the jeep
            WorldEvents.Event jeep = new WorldEvents.Event();
            jeep.type = WorldEvents.Type.JEEP;
            jeep.pos = o.offset(-6, 0, 6);
            jeep.until = level.getGameTime() + WorldEvents.STAY;
            d.events.add(jeep);
            made.add(jeep);
            WorldEvents.place(level, jeep);
            VehicleEntity v = level.getEntity(jeep.entities.getFirst()) instanceof VehicleEntity x ? x : null;
            h.assertTrue(v != null && v.getFuel() > 0 && v.getFuel() < v.fuelCapacity() && v.getHealth() < v.maxHealth(), "half a tank, knocked about");
            // the cut-off soldier
            WorldEvents.Event help = new WorldEvents.Event();
            help.type = WorldEvents.Type.DISTRESS;
            help.pos = o.offset(6, 0, -6);
            help.until = level.getGameTime() + WorldEvents.STAY;
            d.events.add(help);
            made.add(help);
            WorldEvents.place(level, help);
            SoldierEntity s = (SoldierEntity) level.getEntity(help.entities.getFirst());
            h.assertTrue(s != null && s.isInvulnerable() && s.getOwnerUUID() == null, "pinned down");
            h.assertTrue(help.entities.size() == 4, "searched by three: " + help.entities.size());
            // the searchers right by him: not yet
            for (int i = 1; i < help.entities.size(); i++) if (level.getEntity(help.entities.get(i)) instanceof MercenaryEntity m) m.moveTo(s.getX() + 3, s.getY(), s.getZ());
            p.moveTo(s.getX() + 1, s.getY(), s.getZ());
            WorldEvents.update(level, d, help, level.getGameTime());
            h.assertFalse(help.done, "enemies near");
            for (int i = 1; i < help.entities.size(); i++) if (level.getEntity(help.entities.get(i)) instanceof Entity m) m.discard();
            WorldEvents.update(level, d, help, level.getGameTime());
            h.assertTrue(help.done && p.getUUID().equals(s.getOwnerUUID()) && !s.isInvulnerable(), "freed, joins");
            h.assertTrue(ServiceRecord.get(p, ServiceRecord.EVENTS) == 2, "counted");
        } finally {
            d.events.removeAll(made);
            for (BlockPos b : BlockPos.betweenClosed(o.offset(-9, 0, -9), o.offset(9, 14, 9))) level.setBlock(b, Blocks.AIR.defaultBlockState(), 2 | 16);
            sweep(level, o, 48);
            p.discard();
        }
        h.succeed();
    }

    /** A wreck on the bottom: built round a chest full of loot; opened, it counts. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "field")
    public static void wreckHoldsLoot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(1.5, 2, 1.5));
        Wrecks d = Wrecks.get(level);
        BlockPos o = h.absolutePos(new BlockPos(6, 1, 6));
        List<Wrecks.Wreck> made = new ArrayList<>();
        try {
            for (Wrecks.Kind k : Wrecks.Kind.values()) {
                Wrecks.Wreck w = new Wrecks.Wreck();
                w.kind = k;
                w.pos = o;
                Wrecks.build(level, w, level.random);
                h.assertTrue(w.chest != null && level.getBlockState(w.chest).is(Blocks.CHEST), k + ": a chest");
                h.assertTrue(holds((Container) level.getBlockEntity(w.chest), st -> !st.isEmpty()), k + ": loot");
                d.wrecks.add(w);
                made.add(w);
                Wrecks.open(p, w.chest);
                h.assertTrue(w.looted && w.seen, k + ": looted");
                for (BlockPos b : BlockPos.betweenClosed(o.offset(-12, 0, -12), o.offset(12, 8, 12))) level.setBlock(b, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            h.assertTrue(ServiceRecord.get(p, ServiceRecord.WRECKS) == 3, "three wrecks");
            List<MapMarker> marks = new ArrayList<>();
            Wrecks.markers(level, marks);
            h.assertTrue(marks.stream().filter(m -> m.kind() == MapMarker.Kind.WRECK).count() >= 3, "on the map");
        } finally {
            d.wrecks.removeAll(made);
            sweep(level, o, 20);
            p.discard();
        }
        h.succeed();
    }

    /** Diving: under water you breathe from the tank (its air goes down); at the surface it fills again. Fins swim fast. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "field")
    public static void divingTankAndFins(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = player(h, new Vec3(3.5, 2, 3.5));
        BlockPos at = BlockPos.containing(p.position());
        try {
            ItemStack tank = new ItemStack(ModItems.OXYGEN_TANK.get());
            h.assertTrue(Diving.air(tank) == Diving.TANK, "full");
            p.setItemSlot(EquipmentSlot.CHEST, tank);
            for (int y = 0; y < 3; y++) level.setBlock(at.above(y), Blocks.WATER.defaultBlockState(), 2);
            p.setAirSupply(5);
            Diving.breathe(p);
            ItemStack worn = p.getItemBySlot(EquipmentSlot.CHEST);
            h.assertTrue(p.getAirSupply() == p.getMaxAirSupply() && Diving.air(worn) == Diving.TANK - 1, "breathing from it: " + Diving.air(worn));
            for (int y = 0; y < 3; y++) level.setBlock(at.above(y), Blocks.AIR.defaultBlockState(), 2);
            Diving.breathe(p);
            h.assertTrue(Diving.air(p.getItemBySlot(EquipmentSlot.CHEST)) == Diving.TANK, "filled at the surface");
            Diving.setAir(worn, 0);
            for (int y = 0; y < 3; y++) level.setBlock(at.above(y), Blocks.WATER.defaultBlockState(), 2);
            p.setAirSupply(5);
            Diving.breathe(p);
            h.assertTrue(p.getAirSupply() == 5, "empty: no air from it");
            var mods = new ItemStack(ModItems.SWIM_FINS.get()).get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
            h.assertTrue(mods != null && mods.modifiers().stream().anyMatch(e -> e.attribute().equals(Attributes.WATER_MOVEMENT_EFFICIENCY)
                    && e.modifier().amount() > 0.5), "fins swim fast");
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.DIVING_MASK.get()));
            h.assertTrue(Diving.mask(p), "the mask on");
        } finally {
            for (int y = 0; y < 3; y++) level.setBlock(at.above(y), Blocks.AIR.defaultBlockState(), 2);
            p.discard();
        }
        h.succeed();
    }

    /** A shot: the cow runs away from it. */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "field")
    public static void animalsRunFromShots(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Cow cow = EntityType.COW.create(level);
        Vec3 c = h.absoluteVec(new Vec3(6.5, 1, 6.5));
        cow.moveTo(c.x, c.y, c.z, 0f, 0f);
        level.addFreshEntity(cow);
        Vec3 shot = h.absoluteVec(new Vec3(2.5, 2, 6.5));
        // once it stands on the ground
        h.runAfterDelay(10, () -> {
            try {
                h.assertTrue(Wildlife.flee(level, shot, 20) >= 1, "it heard");
                BlockPos to = cow.getNavigation().getTargetPos();
                h.assertTrue(to != null && Vec3.atCenterOf(to).distanceTo(shot) > cow.position().distanceTo(shot) + 5, "away from the shot: " + to);
            } finally {
                cow.discard();
            }
            h.succeed();
        });
    }

    /**
     * The day of the base (a pretend base laid so that its barracks are here): falling in at the flag, lunch in the
     * day room, bunks at night - each to his own place; on guard: not; the change of the watch puts a free soldier on
     * the post and the guard off duty. Announcements reach those in the base.
     */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "field")
    public static void baseDayAndWatch(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos t0 = h.absolutePos(BlockPos.ZERO);
        // plan (117, 28) of the barracks' front lands on the test
        Object[] old = FobManager.pretendBase(level, t0.offset(-112, 0, -24), t0.getY() - 1);
        boolean had1 = FobManager.pretendStage(level, "barracks_1", true), had2 = FobManager.pretendStage(level, "barracks_2", false);
        long time = level.getDayTime();
        Config.BASE_LIFE.set(true);
        ServerPlayer p = player(h, new Vec3(2.5, 2, 2.5));
        List<SoldierEntity> men = new ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                SoldierEntity s = ModEntities.SOLDIER.get().create(level);
                Vec3 at = h.absoluteVec(new Vec3(2.5 + i, 1, 6.5));
                s.moveTo(at.x, at.y, at.z, 0f, 0f);
                s.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.MOB_SUMMONED, null);
                s.setOwner(p);
                s.setItemSlot(EquipmentSlot.MAINHAND, ModItems.GUNS.get("m4a1").get().createFull());
                level.addFreshEntity(s);
                s.orderHold(at);
                men.add(s);
            }
            men.get(3).orderGuard("test_post", men.get(3).position());
            h.assertTrue(FobLife.offDuty(level).size() == 3, "three off duty: " + FobLife.offDuty(level).size());
            FobLife.clear();
            level.setDayTime(600);
            FobLife.update(level);
            h.assertTrue(men.subList(0, 3).stream().allMatch(s -> FobLife.duty(s) != null && FobLife.duty(s).kind() == FobLife.Kind.MUSTER), "falling in");
            h.assertTrue(FobLife.duty(men.get(3)) == null, "the guard stays");
            h.assertTrue(men.subList(0, 3).stream().map(s -> FobLife.duty(s).stand()).distinct().count() == 3, "each his place in the ranks");
            boolean hadRange = FobManager.pretendStage(level, "range_1", true);
            level.setDayTime(2000);
            FobLife.update(level);
            h.assertTrue(men.subList(0, 3).stream().anyMatch(s -> FobLife.duty(s) != null && FobLife.duty(s).kind() == FobLife.Kind.RANGE),
                    "on the range: " + men.stream().map(FobLife::duty).toList() + " lanes " + FobLife.spots(level, "range").size()
                    + " guns " + men.stream().map(x -> String.valueOf(x.gun())).toList() + " hands " + men.stream().map(x -> x.getMainHandItem().toString()).toList());
            FobManager.pretendStage(level, "range_1", hadRange);
            level.setDayTime(6000);
            FobLife.update(level);
            h.assertTrue(men.subList(0, 3).stream().allMatch(s -> FobLife.duty(s) != null && FobLife.duty(s).kind() == FobLife.Kind.SEAT),
                    "lunch: " + men.stream().map(FobLife::duty).toList() + " seats " + FobLife.spots(level, "seats").size() + " off " + FobLife.offDuty(level).size()
                    + " phase " + FobLife.phase(level.getDayTime()));
            level.setDayTime(18000);
            FobLife.update(level);
            // six in the evening went by: the watch changed on its own - one of the three is on the post now, the guard off duty
            List<SoldierEntity> free = FobLife.offDuty(level);
            h.assertTrue(free.size() == 3 && free.contains(men.get(3)) && men.subList(0, 3).stream().filter(s -> s.guardPost() != null).count() == 1,
                    "the evening watch: " + free.size());
            h.assertTrue(free.stream().allMatch(s -> FobLife.duty(s) != null && FobLife.duty(s).kind() == FobLife.Kind.BED)
                    && free.stream().map(s -> FobLife.duty(s).block()).distinct().count() == 3, "a bunk each");
            FobManager.pretendStage(level, "barracks_2", true);
            h.assertTrue(FobLife.spots(level, "beds").stream().allMatch(sp -> sp.stage().equals("barracks_2")), "the new barracks' bunks only");
            FobManager.pretendStage(level, "barracks_2", false);
            // and once more by hand
            int changed = FobLife.changeWatch(level);
            h.assertTrue(changed == 1 && FobGuards.guards(level).stream().anyMatch(s -> "test_post".equals(s.guardPost())), "relieved: " + changed);
            h.assertTrue(FobRadio.announce(level, "meal") >= 1, "heard in the base");
        } finally {
            Config.BASE_LIFE.set(false);
            FobLife.clear();
            level.setDayTime(time);
            for (SoldierEntity s : men) s.discard();
            FobManager.pretendStage(level, "barracks_1", had1);
            FobManager.pretendStage(level, "barracks_2", had2);
            FobManager.restoreBase(level, old);
            p.discard();
        }
        h.succeed();
    }
}
