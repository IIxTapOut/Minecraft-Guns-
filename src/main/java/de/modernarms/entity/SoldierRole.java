package de.modernarms.entity;

import de.modernarms.attachment.AttachmentType;

import java.util.List;

/**
 * What a recruited soldier does. Each has its own price at the barracks, weapon, kit and look:
 * <ul>
 *     <li>RIFLEMAN: assault rifle with an optic, helmet and plate carrier.</li>
 *     <li>MACHINE_GUNNER: M249 on a bipod, long suppressive bursts, the heaviest armour.</li>
 *     <li>MARKSMAN: bolt-action rifle with a variable scope, engages from far away, ghillie suit.</li>
 *     <li>MEDIC: SMG, patches up wounded soldiers and their commander.</li>
 * </ul>
 */
public enum SoldierRole {
    RIFLEMAN(8, List.of("m4a1", "g36", "aug", "scar_h"), 30, 0.30, 0.8f, AttachmentType.ACOG, AttachmentType.RED_DOT),
    MACHINE_GUNNER(14, List.of("m249"), 40, 0.27, 1.0f, AttachmentType.BIPOD),
    MARKSMAN(14, List.of("m24"), 26, 0.30, 0.35f, AttachmentType.VARIABLE_SCOPE),
    MEDIC(10, List.of("mp5", "mp7"), 30, 0.32, 0.9f, AttachmentType.RED_DOT);

    /** Price in emeralds. */
    public final int cost;
    public final List<String> guns;
    public final double health, speed;
    /** Multiplier on the base aim error (soldiers are trained: better than mercenaries). */
    public final float spread;
    public final List<AttachmentType> attachments;

    SoldierRole(int cost, List<String> guns, double health, double speed, float spread, AttachmentType... atts) {
        this.cost = cost;
        this.guns = guns;
        this.health = health;
        this.speed = speed;
        this.spread = spread;
        this.attachments = List.of(atts);
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static SoldierRole byId(int id) {
        SoldierRole[] v = values();
        return id >= 0 && id < v.length ? v[id] : RIFLEMAN;
    }
}
