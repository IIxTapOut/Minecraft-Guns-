package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.gun.GunData;
import net.minecraft.core.component.DataComponentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModComponents {
    public static final DeferredRegister.DataComponents REGISTER = DeferredRegister.createDataComponents(net.minecraft.core.registries.Registries.DATA_COMPONENT_TYPE, ModernArms.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GunData>> GUN_DATA =
            REGISTER.registerComponentType("gun_data", b -> b.persistent(GunData.CODEC).networkSynchronized(GunData.STREAM_CODEC));

    /** Litres of diesel in a jerry can. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FUEL =
            REGISTER.registerComponentType("fuel", b -> b.persistent(com.mojang.serialization.Codec.intRange(0, 1000))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    /** Gear mounted on a helmet / plate carrier and the goggles' up/down state (bits, see Gear). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GEAR =
            REGISTER.registerComponentType("gear", b -> b.persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    private ModComponents() {}
}
