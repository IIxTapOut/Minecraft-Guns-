package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleWeapon;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * What the buildings of the base do for what stands in them, every two seconds: the bays of the motor pool repair,
 * the fuel point fills tanks, the ammunition point re-arms, the helipads and the airfield do all three for the
 * aircraft on them (a forward arming and refuelling point), the aid station heals players and soldiers inside.
 * Free: the buildings are paid for. A vehicle must stand still to be served.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobServices {
    public static final int INTERVAL = 40;
    /** Per visit (two seconds): a share of the hull, of the tank, of each weapon's load. */
    public static final float REPAIR = 0.05f, FUEL = 0.1f, ARM = 0.15f;

    private FobServices() {}

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % INTERVAL != 0) return;
        for (ServerLevel level : e.getServer().getAllLevels()) {
            if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) continue;
            if (!FobManager.data(level).founded) continue;
            serve(level);
        }
    }

    /** One round of service: public for the tests. */
    public static void serve(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        var built = FobManager.stages(level);
        for (FobPlan.Service s : plan.services) {
            if (!built.contains(s.stage())) continue;
            for (int i = 0; i + 3 < s.area().length; i += 4) {
                AABB box = box(level, s.area()[i], s.area()[i + 1], s.area()[i + 2], s.area()[i + 3]);
                if (s.does().contains("heal")) heal(level, box);
                for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, box, x -> x.isAlive() && !x.hostile()))
                    service(v, s.does());
            }
        }
    }

    private static AABB box(ServerLevel level, int x0, int z0, int x1, int z1) {
        BlockPos a = FobManager.world(level, x0, -1, z0), b = FobManager.world(level, x1, 10, z1);
        return new AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1, b.getY(), Math.max(a.getZ(), b.getZ()) + 1);
    }

    private static void heal(ServerLevel level, AABB box) {
        heal(level, box, 1);
    }

    /** Players and soldiers in the box who are hurt get regeneration of this strength (0: the slower aid corner). */
    public static void heal(ServerLevel level, AABB box, int strength) {
        List<LivingEntity> in = new ArrayList<>(level.getEntitiesOfClass(Player.class, box, p -> !p.isSpectator()));
        in.addAll(level.getEntitiesOfClass(SoldierEntity.class, box));
        for (LivingEntity l : in) {
            if (l.getHealth() >= l.getMaxHealth()) continue;
            l.addEffect(new MobEffectInstance(MobEffects.REGENERATION, INTERVAL + 20, strength, true, false, true));
            if (l instanceof Player p)
                p.displayClientMessage(Component.translatable("message.modernarms.fob.service.heal").withStyle(ChatFormatting.GREEN), true);
        }
    }

    /** Serves a vehicle standing in a place: repair, fuel, arms - whichever the place does and it needs. */
    public static void service(VehicleEntity v, List<String> does) {
        if (v.measuredSpeed > 0.05) return;
        List<String> done = new ArrayList<>();
        if (does.contains("repair") && v.getHealth() < v.maxHealth()) {
            v.setHealth(v.getHealth() + v.maxHealth() * REPAIR);
            done.add("repair");
            if (v.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.getX(), v.getY() + v.type.height * 0.5, v.getZ(), 6,
                        v.type.width * 0.3, 0.3, v.type.width * 0.3, 0.1);
                sl.playSound(null, v.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.3f, 1.4f);
            }
        }
        boolean dry = false, noAmmo = false;
        if (does.contains("fuel") && !v.type.handheld && v.getFuel() < v.fuelCapacity() - 0.5f) {
            // out of the tank farm of the base
            float want = Math.min(v.fuelCapacity() * FUEL, v.fuelCapacity() - v.getFuel());
            float got = v.level() instanceof ServerLevel sl ? (float) FobFuel.take(sl, want) : want;
            if (got > 0) {
                v.setFuel(v.getFuel() + got);
                done.add("fuel");
                v.level().playSound(null, v.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.4f, 0.7f);
            } else {
                dry = true;
            }
        }
        if (does.contains("arm")) {
            boolean armed = false;
            ServerLevel sl = v.level() instanceof ServerLevel s ? s : null;
            for (VehicleWeapon w : v.weapons()) {
                if (w.recon() || w.capacity <= 0) continue;
                int have = v.getAmmo(w);
                if (have >= w.capacity) continue;
                int add = Math.min(w.capacity - have, Math.max(1, Math.round(w.capacity * ARM)));
                // out of the ammunition store of the base: a full load costs the weapon's load points
                if (sl != null && !FobAmmo.take(sl, add / (double) w.capacity * w.loadPoints())) {
                    noAmmo = true;
                    continue;
                }
                v.setAmmo(w, have + add);
                armed = true;
            }
            if ((v.hasSmoke() || v.hasFlares()) && v.smokeSalvos() < v.smokeCapacity()) {
                if (sl == null || FobAmmo.take(sl, 1)) {
                    v.addSmokeSalvo();
                    armed = true;
                } else {
                    noAmmo = true;
                }
            }
            if (armed) {
                done.add("arm");
                v.level().playSound(null, v.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.BLOCKS, 0.5f, 0.9f);
            }
        }
        if (done.isEmpty()) {
            if (dry || noAmmo) for (var pass : v.getPassengers())
                if (pass instanceof Player p) p.displayClientMessage(Component.translatable(dry ? "message.modernarms.fob.fuel.empty"
                        : "message.modernarms.fob.ammo.empty").withStyle(ChatFormatting.RED), true);
            return;
        }
        // tell whoever sits in it how far along it is
        Component what = Component.translatable("message.modernarms.fob.service." + String.join("_", done),
                Math.round(100 * v.getHealth() / v.maxHealth()), Math.round(100 * v.getFuel() / Math.max(1f, v.fuelCapacity())));
        for (var pass : v.getPassengers())
            if (pass instanceof Player p) p.displayClientMessage(what.copy().withStyle(ChatFormatting.AQUA), true);
    }
}
