"""Draws the base master plan (docs/fob_masterplan.png) from the same coordinates gen_fob.py builds from.
Run: cd tools && python3 draw_fob_plan.py"""
import os
from PIL import Image, ImageDraw, ImageFont

from gen_fob import W, D, CORE, BLEND, GATE_X, FENCE, PLOTS, AIRFIELD_PLAN, HELIPADS, LOT, LOT_STALLS, MIRROR_Z, \
    PARK_STALLS, PARK_LANE, PARK_GATE, POWER_YARD, MASTS, EAST, EAST_GATE, EAST_FENCE_X, RANGE_LINE, RANGE_LANES, \
    RANGE_BERM, RACK_Z, LOADING, FEEDS, FLARE, TANKS, TANK_R, SILO_C, SILO_R, SILO_AREA, DEFENSES, RAISED

S = 5                                   # pixels per block
M = BLEND * S + 20                      # margin: the blend zone
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'docs', 'fob_masterplan.png')
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'

NAMES = {
    'motor_pool': ('Fahrzeughalle', 'Terminal: Bodenfahrzeuge'),
    'barracks': ('Unterkunft', 'Kaserne, Rekrutierung, Kantine'),
    'depot': ('Nachschub', 'Lager + Tankstelle'),
    'ammo': ('Munition', 'hinter Erdwall'),
    'hq': ('Gefechtsstand', 'TOC, Lagetisch'),
    'medical': ('Sanität', 'MEDEVAC'),
    'helipads': ('Hubschrauber', '2 Landeplätze'),
}
COLORS = {
    'motor_pool': (150, 140, 110), 'barracks': (170, 150, 110), 'depot': (140, 130, 100), 'ammo': (160, 90, 70),
    'hq': (90, 120, 90), 'medical': (220, 220, 220), 'helipads': (120, 120, 120),
}


def main():
    img = Image.new('RGB', (W * S + 2 * M, D * S + 2 * M + 112), (232, 228, 215))
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(FONT, 15)
    fs = ImageFont.truetype(FONT, 12)
    fb = ImageFont.truetype(BOLD, 17)
    ft = ImageFont.truetype(BOLD, 24)

    def r(x0, z0, x1, z1, **kw):
        d.rectangle([M + x0 * S, M + z0 * S, M + (x1 + 1) * S - 1, M + (z1 + 1) * S - 1], **kw)

    def label(x0, z0, x1, z1, title, sub=None, fill=(20, 20, 20)):
        cx, cy = M + (x0 + x1 + 1) * S / 2, M + (z0 + z1 + 1) * S / 2
        d.text((cx, cy - (8 if sub else 0)), title, font=fb, fill=fill, anchor='mm')
        if sub:
            d.text((cx, cy + 11), sub, font=fs, fill=fill, anchor='mm')

    # blend zone and the levelled areas
    r(-BLEND, -BLEND, 189 + BLEND, D - 1 + BLEND, fill=(205, 215, 185))
    r(EAST[0], -BLEND, EAST[2] - 1 + BLEND, EAST[3] - 1 + BLEND, fill=(205, 215, 185))
    r(0, 0, 189, D - 1, fill=(186, 204, 160), outline=(150, 160, 130))
    r(EAST[0], EAST[1], EAST[2] - 1, EAST[3] - 1, fill=(186, 204, 160), outline=(150, 160, 130))
    r(CORE[0], CORE[1], CORE[2] - 1, CORE[3] - 1, fill=(176, 196, 145))
    d.text((M - BLEND * S + 8, M - BLEND * S + 6), 'Übergang ins Gelände (25 Blöcke)', font=fs, fill=(90, 100, 80))

    # airfield (built from the situation table: levelled first)
    a = AIRFIELD_PLAN
    fx0, fz0, fx1, fz1 = a['fence']
    fz1 = MIRROR_Z - fz0                                   # level 2 moves the back fence behind the far flight line
    r(fx0, fz0, fx1, fz1, outline=(40, 40, 40), width=2)
    r(fx0, a['fence'][3], fx1, a['fence'][3], outline=(150, 150, 150))    # where level 1 ends
    for x in (FENCE['x0'] - 4, FENCE['x1'] + 4):
        r(x, FENCE['z1'] + 1, x, fz0, fill=(40, 40, 40))
    r(*a['taxiway'], fill=(95, 95, 95))
    rw = a['runway']
    for x0 in (rw[0], rw[2] - 6):
        r(x0, a['taxiway'][3] + 1, x0 + 6, rw[1] - 1, fill=(95, 95, 95))
    r(*rw, fill=(60, 60, 60))
    zc = (rw[1] + rw[3]) // 2
    for x in range(rw[0] + 12, rw[2] - 12, 8):
        if abs(x - (rw[0] + rw[2]) // 2) < 36:
            continue
        r(x, zc, x + 3, zc, fill=(240, 240, 240))
    for x0 in (rw[0] + 2, rw[2] - 7):
        for z in range(rw[1] + 1, rw[3], 2):
            r(x0, z, x0 + 5, z, fill=(240, 240, 240))
    label(rw[0], rw[1], rw[2], rw[3], 'Start- und Landebahn  %d x %d' % (rw[2] - rw[0] + 1, rw[3] - rw[1] + 1),
          fill=(240, 240, 240))
    label(a['taxiway'][0], a['taxiway'][1], a['taxiway'][2], a['taxiway'][3], 'Rollweg', fill=(235, 235, 235))
    def mz(box):                                          # the far flight line: mirrored across the runway
        x0, z0, x1, z1 = box
        return x0, MIRROR_Z - z1, x1, MIRROR_Z - z0

    tw = a['taxiway']
    r(*mz(tw), fill=(95, 95, 95))
    for x0 in (rw[0], rw[2] - 6):
        r(x0, rw[3] + 1, x0 + 6, MIRROR_Z - tw[3] - 1, fill=(95, 95, 95))
    label(*mz(tw), 'Rollweg (Stufe 2)', fill=(235, 235, 235))
    for far in (False, True):
        t = mz if far else (lambda b: b)
        ap = t(a['apron'])
        r(*ap, fill=(185, 185, 180))
        label(ap[0], ap[1], ap[2], ap[3], 'Vorfeld' + (' (Stufe 2)' if far else ''))
        for (x0, z0, x1, z1) in map(t, a['stands']):
            r(x0, z0, x1, z1, fill=(185, 185, 180), outline=(200, 170, 40), width=2)
            label(x0, z0, x1, z1, 'Abstellfläche', 'AC-130, B-21, V-22')
        for i, box in enumerate(a['hangars']):
            x0, z0, x1, z1 = t(box)
            r(x0, z0, x1, z1, fill=(130, 140, 120), outline=(60, 60, 60), width=2)
            door = z0 if far else z1
            r(x0 + 1, door, x1 - 1, door, fill=(80, 80, 80))
            label(x0, z0 + (2 if far else 0), x1, z1 - (0 if far else 2), 'Hangar %d' % (i + 1 + 4 * far), 'Jets')
    r(*a['tower'], fill=(200, 190, 160), outline=(60, 60, 60), width=2)
    label(*a['tower'], 'Tower')
    d.text((M + 2 * S, M + (fz1 + 2) * S), 'FLUGFELD (Ausbau am Lagetisch in 2 Stufen: wird erst planiert, dann gebaut)', font=fb,
           fill=(70, 70, 70))
    # road from the back gate to the apron
    r(GATE_X - 3, FENCE['z1'], GATE_X + 3, a['apron'][1] - 1, fill=(70, 70, 70))
    d.text((M + (GATE_X + 5) * S, M + (FENCE['z1'] + 1) * S), 'hinteres Tor', font=fs, fill=(60, 60, 60))

    # core: roads
    fe = FENCE
    road_end = fe['z1'] - 6
    for x in (fe['x0'] + 6, fe['x1'] - 7):
        r(x, fe['z0'] + 6, x + 1, road_end, fill=(160, 160, 155))
    r(fe['x0'] + 6, road_end - 1, fe['x1'] - 6, road_end, fill=(160, 160, 155))
    r(35, 32, 155, 38, fill=(160, 160, 155))
    r(35, 32, 155, 32, fill=(125, 125, 120))
    r(35, 38, 155, 38, fill=(125, 125, 120))
    r(GATE_X - 3, 0, GATE_X + 3, CORE[3] - 1, fill=(70, 70, 70))      # through the back gate on to the airfield road
    for z in range(1, road_end - 6, 4):
        r(GATE_X, z, GATE_X, z + 1, fill=(240, 240, 240))

    # vehicle park west of the camp (built later, levelled first)
    r(2, fe['z0'], fe['x0'], fe['z1'], outline=(40, 40, 40), width=2)
    r(PARK_LANE[0], fe['z0'] + 1, PARK_LANE[1], fe['z1'] - 1, fill=(70, 70, 70))
    r(PARK_STALLS[0][0] - 1, PARK_STALLS[0][1] - 1, PARK_STALLS[0][2], PARK_STALLS[-1][3] + 1, fill=(120, 130, 95))
    for (x0, z0, x1, z1) in PARK_STALLS:
        r(x0, z0, x1, z1, fill=(160, 160, 155), outline=(220, 190, 40), width=1)
    r(PARK_LANE[1] + 1, PARK_GATE[0] - 1, fe['x0'] + 5, PARK_GATE[1] + 1, fill=(160, 160, 155))
    r(fe['x0'], PARK_GATE[0], fe['x0'], PARK_GATE[1], fill=(235, 235, 235))
    r(PARK_LANE[1] + 2, 9, fe['x0'] - 1, 15, fill=(200, 190, 160), outline=(60, 60, 60))
    cx = M + (PARK_STALLS[0][0] + PARK_STALLS[0][2] + 1) * S / 2
    for i, ch in enumerate('FAHRZEUGPARK'):
        d.text((cx, M + (14 + i * 4.5) * S), ch, font=fb, fill=(30, 30, 30), anchor='mm')

    # east annex: shooting range and refinery (built later, levelled first)
    r(fe['x1'], fe['z0'], EAST_FENCE_X, fe['z1'], outline=(40, 40, 40), width=2)
    r(fe['x1'] - 4, EAST_GATE[0] - 1, 212, EAST_GATE[1] + 1, fill=(160, 160, 155))
    r(fe['x1'], EAST_GATE[0], fe['x1'], EAST_GATE[1], fill=(245, 245, 245))
    r(162, 7, RANGE_LINE + 2, 29, fill=(150, 150, 140), outline=(60, 60, 60))
    for zl, dist in RANGE_LANES:
        r(RANGE_LINE + 3, zl, RANGE_LINE + dist - 1, zl, fill=(200, 210, 175))
        r(RANGE_LINE + dist - 1, zl - 1, RANGE_LINE + dist, zl + 1, fill=(240, 240, 240), outline=(30, 30, 30))
        d.text((M + (RANGE_LINE + dist + 2) * S, M + zl * S - 4), '%d m' % dist, font=fs, fill=(30, 30, 30))
    r(RANGE_LINE + 4, 5, RANGE_BERM - 1, 5, fill=(190, 170, 120))
    r(RANGE_LINE + 4, 31, RANGE_BERM - 1, 31, fill=(190, 170, 120))
    r(RANGE_BERM, 5, RANGE_BERM + 2, 31, fill=(190, 170, 120))
    d.text((M + 200 * S, M + 18 * S), 'Schießstand', font=fb, fill=(30, 30, 30), anchor='mm')
    r(161, 39, 261, fe['z1'] - 1, fill=(165, 165, 158))
    r(188, 39, 191, fe['z1'] - 2, fill=(70, 70, 70))
    r(*LOADING, fill=(70, 70, 70), outline=(220, 190, 40), width=2)
    d.text((M + (LOADING[0] + LOADING[2] + 1) * S / 2, M + (LOADING[1] + LOADING[3] + 1) * S / 2), 'Verladung', font=fs,
           fill=(235, 235, 235), anchor='mm')
    r(162, 40, 172, 48, fill=(200, 200, 190), outline=(60, 60, 60), width=2)
    d.text((M + 167.5 * S, M + 44.5 * S), 'Leitstand', font=ImageFont.truetype(FONT, 10), fill=(20, 20, 20), anchor='mm')
    for (x, _, z) in FEEDS:
        r(x, z, x, z, fill=(140, 100, 50))
    r(192, RACK_Z[0], 261, RACK_Z[1], fill=(120, 120, 125))
    for (cx, cz, rr) in ((196, 56, 2.4), (205, 56, 3.0), (200, 66, 1.4)):
        d.ellipse([M + (cx - rr) * S, M + (cz - rr) * S, M + (cx + rr + 1) * S, M + (cz + rr + 1) * S], fill=(200, 200, 200), outline=(40, 40, 40))
    r(206, 63, 213, 70, fill=(160, 80, 60), outline=(40, 40, 40))
    r(219, 49, 251, 77, outline=(90, 90, 90), width=2)
    for (cx, cz) in TANKS:
        d.ellipse([M + (cx - TANK_R) * S, M + (cz - TANK_R) * S, M + (cx + TANK_R + 1) * S, M + (cz + TANK_R + 1) * S],
                  fill=(245, 245, 240), outline=(40, 40, 40), width=2)
    for z in (54, 64):
        r(256, z, 265, z, fill=(30, 30, 30))
    d.ellipse([M + (FLARE[0] - 1) * S, M + (FLARE[1] - 1) * S, M + (FLARE[0] + 2) * S, M + (FLARE[1] + 2) * S], fill=(230, 120, 30))
    r(277, 73, 281, 77, fill=(120, 85, 50), outline=(30, 30, 30))
    d.text((M + 235 * S, M + 63 * S), 'Raffinerie', font=fb, fill=(30, 30, 30), anchor='mm')
    d.text((M + 202 * S, M + 76 * S), 'Kolonnen', font=fs, fill=(30, 30, 30), anchor='mm')
    d.text((M + 261 * S, M + 70 * S), 'Ölpumpen', font=fs, fill=(30, 30, 30), anchor='mm')
    # the missile silo in the corner: the apron, the rails, the door over the shaft, the entry hut
    sx, sz = SILO_C
    r(266, 38, 282, 56, fill=(175, 175, 168), outline=(60, 60, 60), width=2)
    for z in (sz - SILO_R - 1, sz + SILO_R + 1):
        r(sx - 8, z, sx + 8, z, fill=(90, 90, 95))
    r(sx - 4, sz - SILO_R - 1, sx + 4, sz + SILO_R + 1, fill=(140, 140, 135), outline=(220, 180, 30), width=2)
    d.line([M + (sx + 0.5) * S, M + (sz - SILO_R - 1) * S, M + (sx + 0.5) * S, M + (sz + SILO_R + 2) * S], fill=(30, 30, 30), width=2)
    r(sx, 56, sx + 4, 60, fill=(200, 200, 190), outline=(60, 60, 60), width=2)
    d.text((M + (sx + 0.5) * S, M + 41 * S), 'Raketensilo', font=fb, fill=(30, 30, 30), anchor='mm')
    # the fixed defence posts (small markers): MG green, anti-tank brown, close-in defence light blue, air defence blue
    for (_, _, kind, (px, pz), _) in DEFENSES:
        col = {'defense_mg': (30, 110, 40), 'defense_at': (150, 100, 30), 'defense_cram': (60, 170, 210),
               'defense_sam': (50, 80, 200)}[kind]
        d.ellipse([M + (px - 1) * S, M + (pz - 1) * S, M + (px + 2) * S, M + (pz + 2) * S], fill=col, outline=(0, 0, 0))

    # vehicle lot of the motor pool
    r(*LOT, fill=(70, 70, 70))
    for (a0, b0) in LOT_STALLS:
        r(a0, LOT[1] + 1, b0, LOT[3], outline=(220, 190, 40), width=1)
    d.text((M + (LOT[0] + LOT[2] + 1) * S / 2, M + (LOT[1] + LOT[3] + 1) * S / 2), 'Abstellplatz', font=fs,
           fill=(235, 235, 235), anchor='mm')
    # plots
    for k, (x0, z0, x1, z1) in PLOTS.items():
        built = True
        r(x0, z0, x1, z1, fill=COLORS[k], outline=(40, 40, 40), width=3 if built else 1)
        if k == 'helipads':
            for (a0, b0, c0, d0) in HELIPADS:
                d.ellipse([M + a0 * S, M + b0 * S, M + (c0 + 1) * S, M + (d0 + 1) * S], outline=(240, 240, 240), width=2)
                d.text((M + (a0 + c0 + 1) * S / 2, M + (b0 + d0 + 1) * S / 2), 'H', font=ft, fill=(240, 240, 240), anchor='mm')
            r(x0, 51, x0 + 3, 59, fill=(200, 190, 160), outline=(60, 60, 60))
            d.text((M + (x0 + 2) * S, M + 55.5 * S), 'Ops', font=ImageFont.truetype(FONT, 9), fill=(20, 20, 20), anchor='mm')
            continue
        if k == 'ammo':
            r(x0 + 2, z0 + 2, x1 - 2, z1 - 2, outline=(110, 70, 50), width=3)
        label(x0, z0, x1, z1, *NAMES[k])

    # ECP and the perimeter
    r(GATE_X - 9, 0, GATE_X + 9, 3, fill=(200, 200, 195))
    r(GATE_X + 5, 10, GATE_X + 8, 13, fill=(190, 170, 120))
    d.text((M + (GATE_X + 12) * S, M - 2 * S), 'Torwache (ECP)', font=fs, fill=(30, 30, 30))
    for (x0, z0, x1, z1), w, col in (((fe['x0'] - 3, fe['z0'] - 3, fe['x1'] + 3, fe['z1'] + 3), 1, (120, 90, 60)),
                                      ((fe['x0'], fe['z0'], fe['x1'], fe['z1']), 2, (40, 40, 40))):
        r(x0, z0, x1, z1, outline=col, width=w)
    r(GATE_X - 5, fe['z0'] - 3, GATE_X + 5, fe['z0'], fill=(70, 70, 70))
    r(fe['x0'] + 1, fe['z0'] + 2, GATE_X - 11, fe['z0'] + 2, fill=(190, 170, 120))
    r(GATE_X + 11, fe['z0'] + 2, fe['x1'] - 1, fe['z0'] + 2, fill=(190, 170, 120))
    xa, za, xb, zb = fe['x0'], fe['z0'], fe['x1'], fe['z1']
    for x, z in ((xa + 1, za + 1), (xb - 5, za + 1), (xa + 1, zb - 5), (xb - 5, zb - 5), (xa + 1, 40), (xb - 5, 40),
                 (GATE_X - 11, za + 1), (GATE_X + 7, za + 1)):
        r(x, z, x + 4, z + 4, fill=(120, 85, 50), outline=(30, 30, 30))
    # gates (chain-link double gates, one click opens or closes the whole gate) and the drop arm at the ECP
    GATE = (245, 245, 245)
    r(GATE_X - 5, fe['z0'], GATE_X + 5, fe['z0'], fill=GATE)
    r(GATE_X - 5, fe['z1'], GATE_X + 5, fe['z1'], fill=GATE)
    r(fe['x0'], PARK_GATE[0], fe['x0'], PARK_GATE[1], fill=GATE)
    r(GATE_X - 3, fe['z0'] + 7, GATE_X + 4, fe['z0'] + 7, fill=(200, 40, 40))
    # power supply: the generator yard behind the aid station, the floodlight masts
    r(*POWER_YARD, fill=(110, 120, 80), outline=(40, 40, 40), width=2)
    d.text((M + (POWER_YARD[0] + POWER_YARD[2] + 1) * S / 2, M + (POWER_YARD[1] + POWER_YARD[3] + 1) * S / 2), 'Strom',
           font=fs, fill=(240, 240, 220), anchor='mm')
    for (x, z, _, _) in MASTS:
        d.ellipse([M + x * S - 3, M + z * S - 3, M + x * S + 8, M + z * S + 8], fill=(250, 220, 60), outline=(40, 40, 40))
    # the player's stand
    px, pz = M + GATE_X * S, M - 4 * S
    d.polygon([(px, pz + 12), (px - 7, pz - 4), (px + 7, pz - 4)], fill=(200, 40, 40))
    d.text((px - 12, pz - 10), 'Hier stehst du beim Gründen (Blick in die Basis)', font=fs,
           fill=(150, 30, 30), anchor='ra')

    # legend
    y = D * S + 2 * M + 8
    d.text((M - BLEND * S + 8, y), 'Masterplan Stützpunkt', font=ft, fill=(30, 30, 30))
    items = [((120, 85, 50), 'Wachturm'), ((190, 170, 120), 'HESCO-Wall'), ((120, 90, 60), 'Stacheldraht (Linie)'),
             ((40, 40, 40), 'Maschendrahtzaun'), ((160, 160, 155), 'Betonplatten'), ((125, 125, 120), 'Pflaster'),
             ((70, 70, 70), 'Asphalt'), ((245, 245, 245), 'Tor'), ((200, 40, 40), 'Schranke'),
             ((250, 220, 60), 'Flutlicht'), ((30, 110, 40), 'MG-Stellung'), ((150, 100, 30), 'Panzerabwehr'),
             ((60, 170, 210), 'Nahbereichsabwehr'), ((50, 80, 200), 'Flugabwehr')]
    x = M - BLEND * S + 8
    row = 0
    for col, t in items:
        if x + 40 + d.textlength(t, font=f) > img.size[0] - 10:
            x = M - BLEND * S + 8
            row += 22
        d.rectangle([x, y + 40 + row, x + 16, y + 54 + row], fill=col)
        d.text((x + 22, y + 39 + row), t, font=f, fill=(30, 30, 30))
        x += 34 + d.textlength(t, font=f)
    d.text((M - BLEND * S + 8, y + 64 + row), f'Kern {CORE[2] - CORE[0]} x {CORE[3] - CORE[1]} Blöcke, gesamt {W} x {D}; '
           'dick umrandet = am Lagetisch baubar, sonst reservierte Bauplätze', font=fs, fill=(60, 60, 60))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    img.save(OUT)
    print('wrote', os.path.normpath(OUT), img.size)


if __name__ == '__main__':
    main()
