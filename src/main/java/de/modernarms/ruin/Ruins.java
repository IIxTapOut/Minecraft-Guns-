package de.modernarms.ruin;

import de.modernarms.fob.RadioCalls;
import de.modernarms.map.MapIntel;
import de.modernarms.map.MapMarker;
import de.modernarms.map.Recon;
import de.modernarms.record.ServiceRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import javax.annotation.Nullable;

/**
 * Abandoned military installations (worldgen: a radar station, a missile site, a submarine pen; see gen_ruins.py):
 * dark, crumbling, with scavengers about and vermin below. The keycard lies in an office; the emergency generator
 * puts the lights back on; the vault behind its steel door holds the best of it, and secret files.
 */
public final class Ruins {
    /** How far a read file reaches. */
    public static final int FILE_REACH = 1000;

    private Ruins() {}

    /** The installation a block belongs to (its structure start), or null. */
    @Nullable
    public static StructureStart at(ServerLevel level, BlockPos pos) {
        var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var en : level.structureManager().getAllStructuresAt(pos).entrySet()) {
            var id = reg.getKey(en.getKey());
            if (id != null && id.getNamespace().equals(de.modernarms.ModernArms.MODID) && id.getPath().startsWith("ruin_")) {
                StructureStart s = level.structureManager().getStructureAt(pos, en.getKey());
                if (s.isValid()) return s;
            }
        }
        return null;
    }

    /** A vault opened: counted, and the installation is explored on the map. */
    public static void vaultOpened(ServerLevel level, ServerPlayer p, BlockPos pos, int blocks) {
        ServiceRecord.add(p, ServiceRecord.RUINS, 1);
        StructureStart s = at(level, pos);
        if (s != null) {
            var box = s.getBoundingBox();
            MapIntel.note(level, new BlockPos(box.getCenter().getX(), box.minY(), box.getCenter().getZ()), MapMarker.Kind.RUIN_EXPLORED);
        }
        RadioCalls.say(p, Component.translatable("message.modernarms.vault.opened"), RadioCalls.Kind.GOOD);
    }

    /** Secret files read: the sites round about go onto the map. */
    public static int readFile(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        int n = Recon.sites(level, new Recon.Area("file", p.getBlockX(), p.getBlockZ(), FILE_REACH, Component.empty(), null));
        RadioCalls.say(p, Component.translatable("message.modernarms.intel_file.read", n), RadioCalls.Kind.GOOD);
        de.modernarms.record.Achievements.award(p, "intel_read");
        return n;
    }
}
