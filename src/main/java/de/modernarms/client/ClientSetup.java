package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = ModernArms.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    /** Rounds left in the magazine as a number in the slot corner (guns have no durability, so no bar). */
    @SubscribeEvent
    public static void decorations(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent e) {
        // litres in a jerry can (the bar alone is hard to read)
        e.register(ModItems.JERRY_CAN.get(), (g, font, stack, x, y) -> {
            int l = de.modernarms.vehicle.JerryCanItem.fuel(stack);
            if (l <= 0) return false;
            String txt = l + "L";
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.pose().scale(0.5f, 0.5f, 1f);
            g.drawString(font, txt, (x + 16) * 2 - font.width(txt), y * 2 + 2, 0xFFE0A030, true);
            g.pose().popPose();
            return false;
        });
        for (var gun : de.modernarms.registry.ModItems.GUNS.values()) {
            e.register(gun.get(), (g, font, stack, x, y) -> {
                var st = de.modernarms.gun.GunHelper.stats(stack);
                if (st == null) return false;
                int ammo = de.modernarms.gun.GunHelper.data(stack).ammo();
                String txt = String.valueOf(ammo);
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.drawString(font, txt, x + 17 - font.width(txt), y + 9, ammo == 0 ? 0xFF5555 : 0xFFE9C46A, true);
                g.pose().popPose();
                return true;
            });
        }
    }

    @SubscribeEvent
    public static void particles(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(de.modernarms.registry.ModParticles.FIREBALL.get(), de.modernarms.client.fx.FxParticles.FireballProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.SMOKE.get(), de.modernarms.client.fx.FxParticles.SmokeProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.DUST.get(), de.modernarms.client.fx.FxParticles.DustProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.EXHAUST.get(), de.modernarms.client.fx.FxParticles.ExhaustProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.CONTRAIL.get(), de.modernarms.client.fx.FxParticles.ContrailProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.VAPOUR.get(), de.modernarms.client.fx.FxParticles.VapourProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.SCREEN_SMOKE.get(), de.modernarms.client.fx.FxParticles.ScreenSmokeProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.SPARK.get(), de.modernarms.client.fx.FxParticles.SparkProvider::new);
        e.registerSpriteSet(de.modernarms.registry.ModParticles.AFTERBURNER.get(), de.modernarms.client.fx.FxParticles.FlameProvider::new);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        e.register(ModKeys.RELOAD);
        e.register(ModKeys.FIRE_MODE);
        e.register(ModKeys.STRIP);
        e.register(ModKeys.CREW_ORDER);
        e.register(ModKeys.AMMO_TYPE);
        e.register(ModKeys.FLASHLIGHT);
        e.register(ModKeys.ARMS_MODE);
        e.register(ModKeys.NVG);
        e.register(ModKeys.ABILITY);
        e.register(ModKeys.FREE_LOOK);
        e.register(ModKeys.LEAN);
        e.register(ModKeys.PRONE);
        e.register(ModKeys.MAP);
        e.register(ModKeys.RECORD);
        e.register(ModKeys.SETTINGS);
    }

    @SubscribeEvent
    public static void reloadListeners(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) {
        // repainted vehicle textures are drawn from the resources: draw them again after a resource reload
        e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm ->
                de.modernarms.client.vehicle.CamoTextures.clear());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.BULLET.get(), BulletRenderer::new);
        e.registerEntityRenderer(ModEntities.GRENADE.get(), GrenadeRenderer::new);
        e.registerEntityRenderer(ModEntities.MERCENARY.get(), MercenaryRenderer::new);
        e.registerEntityRenderer(ModEntities.SOLDIER.get(), SoldierRenderer::new);
        e.registerEntityRenderer(ModEntities.ARMS_DEALER.get(), ArmsDealerRenderer::new);
        e.registerEntityRenderer(ModEntities.NATION_SOLDIER.get(), NationSoldierRenderer::new);
        e.registerEntityRenderer(ModEntities.SUPPLY_DROP.get(), SupplyDropRenderer::new);
        e.registerEntityRenderer(ModEntities.SHELL.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        e.registerEntityRenderer(ModEntities.SMOKE_SCREEN.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.SEAT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.C4.get(), C4Renderer::new);
        e.registerEntityRenderer(ModEntities.ILLUM_FLARE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        e.registerBlockEntityRenderer(de.modernarms.registry.ModBlocks.SLIDING_GATE_BE.get(), GateRenderers.SlidingGate::new);
        e.registerBlockEntityRenderer(de.modernarms.registry.ModBlocks.SILO_BE.get(), SiloRenderers.Pad::new);
        e.registerBlockEntityRenderer(de.modernarms.registry.ModBlocks.SILO_HATCH_BE.get(), SiloRenderers.Door::new);
        e.registerEntityRenderer(ModEntities.CRUISE_MISSILE.get(), SiloRenderers.Flight::new);
        e.registerBlockEntityRenderer(de.modernarms.registry.ModBlocks.BOOM_BARRIER_BE.get(), GateRenderers.Barrier::new);
        ModEntities.VEHICLES.forEach((type, holder) -> e.registerEntityRenderer(holder.get(),
                ctx -> new de.modernarms.client.vehicle.VehicleRenderer(ctx, type)));
    }

    @SubscribeEvent
    public static void layerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions e) {
        de.modernarms.client.vehicle.VehicleRenderer.registerLayers(e);
        e.registerLayerDefinition(GearLayer.GEAR, de.modernarms.client.model.GearModels::gear);
        SiloRenderers.registerLayers(e);
        e.registerLayerDefinition(GearLayer.GHILLIE, GearLayer::ghillieMesh);
    }

    /** Worn gear on players (both skins) and mercenaries. */
    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addLayers(EntityRenderersEvent.AddLayers e) {
        for (var skin : e.getSkins()) {
            var r = e.getSkin(skin);
            if (r instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) pr.addLayer(new GearLayer<>(pr, e.getEntityModels()));
        }
        var merc = e.getRenderer(ModEntities.MERCENARY.get());
        if (merc instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer lr
                && lr.getModel() instanceof net.minecraft.client.model.HumanoidModel) lr.addLayer(new GearLayer(lr, e.getEntityModels()));
        if (e.getRenderer(ModEntities.SOLDIER.get()) instanceof SoldierRenderer sr) sr.addLayer(new GearLayer(sr, e.getEntityModels()));
    }

    @SubscribeEvent
    public static void extensions(RegisterClientExtensionsEvent e) {
        Item[] guns = ModItems.GUNS.values().stream().map(h -> (Item) h.get()).toArray(Item[]::new);
        e.registerItem(new GunItemExtensions(), guns);
        e.registerItem(new GrenadeItemExtensions(), ModItems.FRAG_GRENADE.get(), ModItems.FLASHBANG.get(), ModItems.SMOKE_GRENADE.get(),
                ModItems.ILLUM_GRENADE.get(), ModItems.INCENDIARY_GRENADE.get());
    }

    @SubscribeEvent
    public static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) {
        e.register(de.modernarms.registry.ModMenus.GUNSMITH.get(), GunsmithScreen::new);
        e.register(de.modernarms.registry.ModMenus.BACKPACK.get(), BackpackScreen::new);
    }

    @SubscribeEvent
    public static void layers(RegisterGuiLayersEvent e) {
        e.registerBelowAll(ModernArms.id("night_vision"), GearClient::renderNightVision);
        e.registerBelowAll(ModernArms.id("suppression"), InfantryClient::renderSuppression);
        e.registerBelowAll(ModernArms.id("thermal_sight"), GearClient::renderThermal);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, ModernArms.id("binoculars"), GearClient::renderBinoculars);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, ModernArms.id("artillery_map"), de.modernarms.client.vehicle.ArtilleryView::render);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, ModernArms.id("scope"), GunHud::renderScope);
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, ModernArms.id("gun_crosshair"), GunHud::renderCrosshair);
        e.registerAbove(VanillaGuiLayers.HOTBAR, ModernArms.id("ammo"), GunHud::renderAmmo);
        e.registerAbove(VanillaGuiLayers.HOTBAR, ModernArms.id("vehicle"), de.modernarms.client.vehicle.VehicleClient::renderHud);
        e.registerAboveAll(ModernArms.id("drone"), de.modernarms.client.vehicle.DroneClient::render);
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, ModernArms.id("map_target"), de.modernarms.client.map.MapClient::renderHud);
        e.registerAboveAll(ModernArms.id("flash"), FlashOverlay::render);
        e.registerAbove(VanillaGuiLayers.CHAT, ModernArms.id("guide"), GuideHud::render);
    }
}
