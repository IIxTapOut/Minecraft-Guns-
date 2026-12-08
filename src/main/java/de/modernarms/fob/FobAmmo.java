package de.modernarms.fob;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.logistics.AmmoCrateBlockEntity;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The ammunition of the base, counted in supply points (one point: two magazines, a grenade, a quarter of a vehicle
 * weapon's load). It is kept in the ammunition store: rearming vehicles at the ammunition points takes from it, and it
 * keeps the ammunition crates of the store (and of the factory) filled on its own. Until the factory stands, a little
 * comes in from home up to the start amount; the ammunition factory makes far more - over time, out of gunpowder and
 * metal (iron, copper, fired casings) put into its intake chests, burning some diesel for it - and stores it away by
 * itself. Switched off in the settings, rearming is free and the factory stands idle.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class FobAmmo {
    public static final int INTERVAL = 200;
    /** Points a base starts with; what the store holds; what the factory's own store adds. */
    public static final double START = 120, STORE = 300, FACTORY_STORE = 600;
    /** Points per set of one gunpowder and one metal; sets the factory works per round (10 s); diesel per point. */
    public static final int PER_SET = 4, SETS = 1;
    public static final double DIESEL_PER_POINT = 0.5;
    /** Points that come in from home per round while there is no factory (only up to the start amount). */
    public static final double TRICKLE = 0.5;

    /** What the factory did in its last round, for the situation table. */
    public enum State { NONE, RUNNING, NO_POWDER, NO_METAL, NO_DIESEL, FULL }

    private static final Map<String, List<int[]>> CRATES = new HashMap<>();

    private FobAmmo() {}

    /** Whether the base keeps count of its ammunition at all (the setting). */
    public static boolean needed() {
        return Config.BASE_AMMO.get();
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (e.getServer().getTickCount() % INTERVAL != 0) return;
        ServerLevel level = e.getServer().overworld();
        FobManager.Data d = FobManager.data(level);
        if (!d.founded || !needed()) return;
        produce(level);
        restock(level);
    }

    /** What the factory did in its last round. */
    public static State state(ServerLevel level) {
        int i = FobManager.data(level).factoryState;
        return State.values()[Math.max(0, Math.min(State.values().length - 1, i))];
    }

    /** Whether the factory stands. */
    public static boolean factory(ServerLevel level) {
        return FobManager.stages(level).contains(FobPlan.get(level.getServer()).factoryStage);
    }

    /** Points in the store (a base from before is filled up to the start amount first). */
    public static double stock(ServerLevel level) {
        FobManager.Data d = FobManager.data(level);
        if (d.ammo < 0) {
            d.ammo = START;
            d.setDirty();
        }
        return d.ammo;
    }

    /** What the store holds. */
    public static double capacity(ServerLevel level) {
        return STORE + (factory(level) ? FACTORY_STORE : 0);
    }

    /** Takes this many points if they are there (all or nothing); always true when ammunition is not counted. */
    public static boolean take(ServerLevel level, double points) {
        if (!needed()) return true;
        FobManager.Data d = FobManager.data(level);
        if (stock(level) + 1e-6 < points) return false;
        d.ammo = Math.max(0, d.ammo - points);
        d.setDirty();
        return true;
    }

    /** Puts up to this many points in; returns how many went in. */
    public static double put(ServerLevel level, double points) {
        FobManager.Data d = FobManager.data(level);
        double in = Math.max(0, Math.min(points, capacity(level) - stock(level)));
        if (in > 0) {
            d.ammo += in;
            d.setDirty();
        }
        return in;
    }

    /** For tests: sets the stock. */
    public static void set(ServerLevel level, double points) {
        FobManager.Data d = FobManager.data(level);
        d.ammo = points;
        d.setDirty();
    }

    /** Gunpowder an item is worth (0: none). */
    public static double powderValue(ItemStack st) {
        if (st.is(Items.GUNPOWDER)) return 1;
        if (st.is(Items.TNT)) return 5;
        return 0;
    }

    /** Metal an item is worth (0: none): ingots one, blocks nine, raw ore half, fired casings a quarter. */
    public static double metalValue(ItemStack st) {
        if (st.is(Items.IRON_INGOT) || st.is(Items.COPPER_INGOT)) return 1;
        if (st.is(Items.IRON_BLOCK) || st.is(Items.COPPER_BLOCK)) return 9;
        if (st.is(Items.RAW_IRON) || st.is(Items.RAW_COPPER)) return 0.5;
        if (st.is(Items.IRON_NUGGET)) return 1 / 9.0;
        for (var c : ModItems.CASINGS.values()) if (st.is(c.get())) return 0.25;
        return 0;
    }

    /** One round of the factory (and the trickle from home without it). Returns the points made. Public for the tests. */
    public static double produce(ServerLevel level) {
        FobManager.Data d = FobManager.data(level);
        if (!factory(level)) {
            double room = Math.min(START, capacity(level)) - stock(level);
            if (room > 0) put(level, Math.min(room, TRICKLE));
            return 0;
        }
        FobPlan plan = FobPlan.get(level.getServer());
        List<Container> feeds = new ArrayList<>();
        for (int[] f : plan.factoryFeeds) {
            BlockPos at = FobManager.world(level, f[0], f[1], f[2]);
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof Container c) feeds.add(c);
        }
        double made = 0;
        State state = State.RUNNING;
        for (int set = 0; set < SETS; set++) {
            if (capacity(level) - stock(level) < PER_SET) {
                state = State.FULL;
                break;
            }
            if (d.powder < 1) d.powder += draw(feeds, true);
            if (d.metal < 1) d.metal += draw(feeds, false);
            if (d.powder < 1) {
                state = State.NO_POWDER;
                break;
            }
            if (d.metal < 1) {
                state = State.NO_METAL;
                break;
            }
            double diesel = PER_SET * DIESEL_PER_POINT;
            if (FobFuel.needed() && FobFuel.stock(level) < diesel) {
                state = State.NO_DIESEL;
                break;
            }
            FobFuel.take(level, diesel);
            d.powder -= 1;
            d.metal -= 1;
            made += put(level, PER_SET);
        }
        if (d.factoryState != state.ordinal()) d.factoryState = state.ordinal();
        d.setDirty();
        if (made > 0) work(level, plan);
        return made;
    }

    /** Takes one item of gunpowder (or of metal) out of the intake chests; returns what it was worth. */
    private static double draw(List<Container> feeds, boolean powder) {
        for (Container c : feeds) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack st = c.getItem(i);
                double v = powder ? powderValue(st) : metalValue(st);
                if (v <= 0) continue;
                // small things (casings, nuggets) a handful at a time, so that one round makes a whole set
                int n = Math.min(st.getCount(), (int) Math.ceil(1 / v));
                st.shrink(n);
                c.setChanged();
                return n * v;
            }
        }
        return 0;
    }

    /** The factory at work: smoke from the chimney, the press. */
    private static void work(ServerLevel level, FobPlan plan) {
        if (plan.factoryStack != null) {
            BlockPos at = FobManager.world(level, plan.factoryStack[0], plan.factoryStack[1], plan.factoryStack[2]);
            if (level.isLoaded(at)) {
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.getX() + 1, at.getY() + 0.5, at.getZ() + 1, 4, 0.3, 0.2, 0.3, 0.01);
                level.playSound(null, at.below(12), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.6f, 0.6f);
                level.playSound(null, at.below(12), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.25f, 1.4f);
            }
        }
    }

    /** Where the ammunition crates of a building stand (plan x, y, z). */
    private static List<int[]> crates(ServerLevel level, String stage) {
        return CRATES.computeIfAbsent(stage, s -> {
            List<int[]> l = new ArrayList<>();
            FobPiece piece = FobPiece.get(level.getServer(), s);
            if (piece == null) return l;
            for (int b = 0; b < piece.blocks.length; b += 4) {
                BlockState st = piece.palette[piece.blocks[b + 3]];
                if (st.is(ModBlocks.AMMO_CRATE.get())) l.add(new int[]{piece.blocks[b], piece.blocks[b + 1], piece.blocks[b + 2]});
            }
            return l;
        });
    }

    /** The ammunition crates of the store and of the factory that stand. */
    public static List<AmmoCrateBlockEntity> storeCrates(ServerLevel level) {
        List<AmmoCrateBlockEntity> out = new ArrayList<>();
        FobPlan plan = FobPlan.get(level.getServer());
        for (String stage : List.of("ammo_1", plan.factoryStage)) {
            if (!FobManager.stages(level).contains(stage)) continue;
            for (int[] c : crates(level, stage)) {
                BlockPos at = FobManager.world(level, c[0], c[1], c[2]);
                if (level.isLoaded(at) && level.getBlockEntity(at) instanceof AmmoCrateBlockEntity be) out.add(be);
            }
        }
        return out;
    }

    /** Points lying in those crates. */
    public static int inCrates(ServerLevel level) {
        int n = 0;
        for (var c : storeCrates(level)) n += c.supplies();
        return n;
    }

    /** Fills the crates of the store and the factory up out of the stock. Returns the points put in. */
    public static int restock(ServerLevel level) {
        int moved = 0;
        for (var c : storeCrates(level)) {
            int want = AmmoCrateBlockEntity.MAX - c.supplies();
            int n = Math.min(want, (int) Math.floor(stock(level)));
            if (n <= 0) continue;
            if (!take(level, n)) continue;
            c.setSupplies(c.supplies() + n);
            moved += n;
        }
        return moved;
    }
}
