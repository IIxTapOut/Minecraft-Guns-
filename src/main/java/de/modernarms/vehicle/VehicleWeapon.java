package de.modernarms.vehicle;

/**
 * Vehicle-mounted weapons. Each draws from the vehicle's ammunition store (filled by right-clicking the vehicle with
 * the matching ammo items).
 */
public enum VehicleWeapon {
    /** Pintle-mounted .50 cal heavy machine gun (also the tank's remote weapon station). */
    HMG("hmg", "ammo_50bmg", 400, 550, 13f, 0.85f, 890f, 0.9f, 120f, null),
    /** Mk 19 automatic grenade launcher: slow, arcing 40 mm high-explosive rounds. */
    GL40("gl40", "grenade_40mm", 48, 110, 0f, 0f, 4.2f, 0.6f, 0f, ShellEntity.Kind.HE_40MM),
    /** 120 mm armour-piercing fin-stabilised dart: flat, fast, goes through armour, no blast. */
    CANNON_AP("cannon_ap", "tank_shell_ap", 20, 12, 0f, 0f, 11f, 0.08f, 0f, ShellEntity.Kind.AP_120),
    /** 120 mm high-explosive round: big blast and fragments against infantry and buildings, weak against armour. */
    CANNON_HE("cannon_he", "tank_shell_he", 20, 12, 0f, 0f, 7f, 0.15f, 0f, ShellEntity.Kind.HE_120),
    /** 7.62 mm coaxial machine gun beside the main gun. */
    COAX("coax", "ammo_762x51", 600, 700, 9f, 0.5f, 830f, 0.7f, 90f, null),
    /** 25 mm autocannon: explosive rounds in quick succession, chews through light armour. */
    AUTOCANNON("autocannon", "autocannon_25mm", 150, 200, 0f, 0f, 6.5f, 0.35f, 0f, ShellEntity.Kind.HE_25MM),
    /** 30 mm cannon of the Puma: heavier explosive rounds than the 25 mm, a little slower. */
    MK30("mk30", "autocannon_30mm", 200, 200, 0f, 0f, 6.8f, 0.3f, 0f, ShellEntity.Kind.HE_30MM),
    /** Wire-guided anti-tank missile: follows the gunner's aim point, defeats heavy armour. */
    ATGM("atgm", "atgm_missile", 4, 12, 0f, 0f, 0.9f, 0f, 0f, ShellEntity.Kind.ATGM),
    /** 12-tube artillery rocket pod: ripples its rockets onto the point the driver is looking at. */
    ROCKETS("rockets", "artillery_rocket", 36, 400, 0f, 0f, (float) Artillery.SPEED, 1.3f, 0f, ShellEntity.Kind.ARTY),
    /** Helicopter chin gun: 30 mm high-explosive rounds, fast enough to walk onto a target. */
    CHAIN_GUN("chain_gun", "autocannon_30mm", 300, 600, 0f, 0f, 6.0f, 0.7f, 0f, ShellEntity.Kind.HE_30MM),
    /** 70 mm unguided rockets from the wing pods, fired along the nose, alternating left and right. */
    HYDRA("heli_rockets", "rocket_70mm", 38, 300, 0f, 0f, 3.0f, 0.9f, 0f, ShellEntity.Kind.ROCKET_70MM),
    /** 81 mm mortar: lobs a bomb high onto the point the gunner looks at, one round every few seconds. */
    MORTAR("mortar", "mortar_shell", 16, 20, 0f, 0f, (float) Artillery.MORTAR_SPEED, 0.8f, 0f, ShellEntity.Kind.MORTAR_81),
    /** 81 mm smoke bomb: a wide smoke screen where it lands. */
    MORTAR_SMOKE("mortar_smoke", "mortar_smoke", 16, 20, 0f, 0f, (float) Artillery.MORTAR_SPEED, 0.8f, 0f, ShellEntity.Kind.MORTAR_SMOKE),
    /** 81 mm illumination bomb: pops high above the target, a flare drifts down under its parachute and lights the area. */
    /** 155 mm howitzer, low-angle fire: flat and far, up to about 320 blocks. */
    HOWITZER("howitzer", "artillery_shell_155", 30, 12, 0f, 0f, (float) Artillery.HOWITZER_SPEED, 0.5f, 0f, ShellEntity.Kind.HE_155),
    /** The same gun in high-angle fire: steep plunging arc over hills and walls, 120 to 300 blocks. */
    HOWITZER_HIGH("howitzer_high", "artillery_shell_155", 30, 12, 0f, 0f, (float) Artillery.HOWITZER_SPEED, 0.5f, 0f, ShellEntity.Kind.HE_155),
    /** Twin 35 mm anti-aircraft cannons: proximity-fuzed rounds that burst next to anything flying. */
    FLAK("flak", "autocannon_35mm", 320, 550, 0f, 0f, 7.0f, 0.45f, 0f, ShellEntity.Kind.FLAK_35),
    /** Laser-guided missile off a drone's wing: flies to whatever the drone's camera looks at. */
    HELLFIRE("hellfire", "hellfire_missile", 2, 20, 0f, 0f, 0.9f, 0f, 0f, ShellEntity.Kind.HELLFIRE),
    /** GAU-8 rotary cannon of the A-10: armour-piercing incendiary 30 mm in a torrent, along the nose. */
    GAU8("gau8", "autocannon_30mm", 600, 1200, 0f, 0f, 6.5f, 0.6f, 0f, ShellEntity.Kind.API_30),
    /** A fighter's internal cannon: 25 mm explosive rounds along the nose. */
    JET_GUN("jet_gun", "autocannon_25mm", 220, 1200, 0f, 0f, 7.0f, 0.45f, 0f, ShellEntity.Kind.HE_25MM),
    /** Heat-seeking air-to-air missile: locks onto something flying in front of the nose and chases it. */
    AAM("aam", "aam_missile", 4, 40, 0f, 0f, 1.4f, 0f, 0f, ShellEntity.Kind.AAM),
    /** 500 lb free-fall bomb: dropped with the aircraft's own speed, a huge blast where it lands. */
    BOMB("bomb", "aircraft_bomb", 6, 150, 0f, 0f, 0f, 0f, 0f, ShellEntity.Kind.BOMB),
    /** A bomber's internal bay: the same bombs, many of them, released in a quick stick while the trigger is held. */
    BOMB_BAY("bomb_bay", "aircraft_bomb", 16, 300, 0f, 0f, 0f, 0f, 0f, ShellEntity.Kind.BOMB),
    /** Gunship's 25 mm Gatling: a hose of explosive rounds out of the left side, at whatever the gunner looks at. */
    GUNSHIP_25("gunship_gatling", "autocannon_25mm", 300, 1800, 0f, 0f, 7.0f, 0.5f, 0f, ShellEntity.Kind.HE_25MM),
    /** Gunship's 40 mm cannon: a steady beat of heavier explosive rounds, good against light vehicles. */
    BOFORS_40("bofors", "autocannon_40mm", 64, 100, 0f, 0f, 6.5f, 0.25f, 0f, ShellEntity.Kind.HE_40_GUN),
    /** Gunship's 105 mm howitzer: one big shell every few seconds, the heaviest punch of the three. */
    HOWITZER_105("howitzer_105", "howitzer_shell_105", 20, 10, 0f, 0f, 6.0f, 0.12f, 0f, ShellEntity.Kind.HE_105),
    MORTAR_FLARE("mortar_flare", "mortar_flare", 16, 20, 0f, 0f, (float) Artillery.MORTAR_SPEED, 0.8f, 0f, ShellEntity.Kind.MORTAR_FLARE),
    /** M134 six-barrel minigun pair on the Little Bird's weapon bar: a stream of 7.62 mm along the nose, left and right in turn. */
    MINIGUN("minigun", "ammo_762x51", 1500, 1200, 9f, 0.5f, 840f, 1.3f, 110f, null),
    /** M240H machine gun on a pintle in each door of the transport helicopter: 7.62 mm out to either side. */
    DOOR_GUN("door_gun", "ammo_762x51", 800, 750, 9f, 0.5f, 840f, 1.0f, 100f, null),
    /** FPV drone: marks what the camera looks at (also as the map target). Needs no ammunition. */
    MARKER("marker", "", 1, 60, 0f, 0f, 0f, 0f, 0f, null),
    /** FPV drone: scans the area round the point the camera looks at for hostiles in its view. Needs no ammunition. */
    SCAN("scan", "", 1, 20, 0f, 0f, 0f, 0f, 0f, null),
    /**
     * Close-in defence gun of the base: a rotary 25 mm cannon firing a stream of rounds that burst next to incoming
     * mortar bombs, rockets and grenades and take them out of the air. Useless against anything on the ground.
     */
    CRAM("cram", "autocannon_25mm", 600, 1200, 0f, 0f, 7.5f, 0.55f, 0f, ShellEntity.Kind.CRAM),
    /** Anti-aircraft battery of the base: heat-seeking missiles against helicopters, slow to reload. */
    SAM("sam", "aam_missile", 4, 20, 0f, 0f, 1.2f, 0f, 0f, ShellEntity.Kind.AAM),
    /**
     * Heavy tactical missile from the 8x8 launcher's container: launched upright, it flies a fixed ballistic path to
     * the map coordinates it was given before launch (no seeker, no guidance) and lands somewhere inside a scatter
     * circle that grows with the distance. Conventional high-explosive warhead.
     */
    TACTICAL("tactical_missile", "tactical_missile", 4, 10, 0f, 0f, 0.6f, 0f, 0f, ShellEntity.Kind.BALLISTIC);

    /** Shortest and longest distance the tactical missile can be sent (blocks). */
    public static final double BALLISTIC_MIN = 150, BALLISTIC_MAX = 2000;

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

    /**
     * Supply points a full load costs (an ammunition crate, a supply truck, the base's ammunition store): a belt of
     * rifle rounds is cheap, a rack of artillery rockets or a bomb bay dear. One point gives 1/{@code loadPoints} of a load.
     */
    public int loadPoints() {
        return switch (this) {
            case MARKER, SCAN -> 1;
            case HMG, COAX, MINIGUN, DOOR_GUN -> 3;
            case GL40, MORTAR, MORTAR_SMOKE, MORTAR_FLARE, HELLFIRE -> 4;
            case AUTOCANNON, MK30, CHAIN_GUN, FLAK, GAU8, JET_GUN, GUNSHIP_25, CRAM, ATGM, AAM, SAM -> 6;
            case CANNON_AP, CANNON_HE, HYDRA, BOFORS_40, HOWITZER_105, BOMB -> 8;
            case ROCKETS, HOWITZER, HOWITZER_HIGH -> 12;
            case BOMB_BAY, TACTICAL -> 16;
        };
    }

    /** Rounds one supply point buys (at least one). */
    public int perPoint() {
        return Math.max(1, Math.round(capacity / (float) loadPoints()));
    }

    /** Reconnaissance tools of the FPV drone: no rounds, no projectile. */
    public boolean recon() {
        return this == MARKER || this == SCAN;
    }

    /** Slow weapons are loaded by hand: one shot per trigger pull, the HUD shows the reload. */

    public boolean singleShot() {
        return rpm <= 60;
    }

    /** Main gun rounds share the breech: switching between them means unloading and reloading. */
    public boolean mainGun() {
        return this == CANNON_AP || this == CANNON_HE;
    }

    /** Indirect fire: the launcher elevates itself to land on the aim point instead of following the view. */
    public boolean artillery() {
        return this == ROCKETS || mortar() || howitzer();
    }

    /** Fired upright at map coordinates and flown to them out of sight: its own fire control, no artillery view. */
    public boolean ballistic() {
        return this == TACTICAL;
    }

    /** Artillery rockets from a launcher (not a gun barrel): ripple-fired from a pod on a turntable. */
    public boolean rocketArtillery() {
        return artillery() && !howitzer() && !mortar();
    }

    /** The 155 mm gun in either of its two fire modes (one store of shells). */
    public boolean howitzer() {
        return this == HOWITZER || this == HOWITZER_HIGH;
    }

    /** The three 81 mm rounds: same tube, same ballistics. */
    public boolean mortar() {
        return this == MORTAR || this == MORTAR_SMOKE || this == MORTAR_FLARE;
    }

    /** Fixed to the airframe: fires along the nose (within a small cone), not where the turret points. */
    public boolean fixedForward() {
        return this == HYDRA || this == GAU8 || this == JET_GUN || this == MINIGUN;
    }

    /** Carried in pairs under the wings (or in the bay): left and right in turn. */
    public boolean paired() {
        return this == HYDRA || this == AAM || this == BOMB || this == BOMB_BAY || this == ATGM || this == MINIGUN;
    }

    /** Free-fall bombs: let go with the aircraft's own speed, no push of their own. */
    public boolean dropped() {
        return this == BOMB || this == BOMB_BAY;
    }
}
