package de.modernarms.client;

import de.modernarms.ModernArms;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client side of the mod: the settings screen (Mods → Modern Arms → Config) for both config files. */
@Mod(value = ModernArms.MODID, dist = Dist.CLIENT)
public class ModernArmsClient {
    public ModernArmsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
