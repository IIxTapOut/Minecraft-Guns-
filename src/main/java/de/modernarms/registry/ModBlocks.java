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

    private ModBlocks() {}
}
