package de.modernarms.gun;

import java.util.List;

/**
 * Blueprints gate the better weapons in survival: pistols and the pump shotgun can be built from the start, the
 * rest needs the matching blueprint in the crafting grid (it is not used up). Blueprints are found in military
 * chests and structures, dropped by mercenaries and sold by the gunsmith villager.
 */
public enum Blueprint {
    SMG("smg", List.of("mp5", "uzi", "p90", "mp7", "mp5sd", "benelli_m4", "spas_12")),
    RIFLE("rifle", List.of("ak47", "m4a1", "aug", "ak74", "g36", "g95", "scar_h")),
    MARKSMAN("marksman", List.of("svd", "m24", "m110", "g28", "barrett_m82", "awm")),
    /** Light machine guns and the heavy MG on its tripod. */
    LMG("lmg", List.of("m249", "pkm", "rpk", "mg5", "hmg_tripod")),
    /** Anti-tank and grenade launchers, and the mortar. */
    LAUNCHER("launcher", List.of("rpg7", "m72_law", "pzf3", "m320", "m32", "mortar")),
    /** Armoured and heavy vehicles: main battle tank, infantry fighting vehicle, rocket launcher, attack helicopter. */
    ARMOR("armor", List.of("tank", "ifv", "rocket_truck", "missile_truck", "attack_helicopter"));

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
