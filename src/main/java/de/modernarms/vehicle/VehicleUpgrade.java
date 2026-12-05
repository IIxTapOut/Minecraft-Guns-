package de.modernarms.vehicle;

import de.modernarms.registry.ModItems;
import net.minecraft.world.item.Item;

import java.util.List;

/**
 * Field modifications. Each one is a craftable kit that is installed by right-clicking the vehicle, is visible on the
 * model (the listed model parts are only drawn while it is installed) and changes how the vehicle plays.
 * Sneak-right-click with a toolkit removes the most recent one again.
 */
public enum VehicleUpgrade {
    /** Steel door plates, armoured windscreen frame and a gun shield: stops rifle fire, protects the crew, a bit slower. */
    JEEP_ARMOR(VehicleType.JEEP, 0, "jeep_armor_kit", List.of("upg_armor", "upg_shield")),
    /** Mk 19 automatic grenade launcher replaces the .50 on the ring mount. */
    JEEP_GRENADE_LAUNCHER(VehicleType.JEEP, 1, "grenade_launcher_mount", List.of("alt_gl")),
    /** Roof searchlight (toggle with the flashlight key): lights up the road ahead at night. */
    JEEP_SEARCHLIGHT(VehicleType.JEEP, 2, "searchlight", List.of("upg_light")),
    /** Jerry can rack on the tailgate: +40 litres range. */
    JEEP_FUEL_RACK(VehicleType.JEEP, 3, "fuel_rack", List.of("upg_fuel")),
    /** Bull bar: harder rams, no crash damage, clears leaves out of the way. */
    JEEP_BULLBAR(VehicleType.JEEP, 4, "bullbar", List.of("upg_bullbar"));

    public final VehicleType type;
    public final int index;
    public final String itemId;
    /** Model parts that are only visible with this upgrade. */
    public final List<String> parts;

    VehicleUpgrade(VehicleType type, int index, String itemId, List<String> parts) {
        this.type = type;
        this.index = index;
        this.itemId = itemId;
        this.parts = parts;
    }

    public int bit() {
        return 1 << index;
    }

    public Item item() {
        return ModItems.UPGRADES.get(this).get();
    }

    public boolean in(int mask) {
        return (mask & bit()) != 0;
    }

    public static VehicleUpgrade forItem(VehicleType type, Item item) {
        for (VehicleUpgrade u : values()) if (u.type == type && ModItems.UPGRADES.get(u).get() == item) return u;
        return null;
    }

}
