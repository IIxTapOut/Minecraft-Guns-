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

    public static final net.neoforged.neoforge.registries.DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BLOCK_ENTITIES =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, ModernArms.MODID);
    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.block.ClaymoreBlockEntity>> CLAYMORE_BE =
            BLOCK_ENTITIES.register("claymore", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.block.ClaymoreBlockEntity::new, CLAYMORE.get()).build(null));

    public static final java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<de.modernarms.explosive.AtMineBlockEntity>> AT_MINE_BE =
            BLOCK_ENTITIES.register("at_mine", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder
                    .of(de.modernarms.explosive.AtMineBlockEntity::new, AT_MINE.get()).build(null));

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

    private ModBlocks() {}
}
