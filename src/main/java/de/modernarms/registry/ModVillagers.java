package de.modernarms.registry;

import com.google.common.collect.ImmutableSet;
import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.AmmoKind;
import de.modernarms.gun.Blueprint;
import de.modernarms.gun.Caliber;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** The gunsmith villager: works at the Gunsmith Table and trades ammunition, parts, attachments and blueprints. */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class ModVillagers {
    public static final DeferredRegister<PoiType> POI = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, ModernArms.MODID);
    public static final DeferredRegister<VillagerProfession> PROFESSIONS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, ModernArms.MODID);

    public static final DeferredHolder<PoiType, PoiType> GUNSMITH_POI = POI.register("gunsmith",
            () -> new PoiType(ImmutableSet.copyOf(ModBlocks.GUNSMITH_TABLE.get().getStateDefinition().getPossibleStates()), 1, 1));
    public static final ResourceKey<PoiType> GUNSMITH_POI_KEY = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, ModernArms.id("gunsmith"));

    public static final DeferredHolder<VillagerProfession, VillagerProfession> GUNSMITH = PROFESSIONS.register("gunsmith",
            () -> new VillagerProfession("gunsmith", h -> h.is(GUNSMITH_POI_KEY), h -> h.is(GUNSMITH_POI_KEY),
                    ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_WEAPONSMITH));

    private ModVillagers() {}

    private static ItemStack ammo(Caliber c, AmmoKind k, int n) {
        return new ItemStack(ModItems.ammo(c, k), n);
    }

    private static ItemStack of(ItemLike item, int n) {
        return new ItemStack(item, n);
    }

    private static ItemStack att(AttachmentType t) {
        return new ItemStack(ModItems.ATTACHMENTS.get(t).get());
    }

    private static VillagerTrades.ItemListing sell(int emeralds, ItemStack stack, int uses, int xp) {
        return new BasicItemListing(emeralds, stack, uses, xp, 0.05f);
    }

    private static VillagerTrades.ItemListing buy(ItemStack wanted, int uses, int xp) {
        return new BasicItemListing(wanted, new ItemStack(Items.EMERALD), uses, xp, 0.05f);
    }

    private static VillagerTrades.ItemListing blueprint(Blueprint b, int emeralds, int xp) {
        return new BasicItemListing(new ItemStack(Items.EMERALD, emeralds), new ItemStack(Items.PAPER, 4),
                new ItemStack(ModItems.BLUEPRINTS.get(b).get()), 3, xp, 0.2f);
    }

    @SubscribeEvent
    public static void trades(VillagerTradesEvent e) {
        if (e.getType() != GUNSMITH.get()) return;
        var t = e.getTrades();
        AmmoKind ball = AmmoKind.BALL;
        t.get(1).addAll(List.of(
                buy(of(Items.GUNPOWDER, 8), 16, 2),
                buy(of(Items.COPPER_INGOT, 6), 16, 2),
                sell(1, ammo(Caliber.C9X19, ball, 16), 16, 1),
                sell(1, ammo(Caliber.C45ACP, ball, 12), 16, 1),
                sell(1, ammo(Caliber.C357, ball, 10), 16, 1),
                sell(1, of(ModItems.BANDAGE.get(), 3), 12, 1)));
        t.get(2).addAll(List.of(
                sell(2, ammo(Caliber.G12, ball, 10), 12, 5),
                sell(2, ammo(Caliber.C556, ball, 16), 12, 5),
                sell(2, ammo(Caliber.C762X54R, ball, 10), 12, 5),
                sell(3, of(ModItems.TRIGGER_GROUP.get(), 1), 8, 5),
                sell(3, of(ModItems.SHORT_BARREL.get(), 1), 8, 5),
                sell(5, att(AttachmentType.RED_DOT), 6, 10)));
        t.get(3).addAll(List.of(
                blueprint(Blueprint.SMG, 12, 15),
                sell(2, ammo(Caliber.C762X39, ball, 16), 12, 10),
                sell(2, ammo(Caliber.C545X39, ball, 16), 12, 10),
                sell(2, ammo(Caliber.C46X30, ball, 20), 12, 10),
                sell(3, of(ModItems.FRAG_GRENADE.get(), 1), 8, 10),
                sell(6, att(AttachmentType.GRIP), 6, 10),
                sell(8, att(AttachmentType.SUPPRESSOR), 4, 15),
                sell(4, of(ModItems.GAS_SYSTEM.get(), 1), 6, 10),
                sell(5, of(ModItems.MEDKIT.get(), 1), 6, 10)));
        t.get(4).addAll(List.of(
                blueprint(Blueprint.RIFLE, 18, 20),
                blueprint(Blueprint.LAUNCHER, 22, 25),
                sell(6, of(ModItems.ROCKET_66MM.get(), 2), 6, 15),
                sell(10, att(AttachmentType.ACOG), 4, 20),
                sell(8, att(AttachmentType.EXTENDED_MAG), 4, 20),
                sell(6, att(AttachmentType.LASER), 4, 15),
                sell(6, att(AttachmentType.FLASHLIGHT), 4, 15),
                sell(4, ammo(Caliber.C556, AmmoKind.AP, 12), 8, 15),
                sell(12, of(ModItems.BALLISTIC_HELMET.get(), 1), 3, 20)));
        t.get(5).addAll(List.of(
                blueprint(Blueprint.MARKSMAN, 24, 30),
                blueprint(Blueprint.LMG, 24, 30),
                blueprint(Blueprint.ARMOR, 32, 30),
                sell(16, att(AttachmentType.VARIABLE_SCOPE), 3, 30),
                sell(6, ammo(Caliber.C50BMG, ball, 8), 6, 20),
                sell(5, ammo(Caliber.C338LM, ball, 8), 6, 20),
                sell(20, of(ModItems.PLATE_CARRIER.get(), 1), 3, 30),
                sell(14, of(ModItems.SIGNAL_FLARE.get(), 1), 2, 30)));
    }

    @SubscribeEvent
    public static void wanderer(WandererTradesEvent e) {
        e.getGenericTrades().add(sell(3, ammo(Caliber.C9X19, AmmoKind.BALL, 24), 4, 1));
        e.getRareTrades().add(blueprint(Blueprint.SMG, 16, 1));
    }
}
