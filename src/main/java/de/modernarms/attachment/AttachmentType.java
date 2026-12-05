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
 *   <li>VARIABLE_SCOPE – 2-8x zoom adjustable with the mouse wheel, -60% ADS spread, slow aiming (rifles, LMGs)</li>
 *   <li>BIPOD    – when crouching and standing still: -60% recoil, -50% spread; slower aiming</li>
 *   <li>FLASHLIGHT – lights up what you point at (toggle with L)</li>
 *   <li>LASER    – -40% hip-fire spread, visible aiming dot</li>
 * </ul>
 */
public enum AttachmentType {
    RED_DOT("red_dot", AttachmentSlot.OPTIC),
    ACOG("acog", AttachmentSlot.OPTIC),
    SUPPRESSOR("suppressor", AttachmentSlot.MUZZLE),
    GRIP("grip", AttachmentSlot.UNDERBARREL),
    EXTENDED_MAG("extended_mag", AttachmentSlot.MAGAZINE),
    VARIABLE_SCOPE("variable_scope", AttachmentSlot.OPTIC),
    BIPOD("bipod", AttachmentSlot.UNDERBARREL),
    FLASHLIGHT("flashlight", AttachmentSlot.SIDE),
    LASER("laser", AttachmentSlot.SIDE);

    public static final Codec<AttachmentType> CODEC = Codec.STRING.xmap(AttachmentType::byId, AttachmentType::id);

    private final String id;
    private final AttachmentSlot slot;

    AttachmentType(String id, AttachmentSlot slot) {
        this.id = id;
        this.slot = slot;
    }

    public String id() { return id; }

    public AttachmentSlot slot() { return slot; }

    /** Whether this attachment fits a gun at all (slot present and sensible for the weapon class). */
    public boolean fits(de.modernarms.gun.GunStats s) {
        if (!s.slots().contains(slot)) return false;
        de.modernarms.gun.GunClass c = s.gunClass();
        return switch (this) {
            case ACOG -> c != de.modernarms.gun.GunClass.PISTOL && c != de.modernarms.gun.GunClass.SHOTGUN;
            case VARIABLE_SCOPE -> c == de.modernarms.gun.GunClass.RIFLE || c == de.modernarms.gun.GunClass.LMG;
            case GRIP -> c == de.modernarms.gun.GunClass.PISTOL || c == de.modernarms.gun.GunClass.SMG
                    || c == de.modernarms.gun.GunClass.RIFLE || c == de.modernarms.gun.GunClass.SHOTGUN;
            case BIPOD -> c == de.modernarms.gun.GunClass.RIFLE || c == de.modernarms.gun.GunClass.SNIPER
                    || c == de.modernarms.gun.GunClass.LMG;
            default -> true;
        };
    }

    public static AttachmentType byId(String id) {
        for (AttachmentType t : values()) if (t.id.equals(id)) return t;
        return RED_DOT;
    }
}
