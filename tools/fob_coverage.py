#!/usr/bin/env python3
"""How much of the base the fixed defences can reach (docs/fob_coverage.png).

Builds the fully built base from the same pieces the game lays (data/modernarms/fob/*.json.gz), then asks for every
spot of ground in and round the base: can one of the posts see a man standing there (the middle of him, 0.9 above
the ground) within its range, its elevation and depression, with nothing solid between the muzzle and him? The chain
link fence and the barbed wire are see-through (bullets go through the mesh), everything else that is solid blocks.
The land round the levelled ground is taken as flat (it is not part of the plan).

Run: cd tools && python3 fob_coverage.py            (prints the shares, writes the picture)
     python3 fob_coverage.py --old                  (the posts as they were: low mount, little depression)
"""
import gzip, json, math, os, sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'modernarms', 'fob')
OUT = os.path.join(HERE, '..', 'docs', 'fob_coverage.png')
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'

sys.path.insert(0, HERE)
from gen_fob import DEFENSES, RAISED, CORE, EAST, PARK, AIRFIELD, AIRFIELD2  # noqa: E402

# pieces that a fully built base does not have: superseded stages and the retrofits of older bases
SKIP = ('retrofit', 'motor_pool_1', 'barracks_1')
# blocks a man can be seen (and shot) through
SEE_THROUGH = ('air', 'chain_link_fence', 'chain_link_fence_top', 'barbed_wire', 'ladder', 'torch', 'lantern', 'sign',
               'rail', 'carpet', 'button', 'pressure_plate', 'flower', 'short_grass', 'tall_grass', 'fern', 'tripwire',
               'vine', 'banner', 'redstone_wire', 'lever', 'snow')

PAD = 60                                  # ground round the plan that is looked at too
X0, Z0, X1, Z1 = -PAD, -PAD, 288 + PAD, 200 + PAD
Y0, Y1 = -2, 40
TARGET = 0.9                              # the middle of a man above the ground

# post kinds: pivot above the pad's floor, muzzle distance, max elevation and depression, range
NEW = {
    'defense_mg': dict(pivot=2.42, muzzle=1.6, up=60, down=45, range=96),
    'defense_at': dict(pivot=1.85, muzzle=0.85, up=30, down=40, range=120),
}
OLD = {
    'defense_mg': dict(pivot=1.62, muzzle=1.6, up=60, down=15, range=72),
    'defense_at': dict(pivot=1.05, muzzle=0.85, up=30, down=12, range=100),
}
AIR = {'defense_cram': 96, 'defense_sam': 180}


def see_through(name):
    return any(k in name for k in SEE_THROUGH)


def load_world():
    solid = np.zeros((X1 - X0, Y1 - Y0, Z1 - Z0), dtype=bool)
    # flat land everywhere below the surface
    solid[:, :(-1 - Y0) + 1, :] = True
    for f in sorted(os.listdir(DATA)):
        if not f.endswith('.json.gz') or f.startswith(SKIP):
            continue
        d = json.load(gzip.open(os.path.join(DATA, f)))
        b, pal = d['blocks'], d['palette']
        names = [p.split('[')[0].split(':')[-1] for p in pal]
        for i in range(0, len(b), 4):
            x, y, z, s = b[i], b[i + 1], b[i + 2], b[i + 3]
            if not (Y0 <= y < Y1):
                continue
            solid[x - X0, y - Y0, z - Z0] = not see_through(names[s])
    return solid


def coverage(solid, posts, kinds, step=2):
    xs = np.arange(X0, X1, step) + 0.5
    zs = np.arange(Z0, Z1, step) + 0.5
    gx, gz = np.meshgrid(xs, zs, indexing='ij')
    count = np.zeros(gx.shape, dtype=np.int16)
    for (pid, stage, kind, (cx, cz), (ox, oz)) in posts:
        if kind not in kinds:
            continue
        k = kinds[kind]
        floor = RAISED.get(kind, 0)
        px, pz, py = cx + 0.5, cz + 0.5, floor + k['pivot']
        dx, dz = gx - px, gz - pz
        dist = np.hypot(dx, dz)
        dy = TARGET - py
        ang = np.degrees(np.arctan2(dy, np.maximum(dist, 1e-6)))
        ok = (dist <= k['range']) & (ang >= -k['down']) & (ang <= k['up']) & (dist > 1.0)
        # the muzzle: out along the line to the target
        full = np.sqrt(dist ** 2 + dy ** 2)
        mx, my, mz = px + dx / full * k['muzzle'], py + dy / full * k['muzzle'], pz + dz / full * k['muzzle']
        idx = np.nonzero(ok)
        sx, sy, sz = mx[idx], my[idx], mz[idx]
        tx, tz = gx[idx], gz[idx]
        ln = np.sqrt((tx - sx) ** 2 + (TARGET - sy) ** 2 + (tz - sz) ** 2)
        n = int(np.ceil(ln.max() / 0.25)) if len(ln) else 0
        clear = np.ones(len(sx), dtype=bool)
        for s in range(1, n):
            t = np.minimum(s * 0.25 / np.maximum(ln, 1e-6), 0.999)
            live = clear & (s * 0.25 < ln - 0.3)
            if not live.any():
                break
            qx = np.floor(sx + (tx - sx) * t).astype(int) - X0
            qy = np.floor(sy + (TARGET - sy) * t).astype(int) - Y0
            qz = np.floor(sz + (tz - sz) * t).astype(int) - Z0
            inside = (qx >= 0) & (qx < solid.shape[0]) & (qy >= 0) & (qy < solid.shape[1]) & (qz >= 0) & (qz < solid.shape[2])
            hit = np.zeros(len(sx), dtype=bool)
            hit[inside] = solid[qx[inside], qy[inside], qz[inside]]
            clear &= ~(hit & live)
        seen = np.zeros(gx.shape, dtype=bool)
        seen[idx] = clear
        # a spot where the man would stand inside a wall or building is no spot at all
        count += seen
    return gx, gz, count


def standable(solid, gx, gz):
    qx = np.floor(gx).astype(int) - X0
    qz = np.floor(gz).astype(int) - Z0
    feet = solid[qx, 0 - Y0, qz] | solid[qx, 1 - Y0, qz]
    return ~feet


def zones():
    return {'Lager (innerhalb des Zauns)': (29, 4, 160, 79), 'Fahrzeugpark': PARK, 'Ostbereich': EAST,
            'Flugfeld': AIRFIELD, 'Flugfeld Stufe 2': AIRFIELD2}


def share(gx, gz, count, ok, rect, ring=0):
    x0, z0, x1, z1 = rect
    m = ok & (gx >= x0 - ring) & (gx < x1 + ring) & (gz >= z0 - ring) & (gz < z1 + ring)
    if ring:
        m &= ~((gx >= x0) & (gx < x1) & (gz >= z0) & (gz < z1))
    tot = m.sum()
    return (count[m] > 0).sum() / max(1, tot)


def main():
    old = '--old' in sys.argv
    kinds = OLD if old else NEW
    solid = load_world()
    gx, gz, mg = coverage(solid, DEFENSES, {k: v for k, v in kinds.items() if k == 'defense_mg'})
    _, _, at = coverage(solid, DEFENSES, {k: v for k, v in kinds.items() if k == 'defense_at'})
    ok = standable(solid, gx, gz)
    print('posts:', 'old' if old else 'new')
    for name, rect in zones().items():
        print(f'  {name:30s} MG {share(gx, gz, mg, ok, rect):5.0%}   Panzerabwehr {share(gx, gz, at, ok, rect):5.0%}')
    print(f'  {"20 Blöcke vor dem Zaun":30s} MG {share(gx, gz, mg, ok, (29, 4, 161, 80), 20):5.0%}'
          f'   Panzerabwehr {share(gx, gz, at, ok, (29, 4, 161, 80), 20):5.0%}')
    if old:
        return
    draw(solid, gx, gz, mg, at, ok)


def draw(solid, gx, gz, mg, at, ok):
    S = 3
    w, h = (X1 - X0) * S, (Z1 - Z0) * S
    img = Image.new('RGB', (w, h + 120), (232, 228, 215))
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(FONT, 14)
    fb = ImageFont.truetype(BOLD, 22)
    # ground: what a post covers
    step = gx[1, 0] - gx[0, 0]
    for i in range(gx.shape[0]):
        for j in range(gx.shape[1]):
            x, z = gx[i, j] - 0.5 - X0, gz[i, j] - 0.5 - Z0
            if not ok[i, j]:
                c = (120, 120, 120)
            elif mg[i, j] >= 2:
                c = (90, 170, 90)
            elif mg[i, j] == 1:
                c = (170, 210, 140)
            elif at[i, j]:
                c = (225, 200, 120)
            else:
                c = (215, 140, 120)
            d.rectangle([x * S, z * S, (x + step) * S - 1, (z + step) * S - 1], fill=c)
    # buildings: anything solid above the ground, darker
    top = solid[:, (2 - Y0):, :].any(axis=1)
    ys, xs = np.nonzero(top.T)
    for z, x in zip(ys, xs):
        d.rectangle([x * S, z * S, x * S + S - 1, z * S + S - 1], fill=(95, 95, 95))
    # the posts and their reach in the air
    for (pid, stage, kind, (cx, cz), _) in DEFENSES:
        X, Z = (cx + 0.5 - X0) * S, (cz + 0.5 - Z0) * S
        if kind in AIR:
            r = AIR[kind] * S
            d.ellipse([X - r, Z - r, X + r, Z + r], outline=(60, 90, 200) if kind == 'defense_sam' else (40, 160, 200), width=2)
        col = {'defense_mg': (20, 90, 20), 'defense_at': (150, 110, 20), 'defense_cram': (40, 160, 200),
               'defense_sam': (60, 90, 200)}[kind]
        d.ellipse([X - 7, Z - 7, X + 7, Z + 7], fill=col, outline=(0, 0, 0))
    y = h + 10
    d.text((10, y), 'Reichweite der festen Verteidigung (fertig ausgebaute Basis, Blick von oben)', font=fb, fill=(20, 20, 20))
    y += 36
    legend = [((90, 170, 90), 'Bodenziel: 2+ MG-Stellungen'), ((170, 210, 140), '1 MG-Stellung'),
              ((225, 200, 120), 'nur Panzerabwehr'), ((215, 140, 120), 'nicht erreichbar (Deckung, Totwinkel)'),
              ((95, 95, 95), 'Gebäude, Mauern')]
    x = 10
    for c, t in legend:
        d.rectangle([x, y, x + 18, y + 18], fill=c, outline=(0, 0, 0))
        d.text((x + 24, y + 1), t, font=f, fill=(20, 20, 20))
        x += 24 + d.textlength(t, font=f) + 22
    y += 30
    d.text((10, y), 'Kreise: Luftabwehr – Nahbereichsabwehr 96 Blöcke (hellblau), Flugabwehr-Raketen 180 Blöcke (blau)',
           font=f, fill=(20, 20, 20))
    img.save(OUT)
    print('wrote', os.path.normpath(OUT))


if __name__ == '__main__':
    main()
