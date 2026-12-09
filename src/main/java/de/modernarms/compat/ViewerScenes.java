package de.modernarms.compat;

import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * For the screenshot scene: opens a page of whichever recipe viewer is installed. Only names and stacks cross this
 * class's surface, so the scene compiles without the viewers.
 */
public final class ViewerScenes {
    private ViewerScenes() {}

    public static String viewer() {
        if (ModList.get().isLoaded("jei")) return "jei";
        if (ModList.get().isLoaded("emi")) return "emi";
        return "";
    }

    /** One of our categories: "gunsmith", "reloading_press", "refinery". */
    public static boolean category(String name) {
        return switch (viewer()) {
            case "jei" -> Jei.category(name);
            case "emi" -> Emi.category(name);
            default -> false;
        };
    }

    /** The recipes that make a stack. */
    public static boolean recipesFor(ItemStack s) {
        return switch (viewer()) {
            case "jei" -> Jei.recipesFor(s);
            case "emi" -> Emi.recipesFor(s);
            default -> false;
        };
    }

    /** The recipes a stack is used in (a blueprint: what it unlocks). */
    public static boolean usesOf(ItemStack s) {
        return switch (viewer()) {
            case "jei" -> Jei.usesOf(s);
            case "emi" -> Emi.usesOf(s);
            default -> false;
        };
    }

    static final class Jei {
        static boolean category(String name) {
            if (JeiCompat.runtime == null) return false;
            var t = switch (name) {
                case "gunsmith" -> JeiCompat.GUNSMITH;
                case "reloading_press" -> JeiCompat.PRESS;
                default -> JeiCompat.REFINERY;
            };
            JeiCompat.runtime.getRecipesGui().showTypes(java.util.List.of(t));
            return true;
        }

        static boolean recipesFor(ItemStack s) {
            return focus(s, mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT);
        }

        static boolean usesOf(ItemStack s) {
            return focus(s, mezz.jei.api.recipe.RecipeIngredientRole.INPUT) ;
        }

        private static boolean focus(ItemStack s, mezz.jei.api.recipe.RecipeIngredientRole role) {
            if (JeiCompat.runtime == null) return false;
            var f = JeiCompat.runtime.getJeiHelpers().getFocusFactory().createFocus(role, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, s);
            JeiCompat.runtime.getRecipesGui().show(f);
            return true;
        }
    }

    static final class Emi {
        static boolean category(String name) {
            dev.emi.emi.api.EmiApi.displayRecipeCategory(switch (name) {
                case "gunsmith" -> EmiCompat.GUNSMITH;
                case "reloading_press" -> EmiCompat.PRESS;
                default -> EmiCompat.REFINERY;
            });
            return true;
        }

        static boolean recipesFor(ItemStack s) {
            dev.emi.emi.api.EmiApi.displayRecipes(dev.emi.emi.api.stack.EmiStack.of(s));
            return true;
        }

        static boolean usesOf(ItemStack s) {
            dev.emi.emi.api.EmiApi.displayUses(dev.emi.emi.api.stack.EmiStack.of(s));
            return true;
        }
    }
}
