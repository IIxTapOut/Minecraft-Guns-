#!/usr/bin/env python3
"""Reloading: icons for the empty cases of every caliber, the reloading press block (textures, model, blockstates)."""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

BRASS, BRASS_L, BRASS_D, OUT = (196, 156, 64), (236, 204, 110), (128, 94, 34), (60, 44, 20)

# (case length, body width, neck width or 0 for a straight case, rim) in pixels
CASES = {
    '9mm': (6, 3, 0, False), '45acp': (6, 4, 0, False), '357': (8, 3, 0, True), '50ae': (8, 4, 0, True),
    '57x28': (9, 3, 2, False), '46x30': (9, 3, 2, False), '556': (10, 3, 2, False), '545x39': (10, 3, 2, False),
    '762x39': (10, 4, 2, False), '762x54r': (12, 4, 2, True), '762x51': (12, 4, 2, False), '338lm': (13, 4, 2, False),
    '50bmg': (14, 5, 3, False), '12g': (11, 5, 0, True),
}


def case(px, x0, y_base, length, w, neck, rim, hull=False):
    """One upright case, base at y_base, left edge at x0."""
    shoulder = int(length * 0.72) if neck else length
    for i in range(length):
        y = y_base - i
        width = w if i < shoulder else neck
        off = (w - width) // 2
        for k in range(width):
            x = x0 + off + k
            if hull and i >= 3:
                c = (170, 40, 34) if k > 0 else (210, 70, 60)       # red plastic hull above the brass head
                if k == width - 1: c = (120, 26, 22)
            else:
                c = BRASS_L if k == 0 else BRASS_D if k == width - 1 else BRASS
            px[x, y] = c + (255,)
        # outline left/right
        if 0 <= x0 + off - 1: px[x0 + off - 1, y] = OUT + (255,)
        if x0 + off + width < 16: px[x0 + off + width, y] = OUT + (255,)
    # open mouth at the top: dark inside
    top = y_base - length + 1
    nw = neck or w
    off = (w - nw) // 2
    for k in range(nw):
        px[x0 + off + k, top] = (70, 50, 22, 255) if hull else (96, 70, 26, 255)
    if top - 1 >= 0:
        for k in range(-1, nw + 1):
            if 0 <= x0 + off + k < 16: px[x0 + off + k, top - 1] = OUT + (255,)
    # base: extractor groove or rim
    if rim:
        for k in range(-1, w + 1):
            if 0 <= x0 + k < 16: px[x0 + k, y_base] = BRASS_D + (255,)
    else:
        for k in range(w):
            px[x0 + k, y_base - 1] = BRASS_D + (255,)
    for k in range(-1, w + 1):
        if 0 <= x0 + k < 16 and y_base + 1 < 16: px[x0 + k, y_base + 1] = OUT + (255,)


def casing_icon(name):
    length, w, neck, rim = CASES[name]
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    hull = name == '12g'
    # two cases standing side by side, one a little in front
    x0 = (16 - (2 * w + 2)) // 2
    case(px, x0, 13, length - 1, w, neck, rim, hull)
    case(px, x0 + w + 2, 14, length, w, neck, rim, hull)
    return img


def noise(img, base, amp, seed):
    rnd = random.Random(seed)
    px = img.load()
    for y in range(16):
        for x in range(16):
            j = rnd.randint(-amp, amp)
            px[x, y] = tuple(max(0, min(255, c + j)) for c in base) + (255,)
    return px


def tex_frame():
    img = Image.new('RGBA', (16, 16))
    px = noise(img, (46, 96, 60), 5, 1)          # green painted cast iron
    for i in range(16):
        px[i, 0] = px[0, i] = (32, 70, 42, 255)
        px[i, 15] = px[15, i] = (28, 60, 36, 255)
    return img


def tex_steel():
    img = Image.new('RGBA', (16, 16))
    px = noise(img, (150, 154, 158), 6, 2)
    for y in range(0, 16, 4):
        for x in range(16):
            px[x, y] = (128, 132, 136, 255)
    return img


def tex_base():
    img = Image.new('RGBA', (16, 16))
    px = noise(img, (70, 52, 36), 6, 3)          # wooden bench board
    for y in (4, 9, 13):
        for x in range(16):
            px[x, y] = (54, 40, 26, 255)
    return img


def tex_brass():
    img = Image.new('RGBA', (16, 16))
    noise(img, BRASS, 8, 4)
    return img


def tex_knob():
    img = Image.new('RGBA', (16, 16))
    noise(img, (30, 30, 32), 3, 5)
    return img


def main():
    for name in CASES:
        gi.save_tex('casing_' + name, casing_icon(name))
    for n, f in (('frame', tex_frame), ('steel', tex_steel), ('base', tex_base), ('brass', tex_brass), ('knob', tex_knob)):
        gi.save_block_tex('reloading_press_' + n, f())
    t = {n: 'modernarms:block/reloading_press_' + n for n in ('frame', 'steel', 'base', 'brass', 'knob')}

    def cube(frm, to, tex, rot=None):
        # fixed UVs: parts sticking out of the block would otherwise sample the neighbouring atlas sprites
        e = {'from': frm, 'to': to, 'faces': {d: {'texture': '#' + tex, 'uv': [2, 2, 14, 14]}
                                              for d in ('north', 'east', 'south', 'west', 'up', 'down')}}
        if rot:
            e['rotation'] = rot
        return e

    gi.wjson('models/block/reloading_press.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': t['frame'], **t},
        'elements': [
            cube([1, 0, 1], [15, 2, 15], 'base'),                     # bench board
            cube([4, 2, 4], [12, 4, 14], 'frame'),                    # foot
            cube([6, 4, 10], [10, 15, 13], 'frame'),                  # column at the back ("O" frame)
            cube([6, 12, 3], [10, 15, 10], 'frame'),                  # head over the die
            cube([7, 4, 4], [9, 6, 8], 'frame'),                      # shell holder post
            cube([7.25, 6, 5.25], [8.75, 6.5, 6.75], 'brass'),         # a case in the shell holder
            cube([7.5, 6.5, 5.5], [8.5, 8, 6.5], 'brass'),
            cube([7, 9, 4.5], [9, 12, 7.5], 'steel'),                 # die screwed into the head
            cube([7.4, 8, 5.4], [8.6, 9, 6.6], 'steel'),
            cube([10, 12.5, 7], [11, 13.5, 9], 'steel'),              # lever pivot
            cube([10.5, 13, 0], [11.5, 14, 9], 'steel',               # handle, swung up a little
                 {'origin': [11, 13.5, 8], 'axis': 'x', 'angle': -22.5}),
            cube([10.25, 12.75, -1.5], [11.75, 14.25, 1], 'knob',
                 {'origin': [11, 13.5, 8], 'axis': 'x', 'angle': -22.5}),
            cube([2, 2, 9], [5, 5, 12], 'brass'),                     # a tray of cases on the bench
            cube([11, 2, 2], [14, 3, 4], 'steel'),                    # and one of bullets
        ]})
    gi.wjson('blockstates/reloading_press.json', {'variants': {
        f'facing={d}': {'model': 'modernarms:block/reloading_press', 'y': r}
        for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/reloading_press.json', {'parent': 'modernarms:block/reloading_press'})


if __name__ == '__main__':
    main()
