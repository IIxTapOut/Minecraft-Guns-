package de.modernarms.nation;

import de.modernarms.fob.RadioCalls;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Trade with an ally over the radio desk: its quartermaster sells the nation's own vehicles (the Western Alliance the
 * mod's designs) and its gear - its guns, helmets, plate carriers, ammunition - for emeralds, delivered at once. The
 * friendlier the nation, the lower the prices (at an alliance's threshold they are as listed, at the highest
 * standing a quarter off).
 */
public final class NationTrade implements Merchant {
    /** Listed prices: vehicles in emerald blocks, gear in emeralds. */
    public static final int JEEP = 3, LIGHT_HELI = 5, LIGHT_TANK = 6, HEAVY_TANK = 9, HEAVY_HELI = 9;
    public static final int RIFLE = 14, MG = 20, SNIPER = 22, HELMET = 8, PLATE = 12, AMMO = 6;

    private final Nation nation;
    private final MerchantOffers offers;
    @Nullable
    private Player customer;

    NationTrade(Nation nation, MerchantOffers offers) {
        this.nation = nation;
        this.offers = offers;
    }

    /** What a price comes to at this standing (relation 50: as listed, 100: three quarters). */
    public static int price(int listed, int relation) {
        double f = 1.25 - Mth.clamp(relation, Nations.ALLY, 100) / 200.0;
        return Mth.clamp((int) Math.ceil(listed * f * de.modernarms.Config.TRADE_PRICES.get() - 1e-9), 1, 64);
    }

    /** The quartermaster's list for this nation at this standing. */
    public static MerchantOffers offers(Nation n, int relation) {
        MerchantOffers out = new MerchantOffers();
        int[] vehiclePrices = {JEEP, LIGHT_TANK, HEAVY_TANK, LIGHT_HELI, HEAVY_HELI};
        Nation.Kind[] kinds = {Nation.Kind.JEEP, Nation.Kind.LIGHT_TANK, Nation.Kind.HEAVY_TANK, Nation.Kind.LIGHT_HELI, Nation.Kind.HEAVY_HELI};
        for (int i = 0; i < kinds.length; i++) {
            VehicleType t = n.vehicle(kinds[i]);
            var item = ModItems.VEHICLES.get(t);
            if (item == null) continue;
            out.add(new MerchantOffer(new ItemCost(Items.EMERALD_BLOCK, price(vehiclePrices[i], relation)), Optional.empty(),
                    new ItemStack(item.get()), 1, 0, 0f));
        }
        gun(out, n.rifles.get(0), price(RIFLE, relation));
        gun(out, n.mgs.get(0), price(MG, relation));
        gun(out, n.snipers.get(0), price(SNIPER, relation));
        gear(out, ModItems.BALLISTIC_HELMET.get(), price(HELMET, relation), 4);
        gear(out, ModItems.PLATE_CARRIER.get(), price(PLATE, relation), 4);
        gear(out, ModItems.AMMO_CRATE.get(), price(AMMO, relation), 8);
        return out;
    }

    private static void gun(MerchantOffers out, String id, int emeralds) {
        var item = ModItems.GUNS.get(id);
        if (item == null) return;
        out.add(new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), Optional.empty(), item.get().createFull(), 2, 0, 0f));
    }

    private static void gear(MerchantOffers out, Item item, int emeralds, int uses) {
        out.add(new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), Optional.empty(), new ItemStack(item), uses, 0, 0f));
    }

    /** Opens the quartermaster's list for a player at a radio desk; only an ally trades. */
    public static boolean open(ServerPlayer p, Nation n) {
        Nations d = Nations.get(p.serverLevel());
        if (d.standing(n) != Nations.Standing.ALLY) {
            RadioCalls.say(p, Component.translatable("message.modernarms.trade.refused", n.title()), RadioCalls.Kind.INFO);
            return false;
        }
        NationTrade t = new NationTrade(n, offers(n, d.relation(n)));
        t.setTradingPlayer(p);
        t.openTradingScreen(p, Component.translatable("screen.modernarms.trade", n.title()), 1);
        return true;
    }

    public Nation nation() {
        return nation;
    }

    @Override
    public void setTradingPlayer(@Nullable Player p) {
        customer = p;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return customer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers o) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean canRestock() {
        return false;
    }

    @Override
    public boolean isClientSide() {
        return customer != null && customer.level().isClientSide;
    }
}
