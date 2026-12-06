package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.menu.GunsmithMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> REGISTER = DeferredRegister.create(Registries.MENU, ModernArms.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<GunsmithMenu>> GUNSMITH =
            REGISTER.register("gunsmith", () -> new MenuType<>(GunsmithMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<de.modernarms.menu.BackpackMenu>> BACKPACK =
            REGISTER.register("backpack", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(de.modernarms.menu.BackpackMenu::new));

    private ModMenus() {}
}
