package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import java.util.Map;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTER = DeferredRegister.create(Registries.SOUND_EVENT, ModernArms.MODID);

    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> SHOTS = new HashMap<>();

    static {
        for (GunStats s : Guns.ALL.values()) {
            SHOTS.put(s.id(), reg(s.id() + "_shot"));
        }
    }

    public static final DeferredHolder<SoundEvent, SoundEvent> SUPPRESSED_PISTOL = reg("suppressed_pistol");
    public static final DeferredHolder<SoundEvent, SoundEvent> SUPPRESSED_RIFLE = reg("suppressed_rifle");
    public static final DeferredHolder<SoundEvent, SoundEvent> DISTANT_PISTOL = reg("distant_pistol");
    public static final DeferredHolder<SoundEvent, SoundEvent> DISTANT_RIFLE = reg("distant_rifle");
    public static final DeferredHolder<SoundEvent, SoundEvent> DISTANT_HEAVY = reg("distant_heavy");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLIDE_RELEASE = reg("slide_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRENADE_EXPLOSION = reg("grenade_explosion");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLASHBANG = reg("flashbang");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRENADE_PIN = reg("grenade_pin");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLASH_RING = reg("flash_ring");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRENADE_BOUNCE = reg("grenade_bounce");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAG_OUT = reg("mag_out");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAG_IN = reg("mag_in");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHARGE = reg("charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOLT = reg("bolt");
    public static final DeferredHolder<SoundEvent, SoundEvent> PUMP = reg("pump");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHELL_INSERT = reg("shell_insert");
    public static final DeferredHolder<SoundEvent, SoundEvent> BREAK_OPEN = reg("break_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> BREAK_CLOSE = reg("break_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> BELT = reg("belt");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRY_FIRE = reg("dry_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIRE_MODE = reg("fire_mode");
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT_MARKER = reg("hit_marker");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEADSHOT = reg("headshot");
    public static final DeferredHolder<SoundEvent, SoundEvent> IMPACT = reg("impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLYBY = reg("flyby");
    /** A supersonic round passing close: the sharp snap (the slower ones whiz: FLYBY). */
    public static final DeferredHolder<SoundEvent, SoundEvent> BULLET_CRACK = reg("bullet_crack");
    /** Acoustics (client): the echo off a hill or a wall, a room's boom, a shot heard through a wall. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SHOT_ECHO = reg("shot_echo");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHOT_ROOM = reg("shot_room");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHOT_MUFFLED = reg("shot_muffled");
    public static final DeferredHolder<SoundEvent, SoundEvent> ATTACH = reg("attach");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLANE = reg("plane");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_HMG = reg("vehicle_hmg");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_GL = reg("vehicle_gl");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_JEEP = reg("engine_jeep");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_START = reg("engine_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> REFUEL = reg("refuel");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARMOR_RICOCHET = reg("armor_ricochet");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_TANK = reg("engine_tank");
    public static final DeferredHolder<SoundEvent, SoundEvent> TANK_CANNON = reg("tank_cannon");
    public static final DeferredHolder<SoundEvent, SoundEvent> AUTOCANNON = reg("autocannon");
    public static final DeferredHolder<SoundEvent, SoundEvent> ATGM_LAUNCH = reg("atgm_launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> SMOKE_LAUNCH = reg("smoke_launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_SALVO = reg("rocket_salvo");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHELL_IMPACT = reg("shell_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> HELI_ROTOR = reg("heli_rotor");
    public static final DeferredHolder<SoundEvent, SoundEvent> UH60_ROTOR = reg("uh60_rotor");
    public static final DeferredHolder<SoundEvent, SoundEvent> FPV_BUZZ = reg("fpv_buzz");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_CALL = reg("radio_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_SHORT = reg("radio_short");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIO_ALERT = reg("radio_alert");
    public static final DeferredHolder<SoundEvent, SoundEvent> SIREN = reg("siren");
    /** The chime before an announcement over the loudspeakers. */
    public static final DeferredHolder<SoundEvent, SoundEvent> PA_CHIME = reg("pa_chime");
    /** The base's music, track by track (streamed). */
    public static final java.util.List<DeferredHolder<SoundEvent, SoundEvent>> BASE_MUSIC = java.util.List.of(
            reg("base_music_1"), reg("base_music_2"), reg("base_music_3"));
    /** Birds flying up from the trees at a shot. */
    public static final DeferredHolder<SoundEvent, SoundEvent> BIRDS = reg("birds");
    public static final DeferredHolder<SoundEvent, SoundEvent> HELI_START = reg("heli_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHAIN_GUN = reg("chain_gun");
    public static final DeferredHolder<SoundEvent, SoundEvent> HELI_ROCKET = reg("heli_rocket");
    public static final DeferredHolder<SoundEvent, SoundEvent> FLARES = reg("flares");
    public static final DeferredHolder<SoundEvent, SoundEvent> MORTAR_FIRE = reg("mortar_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> MORTAR_WHISTLE = reg("mortar_whistle");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE_JET = reg("engine_jet");
    public static final DeferredHolder<SoundEvent, SoundEvent> GAU8 = reg("gau8");
    public static final DeferredHolder<SoundEvent, SoundEvent> RWS_MG = reg("rws_mg");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRAM = reg("cram");
    public static final DeferredHolder<SoundEvent, SoundEvent> SAM_LAUNCH = reg("sam_launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> AT_LAUNCH = reg("at_launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> SILO_LAUNCH = reg("silo_launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> SILO_KLAXON = reg("silo_klaxon");
    public static final DeferredHolder<SoundEvent, SoundEvent> SILO_HATCH = reg("silo_hatch");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRUISE_ENGINE = reg("cruise_engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRUISE_IMPACT = reg("cruise_impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRUISE_FAR = reg("cruise_far");

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String name) {
        return REGISTER.register(name, () -> SoundEvent.createVariableRangeEvent(ModernArms.id(name)));
    }

    public static SoundEvent shot(GunStats s) {
        return SHOTS.get(s.id()).get();
    }

    private ModSounds() {}
}
