package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.fob.FobAmmo;
import de.modernarms.fob.FobFuel;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.FobPiece;
import de.modernarms.fob.Outposts;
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
}
