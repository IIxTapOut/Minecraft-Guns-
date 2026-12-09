package de.modernarms.client.ui;

import de.modernarms.ModernArms;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Ticks the showroom camera and the hologram; while the camera is away the hand and the HUD stay hidden. */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class UiEvents {
    private UiEvents() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        ShowroomCamera.tick();
        Hologram.tick();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent e) {
        if (ShowroomCamera.away()) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHud(RenderGuiLayerEvent.Pre e) {
        // the showroom camera shows the world only; the quick attachment menu has the screen to itself
        if (ShowroomCamera.away() || net.minecraft.client.Minecraft.getInstance().screen instanceof de.modernarms.client.AttachmentWheelScreen)
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) Hologram.render(e);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        ShowroomCamera.reset();
        Hologram.clear();
    }
}
