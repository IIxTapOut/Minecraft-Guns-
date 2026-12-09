package de.modernarms.deco;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A map table: the military map spread out on it; right-click opens it, no map in the pocket needed. */
public class MapTableBlock extends DecoBlock {
    public MapTableBlock(Properties p) {
        super(p, 0, 0, 0, 16, 15, 16);
    }

    /** Is there a map table within reach of the player (then the map can be read there)? */
    public static boolean near(Player p) {
        BlockPos at = p.blockPosition();
        for (BlockPos b : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 2, 4)))
            if (p.level().getBlockState(b).getBlock() instanceof MapTableBlock) return true;
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (level.isClientSide) de.modernarms.client.map.MapClient.open();
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
