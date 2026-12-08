package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.vehicle.JerryCanItem;
import de.modernarms.vehicle.RefineryBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The diesel of the base, kept in its tank farm. Every base starts with some; the generators burn it at night
 * ({@link FobLights}), the fuel points fill vehicles from it ({@link FobServices}) and the fuel pumps fill jerry cans.
 * It is refilled by pouring jerry cans into a pump or a generator, and - once the refinery stands - by the refinery:
 * its oil wells deliver crude day and night, and biomass put into its feed chests is cracked into more diesel on top.
 * The refinery's tank farm also holds far more. Switched off in the settings, nothing needs diesel.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobFuel {
    public static final int INTERVAL = 100;
    /** Litres a base starts with; what the tanks of the base hold, and the refinery's tank farm on top. */
    public static final double START = 600, TANKS = 1500, REFINERY_TANKS = 6000;
    /** Litres the oil wells deliver per interval (90 a minute); litres per unit of biomass; most units per interval. */
    public static final double CRUDE = 7.5, PER_BIOMASS = 1.5;
    public static final int FEED = 64;
    /** Litres that come in from home per interval while there is no refinery (only up to the start amount). */
    public static final double TRICKLE = 1.5;

    private FobFuel() {}

    /** Whether the base needs diesel at all (the setting). */
    public static boolean needed() {
        return Config.BASE_DIESEL.get();
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % INTERVAL != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded) return;
        refine(level);
    }

    /** One round of the refinery: crude from the wells, biomass from the feed chests, the flare burning. Public for the tests. */
    public static double refine(ServerLevel level) {
        FobPlan plan = FobPlan.get(level.getServer());
        if (!refinery(level)) {
            double room = Math.min(START, capacity(level)) - stock(level);
            if (room > 0) put(level, Math.min(room, TRICKLE));
            return 0;
        }
        double room = capacity(level) - stock(level);
        double made = 0;
        if (room > 0) {
            made += Math.min(room, CRUDE);
            int units = 0;
            for (int[] f : plan.fuelFeeds) {
                BlockPos at = FobManager.world(level, f[0], f[1], f[2]);
                if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof Container c)) continue;
                for (int i = 0; i < c.getContainerSize() && units < FEED && made + units * PER_BIOMASS < room; i++) {
                    ItemStack st = c.getItem(i);
                    int v = RefineryBlockEntity.biomassValue(st);
                    if (v <= 0) continue;
                    int n = Math.min(st.getCount(), Math.max(1, (FEED - units) / v));
                    st.shrink(n);
                    units += n * v;
                    c.setChanged();
                }
            }
            made += units * PER_BIOMASS;
            put(level, made);
        }
        // the flare stack burns off what is left over; the columns steam
        for (int[] f : plan.fuelFlares) {
            BlockPos at = FobManager.world(level, f[0], f[1], f[2]);
            if (!level.isLoaded(at)) continue;
            level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 12, 0.25, 0.4, 0.25, 0.02);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 1.6, at.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.01);
            if (level.random.nextInt(3) == 0) level.playSound(null, at, SoundEvents.BLAZE_BURN, SoundSource.BLOCKS, 1.2f, 0.5f);
        }
        return made;
    }

    /** Whether the refinery stands. */
    public static boolean refinery(ServerLevel level) {
        return FobManager.stages(level).contains(FobPlan.get(level.getServer()).fuelStage);
    }

    /** Litres in the tank farm (a base from before diesel is filled up to the start amount first). */
    public static double stock(ServerLevel level) {
        FobManager.Data d = FobManager.data(level);
        if (d.diesel < 0) {
            d.diesel = START;
            d.setDirty();
        }
        return d.diesel;
    }

    /** What the tank farm holds. */
    public static double capacity(ServerLevel level) {
        return TANKS + (refinery(level) ? REFINERY_TANKS : 0);
    }

    /** Takes up to this many litres out; returns how many it got (all of them when diesel is not needed). */
    public static double take(ServerLevel level, double litres) {
        if (!needed()) return litres;
        FobManager.Data d = FobManager.data(level);
        double got = Math.max(0, Math.min(litres, stock(level)));
        if (got > 0) {
            d.diesel -= got;
            d.setDirty();
        }
        return got;
    }

    /** Puts up to this many litres in; returns how many went in. */
    public static double put(ServerLevel level, double litres) {
        FobManager.Data d = FobManager.data(level);
        double in = Math.max(0, Math.min(litres, capacity(level) - stock(level)));
        if (in > 0) {
            d.diesel += in;
            d.dryTold = false;
            d.setDirty();
        }
        return in;
    }

    /** For tests: sets the stock. */
    public static void set(ServerLevel level, double litres) {
        FobManager.Data d = FobManager.data(level);
        d.diesel = litres;
        d.setDirty();
    }

    /** A jerry can at a pump: filled from the tank farm. */
    public static void fillCan(ServerLevel level, Player p, ItemStack can) {
        int room = JerryCanItem.CAPACITY - JerryCanItem.fuel(can);
        if (room <= 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.refinery.can_full"), true);
            return;
        }
        int n = (int) Math.floor(take(level, room));
        if (n <= 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.empty").withStyle(ChatFormatting.RED), true);
            return;
        }
        JerryCanItem.setFuel(can, JerryCanItem.fuel(can) + n);
        level.playSound(null, p.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.8f, 0.8f);
        p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.filled", n, JerryCanItem.fuel(can),
                JerryCanItem.CAPACITY, Math.round(stock(level))).withStyle(ChatFormatting.GOLD), true);
    }

    /** A jerry can poured into the tank farm (at a pump with sneak, or at a generator). */
    public static void pourCan(ServerLevel level, Player p, ItemStack can) {
        int have = JerryCanItem.fuel(can);
        if (have <= 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.can_empty"), true);
            return;
        }
        int n = (int) Math.floor(put(level, have));
        if (n <= 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.full"), true);
            return;
        }
        if (!p.getAbilities().instabuild) JerryCanItem.setFuel(can, have - n);
        level.playSound(null, p.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8f, 0.8f);
        p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.poured", n, Math.round(stock(level)),
                Math.round(capacity(level))).withStyle(ChatFormatting.GOLD), true);
    }

    /** What the tank farm holds now, and whether the refinery makes more. */
    public static void report(ServerLevel level, Player p) {
        if (!FobManager.data(level).founded) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.no_base"), true);
            return;
        }
        if (!needed()) {
            p.displayClientMessage(Component.translatable("message.modernarms.fob.fuel.off"), true);
            return;
        }
        p.displayClientMessage(Component.translatable(refinery(level) ? "message.modernarms.fob.fuel.status_refinery"
                : "message.modernarms.fob.fuel.status", Math.round(stock(level)), Math.round(capacity(level)))
                .withStyle(ChatFormatting.GOLD), true);
    }
}
