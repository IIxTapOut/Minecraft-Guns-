package de.modernarms.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.modernarms.gun.Blueprint;
import de.modernarms.gun.Blueprints;
import de.modernarms.registry.ModRecipes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * A shaped recipe guarded by a blueprint: it only matches for a player who has learned that blueprint (or plays in
 * creative). The blueprint itself is no longer part of the grid.
 */
public class BlueprintRecipe extends ShapedRecipe {
    private final String blueprint;

    public BlueprintRecipe(ShapedRecipe shaped, String blueprint) {
        super(shaped.getGroup(), shaped.category(), shaped.pattern, shaped.getResultItem(null), shaped.showNotification());
        this.blueprint = blueprint;
    }

    public String blueprintId() {
        return blueprint;
    }

    public Blueprint blueprint() {
        return Blueprints.byId(blueprint);
    }

    private ShapedRecipe shaped() {
        return this;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (!super.matches(input, level)) return false;
        Blueprint b = blueprint();
        return b == null || Blueprints.allowed(b);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.BLUEPRINT_SHAPED.get();
    }

    public static class Serializer implements RecipeSerializer<BlueprintRecipe> {
        public static final MapCodec<BlueprintRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ShapedRecipe.Serializer.CODEC.forGetter(BlueprintRecipe::shaped),
                Codec.STRING.fieldOf("blueprint").forGetter(BlueprintRecipe::blueprintId)
        ).apply(i, BlueprintRecipe::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintRecipe> STREAM_CODEC = StreamCodec.composite(
                ShapedRecipe.Serializer.STREAM_CODEC, BlueprintRecipe::shaped,
                ByteBufCodecs.STRING_UTF8, BlueprintRecipe::blueprintId,
                BlueprintRecipe::new);

        @Override
        public MapCodec<BlueprintRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, BlueprintRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
