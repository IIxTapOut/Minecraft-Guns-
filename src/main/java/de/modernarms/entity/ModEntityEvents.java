package de.modernarms.entity;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.registry.ModEntities;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

@EventBusSubscriber(modid = ModernArms.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ModEntityEvents {
    private ModEntityEvents() {}

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent e) {
        e.put(ModEntities.MERCENARY.get(), MercenaryEntity.createAttributes().build());
        e.put(ModEntities.SOLDIER.get(), SoldierEntity.createAttributes().build());
        e.put(ModEntities.ARMS_DEALER.get(), de.modernarms.dealer.ArmsDealerEntity.attributes().build());
        e.put(ModEntities.NATION_SOLDIER.get(), NationSoldierEntity.attributes().build());
    }

    @SubscribeEvent
    public static void spawnPlacements(RegisterSpawnPlacementsEvent e) {
        // rare, on the surface at any light level (they are people, not undead), can be switched off in the config
        e.register(ModEntities.MERCENARY.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> Config.MERCENARY_SPAWNS.get()
                        && (reason != net.minecraft.world.entity.MobSpawnType.NATURAL || level.canSeeSky(pos))
                        && Monster.checkAnyLightMonsterSpawnRules(type, level, reason, pos, random),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
