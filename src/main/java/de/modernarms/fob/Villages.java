package de.modernarms.fob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Villages round a point, where the world generator puts them: the candidates of the village placement are looked up
 * as the locate command does (their structure starts, without generating the land), so this is cheap enough to do
 * once a day for the mission offers.
 */
public final class Villages {
    private Villages() {}

    private static final ResourceLocation SET = ResourceLocation.withDefaultNamespace("villages");

    /** Middles of the villages between min and max blocks (flat) from the point, nearest first. */
    public static List<BlockPos> near(ServerLevel level, BlockPos at, int min, int max) {
        List<BlockPos> out = new ArrayList<>();
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var set = sets.get(SET);
        if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement rsp)) return out;
        var state = level.getChunkSource().getGeneratorState();
        long seed = state.getLevelSeed();
        int sp = rsp.spacing();
        int c0x = Math.floorDiv(at.getX() - max, 16), c1x = Math.floorDiv(at.getX() + max, 16);
        int c0z = Math.floorDiv(at.getZ() - max, 16), c1z = Math.floorDiv(at.getZ() + max, 16);
        Set<Long> looked = new HashSet<>();
        for (int rx = Math.floorDiv(c0x, sp); rx <= Math.floorDiv(c1x, sp); rx++) {
            for (int rz = Math.floorDiv(c0z, sp); rz <= Math.floorDiv(c1z, sp); rz++) {
                ChunkPos cp = rsp.getPotentialStructureChunk(seed, rx * sp, rz * sp);
                double d = Math.hypot(cp.getMiddleBlockX() - at.getX(), cp.getMiddleBlockZ() - at.getZ());
                if (d < min - 64 || d > max + 64 || !looked.add(cp.toLong())) continue;
                if (!rsp.isStructureChunk(state, cp.x, cp.z)) continue;
                ChunkAccess ch = level.getChunk(cp.x, cp.z, ChunkStatus.STRUCTURE_STARTS, true);
                if (ch == null) continue;
                for (var e : ch.getAllStarts().entrySet()) {
                    if (e.getValue() == null || !e.getValue().isValid()) continue;
                    var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE).wrapAsHolder(e.getKey());
                    if (!holder.is(StructureTags.VILLAGE)) continue;
                    var box = e.getValue().getBoundingBox();
                    BlockPos mid = new BlockPos(box.getCenter().getX(), level.getSeaLevel(), box.getCenter().getZ());
                    double dm = Math.hypot(mid.getX() - at.getX(), mid.getZ() - at.getZ());
                    if (dm >= min && dm <= max) out.add(mid);
                }
            }
        }
        out.sort((a, b) -> Double.compare(a.distSqr(at), b.distSqr(at)));
        return out;
    }
}
