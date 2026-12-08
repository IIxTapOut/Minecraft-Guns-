package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.recipe.AttachmentRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> REGISTER = DeferredRegister.create(Registries.RECIPE_SERIALIZER, ModernArms.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<AttachmentRecipe>> ATTACHMENT =
            REGISTER.register("attachment", () -> new SimpleCraftingRecipeSerializer<>(AttachmentRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<de.modernarms.recipe.GearMountRecipe>> GEAR_MOUNT =
            REGISTER.register("gear_mount", () -> new SimpleCraftingRecipeSerializer<>(de.modernarms.recipe.GearMountRecipe::new));

    private ModRecipes() {}

    public static final DeferredHolder<RecipeSerializer<?>, de.modernarms.recipe.BlueprintRecipe.Serializer> BLUEPRINT_SHAPED =
            REGISTER.register("blueprint_shaped", de.modernarms.recipe.BlueprintRecipe.Serializer::new);
}
