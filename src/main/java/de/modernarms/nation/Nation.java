package de.modernarms.nation;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The three great powers of the world: the Western Alliance, the Eastern Bloc and the People's Republic. Each keeps one
 * big base that grows like the player's own (the same plan, its own colours), has its own uniforms, its own guns and
 * its own flag. None of them is "the enemy": each may be the player's friend or foe, and they quarrel among themselves.
 */
public enum Nation {
    WEST("west", 0xFF3D6FB6, DyeColor.BLUE,
            List.of("m4a1", "scar_h", "g36", "g95"), List.of("m249", "mg5"), List.of("m110", "g28", "m24"), List.of("mp7", "p8"),
            List.of("m4a1", "scar_h")),
    EAST("east", 0xFF9E2B25, DyeColor.RED,
            List.of("ak74", "ak47"), List.of("pkm", "rpk"), List.of("svd", "mosin_nagant"), List.of("ak74", "uzi"),
            List.of("ak74", "desert_eagle")),
    PEOPLES("peoples", 0xFFE0B020, DyeColor.YELLOW,
            List.of("aug", "ak47"), List.of("rpk", "m249"), List.of("svd", "awm"), List.of("p90", "glock_17"),
            List.of("aug", "p90"));

    public final String id;
    /** Colour on the map and in the menus (ARGB). */
    public final int colour;
    public final DyeColor dye;
    /** Guns by role: riflemen, machine gunners, marksmen, medics, officers. */
    public final List<String> rifles, mgs, snipers, medics, officers;

    Nation(String id, int colour, DyeColor dye, List<String> rifles, List<String> mgs, List<String> snipers, List<String> medics,
           List<String> officers) {
        this.id = id;
        this.colour = colour;
        this.dye = dye;
        this.rifles = rifles;
        this.mgs = mgs;
        this.snipers = snipers;
        this.medics = medics;
        this.officers = officers;
    }

    public Component title() {
        return Component.translatable("nation.modernarms." + id);
    }

    public static Nation byId(String id) {
        for (Nation n : values()) if (n.id.equals(id)) return n;
        return null;
    }

    // ------------------------------------------------------------------ the vehicles

    /** The five kinds of vehicle every great power fields. */
    public enum Kind { JEEP, LIGHT_TANK, HEAVY_TANK, LIGHT_HELI, HEAVY_HELI }

    /**
     * This nation's vehicle of that kind: the Eastern Bloc and the People's Republic drive their own designs, the
     * Western Alliance the mod's own (painted for the desert; its helicopters come in desert paint from the factory).
     */
    public de.modernarms.vehicle.VehicleType vehicle(Kind k) {
        return switch (this) {
            case WEST -> switch (k) {
                case JEEP -> de.modernarms.vehicle.VehicleType.JEEP;
                case LIGHT_TANK -> de.modernarms.vehicle.VehicleType.IFV;
                case HEAVY_TANK -> de.modernarms.vehicle.VehicleType.TANK;
                case LIGHT_HELI -> de.modernarms.vehicle.VehicleType.WEST_LIGHT_HELI;
                case HEAVY_HELI -> de.modernarms.vehicle.VehicleType.WEST_HELI;
            };
            case EAST -> switch (k) {
                case JEEP -> de.modernarms.vehicle.VehicleType.EAST_JEEP;
                case LIGHT_TANK -> de.modernarms.vehicle.VehicleType.EAST_IFV;
                case HEAVY_TANK -> de.modernarms.vehicle.VehicleType.EAST_TANK;
                case LIGHT_HELI -> de.modernarms.vehicle.VehicleType.EAST_LIGHT_HELI;
                case HEAVY_HELI -> de.modernarms.vehicle.VehicleType.EAST_HELI;
            };
            case PEOPLES -> switch (k) {
                case JEEP -> de.modernarms.vehicle.VehicleType.PEOPLES_JEEP;
                case LIGHT_TANK -> de.modernarms.vehicle.VehicleType.PEOPLES_IFV;
                case HEAVY_TANK -> de.modernarms.vehicle.VehicleType.PEOPLES_TANK;
                case LIGHT_HELI -> de.modernarms.vehicle.VehicleType.PEOPLES_LIGHT_HELI;
                case HEAVY_HELI -> de.modernarms.vehicle.VehicleType.PEOPLES_HELI;
            };
        };
    }

    // ------------------------------------------------------------------ the flag

    /** The flag: the base colour of the banner and the patterns on it. */
    public DyeColor flagBase() {
        return switch (this) {
            case WEST -> DyeColor.BLUE;
            case EAST -> DyeColor.RED;
            case PEOPLES -> DyeColor.RED;
        };
    }

    public BannerPatternLayers flag(HolderLookup.Provider reg) {
        var patterns = reg.lookupOrThrow(Registries.BANNER_PATTERN);
        BannerPatternLayers.Builder b = new BannerPatternLayers.Builder();
        switch (this) {
            case WEST -> {
                b.add(get(patterns, BannerPatterns.STRAIGHT_CROSS), DyeColor.WHITE);
                b.add(get(patterns, BannerPatterns.CIRCLE_MIDDLE), DyeColor.BLUE);
                b.add(get(patterns, BannerPatterns.BORDER), DyeColor.BLUE);
            }
            case EAST -> {
                b.add(get(patterns, BannerPatterns.STRIPE_MIDDLE), DyeColor.BLUE);
                b.add(get(patterns, BannerPatterns.STRIPE_TOP), DyeColor.WHITE);
            }
            case PEOPLES -> {
                b.add(get(patterns, BannerPatterns.SQUARE_TOP_LEFT), DyeColor.YELLOW);
            }
        }
        return b.build();
    }

    private static Holder<BannerPattern> get(HolderLookup.RegistryLookup<BannerPattern> l, ResourceKey<BannerPattern> k) {
        return l.getOrThrow(k);
    }

    // ------------------------------------------------------------------ the base in this nation's colours

    /**
     * A block of the player's base plan as this nation builds it: its own colours; and everything that works for the
     * player's base (situation table, vehicle terminal, fuel pump, gates, sirens, barracks...) swapped for something
     * that only looks the part.
     */
    public BlockState remap(BlockState s) {
        Map<Block, Block> m = map();
        Block to = m.get(s.getBlock());
        if (to == null) return s;
        return copyFacing(s, to.defaultBlockState());
    }

    private Map<Block, Block> cache;

    private synchronized Map<Block, Block> map() {
        if (cache != null) return cache;
        Map<String, String> ids = new HashMap<>();
        // works only for the player's base: swapped everywhere
        ids.put("modernarms:situation_board", "modernarms:map_table");
        ids.put("modernarms:vehicle_terminal", "modernarms:radio_desk");
        ids.put("modernarms:drone_terminal", "modernarms:radio_desk");
        ids.put("modernarms:fob_command", "modernarms:radio_desk");
        ids.put("modernarms:outpost_radio", "modernarms:radio_desk");
        ids.put("modernarms:fuel_pump", "modernarms:oil_drum");
        ids.put("modernarms:sliding_gate", "minecraft:air");
        ids.put("modernarms:boom_barrier", "minecraft:air");
        ids.put("modernarms:gate_housing", "modernarms:olive_metal");
        ids.put("modernarms:barracks", "modernarms:field_cot");
        ids.put("modernarms:refinery", "minecraft:iron_block");
        ids.put("modernarms:siren", "minecraft:lightning_rod");
        ids.put("modernarms:gunsmith_table", "minecraft:crafting_table");
        ids.put("modernarms:generator", "modernarms:emergency_generator");
        ids.put("modernarms:range_target", "minecraft:hay_block");
        ids.put("modernarms:warning_light", "minecraft:redstone_lamp");
        ids.put("modernarms:supply_crate", "modernarms:ammo_boxes");
        ids.put("modernarms:ammo_crate", "modernarms:ammo_boxes");
        ids.put("modernarms:loudspeaker", "modernarms:antenna");
        ids.put("modernarms:silo_pad", "minecraft:gray_concrete");
        ids.put("modernarms:launch_console", "modernarms:radio_desk");
        ids.put("modernarms:silo_hatch", "minecraft:iron_block");
        ids.put("minecraft:spruce_wall_sign", "minecraft:air");
        ids.put("minecraft:oak_wall_sign", "minecraft:air");
        ids.put("minecraft:spruce_sign", "minecraft:air");
        ids.put("minecraft:white_shulker_box", "modernarms:ammo_boxes");
        ids.put("minecraft:green_wall_banner", flagBase().getName() + "_wall_banner");
        ids.put("minecraft:white_wall_banner", flagBase().getName() + "_wall_banner");
        switch (this) {
            case WEST -> {
                // the alliance builds like the player: sand-coloured hesco, light concrete; blue markings
                ids.put("minecraft:light_blue_concrete", "minecraft:blue_concrete");
                ids.put("minecraft:green_bed", "minecraft:blue_bed");
            }
            case EAST -> {
                // grey precast concrete, green paint, red markings, brick
                ids.put("minecraft:light_gray_concrete", "minecraft:stone_bricks");
                ids.put("minecraft:gray_concrete", "minecraft:green_terracotta");
                ids.put("minecraft:white_concrete", "minecraft:light_gray_concrete");
                ids.put("minecraft:yellow_concrete", "minecraft:red_concrete");
                ids.put("minecraft:light_blue_concrete", "minecraft:green_concrete");
                ids.put("minecraft:polished_andesite", "minecraft:andesite");
                ids.put("modernarms:hesco_barrier", "minecraft:mossy_stone_bricks");
                ids.put("modernarms:concrete_plate", "minecraft:polished_andesite");
                ids.put("minecraft:green_bed", "minecraft:red_bed");
                ids.put("modernarms:chain_link_fence", "minecraft:iron_bars");
                ids.put("modernarms:chain_link_fence_top", "minecraft:iron_bars");
            }
            case PEOPLES -> {
                // clean white and light concrete, red trim, yellow markings
                ids.put("minecraft:light_gray_concrete", "minecraft:white_concrete");
                ids.put("minecraft:gray_concrete", "minecraft:light_gray_concrete");
                ids.put("minecraft:white_concrete", "minecraft:smooth_quartz");
                ids.put("minecraft:light_blue_concrete", "minecraft:red_concrete");
                ids.put("minecraft:green_terracotta", "minecraft:red_terracotta");
                ids.put("modernarms:hesco_barrier", "minecraft:smooth_sandstone");
                ids.put("minecraft:green_bed", "minecraft:red_bed");
                ids.put("minecraft:bricks", "minecraft:red_nether_bricks");
            }
        }
        Map<Block, Block> out = new HashMap<>();
        for (var e : ids.entrySet()) {
            Block from = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(e.getKey()));
            Block to = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(e.getValue()));
            if (from != Blocks.AIR) out.put(from, to);
        }
        cache = out;
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copyFacing(BlockState from, BlockState to) {
        for (Property p : new Property[]{HorizontalDirectionalBlock.FACING, BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.FACING,
                BlockStateProperties.BED_PART, BlockStateProperties.OCCUPIED, BlockStateProperties.HALF, BlockStateProperties.AXIS}) {
            if (from.hasProperty(p) && to.hasProperty(p)) to = to.setValue(p, from.getValue(p));
        }
        return to;
    }
}
