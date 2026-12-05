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

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        e.register(ModKeys.RELOAD);
        e.register(ModKeys.FIRE_MODE);
        e.register(ModKeys.STRIP);
        e.register(ModKeys.AMMO_TYPE);
        e.register(ModKeys.FLASHLIGHT);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.BULLET.get(), BulletRenderer::new);
        e.registerEntityRenderer(ModEntities.GRENADE.get(), GrenadeRenderer::new);
        e.registerEntityRenderer(ModEntities.MERCENARY.get(), MercenaryRenderer::new);
    }

    @SubscribeEvent
    public static void extensions(RegisterClientExtensionsEvent e) {
        Item[] guns = ModItems.GUNS.values().stream().map(h -> (Item) h.get()).toArray(Item[]::new);
        e.registerItem(new GunItemExtensions(), guns);
        e.registerItem(new GrenadeItemExtensions(), ModItems.FRAG_GRENADE.get(), ModItems.FLASHBANG.get());
    }

    @SubscribeEvent
    public static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) {
        e.register(de.modernarms.registry.ModMenus.GUNSMITH.get(), GunsmithScreen::new);
    }

    @SubscribeEvent
    public static void layers(RegisterGuiLayersEvent e) {
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, ModernArms.id("scope"), GunHud::renderScope);
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, ModernArms.id("gun_crosshair"), GunHud::renderCrosshair);
        e.registerAbove(VanillaGuiLayers.HOTBAR, ModernArms.id("ammo"), GunHud::renderAmmo);
        e.registerAboveAll(ModernArms.id("flash"), FlashOverlay::render);
    }
}
