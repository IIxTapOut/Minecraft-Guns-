"""Mercenary skin (64x64, zombie/humanoid UV layout) in a multicam-like pattern with plate carrier, helmet and balaclava."""
import os, random
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'textures', 'entity', 'mercenary.png')
rng = np.random.default_rng(42)
img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))

# low-frequency camo field over the whole sheet
def field(scale):
    small = rng.random((64 // scale + 2, 64 // scale + 2))
    big = np.kron(small, np.ones((scale, scale)))[:64, :64]
    return big

f1, f2, f3 = field(3), field(4), field(2)
TAN, BROWN, GREEN, DARK = (140, 126, 94), (104, 86, 60), (96, 104, 66), (60, 56, 42)


def camo(x, y):
    if f3[y, x] > 0.86: return DARK
    if f1[y, x] > 0.62: return BROWN
    if f2[y, x] > 0.6: return GREEN
    return TAN


def jit(c, a=5):
    r = random.Random(hash(c) ^ random.getrandbits(16))
    return tuple(max(0, min(255, v + r.randint(-a, a))) for v in c[:3]) + (255,)


def box(u, v, w, h, d, paint):
    """Paint all six faces of a cube in vanilla box-UV layout. paint(face, fx, fy, fw, fh) -> colour or None."""
    faces = {
        'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d),
        'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
        'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h),
    }
    for face, (x0, y0, fw, fh) in faces.items():
        for fy in range(fh):
            for fx in range(fw):
                c = paint(face, fx, fy, fw, fh, x0 + fx, y0 + fy)
                if c is not None:
                    img.putpixel((x0 + fx, y0 + fy), jit(c))


SKIN, EYE_W, EYE_P = (190, 146, 112), (232, 232, 228), (58, 42, 30)
BLACK, VEST, POUCH, BELT, GLOVE, BOOT = (30, 30, 32), (48, 50, 44), (66, 68, 58), (42, 36, 26), (34, 34, 34), (52, 42, 30)
HELMET, HELMET_D = (92, 94, 64), (72, 74, 50)


def head(face, x, y, w, h, ax, ay):
    if face == 'front' and y in (3, 4):
        if y == 3 and x in (1, 2, 5, 6):
            return EYE_P if x in (2, 5) else EYE_W
        return SKIN
    return BLACK


def hat(face, x, y, w, h, ax, ay):
    if face == 'top':
        return HELMET if (x + y) % 5 else HELMET_D
    if face == 'bottom':
        return None
    if y <= 2 or (face in ('left', 'right', 'back') and y <= 3):
        return HELMET_D if y == (2 if face == 'front' else 3) else HELMET
    return None


def body(face, x, y, w, h, ax, ay):
    if y in (9, 10) and face not in ('top', 'bottom'):
        return BELT if not (face == 'front' and x in (3, 4) and y == 9) else (150, 150, 140)
    if face in ('front', 'back') and 1 <= y <= 8 and 0 <= x < w:
        if face == 'front' and 5 <= y <= 7 and x in (1, 2, 4, 5, 6) and x != 3:
            return POUCH if y != 5 else VEST
        return VEST
    if face in ('left', 'right') and 1 <= y <= 7:
        return VEST
    if face == 'top':
        return VEST if 1 <= x <= 6 else camo(ax, ay)
    return camo(ax, ay)


def arm(face, x, y, w, h, ax, ay):
    if face == 'bottom' or (face != 'top' and y >= h - 2):
        return GLOVE
    if face != 'top' and y == 3 and face in ('right', 'front'):
        return (80, 74, 52)  # sleeve patch edge
    return camo(ax, ay)


def leg(face, x, y, w, h, ax, ay):
    if face == 'bottom' or (face != 'top' and y >= h - 3):
        return BOOT if y != h - 3 else (40, 32, 22)
    if face == 'front' and y in (5, 6):
        return (44, 44, 40)  # knee pad
    if face in ('right', 'left') and 2 <= y <= 4 and 1 <= x <= 2:
        return (88, 76, 52)  # cargo pocket
    return camo(ax, ay)


box(0, 0, 8, 8, 8, head)
box(32, 0, 8, 8, 8, hat)
box(16, 16, 8, 12, 4, body)
box(40, 16, 4, 12, 4, arm)
box(0, 16, 4, 12, 4, leg)
os.makedirs(os.path.dirname(OUT), exist_ok=True)
img.save(OUT)
print('mercenary texture generated')
