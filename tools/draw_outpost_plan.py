"""Draws the outpost plan (docs/outpost_plan.png) from the same coordinates gen_fob.py builds the outpost from.
Run: cd tools && python3 draw_outpost_plan.py"""
import os
from PIL import Image, ImageDraw, ImageFont

from gen_fob import OW, OD, OUTPOST_GATE_X as GX, OUTPOST_HALLS, OUTPOST_PAD, OUTPOST_BARRACKS, OUTPOST_RADIO, \
    OUTPOST_GATE_MG, OUTPOST_TOWER, OUTPOST_TOWER_MG, OUTPOST_GUARDS, OUTPOST_MEDIC, OUTPOST_SPAWN

S = 12                                  # pixels per block
BLEND = 8
M = BLEND * S + 40
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'docs', 'outpost_plan.png')
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'

HESCO, WIRE, TOWER = (196, 170, 120), (120, 85, 55), (120, 85, 55)
ASPHALT, PLATE, GRAVEL = (70, 70, 70), (175, 175, 170), (150, 145, 135)
LAMP, SANDBAG = (250, 215, 60), (205, 185, 130)
MG, GUARD, MEDIC = (40, 110, 40), (60, 90, 200), (210, 40, 40)


def main():
    img = Image.new('RGB', (OW * S + 2 * M, OD * S + 2 * M + 140), (232, 228, 215))
    d = ImageDraw.Draw(img)
    fs = ImageFont.truetype(FONT, 12)
    f = ImageFont.truetype(FONT, 14)
    fb = ImageFont.truetype(BOLD, 17)
    ft = ImageFont.truetype(BOLD, 24)

    def r(x0, z0, x1, z1, **kw):
        d.rectangle([M + x0 * S, M + z0 * S, M + (x1 + 1) * S - 1, M + (z1 + 1) * S - 1], **kw)

    def dot(x, z, col, rad=0.45):
        cx, cy = M + (x + 0.5) * S, M + (z + 0.5) * S
        d.ellipse([cx - rad * S, cy - rad * S, cx + rad * S, cy + rad * S], fill=col, outline=(60, 60, 60))

    def label(x0, z0, x1, z1, title, sub=None, fill=(20, 20, 20)):
        cx, cy = M + (x0 + x1 + 1) * S / 2, M + (z0 + z1 + 1) * S / 2
        d.text((cx, cy - (9 if sub else 0)), title, font=fb, fill=fill, anchor='mm')
        for i, line in enumerate((sub or '').split('\n') if sub else []):
            d.text((cx, cy + 10 + i * 15), line, font=fs, fill=fill, anchor='mm')

    # blend zone, the levelled ground
    r(-BLEND, -BLEND, OW - 1 + BLEND, OD - 1 + BLEND, fill=(205, 215, 185))
    r(0, 0, OW - 1, OD - 1, fill=(186, 204, 160), outline=(150, 160, 130))
    d.text((M - BLEND * S + 8, M - BLEND * S + 6), 'Übergang ins Gelände (8 Blöcke)', font=fs, fill=(90, 100, 80))

    # ground: road, aprons, the gravel yard
    r(20, 10, GX - 3, 40, fill=ASPHALT)
    r(GX + 3, 10, 39, 40, fill=PLATE)
    r(GX - 2, 0, GX + 2, 46, fill=ASPHALT)
    for z in range(3, 44, 4):
        r(GX, z, GX, z + 1, fill=(240, 240, 240))
    r(4, 43, 19, 52, fill=GRAVEL)

    # the ring: HESCO with the entrance, the wire line in front
    for (x0, z0, x1, z1) in ((1, 1, OW - 2, 1), (1, OD - 2, OW - 2, OD - 2), (1, 1, 1, OD - 2), (OW - 2, 1, OW - 2, OD - 2)):
        r(x0, z0, x1, z1, fill=HESCO, outline=(150, 130, 90))
    r(GX - 3, 1, GX + 3, 1, fill=ASPHALT)
    for x in range(1, OW - 1):
        if not (GX - 4 <= x <= GX + 4) and x % 2:
            r(x, 0, x, 0, fill=WIRE)
    for x in (GX - 4, GX + 4):
        r(x, 1, x, 1, fill=(200, 200, 200), outline=(60, 60, 60))
    d.text((M + (GX + 6) * S, M - 2.2 * S), 'Zufahrt', font=f, fill=(40, 40, 40))

    # stand when founding
    sx, sy = M + (GX + 0.5) * S, M - 3 * S
    d.polygon([(sx - 8, sy - 10), (sx + 8, sy - 10), (sx, sy + 4)], fill=(200, 40, 40))
    d.text((sx - 14, sy - 6), 'Hier stehst du beim Gründen (Blick hinein)', font=fs, fill=(170, 30, 30), anchor='rm')

    # guard hut, sandbags, watchtower
    r(GX - 10, 3, GX - 6, 7, fill=(200, 190, 160), outline=(60, 60, 60), width=2)
    d.text((M + (GX - 8 + 0.5) * S, M + 9 * S), 'Wache', font=fs, fill=(30, 30, 30), anchor='mm')
    # the MG post beside the entrance: a raised pad with sandbags, the ladder on the inner side
    mx, mz = OUTPOST_GATE_MG
    r(mx - 2, mz - 2, mx + 2, mz + 2, fill=HESCO, outline=(150, 130, 90))
    r(mx - 1, mz - 1, mx + 1, mz + 1, fill=(160, 160, 155))
    r(mx, mz + 3, mx, mz + 3, fill=(140, 100, 50))
    dot(mx, mz, MG, 0.6)
    d.text((M + (mx + 3) * S, M + (mz + 0.5) * S), 'MG-Stellung', font=fs, fill=(30, 30, 30), anchor='lm')
    tx, tz = OUTPOST_TOWER
    r(tx, tz, tx + 4, tz + 4, fill=TOWER, outline=(50, 40, 30), width=2)
    tmx, _, tmz = OUTPOST_TOWER_MG
    dot(tmx - 0.5, tmz - 0.5, MG, 0.6)
    d.text((M + (tx + 2.5) * S, M + (tz - 1) * S), 'Wachturm mit MG', font=fs, fill=(30, 30, 30), anchor='mm')
    # the guards
    for (gx_, _, gz_) in OUTPOST_GUARDS:
        dot(gx_, gz_, GUARD, 0.5)

    # vehicle halls
    for i, (x0, z0, x1, z1) in enumerate(OUTPOST_HALLS):
        r(x0, z0, x1, z1, fill=(150, 150, 140), outline=(50, 50, 50), width=3)
        r(x1, z0 + 2, x1, z1 - 2, fill=(230, 230, 230))
        for z in (z0 + 1, z1 - 1):
            r(x1, z, x1, z, fill=(230, 190, 30))
        label(x0, z0, x1 - 1, z1, 'Halle %d' % (i + 1), 'Panzer, Fahrzeuge\nReparatur · Diesel · Munition')

    # helicopter pad, windsock, fuel drums
    a, b, c, e = OUTPOST_PAD
    r(a, b, c, e, fill=(120, 120, 120), outline=(60, 60, 60), width=2)
    cx, cy, rad = M + (a + c + 1) * S / 2, M + (b + e + 1) * S / 2, (c - a + 1) * S / 2 - 6
    d.ellipse([cx - rad, cy - rad, cx + rad, cy + rad], outline=(240, 240, 240), width=3)
    d.text((cx, cy - 6), 'H', font=ImageFont.truetype(BOLD, 44), fill=(240, 240, 240), anchor='mm')
    d.text((cx, cy + 30), 'Hubschrauber', font=fs, fill=(240, 240, 240), anchor='mm')
    d.text((cx, M + (e + 1.8) * S), 'Landeplatz: Reparatur · JP-8 · Munition', font=fs, fill=(30, 30, 30), anchor='mm')
    dot(c + 3, b + 1, (240, 120, 30))
    d.text((M + (c + 4.8) * S, M + (b + 1.5) * S), 'Windsack', font=fs, fill=(30, 30, 30), anchor='lm')
    for z in range(b + 4, e, 2):
        r(c + 3, z, c + 3, z, fill=(95, 105, 60), outline=(40, 40, 40))

    # barracks with the radio
    x0, z0, x1, z1 = OUTPOST_BARRACKS
    r(x0, z0, x1, z1, fill=(170, 150, 110), outline=(50, 50, 50), width=3)
    r(x0, (z0 + z1) // 2, x0, (z0 + z1) // 2, fill=(230, 230, 230))
    for x in range(x0 + 2, x1 - 5, 2):
        r(x, z1 - 2, x, z1 - 1, fill=(80, 120, 60))
    r(x0 + 3, z0 + 3, x0 + 8, z0 + 3, fill=(120, 90, 60))
    label(x0, z0 + 2, x1, z1 - 3, 'Unterkunft', '+2 Soldaten · Betten, Tisch')
    ma, mb, mc_, md = OUTPOST_MEDIC
    r(ma, mb, mc_, md, fill=(240, 240, 240), outline=MEDIC)
    cxm, cym = M + (ma + mc_ + 1) * S / 2, M + (mb + md + 1) * S / 2
    d.rectangle([cxm - 2, cym - 7, cxm + 2, cym + 7], fill=MEDIC)
    d.rectangle([cxm - 7, cym - 2, cxm + 7, cym + 2], fill=MEDIC)
    d.text((M + (mc_ + 1.5) * S, M + (mb - 0.4) * S), 'Sanität', font=fs, fill=(140, 20, 20), anchor='lm')
    sx_, _, sz_ = OUTPOST_SPAWN
    d.text((M + (sx_ + 0.5) * S, M + (sz_ + 0.5) * S), '↺', font=fb, fill=(20, 60, 160), anchor='mm')
    rx, _, rz = OUTPOST_RADIO
    r(rx, rz, rx, rz, fill=(60, 90, 60), outline=(255, 255, 255), width=2)
    d.text((M + (rx - 0.2) * S, M + (rz - 1.6) * S), 'Funkgerät', font=fs, fill=(20, 40, 20), anchor='rm')
    dot(x0 + 1, z0 + 1, (40, 40, 40), 0.3)
    d.text((M + (x0 + 2) * S, M + (z0 - 0.9) * S), 'Antenne', font=fs, fill=(30, 30, 30))

    # supply yard
    r(4, 44, 19, 51, outline=(90, 90, 90), width=2)
    for x in range(5, 19, 2):
        for z in (45, 47):
            r(x, z, x, z, fill=(95, 105, 60), outline=(40, 40, 40))
    for x in range(5, 19, 3):
        r(x, 50, x, 50, fill=(140, 100, 60))
        r(x + 1, 50, x + 1, 50, fill=(160, 120, 70))
    cx, cy = M + 12 * S, M + 48.5 * S
    d.rectangle([cx - 92, cy - 22, cx + 92, cy + 26], fill=(150, 145, 135, 0), outline=(90, 90, 90))
    label(4, 46, 19, 51, 'Nachschub', 'Diesel + Munition zur Basis')

    # flag, lamps
    dot(GX + 5, 26, (40, 70, 160))
    d.text((M + (GX + 6.3) * S, M + 26.5 * S), 'Fahne', font=fs, fill=(30, 30, 30), anchor='lm')
    for z in (10, 24, 40):
        for x in (GX - 3, GX + 3):
            dot(x, z, LAMP, 0.35)

    # title, legend
    y = M + (OD + BLEND) * S + 18
    d.text((28, y), 'Plan Außenposten', font=ft, fill=(30, 30, 30))
    y += 38
    x = 28
    items = (('HESCO-Wall', HESCO), ('Stacheldraht', WIRE), ('Wachturm', TOWER), ('Asphalt', ASPHALT), ('Betonplatten', PLATE),
             ('Kies', GRAVEL), ('Lampe', LAMP), ('Tor', (230, 230, 230)), ('MG-Stellung', MG), ('Wache', GUARD), ('Sanität', MEDIC))
    for name, col in items:
        w = 34 + d.textlength(name, font=f)
        if x + w > img.width - 20:
            x = 28
            y += 22
        d.rectangle([x, y, x + 14, y + 14], fill=col, outline=(60, 60, 60))
        d.text((x + 20, y + 7), name, font=f, fill=(30, 30, 30), anchor='lm')
        x += w
    d.text((28, y + 26), '↺ Wiedereinstieg nach dem Tod (am Funkgerät wählbar) · MG-Reichweite 60 Blöcke · Aufklärung 250 Blöcke rundum',
           font=fs, fill=(60, 60, 60))
    y += 16
    d.text((28, y + 26), '%d x %d Blöcke, 8 Blöcke Übergang ringsum; mindestens 300 Blöcke von der Basis' % (OW, OD),
           font=fs, fill=(60, 60, 60))
    img.save(OUT)
    print('saved', OUT, img.size)


if __name__ == '__main__':
    main()
