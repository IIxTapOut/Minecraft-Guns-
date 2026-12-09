package de.modernarms.registry;

import de.modernarms.ModernArms;
import de.modernarms.block.GunsmithTableBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks REGISTER = DeferredRegister.createBlocks(ModernArms.MODID);

    public static final DeferredBlock<GunsmithTableBlock> GUNSMITH_TABLE = REGISTER.registerBlock("gunsmith_table",
            GunsmithTableBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS).strength(2.5f).sound(SoundType.WOOD).noOcclusion());

    /** Stacked sandbags: soft to dig with a shovel, but as blast resistant as stone. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> SANDBAGS = REGISTER.registerSimpleBlock("sandbags",
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(1.2f, 6.0f).sound(SoundType.SAND));

    public static final DeferredBlock<de.modernarms.block.BarbedWireBlock> BARBED_WIRE = REGISTER.registerBlock("barbed_wire",
            de.modernarms.block.BarbedWireBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5f, 1.0f)
                    .sound(SoundType.CHAIN).noOcclusion().noCollission().requiresCorrectToolForDrops()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));
    public static final DeferredBlock<de.modernarms.block.ClaymoreBlock> CLAYMORE = REGISTER.registerBlock("claymore",
            de.modernarms.block.ClaymoreBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(0.6f, 0.5f)
                    .sound(SoundType.METAL).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));

    public static final DeferredBlock<de.modernarms.explosive.AtMineBlock> AT_MINE = REGISTER.registerBlock("at_mine",
            de.modernarms.explosive.AtMineBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(0.8f, 0.5f)
                    .sound(SoundType.METAL).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY));

    // ------------------------------------------------------------------ base building (Stützpunkt)
    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f).sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    public static final DeferredBlock<de.modernarms.fob.ChainLinkFenceBlock> CHAIN_LINK_FENCE = REGISTER.registerBlock("chain_link_fence",
            de.modernarms.fob.ChainLinkFenceBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f)
                    .sound(SoundType.CHAIN).noOcclusion().requiresCorrectToolForDrops());
    public static final DeferredBlock<de.modernarms.fob.ChainLinkFenceBlock> CHAIN_LINK_FENCE_TOP = REGISTER.registerBlock("chain_link_fence_top",
            de.modernarms.fob.ChainLinkFenceBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f)
                    .sound(SoundType.CHAIN).noOcclusion().requiresCorrectToolForDrops());
    /** HESCO barrier: a wire-mesh basket lined with fabric and filled with earth - stops shells like stone. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> HESCO_BARRIER = REGISTER.registerSimpleBlock("hesco_barrier",
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(1.5f, 9.0f).sound(SoundType.GRAVEL));
    public static final DeferredBlock<net.minecraft.world.level.block.Block> CORRUGATED_METAL = REGISTER.registerSimpleBlock("corrugated_metal", metal());
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> CORRUGATED_METAL_SLAB = REGISTER.registerBlock("corrugated_metal_slab",
            net.minecraft.world.level.block.SlabBlock::new, metal());
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> CORRUGATED_METAL_STAIRS = REGISTER.registerBlock("corrugated_metal_stairs",
            p -> new net.minecraft.world.level.block.StairBlock(CORRUGATED_METAL.get().defaultBlockState(), p), metal());
    public static final DeferredBlock<net.minecraft.world.level.block.Block> OLIVE_METAL = REGISTER.registerSimpleBlock("olive_metal", metal());
    public static final DeferredBlock<net.minecraft.world.level.block.SlabBlock> OLIVE_METAL_SLAB = REGISTER.registerBlock("olive_metal_slab",
            net.minecraft.world.level.block.SlabBlock::new, metal());
    public static final DeferredBlock<net.minecraft.world.level.block.StairBlock> OLIVE_METAL_STAIRS = REGISTER.registerBlock("olive_metal_stairs",
            p -> new net.minecraft.world.level.block.StairBlock(OLIVE_METAL.get().defaultBlockState(), p), metal());
    public static final DeferredBlock<net.minecraft.world.level.block.Block> ASPHALT = REGISTER.registerSimpleBlock("asphalt",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops());
    public static final DeferredBlock<net.minecraft.world.level.block.Block> ASPHALT_LINE = REGISTER.registerSimpleBlock("asphalt_line",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Precast concrete road plates for the roads and yards of the base. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> CONCRETE_PLATE = REGISTER.registerSimpleBlock("concrete_plate",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.8f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops());
    /** Paving stones for footpaths and road edges. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> PAVING_STONES = REGISTER.registerSimpleBlock("paving_stones",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 6.0f).sound(SoundType.STONE).requiresCorrectToolForDrops());
    public static final DeferredBlock<net.minecraft.world.level.block.Block> PLYWOOD = REGISTER.registerSimpleBlock("plywood",
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(2.0f, 3.0f)
                    .sound(SoundType.WOOD).ignitedByLava());
    public static final DeferredBlock<de.modernarms.fob.SituationBoardBlock> SITUATION_BOARD = REGISTER.registerBlock("situation_board",
            de.modernarms.fob.SituationBoardBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f)
                    .sound(SoundType.WOOD).noOcclusion().noCollission());
    /** Chain-link gate leaf: rows of them make the vehicle gates of the base, opening all together. */
    public static final DeferredBlock<de.modernarms.fob.ChainLinkGateBlock> CHAIN_LINK_GATE = REGISTER.registerBlock("chain_link_gate",
            de.modernarms.fob.ChainLinkGateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f)
                    .sound(SoundType.CHAIN).noOcclusion().requiresCorrectToolForDrops());
    /** Hinge post of the drop-arm barrier at the gate: right-click swings the striped arm up or down. */
    public static final DeferredBlock<de.modernarms.fob.BoomBarrierBlock> BOOM_BARRIER = REGISTER.registerBlock("boom_barrier",
            de.modernarms.fob.BoomBarrierBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());
    /** Drive of a sliding gate: the gate glides out of it across the opening and back into it. */
    public static final DeferredBlock<de.modernarms.fob.SlidingGateBlock> SLIDING_GATE = REGISTER.registerBlock("sliding_gate",
            de.modernarms.fob.SlidingGateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(4.0f, 9.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());
    /** Housing stacked on the drive: a block more of gate height each. */
    public static final DeferredBlock<de.modernarms.fob.GateHousingBlock> GATE_HOUSING = REGISTER.registerBlock("gate_housing",
            de.modernarms.fob.GateHousingBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(4.0f, 9.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());
    /** Where a sliding gate stands shut (put up by the drive, drawn by it). */
    public static final DeferredBlock<de.modernarms.fob.GateLeafBlock> GATE_LEAF = REGISTER.registerBlock("gate_leaf",
            de.modernarms.fob.GateLeafBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4.0f, 9.0f)
                    .sound(SoundType.CHAIN).noOcclusion().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    /** Where the lowered arm of a drop-arm barrier lies (put down by the post, drawn by it). */
    public static final DeferredBlock<de.modernarms.fob.BoomArmBlock> BOOM_ARM = REGISTER.registerBlock("boom_arm",
            de.modernarms.fob.BoomArmBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2.0f, 6.0f)
                    .sound(SoundType.METAL).noOcclusion().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    /** Floodlight head for the masts of the base: lit at night while the generator runs. */
    public static final DeferredBlock<de.modernarms.fob.FloodlightBlock> FLOODLIGHT = REGISTER.registerBlock("floodlight",
            de.modernarms.fob.FloodlightBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f, 4.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(de.modernarms.fob.FloodlightBlock.LIT) ? 15 : 0));
    /** Diesel generator set: the power supply of the base, feeding the floodlights. */
    public static final DeferredBlock<de.modernarms.fob.GeneratorBlock> GENERATOR = REGISTER.registerBlock("generator",
            de.modernarms.fob.GeneratorBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(de.modernarms.fob.GeneratorBlock.LIT) ? 4 : 0));
    /** Radio of an outpost: its state and supply runs; while it stands the outpost works. */
    public static final DeferredBlock<de.modernarms.fob.OutpostRadioBlock> OUTPOST_RADIO = REGISTER.registerBlock("outpost_radio",
            de.modernarms.fob.OutpostRadioBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());
    /** Vehicle terminal of the motor pool: builds vehicles into the bays and fits upgrades. */
    public static final DeferredBlock<de.modernarms.fob.VehicleTerminalBlock> VEHICLE_TERMINAL = REGISTER.registerBlock("vehicle_terminal",
            de.modernarms.fob.VehicleTerminalBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());
    /** T-wall (Bremer wall): precast concrete blast wall panels, the base one with the foot. */
    public static final DeferredBlock<de.modernarms.fob.TWallBlock> T_WALL = REGISTER.registerBlock("t_wall",
            p -> new de.modernarms.fob.TWallBlock(p, false), BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(4.0f, 12.0f).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops());
    public static final DeferredBlock<de.modernarms.fob.TWallBlock> T_WALL_BASE = REGISTER.registerBlock("t_wall_base",
            p -> new de.modernarms.fob.TWallBlock(p, true), BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(4.0f, 12.0f).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops());
    /** Diesel pump of the base: fills jerry cans from the tank farm, or takes them in. */
    public static final DeferredBlock<de.modernarms.fob.FuelPumpBlock> FUEL_PUMP = REGISTER.registerBlock("fuel_pump",
            de.modernarms.fob.FuelPumpBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());
    /** Ring target of the shooting range: scores the hits on it. */
    public static final DeferredBlock<de.modernarms.fob.RangeTargetBlock> RANGE_TARGET = REGISTER.registerBlock("range_target",
            de.modernarms.fob.RangeTargetBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f)
                    .sound(SoundType.WOOD).noOcclusion());
    /** Steel pipe of the refinery's pipe racks. */
    public static final DeferredBlock<de.modernarms.fob.PipeBlock> PIPE = REGISTER.registerBlock("pipe",
            de.modernarms.fob.PipeBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());
    /** Rotating warning light on the gate posts: turns while the base is on alarm. */
    public static final DeferredBlock<de.modernarms.fob.WarningLightBlock> WARNING_LIGHT = REGISTER.registerBlock("warning_light",
            de.modernarms.fob.WarningLightBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(1.5f, 4.0f)
                    .sound(SoundType.METAL).noOcclusion()
                    .lightLevel(s -> s.getValue(de.modernarms.fob.WarningLightBlock.LIT) ? 12 : 0));
    /** Alarm siren on the command post. */
    public static final DeferredBlock<de.modernarms.fob.SirenBlock> SIREN = REGISTER.registerBlock("siren",
            de.modernarms.fob.SirenBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f, 6.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());
    // ------------------------------------------------------------------ furniture for the base (de.modernarms.deco)
    private static BlockBehaviour.Properties deco(MapColor c, SoundType t) {
        return BlockBehaviour.Properties.of().mapColor(c).strength(1.5f, 3.0f).sound(t).noOcclusion();
    }

    public static final DeferredBlock<de.modernarms.deco.DecoBlock> CAMO_NET = REGISTER.registerBlock("camo_netting",
            p -> new de.modernarms.deco.DecoBlock(p, 0, 15, 0, 16, 16, 16), deco(MapColor.COLOR_GREEN, SoundType.WOOL).noCollission().strength(0.4f));
    public static final DeferredBlock<de.modernarms.deco.DecoBlock> ANTENNA = REGISTER.registerBlock("antenna",
            p -> new de.modernarms.deco.DecoBlock(p, 6, 0, 6, 10, 16, 10), deco(MapColor.METAL, SoundType.METAL));
    public static final DeferredBlock<de.modernarms.deco.DecoBlock> FIELD_COT = REGISTER.registerBlock("field_cot",
            p -> new de.modernarms.deco.DecoBlock(p, 1, 0, 0, 15, 7, 16), deco(MapColor.COLOR_GREEN, SoundType.WOOL));
    public static final DeferredBlock<de.modernarms.deco.ChairBlock> FOLDING_CHAIR = REGISTER.registerBlock("folding_chair",
            de.modernarms.deco.ChairBlock::new, deco(MapColor.COLOR_GREEN, SoundType.METAL));
    public static final DeferredBlock<de.modernarms.deco.MapTableBlock> MAP_TABLE = REGISTER.registerBlock("map_table",
            de.modernarms.deco.MapTableBlock::new, deco(MapColor.WOOD, SoundType.WOOD));
    public static final DeferredBlock<de.modernarms.deco.RadioDeskBlock> RADIO_DESK = REGISTER.registerBlock("radio_desk",
            de.modernarms.deco.RadioDeskBlock::new, deco(MapColor.WOOD, SoundType.WOOD));
    public static final DeferredBlock<de.modernarms.deco.VariantDecoBlock> PICTOGRAM_SIGN = REGISTER.registerBlock("pictogram_sign",
            de.modernarms.deco.VariantDecoBlock::sign, deco(MapColor.METAL, SoundType.METAL).noCollission());
    public static final DeferredBlock<de.modernarms.deco.VariantDecoBlock> OIL_DRUM = REGISTER.registerBlock("oil_drum",
            de.modernarms.deco.VariantDecoBlock::drum, deco(MapColor.METAL, SoundType.METAL));
    public static final DeferredBlock<de.modernarms.deco.StorageDecoBlock> LOCKER = REGISTER.registerBlock("locker",
            p -> new de.modernarms.deco.StorageDecoBlock(p, "block.modernarms.locker", 1, 0, 3, 15, 16, 16), deco(MapColor.COLOR_GREEN, SoundType.METAL));
    public static final DeferredBlock<de.modernarms.deco.StorageDecoBlock> AMMO_BOXES = REGISTER.registerBlock("ammo_boxes",
            p -> new de.modernarms.deco.StorageDecoBlock(p, "block.modernarms.ammo_boxes", 1, 0, 1, 15, 14, 15), deco(MapColor.COLOR_GREEN, SoundType.WOOD));
    public static final java.util.List<DeferredBlock<? extends net.minecraft.world.level.block.Block>> DECO = java.util.List.of(
            CAMO_NET, ANTENNA, FIELD_COT, FOLDING_CHAIR, MAP_TABLE, RADIO_DESK, PICTOGRAM_SIGN, OIL_DRUM, LOCKER, AMMO_BOXES);

    // ------------------------------------------------------------------ abandoned installations (de.modernarms.ruin)
    public static final DeferredBlock<de.modernarms.ruin.VaultDoorBlock> VAULT_DOOR = REGISTER.registerBlock("vault_door",
            de.modernarms.ruin.VaultDoorBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(-1.0f, 3600000.0f)
                    .sound(SoundType.NETHERITE_BLOCK).noLootTable());
    public static final DeferredBlock<de.modernarms.ruin.FacilityLampBlock> FACILITY_LAMP = REGISTER.registerBlock("facility_lamp",
            de.modernarms.ruin.FacilityLampBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.0f, 3.0f)
                    .sound(SoundType.LANTERN).noOcclusion());
    public static final DeferredBlock<de.modernarms.ruin.EmergencyGeneratorBlock> EMERGENCY_GENERATOR = REGISTER.registerBlock("emergency_generator",
            de.modernarms.ruin.EmergencyGeneratorBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());

    /** Loudspeaker: announcements and music of the base. */
    public static final DeferredBlock<de.modernarms.fob.LoudspeakerBlock> LOUDSPEAKER = REGISTER.registerBlock("loudspeaker",
            de.modernarms.fob.LoudspeakerBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0f, 6.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());
    public static final DeferredBlock<de.modernarms.fob.FobCommandBlock> FOB_COMMAND = REGISTER.registerBlock("fob_command",
            de.modernarms.fob.FobCommandBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(2.5f)
                    .sound(SoundType.WOOD).noOcclusion());

    public static final net.neoforged.neoforge.registries.DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, ModernArms.MODID);
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.block.ClaymoreBlockEntity>> CLAYMORE_BE =
            BLOCK_ENTITIES.register("claymore", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.block.ClaymoreBlockEntity::new, CLAYMORE.get()).build(null));

    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.explosive.AtMineBlockEntity>> AT_MINE_BE =
            BLOCK_ENTITIES.register("at_mine", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.explosive.AtMineBlockEntity::new, AT_MINE.get()).build(null));

    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.deco.StorageDecoBlockEntity>> DECO_STORAGE_BE =
            BLOCK_ENTITIES.register("deco_storage", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.deco.StorageDecoBlockEntity::new, LOCKER.get(), AMMO_BOXES.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.fob.LoudspeakerBlockEntity>> LOUDSPEAKER_BE =
            BLOCK_ENTITIES.register("loudspeaker", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.fob.LoudspeakerBlockEntity::new, LOUDSPEAKER.get()).build(null));

    public static final DeferredBlock<de.modernarms.supply.SupplyCrateBlock> SUPPLY_CRATE = REGISTER.registerBlock("supply_crate",
            de.modernarms.supply.SupplyCrateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .instrument(NoteBlockInstrument.BASS).strength(2.5f).sound(SoundType.WOOD));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.supply.SupplyCrateBlockEntity>> SUPPLY_CRATE_BE =
            BLOCK_ENTITIES.register("supply_crate", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.supply.SupplyCrateBlockEntity::new, SUPPLY_CRATE.get()).build(null));

    /** Turns biomass into diesel while heated. */
    public static final DeferredBlock<de.modernarms.vehicle.RefineryBlock> REFINERY = REGISTER.registerBlock("refinery",
            de.modernarms.vehicle.RefineryBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT) ? 11 : 0));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.vehicle.RefineryBlockEntity>> REFINERY_BE =
            BLOCK_ENTITIES.register("refinery", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.vehicle.RefineryBlockEntity::new, REFINERY.get()).build(null));

    /** Presses picked-up brass into fresh rounds. */
    public static final DeferredBlock<de.modernarms.reload.ReloadingPressBlock> RELOADING_PRESS = REGISTER.registerBlock("reloading_press",
            de.modernarms.reload.ReloadingPressBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0f)
                    .sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());

    /** Recruit soldiers for emeralds. */
    public static final DeferredBlock<de.modernarms.soldier.BarracksBlock> BARRACKS = REGISTER.registerBlock("barracks",
            de.modernarms.soldier.BarracksBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .instrument(NoteBlockInstrument.BASS).strength(2.5f).sound(SoundType.WOOD));

    /** Ground control station: flies a drone from a distance. */
    public static final DeferredBlock<de.modernarms.vehicle.DroneTerminalBlock> DRONE_TERMINAL = REGISTER.registerBlock("drone_terminal",
            de.modernarms.vehicle.DroneTerminalBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3f).sound(SoundType.METAL).noOcclusion().lightLevel(st -> 5));

    /** Radio set in a mercenary base's command post: runs the garrison, cannot be broken while the base holds. */
    public static final DeferredBlock<de.modernarms.base.BaseCommandBlock> BASE_COMMAND = REGISTER.registerBlock("base_command",
            de.modernarms.base.BaseCommandBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .strength(3f, 1200f).sound(SoundType.METAL).noOcclusion().lightLevel(st -> 4));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.base.BaseCommandBlockEntity>> BASE_COMMAND_BE =
            BLOCK_ENTITIES.register("base_command", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.base.BaseCommandBlockEntity::new, BASE_COMMAND.get()).build(null));

    /** Foot of a flag point: whoever holds the ground round it raises their flag. */
    public static final DeferredBlock<de.modernarms.base.FlagBlock> FLAG = REGISTER.registerBlock("flag",
            de.modernarms.base.FlagBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(3f, 600f).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops());
    /** The pole above a {@link #FLAG}, with the flag on it (no item: it comes and goes with the foot). */
    public static final DeferredBlock<de.modernarms.base.FlagPoleBlock> FLAG_POLE = REGISTER.registerBlock("flag_pole",
            de.modernarms.base.FlagPoleBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3f, 600f).sound(SoundType.METAL).noOcclusion().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.base.FlagBlockEntity>> FLAG_BE =
            BLOCK_ENTITIES.register("flag", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.base.FlagBlockEntity::new, FLAG.get()).build(null));

    /** Ammunition crate: tops up rounds, grenades and rockets from its stock. */
    public static final DeferredBlock<de.modernarms.logistics.AmmoCrateBlock> AMMO_CRATE = REGISTER.registerBlock("ammo_crate",
            de.modernarms.logistics.AmmoCrateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .instrument(NoteBlockInstrument.BASS).strength(2.0f, 3.0f).sound(SoundType.WOOD).noOcclusion().noLootTable());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.logistics.AmmoCrateBlockEntity>> AMMO_CRATE_BE =
            BLOCK_ENTITIES.register("ammo_crate", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.logistics.AmmoCrateBlockEntity::new, AMMO_CRATE.get()).build(null));

    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.fob.SlidingGateBlockEntity>> SLIDING_GATE_BE =
            BLOCK_ENTITIES.register("sliding_gate", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.fob.SlidingGateBlockEntity::new, SLIDING_GATE.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.fob.BoomBarrierBlockEntity>> BOOM_BARRIER_BE =
            BLOCK_ENTITIES.register("boom_barrier", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.fob.BoomBarrierBlockEntity::new, BOOM_BARRIER.get()).build(null));

    /** Missile silo: the door (drawn by its drive), the drive, the launch stand, the launch console. */
    public static final DeferredBlock<de.modernarms.silo.SiloLidBlock> SILO_LID = REGISTER.registerBlock("silo_lid",
            de.modernarms.silo.SiloLidBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(-1.0f, 3600000f)
                    .noLootTable().noOcclusion().sound(SoundType.STONE));
    public static final DeferredBlock<de.modernarms.silo.SiloHatchBlock> SILO_HATCH = REGISTER.registerBlock("silo_hatch",
            de.modernarms.silo.SiloHatchBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(50f, 1200f)
                    .noLootTable().sound(SoundType.METAL).requiresCorrectToolForDrops());
    public static final DeferredBlock<de.modernarms.silo.SiloPadBlock> SILO_PAD = REGISTER.registerBlock("silo_pad",
            de.modernarms.silo.SiloPadBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(50f, 1200f)
                    .noLootTable().sound(SoundType.METAL).requiresCorrectToolForDrops());
    public static final DeferredBlock<de.modernarms.silo.LaunchConsoleBlock> LAUNCH_CONSOLE = REGISTER.registerBlock("launch_console",
            de.modernarms.silo.LaunchConsoleBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3.0f, 6.0f)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops());
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.silo.SiloHatchBlockEntity>> SILO_HATCH_BE =
            BLOCK_ENTITIES.register("silo_hatch", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.silo.SiloHatchBlockEntity::new, SILO_HATCH.get()).build(null));
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.silo.SiloBlockEntity>> SILO_BE =
            BLOCK_ENTITIES.register("silo", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.silo.SiloBlockEntity::new, SILO_PAD.get()).build(null));

    private ModBlocks() {}
}
