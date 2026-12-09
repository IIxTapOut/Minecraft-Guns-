package de.modernarms.ruin;

import de.modernarms.deco.DecoBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The emergency generator of an abandoned installation: started with a right-click, it coughs into life and every
 * dead lamp of the installation (within 48 blocks) comes on.
 */
public class EmergencyGeneratorBlock extends DecoBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final int REACH = 48;

    public EmergencyGeneratorBlock(Properties p) {
        super(p, 1, 0, 2, 15, 13, 14);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(LIT);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (level instanceof ServerLevel sl) {
            if (st.getValue(LIT)) {
                p.displayClientMessage(Component.translatable("message.modernarms.generator.running").withStyle(ChatFormatting.GRAY), true);
            } else {
                level.setBlock(pos, st.setValue(LIT, true), 3);
                int n = lights(sl, pos);
                level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1f, 0.5f);
                level.playSound(null, pos, SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 0.6f, 0.6f);
                p.displayClientMessage(Component.translatable("message.modernarms.generator.started", n).withStyle(ChatFormatting.YELLOW), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Switches on the dead lamps round about; returns how many came on. */
    public static int lights(ServerLevel level, BlockPos at) {
        int n = 0;
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-REACH, -REACH / 2, -REACH), at.offset(REACH, REACH / 2, REACH))) {
            if (!level.isLoaded(b)) continue;
            BlockState s = level.getBlockState(b);
            if (s.getBlock() instanceof FacilityLampBlock && !s.getValue(FacilityLampBlock.LIT)) {
                level.setBlock(b, s.setValue(FacilityLampBlock.LIT, true), 3);
                n++;
            }
        }
        return n;
    }
}
