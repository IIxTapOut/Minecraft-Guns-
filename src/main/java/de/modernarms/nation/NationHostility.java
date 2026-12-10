package de.modernarms.nation;

import de.modernarms.entity.NationSoldierEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** For the player's side (soldiers, guns of the base, claymores, the map): a nation's soldier is an enemy only in a war. */
public final class NationHostility {
    private NationHostility() {}

    public static boolean enemy(Entity e) {
        return e instanceof NationSoldierEntity s && s.isAlive() && s.level() instanceof ServerLevel sl && Nations.get(sl).atWarWithPlayers(s.nation());
    }
}
