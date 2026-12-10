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
}
