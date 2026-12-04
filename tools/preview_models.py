#!/usr/bin/env python3
"""Renders an orthographic side view of every gun model (with all attachments) into one sheet."""
import json, math, os, sys
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')
sys.path.insert(0, HERE)
import gen_models as gm

def corners(el):
    f, t = el['from'], el['to']
    pts = [[x, y, z] for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])]
    r = el.get('rotation')
    if r:
        a = math.radians(r['angle']); o = r['origin']; c, s = math.cos(a), math.sin(a)
        out = []
        for p in pts:
            x, y, z = p[0] - o[0], p[1] - o[1], p[2] - o[2]
            if r['axis'] == 'x':
                y, z = y * c - z * s, y * s + z * c
            elif r['axis'] == 'z':
                x, y = x * c - y * s, x * s + y * c
            out.append([x + o[0], y + o[1], z + o[2]])
        pts = out
    return pts

def hull(points):
    pts = sorted(set(points))
    if len(pts) < 3: return pts
    def cross(o, a, b): return (a[0]-o[0])*(b[1]-o[1]) - (a[1]-o[1])*(b[0]-o[0])
    lo, up = [], []
    for p in pts:
        while len(lo) >= 2 and cross(lo[-2], lo[-1], p) <= 0: lo.pop()
        lo.append(p)
    for p in reversed(pts):
        while len(up) >= 2 and cross(up[-2], up[-1], p) <= 0: up.pop()
        up.append(p)
    return lo[:-1] + up[:-1]

def mat_of(el):
    u = el['faces']['north']['uv']
    i = int(u[0] // 4) + int(u[1] // 4) * 4
    return gm.MATS[i]

def render(elements, scale=14, W=50 * 14, H=24 * 14):
    img = Image.new('RGB', (W, H), (205, 215, 225))
    d = ImageDraw.Draw(img)
    for el in sorted(elements, key=lambda e: -max(p[0] for p in corners(e))):
        # view from +X (right side): screen x = -model z, screen y = -model y
        pts = [(( 32 - p[2]) * scale, (26 - p[1]) * scale) for p in corners(el)]
        col = gm.MAT_COLORS[mat_of(el)]
        shade = 1.15 if max(p[0] for p in corners(el)) > 8.5 else 1.0
        col = tuple(min(255, int(c * shade + 18)) for c in col)
        d.polygon(hull([(round(x, 2), round(y, 2)) for x, y in pts]), fill=col, outline=(15, 15, 15))
    return img

tiles = []
for g in gm.GUNS:
    els = json.load(open(os.path.join(RES, 'models/item', g.id + '.json')))['elements']
    full = list(els)
    for att in ('acog', 'red_dot', 'suppressor', 'grip', 'extended_mag'):
        p = os.path.join(RES, 'models/item/attachment', f'{g.id}_{att}.json')
        if os.path.exists(p) and not (att == 'red_dot' and os.path.exists(os.path.join(RES, 'models/item/attachment', f'{g.id}_acog.json'))):
            full += json.load(open(p))['elements']
    a = render(els); b = render(full)
    ImageDraw.Draw(a).text((8, 6), g.id, fill=(0, 0, 0))
    ImageDraw.Draw(b).text((8, 6), g.id + ' + attachments', fill=(0, 0, 0))
    tiles.append((a, b))
W, H = tiles[0][0].size
sheet = Image.new('RGB', (W * 2, H * len(tiles)), (255, 255, 255))
for i, (a, b) in enumerate(tiles):
    sheet.paste(a, (0, i * H)); sheet.paste(b, (W, i * H))
out = sys.argv[1] if len(sys.argv) > 1 else 'preview.png'
sheet = sheet.resize((sheet.width // 2, sheet.height // 2), Image.LANCZOS)
sheet.save(out)
print(out)
