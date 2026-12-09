#!/usr/bin/env python3
"""Textures out in the field: the cache note, the diving gear (icons and the armour layer: mask, tank on the back,
fins), footprints, tyre and track marks."""
import math
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

RES = gi.RES

ICONS = {
    'cache_note': ([
        "................",
        "................",
        "...PPPPPPPPP....",
        "..PPWWWWWWWPP...",
        "..PWWWWWWWWWP...",
        "..PWIIIWIIWWP...",
        "..PWWWWWWWWWP...",
        "..PWIIWIIIWWPP..",
        "..PWWWWWWWWWWP..",
        "..PWIIIIWXWWWP..",
        "..PWWWWWXWXWWP..",
        "..PWWIIWWXWWWP..",
        "...PWWWWWWWWWP..",
        "....PPPPPPPPP...",
        "................",
        "................"], {'P': (150, 128, 92), 'W': (226, 210, 170), 'I': (70, 62, 52), 'X': (178, 34, 34)}),
    'diving_mask': ([
        "................",
        "................",
        "................",
        "...SSSSSSSSSS...",
        "..SBBBBBBBBBBS..",
        ".SSBGGGGBGGGGBSS",
        ".S.BGLGGBGLGGB.S",
        ".S.BGGGGBGGGGB.S",
        ".S.BGGGGBGGGGB.S",
        ".SSBBBBBNBBBBBSS",
        "...BB..NNN..BB..",
        "....BBBBBBBBB...",
        "................",
        "................",
        "................",
        "................"], {'S': (30, 30, 30), 'B': (40, 40, 44), 'G': (120, 190, 220), 'L': (230, 245, 255), 'N': (60, 60, 64)}),
    'oxygen_tank': ([
        "......VVV.......",
        ".....VKKKV......",
        "......KKK.......",
        ".....YYYYY......",
        "....YYWYYYY.....",
        "....YWYYYYY.....",
        "....YWYYYYY.....",
        "....YYYYYYY.....",
        "....BBBBBBB.....",
        "....YYYYYYY.....",
        "....YYYYYYY.....",
        "....YYYYYYY.....",
        "....YYYYYYY.....",
        "....YYYYYYD.....",
        ".....DDDDD......",
        "................"], {'V': (60, 60, 64), 'K': (150, 150, 156), 'Y': (232, 190, 40), 'W': (255, 236, 140), 'B': (30, 30, 30),
                             'D': (180, 140, 20)}),
    'swim_fins': ([
        "................",
        "................",
        "...BB......BB...",
        "..BBBB....BBBB..",
        "..BYYB....BYYB..",
        "..BYYB....BYYB..",
        ".BYYYYB..BYYYYB.",
        ".BYYYYB..BYYYYB.",
        ".BYKYYB..BYYKYB.",
        "BYYKYYYBBYYYKYYB",
        "BYYKYYYBBYYYKYYB",
        "BYYKYYYBBYYYKYYB",
        "BYYYYYYBBYYYYYYB",
        ".BBBBBB..BBBBBB.",
        "................",
        "................"], {'B': (25, 25, 28), 'Y': (240, 200, 30), 'K': (200, 160, 20)}),
}


def diving_layer():
    """The armour layer: mask over the eyes (head), the tank on the back with straps (body), fins on the feet."""
    rnd = random.Random(7)
    img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    px = img.load()

    def put(x, y, c):
        j = rnd.randint(-6, 6)
        px[x, y] = (max(0, min(255, c[0] + j)), max(0, min(255, c[1] + j)), max(0, min(255, c[2] + j)), 255)

    black, glass, glint, yellow, dyellow = (34, 34, 38), (110, 180, 214), (225, 240, 250), (232, 190, 40), (180, 140, 20)
    # head: front (8..16, 8..16): the mask over rows 10..13, the strap round the sides and back
    for x in range(8, 16):
        for y in range(10, 14):
            put(x, y, black if y in (10, 13) or x in (8, 11, 12, 15) else glass)
    put(9, 11, glint)
    put(13, 11, glint)
    for x in list(range(0, 8)) + list(range(16, 32)):
        put(x, 11, black)
        put(x, 12, black)
    # body: straps over the front (20..28, 20..32), the tank on the back (32..40, 20..32)
    for y in range(20, 32):
        put(21, y, black)
        put(26, y, black)
    for x in range(20, 28):
        put(x, 26, black)
    for x in range(32, 40):
        for y in range(20, 32):
            if x in (32, 39):
                put(x, y, black)
            else:
                put(x, y, dyellow if x == 38 or y == 31 else (255, 230, 120) if x == 34 and 22 < y < 29 else yellow)
    for x in range(33, 39):
        put(x, 20, (150, 150, 156))
    # sides of the body (16..20 and 28..32): the tank's edge
    for y in range(20, 32):
        put(28, y, yellow)
        put(19, y, yellow)
    # feet (legs 0..16, 16..32): fins on the lowest rows of each side, and the sole spread out
    for x in range(0, 16):
        for y in range(29, 32):
            put(x, y, yellow if y < 31 else black)
    for x in range(8, 12):           # sole (bottom face of the leg: u 8..12, v 16..20)
        for y in range(16, 20):
            put(x, y, yellow)
    return img


def footprint():
    """A boot print: sole and heel with tread, darker than the ground, soft edges."""
    img = Image.new('RGBA', (16, 32), (0, 0, 0, 0))
    px = img.load()
    for y in range(32):
        for x in range(16):
            # sole: an ellipse in the front two thirds, heel: a smaller one at the back
            ds = ((x - 7.5) / 6.0) ** 2 + ((y - 10) / 10.0) ** 2
            dh = ((x - 7.5) / 5.0) ** 2 + ((y - 25) / 5.0) ** 2
            d = min(ds, dh)
            if d > 1:
                continue
            a = int(150 * min(1.0, (1 - d) * 3))
            tread = (y % 3 == 0) and d < 0.8
            v = 40 if tread else 70
            px[x, y] = (v, v, v, a if not tread else min(255, a + 40))
    return img


def tyre_track():
    """A strip of tyre tread: chevron blocks, tiling along its length."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            edge = x < 1 or x > 14
            chev = ((y + abs(x - 7.5) * 0.7) % 5) < 2.2
            a = 60 if edge else (150 if chev else 95)
            v = 55 if chev else 75
            px[x, y] = (v, v, v, a)
    return img


def track_mark():
    """The print of a tank track: broad cross bars."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            bar = (y % 4) < 2
            a = 165 if bar else 90
            if x < 1 or x > 14:
                a = 70
            v = 50 if bar else 72
            px[x, y] = (v, v, v, a)
    return img


def save_misc(name, img):
    path = os.path.join(RES, 'textures', 'misc', name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


if __name__ == '__main__':
    for name, (rows, pal) in ICONS.items():
        gi.save_tex(name, gi.icon(rows, pal))
    arm = os.path.join(RES, 'textures', 'models', 'armor')
    os.makedirs(arm, exist_ok=True)
    diving_layer().save(os.path.join(arm, 'diving_layer_1.png'))
    Image.new('RGBA', (64, 32), (0, 0, 0, 0)).save(os.path.join(arm, 'diving_layer_2.png'))
    save_misc('footprint', footprint())
    save_misc('tyre_track', tyre_track())
    save_misc('track_mark', track_mark())
    print('field textures generated')
