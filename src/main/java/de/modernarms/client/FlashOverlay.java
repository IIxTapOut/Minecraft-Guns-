package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModSounds;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** White-out after a flashbang: holds at full strength for a moment, then fades; ears ring for a few seconds. */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class FlashOverlay {
    private static float level, prevLevel;
    private static int hold;

    private FlashOverlay() {}

    public static void flash(float strength) {
        if (strength <= level && hold > 0) return;
        level = prevLevel = Math.max(level, Math.min(1f, strength));
        hold = Math.round(strength * strength * 60);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.FLASH_RING.get(), 1f, Math.min(1f, 0.3f + strength)));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        prevLevel = level;
        if (hold > 0) {
            hold--;
        } else if (level > 0) {
            level = Math.max(0, level - 0.02f - level * 0.02f);
        }
        if (Minecraft.getInstance().player == null) level = prevLevel = hold = 0;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (level <= 0 && prevLevel <= 0) return;
        float l = prevLevel + (level - prevLevel) * delta.getGameTimeDeltaPartialTick(false);
        int a = (int) (Math.min(1f, l * 1.15f) * 255);
        if (a <= 0) return;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), (a << 24) | 0xFFFFFF);
    }
}
