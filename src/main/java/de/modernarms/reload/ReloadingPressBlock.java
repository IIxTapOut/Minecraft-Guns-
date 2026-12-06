package de.modernarms.reload;

import com.mojang.serialization.MapCodec;
import de.modernarms.gun.AmmoKind;
import de.modernarms.gun.Caliber;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Reloading press: right-click it with empty cases in hand and it presses them into fresh rounds of the same
 * caliber, one batch per pull of the lever. Gunpowder and iron nuggets come out of the inventory.
 */
public class ReloadingPressBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<ReloadingPressBlock> CODEC = simpleCodec(ReloadingPressBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(1, 0, 1, 15, 2, 15), Block.box(6, 2, 3, 10, 15, 13));

    public ReloadingPressBlock(Properties p) {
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        Caliber cal = Reloading.caliberOf(stack);
        if (cal == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player.getCooldowns().isOnCooldown(stack.getItem())) return ItemInteractionResult.CONSUME;
        if (!level.isClientSide) press(player, stack, cal, level, pos);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.modernarms.press.hint"), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * Presses up to one batch of the cases in hand. Returns the number of rounds made (0: something missing).
     */
    public static int press(Player player, ItemStack cases, Caliber cal, Level level, BlockPos pos) {
        Reloading.Batch b = Reloading.batch(cal);
        if (b == null) return 0;
        int n = Math.min(cases.getCount(), b.rounds());
        // powder and lead for part of a batch: rounded up
        int powder = (b.gunpowder() * n + b.rounds() - 1) / b.rounds();
        int nuggets = (b.nuggets() * n + b.rounds() - 1) / b.rounds();
        boolean free = player.getAbilities().instabuild;
        Inventory inv = player.getInventory();
        if (!free && (count(inv, Items.GUNPOWDER) < powder || count(inv, Items.IRON_NUGGET) < nuggets)) {
            player.displayClientMessage(Component.translatable("message.modernarms.press.missing", powder, nuggets), true);
            level.playSound(null, pos, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.6f, 1.2f);
            return 0;
        }
        if (!free) {
            take(inv, Items.GUNPOWDER, powder);
            take(inv, Items.IRON_NUGGET, nuggets);
            cases.shrink(n);
        }
        ItemStack rounds = new ItemStack(ModItems.ammo(cal, AmmoKind.BALL), n);
        if (!inv.add(rounds)) player.drop(rounds, false);
        player.getCooldowns().addCooldown(Reloading.casing(cal), 16);
        level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5f, 1.4f);
        level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.15f, 1.8f);
        if (level instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5, 4, 0.1, 0.05, 0.1, 0.01);
        player.displayClientMessage(Component.translatable("message.modernarms.press.done", n,
                Component.literal(cal.display())), true);
        return n;
    }

    private static int count(Inventory inv, Item item) {
        int c = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) c += inv.getItem(i).getCount();
        return c;
    }

    private static void take(Inventory inv, Item item, int n) {
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item)) continue;
            int t = Math.min(n, s.getCount());
            s.shrink(t);
            n -= t;
        }
    }
}
