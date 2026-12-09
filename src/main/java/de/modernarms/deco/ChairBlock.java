package de.modernarms.deco;

import de.modernarms.entity.SeatEntity;
import de.modernarms.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** A folding chair: right-click to sit down (sneak or jump off to get up). */
public class ChairBlock extends DecoBlock {
    public ChairBlock(Properties p) {
        super(p, 3, 0, 3, 13, 15, 13);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState st, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (p.isPassenger() || p.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            if (!level.getEntitiesOfClass(SeatEntity.class, new AABB(pos)).isEmpty()) return InteractionResult.CONSUME;
            SeatEntity seat = ModEntities.SEAT.get().create(level);
            if (seat == null) return InteractionResult.PASS;
            seat.moveTo(pos.getX() + 0.5, pos.getY() + 0.38, pos.getZ() + 0.5, st.getValue(FACING).toYRot(), 0f);
            level.addFreshEntity(seat);
            p.startRiding(seat, true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
