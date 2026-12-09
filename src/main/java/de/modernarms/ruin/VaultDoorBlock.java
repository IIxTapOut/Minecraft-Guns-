package de.modernarms.ruin;

import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * The steel door of a vault in an abandoned installation: no tool gets through it, no explosion. A keycard from the
 * installation's offices opens it: the whole door (every vault door block joined to this one) swings away.
 */
public class VaultDoorBlock extends Block {
    public VaultDoorBlock(Properties p) {
        super(p);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState st, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (!held.is(ModItems.KEYCARD.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel sl && p instanceof ServerPlayer sp) {
            int n = open(sl, pos);
            if (!sp.getAbilities().instabuild) held.shrink(1);
            Ruins.vaultOpened(sl, sp, pos, n);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (!level.isClientSide) {
            p.displayClientMessage(Component.translatable("message.modernarms.vault.locked").withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 0.5f);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Takes away the whole door (joined vault door blocks, at most 64); returns how many. */
    public static int open(ServerLevel level, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(from);
        Block door = level.getBlockState(from).getBlock();
        while (!todo.isEmpty() && seen.size() < 64) {
            BlockPos p = todo.poll();
            if (!seen.add(p) || !level.getBlockState(p).is(door)) {
                if (!level.getBlockState(p).is(door)) seen.remove(p);
                continue;
            }
            for (Direction d : Direction.values()) todo.add(p.relative(d));
        }
        for (BlockPos p : seen) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            level.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.01);
        }
        level.playSound(null, from, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.4f, 0.45f);
        level.playSound(null, from, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.0f, 0.5f);
        return seen.size();
    }
}
