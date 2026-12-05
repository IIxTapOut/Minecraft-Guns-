package de.modernarms.gun;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Weapon light: puts an invisible vanilla light block in the air in front of the surface the gun points at and
 * moves it along, so the spot really is lit (mobs see it too - hostile mobs won't spawn in a lit spot). Only air is
 * ever replaced, and the light is removed again as soon as it moves, the light is switched off, the gun is put away,
 * or the player leaves.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FlashlightHandler {
    private static final double RANGE = 28.0;

    private record Light(ResourceKey<Level> dim, BlockPos pos) {}

    private static final Map<UUID, Light> LIGHTS = new HashMap<>();
    private static final Map<UUID, Boolean> OFF = new HashMap<>();

    private FlashlightHandler() {}

    public static void toggle(ServerPlayer sp) {
        boolean off = !OFF.getOrDefault(sp.getUUID(), false);
        OFF.put(sp.getUUID(), off);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.3f, off ? 1.4f : 1.8f);
        if (off) remove(sp);
    }

    public static boolean isOn(ServerPlayer sp) {
        return !OFF.getOrDefault(sp.getUUID(), false);
    }

    /** Called every player tick from the gun handler. */
    public static void tick(ServerPlayer sp, ItemStack held) {
        GunStats st = GunHelper.stats(held);
        boolean active = st != null && isOn(sp) && !sp.isSpectator()
                && GunHelper.data(held).has(AttachmentType.FLASHLIGHT);
        if (!active) {
            remove(sp);
            return;
        }
        if ((sp.tickCount & 1) != 0) return;
        ServerLevel level = sp.serverLevel();
        Vec3 eye = sp.getEyePosition();
        Vec3 end = eye.add(sp.getLookAngle().scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, sp));
        BlockPos target;
        double dist;
        if (hit.getType() == HitResult.Type.BLOCK) {
            target = hit.getBlockPos().relative(hit.getDirection());
            dist = hit.getLocation().distanceTo(eye);
        } else {
            target = BlockPos.containing(end);
            dist = RANGE;
        }
        int level15 = (int) Math.round(15 - 5 * Math.min(1.0, dist / RANGE)); // dimmer far away
        Light old = LIGHTS.get(sp.getUUID());
        if (old != null && old.dim() == level.dimension() && old.pos().equals(target)) {
            BlockState cur = level.getBlockState(target);
            if (cur.is(Blocks.LIGHT) && cur.getValue(LightBlock.LEVEL) != level15) {
                level.setBlock(target, cur.setValue(LightBlock.LEVEL, level15), 3);
            }
            return;
        }
        remove(sp);
        if (!level.isLoaded(target) || !level.getBlockState(target).isAir()) return;
        level.setBlock(target, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level15), 3);
        LIGHTS.put(sp.getUUID(), new Light(level.dimension(), target));
    }

    public static void remove(ServerPlayer sp) {
        Light l = LIGHTS.remove(sp.getUUID());
        if (l == null || sp.getServer() == null) return;
        ServerLevel level = sp.getServer().getLevel(l.dim());
        clear(level, l.pos());
    }

    private static void clear(ServerLevel level, BlockPos pos) {
        if (level != null && level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.LIGHT)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            remove(sp);
            OFF.remove(sp.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) remove(sp);
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        for (Light l : LIGHTS.values()) clear(e.getServer().getLevel(l.dim()), l.pos());
        LIGHTS.clear();
    }
}
