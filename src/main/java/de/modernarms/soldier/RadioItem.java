package de.modernarms.soldier;

import de.modernarms.entity.SoldierEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehiclePart;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Field radio: gives orders to the soldiers in range. Sneak + use picks the order, use gives it.
 * Follow me, hold where you are, advance to the spot I look at, attack what I look at, mount up in the vehicle I look
 * at (or sit in), dismount.
 */
public class RadioItem extends Item {
    public enum Command { FOLLOW, HOLD, ADVANCE, ATTACK, MOUNT, DISMOUNT;
        public String key() {
            return "radio.modernarms.order." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Soldiers further away than this do not hear the radio. */
    public static final double RANGE = 128;
    public static final double POINT_RANGE = 160;

    public RadioItem(Properties p) {
        super(p);
    }

    public static Command command(ItemStack st) {
        CustomData d = st.get(DataComponents.CUSTOM_DATA);
        int i = d == null ? 0 : d.copyTag().getInt("Order");
        Command[] all = Command.values();
        return all[Math.floorMod(i, all.length)];
    }

    public static void setCommand(ItemStack st, Command c) {
        CompoundTag t = st.has(DataComponents.CUSTOM_DATA) ? st.get(DataComponents.CUSTOM_DATA).copyTag() : new CompoundTag();
        t.putInt("Order", c.ordinal());
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.success(st);
        if (player.isSecondaryUseActive()) {
            Command next = Command.values()[(command(st).ordinal() + 1) % Command.values().length];
            setCommand(st, next);
            sp.displayClientMessage(Component.translatable("message.modernarms.radio.mode", Component.translatable(next.key())), true);
            level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4f, 1.6f);
        } else {
            give(sp, command(st));
            player.getCooldowns().addCooldown(this, 8);
        }
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    /** Sends the order to every soldier of the player's within radio range. Returns how many heard it. */
    public static int give(ServerPlayer sp, Command c) {
        List<SoldierEntity> squad = SoldierEntity.squad(sp).stream().filter(s -> s.distanceToSqr(sp) < RANGE * RANGE)
                .sorted(Comparator.comparingDouble(s -> s.distanceToSqr(sp))).toList();
        if (squad.isEmpty()) {
            sp.displayClientMessage(Component.translatable("message.modernarms.radio.nobody"), true);
            return 0;
        }
        Component extra = Component.empty();
        switch (c) {
            case FOLLOW -> squad.forEach(SoldierEntity::orderFollow);
            case HOLD -> squad.forEach(s -> s.orderHold(s.position()));
            case ADVANCE -> {
                Vec3 at = lookPoint(sp);
                if (at == null) {
                    sp.displayClientMessage(Component.translatable("message.modernarms.radio.no_point"), true);
                    return 0;
                }
                // a loose ring around the spot, the first ones closest
                for (int i = 0; i < squad.size(); i++) {
                    double a = i * 2.4, r = i == 0 ? 0 : 1.6 + i * 0.25;
                    squad.get(i).orderHold(at.add(Math.cos(a) * r, 0, Math.sin(a) * r));
                }
                sp.serverLevel().sendParticles(sp, ParticleTypes.HAPPY_VILLAGER, true, at.x, at.y + 0.3, at.z, 12, 0.6, 0.2, 0.6, 0);
                extra = Component.literal(" · " + Math.round(at.distanceTo(sp.position())) + " m");
            }
            case ATTACK -> {
                LivingEntity t = lookEntity(sp, LivingEntity.class, POINT_RANGE);
                if (t == null || SoldierEntity.allied(squad.get(0), t)) {
                    sp.displayClientMessage(Component.translatable("message.modernarms.radio.no_target"), true);
                    return 0;
                }
                squad.forEach(s -> s.orderAttack(t));
                t.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, false));
                extra = Component.literal(" · ").append(t.getDisplayName());
            }
            case MOUNT -> {
                VehicleEntity v = sp.getVehicle() instanceof VehicleEntity own ? own : lookEntity(sp, VehicleEntity.class, 32);
                if (v == null) {
                    sp.displayClientMessage(Component.translatable("message.modernarms.radio.no_vehicle"), true);
                    return 0;
                }
                int seats = v.type.seats.size() - v.getPassengers().size();
                int sent = 0;
                for (SoldierEntity s : squad) {
                    if (s.getVehicle() == v || sent >= seats) continue;
                    if (s.isPassenger()) s.orderDismount();
                    s.orderBoard(v);
                    sent++;
                }
                extra = Component.literal(" · ").append(v.getName());
            }
            case DISMOUNT -> squad.forEach(SoldierEntity::orderDismount);
        }
        sp.displayClientMessage(Component.translatable("message.modernarms.radio.sent", Component.translatable(c.key()), squad.size()).append(extra), true);
        sp.level().playSound(null, sp.getX(), sp.getEyeY(), sp.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, 0.6f);
        SoldierEntity first = squad.get(0);
        sp.level().playSound(null, first.getX(), first.getEyeY(), first.getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.7f, 0.65f);
        return squad.size();
    }

    @Nullable
    public static Vec3 lookPoint(Player p) {
        Vec3 eye = p.getEyePosition();
        var hit = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(POINT_RANGE)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    /** The nearest entity of the given kind under the crosshair (vehicle hitboxes count for their vehicle). */
    @Nullable
    public static <T extends Entity> T lookEntity(Player p, Class<T> kind, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        var block = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        T best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : p.level().getEntities(p, new AABB(eye, end).inflate(2.0), e -> e.isAlive() && e.getRootVehicle() != p.getRootVehicle())) {
            Entity t = e instanceof VehiclePart part ? part.getParent() : e;
            if (!kind.isInstance(t)) continue;
            Optional<Vec3> hit = e.getBoundingBox().inflate(0.4).clip(eye, end);
            if (hit.isEmpty()) continue;
            double d = eye.distanceToSqr(hit.get());
            if (d < bestD) {
                bestD = d;
                best = kind.cast(t);
            }
        }
        return best;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.radio.order", Component.translatable(command(st).key())).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("tooltip.modernarms.radio.help").withStyle(ChatFormatting.GRAY));
    }
}
