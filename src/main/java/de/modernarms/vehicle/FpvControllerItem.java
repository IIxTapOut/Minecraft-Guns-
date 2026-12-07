package de.modernarms.vehicle;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Handheld controller for the FPV drone. Right-click: take over the drone paired with you (anywhere within radio
 * range), or pair the nearest free one standing close by. While flying, the pilot stands still and sees through the
 * drone's camera; putting the controller away, getting hurt or the drone flying out of range breaks the link, and the
 * drone then lands by itself.
 */
public class FpvControllerItem extends Item {
    /** How close a new drone has to be to pair with the controller. */
    public static final double PAIR_RANGE = 16;

    public FpvControllerItem(Properties p) {
        super(p);
    }

    /** The player holds a controller in either hand. */
    public static boolean holds(Player p) {
        return p.getMainHandItem().getItem() instanceof FpvControllerItem || p.getOffhandItem().getItem() instanceof FpvControllerItem;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) connect(sp);
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    /** Finds the player's drone (or pairs the nearest free one) and hands it to them. */
    public static boolean connect(ServerPlayer p) {
        if (p.isPassenger()) {
            p.displayClientMessage(Component.translatable("message.modernarms.fpv.dismount"), true);
            return false;
        }
        VehicleEntity drone = pairedDrone(p);
        if (drone == null) {
            double best = PAIR_RANGE * PAIR_RANGE;
            for (VehicleEntity v : p.level().getEntitiesOfClass(VehicleEntity.class, p.getBoundingBox().inflate(PAIR_RANGE),
                    v -> v.type.handheld && !v.isRemoved() && (v.fpvPilot == null || p.getServer().getPlayerList().getPlayer(v.fpvPilot) == null))) {
                double d = v.distanceToSqr(p);
                if (d < best) {
                    best = d;
                    drone = v;
                }
            }
            if (drone == null) {
                p.displayClientMessage(Component.translatable("message.modernarms.fpv.none", (int) PAIR_RANGE), true);
                return false;
            }
            drone.fpvPilot = p.getUUID();
            p.displayClientMessage(Component.translatable("message.modernarms.drone.paired"), true);
        }
        if (drone.getFuel() <= 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.fpv.empty"), true);
            return false;
        }
        drone.connect(p, null);
        return true;
    }

    /** The drone paired with this player, if it is within radio range. */
    public static VehicleEntity pairedDrone(ServerPlayer p) {
        for (VehicleEntity v : p.level().getEntitiesOfClass(VehicleEntity.class, p.getBoundingBox().inflate(VehicleEntity.FPV_LOST),
                v -> v.type.handheld && p.getUUID().equals(v.fpvPilot) && !v.isRemoved())) return v;
        return null;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.fpv_controller").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
