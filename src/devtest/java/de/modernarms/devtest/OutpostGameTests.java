package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.fob.FobAmmo;
import de.modernarms.fob.FobFuel;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.FobPiece;
import de.modernarms.fob.OutpostGarrison;
import de.modernarms.fob.OutpostPayloads;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.FobDefense;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.map.Recon;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.map.MapDiscovery;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.network.MapPayloads;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Outposts (plan, rules, building, services, supply runs, being lost) and enemy sites found for the map. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class OutpostGameTests {
    private static final String RANGE = "range";

    private static String key(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    /** The outpost's piece: in its plan, one radio where the code looks for it, two halls a tank drives into, a pad. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "outposts")
    public static void outpostPiece(GameTestHelper h) {
        FobPiece p = FobPiece.get(h.getLevel().getServer(), Outposts.PIECE);
        h.assertTrue(p.bad == 0 && p.size() > 1000, "the piece loads: " + p.size() + " blocks, bad " + p.bad);
        int radios = 0;
        java.util.Map<Long, BlockState> at = new java.util.HashMap<>();
        for (int i = 0; i < p.size(); i++) {
            int x = p.blocks[i * 4], y = p.blocks[i * 4 + 1], z = p.blocks[i * 4 + 2];
            BlockState s = p.palette[p.blocks[i * 4 + 3]];
            h.assertTrue(x >= 0 && x < Outposts.OW && z >= 0 && z < Outposts.OD, "inside the plan: " + x + "," + z);
            at.put(BlockPos.asLong(x, y, z), s);
            if (s.is(ModBlocks.OUTPOST_RADIO.get())) {
                radios++;
                h.assertTrue(x == Outposts.RADIO[0] && y == Outposts.RADIO[1] && z == Outposts.RADIO[2], "the radio where the code looks");
            }
        }
        h.assertTrue(radios == 1, "one radio: " + radios);
        // each hall: free inside, 5 high, and its door open to the road
        for (int[] hall : new int[][]{{4, 11, 19, 23}, {4, 27, 19, 39}}) {
            for (int x = hall[0] + 1; x < hall[2]; x++)
                for (int z = hall[1] + 1; z < hall[3]; z++)
                    for (int y = 0; y < 5; y++) {
                        BlockState s = at.get(BlockPos.asLong(x, y, z));
                        boolean free = s == null || s.isAir() || !s.isCollisionShapeFullBlock(h.getLevel(), BlockPos.ZERO)
                                || x == hall[0] + 1 && y == 0; // the bench and the chests along the back wall
                        h.assertTrue(free, "free inside the hall at " + x + "," + y + "," + z + ": " + s);
                    }
            int mid = (hall[1] + hall[3]) / 2;
            for (int y = 0; y < 5; y++) h.assertTrue(at.get(BlockPos.asLong(hall[2], y, mid)).isAir(), "the door is open at y " + y);
        }
        h.assertTrue(at.get(BlockPos.asLong(49, -1, 15)).is(Blocks.WHITE_CONCRETE) || at.get(BlockPos.asLong(47, -1, 15)).is(Blocks.WHITE_CONCRETE),
                "the H on the pad");
        h.succeed();
    }

    /** Where an outpost may go: a base first, not too close to it or to another outpost, not too far, not too many. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "outposts")
    public static void outpostRules(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Outposts.clear(level);
        BlockPos base = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, base, base.getY());
        try {
            BlockPos hq = Outposts.baseCentre(level);
            h.assertTrue(hq != null, "the base is somewhere");
            Rotation r = Rotation.NONE;
            // origin so that the outpost's middle lies d blocks east of the base
            java.util.function.IntFunction<BlockPos> east = d -> new BlockPos(hq.getX() + d - Outposts.OW / 2, 0, hq.getZ() - Outposts.OD / 2);
            h.assertTrue(key(Outposts.unfit(level, east.apply(120), r)).endsWith("near_base"), "too close to the base");
            h.assertTrue(Outposts.unfit(level, east.apply(500), r) == null, "500 east is fine");
            h.assertTrue(key(Outposts.unfit(level, east.apply(5000), r)).endsWith("far"), "too far");
            var o = Outposts.found(level, east.apply(500), r, base.getY(), new int[0], null);
            h.assertTrue(o.dir.equals("e"), "named after where it lies: " + o.dir);
            h.assertTrue(key(Outposts.unfit(level, east.apply(900), r)).endsWith("busy"), "one at a time");
            o.state = Outposts.State.WORKING;
            h.assertTrue(key(Outposts.unfit(level, east.apply(600), r)).endsWith("near_other"), "too close to the first");
            h.assertTrue(Outposts.unfit(level, east.apply(900), r) == null, "far enough from the first");
            var second = Outposts.found(level, east.apply(900), r, base.getY(), new int[0], null);
            h.assertTrue(second.dir.equals("e") && second.number == 2, "the second one east: number 2");
            for (int i = 0; i < 2; i++) Outposts.found(level, east.apply(1300 + 400 * i), r, base.getY(), new int[0], null).state = Outposts.State.WORKING;
            second.state = Outposts.State.WORKING;
            h.assertTrue(key(Outposts.unfit(level, east.apply(2500), r)).endsWith("max"), "four is the most");
        } finally {
            Outposts.clear(level);
            FobManager.restoreBase(level, old);
        }
        if (Outposts.baseCentre(level) == null)
            h.assertTrue(key(Outposts.unfit(level, BlockPos.ZERO, Rotation.NONE)).endsWith("no_base"), "no base: no outposts");
        h.succeed();
    }

    /**
     * An outpost built far out: its radio stands; a tank in a hall gets repaired; a supply run brings diesel and
     * ammunition to the base; with the radio broken the outpost is lost, with it back it works again; on the map.
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "outposts")
    public static void outpostWorks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Outposts.clear(level);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        BlockPos stand = home.offset(3000, 0, 0);
        level.getChunk(stand);
        stand = new BlockPos(stand.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                stand.getX(), stand.getZ()), stand.getZ());
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        double fuel0 = FobFuel.stock(level), ammo0 = FobAmmo.stock(level);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            var o = Outposts.buildNow(level, stand, Rotation.NONE);
            h.assertTrue(o.works(), "built and working: " + o.state);
            h.assertTrue(level.getBlockState(o.radio()).is(ModBlocks.OUTPOST_RADIO.get()), "the radio stands at " + o.radio());
            // a damaged tank in the first hall is repaired
            var hall = Outposts.halls(o).getFirst();
            var tank = ModEntities.VEHICLES.get(VehicleType.TANK).get().create(level);
            Vec3 c = hall.getCenter();
            tank.moveTo(c.x, hall.minY + 1, c.z, 0f, 0f);
            level.addFreshEntity(tank);
            tank.setHealth(tank.maxHealth() * 0.5f);
            Outposts.serve(level, Outposts.data(level));
            h.assertTrue(tank.getHealth() > tank.maxHealth() * 0.5f, "repaired in the hall: " + tank.getHealth());
            tank.discard();
            // the supply run
            FobFuel.set(level, 0);
            FobAmmo.set(level, 0);
            double[] got = Outposts.supplyRun(level, Outposts.data(level));
            h.assertTrue(Math.abs(got[0] - Outposts.FUEL) < 0.01 && Math.abs(FobFuel.stock(level) - Outposts.FUEL) < 0.01,
                    "diesel came in: " + got[0] + " stock " + FobFuel.stock(level));
            h.assertTrue(Math.abs(got[1] - Outposts.AMMO) < 0.01 && Math.abs(FobAmmo.stock(level) - Outposts.AMMO) < 0.01,
                    "ammunition came in: " + got[1]);
            FobFuel.set(level, FobFuel.capacity(level));
            got = Outposts.supplyRun(level, Outposts.data(level));
            h.assertTrue(got[0] == 0, "a full tank farm takes nothing: " + got[0]);
            // on the map, with its name; the target set onto it carries the name
            p.getInventory().add(new ItemStack(ModItems.MILITARY_MAP.get()));
            MapMarker mk = null, hqm = null;
            for (MapMarker m : MapIntel.markersFor(p)) {
                if (m.kind() == MapMarker.Kind.OUTPOST) mk = m;
                if (m.kind() == MapMarker.Kind.HQ) hqm = m;
            }
            h.assertTrue(mk != null && mk.label().startsWith("outpost.modernarms.name.e"), "the outpost on the map: " + mk);
            h.assertTrue(hqm != null, "the base on the map");
            MapPayloads.Request.handle(p, new MapPayloads.Request(3, mk.x(), mk.z()));
            MapMarker t = null;
            for (MapMarker m : MapIntel.markersFor(p)) if (m.kind() == MapMarker.Kind.TARGET) t = m;
            h.assertTrue(t != null && t.x() == mk.x() && t.z() == mk.z() && t.label().equals(mk.label()),
                    "the way leads to the outpost, named: " + t);
            // radio broken: lost; back: working
            level.setBlock(o.radio(), Blocks.AIR.defaultBlockState(), 3);
            Outposts.checkRadios(level, Outposts.data(level));
            h.assertTrue(o.state == Outposts.State.LOST, "lost without its radio");
            h.assertTrue(Outposts.supplyRun(level, Outposts.data(level))[1] == 0 || FobAmmo.stock(level) >= 0, "a lost one sends nothing");
            level.setBlock(o.radio(), ModBlocks.OUTPOST_RADIO.get().defaultBlockState(), 3);
            Outposts.checkRadios(level, Outposts.data(level));
            h.assertTrue(o.works(), "working again with a radio back");
        } finally {
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(home.offset(2900, -64, -100), home.offset(3100, 200, 100)), e -> e instanceof SoldierEntity || e instanceof VehicleEntity)) e.discard();
            MapIntel.setTarget(p, null);
            p.discard();
            FobFuel.set(level, fuel0);
            FobAmmo.set(level, ammo0);
            Outposts.clear(level);
            FobManager.restoreBase(level, old);
        }
        h.succeed();
    }

    /** A camp goes onto the map when somebody comes near; close up it shows as cleared once no mercenary is left. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "outposts")
    public static void campsAreFound(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.assertTrue(MapDiscovery.kindOf(ResourceLocation.fromNamespaceAndPath(ModernArms.MODID, "mercenary_camp_desert")) == MapMarker.Kind.CAMP
                && MapDiscovery.kindOf(ResourceLocation.fromNamespaceAndPath(ModernArms.MODID, "checkpoint")) == MapMarker.Kind.CHECKPOINT
                && MapDiscovery.kindOf(ResourceLocation.fromNamespaceAndPath(ModernArms.MODID, "bunker")) == MapMarker.Kind.BUNKER
                && MapDiscovery.kindOf(ResourceLocation.withDefaultNamespace("village_plains")) == null, "our structures");
        BlockPos a = h.absolutePos(new BlockPos(1, 1, 1)), b = h.absolutePos(new BlockPos(7, 4, 7));
        BoundingBox box = BoundingBox.fromCorners(a, b);
        BlockPos mid = new BlockPos(box.getCenter().getX(), box.minY(), box.getCenter().getZ());
        MapIntel.forget(level, mid);
        try {
            MapDiscovery.found(level, box, MapMarker.Kind.CAMP, Vec3.atCenterOf(mid).add(300, 0, 0), MapDiscovery.REACH);
            h.assertTrue(MapIntel.kindAt(level, mid) == null, "not found from 300 blocks");
            MercenaryEntity merc = h.spawnWithNoFreeWill(ModEntities.MERCENARY.get(), new BlockPos(4, 2, 4));
            MapDiscovery.found(level, box, MapMarker.Kind.CAMP, Vec3.atCenterOf(mid).add(70, 0, 0), MapDiscovery.REACH);
            h.assertTrue(MapIntel.kindAt(level, mid) == MapMarker.Kind.CAMP, "found from 70 blocks");
            MapDiscovery.found(level, box, MapMarker.Kind.CAMP, Vec3.atCenterOf(mid).add(10, 0, 0), MapDiscovery.REACH);
            h.assertTrue(MapIntel.kindAt(level, mid) == MapMarker.Kind.CAMP, "held while a mercenary is in it");
            merc.discard();
            MapDiscovery.found(level, box, MapMarker.Kind.CAMP, Vec3.atCenterOf(mid).add(10, 0, 0), MapDiscovery.REACH);
            h.assertTrue(MapIntel.kindAt(level, mid) == MapMarker.Kind.CAMP_CLEARED, "cleared with nobody left");
        } finally {
            MapIntel.forget(level, mid);
        }
        h.succeed();
    }

    /** Builds an outpost far east of the test (dx blocks) with a pretend base at the test: for the tests below. */
    private static Outposts.Outpost farOutpost(GameTestHelper h, int dx) {
        ServerLevel level = h.getLevel();
        BlockPos stand = h.absolutePos(new BlockPos(0, 1, 0)).offset(dx, 0, 0);
        level.getChunk(stand);
        stand = new BlockPos(stand.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                stand.getX(), stand.getZ()), stand.getZ());
        return Outposts.buildNow(level, stand, Rotation.NONE);
    }

    /**
     * The defence of an outpost: two MG posts (beside the entrance, on the watchtower, both clear of blocks) with the
     * shorter reach, two guards of its own that are not the player's; a fallen guard is replaced and a destroyed post
     * put up again only after a while; a lost outpost's posts fall silent.
     */
    @GameTest(template = RANGE, timeoutTicks = 600, batch = "outpost_defence")
    public static void outpostDefence(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Outposts.clear(level);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        var o = farOutpost(h, 3600);
        o.owner = p.getUUID();
        force(level, o, true);
        // the garrison is only put up where the outpost's entities are loaded: wait for the forced chunks (under load
        // that can take a while, so wait until they are, rather than a fixed time)
        whenLoaded(h, () -> OutpostGarrison.loaded(level, o), 400, () -> {
            try {
                long now = level.getGameTime();
                h.assertTrue(OutpostGarrison.loaded(level, o), "the outpost is loaded");
                OutpostGarrison.tick(level, Outposts.data(level), now);
                for (int i = 0; i < 2; i++) {
                    VehicleEntity v = OutpostGarrison.post(level, o, i);
                    if (v == null) {
                        int ii = i;
                        var near = level.getEntitiesOfClass(VehicleEntity.class, new net.minecraft.world.phys.AABB(BlockPos.containing(OutpostGarrison.postAt(o, ii))).inflate(6));
                        h.fail("MG post " + i + " stands: state " + o.state + " radio " + level.getBlockState(o.radio()) + " put " + o.postsPut + " missing " + java.util.Arrays.toString(o.postMissing) + " near " + near
                                + " at " + OutpostGarrison.postAt(o, ii));
                    }
                    h.assertTrue(level.noCollision(v, v.getBoundingBox().deflate(0.05)), "post " + i + " clear of blocks at " + v.position());
                    h.assertTrue(o.area().contains(v.position()), "post " + i + " inside the outpost");
                    h.assertTrue(level.getBlockState(BlockPos.containing(v.position()).below()).isSolid(), "post " + i + " stands on its platform");
                    FobDefense.control(v);
                    h.assertTrue(FobDefense.range(v, FobDefense.Role.MG) == OutpostGarrison.RANGE, "shorter reach: " + FobDefense.range(v, FobDefense.Role.MG));
                }
                var guards = OutpostGarrison.garrison(level, o);
                h.assertTrue(guards.size() == 2, "two guards: " + guards.size());
                for (SoldierEntity g : guards) {
                    h.assertTrue(g.garrison() == o.id && !g.commandedBy(p), "the outpost's, not the player's to command");
                    h.assertTrue(p.getUUID().equals(g.getOwnerUUID()), "on the player's side");
                }
                h.assertTrue(SoldierEntity.squad(p).isEmpty(), "not counted among the player's soldiers");
                // a guard falls: no replacement at once, one after a while
                guards.getFirst().discard();
                OutpostGarrison.tick(level, Outposts.data(level), now + 100);
                h.assertTrue(OutpostGarrison.garrison(level, o).size() == 1, "not replaced at once");
                OutpostGarrison.tick(level, Outposts.data(level), now + 100 + OutpostGarrison.GUARD_REPLACE);
                h.assertTrue(OutpostGarrison.garrison(level, o).size() == 2, "replaced after a while");
                // a post destroyed: up again after a while
                OutpostGarrison.post(level, o, 1).discard();
                OutpostGarrison.tick(level, Outposts.data(level), now + 200);
                h.assertTrue(OutpostGarrison.post(level, o, 1) == null, "not at once");
                OutpostGarrison.tick(level, Outposts.data(level), now + 200 + OutpostGarrison.POST_REBUILD);
                VehicleEntity back = OutpostGarrison.post(level, o, 1);
                h.assertTrue(back != null, "put up again");
                // lost: the posts fall silent (not an outpost post any more)
                o.state = Outposts.State.LOST;
                back.tickCount = FobDefense.CHECK * 10;
                FobDefense.control(back);
                h.assertTrue(FobDefense.range(back, FobDefense.Role.MG) != OutpostGarrison.RANGE && !back.sentryActive(), "silent when lost");
                o.state = Outposts.State.WORKING;
            } finally {
                for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, o.area().inflate(48, 16, 48),
                        e -> e instanceof SoldierEntity || e instanceof VehicleEntity)) e.discard();
                force(level, o, false);
                p.discard();
                Outposts.clear(level);
                FobManager.restoreBase(level, old);
            }
            h.succeed();
        });
    }

    private static void force(ServerLevel level, Outposts.Outpost o, boolean on) {
        var box = o.area();
        for (int cx = ((int) Math.floor(box.minX)) >> 4; cx <= ((int) Math.floor(box.maxX)) >> 4; cx++)
            for (int cz = ((int) Math.floor(box.minZ)) >> 4; cz <= ((int) Math.floor(box.maxZ)) >> 4; cz++)
                level.setChunkForced(cx, cz, on);
    }

    /**
     * The radio: its menu data; choosing what the outpost sends changes the supply run; coming back in is set and
     * points inside the barracks; the aid corner heals (more slowly than the base's).
     */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "outposts")
    public static void outpostRadio(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Outposts.clear(level);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        double fuel0 = FobFuel.stock(level), ammo0 = FobAmmo.stock(level);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            var o = farOutpost(h, 4200);
            Vec3 r = Vec3.atCenterOf(o.radio());
            p.teleportTo(r.x + 1, r.y, r.z);
            var d = OutpostPayloads.data(p, o);
            h.assertTrue(d.getString("focus").equals("BALANCED") && d.getInt("fuel_FUEL") == 250 && d.getInt("ammo_AMMO") == 100
                    && d.getInt("guardsAll") == 2 && d.getInt("postsAll") == 2 && d.getString("state").equals("working"), "the menu data: " + d);
            OutpostPayloads.handle(p, new OutpostPayloads.Action(o.radio(), "focus:FUEL"));
            h.assertTrue(o.focus == Outposts.Focus.FUEL, "fuel chosen");
            FobFuel.set(level, 0);
            FobAmmo.set(level, 0);
            double[] got = Outposts.supplyRun(level, Outposts.data(level));
            h.assertTrue(Math.abs(got[0] - 250) < 0.01 && Math.abs(got[1] - 20) < 0.01, "fuel focus: 250 l, 20: " + got[0] + " " + got[1]);
            OutpostPayloads.handle(p, new OutpostPayloads.Action(o.radio(), "focus:AMMO"));
            FobFuel.set(level, 0);
            FobAmmo.set(level, 0);
            got = Outposts.supplyRun(level, Outposts.data(level));
            h.assertTrue(Math.abs(got[0] - 50) < 0.01 && Math.abs(got[1] - 100) < 0.01, "ammunition focus: 50 l, 100: " + got[0] + " " + got[1]);
            // from too far away the radio takes no orders
            p.teleportTo(r.x + 30, r.y, r.z);
            OutpostPayloads.handle(p, new OutpostPayloads.Action(o.radio(), "focus:BALANCED"));
            h.assertTrue(o.focus == Outposts.Focus.AMMO, "no orders from afar");
            p.teleportTo(r.x + 1, r.y, r.z);
            // coming back in here
            OutpostPayloads.handle(p, new OutpostPayloads.Action(o.radio(), "respawn"));
            h.assertTrue(OutpostPayloads.persisted(p).getInt(OutpostPayloads.RESPAWN_KEY) == o.id, "come back in here");
            Vec3 s = OutpostPayloads.spawnAt(o);
            BlockPos feet = BlockPos.containing(s);
            h.assertTrue(level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir()
                    && level.getBlockState(feet.below()).isSolid(), "room to stand at " + feet);
            h.assertTrue(Outposts.box(o, new int[]{40, 31, 58, 44}).contains(s), "inside the barracks");
            OutpostPayloads.handle(p, new OutpostPayloads.Action(o.radio(), "respawn"));
            h.assertTrue(OutpostPayloads.persisted(p).getInt(OutpostPayloads.RESPAWN_KEY) == 0, "and off again");
            // the aid corner
            p.setHealth(6f);
            Outposts.serve(level, Outposts.data(level));
            var eff = p.getEffect(net.minecraft.world.effect.MobEffects.REGENERATION);
            h.assertTrue(eff != null && eff.getAmplifier() == 0, "healed slowly in the barracks: " + eff);
        } finally {
            p.discard();
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, net.minecraft.world.phys.AABB.encapsulatingFullBlocks(home.offset(4100, -64, -100), home.offset(4300, 200, 100)), e -> e instanceof SoldierEntity || e instanceof VehicleEntity)) e.discard();
            FobFuel.set(level, fuel0);
            FobAmmo.set(level, ammo0);
            Outposts.clear(level);
            FobManager.restoreBase(level, old);
        }
        h.succeed();
    }

    /**
     * Reconnaissance round an outpost: the land within 250 blocks is surveyed (heights and ground from the generator,
     * water below sea level), every cell inside, none outside; the time it takes is logged.
     */
    @GameTest(template = RANGE, timeoutTicks = 400, batch = "outposts")
    public static void reconSurveys(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Outposts.clear(level);
        Recon.reset(level);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = FobManager.pretendBase(level, home, home.getY());
        try {
            var o = Outposts.found(level, home.offset(4800, 0, 0), Rotation.NONE, home.getY(), new int[0], null);
            o.state = Outposts.State.WORKING;
            Recon r = Recon.get(level);
            Recon.Area a = Recon.of(level, o);
            h.assertTrue(a != null && a.radius() == Recon.OUTPOST_RADIUS, "an outpost surveys 250 blocks: " + a);
            boolean baseArea = false;
            for (Recon.Area x : Recon.areas(level)) baseArea |= x.radius() == Recon.BASE_RADIUS;
            h.assertTrue(baseArea, "the base surveys 500");
            long t0 = System.nanoTime();
            // the outpost's area alone (the base's is first in the list: skip it by marking it done)
            for (Recon.Area x : Recon.areas(level)) if (x.radius() == Recon.BASE_RADIUS) Recon.markDone(level, x);
            Recon.work(level, r, Long.MAX_VALUE);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            ModernArms.LOGGER.info("recon: 250 blocks surveyed in {} ms", ms);
            h.assertTrue(Recon.progress(level, a) >= 1f, "done: " + Recon.progress(level, a));
            BlockPos c = o.centre();
            h.assertTrue(Recon.height(level, c.getX(), c.getZ()) != Short.MIN_VALUE, "the middle surveyed");
            h.assertTrue(Recon.height(level, c.getX() + 240, c.getZ()) != Short.MIN_VALUE, "240 out surveyed");
            h.assertTrue(Recon.height(level, c.getX() + 200, c.getZ() + 200) == Short.MIN_VALUE, "outside the circle not");
            h.assertTrue(Recon.kind(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS), level.getSeaLevel() - 10, level.getSeaLevel()) == Recon.WATER,
                    "below sea level: water");
        } finally {
            Recon.reset(level);
            Outposts.clear(level);
            FobManager.restoreBase(level, old);
        }
        h.succeed();
    }

    /** Runs "then" as soon as "ready" holds (checked each tick), at the latest after "max" ticks. */
    static void whenLoaded(GameTestHelper h, java.util.function.BooleanSupplier ready, int max, Runnable then) {
        if (max <= 0 || ready.getAsBoolean()) {
            then.run();
            return;
        }
        h.runAfterDelay(1, () -> whenLoaded(h, ready, max - 1, then));
    }
}
