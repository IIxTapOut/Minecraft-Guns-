package de.modernarms.explosive;

import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModSounds;
import de.modernarms.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Arms after a few seconds, then waits for a ground vehicle to roll over it: people on foot are too light. Its owner
 * can drive over it. It blows up under the vehicle's belly, where armour is thinnest.
 */
public class AtMineBlockEntity extends BlockEntity {
    public static final int ARM_TICKS = 60;
    public static final float VEHICLE_DAMAGE = 220f;
    public static final double CRATER_RADIUS = 2.0, CRATER_POWER = 5;

    private @Nullable UUID owner;
    private int age;
    private boolean fired;

    public AtMineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.AT_MINE_BE.get(), pos, state);
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    public boolean armed() {
        return age >= ARM_TICKS;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AtMineBlockEntity be) {
        if (be.age < ARM_TICKS) {
            be.age++;
            if (be.age == ARM_TICKS) level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.5f, 0.8f);
            return;
        }
        if ((level.getGameTime() + pos.asLong()) % 2 != 0 || !(level instanceof ServerLevel sl)) return;
        AABB plate = new AABB(pos).deflate(0.15, 0, 0.15).setMaxY(pos.getY() + 1.2);
        for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, plate)) {
            if (be.triggeredBy(v)) {
                be.detonate(sl, v);
                return;
            }
        }
    }

    public boolean triggeredBy(VehicleEntity v) {
        if (!v.isAlive() || v.type.aircraft && !v.onGround() || v.type.handheld || v.type.remote || v.type.emplacement || v.type.boat) return false;
        return owner == null || !(v.getControllingPassenger() instanceof Player p && p.getUUID().equals(owner));
    }

    public void detonate(ServerLevel sl, @Nullable VehicleEntity v) {
        if (fired) return;
        fired = true;
        BlockPos pos = getBlockPos();
        sl.removeBlock(pos, false);
        Vec3 c = Vec3.atBottomCenterOf(pos).add(0, 0.2, 0);
        Player ownerPlayer = owner == null ? null : sl.getPlayerByUUID(owner);
        if (v != null) v.chargeHit(null, ownerPlayer, VEHICLE_DAMAGE, true);
        sl.explode(null, null, null, c.x, c.y, c.z, 3f, false, Level.ExplosionInteraction.NONE,
                de.modernarms.registry.ModParticles.FIREBALL.get(), de.modernarms.registry.ModParticles.FIREBALL.get(), ModSounds.GRENADE_EXPLOSION);
        de.modernarms.world.TerrainDamage.crater(sl, c, CRATER_RADIUS, CRATER_POWER, null, ownerPlayer);
        de.modernarms.world.Effects.explosion(sl, c, 2.6f);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 6f, 0.6f);
        de.modernarms.gun.NoiseHandler.noise(sl, ownerPlayer, c, 64);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putInt("Age", age);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        age = tag.getInt("Age");
    }
}
