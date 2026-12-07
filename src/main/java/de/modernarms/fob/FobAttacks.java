package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.entity.MercenaryRole;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Attacks on the base: every few days, while a player is at the base, mercenaries come at it from the front - a squad
 * on foot that makes for the main gate and, the bigger the base has grown, vehicles that drive up in front of the gate
 * and fight there (a jeep, then an armoured car, then a tank). A boss bar counts them; the guards on the towers and in
 * the booth fight from their posts, and the gate guard shuts the gate.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobAttacks {
    /** Ticks between two looks; how far from the middle of the camp a player counts as at the base. */
    public static final int CHECK = 600;
    public static final double AT_BASE = 160;
    /**
     * Where they come from: this far from the middle of the camp, within this angle either side of the front - well
     * outside the wire, yet close enough that they move (entities far from every player are not ticked).
     */
    public static final int FROM_MIN = 78, FROM_MAX = 90;
    public static final double SPREAD = Math.toRadians(40);
    /**
     * The camp in plan coordinates: its middle, the assault position in the open before the gate the squad makes for
     * (from there it fights what it sees: the guards, the gate, whoever comes out), where the vehicles circle.
     */
    static final int[] MIDDLE = {95, 42}, OBJECTIVE = {95, -14}, FRONT = {95, -26};
    public static final double FRONT_RING = 22;

    private FobAttacks() {}

    /** What an attack brings: men on foot, and the vehicles (each with its crew). */
    public record Strength(int infantry, List<VehicleType> vehicles) {}

    /**
     * How strong attacks are, set in the settings or at the situation table: a factor on the men, how much sooner
     * (or later) the vehicles come as the base grows, and the most men on foot.
     */
    public enum Intensity {
        LIGHT(0.6, -3, 8), NORMAL(1.0, 0, 12), HEAVY(1.5, 2, 18), EXTREME(2.0, 4, 24);

        public final double men;
        public final int sooner, most;

        Intensity(double men, int sooner, int most) {
            this.men = men;
            this.sooner = sooner;
            this.most = most;
        }

        public Intensity next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** Bigger with every building of the base and with the difficulty, at the strength set in the settings. */
    public static Strength strength(int stages, Difficulty difficulty) {
        return strength(stages, difficulty, Config.BASE_ATTACK_STRENGTH.get());
    }

    public static Strength strength(int stages, Difficulty difficulty, Intensity in) {
        int d = difficulty.getId();   // 1 easy .. 3 hard
        int inf = Math.max(2, Math.min(in.most, (int) Math.round((2 + d + stages / 2) * in.men)));
        int s = stages + in.sooner;
        boolean hard = in.ordinal() >= Intensity.HEAVY.ordinal();
        List<VehicleType> v = new ArrayList<>();
        if (s >= 4) v.add(VehicleType.JEEP);
        if (s >= 8 && (d >= 2 || hard)) v.add(VehicleType.MRAP);
        if (s >= 11) v.add(d >= 3 || in == Intensity.EXTREME ? VehicleType.TANK : VehicleType.IFV);
        if (hard && s >= 14) v.add(VehicleType.JEEP);
        if (in == Intensity.EXTREME && s >= 15) v.add(VehicleType.MRAP);
        return new Strength(inf, v);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % CHECK != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded || d.job != null || !Config.BASE_ATTACKS.get() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        long now = level.getGameTime();
        if (d.nextAttack == 0) {
            // a new base (or one from before attacks existed) gets a day's grace
            d.nextAttack = now + 24000;
            d.setDirty();
            return;
        }
        if (now < d.nextAttack) return;
        Vec3 mid = Vec3.atBottomCenterOf(FobManager.world(level, MIDDLE[0], 0, MIDDLE[1]));
        boolean someone = false;
        for (ServerPlayer p : level.players())
            if (!p.isCreative() && !p.isSpectator() && p.position().distanceTo(mid) < AT_BASE) someone = true;
        if (!someone) return;
        if (MercenaryRaids.active().stream().anyMatch(r -> r.onBase && !r.finished)) return;
        attack(level);
        double days = Config.BASE_ATTACK_DAYS.get() * (0.6 + level.random.nextDouble() * 0.8);
        d.nextAttack = now + (long) (days * 24000);
        d.setDirty();
    }

    /** An attack now, sized to the base. Public for the tests and the scenes. */
    public static MercenaryRaids.Raid attack(ServerLevel level) {
        Strength s = strength(FobManager.stages(level).size(), level.getDifficulty());
        BlockPos from = null;
        for (int i = 0; i < 12 && from == null; i++) {
            double a = (level.random.nextDouble() * 2 - 1) * SPREAD;
            double dist = FROM_MIN + level.random.nextInt(FROM_MAX - FROM_MIN + 1);
            int px = MIDDLE[0] + (int) Math.round(Math.sin(a) * dist), pz = MIDDLE[1] - (int) Math.round(Math.cos(a) * dist);
            BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FobManager.world(level, px, 0, pz));
            if (level.getFluidState(p).isEmpty() && level.getFluidState(p.below()).isEmpty()) from = p;
        }
        if (from == null) from = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                FobManager.world(level, MIDDLE[0], 0, MIDDLE[1] - FROM_MIN));
        BlockPos objective = FobManager.world(level, OBJECTIVE[0], 0, OBJECTIVE[1]);
        Vec3 front = Vec3.atBottomCenterOf(FobManager.world(level, FRONT[0], 0, FRONT[1]));
        MercenaryRaids.Raid r = launch(level, from, objective, front, s);
        Vec3 mid = Vec3.atBottomCenterOf(FobManager.world(level, MIDDLE[0], 0, MIDDLE[1]));
        Component dir = Component.translatable("fob.modernarms.dir." + compass(Vec3.atCenterOf(from).subtract(mid)));
        for (ServerPlayer p : level.players()) {
            if (p.position().distanceTo(mid) > r.reach()) continue;
            r.bar.addPlayer(p);
            p.displayClientMessage(Component.translatable("event.modernarms.base_attack.start", dir, s.infantry(), s.vehicles().size())
                    .withStyle(ChatFormatting.RED), false);
            Vec3 toward = Vec3.atCenterOf(from).subtract(p.position()).normalize().scale(16);
            level.playSound(null, p.getX() + toward.x, p.getY(), p.getZ() + toward.z, ModSounds.DISTANT_RIFLE.get(), SoundSource.HOSTILE, 3f, 1f);
        }
        return r;
    }

    /**
     * Spawns the attack at {@code from}: the squad makes for {@code objective}, the vehicles (crewed) circle
     * {@code front} and fight what they see. Tracked as a raid with a boss bar.
     */
    public static MercenaryRaids.Raid launch(ServerLevel level, BlockPos from, BlockPos objective, Vec3 front, Strength s) {
        List<MercenaryEntity> all = new ArrayList<>(MercenaryRaids.squad(level, from, MercenaryRaids.roles(s.infantry()), objective));
        Vec3 f = Vec3.atBottomCenterOf(from);
        Vec3 ahead = front.subtract(f).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        float yaw = (float) Math.toDegrees(Math.atan2(-ahead.x, ahead.z));
        int k = 0;
        for (VehicleType t : s.vehicles()) {
            Vec3 at = f.add(side.scale((k % 2 == 0 ? 1 : -1) * (8 + 6 * (k / 2)))).add(ahead.scale(-4));
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
            VehicleEntity v = ModEntities.VEHICLES.get(t).get().create(level);
            if (v == null) continue;
            v.moveTo(at.x, y, at.z, yaw, 0f);
            v.turretYaw = v.prevTurretYaw = yaw;
            v.initNew();
            v.setFuel(t.fuelCapacity * 0.5f);
            for (VehicleWeapon w : v.weapons()) v.setAmmo(w, w.mainGun() ? Math.min(w.capacity, 12) : w.capacity);
            v.setFaction(VehicleEntity.MERCENARY);
            level.addFreshEntity(v);
            List<MercenaryRole> crew = t == VehicleType.JEEP ? List.of(MercenaryRole.RIFLEMAN, MercenaryRole.HEAVY)
                    : List.of(MercenaryRole.RIFLEMAN, MercenaryRole.HEAVY, MercenaryRole.RIFLEMAN);
            for (MercenaryEntity m : MercenaryRaids.squad(level, BlockPos.containing(v.position()), crew, objective)) {
                m.setRaidCenter(null);
                m.setPatrol(front, FRONT_RING);
                m.moveTo(v.getX(), v.getY(), v.getZ());
                m.startRiding(v, true);
                all.add(m);
            }
            k++;
        }
        MercenaryRaids.Raid r = new MercenaryRaids.Raid(level, objective, all, true);
        MercenaryRaids.track(r);
        return r;
    }

    /** N, E, S or W for a direction in the world. */
    static String compass(Vec3 d) {
        if (Math.abs(d.x) > Math.abs(d.z)) return d.x > 0 ? "east" : "west";
        return d.z > 0 ? "south" : "north";
    }
}
