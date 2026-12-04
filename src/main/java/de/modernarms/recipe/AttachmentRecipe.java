package de.modernarms.recipe;

import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.item.AttachmentItem;
import de.modernarms.item.GunItem;
import de.modernarms.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.Set;

/**
 * Gun + one or more attachments anywhere in a crafting grid = gun with the
 * attachments installed. Only attachments the weapon supports are accepted,
 * and only one per slot. Ammo and fire mode are kept.
 */
public class AttachmentRecipe extends CustomRecipe {
    public AttachmentRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return result(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack r = result(input);
        return r == null ? ItemStack.EMPTY : r;
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack gun = null;
        Set<AttachmentType> found = EnumSet.noneOf(AttachmentType.class);
        Set<de.modernarms.attachment.AttachmentSlot> slots = EnumSet.noneOf(de.modernarms.attachment.AttachmentSlot.class);
        for (int i = 0; i < input.size(); i++) {
            ItemStack s = input.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof GunItem) {
                if (gun != null) return null;
                gun = s;
            } else if (s.getItem() instanceof AttachmentItem a) {
                if (!slots.add(a.type().slot())) return null;
                found.add(a.type());
            } else {
                return null;
            }
        }
        if (gun == null || found.isEmpty()) return null;
        GunStats st = GunHelper.stats(gun);
        GunData d = GunHelper.data(gun);
        for (AttachmentType t : found) {
            if (!st.slots().contains(t.slot())) return null;
            if (t == AttachmentType.ACOG && (st.gunClass() == de.modernarms.gun.GunClass.PISTOL
                    || st.gunClass() == de.modernarms.gun.GunClass.SHOTGUN)) return null;
            if (d.inSlot(t.slot()) != null) return null; // slot occupied: remove first (G)
            d = d.withAttachment(t);
        }
        ItemStack out = gun.copyWithCount(1);
        GunHelper.setData(out, d);
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.ATTACHMENT.get();
    }
}
