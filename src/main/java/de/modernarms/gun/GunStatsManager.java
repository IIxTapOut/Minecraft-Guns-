package de.modernarms.gun;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.network.GunStatsPayload;
import de.modernarms.network.ModNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Weapon stats from data packs: {@code data/<namespace>/modernarms_guns/<gun id>.json}. The mod ships one file per gun
 * with all values; a data pack can override any subset of fields (e.g. just {@code "damage"}). Identity fields
 * ({@code class}, {@code caliber}) are informational only. Values are synced to clients on join and on /reload.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class GunStatsManager {
    public static final String DIRECTORY = "modernarms_guns";
    private static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, GunStats> ACTIVE = new ConcurrentHashMap<>();
    private static volatile Map<String, String> sources = Map.of();

    private GunStatsManager() {}

    /** The effective stats for a gun: data-pack values if loaded, else the built-in defaults. */
    public static GunStats get(GunStats base) {
        GunStats s = ACTIVE.get(base.id());
        return s == null ? base : s;
    }

    // ------------------------------------------------------------------ JSON

    public static JsonObject toJson(GunStats s) {
        JsonObject o = new JsonObject();
        o.addProperty("class", s.gunClass().name().toLowerCase(Locale.ROOT));
        o.addProperty("caliber", s.caliber().name().toLowerCase(Locale.ROOT));
        o.addProperty("damage", s.damage());
        o.addProperty("rpm", s.rpm());
        o.addProperty("magazine", s.magazine());
        JsonArray modes = new JsonArray();
        s.fireModes().forEach(m -> modes.add(m.id()));
        o.add("fire_modes", modes);
        o.addProperty("muzzle_velocity", s.muzzleVelocity());
        o.addProperty("recoil_vertical", s.recoilVertical());
        o.addProperty("recoil_horizontal", s.recoilHorizontal());
        o.addProperty("hip_spread", s.hipSpread());
        o.addProperty("ads_spread", s.adsSpread());
        o.addProperty("reload_ticks", s.reloadTicks());
        o.addProperty("empty_reload_extra_ticks", s.emptyReloadExtraTicks());
        o.addProperty("effective_range", s.effectiveRange());
        o.addProperty("pellets", s.pellets());
        o.addProperty("headshot_multiplier", s.headshotMultiplier());
        o.addProperty("armor_penetration", s.armorPenetration());
        o.addProperty("ads_zoom", s.adsZoom());
        o.addProperty("aim_ticks", s.aimTicks());
        JsonArray slots = new JsonArray();
        for (AttachmentSlot sl : AttachmentSlot.values()) if (s.slots().contains(sl)) slots.add(sl.name().toLowerCase(Locale.ROOT));
        o.add("attachment_slots", slots);
        o.addProperty("sound_volume", s.soundVolume());
        o.addProperty("knockback", s.knockback());
        return o;
    }

    public static String toJsonString(GunStats s) {
        return GSON.toJson(toJson(s));
    }

    private static float f(JsonObject o, String k, float def, float min, float max) {
        return o.has(k) ? Math.max(min, Math.min(max, o.get(k).getAsFloat())) : def;
    }

    private static int i(JsonObject o, String k, int def, int min, int max) {
        return o.has(k) ? Math.max(min, Math.min(max, o.get(k).getAsInt())) : def;
    }

    /** Applies the fields present in the JSON on top of the given stats (values are clamped to sane ranges). */
    public static GunStats apply(GunStats b, JsonObject o) {
        List<FireMode> modes = b.fireModes();
        if (o.has("fire_modes")) {
            List<FireMode> list = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("fire_modes")) {
                FireMode m = FireMode.byName(e.getAsString());
                if (!list.contains(m)) list.add(m);
            }
            if (!list.isEmpty()) modes = List.copyOf(list);
        }
        var slots = b.slots();
        if (o.has("attachment_slots")) {
            EnumSet<AttachmentSlot> set = EnumSet.noneOf(AttachmentSlot.class);
            for (JsonElement e : o.getAsJsonArray("attachment_slots")) {
                try {
                    set.add(AttachmentSlot.valueOf(e.getAsString().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ex) {
                    LOG.warn("Unknown attachment slot '{}' for gun {}", e.getAsString(), b.id());
                }
            }
            slots = set;
        }
        return new GunStats(b.id(), b.gunClass(), b.caliber(),
                f(o, "damage", b.damage(), 0, 1000), i(o, "rpm", b.rpm(), 1, 3000), i(o, "magazine", b.magazine(), 1, 1000),
                modes, f(o, "muzzle_velocity", b.muzzleVelocity(), 20, 3000),
                f(o, "recoil_vertical", b.recoilVertical(), 0, 90), f(o, "recoil_horizontal", b.recoilHorizontal(), 0, 90),
                f(o, "hip_spread", b.hipSpread(), 0, 45), f(o, "ads_spread", b.adsSpread(), 0, 45),
                i(o, "reload_ticks", b.reloadTicks(), 1, 2000), i(o, "empty_reload_extra_ticks", b.emptyReloadExtraTicks(), 0, 2000),
                b.singleShellReload(), f(o, "effective_range", b.effectiveRange(), 1, 1000), i(o, "pellets", b.pellets(), 1, 64),
                f(o, "headshot_multiplier", b.headshotMultiplier(), 0, 20), f(o, "armor_penetration", b.armorPenetration(), 0, 1),
                f(o, "ads_zoom", b.adsZoom(), 1, 20), b.builtInScope(), i(o, "aim_ticks", b.aimTicks(), 1, 200), slots,
                b.moveSpeedPenalty(), b.boltAction(), b.pumpAction(), b.breakAction(),
                f(o, "sound_volume", b.soundVolume(), 0, 50), f(o, "knockback", b.knockback(), 0, 10), b.disposable());
    }

    /** Replace the active stats with the given JSON documents (by gun id). */
    public static void load(Map<String, String> jsonById) {
        Map<String, GunStats> next = new HashMap<>();
        for (var e : jsonById.entrySet()) {
            GunStats base = Guns.ALL.get(e.getKey());
            if (base == null) {
                LOG.warn("Gun stats for unknown gun '{}' ignored", e.getKey());
                continue;
            }
            try {
                next.put(base.id(), apply(base, JsonParser.parseString(e.getValue()).getAsJsonObject()));
            } catch (RuntimeException ex) {
                LOG.error("Invalid gun stats for {}: {}", e.getKey(), ex.toString());
            }
        }
        ACTIVE.clear();
        ACTIVE.putAll(next);
        sources = Map.copyOf(jsonById);
    }

    public static void reset() {
        ACTIVE.clear();
        sources = Map.of();
    }

    public static Map<String, String> sources() {
        return sources;
    }

    // ------------------------------------------------------------------ data pack loading & sync

    static final class Listener extends SimpleJsonResourceReloadListener {
        Listener() {
            super(GSON, DIRECTORY);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller profiler) {
            // several namespaces may define the same gun: later packs win per field, so merge objects in order
            Map<String, JsonObject> merged = new HashMap<>();
            files.forEach((id, json) -> {
                if (!json.isJsonObject()) return;
                JsonObject target = merged.computeIfAbsent(id.getPath(), k -> new JsonObject());
                json.getAsJsonObject().entrySet().forEach(en -> target.add(en.getKey(), en.getValue()));
            });
            Map<String, String> strings = new HashMap<>();
            merged.forEach((k, v) -> strings.put(k, GSON.toJson(v)));
            load(strings);
            LOG.info("Loaded data-pack stats for {} guns", ACTIVE.size());
        }
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent e) {
        e.addListener(new Listener());
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent e) {
        GunStatsPayload p = new GunStatsPayload(sources);
        e.getRelevantPlayers().forEach(sp -> ModNetwork.sendTo(sp, p));
    }
}
