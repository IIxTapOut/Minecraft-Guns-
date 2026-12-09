package de.modernarms.dealer;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.FobRadio;
import de.modernarms.fob.RadioCalls;
import de.modernarms.registry.ModEntities;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * When the arms dealer comes: every few days (config) he drives up to the main gate of the base, parks his truck
 * beside the road, the loudspeakers announce him and the radio tells everyone out in the land. He stays a day, then
 * he is gone again, truck and all. Each visit brings other wares.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class DealerVisits extends SavedData {
    private static final String NAME = "modernarms_dealer";
    public static final long DAY = 24000, STAY = 24000;
    /** Where he parks, in plan coordinates: outside the gate, beside the road. */
    public static final int PX = 103, PZ = -9;

    long next, until, visit;
    @Nullable UUID dealer, truck;

    public static DealerVisits get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(DealerVisits::new, DealerVisits::load, null), NAME);
    }

    public boolean here() {
        return dealer != null;
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 13) return;
        if (!Config.DEALER.get()) return;
        update(level, level.getGameTime());
    }

    static void update(ServerLevel level, long now) {
        DealerVisits d = get(level);
        if (d.here()) {
            if (now >= d.until) leave(level);
            return;
        }
        if (!FobManager.data(level).founded()) return;
        if (d.next == 0) {
            d.next = now + days(level) / 2;
            d.setDirty();
        }
        if (now >= d.next) arrive(level);
    }

    static long days(ServerLevel level) {
        return (long) (Config.DEALER_DAYS.get() * DAY * (0.75 + level.random.nextDouble() * 0.5));
    }

    /** He arrives now (also for tests and the scene). Returns him, or null without a base. */
    @Nullable
    public static ArmsDealerEntity arrive(ServerLevel level) {
        DealerVisits d = get(level);
        if (d.here()) leave(level);
        if (!FobManager.data(level).founded()) return null;
        long now = level.getGameTime();
        BlockPos plan = FobManager.world(level, PX, 0, PZ);
        level.getChunk(plan);
        BlockPos g = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, plan);
        d.visit++;
        d.until = now + STAY;
        d.next = now + STAY + days(level);
        // the truck, parked, its tank empty (he has the keys and the fuel)
        VehicleEntity v = ModEntities.VEHICLES.get(VehicleType.SUPPLY_TRUCK).get().create(level);
        if (v != null) {
            v.moveTo(g.getX() + 0.5, g.getY() + 0.1, g.getZ() + 3.5, 180f, 0f);
            v.initNew();
            v.setFuel(0f);
            v.setInvulnerable(true);
            v.addTag("dealer_truck");
            level.addFreshEntity(v);
            d.truck = v.getUUID();
        }
        ArmsDealerEntity a = ModEntities.ARMS_DEALER.get().create(level);
        if (a == null) return null;
        BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.offset(-2, 0, 0));
        a.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
        a.setVisit(d.visit);
        a.stayAt(at);
        level.addFreshEntity(a);
        d.dealer = a.getUUID();
        d.setDirty();
        FobRadio.announce(level, "dealer");
        for (ServerPlayer p : level.players())
            if (!de.modernarms.fob.FobPeace.inBase(level, p.blockPosition()))
                RadioCalls.say(p, Component.translatable("message.modernarms.dealer.arrived"), RadioCalls.Kind.INFO);
        return a;
    }

    /** He packs up and drives off. */
    public static void leave(ServerLevel level) {
        DealerVisits d = get(level);
        for (UUID id : new UUID[]{d.dealer, d.truck}) {
            if (id == null) continue;
            Entity e = level.getEntity(id);
            if (e != null) {
                e.ejectPassengers();
                e.discard();
            }
        }
        boolean was = d.dealer != null;
        d.dealer = null;
        d.truck = null;
        d.setDirty();
        if (was) FobRadio.announce(level, "dealer_gone");
    }

    @Nullable
    public static ArmsDealerEntity current(ServerLevel level) {
        DealerVisits d = get(level);
        return d.dealer != null && level.getEntity(d.dealer) instanceof ArmsDealerEntity a ? a : null;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        t.putLong("next", next);
        t.putLong("until", until);
        t.putLong("visit", visit);
        if (dealer != null) t.putUUID("dealer", dealer);
        if (truck != null) t.putUUID("truck", truck);
        return t;
    }

    private static DealerVisits load(CompoundTag t, HolderLookup.Provider reg) {
        DealerVisits d = new DealerVisits();
        d.next = t.getLong("next");
        d.until = t.getLong("until");
        d.visit = t.getLong("visit");
        if (t.hasUUID("dealer")) d.dealer = t.getUUID("dealer");
        if (t.hasUUID("truck")) d.truck = t.getUUID("truck");
        return d;
    }
}
