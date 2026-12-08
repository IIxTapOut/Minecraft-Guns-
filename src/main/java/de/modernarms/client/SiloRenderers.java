package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.client.model.VehicleModels;
import de.modernarms.registry.ModBlocks;
import de.modernarms.silo.CruiseMissileEntity;
import de.modernarms.silo.SiloBlockEntity;
import de.modernarms.silo.SiloHatchBlockEntity;
import de.modernarms.silo.SiloLidBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.function.Function;

/** The missile silo's moving and loaded parts: the missile on its stand, the sliding door, the missile in flight. */
public final class SiloRenderers {
    private SiloRenderers() {}

    public static final ModelLayerLocation MISSILE = new ModelLayerLocation(ModernArms.id("cruise_missile"), "main");
    private static final ResourceLocation TEXTURE = ModernArms.id("textures/entity/vehicle/cruise_missile.png");

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(MISSILE, VehicleModels.LAYERS.get("cruise_missile"));
    }

    /** The missile's mesh (tools/gen_vehicles.py): along +z, the axis at y = 0; the wings, booster and flame can be set. */
    static final class Mesh {
        private final ModelPart root, wingR, wingL, booster, flame;

        Mesh(Function<ModelLayerLocation, ModelPart> bake) {
            root = bake.apply(MISSILE).getChild("root");
            wingR = root.getChild("wing_r");
            wingL = root.getChild("wing_l");
            booster = root.getChild("booster");
            flame = root.getChild("flame");
        }

        /**
         * Draws the missile at the pose's origin (its middle), the nose along the pose's +z. wings: 0 folded into the
         * body (not shown) .. 1 swung out; boosting: the booster on and burning.
         */
        void render(PoseStack pose, MultiBufferSource buffers, int light, float wings, boolean booster, boolean burning) {
            pose.pushPose();
            pose.scale(-0.5f, -0.5f, 0.5f); // mesh units are 1/32 block, ModelPart works in 1/16
            wingR.visible = wingL.visible = wings > 0.01f;
            float fold = (1 - wings) * 88f * Mth.DEG_TO_RAD;
            wingR.yRot = fold;
            wingL.yRot = -fold;
            this.booster.visible = booster;
            flame.visible = false;
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            root.render(pose, vc, light, OverlayTexture.NO_OVERLAY);
            if (burning) {
                // the flame glows: drawn on its own, full bright
                boolean w = wingR.visible, b = this.booster.visible;
                ModelPart body = root.getChild("body");
                body.visible = false;
                wingR.visible = wingL.visible = false;
                this.booster.visible = false;
                flame.visible = true;
                root.render(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                body.visible = true;
                wingR.visible = wingL.visible = w;
                this.booster.visible = b;
                flame.visible = false;
            }
            pose.popPose();
        }
    }

    /** The missile standing on its launch stand, nose up, its booster on, its wings in. */
    public static class Pad implements BlockEntityRenderer<SiloBlockEntity> {
        private final Mesh mesh;

        public Pad(BlockEntityRendererProvider.Context ctx) {
            mesh = new Mesh(ctx::bakeLayer);
        }

        @Override
        public void render(SiloBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (!be.loaded() || be.getLevel() == null) return;
            pose.pushPose();
            pose.translate(0.5, 1 + SiloBlockEntity.MISSILE_UP, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-be.facing().toYRot() + 45f));
            pose.mulPose(Axis.XP.rotationDegrees(-90f));
            int l = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above(5));
            mesh.render(pose, buffers, l, 0f, true, false);
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(SiloBlockEntity be) {
            return new AABB(be.getBlockPos()).inflate(2, 0, 2).expandTowards(0, 12, 0);
        }

        @Override
        public int getViewDistance() {
            return 128;
        }
    }

    /**
     * The silo door: two halves of heavy concrete slabs, a block thick, lying over the shaft on rails; they slide
     * apart to open. Drawn a cell at a time with the door block's model (the cells at the meeting edge striped, half a
     * block wide).
     */
    public static class Door implements BlockEntityRenderer<SiloHatchBlockEntity> {
        public Door(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(SiloHatchBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (be.getLevel() == null) return;
            float o = be.open(partial);
            Direction along = be.along();
            BlockRenderDispatcher d = Minecraft.getInstance().getBlockRenderer();
            BlockState plain = ModBlocks.SILO_LID.get().defaultBlockState(), edge = plain.setValue(SiloLidBlock.EDGE, true);
            VertexConsumer vc = buffers.getBuffer(Sheets.solidBlockSheet());
            pose.pushPose();
            pose.translate(0.5, 1, 0.5);
            // local +z along the door's rows, +x across (the way the halves slide apart)
            pose.mulPose(Axis.YP.rotationDegrees(-along.toYRot()));
            for (int side : new int[]{-1, 1}) {
                // cells from the meeting edge outwards: half a block, then four whole ones
                float start = side > 0 ? o : -o;
                float[] widths = {0.5f, 1, 1, 1, 1};
                float a = start;
                for (int k = 0; k < widths.length; k++) {
                    float w = widths[k];
                    float lo = side > 0 ? a : a - w;
                    for (int j = 1; j <= SiloHatchBlockEntity.ROWS; j++) {
                        BlockPos cell = be.getBlockPos().relative(be.across(), Math.round(lo + w / 2)).relative(along, j).above();
                        int l = LevelRenderer.getLightColor(be.getLevel(), cell);
                        pose.pushPose();
                        // the model's x runs 0..1: put it at lo..lo+w across, j-0.5..j+0.5 along
                        pose.translate(lo, 0, j - 0.5);
                        pose.scale(w, 1, 1);
                        if (side > 0 && k == 0) {
                            // the stripes of the edge cell are on its +x side: turn it round on this half so they sit at the seam
                            pose.translate(0.5, 0, 0.5);
                            pose.mulPose(Axis.YP.rotationDegrees(180));
                            pose.translate(-0.5, 0, -0.5);
                        }
                        d.getModelRenderer().renderModel(pose.last(), vc, k == 0 ? edge : plain, d.getBlockModel(k == 0 ? edge : plain),
                                1f, 1f, 1f, l, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.solid());
                        pose.popPose();
                    }
                    a += side * w;
                }
            }
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(SiloHatchBlockEntity be) {
            return new AABB(be.getBlockPos()).inflate(SiloHatchBlockEntity.REACH + 1, 2, SiloHatchBlockEntity.REACH + 1);
        }

        @Override
        public int getViewDistance() {
            return 192;
        }

        @Override
        public boolean shouldRenderOffScreen(SiloHatchBlockEntity be) {
            return true;
        }
    }

    /** The missile in flight: on its booster with the flame, then with the wings out. */
    public static class Flight extends EntityRenderer<CruiseMissileEntity> {
        private final Mesh mesh;

        public Flight(EntityRendererProvider.Context ctx) {
            super(ctx);
            mesh = new Mesh(ctx::bakeLayer);
            shadowRadius = 0f;
        }

        @Override
        public void render(CruiseMissileEntity e, float entityYaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            float yaw = Mth.rotLerp(pt, e.yRotO, e.getYRot());
            float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            // a slow roll while it climbs on the booster
            if (e.stage() == 0) pose.mulPose(Axis.ZP.rotationDegrees((e.tickCount + pt) * 2f));
            mesh.render(pose, buffers, light, e.wings(pt), e.stage() == 0, e.stage() == 0);
            pose.popPose();
            super.render(e, entityYaw, pt, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(CruiseMissileEntity e) {
            return TEXTURE;
        }

        @Override
        public boolean shouldRender(CruiseMissileEntity e, net.minecraft.client.renderer.culling.Frustum f, double x, double y, double z) {
            return e.shouldRenderAtSqrDistance(e.distanceToSqr(x, y, z)) && f.isVisible(e.getBoundingBoxForCulling());
        }

        /** Where the flame is: for the light it throws (see ExplosionFx). */
        static Vec3 tail(CruiseMissileEntity e) {
            return e.position().subtract(e.heading().scale(CruiseMissileEntity.BOOSTER_TAIL));
        }
    }
}
