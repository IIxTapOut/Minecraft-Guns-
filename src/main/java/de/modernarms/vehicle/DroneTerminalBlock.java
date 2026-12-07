package de.modernarms.vehicle;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Ground control station for a drone. Right-click: link the nearest drone standing within {@link #PAIR_RANGE} blocks
 * (once), then fly it from here - the camera switches to the drone, the body stays at the desk. Sneak to let go.
 * Anything that hurts the operator, walking away or the drone leaving radio range breaks the link.
 */
public class DroneTerminalBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<DroneTerminalBlock> CODEC = simpleCodec(DroneTerminalBlock::new);
    /** How close a new drone has to be to pair with the terminal. */
    public static final double PAIR_RANGE = 24;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16, 16);

    public DroneTerminalBlock(Properties p) {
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
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) connect(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Finds this terminal's drone (or pairs the nearest free one) and hands it to the player. */
    public static boolean connect(ServerPlayer p, BlockPos pos) {
        VehicleEntity drone = linkedDrone(p.level(), pos);
        if (drone == null) {
            double best = PAIR_RANGE * PAIR_RANGE;
            for (VehicleEntity v : p.level().getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(PAIR_RANGE),
                    v -> v.type.remote && !v.type.handheld && !v.isRemoved() && (v.terminal == null || !(v.level().getBlockState(v.terminal).getBlock() instanceof DroneTerminalBlock)))) {
                double d = v.distanceToSqr(pos.getCenter());
                if (d < best) {
                    best = d;
                    drone = v;
                }
            }
            if (drone == null) {
                p.displayClientMessage(Component.translatable("message.modernarms.drone.none", (int) PAIR_RANGE), true);
                return false;
            }
            drone.terminal = pos.immutable();
            p.displayClientMessage(Component.translatable("message.modernarms.drone.paired"), true);
        }
        Player other = drone.operator();
        if (other != null && other != p) {
            p.displayClientMessage(Component.translatable("message.modernarms.drone.busy", other.getName()), true);
            return false;
        }
        drone.connect(p, pos);
        return true;
    }

    /** The drone paired with the terminal at pos, if it is around (loaded and within radio range). */
    public static VehicleEntity linkedDrone(Level level, BlockPos pos) {
        for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(VehicleEntity.LINK_LOST + 16),
                v -> v.type.remote && pos.equals(v.terminal) && !v.isRemoved())) return v;
        return null;
    }
}
