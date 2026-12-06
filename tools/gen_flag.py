#!/usr/bin/env python3
"""Flag point: textures, models (foot, pole, finial, the three flags), blockstates, item icon."""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402


def noise(base, amp, seed, size=(16, 16)):
    img = Image.new('RGBA', size)
    rnd = random.Random(seed)
    px = img.load()
    for y in range(size[1]):
        for x in range(size[0]):
            j = rnd.randint(-amp, amp)
            px[x, y] = tuple(max(0, min(255, c + j)) for c in base) + (255,)
    return img, px


def concrete():
    img, px = noise((150, 150, 146), 6, 21)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (118, 118, 114, 255)
    return img


def steel():
    img, px = noise((176, 180, 184), 5, 22)
    for y in range(16):
        px[0, y] = (130, 134, 138, 255)
        px[1, y] = (210, 214, 218, 255)
    return img


def finial():
    img, px = noise((200, 170, 70), 8, 23)
    return img


def cloth(field, emblem, seed):
    """A flag 16 wide, 10 high (in the 16x16 texture), with a little shading for the folds."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    rnd = random.Random(seed)
    px = img.load()
    for y in range(3, 13):
        for x in range(16):
            fold = 1.0 + 0.08 * ((x // 4) % 2 * 2 - 1)
            c = tuple(max(0, min(255, int(v * fold) + rnd.randint(-4, 4))) for v in field)
            px[x, y] = c + (255,)
    if emblem:
        emblem(px)
    for x in range(16):                        # hems
        for y in (3, 12):
            r, g, b, a = px[x, y]
            px[x, y] = (int(r * 0.8), int(g * 0.8), int(b * 0.8), 255)
    return img


def chevron(px):
    # a white chevron pointing at the hoist and a star: the players' side (an invented emblem, nobody's flag)
    for i in range(5):
        for t in range(2):
            px[2 + i + t, 3 + i] = (235, 235, 235, 255)
            px[2 + i + t, 12 - i] = (235, 235, 235, 255)
    for x, y in ((11, 6), (10, 7), (11, 7), (12, 7), (11, 8), (10, 9), (12, 9)):
        px[x, y] = (240, 220, 120, 255)


def blades(px):
    # two black crossed blades: the mercenaries
    for i in range(7):
        px[5 + i, 4 + i] = (20, 20, 20, 255)
        px[11 - i, 4 + i] = (20, 20, 20, 255)
    for x in (4, 12):
        px[x, 10] = px[x, 11] = (20, 20, 20, 255)


def plain(px):
    for x in range(16):                        # a grey band near the hoist
        if x < 3:
            for y in range(3, 13):
                px[x, y] = (200, 200, 196, 255)


def main():
    gi.save_block_tex('flag_base', concrete())
    gi.save_block_tex('flag_steel', steel())
    gi.save_block_tex('flag_finial', finial())
    gi.save_block_tex('flag_cloth_neutral', cloth((236, 236, 230), plain, 31))
    gi.save_block_tex('flag_cloth_players', cloth((44, 78, 150), chevron, 32))
    gi.save_block_tex('flag_cloth_mercenaries', cloth((168, 36, 30), blades, 33))
    b = 'modernarms:block/flag_'

    def faces(tex, uv=None):
        out = {}
        for d in ('north', 'east', 'south', 'west', 'up', 'down'):
            out[d] = {'texture': '#' + tex}
        return out

    gi.wjson('models/block/flag.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': b + 'base', 'base': b + 'base', 'steel': b + 'steel'},
        'elements': [
            {'from': [3, 0, 3], 'to': [13, 3, 13], 'faces': faces('base')},
            {'from': [4, 3, 4], 'to': [12, 4, 12], 'faces': faces('base')},
            {'from': [7, 4, 7], 'to': [9, 16, 9], 'faces': faces('steel')},
        ]})
    gi.wjson('models/block/flag_pole.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': b + 'steel', 'steel': b + 'steel'},
        'elements': [{'from': [7, 0, 7], 'to': [9, 16, 9], 'faces': faces('steel')}]})
    gi.wjson('models/block/flag_pole_top.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': b + 'steel', 'ball': b + 'finial'},
        'elements': [{'from': [6.5, 16, 6.5], 'to': [9.5, 19, 9.5], 'faces': faces('ball')}]})
    for side in ('neutral', 'players', 'mercenaries'):
        # the cloth flies east of the pole (turned with the facing), one pixel thick, 20 long, the top 10 of the block
        tex = '#cloth'
        gi.wjson(f'models/block/flag_cloth_{side}.json', {
            'parent': 'minecraft:block/block', 'textures': {'particle': b + 'cloth_' + side, 'cloth': b + 'cloth_' + side},
            'elements': [{'from': [9, 2, 7.6], 'to': [32, 16, 8.4], 'faces': {
                'north': {'texture': tex, 'uv': [16, 2.5, 0, 13]},
                'south': {'texture': tex, 'uv': [0, 2.5, 16, 13]},
                'east': {'texture': tex, 'uv': [15, 2.5, 16, 13]},
                'up': {'texture': tex, 'uv': [0, 3, 16, 4]},
                'down': {'texture': tex, 'uv': [0, 12, 16, 13]}}}]})
    rot = {'east': 0, 'south': 90, 'west': 180, 'north': 270}
    parts = [{'apply': {'model': 'modernarms:block/flag_pole'}},
             {'when': {'top': 'true'}, 'apply': {'model': 'modernarms:block/flag_pole_top'}}]
    for side in ('neutral', 'players', 'mercenaries'):
        for d, r in rot.items():
            parts.append({'when': {'cloth': side, 'facing': d}, 'apply': {'model': f'modernarms:block/flag_cloth_{side}', 'y': r}})
    gi.wjson('blockstates/flag_pole.json', {'multipart': parts})
    gi.wjson('blockstates/flag.json', {'variants': {f'facing={d}': {'model': 'modernarms:block/flag'} for d in rot}})

    # item: a little flag on a pole
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(1, 15):
        px[4, y] = (190, 194, 198, 255)
        px[5, y] = (130, 134, 138, 255)
    for x in range(3, 8):
        px[x, 15] = (140, 140, 136, 255)
    px[4, 0] = px[5, 0] = (210, 180, 80, 255)
    for y in range(2, 8):
        for x in range(6, 15):
            px[x, y] = (44, 78, 150, 255) if (x + y) % 5 else (60, 96, 170, 255)
    for i in range(3):
        px[7 + i, 3 + i] = px[7 + i, 6 - i] = (235, 235, 235, 255)
    gi.save_tex('flag', img)


if __name__ == '__main__':
    main()
