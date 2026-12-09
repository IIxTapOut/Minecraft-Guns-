package de.modernarms.compat;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.recipe.BlueprintRecipe;
import de.modernarms.registry.ModItems;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiCraftingRecipe;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** EMI: the same as for JEI - gunsmith table, reloading press, refinery, notes, and the blueprint beside its recipes. */
@EmiEntrypoint
public class EmiCompat implements EmiPlugin {
    public static final EmiRecipeCategory GUNSMITH = new EmiRecipeCategory(ModernArms.id("gunsmith"), EmiStack.of(ModItems.GUNSMITH_TABLE.get()));
    public static final EmiRecipeCategory PRESS = new EmiRecipeCategory(ModernArms.id("reloading_press"), EmiStack.of(ModItems.RELOADING_PRESS.get()));
    public static final EmiRecipeCategory REFINERY = new EmiRecipeCategory(ModernArms.id("refinery"), EmiStack.of(ModItems.REFINERY.get()));

    @Override
    public void register(EmiRegistry r) {
        r.addCategory(GUNSMITH);
        r.addCategory(PRESS);
        r.addCategory(REFINERY);
        r.addWorkstation(GUNSMITH, EmiStack.of(ModItems.GUNSMITH_TABLE.get()));
        r.addWorkstation(PRESS, EmiStack.of(ModItems.RELOADING_PRESS.get()));
        r.addWorkstation(REFINERY, EmiStack.of(ModItems.REFINERY.get()));
        for (RecipeViews.Fitting f : RecipeViews.fittings()) r.addRecipe(new Fitting(f));
        for (RecipeViews.Press p : RecipeViews.presses()) r.addRecipe(new Press(p));
        int k = 0;
        for (RecipeViews.Refine x : RecipeViews.refining()) r.addRecipe(new Refine(x, k++));
        k = 0;
        for (RecipeViews.Note n : RecipeViews.notes())
            r.addRecipe(new EmiInfoRecipe(n.items().stream().map(s -> (EmiIngredient) EmiStack.of(s)).toList(),
                    List.of(Component.translatable(n.key())), ModernArms.id("/info/" + k++)));
        // the blueprint recipes again, with the blueprint beside the grid (EMI's own copies go)
        Set<ResourceLocation> ids = new HashSet<>();
        for (var h : r.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!(h.value() instanceof BlueprintRecipe b)) continue;
            var bp = b.blueprint();
            var item = bp == null ? null : ModItems.BLUEPRINTS.get(bp);
            if (item == null) continue;
            List<EmiIngredient> in = new ArrayList<>();
            for (int y = 0; y < 3; y++)
                for (int x = 0; x < 3; x++)
                    in.add(x < b.getWidth() && y < b.getHeight() ? EmiIngredient.of(b.getIngredients().get(y * b.getWidth() + x)) : EmiStack.EMPTY);
            ids.add(h.id());
            r.addRecipe(new Printed(in, EmiStack.of(b.getResultItem(Minecraft.getInstance().level.registryAccess())),
                    ModernArms.id("/blueprint/" + h.id().getPath()), EmiStack.of(item.get())));
        }
        r.removeRecipes(e -> ids.contains(e.getId()) && !(e instanceof Printed));
    }

    static class Printed extends EmiCraftingRecipe {
        private final EmiStack print;

        Printed(List<EmiIngredient> in, EmiStack out, ResourceLocation id, EmiStack print) {
            super(in, out, id, false);
            this.print = print;
        }

        @Override
        public List<EmiIngredient> getCatalysts() {
            return List.of(print);
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            super.addWidgets(w);
            w.addSlot(print, 60, 38).catalyst(true).appendTooltip(Component.translatable("jei.modernarms.blueprint_needed"));
        }
    }

    static class Fitting extends BasicEmiRecipe {
        private final RecipeViews.Fitting f;

        Fitting(RecipeViews.Fitting f) {
            super(GUNSMITH, ModernArms.id("/gunsmith/" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(f.gun().getItem()).getPath()), 180, 96);
            this.f = f;
            outputs.add(EmiStack.of(f.gun()));
            for (ItemStack s : f.all()) inputs.add(EmiStack.of(s));
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            w.addSlot(EmiStack.of(f.gun()), 4, 38).large(true).recipeContext(this);
            int row = 0;
            for (AttachmentSlot s : AttachmentSlot.values()) {
                List<ItemStack> l = f.slots().get(s);
                if (l == null) continue;
                w.addText(RecipeViews.slotName(s), 34, 7 + row * 19, 0x404040, false);
                for (int i = 0; i < l.size(); i++) w.addSlot(EmiStack.of(l.get(i)), 108 + i * 18, 2 + row * 19);
                row++;
            }
        }
    }

    static class Press extends BasicEmiRecipe {
        private final RecipeViews.Press p;

        Press(RecipeViews.Press p) {
            super(PRESS, ModernArms.id("/press/" + p.caliber().name().toLowerCase(java.util.Locale.ROOT)), 120, 22);
            this.p = p;
            inputs.add(EmiStack.of(p.cases()));
            inputs.add(EmiStack.of(p.powder()));
            inputs.add(EmiStack.of(p.nuggets()));
            outputs.add(EmiStack.of(p.rounds()));
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            w.addSlot(inputs.get(0), 1, 2);
            w.addSlot(inputs.get(1), 19, 2);
            w.addSlot(inputs.get(2), 37, 2);
            w.addTexture(EmiTexture.EMPTY_ARROW, 64, 3);
            w.addSlot(outputs.get(0), 97, 2).recipeContext(this);
        }
    }

    static class Refine extends BasicEmiRecipe {
        private final RecipeViews.Refine x;

        Refine(RecipeViews.Refine x, int n) {
            super(REFINERY, ModernArms.id("/refinery/" + n), 170, 38);
            this.x = x;
            inputs.add(EmiIngredient.of(x.input(), x.count()));
            outputs.add(EmiStack.of(RecipeViews.diesel()));
        }

        @Override
        public void addWidgets(WidgetHolder w) {
            w.addSlot(inputs.get(0), 3, 2);
            w.addTexture(EmiTexture.EMPTY_ARROW, 28, 3);
            w.addSlot(outputs.get(0), 59, 2).recipeContext(this);
            w.addText(Component.translatable("jei.modernarms.refinery.litres", x.litres()), 82, 7, 0x404040, false);
            w.addText(Component.translatable("jei.modernarms.refinery.heat"), 3, 26, 0x707070, false);
        }
    }
}
