package de.modernarms;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client-only display options (config/modernarms-client.toml). */
public final class ClientConfig {
    public enum ArmsMode implements net.neoforged.neoforge.common.TranslatableEnum {
        /** Both arms are always visible and hold the gun. */
        ALWAYS,
        /** Arms at the hip and while reloading; aiming down sights shows only the weapon, like most shooters. */
        HIDE_WHEN_AIMING;

        @Override
        public net.minecraft.network.chat.Component getTranslatedName() {
            return net.minecraft.network.chat.Component.translatable("modernarms.configuration.armsMode." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    public static final ModConfigSpec.EnumValue<ArmsMode> ARMS_MODE = B
            .comment("First person arms: ALWAYS = arms always hold the gun, HIDE_WHEN_AIMING = only the weapon is shown while aiming (toggle in game with K)")
            .defineEnum("armsMode", ArmsMode.HIDE_WHEN_AIMING);
    public static final ModConfigSpec SPEC = B.build();

    private ClientConfig() {}

    public static ArmsMode armsMode() {
        try {
            return ARMS_MODE.get();
        } catch (IllegalStateException notLoaded) {
            return ArmsMode.HIDE_WHEN_AIMING;
        }
    }

    public static ArmsMode toggleArmsMode() {
        ArmsMode next = armsMode() == ArmsMode.ALWAYS ? ArmsMode.HIDE_WHEN_AIMING : ArmsMode.ALWAYS;
        ARMS_MODE.set(next);
        ARMS_MODE.save();
        return next;
    }
}
