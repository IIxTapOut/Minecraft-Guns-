package de.modernarms.base;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The command post of a mercenary base: wakes up when a player first comes near, takes command of the garrison the
 * structure placed and adds to it by how far the base lies from the world spawn ({@link #tierFor}), sends for
 * reinforcements while the fight goes against it, and gives the base up once the last defender is down. A boss bar
 * shows the garrison to players in the base.
 * <p>
 * Places for the extra vehicles, the gate and the reinforcements are stored in the block entity's data in the
 * structure template's frame (the command post facing north) and turned with the block's facing.
 */
public class BaseCommandBlockEntity extends BlockEntity {
    /** A player this close wakes the base up. */
    public static final double WAKE_RANGE = 112;
    /** Defenders count while they are this close; players this close see the boss bar. */
    public static final double AREA = 56;
    public static final int REINFORCE_COOLDOWN = 900;
    public static final ResourceKey<LootTable> SPOILS = ResourceKey.create(Registries.LOOT_TABLE, ModernArms.id("chests/military_base_command"));

    /** 0 asleep, then 1..3 */
    private int tier;
    private boolean captured;
    private int garrison, waves, cooldown;
    private final List<int[]> park = new ArrayList<>();
    private int[] gate = {0, 24};
    /** Layout extras: the helipad of a light helicopter, the shed of a light armoured vehicle {dx, dz, yaw}; null: none. */
    private int[] pad, shed;
    private ServerBossEvent bar;

    public BaseCommandBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.BASE_COMMAND_BE.get(), pos, state);
    }

    public int tier() {
        return tier;
    }

    public boolean captured() {
        return captured;
    }

    /** Strength of a base by its distance from the world spawn: 1 near it, 3 far out. */
    public static int tierFor(ServerLevel level, BlockPos pos) {
        BlockPos spawn = level.getSharedSpawnPos();
        double d = Math.hypot(pos.getX() - spawn.getX(), pos.getZ() - spawn.getZ());
        return d < 800 ? 1 : d < 2000 ? 2 : 3;
    }

    // ------------------------------------------------------------------ ticking

    public static void serverTick(Level level, BlockPos pos, BlockState state, BaseCommandBlockEntity be) {
        // on the map once somebody has come near (or always, with discovery off); then kept up to date
        if (level instanceof ServerLevel s && s.getGameTime() % 100 == Math.floorMod(pos.asLong(), 100)) {
            // found by reconnaissance: the post takes the place of the rough mark
            BlockPos spotted = de.modernarms.map.MapIntel.spottedNear(s, pos, 96);
            if (spotted != null) de.modernarms.map.MapIntel.forget(s, spotted);
            if (spotted != null || !de.modernarms.Config.MAP_DISCOVERY.get() || de.modernarms.map.MapIntel.known(s, pos)
                    || de.modernarms.map.MapDiscovery.seen(s, Vec3.atCenterOf(pos), de.modernarms.map.MapDiscovery.REACH))
                de.modernarms.map.MapIntel.note(s, pos, be.captured ? de.modernarms.map.MapMarker.Kind.BASE_TAKEN : de.modernarms.map.MapMarker.Kind.BASE);
        }
        if (!(level instanceof ServerLevel sl) || be.captured) return;
        if (sl.getGameTime() % 20 != Math.floorMod(pos.asLong(), 20) && be.tier > 0) {
            be.updateBarPlayers(sl);
            return;
        }
        if (be.tier == 0) {
            Player p = sl.getNearestPlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, WAKE_RANGE, e -> !e.isSpectator());
            if (p != null) be.wake(sl, tierFor(sl, pos));
            return;
        }
        be.updateBarPlayers(sl);
        List<MercenaryEntity> alive = be.defenders(sl);
        if (be.bar != null) {
            be.bar.setProgress(be.garrison <= 0 ? 0f : Mth.clamp(alive.size() / (float) be.garrison, 0f, 1f));
            be.bar.setName(Component.translatable("event.modernarms.base", alive.size()));
        }
        if (be.cooldown > 0) be.cooldown -= 20;
        boolean contested = sl.getNearestPlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, AREA * 1.5, e -> !e.isSpectator()) != null;
        if (!alive.isEmpty() && contested && be.waves > 0 && be.cooldown <= 0 && alive.size() * 2 < be.garrison) {
            be.reinforce(sl);
        }
        if (alive.isEmpty() && contested) be.capture(sl);
    }

    /** First contact: the garrison is placed under command and brought up to strength for this tier. */
    public void wake(ServerLevel sl, int t) {
        tier = Mth.clamp(t, 1, 3);
        int claimed = 0;
        for (MercenaryEntity m : sl.getEntitiesOfClass(MercenaryEntity.class, new AABB(worldPosition).inflate(AREA))) {
            if (m.home() == null && m.raidCenter() == null) {
                m.setHome(worldPosition);
                claimed++;
            }
        }
        // more men, and heavier vehicles, the farther out the base lies
        MercenaryRole[][] extra = {{}, {MercenaryRole.HEAVY, MercenaryRole.RIFLEMAN, MercenaryRole.OFFICER},
                {MercenaryRole.HEAVY, MercenaryRole.RIFLEMAN, MercenaryRole.OFFICER, MercenaryRole.SNIPER, MercenaryRole.HEAVY, MercenaryRole.MEDIC}};
        int added = 0;
        for (MercenaryRole r : extra[tier - 1]) {
            if (spawnMercenary(sl, r, around(sl, new int[]{0, 3}, 6)) != null) added++;
        }
        // light vehicles only: an MRAP or a Fennek, far out a Wiesel too
        VehicleType[] vehicles = {null, lightVehicle(sl), VehicleType.WIESEL};
        for (int i = 1; i < tier && i - 1 < park.size(); i++) {
            int[] slot = park.get(i - 1);
            spawnVehicle(sl, vehicles[i], slot);
            // and a crewman for it
            if (spawnMercenary(sl, MercenaryRole.RIFLEMAN, around(sl, slot, 3)) != null) added++;
        }
        // the shed holds a light armoured vehicle, the helipad a light helicopter that goes up at once
        if (shed != null && tier >= 2) {
            spawnVehicle(sl, tier >= 3 ? VehicleType.WIESEL : VehicleType.FENNEK, shed);
            if (spawnMercenary(sl, MercenaryRole.RIFLEMAN, around(sl, shed, 3)) != null) added++;
        }
        garrison = claimed + added;
        if (pad != null && tier >= 2) {
            VehicleEntity heli = spawnVehicle(sl, VehicleType.LITTLE_BIRD, pad);
            if (heli != null) {
                heli.rotor = heli.prevRotor = 1f;
                crew(sl, heli, AIR_RING, MercenaryRole.RIFLEMAN, MercenaryRole.RIFLEMAN);
            }
        }
        // a jeep patrol out on the road round the base
        VehicleEntity jeep = spawnVehicle(sl, VehicleType.JEEP, new int[]{gate[0], gate[1] + 8, 0});
        if (jeep != null) jeep.setFuel(VehicleType.JEEP.fuelCapacity);
        crew(sl, jeep, PATROL_RING, MercenaryRole.RIFLEMAN, MercenaryRole.HEAVY);
        waves = tier;
        bar = new ServerBossEvent(Component.translatable("event.modernarms.base", garrison),
                tier == 3 ? BossEvent.BossBarColor.RED : tier == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE,
                BossEvent.BossBarOverlay.NOTCHED_10);
        setChanged();
    }

    private void reinforce(ServerLevel sl) {
        waves--;
        cooldown = REINFORCE_COOLDOWN;
        int n = 2 + tier / 2;
        for (int i = 0; i < n; i++) {
            MercenaryRole r = i == 0 && tier >= 2 ? MercenaryRole.HEAVY : MercenaryRole.random(sl.getRandom());
            MercenaryEntity m = spawnMercenary(sl, r, around(sl, gate, 4));
            if (m != null) {
                Player p = sl.getNearestPlayer(m, AREA * 2);
                if (p != null && !p.isCreative()) m.setTarget(p);
            }
        }
        Vec3 g = world(gate);
        // the far bases also call in their helicopter, the first time
        if (tier >= 3 && waves == tier - 1) sendHelicopter(sl);
        sl.playSound(null, g.x, g.y, g.z, SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 1.5f, 0.7f);
        for (ServerPlayer p : bar == null ? List.<ServerPlayer>of() : List.copyOf(bar.getPlayers()))
            p.displayClientMessage(Component.translatable("message.modernarms.base.reinforcements"), true);
        setChanged();
    }

    /** The lighter of the two wheeled vehicles a base can have. */
    private static VehicleType lightVehicle(ServerLevel sl) {
        return sl.getRandom().nextBoolean() ? VehicleType.MRAP : VehicleType.FENNEK;
    }

    /** A light helicopter flies in from well beyond the gate, already up and running, and joins the fight. */
    public void sendHelicopter(ServerLevel sl) {
        Vec3 c = world(center()), g = world(gate);
        Vec3 out = g.subtract(c).normalize();
        Vec3 at = c.add(out.scale(90));
        double y = Math.max(worldPosition.getY(), sl.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x), Mth.floor(at.z))) + 30;
        float yaw = (float) Math.toDegrees(Math.atan2(out.x, -out.z)); // facing in, towards the base
        VehicleEntity heli = spawnVehicle(sl, VehicleType.LITTLE_BIRD, new Vec3(at.x, y, at.z), yaw);
        if (heli == null) return;
        heli.rotor = heli.prevRotor = 1f;
        crew(sl, heli, AIR_RING, MercenaryRole.RIFLEMAN, MercenaryRole.RIFLEMAN);
        Player p = sl.getNearestPlayer(c.x, c.y, c.z, AREA * 2, e -> !e.isSpectator() && !((Player) e).isCreative());
        if (p != null) for (var e : heli.getPassengers()) if (e instanceof MercenaryEntity m) m.setTarget(p);
    }

    /** The last defender is down: spoils, the vehicles become fair game, no more reinforcements. */
    public void capture(ServerLevel sl) {
        captured = true;
        BlockPos pos = worldPosition;
        for (VehicleEntity v : sl.getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(AREA), VehicleEntity::hostile))
            if (!v.enemyCrewAboard()) v.setFaction("");
        LootTable table = sl.getServer().reloadableRegistries().getLootTable(SPOILS);
        LootParams params = new LootParams.Builder(sl).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .create(LootContextParamSets.CHEST);
        Vec3 drop = Vec3.atCenterOf(pos).add(0, 0.6, 0);
        for (int i = 0; i < tier; i++)
            for (ItemStack st : table.getRandomItems(params))
                sl.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(sl, drop.x, drop.y, drop.z, st));
        ExperienceOrb.award(sl, drop, 40 * tier);
        sl.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
        var adv = sl.getServer().getAdvancements().get(ModernArms.id("base_captured"));
        for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, new AABB(pos).inflate(AREA * 1.5))) {
            p.displayClientMessage(Component.translatable("message.modernarms.base.captured"), false);
            de.modernarms.record.ServiceRecord.add(p, de.modernarms.record.ServiceRecord.BASES, 1);
            if (adv != null) p.getAdvancements().award(adv, "captured");
        }
        if (bar != null) bar.removeAllPlayers();
        sl.setBlock(pos, getBlockState().setValue(BaseCommandBlock.CAPTURED, true), 3);
        setChanged();
    }

    /** Living mercenaries of this base inside its area. */
    public List<MercenaryEntity> defenders(ServerLevel sl) {
        return sl.getEntitiesOfClass(MercenaryEntity.class, new AABB(worldPosition).inflate(AREA, 32, AREA),
                m -> m.isAlive() && worldPosition.equals(m.home()));
    }

    private void updateBarPlayers(ServerLevel sl) {
        if (bar == null) return;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer p : sl.players()) {
            boolean near = !p.isSpectator() && Math.hypot(p.getX() - c.x, p.getZ() - c.z) < AREA && Math.abs(p.getY() - c.y) < 40;
            if (near && !bar.getPlayers().contains(p)) bar.addPlayer(p);
            if (!near && bar.getPlayers().contains(p)) bar.removePlayer(p);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (bar != null) bar.removeAllPlayers();
    }

    // ------------------------------------------------------------------ spawning

    private Rotation rotation() {
        Direction f = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        return switch (f) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** A template-frame offset {dx, dz} from the command post, in the world (on the post's level). */
    private Vec3 world(int[] off) {
        BlockPos r = new BlockPos(off[0], 0, off[1]).rotate(rotation());
        return Vec3.atBottomCenterOf(worldPosition.offset(r.getX(), 0, r.getZ()));
    }

    /** Ground spot near a template-frame offset with room to stand. */
    private Vec3 around(ServerLevel sl, int[] off, int spread) {
        Vec3 c = world(off);
        for (int i = 0; i < 16; i++) {
            int x = Mth.floor(c.x) + (i == 0 ? 0 : sl.getRandom().nextInt(spread * 2 + 1) - spread);
            int z = Mth.floor(c.z) + (i == 0 ? 0 : sl.getRandom().nextInt(spread * 2 + 1) - spread);
            int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - worldPosition.getY()) > 6) continue;
            BlockPos p = new BlockPos(x, y, z);
            if (sl.getBlockState(p).isAir() && sl.getBlockState(p.above()).isAir() && sl.getFluidState(p.below()).isEmpty())
                return Vec3.atBottomCenterOf(p);
        }
        return c;
    }

    private MercenaryEntity spawnMercenary(ServerLevel sl, MercenaryRole role, Vec3 at) {
        MercenaryEntity m = ModEntities.MERCENARY.get().create(sl);
        if (m == null) return null;
        m.moveTo(at.x, at.y, at.z, sl.getRandom().nextFloat() * 360f, 0f);
        m.setRole(role);
        m.finalizeSpawn(sl, sl.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.STRUCTURE, null);
        m.setPersistenceRequired();
        m.setHome(worldPosition);
        sl.addFreshEntity(m);
        return m;
    }

    /** A vehicle on the ground at a template-frame slot {dx, dz, yaw}. */
    private VehicleEntity spawnVehicle(ServerLevel sl, VehicleType type, int[] slot) {
        Vec3 at = world(slot);
        int y = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
        if (y > worldPosition.getY() + 2) {
            // under a roof (the vehicle shed): the floor at the level of the base, not the roof
            for (int yy = worldPosition.getY() - 2; yy <= worldPosition.getY() + 2; yy++) {
                BlockPos p = BlockPos.containing(at.x, yy, at.z);
                if (!sl.getBlockState(p.below()).isAir() && sl.getBlockState(p).isAir() && sl.getBlockState(p.above()).isAir()) {
                    y = yy;
                    break;
                }
            }
        }
        return spawnVehicle(sl, type, new Vec3(at.x, y, at.z), rotation().rotate(0, 4) * 90f + (slot.length > 2 ? slot[2] : 0));
    }

    private VehicleEntity spawnVehicle(ServerLevel sl, VehicleType type, Vec3 at, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(sl);
        if (v == null) return null;
        v.moveTo(at.x, at.y, at.z, yaw, 0f);
        v.turretYaw = v.prevTurretYaw = yaw;
        v.initNew();
        v.setFuel(type.fuelCapacity * 0.5f);
        for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.mainGun() ? Math.min(w.capacity, 12) : w.capacity);
        v.setFaction(VehicleEntity.MERCENARY);
        sl.addFreshEntity(v);
        return v;
    }

    /** Mercenaries who get straight into a vehicle (driver first, then the gunner) and work a route round the base. */
    private void crew(ServerLevel sl, VehicleEntity v, double ring, MercenaryRole... roles) {
        if (v == null) return;
        Vec3 c = world(center());
        for (MercenaryRole r : roles) {
            MercenaryEntity m = spawnMercenary(sl, r, v.position());
            if (m == null) continue;
            m.setPatrol(c, ring);
            m.startRiding(v, true);
            garrison++;
        }
    }

    /** Middle of the base: the gate is in the middle of the south wall, 17 blocks out (template frame). */
    private int[] center() {
        return new int[]{gate[0], gate[1] - 17};
    }

    /** Radius of the ring the jeep patrol drives round the base: well clear of the wire at the corners. */
    public static final double PATROL_RING = 34;
    /** Radius of the ring the helicopter flies. */
    public static final double AIR_RING = 26;

    // ------------------------------------------------------------------ data

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putInt("Tier", tier);
        tag.putBoolean("Captured", captured);
        tag.putInt("Garrison", garrison);
        tag.putInt("Waves", waves);
        tag.putInt("Cooldown", cooldown);
        ListTag px = new ListTag(), pz = new ListTag(), pyaw = new ListTag();
        for (int[] s : park) {
            px.add(IntTag.valueOf(s[0]));
            pz.add(IntTag.valueOf(s[1]));
            pyaw.add(IntTag.valueOf(s.length > 2 ? s[2] : 0));
        }
        tag.put("ParkX", px);
        tag.put("ParkZ", pz);
        tag.put("ParkYaw", pyaw);
        tag.putInt("GateX", gate[0]);
        tag.putInt("GateZ", gate[1]);
        if (pad != null) tag.put("Pad", ints(pad));
        if (shed != null) tag.put("Shed", ints(shed));
    }

    private static ListTag ints(int[] a) {
        ListTag l = new ListTag();
        for (int v : a) l.add(IntTag.valueOf(v));
        return l;
    }

    @Nullable
    private static int[] slot(CompoundTag tag, String key) {
        ListTag l = tag.getList(key, Tag.TAG_INT);
        return l.size() < 2 ? null : new int[]{l.getInt(0), l.getInt(1), l.size() > 2 ? l.getInt(2) : 0};
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        tier = tag.getInt("Tier");
        captured = tag.getBoolean("Captured");
        garrison = tag.getInt("Garrison");
        waves = tag.getInt("Waves");
        cooldown = tag.getInt("Cooldown");
        park.clear();
        ListTag px = tag.getList("ParkX", Tag.TAG_INT), pz = tag.getList("ParkZ", Tag.TAG_INT), pyaw = tag.getList("ParkYaw", Tag.TAG_INT);
        for (int i = 0; i < Math.min(px.size(), pz.size()); i++)
            park.add(new int[]{px.getInt(i), pz.getInt(i), i < pyaw.size() ? pyaw.getInt(i) : 0});
        if (tag.contains("GateX")) gate = new int[]{tag.getInt("GateX"), tag.getInt("GateZ")};
        pad = slot(tag, "Pad");
        shed = slot(tag, "Shed");
        if (tier > 0 && !captured && bar == null)
            bar = new ServerBossEvent(Component.translatable("event.modernarms.base", garrison),
                    tier == 3 ? BossEvent.BossBarColor.RED : tier == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE,
                    BossEvent.BossBarOverlay.NOTCHED_10);
    }

    /** Status for a player at the radio. */
    public Component status(ServerLevel sl) {
        if (captured) return Component.translatable("message.modernarms.base.status_captured");
        if (tier == 0) return Component.translatable("message.modernarms.base.status_quiet");
        return Component.translatable("message.modernarms.base.status", defenders(sl).size(), tier);
    }
}
