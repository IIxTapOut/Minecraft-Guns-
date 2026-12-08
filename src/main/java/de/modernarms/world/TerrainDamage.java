package de.modernarms.world;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What rounds do to the terrain, by kind of round:
 * <ul>
 *     <li>small arms: glass and, now and then, leaves</li>
 *     <li>25/30 mm and 40 mm high explosive: a small dent in soft blocks (dirt, sand, wool)</li>
 *     <li>shaped charges (RPG, LAW, ATGM): a narrow hole punched deep into the wall, even through stone</li>
 *     <li>120 mm armour piercing: goes straight through a few soft blocks</li>
 *     <li>120 mm HE, mortar, artillery: craters, larger in soft ground than in rock</li>
 * </ul>
 * A block gives way if its blast resistance is below the round's power at that distance; a strong block between the
 * burst and a block shields it. Blocks in {@link #BULLETPROOF}, unbreakable blocks, liquids and blocks with contents
 * (chests, furnaces, ...) are never touched.
 */
public final class TerrainDamage {
    public enum Mode implements net.neoforged.neoforge.common.TranslatableEnum {
        OFF, LIGHT, FULL;

        @Override
        public net.minecraft.network.chat.Component getTranslatedName() {
            return net.minecraft.network.chat.Component.translatable("modernarms.configuration.terrainDamage." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** Blocks that shrug off everything: {@code modernarms:bulletproof}. */
    public static final TagKey<Block> BULLETPROOF = TagKey.create(Registries.BLOCK, ModernArms.id("bulletproof"));
    /** At most this many broken blocks get the full break effect (sound and particles) per burst. */
    private static final int LOUD_BREAKS = 10;

    private TerrainDamage() {}

    /** The configured mode; rounds fired by mobs stay light while mob griefing is off. */
    public static Mode mode(Level level, @Nullable Entity owner) {
        Mode m = Config.TERRAIN_DAMAGE.get();
        if (m == Mode.FULL && !(owner instanceof Player) && level instanceof ServerLevel sl
                && !sl.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return Mode.LIGHT;
        return m;
    }

    public static boolean untouchable(BlockGetter level, BlockPos pos, BlockState s) {
        return s.isAir() || s.getDestroySpeed(level, pos) < 0 || s.is(BULLETPROOF) || s.hasBlockEntity()
                || s.getBlock() instanceof LiquidBlock;
    }

    /** Glass, leaves, plants, snow: broken by any blast (also in {@link Mode#LIGHT}). */
    public static boolean fragile(BlockState s) {
        return (s.is(Tags.Blocks.GLASS_BLOCKS) && !s.is(Blocks.TINTED_GLASS)) || s.is(Tags.Blocks.GLASS_PANES)
                || s.is(BlockTags.LEAVES) || s.is(BlockTags.REPLACEABLE) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.CROPS)
                || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.ICE) || s.is(BlockTags.FLOWER_POTS) || s.is(BlockTags.CANDLES)
                || s.is(Blocks.GLOWSTONE) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SEA_PICKLE) || s.is(Blocks.LANTERN);
    }

    public static float resistance(BlockState s) {
        return s.getBlock().getExplosionResistance();
    }

    /** Whether a round with this much power breaks the block (and the mode allows it). */
    private static boolean gives(Mode m, BlockState s, double power) {
        return fragile(s) || (m == Mode.FULL && resistance(s) < power);
    }

    private static void remove(ServerLevel l, BlockPos pos, BlockState s, @Nullable Entity source, boolean drop, boolean loud) {
        de.modernarms.fob.FobRepair.lost(l, pos, s);
        if (loud) l.levelEvent(2001, pos, Block.getId(s));
        if (drop) Block.dropResources(s, l, pos, null, source, ItemStack.EMPTY);
        l.setBlock(pos, s.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
    }

    /**
     * A blast: everything around {@code c} within {@code radius} (a little ragged) whose resistance is below
     * {@code power}, falling off to 40 % at the edge. Returns how many blocks went.
     */
    public static int crater(ServerLevel l, Vec3 c, double radius, double power, @Nullable Entity source, @Nullable Entity owner) {
        return crater(l, c, radius, power, source, mode(l, owner));
    }

    public static int crater(ServerLevel l, Vec3 c, double radius, double power, @Nullable Entity source, Mode m) {
        if (m == Mode.OFF || radius <= 0) return 0;
        RandomSource rnd = l.random;
        BlockPos center = BlockPos.containing(c);
        int r = Mth.ceil(radius) + 1;
        List<BlockPos> inside = new ArrayList<>();
        List<BlockPos> rim = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -r; dy <= r; dy++)
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    double d = Vec3.atCenterOf(p).distanceTo(c);
                    if (d <= radius) inside.add(p);
                    else if (d <= radius + 1.3) rim.add(p);
                }
        // nearest first: whatever went already no longer shields the blocks behind it
        inside.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(c)));
        int removed = 0;
        // a few blocks drop as items; a very big hole would bury the land in them, so there the share goes down
        float drop = Math.min(0.1f, 80f / Math.max(1, inside.size()));
        for (BlockPos p : inside) {
            double d = Vec3.atCenterOf(p).distanceTo(c);
            if (d > radius * (0.72 + rnd.nextDouble() * 0.36)) continue;
            BlockState s = l.getBlockState(p);
            if (untouchable(l, p, s)) continue;
            double at = power * (1 - 0.6 * d / radius);
            if (!gives(m, s, at) || shielded(l, c, p, at)) continue;
            remove(l, p, s, source, rnd.nextFloat() < drop, removed++ < LOUD_BREAKS);
        }
        if (m == Mode.FULL && removed > 0) {
            // scorched, churned ground around the hole
            for (BlockPos p : rim) {
                BlockState s = l.getBlockState(p);
                if ((s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.DIRT_PATH))
                        && l.getBlockState(p.above()).isAir() && rnd.nextFloat() < 0.55f)
                    l.setBlock(p, Blocks.COARSE_DIRT.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        return removed;
    }

    /** A strong block between the burst and {@code p} takes the blast for it. */
    private static boolean shielded(ServerLevel l, Vec3 c, BlockPos p, double power) {
        Vec3 to = Vec3.atCenterOf(p);
        double len = to.distanceTo(c);
        if (len < 1.2) return false;
        Vec3 step = to.subtract(c).scale(0.5 / len);
        Vec3 at = c;
        BlockPos last = null;
        for (double t = 0.5; t < len - 0.5; t += 0.5) {
            at = at.add(step);
            BlockPos q = BlockPos.containing(at);
            if (q.equals(last) || q.equals(p)) continue;
            last = q;
            BlockState s = l.getBlockState(q);
            if (!s.isAir() && !fragile(s) && !s.getCollisionShape(l, q).isEmpty() && resistance(s) >= power * 0.5) return true;
        }
        return false;
    }

    /**
     * A shaped charge: a narrow jet along {@code dir}, up to {@code depth} blocks deep. Each block it cuts through
     * uses up some of its power; anything tougher than what is left stops it.
     */
    public static int punch(ServerLevel l, Vec3 c, Vec3 dir, double depth, double power, @Nullable Entity source, @Nullable Entity owner) {
        Mode m = mode(l, owner);
        if (m == Mode.OFF || dir.lengthSqr() < 1e-6) return 0;
        Vec3 d = dir.normalize();
        int removed = 0;
        double left = power;
        BlockPos last = null;
        for (double t = 0; t <= depth && left > 0; t += 0.35) {
            Vec3 at = c.add(d.scale(t));
            BlockPos core = BlockPos.containing(at);
            if (core.equals(last)) continue;
            last = core;
            BlockState s = l.getBlockState(core);
            if (s.isAir()) continue;
            if (untouchable(l, core, s) || !gives(m, s, left)) break;
            left -= fragile(s) ? 0.3 : 0.5 + resistance(s) * 0.25;
            remove(l, core, s, source, l.random.nextFloat() < 0.2f, removed++ < LOUD_BREAKS);
            l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), at.x, at.y, at.z, 12, 0.25, 0.25, 0.25, 0.15);
        }
        return removed;
    }

    /**
     * A kinetic penetrator meets a block: soft ones (resistance up to {@code maxResistance}) are smashed and the round
     * flies on. Returns whether it got through.
     */
    public static boolean pierce(ServerLevel l, BlockPos pos, double maxResistance, @Nullable Entity source, @Nullable Entity owner) {
        Mode m = mode(l, owner);
        if (m == Mode.OFF) return false;
        BlockState s = l.getBlockState(pos);
        if (s.isAir()) return true;
        if (untouchable(l, pos, s) || !gives(m, s, maxResistance + 1e-3)) return false;
        remove(l, pos, s, source, l.random.nextFloat() < 0.3f, true);
        return true;
    }

    /** A bullet in the foliage: sometimes the leaf block goes. */
    public static boolean bulletInLeaves(Level l, BlockPos pos, BlockState s, float damage, @Nullable Entity owner) {
        if (!(l instanceof ServerLevel sl) || mode(l, owner) == Mode.OFF || !s.is(BlockTags.LEAVES)) return false;
        if (l.random.nextFloat() >= 0.2f + damage / 80f) return false;
        sl.destroyBlock(pos, false, owner);
        return true;
    }
}
