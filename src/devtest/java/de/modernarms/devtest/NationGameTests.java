package de.modernarms.devtest;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.NationSoldierEntity;
import de.modernarms.fob.FobPiece;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.nation.Diplomacy;
import de.modernarms.nation.Nation;
import de.modernarms.nation.NationBases;
import de.modernarms.nation.NationHostility;
import de.modernarms.nation.Nations;
import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.List;

/** The great powers: relations and diplomacy, who fights whom, the bases (palette, building, garrison, sites, map). */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class NationGameTests {
    private static final String RANGE = "range";

    private static void reset(ServerLevel l) {
        Nations d = Nations.get(l);
        for (Nation n : Nation.values()) d.set(null, n, 0);
        for (Nation a : Nation.values()) for (Nation b : Nation.values()) if (a != b) d.setWar(null, a, b, false);
    }

    /** Standing follows the number; gifts warm, alliance and peace need enough goodwill and emeralds; war can be declared. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_relations")
    public static void relationsAndDiplomacy(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            Nations d = Nations.get(l);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            h.assertTrue(d.standing(Nation.WEST) == Nations.Standing.NEUTRAL, "neutral at first");
            d.set(l, Nation.WEST, Nations.WAR);
            h.assertTrue(d.atWarWithPlayers(Nation.WEST), "-50: war");
            d.set(l, Nation.WEST, Nations.ALLY);
            h.assertTrue(d.standing(Nation.WEST) == Nations.Standing.ALLY, "50: allied");
            d.set(l, Nation.WEST, 0);
            // a gift costs 16 emeralds and warms them
            h.assertTrue(!Diplomacy.act(p, Nation.EAST, Diplomacy.GIFT), "no emeralds, no gift");
            p.getInventory().add(new ItemStack(Items.EMERALD, 64));
            h.assertTrue(Diplomacy.act(p, Nation.EAST, Diplomacy.GIFT), "gift");
            h.assertTrue(d.relation(Nation.EAST) == Diplomacy.GIFT_GAIN && Diplomacy.count(p) == 64 - Diplomacy.GIFT_COST, "warmer, paid");
            // an alliance only once they like you
            h.assertTrue(!Diplomacy.act(p, Nation.EAST, Diplomacy.ALLIANCE), "too early for an alliance");
            Diplomacy.act(p, Nation.EAST, Diplomacy.GIFT);
            Diplomacy.act(p, Nation.EAST, Diplomacy.GIFT);
            h.assertTrue(d.relation(Nation.EAST) >= Diplomacy.ALLIANCE_NEEDS, "liked enough");
            p.getInventory().add(new ItemStack(Items.EMERALD, 64));
            h.assertTrue(Diplomacy.act(p, Nation.EAST, Diplomacy.ALLIANCE) && d.standing(Nation.EAST) == Nations.Standing.ALLY, "allied");
            // war declared; peace refused when hated too much, accepted otherwise
            h.assertTrue(Diplomacy.act(p, Nation.PEOPLES, Diplomacy.DECLARE_WAR) && d.atWarWithPlayers(Nation.PEOPLES), "war declared");
            d.set(l, Nation.PEOPLES, -95);
            h.assertTrue(!Diplomacy.act(p, Nation.PEOPLES, Diplomacy.PEACE) && d.atWarWithPlayers(Nation.PEOPLES), "peace refused");
            d.set(l, Nation.PEOPLES, -60);
            p.getInventory().add(new ItemStack(Items.EMERALD, 64));
            h.assertTrue(Diplomacy.act(p, Nation.PEOPLES, Diplomacy.PEACE) && d.standing(Nation.PEOPLES) == Nations.Standing.NEUTRAL, "peace");
            // the nations among themselves
            d.setWar(l, Nation.WEST, Nation.PEOPLES, true);
            h.assertTrue(d.atWar(Nation.PEOPLES, Nation.WEST) && !d.atWar(Nation.WEST, Nation.EAST), "a war between two of them, both ways");
            h.succeed();
        } finally {
            reset(l);
        }
    }

    /** A soldier fights mercenaries always, other nations in a war, players only in a war; never its own; its nation's guns. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_soldiers")
    public static void whoFightsWhom(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            Nations d = Nations.get(l);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            NationSoldierEntity w = soldier(h, Nation.WEST, 1), w2 = soldier(h, Nation.WEST, 2), e = soldier(h, Nation.EAST, 3);
            MercenaryEntity m = ModEntities.MERCENARY.get().create(l);
            m.moveTo(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
            l.addFreshEntity(m);
            h.assertTrue(w.hostileTo(m), "mercenaries: always");
            h.assertTrue(!w.hostileTo(p) && !NationHostility.enemy(w), "players: not while neutral");
            h.assertTrue(!w.hostileTo(e), "the East: not at peace");
            h.assertTrue(!w.hostileTo(w2) && w.isAlliedTo(w2), "its own: never");
            d.setWar(l, Nation.WEST, Nation.EAST, true);
            h.assertTrue(w.hostileTo(e) && e.hostileTo(w), "at war with each other");
            d.set(l, Nation.WEST, -70);
            h.assertTrue(w.hostileTo(p) && NationHostility.enemy(w), "players: in a war");
            d.set(l, Nation.WEST, 0);
            // the guns are the nation's
            for (int i = 0; i < 12; i++) {
                ItemStack g = NationSoldierEntity.gunFor(Nation.EAST, MercenaryRole.RIFLEMAN, RandomSource.create(i));
                String id = BuiltInRegistries.ITEM.getKey(g.getItem()).getPath();
                h.assertTrue(Nation.EAST.rifles.contains(id), "eastern rifle: " + id);
            }
            // killing one angers its nation, pleases its enemies
            e.die(l.damageSources().playerAttack(p));
            h.assertTrue(d.relation(Nation.EAST) == -20, "outrage: " + d.relation(Nation.EAST));
            h.assertTrue(d.relation(Nation.WEST) == 3, "the West is pleased: " + d.relation(Nation.WEST));
            for (var x : new net.minecraft.world.entity.Entity[]{w, w2, e, m}) x.discard();
            h.succeed();
        } finally {
            reset(l);
        }
    }

    private static NationSoldierEntity soldier(GameTestHelper h, Nation n, int x) {
        ServerLevel l = h.getLevel();
        NationSoldierEntity s = ModEntities.NATION_SOLDIER.get().create(l);
        s.setNation(n);
        s.moveTo(h.absoluteVec(new Vec3(x + 0.5, 2, 1.5)));
        s.finalizeSpawn(l, l.getCurrentDifficultyAt(s.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        s.setNoAi(true);
        l.addFreshEntity(s);
        return s;
    }

    /** Nothing in a nation's base works for the player's own (no situation table, terminals, pumps, gates, sirens...). */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_relations")
    public static void basePaletteIsInert(GameTestHelper h) {
        Set<String> forbidden = Set.of("situation_board", "vehicle_terminal", "drone_terminal", "fob_command", "outpost_radio", "fuel_pump",
                "sliding_gate", "boom_barrier", "barracks", "siren", "generator", "gunsmith_table", "refinery", "ammo_crate", "supply_crate",
                "warning_light", "loudspeaker", "gate_housing", "range_target");
        int pieces = 0;
        for (var stage : NationBases.STAGES)
            for (String name : stage) {
                FobPiece p = FobPiece.get(h.getLevel().getServer(), name);
                h.assertTrue(p != null && p.bad == 0, name + " loads");
                pieces++;
                for (Nation n : Nation.values())
                    for (var st : p.palette) {
                        var id = BuiltInRegistries.BLOCK.getKey(n.remap(st).getBlock());
                        h.assertTrue(!(id.getNamespace().equals(ModernArms.MODID) && forbidden.contains(id.getPath())), n + " keeps " + id + " in " + name);
                    }
            }
        h.assertTrue(pieces >= 20, "pieces: " + pieces);
        // and the colours differ
        var gray = net.minecraft.world.level.block.Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        h.assertTrue(Nation.EAST.remap(gray).getBlock() != Nation.PEOPLES.remap(gray).getBlock(), "East and People's Republic look different");
        h.succeed();
    }

    /** The three sites lie about nationDistance from the spawn, in three directions; the gate faces the spawn. */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "nations_relations")
    public static void sitesAroundTheSpawn(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        BlockPos spawn = l.getSharedSpawnPos();
        int dist = Config.NATION_DISTANCE.get();
        double[] ang = new double[3];
        for (Nation n : Nation.values()) {
            NationBases.Base b = NationBases.chooseSite(l, n, l.getGameTime());
            BlockPos c = b.centre();
            double d = Math.hypot(c.getX() - spawn.getX(), c.getZ() - spawn.getZ());
            h.assertTrue(Math.abs(d - dist) < 700, n + " at " + (int) d);
            h.assertTrue(b.stage == NationBases.START, "starts at stage " + NationBases.START);
            ang[n.ordinal()] = Math.atan2(c.getZ() - spawn.getZ(), c.getX() - spawn.getX());
            // the gate (plan 95, 0) is nearer the spawn than the back (plan 95, 86)
            BlockPos gate = b.world(95, 0, 0), back = b.world(95, 0, 86);
            h.assertTrue(gate.distSqr(spawn) < back.distSqr(spawn), n + ": gate towards the spawn");
        }
        for (int i = 0; i < 3; i++) {
            double a = Math.abs(ang[i] - ang[(i + 1) % 3]);
            a = Math.min(a, Math.PI * 2 - a);
            h.assertTrue(a > Math.toRadians(60), "apart: " + Math.toDegrees(a));
        }
        h.succeed();
    }

    /** A base built: the ground levelled, the headquarters up with the nation's flag, a garrison; found, it is on the map. */
    @GameTest(template = RANGE, timeoutTicks = 600, batch = "nations_base")
    public static void baseIsBuilt(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(0, 1, 0)).offset(3000, 0, 3000);
        boolean was = Config.NATIONS.get();
        try {
            NationBases.Base b = NationBases.buildNow(l, Nation.EAST, at, Rotation.NONE, 1);
            h.assertTrue(b.laid == 2 && b.state == NationBases.State.READY, "two stages laid: " + b.laid + " " + b.state);
            // a banner with the flag somewhere on the base
            int flags = 0;
            for (BlockPos q : BlockPos.betweenClosed(b.world(0, -1, 0), b.world(NationBases.W - 1, 14, NationBases.D - 1))) {
                if (l.getBlockEntity(q) instanceof BannerBlockEntity be && !be.getPatterns().layers().isEmpty()) flags++;
            }
            h.assertTrue(flags >= 1, "flags: " + flags);
            h.assertTrue(b.garrisonTarget() == 6, "garrison for two stages: " + b.garrisonTarget());
            NationSoldierEntity s = NationBases.spawnSoldier(l, b);
            h.assertTrue(s != null && s.nation() == Nation.EAST && b.box().contains(s.position()), "a soldier on the base");
            h.assertTrue(s.getMainHandItem().has(DataComponents.CUSTOM_DATA) || !s.getMainHandItem().isEmpty(), "armed");
            // on the map once found
            Config.NATIONS.set(true);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            h.assertTrue(MapIntel.markersFor(p).stream().noneMatch(m -> m.kind() == MapMarker.Kind.NATION_BASE && m.label().contains("east")
                    && Math.abs(m.x() - b.centre().getX()) < 2), "not yet found");
            b.discovered = true;
            h.assertTrue(MapIntel.markersFor(p).stream().anyMatch(m -> m.kind() == MapMarker.Kind.NATION_BASE && m.label().contains("east")), "on the map");
            s.discard();
            h.succeed();
        } finally {
            Config.NATIONS.set(was);
            NationBases.forget(l, Nation.EAST);
        }
    }

    /** Each power has its five vehicles; the Eastern Bloc and the People's Republic their own designs on the mod's chassis. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_relations")
    public static void eachNationHasItsVehicles(GameTestHelper h) {
        for (Nation n : Nation.values()) {
            Set<de.modernarms.vehicle.VehicleType> seen = new java.util.HashSet<>();
            for (Nation.Kind k : Nation.Kind.values()) {
                var t = n.vehicle(k);
                h.assertTrue(seen.add(t), n + ": " + k + " twice");
                h.assertTrue(ModEntities.VEHICLES.containsKey(t) && de.modernarms.registry.ModItems.VEHICLES.containsKey(t), t + " registered");
                if (n == Nation.WEST && !t.aircraft) h.assertTrue(t.nation == null, "the West drives the mod's own " + t);
                else {
                    h.assertTrue(n.id.equals(t.nation), t + " belongs to " + n);
                    var base = t.base();
                    h.assertTrue(base != t && base.nation == null && base.aircraft == t.aircraft && base.tracked == t.tracked
                            && base.seats.size() == t.seats.size() && base.weapons.equals(t.weapons), t + " is built on " + base);
                    h.assertTrue(!t.paintable, t + " keeps its nation's paint");
                    h.assertTrue(java.util.Arrays.stream(de.modernarms.vehicle.VehicleUpgrade.values()).noneMatch(u -> u.type == t), t + ": no kits");
                }
            }
            h.assertTrue(n.vehicle(Nation.Kind.LIGHT_HELI).aircraft && n.vehicle(Nation.Kind.HEAVY_HELI).aircraft
                    && n.vehicle(Nation.Kind.HEAVY_TANK).tracked && !n.vehicle(Nation.Kind.JEEP).tracked, n + ": the right kinds");
        }
        h.succeed();
    }

    /**
     * A base fields its vehicles as it grows, crewed by its soldiers (the jeep on patrol); a lost one is replaced only
     * after a while. A crewed vehicle of a power takes no stranger aboard; it is the enemy's only in a war; taking an
     * empty one while at peace is theft.
     */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "nations_vehicles")
    public static void basesFieldTheirVehicles(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        BlockPos at = h.absolutePos(new BlockPos(5, 1, 5));
        NationBases.Slot jeepSlot = NationBases.SLOTS.get(0);
        // the base placed so that its jeep lot lies in the test area
        int sx = (jeepSlot.x0() + jeepSlot.x1()) / 2, sz = (jeepSlot.z0() + jeepSlot.z1()) / 2;
        BlockPos centre = at.offset(NationBases.MID_X - sx, 0, NationBases.MID_Z - sz);
        NationBases.Base b = NationBases.place(Nation.EAST, centre, Rotation.NONE, at.getY() - 1);
        b.laid = 2;
        long now = l.getGameTime();
        NationBases.motorPool(l, b, now);
        h.assertTrue(NationBases.vehicles(l, b).isEmpty(), "no vehicles before the motor pool is up");
        b.laid = 3;
        NationBases.motorPool(l, b, now);
        var vs = NationBases.vehicles(l, b);
        h.assertTrue(vs.size() == 1, "the jeep: " + vs.size());
        var jeep = vs.get(0);
        h.assertTrue(jeep.type == de.modernarms.vehicle.VehicleType.EAST_JEEP && jeep.nation() == Nation.EAST, "the Eastern Bloc's own 4x4");
        h.assertTrue(jeep.getPassengers().size() == 2 && jeep.getFirstPassenger() instanceof NationSoldierEntity d && d.nation() == Nation.EAST
                && d.patrolling(), "driver on patrol and gunner aboard");
        h.assertTrue(!jeep.hostile() && jeep.foreign() && jeep.enemyCrewAboard(), "not the enemy's at peace, but not ours either");
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        h.assertFalse(p.startRiding(jeep), "no stranger gets aboard a crewed vehicle");
        Nations.get(l).set(l, Nation.EAST, Nations.WAR);
        h.assertTrue(jeep.hostile(), "the enemy's in a war");
        Nations.get(l).set(l, Nation.EAST, 0);
        // gone: not replaced at once
        jeep.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
        jeep.discard();
        NationBases.motorPool(l, b, now + 20);
        h.assertTrue(NationBases.vehicles(l, b).isEmpty(), "a lost vehicle is not replaced at once");
        NationBases.motorPool(l, b, now + NationBases.REPLACE + 40);
        vs = NationBases.vehicles(l, b);
        h.assertTrue(vs.size() == 1, "replaced after a while: " + vs.size());
        // an empty one taken at peace: theft
        var again = vs.get(0);
        again.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
        int before = Nations.get(l).relation(Nation.EAST);
        again.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(!again.foreign() && Nations.get(l).relation(Nation.EAST) < before, "captured, and the Bloc is angry: " + Nations.get(l).relation(Nation.EAST));
        again.discard();
        // the West paints the mod's jeep for the desert
        var west = ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.JEEP).get().create(l);
        west.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 6.5);
        l.addFreshEntity(west);
        west.setNation(Nation.WEST);
        h.assertTrue(west.camo() == de.modernarms.vehicle.Camo.DESERT && west.nation() == Nation.WEST, "desert paint");
        west.discard();
        reset(l);
        h.succeed();
    }

    /** Only an ally trades; its quartermaster sells its own vehicles and gear, cheaper the better it likes you. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_trade")
    public static void tradeWithAllies(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            h.assertTrue(de.modernarms.nation.NationTrade.price(10, 50) == 10 && de.modernarms.nation.NationTrade.price(10, 100) == 8,
                    "prices: " + de.modernarms.nation.NationTrade.price(10, 50) + " " + de.modernarms.nation.NationTrade.price(10, 100));
            var offers = de.modernarms.nation.NationTrade.offers(Nation.PEOPLES, 60);
            var tank = de.modernarms.registry.ModItems.VEHICLES.get(de.modernarms.vehicle.VehicleType.PEOPLES_TANK).get();
            h.assertTrue(offers.stream().anyMatch(o -> o.getResult().is(tank)), "its own tank for sale");
            h.assertTrue(offers.size() == 11, "five vehicles, three guns, three kinds of gear: " + offers.size());
            var dear = de.modernarms.nation.NationTrade.offers(Nation.PEOPLES, 50).get(2).getBaseCostA().getCount();
            var cheap = de.modernarms.nation.NationTrade.offers(Nation.PEOPLES, 100).get(2).getBaseCostA().getCount();
            h.assertTrue(cheap < dear, "a better friend pays less: " + cheap + " < " + dear);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            h.assertFalse(de.modernarms.nation.NationTrade.open(p, Nation.PEOPLES), "no trade with a neutral");
            Nations.get(l).set(l, Nation.PEOPLES, 70);
            h.assertTrue(de.modernarms.nation.NationTrade.open(p, Nation.PEOPLES), "an ally trades");
            h.assertTrue(p.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu m && m.getOffers().size() == 11, "the list is open");
            p.closeContainer();
            h.succeed();
        } finally {
            reset(l);
        }
    }

    /**
     * A squad: soldiers (and a jeep) sent at a target, without grenades, on a raid that ends; wiped out, it is struck
     * off. A war gives a day's grace before the first squad against the players; the daily front report slows the
     * loser's base.
     */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "nations_raids")
    public static void squadsAndFronts(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            BlockPos target = h.absolutePos(new BlockPos(10, 1, 10));
            BlockPos from = de.modernarms.nation.NationRaids.approach(l, target, new Vec3(-1, 0, 0), 8);
            h.assertTrue(from != null && Math.abs(from.getX() - target.getX()) >= 4, "a place to start from: " + from);
            var r = de.modernarms.nation.NationRaids.launch(l, Nation.WEST, Nation.EAST, target, from, 3, true);
            h.assertTrue(r.men().size() == 5, "three on foot and two in the jeep: " + r.men().size());
            for (var id : r.men()) {
                var e = l.getEntity(id);
                h.assertTrue(e instanceof NationSoldierEntity s && s.nation() == Nation.WEST && s.raiding() && s.grenades() == 0
                        && target.equals(s.home()), "a raider on its way, no grenades");
            }
            var jeep = l.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(from).inflate(10),
                    v -> v.nation() == Nation.WEST).stream().findFirst().orElse(null);
            h.assertTrue(jeep != null && jeep.type == de.modernarms.vehicle.VehicleType.JEEP && jeep.getPassengers().size() == 2, "the jeep, crewed");
            h.assertTrue(de.modernarms.nation.NationRaids.active().contains(r), "tracked");
            // armour along (battles among the powers): crewed, counted with the squad
            var tank = de.modernarms.nation.NationRaids.escort(l, r, Nation.Kind.HEAVY_TANK);
            h.assertTrue(tank != null && tank.type == de.modernarms.vehicle.VehicleType.TANK && tank.nation() == Nation.WEST
                    && tank.getPassengers().size() == 2 && r.men().size() == 7 && r.alive().size() == 7, "a tank with the squad");
            h.assertTrue(tank.getFirstPassenger() instanceof NationSoldierEntity drv && drv.patrolling(), "circling the target");
            for (var id : r.men()) {
                var e = l.getEntity(id);
                if (e != null) e.kill();
            }
            jeep.discard();
            tank.discard();
            h.assertTrue(r.alive().isEmpty(), "all fallen: " + r.alive().size());
            de.modernarms.nation.NationRaids.track(l, l.getGameTime());
            h.assertFalse(de.modernarms.nation.NationRaids.active().contains(r), "wiped out: struck off");
            // war with the players: a day's grace first
            Nations d = Nations.get(l);
            d.set(l, Nation.EAST, Nations.WAR - 10);
            long now = l.getGameTime();
            de.modernarms.nation.NationRaids.tick(l, d, now);
            h.assertTrue(d.nextAttack(Nation.EAST) >= now + Nations.DAY, "first squad after a day: " + (d.nextAttack(Nation.EAST) - now));
            d.set(l, Nation.EAST, 0);
            de.modernarms.nation.NationRaids.tick(l, d, now + 20);
            h.assertTrue(d.nextAttack(Nation.EAST) == 0, "peace: no squads due");
            // the front report: the loser builds more slowly
            var bw = NationBases.place(Nation.WEST, target.offset(5000, 0, 0), Rotation.NONE, target.getY());
            var bp = NationBases.place(Nation.PEOPLES, target.offset(-5000, 0, 0), Rotation.NONE, target.getY());
            bw.stage = bp.stage = 3;
            bw.nextStage = bp.nextStage = now + 1000;
            NationBases.adopt(l, bw);
            NationBases.adopt(l, bp);
            d.setWar(null, Nation.WEST, Nation.PEOPLES, true);
            de.modernarms.nation.NationRaids.frontReport(l, d);
            h.assertTrue(bw.nextStage + bp.nextStage == 2 * (now + 1000) + Nations.DAY / 2, "one side lost half a day");
            h.succeed();
        } finally {
            NationBases.forget(l, Nation.WEST);
            NationBases.forget(l, Nation.PEOPLES);
            reset(l);
        }
    }

    /**
     * The base as end boss: at war, a player at its command post with no defender near takes it in half a minute
     * (a defender stops it); then the garrison surrenders, its vehicles are left as booty, the tribute stands by the
     * post, the nation is at peace and the base is empty for a while before the nation moves back in.
     */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "nations_siege")
    public static void takingTheCommandPost(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            BlockPos at = h.absolutePos(new BlockPos(5, 1, 5));
            BlockPos centre = at.offset(NationBases.MID_X - de.modernarms.nation.NationSiege.POST_X, 0, NationBases.MID_Z - de.modernarms.nation.NationSiege.POST_Z);
            NationBases.Base b = NationBases.place(Nation.EAST, centre, Rotation.NONE, at.getY() - 1);
            b.laid = 3;
            NationBases.adopt(l, b);
            h.assertTrue(de.modernarms.nation.NationSiege.post(b).equals(at), "the post where we stand");
            Nations d = Nations.get(l);
            d.set(l, Nation.EAST, Nations.WAR - 10);
            var jeep = ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.EAST_JEEP).get().create(l);
            jeep.moveTo(at.getX() + 4.5, at.getY(), at.getZ() + 4.5);
            l.addFreshEntity(jeep);
            jeep.setNation(Nation.EAST);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            long now = l.getGameTime();
            // a defender at the post: nothing moves
            NationSoldierEntity guard = ModEntities.NATION_SOLDIER.get().create(l);
            guard.setNation(Nation.EAST);
            guard.setNoAi(true);
            guard.moveTo(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
            l.addFreshEntity(guard);
            for (int i = 0; i < 5; i++) de.modernarms.nation.NationSiege.tick(l, b, now + i * 20);
            h.assertTrue(b.capture == 0, "contested: " + b.capture);
            guard.discard();
            for (int i = 0; i < 10; i++) de.modernarms.nation.NationSiege.tick(l, b, now + i * 20);
            h.assertTrue(b.capture > 0.2f && b.capture < 1f, "being taken: " + b.capture);
            // he leaves: it fills again
            p.moveTo(at.getX() + 20.5, at.getY(), at.getZ() + 0.5);
            float was = b.capture;
            de.modernarms.nation.NationSiege.tick(l, b, now + 220);
            h.assertTrue(b.capture < was, "left alone it fills again");
            p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            for (int i = 0; i < 40 && !de.modernarms.nation.NationSiege.defeated(b, now + 240 + i * 20); i++)
                de.modernarms.nation.NationSiege.tick(l, b, now + 240 + i * 20);
            h.assertTrue(de.modernarms.nation.NationSiege.defeated(b, now + 1100), "fallen");
            h.assertTrue(d.standing(Nation.EAST) != Nations.Standing.WAR, "peace: " + d.relation(Nation.EAST));
            h.assertTrue(!jeep.foreign(), "its jeep left standing, nobody's");
            boolean tribute = false;
            for (BlockPos q : BlockPos.betweenClosed(at.offset(-4, -1, -4), at.offset(4, 2, 4)))
                if (l.getBlockEntity(q) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity c
                        && c.countItem(net.minecraft.world.item.Items.EMERALD_BLOCK) > 0) tribute = true;
            h.assertTrue(tribute, "the tribute by the post");
            // the nation moves back in after a while
            de.modernarms.nation.NationSiege.tick(l, b, b.defeatedUntil + 1);
            h.assertTrue(b.defeatedUntil == 0, "back again");
            jeep.discard();
            h.succeed();
        } finally {
            NationBases.forget(l, Nation.EAST);
            reset(l);
        }
    }

    /** An ally sends help against a raid: its men and the raiders fight each other though their powers are not at war. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_relief")
    public static void alliesSendHelp(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            Nations d = Nations.get(l);
            d.set(l, Nation.EAST, Nations.WAR - 10);
            d.set(l, Nation.WEST, 70);
            h.assertFalse(d.atWar(Nation.WEST, Nation.EAST), "the two powers are not at war");
            BlockPos target = h.absolutePos(new BlockPos(10, 1, 10));
            BlockPos from = de.modernarms.nation.NationRaids.approach(l, target, new Vec3(-1, 0, 0), 7);
            var raid = de.modernarms.nation.NationRaids.launch(l, Nation.EAST, null, target, from, 2, false);
            var help = de.modernarms.nation.NationRaids.relieve(l, Nation.WEST, raid);
            h.assertTrue(help != null && help.relief() && help.men().size() == 3, "help comes");
            var raider = (NationSoldierEntity) l.getEntity(raid.men().get(0));
            var friend = (NationSoldierEntity) l.getEntity(help.men().get(0));
            h.assertTrue(friend.nation() == Nation.WEST && friend.hostileTo(raider) && raider.hostileTo(friend), "they fight each other");
            h.assertFalse(friend.hostileTo(h.makeMockServerPlayerInLevel()), "but not the player");
            for (var r : List.of(raid, help))
                for (var id : r.men()) {
                    var e = l.getEntity(id);
                    if (e != null) e.discard();
                }
            de.modernarms.nation.NationRaids.active().removeAll(List.of(raid, help));
            h.succeed();
        } finally {
            reset(l);
        }
    }

    /**
     * A power's posts are weaker than the players': half the machine guns, one anti-aircraft and one anti-tank post,
     * no close-in defence, shorter reach. In a war they fire on a player; at peace they leave him be.
     */
    @GameTest(template = RANGE, timeoutTicks = 200, batch = "nations_posts")
    public static void nationPostsAreWeaker(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        java.util.Map<String, Integer> all = new java.util.HashMap<>(), kept = new java.util.HashMap<>();
        java.util.Set<String> pieces = new java.util.HashSet<>();
        NationBases.STAGES.forEach(pieces::addAll);
        for (var df : de.modernarms.fob.FobPlan.get(l.getServer()).defenses) {
            int k = all.merge(df.type(), 1, Integer::sum) - 1;
            if (pieces.contains(df.stage()) && NationBases.postKept(df.type(), k)) kept.merge(df.type(), 1, Integer::sum);
        }
        h.assertTrue(kept.getOrDefault("defense_cram", 0) == 0 && kept.getOrDefault("defense_sam", 0) == 1
                && kept.getOrDefault("defense_at", 0) == 1 && kept.getOrDefault("defense_mg", 0) == 4, "fewer posts: " + kept);
        h.assertTrue(de.modernarms.fob.FobDefense.NATION_RANGE < 1, "shorter reach");
        var post = ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.DEFENSE_MG).get().create(l);
        BlockPos at = h.absolutePos(new BlockPos(3, 2, 3));
        post.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        post.initNew();
        l.addFreshEntity(post);
        post.setNation(Nation.EAST);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 6.5);
        h.assertFalse(de.modernarms.nation.NationHostility.foe(l, Nation.EAST, p), "at peace: not a foe");
        Nations.get(l).set(l, Nation.EAST, Nations.WAR - 10);
        h.assertTrue(de.modernarms.nation.NationHostility.foe(l, Nation.EAST, p), "at war: a foe");
        var jeep = ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.JEEP).get().create(l);
        jeep.moveTo(at.getX() + 6.5, at.getY(), at.getZ() + 6.5);
        l.addFreshEntity(jeep);
        h.assertFalse(de.modernarms.nation.NationHostility.foe(l, Nation.EAST, jeep), "an empty jeep of ours is left alone");
        jeep.discard();
        h.succeedWhen(() -> {
            h.assertTrue(post.sentryTarget == p, "the post fires on the player: target " + post.sentryTarget + " foe "
                    + de.modernarms.nation.NationHostility.foe(l, Nation.EAST, p) + " nation " + post.nation() + " at " + p.position() + " post " + post.position()
                    + " clip " + l.clip(new de.modernarms.world.SeeThroughClip(post.muzzlePos(post.currentWeapon()), p.getBoundingBox().getCenter(), post)).getType());
            post.discard();
            reset(l);
        });
    }

    /** Marking a point in a power's base (binoculars, drone) notes its strength for the map; elsewhere nothing. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "nations_recon")
    public static void scoutingABase(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        try {
            BlockPos centre = h.absolutePos(new BlockPos(5, 1, 5)).offset(4000, 0, 0);
            NationBases.Base b = NationBases.place(Nation.PEOPLES, centre, Rotation.NONE, centre.getY() - 1);
            b.laid = 6;
            NationBases.adopt(l, b);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            h.assertFalse(de.modernarms.nation.NationRecon.observed(l, p, Vec3.atCenterOf(centre).add(400, 0, 0)), "outside: nothing");
            h.assertTrue(b.scoutedAt < 0 && de.modernarms.nation.NationRecon.note(l, b).isEmpty(), "not scouted yet");
            h.assertTrue(de.modernarms.nation.NationRecon.observed(l, p, Vec3.atCenterOf(centre)), "seen");
            int[] i = b.intel;
            h.assertTrue(i[0] == 6 && i[1] == b.garrisonTarget() && i[2] == 4 && i[3] == 2 && i[4] == 1 && i[5] == 3,
                    "stage 6: men, four vehicles (two tanks, a helicopter), three guns: " + java.util.Arrays.toString(i));
            h.assertTrue(b.discovered && de.modernarms.nation.NationRecon.note(l, b).startsWith("6;"), "noted: " + de.modernarms.nation.NationRecon.note(l, b));
            h.succeed();
        } finally {
            NationBases.forget(l, Nation.PEOPLES);
            reset(l);
        }
    }

    /**
     * An ally asks for one of today's missions (a camp, a convoy, a village) at the radio desk: it pays half as much
     * again, and done it raises the relation.
     */
    @GameTest(template = RANGE, timeoutTicks = 40, batch = "nations_missions")
    public static void missionsForAnAlly(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        reset(l);
        BlockPos home = h.absolutePos(new BlockPos(0, 1, 0));
        Object[] old = de.modernarms.fob.FobManager.pretendBase(l, home, home.getY());
        var d = de.modernarms.fob.Missions.data(l);
        try {
            d.active = null;
            Nations.get(l).set(l, Nation.EAST, 70);
            // a day's offers with a camp among them (it can always be placed)
            for (int i = 0; i < 30 && d.offers.stream().noneMatch(m -> m.type == de.modernarms.fob.Missions.Type.CAMP); i++)
                de.modernarms.fob.Missions.refresh(l, true);
            d.active = null;
            int i = de.modernarms.fob.Missions.patronOffer(l, Nation.EAST);
            h.assertTrue(i >= 0, "the ally has a mission: " + d.offers.stream().map(m -> m.type + "/" + m.patron).toList());
            var m = de.modernarms.fob.Missions.offer(l, i);
            h.assertTrue("east".equals(m.patron) && de.modernarms.fob.Missions.PATRON_TYPES.contains(m.type), "for the ally: " + m.type);
            h.assertTrue(de.modernarms.fob.Missions.patronOffer(l, Nation.EAST) == i, "the same one when asked again");
            h.assertTrue(de.modernarms.fob.Missions.patronOffer(l, Nation.WEST) != i, "not the same one for another power");
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            h.assertTrue(de.modernarms.fob.Missions.accept(p, i), "taken on");
            h.assertTrue(de.modernarms.fob.Missions.activeFor(l, Nation.EAST) == m, "under way for the ally");
            int before = Nations.get(l).relation(Nation.EAST);
            de.modernarms.fob.Missions.end(l, d, true, null);
            h.assertTrue(Nations.get(l).relation(Nation.EAST) == before + de.modernarms.fob.Missions.PATRON_THANKS, "thanked: " + Nations.get(l).relation(Nation.EAST));
            h.assertTrue(p.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) >= m.emeralds, "paid");
            h.succeed();
        } finally {
            d.active = null;
            d.offers.clear();
            de.modernarms.fob.FobManager.restoreBase(l, old);
            reset(l);
        }
    }
}
