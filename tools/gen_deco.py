#!/usr/bin/env python3
"""Furniture for the base: textures, block models, blockstates and item models.

camo net, antenna, field cot, folding chair, map table, radio desk, pictogram sign (8 pictograms), oil drum
(olive, red, blue), locker, stack of ammunition boxes."""
import math
import os
import random
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

MOD = 'modernarms'
FACINGS = (('north', 0), ('east', 90), ('south', 180), ('west', 270))


def jit(rnd, c, j=6):
    d = rnd.randint(-j, j)
    return tuple(max(0, min(255, v + d)) for v in c[:3]) + ((c[3],) if len(c) > 3 else (255,))


def flat(c, seed=1, j=6, size=16):
    rnd = random.Random(seed)
    img = Image.new('RGBA', (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            px[x, y] = jit(rnd, c, j)
    return img


def tex(name, img):
    gi.save_block_tex(name, img)
    return f'{MOD}:block/{name}'


def el(fr, to, faces, rot=None, shade=True):
    """faces: dict face -> texture ref (or one ref for all six)."""
    if isinstance(faces, str):
        faces = {f: faces for f in ('north', 'south', 'east', 'west', 'up', 'down')}
    e = {'from': fr, 'to': to, 'faces': {}}
    for f, t in faces.items():
        if t is None:
            continue
        e['faces'][f] = {'texture': t}
    if rot:
        e['rotation'] = rot
    if not shade:
        e['shade'] = False
    return e


def model(name, textures, elements, cutout=False, parent='minecraft:block/block'):
    m = {'parent': parent, 'textures': textures, 'elements': elements}
    if cutout:
        m['render_type'] = 'minecraft:cutout'
    gi.wjson(f'models/block/{name}.json', m)


def facing_states(name, extra=None):
    """Blockstate: facing turns the model; extra = (property, values, model name for a value)."""
    variants = {}
    for f, y in FACINGS:
        if extra:
            prop, values, mname = extra
            for v in values:
                m = {'model': f'{MOD}:block/{mname(v)}'}
                if y:
                    m['y'] = y
                variants[f'facing={f},{prop}={v}'] = m
        else:
            m = {'model': f'{MOD}:block/{name}'}
            if y:
                m['y'] = y
            variants[f'facing={f}'] = m
    gi.wjson(f'blockstates/{name}.json', {'variants': variants})


def item(name, model_name=None):
    gi.wjson(f'models/item/{name}.json', {'parent': f'{MOD}:block/{model_name or name}'})


# ------------------------------------------------------------------ textures

OLIVE, DARK, STEEL, CANVAS, WOOD = (92, 102, 64), (46, 50, 36), (128, 132, 136), (120, 116, 84), (122, 92, 58)


def camo_net():
    rnd = random.Random(4)
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    cols = [(62, 82, 40), (88, 104, 52), (104, 88, 56), (52, 64, 34)]
    for y in range(16):
        for x in range(16):
            if (x + y) % 4 == 0 or (x - y) % 4 == 0:
                px[x, y] = (40, 44, 30, 255)                      # the net's cords
            elif rnd.random() < 0.62:
                px[x, y] = jit(rnd, rnd.choice(cols), 8)         # the cloth strips
    return img


def map_top():
    """A map with contour lines, a road, a river, unit symbols."""
    rnd = random.Random(9)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            h = math.sin(x * 0.6) + math.cos(y * 0.5) + math.sin((x + y) * 0.3)
            c = (214, 204, 162) if int(h * 2) % 2 else (200, 192, 150)
            px[x, y] = jit(rnd, c, 4)
    for x in range(16):
        px[x, 9 + int(math.sin(x * 0.5) * 2)] = (70, 120, 190, 255)      # river
    for y in range(16):
        px[5, y] = (110, 90, 70, 255)                                     # road
    for (x, y, c) in ((3, 3, (40, 80, 200)), (11, 4, (200, 40, 40)), (12, 12, (200, 40, 40)), (8, 13, (40, 80, 200))):
        px[x, y] = c + (255,)
        px[x + 1, y] = c + (255,)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (90, 70, 46, 255)
    return img


def radio_front():
    img = flat((70, 76, 56), 7, 4)
    d = ImageDraw.Draw(img)
    d.rectangle([2, 3, 9, 7], fill=(30, 34, 28))               # dial
    d.line([3, 5, 8, 5], fill=(150, 200, 120))
    for x in (11, 13):
        d.ellipse([x - 1, 3, x + 1, 5], fill=(24, 24, 24))      # knobs
    for x in range(2, 14, 2):
        d.line([x, 10, x, 13], fill=(36, 40, 30))               # speaker grille
    return img


def locker_front():
    img = flat((84, 96, 62), 11, 4)
    px = img.load()
    for y in range(16):
        px[7, y] = px[8, y] = (52, 60, 40, 255)                   # between the two doors
    for x in list(range(2, 6)) + list(range(10, 14)):
        for y in (2, 3, 5):
            px[x, y] = (40, 46, 32, 255)                          # vents
    for y in (8, 9):
        px[6, y] = px[9, y] = (200, 200, 200, 255)                # handles
    return img


def ammo_box_side():
    img = flat(OLIVE, 13, 5)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 1], fill=(60, 68, 44))
    # stencilled marking: a little bullet and a bar
    d.rectangle([3, 6, 4, 10], fill=(225, 210, 120))
    d.point([(3, 5), (4, 5)], fill=(225, 210, 120))
    d.line([7, 8, 12, 8], fill=(225, 210, 120))
    d.rectangle([6, 12, 9, 13], fill=(30, 30, 30))                # latch
    return img


def drum(c, seed):
    img = flat(c, seed, 5)
    px = img.load()
    for x in range(16):
        for y in (2, 3, 12, 13):
            r, g, b, a = px[x, y]
            px[x, y] = (max(0, r - 30), max(0, g - 30), max(0, b - 30), 255)   # the rolling hoops
    return img


def drum_top(c, seed):
    img = flat(tuple(max(0, v - 15) for v in c), seed, 4)
    d = ImageDraw.Draw(img)
    d.ellipse([10, 3, 12, 5], fill=(30, 30, 30))                 # bung
    d.ellipse([1, 1, 14, 14], outline=tuple(max(0, v - 40) for v in c))
    return img


PICTOGRAMS = ['ammo', 'fuel', 'first_aid', 'danger', 'no_smoking', 'helipad', 'assembly', 'parking']


def pictogram(kind):
    """Square sign: coloured field, white or black symbol."""
    bg = {'ammo': (60, 90, 50), 'fuel': (200, 150, 20), 'first_aid': (235, 235, 235), 'danger': (230, 190, 20),
          'no_smoking': (235, 235, 235), 'helipad': (40, 90, 50), 'assembly': (30, 140, 70), 'parking': (30, 70, 160)}[kind]
    img = Image.new('RGBA', (16, 16), bg + (255,))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(30, 30, 30))
    W, K, R = (250, 250, 250), (25, 25, 25), (200, 30, 30)
    if kind == 'ammo':
        for x in (4, 7, 10):
            d.rectangle([x, 6, x + 1, 12], fill=(230, 190, 80))
            d.rectangle([x, 4, x + 1, 5], fill=(200, 120, 60))
    elif kind == 'fuel':
        d.rectangle([4, 5, 11, 13], fill=K)
        d.rectangle([9, 3, 11, 4], fill=K)
        d.line([5, 6, 10, 12], fill=bg)
    elif kind == 'first_aid':
        d.rectangle([6, 3, 9, 12], fill=R)
        d.rectangle([3, 6, 12, 9], fill=R)
    elif kind == 'danger':
        d.polygon([(8, 2), (14, 13), (1, 13)], outline=K)
        d.line([8, 6, 8, 10], fill=K)
        d.point((8, 12), fill=K)
    elif kind == 'no_smoking':
        d.rectangle([3, 7, 12, 8], fill=K)
        d.ellipse([1, 1, 14, 14], outline=R)
        d.line([3, 3, 12, 12], fill=R)
    elif kind == 'helipad':
        d.ellipse([1, 1, 14, 14], outline=W)
        d.line([5, 4, 5, 11], fill=W)
        d.line([10, 4, 10, 11], fill=W)
        d.line([5, 8, 10, 8], fill=W)
    elif kind == 'assembly':
        for (x, y) in ((7, 7), (3, 3), (12, 3), (3, 12), (12, 12)):
            d.rectangle([x - 1, y - 1, x + 1, y + 1], fill=W)
        d.line([4, 4, 6, 6], fill=W)
        d.line([11, 4, 9, 6], fill=W)
    elif kind == 'parking':
        d.line([5, 3, 5, 12], fill=W)
        d.line([5, 3, 9, 3], fill=W)
        d.line([5, 8, 9, 8], fill=W)
        d.line([10, 4, 10, 7], fill=W)
    return img


# ------------------------------------------------------------------ models

def build():
    steel, olive, dark, canvas, wood = (tex('deco_steel', flat(STEEL, 2, 5)), tex('deco_olive', flat(OLIVE, 3, 5)),
                                        tex('deco_dark', flat(DARK, 5, 4)), tex('deco_canvas', flat(CANVAS, 6, 6)),
                                        tex('deco_wood', flat(WOOD, 8, 8)))
    # camouflage net: a sheet under the top of the block, both sides
    net = tex('camo_netting', camo_net())
    model('camo_netting', {'particle': net, 'n': net}, [el([0, 15, 0], [16, 15.5, 16], {'up': '#n', 'down': '#n'}, shade=False)], cutout=True)
    facing_states('camo_netting')
    item('camo_netting')
    # antenna: a pole with two crossbars and a little tip
    model('antenna', {'particle': steel, 's': steel, 'd': dark}, [
        el([7, 0, 7], [9, 16, 9], '#s'), el([3, 9, 7.5], [13, 9.6, 8.5], '#d'), el([4.5, 13, 7.5], [11.5, 13.6, 8.5], '#d'),
        el([7.5, 4, 3], [8.5, 4.6, 13], '#d')])
    facing_states('antenna')
    item('antenna')
    # field cot: steel frame and legs, canvas on top
    model('field_cot', {'particle': canvas, 'c': canvas, 'f': dark}, [
        el([1, 5, 0], [15, 6.5, 16], '#c'), el([1, 4, 0], [2, 6.5, 16], '#f'), el([14, 4, 0], [15, 6.5, 16], '#f'),
        el([1, 0, 1], [2, 4, 2], '#f'), el([14, 0, 1], [15, 4, 2], '#f'), el([1, 0, 14], [2, 4, 15], '#f'),
        el([14, 0, 14], [15, 4, 15], '#f'), el([3, 6.5, 12], [13, 8, 15], tex('deco_pillow', flat((150, 146, 110), 12, 5)))])
    facing_states('field_cot')
    item('field_cot')
    # folding chair: crossed legs, seat, backrest at the back (south for a chair facing north)
    model('folding_chair', {'particle': olive, 'o': olive, 'f': dark}, [
        el([3, 7, 3], [13, 8, 12], '#o'), el([3, 8, 11], [13, 15, 12], '#o'),
        el([3, 0, 3], [4, 7, 4], '#f'), el([12, 0, 3], [13, 7, 4], '#f'), el([3, 0, 11], [4, 15, 12], '#f'), el([12, 0, 11], [13, 15, 12], '#f'),
        el([4, 3, 3.5], [12, 4, 4], '#f')], cutout=True)
    facing_states('folding_chair')
    item('folding_chair')
    # map table: the map spread on a plank top, four legs
    mp = tex('map_table_top', map_top())
    model('map_table', {'particle': wood, 'w': wood, 'm': mp}, [
        el([0, 13, 0], [16, 15, 16], {'up': '#m', 'down': '#w', 'north': '#w', 'south': '#w', 'east': '#w', 'west': '#w'}),
        el([1, 0, 1], [3, 13, 3], '#w'), el([13, 0, 1], [15, 13, 3], '#w'), el([1, 0, 13], [3, 13, 15], '#w'), el([13, 0, 13], [15, 13, 15], '#w')])
    facing_states('map_table')
    item('map_table')
    # radio desk: a desk, a field radio on it with a handset
    rf = tex('radio_front', radio_front())
    model('radio_desk', {'particle': wood, 'w': wood, 'r': rf, 'g': tex('deco_radio', flat((70, 76, 56), 7, 4)), 'f': dark}, [
        el([0, 9, 0], [16, 10.5, 16], '#w'), el([1, 0, 1], [3, 9, 3], '#w'), el([13, 0, 1], [15, 9, 3], '#w'),
        el([1, 0, 13], [3, 9, 15], '#w'), el([13, 0, 13], [15, 9, 15], '#w'),
        el([3, 10.5, 5], [13, 16, 11], {'north': '#r', 'south': '#g', 'east': '#g', 'west': '#g', 'up': '#g', 'down': '#g'}),
        el([10.5, 16, 7], [11, 21, 7.5], '#f'), el([13.5, 10.5, 6], [15, 12, 9], '#f')])
    facing_states('radio_desk')
    item('radio_desk')
    # pictogram sign: a plate on the wall behind it
    for i, k in enumerate(PICTOGRAMS):
        p = tex(f'pictogram_{k}', pictogram(k))
        model(f'pictogram_sign_{i}', {'particle': p, 'p': p, 'b': steel}, [
            el([1, 1, 15], [15, 15, 16], {'north': '#p', 'south': '#b', 'east': '#b', 'west': '#b', 'up': '#b', 'down': '#b'})])
    facing_states('pictogram_sign', ('variant', range(8), lambda v: f'pictogram_sign_{v}'))
    item('pictogram_sign', 'pictogram_sign_0')
    # oil drums
    for i, c in enumerate([(84, 96, 58), (170, 40, 34), (40, 70, 140)]):
        side, top = tex(f'oil_drum_{i}', drum(c, 20 + i)), tex(f'oil_drum_top_{i}', drum_top(c, 30 + i))
        model(f'oil_drum_{i}', {'particle': side, 's': side, 't': top}, [
            el([3, 0, 2], [13, 15, 14], {'north': '#s', 'south': '#s', 'east': '#s', 'west': '#s', 'up': '#t', 'down': '#t'}),
            el([2, 0, 3], [14, 15, 13], {'north': '#s', 'south': '#s', 'east': '#s', 'west': '#s', 'up': '#t', 'down': '#t'})])
    facing_states('oil_drum', ('variant', range(3), lambda v: f'oil_drum_{v}'))
    item('oil_drum', 'oil_drum_0')
    # locker: steel cabinet, doors to the front
    lf = tex('locker_front', locker_front())
    model('locker', {'particle': olive, 'o': olive, 'f': lf}, [
        el([1, 0, 3], [15, 16, 16], {'north': '#f', 'south': '#o', 'east': '#o', 'west': '#o', 'up': '#o', 'down': '#o'})])
    facing_states('locker')
    item('locker')
    # stack of ammunition boxes: two below, one across on top
    bs = tex('ammo_box_side', ammo_box_side())
    model('ammo_boxes', {'particle': olive, 'o': olive, 's': bs}, [
        el([1, 0, 1], [8, 6, 15], {'north': '#s', 'south': '#s', 'east': '#o', 'west': '#o', 'up': '#o', 'down': '#o'}),
        el([8.5, 0, 1], [15, 6, 15], {'north': '#s', 'south': '#s', 'east': '#o', 'west': '#o', 'up': '#o', 'down': '#o'}),
        el([2, 6, 3], [14, 12, 13], {'north': '#s', 'south': '#s', 'east': '#o', 'west': '#o', 'up': '#o', 'down': '#o'}),
        el([7, 12, 7], [9, 13.5, 9], '#o')])
    facing_states('ammo_boxes')
    item('ammo_boxes')


def vault_door():
    """Heavy steel with rivets and a locking wheel in the middle."""
    img = flat((96, 100, 104), 41, 5)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(60, 62, 66))
    for (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13), (8, 2), (8, 13), (2, 8), (13, 8)):
        d.point((x, y), fill=(160, 164, 168))
    d.ellipse([4, 4, 11, 11], outline=(170, 40, 30))
    d.line([7, 4, 7, 11], fill=(170, 40, 30))
    d.line([4, 7, 11, 7], fill=(170, 40, 30))
    d.rectangle([6, 6, 8, 8], fill=(60, 62, 66))
    return img


def lamp_glass(lit):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 5, 10, 15) or y in (0, 15):
                px[x, y] = (50, 52, 48, 255)                         # the cage
            else:
                px[x, y] = (255, 236, 170, 255) if lit else (88, 86, 76, 255)
    return img


def generator_side(lit):
    img = flat((120, 110, 50), 51, 6)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=(70, 64, 30))
    for x in range(2, 14, 2):
        d.line([x, 3, x, 8], fill=(60, 56, 28))                    # cooling fins
    d.rectangle([3, 10, 12, 13], fill=(40, 40, 40))
    d.rectangle([4, 11, 5, 12], fill=(80, 220, 80) if lit else (60, 40, 40))   # running light
    d.rectangle([7, 11, 11, 12], fill=(200, 200, 190))
    return img


ITEM_ICONS = {
    'keycard': ([
        "................",
        "................",
        "................",
        "..WWWWWWWWWWWW..",
        "..WRRRRRRRRRRW..",
        "..WRRRRRRRRRRW..",
        "..WGGGGWWWWWWW..",
        "..WGYYGWKKKKWW..",
        "..WGYYGWWWWWWW..",
        "..WGGGGWKKKWWW..",
        "..WWWWWWWWWWWW..",
        "..WKKKKKKKKKKW..",
        "..WWWWWWWWWWWW..",
        "................",
        "................",
        "................"], {'W': (230, 230, 226), 'R': (180, 40, 34), 'G': (160, 130, 40), 'Y': (230, 200, 80), 'K': (60, 60, 64)}),
    'intel_file': ([
        "................",
        "..BBBBB.........",
        ".BBBBBBBBBBBBB..",
        ".BYYYYYYYYYYYB..",
        ".BYYYYYYYYYYYB..",
        ".BYYRRRRRRYYYB..",
        ".BYYRWWWWRYYYB..",
        ".BYYRRRRRRYYYB..",
        ".BYYYYYYYYYYYB..",
        ".BYKKKKKKKKYYB..",
        ".BYYYYYYYYYYYB..",
        ".BYKKKKKKYYYYB..",
        ".BYYYYYYYYYYYB..",
        ".BBBBBBBBBBBBB..",
        "................",
        "................"], {'B': (120, 96, 50), 'Y': (214, 186, 120), 'R': (190, 30, 30), 'W': (240, 230, 220), 'K': (70, 60, 50)}),
}


def ruins():
    vd = tex('vault_door', vault_door())
    gi.wjson('models/block/vault_door.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': vd}})
    gi.wjson('blockstates/vault_door.json', {'variants': {'': {'model': f'{MOD}:block/vault_door'}}})
    item('vault_door')
    cage = tex('deco_dark', flat(DARK, 5, 4))
    for lit in (False, True):
        g = tex('facility_lamp_' + ('on' if lit else 'off'), lamp_glass(lit))
        model('facility_lamp_' + ('on' if lit else 'off'), {'particle': g, 'g': g, 'c': cage}, [
            el([5, 15, 5], [11, 16, 11], '#c'), el([7, 12, 7], [9, 15, 9], '#c'),
            el([4.5, 8, 4.5], [11.5, 12, 11.5], {'north': '#g', 'south': '#g', 'east': '#g', 'west': '#g', 'down': '#g', 'up': '#c'}, shade=not lit)],
              cutout=True)
    gi.wjson('blockstates/facility_lamp.json', {'variants': {f'lit={l}': {'model': f'{MOD}:block/facility_lamp_{"on" if l == "true" else "off"}'}
                                                             for l in ('false', 'true')}})
    item('facility_lamp', 'facility_lamp_on')
    top = tex('generator_top', flat((100, 92, 44), 52, 5))
    for lit in (False, True):
        sd = tex('emergency_generator_' + ('on' if lit else 'off'), generator_side(lit))
        model('emergency_generator_' + ('on' if lit else 'off'), {'particle': top, 's': sd, 't': top, 'd': cage}, [
            el([1, 0, 2], [15, 2, 14], '#d'),
            el([2, 2, 3], [14, 12, 13], {'north': '#s', 'south': '#s', 'east': '#t', 'west': '#t', 'up': '#t', 'down': '#t'}),
            el([10, 12, 5], [12, 15, 7], '#d')])
    facing_states('emergency_generator', ('lit', ('false', 'true'), lambda v: 'emergency_generator_' + ('on' if v == 'true' else 'off')))
    item('emergency_generator', 'emergency_generator_off')
    for name, (rows, pal) in ITEM_ICONS.items():
        gi.save_tex(name, gi.icon(rows, pal))


if __name__ == '__main__':
    build()
    ruins()
    print('deco generated')
