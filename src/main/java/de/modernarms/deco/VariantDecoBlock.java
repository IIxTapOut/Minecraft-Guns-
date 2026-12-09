package de.modernarms.deco;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Furniture with a few looks, switched with a right-click: pictogram signs (ammunition, fuel, first aid, danger,
 * no smoking, helipad, assembly point, parking) and oil drums (olive, red, blue).
 */
public class VariantDecoBlock extends DecoBlock {
    public static final IntegerProperty SIGN = IntegerProperty.create("variant", 0, 7);
    public static final IntegerProperty DRUM = IntegerProperty.create("variant", 0, 2);
    private static IntegerProperty building;
    private final IntegerProperty variant;
    private final String what;

    public static VariantDecoBlock sign(Properties p) {
        building = SIGN;
        return new VariantDecoBlock(p, SIGN, "sign", 1, 0, 14, 15, 16, 16);
    }

    public static VariantDecoBlock drum(Properties p) {
        building = DRUM;
        return new VariantDecoBlock(p, DRUM, "drum", 2, 0, 2, 14, 15, 14);
    }

    private VariantDecoBlock(Properties p, IntegerProperty v, String what, double x0, double y0, double z0, double x1, double y1, double z1) {
        super(p, x0, y0, z0, x1, y1, z1);
        this.variant = v;
        this.what = what;
        registerDefaultState(defaultBlockState().setValue(v, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(building);
    }

    public IntegerProperty variant() {
        return variant;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (!level.isClientSide) {
            int n = variant.getPossibleValues().size();
            int v = (st.getValue(variant) + 1) % n;
            level.setBlock(pos, st.setValue(variant, v), 3);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 0.6f, 1f);
            p.displayClientMessage(Component.translatable("deco.modernarms." + what + "." + v), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
