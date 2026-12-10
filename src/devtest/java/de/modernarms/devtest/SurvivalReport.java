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
        // the enemy's vehicles and posts fire at the mercenaries' damage factor; the RPG and the flak are only the player's
        float enemy = th.name.equals("rpg7") || th.name.equals("flak") ? 1f : de.modernarms.Config.MERCENARY_DAMAGE.get().floatValue();
        if (th.kind != null) {
            ShellEntity sh = new ShellEntity(l, null, th.kind, from, dir.scale(Math.max(0.6f, th.velocity)));
            sh.setDamageScale(enemy);
            round = sh;
        } else if (th.weapon != null) {
            BulletEntity b = new BulletEntity(l, null, th.weapon.damage * enemy, th.weapon.armorPen, 1.5f, th.weapon.range, 0.25f);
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

    // ------------------------------------------------------------------ infantry: shots to bring a man down

    /** A gun and who fires it: the player (full damage), the mercenaries and the powers' men (their factor). */
    record Gun(String id, boolean enemy) {}

    /** Who is shot: a mercenary of a role (with or without a plate carrier), a power's soldier, or the player in his gear. */
    record Mark(String name, int kind, boolean carrier, boolean helmet) {}

    static final class Duel {
        Gun gun;
        Mark mark;
        net.minecraft.world.entity.LivingEntity target;
        BulletEntity round;
        BlockPos at;
        int shots, wait;
        long firedAt;
    }

    @GameTest(template = "range", timeoutTicks = 60000, required = false, batch = "infantry_report")
    public static void infantryDuels(GameTestHelper h) {
        if (!ON) {
            h.succeed();
            return;
        }
        ServerLevel l = h.getLevel();
        List<Gun> playerGuns = List.of(new Gun("glock_17", false), new Gun("mp7", false), new Gun("p90", false), new Gun("m4a1", false),
                new Gun("ak74", false), new Gun("g36", false), new Gun("scar_h", false), new Gun("m249", false), new Gun("remington_870", false),
                new Gun("m110", false), new Gun("svd", false), new Gun("awm", false), new Gun("barrett_m82", false));
        List<Gun> enemyGuns = List.of(new Gun("glock_17", true), new Gun("mp5", true), new Gun("ak74", true), new Gun("m4a1", true),
                new Gun("pkm", true), new Gun("svd", true));
        List<Mark> foes = List.of(new Mark("merc_rifleman", 0, false, false), new Mark("merc_mg_plates", 1, true, true),
                new Mark("nation_soldier", 2, true, true));
        List<Mark> me = List.of(new Mark("player_bare", 3, false, false), new Mark("player_helmet_plates", 3, true, true));
        Deque<Object[]> jobs = new ArrayDeque<>();
        for (Gun g : playerGuns) for (Mark m : foes) jobs.add(new Object[]{g, m});
        for (Gun g : enemyGuns) for (Mark m : me) jobs.add(new Object[]{g, m});
        List<String> out = new ArrayList<>();
        out.add("gun;shooter;target;target_health;shots;damage_per_shot");
        // the player's marks one after the other (one mock player at a time), the mobs side by side
        List<Duel> lanes = new ArrayList<>();
        BlockPos base = h.absolutePos(new BlockPos(0, 1, 0)).offset(0, 0, 4400);
        for (int i = 0; i < 6; i++) {
            Duel d = new Duel();
            d.at = base.offset(i * SPACING, 0, 0);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                l.setChunkForced((d.at.getX() >> 4) + dx, (d.at.getZ() >> 4) + dz, true);
            for (int x = -6; x <= 6; x++)
                for (int z = -26; z <= 6; z++) {
                    l.setBlock(d.at.offset(x, -1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                    for (int y = 0; y < 6; y++) l.setBlock(d.at.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
            lanes.add(d);
        }
        final boolean[] playerBusy = {false};
        h.onEachTick(() -> {
            boolean busy = false;
            for (Duel d : lanes) {
                if (d.gun == null) {
                    Object[] j = null;
                    for (Object[] c : jobs) {
                        if (((Mark) c[1]).kind == 3 && playerBusy[0]) continue;
                        j = c;
                        break;
                    }
                    if (j == null) continue;
                    jobs.remove(j);
                    d.gun = (Gun) j[0];
                    d.mark = (Mark) j[1];
                    if (d.mark.kind == 3) playerBusy[0] = true;
                    d.target = spawnMark(h, l, d.mark, d.at);
                    d.shots = 0;
                    d.wait = 5;
                    d.round = null;
                }
                busy = true;
                if (d.round != null && !d.round.isRemoved() && l.getGameTime() - d.firedAt < 60) continue;
                if (d.round != null) {
                    d.round = null;
                    d.wait = 12; // past the target's moment of invulnerability after a hit
                }
                if (d.wait-- > 0) continue;
                boolean down = !d.target.isAlive() || d.target.isRemoved();
                if (down || d.shots >= 200) {
                    out.add(String.join(";", d.gun.id, d.gun.enemy ? "enemy" : "player", d.mark.name, fmt(d.target.getMaxHealth()),
                            down ? String.valueOf(d.shots) : ">200", fmt(d.target.getMaxHealth() / Math.max(1, d.shots))));
                    if (d.mark.kind == 3) playerBusy[0] = false;
                    if (!(d.target instanceof net.minecraft.world.entity.player.Player)) d.target.discard();
                    else d.target.discard();
                    for (Entity e : l.getEntities((Entity) null, new net.minecraft.world.phys.AABB(d.at).inflate(30),
                            e -> e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof BulletEntity)) e.discard();
                    d.gun = null;
                    continue;
                }
                d.round = shoot(l, d);
                d.firedAt = l.getGameTime();
                d.shots++;
            }
            if (!busy && jobs.isEmpty()) {
                try {
                    Path p = Path.of("infantry_report.csv");
                    Files.write(p, out);
                    ModernArms.LOGGER.info("infantry report written: {} ({} rows)", p.toAbsolutePath(), out.size() - 1);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                h.succeed();
            }
        });
    }

    static net.minecraft.world.entity.LivingEntity spawnMark(GameTestHelper h, ServerLevel l, Mark m, BlockPos at) {
        net.minecraft.world.entity.LivingEntity t;
        switch (m.kind) {
            case 0, 1 -> {
                var merc = ModEntities.MERCENARY.get().create(l);
                merc.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
                merc.setRole(m.kind == 0 ? de.modernarms.entity.MercenaryRole.RIFLEMAN : de.modernarms.entity.MercenaryRole.HEAVY);
                merc.finalizeSpawn(l, l.getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.EVENT, null);
                t = merc;
            }
            case 2 -> {
                var s = ModEntities.NATION_SOLDIER.get().create(l);
                s.setNation(de.modernarms.nation.Nation.EAST);
                s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
                s.finalizeSpawn(l, l.getCurrentDifficultyAt(at), net.minecraft.world.entity.MobSpawnType.EVENT, null);
                s.setRole(de.modernarms.entity.MercenaryRole.RIFLEMAN);
                t = s;
            }
            default -> {
                var p = h.makeMockServerPlayerInLevel();
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
                t = p;
            }
        }
        if (t instanceof net.minecraft.world.entity.Mob mob) {
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.setHealth(mob.getMaxHealth());
        }
        t.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, m.helmet ? new ItemStack(ModItems.BALLISTIC_HELMET.get()) : ItemStack.EMPTY);
        t.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, m.carrier ? new ItemStack(ModItems.PLATE_CARRIER.get()) : ItemStack.EMPTY);
        if (t.level() != l || !t.isAddedToLevel()) l.addFreshEntity(t);
        return t;
    }

    /** One round at the target's chest from 20 blocks. */
    static BulletEntity shoot(ServerLevel l, Duel d) {
        var t = d.target;
        Vec3 aim = t.position().add(0, t.getBbHeight() * 0.55, 0);
        Vec3 from = aim.add(0, 0, -20);
        ItemStack gun = ModItems.GUNS.get(d.gun.id).get().createFull();
        GunStats st = GunHelper.stats(gun);
        float dmg = GunHelper.damage(st, GunHelper.data(gun)) * (d.gun.enemy ? de.modernarms.Config.MERCENARY_DAMAGE.get().floatValue() : 1f);
        // a shotgun's pellets all together (at 20 blocks most of them reach)
        int pellets = Math.max(1, st.pellets());
        BulletEntity last = null;
        for (int i = 0; i < pellets; i++) {
            BulletEntity b = new BulletEntity(l, null, dmg, st.armorPenetration(), st.headshotMultiplier(), st.effectiveRange(), st.knockback());
            b.setDiameter(st.caliber().diameterMm());
            Vec3 dir = aim.subtract(from).normalize();
            if (i > 0) dir = dir.add((l.random.nextDouble() - 0.5) * 0.03, (l.random.nextDouble() - 0.5) * 0.03, 0).normalize();
            b.launch(from, dir, st.muzzleVelocity());
            l.addFreshEntity(b);
            last = b;
        }
        return last;
    }
}
