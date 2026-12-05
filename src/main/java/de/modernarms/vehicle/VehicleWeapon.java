package de.modernarms.vehicle;

/**
 * Vehicle-mounted weapons. Each draws from the vehicle's ammunition store (filled by right-clicking the vehicle with
 * the matching ammo items).
 */
public enum VehicleWeapon {
    /** Pintle-mounted .50 cal heavy machine gun. */
    HMG("hmg", "ammo_50bmg", 400, 550, 13f, 0.85f, 890f, 0.9f, 120f, null),
    /** Mk 19 automatic grenade launcher: slow, arcing 40 mm high-explosive rounds. */
    GL40("gl40", "grenade_40mm", 48, 110, 0f, 0f, 4.2f, 0.6f, 0f, ShellEntity.Kind.HE_40MM);

    public final String id;
    /** Ammo item id (modernarms namespace) and how many rounds the vehicle can store. */
    public final String ammoItem;
    public final int capacity;
    public final int rpm;
    /** Bullet weapons: damage, penetration, muzzle velocity (m/s), spread (deg), effective range. Shell weapons: velocity in blocks per tick. */
    public final float damage, armorPen, velocity, spread, range;
    /** Non-null for weapons that fire explosive shells instead of bullets. */
    public final ShellEntity.Kind shell;

    VehicleWeapon(String id, String ammoItem, int capacity, int rpm, float damage, float armorPen, float velocity,
                  float spread, float range, ShellEntity.Kind shell) {
        this.id = id;
        this.ammoItem = ammoItem;
        this.capacity = capacity;
        this.rpm = rpm;
        this.damage = damage;
        this.armorPen = armorPen;
        this.velocity = velocity;
        this.spread = spread;
        this.range = range;
        this.shell = shell;
    }

    public float ticksPerShot() {
        return 1200f / rpm;
    }
}
