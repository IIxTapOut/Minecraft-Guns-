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
    public static void apRoundsHitArmorHarder(GameTestHelper h) {
        Mob a = target(h, EntityType.HUSK, new BlockPos(2, 2, 9));
        Mob b = target(h, EntityType.HUSK, new BlockPos(6, 2, 9));
        for (Mob m : new Mob[]{a, b}) {
            m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            m.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
            m.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        }
        fire(h, new Vec3(2.5, 2.9, 1.5), new Vec3(2.5, 2.9, 9.5), 10f, 0.6f, 1f, de.modernarms.gun.AmmoKind.BALL);
        fire(h, new Vec3(6.5, 2.9, 1.5), new Vec3(6.5, 2.9, 9.5), 10f, 0.6f, 1f, de.modernarms.gun.AmmoKind.AP);
        h.succeedWhen(() -> {
            float lossBall = 20f - a.getHealth();
            float lossAp = 20f - b.getHealth();
            int wearBall = a.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
            int wearAp = b.getItemBySlot(EquipmentSlot.CHEST).getDamageValue();
            h.assertTrue(lossBall > 0 && lossAp > lossBall * 1.25f, "AP should do ~35% more vs full diamond: " + lossBall + " vs " + lossAp);
            h.assertTrue(wearAp > wearBall, "AP should wear armour faster: " + wearBall + " vs " + wearAp);
        });
    }

    @GameTest(template = RANGE)
    public static void gunshotsAttractMobsSuppressorDoesNot(GameTestHelper h) {
        Mob far = h.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 11));
        Mob near = h.spawn(EntityType.ZOMBIE, new BlockPos(7, 2, 11));
        Mob shooter = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(4, 2, 1));
        var st = de.modernarms.gun.Guns.ALL.get("m4a1");
        // suppressed: 10 blocks, the zombies are further away
        de.modernarms.gun.NoiseHandler.gunshot(h.getLevel(), shooter, st, true);
        h.assertFalse(far.getPersistentData().contains(de.modernarms.gun.NoiseHandler.TAG), "suppressed shot must not be heard 10+ blocks away");
        de.modernarms.gun.NoiseHandler.gunshot(h.getLevel(), shooter, st, false);
        h.assertTrue(far.getPersistentData().contains(de.modernarms.gun.NoiseHandler.TAG) && near.getPersistentData().contains(de.modernarms.gun.NoiseHandler.TAG),
                "loud shot should make both zombies investigate");
        h.succeedWhen(() -> h.assertTrue(far.distanceToSqr(shooter) < 10 * 10, "zombie should walk towards the shot, dist " + far.distanceTo(shooter)));
    }

    /**
     * A blueprint unlocks for good: before it is known the AK-47 cannot be built, once it has been in the bag it can -
     * without the paper in the grid - and it stays known through death; a creative player needs none.
     */
    @GameTest(template = RANGE, timeoutTicks = 80)
    public static void rifleNeedsBlueprintAndKeepsIt(GameTestHelper h) {
        ItemStack W = new ItemStack(de.modernarms.registry.ModItems.WOODEN_STOCK.get()), R = new ItemStack(de.modernarms.registry.ModItems.RECEIVER.get()),
                B = new ItemStack(de.modernarms.registry.ModItems.BARREL.get()), Fe = new ItemStack(Items.IRON_INGOT),
                G = new ItemStack(de.modernarms.registry.ModItems.GAS_SYSTEM.get()), E = ItemStack.EMPTY;
        var Bp = de.modernarms.gun.Blueprint.RIFLE;
        var rm = h.getLevel().getRecipeManager();
        var in = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(W, R, B, E, Fe, G, E, E, E));
        java.util.function.Supplier<Boolean> ak = () -> rm.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, in, h.getLevel())
                .map(r -> r.value().getResultItem(h.getLevel().registryAccess()).is(de.modernarms.registry.ModItems.GUNS.get("ak47").get())).orElse(false);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        de.modernarms.gun.Blueprints.forget(p);
        try {
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
            h.assertFalse(ak.get(), "no player at the grid (a crafter block): no guarded gun");
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(p);
            h.assertFalse(ak.get(), "AK-47 must not be craftable before the blueprint is known");
            // carried in the bag for a moment: learned
            p.getInventory().setItem(5, new ItemStack(de.modernarms.registry.ModItems.BLUEPRINTS.get(Bp).get()));
        } finally {
            net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
        }
        h.onEachTick(() -> { if (!de.modernarms.gun.Blueprints.known(p, Bp)) p.doTick(); });
        h.succeedWhen(() -> {
            h.assertTrue(de.modernarms.gun.Blueprints.known(p, Bp), "learned from the bag");
            h.assertFalse(de.modernarms.gun.Blueprints.known(p, de.modernarms.gun.Blueprint.MARKSMAN), "only that one");
            p.getInventory().clearContent();
            try {
                net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(p);
                h.assertTrue(ak.get(), "AK-47 without the paper once the blueprint is known");
            } finally {
                net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
            }
            // a second read of the same paper teaches nothing new; known blueprints survive death (copyOnDeath)
            h.assertFalse(de.modernarms.gun.Blueprints.learn(p, Bp), "already known");
            var saved = p.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            h.assertTrue(saved.toString().contains("modernarms:blueprints") && saved.toString().contains("rifle"), "saved with the player: " + saved.getCompound("neoforge:attachments"));
            // a creative player builds everything
            ServerPlayer c = h.makeMockServerPlayerInLevel();
            c.setGameMode(GameType.CREATIVE);
            de.modernarms.gun.Blueprints.forget(c);
            try {
                net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(c);
                h.assertTrue(ak.get(), "creative needs no blueprint");
            } finally {
                net.neoforged.neoforge.common.CommonHooks.setCraftingPlayer(null);
            }
        });
    }

    /** The three early guns are built from simple parts without a blueprint; the double barrel fires two shots and
     *  reloads both chambers at once (break action). */
    @GameTest(template = RANGE, timeoutTicks = 140)
    public static void earlyGunsCraftWithoutBlueprintAndBreakOpen(GameTestHelper h) {
        var rm = h.getLevel().getRecipeManager();
        ItemStack I = new ItemStack(Items.IRON_INGOT), P = new ItemStack(Items.OAK_PLANKS), E = ItemStack.EMPTY,
                S = new ItemStack(ModItems.SHORT_BARREL.get()), T = new ItemStack(ModItems.TRIGGER_GROUP.get()),
                W = new ItemStack(ModItems.WOODEN_STOCK.get()), B = new ItemStack(ModItems.BARREL.get()),
                L = new ItemStack(ModItems.LONG_BARREL.get());
        java.util.Map<String, java.util.List<ItemStack>> grids = java.util.Map.of(
                "sw_686", java.util.List.of(I, I, S, P, T, E, E, E, E),
                "double_barrel", java.util.List.of(W, T, B, E, E, B, E, E, E),
                "mosin_nagant", java.util.List.of(W, T, L, I, E, E, E, E, E));
        grids.forEach((id, grid) -> {
            var in = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid);
            var r = rm.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, in, h.getLevel());
            h.assertTrue(r.isPresent() && r.get().value().getResultItem(h.getLevel().registryAccess()).is(ModItems.GUNS.get(id).get()),
                    id + " must be craftable without a blueprint");
        });

        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2.0, 1.5));
        p.moveTo(pos.x, pos.y, pos.z, 180f, -60f);
        GunStats st = Guns.DOUBLE_BARREL;
        h.assertTrue(st.breakAction() && !st.singleShellReload(), "double barrel is a break action");
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, ModItems.GUNS.get(st.id()).get().createFull());
        p.getInventory().setItem(1, new ItemStack(ModItems.AMMO.get(Caliber.G12).get(), 10));
        int[] tick = {0};
        int reloadAt = 34;
        h.onEachTick(() -> {
            tick[0]++;
            GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (tick[0] == 12 || tick[0] == 22) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, true);
            if (tick[0] == 13 || tick[0] == 23) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, false);
            if (tick[0] == reloadAt) {
                h.assertTrue(GunHelper.data(p.getMainHandItem()).ammo() == 0, "both barrels fired");
                GunServerHandler.handleAction(p, GunActionPayload.Action.RELOAD, true);
            }
            if (tick[0] == reloadAt + st.reloadTicks() / 2) {
                h.assertTrue(GunHelper.data(p.getMainHandItem()).ammo() == 0, "chambers are filled together at the end");
            }
            if (tick[0] == reloadAt + GunHelper.reloadTicks(st, GunData.EMPTY, true) + 3) {
                h.assertTrue(GunHelper.data(p.getMainHandItem()).ammo() == 2, "both chambers loaded");
                h.assertTrue(p.getInventory().countItem(ModItems.AMMO.get(Caliber.G12).get()) == 8, "two shells used");
                p.discard();
                h.succeed();
            }
        });
    }

    /** The second wave of guns: each is gated by a blueprint, loads from empty with its own calibre and fires. */
    @GameTest(template = RANGE, timeoutTicks = 220)
    public static void stageTwoGunsReloadAndFire(GameTestHelper h) {
        String[] ids = {"mp7", "ak74", "g36", "scar_h", "spas_12", "awm", "rpk"};
        ServerPlayer[] ps = new ServerPlayer[ids.length];
        int[] startAmmo = new int[ids.length];
        for (int i = 0; i < ids.length; i++) {
            GunStats st = Guns.ALL.get(ids[i]);
            h.assertTrue(de.modernarms.gun.Blueprint.forGun(ids[i]) != null, ids[i] + " needs a blueprint");
            h.assertTrue(ModItems.AMMO_KINDS.get(st.caliber()).containsKey(de.modernarms.gun.AmmoKind.AP)
                    || st.caliber() == Caliber.G12, ids[i] + " calibre has AP rounds");
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            Vec3 pos = h.absoluteVec(new Vec3(1.5 + i * 0.5, 2.0, 1.5));
            p.moveTo(pos.x, pos.y, pos.z, 180f, -60f);
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, new ItemStack(ModItems.GUNS.get(ids[i]).get()));
            p.getInventory().setItem(1, new ItemStack(ModItems.AMMO.get(st.caliber()).get(), 64));
            p.getInventory().setItem(2, new ItemStack(ModItems.AMMO.get(st.caliber()).get(), 64));
            ps[i] = p;
        }
        // physics sanity: the .338 sits between the 7.62 bolt gun and the .50, the battle rifle out-hits the 5.56
        h.assertTrue(Guns.AWM.damage() > Guns.M24.damage() && Guns.AWM.damage() < Guns.BARRETT_M82.damage(), "AWM between M24 and M82");
        h.assertTrue(Guns.SCAR_H.damage() > Guns.M4A1.damage() && Guns.SCAR_H.recoilVertical() > Guns.M4A1.recoilVertical(), "SCAR-H hits and kicks harder");
        h.assertTrue(Guns.AK74.recoilVertical() < Guns.AK47.recoilVertical(), "AK-74 recoils less than the AK-47");
        int[] tick = {0};
        h.onEachTick(() -> {
            tick[0]++;
            for (ServerPlayer p : ps) GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (tick[0] == 5) for (ServerPlayer p : ps) GunServerHandler.handleAction(p, GunActionPayload.Action.RELOAD, true);
            if (tick[0] == 150) {
                for (int i = 0; i < ids.length; i++) {
                    GunStats st = Guns.ALL.get(ids[i]);
                    int ammo = GunHelper.data(ps[i].getMainHandItem()).ammo();
                    h.assertTrue(ammo == st.magazine(), ids[i] + " loaded to " + st.magazine() + " but has " + ammo);
                    startAmmo[i] = ammo;
                    GunServerHandler.handleAction(ps[i], GunActionPayload.Action.TRIGGER, true);
                }
            }
            if (tick[0] == 151) for (ServerPlayer p : ps) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, false);
            if (tick[0] == 165) {
                for (int i = 0; i < ids.length; i++) {
                    int ammo = GunHelper.data(ps[i].getMainHandItem()).ammo();
                    h.assertTrue(ammo < startAmmo[i] && ammo >= startAmmo[i] - 3, ids[i] + " fired (" + startAmmo[i] + " -> " + ammo + ")");
                }
                for (ServerPlayer p : ps) p.discard();
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 220)
    public static void mp5sdIsAlwaysQuietM110Semi(GameTestHelper h) {
        var SUP = de.modernarms.attachment.AttachmentType.SUPPRESSOR;
        h.assertFalse(SUP.fits(Guns.MP5SD), "the MP5SD has its suppressor built in");
        h.assertTrue(GunHelper.suppressed(Guns.MP5SD, GunHelper.data(new ItemStack(ModItems.GUNS.get("mp5sd").get()))), "MP5SD counts as suppressed");
        h.assertFalse(GunHelper.suppressed(Guns.MP5, GunHelper.data(new ItemStack(ModItems.GUNS.get("mp5").get()))), "plain MP5 is loud");
        h.assertTrue(Guns.M110.magazine() > Guns.SVD.magazine() && Guns.M110.fireModes().size() == 1, "M110: 20 round semi-auto");
        h.assertTrue(Guns.MP5SD.muzzleVelocity() < 343, "MP5SD shoots subsonic");
        h.assertTrue(de.modernarms.gun.Blueprint.forGun("mp5sd") != null && de.modernarms.gun.Blueprint.forGun("m110") != null, "both need a blueprint");
        // hearing distance: the MP5SD as quiet as a suppressed pistol, the M110 as loud as any rifle
        double quiet = de.modernarms.gun.NoiseHandler.shotRadius(Guns.MP5SD, true);
        h.assertTrue(quiet <= 6 && de.modernarms.gun.NoiseHandler.shotRadius(Guns.M110, false) >= 48, "noise radii");
        String[] ids = {"mp5sd", "m110"};
        ServerPlayer[] ps = new ServerPlayer[ids.length];
        for (int i = 0; i < ids.length; i++) {
            GunStats st = Guns.ALL.get(ids[i]);
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setGameMode(GameType.SURVIVAL);
            Vec3 pos = h.absoluteVec(new Vec3(1.5 + i * 6, 2.0, 1.5));
            p.moveTo(pos.x, pos.y, pos.z, 180f, -60f);
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, new ItemStack(ModItems.GUNS.get(ids[i]).get()));
            p.getInventory().setItem(1, new ItemStack(ModItems.AMMO.get(st.caliber()).get(), 64));
            ps[i] = p;
        }
        int[] tick = {0};
        int[] start = new int[2];
        h.onEachTick(() -> {
            tick[0]++;
            for (ServerPlayer p : ps) GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (tick[0] == 5) for (ServerPlayer p : ps) GunServerHandler.handleAction(p, GunActionPayload.Action.RELOAD, true);
            if (tick[0] == 150) {
                for (int i = 0; i < 2; i++) {
                    int ammo = GunHelper.data(ps[i].getMainHandItem()).ammo();
                    h.assertTrue(ammo == Guns.ALL.get(ids[i]).magazine(), ids[i] + " loaded " + ammo);
                    start[i] = ammo;
                }
                for (ServerPlayer p : ps) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, true);
            }
            if (tick[0] == 151) for (ServerPlayer p : ps) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, false);
            if (tick[0] == 170) {
                for (int i = 0; i < 2; i++) {
                    int ammo = GunHelper.data(ps[i].getMainHandItem()).ammo();
                    h.assertTrue(ammo < start[i] && ammo >= start[i] - 3, ids[i] + " fired (" + start[i] + " -> " + ammo + ")");
                }
                for (ServerPlayer p : ps) p.discard();
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE)
    public static void gunsHaveNoDurability(GameTestHelper h) {
        for (var gun : de.modernarms.registry.ModItems.GUNS.values()) {
            ItemStack s = new ItemStack(gun.get());
            h.assertFalse(s.isDamageableItem(), s.getHoverName().getString() + " must not wear out");
        }
        h.succeed();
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

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void flashlightLightsTargetAndCleansUp(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 8), net.minecraft.world.level.block.Blocks.STONE);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 1.0, 2.5));
        p.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(4.5, 2.5, 8.0)));
        ItemStack gun = ModItems.GUNS.get("m4a1").get().createFull();
        GunHelper.setData(gun, GunHelper.data(gun).withAttachment(de.modernarms.attachment.AttachmentType.FLASHLIGHT));
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, gun);
        int[] tick = {0};
        BlockPos light = new BlockPos(4, 2, 7);
        h.onEachTick(() -> {
            tick[0]++;
            GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (tick[0] == 6) {
                h.assertBlockPresent(net.minecraft.world.level.block.Blocks.LIGHT, light);
                GunServerHandler.handleAction(p, GunActionPayload.Action.FLASHLIGHT, true); // off
            }
            if (tick[0] == 8) {
                h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.LIGHT, light);
                GunServerHandler.handleAction(p, GunActionPayload.Action.FLASHLIGHT, true); // on again
            }
            if (tick[0] == 12) {
                h.assertBlockPresent(net.minecraft.world.level.block.Blocks.LIGHT, light);
                p.getInventory().setItem(0, ItemStack.EMPTY); // gun put away
            }
            if (tick[0] == 14) {
                h.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.LIGHT, light);
                p.discard();
                h.succeed();
            }
        });
    }

    @GameTest(template = RANGE)
    public static void attachmentFitRules(GameTestHelper h) {
        var A = de.modernarms.attachment.AttachmentType.class;
        h.assertTrue(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE.fits(Guns.M4A1), "variable scope on M4");
        h.assertFalse(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE.fits(Guns.GLOCK_17), "no variable scope on pistols");
        h.assertFalse(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE.fits(Guns.MP5), "no variable scope on SMGs");
        h.assertTrue(de.modernarms.attachment.AttachmentType.BIPOD.fits(Guns.BARRETT_M82), "bipod on Barrett");
        h.assertTrue(de.modernarms.attachment.AttachmentType.BIPOD.fits(Guns.M249), "bipod on M249");
        h.assertFalse(de.modernarms.attachment.AttachmentType.BIPOD.fits(Guns.MP5), "no bipod on SMG");
        h.assertFalse(de.modernarms.attachment.AttachmentType.GRIP.fits(Guns.M24), "no grip on sniper");
        h.assertTrue(de.modernarms.attachment.AttachmentType.FLASHLIGHT.fits(Guns.GLOCK_17), "light on Glock");
        h.assertFalse(de.modernarms.attachment.AttachmentType.LASER.fits(Guns.DESERT_EAGLE), "Desert Eagle has no rail");
        h.assertTrue(A != null, "");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void gunsmithTableFitsAndRemoves(GameTestHelper h) {
        var AT = de.modernarms.attachment.AttachmentType.class;
        BlockPos rel = new BlockPos(2, 1, 2);
        h.setBlock(rel, de.modernarms.registry.ModBlocks.GUNSMITH_TABLE.get());
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().clearContent();
        var menu = new de.modernarms.menu.GunsmithMenu(1, p.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(), h.absolutePos(rel)));
        var PICK = net.minecraft.world.inventory.ClickType.PICKUP;
        ItemStack gun = ModItems.GUNS.get("m4a1").get().createFull();
        GunHelper.setData(gun, GunHelper.data(gun).withAttachment(de.modernarms.attachment.AttachmentType.EXTENDED_MAG).withAmmo(45));
        // 1) gun into the big slot: the extended mag shows up in the magazine slot (index 1 + MAGAZINE)
        menu.setCarried(gun);
        menu.clicked(0, 0, PICK, p);
        h.assertTrue(menu.getCarried().isEmpty(), "gun placed");
        int mag = 1 + de.modernarms.attachment.AttachmentSlot.MAGAZINE.ordinal();
        int optic = 1 + de.modernarms.attachment.AttachmentSlot.OPTIC.ordinal();
        int muzzle = 1 + de.modernarms.attachment.AttachmentSlot.MUZZLE.ordinal();
        h.assertTrue(menu.getSlot(mag).getItem().is(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.EXTENDED_MAG).get()),
                "installed attachment mirrored");
        // 2) red dot into the optic slot
        menu.setCarried(new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.RED_DOT).get()));
        menu.clicked(optic, 0, PICK, p);
        h.assertTrue(menu.getCarried().isEmpty(), "red dot accepted");
        h.assertTrue(GunHelper.data(menu.gun()).has(de.modernarms.attachment.AttachmentType.RED_DOT), "red dot installed");
        // 3) a suppressor does not go into the optic slot (swap is refused)
        menu.setCarried(new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.SUPPRESSOR).get()));
        menu.clicked(optic, 0, PICK, p);
        h.assertTrue(menu.getCarried().is(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.SUPPRESSOR).get()), "wrong slot refused");
        h.assertTrue(GunHelper.data(menu.gun()).has(de.modernarms.attachment.AttachmentType.RED_DOT), "red dot still there");
        // 4) shift-click the suppressor from the inventory: goes onto the muzzle
        p.getInventory().setItem(9, menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
        int invSlot = 1 + 5; // first main-inventory slot of the menu = inventory index 9
        menu.quickMoveStack(p, invSlot);
        h.assertTrue(GunHelper.data(menu.gun()).has(de.modernarms.attachment.AttachmentType.SUPPRESSOR), "shift-click installs");
        h.assertTrue(p.getInventory().getItem(9).isEmpty(), "suppressor consumed");
        h.assertTrue(menu.getSlot(muzzle).hasItem(), "muzzle mirrored");
        // 5) take the extended mag out: ammo clamps to 30, 15 rounds come back
        menu.clicked(mag, 0, PICK, p);
        h.assertTrue(menu.getCarried().is(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.EXTENDED_MAG).get()), "mag taken");
        h.assertFalse(GunHelper.data(menu.gun()).has(de.modernarms.attachment.AttachmentType.EXTENDED_MAG), "mag removed from gun");
        h.assertValueEqual(GunHelper.data(menu.gun()).ammo(), 30, "ammo clamped");
        int rounds = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(ModItems.AMMO.get(de.modernarms.gun.Caliber.C556).get())) rounds += p.getInventory().getItem(i).getCount();
        }
        h.assertValueEqual(rounds, 15, "excess rounds returned");
        p.getInventory().add(menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
        // 6) close the menu: the gun comes back with its attachments, no attachment is duplicated
        menu.removed(p);
        int guns = 0, atts = 0;
        ItemStack back = ItemStack.EMPTY;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof de.modernarms.item.GunItem) { guns++; back = s; }
            if (s.getItem() instanceof de.modernarms.item.AttachmentItem) atts += s.getCount();
        }
        h.assertValueEqual(guns, 1, "gun returned");
        h.assertValueEqual(atts, 1, "only the removed mag is loose");
        var d = GunHelper.data(back);
        h.assertTrue(d.has(de.modernarms.attachment.AttachmentType.RED_DOT) && d.has(de.modernarms.attachment.AttachmentType.SUPPRESSOR)
                && !d.has(de.modernarms.attachment.AttachmentType.EXTENDED_MAG), "attachments kept on the gun");
        h.assertTrue(AT != null, "");
        p.discard();
        h.succeed();
    }

    private static de.modernarms.entity.GrenadeEntity grenade(GameTestHelper h, de.modernarms.entity.GrenadeEntity.Kind kind, Vec3 rel, int fuse) {
        var g = new de.modernarms.entity.GrenadeEntity(h.getLevel(), null, kind, fuse);
        Vec3 a = h.absoluteVec(rel);
        g.setPos(a.x, a.y, a.z);
        g.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    private static void wall(GameTestHelper h, int z) {
        for (int x = 1; x <= 7; x++) for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.STONE);
    }

    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void fragGrenadeHurtsNearbyCoverProtects(GameTestHelper h) {
        wall(h, 7);
        Mob near = target(h, EntityType.HUSK, new BlockPos(4, 2, 4));
        Mob covered = target(h, EntityType.HUSK, new BlockPos(4, 2, 9));
        grenade(h, de.modernarms.entity.GrenadeEntity.Kind.FRAG, new Vec3(4.5, 2.0, 2.5), 2);
        h.runAtTickTime(8, () -> {
            h.assertTrue(!near.isAlive() || near.getHealth() < 8f, "husk 1.5 blocks away should be badly hurt, health " + near.getHealth());
            h.assertTrue(covered.getHealth() >= covered.getMaxHealth(), "husk behind the wall must be unhurt, health " + covered.getHealth());
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void flashbangStunsOnlyMobsThatSeeIt(GameTestHelper h) {
        wall(h, 8);
        Mob looking = target(h, EntityType.HUSK, new BlockPos(4, 2, 6));
        looking.setYRot(180f);
        looking.setYHeadRot(180f);
        Mob hidden = target(h, EntityType.HUSK, new BlockPos(4, 2, 10));
        grenade(h, de.modernarms.entity.GrenadeEntity.Kind.FLASH, new Vec3(4.5, 2.0, 2.5), 2);
        h.runAtTickTime(6, () -> {
            h.assertTrue(looking.getPersistentData().getInt(de.modernarms.entity.GrenadeEntity.STUN_TAG) > 0, "husk facing the flash is stunned");
            h.assertFalse(hidden.getPersistentData().contains(de.modernarms.entity.GrenadeEntity.STUN_TAG), "husk behind the wall is not");
            h.assertTrue(looking.getHealth() >= looking.getMaxHealth(), "flashbang does no damage");
            h.succeed();
        });
    }

    /**
     * A smoke grenade pops after its fuse and lies there pouring smoke: a cloud forms, and a skeleton can no longer
     * pick the villager behind it as a target. Nobody is hurt; when the canister is done, the smoke goes with it.
     */
    @GameTest(template = RANGE, timeoutTicks = 120, batch = "smoke")
    public static void smokeGrenadeHidesWhatIsBehindIt(GameTestHelper h) {
        Mob skeleton = h.spawnWithNoFreeWill(EntityType.SKELETON, new BlockPos(1, 2, 1));
        Mob villager = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(7, 2, 11));
        var g = grenade(h, de.modernarms.entity.GrenadeEntity.Kind.SMOKE, new Vec3(4.5, 2.0, 6.5), 5);
        h.runAtTickTime(3, () -> {
            skeleton.setTarget(villager);
            h.assertTrue(skeleton.getTarget() == villager, "clear view before the smoke");
            skeleton.setTarget(null);
        });
        h.runAtTickTime(50, () -> {
            h.assertTrue(g.isAlive() && g.smokingNow(), "the canister lies there smoking");
            var clouds = h.getLevel().getEntitiesOfClass(de.modernarms.vehicle.SmokeScreenEntity.class, g.getBoundingBox().inflate(6));
            h.assertTrue(!clouds.isEmpty(), "a cloud has formed");
            skeleton.setTarget(villager);
            h.assertTrue(skeleton.getTarget() != villager, "cannot target through the smoke");
            h.assertTrue(villager.getHealth() >= villager.getMaxHealth(), "smoke does no damage"); // (the skeleton burns in the sun)
            h.assertTrue(new ItemStack(ModItems.SMOKE_GRENADE.get()).getItem() == g.getItem().getItem(), "flies as a smoke grenade");
            g.discard();
            clouds.forEach(e -> e.discard());
            skeleton.discard();
            villager.discard();
            h.succeed();
        });
    }

    /** The incendiary burns for a while and sets a zombie standing next to it on fire; far off, a villager stays cool. */
    @GameTest(template = RANGE, timeoutTicks = 100, batch = "incendiary")
    public static void incendiaryGrenadeSetsThoseNearbyAlight(GameTestHelper h) {
        Mob near = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 2, 6));
        Mob far = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(4, 2, 12));
        var g = grenade(h, de.modernarms.entity.GrenadeEntity.Kind.INCENDIARY, new Vec3(4.5, 2.0, 6.5), 5);
        h.runAtTickTime(40, () -> {
            h.assertTrue(g.isAlive() && g.smokingNow(), "still burning");
            h.assertTrue(near.isOnFire() && near.getHealth() < near.getMaxHealth(), "the pig next to it burns");
            h.assertTrue(!far.isOnFire(), "six blocks away nothing burns");
            h.assertTrue(new ItemStack(ModItems.INCENDIARY_GRENADE.get()).getItem() == g.getItem().getItem(), "flies as an incendiary");
            g.discard();
            near.discard();
            far.discard();
            h.succeed();
        });
    }

    /** The illumination grenade leaves a burning flare on the ground that lights the area around it. */
    @GameTest(template = RANGE, timeoutTicks = 60, batch = "illum")
    public static void illuminationGrenadeLightsTheArea(GameTestHelper h) {
        var g = grenade(h, de.modernarms.entity.GrenadeEntity.Kind.ILLUM, new Vec3(4.5, 2.0, 6.5), 5);
        h.runAtTickTime(30, () -> {
            h.assertTrue(!g.isAlive(), "the grenade is spent");
            var flares = h.getLevel().getEntitiesOfClass(de.modernarms.vehicle.IllumFlareEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(4, 2, 6))).inflate(3));
            h.assertTrue(flares.size() == 1 && flares.get(0).burning(), "a flare burns on the ground");
            h.assertTrue(!flares.get(0).lights().isEmpty(), "and lights up the area");
            flares.get(0).discard();
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 20)
    public static void grenadeThrowKeepsCookedFuse(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2.0, 2.5));
        p.moveTo(pos.x, pos.y, pos.z, 0f, 0f);
        ItemStack stack = new ItemStack(ModItems.FRAG_GRENADE.get(), 2);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
        ModItems.FRAG_GRENADE.get().releaseUsing(stack, h.getLevel(), p, 72000 - 10);
        var found = h.getLevel().getEntitiesOfClass(de.modernarms.entity.GrenadeEntity.class, p.getBoundingBox().inflate(4));
        h.assertValueEqual(found.size(), 1, "one grenade thrown");
        h.assertValueEqual(found.get(0).fuse(), 70, "fuse keeps burning from the pin pull");
        h.assertTrue(found.get(0).getDeltaMovement().length() > 0.5, "thrown with speed");
        h.assertValueEqual(stack.getCount(), 1, "one grenade used");
        found.forEach(net.minecraft.world.entity.Entity::discard);
        p.discard();
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 260)
    public static void mercenaryShootsTarget(GameTestHelper h) {
        var golem = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(4, 2, 12));
        var merc = h.spawn(de.modernarms.registry.ModEntities.MERCENARY.get(), new BlockPos(4, 2, 1));
        merc.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ModItems.GUNS.get("m4a1").get().createFull());
        merc.setGrenades(0);
        merc.setTarget(golem);
        float max = golem.getMaxHealth();
        h.succeedWhen(() -> {
            merc.setTarget(golem);
            h.assertTrue(golem.getHealth() < max - 3f, "mercenary should have hit the golem, health " + golem.getHealth());
        });
    }

    @GameTest(template = RANGE)
    public static void structureChestsContainArms(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("chests/simple_dungeon"));
        var table = server.reloadableRegistries().getLootTable(key);
        int ours = 0;
        for (int i = 0; i < 40; i++) {
            var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel())
                    .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, h.absoluteVec(new Vec3(1, 2, 1)))
                    .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
            for (ItemStack s : table.getRandomItems(params)) {
                if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals(ModernArms.MODID)) ours++;
            }
        }
        h.assertTrue(ours > 5, "dungeon chests should contain gun parts/ammo, found " + ours);
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void gunStatsJsonMatchesDefaults(GameTestHelper h) {
        var rm = h.getLevel().getServer().getResourceManager();
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.nio.file.Path export = h.getLevel().getServer().getServerDirectory().resolve("modernarms_guns_export");
        for (de.modernarms.gun.GunStats base : Guns.ALL.values()) {
            var loc = ModernArms.id(de.modernarms.gun.GunStatsManager.DIRECTORY + "/" + base.id() + ".json");
            boolean ok;
            try (var r = rm.openAsReader(loc)) {
                var json = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
                ok = de.modernarms.gun.GunStatsManager.apply(base, json).equals(base) && json.keySet().equals(
                        de.modernarms.gun.GunStatsManager.toJson(base).keySet());
            } catch (java.io.IOException e) {
                ok = false;
            }
            if (!ok) {
                bad.add(base.id());
                try {
                    java.nio.file.Files.createDirectories(export);
                    java.nio.file.Files.writeString(export.resolve(base.id() + ".json"), de.modernarms.gun.GunStatsManager.toJsonString(base) + "\n");
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        h.assertTrue(bad.isEmpty(), "gun stat files missing or outdated (fresh copies in " + export + "): " + bad);
        // the active stats equal the defaults when only the mod's own files are loaded
        h.assertTrue(ModItems.GUNS.get("ak47").get().stats().equals(Guns.AK47), "loaded stats equal code defaults");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void gunStatsDatapackOverride(GameTestHelper h) {
        var before = de.modernarms.gun.GunStatsManager.sources();
        try {
            var map = new java.util.HashMap<>(before);
            map.put("ak47", "{\"damage\": 12.5, \"fire_modes\": [\"semi\"], \"attachment_slots\": [\"optic\"], \"rpm\": 99999}");
            de.modernarms.gun.GunStatsManager.load(map);
            var st = ModItems.GUNS.get("ak47").get().stats();
            h.assertValueEqual(st.damage(), 12.5f, "damage overridden");
            h.assertValueEqual(st.fireModes(), java.util.List.of(de.modernarms.gun.FireMode.SEMI), "fire modes overridden");
            h.assertValueEqual(st.rpm(), 3000, "rpm clamped");
            h.assertValueEqual(st.magazine(), Guns.AK47.magazine(), "untouched field keeps default");
            h.assertFalse(de.modernarms.attachment.AttachmentType.SUPPRESSOR.fits(st), "slot list overridden");
        } finally {
            de.modernarms.gun.GunStatsManager.load(before);
        }
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void gunsmithVillagerHasPoiAndTrades(GameTestHelper h) {
        var state = de.modernarms.registry.ModBlocks.GUNSMITH_TABLE.get().defaultBlockState();
        var poi = net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(state);
        h.assertTrue(poi.isPresent() && poi.get().is(de.modernarms.registry.ModVillagers.GUNSMITH_POI_KEY), "gunsmith table is the gunsmith job site");
        var v = h.spawn(net.minecraft.world.entity.EntityType.VILLAGER, 4, 2, 6);
        v.setVillagerData(v.getVillagerData().setProfession(de.modernarms.registry.ModVillagers.GUNSMITH.get()).setLevel(1));
        var offers = v.getOffers();
        h.assertTrue(offers.size() >= 2, "novice gunsmith has trades: " + offers.size());
        var listings = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(de.modernarms.registry.ModVillagers.GUNSMITH.get());
        h.assertTrue(listings != null && listings.size() == 5, "five trade levels registered");
        boolean ammo = java.util.Arrays.stream(listings.get(1)).map(l -> l.getOffer(v, v.getRandom()))
                .anyMatch(o -> o != null && o.getResult().getItem() instanceof de.modernarms.item.AmmoItem);
        h.assertTrue(ammo, "novice gunsmith sells ammunition");
        boolean blueprint = java.util.Arrays.stream(listings.get(5)).map(l -> l.getOffer(v, v.getRandom()))
                .anyMatch(o -> o != null && o.getResult().getItem() instanceof de.modernarms.item.BlueprintItem);
        h.assertTrue(blueprint, "master gunsmith sells blueprints");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 100, batch = "structures")
    public static void militaryStructuresPlaceWithGarrisonAndLoot(GameTestHelper h) {
        // the structures go up high and off to the side: keep those chunks loaded so the guards are really there
        BlockPos base = h.absolutePos(BlockPos.ZERO).above(120);
        java.util.List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        for (int x = (base.getX() >> 4) - 1; x <= ((base.getX() + 64 + 48) >> 4) + 1; x++)
            for (int z = (base.getZ() >> 4) - 1; z <= ((base.getZ() + 48) >> 4) + 1; z++) {
                h.getLevel().setChunkForced(x, z, true);
                forced.add(new net.minecraft.world.level.ChunkPos(x, z));
            }
        h.runAfterDelay(3, () -> {
            try {
                placeStructures(h);
            } finally {
                for (var c : forced) h.getLevel().setChunkForced(c.x, c.z, false);
            }
        });
    }

    private static void placeStructures(GameTestHelper h) {
        var level = h.getLevel();
        var reg = level.registryAccess();
        var structures = reg.registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        var pools = reg.registryOrThrow(net.minecraft.core.registries.Registries.TEMPLATE_POOL);
        String[] names = {"mercenary_camp", "checkpoint", "bunker"};
        BlockPos origin = h.absolutePos(BlockPos.ZERO).above(120);
        for (int i = 0; i < names.length; i++) {
            var id = de.modernarms.ModernArms.id(names[i]);
            h.assertTrue(structures.containsKey(id), "worldgen structure registered: " + id);
            var pool = pools.get(de.modernarms.ModernArms.id(names[i] + "/start"));
            h.assertTrue(pool != null, "start pool for " + id);
            var element = pool.getRandomTemplate(level.getRandom());
            if (names[i].equals("bunker")) {
                h.assertTrue(element instanceof de.modernarms.world.SunkenPoolElement && element.getGroundLevelDelta() == 6,
                        "bunker basement stays below ground");
            }
            var template = level.getStructureManager().get(id).orElse(null);
            h.assertTrue(template != null, "template exists: " + id);
            BlockPos pos = origin.offset(i * 32, 0, 0);
            var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setFinalizeEntities(true);
            template.placeInWorld(level, pos, pos, settings, level.getRandom(), 2);
            var box = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(pos, pos.offset(template.getSize()));
            var mercs = level.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, box);
            h.assertValueEqual(mercs.size(), 4, names[i] + " garrison");
            for (var m : mercs) {
                h.assertTrue(m.gun() != null && m.isPersistenceRequired(), names[i] + " guard is armed and stays");
                m.discard();
            }
            int loot = 0;
            for (BlockPos b : BlockPos.betweenClosed(pos, pos.offset(template.getSize()).offset(-1, -1, -1))) {
                if (level.getBlockEntity(b) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c
                        && c.getLootTable() != null) loot++;
            }
            h.assertTrue(loot >= 2, names[i] + " has loot containers: " + loot);
        }
        // the bunker ladder reaches from the armory into the pillbox
        BlockPos bunker = origin.offset(64, 0, 0);
        for (int y = 1; y <= 5; y++) {
            h.assertTrue(level.getBlockState(bunker.offset(5, y, 5)).is(net.minecraft.world.level.block.Blocks.LADDER), "ladder at y " + y);
        }
        h.succeed();
    }

    private static float damageTaken(GameTestHelper h, int x, net.minecraft.world.item.Item chest, net.minecraft.world.item.Item head,
                                     net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> type, boolean ap) {
        var z = h.spawn(EntityType.HUSK, x, 2, 2);
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) z.setItemSlot(slot, ItemStack.EMPTY);
        if (chest != null) z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(chest));
        if (head != null) z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(head));
        var holder = h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(type);
        float before = z.getHealth();
        z.hurt(new de.modernarms.entity.BulletDamageSource(holder, null, null, 0f, ap), 10f);
        float taken = before - z.getHealth();
        z.discard();
        return taken;
    }

    @GameTest(template = RANGE)
    public static void ballisticGearStopsBullets(GameTestHelper h) {
        var B = de.modernarms.entity.ModDamageTypes.BULLET;
        var HS = de.modernarms.entity.ModDamageTypes.HEADSHOT;
        float iron = damageTaken(h, 1, Items.IRON_CHESTPLATE, null, B, false);
        float carrier = damageTaken(h, 2, ModItems.PLATE_CARRIER.get(), null, B, false);
        float carrierAp = damageTaken(h, 3, ModItems.PLATE_CARRIER.get(), null, B, true);
        h.assertTrue(carrier < iron * 0.7f, "plate carrier stops far more than an iron chestplate: " + carrier + " vs " + iron);
        h.assertTrue(carrierAp > carrier * 1.2f, "AP rounds get through the plates more: " + carrierAp + " vs " + carrier);
        float bare = damageTaken(h, 4, null, null, HS, false);
        float helmet = damageTaken(h, 5, null, ModItems.BALLISTIC_HELMET.get(), HS, false);
        h.assertTrue(helmet < bare * 0.55f, "helmet stops half of a headshot: " + helmet + " vs " + bare);
        float helmetBody = damageTaken(h, 6, null, ModItems.BALLISTIC_HELMET.get(), B, false);
        h.assertTrue(helmetBody > bare * 0.85f, "a helmet does not protect against body hits: " + helmetBody);
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void bleedingHurtsAndBandageStopsIt(GameTestHelper h) {
        var z = h.spawn(EntityType.HUSK, 3, 2, 3);
        z.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        float hp = z.getHealth();
        de.modernarms.registry.ModGear.BLEEDING.get().applyEffectTick(z, 0);
        h.assertValueEqual(z.getHealth(), hp - 1f, "bleeding ignores armour");
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.setHealth(8f);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(de.modernarms.registry.ModGear.BLEEDING, 200));
        h.assertTrue(ModItems.BANDAGE.get().needsTreatment(p, false), "a bleeding player can bandage");
        ModItems.BANDAGE.get().treat(p);
        h.assertFalse(p.hasEffect(de.modernarms.registry.ModGear.BLEEDING), "bandage stops the bleeding");
        h.assertValueEqual(p.getHealth(), 12f, "bandage heals two hearts");
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 200));
        ModItems.MEDKIT.get().treat(p);
        h.assertFalse(p.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "medkit cures poison");
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "medkit gives regeneration");
        p.setHealth(p.getMaxHealth());
        h.assertFalse(de.modernarms.gear.MedicalItem.needsTreatment(p, true), "a healthy player does not waste a medkit");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void reloadingPressTurnsBrassIntoRounds(GameTestHelper h) {
        BlockPos rel = new BlockPos(3, 2, 3);
        h.setBlock(rel, de.modernarms.registry.ModBlocks.RELOADING_PRESS.get());
        BlockPos pos = h.absolutePos(rel);
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack cases = new ItemStack(ModItems.CASINGS.get(Caliber.C9X19).get(), 30);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, cases);
        p.getInventory().add(new ItemStack(Items.GUNPOWDER, 2));
        p.getInventory().add(new ItemStack(Items.IRON_NUGGET, 2));
        int n = de.modernarms.reload.ReloadingPressBlock.press(p, cases, Caliber.C9X19, h.getLevel(), pos);
        h.assertValueEqual(n, 24, "one batch of 9 mm");
        h.assertValueEqual(cases.getCount(), 6, "cases used up");
        h.assertValueEqual(p.getInventory().countItem(ModItems.AMMO.get(Caliber.C9X19).get()), 24, "rounds in the inventory");
        h.assertValueEqual(p.getInventory().countItem(Items.GUNPOWDER), 1, "one gunpowder per batch");
        n = de.modernarms.reload.ReloadingPressBlock.press(p, cases, Caliber.C9X19, h.getLevel(), pos);
        h.assertValueEqual(n, 6, "the rest of the cases");
        h.assertValueEqual(p.getInventory().countItem(Items.IRON_NUGGET), 0, "a part batch still takes a nugget");
        // no powder left: nothing happens
        ItemStack rifle = new ItemStack(ModItems.CASINGS.get(Caliber.C556).get(), 10);
        n = de.modernarms.reload.ReloadingPressBlock.press(p, rifle, Caliber.C556, h.getLevel(), pos);
        h.assertValueEqual(n, 0, "no gunpowder, no rounds");
        h.assertValueEqual(rifle.getCount(), 10, "cases kept");
        h.assertTrue(de.modernarms.reload.Reloading.batch(Caliber.PG7) == null && ModItems.CASINGS.get(Caliber.PG7) == null,
                "rockets leave no case");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void spentCasesPileUpAtTheShootersFeet(GameTestHelper h) {
        var shooter = h.spawnWithNoFreeWill(EntityType.ZOMBIE, 3, 2, 3);
        Vec3 at = shooter.position().add(0.5, 1.2, 0);
        for (int i = 0; i < 5; i++)
            de.modernarms.reload.Reloading.eject(h.getLevel(), shooter, Caliber.C762X39, at, new Vec3(0.1, 0.1, 0), 1f);
        var piles = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, shooter.getBoundingBox().inflate(4));
        h.assertValueEqual(piles.size(), 1, "one heap of brass");
        h.assertValueEqual(piles.get(0).getItem().getCount(), 5, "five cases in it");
        h.assertTrue(piles.get(0).getItem().is(ModItems.CASINGS.get(Caliber.C762X39).get()), "the shooter's caliber");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void advancementsLoad(GameTestHelper h) {
        var adv = h.getLevel().getServer().getAdvancements();
        String[] ids = {"root", "gunsmith_table", "first_gun", "blueprint", "assault_rifle", "heavy_hitter", "first_kill", "headshot",
                "long_shot", "mercenary", "outpost", "all_outposts", "protected", "medic", "gunsmith_trade"};
        for (String id : ids) {
            var a = adv.get(de.modernarms.ModernArms.id(id));
            h.assertTrue(a != null && a.value().display().isPresent(), "advancement loaded: " + id);
        }
        h.assertValueEqual(adv.tree().get(de.modernarms.ModernArms.id("long_shot")).root().holder().id(), de.modernarms.ModernArms.id("root"), "tree root");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 80)
    public static void barbedWireSlowsAndCuts(GameTestHelper h) {
        h.setBlock(4, 2, 6, de.modernarms.registry.ModBlocks.BARBED_WIRE.get());
        var z = h.spawn(EntityType.HUSK, 4.5f, 2, 6.5f);
        float hp = z.getHealth();
        var type = de.modernarms.registry.ModBlocks.BARBED_WIRE.get().getBlockPathType(
                de.modernarms.registry.ModBlocks.BARBED_WIRE.get().defaultBlockState(), h.getLevel(), h.absolutePos(new BlockPos(4, 2, 6)), z);
        h.assertValueEqual(type, net.minecraft.world.level.pathfinder.PathType.DAMAGE_OTHER, "mobs avoid barbed wire");
        h.runAfterDelay(45, () -> {
            h.assertTrue(z.getHealth() < hp, "wire hurts: " + z.getHealth());
            h.succeed();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 120)
    public static void claymoreFiresForwardOnlyAtEnemies(GameTestHelper h) {
        var owner = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var north = de.modernarms.registry.ModBlocks.CLAYMORE.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.NORTH);
        BlockPos mine = new BlockPos(4, 2, 9);
        h.setBlock(mine, north);
        ((de.modernarms.block.ClaymoreBlockEntity) h.getBlockEntity(mine)).setOwner(owner.getUUID());
        // the owner standing in front and a zombie behind do not set it off
        owner.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 6.5)));
        h.getLevel().addFreshEntity(owner);
        var behind = h.spawn(EntityType.HUSK, 4.5f, 2, 11.5f);
        behind.setNoAi(true);
        h.runAfterDelay(75, () -> {
            h.assertBlockPresent(de.modernarms.registry.ModBlocks.CLAYMORE.get(), mine);
            owner.discard();
            var front = h.spawn(EntityType.HUSK, 4.5f, 2, 5.5f);
            front.setNoAi(true);
            float hp = front.getHealth();
            h.runAfterDelay(15, () -> {
                h.assertBlockNotPresent(de.modernarms.registry.ModBlocks.CLAYMORE.get(), mine);
                h.assertTrue(!front.isAlive() || front.getHealth() < hp - 6, "zombie in front is shredded: " + front.getHealth());
                h.assertTrue(behind.getHealth() > behind.getMaxHealth() - 8, "zombie behind is mostly spared: " + behind.getHealth());
                h.succeed();
            });
        });
    }

    private static de.modernarms.entity.MercenaryEntity merc(GameTestHelper h, de.modernarms.entity.MercenaryRole role, int x, int z) {
        var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(h.getLevel());
        var pos = h.absolutePos(new BlockPos(x, 2, z));
        m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        m.setRole(role);
        m.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.EVENT, null);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    @GameTest(template = RANGE)
    public static void mercenaryRolesHaveTheirKit(GameTestHelper h) {
        var R = de.modernarms.entity.MercenaryRole.class;
        var sniper = merc(h, de.modernarms.entity.MercenaryRole.SNIPER, 1, 2);
        h.assertTrue(de.modernarms.entity.MercenaryRole.SNIPER.guns.contains(sniper.gun().id()), "sniper carries a marksman rifle: " + sniper.gun().id());
        var heavy = merc(h, de.modernarms.entity.MercenaryRole.HEAVY, 3, 2);
        h.assertTrue(de.modernarms.entity.MercenaryRole.HEAVY.guns.contains(heavy.gun().id()), "heavy carries a machine gun");
        h.assertTrue(heavy.getMaxHealth() > 30 && heavy.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModItems.PLATE_CARRIER.get())
                && heavy.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(ModItems.BALLISTIC_HELMET.get()), "heavy is armoured");
        var medic = merc(h, de.modernarms.entity.MercenaryRole.MEDIC, 5, 2);
        h.assertValueEqual(medic.bandages(), 3, "medic carries bandages");
        var officer = merc(h, de.modernarms.entity.MercenaryRole.OFFICER, 7, 2);
        h.assertTrue(officer.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), "officer wears a beret, no helmet");
        var tag = new net.minecraft.nbt.CompoundTag();
        officer.saveWithoutId(tag);
        var copy = de.modernarms.registry.ModEntities.MERCENARY.get().create(h.getLevel());
        copy.load(tag);
        h.assertValueEqual(copy.role(), de.modernarms.entity.MercenaryRole.OFFICER, "role is saved");
        for (var m : new de.modernarms.entity.MercenaryEntity[]{sniper, heavy, medic, officer}) m.discard();
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void medicBandagesWoundedSquadMate(GameTestHelper h) {
        var medic = merc(h, de.modernarms.entity.MercenaryRole.MEDIC, 2, 2);
        var hurt = merc(h, de.modernarms.entity.MercenaryRole.RIFLEMAN, 6, 9);
        hurt.setNoAi(true);
        hurt.setHealth(4f);
        h.succeedWhen(() -> {
            h.assertTrue(hurt.getHealth() >= 14f, "patient bandaged: " + hurt.getHealth());
            h.assertTrue(medic.bandages() < 3, "bandage used");
            medic.discard();
            hurt.discard();
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 100, batch = "raid")
    public static void raidSquadAttacksAndDefendersAreRewarded(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(4, 2, 6));
        var player = h.makeMockServerPlayerInLevel();
        player.moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        // the squad gathers 36-48 blocks out: keep that ring loaded, whichever way the test grid lies
        var cc = new net.minecraft.world.level.ChunkPos(center);
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) level.setChunkForced(cc.x + dx, cc.z + dz, true);
        h.runAfterDelay(2, () -> raidStarted(h, level, center, player, cc));
    }

    private static void raidStarted(GameTestHelper h, net.minecraft.server.level.ServerLevel level, BlockPos center,
                                    net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.ChunkPos cc) {
        var raid = de.modernarms.entity.MercenaryRaids.start(level, center);
        h.assertTrue(raid.total >= 4, "squad size " + raid.total);
        java.util.Set<de.modernarms.entity.MercenaryRole> roles = new java.util.HashSet<>();
        for (var id : raid.members) {
            var m = (de.modernarms.entity.MercenaryEntity) level.getEntity(id);
            roles.add(m.role());
            h.assertTrue(center.equals(m.raidCenter()) && m.isPersistenceRequired(), "raider heads for the village");
        }
        h.assertTrue(roles.contains(de.modernarms.entity.MercenaryRole.OFFICER) && roles.contains(de.modernarms.entity.MercenaryRole.HEAVY), "led by an officer, with a machine gunner");
        h.assertTrue(raid.bar.getPlayers().contains(player), "defender sees the raid bar");
        h.runAfterDelay(5, () -> {
            for (var id : raid.members) level.getEntity(id).kill();
        });
        h.succeedWhen(() -> {
            h.assertTrue(raid.finished && raid.won, "raid won");
            h.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE), "hero of the village");
            player.discard();
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) level.setChunkForced(cc.x + dx, cc.z + dz, false);
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 120)
    public static void supplyDropLandsAsSmokingLootCrate(GameTestHelper h) {
        var level = h.getLevel();
        var drop = de.modernarms.registry.ModEntities.SUPPLY_DROP.get().create(level);
        var start = h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 5.5, 6.5));
        drop.moveTo(start.x, start.y, start.z);
        level.addFreshEntity(drop);
        h.succeedWhen(() -> {
            BlockPos landing = null;
            for (BlockPos b : BlockPos.betweenClosed(new BlockPos(2, 2, 4), new BlockPos(6, 3, 8))) {
                if (h.getBlockState(b).is(de.modernarms.registry.ModBlocks.SUPPLY_CRATE.get())) landing = b.immutable();
            }
            h.assertTrue(landing != null, "crate landed; drop at " + drop.position() + " alive " + drop.isAlive() + " origin " + h.absolutePos(BlockPos.ZERO));
            var be = (de.modernarms.supply.SupplyCrateBlockEntity) h.getBlockEntity(landing);
            h.assertTrue(be.getLootTable() != null || !be.isEmpty(), "crate has supply loot");
            h.assertTrue(be.smoke() > 0, "crate puts out signal smoke");
            h.assertFalse(drop.isAlive(), "parachute entity gone");
        });
    }
}
