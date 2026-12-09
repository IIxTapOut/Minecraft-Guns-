package de.modernarms.client;

/** Client-side transient weapon state. */
public final class ClientGunState {
    public static float aim, prevAim;
    public static boolean aimHeld, triggerSent, aimSent;
    public static float pendingPitch, pendingYaw;
    public static float kick, prevKick;
    public static int reloadTotal, reloadLeft;
    public static int hitMarker, hitMarkerMax = 6;
    public static boolean hitHeadshot, hitKill;
    public static float spreadVisual;
    /** Quick attachment menu: the hands fitting (install) or taking off an attachment, and its ticks. */
    public static int attachTotal, attachLeft;
    public static String attachType = "";
    public static boolean attachInstall;
    /** Ticks the fitted attachment stays drawn after the work, until the server's copy of the gun shows it. */
    public static int attachHold;
    /** Chosen magnification of the variable scope (2-8x). */
    public static float variableZoom = 4f;

    private ClientGunState() {}

    public static float aim(float partial) {
        return prevAim + (aim - prevAim) * partial;
    }

    public static float kick(float partial) {
        return prevKick + (kick - prevKick) * partial;
    }

    public static float reloadProgress(float partial) {
        if (reloadTotal <= 0 || reloadLeft <= 0) return 0f;
        return 1f - Math.max(0f, (reloadLeft - partial)) / reloadTotal;
    }

    public static float attachProgress(float partial) {
        if (attachTotal <= 0 || attachLeft <= 0) return 0f;
        return 1f - Math.max(0f, (attachLeft - partial)) / attachTotal;
    }

    public static void reset() {
        aim = prevAim = 0;
        pendingPitch = pendingYaw = 0;
        kick = prevKick = 0;
        reloadTotal = reloadLeft = 0;
        attachTotal = attachLeft = attachHold = 0;
    }
}
