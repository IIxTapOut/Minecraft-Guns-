package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunStats;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Not a test but a measurement, run only with -Preport=true: how many hits of each thing the enemy fires it takes to
 * destroy each of the player's vehicles. Every vehicle stands on open ground; a round of the threat is fired at the
 * middle of its body from a few blocks off, the next one once the last has landed (and its fragments with it), until
 * the vehicle is gone, nothing has done any harm for a while (immune) or the count runs out. Real rounds through the
 * real damage model: penetration, armour class, blast and fragments. Written to run-gametest/survival_report.csv.
 */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class SurvivalReport {
    static final boolean ON = Boolean.getBoolean("modernarms.report");
    static final boolean DEBUG = false;
    /** Lanes measured side by side, blocks apart; most rounds per pair; rounds without effect that count as immune. */
    static final int LANES = 12, SPACING = 64, CAP = 400, IMMUNE = 40;

    /** A threat: a vehicle weapon, or an infantry gun (with the mercenaries' damage factor). */
    record Threat(String name, VehicleWeapon weapon, String gun, ShellEntity.Kind kind, float velocity) {}

    static List<Threat> threats() {
        List<Threat> t = new ArrayList<>();
        t.add(new Threat("rifle_ak74", null, "ak74", null, 0));
        t.add(new Threat("mg_pkm", null, "pkm", null, 0));
        t.add(new Threat("sniper_svd", null, "svd", null, 0));
        for (VehicleWeapon w : new VehicleWeapon[]{VehicleWeapon.HMG, VehicleWeapon.COAX, VehicleWeapon.AUTOCANNON, VehicleWeapon.CHAIN_GUN,
                VehicleWeapon.GL40, VehicleWeapon.HYDRA, VehicleWeapon.CANNON_HE, VehicleWeapon.CANNON_AP, VehicleWeapon.ATGM,
                VehicleWeapon.MORTAR, VehicleWeapon.SAM, VehicleWeapon.FLAK})
            t.add(new Threat(w.name().toLowerCase(Locale.ROOT), w, null, w.shell, w.velocity));
        t.add(new Threat("rpg7", null, null, ShellEntity.Kind.RPG, 1.6f));
        return t;
    }

    /** The player's vehicles: not the powers' own, no posts, drones, hand weapons or emplacements. */
    static List<VehicleType> targets() {
        List<VehicleType> out = new ArrayList<>();
        for (VehicleType t : VehicleType.values())
            if (t.nation == null && !t.defense && !t.remote && !t.handheld && !t.emplacement) out.add(t);
        return out;
    }

    static final class Lane {
        final int index;
        BlockPos at;
        VehicleType target;
        Threat threat;
        VehicleEntity v;
        Entity round;
        int shots, idle, wait;
        long firedAt;
        float start, last;
        long startTick;

        Lane(int index) {
            this.index = index;
        }
    }

    @GameTest(template = "range", timeoutTicks = 60000, required = false, batch = "survival_report")
    public static void vehicleSurvival(GameTestHelper h) {
        if (!ON) {
            h.succeed();
            return;
        }
        ServerLevel l = h.getLevel();
        Deque<Object[]> jobs = new ArrayDeque<>();
        for (VehicleType t : targets()) for (Threat th : threats()) jobs.add(new Object[]{t, th});
        int total = jobs.size();
        List<String> out = new ArrayList<>();
        out.add("vehicle;health;armor_class;blast_factor;aircraft;threat;shots;result;damage_per_shot");
        List<Lane> lanes = new ArrayList<>();
        // well away from the other tests' structures: each lane a cleared range with a flat stone floor
        BlockPos base = h.absolutePos(new BlockPos(0, 1, 0)).offset(0, 0, 4000);
        for (int i = 0; i < LANES; i++) {
            Lane ln = new Lane(i);
            ln.at = base.offset(i * SPACING, 0, 0);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                l.setChunkForced((ln.at.getX() >> 4) + dx, (ln.at.getZ() >> 4) + dz, true);
            for (int x = -24; x <= 24; x++)
                for (int z = -30; z <= 24; z++) {
                    l.setBlock(ln.at.offset(x, -1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                    for (int y = 0; y < 30; y++) l.setBlock(ln.at.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
            lanes.add(ln);
        }
        ModernArms.LOGGER.info("survival report: {} pairs on {} lanes", total, LANES);
        h.onEachTick(() -> {
            boolean busy = false;
            for (Lane ln : lanes) {
                if (ln.target == null) {
                    Object[] j = jobs.poll();
                    if (j == null) continue;
                    start(l, ln, (VehicleType) j[0], (Threat) j[1]);
                }
                busy = true;
                step(l, ln, out);
            }
            if (!busy && jobs.isEmpty()) {
                try {
                    Path p = Path.of("survival_report.csv");
                    Files.write(p, out);
                    ModernArms.LOGGER.info("survival report written: {} ({} rows)", p.toAbsolutePath(), out.size() - 1);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                for (Lane ln : lanes)
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                        l.setChunkForced((ln.at.getX() >> 4) + dx, (ln.at.getZ() >> 4) + dz, false);
                h.succeed();
            }
        });
    }

    static void start(ServerLevel l, Lane ln, VehicleType t, Threat th) {
        ln.target = t;
        ln.threat = th;
        ln.shots = ln.idle = 0;
        ln.wait = 10;
        ln.round = null;
        int y = ln.at.getY();
        VehicleEntity v = ModEntities.VEHICLES.get(t).get().create(l);
        v.moveTo(ln.at.getX() + 0.5, y, ln.at.getZ() + 0.5, 0f, 0f);
        v.initNew();
        l.addFreshEntity(v);
        ln.v = v;
        ln.start = ln.last = v.getHealth();
        ln.startTick = l.getGameTime();
    }

    static void step(ServerLevel l, Lane ln, List<String> out) {
        VehicleEntity v = ln.v;
        boolean gone = v.isRemoved() || !v.isAlive();
        if (!gone) {
            float hp = v.getHealth();
            if (hp < ln.last - 1e-3f) {
                ln.idle = 0;
                ln.last = hp;
            }
        }
        if (ln.round != null && !ln.round.isRemoved() && l.getGameTime() - ln.firedAt < 120) return;
        if (ln.round != null && !ln.round.isRemoved()) ln.round.discard();
        if (ln.round != null) {
            if (DEBUG && ln.shots <= 3)
                ModernArms.LOGGER.info("survival debug {} vs {} shot {}: round ended at {} vehicle box {} hp {}", ln.target.id, ln.threat.name,
                        ln.shots, ln.round.position(), ln.v.getBoundingBox(), ln.v.getHealth());
            ln.round = null;
            ln.wait = 3;
        }
        if (ln.wait-- > 0 && !gone) return;
        String result = gone ? "destroyed" : ln.idle >= IMMUNE ? "immune" : ln.shots >= CAP ? "cap" : null;
        if (result != null) {
            float per = ln.shots == 0 ? 0 : (ln.start - (gone ? 0 : ln.last)) / ln.shots;
            out.add(String.join(";", ln.target.id, fmt(ln.start), fmt(ln.target.armorClass), fmt(ln.target.explosionFactor),
                    ln.target.fixedWing ? "jet" : ln.target.aircraft ? "heli" : "ground", ln.threat.name, String.valueOf(ln.shots), result, fmt(per)));
            if (!gone) v.discard();
            // clear what is left lying about (salvage, fragments)
            for (Entity e : l.getEntities((Entity) null, new net.minecraft.world.phys.AABB(ln.at).inflate(30),
                    e -> e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof BulletEntity || e instanceof ShellEntity)) e.discard();
            ln.target = null;
            return;
        }
        fire(l, ln);
    }

    static void fire(ServerLevel l, Lane ln) {
        VehicleEntity v = ln.v;
        var box = v.getBoundingBox();
        Vec3 c = box.getCenter();
        double off = Math.max(10, box.getZsize() / 2 + 8);
        Threat th = ln.threat;
        // a mortar bomb comes down from above; everything else straight at the side
        boolean falls = th.kind != null && th.kind.gravity > 0.02f;
        Vec3 from = falls ? new Vec3(c.x, box.maxY + 6, c.z) : new Vec3(c.x, c.y, c.z - off);
        Vec3 dir = c.subtract(from).normalize();
        Entity round;
        if (th.kind != null) {
            round = new ShellEntity(l, null, th.kind, from, dir.scale(Math.max(0.6f, th.velocity)));
        } else if (th.weapon != null) {
            BulletEntity b = new BulletEntity(l, null, th.weapon.damage, th.weapon.armorPen, 1.5f, th.weapon.range, 0.25f);
            b.setDiameter(th.weapon == VehicleWeapon.COAX ? 7.62f : 12.7f);
            b.launch(from, dir, th.weapon.velocity);
            round = b;
        } else {
            ItemStack gun = ModItems.GUNS.get(th.gun).get().createFull();
            GunStats st = GunHelper.stats(gun);
            float dmg = GunHelper.damage(st, GunHelper.data(gun)) * de.modernarms.Config.MERCENARY_DAMAGE.get().floatValue();
            BulletEntity b = new BulletEntity(l, null, dmg, st.armorPenetration(), st.headshotMultiplier(), st.effectiveRange(), st.knockback());
            b.setDiameter(st.caliber().diameterMm());
            b.launch(from, dir, st.muzzleVelocity());
            round = b;
        }
        l.addFreshEntity(round);
        ln.round = round;
        ln.firedAt = l.getGameTime();
        ln.shots++;
        ln.idle++;
    }

    static String fmt(float f) {
        return String.format(Locale.ROOT, "%.2f", f);
    }
}
