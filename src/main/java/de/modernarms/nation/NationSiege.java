package de.modernarms.nation;

import de.modernarms.Config;
import de.modernarms.entity.NationSoldierEntity;
import de.modernarms.fob.RadioCalls;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A great power's base as the end boss: in a war, whoever goes in sees its bar - the hold of its headquarters. Stand at
 * the command post in the headquarters with none of its soldiers near and the bar runs down (half a minute); with
 * defenders about it stops, left alone it fills again. When it is empty the base falls:
 * <ul>
 * <li>its men lay down their arms, its vehicles are left standing (booty, nobody's now);</li>
 * <li>a chest by the command post holds the tribute - emeralds, its guns and gear;</li>
 * <li>the nation asks for peace (relation back to neutral) and sends nobody for a while;</li>
 * <li>the base stays empty for {@link Config#NATION_RECOVERY_DAYS} days, then the nation moves back in and builds up
 * its garrison and vehicles again.</li>
 * </ul>
 */
public final class NationSiege {
    /** The command post (the base's own command block, in the headquarters), in plan coordinates. */
    public static final int POST_X = 113, POST_Y = 0, POST_Z = 49;
    /** How near to the post a player has to stand, and how near a defender stops the taking of it. */
    public static final double HOLD = 6, CONTEST = 14;
    /** Ticks a post takes to be taken with nobody in the way (it falls back at half the speed when left). */
    public static final int CAPTURE_TICKS = 600;

    private static final Map<Nation, ServerBossEvent> BARS = new EnumMap<>(Nation.class);

    private NationSiege() {}

    public static BlockPos post(NationBases.Base b) {
        return b.world(POST_X, POST_Y, POST_Z);
    }

    public static boolean defeated(NationBases.Base b, long now) {
        return b.defeatedUntil > now;
    }

    /** Once a second for every base. */
    public static void tick(ServerLevel level, NationBases.Base b, long now) {
        Nations d = Nations.get(level);
        ServerBossEvent bar = BARS.computeIfAbsent(b.nation, n -> new ServerBossEvent(Component.empty(), color(n), BossEvent.BossBarOverlay.NOTCHED_10));
        if (b.defeatedUntil > 0) {
            bar.removeAllPlayers();
            if (now >= b.defeatedUntil) recover(level, b, now);
            return;
        }
        if (b.laid < 1 || !d.atWarWithPlayers(b.nation)) {
            bar.removeAllPlayers();
            if (b.capture > 0) b.capture = 0;
            return;
        }
        // who sees the bar: those inside the base
        AABB inside = b.box().inflate(12, 16, 12);
        List<ServerPlayer> in = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && inside.contains(p.position())) in.add(p);
        for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) if (!in.contains(p)) bar.removePlayer(p);
        for (ServerPlayer p : in) bar.addPlayer(p);
        // the taking of the post
        Vec3 post = Vec3.atCenterOf(post(b));
        ServerPlayer holder = null;
        for (ServerPlayer p : in) if (fair(p) && p.position().distanceTo(post) < HOLD) holder = p;
        boolean contested = !level.getEntitiesOfClass(NationSoldierEntity.class, new AABB(post, post).inflate(CONTEST),
                s -> s.isAlive() && s.nation() == b.nation).isEmpty();
        float was = b.capture;
        if (holder != null && !contested) b.capture = Math.min(1f, b.capture + 20f / CAPTURE_TICKS);
        else if (holder == null) b.capture = Math.max(0f, b.capture - 10f / CAPTURE_TICKS);
        if (was == 0 && b.capture > 0 && holder != null)
            RadioCalls.say(holder, Component.translatable("message.modernarms.nation.taking", b.nation.title()), RadioCalls.Kind.INFO);
        bar.setProgress(1f - b.capture);
        String state = holder == null ? "" : contested ? ".contested" : ".taking";
        bar.setName(Component.translatable("bossbar.modernarms.nation" + state, b.nation.title()));
        if (b.capture >= 1f) defeat(level, b, now, holder);
    }

    private static boolean fair(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.getAbilities().instabuild;
    }

    private static BossEvent.BossBarColor color(Nation n) {
        return switch (n) {
            case WEST -> BossEvent.BossBarColor.BLUE;
            case EAST -> BossEvent.BossBarColor.RED;
            case PEOPLES -> BossEvent.BossBarColor.YELLOW;
        };
    }

    /** The base falls: its men surrender, its vehicles are left, the tribute is paid and the nation asks for peace. */
    public static void defeat(ServerLevel level, NationBases.Base b, long now, @Nullable ServerPlayer by) {
        Nations d = Nations.get(level);
        b.capture = 0;
        b.defeatedUntil = now + Config.NATION_RECOVERY_DAYS.get() * Nations.DAY;
        ServerBossEvent bar = BARS.get(b.nation);
        if (bar != null) bar.removeAllPlayers();
        AABB area = b.box().inflate(64, 32, 64);
        // the men lay down their arms (crews included); the vehicles stay, nobody's now
        for (NationSoldierEntity s : level.getEntitiesOfClass(NationSoldierEntity.class, area, s -> s.nation() == b.nation && !s.raiding())) {
            level.sendParticles(ParticleTypes.POOF, s.getX(), s.getY() + 1, s.getZ(), 6, 0.3, 0.5, 0.3, 0.02);
            s.discard();
        }
        for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, area, v -> v.nation() == b.nation)) v.setFaction("");
        b.fielded.clear();
        tribute(level, b);
        d.set(level, b.nation, Math.max(0, d.relation(b.nation)));
        d.nextAttack.remove(b.nation);
        d.setDirty();
        RadioCalls.all(level, Component.translatable("message.modernarms.nation.defeated", b.nation.title()), RadioCalls.Kind.GOOD);
        if (by != null) de.modernarms.record.Achievements.award(by, "nation_defeated");
        for (ServerPlayer p : level.players())
            if (p.position().distanceTo(Vec3.atCenterOf(post(b))) < 200) de.modernarms.record.Achievements.award(p, "nation_defeated");
    }

    /** The nation moves back in: its garrison and vehicles come back as it builds up again. */
    static void recover(ServerLevel level, NationBases.Base b, long now) {
        b.defeatedUntil = 0;
        b.fielded.clear();
        b.nextStage = Math.max(b.nextStage, now + Nations.DAY);
        Nations.get(level).setDirty();
        RadioCalls.all(level, Component.translatable("message.modernarms.nation.reoccupied", b.nation.title()), RadioCalls.Kind.INFO);
    }

    /** A chest by the command post: emeralds, the nation's guns and gear. */
    static BlockPos tribute(ServerLevel level, NationBases.Base b) {
        BlockPos post = post(b), at = null;
        for (int r = 1; r <= 4 && at == null; r++)
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos q = post.relative(dir, r);
                if (level.getBlockState(q).isAir() && !level.getBlockState(q.below()).isAir()) {
                    at = q;
                    break;
                }
            }
        if (at == null) at = post.above();
        level.setBlock(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), 3);
        if (level.getBlockEntity(at) instanceof ChestBlockEntity chest) {
            List<ItemStack> loot = new ArrayList<>();
            loot.add(new ItemStack(Items.EMERALD_BLOCK, 4));
            loot.add(new ItemStack(Items.EMERALD, 24));
            for (String id : List.of(b.nation.rifles.get(0), b.nation.mgs.get(0), b.nation.snipers.get(0))) {
                var gun = ModItems.GUNS.get(id);
                if (gun != null) loot.add(gun.get().createFull());
            }
            loot.add(new ItemStack(ModItems.AMMO_CRATE.get(), 4));
            loot.add(new ItemStack(ModItems.PLATE_CARRIER.get()));
            loot.add(new ItemStack(ModItems.BALLISTIC_HELMET.get()));
            for (int i = 0; i < loot.size() && i < chest.getContainerSize(); i++) chest.setItem(i * 2, loot.get(i));
        }
        return at;
    }
}
