package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.Caliber;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import de.modernarms.item.AmmoItem;
import de.modernarms.item.AttachmentItem;
import de.modernarms.item.GunItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModItems {
    public static final DeferredRegister.Items REGISTER = DeferredRegister.createItems(ModernArms.MODID);

    public static final Map<String, DeferredItem<GunItem>> GUNS = new LinkedHashMap<>();
    public static final Map<Caliber, DeferredItem<AmmoItem>> AMMO = new EnumMap<>(Caliber.class);
    public static final Map<AttachmentType, DeferredItem<AttachmentItem>> ATTACHMENTS = new EnumMap<>(AttachmentType.class);
    public static final List<DeferredItem<Item>> PARTS = new ArrayList<>();

    static {
        for (GunStats s : Guns.ALL.values()) {
            Rarity rarity = switch (s.gunClass()) {
                case SNIPER, LMG -> Rarity.RARE;
                case RIFLE -> Rarity.UNCOMMON;
                default -> Rarity.COMMON;
            };
            GunData def = GunData.EMPTY.withFireMode(s.fireModes().getLast());
            GUNS.put(s.id(), REGISTER.register(s.id(), () -> new GunItem(new Item.Properties().stacksTo(1).rarity(rarity)
                    .component(ModComponents.GUN_DATA.get(), def)
                    .attributes(GunItem.createAttributes(s)), s)));
        }
        for (Caliber c : Caliber.values()) {
            AMMO.put(c, REGISTER.registerItem(c.itemId(), p -> new AmmoItem(p, c), new Item.Properties()));
        }
        for (AttachmentType t : AttachmentType.values()) {
            ATTACHMENTS.put(t, REGISTER.registerItem(t.id(), p -> new AttachmentItem(p, t), new Item.Properties().stacksTo(16)));
        }
    }

    public static final DeferredItem<Item> SHORT_BARREL = part("short_barrel");
    public static final DeferredItem<Item> BARREL = part("barrel");
    public static final DeferredItem<Item> LONG_BARREL = part("long_barrel");
    public static final DeferredItem<Item> HEAVY_BARREL = part("heavy_barrel");
    public static final DeferredItem<Item> TRIGGER_GROUP = part("trigger_group");
    public static final DeferredItem<Item> RECEIVER = part("receiver");
    public static final DeferredItem<Item> GAS_SYSTEM = part("gas_system");
    public static final DeferredItem<Item> WOODEN_STOCK = part("wooden_stock");
    public static final DeferredItem<Item> POLYMER_STOCK = part("polymer_stock");

    private static DeferredItem<Item> part(String name) {
        DeferredItem<Item> item = REGISTER.registerSimpleItem(name, new Item.Properties());
        PARTS.add(item);
        return item;
    }

    private ModItems() {}
}
