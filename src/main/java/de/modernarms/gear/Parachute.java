package de.modernarms.gear;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModItems;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * A round parachute: opened in mid-air it brakes the fall to about 5 m/s and glides the way its wearer looks (a
 * player can hold back to slow down). It closes on landing, in water or on mounting anything; a player's parachute
 * then loses a point of durability. Soldiers that leave an aircraft in flight open theirs by themselves.
 *
 * <p>The state lives in each side's own entity object (persistent data), so the client and server copies of an
 * entity in single player never share it. A player's own client runs the physics for its player; the server keeps
 * resetting the fall distance and decides when the canopy closes.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Parachute {
    private Parachute() {}

    private static final String OPEN = "ModernArmsChute", READY = "ModernArmsChuteReady";
    /** Steady descent (blocks per tick before gravity), glide speeds. */
    public static final double SINK = 0.17, GLIDE = 0.30, GLIDE_SLOW = 0.10, GLIDE_MOB = 0.12;

    public static boolean isOpen(Entity e) {
        return e.getPersistentData().getBoolean(OPEN);
    }

    /** Sets the state on this side only (the client copy, from a sync or the local player's own input). */
    public static void setLocal(Entity e, boolean open) {
        if (open) e.getPersistentData().putBoolean(OPEN, true);
        else e.getPersistentData().remove(OPEN);
    }

    /** Whether the entity is in the air, falling, and free to open a canopy. */
    public static boolean canOpen(LivingEntity e) {
        return !isOpen(e) && !e.onGround() && !e.isInWaterOrBubble() && !e.isPassenger() && !e.isFallFlying()
                && !(e instanceof Player p && p.getAbilities().flying) && e.getDeltaMovement().y < -0.05;
    }

    /** The parachute a player carries (anywhere in the inventory), or empty. */
    public static ItemStack carried(Player p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(ModItems.PARACHUTE.get())) return inv.getItem(i);
        return ItemStack.EMPTY;
    }

    /** Server: opens the canopy and tells everyone who sees the entity. */
    public static void open(LivingEntity e) {
        if (e.level().isClientSide) {
            setLocal(e, true);
            return;
        }
        setLocal(e, true);
        e.getPersistentData().remove(READY);
        e.fallDistance = 0;
        e.level().playSound(null, e.getX(), e.getY() + 2, e.getZ(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.2f, 0.6f);
        e.level().playSound(null, e.getX(), e.getY() + 2, e.getZ(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.25f, 1.8f);
        broadcast(e, new Sync(e.getId(), true));
    }

    private static void close(LivingEntity e) {
        setLocal(e, false);
        e.fallDistance = 0;
        e.level().playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.WOOL_BREAK, SoundSource.PLAYERS, 0.8f, 0.7f);
        if (e instanceof Player p && !p.getAbilities().instabuild) {
            ItemStack chute = carried(p);
            if (!chute.isEmpty()) chute.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        }
        broadcast(e, new Sync(e.getId(), false));
    }

    private static boolean landed(LivingEntity e) {
        return e.onGround() || e.isInWaterOrBubble() || e.isPassenger() || e.isFallFlying() || !e.isAlive()
                || e instanceof Player p && p.getAbilities().flying;
    }

    /**
     * The glide, applied before the entity moves this tick: the fall is braked smoothly (a hard jolt would feel
     * wrong), the horizontal speed drifts towards where it looks.
     */
    public static void glide(LivingEntity e, double speed) {
        Vec3 v = e.getDeltaMovement();
        double vy = v.y < -SINK ? Math.max(-SINK, v.y * 0.72) : v.y;
        float yaw = (e instanceof Mob ? e.yBodyRot : e.getYRot()) * net.minecraft.util.Mth.DEG_TO_RAD;
        double fx = -net.minecraft.util.Mth.sin(yaw) * speed, fz = net.minecraft.util.Mth.cos(yaw) * speed;
        e.setDeltaMovement(v.x + (fx - v.x) * 0.12, vy, v.z + (fz - v.z) * 0.12);
        e.fallDistance = 0;
    }

    /** A player's speed: forward input glides faster, holding back or sneaking slows down. */
    public static double playerSpeed(Player p) {
        return p.isShiftKeyDown() || p.zza < 0 ? GLIDE_SLOW : p.zza > 0 ? GLIDE : GLIDE * 0.6;
    }

    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Pre e) {
        Player p = e.getEntity();
        if (!isOpen(p)) return;
        // the local player's client moves it; other players' copies only show the canopy (the server side is in
        // entityTick, which also runs for players that have no client behind them)
        if (p.level().isClientSide && p.isLocalPlayer()) {
            if (landed(p)) setLocal(p, false);
            else glide(p, playerSpeed(p));
        }
    }

    @SubscribeEvent
    public static void entityTick(EntityTickEvent.Pre e) {
        if (e.getEntity().level().isClientSide) return;
        if (e.getEntity() instanceof Player p) {
            if (isOpen(p)) {
                if (landed(p)) close(p);
                else p.fallDistance = 0;
            }
            return;
        }
        if (!(e.getEntity() instanceof Mob m)) return;
        var data = m.getPersistentData();
        if (data.getBoolean(READY) && !isOpen(m)) {
            if (m.onGround() || m.isInWaterOrBubble()) data.remove(READY);
            else if (m.fallDistance > 2.5f) open(m);
            return;
        }
        if (!isOpen(m)) return;
        if (landed(m)) close(m);
        else glide(m, GLIDE_MOB);
    }

    /** This mob leaves on a rope, not under a canopy. */
    public static void disarm(Mob m) {
        m.getPersistentData().remove(READY);
    }

    /** Soldiers and mercenaries that leave an aircraft in flight pull their ripcord after a short drop. */
    @SubscribeEvent
    public static void dismount(EntityMountEvent e) {
        if (!e.isDismounting() || e.getLevel().isClientSide || !(e.getEntityMounting() instanceof Mob m)) return;
        if (!(e.getEntityBeingMounted() instanceof de.modernarms.vehicle.VehicleEntity v) || !v.type.aircraft || v.landed()) return;
        if (m instanceof de.modernarms.entity.SoldierEntity || m instanceof de.modernarms.entity.MercenaryEntity)
            m.getPersistentData().putBoolean(READY, true);
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof LivingEntity le && isOpen(le) && e.getEntity() instanceof ServerPlayer watcher)
            de.modernarms.network.ModNetwork.sendTo(watcher, new Sync(le.getId(), true));
    }

    /** To everyone near enough to see the entity (and the entity itself), if their client speaks our channel. */
    private static void broadcast(Entity e, Sync msg) {
        if (!(e.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        for (ServerPlayer sp : sl.players())
            if (sp == e || sp.distanceToSqr(e) < 192 * 192) de.modernarms.network.ModNetwork.sendTo(sp, msg);
    }

    /** Client -> server: the player pressed jump in mid-air with a parachute on them. */
    public static void requestOpen(ServerPlayer sp) {
        if (!carried(sp).isEmpty() && !sp.onGround() && !sp.isPassenger() && !isOpen(sp)
                && !sp.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) open(sp);
    }

    /** Server -> client: someone's canopy opened or closed. */
    public record Sync(int entity, boolean open) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ModernArms.id("parachute_sync"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::entity, ByteBufCodecs.BOOL, Sync::open, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client -> server: open my parachute. */
    public record Request() implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ModernArms.id("parachute_open"));
        public static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.unit(new Request());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
