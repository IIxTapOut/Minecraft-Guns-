package de.modernarms.gun;

import de.modernarms.attachment.AttachmentType;
import de.modernarms.item.GunItem;
import de.modernarms.registry.ModComponents;
import net.minecraft.world.item.ItemStack;

/** Effective values after attachments have been applied. */
public final class GunHelper {
    private GunHelper() {}

    public static GunStats stats(ItemStack stack) {
        return stack.getItem() instanceof GunItem g ? g.stats() : null;
    }

    public static GunData data(ItemStack stack) {
        GunData d = stack.get(ModComponents.GUN_DATA.get());
        return d == null ? GunData.EMPTY : d;
    }

    public static void setData(ItemStack stack, GunData data) {
        stack.set(ModComponents.GUN_DATA.get(), data);
    }

    public static int capacity(GunStats s, GunData d) {
        int cap = s.magazine();
        if (d.has(AttachmentType.EXTENDED_MAG)) {
            cap = s.singleShellReload() ? cap + 2 : Math.round(cap * 1.5f);
        }
        return cap;
    }

    public static int reloadTicks(GunStats s, GunData d, boolean empty) {
        float t = s.reloadTicks() + (empty ? s.emptyReloadExtraTicks() : 0);
        if (d.has(AttachmentType.EXTENDED_MAG) && !s.singleShellReload()) t *= 1.15f;
        return Math.max(1, Math.round(t));
    }

    /** Quiet shot: a fitted suppressor or one built into the gun (whose stats already account for it). */
    public static boolean suppressed(GunStats s, GunData d) {
        return d.has(AttachmentType.SUPPRESSOR) || Guns.INTEGRALLY_SUPPRESSED.contains(s.id());
    }

    public static float damage(GunStats s, GunData d) {
        return s.damage() * (d.has(AttachmentType.SUPPRESSOR) ? 0.9f : 1f);
    }

    public static float zoom(GunStats s, GunData d) {
        if (d.has(AttachmentType.ACOG)) return 4f;
        if (d.has(AttachmentType.VARIABLE_SCOPE)) return 4f; // client picks 2-8x with the mouse wheel
        if (d.has(AttachmentType.RED_DOT)) return Math.max(s.adsZoom(), 1.4f);
        return s.adsZoom();
    }

    public static boolean scoped(GunStats s, GunData d) {
        return s.builtInScope() || d.has(AttachmentType.ACOG) || d.has(AttachmentType.VARIABLE_SCOPE);
    }

    public static int aimTicks(GunStats s, GunData d) {
        int t = s.aimTicks();
        if (d.has(AttachmentType.ACOG)) t += 3;
        else if (d.has(AttachmentType.VARIABLE_SCOPE)) t += 4;
        else if (d.has(AttachmentType.RED_DOT)) t = Math.max(2, t - 1);
        if (d.has(AttachmentType.BIPOD)) t += 2;
        return t;
    }

    /** A bipod only helps when the shooter is crouched and not moving (braced). */
    public static boolean braced(GunData d, boolean crouching, boolean moving) {
        return d.has(AttachmentType.BIPOD) && crouching && !moving;
    }

    public static float recoilMultiplier(GunData d, boolean braced) {
        float m = braced ? 0.4f : 1f;
        if (d.has(AttachmentType.GRIP)) m *= 0.7f;
        if (d.has(AttachmentType.SUPPRESSOR)) m *= 0.85f;
        return m;
    }

    /**
     * Spread cone in degrees.
     * @param aim 0..1 aim progress
     */
    public static float spread(GunStats s, GunData d, float aim, boolean moving, boolean sprinting,
                               boolean airborne, boolean crouching) {
        float hip = s.hipSpread();
        if (d.has(AttachmentType.GRIP)) hip *= 0.8f;
        if (d.has(AttachmentType.LASER)) hip *= 0.6f;
        float ads = s.adsSpread();
        if (d.has(AttachmentType.VARIABLE_SCOPE)) ads *= 0.4f;
        else if (d.has(AttachmentType.ACOG)) ads *= 0.5f;
        else if (d.has(AttachmentType.RED_DOT)) ads *= 0.7f;
        float spread = hip + (ads - hip) * aim;
        if (s.gunClass() == GunClass.SHOTGUN) spread = Math.max(spread, ads);
        if (airborne) spread *= 2f;
        else if (sprinting) spread *= 1.8f;
        else if (moving) spread *= 1.35f;
        if (crouching && !airborne) spread *= s.gunClass() == GunClass.LMG ? 0.5f : 0.75f;
        if (braced(d, crouching && !airborne, moving)) spread *= 0.5f;
        // snipers are wildly inaccurate unscoped
        return spread;
    }
}
