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
    /** A helicopter it flies sets down at its post instead of hovering over it. */
    private boolean landAtPost;
    private int ammo, grenades = 1;
    /** Medic: ticks until the next bandage is ready. */
    private int medicCooldown;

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

    /** Soldiers this player commands (in loaded chunks of this level). */
    public static List<SoldierEntity> squad(ServerPlayer owner) {
        List<SoldierEntity> out = new ArrayList<>();
        for (Entity e : owner.serverLevel().getEntities(ModEntities.SOLDIER.get(), s -> owner.getUUID().equals(s.ownerId) && s.isAlive()))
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
        if (r == SoldierRole.RIFLEMAN || r == SoldierRole.MACHINE_GUNNER) setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.PLATE_CARRIER.get()));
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
        post = null;
        landAtPost = false;
        boardTarget = null;
    }

    /** Hold a position (where it stands, or a point it was sent to). */
    public void orderHold(Vec3 at) {
        entityData.set(ORDER, Order.HOLD.ordinal());
        post = at;
        landAtPost = false;
        boardTarget = null;
        if (!isPassenger() && position().distanceToSqr(at) > 1.5) getNavigation().moveTo(at.x, at.y, at.z, 1.15);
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
        return p.getUUID().equals(ownerId);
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

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MedicGoal(this));
        goalSelector.addGoal(2, new VehicleGunGoal(this));
        goalSelector.addGoal(2, new BoardGoal(this));
        goalSelector.addGoal(3, new GunAttackGoal(this));
        goalSelector.addGoal(5, new HoldGoal(this));
        goalSelector.addGoal(6, new FollowGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new DefendOwnerGoal(this));
        targetSelector.addGoal(2, new HurtByTargetGoal(this, SoldierEntity.class));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false,
                e -> e instanceof Enemy && !(e instanceof SoldierEntity)));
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
        // patches itself up between fights
        if (getTarget() == null && tickCount % 50 == 0 && getHealth() < getMaxHealth()) heal(1f);
        if (getTarget() != null && (!getTarget().isAlive() || allied(this, getTarget()))) setTarget(null);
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
        float spread = (Math.max(st.adsSpread(), 0.4f) * 1.5f + 1.8f) * role().spread + (moving ? 0.8f : 0f)
                + (BulletEntity.suppressed(this) ? 2.0f : 0f);
        if (ArmedMob.fire(this, target, spread, Config.SOLDIER_DAMAGE.get().floatValue(), role() == SoldierRole.MACHINE_GUNNER)) ammo--;
    }

    @Override
    public float[] band(GunStats st) {
        return switch (role()) {
            case MARKSMAN -> new float[]{20, 60};
            case MACHINE_GUNNER -> new float[]{10, 28};
            case MEDIC -> new float[]{6, 16};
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
        if (!player.getUUID().equals(ownerId)) return InteractionResult.PASS;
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
        if (!level().isClientSide && owner() instanceof ServerPlayer sp)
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
        tag.putString("Role", role().id());
        tag.putString("Order", order().name());
        if (post != null) {
            tag.putDouble("PostX", post.x);
            tag.putDouble("PostY", post.y);
            tag.putDouble("PostZ", post.z);
        }
        if (landAtPost) tag.putBoolean("LandAtPost", true);
        tag.putInt("Ammo", ammo);
        tag.putInt("Grenades", grenades);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        entityData.set(OWNER, java.util.Optional.ofNullable(ownerId));
        for (SoldierRole r : SoldierRole.values()) if (r.id().equals(tag.getString("Role"))) entityData.set(ROLE, r.ordinal());
        entityData.set(ORDER, "HOLD".equals(tag.getString("Order")) ? 1 : 0);
        post = tag.contains("PostX") ? new Vec3(tag.getDouble("PostX"), tag.getDouble("PostY"), tag.getDouble("PostZ")) : null;
        landAtPost = tag.getBoolean("LandAtPost");
        ammo = tag.getInt("Ammo");
        grenades = tag.getInt("Grenades");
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

    /**
     * Works the gun station of the vehicle it sits in: turns the turret onto its target (with a little holdover for
     * shells), fires once the gun is on and the line of fire is clear.
     */
    static class VehicleGunGoal extends Goal {
        private final SoldierEntity s;

        VehicleGunGoal(SoldierEntity s) {
            this.s = s;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        private VehicleEntity station() {
            return s.getVehicle() instanceof VehicleEntity v && v.gunner() == s ? v : null;
        }

        @Override
        public boolean canUse() {
            VehicleEntity v = station();
            return v != null && !v.currentWeapon().artillery();
        }

        @Override
        public void stop() {
            if (s.getVehicle() instanceof VehicleEntity v && v.gunner() == s) v.setFiring(s, false);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        public static double range(VehicleWeapon w) {
            return w.shell == null ? Math.max(48, w.range) : w.mainGun() ? 120 : 80;
        }

        @Override
        public void tick() {
            VehicleEntity v = station();
            if (v == null) return;
            VehicleWeapon w = v.currentWeapon();
            LivingEntity t = s.getTarget();
            Vec3 muzzle = v.muzzlePos(w);
            if (t == null || !t.isAlive() || v.getAmmo(w) <= 0 || t.distanceToSqr(muzzle) > range(w) * range(w)) {
                v.setFiring(s, false);
                return;
            }
            Vec3 aim = t.position().add(0, t.getBbHeight() * 0.55, 0);
            Vec3 d = aim.subtract(muzzle);
            double dist = d.length();
            if (w.shell != null && w.velocity > 0) {
                // the shell drops on the way: aim a little high
                double ticks = dist / w.velocity;
                aim = aim.add(0, 0.5 * w.shell.gravity * ticks * ticks, 0);
                d = aim.subtract(muzzle);
            }
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
            s.setYRot(yaw);
            s.setYHeadRot(yaw);
            s.setXRot(pitch);
            Vec3 eye = s.getEyePosition();
            s.getLookControl().setLookAt(eye.x + d.x / dist * 10, eye.y + d.y / dist * 10, eye.z + d.z / dist * 10, 360f, 90f);
            var hit = s.level().clip(new ClipContext(muzzle, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, s));
            boolean clear = hit.getType() == HitResult.Type.MISS;
            double off = Math.toDegrees(Math.acos(Mth.clamp(v.gunDirection().dot(d.normalize()), -1, 1)));
            v.setFiring(s, clear && off < (w.singleShot() ? 1.5 : 4.0));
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
                    e -> e.isAlive() && (e == s || allied(s, e)) && !e.isPassenger())) {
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
