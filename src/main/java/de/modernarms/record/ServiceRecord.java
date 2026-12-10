package de.modernarms.record;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.fob.OutpostPayloads;
import de.modernarms.fob.RadioCalls;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The service record of a player: what they have done (kills, headshots, the longest kill, missions, cleared camps,
 * taken bases, defended villages, repelled attacks, commanders, reconnoitred points, kilometres on foot, on the road and
 * in the air) and the decorations it earns. Kept in the player data that survives dying; read with the record book
 * (key U).
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class ServiceRecord {
    private ServiceRecord() {}

    public static final String KEY = "modernarms_record";
    /** Stats. */
    public static final String KILLS = "kills", MONSTERS = "monsters", HEADSHOTS = "headshots", LONGEST = "longest", MISSIONS = "missions",
            CAMPS = "camps", BASES = "bases", VILLAGES = "villages", ATTACKS = "attacks", COMMANDERS = "commanders", RECON = "recon",
            FOOT = "foot", ROAD = "road", AIR = "air",
            CACHES = "caches", EVENTS = "events", WRECKS = "wrecks", RUINS = "ruins";
    private static final TagKey<DamageType> HEADSHOT = TagKey.create(Registries.DAMAGE_TYPE, ModernArms.id("is_headshot"));

    /** A decoration: earned when a stat reaches a mark. */
    public record Medal(String id, String stat, int mark, int ribbon, int stripe) {}

    public static final List<Medal> MEDALS = List.of(
            new Medal("basic_training", "guide_done", 1, 0xFF3E6B2E, 0xFFE8D27A),
            new Medal("first_mission", MISSIONS, 1, 0xFF2F5C8F, 0xFFFFFFFF),
            new Medal("mission_veteran", MISSIONS, 10, 0xFF2F5C8F, 0xFFE8B030),
            new Medal("convoy", "missions_convoy", 3, 0xFF6B5A2E, 0xFF2E2E2E),
            new Medal("camp_breaker", CAMPS, 5, 0xFF8F2F2F, 0xFFFFFFFF),
            new Medal("base_taker", BASES, 1, 0xFF8F2F2F, 0xFFE8B030),
            new Medal("village_guardian", VILLAGES, 3, 0xFF3E7D4F, 0xFFFFFFFF),
            new Medal("defender", ATTACKS, 5, 0xFF4A4A4A, 0xFFD32F2F),
            new Medal("hunter", COMMANDERS, 1, 0xFF1E1E1E, 0xFFE8B030),
            new Medal("scout", RECON, 9, 0xFF3A6E8F, 0xFF9FE0A0),
            new Medal("sharpshooter", HEADSHOTS, 25, 0xFF5E3A8F, 0xFFFFFFFF),
            new Medal("long_range", LONGEST, 300, 0xFF5E3A8F, 0xFFE8B030),
            new Medal("merc_hunter", KILLS, 100, 0xFF8F5A2F, 0xFFFFFFFF),
            new Medal("driver", ROAD, 10000, 0xFF55602F, 0xFFE8D27A),
            new Medal("pilot", AIR, 20000, 0xFF2E4F8F, 0xFFBFD8FF));

    /** The record itself (a live tag inside the player data). */
    public static CompoundTag of(Player p) {
        CompoundTag d = OutpostPayloads.persisted(p);
        if (!d.contains(KEY, Tag.TAG_COMPOUND)) d.put(KEY, new CompoundTag());
        return d.getCompound(KEY);
    }

    public static int get(Player p, String stat) {
        return of(p).getInt(stat);
    }

    /** Adds to a stat (and hands out what it earns). */
    public static void add(ServerPlayer p, String stat, int n) {
        CompoundTag r = of(p);
        r.putInt(stat, r.getInt(stat) + n);
        check(p);
    }

    /** Raises a stat to v if it is below (the longest kill). */
    public static void max(ServerPlayer p, String stat, int v) {
        CompoundTag r = of(p);
        if (r.getInt(stat) >= v) return;
        r.putInt(stat, v);
        check(p);
    }

    public static boolean has(Player p, String medal) {
        ListTag l = of(p).getList("medals", Tag.TAG_STRING);
        for (Tag t : l) if (t.getAsString().equals(medal)) return true;
        return false;
    }

    /** Hands out the decorations newly earned: a radio call and the sound of a medal. */
    public static void check(ServerPlayer p) {
        Achievements.check(p);
        CompoundTag r = of(p);
        ListTag l = r.getList("medals", Tag.TAG_STRING);
        for (Medal m : MEDALS) {
            if (r.getInt(m.stat()) < m.mark() || has(p, m.id())) continue;
            l.add(StringTag.valueOf(m.id()));
            r.put("medals", l);
            RadioCalls.say(p, Component.translatable("message.modernarms.record.medal",
                    Component.translatable("record.modernarms.medal." + m.id())), RadioCalls.Kind.GOOD);
            p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1.1f);
        }
    }

    /** Everyone within r blocks of a point gets n of a stat (a cleared camp, a taken base, a repelled attack). */
    public static void near(ServerLevel level, Vec3 at, double r, String stat, int n) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.position().distanceTo(at) <= r) add(p, stat, n);
    }

    // ------------------------------------------------------------------ what is counted where it happens

    /** The player behind a kill: the shooter, or whoever works the vehicle that fired. */
    @Nullable
    static ServerPlayer killer(@Nullable Entity e) {
        if (e instanceof ServerPlayer p) return p;
        if (e instanceof VehicleEntity v) for (Entity x : v.getPassengers()) if (x instanceof ServerPlayer p) return p;
        return null;
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel)) return;
        ServerPlayer p = killer(e.getSource().getEntity());
        if (p == null || e.getEntity() == p) return;
        if (e.getEntity() instanceof MercenaryEntity || de.modernarms.nation.NationHostility.enemy(e.getEntity())) add(p, KILLS, 1);
        else if (e.getEntity() instanceof Enemy) add(p, MONSTERS, 1);
        else return;
        if (e.getSource().is(HEADSHOT)) add(p, HEADSHOTS, 1);
        if (e.getSource().getDirectEntity() != null || e.getSource().getEntity() == p)
            max(p, LONGEST, (int) Math.round(p.position().distanceTo(e.getEntity().position())));
    }

    /** Last places of the players, for the distances. */
    private static final Map<UUID, Vec3> LAST = new HashMap<>();

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % 20 != 0) return;
        for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
            Vec3 now = p.position(), was = LAST.put(p.getUUID(), now);
            if (was == null || p.isSpectator()) continue;
            double d = Math.hypot(now.x - was.x, now.z - was.z);
            if (d < 0.5 || d > 100) continue;   // standing still, or a teleport
            String stat = p.getVehicle() instanceof VehicleEntity v ? (v.type.aircraft ? AIR : ROAD) : p.isPassenger() ? null : FOOT;
            if (stat == null) continue;
            CompoundTag r = of(p);
            // centimetres kept apart, so a slow walk adds up
            double cm = r.getDouble(stat + "_cm") + d * 100;
            int whole = (int) (cm / 100);
            r.putDouble(stat + "_cm", cm - whole * 100);
            if (whole > 0) add(p, stat, whole);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        LAST.remove(e.getEntity().getUUID());
    }

    /** What the record book shows. */
    public static CompoundTag view(ServerPlayer p) {
        CompoundTag t = of(p).copy();
        t.put("guide", Guide.view(p));
        return t;
    }
}
