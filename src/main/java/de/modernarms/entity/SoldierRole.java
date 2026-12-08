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
 *     <li>ANTI_TANK: carbine and an RPG-7 with a few rockets for crewed enemy vehicles and big monsters.</li>
 *     <li>ENGINEER: shotgun, repairs the side's damaged vehicles and guns nearby.</li>
 *     <li>RADIO: rifle and a field radio; calls a mortar barrage down on enemies further off.</li>
 * </ul>
 */
public enum SoldierRole {
    RIFLEMAN(8, List.of("m4a1", "g36", "g95", "aug", "scar_h"), 30, 0.30, 0.8f, AttachmentType.ACOG, AttachmentType.RED_DOT),
    MACHINE_GUNNER(14, List.of("m249", "mg5"), 40, 0.27, 1.0f, AttachmentType.BIPOD),
    MARKSMAN(14, List.of("m24", "m110", "g28"), 26, 0.30, 0.35f, AttachmentType.VARIABLE_SCOPE),
    MEDIC(10, List.of("mp5", "mp7", "mp5sd"), 30, 0.32, 0.9f, AttachmentType.RED_DOT),
    ANTI_TANK(16, List.of("m4a1", "g95"), 32, 0.29, 0.85f, AttachmentType.RED_DOT),
    ENGINEER(12, List.of("spas_12", "remington_870", "benelli_m4"), 32, 0.30, 0.9f),
    RADIO(15, List.of("m4a1", "g36", "g95"), 30, 0.30, 0.8f, AttachmentType.ACOG, AttachmentType.RED_DOT);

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
