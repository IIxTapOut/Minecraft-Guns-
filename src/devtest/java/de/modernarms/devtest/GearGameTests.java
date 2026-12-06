package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.gear.Gear;
import de.modernarms.gear.GearEvents;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.menu.BackpackMenu;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Gear: goggles, pouches, ghillie suit, backpack and binoculars. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class GearGameTests {
    private static final String RANGE = "range";

    @GameTest(template = RANGE)
    public static void gearMountsOnHelmetAndCarrier(GameTestHelper h) {
        var r = new de.modernarms.recipe.GearMountRecipe(CraftingBookCategory.EQUIPMENT);
        var reg = h.getLevel().registryAccess();
        ItemStack helmet = new ItemStack(ModItems.BALLISTIC_HELMET.get()), carrier = new ItemStack(ModItems.PLATE_CARRIER.get()),
                nvg = new ItemStack(ModItems.NIGHT_VISION_GOGGLES.get()), pouches = new ItemStack(ModItems.AMMO_POUCHES.get());
        var hn = CraftingInput.of(2, 1, List.of(helmet, nvg));
        h.assertTrue(r.matches(hn, h.getLevel()), "helmet + goggles");
        ItemStack mounted = r.assemble(hn, reg);
        h.assertTrue(mounted.is(helmet.getItem()) && (Gear.bits(mounted) & Gear.NVG) != 0, "goggles on the helmet");
        var twice = CraftingInput.of(2, 1, List.of(mounted, nvg.copy()));
        h.assertFalse(r.matches(twice, h.getLevel()), "no second pair");
        var cp = CraftingInput.of(2, 1, List.of(pouches, carrier));
        h.assertTrue(r.matches(cp, h.getLevel()) && (Gear.bits(r.assemble(cp, reg)) & Gear.POUCHES) != 0, "pouches on the carrier");
        h.assertFalse(r.matches(CraftingInput.of(2, 1, List.of(helmet, pouches)), h.getLevel()), "no pouches on a helmet");
        h.assertFalse(r.matches(CraftingInput.of(2, 1, List.of(carrier, nvg)), h.getLevel()), "no goggles on a carrier");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void pouchesSpeedUpReloads(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        h.assertTrue(GunServerHandler.pouched(p, 40) == 40, "no pouches");
        ItemStack carrier = new ItemStack(ModItems.PLATE_CARRIER.get());
        p.setItemSlot(EquipmentSlot.CHEST, carrier);
        h.assertTrue(GunServerHandler.pouched(p, 40) == 40, "bare carrier");
        Gear.setBits(carrier, Gear.POUCHES);
        h.assertTrue(GunServerHandler.pouched(p, 40) == 32, "pouched reload is " + GunServerHandler.pouched(p, 40));
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void ghillieSuitHidesTheWearer(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.moveTo(h.absoluteVec(new Vec3(1.5, 1, 1.5)));
        Mob zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 1, 1));
        double open = p.getVisibilityPercent(zombie);
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.GHILLIE_SUIT.get()));
        double hidden = p.getVisibilityPercent(zombie);
        h.assertTrue(hidden <= open * 0.5, "ghillie " + hidden + " vs open " + open);
        Gear.fired(p);
        h.assertTrue(p.getVisibilityPercent(zombie) == open, "a shot gives the sniper away");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void nightVisionTogglesTheEffect(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        GearEvents.toggleNvg(p);
        h.assertFalse(p.hasEffect(MobEffects.NIGHT_VISION), "nothing worn");
        ItemStack helmet = new ItemStack(ModItems.BALLISTIC_HELMET.get());
        Gear.setBits(helmet, Gear.NVG);
        p.setItemSlot(EquipmentSlot.HEAD, helmet);
        GearEvents.toggleNvg(p);
        h.assertTrue(Gear.nvgOn(p) && p.hasEffect(MobEffects.NIGHT_VISION), "goggles down");
        GearEvents.toggleNvg(p);
        h.assertTrue(!Gear.nvgOn(p) && !p.hasEffect(MobEffects.NIGHT_VISION), "goggles up");
        // a potion's night vision stays
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.NIGHT_VISION, 3600));
        GearEvents.toggleNvg(p);
        GearEvents.toggleNvg(p);
        h.assertTrue(p.hasEffect(MobEffects.NIGHT_VISION), "potion effect kept");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void backpackStoresItems(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        ItemStack pack = new ItemStack(ModItems.BACKPACK.get());
        p.getInventory().setItem(0, pack);
        var menu = new BackpackMenu(1, p.getInventory(), pack, 0);
        menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT, 12));
        var stored = pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        h.assertTrue(stored.nonEmptyStream().anyMatch(s -> s.is(Items.IRON_INGOT) && s.getCount() == 12), "ingots stored in the pack");
        h.assertFalse(menu.getSlot(1).mayPlace(new ItemStack(ModItems.BACKPACK.get())), "no backpack in a backpack");
        h.assertFalse(menu.getSlot(1).mayPlace(new ItemStack(Items.SHULKER_BOX)), "no shulker in a backpack");
        // the open pack itself (hotbar slot 0 = menu slot 27 + 27) cannot be taken
        h.assertFalse(menu.getSlot(BackpackMenu.SIZE + 27).mayPickup(p), "open backpack locked");
        h.assertTrue(Gear.carriesBackpack(p), "worn on the back");
        // reopened: still there
        var again = new BackpackMenu(2, p.getInventory(), pack, 0);
        h.assertTrue(again.getSlot(0).getItem().is(Items.IRON_INGOT), "contents survive reopening");
        h.succeed();
    }

    @GameTest(template = RANGE)
    public static void binocularsMarkTheTarget(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 eyeAt = h.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(eyeAt.x, eyeAt.y, eyeAt.z, 0f, 0f);
        Mob pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 1, 4));
        pig.setNoGravity(true);
        Vec3 d = pig.getEyePosition().subtract(p.getEyePosition());
        p.setYRot((float) (Math.toDegrees(Math.atan2(-d.x, d.z))));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        GearEvents.mark(p);
        h.assertFalse(pig.hasEffect(MobEffects.GLOWING), "only through the binoculars");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BINOCULARS.get()));
        p.startUsingItem(InteractionHand.MAIN_HAND);
        GearEvents.mark(p);
        h.assertTrue(pig.hasEffect(MobEffects.GLOWING), "pig marked; using " + de.modernarms.gear.BinocularsItem.using(p)
                + " mark " + p.getPersistentData().get(GearEvents.MARK_TAG) + " pig " + pig.position() + " eye " + p.getEyePosition());
        h.assertTrue(p.getPersistentData().contains(GearEvents.MARK_TAG), "mark remembered");
        h.succeed();
    }
}
