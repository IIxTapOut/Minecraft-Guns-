package de.modernarms.record;

import de.modernarms.ModernArms;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Advancements that are earned by what happens in the mod rather than by an item or a place: founding a base, an
 * outpost, a recruit, a launch, a file read - and those that follow a stat of the service record (the first mission,
 * an attack beaten off, a commander, a cache, a wreck, a vault...). Each has one criterion, "done".
 */
public final class Achievements {
    private Achievements() {}

    /** stat -> mark -> advancement. */
    public record Mark(String stat, int mark, String advancement) {}

    public static final List<Mark> MARKS = List.of(
            new Mark(ServiceRecord.MISSIONS, 1, "first_mission"),
            new Mark(ServiceRecord.MISSIONS, 10, "mission_veteran"),
            new Mark(ServiceRecord.ATTACKS, 1, "attack_repelled"),
            new Mark(ServiceRecord.COMMANDERS, 1, "commander"),
            new Mark(ServiceRecord.VILLAGES, 1, "village_ally"),
            new Mark(ServiceRecord.RECON, 3, "recon"),
            new Mark(ServiceRecord.CACHES, 1, "cache_found"),
            new Mark(ServiceRecord.WRECKS, 1, "wreck_looted"),
            new Mark(ServiceRecord.EVENTS, 3, "events"),
            new Mark(ServiceRecord.RUINS, 1, "vault_opened"));

    public static void award(ServerPlayer p, String id) {
        if (p == null || p.server == null) return;
        AdvancementHolder a = p.server.getAdvancements().get(ModernArms.id(id));
        if (a != null) p.getAdvancements().award(a, "done");
    }

    public static boolean has(ServerPlayer p, String id) {
        AdvancementHolder a = p.server.getAdvancements().get(ModernArms.id(id));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }

    /** After a stat has grown. */
    static void check(ServerPlayer p) {
        for (Mark m : MARKS) if (ServiceRecord.get(p, m.stat()) >= m.mark()) award(p, m.advancement());
    }
}
