package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.ShellEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The second generation of ground vehicles: MRAP, scout car, wheeled assault gun, anti-aircraft tank. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class GroundVehicleGameTests {
    private static final String RANGE = "range";

    private static VehicleEntity spawn(GameTestHelper h, VehicleType type, Vec3 rel, float yaw) {
        VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        v.moveTo(p.x, p.y, p.z, yaw, 0f);
        v.initNew();
        h.getLevel().addFreshEntity(v);
        return v;
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static <T extends Mob> T still(GameTestHelper h, EntityType<T> type, Vec3 rel) {
        T m = type.create(h.getLevel());
        Vec3 p = h.absoluteVec(rel);
        m.moveTo(p.x, p.y, p.z, 0f, 0f);
        m.setNoAi(true);
        m.setPersistenceRequired();
        h.getLevel().addFreshEntity(m);
        return m;
    }

    @GameTest(template = RANGE)
    public static void newVehiclesCraftAndCarryTheirKit(GameTestHelper h) {
        var level = h.getLevel();
        for (VehicleType t : new VehicleType[]{VehicleType.MRAP, VehicleType.FENNEK, VehicleType.STRYKER_MGS, VehicleType.GEPARD}) {
            var r = level.getRecipeManager().byKey(ModernArms.id(t.id));
            h.assertTrue(r.isPresent() && r.get().value().getResultItem(level.registryAccess()).is(ModItems.VEHICLES.get(t).get()),
                    t.id + " recipe");
        }
        ServerPlayer p = player(h);
        VehicleEntity jeep = spawn(h, VehicleType.JEEP, new Vec3(2.5, 2, 3.5), 0f);
        VehicleEntity mrap = spawn(h, VehicleType.MRAP, new Vec3(2.5, 2, 3.5), 0f);
        VehicleEntity stryker = spawn(h, VehicleType.STRYKER_MGS, new Vec3(6.5, 2, 3.5), 0f);
        VehicleEntity tank = spawn(h, VehicleType.TANK, new Vec3(6.5, 2, 3.5), 0f);
        // the V-hull takes blasts far better than the jeep and keeps rifle rounds out
        h.assertTrue(mrap.explosionFactor() < jeep.explosionFactor() * 0.5f, "MRAP blast resistance");
        h.assertTrue(mrap.bulletFactor(0.3f) == 0f && mrap.bulletFactor(0.9f) > 0f, "MRAP stops rifles, not a .50");
        h.assertTrue(mrap.weapons().contains(VehicleWeapon.HMG) && mrap.weapons().contains(VehicleWeapon.GL40), "MRAP weapon station");
        // the wheeled gun: the tank's rounds, less armour, more speed
        h.assertTrue(stryker.weapons().contains(VehicleWeapon.CANNON_AP) && stryker.weapons().contains(VehicleWeapon.CANNON_HE), "105 mm rounds");
        h.assertTrue(stryker.armorClass() < tank.armorClass() && stryker.maxSpeed() > tank.maxSpeed(), "Stryker vs tank");
        // kits that fit several vehicles
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VehicleUpgrade.MRAP_SEARCHLIGHT.item()));
        mrap.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(mrap.hasLight(), "searchlight on the MRAP");
        float hp = stryker.maxHealth();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VehicleUpgrade.STRYKER_SLAT.item()));
        stryker.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(stryker.has(VehicleUpgrade.STRYKER_SLAT) && stryker.maxHealth() > hp, "slat cage on the Stryker");
        h.succeed();
    }

    @GameTest(template = RANGE, timeoutTicks = 60)
    public static void flakBurstsBesideFlyingTargets(GameTestHelper h) {
        var blaze = still(h, EntityType.BLAZE, new Vec3(4.5, 5, 8.5));
        var cow = still(h, EntityType.COW, new Vec3(4.5, 2, 6.5));
        h.assertTrue(ShellEntity.airTarget(blaze) && !ShellEntity.airTarget(cow), "what the fuze reacts to");
        VehicleEntity heli = spawn(h, VehicleType.HELICOPTER, new Vec3(1.5, 2, 2.5), 0f);
        h.assertFalse(ShellEntity.airTarget(heli), "a helicopter on the ground is no air target");
        // a round passing the blaze two blocks to the side bursts next to it (it would never touch it)
        ServerPlayer gunner = player(h);
        Vec3 from = h.absoluteVec(new Vec3(6.6, 5.4, 1.5));
        h.getLevel().addFreshEntity(new ShellEntity(h.getLevel(), gunner, ShellEntity.Kind.FLAK_35, from, new Vec3(0, 0, VehicleWeapon.FLAK.velocity)));
        h.succeedWhen(() -> {
            h.assertTrue(blaze.getHealth() < blaze.getMaxHealth(), "the blaze caught the burst");
            h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "nothing on the ground got hurt");
        });
    }

    @GameTest(template = RANGE, timeoutTicks = 80)
    public static void radarAndMastLightUpContacts(GameTestHelper h) {
        ServerPlayer p = player(h);
        VehicleEntity gepard = spawn(h, VehicleType.GEPARD, new Vec3(2.5, 2, 3.5), 0f);
        VehicleEntity fennek = spawn(h, VehicleType.FENNEK, new Vec3(6.5, 2, 3.5), 0f);
        var blaze = still(h, EntityType.BLAZE, new Vec3(4.5, 7, 9.5));
        var seen = still(h, EntityType.HUSK, new Vec3(6.5, 2, 9.5));
        // a husk boxed in obsidian: the mast's camera cannot see it
        BlockPos c = new BlockPos(1, 2, 9);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dy = 0; dy <= 2; dy++)
                    if (dx != 0 || dz != 0 || dy == 2) h.setBlock(c.offset(dx, dy, dz), Blocks.OBSIDIAN);
        var hidden = still(h, EntityType.HUSK, new Vec3(1.5, 2, 9.5));
        gepard.ability(p, true);
        fennek.ability(p, true);
        h.assertTrue(gepard.sensorOn() && fennek.sensorOn(), "sensors switched on");
        h.succeedWhen(() -> {
            h.assertTrue(blaze.hasEffect(MobEffects.GLOWING), "radar picks up the blaze");
            h.assertTrue(seen.hasEffect(MobEffects.GLOWING), "mast camera sees the husk in the open");
            h.assertTrue(gepard.contacts() >= 1 && fennek.contacts() >= 1, "contacts counted");
            h.assertFalse(hidden.hasEffect(MobEffects.GLOWING), "nothing through solid walls");
        });
    }
}
