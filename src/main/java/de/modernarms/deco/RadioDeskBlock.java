package de.modernarms.deco;

import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A radio set on a desk: right-click and it crackles (radio traffic) - and the line to the great powers opens (diplomacy). */
public class RadioDeskBlock extends DecoBlock {
    public RadioDeskBlock(Properties p) {
        super(p, 0, 0, 0, 16, 15, 16);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (!level.isClientSide) {
            level.playSound(null, pos, (level.random.nextBoolean() ? ModSounds.RADIO_SHORT : ModSounds.RADIO_ALERT).get(), SoundSource.BLOCKS,
                    0.8f, 0.9f + level.random.nextFloat() * 0.2f);
            if (p instanceof net.minecraft.server.level.ServerPlayer sp && de.modernarms.Config.NATIONS.get()) de.modernarms.nation.Diplomacy.open(sp);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
