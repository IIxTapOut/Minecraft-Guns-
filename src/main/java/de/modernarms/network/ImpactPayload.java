package de.modernarms.network;

import de.modernarms.ModernArms;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A bullet hit a block: the client puts a bullet hole decal there. */
public record ImpactPayload(Vec3 pos, BlockPos block, byte face, float size, byte surface) implements CustomPacketPayload {
    public static final Type<ImpactPayload> TYPE = new Type<>(ModernArms.id("impact"));
    private static final StreamCodec<ByteBuf, Vec3> VEC3 = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new);
    public static final StreamCodec<ByteBuf, ImpactPayload> CODEC = StreamCodec.composite(
            VEC3, ImpactPayload::pos,
            BlockPos.STREAM_CODEC, ImpactPayload::block,
            ByteBufCodecs.BYTE, ImpactPayload::face,
            ByteBufCodecs.FLOAT, ImpactPayload::size,
            ByteBufCodecs.BYTE, ImpactPayload::surface,
            ImpactPayload::new);

    /** How a surface reacts to a hit. */
    public enum Surface {
        METAL(true), STONE(true), WOOD(true), SOFT(false), OTHER(true);

        public final boolean decal;

        Surface(boolean decal) {
            this.decal = decal;
        }

        public static Surface of(BlockState state) {
            SoundType st = state.getSoundType();
            if (st == SoundType.METAL || st == SoundType.ANVIL || st == SoundType.CHAIN || st == SoundType.COPPER
                    || st == SoundType.LANTERN || st == SoundType.NETHERITE_BLOCK || st == SoundType.HEAVY_CORE) return METAL;
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || st == SoundType.WOOD || st == SoundType.BAMBOO_WOOD
                    || st == SoundType.CHERRY_WOOD || st == SoundType.NETHER_WOOD) return WOOD;
            if (st == SoundType.GRAVEL || st == SoundType.SAND || st == SoundType.GRASS || st == SoundType.ROOTED_DIRT
                    || st == SoundType.SNOW || st == SoundType.WOOL || st == SoundType.MUD || st == SoundType.SLIME_BLOCK
                    || st == SoundType.MOSS || st == SoundType.HONEY_BLOCK || st == SoundType.POWDER_SNOW
                    || state.is(BlockTags.LEAVES) || state.is(BlockTags.DIRT)) return SOFT;
            if (st == SoundType.STONE || st == SoundType.DEEPSLATE || st == SoundType.DEEPSLATE_BRICKS || st == SoundType.TUFF
                    || st == SoundType.POLISHED_DEEPSLATE || st == SoundType.CALCITE || st == SoundType.NETHER_BRICKS
                    || st == SoundType.MUD_BRICKS || st == SoundType.BASALT || st == SoundType.NETHERRACK
                    || st == SoundType.STONE || st == SoundType.AMETHYST || st == SoundType.DRIPSTONE_BLOCK) return STONE;
            return OTHER;
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
