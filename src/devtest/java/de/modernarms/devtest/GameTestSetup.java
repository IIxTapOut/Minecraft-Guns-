package de.modernarms.devtest;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * The game test server runs dozens of pretend bases one after the other: the background work that follows a base
 * round (reconnaissance of its land, new mercenary camps, a commander; campfires at night) would only slow the other tests down. Their own tests call
 * them directly.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class GameTestSetup {
    private GameTestSetup() {}

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        if (!(e.getServer() instanceof net.minecraft.gametest.framework.GameTestServer)) return;
        Config.RECON.set(false);
        Config.NEW_CAMPS.set(false);
        Config.COMMANDERS.set(false);
        Config.WEATHER.set(false);
    }
}
