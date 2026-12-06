#!/usr/bin/env python3
"""Drone terminal block (textures, model, blockstates) and the Hellfire missile icon."""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

DARK, MID, LIGHT = (52, 56, 58), (78, 84, 86), (112, 118, 120)


def noise_fill(img, base, amp, seed):
    rnd = random.Random(seed)
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            j = rnd.randint(-amp, amp)
            px[x, y] = tuple(max(0, min(255, c + j)) for c in base) + (255,)
    return px


def metal():
    img = Image.new('RGBA', (16, 16))
    px = noise_fill(img, MID, 4, 1)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = DARK + (255,)
    for y in (5, 7, 9, 11):                     # vent slots
        for x in range(4, 12):
            px[x, y] = (30, 32, 34, 255)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px[x, y] = LIGHT + (255,)
    return img


def front():
    img = Image.new('RGBA', (16, 16))
    px = noise_fill(img, MID, 4, 2)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = DARK + (255,)
    for y in (6, 11):                           # two drawers with handles
        for x in range(2, 14):
            px[x, y] = DARK + (255,)
        for x in range(6, 10):
            px[x, y - 2] = LIGHT + (255,)
    px[12, 2] = (60, 220, 90, 255)              # power LEDs
    px[10, 2] = (230, 160, 40, 255)
    for x in range(2, 8):
        px[x, 2] = (30, 32, 34, 255)
    return img


def screen():
    """Camera picture of a drone: green-grey terrain, a road, the reticle and text lines."""
    img = Image.new('RGBA', (16, 16))
    rnd = random.Random(3)
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = 60 + rnd.randint(-10, 10) + (y * 2)
            px[x, y] = (v // 2, v, v // 2 + 8, 255)
    for i in range(16):
        x = int(3 + i * 0.6)
        if 0 <= x < 16:
            px[x, i] = (150, 170, 140, 255)
    for x in range(5, 11):
        px[x, 8] = (210, 240, 210, 255)
    for y in range(5, 11):
        px[8, y] = (210, 240, 210, 255)
    for x in (1, 2, 3, 4, 11, 12, 13):
        px[x, 1] = (140, 230, 140, 255)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (24, 26, 28, 255)
    return img


def keyboard():
    img = Image.new('RGBA', (16, 16))
    px = noise_fill(img, DARK, 3, 4)
    for y in range(2, 14, 3):
        for x in range(1, 15, 2):
            px[x, y] = (150, 154, 156, 255)
            px[x, y + 1] = (120, 124, 126, 255)
    for x in range(10, 15):                     # joystick base
        for y in range(2, 6):
            px[x, y] = (34, 36, 38, 255)
    px[12, 3] = (200, 60, 40, 255)
    return img


def main():
    gi.save_block_tex('drone_terminal_metal', metal())
    gi.save_block_tex('drone_terminal_front', front())
    gi.save_block_tex('drone_terminal_screen', screen())
    gi.save_block_tex('drone_terminal_keyboard', keyboard())
    m, f, s, k = ('modernarms:block/drone_terminal_' + n for n in ('metal', 'front', 'screen', 'keyboard'))

    def cube(frm, to, faces):
        return {'from': frm, 'to': to, 'faces': faces}

    def all_faces(tex, north=None, up=None):
        out = {d: {'texture': '#' + tex} for d in ('north', 'east', 'south', 'west', 'up', 'down')}
        if north:
            out['north'] = {'texture': '#' + north}
        if up:
            out['up'] = {'texture': '#' + up}
        return out

    gi.wjson('models/block/drone_terminal.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': m, 'metal': m, 'front': f, 'screen': s, 'keyboard': k},
        'elements': [
            cube([1, 0, 3], [15, 9, 15], all_faces('metal', north='front')),
            cube([0, 9, 1], [16, 10, 16], all_faces('metal')),
            cube([2, 10, 2], [14, 10.5, 7], all_faces('metal', up='keyboard')),
            cube([7, 10, 11], [9, 12, 13], all_faces('metal')),
            cube([1, 11, 10], [15, 16, 11.5], all_faces('metal', north='screen')),
        ]})
    gi.wjson('blockstates/drone_terminal.json', {'variants': {
        f'facing={d}': {'model': 'modernarms:block/drone_terminal', 'y': r}
        for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/drone_terminal.json', {'parent': 'modernarms:block/drone_terminal'})


if __name__ == '__main__':
    main()
