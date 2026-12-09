package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.gear.BleedingEffect;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.List;

/** Ballistic armour material and the bleeding effect. */
public final class ModGear {
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, ModernArms.MODID);
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ModernArms.MODID);

    /** Steel/aramid: iron-like defence values, its real strength is the extra bullet protection (see BallisticProtection). */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> BALLISTIC = ARMOR_MATERIALS.register("ballistic", () -> new ArmorMaterial(
            Util.make(new EnumMap<>(ArmorItem.Type.class), m -> {
                m.put(ArmorItem.Type.BOOTS, 1);
                m.put(ArmorItem.Type.LEGGINGS, 4);
                m.put(ArmorItem.Type.CHESTPLATE, 6);
                m.put(ArmorItem.Type.HELMET, 2);
                m.put(ArmorItem.Type.BODY, 6);
            }), 8, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(Items.IRON_INGOT),
            List.of(new ArmorMaterial.Layer(ModernArms.id("ballistic"))), 1.0f, 0.05f));

    /** Burlap and string: hardly any protection, the point is not being seen. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> GHILLIE = ARMOR_MATERIALS.register("ghillie", () -> new ArmorMaterial(
            Util.make(new EnumMap<>(ArmorItem.Type.class), m -> {
                m.put(ArmorItem.Type.BOOTS, 1);
                m.put(ArmorItem.Type.LEGGINGS, 1);
                m.put(ArmorItem.Type.CHESTPLATE, 1);
                m.put(ArmorItem.Type.HELMET, 1);
                m.put(ArmorItem.Type.BODY, 1);
            }), 10, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(Items.STRING),
            List.of(new ArmorMaterial.Layer(ModernArms.id("ghillie"))), 0f, 0f));

    /** Rubber, glass and a steel bottle: diving mask, oxygen tank, fins (see de.modernarms.gear.Diving). */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> DIVING = ARMOR_MATERIALS.register("diving", () -> new ArmorMaterial(
            Util.make(new EnumMap<>(ArmorItem.Type.class), m -> {
                m.put(ArmorItem.Type.BOOTS, 1);
                m.put(ArmorItem.Type.LEGGINGS, 1);
                m.put(ArmorItem.Type.CHESTPLATE, 2);
                m.put(ArmorItem.Type.HELMET, 1);
                m.put(ArmorItem.Type.BODY, 1);
            }), 6, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(Items.KELP),
            List.of(new ArmorMaterial.Layer(ModernArms.id("diving"))), 0f, 0f));

    public static final DeferredHolder<MobEffect, BleedingEffect> BLEEDING = EFFECTS.register("bleeding", BleedingEffect::new);
    /** Pinned down by close fire (see de.modernarms.infantry.Infantry). */
    public static final DeferredHolder<MobEffect, de.modernarms.infantry.SuppressedEffect> SUPPRESSED =
            EFFECTS.register("suppressed", de.modernarms.infantry.SuppressedEffect::new);

    private ModGear() {}
}
