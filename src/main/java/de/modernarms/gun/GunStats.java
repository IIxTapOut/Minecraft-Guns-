package de.modernarms.gun;

import de.modernarms.attachment.AttachmentSlot;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Immutable stat block for a gun. Damage is in half-hearts (vanilla health points).
 * Angles in degrees, times in ticks, velocity in m/s (real value), ranges in blocks.
 */
public record GunStats(
        String id,
        GunClass gunClass,
        Caliber caliber,
        float damage,
        int rpm,
        int magazine,
        List<FireMode> fireModes,
        float muzzleVelocity,
        float recoilVertical,
        float recoilHorizontal,
        float hipSpread,
        float adsSpread,
        int reloadTicks,
        int emptyReloadExtraTicks,
        boolean singleShellReload,
        float effectiveRange,
        int pellets,
        float headshotMultiplier,
        float armorPenetration,
        float adsZoom,
        boolean builtInScope,
        int aimTicks,
        Set<AttachmentSlot> slots,
        float moveSpeedPenalty,
        boolean boltAction,
        boolean pumpAction,
        boolean breakAction,
        float soundVolume,
        float knockback,
        boolean disposable
) {
    public static Builder builder(String id, GunClass cls, Caliber cal) {
        return new Builder(id, cls, cal);
    }

    /** Ticks between two shots as a fractional value (allows 900 rpm on a 20 tps server). */
    public float ticksPerShot() {
        return 1200f / rpm;
    }

    public static final class Builder {
        private final String id;
        private final GunClass cls;
        private final Caliber cal;
        private float damage = 5;
        private int rpm = 600;
        private int magazine = 30;
        private List<FireMode> modes = List.of(FireMode.SEMI);
        private float velocity = 400;
        private float recoilV = 1.5f, recoilH = 0.5f;
        private float hipSpread = 3f, adsSpread = 0.5f;
        private int reload = 40, emptyExtra = 10;
        private boolean singleShell = false;
        private float range = 40;
        private int pellets = 1;
        private float headshot = 1.5f;
        private float ap = 0.1f;
        private float zoom = 1.2f;
        private boolean scope = false;
        private int aimTicks = 5;
        private Set<AttachmentSlot> slots = EnumSet.allOf(AttachmentSlot.class);
        private float movePenalty = 0f;
        private boolean bolt = false, pump = false, breaks = false;
        private float volume = 4f;
        private float knockback = 0.05f;
        private boolean disposable = false;

        private Builder(String id, GunClass cls, Caliber cal) {
            this.id = id;
            this.cls = cls;
            this.cal = cal;
        }

        public Builder damage(float d) { damage = d; return this; }
        public Builder rpm(int r) { rpm = r; return this; }
        public Builder mag(int m) { magazine = m; return this; }
        public Builder modes(FireMode... m) { modes = List.of(m); return this; }
        public Builder velocity(float v) { velocity = v; return this; }
        public Builder recoil(float v, float h) { recoilV = v; recoilH = h; return this; }
        public Builder spread(float hip, float ads) { hipSpread = hip; adsSpread = ads; return this; }
        public Builder reload(int ticks, int emptyExtra) { reload = ticks; this.emptyExtra = emptyExtra; return this; }
        public Builder singleShellReload(int perShell) { singleShell = true; reload = perShell; emptyExtra = 0; return this; }
        public Builder range(float r) { range = r; return this; }
        public Builder pellets(int p) { pellets = p; return this; }
        public Builder headshot(float h) { headshot = h; return this; }
        public Builder armorPen(float a) { ap = a; return this; }
        public Builder zoom(float z) { zoom = z; return this; }
        public Builder scope(float z) { zoom = z; scope = true; return this; }
        public Builder aimTicks(int t) { aimTicks = t; return this; }
        public Builder slots(AttachmentSlot... s) {
            slots = s.length == 0 ? EnumSet.noneOf(AttachmentSlot.class) : EnumSet.copyOf(List.of(s));
            return this;
        }
        public Builder movePenalty(float p) { movePenalty = p; return this; }
        public Builder boltAction() { bolt = true; return this; }
        public Builder pumpAction() { pump = true; return this; }
        /** Break-open action (double barrel): the barrels tip down, all chambers are refilled at once. */
        public Builder breakAction() { breaks = true; return this; }
        public Builder volume(float v) { volume = v; return this; }
        public Builder knockback(float k) { knockback = k; return this; }
        /** Single-shot tube that is thrown away after firing (comes loaded, cannot be reloaded). */
        public Builder disposable() { disposable = true; return this; }

        public GunStats build() {
            return new GunStats(id, cls, cal, damage, rpm, magazine, modes, velocity, recoilV, recoilH,
                    hipSpread, adsSpread, reload, emptyExtra, singleShell, range, pellets, headshot, ap,
                    zoom, scope, aimTicks, slots, movePenalty, bolt, pump, breaks, volume, knockback, disposable);
        }
    }
}
