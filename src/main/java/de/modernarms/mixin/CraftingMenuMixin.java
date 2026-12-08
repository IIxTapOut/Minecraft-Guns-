package de.modernarms.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets recipes see who is crafting while the result of a crafting grid is worked out (NeoForge only sets the crafting
 * player when the result is taken). Blueprint recipes match only for a player who has learned the blueprint.
 */
@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {
    @Inject(method = "slotChangedCraftingGrid", at = @At("HEAD"))
    private static void modernarms$who(AbstractContainerMenu menu, Level level, Player player, CraftingContainer grid,
                                       ResultContainer result, RecipeHolder<CraftingRecipe> recipe, CallbackInfo ci) {
        CommonHooks.setCraftingPlayer(player);
    }

    @Inject(method = "slotChangedCraftingGrid", at = @At("RETURN"))
    private static void modernarms$done(AbstractContainerMenu menu, Level level, Player player, CraftingContainer grid,
                                        ResultContainer result, RecipeHolder<CraftingRecipe> recipe, CallbackInfo ci) {
        CommonHooks.setCraftingPlayer(null);
    }
}
