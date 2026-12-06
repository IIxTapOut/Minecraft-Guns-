package de.modernarms.world;

import de.modernarms.network.ExplosionFxPayload;
import de.modernarms.network.ModNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Server side of the visual effects: tells the clients in sight to draw them. */
public final class Effects {
    private Effects() {}

    /** Fire, smoke, dust and sparks of a detonation; size is about the blast power (a grenade 2, a big bomb 5). */
    public static void explosion(ServerLevel sl, Vec3 c, float size) {
        double range = 96 + size * 64;
        ExplosionFxPayload p = new ExplosionFxPayload(c.x, c.y, c.z, size);
        for (ServerPlayer pl : sl.players()) {
            if (pl.position().distanceToSqr(c) < range * range) ModNetwork.sendTo(pl, p);
        }
    }
}
