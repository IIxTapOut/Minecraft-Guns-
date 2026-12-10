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

    /**
     * Whom a nation's guns fire on (its base's posts): mercenaries and what they drive; another power's men and
     * vehicles in a war with it; in a war with the players, players (not in creative), their soldiers and their
     * vehicles while someone is aboard.
     */
    public static boolean foe(ServerLevel level, Nation n, Entity e) {
        if (e instanceof net.neoforged.neoforge.entity.PartEntity<?> p) e = p.getParent();
        if (!e.isAlive()) return false;
        Nations d = Nations.get(level);
        if (e instanceof de.modernarms.entity.MercenaryEntity) return true;
        if (e instanceof NationSoldierEntity s) return s.nation() != n && (d.atWar(n, s.nation()) || s.foe() == n);
        boolean players = d.atWarWithPlayers(n);
        if (e instanceof net.minecraft.world.entity.player.Player p) return players && !p.getAbilities().instabuild && !p.isSpectator();
        if (e instanceof de.modernarms.entity.SoldierEntity) return players;
        if (e instanceof de.modernarms.vehicle.VehicleEntity v) {
            if (v.type.defense) return false;
            if (v.mercenary()) return true;
            Nation o = v.nation();
            if (o != null) return o != n && d.atWar(n, o);
            return players && !v.foreign() && !v.getPassengers().isEmpty();
        }
        return false;
    }
}
