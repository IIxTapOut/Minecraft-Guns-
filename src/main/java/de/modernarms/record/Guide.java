package de.modernarms.record;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.entity.SoldierEntity;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.Outposts;
import de.modernarms.fob.RadioCalls;
import de.modernarms.gun.Caliber;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The beginner's guide: ten short goals, one after the other, that lead through the mod - a gun workbench, a first
 * gun, a mercenary, the base, a soldier, a building, the map, a vehicle, a mission, an outpost. Each pays a little;
 * the last earns the Basic Training decoration. The goal at hand is shown in a corner of the screen (hidden at will
 * in the record book); goals already met when the guide gets to them are ticked off at once.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Guide {
    private Guide() {}

    /** One goal: its key (texts guide.modernarms.ID / .hint), when it is met, what it pays. */
    public record Step(String id, Predicate<ServerPlayer> met, Function<ServerPlayer, List<ItemStack>> pay) {}

    public static final List<Step> STEPS = List.of(
            new Step("workbench", p -> advancement(p, "gunsmith_table") || p.getInventory().countItem(ModItems.GUNSMITH_TABLE.get()) > 0,
                    p -> List.of(new ItemStack(Items.IRON_INGOT, 8))),
            new Step("first_gun", p -> advancement(p, "first_gun"),
                    p -> List.of(new ItemStack(ModItems.AMMO.get(Caliber.C556).get(), 60), new ItemStack(ModItems.AMMO.get(Caliber.C9X19).get(), 30))),
            new Step("mercenary", p -> ServiceRecord.get(p, ServiceRecord.KILLS) > 0 || advancement(p, "mercenary"),
                    p -> List.of(new ItemStack(ModItems.BANDAGE.get(), 4), new ItemStack(Items.EMERALD, 4))),
            new Step("base", p -> FobManager.data(p.serverLevel()).founded(),
                    p -> List.of(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.IRON_INGOT, 16))),
            new Step("soldier", p -> !SoldierEntity.squad(p).isEmpty(), p -> List.of(new ItemStack(Items.EMERALD, 6))),
            new Step("building", p -> FobManager.buildings(p.serverLevel()) > 0, p -> List.of(new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.GLASS, 16))),
            new Step("map", p -> p.getInventory().countItem(ModItems.MILITARY_MAP.get()) > 0, p -> List.of(new ItemStack(ModItems.BINOCULARS.get()))),
            new Step("vehicle", p -> p.getVehicle() instanceof VehicleEntity || ServiceRecord.get(p, ServiceRecord.ROAD) + ServiceRecord.get(p, ServiceRecord.AIR) > 20,
                    p -> List.of(new ItemStack(Items.EMERALD, 4))),
            new Step("mission", p -> ServiceRecord.get(p, ServiceRecord.MISSIONS) > 0, p -> List.of(new ItemStack(Items.EMERALD, 8))),
            new Step("outpost", p -> Outposts.all(p.serverLevel()).stream().anyMatch(o -> o.owner == null || o.owner.equals(p.getUUID())),
                    p -> List.of(new ItemStack(Items.EMERALD, 10))));

    public static boolean advancement(ServerPlayer p, String id) {
        var adv = p.server.getAdvancements().get(ModernArms.id(id));
        return adv != null && p.getAdvancements().getOrStartProgress(adv).isDone();
    }

    static CompoundTag data(ServerPlayer p) {
        CompoundTag r = ServiceRecord.of(p);
        if (!r.contains("guide")) r.put("guide", new CompoundTag());
        return r.getCompound("guide");
    }

    public static int step(ServerPlayer p) {
        return data(p).getInt("step");
    }

    /** Ticks off what is met (one goal per look, so each gets its moment) and pays for it. */
    public static void check(ServerPlayer p) {
        if (!Config.GUIDE.get()) return;
        CompoundTag g = data(p);
        int s = g.getInt("step");
        if (s >= STEPS.size()) return;
        Step st = STEPS.get(s);
        if (!st.met().test(p)) return;
        for (ItemStack it : st.pay().apply(p)) if (!p.getInventory().add(it)) p.drop(it, false);
        g.putInt("step", s + 1);
        RadioCalls.say(p, Component.translatable("message.modernarms.guide.done", s + 1, STEPS.size(),
                Component.translatable("guide.modernarms." + st.id())), RadioCalls.Kind.GOOD);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.3f);
        if (s + 1 == STEPS.size()) {
            ServiceRecord.of(p).putInt("guide_done", 1);
            ServiceRecord.check(p);
        }
        sync(p);
    }

    public static void toggle(ServerPlayer p) {
        CompoundTag g = data(p);
        g.putBoolean("hidden", !g.getBoolean("hidden"));
        sync(p);
    }

    public static CompoundTag view(ServerPlayer p) {
        CompoundTag g = data(p).copy();
        g.putInt("total", STEPS.size());
        g.putBoolean("on", Config.GUIDE.get());
        if (g.getInt("step") < STEPS.size()) g.putString("id", STEPS.get(g.getInt("step")).id());
        return g;
    }

    public static void sync(ServerPlayer p) {
        de.modernarms.network.ModNetwork.sendTo(p, new RecordPayloads.GuideSync(view(p)));
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % 40 != 7) return;
        for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) if (!p.isSpectator()) check(p);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p);
    }
}
