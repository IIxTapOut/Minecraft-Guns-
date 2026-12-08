package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The power supply of the base: once the generator yard stands, floodlight masts go up at the gates, the crossroads,
 * the vehicle park, the helipads and the flight line (those of a later building as soon as it is built). At night -
 * and in a thunderstorm - the generators run and the floodlights come on, lighting the ground round each mast; take
 * out both generators and the base goes dark.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobLights {
    public static final int INTERVAL = 100;
    /** Height of the lamp head above the ground, how far ahead of the mast the ground light hangs, and how high. */
    public static final int MAST = 7, REACH = 3, GLOW_Y = 3;

    private FobLights() {}

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % INTERVAL != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded) return;
        FobPlan plan = FobPlan.get(level.getServer());
        if (!d.stages.contains(plan.powerStage)) return;
        putUpMasts(level, d, plan);
        update(level, dark(level));
    }

    /** Night (or a thunderstorm): when the lights are wanted. */
    public static boolean dark(ServerLevel level) {
        long t = level.getDayTime() % 24000;
        return (t >= 12500 && t <= 23500) || level.isThundering();
    }

    /** Litres a running generator burns per look (every five seconds): about 25 a night for each. */
    public static final double BURN = 0.25;

    /**
     * Switches the generators and floodlights: on only if wanted, a generator still stands and there is diesel in the
     * tank farm (each running generator burns some). Returns whether on.
     */
    public static boolean update(ServerLevel level, boolean wanted) {
        FobPlan plan = FobPlan.get(level.getServer());
        int sets = 0;
        for (int[] g : plan.generators) {
            BlockPos at = FobManager.world(level, g[0], g[1], g[2]);
            if (level.isLoaded(at) && level.getBlockState(at).getBlock() instanceof GeneratorBlock) sets++;
        }
        boolean on = wanted && sets > 0;
        if (on && FobFuel.needed()) {
            double want = BURN * sets;
            double got = FobFuel.take(level, want);
            if (got < want * 0.5) {
                on = false;
                FobManager.Data d = FobManager.data(level);
                if (!d.dryTold) {
                    d.dryTold = true;
                    d.setDirty();
                    for (var p : level.players())
                        if (FobPeace.inBase(level, p.blockPosition()))
                            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.modernarms.fob.fuel.dry")
                                    .withStyle(net.minecraft.ChatFormatting.RED), false);
                }
            }
        }
        for (int[] g : plan.generators) {
            BlockPos at = FobManager.world(level, g[0], g[1], g[2]);
            if (!level.isLoaded(at)) continue;
            BlockState st = level.getBlockState(at);
            if (!(st.getBlock() instanceof GeneratorBlock)) continue;
            if (st.getValue(GeneratorBlock.LIT) != on) level.setBlock(at, st.setValue(GeneratorBlock.LIT, on), 3);
            if (on) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 1.5, at.getY() + 3.2, at.getZ() + 1.5, 2, 0.05, 0.1, 0.05, 0.01);
                level.playSound(null, at, SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 0.35f, 0.5f);
            }
        }
        for (FobPlan.Mast m : plan.masts) {
            BlockPos head = FobManager.world(level, m.x(), MAST, m.z());
            if (level.isLoaded(head)) set(level, head, on);
        }
        return on;
    }

    /** Lights or darkens the floodlight at this spot and the ground in front of it (nothing if no floodlight is there). */
    public static void set(ServerLevel level, BlockPos head, boolean on) {
        BlockState st = level.getBlockState(head);
        if (!(st.getBlock() instanceof FloodlightBlock)) return;
        if (st.getValue(FloodlightBlock.LIT) != on) level.setBlock(head, st.setValue(FloodlightBlock.LIT, on), 3);
        Direction f = st.getValue(FloodlightBlock.FACING);
        BlockPos glow = head.relative(f, REACH).below(MAST - GLOW_Y);
        BlockState g = level.getBlockState(glow);
        if (on && g.isAir()) level.setBlock(glow, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), 3);
        else if (!on && g.is(Blocks.LIGHT)) level.setBlock(glow, Blocks.AIR.defaultBlockState(), 3);
    }

    /** Puts up the masts whose ground is built, once each, where there is room (a concrete foot, a post, the lamp). */
    static void putUpMasts(ServerLevel level, FobManager.Data d, FobPlan plan) {
        for (FobPlan.Mast m : plan.masts) {
            if (d.masts.contains(m.id()) || !d.stages.contains(m.stage())) continue;
            BlockPos foot = FobManager.world(level, m.x(), 0, m.z());
            if (!level.isLoaded(foot) || !level.isLoaded(foot.above(MAST))) continue;
            if (!level.getBlockState(foot.below()).isSolid()) continue;
            boolean room = true;
            for (int y = 0; y <= MAST; y++) {
                BlockState s = level.getBlockState(foot.above(y));
                if (!(s.isAir() || s.canBeReplaced() || s.is(Blocks.LIGHT))) room = false;
            }
            if (!room) continue;
            Direction face = d.rot.rotate(Direction.byName(m.facing()));
            mast(level, foot, face);
            d.masts.add(m.id());
            d.setDirty();
        }
    }

    /** A mast: a concrete foot, an andesite post, the floodlight on top. Public for the tests. */
    public static void mast(ServerLevel level, BlockPos foot, Direction face) {
        level.setBlock(foot, Blocks.POLISHED_ANDESITE.defaultBlockState(), 3);
        for (int y = 1; y < MAST; y++) level.setBlock(foot.above(y), Blocks.ANDESITE_WALL.defaultBlockState(), 3);
        level.setBlock(foot.above(MAST), ModBlocks.FLOODLIGHT.get().defaultBlockState().setValue(FloodlightBlock.FACING, face), 3);
    }
}
