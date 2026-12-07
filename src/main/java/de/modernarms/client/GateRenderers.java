package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.modernarms.fob.BoomArmBlock;
import de.modernarms.fob.BoomBarrierBlockEntity;
import de.modernarms.fob.GateLeafBlock;
import de.modernarms.fob.SlidingGateBlockEntity;
import de.modernarms.registry.ModBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Draws the moving parts of the base's gates: the sliding gate gliding out of its housing, the swinging drop arm. */
public final class GateRenderers {
    private GateRenderers() {}

    private static void model(BlockRenderDispatcher d, PoseStack pose, VertexConsumer vc, BlockState s, int light, RenderType rt) {
        d.getModelRenderer().renderModel(pose.last(), vc, s, d.getBlockModel(s), 1f, 1f, 1f, light, OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY, rt);
    }

    /**
     * The sliding gate: as many panels as stand out of the housing, the first with the upright of the leading edge;
     * the one half inside the housing is hidden by it, so the gate seems to slide into the post and out again.
     */
    public static class SlidingGate implements BlockEntityRenderer<SlidingGateBlockEntity> {
        public SlidingGate(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(SlidingGateBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            float e = be.progress(partial);
            if (e <= 0.001f || be.getLevel() == null) return;
            Direction f = be.out();
            int h = be.height();
            BlockRenderDispatcher d = Minecraft.getInstance().getBlockRenderer();
            BlockState body = ModBlocks.GATE_LEAF.get().defaultBlockState().setValue(GateLeafBlock.FACING, f);
            BlockState edge = body.setValue(GateLeafBlock.END, true);
            VertexConsumer vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
            int n = Mth.ceil(e);
            for (int k = 0; k < n; k++) {
                float t = e - k;
                BlockPos col = be.getBlockPos().relative(f, Math.max(1, Math.round(t)));
                for (int y = 0; y < h; y++) {
                    pose.pushPose();
                    pose.translate(f.getStepX() * t, y, f.getStepZ() * t);
                    model(d, pose, vc, k == 0 ? edge : body, LevelRenderer.getLightColor(be.getLevel(), col.above(y)), RenderType.cutout());
                    pose.popPose();
                }
            }
        }

        @Override
        public AABB getRenderBoundingBox(SlidingGateBlockEntity be) {
            BlockPos p = be.getBlockPos();
            Direction f = be.out();
            int len = Math.max(1, be.length()) + 1;
            return new AABB(p).expandTowards(f.getStepX() * len, SlidingGateBlockEntity.MAX_HEIGHT, f.getStepZ() * len);
        }

        @Override
        public int getViewDistance() {
            return 160;
        }
    }

    /** The drop arm: striped segments turning on the post from across the road (0) to straight up (90), a counterweight behind. */
    public static class Barrier implements BlockEntityRenderer<BoomBarrierBlockEntity> {
        /** Height of the pivot in the post, where the arm starts behind it. */
        private static final float PIVOT = 0.32f, BACK = -0.55f;

        public Barrier(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(BoomBarrierBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (be.getLevel() == null) return;
            float a = be.angle(partial);
            Direction f = be.out();
            int len = be.armLength();
            BlockRenderDispatcher d = Minecraft.getInstance().getBlockRenderer();
            BlockState seg = ModBlocks.BOOM_ARM.get().defaultBlockState().setValue(BoomArmBlock.FACING, Direction.EAST);
            VertexConsumer vc = buffers.getBuffer(Sheets.solidBlockSheet());
            int l = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(f).above(a > 45 ? 1 : 0));
            pose.pushPose();
            pose.translate(0.5, PIVOT, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(270 - f.toYRot()));
            // a little sideways: the arm turns in front of the post's face to the road
            pose.mulPose(Axis.ZP.rotationDegrees(a));
            // the arm reaches onto the rest post beyond the road
            float reach = len + 0.8f;
            for (float x = 0; x < reach; x += 1f) {
                pose.pushPose();
                float seglen = Math.min(1f, reach - x);
                pose.translate(x, -0.5, -0.5);
                pose.scale(seglen, 1, 1);
                model(d, pose, vc, seg, l, RenderType.solid());
                pose.popPose();
            }
            // counterweight behind the pivot
            pose.pushPose();
            pose.translate(BACK - 0.35, -0.16, -0.16);
            pose.scale(0.35f, 0.32f, 0.32f);
            model(d, pose, vc, Blocks.GRAY_CONCRETE.defaultBlockState(), l, RenderType.solid());
            pose.popPose();
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(BoomBarrierBlockEntity be) {
            return new AABB(be.getBlockPos()).inflate(BoomBarrierBlockEntity.DEFAULT_ARM + 3);
        }

        @Override
        public int getViewDistance() {
            return 128;
        }
    }
}
