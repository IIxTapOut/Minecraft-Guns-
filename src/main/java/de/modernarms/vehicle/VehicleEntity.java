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
    private static final EntityDataAccessor<Integer> WEAPON = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HURT = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LIGHT = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.BOOLEAN);

    public static final String ITEM_TAG = "Vehicle";

    public final VehicleType type;
    private final VehiclePart[] parts;

    // driver input (written by the client of the driver)
    public float inputForward, inputSteer;
    public boolean inputBrake;

    /** Signed speed along the hull's forward axis, blocks per tick (simulated by the controlling side). */
    private double speed;
    // turret: world yaw, gun pitch (Minecraft convention: positive = down)
    public float turretYaw, prevTurretYaw, gunPitch, prevGunPitch;
    // client visuals
    public float wheelSpin, prevWheelSpin, steer, prevSteer, tiltPitch, prevTiltPitch, tiltRoll, prevTiltRoll;
    public double visualY, prevVisualY;
    private boolean visualInit;
    // server
    private boolean firing;
    private float shotTimer;
    private int shotsFired;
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
        b.define(WEAPON, 0);
        b.define(HURT, 0);
        b.define(LIGHT, false);
    }

    /** Fresh vehicle from the crafting table: full health, a splash of fuel, no ammunition. */
    public void initNew() {
        setHealth(maxHealth());
        setFuel(Math.min(type.fuelCapacity, 10f));
    }

    // ------------------------------------------------------------------ state

    public float getHealth() { return entityData.get(HEALTH); }

    public void setHealth(float h) { entityData.set(HEALTH, Mth.clamp(h, 0f, maxHealth())); }

    public float getFuel() { return entityData.get(FUEL); }

    public void setFuel(float f) { entityData.set(FUEL, Mth.clamp(f, 0f, fuelCapacity())); }

    public float fuelCapacity() { return type.fuelCapacity + (has(VehicleUpgrade.JEEP_FUEL_RACK) ? 40f : 0f); }

    public float maxHealth() { return type.maxHealth * (has(VehicleUpgrade.JEEP_ARMOR) ? 1.3f : 1f); }

    /** Armour class against bullets: the jeep's armour kit stops ordinary rifle rounds, not AP or .50 cal. */
    public float armorClass() { return has(VehicleUpgrade.JEEP_ARMOR) ? Math.max(type.armorClass, 0.6f) : type.armorClass; }

    public double maxSpeed() { return type.maxSpeed * (has(VehicleUpgrade.JEEP_ARMOR) ? 0.9 : 1.0); }

    public boolean has(VehicleUpgrade u) { return u.type == type && u.in(upgrades()); }

    public boolean lightOn() { return entityData.get(LIGHT); }

    public int getAmmo(VehicleWeapon w) { return entityData.get(AMMO).getInt(w.ammoItem); }

    public void setAmmo(VehicleWeapon w, int n) {
        CompoundTag t = entityData.get(AMMO).copy();
        t.putInt(w.ammoItem, Math.max(0, n));
        entityData.set(AMMO, t);
    }

    public int upgrades() { return entityData.get(UPGRADES); }

    public List<VehicleWeapon> weapons() {
        if (has(VehicleUpgrade.JEEP_GRENADE_LAUNCHER)) return List.of(VehicleWeapon.GL40);
        return type.weapons;
    }

    public VehicleWeapon currentWeapon() {
        List<VehicleWeapon> w = weapons();
        return w.get(Math.floorMod(entityData.get(WEAPON), w.size()));
    }

    public int hurtTicks() { return entityData.get(HURT); }

    public double speed() { return speed; }

    public boolean engineRunning() { return getControllingPassenger() != null && getFuel() > 0 && !engineDrowned(); }

    private boolean engineDrowned() {
        return getFluidHeight(net.minecraft.tags.FluidTags.WATER) > type.height * 0.55;
    }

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

    public Vec3 gunDirection() {
        return Vec3.directionFromRotation(gunPitch, turretYaw);
    }

    public Vec3 muzzlePos() {
        return worldPoint(type.gunPivot).add(gunDirection().scale(type.muzzle));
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
        Vec3 now = position();
        prevMeasuredSpeed = measuredSpeed;
        measuredSpeed = lastPos == null ? 0 : Math.sqrt(Mth.square(now.x - lastPos.x) + Mth.square(now.z - lastPos.z));
        if (measuredSpeed > 2.5) measuredSpeed = prevMeasuredSpeed = 0; // teleported, not driven
        lastPos = now;
        super.tick();
        tickLerp();
        if (isControlledByLocalInstance()) {
            if (getControllingPassenger() == null) {
                inputForward = inputSteer = 0;
                inputBrake = true;
            }
            drive();
        } else {
            setDeltaMovement(Vec3.ZERO);
        }
        updateParts();
        updateTurret();
        if (level().isClientSide) clientTick();
        else serverTick();
    }

    private void drive() {
        boolean engine = getFuel() > 0 && !engineDrowned() && getControllingPassenger() != null;
        float throttle = engine ? inputForward : 0f;
        double max = maxSpeed(), maxRev = max * 0.4;
        if (throttle > 0) speed += (speed < 0 ? type.brake : type.accel * (1.0 - 0.5 * Math.max(0, speed) / max)) * throttle;
        else if (throttle < 0) speed += (speed > 0 ? type.brake : type.accel * 0.6) * throttle;
        else speed = approach(speed * 0.992, 0, 0.0025);
        if (inputBrake) speed = approach(speed, 0, type.brake * 1.4);
        if (isInWater()) speed = Mth.clamp(speed * 0.93, -0.12, 0.18);
        speed = Mth.clamp(speed, -maxRev, max);
        if (!onGround() && getDeltaMovement().y < -0.2) speed *= 0.995;

        // steering: wheels need speed to turn the vehicle, tracks can turn on the spot
        float rate;
        if (type.tracked) rate = type.turnRate * (Math.abs(speed) < 0.03 ? 1f : 0.8f);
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
        if (isInWater()) vy = Math.max(vy, -0.05) + 0.01;
        setDeltaMovement(dx, vy, dz);
        move(MoverType.SELF, getDeltaMovement());
        if (horizontalCollision) {
            double moved = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getZ() - zo));
            if (moved < Math.abs(speed) * 0.5) {
                // hit a wall: the side that simulates the vehicle knows best how hard
                double impact = Math.abs(speed) - moved;
                if (impact > 0.3) {
                    if (level().isClientSide) net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                            new de.modernarms.network.VehicleActionPayload(de.modernarms.network.VehicleActionPayload.Action.CRASH, true, (float) impact));
                    else crash((float) impact);
                }
                speed *= 0.4;
            }
        }
    }

    private static double approach(double v, double target, double step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    private void updateTurret() {
        prevTurretYaw = turretYaw;
        prevGunPitch = gunPitch;
        Entity d = getControllingPassenger();
        if (d == null) {
            // unmanned: the turret settles back to the front so every client ends up showing the same thing
            turretYaw = Mth.approachDegrees(turretYaw + getYRot() - yRotO, getYRot(), type.traverse * 0.25f);
            gunPitch = (float) approach(gunPitch, 0, type.elevationSpeed);
            return;
        }
        turretYaw = Mth.approachDegrees(turretYaw, d.getYRot(), type.traverse);
        float target = Mth.clamp(d.getXRot(), -type.maxElevation, type.maxDepression);
        gunPitch = (float) approach(gunPitch, target, type.elevationSpeed);
    }

    // ------------------------------------------------------------------ client visuals

    private void clientTick() {
        prevWheelSpin = wheelSpin;
        prevSteer = steer;
        prevTiltPitch = tiltPitch;
        prevTiltRoll = tiltRoll;
        prevVisualY = visualY;
        double fwdSpeed = isControlledByLocalInstance() ? speed
                : measuredSpeed * Math.signum(forward(getYRot()).dot(new Vec3(getX() - xo, 0, getZ() - zo)) + 1e-9);
        wheelSpin += (float) (fwdSpeed / type.wheelRadius * Mth.RAD_TO_DEG);
        float steerTarget = isControlledByLocalInstance() ? -inputSteer * 28f : Mth.clamp((getYRot() - yRotO) * 6f, -28f, 28f);
        steer += (steerTarget - steer) * 0.35f;
        // smooth out the step-ups so the hull and the camera glide over block edges
        if (!visualInit || Math.abs(getY() - visualY) > 2.5) {
            visualY = prevVisualY = getY();
            visualInit = true;
        } else {
            visualY += (getY() - visualY) * 0.35;
        }
        // tilt from the ground under the wheels
        double hf = groundAt(0, type.axle), hb = groundAt(0, -type.axle);
        double hl = groundAt(-type.halfTrack, 0), hr = groundAt(type.halfTrack, 0);
        float tp = (float) Math.toDegrees(Math.atan2(hf - hb, type.axle * 2));
        float tr = (float) Math.toDegrees(Math.atan2(hl - hr, type.halfTrack * 2));
        tiltPitch += (Mth.clamp(tp, -32f, 32f) - tiltPitch) * 0.3f;
        tiltRoll += (Mth.clamp(tr, -28f, 28f) - tiltRoll) * 0.3f;
        // exhaust and damage smoke
        if (engineRunning() && tickCount % 3 == 0) {
            Vec3 ex = worldPoint(new Vec3(type.halfTrack * 0.8, 0.55, -type.length / 2 + 0.1));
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
        if (entityData.get(HURT) > 0) entityData.set(HURT, entityData.get(HURT) - 1);
        if (engineRunning()) {
            float load = (float) Mth.clamp(smoothSpeed / maxSpeed(), 0, 1.3);
            setFuel(getFuel() - type.idleFuel - type.fuelPerTick * load);
        }
        if (!firing || getControllingPassenger() == null) shotTimer = Math.max(0f, shotTimer - 1f);
        else tickWeapons();
        smoothSpeed += (measuredSpeed - smoothSpeed) * 0.35;
        if (smoothSpeed > 0.18 && tickCount % 2 == 0) ram();
        if (isInLava()) hurt(damageSources().lava(), 4f);
        if (has(VehicleUpgrade.JEEP_BULLBAR) && smoothSpeed > 0.1) clearFoliage();
        tickLight();
    }

    /** Hitting a wall at speed: the vehicle takes the blow (a bull bar takes it instead), the crew gets shaken. */
    public void crash(float impact) {
        impact = Math.min(impact, 1.2f);
        level().playSound(null, getX(), getY() + 0.8, getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, Math.min(1f, impact * 1.5f), 0.6f);
        if (has(VehicleUpgrade.JEEP_BULLBAR)) return;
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
        boolean on = lightOn() && has(VehicleUpgrade.JEEP_SEARCHLIGHT) && getControllingPassenger() != null;
        if (!on) {
            clearLight();
            return;
        }
        if (tickCount % 2 != 0) return;
        Vec3 from = worldPoint(new Vec3(0.55, 2.0, 0.95));
        Vec3 dir = Vec3.directionFromRotation(Math.max(8f, getXRot()), getYRot());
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

    public void toggleLight(Player p) {
        if (!has(VehicleUpgrade.JEEP_SEARCHLIGHT)) return;
        entityData.set(LIGHT, !lightOn());
        level().playSound(null, getX(), getY() + 1.5, getZ(), SoundEvents.LEVER_CLICK, SoundSource.NEUTRAL, 0.5f, lightOn() ? 1.6f : 1.2f);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) clearLight();
        super.remove(reason);
    }

    private void ram() {
        Vec3 fwd = forward(getYRot());
        AABB area = fullBounds().inflate(0.4, 0, 0.4);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !hasPassenger(e) && !e.isSpectator())) {
            Vec3 to = e.position().subtract(position());
            if (to.dot(fwd) * Math.signum(speedSign()) < type.length * 0.25) continue; // only what is in front (or behind when reversing)
            float dmg = (float) (smoothSpeed * (type.tracked ? 60 : 32) * (has(VehicleUpgrade.JEEP_BULLBAR) ? 1.8 : 1.0));
            Entity driver = getControllingPassenger();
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

    public void cycleWeapon(Player p) {
        if (weapons().size() < 2) return;
        entityData.set(WEAPON, Math.floorMod(entityData.get(WEAPON) + 1, weapons().size()));
        p.displayClientMessage(Component.translatable("message.modernarms.vehicle.weapon",
                Component.translatable("vehicle_weapon.modernarms." + currentWeapon().id)), true);
        shotTimer = Math.max(shotTimer, 6f);
    }

    private void tickWeapons() {
        VehicleWeapon w = currentWeapon();
        shotTimer -= 1f;
        if (shotTimer > 0) return;
        if (getAmmo(w) <= 0) {
            level().playSound(null, getX(), getY() + 1, getZ(), ModSounds.DRY_FIRE.get(), SoundSource.PLAYERS, 1f, 0.8f);
            firing = false;
            shotTimer = 0;
            return;
        }
        fire(w);
        shotTimer += w.ticksPerShot();
    }

    private void fire(VehicleWeapon w) {
        if (!(level() instanceof ServerLevel sl) || !(getControllingPassenger() instanceof LivingEntity driver)) return;
        boolean infinite = driver instanceof ServerPlayer sp && GunServerHandler.infiniteAmmo(sp);
        if (!infinite) setAmmo(w, getAmmo(w) - 1);
        Vec3 muzzle = muzzlePos();
        Vec3 dir = GunServerHandler.applySpread(gunDirection(), w.spread, random);
        if (w.shell != null) {
            sl.addFreshEntity(new ShellEntity(sl, driver, w.shell, muzzle, dir.scale(w.velocity)));
            sl.playSound(null, muzzle.x, muzzle.y, muzzle.z, ModSounds.VEHICLE_GL.get(), SoundSource.PLAYERS, 3f, 0.95f + random.nextFloat() * 0.1f);
            sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 4, 0.05, 0.05, 0.05, 0.02);
            de.modernarms.gun.NoiseHandler.noise(sl, driver, muzzle, 48);
            if (driver instanceof ServerPlayer sp) de.modernarms.network.ModNetwork.sendTo(sp,
                    new de.modernarms.network.RecoilPayload(0.8f, (random.nextFloat() - 0.5f) * 0.4f));
            return;
        }
        BulletEntity b = new BulletEntity(sl, driver, w.damage, w.armorPen, 1.5f, w.range, 0.25f);
        b.setDiameter(12.7f);
        if (shotsFired++ % 4 == 0) b.setKind(AmmoKind.TRACER);
        b.launch(muzzle, dir, w.velocity);
        sl.addFreshEntity(b);
        GunServerHandler.playShotSound(sl, driver, Guns.BARRETT_M82, ModSounds.VEHICLE_HMG.get(), 7f, false,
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
        if (source.getDirectEntity() instanceof BulletEntity && armorClass() > 0.1f && dmg < amount * 0.1f) {
            playSound(ModSounds.ARMOR_RICOCHET.get(), 0.9f, 0.9f + random.nextFloat() * 0.25f);
            if (level() instanceof ServerLevel sl) {
                Vec3 at = source.getDirectEntity().position();
                sl.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.05, 0.05, 0.05, 0.25);
            }
        }
        if (dmg <= 0f) return false;
        setHealth(getHealth() - dmg);
        entityData.set(HURT, 8);
        gameEvent(net.minecraft.world.level.gameevent.GameEvent.ENTITY_DAMAGE, attacker);
        if (getHealth() <= 0f) destroy(source);
        return true;
    }

    public float damageFactor(DamageSource source) {
        if (source instanceof de.modernarms.entity.BulletDamageSource b) return bulletFactor(b.armorPenetration());
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return type.explosionFactor;
        if (source.is(DamageTypeTags.IS_FIRE)) return type.tracked ? 0.1f : 0.3f;
        if (source.is(DamageTypeTags.IS_FALL)) return 1f;
        if (source.is(net.minecraft.world.damagesource.DamageTypes.CACTUS) || source.is(net.minecraft.world.damagesource.DamageTypes.SWEET_BERRY_BUSH)) return 0f;
        if (source.getDirectEntity() instanceof LivingEntity) return armorClass() > 0.1f ? 0.03f : 0.4f;
        return 0.5f;
    }

    /** Chance that a bullet aimed at this rider is stopped by the vehicle (door plates, gun shield, hull). */
    public float crewCover(LivingEntity rider) {
        if (type.tracked) return 1f;
        if (!has(VehicleUpgrade.JEEP_ARMOR)) return 0f;
        int seat = getPassengers().indexOf(rider);
        return seat <= 1 ? 0.6f : 0.4f;
    }

    /**
     * Share of a bullet's damage that gets through. Soft-skinned vehicles take most of it; armour stops rounds whose
     * penetration is clearly below its class and only lets a little through when it is close.
     */
    public float bulletFactor(float penetration) {
        float cls = armorClass();
        if (cls <= 0.1f) return 0.6f;
        if (penetration >= cls) return 0.25f;
        return penetration + 0.3f >= cls ? 0.03f : 0f;
    }

    private void destroy(DamageSource cause) {
        wrecked = true; // its own blast must not hit it again
        Vec3 c = position().add(0, type.height * 0.5, 0);
        ejectPassengers();
        level().explode(this, c.x, c.y, c.z, type.tracked ? 4f : 2.6f, Level.ExplosionInteraction.NONE);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 40, type.width * 0.4, 0.6, type.width * 0.4, 0.05);
            sl.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 30, type.width * 0.4, 0.4, type.width * 0.4, 0.05);
            // salvage: some scrap metal and, with luck, the engine
            spawnAtLocation(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 4 + random.nextInt(6)));
            if (random.nextFloat() < 0.35f) spawnAtLocation(new ItemStack(ModItems.ENGINE.get()));
        }
        discard();
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (distance > 3.5f) hurt(damageSources().fall(), (distance - 3.5f) * 5f);
        return false;
    }

    // ------------------------------------------------------------------ interaction

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        boolean client = level().isClientSide;
        if (st.getItem() instanceof JerryCanItem) {
            if (!client) refuel(player, st);
            return InteractionResult.sidedSuccess(client);
        }
        VehicleWeapon ammoFor = weaponForAmmo(st);
        if (ammoFor != null) {
            if (!client) loadAmmo(player, st, ammoFor);
            return InteractionResult.sidedSuccess(client);
        }
        if (st.getItem() instanceof UpgradeItem up) {
            if (!client) install(player, st, up.upgrade);
            return InteractionResult.sidedSuccess(client);
        }
        if (st.is(ModItems.TOOLKIT.get())) {
            if (!client) {
                if (player.isSecondaryUseActive()) uninstall(player, st, hand);
                else repair(player, st, hand);
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (player.isSecondaryUseActive()) {
            if (st.isEmpty() && !client) pickUp(player);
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

    private void install(Player player, ItemStack st, VehicleUpgrade u) {
        if (u.type != type) {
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
        return getPassengers().size() < type.seats.size();
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, net.minecraft.world.entity.EntityDimensions dims, float scale) {
        int i = Math.max(0, getPassengers().indexOf(passenger));
        Vec3 seat = type.seats.get(Math.min(i, type.seats.size() - 1));
        double smooth = level().isClientSide && visualInit ? visualY - getY() : 0;
        return rotate(seat, getYRot()).add(0, smooth, 0);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        if (passenger instanceof LivingEntity le) {
            le.yBodyRot = getYRot();
            le.yBodyRotO = yRotO;
        }
    }

    @Override
    public void onPassengerTurned(Entity passenger) {
        if (passenger instanceof LivingEntity le) le.setYBodyRot(getYRot());
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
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
        return new Vec3(getX(), getBoundingBox().maxY, getZ());
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (getPassengers().isEmpty()) firing = false;
    }

    // ------------------------------------------------------------------ entity plumbing

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean canCollideWith(Entity other) {
        if (other instanceof VehiclePart p && p.getParent() == this) return false;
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
        return d < 160 * 160;
    }

    private void saveState(CompoundTag tag) {
        tag.putFloat("Health", getHealth());
        tag.putFloat("Fuel", getFuel());
        tag.put("Ammo", entityData.get(AMMO).copy());
        tag.putInt("Upgrades", upgrades());
        tag.putInt("Weapon", entityData.get(WEAPON));
        tag.putBoolean("Light", lightOn());
    }

    public void loadState(CompoundTag tag) {
        entityData.set(UPGRADES, tag.getInt("Upgrades"));
        setHealth(tag.contains("Health") ? tag.getFloat("Health") : maxHealth());
        setFuel(tag.getFloat("Fuel"));
        entityData.set(AMMO, tag.getCompound("Ammo").copy());
        entityData.set(WEAPON, tag.getInt("Weapon"));
        entityData.set(LIGHT, tag.getBoolean("Light"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        saveState(tag);
        tag.putFloat("Turret", turretYaw);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        loadState(tag);
        turretYaw = prevTurretYaw = tag.getFloat("Turret");
    }
}
