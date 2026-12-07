package de.modernarms.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.infantry.Infantry;
import de.modernarms.infantry.StancePayload;
import de.modernarms.infantry.StanceSyncPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

/**
 * Client side of the infantry stances: Z lies down and gets up again (so does jumping), holding the lean key with
 * A or D leans round a corner instead of side-stepping. The view tilts and slides with the lean (the camera is moved
 * in {@code CameraMixin}); other players are drawn leaning too. Being pinned down darkens the edges of the screen and
 * makes the view twitch.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class InfantryClient {
    private InfantryClient() {}

    private static final ResourceLocation VIGNETTE = ModernArms.id("textures/misc/suppression.png");

    /** What we last told the server. */
    private static boolean sentProne;
    private static int sentLean;
    /** Smoothed lean of the local player (-1..1) and of the others, for drawing. */
    private static float lean, leanO;
    private static final Map<Integer, float[]> OTHERS = new HashMap<>();
    /** Smoothed strength of the suppression overlay (0..1). */
    private static float pinned, pinnedO;

    public static void synced(StanceSyncPayload p) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(p.entity()) instanceof Player pl)) return;
        Infantry.synced(pl, p.prone(), p.lean());
        if (pl == Minecraft.getInstance().player) {
            sentProne = p.prone();
            sentLean = p.lean();
        }
    }

    /** The lean the camera and the shot use this frame (-1..1). */
    public static float lean(float pt) {
        return Mth.lerp(pt, leanO, lean);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        leanO = lean;
        pinnedO = pinned;
        if (p == null) return;
        boolean prone = Infantry.proneChosen(p);
        while (ModKeys.PRONE.consumeClick()) prone = !prone && Infantry.canLieDown(p);
        if (prone && mc.options.keyJump.isDown() && mc.screen == null) prone = false;
        if (prone && (p.isInWaterOrBubble() || p.isPassenger() || p.isFallFlying() || p.getAbilities().flying)) prone = false;
        int want = 0;
        if (!prone && mc.screen == null && ModKeys.LEAN.isDown() && Infantry.canLean(p)) {
            if (mc.options.keyLeft.isDown()) want--;
            if (mc.options.keyRight.isDown()) want++;
        }
        if (prone != Infantry.proneChosen(p)) Infantry.setProne(p, prone);
        if (prone) p.setSprinting(false);
        Infantry.setLean(p, want);
        if (prone != sentProne || want != sentLean) {
            sentProne = prone;
            sentLean = want;
            PacketDistributor.sendToServer(new StancePayload(prone, (byte) want));
        }
        lean += (want - lean) * 0.35f;
        if (Math.abs(lean) < 0.01f) lean = 0;
        for (Player other : mc.level.players()) {
            if (other == p) continue;
            float[] l = OTHERS.computeIfAbsent(other.getId(), k -> new float[2]);
            l[1] = l[0];
            l[0] += (Infantry.lean(other) - l[0]) * 0.35f;
        }
        int s = Infantry.suppression(p);
        float target = s < 0 ? 0f : 0.35f + 0.65f * (s + 1) / (Infantry.SUPPRESSION_MAX + 1f);
        pinned += (target - pinned) * (target > pinned ? 0.5f : 0.08f);
    }

    /** Leaning: A and D tilt the body instead of side-stepping. Lying flat: crawling is slower still. */
    @SubscribeEvent
    public static void input(MovementInputUpdateEvent e) {
        if (!(e.getEntity() instanceof LocalPlayer p)) return;
        var in = e.getInput();
        if (Infantry.lean(p) != 0) {
            in.left = in.right = false;
            in.leftImpulse = 0;
        }
        if (Infantry.proneChosen(p)) {
            in.jumping = false;
            in.forwardImpulse *= 0.7f;
            in.leftImpulse *= 0.7f;
        }
    }

    /** The view rolls with the lean and twitches under fire. */
    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || e.getCamera().getEntity() != mc.player || !mc.options.getCameraType().isFirstPerson()) return;
        float pt = (float) e.getPartialTick();
        float l = lean(pt);
        if (l != 0f) e.setRoll(e.getRoll() + l * Infantry.LEAN_ROLL);
        float s = Mth.lerp(pt, pinnedO, pinned);
        if (s > 0.02f) {
            float t = (mc.player.tickCount + pt) * 0.9f;
            e.setPitch(e.getPitch() + (Mth.sin(t * 1.7f) + Mth.sin(t * 3.1f) * 0.5f) * 0.25f * s);
            e.setYaw(e.getYaw() + Mth.sin(t * 2.3f + 1f) * 0.2f * s);
        }
    }

    /** Where the first-person camera sits while leaning (called from CameraMixin). */
    public static Vec3 cameraOffset(Player p, float pt) {
        float l = lean(pt);
        return l == 0f ? Vec3.ZERO : Infantry.leanOffset(p, l);
    }

    /** Other players (and yourself in third person) lean their whole body from the feet. */
    @SubscribeEvent
    public static void renderPre(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        float pt = e.getPartialTick();
        float l = p == Minecraft.getInstance().player ? lean(pt) : others(p, pt);
        if (l == 0f) return;
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        float body = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(-body));
        pose.mulPose(Axis.ZP.rotationDegrees(-l * 16f));
        pose.mulPose(Axis.YP.rotationDegrees(body));
        leaning.put(p.getId(), true);
    }

    private static final Map<Integer, Boolean> leaning = new HashMap<>();

    @SubscribeEvent
    public static void renderPost(RenderPlayerEvent.Post e) {
        if (leaning.remove(e.getEntity().getId()) != null) e.getPoseStack().popPose();
    }

    private static float others(Player p, float pt) {
        float[] l = OTHERS.get(p.getId());
        return l == null ? 0f : Mth.lerp(pt, l[1], l[0]);
    }

    /** Pinned down: the edges of the screen close in. */
    public static void renderSuppression(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float s = Mth.lerp(dt.getGameTimeDeltaPartialTick(false), pinnedO, pinned);
        if (s < 0.02f) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1f, 1f, 1f, Math.min(1f, s));
        g.blit(VIGNETTE, 0, 0, g.guiWidth(), g.guiHeight(), 0f, 0f, 256, 256, 256, 256);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableDepthTest();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        Infantry.clearClient();
        OTHERS.clear();
        sentProne = false;
        sentLean = 0;
        lean = leanO = pinned = pinnedO = 0;
    }
}
