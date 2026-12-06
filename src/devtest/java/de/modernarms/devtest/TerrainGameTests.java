package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.world.TerrainDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Terrain damage by kind of round. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class TerrainGameTests {
    private static final String RANGE = "range";

    private static void fill(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) h.setBlock(new BlockPos(x, y, z), b);
    }

    private static int count(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        int n = 0;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) if (h.getBlockState(new BlockPos(x, y, z)).is(b)) n++;
        return n;
    }

    @GameTest(template = RANGE)
    public static void shellCratersSoftGroundMoreThanRock(GameTestHelper h) {
        fill(h, 0, 1, 1, 8, 4, 5, Blocks.DIRT);
        fill(h, 0, 1, 7, 8, 4, 11, Blocks.STONE);
        h.setBlock(new BlockPos(3, 4, 3), Blocks.OBSIDIAN);
        h.setBlock(new BlockPos(5, 4, 3), Blocks.CHEST);
        int dirt = count(h, 0, 1, 1, 8, 4, 5, Blocks.DIRT);
        int stone = count(h, 0, 1, 7, 8, 4, 11, Blocks.STONE);
        // an 81 mm bomb on each
        TerrainDamage.crater(h.getLevel(), h.absoluteVec(new Vec3(4.5, 5.0, 3.5)), 2.8, 6.5, null, TerrainDamage.Mode.FULL);
        TerrainDamage.crater(h.getLevel(), h.absoluteVec(new Vec3(4.5, 5.0, 9.5)), 2.8, 6.5, null, TerrainDamage.Mode.FULL);
        int dirtGone = dirt - count(h, 0, 1, 1, 8, 4, 5, Blocks.DIRT);
        int stoneGone = stone - count(h, 0, 1, 7, 8, 4, 11, Blocks.STONE);
        h.assertTrue(dirtGone >= 10, "crater in dirt: " + dirtGone + " blocks");
        h.assertTrue(stoneGone <= 3, "rock barely chipped: " + stoneGone + " blocks");
        h.assertTrue(h.getBlockState(new BlockPos(4, 4, 4)).isAir() || h.getBlockState(new BlockPos(4, 4, 3)).isAir(), "hole under the burst");
        h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(3, 4, 3));
        h.assertBlockPresent(Blocks.CHEST, new BlockPos(5, 4, 3));
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void lightModeOnlyBreaksGlassAndPlants(GameTestHelper h) {
        fill(h, 2, 1, 4, 6, 1, 6, Blocks.DIRT);
        h.setBlock(new BlockPos(3, 2, 5), Blocks.GLASS);
        h.setBlock(new BlockPos(5, 2, 5), Blocks.OAK_LEAVES);
        TerrainDamage.crater(h.getLevel(), h.absoluteVec(new Vec3(4.5, 2.2, 5.5)), 2.2, 6, null, TerrainDamage.Mode.LIGHT);
        h.assertTrue(count(h, 2, 1, 4, 6, 1, 6, Blocks.DIRT) == 15, "ground untouched");
        h.assertBlockNotPresent(Blocks.GLASS, new BlockPos(3, 2, 5));
        h.assertBlockNotPresent(Blocks.OAK_LEAVES, new BlockPos(5, 2, 5));
        TerrainDamage.crater(h.getLevel(), h.absoluteVec(new Vec3(4.5, 2.2, 5.5)), 2.2, 6, null, TerrainDamage.Mode.OFF);
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void shapedChargePunchesANarrowHole(GameTestHelper h) {
        fill(h, 2, 1, 6, 6, 4, 7, Blocks.STONE_BRICKS);
        h.setBlock(new BlockPos(4, 2, 8), Blocks.OBSIDIAN);
        int n = TerrainDamage.punch(h.getLevel(), h.absoluteVec(new Vec3(4.5, 2.5, 5.7)), new Vec3(0, 0, 1), 3.0, 9, null, null);
        h.assertTrue(n == 2, "two bricks deep, got " + n);
        h.assertBlockNotPresent(Blocks.STONE_BRICKS, new BlockPos(4, 2, 6));
        h.assertBlockNotPresent(Blocks.STONE_BRICKS, new BlockPos(4, 2, 7));
        h.assertBlockPresent(Blocks.STONE_BRICKS, new BlockPos(3, 2, 6));
        h.assertBlockPresent(Blocks.STONE_BRICKS, new BlockPos(5, 2, 6));
        h.assertBlockPresent(Blocks.STONE_BRICKS, new BlockPos(4, 3, 6));
        h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(4, 2, 8));
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void sabotGoesThroughPlanksButNotStone(GameTestHelper h) {
        for (int x = 0; x < 9; x++)
            for (int y = 1; y < 6; y++) h.setBlock(new BlockPos(x, y, 12), Blocks.OBSIDIAN);
        h.setBlock(new BlockPos(4, 2, 4), Blocks.OAK_PLANKS);
        h.setBlock(new BlockPos(4, 2, 5), Blocks.OAK_PLANKS);
        h.setBlock(new BlockPos(4, 2, 9), Blocks.STONE);
        Vec3 from = h.absoluteVec(new Vec3(4.5, 2.5, 1.5));
        var shell = new ShellEntity(h.getLevel(), null, ShellEntity.Kind.AP_120, from, new Vec3(0, 0, 6));
        h.getLevel().addFreshEntity(shell);
        h.succeedWhen(() -> {
            h.assertTrue(shell.isRemoved(), "shell still flying");
            h.assertBlockNotPresent(Blocks.OAK_PLANKS, new BlockPos(4, 2, 4));
            h.assertBlockNotPresent(Blocks.OAK_PLANKS, new BlockPos(4, 2, 5));
            h.assertBlockPresent(Blocks.STONE, new BlockPos(4, 2, 9));
        });
    }

    @GameTest(template = RANGE)
    public static void bulletproofBlocksShrugItOff(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 5), Blocks.OBSIDIAN);
        h.setBlock(new BlockPos(4, 3, 5), Blocks.CRYING_OBSIDIAN);
        TerrainDamage.crater(h.getLevel(), h.absoluteVec(new Vec3(4.5, 2.5, 4.4)), 3.6, 2000, null, TerrainDamage.Mode.FULL);
        h.assertBlockPresent(Blocks.OBSIDIAN, new BlockPos(4, 2, 5));
        h.assertBlockPresent(Blocks.CRYING_OBSIDIAN, new BlockPos(4, 3, 5));
        h.succeed();
    }
}
