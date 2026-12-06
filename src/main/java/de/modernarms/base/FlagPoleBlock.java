package de.modernarms.base;

import com.mojang.serialization.MapCodec;
import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** A segment of a flag pole, perhaps with the flag on it; put up and taken down with its {@link FlagBlock}. */
public class FlagPoleBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<FlagPoleBlock> CODEC = simpleCodec(FlagPoleBlock::new);
    public static final EnumProperty<Cloth> CLOTH = EnumProperty.create("cloth", Cloth.class);
    public static final BooleanProperty TOP = BooleanProperty.create("top");
    private static final VoxelShape SHAPE = Block.box(7, 0, 7, 9, 16, 9);

    /** Which flag flies on this segment. */
    public enum Cloth implements StringRepresentable {
        NONE, NEUTRAL, PLAYERS, MERCENARIES;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public FlagPoleBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(CLOTH, Cloth.NONE).setValue(TOP, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, CLOTH, TOP);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    /** The foot of the pole this segment belongs to, if it still stands. */
    @Nullable
    static BlockPos foot(BlockGetter level, BlockPos pos) {
        for (int i = 1; i <= FlagBlock.HEIGHT; i++) {
            BlockState s = level.getBlockState(pos.below(i));
            if (s.getBlock() instanceof FlagBlock) return pos.below(i);
            if (!(s.getBlock() instanceof FlagPoleBlock)) return null;
        }
        return null;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // taking the pole down takes the whole flag point
        BlockPos f = foot(level, pos);
        if (!level.isClientSide && f != null) level.destroyBlock(f, !player.getAbilities().instabuild, player);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos f = foot(level, pos);
        if (f != null && level instanceof ServerLevel sl && level.getBlockEntity(f) instanceof FlagBlockEntity be) be.use(sl, player);
        return f == null ? InteractionResult.PASS : InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(ModBlocks.FLAG.get());
    }
}
