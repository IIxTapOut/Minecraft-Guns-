package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import de.modernarms.world.SeeThroughClip;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Fixed defences of the base, bought at the situation table: weapon stations with a heavy MG, a close-in defence gun
 * that shoots incoming mortar bombs and rockets out of the air, an anti-aircraft missile battery (helicopters only) and
 * anti-tank missile posts. Each stands on its own pad along the fence. While the alarm is on their fire control works
 * them on its own - only against the mercenaries and their vehicles, only with a clear line of fire and nobody of
 * ours in the way - and a player can sit down at any of them and take over. Without an alarm they still keep the
 * monsters off: whatever hostile comes within {@link #NEAR} blocks of the base's ground is shot at (MG posts; the
 * close-in gun takes flying ones, the anti-tank posts the big ones). They draw their ammunition from the base's store
 * and diesel for their power (only while they have something to shoot at), are mended by the engineers, and a post
 * that was destroyed is put up again once it has been quiet for a while.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobDefense {
    public static final int CHECK = 100;
    /** Diesel a post burns per second while it is working (power for sensors and drives). */
    public static final double DIESEL = 0.05;
    /** Ticks of quiet before a destroyed post is put up again (three times as long without engineers in the base). */
    public static final int REBUILD = 1200;
    /** Share of the health the engineers mend per round (every five seconds) once the alarm is over. */
    public static final float MEND = 0.05f;
    /** Ticks between looks for a new target. */
    public static final int RETARGET = 6;
    /** How close (blocks beyond the base's ground and its strip) a monster may come before the posts shoot at it. */
    public static final int NEAR = 24;
    /** Health from which a monster is big enough for the anti-tank posts (ravager, warden). */
    public static final float BIG_MONSTER = 60f;

    /** What a post does: its range (blocks) and how close the gun has to be on to fire (degrees). */
    public enum Role {
        MG(VehicleType.DEFENSE_MG, 100, 3.0),
        CRAM(VehicleType.DEFENSE_CRAM, 96, 4.0),
        SAM(VehicleType.DEFENSE_SAM, 180, 8.0),
        AT(VehicleType.DEFENSE_AT, 130, 5.0);

        public final VehicleType type;
        public final double range, tolerance;

        Role(VehicleType type, double range, double tolerance) {
            this.type = type;
            this.range = range;
            this.tolerance = tolerance;
        }

        @Nullable
        public static Role of(VehicleType t) {
            for (Role r : values()) if (r.type == t) return r;
            return null;
        }
    }

    private static final class State {
        Entity target;
        int retarget;
        float scan;
        boolean power = true;
        /** How far this post reaches: less on an outpost. */
        double range;
        /** On a working outpost (looked up every CHECK ticks). */
        boolean outpost;
    }

    private static final Map<VehicleEntity, State> STATES = new WeakHashMap<>();
    /** Posts found missing (destroyed): since when, to rebuild them after a while. */
    private static final Map<String, Long> MISSING = new HashMap<>();
    /** Projectiles shot down so far (for the tests and the situation table). */
    public static int intercepts;
    /** For the tests: posts that work as if they stood in a base on alarm. */
    public static final java.util.Set<VehicleEntity> DRILL = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    /** For the tests: posts that work as if they stood in a base at peace (they only keep the monsters off). */
    public static final java.util.Set<VehicleEntity> WATCH = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    private FobDefense() {}

    /** The other side: mercenaries and the vehicles they hold. */
    public static boolean enemy(@Nullable Entity e) {
        if (e instanceof PartEntity<?> p) e = p.getParent();
        if (e instanceof MercenaryEntity m) return m.isAlive();
        if (de.modernarms.nation.NationHostility.enemy(e)) return true;
        if (e instanceof VehicleEntity v) return !v.type.defense && v.hostile();
        return false;
    }

    /**
     * A monster the posts shoot at: hostile by nature (a neutral one only while it is angry), alive, not a pet with a
     * name tag. Where it is does not matter here (see {@link #close}).
     */
    public static boolean monster(@Nullable Entity e) {
        if (e instanceof PartEntity<?> p) e = p.getParent();
        if (!(e instanceof net.minecraft.world.entity.Mob m) || !(e instanceof net.minecraft.world.entity.monster.Enemy)
                || e instanceof MercenaryEntity || !m.isAlive() || m.hasCustomName()) return false;
        if (m instanceof net.minecraft.world.entity.NeutralMob n && !n.isAngry()) return false;
        return true;
    }

    /** What a round fired by a post on its own may hit: the attackers and their vehicles, and monsters. */
    public static boolean target(@Nullable Entity e) {
        return enemy(e) || (de.modernarms.Config.DEFENSE_MONSTERS.get() && monster(e));
    }

    /** Whether a monster has come close enough to the base to be shot at: on its ground or up to NEAR blocks off it. */
    public static boolean close(ServerLevel level, Entity e) {
        if (Outposts.working(level, e.blockPosition(), NEAR) != null) return true;
        FobManager.Data d = FobManager.data(level);
        if (!d.founded) return false;
        BlockPos pos = e.blockPosition();
        if (pos.getY() < d.baseY - FobPeace.BELOW) return false;
        FobPlan plan = FobPlan.get(level.getServer());
        int[] p = FobManager.toPlan(level, pos);
        int r = FobPeace.MARGIN + NEAR;
        for (int[] z : plan.zones.values())
            if (p[0] >= z[0] - r && p[0] <= z[2] + r && p[1] >= z[1] - r && p[1] <= z[3] + r) return true;
        return false;
    }

    /** Ours: players, soldiers, villagers - the fire control holds when one of them is in the way. */
    public static boolean friend(Entity e) {
        return e instanceof Player || e instanceof SoldierEntity || e instanceof AbstractVillager
                || e instanceof net.minecraft.world.entity.animal.IronGolem;
    }

    /** A projectile was shot down. */
    public static void intercepted(ServerLevel level, ShellEntity threat) {
        intercepts++;
    }

    /** Whether the fire control of the posts is working: the base is on alarm. */
    public static boolean alert(ServerLevel level) {
        return FobAlarm.on(level);
    }

    // ------------------------------------------------------------------ the fire control (every tick of a post)

    /** Called by every defence post each server tick: resupply, mending, and the gun while the alarm is on. */
    public static void control(VehicleEntity v) {
        if (!(v.level() instanceof ServerLevel sl)) return;
        Role role = Role.of(v.type);
        if (role == null) return;
        State s = STATES.computeIfAbsent(v, k -> new State());
        if (v.nation() != null) {
            nationControl(sl, v, role, s);
            return;
        }
        boolean drill = DRILL.contains(v), watch = WATCH.contains(v);
        boolean base = drill || watch || FobManager.data(sl).founded && FobPeace.inBase(sl, v.blockPosition());
        if (s.range == 0 || v.tickCount % CHECK == 0) {
            // an outpost's posts: lighter, shorter reach, always against the mercenaries (there is no alarm there)
            s.outpost = !base && Outposts.working(sl, v.blockPosition(), 0) != null;
            s.range = s.outpost ? OutpostGarrison.RANGE : role.range;
        }
        if ((base || s.outpost) && v.tickCount % CHECK == 0) {
            resupply(sl, v);
            if (!drill && !s.outpost && !alert(sl)) mend(sl, v);
        }
        if (v.gunner() != null || v.isVehicle()) {
            // someone sits at it: theirs to work
            if (v.sentryActive()) v.sentryOff();
            return;
        }
        // on alarm the posts fight the attackers (and monsters in the way); at peace they only keep the monsters off
        boolean war = drill || s.outpost || !watch && alert(sl);
        boolean monsters = de.modernarms.Config.DEFENSE_MONSTERS.get();
        if (!base && !s.outpost || !war && !monsters) {
            if (v.sentryActive()) v.sentryOff();
            s.target = null;
            return;
        }
        VehicleWeapon w = v.currentWeapon();
        if (--s.retarget <= 0 || !valid(sl, v, role, s.target, war)) {
            s.retarget = RETARGET;
            Entity keep = valid(sl, v, role, s.target, war) ? s.target : null;
            s.target = keep != null ? keep : pick(sl, v, role, war);
        }
        Entity t = s.target;
        if (!war && t == null) {
            // at peace with nothing near: the post rests, burns no diesel and keeps its gun where it was
            if (v.sentryActive()) v.sentryOff();
            return;
        }
        // power for the sensors and drives: only while working
        if (v.tickCount % 20 == 0) s.power = power(sl);
        if (!s.power) {
            if (v.sentryActive()) v.sentryOff();
            return;
        }
        if (t == null) {
            // nothing to shoot at: the gun searches its sector slowly, a little up
            s.scan += role == Role.CRAM ? 2.5f : 1f;
            float sweep = Mth.sin(s.scan * Mth.DEG_TO_RAD * 2) * 50f;
            v.sentryAim(v.getYRot() + sweep, role == Role.CRAM || role == Role.SAM ? -25f : -2f);
            v.sentryFire(false);
            v.sentryTarget = null;
            return;
        }
        Vec3 muzzle = v.muzzlePos(w);
        Vec3 aim = solution(v, w, role, t, muzzle);
        Vec3 d = aim.subtract(muzzle);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        v.sentryAim(yaw, pitch);
        v.sentryTarget = t;
        double off = Math.toDegrees(Math.acos(Mth.clamp(v.gunDirection().dot(d.normalize()), -1, 1)));
        boolean on = off < role.tolerance && v.getAmmo(w) > 0;
        v.sentryFire(on && clear(sl, v, role, muzzle, aim, t));
    }

    // ------------------------------------------------------------------ a great power's posts (nation/NationBases)

    /** A nation's posts reach this much of ours. */
    public static final double NATION_RANGE = 0.65;
    /** They look for a new target only this often (ticks), and fire in bursts: on two parts of three, off on the third. */
    public static final int NATION_RETARGET = 20, NATION_CYCLE = 60;

    /**
     * The fire control of a great power's post: weaker than ours on purpose - shorter reach, slower to pick a target,
     * firing in bursts with pauses, no close-in defence against shells. It needs no diesel and is topped up by its
     * base; it rests while its base has fallen or nobody it would fire on is about.
     */
    private static void nationControl(ServerLevel sl, VehicleEntity v, Role role, State s) {
        de.modernarms.nation.Nation n = v.nation();
        if (v.tickCount % CHECK == 0) for (VehicleWeapon w : v.type.weapons) v.setAmmo(w, w.capacity);
        var base = de.modernarms.nation.Nations.get(sl).base(n);
        if (v.gunner() != null || v.isVehicle() || base != null && de.modernarms.nation.NationSiege.defeated(base, sl.getGameTime())) {
            if (v.sentryActive()) v.sentryOff();
            return;
        }
        double range = role.range * NATION_RANGE;
        if (--s.retarget <= 0 || !nationValid(sl, v, role, n, s.target, range)) {
            s.retarget = NATION_RETARGET;
            Entity keep = nationValid(sl, v, role, n, s.target, range) ? s.target : null;
            if (keep == null) {
                keep = null;
                double best = Double.MAX_VALUE;
                Vec3 from = v.muzzlePos(v.currentWeapon());
                for (Entity e : sl.getEntities(v, v.getBoundingBox().inflate(range, role == Role.SAM ? range : 32, range),
                        e -> e instanceof VehicleEntity || e instanceof LivingEntity)) {
                    if (!nationValid(sl, v, role, n, e, range)) continue;
                    double dd = e.position().distanceToSqr(from);
                    if (dd < best) {
                        best = dd;
                        keep = e;
                    }
                }
            }
            s.target = keep;
        }
        Entity t = s.target;
        if (t == null) {
            if (v.sentryActive()) v.sentryOff();
            return;
        }
        VehicleWeapon w = v.currentWeapon();
        Vec3 muzzle = v.muzzlePos(w);
        Vec3 aim = solution(v, w, role, t, muzzle);
        Vec3 d = aim.subtract(muzzle);
        v.sentryAim((float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        v.sentryTarget = t;
        double off = Math.toDegrees(Math.acos(Mth.clamp(v.gunDirection().dot(d.normalize()), -1, 1)));
        boolean burst = (v.tickCount / (NATION_CYCLE / 3)) % 3 != 2;
        v.sentryFire(burst && off < role.tolerance && v.getAmmo(w) > 0 && nationClear(sl, v, n, muzzle, aim));
    }

    private static boolean nationValid(ServerLevel sl, VehicleEntity v, Role role, de.modernarms.nation.Nation n, @Nullable Entity e, double range) {
        if (e == null || e.isRemoved() || !e.isAlive() || !de.modernarms.nation.NationHostility.foe(sl, n, e)) return false;
        Vec3 from = v.muzzlePos(v.currentWeapon());
        Vec3 c = e.getBoundingBox().getCenter();
        if (c.distanceToSqr(from) > range * range) return false;
        boolean kind = switch (role) {
            case SAM -> e instanceof VehicleEntity t && t.type.aircraft && !t.landed();
            case AT -> e instanceof VehicleEntity t && !(t.type.aircraft && !t.landed());
            case MG -> e instanceof LivingEntity m && !(m.getVehicle() instanceof VehicleEntity mv && mv.enclosed(m))
                    || e instanceof VehicleEntity t && t.armorClass() < 0.5f;
            case CRAM -> false;
        };
        return kind && sl.clip(new SeeThroughClip(from, c, v)).getType() == HitResult.Type.MISS;
    }

    /** None of the nation's own men on the line of fire. */
    private static boolean nationClear(ServerLevel sl, VehicleEntity v, de.modernarms.nation.Nation n, Vec3 from, Vec3 to) {
        Vec3 seg = to.subtract(from);
        double len2 = seg.lengthSqr();
        for (Entity e : sl.getEntities(v, new AABB(from, to).inflate(2.5),
                e -> e instanceof de.modernarms.entity.NationSoldierEntity s && s.nation() == n)) {
            Vec3 c = e.getBoundingBox().getCenter();
            double k = len2 < 1e-6 ? 0 : Mth.clamp(c.subtract(from).dot(seg) / len2, 0, 1);
            if (c.distanceTo(from.add(seg.scale(k))) < 2) return false;
        }
        return true;
    }

    /** Where to point the gun: ahead of a moving target by the flight time, and a little high for the drop. */
    private static Vec3 solution(VehicleEntity v, VehicleWeapon w, Role role, Entity t, Vec3 muzzle) {
        Vec3 c = t.getBoundingBox().getCenter();
        if (role == Role.SAM || role == Role.AT) {
            // the missile is guided onto the target: point the launcher at it (a little above for the climb out)
            return c.add(0, role == Role.SAM ? 1.5 : 0.3, 0);
        }
        Vec3 vel = t instanceof ShellEntity ? t.getDeltaMovement() : new Vec3(t.getX() - t.xo, t.getY() - t.yo, t.getZ() - t.zo);
        double g = t instanceof ShellEntity sh ? sh.kind().gravity : 0;
        double speed = w.shell != null ? w.velocity : w.velocity * BulletEntity.VELOCITY_SCALE;
        double own = w.shell != null ? w.shell.gravity : 0.045;
        Vec3 p = c;
        double time = 0;
        for (int i = 0; i < 3; i++) {
            time = p.distanceTo(muzzle) / Math.max(0.5, speed);
            p = c.add(vel.scale(time)).add(0, -0.5 * g * time * time, 0);
        }
        return p.add(0, 0.5 * own * time * time, 0);
    }

    /** The nearest target in reach and in sight for this kind of post (the attackers first while the alarm is on). */
    @Nullable
    private static Entity pick(ServerLevel sl, VehicleEntity v, Role role, boolean war) {
        Vec3 from = v.muzzlePos(v.currentWeapon());
        double range = range(v, role);
        AABB box = v.getBoundingBox().inflate(range, role == Role.CRAM || role == Role.SAM ? range : 32, range);
        Entity best = null;
        double bestD = Double.MAX_VALUE;
        boolean bestEnemy = false;
        List<? extends Entity> found = sl.getEntities(v, box, e -> !(e instanceof PartEntity<?>)
                && (e instanceof ShellEntity || e instanceof VehicleEntity || e instanceof net.minecraft.world.entity.Mob));
        for (Entity e : found) {
            if (!valid(sl, v, role, e, war)) continue;
            boolean en = !monster(e);
            double dd = e.position().distanceToSqr(from);
            if (en && !bestEnemy || en == bestEnemy && dd < bestD) {
                best = e;
                bestD = dd;
                bestEnemy = en;
            }
        }
        return best;
    }

    /** Still a target for this post: the right kind, in reach and in sight. */
    private static boolean valid(ServerLevel sl, VehicleEntity v, Role role, @Nullable Entity e, boolean war) {
        if (e == null || e.isRemoved() || !e.isAlive()) return false;
        Vec3 from = v.muzzlePos(v.currentWeapon());
        Vec3 c = e.getBoundingBox().getCenter();
        double range = range(v, role);
        if (c.distanceToSqr(from) > range * range) return false;
        boolean beast = de.modernarms.Config.DEFENSE_MONSTERS.get() && monster(e) && (WATCH.contains(v) || DRILL.contains(v) || close(sl, e));
        boolean kind = switch (role) {
            case CRAM -> war && e instanceof ShellEntity s && s.threat() || beast && ShellEntity.airTarget(e);
            case SAM -> war && e instanceof VehicleEntity t && enemy(t) && t.type.aircraft && !t.landed()
                    || beast && ShellEntity.airTarget(e) && e instanceof LivingEntity le && le.getMaxHealth() >= BIG_MONSTER;
            case AT -> war && e instanceof VehicleEntity t && enemy(t) && !(t.type.aircraft && !t.landed())
                    || beast && !ShellEntity.airTarget(e) && e instanceof LivingEntity le && le.getMaxHealth() >= BIG_MONSTER;
            case MG -> war && (e instanceof MercenaryEntity || de.modernarms.nation.NationHostility.enemy(e)) && e instanceof LivingEntity m && m.isAlive()
                    && !(m.getVehicle() instanceof VehicleEntity mv && mv.enclosed(m))
                    || war && e instanceof VehicleEntity t && enemy(t) && t.armorClass() < 0.5f
                    || beast;
        };
        if (!kind) return false;
        if (role == Role.CRAM && e instanceof ShellEntity) return true; // the radar sees it; whether it can be hit is a matter of the burst
        var hit = sl.clip(new SeeThroughClip(from, c, v));
        return hit.getType() == HitResult.Type.MISS;
    }

    /** How far this post reaches (its kind's reach; less on an outpost). */
    public static double range(VehicleEntity v, Role role) {
        State s = STATES.get(v);
        return s == null || s.range == 0 ? role.range : s.range;
    }

    /** Nobody of ours on the line of fire (or close to the target, for explosive rounds) and no wall in the way. */
    private static boolean clear(ServerLevel sl, VehicleEntity v, Role role, Vec3 from, Vec3 to, Entity t) {
        if (!(t instanceof ShellEntity)) {
            var hit = sl.clip(new SeeThroughClip(from, t.getBoundingBox().getCenter(), v));
            if (hit.getType() != HitResult.Type.MISS) return false;
        }
        Vec3 seg = to.subtract(from);
        double len2 = seg.lengthSqr();
        double near = role == Role.MG ? 1.6 : 2.5;
        double blast = role == Role.AT ? 4.0 : 0;
        for (Entity e : sl.getEntities(v, new AABB(from, to).inflate(near + blast), FobDefense::friend)) {
            Vec3 c = e.getBoundingBox().getCenter();
            double k = len2 < 1e-6 ? 0 : Mth.clamp(c.subtract(from).dot(seg) / len2, 0, 1);
            if (c.distanceTo(from.add(seg.scale(k))) < near) return false;
            if (blast > 0 && c.distanceTo(t.position()) < blast) return false;
        }
        return true;
    }

    /** Diesel for the post while it works; true while there is some. */
    private static boolean power(ServerLevel sl) {
        if (!FobFuel.needed()) return true;
        double want = DIESEL; // one second's worth
        return FobFuel.take(sl, want) >= want * 0.5;
    }

    /** Tops the post's ammunition up out of the base's store: one supply point at a time. */
    private static void resupply(ServerLevel sl, VehicleEntity v) {
        for (VehicleWeapon w : v.type.weapons) {
            int have = v.getAmmo(w);
            if (have >= w.capacity) continue;
            if (!FobAmmo.needed()) {
                v.setAmmo(w, w.capacity);
                continue;
            }
            if (!FobAmmo.take(sl, 1)) return;
            v.setAmmo(w, Math.min(w.capacity, have + w.perPoint()));
        }
    }

    /** The engineers patch the post up once the fighting is over. */
    private static void mend(ServerLevel sl, VehicleEntity v) {
        if (v.getHealth() >= v.maxHealth() || FobRepair.engineers(sl).isEmpty()) return;
        v.setHealth(Math.min(v.maxHealth(), v.getHealth() + v.maxHealth() * MEND));
    }

    // ------------------------------------------------------------------ putting the posts up

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % CHECK != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded) return;
        place(level, false);
    }

    /**
     * Puts up the posts of the buildings that stand: a new one at once, one that was destroyed once it has been quiet
     * for a while. Returns how many were put up. Public for the tests (now: rebuild destroyed ones right away).
     */
    public static int place(ServerLevel level, boolean now) {
        FobManager.Data d = FobManager.data(level);
        FobPlan plan = FobPlan.get(level.getServer());
        long time = level.getGameTime();
        Boolean engineers = null;
        int put = 0;
        for (FobPlan.Defense df : plan.defenses) {
            if (!d.stages.contains(df.stage())) continue;
            BlockPos at = FobManager.world(level, df.pos()[0], df.pos()[1], df.pos()[2]);
            if (!level.isLoaded(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at))) continue;
            VehicleType type = type(df.type());
            if (type == null) continue;
            if (standing(level, at, type) != null) {
                MISSING.remove(df.id());
                continue;
            }
            if (d.defenses.contains(df.id()) && !now) {
                // destroyed: rebuilt once it has been quiet a while, sooner with engineers in the base
                if (alert(level)) {
                    MISSING.put(df.id(), time);
                    continue;
                }
                long since = MISSING.computeIfAbsent(df.id(), k -> time);
                if (engineers == null) engineers = !FobRepair.engineers(level).isEmpty();
                if (time - since < (engineers ? REBUILD : REBUILD * 3L)) continue;
                tell(level, Component.translatable("message.modernarms.defense.rebuilt",
                        Component.translatable("entity.modernarms." + type.id)).withStyle(ChatFormatting.GREEN));
            }
            if (spawn(level, df, type, at) != null) {
                put++;
                MISSING.remove(df.id());
                if (d.defenses.add(df.id())) d.setDirty();
            }
        }
        return put;
    }

    @Nullable
    public static VehicleType type(String id) {
        for (VehicleType t : VehicleType.values()) if (t.id.equals(id)) return t;
        return null;
    }

    /** The post of this kind on its pad, if it stands. */
    @Nullable
    public static VehicleEntity standing(ServerLevel level, BlockPos at, VehicleType type) {
        List<VehicleEntity> l = level.getEntitiesOfClass(VehicleEntity.class, new AABB(at).inflate(2.5), v -> v.type == type && v.isAlive());
        return l.isEmpty() ? null : l.get(0);
    }

    @Nullable
    private static VehicleEntity spawn(ServerLevel level, FobPlan.Defense df, VehicleType type, BlockPos at) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(level);
        if (v == null) return null;
        BlockPos o = FobManager.world(level, 0, 0, 0), dir = FobManager.world(level, df.out()[0], 0, df.out()[1]);
        float yaw = (float) Math.toDegrees(Math.atan2(-(dir.getX() - o.getX()), dir.getZ() - o.getZ()));
        v.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0f);
        v.turretYaw = v.prevTurretYaw = yaw;
        v.initNew();
        // a new post comes with a first load; after that it is topped up from the ammunition store
        for (VehicleWeapon w : type.weapons) v.setAmmo(w, w.capacity);
        level.addFreshEntity(v);
        return v;
    }

    /** For the situation table: posts standing and posts planned (of the buildings that stand). */
    public static int[] status(ServerLevel level) {
        FobManager.Data d = FobManager.data(level);
        int up = 0, all = 0;
        for (FobPlan.Defense df : FobPlan.get(level.getServer()).defenses) {
            if (!d.stages.contains(df.stage())) continue;
            all++;
            BlockPos at = FobManager.world(level, df.pos()[0], df.pos()[1], df.pos()[2]);
            VehicleType type = type(df.type());
            if (!level.isLoaded(at) || type == null || standing(level, at, type) != null) up++;
        }
        return new int[]{up, all};
    }

    private static void tell(ServerLevel level, Component c) {
        for (var p : level.players()) if (FobPeace.inBase(level, p.blockPosition())) p.displayClientMessage(c, false);
    }

    /** For tests: forget the rebuild timers. */
    public static void reset() {
        MISSING.clear();
        STATES.clear();
        DRILL.clear();
        WATCH.clear();
        intercepts = 0;
    }
}
