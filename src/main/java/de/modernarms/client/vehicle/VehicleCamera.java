package de.modernarms.client.vehicle;

import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Cockpit or chase camera: F5 switches between the two while aboard (the view from the front is
 * skipped, it is of no use when steering), and the choice is kept per kind of vehicle - aircraft
 * and ground vehicles each remember their own - across rides and game starts.
 */
public final class VehicleCamera {
    private VehicleCamera() {}

    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("modernarms-camera.properties");
    private static Properties prefs;
    private static CameraType seen;

    private static String key(VehicleEntity v) {
        return v.type.aircraft ? "aircraft" : "ground";
    }

    private static Properties prefs() {
        if (prefs == null) {
            prefs = new Properties();
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    prefs.load(r);
                } catch (IOException | IllegalArgumentException ignored) {
                }
            }
        }
        return prefs;
    }

    /** The camera to switch to when boarding: the chase camera until the player picks the cockpit. */
    public static CameraType preferred(VehicleEntity v) {
        seen = "first".equals(prefs().getProperty(key(v))) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
        return seen;
    }

    /** Called every tick aboard: notices F5 and remembers what was chosen. */
    public static void track(Minecraft mc, VehicleEntity v) {
        CameraType now = mc.options.getCameraType();
        if (now == seen) return;
        if (now == CameraType.THIRD_PERSON_FRONT) {
            // F5 from the chase camera would look at the pilot's face: on to the cockpit instead
            now = seen == CameraType.THIRD_PERSON_BACK ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
            mc.options.setCameraType(now);
        }
        seen = now;
        String choice = now.isFirstPerson() ? "first" : "third";
        if (!choice.equals(prefs().getProperty(key(v)))) {
            prefs().setProperty(key(v), choice);
            try (Writer w = Files.newBufferedWriter(FILE)) {
                prefs().store(w, "Modern Arms: camera chosen aboard vehicles (first = cockpit, third = chase)");
            } catch (IOException ignored) {
            }
        }
    }
}
