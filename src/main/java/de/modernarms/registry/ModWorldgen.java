package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.world.SunkenPoolElement;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Worldgen types; the structures themselves (bunker, checkpoint, mercenary camp) are data driven. */
public final class ModWorldgen {
    public static final DeferredRegister<StructurePoolElementType<?>> POOL_ELEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_POOL_ELEMENT, ModernArms.MODID);

    public static final DeferredHolder<StructurePoolElementType<?>, StructurePoolElementType<SunkenPoolElement>> SUNKEN_ELEMENT =
            POOL_ELEMENTS.register("sunken_pool_element", () -> () -> SunkenPoolElement.CODEC);

    private ModWorldgen() {}
}
