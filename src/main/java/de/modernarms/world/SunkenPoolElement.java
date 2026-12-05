package de.modernarms.world;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.modernarms.registry.ModWorldgen;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.Optional;

/**
 * A single-template pool element whose ground level is not the bottom layer of the template.
 * Terrain adaptation (beard) then fills the ground up to that level and clears it above, so a
 * structure can have rooms below ground (a bunker basement) that stay buried in solid earth.
 */
public class SunkenPoolElement extends SinglePoolElement {
    public static final MapCodec<SunkenPoolElement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            templateCodec(), processorsCodec(), projectionCodec(), overrideLiquidSettingsCodec(),
            Codec.intRange(0, 64).fieldOf("ground_level_delta").forGetter(e -> e.groundLevelDelta)
    ).apply(i, SunkenPoolElement::new));

    private final int groundLevelDelta;

    protected SunkenPoolElement(Either<ResourceLocation, StructureTemplate> template, Holder<StructureProcessorList> processors,
                                StructureTemplatePool.Projection projection, Optional<LiquidSettings> liquid, int groundLevelDelta) {
        super(template, processors, projection, liquid);
        this.groundLevelDelta = groundLevelDelta;
    }

    @Override
    public int getGroundLevelDelta() {
        return groundLevelDelta;
    }

    @Override
    public StructurePoolElementType<?> getType() {
        return ModWorldgen.SUNKEN_ELEMENT.get();
    }

    @Override
    public String toString() {
        return "Sunken[" + template + "]";
    }
}
