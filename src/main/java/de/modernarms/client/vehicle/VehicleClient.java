package de.modernarms.client.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.client.ModKeys;
import de.modernarms.network.VehicleActionPayload;
import de.modernarms.network.VehicleActionPayload.Action;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import de.modernarms.network.CrewOrderPayload;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Driver controls, chase camera, engine sounds and the vehicle HUD. */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class VehicleClient {
    private static boolean fireSent;
    private static CameraType cameraBefore;
    private static VehicleEntity lastVehicle;
    private static final Map<Integer, EngineSound> ENGINES = new HashMap<>();

    private VehicleClient() {}

    /** The vehicle the local player is driving, or null. */
    public static VehicleEntity driven() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && p.getVehicle() instanceof VehicleEntity v && v.getControllingPassenger() == p) return v;
        return null;
    }

    /** The vehicle in which the local player works a station: drives it or mans its guns. */
    public static VehicleEntity operated() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && p.getVehicle() instanceof VehicleEntity v && (v.getControllingPassenger() == p || v.gunnerSeatOccupant() == p))
            return v;
        return null;
    }

    private static VehicleEntity riding() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.getVehicle() instanceof VehicleEntity v ? v : null;
    }

    private static void send(Action a, boolean state) {
        PacketDistributor.sendToServer(new VehicleActionPayload(a, state));
    }

    /** Last throttle lever position reported to the server (fuel, afterburner and the engine sound for the others). */
    private static float throttleSent = -1f;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) {
            ENGINES.clear();
            lastVehicle = null;
            return;
        }
        VehicleEntity ride = riding();
        // the camera the player last chose aboard this kind of vehicle (F5), back to whatever it was on foot afterwards
        if (ride != lastVehicle) {
            if (ride != null && lastVehicle == null) {
                cameraBefore = mc.options.getCameraType();
                // (a gun on the ground is aimed over its sights: it keeps the camera as it is)
                if (!ride.type.emplacement) mc.options.setCameraType(VehicleCamera.preferred(ride));
            } else if (ride == null && cameraBefore != null) {
                mc.options.setCameraType(cameraBefore);
                cameraBefore = null;
            } else if (ride != null && !ride.type.emplacement) {
                mc.options.setCameraType(VehicleCamera.preferred(ride));
            }
            lastVehicle = ride;
        } else if (ride != null && !ride.type.emplacement && !ArtilleryView.active() && !DroneClient.active()) {
            VehicleCamera.track(mc, ride);
        }
        VehicleEntity v = driven();
        if (v != null) {
            v.inputForward = p.input.forwardImpulse;
            v.inputSteer = p.input.leftImpulse;
            v.inputBrake = p.input.jumping;
            v.inputDown = v.type.aircraft && mc.screen == null && mc.options.keySprint.isDown();
            v.freeLook = mc.screen == null && ModKeys.FREE_LOOK.isDown();
            if (ArtilleryView.active()) {
                // WASD moves the map
                v.inputForward = v.inputSteer = 0;
                v.inputBrake = true;
                v.inputDown = false;
            }
            while (ModKeys.FLASHLIGHT.consumeClick()) send(Action.LIGHT, true);
            if (v.type.jet() && (Math.abs(v.throttle - throttleSent) > 0.005f || v.tickCount % 20 == 0)) {
                PacketDistributor.sendToServer(new VehicleActionPayload(Action.THROTTLE, true, v.throttle));
                throttleSent = v.throttle;
            }
        }
        VehicleEntity op = operated();
        if (op != null) {
            boolean fire = mc.screen == null && mc.options.keyAttack.isDown();
            if (fire != fireSent) {
                send(Action.FIRE, fire);
                fireSent = fire;
            }
            while (ModKeys.FIRE_MODE.consumeClick()) send(Action.SWITCH_WEAPON, true);
            while (ModKeys.RELOAD.consumeClick()) send(Action.SMOKE, true);
            while (ModKeys.ABILITY.consumeClick()) if (!ArtilleryView.toggle(mc)) send(Action.ABILITY, true);
        } else if (fireSent) {
            fireSent = false;
        }
        tickCrewKey(mc, p, ride);
        tickEngines(mc);
    }

    /** How long the crew order key has been held (ticks), and whether that hold already swapped the seats. */
    private static int crewKeyHeld;
    private static boolean crewKeySwapped;
    /** Holding the key this long swaps seats with the soldier at the wheel. */
    public static final int SWAP_HOLD = 12;

    /** G aboard: a tap sends the soldier at the wheel where the player looks (at the sky: stop), holding it swaps seats. */
    private static void tickCrewKey(Minecraft mc, LocalPlayer p, VehicleEntity ride) {
        while (ModKeys.CREW_ORDER.consumeClick()) {} // read as held, below
        boolean down = ride != null && !ride.type.emplacement && !ride.type.remote && mc.screen == null
                && !ArtilleryView.active() && ModKeys.CREW_ORDER.isDown();
        if (down) {
            if (++crewKeyHeld == SWAP_HOLD) {
                crewKeySwapped = true;
                PacketDistributor.sendToServer(new CrewOrderPayload(CrewOrderPayload.Action.SWAP, 0, 0, 0));
            }
            return;
        }
        if (crewKeyHeld > 0 && !crewKeySwapped && ride != null) {
            Vec3 at = lookPoint(mc, p, ride);
            PacketDistributor.sendToServer(at == null ? new CrewOrderPayload(CrewOrderPayload.Action.HALT, 0, 0, 0)
                    : new CrewOrderPayload(CrewOrderPayload.Action.DRIVE, at.x, at.y, at.z));
        }
        crewKeyHeld = 0;
        crewKeySwapped = false;
    }

    /** The ground the player looks at from the camera (null: the sky, or right next to the vehicle). */
    private static Vec3 lookPoint(Minecraft mc, LocalPlayer p, VehicleEntity v) {
        Vec3 from = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 to = from.add(p.getViewVector(1f).scale(600));
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, p));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) return null;
        Vec3 at = hit.getLocation();
        if (Math.hypot(at.x - v.getX(), at.z - v.getZ()) < v.type.length / 2 + 2) return null;
        return at;
    }

    private static void tickEngines(Minecraft mc) {
        ENGINES.values().removeIf(EngineSound::isStopped);
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof VehicleEntity v) || ENGINES.containsKey(v.getId())) continue;
            if (v.type.aircraft) {
                // the rotor is heard from far away, also while it winds down
                double hear = v.type.jet() ? 200 : 128;
                if ((v.engineRunning() || v.rotor > 0.05f) && v.distanceToSqr(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player) < hear * hear) {
                    EngineSound s = new EngineSound(v);
                    ENGINES.put(v.getId(), s);
                    if (v.engineRunning() && v.rotor < 0.15f && !v.type.fixedWing) mc.getSoundManager().play(new SimpleSoundInstance(ModSounds.HELI_START.get(),
                            SoundSource.NEUTRAL, 1f, 1f, v.getRandom(), v.getX(), v.getY() + 2, v.getZ()));
                    mc.getSoundManager().play(s);
                }
                continue;
            }
            if (v.engineRunning() && v.distanceToSqr(mc.player) < 64 * 64) {
                EngineSound s = new EngineSound(v);
                ENGINES.put(v.getId(), s);
                mc.getSoundManager().play(new SimpleSoundInstance(ModSounds.ENGINE_START.get(), SoundSource.NEUTRAL, 0.9f, 1f,
                        v.getRandom(), v.getX(), v.getY(), v.getZ()));
                mc.getSoundManager().playDelayed(s, 14);
            }
        }
    }

    /** Crew inside the hull is not drawn. */
    @SubscribeEvent
    public static void onRenderLiving(net.neoforged.neoforge.client.event.RenderLivingEvent.Pre<?, ?> e) {
        if (e.getEntity().getVehicle() instanceof VehicleEntity v && v.enclosed(e.getEntity())) e.setCanceled(true);
    }

    /** Left click fires the mounted weapon, right click zooms: nothing of that may reach the world. */
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered e) {
        if (operated() != null && (e.isAttack() || e.isUseItem() || e.isPickBlock())) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent e) {
        if (operated() != null && Minecraft.getInstance().options.keyUse.isDown()) e.setNewFovModifier(e.getNewFovModifier() / 2.2f);
    }

    @SubscribeEvent
    public static void onCamera(CalculateDetachedCameraDistanceEvent e) {
        VehicleEntity v = riding();
        if (v != null) e.setDistance(v.type.cameraDistance * (Minecraft.getInstance().options.keyUse.isDown() && operated() != null ? 0.6f : 1f));
    }

    // ------------------------------------------------------------------ HUD

    public static void renderHud(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        VehicleEntity v = riding();
        if (v == null) return;
        boolean driver = v == operated();
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        float pt = dt.getGameTimeDeltaPartialTick(true);

        if (VehicleSight.active() == v) VehicleSight.renderOverlay(g, mc, v, pt, w, h);
        else if (driver && !ArtilleryView.active()) drawAim(g, mc, v, pt, w, h);
        if (!ArtilleryView.active()) ArtilleryView.directHint(g, mc, v, w, h);
        // (the gunner in the sensor picture does not need the pilot's flight instruments)
        if (v.type.jet() && (driver || v.weaponOf(mc.player) != null) && VehicleSight.active() != v) JetHud.render(g, mc, v, pt, w, h);

        int x = 10, y = h - 72;
        boolean extra = v.hasSmoke() || v.hasCamo() || v.type.aircraft;
        int pw = 164; // panel width
        g.fill(x - 4, y - 4, x + pw + 4, y + (extra ? 64 : 54), 0x70000000);
        Component name = Component.translatable("item.modernarms." + v.type.itemId());
        g.drawString(font, name, x, y, 0xFFE8C547, true);
        int kmh = Math.round((float) v.measuredSpeed * 20f * 3.6f);
        String speed = kmh + " km/h";
        if (!v.type.emplacement) g.drawString(font, speed, x + pw - font.width(speed), y, 0xFFFFFFFF, true);
        float hp = v.getHealth() / v.maxHealth();
        bar(g, font, x, y + 12, Component.translatable("hud.modernarms.vehicle.hull", Math.round(Math.max(0f, v.getHealth()))), hp,
                hp > 0.5f ? 0xFF5FBF4A : hp > 0.25f ? 0xFFE0A030 : 0xFFE04030);
        if (!v.type.emplacement) {
            float fuel = v.getFuel() / v.fuelCapacity();
            bar(g, font, x, y + 24, Component.translatable(v.type.fixedWing ? "hud.modernarms.vehicle.fuel_air" : "hud.modernarms.vehicle.fuel",
                    Math.round(v.getFuel())), fuel,
                    fuel > 0.15f ? 0xFFD9B44A : 0xFFE04030);
        }
        VehicleWeapon wpn = v.weaponOf(mc.player);
        if (wpn == null) wpn = v.currentWeapon();
        int ammo = v.getAmmo(wpn);
        Component wname = Component.translatable("vehicle_weapon.modernarms." + wpn.id);
        String a = ammo + " / " + wpn.capacity;
        int room = pw - font.width(a) - 6;
        net.minecraft.util.FormattedCharSequence label = font.width(wname) <= room ? wname.getVisualOrderText()
                : net.minecraft.locale.Language.getInstance().getVisualOrder(font.substrByWidth(wname, room - font.width("…")));
        g.drawString(font, label, x, y + 38, 0xFFDDDDDD, true);
        if (font.width(wname) > room) g.drawString(font, "…", x + font.width(label), y + 38, 0xFFDDDDDD, true);
        g.drawString(font, a, x + pw - font.width(a), y + 38, ammo == 0 ? 0xFFFF4040 : 0xFFFFFFFF, true);
        // main gun: loading bar under the weapon name
        int reload = v.reloadTicks();
        if (wpn == VehicleWeapon.ROCKETS) {
            float frac = reload <= 0 ? 1f : 1f - (float) reload / v.podReloadTicks();
            g.fill(x, y + 48, x + pw, y + 50, 0xFF202020);
            g.fill(x, y + 48, x + Math.round(pw * Mth.clamp(frac, 0f, 1f)), y + 50, reload <= 8 ? 0xFF60D060 : 0xFFE0A030);
            if (driver && reload > 8 && !ArtilleryView.active()) g.drawCenteredString(font, Component.translatable("hud.modernarms.vehicle.pod_loading"), w / 2, h / 2 + 26, 0xFFE0A030);
        } else if (wpn.singleShot()) {
            float frac = reload <= 0 ? 1f : 1f - reload / wpn.ticksPerShot();
            g.fill(x, y + 48, x + pw, y + 50, 0xFF202020);
            g.fill(x, y + 48, x + Math.round(pw * Mth.clamp(frac, 0f, 1f)), y + 50, reload <= 0 ? 0xFF60D060 : 0xFFE0A030);
            if (driver && reload > 0 && !ArtilleryView.active()) g.drawCenteredString(font, Component.translatable("hud.modernarms.vehicle.loading"), w / 2,
                    h / 2 + (wpn.artillery() ? 26 : 14), 0xFFE0A030);
        }
        if (v.hasSmoke() || v.hasFlares()) {
            String sm = Component.translatable(v.hasFlares() ? "hud.modernarms.vehicle.flares" : "hud.modernarms.vehicle.smoke",
                    v.smokeSalvos()).getString();
            g.drawString(font, sm, x, y + 54, v.smokeSalvos() > 0 ? 0xFFBBBBBB : 0xFFFF6040, true);
        }
        if (v.type.aircraft) {
            Component alt = Component.translatable("hud.modernarms.vehicle.altitude", Math.round(v.altitude));
            g.drawString(font, alt, x + pw - font.width(alt), y + 54, 0xFFFFFFFF, true);
            if (v.type.tiltrotor) {
                // which way the nacelles stand, and what that means for the pilot
                Component mode = v.planeMode() ? Component.translatable("hud.modernarms.tilt.mode_plane", Math.round(v.throttle * 100))
                        : v.nacelle > 0f ? Component.translatable("hud.modernarms.tilt.mode_moving", Math.round(v.nacelle * 90))
                        : Component.translatable("hud.modernarms.tilt.mode_heli");
                g.drawString(font, mode, x, y - 40, v.planeMode() ? 0xFF9FD7FF : 0xFFDDDDDD, true);
                if (driver && v.planeMode()) g.drawString(font, Component.translatable("hud.modernarms.tilt.plane_help"), x, y - 52, 0xFF9A9A9A, true);
                else if (driver && !v.onGround() && v.nacelle == 0f && v.altitude > TILT_HINT_ALT)
                    g.drawString(font, Component.translatable("hud.modernarms.tilt.heli_help"), x, y - 52, 0xFF9A9A9A, true);
                boolean blink = (v.tickCount / 6) % 2 == 0;
                if (driver && v.planeMode() && !v.onGround() && v.measuredSpeed < v.stallSpeed() && blink)
                    g.drawCenteredString(font, Component.translatable("hud.modernarms.tilt.stall"), w / 2, h / 2 - 40, 0xFFFF5040);
                if (driver && v.nacelle > 0.4f && !v.onGround() && v.altitude < 6 && blink)
                    g.drawCenteredString(font, Component.translatable("hud.modernarms.tilt.low"), w / 2, h / 2 - 52, 0xFFFF5040);
            }
            if (driver && v.engineRunning() && v.rotor < de.modernarms.vehicle.Flight.LIFT_ROTOR) {
                g.drawCenteredString(font, Component.translatable("hud.modernarms.vehicle.rotor_spool", Math.round(v.rotor * 100)),
                        w / 2, h / 2 + 26, 0xFFE0A030);
                g.drawCenteredString(font, Component.translatable("hud.modernarms.vehicle.heli_controls"), w / 2, h / 2 + 38, 0xFFBBBBBB);
            }
        }
        if (v.isTowing()) {
            VehicleEntity t = v.towed();
            if (t != null) g.drawString(font, Component.translatable("hud.modernarms.vehicle.towing", t.getName()), x, y - 16, 0xFFD9B44A, true);
        }
        if (v.type.ability == de.modernarms.vehicle.VehicleType.Ability.SUPPLY) {
            boolean open = v.supplyOpen();
            Component c = Component.translatable(open ? "hud.modernarms.supply.open" : "hud.modernarms.supply.closed",
                    v.supplies(), de.modernarms.vehicle.VehicleEntity.SUPPLY_MAX);
            g.drawString(font, c, x, y - 16, v.supplies() <= 0 ? 0xFFFF6040 : open ? 0xFF8FDF8F : 0xFFD9B44A, true);
        }
        if (v.type.ability.sensor() && v.sensorOn()) {
            boolean radar = v.type.ability == de.modernarms.vehicle.VehicleType.Ability.RADAR;
            Component c = !v.sensorWorking() ? Component.translatable("hud.modernarms.vehicle.recon.moving")
                    : Component.translatable(radar ? "hud.modernarms.vehicle.radar" : "hud.modernarms.vehicle.recon", v.contacts());
            g.drawString(font, c, x, y - 16, v.sensorWorking() ? (v.contacts() > 0 ? 0xFFFF7050 : 0xFF8FDF8F) : 0xFFE0A030, true);
        }
        // a soldier drives: who, and how to order them about
        if (!v.type.emplacement && !v.type.remote) {
            de.modernarms.vehicle.VehicleCrew ai = v.aiDriver();
            String key = ModKeys.CREW_ORDER.getTranslatedKeyMessage().getString();
            if (ai instanceof Entity d && ai.commandedBy(mc.player))
                g.drawString(font, Component.translatable("hud.modernarms.crew.driver", d.getDisplayName(), key), x, y - 28, 0xFF9FD7FF, true);
            else if (v.getControllingPassenger() == mc.player && v.getPassengers().stream().anyMatch(e ->
                    e instanceof de.modernarms.vehicle.VehicleCrew c && !(e instanceof net.minecraft.world.entity.player.Player) && c.commandedBy(mc.player)))
                g.drawString(font, Component.translatable("hud.modernarms.crew.hand_over", key), x, y - 28, 0xFF8FA7BF, true);
        }
        if (v.hidden()) {
            Component hid = Component.translatable("hud.modernarms.vehicle.hidden");
            g.drawString(font, hid, x + pw - font.width(hid), y + 54, 0xFF8FBF6A, true);
        }
        if (driver) {
            Component hint = null;
            if (v.getFuel() <= 0 && !v.type.emplacement) hint = Component.translatable("hud.modernarms.vehicle.no_fuel");
            else if (ammo == 0) hint = Component.translatable("hud.modernarms.vehicle.no_ammo", Component.translatable("item.modernarms." + wpn.ammoItem));
            if (hint != null) g.drawCenteredString(font, hint, w / 2, h - 72, 0xFFFF6040);
            if (v.hasLight() && v.lightOn()) g.drawString(font, "☀", x + pw - 8, y + 12, 0xFFFFF0A0, true);
        }
    }

    private static void bar(GuiGraphics g, Font font, int x, int y, Component label, float frac, int color) {
        g.drawString(font, label, x, y, 0xFFBBBBBB, false);
        int bx = x + 74, bw = 90; // label column fits "Diesel 200 L"
        g.fill(bx, y + 1, bx + bw, y + 7, 0xFF202020);
        g.fill(bx, y + 1, bx + Math.round(bw * Mth.clamp(frac, 0f, 1f)), y + 7, color);
    }

    /**
     * Fixed crosshair where the driver looks, plus a circle where the weapon actually points: the turret lags behind
     * the view while it traverses, so you wait until both line up before firing.
     */
    private static void drawAim(GuiGraphics g, Minecraft mc, VehicleEntity v, float pt, int w, int h) {
        LocalPlayer p = mc.player;
        int cx = w / 2, cy = h / 2;
        g.fill(cx - 5, cy, cx - 1, cy + 1, 0xC0FFFFFF);
        g.fill(cx + 2, cy, cx + 6, cy + 1, 0xC0FFFFFF);
        g.fill(cx, cy - 5, cx + 1, cy - 1, 0xC0FFFFFF);
        g.fill(cx, cy + 2, cx + 1, cy + 6, 0xC0FFFFFF);
        float yawDiff = Mth.wrapDegrees(Mth.rotLerp(pt, v.prevTurretYaw, v.turretYaw) - p.getViewYRot(pt));
        float pitchDiff = Mth.lerp(pt, v.prevGunPitch, v.gunPitch) - p.getViewXRot(pt);
        VehicleWeapon wpn = v.weaponOf(p);
        if (wpn == null) return; // driving while the gunner has the guns
        if (wpn.ballistic()) {
            drawMissileControl(g, mc, v, cx, cy);
            return;
        }
        if (v.type.jet() && !wpn.fixedForward()) return; // bombs and missiles: the jet HUD shows where they go
        if (wpn.fixedForward()) {
            // rockets go along the nose: the circle shows where, the crosshair has to be brought onto the target with it
            float[] a = v.fixedAimAngles(p.getViewYRot(pt), p.getViewXRot(pt));
            yawDiff = Mth.wrapDegrees(a[0] - p.getViewYRot(pt));
            pitchDiff = a[1] - p.getViewXRot(pt);
        } else if (v.type.aircraft && wpn == VehicleWeapon.ATGM) {
            yawDiff = pitchDiff = 0; // the missile flies to the crosshair
        }
        double fov = Math.toRadians(mc.options.fov().get() * 0.5);
        double scale = (h / 2.0) / Math.tan(fov);
        int mx = cx + (int) Math.round(Math.tan(Math.toRadians(Mth.clamp(yawDiff, -80, 80))) * scale);
        int my = cy + (int) Math.round(Math.tan(Math.toRadians(Mth.clamp(pitchDiff, -80, 80))) * scale);
        boolean artillery = wpn.artillery();
        if (artillery) my = cy; // the pod elevates for range, only its bearing has to match the crosshair
        boolean aligned = artillery ? v.onTarget() : Math.abs(mx - cx) < 3 && Math.abs(my - cy) < 3;
        int col = aligned ? 0xE060FF60 : 0xE0FFB030;
        if (artillery) drawFireControl(g, mc, v, cx, cy, aligned);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            int px = mx + (int) Math.round(Math.cos(a) * 7), py = my + (int) Math.round(Math.sin(a) * 7);
            g.fill(px, py, px + 1, py + 1, col);
        }
    }

    /** Tactical missile: target distance, scatter and flight time, and whether the container is up and ready. */
    static void drawMissileControl(GuiGraphics g, Minecraft mc, VehicleEntity v, int cx, int cy) {
        Font font = mc.font;
        Component line = switch (v.aimState) {
            case NONE -> Component.translatable("hud.modernarms.missile.no_target");
            case OUT_OF_RANGE -> Component.translatable("hud.modernarms.artillery.out_of_range", Math.round(v.aimDistance),
                    Math.round(VehicleWeapon.BALLISTIC_MAX));
            case TOO_CLOSE -> Component.translatable("hud.modernarms.missile.too_close", Math.round(v.aimDistance),
                    Math.round(VehicleWeapon.BALLISTIC_MIN));
            case OK -> Component.translatable("hud.modernarms.missile.target", Math.round(v.aimDistance),
                    Math.round(v.missileScatter(v.aimDistance)),
                    Math.round(de.modernarms.vehicle.LongRangeStrikes.flightTicks(v.aimDistance) / 20f));
        };
        boolean ok = v.aimState == VehicleEntity.AimState.OK;
        g.drawCenteredString(font, line, cx, cy + 12, ok ? 0xFFFFFFFF : v.aimState == VehicleEntity.AimState.NONE ? 0xFFBBBBBB : 0xFFFF6040);
        if (!ok) return;
        Component state;
        int color;
        if (v.onTarget()) {
            state = Component.translatable("hud.modernarms.missile.ready");
            color = 0xFF60FF60;
        } else if (v.solution < 1) {
            state = Component.translatable("hud.modernarms.missile.stop");
            color = 0xFFFFC040;
        } else {
            state = Component.translatable("hud.modernarms.missile.raising", Math.round(Mth.clamp(-v.gunPitch / 90f, 0f, 1f) * 100));
            color = 0xFFFFC040;
        }
        g.drawCenteredString(font, state, cx, cy + 24, color);
    }

    /** Rocket launcher: range to the aim point, whether it can be reached, rockets in the pod. */
    static void drawFireControl(GuiGraphics g, Minecraft mc, VehicleEntity v, int cx, int cy, boolean aligned) {
        Font font = mc.font;
        boolean fcs = v.has(de.modernarms.vehicle.VehicleUpgrade.TRUCK_FCS) || v.currentWeapon().mortar();
        Component line = switch (v.aimState) {
            case NONE -> Component.translatable("hud.modernarms.artillery.no_target");
            case OUT_OF_RANGE -> Component.translatable("hud.modernarms.artillery.out_of_range", Math.round(v.aimDistance),
                    Math.round(v.ballistics().maxRange(v.aimHeight)));
            case TOO_CLOSE -> Component.translatable("hud.modernarms.artillery.too_close", Math.round(v.aimDistance));
            case OK -> fcs
                    ? Component.translatable("hud.modernarms.artillery.range_fcs", Math.round(v.aimDistance),
                    String.format(java.util.Locale.ROOT, "%.1f",
                            v.ballistics().flightTicks(v.solution, v.aimHeight) / 20f))
                    : Component.translatable("hud.modernarms.artillery.range", Math.round(v.aimDistance / 10.0) * 10);
        };
        int color = switch (v.aimState) {
            case OK -> aligned ? 0xFF60FF60 : 0xFFFFC040;
            case NONE -> 0xFFBBBBBB;
            default -> 0xFFFF6040;
        };
        g.drawCenteredString(font, line, cx, cy + 12, color);
        if (v.currentWeapon() != VehicleWeapon.ROCKETS) return;
        g.drawCenteredString(font, Component.translatable("hud.modernarms.artillery.pod", v.podRounds(),
                de.modernarms.vehicle.VehicleEntity.POD_TUBES), cx, cy + 24 + (v.reloadTicks() > 8 ? 12 : 0), 0xFFDDDDDD);
    }

    /** Above this height the tilt-rotor's HUD reminds the pilot that the nacelles can swing forward. */
    private static final double TILT_HINT_ALT = de.modernarms.vehicle.VehicleEntity.TILT_MIN_ALT;

    // ------------------------------------------------------------------ engine sound

    /** The speed of sound in blocks per tick (343 m/s). */
    static final double SOUND_SPEED = 343.0 / 20.0;

    private static final class EngineSound extends AbstractTickableSoundInstance {
        private final VehicleEntity v;

        EngineSound(VehicleEntity v) {
            super(v.type.handheld ? ModSounds.FPV_BUZZ.get() : v.type.jet() ? ModSounds.ENGINE_JET.get() : v.type.fixedWing ? ModSounds.ENGINE_JEEP.get() : v.type == de.modernarms.vehicle.VehicleType.TRANSPORT_HELICOPTER ? ModSounds.UH60_ROTOR.get() : v.type.aircraft ? ModSounds.HELI_ROTOR.get() : v.type.tracked ? ModSounds.ENGINE_TANK.get() : ModSounds.ENGINE_JEEP.get(),
                    SoundSource.NEUTRAL, v.getRandom());
            this.v = v;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01f;
            this.x = v.getX();
            this.y = v.getY();
            this.z = v.getZ();
        }

        /** Engine pitch before the Doppler shift. */
        private float base = 1f;
        /** Doppler factor, eased so it sweeps smoothly as the vehicle passes. */
        private float doppler = 1f;
        private Vec3 lastSource, lastListener;

        @Override
        public void tick() {
            tickEngine();
            if (isStopped()) return;
            doppler += (dopplerTarget() - doppler) * 0.35f;
            pitch = base * doppler;
        }

        /**
         * Pitch rises while the vehicle closes in and drops as it moves away: speed of sound over the speed of sound
         * minus the closing speed. Your own vehicle doesn't shift, it moves with you.
         */
        private float dopplerTarget() {
            Minecraft mc = Minecraft.getInstance();
            Vec3 src = v.position();
            Vec3 lis = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 ps = lastSource, pl = lastListener;
            lastSource = src;
            lastListener = lis;
            if (ps == null || mc.player == null || mc.player.getVehicle() == v) return 1f;
            Vec3 toListener = lis.subtract(src);
            double d = toListener.length();
            if (d < 1.0) return 1f;
            Vec3 dir = toListener.scale(1 / d);
            double closing = src.subtract(ps).dot(dir) - lis.subtract(pl).dot(dir);
            if (Math.abs(closing) > 8) return 1f; // a teleport or a chunk reload, not motion
            return (float) Mth.clamp(SOUND_SPEED / (SOUND_SPEED - closing), 0.6, 1.6);
        }

        private void tickEngine() {
            if (v.isRemoved() || (v.type.aircraft ? v.rotor <= 0.02f : !v.engineRunning())) {
                stop();
                return;
            }
            x = v.getX();
            y = v.getY() + 0.8;
            z = v.getZ();
            if (v.type.jet()) {
                // the turbines spool up with the throttle; the afterburner adds a deep roar
                float r = v.rotor;
                float target = (0.55f + 0.5f * v.throttle) * v.type.enginePitch * (0.5f + 0.5f * r) - (v.afterburning() ? 0.08f : 0f);
                base += (target - base) * 0.08f;
                volume += ((0.25f + 0.55f * r * (0.4f + 0.6f * v.throttle) + (v.afterburning() ? 0.4f : 0f)) - volume) * 0.15f;
                return;
            }
            if (v.type.fixedWing) {
                // a propeller buzzing higher with the throttle
                float r = v.rotor;
                base += (((0.7f + 0.45f * v.throttle) * v.type.enginePitch * (0.4f + 0.6f * r)) - base) * 0.1f;
                volume += ((0.1f + 0.5f * r) - volume) * 0.2f;
                return;
            }
            if (v.type.handheld) {
                // four little motors: the buzz rises with speed and with climbing
                boolean pull = v.isControlledByLocalInstance() || v.measuredSpeed > 0.05;
                float r = v.rotor, load = (float) Mth.clamp(v.measuredSpeed / v.maxSpeed(), 0, 1);
                base += ((0.75f + 0.25f * r + 0.3f * load + (pull ? 0.03f : 0f)) - base) * 0.2f;
                volume += ((0.1f + 0.6f * r) - volume) * 0.25f;
                return;
            }
            if (v.type.aircraft) {
                // turbine whine and blade slap rise with the rotor speed; climbing loads the rotor
                boolean pull = v.isControlledByLocalInstance() && (v.inputBrake || v.inputForward != 0);
                float r = v.rotor;
                base += ((0.55f + 0.45f * r + (pull ? 0.05f : 0f)) - base) * 0.15f;
                volume += ((0.15f + 0.95f * r * r) - volume) * 0.2f;
                return;
            }
            float load = (float) Mth.clamp(v.measuredSpeed / v.maxSpeed(), 0, 1.2);
            boolean throttle = v.isControlledByLocalInstance() && v.inputForward != 0;
            float target = (0.62f + load * 0.75f + (throttle ? 0.1f : 0f)) * v.type.enginePitch;
            base += (target - base) * 0.15f;
            volume += ((0.55f + load * 0.45f) - volume) * 0.2f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
