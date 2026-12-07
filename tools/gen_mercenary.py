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


SIDE = 'merc'
# recruited soldiers: a green spotted camouflage (dots of dark green, brown and black on a pale olive ground)
S_BASE, S_GREEN, S_BROWN, S_BLACK = (112, 120, 82), (66, 84, 48), (96, 74, 50), (38, 40, 32)
dots = rng.random((64, 64))


def camo(x, y):
    if SIDE == 'soldier':
        if dots[y, x] > 0.93: return S_BLACK
        if f1[y, x] > 0.64: return S_GREEN
        if f2[y, x] > 0.68: return S_BROWN
        return S_BASE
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
    if SIDE == 'soldier':
        # bare face under the helmet, short dark hair
        if face == 'front' and y >= 2:
            if y == 3 and x in (1, 2, 5, 6):
                return EYE_P if x in (2, 5) else EYE_W
            if y == 6 and 2 <= x <= 5:
                return (150, 108, 84)
            return SKIN
        if face in ('left', 'right') and y >= 3:
            return SKIN if y >= 5 or (face == 'left' and x >= 5) or (face == 'right' and x <= 2) else (54, 42, 32)
        if face == 'bottom':
            return SKIN
        return (54, 42, 32)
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


ROLE = 'rifleman'
GHILLIE = [(58, 70, 36), (74, 88, 44), (92, 96, 56), (70, 60, 38), (48, 56, 30)]
CROSS = (190, 30, 30)


def ghillie(ax, ay):
    r = random.Random(ax * 131 + ay * 17)
    return GHILLIE[r.randrange(len(GHILLIE))]


def role_paint(part, base):
    """Wraps a base painter with the visual identity of each mercenary role."""
    def paint(face, x, y, w, h, ax, ay):
        c = base(face, x, y, w, h, ax, ay)
        if SIDE == 'soldier' and part == 'arm' and face == 'right' and 1 <= y <= 2 and 1 <= x <= 2 and ROLE != 'sniper':
            return (30, 30, 30) if y == 1 else (200, 40, 34) if x == 1 else (226, 190, 60)  # unit patch
        if SIDE == 'soldier' and part == 'body' and ROLE in ('rifleman', 'heavy') and c == VEST:
            return (84, 92, 62)  # an olive plate carrier
        if SIDE == 'soldier' and part == 'body' and c == POUCH:
            return (70, 76, 50)
        if ROLE == 'sniper':
            # ghillie suit over everything but the face and the boots
            if part == 'hat' and face != 'bottom':
                return ghillie(ax, ay) if not (face == 'front' and y >= 5) else None
            if part in ('body', 'arm', 'leg') and not (part == 'leg' and y >= h - 2 and face != 'top'):
                return ghillie(ax, ay)
        elif ROLE == 'heavy':
            if c is not None and part in ('body', 'arm', 'leg') and c not in (BELT, GLOVE, BOOT):
                return tuple(int(v * 0.62) for v in c[:3])
            if part == 'hat' and c is not None:
                return (40, 42, 40) if face != 'front' or y < 2 else (24, 24, 24)
        elif ROLE == 'medic':
            if part == 'arm' and face in ('front', 'right', 'left', 'back') and 1 <= y <= 3:
                return CROSS if (y == 2 and x in (1, 2)) or (x == (1 if face != 'right' else 2) and y in (1, 3)) else (236, 236, 230)
            if part == 'body' and face == 'back' and 2 <= y <= 6 and 2 <= x <= 5:
                return CROSS if x in (3, 4) or y == 4 else (236, 236, 230)
        elif ROLE == 'antitank':
            # rocket bag on the back: two RPG rounds standing in it, their warheads showing over the top
            if part == 'body' and face == 'back' and 1 <= y <= 9:
                if x in (1, 2, 5, 6):
                    return (44, 48, 30) if y <= 2 else (78, 84, 52) if y <= 3 else (64, 70, 42)
                return (58, 62, 40) if y >= 4 else c
            if part == 'body' and face == 'top' and x in (1, 2, 5, 6):
                return (44, 48, 30)
        elif ROLE == 'engineer':
            # tool belt with a hammer and spanner, yellow-black hazard band on the sleeves
            if part == 'body' and face == 'front' and y == 9:
                return (150, 150, 146) if x in (1, 6) else (120, 90, 50) if x in (2, 5) else c
            if part == 'body' and face == 'front' and y == 10 and x in (1, 6):
                return (110, 110, 106)
            if part == 'arm' and face in ('front', 'right', 'left', 'back') and y == 4:
                return (222, 180, 40) if (x + ay) % 2 == 0 else (32, 32, 30)
            if part == 'hat' and face == 'front' and y == 1 and x in (3, 4):
                return (230, 220, 150)  # head lamp
        elif ROLE == 'radio':
            # radio pack on the back with its dials, a headset over the ears
            if part == 'body' and face == 'back' and 1 <= y <= 8 and 1 <= x <= 6:
                if y == 2 and x in (2, 4):
                    return (150, 150, 140)
                if y == 2 and x == 5:
                    return (200, 60, 40)
                return (50, 54, 48) if y != 1 else (36, 38, 34)
            if part == 'body' and face == 'top' and x == 6:
                return (24, 24, 24)  # antenna base
            if part == 'head' and face in ('left', 'right') and y in (3, 4) and x in (3, 4):
                return (28, 28, 28)  # ear cups
            if part == 'hat' and face in ('left', 'right') and y == 3 and x in (3, 4):
                return (28, 28, 28)
        elif ROLE == 'officer':
            if part == 'hat':
                if face == 'top' or (face != 'bottom' and y <= 1):
                    return (110, 24, 28) if not (face == 'right' and y <= 1 and x >= 5) else (80, 18, 20)
                if face == 'left' and y == 2 and x <= 3:
                    return (110, 24, 28)      # beret drapes to one side
                if face == 'front' and y == 2 and x in (1, 2):
                    return (210, 180, 60)     # badge
                return None
            if part == 'head':
                if face == 'top': return (52, 40, 30)
                if face != 'bottom' and y <= 1: return (52, 40, 30)
                if face == 'front' and y == 6 and x in (2, 3, 4, 5): return (140, 96, 76)
                if face == 'front' and y == 3 and x in (1, 2, 5, 6): return c
                return SKIN
        return c
    return paint


def build(role, out):
    global ROLE, img
    ROLE = role
    img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    random.seed(7)
    box(0, 0, 8, 8, 8, role_paint('head', head))
    box(32, 0, 8, 8, 8, role_paint('hat', hat))
    box(16, 16, 8, 12, 4, role_paint('body', body))
    box(40, 16, 4, 12, 4, role_paint('arm', arm))
    box(0, 16, 4, 12, 4, role_paint('leg', leg))
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)


build('rifleman', OUT)
for r in ('sniper', 'heavy', 'medic', 'officer'):
    build(r, OUT.replace('mercenary.png', f'mercenary_{r}.png'))
SIDE = 'soldier'
for r, name in (('rifleman', 'rifleman'), ('heavy', 'machine_gunner'), ('sniper', 'marksman'), ('medic', 'medic'),
                ('antitank', 'anti_tank'), ('engineer', 'engineer'), ('radio', 'radio')):
    build(r, OUT.replace('mercenary.png', f'soldier_{name}.png'))
print('mercenary textures generated')
