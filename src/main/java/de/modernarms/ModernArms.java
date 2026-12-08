package de.modernarms;

import de.modernarms.gun.Guns;
import de.modernarms.network.ModNetwork;
import de.modernarms.registry.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(ModernArms.MODID)
public class ModernArms {
    public static final String MODID = "modernarms";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ModernArms(IEventBus modBus, ModContainer container) {
        Guns.init();
        ModComponents.REGISTER.register(modBus);
        ModSounds.REGISTER.register(modBus);
        ModParticles.REGISTER.register(modBus);
        ModEntities.REGISTER.register(modBus);
        ModBlocks.REGISTER.register(modBus);
        ModBlocks.BLOCK_ENTITIES.register(modBus);
        de.modernarms.registry.ModGear.ARMOR_MATERIALS.register(modBus);
        de.modernarms.registry.ModGear.EFFECTS.register(modBus);
        ModItems.REGISTER.register(modBus);
        ModMenus.REGISTER.register(modBus);
        de.modernarms.registry.ModVillagers.POI.register(modBus);
        de.modernarms.registry.ModVillagers.PROFESSIONS.register(modBus);
        de.modernarms.registry.ModWorldgen.POOL_ELEMENTS.register(modBus);
        ModRecipes.REGISTER.register(modBus);
        de.modernarms.gun.Blueprints.REGISTER.register(modBus);
        ModTabs.REGISTER.register(modBus);
        modBus.addListener(ModNetwork::register);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
