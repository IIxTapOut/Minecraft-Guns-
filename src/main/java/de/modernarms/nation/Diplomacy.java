package de.modernarms.nation;

import de.modernarms.fob.RadioCalls;
import de.modernarms.network.ModNetwork;
import de.modernarms.network.NationPayloads;
import de.modernarms.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Talking to the great powers over the radio (the radio desk): a gift of emeralds warms them, an offer of alliance
 * (once they like you) makes you allies, an offer of peace ends a war (unless they hate you too much), and you can
 * end an alliance or declare war. Everything here is shared by all players of the world.
 */
public final class Diplomacy {
    public static final int REFRESH = 0, GIFT = 1, PEACE = 2, ALLIANCE = 3, END_ALLIANCE = 4, DECLARE_WAR = 5, TRADE = 6, MISSION = 7;
    public static final int GIFT_COST = 16, GIFT_GAIN = 12, PEACE_COST = 40, ALLIANCE_COST = 32, ALLIANCE_NEEDS = 30;
    /** Hated more than this, they will not hear of peace. */
    public static final int PEACE_REFUSED = -85;

    private Diplomacy() {}

    /** At a radio desk (within reach). */
    public static boolean atRadio(ServerPlayer p) {
        BlockPos c = p.blockPosition();
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 3, 5)))
            if (p.level().getBlockState(b).is(ModBlocks.RADIO_DESK.get())) return true;
        return false;
    }

    public static void open(ServerPlayer p) {
        ModNetwork.sendTo(p, view(p, true));
    }

    public static NationPayloads.View view(ServerPlayer p, boolean open) {
        ServerLevel level = p.serverLevel();
        Nations d = Nations.get(level);
        List<NationPayloads.Entry> out = new ArrayList<>();
        for (Nation n : Nation.values()) {
            NationBases.Base b = d.base(n);
            int dist = 0, bearing = 0, stage = 0;
            if (b != null) {
                BlockPos c = b.centre();
                double dx = c.getX() - p.getX(), dz = c.getZ() - p.getZ();
                dist = (int) Math.round(Math.hypot(dx, dz));
                bearing = (int) Math.round((Math.toDegrees(Math.atan2(dx, -dz)) + 360) % 360);
                stage = b.stage;
            }
            int wars = 0;
            for (Nation o : Nation.values()) if (d.atWar(n, o)) wars |= 1 << o.ordinal();
            String mission = "";
            int reward = 0;
            if (d.standing(n) == Nations.Standing.ALLY && de.modernarms.fob.FobManager.data(level).founded()) {
                var active = de.modernarms.fob.Missions.activeFor(level, n);
                if (active != null) {
                    mission = "active:" + active.type.key();
                    reward = active.emeralds;
                } else {
                    var offer = de.modernarms.fob.Missions.offer(level, de.modernarms.fob.Missions.patronOffer(level, n));
                    if (offer != null) {
                        mission = "offer:" + offer.type.key();
                        reward = offer.emeralds;
                    }
                }
            }
            out.add(new NationPayloads.Entry(n.ordinal(), d.relation(n), d.standing(n).ordinal(), stage, b != null && b.discovered, dist, bearing, wars,
                    mission, reward));
        }
        return new NationPayloads.View(out, count(p), open);
    }

    public static void handle(ServerPlayer p, NationPayloads.Act a) {
        if (!atRadio(p) || a.nation() < 0 || a.nation() >= Nation.values().length) return;
        // trade swaps the diplomacy screen for the quartermaster's list
        if (a.action() == TRADE) {
            NationTrade.open(p, Nation.values()[a.nation()]);
            return;
        }
        if (a.action() == MISSION) {
            Nation n = Nation.values()[a.nation()];
            if (Nations.get(p.serverLevel()).standing(n) == Nations.Standing.ALLY) {
                int i = de.modernarms.fob.Missions.patronOffer(p.serverLevel(), n);
                if (i >= 0 && de.modernarms.fob.Missions.accept(p, i))
                    de.modernarms.fob.RadioCalls.say(p, Component.translatable("message.modernarms.mission.patron", n.title()), de.modernarms.fob.RadioCalls.Kind.INFO);
            }
            ModNetwork.sendTo(p, view(p, false));
            return;
        }
        act(p, Nation.values()[a.nation()], a.action());
        ModNetwork.sendTo(p, view(p, false));
    }

    /** Does an act of diplomacy; says over the radio how it went. Returns whether it happened. */
    public static boolean act(ServerPlayer p, Nation n, int action) {
        ServerLevel level = p.serverLevel();
        Nations d = Nations.get(level);
        Nations.Standing s = d.standing(n);
        int r = d.relation(n);
        switch (action) {
            case GIFT -> {
                if (s == Nations.Standing.WAR || !pay(p, GIFT_COST)) return no(p, "gift_no");
                d.change(level, n, GIFT_GAIN);
                return say(p, "gift", n);
            }
            case PEACE -> {
                if (s != Nations.Standing.WAR) return false;
                if (r < PEACE_REFUSED) return no(p, "peace_refused", n);
                if (!pay(p, PEACE_COST)) return no(p, "no_emeralds");
                d.set(level, n, -20);
                return true;
            }
            case ALLIANCE -> {
                if (s != Nations.Standing.NEUTRAL) return false;
                if (r < ALLIANCE_NEEDS) return no(p, "alliance_refused", n);
                if (!pay(p, ALLIANCE_COST)) return no(p, "no_emeralds");
                d.set(level, n, Math.max(r, 60));
                return true;
            }
            case END_ALLIANCE -> {
                if (s != Nations.Standing.ALLY) return false;
                d.set(level, n, 15);
                return true;
            }
            case DECLARE_WAR -> {
                if (s == Nations.Standing.WAR) return false;
                d.set(level, n, -70);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static boolean say(ServerPlayer p, String key, Nation n) {
        RadioCalls.say(p, Component.translatable("message.modernarms.diplomacy." + key, n.title()), RadioCalls.Kind.GOOD);
        return true;
    }

    private static boolean no(ServerPlayer p, String key, Object... args) {
        Object[] a = new Object[args.length];
        for (int i = 0; i < args.length; i++) a[i] = args[i] instanceof Nation n ? n.title() : args[i];
        p.displayClientMessage(Component.translatable("message.modernarms.diplomacy." + key, a).withStyle(ChatFormatting.RED), false);
        return false;
    }

    public static int count(ServerPlayer p) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.EMERALD)) n += inv.getItem(i).getCount();
        return n;
    }

    static boolean pay(ServerPlayer p, int n) {
        if (p.getAbilities().instabuild) return true;   // creative (by its abilities: test players claim creative)
        if (count(p) < n) return false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            var st = inv.getItem(i);
            if (!st.is(Items.EMERALD)) continue;
            int take = Math.min(n, st.getCount());
            st.shrink(take);
            n -= take;
        }
        return true;
    }
}
