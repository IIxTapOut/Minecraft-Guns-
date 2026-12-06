package de.modernarms.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class ModKeys {
    public static final String CATEGORY = "key.categories.modernarms";
    public static final KeyMapping RELOAD = new KeyMapping("key.modernarms.reload", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping FIRE_MODE = new KeyMapping("key.modernarms.fire_mode", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping STRIP = new KeyMapping("key.modernarms.strip_attachments", KeyConflictContext.IN_GAME,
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
    public static final KeyMapping FREE_LOOK = new KeyMapping("key.modernarms.free_look", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);

    private ModKeys() {}
}
