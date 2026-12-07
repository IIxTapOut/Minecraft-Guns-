package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.infantry.Infantry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Infantry stances: lying prone, leaning round a corner, being pinned down by close fire. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class InfantryGameTests {
    private static final String RANGE = "range";

    private static ServerPlayer player(GameTestHelper h, Vec3 rel, float yaw) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(rel);
        p.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        p.setOnGround(true);
        return p;
    }

    /** Lying flat: a low target, a steadier aim and softer recoil; not in mid-air, and a fall gets you up. */
    @GameTest(template = RANGE)
    public static void proneLiesFlatAndSteadiesTheAim(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(4.5, 2, 4.5), 0f);
        h.assertTrue(Infantry.spreadFactor(p, false) == 1f, "standing: no change");
        Infantry.request(p, true, 0);
        h.assertTrue(Infantry.proneChosen(p), "lies down");
        p.doTick();
        h.assertTrue(p.getPose() == Pose.SWIMMING && Infantry.prone(p), "flat on the ground: " + p.getPose());
        h.assertTrue(p.getBbHeight() < 0.7f, "a low target: " + p.getBbHeight());
        h.assertTrue(Math.abs(Infantry.spreadFactor(p, false) - Infantry.PRONE_SPREAD) < 1e-4, "steadier aim");
        h.assertTrue(Infantry.spreadFactor(p, true) < Infantry.spreadFactor(p, false), "a machine gun steadier still");
        h.assertTrue(Infantry.recoilFactor(p) < 1f, "softer recoil");
        // no leaning while lying down
        Infantry.request(p, true, 1);
        h.assertTrue(Infantry.lean(p) == 0, "no lean while prone");
        // standing up again
        Infantry.request(p, false, 0);
        p.doTick();
        h.assertTrue(!Infantry.proneChosen(p) && p.getPose() == Pose.STANDING, "up again: " + p.getPose());
        // not in mid-air
        p.setOnGround(false);
        Infantry.request(p, true, 0);
        h.assertTrue(!Infantry.proneChosen(p), "can't lie down in mid-air");
        // a fall gets you up
        p.setOnGround(true);
        Infantry.request(p, true, 0);
        h.assertTrue(Infantry.proneChosen(p), "down again");
        p.fallDistance = 3f;
        Infantry.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(!Infantry.proneChosen(p), "the fall got him up");
        p.discard();
        h.succeed();
    }

    /** Leaning moves the eye and the muzzle half a block sideways - but never through a wall. */
    @GameTest(template = RANGE)
    public static void leanShiftsTheMuzzleButNotThroughWalls(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(4.5, 2, 4.5), 0f);
        Vec3 eye = p.getEyePosition();
        Infantry.request(p, false, 1);
        h.assertTrue(Infantry.lean(p) == 1, "leans right");
        // facing +z, the right hand side is -x
        Vec3 off = Infantry.eye(p).subtract(eye);
        h.assertTrue(Math.abs(off.x + Infantry.LEAN_OFFSET) < 1e-3 && Math.abs(off.z) < 1e-3 && Math.abs(off.y) < 1e-3,
                "muzzle half a block to the right: " + off);
        Infantry.request(p, false, -1);
        off = Infantry.eye(p).subtract(eye);
        h.assertTrue(Math.abs(off.x - Infantry.LEAN_OFFSET) < 1e-3, "and to the left: " + off);
        // a wall right beside the head on the left: the lean stops short of it
        h.setBlock(new BlockPos(5, 3, 4), Blocks.STONE);
        h.setBlock(new BlockPos(5, 4, 4), Blocks.STONE);
        off = Infantry.eye(p).subtract(eye);
        h.assertTrue(off.x >= 0 && off.x < 0.3, "stops before the wall: " + off);
        Infantry.request(p, false, 0);
        h.assertTrue(Infantry.lean(p) == 0 && Infantry.eye(p).equals(p.getEyePosition()), "upright again");
        p.discard();
        h.succeed();
    }

    /** Rounds cracking past pin a target down harder and harder, and shake its aim; lying flat shrugs off most of it. */
    @GameTest(template = RANGE, timeoutTicks = 100)
    public static void nearMissesPinDownAndShakeTheAim(GameTestHelper h) {
        Mob husk = EntityType.HUSK.create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 9.5));
        husk.moveTo(at.x, at.y, at.z, 0, 0);
        husk.setNoAi(true);
        h.getLevel().addFreshEntity(husk);
        ServerPlayer flat = player(h, new Vec3(2.3, 2, 6.5), 0f);
        Infantry.request(flat, true, 0);
        flat.doTick();
        h.assertTrue(Infantry.suppression(husk) < 0, "not pinned down yet");
        for (int i = 0; i < 3; i++) {
            h.runAfterDelay(2 + i * 6, () -> {
                // a round passing a metre beside the husk's chest, and 1.4 blocks beside the prone player
                Vec3 from = h.absoluteVec(new Vec3(3.5, 3.0, 0.5)), to = h.absoluteVec(new Vec3(3.5, 3.0, 12.5));
                BulletEntity b = new BulletEntity(h.getLevel(), null, 4f, 0f, 1f, 100f, 0f);
                b.launch(from, to.subtract(from), 800f);
                h.getLevel().addFreshEntity(b);
            });
        }
        h.runAfterDelay(30, () -> {
            int s = Infantry.suppression(husk);
            h.assertTrue(s >= 2, "three near misses pin it down hard: level " + s);
            h.assertTrue(BulletEntity.suppressed(husk), "suppressed");
            h.assertTrue(husk.getHealth() == husk.getMaxHealth(), "only near misses");
            h.assertTrue(Infantry.spreadFactor(husk, false) > 1.8f, "its aim shakes: " + Infantry.spreadFactor(husk, false));
            h.assertTrue(husk.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)
                    < husk.getAttributeBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED), "slower");
            h.assertTrue(Infantry.suppression(flat) < 0, "the prone player shrugs it off");
            husk.discard();
            flat.discard();
            h.succeed();
        });
    }

    /**
     * A mercenary shot at from behind a wall turns on the shooter (a soldier), keeps low and fights on crouched (a
     * smaller target, a steadier aim). The shooter's comrade next to the path is neither pinned down nor turned hostile.
     * (Mock players count as creative, whom nobody returns fire at - so a soldier does the shooting.)
     */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "ai_fire")
    public static void mercenaryUnderFireKeepsLowAndTurnsOnTheShooter(GameTestHelper h) {
        ServerPlayer p = player(h, new Vec3(7.5, 2, 0.5), 0f);
        for (int x = 0; x < 9; x++)
            for (int y = 1; y < 6; y++) h.setBlock(new BlockPos(x, y, 5), Blocks.OBSIDIAN);
        var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(h.getLevel());
        Vec3 a = h.absoluteVec(new Vec3(4.5, 2, 10.5));
        m.moveTo(a.x, a.y, a.z, 180f, 0f);
        m.setRole(de.modernarms.entity.MercenaryRole.RIFLEMAN);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(m.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.STRUCTURE, null);
        h.getLevel().addFreshEntity(m);
        var shooter = de.modernarms.entity.SoldierEntity.recruit(p, de.modernarms.entity.SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(3.5, 2, 2.5)));
        shooter.setNoAi(true);
        var mate = de.modernarms.entity.SoldierEntity.recruit(p, de.modernarms.entity.SoldierRole.RIFLEMAN, h.absoluteVec(new Vec3(2.5, 2, 10.5)));
        mate.setNoAi(true);
        float standing = m.getBbHeight();
        h.assertTrue(m.getTarget() == null, "no target yet: the wall hides the shooter");
        for (int i = 0; i < 3; i++)
            h.runAfterDelay(2 + i * 5, () -> {
                // the soldier's rounds: through a loophole, a metre past the mercenary and past his comrade
                Vec3 from = h.absoluteVec(new Vec3(3.5, 3.0, 6.5)), to = h.absoluteVec(new Vec3(3.5, 3.0, 13.5));
                BulletEntity b = new BulletEntity(h.getLevel(), shooter, 4f, 0f, 1f, 100f, 0f);
                b.launch(from, to.subtract(from), 800f);
                h.getLevel().addFreshEntity(b);
            });
        h.runAfterDelay(40, () -> {
            h.assertTrue(m.getTarget() == shooter, "turns on the shooter: " + m.getTarget());
            h.assertTrue(Infantry.suppression(m) >= 1, "pinned down: " + Infantry.suppression(m));
            h.assertTrue(m.getPose() == Pose.CROUCHING, "keeps low: " + m.getPose());
            h.assertTrue(m.getBbHeight() < standing, "a smaller target: " + m.getBbHeight());
            h.assertTrue(Infantry.spreadFactor(m, false) < 1f + Infantry.SUPPRESSED_SPREAD * (Infantry.suppression(m) + 1),
                    "crouched steadies the aim a little");
            h.assertTrue(Infantry.suppression(mate) < 0 && mate.getTarget() != shooter, "his comrade: neither pinned nor hostile");
            m.discard();
            mate.discard();
            shooter.discard();
            p.discard();
            h.succeed();
        });
    }
}
