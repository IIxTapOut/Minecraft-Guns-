package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.FireMode;
import de.modernarms.gun.GunClass;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Armed mercenary. Carries a random pistol, SMG, rifle or shotgun and fights like a soldier: keeps a distance that
 * suits its weapon, strafes, fires with the gun's real rate of fire (bursts for automatics), has to reload, and may
 * flush a player out of cover with a frag grenade. Mobs aim worse than players and deal reduced damage
 * (configurable), so a single mercenary is dangerous but beatable.
 */
public class MercenaryEntity extends Monster implements ArmedMob {
    private static final List<String> PISTOLS = List.of("glock_17", "m1911", "desert_eagle", "sw_686");
    private static final List<String> SMGS = List.of("mp5", "uzi", "p90", "mp7");
    private static final List<String> RIFLES = List.of("ak47", "m4a1", "aug", "ak74", "g36", "scar_h");
    private static final List<String> SHOTGUNS = List.of("remington_870", "benelli_m4", "double_barrel", "spas_12");

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ROLE =
            net.minecraft.network.syncher.SynchedEntityData.defineId(MercenaryEntity.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    private boolean roleFixed;
    private net.minecraft.core.BlockPos raidCenter;
    /** Command post of the base this mercenary defends (null: a wanderer or raider). */
    private net.minecraft.core.BlockPos home;
    /** The gun station it is heading for. */
    private de.modernarms.vehicle.VehicleEntity post;
    private int bandages;
    private int ammo;
    private int grenades;

    public MercenaryEntity(EntityType<? extends MercenaryEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
        setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 40.0)
                .add(Attributes.ARMOR, 2.0);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ROLE, 0);
    }

    public MercenaryRole role() {
        return MercenaryRole.byId(entityData.get(ROLE));
    }

    /** Sets the role before the spawn is finalized (raids, structures); finalizeSpawn then equips it accordingly. */
    public void setRole(MercenaryRole role) {
        entityData.set(ROLE, role.ordinal());
        roleFixed = true;
        applyRoleAttributes();
    }

    private void applyRoleAttributes() {
        MercenaryRole r = role();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(r.health);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(r.speed);
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(r == MercenaryRole.SNIPER ? 72.0 : 40.0);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(r == MercenaryRole.HEAVY ? 0.4 : 0.0);
        if (getHealth() > getMaxHealth() || tickCount == 0) setHealth(getMaxHealth());
    }

    public net.minecraft.core.BlockPos raidCenter() {
        return raidCenter;
    }

    public void setRaidCenter(net.minecraft.core.BlockPos center) {
        this.raidCenter = center;
    }

    @org.jetbrains.annotations.Nullable
    public net.minecraft.core.BlockPos home() {
        return home;
    }

    /** Joins the garrison of a base: stays round it and mans its guns. */
    public void setHome(net.minecraft.core.BlockPos pos) {
        home = pos == null ? null : pos.immutable();
        if (home != null) restrictTo(home, (int) GARRISON_RANGE);
        else clearRestriction();
    }

    /** How far a garrison strays from its command post outside a fight. */
    public static final double GARRISON_RANGE = 22;

    public int bandages() {
        return bandages;
    }

    /** OFFICER: radios the target to every mercenary in earshot. */
    void alertSquad(LivingEntity target) {
        if (!(level() instanceof ServerLevel sl)) return;
        int n = 0;
        for (MercenaryEntity m : sl.getEntitiesOfClass(MercenaryEntity.class, getBoundingBox().inflate(32))) {
            if (m != this && m.getTarget() == null) {
                m.setTarget(target);
                n++;
            }
        }
        if (n > 0) level().playSound(null, getX(), getY(), getZ(), SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 1f, 0.8f);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MedicGoal(this));
        goalSelector.addGoal(1, new ManGunGoal(this));
        goalSelector.addGoal(2, new CrewGunGoal(this, true, (m, e) -> e instanceof MercenaryEntity));
        goalSelector.addGoal(2, new GunAttackGoal(this));
        goalSelector.addGoal(5, new net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, MercenaryEntity.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
        targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, net.minecraft.world.entity.npc.AbstractVillager.class, 10, true, false,
                e -> raidCenter != null));
        goalSelector.addGoal(4, new RaidMoveGoal(this));
    }

    // ------------------------------------------------------------------ equipment

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data) {
        SpawnGroupData r = super.finalizeSpawn(level, difficulty, reason, data);
        // garrisons placed with a structure stay put, like the guards of a pillager outpost
        if (reason == MobSpawnType.STRUCTURE) setPersistenceRequired();
        RandomSource rnd = level.getRandom();
        if (!roleFixed) entityData.set(ROLE, (reason == MobSpawnType.STRUCTURE || reason == MobSpawnType.EVENT ? MercenaryRole.random(rnd)
                : rnd.nextFloat() < 0.7f ? MercenaryRole.RIFLEMAN : MercenaryRole.random(rnd)).ordinal());
        applyRoleAttributes();
        MercenaryRole role = role();
        if (getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, role.guns == null ? randomGun(rnd) : roleGun(role, rnd));
        if (role == MercenaryRole.MEDIC) bandages = 3;
        setDropChance(EquipmentSlot.MAINHAND, 0.06f);
        float hard = difficulty.getSpecialMultiplier();
        if (rnd.nextFloat() < 0.25f + 0.15f * hard) {
            setItemSlot(EquipmentSlot.HEAD, new ItemStack(rnd.nextFloat() < 0.6f ? ModItems.BALLISTIC_HELMET.get() : Items.IRON_HELMET));
            setDropChance(EquipmentSlot.HEAD, 0.05f);
        }
        if (role == MercenaryRole.HEAVY) {
            setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BALLISTIC_HELMET.get()));
            setDropChance(EquipmentSlot.HEAD, 0.05f);
        }
        if (role == MercenaryRole.SNIPER || role == MercenaryRole.OFFICER) setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        if (role == MercenaryRole.HEAVY || rnd.nextFloat() < 0.08f + 0.12f * hard) {
            setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.PLATE_CARRIER.get()));
            setDropChance(EquipmentSlot.CHEST, 0.04f);
        }
        grenades = rnd.nextFloat() < 0.45f ? 1 + (rnd.nextFloat() < 0.3f ? 1 : 0) : 0;
        GunStats st = gun();
        ammo = st == null ? 0 : GunHelper.capacity(st, GunHelper.data(getMainHandItem()));
        return r;
    }

    public static ItemStack randomGun(RandomSource rnd) {
        int roll = rnd.nextInt(100);
        List<String> pool = roll < 25 ? PISTOLS : roll < 50 ? SMGS : roll < 85 ? RIFLES : SHOTGUNS;
        String id = pool.get(rnd.nextInt(pool.size()));
        ItemStack gun = ModItems.GUNS.get(id).get().createFull();
        GunStats st = GunHelper.stats(gun);
        GunData d = GunHelper.data(gun);
        if (rnd.nextFloat() < 0.3f) {
            AttachmentType[] options = {AttachmentType.RED_DOT, AttachmentType.SUPPRESSOR, AttachmentType.GRIP, AttachmentType.FLASHLIGHT};
            AttachmentType t = options[rnd.nextInt(options.length)];
            if (t.fits(st)) d = d.withAttachment(t);
        }
        GunHelper.setData(gun, d.withAmmo(GunHelper.capacity(st, d)));
        return gun;
    }

    private static ItemStack roleGun(MercenaryRole role, RandomSource rnd) {
        String id = role.guns.get(rnd.nextInt(role.guns.size()));
        ItemStack gun = ModItems.GUNS.get(id).get().createFull();
        GunStats st = GunHelper.stats(gun);
        GunData d = GunHelper.data(gun);
        AttachmentType[] wanted = switch (role) {
            case SNIPER -> new AttachmentType[]{AttachmentType.VARIABLE_SCOPE, AttachmentType.ACOG};
            case OFFICER -> new AttachmentType[]{AttachmentType.RED_DOT, AttachmentType.LASER};
            case HEAVY -> new AttachmentType[]{AttachmentType.BIPOD};
            default -> new AttachmentType[]{AttachmentType.FLASHLIGHT};
        };
        for (AttachmentType t : wanted) {
            if (t.fits(st) && d.inSlot(t.slot()) == null && rnd.nextFloat() < 0.7f) d = d.withAttachment(t);
        }
        GunHelper.setData(gun, d.withAmmo(GunHelper.capacity(st, d)));
        return gun;
    }

    @Override
    public GunStats gun() {
        return GunHelper.stats(getMainHandItem());
    }

    @Override
    public int grenades() {
        return grenades;
    }

    @Override
    public void setGrenades(int n) {
        grenades = n;
    }

    // ------------------------------------------------------------------ combat

    /** Fires one shot (all pellets) at the target. */
    @Override
    public void shoot(LivingEntity target, boolean moving) {
        GunStats st = gun();
        if (st == null) return;
        float spread = (Math.max(st.adsSpread(), 0.4f) * 1.5f + 2.2f) * role().spread + (moving ? 1.0f : 0f)
                + (BulletEntity.suppressed(this) ? 2.5f : 0f);
        if (ArmedMob.fire(this, target, spread, Config.MERCENARY_DAMAGE.get().floatValue(), false)) ammo--;
    }

    // ------------------------------------------------------------------ ArmedMob

    @Override
    public net.minecraft.world.entity.PathfinderMob self() {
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
    public float[] band(GunStats st) {
        return switch (st.gunClass()) {
            case PISTOL -> new float[]{6, 14};
            case SMG -> new float[]{5, 13};
            case SHOTGUN -> new float[]{3, 7};
            default -> switch (role()) {
                case SNIPER -> new float[]{22, 50};
                case HEAVY -> new float[]{9, 22};
                default -> new float[]{10, 24};
            };
        };
    }

    @Override
    public boolean sniper() {
        return role() == MercenaryRole.SNIPER;
    }

    @Override
    public int burst(RandomSource rnd) {
        return role() == MercenaryRole.HEAVY ? 7 + rnd.nextInt(8) : 3 + rnd.nextInt(4);
    }

    @Override
    public void engaged(LivingEntity target) {
        if (role() == MercenaryRole.OFFICER) alertSquad(target);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        RandomSource rnd = getRandom();
        GunStats st = gun();
        if (st != null && rnd.nextFloat() < 0.7f) {
            spawnAtLocation(new ItemStack(ModItems.AMMO.get(st.caliber()).get(), 3 + rnd.nextInt(st.pellets() > 1 ? 4 : 9)));
        }
        if (rnd.nextFloat() < 0.35f) spawnAtLocation(new ItemStack(ModItems.PARTS.get(rnd.nextInt(ModItems.PARTS.size())).get()));
        if (rnd.nextFloat() < 0.06f) {
            AttachmentType[] all = AttachmentType.values();
            spawnAtLocation(new ItemStack(ModItems.ATTACHMENTS.get(all[rnd.nextInt(all.length)]).get()));
        }
        if (grenades > 0 && rnd.nextFloat() < 0.5f) spawnAtLocation(new ItemStack(ModItems.FRAG_GRENADE.get()));
        // rarely a blueprint for the kind of gun it carried (only when killed by a player)
        de.modernarms.gun.Blueprint bp = st == null ? null : de.modernarms.gun.Blueprint.forGun(st.id());
        float bpChance = role() == MercenaryRole.OFFICER ? 0.2f : 0.05f;
        if (bp != null && recentlyHit && rnd.nextFloat() < bpChance) spawnAtLocation(new ItemStack(ModItems.BLUEPRINTS.get(bp).get()));
        if (role() == MercenaryRole.MEDIC && bandages > 0) spawnAtLocation(new ItemStack(ModItems.BANDAGE.get(), 1 + rnd.nextInt(bandages)));
        if (role() == MercenaryRole.MEDIC && rnd.nextFloat() < 0.15f) spawnAtLocation(new ItemStack(ModItems.MEDKIT.get()));
        if (role() == MercenaryRole.OFFICER && rnd.nextFloat() < 0.5f) spawnAtLocation(new ItemStack(net.minecraft.world.item.Items.EMERALD, 1 + rnd.nextInt(3)));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Ammo", ammo);
        tag.putInt("Grenades", grenades);
        tag.putString("Role", role().id());
        tag.putInt("Bandages", bandages);
        if (raidCenter != null) tag.putLong("RaidCenter", raidCenter.asLong());
        if (home != null) tag.putLong("Home", home.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ammo = tag.getInt("Ammo");
        grenades = tag.getInt("Grenades");
        bandages = tag.getInt("Bandages");
        raidCenter = tag.contains("RaidCenter") ? net.minecraft.core.BlockPos.of(tag.getLong("RaidCenter")) : null;
        if (tag.contains("Home")) setHome(net.minecraft.core.BlockPos.of(tag.getLong("Home")));
        for (MercenaryRole r : MercenaryRole.values()) {
            if (r.id().equals(tag.getString("Role"))) {
                entityData.set(ROLE, r.ordinal());
                roleFixed = true;
            }
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PILLAGER_DEATH;
    }

    // ------------------------------------------------------------------ AI

    /** MEDIC: runs to a badly hurt squad mate (or itself) and bandages it, even mid-fight. */
    static class MedicGoal extends Goal {
        private final MercenaryEntity mob;
        private MercenaryEntity patient;
        private int time, work;

        MedicGoal(MercenaryEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (mob.role() != MercenaryRole.MEDIC || mob.bandages <= 0 || (mob.tickCount + mob.getId()) % 10 != 0) return false;
            patient = null;
            double best = Double.MAX_VALUE;
            for (MercenaryEntity m : mob.level().getEntitiesOfClass(MercenaryEntity.class, mob.getBoundingBox().inflate(16))) {
                if (!m.isAlive() || m.getHealth() > m.getMaxHealth() * 0.6f) continue;
                double d = m.distanceToSqr(mob);
                if (d < best) {
                    best = d;
                    patient = m;
                }
            }
            return patient != null;
        }

        @Override
        public boolean canContinueToUse() {
            return patient != null && patient.isAlive() && mob.bandages > 0 && time < 200
                    && patient.getHealth() < patient.getMaxHealth() * 0.95f;
        }

        @Override
        public void start() {
            time = work = 0;
        }

        @Override
        public void stop() {
            patient = null;
            mob.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            time++;
            mob.getLookControl().setLookAt(patient, 30f, 30f);
            if (patient != mob && mob.distanceToSqr(patient) > 2.5 * 2.5) {
                mob.getNavigation().moveTo(patient, 1.25);
                work = 0;
                return;
            }
            mob.getNavigation().stop();
            if (patient != mob) patient.getNavigation().stop();
            if (++work >= 25) {
                patient.heal(10f);
                mob.bandages--;
                work = 0;
                mob.swing(net.minecraft.world.InteractionHand.OFF_HAND);
                mob.level().playSound(null, patient.getX(), patient.getY(), patient.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.HOSTILE, 1f, 1.1f);
                if (mob.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + patient.getBbHeight() + 0.3, patient.getZ(), 3, 0.3, 0.2, 0.3, 0);
                }
            }
        }
    }

    /** Raiders without a target push into the village. */
    static class RaidMoveGoal extends Goal {
        private final MercenaryEntity mob;

        RaidMoveGoal(MercenaryEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return mob.raidCenter != null && mob.getTarget() == null && !mob.raidCenter.closerToCenterThan(mob.position(), 6);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse() && !mob.getNavigation().isDone();
        }

        @Override
        public void start() {
            var c = mob.raidCenter;
            var p = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosTowards(mob, 16, 7, net.minecraft.world.phys.Vec3.atBottomCenterOf(c), Math.PI / 2);
            if (p == null) p = net.minecraft.world.phys.Vec3.atBottomCenterOf(c);
            mob.getNavigation().moveTo(p.x, p.y, p.z, 1.0);
        }
    }

    /**
     * A garrison mercenary gets onto a free gun of its base (machine gun nest, mortar, a parked vehicle's turret), even
     * mid-fight. Each gun is taken by one man.
     */
    static class ManGunGoal extends Goal {
        private final MercenaryEntity mob;
        private int scan, time;

        ManGunGoal(MercenaryEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private static boolean free(de.modernarms.vehicle.VehicleEntity v) {
            return v.isAlive() && v.hostile() && v.getPassengers().isEmpty() && v.getAmmo(v.currentWeapon()) > 0;
        }

        @Override
        public boolean canUse() {
            if (mob.home == null || mob.isPassenger() || --scan > 0) return false;
            scan = 40 + mob.getRandom().nextInt(20);
            de.modernarms.vehicle.VehicleEntity best = null;
            double bestD = 20 * 20;
            for (var v : mob.level().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, mob.getBoundingBox().inflate(20), ManGunGoal::free)) {
                // somebody else already on the way there
                boolean taken = false;
                for (MercenaryEntity o : mob.level().getEntitiesOfClass(MercenaryEntity.class, v.getBoundingBox().inflate(24)))
                    if (o != mob && o.post == v) taken = true;
                double d = mob.distanceToSqr(v);
                if (!taken && d < bestD) {
                    bestD = d;
                    best = v;
                }
            }
            mob.post = best;
            return best != null;
        }

        @Override
        public boolean canContinueToUse() {
            return mob.post != null && free(mob.post) && !mob.isPassenger() && time < 300;
        }

        @Override
        public void start() {
            time = 0;
        }

        @Override
        public void stop() {
            if (!mob.isPassenger()) mob.post = null;
            mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            var v = mob.post;
            time++;
            mob.getLookControl().setLookAt(v, 10f, 30f);
            double reach = v.type.length / 2 + 1.8;
            if (mob.distanceToSqr(v) < reach * reach) {
                mob.startRiding(v);
                return;
            }
            if (time % 10 == 1) mob.getNavigation().moveTo(v, 1.3);
        }
    }
}
