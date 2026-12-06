package de.modernarms.menu;

import de.modernarms.gear.BackpackItem;
import de.modernarms.registry.ModMenus;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Backpack contents (3 rows). The backpack itself stays locked in its slot while it is open. */
public class BackpackMenu extends AbstractContainerMenu {
    public static final int ROWS = 3, SIZE = ROWS * 9;
    private final Container box;
    private final ItemStack pack;
    /** Player inventory index of the open backpack (40 = off hand). */
    private final int packSlot;

    /** Client side. */
    public BackpackMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, ItemStack.EMPTY, buf.readVarInt(), new SimpleContainer(SIZE));
    }

    /** Server side. */
    public BackpackMenu(int id, Inventory inv, ItemStack pack, int packSlot) {
        this(id, inv, pack, packSlot, new PackContainer(pack));
    }

    private BackpackMenu(int id, Inventory inv, ItemStack pack, int packSlot, Container box) {
        super(ModMenus.BACKPACK.get(), id);
        this.box = box;
        this.pack = pack;
        this.packSlot = packSlot;
        box.startOpen(inv.player);
        for (int r = 0; r < ROWS; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(box, c + r * 9, 8 + c * 18, 18 + r * 18) {
                @Override
                public boolean mayPlace(ItemStack st) {
                    return allowed(st);
                }
            });
        int y0 = 18 + ROWS * 18 + 13;
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(lockable(inv, c + r * 9 + 9, 8 + c * 18, y0 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(lockable(inv, c, 8 + c * 18, y0 + 58));
    }

    private Slot lockable(Inventory inv, int index, int x, int y) {
        return new Slot(inv, index, x, y) {
            @Override
            public boolean mayPickup(Player p) {
                // (getContainerSlot: the inherited field 'index' is the menu position, not the inventory slot)
                return getContainerSlot() != packSlot && super.mayPickup(p);
            }

            @Override
            public boolean mayPlace(ItemStack st) {
                return getContainerSlot() != packSlot && super.mayPlace(st);
            }
        };
    }

    /** No backpacks or shulker boxes inside backpacks. */
    public static boolean allowed(ItemStack st) {
        return !(st.getItem() instanceof BackpackItem) && st.getItem().canFitInsideContainerItems();
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        // number keys / off-hand swap must not move the open backpack either
        if (type == ClickType.SWAP && (button == packSlot || (button == 40 && packSlot == 40))) return;
        super.clicked(slotId, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack st = slot.getItem();
        ItemStack copy = st.copy();
        if (index < SIZE) {
            if (!moveItemStackTo(st, SIZE, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!allowed(st) || !moveItemStackTo(st, 0, SIZE, false)) {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        if (pack.isEmpty()) return true; // client copy
        return player.getInventory().getItem(packSlot) == pack;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        box.stopOpen(player);
    }

    /** Reads from and writes straight back into the backpack's container component. */
    private static final class PackContainer extends SimpleContainer {
        private final ItemStack pack;

        PackContainer(ItemStack pack) {
            super(SIZE);
            this.pack = pack;
            NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
            for (int i = 0; i < SIZE; i++) setItem(i, items.get(i));
        }

        @Override
        public void setChanged() {
            super.setChanged();
            pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
        }
    }
}
