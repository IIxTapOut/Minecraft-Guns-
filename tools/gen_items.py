#!/usr/bin/env python3
"""Flat 16x16 item textures + item/generated models for survival items (blueprints, ...)."""
import json, os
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
