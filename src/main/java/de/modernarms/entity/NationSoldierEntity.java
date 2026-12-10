package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.nation.Nation;
import de.modernarms.nation.Nations;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A soldier of one of the great powers ({@link Nation}): its nation's uniform and guns, a role like the mercenaries'
 * (rifleman, marksman, machine gunner, medic, officer). It keeps to its base. It fights the mercenaries wherever it
 * meets them, the soldiers of nations its own is at war with, and the players (and their soldiers) only while its
 * nation is at war with them - otherwise it leaves them be, unless someone shoots at it first.
 * <p>
 * It also crews its base's vehicles ({@link de.modernarms.nation.NationBases}): drives or flies them round a patrol
 * ring, or keeps them where they are parked; either way the crew turns to fight what comes near and goes back after.
 */
public class NationSoldierEntity extends PathfinderMob implements ArmedMob, de.modernarms.vehicle.VehicleCrew {
    private static final EntityDataAccessor<Integer> NATION = SynchedEntityData.defineId(NationSoldierEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(NationSoldierEntity.class, EntityDataSerializers.INT);
    private int ammo, grenades;
    /** On a raid until this game time (0: not on one); then it withdraws once nobody sees it. */
    private long raidUntil;
    /** A power it fights on this errand whether or not they are at war (an ally's help against raiders, and back). */
    @Nullable
    private de.modernarms.nation.Nation foe;
    @Nullable
    private BlockPos home;
    private int homeRadius = 64;

    public NationSoldierEntity(EntityType<? extends NationSoldierEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 26).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.ARMOR, 3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(NATION, 0);
        b.define(ROLE, 0);
    }

    public Nation nation() {
        return Nation.values()[Math.floorMod(entityData.get(NATION), Nation.values().length)];
    }

    public void setNation(Nation n) {
        entityData.set(NATION, n.ordinal());
    }

    public MercenaryRole role() {
        return MercenaryRole.values()[Math.floorMod(entityData.get(ROLE), MercenaryRole.values().length)];
    }

    public void setRole(MercenaryRole r) {
        entityData.set(ROLE, r.ordinal());
    }

    /** Out on a raid until this game time ({@link de.modernarms.nation.NationRaids}). */
    public void setRaid(long until) {
        raidUntil = until;
    }

    public boolean raiding() {
        return raidUntil > 0;
    }

    public void setFoe(@Nullable de.modernarms.nation.Nation n) {
        foe = n;
    }

    @Nullable
    public de.modernarms.nation.Nation foe() {
        return foe;
    }

    public void setHome(BlockPos at, int radius) {
        home = at;
        homeRadius = radius;
        restrictTo(at, radius);
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    // ------------------------------------------------------------------ who is the enemy

    private Nations nations() {
        return level() instanceof ServerLevel sl ? Nations.get(sl) : null;
    }

    /** Whether this soldier fights that entity (players and their soldiers only in a war). */
    public boolean hostileTo(@Nullable Entity e) {
        Nations d = nations();
        if (e == null || d == null || !e.isAlive()) return false;
        if (e instanceof NationSoldierEntity o)
            return o.nation() != nation() && (d.atWar(nation(), o.nation()) || o.nation() == foe || o.foe == nation());
        if (e instanceof MercenaryEntity) return true;
        if (e instanceof Player || e instanceof SoldierEntity) return d.atWarWithPlayers(nation());
        return false;
    }

    @Override
    public boolean isAlliedTo(Entity e) {
        if (e instanceof NationSoldierEntity o && o.nation() == nation()) return true;
        return super.isAlliedTo(e);
    }

    // ------------------------------------------------------------------ as a vehicle crew

    /** How far from its patrol ring or parking place a crew chases a target. */
    public static final double LEASH = 90;
    private static final int RING = 8;
    @Nullable
    private net.minecraft.world.phys.Vec3 patrolCenter, parked;
    private double patrolRadius;
    private int waypoint = -1, leg;
    private double closest = Double.MAX_VALUE;
    /** A patrol that ends at this game time (0: for good); the crew then goes back to where it was parked. */
    private long patrolUntil;

    /** Drives (or flies) a ring of this radius round the point, for this many ticks (0: for good). */
    public void setPatrol(@Nullable net.minecraft.world.phys.Vec3 center, double radius, int ticks) {
        patrolCenter = center;
        patrolRadius = radius;
        waypoint = -1;
        patrolUntil = center == null || ticks <= 0 ? 0 : level().getGameTime() + ticks;
    }

    public boolean patrolling() {
        return patrolCenter != null;
    }

    /** Where it keeps the vehicle it crews when there is nothing to do. */
    public void setParked(@Nullable net.minecraft.world.phys.Vec3 at) {
        parked = at;
    }

    @Nullable
    public net.minecraft.world.phys.Vec3 parked() {
        return parked;
    }

    @Nullable
    private LivingEntity crewTarget(de.modernarms.vehicle.VehicleEntity v) {
        if (live(getTarget())) return getTarget();
        for (Entity e : v.getPassengers())
            if (e instanceof net.minecraft.world.entity.Mob m && live(m.getTarget())) return m.getTarget();
        return null;
    }

    private static boolean live(@Nullable LivingEntity t) {
        return t != null && t.isAlive() && !(t instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    private static double flat(net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    @Nullable
    @Override
    public DriveGoal driveGoal(de.modernarms.vehicle.VehicleEntity v) {
        if (patrolCenter != null && patrolUntil > 0 && level().getGameTime() > patrolUntil) setPatrol(null, 0, 0);
        net.minecraft.world.phys.Vec3 anchor = patrolCenter != null ? patrolCenter : parked;
        LivingEntity t = crewTarget(v);
        if (t != null && (anchor == null || flat(t.position(), anchor) < LEASH)) {
            double standoff = v.type.aircraft ? 18 : net.minecraft.util.Mth.clamp(CrewGunGoal.range(v.currentWeapon()) * 0.25, 14, 30);
            if (flat(v.position(), t.position()) < standoff * 1.3 && hasLineOfSight(t)) return null;
            return new DriveGoal(t.position(), standoff, false);
        }
        if (patrolCenter != null) {
            if (waypoint < 0) {
                double a = Math.atan2(v.getZ() - patrolCenter.z, v.getX() - patrolCenter.x);
                waypoint = Math.floorMod((int) Math.round(a / (Math.PI * 2 / RING)) + 1, RING);
                leg = 0;
                closest = Double.MAX_VALUE;
            }
            net.minecraft.world.phys.Vec3 p = ringPoint(v, waypoint);
            if (p != null) {
                double d = flat(v.position(), p);
                if (d < closest - 1) {
                    closest = d;
                    leg = 0;
                } else if (++leg > 120) p = null;
            }
            for (int i = 0; i < RING && (p == null || flat(v.position(), p) < (v.type.aircraft ? 12 : 9)); i++) {
                waypoint = (waypoint + 1) % RING;
                leg = 0;
                p = ringPoint(v, waypoint);
                closest = p == null ? Double.MAX_VALUE : flat(v.position(), p);
            }
            return p == null ? null : new DriveGoal(p, 3, false, true);
        }
        if (parked != null && flat(v.position(), parked) > 3) return new DriveGoal(parked, 2.5, v.type.aircraft);
        return null;
    }

    /** A point of the patrol ring on dry ground about level with its middle (a helicopter takes it as it is). */
    @Nullable
    private net.minecraft.world.phys.Vec3 ringPoint(de.modernarms.vehicle.VehicleEntity v, int i) {
        double a = i * Math.PI * 2 / RING;
        if (v.type.aircraft) return patrolCenter.add(Math.cos(a) * patrolRadius, 22, Math.sin(a) * patrolRadius);
        for (double r : new double[]{patrolRadius, patrolRadius - 6, patrolRadius + 6, patrolRadius - 12}) {
            int x = net.minecraft.util.Mth.floor(patrolCenter.x + Math.cos(a) * r), z = net.minecraft.util.Mth.floor(patrolCenter.z + Math.sin(a) * r);
            if (!level().hasChunkAt(new BlockPos(x, 0, z))) continue;
            int y = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - patrolCenter.y) > 8) continue;
            if (!level().getFluidState(new BlockPos(x, y - 1, z)).isEmpty() || !level().getFluidState(new BlockPos(x, y, z)).isEmpty()) continue;
            return new net.minecraft.world.phys.Vec3(x + 0.5, y, z + 0.5);
        }
        return null;
    }

    @Override
    public boolean friendly(Entity e) {
        return e instanceof NationSoldierEntity o && (o.nation() == nation() || !hostileTo(o))
                || e instanceof de.modernarms.vehicle.VehicleEntity v && !v.getPassengers().isEmpty() && friendly(v.getPassengers().get(0))
                || (e instanceof Player || e instanceof SoldierEntity) && !hostileTo(e);
    }

    @Override
    public void tookTheWheel(de.modernarms.vehicle.VehicleEntity v) {
        if (parked == null && patrolCenter == null) parked = v.position();
    }

    private static final net.minecraft.resources.ResourceLocation VEHICLE_SIGHT = de.modernarms.ModernArms.id("nation_vehicle_sight");

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        // a raid that is over: the men withdraw (vanish) once no player is close enough to see it
        if (raidUntil > 0 && level().getGameTime() > raidUntil && tickCount % 20 == 0 && level().getNearestPlayer(this, 48) == null) {
            if (getVehicle() instanceof de.modernarms.vehicle.VehicleEntity v && v.getFirstPassenger() == this) {
                v.getPassengers().forEach(Entity::discard);
                v.discard();
            }
            discard();
            return;
        }
        // a vehicle crew looks out farther (its gun reaches farther, and it can drive there)
        var range = getAttribute(Attributes.FOLLOW_RANGE);
        boolean riding = getVehicle() instanceof de.modernarms.vehicle.VehicleEntity;
        if (range != null && riding != range.hasModifier(VEHICLE_SIGHT)) {
            if (riding) range.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(VEHICLE_SIGHT, 40,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            else range.removeModifier(VEHICLE_SIGHT);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new CrewGunGoal(this, false, (m, e) -> e instanceof NationSoldierEntity o && o.nation() == nation()));
        goalSelector.addGoal(2, new GunAttackGoal(this));
        goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.9));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, NationSoldierEntity.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::hostileTo) {
            @Override
            protected AABB getTargetSearchArea(double r) {
                return mob.getBoundingBox().inflate(r, SoldierEntity.SEARCH_HEIGHT, r);
            }
        });
    }

    // ------------------------------------------------------------------ equipment

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        SpawnGroupData r = super.finalizeSpawn(level, difficulty, reason, data);
        RandomSource rnd = level.getRandom();
        int roll = rnd.nextInt(100);
        MercenaryRole role = roll < 58 ? MercenaryRole.RIFLEMAN : roll < 70 ? MercenaryRole.HEAVY : roll < 80 ? MercenaryRole.SNIPER
                : roll < 92 ? MercenaryRole.MEDIC : MercenaryRole.OFFICER;
        setRole(role);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(role.health + 2);
        setHealth(getMaxHealth());
        setItemSlot(EquipmentSlot.MAINHAND, gunFor(nation(), role, rnd));
        setDropChance(EquipmentSlot.MAINHAND, 0.04f);
        if (role != MercenaryRole.OFFICER) {
            setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BALLISTIC_HELMET.get()));
            setDropChance(EquipmentSlot.HEAD, 0.03f);
        }
        if (role == MercenaryRole.HEAVY || rnd.nextFloat() < 0.35f) {
            setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.PLATE_CARRIER.get()));
            setDropChance(EquipmentSlot.CHEST, 0.03f);
        }
        grenades = rnd.nextFloat() < 0.5f ? 1 : 0;
        GunStats st = gun();
        ammo = st == null ? 0 : GunHelper.capacity(st, GunHelper.data(getMainHandItem()));
        return r;
    }

    public static ItemStack gunFor(Nation n, MercenaryRole role, RandomSource rnd) {
        List<String> pool = switch (role) {
            case HEAVY -> n.mgs;
            case SNIPER -> n.snipers;
            case MEDIC -> n.medics;
            case OFFICER -> n.officers;
            default -> n.rifles;
        };
        String id = pool.get(rnd.nextInt(pool.size()));
        var item = ModItems.GUNS.get(id);
        if (item == null) item = ModItems.GUNS.get("m4a1");
        ItemStack gun = item.get().createFull();
        GunStats st = GunHelper.stats(gun);
        GunData d = GunHelper.data(gun);
        AttachmentType[] wanted = switch (role) {
            case SNIPER -> new AttachmentType[]{AttachmentType.VARIABLE_SCOPE, AttachmentType.ACOG};
            case HEAVY -> new AttachmentType[]{AttachmentType.BIPOD};
            default -> new AttachmentType[]{AttachmentType.RED_DOT, AttachmentType.GRIP, AttachmentType.FLASHLIGHT};
        };
        for (AttachmentType t : wanted) if (st != null && t.fits(st) && d.inSlot(t.slot()) == null && rnd.nextFloat() < 0.6f) d = d.withAttachment(t);
        if (st != null) GunHelper.setData(gun, d.withAmmo(GunHelper.capacity(st, d)));
        return gun;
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
        float spread = (Math.max(st.adsSpread(), 0.4f) * 1.4f + 2.0f) * role().spread + (moving ? 1.0f : 0f);
        spread *= de.modernarms.infantry.Infantry.spreadFactor(this, false);
        if (ArmedMob.fire(this, target, spread, Config.MERCENARY_DAMAGE.get().floatValue(), false)) ammo--;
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
    public boolean takesCover() {
        return true;
    }

    @Override
    public SoundSource soundSource() {
        return SoundSource.NEUTRAL;
    }

    @Override
    public boolean mayGrenade(net.minecraft.world.phys.Vec3 at) {
        // never into a crowd of their own
        return level().getEntitiesOfClass(NationSoldierEntity.class, new AABB(at, at).inflate(5), s -> s.nation() == nation()).isEmpty();
    }

    // ------------------------------------------------------------------ life and death

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // a shot at a soldier of a nation one is not at war with angers them (a little; killing one much more)
        if (source.getEntity() instanceof ServerPlayer p && level() instanceof ServerLevel sl && !Nations.get(sl).atWarWithPlayers(nation())
                && !p.isCreative() && amount > 0.5f && isAlive() && tickCount - lastProvoked > 100) {
            lastProvoked = tickCount;
            Nations.get(sl).change(sl, nation(), -3);
        }
        return super.hurt(source, amount);
    }

    private int lastProvoked = -1000;

    @Override
    public void die(DamageSource source) {
        if (raidUntil > 0) de.modernarms.nation.NationRaids.died(getUUID());
        if (level() instanceof ServerLevel sl) {
            ServerPlayer by = source.getEntity() instanceof ServerPlayer p ? p
                    : source.getEntity() instanceof SoldierEntity s && s.getOwner() instanceof ServerPlayer o ? o : null;
            if (by != null) Nations.soldierKilled(sl, by, nation());
        }
        super.die(source);
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.modernarms.nation_soldier." + nation().id);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putString("nation", nation().id);
        t.putInt("role", role().ordinal());
        t.putInt("ammo", ammo);
        t.putInt("grenades", grenades);
        if (raidUntil > 0) t.putLong("raidUntil", raidUntil);
        if (foe != null) t.putString("foe", foe.id);
        if (home != null) {
            t.putLong("home", home.asLong());
            t.putInt("homeRadius", homeRadius);
        }
        if (patrolCenter != null) {
            t.putDouble("PatrolX", patrolCenter.x);
            t.putDouble("PatrolY", patrolCenter.y);
            t.putDouble("PatrolZ", patrolCenter.z);
            t.putDouble("PatrolRadius", patrolRadius);
            t.putLong("PatrolUntil", patrolUntil);
        }
        if (parked != null) {
            t.putDouble("ParkedX", parked.x);
            t.putDouble("ParkedY", parked.y);
            t.putDouble("ParkedZ", parked.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        Nation n = Nation.byId(t.getString("nation"));
        if (n != null) setNation(n);
        setRole(MercenaryRole.values()[Math.floorMod(t.getInt("role"), MercenaryRole.values().length)]);
        ammo = t.getInt("ammo");
        grenades = t.getInt("grenades");
        raidUntil = t.getLong("raidUntil");
        foe = t.contains("foe") ? de.modernarms.nation.Nation.byId(t.getString("foe")) : null;
        if (t.contains("home")) setHome(BlockPos.of(t.getLong("home")), t.getInt("homeRadius"));
        if (t.contains("PatrolX")) {
            patrolCenter = new net.minecraft.world.phys.Vec3(t.getDouble("PatrolX"), t.getDouble("PatrolY"), t.getDouble("PatrolZ"));
            patrolRadius = t.getDouble("PatrolRadius");
            patrolUntil = t.getLong("PatrolUntil");
        }
        if (t.contains("ParkedX")) parked = new net.minecraft.world.phys.Vec3(t.getDouble("ParkedX"), t.getDouble("ParkedY"), t.getDouble("ParkedZ"));
    }
}
