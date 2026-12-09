package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.compat.RecipeViews;
import de.modernarms.entity.BulletEntity;
import de.modernarms.gun.AcousticSpace;
import de.modernarms.gun.Caliber;
import de.modernarms.record.Achievements;
import de.modernarms.record.ServiceRecord;
import de.modernarms.registry.ModItems;
import de.modernarms.reload.Reloading;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The acoustics (echo, room, wall), supersonic cracks, the new advancements and what the recipe viewers show. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class AcousticGameTests {
    private static final String RANGE = "range";

    private static void box(ServerLevel l, BlockPos a, BlockPos b, net.minecraft.world.level.block.state.BlockState st) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) l.setBlock(p, st, 2);
    }

    /** A cliff 30 blocks off throws an echo back from where it stands; open land round about throws none. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "acoustics")
    public static void echoOffACliff(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        BlockPos src = h.absolutePos(new BlockPos(2, 6, 2));
        // well above the test floor, so only the cliff is in the way
        Vec3 at = Vec3.atCenterOf(src.above(40));
        long t = l.getGameTime() + 100000;
        h.assertTrue(AcousticSpace.geometry(l, at, t).walls().isEmpty(), "open air: no echo");
        BlockPos c0 = BlockPos.containing(at).offset(30, -4, -12), c1 = BlockPos.containing(at).offset(31, 10, 12);
        box(l, c0, c1, Blocks.STONE.defaultBlockState());
        try {
            var g = AcousticSpace.geometry(l, at.add(0, 0.01, 0.6), t + 1000);
            h.assertTrue(!g.enclosed(), "outside");
            var east = g.walls().stream().filter(w -> w.at().x > at.x + 25 && w.dist() > 27 && w.dist() < 36).toList();
            h.assertTrue(!east.isEmpty(), "echo off the cliff: " + g.walls());
            h.assertTrue(east.get(0).size() > 0.8f, "a high cliff throws a lot back");
            h.assertTrue(AcousticSpace.pick(g.walls()).size() <= AcousticSpace.ECHOES, "a few at most");
        } finally {
            box(l, c0, c1, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    /** Inside a closed room the shot booms (enclosed, a small room); a wall between sound and ear muffles it. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "acoustics")
    public static void roomAndWall(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(0, 30, 0));
        box(l, o, o.offset(6, 5, 6), Blocks.STONE.defaultBlockState());
        box(l, o.offset(1, 1, 1), o.offset(5, 4, 5), Blocks.AIR.defaultBlockState());
        Vec3 in = Vec3.atBottomCenterOf(o.offset(3, 1, 3));
        Vec3 out = Vec3.atCenterOf(o.offset(12, 2, 3));
        try {
            var g = AcousticSpace.geometry(l, in, l.getGameTime() + 200000);
            h.assertTrue(g.enclosed(), "enclosed");
            h.assertTrue(g.room() < 7, "a small room: " + g.room());
            h.assertTrue(AcousticSpace.occluded(l, out, in), "a wall between");
            h.assertTrue(!AcousticSpace.occluded(l, in.add(1, 0.5, 0), in), "no wall between");
        } finally {
            box(l, o, o.offset(6, 5, 6), Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    /** Rifle rounds are faster than sound and crack past; slow ones only whiz. */
    @GameTest(template = RANGE, timeoutTicks = 10, batch = "acoustics")
    public static void supersonicCrack(GameTestHelper h) {
        float m4 = ModItems.GUNS.get("m4a1").get().stats().muzzleVelocity();
        h.assertTrue(BulletEntity.supersonic(m4 * BulletEntity.VELOCITY_SCALE), "M4A1 round cracks");
        h.assertTrue(!BulletEntity.supersonic(300 * BulletEntity.VELOCITY_SCALE), "300 m/s whizzes");
        h.succeed();
    }

    /** Every advancement the code hands out exists, and a stat reaching its mark earns its advancement. */
    @GameTest(template = RANGE, timeoutTicks = 20, batch = "acoustics")
    public static void advancementsFollowTheRecord(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        var adv = h.getLevel().getServer().getAdvancements();
        for (String id : new String[]{"fob_founded", "recruit", "outpost_built", "cruise_launch", "intel_read", "ruin_found", "all_ruins",
                "dealer_trade", "dealer_vehicle", "frogman"})
            h.assertTrue(adv.get(ModernArms.id(id)) != null, id + " exists");
        for (Achievements.Mark m : Achievements.MARKS) h.assertTrue(adv.get(ModernArms.id(m.advancement())) != null, m.advancement() + " exists");
        h.assertTrue(!Achievements.has(p, "vault_opened"), "not yet");
        ServiceRecord.add(p, ServiceRecord.RUINS, 1);
        h.assertTrue(Achievements.has(p, "vault_opened"), "vault opened: earned");
        ServiceRecord.add(p, ServiceRecord.EVENTS, 2);
        h.assertTrue(!Achievements.has(p, "events"), "two events: not yet");
        ServiceRecord.add(p, ServiceRecord.EVENTS, 1);
        h.assertTrue(Achievements.has(p, "events"), "three: earned");
        Achievements.award(p, "recruit");
        h.assertTrue(Achievements.has(p, "recruit"), "awarded directly");
        h.succeed();
    }

    /** What JEI and EMI get: attachments per gun, a press batch per caliber, the refinery, notes. */
    @GameTest(template = RANGE, timeoutTicks = 10, batch = "acoustics")
    public static void recipeViewerData(GameTestHelper h) {
        var fits = RecipeViews.fittings();
        h.assertTrue(fits.size() >= 20, "a page per gun: " + fits.size());
        var m4 = fits.stream().filter(f -> f.gun().is(ModItems.GUNS.get("m4a1").get())).findFirst().orElseThrow();
        h.assertTrue(m4.all().stream().anyMatch(s -> s.is(ModItems.ATTACHMENTS.get(AttachmentType.SUPPRESSOR).get())), "M4 takes a suppressor");
        for (var f : fits)
            for (ItemStack s : f.all())
                h.assertTrue(s.getItem() instanceof de.modernarms.item.AttachmentItem, "only attachments");
        int cals = 0;
        for (Caliber c : Caliber.values()) if (Reloading.batch(c) != null && Reloading.casing(c) != null) cals++;
        h.assertTrue(RecipeViews.presses().size() == cals && cals > 5, "a batch per caliber");
        h.assertTrue(RecipeViews.refining().size() == 2, "biomass and dense biomass");
        h.assertTrue(RecipeViews.notes().stream().allMatch(n -> !n.items().isEmpty()), "notes");
        h.succeed();
    }
}
