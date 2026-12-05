package de.modernarms.supply;

import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/** 27-slot supply crate; after landing it puts out red signal smoke, visible from far away, for a few minutes. */
public class SupplyCrateBlockEntity extends RandomizableContainerBlockEntity {
    public static final int SMOKE_TICKS = 3600;
    private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
    private int smoke;

    public SupplyCrateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SUPPLY_CRATE_BE.get(), pos, state);
    }

    public void startSmoke() {
        smoke = SMOKE_TICKS;
        setChanged();
    }

    public int smoke() {
        return smoke;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SupplyCrateBlockEntity be) {
        if (be.smoke <= 0 || !(level instanceof ServerLevel sl)) return;
        be.smoke--;
        if (be.smoke % 4 != 0) return;
        double x = pos.getX() + 0.5, y = pos.getY() + 1.1, z = pos.getZ() + 0.5;
        var red = new DustParticleOptions(new Vector3f(0.85f, 0.12f, 0.1f), 3.5f);
        for (ServerPlayer p : sl.players()) {
            if (p.distanceToSqr(x, y, z) > 320 * 320) continue;
            // forced, so the column can be seen from far beyond the normal particle range
            // count 0: the offsets are the velocity, so the column rises straight up like a campfire signal
            sl.sendParticles(p, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, x + (sl.random.nextDouble() - 0.5) * 0.3, y,
                    z + (sl.random.nextDouble() - 0.5) * 0.3, 0, 0, 1, 0, 0.07);
            sl.sendParticles(p, red, true, x, y + 0.3, z, 3, 0.2, 0.25, 0.2, 0.0);
        }
        if (be.smoke % 200 == 0) be.setChanged();
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.modernarms.supply_crate");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inv) {
        return ChestMenu.threeRows(id, inv, this);
    }

    @Override
    public int getContainerSize() {
        return 27;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (!trySaveLootTable(tag)) ContainerHelper.saveAllItems(tag, items, reg);
        tag.putInt("Smoke", smoke);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        if (!tryLoadLootTable(tag)) ContainerHelper.loadAllItems(tag, items, reg);
        smoke = tag.getInt("Smoke");
    }
}
