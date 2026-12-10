package de.modernarms.gear;

import de.modernarms.ModernArms;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Optional;

/** Server side of the gear: night vision, the ghillie suit's camouflage and target marking with binoculars. */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class GearEvents {
    /** Night vision from the goggles (kept above vanilla's flicker threshold of 10 s). */
    private static final int NVG_TICKS = 400;
    public static final int MARK_TICKS = 600;
    public static final String MARK_TAG = "modernarms_mark";

    private GearEvents() {}

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        Player p = e.getEntity();
        if (p.level().isClientSide || p.tickCount % 10 != 0) return;
        MobEffectInstance cur = p.getEffect(MobEffects.NIGHT_VISION);
        boolean ours = cur != null && isGoggleEffect(cur);
        if (Gear.nvgOn(p)) {
            if (cur == null || (ours && cur.getDuration() < NVG_TICKS - 40))
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NVG_TICKS, 0, true, false, false));
        } else if (ours) {
            p.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    /** The goggles' own effect, not a potion the player drank. */
    private static boolean isGoggleEffect(MobEffectInstance i) {
        return i.isAmbient() && !i.isVisible() && !i.showIcon() && i.getDuration() <= NVG_TICKS;
    }

    @SubscribeEvent
    public static void visibility(LivingEvent.LivingVisibilityEvent e) {
        double v = Gear.ghillieVisibility(e.getEntity());
        if (v < 1.0) e.modifyVisibility(v);
    }

    public static void toggleNvg(ServerPlayer sp) {
        if (!Gear.toggleNvg(sp)) {
            sp.displayClientMessage(Component.translatable("message.modernarms.nvg.none"), true);
            return;
        }
        boolean on = Gear.nvgOn(sp);
        sp.displayClientMessage(Component.translatable(on ? "message.modernarms.nvg.on" : "message.modernarms.nvg.off"), true);
        sp.level().playSound(null, sp.getX(), sp.getEyeY(), sp.getZ(), on ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN,
                SoundSource.PLAYERS, 0.35f, 1.6f);
        MobEffectInstance cur = sp.getEffect(MobEffects.NIGHT_VISION);
        if (on && cur == null) sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NVG_TICKS, 0, true, false, false));
        else if (!on && cur != null && isGoggleEffect(cur)) sp.removeEffect(MobEffects.NIGHT_VISION);
    }

    /**
     * Binoculars: whatever is under the crosshair (a mob up to 320 blocks away, or the ground) is marked. A marked mob
     * glows for 30 s; the point is remembered for later fire missions.
     */
    public static void mark(ServerPlayer sp) {
        if (!BinocularsItem.using(sp)) return;
        markFrom(sp, BinocularsItem.RANGE);
    }

    /** Marks what the player looks at (binoculars, a helicopter gunner's sight). */
    public static void markFrom(ServerPlayer sp, double range) {
        markFrom(sp, sp.getEyePosition(), sp.getLookAngle(), range);
    }

    /** Marks what is seen from eye along look (a drone's camera); returns the marked point, or null. */
    public static Vec3 markFrom(ServerPlayer sp, Vec3 eye, Vec3 look, double range) {
        Vec3 end = eye.add(look.scale(range));
        var block = sp.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        LivingEntity target = null;
        double best = Double.MAX_VALUE;
        for (Entity en : sp.level().getEntities(sp, new AABB(eye, end).inflate(1.0), en -> en instanceof LivingEntity && en.isAlive() && en.getRootVehicle() != sp.getRootVehicle())) {
            Optional<Vec3> hit = en.getBoundingBox().inflate(0.4).clip(eye, end);
            if (hit.isEmpty()) continue;
            double d = eye.distanceToSqr(hit.get());
            if (d < best) {
                best = d;
                target = (LivingEntity) en;
            }
        }
        Vec3 point = target != null ? target.position() : block.getType() != HitResult.Type.MISS ? block.getLocation() : null;
        if (point == null) {
            sp.displayClientMessage(Component.translatable("message.modernarms.mark.nothing"), true);
            return null;
        }
        int dist = (int) Math.round(eye.distanceTo(point));
        CompoundTag t = new CompoundTag();
        t.putDouble("x", point.x);
        t.putDouble("y", point.y);
        t.putDouble("z", point.z);
        t.putLong("time", sp.level().getGameTime());
        sp.getPersistentData().put(MARK_TAG, t);
        if (target != null) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS, 0, false, false, false));
            sp.displayClientMessage(Component.translatable("message.modernarms.mark.target", target.getDisplayName(), dist), true);
        } else {
            sp.displayClientMessage(Component.translatable("message.modernarms.mark.point", dist), true);
        }
        sp.level().playSound(null, sp.getX(), sp.getEyeY(), sp.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4f, 1.8f);
        de.modernarms.fob.Missions.marked(sp.serverLevel(), sp, point);
        de.modernarms.nation.NationRecon.observed(sp.serverLevel(), sp, point);
        return point;
    }
}
