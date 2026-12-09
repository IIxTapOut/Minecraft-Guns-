package de.modernarms.client;

import de.modernarms.ClientConfig;
import de.modernarms.ModernArms;
import de.modernarms.gun.AcousticSpace;
import de.modernarms.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * How a shot sounds where it is fired and where it is heard. Out in the land it rolls back from the hills and
 * buildings round about: each echo comes from the slope or the wall it bounced off, late by the extra way it went
 * (343 m/s) - in a valley there are several, on open flat land hardly any. In a hall, a bunker or a cave it booms
 * (a room tail, deeper in a big hall). Behind a wall or from another room it is heard dull. Everything is worked
 * out here on the client from the blocks round the sound; nothing goes over the network.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class Acoustics {
    enum Kind { SHOT, QUIET, HEAVY, BLAST, DISTANT }

    private static final Set<String> HEAVY = Set.of("vehicle_hmg", "vehicle_gl", "tank_cannon", "autocannon", "chain_gun", "gau8",
            "rws_mg", "cram", "mortar_fire", "at_launch", "atgm_launch", "sam_launch", "rocket_salvo", "heli_rocket");
    private static final Set<String> BLASTS = Set.of("grenade_explosion", "shell_impact", "cruise_impact");

    private static final Map<Long, Long> LAST_ECHO = new HashMap<>();

    private Acoustics() {}

    static Kind kindOf(ResourceLocation id) {
        String ns = id.getNamespace(), p = id.getPath();
        if (ns.equals("minecraft")) return p.equals("entity.generic.explode") ? Kind.BLAST : null;
        if (!ns.equals(ModernArms.MODID)) return null;
        if (p.endsWith("_shot")) return Kind.SHOT;
        if (p.startsWith("suppressed_")) return Kind.QUIET;
        if (p.startsWith("distant_")) return Kind.DISTANT;
        if (HEAVY.contains(p)) return Kind.HEAVY;
        if (BLASTS.contains(p)) return Kind.BLAST;
        return null;
    }

    @SubscribeEvent
    public static void onPlay(PlaySoundEvent e) {
        SoundInstance s = e.getSound();
        Minecraft mc = Minecraft.getInstance();
        if (s == null || mc.level == null || mc.player == null || s.isRelative() || !ClientConfig.acoustics()) return;
        Kind kind = kindOf(s.getLocation());
        if (kind == null) return;
        s.resolve(mc.getSoundManager());
        float vol = s.getVolume(), pitch = s.getPitch();
        Vec3 src = new Vec3(s.getX(), s.getY(), s.getZ());
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        Level level = mc.level;
        RandomSource rnd = level.random;
        AcousticSpace.Geometry g = AcousticSpace.geometry(level, src, level.getGameTime());
        // through a wall: dull (shots only - an explosion shakes through anyway)
        if ((kind == Kind.SHOT || kind == Kind.HEAVY || kind == Kind.QUIET) && AcousticSpace.occluded(level, ear, src)) {
            e.setSound(new SimpleSoundInstance(ModSounds.SHOT_MUFFLED.get().getLocation(), s.getSource(), vol * (kind == Kind.QUIET ? 0.5f : 0.85f),
                    pitch * (kind == Kind.HEAVY ? 0.8f : 1f), rnd, false, 0, SoundInstance.Attenuation.LINEAR, src.x, src.y, src.z, false));
        }
        if (g.enclosed()) {
            // the room booms: deeper and longer in a big hall
            if (kind == Kind.DISTANT) return;
            boolean hall = g.room() >= 7;
            float rv = vol * (kind == Kind.QUIET ? 0.35f : hall ? 0.95f : 0.7f);
            float rp = (hall ? 0.8f : 1.15f) * (kind == Kind.HEAVY || kind == Kind.BLAST ? 0.8f : 1f) * (0.96f + rnd.nextFloat() * 0.08f);
            later(mc, new SimpleSoundInstance(ModSounds.SHOT_ROOM.get().getLocation(), s.getSource(), rv, rp, rnd, false, 0,
                    SoundInstance.Attenuation.LINEAR, src.x, src.y, src.z, false), 1);
            return;
        }
        if (kind == Kind.QUIET) return;
        long key = BlockPos.containing(src).asLong(), now = level.getGameTime();
        Long last = LAST_ECHO.get(key);
        if (LAST_ECHO.size() > 512) LAST_ECHO.clear();
        if (last != null && now - last < 3) return;                     // a burst: one set of echoes every few ticks
        LAST_ECHO.put(key, now);
        double direct = src.distanceTo(ear);
        float base = switch (kind) {
            case BLAST -> 1.3f;
            case HEAVY -> 1.15f;
            case DISTANT -> 0.55f;
            default -> 1f;
        } * Math.min(vol, 4f);
        float ep = (kind == Kind.HEAVY || kind == Kind.BLAST ? 0.75f : kind == Kind.DISTANT ? 0.9f : 1f);
        for (AcousticSpace.Wall w : AcousticSpace.pick(g.walls())) {
            double path = w.dist() + w.at().distanceTo(ear);
            int delay = (int) Math.round((path - direct) / AcousticSpace.SPEED * 20.0);
            if (delay < 2) continue;
            float v = (float) (base * w.size() * Math.max(0.1, Math.min(0.8, 48.0 / path)));
            later(mc, new SimpleSoundInstance(ModSounds.SHOT_ECHO.get().getLocation(), s.getSource(), v, ep * (0.94f + rnd.nextFloat() * 0.12f),
                    rnd, false, 0, SoundInstance.Attenuation.LINEAR, w.at().x, w.at().y, w.at().z, false), delay);
        }
    }

    private static void later(Minecraft mc, SoundInstance s, int ticks) {
        mc.getSoundManager().playDelayed(s, Math.max(1, ticks));
    }

}
