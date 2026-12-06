#!/usr/bin/env python3
"""Barracks block (textures, model, blockstates) and the field radio icon."""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

OL, OD, OLL = gi.OLIVE, gi.OLIVE_D, gi.OLIVE_L
BK = (34, 34, 36)


def planks(seed):
    rnd = random.Random(seed)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            base = (98, 104, 66) if (y // 4) % 2 == 0 else (90, 96, 60)
            if y % 4 == 3:
                base = (62, 66, 42)  # gap between the boards
            j = rnd.randint(-5, 5)
            px[x, y] = tuple(max(0, min(255, c + j)) for c in base) + (255,)
        # board ends, staggered
    for y in range(16):
        x = 5 if (y // 4) % 2 == 0 else 12
        if y % 4 != 3:
            px[x, y] = (66, 70, 44, 255)
    return img


def side():
    img = planks(1)
    px = img.load()
    # a small window with a frame
    for y in range(4, 9):
        for x in range(9, 14):
            edge = y in (4, 8) or x in (9, 13)
            px[x, y] = (54, 46, 32, 255) if edge else ((120, 150, 170, 255) if (x + y) % 3 else (160, 186, 200, 255))
    return img


def front():
    img = planks(2)
    px = img.load()
    # door
    for y in range(6, 16):
        for x in range(5, 11):
            edge = x in (5, 10) or y == 6
            px[x, y] = (48, 40, 28, 255) if edge else ((86, 66, 42, 255) if x % 2 else (78, 60, 38, 255))
    px[9, 11] = (200, 180, 90, 255)  # handle
    # a white stencilled star over the door
    star = ["..#..", ".###.", "#####", ".#.#."]
    for dy, row in enumerate(star):
        for dx, ch in enumerate(row):
            if ch == '#':
                px[6 + dx, 1 + dy] = (226, 226, 216, 255)
    return img


def top():
    rnd = random.Random(3)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            ridge = x % 4 in (0, 1)
            base = (104, 110, 96) if ridge else (82, 88, 76)
            j = rnd.randint(-4, 4)
            px[x, y] = tuple(c + j for c in base) + (255,)
    return img


RADIO = ([
    ".............#..",
    ".............#..",
    "............#...",
    "............#...",
    "...........#....",
    "..##########D#..",
    "..#OOOOOOOOOOO#.",
    "..#OKKKKOOGGGO#.",
    "..#OKSKSOOGRGO#.",
    "..#OKKKKOOGGGO#.",
    "..#OKSKSOOOOOO#.",
    "..#OKKKKOOWOWO#.",
    "..#OOOOOOOOOOO#.",
    "..#LLLLLLLLLLL#.",
    "...###########..",
    "................"], {'#': BK, 'O': OL, 'L': OD, 'K': (44, 44, 44), 'S': (70, 70, 70), 'G': (60, 60, 60),
                         'R': (220, 60, 40), 'W': (210, 210, 200), 'D': (30, 30, 30)})


def main():
    gi.save_block_tex('barracks_side', side())
    gi.save_block_tex('barracks_front', front())
    gi.save_block_tex('barracks_top', top())
    gi.wjson('models/block/barracks.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'top': 'modernarms:block/barracks_top', 'front': 'modernarms:block/barracks_front', 'side': 'modernarms:block/barracks_side'}})
    gi.wjson('blockstates/barracks.json', {'variants': {
        f'facing={d}': {'model': 'modernarms:block/barracks', 'y': r} for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/barracks.json', {'parent': 'modernarms:block/barracks'})
    gi.save_tex('radio', gi.icon(*RADIO, seed=9))
    print('soldier assets generated')


if __name__ == '__main__':
    main()
