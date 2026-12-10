package de.modernarms.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class ModKeys {
    public static final String CATEGORY = "key.categories.modernarms";
    public static final KeyMapping RELOAD = new KeyMapping("key.modernarms.reload", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping FIRE_MODE = new KeyMapping("key.modernarms.fire_mode", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping STRIP = new KeyMapping("key.modernarms.strip_attachments", Context.ON_FOOT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    /** Aboard a vehicle with a soldier at the wheel: tap sends it where the player looks, hold swaps seats. */
    public static final KeyMapping CREW_ORDER = new KeyMapping("key.modernarms.crew_order", Context.IN_VEHICLE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    public static final KeyMapping AMMO_TYPE = new KeyMapping("key.modernarms.ammo_type", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    public static final KeyMapping FLASHLIGHT = new KeyMapping("key.modernarms.flashlight", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY); // L opens the advancements

    public static final KeyMapping ARMS_MODE = new KeyMapping("key.modernarms.arms_mode", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);

    /** Night vision goggles up / down. */
    public static final KeyMapping NVG = new KeyMapping("key.modernarms.nvg", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY);

    /** Vehicle's special ability (artillery map view, ...). */
    public static final KeyMapping ABILITY = new KeyMapping("key.modernarms.vehicle_ability", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    /** Held while flying a jet: look around without the jet turning after the view. */
    public static final KeyMapping MAP = new KeyMapping("key.modernarms.map", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CATEGORY);
    public static final KeyMapping RECORD = new KeyMapping("key.modernarms.record", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, CATEGORY);
    public static final KeyMapping FREE_LOOK = new KeyMapping("key.modernarms.free_look", Context.IN_VEHICLE,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);

    /** On foot: held together with left/right to lean round a corner (shares its key with free look). */
    public static final KeyMapping LEAN = new KeyMapping("key.modernarms.lean", Context.ON_FOOT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);
    /** Lie down / get up. */
    public static final KeyMapping PRONE = new KeyMapping("key.modernarms.prone", Context.ON_FOOT,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);

    /** The difficulty and settings menu (no key by default: it is also in the pause menu). */
    public static final KeyMapping SETTINGS = new KeyMapping("key.modernarms.settings", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);

    /** Keys that share a key between walking about and riding in a vehicle. */
    public enum Context implements IKeyConflictContext {
        ON_FOOT {
            @Override
            public boolean isActive() {
                return KeyConflictContext.IN_GAME.isActive() && !riding();
            }
        },
        IN_VEHICLE {
            @Override
            public boolean isActive() {
                return KeyConflictContext.IN_GAME.isActive() && riding();
            }
        };

        private static boolean riding() {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p != null && p.getVehicle() instanceof de.modernarms.vehicle.VehicleEntity;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this || other == KeyConflictContext.IN_GAME || other == KeyConflictContext.UNIVERSAL;
        }
    }

    private ModKeys() {}
}
