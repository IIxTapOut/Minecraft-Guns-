package de.modernarms.infantry;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModGear;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Infantry stances: lying prone, leaning round a corner, being pinned down by fire.
 * <ul>
 *   <li><b>Prone</b>: the player lies flat (the crawling pose, 0.6 blocks high): a smaller target, much steadier aim,
 *   softer recoil, a bipod braced even without crouching - but only crawling speed.</li>
 *   <li><b>Lean</b>: head and muzzle move half a block to the side (never through a wall), so a corner or a
 *   window frame covers the body while the eyes and the gun look past it.</li>
 *   <li><b>Suppression</b>: rounds cracking past close by build up an effect, up to four levels: a slower step and
 *   a shakier aim - for players, mercenaries and soldiers alike. Lying flat takes much less of it.</li>
 * </ul>
 * Prone and lean are chosen on the client, checked on the server and shown to everyone around.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Infantry {
    private Infantry() {}

    /** How far a lean moves head and muzzle sideways (blocks), and how far the view tilts. */
    public static final double LEAN_OFFSET = 0.55;
    public static final float LEAN_ROLL = 12f;
    /** Highest suppression level (amplifier) and how long one near miss keeps it up (ticks). */
    public static final int SUPPRESSION_MAX = 3;
    public static final int SUPPRESSION_TICKS = 60;
    /** Spread multipliers: lying flat; per suppression level. */
    public static final float PRONE_SPREAD = 0.55f, PRONE_SPREAD_LMG = 0.35f, SUPPRESSED_SPREAD = 0.3f;
    public static final float PRONE_RECOIL = 0.6f, MOB_CROUCH_SPREAD = 0.8f;

    /** Lean of each player (-1 left, 0 upright, 1 right), by entity id: on the server and, synced, on each client. */
    private static final Map<Integer, Integer> LEAN_SERVER = new ConcurrentHashMap<>(), LEAN_CLIENT = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ prone

    /** Lying flat on dry land (a swimmer is not prone). */
    public static boolean prone(Entity e) {
        return e.getPose() == Pose.SWIMMING && !e.isInWaterOrBubble() && !e.isPassenger();
    }

    /** Wants to lie flat, whether or not the pose has caught up yet. */
    public static boolean proneChosen(Player p) {
        return p.getForcedPose() == Pose.SWIMMING;
    }

    /** Somewhere a player can lie down: on the ground, not swimming, riding, gliding or flying. */
    public static boolean canLieDown(Player p) {
        return p.onGround() && !p.isInWaterOrBubble() && !p.isPassenger() && !p.isFallFlying() && !p.getAbilities().flying
                && !p.isSpectator() && !p.isSleeping();
    }

    /** Lie down or get up (both sides keep the forced pose so the player isn't pulled back up every tick). */
    public static void setProne(Player p, boolean on) {
        // lying down needs solid ground; staying down doesn't re-check it (the tick handler gets a faller up)
        if (on && !proneChosen(p) && !canLieDown(p)) on = false;
        p.setForcedPose(on ? Pose.SWIMMING : null);
        if (on) {
            p.setSprinting(false);
            setLean(p, 0);
        }
    }

    // ------------------------------------------------------------------ lean

    public static int lean(Player p) {
        Map<Integer, Integer> m = p.level().isClientSide ? LEAN_CLIENT : LEAN_SERVER;
        return m.getOrDefault(p.getId(), 0);
    }

    public static void setLean(Player p, int lean) {
        lean = Integer.signum(lean);
        Map<Integer, Integer> m = p.level().isClientSide ? LEAN_CLIENT : LEAN_SERVER;
        if (lean == 0) m.remove(p.getId());
        else m.put(p.getId(), lean);
    }

    /** Client: the server's word on another player's stance. */
    public static void synced(Player p, boolean prone, int lean) {
        p.setForcedPose(prone ? Pose.SWIMMING : null);
        setLean(p, lean);
    }

    /** Whether leaning is possible right now: standing or crouching on foot, not sprinting. */
    public static boolean canLean(Player p) {
        return !p.isPassenger() && !proneChosen(p) && !p.isSprinting() && !p.isSwimming() && !p.isFallFlying();
    }

    /**
     * Sideways shift of head and muzzle for a lean of {@code amount} (-1..1): along the player's right, cut short a
     * little before any block in the way, so nobody leans their head through a wall.
     */
    public static Vec3 leanOffset(Player p, float amount) {
        if (amount == 0f) return Vec3.ZERO;
        Vec3 eye = new Vec3(p.getX(), p.getEyeY(), p.getZ());
        float yaw = p.getYRot() * ((float) Math.PI / 180f);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 want = right.scale(LEAN_OFFSET * amount);
        HitResult hit = p.level().clip(new ClipContext(eye, eye.add(want.scale(1 + 0.25 / LEAN_OFFSET)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) return want;
        double room = Math.max(0, hit.getLocation().distanceTo(eye) - 0.25);
        return want.normalize().scale(Math.min(room, want.length()));
    }

    /** Where shots leave from: the eyes, moved over by the lean. */
    public static Vec3 eye(Player p) {
        int lean = lean(p);
        return lean == 0 ? p.getEyePosition() : p.getEyePosition().add(leanOffset(p, lean));
    }

    // ------------------------------------------------------------------ suppression

    public static Holder<MobEffect> suppressedEffect() {
        return ModGear.SUPPRESSED;
    }

    /** Suppression level 0..{@link #SUPPRESSION_MAX}, or -1 when not suppressed. */
    public static int suppression(LivingEntity e) {
        MobEffectInstance i = e.getEffect(ModGear.SUPPRESSED);
        return i == null ? -1 : i.getAmplifier();
    }

    /**
     * A round cracked past at {@code miss} blocks: within a metre and a half it raises the level by one, further out it
     * only keeps the current level up. Someone lying flat only takes the really close ones.
     */
    public static void suppress(LivingEntity e, double miss, Entity source) {
        boolean flat = prone(e);
        if (flat && miss > 1.2) return;
        int now = suppression(e);
        int level = miss < 1.5 && !flat ? Math.min(SUPPRESSION_MAX, now + 1) : Math.max(0, now);
        e.addEffect(new MobEffectInstance(ModGear.SUPPRESSED, SUPPRESSION_TICKS + level * 10, level, false, false, true), source);
        returnFire(e, source);
    }

    /**
     * A fighter shot at turns on the shooter - unless it is busy with a target it can see. Creative and spectating
     * players, and anyone on its own side, are left alone.
     */
    static void returnFire(LivingEntity e, Entity source) {
        if (!(e instanceof net.minecraft.world.entity.Mob m) || !(e instanceof de.modernarms.entity.ArmedMob)) return;
        if (!(source instanceof LivingEntity shooter) || !shooter.isAlive() || shooter == m || m.isAlliedTo(shooter)) return;
        if (shooter instanceof Player p && (p.isCreative() || p.isSpectator())) return;
        LivingEntity cur = m.getTarget();
        if (cur == shooter || (cur != null && cur.isAlive() && m.getSensing().hasLineOfSight(cur))) return;
        if (!m.canAttack(shooter)) return;
        m.setTarget(shooter);
    }

    /** Multiplier on the spread cone: steadier lying flat, shakier when pinned down. */
    public static float spreadFactor(LivingEntity e, boolean lmg) {
        float f = 1f;
        if (prone(e)) f *= lmg ? PRONE_SPREAD_LMG : PRONE_SPREAD;
        // players' crouch is counted with the gun's own numbers; a mob keeping low steadies too
        if (!(e instanceof Player) && e.getPose() == Pose.CROUCHING) f *= MOB_CROUCH_SPREAD;
        int s = suppression(e);
        if (s >= 0) f *= 1f + SUPPRESSED_SPREAD * (s + 1);
        return f;
    }

    public static float recoilFactor(LivingEntity e) {
        return prone(e) ? PRONE_RECOIL : 1f;
    }

    // ------------------------------------------------------------------ server side

    /** Client -> server: the stance the player has chosen. */
    public static void request(ServerPlayer sp, boolean prone, int lean) {
        boolean wasProne = proneChosen(sp);
        int wasLean = lean(sp);
        setProne(sp, prone);
        setLean(sp, proneChosen(sp) || !canLean(sp) ? 0 : lean);
        if (proneChosen(sp) != wasProne || lean(sp) != wasLean || proneChosen(sp) != prone) broadcast(sp);
    }

    static void broadcast(ServerPlayer sp) {
        var msg = new StanceSyncPayload(sp.getId(), proneChosen(sp), (byte) lean(sp));
        de.modernarms.network.ModNetwork.sendTo(sp, msg);
        for (ServerPlayer other : sp.serverLevel().getChunkSource().chunkMap.getPlayers(sp.chunkPosition(), false))
            if (other != sp && other.distanceToSqr(sp) < 128 * 128) de.modernarms.network.ModNetwork.sendTo(other, msg);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        boolean changed = false;
        // a swim, a vehicle, a fall off a ledge or the elytra gets you up
        if (proneChosen(sp) && !sp.isSpectator() && (sp.isInWaterOrBubble() || sp.isPassenger() || sp.isFallFlying()
                || sp.getAbilities().flying || sp.fallDistance > 1.5f)) {
            setProne(sp, false);
            changed = true;
        }
        if (lean(sp) != 0 && !canLean(sp)) {
            setLean(sp, 0);
            changed = true;
        }
        if (changed) broadcast(sp);
    }

    /** Someone comes into view: tell them how this player stands. */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer watcher
                && (proneChosen(target) || lean(target) != 0))
            de.modernarms.network.ModNetwork.sendTo(watcher, new StanceSyncPayload(target.getId(), proneChosen(target), (byte) lean(target)));
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        LEAN_SERVER.remove(e.getEntity().getId());
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            setProne(sp, false);
            setLean(sp, 0);
            broadcast(sp);
        }
    }

    /** Client world left: forget everybody's lean. */
    public static void clearClient() {
        LEAN_CLIENT.clear();
    }
}
