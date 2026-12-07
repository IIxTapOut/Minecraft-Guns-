#!/usr/bin/env python3
"""C4 charge, detonator and anti-tank mine: textures, models, blockstate."""
import json, math, os, random
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')


def wjson(rel, obj):
    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=1)


def save(kind, name, img):
    path = os.path.join(RES, 'textures', kind, name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def jit(rnd, c, a):
    return tuple(max(0, min(255, v + rnd.randint(-a, a))) for v in c[:3]) + (255,)


OLIVE, OLIVE_D, OLIVE_L = (86, 92, 52), (62, 66, 38), (112, 118, 72)
PUTTY, PUTTY_D = (196, 186, 150), (160, 150, 116)
WRAP, WRAP_D = (92, 98, 60), (70, 75, 44)


# ------------------------------------------------------------------ C4: two olive-wrapped blocks taped together, blasting cap
def c4_tex():
    rnd = random.Random(4)
    img = Image.new('RGBA', (32, 32))
    px = img.load()
    for y in range(32):
        for x in range(32):
            px[x, y] = jit(rnd, WRAP, 5)
    # top face (0..16 x 0..10): two blocks with a seam, a black stencilled label, tape bands
    for x in range(16):
        px[x, 5] = jit(rnd, WRAP_D, 3)
    for y in range(0, 10):
        for x in (3, 4, 11, 12):
            px[x, y] = jit(rnd, (40, 40, 36), 4)  # black tape
    for x in range(6, 10):
        px[x, 2] = (30, 32, 22, 255)
        px[x, 7] = (30, 32, 22, 255)
    px[7, 3] = px[8, 3] = (30, 32, 22, 255)
    # sides (0..16 x 12..16): the putty shows at the cut ends
    for y in range(12, 16):
        for x in range(16):
            px[x, y] = jit(rnd, WRAP_D, 4)
    for y in range(18, 22):
        for x in range(0, 10):
            px[x, y] = jit(rnd, PUTTY if (x + y) % 5 else PUTTY_D, 6)
    # blasting cap: aluminium; wires red and black
    for y in range(24, 28):
        for x in range(0, 4):
            px[x, y] = jit(rnd, (180, 182, 184), 6)
    for y in range(24, 28):
        for x in range(6, 8):
            px[x, y] = jit(rnd, (170, 30, 26), 8)
        for x in range(8, 10):
            px[x, y] = jit(rnd, (28, 28, 28), 4)
    # receiver box: dark plastic with a green LED
    for y in range(28, 32):
        for x in range(12, 20):
            px[x, y] = jit(rnd, (44, 46, 44), 4)
    px[13, 29] = (60, 220, 70, 255)
    return img


def box(fr, to, uvs, tex='#0', rot=None):
    faces = {f: {'uv': uvs.get(f, uvs.get('*')), 'texture': tex} for f in ('north', 'south', 'east', 'west', 'up', 'down')}
    e = {'from': fr, 'to': to, 'faces': faces}
    if rot: e['rotation'] = rot
    return e


def c4_model():
    # lies flat, length along x, bottom at y = 0; uv in 16ths of the 32 px texture
    body = box([3, 0, 5.5], [13, 2.5, 10.5], {'up': [0, 0, 8, 5], 'down': [0, 0, 8, 5], 'north': [0, 6, 8, 8], 'south': [0, 6, 8, 8],
                                               'east': [0, 9, 5, 11], 'west': [0, 9, 5, 11]})
    cap = box([7.2, 2.5, 7.3], [9.2, 3.3, 8.3], {'*': [0, 12, 2, 14]})
    red = box([9.2, 2.6, 7.5], [11.8, 2.9, 7.8], {'*': [3, 12, 4, 14]})
    black = box([9.2, 2.6, 8.0], [11.8, 2.9, 8.3], {'*': [4, 12, 5, 14]})
    recv = box([11.6, 2.5, 7.0], [13.0, 3.6, 9.0], {'*': [6, 14, 10, 16]})
    return {'parent': 'minecraft:block/block', 'textures': {'0': 'modernarms:item/c4', 'particle': 'modernarms:item/c4'},
            'elements': [body, cap, red, black, recv],
            'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, 2, 0], 'scale': [1.25, 1.25, 1.25]},
                        'ground': {'translation': [0, 3, 0], 'scale': [0.6, 0.6, 0.6]},
                        'fixed': {'rotation': [90, 0, 0], 'scale': [1.2, 1.2, 1.2]},
                        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 1], 'scale': [0.55, 0.55, 0.55]},
                        'firstperson_righthand': {'rotation': [10, 45, 0], 'translation': [0, 3, 0], 'scale': [0.6, 0.6, 0.6]},
                        'firstperson_lefthand': {'rotation': [10, 45, 0], 'translation': [0, 3, 0], 'scale': [0.6, 0.6, 0.6]}}}


# ------------------------------------------------------------------ detonator: a handheld radio firing device (flat item)
def detonator_tex():
    rnd = random.Random(7)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(5, 15):
        for x in range(4, 11):
            px[x, y] = jit(rnd, (58, 62, 48) if x not in (4, 10) else (40, 43, 33), 4)
    for y in range(1, 6):                           # antenna
        px[9, y] = (30, 30, 30, 255)
    px[9, 0] = (60, 60, 60, 255)
    for y in range(7, 10):                          # red firing button under a flip guard
        for x in range(6, 9):
            px[x, y] = jit(rnd, (190, 30, 28), 10)
    for x in range(5, 10):
        px[x, 6] = (150, 150, 140, 255)
    px[5, 11] = (60, 220, 70, 255)                  # armed light
    px[8, 11] = (220, 160, 40, 255)
    for x in range(5, 10):
        px[x, 13] = (32, 34, 28, 255)
    return img


# ------------------------------------------------------------------ anti-tank mine: a flat olive drum with a pressure plate
def at_mine_tex():
    rnd = random.Random(9)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = jit(rnd, OLIVE, 5)
    # top (0..10 x 0..10): rings and the pressure plate
    for y in range(10):
        for x in range(10):
            r = math.hypot(x - 4.5, y - 4.5)
            if 3.6 < r < 4.4: px[x, y] = jit(rnd, OLIVE_D, 4)
            if r < 2.0: px[x, y] = jit(rnd, OLIVE_L, 4)
            if 0.8 < r < 1.3: px[x, y] = jit(rnd, OLIVE_D, 3)
    px[4, 4] = px[5, 5] = (52, 54, 34, 255)
    # side band (0..16 x 11..14): yellow stencil marks
    for x in range(16):
        for y in range(11, 14):
            px[x, y] = jit(rnd, OLIVE_D, 4)
        if x % 4 == 1: px[x, 12] = (196, 176, 70, 255)
    # carrying handle steel
    for x in range(12, 16):
        for y in range(0, 2):
            px[x, y] = jit(rnd, (70, 70, 66), 4)
    return img


def at_mine_model():
    t = '#0'
    side = {'up': [0, 0, 10, 10], 'down': [0, 0, 10, 10], '*': [0, 11, 16, 13]}
    a = box([3.5, 0, 2.5], [12.5, 2.2, 13.5], side)
    b = box([2.5, 0, 3.5], [13.5, 2.2, 12.5], side)
    c = box([3, 0, 3], [13, 2.2, 13], side, rot={'angle': 45, 'axis': 'y', 'origin': [8, 1, 8]})
    plate = box([6.5, 2.2, 6.5], [9.5, 2.8, 9.5], {'*': [3, 3, 6, 6]})
    handle = box([12.5, 0.8, 7.4], [14.2, 1.4, 8.6], {'*': [12, 0, 16, 2]})
    return {'parent': 'minecraft:block/block', 'textures': {'0': 'modernarms:block/at_mine', 'particle': 'modernarms:block/at_mine'},
            'elements': [a, b, c, plate, handle],
            'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, 3, 0], 'scale': [1.1, 1.1, 1.1]},
                        'ground': {'translation': [0, 3, 0], 'scale': [0.6, 0.6, 0.6]},
                        'fixed': {'rotation': [90, 0, 0], 'scale': [1.0, 1.0, 1.0]},
                        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.5, 0.5, 0.5]},
                        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]}}}


# ------------------------------------------------------------------ parachute: the packed pack with harness straps and ripcord
def parachute_tex():
    rnd = random.Random(12)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(2, 14):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (2, 13)
            px[x, y] = jit(rnd, OLIVE_D if edge else OLIVE, 4)
    for x in range(3, 13):                          # closing flap seam
        px[x, 6] = jit(rnd, OLIVE_D, 3)
    for y in range(1, 16):                          # harness straps
        for x in (5, 10):
            if 0 <= y < 16: px[x, y] = jit(rnd, (52, 50, 40), 3)
    for x in range(4, 12):                          # chest strap
        px[x, 10] = jit(rnd, (52, 50, 40), 3)
    px[7, 10] = px[8, 10] = (150, 150, 140, 255)    # buckle
    for y in range(7, 10):                          # ripcord handle: red
        px[12, y] = (180, 36, 30, 255)
    px[13, 8] = (180, 36, 30, 255)
    return img


if __name__ == '__main__':
    save('item', 'parachute', parachute_tex())
    wjson('models/item/parachute.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'modernarms:item/parachute'}})
    save('item', 'c4', c4_tex())
    wjson('models/item/c4.json', c4_model())
    save('item', 'detonator', detonator_tex())
    wjson('models/item/detonator.json', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': 'modernarms:item/detonator'}})
    save('block', 'at_mine', at_mine_tex())
    wjson('models/block/at_mine.json', at_mine_model())
    wjson('models/item/at_mine.json', {'parent': 'modernarms:block/at_mine'})
    wjson('blockstates/at_mine.json', {'variants': {'': {'model': 'modernarms:block/at_mine'}}})
    print('explosives generated')
