"""Logistics blocks: the ammunition crate (model, textures, blockstate, item model).

Run from anywhere: writes into src/main/resources/assets/modernarms."""
import json
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')

OLIVE, OLIVE_D, OLIVE_L = (92, 98, 56), (64, 68, 38), (116, 122, 76)
YELLOW, METAL, METAL_D = (206, 172, 52), (70, 72, 74), (42, 43, 45)


def jitter(rnd, col, j=6):
    return tuple(max(0, min(255, c + rnd.randint(-j, j))) for c in col[:3]) + (255,)


def save(name, img):
    path = os.path.join(RES, 'textures', 'block', name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def wjson(rel, obj):
    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)


def side_tex():
    """Long side: planks with seams, a yellow ammunition band and white stencilled marks."""
    rnd = random.Random(7)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            c = OLIVE_D if (y % 4 == 3 or x in (0, 15)) else OLIVE
            px[x, y] = jitter(rnd, c)
    for x in range(1, 15):
        px[x, 9] = jitter(rnd, YELLOW, 5)
        px[x, 10] = jitter(rnd, YELLOW, 5)
    # stencilled lot number: one faint line of short marks
    for x in (4, 5, 7, 9, 10, 11):
        px[x, 6] = jitter(rnd, (170, 168, 146), 4)
    return img


def top_tex():
    rnd = random.Random(8)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            frame = x in (0, 15) or y in (0, 15)
            c = OLIVE_D if frame else (OLIVE_L if y in (7, 8) else OLIVE)
            px[x, y] = jitter(rnd, c)
    return img


def end_tex():
    rnd = random.Random(9)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            c = OLIVE_D if (x in (0, 15) or y in (0, 15)) else OLIVE
            px[x, y] = jitter(rnd, c)
    return img


def metal_tex():
    rnd = random.Random(10)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = jitter(rnd, METAL if (x + y) % 5 else METAL_D, 5)
    return img


def box(f, t, tex, uv=None):
    faces = {}
    for d in ('north', 'south', 'east', 'west', 'up', 'down'):
        face = {'texture': tex}
        if uv is not None:
            face['uv'] = uv
        faces[d] = face
    return {'from': f, 'to': t, 'faces': faces}


def crate_model():
    body = {'from': [1, 0, 4], 'to': [15, 7.5, 12], 'faces': {
        'north': {'uv': [1, 4, 15, 11.5], 'texture': '#side'}, 'south': {'uv': [1, 4, 15, 11.5], 'texture': '#side'},
        'east': {'uv': [4, 4, 12, 11.5], 'texture': '#end'}, 'west': {'uv': [4, 4, 12, 11.5], 'texture': '#end'},
        'down': {'uv': [1, 4, 15, 12], 'texture': '#end'}}}
    lid = {'from': [0.8, 7.5, 3.8], 'to': [15.2, 9, 12.2], 'faces': {
        'north': {'uv': [1, 0, 15, 1.5], 'texture': '#top'}, 'south': {'uv': [1, 0, 15, 1.5], 'texture': '#top'},
        'east': {'uv': [4, 0, 12, 1.5], 'texture': '#top'}, 'west': {'uv': [4, 0, 12, 1.5], 'texture': '#top'},
        'up': {'uv': [1, 4, 15, 12], 'texture': '#top'}, 'down': {'uv': [1, 4, 15, 12], 'texture': '#top'}}}
    m = '#metal'
    parts = [body, lid,
             box([0.3, 4.6, 6.5], [1, 5.4, 9.5], m), box([15, 4.6, 6.5], [15.7, 5.4, 9.5], m),        # rope-handle bars
             box([0.4, 5.4, 6.5], [1, 6.2, 7.1], m), box([0.4, 5.4, 8.9], [1, 6.2, 9.5], m),
             box([15, 5.4, 6.5], [15.6, 6.2, 7.1], m), box([15, 5.4, 8.9], [15.6, 6.2, 9.5], m),
             box([7, 5.6, 3.5], [9, 8.2, 4], m),                                                       # latch
             box([2.5, 0.0, 3.8], [3.3, 7.5, 4.0], m), box([12.7, 0.0, 3.8], [13.5, 7.5, 4.0], m),   # corner straps
             box([2.5, 0.0, 12.0], [3.3, 7.5, 12.2], m), box([12.7, 0.0, 12.0], [13.5, 7.5, 12.2], m)]
    tex = {'side': 'modernarms:block/ammo_crate', 'top': 'modernarms:block/ammo_crate_top', 'end': 'modernarms:block/ammo_crate_end',
           'metal': 'modernarms:block/ammo_crate_metal', 'particle': 'modernarms:block/ammo_crate'}
    return {'parent': 'minecraft:block/block', 'textures': tex, 'elements': parts,
            'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, 1.5, 0], 'scale': [0.75, 0.75, 0.75]},
                        'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [0.3, 0.3, 0.3]},
                        'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.6, 0.6, 0.6]},
                        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.4, 0.4, 0.4]},
                        'firstperson_righthand': {'rotation': [0, 45, 0], 'translation': [0, 0, 0], 'scale': [0.4, 0.4, 0.4]},
                        'firstperson_lefthand': {'rotation': [0, 225, 0], 'translation': [0, 0, 0], 'scale': [0.4, 0.4, 0.4]}}}


def main():
    save('ammo_crate', side_tex())
    save('ammo_crate_top', top_tex())
    save('ammo_crate_end', end_tex())
    save('ammo_crate_metal', metal_tex())
    wjson('models/block/ammo_crate.json', crate_model())
    wjson('models/item/ammo_crate.json', {'parent': 'modernarms:block/ammo_crate'})
    wjson('blockstates/ammo_crate.json', {'variants': {f'facing={d}': {'model': 'modernarms:block/ammo_crate', 'y': r}
                                                       for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    print('logistics: ammo_crate')


if __name__ == '__main__':
    main()
