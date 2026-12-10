package de.modernarms.client;

import de.modernarms.ModernArms;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client side of the mod: Mods → Modern Arms → Config opens the difficulty and settings menu. */
@Mod(value = ModernArms.MODID, dist = Dist.CLIENT)
public class ModernArmsClient {
    public ModernArmsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> SettingsScreen.open(parent));
    }
}
