package de.modernarms.vehicle;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Paint schemes a land vehicle can be repainted in. STANDARD is the paint it comes in; the others are drawn by the client
 * from the vehicle's camo map (see de.modernarms.client.vehicle.CamoTextures). Purely a look - no effect on play.
 */
public enum Camo {
    STANDARD(null),
    NATO(Items.GREEN_DYE),
    WOODLAND(Items.BROWN_DYE),
    DESERT(Items.YELLOW_DYE),
    WINTER(Items.WHITE_DYE),
    URBAN(Items.GRAY_DYE);

    /** Dye it takes to paint a vehicle at the terminal (DYES of it), none for the factory paint. */
    public final Item dye;
    public static final int DYES = 4;

    Camo(Item dye) {
        this.dye = dye;
    }

    /** The scheme that fits the land around a spot: sand in the desert, white in the snow, woodland among trees. */
    public static Camo forBiome(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> b = level.getBiome(pos);
        if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_DESERT) || b.is(net.minecraft.tags.BiomeTags.IS_BADLANDS)
                || b.is(net.minecraft.tags.BiomeTags.IS_SAVANNA) || b.is(net.minecraft.tags.BiomeTags.IS_BEACH)) return DESERT;
        if (b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SNOWY) || b.value().coldEnoughToSnow(pos)) return WINTER;
        if (b.is(net.minecraft.tags.BiomeTags.IS_FOREST) || b.is(net.minecraft.tags.BiomeTags.IS_JUNGLE)
                || b.is(net.minecraft.tags.BiomeTags.IS_TAIGA) || b.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SWAMP)) return WOODLAND;
        return NATO;
    }

    public String key() {
        return "camo.modernarms." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Camo of(int i) {
        return i >= 0 && i < values().length ? values()[i] : STANDARD;
    }

    public static Camo of(String s) {
        for (Camo c : values()) if (c.name().equalsIgnoreCase(s)) return c;
        return STANDARD;
    }

    public Camo next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
