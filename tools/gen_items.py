#!/usr/bin/env python3
"""Flat 16x16 item textures + item/generated models for survival items (blueprints, ...)."""
import json, math, os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')


def save_tex(name, img):
    path = os.path.join(RES, 'textures', 'item', name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    mpath = os.path.join(RES, 'models', 'item', name + '.json')
    with open(mpath, 'w') as f:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'modernarms:item/{name}'}}, f)


# silhouettes drawn in white on the blueprint (x, y) pixel lists from small ascii pictures
SIL = {
    'smg': ["..............",
            ".###########..",
            "##############",
            "...##..##.....",
            "...##..##.....",
            "........#.....",
            "........#....."],
    'rifle': ["..............",
              "#.............",
              "##############",
              "###########...",
              "#...#.##......",
              "....#..#......",
              "........#....."],
    'marksman': [".....####.....",
                 "......##......",
                 "##############",
                 "#######.......",
                 "#...#.........",
                 "....#.........",
                 ".............."],
    'lmg': ["..............",
            "....####......",
            "##############",
            "########..#...",
            "#...#####.#...",
            "....####.#.#..",
            ".............."],
    'launcher': ["..............",
                 "..........#...",
                 ".#############",
                 "##############",
                 ".#############",
                 "...#.#....#...",
                 "...#.#........"],
    'armor': ["..............",
              "....####......",
              "..#######.....",
              ".############.",
              "############..",
              ".#.#.#.#.#.#..",
              ".##########..."],
}


def blueprint(kind):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    paper, grid, edge, line = (38, 84, 160, 255), (58, 108, 186, 255), (22, 52, 110, 255), (232, 242, 255, 255)
    # slightly rolled sheet: rectangle 1..14 x 2..13 with a darker rolled left edge
    for x in range(1, 15):
        for y in range(2, 14):
            c = paper
            if x % 3 == 0 or y % 3 == 0:
                c = grid
            if x in (1, 14) or y in (2, 13):
                c = edge
            px[x, y] = c
    for y in range(2, 14):
        px[1, y] = (16, 40, 90, 255)
        px[2, y] = edge
    for j, row in enumerate(SIL[kind]):
        for i, ch in enumerate(row[1:13]):
            if ch == '#':
                px[3 + i, 4 + j] = line
    # dimension line
    for x in range(4, 13):
        px[x, 12] = (170, 200, 240, 255)
    px[4, 11] = px[12, 11] = (170, 200, 240, 255)
    return img


if __name__ == '__main__':
    for k in SIL:
        save_tex('blueprint_' + k, blueprint(k))
    print('items generated')


# ------------------------------------------------------------------ gunsmith villager profession overlay (64x64)
def box_faces(u, v, w, h, d):
    """Vanilla cube UV layout: dict face -> (x, y, w, h)."""
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h),
            'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}


def gunsmith_overlay():
    import random
    rnd = random.Random(7)
    img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    px = img.load()
    olive, olive_d, pouch, strap, black, brass = (92, 96, 58, 255), (70, 74, 44, 255), (60, 52, 36, 255), (40, 40, 34, 255), (30, 30, 30, 255), (190, 150, 70, 255)

    def fill(rect, col, rows=None, jitter=8):
        x, y, w, h = rect
        for j in range(h if rows is None else min(rows, h)):
            for i in range(w):
                c = tuple(max(0, min(255, ch + rnd.randint(-jitter, jitter))) for ch in col[:3]) + (255,)
                px[x + i, y + j] = c

    # tactical vest on the jacket layer (box 8x20x6 at 0,38): upper 11 rows
    j = box_faces(0, 38, 8, 20, 6)
    fill(j['top'], olive)
    for f in ('front', 'back', 'left', 'right'):
        fill(j[f], olive, rows=11)
    fx, fy, fw, fh = j['front']
    for i in range(fw):                       # belt line
        px[fx + i, fy + 11] = strap
    for k in range(3):                        # magazine pouches with brass tips
        x0 = fx + k * 3
        for i in range(2):
            for jj in range(4):
                px[x0 + i, fy + 6 + jj] = pouch
            px[x0 + i, fy + 5] = brass
    for jj in range(11):                      # shoulder straps
        px[fx + 1, fy + jj] = olive_d if jj < 5 else px[fx + 1, fy + jj]
        px[fx + 6, fy + jj] = olive_d if jj < 5 else px[fx + 6, fy + jj]
    # black cap on the hat layer (8x10x8 at 32,0): top + upper two rows of the sides, brim at the front
    h = box_faces(32, 0, 8, 10, 8)
    fill(h['top'], black, jitter=5)
    for f in ('front', 'back', 'left', 'right'):
        fill(h[f], black, rows=2, jitter=5)
    hx, hy, hw, hh = h['front']
    for i in range(hw):
        px[hx + i, hy + 2] = (45, 45, 45, 255)
    return img


def save_entity(path, img):
    full = os.path.join(RES, 'textures', 'entity', path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    img.save(full)


if __name__ == '__main__':
    ov = gunsmith_overlay()
    save_entity('villager/profession/gunsmith.png', ov)
    save_entity('zombie_villager/profession/gunsmith.png', ov)
    with open(os.path.join(RES, 'textures', 'entity', 'villager', 'profession', 'gunsmith.png.mcmeta'), 'w') as f:
        json.dump({'villager': {'hat': 'partial'}}, f)
    print('villager overlay generated')


# ------------------------------------------------------------------ sandbags block (staggered burlap bags)
def sandbag_tex(top):
    import random
    rnd = random.Random(11 if top else 12)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    base = (186, 160, 112)
    rows, bag_w = (2, 16) if top else (4, 8)
    bag_h = 16 // rows
    for y in range(16):
        r, v = divmod(y, bag_h)
        shift = 0 if top else (r % 2) * 4
        for x in range(16):
            u = (x + shift) % bag_w
            edge_u = min(u, bag_w - 1 - u)
            shade = 1.0
            if v == 0: shade = 1.12                      # bag bulges towards the light at the top
            elif v == bag_h - 1: shade = 0.62            # dark seam between rows
            elif v == bag_h - 2: shade = 0.86
            if edge_u == 0: shade *= 0.72               # bag ends meet
            elif edge_u == 1: shade *= 0.9
            if top and v in (1, bag_h - 3) and 3 < u < bag_w - 4 and u % 3 == 0:
                shade *= 0.8                             # stitching on the top of the bags
            n = rnd.uniform(0.92, 1.08) * (0.96 if (x + y) % 2 else 1.0)   # burlap weave
            px[x, y] = tuple(max(0, min(255, int(c * shade * n))) for c in base) + (255,)
    return img


def save_block_tex(name, img):
    path = os.path.join(RES, 'textures', 'block', name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def wjson(rel, obj):
    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)


if __name__ == '__main__':
    save_block_tex('sandbags', sandbag_tex(False))
    save_block_tex('sandbags_top', sandbag_tex(True))
    wjson('models/block/sandbags.json', {'parent': 'minecraft:block/cube_column',
                                         'textures': {'side': 'modernarms:block/sandbags', 'end': 'modernarms:block/sandbags_top'}})
    wjson('models/item/sandbags.json', {'parent': 'modernarms:block/sandbags'})
    wjson('blockstates/sandbags.json', {'variants': {'': {'model': 'modernarms:block/sandbags'}}})
    print('sandbags generated')


# ------------------------------------------------------------------ ballistic gear + medical items
OLIVE = (98, 103, 62); OLIVE_D = (72, 76, 44); OLIVE_L = (122, 127, 82); STRAP = (52, 54, 38)


def jitter(rnd, col, j=7):
    return tuple(max(0, min(255, c + rnd.randint(-j, j))) for c in col[:3]) + (255,)


def ballistic_layer():
    import random
    rnd = random.Random(21)
    img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    px = img.load()

    def fill(rect, col, rows=None, cols=None):
        x, y, w, h = rect
        for j in range(h):
            if rows is not None and j not in rows: continue
            for i in range(w):
                if cols is not None and i not in cols: continue
                px[x + i, y + j] = jitter(rnd, col)

    # helmet: shell over the top half of the head, ear cut-outs, rail and NVG mount at the front
    h = box_faces(0, 0, 8, 8, 8)
    fill(h['top'], OLIVE)
    for f in ('right', 'left', 'back'):
        fill(h[f], OLIVE, rows=range(0, 4))
        x, y, w, _ = h[f]
        for i in range(w): px[x + i, y + 4] = jitter(rnd, OLIVE_D)
    fill(h['front'], OLIVE, rows=range(0, 2))
    fx, fy, _, _ = h['front']
    for i in range(8): px[fx + i, fy + 2] = jitter(rnd, OLIVE_D)
    for i in (3, 4):
        px[fx + i, fy] = (40, 40, 40, 255)
        px[fx + i, fy + 1] = (55, 55, 55, 255)
    for f in ('right', 'left'):                    # side rails
        x, y, w, _ = h[f]
        for i in range(1, w - 1): px[x + i, y + 2] = jitter(rnd, STRAP)
    # plate carrier: front/back plates, cummerbund on the sides, magazine pouches in front
    b = box_faces(16, 16, 8, 12, 4)
    fill(b['top'], OLIVE, cols=(0, 1, 6, 7))
    for f in ('front', 'back'):
        fill(b[f], OLIVE, rows=range(0, 9))
        x, y, w, _ = b[f]
        for j in range(9):
            for i in (0, w - 1):
                px[x + i, y + j] = jitter(rnd, OLIVE_D)
        for i in range(w):
            px[x + i, y + 8] = jitter(rnd, STRAP)
    for f in ('right', 'left'):
        fill(b[f], OLIVE_D, rows=range(3, 9))
    fx, fy, _, _ = b['front']
    for k in range(3):                                 # three rifle magazine pouches with flaps
        x0 = fx + 1 + k * 2
        for j in range(4, 8):
            px[x0, fy + j] = jitter(rnd, OLIVE_L if j == 4 else OLIVE)
        px[x0, fy + 3] = jitter(rnd, STRAP)
    for i in range(2, 6):                              # admin pouch strip
        px[fx + i, fy + 1] = jitter(rnd, OLIVE_L)
    bx, by, _, _ = b['back']
    for i in (3, 4):
        px[bx + i, by] = jitter(rnd, STRAP)            # drag handle
    path = os.path.join(RES, 'textures', 'models', 'armor', 'ballistic_layer_1.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def icon(rows, pal, seed=5):
    import random
    rnd = random.Random(seed)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal:
                px[x, y] = jitter(rnd, pal[ch], 5)
    return img


ICONS = {
    'ballistic_helmet': ([
        "................",
        "................",
        ".....######.....",
        "...##LLLLLL##...",
        "..#LLLLMMLLLL#..",
        "..#LLLLMMLLLLL#.",
        ".#LLLLLLLLLLLL#.",
        ".#OOOOOOOOOOOO#.",
        ".#OSSSSSSSSSSO#.",
        ".#OO#......#OO#.",
        ".#OO#......#OO#.",
        "..##........##..",
        "....S......S....",
        ".....S....S.....",
        "......SSSS......",
        "................"], {'#': OLIVE_D, 'L': OLIVE_L, 'O': OLIVE, 'S': STRAP, 'M': (50, 50, 50)}),
    'plate_carrier': ([
        "................",
        "...SS......SS...",
        "...SS......SS...",
        "..#OO######OO#..",
        "..#OOOOOOOOOO#..",
        "..#OLLLLLLLLO#..",
        "..#OOOOOOOOOO#..",
        "..#OOOOOOOOOO#..",
        "..#PP#PP#PP#O#..",
        "..#PP#PP#PP#O#..",
        "..#PP#PP#PP#O#..",
        "..#OOOOOOOOOO#..",
        "..SSSSSSSSSSSS..",
        "..#OOOOOOOOOO#..",
        "...##########...",
        "................"], {'#': OLIVE_D, 'L': OLIVE_L, 'O': OLIVE, 'S': STRAP, 'P': (84, 90, 52)}),
    'ballistic_plate': ([
        "................",
        "................",
        "....########....",
        "...#GGGGGGGG#...",
        "..#GGLLLLLLGG#..",
        "..#GLLLLLLLLG#..",
        "..#GLLLLLLLLG#..",
        "..#GLLLLLLLLG#..",
        "..#GLLLLLLLLG#..",
        "..#GLLLLLLLLG#..",
        "..#GGLLLLLLGG#..",
        "..#GGGGGGGGGG#..",
        "...##########...",
        "................",
        "................",
        "................"], {'#': (60, 62, 66), 'G': (120, 124, 128), 'L': (156, 160, 164)}),
    'bandage': ([
        "................",
        "................",
        "................",
        "....######......",
        "...#WWWWWW#.....",
        "..#WWWWWWWW#....",
        "..#WWWBBWWW#....",
        "..#WWBBBBWW#WWW.",
        "..#WWBBBBWWWWWWW",
        "..#WWWBBWWW#WWW.",
        "..#WWWWWWWW#....",
        "...#WWWWWW#.....",
        "....######......",
        "................",
        "................",
        "................"], {'#': (170, 160, 140), 'W': (236, 230, 214), 'B': (196, 186, 160)}),
    'medkit': ([
        "................",
        "......####......",
        ".....#....#.....",
        "..############..",
        ".#RRRRRRRRRRRR#.",
        ".#RRRRRWWRRRRR#.",
        ".#RRRRRWWRRRRR#.",
        ".#RRRWWWWWWRRR#.",
        ".#RRRWWWWWWRRR#.",
        ".#RRRRRWWRRRRR#.",
        ".#RRRRRWWRRRRR#.",
        ".#DDDDDDDDDDDD#.",
        ".#RRRRRRRRRRRR#.",
        "..############..",
        "................",
        "................"], {'#': (70, 20, 20), 'R': (176, 34, 34), 'D': (130, 26, 26), 'W': (240, 240, 240)}),
}


def bleeding_icon():
    img = Image.new('RGBA', (18, 18), (0, 0, 0, 0))
    px = img.load()
    for y in range(18):
        for x in range(18):
            # drop: circle at the bottom, cone to the top
            cx, cy, r = 8.5, 11.0, 5.0
            in_circle = (x - cx) ** 2 + (y - cy) ** 2 <= r * r
            in_cone = 2 <= y <= 11 and abs(x - cx) <= (y - 2) * 0.55
            if in_circle or in_cone:
                shade = 1.0 - 0.35 * (y / 17)
                c = (int(200 * shade), int(20 * shade), int(24 * shade), 255)
                if (x - 6.5) ** 2 + (y - 9.5) ** 2 < 2.2: c = (255, 140, 140, 255)
                px[x, y] = c
    path = os.path.join(RES, 'textures', 'mob_effect', 'bleeding.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


if __name__ == '__main__':
    ballistic_layer()
    for name, (rows, pal) in ICONS.items():
        save_tex(name, icon(rows, pal))
    bleeding_icon()
    print('gear generated')


# ------------------------------------------------------------------ barbed wire (cross model) + claymore
def barbed_wire_tex():
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    metal, dark, spike = (150, 150, 146, 255), (92, 92, 90, 255), (190, 190, 186, 255)
    # two overlapping coils seen from the side: ellipses that repeat along the width
    for cx in (3.5, 9.5, 15.5):
        for t in range(0, 360, 6):
            a = math.radians(t)
            x = int(round(cx + 3.4 * math.cos(a)))
            y = int(round(8.5 + 6.2 * math.sin(a)))
            if 0 <= x < 16 and 0 <= y < 16:
                px[x, y] = metal if math.sin(a) < 0.3 else dark
    for x, y in ((1, 3), (6, 2), (11, 4), (14, 13), (4, 14), (9, 13), (2, 9), (12, 8), (7, 7)):
        px[x, y] = spike
        if x + 1 < 16: px[x + 1, y] = dark
    return img


def claymore_tex():
    import random
    rnd = random.Random(31)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = jitter(rnd, OLIVE, 5)
    # raised lettering band "FRONT TOWARD ENEMY" as two light rows of dashes on the front area (x 0..7, y 0..4)
    for x in range(1, 7):
        if x % 2: px[x, 1] = jitter(rnd, OLIVE_L, 3)
        if x % 3: px[x, 3] = jitter(rnd, OLIVE_L, 3)
    for x in range(8, 16):                    # darker back/side area
        for y in range(0, 6):
            px[x, y] = jitter(rnd, OLIVE_D, 4)
    for y in range(8, 16):                    # legs: dark steel
        for x in range(0, 4):
            px[x, y] = jitter(rnd, (60, 60, 58), 4)
    px[12, 10] = (40, 40, 40, 255)            # detonator well
    px[13, 10] = (40, 40, 40, 255)
    return img


def claymore_model():
    # front faces north (-z). uv on the 16x16 texture: front band 0..8 x 0..5, sides/back 8..16, legs 0..4 x 8..16
    body = {'from': [4, 1.5, 7], 'to': [12, 6.5, 9],
            'faces': {'north': {'uv': [0, 0, 8, 5], 'texture': '#0'}, 'south': {'uv': [8, 0, 16, 5], 'texture': '#0'},
                      'east': {'uv': [8, 6, 10, 11], 'texture': '#0'}, 'west': {'uv': [8, 6, 10, 11], 'texture': '#0'},
                      'up': {'uv': [8, 0, 16, 2], 'texture': '#0'}, 'down': {'uv': [8, 0, 16, 2], 'texture': '#0'}}}
    # the curved face: two angled wings on either side of the flat centre
    wing_l = dict(body, **{'from': [3, 1.5, 7.4], 'to': [5, 6.5, 9.2],
                           'rotation': {'angle': -22.5, 'axis': 'y', 'origin': [5, 4, 8]}})
    wing_r = dict(body, **{'from': [11, 1.5, 7.4], 'to': [13, 6.5, 9.2],
                           'rotation': {'angle': 22.5, 'axis': 'y', 'origin': [11, 4, 8]}})
    cap = {'from': [11.5, 6.5, 7.6], 'to': [12.5, 7.3, 8.4],
           'faces': {f: {'uv': [12, 10, 13, 11], 'texture': '#0'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
    legs = []
    for x, rot in ((5, 22.5), (10.5, -22.5)):
        for z0, z1, ang in ((8.6, 9.1, 22.5), (6.9, 7.4, -22.5)):
            legs.append({'from': [x, 0, z0], 'to': [x + 0.5, 2.5, z1],
                         'rotation': {'angle': ang, 'axis': 'x', 'origin': [x, 1.5, 8]},
                         'faces': {f: {'uv': [0, 8, 1, 12], 'texture': '#0'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}})
    return {'parent': 'minecraft:block/block', 'textures': {'0': 'modernarms:block/claymore', 'particle': 'modernarms:block/claymore'},
            'elements': [body, wing_l, wing_r, cap] + legs,
            'display': {'gui': {'rotation': [30, 200, 0], 'translation': [0, 2, 0], 'scale': [1.4, 1.4, 1.4]},
                        'ground': {'translation': [0, 3, 0], 'scale': [0.6, 0.6, 0.6]},
                        'fixed': {'scale': [1.2, 1.2, 1.2]},
                        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.6, 0.6, 0.6]},
                        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 2, 0], 'scale': [0.6, 0.6, 0.6]}}}


if __name__ == '__main__':
    import math  # noqa
    save_block_tex('barbed_wire', barbed_wire_tex())
    wjson('models/block/barbed_wire.json', {'parent': 'minecraft:block/cross', 'render_type': 'minecraft:cutout',
                                            'textures': {'cross': 'modernarms:block/barbed_wire'}})
    wjson('models/item/barbed_wire.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'modernarms:block/barbed_wire'}})
    wjson('blockstates/barbed_wire.json', {'variants': {'': {'model': 'modernarms:block/barbed_wire'}}})
    save_block_tex('claymore', claymore_tex())
    wjson('models/block/claymore.json', claymore_model())
    wjson('models/item/claymore.json', {'parent': 'modernarms:block/claymore'})
    wjson('blockstates/claymore.json', {'variants': {f'facing={d}': {'model': 'modernarms:block/claymore', 'y': r}
                                                     for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    print('defences generated')


# ------------------------------------------------------------------ supply crate, parachute, signal flare
def crate_tex(top):
    import random
    rnd = random.Random(41 if top else 42)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            frame = x in (0, 15) or y in (0, 15)
            plank_seam = (not top) and y % 5 == 0
            c = OLIVE_D if frame else (OLIVE_D if plank_seam else OLIVE)
            if top and not frame and (x == y or x == 15 - y):
                c = OLIVE_D                                   # cross bracing on the lid
            px[x, y] = jitter(rnd, c, 6)
    if not top:
        # white stencil: a parachute glyph in the middle
        glyph = ["..###..", ".#####.", "#.#.#.#", ".#.#.#.", "..#.#..", "...#...", "..###.."]
        for j, row in enumerate(glyph):
            for i, ch in enumerate(row):
                if ch == '#': px[4 + i, 4 + j] = jitter(rnd, (210, 206, 190), 4)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        px[x, y] = (40, 40, 40, 255)                          # bolts
    return img


def parachute_tex():
    img = Image.new('RGBA', (32, 16))
    px = img.load()
    for y in range(16):
        for x in range(32):
            c = (98, 104, 64) if x < 16 else (176, 164, 122)
            if y == 15: c = tuple(int(v * 0.75) for v in c)
            if x in (0, 15, 16, 31): c = tuple(int(v * 0.85) for v in c)
            px[x, y] = c + (255,)
    path = os.path.join(RES, 'textures', 'entity', 'parachute.png')
    img.save(path)


ICONS['signal_flare'] = ([
    "................",
    "................",
    "...........RR...",
    "..........RRRR..",
    ".........RRRR...",
    "........RRRR....",
    ".......RRRR.....",
    "......RRRR......",
    ".....WWWR.......",
    "....RRWW........",
    "...RRRR.........",
    "..GGRR..........",
    "..GGG...........",
    "...G............",
    "................",
    "................"], {'R': (196, 36, 30), 'W': (230, 230, 220), 'G': (60, 60, 60)})

if __name__ == '__main__':
    save_block_tex('supply_crate', crate_tex(False))
    save_block_tex('supply_crate_top', crate_tex(True))
    wjson('models/block/supply_crate.json', {'parent': 'minecraft:block/cube_column',
                                             'textures': {'side': 'modernarms:block/supply_crate', 'end': 'modernarms:block/supply_crate_top'}})
    wjson('models/item/supply_crate.json', {'parent': 'modernarms:block/supply_crate'})
    wjson('blockstates/supply_crate.json', {'variants': {'': {'model': 'modernarms:block/supply_crate'}}})
    parachute_tex()
    save_tex('signal_flare', icon(*ICONS['signal_flare']))
    print('supply assets generated')
