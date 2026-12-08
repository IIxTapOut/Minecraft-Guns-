package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.entity.SoldierRole;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Missions from the situation table: three offers a day, somewhere 150 to 350 blocks out from the base. One can be
 * taken on at a time; the enemy is put there when someone comes near, and the reward goes to whoever took it on.
 * <ul>
 *     <li>CAMP: a mercenary squad camps out there - take it out.</li>
 *     <li>CRASH: a supply helicopter came down; mercenaries go through the wreck - drive them off and reach the crate.</li>
 *     <li>RESCUE: they hold a downed pilot - free them and bring them back into the base alive.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Missions {
    public static final String NAME = "modernarms_missions";
    public static final int OFFERS = 3, MIN_RANGE = 150, MAX_RANGE = 350;
    /** How near someone must come before the enemy is put there (the chunks are loaded by then). */
    public static final int SPAWN_RANGE = 96;
    /** Two in-game days to get it done. */
    public static final long TIME = 48000;
    /** New offers once a day (while none is taken on). */
    public static final long REFRESH = 24000;

    public enum Type {
        CAMP(5, 7, 12), CRASH(4, 5, 8), RESCUE(4, 5, 10);
        public final int minSquad, maxSquad, emeralds;

        Type(int minSquad, int maxSquad, int emeralds) {
            this.minSquad = minSquad;
            this.maxSquad = maxSquad;
            this.emeralds = emeralds;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Mission {
        public Type type;
        public BlockPos target;
        public int squad, emeralds;
        public boolean blueprint;
        // once taken on
        @Nullable public UUID player;
        public long deadline;
        public boolean spawned, freed;
        public final List<UUID> members = new ArrayList<>();
        @Nullable public UUID pilot;
        @Nullable public BlockPos crate;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("type", type.ordinal());
            t.putLong("target", target.asLong());
            t.putInt("squad", squad);
            t.putInt("emeralds", emeralds);
            t.putBoolean("blueprint", blueprint);
            if (player != null) t.putUUID("player", player);
            t.putLong("deadline", deadline);
            t.putBoolean("spawned", spawned);
            t.putBoolean("freed", freed);
            ListTag m = new ListTag();
            for (UUID u : members) {
                CompoundTag c = new CompoundTag();
                c.putUUID("id", u);
                m.add(c);
            }
            t.put("members", m);
            if (pilot != null) t.putUUID("pilot", pilot);
            if (crate != null) t.putLong("crate", crate.asLong());
            return t;
        }

        static Mission load(CompoundTag t) {
            Mission m = new Mission();
            m.type = Type.values()[Mth.clamp(t.getInt("type"), 0, Type.values().length - 1)];
            m.target = BlockPos.of(t.getLong("target"));
            m.squad = t.getInt("squad");
            m.emeralds = t.getInt("emeralds");
            m.blueprint = t.getBoolean("blueprint");
            if (t.hasUUID("player")) m.player = t.getUUID("player");
            m.deadline = t.getLong("deadline");
            m.spawned = t.getBoolean("spawned");
            m.freed = t.getBoolean("freed");
            t.getList("members", Tag.TAG_COMPOUND).forEach(x -> m.members.add(((CompoundTag) x).getUUID("id")));
            if (t.hasUUID("pilot")) m.pilot = t.getUUID("pilot");
            if (t.contains("crate")) m.crate = BlockPos.of(t.getLong("crate"));
            return m;
        }
    }

    public static final class Data extends SavedData {
        public final List<Mission> offers = new ArrayList<>();
        @Nullable public Mission active;
        long nextRefresh;
        int done;

        static Data load(CompoundTag t, HolderLookup.Provider reg) {
            Data d = new Data();
            t.getList("offers", Tag.TAG_COMPOUND).forEach(x -> d.offers.add(Mission.load((CompoundTag) x)));
            if (t.contains("active")) d.active = Mission.load(t.getCompound("active"));
            d.nextRefresh = t.getLong("nextRefresh");
            d.done = t.getInt("done");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
            ListTag l = new ListTag();
            offers.forEach(m -> l.add(m.save()));
            t.put("offers", l);
            if (active != null) t.put("active", active.save());
            t.putLong("nextRefresh", nextRefresh);
            t.putInt("done", done);
            return t;
        }
    }

    public static Data data(ServerLevel level) {
        ServerLevel ow = level.getServer().overworld();
        return ow.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), NAME);
    }

    // ------------------------------------------------------------------ offers

    /** Fresh offers if the day is over (or there are none) and nothing is under way. */
    public static void refresh(ServerLevel level, boolean force) {
        Data d = data(level);
        FobManager.Data base = FobManager.data(level);
        if (!base.founded || d.active != null) return;
        long now = level.getGameTime();
        if (!force && !d.offers.isEmpty() && now < d.nextRefresh) return;
        d.offers.clear();
        RandomSource rnd = level.random;
        List<Type> types = new ArrayList<>(List.of(Type.values()));
        for (int i = 0; i < OFFERS; i++) {
            Type type = types.remove(rnd.nextInt(types.size()));
            if (types.isEmpty()) types.addAll(List.of(Type.values()));
            Mission m = new Mission();
            m.type = type;
            m.target = site(level, base.origin, rnd);
            m.squad = type.minSquad + rnd.nextInt(type.maxSquad - type.minSquad + 1);
            double dist = Math.sqrt(m.target.distSqr(new BlockPos(base.origin.getX(), m.target.getY(), base.origin.getZ())));
            m.emeralds = type.emeralds + m.squad + (int) (dist / 60);
            m.blueprint = type == Type.CAMP || rnd.nextFloat() < 0.35f;
            d.offers.add(m);
        }
        d.nextRefresh = now + REFRESH;
        d.setDirty();
    }

    /** A spot out in the land (not on the sea or a river) in a random direction from the base. */
    static BlockPos site(ServerLevel level, BlockPos origin, RandomSource rnd) {
        BlockPos best = null;
        for (int tries = 0; tries < 24; tries++) {
            double a = rnd.nextDouble() * Math.PI * 2, r = MIN_RANGE + rnd.nextDouble() * (MAX_RANGE - MIN_RANGE);
            BlockPos p = new BlockPos(origin.getX() + (int) (Math.cos(a) * r), level.getSeaLevel(), origin.getZ() + (int) (Math.sin(a) * r));
            if (best == null) best = p;
            var biome = level.getChunkSource().getGenerator().getBiomeSource()
                    .getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2, level.getChunkSource().randomState().sampler());
            if (!biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_DEEP_OCEAN) && !biome.is(BiomeTags.IS_RIVER)) return p;
        }
        return best;
    }

    // ------------------------------------------------------------------ taking one on

    public static boolean accept(ServerPlayer p, int index) {
        ServerLevel level = p.serverLevel();
        Data d = data(level);
        if (d.active != null || index < 0 || index >= d.offers.size()) return false;
        Mission m = d.offers.remove(index);
        m.player = p.getUUID();
        m.deadline = level.getGameTime() + TIME;
        d.active = m;
        d.setDirty();
        p.displayClientMessage(Component.translatable("message.modernarms.mission.accepted",
                Component.translatable("mission.modernarms." + m.type.key()), m.target.getX(), m.target.getZ()).withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
        return true;
    }

    public static void abandon(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        Data d = data(level);
        if (d.active == null) return;
        end(level, d, false, Component.translatable("message.modernarms.mission.abandoned"));
    }

    // ------------------------------------------------------------------ under way

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) return;
        if (!FobManager.data(level).founded) return;
        refresh(level, false);
        update(level);
    }

    /** Moves the mission under way along: puts the enemy there, counts the fallen, frees the pilot, pays. */
    public static void update(ServerLevel level) {
        Data d = data(level);
        Mission m = d.active;
        if (m == null) return;
        if (level.getGameTime() > m.deadline) {
            end(level, d, false, Component.translatable("message.modernarms.mission.timeout"));
            return;
        }
        if (!m.spawned) {
            if (level.isLoaded(m.target) && nearest(level, Vec3.atCenterOf(m.target), SPAWN_RANGE, false) != null) spawn(level, d, m);
            return;
        }
        // fallen or gone (killed with a command, fell into the void)
        m.members.removeIf(id -> level.getEntity(id) instanceof Entity en && !en.isAlive());
        switch (m.type) {
            case CAMP -> {
                if (m.members.isEmpty()) end(level, d, true, null);
            }
            case CRASH -> {
                BlockPos c = m.crate != null ? m.crate : m.target;
                if (m.members.isEmpty() && nearest(level, Vec3.atCenterOf(c), 6, true) != null) end(level, d, true, null);
            }
            case RESCUE -> {
                if (!(m.pilot != null && level.getEntity(m.pilot) instanceof SoldierEntity pilot)) {
                    // the pilot is out of reach (unloaded chunk): wait; dead pilots end it in the death event
                    return;
                }
                if (!m.freed) {
                    if (!m.members.isEmpty()) return;
                    Player near = nearest(level, pilot.position(), 5, true);
                    if (near == null) return;
                    pilot.setInvulnerable(false);
                    pilot.setOwner(near);
                    pilot.orderFollow();
                    pilot.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ModItems.GUNS.get("glock_17").get().createFull());
                    m.freed = true;
                    d.setDirty();
                    near.displayClientMessage(Component.translatable("message.modernarms.mission.freed").withStyle(ChatFormatting.GREEN), false);
                } else if (FobPeace.inBase(level, pilot.blockPosition())) {
                    end(level, d, true, null);
                }
            }
        }
    }

    /** Puts the enemy (and the wreck, the pilot) at the site. */
    public static void spawn(ServerLevel level, Data d, Mission m) {
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.target);
        m.target = ground;
        List<MercenaryEntity> squad = MercenaryRaids.squad(level, ground, MercenaryRaids.roles(m.squad), ground);
        for (MercenaryEntity merc : squad) {
            merc.setRaidCenter(null);
            merc.setHome(ground);
            m.members.add(merc.getUUID());
        }
        if (m.type == Type.CRASH) {
            BlockPos at = BattleLoot.spot(level, ground.offset(2, 0, 2));
            if (at == null) at = ground;
            level.setBlockAndUpdate(at, ModBlocks.SUPPLY_CRATE.get().defaultBlockState());
            if (level.getBlockEntity(at) instanceof de.modernarms.supply.SupplyCrateBlockEntity be) {
                List<ItemStack> loot = crashLoot(level.random);
                for (int i = 0; i < loot.size() && i < be.getContainerSize(); i++) be.setItem(i, loot.get(i));
                be.startSmoke();
            }
            m.crate = at;
            // scattered wreckage and a small fire
            for (int i = 0; i < 5; i++) {
                BlockPos w = BattleLoot.spot(level, at.offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4));
                if (w == null) continue;
                level.setBlockAndUpdate(w, (i == 0 ? net.minecraft.world.level.block.Blocks.CAMPFIRE
                        : i % 2 == 0 ? net.minecraft.world.level.block.Blocks.IRON_BARS : net.minecraft.world.level.block.Blocks.IRON_TRAPDOOR).defaultBlockState());
            }
        }
        if (m.type == Type.RESCUE) {
            SoldierEntity pilot = ModEntities.SOLDIER.get().create(level);
            if (pilot != null) {
                BlockPos at = BattleLoot.spot(level, ground.offset(1, 0, -1));
                if (at == null) at = ground;
                pilot.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
                pilot.setRole(SoldierRole.RIFLEMAN);
                pilot.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
                pilot.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                pilot.setCustomName(Component.translatable("entity.modernarms.pilot"));
                pilot.setPersistenceRequired();
                // a captive: nobody shoots at them until they are freed
                pilot.setInvulnerable(true);
                level.addFreshEntity(pilot);
                pilot.orderHold(pilot.position());
                m.pilot = pilot.getUUID();
            }
        }
        m.spawned = true;
        d.setDirty();
    }

    static List<ItemStack> crashLoot(RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        BattleLoot.add(out, new ItemStack(ModItems.FRAG_GRENADE.get(), 2 + rnd.nextInt(2)));
        BattleLoot.add(out, new ItemStack(ModItems.SMOKE_GRENADE.get(), 2));
        BattleLoot.add(out, new ItemStack(ModItems.BANDAGE.get(), 4));
        for (int i = 0; i < 3; i++) BattleLoot.add(out, new ItemStack(ModItems.PARTS.get(rnd.nextInt(ModItems.PARTS.size())).get()));
        de.modernarms.gun.Caliber[] cals = {de.modernarms.gun.Caliber.C556, de.modernarms.gun.Caliber.C762X39,
                de.modernarms.gun.Caliber.C762X51, de.modernarms.gun.Caliber.C9X19, de.modernarms.gun.Caliber.G12};
        for (int i = 0; i < 3; i++) BattleLoot.add(out, new ItemStack(ModItems.AMMO.get(cals[rnd.nextInt(cals.length)]).get(), 20 + rnd.nextInt(20)));
        return out;
    }

    @SubscribeEvent
    public static void died(LivingDeathEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel level)) return;
        Data d = data(level);
        Mission m = d.active;
        if (m == null || !m.spawned) return;
        UUID id = e.getEntity().getUUID();
        if (m.members.remove(id)) d.setDirty();
        else if (id.equals(m.pilot)) end(level, d, false, Component.translatable("message.modernarms.mission.pilot_lost"));
    }

    /** Done or failed: the reward to whoever took it on (or whoever is nearest), and fresh offers. */
    static void end(ServerLevel level, Data d, boolean success, @Nullable Component why) {
        Mission m = d.active;
        d.active = null;
        d.nextRefresh = 0;
        if (m == null) return;
        ServerPlayer p = m.player != null && level.getServer().getPlayerList().getPlayer(m.player) instanceof ServerPlayer sp ? sp : null;
        if (!success && m.pilot != null && !m.freed && level.getEntity(m.pilot) instanceof SoldierEntity pilot) pilot.discard();
        if (success) {
            d.done++;
            if (p == null) p = (ServerPlayer) nearest(level, Vec3.atCenterOf(m.target), 256, true);
            if (p != null) {
                for (ItemStack st : reward(m, level.random))
                    if (!p.getInventory().add(st)) p.drop(st, false);
                p.displayClientMessage(Component.translatable("message.modernarms.mission.done",
                        Component.translatable("mission.modernarms." + m.type.key()), m.emeralds).withStyle(ChatFormatting.GREEN), false);
                level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
        } else if (p != null && why != null) {
            p.displayClientMessage(why.copy().withStyle(ChatFormatting.RED), false);
        }
        refresh(level, true);
        d.setDirty();
    }

    static List<ItemStack> reward(Mission m, RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        BattleLoot.add(out, new ItemStack(Items.EMERALD, m.emeralds));
        switch (m.type) {
            case CAMP -> BattleLoot.add(out, new ItemStack(ModItems.FRAG_GRENADE.get(), 3));
            case CRASH -> BattleLoot.add(out, new ItemStack(Items.IRON_INGOT, 6 + rnd.nextInt(5)));
            case RESCUE -> BattleLoot.add(out, new ItemStack(ModItems.BANDAGE.get(), 4));
        }
        if (m.blueprint) {
            var all = de.modernarms.gun.Blueprint.values();
            BattleLoot.add(out, new ItemStack(ModItems.BLUEPRINTS.get(all[rnd.nextInt(all.length)]).get()));
        }
        return out;
    }

    @Nullable
    static Player nearest(ServerLevel level, Vec3 at, double range, boolean full3d) {
        Player best = null;
        double bd = range * range;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double dx = p.getX() - at.x, dz = p.getZ() - at.z, dy = full3d ? p.getY() - at.y : 0;
            double dd = dx * dx + dy * dy + dz * dz;
            if (dd <= bd) {
                bd = dd;
                best = p;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ the table

    /** What the mission page shows: the offers and the mission under way. */
    public static CompoundTag menu(ServerLevel level) {
        refresh(level, false);
        Data d = data(level);
        BlockPos o = FobManager.data(level).origin;
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (Mission m : d.offers) l.add(row(m, o));
        t.put("offers", l);
        t.putInt("done", d.done);
        Mission m = d.active;
        if (m != null) {
            CompoundTag a = row(m, o);
            a.putFloat("days", Math.max(0, (m.deadline - level.getGameTime()) / 24000f));
            String phase = !m.spawned ? "approach"
                    : !m.members.isEmpty() ? "fight"
                    : m.type == Type.CRASH ? "crate"
                    : m.type == Type.RESCUE ? (m.freed ? "escort" : "free") : "fight";
            a.putString("phase", phase);
            a.putInt("left", m.members.size());
            t.put("active", a);
        }
        return t;
    }

    private static CompoundTag row(Mission m, BlockPos o) {
        CompoundTag c = new CompoundTag();
        c.putString("type", m.type.key());
        c.putInt("x", m.target.getX());
        c.putInt("z", m.target.getZ());
        int dx = m.target.getX() - o.getX(), dz = m.target.getZ() - o.getZ();
        c.putInt("dist", (int) Math.round(Math.hypot(dx, dz)));
        // compass direction from the base: 0 N, 1 NE ... 7 NW
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        c.putInt("dir", Math.floorMod((int) Math.round(deg / 45.0), 8));
        c.putInt("squad", m.squad);
        c.putInt("emeralds", m.emeralds);
        c.putBoolean("blueprint", m.blueprint);
        return c;
    }

    /** The mission under way, for the map (null: none, or not in this level). */
    @Nullable
    public static BlockPos activeTarget(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return null;
        Mission m = data(level).active;
        return m == null ? null : m.target;
    }

    private Missions() {}
}
