package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.base.FlagBlock;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.network.MapPayloads;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The military map's intel: what a player is shown, and the target point they set. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class MapGameTests {
    private static final String RANGE = "range";

    private static long count(List<MapMarker> ms, MapMarker.Kind k) {
        return ms.stream().filter(m -> m.kind() == k).count();
    }

    @GameTest(template = RANGE, timeoutTicks = 200, skyAccess = true, batch = "map_intel")
    public static void mapShowsTroopsFlagsMarkedEnemiesAndTheTarget(GameTestHelper h) {
        var sl = h.getLevel();
        h.setBlock(new BlockPos(2, 2, 10), ModBlocks.FLAG.get().defaultBlockState());
        BlockPos flag = h.absolutePos(new BlockPos(2, 2, 10));
        FlagBlock.raisePole(sl, flag, sl.getBlockState(flag));
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 2.5));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        p.getInventory().setItem(5, new ItemStack(ModItems.MILITARY_MAP.get()));
        h.assertTrue(MapPayloads.carriesMap(p), "the map case is carried");

        SoldierEntity s = ModEntities.SOLDIER.get().create(sl);
        Vec3 sa = h.absoluteVec(new Vec3(6.5, 2, 4.5));
        s.moveTo(sa.x, sa.y, sa.z, 0f, 0f);
        s.setOwner(p);
        s.setNoAi(true);
        sl.addFreshEntity(s);

        MercenaryEntity hidden = merc(h, new Vec3(3.5, 2, 9.5));
        MercenaryEntity marked = merc(h, new Vec3(5.5, 2, 9.5));
        marked.addEffect(new MobEffectInstance(MobEffects.GLOWING, 600, 0, false, false, false));

        h.runAfterDelay(110, () -> {
            List<MapMarker> ms = MapIntel.markersFor(p);
            h.assertTrue(count(ms, MapMarker.Kind.SOLDIER) == 1, "own soldier on the map: " + ms);
            h.assertTrue(count(ms, MapMarker.Kind.FLAG_NEUTRAL) >= 1, "the flag point reported in: " + ms);
            h.assertTrue(ms.stream().anyMatch(m -> m.kind() == MapMarker.Kind.ENEMY && m.x() == marked.getBlockX() && m.z() == marked.getBlockZ())
                    && ms.stream().noneMatch(m -> m.kind() == MapMarker.Kind.ENEMY && m.x() == hidden.getBlockX() && m.z() == hidden.getBlockZ()),
                    "only the marked mercenary shows: " + ms);
            h.assertTrue(count(ms, MapMarker.Kind.TARGET) == 0, "no target yet");

            BlockPos t = h.absolutePos(new BlockPos(7, 0, 7));
            MapPayloads.Request.handle(p, new MapPayloads.Request(1, t.getX(), t.getZ()));
            BlockPos got = MapIntel.target(p);
            h.assertTrue(got != null && got.getX() == t.getX() && got.getZ() == t.getZ() && got.getY() >= h.absolutePos(BlockPos.ZERO).getY(),
                    "target set with the ground height: " + got);
            h.assertTrue(count(MapIntel.markersFor(p), MapMarker.Kind.TARGET) == 1, "the target is on the map");
            MapPayloads.Request.handle(p, new MapPayloads.Request(2, 0, 0));
            h.assertTrue(MapIntel.target(p) == null, "target cleared");

            // without the map nothing is set
            p.getInventory().setItem(5, ItemStack.EMPTY);
            MapPayloads.Request.handle(p, new MapPayloads.Request(1, t.getX(), t.getZ()));
            h.assertTrue(MapIntel.target(p) == null, "no map, no target");

            // the flag broken: forgotten
            sl.destroyBlock(flag, false);
            h.assertTrue(count(MapIntel.markersFor(p), MapMarker.Kind.FLAG_NEUTRAL) == 0
                    || MapIntel.markersFor(p).stream().noneMatch(m -> m.x() == flag.getX() && m.z() == flag.getZ()), "broken flag gone");
            s.discard();
            hidden.discard();
            marked.discard();
            p.discard();
            h.succeed();
        });
    }

    private static MercenaryEntity merc(GameTestHelper h, Vec3 rel) {
        MercenaryEntity m = ModEntities.MERCENARY.get().create(h.getLevel());
        Vec3 a = h.absoluteVec(rel);
        m.moveTo(a.x, a.y, a.z, 0f, 0f);
        m.setRole(MercenaryRole.RIFLEMAN);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.STRUCTURE, null);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    /** The field manual: crafted from a book, handed out once per player, every chapter written in both languages. */
    @GameTest(template = "range")
    public static void fieldManualIsHandedOutOnceAndComplete(GameTestHelper h) {
        var level = h.getLevel();
        var r = level.getRecipeManager().byKey(ModernArms.id("field_manual"));
        h.assertTrue(r.isPresent() && r.get().value().getResultItem(level.registryAccess()).is(ModItems.FIELD_MANUAL.get()), "recipe");
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        // a mock player joins like a real one, so it may already have had its copy at login
        p.getInventory().clearContent();
        p.getPersistentData().remove(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        h.assertTrue(de.modernarms.item.FieldManualItem.giveOnce(p), "first time: handed out");
        h.assertTrue(p.getInventory().countItem(ModItems.FIELD_MANUAL.get()) == 1, "in the inventory");
        h.assertTrue(!de.modernarms.item.FieldManualItem.giveOnce(p), "only once");
        h.assertTrue(p.getInventory().countItem(ModItems.FIELD_MANUAL.get()) == 1, "still one");
        for (String lang : new String[]{"de_de", "en_us"}) {
            try (var in = ModernArms.class.getResourceAsStream("/assets/modernarms/lang/" + lang + ".json")) {
                var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (String c : de.modernarms.item.FieldManualItem.CHAPTERS) {
                    h.assertTrue(json.has("manual.modernarms.ch." + c), lang + ": title of " + c);
                    h.assertTrue(json.has("manual.modernarms.ch." + c + ".text")
                            && json.get("manual.modernarms.ch." + c + ".text").getAsString().length() > 100, lang + ": text of " + c);
                }
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        }
        h.succeed();
    }
}
