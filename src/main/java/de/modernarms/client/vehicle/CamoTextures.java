package de.modernarms.client.vehicle;

import com.mojang.blaze3d.platform.NativeImage;
import de.modernarms.ModernArms;
import de.modernarms.client.model.VehicleModels;
import de.modernarms.vehicle.Camo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Vehicle textures in other paint schemes, drawn on first use from the factory texture and the vehicle's camo map.
 * <p>
 * The generator paints every texel of a painted face as {@code A * paint + B}: the paint colour, scaled by how much of it
 * shows (dust, mud, seams, rivets and worn edges take some away - A, in the map's alpha) plus everything laid over it
 * (B). The map also holds the three noise fields the patterns are drawn from (RGB). A new scheme replaces the paint:
 * {@code new = old + A * (scheme paint - factory paint)}, so the wear and dirt stay where they were.
 */
public final class CamoTextures {
    private CamoTextures() {}

    private static final Map<String, ResourceLocation> MADE = new HashMap<>();
    /** Pixel size of the digital pattern, in texels (a texel is 1/32 block). */
    private static final int PIXEL = 3;

    /** The texture for a vehicle in a scheme; the factory texture for STANDARD or a vehicle without a camo map. */
    public static ResourceLocation get(String vid, Camo camo, ResourceLocation factory) {
        String paint = VehicleModels.PAINT.get(vid);
        if (camo == Camo.STANDARD || paint == null || paint.equals("nato") && camo == Camo.NATO) return factory;
        String key = vid + "_" + camo.name().toLowerCase(java.util.Locale.ROOT);
        ResourceLocation made = MADE.get(key);
        if (made != null) return made;
        ResourceLocation id = ModernArms.id("camo/" + key);
        try {
            NativeImage base = read(factory), map = read(ModernArms.id("textures/entity/vehicle/camo/" + vid + ".png"));
            if (base == null || map == null || base.getWidth() != map.getWidth() || base.getHeight() != map.getHeight()) {
                if (base != null) base.close();
                if (map != null) map.close();
                MADE.put(key, factory);
                return factory;
            }
            repaint(base, map, paint, camo);
            map.close();
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(base));
            MADE.put(key, id);
            return id;
        } catch (Exception e) {
            ModernArms.LOGGER.warn("Could not paint {} in {}: {}", vid, camo, e.toString());
            MADE.put(key, factory);
            return factory;
        }
    }

    /** Forgets the painted textures (on a resource reload they are drawn again). */
    public static void clear() {
        var tm = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation r : MADE.values()) if (r.getPath().startsWith("camo/")) tm.release(r);
        MADE.clear();
    }

    private static NativeImage read(ResourceLocation loc) throws java.io.IOException {
        Optional<Resource> r = Minecraft.getInstance().getResourceManager().getResource(loc);
        if (r.isEmpty()) return null;
        try (InputStream in = r.get().open()) {
            return NativeImage.read(in);
        }
    }

    /** Repaints every painted texel of {@code img} (in place) from the factory paint to the scheme. */
    public static void repaint(NativeImage img, NativeImage map, String paint, Camo camo) {
        int w = img.getWidth(), h = img.getHeight();
        int[] out = new int[3], was = new int[3];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = map.getPixelRGBA(x, y);
                int a = c >>> 24;
                if (a == 0) continue;
                int n = c & 0xFF, m = (c >> 8) & 0xFF, k = (c >> 16) & 0xFF;
                factory(paint, n, m, was);
                if (camo == Camo.URBAN) {
                    // the digital pattern: the fields read at the corner of a small square of texels, a little jitter
                    int bx = x / PIXEL * PIXEL, by = y / PIXEL * PIXEL;
                    int cc = map.getPixelRGBA(bx, by);
                    if (cc >>> 24 != 0) {
                        n = cc & 0xFF;
                        m = (cc >> 8) & 0xFF;
                        k = (cc >> 16) & 0xFF;
                    }
                    int hash = (bx * 73856093) ^ (by * 19349663);
                    n = Math.max(0, Math.min(255, n + ((hash >>> 8) & 31) - 16));
                }
                scheme(camo, n, m, k, out);
                double f = a / 255.0;
                int p = img.getPixelRGBA(x, y);
                int r = clamp((p & 0xFF) + f * (out[0] - was[0]));
                int g = clamp(((p >> 8) & 0xFF) + f * (out[1] - was[1]));
                int b = clamp(((p >> 16) & 0xFF) + f * (out[2] - was[2]));
                img.setPixelRGBA(x, y, (p & 0xFF000000) | (b << 16) | (g << 8) | r);
            }
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    /** The paint the vehicle came in, as the generator laid it (tools/gen_vehicles.py: PAL, Painter.paint_color). */
    private static void factory(String paint, int n, int m, int[] o) {
        switch (paint) {
            case "olive" -> set(o, 88, 96, 60);
            case "tan" -> set(o, 170, 150, 108);
            default -> {
                if (n > 142) set(o, 92, 74, 50);
                else if (m > 158) set(o, 36, 37, 33);
                else set(o, 78, 90, 56);
            }
        }
    }

    /** The paint of a scheme at a texel with these noise fields. */
    public static void scheme(Camo camo, int n, int m, int k, int[] o) {
        switch (camo) {
            case NATO -> factory("nato", n, m, o);
            case WOODLAND -> {
                // US woodland: big blobs of light green, dark green, brown and black
                set(o, 96, 106, 62);
                if (k > 148) set(o, 52, 66, 40);
                if (n > 150) set(o, 100, 76, 50);
                else if (m > 166) set(o, 34, 34, 30);
            }
            case DESERT -> {
                // three-colour desert: sand with brown and pale khaki patches
                set(o, 178, 156, 114);
                if (n > 148) set(o, 130, 102, 72);
                else if (m > 160) set(o, 204, 188, 148);
            }
            case WINTER -> {
                // whitewash over the green: white, with the olive and grey showing through in patches
                set(o, 214, 216, 212);
                if (n > 156) set(o, 86, 94, 60);
                else if (m > 168) set(o, 134, 136, 134);
            }
            case URBAN -> {
                // digital urban: greys in small square pixels
                set(o, 146, 148, 146);
                if (n > 138) set(o, 104, 106, 108);
                if (m > 162) set(o, 62, 64, 68);
                else if (k > 160) set(o, 186, 186, 182);
            }
            default -> set(o, 78, 90, 56);
        }
    }

    private static void set(int[] o, int r, int g, int b) {
        o[0] = r;
        o[1] = g;
        o[2] = b;
    }
}
