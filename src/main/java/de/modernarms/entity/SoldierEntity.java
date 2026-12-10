package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.item.GunItem;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * A soldier recruited at the barracks. It belongs to the player who paid for it, follows them or holds a position,
 * fights hostile mobs and mercenaries with its role's weapon (never its own side: rounds pass through friends), ducks
 * behind cover to reload, and takes orders over the radio: follow, hold, advance, attack a target, mount up in a
 * vehicle - where it works the gun station if it gets that seat - and dismount.
 */
public class SoldierEntity extends PathfinderMob implements ArmedMob, OwnableEntity, de.modernarms.vehicle.VehicleCrew {
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ORDER = SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.INT);
    /** The commander, known to the clients too (their HUD shows whose soldier drives). */
    /** The outpost whose garrison it belongs to (0: none): not the player's to command, not in their squad. */
    private static final EntityDataAccessor<Integer> GARRISON = SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<java.util.Optional<UUID>> OWNER = SynchedEntityData.defineId(SoldierEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    public enum Order { FOLLOW, HOLD }

    @Nullable
    private UUID ownerId;
    /** Where to stand while holding (null while following). */
    @Nullable
    private Vec3 post;
    /** Vehicle the soldier was told to get into. */
    @Nullable
    private VehicleEntity boardTarget;
    /** The guard post of the base it stands on (null: not on guard). */
    @Nullable
    private String guardPost;
    /** A helicopter it flies sets down at its post instead of hovering over it. */
    private boolean landAtPost;
    private int ammo, grenades = 1;
    /** Medic: ticks until the next bandage is ready. */
    private int medicCooldown;
    /** Anti-tank soldier: rockets left for the RPG, and ticks until it can shoulder it again. */
    int rockets;
    private int rocketCooldown;
    /** Radio operator: ticks until the next fire mission, and the one under way (shells still to come). */
    int radioCooldown;
    @Nullable
    private Vec3 strikeAt;
    private int strikeShells, strikeDelay;

    /** RPG: rockets carried, reach (blocks), nearest a target may be, a fresh rocket every this many ticks out of a fight. */
    public static final int MAX_ROCKETS = 3, ROCKET_RANGE = 70, ROCKET_MIN = 8, ROCKET_RESUPPLY = 600;
    /** Ticks it takes to shoulder and aim the launcher, and between two rockets. */
    public static final int ROCKET_AIM = 25, ROCKET_COOLDOWN = 80;
    /** Engineer: how far it looks for damaged vehicles, ticks per repair step and the share each step restores. */
    public static final int REPAIR_RADIUS = 20, REPAIR_TICKS = 30;
    public static final float REPAIR_STEP = 0.1f;
    /** Radio operator: fire missions between these distances, shells per mission, the wait between missions. */
    public static final int RADIO_MIN = 24, RADIO_RANGE = 120, STRIKE_SHELLS = 4, RADIO_COOLDOWN = 1200;
    /** Ticks from the call to the first impact, and between impacts; no shell lands this close to a friend. */
    public static final int STRIKE_DELAY = 60, STRIKE_INTERVAL = 8;
    public static final double DANGER_CLOSE = 12;
    /** Below this share of its health a soldier hit in a fight goes down wounded; at this share it is back on its feet. */
    public static final float WOUNDED_AT = 0.3f, RECOVERED_AT = 0.5f;
    /** Left alone this long (ticks) without being hit again, a wounded soldier patches himself up. */
    public static final int SELF_AID = 400;
    /** How far a soldier goes to fetch a wounded comrade, and how far it drags him away from the threat. */
    public static final double RESCUE_RADIUS = 24, DRAG_DISTANCE = 10;

    /** How far up and down a soldier or mercenary looks for targets (a tower is 6 high). */
    public static final double SEARCH_HEIGHT = 16;

    /** The gunfight goal (for tests: flanking, cover). */
    private GunAttackGoal attackGoal;

    public GunAttackGoal attackGoal() {
        return attackGoal;
    }

    /** Down wounded: lies on the ground, cannot fight or move until a comrade drags him out and patches him up. */
    private boolean wounded;
    /** Ticks since the wounded soldier was last hit. */
    private int woundedQuiet;
    /** The comrade on the way to drag him out (only one at a time). */
    @Nullable
    SoldierEntity rescuer;

    public SoldierEntity(EntityType<? extends SoldierEntity> type, Level level) {
        super(type, level);
        setCanPickUpLoot(false);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.ARMOR, 2.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ROLE, 0);
        b.define(ORDER, 0);
        b.define(OWNER, java.util.Optional.empty());
        b.define(GARRISON, 0);
    }

    // ------------------------------------------------------------------ recruiting

    /** A new soldier of the given role for this player, kitted out and standing at {@code at}. */
    public static SoldierEntity recruit(ServerPlayer owner, SoldierRole role, Vec3 at) {
        ServerLevel sl = owner.serverLevel();
        SoldierEntity s = new SoldierEntity(ModEntities.SOLDIER.get(), sl);
        s.moveTo(at.x, at.y, at.z, owner.getYRot() + 180f, 0f);
        s.setOwner(owner);
        s.setRole(role);
        s.equip(sl.getRandom());
        s.finalizeSpawn(sl, sl.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.MOB_SUMMONED, null);
        sl.addFreshEntity(s);
        return s;
    }

    /**
     * A guard of an outpost's garrison: on the owner's side, but the outpost's, not theirs to command (and not counted
     * against their soldiers). owner may be null (an outpost nobody founded: the tests).
     */
    public static SoldierEntity garrison(ServerLevel sl, @Nullable UUID owner, int outpost, SoldierRole role, Vec3 at, float yaw) {
        SoldierEntity s = new SoldierEntity(ModEntities.SOLDIER.get(), sl);
        s.moveTo(at.x, at.y, at.z, yaw, 0f);
        if (owner != null) {
            s.ownerId = owner;
            s.entityData.set(OWNER, java.util.Optional.of(owner));
        }
        s.entityData.set(GARRISON, outpost);
        s.setRole(role);
        s.equip(sl.getRandom());
        s.finalizeSpawn(sl, sl.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.MOB_SUMMONED, null);
        sl.addFreshEntity(s);
        return s;
    }

    /** The outpost whose garrison this soldier is in (0: none). */
    public int garrison() {
        return entityData.get(GARRISON);
    }

    /** Soldiers this player commands (in loaded chunks of this level); an outpost's garrison is not among them. */
    public static List<SoldierEntity> squad(ServerPlayer owner) {
        List<SoldierEntity> out = new ArrayList<>();
        for (Entity e : owner.serverLevel().getEntities(ModEntities.SOLDIER.get(), s -> owner.getUUID().equals(s.ownerId) && s.isAlive()
                && ((SoldierEntity) s).garrison() == 0))
            out.add((SoldierEntity) e);
        return out;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (OWNER.equals(key) && level().isClientSide) ownerId = entityData.get(OWNER).orElse(null);
    }

    public SoldierRole role() {
        return SoldierRole.byId(entityData.get(ROLE));
    }

    public void setRole(SoldierRole r) {
        entityData.set(ROLE, r.ordinal());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(r.health);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(r.speed);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(r == SoldierRole.MARKSMAN ? 80.0 : 48.0);
        setHealth(getMaxHealth());
    }

    private void equip(RandomSource rnd) {
        SoldierRole r = role();
        ItemStack gun = ModItems.GUNS.get(r.guns.get(rnd.nextInt(r.guns.size()))).get().createFull();
        GunStats st = GunHelper.stats(gun);
        GunData d = GunHelper.data(gun);
        for (AttachmentType t : r.attachments) if (t.fits(st) && d.inSlot(t.slot()) == null) d = d.withAttachment(t);
        GunHelper.setData(gun, d.withAmmo(GunHelper.capacity(st, d)));
        setItemSlot(EquipmentSlot.MAINHAND, gun);
        if (r != SoldierRole.MARKSMAN) setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BALLISTIC_HELMET.get()));
        if (r == SoldierRole.RIFLEMAN || r == SoldierRole.MACHINE_GUNNER || r == SoldierRole.ANTI_TANK)
            setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.PLATE_CARRIER.get()));
        rockets = r == SoldierRole.ANTI_TANK ? MAX_ROCKETS : 0;
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f); // no emeralds-for-guns trade
        ammo = GunHelper.capacity(st, d);
    }

    // ------------------------------------------------------------------ owner and side

    @Nullable
    @Override
    public UUID getOwnerUUID() {
        return ownerId;
    }

    public void setOwner(Player p) {
        ownerId = p.getUUID();
        entityData.set(OWNER, java.util.Optional.of(ownerId));
    }

    /** The side an entity fights for: a player, or the player who commands this soldier. */
    @Nullable
    public static UUID side(@Nullable Entity e) {
        if (e instanceof SoldierEntity s) return s.ownerId;
        if (e instanceof Player p) return p.getUUID();
        return null;
    }

    /** Same side: a commander and their soldiers. Their rounds pass through each other. */
    public static boolean allied(@Nullable Entity a, @Nullable Entity b) {
        if (a == null || b == null || (!(a instanceof SoldierEntity) && !(b instanceof SoldierEntity))) return false;
        UUID sa = side(a);
        return sa != null && sa.equals(side(b));
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return allied(this, other) || super.isAlliedTo(other);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !allied(this, target) && super.canAttack(target);
    }

    public Order order() {
        return entityData.get(ORDER) == 1 ? Order.HOLD : Order.FOLLOW;
    }

    @Nullable
    public Vec3 holdPosition() {
        return post;
    }

    // ------------------------------------------------------------------ orders

    public void orderFollow() {
        entityData.set(ORDER, Order.FOLLOW.ordinal());
        guardPost = null;
        post = null;
        landAtPost = false;
        boardTarget = null;
    }

    /** Hold a position (where it stands, or a point it was sent to). */
    public void orderHold(Vec3 at) {
        entityData.set(ORDER, Order.HOLD.ordinal());
        guardPost = null;
        post = at;
        landAtPost = false;
        boardTarget = null;
        if (!isPassenger() && position().distanceToSqr(at) > 1.5) getNavigation().moveTo(at.x, at.y, at.z, 1.15);
    }

    /** On guard at a post of the base: holds exactly there, does not leave it to fight. */
    public void orderGuard(String id, Vec3 at) {
        orderHold(at);
        guardPost = id;
    }

    @Nullable
    public String guardPost() {
        return order() == Order.HOLD ? guardPost : null;
    }

    @Override
    public double postRadius() {
        return guardPost() != null ? 1.0 : GunAttackGoal.POST_RADIUS;
    }

    public void orderAttack(LivingEntity target) {
        if (allied(this, target)) return;
        setTarget(target);
    }

    public void orderBoard(VehicleEntity v) {
        if (getVehicle() == v) return;
        boardTarget = v;
    }

    public void orderDismount() {
        boardTarget = null;
        // nobody jumps out of an aircraft in flight
        if (getVehicle() instanceof VehicleEntity v && v.type.aircraft && !v.onGround()) return;
        if (getVehicle() instanceof VehicleEntity) {
            stopRiding();
            if (order() == Order.HOLD) post = position();
        }
    }

    @Nullable
    public VehicleEntity boardTarget() {
        return boardTarget;
    }

    // ------------------------------------------------------------------ at the wheel

    @Nullable
    @Override
    public DriveGoal driveGoal(VehicleEntity v) {
        if (order() == Order.HOLD) {
            return post == null ? null : new DriveGoal(post, Math.max(4, v.type.length * 0.6), landAtPost);
        }
        // following: after the commander, unless they ride along (then it waits for orders)
        LivingEntity o = owner();
        if (o == null || o.isSpectator() || o.getVehicle() == v || o.level() != level()) return null;
        // an aircraft on the ground waits there for orders instead of taking off after a commander on foot
        if (v.type.aircraft && v.onGround()) return null;
        return new DriveGoal(o.position(), 10 + v.type.length / 2, false);
    }

    @Override
    public boolean friendly(Entity e) {
        return allied(this, e);
    }

    @Override
    public boolean commandedBy(Player p) {
        return garrison() == 0 && p.getUUID().equals(ownerId);
    }

    @Override
    public void orderDrive(VehicleEntity v, @Nullable Vec3 to) {
        if (to != null) orderHold(to);
        else {
            orderHold(v.position());
            landAtPost = v.type.aircraft && !v.type.fixedWing;
        }
    }

    @Override
    public void tookTheWheel(VehicleEntity v) {
        // holding: the vehicle stays where it is, it does not set off for wherever the soldier stood before
        if (order() == Order.HOLD) {
            post = v.position();
            landAtPost = false;
        }
    }

    // ------------------------------------------------------------------ AI

    /** Keeping low under fire: a smaller target. */
    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        var d = super.getDefaultDimensions(pose);
        if (pose == net.minecraft.world.entity.Pose.SWIMMING) return d.scale(1f, 0.3f); // down wounded, lying flat
        return pose == net.minecraft.world.entity.Pose.CROUCHING ? d.scale(1f, 0.82f) : d;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(0, new WoundedGoal(this));
        goalSelector.addGoal(1, new RescueGoal(this));
        goalSelector.addGoal(1, new MedicGoal(this));
        goalSelector.addGoal(1, new RepairGoal(this));
        goalSelector.addGoal(2, new AntiTankGoal(this));
        goalSelector.addGoal(2, new CrewGunGoal(this, false, (m, e) -> allied(m, e)));
        goalSelector.addGoal(2, new BoardGoal(this));
        goalSelector.addGoal(3, attackGoal = new GunAttackGoal(this));
        goalSelector.addGoal(4, new de.modernarms.fob.FobLife.LifeGoal(this));
        goalSelector.addGoal(5, new HoldGoal(this));
        goalSelector.addGoal(6, new FollowGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DefendOwnerGoal(this));
        targetSelector.addGoal(2, new HurtByTargetGoal(this, SoldierEntity.class));
        // looking up and down further than mobs do (4 blocks): a guard on a tower sees the ground in front of it
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false,
                e -> e instanceof Enemy && !(e instanceof SoldierEntity) || de.modernarms.nation.NationHostility.enemy(e)) {
            @Override
            protected net.minecraft.world.phys.AABB getTargetSearchArea(double r) {
                return mob.getBoundingBox().inflate(r, SEARCH_HEIGHT, r);
            }
        });
    }

    @Nullable
    public LivingEntity owner() {
        return ownerId == null ? null : level().getPlayerByUUID(ownerId);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) return;
        if (medicCooldown > 0) medicCooldown--;
        if (wounded) tickWounded();
        // patches itself up between fights
        if (getTarget() == null && tickCount % 50 == 0 && getHealth() < getMaxHealth()) heal(1f);
        if (getTarget() != null && (!getTarget().isAlive() || allied(this, getTarget()))) setTarget(null);
        if (rocketCooldown > 0) rocketCooldown--;
        if (role() == SoldierRole.ANTI_TANK && rockets < MAX_ROCKETS && getTarget() == null && tickCount % ROCKET_RESUPPLY == 0) rockets++;
        if (role() == SoldierRole.RADIO) tickRadio();
    }

    // ------------------------------------------------------------------ wounded

    /** Down wounded (on every side: the pose is synced). */
    public boolean wounded() {
        return level().isClientSide ? getPose() == net.minecraft.world.entity.Pose.SWIMMING && !isInWaterOrBubble() : wounded;
    }

    public void setWounded(boolean on) {
        if (wounded == on) return;
        wounded = on;
        woundedQuiet = 0;
        setPose(on ? net.minecraft.world.entity.Pose.SWIMMING : net.minecraft.world.entity.Pose.STANDING);
        getNavigation().stop();
        if (!on) rescuer = null;
        else if (owner() instanceof ServerPlayer sp && sp.distanceToSqr(this) < 64 * 64)
            sp.displayClientMessage(Component.translatable("message.modernarms.soldier.wounded", getDisplayName()), true);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide) {
            if (wounded) woundedQuiet = 0;
            else if (isAlive() && !isPassenger() && source.getEntity() != null && getHealth() < getMaxHealth() * WOUNDED_AT
                    && Config.WOUNDED_SOLDIERS.get())
                setWounded(true);
        }
        return hit;
    }

    private void tickWounded() {
        if (isPassenger() || getHealth() >= getMaxHealth() * RECOVERED_AT) {
            setWounded(false);
            return;
        }
        if (getPose() != net.minecraft.world.entity.Pose.SWIMMING) setPose(net.minecraft.world.entity.Pose.SWIMMING);
        if (rescuer != null && (!rescuer.isAlive() || rescuer.wounded)) rescuer = null;
        // nobody came: once it has been quiet a while he patches himself up and gets back up
        if (++woundedQuiet >= SELF_AID && rescuer == null) {
            firstAid(this, this);
        }
    }

    /** Bandages and a quick patch-up: bleeding stopped, back on his feet (a medic does more). */
    static void firstAid(SoldierEntity by, LivingEntity patient) {
        float want = patient.getMaxHealth() * (by.role() == SoldierRole.MEDIC ? 0.8f : RECOVERED_AT);
        if (patient.getHealth() < want) patient.setHealth(want);
        patient.removeEffect(de.modernarms.registry.ModGear.BLEEDING);
        if (patient instanceof SoldierEntity w) w.setWounded(false);
        by.swing(InteractionHand.OFF_HAND);
        by.level().playSound(null, patient.getX(), patient.getY(), patient.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1f, 1.1f);
        if (by.level() instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + patient.getBbHeight() + 0.3, patient.getZ(), 3, 0.3, 0.2, 0.3, 0);
    }

    // ------------------------------------------------------------------ anti-tank

    public int rockets() {
        return rockets;
    }

    public void setRockets(int n) {
        rockets = Math.max(0, Math.min(MAX_ROCKETS, n));
    }

    /** What deserves a rocket: a crewed enemy vehicle in reach (the one its target rides first), or a big monster. */
    @Nullable
    public Entity antiTankTarget() {
        LivingEntity t = getTarget();
        if (t != null && t.getVehicle() instanceof VehicleEntity v && rocketWorthy(v)) return v;
        if (t != null && t instanceof Enemy && t.getMaxHealth() >= 60 && inRocketRange(t) && clearShot(t)) return t;
        Entity best = null;
        double bd = Double.MAX_VALUE;
        for (VehicleEntity v : level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(ROCKET_RANGE), this::rocketWorthy)) {
            double d = distanceToSqr(v);
            if (d < bd) {
                bd = d;
                best = v;
            }
        }
        return best;
    }

    private boolean rocketWorthy(VehicleEntity v) {
        return v.isAlive() && v.enemyCrewAboard() && !v.hidden() && inRocketRange(v) && clearShot(v);
    }

    private boolean inRocketRange(Entity e) {
        double d = distanceTo(e);
        return d >= ROCKET_MIN && d <= ROCKET_RANGE;
    }

    private boolean clearShot(Entity e) {
        Vec3 c = e.getBoundingBox().getCenter();
        HitResult hit = level().clip(new ClipContext(getEyePosition(), c, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(c) < e.getBbWidth() * 0.6 + 1) && mayGrenade(c);
    }

    private static ItemStack launcher() {
        return ModItems.GUNS.get("rpg7").get().createFull();
    }

    /** Fires one rocket at the centre of the target, leading a moving one and allowing for the drop. */
    void fireRocket(Entity target) {
        if (!(level() instanceof ServerLevel sl) || rockets <= 0) return;
        ItemStack tube = launcher();
        GunStats st = GunHelper.stats(tube);
        double speed = (st != null ? st.muzzleVelocity() : 115.0) / 20.0;
        Vec3 eye = getEyePosition();
        Vec3 c = target.getBoundingBox().getCenter();
        double t = c.distanceTo(eye) / speed;
        Vec3 aim = c.add(target.getDeltaMovement().scale(t)).add(0, 0.5 * de.modernarms.vehicle.ShellEntity.Kind.RPG.gravity * t * t, 0);
        Vec3 dir = aim.subtract(eye).normalize().add(random.nextGaussian() * 0.01, random.nextGaussian() * 0.01, random.nextGaussian() * 0.01).normalize();
        sl.addFreshEntity(new de.modernarms.vehicle.ShellEntity(sl, this, de.modernarms.vehicle.ShellEntity.Kind.RPG, eye.add(dir.scale(0.9)), dir.scale(speed)));
        if (st != null) sl.playSound(null, getX(), getY(), getZ(), de.modernarms.registry.ModSounds.shot(st), SoundSource.NEUTRAL, st.soundVolume(), 1f);
        Vec3 m = eye.add(dir.scale(1.2)), back = eye.subtract(dir.scale(0.8));
        sl.sendParticles(ParticleTypes.FLAME, m.x, m.y, m.z, 4, 0.05, 0.05, 0.05, 0.02);
        sl.sendParticles(ParticleTypes.CLOUD, back.x, back.y, back.z, 10, 0.2, 0.2, 0.2, 0.08);
        rockets--;
        rocketCooldown = ROCKET_COOLDOWN;
    }

    // ------------------------------------------------------------------ engineer

    /** The nearest damaged vehicle or gun of this side (or nobody's) in reach. */
    @Nullable
    public VehicleEntity repairJob() {
        VehicleEntity best = null;
        double bd = Double.MAX_VALUE;
        for (VehicleEntity v : level().getEntitiesOfClass(VehicleEntity.class, getBoundingBox().inflate(REPAIR_RADIUS),
                v -> v.isAlive() && !v.hostile() && v.getHealth() < v.maxHealth() * 0.85f)) {
            double d = distanceToSqr(v);
            if (d < bd) {
                bd = d;
                best = v;
            }
        }
        return best;
    }

    /** Gap between the soldier and the outside of the vehicle's box. */
    public static double gapTo(Entity s, Entity v) {
        var b = v.getBoundingBox();
        double dx = Math.max(Math.max(b.minX - s.getX(), 0), s.getX() - b.maxX);
        double dz = Math.max(Math.max(b.minZ - s.getZ(), 0), s.getZ() - b.maxZ);
        double dy = Math.max(Math.max(b.minY - s.getY() - s.getBbHeight(), 0), s.getY() - b.maxY);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ------------------------------------------------------------------ radio operator

    /** Nobody of this side (soldiers, the commander) within this distance of a point. */
    public boolean clearOfFriends(Vec3 at, double r) {
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(r)))
            if (e == this || allied(this, e)) return false;
        return true;
    }

    public int radioCooldown() {
        return radioCooldown;
    }

    /** A fire mission is coming in (the shells are on their way). */
    public boolean strikeUnderWay() {
        return strikeAt != null;
    }

    private void tickRadio() {
        if (radioCooldown > 0) radioCooldown--;
        if (strikeAt != null) {
            if (--strikeDelay > 0) return;
            Vec3 p = strikeAt.add(random.nextGaussian() * 3.5, 0, random.nextGaussian() * 3.5);
            if (clearOfFriends(p, DANGER_CLOSE - 3)) {
                var shell = new de.modernarms.vehicle.ShellEntity(level(), this, de.modernarms.vehicle.ShellEntity.Kind.MORTAR_81,
                        p.add(0, 45, 0), new Vec3(0, -1.2, 0));
                level().addFreshEntity(shell);
            }
            strikeDelay = STRIKE_INTERVAL;
            if (--strikeShells <= 0) strikeAt = null;
            return;
        }
        LivingEntity t = getTarget();
        if (radioCooldown > 0 || t == null || !t.isAlive() || (tickCount + getId()) % 10 != 0) return;
        double d = distanceTo(t);
        if (d < RADIO_MIN || d > RADIO_RANGE || !hasLineOfSight(t) || !clearOfFriends(t.position(), DANGER_CLOSE)) return;
        callStrike(t.position());
    }

    /** Radios a mortar barrage onto a point: four rounds, the first some seconds later. */
    public void callStrike(Vec3 at) {
        strikeAt = at;
        strikeShells = STRIKE_SHELLS;
        strikeDelay = STRIKE_DELAY;
        radioCooldown = RADIO_COOLDOWN;
        level().playSound(null, getX(), getY(), getZ(), de.modernarms.registry.ModSounds.RADIO_CALL.get(), SoundSource.NEUTRAL, 1f, 1f);
        if (owner() instanceof ServerPlayer sp && sp.distanceToSqr(this) < 200 * 200)
            sp.displayClientMessage(Component.translatable("message.modernarms.soldier.radio_strike", getDisplayName(),
                    (int) Math.round(Math.sqrt(distanceToSqr(at)))), true);
    }

    // ------------------------------------------------------------------ ArmedMob

    @Override
    public PathfinderMob self() {
        return this;
    }

    @Override
    public int ammo() {
        return ammo;
    }

    @Override
    public void setAmmo(int n) {
        ammo = n;
    }

    @Override
    public int grenades() {
        return grenades;
    }

    @Override
    public void setGrenades(int n) {
        grenades = n;
    }

    @Override
    public void shoot(LivingEntity target, boolean moving) {
        GunStats st = gun();
        if (st == null) return;
        float spread = (Math.max(st.adsSpread(), 0.4f) * 1.5f + 1.8f) * role().spread + (moving ? 0.8f : 0f);
        spread *= de.modernarms.infantry.Infantry.spreadFactor(this, false);
        if (ArmedMob.fire(this, target, spread, Config.SOLDIER_DAMAGE.get().floatValue(), role() == SoldierRole.MACHINE_GUNNER)) ammo--;
    }

    @Override
    public float[] band(GunStats st) {
        return switch (role()) {
            case MARKSMAN -> new float[]{20, 60};
            case MACHINE_GUNNER -> new float[]{10, 28};
            case MEDIC -> new float[]{6, 16};
            case ENGINEER -> new float[]{4, 12};
            default -> new float[]{8, 24};
        };
    }

    @Override
    public boolean sniper() {
        return role() == SoldierRole.MARKSMAN;
    }

    @Override
    public int burst(RandomSource rnd) {
        return role() == SoldierRole.MACHINE_GUNNER ? 8 + rnd.nextInt(8) : 3 + rnd.nextInt(3);
    }

    @Nullable
    @Override
    public Vec3 post() {
        return order() == Order.HOLD ? post : null;
    }

    @Override
    public boolean takesCover() {
        return true;
    }

    @Override
    public boolean mayGrenade(Vec3 at) {
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(6)))
            if (e == this || allied(this, e)) return false;
        return true;
    }

    @Override
    public SoundSource soundSource() {
        return SoundSource.NEUTRAL;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.NEUTRAL;
    }

    // ------------------------------------------------------------------ interaction

    /**
     * The commander: an empty hand switches between following and holding here; holding one of the mod's guns swaps
     * it for the soldier's (it comes back loaded).
     */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!player.getUUID().equals(ownerId) || garrison() != 0) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        boolean client = level().isClientSide;
        if (held.getItem() instanceof GunItem) {
            if (!client) {
                ItemStack mine = getMainHandItem();
                setItemSlot(EquipmentSlot.MAINHAND, held.copy());
                setDropChance(EquipmentSlot.MAINHAND, 0f);
                player.setItemInHand(hand, mine);
                GunStats st = gun();
                ammo = st == null ? 0 : GunHelper.capacity(st, GunHelper.data(getMainHandItem()));
                player.displayClientMessage(Component.translatable("message.modernarms.soldier.swap", getDisplayName(),
                        getMainHandItem().getHoverName()), true);
                playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1f, 1f);
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (held.isEmpty()) {
            if (!client) {
                if (order() == Order.FOLLOW) orderHold(position());
                else orderFollow();
                player.displayClientMessage(Component.translatable(order() == Order.HOLD
                        ? "message.modernarms.soldier.hold" : "message.modernarms.soldier.follow", getDisplayName()), true);
                playSound(SoundEvents.VILLAGER_YES, 0.6f, 0.7f);
            }
            return InteractionResult.sidedSuccess(client);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void die(DamageSource cause) {
        if (!level().isClientSide && garrison() != 0 && level() instanceof ServerLevel sl)
            de.modernarms.fob.OutpostGarrison.fallen(sl, this);
        else if (!level().isClientSide && owner() instanceof ServerPlayer sp)
            sp.sendSystemMessage(Component.translatable("message.modernarms.soldier.fallen", getDisplayName(),
                    Component.translatable("soldier_role.modernarms." + role().id())));
        super.die(cause);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        if (wounded) tag.putBoolean("Wounded", true);
        tag.putString("Role", role().id());
        tag.putString("Order", order().name());
        if (post != null) {
            tag.putDouble("PostX", post.x);
            tag.putDouble("PostY", post.y);
            tag.putDouble("PostZ", post.z);
        }
        if (landAtPost) tag.putBoolean("LandAtPost", true);
        tag.putInt("Ammo", ammo);
        if (guardPost != null) tag.putString("GuardPost", guardPost);
        if (garrison() != 0) tag.putInt("Garrison", garrison());
        tag.putInt("Grenades", grenades);
        tag.putInt("Rockets", rockets);
        tag.putInt("RadioCooldown", radioCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        if (tag.getBoolean("Wounded")) setWounded(true);
        entityData.set(OWNER, java.util.Optional.ofNullable(ownerId));
        for (SoldierRole r : SoldierRole.values()) if (r.id().equals(tag.getString("Role"))) entityData.set(ROLE, r.ordinal());
        entityData.set(ORDER, "HOLD".equals(tag.getString("Order")) ? 1 : 0);
        post = tag.contains("PostX") ? new Vec3(tag.getDouble("PostX"), tag.getDouble("PostY"), tag.getDouble("PostZ")) : null;
        landAtPost = tag.getBoolean("LandAtPost");
        guardPost = tag.contains("GuardPost") ? tag.getString("GuardPost") : null;
        entityData.set(GARRISON, tag.getInt("Garrison"));
        ammo = tag.getInt("Ammo");
        grenades = tag.getInt("Grenades");
        rockets = tag.getInt("Rockets");
        radioCooldown = tag.getInt("RadioCooldown");
    }

    // ------------------------------------------------------------------ goals

    /** Stays with the commander: walks after them, catches up by teleporting when left far behind. */
    static class FollowGoal extends Goal {
        private final SoldierEntity s;
        private LivingEntity owner;
        private int repath;

        FollowGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (s.order() != Order.FOLLOW || s.isPassenger() || s.boardTarget != null) return false;
            owner = s.owner();
            return owner != null && !owner.isSpectator() && s.distanceToSqr(owner) > 5 * 5;
        }

        @Override
        public boolean canContinueToUse() {
            return s.order() == Order.FOLLOW && owner != null && owner.isAlive() && !s.isPassenger() && s.boardTarget == null
                    && s.distanceToSqr(owner) > 3 * 3 && !(s.getTarget() != null && s.distanceToSqr(owner) < 14 * 14);
        }

        @Override
        public void start() {
            repath = 0;
        }

        @Override
        public void stop() {
            s.getNavigation().stop();
        }

        @Override
        public void tick() {
            s.getLookControl().setLookAt(owner, 10f, s.getMaxHeadXRot());
            if (--repath > 0) return;
            repath = 10;
            if (s.distanceToSqr(owner) > 40 * 40 && !owner.isPassenger()) {
                teleportNear(owner);
                return;
            }
            s.getNavigation().moveTo(owner, s.distanceToSqr(owner) > 12 * 12 ? 1.3 : 1.05);
        }

        private void teleportNear(LivingEntity o) {
            for (int i = 0; i < 12; i++) {
                int dx = s.random.nextInt(7) - 3, dz = s.random.nextInt(7) - 3;
                if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
                BlockPos p = o.blockPosition().offset(dx, 0, dz);
                if (s.level().getBlockState(p.below()).isSolid() && s.level().noCollision(s, s.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(s.position())))) {
                    s.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, s.getYRot(), s.getXRot());
                    s.getNavigation().stop();
                    return;
                }
            }
        }
    }

    /** Back to the post when it wandered off (outside a fight). */
    static class HoldGoal extends Goal {
        private final SoldierEntity s;

        HoldGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return s.order() == Order.HOLD && s.post != null && !s.isPassenger() && s.boardTarget == null
                    && s.position().distanceToSqr(s.post) > 1.5 * 1.5;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && !s.getNavigation().isDone();
        }

        @Override
        public void start() {
            s.getNavigation().moveTo(s.post.x, s.post.y, s.post.z, 1.1);
        }
    }

    /** Walks to the vehicle it was told to board and gets in, if there is a seat left. */
    static class BoardGoal extends Goal {
        private final SoldierEntity s;
        private int time;

        BoardGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return s.boardTarget != null && !s.isPassenger();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && time < 600;
        }

        @Override
        public void start() {
            time = 0;
        }

        @Override
        public void stop() {
            s.boardTarget = null;
            s.getNavigation().stop();
        }

        @Override
        public void tick() {
            VehicleEntity v = s.boardTarget;
            if (v == null || v.isRemoved()) {
                s.boardTarget = null;
                return;
            }
            time++;
            s.getLookControl().setLookAt(v, 10f, 30f);
            double reach = v.type.length / 2 + 2.0;
            if (s.distanceToSqr(v) < reach * reach) {
                if (!s.startRiding(v)) {
                    if (s.owner() instanceof ServerPlayer sp)
                        sp.displayClientMessage(Component.translatable("message.modernarms.soldier.no_seat", s.getDisplayName()), true);
                }
                s.boardTarget = null;
                return;
            }
            if (time % 10 == 1) s.getNavigation().moveTo(v, 1.25);
        }
    }

    /** Medic: runs to a wounded soldier of the same side, or the commander, and bandages them, even under fire. */
    static class MedicGoal extends Goal {
        private final SoldierEntity s;
        private LivingEntity patient;
        private int time, work;

        MedicGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (s.role() != SoldierRole.MEDIC || s.medicCooldown > 0 || s.isPassenger() || (s.tickCount + s.getId()) % 10 != 0) return false;
            patient = null;
            double best = Double.MAX_VALUE;
            for (LivingEntity e : s.level().getEntitiesOfClass(LivingEntity.class, s.getBoundingBox().inflate(16),
                    e -> e.isAlive() && (e == s || allied(s, e)) && !e.isPassenger() && !(e instanceof SoldierEntity w && w.wounded))) {
                boolean bleeding = e.hasEffect(de.modernarms.registry.ModGear.BLEEDING);
                if (e.getHealth() > e.getMaxHealth() * 0.6f && !bleeding) continue;
                double d = e.distanceToSqr(s);
                if (d < best) {
                    best = d;
                    patient = e;
                }
            }
            return patient != null;
        }

        @Override
        public boolean canContinueToUse() {
            return patient != null && patient.isAlive() && time < 200 && s.medicCooldown <= 0;
        }

        @Override
        public void start() {
            time = work = 0;
        }

        @Override
        public void stop() {
            patient = null;
            s.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            // the selector ticks this goal on in-between ticks without asking canContinueToUse first,
            // so a patient that was just treated (or died) can already be gone here
            if (patient == null || !patient.isAlive()) return;
            time++;
            s.getLookControl().setLookAt(patient, 30f, 30f);
            if (patient != s && s.distanceToSqr(patient) > 2.5 * 2.5) {
                s.getNavigation().moveTo(patient, 1.3);
                work = 0;
                return;
            }
            s.getNavigation().stop();
            if (++work >= 25) {
                patient.heal(8f);
                patient.removeEffect(de.modernarms.registry.ModGear.BLEEDING);
                s.medicCooldown = 160;
                s.swing(InteractionHand.OFF_HAND);
                s.level().playSound(null, patient.getX(), patient.getY(), patient.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.NEUTRAL, 1f, 1.1f);
                if (s.level() instanceof ServerLevel sl)
                    sl.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + patient.getBbHeight() + 0.3, patient.getZ(), 3, 0.3, 0.2, 0.3, 0);
                patient = null;
            }
        }
    }

    /** Down wounded: no moving, no fighting - the goal holds the legs and the eyes so nothing else runs. */
    static class WoundedGoal extends Goal {
        private final SoldierEntity s;

        WoundedGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return s.wounded;
        }

        @Override
        public void start() {
            s.getNavigation().stop();
            s.setAggressive(false);
        }

        @Override
        public void tick() {
            s.getNavigation().stop();
        }
    }

    /**
     * A comrade is down: the nearest soldier of the same side runs over, drags him away from whoever shot him (behind
     * cover if there is any), then patches him up - a medic more thoroughly than the others.
     */
    static class RescueGoal extends Goal {
        private final SoldierEntity s;
        private SoldierEntity casualty;
        @Nullable
        private Vec3 safe;
        private boolean dragging;
        private int time, work;

        RescueGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (s.wounded || s.isPassenger() || (s.tickCount + s.getId()) % 10 != 0) return false;
            casualty = null;
            double best = RESCUE_RADIUS * RESCUE_RADIUS;
            for (SoldierEntity w : s.level().getEntitiesOfClass(SoldierEntity.class, s.getBoundingBox().inflate(RESCUE_RADIUS),
                    w -> w != s && w.wounded && w.isAlive() && w.rescuer == null && allied(s, w))) {
                double d = w.distanceToSqr(s);
                if (d < best) {
                    best = d;
                    casualty = w;
                }
            }
            return casualty != null;
        }

        @Override
        public boolean canContinueToUse() {
            return casualty != null && casualty.isAlive() && casualty.wounded && casualty.rescuer == s && !s.wounded && time < 600;
        }

        @Override
        public void start() {
            casualty.rescuer = s;
            safe = null;
            dragging = false;
            time = work = 0;
        }

        @Override
        public void stop() {
            if (casualty != null && casualty.rescuer == s) casualty.rescuer = null;
            casualty = null;
            s.getNavigation().stop();
            if (s.getPose() == net.minecraft.world.entity.Pose.CROUCHING) s.setPose(net.minecraft.world.entity.Pose.STANDING);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        /** Who put him down, if still around: the threat to drag him away from. */
        @Nullable
        private LivingEntity threat() {
            LivingEntity t = casualty.getLastHurtByMob();
            if (t == null || !t.isAlive() || allied(s, t)) t = s.getTarget();
            return t != null && t.isAlive() && t.distanceToSqr(casualty) < 64 * 64 ? t : null;
        }

        @Override
        public void tick() {
            if (casualty == null || !casualty.isAlive()) return;
            time++;
            s.getLookControl().setLookAt(casualty, 30f, 30f);
            if (!dragging) {
                if (s.distanceToSqr(casualty) > 1.8 * 1.8) {
                    s.getNavigation().moveTo(casualty, 1.3);
                    return;
                }
                dragging = true;
                safe = safeSpot();
            }
            if (safe != null && s.position().distanceToSqr(safe) > 1.5 * 1.5 && time < 400) {
                // walking backwards to the safe spot, dragging him along behind
                if (s.getNavigation().isDone() && !s.getNavigation().moveTo(safe.x, safe.y, safe.z, 0.7)) safe = null;
                Vec3 back = casualty.position().subtract(s.position()).multiply(1, 0, 1);
                Vec3 at = s.position().add(back.lengthSqr() < 1e-4 ? Vec3.ZERO : back.normalize().scale(1.1));
                casualty.moveTo(at.x, s.getY(), at.z, casualty.getYRot(), 0f);
                casualty.setDeltaMovement(Vec3.ZERO);
                return;
            }
            // in cover (or nowhere better to go): kneel down and patch him up
            s.getNavigation().stop();
            if (s.getPose() == net.minecraft.world.entity.Pose.STANDING) s.setPose(net.minecraft.world.entity.Pose.CROUCHING);
            if (++work >= (s.role() == SoldierRole.MEDIC ? 30 : 50)) {
                firstAid(s, casualty);
                if (s.role() == SoldierRole.MEDIC) s.medicCooldown = 160;
                casualty = null;
            }
        }

        /** Away from the threat, out of its sight if anywhere nearby is; null: no threat, treat him where he lies. */
        @Nullable
        private Vec3 safeSpot() {
            LivingEntity t = threat();
            if (t == null) return null;
            Vec3 eye = t.getEyePosition();
            Vec3 fallback = null;
            for (int i = 0; i < 16; i++) {
                Vec3 p = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(s, (int) DRAG_DISTANCE, 4, t.position());
                if (p == null) continue;
                if (fallback == null) fallback = p;
                var hit = s.level().clip(new ClipContext(eye, p.add(0, 1.0, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, t));
                if (hit.getType() != HitResult.Type.MISS) return p;
            }
            return fallback;
        }
    }

    /** Anti-tank soldier: stops, shoulders the RPG, aims and fires a rocket at a crewed enemy vehicle or a big monster. */
    static class AntiTankGoal extends Goal {
        private final SoldierEntity s;
        private Entity aim;
        private int time;
        private ItemStack stowed = ItemStack.EMPTY;

        AntiTankGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (s.role() != SoldierRole.ANTI_TANK || s.rockets <= 0 || s.rocketCooldown > 0 || s.isPassenger()
                    || (s.tickCount + s.getId()) % 10 != 0) return false;
            aim = s.antiTankTarget();
            return aim != null;
        }

        @Override
        public boolean canContinueToUse() {
            return aim != null && aim.isAlive() && time < ROCKET_AIM + 15 && !s.isPassenger();
        }

        @Override
        public void start() {
            time = 0;
            s.getNavigation().stop();
            stowed = s.getMainHandItem().copy();
            s.setItemSlot(EquipmentSlot.MAINHAND, launcher());
        }

        @Override
        public void stop() {
            if (!stowed.isEmpty()) s.setItemSlot(EquipmentSlot.MAINHAND, stowed);
            stowed = ItemStack.EMPTY;
            aim = null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            time++;
            Vec3 c = aim.getBoundingBox().getCenter();
            s.getLookControl().setLookAt(c.x, c.y, c.z, 30f, 30f);
            if (time == ROCKET_AIM) {
                if (s.clearShot(aim)) s.fireRocket(aim);
                else s.rocketCooldown = 20; // a friend walked into the way: try again shortly
            }
        }
    }

    /** Engineer: walks to a damaged vehicle or gun of its side and patches it up, a tenth at a time. */
    static class RepairGoal extends Goal {
        private final SoldierEntity s;
        private VehicleEntity v;
        private int time, work;

        RepairGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (s.role() != SoldierRole.ENGINEER || s.isPassenger() || (s.tickCount + s.getId()) % 10 != 0) return false;
            v = s.repairJob();
            return v != null;
        }

        @Override
        public boolean canContinueToUse() {
            return v != null && v.isAlive() && !v.hostile() && v.getHealth() < v.maxHealth() && time < 600 && !s.isPassenger();
        }

        @Override
        public void start() {
            time = work = 0;
        }

        @Override
        public void stop() {
            v = null;
            s.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            time++;
            Vec3 c = v.getBoundingBox().getCenter();
            s.getLookControl().setLookAt(c.x, Math.min(c.y, s.getEyeY()), c.z, 30f, 30f);
            if (gapTo(s, v) > 2.0) { // the path ends on the block next to the hull
                if (time % 10 == 1) s.getNavigation().moveTo(c.x, v.getY(), c.z, 1.2);
                work = 0;
                return;
            }
            s.getNavigation().stop();
            if (time % 8 == 0) s.swing(InteractionHand.MAIN_HAND);
            if (++work >= REPAIR_TICKS) {
                v.fieldRepair(REPAIR_STEP, s.position().add(0, 1, 0));
                work = 0;
            }
        }
    }

    /** Takes on whatever attacks the commander, and whatever the commander attacks. */
    static class DefendOwnerGoal extends TargetGoal {
        private final SoldierEntity s;
        private LivingEntity found;
        private int lastHurtBy, lastHurt;

        DefendOwnerGoal(SoldierEntity s) {
            super(s, false);
            this.s = s;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (!(s.owner() instanceof LivingEntity o)) return false;
            LivingEntity by = o.getLastHurtByMob();
            if (by != null && o.getLastHurtByMobTimestamp() != lastHurtBy && usable(by)) {
                found = by;
                lastHurtBy = o.getLastHurtByMobTimestamp();
                return true;
            }
            LivingEntity hit = o.getLastHurtMob();
            if (hit != null && o.getLastHurtMobTimestamp() != lastHurt && usable(hit)) {
                found = hit;
                lastHurt = o.getLastHurtMobTimestamp();
                return true;
            }
            return false;
        }

        private boolean usable(LivingEntity t) {
            return t.isAlive() && !allied(s, t) && !(t instanceof Player p && p.getUUID().equals(s.ownerId))
                    && canAttack(t, TargetingConditions.DEFAULT) && s.distanceToSqr(t) < 48 * 48;
        }

        @Override
        public void start() {
            s.setTarget(found);
            super.start();
        }
    }
}
