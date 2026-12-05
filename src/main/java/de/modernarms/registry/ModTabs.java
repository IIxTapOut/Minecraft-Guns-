package de.modernarms.registry;

import de.modernarms.ModernArms;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> REGISTER = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ModernArms.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = REGISTER.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.modernarms"))
            .icon(() -> new ItemStack(ModItems.GUNS.get("ak47").get()))
            .displayItems((params, out) -> {
                out.accept(ModItems.GUNSMITH_TABLE);
                ModItems.GUNS.values().forEach(g -> out.accept(g.get().createFull()));
                ModItems.AMMO_KINDS.values().forEach(m -> m.values().forEach(out::accept));
                ModItems.ATTACHMENTS.values().forEach(out::accept);
                ModItems.PARTS.forEach(out::accept);
            })
            .build());

    private ModTabs() {}
}
