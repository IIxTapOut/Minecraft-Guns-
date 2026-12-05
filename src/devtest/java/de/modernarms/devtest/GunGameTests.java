package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.entity.BulletEntity;
import de.modernarms.gun.Caliber;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import de.modernarms.network.GunActionPayload;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Server-side regression tests (run with ./gradlew runGameTestServer).
 */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class GunGameTests {
    private static final String RANGE = "range";

    private static Mob target(GameTestHelper h, EntityType<? extends Mob> type, BlockPos rel) {
        Mob m = h.spawnWithNoFreeWill(type, rel);
        m.setNoGravity(true);
        return m;
    }

    private static void fire(GameTestHelper h, Vec3 relFrom, Vec3 relTo, float damage, float pen, float headMult) {
        fire(h, relFrom, relTo, damage, pen, headMult, de.modernarms.gun.AmmoKind.BALL);
    }

    private static void fire(GameTestHelper h, Vec3 relFrom, Vec3 relTo, float damage, float pen, float headMult,
                             de.modernarms.gun.AmmoKind kind) {
        Vec3 from = h.absoluteVec(relFrom);
        Vec3 to = h.absoluteVec(relTo);
        BulletEntity b = new BulletEntity(h.getLevel(), null, damage, pen, headMult, 100f, 0f);
        b.setKind(kind);
        b.launch(from, to.subtract(from), 800f);
        h.getLevel().addFreshEntity(b);
    }

    @GameTest(template = RANGE)
    public static void bodyShotDealsExactDamage(GameTestHelper h) {
        Mob pig = target(h, EntityType.PIG, new BlockPos(4, 2, 9));
        fire(h, new Vec3(4.5, 2.45, 1.5), new Vec3(4.5, 2.45, 9.5), 5f, 0f, 1.5f);
        h.succeedWhen(() -> h.assertTrue(Math.abs(pig.getHealth() - 5f) < 0.01f, "pig should have 5 hp, has " + pig.getHealth()));
    }

    @GameTest(template = RANGE)
    public static void headshotMultiplier(GameTestHelper h) {
        Mob v = target(h, EntityType.VILLAGER, new BlockPos(4, 2, 9));
        double headY = 2 + v.getEyeHeight();
        fire(h, new Vec3(4.5, headY, 1.5), new Vec3(4.5, headY, 9.5), 6f, 0f, 1.5f);
        h.succeedWhen(() -> h.assertTrue(Math.abs(v.getHealth() - 11f) < 0.01f, "villager should have 11 hp (9 dmg headshot), has " + v.getHealth()));
    }

    @GameTest(template = RANGE)
    public static void armorPenetrationHelps(GameTestHelper h) {
        Mob a = target(h, EntityType.HUSK, new BlockPos(2, 2, 9));
        Mob b = target(h, EntityType.HUSK, new BlockPos(6, 2, 9));
        for (Mob m : new Mob[]{a, b}) {
            m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            m.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        }
        fire(h, new Vec3(2.5, 2.9, 1.5), new Vec3(2.5, 2.9, 9.5), 10f, 0f, 1f);
        fire(h, new Vec3(6.5, 2.9, 1.5), new Vec3(6.5, 2.9, 9.5), 10f, 0.85f, 1f);
        h.succeedWhen(() -> {
            float lossNoPen = 20f - a.getHealth();
            float lossPen = 20f - b.getHealth();
            h.assertTrue(lossNoPen > 0 && lossPen > lossNoPen + 2f,
                    "penetrating round should do clearly more damage: " + lossNoPen + " vs " + lossPen);
        });
    }

    @GameTest(template = RANGE)
    public static void bulletsShatterGlassAndContinue(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 5), net.minecraft.world.level.block.Blocks.GLASS);
        h.setBlock(new BlockPos(4, 3, 5), net.minecraft.world.level.block.Blocks.GLASS);
        Mob pig = target(h, EntityType.PIG, new BlockPos(4, 2, 9));
        fire(h, new Vec3(4.5, 2.45, 1.5), new Vec3(4.5, 2.45, 9.5), 5f, 0f, 1f);
        h.succeedWhen(() -> {
            h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.GLASS, new BlockPos(4, 2, 5));
            h.assertTrue(pig.getHealth() < 10f, "bullet should continue through the glass");
        });
    }

    @GameTest(template = RANGE)
    public static void stoneStopsBullets(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 5), net.minecraft.world.level.block.Blocks.STONE);
        Mob pig = target(h, EntityType.PIG, new BlockPos(4, 2, 9));
        fire(h, new Vec3(4.5, 2.45, 1.5), new Vec3(4.5, 2.45, 9.5), 5f, 0f, 1f);
        h.runAfterDelay(10, () -> {
            h.assertTrue(pig.getHealth() == 10f, "stone must stop the bullet");
            h.succeed();
        });
    }

    /** Drives the real server weapon logic with a mock player: full-auto rate, ammo use and reload. */
    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void fullAutoFireRateAndReload(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2.0, 1.5));
        p.moveTo(pos.x, pos.y, pos.z, 180f, -60f); // aim at the sky
        GunStats st = Guns.M4A1;
        ItemStack gun = ModItems.GUNS.get(st.id()).get().createFull();
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, gun);
        p.getInventory().setItem(1, new ItemStack(ModItems.AMMO.get(Caliber.C556).get(), 64));
        int[] tick = {0};
        int[] left = {0};
        h.onEachTick(() -> {
            tick[0]++;
            GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (tick[0] == 12) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, true);
            if (tick[0] == 42) {
                GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, false);
                int fired = 30 - GunHelper.data(p.getMainHandItem()).ammo();
                // 800 rpm = 13.3 rounds/s -> 30 ticks of trigger = 20 rounds (+-1)
                h.assertTrue(fired >= 19 && fired <= 21, "expected ~20 rounds at 800 rpm in 1.5 s, fired " + fired);
                left[0] = GunHelper.data(p.getMainHandItem()).ammo();
                GunServerHandler.handleAction(p, GunActionPayload.Action.RELOAD, true);
            }
            if (tick[0] == 42 + GunHelper.reloadTicks(st, GunData.EMPTY, false) + 3) {
                GunData d = GunHelper.data(p.getMainHandItem());
                int reserve = p.getInventory().countItem(ModItems.AMMO.get(Caliber.C556).get());
                h.assertTrue(d.ammo() == 30, "magazine should be full after reload, is " + d.ammo());
                h.assertTrue(reserve == 64 - (30 - left[0]), "reserve should be " + (64 - (30 - left[0])) + ", is " + reserve);
                p.discard();
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE)
    public static void attachmentRecipeInstallsAndRejects(GameTestHelper h) {
        var recipe = new de.modernarms.recipe.AttachmentRecipe(net.minecraft.world.item.crafting.CraftingBookCategory.EQUIPMENT);
        ItemStack ak = ModItems.GUNS.get("ak47").get().createFull();
        ItemStack suppressor = new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.SUPPRESSOR).get());
        ItemStack acog = new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.ACOG).get());
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 1, java.util.List.of(ak, suppressor, acog));
        h.assertTrue(recipe.matches(input, h.getLevel()), "AK should accept suppressor + ACOG");
        ItemStack out = recipe.assemble(input, h.getLevel().registryAccess());
        GunData d = GunHelper.data(out);
        h.assertTrue(d.has(de.modernarms.attachment.AttachmentType.SUPPRESSOR) && d.has(de.modernarms.attachment.AttachmentType.ACOG), "attachments missing");
        ItemStack barrett = ModItems.GUNS.get("barrett_m82").get().createFull();
        var bad = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(barrett, suppressor));
        h.assertFalse(recipe.matches(bad, h.getLevel()), "Barrett has no muzzle slot");
        ItemStack glock = ModItems.GUNS.get("glock_17").get().createFull();
        var bad2 = net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(glock, acog));
        h.assertFalse(recipe.matches(bad2, h.getLevel()), "no ACOG on pistols");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void apPiercesPlanksBallDoesNot(GameTestHelper h) {
        h.setBlock(new BlockPos(2, 2, 5), net.minecraft.world.level.block.Blocks.OAK_PLANKS);
        h.setBlock(new BlockPos(6, 2, 5), net.minecraft.world.level.block.Blocks.OAK_PLANKS);
        Mob ball = target(h, EntityType.PIG, new BlockPos(2, 2, 9));
        Mob ap = target(h, EntityType.PIG, new BlockPos(6, 2, 9));
        fire(h, new Vec3(2.5, 2.45, 1.5), new Vec3(2.5, 2.45, 9.5), 5f, 0f, 1f, de.modernarms.gun.AmmoKind.BALL);
        fire(h, new Vec3(6.5, 2.45, 1.5), new Vec3(6.5, 2.45, 9.5), 5f, 0f, 1f, de.modernarms.gun.AmmoKind.AP);
        h.runAfterDelay(10, () -> {
            h.assertTrue(ball.getHealth() == 10f, "ball round must be stopped by planks");
            // 5 damage * 0.6 after the plank = 3
            h.assertTrue(Math.abs(ap.getHealth() - 7f) < 0.01f, "AP round should pierce the plank and do 3 damage, pig has " + ap.getHealth());
            h.succeed();
        });
    }

    @GameTest(template = RANGE)
    public static void apDoesNotPierceStone(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 5), net.minecraft.world.level.block.Blocks.STONE);
        Mob pig = target(h, EntityType.PIG, new BlockPos(4, 2, 9));
        fire(h, new Vec3(4.5, 2.45, 1.5), new Vec3(4.5, 2.45, 9.5), 5f, 0f, 1f, de.modernarms.gun.AmmoKind.AP);
        h.runAfterDelay(10, () -> {
            h.assertTrue(pig.getHealth() == 10f, "stone stops AP too");
            h.succeed();
        });
    }

    /** Switching the ammo type returns the loaded rounds and reloads with the new type; a slug is one heavy hit. */
    @GameTest(template = RANGE, timeoutTicks = 300)
    public static void ammoTypeSwitchAndSlug(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2.0, 1.5));
        p.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        GunStats st = Guns.REMINGTON_870;
        ItemStack gun = ModItems.GUNS.get(st.id()).get().createFull();
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, gun);
        p.getInventory().setItem(1, new ItemStack(ModItems.ammo(Caliber.G12, de.modernarms.gun.AmmoKind.SLUG), 10));
        Mob target = target(h, EntityType.HUSK, new BlockPos(4, 2, 12));
        target.setHealth(20f);
        int[] tick = {0};
        h.onEachTick(() -> {
            tick[0]++;
            GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (tick[0] == 12) {
                GunServerHandler.handleAction(p, GunActionPayload.Action.AMMO_TYPE, true);
                GunData d = GunHelper.data(p.getMainHandItem());
                int shells = p.getInventory().countItem(ModItems.AMMO.get(Caliber.G12).get());
                h.assertTrue(d.ammoKind() == de.modernarms.gun.AmmoKind.SLUG, "gun should now use slugs");
                h.assertTrue(shells == st.magazine(), "loaded buckshot should be returned, got " + shells);
            }
            if (tick[0] == 150) {
                GunData d = GunHelper.data(p.getMainHandItem());
                h.assertTrue(d.ammo() == st.magazine(), "magazine should be refilled with slugs, has " + d.ammo());
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        target.position().add(0, target.getBbHeight() * 0.4, 0));
                GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, true);
            }
            if (tick[0] == 151) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, false);
            if (tick[0] == 165) {
                float loss = 20f - target.getHealth();
                // one slug: 2.5 * 8 * 0.75 = 15 (minus nothing, husk has 2 natural armour points -> about 13.5)
                h.assertTrue(loss > 11f && loss < 16f, "one slug should do ~13-15 damage, did " + loss);
                p.discard();
                h.succeed();
            }
        });
    }
}
