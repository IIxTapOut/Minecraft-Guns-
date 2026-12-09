package de.modernarms.compat;

import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.AmmoKind;
import de.modernarms.gun.Caliber;
import de.modernarms.item.GunItem;
import de.modernarms.registry.ModItems;
import de.modernarms.reload.Reloading;
import de.modernarms.vehicle.RefineryBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What the recipe viewers (JEI, EMI) show besides the crafting recipes, worked out once from the mod's own tables so
 * both plugins show the same: which attachments fit which gun at the gunsmith table, what the reloading press makes of
 * empty cases, what the refinery takes, and short notes on things that are not crafted (keycard, files, blueprints...).
 * Nothing here touches the viewers' APIs, so it loads without them.
 */
public final class RecipeViews {
    private RecipeViews() {}

    /** A gun and, per mounting point, the attachments that fit it. */
    public record Fitting(ItemStack gun, Map<AttachmentSlot, List<ItemStack>> slots) {
        public List<ItemStack> all() {
            List<ItemStack> out = new ArrayList<>();
            slots.values().forEach(out::addAll);
            return out;
        }
    }

    /** One pull of the reloading press: cases, powder and nuggets for a batch of rounds. */
    public record Press(Caliber caliber, ItemStack cases, ItemStack powder, ItemStack nuggets, ItemStack rounds) {}

    /** What goes into the refinery: biomass (units each), litres of diesel per stack shown. */
    public record Refine(Ingredient input, int count, int litres) {}

    /** A note on items that are found or used rather than crafted. */
    public record Note(List<ItemStack> items, String key) {}

    public static List<Fitting> fittings() {
        List<Fitting> out = new ArrayList<>();
        for (var e : ModItems.GUNS.values()) {
            GunItem g = e.get();
            Map<AttachmentSlot, List<ItemStack>> slots = new EnumMap<>(AttachmentSlot.class);
            for (AttachmentType t : AttachmentType.values()) {
                var item = ModItems.ATTACHMENTS.get(t);
                if (item == null || !t.fits(g.stats())) continue;
                slots.computeIfAbsent(t.slot(), k -> new ArrayList<>()).add(new ItemStack(item.get()));
            }
            if (!slots.isEmpty()) out.add(new Fitting(new ItemStack(g), slots));
        }
        return out;
    }

    public static List<Press> presses() {
        List<Press> out = new ArrayList<>();
        for (Caliber c : Caliber.values()) {
            Reloading.Batch b = Reloading.batch(c);
            Item casing = Reloading.casing(c);
            if (b == null || casing == null) continue;
            Item ammo;
            try {
                ammo = ModItems.ammo(c, AmmoKind.BALL);
            } catch (RuntimeException none) {
                continue;
            }
            if (ammo == null) continue;
            out.add(new Press(c, new ItemStack(casing, b.rounds()), new ItemStack(Items.GUNPOWDER, b.gunpowder()),
                    new ItemStack(Items.IRON_NUGGET, b.nuggets()), new ItemStack(ammo, b.rounds())));
        }
        return out;
    }

    public static List<Refine> refining() {
        int per = RefineryBlockEntity.BIOMASS_PER_LITRE;
        return List.of(new Refine(Ingredient.of(RefineryBlockEntity.BIOMASS), per, 1),
                new Refine(Ingredient.of(RefineryBlockEntity.BIOMASS_DENSE), 1, 9 / per));
    }

    public static ItemStack diesel() {
        return new ItemStack(ModItems.JERRY_CAN.get());
    }

    public static List<ItemLike> gunsmith() {
        return List.of(ModItems.GUNSMITH_TABLE.get());
    }

    public static ItemLike press() {
        return ModItems.RELOADING_PRESS.get();
    }

    public static ItemLike refinery() {
        return ModItems.REFINERY.get();
    }

    public static List<Note> notes() {
        List<Note> out = new ArrayList<>();
        out.add(new Note(List.of(new ItemStack(ModItems.KEYCARD.get())), "jei.modernarms.info.keycard"));
        out.add(new Note(List.of(new ItemStack(ModItems.INTEL_FILE.get())), "jei.modernarms.info.intel_file"));
        out.add(new Note(List.of(new ItemStack(ModItems.EMERGENCY_GENERATOR.get()), new ItemStack(ModItems.FACILITY_LAMP.get())),
                "jei.modernarms.info.ruins"));
        out.add(new Note(List.of(new ItemStack(ModItems.CACHE_NOTE.get())), "jei.modernarms.info.cache_note"));
        List<ItemStack> prints = new ArrayList<>();
        ModItems.BLUEPRINTS.values().forEach(b -> prints.add(new ItemStack(b.get())));
        out.add(new Note(prints, "jei.modernarms.info.blueprint"));
        List<ItemStack> vehicles = new ArrayList<>();
        ModItems.VEHICLES.values().forEach(v -> vehicles.add(new ItemStack(v.get())));
        out.add(new Note(vehicles, "jei.modernarms.info.vehicle"));
        List<ItemStack> cases = new ArrayList<>();
        ModItems.CASINGS.values().forEach(c -> cases.add(new ItemStack(c.get())));
        out.add(new Note(cases, "jei.modernarms.info.casing"));
        out.add(new Note(List.of(new ItemStack(ModItems.FOB_PLANNER.get()), new ItemStack(ModItems.OUTPOST_PLANNER.get())), "jei.modernarms.info.planner"));
        return out;
    }

    public static Component slotName(AttachmentSlot s) {
        return Component.translatable("jei.modernarms.slot." + s.name().toLowerCase(java.util.Locale.ROOT));
    }
}
