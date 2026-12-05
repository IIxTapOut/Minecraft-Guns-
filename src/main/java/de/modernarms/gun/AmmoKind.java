package de.modernarms.gun;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Ammunition variants. Each has a clear use:
 * <ul>
 *     <li>BALL - standard full metal jacket, the all-rounder.</li>
 *     <li>AP - hardened steel core: much better against armour, punches through one block of wood or other soft
 *     material, but a little less damage against unarmoured targets.</li>
 *     <li>TRACER - burns a bright trail so you can see where your rounds go at long range, and can set flammable
 *     targets alight.</li>
 *     <li>SLUG - one heavy lead projectile from a shotgun instead of 8 pellets: accurate and deadly up to ~45 m.</li>
 * </ul>
 */
public enum AmmoKind {
    BALL("", 1.0f, 0.0f),
    AP("ap", 0.9f, 0.3f),
    TRACER("tracer", 0.95f, 0.0f),
    SLUG("slug", 1.0f, 0.2f);

    public static final Codec<AmmoKind> CODEC = Codec.STRING.xmap(AmmoKind::byId, AmmoKind::id);
    public static final StreamCodec<ByteBuf, AmmoKind> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(i -> values()[Math.max(0, Math.min(values().length - 1, i))], AmmoKind::ordinal);

    private final String id;
    private final float damageMult;
    private final float armorPenBonus;

    AmmoKind(String id, float damageMult, float armorPenBonus) {
        this.id = id;
        this.damageMult = damageMult;
        this.armorPenBonus = armorPenBonus;
    }

    public String id() {
        return id;
    }

    /** Lang key suffix, "ball" for the standard round. */
    public String key() {
        return id.isEmpty() ? "ball" : id;
    }

    public float damageMult() {
        return damageMult;
    }

    public float armorPenBonus() {
        return armorPenBonus;
    }

    public static AmmoKind byId(String id) {
        for (AmmoKind k : values()) if (k.id.equals(id)) return k;
        return BALL;
    }

    /** Which variants exist for a caliber. */
    public boolean availableFor(Caliber c) {
        return switch (this) {
            case BALL -> true;
            case AP -> c == Caliber.C556 || c == Caliber.C762X39 || c == Caliber.C762X54R || c == Caliber.C762X51
                    || c == Caliber.C50BMG || c == Caliber.C57X28 || c == Caliber.C46X30 || c == Caliber.C545X39 || c == Caliber.C338LM;
            case TRACER -> c == Caliber.C556 || c == Caliber.C762X39 || c == Caliber.C762X54R || c == Caliber.C762X51
                    || c == Caliber.C50BMG || c == Caliber.C545X39 || c == Caliber.C338LM;
            case SLUG -> c == Caliber.G12;
        };
    }

    /** Item id of this variant for a caliber, e.g. ammo_556_ap. */
    public String itemId(Caliber c) {
        return id.isEmpty() ? c.itemId() : c.itemId() + "_" + id;
    }
}
