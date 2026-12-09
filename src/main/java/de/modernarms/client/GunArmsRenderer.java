package de.modernarms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.client.model.CompositeGunModel;
import de.modernarms.client.model.GunModels;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * First person view of a held gun: both of the player's arms (with their skin) hold the weapon - the firing hand on
 * the grip, the support hand on the handguard / foregrip - and the reload is animated: the support hand pulls the
 * magazine out, fetches a fresh one and seats it (and works the charging handle after an empty reload), or feeds
 * single rounds into shotguns and the bolt action rifle.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class GunArmsRenderer {
    /** Arm thickness relative to the vanilla arm (vanilla arms look like logs next to a rifle). */
    private static final float ARM_WIDTH = 0.42f;
    /** Pixel along the arm (0 = shoulder joint, 12 = end of the hand) that is placed on the hold point. */
    private static final float HOLD_PX = 9.5f;
    /** Where the arms come from, in view space of a right handed player (x right, y up, -z forward). */
    private static final Vector3f MAIN_SHOULDER = new Vector3f(0.50f, -0.76f, -0.26f);
    private static final Vector3f SUPPORT_SHOULDER = new Vector3f(-0.46f, -0.78f, -0.32f);

    private GunArmsRenderer() {}

    /** Result of the reload animation: magazine offset, support hand target and a loose round (all hand space). */
    record Anim(Vector3f magOffset, Vector3f supportHand, Vector3f round, boolean split, float magAngle, Vector3f pivot) {
        Anim(Vector3f magOffset, Vector3f supportHand, Vector3f round, boolean split) {
            this(magOffset, supportHand, round, split, 0f, null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        ItemStack main = p.getMainHandItem();
        GunStats st = GunHelper.stats(main);
        if (st == null) return;
        GunRigInfo.Rig rig = GunRigInfo.get(st.id());
        if (rig == null) return;
        // the support hand is on the gun: no floating off-hand item
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        render(mc, p, main, st, rig, e);
    }

    private static void render(Minecraft mc, LocalPlayer p, ItemStack main, GunStats st, GunRigInfo.Rig rig, RenderHandEvent e) {
        PoseStack ps = e.getPoseStack();
        MultiBufferSource buf = e.getMultiBufferSource();
        int light = e.getPackedLight();
        float partial = e.getPartialTick();
        HumanoidArm arm = p.getMainArm();
        boolean right = arm == HumanoidArm.RIGHT;
        ItemDisplayContext ctx = right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        GunData data = GunHelper.data(main);

        // quick attachment menu: the gun is drawn as it will be (or as it is once the attachment is off)
        float ap = ClientGunState.attachProgress(partial);
        AttachmentType att = ap > 0f || ClientGunState.attachHold > 0 ? attachment(ClientGunState.attachType) : null;
        ItemStack shown = main;
        if (att != null) {
            boolean on = ClientGunState.attachInstall && (ap <= 0f || ap >= 0.8f);
            GunData want = on ? data.withAttachment(att) : without(data, att);
            if (!want.attachments().equals(data.attachments())) {
                shown = main.copy();
                GunHelper.setData(shown, want);
                data = want;
            }
        }

        Matrix4f viewInv = new Matrix4f(ps.last().pose()).invert();
        ps.pushPose();
        IClientItemExtensions.of(main).applyForgeHandTransform(ps, p, arm, main, partial, e.getEquipProgress(), e.getSwingProgress());
        if (ap > 0f) tilt(ps, ap, right, att);
        Matrix4f handToView = new Matrix4f(viewInv).mul(ps.last().pose());

        Anim anim = animate(st, rig, data, ClientGunState.reloadProgress(partial), right);
        GunModels.Parts parts = GunModels.parts(st.id());
        if (anim.split() && parts != null) {
            renderSplit(mc, shown, ctx, !right, ps, buf, light, data, parts, anim);
        } else {
            mc.getItemRenderer().renderStatic(p, shown, ctx, !right, ps, buf, p.level(), light, OverlayTexture.NO_OVERLAY,
                    p.getId() + ctx.ordinal());
        }
        if (anim.round() != null) renderRound(mc, p, st, data, ps, buf, light, anim.round());
        if (ap > 0f && att != null && parts != null && parts.attachments().get(att) != null) {
            Vector3f hand = renderAttaching(mc, p, main, ctx, !right, ps, buf, light, st, rig, parts, att, ap, anim.supportHand(), right);
            if (hand != null) anim = new Anim(anim.magOffset(), hand, anim.round(), anim.split(), anim.magAngle(), anim.pivot());
        }
        ps.popPose();

        if (p.isInvisible()) return;
        // "clean" mode: the arms drop out of view while aiming down sights (not while reloading)
        float drop = 0f;
        if (de.modernarms.ClientConfig.armsMode() == de.modernarms.ClientConfig.ArmsMode.HIDE_WHEN_AIMING
                && ClientGunState.reloadProgress(partial) <= 0f && ap <= 0f) {
            drop = ease(ClientGunState.aim(partial) / 0.6f);
            if (drop >= 0.999f) return;
        }
        EntityRenderer<? super LocalPlayer> r = mc.getEntityRenderDispatcher().getRenderer(p);
        if (!(r instanceof PlayerRenderer pr)) return;
        Vector3f grip = handToView.transformPosition(vec(rig.grip()));
        Vector3f support = handToView.transformPosition(anim.supportHand());
        float side = right ? 1f : -1f;
        Vector3f mainShoulder = new Vector3f(MAIN_SHOULDER.x * side, MAIN_SHOULDER.y, MAIN_SHOULDER.z);
        Vector3f supportShoulder = new Vector3f(SUPPORT_SHOULDER.x * side, SUPPORT_SHOULDER.y, SUPPORT_SHOULDER.z);
        if (drop > 0f) {
            Vector3f away = new Vector3f(0f, -0.55f * drop, 0.12f * drop);
            for (Vector3f v : new Vector3f[]{grip, support, mainShoulder, supportShoulder}) v.add(away);
        }
        renderArm(ps, buf, light, p, pr, right, grip, mainShoulder);
        renderArm(ps, buf, light, p, pr, !right, support, supportShoulder);
    }

    /** Gun without its magazine, and the magazine (incl. an extended magazine) moved by the animation. */
    private static void renderSplit(Minecraft mc, ItemStack stack, ItemDisplayContext ctx, boolean leftHand, PoseStack ps,
                                    MultiBufferSource buf, int light, GunData data, GunModels.Parts parts, Anim anim) {
        Vector3f magOffset = anim.magOffset();
        List<BakedModel> bodyExtras = new ArrayList<>(), magExtras = new ArrayList<>();
        for (AttachmentType t : data.attachments()) {
            BakedModel m = parts.attachments().get(t);
            if (m == null) continue;
            (t == AttachmentType.EXTENDED_MAG ? magExtras : bodyExtras).add(m);
        }
        var ir = mc.getItemRenderer();
        ir.render(stack, ctx, leftHand, ps, buf, light, OverlayTexture.NO_OVERLAY, new CompositeGunModel(parts.body(), bodyExtras));
        ps.pushPose();
        ps.translate(magOffset.x, magOffset.y, magOffset.z);
        if (anim.magAngle() != 0f && anim.pivot() != null) {
            // break action: the barrel group tips down around the hinge pin
            Vector3f h = anim.pivot();
            ps.translate(h.x, h.y, h.z);
            ps.mulPose(com.mojang.math.Axis.XP.rotation(anim.magAngle()));
            ps.translate(-h.x, -h.y, -h.z);
        }
        ir.render(stack, ctx, leftHand, ps, buf, light, OverlayTexture.NO_OVERLAY, new CompositeGunModel(parts.mag(), magExtras));
        ps.popPose();
    }

    private static void renderRound(Minecraft mc, LocalPlayer p, GunStats st, GunData data, PoseStack ps,
                                    MultiBufferSource buf, int light, Vector3f at) {
        var item = BuiltInRegistries.ITEM.get(ModernArms.id(data.ammoKind().itemId(st.caliber())));
        if (item == Items.AIR) return;
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.scale(0.09f, 0.09f, 0.09f);
        mc.getItemRenderer().renderStatic(new ItemStack(item), ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY,
                ps, buf, p.level(), 0);
        ps.popPose();
    }

    // ------------------------------------------------------------------ fitting an attachment by hand

    private static AttachmentType attachment(String id) {
        for (AttachmentType t : AttachmentType.values()) if (t.id().equals(id)) return t;
        return null;
    }

    private static GunData without(GunData d, AttachmentType t) {
        GunData out = d.withoutAttachments();
        for (AttachmentType a : d.attachments()) if (a != t) out = out.withAttachment(a);
        return out;
    }

    /** 0 → 1 over the first part of the work, 1 while the hands are at it, back to 0 at the end. */
    private static float envelope(float r) {
        return ease(Math.min(1f, Math.min(r / 0.18f, (1f - r) / 0.18f)));
    }

    /** The gun comes in towards the middle and rolls over a little, so the hands can get at the mount. */
    private static void tilt(PoseStack ps, float r, boolean right, AttachmentType t) {
        float e = envelope(r), side = right ? 1f : -1f;
        float roll = t != null && t.slot() == de.modernarms.attachment.AttachmentSlot.SIDE ? 38f : 22f;
        ps.translate(-0.17f * e * side, 0.07f * e, 0.06f * e);
        ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(roll * e * side));
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-16f * e * side));
    }

    /** Where an attachment sits on the gun, in hand space (cached per gun, attachment and hand). */
    private static final java.util.Map<String, Vector3f> MOUNTS = new java.util.HashMap<>();

    private static Vector3f mount(BakedModel gunModel, BakedModel attModel, ItemDisplayContext ctx, boolean leftHand, String key) {
        return MOUNTS.computeIfAbsent(key, k -> {
            Vector3f c = de.modernarms.client.ui.Preview3D.centre(attModel);
            if (c == null) return null;
            PoseStack t = new PoseStack();
            gunModel.applyTransform(ctx, t, leftHand);
            t.translate(-0.5f, -0.5f, -0.5f);
            return t.last().pose().transformPosition(c);
        });
    }

    /**
     * The support hand fetches the attachment from below, brings it up to its mount and slides it on - or slides it
     * off and puts it away. Draws the loose attachment; returns where the support hand is (hand space).
     */
    private static Vector3f renderAttaching(Minecraft mc, LocalPlayer p, ItemStack main, ItemDisplayContext ctx, boolean leftHand,
                                            PoseStack ps, MultiBufferSource buf, int light, GunStats st, GunRigInfo.Rig rig,
                                            GunModels.Parts parts, AttachmentType t, float r, Vector3f rest, boolean right) {
        BakedModel gunModel = mc.getItemRenderer().getModel(main, p.level(), p, 0);
        BakedModel attModel = parts.attachments().get(t);
        Vector3f mount = mount(gunModel, attModel, ctx, leftHand, st.id() + "/" + t.id() + "/" + leftHand);
        if (mount == null) return null;
        float side = right ? 1f : -1f;
        Vector3f in = switch (t.slot()) {
            case OPTIC -> new Vector3f(0f, 0.13f, 0.02f);
            case MUZZLE -> new Vector3f(0f, 0f, -0.17f);
            case UNDERBARREL -> new Vector3f(0f, -0.13f, 0.02f);
            case MAGAZINE -> vec(rig.magDir()).mul(0.15f);
            case SIDE -> new Vector3f((mount.x >= vec(rig.grip()).x * side ? 0.13f : -0.13f), 0.01f, 0f);
        };
        Vector3f near = new Vector3f(mount).add(in);
        Vector3f away = new Vector3f(mount).add(-0.08f * side, -0.6f, 0.18f);
        Vector3f grip = new Vector3f(0f, -0.035f, 0.025f);
        Vector3f pos;
        Vector3f hand;
        if (ClientGunState.attachInstall) {
            if (r < 0.2f) {
                pos = null;
                hand = lerp(rest, new Vector3f(away).add(grip), ease(r / 0.2f));
            } else if (r < 0.55f) {
                pos = lerp(away, near, ease((r - 0.2f) / 0.35f));
                hand = new Vector3f(pos).add(grip);
            } else if (r < 0.8f) {
                pos = lerp(near, mount, ease((r - 0.55f) / 0.25f));
                hand = new Vector3f(pos).add(grip);
            } else {
                pos = null; // on the gun now (drawn with it)
                hand = lerp(new Vector3f(mount).add(grip), rest, ease((r - 0.8f) / 0.2f));
            }
        } else {
            if (r < 0.2f) {
                pos = new Vector3f(mount);
                hand = lerp(rest, new Vector3f(mount).add(grip), ease(r / 0.2f));
            } else if (r < 0.45f) {
                pos = lerp(mount, near, ease((r - 0.2f) / 0.25f));
                hand = new Vector3f(pos).add(grip);
            } else if (r < 0.8f) {
                pos = lerp(near, away, ease((r - 0.45f) / 0.35f));
                hand = new Vector3f(pos).add(grip);
            } else {
                pos = null;
                hand = lerp(new Vector3f(away).add(grip), rest, ease((r - 0.8f) / 0.2f));
            }
        }
        if (pos != null) {
            ps.pushPose();
            ps.translate(pos.x - mount.x, pos.y - mount.y, pos.z - mount.z);
            mc.getItemRenderer().render(main, ctx, leftHand, ps, buf, light, OverlayTexture.NO_OVERLAY,
                    de.modernarms.client.model.CompositeGunModel.only(gunModel, attModel));
            ps.popPose();
        }
        return hand;
    }

    // ------------------------------------------------------------------ reload animation

    static Anim animate(GunStats st, GunRigInfo.Rig rig, GunData d, float r, boolean right) {
        Vector3f rest = vec(d.has(AttachmentType.GRIP) ? rig.vgrip() : rig.support());
        if (!right) rest.x = -rest.x;
        if (r <= 0f) return new Anim(new Vector3f(), rest, null, false);

        if (st.breakAction() && rig.breaks()) return animateBreak(rig, rest, r, right);

        if (st.singleShellReload() || !rig.hasMag()) {
            // round by round: fetch a round from the belt pouch and push it into the loading port
            float u = st.singleShellReload() ? r : (r * 3f) % 1f;
            Vector3f port = vec(rig.port());
            Vector3f pouch = new Vector3f(port).add(-0.06f, -0.5f, 0.18f);
            Vector3f below = new Vector3f(port).add(0f, -0.07f, 0.02f);
            Vector3f hand, round = null;
            if (u < 0.3f) {
                hand = lerp(rest, pouch, ease(u / 0.3f));
            } else if (u < 0.65f) {
                hand = lerp(pouch, below, ease((u - 0.3f) / 0.35f));
                round = new Vector3f(hand);
            } else if (u < 0.85f) {
                float t = ease((u - 0.65f) / 0.2f);
                hand = lerp(below, port, t);
                if (t < 0.8f) round = new Vector3f(hand);
            } else {
                hand = lerp(port, rest, ease((u - 0.85f) / 0.15f));
            }
            return new Anim(new Vector3f(), hand, round, false);
        }

        int total = Math.max(1, ClientGunState.reloadTotal);
        boolean empty = d.ammo() == 0;
        float extra = empty ? st.emptyReloadExtraTicks() : 0f;
        float a = Math.max(0.2f, 0.6f * (total - extra) / total); // magazine seated (server plays MAG_IN here)
        float charge = 1f - 4f / total;                              // slide / charging handle sound

        Vector3f dir = vec(rig.magDir());
        Vector3f out = new Vector3f(dir).mul(rig.magLength() * 1.15f);
        Vector3f away = new Vector3f(out).add(0f, -0.75f, 0.25f);
        Vector3f bottom = vec(rig.magBottom());
        Vector3f offset;
        Vector3f hand;
        if (r < 0.12f * a) {
            offset = new Vector3f();
            hand = lerp(rest, bottom, ease(r / (0.12f * a)));
        } else if (r < 0.32f * a) {
            offset = lerp(new Vector3f(), out, ease((r - 0.12f * a) / (0.2f * a)));
            hand = new Vector3f(bottom).add(offset);
        } else if (r < 0.5f * a) {
            offset = lerp(out, away, ease((r - 0.32f * a) / (0.18f * a)));
            hand = new Vector3f(bottom).add(offset);
        } else if (r < 0.62f * a) {
            offset = new Vector3f(away);  // swapping magazines below the screen
            hand = new Vector3f(bottom).add(offset);
        } else if (r < 0.85f * a) {
            offset = lerp(away, out, ease((r - 0.62f * a) / (0.23f * a)));
            hand = new Vector3f(bottom).add(offset);
        } else if (r < a) {
            offset = lerp(out, new Vector3f(), ease((r - 0.85f * a) / (0.15f * a)));
            hand = new Vector3f(bottom).add(offset);
        } else {
            offset = new Vector3f();
            float back = Math.min(1f, a + 0.15f);
            if (r < back) {
                // short push on the magazine, then back to the handguard
                float t = (r - a) / (back - a);
                Vector3f push = new Vector3f(bottom).sub(new Vector3f(dir).mul(0.015f * Mth.sin(t * Mth.PI)));
                hand = lerp(push, rest, ease(Math.max(0f, t * 1.6f - 0.6f)));
            } else {
                hand = new Vector3f(rest);
            }
            if (empty && charge > back) {
                Vector3f handle = vec(rig.charge());
                if (!right) handle.x = -handle.x;
                Vector3f pulled = new Vector3f(handle).add(0f, 0f, 0.07f);
                float t0 = Math.max(back, charge - 0.14f);
                if (r >= t0 && r < charge) hand = lerp(rest, handle, ease((r - t0) / (charge - t0)));
                else if (r >= charge && r < charge + 0.05f) hand = lerp(handle, pulled, ease((r - charge) / 0.05f));
                else if (r >= charge + 0.05f) hand = lerp(pulled, rest, ease(Math.min(1f, (r - charge - 0.05f) / 0.1f)));
            }
        }
        return new Anim(offset, hand, null, true);
    }

    /** Break-open reload: tip the barrels down, thumb two fresh shells into the chambers, snap the action shut. */
    private static Anim animateBreak(GunRigInfo.Rig rig, Vector3f rest, float r, boolean right) {
        Vector3f hinge = vec(rig.hinge());
        float open = -0.66f; // ~38 degrees, muzzle down
        float angle;
        if (r < 0.12f) angle = open * ease(r / 0.12f);
        else if (r < 0.78f) angle = open;
        else angle = open * (1f - ease((r - 0.78f) / 0.13f));
        // the support hand rides on the forend while the barrels move
        Vector3f forend = rotX(rest, hinge, angle);
        Vector3f port = rotX(vec(rig.port()), hinge, open);
        if (!right) port.x = -port.x;
        Vector3f pouch = new Vector3f(port).add(-0.08f, -0.45f, 0.2f);
        Vector3f below = new Vector3f(port).add(0f, 0.05f, 0.09f);
        Vector3f hand, round = null;
        if (r < 0.12f || r >= 0.78f) {
            hand = forend;
        } else if (r < 0.28f) {
            hand = lerp(forend, pouch, ease((r - 0.12f) / 0.16f));
        } else if (r < 0.48f) {
            hand = lerp(pouch, below, ease((r - 0.28f) / 0.2f));
            round = new Vector3f(hand);
        } else if (r < 0.6f) {
            float t = ease((r - 0.48f) / 0.12f);
            hand = lerp(below, port, t);
            if (t < 0.85f) round = new Vector3f(hand);
        } else {
            hand = lerp(port, forend, ease((r - 0.6f) / 0.18f));
        }
        return new Anim(new Vector3f(), hand, round, true, angle, hinge);
    }

    private static Vector3f rotX(Vector3f p, Vector3f pivot, float angle) {
        return new Vector3f(p).sub(pivot).rotateX(angle).add(pivot);
    }

    // ------------------------------------------------------------------ arms

    private static void renderArm(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, PlayerRenderer pr,
                                  boolean rightArm, Vector3f hand, Vector3f shoulder) {
        PlayerModel<AbstractClientPlayer> model = pr.getModel();
        ModelPart arm = rightArm ? model.rightArm : model.leftArm;
        ModelPart sleeve = rightArm ? model.rightSleeve : model.leftSleeve;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        // centre of the arm cube in x (wide: 4 px, slim: 3 px; right arm grows to -x, left arm to +x)
        float cx = (rightArm ? -1f : 1f) * (slim ? 0.5f : 1f);

        Vector3f d = new Vector3f(hand).sub(shoulder);
        float len = d.length();
        if (len < 1.0e-3f) return;
        d.div(len);
        ps.pushPose();
        ps.translate(hand.x, hand.y, hand.z);
        ps.mulPose(new Quaternionf().rotationTo(0f, 1f, 0f, d.x, d.y, d.z));
        // turn the back of the hand outwards
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(rightArm ? -70f : 70f));
        ps.scale(ARM_WIDTH, len / (HOLD_PX / 16f), ARM_WIDTH);
        ps.translate(-cx / 16f, -HOLD_PX / 16f, 0f);

        PartPose armPose = arm.storePose(), sleevePose = sleeve.storePose();
        boolean armVis = arm.visible, sleeveVis = sleeve.visible;
        arm.loadPose(PartPose.ZERO);
        sleeve.loadPose(PartPose.ZERO);
        arm.visible = true;
        sleeve.visible = p.isModelPartShown(rightArm ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
        ResourceLocation skin = p.getSkin().texture();
        arm.render(ps, buf.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        sleeve.render(ps, buf.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        arm.loadPose(armPose);
        sleeve.loadPose(sleevePose);
        arm.visible = armVis;
        sleeve.visible = sleeveVis;
        ps.popPose();
    }

    // ------------------------------------------------------------------ helpers

    private static Vector3f vec(float[] a) {
        return new Vector3f(a[0], a[1], a[2]);
    }

    private static Vector3f lerp(Vector3f a, Vector3f b, float t) {
        return new Vector3f(a).lerp(b, t);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
