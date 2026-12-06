package de.modernarms.base;

import com.mojang.serialization.MapCodec;
import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Foot of a flag point (see {@link FlagBlockEntity}): a concrete base with the pole ({@link FlagPoleBlock}) standing
 * {@link #HEIGHT} blocks above it. Whoever holds the ground round it raises their flag.
 */
public class FlagBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<FlagBlock> CODEC = simpleCodec(FlagBlock::new);
    /** Pole segments above the base. */
    public static final int HEIGHT = 5;
    private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 4, 13), Block.box(7, 4, 7, 9, 16, 9));

    public FlagBlock(Properties p) {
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

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        for (int i = 1; i <= HEIGHT; i++) {
            BlockPos p = pos.above(i);
            if (level.isOutsideBuildHeight(p) || !level.getBlockState(p).canBeReplaced()) return null; // no room for the pole
        }
        // the cloth flies off to the placer's right, broadside on to them
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getClockWise());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide) raisePole(level, pos, state);
    }

    /** Puts up the pole segments that are missing (placed, or knocked down by a blast). */
    public static void raisePole(Level level, BlockPos pos, BlockState state) {
        for (int i = 1; i <= HEIGHT; i++) {
            BlockPos p = pos.above(i);
            BlockState have = level.getBlockState(p);
            if (have.getBlock() instanceof FlagPoleBlock) continue;
            if (!have.canBeReplaced()) return;
            level.setBlock(p, ModBlocks.FLAG_POLE.get().defaultBlockState().setValue(FlagPoleBlock.FACING, state.getValue(FACING))
                    .setValue(FlagPoleBlock.TOP, i == HEIGHT)
                    .setValue(FlagPoleBlock.CLOTH, i == 1 ? FlagPoleBlock.Cloth.NEUTRAL : FlagPoleBlock.Cloth.NONE), 3);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(state.getBlock())) {
            if (level.getBlockEntity(pos) instanceof FlagBlockEntity be) be.removed();
            for (int i = 1; i <= HEIGHT; i++) {
                BlockPos p = pos.above(i);
                if (level.getBlockState(p).getBlock() instanceof FlagPoleBlock) level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
        super.onRemove(state, level, pos, now, moved);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof FlagBlockEntity be) be.use(sl, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FlagBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlocks.FLAG_BE.get()) return null;
        return (l, p, s, be) -> FlagBlockEntity.serverTick(l, p, s, (FlagBlockEntity) be);
    }
}
