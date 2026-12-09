package de.modernarms.menu;

import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.gun.GunStats;
import de.modernarms.item.AttachmentItem;
import de.modernarms.item.GunItem;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModMenus;
import de.modernarms.registry.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Gunsmith table menu: one slot for the gun and one slot per attachment position. The attachment slots mirror what
 * is installed on the gun - taking an attachment out removes it from the gun, putting one in installs it. Slots the
 * gun does not have are disabled, and only attachments that fit the weapon are accepted. The gun is handed back when
 * the menu closes; the attachment slots are never returned separately (they live on the gun).
 */
public class GunsmithMenu extends AbstractContainerMenu {
    public static final int WIDTH = 340, HEIGHT = 236;
    /** The big view of the gun (the screen draws it there): x, y, width, height. */
    public static final int[] VIEW = {8, 18, 206, 108};
    public static final int GUN_X = 14, GUN_Y = 106;
    /** Slot positions in AttachmentSlot order: OPTIC, MUZZLE, UNDERBARREL, MAGAZINE, SIDE (round the gun view). */
    public static final int[][] ATT_POS = {{72, 22}, {192, 62}, {132, 106}, {82, 106}, {132, 22}};
    public static final int INV_X = 89, INV_Y = 152;

    private static final int GUN = 0, ATT0 = 1, INV0 = 1 + ATT_POS.length, INV_END = INV0 + 36;

    private final ContainerLevelAccess access;
    private final Player player;
    private final SimpleContainer gun = new SimpleContainer(1);
    private final SimpleContainer atts = new SimpleContainer(ATT_POS.length);
    private boolean syncing;

    public GunsmithMenu(int id, Inventory inv) {
        this(id, inv, ContainerLevelAccess.NULL);
    }

    public GunsmithMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(ModMenus.GUNSMITH.get(), id);
        this.access = access;
        this.player = inv.player;
        addSlot(new GunSlot(gun, GUN_X, GUN_Y));
        for (AttachmentSlot s : AttachmentSlot.values()) {
            addSlot(new AttSlot(atts, s, ATT_POS[s.ordinal()][0], ATT_POS[s.ordinal()][1]));
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, 9 + r * 9 + c, INV_X + c * 18, INV_Y + r * 18));
        }
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, INV_X + c * 18, INV_Y + 58));
    }

    public ItemStack gun() {
        return gun.getItem(0);
    }

    public GunStats gunStats() {
        return GunHelper.stats(gun());
    }

    /** Copy the attachments of the gun into the mirror slots. */
    private void refreshFromGun() {
        syncing = true;
        ItemStack g = gun();
        GunData d = GunHelper.data(g);
        for (AttachmentSlot s : AttachmentSlot.values()) {
            AttachmentType t = g.isEmpty() ? null : d.inSlot(s);
            atts.setItem(s.ordinal(), t == null ? ItemStack.EMPTY : new ItemStack(ModItems.ATTACHMENTS.get(t).get()));
        }
        syncing = false;
    }

    /** Write the mirror slots back onto the gun. */
    private void writeToGun() {
        if (syncing) return;
        ItemStack g = gun();
        GunStats st = GunHelper.stats(g);
        if (st == null) return;
        GunData d = GunHelper.data(g);
        GunData nd = d.withoutAttachments();
        for (int i = 0; i < atts.getContainerSize(); i++) {
            if (atts.getItem(i).getItem() instanceof AttachmentItem a && a.type().fits(st)) nd = nd.withAttachment(a.type());
        }
        if (nd.attachments().equals(d.attachments())) return;
        int cap = GunHelper.capacity(st, nd);
        if (nd.ammo() > cap) {
            int excess = nd.ammo() - cap;
            nd = nd.withAmmo(cap);
            if (player instanceof ServerPlayer sp && !GunServerHandler.infiniteAmmo(sp)) {
                ItemStack rounds = new ItemStack(ModItems.ammo(st.caliber(), d.ammoKind()), excess);
                if (!sp.getInventory().add(rounds)) sp.drop(rounds, false);
            }
        }
        GunHelper.setData(g, nd);
        access.execute((level, pos) -> level.playSound(null, pos, ModSounds.ATTACH.get(), SoundSource.BLOCKS, 0.8f, 1f));
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < INV0) {
            if (!moveItemStackTo(stack, INV0, INV_END, true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            if (stack.getItem() instanceof GunItem) {
                moved = moveItemStackTo(stack, GUN, GUN + 1, false);
            } else if (stack.getItem() instanceof AttachmentItem a) {
                int target = ATT0 + a.type().slot().ordinal();
                moved = moveItemStackTo(stack, target, target + 1, false);
            }
            if (!moved) {
                boolean inMain = index < INV0 + 27;
                if (!moveItemStackTo(stack, inMain ? INV0 + 27 : INV0, inMain ? INV_END : INV0 + 27, false)) {
                    return ItemStack.EMPTY;
                }
            }
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY, copy);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(p, stack);
        return copy;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= INV0 && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public boolean stillValid(Player p) {
        return stillValid(access, p, ModBlocks.GUNSMITH_TABLE.get());
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        access.execute((level, pos) -> clearContainer(p, gun));
    }

    private class GunSlot extends Slot {
        GunSlot(Container c, int x, int y) {
            super(c, 0, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof GunItem;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            refreshFromGun();
        }
    }

    public class AttSlot extends Slot {
        public final AttachmentSlot position;

        AttSlot(Container c, AttachmentSlot position, int x, int y) {
            super(c, position.ordinal(), x, y);
            this.position = position;
        }

        /** Whether the gun in the table has this attachment position. */
        public boolean available() {
            GunStats st = gunStats();
            return st != null && st.slots().contains(position);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            GunStats st = gunStats();
            return st != null && stack.getItem() instanceof AttachmentItem a && a.type().slot() == position && a.type().fits(st);
        }

        @Override
        public boolean mayPickup(Player p) {
            return available();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            writeToGun();
        }
    }
}
