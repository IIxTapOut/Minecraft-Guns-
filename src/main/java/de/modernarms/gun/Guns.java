package de.modernarms.gun;

import de.modernarms.attachment.AttachmentSlot;

import java.util.LinkedHashMap;
import java.util.Map;

import static de.modernarms.attachment.AttachmentSlot.*;
import static de.modernarms.gun.Caliber.*;
import static de.modernarms.gun.FireMode.*;
import static de.modernarms.gun.GunClass.*;

/**
 * All weapons, tuned after their real counterparts (calibre, cyclic rate,
 * magazine, muzzle velocity). Damage is balanced for Minecraft: clearly stronger
 * than a bow, but armour still matters.
 */
public final class Guns {
    public static final Map<String, GunStats> ALL = new LinkedHashMap<>();

    // ---------------- Pistols ----------------
    public static final GunStats GLOCK_17 = add(GunStats.builder("glock_17", PISTOL, C9X19)
            .damage(5f).rpm(400).mag(17).modes(SEMI).velocity(375)
            .recoil(2.0f, 0.6f).spread(2.5f, 0.6f).reload(30, 8).range(30)
            .armorPen(0.10f).zoom(1.15f).aimTicks(3).slots(OPTIC, MUZZLE, MAGAZINE, SIDE)
            .volume(3f).build());

    public static final GunStats M1911 = add(GunStats.builder("m1911", PISTOL, C45ACP)
            .damage(6.5f).rpm(300).mag(7).modes(SEMI).velocity(255)
            .recoil(2.8f, 0.7f).spread(2.5f, 0.6f).reload(32, 8).range(25)
            .armorPen(0.10f).zoom(1.15f).aimTicks(3).slots(OPTIC, MUZZLE, MAGAZINE, SIDE)
            .volume(3f).knockback(0.08f).build());

    public static final GunStats DESERT_EAGLE = add(GunStats.builder("desert_eagle", PISTOL, C50AE)
            .damage(11f).rpm(150).mag(7).modes(SEMI).velocity(470)
            .recoil(6.0f, 1.5f).spread(3.0f, 0.8f).reload(40, 8).range(35)
            .armorPen(0.30f).zoom(1.15f).aimTicks(4).slots(OPTIC, MAGAZINE)
            .volume(5f).knockback(0.15f).build());

    /** Early survival revolver: no blueprint, round-by-round loading, hard hitting but slow to refill. */
    public static final GunStats SW_686 = add(GunStats.builder("sw_686", PISTOL, C357)
            .damage(8.5f).rpm(180).mag(6).modes(SEMI).velocity(440)
            .recoil(4.0f, 1.0f).spread(2.5f, 0.5f).singleShellReload(9).range(35)
            .armorPen(0.20f).zoom(1.15f).aimTicks(4).slots()
            .volume(5f).knockback(0.1f).build());

    /** HK P8 (USP): the Bundeswehr's service pistol, 15 rounds of 9 mm, a light and soft-shooting polymer frame. */
    public static final GunStats P8 = add(GunStats.builder("p8", PISTOL, C9X19)
            .damage(5f).rpm(420).mag(15).modes(SEMI).velocity(360)
            .recoil(1.8f, 0.5f).spread(2.3f, 0.55f).reload(30, 8).range(32)
            .armorPen(0.10f).zoom(1.15f).aimTicks(3).slots(OPTIC, MUZZLE, MAGAZINE, SIDE)
            .volume(3f).build());

    // ---------------- SMGs ----------------
    public static final GunStats MP5 = add(GunStats.builder("mp5", SMG, C9X19)
            .damage(4.5f).rpm(800).mag(30).modes(SEMI, BURST, AUTO).velocity(400)
            .recoil(0.9f, 0.4f).spread(3.0f, 0.7f).reload(50, 12).range(35)
            .armorPen(0.10f).zoom(1.25f).aimTicks(4).volume(3.5f).build());

    public static final GunStats UZI = add(GunStats.builder("uzi", SMG, C9X19)
            .damage(4f).rpm(600).mag(32).modes(SEMI, AUTO).velocity(400)
            .recoil(1.1f, 0.6f).spread(4.0f, 1.0f).reload(44, 10).range(25)
            .armorPen(0.10f).zoom(1.2f).aimTicks(4).slots(OPTIC, MUZZLE, MAGAZINE)
            .volume(3.5f).build());

    public static final GunStats P90 = add(GunStats.builder("p90", SMG, C57X28)
            .damage(4.5f).rpm(900).mag(50).modes(SEMI, AUTO).velocity(715)
            .recoil(0.7f, 0.35f).spread(3.0f, 0.6f).reload(64, 10).range(45)
            .armorPen(0.45f).zoom(1.25f).aimTicks(4).slots(OPTIC, MUZZLE, SIDE)
            .volume(3.5f).build());

    /** HK MP7: compact PDW, 4.6 mm armour piercing round, very fast and flat shooting. */
    public static final GunStats MP7 = add(GunStats.builder("mp7", SMG, C46X30)
            .damage(4.2f).rpm(950).mag(40).modes(SEMI, AUTO).velocity(735)
            .recoil(0.6f, 0.3f).spread(2.8f, 0.5f).reload(46, 12).range(45)
            .armorPen(0.5f).zoom(1.25f).aimTicks(4).volume(3.5f).build());

    /** HK MP5SD: integral suppressor around a ported barrel, subsonic and quiet, no muzzle attachment possible. */
    public static final GunStats MP5SD = add(GunStats.builder("mp5sd", SMG, C9X19)
            .damage(4.1f).rpm(700).mag(30).modes(SEMI, BURST, AUTO).velocity(285)
            .recoil(0.7f, 0.35f).spread(3.0f, 0.6f).reload(50, 12).range(30)
            .armorPen(0.08f).zoom(1.25f).aimTicks(5).slots(OPTIC, UNDERBARREL, MAGAZINE, SIDE)
            .volume(1.2f).build());

    // ---------------- Assault rifles ----------------
    public static final GunStats AK47 = add(GunStats.builder("ak47", RIFLE, C762X39)
            .damage(7f).rpm(600).mag(30).modes(SEMI, AUTO).velocity(715)
            .recoil(1.8f, 0.8f).spread(3.5f, 0.5f).reload(50, 14).range(60)
            .armorPen(0.30f).zoom(1.3f).aimTicks(6).volume(5f).knockback(0.08f).build());

    public static final GunStats M4A1 = add(GunStats.builder("m4a1", RIFLE, C556)
            .damage(6f).rpm(800).mag(30).modes(SEMI, BURST, AUTO).velocity(910)
            .recoil(1.1f, 0.45f).spread(3.0f, 0.35f).reload(46, 12).range(70)
            .armorPen(0.30f).zoom(1.3f).aimTicks(5).volume(5f).build());

    public static final GunStats AUG = add(GunStats.builder("aug", RIFLE, C556)
            .damage(6f).rpm(700).mag(30).modes(SEMI, AUTO).velocity(970)
            .recoil(1.0f, 0.4f).spread(3.0f, 0.3f).reload(52, 12).range(75)
            .armorPen(0.30f).scope(1.5f).aimTicks(6).slots(MUZZLE, UNDERBARREL, MAGAZINE, SIDE)
            .volume(5f).build());

    /** AK-74: the AK in 5.45 mm. The big muzzle brake keeps it flat, softer hitting than the 7.62. */
    public static final GunStats AK74 = add(GunStats.builder("ak74", RIFLE, C545X39)
            .damage(6.2f).rpm(650).mag(30).modes(SEMI, AUTO).velocity(900)
            .recoil(1.15f, 0.5f).spread(3.2f, 0.4f).reload(50, 14).range(70)
            .armorPen(0.35f).zoom(1.3f).aimTicks(6).volume(5f).build());

    /** HK G36: light polymer rifle with its built-in 3x carry handle optic. */
    /** HK G95A1 (HK416 A7): the Bundeswehr's new rifle - short-stroke piston, 14.5 inch barrel, runs clean and steady. */
    public static final GunStats G95 = add(GunStats.builder("g95", RIFLE, C556)
            .damage(6.2f).rpm(800).mag(30).modes(SEMI, AUTO).velocity(890)
            .recoil(1.05f, 0.45f).spread(3.8f, 0.22f).reload(52, 12).range(85)
            .armorPen(0.32f).zoom(1.35f).aimTicks(6).volume(5f).build());

    public static final GunStats G36 = add(GunStats.builder("g36", RIFLE, C556)
            .damage(6f).rpm(750).mag(30).modes(SEMI, BURST, AUTO).velocity(920)
            .recoil(1.0f, 0.4f).spread(3.0f, 0.3f).reload(48, 12).range(75)
            .armorPen(0.30f).scope(3f).aimTicks(7).slots(MUZZLE, UNDERBARREL, MAGAZINE, SIDE)
            .volume(5f).build());

    /** FN SCAR-H: battle rifle in 7.62x51, hits like a marksman rifle, kicks accordingly. */
    public static final GunStats SCAR_H = add(GunStats.builder("scar_h", RIFLE, C762X51)
            .damage(9f).rpm(600).mag(20).modes(SEMI, AUTO).velocity(790)
            .recoil(2.3f, 0.9f).spread(3.5f, 0.3f).reload(52, 12).range(85)
            .armorPen(0.55f).zoom(1.3f).aimTicks(7).volume(6f).knockback(0.1f).build());

    // ---------------- Shotguns ----------------
    public static final GunStats REMINGTON_870 = add(GunStats.builder("remington_870", SHOTGUN, G12)
            .damage(2.5f).pellets(8).rpm(50).mag(6).modes(SEMI).velocity(400)
            .recoil(5.0f, 1.5f).spread(6.0f, 5.0f).singleShellReload(12).range(15)
            .armorPen(0.0f).headshot(1.25f).zoom(1.15f).aimTicks(6).slots(OPTIC, MAGAZINE, SIDE)
            .pumpAction().volume(6f).knockback(0.06f).build());

    public static final GunStats BENELLI_M4 = add(GunStats.builder("benelli_m4", SHOTGUN, G12)
            .damage(2.2f).pellets(8).rpm(200).mag(7).modes(SEMI).velocity(400)
            .recoil(4.0f, 1.2f).spread(6.0f, 4.5f).singleShellReload(10).range(18)
            .armorPen(0.0f).headshot(1.25f).zoom(1.15f).aimTicks(6).slots(OPTIC, MAGAZINE, SIDE)
            .volume(6f).knockback(0.05f).build());

    /** Franchi SPAS-12: heavy pump gun with an 8 round tube, the hardest kicking shotgun. */
    public static final GunStats SPAS_12 = add(GunStats.builder("spas_12", SHOTGUN, G12)
            .damage(2.5f).pellets(9).rpm(60).mag(8).modes(SEMI).velocity(400)
            .recoil(5.2f, 1.5f).spread(6.5f, 4.8f).singleShellReload(11).range(16)
            .armorPen(0.0f).headshot(1.25f).zoom(1.15f).aimTicks(6).slots(OPTIC, MAGAZINE, SIDE)
            .pumpAction().volume(6.5f).knockback(0.07f).build());

    /** Early survival side-by-side: two quick shots, then a slow break-open reload. */
    public static final GunStats DOUBLE_BARREL = add(GunStats.builder("double_barrel", SHOTGUN, G12)
            .damage(2.6f).pellets(9).rpm(300).mag(2).modes(SEMI).velocity(410)
            .recoil(6.0f, 1.6f).spread(5.5f, 4.5f).reload(46, 0).range(16)
            .armorPen(0.0f).headshot(1.25f).zoom(1.1f).aimTicks(5).slots().breakAction()
            .volume(6.5f).knockback(0.08f).build());

    // ---------------- Marksman / sniper ----------------
    /** Early survival bolt action: iron sights only, stripper-clip reload, no blueprint needed. */
    public static final GunStats MOSIN_NAGANT = add(GunStats.builder("mosin_nagant", SNIPER, C762X54R)
            .damage(13f).rpm(35).mag(5).modes(SEMI).velocity(865)
            .recoil(4.5f, 1.0f).spread(7.0f, 0.15f).reload(52, 0).range(110)
            .headshot(2.0f).armorPen(0.50f).zoom(1.4f).aimTicks(8).slots(MUZZLE)
            .boltAction().movePenalty(0.05f).volume(6f).knockback(0.12f).build());

    public static final GunStats SVD = add(GunStats.builder("svd", SNIPER, C762X54R)
            .damage(12f).rpm(150).mag(10).modes(SEMI).velocity(830)
            .recoil(3.5f, 1.0f).spread(5.0f, 0.1f).reload(56, 14).range(120)
            .headshot(2.0f).armorPen(0.50f).scope(4f).aimTicks(8).slots(MUZZLE, MAGAZINE, UNDERBARREL)
            .movePenalty(0.05f).volume(6f).knockback(0.12f).build());

    public static final GunStats M24 = add(GunStats.builder("m24", SNIPER, C762X51)
            .damage(16f).rpm(40).mag(5).modes(SEMI).velocity(790)
            .recoil(5.0f, 1.0f).spread(8.0f, 0.05f).reload(60, 0).range(150)
            .headshot(2.0f).armorPen(0.55f).scope(8f).aimTicks(10).slots(MUZZLE, UNDERBARREL)
            .boltAction().movePenalty(0.05f).volume(6f).knockback(0.15f).build());

    /** Knight's M110: semi-automatic 7.62x51 marksman rifle on the AR pattern, 20 round box, scope fitted. */
    public static final GunStats M110 = add(GunStats.builder("m110", SNIPER, C762X51)
            .damage(11f).rpm(180).mag(20).modes(SEMI).velocity(780)
            .recoil(3.0f, 0.9f).spread(5.0f, 0.08f).reload(56, 14).range(130)
            .headshot(2.0f).armorPen(0.55f).scope(6f).aimTicks(9).slots(MUZZLE, UNDERBARREL)
            .movePenalty(0.05f).volume(6f).knockback(0.12f).build());

    public static final GunStats BARRETT_M82 = add(GunStats.builder("barrett_m82", SNIPER, C50BMG)
            .damage(26f).rpm(60).mag(10).modes(SEMI).velocity(853)
            .recoil(9.0f, 2.0f).spread(10.0f, 0.05f).reload(80, 20).range(200)
            .headshot(2.0f).armorPen(0.85f).scope(10f).aimTicks(14).slots(UNDERBARREL)
            .movePenalty(0.25f).volume(9f).knockback(0.4f).build());

    /** HK G28: the HK417 built as a designated marksman rifle, semi-automatic 7.62x51, 20 rounds, long and steady. */
    public static final GunStats G28 = add(GunStats.builder("g28", SNIPER, C762X51)
            .damage(11.5f).rpm(170).mag(20).modes(SEMI).velocity(790)
            .recoil(2.8f, 0.8f).spread(5.0f, 0.07f).reload(58, 14).range(140)
            .headshot(2.0f).armorPen(0.55f).scope(7f).aimTicks(10).slots(MUZZLE, UNDERBARREL)
            .movePenalty(0.06f).volume(6f).knockback(0.12f).build());

    /** Accuracy International AWM in .338 Lapua: bolt action, flattest and longest reaching rifle short of the .50. */
    public static final GunStats AWM = add(GunStats.builder("awm", SNIPER, C338LM)
            .damage(21f).rpm(40).mag(5).modes(SEMI).velocity(936)
            .recoil(6.5f, 1.2f).spread(9.0f, 0.04f).reload(64, 16).range(180)
            .headshot(2.0f).armorPen(0.70f).scope(10f).aimTicks(12).slots(MUZZLE, UNDERBARREL)
            .boltAction().movePenalty(0.1f).volume(7.5f).knockback(0.2f).build());

    // ---------------- Launchers ----------------
    /** RPG-7: reloadable rocket launcher, rockets boost after launch. Mind the backblast. */
    public static final GunStats RPG7 = add(GunStats.builder("rpg7", LAUNCHER, PG7)
            .damage(0f).rpm(30).mag(1).modes(SEMI).velocity(115)
            .recoil(2.5f, 0.8f).spread(3.5f, 0.5f).reload(80, 0).range(300)
            .armorPen(0f).scope(2.7f).aimTicks(10).slots()
            .movePenalty(0.08f).volume(8f).knockback(0f).build());

    /** M72 LAW: light, comes loaded, one shot and the tube is thrown away. */
    public static final GunStats M72_LAW = add(GunStats.builder("m72_law", LAUNCHER, R66)
            .damage(0f).rpm(30).mag(1).modes(SEMI).velocity(145)
            .recoil(2.0f, 0.6f).spread(3.0f, 0.45f).reload(1, 0).range(250)
            .armorPen(0f).zoom(1.4f).aimTicks(8).slots()
            .movePenalty(0.04f).volume(8f).knockback(0f).disposable().build());

    /**
     * Panzerfaust 3: the sight and firing unit is kept, each round comes in its own launch tube with a 110 mm tandem
     * warhead that is clamped on - heavier and slower to handle than the RPG, but it beats any armour.
     */
    public static final GunStats PZF3 = add(GunStats.builder("pzf3", LAUNCHER, Caliber.PZF3)
            .damage(0f).rpm(20).mag(1).modes(SEMI).velocity(152)
            .recoil(2.2f, 0.6f).spread(3.2f, 0.4f).reload(100, 0).range(320)
            .armorPen(0f).scope(3f).aimTicks(12).slots()
            .movePenalty(0.1f).volume(8f).knockback(0f).build());

    /** M320: stand-alone 40 mm grenade launcher, lobs grenades in an arc. */
    public static final GunStats M320 = add(GunStats.builder("m320", LAUNCHER, G40)
            .damage(0f).rpm(40).mag(1).modes(SEMI).velocity(76)
            .recoil(3.0f, 0.8f).spread(2.5f, 0.8f).reload(40, 0).range(150)
            .armorPen(0f).zoom(1.2f).aimTicks(5).slots().breakAction()
            .volume(3f).knockback(0f).build());

    /**
     * Milkor M32A1: six-shot revolving 40 mm launcher. The spring-driven cylinder turns itself, so the grenades go
     * out as fast as the trigger is pulled; reloading means feeding the cylinder one grenade at a time.
     */
    public static final GunStats M32 = add(GunStats.builder("m32", LAUNCHER, G40)
            .damage(0f).rpm(100).mag(6).modes(SEMI).velocity(76)
            .recoil(3.2f, 1.0f).spread(2.2f, 0.9f).singleShellReload(16).range(160)
            .armorPen(0f).zoom(1.4f).aimTicks(7).slots()
            .movePenalty(0.12f).volume(3f).knockback(0f).build());

    // ---------------- LMGs ----------------
    public static final GunStats M249 = add(GunStats.builder("m249", LMG, C556)
            .damage(5.5f).rpm(800).mag(100).modes(AUTO).velocity(915)
            .recoil(1.0f, 0.6f).spread(5.0f, 1.2f).reload(120, 0).range(70)
            .armorPen(0.30f).zoom(1.3f).aimTicks(9).slots(OPTIC, MUZZLE, UNDERBARREL, SIDE)
            .movePenalty(0.15f).volume(5.5f).build());

    public static final GunStats PKM = add(GunStats.builder("pkm", LMG, C762X54R)
            .damage(7.5f).rpm(650).mag(100).modes(AUTO).velocity(825)
            .recoil(1.4f, 0.8f).spread(5.5f, 1.4f).reload(130, 0).range(90)
            .armorPen(0.50f).zoom(1.3f).aimTicks(10).slots(OPTIC, UNDERBARREL)
            .movePenalty(0.2f).volume(6f).knockback(0.08f).build());

    /** RPK: long, heavy-barrelled AK with a 75 round drum, fed like a rifle. */
    public static final GunStats RPK = add(GunStats.builder("rpk", LMG, C762X39)
            .damage(7f).rpm(600).mag(75).modes(SEMI, AUTO).velocity(745)
            .recoil(1.5f, 0.7f).spread(4.5f, 0.8f).reload(85, 15).range(80)
            .armorPen(0.30f).zoom(1.3f).aimTicks(8).slots(OPTIC, MUZZLE, UNDERBARREL, SIDE)
            .movePenalty(0.12f).volume(5.5f).knockback(0.08f).build());

    /** HK MG5: the Bundeswehr's general purpose machine gun - belt-fed 7.62x51, steady and controllable. */
    public static final GunStats MG5 = add(GunStats.builder("mg5", LMG, C762X51)
            .damage(8f).rpm(720).mag(120).modes(AUTO).velocity(820)
            .recoil(1.3f, 0.7f).spread(5.2f, 1.2f).reload(130, 0).range(100)
            .armorPen(0.55f).zoom(1.3f).aimTicks(10).slots(OPTIC, MUZZLE, UNDERBARREL, SIDE)
            .movePenalty(0.2f).volume(6f).knockback(0.08f).build());

    private Guns() {}

    private static GunStats add(GunStats s) {
        ALL.put(s.id(), s);
        return s;
    }

    /** Guns whose suppressor is built in: they always shoot quietly and take no muzzle attachment. */
    public static final java.util.Set<String> INTEGRALLY_SUPPRESSED = java.util.Set.of("mp5sd");

    public static boolean allows(GunStats s, AttachmentSlot slot) {
        return s.slots().contains(slot);
    }

    public static void init() {
        // class-loading hook
    }
}
