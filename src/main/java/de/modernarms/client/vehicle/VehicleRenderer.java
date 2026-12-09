package de.modernarms.client.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.client.model.VehicleModels;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Draws a vehicle from its generated mesh (see tools/gen_vehicles.py): hull tilted to the terrain, turret and gun
 * aimed, the barrel recoiling, wheels spinning and steering, track cleats running, upgrade parts shown only when
 * installed. Animated parts are found by naming convention: turret, gun, recoil, pitch_* (elevate with the gun),
 * wheel_* (spin), tread_l / tread_r (slide), upg_* / alt_* (toggled).
 */
public class VehicleRenderer extends EntityRenderer<VehicleEntity> {
    private static final Map<VehicleType, ModelLayerLocation> LAYERS = new EnumMap<>(VehicleType.class);
    /** Must match TREAD_PITCH in gen_vehicles.py (blocks). */
    private static final float TREAD_PITCH = 0.1875f;
    private static final float UNITS = 32f; // mesh units per block

    static {
        for (VehicleType t : VehicleType.values()) LAYERS.put(t, new ModelLayerLocation(ModernArms.id(t.id), "main"));
    }

    private final VehicleType type;
    private final ModelPart root, turret, gun, recoilPart, rotorMain, rotorTail, bipod, radar;
    /** The afterburner flame inside the nozzle: drawn a second time, glowing. */
    private ModelPart burner;
    /** Landing craft bow ramp (hinged at its lower edge) and how far it folds down. */
    private final ModelPart ramp;
    /** Pusher propeller of an aeroplane (spins around the length axis). */
    private final ModelPart prop;
    /** A turboprop's propellers (prop_0, prop_1, ...). */
    private final java.util.List<ModelPart> props = new java.util.ArrayList<>();
    /** A quadcopter's lifting propellers (lift_0, lift_1, ...), turning about the vertical. */
    private final java.util.List<ModelPart> lifts = new java.util.ArrayList<>();
    /** A tilt-rotor's engine nacelles, swinging from straight up to forward. */
    private ModelPart nacelleL, nacelleR;
    /** Transport helicopter: a gun in each side door. */
    private ModelPart doorGunR, doorGunL, ropeR, ropeL;
    /** Length of the rope stub in the model, model units (the renderer stretches it to the ground). */
    private static final double ROPE_STUB = 0.1;
    private static final float RAMP_ANGLE = 104f, REAR_RAMP_ANGLE = 24f;
    /** Mortar bipod: distance of its collar along the tube (blocks); modelled for this elevation (tools/gen_vehicles.py). */
    private final float bipodCollar;
    private static final float BIPOD_MODEL_ELEVATION = 60f;
    private final float recoilZ, recoilLength;
    private final List<ModelPart> pitchParts = new ArrayList<>();
    private final List<Wheel> wheels = new ArrayList<>();
    private final List<Tread> treads = new ArrayList<>();
    /** Parts that are only drawn in some configurations. */
    private final List<Toggle> toggles = new ArrayList<>();
    private final ResourceLocation texture;

    private record Toggle(ModelPart part, Predicate<VehicleEntity> visible) {}

    /** Each upgrade part with the parts it hangs from (root first, the part itself last), for drawing it on its own. */
    private final Map<String, List<ModelPart>> chains = new HashMap<>();

    /**
     * The configurator's "try it on": this vehicle (entity id) is drawn with this upgrade's parts as a see-through
     * ghost while it is not fitted. -1: none.
     */
    public static int ghostEntity = -1;
    public static VehicleUpgrade ghostUpgrade;

    /** side: -1 left track, 1 right track, 0 wheeled (steer = front wheel). */
    private record Wheel(ModelPart part, int side, boolean steer) {}

    private record Tread(ModelPart part, int side, float z0) {}

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (VehicleType t : VehicleType.values()) e.registerLayerDefinition(LAYERS.get(t), VehicleModels.LAYERS.get(t.id));
    }

    public VehicleRenderer(EntityRendererProvider.Context ctx, VehicleType type) {
        super(ctx);
        this.type = type;
        this.shadowRadius = type.width * 0.55f;
        this.texture = ModernArms.id("textures/entity/vehicle/" + type.id + ".png");
        root = ctx.bakeLayer(LAYERS.get(type)).getChild("root");
        Map<String, ModelPart> byName = new HashMap<>();
        for (String path : VehicleModels.PATHS.get(type.id)) {
            ModelPart p = root;
            for (String seg : path.split("/")) p = p.getChild(seg);
            String name = path.substring(path.lastIndexOf('/') + 1);
            byName.put(name, p);
            if (name.startsWith("upg_")) {
                List<ModelPart> chain = new ArrayList<>();
                chain.add(root);
                ModelPart q = root;
                for (String seg : path.split("/")) chain.add(q = q.getChild(seg));
                chains.put(name, chain);
            }
            boolean top = path.indexOf('/') < 0;
            if (name.startsWith("pitch_")) pitchParts.add(p);
            if (top && name.startsWith("wheel_")) {
                int side = !type.tracked ? 0 : name.startsWith("wheel_l") ? -1 : 1;
                wheels.add(new Wheel(p, side, !type.tracked && name.startsWith("wheel_f")));
            }
            if (top && name.startsWith("tread_")) treads.add(new Tread(p, name.equals("tread_l") ? -1 : 1, p.z));
        }
        turret = byName.get("turret");
        gun = byName.get("gun");
        recoilPart = byName.get("recoil");
        rotorMain = byName.get("rotor_main");
        rotorTail = byName.get("rotor_tail");
        bipod = byName.get("bipod");
        bipodCollar = bipod != null ? bipod.z / UNITS : 0f;
        recoilZ = recoilPart != null ? recoilPart.z : 0f;
        recoilLength = type.recoilLength * UNITS;
        radar = byName.get("radar");
        ramp = byName.get("ramp");
        prop = byName.get("prop");
        for (int i = 0; byName.get("prop_" + i) != null; i++) props.add(byName.get("prop_" + i));
        for (int i = 0; byName.get("lift_" + i) != null; i++) lifts.add(byName.get("lift_" + i));
        nacelleL = byName.get("nacelle_l");
        nacelleR = byName.get("nacelle_r");
        doorGunR = byName.get("door_gun_r");
        doorGunL = byName.get("door_gun_l");
        ropeR = byName.get("rope_r");
        ropeL = byName.get("rope_l");
        // drone missiles under the wings: as many as are loaded
        for (int i = 0; i < 2; i++) {
            ModelPart m = byName.get("msl_" + i);
            int n = i;
            if (m != null) toggles.add(new Toggle(m, v -> n < v.getAmmo(VehicleWeapon.HELLFIRE)));
        }
        // bombs on the pylons: as many as are loaded
        for (int i = 0; i < 8; i++) {
            ModelPart m = byName.get("bomb_" + i);
            int n = i;
            if (m != null) toggles.add(new Toggle(m, v -> n < v.getAmmo(VehicleWeapon.BOMB)));
        }
        // a jet folds its landing gear away once it is up, the afterburner flame shows while it burns
        if (type.jet() || type.tiltrotor) {
            for (Map.Entry<String, ModelPart> e : byName.entrySet()) {
                String n = e.getKey();
                if ((n.startsWith("gear_") || n.startsWith("wheel_")) && !n.contains("_s")) toggles.add(new Toggle(e.getValue(), VehicleEntity::gearDown));
            }
            burner = byName.get("burner");
            if (burner != null) toggles.add(new Toggle(burner, VehicleEntity::afterburning));
        }
        for (VehicleUpgrade u : VehicleUpgrade.values()) {
            if (u.type != type) continue;
            for (String name : u.parts) {
                ModelPart p = byName.get(name);
                if (p != null) toggles.add(new Toggle(p, v -> v.has(u)));
            }
        }
        // rockets sitting in the pod's tubes: they leave from tube 0 on, and only as many as the truck carries
        for (int i = 0; i < VehicleEntity.POD_TUBES; i++) {
            ModelPart r = byName.get("rkt_" + i);
            int tube = i;
            if (r == null) continue;
            if (type.weapons.contains(VehicleWeapon.TACTICAL)) toggles.add(new Toggle(r, v -> tube < v.getAmmo(VehicleWeapon.TACTICAL)));
            else toggles.add(new Toggle(r, v -> tube >= v.podFired()
                    && tube < v.podFired() + v.getAmmo(VehicleWeapon.ROCKETS)));
        }
        // canopy glass: seen from the seat it would only be in the way
        ModelPart canopy = byName.get("canopy");
        if (canopy != null) toggles.add(new Toggle(canopy, v -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return !(mc.options.getCameraType().isFirstPerson() && mc.player != null && mc.player.getVehicle() == v);
        }));
        // scout car mast: stowed along the roof, or standing up while the sensor works
        ModelPart up = byName.get("sensor_up"), down = byName.get("sensor_down");
        if (up != null) toggles.add(new Toggle(up, VehicleEntity::sensorOn));
        if (down != null) toggles.add(new Toggle(down, v -> !v.sensorOn()));
        ModelPart mg = byName.get("alt_mg");
        if (mg != null) toggles.add(new Toggle(mg, v -> v.currentWeapon() == VehicleWeapon.HMG));
    }

    @Override
    public void render(VehicleEntity v, float entityYaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        if (VehicleSight.hidesHull(v)) return; // looking out through its sight
        pose.pushPose();
        // glide over the block steps instead of jumping up 1/2 block at a time
        double y = Mth.lerp(pt, v.yOld, v.getY());
        double vy = Mth.lerp(pt, v.prevVisualY, v.visualY);
        if (Math.abs(vy - y) < 2.5) pose.translate(0, vy - y, 0);
        float yaw = Mth.rotLerp(pt, v.yRotO, v.getYRot());
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        float pitch = Mth.lerp(pt, v.prevTiltPitch, v.tiltPitch);
        float roll = Mth.lerp(pt, v.prevTiltRoll, v.tiltRoll);
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        int hurt = v.hurtTicks();
        if (hurt > 0) pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin((hurt - pt) * 2.2f) * hurt * (type.tracked ? 0.05f : 0.12f)));
        pose.scale(-0.5f, -0.5f, 0.5f); // mesh units are 1/32 block, ModelPart works in 1/16

        float turretYaw = Mth.rotLerp(pt, v.prevTurretYaw, v.turretYaw);
        if (turret != null) turret.yRot = Mth.wrapDegrees(turretYaw - yaw) * Mth.DEG_TO_RAD;
        float gunPitch = -Mth.lerp(pt, v.prevGunPitch, v.gunPitch) * Mth.DEG_TO_RAD;
        if (gun != null) gun.xRot = gunPitch;
        for (ModelPart p : pitchParts) p.xRot = gunPitch;
        if (doorGunR != null && doorGunL != null) {
            // the gun in use follows the gunner; the other one stays swung forward against its door frame
            float rel = Mth.wrapDegrees(turretYaw - yaw);
            boolean right = rel >= 0;
            ModelPart used = right ? doorGunR : doorGunL, idle = right ? doorGunL : doorGunR;
            used.yRot = rel * Mth.DEG_TO_RAD;
            used.xRot = gunPitch;
            idle.yRot = (right ? -1 : 1) * (VehicleEntity.DOOR_MIN + 10f) * Mth.DEG_TO_RAD;
            idle.xRot = 0f;
        }
        if (ropeR != null && ropeL != null) {
            // fast-ropes: from the bar over each door down to the ground (the model's rope is a stub ROPE_STUB long)
            boolean out = v.ropesOut();
            ropeR.visible = ropeL.visible = out;
            if (out) {
                float len = (float) ((v.altitude + VehicleEntity.ROPE_TOP * type.scale) / (ROPE_STUB * type.scale));
                ropeR.yScale = ropeL.yScale = Math.max(1f, len);
            }
        }
        if (bipod != null) {
            // the bipod stands upright under its collar and its legs reach down to the ground at any elevation
            bipod.xRot = -gunPitch;
            float pivotY = (float) type.gunPivot.y;
            bipod.yScale = (pivotY + bipodCollar * Mth.sin(gunPitch))
                    / (pivotY + bipodCollar * Mth.sin(BIPOD_MODEL_ELEVATION * Mth.DEG_TO_RAD));
        }
        if (recoilPart != null) {
            float r = Mth.lerp(pt, v.prevRecoil, v.recoil);
            recoilPart.z = recoilZ - r * r * recoilLength;
        }
        float spin = Mth.lerp(pt, v.prevWheelSpin, v.wheelSpin) * Mth.DEG_TO_RAD;
        float steer = Mth.lerp(pt, v.prevSteer, v.steer) * Mth.DEG_TO_RAD;
        float left = Mth.lerp(pt, v.prevTrackLeft, v.trackLeft), right = Mth.lerp(pt, v.prevTrackRight, v.trackRight);
        for (Wheel w : wheels) {
            float a = w.side == 0 ? spin : (float) ((w.side < 0 ? left : right) / type.wheelRadius);
            w.part.xRot = -a;
            w.part.yRot = w.steer ? steer : 0f;
        }
        for (Tread t : treads) {
            float d = t.side < 0 ? left : right;
            // the bottom run stands still on the ground, so it slides backwards relative to the hull
            t.part.z = t.z0 - (d - (float) Math.floor(d / TREAD_PITCH) * TREAD_PITCH) * UNITS;
        }
        for (Toggle t : toggles) t.part.visible = t.visible.test(v);
        if (rotorMain != null) {
            float a = Mth.lerp(pt, v.prevRotorAngle, v.rotorAngle) * Mth.DEG_TO_RAD;
            rotorMain.yRot = -a;
            if (rotorTail != null) rotorTail.xRot = a * 4.7f;
        }

        if (radar != null) radar.yRot = v.sensorOn() || type.defense ? -(v.tickCount + pt) * 0.25f : 0f;
        if (prop != null) prop.zRot = Mth.lerp(pt, v.prevRotorAngle, v.rotorAngle) * Mth.DEG_TO_RAD * 3f;
        for (int i = 0; i < props.size(); i++)
            props.get(i).zRot = (Mth.lerp(pt, v.prevRotorAngle, v.rotorAngle) * 3f + i * 23f) * Mth.DEG_TO_RAD * (i % 2 == 0 ? 1 : -1);
        if (nacelleL != null) {
            float n = Mth.lerp(pt, v.prevNacelle, v.nacelle) * 90f * Mth.DEG_TO_RAD;
            nacelleL.xRot = n;
            nacelleR.xRot = n;
        }
        for (int i = 0; i < lifts.size(); i++)
            lifts.get(i).yRot = (Mth.lerp(pt, v.prevRotorAngle, v.rotorAngle) * 4f + i * 37f) * Mth.DEG_TO_RAD * (i % 2 == 0 ? 1 : -1);
        if (ramp != null) {
            float r = Mth.lerp(pt, v.prevRamp, v.ramp);
            float eased = r * r * (3 - 2 * r);
            ramp.xRot = type.rearRamp ? eased * REAR_RAMP_ANGLE * Mth.DEG_TO_RAD : -eased * RAMP_ANGLE * Mth.DEG_TO_RAD;
        }

        int overlay = OverlayTexture.pack(OverlayTexture.u(0f), OverlayTexture.v(hurt > 4));
        light = cockpitLight(v, light);
        ResourceLocation tex = getTextureLocation(v);
        root.render(pose, buffers.getBuffer(RenderType.entityCutout(tex)), light, overlay);
        if (v.getId() == ghostEntity && ghostUpgrade != null && ghostUpgrade.type == type && !v.has(ghostUpgrade))
            renderGhost(v, ghostUpgrade, pose, buffers, tex, pt);
        if (burner != null && burner.visible)
            burner.render(pose, buffers.getBuffer(RenderType.eyes(tex)), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, overlay);
        pose.popPose();
        if (NavLights.has(type)) {
            pose.pushPose();
            if (Math.abs(vy - y) < 2.5) pose.translate(0, vy - y, 0);
            NavLights.render(v, yaw, pitch, roll, pt, pose, buffers);
            pose.popPose();
        }
        super.render(v, entityYaw, pt, pose, buffers, light);
    }

    /** An upgrade that is not fitted yet, as a pulsing see-through ghost in its place on the model. */
    private void renderGhost(VehicleEntity v, VehicleUpgrade u, PoseStack pose, MultiBufferSource buffers, ResourceLocation tex, float pt) {
        float pulse = 0.5f + 0.5f * Mth.sin((v.tickCount + pt) * 0.18f);
        int color = (150 << 24) | 0x9FE6FF;
        // a see-through copy of the part, and a glow over it that comes and goes
        int g = (int) (40 + 70 * pulse), glow = 0xFF000000 | (g / 3) << 16 | g << 8 | Math.min(255, g + 30);
        int full = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        // one buffer at a time: asking for the second one finishes the first
        ghostPass(u, pose, buffers.getBuffer(RenderType.entityTranslucent(tex)), full, color);
        ghostPass(u, pose, buffers.getBuffer(RenderType.eyes(tex)), full, glow);
    }

    private void ghostPass(VehicleUpgrade u, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buf, int light, int color) {
        for (String name : u.parts) {
            List<ModelPart> chain = chains.get(name);
            if (chain == null) continue;
            pose.pushPose();
            for (int i = 0; i < chain.size() - 1; i++) chain.get(i).translateAndRotate(pose);
            ModelPart part = chain.getLast();
            boolean was = part.visible;
            part.visible = true;
            part.render(pose, buf, light, OverlayTexture.NO_OVERLAY, color);
            part.visible = was;
            pose.popPose();
        }
    }

    /** Dim interior lighting: seen from a seat inside, the cockpit and the instruments never go fully dark. */
    static final int COCKPIT_LIGHT = 8;

    private static int cockpitLight(VehicleEntity v, int light) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || mc.player.getVehicle() != v || !mc.options.getCameraType().isFirstPerson() || !v.engineRunning()) return light;
        int block = net.minecraft.client.renderer.LightTexture.block(light), sky = net.minecraft.client.renderer.LightTexture.sky(light);
        return block >= COCKPIT_LIGHT ? light : net.minecraft.client.renderer.LightTexture.pack(COCKPIT_LIGHT, sky);
    }

    @Override
    public ResourceLocation getTextureLocation(VehicleEntity v) {
        return v.camo() == de.modernarms.vehicle.Camo.STANDARD ? texture : CamoTextures.get(type.id, v.camo(), texture);
    }
}
