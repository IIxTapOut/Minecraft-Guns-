package de.modernarms.gun;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.modernarms.attachment.AttachmentSlot;
import de.modernarms.attachment.AttachmentType;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/** Per-stack gun state stored as a data component. */
public record GunData(int ammo, FireMode fireMode, List<AttachmentType> attachments) {
    public static final GunData EMPTY = new GunData(0, FireMode.SEMI, List.of());

    public static final Codec<GunData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("ammo", 0).forGetter(GunData::ammo),
            FireMode.CODEC.optionalFieldOf("fire_mode", FireMode.SEMI).forGetter(GunData::fireMode),
            AttachmentType.CODEC.listOf().optionalFieldOf("attachments", List.of()).forGetter(GunData::attachments)
    ).apply(i, GunData::new));

    public static final StreamCodec<ByteBuf, GunData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GunData::ammo,
            FireMode.STREAM_CODEC, GunData::fireMode,
            ByteBufCodecs.VAR_INT.map(i -> AttachmentType.values()[i], AttachmentType::ordinal)
                    .apply(ByteBufCodecs.list()), GunData::attachments,
            GunData::new);

    public GunData withAmmo(int a) {
        return new GunData(a, fireMode, attachments);
    }

    public GunData withFireMode(FireMode m) {
        return new GunData(ammo, m, attachments);
    }

    public boolean has(AttachmentType t) {
        return attachments.contains(t);
    }

    public AttachmentType inSlot(AttachmentSlot slot) {
        for (AttachmentType t : attachments) if (t.slot() == slot) return t;
        return null;
    }

    /** Returns a copy with the attachment installed (replacing whatever was in that slot). */
    public GunData withAttachment(AttachmentType t) {
        List<AttachmentType> list = new ArrayList<>();
        for (AttachmentType a : attachments) if (a.slot() != t.slot()) list.add(a);
        list.add(t);
        list.sort(Enum::compareTo);
        return new GunData(ammo, fireMode, List.copyOf(list));
    }

    public GunData withoutAttachments() {
        return new GunData(ammo, fireMode, List.of());
    }
}
