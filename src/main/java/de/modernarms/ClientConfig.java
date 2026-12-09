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
    public static final ModConfigSpec.BooleanValue ATMOSPHERE = B
            .comment("Morning fog, the look of sandstorms (sandy haze, blowing dust, wind) and the mercenaries' flashlights at night")
            .define("atmosphere", true);
    public static final ModConfigSpec.BooleanValue TRACKS = B
            .comment("Footprints and tyre tracks on soft ground (sand, snow, mud, earth)")
            .define("tracks", true);
    public static final ModConfigSpec.BooleanValue ACOUSTICS = B
            .comment("Echoes of shots and explosions off hills and buildings, a boomy room in halls and bunkers, muffled shots behind walls")
            .define("acoustics", true);
    public static final ModConfigSpec SPEC = B.build();

    private ClientConfig() {}

    public static ArmsMode armsMode() {
        try {
            return ARMS_MODE.get();
        } catch (IllegalStateException notLoaded) {
            return ArmsMode.HIDE_WHEN_AIMING;
        }
    }

    public static boolean atmosphere() {
        try {
            return ATMOSPHERE.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    public static boolean tracks() {
        try {
            return TRACKS.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    public static boolean acoustics() {
        try {
            return ACOUSTICS.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    public static ArmsMode toggleArmsMode() {
        ArmsMode next = armsMode() == ArmsMode.ALWAYS ? ArmsMode.HIDE_WHEN_AIMING : ArmsMode.ALWAYS;
        ARMS_MODE.set(next);
        ARMS_MODE.save();
        return next;
    }
}
