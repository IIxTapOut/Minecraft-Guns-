package de.modernarms.client;

import de.modernarms.network.HitMarkerPayload;
import de.modernarms.network.RecoilPayload;
import de.modernarms.network.ReloadStatePayload;
import de.modernarms.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;

public final class ClientPacketHandler {
    private ClientPacketHandler() {}

    public static void recoil(RecoilPayload p) {
        ClientGunState.pendingPitch += p.pitch();
        ClientGunState.pendingYaw += p.yaw();
        ClientGunState.kick = Math.min(1.2f, ClientGunState.kick + 0.35f + p.pitch() * 0.08f);
    }

    public static void hitMarker(HitMarkerPayload p) {
        ClientGunState.hitMarker = ClientGunState.hitMarkerMax;
        ClientGunState.hitHeadshot = p.headshot();
        ClientGunState.hitKill = p.kill();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                p.headshot() ? ModSounds.HEADSHOT.get() : ModSounds.HIT_MARKER.get(), 1f, p.headshot() ? 0.9f : 0.6f));
    }

    public static void impact(de.modernarms.network.ImpactPayload p) {
        BulletHoles.add(p);
    }

    public static void attachWork(de.modernarms.network.AttachPayloads.Work p) {
        ClientGunState.attachTotal = p.ticks();
        ClientGunState.attachLeft = p.ticks();
        ClientGunState.attachType = p.attachment();
        ClientGunState.attachInstall = p.install();
        ClientGunState.attachHold = 0;
    }

    public static void reload(ReloadStatePayload p) {
        ClientGunState.reloadTotal = p.totalTicks();
        ClientGunState.reloadLeft = p.totalTicks();
    }
}
