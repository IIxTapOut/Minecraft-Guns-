#!/usr/bin/env python3
"""Command post radio of a mercenary base: textures, models (defended / taken), blockstates, item model."""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

OLIVE, OLIVE_D, OLIVE_L = (78, 84, 52), (52, 56, 36), (104, 110, 72)


def noise(base, amp, seed):
    img = Image.new('RGBA', (16, 16))
    rnd = random.Random(seed)
    px = img.load()
    for y in range(16):
        for x in range(16):
            j = rnd.randint(-amp, amp)
            px[x, y] = tuple(max(0, min(255, c + j)) for c in base) + (255,)
    return img, px


def case():
    img, px = noise(OLIVE, 5, 11)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = OLIVE_D + (255,)
    for x in range(3, 13):                      # carrying strap
        px[x, 7] = (40, 40, 34, 255)
    return img


def front(lamp):
    img, px = noise(OLIVE_D, 4, 12)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (34, 36, 26, 255)
    for cx, cy in ((4, 5), (8, 5), (12, 5)):     # knobs
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                px[cx + dx, cy + dy] = (30, 30, 30, 255)
        px[cx, cy - 1] = (170, 170, 160, 255)
    for x in range(2, 10):                      # frequency display
        for y in (9, 10):
            px[x, y] = (40, 70, 50, 255)
    for x in (3, 5, 6, 8):
        px[x, 9] = (110, 220, 130, 255)
    for y in range(9, 14):                      # handset jack and speaker grille
        for x in range(11, 14):
            px[x, y] = (24, 24, 22, 255) if (x + y) % 2 else (60, 62, 50, 255)
    px[13, 2] = px[14, 2] = lamp + (255,)
    return img


def handset():
    img, px = noise((36, 36, 34), 3, 13)
    return img


def main():
    gi.save_block_tex('base_command_case', case())
    gi.save_block_tex('base_command_front', front((230, 60, 40)))
    gi.save_block_tex('base_command_front_taken', front((60, 220, 90)))
    gi.save_block_tex('base_command_handset', handset())
    pre = 'modernarms:block/base_command_'

    def faces(tex, north=None):
        out = {d: {'texture': '#' + tex} for d in ('north', 'east', 'south', 'west', 'up', 'down')}
        if north:
            out['north'] = {'texture': '#' + north}
        return out

    for name, fr in (('base_command', 'front'), ('base_command_taken', 'front_taken')):
        gi.wjson(f'models/block/{name}.json', {
            'parent': 'minecraft:block/block',
            'textures': {'particle': pre + 'case', 'case': pre + 'case', 'front': pre + fr, 'handset': pre + 'handset'},
            'elements': [
                # desk
                {'from': [0, 0, 2], 'to': [16, 6, 14], 'faces': faces('case')},
                # radio set
                {'from': [2, 6, 4], 'to': [14, 13, 12], 'faces': faces('case', north='front')},
                # handset on its cradle
                {'from': [3, 13, 6], 'to': [9, 14.5, 8], 'faces': faces('handset')},
                # whip antenna
                {'from': [12, 13, 9], 'to': [12.8, 16, 9.8], 'faces': faces('handset')},
            ]})
    gi.wjson('blockstates/base_command.json', {'variants': {
        f'captured={c},facing={d}': {'model': 'modernarms:block/base_command' + ('_taken' if c == 'true' else ''), 'y': r}
        for c in ('false', 'true') for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/base_command.json', {'parent': 'modernarms:block/base_command'})


if __name__ == '__main__':
    main()
