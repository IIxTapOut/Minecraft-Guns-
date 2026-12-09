package de.modernarms.supply;

import de.modernarms.fob.Missions;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/**
 * A supply package for the airdrop mission: dropped (right-click) from an aircraft at least {@link Missions#DROP_HEIGHT}
 * blocks above the ground, it comes down under its parachute; landing with the cut-off patrol it counts.
 */
public class SupplyBundleItem extends Item {
    public SupplyBundleItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack st = p.getItemInHand(hand);
        if (!(level instanceof ServerLevel sl) || !(p instanceof ServerPlayer sp)) return InteractionResultHolder.success(st);
        if (!(p.getVehicle() instanceof VehicleEntity v) || !v.type.aircraft) {
            sp.displayClientMessage(Component.translatable("message.modernarms.bundle.aircraft").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(st);
        }
        int ground = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, v.getBlockX(), v.getBlockZ());
        if (v.getY() - ground < Missions.DROP_HEIGHT) {
            sp.displayClientMessage(Component.translatable("message.modernarms.bundle.low", Missions.DROP_HEIGHT).withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(st);
        }
        SupplyDropEntity e = ModEntities.SUPPLY_DROP.get().create(sl);
        if (e == null) return InteractionResultHolder.fail(st);
        // out of the back, below the aircraft
        e.moveTo(v.getX(), v.getY() - 3, v.getZ(), 0, 0);
        e.setMission(true);
        sl.addFreshEntity(e);
        sl.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.5f, 0.7f);
        Missions.packageDropped(sl);
        if (!p.getAbilities().instabuild) st.shrink(1);
        return InteractionResultHolder.consume(st);
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.supply_bundle", Missions.DROP_HEIGHT).withStyle(ChatFormatting.GRAY));
    }
}
