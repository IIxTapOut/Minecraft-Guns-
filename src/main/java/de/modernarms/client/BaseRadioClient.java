package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.fob.LoudspeakerBlock;
import de.modernarms.fob.LoudspeakerBlockEntity;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import javax.annotation.Nullable;

/**
 * Music from the loudspeakers: within {@link #RANGE} blocks of a loudspeaker that is on, the base's tracks play one
 * after the other (volume: the "Jukebox/Note Blocks" slider), from the nearest speaker; going away, the music fades.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class BaseRadioClient {
    public static final double RANGE = 40;
    private static Music playing;
    private static int track, pause;

    private BaseRadioClient() {}

    @Nullable
    static BlockPos nearest(Minecraft mc) {
        if (mc.level == null || mc.player == null) return null;
        Vec3 at = mc.player.position();
        BlockPos best = null;
        double bd = RANGE * RANGE;
        for (BlockPos b : LoudspeakerBlockEntity.CLIENT) {
            double d = b.distToCenterSqr(at);
            if (d > bd) continue;
            BlockState st = mc.level.getBlockState(b);
            if (!st.is(ModBlocks.LOUDSPEAKER.get()) || !st.getValue(LoudspeakerBlock.ON)) continue;
            bd = d;
            best = b;
        }
        return best;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (playing != null && (playing.isStopped() || (playing.age > 40 && !mc.getSoundManager().isActive(playing)))) {
            playing = null;
            pause = 100 + mc.level.random.nextInt(200);
        }
        if (playing != null || --pause > 0) return;
        BlockPos at = nearest(mc);
        if (at == null) return;
        track = (track + 1) % ModSounds.BASE_MUSIC.size();
        playing = new Music(at, track);
        mc.getSoundManager().play(playing);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        if (playing != null) Minecraft.getInstance().getSoundManager().stop(playing);
        playing = null;
        LoudspeakerBlockEntity.CLIENT.clear();
    }

    /** One track, from the nearest speaker that is on; fades out away from the speakers (and stops). */
    static final class Music extends AbstractTickableSoundInstance {
        int age;
        private float fade = 1f;

        Music(BlockPos at, int track) {
            super(ModSounds.BASE_MUSIC.get(track).get(), SoundSource.RECORDS, RandomSource.create());
            x = at.getX() + 0.5;
            y = at.getY() + 0.5;
            z = at.getZ() + 0.5;
            volume = 0.7f;
            attenuation = SoundInstance.Attenuation.LINEAR;
        }

        @Override
        public void tick() {
            age++;
            BlockPos at = nearest(Minecraft.getInstance());
            if (at == null) {
                fade -= 0.05f;
                if (fade <= 0f) stop();
            } else {
                fade = Math.min(1f, fade + 0.05f);
                x = at.getX() + 0.5;
                y = at.getY() + 0.5;
                z = at.getZ() + 0.5;
            }
            volume = 0.7f * Math.max(0f, fade);
        }
    }
}
