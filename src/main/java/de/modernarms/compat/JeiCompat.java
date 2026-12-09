package de.modernarms.compat;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.recipe.BlueprintRecipe;
import de.modernarms.registry.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;
import java.util.Map;

/** JEI: the gunsmith table, the reloading press and the refinery as categories, notes, and which blueprint a recipe needs. */
@JeiPlugin
public class JeiCompat implements IModPlugin {
    public static final RecipeType<RecipeViews.Fitting> GUNSMITH = RecipeType.create(ModernArms.MODID, "gunsmith", RecipeViews.Fitting.class);
    public static final RecipeType<RecipeViews.Press> PRESS = RecipeType.create(ModernArms.MODID, "reloading_press", RecipeViews.Press.class);
    public static final RecipeType<RecipeViews.Refine> REFINERY = RecipeType.create(ModernArms.MODID, "refinery", RecipeViews.Refine.class);
    /** The running JEI (for the screenshot scene). */
    public static IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return ModernArms.id("jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) {
        IGuiHelper g = r.getJeiHelpers().getGuiHelper();
        r.addRecipeCategories(new Gunsmith(g), new Press(g), new Refinery(g));
    }

    @Override
    public void registerRecipes(IRecipeRegistration r) {
        r.addRecipes(GUNSMITH, RecipeViews.fittings());
        r.addRecipes(PRESS, RecipeViews.presses());
        r.addRecipes(REFINERY, RecipeViews.refining());
        for (RecipeViews.Note n : RecipeViews.notes())
            r.addIngredientInfo(n.items(), VanillaTypes.ITEM_STACK, Component.translatable(n.key()));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        r.addRecipeCatalysts(GUNSMITH, RecipeViews.gunsmith().toArray(new net.minecraft.world.level.ItemLike[0]));
        r.addRecipeCatalysts(PRESS, RecipeViews.press());
        r.addRecipeCatalysts(REFINERY, RecipeViews.refinery());
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration r) {
        r.getCraftingCategory().addExtension(BlueprintRecipe.class, new BlueprintExtension());
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime rt) {
        runtime = rt;
    }

    /** A blueprint recipe: the grid as usual, and the blueprint (learned once) beside it - so JEI shows what a blueprint unlocks. */
    static class BlueprintExtension implements ICraftingCategoryExtension<BlueprintRecipe> {
        @Override
        public void setRecipe(RecipeHolder<BlueprintRecipe> h, IRecipeLayoutBuilder b, ICraftingGridHelper grid, IFocusGroup focuses) {
            BlueprintRecipe r = h.value();
            grid.createAndSetOutputs(b, List.of(r.getResultItem(Minecraft.getInstance().level.registryAccess())));
            grid.createAndSetIngredients(b, r.getIngredients(), r.getWidth(), r.getHeight());
            var bp = r.blueprint();
            var item = bp == null ? null : ModItems.BLUEPRINTS.get(bp);
            if (item != null)
                b.addSlot(RecipeIngredientRole.CATALYST, 61, 38).addItemStack(new ItemStack(item.get()))
                        .addRichTooltipCallback((view, tip) -> tip.add(Component.translatable("jei.modernarms.blueprint_needed").withStyle(ChatFormatting.GOLD)));
        }

        @Override
        public int getWidth(RecipeHolder<BlueprintRecipe> h) {
            return h.value().getWidth();
        }

        @Override
        public int getHeight(RecipeHolder<BlueprintRecipe> h) {
            return h.value().getHeight();
        }
    }

    /** The gunsmith table: a gun and, row by row, what fits its optic, muzzle, underbarrel, magazine and side rail. */
    static class Gunsmith extends AbstractRecipeCategory<RecipeViews.Fitting> {
        Gunsmith(IGuiHelper g) {
            super(GUNSMITH, Component.translatable("jei.modernarms.gunsmith"), g.createDrawableItemLike(ModItems.GUNSMITH_TABLE.get()), 180, 96);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder b, RecipeViews.Fitting f, IFocusGroup focuses) {
            b.addSlot(RecipeIngredientRole.OUTPUT, 6, 40).addItemStack(f.gun()).setOutputSlotBackground();
            int row = 0;
            for (AttachmentSlot s : AttachmentSlot.values()) {
                List<ItemStack> l = f.slots().get(s);
                if (l == null) continue;
                for (int i = 0; i < l.size(); i++)
                    b.addSlot(RecipeIngredientRole.INPUT, 108 + i * 18, 2 + row * 19).addItemStack(l.get(i)).setStandardSlotBackground();
                row++;
            }
        }

        @Override
        public void draw(RecipeViews.Fitting f, IRecipeSlotsView view, GuiGraphics g, double mx, double my) {
            var font = Minecraft.getInstance().font;
            int row = 0;
            for (AttachmentSlot s : AttachmentSlot.values()) {
                if (!f.slots().containsKey(s)) continue;
                g.drawString(font, RecipeViews.slotName(s), 34, 7 + row * 19, 0xFF404040, false);
                row++;
            }
        }
    }

    /** The reloading press: cases, powder, nuggets -> a batch of rounds. */
    static class Press extends AbstractRecipeCategory<RecipeViews.Press> {
        private final IGuiHelper gui;

        Press(IGuiHelper g) {
            super(PRESS, Component.translatable("jei.modernarms.reloading_press"), g.createDrawableItemLike(ModItems.RELOADING_PRESS.get()), 120, 22);
            gui = g;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder b, RecipeViews.Press p, IFocusGroup focuses) {
            b.addSlot(RecipeIngredientRole.INPUT, 2, 3).addItemStack(p.cases()).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.INPUT, 20, 3).addItemStack(p.powder()).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.INPUT, 38, 3).addItemStack(p.nuggets()).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.OUTPUT, 98, 3).addItemStack(p.rounds()).setOutputSlotBackground();
        }

        @Override
        public void draw(RecipeViews.Press p, IRecipeSlotsView view, GuiGraphics g, double mx, double my) {
            gui.getRecipeArrow().draw(g, 64, 4);
        }
    }

    /** The refinery: biomass in, diesel out (it needs heat: a fire under it or fuel in it). */
    static class Refinery extends AbstractRecipeCategory<RecipeViews.Refine> {
        private final IGuiHelper gui;

        Refinery(IGuiHelper g) {
            super(REFINERY, Component.translatable("jei.modernarms.refinery"), g.createDrawableItemLike(ModItems.REFINERY.get()), 170, 38);
            gui = g;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder b, RecipeViews.Refine r, IFocusGroup focuses) {
            List<ItemStack> in = java.util.Arrays.stream(r.input().getItems()).map(s -> s.copyWithCount(r.count())).toList();
            b.addSlot(RecipeIngredientRole.INPUT, 4, 3).addItemStacks(in).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.OUTPUT, 60, 3).addItemStack(RecipeViews.diesel()).setOutputSlotBackground();
        }

        @Override
        public void draw(RecipeViews.Refine r, IRecipeSlotsView view, GuiGraphics g, double mx, double my) {
            gui.getRecipeArrow().draw(g, 28, 4);
            var font = Minecraft.getInstance().font;
            g.drawString(font, Component.translatable("jei.modernarms.refinery.litres", r.litres()), 82, 8, 0xFF404040, false);
            g.drawString(font, Component.translatable("jei.modernarms.refinery.heat"), 4, 26, 0xFF707070, false);
        }
    }
}
