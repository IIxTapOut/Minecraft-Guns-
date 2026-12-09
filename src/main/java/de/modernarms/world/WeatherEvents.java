package de.modernarms.world;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Weather and night, the server's part. Rain over a desert or the badlands is a sandstorm: drones in it are knocked
 * about by the wind and worn down by the sand. At night the mercenary camps come alive: a campfire is lit at each
 * (it stays), and the guards walk wider rounds about their camp (see {@code GarrisonGoal}); they carry flashlights
 * (drawn on the client). Morning fog and the look of the storm are the client's ({@code WeatherClient}).
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class WeatherEvents {
    /** Damage per second to a drone in a sandstorm; how hard the wind pushes it. */
    public static final float DRONE_WEAR = 1.0f;
    public static final double WIND_PUSH = 0.12;
    /** At night: how far round its camp a guard walks, and how often one of them sets off. */
    public static final double NIGHT_ROUND = 34;

    private WeatherEvents() {}

    public static boolean dry(Holder<Biome> b) {
        return b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BADLANDS);
    }

    /** Is there a sandstorm at pos (rain over dry land)? */
    public static boolean sandstorm(Level level, BlockPos pos) {
        return level.isRaining() && dry(level.getBiome(pos));
    }

    /** Where the wind of the day blows to (flat, unit length): the same for the whole world, turning slowly. */
    public static Vec3 wind(Level level) {
        double a = (level.getDayTime() / 24000.0) * 1.7 + (level.getGameTime() % 24000) / 24000.0 * 0.6;
        return new Vec3(Math.cos(a), 0, Math.sin(a));
    }

    public static boolean night(Level level) {
        long t = level.getDayTime() % 24000;
        return level.dimensionType().hasSkyLight() && t >= 13000 && t < 23000;
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !Config.WEATHER.get()) return;
        long now = level.getGameTime();
        if (now % 20 == 17) drones(level);
        if (now % 200 == 37 && night(level)) nightWatch(level);
    }

    /** Drones in a sandstorm: pushed with the wind, worn down. */
    static void drones(ServerLevel level) {
        if (!level.isRaining()) return;
        Vec3 w = wind(level);
        for (ServerPlayer p : level.players()) {
            VehicleEntity drone = VehicleEntity.droneOf(p);
            if (drone == null || !sandstorm(level, drone.blockPosition())) continue;
            drone.push(w.x * WIND_PUSH, 0, w.z * WIND_PUSH);
            drone.hurt(level.damageSources().generic(), DRONE_WEAR);
            p.displayClientMessage(Component.translatable("message.modernarms.weather.drone_storm"), true);
        }
    }

    /** At night: a campfire at each manned camp, and a guard of each sent on a round. */
    static void nightWatch(ServerLevel level) {
        Set<BlockPos> homes = new HashSet<>();
        List<MercenaryEntity> idle = new ArrayList<>();
        for (Entity en : level.getAllEntities()) {
            if (!(en instanceof MercenaryEntity m) || !m.isAlive() || m.home() == null || m.isPassenger() || m.getTags().contains("modernarms_guard")) continue;
            if (homes.add(m.home())) campfire(level, m.home());
            if (m.getTarget() == null && m.getNavigation().isDone()) idle.add(m);
        }
        Set<BlockPos> sent = new HashSet<>();
        for (MercenaryEntity m : idle) {
            if (!sent.add(m.home()) || level.random.nextFloat() < 0.4f) continue;
            double a = level.random.nextDouble() * Math.PI * 2, r = 16 + level.random.nextDouble() * (NIGHT_ROUND - 18);
            BlockPos to = m.home().offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
            if (!level.isLoaded(to)) continue;
            to = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to);
            m.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.75);
        }
    }

    /** A lit campfire near a camp's post, unless there is one already. */
    public static boolean campfire(ServerLevel level, BlockPos home) {
        for (BlockPos p : BlockPos.betweenClosed(home.offset(-8, -3, -8), home.offset(8, 3, 8)))
            if (level.getBlockState(p).getBlock() instanceof CampfireBlock) return false;
        for (int tries = 0; tries < 12; tries++) {
            int dx = level.random.nextInt(9) - 4, dz = level.random.nextInt(9) - 4;
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, home.offset(dx, 0, dz));
            if (Math.abs(at.getY() - home.getY()) > 3 || !level.isLoaded(at)) continue;
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()) continue;
            if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) continue;
            if (!level.getFluidState(at.below()).isEmpty()) continue;
            level.setBlockAndUpdate(at, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            return true;
        }
        return false;
    }

    /** How far a camp's guard may stray from its post before it walks back: wider at night. */
    public static double roundRange(Level level, double day) {
        return night(level) && Config.WEATHER.get() ? Math.max(day, NIGHT_ROUND + 4) : day;
    }

    static float clamp(float v) {
        return Mth.clamp(v, 0f, 1f);
    }
}
