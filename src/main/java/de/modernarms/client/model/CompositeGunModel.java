package de.modernarms.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Base gun quads + attachment quads, sharing the gun's display transforms. */
public class CompositeGunModel extends BakedModelWrapper<BakedModel> {
    private final List<BakedModel> extras;

    /** Draws only the extras (with the base's transforms): an attachment on its own, in its place on the gun. */
    private boolean extrasOnly;

    public CompositeGunModel(BakedModel base, List<BakedModel> extras) {
        super(base);
        this.extras = extras;
    }

    public static CompositeGunModel only(BakedModel base, BakedModel extra) {
        CompositeGunModel m = new CompositeGunModel(base, List.of(extra));
        m.extrasOnly = true;
        return m;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        List<BakedQuad> quads = extrasOnly ? new ArrayList<>() : new ArrayList<>(originalModel.getQuads(state, side, rand));
        for (BakedModel m : extras) quads.addAll(m.getQuads(state, side, rand));
        return quads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                                    ModelData extraData, @Nullable RenderType renderType) {
        List<BakedQuad> quads = extrasOnly ? new ArrayList<>() : new ArrayList<>(originalModel.getQuads(state, side, rand, extraData, renderType));
        for (BakedModel m : extras) quads.addAll(m.getQuads(state, side, rand, extraData, renderType));
        return quads;
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
        originalModel.applyTransform(context, poseStack, leftHand);
        return this;
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return List.of(this);
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
