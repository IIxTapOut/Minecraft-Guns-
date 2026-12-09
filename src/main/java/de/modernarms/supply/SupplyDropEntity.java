package de.modernarms.supply;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A supply crate drifting down under a parachute; it becomes a {@link SupplyCrateBlock} when it lands. */
public class SupplyDropEntity extends Entity {
    public static final double FALL_SPEED = 0.14;
    public static final ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = ResourceKey.create(
            net.minecraft.core.registries.Registries.LOOT_TABLE, ModernArms.id("chests/supply_drop"));
    private boolean contested;
    /** A package of the airdrop mission (counts if it lands with the patrol). */
    private boolean mission;

    public SupplyDropEntity(EntityType<? extends SupplyDropEntity> type, Level level) {
        super(type, level);
    }

    public void setContested(boolean contested) {
        this.contested = contested;
    }

    public void setMission(boolean mission) {
        this.mission = mission;
    }

    public boolean mission() {
        return mission;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
    }

    @Override
    public void tick() {
        super.tick();
        // gentle swing and wind drift under the canopy
        double sway = Math.sin(tickCount * 0.05) * 0.01;
        Vec3 v = new Vec3(sway, isInWater() ? -0.05 : -FALL_SPEED, Math.sin(tickCount * 0.043) * 0.008);
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (!level().isClientSide && (onGround() || isInWater() || verticalCollision)) land((ServerLevel) level());
        if (getY() < level().getMinBuildHeight()) discard();
    }

    private void land(ServerLevel level) {
        BlockPos pos = blockPosition();
        if (mission && de.modernarms.fob.Missions.packageLanded(level, pos)) {
            level.playSound(null, pos, SoundEvents.WOOD_FALL, SoundSource.BLOCKS, 2f, 0.6f);
            discard();
            return;
        }
        while (!level.getBlockState(pos).canBeReplaced() && pos.getY() < level.getMaxBuildHeight() - 1) pos = pos.above();
        level.setBlockAndUpdate(pos, ModBlocks.SUPPLY_CRATE.get().defaultBlockState());
        if (level.getBlockEntity(pos) instanceof SupplyCrateBlockEntity be) {
            be.setLootTable(LOOT, level.random.nextLong());
            be.startSmoke();
        }
        level.playSound(null, pos, SoundEvents.WOOD_FALL, SoundSource.BLOCKS, 2f, 0.6f);
        level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.BLOCKS, 1.5f, 0.6f);
        if (contested) SupplyDrops.sendContestingSquad(level, pos);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        contested = tag.getBoolean("Contested");
        mission = tag.getBoolean("Mission");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putBoolean("Contested", contested);
        tag.putBoolean("Mission", mission);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 256 * 256;
    }
}
