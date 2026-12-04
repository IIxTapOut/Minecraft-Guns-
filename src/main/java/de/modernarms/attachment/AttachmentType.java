package de.modernarms.attachment;

import com.mojang.serialization.Codec;

/**
 * Every attachment has a real gameplay purpose:
 * <ul>
 *   <li>RED_DOT  – slight zoom, much tighter ADS spread, fast aiming</li>
 *   <li>ACOG     – 4x scope with overlay, very tight ADS spread, slower aiming</li>
 *   <li>SUPPRESSOR – much quieter shots, no muzzle flash, no reveal glow, -10% damage, -15% recoil</li>
 *   <li>GRIP     – -30% recoil, -20% hip spread</li>
 *   <li>EXTENDED_MAG – +50% magazine capacity, +15% reload time</li>
 * </ul>
 */
public enum AttachmentType {
    RED_DOT("red_dot", AttachmentSlot.OPTIC),
    ACOG("acog", AttachmentSlot.OPTIC),
    SUPPRESSOR("suppressor", AttachmentSlot.MUZZLE),
    GRIP("grip", AttachmentSlot.UNDERBARREL),
    EXTENDED_MAG("extended_mag", AttachmentSlot.MAGAZINE);

    public static final Codec<AttachmentType> CODEC = Codec.STRING.xmap(AttachmentType::byId, AttachmentType::id);

    private final String id;
    private final AttachmentSlot slot;

    AttachmentType(String id, AttachmentSlot slot) {
        this.id = id;
        this.slot = slot;
    }

    public String id() { return id; }

    public AttachmentSlot slot() { return slot; }

    public static AttachmentType byId(String id) {
        for (AttachmentType t : values()) if (t.id.equals(id)) return t;
        return RED_DOT;
    }
}
