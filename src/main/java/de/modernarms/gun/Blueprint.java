package de.modernarms.gun;

import java.util.List;

/**
 * Blueprints gate the better weapons in survival: pistols and the pump shotgun can be built from the start, the
 * rest needs the matching blueprint in the crafting grid (it is not used up). Blueprints are found in military
 * chests and structures, dropped by mercenaries and sold by the gunsmith villager.
 */
public enum Blueprint {
    SMG("smg", List.of("mp5", "uzi", "p90", "benelli_m4")),
    RIFLE("rifle", List.of("ak47", "m4a1", "aug")),
    MARKSMAN("marksman", List.of("svd", "m24", "barrett_m82")),
    LMG("lmg", List.of("m249", "pkm")),
    /** Anti-tank and grenade launchers. */
    LAUNCHER("launcher", List.of("rpg7", "m72_law", "m320")),
    /** Armoured and heavy vehicles: main battle tank, infantry fighting vehicle, rocket launcher, attack helicopter. */
    ARMOR("armor", List.of("tank", "ifv", "rocket_truck", "attack_helicopter"));

    private final String id;
    private final List<String> guns;

    Blueprint(String id, List<String> guns) {
        this.id = id;
        this.guns = guns;
    }

    public String id() {
        return id;
    }

    public String itemId() {
        return "blueprint_" + id;
    }

    public List<String> guns() {
        return guns;
    }

    public static Blueprint forGun(String gunId) {
        for (Blueprint b : values()) if (b.guns.contains(gunId)) return b;
        return null;
    }
}
