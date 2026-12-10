package de.modernarms.nation;

import de.modernarms.fob.FobPlan;
import de.modernarms.fob.RadioCalls;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Reconnaissance of a great power's base: mark a point in it with the binoculars or a drone's camera and its strength
 * is noted - how far it is built, about how many men it keeps, its vehicles (tanks and helicopters among them) and its
 * guns. The note goes on the military map (the base's marker, with how old it is) and comes over the radio. It is what
 * the base had when it was seen: a later look brings it up to date.
 */
public final class NationRecon {
    /** Within this many blocks of the base's grounds a marked point counts as seeing it. */
    public static final double MARGIN = 16;
    /** A second look at the same base within this many ticks updates the note without a new radio call. */
    public static final long QUIET = 600;

    /** The parts of a note, in the order they are kept and sent. */
    public static final int STAGE = 0, SOLDIERS = 1, VEHICLES = 2, TANKS = 3, HELIS = 4, POSTS = 5;

    private NationRecon() {}

    /** A point was marked (binoculars, drone): if it lies in a base, that base is scouted. */
    public static boolean observed(ServerLevel level, ServerPlayer sp, Vec3 point) {
        Nations d = Nations.get(level);
        for (Nation n : Nation.values()) {
            NationBases.Base b = d.base(n);
            if (b == null || b.laid == 0 || !b.box().inflate(MARGIN).contains(point)) continue;
            long now = level.getGameTime();
            boolean quiet = b.scoutedAt >= 0 && now - b.scoutedAt < QUIET;
            b.intel = survey(level, b);
            b.scoutedAt = now;
            b.discovered = true;
            d.setDirty();
            if (!quiet) {
                int[] i = b.intel;
                RadioCalls.say(sp, Component.translatable("message.modernarms.nation.recon", n.title(), i[STAGE], NationBases.LAST + 1,
                        i[SOLDIERS], i[VEHICLES], i[TANKS], i[HELIS], i[POSTS]), RadioCalls.Kind.INFO);
            }
            return true;
        }
        return false;
    }

    /**
     * What a base has at its stage: its garrison, the vehicles its motor pool holds and the posts it keeps (a fallen
     * base has none of them until it is back).
     */
    public static int[] survey(ServerLevel level, NationBases.Base b) {
        int[] out = new int[6];
        out[STAGE] = b.laid;
        if (NationSiege.defeated(b, level.getGameTime())) return out;
        out[SOLDIERS] = b.garrisonTarget();
        for (NationBases.Slot s : NationBases.SLOTS) {
            if (b.laid < s.from()) continue;
            out[VEHICLES]++;
            if (s.kind() == Nation.Kind.LIGHT_TANK || s.kind() == Nation.Kind.HEAVY_TANK) out[TANKS]++;
            if (s.kind() == Nation.Kind.LIGHT_HELI || s.kind() == Nation.Kind.HEAVY_HELI) out[HELIS]++;
        }
        Set<String> laid = new HashSet<>();
        for (int i = 0; i < b.laid && i < NationBases.STAGES.size(); i++) laid.addAll(NationBases.STAGES.get(i));
        Map<String, Integer> seen = new HashMap<>();
        for (FobPlan.Defense df : FobPlan.get(level.getServer()).defenses) {
            int k = seen.merge(df.type(), 1, Integer::sum) - 1;
            if (laid.contains(df.stage()) && NationBases.postKept(df.type(), k)) out[POSTS]++;
        }
        return out;
    }

    /** The note for the map marker: "stage;soldiers;vehicles;tanks;helis;posts;days ago", or empty if never scouted. */
    public static String note(ServerLevel level, NationBases.Base b) {
        if (b.scoutedAt < 0 || b.intel == null) return "";
        StringBuilder s = new StringBuilder();
        for (int v : b.intel) s.append(v).append(';');
        return s.append((level.getGameTime() - b.scoutedAt) / Nations.DAY).toString();
    }
}
