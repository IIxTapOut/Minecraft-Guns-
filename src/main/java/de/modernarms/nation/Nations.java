package de.modernarms.nation;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.RadioCalls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.EnumMap;
import java.util.Map;

/**
 * The great powers and how they stand: towards the players (one number per nation, -100 to 100: at war at -50 and
 * below, allied at 50 and above) and among themselves (at war or at peace, changing every few days, given out over
 * the radio). Their bases are kept here too ({@link NationBases} builds them).
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Nations extends SavedData {
    private static final String NAME = "modernarms_nations";
    public static final int WAR = -50, ALLY = 50;
    public static final long DAY = 24000;

    public enum Standing { WAR, NEUTRAL, ALLY }

    /** Towards the players. */
    final Map<Nation, Integer> relation = new EnumMap<>(Nation.class);
    /** Among themselves: pair (index of {@link #pair}) at war; when it may change next. */
    final boolean[] pairWar = new boolean[3];
    final long[] pairNext = new long[3];
    /** The bases (null until a site is chosen). */
    final Map<Nation, NationBases.Base> bases = new EnumMap<>(Nation.class);
    /** Last day the daily drift ran. */
    long lastDay = -1;
    /** When each nation at war with the players sends its next squad (see {@link NationRaids}). */
    final Map<Nation, Long> nextAttack = new EnumMap<>(Nation.class);

    public static Nations get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Nations::new, Nations::load, null), NAME);
    }

    public Nations() {
        for (Nation n : Nation.values()) relation.put(n, 0);
    }

    // ------------------------------------------------------------------ relations

    public int relation(Nation n) {
        return relation.getOrDefault(n, 0);
    }

    public Standing standing(Nation n) {
        int r = relation(n);
        return r <= WAR ? Standing.WAR : r >= ALLY ? Standing.ALLY : Standing.NEUTRAL;
    }

    public boolean atWarWithPlayers(Nation n) {
        return standing(n) == Standing.WAR;
    }

    /** Changes a relation; tells everyone when the standing changes. */
    public void change(ServerLevel level, Nation n, int by) {
        set(level, n, relation(n) + by);
    }

    public void set(ServerLevel level, Nation n, int value) {
        Standing before = standing(n);
        relation.put(n, Mth.clamp(value, -100, 100));
        setDirty();
        Standing after = standing(n);
        if (before != after && level != null) {
            RadioCalls.Kind kind = after == Standing.WAR ? RadioCalls.Kind.CONTACT : after == Standing.ALLY ? RadioCalls.Kind.GOOD : RadioCalls.Kind.INFO;
            RadioCalls.all(level, Component.translatable("message.modernarms.nation.standing." + after.name().toLowerCase(java.util.Locale.ROOT), n.title()), kind);
        }
    }

    // ------------------------------------------------------------------ among themselves

    static int pair(Nation a, Nation b) {
        int i = a.ordinal(), j = b.ordinal();
        if (i > j) {
            int t = i;
            i = j;
            j = t;
        }
        return i == 0 ? j - 1 : 2;   // (0,1) 0, (0,2) 1, (1,2) 2
    }

    public boolean atWar(Nation a, Nation b) {
        return a != b && pairWar[pair(a, b)];
    }

    public void setWar(ServerLevel level, Nation a, Nation b, boolean war) {
        int p = pair(a, b);
        if (pairWar[p] == war) return;
        pairWar[p] = war;
        setDirty();
        if (level != null)
            RadioCalls.all(level, Component.translatable(war ? "message.modernarms.nation.war" : "message.modernarms.nation.peace", a.title(), b.title()),
                    RadioCalls.Kind.INFO);
    }

    /** Whether these two sides fight each other (a nation's soldier and a player, a soldier, another nation's soldier). */
    public boolean hostile(Nation a, Nation b) {
        return atWar(a, b);
    }

    // ------------------------------------------------------------------ the bases

    /** When this nation's next squad against the players is due (0: not yet set). */
    public long nextAttack(Nation n) {
        return nextAttack.getOrDefault(n, 0L);
    }

    public void setNextAttack(Nation n, long at) {
        nextAttack.put(n, at);
        setDirty();
    }

    public NationBases.Base base(Nation n) {
        return bases.get(n);
    }

    // ------------------------------------------------------------------ time

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !Config.NATIONS.get()) return;
        long now = level.getGameTime();
        Nations d = get(level);
        if (now % 20 == 7) d.slow(level, now);
        NationBases.tick(level, d, now);
    }

    /** Once a second: the wars among the nations, the daily drift of relations. */
    void slow(ServerLevel level, long now) {
        RandomSource rnd = level.random;
        for (Nation a : Nation.values())
            for (Nation b : Nation.values()) {
                if (a.ordinal() >= b.ordinal()) continue;
                int p = pair(a, b);
                if (pairNext[p] == 0) {
                    pairNext[p] = now + DAY * (1 + rnd.nextInt(3));
                    setDirty();
                } else if (now >= pairNext[p]) {
                    // a war lasts a few days, a peace a little longer
                    boolean war = !pairWar[p] && rnd.nextFloat() < 0.6f;
                    setWar(level, a, b, war);
                    pairNext[p] = now + DAY * (war ? 3 + rnd.nextInt(4) : 4 + rnd.nextInt(5));
                    setDirty();
                }
            }
        NationRaids.tick(level, this, now);
        long day = now / DAY;
        if (day != lastDay) {
            if (lastDay >= 0) daily(level);
            lastDay = day;
            setDirty();
        }
    }

    /** Each day: feelings cool towards neutral; a nation at war with one of your allies likes you a little less. */
    void daily(ServerLevel level) {
        for (Nation n : Nation.values()) {
            int r = relation(n);
            if (r > WAR && r < ALLY && r != 0) relation.put(n, r - Integer.signum(r));
            for (Nation o : Nation.values())
                if (o != n && standing(o) == Standing.ALLY && atWar(n, o)) change(level, n, -2);
        }
        NationRaids.frontReport(level, this);
        setDirty();
    }

    // ------------------------------------------------------------------ deeds

    /** A player killed one of this nation's soldiers. */
    public static void soldierKilled(ServerLevel level, ServerPlayer by, Nation n) {
        Nations d = get(level);
        boolean war = d.atWarWithPlayers(n);
        d.change(level, n, war ? -1 : -20);
        if (!war && by != null)
            RadioCalls.say(by, Component.translatable("message.modernarms.nation.outrage", n.title()), RadioCalls.Kind.CONTACT);
        // their enemies are pleased
        for (Nation o : Nation.values()) if (o != n && d.atWar(o, n)) d.change(level, o, 3);
    }

    // ------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        CompoundTag r = new CompoundTag();
        for (var e : relation.entrySet()) r.putInt(e.getKey().id, e.getValue());
        t.put("relation", r);
        for (int i = 0; i < 3; i++) {
            t.putBoolean("war" + i, pairWar[i]);
            t.putLong("next" + i, pairNext[i]);
        }
        ListTag l = new ListTag();
        for (var e : bases.entrySet()) {
            CompoundTag b = e.getValue().save();
            b.putString("nation", e.getKey().id);
            l.add(b);
        }
        t.put("bases", l);
        t.putLong("lastDay", lastDay);
        CompoundTag a = new CompoundTag();
        for (var e : nextAttack.entrySet()) a.putLong(e.getKey().id, e.getValue());
        t.put("nextAttack", a);
        return t;
    }

    static Nations load(CompoundTag t, HolderLookup.Provider reg) {
        Nations d = new Nations();
        CompoundTag r = t.getCompound("relation");
        for (Nation n : Nation.values()) d.relation.put(n, r.getInt(n.id));
        for (int i = 0; i < 3; i++) {
            d.pairWar[i] = t.getBoolean("war" + i);
            d.pairNext[i] = t.getLong("next" + i);
        }
        for (Tag x : t.getList("bases", Tag.TAG_COMPOUND)) {
            CompoundTag b = (CompoundTag) x;
            Nation n = Nation.byId(b.getString("nation"));
            if (n != null) d.bases.put(n, NationBases.Base.load(n, b));
        }
        d.lastDay = t.contains("lastDay") ? t.getLong("lastDay") : -1;
        CompoundTag a = t.getCompound("nextAttack");
        for (Nation n : Nation.values()) if (a.contains(n.id)) d.nextAttack.put(n, a.getLong(n.id));
        return d;
    }

    /** The middle of a nation's base, if it has one. */
    public static BlockPos centre(ServerLevel level, Nation n) {
        NationBases.Base b = get(level).base(n);
        return b == null ? null : b.centre();
    }
}
