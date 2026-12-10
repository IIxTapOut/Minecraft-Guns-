package de.modernarms.vehicle;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.gun.AmmoKind;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.gun.Guns;
import de.modernarms.entity.ModDamageTypes;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A drivable vehicle. The driver steers with WASD (space = brake), aims the vehicle's weapon with the mouse (the
 * turret follows the view, rate limited and stabilised against hull rotation) and fires with the attack button.
 * Driving is simulated on the driver's client like a boat and synced to the server; fuel, ammunition, damage and
 * weapons are handled by the server.
 */
public class VehicleEntity extends Entity {
    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> AMMO = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Integer> UPGRADES = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** The paint scheme (Camo ordinal). */
    private static final EntityDataAccessor<Integer> PAINT = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WEAPON = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HURT = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LIGHT = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> SMOKE = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** Ticks the fast-ropes stay hanging out of the doors. */
    private static final EntityDataAccessor<Integer> ROPES = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RELOAD = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** Muzzle flash gives a camouflaged vehicle away for a few seconds. */
    private static final EntityDataAccessor<Boolean> REVEALED = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    /** Rocket pod: tubes fired since the last reload. */
    private static final EntityDataAccessor<Integer> POD_FIRED = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    public static final int POD_TUBES = 12;
    /** Fire control result, worked out on the server (the client may not have the target area loaded). */
    private static final EntityDataAccessor<Integer> AIM_STATE = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> AIM_DIST = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM_SOL = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM_DY = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM_YAW = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    /** Entity id of the vehicle towing this one (-1: none). */
    private static final EntityDataAccessor<Integer> TOWED_BY = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** The tank gunner's thermal sight is switched on. */
    private static final EntityDataAccessor<Boolean> THERMAL = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    /** Sensor mast raised (scout car) / search radar running (anti-aircraft gun). */
    private static final EntityDataAccessor<Boolean> SENSOR = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    /** How many contacts the sensor holds right now (for the HUD). */
    private static final EntityDataAccessor<Integer> CONTACTS = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** Drone: entity id of the player flying it from a terminal (-1: nobody). */
    private static final EntityDataAccessor<Integer> OPERATOR = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** Drone autopilot circles over the area. */
    private static final EntityDataAccessor<Boolean> ORBIT = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    /** A drone is flown on the server: its throttle lever and ground station, for the operator's screen. */
    private static final EntityDataAccessor<Float> THROTTLE = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> AFTERBURNER = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    /** Supply truck: points left, and whether the load is open. */
    private static final EntityDataAccessor<Integer> SUPPLIES = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> SUPPLY_OPEN = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    /** Tilt-rotor: the nacelles are (to be) swung forward for aeroplane flight. */
    private static final EntityDataAccessor<Boolean> TILT_FWD = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<java.util.Optional<BlockPos>> TERMINAL = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    /** Base defence: its fire control lays the gun (nobody on it), and where to. */
    private static final EntityDataAccessor<Boolean> SENTRY = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> SENTRY_YAW = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SENTRY_PITCH = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.FLOAT);
    /** Landing craft: ticks the bow ramp stays down. */
    private static final EntityDataAccessor<Integer> RAMP = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** Ticks to reload all twelve tubes (halved with the loading crane). */
    public static final int POD_RELOAD = 240;
    private static final int REVEAL_TICKS = 100;
    /** Entity events: main gun / autocannon recoil. */
    private static final byte EVENT_RECOIL_BIG = 60, EVENT_RECOIL_SMALL = 61;
    /** Smoke salvos the dischargers hold. */
    public static final int SMOKE_SALVOS = 3;

    public static final String ITEM_TAG = "Vehicle";

    public final VehicleType type;
    private final VehiclePart[] parts;

    // driver input (written by the client of the driver); aircraft: brake = climb, down = sink
    public float inputForward, inputSteer;
    public boolean inputBrake, inputDown;
    /** An aeroplane's stick as the driving AI holds it (-1..1), NaN while a player flies it with the keys. */
    float aiStick = Float.NaN;
    /** Works the controls when a soldier (or another computer-controlled crew member) drives. */
    @Nullable
    private AutoDriver autoDriver;
    /** Who sat at the controls last tick (server): a new driver is told it has taken the wheel. */
    @Nullable
    private Entity lastDriver;
    /** Aircraft: rotor speed 0..1 and blade angle in degrees (worked out on every side from the engine state). */
    public float rotor, prevRotor, rotorAngle, prevRotorAngle;
    /** Aircraft: height above the ground under it (client), for the HUD. */
    public double altitude;
    /** Movement over the last tick (also on the server, where the driver's client moves the vehicle). */
    public Vec3 motion = Vec3.ZERO;
    /** Decoy flares in the air (server): guided missiles nearby lose their lock. */
    private int flareTicks;
    public static final double FLARE_RADIUS = 48;
    public static final int FLARE_SALVOS = 6;
    /** Fixed forward-firing weapons reach this far off the nose (yaw either side, up, down). */
    public static final float FIXED_YAW = 6f, FIXED_UP = 10f, FIXED_DOWN = 25f;

    /** Signed speed along the hull's forward axis, blocks per tick (simulated by the controlling side). */
    private double speed;
    // turret: world yaw, gun pitch (Minecraft convention: positive = down)
    public float turretYaw, prevTurretYaw, gunPitch, prevGunPitch;
    // client visuals
    public float wheelSpin, prevWheelSpin, steer, prevSteer, tiltPitch, prevTiltPitch, tiltRoll, prevTiltRoll;
    /** Tracked vehicles: distance each track has run (blocks), for wheel spin and the sliding cleats. */
    public float trackLeft, prevTrackLeft, trackRight, prevTrackRight;
    /** Gun recoil, 1 right after the shot, back to 0 as the barrel runs out again. */
    public float recoil, prevRecoil;
    private float recoilKick;
    public double visualY, prevVisualY;
    private boolean visualInit;
    // server
    private boolean firing;
    /** The pilot's trigger and cycle for the nose-fired weapons while a gunner works the turret. */
    private boolean pilotFiring;
    private float pilotTimer;
    private VehicleWeapon lastMainGun;
    private boolean turretInit;
    private int revealTicks;
    private int smokeCooldown;
    private float shotTimer;
    /** The loader keeps working on the main gun while the gunner uses another weapon. */
    private float mainTimer;
    private int shotsFired;
    /** Rocket launcher: ticks since the trigger was let go (the crew tops the pod up after a pause). */
    private int podIdle;
    /** Artillery fire control: aim point under the driver's crosshair (server only), its distance and the solution. */
    public Vec3 aimPoint;
    /** Target point the gunner picked on the map view (null: aim where the gunner looks). */
    private Vec3 designated;
    /** How far from the vehicle a map target may be. */
    public static final double MAP_RANGE = 400;

    public void designate(Vec3 target) {
        designated = target;
        if (target != null) aimPoint = target;
    }

    public Vec3 designated() {
        return designated;
    }
    /** World bearing from the turntable to the aim point. */
    public float aimBearing;
    public double aimDistance;
    public AimState aimState = AimState.NONE;

    public enum AimState { NONE, OK, TOO_CLOSE, OUT_OF_RANGE }
    private Vec3 lastPos;
    private double prevMeasuredSpeed;
    /** Server: measured speed smoothed over a few ticks (movement packets from the driver arrive unevenly). */
    private double smoothSpeed;
    private BlockPos lightPos;
    private boolean wrecked;
    /** Horizontal speed measured from the position change (blocks per tick) - also valid on the server. */
    public double measuredSpeed;
    // lerp for vehicles not driven by this client
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYRot;

    public VehicleEntity(EntityType<? extends VehicleEntity> entityType, Level level, VehicleType type) {
        super(entityType, level);
        this.type = type;
        if (type.length > type.width * 1.2f) {
            double off = (type.length - type.width) / 2.0;
            parts = new VehiclePart[]{new VehiclePart(this, off, type.width, type.height), new VehiclePart(this, -off, type.width, type.height)};
        } else {
            parts = new VehiclePart[0];
        }
        // part ids directly follow the vehicle's id (client and server agree on them)
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        this.blocksBuilding = true;
        // aircraft fly themselves (and a floating vehicle would otherwise get its pilot kicked off a server)
        if (type.aircraft) setNoGravity(true);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(HEALTH, 1f);
        b.define(FUEL, 0f);
        b.define(AMMO, new CompoundTag());
        b.define(UPGRADES, 0);
        b.define(PAINT, 0);
        b.define(WEAPON, 0);
        b.define(HURT, 0);
        b.define(LIGHT, false);
        b.define(SMOKE, 0);
        b.define(ROPES, 0);
        b.define(RELOAD, 0);
        b.define(REVEALED, false);
        b.define(POD_FIRED, 0);
        b.define(AIM_STATE, 0);
        b.define(AIM_DIST, 0f);
        b.define(AIM_SOL, 0f);
        b.define(AIM_DY, 0f);
        b.define(AIM_YAW, 0f);
        b.define(TOWED_BY, -1);
        b.define(THERMAL, false);
        b.define(SENSOR, false);
        b.define(CONTACTS, 0);
        b.define(RAMP, 0);
        b.define(OPERATOR, -1);
        b.define(ORBIT, false);
        b.define(THROTTLE, 0f);
        b.define(AFTERBURNER, false);
        b.define(SUPPLIES, 0);
        b.define(SUPPLY_OPEN, false);
        b.define(TILT_FWD, false);
        b.define(TERMINAL, java.util.Optional.empty());
        b.define(SENTRY, false);
        b.define(SENTRY_YAW, 0f);
        b.define(SENTRY_PITCH, 0f);
    }

    // ------------------------------------------------------------------ base defence fire control

    /** What the fire control of a base defence post is engaging (a missile it launches follows it). */
    public Entity sentryTarget;

    /** The fire control of a base defence post is working the gun. */
    public boolean sentryActive() {
        return type.defense && entityData.get(SENTRY);
    }

    /** The fire control lays the gun: world yaw and pitch (degrees, negative pitch = up, as a player's view). */
    public void sentryAim(float yaw, float pitch) {
        if (!entityData.get(SENTRY)) entityData.set(SENTRY, true);
        entityData.set(SENTRY_YAW, yaw);
        entityData.set(SENTRY_PITCH, pitch);
    }

    /** The fire control's trigger. */
    public void sentryFire(boolean f) {
        firing = f && sentryActive();
    }

    /** The fire control stands down: the gun goes back to rest. */
    public void sentryOff() {
        if (entityData.get(SENTRY)) entityData.set(SENTRY, false);
        sentryTarget = null;
        if (gunner() == null) firing = false;
    }

    /** Fresh vehicle from the crafting table: full health, a splash of fuel, no ammunition. */
    public void initNew() {
        setHealth(maxHealth());
        // a quadcopter comes with its battery charged, anything else with a splash of fuel
        setFuel(type.handheld ? type.fuelCapacity : Math.min(type.fuelCapacity, 10f));
        if (type.ability == VehicleType.Ability.SUPPLY) setSupplies(SUPPLY_MAX);
    }

    // ------------------------------------------------------------------ state

    public float getHealth() { return entityData.get(HEALTH); }

    public void setHealth(float h) { entityData.set(HEALTH, Mth.clamp(h, 0f, maxHealth())); }

    public float getFuel() { return entityData.get(FUEL); }

    public void setFuel(float f) { entityData.set(FUEL, Mth.clamp(f, 0f, fuelCapacity())); }

    public float fuelCapacity() {
        return type.fuelCapacity + (hasKit("fuel_rack") ? (type == VehicleType.JEEP ? 40f : 60f) : 0f)
                + (hasKit("sponson_tanks") ? (type == VehicleType.HELICOPTER ? 120f : type.fuelCapacity * 0.5f) : 0f);
    }

    /** Tubes fired since the pod was last loaded (the rockets leave tube 0 first). */
    public int podFired() {
        return entityData.get(POD_FIRED);
    }

    /** Loaded rockets in the pod (limited by what the vehicle carries). */
    public int podRounds() {
        return Math.min(POD_TUBES - entityData.get(POD_FIRED), getAmmo(VehicleWeapon.ROCKETS));
    }

    public int podReloadTicks() {
        return hasKit("loading_crane") ? POD_RELOAD / 2 : POD_RELOAD;
    }

    /** Hit points: the type's own plus what bolted-on armour adds. */
    public float maxHealth() {
        float hp = type.maxHealth;
        for (VehicleUpgrade u : VehicleUpgrade.values()) if (u.type == type && has(u)) hp += u.extraHealth;
        return hp;
    }

    /**
     * Armour class against bullets and rounds (compared with their penetration): 0 soft-skinned, 0.6 stops rifle
     * fire, 0.9 stops everything up to heavy machine guns, 1.2 only cannon and missiles get through.
     */
    public float armorClass() {
        float cls = type.armorClass;
        for (VehicleUpgrade u : VehicleUpgrade.values()) if (u.type == type && has(u)) cls = Math.max(cls, u.armorClass);
        return cls;
    }

    /** Share of blast damage that reaches the hull. */
    public float explosionFactor() {
        float f = type.explosionFactor;
        for (VehicleUpgrade u : VehicleUpgrade.values()) if (u.type == type && has(u)) f *= u.blastFactor;
        return f;
    }

    public double maxSpeed() {
        double f = 1.0;
        if (has(VehicleUpgrade.JEEP_ARMOR)) f *= 0.9;
        if (hasKit("era_kit")) f *= 0.95;
        if (hasKit("slat_armor")) f *= 0.95;
        if (hasKit("cab_armor_kit")) f *= 0.92;
        if (hasKit("cockpit_armor")) f *= 0.93;
        if (hasKit("boat_armor_kit")) f *= 0.92;
        if (hasKit("power_pack")) f *= 1.2;
        if (towing) f *= 0.7;
        if (afterburning()) f *= AFTERBURNER_BOOST;
        if (type.tiltrotor) f *= 1 + (TILT_SPEED - 1) * nacelle;
        return type.maxSpeed * f;
    }

    double accel() { return type.accel * (hasKit("power_pack") ? 1.4 : 1.0) * (type.tiltrotor && planeMode() ? 0.6 : 1.0); }

    // ------------------------------------------------------------------ tilt-rotor

    /** Tilt-rotor: top speed as an aeroplane compared with hovering flight. */
    public static final double TILT_SPEED = 1.5;
    /** Ticks the nacelles take to swing all the way, and the least height above ground to start the swing forward. */
    public static final int TILT_TICKS = 60;
    public static final double TILT_MIN_ALT = 8;
    /** Nacelle angle: 0 straight up (helicopter), 1 forward (aeroplane). */
    public float nacelle, prevNacelle;

    /** The nacelles are all the way forward: it flies on its wings. */
    public boolean planeMode() {
        return type.tiltrotor && nacelle >= 1f;
    }

    /** The pilot has asked for aeroplane mode (the nacelles are on their way forward, or there). */
    public boolean tiltForward() {
        return entityData.get(TILT_FWD);
    }

    private void tickNacelles() {
        prevNacelle = nacelle;
        float want = tiltForward() ? 1f : 0f;
        boolean wasPlane = planeMode();
        nacelle = Mth.approach(nacelle, want, 1f / TILT_TICKS);
        if (!wasPlane && planeMode() && isControlledByLocalInstance()) {
            // the wings take over: carry on at least at flying speed, the throttle set for cruise
            Vec3 f = forward(getYRot());
            Vec3 v = getDeltaMovement();
            speed = Math.max(v.x * f.x + v.z * f.z, stallSpeed() * 1.15);
            throttle = Math.max(throttle, 0.75f);
        } else if (wasPlane && !planeMode() && isControlledByLocalInstance()) {
            setDeltaMovement(forward(getYRot()).scale(speed).add(0, getDeltaMovement().y, 0));
        }
    }

    /** The pilot swings the nacelles (forward only with room under the rotors). */
    private void toggleTilt(Player p) {
        boolean fwd = !tiltForward();
        if (fwd && (onGround() || altitude < TILT_MIN_ALT)) {
            p.displayClientMessage(Component.translatable("message.modernarms.tilt.too_low", (int) TILT_MIN_ALT), true);
            return;
        }
        entityData.set(TILT_FWD, fwd);
        playSound(SoundEvents.PISTON_EXTEND, 1.2f, fwd ? 0.6f : 0.5f);
        p.displayClientMessage(Component.translatable(fwd ? "message.modernarms.tilt.plane" : "message.modernarms.tilt.heli"), true);
    }

    /** Server: nacelles forward with the wheels on the ground - the rotor blades strike it. */
    private void checkRotorGround() {
        if (nacelle > 0.4f && onGround() && tickCount % 10 == 0) {
            entityData.set(TILT_FWD, false);
            hurt(damageSources().flyIntoWall(), type.maxHealth * 0.25f);
            level().playSound(null, getX(), getY() + 1, getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 1.5f, 0.6f);
            if (getControllingPassenger() instanceof Player pl) pl.displayClientMessage(Component.translatable("message.modernarms.tilt.strike"), true);
        }
    }

    private float fuelUse() { return type.fuelPerTick * (hasKit("power_pack") ? 1.35f : 1f) * (afterburning() ? 3f : 1f); }

    /** Afterburner: this much more top speed while it is lit and the throttle is all the way forward. */
    public static final double AFTERBURNER_BOOST = 1.25;

    /** The afterburner switch (ability key of the fighters). */
    public boolean afterburnerOn() { return entityData.get(AFTERBURNER); }

    /** The afterburner is burning: switched on, throttle at the stop, engine running. */
    public boolean afterburning() { return afterburnerOn() && throttle > 0.9f && getFuel() > 0; }

    /** An installed upgrade of this kit (searchlight, smoke launcher, camo net fit several vehicles). */
    public boolean hasKit(String kitId) {
        VehicleUpgrade u = VehicleUpgrade.forItem(type, kitId);
        return u != null && has(u);
    }

    public boolean hasLight() { return type.lamp != null && hasKit("searchlight"); }

    public boolean hasSmoke() { return hasKit("smoke_launcher"); }

    public boolean hasCamo() { return hasKit("camo_net"); }

    /** Camouflaged and (nearly) still: the crew is hard to spot. */
    public boolean hidden() { return hasCamo() && measuredSpeed < 0.08 && !entityData.get(REVEALED); }

    public int smokeSalvos() { return entityData.get(SMOKE); }

    /** Fast-ropes hanging out of both doors. */
    public boolean ropesOut() { return entityData.get(ROPES) > 0; }

    /** One more smoke (or flare) salvo, up to the launcher's capacity. */
    public void addSmokeSalvo() { entityData.set(SMOKE, Math.min(smokeCapacity(), smokeSalvos() + 1)); }

    public boolean hasFlares() { return hasKit("flare_dispenser") || type.jet(); }

    /** Salvos the smoke dischargers or flare dispensers hold. */
    public int smokeCapacity() { return hasFlares() ? FLARE_SALVOS : SMOKE_SALVOS; }

    public boolean flaresActive() { return flareTicks > 0; }

    /** Ticks until the main gun is loaded again (synced for the HUD). */
    public int reloadTicks() { return entityData.get(RELOAD); }

    public boolean has(VehicleUpgrade u) { return u.type == type && u.in(upgrades()); }

    public boolean lightOn() { return entityData.get(LIGHT); }

    public int getAmmo(VehicleWeapon w) { return w.recon() ? 1 : entityData.get(AMMO).getInt(w.ammoItem); }

    public void setAmmo(VehicleWeapon w, int n) {
        CompoundTag t = entityData.get(AMMO).copy();
        t.putInt(w.ammoItem, Math.max(0, n));
        entityData.set(AMMO, t);
    }

    public int upgrades() { return entityData.get(UPGRADES); }

    /**
     * For a vehicle that only exists to be looked at (the terminal's 3D view, the configurator's numbers): shows it
     * with these kits fitted. Never used on a vehicle in the world.
     */
    public void previewUpgrades(int mask) { entityData.set(UPGRADES, mask); }

    /** The paint scheme it wears. */
    public Camo camo() { return Camo.of(entityData.get(PAINT)); }

    /** Whether it can be repainted at all (land vehicles in a field paint). */
    public boolean paintable() { return type.paintable; }

    public void setCamo(Camo c) { entityData.set(PAINT, paintable() ? c.ordinal() : 0); }

    public List<VehicleWeapon> weapons() {
        if (has(VehicleUpgrade.JEEP_GRENADE_LAUNCHER)) return List.of(VehicleWeapon.GL40);
        if (has(VehicleUpgrade.TANK_RWS) || has(VehicleUpgrade.IFV_ATGM) || has(VehicleUpgrade.HELI_ATGM)
                || has(VehicleUpgrade.LEOPARD_RWS) || has(VehicleUpgrade.PUMA_ATGM)) {
            List<VehicleWeapon> w = new java.util.ArrayList<>(type.weapons);
            w.add(type == VehicleType.TANK || type == VehicleType.LEOPARD2 ? VehicleWeapon.HMG : VehicleWeapon.ATGM);
            return w;
        }
        return type.weapons;
    }

    /** The gunner's (or, without one, the driver's) selected weapon. */
    public VehicleWeapon currentWeapon() {
        List<VehicleWeapon> w = gunnerWeapons();
        return w.get(Math.floorMod(entityData.get(WEAPON), w.size()));
    }

    // ------------------------------------------------------------------ crew stations

    /** Whoever sits in the gunner's seat, if anyone. */
    public LivingEntity gunnerSeatOccupant() {
        if (type.gunnerSeat < 0) return null;
        List<Entity> ps = getPassengers();
        return type.gunnerSeat < ps.size() && ps.get(type.gunnerSeat) instanceof LivingEntity le ? le : null;
    }

    /** Aims the turret and fires the turret's weapons: the gunner if one is aboard, otherwise the driver. */
    public LivingEntity gunner() {
        if (type.remote) return operator();
        LivingEntity g = gunnerSeatOccupant();
        if (g != null) return g;
        LivingEntity c = getControllingPassenger();
        if (c != null) return c;
        // a soldier manning an emplacement works it from the only seat; a crewman alone in a parked vehicle mans its gun
        return getFirstPassenger() instanceof LivingEntity le && !(le instanceof Player) ? le : null;
    }

    /** Driver and a separate gunner aboard: each works their own weapons. */
    public boolean crewed() {
        return gunnerSeatOccupant() != null && getControllingPassenger() != null;
    }

    /** Weapons the pilot keeps when there is a gunner: those fired along the nose. */
    private boolean pilotWeapon(VehicleWeapon w) {
        return type.aircraft && w.fixedForward();
    }

    public List<VehicleWeapon> gunnerWeapons() {
        List<VehicleWeapon> all = weapons();
        if (!crewed()) return all;
        List<VehicleWeapon> g = all.stream().filter(w -> !pilotWeapon(w)).toList();
        return g.isEmpty() ? all : g;
    }

    /** The driver's own weapon while a gunner is aboard (null: the driver just drives). */
    public VehicleWeapon driverWeapon() {
        if (!crewed()) return currentWeapon();
        for (VehicleWeapon w : weapons()) if (pilotWeapon(w)) return w;
        return null;
    }

    /** The weapon this crew member works (null for passengers, and for a driver with a gunner aboard). */
    public VehicleWeapon weaponOf(Entity e) {
        if (e == null) return null;
        if (crewed() && e == gunnerSeatOccupant()) return currentWeapon();
        if (type.remote && e == operator()) return currentWeapon();
        if (e == getControllingPassenger()) return driverWeapon();
        return null;
    }

    public int hurtTicks() { return entityData.get(HURT); }

    public double speed() { return speed; }

    public boolean engineRunning() {
        // a drone flies on by itself once it is up; on the ground it waits for its operator
        if (type.remote) return getFuel() > 0 && !engineDrowned() && (operator() != null || !onGround());
        return (getControllingPassenger() != null || autopilot()) && getFuel() > 0 && !engineDrowned();
    }

    /** A gunship's autopilot circling: it keeps the engines running and the aircraft in its circle on its own. */
    public boolean autopilot() {
        return !type.remote && type.ability == VehicleType.Ability.ORBIT && orbiting() && !onGround();
    }

    private boolean engineDrowned() {
        return getFluidHeight(net.minecraft.tags.FluidTags.WATER) > type.height * (type.draft > 0 ? 0.95 : 0.55);
    }

    /** An amphibious vehicle afloat (deep enough water under it to swim). */
    public boolean swimming() {
        return type.draft > 0 && getFluidHeight(net.minecraft.tags.FluidTags.WATER) > type.draft * 0.6;
    }

    /** Top speed of an amphibious vehicle in the water (blocks per tick, about 12 km/h). */
    public static final double SWIM_SPEED = 0.17;
    /** A boat aground: it can only be pushed off slowly (blocks per tick, astern / ahead). */
    public static final double BEACHED_ASTERN = 0.05, BEACHED_AHEAD = 0.03;

    /** Top speed afloat: a boat's full speed, an amphibian's paddling speed. */
    public double waterSpeed() {
        return type.boat ? maxSpeed() : SWIM_SPEED;
    }

    /** Landing craft: the bow ramp is down. */
    public boolean rampDown() {
        return entityData.get(RAMP) > 0;
    }

    /** Client: how far the ramp is lowered (0 up, 1 down), eased. */
    public float ramp, prevRamp;

    // ------------------------------------------------------------------ geometry helpers

    public static Vec3 forward(float yaw) {
        float r = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    /** Design-space point (x right, y up, z forward) to a world offset for the given hull yaw. */
    public static Vec3 rotate(Vec3 d, float yaw) {
        float r = yaw * Mth.DEG_TO_RAD;
        double s = Mth.sin(r), c = Mth.cos(r);
        return new Vec3(-c * d.x - s * d.z, d.y, -s * d.x + c * d.z);
    }

    public Vec3 worldPoint(Vec3 design) {
        return position().add(rotate(design, getYRot()));
    }

    /** Cone (degrees, full angle) the weapon's rounds leave in: the fire control kit halves it for indirect fire. */
    public float spread(VehicleWeapon w) {
        return w.artillery() && hasKit("fire_control") ? w.spread * 0.5f : w.spread;
    }

    public Vec3 gunDirection() {
        return Vec3.directionFromRotation(gunPitch, turretYaw);
    }

    public Vec3 muzzlePos() {
        return muzzlePos(currentWeapon());
    }

    /** Muzzle of a weapon: its mount turns with the turret around the turret ring, the barrel follows the gun. */
    public Vec3 muzzlePos(VehicleWeapon w) {
        VehicleType.Mount m = type.mountFor(w);
        if (type.doorGuns) return worldPoint(doorPivot()).add(gunDirection().scale(m.muzzle()));
        Vec3 ring = worldPoint(type.turretRing);
        Vec3 pivot = ring.add(rotate(m.pivot().subtract(type.turretRing), turretYaw));
        return pivot.add(gunDirection().scale(m.muzzle()));
    }

    /** Door guns: the closest the guns come to the nose and to the tail (degrees off the nose / off the tail). */
    public static final float DOOR_MIN = 20f, DOOR_MAX = 165f;

    /** Door guns: +1 while the right door's gun is in use, -1 for the left one (from where the turret points). */
    public int doorSide() {
        return Mth.wrapDegrees(turretYaw - getYRot()) < 0 ? -1 : 1;
    }

    /** Design-space pivot of the door gun in use (the type gives the right one). */
    public Vec3 doorPivot() {
        Vec3 p = type.gunPivot;
        return doorSide() < 0 ? new Vec3(-p.x, p.y, p.z) : p;
    }

    /** A design-space point on the turret (given for the turret facing forward) in the world. */
    public Vec3 turretPoint(Vec3 design) {
        return worldPoint(type.turretRing).add(rotate(design.subtract(type.turretRing), turretYaw));
    }

    private AABB partBox(VehiclePart p, float yaw, double dx, double dy, double dz) {
        Vec3 c = position().add(forward(yaw).scale(p.offset)).add(dx, dy, dz);
        double h = type.width / 2.0;
        return new AABB(c.x - h, c.y, c.z - h, c.x + h, c.y + type.height, c.z + h).deflate(0.05, 0, 0.05);
    }

    /** Bounding box over the main hitbox and the extra front/rear boxes. */
    public AABB fullBounds() {
        AABB box = getBoundingBox();
        for (VehiclePart p : parts) box = box.minmax(partBox(p, getYRot(), 0, 0, 0));
        return box;
    }

    private boolean partFree(AABB box) {
        return level().noBlockCollision(this, box);
    }

    /**
     * How far the vehicle has to rise so the overhanging front/rear boxes clear the terrain after this move:
     * 0 = free, NaN = blocked (more than the step height).
     */
    private double liftFor(float yaw, double dx, double dz) {
        double lift = 0;
        for (VehiclePart p : parts) {
            if (!partFree(partBox(p, getYRot(), 0, 0.02, 0))) continue; // already stuck in something: don't let it lock the vehicle
            double need = Double.NaN;
            for (double l = 0; l <= type.stepHeight + 1e-3; l += 0.125) {
                if (partFree(partBox(p, yaw, dx, l + 0.02, dz))) {
                    need = l;
                    break;
                }
            }
            if (Double.isNaN(need)) return Double.NaN;
            lift = Math.max(lift, need);
        }
        return lift;
    }

    private void updateParts() {
        for (VehiclePart p : parts) {
            Vec3 c = position().add(forward(getYRot()).scale(p.offset));
            p.xo = p.getX(); p.yo = p.getY(); p.zo = p.getZ();
            p.xOld = p.getX(); p.yOld = p.getY(); p.zOld = p.getZ();
            p.setPos(c.x, c.y, c.z);
        }
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (!level().isClientSide && entityData.get(ROPES) > 0) entityData.set(ROPES, entityData.get(ROPES) - 1);
        Vec3 now = position();
        prevMeasuredSpeed = measuredSpeed;
        measuredSpeed = lastPos == null ? 0 : Math.sqrt(Mth.square(now.x - lastPos.x) + Mth.square(now.z - lastPos.z));
        motion = lastPos == null ? Vec3.ZERO : now.subtract(lastPos);
        if (measuredSpeed > 4.0) {
            measuredSpeed = prevMeasuredSpeed = 0; // teleported, not driven
            motion = Vec3.ZERO;
        }
        lastPos = now;
        if (type.aircraft) tickRotor();
        if (type.tiltrotor) tickNacelles();
        super.tick();
        tickLerp();
        VehicleEntity tower = tower();
        if (tower != null) {
            followTower(tower);
        } else if (isControlledByLocalInstance()) {
            if (!simulating) takeOverMotion();
            if (!level().isClientSide) driveByAi();
            if (type.remote ? operator() == null : getControllingPassenger() == null) {
                inputForward = inputSteer = 0;
                inputBrake = !type.aircraft;
                inputDown = false;
            }
            if (type.fixedWing || planeMode()) glide();
            else if (type.aircraft) fly();
            else if (type.emplacement) settle();
            else drive();
        } else {
            simulating = false;
            setDeltaMovement(Vec3.ZERO);
        }
        if (tickCount % 10 == 0 && type.ability == VehicleType.Ability.TOW) towing = towed() != null;
        updateParts();
        updateTurret();
        if (level().isClientSide) clientTick();
        else serverTick();
    }

    // ------------------------------------------------------------------ enemy vehicles

    /** Side a vehicle placed with a mercenary base belongs to: their crews man it, a player who takes it over captures it. */
    public static final String MERCENARY = "mercenary";
    private String faction = "";

    /**
     * What this vehicle's weapons do: the enemy's (mercenaries', a great power's) at the mercenaries' damage factor,
     * like their guns; the players' in full.
     */
    public float enemyDamage() {
        return foreign() ? de.modernarms.Config.MERCENARY_DAMAGE.get().floatValue() : 1f;
    }

    /** Prefix of the side of a vehicle that belongs to one of the great powers ("nation:east"). */
    public static final String NATION = "nation:";

    /**
     * The enemy's: a mercenary vehicle, or one of a great power that is at war with the players (known on the
     * server only).
     */
    public boolean hostile() {
        if (mercenary()) return true;
        de.modernarms.nation.Nation n = nation();
        return n != null && level() instanceof ServerLevel sl && de.modernarms.nation.Nations.get(sl).atWarWithPlayers(n);
    }

    /** A vehicle of the mercenaries. */
    public boolean mercenary() {
        return MERCENARY.equals(faction);
    }

    /** The great power this vehicle belongs to, or null. */
    @Nullable
    public de.modernarms.nation.Nation nation() {
        return faction.startsWith(NATION) ? de.modernarms.nation.Nation.byId(faction.substring(NATION.length())) : null;
    }

    /** Not the players' own: the mercenaries' or a great power's, at war or not. */
    public boolean foreign() {
        return !faction.isEmpty();
    }

    public void setFaction(String f) {
        faction = f == null ? "" : f;
        // mercenaries paint their vehicles to suit the land they hold; a captured one keeps the paint
        if (MERCENARY.equals(faction) && !level().isClientSide && camo() == Camo.STANDARD && paintable())
            setCamo(Camo.forBiome(level(), blockPosition()));
    }

    /** Hands the vehicle to a great power (the Western Alliance paints the mod's own designs for the desert). */
    public void setNation(de.modernarms.nation.Nation n) {
        setFaction(NATION + n.id);
        if (n == de.modernarms.nation.Nation.WEST && paintable()) setCamo(Camo.DESERT);
    }

    /** Someone other than a player sits aboard a vehicle that is not the players' own. */
    public boolean enemyCrewAboard() {
        if (!foreign()) return false;
        for (Entity e : getPassengers()) if (!(e instanceof Player) && e.isAlive()) return true;
        return false;
    }

    /** This side moves the vehicle (it did last tick). */
    private boolean simulating;

    /**
     * This side has just started to move the vehicle (seats swapped in flight, the driver got out): it carries on with
     * the speed the vehicle had, instead of the zero it kept while the other side moved it.
     */
    private void takeOverMotion() {
        simulating = true;
        if (motion.lengthSqr() < 1e-6) return;
        setDeltaMovement(motion);
        Vec3 f = forward(getYRot());
        speed = motion.x * f.x + motion.z * f.z;
    }

    /** Server: a soldier at the wheel works the controls (and is told when it has just taken over). */
    private void driveByAi() {
        LivingEntity driver = getControllingPassenger();
        if (driver != lastDriver) {
            lastDriver = driver;
            if (driver instanceof VehicleCrew c && !(driver instanceof Player)) c.tookTheWheel(this);
            inputForward = inputSteer = 0;
            inputBrake = inputDown = false;
        }
        VehicleCrew crew = aiDriver();
        if (crew == null) {
            aiStick = Float.NaN;
            return;
        }
        if (autoDriver == null) autoDriver = new AutoDriver(this);
        autoDriver.tick(crew, driver);
    }

    private void drive() {
        boolean engine = getFuel() > 0 && !engineDrowned() && getControllingPassenger() != null;
        float throttle = engine ? inputForward : 0f;
        double max = maxSpeed(), maxRev = max * 0.4;
        if (throttle > 0) speed += (speed < 0 ? type.brake : accel() * (1.0 - 0.5 * Math.max(0, speed) / max)) * throttle;
        else if (throttle < 0) speed += (speed > 0 ? type.brake : accel() * 0.6) * throttle;
        else speed = approach(speed * 0.992, 0, 0.0025);
        if (inputBrake) speed = approach(speed, 0, type.brake * 1.4);
        boolean swim = swimming();
        if (type.boat) {
            // water drag stops a boat quickly; aground it can only be rocked off the beach
            if (swim) speed = Mth.clamp(throttle == 0 ? speed * 0.975 : speed, -max * 0.35, max);
            else {
                speed = Mth.clamp(speed * 0.9, -BEACHED_ASTERN, BEACHED_AHEAD);
                if (throttle > 0 && level().isClientSide && tickCount % 40 == 0 && getControllingPassenger() instanceof Player pl)
                    pl.displayClientMessage(Component.translatable("message.modernarms.vehicle.beached"), true);
            }
        } else if (swim) speed = Mth.clamp(speed * 0.985, -SWIM_SPEED * 0.5, SWIM_SPEED);
        else if (isInWater()) speed = Mth.clamp(speed * 0.93, -0.12, 0.18);
        speed = Mth.clamp(speed, -maxRev, max);
        if (!onGround() && getDeltaMovement().y < -0.2) speed *= 0.995;

        // steering: wheels need speed to turn the vehicle, tracks can turn on the spot
        float rate;
        if (type.tracked) rate = type.turnRate * (Math.abs(speed) < 0.03 ? 1f : 0.8f);
        else if (type.boat) rate = type.turnRate * (float) Mth.clamp(Math.abs(speed) / (max * 0.25), 0.25, 1)
                * (speed < -0.01 ? -1f : 1f) * (swim ? 1f : 0.2f);
        else rate = (float) (type.turnRate * Mth.clamp(Math.abs(speed) / (max * 0.3), 0, 1) * Math.signum(speed)
                * (1.0 - 0.35 * Mth.clamp(Math.abs(speed) / max, 0, 1)));
        float dyaw = -inputSteer * rate;
        if (dyaw != 0 && parts.length > 0 && Double.isNaN(liftFor(getYRot() + dyaw, 0, 0))) dyaw = 0;
        setYRot(getYRot() + dyaw);

        Vec3 fwd = forward(getYRot());
        double dx = fwd.x * speed, dz = fwd.z * speed;
        if (Math.abs(speed) > 1e-4 && parts.length > 0) {
            double lift = liftFor(getYRot(), dx, dz);
            if (Double.isNaN(lift)) {
                speed *= -0.1;
                dx = dz = 0;
            } else if (lift > 0 && (onGround() || lift <= 0.6)
                    && level().noCollision(this, getBoundingBox().move(0, lift + 0.01, 0))) {
                setPos(getX(), getY() + lift + 0.01, getZ());
            }
        }
        double vy = getDeltaMovement().y;
        vy = onGround() && vy < 0 ? -0.04 : (vy - 0.08) * 0.98;
        if (swim) {
            // buoyancy: the hull settles with the waterline at its draft, bobbing a little
            double sink = getFluidHeight(net.minecraft.tags.FluidTags.WATER) - type.draft;
            vy = (getDeltaMovement().y + Mth.clamp(sink * 0.06, -0.03, 0.04)) * 0.85;
        } else if (isInWater()) vy = Math.max(vy, -0.05) + 0.01;
        setDeltaMovement(dx, vy, dz);
        move(MoverType.SELF, getDeltaMovement());
        if (horizontalCollision) {
            double moved = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getZ() - zo));
            if (moved < Math.abs(speed) * 0.5) {
                // hit a wall: the side that simulates the vehicle knows best how hard
                double impact = Math.abs(speed) - moved;
                // a boat running onto the beach slides up on its flat bottom: only a fast boat gets hurt
                if (impact > (type.boat ? 0.45 : 0.3)) {
                    if (level().isClientSide) net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                            new de.modernarms.network.VehicleActionPayload(de.modernarms.network.VehicleActionPayload.Action.CRASH, true, (float) impact));
                    else crash((float) impact);
                }
                speed *= 0.4;
            }
        }
    }

    /** Emplacements just sit where they were put down (and drop if the ground goes). */
    private void settle() {
        speed = 0;
        double vy = getDeltaMovement().y;
        vy = onGround() && vy < 0 ? -0.04 : (vy - 0.08) * 0.98;
        if (isInWater()) vy = Math.max(vy, -0.05);
        setDeltaMovement(0, vy, 0);
        move(MoverType.SELF, getDeltaMovement());
    }

    private static double approach(double v, double target, double step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    /** Rotor spins up while the engine runs and winds down slowly afterwards (the airflow keeps it turning aloft). */
    private void tickRotor() {
        prevRotor = rotor;
        prevRotorAngle = rotorAngle;
        if (engineRunning()) rotor = Math.min(1f, rotor + (type.fixedWing ? 0.04f : type.handheld ? 0.08f : 0.01f));
        else rotor = Math.max(0f, rotor - (onGround() ? 0.006f : 0.0015f));
        rotorAngle += rotor * 37f;
        if (rotorAngle > 360f) {
            rotorAngle -= 360f;
            prevRotorAngle -= 360f;
        }
    }

    /** Aircraft movement (see {@link Flight}): run by whoever simulates the vehicle, like {@link #drive()}. */
    private void fly() {
        boolean power = engineRunning();
        LivingEntity flyer = type.remote ? operator() : getControllingPassenger();
        Flight.Input in = flyer == null ? Flight.Input.NONE
                : new Flight.Input(inputForward, type.handheld ? 0f : inputSteer, inputBrake, inputDown);
        // a quadcopter left without its pilot comes down gently and lands
        if (type.handheld && flyer == null && !onGround()) in = new Flight.Input(0, 0, false, true);
        // flaring an autorotation costs rotor speed
        if (!power && in.up() && !onGround() && rotor > 0.3f) rotor = Math.max(0.3f, rotor - 0.012f);
        setYRot(getYRot() + Flight.turnRate(type.turnRate, in, power, rotor, onGround(), measuredSpeed / maxSpeed()));
        // rockets fire along the nose: with them selected the aircraft swings its nose after the pilot's view
        VehicleWeapon pilotsWeapon = driverWeapon();
        if (pilotsWeapon != null && pilotsWeapon.fixedForward() && in.turn() == 0 && Flight.lift(power, rotor) && !onGround()
                && getControllingPassenger() instanceof Player pilot) {
            float diff = Mth.wrapDegrees(pilot.getYRot() - getYRot());
            float max = type.turnRate * 0.7f;
            setYRot(getYRot() + Mth.clamp(diff * 0.2f, -max, max));
        }
        if (type.handheld && flyer instanceof Player pilot && Flight.lift(power, rotor) && !onGround()) {
            // a quadcopter points where its pilot looks
            float diff = Mth.wrapDegrees(pilot.getYRot() - getYRot());
            setYRot(getYRot() + Mth.clamp(diff * 0.35f, -type.turnRate, type.turnRate));
        }
        Vec3 vel = Flight.step(getDeltaMovement(), getYRot(), in, power, rotor, maxSpeed(), accel(), onGround());
        if (type.handheld && flyer != null && Flight.lift(power, rotor) && !onGround()) {
            // the flight controller brakes by itself: let go of the keys and it stops and hovers
            Vec3 f = forward(getYRot());
            double vf = vel.x * f.x + vel.z * f.z;
            if (inputForward == 0) vel = vel.subtract(f.scale(vf * 0.12));
        }
        if (type.handheld && flyer != null && inputSteer != 0 && Flight.lift(power, rotor) && !onGround()) {
            // A/D slide it sideways
            Vec3 f = forward(getYRot());
            vel = vel.add(new Vec3(-f.z, 0, f.x).scale(-inputSteer * accel() * 1.2));
        }
        if (isInWater()) vel = new Vec3(vel.x * 0.9, Math.max(vel.y, -0.05) + 0.01, vel.z * 0.9);
        speed = vel.dot(forward(getYRot()));
        airMove(vel);
    }

    /** Moves an aircraft, its nose and tail boxes included; hitting something hard enough damages it. */
    private void airMove(Vec3 vel) {
        // the boxes over nose and tail must not go through blocks either: they cut the move short like the main box
        Vec3 want = vel;
        for (VehiclePart p : parts) {
            AABB box = partBox(p, getYRot(), 0, 0, 0);
            if (!partFree(box.move(0, 0.02, 0))) continue; // already stuck in something: don't lock the aircraft in place
            vel = Entity.collideBoundingBox(this, vel, box, level(), List.of());
        }
        boolean partLanded = want.y < 0 && vel.y > want.y + 1e-7;
        boolean partBlocked = Math.abs(vel.x - want.x) > 1e-7 || Math.abs(vel.z - want.z) > 1e-7;
        double fallSpeed = want.y;
        setDeltaMovement(vel);
        move(MoverType.SELF, vel);
        if (partLanded) {
            setOnGround(true);
            verticalCollision = verticalCollisionBelow = true;
        }
        if (partBlocked) horizontalCollision = true;
        vel = want;
        if (horizontalCollision || verticalCollision) {
            double moved = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getZ() - zo));
            double impact = Math.max(Math.hypot(vel.x, vel.z) - moved, verticalCollisionBelow ? -fallSpeed - 0.25 : 0);
            if (impact > 0.3) {
                if (level().isClientSide) net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new de.modernarms.network.VehicleActionPayload(de.modernarms.network.VehicleActionPayload.Action.CRASH, true, (float) impact));
                else crash((float) impact);
            }
            if (horizontalCollision) setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
            if (verticalCollision) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
        }
    }

    // ------------------------------------------------------------------ fixed wing

    /** Fixed wing: the throttle lever (0..1), moved with W/S and left where it is. */
    public float throttle;
    /** Jet pilot holds the free-look key: the jet does not follow the view (set by the client that flies it). */
    public boolean freeLook;

    /** Airspeed under which the wings stop carrying the aircraft (blocks per tick). */
    public double stallSpeed() {
        return maxSpeed() * FixedWing.STALL;
    }

    /** Aeroplane flight (see {@link FixedWing}): run by whoever simulates the aircraft, like {@link #drive()}. */
    private void glide() {
        boolean power = engineRunning();
        boolean flown = type.remote ? operator() != null : getControllingPassenger() != null;
        if (flown) throttle = Mth.clamp(throttle + inputForward * FixedWing.THROTTLE_RATE, 0f, 1f);
        else if (type.jet() && !autopilot()) throttle = Math.max(0f, throttle - 0.02f); // nobody at the controls: the engines wind down
        float steer = inputSteer;
        float stick = !Float.isNaN(aiStick) && aiDriver() != null ? aiStick : inputBrake ? 1f : inputDown ? -1f : 0f;
        boolean air = !onGround();
        // the gunship's autopilot: a steady left-hand circle at the height it had, the pilot free to look and shoot
        boolean autoOrbit = autopilot() && air;
        if (autoOrbit) {
            // a tight pylon turn: some 80 blocks across at cruising speed, the target in view out of the left side
            if (steer == 0) steer = 0.8f;
            if (stick == 0) stick = Mth.clamp((float) -getDeltaMovement().y * 12f, -1f, 1f);
        }
        // a jet follows the pilot's view unless the keys fly it (A/D bank, space / sprint climb and dive)
        if (type.jet() && flown && !freeLook && !autoOrbit && getControllingPassenger() instanceof Player pilot) {
            float[] aim = FixedWing.aim(getYRot(), pilot.getYRot(), pilot.getXRot());
            if (steer == 0) steer = aim[0];
            if (stick == 0 && air) stick = aim[1];
        }
        // a drone without input circles (orbit mode, or always once its link is gone) and comes back when it strays
        if (type.remote && air && steer == 0 && (orbiting() || !flown)) steer = FixedWing.ORBIT_STEER;
        if (type.remote && terminal != null) {
            double dist = Math.hypot(terminal.getX() + 0.5 - getX(), terminal.getZ() + 0.5 - getZ());
            if (dist > LINK_RANGE && air) {
                float home = (float) Math.toDegrees(Math.atan2(-(terminal.getX() + 0.5 - getX()), terminal.getZ() + 0.5 - getZ()));
                steer = Mth.clamp(-Mth.wrapDegrees(home - getYRot()) / 20f, -1f, 1f);
            }
        }
        FixedWing.State st = FixedWing.step(new FixedWing.State(speed, getDeltaMovement().y),
                new FixedWing.Input(throttle, steer, stick, inputForward < 0 && throttle <= 0),
                power, air, maxSpeed(), accel(), type.brake);
        setYRot(getYRot() + FixedWing.turnRate(type.turnRate, steer, st.speed(), stallSpeed(), air));
        speed = st.speed();
        Vec3 fwd = forward(getYRot());
        airMove(new Vec3(fwd.x * speed, st.vy(), fwd.z * speed));
        if (horizontalCollision) speed *= 0.3;
    }

    /** A jet's landing gear is out: on the ground, or low and slow enough to be landing (client: the model). */
    public boolean gearDown() {
        return onGround() || altitude < 7 || (altitude < 14 && measuredSpeed < maxSpeed() * 0.6);
    }

    /** Server: the pilot's throttle lever, reported by the client that flies the jet. */
    public void reportThrottle(float lever) {
        if (type.jet() && Float.isFinite(lever)) throttle = Mth.clamp(lever, 0f, 1f);
    }

    /** Puts an aeroplane in the air at this airspeed and throttle (spawning it in flight). */
    public void launch(double airspeed, float lever) {
        speed = airspeed;
        throttle = lever;
        rotor = prevRotor = 1f;
        Vec3 f = forward(getYRot());
        setDeltaMovement(f.x * airspeed, 0, f.z * airspeed);
    }

    /** Switches the drone autopilot's circling on or off. */
    public void setOrbit(boolean on) {
        entityData.set(ORBIT, on);
    }

    /** Drone autopilot: circling over the area. */
    public boolean orbiting() {
        return entityData.get(ORBIT);
    }

    private void toggleOrbit(Player p) {
        boolean on = !orbiting();
        entityData.set(ORBIT, on);
        p.displayClientMessage(Component.translatable(on ? "message.modernarms.drone.orbit.on" : "message.modernarms.drone.orbit.off"), true);
    }

    // ------------------------------------------------------------------ remote control (drone terminal)

    /** Beyond this distance from its terminal the drone turns back by itself; beyond {@link #LINK_LOST} the link breaks. */
    public static final double LINK_RANGE = 1500, LINK_LOST = 1600;
    /** The same for a quadcopter flown with a handheld controller (counted from where its pilot stands). */
    public static final double FPV_RANGE = 450, FPV_LOST = 500;

    public double linkRange() {
        return type.handheld ? FPV_RANGE : LINK_RANGE;
    }

    /** How far the operator may stand from the terminal. */
    public static final double TERMINAL_REACH = 4.5;
    /** The terminal the drone is linked to. */
    public BlockPos terminal;
    /** Where the operator stood when they took over. */
    private Vec3 standing;
    /**
     * Drones being flown, by operator: one map per side. Entities compare by their id, and in single player the
     * client's player has the same id as the server's - a shared map had each side overwrite the other's entry every
     * tick, so the server kept losing the drone and re-sent the whole view round it again and again.
     */
    private static final java.util.Map<Entity, VehicleEntity> OPERATED_SERVER = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>()),
            OPERATED_CLIENT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static java.util.Map<Entity, VehicleEntity> operated(Entity e) {
        return e.level().isClientSide ? OPERATED_CLIENT : OPERATED_SERVER;
    }
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> DRONE_TICKET =
            net.minecraft.server.level.TicketType.create("modernarms_drone", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong), 60);
    /** The land in the operator's view: loaded and sent, but not ticking (only the simulation distance ticks). */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> DRONE_VIEW_TICKET =
            net.minecraft.server.level.TicketType.create("modernarms_drone_view", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong), 40);
    /** The land the drone is about to fly over, generated ahead of time. */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> DRONE_AHEAD_TICKET =
            net.minecraft.server.level.TicketType.create("modernarms_drone_ahead", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong), 60);
    /** Ticks of flight the land ahead is loaded for, and how wide round that point (chunks). */
    private static final int AHEAD_TICKS = 60, AHEAD_RADIUS = 4;
    private net.minecraft.world.level.ChunkPos ticketChunk;
    private Vec3 aheadFrom;

    /**
     * Server: keeps the land round a drone in the air loaded. Flown, the operator's whole view is loaded and sent, the
     * part a player there would simulate ticks, and the land ahead along the flight path is generated before the
     * drone gets there. Tickets are renewed as soon as the drone crosses into another chunk.
     */
    private void keepLandLoaded(ServerLevel sl) {
        var cp = chunkPosition();
        boolean flown = operator() != null;
        if (tickCount % 10 == 0) {
            if (flown && aheadFrom != null) {
                Vec3 v = position().subtract(aheadFrom).scale(AHEAD_TICKS / 10.0);
                double len = Math.min(v.horizontalDistance(), 16 * 12);
                if (len > 16) {
                    Vec3 at = position().add(new Vec3(v.x, 0, v.z).normalize().scale(len));
                    var ac = new net.minecraft.world.level.ChunkPos(BlockPos.containing(at));
                    sl.getChunkSource().chunkMap.getDistanceManager().addTicket(DRONE_AHEAD_TICKET, ac,
                            net.minecraft.server.level.ChunkLevel.byStatus(net.minecraft.server.level.FullChunkStatus.FULL) - AHEAD_RADIUS, ac);
                }
            }
            aheadFrom = position();
        }
        if (cp.equals(ticketChunk) && tickCount % 20 != 0) return;
        ticketChunk = cp;
        var cache = sl.getChunkSource();
        if (!flown) {
            cache.addRegionTicket(DRONE_TICKET, cp, 2, cp);
            return;
        }
        var players = sl.getServer().getPlayerList();
        // as far as the operator sees (their own setting, capped by the server's), and ticking as far as a player there would
        int view = Mth.clamp(Math.min(players.getViewDistance(), operator() instanceof ServerPlayer sp ? sp.clientInformation().viewDistance() : 32), 2, 12);
        int sim = Mth.clamp(players.getSimulationDistance(), 2, view);
        // block-ticking level (32) out to the view distance: what a client is sent; no ticking from this ticket
        cache.chunkMap.getDistanceManager().addTicket(DRONE_VIEW_TICKET, cp,
                net.minecraft.server.level.ChunkLevel.byStatus(net.minecraft.server.level.FullChunkStatus.BLOCK_TICKING) - view, cp);
        // entity-ticking level (31) out to the simulation distance, like a player's own
        cache.addRegionTicket(DRONE_TICKET, cp, sim + 2, cp);
    }

    /** The player flying this drone, or null. */
    public Player operator() {
        int id = entityData.get(OPERATOR);
        return id >= 0 && level().getEntity(id) instanceof Player p && p.isAlive() ? p : null;
    }

    /** The drone this entity flies from a terminal, or null. */
    public static VehicleEntity droneOf(Entity e) {
        if (e == null) return null;
        VehicleEntity d = operated(e).get(e);
        if (d == null || d.isRemoved() || d.operator() != e) return null;
        return d;
    }

    /** Where the drone's camera looks from (the operator's view and the laser come from here). */
    public Vec3 cameraPos() {
        return getEyePosition();
    }

    /** Server: the player at the terminal (or, with no terminal, holding the controller) takes over the drone. */
    public void connect(ServerPlayer p, @Nullable BlockPos term) {
        VehicleEntity old = droneOf(p);
        if (old != null && old != this) old.disconnect("exit");
        terminal = term == null ? null : term.immutable();
        standing = p.position();
        entityData.set(OPERATOR, p.getId());
        operated(p).put(p, this);
        inputForward = inputSteer = 0;
        inputBrake = inputDown = false;
        de.modernarms.network.ModNetwork.sendTo(p, new de.modernarms.network.DroneLinkPayload(getId()));
        p.displayClientMessage(Component.translatable("message.modernarms.drone.connected"), true);
        if (term != null) level().playSound(null, term, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.4f, 1.8f);
        else p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, 1.6f);
    }

    /** Server: the link breaks (reason: a message key suffix); the drone flies on by itself. */
    public void disconnect(String reason) {
        Player p = operator();
        entityData.set(OPERATOR, -1);
        firing = false;
        inputForward = inputSteer = 0;
        inputBrake = inputDown = false;
        if (p == null) return;
        operated(p).remove(p);
        viewHome(p);
        dropSightVision(p);
        if (p instanceof ServerPlayer sp) de.modernarms.network.ModNetwork.sendTo(sp, new de.modernarms.network.DroneLinkPayload(-1));
        p.displayClientMessage(Component.translatable("message.modernarms.drone." + reason), true);
        if (terminal != null) level().playSound(null, terminal, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.4f, 1.8f);
    }

    /** Server: what the operator's keys say (sent every tick by their client). */
    public void remoteInput(float forward, float steer, boolean up, boolean down) {
        inputForward = Mth.clamp(forward, -1f, 1f);
        inputSteer = Mth.clamp(steer, -1f, 1f);
        inputBrake = up;
        inputDown = down;
    }

    /** Server: keeps the link honest and the drone's chunk ticking. */
    private void tickRemote() {
        entityData.set(TERMINAL, java.util.Optional.ofNullable(terminal));
        Player p = operator();
        if (entityData.get(OPERATOR) >= 0 && p == null) disconnect("lost");
        if (p != null) {
            operated(p).put(p, this);
            // the operator stands still at the terminal (their client may not even have the ground under them now)
            if (standing != null && p instanceof ServerPlayer sp && sp.position().distanceToSqr(standing) > 0.25) {
                sp.teleportTo(standing.x, standing.y, standing.z);
                sp.setDeltaMovement(Vec3.ZERO);
            }
            p.fallDistance = 0;
            String broken = null;
            if (p.level() != level()) broken = "lost";
            else if (type.handheld) {
                if (!FpvControllerItem.holds(p)) broken = "controller";
                else if (p.hurtTime > 0) broken = "hurt";
                else if (standing != null && Math.hypot(standing.x - getX(), standing.z - getZ()) > FPV_LOST) broken = "fpv_range";
            }
            else if (terminal == null || !level().getBlockState(terminal).is(de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get())) broken = "terminal";
            else if (p.distanceToSqr(Vec3.atCenterOf(terminal)) > TERMINAL_REACH * TERMINAL_REACH) broken = "left";
            else if (p.hurtTime > 0) broken = "hurt";
            else if (Math.hypot(terminal.getX() + 0.5 - getX(), terminal.getZ() + 0.5 - getZ()) > LINK_LOST) broken = "range";
            if (broken != null) disconnect(broken);
            else if (thermalOn() && p instanceof ServerPlayer sp && tickCount % 10 == 0) thermalSight(sp, 160, cameraPos());
        }
        if ((operator() != null || !onGround()) && level() instanceof ServerLevel sl) keepLandLoaded(sl);
        if (operator() instanceof ServerPlayer sp && level() instanceof ServerLevel sl) {
            // the chunks and entities the operator is sent follow the drone (see DroneView)
            ((de.modernarms.mixin.ChunkMapAccessor) sl.getChunkSource().chunkMap).modernarms$updateChunkTracking(sp);
            if (tickCount % 10 == 0) sl.getChunkSource().move(sp);
        }
    }

    // ------------------------------------------------------------------ FPV reconnaissance

    /** The player a quadcopter is paired with (their controller flies it). */
    public java.util.UUID fpvPilot;
    /** How far the FPV camera marks and scans, and the radius of a scan round the point it looks at. */
    public static final double FPV_SIGHT = 320, SCAN_RADIUS = 32;

    /** What the FPV camera looks at: the operator's view from the drone. */
    private net.minecraft.world.phys.BlockHitResult reconHit(ServerPlayer sp) {
        Vec3 eye = cameraPos();
        return level().clip(new ClipContext(eye, eye.add(sp.getLookAngle().scale(FPV_SIGHT)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
    }

    /** Marks what the camera looks at (like binoculars) and makes it the operator's map target. */
    private void markFromDrone(ServerPlayer sp) {
        Vec3 point = de.modernarms.gear.GearEvents.markFrom(sp, cameraPos(), sp.getLookAngle(), FPV_SIGHT);
        if (point == null) return;
        BlockPos at = BlockPos.containing(point);
        de.modernarms.map.MapIntel.setTarget(sp, at);
        sp.displayClientMessage(Component.translatable("message.modernarms.fpv.map_target", at.getX(), at.getZ()), false);
    }

    /**
     * Scans the ground round the point the camera looks at: every hostile the drone can see from where it is lights
     * up for 30 s (and so shows on the map), and the operator gets a count. A base nearby reports its garrison.
     */
    private void scanArea(ServerPlayer sp) {
        var hit = reconHit(sp);
        if (hit.getType() == HitResult.Type.MISS) {
            sp.displayClientMessage(Component.translatable("message.modernarms.fpv.scan_nothing"), true);
            return;
        }
        Vec3 c = hit.getLocation(), eye = cameraPos();
        int troops = 0, monsters = 0, vehicles = 0, guns = 0;
        for (Entity e : level().getEntities(this, new AABB(c, c).inflate(SCAN_RADIUS, 24, SCAN_RADIUS), Entity::isAlive)) {
            if (Math.hypot(e.getX() - c.x, e.getZ() - c.z) > SCAN_RADIUS) continue;
            boolean merc = e instanceof de.modernarms.entity.MercenaryEntity;
            boolean monster = !merc && e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof LivingEntity;
            boolean enemyVehicle = e instanceof VehicleEntity v && v.hostile() && !v.hidden();
            if (!merc && !monster && !enemyVehicle) continue;
            if (!inSight(eye, e)) continue;
            if (e instanceof VehicleEntity v) {
                v.spot(de.modernarms.gear.GearEvents.MARK_TICKS);
                if (v.type.emplacement) guns++;
                else vehicles++;
            } else {
                ((LivingEntity) e).addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING,
                        de.modernarms.gear.GearEvents.MARK_TICKS, 0, false, false, false));
                if (merc) troops++;
                else monsters++;
            }
        }
        lastScan = new int[]{troops, vehicles, guns, monsters};
        sp.displayClientMessage(Component.translatable("message.modernarms.fpv.scan", troops, vehicles, guns, monsters,
                Math.round(c.distanceTo(eye))), false);
        if (level() instanceof ServerLevel sl) {
            for (BlockPos base : de.modernarms.map.MapIntel.basesNear(sl, BlockPos.containing(c), 64)) {
                if (sl.isLoaded(base) && sl.getBlockEntity(base) instanceof de.modernarms.base.BaseCommandBlockEntity be)
                    sp.displayClientMessage(Component.translatable("message.modernarms.fpv.scan_base",
                            Math.round(Math.hypot(base.getX() - c.x, base.getZ() - c.z)), be.status(sl)), false);
            }
        }
        sp.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.6f, 2f);
    }

    /** Result of the last scan (troops, vehicles, emplacements, monsters), for tests. */
    public int[] lastScan;

    /** The drone's camera sees some part of the entity (head or middle) past the blocks in between. */
    private boolean inSight(Vec3 eye, Entity e) {
        for (Vec3 to : new Vec3[]{e.getEyePosition(), e.getBoundingBox().getCenter()}) {
            if (level().clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS)
                return true;
        }
        return false;
    }

    /** After the link ends: the operator's view goes back to where they stand. */
    private static void viewHome(Player p) {
        if (p instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            ((de.modernarms.mixin.ChunkMapAccessor) sl.getChunkSource().chunkMap).modernarms$updateChunkTracking(sp);
            sl.getChunkSource().move(sp);
        }
    }


    /** Fixed forward-firing weapons: the direction they fire in for this view, within a small cone around the nose. */
    public Vec3 fixedAim(float viewYaw, float viewPitch) {
        float[] a = fixedAimAngles(viewYaw, viewPitch);
        return Vec3.directionFromRotation(a[1], a[0]);
    }

    /** {yaw, pitch} of {@link #fixedAim}. */
    public float[] fixedAimAngles(float viewYaw, float viewPitch) {
        float dy = Mth.clamp(Mth.wrapDegrees(viewYaw - getYRot()), -FIXED_YAW, FIXED_YAW);
        return new float[]{getYRot() + dy, Mth.clamp(viewPitch, -FIXED_UP, FIXED_DOWN)};
    }

    /** Aircraft on the ground (or within a block of it): the crew can get out. */
    public boolean landed() {
        if (onGround()) return true;
        Vec3 c = position();
        HitResult hit = level().clip(new ClipContext(c.add(0, 0.2, 0), c.add(0, -1.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        return hit.getType() != HitResult.Type.MISS;
    }

    private void updateTurret() {
        if (!turretInit) {
            // a client learns about the vehicle without its turret angle: start aligned with the hull
            turretInit = true;
            if (level().isClientSide) turretYaw = turretRest();
            yRotO = getYRot();
            if (gunPitch == 0) gunPitch = restPitch();
        }
        prevTurretYaw = turretYaw;
        prevGunPitch = gunPitch;
        Entity d = gunner();
        boolean auto = d == null && sentryActive();
        if (d == null && !auto) {
            // unmanned: the turret settles back to the front so every client ends up showing the same thing
            turretYaw = Mth.approachDegrees(turretYaw + getYRot() - yRotO, turretRest(), type.traverse * 0.25f);
            gunPitch = (float) approach(gunPitch, restPitch(), type.elevationSpeed);
            return;
        }
        float wantYaw = auto ? entityData.get(SENTRY_YAW) : d.getYRot();
        float target = Mth.clamp(auto ? entityData.get(SENTRY_PITCH) : d.getXRot(), -type.maxElevation, type.maxDepression);
        if (auto) {
            // the base defence's fire control: straight onto the bearing and elevation it computed
        } else if (currentWeapon().artillery()) {
            if (!level().isClientSide) {
                fireControl(d);
                entityData.set(AIM_STATE, aimState.ordinal());
                entityData.set(AIM_DIST, (float) aimDistance);
                entityData.set(AIM_SOL, (float) solution);
                entityData.set(AIM_DY, (float) aimHeight);
                entityData.set(AIM_YAW, aimBearing);
            } else {
                aimState = AimState.values()[Mth.clamp(entityData.get(AIM_STATE), 0, AimState.values().length - 1)];
                aimDistance = entityData.get(AIM_DIST);
                solution = entityData.get(AIM_SOL);
                aimHeight = entityData.get(AIM_DY);
                aimBearing = entityData.get(AIM_YAW);
            }
            if (aimState != AimState.NONE) {
                wantYaw = aimBearing;
                target = -(float) solution;
            }
            // over the cab the rockets need a few degrees more to clear the roof
            if (type.cabClearance && Math.abs(Mth.wrapDegrees(turretYaw - getYRot())) < CAB_SECTOR)
                target = Math.min(target, -(float) CAB_CLEARANCE);
            target = Mth.clamp(target, -type.maxElevation, type.maxDepression);
        } else if (currentWeapon().ballistic()) {
            if (!level().isClientSide) {
                missileControl(d);
                entityData.set(AIM_STATE, aimState.ordinal());
                entityData.set(AIM_DIST, (float) aimDistance);
                entityData.set(AIM_SOL, (float) solution);
                entityData.set(AIM_DY, (float) aimHeight);
                entityData.set(AIM_YAW, aimBearing);
            } else {
                aimState = AimState.values()[Mth.clamp(entityData.get(AIM_STATE), 0, AimState.values().length - 1)];
                aimDistance = entityData.get(AIM_DIST);
                solution = entityData.get(AIM_SOL);
                aimHeight = entityData.get(AIM_DY);
                aimBearing = entityData.get(AIM_YAW);
            }
            // the container does not traverse: it stands up once the truck has stopped with a target set
            wantYaw = getYRot();
            target = -(float) solution;
        }
        if (type.doorGuns) {
            // each door gun covers its own side: looking across to the other door takes up the other gun
            float want = Mth.wrapDegrees(wantYaw - getYRot()), cur = Mth.wrapDegrees(turretYaw - getYRot());
            int side = cur < 0 ? -1 : 1;
            if (Math.abs(want) >= DOOR_MIN && Math.signum(want) != side) {
                side = -side;
                cur = side * Mth.clamp(Math.abs(want), DOOR_MIN, DOOR_MAX);
                prevTurretYaw = getYRot() + cur;
            }
            float goal = side * Mth.clamp(want * side, DOOR_MIN, DOOR_MAX);
            turretYaw = getYRot() + Mth.approach(cur, goal, type.traverse);
        } else turretYaw = Mth.approachDegrees(turretYaw, wantYaw, type.traverse);
        if (type.traverseLimit > 0) {
            float centre = getYRot() + (type.sideGuns ? -90f : type.rearGun ? 180f : 0f);
            turretYaw = centre + Mth.clamp(Mth.wrapDegrees(turretYaw - centre), -type.traverseLimit, type.traverseLimit);
        }
        gunPitch = (float) approach(gunPitch, target, type.elevationSpeed);
    }

    /** Where the turret faces with nobody on it: ahead, or back for a ramp gun. */
    private float turretRest() {
        if (type.doorGuns) return getYRot() + doorSide() * (DOOR_MIN + 10f); // swung forward against the door frame
        return getYRot() + (type.rearGun ? 180f : 0f);
    }

    /** Where the gun points with nobody on it (level, or the mortar's lowest setting). */
    private float restPitch() {
        return Mth.clamp(0f, -type.maxElevation, type.maxDepression);
    }

    /** Ballistics of the indirect-fire weapon this vehicle carries. */
    public Artillery.Profile ballistics() {
        return Artillery.of(currentWeapon());
    }

    /** Elevation of the current firing solution (degrees, positive = up). */
    public double solution;
    /** Bearings (either side of the nose) over the cab, and the elevation the rockets need to clear its roof. */
    private static final float CAB_SECTOR = 40f;
    private static final double CAB_CLEARANCE = 9.0;
    /** Height of the aim point relative to the pod (for the flight time on the HUD). */
    public double aimHeight;

    /**
     * Finds the ground under the driver's crosshair and the elevation that drops the rockets on it. The rockets start
     * at the muzzle, so the solution is refined once for where the muzzle ends up at that elevation.
     */
    private void fireControl(Entity d) {
        if (designated != null) {
            aimPoint = designated;
        } else if (tickCount % 2 == 0 || aimPoint == null) {
            Vec3 eye = d.getEyePosition();
            var hit = level().clip(new ClipContext(eye, eye.add(d.getLookAngle().scale(320)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, d));
            aimPoint = hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
        }
        if (aimPoint == null) {
            aimState = AimState.NONE;
            aimDistance = 0;
            return;
        }
        Vec3 pivot = worldPoint(type.turretRing).add(0, type.gunPivot.y - type.turretRing.y, 0);
        double dist = Math.hypot(aimPoint.x - pivot.x, aimPoint.z - pivot.z);
        double dy = aimPoint.y - pivot.y;
        aimDistance = dist;
        aimHeight = dy;
        float bearing = (float) Math.toDegrees(Math.atan2(-(aimPoint.x - pivot.x), aimPoint.z - pivot.z));
        aimBearing = bearing;
        Artillery.Profile b = ballistics();
        double min = type.cabClearance && Math.abs(Mth.wrapDegrees(bearing - getYRot())) < CAB_SECTOR
                ? CAB_CLEARANCE : b.minElevation();
        double e = b.highArc() ? b.maxElevation() : min;
        for (int i = 0; i < 2; i++) {
            double r = Math.toRadians(e);
            double s = b.solve(dist - type.muzzle * Math.cos(r), dy - type.muzzle * Math.sin(r), min);
            if (Double.isNaN(s)) {
                aimState = AimState.OUT_OF_RANGE;
                solution = b.longestElevation();
                return;
            }
            e = s;
        }
        solution = e;
        double r = Math.toRadians(e);
        aimState = b.tooClose(dist - type.muzzle * Math.cos(r), dy - type.muzzle * Math.sin(r), min) ? AimState.TOO_CLOSE : AimState.OK;
    }

    /**
     * Tactical missile fire control: the target is the point picked on the map (or, close by, the ground under the
     * crosshair). Within range and with the truck standing still the container is raised upright ({@link #solution}
     * 90 degrees); driving off lowers it again.
     */
    private void missileControl(Entity d) {
        if (designated == null && d instanceof ServerPlayer sp && tickCount % 10 == 0) {
            // a target already marked on the gunner's map is taken over when he gets in
            BlockPos t = de.modernarms.map.MapIntel.target(sp);
            if (t != null && Math.hypot(t.getX() + 0.5 - getX(), t.getZ() + 0.5 - getZ()) <= mapRange()) designate(Vec3.atBottomCenterOf(t));
        }
        if (designated != null) {
            aimPoint = designated;
        } else if (tickCount % 2 == 0 || aimPoint == null) {
            Vec3 eye = d.getEyePosition();
            var hit = level().clip(new ClipContext(eye, eye.add(d.getLookAngle().scale(320)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, d));
            aimPoint = hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
        }
        if (aimPoint == null) {
            aimState = AimState.NONE;
            aimDistance = 0;
            solution = 0;
            return;
        }
        Vec3 base = worldPoint(type.turretRing);
        double dist = Math.hypot(aimPoint.x - base.x, aimPoint.z - base.z);
        aimDistance = dist;
        aimHeight = aimPoint.y - base.y;
        aimBearing = (float) Math.toDegrees(Math.atan2(-(aimPoint.x - base.x), aimPoint.z - base.z));
        aimState = dist > VehicleWeapon.BALLISTIC_MAX ? AimState.OUT_OF_RANGE
                : dist < VehicleWeapon.BALLISTIC_MIN ? AimState.TOO_CLOSE : AimState.OK;
        solution = aimState == AimState.OK && parked() ? 90 : 0;
    }

    /** Standing still (server): the launcher only goes up, and stays up, while the truck does not move. */
    public boolean parked() {
        return smoothSpeed < 0.03;
    }

    /** Radius of the circle a tactical missile lands in, at a given distance (halved by the fire control kit). */
    public double missileScatter(double distance) {
        double r = 6 + distance * 0.012;
        return hasKit("fire_control") ? r * 0.5 : r;
    }

    /** How far away a target picked on the map may be for the current weapon. */
    public double mapRange() {
        return currentWeapon().ballistic() ? VehicleWeapon.BALLISTIC_MAX : MAP_RANGE;
    }

    /** Pod elevation and traverse match the firing solution. */
    public boolean onTarget() {
        if (currentWeapon().ballistic()) return aimState == AimState.OK && gunPitch <= -89f;
        if (aimState != AimState.OK) return false;
        return Math.abs(Mth.wrapDegrees(turretYaw - aimBearing)) < 1.5f && Math.abs(gunPitch + solution) < 1.0;
    }

    // ------------------------------------------------------------------ client visuals

    private void clientTick() {
        prevWheelSpin = wheelSpin;
        prevSteer = steer;
        prevTiltPitch = tiltPitch;
        prevTiltRoll = tiltRoll;
        prevVisualY = visualY;
        prevTrackLeft = trackLeft;
        prevTrackRight = trackRight;
        prevRecoil = recoil;
        prevRamp = ramp;
        if (type.remote && operator() instanceof Player op) operated(op).put(op, this);
        if (type.fixedWing && !isControlledByLocalInstance()) throttle = entityData.get(THROTTLE);
        if (type.remote) terminal = entityData.get(TERMINAL).orElse(null);
        if (type.bowRamp || type.rearRamp) ramp = Mth.approach(ramp, rampDown() ? 1f : 0f, 0.06f);
        double fwdSpeed = isControlledByLocalInstance() ? speed
                : measuredSpeed * Math.signum(forward(getYRot()).dot(new Vec3(getX() - xo, 0, getZ() - zo)) + 1e-9);
        wheelSpin += (float) (fwdSpeed / type.wheelRadius * Mth.RAD_TO_DEG);
        if (type.tracked) {
            // turning on the spot runs the tracks in opposite directions (yaw grows when turning right)
            double turn = Mth.wrapDegrees(getYRot() - yRotO) * Mth.DEG_TO_RAD * type.halfTrack;
            trackLeft += (float) (fwdSpeed + turn);
            trackRight += (float) (fwdSpeed - turn);
        }
        // the barrel slams back and runs out again; a big gun rocks the whole hull
        recoil = Math.max(0f, recoil - (recoil > 0.5f ? 0.12f : 0.07f));
        if (recoilKick > 0) {
            tiltPitch += recoilKick;
            recoilKick = 0;
        }
        float steerTarget = isControlledByLocalInstance() ? -inputSteer * 28f : Mth.clamp((getYRot() - yRotO) * 6f, -28f, 28f);
        steer += (steerTarget - steer) * 0.35f;
        if (type.fixedWing) {
            fixedWingVisuals(fwdSpeed);
            return;
        }
        if (type.aircraft) {
            aircraftVisuals(fwdSpeed);
            return;
        }
        // smooth out the step-ups so the hull and the camera glide over block edges
        if (!visualInit || Math.abs(getY() - visualY) > 2.5) {
            visualY = prevVisualY = getY();
            visualInit = true;
        } else {
            visualY += (getY() - visualY) * 0.35;
        }
        // tilt from the ground under the wheels (afloat: rolling gently on the water, bow up when under way)
        float tp, tr;
        if (swimming()) {
            // a boat lifts its bow and planes, leans into the turn; an amphibian just wallows
            double share = fwdSpeed / waterSpeed();
            tp = (float) (share * (type.boat ? 6.0 : 3.5)) + Mth.sin(tickCount * 0.11f) * (type.boat ? 0.6f : 0.8f);
            tr = Mth.sin(tickCount * 0.07f + 1f) * 1.2f;
            if (type.boat) tr += Mth.clamp(Mth.wrapDegrees(getYRot() - yRotO) * 2.5f, -9f, 9f) * (float) Mth.clamp(share * 2, 0, 1);
            if (type.boat && share > 0.4) {
                // spray off the bow and a white wake behind the stern
                for (int i = 0; i < 2; i++) {
                    double side = random.nextBoolean() ? -1 : 1;
                    Vec3 sp = worldPoint(new Vec3(side * type.width * 0.4, type.draft, type.length * 0.32));
                    Vec3 out = rotate(new Vec3(side * 0.18, 0.12, 0), getYRot());
                    level().addParticle(ParticleTypes.SPLASH, sp.x, sp.y + 0.15, sp.z, out.x, out.y, out.z);
                }
                Vec3 st = worldPoint(new Vec3((random.nextDouble() - 0.5) * type.width * 0.6, type.draft, -type.length / 2 - 0.3));
                level().addParticle(ParticleTypes.CLOUD, st.x, st.y + 0.1, st.z, 0, 0.01, 0);
            }
            if (Math.abs(fwdSpeed) > 0.03) {
                Vec3 bow = worldPoint(new Vec3((random.nextDouble() - 0.5) * type.width, type.draft, type.length / 2));
                level().addParticle(ParticleTypes.SPLASH, bow.x, bow.y + 0.1, bow.z, 0, 0.1, 0);
                Vec3 wake = worldPoint(new Vec3((random.nextBoolean() ? -1 : 1) * type.width * 0.45, type.draft, -type.length / 2));
                level().addParticle(ParticleTypes.BUBBLE_POP, wake.x, wake.y + 0.05, wake.z, 0, 0.02, 0);
            }
        } else {
            double hf = groundAt(0, type.axle), hb = groundAt(0, -type.axle);
            double hl = groundAt(-type.halfTrack, 0), hr = groundAt(type.halfTrack, 0);
            tp = (float) Math.toDegrees(Math.atan2(hf - hb, type.axle * 2));
            tr = (float) Math.toDegrees(Math.atan2(hl - hr, type.halfTrack * 2));
        }
        tiltPitch += (Mth.clamp(tp, -32f, 32f) - tiltPitch) * 0.3f;
        tiltRoll += (Mth.clamp(tr, -28f, 28f) - tiltRoll) * 0.3f;
        // exhaust and damage smoke
        if (engineRunning() && tickCount % (hasKit("power_pack") ? 2 : 3) == 0) {
            Vec3 ex = worldPoint(exhaust());
            boolean hard = Math.abs(inputForward) > 0 && isControlledByLocalInstance();
            level().addParticle(hard ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, ex.x, ex.y, ex.z, 0, 0.03, 0);
        }
        float hp = getHealth() / maxHealth();
        if (hp < 0.5f && random.nextFloat() < (0.6f - hp)) {
            Vec3 eng = worldPoint(new Vec3(0, type.height * 0.7, type.length * 0.3));
            level().addParticle(hp < 0.25f ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, eng.x, eng.y, eng.z, 0, 0.06, 0);
            if (hp < 0.2f && random.nextFloat() < 0.2f) level().addParticle(ParticleTypes.FLAME, eng.x, eng.y, eng.z, 0, 0.02, 0);
        }
    }

    /** Aeroplanes: the nose follows the flight path, the wings bank into turns. */
    private void fixedWingVisuals(double fwdSpeed) {
        visualY = prevVisualY = getY();
        visualInit = true;
        double vy = getY() - yo;
        boolean ground = onGround();
        float pitch = ground ? 0f : (float) Math.toDegrees(Math.atan2(vy, Math.max(Math.abs(fwdSpeed), 0.15)));
        float turn = Mth.wrapDegrees(getYRot() - yRotO);
        float bank = type.jet() ? 65f : 40f;
        float roll = ground ? 0f : Mth.clamp(turn * 16f, -bank, bank);
        tiltPitch += (Mth.clamp(pitch, -35f, 35f) - tiltPitch) * 0.15f;
        tiltRoll += (roll - tiltRoll) * 0.12f;
        altitude = groundClearance();
        if (engineRunning() && type.jet()) {
            // hot exhaust trailing behind the nozzles, the afterburner's flame right behind them
            Vec3 e0 = exhaust();
            Vec3 vel = new Vec3(getX() - xo, getY() - yo, getZ() - zo);
            Vec3 back = forward(getYRot()).scale(-1);
            boolean burn = afterburning();
            for (int sg = (e0.x != 0 ? -1 : 1); sg <= 1; sg += 2) {
                Vec3 ex = worldPoint(new Vec3(e0.x * sg, e0.y, e0.z));
                int puffs = throttle > 0.6f ? 2 : 1;
                for (int i = 0; i < puffs; i++) {
                    Vec3 p = ex.add(back.scale(0.3 + random.nextDouble() * 0.4));
                    Vec3 v = vel.scale(0.9).add(back.scale(0.08 + 0.12 * throttle));
                    level().addParticle(de.modernarms.registry.ModParticles.EXHAUST.get(), p.x, p.y, p.z, v.x, v.y, v.z);
                }
                if (burn) {
                    for (int k = 0; k < 3; k++) {
                        Vec3 p = ex.add(back.scale(0.15 + k * 0.32));
                        Vec3 v = vel.add(back.scale(0.12));
                        level().addParticle(de.modernarms.registry.ModParticles.AFTERBURNER.get(), p.x, p.y, p.z, v.x, v.y, v.z);
                    }
                }
            }
            contrails(fwdSpeed);
        } else if (engineRunning() && tickCount % 4 == 0) {
            Vec3 ex = exhaust();
            ex = worldPoint(ex);
            level().addParticle(ParticleTypes.SMOKE, ex.x, ex.y, ex.z, 0, 0.01, 0);
        }
        float hp = getHealth() / maxHealth();
        if (hp < 0.5f && random.nextFloat() < (0.6f - hp)) {
            Vec3 eng = worldPoint(new Vec3(0, type.height * 0.6, -type.length * 0.3));
            level().addParticle(hp < 0.25f ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, eng.x, eng.y, eng.z, 0, 0.04, 0);
        }
    }

    /** Above this height a fast jet draws condensation trails behind its engines. */
    public static final double CONTRAIL_Y = 150;
    /** Bank angle beyond which a fast jet pulls vapour off its wingtips. */
    public static final float VAPOUR_BANK = 40f;
    /** Where each engine's (and each wingtip's) trail ended last tick, so the trail is drawn without gaps. */
    private final Vec3[] lastTrail = new Vec3[4];

    /**
     * Jets: white condensation trails behind the engines high up, laid out evenly along the path flown so they stay
     * unbroken at any speed and hang in the sky for a while; wisps of vapour off the wingtips in hard turns.
     */
    private void contrails(double fwdSpeed) {
        boolean fast = fwdSpeed > maxSpeed() * 0.45;
        boolean high = fast && getY() >= CONTRAIL_Y && throttle > 0.3f;
        boolean pulling = fast && Math.abs(tiltRoll) > VAPOUR_BANK;
        Vec3 e0 = type.exhaust == null ? new Vec3(0, type.height * 0.4, -type.length / 2) : type.exhaust;
        double tip = type.span / 2 * 0.95;
        Vec3[] design = {new Vec3(e0.x, e0.y, e0.z), new Vec3(-e0.x, e0.y, e0.z),
                new Vec3(tip, e0.y + 0.1, -type.length * 0.15), new Vec3(-tip, e0.y + 0.1, -type.length * 0.15)};
        for (int k = 0; k < 4; k++) {
            boolean on = k < 2 ? high && (k == 0 || e0.x != 0) : pulling;
            if (!on) {
                lastTrail[k] = null;
                continue;
            }
            Vec3 now = worldPoint(pitchAndRoll(design[k], tiltPitch, tiltRoll));
            Vec3 from = lastTrail[k];
            lastTrail[k] = now;
            if (from == null || from.distanceToSqr(now) > 100) continue;
            var kind = k < 2 ? de.modernarms.registry.ModParticles.CONTRAIL.get() : de.modernarms.registry.ModParticles.VAPOUR.get();
            double step = k < 2 ? 0.45 : 1.2;
            int n = Math.max(1, (int) Math.ceil(from.distanceTo(now) / step));
            for (int i = 0; i < n; i++) {
                Vec3 p = from.lerp(now, (i + 1.0) / n);
                level().addParticle(kind, p.x, p.y, p.z, 0, 0, 0);
            }
        }
    }

    /** Height above the ground (or water) right below, up to 256. */
    public double groundClearance() {
        Vec3 c = position();
        HitResult hit = level().clip(new ClipContext(c.add(0, 0.5, 0), c.add(0, -256, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        return hit.getType() == HitResult.Type.MISS ? 256 : Math.max(0, c.y - hit.getLocation().y);
    }

    /** Aircraft: nose down when flying forwards, banking into turns, exhaust, rotor downwash, damage smoke. */
    private void aircraftVisuals(double fwdSpeed) {
        visualY = prevVisualY = getY();
        visualInit = true;
        double share = Mth.clamp(fwdSpeed / maxSpeed(), -1, 1);
        float accelTilt = isControlledByLocalInstance() && !onGround() ? inputForward * 4f : 0f;
        float pitch = onGround() ? 0f : (float) (-share * 11f) - accelTilt;
        float turn = Mth.wrapDegrees(getYRot() - yRotO);
        float roll = onGround() ? 0f : Mth.clamp(turn * 5f, -22f, 22f) * (float) Mth.clamp(Math.abs(fwdSpeed) / 0.4 + 0.3, 0, 1);
        tiltPitch += (pitch - tiltPitch) * 0.12f;
        tiltRoll += (roll - tiltRoll) * 0.15f;
        Vec3 c = position();
        HitResult hit = level().clip(new ClipContext(c.add(0, 0.5, 0), c.add(0, -256, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        altitude = hit.getType() == HitResult.Type.MISS ? 256 : Math.max(0, c.y - hit.getLocation().y);
        if (engineRunning() && tickCount % 3 == 0 && !type.handheld && !type.tiltrotor) {
            for (int sg = -1; sg <= 1; sg += 2) {
                Vec3 ex = worldPoint(type.at(sg * 0.72, 2.02, -1.66));
                level().addParticle(ParticleTypes.SMOKE, ex.x, ex.y, ex.z, 0, 0.02, 0);
            }
        }
        // downwash: dust (or spray) blown out from under the rotor
        if (type.handheld) {
            // a quadcopter only stirs a little dust right over the ground
            if (rotor > 0.6f && altitude < 1.2 && hit.getType() != HitResult.Type.MISS && tickCount % 4 == 0) {
                Vec3 g = hit.getLocation();
                double a = random.nextDouble() * Math.PI * 2;
                level().addParticle(ParticleTypes.WHITE_ASH, g.x + Math.cos(a) * 0.5, g.y + 0.05, g.z + Math.sin(a) * 0.5,
                        Math.cos(a) * 0.08, 0.01, Math.sin(a) * 0.08);
            }
        } else if (rotor > 0.6f && nacelle < 0.5f && altitude < 9 * type.scale && hit.getType() != HitResult.Type.MISS) {
            Vec3 g = hit.getLocation();
            boolean water = level().getFluidState(BlockPos.containing(g.x, g.y - 0.1, g.z)).is(net.minecraft.tags.FluidTags.WATER);
            int n = (int) (rotor * (9 - altitude / type.scale) * 0.5) + 1;
            for (int i = 0; i < n; i++) {
                double a = random.nextDouble() * Math.PI * 2, r = (1.5 + random.nextDouble() * 3.5) * type.scale;
                double vx = Math.cos(a) * 0.25, vz = Math.sin(a) * 0.25;
                level().addParticle(water ? ParticleTypes.SPLASH : ParticleTypes.POOF, g.x + Math.cos(a) * r, g.y + 0.1, g.z + Math.sin(a) * r,
                        vx, 0.02, vz);
            }
        }
        float hp = getHealth() / maxHealth();
        if (hp < 0.5f && random.nextFloat() < (0.6f - hp)) {
            Vec3 eng = type.handheld ? worldPoint(new Vec3(0, 0.2, 0)) : type.tiltrotor ? worldPoint(type.at(random.nextBoolean() ? 2.3 : -2.3, 1.7, 0.1)) : worldPoint(type.at(random.nextBoolean() ? 0.72 : -0.72, 2.2, -0.6));
            level().addParticle(hp < 0.25f ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, eng.x, eng.y, eng.z, 0, 0.06, 0);
            if (hp < 0.2f && random.nextFloat() < 0.2f) level().addParticle(ParticleTypes.FLAME, eng.x, eng.y, eng.z, 0, 0.02, 0);
        }
    }

    private Vec3 exhaust() {
        if (type.exhaust == null) return new Vec3(type.halfTrack * 0.8, 0.55, -type.length / 2 + 0.1);
        // twin exhausts at the back come out on both sides
        boolean twin = type.exhaust.z < 0 && type.tracked;
        return twin && random.nextBoolean() ? new Vec3(-type.exhaust.x, type.exhaust.y, type.exhaust.z) : type.exhaust;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_RECOIL_BIG || id == EVENT_RECOIL_SMALL) {
            boolean big = id == EVENT_RECOIL_BIG;
            recoil = big ? 1f : 0.5f;
            if (big) recoilKick = -4.5f * Mth.cos(Mth.wrapDegrees(turretYaw - getYRot()) * Mth.DEG_TO_RAD);
            Vec3 m = muzzlePos(big ? VehicleWeapon.CANNON_AP : currentWeapon());
            Vec3 d = gunDirection();
            for (int i = 0; i < (big ? 14 : 3); i++) {
                double s = random.nextDouble() * (big ? 0.6 : 0.2);
                level().addParticle(ParticleTypes.FLAME, m.x + d.x * s, m.y + d.y * s, m.z + d.z * s,
                        d.x * 0.3 + random.nextGaussian() * 0.05, d.y * 0.3 + random.nextGaussian() * 0.05, d.z * 0.3 + random.nextGaussian() * 0.05);
            }
            if (big) {
                // blast wave kicks up dust around the muzzle and the hull
                for (int i = 0; i < 24; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, m.x + Math.cos(a) * 0.4, m.y, m.z + Math.sin(a) * 0.4,
                            Math.cos(a) * 0.08 + d.x * 0.15, 0.01, Math.sin(a) * 0.08 + d.z * 0.15);
                }
                for (int i = 0; i < 16; i++) {
                    double a = random.nextDouble() * Math.PI * 2;
                    level().addParticle(ParticleTypes.POOF, getX() + Math.cos(a) * type.width * 0.7, getY() + 0.2,
                            getZ() + Math.sin(a) * type.width * 0.7, Math.cos(a) * 0.15, 0.02, Math.sin(a) * 0.15);
                }
            }
            return;
        }
        super.handleEntityEvent(id);
    }

    /** Height of the ground under a design-space point, relative to the vehicle's position. */
    private double groundAt(double x, double z) {
        Vec3 p = worldPoint(new Vec3(x, 0, z));
        Vec3 from = new Vec3(p.x, getY() + type.stepHeight + 0.5, p.z);
        Vec3 to = new Vec3(p.x, getY() - 2.0, p.z);
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? -1.0 : hit.getLocation().y - getY();
    }

    // ------------------------------------------------------------------ server

    private void serverTick() {
        if (type.ability == VehicleType.Ability.SUPPLY) supplyTick();
        if (entityData.get(HURT) > 0) entityData.set(HURT, entityData.get(HURT) - 1);
        if (entityData.get(RAMP) > 0) entityData.set(RAMP, entityData.get(RAMP) - 1);
        if (smokeCooldown > 0) smokeCooldown--;
        if (revealTicks > 0 && --revealTicks == 0) entityData.set(REVEALED, false);
        if (!de.modernarms.Config.VEHICLE_FUEL.get()) {
            // fuel switched off in the settings: the tank stays full
            if (!level().isClientSide && getFuel() < fuelCapacity()) setFuel(fuelCapacity());
        } else if (engineRunning()) {
            float load = (float) Mth.clamp(smoothSpeed / maxSpeed(), 0, 1.3);
            if (type.fixedWing) load = 0.25f + 0.75f * throttle;
            else if (type.aircraft) load = 0.4f + 0.6f * load; // hovering takes power too
            setFuel(getFuel() - (type.idleFuel + fuelUse() * load) * de.modernarms.Config.FUEL_USE.get().floatValue());
        }
        if (type.aircraft) tickAircraft();
        if (type.tiltrotor) {
            // the server needs the height too: the pilot's nacelle switch is checked here
            if (tickCount % 5 == 0) altitude = groundClearance();
            checkRotorGround();
        }
        if (type.fixedWing) entityData.set(THROTTLE, throttle);
        if (type.remote) tickRemote();
        mainTimer = Math.max(0f, mainTimer - 1f);
        if (type.defense) de.modernarms.fob.FobDefense.control(this);
        if (!firing || (gunner() == null && !sentryActive())) shotTimer = Math.max(0f, shotTimer - 1f);
        else tickWeapons();
        if (!pilotFiring || !crewed()) pilotTimer = Math.max(0f, pilotTimer - 1f);
        else tickPilotWeapon();
        if (type.weapons.contains(VehicleWeapon.ROCKETS)) tickPod();
        entityData.set(RELOAD, currentWeapon().singleShot() || currentWeapon().artillery() ? (int) Math.ceil(shotTimer) : 0);
        smoothSpeed += (measuredSpeed - smoothSpeed) * 0.35;
        if (smoothSpeed > 0.18 && tickCount % 2 == 0 && !type.aircraft) ram();
        if (isInLava()) hurt(damageSources().lava(), 4f);
        if (type.emplacement) checkTow();
        if (thermalOn() && gunner() instanceof ServerPlayer sp && tickCount % 10 == 5) thermalSight(sp, 128);
        if (sensorOn()) tickSensor();
        if (spottedTicks > 0 && --spottedTicks == 0) setGlowingTag(false);
        if (hasKit("bullbar") && smoothSpeed > 0.1) clearFoliage();
        tickLight();
    }

    /** Server side of an aircraft: no fall damage while the pilot flies it, rotor strikes, flares, thermal sight. */
    private void tickAircraft() {
        Entity pilot = getControllingPassenger();
        if (pilot != null || type.fixedWing) resetFallDistance(); // landings are judged by airMove()
        if (flareTicks > 0) {
            flareTicks--;
            if (flareTicks > 38 && level() instanceof ServerLevel sl) {
                // a fan of burning flares falling away behind the tail boom
                Vec3 from = worldPoint(type.at(0, 1.8, -2.2));
                for (int sg = -1; sg <= 1; sg += 2) {
                    Vec3 out = rotate(new Vec3(sg * (0.5 + random.nextDouble() * 0.4), -0.15 - random.nextDouble() * 0.2, -0.3), getYRot());
                    sl.sendParticles(ParticleTypes.FIREWORK, from.x, from.y, from.z, 0, out.x, out.y, out.z, 0.6);
                    sl.sendParticles(ParticleTypes.FLAME, from.x + out.x, from.y + out.y, from.z + out.z, 0, out.x, out.y, out.z, 0.3);
                    sl.sendParticles(ParticleTypes.CLOUD, from.x + out.x, from.y, from.z + out.z, 1, 0.1, 0.1, 0.1, 0.01);
                }
            }
        }
        if (rotor > 0.4f && tickCount % 4 == 0 && !type.fixedWing && !type.handheld && !type.tiltrotor) rotorStrike();
        if (pilot instanceof ServerPlayer sp && hasKit("mast_sight") && tickCount % 10 == 0) thermalSight(sp, 96);
    }

    /** Main rotor blades sweeping through blocks: leaves are chopped away, anything solid damages the rotor. */
    private void rotorStrike() {
        Vec3 hub = worldPoint(type.at(0, 3.1, -0.33));
        boolean grief = net.neoforged.neoforge.event.EventHooks.canEntityGrief((ServerLevel) level(), this);
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            for (double r : new double[]{2.4 * type.scale, 4.1 * type.scale}) {
                BlockPos bp = BlockPos.containing(hub.x + Math.cos(a) * r, hub.y, hub.z + Math.sin(a) * r);
                var state = level().getBlockState(bp);
                if (state.isAir() || state.getCollisionShape(level(), bp).isEmpty()) continue;
                if (state.is(net.minecraft.tags.BlockTags.LEAVES)) {
                    if (grief) level().destroyBlock(bp, false, this);
                    continue;
                }
                Vec3 c = Vec3.atCenterOf(bp);
                ((ServerLevel) level()).sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 10, 0.3, 0.3, 0.3, 0.4);
                level().playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.8f, 1.6f);
                hurt(damageSources().flyIntoWall(), 6f);
                return;
            }
        }
    }

    /** Thermal camera: night vision for whoever looks through it, living things near the line of sight light up. */
    private void thermalSight(ServerPlayer pilot, double range) {
        thermalSight(pilot, range, pilot.getEyePosition());
    }

    private void thermalSight(ServerPlayer pilot, double range, Vec3 eye) {
        var nv = pilot.getEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION);
        if (nv == null || nv.getDuration() < 220) pilot.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.NIGHT_VISION, 300, 0, true, false, false));
        Vec3 look = pilot.getLookAngle();
        AABB area = new AABB(eye, eye.add(look.scale(range))).inflate(range * 0.15);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && e.getRootVehicle() != this
                && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            double d = to.length();
            if (d < 2 || d > range || to.normalize().dot(look) < 0.97) continue;
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 30, 0, true, false, false));
        }
    }

    /** Hitting a wall at speed: the vehicle takes the blow (a bull bar takes it instead), the crew gets shaken. */
    public void crash(float impact) {
        if (type.fixedWing) {
            // an aeroplane flying into something is a wreck; a hard landing only bends it
            impact = Math.min(impact, 3f);
            level().playSound(null, getX(), getY() + 0.8, getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 1f, 0.5f);
            hurt(damageSources().flyIntoWall(), (impact - 0.3f) * type.maxHealth * 0.6f);
            if (impact > 0.8f) for (Entity p : getPassengers()) p.hurt(damageSources().flyIntoWall(), (impact - 0.8f) * 12f);
            return;
        }
        impact = Math.min(impact, 1.2f);
        level().playSound(null, getX(), getY() + 0.8, getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, Math.min(1f, impact * 1.5f), 0.6f);
        if (hasKit("bullbar")) return;
        hurt(damageSources().flyIntoWall(), (impact - 0.25f) * 45f);
        if (impact > 0.5f) for (Entity p : getPassengers()) p.hurt(damageSources().flyIntoWall(), (impact - 0.5f) * 10f);
    }

    /** The bull bar pushes through leaves (and only leaves) in front of the vehicle. */
    private void clearFoliage() {
        if (!net.neoforged.neoforge.event.EventHooks.canEntityGrief((ServerLevel) level(), this) && getControllingPassenger() == null) return;
        Vec3 front = worldPoint(new Vec3(0, 0, type.length / 2 + 0.4));
        for (double x = -type.width / 2; x <= type.width / 2; x += 0.5) {
            for (double y = 0.3; y < type.height; y += 0.6) {
                Vec3 p = front.add(rotate(new Vec3(x, y, 0), getYRot()));
                BlockPos bp = BlockPos.containing(p);
                if (level().getBlockState(bp).is(net.minecraft.tags.BlockTags.LEAVES)) level().destroyBlock(bp, true, this);
            }
        }
    }

    private void tickLight() {
        boolean on = lightOn() && hasLight() && getControllingPassenger() != null;
        if (!on) {
            clearLight();
            return;
        }
        if (tickCount % 2 != 0) return;
        Vec3 from = type.lampOnTurret ? turretPoint(type.lamp) : worldPoint(type.lamp);
        Vec3 dir = type.lampOnTurret ? Vec3.directionFromRotation(Math.max(2f, gunPitch), turretYaw)
                : Vec3.directionFromRotation(8f, getYRot());
        Vec3 end = from.add(dir.scale(22));
        net.minecraft.world.phys.BlockHitResult hit = level().clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        BlockPos target = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().relative(hit.getDirection()) : BlockPos.containing(end);
        if (target.equals(lightPos)) return;
        clearLight();
        if (level().isLoaded(target) && level().getBlockState(target).isAir()) {
            level().setBlock(target, net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 14), 3);
            lightPos = target;
        }
    }

    private void clearLight() {
        if (lightPos != null && level().isLoaded(lightPos) && level().getBlockState(lightPos).is(net.minecraft.world.level.block.Blocks.LIGHT)) {
            level().setBlock(lightPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
        lightPos = null;
    }

    /**
     * The vehicle's special ability (ability key). The map view of the artillery is handled on the client; what is left
     * here runs on the server.
     */
    public void ability(Player p, boolean asGunner) {
        switch (type.ability) {
            case TOW -> {
                if (p == getControllingPassenger()) toggleTow(p);
            }
            case THERMAL -> {
                if (p == gunner()) toggleThermal(p);
            }
            case DISMOUNT -> dismountTroops(p);
            case SUPPLY -> toggleSupply(p);
            case MARK -> {
                if (p == gunner() && p instanceof ServerPlayer sp) de.modernarms.gear.GearEvents.markFrom(sp, MARK_RANGE);
            }
            case RECON, RADAR -> toggleSensor(p);
            case ORBIT -> toggleOrbit(p);
            case TILT -> {
                if (onGround() && !tiltForward()) dismountTroops(p);
                else if (p == getControllingPassenger()) toggleTilt(p);
            }
            case AFTERBURNER -> {
                if (p != getControllingPassenger()) return;
                boolean on = !afterburnerOn();
                entityData.set(AFTERBURNER, on);
                playSound(on ? SoundEvents.FIRECHARGE_USE : SoundEvents.LEVER_CLICK, 1f, on ? 0.6f : 1.2f);
                p.displayClientMessage(Component.translatable(on ? "message.modernarms.jet.afterburner.on" : "message.modernarms.jet.afterburner.off"), true);
            }
            default -> p.displayClientMessage(Component.translatable("message.modernarms.vehicle.no_ability"), true);
        }
    }

    /** The anti-aircraft gun's two barrels sit this far either side of the turret's centre line. */
    public static final double FLAK_BARREL_X = 1.28;
    /** Side offset of the two missile pods of the base's anti-aircraft battery. */
    public static final double SAM_POD_X = 0.72;

    /** How far the helicopter gunner's sight marks targets. */
    public static final double MARK_RANGE = 320;

    // ------------------------------------------------------------------ towing (jeep pulls an emplacement)

    /** Set while something is hitched behind (refreshed every half second; slows the vehicle down). */
    private boolean towing;
    /** Server: who tows this emplacement, kept over a save until the tower is found again. */
    private java.util.UUID towerId;
    private int towerSearch;
    /** Length of the tow bar from the hook to the middle of the towed emplacement, beyond its half length. */
    public static final double TOW_BAR = 0.35;

    public VehicleEntity tower() {
        int id = entityData.get(TOWED_BY);
        return id >= 0 && level().getEntity(id) instanceof VehicleEntity v && !v.isRemoved() ? v : null;
    }

    /** Whatever this vehicle is towing, or null. */
    public VehicleEntity towed() {
        for (VehicleEntity v : level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(12), v -> v.tower() == this))
            return v;
        return null;
    }

    /** The tow hook at the back. */
    public Vec3 towHook() {
        return worldPoint(new Vec3(0, 0, -(type.length / 2 + 0.15)));
    }

    public void hitchTo(@Nullable VehicleEntity t) {
        entityData.set(TOWED_BY, t == null ? -1 : t.getId());
        towerId = t == null ? null : t.getUUID();
        if (t == null) setDeltaMovement(Vec3.ZERO);
    }

    private void toggleTow(Player p) {
        VehicleEntity cur = towed();
        if (cur != null) {
            cur.hitchTo(null);
            towing = false;
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.tow.off", cur.getName()), true);
            playSound(SoundEvents.CHAIN_BREAK, 1f, 1.1f);
            return;
        }
        Vec3 hook = towHook();
        VehicleEntity best = null;
        double bestD = 4.5 * 4.5;
        for (VehicleEntity v : level().getEntitiesOfClass(VehicleEntity.class, new AABB(hook, hook).inflate(5),
                v -> v.type.emplacement && !v.type.defense && !v.isVehicle() && v.tower() == null)) {
            double d = v.position().distanceToSqr(hook);
            if (d < bestD) {
                bestD = d;
                best = v;
            }
        }
        if (best == null) {
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.tow.none"), true);
            return;
        }
        best.hitchTo(this);
        towing = true;
        p.displayClientMessage(Component.translatable("message.modernarms.vehicle.tow.on", best.getName()), true);
        playSound(SoundEvents.CHAIN_PLACE, 1f, 0.9f);
    }

    /** Trails behind the tower's hook like a trailer: turns towards the hook, the bar keeps the distance. */
    private void followTower(VehicleEntity t) {
        lerpSteps = 0;
        Vec3 hook = t.towHook();
        Vec3 d = new Vec3(hook.x - getX(), 0, hook.z - getZ());
        if (d.lengthSqr() < 1e-4) d = forward(t.getYRot());
        d = d.normalize();
        double bar = type.length / 2 + TOW_BAR;
        double x = hook.x - d.x * bar, z = hook.z - d.z * bar;
        double y = t.getY();
        HitResult ground = level().clip(new ClipContext(new Vec3(x, t.getY() + 1.6, z), new Vec3(x, t.getY() - 3, z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (ground.getType() != HitResult.Type.MISS) y = ground.getLocation().y;
        setDeltaMovement(Vec3.ZERO);
        setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        setPos(x, y, z);
        resetFallDistance();
    }

    /** Server: find the tower again after loading, and let go when it is gone, far away or someone gets on. */
    private void checkTow() {
        if (towerId != null && entityData.get(TOWED_BY) < 0) {
            if (level() instanceof ServerLevel sl && sl.getEntity(towerId) instanceof VehicleEntity t) entityData.set(TOWED_BY, t.getId());
            else if (++towerSearch > 200) towerId = null;
            return;
        }
        if (entityData.get(TOWED_BY) < 0) return;
        VehicleEntity t = tower();
        if (t == null || isVehicle() || t.position().distanceToSqr(position()) > 10 * 10) hitchTo(null);
    }

    public boolean isTowing() {
        return towing;
    }

    // ------------------------------------------------------------------ thermal sight (tank gunner)

    public boolean thermalOn() {
        return entityData.get(THERMAL);
    }

    private void toggleThermal(Player p) {
        boolean on = !thermalOn();
        entityData.set(THERMAL, on);
        p.displayClientMessage(Component.translatable(on ? "message.modernarms.vehicle.thermal.on" : "message.modernarms.vehicle.thermal.off"), true);
        level().playSound(null, getX(), getY() + 1.5, getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4f, on ? 1.5f : 1.1f);
        if (!on) dropSightVision(p);
    }

    private static void dropSightVision(Entity e) {
        if (!(e instanceof LivingEntity le)) return;
        var nv = le.getEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION);
        if (nv != null && nv.isAmbient() && nv.getDuration() <= 300) le.removeEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION);
    }

    // ------------------------------------------------------------------ sensors (scout car mast, anti-aircraft radar)

    /** How far the scout car's mast sees and the anti-aircraft radar reaches. */
    public static final double RECON_RANGE = 160, RADAR_RANGE = 192;
    /** Contacts stay lit this long after a sweep. */
    private static final int CONTACT_TICKS = 50;

    public boolean sensorOn() {
        return entityData.get(SENSOR);
    }

    /** Contacts of the last sweep. */
    public int contacts() {
        return entityData.get(CONTACTS);
    }

    /** The mast only works with the car standing (it is a telescopic pole, not a periscope). */
    public boolean sensorWorking() {
        return sensorOn() && (type.ability != VehicleType.Ability.RECON || measuredSpeed < 0.05);
    }

    /** Ticks the vehicle stays outlined after a sensor picked it up. */
    private int spottedTicks;

    public void spot(int ticks) {
        spottedTicks = Math.max(spottedTicks, ticks);
        setGlowingTag(true);
    }

    private void toggleSensor(Player p) {
        boolean on = !sensorOn();
        entityData.set(SENSOR, on);
        entityData.set(CONTACTS, 0);
        String key = (type.ability == VehicleType.Ability.RADAR ? "radar" : "recon") + (on ? ".on" : ".off");
        p.displayClientMessage(Component.translatable("message.modernarms.vehicle." + key), true);
        level().playSound(null, getX(), getY() + 2, getZ(), on ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT,
                SoundSource.NEUTRAL, 0.6f, 1.3f);
    }

    /** One sweep: lights up hostile mobs the mast can see, or everything flying within the radar's reach. */
    private void tickSensor() {
        boolean radar = type.ability == VehicleType.Ability.RADAR;
        if (tickCount % (radar ? 10 : 20) != 0) return;
        if (!sensorWorking()) {
            entityData.set(CONTACTS, 0);
            return;
        }
        double range = radar ? RADAR_RANGE : RECON_RANGE;
        Vec3 head = worldPoint(new Vec3(0, type.height + (radar ? 0.6 : 2.0), 0));
        int n = 0;
        for (Entity e : level().getEntities(this, getBoundingBox().inflate(range), e -> e.isAlive() && !e.isPassengerOfSameVehicle(this))) {
            if (e.position().distanceToSqr(head) > range * range) continue;
            if (radar ? !ShellEntity.airTarget(e) : !(e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof LivingEntity)) continue;
            if (!radar) {
                Vec3 to = e.getBoundingBox().getCenter();
                if (level().clip(new ClipContext(head, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
            }
            if (e instanceof LivingEntity le) le.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.GLOWING, CONTACT_TICKS, 0, false, false, false));
            else if (e instanceof VehicleEntity v) v.spot(CONTACT_TICKS);
            n++;
        }
        entityData.set(CONTACTS, n);
        if (radar && n > 0 && tickCount % 40 == 0) level().playSound(null, getX(), getY() + 2.5, getZ(), SoundEvents.NOTE_BLOCK_BIT.value(),
                SoundSource.NEUTRAL, 0.5f, 1.8f);
    }

    // ------------------------------------------------------------------ dismounting the troops (IFV)

    /** Everyone in the back gets out over the rear ramp, in two files behind the vehicle. */
    /** How long the landing craft's ramp stays down after the troops went out. */
    public static final int RAMP_TICKS = 100;

    // ------------------------------------------------------------------ supply truck

    /** Points a supply truck carries; per gunpowder; how far it reaches and how often it hands out (ticks). */
    public static final int SUPPLY_MAX = 80, SUPPLY_POWDER = 2, SUPPLY_INTERVAL = 40;
    public static final double SUPPLY_RANGE = 8;
    /** At most this many points per vehicle and handout. */
    private static final int SUPPLY_PER_VEHICLE = 2;

    public int supplies() { return entityData.get(SUPPLIES); }

    public void setSupplies(int n) { entityData.set(SUPPLIES, Mth.clamp(n, 0, SUPPLY_MAX)); }

    public boolean supplyOpen() { return entityData.get(SUPPLY_OPEN); }

    private final de.modernarms.logistics.Supplies.Stock supplyStock = new de.modernarms.logistics.Supplies.Stock() {
        @Override
        public int left() {
            return supplies();
        }

        @Override
        public void take() {
            setSupplies(supplies() - 1);
        }
    };

    /** The load is opened where the truck stands (and closed again for the drive). */
    private void toggleSupply(Player p) {
        boolean open = !supplyOpen();
        if (open && measuredSpeed > 0.05) {
            p.displayClientMessage(Component.translatable("message.modernarms.supply.stop"), true);
            return;
        }
        entityData.set(SUPPLY_OPEN, open);
        playSound(open ? SoundEvents.ARMOR_EQUIP_IRON.value() : SoundEvents.CHAIN_PLACE, 1f, open ? 0.8f : 1f);
        p.displayClientMessage(Component.translatable(open ? "message.modernarms.supply.open" : "message.modernarms.supply.closed",
                supplies(), SUPPLY_MAX), true);
    }

    /**
     * Open and standing still, the truck hands out to the players, soldiers and vehicles around it every two seconds
     * (driving off closes the load).
     */
    private void supplyTick() {
        if (!supplyOpen()) return;
        if (measuredSpeed > 0.12) {
            entityData.set(SUPPLY_OPEN, false);
            if (getControllingPassenger() instanceof Player p)
                p.displayClientMessage(Component.translatable("message.modernarms.supply.closed", supplies(), SUPPLY_MAX), true);
            return;
        }
        if (supplies() <= 0 || (tickCount + getId()) % SUPPLY_INTERVAL != 0 || foreign()) return;
        AABB area = getBoundingBox().inflate(SUPPLY_RANGE);
        int spent = 0;
        for (Player p : level().getEntitiesOfClass(Player.class, area, e -> e.isAlive() && !e.isSpectator())) {
            if (supplies() <= 0) break;
            int n = de.modernarms.logistics.Supplies.player(p, supplyStock);
            if (n > 0) p.displayClientMessage(Component.translatable("message.modernarms.supply.taken", supplies(), SUPPLY_MAX), true);
            spent += n;
        }
        for (var s : level().getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, area)) {
            if (supplies() <= 0) break;
            spent += de.modernarms.logistics.Supplies.soldier(s, supplyStock);
        }
        for (VehicleEntity v : level().getEntitiesOfClass(VehicleEntity.class, area, e -> e.isAlive() && !e.foreign() && !e.type.remote)) {
            if (supplies() <= 0) break;
            // the truck re-arms its own gun too, but its fuel is not for itself
            spent += de.modernarms.logistics.Supplies.vehicle(v, supplyStock, SUPPLY_PER_VEHICLE, v != this);
        }
        if (spent > 0) playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.8f, 0.9f);
    }

    /** Gunpowder or a whole ammunition crate goes into the truck's stock. */
    private void restock(Player player, ItemStack st) {
        if (supplies() >= SUPPLY_MAX) {
            player.displayClientMessage(Component.translatable("message.modernarms.supply.stocked", supplies(), SUPPLY_MAX), true);
            return;
        }
        int add = st.is(ModItems.AMMO_CRATE.get()) ? de.modernarms.logistics.AmmoCrateItem.supplies(st) : SUPPLY_POWDER;
        setSupplies(supplies() + add);
        if (!player.getAbilities().instabuild) st.shrink(1);
        playSound(SoundEvents.SAND_PLACE, 0.8f, 1.1f);
        player.displayClientMessage(Component.translatable("message.modernarms.supply.stocked", supplies(), SUPPLY_MAX), true);
    }

    private void dismountTroops(Player p) {
        List<Entity> back = new java.util.ArrayList<>();
        List<Entity> all = getPassengers();
        for (int i = type.crewSeats; i < all.size(); i++) back.add(all.get(i));
        if (back.isEmpty()) {
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.dismount.none"), true);
            return;
        }
        int n = 0;
        if (type.doorGuns) {
            dismountSideDoors(p, back);
            return;
        }
        // out of the back door, or down the bow ramp of a landing craft
        double dir = type.bowRamp ? 1 : -1;
        if (type.bowRamp || type.rearRamp) entityData.set(RAMP, RAMP_TICKS);
        for (Entity e : back) {
            Vec3 spot = worldPoint(new Vec3(n % 2 == 0 ? -0.7 : 0.7, 0, dir * (type.length / 2 + 0.9 + (n / 2) * 1.0)));
            e.stopRiding();
            Vec3 safe = null;
            for (int dy = -1; dy <= 2 && safe == null; dy++)
                safe = DismountHelper.findSafeDismountLocation(e.getType(), level(), BlockPos.containing(spot).above(dy), true);
            if (safe == null && type.draft > 0) safe = new Vec3(spot.x, getY() + type.draft, spot.z); // into the water
            if (safe != null) {
                e.dismountTo(safe.x, safe.y, safe.z);
                e.setYRot(getYRot() + (type.bowRamp ? 0f : 180f));
            }
            n++;
        }
        Vec3 door = worldPoint(new Vec3(0, 1, dir * type.length / 2));
        level().playSound(null, door.x, door.y, door.z, SoundEvents.IRON_DOOR_OPEN, SoundSource.NEUTRAL, 1f, 0.6f);
        p.displayClientMessage(Component.translatable(type.bowRamp || type.rearRamp ? "message.modernarms.vehicle.dismount.ramp" : "message.modernarms.vehicle.dismount", n), true);
    }

    /** Highest hover (blocks above ground) the troops rope down from; above it they jump with parachutes. */
    public static final double ROPE_MAX = 24;
    /** Fastest the helicopter may drift (blocks per tick) for the troops to rope down. */
    public static final double ROPE_SPEED = 0.2;
    /** Where the ropes hang from, in model units: outboard of the cabin doors, from the bar above each door. */
    public static final double ROPE_X = 1.08, ROPE_TOP = 1.85, ROPE_Z = 0.22;
    /** Ticks between two men on the same rope. */
    private static final int ROPE_GAP = 8;

    /** Top of the rope on one side (+1 right, -1 left), in the world. */
    public Vec3 ropeTop(int side) {
        return worldPoint(new Vec3(side * ROPE_X, ROPE_TOP, ROPE_Z).scale(type.scale));
    }

    /** The troops go out on both sides, one after another on each rope, and slide down. */
    private void fastRope(Player p, List<Entity> back) {
        int n = 0;
        for (Entity e : back) {
            if (!(e instanceof LivingEntity le)) continue;
            int side = n % 2 == 0 ? 1 : -1;
            int delay = (n / 2) * ROPE_GAP;
            n++;
            Runnable go = () -> {
                if (le.getVehicle() != this || !le.isAlive()) return;
                Vec3 top = ropeTop(side);
                le.stopRiding();
                le.dismountTo(top.x, top.y - le.getBbHeight() - 0.1, top.z);
                le.setDeltaMovement(0, -FastRope.SPEED, 0);
                le.setYRot(getYRot() + side * 90f);
                FastRope.start(le, top);
            };
            if (delay == 0) go.run();
            else if (getServer() != null) getServer().tell(new net.minecraft.server.TickTask(getServer().getTickCount() + delay, go));
        }
        entityData.set(ROPES, ((n + 1) / 2) * ROPE_GAP + 120);
        Vec3 door = worldPoint(new Vec3(0, 1, 0));
        level().playSound(null, door.x, door.y, door.z, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1f, 0.8f);
        p.displayClientMessage(Component.translatable("message.modernarms.vehicle.dismount.rope", n), true);
    }

    /**
     * Troops out through both side doors: on the ground they step out beside the cabin; in the air they jump (soldiers
     * open their parachutes on the way down, a player only goes if he carries one).
     */
    private void dismountSideDoors(Player p, List<Entity> back) {
        boolean air = !landed();
        if (air && groundClearance() <= ROPE_MAX) {
            // low over the ground: down the ropes, no parachutes needed - but only from a hover
            if (measuredSpeed > ROPE_SPEED) {
                p.displayClientMessage(Component.translatable("message.modernarms.vehicle.rope_too_fast"), true);
                return;
            }
            fastRope(p, back);
            return;
        }
        int n = 0, stay = 0;
        for (Entity e : back) {
            if (air && e instanceof Player pl && de.modernarms.gear.Parachute.carried(pl).isEmpty()) {
                stay++;
                continue;
            }
            int side = n % 2 == 0 ? 1 : -1;
            double z = type.scale * (0.9 - (n / 2) * 0.55);
            Vec3 spot = worldPoint(new Vec3(side * (type.width / 2 + (air ? 0.6 : 0.9)), 0, z));
            e.stopRiding();
            if (air) {
                e.dismountTo(spot.x, getY() + 0.3, spot.z);
                e.setDeltaMovement(getDeltaMovement().add(rotate(new Vec3(side * 0.15, 0, 0), getYRot())));
            } else {
                Vec3 safe = null;
                for (int dy = -1; dy <= 2 && safe == null; dy++)
                    safe = DismountHelper.findSafeDismountLocation(e.getType(), level(), BlockPos.containing(spot).above(dy), true);
                if (safe != null) e.dismountTo(safe.x, safe.y, safe.z);
            }
            e.setYRot(getYRot() + side * 90f);
            n++;
        }
        Vec3 door = worldPoint(new Vec3(0, 1, 0));
        level().playSound(null, door.x, door.y, door.z, SoundEvents.IRON_DOOR_OPEN, SoundSource.NEUTRAL, 1f, 0.8f);
        p.displayClientMessage(Component.translatable(air ? "message.modernarms.vehicle.dismount.jump" : "message.modernarms.vehicle.dismount.doors",
                n, stay), true);
    }

    public void toggleLight(Player p) {
        if (type.remote) {
            toggleThermal(p); // the drone's camera has no lamp, the light key switches it to thermal
            return;
        }
        if (!hasLight()) return;
        entityData.set(LIGHT, !lightOn());
        level().playSound(null, getX(), getY() + 1.5, getZ(), SoundEvents.LEVER_CLICK, SoundSource.NEUTRAL, 0.5f, lightOn() ? 1.6f : 1.2f);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) clearLight();
        if (!level().isClientSide && type.remote && operator() != null) disconnect("lost");
        super.remove(reason);
    }

    private void ram() {
        Vec3 fwd = forward(getYRot());
        AABB area = fullBounds().inflate(0.4, 0, 0.4);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !hasPassenger(e) && !e.isSpectator())) {
            Vec3 to = e.position().subtract(position());
            if (to.dot(fwd) * Math.signum(speedSign()) < type.length * 0.25) continue; // only what is in front (or behind when reversing)
            float dmg = (float) (smoothSpeed * (type.tracked ? 60 : 32) * (hasKit("bullbar") ? 1.8 : 1.0));
            Entity driver = getControllingPassenger();
            // a soldier at the wheel does not run down its own side
            if (aiDriver() != null && (aiDriver().friendly(e) || de.modernarms.entity.SoldierEntity.allied(driver, e))) continue;
            if (e.hurt(damageSources().source(ModDamageTypes.RUN_OVER, this, driver), dmg)) {
                Vec3 push = fwd.scale(Math.signum(speedSign()) * smoothSpeed * 2.5).add(0, 0.3, 0);
                e.push(push.x, push.y, push.z);
                level().playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1f, 0.7f);
            }
        }
    }

    private double speedSign() {
        return forward(getYRot()).dot(new Vec3(getX() - xo, 0, getZ() - zo));
    }

    public void setFiring(boolean f) {
        firing = f;
    }

    /** Trigger of one crew member: the pilot's own weapons while a gunner is aboard, the turret's otherwise. */
    public void setFiring(Entity who, boolean f) {
        if (crewed() && who == getControllingPassenger()) pilotFiring = f && driverWeapon() != null;
        else firing = f;
    }

    /** The pilot's nose-fired weapon while the gunner works the turret. */
    private void tickPilotWeapon() {
        VehicleWeapon w = driverWeapon();
        if (w == null) {
            pilotFiring = false;
            return;
        }
        pilotTimer -= 1f;
        if (pilotTimer > 0) return;
        if (getAmmo(w) <= 0) {
            level().playSound(null, getX(), getY() + 1, getZ(), ModSounds.DRY_FIRE.get(), SoundSource.PLAYERS, 1f, 0.8f);
            pilotFiring = false;
            pilotTimer = 0;
            return;
        }
        fire(w, getControllingPassenger());
        pilotTimer += w.ticksPerShot();
        if (w.singleShot()) pilotFiring = false;
    }

    public void cycleWeapon(Player p) {
        if (crewed() && p == getControllingPassenger()) return; // the pilot keeps the rockets, the gunner switches
        if (gunnerWeapons().size() < 2) return;
        VehicleWeapon before = currentWeapon();
        entityData.set(WEAPON, Math.floorMod(entityData.get(WEAPON) + 1, gunnerWeapons().size()));
        VehicleWeapon now = currentWeapon();
        p.displayClientMessage(Component.translatable("message.modernarms.vehicle.weapon",
                Component.translatable("vehicle_weapon.modernarms." + now.id)), true);
        firing = false;
        if (before.mainGun() && !now.mainGun()) {
            mainTimer = Math.max(mainTimer, shotTimer);
            shotTimer = 6f;
        } else if (!before.mainGun() && now.mainGun()) {
            shotTimer = Math.max(6f, mainTimer);
        } else {
            shotTimer = Math.max(shotTimer, 6f);
        }
        // a different main gun round means unloading the breech and ramming the new one
        VehicleWeapon loaded = before.mainGun() ? before : lastMainGun;
        if (now.mainGun() && loaded != null && loaded != now) {
            shotTimer = Math.max(shotTimer, now.ticksPerShot() * 0.8f);
            if (before.mainGun()) playSound(ModSounds.BOLT.get(), 1f, 0.6f);
        }
        if (before.mainGun()) lastMainGun = before;
        if (now.mainGun()) lastMainGun = now;
    }

    /** Smoke dischargers: a fan of smoke grenades in front of the turret. */
    public void launchSmoke(Player p) {
        if (hasFlares()) {
            launchFlares(p);
            return;
        }
        if (!hasSmoke() || !(level() instanceof ServerLevel sl)) return;
        boolean infinite = p instanceof ServerPlayer sp && GunServerHandler.infiniteAmmo(sp);
        if (smokeSalvos() <= 0 && !infinite) {
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.no_smoke"), true);
            playSound(ModSounds.DRY_FIRE.get(), 1f, 0.7f);
            return;
        }
        if (smokeCooldown > 0) return;
        if (!infinite) entityData.set(SMOKE, smokeSalvos() - 1);
        smokeCooldown = 30;
        LivingEntity shooter = getControllingPassenger();
        for (int i = 0; i < 6; i++) {
            float yaw = turretYaw + (i - 2.5f) * 14f;
            Vec3 from = turretPoint(new Vec3((i < 3 ? -1 : 1) * type.width * 0.3, type.turretRing.y + 0.7, type.turretRing.z + 0.4));
            Vec3 vel = Vec3.directionFromRotation(-18f, yaw).scale(1.25 + random.nextDouble() * 0.2);
            sl.addFreshEntity(new ShellEntity(sl, shooter, ShellEntity.Kind.SMOKE, from, vel));
        }
        sl.playSound(null, getX(), getY() + 2, getZ(), ModSounds.SMOKE_LAUNCH.get(), SoundSource.PLAYERS, 2.5f, 1f);
    }

    /** Decoy flares: for a few seconds guided missiles nearby go for the flares instead of the aircraft. */
    private void launchFlares(Player p) {
        if (!(level() instanceof ServerLevel sl)) return;
        boolean infinite = p instanceof ServerPlayer sp && GunServerHandler.infiniteAmmo(sp);
        if (smokeSalvos() <= 0 && !infinite) {
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.no_flares"), true);
            playSound(ModSounds.DRY_FIRE.get(), 1f, 0.7f);
            return;
        }
        if (smokeCooldown > 0) return;
        if (!infinite) entityData.set(SMOKE, smokeSalvos() - 1);
        smokeCooldown = 40;
        flareTicks = 60;
        sl.playSound(null, getX(), getY() + 2, getZ(), ModSounds.FLARES.get(), SoundSource.PLAYERS, 3f, 1f);
    }

    /** A partly fired pod is topped up by the crew once the trigger has been let go for a few seconds. */
    private void tickPod() {
        int fired = entityData.get(POD_FIRED);
        if (firing || fired == 0) {
            podIdle = 0;
            return;
        }
        if (++podIdle < 60 || getAmmo(VehicleWeapon.ROCKETS) <= 0) return;
        shotTimer = Math.max(shotTimer, (float) podReloadTicks() * fired / POD_TUBES);
        entityData.set(POD_FIRED, 0);
        podIdle = 0;
        playSound(SoundEvents.PISTON_EXTEND, 1f, 0.6f);
    }

    private void tickWeapons() {
        VehicleWeapon w = currentWeapon();
        shotTimer -= 1f;
        if (shotTimer > 0) return;
        if (w.recon()) {
            if (gunner() instanceof ServerPlayer sp) {
                if (w == VehicleWeapon.MARKER) markFromDrone(sp);
                else scanArea(sp);
            }
            shotTimer += w.ticksPerShot();
            firing = false;
            return;
        }
        if (getAmmo(w) <= 0) {
            level().playSound(null, getX(), getY() + 1, getZ(), ModSounds.DRY_FIRE.get(), SoundSource.PLAYERS, 1f, 0.8f);
            firing = false;
            shotTimer = 0;
            return;
        }
        if (w.ballistic() && !onTarget()) {
            // the container has to be standing upright on a valid target
            if (gunner() instanceof Player p) p.displayClientMessage(Component.translatable(
                    aimState == AimState.OK ? "message.modernarms.missile.not_raised" : "message.modernarms.missile.no_target"), true);
            firing = false;
            return;
        }
        fire(w, gunner());
        shotTimer += w.ticksPerShot();
        if (w.singleShot()) firing = false; // one round per pull of the trigger
        if (w == VehicleWeapon.ROCKETS) {
            int fired = entityData.get(POD_FIRED) + 1;
            if (fired >= POD_TUBES || getAmmo(w) <= 0) {
                // pod empty: the crew swings the next twelve rockets in
                entityData.set(POD_FIRED, 0);
                shotTimer += podReloadTicks();
                firing = false;
                playSound(SoundEvents.PISTON_EXTEND, 1f, 0.6f);
            } else {
                entityData.set(POD_FIRED, fired);
            }
        }
    }

    /**
     * Launches a tactical missile out of the next full cell of the upright container. The point it will come down on
     * is fixed here: the target plus a random offset within the scatter circle.
     */
    private void launchMissile(ServerLevel sl, LivingEntity shooter) {
        int cell = Mth.clamp(getAmmo(VehicleWeapon.TACTICAL), 0, 3); // (cells empty from the last one down)
        double cx = cell % 2 == 0 ? -0.52 : 0.52, cy = (cell < 2 ? 2.0 : 2.6) - type.gunPivot.y;
        // raised, the container's lid faces backwards: a cell's offset from the axis turns into one along -z
        Vec3 from = turretPoint(new Vec3(cx, type.gunPivot.y + type.muzzle + 0.4, type.gunPivot.z - cy));
        double r = missileScatter(aimDistance) * Math.sqrt(random.nextDouble()), a = random.nextDouble() * Math.PI * 2;
        Vec3 at = aimPoint.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        ShellEntity m = new ShellEntity(sl, shooter, ShellEntity.Kind.BALLISTIC, from, new Vec3(0, 0.5, 0));
        m.launchTo(at, LongRangeStrikes.cruiseTicks(aimDistance), aimBearing);
        sl.addFreshEntity(m);
        sl.playSound(null, from.x, from.y, from.z, ModSounds.ROCKET_SALVO.get(), SoundSource.PLAYERS, 16f, 0.55f);
        sl.playSound(null, from.x, from.y, from.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 6f, 0.5f);
        sl.sendParticles(ParticleTypes.FLAME, from.x, from.y - 0.5, from.z, 24, 0.4, 0.4, 0.4, 0.05);
        // the exhaust is blown out of the foot of the container and rolls along the ground
        Vec3 foot = turretPoint(new Vec3(0, 0.6, type.gunPivot.z - 0.6));
        sl.sendParticles(ParticleTypes.CLOUD, foot.x, foot.y, foot.z, 40, 2.2, 0.3, 2.2, 0.08);
        sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, foot.x, foot.y + 1, foot.z, 30, 1.6, 1.0, 1.6, 0.02);
        de.modernarms.gun.NoiseHandler.noise(sl, shooter, from, 192);
    }

    /** A gunship's guns only reach out to the left: is the shooter looking that way? */
    public boolean bears(LivingEntity shooter) {
        if (type.doorGuns) {
            Vec3 l = shooter.getLookAngle();
            float off = Math.abs(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-l.x, l.z)) - getYRot()));
            return off >= DOOR_MIN - 5f && off <= DOOR_MAX + 5f;
        }
        if (type.rearGun) return shooter.getLookAngle().dot(forward(getYRot())) < -0.25;
        return !type.sideGuns || shooter.getLookAngle().dot(rotate(new Vec3(-1, 0, 0), getYRot())) > 0.25;
    }

    private void fire(VehicleWeapon w, LivingEntity shooter) {
        if (!(level() instanceof ServerLevel sl) || (shooter == null && !type.defense)) return;
        if (shooter != null && !bears(shooter)) return;
        LivingEntity driver = shooter;
        boolean infinite = driver instanceof ServerPlayer sp && GunServerHandler.infiniteAmmo(sp);
        if (!infinite) setAmmo(w, getAmmo(w) - 1);
        revealTicks = REVEAL_TICKS;
        entityData.set(REVEALED, true);
        if (w.ballistic()) {
            launchMissile(sl, driver);
            return;
        }
        Vec3 muzzle = muzzlePos(w);
        float spread = spread(w);
        Vec3 aim = gunDirection();
        Entity lock = null;
        if (type.jet()) {
            // stations on the airframe: guns along the nose, stores off the pylons left and right in turn
            VehicleType.Mount m = type.mountFor(w);
            Vec3 at = m.pivot();
            if (w.paired()) at = new Vec3((shotsFired++ % 2 == 0 ? -1 : 1) * Math.abs(at.x), at.y, at.z);
            muzzle = worldPoint(at.add(0, 0, m.muzzle()));
            aim = w.fixedForward() ? fixedAim(driver.getYRot(), driver.getXRot()) : w.dropped() ? Vec3.ZERO : driver.getLookAngle();
            if (w == VehicleWeapon.AAM) {
                lock = ShellEntity.seekerLock(sl, driver, driver.getEyePosition(), driver.getLookAngle());
                // the missile leaves the rail along the nose and then turns after its target
                aim = forward(getYRot());
            }
        } else if (w == VehicleWeapon.HELLFIRE) {
            // off the wing pylons in turn, straight at what the camera looks at
            int side = shotsFired++ % 2 == 0 ? -1 : 1;
            muzzle = worldPoint(type.at(side * 1.55, 0.52, 0.7));
            aim = driver.getLookAngle();
        } else if (type.aircraft && type.mounted(w)) {
            // its own station either side of the airframe: left and right in turn, along the nose
            VehicleType.Mount m = type.mountFor(w);
            Vec3 at = m.pivot();
            if (w.paired()) at = new Vec3((shotsFired++ % 2 == 0 ? -1 : 1) * Math.abs(at.x), at.y, at.z);
            muzzle = worldPoint(at.add(0, 0, m.muzzle()));
            aim = w.fixedForward() ? fixedAim(driver.getYRot(), driver.getXRot()) : driver.getLookAngle();
        } else if (type.aircraft && (w.fixedForward() || w == VehicleWeapon.ATGM)) {
            // wing stations, left and right in turn: rockets along the nose, missiles off the rails towards the sight line
            int side = shotsFired++ % 2 == 0 ? -1 : 1;
            boolean rocket = w.fixedForward();
            muzzle = worldPoint(type.at(side * (rocket ? 0.99 : 1.7), rocket ? 1.08 : 1.12, rocket ? 0.75 : 0.62));
            aim = rocket ? fixedAim(driver.getYRot(), driver.getXRot()) : driver.getLookAngle();
        }
        if (w == VehicleWeapon.FLAK) {
            Vec3 right = gunDirection().cross(new Vec3(0, 1, 0)).normalize();
            muzzle = muzzle.add(right.scale(shotsFired++ % 2 == 0 ? -FLAK_BARREL_X : FLAK_BARREL_X));
        }
        if (w == VehicleWeapon.SAM) {
            // out of the left and the right pod in turn; a player in the seat locks on with the view
            Vec3 right = gunDirection().cross(new Vec3(0, 1, 0)).normalize();
            muzzle = muzzle.add(right.scale(shotsFired++ % 2 == 0 ? -SAM_POD_X : SAM_POD_X));
            if (driver != null) lock = ShellEntity.seekerLock(sl, driver, driver.getEyePosition(), driver.getLookAngle());
        }
        if (driver == null && sentryTarget != null && (w == VehicleWeapon.SAM || w == VehicleWeapon.ATGM)) lock = sentryTarget;
        Vec3 dir = GunServerHandler.applySpread(aim, spread, random);
        if (w == VehicleWeapon.ROCKETS) {
            // each rocket leaves its own tube: 4 columns x 3 rows across the face of the pod
            int tube = entityData.get(POD_FIRED);
            Vec3 fwd = gunDirection();
            Vec3 right = fwd.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 up = right.cross(fwd).normalize();
            int col = tube % 4;
            double x = (col - 1.5) * 0.28 + (col < 2 ? -type.podGap : type.podGap) * 0.5;
            muzzle = muzzle.add(right.scale(x)).add(up.scale(((tube / 4) - 1) * 0.28));
        }
        if (w.shell != null) {
            // rounds leave a flying aircraft with its speed added
            Vec3 carry = type.aircraft ? motion : Vec3.ZERO;
            ShellEntity shell = new ShellEntity(sl, driver, w.shell, muzzle, dir.scale(w.velocity).add(carry));
            if (driver == null) shell.setOwner(this); // a base defence firing on its own
            shell.setDamageScale(enemyDamage());
            if (lock != null) shell.lockOn(lock);
            sl.addFreshEntity(shell);
            float pitch = 0.95f + random.nextFloat() * 0.1f;
            float kick;
            switch (w) {
                case CANNON_AP, CANNON_HE -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.TANK_CANNON.get(), SoundSource.PLAYERS, 12f, pitch);
                    sl.sendParticles(ParticleTypes.EXPLOSION, muzzle.x, muzzle.y, muzzle.z, 2, 0.1, 0.1, 0.1, 0);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 16, 0.4, 0.3, 0.4, 0.04);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_BIG);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 128);
                    kick = 3.5f;
                }
                case AUTOCANNON, MK30 -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.AUTOCANNON.get(), SoundSource.PLAYERS, 7f,
                            w == VehicleWeapon.MK30 ? pitch * 0.88f : pitch);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, 0.08, 0.08, 0.08, 0.02);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_SMALL);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 80);
                    kick = 0.7f;
                }
                case HOWITZER, HOWITZER_HIGH -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.TANK_CANNON.get(), SoundSource.PLAYERS, 16f, pitch * 0.75f);
                    sl.sendParticles(ParticleTypes.EXPLOSION, muzzle.x, muzzle.y, muzzle.z, 3, 0.2, 0.2, 0.2, 0);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 24, 0.6, 0.4, 0.6, 0.05);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_BIG);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 160);
                    kick = 0f; // the gunner aims from the map: keep the view still
                }
                case FLAK -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.AUTOCANNON.get(), SoundSource.PLAYERS, 8f, pitch * 0.85f);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, 0.08, 0.08, 0.08, 0.02);
                    sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 1, 0.03, 0.03, 0.03, 0.0);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_SMALL);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 96);
                    kick = 0.4f;
                }
                case ROCKETS -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.ROCKET_SALVO.get(), SoundSource.PLAYERS, 10f, pitch);
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 6, 0.3, 0.2, 0.3, 0.02);
                    sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 4, 0.15, 0.15, 0.15, 0.02);
                    // the exhaust blasts out of the back of the pod
                    Vec3 back = muzzle.subtract(gunDirection().scale(type.muzzle + 0.4));
                    sl.sendParticles(ParticleTypes.CLOUD, back.x, back.y, back.z, 8, 0.4, 0.3, 0.4, 0.05);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 128);
                    kick = 0f; // the view stays on the target area while the pod ripples
                }
                case MORTAR, MORTAR_SMOKE, MORTAR_FLARE -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.MORTAR_FIRE.get(), SoundSource.PLAYERS, 6f, pitch);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 6, 0.15, 0.15, 0.15, 0.03);
                    sl.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.1, getZ(), 8, 0.4, 0.02, 0.4, 0.04);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_SMALL);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 64);
                    kick = 0f;
                }
                case CHAIN_GUN -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.CHAIN_GUN.get(), SoundSource.PLAYERS, 6f, pitch);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 3, 0.06, 0.06, 0.06, 0.02);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_SMALL);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 80);
                    kick = 0.25f;
                }
                case GAU8 -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.GAU8.get(), SoundSource.PLAYERS, 10f, pitch);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, 0.1, 0.1, 0.1, 0.03);
                    sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 1, 0.05, 0.05, 0.05, 0.0);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 160);
                    kick = 0.15f;
                }
                case GUNSHIP_25 -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.GAU8.get(), SoundSource.PLAYERS, 8f, pitch * 1.25f);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.05, 0.05, 0.05, 0.02);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 128);
                    kick = 0.05f;
                }
                case BOFORS_40 -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.AUTOCANNON.get(), SoundSource.PLAYERS, 9f, pitch * 0.7f);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 5, 0.1, 0.1, 0.1, 0.03);
                    sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 1, 0.04, 0.04, 0.04, 0.0);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 128);
                    kick = 0.3f;
                }
                case HOWITZER_105 -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.TANK_CANNON.get(), SoundSource.PLAYERS, 14f, pitch * 0.85f);
                    sl.sendParticles(ParticleTypes.EXPLOSION, muzzle.x, muzzle.y, muzzle.z, 2, 0.1, 0.1, 0.1, 0);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 12, 0.3, 0.3, 0.3, 0.04);
                    level().broadcastEntityEvent(this, EVENT_RECOIL_BIG);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 160);
                    kick = 1.2f;
                }
                case JET_GUN -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.AUTOCANNON.get(), SoundSource.PLAYERS, 6f, pitch * 1.15f);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.05, 0.05, 0.05, 0.02);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 96);
                    kick = 0.1f;
                }
                case CRAM -> {
                    // one long tearing buzz: a quarter-second burst every five rounds
                    if (shotsFired++ % 5 == 0) sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.CRAM.get(), SoundSource.PLAYERS, 8f,
                            0.97f + random.nextFloat() * 0.06f);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 1, 0.05, 0.05, 0.05, 0.01);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 96);
                    kick = 0.05f;
                }
                case AAM, SAM -> {
                    if (w == VehicleWeapon.SAM) sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.SAM_LAUNCH.get(), SoundSource.PLAYERS, 9f,
                            0.96f + random.nextFloat() * 0.08f);
                    else sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.ATGM_LAUNCH.get(), SoundSource.PLAYERS, 6f, pitch * 1.2f);
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 6, 0.2, 0.2, 0.2, 0.02);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 96);
                    if (driver instanceof Player pl) pl.displayClientMessage(Component.translatable(
                            lock != null ? "message.modernarms.jet.fox2" : "message.modernarms.jet.no_lock"), true);
                    kick = 0f;
                }
                case BOMB, BOMB_BAY -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 2f, 0.6f);
                    kick = 0f;
                }
                case HYDRA -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.HELI_ROCKET.get(), SoundSource.PLAYERS, 6f, pitch);
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, 0.15, 0.15, 0.15, 0.02);
                    sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 3, 0.1, 0.1, 0.1, 0.02);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 96);
                    kick = 0.2f;
                }
                case ATGM -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, (type.defense ? ModSounds.AT_LAUNCH : ModSounds.ATGM_LAUNCH).get(),
                            SoundSource.PLAYERS, type.defense ? 7f : 5f, pitch);
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x, muzzle.y, muzzle.z, 12, 0.3, 0.2, 0.3, 0.02);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 64);
                    kick = 0.3f;
                }
                default -> {
                    sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.VEHICLE_GL.get(), SoundSource.PLAYERS, 3f, pitch);
                    sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, 0.05, 0.05, 0.05, 0.02);
                    de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 48);
                    kick = 0.8f;
                }
            }
            if (kick > 0f && driver instanceof ServerPlayer sp) de.modernarms.network.ModNetwork.sendTo(sp,
                    new de.modernarms.network.RecoilPayload(kick, (random.nextFloat() - 0.5f) * 0.4f));
            return;
        }
        boolean coax = w == VehicleWeapon.COAX || w == VehicleWeapon.MINIGUN || w == VehicleWeapon.DOOR_GUN;
        BulletEntity b = new BulletEntity(sl, driver, w.damage * enemyDamage(), w.armorPen, 1.5f, w.range, 0.25f);
        if (driver == null) b.setOwner(this); // a base defence firing on its own
        b.setDiameter(coax ? 7.62f : 12.7f);
        if (w == VehicleWeapon.HMG) b.setSuppressive();
        if (shotsFired++ % (coax ? 5 : 4) == 0) b.setKind(AmmoKind.TRACER);
        b.launch(muzzle, dir, w.velocity);
        sl.addFreshEntity(b);
        if (w == VehicleWeapon.MINIGUN) {
            // one long buzz rather than single shots: a sound every other round, pitched up from the GAU-8
            if (shotsFired % 2 == 0) sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.GAU8.get(), SoundSource.PLAYERS, 5f,
                    1.55f + random.nextFloat() * 0.1f);
            de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 96);
        } else if (driver == null) {
            sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, (type.defense ? ModSounds.RWS_MG : ModSounds.VEHICLE_HMG).get(), SoundSource.NEUTRAL, 7f,
                    0.95f + random.nextFloat() * 0.1f);
            de.modernarms.gun.NoiseHandler.noise(sl, null, muzzle, 128);
        } else if (coax) GunServerHandler.playShotSound(sl, driver, Guns.PKM, ModSounds.shot(Guns.PKM), 4f, false,
                0.95f + random.nextFloat() * 0.1f);
        else GunServerHandler.playShotSound(sl, driver, Guns.BARRETT_M82, (type.defense ? ModSounds.RWS_MG : ModSounds.VEHICLE_HMG).get(), 7f, false,
                0.95f + random.nextFloat() * 0.1f);
        sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.03, 0.03, 0.03, 0.01);
        sl.sendParticles(ParticleTypes.SMALL_FLAME, muzzle.x, muzzle.y, muzzle.z, 1, 0.02, 0.02, 0.02, 0.0);
        if (driver instanceof ServerPlayer sp) de.modernarms.network.ModNetwork.sendTo(sp,
                new de.modernarms.network.RecoilPayload(0.35f, (random.nextFloat() - 0.5f) * 0.3f));
    }

    // ------------------------------------------------------------------ damage

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || wrecked || isInvulnerableTo(source)) return false;
        Entity attacker = source.getEntity();
        if (attacker != null && hasPassenger(attacker) && !source.is(DamageTypeTags.IS_EXPLOSION)) return false;
        if (source.isCreativePlayer() && source.getDirectEntity() instanceof Player) {
            ejectPassengers();
            discard();
            return true;
        }
        float dmg = amount * damageFactor(source);
        if (dmg <= 0f && amount > 0f && !(source.getDirectEntity() instanceof BulletEntity)
                && (source.getDirectEntity() instanceof LivingEntity || source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile)) {
            playSound(net.minecraft.sounds.SoundEvents.ANVIL_LAND, 0.25f, 1.7f + random.nextFloat() * 0.2f);
            if (attacker instanceof Player pl && level() instanceof ServerLevel)
                pl.displayClientMessage(Component.translatable("message.modernarms.vehicle.no_effect"), true);
            return false;
        }
        if (source.getDirectEntity() instanceof ShellEntity && attacker != null && hasPassenger(attacker) && armorClass() > 0.1f)
            dmg *= 0.25f; // own round bursting at the muzzle: the armour takes most of it
        if (source.getDirectEntity() instanceof BulletEntity && armorClass() > 0.1f && dmg < amount * 0.1f) {
            playSound(ModSounds.ARMOR_RICOCHET.get(), 0.9f, 0.9f + random.nextFloat() * 0.25f);
            if (level() instanceof ServerLevel sl) {
                Vec3 at = source.getDirectEntity().position();
                sl.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.05, 0.05, 0.05, 0.25);
            }
        }
        return applyDamage(source, dmg);
    }

    private boolean applyDamage(DamageSource source, float dmg) {
        if (dmg <= 0f) return false;
        setHealth(getHealth() - dmg);
        entityData.set(HURT, 8);
        gameEvent(net.minecraft.world.level.gameevent.GameEvent.ENTITY_DAMAGE, source.getEntity());
        if (getHealth() <= 0f) destroy(source);
        return true;
    }

    /**
     * Direct hit by a vehicle round or missile. Penetrators and shaped charges that beat the armour class do full
     * damage, anything weaker mostly splashes off; reactive armour and slat cages take the edge off the big ones.
     */
    public void shellHit(ShellEntity shell, ShellEntity.Kind kind, @Nullable Entity owner) {
        if (level().isClientSide || isRemoved() || wrecked || kind.directDamage <= 0) return;
        float cls = armorClass();
        float f = cls <= 0.1f || kind.penetration >= cls ? 1f : 0.3f * kind.penetration / cls;
        if (lightOnHeavy(kind)) f *= LIGHT_ON_HEAVY;
        boolean defeated = false;
        if (hasKit("era_kit") && kind.antiTank()) {
            f *= 0.55f;
            defeated = true;
        }
        if (hasKit("slat_armor") && kind.rocket()) {
            f *= 0.35f;
            defeated = true;
        }
        if (level() instanceof ServerLevel sl) {
            Vec3 at = shell.position();
            if (defeated) {
                // the reactive brick / slat cage goes off on the outside
                sl.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                sl.playSound(null, at.x, at.y, at.z, ModSounds.GRENADE_EXPLOSION.get(), SoundSource.NEUTRAL, 2f, 1.3f);
            }
            if (f < 0.5f) {
                playSound(ModSounds.ARMOR_RICOCHET.get(), 1.5f, 0.6f + random.nextFloat() * 0.2f);
                sl.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 12, 0.1, 0.1, 0.1, 0.4);
            }
        }
        applyDamage(damageSources().explosion(shell, owner), kind.directDamage * f * shell.damageScale());
    }

    /**
     * A charge going off on the hull or a mine under the belly: armour does not stop it, a mine-protected hull (the
     * MRAP's V-shaped belly) takes half from a mine.
     */
    public void chargeHit(@Nullable Entity charge, @Nullable Entity owner, float damage, boolean mine) {
        if (level().isClientSide || isRemoved() || wrecked) return;
        float f = mine && type == VehicleType.MRAP ? 0.5f : 1f;
        applyDamage(damageSources().explosion(charge, owner), damage * f);
    }

    /** What a light round (autocannon, chain gun) still does to a main battle tank's armour that it cannot beat. */
    public static final float LIGHT_ON_HEAVY = 0.3f;

    /**
     * A small high-explosive round (25/30/35 mm: a small burst, no penetrator) on armour it cannot beat, of a main
     * battle tank's class: the burst does next to nothing to the hull (the GAU-8's penetrator, which beats it, still
     * does).
     */
    public boolean lightOnHeavy(ShellEntity.Kind kind) {
        float cls = armorClass();
        return cls >= 1.0f && kind.blast > 0 && kind.blast < 2.0f && kind.penetration < cls;
    }

    public float damageFactor(DamageSource source) {
        if (source instanceof de.modernarms.entity.BulletDamageSource b) return bulletFactor(b.armorPenetration());
        if (source.is(DamageTypeTags.IS_EXPLOSION) && source.getDirectEntity() instanceof ShellEntity sh)
            return explosionFactor() * sh.damageScale() * (lightOnHeavy(sh.kind()) ? LIGHT_ON_HEAVY : 1f);
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return explosionFactor();
        if (source.is(DamageTypeTags.IS_FIRE)) return type.tracked ? 0.1f : 0.3f;
        if (source.is(DamageTypeTags.IS_FALL)) return 1f;
        if (source.is(net.minecraft.world.damagesource.DamageTypes.CACTUS) || source.is(net.minecraft.world.damagesource.DamageTypes.SWEET_BERRY_BUSH)) return 0f;
        if (source.is(net.minecraft.world.damagesource.DamageTypes.SONIC_BOOM)) return 0.5f;
        // swords, claws, arrows, tridents, snowballs: a steel body shrugs that off
        Entity direct = source.getDirectEntity();
        if (direct instanceof LivingEntity || direct instanceof net.minecraft.world.entity.projectile.Projectile) return 0f;
        return 0.5f;
    }

    /** Chance that a bullet aimed at this rider is stopped by the vehicle (door plates, gun shield, hull). */
    public float crewCover(LivingEntity rider) {
        int seat = getPassengers().indexOf(rider);
        if (seat >= 0 && seat < type.enclosedSeats && seat != type.openSeat) return 1f;
        if (type.tracked) return 0.2f; // riding on the deck: the hull shields from below, not much else
        if (!has(VehicleUpgrade.JEEP_ARMOR)) return 0f;
        return seat <= 1 ? 0.6f : 0.4f;
    }

    /** Whether this rider sits inside the hull (not drawn, cannot be hit). */
    public boolean enclosed(Entity rider) {
        int seat = getPassengers().indexOf(rider);
        return seat >= 0 && seat < type.enclosedSeats && seat != type.openSeat;
    }

    /**
     * Share of a bullet's damage that gets through. Soft-skinned vehicles take most of it; armour stops rounds whose
     * penetration is clearly below its class and only lets a little through when it is close.
     */
    public float bulletFactor(float penetration) {
        float cls = armorClass();
        if (cls <= 0.1f) return 0.6f;
        if (penetration >= cls) return 0.25f;
        if (cls >= 1f) return 0f; // main battle tank armour: no small arm gets through
        return penetration + 0.3f >= cls ? 0.03f : 0f;
    }

    private void destroy(DamageSource cause) {
        wrecked = true; // its own blast must not hit it again
        Vec3 c = position().add(0, type.height * 0.5, 0);
        ejectPassengers();
        level().explode(this, c.x, c.y, c.z, type.tracked ? 4f : 2.6f, Level.ExplosionInteraction.NONE);
        if (level() instanceof ServerLevel sl) {
            de.modernarms.world.Effects.explosion(sl, c, type.tracked || type.fixedWing ? 4f : 3f);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 40, type.width * 0.4, 0.6, type.width * 0.4, 0.05);
            sl.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 30, type.width * 0.4, 0.4, type.width * 0.4, 0.05);
            // salvage: some scrap metal and, with luck, the engine
            spawnAtLocation(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, (type.tracked ? 10 : 4) + random.nextInt(6)));
            if (random.nextFloat() < 0.35f) spawnAtLocation(new ItemStack(ModItems.ENGINE.get()));
            if (type.tracked) {
                spawnAtLocation(new ItemStack(ModItems.ARMOR_PLATE.get(), 2 + random.nextInt(3)));
                spawnAtLocation(new ItemStack(ModItems.TRACK_SEGMENT.get(), 1 + random.nextInt(3)));
            }
        }
        discard();
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (type.aircraft && getControllingPassenger() != null) return false;
        if (distance > 3.5f) hurt(damageSources().fall(), (distance - 3.5f) * 5f);
        return false;
    }

    // ------------------------------------------------------------------ interaction

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        boolean client = level().isClientSide;
        if (st.getItem() instanceof de.modernarms.explosive.C4Item) {
            // a charge goes on anyone's hull, crewed or not
            if (!client) de.modernarms.explosive.C4Item.stickTo(this, player, st);
            return InteractionResult.sidedSuccess(client);
        }
        if (enemyCrewAboard()) {
            // the crew has to be dealt with first
            if (!client) player.displayClientMessage(Component.translatable("message.modernarms.vehicle.enemy_crew"), true);
            return InteractionResult.sidedSuccess(client);
        }
        if (foreign() && !client) {
            // a great power not at war with us takes it as theft
            de.modernarms.nation.Nation n = nation();
            if (n != null && !hostile() && level() instanceof ServerLevel sl) {
                de.modernarms.nation.Nations.get(sl).change(sl, n, -15);
                player.displayClientMessage(Component.translatable("message.modernarms.nation.theft", n.title())
                        .withStyle(net.minecraft.ChatFormatting.RED), false);
            }
            setFaction("");
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.captured",
                    Component.translatable("item.modernarms." + type.itemId())), true);
        }
        if (type.handheld && st.is(net.minecraft.world.item.Items.REDSTONE)) {
            if (!client) charge(player, st);
            return InteractionResult.sidedSuccess(client);
        }
        if (type.ability == VehicleType.Ability.SUPPLY && (st.is(net.minecraft.world.item.Items.GUNPOWDER) || st.is(ModItems.AMMO_CRATE.get()))) {
            if (!client) restock(player, st);
            return InteractionResult.sidedSuccess(client);
        }
        if (st.getItem() instanceof JerryCanItem && type.handheld) {
            if (!client) player.displayClientMessage(Component.translatable("message.modernarms.fpv.battery"), true);
            return InteractionResult.sidedSuccess(client);
        }
        if (st.getItem() instanceof JerryCanItem) {
            if (!client) refuel(player, st);
            return InteractionResult.sidedSuccess(client);
        }
        if ((st.is(ModItems.SMOKE_CANISTER.get()) && hasSmoke()) || (st.is(ModItems.DECOY_FLARE.get()) && hasFlares())) {
            if (!client) loadSmoke(player, st);
            return InteractionResult.sidedSuccess(client);
        }
        VehicleWeapon ammoFor = weaponForAmmo(st);
        if (ammoFor != null) {
            if (!client) loadAmmo(player, st, ammoFor);
            return InteractionResult.sidedSuccess(client);
        }
        if (st.getItem() instanceof UpgradeItem up) {
            if (!client) install(player, st, VehicleUpgrade.forItem(type, up.kitId));
            return InteractionResult.sidedSuccess(client);
        }
        if (st.getItem() instanceof PaintKitItem) {
            if (!client) PaintKitItem.paint(this, player, st, hand);
            return InteractionResult.sidedSuccess(client);
        }
        if (st.is(ModItems.TOOLKIT.get())) {
            if (!client) {
                if (player.isSecondaryUseActive()) uninstall(player, st, hand);
                else repair(player, st, hand);
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (player.isSecondaryUseActive() && !player.isPassenger() && aiDriver() != null && aiDriver().commandedBy(player)) {
            // own soldier at the wheel: get in beside them and leave the driving to them
            if (!client) boardAsCrew(player);
            return InteractionResult.sidedSuccess(client);
        }
        if (player.isSecondaryUseActive()) {
            if (st.isEmpty() && !client) pickUp(player);
            return InteractionResult.sidedSuccess(client);
        }
        if (!player.isPassenger() && !type.emplacement && !getPassengers().isEmpty() && !(getFirstPassenger() instanceof Player)
                && tower() == null) {
            // soldiers aboard and nobody at the wheel: they make room, the player takes the driver's seat
            if (!client) {
                List<Entity> crew = new java.util.ArrayList<>(getPassengers());
                crew.forEach(Entity::stopRiding);
                player.startRiding(this);
                for (Entity e : crew) if (getPassengers().size() < type.seats.size()) e.startRiding(this, true);
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (canAddPassenger(player) && !player.isPassenger()) {
            if (!client) player.startRiding(this);
            return InteractionResult.sidedSuccess(client);
        }
        return InteractionResult.PASS;
    }

    @Nullable
    public VehicleWeapon weaponForAmmo(ItemStack st) {
        if (st.isEmpty()) return null;
        String path = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        if (!BuiltInRegistries.ITEM.getKey(st.getItem()).getNamespace().equals(ModernArms.MODID)) return null;
        for (VehicleWeapon w : weapons()) if (path.equals(w.ammoItem) || path.startsWith(w.ammoItem + "_")) return w;
        return null;
    }

    /** Battery charge per redstone dust (percent). */
    public static final float CHARGE_PER_DUST = 25f;

    /** A quadcopter's battery is charged with redstone dust. */
    private void charge(Player player, ItemStack dust) {
        float room = fuelCapacity() - getFuel();
        if (room < 1f) {
            player.displayClientMessage(Component.translatable("message.modernarms.fpv.charged"), true);
            return;
        }
        int n = (int) Math.min(dust.getCount(), Math.ceil(room / CHARGE_PER_DUST));
        setFuel(Math.min(fuelCapacity(), getFuel() + n * CHARGE_PER_DUST));
        if (!player.getAbilities().instabuild) dust.shrink(n);
        playSound(SoundEvents.BEACON_POWER_SELECT, 0.4f, 2f);
        player.displayClientMessage(Component.translatable("message.modernarms.fpv.charging", Math.round(getFuel() / fuelCapacity() * 100)), true);
    }

    private void refuel(Player player, ItemStack can) {
        int inCan = JerryCanItem.fuel(can);
        float room = fuelCapacity() - getFuel();
        int moved = (int) Math.min(inCan, Math.floor(room));
        if (moved <= 0) {
            player.displayClientMessage(Component.translatable(inCan <= 0 ? "message.modernarms.vehicle.can_empty"
                    : "message.modernarms.vehicle.tank_full"), true);
            return;
        }
        setFuel(getFuel() + moved);
        if (!player.getAbilities().instabuild) JerryCanItem.setFuel(can, inCan - moved);
        playSound(SoundEvents.BUCKET_EMPTY, 0.8f, 0.7f);
        player.displayClientMessage(Component.translatable("message.modernarms.vehicle.refuelled", moved,
                Math.round(getFuel()), Math.round(fuelCapacity())), true);
    }

    private void loadAmmo(Player player, ItemStack st, VehicleWeapon w) {
        int room = w.capacity - getAmmo(w);
        int n = Math.min(room, st.getCount());
        if (n <= 0) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.ammo_full"), true);
            return;
        }
        setAmmo(w, getAmmo(w) + n);
        if (!player.getAbilities().instabuild) st.shrink(n);
        playSound(ModSounds.MAG_IN.get(), 1f, 0.8f);
        player.displayClientMessage(Component.translatable("message.modernarms.vehicle.loaded", n,
                Component.translatable("vehicle_weapon.modernarms." + w.id), getAmmo(w), w.capacity), true);
    }

    private void loadSmoke(Player player, ItemStack st) {
        if (smokeSalvos() >= smokeCapacity()) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.ammo_full"), true);
            return;
        }
        entityData.set(SMOKE, smokeSalvos() + 1);
        if (!player.getAbilities().instabuild) st.shrink(1);
        playSound(ModSounds.MAG_IN.get(), 1f, 0.7f);
        player.displayClientMessage(Component.translatable(hasFlares() ? "message.modernarms.vehicle.flares_loaded"
                : "message.modernarms.vehicle.smoke_loaded", smokeSalvos(), smokeCapacity()), true);
    }

    private void install(Player player, ItemStack st, @Nullable VehicleUpgrade u) {
        if (u == null || u.type != type) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.upgrade_wrong"), true);
            return;
        }
        if (has(u)) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.upgrade_present"), true);
            return;
        }
        float hpShare = getHealth() / maxHealth();
        VehicleWeapon before = currentWeapon();
        entityData.set(UPGRADES, upgrades() | u.bit());
        setHealth(hpShare * maxHealth());
        if (currentWeapon() != before) entityData.set(WEAPON, 0);
        if (!player.getAbilities().instabuild) st.shrink(1);
        playSound(SoundEvents.ANVIL_USE, 0.8f, 0.9f);
        playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1f, 0.8f);
        if (level() instanceof ServerLevel sl) {
            Vec3 c = position().add(0, type.height * 0.6, 0);
            sl.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 16, type.width * 0.3, 0.4, type.width * 0.3, 0.2);
        }
        player.displayClientMessage(Component.translatable("message.modernarms.vehicle.upgrade_installed",
                Component.translatable(u.item().getDescriptionId())), true);
    }

    /** Fits an upgrade in the workshop (paid for there): false if it does not fit this vehicle or is already on. */
    public boolean fitUpgrade(VehicleUpgrade u) {
        if (u.type != type || has(u)) return false;
        float hpShare = getHealth() / maxHealth();
        VehicleWeapon before = currentWeapon();
        entityData.set(UPGRADES, upgrades() | u.bit());
        setHealth(hpShare * maxHealth());
        if (currentWeapon() != before) entityData.set(WEAPON, 0);
        playSound(SoundEvents.ANVIL_USE, 0.8f, 0.9f);
        playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1f, 0.8f);
        if (level() instanceof ServerLevel sl) {
            Vec3 c = position().add(0, type.height * 0.6, 0);
            sl.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 16, type.width * 0.3, 0.4, type.width * 0.3, 0.2);
        }
        return true;
    }

    /** Takes the most recently added (highest) upgrade off again and hands the kit back. */
    private void uninstall(Player player, ItemStack kit, InteractionHand hand) {
        VehicleUpgrade last = null;
        for (VehicleUpgrade u : VehicleUpgrade.values()) if (has(u)) last = u;
        if (last == null) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.no_upgrades"), true);
            return;
        }
        float hpShare = getHealth() / maxHealth();
        // ammunition for a removed weapon comes back out as items
        for (VehicleWeapon w : weapons()) {
            int n = getAmmo(w);
            entityData.set(UPGRADES, upgrades() & ~last.bit());
            if (!weapons().contains(w) && n > 0) {
                ItemStack ammo = new ItemStack(BuiltInRegistries.ITEM.get(ModernArms.id(w.ammoItem)), n);
                if (!player.getInventory().add(ammo)) spawnAtLocation(ammo);
                setAmmo(w, 0);
            }
            entityData.set(UPGRADES, upgrades() | last.bit());
        }
        entityData.set(UPGRADES, upgrades() & ~last.bit());
        if (!hasSmoke() && !hasFlares() && smokeSalvos() > 0) {
            ItemStack cans = new ItemStack("flare_dispenser".equals(last.itemId) ? ModItems.DECOY_FLARE.get() : ModItems.SMOKE_CANISTER.get(), smokeSalvos());
            if (!player.getInventory().add(cans)) spawnAtLocation(cans);
            entityData.set(SMOKE, 0);
        }
        entityData.set(WEAPON, 0);
        setFuel(getFuel());
        setHealth(hpShare * maxHealth());
        ItemStack back = new ItemStack(last.item());
        if (!player.getInventory().add(back)) spawnAtLocation(back);
        kit.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        playSound(SoundEvents.IRON_TRAPDOOR_OPEN, 1f, 0.8f);
        player.displayClientMessage(Component.translatable("message.modernarms.vehicle.upgrade_removed",
                Component.translatable(last.item().getDescriptionId())), true);
    }

    /** An engineer patches the vehicle up by this share of its health, working from where he stands. */
    public void fieldRepair(float share, Vec3 from) {
        if (getHealth() >= maxHealth()) return;
        setHealth(Math.min(maxHealth(), getHealth() + maxHealth() * share));
        playSound(SoundEvents.ANVIL_USE, 0.6f, 1.3f);
        if (level() instanceof ServerLevel sl) {
            Vec3 c = from.add(position().add(0, type.height * 0.4, 0).subtract(from).normalize());
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 8, 0.2, 0.2, 0.2, 0.1);
        }
    }

    private void repair(Player player, ItemStack kit, InteractionHand hand) {
        if (getHealth() >= maxHealth()) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.intact"), true);
            return;
        }
        if (player.getCooldowns().isOnCooldown(kit.getItem())) return;
        setHealth(getHealth() + maxHealth() * 0.2f);
        kit.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        player.getCooldowns().addCooldown(kit.getItem(), 30);
        playSound(SoundEvents.ANVIL_USE, 0.7f, 1.2f);
        if (level() instanceof ServerLevel sl) {
            Vec3 c = position().add(0, type.height * 0.6, 0);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 12, type.width * 0.3, 0.3, type.width * 0.3, 0.1);
        }
        player.displayClientMessage(Component.translatable("message.modernarms.vehicle.repaired",
                Math.round(100 * getHealth() / maxHealth())), true);
    }

    private void pickUp(Player player) {
        if (isVehicle()) return;
        if (type.defense) {
            player.displayClientMessage(Component.translatable("message.modernarms.defense.fixed"), true);
            return;
        }
        if (getHealth() < maxHealth() * 0.5f) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.too_damaged"), true);
            return;
        }
        ItemStack item = new ItemStack(ModItems.VEHICLES.get(type).get());
        CompoundTag data = new CompoundTag();
        CompoundTag v = new CompoundTag();
        saveState(v);
        data.put(ITEM_TAG, v);
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        if (!player.getInventory().add(item)) spawnAtLocation(item);
        playSound(SoundEvents.ITEM_PICKUP, 1f, 0.6f);
        discard();
    }

    // ------------------------------------------------------------------ passengers

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        if (enemyCrewAboard()) {
            de.modernarms.nation.Nation n = nation();
            boolean own = n != null ? passenger instanceof de.modernarms.entity.NationSoldierEntity s && s.nation() == n
                    : passenger instanceof de.modernarms.entity.MercenaryEntity;
            if (!own) return false;
        }
        return getPassengers().size() < type.seats.size() && tower() == null;
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        Entity first = getFirstPassenger();
        if (first instanceof Player p) return p;
        // a soldier in the first seat drives (not an emplacement's crew, nor anyone in a drone)
        if (first instanceof VehicleCrew && first instanceof LivingEntity le && !type.emplacement && !type.remote) return le;
        return null;
    }

    /** The computer-controlled driver, if the vehicle has one. */
    @Nullable
    public VehicleCrew aiDriver() {
        return getControllingPassenger() instanceof VehicleCrew c && !(c instanceof Player) ? c : null;
    }

    // ------------------------------------------------------------------ soldiers at the wheel

    private static java.lang.reflect.Field passengersField;

    /** Puts the passengers in this order (seat 0 drives); vanilla would always seat a player at the wheel. */
    private void seatInOrder(List<Entity> order) {
        try {
            if (passengersField == null) {
                passengersField = Entity.class.getDeclaredField("passengers");
                passengersField.setAccessible(true);
            }
            passengersField.set(this, com.google.common.collect.ImmutableList.copyOf(order));
        } catch (ReflectiveOperationException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot reorder vehicle seats", e);
            return;
        }
        // whoever moved seats starts with the trigger released
        firing = false;
        pilotFiring = false;
        designated = null;
    }

    /** The seat a commander takes beside a soldier driver: the gun station, or else the seat next to the driver. */
    private int companionSeat() {
        return type.gunnerSeat > 0 ? type.gunnerSeat : 1;
    }

    /** Server: the player gets in beside their soldier at the wheel (sneak + use), in the gunner's seat. */
    private void boardAsCrew(Player player) {
        if (getPassengers().size() >= type.seats.size()) {
            player.displayClientMessage(Component.translatable("message.modernarms.vehicle.full"), true);
            return;
        }
        if (!player.startRiding(this, true)) return; // (forced: the player is sneaking)
        List<Entity> order = new java.util.ArrayList<>(getPassengers());
        order.remove(player);
        order.add(Math.min(companionSeat(), order.size()), player);
        seatInOrder(order);
        player.displayClientMessage(Component.translatable("message.modernarms.crew.aboard"), true);
    }

    /** Server: the commander aboard gives the soldier at the wheel an order, or swaps seats with a soldier. */
    public void crewOrder(ServerPlayer sp, de.modernarms.network.CrewOrderPayload.Action action, Vec3 at) {
        if (type.emplacement || type.remote || !hasPassenger(sp)) return;
        if (action == de.modernarms.network.CrewOrderPayload.Action.SWAP) {
            swapWheel(sp);
            return;
        }
        VehicleCrew crew = aiDriver();
        if (crew == null || !crew.commandedBy(sp)) {
            sp.displayClientMessage(Component.translatable(getControllingPassenger() == sp ? "message.modernarms.crew.you_drive"
                    : "message.modernarms.crew.no_driver"), true);
            return;
        }
        if (action == de.modernarms.network.CrewOrderPayload.Action.DRIVE && at.distanceTo(position()) < 640) {
            crew.orderDrive(this, at);
            if (level() instanceof ServerLevel sl) {
                for (int i = 0; i < 12; i++) {
                    double a = i * Math.PI / 6;
                    sl.sendParticles(sp, ParticleTypes.HAPPY_VILLAGER, true, at.x + Math.cos(a) * 1.5, at.y + 0.3, at.z + Math.sin(a) * 1.5, 1, 0, 0.2, 0, 0);
                }
            }
            sp.displayClientMessage(Component.translatable(type.aircraft ? "message.modernarms.crew.fly_to" : "message.modernarms.crew.drive_to",
                    (int) Math.round(Math.hypot(at.x - getX(), at.z - getZ()))), true);
        } else {
            crew.orderDrive(this, null);
            sp.displayClientMessage(Component.translatable(type.fixedWing && !onGround() ? "message.modernarms.crew.circle"
                    : type.aircraft && !onGround() ? "message.modernarms.crew.land" : "message.modernarms.crew.halt"), true);
        }
        playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.3f, 1.6f);
    }

    /** Server: the commander takes the wheel from their soldier, or hands it to one of their soldiers aboard. */
    private void swapWheel(ServerPlayer sp) {
        List<Entity> order = new java.util.ArrayList<>(getPassengers());
        int me = order.indexOf(sp);
        int other = -1;
        if (me == 0) {
            // hand over: the gunner if a soldier sits there, else the first soldier aboard
            LivingEntity g = gunnerSeatOccupant();
            if (g instanceof VehicleCrew c && c.commandedBy(sp)) other = order.indexOf(g);
            else for (int i = 1; i < order.size() && other < 0; i++)
                if (order.get(i) instanceof VehicleCrew c && !(order.get(i) instanceof Player) && c.commandedBy(sp)) other = i;
        } else if (aiDriver() != null && aiDriver().commandedBy(sp)) other = 0;
        if (other < 0) {
            sp.displayClientMessage(Component.translatable(me == 0 ? "message.modernarms.crew.nobody_to_drive"
                    : "message.modernarms.crew.no_driver"), true);
            return;
        }
        Entity o = order.get(other);
        order.set(other, sp);
        order.set(me, o);
        seatInOrder(order);
        sp.displayClientMessage(Component.translatable(me == 0 ? "message.modernarms.crew.handed_over" : "message.modernarms.crew.took_over",
                o.getDisplayName()), true);
        playSound(SoundEvents.ARMOR_EQUIP_GENERIC.value(), 0.6f, 1f);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, net.minecraft.world.entity.EntityDimensions dims, float scale) {
        // forced aboard something with no seat (a drone, by command): sit on the hull's top
        if (type.seats.isEmpty()) return super.getPassengerAttachmentPoint(passenger, dims, scale);
        int i = Math.max(0, getPassengers().indexOf(passenger));
        Vec3 seat = type.seats.get(Math.min(i, type.seats.size() - 1));
        double smooth = level().isClientSide && visualInit ? visualY - getY() : 0;
        if (type.emplacement) {
            // the crew stays behind the gun as it swings round
            Vec3 ring = rotate(type.turretRing, getYRot());
            return ring.add(rotate(seat.subtract(type.turretRing), turretYaw)).add(0, smooth, 0);
        }
        if (type.aircraft && level().isClientSide && (tiltPitch != 0f || tiltRoll != 0f)) seat = pitchAndRoll(seat, tiltPitch, tiltRoll);
        return rotate(seat, getYRot()).add(0, smooth, 0);
    }

    /**
     * A point of the airframe as the renderer tilts it (nose up or down, banked): the seats go with the cockpit, or
     * on a long aircraft the pilot's eye would end up in the roof or the floor as the nose pitches.
     */
    public static Vec3 pitchAndRoll(Vec3 p, float pitch, float roll) {
        double r = roll * Mth.DEG_TO_RAD, cr = Math.cos(r), sr = Math.sin(r);
        // design x runs the other way to the renderer's (its mesh is mirrored): the roll turns it the other way round
        double x = p.x * cr + p.y * sr, y = -p.x * sr + p.y * cr, z = p.z;
        double a = -pitch * Mth.DEG_TO_RAD, ca = Math.cos(a), sa = Math.sin(a);
        return new Vec3(x, y * ca - z * sa, y * sa + z * ca);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        if (passenger instanceof LivingEntity le) {
            le.yBodyRot = type.emplacement ? turretYaw : getYRot();
            le.yBodyRotO = type.emplacement ? prevTurretYaw : yRotO;
        }
    }

    @Override
    public void onPassengerTurned(Entity passenger) {
        if (passenger instanceof LivingEntity le) le.setYBodyRot(type.emplacement ? turretYaw : getYRot());
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        // ejection seat: straight up out of the cockpit, well clear of the tail
        if (type.jet() && !landed()) return position().add(0, type.height + 1.5, 0);
        double side = type.width / 2.0 + 0.7;
        Vec3[] tries = {new Vec3(-side, 0, 0), new Vec3(side, 0, 0), new Vec3(0, 0, -type.length / 2 - 0.8),
                new Vec3(0, 0, type.length / 2 + 0.8)};
        for (Vec3 t : tries) {
            Vec3 p = position().add(rotate(t, getYRot()));
            for (int dy = 0; dy <= 2; dy++) {
                Vec3 v = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), BlockPos.containing(p).above(dy), true);
                if (v != null) return v;
            }
        }
        // afloat: over the side into the water
        if (type.draft > 0 && isInWater()) return position().add(rotate(tries[0], getYRot())).add(0, type.draft, 0);
        return new Vec3(getX(), getBoundingBox().maxY, getZ());
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        // the thermal sight's night vision goes with the seat
        if ((hasKit("mast_sight") || thermalOn()) && !level().isClientSide) dropSightVision(passenger);
        // the crew moves up a seat: whoever lands in a station starts with the trigger released
        firing = false;
        designated = null;
        pilotFiring = false;
    }

    // ------------------------------------------------------------------ entity plumbing

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean canCollideWith(Entity other) {
        if (other instanceof VehiclePart p && p.getParent() == this) return false;
        if (other instanceof VehicleEntity v && (v.tower() == this || tower() == v)) return false;
        return super.canCollideWith(other);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public float maxUpStep() {
        return type.stepHeight;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(ModItems.VEHICLES.get(type).get());
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x; lerpY = y; lerpZ = z; lerpYRot = yRot;
        lerpSteps = 10;
    }

    @Override
    public double lerpTargetX() { return lerpSteps > 0 ? lerpX : getX(); }

    @Override
    public double lerpTargetY() { return lerpSteps > 0 ? lerpY : getY(); }

    @Override
    public double lerpTargetZ() { return lerpSteps > 0 ? lerpZ : getZ(); }

    @Override
    public float lerpTargetYRot() { return lerpSteps > 0 ? (float) lerpYRot : getYRot(); }

    private void tickLerp() {
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
        }
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, getXRot());
            lerpSteps--;
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        double r = type.aircraft ? 256 : 160;
        return d < r * r;
    }

    /** Wings and rotor reach far past the hitbox: keep drawing the vehicle while any of it is on screen. */
    @Override
    public AABB getBoundingBoxForCulling() {
        double h = type.span / 2 + 1;
        return new AABB(getX() - h, getY() - h * 0.5, getZ() - h, getX() + h, getY() + type.height + h * 0.5, getZ() + h);
    }

    private void saveState(CompoundTag tag) {
        tag.putFloat("Health", getHealth());
        tag.putFloat("Fuel", getFuel());
        tag.put("Ammo", entityData.get(AMMO).copy());
        tag.putInt("Upgrades", upgrades());
        if (camo() != Camo.STANDARD) tag.putString("Camo", camo().name());
        tag.putInt("Weapon", entityData.get(WEAPON));
        tag.putBoolean("Light", lightOn());
        tag.putInt("Smoke", smokeSalvos());
        tag.putInt("PodFired", entityData.get(POD_FIRED));
        if (type.ability == VehicleType.Ability.SUPPLY) {
            tag.putInt("Supplies", supplies());
            tag.putBoolean("SupplyOpen", supplyOpen());
        }
    }

    public void loadState(CompoundTag tag) {
        entityData.set(UPGRADES, tag.getInt("Upgrades"));
        setCamo(Camo.of(tag.getString("Camo")));
        setHealth(tag.contains("Health") ? tag.getFloat("Health") : maxHealth());
        setFuel(tag.getFloat("Fuel"));
        entityData.set(AMMO, tag.getCompound("Ammo").copy());
        entityData.set(WEAPON, tag.getInt("Weapon"));
        entityData.set(LIGHT, tag.getBoolean("Light"));
        entityData.set(SMOKE, tag.getInt("Smoke"));
        entityData.set(POD_FIRED, Mth.clamp(tag.getInt("PodFired"), 0, POD_TUBES - 1));
        if (type.ability == VehicleType.Ability.SUPPLY) {
            setSupplies(tag.getInt("Supplies"));
            entityData.set(SUPPLY_OPEN, tag.getBoolean("SupplyOpen"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        saveState(tag);
        tag.putFloat("Turret", turretYaw);
        tag.putBoolean("Thermal", thermalOn());
        tag.putBoolean("Sensor", sensorOn());
        if (type.fixedWing) tag.putFloat("Throttle", throttle);
        if (afterburnerOn()) tag.putBoolean("Afterburner", true);
        if (type.tiltrotor) {
            tag.putBoolean("TiltForward", tiltForward());
            tag.putFloat("Nacelle", nacelle);
        }
        if (type.remote) {
            tag.putBoolean("Orbit", orbiting());
            if (terminal != null) tag.putLong("Terminal", terminal.asLong());
            if (fpvPilot != null) tag.putUUID("FpvPilot", fpvPilot);
        }
        if (towerId != null) tag.putUUID("TowedBy", towerId);
        if (!faction.isEmpty()) tag.putString("Faction", faction);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        loadState(tag);
        faction = tag.getString("Faction");
        turretYaw = prevTurretYaw = tag.getFloat("Turret");
        entityData.set(THERMAL, tag.getBoolean("Thermal"));
        entityData.set(SENSOR, tag.getBoolean("Sensor"));
        throttle = tag.getFloat("Throttle");
        entityData.set(AFTERBURNER, tag.getBoolean("Afterburner"));
        entityData.set(TILT_FWD, tag.getBoolean("TiltForward"));
        nacelle = prevNacelle = tag.getFloat("Nacelle");
        entityData.set(ORBIT, tag.getBoolean("Orbit"));
        terminal = tag.contains("Terminal") ? BlockPos.of(tag.getLong("Terminal")) : null;
        fpvPilot = tag.hasUUID("FpvPilot") ? tag.getUUID("FpvPilot") : null;
        towerId = tag.hasUUID("TowedBy") ? tag.getUUID("TowedBy") : null;
    }
}
