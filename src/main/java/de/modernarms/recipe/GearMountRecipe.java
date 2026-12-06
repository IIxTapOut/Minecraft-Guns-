package de.modernarms.recipe;

import de.modernarms.gear.Gear;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Ballistic helmet + night vision goggles, or plate carrier + magazine pouches: the gear is mounted (wear is kept). */
public class GearMountRecipe extends CustomRecipe {
    public GearMountRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !result(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result(input);
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack base = null, add = null;
        for (int i = 0; i < input.size(); i++) {
            ItemStack s = input.getItem(i);
            if (s.isEmpty()) continue;
            if (s.is(ModItems.BALLISTIC_HELMET.get()) || s.is(ModItems.PLATE_CARRIER.get())) {
                if (base != null) return ItemStack.EMPTY;
                base = s;
            } else if (s.is(ModItems.NIGHT_VISION_GOGGLES.get()) || s.is(ModItems.AMMO_POUCHES.get())) {
                if (add != null) return ItemStack.EMPTY;
                add = s;
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (base == null || add == null) return ItemStack.EMPTY;
        int bit;
        if (base.is(ModItems.BALLISTIC_HELMET.get()) && add.is(ModItems.NIGHT_VISION_GOGGLES.get())) bit = Gear.NVG;
        else if (base.is(ModItems.PLATE_CARRIER.get()) && add.is(ModItems.AMMO_POUCHES.get())) bit = Gear.POUCHES;
        else return ItemStack.EMPTY;
        if ((Gear.bits(base) & bit) != 0) return ItemStack.EMPTY;
        ItemStack out = base.copyWithCount(1);
        Gear.setBits(out, Gear.bits(base) | bit);
        return out;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.GEAR_MOUNT.get();
    }
}
