package de.modernarms.vehicle;

import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Static data of a vehicle class. Positions are in "design space" (blocks; x = right of the driver, y = up,
 * z = forward, origin on the ground in the middle of the vehicle) - the same space tools/gen_vehicles.py builds the
 * model in. Points on the turret are given for the turret facing forward.
 */
public enum VehicleType {
    JEEP(new Builder("jeep").size(2.3f, 1.9f, 4.6f).health(80f).armor(0f, 1.0f)
            .drive(0.62, 0.016, 0.05, 4.2f, 1.1f).fuel(60f, 0.0042f, 0.0004f)
            // driver, the gunner standing at the MG in the back, front passenger, second rear seat
            .seats(new Vec3(-0.45, 0.92, -0.05), new Vec3(-0.72, 1.12, -1.45), new Vec3(0.45, 0.92, -0.05), new Vec3(0.72, 1.12, -1.45))
            .gunner(1)
            .weapons(VehicleWeapon.HMG)
            .turret(new Vec3(0, 2.2, -0.94), 14f, 3.5f, 22f, 12f, 1.62)
            .lamp(new Vec3(0.65, 1.98, 1.1), false)
            .camera(6.5f).wheels(1.45, 0.9, 0.45)),
    /** Main battle tank: thick armour, 120 mm gun with AP and HE rounds plus a coaxial MG. */
    TANK(new Builder("tank").size(3.3f, 2.3f, 6.6f).health(400f).armor(1.2f, 0.25f)
            .drive(0.40, 0.010, 0.04, 2.4f, 1.1f).fuel(200f, 0.012f, 0.0012f)
            // commander and gunner inside the turret, two riders on the engine deck
            .seats(new Vec3(0.55, 1.45, -0.75), new Vec3(-0.45, 1.45, -0.75), new Vec3(-1.05, 1.42, -2.65), new Vec3(1.05, 1.42, -2.65))
            .enclosed(2).gunner(1)
            .weapons(VehicleWeapon.CANNON_AP, VehicleWeapon.CANNON_HE, VehicleWeapon.COAX)
            .turretRing(new Vec3(0, 1.34, -0.3))
            .turret(new Vec3(0, 1.72, 1.55), 3.0f, 1.5f, 18f, 9f, 3.45)
            .mount(VehicleWeapon.COAX, new Vec3(0.27, 1.63, 1.55), 0.6)
            .mount(VehicleWeapon.HMG, new Vec3(-0.44, 2.5, -0.25), 1.15)
            .camera(10f).wheels(2.0, 1.33, 0.3).tracked().engine(0.85f)),
    /** Infantry fighting vehicle: carries four soldiers under armour, 25 mm autocannon, optional missiles. */
    IFV(new Builder("ifv").size(3.0f, 2.2f, 6.0f).health(260f).armor(0.9f, 0.4f)
            .drive(0.5, 0.013, 0.045, 3.0f, 1.1f).fuel(150f, 0.009f, 0.001f)
            .seats(new Vec3(0.4, 0.95, 0.1), new Vec3(-0.4, 0.95, 0.1), new Vec3(-0.5, 0.65, -1.45), new Vec3(0.5, 0.65, -1.45),
                    new Vec3(-0.5, 0.65, -2.25), new Vec3(0.5, 0.65, -2.25)).enclosed(6).gunner(1)
            .weapons(VehicleWeapon.AUTOCANNON, VehicleWeapon.COAX)
            .turretRing(new Vec3(0, 1.56, 0))
            .turret(new Vec3(0, 1.86, 0.9), 4.0f, 2.5f, 40f, 8f, 2.55)
            .mount(VehicleWeapon.COAX, new Vec3(0.3, 1.82, 0.9), 0.45)
            .mount(VehicleWeapon.ATGM, new Vec3(-1.1, 1.92, -0.2), 0.85)
            .lamp(new Vec3(0.56, 2.5, 0.5), true)
            .camera(9f).wheels(1.8, 1.21, 0.27).tracked().engine(1.05f)),
    /**
     * 6x6 truck with a 12-tube artillery rocket pod on a turntable behind the cab. The pod elevates itself to land a
     * ripple of rockets on the point the driver looks at, up to about 250 blocks away. Soft-skinned and slow to reload.
     */
    ROCKET_TRUCK(new Builder("rocket_truck").size(2.6f, 3.0f, 7.6f).health(180f).armor(0f, 0.9f)
            .drive(0.55, 0.011, 0.04, 2.4f, 1.1f).fuel(180f, 0.009f, 0.0009f)
            .seats(new Vec3(-0.55, 1.42, 2.95), new Vec3(0.55, 1.42, 2.95)).enclosed(2).gunner(1)
            .weapons(VehicleWeapon.ROCKETS)
            .turretRing(new Vec3(0, 1.5, -1.2))
            .turret(new Vec3(0, 2.0, -2.9), 2.0f, 1.2f, 50f, 0f, 3.6)
            .camera(11f).wheels(2.05, 1.0, 0.55).engine(0.8f)),
    /**
     * Two-seat attack helicopter: flies (space climbs, sprint key sinks, W/S tilt it forwards and back, A/D turn), a
     * 30 mm chain gun in a chin turret that follows the pilot's view, and unguided rockets that leave the wing pods
     * roughly along the nose. Lightly armoured against rifle fire; the rotor has to spin up before it lifts.
     */
    HELICOPTER(new Builder("attack_helicopter").size(2.4f, 3.0f, 9.4f).health(160f).armor(0.6f, 0.9f)
            .drive(1.5, 0.03, 0.04, 3.2f, 0.6f).fuel(240f, 0.012f, 0.005f)
            .seats(new Vec3(0, 1.4, 1.25), new Vec3(0, 1.12, 2.42)).enclosed(2).gunner(1)
            .weapons(VehicleWeapon.CHAIN_GUN, VehicleWeapon.HYDRA)
            .turretRing(new Vec3(0, 0.7, 2.25))
            .turret(new Vec3(0, 0.6, 2.25), 7f, 5f, 15f, 60f, 1.25).traverseLimit(110f)
            .camera(13f).wheels(1.14, 0.8, 0.24).aircraft().engine(1f)),
    /**
     * Browning .50 cal heavy machine gun on a low tripod: set it down, sit behind it and it swings with your view.
     * Carried off again like a vehicle (sneak + use with an empty hand).
     */
    HMG_TRIPOD(new Builder("hmg_tripod").size(1.1f, 1.2f, 1.1f).health(50f).armor(0f, 1.0f)
            .seats(new Vec3(0, 0.2, -1.3))
            .weapons(VehicleWeapon.HMG)
            .turretRing(new Vec3(0, 0.62, 0))
            .turret(new Vec3(0, 0.92, -0.05), 12f, 8f, 30f, 15f, 1.6)
            .camera(3.5f).emplacement()),
    /**
     * 81 mm mortar: the gunner looks at a spot, the tube lays itself between 45 and 85 degrees and lobs bombs onto
     * it from about 15 to 110 blocks away. One round every three seconds.
     */
    MORTAR(new Builder("mortar").size(1.0f, 1.2f, 1.0f).health(40f).armor(0f, 1.0f)
            .seats(new Vec3(-0.75, 0.12, -0.55))
            .weapons(VehicleWeapon.MORTAR, VehicleWeapon.MORTAR_SMOKE, VehicleWeapon.MORTAR_FLARE)
            .turretRing(new Vec3(0, 0.1, -0.25))
            .turret(new Vec3(0, 0.16, -0.25), 6f, 2.5f, 85f, -45f, 1.25)
            .camera(4.5f).emplacement());

    public final String id;
    public final boolean tracked;
    /** Flies instead of driving (see VehicleEntity#fly). */
    public final boolean aircraft;
    /** Turrets that cannot go all the way round (the chin gun): degrees either side of the nose, 0 = unlimited. */
    public final float traverseLimit;
    /** Hitbox: square side (main box and the extra front/rear boxes), height and overall length. */
    public final float width, height, length;
    public final float maxHealth;
    /** Armour class against bullets and shells (0 = soft skin) and multiplier for explosion damage. */
    public final float armorClass, explosionFactor;
    /** Blocks per tick, acceleration, braking deceleration per tick, turn rate in degrees per tick, step height. */
    public final double maxSpeed, accel, brake;
    public final float turnRate, stepHeight;
    /** Fuel tank in litres, litres per tick at full power, litres per tick while idling. */
    public final float fuelCapacity, fuelPerTick, idleFuel;
    /** Hip positions of the seats; seat 0 is the driver who also aims and fires. */
    public final List<Vec3> seats;
    /** The first n seats are inside the hull: hidden, and the vehicle takes every hit meant for them. */
    public final int enclosedSeats;
    /**
     * Seat of the gunner (-1: none). Whoever sits there aims the turret and fires its weapons; the driver then only
     * drives (an aircraft's pilot keeps the weapons that fire along the nose). An empty gunner's seat leaves
     * everything to the driver.
     */
    public final int gunnerSeat;
    public final List<VehicleWeapon> weapons;
    /** Centre of the turret ring (the turret turns around it). */
    public final Vec3 turretRing;
    /** Gun pivot (trunnion) in design space, traverse / elevation speed (deg/tick), max elevation / depression. */
    public final Vec3 gunPivot;
    public final float traverse, elevationSpeed, maxElevation, maxDepression;
    /** Muzzle distance in front of the gun pivot. */
    public final double muzzle;
    /** Weapons that do not fire from the main gun (coax, roof MG, missile launcher). */
    public final Map<VehicleWeapon, Mount> mounts;
    /** Searchlight lens (null = none) and whether it turns with the turret. */
    public final Vec3 lamp;
    public final boolean lampOnTurret;
    public final float cameraDistance;
    /** Axle distance from the centre, half track width, wheel radius (for wheel spin and tilt sampling). */
    public final double axle, halfTrack, wheelRadius;
    /** Set down on the ground and crewed, not driven: no engine, no fuel, the seat swings round with the gun. */
    public final boolean emplacement;
    /** Engine sound pitch (the tracked vehicles share one deep diesel loop). */
    public final float enginePitch;

    public record Mount(Vec3 pivot, double muzzle) {}

    VehicleType(Builder b) {
        id = b.id; tracked = b.tracked; aircraft = b.aircraft; traverseLimit = b.traverseLimit; width = b.width; height = b.height; length = b.length; maxHealth = b.health;
        armorClass = b.armorClass; explosionFactor = b.explosionFactor; maxSpeed = b.maxSpeed; accel = b.accel;
        brake = b.brake; turnRate = b.turnRate; stepHeight = b.step; fuelCapacity = b.fuelCap; fuelPerTick = b.fuelUse;
        idleFuel = b.idle; seats = b.seats; enclosedSeats = b.enclosed; weapons = b.weapons; gunnerSeat = b.gunner;
        gunPivot = b.gunPivot; turretRing = b.ring != null ? b.ring : b.gunPivot; traverse = b.traverse;
        elevationSpeed = b.elevSpeed; maxElevation = b.maxElev; maxDepression = b.maxDep; muzzle = b.muzzle;
        mounts = b.mounts; lamp = b.lamp; lampOnTurret = b.lampOnTurret;
        cameraDistance = b.camera; axle = b.axle; halfTrack = b.halfTrack; wheelRadius = b.wheelR; enginePitch = b.enginePitch;
        emplacement = b.emplacement;
    }

    public String itemId() {
        return id;
    }

    /** Where a weapon fires from: its own mount, or the main gun. */
    public Mount mountFor(VehicleWeapon w) {
        Mount m = mounts.get(w);
        return m != null ? m : new Mount(gunPivot, muzzle);
    }

    private static final class Builder {
        final String id;
        boolean tracked, lampOnTurret, aircraft, emplacement;
        float traverseLimit;
        float width, height, length, health, armorClass, explosionFactor, turnRate, step, fuelCap, fuelUse, idle;
        double maxSpeed, accel, brake, muzzle, axle, halfTrack, wheelR;
        List<Vec3> seats;
        int enclosed, gunner = -1;
        List<VehicleWeapon> weapons;
        Vec3 gunPivot, ring, lamp;
        float traverse, elevSpeed, maxElev, maxDep, camera, enginePitch = 1f;
        final Map<VehicleWeapon, Mount> mounts = new EnumMap<>(VehicleWeapon.class);

        Builder(String id) { this.id = id; }
        Builder size(float w, float h, float l) { width = w; height = h; length = l; return this; }
        Builder health(float h) { health = h; return this; }
        Builder armor(float cls, float explosion) { armorClass = cls; explosionFactor = explosion; return this; }
        Builder drive(double max, double acc, double brk, float turn, float stepH) {
            maxSpeed = max; accel = acc; brake = brk; turnRate = turn; step = stepH; return this;
        }
        Builder fuel(float cap, float use, float idleUse) { fuelCap = cap; fuelUse = use; idle = idleUse; return this; }
        Builder seats(Vec3... s) { seats = List.of(s); return this; }
        Builder enclosed(int n) { enclosed = n; return this; }
        Builder gunner(int seat) { gunner = seat; return this; }
        Builder weapons(VehicleWeapon... w) { weapons = List.of(w); return this; }
        Builder turretRing(Vec3 c) { ring = c; return this; }
        Builder turret(Vec3 pivot, float trav, float elev, float maxUp, float maxDown, double muzzleDist) {
            gunPivot = pivot; traverse = trav; elevSpeed = elev; maxElev = maxUp; maxDep = maxDown; muzzle = muzzleDist; return this;
        }
        Builder mount(VehicleWeapon w, Vec3 pivot, double muzzleDist) { mounts.put(w, new Mount(pivot, muzzleDist)); return this; }
        Builder lamp(Vec3 at, boolean onTurret) { lamp = at; lampOnTurret = onTurret; return this; }
        Builder camera(float d) { camera = d; return this; }
        Builder wheels(double ax, double track, double r) { axle = ax; halfTrack = track; wheelR = r; return this; }
        Builder tracked() { tracked = true; return this; }
        Builder aircraft() { aircraft = true; return this; }
        Builder traverseLimit(float deg) { traverseLimit = deg; return this; }
        Builder engine(float pitch) { enginePitch = pitch; return this; }
        /** No engine or wheels: the seats turn with the turret. */
        Builder emplacement() {
            emplacement = true;
            drive(0, 0, 0.1, 0f, 0.6f);
            wheels(0.4, 0.4, 0.3);
            return this;
        }
    }
}
