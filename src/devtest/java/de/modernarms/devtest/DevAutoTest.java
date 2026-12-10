package de.modernarms.devtest;

import com.mojang.blaze3d.platform.InputConstants;
import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.item.GunItem;
import de.modernarms.registry.ModBlocks;
import net.minecraft.world.level.block.state.BlockState;
import de.modernarms.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Development-only automated visual/functional test. Enabled with -Dmodernarms.autotest=true.
 * Creates a flat creative world, equips guns, takes screenshots (hip, ADS, third person,
 * attachments, inventory) and runs a firing test against mobs, then quits.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class DevAutoTest {
    private static final Logger LOG = LoggerFactory.getLogger("ModernArmsAutoTest");
    private static final boolean ENABLED = Boolean.getBoolean("modernarms.autotest");
    private static final String ONLY = System.getProperty("modernarms.autotest.only", "");
    /** Only the first person arm / reload animation scenes (-Parms=true). */
    private static final boolean ARMS = Boolean.getBoolean("modernarms.autotest.arms");
    private static final String SCENE = System.getProperty("modernarms.autotest.scene", "");
    /** Scenes in a generated world (structures) instead of the flat test world. */
    private static final boolean NORMAL_WORLD = SCENE.equals("structures") || SCENE.equals("base") || SCENE.startsWith("fob")
            || SCENE.equals("depth") || SCENE.equals("ruins") || SCENE.equals("nations");
    private static boolean worldCreated;
    private static int inWorldTicks;
    private static final List<Step> steps = new ArrayList<>();
    private static int stepIndex, wait;

    record Step(int delay, Consumer<Minecraft> action) {}

    private static void step(int delay, Consumer<Minecraft> a) {
        steps.add(new Step(delay, a));
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> a) {
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        server.execute(() -> a.accept(server.getPlayerList().getPlayer(uuid)));
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "ma_" + name + ".png", mc.getMainRenderTarget(), c -> LOG.info("screenshot {}", name));
    }

    private static void key(KeyMapping k, boolean down) {
        KeyMapping.set(k.getKey(), down);
    }

    private static ItemStack gun(String id, AttachmentType... atts) {
        GunItem item = ModItems.GUNS.get(id).get();
        ItemStack s = item.createFull();
        GunData d = GunHelper.data(s);
        for (AttachmentType a : atts) d = d.withAttachment(a);
        d = d.withAmmo(GunHelper.capacity(item.stats(), d));
        GunHelper.setData(s, d);
        return s;
    }

    private static void select(Minecraft mc, int slot) {
        mc.player.getInventory().selected = slot;
        server(mc, sp -> sp.getInventory().selected = slot);
    }

    /** Freezes the client reload animation at progress p (after `ticks` more client ticks). */
    private static void reloadAt(int total, float p, int ticks) {
        de.modernarms.client.ClientGunState.reloadTotal = total;
        de.modernarms.client.ClientGunState.reloadLeft = p <= 0f ? 0 : Math.max(1, Math.round((1f - p) * total) + ticks);
    }

    private static void armScenes() {
        // side view of the models in item frames (checks grip / magazine angles)
        String[] framed = {"glock_17", "desert_eagle", "mp5", "ak47", "m4a1", "aug", "m249", "svd"};
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int x = -4; x <= 4; x++)
                for (int y = -60; y <= -58; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, -6), Blocks.WHITE_CONCRETE.defaultBlockState());
            for (int i = 0; i < framed.length; i++) {
                BlockPos pos = new BlockPos(-3 + (i % 4) * 2, i < 4 ? -58 : -59, -5);
                var frame = new net.minecraft.world.entity.decoration.ItemFrame(lvl, pos, net.minecraft.core.Direction.SOUTH);
                frame.setItem(gun(framed[i]), false);
                lvl.addFreshEntity(frame);
            }
            sp.teleportTo(lvl, 0.5, -60, -1.2, 180f, 18f);
        }));
        step(25, mc -> shot(mc, "frames_side"));
        step(5, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 0.5, -60, 0.5, 0f, 4f)));
        step(10, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(4f);
        });
        String[][] guns = {{"m4a1", "50"}, {"glock_17", "36"}, {"ak47", "52"}, {"remington_870", "12"}, {"m249", "100"},
                {"p90", "50"}, {"m24", "60"}};
        float[] phases = {0.08f, 0.25f, 0.45f, 0.75f, 0.92f};
        for (String[] g : guns) {
            String id = g[0];
            int total = Integer.parseInt(g[1]);
            step(5, mc -> server(mc, sp -> sp.getInventory().setItem(8, gun(id))));
            step(3, mc -> select(mc, 8));
            step(20, mc -> shot(mc, "arms_hip_" + id));
            step(2, mc -> key(mc.options.keyUse, true));
            step(25, mc -> shot(mc, "arms_ads_" + id));
            step(2, mc -> key(mc.options.keyUse, false));
            step(15, mc -> {});
            for (float ph : phases) {
                if (id.equals("remington_870") && ph > 0.5f) continue;
                step(1, mc -> reloadAt(total, ph, 3));
                step(3, mc -> shot(mc, "arms_reload_" + id + "_" + Math.round(ph * 100)));
            }
            step(1, mc -> reloadAt(total, 0f, 0));
        }
        // arms mode: always visible while aiming (default hides them while aiming)
        step(5, mc -> server(mc, sp -> sp.getInventory().setItem(8, gun("m4a1", AttachmentType.RED_DOT))));
        step(5, mc -> de.modernarms.ClientConfig.ARMS_MODE.set(de.modernarms.ClientConfig.ArmsMode.ALWAYS));
        step(2, mc -> key(mc.options.keyUse, true));
        step(25, mc -> shot(mc, "arms_ads_always"));
        step(2, mc -> {
            key(mc.options.keyUse, false);
            de.modernarms.ClientConfig.ARMS_MODE.set(de.modernarms.ClientConfig.ArmsMode.HIDE_WHEN_AIMING);
        });
        step(3, mc -> key(mc.options.keyUse, true));
        step(2, mc -> shot(mc, "arms_ads_transition"));
        step(20, mc -> shot(mc, "arms_ads_clean"));
        step(2, mc -> key(mc.options.keyUse, false));
        // empty reload: charging handle
        step(5, mc -> server(mc, sp -> {
            ItemStack s = gun("m4a1", AttachmentType.GRIP);
            GunHelper.setData(s, GunHelper.data(s).withAmmo(0));
            sp.getInventory().setItem(8, s);
        }));
        step(20, mc -> shot(mc, "arms_hip_m4_grip"));
        step(1, mc -> reloadAt(70, 0.985f - 4f / 70f, 3));
        step(3, mc -> shot(mc, "arms_reload_m4_charge"));
        step(1, mc -> reloadAt(70, 0f, 0));
    }

    // ------------------------------------------------------------------ early survival guns
    private static void earlyScenes() {
        gunScenes("early", new String[]{"sw_686", "double_barrel", "mosin_nagant"}, new int[]{15, 46, 52});
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The 8x8 missile truck: container down, raised, the launch, and the warhead coming down on a compound 300 blocks out. */
    private static void missileScenes() {
        var MT = de.modernarms.vehicle.VehicleType.MISSILE_TRUCK;
        de.modernarms.vehicle.VehicleEntity[] truck = new de.modernarms.vehicle.VehicleEntity[1];
        step(20, mc -> {
            mc.options.hideGui = false;
            mc.options.renderDistance().set(12);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                // a walled compound out on the plain
                for (int x = -8; x <= 8; x++)
                    for (int z = 292; z <= 308; z++)
                        for (int y = -60; y <= -57; y++)
                            if (x == -8 || x == 8 || z == 292 || z == 308) lvl.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.STONE_BRICKS.defaultBlockState());
                sp.teleportTo(lvl, 0.5, -60, -6.5, 0f, 0f);
            });
        });
        step(40, mc -> server(mc, sp -> {
            truck[0] = spawnVehicle(sp.serverLevel(), MT, 0.5, 0.5, 0f, de.modernarms.vehicle.VehicleUpgrade.MISSILE_FCS);
            boardAsGunner(sp, truck[0]);
            truck[0].designate(new Vec3(0.5, -60, 300.5));
        }));
        step(3, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(130f);
            mc.player.setXRot(12f);
        });
        step(4, mc -> shot(mc, "missile_down"));
        step(55, mc -> shot(mc, "missile_raising"));
        step(60, mc -> {
            mc.player.setYRot(120f);
            mc.player.setXRot(4f);
        });
        step(4, mc -> {
            shot(mc, "missile_raised");
            server(mc, sp -> LOG.info("AUTOTEST missile: state {} dist {} pitch {} onTarget {}", truck[0].aimState, truck[0].aimDistance,
                    truck[0].gunPitch, truck[0].onTarget()));
        });
        step(2, mc -> key(mc.options.keyAttack, true));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(4, mc -> shot(mc, "missile_launch"));
        step(14, mc -> {
            mc.player.setXRot(-25f);
            shot(mc, "missile_climb");
        });
        // over to the compound, to watch it come down
        step(10, mc -> server(mc, sp -> {
            sp.stopRiding();
            sp.teleportTo(sp.serverLevel(), 34.5, -52, 278.5, 52f, 10f);
        }));
        for (int t = 0; t < 14; t++) {
            int k = t;
            step(t == 0 ? 128 : 3, mc -> {
                server(mc, sp -> {
                    var list = sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.ShellEntity.class, sp.getBoundingBox().inflate(200));
                    LOG.info("AUTOTEST missile shells {} pending {}", list, de.modernarms.vehicle.LongRangeStrikes.pending());
                });
                shot(mc, "missile_impact" + k);
            });
        }
        step(20, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** AH-6 Little Bird: on the ground, then in the air with troops on the benches, miniguns and rockets. */
    /** FPV drone: on the pad beside its pilot, then through its camera over a small enemy post - mark, scan, thermal. */
    private static void fpvScenes() {
        var FPV = de.modernarms.vehicle.VehicleType.FPV_DRONE;
        Vec3 post = new Vec3(0.5, -60, -45.5);
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                for (int x = -3; x <= 3; x++)
                    for (int z = -2; z <= 4; z++) lvl.setBlock(new BlockPos(x, -61, z), Blocks.GRAY_CONCRETE.defaultBlockState(), 2);
                spawnVehicle(lvl, FPV, 0.5, 2.5, 160f);
                var guy = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                guy.moveTo(1.6, -60, 3.4, 140f, 0f);
                guy.setYHeadRot(140f);
                guy.setYBodyRot(140f);
                guy.setNoAi(true);
                guy.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.FPV_CONTROLLER.get()));
                lvl.addFreshEntity(guy);
                look(sp, -1.6, -59.0, 0.3, 0.6, -59.85, 2.6);
                // the enemy post down the field: sandbag ring, a jeep, mercenaries
                BlockPos c = BlockPos.containing(post);
                for (int x = -5; x <= 5; x++)
                    for (int z = -5; z <= 5; z++) {
                        if ((Math.abs(x) == 5 || Math.abs(z) == 5) && (x + z) % 3 != 0) lvl.setBlock(c.offset(x, 0, z), Blocks.SANDSTONE_WALL.defaultBlockState(), 2);
                        lvl.setBlock(c.offset(x, -1, z), Blocks.COARSE_DIRT.defaultBlockState(), 2);
                    }
                var jeep = spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, c.getX() + 2.5, c.getZ() + 1.5, 30f);
                jeep.setFaction(de.modernarms.vehicle.VehicleEntity.MERCENARY);
                for (int i = 0; i < 5; i++) {
                    var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                    m.moveTo(c.getX() - 2.5 + i * 1.2, -60, c.getZ() - 2.0 + (i % 2) * 1.8, 180f + i * 40f, 0f);
                    m.setNoAi(true);
                    m.setPersistenceRequired();
                    lvl.addFreshEntity(m);
                }
            });
        });
        step(40, mc -> shot(mc, "fpv_pad"));
        // the pilot takes the controller: the view goes to the drone, which lifts off
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SURVIVAL);
            sp.teleportTo(sp.serverLevel(), 0.5, -60, 0.5, 180f, 0f);
            sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.FPV_CONTROLLER.get()));
            boolean ok = de.modernarms.vehicle.FpvControllerItem.connect(sp);
            LOG.info("AUTOTEST fpv linked={}", ok);
        }));
        step(10, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(180f);
            mc.player.setXRot(0f);
        });
        step(6, mc -> shot(mc, "fpv_takeoff"));
        step(1, mc -> key(mc.options.keyJump, true));
        for (int i = 0; i < 6; i++) step(5, mc -> {
            var d = de.modernarms.client.vehicle.DroneClient.drone();
            LOG.info("AUTOTEST fpv climb jump={} y={} rotor={}", mc.options.keyJump.isDown(), d == null ? 0 : d.getY(), d == null ? 0 : d.rotor);
        });
        step(5, mc -> {
            key(mc.options.keyJump, false);
            key(mc.options.keyUp, true);
            mc.player.setYRot(180f);
            mc.player.setXRot(0f);
        });
        step(30, mc -> {
            key(mc.options.keyUp, false);
            mc.player.setYRot(180f);
            mc.player.setXRot(4f);
        });
        step(5, mc -> {
            key(mc.options.keyUp, false);
            mc.player.setYRot(180f);
            mc.player.setXRot(4f);
            shot(mc, "fpv_flight");
        });
        step(30, mc -> aimDrone(mc, post.add(0, 0.5, 0)));
        step(2, mc -> {
            aimDrone(mc, post.add(0, 0.5, 0));
            var d = de.modernarms.client.vehicle.DroneClient.drone();
            LOG.info("AUTOTEST fpv drone at {} rotor {}", d == null ? null : d.position(), d == null ? 0 : d.rotor);
            shot(mc, "fpv_hud");
        });
        // mark one mercenary, then scan the post
        step(2, mc -> server(mc, sp -> {
            var m = sp.serverLevel().getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, new net.minecraft.world.phys.AABB(BlockPos.containing(post)).inflate(8))
                    .stream().findFirst().orElse(null);
            if (m == null) return;
            var d = find(sp, e -> e.type == FPV);
            Vec3 to = m.getBoundingBox().getCenter().subtract(d.cameraPos());
            sp.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            sp.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
            mc.execute(() -> {
                mc.player.setYRot(sp.getYRot());
                mc.player.setXRot(sp.getXRot());
            });
            d.setFiring(sp, true);
        }));
        step(10, mc -> {});
        step(2, mc -> {
            key(mc.options.keyUse, true);
            shot(mc, "fpv_marked");
        });
        step(2, mc -> {
            key(mc.options.keyUse, false);
            server(mc, sp -> {
                var d = find(sp, e -> e.type == FPV);
                d.cycleWeapon(sp);
            });
            aimDrone(mc, post.add(0, 0.5, 0));
        });
        step(25, mc -> {
            aimDrone(mc, post.add(0, 0.5, 0));
            server(mc, sp -> find(sp, e -> e.type == FPV).setFiring(sp, true));
        });
        step(10, mc -> aimDrone(mc, post.add(0, 0.5, 0)));
        step(2, mc -> shot(mc, "fpv_scan"));
        step(2, mc -> server(mc, sp -> find(sp, e -> e.type == FPV).toggleLight(sp)));
        step(16, mc -> aimDrone(mc, post.add(0, 0.5, 0)));
        step(2, mc -> shot(mc, "fpv_thermal"));
        step(2, mc -> server(mc, sp -> find(sp, e -> e.type == FPV).toggleLight(sp)));
        // from outside: the drone hovering over the field
        step(5, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                var d = find(sp, e -> e.type == FPV);
                LOG.info("AUTOTEST fpv hover at {}", d.position());
            });
        });
        step(5, mc -> {
            var d = de.modernarms.client.vehicle.DroneClient.drone();
            if (d != null) {
                mc.setCameraEntity(mc.player);
            }
        });
        step(2, mc -> server(mc, sp -> {
            var d = find(sp, e -> e.type == FPV);
            d.disconnect("exit");
            sp.setGameMode(GameType.SPECTATOR);
            look(sp, d.getX() + 2.2, d.getY() + 0.6, d.getZ() + 2.4, d.getX(), d.getY() + 0.1, d.getZ());
        }));
        step(6, mc -> shot(mc, "fpv_hover"));
    }

    private static void littleBirdScenes() {
        var LB = de.modernarms.vehicle.VehicleType.LITTLE_BIRD;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, LB, 0.5, 12.5, 210f, de.modernarms.vehicle.VehicleUpgrade.LITTLE_BIRD_FLARES);
                look(sp, 9.5, -57.0, 3.0, 0.5, -59.0, 12.5);
            });
        });
        step(40, mc -> shot(mc, "lb"));
        step(5, mc -> server(mc, sp -> look(sp, -9.0, -56.5, 22.5, 0.5, -59.0, 12.5)));
        step(25, mc -> shot(mc, "lb_rear"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < 5; i++) {
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(-4 + i * 2, -60, 75, 0, 0);
                husk.setNoAi(true);
                lvl.addFreshEntity(husk);
            }
            var v = find(sp, e -> e.type == LB);
            v.moveTo(0.5, -60, 10.5, 0f, 0f);
            sp.teleportTo(lvl, 0.5, -60, 8.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SURVIVAL);
            var v = find(sp, e -> e.type == LB);
            sp.startRiding(v, true);
            for (int i = 0; i < 5; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(sp.serverLevel());
                s.moveTo(v.getX(), v.getY(), v.getZ());
                s.setNoAi(true);
                sp.serverLevel().addFreshEntity(s);
                s.startRiding(v, true);
            }
        }));
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(110, mc -> key(mc.options.keyJump, true));
        step(30, mc -> {
            key(mc.options.keyJump, false);
            key(mc.options.keyUp, true);
        });
        step(15, mc -> {
            key(mc.options.keyUp, false);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(140f);
            mc.player.setXRot(15f);
        });
        step(10, mc -> shot(mc, "lb_flight"));
        step(30, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setYRot(0f);
            mc.player.setXRot(12f);
        });
        step(80, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(12f);
            shot(mc, "lb_cockpit");
        });
        step(2, mc -> key(mc.options.keyAttack, true));
        step(8, mc -> shot(mc, "lb_minigun"));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(5, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).cycleWeapon(sp)));
        step(5, mc -> key(mc.options.keyAttack, true));
        step(6, mc -> shot(mc, "lb_rockets"));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(20, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(200f);
            mc.player.setXRot(10f);
        });
        step(10, mc -> shot(mc, "lb_side"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void ospreyScenes() {
        var OS = de.modernarms.vehicle.VehicleType.OSPREY;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, OS, 0.5, 12.5, 0f, de.modernarms.vehicle.VehicleUpgrade.OSPREY_FLARES);
                look(sp, 16.0, -54.0, 26.0, 0.5, -58.5, 12.5);
            });
        });
        step(40, mc -> shot(mc, "osprey"));
        // troops aboard, then out over the rear ramp
        step(5, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == OS);
            for (int i = 0; i < 7; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(sp.serverLevel());
                s.moveTo(v.getX(), v.getY(), v.getZ());
                s.setNoAi(true);
                sp.serverLevel().addFreshEntity(s);
                s.startRiding(v, true);
            }
            look(sp, 9.0, -55.0, -8.0, 0.5, -58.5, 8.0);
        }));
        step(30, mc -> shot(mc, "osprey_cabin"));
        step(5, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == OS);
            v.ability(sp, false);
            LOG.info("AUTOTEST osprey ramp={} aboard={}", v.rampDown(), v.getPassengers().size());
        }));
        step(30, mc -> shot(mc, "osprey_ramp"));
        // the pilot takes over: up as a helicopter, then the nacelles swing forward
        step(80, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == OS);
            for (var e : new java.util.ArrayList<>(v.getPassengers())) e.discard();
            for (var e : sp.serverLevel().getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, v.getBoundingBox().inflate(20))) e.discard();
            v.setFuel(100f);
            sp.setGameMode(GameType.SURVIVAL);
            sp.startRiding(v, true);
        }));
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(5f);
        });
        step(100, mc -> key(mc.options.keyJump, true));
        step(110, mc -> {
            key(mc.options.keyJump, false);
            mc.player.setYRot(0f);
            mc.player.setXRot(8f);
        });
        step(25, mc -> shot(mc, "osprey_cockpit_hover"));
        step(2, mc -> {
            server(mc, sp -> {
                var v = find(sp, e -> e.type == OS);
                LOG.info("AUTOTEST osprey hover alt={} nacelle={}", v.altitude, v.nacelle);
                v.ability(sp, false);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(130f);
            mc.player.setXRot(12f);
        });
        step(28, mc -> shot(mc, "osprey_tilting"));
        step(5, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
            key(mc.options.keyUp, true);
        });
        step(60, mc -> {
            key(mc.options.keyUp, false);
            server(mc, sp -> {
                var v = find(sp, e -> e.type == OS);
                LOG.info("AUTOTEST osprey plane={} nacelle={} speed={} alt={}", v.planeMode(), v.nacelle, v.speed(), v.altitude);
            });
            mc.player.setYRot(150f);
            mc.player.setXRot(10f);
        });
        step(10, mc -> shot(mc, "osprey_plane"));
        step(5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setYRot(0f);
            mc.player.setXRot(5f);
        });
        step(20, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            var local = mc.player.getEyePosition().subtract(v.position());
            LOG.info("AUTOTEST osprey eye above floor {} model units (y {}), seat {}", local.y / v.type.scale, local.y, v.type.seats.get(0));
            shot(mc, "osprey_cockpit");
        });
        step(5, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).ability(sp, false)));
        step(70, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == OS);
            LOG.info("AUTOTEST osprey back heli={} nacelle={} speed={}", !v.tiltForward(), v.nacelle, v.speed());
        }));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void infantryScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                sp.setGameMode(GameType.SURVIVAL);
                // a wall in front, its corner just to the right of the head; a target beyond it
                for (int x = 0; x <= 6; x++)
                    for (int y = -60; y <= -58; y++) lvl.setBlock(new BlockPos(x, y, 4), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(-1.5, -60, 12.5, 180f, 0f);
                husk.setNoAi(true);
                lvl.addFreshEntity(husk);
                sp.getInventory().setItem(0, ModItems.GUNS.get("m4a1").get().createFull());
                sp.getInventory().selected = 0;
                sp.teleportTo(lvl, 0.6, -60, 2.5, 0f, 0f);
            });
        });
        step(20, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.setXRot(4f);
            shot(mc, "inf_cover");
        });
        // hold the lean key with D: head and muzzle slide out past the corner
        step(2, mc -> {
            de.modernarms.client.ModKeys.LEAN.setDown(true);
            mc.options.keyRight.setDown(true);
        });
        step(15, mc -> {
            LOG.info("AUTOTEST infantry lean={} pos={}", de.modernarms.infantry.Infantry.lean(mc.player), mc.player.position());
            shot(mc, "inf_lean_right");
        });
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        step(10, mc -> shot(mc, "inf_lean_3p"));
        step(2, mc -> {
            de.modernarms.client.ModKeys.LEAN.setDown(false);
            mc.options.keyRight.setDown(false);
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, sp -> sp.teleportTo(sp.serverLevel(), 14.5, -60, -3.5, 0f, 0f));
        });
        // lie down
        step(10, mc -> net.minecraft.client.KeyMapping.click(de.modernarms.client.ModKeys.PRONE.getKey()));
        step(20, mc -> {
            LOG.info("AUTOTEST infantry prone pose={} height={}", mc.player.getPose(), mc.player.getBbHeight());
            shot(mc, "inf_prone");
        });
        step(2, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(60f);
            mc.player.setXRot(25f);
        });
        step(10, mc -> shot(mc, "inf_prone_3p"));
        // get up, then rounds crack past: the screen edges close in
        step(2, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
            net.minecraft.client.KeyMapping.click(de.modernarms.client.ModKeys.PRONE.getKey());
        });
        for (int i = 0; i < 4; i++)
            step(4, mc -> server(mc, sp -> {
                Vec3 from = sp.getEyePosition().add(1.0, 0.1, 30), to = sp.getEyePosition().add(1.0, 0.1, -20);
                var b = new de.modernarms.entity.BulletEntity(sp.serverLevel(), null, 4f, 0f, 1f, 100f, 0f);
                b.launch(from, to.subtract(from), 800f);
                sp.serverLevel().addFreshEntity(b);
            }));
        step(6, mc -> {
            LOG.info("AUTOTEST infantry suppression={} up={}", de.modernarms.infantry.Infantry.suppression(mc.player), mc.player.getPose());
            mc.options.hideGui = false;
            shot(mc, "inf_suppressed");
        });
        step(5, mc -> {
            LOG.info("AUTOTEST infantry done");
            mc.stop();
        });
    }

    /** Ammunition crates, each way round, and one in the hotbar. */
    private static void crateScenes() {
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
            sp.setGameMode(GameType.CREATIVE);
            var dirs = new net.minecraft.core.Direction[]{net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST,
                    net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST};
            for (int i = 0; i < 4; i++)
                lvl.setBlock(new BlockPos(-2 + i * 2, -60, 3), de.modernarms.registry.ModBlocks.AMMO_CRATE.get().defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, dirs[i]), 3);
            lvl.setBlock(new BlockPos(1, -60, 5), de.modernarms.registry.ModBlocks.AMMO_CRATE.get().defaultBlockState(), 3);
            lvl.setBlock(new BlockPos(1, -59, 5), de.modernarms.registry.ModBlocks.AMMO_CRATE.get().defaultBlockState(), 3);
            sp.getInventory().setItem(0, new ItemStack(de.modernarms.registry.ModItems.AMMO_CRATE.get()));
            sp.getInventory().setItem(1, new ItemStack(de.modernarms.registry.ModItems.SMOKE_GRENADE.get()));
            sp.getInventory().selected = 0;
            sp.teleportTo(lvl, 0.5, -58.6, -0.5, 0f, 38f);
        }));
        step(30, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            shot(mc, "crate");
        });
        step(5, mc -> mc.stop());
    }

    /** The player drops from 60 blocks up and opens a parachute with the jump key; mercenaries jump from a helicopter. */
    /**
     * Every vehicle (or those listed after "gallery-", comma separated) alone on the flat, photographed from five
     * angles: front quarter, side, rear quarter, head on and from above.
     */
    private static void galleryScenes(String only) {
        // a name ending in "+" shows that vehicle with all its upgrades fitted
        var types = new java.util.ArrayList<de.modernarms.vehicle.VehicleType>();
        var upgraded = new java.util.HashSet<de.modernarms.vehicle.VehicleType>();
        var wanted = java.util.Arrays.asList(only.toUpperCase(java.util.Locale.ROOT).split(","));
        for (var t : de.modernarms.vehicle.VehicleType.values()) {
            if (only.isEmpty() || wanted.contains(t.name())) types.add(t);
            if (wanted.contains(t.name() + "+")) { types.add(t); upgraded.add(t); }
        }
        step(20, mc -> {
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.fov().set(50);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
            });
        });
        // {azimuth from the nose in degrees, elevation in degrees}
        double[][] views = {{35, 18}, {90, 6}, {150, 20}, {0, 4}, {60, 55}};
        String[] names = {"front", "side", "rear", "head", "top"};
        for (var t : types) {
            double ext = Math.max(t.span, t.length);
            double d0 = Math.max(1.8, ext * (t.span > t.length ? 0.95 : 1.15) + 1.2);
            double cy = -60 + Math.min(t.height, ext * 0.25) * 0.45;
            de.modernarms.vehicle.VehicleEntity[] spawned = {null};
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                sp.stopRiding();
                sp.setGameMode(GameType.SPECTATOR);
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(200))) v.discard();
                // nose towards +z (yaw 0)
                var ups = upgraded.contains(t) ? java.util.Arrays.stream(de.modernarms.vehicle.VehicleUpgrade.values())
                        .filter(u -> u.type == t).toArray(de.modernarms.vehicle.VehicleUpgrade[]::new) : new de.modernarms.vehicle.VehicleUpgrade[0];
                spawned[0] = spawnVehicle(lvl, t, 0.5, 0.5, 0f, ups);
                if (t.aircraft && !t.seats.isEmpty()) {
                    // a pilot in the seat: does his head fit under the canopy?
                    var pilot = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                    pilot.moveTo(0.5, -60, 0.5);
                    pilot.setNoAi(true);
                    lvl.addFreshEntity(pilot);
                    pilot.startRiding(spawned[0], true);
                }
            }));
            for (int i = 0; i < views.length; i++) {
                double az = Math.toRadians(views[i][0]), el = Math.toRadians(views[i][1]);
                // side on, a wide aircraft's near wing would fill the picture: step back
                double d = i == 1 && t.span > t.length ? d0 * 1.7 : d0;
                double x = 0.5 + Math.sin(az) * Math.cos(el) * d, z = 0.5 + Math.cos(az) * Math.cos(el) * d, y = cy + Math.sin(el) * d;
                String n = "gal_" + t.name().toLowerCase(java.util.Locale.ROOT) + "_" + i + names[i];
                // spectator: place the eye, not the feet
                step(i == 0 ? 50 : 4, mc -> server(mc, sp -> {
                    double ey = Math.max(y, -59.75);
                    look(sp, x, ey, z, 0.5, cy, 0.5);
                    sp.teleportTo(sp.serverLevel(), x, ey - sp.getEyeHeight(), z, sp.getYRot(), sp.getXRot());
                }));
                step(i == 0 ? 10 : 12, mc -> shot(mc, n));
            }
            // from the driver's / pilot's seat
            String pov = "gal_" + t.name().toLowerCase(java.util.Locale.ROOT) + "_5pov";
            step(4, mc -> server(mc, sp -> {
                sp.setGameMode(GameType.CREATIVE);
                sp.teleportTo(0.5, -59, 0.5);
                for (var e : java.util.List.copyOf(spawned[0].getPassengers())) e.discard();
                if (!t.seats.isEmpty()) sp.startRiding(spawned[0], true);   // (a drone has no seat)
                sp.setYRot(0f);
                sp.setYHeadRot(0f);
                sp.setXRot(8f);
            }));
            step(15, mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                if (mc.player.getVehicle() != null) mc.player.setYRot(mc.player.getVehicle().getYRot());
                mc.player.setXRot(8f);
            });
            step(10, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
            step(5, mc -> shot(mc, pov));
        }
        step(5, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The settings screen: Mods -> Modern Arms -> Config, its two sections. */
    private static void configScenes() {
        step(20, mc -> {
            var container = net.neoforged.fml.ModList.get().getModContainerById(de.modernarms.ModernArms.MODID).orElseThrow();
            mc.setScreen(new net.neoforged.neoforge.client.gui.ConfigurationScreen(container, null));
        });
        step(10, mc -> shot(mc, "config_main"));
        step(2, mc -> pressButton(mc, "Spiel"));
        step(10, mc -> shot(mc, "config_game"));
        step(2, mc -> {
            // scroll down to the rest of the list
            var sc = mc.screen;
            for (var c : sc.children())
                if (c instanceof net.minecraft.client.gui.components.AbstractSelectionList<?> list) list.setScrollAmount(list.getMaxScroll());
        });
        step(10, mc -> shot(mc, "config_game2"));
        step(5, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The difficulty menu: from the pause menu, its pages, a preset chosen, saved through the server. */
    private static void settingsScenes() {
        net.minecraft.nbt.CompoundTag[] old = new net.minecraft.nbt.CompoundTag[1];
        step(60, mc -> {
            old[0] = de.modernarms.settings.Settings.snapshot();
            mc.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
        });
        step(15, mc -> shot(mc, "settings_pause"));
        step(2, mc -> pressButton(mc, "Modern Arms"));
        step(20, mc -> {
            LOG.info("AUTOTEST settings: screen {}", mc.screen == null ? null : mc.screen.getClass().getSimpleName());
            shot(mc, "settings_combat");
        });
        step(2, mc -> pressButton(mc, "Ressourcen"));
        step(10, mc -> shot(mc, "settings_resources"));
        step(2, mc -> pressButton(mc, "Gegner"));
        step(10, mc -> shot(mc, "settings_enemies"));
        step(2, mc -> pressButton(mc, "Entspannt"));
        step(2, mc -> pressButton(mc, "Ressourcen"));
        step(10, mc -> {
            // the tooltip of the build cost slider
            for (var c : mc.screen.children())
                if (c instanceof net.minecraft.client.gui.components.AbstractSliderButton sl && sl.getMessage().getString().contains("0,75")) {
                    double sx = (sl.getX() + 10) * mc.getWindow().getGuiScale(), sy = (sl.getY() + 6) * mc.getWindow().getGuiScale();
                    org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), sx, sy);
                    mc.mouseHandler.setIgnoreFirstMove();
                }
        });
        step(15, mc -> shot(mc, "settings_relaxed"));
        step(2, mc -> pressButton(mc, "Speichern"));
        step(5, mc -> mc.setScreen(null));
        step(15, mc -> {
            var srv = mc.getSingleplayerServer();
            LOG.info("AUTOTEST settings: saved preset={} buildCost={} mercDamage={} screen={}", de.modernarms.Config.PRESET.get(),
                    de.modernarms.Config.BUILD_COST.get(), de.modernarms.Config.MERCENARY_DAMAGE.get(),
                    mc.screen == null ? null : mc.screen.getClass().getSimpleName());
            shot(mc, "settings_saved");
            srv.execute(() -> de.modernarms.settings.Settings.apply(old[0]));
        });
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void pressButton(net.minecraft.client.Minecraft mc, String label) {
        if (!press(mc.screen, label)) LOG.info("AUTOTEST config: no button {}", label);
    }

    private static boolean press(net.minecraft.client.gui.components.events.ContainerEventHandler parent, String label) {
        for (var c : parent.children()) {
            if (c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().contains(label)) {
                b.onPress();
                return true;
            }
            if (c instanceof net.minecraft.client.gui.components.events.ContainerEventHandler sub && press(sub, label)) return true;
        }
        return false;
    }

    /** A soldier goes down wounded, a comrade drags him away from the husk that shot him and patches him up. */
    private static void soldierAiScenes() {
        java.util.List<String> log = new java.util.ArrayList<>();
        de.modernarms.entity.SoldierEntity[] w = new de.modernarms.entity.SoldierEntity[2];
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(0.5, -60, 26.5, 180f, 0f);
                husk.setNoAi(true);
                husk.setInvulnerable(true);
                lvl.addFreshEntity(husk);
                w[0] = de.modernarms.entity.SoldierEntity.recruit(sp, de.modernarms.entity.SoldierRole.RIFLEMAN, new Vec3(0.5, -60, 13.5));
                w[1] = de.modernarms.entity.SoldierEntity.recruit(sp, de.modernarms.entity.SoldierRole.MEDIC, new Vec3(-6.5, -60, 5.5));
                w[1].orderHold(new Vec3(-6.5, -60, 5.5));
                w[0].orderHold(new Vec3(0.5, -60, 13.5));
                look(sp, 7.5, -58.0, 9.5, 0.0, -59.6, 12.0);
            });
        });
        step(5, mc -> server(mc, sp -> {
            var husk = sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, sp.getBoundingBox().inflate(40)).get(0);
            var c = (de.modernarms.entity.SoldierEntity) sp.serverLevel().getEntity(w[0].getId());
            c.setHealth(10f);
            c.hurt(sp.serverLevel().damageSources().mobAttack(husk), 3f);
            c.setDeltaMovement(Vec3.ZERO);
            log.add("wounded " + c.wounded() + " health " + c.getHealth());
        }));
        step(12, mc -> shot(mc, "wounded"));
        step(13, mc -> shot(mc, "rescuer_arrives"));
        step(20, mc -> shot(mc, "dragged"));
        step(20, mc -> shot(mc, "dragged2"));
        step(40, mc -> shot(mc, "treating"));
        step(100, mc -> {
            shot(mc, "patched");
            server(mc, sp -> {
                var c = (de.modernarms.entity.SoldierEntity) sp.serverLevel().getEntity(w[0].getId());
                log.add(String.format("after: wounded %s health %.1f moved %.1f", c.wounded(), c.getHealth(), c.position().distanceTo(new Vec3(0.5, -60, 13.5))));
            });
        });
        step(5, mc -> {
            for (String l : log) LOG.info("AUTOTEST soldierai {}", l);
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** UH-60 from outside, the door gunner's view out of either door, then troops jumping from a hover. */
    private static void transportHeliScenes() {
        var UH = de.modernarms.vehicle.VehicleType.TRANSPORT_HELICOPTER;
        java.util.List<String> log = new java.util.ArrayList<>();
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                var v = spawnVehicle(lvl, UH, 0.5, 14.5, 210f, de.modernarms.vehicle.VehicleUpgrade.TRANSPORT_FLARES);
                for (int i = 0; i < 9; i++) {
                    var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                    s.moveTo(v.getX(), v.getY(), v.getZ());
                    s.setNoAi(true);
                    lvl.addFreshEntity(s);
                    s.startRiding(v, true);
                }
                look(sp, 11.5, -56.5, 4.0, 0.5, -58.5, 14.5);
            });
        });
        step(40, mc -> shot(mc, "uh60"));
        step(5, mc -> server(mc, sp -> look(sp, 7.6, -56.8, 8.2, 2.6, -58.0, 11.0)));
        step(25, mc -> shot(mc, "uh60_nose"));
        step(5, mc -> server(mc, sp -> look(sp, -1.5, -56.8, 5.5, 2.6, -58.0, 11.0)));
        step(25, mc -> shot(mc, "uh60_nose_left"));
        step(5, mc -> server(mc, sp -> look(sp, -12.0, -56.0, 24.5, 0.5, -58.5, 14.5)));
        step(25, mc -> shot(mc, "uh60_rear"));
        step(5, mc -> server(mc, sp -> look(sp, 9.0, -58.3, 18.0, 0.5, -58.8, 14.5)));
        step(25, mc -> shot(mc, "uh60_cabin"));
        // into the gunner's seat: pilots up front, the player at the door guns, troops behind
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var v = find(sp, e -> e.type == UH);
            var all = new java.util.ArrayList<>(v.getPassengers());
            v.ejectPassengers();
            for (var e : all) e.discard();
            v.moveTo(0.5, -60, 14.5, 0f, 0f);
            for (int i = 0; i < 2; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                s.moveTo(v.getX(), v.getY(), v.getZ());
                s.setNoAi(true);
                s.setOwner(sp);
                lvl.addFreshEntity(s);
                s.startRiding(v, true);
            }
            sp.setGameMode(GameType.SURVIVAL);
            sp.getAbilities().invulnerable = true;
            // sneak + use beside a soldier pilot: into the gunner's seat
            sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            sp.setShiftKeyDown(true);
            v.interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
            sp.setShiftKeyDown(false);
            log.add("player seat " + v.getPassengers().indexOf(sp));
            for (int i = 0; i < 6; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                s.moveTo(v.getX(), v.getY(), v.getZ());
                lvl.addFreshEntity(s);
                s.startRiding(v, true);
            }
            v.setAmmo(de.modernarms.vehicle.VehicleWeapon.DOOR_GUN, 400);
        }));
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setYRot(mc.player.getVehicle().getYRot() + 90f);
            mc.player.setXRot(10f);
        });
        step(25, mc -> shot(mc, "uh60_gun_right"));
        step(2, mc -> {
            mc.player.setYRot(mc.player.getVehicle().getYRot() - 80f);
            mc.player.setXRot(10f);
        });
        step(25, mc -> {
            shot(mc, "uh60_gun_left");
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            log.add(String.format("eye above hull %.2f (design %.2f)", mc.player.getEyeY() - v.getY(), (mc.player.getEyeY() - v.getY()) / v.type.scale));
            log.add(String.format("player yaw %.0f turret rel %.0f side %d", mc.player.getYRot(),
                    net.minecraft.util.Mth.wrapDegrees(v.turretYaw - v.getYRot()), v.doorSide()));
            server(mc, sp -> {
                var sv = (de.modernarms.vehicle.VehicleEntity) sp.getVehicle();
                log.add(String.format("server: yaw %.0f look %.0f rel %.0f bears %s weapon %s crewed %s gunner %s", sv.getYRot(), sp.getYRot(),
                        net.minecraft.util.Mth.wrapDegrees(sv.turretYaw - sv.getYRot()), sv.bears(sp), sv.weaponOf(sp), sv.crewed(), sv.gunner() == sp));
            });
        });
        step(2, mc -> key(mc.options.keyAttack, true));
        step(6, mc -> shot(mc, "uh60_gun_firing"));
        step(2, mc -> {
            key(mc.options.keyAttack, false);
            server(mc, sp -> log.add("ammo after firing " + ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).getAmmo(de.modernarms.vehicle.VehicleWeapon.DOOR_GUN)));
        });
        step(5, mc -> {
            mc.player.setYRot(mc.player.getVehicle().getYRot());
            mc.player.setXRot(0f);
        });
        step(15, mc -> shot(mc, "uh60_gun_ahead"));
        // one hovering low ropes its troops down on both sides
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.stopRiding();
            var v = de.modernarms.registry.ModEntities.VEHICLES.get(UH).get().create(lvl);
            v.moveTo(20.5, -50, 40.5, 0f, 0f);
            v.initNew();
            v.rotor = v.prevRotor = 1f;
            v.setNoGravity(true);
            lvl.addFreshEntity(v);
            for (int i = 0; i < 9; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                s.moveTo(v.getX(), v.getY(), v.getZ());
                if (i < 3) s.setNoAi(true);
                lvl.addFreshEntity(s);
                s.startRiding(v, true);
            }
            look(sp, 30.0, -58.4, 63.0, 20.5, -53.0, 40.5);
        }));
        step(20, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, sp -> {
                var v = find(sp, e -> e.type == UH && e.getZ() > 35);
                v.ability(sp, false);
                log.add("rope: ropes out " + v.ropesOut() + " aboard " + v.getPassengers().size());
            });
        });
        step(8, mc -> shot(mc, "uh60_rope"));
        step(14, mc -> shot(mc, "uh60_rope2"));
        step(40, mc -> server(mc, sp -> {
            var soldiers = sp.serverLevel().getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, new net.minecraft.world.phys.AABB(10, -62, 30, 31, -40, 51));
            log.add("rope: soldiers " + soldiers.size() + " on ground " + soldiers.stream().filter(e -> e.onGround()).count()
                    + " hurt " + soldiers.stream().filter(e -> e.getHealth() < e.getMaxHealth()).count()
                    + " chutes " + soldiers.stream().filter(de.modernarms.gear.Parachute::isOpen).count());
        }));
        step(2, mc -> shot(mc, "uh60_rope3"));
        // a second one hovering high up sends its troops out: they fall away and open their parachutes
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var v = de.modernarms.registry.ModEntities.VEHICLES.get(UH).get().create(lvl);
            v.moveTo(-14.5, -28, 14.5, 0f, 0f);
            v.initNew();
            v.rotor = v.prevRotor = 1f;
            v.setNoGravity(true);
            lvl.addFreshEntity(v);
            for (int i = 0; i < 9; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                s.moveTo(v.getX(), v.getY(), v.getZ());
                if (i < 3) s.setNoAi(true);
                lvl.addFreshEntity(s);
                s.startRiding(v, true);
            }
        }));
        step(20, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == UH && e.getY() > -40);
            log.add("landed before jump " + v.landed());
            v.ability(sp, false);
            log.add("aboard after jump " + v.getPassengers().size());
        }));
        // watch from the ground beside the parked one
        step(2, mc -> server(mc, sp -> {
            sp.stopRiding();
            sp.teleportTo(sp.serverLevel(), 10.5, -60, 22.5, 108f, -45f);
        }));
        step(28, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setYRot(108f);
            mc.player.setXRot(-42f);
        });
        step(5, mc -> shot(mc, "uh60_jump"));
        step(25, mc -> {
            var soldiers = mc.level.getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, mc.player.getBoundingBox().inflate(80));
            log.add("soldiers " + soldiers.size() + " open " + soldiers.stream().filter(de.modernarms.gear.Parachute::isOpen).count());
        });
        step(10, mc -> {
            mc.player.setXRot(-12f);
            shot(mc, "uh60_chutes");
        });
        step(5, mc -> {
            for (String l : log) LOG.info("AUTOTEST transport {}", l);
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void parachuteScenes() {
        java.util.List<String> log = new java.util.ArrayList<>();
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.EASY, true);
                sp.getAbilities().invulnerable = true;
                sp.setGameMode(GameType.SURVIVAL);
                sp.getInventory().setItem(8, new ItemStack(de.modernarms.registry.ModItems.PARACHUTE.get()));
                // a helicopter hovering to one side, two mercenaries jump from it
                var v = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.HELICOPTER).get().create(lvl);
                v.moveTo(14.5, -20, 18.5, 0f, 0f);
                v.initNew();
                v.rotor = v.prevRotor = 1f;
                v.setNoGravity(true);
                lvl.addFreshEntity(v);
                for (int i = 0; i < 2; i++) {
                    var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                    m.setRole(de.modernarms.entity.MercenaryRole.RIFLEMAN);
                    m.moveTo(v.getX(), v.getY(), v.getZ(), 0f, 0f);
                    lvl.addFreshEntity(m);
                    m.startRiding(v, true);
                }
                sp.teleportTo(lvl, 0.5, 0, 0.5, 30f, 20f);
            });
        });
        step(10, mc -> server(mc, sp -> {
            for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) {
                v.ejectPassengers();
                v.discard();
            }
        }));
        // falling: press jump after a short drop
        step(16, mc -> key(mc.options.keyJump, true));
        step(2, mc -> key(mc.options.keyJump, false));
        for (int i = 0; i < 6; i++)
            step(10, mc -> log.add(String.format("y=%.1f vy=%.3f open=%s", mc.player.getY(), mc.player.getDeltaMovement().y,
                    de.modernarms.gear.Parachute.isOpen(mc.player))));
        step(2, mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        step(20, mc -> shot(mc, "parachute_back"));
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        step(20, mc -> shot(mc, "parachute_front"));
        step(2, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            var mercs = mc.level.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, mc.player.getBoundingBox().inflate(80));
            log.add("mercs " + mercs.size() + " open " + mercs.stream().filter(de.modernarms.gear.Parachute::isOpen).count());
            if (!mercs.isEmpty()) {
                Vec3 d = mercs.get(0).position().add(0, 2.5, 0).subtract(mc.player.getEyePosition());
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
            }
        });
        step(10, mc -> shot(mc, "parachute_mercs"));
        // wait for the landing
        step(300, mc -> {
            log.add(String.format("landed y=%.1f open=%s health=%.1f chute damage=%d", mc.player.getY(),
                    de.modernarms.gear.Parachute.isOpen(mc.player), mc.player.getHealth(), mc.player.getInventory().getItem(8).getDamageValue()));
            for (String l : log) LOG.info("AUTOTEST parachute {}", l);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        step(20, mc -> shot(mc, "parachute_landed"));
        step(5, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** An anti-tank mine, C4 on a wall and on a tank's hull; then the detonator and a tank rolling onto the mine. */
    private static void explosivesScenes() {
        de.modernarms.vehicle.VehicleEntity[] tank = {null};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SURVIVAL);
                sp.getAbilities().invulnerable = true;
                lvl.setBlock(new BlockPos(0, -60, 3), de.modernarms.registry.ModBlocks.AT_MINE.get().defaultBlockState(), 3);
                lvl.setBlock(new BlockPos(2, -60, 3), de.modernarms.registry.ModBlocks.AT_MINE.get().defaultBlockState(), 3);
                for (int y = -60; y <= -58; y++)
                    for (int x = -4; x <= -2; x++) lvl.setBlock(new BlockPos(x, y, 5), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState(), 3);
                var wallPos = new BlockPos(-3, -59, 5);
                lvl.addFreshEntity(de.modernarms.explosive.C4Entity.onBlock(lvl, sp, new Vec3(-2.5, -58.5, 5.0), new Vec3(0, 0, -1), wallPos));
                tank[0] = spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, 6.5, 10.5, 200f);
                sp.getInventory().setItem(0, new ItemStack(de.modernarms.registry.ModItems.C4.get(), 4));
                sp.getInventory().setItem(1, new ItemStack(de.modernarms.registry.ModItems.DETONATOR.get()));
                sp.getInventory().setItem(2, new ItemStack(de.modernarms.registry.ModItems.AT_MINE.get(), 4));
                sp.getInventory().selected = 0;
                look(sp, 4.0, -58.4, 4.5, 6.5, -60.6, 9.0);
                sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(de.modernarms.registry.ModItems.C4.get(), 4));
                tank[0].interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
                for (var c : lvl.getEntitiesOfClass(de.modernarms.explosive.C4Entity.class, tank[0].getBoundingBox().inflate(4)))
                    LOG.info("AUTOTEST c4 offset={} normal={} rel={} tankYaw={}", c.offset(), c.normal(0), c.position().subtract(tank[0].position()), tank[0].getYRot());
                look(sp, 1.0, -57.6, -1.5, 0.0, -60.0, 4.5);
            });
        });
        step(40, mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        });
        step(10, mc -> shot(mc, "explosives_mines"));
        step(2, mc -> server(mc, sp -> look(sp, 2.5, -58.0, 3.0, 6.5, -58.6, 9.5)));
        step(20, mc -> shot(mc, "explosives_tank_c4"));
        step(2, mc -> server(mc, sp -> {
            for (var c : sp.serverLevel().getEntitiesOfClass(de.modernarms.explosive.C4Entity.class, tank[0].getBoundingBox().inflate(4))) {
                Vec3 eye = c.position().add(c.normal(tank[0].getYRot()).scale(2.2)).add(0, 0.6, 0);
                look(sp, eye.x, eye.y - 1.62, eye.z, c.getX(), c.getY() - 1.62, c.getZ());
            }
        }));
        step(20, mc -> shot(mc, "explosives_tank_c4_close"));
        step(2, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> look(sp, -2.5, -58.4, 1.0, -3.0, -58.6, 5.0));
        });
        step(20, mc -> shot(mc, "explosives_wall_c4"));
        step(2, mc -> server(mc, sp -> {
            look(sp, 10.0, -55.0, -6.0, 0.0, -59.0, 6.0);
            select(mc, 1);
        }));
        step(10, mc -> server(mc, sp -> new ItemStack(de.modernarms.registry.ModItems.DETONATOR.get())
                .use(sp.serverLevel(), sp, net.minecraft.world.InteractionHand.MAIN_HAND)));
        step(4, mc -> shot(mc, "explosives_boom"));
        step(40, mc -> shot(mc, "explosives_after"));
        step(2, mc -> server(mc, sp -> {
            // the damaged tank rolls onto a mine
            tank[0].setPos(0.5, -60, 3.5);
        }));
        step(6, mc -> shot(mc, "explosives_mine_boom"));
        step(40, mc -> {
            LOG.info("AUTOTEST explosives tank health={} removed={}", tank[0].getHealth(), tank[0].isRemoved());
            shot(mc, "explosives_mine_after");
        });
        step(5, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The supply truck from the front and the back, then from the driver's seat with the load open, a tank alongside. */
    private static void supplyTruckScenes() {
        var SU = de.modernarms.vehicle.VehicleType.SUPPLY_TRUCK;
        de.modernarms.vehicle.VehicleEntity[] truck = {null};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                truck[0] = spawnVehicle(lvl, SU, 0.5, 8.5, 200f);
                truck[0].setSupplies(64);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, 7.5, 9.5, 200f);
                look(sp, -6.0, -56.0, -2.0, 0.5, -59.0, 8.5);
            });
        });
        step(40, mc -> shot(mc, "supplytruck_front"));
        step(5, mc -> server(mc, sp -> look(sp, -5.0, -56.5, 19.0, 0.5, -59.0, 8.5)));
        step(25, mc -> shot(mc, "supplytruck_back"));
        step(5, mc -> server(mc, sp -> {
            sp.startRiding(truck[0], true);
            truck[0].ability(sp, false);
        }));
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        step(50, mc -> shot(mc, "supplytruck_open"));
        step(5, mc -> {
            LOG.info("AUTOTEST supplytruck supplies={} open={}", truck[0].supplies(), truck[0].supplyOpen());
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** A smoke grenade between the player and a mercenary: the canister pops, the cloud builds and hides him. */
    private static void smokeScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.EASY, true);
                sp.setGameMode(GameType.CREATIVE);
                var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                m.setRole(de.modernarms.entity.MercenaryRole.RIFLEMAN);
                m.moveTo(0.5, -60, 14.5, 180f, 0f);
                m.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(m.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
                m.setNoAi(true);
                m.yBodyRot = m.yHeadRot = 180f;
                lvl.addFreshEntity(m);
                sp.getInventory().setItem(0, new ItemStack(de.modernarms.registry.ModItems.SMOKE_GRENADE.get(), 4));
                sp.getInventory().selected = 0;
                sp.teleportTo(lvl, 0.5, -60, 0.5, 0f, 5f);
            });
        });
        step(2, mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        });
        step(18, mc -> shot(mc, "smoke_held"));
        step(2, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                var g = new de.modernarms.entity.GrenadeEntity(sp.serverLevel(), null, de.modernarms.entity.GrenadeEntity.Kind.SMOKE, 10);
                g.setPos(0.5, -59.8, 8.5);
                g.setDeltaMovement(Vec3.ZERO);
                sp.serverLevel().addFreshEntity(g);
            });
        });
        step(24, mc -> shot(mc, "smoke_pop"));
        step(80, mc -> shot(mc, "smoke_wall"));
        step(2, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 14.5, -57, 8.5, 90f, 12f)));
        step(30, mc -> shot(mc, "smoke_side"));
        step(5, mc -> mc.stop());
    }

    /** Mercenaries standing and keeping low, side by side. */
    /** Large firefight for frame-rate and tick-time measurements: 20 mercenaries against 20 soldiers among parked vehicles. */
    private static void battleScenes() {
        java.util.List<double[]> samples = new java.util.ArrayList<>();
        step(20, mc -> {
            mc.options.hideGui = false;
            mc.options.renderDistance().set(12);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                sp.setGameMode(GameType.CREATIVE);
                var MR = de.modernarms.entity.MercenaryRole.values();
                var SR = de.modernarms.entity.SoldierRole.values();
                for (int i = 0; i < 20; i++) {
                    var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                    m.setRole(MR[i % MR.length]);
                    m.moveTo(-14 + (i % 10) * 3.0, -60, 46 + (i / 10) * 3.0, 180f, 0f);
                    m.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(m.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
                    m.setPersistenceRequired();
                    lvl.addFreshEntity(m);
                    de.modernarms.entity.SoldierEntity.recruit(sp, SR[i % SR.length], new net.minecraft.world.phys.Vec3(-14 + (i % 10) * 3.0, -60, 12 + (i / 10) * 3.0));
                }
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, -20, 24, 0f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.IFV, 20, 24, 0f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.MRAP, -24, 34, 0f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, 24, 34, 0f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.HELICOPTER, -28, 8, 0f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.MISSILE_TRUCK, 28, 6, 0f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.GEPARD, -20, 58, 180f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.STRYKER_MGS, 20, 58, 180f);
                sp.teleportTo(lvl, 0.5, -54, -6, 0f, 18f);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
            });
        });
        step(5, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        // let the soldiers find their targets, then sample every second for 30 seconds
        step(100, mc -> shot(mc, "battle_start"));
        for (int i = 0; i < 30; i++) {
            final int n = i;
            step(20, mc -> {
                var srv = mc.getSingleplayerServer();
                double mspt = srv.getAverageTickTimeNanos() / 1.0e6;
                int ents = 0;
                for (var e : mc.level.entitiesForRendering()) ents++;
                samples.add(new double[]{mc.getFps(), mspt, ents});
                LOG.info("AUTOTEST battle t={} fps={} mspt={} entities={}", n, mc.getFps(), String.format(java.util.Locale.ROOT, "%.2f", mspt), ents);
                if (n == 10) shot(mc, "battle_mid");
            });
        }
        step(5, mc -> {
            double f = 0, t = 0, maxT = 0;
            for (var d : samples) { f += d[0]; t += d[1]; maxT = Math.max(maxT, d[1]); }
            LOG.info("AUTOTEST battle summary fps_avg={} mspt_avg={} mspt_max={} samples={}",
                    String.format(java.util.Locale.ROOT, "%.1f", f / samples.size()),
                    String.format(java.util.Locale.ROOT, "%.2f", t / samples.size()),
                    String.format(java.util.Locale.ROOT, "%.2f", maxT), samples.size());
            shot(mc, "battle_end");
        });
        step(5, mc -> mc.stop());
    }

    private static void crouchScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                sp.setGameMode(GameType.CREATIVE);
                for (int i = 0; i < 2; i++) {
                    var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                    m.setRole(de.modernarms.entity.MercenaryRole.RIFLEMAN);
                    m.moveTo(-1.5 + i * 1.5, -60, 6.5, 180f, 0f);
                    m.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(m.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
                    m.setNoAi(true);
                    m.yBodyRot = m.yHeadRot = 180f;
                    if (i == 0) m.setPose(net.minecraft.world.entity.Pose.CROUCHING);
                    lvl.addFreshEntity(m);
                }
                sp.teleportTo(lvl, 0.75, -59.5, 1.5, 0f, 10f);
            });
        });
        step(30, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            shot(mc, "crouch_front");
        });
        step(2, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 6.5, -59.5, 6.5, 90f, 10f)));
        step(20, mc -> shot(mc, "crouch_side"));
        step(5, mc -> mc.stop());
    }

    private static void atmosphereScenes() {
        var E = de.modernarms.vehicle.VehicleType.EUROFIGHTER;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                sp.setGameMode(GameType.SURVIVAL);
                var f = spawnVehicle(lvl, E, 3.5, -40.5, 0f);
                f.setPos(3.5, 175, -40.5);
                sp.startRiding(f, true);
            });
        });
        // high up and fast: condensation trails behind the engines
        step(3, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var v = jet(mc);
            v.setPos(3.5, 175, -40.5);
            v.launch(1.8, 1f);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
        });
        step(50, mc -> {
            LOG.info("AUTOTEST atmosphere jet y={} contrail particles around", Math.round(jet(mc).getY()));
            shot(mc, "atmo_contrail");
        });
        step(2, mc -> mc.player.setYRot(-50f));
        step(14, mc -> shot(mc, "atmo_vapour"));
        step(30, mc -> shot(mc, "atmo_contrail_turn"));
        // at night: position lights, beacon and strobes; the cockpit stays dimly lit
        step(2, mc -> server(mc, sp -> sp.serverLevel().setDayTime(18000)));
        step(20, mc -> shot(mc, "atmo_nav_night"));
        step(2, mc -> mc.player.setYRot(-130f));
        step(16, mc -> shot(mc, "atmo_nav_night_turn"));
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        step(8, mc -> shot(mc, "atmo_cockpit_night"));
        // blast marks on the ground after a few detonations
        step(5, mc -> server(mc, sp -> {
            var old = sp.getVehicle();
            sp.stopRiding();
            if (old != null) old.discard();
            sp.serverLevel().setDayTime(6000);
            sp.setGameMode(GameType.CREATIVE);
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            look(sp, 0.5, -52.0, -2.0, 0.5, -60.0, 8.0);
        }));
        step(20, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            de.modernarms.client.fx.ExplosionFx.spawn(-3.0, -59.9, 7.0, 1.2f);
            de.modernarms.client.fx.ExplosionFx.spawn(3.5, -59.9, 9.5, 3.0f);
            de.modernarms.client.fx.ExplosionFx.spawn(0.5, -59.9, 15.0, 4.5f);
        });
        step(10, mc -> shot(mc, "atmo_blast"));
        step(200, mc -> shot(mc, "atmo_scorch"));
        step(5, mc -> {
            LOG.info("AUTOTEST atmosphere done");
            mc.stop();
        });
    }

    private static void manualScenes() {
        step(20, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                sp.serverLevel().setDayTime(6000);
                sp.serverLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                sp.setGameMode(GameType.SURVIVAL);
            });
        });
        // a fresh world hands the manual out at login: it should be in the hotbar
        step(20, mc -> {
            LOG.info("AUTOTEST manual in inventory: {}", mc.player.getInventory().countItem(de.modernarms.registry.ModItems.FIELD_MANUAL.get()));
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        });
        step(10, mc -> shot(mc, "manual_inventory"));
        step(5, mc -> de.modernarms.client.ManualScreen.open());
        String[] at = {"intro", "controls", "vehicles", "soldiers", "tips"};
        for (String c : at) {
            int idx = java.util.Arrays.asList(de.modernarms.item.FieldManualItem.CHAPTERS).indexOf(c);
            step(8, mc -> ((de.modernarms.client.ManualScreen) mc.screen).openChapter(idx));
            step(8, mc -> shot(mc, "manual_" + c));
        }
        step(5, mc -> {
            mc.setScreen(null);
            LOG.info("AUTOTEST manual done");
            mc.stop();
        });
    }

    private static void roleScenes() {
        var J = de.modernarms.vehicle.VehicleType.JEEP;
        step(20, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                lvl.setBlockAndUpdate(new BlockPos(0, -60, 4), de.modernarms.registry.ModBlocks.BARRACKS.get().defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH));
                look(sp, 0.5, -59.0, 8.5, 0.5, -59.5, 4.5);
            });
        });
        step(20, mc -> de.modernarms.client.SoldierClient.openBarracks(new BlockPos(0, -60, 4)));
        step(10, mc -> shot(mc, "roles_screen"));
        // the three new roles from behind: rocket bag, tool belt, radio pack
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> {
                var roles = new de.modernarms.entity.SoldierRole[]{de.modernarms.entity.SoldierRole.ANTI_TANK,
                        de.modernarms.entity.SoldierRole.ENGINEER, de.modernarms.entity.SoldierRole.RADIO};
                for (int i = 0; i < roles.length; i++) {
                    var s = de.modernarms.entity.SoldierEntity.recruit(sp, roles[i], new net.minecraft.world.phys.Vec3(-1.5 + i * 1.5, -60, 7.0));
                    s.orderHold(s.position());
                    s.setNoAi(true);
                    s.setYRot(i == 1 ? 180f : 30f);
                    s.setYHeadRot(i == 1 ? 180f : 30f);
                    s.setYBodyRot(i == 1 ? 180f : 30f);
                }
                look(sp, 0.0, -58.5, 4.2, 0.0, -59.0, 7.0);
            });
        });
        step(30, mc -> shot(mc, "roles_lineup"));
        step(5, mc -> server(mc, sp -> look(sp, 0.0, -58.5, 10.2, 0.0, -59.0, 7.0)));
        step(20, mc -> shot(mc, "roles_backs"));
        // anti-tank: an enemy jeep with a crewman 35 blocks off
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var e : lvl.getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, sp.getBoundingBox().inflate(40))) e.setNoAi(false);
            var jeep = spawnVehicle(lvl, J, 0.5, 45.5, 180f);
            jeep.setFaction(de.modernarms.vehicle.VehicleEntity.MERCENARY);
            var crew = EntityType.VILLAGER.create(lvl);
            crew.moveTo(jeep.position());
            crew.setNoAi(true);
            lvl.addFreshEntity(crew);
            crew.startRiding(jeep, true);
            look(sp, 4.0, -58.0, 3.0, 0.0, -59.0, 20.0);
        }));
        step(20, mc -> shot(mc, "roles_at_aim"));
        step(10, mc -> shot(mc, "roles_at_fire"));
        step(25, mc -> server(mc, sp -> {
            var jeep = find(sp, e -> e.type == J && e.hostile());
            LOG.info("AUTOTEST roles jeep alive={} health={}", jeep != null && jeep.isAlive(), jeep == null ? 0 : jeep.getHealth());
        }));
        // engineer: a damaged jeep of ours
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var j = spawnVehicle(lvl, J, 6.5, 10.5, 90f);
            j.setHealth(j.maxHealth() * 0.3f);
            look(sp, 2.0, -58.0, 5.0, 6.5, -59.0, 10.5);
        }));
        step(60, mc -> shot(mc, "roles_repair"));
        // radio: husks far off - a mortar barrage comes down on them
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < 3; i++) {
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(-3 + i * 3, -60, 60, 180, 0);
                husk.setNoAi(true);
                lvl.addFreshEntity(husk);
            }
            look(sp, 0.0, -50.0, 30.0, 0.0, -59.0, 60.0);
        }));
        step(80, mc -> shot(mc, "roles_strike1"));
        step(12, mc -> shot(mc, "roles_strike2"));
        step(10, mc -> server(mc, sp -> {
            var r = sp.serverLevel().getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, sp.getBoundingBox().inflate(60),
                    e -> e.role() == de.modernarms.entity.SoldierRole.RADIO);
            LOG.info("AUTOTEST roles radio cooldown={}", r.isEmpty() ? -1 : r.get(0).radioCooldown());
        }));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void m32Scenes() {
        gunScenes("m32", new String[]{"m32", "m320"}, new int[]{16, 40});
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void launcherScenes() {
        gunScenes("launch", new String[]{"rpg7", "m72_law", "m320"}, new int[]{80, 0, 40});
        // an RPG at a tank, seen from the side
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, 6.5, 26.5, 90f);
            sp.getInventory().setItem(8, gun("rpg7"));
            sp.teleportTo(lvl, 0.5, -60, 4.5, 0f, 0f);
        }));
        step(10, mc -> {
            select(mc, 8);
            mc.player.setYRot(-15f);
            mc.player.setXRot(-2f);
        });
        step(10, mc -> {});
        step(2, mc -> key(mc.options.keyAttack, true));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(1, mc -> shot(mc, "launch_fire"));
        step(2, mc -> {
            shot(mc, "launch_flight");
            server(mc, sp -> {
                for (var e : sp.serverLevel().getEntities((net.minecraft.world.entity.Entity) null, sp.getBoundingBox().inflate(40), x -> true))
                    LOG.info("ENT {} at {} v={}", e.getType(), e.position(), e.getDeltaMovement());
                LOG.info("PLAYER rot {} {} hp {}", sp.getYRot(), sp.getXRot(), sp.getHealth());
            });
        });
        step(4, mc -> shot(mc, "launch_impact"));
        step(5, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static ItemStack geared(net.minecraft.world.item.Item item, int bits) {
        ItemStack st = new ItemStack(item);
        de.modernarms.gear.Gear.setBits(st, bits);
        return st;
    }

    private static void kitScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int NVG = de.modernarms.gear.Gear.NVG, ON = de.modernarms.gear.Gear.NVG_ON, P = de.modernarms.gear.Gear.POUCHES;
                Object[][] kit = {
                        {geared(ModItems.BALLISTIC_HELMET.get(), NVG | ON), geared(ModItems.PLATE_CARRIER.get(), P), ItemStack.EMPTY},
                        {geared(ModItems.BALLISTIC_HELMET.get(), NVG), geared(ModItems.PLATE_CARRIER.get(), P), ItemStack.EMPTY},
                        {new ItemStack(ModItems.NIGHT_VISION_GOGGLES.get()), ItemStack.EMPTY, new ItemStack(ModItems.GHILLIE_SUIT.get())},
                };
                for (int i = 0; i < kit.length; i++) {
                    var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                    m.moveTo(-1.5 + i * 1.5, -60, 6.5, 180f, 0f);
                    m.setYHeadRot(180f);
                    m.setYBodyRot(180f);
                    m.setNoAi(true);
                    m.setItemSlot(EquipmentSlot.HEAD, (ItemStack) kit[i][0]);
                    m.setItemSlot(EquipmentSlot.CHEST, (ItemStack) kit[i][1]);
                    m.setItemSlot(EquipmentSlot.LEGS, (ItemStack) kit[i][2]);
                    m.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                    lvl.addFreshEntity(m);
                }
                // grass and bushes for the ghillie
                for (int x = 4; x <= 9; x++)
                    for (int z = 4; z <= 9; z++) {
                        lvl.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.GRASS_BLOCK.defaultBlockState());
                        if ((x * 7 + z * 3) % 3 == 0) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.SHORT_GRASS.defaultBlockState());
                    }
                var hidden = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                hidden.moveTo(6.5, -60, 6.5, 200f, 0f);
                hidden.setNoAi(true);
                hidden.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.GHILLIE_SUIT.get()));
                hidden.setItemSlot(EquipmentSlot.MAINHAND, gun("m24"));
                hidden.setPose(net.minecraft.world.entity.Pose.CROUCHING);
                lvl.addFreshEntity(hidden);
                look(sp, 0.0, -58.4, 2.6, 0.0, -59.0, 6.5);
            });
        });
        step(40, mc -> shot(mc, "gear_mercs"));
        step(5, mc -> server(mc, sp -> look(sp, 3.2, -58.6, 5.0, 0.0, -59.0, 6.5)));
        step(25, mc -> shot(mc, "gear_mercs_side"));
        step(5, mc -> server(mc, sp -> look(sp, 6.5, -58.4, 1.0, 6.5, -59.6, 6.5)));
        step(25, mc -> shot(mc, "gear_ghillie_grass"));
        // the player in full kit
        step(5, mc -> server(mc, sp -> {
            sp.setItemSlot(EquipmentSlot.HEAD, geared(ModItems.BALLISTIC_HELMET.get(), de.modernarms.gear.Gear.NVG));
            sp.setItemSlot(EquipmentSlot.CHEST, geared(ModItems.PLATE_CARRIER.get(), de.modernarms.gear.Gear.POUCHES));
            sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.GHILLIE_SUIT.get()));
            ItemStack pack = new ItemStack(ModItems.BACKPACK.get());
            pack.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(
                    java.util.List.of(new ItemStack(Items.BREAD, 16), new ItemStack(ModItems.MEDKIT.get(), 2), ItemStack.EMPTY,
                            new ItemStack(ModItems.FRAG_GRENADE.get(), 4))));
            sp.getInventory().setItem(1, pack);
            sp.getInventory().setItem(0, new ItemStack(ModItems.BINOCULARS.get()));
            sp.getInventory().selected = 0;
            look(sp, -10.5, -60, 0.5, -10.5, -60, 10);
        }));
        step(10, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(30f);
            mc.player.setXRot(10f);
        });
        step(25, mc -> shot(mc, "gear_player_back"));
        step(2, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step(20, mc -> shot(mc, "gear_player_front"));
        // night: plain, then with the goggles down
        step(5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            server(mc, sp -> {
                sp.serverLevel().setDayTime(18000);
                look(sp, 0.0, -58.4, 2.6, 0.0, -59.0, 6.5);
            });
        });
        step(30, mc -> shot(mc, "gear_night"));
        step(2, mc -> server(mc, de.modernarms.gear.GearEvents::toggleNvg));
        step(20, mc -> shot(mc, "gear_nvg"));
        step(2, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step(20, mc -> shot(mc, "gear_nvg_down"));
        // day again, binoculars on a target 60 blocks off
        step(5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, sp -> {
                de.modernarms.gear.GearEvents.toggleNvg(sp);
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                for (int i = 0; i < 3; i++) {
                    var husk = EntityType.HUSK.create(lvl);
                    husk.moveTo(-12 + i * 2, -60, 62, 180, 0);
                    husk.setNoAi(true);
                    lvl.addFreshEntity(husk);
                }
                look(sp, -10.5, -60, 0.5, -9.9, -60.6, 62);
            });
        });
        step(10, mc -> key(mc.options.keyUse, true));
        step(25, mc -> shot(mc, "gear_bino"));
        step(2, mc -> KeyMapping.click(mc.options.keyAttack.getKey()));
        step(10, mc -> shot(mc, "gear_bino_mark"));
        step(2, mc -> key(mc.options.keyUse, false));
        step(15, mc -> shot(mc, "gear_marked"));
        // open the backpack
        step(2, mc -> mc.player.getInventory().selected = 1);
        step(5, mc -> KeyMapping.click(mc.options.keyUse.getKey()));
        step(20, mc -> shot(mc, "gear_backpack"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void terrainScenes() {
        var K = new Object() {
            void fire(ServerLevel lvl, de.modernarms.vehicle.ShellEntity.Kind kind, double x, double y, double z, double vx, double vy, double vz) {
                lvl.addFreshEntity(new de.modernarms.vehicle.ShellEntity(lvl, null, kind, new net.minecraft.world.phys.Vec3(x, y, z),
                        new net.minecraft.world.phys.Vec3(vx, vy, vz)));
            }
        };
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                // a field of grass on dirt, a brick wall, a plank shed and a stone slab
                for (int x = -14; x <= 14; x++)
                    for (int z = 8; z <= 30; z++) {
                        for (int y = -64; y <= -62; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState());
                        lvl.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.GRASS_BLOCK.defaultBlockState());
                    }
                for (int x = -12; x <= -6; x++)
                    for (int y = -60; y <= -56; y++) {
                        lvl.setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.BRICKS.defaultBlockState());
                        lvl.setBlockAndUpdate(new BlockPos(x, y, 15), Blocks.BRICKS.defaultBlockState());
                    }
                for (int x = 6; x <= 12; x++)
                    for (int y = -60; y <= -57; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, 14), Blocks.OAK_PLANKS.defaultBlockState());
                for (int x = -3; x <= 3; x++)
                    for (int z = 22; z <= 28; z++) lvl.setBlockAndUpdate(new BlockPos(x, -61, z), Blocks.STONE.defaultBlockState());
                look(sp, 0.5, -55, -6, 0.5, -60, 16);
            });
        });
        step(30, mc -> shot(mc, "terrain_before"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            K.fire(lvl, de.modernarms.vehicle.ShellEntity.Kind.RPG, -9.5, -58.5, 6, 0, 0, 4);
            K.fire(lvl, de.modernarms.vehicle.ShellEntity.Kind.AP_120, 9.5, -58.5, 6, 0, 0, 8);
            K.fire(lvl, de.modernarms.vehicle.ShellEntity.Kind.MORTAR_81, -1.5, -50, 12, 0, -2.5, 0);
            K.fire(lvl, de.modernarms.vehicle.ShellEntity.Kind.HE_120, 1.5, -50, 25, 0, -3, 0);
            K.fire(lvl, de.modernarms.vehicle.ShellEntity.Kind.HE_40MM, 9.5, -50, 20, 0, -2, 0);
            K.fire(lvl, de.modernarms.vehicle.ShellEntity.Kind.ARTY, -9.5, -45, 24, 0, -3, 0);
        }));
        step(60, mc -> shot(mc, "terrain_after"));
        step(5, mc -> server(mc, sp -> look(sp, 0.5, -57, 6, -9.5, -58.5, 15)));
        step(25, mc -> shot(mc, "terrain_wall"));
        step(5, mc -> server(mc, sp -> look(sp, 9.5, -57.5, 9, 9.5, -59, 14)));
        step(25, mc -> shot(mc, "terrain_shed"));
        step(5, mc -> server(mc, sp -> look(sp, 0.5, -54, 16, 0, -61, 24)));
        step(25, mc -> shot(mc, "terrain_craters"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void mapScenes() {
        var RT = de.modernarms.vehicle.VehicleType.ROCKET_TRUCK;
        step(20, mc -> {
            mc.options.hideGui = true;
            mc.options.renderDistance().set(12);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                for (int x = -8; x <= 8; x++)
                    for (int z = 94; z <= 106; z++) if ((x + z) % 3 == 0) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.STONE_BRICKS.defaultBlockState());
                for (int x = -4; x <= 4; x++)
                    for (int z = 98; z <= 102; z++)
                        for (int y = -60; y <= -58; y++)
                            if (x == -4 || x == 4 || z == 98 || z == 102) lvl.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
                for (int i = 0; i < 6; i++) {
                    var husk = EntityType.HUSK.create(lvl);
                    husk.moveTo(-5 + i * 2, -60, 96, 0, 0);
                    husk.setNoAi(true);
                    lvl.addFreshEntity(husk);
                }
                spawnVehicle(lvl, RT, 0.5, 10.5, 90f, de.modernarms.vehicle.VehicleUpgrade.TRUCK_FCS);
                sp.teleportTo(lvl, 0.5, -60, 8.0, 0f, 0f);
            });
        });
        step(120, mc -> server(mc, sp -> {
            sp.startRiding(find(sp, e -> e.type == RT), true);
            sp.setGameMode(GameType.SURVIVAL);
        }));
        step(10, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        // map view: starts where the gunner looks, then the mouse pushes the target out to the compound
        step(5, mc -> KeyMapping.click(ModKeysAccess.ability()));
        step(20, mc -> shot(mc, "map_start"));
        for (int i = 0; i < 4; i++) step(1, mc -> mc.player.setXRot(mc.player.getXRot() - 5f));
        step(40, mc -> shot(mc, "map_target"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(30, mc -> key(mc.options.keyAttack, false));
        step(40, mc -> shot(mc, "map_impact1"));
        step(30, mc -> shot(mc, "map_impact2"));
        step(5, mc -> KeyMapping.click(ModKeysAccess.ability()));
        step(15, mc -> shot(mc, "map_back"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void boatScenes() {
        var PB = de.modernarms.vehicle.VehicleType.PATROL_BOAT;
        var LC = de.modernarms.vehicle.VehicleType.LANDING_CRAFT;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                // a lake to the east with a sandy beach on its far shore
                for (int x = 4; x <= 60; x++)
                    for (int z = -16; z <= 16; z++)
                        for (int y = -63; y <= -61; y++)
                            lvl.setBlock(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState(), 2);
                for (int x = 61; x <= 70; x++)
                    for (int z = -16; z <= 16; z++) lvl.setBlock(new BlockPos(x, -61, z), Blocks.SAND.defaultBlockState(), 2);
                spawnVehicle(lvl, PB, 9.5, -3.5, 150f, de.modernarms.vehicle.VehicleUpgrade.PATROL_ARMOR,
                        de.modernarms.vehicle.VehicleUpgrade.PATROL_SEARCHLIGHT, de.modernarms.vehicle.VehicleUpgrade.PATROL_SMOKE);
                spawnVehicle(lvl, LC, 10.5, 5.5, 150f);
                look(sp, 1.5, -60.0, -10.0, 9.5, -60.0, 0.5);
            });
        });
        step(50, mc -> {
            LOG.info("AUTOTEST lineup cam: {} yaw={} pitch={} time={} eyeInWater={}", mc.player.position(), mc.player.getYRot(), mc.player.getXRot(),
                    mc.level.getDayTime(), mc.player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
            shot(mc, "boats_lineup");
        });
        step(5, mc -> server(mc, sp -> look(sp, 2.5, -60.0, 13.0, 9.5, -60.0, 1.0)));
        step(25, mc -> shot(mc, "boats_lineup_back"));
        // the patrol boat at full speed across the lake
        step(5, mc -> server(mc, sp -> {
            for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80)))
                v.discard();
            var b = spawnVehicle(sp.serverLevel(), PB, 8.5, -6.5, -90f, de.modernarms.vehicle.VehicleUpgrade.PATROL_SEARCHLIGHT);
            sp.startRiding(b, true);
        }));
        step(5, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(-120f);
            mc.player.setXRot(15f);
            key(mc.options.keyUp, true);
        });
        step(70, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("AUTOTEST patrol: x={} y={} swimming={} speed={}", v.getX(), v.getY(), v.swimming(), v.speed());
            shot(mc, "boats_patrol_planing");
        });
        step(2, mc -> key(mc.options.keyUp, false));
        // the landing craft runs onto the beach with four soldiers and drops its ramp
        step(30, mc -> server(mc, sp -> {
            sp.stopRiding();
            for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80)))
                v.discard();
            var lc = spawnVehicle(sp.serverLevel(), LC, 50.5, 0.5, -90f, de.modernarms.vehicle.VehicleUpgrade.LANDING_ARMOR);
            sp.startRiding(lc, true);
            for (int i = 0; i < 5; i++) {
                var m = i == 0 ? net.minecraft.world.entity.EntityType.VILLAGER.create(sp.serverLevel())
                        : net.minecraft.world.entity.EntityType.VILLAGER.create(sp.serverLevel());
                m.moveTo(lc.getX(), lc.getY() + 1, lc.getZ());
                ((net.minecraft.world.entity.Mob) m).setNoAi(true);
                sp.serverLevel().addFreshEntity(m);
                m.startRiding(lc, true);
            }
        }));
        step(5, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(-110f);
            mc.player.setXRot(20f);
            key(mc.options.keyUp, true);
        });
        step(60, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("AUTOTEST beach: x={} y={} swimming={} speed={}", v.getX(), v.getY(), v.swimming(), v.speed());
            shot(mc, "boats_beaching");
        });
        step(2, mc -> {
            key(mc.options.keyUp, false);
            server(mc, sp -> {
                var v = (de.modernarms.vehicle.VehicleEntity) sp.getVehicle();
                v.ability(sp, false);
                LOG.info("AUTOTEST ramp: down={} passengers={}", v.rampDown(), v.getPassengers().size());
            });
        });
        step(40, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == LC);
            sp.stopRiding();
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            // the squad walks up the beach out of the picture of the ramp
            int i = 0;
            for (var m : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, v.getBoundingBox().inflate(8), m -> !m.isPassenger()))
                m.teleportTo(v.getX() + 9 + (i % 2), v.getY() + 1, v.getZ() + 4 + i++ * 1.2);
            look(sp, v.getX() + 9, v.getY() + 4.5, v.getZ() - 6, v.getX() + 3.2, v.getY() + 0.8, v.getZ());
        }));
        step(25, mc -> shot(mc, "boats_ramp_down"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Client: turns the drone camera (the player's look) toward a point. */
    private static void aimDrone(Minecraft mc, Vec3 target) {
        var d = de.modernarms.client.vehicle.DroneClient.drone();
        if (d == null) return;
        Vec3 to = target.subtract(d.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
    }

    /** The drone 800 blocks out: the operator sees the land and a marker tower there; back home after the link. */
    /** Chunks on the client round the camera, sections drawn, and chunk traffic since the last call. */
    private static void logDroneLoad(Minecraft mc, String label) {
        var cam = mc.getCameraEntity();
        int r = mc.options.getEffectiveRenderDistance(), have = 0, all = 0;
        int cx = cam.chunkPosition().x, cz = cam.chunkPosition().z;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                all++;
                if (mc.level.hasChunk(cx + dx, cz + dz)) have++;
            }
        int sent = SENT.values().stream().mapToInt(Integer::intValue).sum();
        SENT.clear();
        LOG.info("AUTOTEST dronefar load {} chunks={}/{} sent={} received={} dropped={} stats={}", label, have, all, sent,
                clientChunkLoads, clientChunkUnloads, mc.levelRenderer.getSectionStatistics());
    }

    private static void droneFarScenes() {
        var PR = de.modernarms.vehicle.VehicleType.PREDATOR;
        BlockPos term = new BlockPos(0, -60, 0);
        de.modernarms.vehicle.VehicleEntity[] drone = {null};
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            lvl.setBlockAndUpdate(term, de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get().defaultBlockState());
            spawnVehicle(lvl, PR, 5.5, 4.5, 0f);
            sp.setGameMode(GameType.SURVIVAL);
            sp.teleportTo(lvl, 0.5, -60, -1.3, 0f, 10f);
            LOG.info("AUTOTEST dronefar linked={}", de.modernarms.vehicle.DroneTerminalBlock.connect(sp, term));
            var d = find(sp, e -> e.type == PR);
            drone[0] = d;
            // load the far end, put up a marker there, and send the drone out
            lvl.getChunk(0, 51);
            for (int y = -60; y < -40; y++) lvl.setBlock(new BlockPos(0, y, 830), Blocks.RED_WOOL.defaultBlockState(), 2);
            d.moveTo(0.5, -30, 10.5, 0f, 0f);
            d.launch(0.5, 0.6f);
        }));
        // a fast flight out (four blocks a tick): the land streams in round the drone on the way
        for (int i = 0; i < 195; i++) {
            final int n = i;
            step(1, mc -> {
                server(mc, sp -> {
                    var d = drone[0];
                    d.setPos(d.getX(), -30, d.getZ() + 4);
                    d.launch(0.5, 0.6f);
                });
                if (n % 39 == 38) logDroneLoad(mc, "flight" + n);
            });
        }
        step(60, mc -> server(mc, sp -> {
            var d = drone[0];
            LOG.info("AUTOTEST dronefar: drone at {} alive {} operator {} view {}", d.position(), d.isAlive(), d.operator(), sp.getChunkTrackingView());
        }));
        step(1, mc -> LOG.info("AUTOTEST dronefar: client camera {} at {}, chunk 0/49 {} home chunk {}, drone {} active {}", mc.getCameraEntity(),
                mc.getCameraEntity() == null ? null : mc.getCameraEntity().position(), mc.level.hasChunk(0, 49), mc.level.hasChunk(0, 0),
                de.modernarms.client.vehicle.DroneClient.drone(), de.modernarms.client.vehicle.DroneClient.active()));
        // how quickly the land round the drone arrives and is drawn
        for (int i = 1; i <= 10; i++) {
            final int t = i * 20;
            step(20, mc -> logDroneLoad(mc, "after+" + t));
        }
        step(5, mc -> shot(mc, "dronefar_view"));
        // a while later the chunk builders have caught up everywhere, renderer mods included
        step(400, mc -> shot(mc, "dronefar_view_late"));
        step(5, mc -> server(mc, sp -> drone[0].disconnect("exit")));
        step(120, mc -> {
            server(mc, sp -> LOG.info("AUTOTEST dronefar: home view {}", sp.getChunkTrackingView()));
            shot(mc, "dronefar_home");
        });
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void droneScenes() {
        var PR = de.modernarms.vehicle.VehicleType.PREDATOR;
        BlockPos term = new BlockPos(0, -60, 0);
        Vec3[] centre = {Vec3.ZERO};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                lvl.setBlockAndUpdate(term, de.modernarms.registry.ModBlocks.DRONE_TERMINAL.get().defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.NORTH));
                for (int x = -2; x <= 9; x++)
                    for (int z = -3; z <= 9; z++) lvl.setBlock(new BlockPos(x, -61, z), Blocks.GRAY_CONCRETE.defaultBlockState(), 2);
                spawnVehicle(lvl, PR, 5.5, 4.5, 200f);
                look(sp, -4.5, -57.6, -5.0, 3.5, -60.0, 3.0);
            });
        });
        step(50, mc -> shot(mc, "drone_lineup"));
        step(5, mc -> server(mc, sp -> look(sp, 0.5, -59.3, -2.2, 0.5, -59.6, 0.5)));
        step(25, mc -> shot(mc, "drone_terminal"));
        // at the ground station: link up, then put the drone into its orbit thirty blocks up
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SURVIVAL);
            sp.teleportTo(sp.serverLevel(), 0.5, -60, -1.3, 0f, 10f);
            boolean ok = de.modernarms.vehicle.DroneTerminalBlock.connect(sp, term);
            var d = find(sp, e -> e.type == PR);
            d.moveTo(0.5, -32, -10.5, -90f, 0f);
            d.launch(0.56, 0.7f);
            d.setOrbit(true);
            // the autopilot banks left: the circle's centre lies to the left of the nose
            double r = de.modernarms.vehicle.FixedWing.orbitRadius(0.56, PR.turnRate);
            double yaw = Math.toRadians(d.getYRot());
            centre[0] = new Vec3(d.getX() + Math.cos(yaw) * r, -60, d.getZ() + Math.sin(yaw) * r);
            LOG.info("AUTOTEST drone linked={} centre={} r={}", ok, centre[0], r);
            ServerLevel lvl = sp.serverLevel();
            BlockPos c = BlockPos.containing(centre[0]);
            // a small enemy post: sandbag ring, a jeep and a few soldiers
            for (int x = -4; x <= 4; x++)
                for (int z = -4; z <= 4; z++) {
                    if (Math.abs(x) == 4 || Math.abs(z) == 4)
                        if ((x + z) % 3 != 0) lvl.setBlock(c.offset(x, 0, z), Blocks.SANDSTONE_WALL.defaultBlockState(), 2);
                    lvl.setBlock(c.offset(x, -1, z), Blocks.COARSE_DIRT.defaultBlockState(), 2);
                }
            var jeep = spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, c.getX() + 1.5, c.getZ() + 0.5, 30f);
            jeep.setCustomName(net.minecraft.network.chat.Component.literal("target"));
            for (int i = 0; i < 4; i++) {
                var z = net.minecraft.world.entity.EntityType.PILLAGER.create(lvl);
                z.moveTo(c.getX() - 2.5 + i * 1.3, -60, c.getZ() - 2.5 + (i % 2) * 2, i * 70f, 0f);
                z.setNoAi(true);
                lvl.addFreshEntity(z);
            }
        }));
        step(40, mc -> {
            mc.options.hideGui = false;
            aimDrone(mc, centre[0]);
        });
        step(2, mc -> aimDrone(mc, centre[0]));
        step(2, mc -> {
            var d = de.modernarms.client.vehicle.DroneClient.drone();
            LOG.info("AUTOTEST drone cam: active={} drone={} camera={}", de.modernarms.client.vehicle.DroneClient.active(),
                    d == null ? null : d.position(), mc.getCameraEntity());
            shot(mc, "drone_hud");
        });
        // zoomed in
        step(2, mc -> {
            key(mc.options.keyUse, true);
            aimDrone(mc, centre[0]);
        });
        step(4, mc -> aimDrone(mc, centre[0]));
        step(2, mc -> shot(mc, "drone_zoom"));
        // thermal camera
        step(2, mc -> {
            key(mc.options.keyUse, false);
            server(mc, sp -> find(sp, e -> e.type == PR).toggleLight(sp));
            aimDrone(mc, centre[0]);
        });
        for (int i = 0; i < 14; i++) step(1, mc -> aimDrone(mc, centre[0]));
        step(1, mc -> shot(mc, "drone_thermal"));
        step(2, mc -> {
            server(mc, sp -> find(sp, e -> e.type == PR).toggleLight(sp));
            aimDrone(mc, centre[0]);
        });
        // a Hellfire into the post
        step(2, mc -> {
            aimDrone(mc, centre[0]);
            server(mc, sp -> find(sp, e -> e.type == PR).setFiring(sp, true));
        });
        step(1, mc -> server(mc, sp -> find(sp, e -> e.type == PR).setFiring(sp, false)));
        step(1, mc -> aimDrone(mc, centre[0]));
        step(1, mc -> {
            aimDrone(mc, centre[0]);
            shot(mc, "drone_hellfire");
        });
        for (int i = 0; i < 30; i++) {
            int n = i;
            step(1, mc -> {
                aimDrone(mc, centre[0]);
                if (n == 10 || n == 16) shot(mc, "drone_impact_" + n);
            });
        }
        // the operator lets go: from outside, the drone keeps circling
        step(10, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> find(sp, e -> e.type == PR).disconnect("exit"));
        });
        step(10, mc -> {
            mc.player.getAbilities().flying = true;
            server(mc, sp -> {
                sp.setGameMode(GameType.SPECTATOR);
            });
        });
        for (int i = 0; i < 12; i++) {
            int n = i;
            step(1, mc -> {
                var d = mc.level.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, mc.player.getBoundingBox().inflate(150), e -> e.type == PR)
                        .stream().findFirst().orElse(null);
                if (d == null) return;
                Vec3 f = Vec3.directionFromRotation(0f, d.getYRot());
                Vec3 cam = d.position().add(f.scale(9)).add(f.z * 7, -1.0, -f.x * 7);
                mc.player.setPos(cam.x, cam.y, cam.z);
                Vec3 to = d.position().add(0, 0.6, 0).subtract(cam);
                mc.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                mc.player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
                if (n == 11) {
                    LOG.info("AUTOTEST drone free: {} orbit={} alt={}", d.position(), d.orbiting(), d.getY());
                    shot(mc, "drone_flying");
                }
            });
        }
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Client: the jet the player flies (the client simulates it). */
    private static de.modernarms.vehicle.VehicleEntity jet(Minecraft mc) {
        return mc.player.getVehicle() instanceof de.modernarms.vehicle.VehicleEntity v ? v : null;
    }

    private static void lookAt(Minecraft mc, Vec3 target) {
        Vec3 to = target.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
    }

    /** Close-ups of detonations of growing size: grenade, 70 mm rocket, 120 mm HE, aircraft bomb. */
    private static void explosionScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                for (int x = -20; x <= 20; x++)
                    for (int z = 6; z <= 60; z++) {
                        lvl.setBlock(new BlockPos(x, -62, z), Blocks.DIRT.defaultBlockState(), 2);
                        lvl.setBlock(new BlockPos(x, -61, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    }
            });
        });
        var kinds = new de.modernarms.vehicle.ShellEntity.Kind[]{de.modernarms.vehicle.ShellEntity.Kind.HE_40MM,
                de.modernarms.vehicle.ShellEntity.Kind.ROCKET_70MM, de.modernarms.vehicle.ShellEntity.Kind.HE_120,
                de.modernarms.vehicle.ShellEntity.Kind.BOMB};
        for (var kind : kinds) {
            double dist = kind == de.modernarms.vehicle.ShellEntity.Kind.BOMB ? 24 : 12;
            String n = kind.name().toLowerCase();
            step(10, mc -> server(mc, sp -> look(sp, 0.5, -57.5, 0.5, 0.5, -59.0, dist)));
            step(5, mc -> server(mc, sp -> sp.serverLevel().addFreshEntity(new de.modernarms.vehicle.ShellEntity(sp.serverLevel(), null, kind,
                    new Vec3(0.5, -57.0, dist), new Vec3(0, -2.5, 0)))));
            step(3, mc -> shot(mc, "fx_" + n + "_1"));
            step(6, mc -> shot(mc, "fx_" + n + "_2"));
            step(15, mc -> shot(mc, "fx_" + n + "_3"));
            step(50, mc -> shot(mc, "fx_" + n + "_4"));
            step(80, mc -> {});
        }
    }

    /** The driver's own first-person view in vehicles where someone else works the turret. */
    private static void driverScenes() {
        step(20, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                for (int i = 0; i < 3; i++) spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, -6.5 + i * 6, 30.5, 90f);
            });
        });
        var types = new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.TANK, de.modernarms.vehicle.VehicleType.IFV,
                de.modernarms.vehicle.VehicleType.STRYKER_MGS, de.modernarms.vehicle.VehicleType.GEPARD, de.modernarms.vehicle.VehicleType.PZH2000,
                de.modernarms.vehicle.VehicleType.AAV, de.modernarms.vehicle.VehicleType.MRAP, de.modernarms.vehicle.VehicleType.M270};
        for (var type : types) {
            step(5, mc -> server(mc, sp -> {
                leaveVehicle(sp);
                var v = spawnVehicle(sp.serverLevel(), type, 0.5, 4.5, 0f);
                sp.startRiding(v, true);
                var gunner = de.modernarms.registry.ModEntities.SOLDIER.get().create(sp.serverLevel());
                gunner.moveTo(0.5, -60, 4.5);
                gunner.setNoAi(true);
                sp.serverLevel().addFreshEntity(gunner);
                gunner.startRiding(v, true);
            }));
            step(25, mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                mc.player.setYRot(mc.player.getVehicle().getYRot());
                mc.player.setXRot(5f);
            });
            step(25, mc -> shot(mc, "driver_" + type.name().toLowerCase()));
        }
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Puts the player in the gunner's seat behind an AI driver (vanilla seats a boarding player in front otherwise). */
    private static void boardAsGunner(ServerPlayer sp, de.modernarms.vehicle.VehicleEntity v) {
        var driver = de.modernarms.registry.ModEntities.SOLDIER.get().create(sp.serverLevel());
        driver.moveTo(v.getX(), v.getY(), v.getZ());
        driver.setNoAi(true);
        sp.serverLevel().addFreshEntity(driver);
        driver.startRiding(v, true);
        sp.startRiding(v, true);
        try {
            var f = net.minecraft.world.entity.Entity.class.getDeclaredField("passengers");
            f.setAccessible(true);
            var list = new java.util.ArrayList<>(v.getPassengers());
            java.util.Collections.reverse(list);
            f.set(v, com.google.common.collect.ImmutableList.copyOf(list));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(v));
        } catch (ReflectiveOperationException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void leaveVehicle(ServerPlayer sp) {
        var old = sp.getVehicle();
        sp.stopRiding();
        if (old != null) {
            old.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
            old.discard();
        }
    }

    /**
     * The artillery view: it opens by itself for the gunner, the ellipse slides onto the target as the launcher lays,
     * a wall in front blocks the howitzer's flat fire and the high angle clears it, H swaps to the direct view, the
     * mortar opens it as well.
     */
    private static void artyViewScenes() {
        var RT = de.modernarms.vehicle.VehicleType.ROCKET_TRUCK;
        var PZH = de.modernarms.vehicle.VehicleType.PZH2000;
        var MOR = de.modernarms.vehicle.VehicleType.MORTAR;
        step(20, mc -> {
            mc.options.hideGui = false;
            mc.options.renderDistance().set(14);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                // a compound out on the plain to shell
                for (int x = -6; x <= 6; x++)
                    for (int z = 124; z <= 136; z++)
                        for (int y = -60; y <= -58; y++)
                            if (x == -6 || x == 6 || z == 124 || z == 136) lvl.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.STONE_BRICKS.defaultBlockState());
                sp.teleportTo(lvl, 0.5, -60, 0.5, 0f, 0f);
            });
        });
        // rocket truck, the player at the launcher: the view opens by itself, the ellipse swings onto the target
        step(60, mc -> server(mc, sp -> boardAsGunner(sp, spawnVehicle(sp.serverLevel(), RT, 0.5, 0.5, 0f))));
        step(4, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(6, mc -> {
            shot(mc, "arty_rt_laying");
        });
        step(80, mc -> shot(mc, "arty_rt_on_target"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(30, mc -> key(mc.options.keyAttack, false));
        step(70, mc -> shot(mc, "arty_rt_impact"));
        // H: the direct view (launcher camera) with the hint back
        step(2, mc -> KeyMapping.click(ModKeysAccess.ability()));
        step(15, mc -> shot(mc, "arty_rt_direct"));
        // the howitzer behind a wall: flat fire runs into it, high angle goes over
        step(5, mc -> server(mc, sp -> {
            leaveVehicle(sp);
            ServerLevel lvl = sp.serverLevel();
            for (int x = -12; x <= 12; x++)
                for (int y = -60; y <= -48; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, 22), Blocks.SMOOTH_STONE.defaultBlockState());
            boardAsGunner(sp, spawnVehicle(lvl, PZH, 0.5, 0.5, 0f));
        }));
        step(4, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(120, mc -> shot(mc, "arty_pzh_blocked"));
        step(2, mc -> KeyMapping.click(ModKeysAccess.fireMode()));
        step(140, mc -> shot(mc, "arty_pzh_high"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(4, mc -> key(mc.options.keyAttack, false));
        step(40, mc -> shot(mc, "arty_pzh_shell"));
        step(2, mc -> KeyMapping.click(ModKeysAccess.ability()));
        step(15, mc -> shot(mc, "arty_pzh_direct"));
        // the mortar: sitting down at it opens the view
        step(5, mc -> server(mc, sp -> {
            leaveVehicle(sp);
            var m = spawnVehicle(sp.serverLevel(), MOR, 0.5, -20.5, 0f);
            sp.startRiding(m, true);
        }));
        step(4, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(90, mc -> shot(mc, "arty_mortar"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** First person through the turret: gunner's sights, TV cameras, the launcher camera; zoom and a turret slewing. */
    private static void sightScenes() {
        step(20, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                for (int x = -14; x <= 14; x++)
                    for (int z = -12; z <= 40; z++)
                        lvl.setBlock(new BlockPos(x, -61, z), (x == 0 && (z / 3) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
                // something to aim at
                for (int i = 0; i < 3; i++) spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, -6.5 + i * 6, 30.5, 90f);
            });
        });
        // every vehicle whose turret has a view of its own, new ones included
        for (var type : de.modernarms.vehicle.VehicleType.values()) {
            if (type.sight == de.modernarms.vehicle.VehicleType.Sight.NONE) continue;
            // in an aircraft the player takes the gunner's seat behind an AI pilot; on the ground a lone driver works the turret
            boolean gunnerSeat = type.aircraft;
            String n = type.name().toLowerCase();
            step(5, mc -> server(mc, sp -> {
                var old = sp.getVehicle();
                sp.stopRiding();
                if (old != null) {
                    old.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
                    old.discard();
                }
                var v = spawnVehicle(sp.serverLevel(), type, 0.5, 4.5, 0f);
                if (type.fixedWing) v.setPos(0.5, -40, 4.5);
                if (gunnerSeat) {
                    // a pilot up front, the player takes the gun
                    var pilot = de.modernarms.registry.ModEntities.SOLDIER.get().create(sp.serverLevel());
                    pilot.moveTo(0.5, -60, 4.5);
                    pilot.setNoAi(true);
                    sp.serverLevel().addFreshEntity(pilot);
                    pilot.startRiding(v, true);
                }
                sp.startRiding(v, true);
                if (gunnerSeat) {
                    // vanilla puts a boarding player in front of a non-player: swap back, the player is the gunner
                    try {
                        var f = net.minecraft.world.entity.Entity.class.getDeclaredField("passengers");
                        f.setAccessible(true);
                        var list = new java.util.ArrayList<>(v.getPassengers());
                        java.util.Collections.reverse(list);
                        f.set(v, com.google.common.collect.ImmutableList.copyOf(list));
                        sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(v));
                    } catch (ReflectiveOperationException ex) {
                        throw new RuntimeException(ex);
                    }
                }
            }));
            step(25, mc -> {
                de.modernarms.client.vehicle.ArtilleryView.stop(mc);
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                float yaw = mc.player.getVehicle().getYRot() + (type.sideGuns ? -90f : 0f);
                mc.player.setYRot(yaw);
                mc.player.setXRot(type.sideGuns ? 40f : 3f);
            });
            step(30, mc -> shot(mc, "sight_" + n));
            if (type == de.modernarms.vehicle.VehicleType.TANK) {
                // swing the mouse: the turret lags behind, the marker shows where it is going
                step(1, mc -> mc.player.setYRot(mc.player.getYRot() + 70f));
                step(6, mc -> shot(mc, "sight_tank_slew"));
                step(1, mc -> mc.player.setYRot(mc.player.getYRot() - 70f));
                step(30, mc -> mc.options.keyUse.setDown(true));
                step(12, mc -> shot(mc, "sight_tank_zoom"));
                step(1, mc -> mc.options.keyUse.setDown(false));
            }
        }
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        step(15, mc -> shot(mc, "sight_f5_chase"));
        step(20, mc -> {});
    }

    /** The reloading press on a bench, brass on the ground and the cases in the hotbar. */
    private static void reloadScenes() {
        step(20, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.SURVIVAL);
                for (int x = -4; x <= 4; x++)
                    for (int z = -2; z <= 6; z++)
                        lvl.setBlock(new BlockPos(x, -61, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                lvl.setBlock(new BlockPos(0, -60, 3), de.modernarms.registry.ModBlocks.RELOADING_PRESS.get().defaultBlockState(), 2);
                lvl.setBlock(new BlockPos(1, -60, 3), Blocks.CRAFTING_TABLE.defaultBlockState(), 2);
                var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(lvl);
                zombie.moveTo(-1.5, -60, 2.0);
                zombie.setNoAi(true);
                zombie.setInvisible(true);
                lvl.addFreshEntity(zombie);
                for (int i = 0; i < 6; i++)
                    de.modernarms.reload.Reloading.eject(lvl, zombie, i < 3 ? de.modernarms.gun.Caliber.C556 : de.modernarms.gun.Caliber.G12,
                            new net.minecraft.world.phys.Vec3(-1.5 + (i % 3) * 0.7, -59.8, 1.5 + (i / 3) * 0.6), net.minecraft.world.phys.Vec3.ZERO, 1f);
                sp.getInventory().clearContent();
                int slot = 0;
                for (var c : new de.modernarms.gun.Caliber[]{de.modernarms.gun.Caliber.C9X19, de.modernarms.gun.Caliber.C556,
                        de.modernarms.gun.Caliber.C762X51, de.modernarms.gun.Caliber.C50BMG, de.modernarms.gun.Caliber.G12,
                        de.modernarms.gun.Caliber.C338LM})
                    sp.getInventory().setItem(slot++, new ItemStack(de.modernarms.registry.ModItems.CASINGS.get(c).get(), 24));
                sp.getInventory().setItem(slot++, new ItemStack(net.minecraft.world.item.Items.GUNPOWDER, 16));
                sp.getInventory().setItem(slot, new ItemStack(net.minecraft.world.item.Items.IRON_NUGGET, 16));
                sp.getInventory().selected = 0;
                look(sp, 0.5, -58.4, 0.6, 0.5, -59.6, 3.5);
            });
        });
        step(40, mc -> shot(mc, "reload_press"));
        step(5, mc -> server(mc, sp -> look(sp, 2.6, -58.6, 1.2, -0.8, -60.0, 2.0)));
        step(25, mc -> shot(mc, "reload_brass"));
        step(5, mc -> server(mc, sp -> {
            var pos = new BlockPos(0, -60, 3);
            var st = sp.getInventory().getItem(0);
            de.modernarms.reload.ReloadingPressBlock.press(sp, st, de.modernarms.gun.Caliber.C9X19, sp.serverLevel(), pos);
            look(sp, 0.5, -58.4, 0.6, 0.5, -59.6, 3.5);
        }));
        step(10, mc -> shot(mc, "reload_pressed"));
        step(20, mc -> {});
    }

    /** The view from the driver's seat of every kind of vehicle, and F5 back and forth. */
    /** Close-ups of the B-21 and AC-130 cockpit glazing from outside, a person on the ground for scale. */
    private static void cockpitScenes() {
        Object[][] cases = {
                {de.modernarms.vehicle.VehicleType.B21, new Vec3(0, 5.2, 6.0)},
                {de.modernarms.vehicle.VehicleType.AC130, new Vec3(0, 5.0, 11.0)}};
        Vec3[][] views = {{new Vec3(-7, 3, 8)}, {new Vec3(-11, 0.5, 0)}, {new Vec3(0, 1.5, 12)}, {new Vec3(-3, 5, 2)}};
        String[] viewNames = {"q", "side", "front", "top"};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
            });
        });
        for (Object[] c : cases) {
            var type = (de.modernarms.vehicle.VehicleType) c[0];
            Vec3 t = ((Vec3) c[1]).add(0.5, -60, 0.5);
            String n = type.name().toLowerCase();
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(150))) v.discard();
                for (var a : lvl.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, sp.getBoundingBox().inflate(150))) a.discard();
                spawnVehicle(lvl, type, 0.5, 0.5, 0f);
                var stand = new net.minecraft.world.entity.decoration.ArmorStand(lvl, -2.5, -60, t.z + 1.5);
                stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                lvl.addFreshEntity(stand);
            }));
            for (int i = 0; i < views.length; i++) {
                Vec3 eye = t.add(views[i][0]);
                String vn = viewNames[i];
                step(5, mc -> server(mc, sp -> look(sp, eye.x, eye.y, eye.z, t.x, t.y, t.z)));
                step(i == 0 ? 50 : 20, mc -> shot(mc, "cockpit_" + n + "_" + vn));
            }
        }
        step(10, mc -> {});
    }

    /**
     * Size check: the aircraft in a row beside the jeep, the IFV and the tank, side on, then the AC-130 and the
     * B-21 beside them, and the same from above.
     */
    private static void sizeScenes() {
        de.modernarms.vehicle.VehicleType[][] rows = {
                {de.modernarms.vehicle.VehicleType.JEEP, de.modernarms.vehicle.VehicleType.IFV, de.modernarms.vehicle.VehicleType.TANK,
                        de.modernarms.vehicle.VehicleType.HELICOPTER, de.modernarms.vehicle.VehicleType.A10,
                        de.modernarms.vehicle.VehicleType.F35, de.modernarms.vehicle.VehicleType.EUROFIGHTER,
                        de.modernarms.vehicle.VehicleType.PREDATOR},
                {de.modernarms.vehicle.VehicleType.JEEP, de.modernarms.vehicle.VehicleType.IFV, de.modernarms.vehicle.VehicleType.TANK,
                        de.modernarms.vehicle.VehicleType.AC130, de.modernarms.vehicle.VehicleType.B21}};
        String[] names = {"sizes_jets", "sizes_big"};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
            });
        });
        for (int r = 0; r < rows.length; r++) {
            var row = rows[r];
            String n = names[r];
            double[] mid = {0};
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(150))) v.discard();
                double x = 0;
                for (var t : row) {
                    // side on, nose to the left of the camera, a gap of six blocks between them
                    spawnVehicle(lvl, t, x + t.length / 2 + 0.5, 0.5, 90f);
                    x += t.length + 6;
                }
                mid[0] = x / 2;
                look(sp, mid[0], -60 + x * 0.12, -x * 0.62, mid[0], -58, 0.5);
            }));
            step(60, mc -> shot(mc, n));
            step(5, mc -> server(mc, sp -> look(sp, mid[0] - 2, -60 + mid[0] * 1.5, -mid[0] * 0.45, mid[0], -60, 0.5)));
            step(30, mc -> shot(mc, n + "_above"));
        }
        step(10, mc -> {});
    }

    private static void povScenes() {
        de.modernarms.vehicle.VehicleType[] types = {
                de.modernarms.vehicle.VehicleType.IFV, de.modernarms.vehicle.VehicleType.MRAP, de.modernarms.vehicle.VehicleType.ROCKET_TRUCK,
                de.modernarms.vehicle.VehicleType.M270, de.modernarms.vehicle.VehicleType.AAV, de.modernarms.vehicle.VehicleType.JEEP,
                de.modernarms.vehicle.VehicleType.A10, de.modernarms.vehicle.VehicleType.AC130, de.modernarms.vehicle.VehicleType.HELICOPTER,
                de.modernarms.vehicle.VehicleType.F35, de.modernarms.vehicle.VehicleType.EUROFIGHTER, de.modernarms.vehicle.VehicleType.B21};
        step(20, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                for (int x = -12; x <= 12; x++)
                    for (int z = -12; z <= 30; z++)
                        lvl.setBlock(new BlockPos(x, -61, z), (x == 0 && (z / 3) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
            });
        });
        for (var type : types) {
            String n = type.name().toLowerCase();
            step(5, mc -> server(mc, sp -> {
                var old = sp.getVehicle();
                sp.stopRiding();
                if (old != null) old.discard();
                var v = spawnVehicle(sp.serverLevel(), type, 0.5, 4.5, 0f);
                sp.startRiding(v, true);
            }));
            step(15, mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                mc.player.setYRot(mc.player.getVehicle().getYRot());
                mc.player.setXRot(8f);
            });
            step(15, mc -> {
                var v = mc.player.getVehicle();
                LOG.info("AUTOTEST pov {} eye above vehicle: {}", n, mc.player.getEyePosition().subtract(v.position()));
                shot(mc, "pov_" + n);
            });
            if (type.aircraft) {
                step(3, mc -> mc.player.setXRot(35f));
                step(10, mc -> shot(mc, "pov_" + n + "_down"));
                step(3, mc -> {
                    mc.options.hideGui = true;
                    mc.player.setXRot(0f);
                });
                step(10, mc -> shot(mc, "pov_" + n + "_level"));
                step(3, mc -> mc.options.hideGui = false);
            }
        }
        // F5 aboard: chase camera, then (skipping the view from the front) straight back to the cockpit
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        step(10, mc -> shot(mc, "pov_f5_chase"));
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        step(10, mc -> shot(mc, "pov_f5_back_to_cockpit"));
        step(20, mc -> {});
    }

    private static void gunshipScenes() {
        var G = de.modernarms.vehicle.VehicleType.AC130;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                for (int x = -8; x <= 14; x++)
                    for (int z = -12; z <= 40; z++)
                        lvl.setBlock(new BlockPos(x, -61, z), (x == 3 && (z / 3) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
                spawnVehicle(lvl, G, 3.5, 6.5, 200f);
                look(sp, 13.0, -56.0, 18.0, 3.5, -59.0, 6.5);
            });
        });
        step(50, mc -> shot(mc, "gunship_parked"));
        step(5, mc -> server(mc, sp -> look(sp, 10.0, -57.5, -4.0, 3.5, -59.5, 6.5)));
        step(25, mc -> shot(mc, "gunship_port"));
        step(5, mc -> server(mc, sp -> look(sp, -6.0, -55.0, 0.0, 3.5, -59.0, 6.5)));
        step(25, mc -> shot(mc, "gunship_starboard"));
        // inside: the flight deck and the gun deck (seat 0 is the only one a lone player gets)
        step(5, mc -> server(mc, sp -> {
            var v = sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(40)).get(0);
            sp.startRiding(v, true);
        }));
        step(15, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.setYRot(mc.player.getVehicle().getYRot());
            mc.player.setXRot(10f);
        });
        step(10, mc -> shot(mc, "gunship_flightdeck"));
        step(2, mc -> {
            mc.player.setYRot(mc.player.getVehicle().getYRot() - 80f);
            mc.player.setXRot(30f);
        });
        step(10, mc -> shot(mc, "gunship_flightdeck_left"));
        // over a column of tanks: the autopilot circles, the guns fire out of the left side
        step(5, mc -> server(mc, sp -> {
            var old = sp.getVehicle();
            sp.stopRiding();
            if (old != null) old.discard();
            ServerLevel lvl = sp.serverLevel();
            for (int x = -30; x <= 40; x++)
                for (int z = -30; z <= 60; z++)
                    if (lvl.getBlockState(new BlockPos(x, -61, z)).isAir()) lvl.setBlock(new BlockPos(x, -61, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            for (int i = 0; i < 3; i++) spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, -16.5 + i * 5, 14.5, 90f);
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            sp.setGameMode(GameType.SURVIVAL);
            var g = spawnVehicle(lvl, G, 8.5, -6.5, 0f);
            g.setPos(8.5, -36, -6.5);
            g.setFuel(200f);
            g.setOrbit(true);
            for (var w : g.weapons()) g.setAmmo(w, w.capacity);
            sp.startRiding(g, true);
        }));
        step(3, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var v = jet(mc);
            v.setPos(8.5, -36, -6.5);
            v.launch(v.type.maxSpeed * 0.85, 0.85f);
            v.setOrbit(true);
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(40, mc -> shot(mc, "gunship_orbit"));
        step(2, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            var v = jet(mc);
            mc.player.setYRot(v.getYRot() - 85f);
            mc.player.setXRot(40f);
        });
        step(6, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, true)));
        step(14, mc -> shot(mc, "gunship_gatling"));
        step(2, mc -> server(mc, sp -> {
            var v = (de.modernarms.vehicle.VehicleEntity) sp.getVehicle();
            v.setFiring(sp, false);
            while (v.currentWeapon() != de.modernarms.vehicle.VehicleWeapon.HOWITZER_105) v.cycleWeapon(sp);
        }));
        step(14, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, true)));
        step(18, mc -> shot(mc, "gunship_howitzer"));
        step(2, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, false)));
        step(2, mc -> {
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        step(20, mc -> shot(mc, "gunship_orbit_2"));
        step(20, mc -> {});
    }

    private static void jetScenes2() {
        var E = de.modernarms.vehicle.VehicleType.EUROFIGHTER;
        var B = de.modernarms.vehicle.VehicleType.B21;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                for (int x = -10; x <= 14; x++)
                    for (int z = -12; z <= 60; z++)
                        lvl.setBlock(new BlockPos(x, -61, z), (x == 3 && (z / 3) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
                spawnVehicle(lvl, E, -2.5, 4.5, 150f);
                spawnVehicle(lvl, B, 8.5, 5.5, 210f);
                look(sp, 3.0, -56.5, 20.0, 3.0, -59.8, 4.0);
            });
        });
        step(50, mc -> shot(mc, "jets2_lineup"));
        step(5, mc -> server(mc, sp -> look(sp, -6.0, -57.5, -6.0, -2.5, -59.5, 4.5)));
        step(25, mc -> shot(mc, "jets2_typhoon_back"));
        step(5, mc -> server(mc, sp -> look(sp, 16.0, -55.5, -2.0, 8.5, -59.5, 5.5)));
        step(25, mc -> shot(mc, "jets2_b21_back"));
        step(5, mc -> server(mc, sp -> look(sp, -9.0, -59.0, 9.0, -2.5, -59.6, 4.5)));
        step(25, mc -> shot(mc, "jets2_typhoon_side"));
        // the pilot's view from each cockpit, parked on the runway
        for (var t : new de.modernarms.vehicle.VehicleType[]{E, B, de.modernarms.vehicle.VehicleType.F35, de.modernarms.vehicle.VehicleType.A10}) {
            de.modernarms.vehicle.VehicleEntity[] jv = {null};
            step(5, mc -> server(mc, sp -> {
                sp.stopRiding();
                for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
                jv[0] = spawnVehicle(sp.serverLevel(), t, 3.5, 20.5, 0f);
                sp.startRiding(jv[0], true);
            }));
            step(15, mc -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
                mc.player.setYRot(0f);
                mc.player.setXRot(12f);
            });
            step(10, mc -> shot(mc, "jets2_cockpit_" + t.id));
            step(2, mc -> mc.player.setXRot(35f));
            step(8, mc -> shot(mc, "jets2_cockpit_" + t.id + "_down"));
        }
        step(5, mc -> server(mc, sp -> {
            sp.stopRiding();
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
        }));
        // the Eurofighter in flight with the afterburner lit
        step(5, mc -> server(mc, sp -> {
            for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            sp.setGameMode(GameType.SURVIVAL);
            var f = spawnVehicle(sp.serverLevel(), E, 3.5, -40.5, 0f);
            f.setPos(3.5, -34, -40.5);
            sp.startRiding(f, true);
        }));
        step(3, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var v = jet(mc);
            v.setPos(3.5, -34, -40.5);
            v.launch(1.8, 1f);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
            server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).ability(sp, false));
        });
        step(25, mc -> shot(mc, "jets2_typhoon_flight"));
        step(2, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        step(8, mc -> {
            mc.options.hideGui = false;
            shot(mc, "jets2_typhoon_hud");
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        step(2, mc -> mc.player.setYRot(-40f));
        step(12, mc -> shot(mc, "jets2_typhoon_bank"));
        // the B-21 over the field, bay open
        step(5, mc -> server(mc, sp -> {
            var old = sp.getVehicle();
            sp.stopRiding();
            if (old != null) old.discard();
            var b = spawnVehicle(sp.serverLevel(), B, 3.5, -40.5, 0f);
            b.setPos(3.5, -30, -40.5);
            b.setAmmo(de.modernarms.vehicle.VehicleWeapon.BOMB_BAY, 16);
            sp.startRiding(b, true);
        }));
        step(3, mc -> {
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var v = jet(mc);
            v.setPos(3.5, -30, -40.5);
            v.launch(1.4, 0.9f);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
        });
        step(20, mc -> shot(mc, "jets2_b21_flight"));
        step(2, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, true)));
        step(25, mc -> shot(mc, "jets2_b21_drop"));
        step(2, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, false)));
        step(30, mc -> {
            mc.player.setXRot(60f);
            shot(mc, "jets2_b21_drop_down");
        });
        step(30, mc -> shot(mc, "jets2_b21_impacts"));
        step(20, mc -> {});
    }

    private static void jetScenes() {
        var F = de.modernarms.vehicle.VehicleType.F35;
        var A = de.modernarms.vehicle.VehicleType.A10;
        Vec3[] target = {Vec3.ZERO};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                // a runway with its centre line
                for (int x = -6; x <= 12; x++)
                    for (int z = -12; z <= 60; z++)
                        lvl.setBlock(new BlockPos(x, -61, z), (x == 3 && (z / 3) % 2 == 0 ? Blocks.WHITE_CONCRETE : Blocks.GRAY_CONCRETE).defaultBlockState(), 2);
                spawnVehicle(lvl, A, -0.5, 4.5, 160f);
                spawnVehicle(lvl, F, 7.5, 3.5, 200f);
                look(sp, 3.5, -57.0, 18.0, 3.5, -59.8, 4.0);
            });
        });
        step(50, mc -> shot(mc, "jets_lineup"));
        step(5, mc -> server(mc, sp -> look(sp, -7.0, -58.6, -3.0, 3.0, -59.5, 4.0)));
        step(25, mc -> shot(mc, "jets_lineup_back"));
        // the F-35 in flight: chase camera and the pilot's HUD
        step(5, mc -> server(mc, sp -> {
            for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            sp.setGameMode(GameType.SURVIVAL);
            var f = spawnVehicle(sp.serverLevel(), F, 3.5, -40.5, 0f);
            f.setPos(3.5, -34, -40.5);
            sp.startRiding(f, true);
            // a few targets on the ground ahead
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < 3; i++) spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, -6.5 + i * 9, 150.5 + i * 4, 180f);
        }));
        step(3, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.options.hideGui = false;
            var v = jet(mc);
            // (the client flies it: it has to be put up in the air here too)
            v.setPos(3.5, -34, -40.5);
            v.launch(1.5, 0.85f);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
        });
        step(30, mc -> {
            var v = jet(mc);
            LOG.info("AUTOTEST f35: pos={} speed={} throttle={} alt={}", v.position(), v.speed(), v.throttle, v.altitude);
            shot(mc, "jet_f35_flight");
        });
        // the pilot looks left: the jet banks round after the view
        step(2, mc -> mc.player.setYRot(-50f));
        step(14, mc -> {
            var v = jet(mc);
            LOG.info("AUTOTEST f35 bank: yaw={} roll={}", v.getYRot(), v.tiltRoll);
            shot(mc, "jet_f35_bank");
        });
        // afterburner at full throttle
        step(2, mc -> {
            var v = jet(mc);
            mc.player.setYRot(v.getYRot());
            v.throttle = 1f;
            server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).ability(sp, false));
        });
        step(20, mc -> {
            var v = jet(mc);
            LOG.info("AUTOTEST afterburner: on={} burning={} speed={}", v.afterburnerOn(), v.afterburning(), v.speed());
        });
        step(3, mc -> shot(mc, "jet_afterburner"));
        // heat seeker: a phantom ahead, the seeker locks on, fox two
        step(2, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server(mc, sp -> {
                var v = (de.modernarms.vehicle.VehicleEntity) sp.getVehicle();
                while (v.currentWeapon() != de.modernarms.vehicle.VehicleWeapon.AAM) v.cycleWeapon(sp);
                Vec3 ahead = v.position().add(Vec3.directionFromRotation(0f, v.getYRot()).scale(70)).add(6, 6, 0);
                var ph = net.minecraft.world.entity.EntityType.PHANTOM.create(sp.serverLevel());
                ph.moveTo(ahead.x, ahead.y, ahead.z);
                ph.setNoAi(true);
                sp.serverLevel().addFreshEntity(ph);
                target[0] = ahead;
            });
        });
        for (int i = 0; i < 8; i++) step(1, mc -> lookAt(mc, target[0]));
        step(1, mc -> shot(mc, "jet_lock"));
        step(1, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, true)));
        step(1, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, false)));
        for (int i = 0; i < 6; i++) step(1, mc -> lookAt(mc, target[0]));
        step(1, mc -> shot(mc, "jet_aam"));
        for (int i = 0; i < 10; i++) step(1, mc -> lookAt(mc, target[0]));
        step(1, mc -> shot(mc, "jet_aam_hit"));
        // the A-10 on a bomb run: the sight shows where the bomb lands
        step(5, mc -> server(mc, sp -> {
            var old = sp.getVehicle();
            sp.stopRiding();
            if (old != null) old.discard();
            var a = spawnVehicle(sp.serverLevel(), A, 3.5, 60.5, 0f);
            a.setPos(3.5, -38, 60.5);
            sp.startRiding(a, true);
            while (a.currentWeapon() != de.modernarms.vehicle.VehicleWeapon.BOMB) a.cycleWeapon(sp);
        }));
        step(3, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var v = jet(mc);
            v.setPos(3.5, -38, 60.5);
            v.launch(1.1, 0.8f);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
        });
        step(25, mc -> {
            // a shallow dive onto the target
            mc.player.setXRot(6f);
            var v = jet(mc);
            LOG.info("AUTOTEST a10: pos={} speed={} alt={}", v.position(), v.speed(), v.altitude);
        });
        step(2, mc -> shot(mc, "jet_a10_ccip"));
        step(1, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, true)));
        step(2, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, false)));
        step(6, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        step(2, mc -> shot(mc, "jet_a10_drop"));
        step(30, mc -> shot(mc, "jet_bomb_impact"));
        // GAU-8 strafing the tanks
        step(5, mc -> server(mc, sp -> {
            var old = sp.getVehicle();
            sp.stopRiding();
            if (old != null) old.discard();
            var a = spawnVehicle(sp.serverLevel(), A, 3.5, 95.5, 0f);
            a.setPos(3.5, -46, 95.5);
            sp.startRiding(a, true);
        }));
        step(3, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var v = jet(mc);
            v.setPos(3.5, -46, 95.5);
            v.launch(1.0, 0.7f);
            lookAt(mc, new Vec3(3.5, -60, 155));
        });
        step(4, mc -> {
            lookAt(mc, new Vec3(3.5, -60, 155));
            server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, true));
        });
        for (int i = 0; i < 12; i++) step(1, mc -> lookAt(mc, new Vec3(3.5, -60, 155)));
        step(1, mc -> shot(mc, "jet_gau8"));
        step(3, mc -> server(mc, sp -> ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).setFiring(sp, false)));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void groundVehicleScenes2() {
        var PZ = de.modernarms.vehicle.VehicleType.PZH2000;
        var MR = de.modernarms.vehicle.VehicleType.M270;
        var AA = de.modernarms.vehicle.VehicleType.AAV;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                // a lake to the east: 4 deep, with a ramp up out of it at the far end
                for (int x = 14; x <= 44; x++)
                    for (int z = -8; z <= 14; z++)
                        for (int y = -64; y <= -61; y++)
                            lvl.setBlock(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState(), 2);
                spawnVehicle(lvl, PZ, -8.5, 6.5, 200f, de.modernarms.vehicle.VehicleUpgrade.PZH_FCS);
                spawnVehicle(lvl, MR, 0.5, 6.5, 200f, de.modernarms.vehicle.VehicleUpgrade.M270_CRANE);
                spawnVehicle(lvl, AA, 9.5, 6.5, 200f, de.modernarms.vehicle.VehicleUpgrade.AAV_SMOKE);
                look(sp, -0.5, -55.5, -10.0, 0.0, -59.5, 6.5);
            });
        });
        step(40, mc -> shot(mc, "gv2_lineup_front"));
        step(5, mc -> server(mc, sp -> look(sp, 3.0, -55.0, 22.0, 0.0, -59.5, 6.5)));
        step(25, mc -> shot(mc, "gv2_lineup_back"));
        // fire positions: howitzer laid for a high-angle shot, launcher raised
        step(5, mc -> server(mc, sp -> {
            var pz = find(sp, e -> e.type == PZ);
            var m = find(sp, e -> e.type == MR);
            pz.turretYaw = pz.prevTurretYaw = pz.getYRot() - 40f;
            pz.gunPitch = pz.prevGunPitch = 55f;
            m.turretYaw = m.prevTurretYaw = m.getYRot() + 180f;
            m.gunPitch = m.prevGunPitch = 35f;
            look(sp, -18.0, -55.0, -6.0, -3.0, -58.5, 6.5);
        }));
        step(30, mc -> shot(mc, "gv2_fire_positions"));
        // the amphibian drives into the lake and swims
        step(5, mc -> server(mc, sp -> {
            for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(60)))
                v.discard();
            var a = spawnVehicle(sp.serverLevel(), AA, 8.5, 2.5, -90f, de.modernarms.vehicle.VehicleUpgrade.AAV_SMOKE);
            a.setFuel(100f);
            sp.startRiding(a, true);
        }));
        step(5, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(-60f);
            mc.player.setXRot(20f);
            key(mc.options.keyUp, true);
        });
        step(120, mc -> {
            var v = mc.player.getVehicle();
            LOG.info("AUTOTEST swim: x={} y={} swimming={} speed={}", v.getX(), v.getY(),
                    ((de.modernarms.vehicle.VehicleEntity) v).swimming(), ((de.modernarms.vehicle.VehicleEntity) v).speed());
            shot(mc, "gv2_swimming");
        });
        step(60, mc -> {
            var v = mc.player.getVehicle();
            LOG.info("AUTOTEST swim2: x={} y={}", v.getX(), v.getY());
            mc.options.hideGui = false;
        });
        step(5, mc -> shot(mc, "gv2_swimming_hud"));
        step(2, mc -> key(mc.options.keyUp, false));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void groundVehicleScenes() {
        var MR = de.modernarms.vehicle.VehicleType.MRAP;
        var FE = de.modernarms.vehicle.VehicleType.FENNEK;
        var ST = de.modernarms.vehicle.VehicleType.STRYKER_MGS;
        var GE = de.modernarms.vehicle.VehicleType.GEPARD;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, MR, -9.5, 6.5, 200f);
                spawnVehicle(lvl, FE, -3.0, 6.5, 200f);
                spawnVehicle(lvl, ST, 3.5, 6.5, 200f);
                spawnVehicle(lvl, GE, 10.5, 6.5, 200f);
                look(sp, 1.0, -55.5, -9.0, 1.0, -59.5, 6.5);
            });
        });
        step(40, mc -> shot(mc, "gv_lineup_front"));
        step(5, mc -> server(mc, sp -> look(sp, 4.0, -55.0, 22.0, 1.0, -59.5, 6.5)));
        step(25, mc -> shot(mc, "gv_lineup_back"));
        // upgrades, mast up, radar running
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(60))) v.discard();
            spawnVehicle(lvl, MR, -9.5, 6.5, 160f, de.modernarms.vehicle.VehicleUpgrade.MRAP_SMOKE, de.modernarms.vehicle.VehicleUpgrade.MRAP_SEARCHLIGHT);
            var f = spawnVehicle(lvl, FE, -3.0, 6.5, 160f, de.modernarms.vehicle.VehicleUpgrade.FENNEK_CAMO, de.modernarms.vehicle.VehicleUpgrade.FENNEK_SMOKE);
            spawnVehicle(lvl, ST, 3.5, 6.5, 160f, de.modernarms.vehicle.VehicleUpgrade.STRYKER_SLAT, de.modernarms.vehicle.VehicleUpgrade.STRYKER_SMOKE);
            var g = spawnVehicle(lvl, GE, 10.5, 6.5, 160f, de.modernarms.vehicle.VehicleUpgrade.GEPARD_SMOKE, de.modernarms.vehicle.VehicleUpgrade.GEPARD_CAMO);
            f.ability(sp, true);
            g.ability(sp, true);
            look(sp, -2.0, -55.0, -8.0, 1.0, -59.5, 6.5);
        }));
        step(40, mc -> shot(mc, "gv_upgrades"));
        // Gepard gunner: guns up at a hovering blaze, radar picks it up
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var g = find(sp, e -> e.type == GE);
            g.setAmmo(de.modernarms.vehicle.VehicleWeapon.FLAK, 300);
            var blaze = EntityType.BLAZE.create(lvl);
            blaze.moveTo(30.5, -40, 40.5, 0, 0);
            blaze.setNoAi(true);
            lvl.addFreshEntity(blaze);
            sp.startRiding(g, true);
        }));
        step(5, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            var g = mc.player.getVehicle();
            double dx = 30.5 - g.getX(), dz = 40.5 - g.getZ(), dy = -39 - (g.getY() + 2.4);
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
        });
        step(50, mc -> {
            mc.options.hideGui = false;
        });
        step(5, mc -> shot(mc, "gv_gepard_aim"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(12, mc -> shot(mc, "gv_gepard_fire"));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Every armoured ground vehicle seen from the front left and the front right, close up: is the nose closed? */
    private static void frontScenes() {
        de.modernarms.vehicle.VehicleType[] list = {de.modernarms.vehicle.VehicleType.WIESEL, de.modernarms.vehicle.VehicleType.FENNEK,
                de.modernarms.vehicle.VehicleType.TANK, de.modernarms.vehicle.VehicleType.IFV, de.modernarms.vehicle.VehicleType.STRYKER_MGS,
                de.modernarms.vehicle.VehicleType.GEPARD, de.modernarms.vehicle.VehicleType.PZH2000, de.modernarms.vehicle.VehicleType.M270,
                de.modernarms.vehicle.VehicleType.AAV, de.modernarms.vehicle.VehicleType.MRAP};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
            });
        });
        for (var t : list) {
            double d = t.length * 0.75 + 1.5;
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
                spawnVehicle(lvl, t, 0.5, 6.5, 180f);
                look(sp, -d * 0.7, -60 + t.height * 0.75, 6.5 - d, 0.5, -60 + t.height * 0.35, 6.5 - t.length * 0.3);
            }));
            step(30, mc -> shot(mc, "front_" + t.name().toLowerCase() + "_l"));
            step(5, mc -> server(mc, sp -> look(sp, d * 0.7 + 1, -60 + t.height * 0.45, 6.5 - d, 0.5, -60 + t.height * 0.35, 6.5 - t.length * 0.3)));
            step(20, mc -> shot(mc, "front_" + t.name().toLowerCase() + "_r"));
        }
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Night: an illumination grenade lights up a few vehicles; then an incendiary burning on the ground. */
    private static final net.minecraft.nbt.CompoundTag[] MENU = new net.minecraft.nbt.CompoundTag[1];

    /** The mission page of the situation table: the offers of the day, then one taken on. */
    private static void missionScenes() {
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            var d = de.modernarms.fob.Missions.data(lvl);
            d.offers.clear();
            d.active = null;
            int[][] at = {{-180, 140}, {230, -60}, {40, 310}};
            var types = de.modernarms.fob.Missions.Type.values();
            for (int i = 0; i < 3; i++) {
                var m = new de.modernarms.fob.Missions.Mission();
                m.type = types[i];
                m.target = new BlockPos(at[i][0], 64, at[i][1]);
                m.squad = 5 + i;
                m.emeralds = 18 + 3 * i;
                m.blueprint = i != 1;
                d.offers.add(m);
            }
            var t = new net.minecraft.nbt.CompoundTag();
            t.put("missions", de.modernarms.fob.Missions.menu(lvl));
            MENU[0] = t;
        }));
        step(5, mc -> mc.setScreen(new de.modernarms.client.MissionScreen(BlockPos.ZERO, MENU[0])));
        step(20, mc -> shot(mc, "missions_offers"));
        step(5, mc -> server(mc, sp -> {
            de.modernarms.fob.Missions.accept(sp, 2);
            var t = new net.minecraft.nbt.CompoundTag();
            t.put("missions", de.modernarms.fob.Missions.menu(sp.serverLevel()));
            MENU[0] = t;
        }));
        step(5, mc -> mc.setScreen(new de.modernarms.client.MissionScreen(BlockPos.ZERO, MENU[0])));
        step(20, mc -> shot(mc, "missions_active"));
        step(5, mc -> server(mc, sp -> de.modernarms.fob.Missions.data(sp.serverLevel()).active = null));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /**
     * The finish: the situation table's tabs (build, situation with the plan, guard, depot), the new missions (offers,
     * the convoy on its way and its ambush, the airdrop from a helicopter, the village waves), a new mercenary camp,
     * radio calls, and the field manual with pictures.
     */
    /** Plan point to world, on the server. */
    private static BlockPos planAt(ServerLevel lvl, int x, int y, int z) {
        return de.modernarms.fob.FobManager.world(lvl, x, y, z);
    }

    private static void lookPlan(ServerPlayer sp, double[] v) {
        ServerLevel lvl = sp.serverLevel();
        BlockPos a = planAt(lvl, 0, 0, 0);
        BlockPos e = planAt(lvl, (int) v[0], 0, (int) v[2]), t = planAt(lvl, (int) v[3], 0, (int) v[5]);
        look(sp, e.getX() + 0.5 + (v[0] % 1), a.getY() + v[1], e.getZ() + 0.5 + (v[2] % 1), t.getX() + 0.5, a.getY() + v[4], t.getZ() + 0.5);
    }

    /**
     * Out in the field and life in the base: the day of the soldiers (falling in at the flag, lunch in the day room, the
     * range, the bunks), a loudspeaker on a mast with an announcement; out in the land a crash site, a buried cache with
     * its note, tracks in the sand, birds flying up, a wreck under water seen through a diving mask, and the map.
     */
    private static void fieldScenes() {
        BlockPos[] at = new BlockPos[6];
        step(20, mc -> {
            mc.options.renderDistance().set(10);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(1500);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        for (String b : new String[]{"barracks_1", "motor_pool_1", "range_1", "power_1"}) {
            step(5, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), b)));
            waitFob(b, 120);
        }
        // eight soldiers, left standing on the parade ground; the loudspeakers go up on the masts
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            for (int i = 0; i < 8; i++) {
                BlockPos p = planAt(lvl, 108 + (i % 4) * 2, 0, 36 + (i / 4) * 2);
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                s.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0f, 0f);
                s.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(p), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
                s.setOwner(sp);
                s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ModItems.GUNS.get(i % 2 == 0 ? "m4a1" : "g36").get().createFull());
                lvl.addFreshEntity(s);
                s.orderHold(s.position());
            }
            LOG.info("field: stages {}", de.modernarms.fob.FobManager.stages(lvl));
            lookPlan(sp, new double[]{108, 6, 44, 116, 1, 29});
        }));
        step(260, mc -> server(mc, sp -> {
            LOG.info("field: speakers {}", de.modernarms.fob.FobRadio.get(sp.serverLevel()).speakers);
            sp.serverLevel().setDayTime(23950);
        }));
        // six o'clock: reveille, then falling in at the flag
        step(80, mc -> server(mc, sp -> sp.serverLevel().setDayTime(300)));
        step(400, mc -> server(mc, sp -> lookPlan(sp, new double[]{106, 4, 34, 116, 1, 29})));
        clean(30, "field_muster");
        // lunch: the announcement over the loudspeaker on the mast
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                sp.serverLevel().setDayTime(5500);
                lookPlan(sp, new double[]{91.5, 7.2, 41.5, 89, 6, 39});
            });
        });
        clean(50, "field_speaker");
        step(5, mc -> mc.options.hideGui = true);
        step(400, mc -> server(mc, sp -> lookPlan(sp, new double[]{139.5, 2.4, 25.5, 132, 0.6, 20})));
        clean(40, "field_meal");
        // afternoon duty: the range
        step(5, mc -> server(mc, sp -> sp.serverLevel().setDayTime(7100)));
        step(900, mc -> server(mc, sp -> lookPlan(sp, new double[]{162.5, 2.1, 12.5, 180, 1, 17})));
        step(1, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var s : lvl.getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, new net.minecraft.world.phys.AABB(planAt(lvl, 95, 0, 40)).inflate(200)))
                LOG.info("field: {} {} at {} duty {} sleeping {} nav {}", "range", s.getId(), s.blockPosition(), de.modernarms.fob.FobLife.duty(s), s.isSleeping(), s.getNavigation().isDone());
        }));
        clean(40, "field_range");
        // night: the bunks
        step(5, mc -> server(mc, sp -> sp.serverLevel().setDayTime(16100)));
        step(600, mc -> server(mc, sp -> lookPlan(sp, new double[]{121.5, 6.8, 26.5, 109, 5, 21})));
        step(1, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var s : lvl.getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, new net.minecraft.world.phys.AABB(planAt(lvl, 95, 0, 40)).inflate(200)))
                LOG.info("field: {} {} at {} duty {} sleeping {} nav {}", "bunks", s.getId(), s.blockPosition(), de.modernarms.fob.FobLife.duty(s), s.isSleeping(), s.getNavigation().isDone());
        }));
        clean(40, "field_bunks");
        // out in the land, west of the base: a crash site
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(4000);
            at[0] = groundAt(lvl, planAt(lvl, -90, 0, 40));
            var ev = new de.modernarms.world.WorldEvents.Event();
            ev.type = de.modernarms.world.WorldEvents.Type.CRASH;
            ev.pos = at[0];
            ev.until = lvl.getGameTime() + 24000;
            de.modernarms.world.WorldEvents.get(lvl).events.add(ev);
            sp.teleportTo(lvl, at[0].getX() + 16.5, at[0].getY() + 7, at[0].getZ() + 12.5, 0f, 20f);
        }));
        step(200, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var ev = de.modernarms.world.WorldEvents.get(lvl).events.getLast();
            if (!ev.placed) de.modernarms.world.WorldEvents.place(lvl, ev);
            for (var m : lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, new net.minecraft.world.phys.AABB(at[0]).inflate(60))) m.discard();
            look(sp, at[0].getX() + 14.5, at[0].getY() + 5, at[0].getZ() + 10.5, at[0].getX() + 0.5, at[0].getY() + 1, at[0].getZ() + 0.5);
        }));
        clean(60, "field_crash");
        // a cache: the note read, the cairn where it lies
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                at[1] = groundAt(lvl, planAt(lvl, -60, 0, 90));
                var c = de.modernarms.world.Caches.create(lvl, at[1].offset(-150, 0, 80), lvl.random);
                if (c == null) return;
                c.x = at[1].getX();
                c.z = at[1].getZ();
                de.modernarms.world.Caches.bury(lvl, c);
                de.modernarms.world.Caches.get(lvl).setDirty();
                ItemStack note = de.modernarms.world.Caches.note(c);
                sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, note);
                de.modernarms.world.Caches.read(sp, note);
                look(sp, at[1].getX() + 4.5, at[1].getY() + 2.2, at[1].getZ() + 3.5, at[1].getX() + 0.5, at[1].getY(), at[1].getZ() + 0.5);
            });
        });
        step(160, mc -> server(mc, sp -> look(sp, at[1].getX() + 4.5, at[1].getY() + 2.2, at[1].getZ() + 3.5, at[1].getX() + 0.5, at[1].getY(), at[1].getZ() + 0.5)));
        clean(20, "field_cache");
        // tracks: a strip of sand, three soldiers walk over it, a jeep drives beside them
        step(5, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                at[2] = groundAt(lvl, planAt(lvl, -60, 0, 130));
                BlockPos g = at[2].below();
                for (int x = -2; x < 40; x++)
                    for (int z = -4; z < 8; z++) lvl.setBlockAndUpdate(g.offset(x, 0, z), net.minecraft.world.level.block.Blocks.SAND.defaultBlockState());
                for (int i = 0; i < 3; i++) {
                    var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                    s.moveTo(at[2].getX() + 0.5, at[2].getY(), at[2].getZ() - 2.5 + i * 1.5, -90f, 0f);
                    s.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(at[2]), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
                    s.setOwner(sp);
                    lvl.addFreshEntity(s);
                    s.orderHold(new net.minecraft.world.phys.Vec3(at[2].getX() + 34.5, at[2].getY(), at[2].getZ() - 2.5 + i * 1.5));
                }
                var v = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.JEEP).get().create(lvl);
                v.moveTo(at[2].getX() + 0.5, at[2].getY(), at[2].getZ() + 4.5, -90f, 0f);
                v.initNew();
                lvl.addFreshEntity(v);
                v.addTag("scene_jeep");
                sp.teleportTo(lvl, at[2].getX() + 20.5, at[2].getY() + 14, at[2].getZ() + 16.5, 180f, 50f);
            });
        });
        for (int k = 0; k < 90; k++) {
            int kk = k;
            step(2, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(at[2]).inflate(60),
                        x -> x.getTags().contains("scene_jeep")))
                    if (kk < 50) v.moveTo(at[2].getX() + 0.5 + kk * 0.7, at[2].getY(), at[2].getZ() + 4.5, -90f, 0f);
            }));
        }
        step(5, mc -> server(mc, sp -> look(sp, at[2].getX() + 14.5, at[2].getY() + 7, at[2].getZ() + 12.5, at[2].getX() + 16.5, at[2].getY(), at[2].getZ() + 1.5)));
        step(10, mc -> LOG.info("field: marks {}", de.modernarms.client.TracesClient.marks()));
        clean(20, "field_tracks");
        // birds flying up from a wood at a shot
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[3] = groundAt(lvl, planAt(lvl, -110, 0, 140));
            var rnd = lvl.random;
            for (int t = 0; t < 14; t++) {
                BlockPos b = at[3].offset(rnd.nextInt(24) - 12, 0, rnd.nextInt(24) - 12);
                int h = 5 + rnd.nextInt(3);
                for (int y = 0; y < h; y++) lvl.setBlockAndUpdate(b.above(y), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++)
                        for (int dy = h - 2; dy <= h + 1; dy++) {
                            if (Math.abs(dx) + Math.abs(dz) + Math.max(0, dy - h) > 3) continue;
                            BlockPos l = b.offset(dx, dy, dz);
                            if (lvl.getBlockState(l).isAir())
                                lvl.setBlockAndUpdate(l, net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState()
                                        .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                        }
            }
            look(sp, at[3].getX() + 26.5, at[3].getY() + 4, at[3].getZ() + 22.5, at[3].getX() + 0.5, at[3].getY() + 9, at[3].getZ() + 0.5);
        }));
        step(160, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int n = 0;
            for (int i = 0; i < 6; i++) n += de.modernarms.world.Wildlife.birds(lvl, net.minecraft.world.phys.Vec3.atCenterOf(at[3])).size();
            LOG.info("field: flocks {}", n);
        }));
        step(14, mc -> LOG.info("field: birds {}", de.modernarms.client.TracesClient.birdCount()));
        clean(1, "field_birds");
        // a wreck under water, seen through a diving mask
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[4] = groundAt(lvl, planAt(lvl, -100, 0, 0)).above();
            BlockPos o = at[4];
            for (int x = -16; x <= 16; x++)
                for (int z = -16; z <= 16; z++)
                    for (int y = 0; y < 12; y++) {
                        boolean wall = Math.abs(x) == 16 || Math.abs(z) == 16;
                        lvl.setBlock(o.offset(x, y, z), wall ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                                : net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2);
                    }
            for (int x = -15; x <= 15; x++)
                for (int z = -15; z <= 15; z++) {
                    lvl.setBlock(o.offset(x, -1, z), net.minecraft.world.level.block.Blocks.SAND.defaultBlockState(), 2);
                    if (lvl.random.nextInt(5) == 0) lvl.setBlock(o.offset(x, 0, z), net.minecraft.world.level.block.Blocks.SEAGRASS.defaultBlockState(), 2);
                }
            var w = new de.modernarms.world.Wrecks.Wreck();
            w.kind = de.modernarms.world.Wrecks.Kind.HELICOPTER;
            w.pos = o.offset(-3, 0, 0);
            de.modernarms.world.Wrecks.build(lvl, w, lvl.random);
            w.seen = true;
            de.modernarms.world.Wrecks.get(lvl).wrecks.add(w);
            sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(ModItems.DIVING_MASK.get()));
            sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(ModItems.OXYGEN_TANK.get()));
            sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(ModItems.SWIM_FINS.get()));
            look(sp, o.getX() + 9.5, o.getY() + 5, o.getZ() + 8.5, o.getX() + 0.5, o.getY() + 1, o.getZ() + 0.5);
        }));
        step(160, mc -> server(mc, sp -> look(sp, at[4].getX() + 9.5, at[4].getY() + 5, at[4].getZ() + 8.5, at[4].getX(), at[4].getY() + 1, at[4].getZ() + 0.5)));
        clean(40, "field_wreck");
        // the map: the crash site, the cache's search area (found already? no - another note), the wreck
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var c = de.modernarms.world.Caches.create(lvl, at[1].offset(0, 0, 0), lvl.random);
            if (c != null) {
                c.x = at[1].getX() - 40;
                c.z = at[1].getZ() - 60;
                c.areaX = c.x + 12;
                c.areaZ = c.z - 8;
                c.read = true;
            }
            sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
            sp.getInventory().add(new ItemStack(ModItems.MILITARY_MAP.get()));
            BlockPos p = planAt(lvl, -40, 0, 60);
            sp.teleportTo(lvl, p.getX() + 0.5, p.getY() + 2, p.getZ() + 0.5, 0f, 0f);
        }));
        step(30, mc -> de.modernarms.client.map.MapClient.open());
        clean(40, "field_map");
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /**
     * Depth: the guide in the corner and an allied village with its militia; the service record; a commander with his
     * guard and the map with his rough circle and the recon points; a camp at night with campfire and flashlights;
     * morning fog; a sandstorm in the desert.
     */
    /** The ground at x/z (the chunk loaded first, so the height is real). */
    private static BlockPos groundAt(ServerLevel lvl, BlockPos at) {
        lvl.getChunk(at.getX() >> 4, at.getZ() >> 4);
        return lvl.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
    }

    /** Runs on the server and waits for it (for heavy work: the next steps count from when it is done). */
    private static void serverNow(Minecraft mc, Consumer<ServerPlayer> a) {
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        server.executeBlocking(() -> a.accept(server.getPlayerList().getPlayer(uuid)));
    }

    /**
     * The recipe viewer pages (run with -Pjei=true or -Pemi=true): attachments per gun at the gunsmith table, the
     * reloading press, the refinery, a blueprint recipe with its blueprint; then the advancement tab.
     */
    private static void viewerScenes() {
        String v = de.modernarms.compat.ViewerScenes.viewer();
        step(40, mc -> {
            mc.options.hideGui = false;
            LOG.info("viewers: {}", v);
            server(mc, sp -> {
                sp.setGameMode(GameType.SURVIVAL);
                for (String a : new String[]{"fob_founded", "recruit", "first_mission", "attack_repelled", "outpost_built", "commander",
                        "cache_found", "vault_opened", "intel_read", "dealer_trade", "first_gun", "gunsmith_table", "mercenary", "first_kill"})
                    de.modernarms.record.Achievements.award(sp, a);
                var gt = sp.server.getAdvancements().get(ModernArms.id("ruin_found"));
                if (gt != null) for (String c : gt.value().criteria().keySet()) { sp.getAdvancements().award(gt, c); break; }
            });
        });
        String[][] pages = {{"gunsmith", "viewer_gunsmith"}, {"reloading_press", "viewer_press"}, {"refinery", "viewer_refinery"}};
        for (String[] pg : pages) {
            step(60, mc -> {
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                LOG.info("viewers: {} {}", pg[0], de.modernarms.compat.ViewerScenes.category(pg[0]));
            });
            step(40, mc -> shot(mc, pg[1] + "_" + v));
        }
        step(30, mc -> {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            de.modernarms.compat.ViewerScenes.recipesFor(new ItemStack(ModItems.GUNS.get("m4a1").get()));
        });
        step(40, mc -> shot(mc, "viewer_blueprint_" + v));
        step(30, mc -> {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            de.modernarms.compat.ViewerScenes.recipesFor(new ItemStack(ModItems.KEYCARD.get()));
        });
        step(40, mc -> shot(mc, "viewer_info_" + v));
        step(30, mc -> {
            var ca = mc.player.connection.getAdvancements();
            mc.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(ca));
            var root = ca.get(ModernArms.id("root"));
            if (root != null) ca.setSelectedTab(root, true);
        });
        step(60, mc -> shot(mc, "advancements_" + v));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /**
     * The great powers: each base fully grown where the world put it (from the air before its gate, and its soldiers at
     * the gate), the diplomacy menu at a radio desk, the map with all three bases.
     */
    private static void nationScenes() {
        de.modernarms.nation.NationBases.Base[] bases = new de.modernarms.nation.NationBases.Base[3];
        step(20, mc -> {
            mc.options.renderDistance().set(12);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5200);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.setWeatherParameters(12000, 0, false, false);
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                var d = de.modernarms.nation.Nations.get(lvl);
                d.set(lvl, de.modernarms.nation.Nation.WEST, 62);
                d.set(lvl, de.modernarms.nation.Nation.EAST, -64);
                d.set(lvl, de.modernarms.nation.Nation.PEOPLES, 18);
                d.setWar(lvl, de.modernarms.nation.Nation.WEST, de.modernarms.nation.Nation.EAST, true);
                d.setWar(lvl, de.modernarms.nation.Nation.EAST, de.modernarms.nation.Nation.PEOPLES, false);
                d.setWar(lvl, de.modernarms.nation.Nation.WEST, de.modernarms.nation.Nation.PEOPLES, false);
            });
        });
        for (var n : de.modernarms.nation.Nation.values()) {
            int i = n.ordinal();
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var site = de.modernarms.nation.NationBases.chooseSite(lvl, n, lvl.getGameTime());
                BlockPos c = site.centre();
                sp.teleportTo(lvl, c.getX() + 0.5, site.baseY + 60, c.getZ() + 0.5, 0f, 60f);
                LOG.info("nations: {} site {} rot {}", n, c, site.rot);
            }));
            step(120, mc -> serverNow(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var site = de.modernarms.nation.NationBases.chooseSite(lvl, n, lvl.getGameTime());
                BlockPos c = site.centre();
                bases[i] = de.modernarms.nation.NationBases.buildNow(lvl, n, new BlockPos(c.getX(), site.baseY + 1, c.getZ()), site.rot,
                        de.modernarms.nation.NationBases.LAST);
                bases[i].discovered = true;
                for (int k = 0; k < 14; k++) de.modernarms.nation.NationBases.spawnSoldier(lvl, bases[i]);
                // a squad at the gate, looking out
                for (int k = 0; k < 5; k++) {
                    var s = de.modernarms.nation.NationBases.spawnSoldier(lvl, bases[i]);
                    if (s == null) continue;
                    BlockPos g = bases[i].world(91 + k * 2, 0, 6 + (k % 2) * 2);
                    s.moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 0, 0);
                    s.setNoAi(true);
                }
                LOG.info("nations: {} built, stage {}", n, bases[i].laid);
                BlockPos eye = bases[i].world(125, 40, -18), at = bases[i].world(90, 0, 46);
                lastLook = new double[]{eye.getX() + 0.5, eye.getY(), eye.getZ() + 0.5, at.getX() + 0.5, at.getY(), at.getZ() + 0.5};
                relook(sp);
            }));
            hold(700, "nation_" + n.id);
            step(5, mc -> server(mc, sp -> {
                BlockPos eye = bases[i].world(95, 2, -9), at = bases[i].world(93, 1, 10);
                lastLook = new double[]{eye.getX() + 0.5, eye.getY() + 0.2, eye.getZ() + 0.5, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5};
                relook(sp);
                for (var s : sp.serverLevel().getEntitiesOfClass(de.modernarms.entity.NationSoldierEntity.class, bases[i].box(), x -> x.isNoAi())) {
                    s.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, sp.getEyePosition());
                    s.setYBodyRot(s.getYHeadRot());
                }
            }));
            hold(80, "nation_" + n.id + "_gate");
            if (n != de.modernarms.nation.Nation.EAST) continue;
            // its vehicles on their lots, pads and in the halls (the patrol jeep is off on its round)
            step(5, mc -> serverNow(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (int k = 0; k < de.modernarms.nation.NationBases.SLOTS.size(); k++)
                    de.modernarms.nation.NationBases.motorPool(lvl, bases[i], lvl.getGameTime());
                for (var v : de.modernarms.nation.NationBases.vehicles(lvl, bases[i]))
                    for (var c : v.getPassengers()) if (c instanceof net.minecraft.world.entity.Mob m && !v.type.aircraft) m.setNoAi(true);
                BlockPos eye = bases[i].world(51, 24, 56), at = bases[i].world(51, 0, 36);
                lastLook = new double[]{eye.getX() + 0.5, eye.getY(), eye.getZ() + 0.5, at.getX() + 0.5, at.getY(), at.getZ() + 0.5};
                relook(sp);
            }));
            hold(240, "nation_motor_pool");
            step(5, mc -> server(mc, sp -> {
                BlockPos eye = bases[i].world(124, 14, 34), at = bases[i].world(142, 0, 56);
                lastLook = new double[]{eye.getX() + 0.5, eye.getY(), eye.getZ() + 0.5, at.getX() + 0.5, at.getY(), at.getZ() + 0.5};
                relook(sp);
            }));
            hold(60, "nation_helipads");
            // reconnaissance: a point in the base marked, the radio reports its strength
            step(5, mc -> {
                mc.options.hideGui = false;
                mc.gui.getChat().clearMessages(false);
                de.modernarms.client.GuideHud.guide().putBoolean("hidden", true);
                server(mc, sp -> {
                    ServerLevel lvl = sp.serverLevel();
                    BlockPos eye = bases[i].world(60, 30, -30), at = bases[i].world(90, 0, 40);
                    lastLook = new double[]{eye.getX() + 0.5, eye.getY(), eye.getZ() + 0.5, at.getX() + 0.5, at.getY(), at.getZ() + 0.5};
                    relook(sp);
                    de.modernarms.nation.NationRecon.observed(lvl, sp, Vec3.atCenterOf(at));
                });
            });
            hold(60, "nation_recon");
            step(5, mc -> mc.options.hideGui = true);
        }
        // diplomacy at a radio desk, the map
        step(5, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                BlockPos b = sp.blockPosition().offset(1, 0, 0);
                sp.serverLevel().setBlock(b, ModBlocks.RADIO_DESK.get().defaultBlockState(), 3);
                sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.EMERALD, 48));
                de.modernarms.nation.Diplomacy.open(sp);
            });
        });
        step(40, mc -> shot(mc, "diplomacy"));
        step(5, mc -> server(mc, sp -> de.modernarms.nation.NationTrade.open(sp, de.modernarms.nation.Nation.WEST)));
        step(40, mc -> shot(mc, "nation_trade"));
        step(5, mc -> {
            mc.setScreen(null);
            server(mc, sp -> {
                sp.getInventory().add(new ItemStack(ModItems.MILITARY_MAP.get()));
                BlockPos c = de.modernarms.nation.Nations.centre(sp.serverLevel(), de.modernarms.nation.Nation.PEOPLES);
                sp.teleportTo(sp.serverLevel(), c.getX() - 140, 160, c.getZ() + 90, 0, 0);
            });
        });
        step(60, mc -> de.modernarms.client.map.MapClient.open());
        step(80, mc -> shot(mc, "nation_map"));
        // the Eastern Bloc's headquarters as end boss: its bar while the command post is taken, then the surrender
        step(5, mc -> {
            mc.setScreen(null);
            mc.gui.getChat().clearMessages(false);
            de.modernarms.client.GuideHud.guide().putBoolean("hidden", true);
            mc.player.getInventory().selected = 8;
            serverNow(mc, sp -> {
                sp.getInventory().selected = 8;
                var b = de.modernarms.nation.Nations.get(sp.serverLevel()).base(de.modernarms.nation.Nation.EAST);
                BlockPos eye = b.world(108, 1, 51), at = b.world(117, 0, 48);
                lastLook = new double[]{eye.getX() + 0.5, eye.getY() + 0.6, eye.getZ() + 0.5, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5};
                relook(sp);
            });
        });
        step(200, mc -> serverNow(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var b = de.modernarms.nation.Nations.get(lvl).base(de.modernarms.nation.Nation.EAST);
            BlockPos post = de.modernarms.nation.NationSiege.post(b);
            for (var s : lvl.getEntitiesOfClass(de.modernarms.entity.NationSoldierEntity.class, new net.minecraft.world.phys.AABB(post).inflate(30))) s.discard();
            b.capture = 0.5f;
            sp.setGameMode(GameType.SURVIVAL);
            sp.teleportTo(lvl, post.getX() + 0.5, post.getY(), post.getZ() + 2.5, sp.getYRot(), sp.getXRot());
            de.modernarms.nation.NationSiege.tick(lvl, b, lvl.getGameTime());
            sp.setGameMode(GameType.CREATIVE);
            relook(sp);
        }));
        hold(15, "nation_siege");
        step(5, mc -> serverNow(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var b = de.modernarms.nation.Nations.get(lvl).base(de.modernarms.nation.Nation.EAST);
            de.modernarms.nation.NationSiege.defeat(lvl, b, lvl.getGameTime(), sp);
        }));
        hold(40, "nation_defeated");
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** A squad sent against the player, with the radio's warning; then two powers' squads fighting in the open. */
    private static void nationFightScenes() {
        final BlockPos[] spot = new BlockPos[1];
        step(20, mc -> {
            mc.options.hideGui = true;
            mc.options.renderDistance().set(10);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5200);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.setWeatherParameters(12000, 0, false, false);
                sp.setGameMode(GameType.CREATIVE);
                var d = de.modernarms.nation.Nations.get(lvl);
                d.set(lvl, de.modernarms.nation.Nation.EAST, -64);
                d.set(lvl, de.modernarms.nation.Nation.PEOPLES, 70);
                d.setWar(lvl, de.modernarms.nation.Nation.WEST, de.modernarms.nation.Nation.EAST, true);
                spot[0] = groundAt(lvl, sp.blockPosition());
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                sp.teleportTo(lvl, spot[0].getX() + 0.5, spot[0].getY(), spot[0].getZ() + 0.5, 0, 0);
            });
        });
        step(200, mc -> {
            de.modernarms.client.GuideHud.guide().putBoolean("hidden", true);
            mc.player.getInventory().selected = 8;
            server(mc, sp -> sp.getInventory().selected = 8);
        });
        final de.modernarms.nation.NationRaids.Raid[] attack = new de.modernarms.nation.NationRaids.Raid[1];
        step(5, mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.options.hideGui = false;
            serverNow(mc, sp -> {
                sp.setGameMode(GameType.SURVIVAL);
                attack[0] = de.modernarms.nation.NationRaids.attackPlayers(sp.serverLevel(), de.modernarms.nation.Nation.EAST);
                sp.setGameMode(GameType.CREATIVE);
                LOG.info("nation attack: {}", attack[0] == null ? "none" : attack[0].from());
                if (attack[0] == null) {
                    // the test client loads little land around the player: the squad starts closer, the radio says the same
                    ServerLevel lvl = sp.serverLevel();
                    BlockPos from = groundAt(lvl, sp.blockPosition().offset(-28, 0, 6));
                    attack[0] = de.modernarms.nation.NationRaids.launch(lvl, de.modernarms.nation.Nation.EAST, null, sp.blockPosition(), from, 4, false);
                    de.modernarms.fob.RadioCalls.say(sp, net.minecraft.network.chat.Component.translatable("message.modernarms.nation.attack",
                            de.modernarms.nation.Nation.EAST.title(), net.minecraft.network.chat.Component.translatable("fob.modernarms.dir.west")), de.modernarms.fob.RadioCalls.Kind.CONTACT);
                }
                // the squad comes from the side of the Eastern Bloc's base: look that way
                Vec3 f = Vec3.atCenterOf(attack[0].from()), me = sp.position();
                Vec3 at = me.add(f.subtract(me).scale(0.6));
                lastLook = new double[]{me.x, me.y + 0.3, me.z, at.x, at.y + 1, at.z};
                relook(sp);
            });
        });
        hold(110, "nation_attack");
        // the ally (the People's Republic) sends help
        step(5, mc -> serverNow(mc, sp -> {
            var help = de.modernarms.nation.NationRaids.relieve(sp.serverLevel(), de.modernarms.nation.Nation.PEOPLES, attack[0]);
            LOG.info("nation relief: {}", help == null ? "none" : help.from());
            if (help == null) return;
            Vec3 f = Vec3.atCenterOf(help.from()), me = sp.position();
            Vec3 at = me.add(f.subtract(me).scale(0.5));
            lastLook = new double[]{me.x, me.y + 0.3, me.z, at.x, at.y + 1, at.z};
            relook(sp);
        }));
        hold(120, "nation_relief");
        step(5, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var e : lvl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(spot[0]).inflate(120),
                        e -> e instanceof de.modernarms.entity.NationSoldierEntity || e instanceof de.modernarms.vehicle.VehicleEntity)) e.discard();
                de.modernarms.nation.NationRaids.active().clear();
                BlockPos east = groundAt(lvl, spot[0].offset(-12, 0, 22)), west = groundAt(lvl, spot[0].offset(14, 0, 24));
                de.modernarms.nation.NationRaids.launch(lvl, de.modernarms.nation.Nation.EAST, de.modernarms.nation.Nation.WEST, east, east, 4, false);
                de.modernarms.nation.NationRaids.launch(lvl, de.modernarms.nation.Nation.WEST, de.modernarms.nation.Nation.EAST, east, west, 4, true);
                lookAt(sp, spot[0], 0, 4, 9, 1, 1, 23);
            });
        });
        hold(70, "nation_battle");
        // diplomacy with an ally that has a mission (a pretended base of our own nearby)
        step(5, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                de.modernarms.fob.FobManager.pretendBase(lvl, spot[0].offset(-200, 0, -60), spot[0].getY() - 1);
                de.modernarms.fob.Missions.refresh(lvl, true);
                BlockPos b = sp.blockPosition().offset(1, 0, 0);
                lvl.setBlock(b, ModBlocks.RADIO_DESK.get().defaultBlockState(), 3);
                sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.EMERALD, 48));
            });
        });
        step(40, mc -> server(mc, sp -> de.modernarms.nation.Diplomacy.open(sp)));
        step(60, mc -> shot(mc, "diplomacy"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The helipads with their maintenance stand (level 2), a helicopter on each pad (flat world, a pretended base). */
    private static void heliStandScene() {
        step(20, mc -> {
            mc.options.hideGui = true;
            mc.options.fov().set(60);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                BlockPos o = new BlockPos(-140, -60, -40);
                de.modernarms.fob.FobManager.pretendBase(lvl, o, -61);
                de.modernarms.fob.FobManager.buildNow(lvl, "helipads_1");
            });
        });
        step(100, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "helipads_2")));
        step(100, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var heli = de.modernarms.fob.VehicleWorkshop.facility(lvl, "heli");
            de.modernarms.fob.VehicleWorkshop.rollOut(lvl, heli, de.modernarms.vehicle.VehicleType.HELICOPTER);
            de.modernarms.fob.VehicleWorkshop.rollOut(lvl, heli, de.modernarms.vehicle.VehicleType.LITTLE_BIRD);
            BlockPos eye = de.modernarms.fob.FobManager.world(lvl, 158, 9, 44), at = de.modernarms.fob.FobManager.world(lvl, 148, 0, 60);
            lastLook = new double[]{eye.getX() + 0.5, eye.getY(), eye.getZ() + 0.5, at.getX() + 0.5, at.getY(), at.getZ() + 0.5};
            relook(sp);
        }));
        hold(120, "heli_stand");
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The great powers' vehicles on the flat, nation by nation: the ground vehicles, then the helicopters. */
    private static void nationVehicleScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            mc.options.fov().set(60);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                for (var n : de.modernarms.nation.Nation.values()) {
                    int z0 = n.ordinal() * 80;
                    var g = new de.modernarms.nation.Nation.Kind[]{de.modernarms.nation.Nation.Kind.JEEP, de.modernarms.nation.Nation.Kind.LIGHT_TANK,
                            de.modernarms.nation.Nation.Kind.HEAVY_TANK};
                    for (int k = 0; k < 3; k++) spawnVehicle(lvl, n.vehicle(g[k]), -10 + k * 10, z0, 25f).setNation(n);
                    spawnVehicle(lvl, n.vehicle(de.modernarms.nation.Nation.Kind.LIGHT_HELI), -9, z0 + 36, 25f).setNation(n);
                    spawnVehicle(lvl, n.vehicle(de.modernarms.nation.Nation.Kind.HEAVY_HELI), 9, z0 + 36, 25f).setNation(n);
                }
            });
        });
        for (var n : de.modernarms.nation.Nation.values()) {
            int z0 = n.ordinal() * 80;
            step(5, mc -> server(mc, sp -> lookAt(sp, BlockPos.ZERO, 1, -54.5, z0 + 15, 0.5, -59.5, z0)));
            hold(60, "nation_vehicles_" + n.id);
            step(5, mc -> server(mc, sp -> lookAt(sp, BlockPos.ZERO, 6, -54.5, z0 + 51, 0, -58.5, z0 + 35)));
            hold(40, "nation_helis_" + n.id);
        }
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** A dry spot near "from": no water at the corners or in the middle of a w x d patch. */
    private static BlockPos drySpot(ServerLevel lvl, BlockPos from, int w, int d) {
        for (int r = 0; r < 16; r++)
            for (int k = 0; k < Math.max(1, r * 4); k++) {
                double a = k * Math.PI * 2 / Math.max(1, r * 4);
                BlockPos c = from.offset((int) (Math.cos(a) * r * 48), 0, (int) (Math.sin(a) * r * 48));
                boolean dry = true;
                int lo = 999, hi = -999;
                for (int[] o : new int[][]{{0, 0}, {w, 0}, {0, d}, {w, d}, {w / 2, d / 2}, {w / 2, 0}, {0, d / 2}, {w, d / 2}, {w / 2, d},
                        {-24, -24}, {w + 24, -24}, {-24, d + 24}, {w + 24, d + 24}}) {
                    BlockPos g = groundAt(lvl, c.offset(o[0], 0, o[1]));
                    if (!lvl.getFluidState(g.below()).isEmpty() || !lvl.getFluidState(g).isEmpty()) dry = false;
                    lo = Math.min(lo, g.getY());
                    hi = Math.max(hi, g.getY());
                }
                if (dry && hi - lo < (r < 12 ? 5 : 10)) return c;
            }
        return from;
    }

    /** An installation put down as it is in the template (no rotation): the land under it filled, above it cleared. Returns the template origin. */
    private static BlockPos placeRuin(ServerLevel lvl, String name, BlockPos corner, int g) {
        var t = lvl.getStructureManager().get(ModernArms.id(name)).orElseThrow();
        var size = t.getSize();
        int ground = groundAt(lvl, corner.offset(size.getX() / 2, 0, size.getZ() / 2)).getY();
        BlockPos o = new BlockPos(corner.getX(), ground - g, corner.getZ());
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var dirt = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        for (int x = -6; x < size.getX() + 6; x++)
            for (int z = -6; z < size.getZ() + 6; z++) {
                boolean in = x >= 0 && z >= 0 && x < size.getX() && z < size.getZ();
                if (!in && (x < -3 || z < -3 || x >= size.getX() + 3 || z >= size.getZ() + 3)) continue;
                for (int y = ground - 6; y < ground + size.getY() - g + 4; y++) {
                    BlockPos b = new BlockPos(o.getX() + x, y, o.getZ() + z);
                    BlockState st = lvl.getBlockState(b);
                    if (y >= ground) {
                        if (!st.isAir()) lvl.setBlock(b, air, 2);
                    } else if (st.isAir() || !st.getFluidState().isEmpty() || st.canBeReplaced()) lvl.setBlock(b, y == ground - 1 && !in ? grass : dirt, 2);
                    else if (y == ground - 1 && !in) lvl.setBlock(b, grass, 2);
                }
            }
        t.placeInWorld(lvl, o, o, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(), lvl.random, 2);
        LOG.info("ruins: {} at {} (ground {})", name, o, ground);
        return o;
    }

    /** Starts the generator of an installation, the lamps come on. */
    private static void power(ServerLevel lvl, BlockPos o, int gx, int gy, int gz) {
        BlockPos gen = o.offset(gx, gy, gz);
        BlockState st = lvl.getBlockState(gen);
        if (st.hasProperty(de.modernarms.ruin.EmergencyGeneratorBlock.LIT)) lvl.setBlock(gen, st.setValue(de.modernarms.ruin.EmergencyGeneratorBlock.LIT, true), 3);
        LOG.info("ruins: generator {} lit {} lamps", gen, de.modernarms.ruin.EmergencyGeneratorBlock.lights(lvl, gen));
    }

    private static double[] lastLook;

    /** Looks from (x, y, z) at (tx, ty, tz) relative to o, flying (so the camera does not drop while the land loads). */
    private static void lookAt(ServerPlayer sp, BlockPos o, double x, double y, double z, double tx, double ty, double tz) {
        lastLook = new double[]{o.getX() + x, o.getY() + y, o.getZ() + z, o.getX() + tx, o.getY() + ty, o.getZ() + tz};
        relook(sp);
    }

    private static void relook(ServerPlayer sp) {
        sp.getAbilities().flying = true;
        sp.onUpdateAbilities();
        sp.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        double[] v = lastLook;
        look(sp, v[0], v[1], v[2], v[3], v[4], v[5]);
    }

    /** A picture after the land has loaded: the camera put back in place just before. */
    private static void hold(int wait, String name) {
        step(Math.max(1, wait - 20), mc -> server(mc, DevAutoTest::relook));
        step(17, mc -> server(mc, DevAutoTest::relook));
        clean(3, name);
    }

    private static void ruinScenes() {
        BlockPos[] at = new BlockPos[8];
        step(20, mc -> {
            mc.options.renderDistance().set(8);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.setWeatherParameters(12000, 0, false, false);
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                at[7] = sp.blockPosition();
                at[0] = drySpot(lvl, at[7].offset(160, 0, 0), 44, 44);
                sp.teleportTo(lvl, at[0].getX() + 22.5, 150, at[0].getZ() + 22.5, 0f, 60f);
            });
        });
        // the radar station
        step(400, mc -> serverNow(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[1] = placeRuin(lvl, "ruin_radar", at[0], 10);
            lookAt(sp, at[1], 58, 40, 60, 22, 12, 22);
        }));
        hold(400, "ruin_radar");
        step(5, mc -> server(mc, sp -> lookAt(sp, at[1], -4, 26, 30, 22, 16, 14)));
        hold(220, "ruin_radar_tower");
        // underground: dark, then the generator
        step(5, mc -> server(mc, sp -> {
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            lookAt(sp, at[1], 15.2, 2.2, 34.6, 9.5, 1.4, 39.5);
        }));
        hold(120, "ruin_dark");
        step(5, mc -> server(mc, sp -> {
            power(sp.serverLevel(), at[1], 9, 1, 39);
            lookAt(sp, at[1], 15.2, 2.2, 34.6, 9.5, 1.4, 39.5);
        }));
        hold(80, "ruin_generator");
        step(5, mc -> server(mc, sp -> lookAt(sp, at[1], 33.5, 2.4, 27.6, 33.5, 2.0, 34.5)));
        hold(80, "ruin_vault");
        step(5, mc -> server(mc, sp -> {
            de.modernarms.ruin.VaultDoorBlock.open(sp.serverLevel(), at[1].offset(33, 2, 33));
            lookAt(sp, at[1], 33.5, 2.6, 30.2, 33.5, 1.4, 41.5);
        }));
        hold(80, "ruin_vault_open");
        // the missile site
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[2] = drySpot(lvl, at[7].offset(-160, 0, 60), 42, 42);
            sp.teleportTo(lvl, at[2].getX() + 21.5, 160, at[2].getZ() + 21.5, 0f, 60f);
        }));
        step(160, mc -> serverNow(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[3] = placeRuin(lvl, "ruin_missile", at[2], 26);
            power(lvl, at[3], 28, 1, 4);
            lookAt(sp, at[3], 46, 40, -8, 14, 27, 17);
        }));
        hold(320, "ruin_missile");
        step(5, mc -> server(mc, sp -> lookAt(sp, at[3], 17.6, 17.6, 12.0, 14.5, 23, 14.5)));
        hold(100, "ruin_silo");
        // the submarine pen
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[4] = at[7].offset(40, 0, -150);
            sp.teleportTo(lvl, at[4].getX() + 24.5, 150, at[4].getZ() + 28.5, 0f, 60f);
        }));
        step(160, mc -> serverNow(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[5] = placeRuin(lvl, "ruin_sub_pen", at[4], 7);
            power(lvl, at[5], 41, 1, 35);
            lookAt(sp, at[5], 41.5, 15, 7.5, 14, 6, 24);
        }));
        hold(420, "ruin_sub_pen");
        step(5, mc -> server(mc, sp -> lookAt(sp, at[5], 62, 25, -16, 24, 10, 16)));
        hold(200, "ruin_sub_pen_out");
        // the arms dealer at the gate of a (pretend) base, his truck behind him
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[6] = groundAt(lvl, drySpot(lvl, at[7].offset(-40, 0, -60), 16, 16));
            LOG.info("ruins: dealer spot {}", at[6]);
            de.modernarms.fob.FobManager.pretendBase(lvl, at[6].offset(-de.modernarms.dealer.DealerVisits.PX, 0, -de.modernarms.dealer.DealerVisits.PZ), at[6].getY() - 1);
            var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            for (int x = -8; x <= 8; x++)
                for (int z = -6; z <= 10; z++)
                    for (int y = 0; y < 12; y++) {
                        BlockPos b = at[6].offset(x, y, z);
                        if (!lvl.getBlockState(b).isAir()) lvl.setBlock(b, air, 2);
                    }
            for (int x = -8; x <= 8; x++)
                for (int z = -6; z <= 10; z++) lvl.setBlock(at[6].offset(x, -1, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            sp.teleportTo(lvl, at[6].getX() - 6.5, at[6].getY() + 2.2, at[6].getZ() - 4.5, 0f, 10f);
        }));
        step(160, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var a = de.modernarms.dealer.DealerVisits.arrive(lvl);
            LOG.info("ruins: dealer {} offers {}", a, a == null ? 0 : a.getOffers().size());
            if (a != null) {
                a.setNoAi(true);
                a.moveTo(at[6].getX() - 1.5, at[6].getY(), at[6].getZ() + 0.5, 200f, 0f);
                a.setYHeadRot(200f);
            }
            look(sp, at[6].getX() - 5.5, at[6].getY() + 2.0, at[6].getZ() - 3.5, at[6].getX() - 0.5, at[6].getY() + 1.2, at[6].getZ() + 2.0);
        }));
        clean(60, "dealer");
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                var a = de.modernarms.dealer.DealerVisits.current(sp.serverLevel());
                if (a != null) a.mobInteract(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
            });
        });
        clean(40, "dealer_trade");
        // furniture: a command tent under camo netting
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                de.modernarms.dealer.DealerVisits.leave(lvl);
                BlockPos c = groundAt(lvl, drySpot(lvl, at[6].offset(30, 0, 0), 16, 14));
                at[6] = c;
                for (int x = -6; x <= 20; x++)
                    for (int z = -6; z <= 18; z++) {
                        for (int y = 0; y < 12; y++) {
                            BlockPos b = c.offset(x, y, z);
                            if (!lvl.getBlockState(b).isAir()) lvl.setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                        }
                        boolean in = x >= 0 && x <= 13 && z >= 0 && z <= 11;
                        lvl.setBlock(c.offset(x, -1, z), (in ? net.minecraft.world.level.block.Blocks.SMOOTH_STONE : net.minecraft.world.level.block.Blocks.GRASS_BLOCK).defaultBlockState(), 2);
                    }
                java.util.function.BiConsumer<BlockPos, BlockState> put = (b, st) -> lvl.setBlock(c.offset(b), st, 3);
                java.util.function.BiFunction<net.minecraft.world.level.block.Block, net.minecraft.core.Direction, BlockState> f =
                        (bl, d) -> bl.defaultBlockState().hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)
                                ? bl.defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, d) : bl.defaultBlockState();
                var N = net.minecraft.core.Direction.NORTH; var S = net.minecraft.core.Direction.SOUTH;
                var E = net.minecraft.core.Direction.EAST; var W = net.minecraft.core.Direction.WEST;
                for (int[] post : new int[][]{{0, 0}, {13, 0}, {0, 11}, {13, 11}, {6, 0}, {6, 11}})
                    for (int y = 0; y < 4; y++) put.accept(new BlockPos(post[0], y, post[1]), net.minecraft.world.level.block.Blocks.DARK_OAK_FENCE.defaultBlockState());
                for (int x = 0; x <= 13; x++)
                    for (int z = 0; z <= 11; z++)
                        if (lvl.getBlockState(c.offset(x, 3, z)).isAir()) put.accept(new BlockPos(x, 3, z), f.apply(ModBlocks.CAMO_NET.get(), N));
                put.accept(new BlockPos(6, 0, 5), f.apply(ModBlocks.MAP_TABLE.get(), S));
                put.accept(new BlockPos(7, 0, 5), f.apply(ModBlocks.MAP_TABLE.get(), S));
                put.accept(new BlockPos(6, 0, 4), f.apply(ModBlocks.FOLDING_CHAIR.get(), S));
                put.accept(new BlockPos(7, 0, 6), f.apply(ModBlocks.FOLDING_CHAIR.get(), N));
                put.accept(new BlockPos(8, 0, 5), f.apply(ModBlocks.FOLDING_CHAIR.get(), W));
                put.accept(new BlockPos(1, 0, 9), f.apply(ModBlocks.RADIO_DESK.get(), E));
                put.accept(new BlockPos(1, 0, 8), f.apply(ModBlocks.RADIO_DESK.get(), E));
                put.accept(new BlockPos(2, 0, 9), f.apply(ModBlocks.FOLDING_CHAIR.get(), W));
                for (int y = 0; y < 4; y++) put.accept(new BlockPos(-2, y, 10), f.apply(ModBlocks.ANTENNA.get(), N));
                for (int z = 6; z <= 9; z++) put.accept(new BlockPos(12, 0, z), f.apply(ModBlocks.LOCKER.get(), W));
                for (int z = 1; z <= 3; z++) put.accept(new BlockPos(1, 0, z), f.apply(ModBlocks.FIELD_COT.get(), N));
                for (int z = 1; z <= 3; z++) put.accept(new BlockPos(3, 0, z), f.apply(ModBlocks.FIELD_COT.get(), N));
                put.accept(new BlockPos(11, 0, 1), f.apply(ModBlocks.AMMO_BOXES.get(), S));
                put.accept(new BlockPos(12, 0, 1), f.apply(ModBlocks.AMMO_BOXES.get(), S));
                put.accept(new BlockPos(11, 1, 1), f.apply(ModBlocks.AMMO_BOXES.get(), S));
                int k = 0;
                for (int[] d : new int[][]{{15, 2}, {16, 2}, {15, 3}, {16, 4}}) {
                    BlockState st = f.apply(ModBlocks.OIL_DRUM.get(), N);
                    put.accept(new BlockPos(d[0], 0, d[1]), st.setValue(de.modernarms.deco.VariantDecoBlock.DRUM, k++ % 3));
                }
                put.accept(new BlockPos(15, 0, 0), f.apply(ModBlocks.PICTOGRAM_SIGN.get(), N).setValue(de.modernarms.deco.VariantDecoBlock.SIGN, 1));
                put.accept(new BlockPos(-1, 0, 0), f.apply(ModBlocks.PICTOGRAM_SIGN.get(), N).setValue(de.modernarms.deco.VariantDecoBlock.SIGN, 6));
                put.accept(new BlockPos(14, 0, 8), f.apply(ModBlocks.PICTOGRAM_SIGN.get(), W).setValue(de.modernarms.deco.VariantDecoBlock.SIGN, 0));
                for (int i = 0; i < 2; i++) {
                    var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                    BlockPos p = c.offset(5 + i * 4, 0, 7 - i);
                    s.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, i == 0 ? 200f : 120f, 0f);
                    s.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(p), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
                    s.setOwner(sp);
                    s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ModItems.GUNS.get(i == 0 ? "m4a1" : "g36").get().createFull());
                    lvl.addFreshEntity(s);
                    s.orderHold(s.position());
                }
                sp.teleportTo(lvl, c.getX() - 4.5, c.getY() + 2.4, c.getZ() - 4.5, 0f, 10f);
            });
        });
        step(160, mc -> server(mc, sp -> look(sp, at[6].getX() - 4.5, at[6].getY() + 2.6, at[6].getZ() - 4.0, at[6].getX() + 7, at[6].getY() + 0.6, at[6].getZ() + 6)));
        clean(60, "base_deco");
        step(5, mc -> server(mc, sp -> look(sp, at[6].getX() + 18.5, at[6].getY() + 4.5, at[6].getZ() + 16.5, at[6].getX() + 8, at[6].getY() + 0.5, at[6].getZ() + 5)));
        clean(60, "base_deco_out");
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void depthScenes() {
        BlockPos[] at = new BlockPos[4];
        step(20, mc -> {
            mc.options.renderDistance().set(6);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.setWeatherParameters(12000, 0, false, false);
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                sp.getInventory().add(new ItemStack(ModItems.MILITARY_MAP.get()));
                BlockPos v = lvl.findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, sp.blockPosition(), 80, false);
                LOG.info("depth: village {}", v);
                at[0] = v != null ? v : sp.blockPosition();
                sp.teleportTo(lvl, at[0].getX() + 0.5, 140, at[0].getZ() + 0.5, 0f, 30f);
            });
        });
        step(200, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            at[0] = groundAt(lvl, at[0]);
            look(sp, at[0].getX() + 14.5, at[0].getY() + 7, at[0].getZ() + 14.5, at[0].getX() + 0.5, at[0].getY() + 1, at[0].getZ() + 0.5);
        }));
        step(80, mc -> {
            mc.options.hideGui = false;
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                de.modernarms.entity.VillageAllies.ally(lvl, at[0], sp);
                var a = de.modernarms.entity.VillageAllies.at(lvl, at[0], 10);
                if (a != null) de.modernarms.entity.VillageAllies.militia(lvl, a, lvl.getGameTime());
                de.modernarms.record.Guide.sync(sp);
                look(sp, at[0].getX() + 8.5, at[0].getY() + 3.5, at[0].getZ() + 8.5, at[0].getX() + 0.5, at[0].getY() + 1, at[0].getZ() + 0.5);
            });
        });
        clean(120, "depth_ally");
        // the service record of someone who has been about a bit
        step(5, mc -> {
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                String[][] st = {{"kills", "37"}, {"monsters", "12"}, {"headshots", "26"}, {"longest", "214"}, {"missions", "4"}, {"missions_convoy", "1"},
                        {"camps", "2"}, {"villages", "1"}, {"attacks", "3"}, {"recon", "3"}, {"foot", "8400"}, {"road", "12600"}, {"air", "5300"}};
                for (String[] x : st) de.modernarms.record.ServiceRecord.of(sp).putInt(x[0], Integer.parseInt(x[1]));
                de.modernarms.record.ServiceRecord.check(sp);
                de.modernarms.record.RecordPayloads.handle(sp, new de.modernarms.record.RecordPayloads.Request("open"));
            });
        });
        clean(40, "depth_record");
        // a commander with his guard, away from the village
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                BlockPos c = groundAt(lvl, at[0].offset(110, 0, 40));
                at[1] = c;
                var d = de.modernarms.entity.Commanders.get(lvl);
                d.active = true;
                d.x = c.getX() + 0.5;
                d.z = c.getZ() + 0.5;
                d.toX = d.x;
                d.toZ = d.z;
                d.name = "Volkhov";
                d.guards = de.modernarms.entity.Commanders.GUARDS;
                d.until = lvl.getGameTime() + de.modernarms.entity.Commanders.STAY;
                d.hintX = d.x - 50;
                d.hintZ = d.z + 30;
                d.hinted = lvl.getGameTime();
                sp.teleportTo(lvl, c.getX() + 0.5, c.getY() + 30, c.getZ() + 0.5, 0f, 60f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var d = de.modernarms.entity.Commanders.get(lvl);
            de.modernarms.entity.Commanders.spawn(lvl, d);
            BlockPos c = at[1];
            look(sp, c.getX() + 7.5, c.getY() + 2.6, c.getZ() + 6.5, c.getX() + 0.5, c.getY() + 1.2, c.getZ() + 0.5);
            LOG.info("depth: commander at {}, camera {}", c, sp.position());
        }));
        step(40, mc -> server(mc, sp -> {
            BlockPos c = at[1];
            look(sp, c.getX() + 7.5, c.getY() + 2.6, c.getZ() + 6.5, c.getX() + 0.5, c.getY() + 1.2, c.getZ() + 0.5);
            LOG.info("depth: camera {} rot {} {}", sp.position(), sp.getYRot(), sp.getXRot());
        }));
        clean(50, "depth_commander");
        // the map: the ally, the commander's circle, a recon mission's three points
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var m = new de.modernarms.fob.Missions.Mission();
            m.type = de.modernarms.fob.Missions.Type.RECON;
            m.target = at[0].offset(-60, 0, 120);
            m.squad = 2;
            m.emeralds = 18;
            m.player = sp.getUUID();
            m.deadline = lvl.getGameTime() + de.modernarms.fob.Missions.TIME;
            m.points = new long[]{at[0].offset(-140, 0, 90).asLong(), at[0].offset(-20, 0, 170).asLong(), at[0].offset(-120, 0, 220).asLong()};
            m.marked = 2;
            de.modernarms.fob.Missions.data(lvl).active = m;
            var d = de.modernarms.entity.Commanders.get(lvl);
            for (var id : d.guard) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
            if (d.commander != null && lvl.getEntity(d.commander) != null) lvl.getEntity(d.commander).discard();
            d.commander = null;
            d.guard.clear();
            sp.teleportTo(lvl, at[0].getX() + 10.5, at[0].getY() + 1, at[0].getZ() + 60.5, 0f, 0f);
        }));
        step(30, mc -> de.modernarms.client.map.MapClient.open());
        clean(40, "depth_map");
        // night at a camp: campfire, guards with flashlights
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                de.modernarms.fob.Missions.data(lvl).active = null;
                de.modernarms.entity.Commanders.get(lvl).active = false;
                BlockPos g = groundAt(lvl, at[0].offset(-90, 0, -70));
                at[2] = g;
                sp.teleportTo(lvl, g.getX() + 0.5, g.getY() + 30, g.getZ() + 0.5, 0f, 60f);
                lvl.setDayTime(13500);
            });
        });
        step(160, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos g = at[2];
            // a level patch for the camp
            for (int dx = -12; dx <= 12; dx++)
                for (int dz = -12; dz <= 12; dz++) {
                    lvl.setBlockAndUpdate(g.offset(dx, -1, dz), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
                    lvl.setBlockAndUpdate(g.offset(dx, -2, dz), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
                    for (int dy = 0; dy < 12; dy++) lvl.setBlockAndUpdate(g.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            lvl.setBlockAndUpdate(g.offset(0, 0, 0), net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState());
            de.modernarms.world.WeatherEvents.campfire(lvl, g);
            var roles = java.util.List.of(de.modernarms.entity.MercenaryRole.RIFLEMAN, de.modernarms.entity.MercenaryRole.RIFLEMAN,
                    de.modernarms.entity.MercenaryRole.HEAVY, de.modernarms.entity.MercenaryRole.RIFLEMAN);
            int i = 0;
            for (var merc : de.modernarms.entity.MercenaryRaids.squad(lvl, g, roles, g)) {
                merc.setRaidCenter(null);
                merc.setHome(g);
                double a = i++ * Math.PI / 2 + 0.4;
                // standing round the fire, looking out
                merc.moveTo(g.getX() + 0.5 + Math.cos(a) * 4, g.getY(), g.getZ() + 0.5 + Math.sin(a) * 4, (float) Math.toDegrees(a) - 90f, 15f);
                merc.setYHeadRot(merc.getYRot());
                merc.setNoAi(true);
            }
            look(sp, g.getX() + 11.5, g.getY() + 3.5, g.getZ() + 8.5, g.getX() + 0.5, g.getY() + 0.5, g.getZ() + 0.5);
        }));
        step(5, mc -> server(mc, sp -> LOG.info("depth: night camp {}, camera {}", at[2], sp.position())));
        clean(100, "depth_night");
        // morning fog
        step(5, mc -> {
            long day = 3;
            while (!de.modernarms.client.WeatherClient.foggyDay(day * 24000)) day++;
            long t = day * 24000 + 400;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var e : lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, new net.minecraft.world.phys.AABB(at[2]).inflate(40))) e.discard();
                lvl.setDayTime(t);
                BlockPos eye = groundAt(lvl, at[0].offset(-20, 0, -10));
                BlockPos far = groundAt(lvl, at[0].offset(70, 0, 40));
                look(sp, eye.getX() + 0.5, eye.getY() + 16, eye.getZ() + 0.5, far.getX() + 0.5, far.getY() + 2, far.getZ() + 0.5);
            });
        });
        clean(260, "depth_fog");
        // a sandstorm in the desert
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            var found = lvl.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.DESERT), sp.blockPosition(), 6400, 32, 64);
            LOG.info("depth: desert {}", found == null ? null : found.getFirst());
            BlockPos d = found != null ? found.getFirst() : at[0].offset(300, 0, 0);
            at[3] = d;
            sp.teleportTo(lvl, d.getX() + 0.5, 150, d.getZ() + 0.5, 0f, 20f);
            if (found == null) {
                lvl.getGameRules().getRule(GameRules.RULE_COMMAND_MODIFICATION_BLOCK_LIMIT).set(2000000, lvl.getServer());
                lvl.getServer().getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4).withSuppressedOutput(),
                        "fillbiome ~-96 -64 ~-96 ~96 319 ~96 minecraft:desert");
            }
        }));
        step(200, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos d = groundAt(lvl, at[3]);
            LOG.info("depth: desert ground {}", d);
            BlockPos far = groundAt(lvl, d.offset(40, 0, 12));
            int top = far.getY();
            for (int dx = -4; dx <= 4; dx += 2)
                for (int dz = -4; dz <= 4; dz += 2) top = Math.max(top, lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, d.getX() + dx, d.getZ() + dz));
            LOG.info("depth: storm camera at {} over {}, looking at {}", d, top, far);
            look(sp, d.getX() + 0.5, top + 5, d.getZ() + 0.5, far.getX() + 0.5, far.getY() + 2, far.getZ() + 0.5);
            lvl.setWeatherParameters(0, 12000, true, false);
        }));
        clean(300, "depth_sandstorm");
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void polishScenes() {
        BlockPos[] at = new BlockPos[4];
        step(20, mc -> {
            mc.options.renderDistance().set(10);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        // a few buildings, so the plan has something to show
        for (String b : new String[]{"motor_pool_1", "barracks_1", "depot_1", "medical_1"}) {
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
                BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 110, 0, 49);
                sp.teleportTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
                de.modernarms.fob.FobManager.buildRequested(sp, table, b);
            }));
            waitFob(b, 40);
        }
        // stock in the depot, guards posted
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var depot = de.modernarms.fob.FobRepair.depot(lvl);
            LOG.info("polish: depot containers {}", depot.size());
            net.minecraft.world.item.Item[] stock = {net.minecraft.world.item.Items.COBBLESTONE, net.minecraft.world.item.Items.IRON_INGOT,
                    net.minecraft.world.item.Items.OAK_PLANKS, net.minecraft.world.item.Items.GLASS, net.minecraft.world.item.Items.REDSTONE,
                    net.minecraft.world.item.Items.GREEN_WOOL, net.minecraft.world.item.Items.SAND, net.minecraft.world.item.Items.GUNPOWDER};
            int k = 0;
            for (var c : depot)
                for (int i = 0; i < Math.min(6, c.getContainerSize()); i++, k++)
                    c.setItem(i, new ItemStack(stock[k % stock.length], 64));
            sp.setGameMode(GameType.SURVIVAL);
        }));
        // the table, tab by tab
        String[] tabs = {"build", "situation", "guard", "depot"};
        int[] idx = {0, 1, 2, 4};
        for (int i = 0; i < tabs.length; i++) {
            int t = idx[i];
            String name = tabs[i];
            step(5, mc -> {
                mc.options.hideGui = false;
                de.modernarms.client.FobScreen.lastTab = t;
                server(mc, sp -> {
                    ServerLevel lvl = sp.serverLevel();
                    BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
                    BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 110, 0, 49);
                    look(sp, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, table.getX() + 0.5, table.getY() + 0.5, table.getZ() + 0.5);
                    de.modernarms.fob.FobManager.openMenu(sp, table);
                });
            });
            clean(30, "table_" + name);
        }
        // the new missions on offer
        step(5, mc -> {
            mc.setScreen(null);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var d = de.modernarms.fob.Missions.data(lvl);
                d.offers.clear();
                d.active = null;
                // the test world's base stands on a raised platform: the convoy sets off on the flat land in front of it
                BlockPos gate = de.modernarms.fob.FobManager.world(lvl, 95, 0, -12).offset(0, 0, -60);
                gate = lvl.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gate);
                var types = new de.modernarms.fob.Missions.Type[]{de.modernarms.fob.Missions.Type.CONVOY, de.modernarms.fob.Missions.Type.AIRDROP,
                        de.modernarms.fob.Missions.Type.VILLAGE, de.modernarms.fob.Missions.Type.CAMP};
                BlockPos[] targets = {gate.offset(0, 0, -170), gate.offset(260, 0, -300), gate.offset(-210, 0, -120), gate.offset(150, 0, 160)};
                for (int i = 0; i < types.length; i++) {
                    var m = new de.modernarms.fob.Missions.Mission();
                    m.type = types[i];
                    m.target = targets[i];
                    m.squad = 4 + i;
                    m.emeralds = 16 + 4 * i;
                    m.blueprint = i == 3;
                    if (types[i] == de.modernarms.fob.Missions.Type.CONVOY) {
                        m.from = gate;
                        m.place = "village";
                    }
                    if (types[i] == de.modernarms.fob.Missions.Type.VILLAGE) m.place = "village";
                    d.offers.add(m);
                }
                at[0] = gate;
                at[1] = targets[0];
                at[2] = targets[2];
                BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
                de.modernarms.fob.FobManager.openMenu(sp, table);
            });
        });
        step(10, mc -> {
            var screen = mc.screen instanceof de.modernarms.client.FobScreen ? mc.screen : null;
            if (screen != null) {
                // the missions tab
                for (var w : screen.children())
                    if (w instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().startsWith(
                            net.minecraft.client.resources.language.I18n.get("screen.modernarms.fob.tab.missions"))) b.onPress();
            }
        });
        clean(30, "missions_new");
        // the convoy: taken on, at the gate, on its way with an escort
        step(5, mc -> {
            mc.setScreen(null);
            server(mc, sp -> {
                sp.setGameMode(GameType.CREATIVE);
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                de.modernarms.fob.Missions.accept(sp, 0);
                look(sp, at[0].getX() + 14.5, at[0].getY() + 6, at[0].getZ() - 22.5, at[0].getX() + 0.5, at[0].getY() + 1, at[0].getZ() - 4.5);
            });
        });
        clean(60, "convoy_1start");
        for (int k = 0; k < 14; k++)
            step(25, mc -> server(mc, sp -> {
                var m = de.modernarms.fob.Missions.data(sp.serverLevel()).active;
                if (m == null || m.trucks.isEmpty()) return;
                var lead = sp.serverLevel().getEntity(m.trucks.getFirst());
                if (lead != null) look(sp, lead.getX() + 12, lead.getY() + 7, lead.getZ() + 14, lead.getX(), lead.getY() + 1, lead.getZ());
            }));
        clean(10, "convoy_2drive");
        step(5, mc -> server(mc, sp -> {
            var m = de.modernarms.fob.Missions.data(sp.serverLevel()).active;
            if (m == null) return;
            for (int i = 0; i < m.leg.length; i++) m.leg[i] = Math.max(m.leg[i], 5);
            LOG.info("polish: convoy legs {}, trucks {}", java.util.Arrays.toString(m.leg), m.trucks.size());
        }));
        step(45, mc -> server(mc, sp -> {
            var m = de.modernarms.fob.Missions.data(sp.serverLevel()).active;
            LOG.info("polish: ambushed {}, mercs {}", m == null ? null : m.ambushed, m == null ? 0 : m.members.size());
            if (m == null || m.trucks.isEmpty()) return;
            var lead = sp.serverLevel().getEntity(m.trucks.getFirst());
            if (lead != null) look(sp, lead.getX() - 16, lead.getY() + 9, lead.getZ() + 6, lead.getX() + 10, lead.getY(), lead.getZ() - 14);
        }));
        clean(40, "convoy_3ambush");
        step(5, mc -> {
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var d = de.modernarms.fob.Missions.data(lvl);
                var m = d.active;
                if (m != null) {
                    for (var id : m.members) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
                    for (var id : m.trucks) if (lvl.getEntity(id) != null) lvl.getEntity(id).ejectPassengers();
                    for (var id : m.trucks) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
                    for (var id : m.crew) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
                }
                d.active = null;
            });
        });
        // the airdrop: a helicopter over the cut-off patrol, a package on its way down
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var d = de.modernarms.fob.Missions.data(lvl);
            BlockPos zone = at[0].offset(-120, 0, -60);
            zone = lvl.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, zone);
            var m = new de.modernarms.fob.Missions.Mission();
            m.type = de.modernarms.fob.Missions.Type.AIRDROP;
            m.target = zone;
            m.squad = 3;
            m.emeralds = 15;
            m.player = sp.getUUID();
            m.deadline = lvl.getGameTime() + 48000;
            d.active = m;
            at[3] = zone;
            sp.getInventory().setItem(0, new ItemStack(de.modernarms.registry.ModItems.SUPPLY_BUNDLE.get(), 3));
            sp.getInventory().selected = 0;
            sp.teleportTo(zone.getX() + 30.5, zone.getY() + 6, zone.getZ() + 20.5);
        }));
        // a package out of a helicopter passing over (as the package item does from an aircraft)
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var e = de.modernarms.registry.ModEntities.SUPPLY_DROP.get().create(lvl);
            e.moveTo(at[3].getX() + 3.5, at[3].getY() + 30, at[3].getZ() + 2.5, 0, 0);
            e.setMission(true);
            lvl.addFreshEntity(e);
            de.modernarms.fob.Missions.packageDropped(lvl);
            LOG.info("polish: package dropped, patrol {}",
                    de.modernarms.fob.Missions.data(lvl).active == null ? -1 : de.modernarms.fob.Missions.data(lvl).active.crew.size());
            look(sp, at[3].getX() + 22.5, at[3].getY() + 9, at[3].getZ() + 18.5, at[3].getX() + 2, at[3].getY() + 16, at[3].getZ() + 2);
        }));
        clean(30, "airdrop_1drop");
        step(80, mc -> server(mc, sp -> look(sp, at[3].getX() + 14.5, at[3].getY() + 5, at[3].getZ() + 12.5, at[3].getX(), at[3].getY(), at[3].getZ())));
        clean(100, "airdrop_2patrol");
        step(5, mc -> {
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var d = de.modernarms.fob.Missions.data(lvl);
                var m = d.active;
                if (m != null) {
                    for (var id : m.members) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
                    for (var id : m.crew) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
                }
                d.active = null;
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(at[3]).inflate(60)))
                    v.discard();
            });
        });
        // the village: villagers, the time runs out, the first wave
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos v = lvl.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[2]);
            at[2] = v;
            for (int i = 0; i < 6; i++) {
                var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(lvl);
                villager.moveTo(v.getX() + i * 2, v.getY(), v.getZ() + (i % 2) * 3, 0, 0);
                lvl.addFreshEntity(villager);
            }
            var m = new de.modernarms.fob.Missions.Mission();
            m.type = de.modernarms.fob.Missions.Type.VILLAGE;
            m.target = v;
            m.squad = 4;
            m.emeralds = 18;
            m.place = "village";
            m.player = sp.getUUID();
            m.deadline = lvl.getGameTime() + 48000;
            m.arrival = lvl.getGameTime() + 60;
            de.modernarms.fob.Missions.data(lvl).active = m;
            look(sp, v.getX() - 14.5, v.getY() + 6, v.getZ() + 16.5, v.getX() + 4, v.getY() + 1, v.getZ());
        }));
        step(140, mc -> server(mc, sp -> {
            var m = de.modernarms.fob.Missions.data(sp.serverLevel()).active;
            LOG.info("polish: village wave {}, mercs {}", m == null ? -1 : m.wave, m == null ? 0 : m.members.size());
            if (m != null && !m.members.isEmpty() && sp.serverLevel().getEntity(m.members.getFirst()) instanceof net.minecraft.world.entity.Entity e)
                look(sp, e.getX() + 10, e.getY() + 5, e.getZ() + 10, e.getX(), e.getY() + 1, e.getZ());
        }));
        clean(30, "village_wave");
        step(5, mc -> {
            mc.gui.getChat().clearMessages(false);
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var d = de.modernarms.fob.Missions.data(lvl);
                if (d.active != null) for (var id : d.active.members) if (lvl.getEntity(id) != null) lvl.getEntity(id).discard();
                d.active = null;
                for (var r : java.util.List.copyOf(de.modernarms.entity.MercenaryRaids.active())) r.bar.removeAllPlayers();
            });
        });
        // a new mercenary camp: reported, then put up where nobody watches
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var camps = de.modernarms.entity.MercenaryCamps.get(lvl);
            var c = de.modernarms.entity.MercenaryCamps.plan(lvl, camps);
            LOG.info("polish: camp planned at {}", c == null ? null : c.site);
            var near = new de.modernarms.entity.MercenaryCamps.Camp();
            near.site = at[0].offset(160, 0, -200);
            camps.camps.add(near);
            sp.teleportTo(near.site.getX() + 90.5, sp.getY(), near.site.getZ() + 0.5);
            at[3] = near.site;
        }));
        step(60, mc -> server(mc, sp -> {
            var camps = de.modernarms.entity.MercenaryCamps.get(sp.serverLevel());
            var near = camps.camps.getLast();
            LOG.info("polish: camp built {}", de.modernarms.entity.MercenaryCamps.build(sp.serverLevel(), near));
            BlockPos m = near.mid != null ? near.mid : near.site;
            look(sp, m.getX() + 28.5, m.getY() + 14, m.getZ() + 26.5, m.getX(), m.getY() + 1, m.getZ());
        }));
        clean(60, "newcamp");
        // the map with the reported camp
        step(5, mc -> {
            mc.gui.getChat().clearMessages(false);
            mc.setScreen(new de.modernarms.client.map.MilitaryMapScreen());
        });
        clean(40, "newcamp_map");
        // the field manual with pictures
        step(5, mc -> {
            mc.setScreen(null);
            de.modernarms.client.ManualScreen.open();
        });
        for (String c : new String[]{"fob", "vehicles", "workshop"}) {
            int ci = java.util.Arrays.asList(de.modernarms.item.FieldManualItem.CHAPTERS).indexOf(c);
            step(8, mc -> ((de.modernarms.client.ManualScreen) mc.screen).openChapter(ci));
            step(8, mc -> shot(mc, "manual_pic_" + c));
        }
        step(10, mc -> {
            mc.setScreen(null);
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void flareScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(18000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.LEOPARD2, -4.0, 14.5, 160f);
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.PUMA, 5.0, 16.5, 200f);
                look(sp, 0.5, -57.0, -2.0, 0.5, -59.5, 12.0);
            });
        });
        step(30, mc -> shot(mc, "flare_dark"));
        step(5, mc -> server(mc, sp -> {
            var g = new de.modernarms.entity.GrenadeEntity(sp.serverLevel(), null, de.modernarms.entity.GrenadeEntity.Kind.ILLUM, 2);
            g.setPos(0.5, -59.8, 9.5);
            g.setDeltaMovement(Vec3.ZERO);
            sp.serverLevel().addFreshEntity(g);
        }));
        step(60, mc -> shot(mc, "flare_lit"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var f : lvl.getEntitiesOfClass(de.modernarms.vehicle.IllumFlareEntity.class, sp.getBoundingBox().inflate(80))) f.discard();
            lvl.setDayTime(6000);
            var g = new de.modernarms.entity.GrenadeEntity(lvl, null, de.modernarms.entity.GrenadeEntity.Kind.INCENDIARY, 2);
            g.setPos(0.5, -59.8, 5.5);
            g.setDeltaMovement(Vec3.ZERO);
            lvl.addFreshEntity(g);
            look(sp, 0.5, -57.5, -1.0, 0.5, -59.8, 5.5);
        }));
        step(40, mc -> shot(mc, "incendiary"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Leopard 2A7 and Puma from all sides, bare and with their kit, then in desert paint. */
    private static void germanScenes() {
        var LE = de.modernarms.vehicle.VehicleType.LEOPARD2;
        var PU = de.modernarms.vehicle.VehicleType.PUMA;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
                spawnVehicle(lvl, LE, -3.0, 8.5, 200f);
                spawnVehicle(lvl, PU, 4.5, 8.5, 200f);
                look(sp, 0.5, -57.0, 1.5, 0.5, -59.3, 8.5);
            });
        });
        step(40, mc -> shot(mc, "de_front"));
        step(5, mc -> server(mc, sp -> look(sp, -9.5, -57.3, 4.5, -3.0, -59.0, 8.5)));
        step(25, mc -> shot(mc, "de_leo_side"));
        step(5, mc -> server(mc, sp -> look(sp, 1.0, -57.0, 15.5, 1.0, -59.3, 8.5)));
        step(25, mc -> shot(mc, "de_back"));
        step(5, mc -> server(mc, sp -> look(sp, 10.5, -57.3, 4.5, 4.5, -59.0, 8.5)));
        step(25, mc -> shot(mc, "de_puma_side"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
            spawnVehicle(lvl, LE, -3.0, 8.5, 160f, de.modernarms.vehicle.VehicleUpgrade.LEOPARD_RWS, de.modernarms.vehicle.VehicleUpgrade.LEOPARD_SMOKE)
                    .setCamo(de.modernarms.vehicle.Camo.DESERT);
            spawnVehicle(lvl, PU, 4.5, 8.5, 160f, de.modernarms.vehicle.VehicleUpgrade.PUMA_ATGM, de.modernarms.vehicle.VehicleUpgrade.PUMA_SMOKE)
                    .setCamo(de.modernarms.vehicle.Camo.DESERT);
            look(sp, -3.5, -56.8, 2.0, 1.0, -59.3, 8.5);
        }));
        step(40, mc -> shot(mc, "de_kit"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Paint schemes: four vehicles in each scheme, then a row of tanks in all of them. */
    private static void camoScenes() {
        de.modernarms.vehicle.VehicleType[] four = {de.modernarms.vehicle.VehicleType.FENNEK, de.modernarms.vehicle.VehicleType.TANK,
                de.modernarms.vehicle.VehicleType.IFV, de.modernarms.vehicle.VehicleType.JEEP};
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
            });
        });
        for (var c : de.modernarms.vehicle.Camo.values()) {
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
                double x = -9;
                for (var t : four) {
                    spawnVehicle(lvl, t, x + t.width / 2, 8.5, 160f).setCamo(c);
                    x += t.width + 2.0;
                }
                look(sp, -4.0, -55.0, -4.5, 1.0, -59.5, 8.5);
            }));
            step(40, mc -> shot(mc, "camo_" + c.name().toLowerCase()));
        }
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80))) v.discard();
            int i = 0;
            for (var c : de.modernarms.vehicle.Camo.values())
                spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, -16 + 6.5 * i++, 10.5, 150f).setCamo(c);
            look(sp, -14.0, -54.0, -6.0, 0.0, -59.5, 10.5);
        }));
        step(40, mc -> shot(mc, "camo_row"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The Bundeswehr package: the Wiesel from all sides, with its kit, then the five guns. */
    private static void bundeswehrScenes() {
        var WI = de.modernarms.vehicle.VehicleType.WIESEL;
        var FE = de.modernarms.vehicle.VehicleType.FENNEK;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, WI, -2.5, 6.5, 200f);
                spawnVehicle(lvl, FE, 4.5, 6.5, 200f);
                look(sp, -1.0, -56.5, -2.0, 0.5, -59.5, 6.5);
            });
        });
        step(40, mc -> shot(mc, "bw_wiesel_front"));
        step(5, mc -> server(mc, sp -> look(sp, -9.0, -56.0, 12.0, -2.5, -59.5, 6.5)));
        step(25, mc -> shot(mc, "bw_wiesel_back"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(60))) v.discard();
            spawnVehicle(lvl, WI, -2.5, 6.5, 150f, de.modernarms.vehicle.VehicleUpgrade.WIESEL_CAMO, de.modernarms.vehicle.VehicleUpgrade.WIESEL_SMOKE);
            look(sp, -8.0, -56.0, 1.0, -2.5, -59.5, 6.5);
        }));
        step(30, mc -> shot(mc, "bw_wiesel_kit"));
        step(5, mc -> server(mc, sp -> sp.startRiding(find(sp, e -> e.type == WI), true)));
        step(5, mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        step(30, mc -> mc.options.hideGui = false);
        step(5, mc -> shot(mc, "bw_wiesel_gunner"));
        step(5, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, sp -> {
                sp.stopRiding();
                for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(60))) v.discard();
            });
        });
        gunScenes("bw", new String[]{"p8", "g95", "g28", "mg5", "pzf3"}, new int[]{0, 0, 0, 0, 0});
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void abilityScenes() {
        var J = de.modernarms.vehicle.VehicleType.JEEP;
        var M = de.modernarms.vehicle.VehicleType.MORTAR;
        var T = de.modernarms.vehicle.VehicleType.TANK;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                var jeep = spawnVehicle(lvl, J, 0.5, 6.5, 0f);
                jeep.setFuel(40f);
                spawnVehicle(lvl, M, 0.5, 3.2, 0f);
                spawnVehicle(lvl, T, 30.5, 0.5, 0f).setFuel(50f);
                for (int i = 0; i < 5; i++) {
                    var husk = EntityType.HUSK.create(lvl);
                    husk.moveTo(26.5 + i * 2, -60, 30 + (i % 2) * 3, 180, 0);
                    husk.setNoAi(true);
                    lvl.addFreshEntity(husk);
                }
                for (int x = 22; x <= 40; x += 3) lvl.setBlockAndUpdate(new BlockPos(x, -60, 26), Blocks.OAK_LEAVES.defaultBlockState());
                look(sp, 6.5, -58.5, 1.0, 0.5, -59.5, 4.5);
            });
        });
        step(60, mc -> server(mc, sp -> {
            var jeep = find(sp, e -> e.type == J);
            sp.startRiding(jeep, true);
            jeep.ability(sp, false);
        }));
        step(10, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(-110f);
            mc.player.setXRot(25f);
        });
        step(10, mc -> shot(mc, "tow_hitched"));
        step(2, mc -> {
            key(mc.options.keyUp, true);
            key(mc.options.keyLeft, true);
        });
        step(30, mc -> key(mc.options.keyLeft, false));
        step(25, mc -> {
            key(mc.options.keyUp, false);
            mc.player.setYRot(mc.player.getVehicle().getYRot() - 110f);
        });
        step(25, mc -> shot(mc, "tow_driving"));
        step(2, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            server(mc, sp -> {
                var jeep = find(sp, e -> e.type == J);
                sp.stopRiding();
                var side = jeep.worldPoint(new net.minecraft.world.phys.Vec3(-7, 2.2, -1.6));
                var mid = jeep.worldPoint(new net.minecraft.world.phys.Vec3(0, 0.5, -1.6));
                look(sp, side.x, side.y, side.z, mid.x, mid.y, mid.z);
            });
        });
        step(25, mc -> shot(mc, "tow_side"));
        // night: the tank gunner's thermal sight, then an illumination flare over the husks
        step(5, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            server(mc, sp -> {
                sp.stopRiding();
                sp.serverLevel().setDayTime(18000);
                var tank = find(sp, e -> e.type == T);
                sp.startRiding(tank, true);
            });
        });
        step(40, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(2f);
            mc.options.hideGui = false;
        });
        step(30, mc -> shot(mc, "night_plain"));
        step(2, mc -> KeyMapping.click(ModKeysAccess.ability()));
        step(30, mc -> shot(mc, "thermal"));
        step(2, mc -> KeyMapping.click(ModKeysAccess.ability()));
        step(5, mc -> server(mc, sp -> {
            sp.stopRiding();
            look(sp, 31.5, -58.0, 8.0, 31.5, -59.5, 30.0);
            var lvl = sp.serverLevel();
            lvl.addFreshEntity(new de.modernarms.vehicle.IllumFlareEntity(lvl, new net.minecraft.world.phys.Vec3(31.5, -32, 32), net.minecraft.world.phys.Vec3.ZERO));
        }));
        step(40, mc -> shot(mc, "flare_high"));
        step(260, mc -> shot(mc, "flare_low"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Soldiers at the wheel: the commander rides as gunner, sends the jeep off with G, swaps seats, then a helicopter. */
    private static void crewScenes() {
        var J = de.modernarms.vehicle.VehicleType.JEEP;
        var H = de.modernarms.vehicle.VehicleType.HELICOPTER;
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
            sp.setGameMode(GameType.SURVIVAL);
            sp.getAbilities().invulnerable = true;
            var jeep = spawnVehicle(lvl, J, 0.5, 0.5, 0f);
            var s = de.modernarms.entity.SoldierEntity.recruit(sp, de.modernarms.entity.SoldierRole.RIFLEMAN, new net.minecraft.world.phys.Vec3(2.5, -60, 0.5));
            s.orderHold(s.position());
            s.startRiding(jeep, true);
            sp.teleportTo(-2.5, -60, 0.5);
            sp.setShiftKeyDown(true);
            jeep.interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
            sp.setShiftKeyDown(false);
            LOG.info("AUTOTEST crew: aboard={} driver={}", jeep.getPassengers(), jeep.getControllingPassenger());
        }));
        step(30, mc -> {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(0f);
            mc.player.setXRot(12f);
        });
        step(20, mc -> shot(mc, "crew_aboard"));
        // tap G looking down the road: the soldier drives there
        step(2, mc -> key(de.modernarms.client.ModKeys.CREW_ORDER, true));
        step(3, mc -> key(de.modernarms.client.ModKeys.CREW_ORDER, false));
        step(10, mc -> shot(mc, "crew_order"));
        step(60, mc -> shot(mc, "crew_driving"));
        step(80, mc -> server(mc, sp -> LOG.info("AUTOTEST crew: jeep at {} speed {}", sp.getVehicle().position(),
                ((de.modernarms.vehicle.VehicleEntity) sp.getVehicle()).measuredSpeed)));
        // hold G: swap seats with the soldier
        step(2, mc -> key(de.modernarms.client.ModKeys.CREW_ORDER, true));
        step(20, mc -> key(de.modernarms.client.ModKeys.CREW_ORDER, false));
        step(10, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("AUTOTEST crew: after swap driver={}", v.getControllingPassenger());
            shot(mc, "crew_swapped");
        });
        // a helicopter: the soldier flies, the commander in the front seat sends it off
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var jeep = (de.modernarms.vehicle.VehicleEntity) sp.getVehicle();
            sp.stopRiding();
            var heli = spawnVehicle(lvl, H, 30.5, 40.5, 0f);
            var s = de.modernarms.entity.SoldierEntity.squad(sp).get(0);
            s.stopRiding();
            s.orderHold(heli.position());
            s.startRiding(heli, true);
            sp.teleportTo(27.5, -60, 40.5);
            sp.setShiftKeyDown(true);
            heli.interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
            sp.setShiftKeyDown(false);
            jeep.discard();
            LOG.info("AUTOTEST crew: heli aboard={}", heli.getPassengers());
        }));
        step(20, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(0f);
            mc.player.setXRot(8f);
        });
        step(5, mc -> key(de.modernarms.client.ModKeys.CREW_ORDER, true));
        step(3, mc -> key(de.modernarms.client.ModKeys.CREW_ORDER, false));
        step(160, mc -> shot(mc, "crew_heli_up"));
        step(140, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("AUTOTEST crew: heli at {}", v.position());
            mc.player.setXRot(25f);
            shot(mc, "crew_heli_there");
        });
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void soldierScenes() {
        var J = de.modernarms.vehicle.VehicleType.JEEP;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                lvl.setBlockAndUpdate(new BlockPos(0, -60, 4), de.modernarms.registry.ModBlocks.BARRACKS.get().defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH));
                lvl.setBlockAndUpdate(new BlockPos(1, -60, 4), de.modernarms.registry.ModBlocks.BARRACKS.get().defaultBlockState()
                        .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.EAST));
                look(sp, 2.5, -59.0, 8.5, 0.5, -59.5, 4.5);
            });
        });
        step(40, mc -> shot(mc, "barracks_block"));
        step(5, mc -> {
            mc.options.hideGui = false;
            de.modernarms.client.SoldierClient.openBarracks(new BlockPos(0, -60, 4));
        });
        step(10, mc -> shot(mc, "barracks_screen"));
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> {
                var roles = de.modernarms.entity.SoldierRole.values();
                for (int i = 0; i < roles.length; i++) {
                    var s = de.modernarms.entity.SoldierEntity.recruit(sp, roles[i], new net.minecraft.world.phys.Vec3(-4.3 + i * 1.4, -60, 7.0));
                    s.orderHold(s.position());
                    s.setYRot(180f);
                    s.setYHeadRot(180f);
                    s.setYBodyRot(180f);
                }
                look(sp, 0.0, -58.4, 1.2, 0.0, -59.0, 7.0);
            });
        });
        step(30, mc -> shot(mc, "soldiers_lineup"));
        // contact: husks coming in from the north-east, the squad holds and fires
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < 5; i++) {
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(-6 + i * 3, -60, 30 + (i % 2) * 2, 180, 0);
                lvl.addFreshEntity(husk);
            }
            look(sp, 1.0, -57.6, 1.5, 0.0, -59.0, 20.0);
        }));
        step(45, mc -> shot(mc, "soldiers_fight1"));
        step(30, mc -> shot(mc, "soldiers_fight2"));
        // mount up: the rifleman gets on the jeep's MG
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var jeep = spawnVehicle(lvl, J, 10.5, 8.5, 0f);
            jeep.setAmmo(de.modernarms.vehicle.VehicleWeapon.HMG, 200);
            sp.startRiding(jeep, true);
            for (var s : de.modernarms.entity.SoldierEntity.squad(sp))
                if (s.role() == de.modernarms.entity.SoldierRole.RIFLEMAN) s.orderBoard(jeep);
            for (int i = 0; i < 3; i++) {
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(8 + i * 3, -60, 34, 180, 0);
                lvl.addFreshEntity(husk);
            }
        }));
        step(80, mc -> {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(160f);
            mc.player.setXRot(15f);
        });
        step(20, mc -> shot(mc, "soldier_jeep_gun"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** (the client key class lives in the main source set) */
    private static final class ModKeysAccess {
        static com.mojang.blaze3d.platform.InputConstants.Key ability() {
            return de.modernarms.client.ModKeys.ABILITY.getKey();
        }

        static com.mojang.blaze3d.platform.InputConstants.Key fireMode() {
            return de.modernarms.client.ModKeys.FIRE_MODE.getKey();
        }
    }

    private static void artilleryScenes() {
        var RT = de.modernarms.vehicle.VehicleType.ROCKET_TRUCK;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, RT, 0.5, 12.5, 210f);
                spawnVehicle(lvl, RT, 16.5, 12.5, 150f, de.modernarms.vehicle.VehicleUpgrade.TRUCK_ARMOR,
                        de.modernarms.vehicle.VehicleUpgrade.TRUCK_FCS, de.modernarms.vehicle.VehicleUpgrade.TRUCK_CRANE,
                        de.modernarms.vehicle.VehicleUpgrade.TRUCK_CAMO, de.modernarms.vehicle.VehicleUpgrade.TRUCK_FUEL);
                look(sp, 6.5, -58.3, 5.0, 0.5, -59.0, 12.5);
            });
        });
        step(40, mc -> shot(mc, "art_truck"));
        step(5, mc -> server(mc, sp -> look(sp, -6.5, -57.8, 19.5, 0.5, -59.0, 12.5)));
        step(25, mc -> shot(mc, "art_truck_rear"));
        step(5, mc -> server(mc, sp -> look(sp, 22.5, -58.0, 6.0, 16.5, -59.0, 12.5)));
        step(25, mc -> shot(mc, "art_truck_upg"));
        step(5, mc -> server(mc, sp -> look(sp, 9.5, -57.5, 19.5, 16.5, -59.0, 12.5)));
        step(25, mc -> shot(mc, "art_truck_upg_rear"));
        // fire mission: the upgraded truck broadside to a target area 120 blocks away
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int x = -6; x <= 6; x++)
                for (int z = 126; z <= 134; z++) if ((x + z) % 3 == 0) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.STONE_BRICKS.defaultBlockState());
            for (int i = 0; i < 6; i++) {
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(-5 + i * 2, -60, 130, 0, 0);
                husk.setNoAi(true);
                lvl.addFreshEntity(husk);
            }
            find(sp, e -> e.type == RT && e.upgrades() == 0).discard();
            var v = find(sp, e -> e.type == RT && e.upgrades() != 0);
            v.moveTo(0.5, -60, 10.5, 90f, 0f);
            v.turretYaw = v.prevTurretYaw = 90f;
            sp.teleportTo(lvl, 0.5, -60, 8.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> sp.startRiding(find(sp, e -> e.type == RT && e.upgrades() != 0), true)));
        step(10, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> sp.setGameMode(GameType.SURVIVAL));
            var t = new net.minecraft.world.phys.Vec3(0.5, -59.0, 130.5);
            var d = t.subtract(mc.player.getEyePosition());
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        });
        step(5, mc -> shot(mc, "art_traverse"));
        step(70, mc -> {
            shot(mc, "art_aim");
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("ARTY aim {} state {} dist {} sol {} pitch {} yaw {} onTarget {}", v.aimPoint, v.aimState, v.aimDistance,
                    v.solution, v.gunPitch, v.turretYaw, v.onTarget());
        });
        step(2, mc -> key(mc.options.keyAttack, true));
        step(6, mc -> shot(mc, "art_fire"));
        step(12, mc -> shot(mc, "art_ripple"));
        step(30, mc -> key(mc.options.keyAttack, false));
        step(10, mc -> shot(mc, "art_reload"));
        step(30, mc -> shot(mc, "art_impact1"));
        step(10, mc -> shot(mc, "art_impact2"));
        step(15, mc -> {
            shot(mc, "art_impact3");
            server(mc, sp -> LOG.info("ARTY husks left: {}", sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                    new net.minecraft.world.phys.AABB(-20, -64, 110, 20, -40, 150)).size()));
        });
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void emplacementScenes() {
        var HMG = de.modernarms.vehicle.VehicleType.HMG_TRIPOD;
        var MOR = de.modernarms.vehicle.VehicleType.MORTAR;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, HMG, 0.5, 8.5, 0f);
                spawnVehicle(lvl, MOR, 5.5, 8.5, 0f);
                // sandbag-ish wall and targets downrange
                for (int x = -10; x <= 2; x++)
                    for (int y = -60; y <= -56; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, 40), Blocks.STONE_BRICKS.defaultBlockState());
                for (int x = -6; x <= 14; x++)
                    for (int z = 66; z <= 74; z++) if ((x + z) % 4 == 0) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.COBBLESTONE.defaultBlockState());
                for (int i = 0; i < 5; i++) {
                    var husk = EntityType.HUSK.create(lvl);
                    husk.moveTo(2 + i * 2, -60, 70, 180, 0);
                    husk.setNoAi(true);
                    lvl.addFreshEntity(husk);
                }
                look(sp, -2.5, -58.6, 5.8, 0.5, -59.4, 8.3);
            });
        });
        step(40, mc -> shot(mc, "emp_hmg"));
        step(5, mc -> server(mc, sp -> look(sp, 3.0, -58.6, 11.8, 0.5, -59.4, 8.3)));
        step(25, mc -> shot(mc, "emp_hmg_front"));
        step(5, mc -> server(mc, sp -> look(sp, 8.5, -58.6, 6.0, 5.5, -59.4, 8.3)));
        step(25, mc -> shot(mc, "emp_mortar"));
        step(5, mc -> server(mc, sp -> look(sp, 3.0, -58.8, 10.5, 5.5, -59.2, 8.3)));
        step(25, mc -> shot(mc, "emp_mortar_front"));
        // man the heavy MG
        step(5, mc -> server(mc, sp -> {
            var v = find(sp, e -> e.type == HMG);
            sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new ItemStack(ModItems.AMMO.get(de.modernarms.gun.Caliber.C50BMG).get(), 64));
            v.interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
            sp.stopRiding();
            sp.setGameMode(GameType.SURVIVAL);
            sp.startRiding(v, true);
        }));
        step(10, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(2f);
        });
        step(20, mc -> shot(mc, "emp_hmg_fp"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(6, mc -> shot(mc, "emp_hmg_fire"));
        step(6, mc -> key(mc.options.keyAttack, false));
        step(5, mc -> {
            mc.player.setYRot(-50f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        step(25, mc -> shot(mc, "emp_hmg_swing"));
        step(2, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step(10, mc -> shot(mc, "emp_hmg_gunner"));
        // the mortar: look at the target area 60 blocks away, the tube lays itself
        step(5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, sp -> {
                var v = find(sp, e -> e.type == MOR);
                sp.stopRiding();
                sp.setGameMode(GameType.CREATIVE);
                sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModItems.MORTAR_SHELL.get(), 8));
                v.interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
                sp.stopRiding();
                sp.setGameMode(GameType.SURVIVAL);
                sp.startRiding(v, true);
            });
        });
        step(10, mc -> {
            var t = new net.minecraft.world.phys.Vec3(6.5, -60.0, 70.5);
            var d = t.subtract(mc.player.getEyePosition());
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        });
        step(5, mc -> shot(mc, "emp_mortar_lay"));
        step(50, mc -> {
            shot(mc, "emp_mortar_aim");
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("MORTAR aim {} state {} dist {} sol {} pitch {} onTarget {}", v.aimPoint, v.aimState, v.aimDistance, v.solution,
                    v.gunPitch, v.onTarget());
        });
        step(2, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(10, mc -> shot(mc, "emp_mortar_3p"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(3, mc -> key(mc.options.keyAttack, false));
        step(3, mc -> shot(mc, "emp_mortar_fire"));
        for (int i = 0; i < 6; i++) step(i == 0 ? 0 : 16, mc -> server(mc, sp -> sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.ShellEntity.class,
                sp.getBoundingBox().inflate(200)).forEach(sh -> LOG.info("MORTAR shell at {} v {}", sh.position(), sh.getDeltaMovement()))));
        step(2, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step(10, mc -> shot(mc, "emp_mortar_reload"));
        step(2, mc -> {
            shot(mc, "emp_mortar_impact");
            server(mc, sp -> LOG.info("MORTAR husks left: {}", sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                    new net.minecraft.world.phys.AABB(-20, -64, 50, 30, -40, 90)).size()));
        });
        step(4, mc -> shot(mc, "emp_mortar_impact2"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void helicopterScenes() {
        var HT = de.modernarms.vehicle.VehicleType.HELICOPTER;
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, HT, 0.5, 12.5, 210f);
                spawnVehicle(lvl, HT, 18.5, 12.5, 150f, de.modernarms.vehicle.VehicleUpgrade.HELI_ARMOR,
                        de.modernarms.vehicle.VehicleUpgrade.HELI_ATGM, de.modernarms.vehicle.VehicleUpgrade.HELI_SIGHT,
                        de.modernarms.vehicle.VehicleUpgrade.HELI_FLARES, de.modernarms.vehicle.VehicleUpgrade.HELI_FUEL);
                look(sp, 7.5, -57.5, 4.0, 0.5, -58.6, 12.5);
            });
        });
        step(40, mc -> shot(mc, "heli"));
        step(5, mc -> server(mc, sp -> look(sp, -7.0, -56.5, 20.5, 0.5, -58.6, 12.5)));
        step(25, mc -> shot(mc, "heli_rear"));
        step(5, mc -> server(mc, sp -> look(sp, 25.5, -57.5, 5.5, 18.5, -58.6, 12.5)));
        step(25, mc -> shot(mc, "heli_upg"));
        step(5, mc -> server(mc, sp -> look(sp, 10.5, -55.5, 19.0, 18.5, -58.6, 12.5)));
        step(25, mc -> shot(mc, "heli_upg_rear"));
        // flight: the upgraded one, pointing north towards a row of targets
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            find(sp, e -> e.type == HT && e.upgrades() == 0).discard();
            for (int i = 0; i < 5; i++) {
                var husk = EntityType.HUSK.create(lvl);
                husk.moveTo(-4 + i * 2, -60, 75, 0, 0);
                husk.setNoAi(true);
                lvl.addFreshEntity(husk);
            }
            for (int x = -5; x <= 5; x++) lvl.setBlockAndUpdate(new BlockPos(x, -60, 78), Blocks.STONE_BRICKS.defaultBlockState());
            var v = find(sp, e -> e.type == HT && e.upgrades() != 0);
            v.moveTo(0.5, -60, 10.5, 0f, 0f);
            v.turretYaw = v.prevTurretYaw = 0f;
            sp.teleportTo(lvl, 0.5, -60, 8.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SURVIVAL);
            sp.startRiding(find(sp, e -> e.type == HT && e.upgrades() != 0), true);
        }));
        step(5, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(30, mc -> shot(mc, "heli_spool"));
        step(80, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("HELI rotor {} y {}", v.rotor, v.getY());
            key(mc.options.keyJump, true);
        });
        step(30, mc -> shot(mc, "heli_climb"));
        step(10, mc -> {
            key(mc.options.keyJump, false);
            key(mc.options.keyUp, true);
        });
        step(25, mc -> shot(mc, "heli_forward"));
        step(5, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("HELI fwd speed {} alt {} pitch {} y {}", v.measuredSpeed, v.altitude, v.tiltPitch, v.getY());
            key(mc.options.keyUp, false);
            key(mc.options.keyLeft, true);
        });
        step(12, mc -> shot(mc, "heli_bank"));
        step(3, mc -> key(mc.options.keyLeft, false));
        step(30, mc -> {
            // hover and look at the targets
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            var t = new net.minecraft.world.phys.Vec3(0.5, -59.0, 75.5);
            var d = t.subtract(mc.player.getEyePosition());
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
            LOG.info("HELI hover at {} alt {} yaw {}", v.position(), v.altitude, v.getYRot());
        });
        step(20, mc -> shot(mc, "heli_aim"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(8, mc -> shot(mc, "heli_gun"));
        step(12, mc -> key(mc.options.keyAttack, false));
        step(5, mc -> shot(mc, "heli_gun_hits"));
        step(2, mc -> KeyMapping.click(InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_V, 0)));
        step(10, mc -> key(mc.options.keyAttack, true));
        step(5, mc -> shot(mc, "heli_rockets"));
        step(10, mc -> key(mc.options.keyAttack, false));
        step(15, mc -> shot(mc, "heli_rocket_hits"));
        step(5, mc -> KeyMapping.click(InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_R, 0)));
        step(6, mc -> shot(mc, "heli_flares"));
        step(5, mc -> {
            mc.player.setXRot(10f);
            key(mc.options.keySprint, true);
        });
        step(40, mc -> shot(mc, "heli_descend"));
        step(40, mc -> {
            var v = (de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle();
            LOG.info("HELI landed {} alt {} health {} husks {}", v.onGround(), v.altitude, v.getHealth(),
                    mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(-20, -64, 60, 20, -40, 90)).size());
            shot(mc, "heli_landed");
            key(mc.options.keySprint, false);
        });
        // the view from the pilot's seat (a second player cannot be had here: vanilla always seats a player in front)
        step(5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setXRot(5f);
        });
        step(15, mc -> shot(mc, "heli_cockpit_pilot"));
        step(2, mc -> mc.player.setXRot(30f));
        step(5, mc -> shot(mc, "heli_cockpit_pilot_down"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void stage2Scenes() {
        // -Ponly=<gun> for a quick look at one gun without the reload frames
        gunScenes("stage2", !ONLY.isEmpty() ? new String[]{ONLY} : new String[]{"mp7", "ak74", "g36", "scar_h", "spas_12", "awm", "rpk"},
                !ONLY.isEmpty() ? new int[]{0} : new int[]{58, 64, 60, 64, 15, 80, 100});
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void gunScenes(String prefix, String[] ids, int[] totals) {
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            sp.setGameMode(GameType.CREATIVE);
            int n = ids.length;
            for (int x = -n - 1; x <= n + 1; x++)
                for (int y = -60; y <= -58; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, -6), Blocks.WHITE_CONCRETE.defaultBlockState());
            for (int i = 0; i < n; i++) {
                var frame = new net.minecraft.world.entity.decoration.ItemFrame(lvl, new BlockPos(-(n - 1) + i * 2, -59, -5), net.minecraft.core.Direction.SOUTH);
                frame.setItem(gun(ids[i]), false);
                lvl.addFreshEntity(frame);
            }
            sp.teleportTo(lvl, 0.5, -60, -2.2 + Math.max(0, n - 3) * 1.6, 180f, 10f);
        }));
        step(25, mc -> shot(mc, prefix + "_frames"));
        step(5, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 0.5, -60, 0.5, 0f, 4f)));
        step(10, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(4f);
        });
        float[] phases = {0.06f, 0.2f, 0.4f, 0.55f, 0.7f, 0.85f};
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            int total = totals[i];
            step(5, mc -> server(mc, sp -> sp.getInventory().setItem(8, gun(id))));
            step(3, mc -> select(mc, 8));
            step(20, mc -> shot(mc, prefix + "_hip_" + id));
            step(2, mc -> key(mc.options.keyUse, true));
            step(25, mc -> shot(mc, prefix + "_ads_" + id));
            step(2, mc -> key(mc.options.keyUse, false));
            step(15, mc -> {});
            if (total <= 0) continue;
            for (float ph : phases) {
                step(1, mc -> reloadAt(total, ph, 3));
                step(3, mc -> shot(mc, prefix + "_reload_" + id + "_" + Math.round(ph * 100)));
            }
            step(1, mc -> reloadAt(total, 0f, 0));
        }
        step(5, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step(20, mc -> shot(mc, prefix + "_third"));
        step(5, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
    }

    // ------------------------------------------------------------------ vehicles
    private static de.modernarms.vehicle.VehicleEntity spawnJeep(ServerLevel lvl, double x, double z, float yaw, de.modernarms.vehicle.VehicleUpgrade... ups) {
        return spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, x, z, yaw, ups);
    }

    private static de.modernarms.vehicle.VehicleEntity spawnVehicle(ServerLevel lvl, de.modernarms.vehicle.VehicleType type, double x, double z, float yaw,
                                                                  de.modernarms.vehicle.VehicleUpgrade... ups) {
        var v = de.modernarms.registry.ModEntities.VEHICLES.get(type).get().create(lvl);
        v.moveTo(x, -60, z, yaw, 0f);
        v.turretYaw = v.prevTurretYaw = yaw;
        int mask = 0;
        for (var u : ups) mask |= u.bit();
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Upgrades", mask);
        tag.putFloat("Fuel", 60f);
        var ammo = new net.minecraft.nbt.CompoundTag();
        for (var w : de.modernarms.vehicle.VehicleWeapon.values()) ammo.putInt(w.ammoItem, w.capacity);
        tag.put("Ammo", ammo);
        tag.putInt("Smoke", 3);
        tag.putFloat("Fuel", type.fuelCapacity);
        v.loadState(tag);
        v.setHealth(v.maxHealth());
        lvl.addFreshEntity(v);
        return v;
    }

    private static void vehicleScenes() {
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnJeep(lvl, 0.5, 8.5, 210f);
                spawnJeep(lvl, 8.5, 8.5, 150f, de.modernarms.vehicle.VehicleUpgrade.JEEP_ARMOR, de.modernarms.vehicle.VehicleUpgrade.JEEP_SEARCHLIGHT,
                        de.modernarms.vehicle.VehicleUpgrade.JEEP_FUEL_RACK, de.modernarms.vehicle.VehicleUpgrade.JEEP_BULLBAR);
                spawnJeep(lvl, -8.5, 8.5, 250f, de.modernarms.vehicle.VehicleUpgrade.JEEP_GRENADE_LAUNCHER);
                // the still on a campfire, already producing
                lvl.setBlockAndUpdate(new BlockPos(4, -60, 1), Blocks.CAMPFIRE.defaultBlockState());
                lvl.setBlockAndUpdate(new BlockPos(4, -59, 1), de.modernarms.registry.ModBlocks.REFINERY.get().defaultBlockState()
                        .setValue(de.modernarms.vehicle.RefineryBlock.FACING, net.minecraft.core.Direction.SOUTH));
                if (lvl.getBlockEntity(new BlockPos(4, -59, 1)) instanceof de.modernarms.vehicle.RefineryBlockEntity be)
                    be.feed(sp, new ItemStack(net.minecraft.world.item.Items.HAY_BLOCK, 10));
                look(sp, 0.5, -60, -1.5, 0.5, -59.5, 8.5);
            });
        });
        step(40, mc -> shot(mc, "veh_plain"));
        step(5, mc -> server(mc, sp -> look(sp, 12.0, -58.8, 4.0, 8.5, -59.4, 8.5)));
        step(25, mc -> shot(mc, "veh_upgraded"));
        step(5, mc -> server(mc, sp -> look(sp, 5.5, -58.6, 12.5, 8.5, -59.4, 8.5)));
        step(25, mc -> shot(mc, "veh_upgraded_rear"));
        step(5, mc -> server(mc, sp -> look(sp, -5.0, -58.8, 6.5, -8.5, -59.2, 8.5)));
        step(25, mc -> shot(mc, "veh_gl"));
        step(5, mc -> server(mc, sp -> look(sp, 4.5, -58.6, 4.2, 4.5, -59.2, 1.5)));
        step(25, mc -> shot(mc, "veh_refinery"));
        // a course: a step, a slope and a target wall
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int x = -3; x <= 3; x++) {
                for (int z = 22; z <= 30; z++) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.STONE.defaultBlockState());
                for (int z = 31; z <= 34; z++) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.STONE_SLAB.defaultBlockState());
                for (int y = -60; y <= -55; y++) lvl.setBlockAndUpdate(new BlockPos(x + 10, y, 60), Blocks.TARGET.defaultBlockState());
            }
        }));
        step(5, mc -> server(mc, sp -> {
            var v = sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(30),
                    e -> e.upgrades() == 0).getFirst();
            v.moveTo(0.5, -60, 14.5, 0f, 0f);
            sp.teleportTo(sp.serverLevel(), 0.5, -60, 12.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> sp.startRiding(sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class,
                sp.getBoundingBox().inflate(30), e -> e.upgrades() == 0).getFirst(), true)));
        step(10, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(12f);
            server(mc, sp -> sp.setGameMode(GameType.SURVIVAL));
        });
        step(30, mc -> shot(mc, "veh_driver_idle"));
        step(2, mc -> key(mc.options.keyUp, true));
        step(22, mc -> shot(mc, "veh_drive_step"));
        step(8, mc -> shot(mc, "veh_drive_step2"));
        step(10, mc -> shot(mc, "veh_drive_slab"));
        step(25, mc -> shot(mc, "veh_drive_far"));
        step(2, mc -> key(mc.options.keyUp, false));
        step(2, mc -> key(mc.options.keyJump, true));
        step(30, mc -> key(mc.options.keyJump, false));
        step(5, mc -> {
            LOG.info("jeep at {} health {} fuel {}", mc.player.getVehicle().position(),
                    ((de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle()).getHealth(),
                    ((de.modernarms.vehicle.VehicleEntity) mc.player.getVehicle()).getFuel());
            mc.player.setYRot(mc.player.getVehicle().getYRot() + 60f);
            mc.player.setXRot(5f);
        });
        step(3, mc -> shot(mc, "veh_turret_lag"));
        step(25, mc -> shot(mc, "veh_turret_on"));
        step(2, mc -> {
            var v = mc.player.getVehicle();
            var t = new net.minecraft.world.phys.Vec3(10.5, -57.5, 60);
            var d = t.subtract(v.position().add(0, 2.2, 0));
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        });
        step(30, mc -> key(mc.options.keyAttack, true));
        step(12, mc -> shot(mc, "veh_firing"));
        step(1, mc -> server(mc, sp -> LOG.info("bullets in flight/landed: {}", sp.serverLevel().getEntitiesOfClass(
                de.modernarms.entity.BulletEntity.class, sp.getBoundingBox().inflate(200)).size())));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(2, mc -> key(mc.options.keyLeft, true));
        step(2, mc -> key(mc.options.keyUp, true));
        step(20, mc -> shot(mc, "veh_turning"));
        step(2, mc -> {
            key(mc.options.keyLeft, false);
            key(mc.options.keyUp, false);
        });
        // night drive with the searchlight
        step(20, mc -> server(mc, sp -> {
            sp.stopRiding();
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(18000);
            var v = lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80),
                    e -> e.has(de.modernarms.vehicle.VehicleUpgrade.JEEP_SEARCHLIGHT)).getFirst();
            v.moveTo(0.5, -60, 40.5, 0f, 0f);
            sp.teleportTo(lvl, 0.5, -60, 38.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> sp.startRiding(sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class,
                sp.getBoundingBox().inflate(30), e -> e.has(de.modernarms.vehicle.VehicleUpgrade.JEEP_SEARCHLIGHT)).getFirst(), true)));
        step(10, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(15f);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new de.modernarms.network.VehicleActionPayload(
                    de.modernarms.network.VehicleActionPayload.Action.LIGHT, true));
        });
        step(30, mc -> shot(mc, "veh_night_light"));
        step(5, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }


    private static de.modernarms.vehicle.VehicleEntity find(ServerPlayer sp, java.util.function.Predicate<de.modernarms.vehicle.VehicleEntity> f) {
        return sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(120), f::test).getFirst();
    }

    private static void armorScenes() {
        var T = de.modernarms.vehicle.VehicleType.TANK;
        var IFV = de.modernarms.vehicle.VehicleType.IFV;
        var U = new Object() {
            final de.modernarms.vehicle.VehicleUpgrade[] tank = {de.modernarms.vehicle.VehicleUpgrade.TANK_ERA, de.modernarms.vehicle.VehicleUpgrade.TANK_RWS,
                    de.modernarms.vehicle.VehicleUpgrade.TANK_SMOKE, de.modernarms.vehicle.VehicleUpgrade.TANK_CAMO, de.modernarms.vehicle.VehicleUpgrade.TANK_ENGINE};
            final de.modernarms.vehicle.VehicleUpgrade[] ifv = {de.modernarms.vehicle.VehicleUpgrade.IFV_SLAT, de.modernarms.vehicle.VehicleUpgrade.IFV_ATGM,
                    de.modernarms.vehicle.VehicleUpgrade.IFV_SMOKE, de.modernarms.vehicle.VehicleUpgrade.IFV_SEARCHLIGHT, de.modernarms.vehicle.VehicleUpgrade.IFV_CAMO};
        };
        step(20, mc -> {
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                spawnVehicle(lvl, T, 0.5, 10.5, 210f);
                spawnVehicle(lvl, T, 14.5, 10.5, 150f, U.tank);
                spawnVehicle(lvl, IFV, -13.5, 10.5, 230f);
                spawnVehicle(lvl, IFV, 0.5, 26.5, 200f, U.ifv);
                look(sp, 0.5, -58.8, 3.9, 0.5, -59.5, 10.5);
            });
        });
        step(40, mc -> shot(mc, "arm_tank"));
        step(5, mc -> server(mc, sp -> look(sp, 5.0, -58.3, 6.0, 0.5, -59.3, 10.5)));
        step(25, mc -> shot(mc, "arm_tank_side"));
        step(5, mc -> server(mc, sp -> look(sp, 19.8, -57.9, 6.0, 14.5, -59.3, 10.5)));
        step(25, mc -> shot(mc, "arm_tank_upg"));
        step(5, mc -> server(mc, sp -> look(sp, 10.3, -57.5, 16.1, 14.5, -59.3, 10.5)));
        step(25, mc -> shot(mc, "arm_tank_upg_rear"));
        step(5, mc -> server(mc, sp -> look(sp, -9.3, -58.3, 6.3, -13.5, -59.3, 10.5)));
        step(25, mc -> shot(mc, "arm_ifv"));
        step(5, mc -> server(mc, sp -> look(sp, -17.4, -58.1, 15.1, -13.5, -59.3, 10.5)));
        step(25, mc -> shot(mc, "arm_ifv_rear"));
        step(5, mc -> server(mc, sp -> look(sp, 5.8, -58.1, 21.9, 0.5, -59.3, 26.5)));
        step(25, mc -> shot(mc, "arm_ifv_upg"));
        step(5, mc -> server(mc, sp -> look(sp, -4.4, -57.9, 31.1, 0.5, -59.3, 26.5)));
        step(25, mc -> shot(mc, "arm_ifv_upg_rear"));
        // course: a step and a target wall, drive the upgraded tank
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int x = 30; x <= 38; x++) {
                for (int z = 14; z <= 22; z++) lvl.setBlockAndUpdate(new BlockPos(x, -60, z), Blocks.STONE.defaultBlockState());
                for (int y = -60; y <= -54; y++) lvl.setBlockAndUpdate(new BlockPos(x, y, 70), Blocks.STONE_BRICKS.defaultBlockState());
            }
            var v = find(sp, e -> e.type == T && e.upgrades() != 0);
            v.moveTo(34.5, -60, 4.5, 0f, 0f);
            v.turretYaw = v.prevTurretYaw = 0f;
            sp.teleportTo(lvl, 34.5, -60, 1.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> sp.startRiding(find(sp, e -> e.type == T && e.upgrades() != 0), true)));
        step(10, mc -> {
            mc.options.hideGui = false;
            mc.player.setYRot(0f);
            mc.player.setXRot(8f);
            server(mc, sp -> sp.setGameMode(GameType.SURVIVAL));
        });
        step(30, mc -> shot(mc, "arm_tank_driver"));
        step(2, mc -> key(mc.options.keyUp, true));
        step(30, mc -> shot(mc, "arm_tank_drive_step"));
        step(30, mc -> shot(mc, "arm_tank_drive_over"));
        step(2, mc -> key(mc.options.keyUp, false));
        step(2, mc -> key(mc.options.keyJump, true));
        step(30, mc -> key(mc.options.keyJump, false));
        // pivot turn on the spot, then aim at the wall
        step(2, mc -> key(mc.options.keyLeft, true));
        step(15, mc -> shot(mc, "arm_tank_pivot"));
        step(2, mc -> key(mc.options.keyLeft, false));
        step(2, mc -> {
            var v = mc.player.getVehicle();
            LOG.info("tank at {} yaw {} health {}", v.position(), v.getYRot(), ((de.modernarms.vehicle.VehicleEntity) v).getHealth());
            var t = new net.minecraft.world.phys.Vec3(34.5, -57.5, 70);
            var d = t.subtract(v.position().add(0, 1.7, 0));
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        });
        step(3, mc -> shot(mc, "arm_turret_lag"));
        step(60, mc -> shot(mc, "arm_turret_on"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(2, mc -> shot(mc, "arm_cannon_fire"));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(3, mc -> shot(mc, "arm_cannon_recoil"));
        step(12, mc -> shot(mc, "arm_cannon_impact"));
        step(10, mc -> shot(mc, "arm_cannon_loading"));
        step(2, mc -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_R, 0)));
        step(30, mc -> shot(mc, "arm_smoke_launch"));
        step(50, mc -> shot(mc, "arm_smoke_screen"));
        step(2, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        step(10, mc -> shot(mc, "arm_smoke_front"));
        step(2, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        // IFV: autocannon burst
        step(5, mc -> server(mc, sp -> {
            sp.stopRiding();
            var v = find(sp, e -> e.type == IFV && e.upgrades() != 0);
            v.moveTo(20.5, -60, 30.5, 0f, 0f);
            v.turretYaw = v.prevTurretYaw = 0f;
            sp.teleportTo(sp.serverLevel(), 20.5, -60, 27.0, 0f, 0f);
        }));
        step(10, mc -> server(mc, sp -> sp.startRiding(find(sp, e -> e.type == IFV && e.upgrades() != 0), true)));
        step(10, mc -> {
            var v = mc.player.getVehicle();
            var t = new net.minecraft.world.phys.Vec3(30.5, -57.5, 70);
            var d = t.subtract(v.position().add(0, 1.9, 0));
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        });
        step(40, mc -> shot(mc, "arm_ifv_driver"));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(14, mc -> shot(mc, "arm_ifv_autocannon"));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(20, mc -> {});
        // ATGM: switch twice (autocannon -> coax -> missile) and fire
        step(2, mc -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_V, 0)));
        step(5, mc -> KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_V, 0)));
        step(10, mc -> key(mc.options.keyAttack, true));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(8, mc -> shot(mc, "arm_atgm_flight"));
        step(20, mc -> shot(mc, "arm_atgm_hit"));
        step(5, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    // ------------------------------------------------------------------ military structures in a generated world
    private static final net.minecraft.world.level.levelgen.structure.BoundingBox[] found = new net.minecraft.world.level.levelgen.structure.BoundingBox[1];

    private static void look(ServerPlayer sp, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        sp.teleportTo(sp.serverLevel(), x, y, z, yaw, pitch);
    }

    /**
     * The forward operating base: founded where the player stands (a spot with some relief nearby), the levelling and
     * building run to the end, then photos from the air, the gate, a tower, the command post (outside and in) and the
     * edge where the site runs out into the terrain. Scene "fob-<x>,<z>" founds at another spot.
     */
    /** Plan view helper for the gate scenes: camera at plan point c, looking at plan point t. */
    private static void planView(String name, int[] c, int[] t, int wait) {
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos a = de.modernarms.fob.FobManager.world(lvl, c[0], c[1], c[2]);
            BlockPos b = de.modernarms.fob.FobManager.world(lvl, t[0], t[1], t[2]);
            look(sp, a.getX() + 0.5, a.getY() + 0.6, a.getZ() + 0.5, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5);
        }));
        step(wait, mc -> shot(mc, name));
    }

    /** The sliding gates, the swinging drop arm, the ammunition store, the table's new buttons, no monsters inside. */
    private static void gateScenes() {
        step(20, mc -> {
            mc.options.renderDistance().set(10);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        for (int k = 0; k < 60; k++)
            step(20, mc -> server(mc, sp -> {
                if (!de.modernarms.fob.FobManager.busy(sp.serverLevel()) && !sp.isSpectator()) {
                    LOG.info("fob done at tick {}", sp.serverLevel().getGameTime());
                    sp.setGameMode(GameType.SPECTATOR);
                }
            }));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SPECTATOR);
            de.modernarms.fob.FobManager.buildNow(lvl, "motor_pool_1");
            de.modernarms.fob.FobManager.buildNow(lvl, "ammo_1");
            LOG.info("gates: stages {}", de.modernarms.fob.FobManager.stages(lvl));
        }));
        // the main gate from outside: open, closing, shut
        planView("gate_1open", new int[]{95, 4, -12}, new int[]{97, 1, 6}, 60);
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos drive = de.modernarms.fob.FobManager.world(lvl, 101, 0, 4);
            LOG.info("gates: drive {} open={}", lvl.getBlockState(drive), de.modernarms.fob.SlidingGateBlock.isOpen(lvl, drive));
            de.modernarms.fob.SlidingGateBlock.setOpen(lvl, drive, false);
        }));
        step(40, mc -> shot(mc, "gate_2closing"));
        step(70, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos drive = de.modernarms.fob.FobManager.world(lvl, 101, 0, 4);
            int leaves = 0;
            for (int x = 90; x <= 100; x++) for (int y = 0; y <= 1; y++)
                if (lvl.getBlockState(de.modernarms.fob.FobManager.world(lvl, x, y, 4)).getBlock() instanceof de.modernarms.fob.GateLeafBlock) leaves++;
            LOG.info("gates: main gate shut={} leaves={}", de.modernarms.fob.SlidingGateBlock.isShut(lvl, drive), leaves);
        }));
        step(10, mc -> shot(mc, "gate_3shut"));
        planView("gate_4shut_inside", new int[]{92, 3, 14}, new int[]{97, 1, 4}, 40);
        // the drop arm: up, swinging down, down
        planView("arm_1up", new int[]{93, 2, 19}, new int[]{96, 2, 11}, 40);
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos post = de.modernarms.fob.FobManager.world(lvl, 99, 1, 11);
            de.modernarms.fob.BoomBarrierBlock.toggle(lvl, post, lvl.getBlockState(post));
        }));
        step(15, mc -> shot(mc, "arm_2swinging"));
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos post = de.modernarms.fob.FobManager.world(lvl, 99, 1, 11);
            LOG.info("gates: arm down={} length={}", de.modernarms.fob.BoomBarrierBlock.down(lvl, post),
                    lvl.getBlockEntity(post) instanceof de.modernarms.fob.BoomBarrierBlockEntity be ? be.armLength() : -1);
        }));
        step(5, mc -> shot(mc, "arm_3down"));
        planView("arm_4down_side", new int[]{95, 2, 16}, new int[]{95, 2, 11}, 30);
        // the gate opening again, half way
        step(5, mc -> server(mc, sp -> de.modernarms.fob.SlidingGateBlock.setOpen(sp.serverLevel(),
                de.modernarms.fob.FobManager.world(sp.serverLevel(), 101, 0, 4), true)));
        planView("gate_5opening", new int[]{95, 4, -12}, new int[]{97, 1, 6}, 30);
        // the back gate (shut from the start)
        planView("gate_6back", new int[]{95, 4, 90}, new int[]{97, 1, 79}, 40);
        // the ammunition store
        planView("ammo_1air", new int[]{48, 24, 30}, new int[]{48, 0, 58}, 60);
        planView("ammo_2front", new int[]{56, 4, 40}, new int[]{48, 1, 58}, 40);
        // the table with the renew and attack buttons
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 110, 0, 49);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, table.getX() + 0.5, table.getY() + 0.5, table.getZ() + 0.5);
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64 * 4));
            de.modernarms.fob.FobManager.openMenu(sp, table);
        }));
        step(5, mc -> mc.options.hideGui = false);
        step(40, mc -> shot(mc, "table_1"));
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                sp.setGameMode(GameType.SPECTATOR);
                // night: monsters spawn round about, not inside
                lvl.setDayTime(18000);
                BlockPos mid = de.modernarms.fob.FobManager.world(lvl, 95, 30, 42);
                sp.teleportTo(lvl, mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5, 0f, 90f);
            });
        });
        for (int k = 0; k < 30; k++) step(20, mc -> {});
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int in = 0, out = 0;
            for (var e : lvl.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, sp.getBoundingBox().inflate(128, 64, 128),
                    m -> m instanceof net.minecraft.world.entity.monster.Enemy)) {
                if (de.modernarms.fob.FobPeace.inBase(lvl, e.blockPosition())) in++;
                else out++;
            }
            LOG.info("gates: monsters at night in the base {} outside {}", in, out);
        }));
    }


    /** Waits (up to n seconds) until the base has finished levelling and building. */
    private static void waitFob(String what, int n) {
        for (int k = 0; k < n; k++)
            step(20, mc -> server(mc, sp -> {
                if (!de.modernarms.fob.FobManager.busy(sp.serverLevel()) && !sp.getTags().contains("idle")) {
                    LOG.info("east: {} done at tick {}", what, sp.serverLevel().getGameTime());
                    sp.addTag("idle");
                }
            }));
        step(2, mc -> server(mc, sp -> sp.removeTag("idle")));
    }

    /** The east annex: the shooting range, the refinery with its tank farm, the alarm with siren and lights. */
    /** The range and the refinery with their views (left out of the quicker repair scene). */
    private static void eastBuildings() {
        step(5, mc -> server(mc, sp -> {
            de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "range_1");
        }));
        waitFob("range", 90);
        step(5, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "refinery_1")));
        waitFob("refinery", 150);
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            LOG.info("east: stages {}", de.modernarms.fob.FobManager.stages(lvl));
            de.modernarms.fob.FobFuel.set(lvl, 200);
            double made = de.modernarms.fob.FobFuel.refine(lvl);
            LOG.info("east: refinery {} made {} stock {} cap {}", de.modernarms.fob.FobFuel.refinery(lvl), made,
                    de.modernarms.fob.FobFuel.stock(lvl), de.modernarms.fob.FobFuel.capacity(lvl));
        }));
        planView("east_1air", new int[]{190, 45, -20}, new int[]{225, 0, 45}, 80);
        planView("east_2refinery", new int[]{185, 6, 30}, new int[]{205, 8, 60}, 50);
        planView("east_3tanks", new int[]{235, 12, 40}, new int[]{235, 3, 63}, 40);
        planView("east_4wells", new int[]{245, 6, 48}, new int[]{256, 3, 59}, 40);
        planView("east_5flare", new int[]{255, 8, 60}, new int[]{268, 20, 74}, 40);
        planView("east_6loading", new int[]{170, 4, 32}, new int[]{181, 1, 43}, 40);
        planView("range_1line", new int[]{165, 3, 18}, new int[]{230, 1, 18}, 50);
        planView("range_2targets", new int[]{200, 3, 18}, new int[]{215, 1, 14}, 40);
        planView("range_3air", new int[]{150, 40, 18}, new int[]{215, 0, 18}, 40);
    }


    /**
     * The missile silo: built in the east annex, a missile loaded; the apron with the door shut, the entry hut, the
     * control room and the missile through the blast window, the fire control on the console, then a launch - the
     * door, ignition, lift-off, the climb, the cruise with the wings out - and the strike 450 blocks away from close by.
     */
    /**
     * The menus with 3D views: the vehicle terminal (a vehicle turning beside the build list, the configurator flying
     * out to a tank on its bay with a kit tried on), the build preview (a building as a hologram, seen from the air),
     * the gunsmith (the gun large, an attachment tried on) and the quick attachment menu with the hands fitting one.
     */
    /**
     * Outposts: two built away from the base (north and east), seen from the air, a tank in a hall, a helicopter on
     * the pad, the radio in the barracks with its report, a supply run arriving; a mercenary camp found on the way;
     * the military map with the base, the outposts, the camp and the list of own posts; the way to an outpost on the HUD.
     */
    private static void outpostScenes() {
        BlockPos[] at = new BlockPos[3];
        step(20, mc -> {
            mc.options.renderDistance().set(12);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos hq = de.modernarms.fob.Outposts.baseCentre(lvl);
            LOG.info("outposts: base at {}", hq);
            // north and east of the base, on the flat land
            BlockPos n = new BlockPos(hq.getX(), -60, hq.getZ() - 400), e = new BlockPos(hq.getX() + 380, -60, hq.getZ() - 40);
            var o1 = de.modernarms.fob.Outposts.buildNow(lvl, n, net.minecraft.world.level.block.Rotation.NONE);
            var o2 = de.modernarms.fob.Outposts.buildNow(lvl, e, net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90);
            at[0] = o1.centre();
            at[1] = o2.centre();
            LOG.info("outposts: {} at {} ({}), {} at {} ({})", o1.name().getString(), o1.centre(), o1.state, o2.name().getString(), o2.centre(), o2.state);
            o1.owner = sp.getUUID();
            o2.owner = sp.getUUID();
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            at[2] = new BlockPos(hq.getX() + 260, -60, hq.getZ() - 330);
            sp.getInventory().setItem(8, new ItemStack(de.modernarms.registry.ModItems.MILITARY_MAP.get()));
        }));
        // the north outpost from the air; its garrison comes once it is loaded
        step(20, mc -> server(mc, sp -> look(sp, at[0].getX() - 30.5, at[0].getY() + 26, at[0].getZ() + 44.5, at[0].getX() + 2.5, at[0].getY() + 6, at[0].getZ() - 2.5)));
        step(300, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var o = de.modernarms.fob.Outposts.all(lvl).getFirst();
            LOG.info("outposts: loaded {}, garrison put up {}", de.modernarms.fob.OutpostGarrison.loaded(lvl, o),
                    de.modernarms.fob.OutpostGarrison.tick(lvl, de.modernarms.fob.Outposts.data(lvl), lvl.getGameTime()));
            LOG.info("outposts: posts {}, guards {}", de.modernarms.fob.OutpostGarrison.postsUp(lvl, o), de.modernarms.fob.OutpostGarrison.garrison(lvl, o).size());
        }));
        clean(40, "outpost_1air");
        // the gate: the MG post beside it, a guard by the hut
        step(5, mc -> server(mc, sp -> {
            var o = de.modernarms.fob.Outposts.all(sp.serverLevel()).getFirst();
            net.minecraft.world.phys.Vec3 from = o.worldVec(30.5, 3.2, -12), to = o.worldVec(36, 2.5, 5);
            look(sp, from.x, from.y, from.z, to.x, to.y, to.z);
        }));
        clean(40, "outpost_2gate");
        // the watchtower with its MG
        step(5, mc -> server(mc, sp -> {
            var o = de.modernarms.fob.Outposts.all(sp.serverLevel()).getFirst();
            net.minecraft.world.phys.Vec3 from = o.worldVec(51, 6.6, 51.5), to = o.worldVec(57.9, 8.1, 50.2);
            sp.getAbilities().mayfly = true;
            sp.getAbilities().flying = true;
            sp.onUpdateAbilities();
            look(sp, from.x, from.y, from.z, to.x, to.y, to.z);
        }));
        clean(40, "outpost_6tower");
        // a tank in the first hall, a helicopter on the pad
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var o = de.modernarms.fob.Outposts.all(lvl).getFirst();
            var hall = de.modernarms.fob.Outposts.halls(o).getFirst();
            spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.TANK, hall.getCenter().x, hall.getCenter().z, 90f);
            BlockPos pad = o.world(49, 0, 15);
            spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.LITTLE_BIRD, pad.getX() + 0.5, pad.getZ() + 0.5, 180f);
            BlockPos door = o.world(26, 0, 17), in = o.world(10, 0, 17);
            look(sp, door.getX() + 0.5, door.getY() + 2.5, door.getZ() + 0.5, in.getX() + 0.5, in.getY() + 1, in.getZ() + 0.5);
        }));
        clean(50, "outpost_3hall");
        step(5, mc -> server(mc, sp -> {
            var o = de.modernarms.fob.Outposts.all(sp.serverLevel()).getFirst();
            BlockPos c = o.world(36, 0, 30), pad = o.world(49, 0, 15);
            look(sp, c.getX() + 0.5, c.getY() + 5, c.getZ() + 0.5, pad.getX() + 0.5, pad.getY() + 1, pad.getZ() + 0.5);
        }));
        clean(40, "outpost_4pad");
        // the aid corner in the barracks
        step(5, mc -> server(mc, sp -> {
            var o = de.modernarms.fob.Outposts.all(sp.serverLevel()).getFirst();
            net.minecraft.world.phys.Vec3 from = o.worldVec(49.5, 0.2, 38.5), to = o.worldVec(54.5, 1, 32.5);
            look(sp, from.x, from.y, from.z, to.x, to.y, to.z);
        }));
        clean(40, "outpost_medic");
        // the radio in the barracks: its menu, set to send fuel
        step(5, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                var o = de.modernarms.fob.Outposts.all(sp.serverLevel()).getFirst();
                BlockPos r = o.radio(), from = o.world(54, 0, 41);
                look(sp, from.getX() + 0.5, from.getY(), from.getZ() + 0.5, r.getX() + 0.5, r.getY() + 0.5, r.getZ() + 0.5);
                sp.setGameMode(GameType.SURVIVAL);
                de.modernarms.fob.OutpostPayloads.handle(sp, new de.modernarms.fob.OutpostPayloads.Action(r, "focus:FUEL"));
            });
        });
        clean(40, "outpost_5radio");
        step(5, mc -> mc.setScreen(null));
        // a camp and a checkpoint found earlier (the gametests show the finding itself), then home, where a supply run comes in
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.CREATIVE);
            de.modernarms.map.MapIntel.note(sp.serverLevel(), at[2], de.modernarms.map.MapMarker.Kind.CAMP);
            de.modernarms.map.MapIntel.note(sp.serverLevel(), at[2].offset(-420, 0, 160), de.modernarms.map.MapMarker.Kind.CHECKPOINT_CLEARED);
        }));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos hq = de.modernarms.fob.Outposts.baseCentre(lvl);
            BlockPos gate = de.modernarms.fob.FobManager.world(lvl, 95, 0, 30);
            sp.teleportTo(lvl, gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5, 180f, 5f);
            de.modernarms.fob.FobFuel.set(lvl, 300);
            de.modernarms.fob.FobAmmo.set(lvl, 100);
            de.modernarms.fob.Outposts.supplyRun(lvl, de.modernarms.fob.Outposts.data(lvl));
        }));
        clean(40, "outpost_7supply");
        // the map: zoomed out over the base, the outposts and the camp; the list of own posts in the corner
        step(5, mc -> de.modernarms.client.map.MapClient.open());
        step(20, mc -> {
            if (mc.screen != null) for (int i = 0; i < 2; i++)
                mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -1);
        });
        step(5, mc -> {
            if (mc.screen instanceof de.modernarms.client.map.MilitaryMapScreen) {
                // aim the way at the north outpost, as a right-click on its marker does
                de.modernarms.client.map.MapClient.request(3, at[0].getX(), at[0].getZ());
            }
        });
        clean(40, "outpost_8map");
        step(5, mc -> mc.setScreen(null));
        step(5, mc -> server(mc, sp -> sp.setYRot(170f)));
        clean(40, "outpost_9way");
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** A screenshot without the toasts (recipes, advancements) that the items given in the scene bring up. */
    private static void clean(int wait, String name) {
        step(Math.max(1, wait - 3), mc -> mc.getToasts().clear());
        step(3, mc -> {
            mc.getToasts().clear();
            shot(mc, name);
        });
    }

    private static void showroomScenes() {
        step(20, mc -> {
            mc.options.renderDistance().set(10);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        for (String b : new String[]{"motor_pool_1", "motor_pool_2"}) {
            step(5, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), b)));
            waitFob(b, 20);
        }
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var t : new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.TANK,
                    de.modernarms.vehicle.VehicleType.JEEP, de.modernarms.vehicle.VehicleType.MRAP})
                LOG.info("showroom: rolled out {}: {}", t, de.modernarms.fob.VehicleWorkshop.rollOut(lvl, t) != null);
        }));
        // the vehicle terminal
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos term = de.modernarms.fob.FobManager.world(lvl, 40, 0, 16);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 40, 0, 19);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, term.getX() + 0.5, term.getY() + 0.5, term.getZ() + 0.5);
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 64));
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.REDSTONE, 16));
            de.modernarms.fob.VehicleWorkshop.open(sp, term);
        }));
        step(5, mc -> mc.options.hideGui = false);
        clean(30, "showroom_1build");
        step(2, mc -> de.modernarms.client.WorkshopScreen.point(3));
        clean(25, "showroom_2build");
        step(2, mc -> de.modernarms.client.WorkshopScreen.showTab(1));
        clean(40, "showroom_3config");
        step(2, mc -> de.modernarms.client.WorkshopScreen.point(0));
        clean(20, "showroom_4try");
        step(2, mc -> de.modernarms.client.WorkshopScreen.point(1));
        clean(20, "showroom_4try2");
        step(2, mc -> de.modernarms.client.ui.ShowroomCamera.drag(-160, 10));
        clean(20, "showroom_4try3");
        step(5, mc -> mc.setScreen(null));
        clean(25, "showroom_4back");
        // the build preview: the barracks as a hologram where they will stand
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var pv = de.modernarms.fob.FobManager.preview(lvl, sp.blockPosition(), "barracks_1");
            LOG.info("showroom: preview of the barracks: {} blocks", pv == null ? -1 : pv.blocks().length / 2);
            if (pv == null) return;
            net.minecraft.nbt.CompoundTag row = new net.minecraft.nbt.CompoundTag();
            row.putString("id", "barracks_1");
            row.putString("name", "barracks");
            row.putInt("state", 1);
            net.minecraft.nbt.ListTag cost = new net.minecraft.nbt.ListTag();
            for (String[] c : new String[][]{{"minecraft:cobblestone", "192"}, {"minecraft:oak_planks", "96"}, {"minecraft:iron_ingot", "16"}}) {
                net.minecraft.nbt.CompoundTag ct = new net.minecraft.nbt.CompoundTag();
                ct.putString("item", c[0]);
                ct.putInt("n", Integer.parseInt(c[1]));
                cost.add(ct);
            }
            row.put("cost", cost);
            mc.execute(() -> de.modernarms.client.ui.BuildPreviewScreen.show(pv, row, null));
        }));
        clean(50, "showroom_5preview");
        step(2, mc -> de.modernarms.client.ui.ShowroomCamera.drag(150, 15));
        clean(30, "showroom_6preview");
        step(5, mc -> mc.setScreen(null));
        step(25, mc -> {});
        // the gunsmith
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.CREATIVE);
            BlockPos at = sp.blockPosition().north(2);
            lvl.setBlock(at, de.modernarms.registry.ModBlocks.GUNSMITH_TABLE.get().defaultBlockState(), 3);
            sp.openMenu(lvl.getBlockState(at).getMenuProvider(lvl, at));
            ItemStack gun = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(de.modernarms.ModernArms.id("m4a1")));
            GunHelper.setData(gun, GunHelper.data(gun).withoutAttachments()
                    .withAttachment(de.modernarms.attachment.AttachmentType.ACOG)
                    .withAttachment(de.modernarms.attachment.AttachmentType.SUPPRESSOR));
            sp.containerMenu.getSlot(0).set(gun);
            for (var t : new de.modernarms.attachment.AttachmentType[]{de.modernarms.attachment.AttachmentType.LASER,
                    de.modernarms.attachment.AttachmentType.GRIP, de.modernarms.attachment.AttachmentType.EXTENDED_MAG,
                    de.modernarms.attachment.AttachmentType.RED_DOT})
                sp.getInventory().add(new ItemStack(de.modernarms.registry.ModItems.ATTACHMENTS.get(t).get()));
            sp.containerMenu.broadcastChanges();
        }));
        clean(30, "showroom_7gunsmith");
        step(2, mc -> de.modernarms.client.GunsmithScreen.showcase = de.modernarms.attachment.AttachmentType.GRIP);
        clean(20, "showroom_8try");
        step(2, mc -> de.modernarms.client.GunsmithScreen.showcase = de.modernarms.attachment.AttachmentType.LASER);
        clean(20, "showroom_8try2");
        step(2, mc -> {
            de.modernarms.client.GunsmithScreen.showcase = null;
            server(mc, sp -> {
                ItemStack gun = sp.containerMenu.getSlot(0).getItem().copy();
                sp.containerMenu.getSlot(0).set(ItemStack.EMPTY);
                sp.closeContainer();
                sp.getInventory().setItem(0, gun);
                sp.getInventory().selected = 0;
                sp.setGameMode(GameType.SURVIVAL);
            });
        });
        // the quick attachment menu, then the hands fitting the laser
        step(20, mc -> {
            select(mc, 0);
            mc.player.setXRot(10f);
        });
        step(5, mc -> {
            de.modernarms.client.AttachmentWheelScreen.forced = 0;
            de.modernarms.client.AttachmentWheelScreen.open();
        });
        clean(10, "showroom_9wheel");
        step(2, mc -> {
            de.modernarms.client.AttachmentWheelScreen.forced = -1;
            mc.setScreen(null);
            server(mc, sp -> de.modernarms.gun.GunServerHandler.attachOrder(sp, "laser", true));
        });
        for (int t : new int[]{5, 9, 13, 18, 30}) step(t == 5 ? 5 : t == 30 ? 12 : 4, mc -> {
            mc.getToasts().clear();
            shot(mc, "showroom_10attach" + t);
        });
        step(5, mc -> server(mc, sp -> LOG.info("showroom: laser fitted: {}",
                GunHelper.data(sp.getMainHandItem()).has(de.modernarms.attachment.AttachmentType.LASER))));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void siloScenes() {
        int[] tgt = new int[2];
        step(20, mc -> {
            mc.options.renderDistance().set(12);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        for (String b : new String[]{"power_1", "ammo_1", "refinery_1", "silo_1"}) {
            step(5, mc -> server(mc, sp -> {
                sp.setGameMode(GameType.SPECTATOR);
                de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), b);
            }));
            waitFob(b, b.equals("refinery_1") ? 150 : 60);
        }
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            de.modernarms.fob.FobDefense.place(lvl, true);
            de.modernarms.fob.FobFuel.set(lvl, 300);
            BlockPos pad = de.modernarms.fob.FobManager.world(lvl, 274, -15, 47);
            var silo = lvl.getBlockEntity(pad) instanceof de.modernarms.silo.SiloBlockEntity s ? s : null;
            LOG.info("silo: stages {} stand {} found {} door {}", de.modernarms.fob.FobManager.stages(lvl), pad, silo != null,
                    silo == null ? null : silo.door());
            if (silo != null) silo.load();
            // a target 450 blocks out over the plain: a row of enemy vehicles
            BlockPos at = de.modernarms.fob.FobManager.world(lvl, 274, 0, 47 - 450);
            tgt[0] = at.getX();
            tgt[1] = at.getZ();
            var types = new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.TANK, de.modernarms.vehicle.VehicleType.JEEP,
                    de.modernarms.vehicle.VehicleType.MRAP};
            for (int i = 0; i < 3; i++) {
                var v = de.modernarms.registry.ModEntities.VEHICLES.get(types[i]).get().create(lvl);
                int vx = at.getX() + (i - 1) * 7;
                int y = lvl.getChunk(vx >> 4, at.getZ() >> 4).getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        vx & 15, at.getZ() & 15) + 1;
                v.moveTo(at.getX() + (i - 1) * 7 + 0.5, y, at.getZ() + 0.5, 30f * i, 0f);
                v.initNew();
                v.setFaction(de.modernarms.vehicle.VehicleEntity.MERCENARY);
                lvl.addFreshEntity(v);
            }
        }));
        planView("silo_1apron", new int[]{258, 16, 28}, new int[]{274, 0, 47}, 60);
        planView("silo_2hut", new int[]{266, 2, 64}, new int[]{276, 1, 58}, 30);
        planView("silo_3room", new int[]{274, -10, 59}, new int[]{274, -9, 51}, 40);
        planView("silo_4window", new int[]{273, -10, 53}, new int[]{274, -10, 47}, 30);
        // the fire control on the console, a target set
        step(5, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> {
                BlockPos console = de.modernarms.fob.FobManager.world(sp.serverLevel(), 274, -10, 53);
                de.modernarms.silo.SiloPayloads.open(sp, console);
            });
        });
        step(20, mc -> {
            if (mc.screen instanceof de.modernarms.client.SiloScreen s) s.aim(tgt[0], tgt[1]);
        });
        step(10, mc -> shot(mc, "silo_5console"));
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
        });
        // the launch: the door slides open, the horn, ignition, lift-off
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var silo = (de.modernarms.silo.SiloBlockEntity) lvl.getBlockEntity(de.modernarms.fob.FobManager.world(lvl, 274, -15, 47));
            LOG.info("silo: launch -> {}", silo.launch(sp, tgt[0], tgt[1]));
        }));
        planView("silo_6opening", new int[]{256, 10, 60}, new int[]{274, 0, 47}, 60);
        planView("silo_7open", new int[]{277, 8, 52}, new int[]{274, -14, 47}, 50);
        planView("silo_8ignition", new int[]{300, 3, 80}, new int[]{274, 6, 47}, 30);
        step(16, mc -> shot(mc, "silo_9liftoff"));
        planView("silo_10climb", new int[]{300, 3, 80}, new int[]{274, 30, 44}, 6);
        // the camera for the cruise goes out now, 220 blocks along the course, so that the ground and the air there are
        // drawn by the time the missile comes past (an entity in a part of the world not yet drawn is not drawn either)
        step(2, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos pad = de.modernarms.fob.FobManager.world(lvl, 274, -15, 47);
            BlockPos at = de.modernarms.fob.FobManager.world(lvl, 287, 0, 47 - 220);
            double y = pad.getY() + de.modernarms.silo.CruiseMissileEntity.OVER_SILO - 5;
            look(sp, at.getX() + 0.5, y - 1.62, at.getZ() + 0.5, pad.getX() + 0.5, y + 10, pad.getZ() + 0.5);
            LOG.info("silo: cruise camera at {} {} {}", at.getX(), y, at.getZ());
        }));
        // in the cruise, wings out: a camera set up well ahead beside the course (so the ground and the missile there
        // are drawn when it comes), turning to follow it as it goes past; then a camera near the target for the strike
        int[] phase = {0};
        int[] marks = {1, 4, 8, 14, 22, 34, 50, 70, 100, 140, 190};
        boolean[] taken = new boolean[marks.length];
        for (int t = 0; t < 500; t++) {
            int k = t;
            step(2, mc -> {
                if (phase[0] == 0) phase[0] = 1;
                if (phase[0] == 1) {
                    de.modernarms.silo.CruiseMissileEntity m = null;
                    for (var e : mc.level.entitiesForRendering())
                        if (e instanceof de.modernarms.silo.CruiseMissileEntity c) m = c;
                    if (m == null) return;
                    Vec3 eye = mc.player.getEyePosition();
                    Vec3 to = m.position().add(m.getDeltaMovement()).subtract(eye);
                    float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
                    float pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
                    mc.player.setYRot(yaw);
                    mc.player.setXRot(pitch);
                    mc.player.yRotO = yaw;
                    mc.player.xRotO = pitch;
                    double dist = to.length();
                    Vec3 d = m.getDeltaMovement().multiply(1, 0, 1).normalize();
                    boolean past = to.multiply(1, 0, 1).dot(d) > 30;
                    if (dist < 75 && !past) shot(mc, "silo_12cruise" + k);
                    if (past) {
                        phase[0] = 2;
                        server(mc, sp -> {
                            ServerLevel lvl = sp.serverLevel();
                            var ch = lvl.getChunk(tgt[0] >> 4, tgt[1] >> 4);
                            int gy = ch.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tgt[0] & 15, tgt[1] & 15) + 1;
                            look(sp, tgt[0] + 112.5, gy + 9, tgt[1] - 96.5, tgt[0] + 0.5, gy + 44, tgt[1] + 0.5);
                            LOG.info("silo: camera at the target, ground {}", gy);
                        });
                    }
                    return;
                }
                if (phase[0] != 2) return;
                if (de.modernarms.silo.CruiseStrikes.impacts == 0) {
                    if (k % 3 == 0) shot(mc, "silo_13incoming" + k);
                    return;
                }
                long since = mc.level.getGameTime() - de.modernarms.silo.CruiseStrikes.lastImpactTime;
                for (int i = 0; i < marks.length; i++)
                    if (!taken[i] && since >= marks[i]) {
                        taken[i] = true;
                        shot(mc, "silo_14impact" + marks[i]);
                        if (i == 0) LOG.info("silo: impact at {} step {}", de.modernarms.silo.CruiseStrikes.lastImpact, k);
                        break;
                    }
            });
        }
        step(120, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int gy = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tgt[0], tgt[1]);
            look(sp, tgt[0] + 18.5, gy + 12, tgt[1] - 20.5, tgt[0] + 0.5, gy - 3, tgt[1] + 0.5);
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(80)))
                LOG.info("silo: after the strike {} health {} alive {}", v.type.id, v.getHealth(), v.isAlive());
        }));
        step(40, mc -> shot(mc, "silo_16crater"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The ammunition factory: built beside the refinery, fed gunpowder and metal, making and storing ammunition. */
    private static void factoryScenes() {
        step(20, mc -> {
            mc.options.renderDistance().set(12);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SPECTATOR);
            de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "ammo_1");
        }));
        waitFob("ammo", 60);
        step(5, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "factory_1")));
        waitFob("factory", 150);
        step(5, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "refinery_1")));
        waitFob("refinery", 150);
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var plan = de.modernarms.fob.FobPlan.get(lvl.getServer());
            int feeds = 0;
            for (int[] f : plan.factoryFeeds) {
                BlockPos at = de.modernarms.fob.FobManager.world(lvl, f[0], f[1], f[2]);
                if (lvl.getBlockEntity(at) instanceof net.minecraft.world.Container c) {
                    feeds++;
                    c.setItem(0, new ItemStack(net.minecraft.world.item.Items.GUNPOWDER, 16));
                    c.setItem(1, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 8));
                    c.setItem(2, new ItemStack(de.modernarms.registry.ModItems.CASINGS.values().iterator().next().get(), 32));
                }
            }
            for (var c : de.modernarms.fob.FobAmmo.storeCrates(lvl)) c.setSupplies(0);
            de.modernarms.fob.FobAmmo.set(lvl, 0);
            de.modernarms.fob.FobFuel.set(lvl, 500);
            LOG.info("factory: stages {} feeds {} crates {} built {}", de.modernarms.fob.FobManager.stages(lvl), feeds,
                    de.modernarms.fob.FobAmmo.storeCrates(lvl).size(), de.modernarms.fob.FobAmmo.factory(lvl));
            double made = 0;
            for (int k = 0; k < 10; k++) made += de.modernarms.fob.FobAmmo.produce(lvl);
            LOG.info("factory: 10 rounds made {} stock {} / {} diesel {} state {}", made, de.modernarms.fob.FobAmmo.stock(lvl),
                    de.modernarms.fob.FobAmmo.capacity(lvl), de.modernarms.fob.FobFuel.stock(lvl), de.modernarms.fob.FobAmmo.state(lvl));
            int moved = de.modernarms.fob.FobAmmo.restock(lvl);
            LOG.info("factory: restocked {} into crates, now in crates {} stock {}", moved, de.modernarms.fob.FobAmmo.inCrates(lvl),
                    de.modernarms.fob.FobAmmo.stock(lvl));
        }));
        planView("factory_1air", new int[]{200, 30, 40}, new int[]{174, 0, 66}, 60);
        planView("factory_2door", new int[]{196, 4, 66}, new int[]{180, 2, 66}, 40);
        planView("factory_3inside", new int[]{178, 3, 73}, new int[]{170, 1, 60}, 40);
        planView("factory_4intake", new int[]{172, 3, 65}, new int[]{165, 1, 65}, 30);
        // the situation table with the ammunition line
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 110, 0, 49);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, table.getX() + 0.5, table.getY() + 0.5, table.getZ() + 0.5);
            de.modernarms.fob.FobManager.openMenu(sp, table);
        }));
        step(5, mc -> mc.options.hideGui = false);
        step(40, mc -> shot(mc, "factory_5table"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The first free block above the ground near the base's height. */
    private static int ground(ServerLevel lvl, BlockPos at) {
        lvl.getChunkAt(at);
        BlockPos.MutableBlockPos p = at.mutable().move(0, 30, 0);
        while (p.getY() > at.getY() - 30 && lvl.getBlockState(p).getCollisionShape(lvl, p).isEmpty()) p.move(0, -1, 0);
        return p.getY() + 1;
    }

    /** The fixed defences: the four posts on their pads, then an attack with the alarm on and the posts at work. */
    private static void defenceScenes() {
        step(20, mc -> {
            mc.options.renderDistance().set(12);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        String[] posts = {"defense_mg_1", "defense_at_1", "defense_cram_1", "defense_sam_1", "defense_flank_1"};
        for (String b : posts) {
            step(5, mc -> server(mc, sp -> {
                sp.setGameMode(GameType.SPECTATOR);
                de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), b);
            }));
            waitFob(b, 25);
        }
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int put = de.modernarms.fob.FobDefense.place(lvl, true);
            int[] st = de.modernarms.fob.FobDefense.status(lvl);
            LOG.info("defence: stages {} put up {} status {}/{}", de.modernarms.fob.FobManager.stages(lvl), put, st[0], st[1]);
        }));
        planView("defense_1mg", new int[]{60, 4, 15}, new int[]{55, 1, 10}, 40);
        planView("defense_2cram", new int[]{38, 4, 57}, new int[]{32, 1, 52}, 30);
        planView("defense_3sam", new int[]{50, 4, 70}, new int[]{45, 1, 76}, 30);
        planView("defense_4at", new int[]{38, 6, 35}, new int[]{32, 1, 29}, 30);
        planView("defense_0air", new int[]{95, 45, 40}, new int[]{95, 0, 10}, 30);
        // close up: the details of each post
        planView("defense_c1mg", new int[]{57, 5, 12}, new int[]{55, 4, 10}, 20);
        planView("defense_c2cram", new int[]{35, 3, 55}, new int[]{32, 1, 52}, 20);
        planView("defense_c3sam", new int[]{48, 2, 73}, new int[]{45, 1, 76}, 20);
        planView("defense_c4at", new int[]{34, 5, 31}, new int[]{32, 3, 29}, 20);
        // the attack: mercenaries and a jeep before the front, a helicopter over the back, mortar bombs onto the west side
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            de.modernarms.fob.FobAmmo.set(lvl, 300);
            de.modernarms.fob.FobFuel.set(lvl, 300);
            de.modernarms.fob.FobAlarm.start(lvl, false, null);
            // the test world is empty round the base: ground in front of it and to the west to stand on
            for (int[][] r : new int[][][]{{{35, -35}, {140, -4}}, {{-25, 15}, {23, 40}}})
                for (int x = r[0][0]; x <= r[1][0]; x++)
                    for (int z = r[0][1]; z <= r[1][1]; z++)
                        lvl.setBlock(de.modernarms.fob.FobManager.world(lvl, x, -1, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            for (int[] m : new int[][]{{52, 1, -22}, {58, 1, -26}, {62, 1, -20}, {130, 1, -24}}) {
                var e = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                BlockPos at = de.modernarms.fob.FobManager.world(lvl, m[0], 0, m[2]);
                int y = ground(lvl, at);
                e.moveTo(at.getX() + 0.5, y, at.getZ() + 0.5, 0f, 0f);
                e.setNoAi(true);
                lvl.addFreshEntity(e);
            }
            var jeep = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.JEEP).get().create(lvl);
            BlockPos jp = de.modernarms.fob.FobManager.world(lvl, -5, 0, 29);
            int jy = ground(lvl, jp);
            jeep.moveTo(jp.getX() + 0.5, jy, jp.getZ() + 0.5, 90f, 0f);
            jeep.initNew();
            jeep.setFaction(de.modernarms.vehicle.VehicleEntity.MERCENARY);
            lvl.addFreshEntity(jeep);
            var heli = de.modernarms.registry.ModEntities.VEHICLES.get(de.modernarms.vehicle.VehicleType.LITTLE_BIRD).get().create(lvl);
            BlockPos hp = de.modernarms.fob.FobManager.world(lvl, 45, 40, 150);
            heli.moveTo(hp.getX() + 0.5, hp.getY(), hp.getZ() + 0.5, 180f, 0f);
            heli.initNew();
            heli.setNoGravity(true);
            heli.setFaction(de.modernarms.vehicle.VehicleEntity.MERCENARY);
            lvl.addFreshEntity(heli);
        }));
        step(30, mc -> {});
        planView("defense_5mg_fire", new int[]{56, 6, 16}, new int[]{55, 1, -22}, 30);
        planView("defense_8at_fire", new int[]{38, 6, 32}, new int[]{-5, 1, 29}, 20);
        for (int k = 0; k < 3; k++)
            step(15, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var owner = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                BlockPos o = de.modernarms.fob.FobManager.world(lvl, -40, 1, 52);
                owner.moveTo(o.getX() + 0.5, o.getY() + 2, o.getZ() + 0.5, 0f, 0f);
                owner.setNoAi(true);
                owner.setInvulnerable(true);
                lvl.addFreshEntity(owner);
                BlockPos a = de.modernarms.fob.FobManager.world(lvl, -15, 45, 50), b = de.modernarms.fob.FobManager.world(lvl, -14, 45, 50);
                Vec3 east = new Vec3(b.getX() - a.getX(), 0, b.getZ() - a.getZ()).normalize();
                lvl.addFreshEntity(new de.modernarms.vehicle.ShellEntity(lvl, owner, de.modernarms.vehicle.ShellEntity.Kind.MORTAR_81,
                        new Vec3(a.getX() + 0.5, a.getY(), a.getZ() + 0.5), east.scale(1.0).add(0, 0.4, 0)));
            }));
        planView("defense_6cram_fire", new int[]{40, 3, 60}, new int[]{10, 30, 52}, 12);
        step(20, mc -> {});
        planView("defense_7sam_fire", new int[]{46, 3, 68}, new int[]{45, 35, 130}, 30);
        // at peace, at dusk: monsters come up to the wire, the MG posts deal with them by themselves
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            de.modernarms.fob.FobAlarm.stop(lvl, false);
            lvl.setDayTime(12700);
            for (var m : lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, sp.getBoundingBox().inflate(300))) m.discard();
            for (int[] p : new int[][]{{50, -6}, {56, -3}, {61, -9}, {130, -5}, {138, -8}}) {
                var z = net.minecraft.world.entity.EntityType.HUSK.create(lvl);
                BlockPos at = de.modernarms.fob.FobManager.world(lvl, p[0], 0, p[1]);
                z.moveTo(at.getX() + 0.5, ground(lvl, at), at.getZ() + 0.5, 0f, 0f);
                z.setNoAi(true);
                lvl.addFreshEntity(z);
            }
        }));
        planView("defense_9monsters", new int[]{58, 6, 16}, new int[]{56, 1, -6}, 8);
        step(40, mc -> server(mc, sp -> {
            var left = sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, sp.getBoundingBox().inflate(300));
            LOG.info("defence at night: husks left {}", left.size());
        }));
        planView("defense_10monsters_after", new int[]{58, 6, 16}, new int[]{56, 1, -6}, 10);
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int[] st = de.modernarms.fob.FobDefense.status(lvl);
            LOG.info("defence after the attack: intercepts {} status {}/{} ammo store {}", de.modernarms.fob.FobDefense.intercepts,
                    st[0], st[1], de.modernarms.fob.FobAmmo.stock(lvl));
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(300)))
                LOG.info("  {} health {} ammo {} alive {}", v.type.id, v.getHealth(), v.getAmmo(v.weapons().get(0)), v.isAlive());
            var mercs = lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, sp.getBoundingBox().inflate(300));
            LOG.info("  mercenaries left {}", mercs.size());
        }));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The base layouts and looks, placed side by side; the helipad base woken so its Little Bird goes up. */
    private static void baseVariantScenes() {
        String[] names = {"mercenary_base_heli", "mercenary_base_shed_desert", "mercenary_base_snow", "mercenary_camp_desert", "mercenary_camp_snow"};
        BlockPos[] at = new BlockPos[names.length];
        step(20, mc -> {
            mc.options.renderDistance().set(10);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
                sp.teleportTo(lvl, 60, 120, 20, 0f, 60f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < names.length; i++) {
                int x = i * 50, z = 0;
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, x + 18, z + 18);
                at[i] = new BlockPos(x, y - 1, z);
                var t = lvl.getStructureManager().get(ModernArms.id(names[i])).orElse(null);
                if (t == null) {
                    LOG.error("no template {}", names[i]);
                    continue;
                }
                // a level pad under it
                for (int dx = -2; dx < t.getSize().getX() + 2; dx++)
                    for (int dz = -2; dz < t.getSize().getZ() + 2; dz++) {
                        for (int dy = 1; dy < 14; dy++) lvl.setBlock(at[i].offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                        for (int dy = -6; dy <= 0; dy++) lvl.setBlock(at[i].offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
                    }
                t.placeInWorld(lvl, at[i], at[i], new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings()
                        .setFinalizeEntities(true), lvl.getRandom(), 2);
                for (var m : lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, new net.minecraft.world.phys.AABB(at[i]).inflate(60)))
                    m.setNoAi(true);
                LOG.info("bases: {} at {}", names[i], at[i]);
            }
        }));
        for (int i = 0; i < 3; i++) {
            int k = i;
            step(10, mc -> server(mc, sp -> {
                BlockPos c = at[k].offset(18, 0, 18);
                look(sp, c.getX() - 30, c.getY() + 28, c.getZ() + 34, c.getX(), c.getY(), c.getZ());
            }));
            step(100, mc -> shot(mc, "bases_" + names[k]));
        }
        for (int i = 3; i < 5; i++) {
            int k = i;
            step(10, mc -> server(mc, sp -> {
                BlockPos c = at[k].offset(9, 0, 9);
                look(sp, c.getX() - 16, c.getY() + 14, c.getZ() + 18, c.getX(), c.getY(), c.getZ());
            }));
            step(80, mc -> shot(mc, "bases_" + names[k]));
        }
        // the helipad base woken far out: the Little Bird goes up from its pad, the shed's Wiesel comes out
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < 2; i++)
                for (BlockPos p : BlockPos.betweenClosed(at[i], at[i].offset(36, 10, 36)))
                    if (lvl.getBlockEntity(p) instanceof de.modernarms.base.BaseCommandBlockEntity be) {
                        be.wake(lvl, 3);
                        LOG.info("bases: woke {} defenders {}", names[i], be.defenders(lvl).size());
                    }
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(at[0]).inflate(200)))
                LOG.info("bases: vehicle {} at {} crew {}", v.type, v.blockPosition(), v.getPassengers().size());
            BlockPos c = at[0].offset(18, 0, 18);
            look(sp, c.getX() + 30, c.getY() + 16, c.getZ() - 20, c.getX() + 10, c.getY() + 4, c.getZ());
        }));
        step(100, mc -> shot(mc, "bases_heli_up"));
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(at[0]).inflate(200),
                    v -> v.type == de.modernarms.vehicle.VehicleType.LITTLE_BIRD))
                LOG.info("bases: little bird at {} above ground {}", v.blockPosition(), v.getY() - at[0].getY());
            BlockPos c = at[1].offset(7, 0, 29);
            look(sp, c.getX() + 14, c.getY() + 6, c.getZ() + 4, c.getX(), c.getY() + 1, c.getZ());
        }));
        step(60, mc -> shot(mc, "bases_shed"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void eastScenes() {
        step(20, mc -> {
            mc.options.renderDistance().set(14);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
                sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            });
        });
        step(60, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            sp.teleportTo(lvl, 0.5, y, 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(60, mc -> server(mc, sp -> de.modernarms.fob.FobManager.plannerUsed(sp, false)));
        waitFob("founding", 60);
        step(5, mc -> server(mc, sp -> sp.setGameMode(GameType.SPECTATOR)));
        if (!SCENE.equals("repair")) eastBuildings();
        // engineers: a blast at the command post, mended from the depot
        step(5, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "depot_1")));
        waitFob("depot", 60);
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var c : de.modernarms.fob.FobRepair.depot(lvl)) {
                c.setItem(0, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
                c.setItem(1, new ItemStack(net.minecraft.world.item.Items.GLASS, 16));
            }
            BlockPos hit = de.modernarms.fob.FobManager.world(lvl, 108, 2, 44);
            int gone = de.modernarms.world.TerrainDamage.crater(lvl, net.minecraft.world.phys.Vec3.atCenterOf(hit), 2.5, 30, null,
                    de.modernarms.world.TerrainDamage.Mode.FULL);
            BlockPos at = de.modernarms.fob.FobManager.world(lvl, 104, 0, 40);
            var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
            s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            s.setOwner(sp);
            s.setRole(de.modernarms.entity.SoldierRole.ENGINEER);
            s.orderHold(s.position());
            lvl.addFreshEntity(s);
            LOG.info("east: blast took {} blocks, broken {}, depot {}", gone, de.modernarms.fob.FobRepair.broken(lvl),
                    de.modernarms.fob.FobRepair.depot(lvl).size());
        }));
        planView("repair_1blast", new int[]{100, 5, 36}, new int[]{108, 2, 44}, 30);
        for (int k = 0; k < 20; k++) step(20, mc -> {});
        step(5, mc -> server(mc, sp -> LOG.info("east: after 20 s broken {} :: {}", de.modernarms.fob.FobRepair.broken(sp.serverLevel()), de.modernarms.fob.FobRepair.describe(sp.serverLevel()))));
        for (int k = 0; k < 40; k++) step(20, mc -> {});
        step(5, mc -> server(mc, sp -> LOG.info("east: after 60 s broken {} :: {}", de.modernarms.fob.FobRepair.broken(sp.serverLevel()), de.modernarms.fob.FobRepair.describe(sp.serverLevel()))));
        planView("repair_2mended", new int[]{100, 5, 36}, new int[]{108, 2, 44}, 20);
        // the alarm at dusk: the gate lights turn, soldiers run to their stations
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(13000);
            for (int i = 0; i < 4; i++) {
                BlockPos at = de.modernarms.fob.FobManager.world(lvl, 100 + i * 2, 0, 30);
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                if (s == null) continue;
                s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                s.setOwner(sp);
                lvl.addFreshEntity(s);
            }
            de.modernarms.fob.FobAlarm.start(lvl, false, null);
            LOG.info("east: alarm on {}", de.modernarms.fob.FobAlarm.on(lvl));
        }));
        planView("alarm_1gate", new int[]{95, 4, -10}, new int[]{101, 3, 4}, 60);
        planView("alarm_2east", new int[]{150, 4, 38}, new int[]{160, 3, 38}, 40);
        step(100, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var s : lvl.getEntitiesOfClass(de.modernarms.entity.SoldierEntity.class, sp.getBoundingBox().inflate(300)))
                LOG.info("east: soldier at {} post {} hold {}", s.blockPosition(), s.guardPost(), s.holdPosition());
        }));
        // an attack at night from the west with a pincer from the south: mortar, snipers, flares, a helicopter
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            de.modernarms.fob.FobAlarm.stop(lvl, false);
            lvl.setDayTime(18000);
            lvl.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            de.modernarms.fob.FobAttacks.allExtras = true;
            var r = de.modernarms.fob.FobAttacks.attack(lvl, de.modernarms.fob.FobAttacks.Side.WEST, de.modernarms.fob.FobAttacks.Side.SOUTH);
            de.modernarms.fob.FobAttacks.allExtras = false;
            LOG.info("east: attack with {} members, alarm {}", r.members.size(), de.modernarms.fob.FobAlarm.on(lvl));
            BlockPos mid = de.modernarms.fob.FobManager.world(lvl, 40, 45, 42);
            BlockPos tgt = de.modernarms.fob.FobManager.world(lvl, -40, 0, 42);
            look(sp, mid.getX() + 0.5, mid.getY(), mid.getZ() + 0.5, tgt.getX() + 0.5, tgt.getY(), tgt.getZ() + 0.5);
        }));
        for (int k = 0; k < 20; k++) step(20, mc -> {});
        step(5, mc -> shot(mc, "attack_1west"));
        for (int k = 0; k < 15; k++) step(20, mc -> {});
        step(5, mc -> shot(mc, "attack_2flare"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            LOG.info("east: after 35 s broken {} mercs {}", de.modernarms.fob.FobRepair.broken(lvl),
                    lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, sp.getBoundingBox().inflate(300)).size());
            for (var m : lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, sp.getBoundingBox().inflate(300))) m.discard();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, sp.getBoundingBox().inflate(300))) v.discard();
        }));
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(5000);
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 110, 0, 49);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, table.getX() + 0.5, table.getY() + 0.5, table.getZ() + 0.5);
            de.modernarms.fob.FobManager.openMenu(sp, table);
        }));
        step(5, mc -> mc.options.hideGui = false);
        step(40, mc -> shot(mc, "alarm_3table"));
        step(5, mc -> {
            mc.setScreen(null);
            server(mc, sp -> de.modernarms.fob.FobAlarm.stop(sp.serverLevel(), true));
        });
    }

    private static void fobScenes() {
        double[] at = {0, 0};
        if (SCENE.length() > 4) {
            String[] xz = SCENE.substring(4).split(",");
            at[0] = Double.parseDouble(xz[0]);
            at[1] = Double.parseDouble(xz[1]);
        }
        step(20, mc -> {
            mc.options.renderDistance().set(12);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(5000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.CREATIVE);
                int x = (int) at[0], z = (int) at[1];
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                sp.teleportTo(lvl, x + 0.5, y, z + 0.5, 0f, 10f);
            });
        });
        // before: from above the gate, looking in
        step(60, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), sp.getX(), sp.getY() + 70, sp.getZ() - 40, 0f, 40f)));
        step(80, mc -> shot(mc, "fob_0before"));
        // the planner as a player uses it: survey (the outline shows), then confirm on the same spot
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int x = (int) at[0], z = (int) at[1];
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            sp.teleportTo(lvl, x + 0.5, y, z + 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
        }));
        step(100, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), sp.getX(), sp.getY() + 60, sp.getZ() - 35, 0f, 45f)));
        step(40, mc -> shot(mc, "fob_0preview"));
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            int x = (int) at[0], z = (int) at[1];
            int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            sp.teleportTo(lvl, x + 0.5, y, z + 0.5, 0f, 10f);
            de.modernarms.fob.FobManager.plannerUsed(sp, false);
            LOG.info("fob founding at {} {} busy={}", x, z, de.modernarms.fob.FobManager.busy(lvl));
        }));
        for (int k = 0; k < 60; k++) {
            step(20, mc -> server(mc, sp -> {
                if (de.modernarms.fob.FobManager.busy(sp.serverLevel())) return;
                if (!sp.isSpectator()) {
                    LOG.info("fob done at tick {}", sp.serverLevel().getGameTime());
                    sp.setGameMode(GameType.SPECTATOR);
                }
            }));
        }
        // the build menu at the situation table, as a player with some materials sees it
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos table = de.modernarms.fob.FobManager.world(lvl, 113, 0, 49);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 110, 0, 49);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, table.getX() + 0.5, table.getY() + 0.5, table.getZ() + 0.5);
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64 * 4));
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 20));
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.GLASS, 32));
            de.modernarms.fob.FobManager.openMenu(sp, table);
        }));
        step(5, mc -> mc.options.hideGui = false);
        step(40, mc -> shot(mc, "fob_16menu"));
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> sp.setGameMode(GameType.SPECTATOR));
        });
        // buildings bought on the situation table go up at once
        step(5, mc -> server(mc, sp -> {
            de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "motor_pool_1");
            de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "barracks_1");
            LOG.info("fob stages {}", de.modernarms.fob.FobManager.stages(sp.serverLevel()));
        }));
        // plan coordinates: camera point, then the point looked at
        int[][] views = {
                {20, 70, -40, 95, 0, 40},       // from the air, front left
                {230, 80, 130, 95, 0, 40},      // from the air, back right
                {95, 120, 42, 95, 0, 43},       // straight down
                {95, 4, -14, 95, 2, 8},         // the gate
                {72, 9, 8, 102, 2, 13},         // gate towers and the booth
                {88, 7, 46, 113, 2, 49},        // the command post
                {108, 1, 49, 119, 1, 49},       // inside the command post
                {44, 10, 16, 32, 5, 7},         // a corner tower
                {-12, 16, 42, 34, 0, 42},       // the left edge running out into the land
                {95, 22, 100, 95, 0, 66},       // from behind: the road ends inside the wire
                {66, 7, 44, 52, 2, 26},         // the motor pool from the cross road
                {66, 4, 26, 40, 1, 17},         // inside the hall
                {124, 7, 42, 124, 4, 22},       // the barracks from the cross road
                {115, 1, 26, 110, 0, 20},       // the recruiting office
                {139, 6, 22, 108, 5, 22},       // the sleeping bay upstairs
        };
        String[] names = {"1air", "2air_back", "3top", "4gate", "5ecp", "6hq", "7hq_inside", "8tower", "9edge", "10back",
                "11motor", "12motor_inside", "13barracks", "14recruit", "15bunks"};
        for (int v = 0; v < views.length; v++) {
            int[] w = views[v];
            String n = "fob_" + names[v];
            step(10, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                BlockPos c = de.modernarms.fob.FobManager.world(lvl, w[0], w[1], w[2]);
                BlockPos t = de.modernarms.fob.FobManager.world(lvl, w[3], w[4], w[5]);
                if (w[1] == 120) sp.teleportTo(lvl, c.getX() + 0.5, c.getY(), c.getZ() + 0.51, 0f, 90f);
                else look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
            }));
            step(70, mc -> shot(mc, n));
        }
        // level 2: the extended motor pool with its crane and the third storey of the barracks; vehicles out of the terminal
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            // a diamond in every chest and barrel of the hall and the barracks: the rebuild must keep them all
            int put = 0;
            BlockPos a0 = de.modernarms.fob.FobManager.world(lvl, 36, 0, 13), a1 = de.modernarms.fob.FobManager.world(lvl, 154, 0, 33);
            for (BlockPos q : BlockPos.betweenClosed(Math.min(a0.getX(), a1.getX()), a0.getY() - 1, Math.min(a0.getZ(), a1.getZ()),
                    Math.max(a0.getX(), a1.getX()), a0.getY() + 12, Math.max(a0.getZ(), a1.getZ())))
                if (lvl.getBlockEntity(q) instanceof net.minecraft.world.Container c && !(lvl.getBlockEntity(q) instanceof
                        net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity)) {
                    c.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
                    put++;
                }
            de.modernarms.fob.FobManager.buildNow(lvl, "motor_pool_2");
            de.modernarms.fob.FobManager.buildNow(lvl, "barracks_2");
            int kept = 0;
            for (BlockPos q : BlockPos.betweenClosed(Math.min(a0.getX(), a1.getX()), a0.getY() - 1, Math.min(a0.getZ(), a1.getZ()),
                    Math.max(a0.getX(), a1.getX()), a0.getY() + 12, Math.max(a0.getZ(), a1.getZ())))
                if (lvl.getBlockEntity(q) instanceof net.minecraft.world.Container c)
                    for (int k = 0; k < c.getContainerSize(); k++)
                        if (c.getItem(k).is(net.minecraft.world.item.Items.DIAMOND)) kept += c.getItem(k).getCount();
            int loose = 0;
            for (var e : lvl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(a0).minmax(new net.minecraft.world.phys.AABB(a1)).inflate(4, 14, 4)))
                if (e.getItem().is(net.minecraft.world.item.Items.DIAMOND)) loose += e.getItem().getCount();
            LOG.info("chest contents over the rebuild: put {}, in chests {}, set down {}", put, kept, loose);
            // five bays and two stalls on the lot: the last two come out onto the lot
            for (var t : new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.TANK,
                    de.modernarms.vehicle.VehicleType.MRAP, de.modernarms.vehicle.VehicleType.JEEP,
                    de.modernarms.vehicle.VehicleType.GEPARD, de.modernarms.vehicle.VehicleType.PZH2000,
                    de.modernarms.vehicle.VehicleType.MISSILE_TRUCK, de.modernarms.vehicle.VehicleType.IFV,
                    de.modernarms.vehicle.VehicleType.SUPPLY_TRUCK})
                LOG.info("workshop rolled out {}: {}", t, de.modernarms.fob.VehicleWorkshop.rollOut(lvl, t) != null);
            LOG.info("fob stages {} soldier limit {}", de.modernarms.fob.FobManager.stages(lvl), de.modernarms.fob.FobManager.soldierLimit(lvl));
            for (int x : new int[]{43, 63, 83})
                LOG.info("motor pool roof at {}: {}", x, lvl.getBlockState(de.modernarms.fob.FobManager.world(lvl, x, 7, 20)));
        }));
        int[][] views2 = {
                {66, 9, 46, 63, 2, 24},         // the extended motor pool
                {70, 4, 26, 40, 3, 17},         // inside: the crane over the bays
                {124, 10, 46, 124, 6, 22},      // the barracks with the third storey
                {95, 6, 62, 95, 1, 80},         // the back gate
                {50, 9, 30, 51, 0, 42},         // the vehicle lot
        };
        String[] names2 = {"17motor2", "18crane", "19barracks2", "20backgate", "23lot"};
        for (int v = 0; v < views2.length; v++) {
            int[] w = views2[v];
            String n = "fob_" + names2[v];
            step(10, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                BlockPos c = de.modernarms.fob.FobManager.world(lvl, w[0], w[1], w[2]);
                BlockPos t = de.modernarms.fob.FobManager.world(lvl, w[3], w[4], w[5]);
                look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
            }));
            step(70, mc -> shot(mc, n));
        }
        // the vehicle terminal as a player uses it
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos term = de.modernarms.fob.FobManager.world(lvl, 40, 0, 16);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 40, 0, 19);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, term.getX() + 0.5, term.getY() + 0.5, term.getZ() + 0.5);
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 40));
            sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.REDSTONE, 8));
            de.modernarms.fob.VehicleWorkshop.open(sp, term);
        }));
        step(5, mc -> mc.options.hideGui = false);
        step(40, mc -> shot(mc, "fob_21workshop"));
        step(5, mc -> de.modernarms.client.WorkshopScreen.showTab(1));
        step(20, mc -> shot(mc, "fob_22upgrade"));
        step(5, mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
            server(mc, sp -> sp.setGameMode(GameType.SPECTATOR));
        });
        // the helipads (instant) and the airfield (levelled first, then laid), with aircraft out of their terminals
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            de.modernarms.fob.FobManager.buildNow(lvl, "helipads_1");
            var heli = de.modernarms.fob.VehicleWorkshop.facility(lvl, "heli");
            for (var t : new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.TRANSPORT_HELICOPTER,
                    de.modernarms.vehicle.VehicleType.HELICOPTER, de.modernarms.vehicle.VehicleType.LITTLE_BIRD})
                LOG.info("helipads rolled out {}: {}", t, de.modernarms.fob.VehicleWorkshop.rollOut(lvl, heli, t) != null);
            de.modernarms.fob.FobManager.buildNow(lvl, "airfield_1");
        }));
        for (int k = 0; k < 90; k++) {
            step(20, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                if (de.modernarms.fob.FobManager.busy(lvl) || !de.modernarms.fob.FobManager.stages(lvl).contains("airfield_1")) return;
                var air = de.modernarms.fob.VehicleWorkshop.facility(lvl, "air");
                if (!de.modernarms.fob.VehicleWorkshop.vehiclesAt(lvl, air).isEmpty()) return;
                LOG.info("airfield done at tick {}", lvl.getGameTime());
                for (var t : new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.A10,
                        de.modernarms.vehicle.VehicleType.F35, de.modernarms.vehicle.VehicleType.EUROFIGHTER,
                        de.modernarms.vehicle.VehicleType.PREDATOR, de.modernarms.vehicle.VehicleType.AC130,
                        de.modernarms.vehicle.VehicleType.B21, de.modernarms.vehicle.VehicleType.OSPREY})
                    LOG.info("airfield rolled out {}: {}", t, de.modernarms.fob.VehicleWorkshop.rollOut(lvl, air, t) != null);
                de.modernarms.fob.FobManager.buildNow(lvl, "airfield_2");
            }));
        }
        // level 2: the mirrored flight line across the runway, filled with a second wave of aircraft
        final boolean[] far = {false};
        for (int k = 0; k < 90; k++) {
            step(20, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                if (far[0] || de.modernarms.fob.FobManager.busy(lvl) || !de.modernarms.fob.FobManager.stages(lvl).contains("airfield_2")) return;
                far[0] = true;
                var air = de.modernarms.fob.VehicleWorkshop.facility(lvl, "air");
                LOG.info("airfield done (level 2) at tick {}", lvl.getGameTime());
                for (var t : new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.OSPREY,
                        de.modernarms.vehicle.VehicleType.AC130, de.modernarms.vehicle.VehicleType.B21,
                        de.modernarms.vehicle.VehicleType.A10, de.modernarms.vehicle.VehicleType.F35,
                        de.modernarms.vehicle.VehicleType.EUROFIGHTER, de.modernarms.vehicle.VehicleType.PREDATOR})
                    LOG.info("airfield rolled out {}: {}", t, de.modernarms.fob.VehicleWorkshop.rollOut(lvl, air, t) != null);
                de.modernarms.fob.FobManager.buildNow(lvl, "vehicle_park_1");
            }));
        }
        // the vehicle park beside the motor pool (levelled first): the ground vehicles that found no place before
        final boolean[] park = {false};
        for (int k = 0; k < 90; k++) {
            step(20, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                if (park[0] || de.modernarms.fob.FobManager.busy(lvl) || !de.modernarms.fob.FobManager.stages(lvl).contains("vehicle_park_1")) return;
                park[0] = true;
                LOG.info("park done at tick {}", lvl.getGameTime());
                for (var t : new de.modernarms.vehicle.VehicleType[]{de.modernarms.vehicle.VehicleType.SUPPLY_TRUCK,
                        de.modernarms.vehicle.VehicleType.MISSILE_TRUCK, de.modernarms.vehicle.VehicleType.FENNEK,
                        de.modernarms.vehicle.VehicleType.STRYKER_MGS, de.modernarms.vehicle.VehicleType.M270,
                        de.modernarms.vehicle.VehicleType.ROCKET_TRUCK, de.modernarms.vehicle.VehicleType.AAV,
                        de.modernarms.vehicle.VehicleType.TANK, de.modernarms.vehicle.VehicleType.PZH2000,
                        de.modernarms.vehicle.VehicleType.JEEP})
                    LOG.info("park rolled out {}: {}", t, de.modernarms.fob.VehicleWorkshop.rollOut(lvl, t) != null);
                for (String b : new String[]{"depot_1", "ammo_1", "medical_1", "retrofit_1"})
                    de.modernarms.fob.FobManager.buildNow(lvl, b);
                LOG.info("stages now {}", de.modernarms.fob.FobManager.stages(lvl));
            }));
        }
        // guards: a squad sent to the posts from the situation table; then an enemy turns up at the main gate
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int i = 0; i < 14; i++) {
                var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
                BlockPos gat = de.modernarms.fob.FobManager.world(lvl, 88 + (i % 7) * 2, 0, 30 + (i / 7) * 2);
                s.moveTo(gat.getX() + 0.5, gat.getY(), gat.getZ() + 0.5, 0, 0);
                s.setOwner(sp);
                s.setRole(de.modernarms.entity.SoldierRole.values()[i % 2]);
                lvl.addFreshEntity(s);
            }
            LOG.info("guards posted {} of {} posts", de.modernarms.fob.FobGuards.assign(sp), de.modernarms.fob.FobGuards.usable(lvl).size());
        }));
        for (int k = 0; k < 40; k++) step(20, mc -> {});
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (var g : de.modernarms.fob.FobGuards.guards(lvl))
                LOG.info("guard {} at {} off post by {}", g.guardPost(), g.blockPosition(),
                        String.format("%.1f", g.position().distanceTo(g.holdPosition())));
            var z = net.minecraft.world.entity.EntityType.PILLAGER.create(lvl);
            BlockPos zat = de.modernarms.fob.FobManager.world(lvl, 95, 0, -12);
            z.moveTo(zat.getX() + 0.5, zat.getY(), zat.getZ() + 0.5, 0, 0);
            z.setNoAi(true);
            z.setInvulnerable(true);
            lvl.addFreshEntity(z);
            LOG.info("gate before the enemy open={}", de.modernarms.fob.SlidingGateBlock.isOpen(lvl, de.modernarms.fob.FobManager.world(lvl, 101, 0, 4)));
        }));
        step(40, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            LOG.info("gate with the enemy open={}", de.modernarms.fob.SlidingGateBlock.isOpen(lvl, de.modernarms.fob.FobManager.world(lvl, 101, 0, 4)));
            BlockPos c = de.modernarms.fob.FobManager.world(lvl, 95, 5, 24), t = de.modernarms.fob.FobManager.world(lvl, 100, 1, 6);
            look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
        }));
        step(60, mc -> shot(mc, "fob_45gate_guard"));
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.getEntitiesOfClass(net.minecraft.world.entity.monster.Pillager.class, sp.getBoundingBox().inflate(200)).forEach(e -> e.discard());
            BlockPos c = de.modernarms.fob.FobManager.world(lvl, 40, 12, 16), t = de.modernarms.fob.FobManager.world(lvl, 32, 6, 7);
            look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
        }));
        step(60, mc -> shot(mc, "fob_46tower_guard"));
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos c = de.modernarms.fob.FobManager.world(lvl, 106, 3, 16), t = de.modernarms.fob.FobManager.world(lvl, 102, 1, 11);
            look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
        }));
        step(60, mc -> shot(mc, "fob_47booth"));
        // power supply: the generator yard, the masts going up, the base by night
        step(10, mc -> server(mc, sp -> de.modernarms.fob.FobManager.buildNow(sp.serverLevel(), "power_1")));
        for (int k = 0; k < 30; k++) step(20, mc -> {});
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            LOG.info("power built {}", de.modernarms.fob.FobManager.stages(lvl).contains("power_1"));
            lvl.setDayTime(18000);
        }));
        for (int k = 0; k < 12; k++) step(20, mc -> {});
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            var plan = de.modernarms.fob.FobPlan.get(lvl.getServer());
            int up = 0, lit = 0;
            for (var m : plan.masts) {
                var st = lvl.getBlockState(de.modernarms.fob.FobManager.world(lvl, m.x(), de.modernarms.fob.FobLights.MAST, m.z()));
                if (st.getBlock() instanceof de.modernarms.fob.FloodlightBlock) {
                    up++;
                    if (st.getValue(de.modernarms.fob.FloodlightBlock.LIT)) lit++;
                } else LOG.info("no floodlight at {} ({}, {}): {}", m.id(), m.x(), m.z(),
                        lvl.getBlockState(de.modernarms.fob.FobManager.world(lvl, m.x(), 0, m.z())));
            }
            LOG.info("floodlights up {} lit {} of {}", up, lit, plan.masts.size());
        }));
        int[][] views4 = {
                {95, 14, 50, 95, 0, 30},        // the crossroads by night
                {111, 6, 66, 108, 0, 76},       // the generator yard
                {95, 6, 24, 95, 0, 6},          // the main gate by night
                {95, 20, 90, 95, 0, 110},       // the apron by night
        };
        String[] names4 = {"48night_cross", "49generators", "50night_gate", "51night_apron"};
        for (int v = 0; v < views4.length; v++) {
            int[] w = views4[v];
            String n = "fob_" + names4[v];
            step(10, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                BlockPos c = de.modernarms.fob.FobManager.world(lvl, w[0], w[1], w[2]);
                BlockPos t = de.modernarms.fob.FobManager.world(lvl, w[3], w[4], w[5]);
                look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
            }));
            step(90, mc -> shot(mc, n));
        }
        // an attack on the base (by day): the squad and the vehicles come at the front, the guards fight from their posts
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            var r = de.modernarms.fob.FobAttacks.attack(lvl);
            LOG.info("attack on the base: {} men", r.total);
        }));
        for (int k = 0; k < 20; k++) step(20, mc -> {});
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos c = de.modernarms.fob.FobManager.world(lvl, 95, 22, 20), t = de.modernarms.fob.FobManager.world(lvl, 95, 0, -40);
            look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
        }));
        step(80, mc -> shot(mc, "fob_52attack"));
        for (int k = 0; k < 30; k++) step(20, mc -> {});
        step(10, mc -> server(mc, sp -> {
            for (var r : de.modernarms.entity.MercenaryRaids.active())
                if (r.onBase) {
                    LOG.info("attack after a minute: {} of {} left", r.alive(), r.total);
                    for (var id : r.members)
                        if (sp.serverLevel().getEntity(id) instanceof de.modernarms.entity.MercenaryEntity m)
                            LOG.info("attacker at plan {} riding {}", java.util.Arrays.toString(
                                    de.modernarms.fob.FobManager.toPlan(sp.serverLevel(), m.blockPosition())), m.getVehicle());
                }
            LOG.info("gate during the attack open={}", de.modernarms.fob.SlidingGateBlock.isOpen(sp.serverLevel(),
                    de.modernarms.fob.FobManager.world(sp.serverLevel(), 101, 0, 4)));
        }));
        step(80, mc -> shot(mc, "fob_53attack_later"));
        for (int k = 0; k < 45; k++) step(20, mc -> {});
        step(10, mc -> server(mc, sp -> {
            for (var r : de.modernarms.entity.MercenaryRaids.active())
                if (r.onBase) LOG.info("attack after two minutes: {} of {} left", r.alive(), r.total);
            LOG.info("guards still standing {}", de.modernarms.fob.FobGuards.guards(sp.serverLevel()).size());
        }));
        step(60, mc -> shot(mc, "fob_54attack_end"));
        int[][] views3 = {
                {124, 14, 34, 142, 0, 55},      // the helipads
                {95, 70, 40, 95, 0, 125},       // the airfield from the air
                {72, 6, 114, 72, 2, 95},        // a shelter with its jet
                {44, 14, 128, 22, 0, 102},      // a stand for the big aircraft
                {90, 6, 100, 103, 7, 91},       // the tower
                {2, 12, 141, 95, 0, 141},       // down the runway
                {95, 45, 120, 95, 0, 186},      // the far side from the air
                {72, 6, 168, 72, 2, 187},       // a far shelter
                {44, 14, 154, 22, 0, 180},      // a far stand
                {70, 4, 28, 110, 0, 36},        // the cross road of concrete plates
                {95, 3, 4, 95, 0, 30},          // the main road from the gate
                {34, 18, 0, 12, 0, 42},         // the vehicle park from above
                {21, 3, 26, 6, 1, 40},          // under the carport
                {44, 4, 35, 18, 1, 35},         // through the gate from the cross road
                {92, 16, 36, 74, 0, 56},        // supply depot and fuel point
                {90, 3, 72, 84, 1, 64},         // the fuel point
                {49, 12, 40, 49, 0, 60},        // ammunition point
                {98, 9, 58, 113, 0, 66},        // aid station
        };
        String[] names3 = {"24helipads", "25airfield", "26shelter", "27stand", "28tower", "29runway",
                "31far_side", "32far_shelter", "33far_stand", "34cross_road", "35main_road",
                "36park", "37carport", "38park_gate",
                "41depot", "42fuel", "43ammo", "44medical"};
        for (int v = 0; v < views3.length; v++) {
            int[] w = views3[v];
            String n = "fob_" + names3[v];
            step(10, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                BlockPos c = de.modernarms.fob.FobManager.world(lvl, w[0], w[1], w[2]);
                BlockPos t = de.modernarms.fob.FobManager.world(lvl, w[3], w[4], w[5]);
                look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
            }));
            step(90, mc -> shot(mc, n));
        }
        // the gates: the main gate standing open with the drop arm raised, then the arm lowered across the road
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos c = de.modernarms.fob.FobManager.world(lvl, 95, 4, 22), t = de.modernarms.fob.FobManager.world(lvl, 95, 1, 6);
            look(sp, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
        }));
        step(80, mc -> shot(mc, "fob_39gate_open"));
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            BlockPos post = de.modernarms.fob.FobManager.world(lvl, 99, 1, 11);
            var st = lvl.getBlockState(post);
            LOG.info("ecp post {}", st);
            if (st.getBlock() instanceof de.modernarms.fob.BoomBarrierBlock) de.modernarms.fob.BoomBarrierBlock.toggle(lvl, post, st);
        }));
        step(40, mc -> shot(mc, "fob_40arm_down"));
        // the terminal in the tower
        step(10, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            sp.setGameMode(GameType.SURVIVAL);
            BlockPos term = de.modernarms.fob.FobManager.world(lvl, 101, 0, 93);
            BlockPos stand = de.modernarms.fob.FobManager.world(lvl, 103, 0, 93);
            look(sp, stand.getX() + 0.5, stand.getY() + 1.6, stand.getZ() + 0.5, term.getX() + 0.5, term.getY() + 0.5, term.getZ() + 0.5);
            de.modernarms.fob.VehicleWorkshop.open(sp, term);
        }));
        step(5, mc -> mc.options.hideGui = false);
        step(40, mc -> shot(mc, "fob_30air_terminal"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void structureScenes() {
        structureScenes(new String[]{"mercenary_camp", "checkpoint", "bunker", "mercenary_base"});
    }

    private static void structureScenes(String[] names) {
        step(20, mc -> {
            mc.options.renderDistance().set(8);
            mc.options.hideGui = true;
            server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                lvl.setDayTime(6000);
                lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
                lvl.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, lvl.getServer());
                sp.setGameMode(GameType.SPECTATOR);
            });
        });
        for (String name : names) {
            int[] tries = {0};
            // locate (searching from a different spot each structure keeps the world varied), then fly there
            step(5, mc -> server(mc, sp -> {
                ServerLevel lvl = sp.serverLevel();
                var reg = lvl.registryAccess().registryOrThrow(Registries.STRUCTURE);
                var holder = reg.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, ModernArms.id(name)));
                var res = lvl.getChunkSource().getGenerator().findNearestMapStructure(lvl,
                        net.minecraft.core.HolderSet.direct(holder), sp.blockPosition(), 200, false);
                found[0] = null;
                if (res == null) {
                    LOG.error("structure {} not found", name);
                    return;
                }
                BlockPos p = res.getFirst();
                LOG.info("structure {} at {}", name, p);
                sp.teleportTo(lvl, p.getX(), 200, p.getZ(), 0f, 90f);
            }));
            for (int k = 0; k < 6; k++) {
                step(60, mc -> server(mc, sp -> {
                    if (found[0] != null) return;
                    ServerLevel lvl = sp.serverLevel();
                    var reg = lvl.registryAccess().registryOrThrow(Registries.STRUCTURE);
                    var st = reg.get(ModernArms.id(name));
                    for (var start : lvl.structureManager().startsForStructure(new net.minecraft.world.level.ChunkPos(sp.blockPosition()), s -> s == st)) {
                        found[0] = start.getPieces().get(0).getBoundingBox();
                    }
                    if (found[0] == null) {
                        // the start may sit in a neighbouring chunk
                        for (int dx = -1; dx <= 1 && found[0] == null; dx++)
                            for (int dz = -1; dz <= 1 && found[0] == null; dz++)
                                for (var start : lvl.structureManager().startsForStructure(
                                        new net.minecraft.world.level.ChunkPos(sp.blockPosition().offset(dx * 16, 0, dz * 16)), s -> s == st))
                                    found[0] = start.getPieces().get(0).getBoundingBox();
                    }
                    if (found[0] != null) LOG.info("structure {} box {}", name, found[0]);
                }));
            }
            double[][] views = {{-0.85, 0.65, -0.85}, {0.75, 0.3, 1.0}};
            for (int v = 0; v < views.length; v++) {
                double[] view = views[v];
                int vi = v;
                step(10, mc -> server(mc, sp -> {
                    var b = found[0];
                    if (b == null) return;
                    double cx = (b.minX() + b.maxX() + 1) / 2.0, cz = (b.minZ() + b.maxZ() + 1) / 2.0;
                    double ground = name.equals("bunker") ? b.minY() + 6 : b.minY() + 1;
                    double r = Math.max(b.getXSpan(), b.getZSpan());
                    double x = cx + view[0] * r, z = cz + view[2] * r, y = ground + view[1] * r;
                    look(sp, x, y, z, cx, ground + 1, cz);
                }));
                step(200, mc -> shot(mc, "struct_" + name + "_" + vi));
            }
            if (name.equals("mercenary_base")) baseExtraScenes();
            if (name.equals("bunker")) {
                // from the doorway between the two basement rooms (the template centre, so rotation does not matter)
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    float fy = yaw;
                    step(10, mc -> server(mc, sp -> {
                        var b = found[0];
                        if (b == null) return;
                        sp.teleportTo(sp.serverLevel(), b.minX() + 7.5, b.minY() + 1.1, b.minZ() + 7.5, fy, 12f);
                    }));
                    step(60, mc -> shot(mc, "struct_bunker_inside_" + (int) fy));
                }
            }
        }
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** The base woken up as a far-out (tier 3) base: heavier vehicles, the guns manned; then it falls. */
    private static void baseExtraScenes() {
        de.modernarms.base.BaseCommandBlockEntity[] core = {null};
        step(10, mc -> server(mc, sp -> {
            var b = found[0];
            if (b == null) return;
            ServerLevel lvl = sp.serverLevel();
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()))
                if (lvl.getBlockEntity(p) instanceof de.modernarms.base.BaseCommandBlockEntity be) core[0] = be;
            if (core[0] == null) {
                LOG.error("AUTOTEST base: no command post");
                return;
            }
            core[0].wake(lvl, 3);
            LOG.info("AUTOTEST base: woke at {} defenders {}", core[0].getBlockPos(), core[0].defenders(lvl).size());
            sp.setGameMode(GameType.CREATIVE);
        }));
        step(300, mc -> server(mc, sp -> {
            var b = found[0];
            if (b == null || core[0] == null) return;
            ServerLevel lvl = sp.serverLevel();
            int manned = 0;
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, net.minecraft.world.phys.AABB.of(b).inflate(4)))
                if (!v.getPassengers().isEmpty()) manned++;
            LOG.info("AUTOTEST base: manned guns {}", manned);
            double cx = (b.minX() + b.maxX() + 1) / 2.0, cz = (b.minZ() + b.maxZ() + 1) / 2.0;
            look(sp, cx + 26, b.minY() + 14, cz + 26, cx, b.minY() + 1, cz);
        }));
        step(80, mc -> shot(mc, "base_manned"));
        // the jeep patrol on its ring, and the helicopter the base sends for
        Vec3[] jeepAt = {null};
        step(10, mc -> server(mc, sp -> {
            if (core[0] == null) return;
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(core[0].getBlockPos()).inflate(60),
                    v -> v.getFirstPassenger() instanceof de.modernarms.entity.MercenaryEntity m && m.patrolling()))
                jeepAt[0] = v.position();
            LOG.info("AUTOTEST base: patrol at {}", jeepAt[0]);
            core[0].sendHelicopter(lvl);
        }));
        double[] track = {0};
        Vec3[] over = {null};
        Vec3[] lastAt = {null};
        for (int i = 0; i < 10; i++) {
            step(40, mc -> server(mc, sp -> {
                if (core[0] == null) return;
                for (var v : sp.serverLevel().getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(core[0].getBlockPos()).inflate(80),
                        v -> v.type == de.modernarms.vehicle.VehicleType.JEEP && v.getFirstPassenger() instanceof de.modernarms.entity.MercenaryEntity m && m.patrolling())) {
                    if (lastAt[0] != null) track[0] += v.position().distanceTo(lastAt[0]);
                    lastAt[0] = v.position();
                    Vec3 c = Vec3.atCenterOf(core[0].getBlockPos());
                    LOG.info("AUTOTEST base: patrol track {} angle {} r {}", (int) track[0],
                            (int) Math.toDegrees(Math.atan2(v.getZ() - c.z, v.getX() - c.x)), (int) Math.hypot(v.getX() - c.x, v.getZ() - c.z));
                }
            }));
        }
        step(10, mc -> server(mc, sp -> {
            if (core[0] == null) return;
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(core[0].getBlockPos()).inflate(150),
                    v -> v.getFirstPassenger() instanceof de.modernarms.entity.MercenaryEntity m && m.patrolling())) {
                LOG.info("AUTOTEST base: {} at {} moved {} water {} alt {}", v.type, v.position(), jeepAt[0] == null ? -1 : v.position().distanceTo(jeepAt[0]),
                        v.isInWater(),
                        v.getY() - lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, v.getBlockX(), v.getBlockZ()));
                if (v.type == de.modernarms.vehicle.VehicleType.JEEP) {
                    Vec3 f = de.modernarms.vehicle.VehicleEntity.forward(v.getYRot());
                    look(sp, v.getX() + f.x * 12 + f.z * 8, v.getY() + 9, v.getZ() + f.z * 12 - f.x * 8, v.getX(), v.getY() + 1, v.getZ());
                    over[0] = Vec3.atCenterOf(core[0].getBlockPos());
                }
            }
        }));
        step(10, mc -> shot(mc, "base_patrol"));
        step(10, mc -> server(mc, sp -> {
            if (over[0] != null) look(sp, over[0].x, over[0].y + 70, over[0].z + 0.5, over[0].x, over[0].y, over[0].z);
        }));
        step(40, mc -> shot(mc, "base_top"));
        step(10, mc -> server(mc, sp -> {
            if (core[0] == null) return;
            ServerLevel lvl = sp.serverLevel();
            for (var v : lvl.getEntitiesOfClass(de.modernarms.vehicle.VehicleEntity.class, new net.minecraft.world.phys.AABB(core[0].getBlockPos()).inflate(150),
                    v -> v.type == de.modernarms.vehicle.VehicleType.HELICOPTER)) {
                Vec3 f = de.modernarms.vehicle.VehicleEntity.forward(v.getYRot());
                look(sp, v.getX() + f.x * 18 + f.z * 8, v.getY() + 3, v.getZ() + f.z * 18 - f.x * 8, v.getX(), v.getY(), v.getZ());
            }
        }));
        step(10, mc -> shot(mc, "base_heli"));
        step(10, mc -> server(mc, sp -> {
            if (core[0] == null) return;
            ServerLevel lvl = sp.serverLevel();
            for (var m : lvl.getEntitiesOfClass(de.modernarms.entity.MercenaryEntity.class, new net.minecraft.world.phys.AABB(core[0].getBlockPos()).inflate(150))) m.kill();
            BlockPos c = core[0].getBlockPos();
            sp.setGameMode(GameType.SURVIVAL);
            sp.getAbilities().invulnerable = true;
            sp.teleportTo(lvl, c.getX() + 0.5, c.getY(), c.getZ() + 3.5, 180f, 30f);
        }));
        step(80, mc -> {
            mc.options.hideGui = false;
            server(mc, sp -> LOG.info("AUTOTEST base: captured {}", core[0] != null && core[0].captured()));
        });
        step(20, mc -> shot(mc, "base_captured"));
        step(5, mc -> mc.options.hideGui = true);
    }

    /** A flag point: neutral, half raised by the player (with the bar), the mercenaries' flag at the top. */
    private static void militaryMapScenes() {
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            sp.setGameMode(GameType.SURVIVAL);
            sp.getAbilities().invulnerable = true;
            // a hill (stone, grass on top), a pond and a road, so the map has something to show
            for (int x = -40; x <= 0; x++)
                for (int z = 10; z <= 50; z++) {
                    double d = Math.hypot(x + 20, z - 30);
                    int h = (int) Math.max(0, 22 - d);
                    for (int y = 0; y < h; y++)
                        lvl.setBlock(new BlockPos(x, -60 + y, z), y == h - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
                }
            for (int x = 10; x <= 34; x++)
                for (int z = -30; z <= -8; z++)
                    if (Math.hypot(x - 22, z + 19) < 11) {
                        lvl.setBlock(new BlockPos(x, -61, z), Blocks.WATER.defaultBlockState(), 2);
                        if (Math.hypot(x - 22, z + 19) < 6) lvl.setBlock(new BlockPos(x, -62, z), Blocks.WATER.defaultBlockState(), 2);
                    }
            for (int x = -60; x <= 60; x++)
                for (int z = -2; z <= 1; z++) lvl.setBlock(new BlockPos(x, -61, z), Blocks.GRAVEL.defaultBlockState(), 2);
            var st = de.modernarms.registry.ModBlocks.FLAG.get().defaultBlockState();
            BlockPos flag = new BlockPos(30, -60, 20);
            lvl.setBlock(flag, st, 3);
            de.modernarms.base.FlagBlock.raisePole(lvl, flag, st);
            if (lvl.getBlockEntity(flag) instanceof de.modernarms.base.FlagBlockEntity be) be.setOwner(de.modernarms.base.FlagBlockEntity.MERCENARIES);
            de.modernarms.map.MapIntel.note(lvl, flag, de.modernarms.map.MapMarker.Kind.FLAG_MERCENARIES);
            de.modernarms.map.MapIntel.note(lvl, new BlockPos(-70, -60, -60), de.modernarms.map.MapMarker.Kind.BASE);
            var s = de.modernarms.registry.ModEntities.SOLDIER.get().create(lvl);
            s.moveTo(4.5, -60, 6.5, 0f, 0f);
            s.setOwner(sp);
            s.setNoAi(true);
            lvl.addFreshEntity(s);
            var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
            m.moveTo(26.5, -60, 24.5, 0f, 0f);
            m.setNoAi(true);
            lvl.addFreshEntity(m);
            m.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING, 6000, 0, false, false, false));
            spawnVehicle(lvl, de.modernarms.vehicle.VehicleType.JEEP, 8.5, 12.5, 30f);
            sp.getInventory().setItem(8, new net.minecraft.world.item.ItemStack(de.modernarms.registry.ModItems.MILITARY_MAP.get()));
            sp.teleportTo(lvl, 0.5, -60, 2.5, 200f, 10f);
            de.modernarms.map.MapIntel.setTarget(sp, new BlockPos(-20, 0, 30));
        }));
        // the land arrives and is surveyed; then the map
        step(100, mc -> de.modernarms.client.map.MapClient.open());
        step(40, mc -> shot(mc, "map_open"));
        step(2, mc -> {
            if (mc.screen != null) mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, 1);
            if (mc.screen != null) mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, 1);
        });
        step(10, mc -> shot(mc, "map_zoom"));
        step(2, mc -> mc.setScreen(null));
        step(30, mc -> shot(mc, "map_hud"));
        step(10, mc -> {
            LOG.info("AUTOTEST map markers {}", de.modernarms.client.map.MapClient.markers());
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void flagScenes() {
        BlockPos at = new BlockPos(0, -60, 8);
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            sp.setGameMode(GameType.SPECTATOR);
            var st = de.modernarms.registry.ModBlocks.FLAG.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.EAST);
            lvl.setBlock(at, st, 3);
            de.modernarms.base.FlagBlock.raisePole(lvl, at, st);
            look(sp, -4.5, -57.5, 0.5, 2.5, -56.5, 8.5);
        }));
        step(30, mc -> mc.options.hideGui = true);
        step(10, mc -> shot(mc, "flag_neutral"));
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SURVIVAL);
            sp.getAbilities().invulnerable = true;
            look(sp, -4.5, -60, 2.5, 2.5, -56, 8.5);
            mc.options.hideGui = false;
        }));
        step(130, mc -> shot(mc, "flag_rising"));
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SPECTATOR);
            if (sp.serverLevel().getBlockEntity(at) instanceof de.modernarms.base.FlagBlockEntity be) {
                LOG.info("AUTOTEST flag: progress {} owner {}", be.progress(), be.owner());
                be.setOwner(de.modernarms.base.FlagBlockEntity.MERCENARIES);
            }
            look(sp, 9.5, -56.5, 1.5, 2.5, -56, 8.5);
            mc.options.hideGui = true;
        }));
        step(30, mc -> shot(mc, "flag_enemy"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void supplyScenes() {
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            sp.setGameMode(GameType.CREATIVE);
            sp.teleportTo(lvl, 0.5, -60, 0.5, 0f, -22f);
            var drop = de.modernarms.registry.ModEntities.SUPPLY_DROP.get().create(lvl);
            drop.moveTo(0.5, -50, 12.5, 0, 0);
            lvl.addFreshEntity(drop);
        }));
        step(30, mc -> mc.options.hideGui = true);
        step(5, mc -> shot(mc, "supply_falling"));
        step(80, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 0.5, -60, 0.5, 0f, -8f)));
        step(120, mc -> shot(mc, "supply_landed"));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void gearScenes() {
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            sp.setGameMode(GameType.SURVIVAL);
            sp.getAbilities().invulnerable = true;
            sp.teleportTo(lvl, 0.5, -60, 0.5, 0f, 10f);
            sp.getInventory().setItem(0, gun("m4a1"));
            sp.getInventory().setItem(1, new ItemStack(ModItems.BANDAGE.get(), 8));
            sp.getInventory().setItem(2, new ItemStack(ModItems.MEDKIT.get(), 2));
            sp.getInventory().setItem(3, new ItemStack(ModItems.BALLISTIC_PLATE.get(), 3));
            sp.getInventory().setItem(4, new ItemStack(ModItems.SANDBAGS.get(), 32));
            sp.getInventory().setItem(5, new ItemStack(ModItems.BARBED_WIRE.get(), 16));
            sp.getInventory().setItem(6, new ItemStack(ModItems.CLAYMORE.get(), 4));
            sp.getInventory().setItem(39, new ItemStack(ModItems.BALLISTIC_HELMET.get()));
            sp.getInventory().setItem(38, new ItemStack(ModItems.PLATE_CARRIER.get()));
            sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(de.modernarms.registry.ModGear.BLEEDING, 2000));
            var roles = de.modernarms.entity.MercenaryRole.values();
            for (int i = 0; i < roles.length; i++) {
                var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                m.moveTo(-4 + i * 2.0, -60, 4.5, 180f, 0f);
                m.setRole(roles[i]);
                m.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null);
                m.setYHeadRot(180f);
                m.setYBodyRot(180f);
                m.setNoAi(true);
                if (i == 0) {
                    m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BALLISTIC_HELMET.get()));
                    m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.PLATE_CARRIER.get()));
                }
                lvl.addFreshEntity(m);
            }
            for (int x = -6; x <= 6; x++) lvl.setBlockAndUpdate(new BlockPos(x, -60, 7), ModItems.SANDBAGS.get().getBlock().defaultBlockState());
            for (int x = -6; x <= 6; x++) lvl.setBlockAndUpdate(new BlockPos(x, -60, 6), de.modernarms.registry.ModBlocks.BARBED_WIRE.get().defaultBlockState());
            for (int x = -1; x <= 2; x += 3) lvl.setBlockAndUpdate(new BlockPos(x, -60, 2), de.modernarms.registry.ModBlocks.CLAYMORE.get().defaultBlockState()
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, x < 0 ? net.minecraft.core.Direction.NORTH : net.minecraft.core.Direction.EAST));
            for (int x = -1; x <= 2; x += 3) ((de.modernarms.block.ClaymoreBlockEntity) lvl.getBlockEntity(new BlockPos(x, -60, 2))).setOwner(sp.getUUID());
        }));
        step(40, mc -> mc.options.hideGui = false);
        step(20, mc -> shot(mc, "gear_mercs"));
        step(5, mc -> server(mc, sp -> {
            sp.getAbilities().flying = true;
            sp.teleportTo(sp.serverLevel(), 3.5, -56.5, -1.5, 25f, 38f);
        }));
        step(30, mc -> {
            shot(mc, "gear_defences");
            server(mc, sp -> LOG.info("claymores: {} / {}", sp.serverLevel().getBlockState(new BlockPos(-1, -60, 2)), sp.serverLevel().getBlockState(new BlockPos(2, -60, 2))));
        });
        step(5, mc -> server(mc, sp -> sp.teleportTo(sp.serverLevel(), 0.5, -60, 0.5, 0f, 10f)));
        step(5, mc -> mc.setScreen(new InventoryScreen(mc.player)));
        step(20, mc -> shot(mc, "gear_inventory"));
        step(5, mc -> mc.setScreen(null));
        step(5, mc -> select(mc, 2));
        step(5, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        step(30, mc -> shot(mc, "gear_player_front"));
        step(5, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    private static void buildSteps() {
        if (SCENE.equals("structures")) {
            structureScenes();
            return;
        }
        if (SCENE.equals("base")) {
            structureScenes(new String[]{"mercenary_base"});
            return;
        }
        if (SCENE.equals("gates")) {
            gateScenes();
            return;
        }
        if (SCENE.equals("east") || SCENE.equals("repair")) {
            eastScenes();
            return;
        }
        if (SCENE.startsWith("fob")) {
            fobScenes();
            return;
        }
        if (SCENE.equals("supply")) {
            supplyScenes();
            return;
        }
        if (SCENE.equals("flag")) {
            flagScenes();
            return;
        }
        if (SCENE.equals("gear2")) {
            kitScenes();
            return;
        }
        if (SCENE.equals("bases")) {
            baseVariantScenes();
            return;
        }
        if (SCENE.equals("defense")) {
            defenceScenes();
            return;
        }
        if (SCENE.equals("factory")) {
            factoryScenes();
            return;
        }
        if (SCENE.equals("silo")) {
            siloScenes();
            return;
        }
        if (SCENE.equals("showroom")) {
            showroomScenes();
            return;
        }
        if (SCENE.equals("outposts")) {
            outpostScenes();
            return;
        }
        if (SCENE.equals("missions")) {
            missionScenes();
            return;
        }
        if (SCENE.equals("polish")) {
            polishScenes();
            return;
        }
        if (SCENE.equals("depth")) {
            depthScenes();
            return;
        }
        if (SCENE.equals("field")) {
            fieldScenes();
            return;
        }
        if (SCENE.equals("ruins")) {
            ruinScenes();
            return;
        }
        if (SCENE.equals("viewers")) {
            viewerScenes();
            return;
        }
        if (SCENE.equals("nations")) {
            nationScenes();
            return;
        }
        if (SCENE.equals("nationfight")) {
            nationFightScenes();
            return;
        }
        if (SCENE.equals("helistand")) {
            heliStandScene();
            return;
        }
        if (SCENE.equals("nationvehicles")) {
            nationVehicleScenes();
            return;
        }
        if (SCENE.equals("flares")) {
            flareScenes();
            return;
        }
        if (SCENE.equals("de")) {
            germanScenes();
            return;
        }
        if (SCENE.equals("camo")) {
            camoScenes();
            return;
        }
        if (SCENE.equals("fronts")) {
            frontScenes();
            return;
        }
        if (SCENE.equals("bw")) {
            bundeswehrScenes();
            return;
        }
        if (SCENE.equals("stage3")) {
            gunScenes("stage3", new String[]{"mp5", "mp5sd", "m110"}, new int[]{0, 62, 70});
            step(10, mc -> {
                LOG.info("AUTOTEST DONE");
                mc.stop();
            });
            return;
        }
        if (SCENE.equals("stage2")) {
            stage2Scenes();
            return;
        }
        if (SCENE.equals("early")) {
            earlyScenes();
            return;
        }
        if (SCENE.equals("emplacements")) {
            emplacementScenes();
            return;
        }
        if (SCENE.equals("gear")) {
            gearScenes();
            return;
        }
        if (SCENE.equals("terrain")) {
            terrainScenes();
            return;
        }
        if (SCENE.equals("mapview")) {
            mapScenes();
            return;
        }
        if (SCENE.equals("crew")) {
            crewScenes();
            return;
        }
        if (SCENE.equals("soldiers")) {
            soldierScenes();
            return;
        }
        if (SCENE.equals("explosions")) {
            explosionScenes();
            return;
        }
        if (SCENE.equals("drivers")) {
            driverScenes();
            return;
        }
        if (SCENE.equals("artyview")) {
            artyViewScenes();
            return;
        }
        if (SCENE.equals("sights")) {
            sightScenes();
            return;
        }
        if (SCENE.equals("reload")) {
            reloadScenes();
            return;
        }
        if (SCENE.equals("cockpits")) {
            cockpitScenes();
            return;
        }
        if (SCENE.equals("sizes")) {
            sizeScenes();
            return;
        }
        if (SCENE.equals("povs")) {
            povScenes();
            return;
        }
        if (SCENE.equals("gunship")) {
            gunshipScenes();
            return;
        }
        if (SCENE.equals("jets2")) {
            jetScenes2();
            return;
        }
        if (SCENE.equals("jets")) {
            jetScenes();
            return;
        }
        if (SCENE.equals("drone")) {
            droneScenes();
            return;
        }
        if (SCENE.equals("dronefar")) {
            droneFarScenes();
            return;
        }
        if (SCENE.equals("milmap")) {
            militaryMapScenes();
            return;
        }
        if (SCENE.equals("missile")) {
            missileScenes();
            return;
        }
        if (SCENE.equals("fpv")) {
            fpvScenes();
            return;
        }
        if (SCENE.equals("crate")) {
            crateScenes();
            return;
        }
        if (SCENE.equals("smoke")) {
            smokeScenes();
            return;
        }
        if (SCENE.equals("transportheli")) {
            transportHeliScenes();
            return;
        }
        if (SCENE.equals("soldierai")) {
            soldierAiScenes();
            return;
        }
        if (SCENE.startsWith("gallery")) {
            galleryScenes(SCENE.length() > 8 ? SCENE.substring(8) : "");
            return;
        }
        if (SCENE.equals("config")) {
            configScenes();
            return;
        }
        if (SCENE.equals("settings")) {
            settingsScenes();
            return;
        }
        if (SCENE.equals("parachute")) {
            parachuteScenes();
            return;
        }
        if (SCENE.equals("explosives")) {
            explosivesScenes();
            return;
        }
        if (SCENE.equals("supplytruck")) {
            supplyTruckScenes();
            return;
        }
        if (SCENE.equals("battle")) {
            battleScenes();
            return;
        }
        if (SCENE.equals("crouch")) {
            crouchScenes();
            return;
        }
        if (SCENE.equals("infantry")) {
            infantryScenes();
            return;
        }
        if (SCENE.equals("atmosphere")) {
            atmosphereScenes();
            return;
        }
        if (SCENE.equals("manual")) {
            manualScenes();
            return;
        }
        if (SCENE.equals("roles")) {
            roleScenes();
            return;
        }
        if (SCENE.equals("osprey")) {
            ospreyScenes();
            return;
        }
        if (SCENE.equals("littlebird")) {
            littleBirdScenes();
            return;
        }
        if (SCENE.equals("m32")) {
            m32Scenes();
            return;
        }
        if (SCENE.equals("boats")) {
            boatScenes();
            return;
        }
        if (SCENE.equals("groundvehicles2")) {
            groundVehicleScenes2();
            return;
        }
        if (SCENE.equals("groundvehicles")) {
            groundVehicleScenes();
            return;
        }
        if (SCENE.equals("abilities")) {
            abilityScenes();
            return;
        }
        if (SCENE.equals("artillery")) {
            artilleryScenes();
            return;
        }
        if (SCENE.equals("helicopter")) {
            helicopterScenes();
            return;
        }
        if (SCENE.equals("launchers")) {
            launcherScenes();
            return;
        }
        if (SCENE.equals("vehicles")) {
            vehicleScenes();
            return;
        }
        if (SCENE.equals("armor")) {
            armorScenes();
            return;
        }
        String[] hotbar = {"ak47", "m4a1", "glock_17", "mp5", "remington_870", "m24", "barrett_m82", "m249", "p90"};
        step(20, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            lvl.setDayTime(6000);
            lvl.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, lvl.getServer());
            lvl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, lvl.getServer());
            sp.setGameMode(GameType.CREATIVE);
            sp.teleportTo(lvl, 0.5, -60, 0.5, 0f, 0f);
            for (int i = 0; i < hotbar.length; i++) sp.getInventory().setItem(i, gun(hotbar[i]));
            String[] rest = {"m1911", "desert_eagle", "uzi", "aug", "benelli_m4", "svd", "pkm"};
            for (int i = 0; i < rest.length; i++) sp.getInventory().setItem(9 + i, gun(rest[i]));
            int s = 18;
            for (var a : ModItems.AMMO.values()) sp.getInventory().setItem(s++, new ItemStack(a.get(), 64));
            for (var a : ModItems.ATTACHMENTS.values()) if (s < 36) sp.getInventory().setItem(s++, new ItemStack(a.get()));
            // a zombie holding an AK, seen from the side, to check the third person pose
            Mob holder = EntityType.ZOMBIE.create(lvl);
            holder.moveTo(2.5, -60, 5.5, 90f, 0f);
            holder.setYHeadRot(90f);
            holder.setYBodyRot(90f);
            holder.setNoAi(true);
            holder.setInvulnerable(true);
            holder.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            holder.setItemSlot(EquipmentSlot.MAINHAND, gun("ak47"));
            lvl.addFreshEntity(holder);
            // backdrop: wall and targets
            for (int x = -12; x <= 12; x++)
                for (int y = -60; y <= -50; y++)
                    lvl.setBlockAndUpdate(new BlockPos(x, y, 26), (x + y) % 5 == 0 ? Blocks.GLASS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
            for (int i = 0; i < 4; i++) {
                Mob z = EntityType.HUSK.create(lvl);
                z.moveTo(i == 3 ? -6.5 : -3 + i * 3 + 0.5, -60, i == 3 ? 22.5 : 14.5, 180f, 0f);
                z.setNoAi(true);
                z.setPersistenceRequired();
                if (i == 2) {
                    z.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                    z.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                    z.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
                    z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                    z.setCustomName(net.minecraft.network.chat.Component.literal("Diamond"));
                }
                lvl.addFreshEntity(z);
            }
        }));
        step(40, mc -> {
            mc.options.hideGui = false;
            mc.player.setXRot(4f);
            mc.player.setYRot(0f);
        });
        armScenes();
        if (ARMS) {
            step(10, mc -> {
                LOG.info("AUTOTEST DONE");
                mc.stop();
            });
            return;
        }
        for (int i = 0; i < hotbar.length; i++) {
            final int slot = i;
            final String id = hotbar[i];
            if (!ONLY.isEmpty() && !ONLY.contains(id)) continue;
            step(5, mc -> select(mc, slot));
            step(25, mc -> shot(mc, "hip_" + id));
            step(2, mc -> key(mc.options.keyUse, true));
            step(25, mc -> shot(mc, "ads_" + id));
            step(2, mc -> key(mc.options.keyUse, false));
        }
        // third person
        step(10, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            select(mc, 0);
        });
        step(20, mc -> shot(mc, "tp_front_ak47"));
        step(5, mc -> select(mc, 6));
        step(20, mc -> shot(mc, "tp_front_barrett"));
        step(5, mc -> select(mc, 2));
        step(20, mc -> shot(mc, "tp_front_glock"));
        step(5, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            select(mc, 0);
        });
        step(20, mc -> shot(mc, "tp_back_ak47"));
        step(5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setYRot(0f);
            mc.player.setXRot(20f);
        });
        step(15, mc -> shot(mc, "tp_side_zombie"));
        step(2, mc -> mc.player.setXRot(4f));
        step(5, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        // attachments
        step(5, mc -> server(mc, sp -> {
            sp.getInventory().setItem(0, gun("ak47", AttachmentType.RED_DOT, AttachmentType.SUPPRESSOR, AttachmentType.GRIP, AttachmentType.EXTENDED_MAG));
            sp.getInventory().setItem(1, gun("m4a1", AttachmentType.ACOG, AttachmentType.GRIP));
        }));
        step(5, mc -> select(mc, 0));
        step(20, mc -> shot(mc, "att_hip_ak47"));
        step(2, mc -> key(mc.options.keyUse, true));
        step(25, mc -> shot(mc, "att_ads_ak47"));
        step(2, mc -> key(mc.options.keyUse, false));
        step(5, mc -> select(mc, 1));
        step(20, mc -> shot(mc, "att_hip_m4"));
        step(2, mc -> key(mc.options.keyUse, true));
        step(25, mc -> shot(mc, "att_ads_m4"));
        step(2, mc -> key(mc.options.keyUse, false));
        step(5, mc -> select(mc, 5));
        step(2, mc -> key(mc.options.keyUse, true));
        step(25, mc -> shot(mc, "ads_scope_m24"));
        step(2, mc -> key(mc.options.keyUse, false));
        // firing test against the zombies (survival so ammo is consumed)
        step(5, mc -> server(mc, sp -> {
            sp.setGameMode(GameType.SURVIVAL);
            sp.getInventory().setItem(3, gun("mp5"));
            sp.serverLevel().getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(40))
                    .forEach(m -> LOG.info("before: {} hp={} armor={} at z={}", m.getName().getString(), m.getHealth(), m.getArmorValue(), m.getZ()));
        }));
        step(5, mc -> {
            select(mc, 3);
            mc.player.setYRot(0f);
            mc.player.setXRot(3.5f);
        });
        step(10, mc -> key(mc.options.keyAttack, true));
        step(6, mc -> shot(mc, "firing_mp5"));
        step(10, mc -> key(mc.options.keyAttack, false));
        step(30, mc -> server(mc, sp -> {
            ItemStack s = sp.getInventory().getItem(3);
            LOG.info("mp5 ammo after burst: {}", GunHelper.data(s).ammo());
            sp.serverLevel().getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(40))
                    .forEach(m -> LOG.info("after: {} hp={} alive={}", m.getName().getString(), m.getHealth(), m.isAlive()));
        }));
        // reload test
        step(5, mc -> {
            KeyMapping.click(InputConstants.getKey("key.keyboard.r"));
            de.modernarms.client.ModKeys.RELOAD.setDown(true);
        });
        step(2, mc -> de.modernarms.client.ModKeys.RELOAD.setDown(false));
        step(25, mc -> shot(mc, "reloading_mp5"));
        step(60, mc -> server(mc, sp -> LOG.info("mp5 ammo after reload: {} reserve9mm={}",
                GunHelper.data(sp.getInventory().getItem(3)).ammo(),
                sp.getInventory().countItem(ModItems.AMMO.get(de.modernarms.gun.Caliber.C9X19).get()))));
        // sniper headshot / armour test
        step(5, mc -> {
            select(mc, 6);
            mc.player.setYRot(0f);
            mc.player.setXRot(0f);
        });
        step(5, mc -> key(mc.options.keyAttack, true));
        step(3, mc -> key(mc.options.keyAttack, false));
        step(30, mc -> server(mc, sp -> sp.serverLevel().getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(40))
                .forEach(m -> LOG.info("after barrett: {} hp={} alive={}", m.getName().getString(), m.getHealth(), m.isAlive()))));
        // M4 against the diamond-armoured husk (armour penetration test)
        step(5, mc -> {
            select(mc, 1);
            mc.player.setYRot(-12.09f);
            mc.player.setXRot(2.5f);
        });
        step(5, mc -> key(mc.options.keyAttack, true));
        step(4, mc -> key(mc.options.keyAttack, false));
        step(30, mc -> server(mc, sp -> sp.serverLevel().getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(40))
                .forEach(m -> LOG.info("after m4 vs armour: {} hp={} alive={} m4 ammo={}", m.getName().getString(), m.getHealth(), m.isAlive(),
                        GunHelper.data(sp.getInventory().getItem(1)).ammo()))));
        // bullet holes and sparks on iron, stone bricks and planks
        step(5, mc -> server(mc, sp -> {
            ServerLevel lvl = sp.serverLevel();
            for (int y = -59; y <= -57; y++) {
                lvl.setBlockAndUpdate(new BlockPos(-1, y, 26), Blocks.IRON_BLOCK.defaultBlockState());
                lvl.setBlockAndUpdate(new BlockPos(0, y, 26), Blocks.STONE_BRICKS.defaultBlockState());
                lvl.setBlockAndUpdate(new BlockPos(1, y, 26), Blocks.OAK_PLANKS.defaultBlockState());
            }
            sp.getServer().getAllLevels().forEach(l -> l.getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(60),
                    m -> m.getType() == EntityType.HUSK).forEach(Mob::discard));
            sp.setGameMode(GameType.CREATIVE);
            sp.teleportTo(lvl, 0.5, -60, 21.5, 0f, 0f);
        }));
        for (float yaw : new float[]{10.3f, 0f, -10.3f}) {
            step(8, mc -> {
                select(mc, 1);
                mc.player.setYRot(yaw);
                mc.player.setXRot(-12f);
            });
            for (int i = 0; i < 3; i++) {
                step(4, mc -> key(mc.options.keyAttack, true));
                step(2, mc -> key(mc.options.keyAttack, false));
            }
        }
        step(4, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(-12f);
            select(mc, 8);
        });
        step(4, mc -> key(mc.options.keyAttack, true));
        step(1, mc -> shot(mc, "impact_sparks"));
        step(2, mc -> key(mc.options.keyAttack, false));
        step(30, mc -> shot(mc, "bullet_holes"));
        // tracer burst from the M249, seen from behind and to the side
        step(5, mc -> server(mc, sp -> {
            ItemStack m249 = sp.getInventory().getItem(7);
            GunHelper.setData(m249, GunHelper.data(m249).withAmmoKind(de.modernarms.gun.AmmoKind.TRACER));
            sp.teleportTo(sp.serverLevel(), 0.5, -60, -10.5, 0f, 0f);
        }));
        step(5, mc -> {
            select(mc, 7);
            mc.player.setYRot(40f);
            mc.player.setXRot(-6f);
        });
        step(5, mc -> key(mc.options.keyAttack, true));
        step(10, mc -> shot(mc, "tracers"));
        step(3, mc -> key(mc.options.keyAttack, false));
        step(1, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(2, mc -> key(mc.options.keyAttack, true));
        step(6, mc -> shot(mc, "tracers_tp"));
        step(3, mc -> key(mc.options.keyAttack, false));
        step(1, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        // new attachments: M4 with variable scope + laser + bipod, AK with flashlight at night
        step(5, mc -> server(mc, sp -> {
            ItemStack m4 = sp.getInventory().getItem(1);
            GunData d = GunHelper.data(m4).withoutAttachments()
                    .withAttachment(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE)
                    .withAttachment(de.modernarms.attachment.AttachmentType.LASER)
                    .withAttachment(de.modernarms.attachment.AttachmentType.BIPOD);
            GunHelper.setData(m4, d);
            ItemStack ak = sp.getInventory().getItem(0);
            GunHelper.setData(ak, GunHelper.data(ak).withoutAttachments().withAttachment(de.modernarms.attachment.AttachmentType.FLASHLIGHT));
            sp.teleportTo(sp.serverLevel(), 0.5, -60, 14.5, 0f, 0f);
        }));
        step(5, mc -> {
            select(mc, 1);
            mc.player.setYRot(0f);
            mc.player.setXRot(4f);
        });
        step(20, mc -> shot(mc, "laser_hip"));
        step(2, mc -> {
            de.modernarms.client.ClientGunState.variableZoom = 8f;
            key(mc.options.keyUse, true);
        });
        step(25, mc -> shot(mc, "variable_scope_8x"));
        step(2, mc -> de.modernarms.client.ClientGunState.variableZoom = 2f);
        step(10, mc -> shot(mc, "variable_scope_2x"));
        step(2, mc -> key(mc.options.keyUse, false));
        step(2, mc -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        });
        step(15, mc -> shot(mc, "tp_m4_attachments"));
        step(2, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step(5, mc -> server(mc, sp -> sp.serverLevel().setDayTime(18000)));
        step(5, mc -> {
            select(mc, 0);
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(30, mc -> {
            server(mc, sp -> {
                int n = 0;
                for (net.minecraft.core.BlockPos bp : net.minecraft.core.BlockPos.betweenClosed(sp.blockPosition().offset(-3, -3, -3), sp.blockPosition().offset(3, 3, 30))) {
                    if (sp.serverLevel().getBlockState(bp).is(net.minecraft.world.level.block.Blocks.LIGHT)) {
                        LOG.info("autotest flashlight block at {} {}", bp, sp.serverLevel().getBlockState(bp));
                        n++;
                    }
                }
                LOG.info("autotest flashlight blocks: {} held={} data={}", n, sp.getMainHandItem(), GunHelper.data(sp.getMainHandItem()).attachments());
            });
            shot(mc, "flashlight_night");
        });
        step(5, mc -> server(mc, sp -> de.modernarms.gun.FlashlightHandler.toggle(sp)));
        step(15, mc -> shot(mc, "flashlight_off_night"));
        step(5, mc -> server(mc, sp -> {
            de.modernarms.gun.FlashlightHandler.toggle(sp);
            sp.serverLevel().setDayTime(6000);
            net.minecraft.core.BlockPos tp = new net.minecraft.core.BlockPos(1, -60, 17);
            sp.serverLevel().setBlock(tp, de.modernarms.registry.ModBlocks.GUNSMITH_TABLE.get().defaultBlockState()
                    .setValue(de.modernarms.block.GunsmithTableBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
            sp.teleportTo(sp.serverLevel(), 0.2, -60, 14.6, -25f, 30f);
        }));
        step(5, mc -> {
            select(mc, 8);
            mc.player.setYRot(-25f);
            mc.player.setXRot(30f);
        });
        step(25, mc -> shot(mc, "gunsmith_block"));
        step(2, mc -> server(mc, sp -> {
            net.minecraft.core.BlockPos tp = new net.minecraft.core.BlockPos(1, -60, 17);
            var st = sp.serverLevel().getBlockState(tp);
            sp.openMenu(st.getMenuProvider(sp.serverLevel(), tp));
            ItemStack gun = sp.getInventory().getItem(1).copy();
            GunHelper.setData(gun, GunHelper.data(gun).withoutAttachments()
                    .withAttachment(de.modernarms.attachment.AttachmentType.ACOG)
                    .withAttachment(de.modernarms.attachment.AttachmentType.SUPPRESSOR)
                    .withAttachment(de.modernarms.attachment.AttachmentType.GRIP));
            sp.containerMenu.getSlot(0).set(gun);
            sp.getInventory().setItem(20, new ItemStack(de.modernarms.registry.ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.LASER).get()));
            sp.getInventory().setItem(21, new ItemStack(de.modernarms.registry.ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.EXTENDED_MAG).get()));
            sp.containerMenu.broadcastChanges();
        }));
        step(15, mc -> shot(mc, "gunsmith_gui"));
        step(2, mc -> server(mc, sp -> sp.containerMenu.getSlot(0).set(ItemStack.EMPTY)));
        step(10, mc -> shot(mc, "gunsmith_gui_empty"));
        step(2, mc -> server(mc, sp -> sp.closeContainer()));
        step(5, mc -> {});
        // grenades: real throw via the use key
        step(5, mc -> server(mc, sp -> {
            sp.getInventory().setItem(7, new ItemStack(de.modernarms.registry.ModItems.FRAG_GRENADE.get(), 4));
            sp.getInventory().setItem(6, new ItemStack(de.modernarms.registry.ModItems.FLASHBANG.get(), 4));
            sp.teleportTo(sp.serverLevel(), 0.5, -60, 10.5, 180f, -10f);
            for (net.minecraft.world.entity.Mob m : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, sp.getBoundingBox().inflate(40))) m.discard();
            var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(sp.serverLevel());
            z.moveTo(1.5, -60, -2.5, 0f, 0f);
            z.setNoAi(true);
            z.setPersistenceRequired();
            sp.serverLevel().addFreshEntity(z);
        }));
        step(5, mc -> {
            select(mc, 7);
            mc.player.setYRot(180f);
            mc.player.setXRot(-10f);
        });
        step(2, mc -> key(mc.options.keyUse, true));
        step(6, mc -> shot(mc, "grenade_cooking"));
        step(6, mc -> key(mc.options.keyUse, false));
        step(4, mc -> shot(mc, "grenade_flight"));
        step(30, mc -> shot(mc, "grenade_landed"));
        step(36, mc -> shot(mc, "grenade_explosion"));
        step(20, mc -> {
            server(mc, sp -> LOG.info("autotest zombie after frag: {}", sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class,
                    sp.getBoundingBox().inflate(40)).stream().map(zz -> zz.getHealth()).toList()));
            shot(mc, "grenade_after");
            select(mc, 6);
        });
        step(5, mc -> {
            key(mc.options.keyShift, true);   // underhand roll: lands close
            key(mc.options.keyUse, true);
        });
        step(10, mc -> {
            key(mc.options.keyUse, false);
            mc.player.setXRot(20f);
        });
        step(3, mc -> key(mc.options.keyShift, false));
        step(29, mc -> shot(mc, "flashbang"));
        step(20, mc -> shot(mc, "flashbang_fade"));
        step(60, mc -> {});
        // mercenaries
        step(5, mc -> server(mc, sp -> {
            var lvl = sp.serverLevel();
            for (net.minecraft.world.entity.Mob m : lvl.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, sp.getBoundingBox().inflate(60))) m.discard();
            sp.teleportTo(lvl, 0.5, -60, 10.5, 90f, 5f);
            var golem = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(lvl);
            golem.moveTo(-14.5, -60, 10.5, -90f, 0f);
            golem.setNoAi(true);
            lvl.addFreshEntity(golem);
            String[] guns = {"ak47", "mp5", "remington_870"};
            for (int i = 0; i < 3; i++) {
                var m = de.modernarms.registry.ModEntities.MERCENARY.get().create(lvl);
                m.moveTo(-1.5 - i * 1.5, -60, 6.5 + i * 3.5, 90f, 0f);
                m.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(m.blockPosition()), net.minecraft.world.entity.MobSpawnType.COMMAND, null);
                m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, de.modernarms.registry.ModItems.GUNS.get(guns[i]).get().createFull());
                m.setGrenades(0);
                m.setPersistenceRequired();
                lvl.addFreshEntity(m);
                m.setTarget(golem);
            }
        }));
        step(5, mc -> {
            select(mc, 0);
            mc.player.setYRot(90f);
            mc.player.setXRot(5f);
        });
        step(40, mc -> shot(mc, "mercenaries"));
        step(40, mc -> shot(mc, "mercenaries_fight"));
        step(5, mc -> server(mc, sp -> {
            sp.teleportTo(sp.serverLevel(), -3.0, -60, 1.5, 0f, 10f);
        }));
        step(5, mc -> {
            mc.player.setYRot(0f);
            mc.player.setXRot(10f);
        });
        step(20, mc -> shot(mc, "mercenary_close"));
        step(5, mc -> server(mc, sp -> {
            for (net.minecraft.world.entity.Mob m : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, sp.getBoundingBox().inflate(60))) m.discard();
        }));
        // inventory screen
        step(5, mc -> mc.setScreen(new InventoryScreen(mc.player)));
        step(15, mc -> shot(mc, "inventory"));
        step(5, mc -> mc.setScreen(null));
        step(10, mc -> {
            LOG.info("AUTOTEST DONE");
            mc.stop();
        });
    }

    /** Chunks the client has received and dropped (for the load measurements). */
    private static int clientChunkLoads, clientChunkUnloads;

    /** Server: chunk sends in the current window, by chunk. */
    private static final java.util.Map<Long, Integer> SENT = new java.util.concurrent.ConcurrentHashMap<>();

    @SubscribeEvent
    public static void chunkSent(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent e) {
        SENT.merge(e.getPos().toLong(), 1, Integer::sum);
    }

    @SubscribeEvent
    public static void chunkLoad(net.neoforged.neoforge.event.level.ChunkEvent.Load e) {
        if (e.getLevel().isClientSide()) clientChunkLoads++;
    }

    @SubscribeEvent
    public static void chunkUnload(net.neoforged.neoforge.event.level.ChunkEvent.Unload e) {
        if (e.getLevel().isClientSide()) clientChunkUnloads++;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (!worldCreated && mc.screen instanceof TitleScreen) {
            worldCreated = true;
            String name = "matest" + System.currentTimeMillis();
            LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.EASY, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(NORMAL_WORLD ? 20261205L : 1234L, NORMAL_WORLD, false),
                    ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(NORMAL_WORLD ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions(),
                    mc.screen);
            return;
        }
        if (mc.player == null || mc.level == null) return;
        if (steps.isEmpty()) buildSteps();
        inWorldTicks++;
        if (inWorldTicks < 40 || stepIndex >= steps.size()) return;
        if (wait > 0) {
            wait--;
            return;
        }
        Step s = steps.get(stepIndex++);
        try {
            s.action().accept(mc);
        } catch (Exception ex) {
            LOG.error("autotest step {} failed", stepIndex, ex);
        }
        wait = stepIndex < steps.size() ? steps.get(stepIndex).delay() : 0;
    }

    private DevAutoTest() {}
}
