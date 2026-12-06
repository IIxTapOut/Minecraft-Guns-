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
public class MercenaryEntity extends Monster {
    private static final List<String> PISTOLS = List.of("glock_17", "m1911", "desert_eagle", "sw_686");
    private static final List<String> SMGS = List.of("mp5", "uzi", "p90", "mp7");
    private static final List<String> RIFLES = List.of("ak47", "m4a1", "aug", "ak74", "g36", "scar_h");
    private static final List<String> SHOTGUNS = List.of("remington_870", "benelli_m4", "double_barrel", "spas_12");

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ROLE =
            net.minecraft.network.syncher.SynchedEntityData.defineId(MercenaryEntity.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
    private boolean roleFixed;
    private net.minecraft.core.BlockPos raidCenter;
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
        goalSelector.addGoal(2, new GunAttackGoal(this));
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

    public GunStats gun() {
        return GunHelper.stats(getMainHandItem());
    }

    public int grenades() {
        return grenades;
    }

    public void setGrenades(int n) {
        grenades = n;
    }

    // ------------------------------------------------------------------ combat

    /** Fires one shot (all pellets) at the target. */
    void shoot(LivingEntity target, boolean moving) {
        GunStats st = gun();
        if (st == null || !(level() instanceof ServerLevel sl)) return;
        ItemStack stack = getMainHandItem();
        GunData d = GunHelper.data(stack);
        RandomSource rnd = getRandom();
        Vec3 eye = getEyePosition();
        Vec3 aim = target.getEyePosition().add(0, -0.35, 0);
        Vec3 look = aim.subtract(eye).normalize();
        float spread = (Math.max(st.adsSpread(), 0.4f) * 1.5f + 2.2f) * role().spread + (moving ? 1.0f : 0f)
                + (BulletEntity.suppressed(this) ? 2.5f : 0f);
        if (st.gunClass() == GunClass.SHOTGUN) spread = Math.max(spread, st.adsSpread());
        float damage = GunHelper.damage(st, d) * Config.MERCENARY_DAMAGE.get().floatValue();
        for (int i = 0; i < Math.max(1, st.pellets()); i++) {
            Vec3 dir = GunServerHandler.applySpread(look, st.pellets() > 1 ? st.adsSpread() + 1.5f : spread, rnd);
            if (st.pellets() > 1 && i == 0) dir = GunServerHandler.applySpread(look, spread * 0.5f, rnd);
            BulletEntity b = new BulletEntity(sl, this, damage, st.armorPenetration(), st.headshotMultiplier(), st.effectiveRange(), st.knockback());
            b.setDiameter(st.caliber().diameterMm());
            b.launch(eye.add(look.scale(0.6)), dir, st.muzzleVelocity());
            sl.addFreshEntity(b);
        }
        boolean suppressed = d.has(AttachmentType.SUPPRESSOR);
        SoundEvent sound = suppressed ? (st.gunClass() == GunClass.PISTOL || st.gunClass() == GunClass.SMG
                ? ModSounds.SUPPRESSED_PISTOL.get() : ModSounds.SUPPRESSED_RIFLE.get()) : ModSounds.shot(st);
        GunServerHandler.playShotSound(sl, this, st, sound, suppressed ? 1f : st.soundVolume(), suppressed, 0.96f + rnd.nextFloat() * 0.08f);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 muzzle = eye.add(look.scale(1.1)).add(right.scale(0.3)).add(0, -0.25, 0);
        if (!suppressed) sl.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.02, 0.02, 0.02, 0.005);
        sl.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 2, 0.03, 0.03, 0.03, 0.01);
        ammo--;
    }

    void sound(SoundEvent s, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, 0.8f, pitch);
    }

    /** Lob a frag grenade so it lands near the given point. */
    void throwGrenade(Vec3 at) {
        if (grenades <= 0 || !(level() instanceof ServerLevel sl)) return;
        grenades--;
        GrenadeEntity g = new GrenadeEntity(sl, this, GrenadeEntity.Kind.FRAG, 45 + getRandom().nextInt(20));
        Vec3 from = getEyePosition().add(0, -0.1, 0);
        g.setPos(from.x, from.y, from.z);
        Vec3 d = at.subtract(from);
        double horiz = d.horizontalDistance();
        int t = Mth.clamp((int) (horiz * 1.6), 12, 34);
        double drag = (1 - Math.pow(0.985, t)) / 0.015;
        double vy = (d.y + 0.025 * t * (t + 1)) / t;
        g.setDeltaMovement(d.x / drag, vy, d.z / drag);
        sl.addFreshEntity(g);
        sound(ModSounds.GRENADE_PIN.get(), 1f);
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.HOSTILE, 0.6f, 0.6f);
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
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
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ammo = tag.getInt("Ammo");
        grenades = tag.getInt("Grenades");
        bandages = tag.getInt("Bandages");
        raidCenter = tag.contains("RaidCenter") ? net.minecraft.core.BlockPos.of(tag.getLong("RaidCenter")) : null;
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

    /**
     * Ranged combat with a gun: distance keeping, strafing, line-of-sight checks, a short reaction time,
     * bursts, reloads and the occasional grenade.
     */
    static class GunAttackGoal extends Goal {
        private final MercenaryEntity mob;
        private LivingEntity target;
        private int seeTime, unseenTime, cooldown, burstLeft, reload, reloadTotal, grenadeCooldown, strafeTime;
        private boolean strafeLeft, strafeBack;

        GunAttackGoal(MercenaryEntity mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mob.getTarget();
            return t != null && t.isAlive() && mob.gun() != null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            target = mob.getTarget();
            if (mob.role() == MercenaryRole.OFFICER && target != null) mob.alertSquad(target);
            mob.setAggressive(true);
            cooldown = 12 + mob.getRandom().nextInt(10); // reaction time
            grenadeCooldown = 60;
        }

        @Override
        public void stop() {
            mob.setAggressive(false);
            mob.getMoveControl().strafe(0, 0);
            mob.getNavigation().stop();
            seeTime = unseenTime = 0;
            target = null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private float[] band(GunStats st) {
            return switch (st.gunClass()) {
                case PISTOL -> new float[]{6, 14};
                case SMG -> new float[]{5, 13};
                case SHOTGUN -> new float[]{3, 7};
                default -> switch (mob.role()) {
                    case SNIPER -> new float[]{22, 50};
                    case HEAVY -> new float[]{9, 22};
                    default -> new float[]{10, 24};
                };
            };
        }

        @Override
        public void tick() {
            target = mob.getTarget();
            GunStats st = mob.gun();
            if (target == null || st == null) return;
            double dist = mob.distanceTo(target);
            boolean sees = mob.getSensing().hasLineOfSight(target);
            if (sees) {
                seeTime++;
                unseenTime = 0;
            } else {
                seeTime = 0;
                unseenTime++;
            }
            float[] band = band(st);
            mob.getLookControl().setLookAt(target, 30f, 30f);

            // movement: close in, back off, or strafe inside the preferred band
            if (!sees || dist > band[1]) {
                mob.getMoveControl().strafe(0, 0);
                mob.getNavigation().moveTo(target, 1.0);
            } else if (dist < band[0]) {
                mob.getNavigation().stop();
                Vec3 away = DefaultRandomPos.getPosAway(mob, 8, 4, target.position());
                if (away != null) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.1);
            } else {
                mob.getNavigation().stop();
                if (--strafeTime <= 0) {
                    strafeTime = 20 + mob.getRandom().nextInt(30);
                    strafeLeft = mob.getRandom().nextBoolean();
                    strafeBack = mob.getRandom().nextFloat() < 0.3f;
                }
                mob.getMoveControl().strafe(strafeBack ? -0.3f : 0.1f, strafeLeft ? 0.45f : -0.45f);
            }

            // grenade: flush out a target hiding behind cover, or now and then at a group
            if (grenadeCooldown > 0) grenadeCooldown--;
            if (mob.grenades() > 0 && grenadeCooldown <= 0 && dist > 6 && dist < 18
                    && (unseenTime > 30 || (sees && mob.getRandom().nextInt(300) == 0))) {
                mob.throwGrenade(target.position());
                grenadeCooldown = 200 + mob.getRandom().nextInt(200);
                cooldown = Math.max(cooldown, 15);
            }

            // reloading
            if (reload > 0) {
                reload--;
                if (st.singleShellReload()) {
                    if (reload % 12 == 0 && mob.ammo < st.magazine()) {
                        mob.ammo++;
                        mob.sound(ModSounds.SHELL_INSERT.get(), 1f);
                    }
                    if (mob.ammo >= st.magazine()) reload = 0;
                    if (reload == 0 && st.pumpAction()) mob.sound(ModSounds.PUMP.get(), 1f);
                } else {
                    if (reload == reloadTotal / 2) mob.sound(st.breakAction() ? ModSounds.SHELL_INSERT.get() : ModSounds.MAG_IN.get(), 1f);
                    if (reload == 0) {
                        mob.ammo = GunHelper.capacity(st, GunHelper.data(mob.getMainHandItem()));
                        mob.sound(st.breakAction() ? ModSounds.BREAK_CLOSE.get()
                                : st.boltAction() ? ModSounds.BOLT.get() : ModSounds.CHARGE.get(), 1f);
                    }
                }
                return;
            }
            if (mob.ammo <= 0) {
                reloadTotal = reload = st.singleShellReload() ? 12 * st.magazine() : st.reloadTicks() + 10;
                if (!st.singleShellReload()) mob.sound(st.breakAction() ? ModSounds.BREAK_OPEN.get() : ModSounds.MAG_OUT.get(), 1f);
                burstLeft = 0;
                return;
            }

            // firing
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            boolean sniper = mob.role() == MercenaryRole.SNIPER;
            if (sniper && sees && seeTime < 30 && seeTime % 6 == 0 && mob.level() instanceof ServerLevel sl) {
                // scope glint: the tell that someone is lining up a shot
                Vec3 g = mob.getEyePosition().add(target.getEyePosition().subtract(mob.getEyePosition()).normalize().scale(0.5));
                sl.sendParticles(ParticleTypes.END_ROD, g.x, g.y, g.z, 1, 0, 0, 0, 0);
            }
            double maxRange = sniper ? 72 : Math.min(40, st.effectiveRange() * 1.4);
            if (!sees || seeTime < (sniper ? 30 : 5) || dist > maxRange) return;
            boolean moving = mob.getDeltaMovement().horizontalDistanceSqr() > 0.002;
            mob.shoot(target, moving);
            int interval = Math.max(2, Math.round(1200f / st.rpm()));
            boolean auto = st.fireModes().contains(FireMode.AUTO);
            if (auto) {
                if (burstLeft <= 0) burstLeft = mob.role() == MercenaryRole.HEAVY ? 7 + mob.getRandom().nextInt(8) : 3 + mob.getRandom().nextInt(4);
                burstLeft--;
                cooldown = burstLeft > 0 ? interval : 14 + mob.getRandom().nextInt(16);
            } else if (st.boltAction() || st.pumpAction()) {
                cooldown = Math.max(interval, 22) + mob.getRandom().nextInt(8);
                mob.sound(st.pumpAction() ? ModSounds.PUMP.get() : ModSounds.BOLT.get(), 1f);
            } else {
                cooldown = Math.max(interval, 7) + mob.getRandom().nextInt(7);
            }
        }
    }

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
}
