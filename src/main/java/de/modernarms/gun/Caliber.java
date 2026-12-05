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
    C556("5.56x45mm NATO", "ammo_556"),
    C762X39("7.62x39mm", "ammo_762x39"),
    C762X54R("7.62x54mmR", "ammo_762x54r"),
    C762X51("7.62x51mm NATO", "ammo_762x51"),
    G12("12 Gauge", "ammo_12g"),
    C50BMG(".50 BMG", "ammo_50bmg");

    /** Bullet diameter in mm (shotgun: a single pellet). */
    public float diameterMm() {
        return switch (this) {
            case C9X19 -> 9.0f;
            case C45ACP -> 11.5f;
            case C357 -> 9.1f;
            case C50AE -> 12.7f;
            case C57X28 -> 5.7f;
            case C556 -> 5.6f;
            case C762X39, C762X54R, C762X51 -> 7.8f;
            case G12 -> 8.4f;
            case C50BMG -> 12.9f;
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
}
