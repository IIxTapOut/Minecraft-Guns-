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
    JEEP(jeep("jeep")),
    /** Main battle tank: thick armour, 120 mm gun with AP and HE rounds plus a coaxial MG. */
    TANK(tank("tank")),
    /** Infantry fighting vehicle: carries four soldiers under armour, 25 mm autocannon, optional missiles. */
    IFV(ifv("ifv")),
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
            .camera(11f).wheels(2.05, 1.0, 0.55).engine(0.8f).cabClearance().exhaust(new Vec3(1.06, 3.05, 1.9))),
    /**
     * Heavy 8x8 launcher truck with a four-cell missile container. Pick a target on the military map, stop: the
     * container stands up behind the cab, and each missile flies a fixed ballistic path of up to 2000 blocks to the
     * target, landing within a scatter circle. Conventional warheads; unarmoured and slow off the road.
     */
    MISSILE_TRUCK(new Builder("missile_truck").size(2.9f, 3.1f, 10.8f).health(220f).armor(0f, 0.9f)
            .drive(0.5, 0.009, 0.035, 1.9f, 1.1f).fuel(260f, 0.010f, 0.001f)
            .seats(new Vec3(-0.6, 1.55, 4.3), new Vec3(0.6, 1.55, 4.3)).enclosed(2).gunner(1)
            .weapons(VehicleWeapon.TACTICAL)
            .turretRing(new Vec3(0, 1.5, -4.6))
            .turret(new Vec3(0, 2.05, -4.9), 0f, 0.9f, 90f, 0f, 7.0).traverseLimit(0.01f)
            .camera(14f).wheels(3.6, 1.12, 0.62).engine(0.75f).exhaust(new Vec3(1.12, 3.06, 2.37))),
    /**
     * 6x6 supply truck: ammunition, fuel and grenades for everyone around it. Stopped, the driver opens the load
     * (ability key), and every two seconds the players, soldiers and vehicles close by are topped up from its stock;
     * gunpowder and ammunition crates refill it. A heavy MG on a ring mount over the co-driver's hatch.
     */
    SUPPLY_TRUCK(new Builder("supply_truck").lamp(new Vec3(-0.85, 2.98, 3.64), false).size(2.6f, 3.0f, 7.8f).health(170f).armor(0f, 0.9f)
            .drive(0.58, 0.012, 0.04, 2.5f, 1.1f).fuel(200f, 0.008f, 0.0008f)
            // driver; the gunner stands on the co-driver's seat with head and shoulders out of the hatch
            .seats(new Vec3(-0.55, 1.42, 2.95), new Vec3(0.5, 1.5, 2.7)).enclosed(1).gunner(1)
            .weapons(VehicleWeapon.HMG)
            .turretRing(new Vec3(0.5, 2.8, 2.7))
            .turret(new Vec3(0.5, 3.15, 2.7), 14f, 3.5f, 40f, 12f, 1.64)
            .camera(11f).wheels(2.05, 1.0, 0.55).engine(0.8f).ability(Ability.SUPPLY).exhaust(new Vec3(1.06, 3.05, 1.9))),
    /**
     * Two-seat attack helicopter: flies (space climbs, sprint key sinks, W/S tilt it forwards and back, A/D turn), a
     * 30 mm chain gun in a chin turret that follows the pilot's view, and unguided rockets that leave the wing pods
     * roughly along the nose. Lightly armoured against rifle fire; the rotor has to spin up before it lifts.
     */
    HELICOPTER(attackHelicopter("attack_helicopter")),
    /**
     * Light helicopter after the AH-6 Little Bird: quick and nimble, two pilots side by side in a doorless cabin and
     * four more on the benches outside. The pilot fires a pair of miniguns and 70 mm rockets along the nose (switch
     * with the weapon key). No armour to speak of.
     */
    LITTLE_BIRD(littleBird("little_bird")),
    /**
     * Medium transport helicopter after the UH-60 Black Hawk: two pilots, a door gunner and eight troops in the
     * cabin. The gunner works an M240 in each door, whichever side he looks to (nothing ahead or astern). With the
     * ability key the troops get out through the side doors - on the ground, or in the air under their parachutes.
     */
    TRANSPORT_HELICOPTER(new Builder("transport_helicopter").size(1.6f, 2.5f, 9.6f).health(220f).armor(0.3f, 0.9f)
            .drive(1.45, 0.026, 0.04, 2.7f, 0.6f).fuel(360f, 0.016f, 0.005f)
            .seats(new Vec3(0.34, 0.62, 2.3), new Vec3(0.25, 0.6, 1.45), new Vec3(-0.34, 0.62, 2.3),
                    new Vec3(0.36, 0.6, 0.8), new Vec3(-0.36, 0.6, 0.8), new Vec3(0.36, 0.6, 0.25), new Vec3(-0.36, 0.6, 0.25),
                    new Vec3(0.36, 0.6, -0.3), new Vec3(-0.36, 0.6, -0.3), new Vec3(0.36, 0.6, -0.85), new Vec3(-0.36, 0.6, -0.85))
            .enclosed(3).openSeat(1).gunner(1).crew(3)
            .weapons(VehicleWeapon.DOOR_GUN)
            .turret(new Vec3(0.8, 1.12, 1.45), 30f, 25f, 20f, 60f, 0.5).doorGuns()
            .scale(1.5).span(10.4).hitWidth(3.0)
            .camera(15f).wheels(1.3, 0.85, 0.2).aircraft().engine(0.9f).ability(Ability.DISMOUNT)),
    /**
     * Mine-resistant ambush-protected truck: a V-hull that shrugs off blasts from below, a remote weapon station on
     * the roof (heavy MG or grenade launcher) and room for four in the back.
     */
    MRAP(new Builder("mrap").size(2.5f, 2.7f, 5.6f).health(170f).armor(0.7f, 0.4f)
            .drive(0.56, 0.012, 0.045, 3.6f, 1.1f).fuel(120f, 0.0065f, 0.0006f)
            .seats(new Vec3(-0.5, 1.25, 0.95), new Vec3(0.5, 1.25, 0.95), new Vec3(-0.55, 1.25, -0.6), new Vec3(0.55, 1.25, -0.6),
                    new Vec3(-0.55, 1.25, -1.55), new Vec3(0.55, 1.25, -1.55)).enclosed(6).gunner(1)
            .weapons(VehicleWeapon.HMG, VehicleWeapon.GL40)
            .turretRing(new Vec3(0, 2.52, -0.2))
            .turret(new Vec3(0, 2.98, -0.2), 10f, 4f, 50f, 15f, 1.45)
            .mount(VehicleWeapon.GL40, new Vec3(0.32, 2.98, -0.2), 1.0)
            .lamp(new Vec3(0.75, 2.85, 1.45), false)
            .camera(8f).wheels(1.75, 1.0, 0.55).engine(0.9f).ability(Ability.DISMOUNT)
            .exhaust(new Vec3(1.1, 2.45, 1.5))),
    /**
     * Small armoured scout car: low, quiet and quick, a grenade launcher or heavy MG on a remote mount, and a sensor
     * mast that spots everything around once it is raised and the car stands still.
     */
    FENNEK(new Builder("fennek").size(2.2f, 1.8f, 5.0f).health(110f).armor(0.55f, 0.6f)
            .drive(0.68, 0.016, 0.05, 4.0f, 1.1f).fuel(90f, 0.0045f, 0.0004f)
            .seats(new Vec3(-0.42, 0.82, 0.55), new Vec3(0.42, 0.82, 0.55), new Vec3(0.0, 0.82, -0.45)).enclosed(3).gunner(1)
            .weapons(VehicleWeapon.GL40, VehicleWeapon.HMG)
            .turretRing(new Vec3(0, 1.6, 0.1))
            .turret(new Vec3(0, 1.95, 0.1), 9f, 4f, 45f, 12f, 1.2)
            .mount(VehicleWeapon.HMG, new Vec3(0.28, 1.95, 0.1), 1.4)
            .camera(7f).wheels(1.55, 0.9, 0.48).engine(1.05f).ability(Ability.RECON)
            .exhaust(new Vec3(0.9, 0.7, -2.5))),
    /**
     * 8x8 assault gun: a 105 mm gun in an unmanned turret on a fast wheeled hull. The same AP and HE rounds as the
     * tank, half the armour, much more speed on roads.
     */
    STRYKER_MGS(new Builder("stryker_mgs").lamp(new Vec3(-0.6, 2.84, 0.34), true).size(2.8f, 2.7f, 7.0f).health(220f).armor(0.85f, 0.5f)
            .drive(0.64, 0.012, 0.045, 3.0f, 1.1f).fuel(170f, 0.0095f, 0.0009f)
            .seats(new Vec3(-0.6, 1.4, 1.6), new Vec3(-0.45, 1.75, -0.2), new Vec3(-0.4, 1.4, -0.3)).enclosed(3).gunner(1)
            .weapons(VehicleWeapon.CANNON_AP, VehicleWeapon.CANNON_HE, VehicleWeapon.COAX)
            .turretRing(new Vec3(0, 2.08, -0.3))
            .turret(new Vec3(0, 2.42, 0.6), 3.5f, 2f, 18f, 8f, 3.4)
            .mount(VehicleWeapon.COAX, new Vec3(0.32, 2.36, 0.6), 0.55)
            .camera(10.5f).wheels(2.45, 1.08, 0.52).engine(0.9f).ability(Ability.THERMAL).recoil(0.4f)
            .exhaust(new Vec3(1.2, 1.9, 2.2))),
    /**
     * Self-propelled anti-aircraft gun: two 35 mm cannons with proximity-fuzed rounds that burst next to aircraft
     * and flying monsters, and a search radar that picks them out of the sky.
     */
    GEPARD(new Builder("gepard").size(3.2f, 2.9f, 6.8f).health(260f).armor(0.85f, 0.4f)
            .drive(0.45, 0.011, 0.04, 2.6f, 1.1f).fuel(180f, 0.011f, 0.0012f)
            .seats(new Vec3(-0.5, 1.1, 1.7), new Vec3(0.4, 1.95, -0.6), new Vec3(-0.4, 1.95, -0.6)).enclosed(3).gunner(1)
            .weapons(VehicleWeapon.FLAK)
            .turretRing(new Vec3(0, 1.42, -0.5))
            .turret(new Vec3(0, 2.35, -0.25), 6.5f, 4.5f, 85f, 6f, 3.2)
            .sightAt(new Vec3(0, 2.75, 0.2))
            .camera(10f).wheels(2.0, 1.31, 0.3).tracked().engine(0.85f).ability(Ability.RADAR)
            .exhaust(new Vec3(0.7, 1.15, -3.45))),
    /**
     * Wiesel 1: the airborne troops' tiny tracked weapons carrier - fast and nimble, thinly armoured, a 20 mm
     * autocannon on an open mount over the back. Driver in front, the commander works the gun.
     */
    WIESEL(new Builder("wiesel").size(1.9f, 1.85f, 3.6f).health(120f).armor(0.45f, 0.65f)
            .drive(0.62, 0.016, 0.05, 4.2f, 1.1f).fuel(80f, 0.0045f, 0.0004f)
            .seats(new Vec3(-0.38, 0.5, 0.7), new Vec3(0.0, 0.85, -0.55)).enclosed(2).gunner(1)
            .weapons(VehicleWeapon.AUTOCANNON)
            .turretRing(new Vec3(0, 1.15, -0.55))
            .turret(new Vec3(0, 1.62, -0.35), 6f, 3f, 45f, 8f, 2.3)
            .camera(6.5f).wheels(1.2, 0.76, 0.22).tracked().engine(1.15f).recoil(0.08f)
            .exhaust(new Vec3(0.75, 0.95, 0.9))),
    /**
     * Leopard 2A7: the German main battle tank. Heavier armour than the generic tank (wedge modules on the turret
     * front, heavy skirts), the long L/55 gun hits harder and further, and its power pack makes it quicker.
     */
    LEOPARD2(new Builder("leopard2").size(3.5f, 2.4f, 7.1f).health(460f).armor(1.3f, 0.2f)
            .drive(0.44, 0.011, 0.042, 2.5f, 1.1f).fuel(230f, 0.012f, 0.0012f)
            .seats(new Vec3(0.55, 1.5, -1.2), new Vec3(-0.45, 1.5, -1.2), new Vec3(-1.05, 1.46, -2.95), new Vec3(1.05, 1.46, -2.95))
            .enclosed(2).gunner(1)
            .weapons(VehicleWeapon.CANNON_AP, VehicleWeapon.CANNON_HE, VehicleWeapon.COAX)
            .turretRing(new Vec3(0, 1.38, -0.35))
            .turret(new Vec3(0, 1.74, 1.7), 3.2f, 1.5f, 18f, 9f, 3.9)
            .mount(VehicleWeapon.COAX, new Vec3(-0.31, 1.65, 1.7), 0.55)
            .mount(VehicleWeapon.HMG, new Vec3(-0.54, 2.52, -0.35), 1.1)
            .camera(10.5f).wheels(2.1, 1.37, 0.3).tracked().engine(0.85f)
            .ability(Ability.THERMAL).recoil(0.4f).exhaust(new Vec3(0.75, 1.1, -3.6))),
    /**
     * Schützenpanzer Puma: carries six soldiers under heavy armour; unmanned turret with a 30 mm cannon, the twin
     * missile launcher can be fitted on its side.
     */
    PUMA(new Builder("puma").lamp(new Vec3(0.72, 2.45, 0.56), true).size(3.4f, 2.5f, 6.4f).health(320f).armor(1.0f, 0.35f)
            .drive(0.52, 0.013, 0.045, 3.0f, 1.1f).fuel(170f, 0.009f, 0.001f)
            .seats(new Vec3(-0.9, 1.05, 1.35), new Vec3(0.45, 1.25, 0.1), new Vec3(-0.5, 0.65, -1.4), new Vec3(0.5, 0.65, -1.4),
                    new Vec3(-0.5, 0.65, -2.2), new Vec3(0.5, 0.65, -2.2), new Vec3(-0.5, 0.65, -0.6), new Vec3(0.5, 0.65, -0.6))
            .enclosed(8).gunner(1)
            .weapons(VehicleWeapon.MK30, VehicleWeapon.COAX)
            .turretRing(new Vec3(0, 1.82, 0.1))
            .turret(new Vec3(0, 2.0, 0.85), 4.0f, 2.5f, 40f, 8f, 2.75)
            .mount(VehicleWeapon.COAX, new Vec3(0.28, 1.98, 0.85), 0.5)
            .mount(VehicleWeapon.ATGM, new Vec3(-1.18, 2.06, -0.3), 0.8)
            .camera(9.5f).wheels(1.85, 1.24, 0.28).tracked().engine(1.05f)
            .ability(Ability.DISMOUNT).recoil(0.12f).exhaust(new Vec3(1.6, 1.6, 1.2))),
    /**
     * Self-propelled 155 mm howitzer: a tracked hull with a big turret at the back. Fires low-angle (up to about 320
     * blocks) or high-angle over cover, one heavy shell every few seconds, aimed from the map view.
     */
    PZH2000(new Builder("pzh2000").size(3.4f, 3.2f, 7.6f).health(300f).armor(0.85f, 0.4f)
            .drive(0.42, 0.010, 0.04, 2.4f, 1.1f).fuel(220f, 0.012f, 0.0012f)
            .seats(new Vec3(-0.6, 1.0, 2.4), new Vec3(0.85, 2.3, -1.3), new Vec3(-0.5, 1.75, -0.9), new Vec3(0.5, 1.75, -2.0),
                    new Vec3(-0.5, 1.75, -2.0)).enclosed(5).gunner(1)
            .weapons(VehicleWeapon.HOWITZER, VehicleWeapon.HOWITZER_HIGH)
            .turretRing(new Vec3(0, 1.48, -1.1))
            .turret(new Vec3(0, 2.3, 0.5), 3.0f, 2.0f, 75f, 2.5f, 5.3)
            .sightAt(new Vec3(-0.8, 3.2, 0.3))
            .camera(12f).wheels(2.2, 1.38, 0.3).tracked().engine(0.85f).recoil(0.6f)
            .exhaust(new Vec3(1.45, 1.55, 2.6))),
    /**
     * Tracked rocket launcher: two six-tube pods on a launcher box behind an armoured cab. Same rockets as the truck,
     * better protected and at home off the road.
     */
    M270(new Builder("m270").size(3.0f, 3.0f, 7.0f).health(240f).armor(0.55f, 0.6f)
            .drive(0.48, 0.011, 0.04, 2.6f, 1.1f).fuel(200f, 0.011f, 0.0011f)
            .seats(new Vec3(-0.6, 1.25, 2.4), new Vec3(0.0, 1.25, 2.4), new Vec3(0.6, 1.25, 2.4)).enclosed(3).gunner(1)
            .weapons(VehicleWeapon.ROCKETS)
            .turretRing(new Vec3(0, 1.5, -1.3))
            .turret(new Vec3(0, 2.05, -3.1), 2.0f, 1.2f, 50f, 0f, 3.8)
            .sightAt(new Vec3(0, 3.5, -5.8))
            .camera(11f).wheels(2.1, 1.3, 0.28).tracked().engine(0.9f).cabClearance().podGap(0.32)
            .exhaust(new Vec3(1.2, 2.2, 1.6))),
    /**
     * Amphibious assault vehicle: a tall boat-shaped tracked hull that swims, a turret with a grenade launcher and a
     * heavy MG, and room for six in the back.
     */
    AAV(new Builder("aav").size(3.2f, 3.0f, 7.6f).health(230f).armor(0.6f, 0.55f)
            .drive(0.46, 0.011, 0.04, 2.8f, 1.1f).fuel(200f, 0.01f, 0.001f)
            .seats(new Vec3(-0.9, 1.83, 2.0), new Vec3(0.5, 2.4, 1.5), new Vec3(-0.55, 1.1, -0.6), new Vec3(0.55, 1.1, -0.6),
                    new Vec3(-0.55, 1.1, -1.6), new Vec3(0.55, 1.1, -1.6), new Vec3(-0.55, 1.1, -2.6), new Vec3(0.55, 1.1, -2.6))
            .enclosed(8).gunner(1)
            .weapons(VehicleWeapon.GL40, VehicleWeapon.HMG)
            .turretRing(new Vec3(0.75, 2.55, 1.7))
            .turret(new Vec3(0.55, 2.95, 1.9), 8f, 4f, 45f, 10f, 1.25)
            .sightAt(new Vec3(0.55, 3.25, 1.8))
            .mount(VehicleWeapon.HMG, new Vec3(0.97, 2.95, 1.9), 1.55)
            .lamp(new Vec3(-1.1, 2.6, 2.6), false)
            .camera(11f).wheels(2.3, 1.3, 0.3).tracked().engine(0.95f).ability(Ability.DISMOUNT).amphibious(1.25)
            .exhaust(new Vec3(1.4, 2.6, 1.0))),
    /**
     * Fast patrol boat: planes over the water at about 40 km/h, a twin mount on the bow with a heavy MG and a
     * grenade launcher, two riders in the back. Only floats: on land it barely moves.
     */
    PATROL_BOAT(new Builder("patrol_boat").size(2.4f, 2.2f, 6.4f).health(110f).armor(0f, 1.0f)
            .drive(0.55, 0.012, 0.03, 3.4f, 0.6f).fuel(120f, 0.008f, 0.0006f)
            .seats(new Vec3(0.0, 1.15, 0.05), new Vec3(0.0, 1.0, 1.45), new Vec3(-0.5, 0.95, -1.5), new Vec3(0.5, 0.95, -1.5))
            .gunner(1)
            .weapons(VehicleWeapon.HMG, VehicleWeapon.GL40)
            .turretRing(new Vec3(0, 1.25, 2.1))
            .turret(new Vec3(-0.16, 1.72, 2.1), 12f, 5f, 35f, 15f, 1.55)
            .mount(VehicleWeapon.GL40, new Vec3(0.18, 1.72, 2.1), 0.95)
            .lamp(new Vec3(0, 2.34, 0.88), false)
            .camera(8f).wheels(2.0, 1.0, 0.3).engine(1.25f).boat(0.45)
            .exhaust(new Vec3(0.0, 0.85, -3.25))),
    /**
     * Landing craft: a flat-bottomed steel box that carries six soldiers to the beach. Run it aground bow first and
     * drop the ramp (ability key) - the troops pour out over the front. A heavy MG covers them from the stern.
     */
    LANDING_CRAFT(new Builder("landing_craft").size(3.0f, 2.4f, 7.2f).health(160f).armor(0.5f, 0.8f)
            .drive(0.38, 0.009, 0.03, 2.4f, 0.6f).fuel(150f, 0.009f, 0.0008f)
            .seats(new Vec3(0.68, 1.55, -2.75), new Vec3(-0.68, 1.55, -2.85),
                    new Vec3(-0.6, 0.95, 1.7), new Vec3(0.6, 0.95, 1.7), new Vec3(-0.6, 0.95, 0.55), new Vec3(0.6, 0.95, 0.55),
                    new Vec3(-0.6, 0.95, -0.6), new Vec3(0.6, 0.95, -0.6))
            .gunner(1)
            .weapons(VehicleWeapon.HMG)
            .turretRing(new Vec3(-0.68, 1.95, -2.35))
            .turret(new Vec3(-0.68, 2.35, -2.35), 12f, 5f, 40f, 12f, 1.6)
            .lamp(new Vec3(0.68, 2.55, -2.2), false)
            .camera(10f).wheels(2.4, 1.2, 0.3).engine(0.9f).ability(Ability.DISMOUNT).boat(0.5).bowRamp()
            .exhaust(new Vec3(1.2, 2.0, -3.3))),
    /**
     * V-22 Osprey tilt-rotor: takes off and lands like a helicopter, then swings its nacelles forward and flies on as
     * an aeroplane, much faster. Two pilots up front, a gunner on the ramp gun in the tail and eight troops in the
     * cabin, who get out down the rear ramp.
     */
    OSPREY(new Builder("v22").size(1.3f, 1.25f, 5.0f).health(260f).armor(0.4f, 0.85f)
            .drive(1.4, 0.03, 0.04, 2.4f, 0.6f).fuel(420f, 0.03f, 0.005f)
            .seats(new Vec3(0.24, 0.58, 1.92), new Vec3(0, 0.5, -1.55), new Vec3(-0.24, 0.58, 1.92),
                    new Vec3(0.34, 0.52, 1.0), new Vec3(-0.34, 0.52, 1.0), new Vec3(0.34, 0.52, 0.45), new Vec3(-0.34, 0.52, 0.45),
                    new Vec3(0.34, 0.52, -0.1), new Vec3(-0.34, 0.52, -0.1), new Vec3(0.34, 0.52, -0.65), new Vec3(-0.34, 0.52, -0.65))
            .enclosed(11).gunner(1).crew(3)
            .weapons(VehicleWeapon.HMG)
            .turretRing(new Vec3(0, 0.62, -1.75))
            .turret(new Vec3(0, 0.78, -1.75), 25f, 20f, 15f, 45f, 0.35).traverseLimit(70f).rearGun()
            .scale(2.8).span(8.6).hitWidth(4.0)
            .camera(20f).wheels(1.6, 0.7, 0.2).tiltrotor().rearRamp().engine(0.85f).ability(Ability.TILT)),
    /**
     * Small FPV quadcopter for reconnaissance, flown with a handheld controller: the pilot stands still and sees
     * through the drone's camera. Unarmed: it marks targets (also as the map target for the artillery) and scans
     * an area for hostiles. Quick and nimble, but a battery lasts only a few minutes and one hit brings it down.
     */
    FPV_DRONE(new Builder("fpv_drone").size(0.8f, 0.3f, 0.8f).health(6f).armor(0f, 1.0f)
            .drive(1.6, 0.06, 0.06, 9f, 0.6f).fuel(100f, 0.02f, 0.008f)
            .seats()
            .weapons(VehicleWeapon.MARKER, VehicleWeapon.SCAN)
            .turretRing(new Vec3(0, 0.14, 0.3))
            .turret(new Vec3(0, 0.12, 0.32), 30f, 30f, 30f, 90f, 0.1)
            .span(0.9).camera(2.5f).wheels(0.3, 0.3, 0.05).aircraft().remote().handheld().engine(2.2f)),
    /**
     * MALE reconnaissance drone, flown from a drone terminal: the operator stays at the screen, the drone circles
     * high over the area. A gimballed camera with a thermal mode under the nose and two laser-guided Hellfire
     * missiles under the wings. Slow and fragile, but hard to hear and to see from the ground.
     */
    PREDATOR(new Builder("predator").size(2.0f, 1.3f, 5.2f).health(60f).armor(0f, 1.0f)
            .drive(0.8, 0.006, 0.02, 2.0f, 0.6f).fuel(80f, 0.0022f, 0.0003f)
            .seats()
            .weapons(VehicleWeapon.HELLFIRE)
            .turretRing(new Vec3(0, 0.62, 1.55))
            .turret(new Vec3(0, 0.42, 1.55), 20f, 15f, 15f, 90f, 0.3)
            .scale(1.3).span(9.9)
            .camera(8f).wheels(1.4, 0.7, 0.14).fixedWing().remote().engine(1.6f).ability(Ability.ORBIT)
            .exhaust(new Vec3(0, 0.75, -2.6))),
    /**
     * A-10 ground-attack jet: slow for a jet but tough (an armoured tub around the pilot), the huge GAU-8 rotary
     * cannon along the nose, rocket pods and bombs under the wings. No afterburner.
     */
    A10(new Builder("a10").size(3.0f, 2.4f, 8.8f).health(360f).armor(0.8f, 0.7f)
            .drive(1.3, 0.010, 0.035, 2.6f, 0.6f).fuel(300f, 0.03f, 0.004f)
            .seats(new Vec3(0, 0.92, 2.3)).enclosed(1)
            .weapons(VehicleWeapon.GAU8, VehicleWeapon.HYDRA, VehicleWeapon.BOMB)
            .turretRing(new Vec3(0, 0.55, 4.3))
            .turret(new Vec3(0, 0.55, 4.3), 30f, 30f, 15f, 30f, 0.3)
            .mount(VehicleWeapon.GAU8, new Vec3(0, 0.55, 4.3), 0.3)
            .mount(VehicleWeapon.HYDRA, new Vec3(2.6, 0.55, 1.0), 0.8)
            .mount(VehicleWeapon.BOMB, new Vec3(1.5, 0.3, 0.4), 0)
            .scale(1.6).span(9.6).crew(new Vec3(0, 1.55, 2.3), 0)
            .camera(16f).wheels(2.2, 1.3, 0.3).jet().engine(1.0f).exhaust(new Vec3(1.0, 1.95, -2.4))),
    /**
     * F-35 stealth multirole fighter: fast, an internal 25 mm cannon, heat-seeking missiles and bombs. The afterburner
     * (ability key) gives a quarter more speed and drinks fuel.
     */
    F35(new Builder("f35").size(2.6f, 1.9f, 8.0f).health(240f).armor(0.4f, 0.9f)
            .drive(1.9, 0.016, 0.04, 3.4f, 0.6f).fuel(260f, 0.04f, 0.004f)
            .seats(new Vec3(0, 0.82, 1.9)).enclosed(1)
            .weapons(VehicleWeapon.JET_GUN, VehicleWeapon.AAM, VehicleWeapon.BOMB)
            .turretRing(new Vec3(0, 1.0, 2.6))
            .turret(new Vec3(0, 1.0, 2.6), 30f, 30f, 15f, 30f, 0.3)
            .mount(VehicleWeapon.JET_GUN, new Vec3(-0.55, 1.05, 2.4), 0.3)
            .mount(VehicleWeapon.AAM, new Vec3(2.05, 0.8, -0.4), 0.3)
            .mount(VehicleWeapon.BOMB, new Vec3(1.35, 0.6, -0.85), 0)
            .scale(1.55).span(5.7).crew(new Vec3(0, 1.45, 1.9), 0)
            .camera(14f).wheels(1.8, 1.0, 0.25).jet().engine(1.0f).ability(Ability.AFTERBURNER)
            .exhaust(new Vec3(0, 1.0, -3.9))),
    /**
     * Eurofighter Typhoon: a canard delta built to turn - quicker and nimbler than the F-35, with a 27 mm cannon in
     * the wing root, missiles under the wings and bombs on the inner pylons. Afterburner on the ability key.
     */
    EUROFIGHTER(new Builder("eurofighter").size(2.6f, 2.0f, 8.2f).health(225f).armor(0.35f, 0.9f)
            .drive(2.0, 0.018, 0.04, 3.8f, 0.6f).fuel(280f, 0.042f, 0.004f)
            .seats(new Vec3(0, 0.78, 2.15)).enclosed(1)
            .weapons(VehicleWeapon.JET_GUN, VehicleWeapon.AAM, VehicleWeapon.BOMB)
            .turretRing(new Vec3(0, 1.1, 2.6))
            .turret(new Vec3(0, 1.1, 2.6), 30f, 30f, 15f, 30f, 0.3)
            .mount(VehicleWeapon.JET_GUN, new Vec3(0.55, 1.16, 1.5), 0.3)
            .mount(VehicleWeapon.AAM, new Vec3(2.15, 0.8, -0.4), 0.3)
            .mount(VehicleWeapon.BOMB, new Vec3(1.3, 0.6, -1.0), 0)
            .scale(1.5).span(5.9).crew(new Vec3(0, 1.54, 2.15), 0)
            .camera(14f).wheels(1.6, 0.95, 0.22).jet().engine(1.05f).ability(Ability.AFTERBURNER)
            .exhaust(new Vec3(0.25, 1.12, -3.95))),
    /**
     * B-21 Raider: a flying-wing heavy bomber, slow and steady, with a crew of two. The pilot flies; the second seat
     * works the bomb bay and drops sticks of bombs (alone, the pilot does both).
     */
    B21(new Builder("b21").size(4.0f, 1.6f, 5.0f).health(480f).armor(0.6f, 0.8f)
            .drive(1.4, 0.008, 0.03, 1.7f, 0.6f).fuel(520f, 0.05f, 0.005f)
            .seats(new Vec3(-0.8, 0.48, 1.25), new Vec3(0.8, 0.48, 1.25)).enclosed(2).gunner(1)
            .weapons(VehicleWeapon.BOMB_BAY)
            .turretRing(new Vec3(0, 1.2, 1.6))
            .turret(new Vec3(0, 1.2, 1.6), 30f, 30f, 15f, 60f, 0.3)
            .mount(VehicleWeapon.BOMB_BAY, new Vec3(0.3, 0.6, -0.2), 0)
            .scale(3.6).span(9.2).hitWidth(10).crew(new Vec3(0, 1.44, 1.25), 0, 1)
            .camera(20f).wheels(1.2, 1.0, 0.22).jet().engine(0.85f)
            .exhaust(new Vec3(1.1, 1.22, -1.15))),
    /**
     * AC-130 gunship: a four-engined turboprop with its guns pointing out of the left side - a 25 mm Gatling, a 40 mm
     * cannon and a 105 mm howitzer. The pilot can switch on the orbit autopilot (left-hand circle, height held); the
     * gunner (or the pilot himself, flying alone) then fires at whatever he looks at on the left.
     */
    AC130(new Builder("ac130").size(4.0f, 2.6f, 9.0f).health(570f).armor(0.4f, 0.8f)
            .drive(1.15, 0.008, 0.03, 1.5f, 0.6f).fuel(600f, 0.05f, 0.005f)
            .seats(new Vec3(-0.28, 0.68, 3.1), new Vec3(-0.2, 0.68, -0.6)).enclosed(2).gunner(1)
            .weapons(VehicleWeapon.GUNSHIP_25, VehicleWeapon.BOFORS_40, VehicleWeapon.HOWITZER_105)
            .turretRing(new Vec3(-0.3, 0.6, 3.25))
            .turret(new Vec3(-0.3, 0.46, 3.25), 30f, 20f, 10f, 85f, 0.15).traverseLimit(80f).sideGuns()
            .sightAt(new Vec3(-0.3, 0.4, 3.25))
            .mount(VehicleWeapon.GUNSHIP_25, new Vec3(-1.1, 1.05, 1.4), 0)
            .mount(VehicleWeapon.BOFORS_40, new Vec3(-1.4, 1.08, 0.1), 0)
            .mount(VehicleWeapon.HOWITZER_105, new Vec3(-1.62, 1.12, -1.15), 0)
            .scale(3.0).span(11.9).hitWidth(6).crew(new Vec3(0, 1.7, 3.1), 0).crew(new Vec3(-0.2, 0.75, -0.6), 1)
            .camera(22f).wheels(1.8, 0.7, 0.25).jet().props().engine(0.55f).ability(Ability.ORBIT)
            .exhaust(new Vec3(1.55, 1.8, -1.1))),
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
            .camera(4.5f).emplacement()),
    /**
     * Base defence: a remote weapon station with a .50 cal on a steel pedestal. Its fire control works the gun on its
     * own while the base is under attack (mercenaries and their light vehicles); a player can take it over.
     */
    DEFENSE_MG(new Builder("defense_mg").size(1.4f, 2.8f, 1.4f).health(150f).armor(0.3f, 0.6f)
            .seats(new Vec3(0, 0.9, -1.05))
            .weapons(VehicleWeapon.HMG)
            // on a tall pedestal, the gun clear of the sandbags: it points down over the wall at what stands below it
            .turretRing(new Vec3(0, 1.95, 0))
            .turret(new Vec3(0, 2.42, 0.0), 9f, 6f, 60f, 45f, 1.6)
            .camera(4f).defense()),
    /** Base defence: close-in gun with its own radar that shoots incoming mortar bombs and rockets out of the air. */
    DEFENSE_CRAM(new Builder("defense_cram").size(2.0f, 3.0f, 2.0f).health(200f).armor(0.3f, 0.6f)
            .seats(new Vec3(0, 0.3, -1.45))
            .weapons(VehicleWeapon.CRAM)
            .turretRing(new Vec3(0, 1.2, 0))
            .turret(new Vec3(0, 1.75, 0.1), 30f, 20f, 85f, 10f, 1.75)
            .camera(5f).defense()),
    /** Base defence: two pods of anti-aircraft missiles on a turntable, only for helicopters. */
    DEFENSE_SAM(new Builder("defense_sam").size(2.4f, 2.4f, 2.0f).health(170f).armor(0.3f, 0.6f)
            .seats(new Vec3(0, 0.3, -1.5))
            .weapons(VehicleWeapon.SAM)
            .turretRing(new Vec3(0, 1.1, 0))
            .turret(new Vec3(0, 1.55, 0.0), 12f, 8f, 75f, 5f, 0.95)
            .camera(5f).defense()),
    /** Base defence: anti-tank missile launcher behind a steel shield, against the mercenaries' vehicles. */
    DEFENSE_AT(new Builder("defense_at").size(1.4f, 2.4f, 1.4f).health(140f).armor(0.3f, 0.6f)
            .seats(new Vec3(0, 0.6, -1.1))
            .weapons(VehicleWeapon.ATGM)
            .turretRing(new Vec3(0, 1.55, 0))
            .turret(new Vec3(0, 1.85, 0.0), 8f, 5f, 30f, 40f, 0.85)
            .camera(4f).defense()),
    // ---- the great powers' vehicles (nation/Nation.java): their own designs on the mod's chassis, not to be built
    // ---- by players (bought from an ally at best); the Western Alliance drives the mod's own designs in desert paint
    /** Eastern Bloc main battle tank (T-90 style): domed turret with brow armour, dazzlers, fuel drums on the back. */
    EAST_TANK(tank("east_tank").health(420f).nation("east", "tank")),
    /** People's Republic main battle tank (Type 99 style): tall arrowhead turret, laser dazzler on the roof. */
    PEOPLES_TANK(tank("peoples_tank").health(410f).nation("peoples", "tank")),
    /** Eastern Bloc light tank on the IFV (BMP-3 style): 100 mm gun and 30 mm cannon side by side. */
    EAST_IFV(ifv("east_ifv").nation("east", "ifv")),
    /** People's Republic light tank on the IFV (ZTD style): faceted turret, long cannon with a big muzzle brake. */
    PEOPLES_IFV(ifv("peoples_ifv").nation("peoples", "ifv")),
    /** Eastern Bloc armoured 4x4 (Tigr style): closed armoured cab, the MG in the roof hatch. */
    EAST_JEEP(jeep("east_jeep", 0.18).health(115f).armor(0.5f, 0.75f).enclosed(4).openSeat(1).nation("east", "jeep")),
    /** People's Republic 4x4 (Mengshi style): closed cab, open bed, the MG on the cab roof. */
    PEOPLES_JEEP(jeep("peoples_jeep", 0.18).health(100f).armor(0.3f, 0.85f).enclosed(4).openSeat(1).nation("peoples", "jeep")),
    /** Eastern Bloc light helicopter: closed cabin, conventional tail. */
    EAST_LIGHT_HELI(littleBird("east_light_heli").health(100f).nation("east", "little_bird")),
    /** People's Republic light helicopter: glazed bubble cabin, tall fin. */
    PEOPLES_LIGHT_HELI(littleBird("peoples_light_heli").health(95f).nation("peoples", "little_bird")),
    /** Eastern Bloc gunship (Hind style): two bubble canopies, a deep cabin, five-blade rotor, heavier armour. */
    EAST_HELI(attackHelicopter("east_heli").health(190f).armor(0.7f, 0.85f).nation("east", "attack_helicopter")),
    /** People's Republic gunship (Z-10 style): slim, faceted canopies, a sensor ball under the nose. */
    PEOPLES_HELI(attackHelicopter("peoples_heli").nation("peoples", "attack_helicopter")),
    /** Western Alliance light helicopter: the mod's own, in desert paint. */
    WEST_LIGHT_HELI(littleBird("west_light_heli").nation("west", "little_bird")),
    /** Western Alliance attack helicopter: the mod's own, in desert paint. */
    WEST_HELI(attackHelicopter("west_heli").nation("west", "attack_helicopter"));

    public final String id;
    public final boolean tracked;
    /** Flies instead of driving (see VehicleEntity#fly). */
    public final boolean aircraft;
    /** An aeroplane: needs airspeed to stay up, takes off and lands on a runway (see {@link FixedWing}). */
    public final boolean fixedWing;
    /** Unmanned: flown from a drone terminal, nobody rides it. */
    public final boolean remote;
    /** Tilt-rotor: hovers like a helicopter, the nacelles swing forward to fly as an aeroplane (see VehicleEntity#nacelle). */
    public final boolean tiltrotor;
    /** A ramp in the tail that lowers when the troops get out (drawn as the part "ramp"). */
    public final boolean rearRamp;
    /** The turret's gun points out of the back (ramp gun): its limits are counted from the tail. */
    public final boolean rearGun;
    /** Unmanned and flown with a handheld controller instead of a terminal (short range, the pilot stands still). */
    public final boolean handheld;

    /** A piloted aeroplane (flown from its own cockpit, with an ejection seat). */
    public boolean jet() {
        return fixedWing && !remote;
    }
    /** Turrets that cannot go all the way round (the chin gun): degrees either side of the nose, 0 = unlimited. */
    public final float traverseLimit;
    /** Gunship: the guns point out of the left side (the turret's limits are counted from there). */
    public final boolean sideGuns;
    /** Turboprops instead of jet engines: propellers turn, no afterburner glow. */
    public final boolean props;
    /**
     * A gun in either side door (the turret is given for the right one, the left one mirrors it): the gunner works
     * the one on the side he looks to; neither reaches across the nose or the tail.
     */
    public final boolean doorGuns;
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
    /** Seats of the crew (pilots, gunner): the rest are troops. */
    public final int crewSeats;
    /** A seat inside the enclosed range that is open (drawn, not protected), or -1. */
    public final int openSeat;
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
    /** Fixed base defence: built into the base, cannot be carried off or towed, has its own fire control. */
    public final boolean defense;
    /** Engine sound pitch (the tracked vehicles share one deep diesel loop). */
    public final float enginePitch;

    /** What the ability key does (artillery opens its map view on the client instead). */
    public final Ability ability;
    /** How far the main gun's barrel runs back when it fires (blocks; 0 = it does not move). */
    public final float recoilLength;
    /** Where the exhaust smoke comes out (design space; null = low at the back). */
    public final Vec3 exhaust;
    /** The rocket pod has to clear the cab when it fires forwards. */
    public final boolean cabClearance;
    /** Rocket launcher with two pods side by side: gap between their inner columns (blocks; 0 = one pod). */
    public final double podGap;
    /** Swims: floats with the water this far up its hull (blocks), 0 for vehicles that sink. */
    public final double draft;
    /** A boat: fast on the water, stranded on land (needs draft). */
    public final boolean boat;
    /** Land vehicles in a field paint can be repainted (Camo); aircraft, boats and crew-served weapons cannot. */
    public final boolean paintable;
    /** Troops dismount over a ramp at the bow instead of at the back. */
    public final boolean bowRamp;

    /**
     * What the first-person camera of whoever works the turret looks through: the gunner's sight on the gun
     * (follows turret and gun, hull hidden), a remote camera (the same with a TV picture: weapon stations,
     * helicopter chin turret, gunship sensor), or a camera over the launcher, looking along it (hull shown).
     */
    public enum Sight { NONE, GUNNER, CAMERA, LAUNCHER }

    public final Sight sight;
    /**
     * Built for one of the great powers (its id, see nation/Nation.java), null for the mod's own vehicles; such a
     * vehicle is one of the mod's designs ({@link #base}) in that nation's shape and paint, with no upgrade kits.
     */
    public final String nation;
    private final String baseId;

    /** The design a nation's vehicle is built on (itself for the mod's own vehicles). */
    public VehicleType base() {
        if (baseId == null) return this;
        for (VehicleType t : values()) if (t.id.equals(baseId)) return t;
        return this;
    }

    /** Where that camera sits, in design space for the turret facing forward. */
    public final Vec3 sightPoint;

    public enum Ability {
        NONE, TOW, THERMAL, DISMOUNT, MARK, RECON, RADAR, ORBIT, AFTERBURNER,
        /** Tilt-rotor: swing the nacelles between helicopter and aeroplane mode (on the ground: troops out the back). */
        TILT,
        /** Supply truck: open or close the load. */
        SUPPLY;

        /** Abilities that are switched on and off and keep running. */
        public boolean sensor() {
            return this == RECON || this == RADAR;
        }
    }

    public record Mount(Vec3 pivot, double muzzle) {}

    /**
     * How much larger than its drawn design the vehicle is built (aircraft are drawn small and scaled up to stand
     * beside the ground vehicles at the right size). Every point of the definition is already scaled; {@link #at}
     * scales a hand-placed design point the same way.
     */
    public final double scale;
    /** Widest extent in any direction (wingspan, rotor disc), for drawing it when only a wingtip is on screen. */
    public final double span;

    /** A point placed in the drawn design, where it ends up on the full-size vehicle. */
    public Vec3 at(double x, double y, double z) {
        return new Vec3(x * scale, y * scale, z * scale);
    }

    VehicleType(Builder b) {
        b.applyScale();
        scale = b.scale; span = Math.max(b.span, Math.max(b.width, b.length));
        id = b.id; tracked = b.tracked; aircraft = b.aircraft; fixedWing = b.fixedWing; remote = b.remote; handheld = b.handheld; tiltrotor = b.tiltrotor; rearRamp = b.rearRamp; rearGun = b.rearGun; traverseLimit = b.traverseLimit; sideGuns = b.sideGuns; props = b.props; doorGuns = b.doorGuns; sight = b.sight != null ? b.sight : deriveSight(b); sightPoint = sight == Sight.NONE ? null : b.sightPoint != null ? b.sightPoint : defaultSightPoint(b, sight); width = b.width; height = b.height; length = b.length; maxHealth = b.health;
        armorClass = b.armorClass; explosionFactor = b.explosionFactor; maxSpeed = b.maxSpeed; accel = b.accel;
        brake = b.brake; turnRate = b.turnRate; stepHeight = b.step; fuelCapacity = b.fuelCap; fuelPerTick = b.fuelUse;
        idleFuel = b.idle; seats = b.seats; enclosedSeats = b.enclosed; weapons = b.weapons; gunnerSeat = b.gunner;
        crewSeats = b.crew >= 0 ? b.crew : b.gunner >= 0 ? b.gunner + 1 : 1;
        openSeat = b.openSeat;
        gunPivot = b.gunPivot; turretRing = b.ring != null ? b.ring : b.gunPivot; traverse = b.traverse;
        elevationSpeed = b.elevSpeed; maxElevation = b.maxElev; maxDepression = b.maxDep; muzzle = b.muzzle;
        mounts = b.mounts; lamp = b.lamp; lampOnTurret = b.lampOnTurret;
        cameraDistance = b.camera; axle = b.axle; halfTrack = b.halfTrack; wheelRadius = b.wheelR; enginePitch = b.enginePitch;
        emplacement = b.emplacement;
        defense = b.defense;
        ability = b.ability; recoilLength = b.recoil; exhaust = b.exhaust; cabClearance = b.cab; podGap = b.podGap; draft = b.draft;
        nation = b.nation; baseId = b.baseId;
        boat = b.boat; paintable = b.nation == null && !b.aircraft && !b.boat && !b.handheld && !b.remote && !b.emplacement; bowRamp = b.bowRamp;
    }

    /**
     * The first-person view of whoever works the turret, worked out from the vehicle itself so that a new vehicle
     * gets the right one without being told:
     * <ul>
     * <li>no view of its own for emplacements, drones (their terminal), turretless vehicles, aircraft without a
     * separate gunner (the pilot keeps the cockpit) and vehicles whose weapons all fire along the nose, drop or are
     * sent off to map coordinates;</li>
     * <li>{@link Sight#NONE} too for a gunner out in the open (pintle MG on a jeep or boat, the MG on an aircraft's
     * rear ramp: he looks over the gun);</li>
     * <li>{@link Sight#LAUNCHER} when the turret carries artillery rockets;</li>
     * <li>{@link Sight#CAMERA} for an aircraft's gunner (sensor turret) and for a gunner sitting in the hull well
     * below the turret ring (remote weapon station on the roof);</li>
     * <li>{@link Sight#GUNNER} otherwise: the gunner sits in or at the turret and looks through its sight.</li>
     * </ul>
     */
    static Sight deriveSight(Builder b) {
        if (b.emplacement || b.remote || b.gunPivot == null || b.weapons == null) return Sight.NONE;
        List<VehicleWeapon> aimed = b.weapons.stream().filter(w -> !w.fixedForward() && !w.dropped() && !w.ballistic()).toList();
        if (aimed.isEmpty() || b.seats == null || b.seats.isEmpty()) return Sight.NONE;
        if (b.aircraft) return b.gunner >= 0 && !b.rearGun && !b.doorGuns ? Sight.CAMERA : Sight.NONE; // open guns: aimed over the sights
        int seat = Math.max(b.gunner, 0);
        if (seat == b.openSeat) return Sight.NONE;
        if (seat >= b.enclosed || seat >= b.seats.size()) return Sight.NONE;
        if (aimed.stream().anyMatch(VehicleWeapon::rocketArtillery)) return Sight.LAUNCHER;
        Vec3 ring = b.ring != null ? b.ring : b.gunPivot;
        return b.seats.get(seat).y < ring.y - REMOTE_STATION_DROP ? Sight.CAMERA : Sight.GUNNER;
    }

    /** A gunner sitting this far below the turret ring is in the hull, working a roof station by camera. */
    static final double REMOTE_STATION_DROP = 0.5;

    /**
     * Where the derived sight's camera sits when no point was placed by hand: the gunner's sight beside and above
     * the gun, a weapon station's camera on top of it, an aircraft's sensor under it, the launcher camera above
     * and behind the launcher, looking along it.
     */
    static Vec3 defaultSightPoint(Builder b, Sight s) {
        Vec3 g = b.gunPivot;
        return switch (s) {
            case GUNNER -> g.add(0.3, 0.3, -0.2);
            case CAMERA -> b.aircraft ? g.add(0, -0.08, 0.15) : g.add(0, 0.27, 0.15);
            case LAUNCHER -> g.add(0, b.height * 0.4, -b.muzzle * 0.7);
            case NONE -> null;
        };
    }

    public String itemId() {
        return id;
    }

    /** Where a weapon fires from: its own mount, or the main gun. */
    public Mount mountFor(VehicleWeapon w) {
        Mount m = mounts.get(w);
        return m != null ? m : new Mount(gunPivot, muzzle);
    }

    /** The weapon has its own station on the airframe (given with {@code mount}). */
    public boolean mounted(VehicleWeapon w) {
        return mounts.containsKey(w);
    }

    // ---- designs shared by more than one vehicle (the nations' vehicles are built on them, see nation/Nation.java)

    private static Builder jeep(String id) {
        return jeep(id, 0);
    }

    /** The jeep's design; {@code raise} lifts the MG ring and its gunner (the nations' closed 4x4s carry it on the cab roof). */
    private static Builder jeep(String id, double raise) {
        return new Builder(id).size(2.3f, 1.9f, 4.6f).health(80f).armor(0f, 1.0f)
                .drive(0.62, 0.016, 0.05, 4.2f, 1.1f).fuel(60f, 0.0042f, 0.0004f)
                // driver, the gunner standing at the MG in the back, front passenger, second rear seat
                .seats(new Vec3(-0.45, 0.92, -0.05), new Vec3(-0.72, 1.12 + raise, -1.45), new Vec3(0.45, 0.92, -0.05), new Vec3(0.72, 1.12, -1.45))
                .gunner(1)
                .weapons(VehicleWeapon.HMG)
                .turret(new Vec3(0, 2.2 + raise, -0.94), 14f, 3.5f, 22f, 12f, 1.62)
                .lamp(new Vec3(0.65, 1.98, 1.1), false)
                .camera(6.5f).wheels(1.45, 0.9, 0.45).ability(Ability.TOW);
    }

    private static Builder tank(String id) {
        return new Builder(id).size(3.3f, 2.3f, 6.6f).health(400f).armor(1.2f, 0.25f)
                .drive(0.40, 0.010, 0.04, 2.4f, 1.1f).fuel(200f, 0.012f, 0.0012f)
                // commander and gunner inside the turret, two riders on the engine deck
                .seats(new Vec3(0.55, 1.45, -0.75), new Vec3(-0.45, 1.45, -0.75), new Vec3(-1.05, 1.42, -2.65), new Vec3(1.05, 1.42, -2.65))
                .enclosed(2).gunner(1)
                .weapons(VehicleWeapon.CANNON_AP, VehicleWeapon.CANNON_HE, VehicleWeapon.COAX)
                .turretRing(new Vec3(0, 1.34, -0.3))
                .turret(new Vec3(0, 1.72, 1.55), 3.0f, 1.5f, 18f, 9f, 3.45)
                .mount(VehicleWeapon.COAX, new Vec3(0.27, 1.63, 1.55), 0.6)
                .mount(VehicleWeapon.HMG, new Vec3(-0.44, 2.5, -0.25), 1.15)
                .camera(10f).wheels(2.0, 1.33, 0.3).tracked().engine(0.85f)
                .ability(Ability.THERMAL).recoil(0.45f).exhaust(new Vec3(0.7, 1.05, -3.35));
    }

    private static Builder ifv(String id) {
        return new Builder(id).size(3.0f, 2.2f, 6.0f).health(260f).armor(0.9f, 0.4f)
                .drive(0.5, 0.013, 0.045, 3.0f, 1.1f).fuel(150f, 0.009f, 0.001f)
                .seats(new Vec3(-0.85, 0.95, 1.2), new Vec3(-0.45, 1.27, -0.15), new Vec3(-0.5, 0.65, -1.45), new Vec3(0.5, 0.65, -1.45),
                new Vec3(-0.5, 0.65, -2.25), new Vec3(0.5, 0.65, -2.25)).enclosed(6).gunner(1)
                .weapons(VehicleWeapon.AUTOCANNON, VehicleWeapon.COAX)
                .turretRing(new Vec3(0, 1.56, 0))
                .turret(new Vec3(0, 1.86, 0.9), 4.0f, 2.5f, 40f, 8f, 2.55)
                .mount(VehicleWeapon.COAX, new Vec3(0.3, 1.82, 0.9), 0.45)
                .mount(VehicleWeapon.ATGM, new Vec3(-1.1, 1.92, -0.2), 0.85)
                .lamp(new Vec3(0.56, 2.5, 0.5), true)
                .camera(9f).wheels(1.8, 1.21, 0.27).tracked().engine(1.05f)
                .ability(Ability.DISMOUNT).recoil(0.14f).exhaust(new Vec3(1.45, 1.45, 1.1));
    }

    private static Builder attackHelicopter(String id) {
        return new Builder(id).size(2.4f, 3.0f, 9.4f).health(160f).armor(0.6f, 0.9f)
                .drive(1.5, 0.03, 0.04, 3.2f, 0.6f).fuel(240f, 0.012f, 0.005f)
                .seats(new Vec3(0, 1.28, 0.9), new Vec3(0, 1.15, 2.05)).enclosed(2).gunner(1)
                .weapons(VehicleWeapon.CHAIN_GUN, VehicleWeapon.HYDRA)
                .turretRing(new Vec3(0, 0.7, 1.45))
                .turret(new Vec3(0, 0.62, 1.45), 7f, 5f, 15f, 60f, 1.35).traverseLimit(110f)
                .scale(1.5).span(8.6).crew(new Vec3(0, 1.9, 0.9), 0).crew(new Vec3(0, 1.86, 2.05), 1)
                .camera(13f).wheels(1.14, 0.8, 0.24).aircraft().engine(1f).ability(Ability.MARK);
    }

    private static Builder littleBird(String id) {
        return new Builder(id).size(2.0f, 2.7f, 7.0f).health(90f).armor(0f, 1.0f)
                .drive(1.75, 0.036, 0.045, 4.2f, 0.6f).fuel(150f, 0.009f, 0.004f)
                .seats(new Vec3(0.35, 0.82, 0.95), new Vec3(-0.35, 0.82, 0.95), new Vec3(1.05, 1.0, 0.65), new Vec3(-1.05, 1.0, 0.65),
                new Vec3(1.05, 1.0, -0.35), new Vec3(-1.05, 1.0, -0.35)).enclosed(2)
                .weapons(VehicleWeapon.MINIGUN, VehicleWeapon.HYDRA)
                .turretRing(new Vec3(0, 0.5, 1.3)).turret(new Vec3(0, 0.5, 1.3), 30f, 30f, 15f, 30f, 0.3)
                .mount(VehicleWeapon.MINIGUN, new Vec3(1.58, 0.48, 1.3), 0.05)
                .mount(VehicleWeapon.HYDRA, new Vec3(2.0, 0.5, 1.06), 0.1)
                .scale(1.4).span(7.2).camera(10f).wheels(1.6, 0.9, 0.1).aircraft().engine(1.15f);
    }

    private static final class Builder {
        final String id;
        boolean defense;
        boolean tracked, lampOnTurret, aircraft, emplacement, fixedWing, remote, handheld, tiltrotor, rearRamp, rearGun;
        float traverseLimit;
        float width, height, length, health, armorClass, explosionFactor, turnRate, step, fuelCap, fuelUse, idle;
        double maxSpeed, accel, brake, muzzle, axle, halfTrack, wheelR;
        List<Vec3> seats;
        int enclosed, gunner = -1, crew = -1, openSeat = -1;
        List<VehicleWeapon> weapons;
        Vec3 gunPivot, ring, lamp;
        Sight sight;
        Vec3 sightPoint;
        float traverse, elevSpeed, maxElev, maxDep, camera, enginePitch = 1f;
        final Map<VehicleWeapon, Mount> mounts = new EnumMap<>(VehicleWeapon.class);
        Ability ability = Ability.NONE;
        float recoil;
        Vec3 exhaust;
        boolean cab, boat, bowRamp, sideGuns, props, doorGuns;
        double podGap, draft;
        double scale = 1, span, hitWidth;
        final List<Crew> crews = new java.util.ArrayList<>();

        /** Seats that sit in a cockpit drawn at human size: they move with it instead of growing with the hull. */
        record Crew(Vec3 anchor, int[] seats) {}

        String nation, baseId;

        Builder(String id) { this.id = id; }
        /** A great power's version of one of the mod's designs. */
        Builder nation(String n, String base) { nation = n; baseId = base; return this; }
        /** Builds the drawn design this much larger: size, seats, turret, mounts, wheels, exhaust and camera. */
        Builder scale(double k) { scale = k; return this; }
        /**
         * Seats in a cockpit that keeps human size while the airframe around it grows: they are carried along with
         * the point the cockpit is pinned to (its canopy rail) rather than scaled.
         */
        Builder crew(Vec3 anchor, int... seatIdx) { crews.add(new Crew(anchor, seatIdx)); return this; }
        /** Widest extent in the drawn design (wingspan, rotor disc). */
        Builder span(double s) { span = s; return this; }
        /** Width of the hitbox after scaling, when the fuselage is much narrower than the scaled design width. */
        Builder hitWidth(double w) { hitWidth = w; return this; }

        void applyScale() {
            if (scale == 1) {
                if (hitWidth > 0) width = (float) hitWidth;
                return;
            }
            double k = scale;
            width = (float) (hitWidth > 0 ? hitWidth : width * k);
            height *= (float) k;
            length *= (float) k;
            span *= k;
            if (seats != null) {
                List<Vec3> out = new java.util.ArrayList<>();
                for (int i = 0; i < seats.size(); i++) {
                    Vec3 s = seats.get(i);
                    Vec3 anchor = null;
                    for (Crew c : crews) for (int idx : c.seats) if (idx == i) anchor = c.anchor;
                    out.add(anchor != null ? s.add(anchor.scale(k - 1)) : s.scale(k));
                }
                seats = List.copyOf(out);
            }
            if (gunPivot != null) gunPivot = gunPivot.scale(k);
            if (ring != null) ring = ring.scale(k);
            if (lamp != null) lamp = lamp.scale(k);
            if (exhaust != null) exhaust = exhaust.scale(k);
            if (sightPoint != null) sightPoint = sightPoint.scale(k);
            mounts.replaceAll((w, m) -> new Mount(m.pivot().scale(k), m.muzzle() * k));
            muzzle *= k;
            axle *= k; halfTrack *= k; wheelR *= k;
            recoil *= (float) k;
            podGap *= k; draft *= k;
            camera *= (float) (1 + (k - 1) * 0.7);
        }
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
        /** Seats that belong to the crew and stay aboard when the troops dismount (default: up to the gunner's seat). */
        Builder crew(int n) { crew = n; return this; }
        /** One seat among the enclosed ones that is open after all (a door gunner at his window). */
        Builder openSeat(int seat) { openSeat = seat; return this; }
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
        Builder fixedWing() { aircraft = true; fixedWing = true; return this; }
        Builder remote() { remote = true; return this; }
        Builder handheld() { handheld = true; return this; }
        Builder tiltrotor() { aircraft = true; tiltrotor = true; return this; }
        Builder rearRamp() { rearRamp = true; return this; }
        Builder rearGun() { rearGun = true; return this; }
        /** A piloted aeroplane. */
        Builder jet() { return fixedWing(); }
        Builder traverseLimit(float deg) { traverseLimit = deg; return this; }
        Builder engine(float pitch) { enginePitch = pitch; return this; }
        Builder ability(Ability a) { ability = a; return this; }
        Builder recoil(float blocks) { recoil = blocks; return this; }
        Builder exhaust(Vec3 at) { exhaust = at; return this; }
        Builder cabClearance() { cab = true; return this; }
        Builder podGap(double g) { podGap = g; return this; }
        Builder amphibious(double waterline) { draft = waterline; return this; }
        Builder boat(double waterline) { draft = waterline; boat = true; return this; }
        Builder bowRamp() { bowRamp = true; return this; }
        Builder sideGuns() { sideGuns = true; return this; }
        Builder doorGuns() { doorGuns = true; return this; }
        Builder props() { props = true; return this; }
        /** Overrides the derived sight (see {@link #deriveSight}); only for a vehicle the rules get wrong. */
        Builder sight(Sight s, Vec3 at) { sight = s; sightPoint = at; return this; }
        /** Moves the camera of the derived sight to a hand-placed point. */
        Builder sightAt(Vec3 at) { sightPoint = at; return this; }
        /** A fixed defence post of the base: an emplacement that stays where it was built. */
        Builder defense() {
            defense = true;
            return emplacement();
        }
        /** No engine or wheels: the seats turn with the turret. */
        Builder emplacement() {
            emplacement = true;
            drive(0, 0, 0.1, 0f, 0.6f);
            wheels(0.4, 0.4, 0.3);
            return this;
        }
    }
}
