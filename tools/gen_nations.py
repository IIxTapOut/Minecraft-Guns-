#!/usr/bin/env python3
"""Uniforms of the three nations' soldiers (64x64, zombie/humanoid box-UV layout), one look per role:
Western Alliance in a multicam-like pattern with coyote gear and tan helmets, Eastern Bloc in a green digital
pattern with olive gear, People's Republic in a blue-green digital woodland. Faces vary by role, not by nation."""
import os
import random
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'textures', 'entity')

NATIONS = {
    'west': dict(camo='multicam', vest=(122, 106, 78), pouch=(102, 88, 62), helmet=(150, 134, 100), helmet_d=(124, 110, 82),
                 cap=(150, 134, 100), band=(60, 90, 150), flag=[[(40, 70, 150), (236, 236, 236)], [(236, 236, 236), (40, 70, 150)]]),
    'east': dict(camo='emr', vest=(78, 86, 58), pouch=(64, 70, 46), helmet=(84, 96, 62), helmet_d=(64, 74, 48),
                 cap=(78, 90, 60), band=(170, 30, 30), flag=[[(236, 236, 236), (236, 236, 236)], [(40, 70, 170), (40, 70, 170)], [(190, 30, 30), (190, 30, 30)]]),
    'peoples': dict(camo='woodland', vest=(54, 70, 70), pouch=(44, 58, 58), helmet=(70, 88, 86), helmet_d=(52, 68, 66),
                    cap=(62, 84, 70), band=(190, 30, 30), flag=[[(226, 190, 40), (200, 34, 30)], [(200, 34, 30), (200, 34, 30)]]),
}
ROLES = ['rifleman', 'sniper', 'heavy', 'medic', 'officer']
SKINS = {'rifleman': (190, 146, 112), 'sniper': (150, 108, 80), 'heavy': (214, 172, 138), 'medic': (122, 86, 62), 'officer': (176, 130, 98)}
HAIR = {'rifleman': (54, 42, 32), 'sniper': (30, 26, 24), 'heavy': (120, 88, 52), 'medic': (24, 22, 22), 'officer': (70, 60, 50)}
BLACK, BELT, GLOVE, BOOT = (30, 30, 32), (42, 36, 26), (34, 34, 34), (48, 40, 30)
CROSS, WHITE = (190, 30, 30), (236, 236, 230)


def camo_field(kind, seed):
    rng = np.random.default_rng(seed)
    out = np.zeros((64, 64, 3), dtype=int)
    if kind == 'multicam':
        tan, brown, olive, dark = (156, 140, 104), (112, 94, 66), (106, 114, 74), (72, 64, 48)
        def blob(scale):
            small = rng.random((64 // scale + 2, 64 // scale + 2))
            return np.kron(small, np.ones((scale, scale)))[:64, :64]
        f1, f2, f3 = blob(3), blob(4), blob(2)
        for y in range(64):
            for x in range(64):
                out[y, x] = dark if f3[y, x] > 0.87 else brown if f1[y, x] > 0.63 else olive if f2[y, x] > 0.6 else tan
    else:
        if kind == 'emr':
            cols = [(110, 112, 78), (66, 78, 46), (104, 82, 56), (44, 44, 34)]
            weights = [0.45, 0.28, 0.17, 0.10]
        else:
            cols = [(86, 106, 104), (50, 66, 70), (128, 140, 122), (36, 42, 46)]
            weights = [0.42, 0.30, 0.18, 0.10]
        # digital: 2x2 squares, clustered (a coarse field picks the colour, a little noise breaks the edges)
        coarse = rng.random((22, 22))
        coarse = np.kron(coarse, np.ones((3, 3)))[:64, :64]
        fine = rng.random((32, 32))
        fine = np.kron(fine, np.ones((2, 2)))[:64, :64]
        v = coarse * 0.75 + fine * 0.25
        edges = np.cumsum(weights)
        for y in range(64):
            for x in range(64):
                i = int(np.searchsorted(edges, v[y, x] * edges[-1]))
                out[y, x] = cols[min(i, 3)]
    return out


def make(nation, role):
    N = NATIONS[nation]
    field = camo_field(N['camo'], hash(nation) & 0xFFFF)
    img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    rnd = random.Random(f'{nation}{role}')
    skin, hair = SKINS[role], HAIR[role]

    def jit(c, a=4):
        return tuple(max(0, min(255, v + rnd.randint(-a, a))) for v in c[:3]) + (255,)

    def camo(ax, ay):
        return tuple(field[ay, ax])

    def box(u, v, w, h, d, paint):
        faces = {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h),
                 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h)}
        for face, (x0, y0, fw, fh) in faces.items():
            for fy in range(fh):
                for fx in range(fw):
                    c = paint(face, fx, fy, fw, fh, x0 + fx, y0 + fy)
                    if c is not None:
                        img.putpixel((x0 + fx, y0 + fy), jit(c))

    def head(face, x, y, w, h, ax, ay):
        if face == 'front':
            if y <= 1:
                return hair
            if y == 3 and x in (1, 2, 5, 6):
                return (58, 42, 30) if x in (2, 5) else (232, 232, 228)
            if y == 6 and 2 <= x <= 5:
                return tuple(int(v * 0.8) for v in skin)
            return skin
        if face in ('left', 'right'):
            return skin if y >= 3 else hair
        if face == 'bottom':
            return skin
        return hair if face == 'top' or y <= 5 else skin

    def hat(face, x, y, w, h, ax, ay):
        if face == 'bottom':
            return None
        if role == 'officer':
            # peaked cap in the nation's colour, a coloured band, a badge
            if face == 'top' or (face != 'bottom' and y <= 1):
                return N['cap']
            if face != 'bottom' and y == 2:
                return N['band'] if not (face == 'front' and x in (3, 4)) else (220, 190, 70)
            if face == 'front' and y == 3:
                return (30, 30, 30)  # the peak
            return None
        if role == 'sniper':
            # boonie hat in the pattern, wide brim
            if face == 'top' or y <= 2:
                return camo(ax, ay)
            return None
        if face == 'top':
            return N['helmet'] if (x + y) % 5 else N['helmet_d']
        if y <= 2 or (face in ('left', 'right', 'back') and y <= 3):
            return N['helmet_d'] if y == (2 if face == 'front' else 3) else N['helmet']
        if face == 'front' and y == 0:
            return (20, 20, 20)
        return None

    def body(face, x, y, w, h, ax, ay):
        if y in (9, 10) and face not in ('top', 'bottom'):
            return BELT if not (face == 'front' and x in (3, 4) and y == 9) else (150, 150, 140)
        vest = role in ('rifleman', 'heavy', 'medic')
        if vest and face in ('front', 'back') and 1 <= y <= 8:
            if face == 'front' and 5 <= y <= 7 and x in (1, 2, 5, 6):
                return N['pouch']
            if role == 'medic' and face == 'back' and 2 <= y <= 6 and 2 <= x <= 5:
                return CROSS if x in (3, 4) or y == 4 else WHITE
            return N['vest'] if role != 'heavy' else tuple(int(v * 0.8) for v in N['vest'])
        if vest and face in ('left', 'right') and 1 <= y <= 7:
            return N['vest']
        if role == 'officer' and face == 'front' and y in (2, 3) and x in (1, 6):
            return (220, 190, 70)  # shoulder boards
        if role == 'sniper' and face == 'front' and y in (3, 4) and 1 <= x <= 6:
            return N['pouch']  # chest rig
        return camo(ax, ay)

    def arm(face, x, y, w, h, ax, ay):
        if face == 'bottom' or (face != 'top' and y >= h - 2):
            return GLOVE if role != 'officer' else skin
        if face == 'right' and 1 <= y <= len(N['flag']) and 1 <= x <= 2:
            return N['flag'][y - 1][x - 1]  # the flag on the sleeve
        if role == 'medic' and face in ('front', 'left', 'back') and 1 <= y <= 3:
            return CROSS if (y == 2 and x in (1, 2)) or (x == 1 and y in (1, 3)) else WHITE
        return camo(ax, ay)

    def leg(face, x, y, w, h, ax, ay):
        if face == 'bottom' or (face != 'top' and y >= h - 3):
            return BOOT if y != h - 3 else (36, 30, 22)
        if face == 'front' and y in (5, 6) and role != 'officer':
            return (44, 44, 40)  # knee pad
        return camo(ax, ay)

    box(0, 0, 8, 8, 8, head)
    box(32, 0, 8, 8, 8, hat)
    box(16, 16, 8, 12, 4, body)
    box(40, 16, 4, 12, 4, arm)
    box(0, 16, 4, 12, 4, leg)
    img.save(os.path.join(OUT, f'nation_{nation}_{role}.png'))


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for n in NATIONS:
        for r in ROLES:
            make(n, r)
    print('nation uniforms generated')
