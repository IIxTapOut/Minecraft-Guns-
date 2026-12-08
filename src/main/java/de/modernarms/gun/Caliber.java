package de.modernarms.gun;

/**
 * Real-world calibers. Muzzle velocity is the typical real value in m/s; the
 * gun may override it (barrel length matters).
 */
public enum Caliber {
    C9X19("9x19mm", "ammo_9mm"),
    C45ACP(".45 ACP", "ammo_45acp"),
    C357(".357 Magnum", "ammo_357"),
    C50AE(".50 AE", "ammo_50ae"),
    C57X28("5.7x28mm", "ammo_57x28"),
    C46X30("4.6x30mm", "ammo_46x30"),
    C556("5.56x45mm NATO", "ammo_556"),
    C545X39("5.45x39mm", "ammo_545x39"),
    C762X39("7.62x39mm", "ammo_762x39"),
    C762X54R("7.62x54mmR", "ammo_762x54r"),
    C762X51("7.62x51mm NATO", "ammo_762x51"),
    C338LM(".338 Lapua Magnum", "ammo_338lm"),
    G12("12 Gauge", "ammo_12g"),
    C50BMG(".50 BMG", "ammo_50bmg"),
    /** RPG-7 rocket grenade (85 mm warhead). */
    PG7("PG-7V 85 mm", "rocket_pg7"),
    /** M72 LAW rocket: only used to build new launchers, the tube is thrown away after the shot. */
    R66("66 mm", "rocket_66mm"),
    /** Panzerfaust 3 round: a fresh launch tube with its 110 mm tandem warhead, clamped under the reusable sight. */
    PZF3("110 mm Panzerfaust 3", "rocket_pzf3"),
    /** Low velocity 40 mm grenade (M320, vehicle Mk 19). */
    G40("40x46 mm", "grenade_40mm");

    /** Bullet diameter in mm (shotgun: a single pellet). */
    public float diameterMm() {
        return switch (this) {
            case C9X19 -> 9.0f;
            case C45ACP -> 11.5f;
            case C357 -> 9.1f;
            case C50AE -> 12.7f;
            case C57X28 -> 5.7f;
            case C46X30 -> 4.65f;
            case C545X39 -> 5.6f;
            case C338LM -> 8.6f;
            case C556 -> 5.6f;
            case C762X39, C762X54R, C762X51 -> 7.8f;
            case G12 -> 8.4f;
            case C50BMG -> 12.9f;
            case PG7 -> 85f;
            case R66 -> 66f;
            case PZF3 -> 110f;
            case G40 -> 40f;
        };
    }

    private final String display;
    private final String itemId;

    Caliber(String display, String itemId) {
        this.display = display;
        this.itemId = itemId;
    }

    public String display() { return display; }

    public String itemId() { return itemId; }

    /** Rockets and grenades: fired as explosive projectiles, not bullets. */
    public boolean explosive() {
        return this == PG7 || this == R66 || this == PZF3 || this == G40;
    }
}
