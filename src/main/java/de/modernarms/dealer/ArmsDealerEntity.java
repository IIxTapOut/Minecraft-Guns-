package de.modernarms.dealer;

import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The travelling arms dealer: turns up at the gate of the base now and then with his truck and stays a day. He sells
 * what cannot be built: finished rare guns, scopes and suppressors, vehicle parts, blueprints, explosives, a keycard
 * now and then, secret files - and once in a while a whole vehicle, for emerald blocks. What he has changes with every
 * visit. Nobody can hurt him (his own people watch him from the truck).
 */
public class ArmsDealerEntity extends AbstractVillager {
    /** The visit his wares were picked for. */
    private long visit;

    public ArmsDealerEntity(EntityType<? extends ArmsDealerEntity> type, Level level) {
        super(type, level);
        setInvulnerable(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.MAX_HEALTH, 20);
    }

    public void setVisit(long visit) {
        this.visit = visit;
        offers = null;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
        goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.5));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.35));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8f));
    }

    @Override
    public InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (!isAlive() || isTrading() || isBaby()) return super.mobInteract(p, hand);
        if (!level().isClientSide && !getOffers().isEmpty()) {
            setTradingPlayer(p);
            openTradingScreen(p, getDisplayName(), 1);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** What he brings this visit: six to eight wares out of the whole range, picked by the visit. */
    @Override
    protected void updateTrades() {
        MerchantOffers out = getOffers();
        RandomSource rnd = RandomSource.create(visit * 0x9E3779B97F4A7C15L + 17);
        List<Function<RandomSource, MerchantOffer>> range = new ArrayList<>(WARES);
        for (int i = range.size() - 1; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            var tmp = range.get(i);
            range.set(i, range.get(j));
            range.set(j, tmp);
        }
        int n = 6 + rnd.nextInt(3);
        for (int i = 0; i < n && i < range.size(); i++) out.add(range.get(i).apply(rnd));
        // now and then a whole vehicle, for emerald blocks
        if (rnd.nextFloat() < 0.5f) {
            VehicleType[] v = {VehicleType.LITTLE_BIRD, VehicleType.FENNEK, VehicleType.WIESEL, VehicleType.MRAP, VehicleType.PATROL_BOAT};
            VehicleType t = v[rnd.nextInt(v.length)];
            if (ModItems.VEHICLES.containsKey(t))
                out.add(new MerchantOffer(new ItemCost(Items.EMERALD_BLOCK, de.modernarms.Config.price(4 + rnd.nextInt(5))), new ItemStack(ModItems.VEHICLES.get(t).get()), 1, 0, 0f));
        }
    }

    static MerchantOffer offer(int emeralds, ItemStack what, int uses) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, de.modernarms.Config.price(emeralds)), what, uses, 0, 0.05f);
    }

    static ItemStack gun(String id) {
        return ModItems.GUNS.containsKey(id) ? ModItems.GUNS.get(id).get().createFull() : new ItemStack(Items.EMERALD);
    }

    /** The whole range: each makes an offer (price with a little haggling room). */
    static final List<Function<RandomSource, MerchantOffer>> WARES = List.of(
            r -> offer(30 + r.nextInt(10), gun(new String[]{"awm", "barrett_m82", "m110", "g28"}[r.nextInt(4)]), 1),
            r -> offer(26 + r.nextInt(8), gun(new String[]{"m249", "pkm", "rpk"}[r.nextInt(3)]), 1),
            r -> offer(18 + r.nextInt(6), gun(new String[]{"scar_h", "aug", "g36", "m4a1"}[r.nextInt(4)]), 2),
            r -> offer(10 + r.nextInt(5), new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.VARIABLE_SCOPE).get()), 2),
            r -> offer(8 + r.nextInt(4), new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.SUPPRESSOR).get()), 3),
            r -> offer(7 + r.nextInt(3), new ItemStack(ModItems.ATTACHMENTS.get(de.modernarms.attachment.AttachmentType.ACOG).get()), 3),
            r -> offer(12 + r.nextInt(5), new ItemStack(ModItems.ENGINE.get()), 2),
            r -> offer(8 + r.nextInt(4), new ItemStack(ModItems.ARMOR_PLATE.get(), 2), 3),
            r -> offer(14 + r.nextInt(4), new ItemStack(ModItems.ROTOR_BLADE.get()), 2),
            r -> offer(18 + r.nextInt(6), new ItemStack(ModItems.JET_ENGINE.get()), 1),
            r -> {
                var all = de.modernarms.gun.Blueprint.values();
                return offer(12 + r.nextInt(6), new ItemStack(ModItems.BLUEPRINTS.get(all[r.nextInt(all.length)]).get()), 1);
            },
            r -> offer(10 + r.nextInt(4), new ItemStack(ModItems.C4.get(), 3), 2),
            r -> offer(14 + r.nextInt(5), new ItemStack(ModItems.NIGHT_VISION_GOGGLES.get()), 1),
            r -> offer(12 + r.nextInt(4), new ItemStack(ModItems.GHILLIE_SUIT.get()), 1),
            r -> offer(22 + r.nextInt(6), new ItemStack(ModItems.KEYCARD.get()), 1),
            r -> offer(16 + r.nextInt(5), new ItemStack(ModItems.INTEL_FILE.get()), 1),
            r -> offer(9 + r.nextInt(4), new ItemStack(ModItems.OXYGEN_TANK.get()), 2),
            r -> offer(6 + r.nextInt(3), new ItemStack(ModItems.MEDKIT.get(), 3), 3),
            r -> offer(8 + r.nextInt(4), new ItemStack(ModItems.PAINT_KIT.get(), 2), 2),
            r -> offer(16 + r.nextInt(6), new ItemStack(ModItems.ATGM_MISSILE.get(), 2), 2));

    /** Nobody touches him: only falling out of the world or /kill. */
    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        return super.hurt(source, amount);
    }

    @Override
    protected void rewardTradeXp(MerchantOffer offer) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    protected SoundEvent getTradeUpdatedSound(boolean yes) {
        return yes ? SoundEvents.WANDERING_TRADER_YES : SoundEvents.WANDERING_TRADER_NO;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.WANDERING_TRADER_YES;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isTrading() ? null : SoundEvents.WANDERING_TRADER_AMBIENT;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putLong("visit", visit);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        visit = t.getLong("visit");
    }

    /** Stay near the truck. */
    public void stayAt(BlockPos at) {
        restrictTo(at, 6);
    }
}
