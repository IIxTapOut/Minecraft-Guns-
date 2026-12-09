package de.modernarms.world;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.network.ModNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The land hears the shooting: animals within reach of a shot run away from it (a tamed one only flinches; one on a
 * lead stays), and from the treetops round about birds fly up - a flock from each of a few crowns, at most once a
 * minute from the same place (the client draws and sounds them, see {@code BirdsClient}).
 */
public final class Wildlife {
    /** Share of a shot's hearing radius within which animals bolt; how far birds rise from; one flock per place a minute. */
    public static final double FLEE = 0.7, BIRDS = 40;
    public static final long CALM = 1200;
    private static final Map<Long, Long> FLOWN = new HashMap<>();

    private Wildlife() {}

    public static void shot(ServerLevel level, LivingEntity shooter, Vec3 at, double radius) {
        if (!Config.TRACES.get() || radius < 8) return;
        flee(level, at, radius * FLEE);
        birds(level, at);
    }

    /** Animals run up to 14 blocks straight away from the noise. */
    public static int flee(ServerLevel level, Vec3 at, double r) {
        int n = 0;
        for (Animal a : level.getEntitiesOfClass(Animal.class, new AABB(at, at).inflate(r), x -> x.isAlive() && !x.isLeashed() && !x.isVehicle())) {
            if (a instanceof TamableAnimal t && t.isTame()) continue;
            Vec3 away = a.position().subtract(at).multiply(1, 0, 1);
            if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
            // as far as it can see to run (its follow range), up to 14 blocks
            double run = Math.min(14, a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE) - 2);
            Vec3 to = a.position().add(away.normalize().scale(run - level.random.nextInt(3)));
            a.getNavigation().moveTo(to.x, to.y, to.z, 1.9);
            n++;
        }
        return n;
    }

    /** Treetops near the shot: up to three flocks. */
    public static List<BlockPos> birds(ServerLevel level, Vec3 at) {
        long now = level.getGameTime();
        FLOWN.values().removeIf(t -> now - t > CALM);
        List<BlockPos> crowns = new ArrayList<>();
        for (int tries = 0; tries < 48 && crowns.size() < 3; tries++) {
            int x = (int) Math.floor(at.x + (level.random.nextDouble() - 0.5) * 2 * BIRDS);
            int z = (int) Math.floor(at.z + (level.random.nextDouble() - 0.5) * 2 * BIRDS);
            long key = ((long) (x >> 4) << 32) ^ (z >> 4 & 0xffffffffL);
            if (FLOWN.containsKey(key) || !level.isLoaded(new BlockPos(x, 64, z))) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 64, z));
            if (!level.getBlockState(top.below()).is(BlockTags.LEAVES)) continue;
            FLOWN.put(key, now);
            crowns.add(top);
        }
        if (crowns.isEmpty()) return crowns;
        Birds p = new Birds(crowns);
        for (ServerPlayer pl : level.players())
            if (pl.position().distanceTo(at) < 128) ModNetwork.sendTo(pl, p);
        return crowns;
    }

    /** Flocks flying up from these treetops. */
    public record Birds(List<BlockPos> from) implements CustomPacketPayload {
        public static final Type<Birds> TYPE = new Type<>(ModernArms.id("birds"));
        public static final StreamCodec<ByteBuf, Birds> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(8)), Birds::from, Birds::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
