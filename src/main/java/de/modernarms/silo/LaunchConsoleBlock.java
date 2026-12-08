package de.modernarms.silo;

import com.mojang.serialization.MapCodec;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The launch console in the silo's control room: right-click opens the fire control (a map to pick the target, the
 * state of the silo, the launch); with a cruise missile in hand it loads that missile onto the stand.
 */
public class LaunchConsoleBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<LaunchConsoleBlock> CODEC = simpleCodec(LaunchConsoleBlock::new);

    public LaunchConsoleBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.CRUISE_MISSILE.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer sp) {
            SiloBlockEntity silo = SiloBlockEntity.near(level, pos);
            if (silo == null) {
                sp.displayClientMessage(Component.translatable("message.modernarms.silo.none").withStyle(ChatFormatting.RED), true);
            } else if (!silo.load()) {
                sp.displayClientMessage(Component.translatable("message.modernarms.silo.full").withStyle(ChatFormatting.YELLOW), true);
            } else {
                if (!sp.getAbilities().instabuild) stack.shrink(1);
                sp.displayClientMessage(Component.translatable("message.modernarms.silo.loaded").withStyle(ChatFormatting.GREEN), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp) SiloPayloads.open(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
