package de.modernarms.settings;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.network.ModNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

/**
 * The difficulty and settings menu: which game settings it shows on which page, and how the values travel between the
 * menu and the server (as a tag: setting name to value). Only operators - or the owner of a single player world - may
 * change them; everyone else sees them read-only.
 */
public final class Settings {
    private Settings() {}

    /** The pages of the menu. */
    public enum Tab { COMBAT, ENEMIES, BASE, RESOURCES, NATIONS, WORLD }

    /** One setting on one page; key is its name in the config file. */
    public record Entry(Tab tab, ModConfigSpec.ConfigValue<?> value) {
        public String key() {
            List<String> path = value.getPath();
            return path.get(path.size() - 1);
        }

        public boolean preset() {
            return Config.inPreset(value);
        }
    }

    public static final List<Entry> ENTRIES = new ArrayList<>();

    private static void add(Tab t, ModConfigSpec.ConfigValue<?>... values) {
        for (var v : values) ENTRIES.add(new Entry(t, v));
    }

    static {
        add(Tab.COMBAT, Config.DAMAGE_MULTIPLIER, Config.MERCENARY_DAMAGE, Config.SOLDIER_DAMAGE, Config.HEADSHOTS, Config.BLEEDING,
                Config.TERRAIN_DAMAGE, Config.BREAK_GLASS, Config.GUNSHOT_NOISE, Config.NOISE_RANGE, Config.FLANKING);
        add(Tab.ENEMIES, Config.MERCENARY_SPAWNS, Config.MERCENARY_RAIDS, Config.RAID_CHANCE, Config.BASE_ATTACKS,
                Config.BASE_ATTACK_DAYS, Config.BASE_ATTACK_STRENGTH, Config.NEW_CAMPS, Config.NEW_CAMP_DAYS, Config.COMMANDERS,
                Config.COMMANDER_DAYS, Config.MAP_DISCOVERY);
        add(Tab.BASE, Config.SOLDIER_LIMIT, Config.WOUNDED_SOLDIERS, Config.BASE_NO_MONSTERS, Config.DEFENSE_MONSTERS,
                Config.BASE_REPAIR, Config.OUTPOSTS, Config.OUTPOST_DEFENSE, Config.RECON, Config.BASE_LIFE, Config.BASE_RADIO);
        add(Tab.RESOURCES, Config.BUILD_COST, Config.MISSION_REWARD, Config.TRADE_PRICES, Config.FUEL_USE, Config.VEHICLE_FUEL,
                Config.INFINITE_AMMO, Config.CREATIVE_INFINITE_AMMO, Config.BASE_DIESEL, Config.BASE_AMMO, Config.OUTPOST_SUPPLY,
                Config.SUPPLY_DROPS, Config.SUPPLY_DROP_DAYS, Config.CACHES, Config.DEALER, Config.DEALER_DAYS);
        add(Tab.NATIONS, Config.NATIONS, Config.NATION_ATTACKS, Config.NATION_ATTACK_DAYS, Config.NATION_ATTACK_SIZE,
                Config.NATION_ALLY_HELP, Config.NATION_BATTLES, Config.NATION_RECOVERY_DAYS, Config.NATION_GROWTH_DAYS,
                Config.NATION_DISTANCE);
        add(Tab.WORLD, Config.VILLAGE_ALLIES, Config.WORLD_EVENTS, Config.WORLD_EVENT_MINUTES, Config.WEATHER, Config.WRECKS,
                Config.TRACES, Config.GUIDE, Config.RADIO_CALLS);
    }

    public static Entry entry(String key) {
        for (Entry e : ENTRIES) if (e.key().equals(key)) return e;
        return null;
    }

    public static final String PRESET = "difficultyPreset";

    // ------------------------------------------------------------------ values in a tag

    /** Every setting of the menu as it is now, and the preset. */
    public static CompoundTag snapshot() {
        CompoundTag t = new CompoundTag();
        t.putString(PRESET, Config.PRESET.get().name());
        for (Entry e : ENTRIES) put(t, e.key(), e.value().get());
        return t;
    }

    public static void put(CompoundTag t, String key, Object v) {
        if (v instanceof Boolean b) t.putBoolean(key, b);
        else if (v instanceof Integer i) t.putInt(key, i);
        else if (v instanceof Double d) t.putDouble(key, d);
        else if (v instanceof Enum<?> en) t.putString(key, en.name());
    }

    /** The value of an entry in a tag, of the type the setting has; its default if the tag lacks it or it is wrong. */
    public static Object get(CompoundTag t, ModConfigSpec.ConfigValue<?> v, String key) {
        Object def = v.getDefault();
        if (!t.contains(key)) return def;
        if (def instanceof Boolean) return t.getBoolean(key);
        if (def instanceof Integer) return t.getInt(key);
        if (def instanceof Double) return t.getDouble(key);
        if (def instanceof Enum<?> en) {
            for (Object c : en.getDeclaringClass().getEnumConstants())
                if (((Enum<?>) c).name().equals(t.getString(key))) return c;
        }
        return def;
    }

    public static Config.Preset preset(CompoundTag t) {
        for (Config.Preset p : Config.Preset.values()) if (p.name().equals(t.getString(PRESET))) return p;
        return Config.Preset.CUSTOM;
    }

    /**
     * Puts the values of the tag in (corrected into their range), then the preset, and saves the file. Returns how
     * many settings changed.
     */
    @SuppressWarnings("unchecked")
    public static int apply(CompoundTag t) {
        int changed = 0;
        for (Entry e : ENTRIES) {
            if (!t.contains(e.key())) continue;
            var v = (ModConfigSpec.ConfigValue<Object>) e.value();
            Object to = get(t, v, e.key());
            var spec = v.getSpec();
            if (spec != null && !spec.test(to)) to = spec.correct(to);
            if (java.util.Objects.equals(v.get(), to)) continue;
            v.set(to);
            changed++;
        }
        if (t.contains(PRESET) && Config.PRESET.get() != preset(t)) {
            Config.PRESET.set(preset(t));
            changed++;
        }
        Config.applyPreset();
        if (changed > 0) Config.SPEC.save();
        return changed;
    }

    /** Whether this player may change the settings: an operator, or the owner of a single player world. */
    public static boolean mayEdit(ServerPlayer p) {
        return p.hasPermissions(2) || p.server.isSingleplayerOwner(p.getGameProfile());
    }

    // ------------------------------------------------------------------ payloads

    /** Client to server: send me the settings. */
    public record Request() implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ModernArms.id("settings_request"));
        public static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.unit(new Request());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to client: the settings, and whether this player may change them. */
    public record View(CompoundTag values, boolean editable) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ModernArms.id("settings_view"));
        public static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.composite(
                ByteBufCodecs.COMPOUND_TAG, View::values, ByteBufCodecs.BOOL, View::editable, View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: put these settings in. */
    public record Save(CompoundTag values) implements CustomPacketPayload {
        public static final Type<Save> TYPE = new Type<>(ModernArms.id("settings_save"));
        public static final StreamCodec<ByteBuf, Save> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, Save::values, Save::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void requested(ServerPlayer p) {
        ModNetwork.sendTo(p, new View(snapshot(), mayEdit(p)));
    }

    public static void saved(ServerPlayer p, CompoundTag values) {
        if (!mayEdit(p)) {
            p.displayClientMessage(Component.translatable("message.modernarms.settings.no_permission").withStyle(ChatFormatting.RED), false);
            return;
        }
        int n = apply(values);
        ModernArms.LOGGER.info("{} changed {} game settings (preset {})", p.getGameProfile().getName(), n, Config.PRESET.get());
        p.displayClientMessage(Component.translatable("message.modernarms.settings.saved", n).withStyle(ChatFormatting.GREEN), false);
    }
}
