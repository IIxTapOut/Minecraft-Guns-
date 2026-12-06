package de.modernarms.vehicle;

import de.modernarms.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** A vehicle in item form: placed on the ground with right click, picked up again by sneaking with an empty hand. */
public class VehicleItem extends Item {
    public final VehicleType type;

    public VehicleItem(Properties p, VehicleType type) {
        super(p);
        this.type = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        BlockPos pos = ctx.getClickedPos();
        Vec3 at = ctx.getClickLocation();
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) at = new Vec3(at.x, Math.max(at.y, pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos).max(net.minecraft.core.Direction.Axis.Y)), at.z);
        // boats and amphibians aimed at water float on it instead of landing on the bottom
        Vec3 water = player != null ? waterSpot(level, player) : null;
        if (water != null && water.distanceToSqr(player.getEyePosition()) < at.distanceToSqr(player.getEyePosition()) + 1) at = water;
        return place(level, player, ctx.getItemInHand(), at);
    }

    /** Aimed at open water out of reach of any block: boats are put on the water. */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        Vec3 water = waterSpot(level, player);
        if (water == null) return net.minecraft.world.InteractionResultHolder.pass(st);
        InteractionResult r = place(level, player, st, water);
        return new net.minecraft.world.InteractionResultHolder<>(r, st);
    }

    /** Where a floating vehicle would sit on the water the player looks at (null: not looking at water, or it sinks). */
    private Vec3 waterSpot(Level level, Player player) {
        if (type.draft <= 0) return null;
        net.minecraft.world.phys.BlockHitResult hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        BlockPos p = hit.getBlockPos();
        if (!level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER)) return null;
        while (level.getFluidState(p.above()).is(net.minecraft.tags.FluidTags.WATER)) p = p.above();
        double surface = p.getY() + level.getFluidState(p).getHeight(level, p);
        return new Vec3(hit.getLocation().x, surface - type.draft, hit.getLocation().z);
    }

    private InteractionResult place(Level level, Player player, ItemStack st, Vec3 at) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(level);
        if (v == null) return InteractionResult.FAIL;
        float yaw = player != null ? player.getYRot() : 0f;
        v.moveTo(at.x, at.y, at.z, yaw, 0f);
        v.turretYaw = v.prevTurretYaw = yaw;
        if (!level.noCollision(v, v.fullBounds().deflate(0.1))) {
            if (player != null) player.displayClientMessage(Component.translatable("message.modernarms.vehicle.no_space"), true);
            return InteractionResult.FAIL;
        }
        CustomData data = st.get(DataComponents.CUSTOM_DATA);
        CompoundTag saved = data == null ? null : data.copyTag().getCompound(VehicleEntity.ITEM_TAG);
        if (saved != null && !saved.isEmpty()) v.loadState(saved);
        else v.initNew();
        level.addFreshEntity(v);
        level.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.ANVIL_PLACE, SoundSource.NEUTRAL, 0.5f, 0.6f);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, v.position());
        if (player == null || !player.getAbilities().instabuild) st.shrink(1);
        if (level instanceof ServerLevel) return InteractionResult.CONSUME;
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        CustomData data = st.get(DataComponents.CUSTOM_DATA);
        CompoundTag t = data == null ? new CompoundTag() : data.copyTag().getCompound(VehicleEntity.ITEM_TAG);
        int upg = t.getInt("Upgrades");
        float max = type.maxHealth, cls = type.armorClass;
        for (VehicleUpgrade u : VehicleUpgrade.values()) {
            if (u.type == type && (upg & u.bit()) != 0) {
                max += u.extraHealth;
                cls = Math.max(cls, u.armorClass);
            }
        }
        float hp = t.contains("Health") ? t.getFloat("Health") : max;
        float fuel = t.contains("Fuel") ? t.getFloat("Fuel") : Math.min(10f, type.fuelCapacity);
        tip.add(Component.translatable("tooltip.modernarms.vehicle.stats", Math.round(max),
                Component.translatable("armor_class.modernarms." + armorClassName(cls))).withStyle(ChatFormatting.GRAY));
        if (type.emplacement) {
            tip.add(Component.translatable("tooltip.modernarms.emplacement." + type.id).withStyle(ChatFormatting.GRAY));
            tip.add(Component.translatable("tooltip.modernarms.emplacement.state", Math.round(100 * hp / max)).withStyle(ChatFormatting.GRAY));
        } else {
            tip.add(Component.translatable("tooltip.modernarms.vehicle.state", Math.round(100 * hp / max), Math.round(fuel))
                    .withStyle(ChatFormatting.GRAY));
        }
        for (VehicleUpgrade u : VehicleUpgrade.values()) {
            if (u.type == type && (upg & u.bit()) != 0) {
                tip.add(Component.literal("+ ").append(Component.translatable(u.item().getDescriptionId())).withStyle(ChatFormatting.DARK_GREEN));
            }
        }
        tip.add(Component.translatable("tooltip.modernarms.vehicle.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static String armorClassName(float cls) {
        return cls >= 1.1f ? "heavy" : cls >= 0.8f ? "medium" : cls >= 0.5f ? "light" : "none";
    }
}
