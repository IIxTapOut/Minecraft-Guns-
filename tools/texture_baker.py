"""Per-gun texture baking.

Gives every face of every element of a gun (and of its attachment models) its own area in a per-gun texture and
paints it procedurally from the element's material: wood grain running along the gun, brushed steel, matte
parkerized finish, stippled polymer grips, worn edges where the finish rubs off, a light-to-dark gradient on the
sides, and stamped markings plus rivets on the receiver. Texel density follows the real size of the gun, so a
pistol and an LMG have equally fine detail.
"""
import math
import random

from PIL import Image

PAD = 1  # pixels around each face, filled with the face's edge colour (no mipmap bleeding)


def _hash(*a):
    h = 2166136261
    for v in a:
        h = ((h ^ (int(v) & 0xFFFFFFFF)) * 16777619) & 0xFFFFFFFF
    return h / 0xFFFFFFFF


def vnoise(x, y, seed):
    """Smooth value noise, 0..1."""
    xi, yi = math.floor(x), math.floor(y)
    xf, yf = x - xi, y - yi
    u, v = xf * xf * (3 - 2 * xf), yf * yf * (3 - 2 * yf)
    a = _hash(xi, yi, seed); b = _hash(xi + 1, yi, seed)
    c = _hash(xi, yi + 1, seed); d = _hash(xi + 1, yi + 1, seed)
    return (a * (1 - u) + b * u) * (1 - v) + (c * (1 - u) + d * u) * v


def face_dims(el, face):
    f, t = el['from'], el['to']
    dx, dy, dz = abs(t[0] - f[0]), abs(t[1] - f[1]), abs(t[2] - f[2])
    # (u extent, v extent, which world axis u/v follow): the gun's length runs along model z
    return {'north': (dx, dy, 'x', 'y'), 'south': (dx, dy, 'x', 'y'),
            'east': (dz, dy, 'z', 'y'), 'west': (dz, dy, 'z', 'y'),
            'up': (dx, dz, 'x', 'z'), 'down': (dx, dz, 'x', 'z')}[face]


class Packer:
    """Shelf packer, tallest first."""
    def __init__(self, width):
        self.w = width
        self.x = self.y = self.shelf = 0

    def place(self, w, h):
        if self.x + w > self.w:
            self.x, self.y, self.shelf = 0, self.y + self.shelf, 0
        pos = (self.x, self.y)
        self.x += w
        self.shelf = max(self.shelf, h)
        return pos

    def height(self):
        return self.y + self.shelf


COLORS = {
    'black_metal': (38, 39, 43), 'gunmetal': (60, 62, 66), 'polymer': (34, 34, 36), 'tan': (166, 141, 101),
    'wood': (132, 74, 38), 'wood_dark': (88, 50, 26), 'steel': (128, 131, 136), 'brass': (192, 148, 62),
    'od_green': (80, 86, 57), 'glass': (50, 84, 110), 'red': (168, 34, 30), 'rubber': (25, 25, 26),
    'copper': (180, 104, 60), 'bakelite': (128, 56, 28), 'chrome': (188, 192, 198), 'white': (222, 222, 216),
}
METALS = {'black_metal', 'gunmetal', 'steel', 'chrome'}
POLY = {'polymer', 'tan', 'od_green', 'rubber'}
WOODS = {'wood', 'wood_dark', 'bakelite'}
SHINY = {'brass', 'copper'}

# per-gun finish tweaks: (colour multiplier per channel for the main metal, wood tint)
FINISH = {
    'ak47': ((1.0, 1.0, 1.04), (1.08, 0.92, 0.85)),       # blued receiver, reddish laminate
    'svd': ((1.0, 1.0, 1.03), (1.05, 0.95, 0.9)),
    'pkm': ((1.0, 1.0, 1.03), (1.06, 0.92, 0.86)),
    'barrett_m82': ((1.12, 1.12, 1.1), (1, 1, 1)),        # grey parkerized
    'm1911': ((1.05, 1.05, 1.08), (1.1, 0.95, 0.85)),
    'desert_eagle': ((1.25, 1.25, 1.27), (1, 1, 1)),      # brushed stainless look
    'remington_870': ((1.0, 1.0, 1.05), (1.0, 0.95, 0.9)),
    'm24': ((1.0, 1.0, 1.0), (1, 1, 1)),
    'sw_686': ((1.32, 1.32, 1.34), (1.05, 0.95, 0.9)),    # stainless steel, walnut grip
    'double_barrel': ((1.04, 1.0, 0.96), (1.15, 0.92, 0.8)),  # case hardened action, oiled walnut
    'mosin_nagant': ((0.95, 0.97, 1.05), (1.14, 0.88, 0.76)),  # blued steel, shellacked birch
    'rpg7': ((0.94, 0.96, 1.0), (1.2, 0.86, 0.66)),        # dark phosphated tube, orange-brown laminated guards
    'm72_law': ((1.0, 1.0, 1.0), (1, 1, 1)),
    'm320': ((1.0, 1.0, 1.04), (1, 1, 1)),
    'm32': ((1.0, 1.0, 1.03), (1, 1, 1)),
    'ak74': ((1.0, 1.0, 1.04), (0.8, 0.6, 1.3)),         # blued receiver, plum magazine
    'rpk': ((1.0, 1.0, 1.04), (1.1, 0.9, 0.82)),           # blued steel, laminated wood
    'g36': ((1.0, 1.0, 1.0), (1, 1, 1)),
    'scar_h': ((1.0, 1.0, 1.0), (1, 1, 1)),
    'mp7': ((1.0, 1.0, 1.0), (1, 1, 1)),
    'awm': ((1.0, 1.0, 1.02), (1, 1, 1)),
    'spas_12': ((0.95, 0.95, 0.97), (1, 1, 1)),
    'mp5sd': ((1.0, 1.0, 1.02), (1, 1, 1)),
    'm110': ((1.02, 1.02, 1.0), (1, 1, 1)),
}


def paint_face(img, ox, oy, w, h, mat, face, uaxis, vaxis, el, rng, gid, scale):
    base = COLORS.get(mat, (120, 120, 120))
    fin = FINISH.get(gid, ((1, 1, 1), (1, 1, 1)))
    if mat in METALS and mat != 'chrome':
        base = tuple(min(255, int(c * m)) for c, m in zip(base, fin[0]))
    if mat in WOODS:
        base = tuple(min(255, int(c * m)) for c, m in zip(base, fin[1]))
    seed = int(_hash(*[v * 10 for v in el['from']], len(face)) * 1e6)
    f = el['from']
    side = face in ('east', 'west', 'north', 'south')
    big = w >= 6 and h >= 4
    for y in range(h):
        for x in range(w):
            # world position of the texel (model units), used to keep patterns continuous along the gun
            wu = f[{'x': 0, 'y': 1, 'z': 2}[uaxis]] + (x + 0.5) / scale
            wv = f[{'x': 0, 'y': 1, 'z': 2}[vaxis]] + (y + 0.5) / scale
            n = 0.0
            if mat in WOODS:
                along = wu if uaxis == 'z' else wv   # grain follows the length of the gun (model z)
                across = wv if uaxis == 'z' else wu
                g = math.sin(across * 2.6 + vnoise(along * 0.25, across * 0.8, seed) * 5.0)
                n += 12 * g + 7 * (vnoise(along * 0.12, across * 3.0, seed + 1) - 0.5)
                n += 6 * (rng.random() - 0.5)
                if face in ('north', 'south'):
                    r = math.hypot(x - w / 2, y - h / 2)
                    n = 10 * math.sin(r * 1.3) + 4 * (rng.random() - 0.5)  # end grain rings
            elif mat in POLY:
                n += 10 * (rng.random() - 0.5)
                n += 8 * (vnoise(wu * 0.6, wv * 0.6, seed) - 0.5)
                if mat in ('tan', 'od_green'):
                    n += 10 * (vnoise(wu * 0.15, wv * 0.15, seed + 3) - 0.5)
            elif mat in METALS:
                if mat in ('steel', 'chrome'):
                    along = wu if uaxis == 'z' else wv
                    across = wv if uaxis == 'z' else wu
                    n += 9 * (vnoise(along * 0.08, across * 6.0, seed) - 0.5)  # brushed streaks
                    n += 10 * math.sin((x + y) * 0.35)
                elif mat == 'gunmetal':
                    n += 9 * (rng.random() - 0.5)  # matte parkerized grain
                else:
                    n += 5 * (rng.random() - 0.5) + 6 * (vnoise(wu * 0.3, wv * 0.3, seed) - 0.5)
            elif mat in SHINY:
                n += 22 * math.sin((x / max(1, w) + y / max(1, h)) * 3.0) + 4 * (rng.random() - 0.5)
            elif mat == 'glass':
                n += 45 if abs((x - y) - w * 0.3) < 1.2 else 0
                n += 20 * (1 - y / max(1, h))
            else:
                n += 6 * (rng.random() - 0.5)
            # light from above: side faces get lighter towards the top
            if side and h > 2:
                n += 8 - 16 * (y / (h - 1))
            # edges: thin dark outline, worn lighter edge just inside it (finish rubbed off on metal)
            edge = min(x, y, w - 1 - x, h - 1 - y)
            if edge == 0 and w > 2 and h > 2:
                # the outermost texel is the box edge: finish rubs off there on metal, dark seam elsewhere
                if mat in METALS and rng.random() < 0.45:
                    n += 22 if mat != 'chrome' else 8
                elif mat in WOODS and rng.random() < 0.3:
                    n += 12
                elif big:
                    n -= 9
            c = tuple(max(0, min(255, int(v + n))) for v in base)
            img.putpixel((ox + x, oy + y), c + (255,))
    # scratches on metal and wood
    if big and mat in METALS | WOODS and w * h > 60:
        for _ in range(int(w * h / 220)):
            x, y = rng.randrange(1, w - 1), rng.randrange(1, h - 1)
            dx, dy = rng.choice([(1, 0), (1, 1), (1, -1)])
            for i in range(rng.randint(2, 5)):
                px, py = x + dx * i, y + dy * i
                if 1 <= px < w - 1 and 1 <= py < h - 1:
                    r, g, b, a = img.getpixel((ox + px, oy + py))
                    img.putpixel((ox + px, oy + py), (min(255, r + 13), min(255, g + 13), min(255, b + 13), a))


def stamp_markings(img, ox, oy, w, h, rng, rivets):
    """Engraved lettering (rows of dashes) in the middle of a receiver side, plus rivets/pins."""
    if w < 16 or h < 7:
        return
    rows = 2 if h >= 10 else 1
    tw = min(w // 2, 20)
    x0 = ox + (w - tw) // 2
    y0 = oy + h // 2 - rows
    for r in range(rows):
        x = x0
        while x < x0 + tw:
            ln = rng.randint(1, 3)
            for i in range(ln):
                if x + i < x0 + tw:
                    c = img.getpixel((x + i, y0 + r * 2))
                    img.putpixel((x + i, y0 + r * 2), tuple(min(255, v + 34) for v in c[:3]) + (255,))
            x += ln + 1
    for _ in range(rivets):
        x, y = ox + rng.randrange(2, w - 2), oy + rng.randrange(2, h - 2)
        c = img.getpixel((x, y))
        img.putpixel((x, y), tuple(min(255, v + 40) for v in c[:3]) + (255,))
        if x + 1 < ox + w - 1:
            img.putpixel((x + 1, y), tuple(max(0, v - 10) for v in c[:3]) + (255,))


def bake(gid, element_lists, out_path, real_mm_per_unit):
    """element_lists: lists of model elements; each element dict carries '_mat'. Rewrites face UVs in place."""
    rng = random.Random(gid)
    # texel density: about one texel per 4.5 mm of the real gun, capped to keep the texture <= 256 px
    scale = max(1.0, min(5.0, real_mm_per_unit / 4.5))
    faces = []
    for els in element_lists:
        for el in els:
            for face in ('north', 'south', 'east', 'west', 'up', 'down'):
                du, dv, ua, va = face_dims(el, face)
                faces.append((el, face, du, dv, ua, va))
    while True:
        rects = []
        for el, face, du, dv, ua, va in faces:
            w, h = max(1, round(du * scale)), max(1, round(dv * scale))
            rects.append((h, w, el, face, ua, va))
        rects.sort(key=lambda r: (-r[0], -r[1]))
        area = sum((w + 2 * PAD) * (h + 2 * PAD) for h, w, *_ in rects)
        width = 64
        while width * width < area * 1.25:
            width *= 2
        if width <= 256:
            break
        scale *= 0.85
    pk = Packer(width)
    placed = []
    for h, w, el, face, ua, va in rects:
        x, y = pk.place(w + 2 * PAD, h + 2 * PAD)
        placed.append((x + PAD, y + PAD, w, h, el, face, ua, va))
    size = width
    while size < pk.height():
        size *= 2
    img = Image.new('RGBA', (width, size), (0, 0, 0, 0))
    biggest = {}
    for x, y, w, h, el, face, ua, va in placed:
        paint_face(img, x, y, w, h, el['_mat'], face, ua, va, el, rng, gid, scale)
        # bleed padding
        for i in range(-PAD, w + PAD):
            for j in range(-PAD, h + PAD):
                if 0 <= i < w and 0 <= j < h:
                    continue
                c = img.getpixel((x + min(w - 1, max(0, i)), y + min(h - 1, max(0, j))))
                img.putpixel((x + i, y + j), c)
        sx, sy = 16.0 / width, 16.0 / size
        el['faces'][face] = {'uv': [round(x * sx, 4), round(y * sy, 4), round((x + w) * sx, 4), round((y + h) * sy, 4)],
                             'texture': '#0'}
        if face in ('east', 'west') and el['_mat'] in ('black_metal', 'gunmetal', 'steel') and w * h > biggest.get(face, (0,))[0]:
            biggest[face] = (w * h, x, y, w, h)
    for face, (_, x, y, w, h) in biggest.items():
        stamp_markings(img, x, y, w, h, rng, rivets=4 if gid in ('ak47', 'pkm', 'svd') else 2)
    img.save(out_path)
    for els in element_lists:
        for el in els:
            el.pop('_mat', None)
    return width, size
