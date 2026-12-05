#!/usr/bin/env python3
"""Right-side orthographic view of each gun with its baked texture (checks the per-gun textures)."""
import json, math, os, sys
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')
sys.path.insert(0, HERE)
from preview_models import corners, hull  # noqa: E402

def rot(el, p):
    r = el.get('rotation')
    if not r: return p
    a = math.radians(r['angle']); o = r['origin']; c, s = math.cos(a), math.sin(a)
    x, y, z = p[0] - o[0], p[1] - o[1], p[2] - o[2]
    if r['axis'] == 'x': y, z = y * c - z * s, y * s + z * c
    elif r['axis'] == 'z': x, y = x * c - y * s, x * s + y * c
    return [x + o[0], y + o[1], z + o[2]]

def render(elements, tex, scale=24):
    W, H = 50 * scale, 24 * scale
    img = Image.new('RGBA', (W, H), (205, 215, 225, 255))
    tw, th = tex.size
    scr = lambda p: ((32 - p[2]) * scale, (26 - p[1]) * scale)
    for el in sorted(elements, key=lambda e: max(p[0] for p in corners(e))):
        f, t = el['from'], el['to']
        u0, v0, u1, v1 = el['faces']['east']['uv']
        crop = tex.crop((int(round(u0 / 16 * tw)), int(round(v0 / 16 * th)), max(int(round(u0 / 16 * tw)) + 1, int(round(u1 / 16 * tw))), max(int(round(v0 / 16 * th)) + 1, int(round(v1 / 16 * th)))))
        if el.get('rotation', {}).get('axis') == 'z':
            col = crop.resize((1, 1), Image.BOX).getpixel((0, 0))
            ImageDraw.Draw(img).polygon(hull([tuple(round(c, 2) for c in scr(p)) for p in corners(el)]), fill=col)
            continue
        q = [scr(rot(el, p)) for p in ([t[0], t[1], t[2]], [t[0], f[1], t[2]], [t[0], f[1], f[2]], [t[0], t[1], f[2]])]
        xs = [a for a, _ in q]; ys = [b for _, b in q]
        bx0, by0, bx1, by1 = int(min(xs)), int(min(ys)), int(math.ceil(max(xs))) + 1, int(math.ceil(max(ys))) + 1
        bw, bh = bx1 - bx0, by1 - by0
        # inverse map: QUAD expects source quad for the destination box -> use perspective-free affine solve
        src_w, src_h = crop.size
        big = crop.resize((src_w * 8, src_h * 8), Image.NEAREST)
        # destination quad corners relative to box; build mapping with Image.transform(QUAD) on a canvas
        canvas = Image.new('RGBA', (bw, bh), (0, 0, 0, 0))
        # forward affine from (u,v) in big image to screen: tl=q0, bl=q1, tr=q3
        (ax, ay), (bxp, byp), (cx, cy) = q[0], q[1], q[3]
        # screen = q0 + (u/BW)*(q3-q0) + (v/BH)*(q1-q0); invert
        BW, BH = big.size
        m00, m01 = (cx - ax) / BW, (bxp - ax) / BH
        m10, m11 = (cy - ay) / BW, (byp - ay) / BH
        det = m00 * m11 - m01 * m10
        if abs(det) < 1e-9: continue
        i00, i01, i10, i11 = m11 / det, -m01 / det, -m10 / det, m00 / det
        ox, oy = ax - bx0, ay - by0
        coeffs = (i00, i01, -(i00 * ox + i01 * oy), i10, i11, -(i10 * ox + i11 * oy))
        warped = big.transform((bw, bh), Image.AFFINE, coeffs, Image.NEAREST)
        mask = Image.new('L', (bw, bh), 0)
        ImageDraw.Draw(mask).polygon([(a - bx0, b - by0) for a, b in q], fill=255)
        canvas.paste(warped, (0, 0), mask)
        img.alpha_composite(canvas, (max(0, bx0), max(0, by0)) if bx0 >= 0 and by0 >= 0 else (0, 0))
    return img

ids = sys.argv[2:] or ['ak47', 'm4a1', 'glock_17', 'remington_870']
tiles = []
for gid in ids:
    tex = Image.open(os.path.join(RES, 'textures/item/gun', gid + '.png')).convert('RGBA')
    els = json.load(open(os.path.join(RES, 'models/item', gid + '.json')))['elements']
    for att in os.environ.get('ATTS', '').split(','):
        ap = os.path.join(RES, 'models/item/attachment', f'{gid}_{att}.json')
        if att and os.path.exists(ap):
            els = els + json.load(open(ap))['elements']
    tiles.append(render(els, tex))
W, H = tiles[0].size
sheet = Image.new('RGBA', (W, H * len(tiles)))
for i, t in enumerate(tiles): sheet.paste(t, (0, i * H))
sheet.save(sys.argv[1]); print(sys.argv[1])
