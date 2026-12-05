package de.modernarms.vehicle;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Static data of a vehicle class. Positions are in "design space" (blocks; x = right of the driver, y = up,
 * z = forward, origin on the ground in the middle of the vehicle) - the same space tools/gen_vehicles.py builds the
 * model in.
 */
public enum VehicleType {
    JEEP(new Builder("jeep").size(2.3f, 1.9f, 4.6f).health(80f).armor(0f, 1.0f)
            .drive(0.62, 0.016, 0.05, 4.2f, 1.1f).fuel(60f, 0.0042f, 0.0004f)
            .seats(new Vec3(-0.45, 0.92, -0.05), new Vec3(0.45, 0.92, -0.05), new Vec3(-0.72, 1.12, -1.45), new Vec3(0.72, 1.12, -1.45))
            .weapons(VehicleWeapon.HMG)
            .turret(new Vec3(0, 2.2, -0.94), 14f, 3.5f, 22f, 12f, 1.62)
            .camera(6.5f).wheels(1.45, 0.9, 0.45));

    public final String id;
    public final boolean tracked;
    /** Hitbox: square side (main box and the extra front/rear boxes), height and overall length. */
    public final float width, height, length;
    public final float maxHealth;
    /** Armour class against bullets (0 = soft skin) and multiplier for explosion damage. */
    public final float armorClass, explosionFactor;
    /** Blocks per tick, acceleration, braking deceleration per tick, turn rate in degrees per tick, step height. */
    public final double maxSpeed, accel, brake;
    public final float turnRate, stepHeight;
    /** Fuel tank in litres, litres per tick at full power, litres per tick while idling. */
    public final float fuelCapacity, fuelPerTick, idleFuel;
    /** Hip positions of the seats; seat 0 is the driver who also aims and fires. */
    public final List<Vec3> seats;
    public final List<VehicleWeapon> weapons;
    /** Gun pivot (trunnion) in design space, traverse / elevation speed (deg/tick), max elevation / depression. */
    public final Vec3 gunPivot;
    public final float traverse, elevationSpeed, maxElevation, maxDepression;
    /** Muzzle distance in front of the gun pivot. */
    public final double muzzle;
    public final float cameraDistance;
    /** Axle distance from the centre, half track width, wheel radius (for wheel spin and tilt sampling). */
    public final double axle, halfTrack, wheelRadius;

    VehicleType(Builder b) {
        id = b.id; tracked = b.tracked; width = b.width; height = b.height; length = b.length; maxHealth = b.health;
        armorClass = b.armorClass; explosionFactor = b.explosionFactor; maxSpeed = b.maxSpeed; accel = b.accel;
        brake = b.brake; turnRate = b.turnRate; stepHeight = b.step; fuelCapacity = b.fuelCap; fuelPerTick = b.fuelUse;
        idleFuel = b.idle; seats = b.seats; weapons = b.weapons; gunPivot = b.gunPivot; traverse = b.traverse;
        elevationSpeed = b.elevSpeed; maxElevation = b.maxElev; maxDepression = b.maxDep; muzzle = b.muzzle;
        cameraDistance = b.camera; axle = b.axle; halfTrack = b.halfTrack; wheelRadius = b.wheelR;
    }

    public String itemId() {
        return id;
    }

    private static final class Builder {
        final String id;
        boolean tracked;
        float width, height, length, health, armorClass, explosionFactor, turnRate, step, fuelCap, fuelUse, idle;
        double maxSpeed, accel, brake, muzzle, axle, halfTrack, wheelR;
        List<Vec3> seats;
        List<VehicleWeapon> weapons;
        Vec3 gunPivot;
        float traverse, elevSpeed, maxElev, maxDep, camera;

        Builder(String id) { this.id = id; }
        Builder size(float w, float h, float l) { width = w; height = h; length = l; return this; }
        Builder health(float h) { health = h; return this; }
        Builder armor(float cls, float explosion) { armorClass = cls; explosionFactor = explosion; return this; }
        Builder drive(double max, double acc, double brk, float turn, float stepH) {
            maxSpeed = max; accel = acc; brake = brk; turnRate = turn; step = stepH; return this;
        }
        Builder fuel(float cap, float use, float idleUse) { fuelCap = cap; fuelUse = use; idle = idleUse; return this; }
        Builder seats(Vec3... s) { seats = List.of(s); return this; }
        Builder weapons(VehicleWeapon... w) { weapons = List.of(w); return this; }
        Builder turret(Vec3 pivot, float trav, float elev, float maxUp, float maxDown, double muzzleDist) {
            gunPivot = pivot; traverse = trav; elevSpeed = elev; maxElev = maxUp; maxDep = maxDown; muzzle = muzzleDist; return this;
        }
        Builder camera(float d) { camera = d; return this; }
        Builder wheels(double ax, double track, double r) { axle = ax; halfTrack = track; wheelR = r; return this; }
        Builder tracked() { tracked = true; return this; }
    }
}
