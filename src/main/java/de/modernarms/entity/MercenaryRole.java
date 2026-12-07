package de.modernarms.entity;

import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * What a mercenary does in its squad. Each role has its own look (skin), weapons and behaviour:
 * <ul>
 *     <li>RIFLEMAN: the all-rounder (pistol, SMG, rifle or shotgun).</li>
 *     <li>SNIPER: ghillie suit, marksman rifle, engages from far away, its scope glints before it fires.</li>
 *     <li>HEAVY: machine gun, always helmet and plate carrier, tough and slow, long suppressive bursts.</li>
 *     <li>MEDIC: red cross armbands, bandages wounded squad mates.</li>
 *     <li>OFFICER: beret, radios its target to every mercenary nearby, better loot.</li>
 * </ul>
 */
public enum MercenaryRole {
    RIFLEMAN(55, null, 24, 0.30, 1.0f),
    SNIPER(11, List.of("svd", "m24", "mosin_nagant", "awm", "m110"), 22, 0.30, 0.45f),
    HEAVY(12, List.of("m249", "pkm", "rpk"), 36, 0.25, 1.15f),
    MEDIC(12, List.of("mp5", "glock_17", "uzi"), 24, 0.32, 1.0f),
    OFFICER(10, List.of("m1911", "desert_eagle", "m4a1", "aug", "scar_h"), 28, 0.30, 0.85f);

    public final int weight;
    /** null = the general random weapon pool */
    public final List<String> guns;
    public final double health, speed;
    /** multiplier on the base aim error */
    public final float spread;

    MercenaryRole(int weight, List<String> guns, double health, double speed, float spread) {
        this.weight = weight;
        this.guns = guns;
        this.health = health;
        this.speed = speed;
        this.spread = spread;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static MercenaryRole random(RandomSource rnd) {
        int total = 0;
        for (MercenaryRole r : values()) total += r.weight;
        int roll = rnd.nextInt(total);
        for (MercenaryRole r : values()) {
            roll -= r.weight;
            if (roll < 0) return r;
        }
        return RIFLEMAN;
    }

    public static MercenaryRole byId(int id) {
        MercenaryRole[] v = values();
        return id >= 0 && id < v.length ? v[id] : RIFLEMAN;
    }
}
