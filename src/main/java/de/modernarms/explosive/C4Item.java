package de.modernarms.explosive;

import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Plastic explosive: right-click sticks it to a block or a vehicle; the detonator sets it off. */
public class C4Item extends Item {
    public C4Item(Properties p) {
        super(p);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        Vec3 n = Vec3.atLowerCornerOf(ctx.getClickedFace().getNormal());
        C4Entity c = C4Entity.onBlock(ctx.getLevel(), ctx.getPlayer(), ctx.getClickLocation(), n, ctx.getClickedPos());
        ctx.getLevel().addFreshEntity(c);
        placed(ctx.getPlayer(), ctx.getItemInHand(), c);
        return InteractionResult.CONSUME;
    }

    /** Sticks a charge where the player is looking on the vehicle's hull. Returns whether it went on. */
    public static boolean stickTo(VehicleEntity v, Player p, ItemStack st) {
        // work in the hull's design space (x right, y up, z forward), where the hull is a box
        float yaw = v.getYRot();
        Vec3 eye = VehicleEntity.rotate(p.getEyePosition().subtract(v.position()), yaw);
        Vec3 dir = VehicleEntity.rotate(p.getLookAngle(), yaw);
        double w = v.type.width / 2, l = v.type.length / 2;
        AABB hull = new AABB(-w, 0, -l, w, v.type.height, l);
        Vec3 at = hull.clip(eye, eye.add(dir.scale(7))).orElse(null);
        if (at == null) {
            // not looking at the hull itself (only at the corner of its hit box): nothing goes on
            p.displayClientMessage(Component.translatable("message.modernarms.c4.aim"), true);
            return false;
        }
        double e = 1e-3;
        Vec3 n;
        if (Math.abs(at.y - hull.maxY) < e) n = new Vec3(0, 1, 0);
        else if (Math.abs(at.x + w) < e) n = new Vec3(-1, 0, 0);
        else if (Math.abs(at.x - w) < e) n = new Vec3(1, 0, 0);
        else if (Math.abs(at.z + l) < e) n = new Vec3(0, 0, -1);
        else if (Math.abs(at.z - l) < e) n = new Vec3(0, 0, 1);
        else n = new Vec3(0, 1, 0);
        C4Entity c = C4Entity.onVehicle(v, p, at, n);
        v.level().addFreshEntity(c);
        placed(p, st, c);
        return true;
    }

    private static void placed(Player p, ItemStack st, C4Entity c) {
        c.playSound(SoundEvents.SLIME_BLOCK_PLACE, 0.9f, 0.8f);
        c.level().playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.TRIPWIRE_ATTACH, SoundSource.PLAYERS, 0.6f, 1.6f);
        if (p != null) {
            if (!p.getAbilities().instabuild) st.shrink(1);
            p.displayClientMessage(Component.translatable("message.modernarms.c4.placed"), true);
        }
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.c4").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
