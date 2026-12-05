"""Gunsmith table: block textures, block model/blockstate, loot table, tag and the menu GUI texture."""
import json, os, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources')
A = os.path.join(ROOT, 'assets', 'modernarms')
D = os.path.join(ROOT, 'data')
rnd = random.Random(7)


def save(img, *p):
    path = os.path.join(*p)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def write(obj, *p):
    path = os.path.join(*p)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)


def jitter(c, a=6):
    return tuple(max(0, min(255, v + rnd.randint(-a, a))) for v in c[:3]) + (255,)


# ------------------------------------------------------------------ block textures (16x16)
WOOD = (122, 86, 52); WOOD_D = (88, 60, 36); WOOD_L = (150, 110, 70)
BODY = (70, 52, 36); BODY_D = (48, 35, 24)
STEEL = (120, 124, 130); STEEL_D = (70, 72, 78); STEEL_L = (170, 174, 180)
MAT = (46, 74, 58); MAT_D = (34, 56, 44); MAT_L = (70, 102, 82)


def wood_px(x, y, base=WOOD):
    c = base
    if (y * 7 + x // 5) % 5 == 0:
        c = WOOD_D if base == WOOD else BODY_D
    return jitter(c, 7)


def top():
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            edge = x in (0, 15) or y in (0, 15)
            im.putpixel((x, y), wood_px(x, y) if edge else jitter(MAT, 4))
    d = ImageDraw.Draw(im)
    # grid on the work mat
    for i in (4, 8, 12):
        for j in range(1, 15):
            if (i + j) % 2 == 0:
                im.putpixel((i, j), jitter(MAT_L, 3)); im.putpixel((j, i), jitter(MAT_L, 3))
    # a stripped rifle receiver + barrel lying on the mat
    for x in range(2, 14):
        im.putpixel((x, 6), jitter(STEEL_D, 4))
    for x in range(3, 9):
        im.putpixel((x, 7), jitter((40, 40, 44), 4)); im.putpixel((x, 5), jitter(STEEL, 4))
    im.putpixel((8, 8), jitter((40, 40, 44))); im.putpixel((8, 9), jitter((40, 40, 44)))
    # magazine + screwdriver
    for y in range(10, 14):
        im.putpixel((11, y), jitter((52, 52, 56))); im.putpixel((12, y), jitter((60, 60, 64)))
    for x in range(2, 7):
        im.putpixel((x, 12), jitter(STEEL_L, 4))
    im.putpixel((7, 12), (180, 40, 30, 255)); im.putpixel((8, 12), (160, 32, 24, 255))
    return im


def side(front=False):
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            if y < 4:
                c = wood_px(x, y, WOOD)
                if y == 3: c = jitter(WOOD_D, 4)
                if y == 0: c = jitter(WOOD_L, 4)
            else:
                c = jitter(BODY, 6)
                if x in (1, 14) or y == 15: c = jitter(BODY_D, 4)
            im.putpixel((x, y), c)
    if front:
        # two drawers with steel handles
        for y0 in (5, 10):
            for x in range(2, 14):
                for y in range(y0, y0 + 4):
                    edge = x in (2, 13) or y in (y0, y0 + 3)
                    im.putpixel((x, y), jitter(BODY_D if edge else (92, 68, 46), 4))
            for x in range(6, 10):
                im.putpixel((x, y0 + 1), jitter(STEEL_L, 3)); im.putpixel((x, y0 + 2), jitter(STEEL_D, 3))
    else:
        # pegboard with hanging tools
        for y in range(5, 14, 2):
            for x in range(3, 13, 2):
                im.putpixel((x, y), jitter(BODY_D, 3))
        for y in range(5, 11):
            im.putpixel((4, y), jitter(STEEL, 4))       # cleaning rod
        for y in range(6, 9):
            im.putpixel((8, y), jitter(STEEL_L, 3))     # wrench
        im.putpixel((7, 6), jitter(STEEL_L)); im.putpixel((9, 6), jitter(STEEL_L))
        for y in range(8, 13):
            im.putpixel((11, y), jitter((150, 40, 30), 6))  # hammer handle
        im.putpixel((10, 8), jitter(STEEL_D)); im.putpixel((12, 8), jitter(STEEL_D))
    return im


def bottom():
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), wood_px(x, y, BODY))
    return im


def vise():
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            c = STEEL if (x + y) % 5 else STEEL_D
            if y < 2: c = STEEL_L
            im.putpixel((x, y), jitter(c, 5))
    return im


TB = os.path.join(A, 'textures', 'block')
save(top(), TB, 'gunsmith_table_top.png')
save(side(False), TB, 'gunsmith_table_side.png')
save(side(True), TB, 'gunsmith_table_front.png')
save(bottom(), TB, 'gunsmith_table_bottom.png')
save(vise(), TB, 'gunsmith_table_vise.png')


def face(uv, tex, cull=None):
    f = {'uv': uv, 'texture': tex}
    if cull: f['cullface'] = cull
    return f


model = {
    'parent': 'minecraft:block/block',
    'textures': {'particle': 'modernarms:block/gunsmith_table_side', 'top': 'modernarms:block/gunsmith_table_top',
                 'side': 'modernarms:block/gunsmith_table_side', 'front': 'modernarms:block/gunsmith_table_front',
                 'bottom': 'modernarms:block/gunsmith_table_bottom', 'vise': 'modernarms:block/gunsmith_table_vise'},
    'elements': [
        {'from': [0, 12, 0], 'to': [16, 16, 16], 'faces': {
            'up': face([0, 0, 16, 16], '#top', 'up'), 'down': face([0, 0, 16, 16], '#bottom'),
            'north': face([0, 0, 16, 4], '#front', 'north'), 'south': face([0, 0, 16, 4], '#side', 'south'),
            'east': face([0, 0, 16, 4], '#side', 'east'), 'west': face([0, 0, 16, 4], '#side', 'west')}},
        {'from': [1, 0, 1], 'to': [15, 12, 15], 'faces': {
            'down': face([1, 1, 15, 15], '#bottom', 'down'),
            'north': face([1, 4, 15, 16], '#front'), 'south': face([1, 4, 15, 16], '#side'),
            'east': face([1, 4, 15, 16], '#side'), 'west': face([1, 4, 15, 16], '#side')}},
        # bench vise on the back right corner
        {'from': [11, 16, 10], 'to': [15, 18, 14], 'faces': {d: face([0, 0, 4, 2] if d not in ('up', 'down') else [0, 0, 4, 4], '#vise')
                                                            for d in ('north', 'south', 'east', 'west', 'up', 'down')}},
        {'from': [12, 18, 10], 'to': [14, 20, 14], 'faces': {d: face([0, 2, 2, 4] if d not in ('up', 'down') else [0, 0, 2, 4], '#vise')
                                                            for d in ('north', 'south', 'east', 'west', 'up', 'down')}},
        {'from': [10, 18.5, 11.5], 'to': [16, 19.5, 12.5], 'faces': {d: face([0, 0, 6, 1] if d not in ('east', 'west') else [0, 0, 1, 1], '#vise')
                                                                    for d in ('north', 'south', 'east', 'west', 'up', 'down')}},
    ],
}
write(model, A, 'models', 'block', 'gunsmith_table.json')
write({'parent': 'modernarms:block/gunsmith_table'}, A, 'models', 'item', 'gunsmith_table.json')
write({'variants': {f'facing={f}': ({'model': 'modernarms:block/gunsmith_table', 'y': r} if r else {'model': 'modernarms:block/gunsmith_table'})
                    for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}},
      A, 'blockstates', 'gunsmith_table.json')
write({'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'modernarms:gunsmith_table'}],
                                             'conditions': [{'condition': 'minecraft:survives_explosion'}]}]},
      D, 'modernarms', 'loot_table', 'blocks', 'gunsmith_table.json')
write({'replace': False, 'values': ['modernarms:gunsmith_table', 'modernarms:supply_crate']}, D, 'minecraft', 'tags', 'block', 'mineable', 'axe.json')

# ------------------------------------------------------------------ GUI (256x256)
W, H = 256, 196
BG = (198, 198, 198, 255); HI = (255, 255, 255, 255); SH = (85, 85, 85, 255); BL = (0, 0, 0, 255)
SLOT = (139, 139, 139, 255); SLOT_D = (55, 55, 55, 255)
gui = Image.new('RGBA', (256, 256), (0, 0, 0, 0))
g = ImageDraw.Draw(gui)


def panel(x0, y0, x1, y1):
    g.rectangle([x0 + 1, y0 + 1, x1 - 1, y1 - 1], fill=BG)
    g.line([x0 + 2, y0, x1 - 3, y0], fill=BL); g.line([x0 + 2, y1, x1 - 2, y1], fill=BL)
    g.line([x0, y0 + 2, x0, y1 - 3], fill=BL); g.line([x1, y0 + 2, x1, y1 - 2], fill=BL)
    for p in ((x0 + 1, y0 + 1), (x1 - 2, y0 + 1), (x0 + 1, y1 - 2), (x1 - 1, y1 - 1), (x1 - 1, y1 - 2), (x1 - 2, y1 - 1)):
        gui.putpixel(p, BL)
    g.rectangle([x0 + 1, y0 + 1, x1 - 3, y0 + 2], fill=HI); g.rectangle([x0 + 1, y0 + 1, x0 + 2, y1 - 3], fill=HI)
    g.rectangle([x0 + 3, y1 - 2, x1 - 1, y1 - 1], fill=SH); g.rectangle([x1 - 2, y0 + 3, x1 - 1, y1 - 1], fill=SH)
    gui.putpixel((x0 + 1, y0 + 1), BL)
    gui.putpixel((x1 - 2, y0 + 2), BG); gui.putpixel((x0 + 2, y1 - 2), BG)


def slot(x, y, w=18, h=18, inner=SLOT):
    g.rectangle([x, y, x + w - 1, y + h - 1], fill=inner)
    g.line([x, y, x + w - 2, y], fill=SLOT_D); g.line([x, y, x, y + h - 2], fill=SLOT_D)
    g.line([x + 1, y + h - 1, x + w - 1, y + h - 1], fill=HI); g.line([x + w - 1, y + 1, x + w - 1, y + h - 1], fill=HI)


def inset(x0, y0, x1, y1, fill):
    g.rectangle([x0, y0, x1, y1], fill=fill)
    g.line([x0, y0, x1 - 1, y0], fill=SLOT_D); g.line([x0, y0, x0, y1 - 1], fill=SLOT_D)
    g.line([x0 + 1, y1, x1, y1], fill=HI); g.line([x1, y0 + 1, x1, y1], fill=HI)


panel(0, 0, W - 1, H - 1)
GUN = (40, 42)
ATT = [(40, 18), (88, 42), (64, 66), (40, 66), (64, 18)]
LINE = (150, 150, 150, 255)
# schematic connectors from the gun to each attachment position
for ax, ay in ATT:
    cx, cy = GUN[0] + 8, GUN[1] + 8
    tx, ty = ax + 8, ay + 8
    g.line([cx, cy, tx, cy], fill=LINE, width=2)
    g.line([tx, cy, tx, ty], fill=LINE, width=2)
# big gun slot frame
slot(GUN[0] - 5, GUN[1] - 5, 26, 26)
inset(110, 6, 248, 100, (184, 184, 184, 255))
for r in range(3):
    for c in range(9):
        slot(48 + c * 18 - 1, 114 + r * 18 - 1)
for c in range(9):
    slot(48 + c * 18 - 1, 172 - 1)

# sprites: active slot frame (0,200), unavailable slot (18,200)
slot(0, 200)
slot(18, 200, inner=(98, 98, 98, 255))
for i in range(3, 15):
    gui.putpixel((18 + i, 200 + i), (70, 70, 70, 255)); gui.putpixel((18 + 17 - i, 200 + i), (70, 70, 70, 255))

# ghost icons at v=220: optic, muzzle, underbarrel, magazine, side, gun
GH = (110, 110, 110, 255); GL = (124, 124, 124, 255)
ic = Image.new('RGBA', (96, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(ic)
# optic: scope tube with rings
d.rectangle([2, 5, 13, 8], fill=GH); d.rectangle([0, 4, 3, 9], fill=GH); d.rectangle([11, 3, 15, 10], fill=GH)
d.rectangle([5, 9, 6, 12], fill=GL); d.rectangle([9, 9, 10, 12], fill=GL); d.rectangle([3, 12, 12, 13], fill=GL)
# muzzle: suppressor
o = 16
d.rectangle([o + 1, 6, o + 4, 9], fill=GL); d.rectangle([o + 4, 4, o + 15, 11], fill=GH)
for x in (7, 10, 13): d.line([o + x, 4, o + x, 11], fill=GL)
# underbarrel: vertical grip under a rail
o = 32
d.rectangle([o + 1, 2, o + 14, 4], fill=GL); d.polygon([(o + 5, 5), (o + 10, 5), (o + 11, 14), (o + 6, 14)], fill=GH)
# magazine: curved
o = 48
d.polygon([(o + 5, 1), (o + 10, 1), (o + 12, 14), (o + 7, 15)], fill=GH); d.line([o + 6, 4, o + 10, 4], fill=GL)
# side: flashlight
o = 64
d.rectangle([o + 2, 6, o + 10, 10], fill=GH); d.rectangle([o + 10, 4, o + 14, 12], fill=GH); d.rectangle([o + 4, 3, o + 8, 5], fill=GL)
# gun: rifle silhouette
o = 80
d.rectangle([o + 0, 5, o + 4, 9], fill=GH); d.rectangle([o + 4, 5, o + 11, 8], fill=GH); d.rectangle([o + 11, 6, o + 15, 7], fill=GH)
d.polygon([(o + 7, 8), (o + 9, 8), (o + 10, 13), (o + 8, 13)], fill=GH); d.rectangle([o + 4, 8, o + 5, 11], fill=GH)
d.rectangle([o + 6, 3, o + 8, 4], fill=GL)
gui.alpha_composite(ic, (0, 220))
save(gui, A, 'textures', 'gui', 'gunsmith.png')
print('gunsmith assets generated')
