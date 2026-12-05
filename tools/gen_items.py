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
