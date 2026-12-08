#!/usr/bin/env python3
"""
Modern Arms model generator.

Every weapon is described in "gun space": x runs from the butt (0) to the muzzle,
y is up, z is lateral (+z = right side, ejection port side). Parts are boxes with
optional rotation (tilt around the lateral axis, or a 45 degree roll around the
bore axis to round off barrels). The script converts them to vanilla item-model
JSON (muzzle facing north / -Z), positions attachments on the rails, muzzle and
under-barrel of each gun and computes the first-person/third-person/GUI display
transforms so that every gun's sight line ends up exactly in the screen centre
when aiming down sights.
"""
import json, math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')
JAVA = os.path.join(HERE, '..', 'src', 'main', 'java', 'de', 'modernarms', 'client', 'GunModelInfo.java')
RIG_JAVA = os.path.join(HERE, '..', 'src', 'main', 'java', 'de', 'modernarms', 'client', 'GunRigInfo.java')

# ------------------------------------------------------------------ materials
MATS = ['black_metal', 'gunmetal', 'polymer', 'tan', 'wood', 'wood_dark', 'steel', 'brass',
        'od_green', 'glass', 'red', 'rubber', 'copper', 'bakelite', 'chrome', 'white']
MAT_COLORS = {
    'black_metal': (40, 41, 45), 'gunmetal': (62, 64, 68), 'polymer': (33, 33, 35), 'tan': (164, 140, 100),
    'wood': (128, 76, 40), 'wood_dark': (86, 50, 26), 'steel': (128, 131, 136), 'brass': (190, 146, 62),
    'od_green': (78, 84, 56), 'glass': (52, 86, 112), 'red': (168, 34, 30), 'rubber': (24, 24, 24),
    'copper': (178, 102, 60), 'bakelite': (132, 60, 30), 'chrome': (186, 190, 196), 'white': (220, 220, 214),
}


def make_material_texture():
    rnd = random.Random(42)
    img = Image.new('RGBA', (64, 64))
    for i, m in enumerate(MATS):
        ox, oy = (i % 4) * 16, (i // 4) * 16
        base = MAT_COLORS[m]
        for y in range(16):
            for x in range(16):
                r, g, b = base
                n = rnd.randint(-4, 4)
                if m in ('wood', 'wood_dark', 'bakelite'):
                    # grain along u
                    n += int(7 * math.sin(y * 1.7 + math.sin(x * 0.35) * 1.5))
                elif m in ('polymer', 'rubber', 'tan', 'od_green'):
                    n = rnd.randint(-5, 5)  # stippled texture
                elif m in ('steel', 'chrome', 'brass', 'copper'):
                    n += int(10 * math.sin((x + y) * 0.5))  # brushed sheen
                elif m == 'glass':
                    n += 40 if (x - y) in (3, 4, 9) else 0
                if x in (0, 15) or y in (0, 15):
                    n -= 16  # dark edge outline for definition
                elif x == 1 or y == 1:
                    n += 8  # light bevel highlight
                c = tuple(max(0, min(255, v + n)) for v in (r, g, b))
                img.putpixel((ox + x, oy + y), c + (255,))
    path = os.path.join(RES, 'textures', 'item', 'gun_materials.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def mat_uv(m):
    i = MATS.index(m)
    u, v = (i % 4) * 4, (i // 4) * 4
    return [u + 0.05, v + 0.05, u + 3.95, v + 3.95]

# ------------------------------------------------------------------ geometry DSL


class Part:
    def __init__(self, x0, x1, y0, y1, w, mat, z=0.0, tilt=0.0, pivot=None, roll=False, shade=True, mag=False, only=False):
        assert tilt in (0, 0.0, 22.5, -22.5, 45, -45), f"Minecraft only allows +-22.5/45 deg element rotations, got {tilt}"
        self.x0, self.x1, self.y0, self.y1 = min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1)
        self.w, self.mat, self.z = w, mat, z
        self.tilt, self.pivot, self.roll = tilt, pivot, roll
        self.mag = mag or only      # part of the detachable magazine (moves during the reload animation)
        self.only = only            # only exists in the separate magazine model (hidden inside the gun otherwise)

    def scaled(self, k):
        p = Part(self.x0 * k, self.x1 * k, self.y0 * k, self.y1 * k, self.w * k, self.mat, self.z * k,
                 self.tilt, None if self.pivot is None else (self.pivot[0] * k, self.pivot[1] * k), self.roll,
                 mag=self.mag, only=self.only)
        return p


class Gun:
    def __init__(self, gid, real_mm, cls):
        self.id, self.real_mm, self.cls = gid, real_mm, cls
        self.parts = []
        self.sight = (0, 0, 0)       # rear sight point (x, y, z)
        self.grip = (0, 0)           # where the firing hand holds the gun
        self.rail = None             # (x_center, y_top, z) optic mount
        self.muzzle = None           # (x_front, y_bore)
        self.under = None            # (x, y_bottom) under-barrel mount
        self.mag = None              # (x0, x1, y_bottom, w, z, tilt) magazine for ext. mag
        self.bore_d = 1.0
        self.support = None          # (x, y, z) where the support hand holds the gun
        self.port = None             # (x, y, z) loading port for guns loaded round by round
        self.mag_dir = None          # (dx, dy) direction the magazine leaves the gun (default: along its first part)
        self.hinge = None            # (x, y) break-action hinge: the "magazine" parts (barrels) tip down around it

    def b(self, x0, x1, y0, y1, w, mat, z=0.0, tilt=0.0, pivot=None, mag=False, only=False):
        if tilt and pivot is None:
            pivot = ((x0 + x1) / 2, max(y0, y1))
        self.parts.append(Part(x0, x1, y0, y1, w, mat, z, tilt, pivot, mag=mag, only=only))

    def round(self, x0, x1, yc, d, mat, z=0.0, mag=False):
        """Octagonal cylinder along the bore axis (barrels, tubes, scopes)."""
        self.parts.append(Part(x0, x1, yc - d / 2, yc + d / 2, d, mat, z, mag=mag))
        s = d * 0.82
        self.parts.append(Part(x0 + 0.01, x1 - 0.01, yc - s / 2, yc + s / 2, s, mat, z, roll=True, mag=mag))

    def chain(self, cx, ytop, wx, depth, segs, mat, z=0.0, mag=False):
        """Curved magazine made of rotated segments that stay connected."""
        last = None
        for length, ang in segs:
            self.b(cx - wx / 2, cx + wx / 2, ytop - length - 0.15, ytop + 0.15, depth, mat, z, tilt=ang, pivot=(cx, ytop), mag=mag)
            last = (cx - wx / 2, cx + wx / 2, ytop - length, depth, z, ang, (cx, ytop))
            a = math.radians(ang)
            cx, ytop = cx + length * math.sin(a), ytop - length * math.cos(a)
        return last

    def stripes(self, x0, x1, y0, y1, w, mat, n, z=0.0, gap=0.5, mag=False):
        step = (x1 - x0) / n
        for i in range(n):
            a = x0 + i * step
            self.b(a, a + step * gap, y0, y1, w, mat, z, mag=mag)

    def length(self):
        return max(p.x1 for p in self.parts) - min(min(p.x0 for p in self.parts), 0)


GUNS = []


def gun(gid, real_mm, cls):
    g = Gun(gid, real_mm, cls)
    GUNS.append(g)
    return g

# ================================================================== PISTOLS
g = gun('glock_17', 186, 'pistol')
g.b(0.5, 15.5, 8.6, 11.0, 2.1, 'black_metal')                 # slide
g.stripes(1.0, 3.2, 8.9, 10.7, 2.18, 'gunmetal', 4)          # rear serrations
g.b(7.0, 10.0, 10.55, 11.05, 1.1, 'steel', z=0.25)           # barrel hood in ejection port
g.b(15.5, 15.6, 9.3, 10.1, 0.8, 'rubber')                    # muzzle bore
g.b(14.6, 15.2, 11.0, 11.4, 0.45, 'black_metal')             # front sight
g.b(14.75, 15.05, 11.1, 11.42, 0.47, 'white')                # white dot
g.b(1.0, 2.0, 11.0, 11.55, 0.5, 'black_metal', z=0.55)       # rear sight
g.b(1.0, 2.0, 11.0, 11.55, 0.5, 'black_metal', z=-0.55)
g.b(9.0, 15.0, 7.6, 8.6, 2.0, 'polymer')                     # dust cover
g.stripes(10.5, 14.5, 7.45, 7.62, 1.7, 'rubber', 3)          # accessory rail slots
g.b(1.0, 9.0, 7.4, 8.6, 2.2, 'polymer')                      # frame
g.b(6.3, 10.0, 5.6, 6.1, 1.0, 'polymer')                     # trigger guard
g.b(9.5, 10.2, 5.6, 7.6, 1.0, 'polymer')
g.b(7.6, 8.2, 6.2, 7.5, 0.5, 'polymer')                      # trigger
g.b(1.2, 5.4, 0.6, 7.6, 2.5, 'polymer', tilt=-22.5, pivot=(3.6, 7.6))   # grip
g.b(1.3, 5.3, 0.2, 0.7, 2.3, 'black_metal', tilt=-22.5, pivot=(3.6, 7.6), mag=True)  # mag base
g.b(1.6, 5.0, 0.7, 7.3, 1.9, 'black_metal', tilt=-22.5, pivot=(3.6, 7.6), only=True)
g.b(4.6, 5.1, 2.0, 6.0, 2.55, 'rubber', tilt=-22.5, pivot=(3.6, 7.6))   # finger grooves accent
g.b(8.4, 9.6, 8.2, 8.7, 2.25, 'black_metal')                 # slide stop / takedown
g.sight = (1.5, 11.3, 0); g.grip = (3.4, 4.5); g.rail = (12.0, 7.45, 0, 'under')
g.muzzle = (15.6, 9.7); g.bore_d = 0.8
g.mag = (1.3, 5.3, 0.2, 2.3, 0, -22.5, (3.6, 7.6))
g.support = (4.6, 3.6, -2.2)
g.rail = (6.5, 11.0, 0)

g = gun('m1911', 216, 'pistol')
g.b(0.0, 17.5, 8.4, 10.8, 1.9, 'gunmetal')                   # slide
g.stripes(0.4, 2.8, 8.6, 10.6, 1.98, 'black_metal', 5)
g.b(17.5, 18.0, 8.8, 10.4, 1.6, 'gunmetal')                  # barrel bushing
g.b(17.95, 18.05, 9.25, 9.95, 0.7, 'rubber')                 # bore
g.b(8.0, 11.0, 10.3, 10.85, 0.8, 'steel', z=0.6)             # ejection port
g.b(16.8, 17.3, 10.8, 11.35, 0.4, 'black_metal')             # front sight
g.b(1.0, 2.0, 10.8, 11.4, 0.45, 'black_metal', z=0.5)
g.b(1.0, 2.0, 10.8, 11.4, 0.45, 'black_metal', z=-0.5)
g.b(1.0, 12.0, 7.4, 8.4, 1.9, 'gunmetal')                    # frame
g.b(11.0, 17.0, 7.6, 8.4, 1.8, 'gunmetal')                   # dust cover
g.b(6.0, 10.5, 5.5, 6.0, 0.9, 'gunmetal')                    # guard
g.b(10.0, 10.6, 5.5, 7.4, 0.9, 'gunmetal')
g.b(6.8, 7.6, 6.2, 7.4, 0.5, 'steel')                        # trigger
g.b(0.9, 4.9, 0.5, 7.4, 2.1, 'gunmetal', tilt=-22.5, pivot=(2.9, 7.4))  # grip frame
g.b(1.4, 4.4, 1.4, 6.9, 2.35, 'wood_dark', tilt=-22.5, pivot=(2.9, 7.4))  # wood panels
g.b(1.0, 4.8, 0.0, 0.55, 1.95, 'black_metal', tilt=-22.5, pivot=(2.9, 7.4), mag=True)  # mag base
g.b(1.4, 4.4, 0.55, 7.1, 1.6, 'steel', tilt=-22.5, pivot=(2.9, 7.4), only=True)
g.b(-0.6, 0.5, 9.6, 10.9, 0.6, 'black_metal', tilt=-22.5, pivot=(0.0, 9.6))  # hammer
g.b(-0.8, 1.2, 7.5, 8.4, 1.4, 'gunmetal')                    # beavertail
g.b(8.0, 10.0, 8.0, 8.45, 2.05, 'black_metal')               # slide stop
g.sight = (1.5, 11.15, 0); g.grip = (2.9, 4.2); g.muzzle = (18.0, 9.6); g.bore_d = 0.8
g.mag = (1.0, 4.8, 0.0, 1.95, 0, -22.5, (2.9, 7.4)); g.rail = (6.5, 10.8, 0)
g.support = (4.2, 3.3, -2.1)

g = gun('desert_eagle', 270, 'pistol')
g.b(9.0, 22.5, 8.8, 11.8, 2.3, 'gunmetal')                   # barrel block
g.b(9.5, 22.3, 11.8, 12.3, 1.0, 'black_metal')               # top rib
g.stripes(10.0, 21.5, 12.25, 12.35, 0.95, 'rubber', 10)
g.b(22.45, 22.6, 9.6, 10.8, 1.0, 'rubber')                   # bore
g.b(18.0, 22.5, 8.3, 8.8, 2.0, 'gunmetal')
g.b(0.0, 9.5, 8.8, 11.6, 2.4, 'gunmetal')                    # slide
g.stripes(0.4, 3.4, 9.0, 11.4, 2.48, 'black_metal', 5)
g.b(0.5, 18.0, 7.6, 8.8, 2.2, 'black_metal')                 # frame
g.b(0.8, 5.8, 0.0, 7.6, 2.7, 'rubber', tilt=-22.5, pivot=(3.3, 7.6))   # grip
g.b(0.9, 5.7, -0.4, 0.1, 2.4, 'black_metal', tilt=-22.5, pivot=(3.3, 7.6), mag=True)
g.b(1.2, 5.4, 0.1, 7.4, 2.0, 'steel', tilt=-22.5, pivot=(3.3, 7.6), only=True)
g.b(7.0, 12.0, 5.3, 5.9, 1.0, 'black_metal')                 # guard
g.b(11.4, 12.2, 5.3, 7.6, 1.0, 'black_metal')
g.b(8.0, 8.8, 6.0, 7.4, 0.6, 'steel')
g.b(-0.6, 0.4, 9.8, 11.0, 0.8, 'black_metal', tilt=-22.5, pivot=(0.0, 9.8))
g.b(0.6, 1.6, 11.6, 12.75, 0.5, 'black_metal', z=0.6)        # rear sight
g.b(0.6, 1.6, 11.6, 12.75, 0.5, 'black_metal', z=-0.6)
g.b(21.5, 22.1, 12.3, 12.75, 0.4, 'black_metal')             # front sight
g.b(13.0, 14.0, 8.0, 8.8, 2.45, 'steel')                     # takedown lever
g.b(7.5, 9.0, 8.2, 8.7, 2.45, 'black_metal')                 # slide release
g.sight = (1.1, 12.5, 0); g.grip = (3.3, 4.0); g.muzzle = (22.6, 10.2); g.bore_d = 1.0
g.mag = (0.9, 5.7, -0.4, 2.4, 0, -22.5, (3.3, 7.6)); g.rail = (15.5, 12.3, 0)
g.support = (4.6, 3.1, -2.3)

g = gun('sw_686', 300, 'pistol')
g.b(0.6, 5.4, 0.0, 7.6, 2.5, 'wood_dark', tilt=-22.5, pivot=(3.2, 7.6))   # wooden grip
g.b(4.9, 5.5, 1.0, 7.2, 2.55, 'wood', tilt=-22.5, pivot=(3.2, 7.6))     # finger groove accent
g.b(0.2, 11.0, 7.2, 8.9, 1.8, 'steel')                       # lower frame
g.b(1.2, 5.6, 8.6, 12.0, 1.8, 'steel')                       # recoil shield behind the cylinder
g.b(4.0, 12.6, 11.6, 12.3, 1.6, 'steel')                     # top strap
g.round(5.6, 10.6, 9.7, 3.3, 'steel')                        # cylinder
g.round(5.6, 5.9, 9.7, 3.36, 'gunmetal')                     # cylinder gap rings
g.round(10.3, 10.6, 9.7, 3.36, 'gunmetal')
g.b(6.6, 9.6, 11.15, 11.45, 0.5, 'gunmetal', z=1.25)         # flutes (right)
g.b(6.6, 9.6, 11.15, 11.45, 0.5, 'gunmetal', z=-1.25)        # flutes (left)
g.b(6.6, 9.6, 7.95, 8.25, 0.5, 'gunmetal', z=1.25)
g.b(6.6, 9.6, 7.95, 8.25, 0.5, 'gunmetal', z=-1.25)
g.b(10.6, 12.6, 8.6, 12.3, 1.6, 'steel')                     # frame window front
g.round(12.6, 25.5, 10.7, 1.15, 'steel')                     # barrel
g.b(12.6, 25.3, 8.6, 10.3, 1.15, 'steel')                    # full length underlug
g.b(12.6, 25.5, 11.2, 11.6, 0.6, 'steel')                    # vent rib
g.stripes(13.5, 23.5, 11.25, 11.62, 0.62, 'gunmetal', 8, gap=0.35)
g.b(25.45, 25.6, 10.25, 11.15, 0.75, 'rubber')               # bore
g.b(23.9, 25.0, 11.6, 12.5, 0.35, 'black_metal')             # front blade
g.b(24.0, 24.5, 11.8, 12.35, 0.38, 'red')                    # red ramp insert
g.b(4.4, 5.4, 12.3, 12.85, 0.45, 'black_metal', z=0.45)      # adjustable rear sight
g.b(4.4, 5.4, 12.3, 12.85, 0.45, 'black_metal', z=-0.45)
g.b(4.2, 5.6, 12.3, 12.45, 1.4, 'black_metal')
g.b(-0.2, 1.4, 10.6, 12.8, 0.6, 'black_metal', tilt=-22.5, pivot=(1.0, 10.6))   # hammer spur
g.b(5.0, 9.6, 5.2, 5.7, 0.9, 'steel')                        # trigger guard
g.b(9.0, 9.6, 5.2, 7.2, 0.9, 'steel')
g.b(6.5, 7.2, 5.8, 7.2, 0.5, 'steel')                        # trigger
g.b(3.0, 4.4, 9.6, 10.3, 0.45, 'black_metal', z=-1.0)        # cylinder release
g.b(12.8, 14.0, 8.9, 9.6, 1.2, 'gunmetal')                   # ejector rod tip
g.sight = (4.9, 12.6, 0); g.grip = (3.2, 4.2); g.muzzle = (25.6, 10.7); g.bore_d = 0.9
g.support = (4.4, 3.0, -2.2); g.port = (8.0, 9.7, -1.6)

# ================================================================== SMGs
g = gun('mp5', 680, 'smg')
g.b(9.0, 27.0, 8.5, 11.5, 2.4, 'black_metal')                # receiver
g.round(22.0, 31.8, 11.0, 1.5, 'black_metal')                # cocking tube
g.b(23.8, 24.8, 10.6, 11.2, 0.6, 'black_metal', z=-1.4)      # cocking handle
g.b(25.0, 31.5, 7.8, 10.3, 2.5, 'polymer')                   # handguard
g.stripes(25.5, 31.0, 7.75, 7.85, 2.0, 'rubber', 6)
g.round(31.0, 34.0, 9.6, 0.8, 'black_metal')                 # barrel
g.b(31.8, 32.6, 10.0, 12.8, 0.3, 'black_metal', z=0.65)      # front sight hood
g.b(31.8, 32.6, 10.0, 12.8, 0.3, 'black_metal', z=-0.65)
g.b(31.8, 32.6, 12.6, 12.9, 1.6, 'black_metal')
g.b(32.0, 32.4, 10.6, 12.0, 0.3, 'black_metal')              # front post
g.b(33.0, 34.0, 8.9, 10.3, 1.1, 'black_metal')               # tri-lug
g.b(9.8, 11.4, 11.5, 11.95, 1.5, 'black_metal')              # rear drum sight (aperture at sight line)
g.b(9.8, 11.4, 11.95, 12.5, 0.35, 'black_metal', z=0.58)
g.b(9.8, 11.4, 11.95, 12.5, 0.35, 'black_metal', z=-0.58)
g.b(12.0, 20.0, 6.6, 8.5, 2.0, 'polymer')                    # trigger housing
g.b(12.2, 15.2, 1.6, 6.6, 2.2, 'polymer', tilt=-22.5, pivot=(13.7, 6.6))  # grip
g.b(15.0, 19.5, 5.2, 5.7, 1.0, 'polymer')
g.b(19.2, 19.8, 5.2, 6.6, 1.0, 'polymer')
g.b(16.2, 16.8, 5.8, 6.7, 0.5, 'black_metal')
g.b(12.5, 13.5, 8.0, 9.0, 2.5, 'black_metal')                # selector
g.b(19.8, 22.6, 7.2, 8.5, 2.0, 'black_metal')                # mag well
mp5_mag = g.chain(21.2, 7.4, 2.0, 1.5, [(4.6, 0), (2.2, 22.5)], 'black_metal', mag=True)   # slight curve at the bottom
g.b(17.0, 20.0, 10.6, 11.25, 0.6, 'steel', z=0.95)           # ejection port
g.b(6.0, 9.2, 8.6, 10.8, 1.8, 'polymer')                     # stock
g.b(0.0, 6.5, 5.0, 11.0, 2.0, 'polymer')
g.b(0.0, 0.6, 5.0, 11.0, 2.1, 'rubber')
g.b(2.0, 5.5, 6.2, 9.0, 2.05, 'rubber')                      # stock cut-out
g.sight = (10.6, 12.0, 0); g.grip = (13.7, 4.0); g.rail = (14.5, 11.5, 0)
g.muzzle = (34.0, 9.6); g.under = (28.5, 7.8); g.bore_d = 1.0
g.mag = mp5_mag
g.support = (28.5, 7.6, 0)

g = gun('uzi', 470, 'smg')
g.b(3.0, 22.0, 8.0, 11.0, 2.4, 'black_metal')                # receiver
g.stripes(5.0, 20.0, 11.0, 11.3, 2.0, 'gunmetal', 8, gap=0.6)
g.b(13.0, 14.0, 11.3, 12.1, 0.9, 'black_metal')              # cocking knob
g.round(22.0, 23.5, 9.6, 1.4, 'black_metal')                 # barrel nut
g.round(23.4, 24.2, 9.6, 0.8, 'black_metal')
g.b(20.5, 21.5, 11.0, 12.4, 0.35, 'black_metal', z=0.6)      # front sight ears
g.b(20.5, 21.5, 11.0, 12.4, 0.35, 'black_metal', z=-0.6)
g.b(20.85, 21.15, 11.0, 12.0, 0.3, 'black_metal')
g.b(4.5, 5.5, 11.0, 12.0, 1.4, 'black_metal')                # rear sight
g.b(4.6, 5.4, 11.7, 12.05, 0.35, 'rubber')
g.b(9.0, 12.6, 1.5, 8.0, 2.2, 'bakelite')                    # grip (mag inside)
g.stripes(9.2, 12.4, 2.0, 7.5, 2.3, 'wood_dark', 1, gap=0.0)
g.b(9.4, 12.2, -3.5, 1.5, 1.6, 'black_metal', mag=True)      # magazine
g.b(9.6, 12.0, 1.5, 7.8, 1.4, 'black_metal', only=True)
g.b(8.6, 9.1, 4.0, 7.0, 1.4, 'black_metal')                  # grip safety
g.b(12.6, 16.0, 4.8, 5.3, 1.0, 'black_metal')                # guard
g.b(15.5, 16.1, 4.8, 8.0, 1.0, 'black_metal')
g.b(13.2, 13.8, 5.5, 7.5, 0.5, 'steel')
g.b(16.0, 22.0, 7.0, 8.0, 2.4, 'bakelite')                   # lower handguard
g.b(0.0, 16.0, 7.0, 7.5, 0.4, 'black_metal', z=1.0)          # folded stock
g.b(0.0, 16.0, 7.0, 7.5, 0.4, 'black_metal', z=-1.0)
g.b(0.0, 1.0, 6.5, 8.6, 2.4, 'black_metal')
g.b(2.6, 3.1, 8.0, 11.0, 2.4, 'black_metal')
g.sight = (5.0, 11.9, 0); g.grip = (10.8, 4.5); g.rail = (11.0, 11.3, 0)
g.muzzle = (24.2, 9.6); g.bore_d = 0.8
g.mag = (9.4, 12.2, -3.5, 1.6, 0, 0, None)
g.support = (19.0, 6.8, 0)

g = gun('p90', 500, 'smg')
g.b(0.0, 21.0, 6.0, 9.5, 2.6, 'polymer')                     # body
g.b(0.0, 4.0, 3.5, 6.0, 2.6, 'polymer')                      # butt
g.b(0.0, 0.5, 3.5, 9.5, 2.7, 'rubber')
g.b(4.0, 8.5, 4.2, 6.0, 2.5, 'polymer')
g.b(8.0, 10.6, 2.0, 6.0, 2.4, 'polymer', tilt=-22.5, pivot=(9.3, 6.0))  # rear grip
g.b(8.0, 21.0, 2.0, 2.8, 2.2, 'polymer')                     # thumbhole bottom
g.b(14.0, 21.0, 2.8, 6.0, 2.4, 'polymer')                    # front grip
g.b(14.5, 17.5, 2.0, 5.5, 2.5, 'rubber')                     # finger groove
g.b(13.0, 13.6, 3.6, 5.5, 0.5, 'black_metal')                # trigger
g.b(4.0, 20.0, 9.5, 11.0, 2.4, 'glass', mag=True)            # translucent magazine
g.stripes(5.5, 18.5, 9.7, 10.5, 2.45, 'brass', 9, mag=True)            # visible rounds
g.b(15.0, 20.0, 11.0, 12.5, 1.6, 'black_metal')              # ring sight
g.b(15.0, 15.3, 11.3, 12.2, 1.2, 'glass')
g.b(19.0, 22.0, 5.0, 9.0, 2.2, 'polymer')                    # front body
g.round(21.0, 25.0, 7.1, 1.0, 'black_metal')                 # barrel/flash hider
g.b(17.0, 18.0, 6.5, 7.1, 2.9, 'black_metal')                # charging handles
g.sight = (15.2, 11.75, 0); g.grip = (9.3, 4.0); g.rail = (8.0, 11.0, 0)
g.muzzle = (25.0, 7.1); g.bore_d = 1.0
g.support = (17.5, 3.4, 0); g.mag_dir = (-0.35, 1.0)

# ================================================================== RIFLES
g = gun('ak47', 880, 'rifle')
g.b(0.0, 5.0, 5.0, 9.2, 2.0, 'wood')                         # buttstock
g.b(4.0, 9.5, 6.5, 10.0, 1.9, 'wood')
g.b(8.5, 10.0, 7.8, 10.6, 1.8, 'wood')
g.b(0.0, 0.4, 5.0, 9.2, 2.1, 'black_metal')                  # buttplate
g.b(9.0, 24.0, 8.0, 11.2, 2.3, 'black_metal')                # receiver
g.round(9.5, 23.5, 11.1, 1.9, 'black_metal')                 # rounded dust cover
g.stripes(10.5, 13.0, 10.9, 11.95, 1.95, 'gunmetal', 3)
g.b(24.0, 27.0, 10.9, 12.0, 1.6, 'black_metal')              # rear sight block
g.b(25.0, 26.5, 12.0, 12.6, 1.4, 'black_metal')              # rear sight leaf
g.b(25.3, 26.2, 12.3, 12.62, 0.35, 'rubber')                 # notch
g.b(24.0, 33.0, 8.2, 10.8, 2.5, 'wood')                      # lower handguard
g.b(26.5, 33.0, 10.8, 12.0, 1.8, 'wood_dark')                # upper handguard
g.round(33.0, 35.2, 11.3, 1.1, 'black_metal')                # gas tube
g.b(35.0, 36.5, 9.0, 12.0, 1.4, 'black_metal')               # gas block
g.round(33.0, 42.0, 9.9, 0.9, 'black_metal')                 # barrel
g.b(33.0, 41.0, 8.7, 9.1, 0.35, 'steel')                     # cleaning rod
g.b(39.5, 41.0, 10.3, 11.6, 1.0, 'black_metal')              # front sight base
g.b(39.7, 40.8, 11.4, 13.0, 0.3, 'black_metal', z=0.5)       # front sight ears
g.b(39.7, 40.8, 11.4, 13.0, 0.3, 'black_metal', z=-0.5)
g.b(40.1, 40.4, 11.4, 12.6, 0.25, 'black_metal')             # front post
g.round(41.5, 44.0, 9.9, 1.2, 'black_metal')                 # muzzle brake
g.b(21.4, 22.6, 10.0, 10.6, 0.8, 'steel', z=1.55)            # charging handle
g.b(12.0, 19.5, 9.6, 10.2, 0.3, 'black_metal', z=1.25)       # selector lever
g.b(14.0, 19.5, 5.8, 6.3, 0.9, 'black_metal')                # trigger guard
g.b(19.0, 19.6, 5.8, 8.0, 0.9, 'black_metal')
g.b(15.5, 16.2, 6.4, 8.0, 0.5, 'steel')
g.b(10.5, 13.5, 1.0, 8.0, 2.1, 'wood_dark', tilt=-22.5, pivot=(12.0, 8.0))  # pistol grip
ak_mag = g.chain(21.4, 8.2, 3.2, 1.6, [(3.4, 0), (4.2, 22.5)], 'bakelite', mag=True)   # curved magazine (gentler)
g.b(20.2, 22.6, 5.0, 5.4, 1.65, 'wood_dark')
g.b(22.6, 23.1, 7.9, 8.2, 1.7, 'black_metal')                # mag catch
g.sight = (25.75, 12.6, 0); g.grip = (12.0, 4.5); g.rail = (16.0, 11.6, 0)
g.muzzle = (44.0, 9.9); g.under = (30.0, 8.2); g.bore_d = 1.2
g.mag = ak_mag
g.support = (30.0, 8.0, 0)

g = gun('m4a1', 840, 'rifle')
g.b(0.0, 6.0, 6.5, 11.2, 2.0, 'polymer')                     # stock
g.b(0.0, 0.5, 6.5, 11.2, 2.1, 'rubber')
g.b(1.0, 5.0, 6.0, 7.0, 1.6, 'polymer')
g.round(4.0, 11.0, 9.9, 1.4, 'black_metal')                  # buffer tube
g.b(10.0, 24.0, 9.5, 11.8, 2.2, 'black_metal')               # upper receiver
g.b(10.0, 24.0, 11.8, 12.3, 1.6, 'black_metal')              # flat-top rail
g.stripes(10.3, 23.7, 12.2, 12.32, 1.65, 'rubber', 14)
g.b(11.0, 22.0, 7.6, 9.5, 2.1, 'black_metal')                # lower receiver
g.b(17.0, 21.0, 5.5, 7.6, 2.0, 'black_metal')                # mag well
g.b(12.0, 14.8, 2.0, 7.6, 2.0, 'polymer', tilt=-22.5, pivot=(13.4, 7.6))  # grip
g.b(14.5, 18.0, 6.2, 6.6, 0.8, 'black_metal')                # guard
g.b(15.3, 15.8, 6.6, 7.6, 0.4, 'steel')
g.b(9.5, 11.0, 11.2, 11.8, 1.6, 'black_metal')               # charging handle
g.b(10.5, 12.0, 12.3, 13.4, 1.2, 'black_metal')              # detachable rear sight
g.b(10.8, 11.7, 12.9, 13.25, 0.3, 'rubber')
g.b(24.0, 32.0, 8.6, 11.8, 2.4, 'black_metal')               # handguard
g.stripes(24.5, 31.5, 8.7, 11.6, 2.48, 'gunmetal', 7)
g.b(24.0, 31.0, 11.8, 12.3, 1.6, 'black_metal')              # handguard rail
g.b(23.8, 24.4, 8.4, 12.0, 2.6, 'black_metal')               # delta ring
g.b(31.0, 32.2, 10.6, 12.2, 1.0, 'black_metal')              # A-frame front sight
g.b(31.0, 32.2, 12.2, 13.4, 0.25, 'black_metal', z=0.45)
g.b(31.0, 32.2, 12.2, 13.4, 0.25, 'black_metal', z=-0.45)
g.b(31.4, 31.7, 12.2, 13.0, 0.25, 'black_metal')
g.round(32.0, 39.5, 10.0, 0.8, 'black_metal')                # barrel
g.round(39.5, 42.0, 10.0, 1.1, 'black_metal')                # flash hider
g.stripes(39.8, 41.8, 9.4, 10.6, 1.15, 'rubber', 3)
m4_mag = g.chain(19.0, 5.6, 3.4, 1.6, [(6.4, 0)], 'tan', mag=True)   # straight PMAG
g.b(17.4, 20.6, 5.5, 7.4, 1.5, 'tan', only=True)   # PMAG
g.b(15.0, 19.0, 10.0, 10.8, 0.4, 'gunmetal', z=1.15)         # ejection port cover
g.b(18.5, 19.5, 10.4, 11.0, 0.6, 'black_metal', z=1.3)       # forward assist
g.sight = (11.25, 13.0, 0); g.grip = (13.4, 4.8); g.rail = (17.0, 12.3, 0)
g.muzzle = (42.0, 10.0); g.under = (28.0, 8.6); g.bore_d = 1.1
g.mag = m4_mag
g.support = (28.0, 8.4, 0)

g = gun('aug', 790, 'rifle')
g.b(0.0, 24.0, 4.5, 10.5, 2.6, 'od_green')                   # stock body
g.round(0.5, 10.0, 10.2, 2.2, 'od_green')
g.b(0.0, 0.6, 4.5, 10.5, 2.7, 'rubber')
g.b(6.4, 9.6, -2.0, 4.6, 1.6, 'glass', mag=True)             # translucent magazine
g.stripes(6.8, 9.2, 0.0, 4.4, 1.65, 'brass', 1, gap=0.4, mag=True)
g.b(11.6, 14.1, 0.0, 4.5, 2.0, 'od_green', tilt=-22.5, pivot=(12.8, 4.5))  # pistol grip
g.b(11.0, 21.0, -0.6, 0.4, 2.0, 'od_green')                  # enclosed guard bottom
g.b(18.0, 20.5, -1.2, 4.5, 2.0, 'od_green', tilt=-22.5, pivot=(19.2, 4.5))  # fore grip
g.b(14.6, 15.2, 2.0, 3.6, 0.4, 'black_metal')                # trigger
g.b(20.0, 27.0, 7.5, 10.5, 2.2, 'black_metal')               # barrel housing
g.round(24.0, 36.0, 9.1, 0.9, 'black_metal')                 # barrel
g.round(36.0, 39.5, 9.1, 1.2, 'black_metal')                 # flash hider
g.b(14.0, 26.0, 10.5, 11.5, 1.4, 'black_metal')              # scope base / carry handle
g.round(15.0, 25.0, 12.25, 1.5, 'black_metal')               # scope tube
g.round(23.5, 25.5, 12.25, 1.9, 'black_metal')               # objective
g.round(14.5, 16.0, 12.25, 1.8, 'black_metal')               # eyepiece
g.b(25.45, 25.55, 11.5, 13.0, 1.5, 'glass')
g.b(14.42, 14.5, 11.5, 13.0, 1.4, 'glass')
g.b(22.0, 23.0, 9.0, 9.6, 0.6, 'black_metal', z=-1.4)        # charging handle
g.sight = (14.5, 12.25, 0); g.grip = (12.8, 3.0)
g.muzzle = (39.5, 9.1); g.under = (31.0, 8.6); g.bore_d = 1.2
g.mag = (6.4, 9.6, -2.0, 1.6, 0, 0, None)
g.support = (19.4, 1.5, 0)

# ================================================================== SHOTGUNS
g = gun('remington_870', 1000, 'shotgun')
g.b(0.0, 8.0, 5.5, 10.0, 2.0, 'wood')                        # stock
g.b(7.0, 13.5, 7.0, 10.4, 1.8, 'wood')
g.b(0.0, 0.6, 5.5, 10.0, 2.1, 'rubber')
g.b(13.0, 23.0, 7.5, 11.0, 2.2, 'black_metal')               # receiver
g.b(13.5, 22.5, 11.0, 11.3, 1.8, 'black_metal')
g.b(14.0, 20.0, 7.0, 7.5, 1.6, 'black_metal')                # trigger plate
g.b(15.0, 19.0, 6.3, 6.7, 0.8, 'black_metal')                # guard
g.b(18.6, 19.1, 6.3, 7.1, 0.8, 'black_metal')
g.b(16.0, 16.5, 6.6, 7.1, 0.4, 'steel')
g.round(23.0, 46.0, 10.5, 1.0, 'black_metal')                # barrel
g.b(23.0, 45.5, 11.0, 11.3, 0.5, 'black_metal')              # vent rib
g.b(45.0, 45.4, 11.3, 11.7, 0.35, 'brass')                   # bead
g.round(23.0, 41.0, 9.1, 1.3, 'black_metal')                 # magazine tube
g.round(41.0, 42.5, 9.1, 1.4, 'gunmetal')                    # cap
g.b(26.0, 34.0, 7.8, 10.2, 1.9, 'wood')                      # pump forend
g.stripes(26.5, 33.5, 7.7, 10.3, 1.95, 'wood_dark', 7)
g.b(16.0, 20.0, 9.5, 10.5, 0.4, 'gunmetal', z=1.15)          # ejection port
g.sight = (14.0, 11.5, 0); g.grip = (12.0, 8.0); g.rail = (18.0, 11.3, 0)
g.muzzle = (46.0, 10.5); g.bore_d = 1.0
g.mag = (41.0, 43.5, 8.4, 1.4, 0, 0, None)
g.support = (30.0, 7.6, 0); g.port = (17.5, 7.0, 0)

g = gun('benelli_m4', 1010, 'shotgun')
g.b(0.0, 11.0, 6.0, 10.6, 2.0, 'polymer')                    # stock
g.b(0.0, 0.6, 6.0, 10.6, 2.1, 'rubber')
g.b(3.0, 9.0, 6.8, 8.6, 2.05, 'rubber')
g.b(10.0, 13.0, 7.6, 10.4, 1.8, 'polymer')
g.b(12.0, 14.8, 3.0, 7.6, 2.0, 'polymer', tilt=-22.5, pivot=(13.4, 7.6))  # grip
g.b(12.0, 22.0, 7.6, 11.0, 2.2, 'black_metal')               # receiver
g.b(12.5, 21.5, 11.0, 11.5, 1.4, 'black_metal')              # rail
g.stripes(12.7, 21.3, 11.4, 11.52, 1.45, 'rubber', 9)
g.b(13.0, 14.5, 11.5, 12.8, 1.6, 'black_metal')              # ghost ring
g.b(13.2, 14.3, 12.0, 12.5, 1.65, 'rubber')
g.b(14.5, 18.5, 6.4, 6.9, 0.8, 'black_metal')                # guard
g.b(18.0, 18.6, 6.4, 7.6, 0.8, 'black_metal')
g.b(15.5, 16.0, 6.8, 7.6, 0.4, 'steel')
g.b(22.0, 32.0, 7.8, 10.6, 2.3, 'polymer')                   # forend
g.b(32.0, 33.5, 8.0, 10.2, 1.8, 'black_metal')               # gas pistons
g.round(22.0, 46.0, 10.45, 0.9, 'black_metal')               # barrel
g.b(44.0, 45.0, 10.9, 12.4, 0.35, 'black_metal')             # front blade
g.b(44.0, 45.0, 10.9, 12.6, 0.25, 'black_metal', z=0.55)
g.b(44.0, 45.0, 10.9, 12.6, 0.25, 'black_metal', z=-0.55)
g.round(22.0, 40.0, 9.1, 1.2, 'black_metal')                 # mag tube
g.round(40.0, 41.5, 9.1, 1.3, 'gunmetal')
g.b(18.0, 19.0, 9.2, 9.8, 0.8, 'steel', z=1.4)               # charging handle
g.sight = (13.75, 12.25, 0); g.grip = (13.4, 5.0); g.rail = (17.0, 11.5, 0)
g.muzzle = (46.0, 10.45); g.bore_d = 0.9
g.mag = (40.0, 42.5, 8.4, 1.3, 0, 0, None)
g.support = (27.0, 7.6, 0); g.port = (16.5, 7.6, 0)

g = gun('double_barrel', 1100, 'shotgun')
g.b(0.0, 9.0, 4.0, 9.0, 2.0, 'wood')                         # buttstock (drop at comb)
g.b(8.0, 14.0, 6.6, 9.4, 1.7, 'wood')                        # straight English wrist
g.b(0.0, 5.0, 9.0, 9.5, 1.8, 'wood')                         # comb
g.b(0.0, 0.5, 4.0, 9.5, 2.1, 'wood_dark')                    # butt plate
g.stripes(9.0, 13.0, 9.35, 9.45, 1.72, 'wood_dark', 6)       # checkering
g.b(13.5, 19.2, 7.4, 10.8, 2.4, 'steel')                     # action (colour case hardened)
g.b(12.6, 14.4, 10.45, 10.8, 0.8, 'black_metal')             # top lever
g.b(14.0, 18.6, 7.0, 7.4, 1.4, 'steel')                      # trigger plate
g.b(14.0, 18.6, 5.5, 6.0, 0.8, 'black_metal')                # guard
g.b(18.0, 18.6, 5.5, 7.4, 0.8, 'black_metal')
g.b(14.0, 14.5, 5.5, 7.0, 0.8, 'black_metal')
g.b(15.2, 15.7, 6.0, 7.2, 0.4, 'steel', z=0.3)               # front trigger (right barrel)
g.b(16.4, 16.9, 6.0, 7.2, 0.4, 'steel', z=-0.3)              # rear trigger (left barrel)
g.b(14.6, 15.4, 10.8, 10.95, 0.5, 'steel')                   # safety
g.b(18.8, 20.0, 7.6, 9.4, 2.2, 'steel')                      # hinge knuckle
g.round(19.2, 47.0, 9.7, 1.1, 'black_metal', z=0.56, mag=True)  # right barrel
g.round(19.2, 47.0, 9.7, 1.1, 'black_metal', z=-0.56, mag=True)        # left barrel
g.b(19.2, 46.8, 10.05, 10.55, 0.7, 'black_metal', mag=True)            # top rib
g.b(19.2, 46.8, 8.9, 9.4, 0.7, 'black_metal', mag=True)                # bottom rib
g.b(46.0, 46.4, 10.55, 10.95, 0.35, 'brass', mag=True)                 # bead
g.b(46.95, 47.05, 9.3, 10.1, 0.75, 'rubber', z=0.56, mag=True)  # bores
g.b(46.95, 47.05, 9.3, 10.1, 0.75, 'rubber', z=-0.56, mag=True)
g.b(20.0, 29.0, 7.8, 9.3, 1.9, 'wood', mag=True)                       # splinter forend
g.b(20.0, 21.2, 7.6, 8.4, 1.5, 'steel', mag=True)                      # forend iron
g.stripes(22.0, 28.0, 7.75, 7.85, 1.6, 'wood_dark', 6, mag=True)
g.sight = (13.6, 11.1, 0); g.grip = (11.0, 8.2); g.muzzle = (47.0, 9.7); g.bore_d = 1.0
g.support = (24.5, 7.8, 0); g.port = (19.6, 9.7, 0); g.hinge = (19.4, 8.2)

# ================================================================== SNIPERS
g = gun('svd', 1225, 'sniper')
g.b(0.0, 6.0, 4.5, 10.0, 1.8, 'wood')                        # skeleton stock
g.b(0.0, 0.5, 4.5, 10.0, 1.9, 'rubber')
g.b(3.0, 12.5, 9.0, 10.4, 1.6, 'wood')                       # top comb
g.b(5.0, 11.0, 5.5, 6.5, 1.6, 'wood')                        # lower bar
g.b(3.0, 8.0, 10.4, 11.0, 1.7, 'wood_dark')                  # cheek rest
g.b(10.0, 12.5, 4.0, 9.0, 1.8, 'wood', tilt=-22.5, pivot=(11.2, 9.0))  # thumbhole grip
g.b(12.0, 24.0, 8.0, 11.0, 2.0, 'black_metal')               # receiver
g.round(12.5, 23.5, 10.9, 1.8, 'black_metal')
g.b(14.0, 18.0, 6.0, 6.5, 0.8, 'black_metal')                # guard
g.b(17.5, 18.1, 6.0, 8.0, 0.8, 'black_metal')
g.b(15.0, 15.5, 6.5, 8.0, 0.4, 'steel')
g.b(18.5, 21.5, 4.4, 8.0, 1.6, 'black_metal', mag=True)      # 10 rd magazine
g.b(18.7, 21.7, 3.0, 4.6, 1.6, 'black_metal', tilt=22.5, pivot=(20.2, 4.6), mag=True)
g.b(24.0, 33.0, 8.2, 11.6, 2.2, 'wood')                      # handguard
g.stripes(25.0, 32.0, 10.6, 11.0, 2.25, 'black_metal', 4, gap=0.3)
g.b(33.0, 35.0, 9.5, 12.0, 1.3, 'black_metal')               # gas block
g.round(33.0, 44.0, 9.85, 0.85, 'black_metal')               # barrel
g.round(44.0, 46.0, 9.85, 1.0, 'black_metal')                # flash hider
g.stripes(44.2, 45.8, 9.3, 10.4, 1.05, 'rubber', 3)
g.b(41.6, 42.4, 10.3, 12.0, 0.6, 'black_metal')              # front sight
g.b(14.0, 21.0, 11.0, 12.2, 0.8, 'black_metal', z=-0.9)      # PSO-1 side mount
g.round(12.0, 24.0, 12.9, 1.3, 'black_metal', z=-1.0)        # PSO-1 tube
g.round(10.8, 13.0, 12.9, 1.6, 'rubber', z=-1.0)             # eyepiece / eye cup
g.round(21.5, 24.0, 12.9, 1.7, 'black_metal', z=-1.0)        # objective
g.b(17.0, 18.2, 13.5, 14.3, 0.9, 'black_metal', z=-1.0)      # turrets
g.b(17.0, 18.2, 12.4, 13.4, 0.7, 'black_metal', z=-1.7)
g.b(24.0, 24.08, 12.3, 13.5, 1.2, 'glass', z=-1.0)
g.b(10.72, 10.8, 12.3, 13.5, 1.2, 'glass', z=-1.0)
g.sight = (10.8, 12.9, -1.0); g.grip = (11.2, 7.0)
g.muzzle = (46.0, 9.85); g.bore_d = 1.0
g.mag = (18.5, 21.5, 3.0, 1.6, 0, 0, None)
g.support = (28.5, 8.0, 0)

g = gun('m24', 1092, 'sniper')
g.b(0.0, 10.0, 5.0, 10.6, 2.0, 'od_green')                   # stock
g.b(0.0, 0.6, 5.0, 10.6, 2.1, 'rubber')
g.b(9.0, 15.0, 6.5, 10.5, 1.8, 'od_green')                   # wrist
g.b(11.0, 15.0, 4.6, 7.0, 1.8, 'od_green', tilt=-22.5, pivot=(13.0, 7.0))
g.b(15.0, 33.0, 7.6, 10.4, 2.2, 'od_green')                  # forend
g.b(28.0, 33.0, 7.9, 10.4, 2.25, 'polymer')
g.b(15.0, 24.0, 10.4, 11.8, 1.6, 'black_metal')              # action
g.b(14.0, 15.0, 10.6, 11.6, 1.1, 'black_metal')              # bolt shroud
g.b(17.0, 17.6, 10.6, 11.2, 1.4, 'black_metal', z=1.4)       # bolt handle
g.b(16.8, 17.8, 9.8, 10.8, 0.9, 'black_metal', z=2.3)        # bolt knob
g.b(19.0, 23.0, 7.0, 7.6, 1.4, 'black_metal')                # floorplate
g.b(16.0, 19.5, 5.8, 6.3, 0.8, 'black_metal')                # guard
g.b(19.0, 19.6, 5.8, 7.6, 0.8, 'black_metal')
g.b(17.0, 17.5, 6.3, 7.6, 0.4, 'steel')
g.round(24.0, 40.0, 10.75, 1.1, 'black_metal')               # heavy barrel
g.round(40.0, 46.0, 10.75, 0.9, 'black_metal')
g.b(18.5, 19.5, 11.8, 12.8, 1.4, 'black_metal')              # scope rings
g.b(22.0, 23.0, 11.8, 12.8, 1.4, 'black_metal')
g.round(15.0, 27.0, 13.2, 1.2, 'black_metal')                # scope tube
g.round(25.0, 29.0, 13.2, 1.9, 'black_metal')                # objective bell
g.round(13.5, 16.5, 13.2, 1.7, 'black_metal')                # eyepiece
g.b(19.8, 21.2, 13.8, 14.8, 1.0, 'black_metal')              # elevation turret
g.b(19.8, 21.2, 12.7, 13.7, 0.9, 'black_metal', z=1.0)       # windage turret
g.b(29.0, 29.08, 12.4, 14.0, 1.6, 'glass')
g.b(13.42, 13.5, 12.5, 13.9, 1.4, 'glass')
g.b(30.0, 36.0, 7.0, 7.5, 0.4, 'black_metal', z=0.6)         # folded bipod
g.b(30.0, 36.0, 7.0, 7.5, 0.4, 'black_metal', z=-0.6)
g.b(29.0, 30.5, 7.0, 7.6, 1.8, 'black_metal')
g.sight = (13.5, 13.2, 0); g.grip = (13.0, 6.0)
g.muzzle = (46.0, 10.75); g.bore_d = 1.0
g.support = (26.0, 7.4, 0); g.port = (20.0, 11.8, 0.9)

g = gun('mosin_nagant', 1232, 'sniper')
g.b(0.0, 12.0, 4.6, 9.6, 1.8, 'wood')                        # buttstock
g.b(0.0, 0.4, 4.6, 9.6, 1.9, 'steel')                        # steel butt plate
g.b(11.0, 17.5, 6.6, 9.8, 1.6, 'wood')                       # wrist
g.b(17.0, 40.0, 7.4, 9.6, 1.8, 'wood')                       # forestock
g.b(22.5, 38.6, 9.6, 10.6, 1.4, 'wood_dark')                 # upper handguard
g.b(28.8, 29.5, 7.2, 10.85, 1.95, 'black_metal')             # barrel bands
g.b(38.5, 39.2, 7.2, 10.85, 1.95, 'black_metal')
g.b(6.0, 7.0, 6.5, 7.5, 1.85, 'black_metal')                 # sling slot
g.round(16.5, 22.6, 9.95, 1.5, 'black_metal')                # receiver
g.b(17.5, 21.6, 5.6, 7.4, 1.5, 'black_metal')                # magazine box
g.b(15.0, 17.5, 5.6, 6.0, 0.8, 'black_metal')                # trigger guard
g.b(14.8, 15.3, 5.6, 7.4, 0.8, 'black_metal')
g.b(16.2, 16.7, 6.0, 7.4, 0.4, 'steel')                      # trigger
g.round(13.2, 16.6, 9.85, 1.0, 'steel')                      # bolt body / cocking knob
g.b(12.8, 13.4, 9.4, 10.3, 1.2, 'steel')
g.b(17.0, 17.6, 9.4, 10.0, 2.2, 'steel', z=1.5)              # straight bolt handle
g.b(16.8, 17.8, 9.2, 10.2, 1.0, 'steel', z=2.7)              # bolt knob
g.round(22.6, 46.0, 9.95, 0.85, 'black_metal')               # barrel
g.b(40.0, 45.0, 9.15, 9.4, 0.3, 'steel')                     # cleaning rod
g.b(23.0, 26.2, 10.5, 11.1, 1.0, 'black_metal')              # tangent sight base
g.b(24.4, 25.6, 11.1, 11.45, 0.8, 'black_metal')             # sight leaf
g.b(24.4, 25.6, 11.45, 11.85, 0.25, 'black_metal', z=0.3)    # notch ears
g.b(24.4, 25.6, 11.45, 11.85, 0.25, 'black_metal', z=-0.3)
g.b(44.8, 45.8, 10.3, 11.7, 0.22, 'black_metal', z=0.45)     # hooded front sight
g.b(44.8, 45.8, 10.3, 11.7, 0.22, 'black_metal', z=-0.45)
g.b(44.8, 45.8, 11.6, 11.8, 1.1, 'black_metal')
g.b(45.1, 45.5, 10.3, 11.55, 0.25, 'black_metal')            # front post
g.sight = (25.0, 11.6, 0); g.grip = (13.5, 7.8)
g.muzzle = (46.0, 9.95); g.bore_d = 0.9
g.support = (31.0, 7.6, 0); g.port = (19.5, 10.8, 0.5)

g = gun('barrett_m82', 1448, 'sniper')
g.b(9.0, 30.0, 8.0, 11.5, 2.6, 'gunmetal')                   # upper receiver
g.stripes(20.0, 29.0, 8.4, 11.1, 2.65, 'black_metal', 5, gap=0.35)
g.b(6.0, 26.0, 6.5, 8.0, 2.4, 'gunmetal')                    # lower receiver
g.b(3.0, 9.0, 7.0, 11.0, 2.4, 'gunmetal')                    # rear
g.b(0.0, 3.0, 5.5, 10.8, 2.3, 'rubber')                      # recoil pad
g.b(3.0, 8.0, 11.0, 11.6, 1.6, 'rubber')                     # cheek pad
g.b(4.0, 5.0, 3.5, 7.0, 0.8, 'black_metal')                  # monopod
g.b(3.6, 5.4, 3.0, 3.5, 1.2, 'rubber')
g.b(12.0, 14.6, 2.3, 6.5, 2.0, 'rubber', tilt=-22.5, pivot=(13.3, 6.5))  # grip
g.b(14.4, 18.0, 5.0, 5.5, 0.9, 'black_metal')                # guard
g.b(17.6, 18.2, 5.0, 6.5, 0.9, 'black_metal')
g.b(15.2, 15.8, 5.5, 6.5, 0.5, 'steel')
g.b(19.0, 23.0, 2.5, 6.5, 2.0, 'gunmetal', mag=True)         # magazine
g.b(19.2, 22.8, 2.2, 2.6, 2.1, 'black_metal', mag=True)
g.b(26.0, 33.0, 8.4, 11.2, 2.2, 'gunmetal')                  # barrel shroud
g.stripes(26.5, 32.5, 9.2, 10.4, 2.25, 'rubber', 4, gap=0.45)
g.round(30.0, 42.0, 9.7, 1.4, 'black_metal')                 # fluted barrel
g.b(41.0, 46.0, 8.4, 11.0, 2.2, 'black_metal')               # muzzle brake
g.b(42.0, 43.0, 8.6, 10.8, 2.3, 'rubber')
g.b(44.0, 45.0, 8.6, 10.8, 2.3, 'rubber')
g.b(27.0, 36.0, 7.8, 8.4, 0.4, 'black_metal', z=0.9)         # bipod folded
g.b(27.0, 36.0, 7.8, 8.4, 0.4, 'black_metal', z=-0.9)
g.b(27.0, 28.5, 8.0, 9.0, 2.5, 'black_metal')
g.b(9.0, 28.0, 11.5, 12.0, 1.4, 'black_metal')               # rail
g.b(14.0, 15.0, 12.0, 12.8, 1.6, 'black_metal')              # rings
g.b(19.0, 20.0, 12.0, 12.8, 1.6, 'black_metal')
g.round(11.0, 23.0, 13.4, 1.3, 'black_metal')                # scope
g.round(21.5, 25.0, 13.4, 2.0, 'black_metal')
g.round(9.5, 12.0, 13.4, 1.8, 'black_metal')
g.b(16.0, 17.4, 14.0, 15.0, 1.0, 'black_metal')
g.b(25.0, 25.08, 12.6, 14.2, 1.7, 'glass')
g.b(9.42, 9.5, 12.7, 14.1, 1.5, 'glass')
g.b(22.0, 23.5, 10.0, 10.8, 0.8, 'steel', z=1.6)             # charging handle
g.sight = (9.5, 13.4, 0); g.grip = (13.3, 4.5)
g.muzzle = (46.0, 9.7); g.bore_d = 1.4
g.support = (30.0, 8.2, 0)

# ================================================================== LMGs
g = gun('m249', 1040, 'lmg')
g.b(0.0, 9.0, 6.0, 10.8, 2.0, 'polymer')                     # stock
g.b(0.0, 0.6, 6.0, 10.8, 2.1, 'rubber')
g.b(2.0, 7.0, 7.0, 9.4, 2.05, 'rubber')
g.b(9.0, 25.0, 7.6, 11.5, 2.4, 'black_metal')                # receiver
g.b(13.0, 23.0, 11.5, 12.5, 2.2, 'black_metal')              # feed cover
g.b(14.0, 22.0, 12.5, 12.9, 1.4, 'black_metal')              # rail
g.stripes(14.2, 21.8, 12.8, 12.92, 1.45, 'rubber', 8)
g.b(22.8, 24.2, 12.5, 13.8, 1.2, 'black_metal')              # rear sight
g.b(23.0, 24.0, 13.15, 13.45, 1.25, 'rubber')
g.b(12.5, 15.3, 2.2, 7.6, 2.0, 'polymer', tilt=-22.5, pivot=(13.9, 7.6))  # grip
g.b(15.0, 18.0, 5.8, 6.3, 0.9, 'black_metal')
g.b(15.8, 16.3, 6.3, 7.6, 0.4, 'steel')
g.b(16.0, 22.0, 1.0, 7.6, 2.8, 'od_green', z=-0.3, mag=True)  # ammo pouch
g.b(16.5, 21.5, 0.8, 1.2, 2.6, 'od_green', z=-0.3, mag=True)
g.stripes(16.6, 21.4, 4.0, 4.4, 2.85, 'black_metal', 1, z=-0.3, gap=1.0, mag=True)
g.b(19.0, 21.0, 7.6, 10.2, 0.6, 'brass', z=-1.5, mag=True)   # ammo belt
g.b(25.0, 31.0, 8.0, 10.6, 2.2, 'polymer')                   # handguard
g.round(25.0, 36.0, 8.1, 1.0, 'black_metal')                 # gas cylinder
g.round(25.0, 44.0, 9.5, 0.9, 'black_metal')                 # barrel
g.b(27.0, 27.5, 10.0, 11.6, 0.4, 'black_metal')              # barrel carry handle
g.b(30.5, 31.0, 10.0, 11.6, 0.4, 'black_metal')
g.b(26.5, 31.5, 11.6, 12.1, 0.5, 'black_metal')
g.b(40.5, 41.5, 10.0, 12.6, 0.6, 'black_metal')              # front sight
g.b(40.85, 41.15, 12.6, 13.3, 0.25, 'black_metal')
g.round(44.0, 46.0, 9.5, 1.1, 'black_metal')                 # flash hider
g.b(33.0, 43.0, 7.4, 7.9, 0.35, 'black_metal', z=0.6)        # bipod
g.b(33.0, 43.0, 7.4, 7.9, 0.35, 'black_metal', z=-0.6)
g.sight = (23.5, 13.3, 0); g.grip = (13.9, 5.0); g.rail = (18.0, 12.9, 0)
g.muzzle = (46.0, 9.5); g.bore_d = 1.1
g.support = (28.0, 7.8, 0)

g = gun('pkm', 1173, 'lmg')
g.b(0.0, 1.5, 5.5, 10.4, 1.8, 'wood_dark')                   # skeleton stock
g.b(0.0, 9.0, 9.0, 10.4, 1.7, 'wood_dark')
g.b(0.0, 8.0, 5.5, 6.6, 1.7, 'wood_dark')
g.b(7.0, 9.0, 6.0, 9.4, 1.7, 'wood_dark')
g.b(0.0, 0.4, 5.5, 10.4, 1.9, 'black_metal')
g.b(9.0, 25.0, 8.0, 11.4, 2.2, 'black_metal')                # receiver
g.b(13.0, 22.0, 11.4, 12.2, 2.0, 'black_metal')              # feed cover
g.b(20.5, 22.0, 12.2, 13.0, 1.2, 'black_metal')              # rear sight
g.b(20.8, 21.7, 12.65, 13.02, 0.3, 'rubber')
g.b(11.0, 13.6, 2.5, 8.0, 2.0, 'wood_dark', tilt=-22.5, pivot=(12.3, 8.0))  # grip
g.b(13.5, 17.0, 6.0, 6.5, 0.9, 'black_metal')
g.b(14.3, 14.8, 6.5, 8.0, 0.4, 'steel')
g.b(15.0, 21.0, 2.0, 8.0, 2.2, 'gunmetal', z=0.4, mag=True)  # ammo box
g.b(15.2, 20.8, 7.6, 8.0, 2.3, 'od_green', z=0.4, mag=True)
g.b(16.5, 18.5, 8.0, 10.5, 0.5, 'brass', z=1.4, mag=True)    # belt
g.round(25.0, 37.0, 8.3, 1.0, 'black_metal')                 # gas cylinder
g.round(25.0, 44.0, 9.8, 1.0, 'black_metal')                 # fluted barrel
g.stripes(28.0, 40.0, 9.25, 10.35, 1.05, 'gunmetal', 6)
g.b(26.0, 28.0, 10.3, 12.5, 0.4, 'black_metal')              # carry handle
g.b(25.5, 30.0, 12.5, 13.0, 0.6, 'wood_dark')
g.b(41.0, 42.5, 10.3, 12.2, 1.0, 'black_metal')              # front sight block
g.b(41.6, 41.9, 12.2, 12.8, 0.25, 'black_metal')
g.round(44.0, 46.0, 9.8, 1.2, 'black_metal')                 # flash hider
g.b(35.0, 43.0, 7.3, 7.8, 0.35, 'black_metal', z=0.6)        # bipod
g.b(35.0, 43.0, 7.3, 7.8, 0.35, 'black_metal', z=-0.6)
g.sight = (21.25, 12.8, 0); g.grip = (12.3, 5.0); g.rail = (17.0, 12.2, 0)
g.muzzle = (46.0, 9.8); g.bore_d = 1.2
g.support = (30.0, 7.6, 0)


# ================================================================== STAGE 2 GUNS
g = gun('mp7', 540, 'smg')
g.b(0.0, 0.5, 5.6, 11.0, 2.9, 'rubber')                      # butt pad
g.b(0.5, 1.4, 5.6, 11.0, 2.8, 'polymer')                     # butt plate
g.b(0.5, 10.0, 9.1, 9.7, 0.45, 'black_metal', z=1.3)         # collapsed stock rods
g.b(0.5, 10.0, 9.1, 9.7, 0.45, 'black_metal', z=-1.3)
g.b(4.6, 6.2, 8.0, 11.2, 2.3, 'polymer')                     # receiver end cap
g.b(6.0, 22.0, 8.6, 11.2, 2.3, 'polymer')                    # upper receiver
g.b(6.0, 22.0, 11.2, 11.7, 1.5, 'black_metal')               # full length top rail
g.stripes(6.2, 21.8, 11.6, 11.72, 1.55, 'rubber', 14)
g.b(6.5, 7.7, 11.7, 12.7, 1.2, 'black_metal')                # flip-up rear sight
g.b(6.7, 7.5, 12.35, 12.72, 0.35, 'rubber')
g.b(20.6, 21.6, 11.7, 12.6, 1.0, 'black_metal')              # flip-up front sight
g.b(20.95, 21.25, 12.5, 13.0, 0.3, 'black_metal')
g.b(5.2, 6.2, 10.1, 11.0, 1.9, 'black_metal')                # T-charging handle
g.b(8.0, 17.0, 6.8, 8.6, 2.1, 'polymer')                     # lower receiver
g.b(9.0, 10.0, 7.9, 8.5, 2.35, 'black_metal')                # selector
g.b(9.0, 12.6, 1.6, 6.8, 2.3, 'polymer', tilt=-22.5, pivot=(10.8, 6.8))   # grip (magazine inside)
g.b(9.3, 12.3, -2.4, 1.7, 1.7, 'black_metal', tilt=-22.5, pivot=(10.8, 6.8), mag=True)  # 40 rd magazine
g.b(9.2, 12.4, -2.8, -2.3, 1.9, 'black_metal', tilt=-22.5, pivot=(10.8, 6.8), mag=True)
g.b(9.5, 12.1, 1.7, 6.6, 1.5, 'black_metal', tilt=-22.5, pivot=(10.8, 6.8), only=True)
g.b(12.4, 16.0, 5.0, 5.5, 1.0, 'polymer')                    # trigger guard
g.b(15.5, 16.1, 5.0, 6.8, 1.0, 'polymer')
g.b(13.3, 13.8, 5.6, 6.8, 0.45, 'steel')                     # trigger
g.b(16.0, 22.0, 7.6, 8.6, 2.2, 'polymer')                    # front lower
g.b(17.0, 21.6, 7.0, 7.6, 1.4, 'polymer')                    # folded fore grip
g.b(17.4, 21.0, 8.8, 9.4, 2.35, 'black_metal')               # side rails
g.round(22.0, 25.2, 9.6, 0.9, 'black_metal')                 # barrel
g.round(25.0, 26.0, 9.6, 1.1, 'black_metal')                 # muzzle thread cap
g.b(14.0, 17.0, 9.8, 10.6, 0.5, 'gunmetal', z=1.1)           # ejection port
g.sight = (7.1, 12.6, 0); g.grip = (10.8, 4.2); g.rail = (14.0, 11.7, 0)
g.muzzle = (26.0, 9.6); g.under = (19.3, 7.0); g.bore_d = 0.9
g.mag = (9.3, 12.3, -2.4, 1.7, 0, -22.5, (10.8, 6.8))
g.support = (19.3, 7.0, 0)

g = gun('ak74', 943, 'rifle')
g.b(0.0, 5.0, 5.0, 9.2, 2.0, 'polymer')                      # AK-74M solid polymer stock
g.b(4.0, 9.5, 6.5, 10.0, 1.9, 'polymer')
g.b(8.5, 10.0, 7.8, 10.6, 1.8, 'polymer')
g.b(0.0, 0.5, 5.0, 9.2, 2.1, 'rubber')                       # butt pad
g.b(1.5, 4.0, 6.5, 8.0, 2.05, 'rubber')                      # stock cut-out
g.b(9.0, 24.0, 8.0, 11.2, 2.3, 'black_metal')                # receiver
g.round(9.5, 23.5, 11.1, 1.9, 'black_metal')                 # ribbed dust cover
g.stripes(10.5, 13.0, 10.9, 11.95, 1.95, 'gunmetal', 3)
g.b(12.0, 19.0, 9.0, 10.4, 0.5, 'black_metal', z=-1.35)      # side optic rail (left)
g.b(24.0, 27.0, 10.9, 12.0, 1.6, 'black_metal')              # rear sight block
g.b(25.0, 26.5, 12.0, 12.6, 1.4, 'black_metal')
g.b(25.3, 26.2, 12.3, 12.62, 0.35, 'rubber')
g.b(24.0, 33.0, 8.2, 10.8, 2.5, 'polymer')                   # ribbed polymer handguard
g.stripes(25.0, 32.5, 8.15, 8.3, 2.0, 'rubber', 6)
g.b(26.5, 33.0, 10.8, 12.0, 1.8, 'polymer')
g.round(33.0, 35.2, 11.3, 1.1, 'black_metal')                # gas tube
g.b(35.0, 36.5, 9.0, 12.0, 1.4, 'black_metal')               # 90 deg gas block
g.round(33.0, 41.5, 9.9, 0.85, 'black_metal')                # barrel
g.b(33.0, 40.5, 8.7, 9.1, 0.35, 'steel')                     # cleaning rod
g.b(39.0, 40.5, 10.3, 11.6, 1.0, 'black_metal')              # front sight
g.b(39.2, 40.3, 11.4, 13.0, 0.3, 'black_metal', z=0.5)
g.b(39.2, 40.3, 11.4, 13.0, 0.3, 'black_metal', z=-0.5)
g.b(39.6, 39.9, 11.4, 12.6, 0.25, 'black_metal')
g.round(41.3, 45.3, 9.9, 1.3, 'black_metal')                 # two-chamber muzzle brake
g.b(42.0, 42.8, 9.4, 10.4, 1.35, 'rubber')
g.b(43.6, 44.4, 9.4, 10.4, 1.35, 'rubber')
g.b(21.4, 22.6, 10.0, 10.6, 0.8, 'steel', z=1.55)            # charging handle
g.b(12.0, 19.5, 9.6, 10.2, 0.3, 'black_metal', z=1.25)       # selector lever
g.b(14.0, 19.5, 5.8, 6.3, 0.9, 'black_metal')                # trigger guard
g.b(19.0, 19.6, 5.8, 8.0, 0.9, 'black_metal')
g.b(15.5, 16.2, 6.4, 8.0, 0.5, 'steel')
g.b(10.5, 13.5, 1.0, 8.0, 2.1, 'polymer', tilt=-22.5, pivot=(12.0, 8.0))   # pistol grip
ak74_mag = g.chain(21.4, 8.2, 3.0, 1.55, [(3.4, 0), (3.6, 22.5)], 'bakelite', mag=True)   # plum 5.45 mag
g.b(22.6, 23.1, 7.9, 8.2, 1.7, 'black_metal')                # mag catch
g.sight = (25.75, 12.6, 0); g.grip = (12.0, 4.5); g.rail = (16.0, 11.6, 0)
g.muzzle = (45.3, 9.9); g.under = (30.0, 8.2); g.bore_d = 1.0
g.mag = ak74_mag
g.support = (30.0, 8.0, 0)

g = gun('g36', 999, 'rifle')
g.b(0.0, 0.5, 5.0, 11.0, 2.1, 'rubber')                      # butt pad
g.b(0.5, 1.6, 5.0, 11.0, 2.0, 'polymer')                     # skeleton stock
g.b(0.5, 10.0, 10.0, 11.0, 1.8, 'polymer')
g.b(0.5, 9.0, 5.0, 6.0, 1.8, 'polymer')
g.b(1.6, 9.5, 6.0, 7.0, 1.6, 'polymer', tilt=22.5, pivot=(1.6, 6.0))
g.b(8.5, 10.5, 5.5, 11.0, 1.9, 'polymer')                    # stock hinge
g.b(10.0, 24.0, 7.2, 11.2, 2.3, 'polymer')                   # receiver
g.b(11.0, 23.0, 11.2, 11.8, 1.6, 'polymer')                  # carry handle base
g.b(11.0, 12.6, 11.8, 14.9, 1.5, 'polymer')                  # handle posts
g.b(21.4, 23.0, 11.8, 14.9, 1.5, 'polymer')
g.round(12.0, 22.6, 13.4, 1.4, 'black_metal')                # 3x optic inside the handle
g.b(11.0, 23.0, 14.6, 15.3, 1.7, 'polymer')                  # handle top
g.round(10.2, 11.2, 13.4, 1.5, 'rubber')                     # eye cup
g.b(22.95, 23.05, 12.8, 14.0, 1.2, 'glass')
g.b(10.12, 10.2, 12.8, 14.0, 1.2, 'glass')
g.b(19.5, 20.5, 11.0, 11.6, 2.4, 'black_metal')              # cocking lever under the handle
g.b(12.5, 15.3, 2.0, 7.2, 2.1, 'polymer', tilt=-22.5, pivot=(13.9, 7.2))  # grip
g.b(14.6, 18.6, 5.4, 5.9, 1.0, 'polymer')                    # big trigger guard
g.b(18.0, 18.6, 5.4, 7.2, 1.0, 'polymer')
g.b(15.6, 16.1, 5.9, 7.2, 0.45, 'steel')
g.b(11.5, 12.4, 7.8, 8.6, 2.4, 'black_metal')                # selector
g.b(19.0, 23.0, 5.4, 7.2, 2.2, 'polymer')                    # mag well
g36_mag = g.chain(21.0, 5.6, 3.2, 1.6, [(3.6, 0), (3.0, 22.5)], 'glass', mag=True)   # translucent magazine
g.b(24.0, 33.0, 8.0, 11.0, 2.4, 'polymer')                   # handguard
g.stripes(24.6, 32.4, 9.6, 10.5, 2.45, 'rubber', 6, gap=0.4)   # vent holes
g.round(33.0, 41.5, 9.6, 0.85, 'black_metal')                # barrel
g.b(36.5, 37.5, 8.9, 10.4, 1.2, 'black_metal')               # bayonet lug / gas
g.round(41.5, 44.0, 9.6, 1.15, 'black_metal')                # flash hider
g.stripes(41.8, 43.8, 9.0, 10.2, 1.2, 'rubber', 3)
g.sight = (10.2, 13.4, 0); g.grip = (13.9, 4.8)
g.muzzle = (44.0, 9.6); g.under = (29.0, 8.0); g.bore_d = 1.1
g.mag = g36_mag
g.support = (29.0, 7.8, 0)

g = gun('scar_h', 965, 'rifle')
g.b(0.0, 0.5, 6.2, 11.4, 2.1, 'rubber')                      # butt pad
g.b(0.5, 7.0, 6.2, 11.4, 2.0, 'tan')                         # folding stock
g.b(1.0, 6.5, 7.4, 9.6, 2.05, 'polymer')                     # stock cut-out
g.b(1.0, 7.0, 11.4, 12.3, 1.6, 'tan')                        # cheek riser
g.b(7.0, 10.0, 8.2, 11.2, 1.6, 'tan')                        # hinge
g.b(10.0, 34.0, 9.6, 12.0, 2.3, 'tan')                       # aluminium upper
g.b(10.0, 34.0, 12.0, 12.5, 1.5, 'black_metal')              # top rail
g.stripes(10.2, 33.8, 12.4, 12.52, 1.55, 'rubber', 20)
g.b(11.0, 22.0, 7.0, 9.6, 2.2, 'tan')                        # polymer lower
g.b(17.0, 22.0, 5.0, 7.0, 2.1, 'tan')                        # mag well
g.b(17.5, 21.5, 0.4, 5.2, 1.7, 'black_metal', mag=True)      # 20 rd 7.62 magazine
g.b(17.3, 21.7, 0.0, 0.5, 1.9, 'black_metal', mag=True)
g.b(17.6, 21.4, 5.2, 7.0, 1.6, 'black_metal', only=True)
g.b(12.0, 14.8, 2.0, 7.0, 2.0, 'polymer', tilt=-22.5, pivot=(13.4, 7.0))  # grip
g.b(14.5, 17.4, 5.6, 6.0, 0.8, 'tan')                        # trigger guard
g.b(16.9, 17.5, 5.6, 7.0, 0.8, 'tan')
g.b(15.2, 15.7, 6.0, 7.0, 0.4, 'steel')
g.b(12.0, 13.0, 8.4, 9.2, 2.35, 'black_metal')               # selector
g.b(22.0, 34.0, 8.4, 9.6, 2.0, 'tan')                        # lower rail section
g.stripes(22.4, 33.6, 8.3, 8.45, 1.4, 'rubber', 9)
g.b(23.0, 33.0, 10.2, 11.2, 2.4, 'black_metal')              # side rails
g.b(24.0, 25.0, 10.4, 11.2, 0.6, 'black_metal', z=-1.5)      # forward charging handle (left)
g.b(23.9, 25.1, 10.2, 11.4, 0.7, 'black_metal', z=-2.0)
g.b(33.5, 35.0, 9.4, 11.4, 1.4, 'black_metal')               # gas block
g.round(34.0, 41.0, 10.4, 0.9, 'black_metal')                # barrel
g.round(41.0, 43.5, 10.4, 1.2, 'black_metal')                # flash hider
g.stripes(41.3, 43.3, 9.8, 11.0, 1.25, 'rubber', 3)
g.b(32.4, 33.4, 12.5, 13.6, 1.0, 'black_metal')              # folding front sight
g.b(32.75, 33.05, 13.4, 14.0, 0.3, 'black_metal')
g.b(10.5, 11.8, 12.5, 13.6, 1.2, 'black_metal')              # folding rear sight
g.b(10.7, 11.6, 13.2, 13.62, 0.35, 'rubber')
g.b(18.0, 21.0, 10.4, 11.2, 0.5, 'gunmetal', z=1.15)         # ejection port
g.sight = (11.15, 13.5, 0); g.grip = (13.4, 4.8); g.rail = (17.0, 12.5, 0)
g.muzzle = (43.5, 10.4); g.under = (29.0, 8.4); g.bore_d = 1.2
g.mag = (17.5, 21.5, 0.4, 1.7, 0, 0, None)
g.support = (28.0, 8.2, 0)

g = gun('spas_12', 1041, 'shotgun')
g.b(0.0, 1.0, 5.2, 10.8, 2.3, 'rubber')                      # butt plate
g.b(1.0, 12.0, 9.8, 10.4, 0.5, 'black_metal', z=0.95)        # skeleton stock arms
g.b(1.0, 12.0, 9.8, 10.4, 0.5, 'black_metal', z=-0.95)
g.b(1.0, 11.0, 6.0, 6.6, 0.5, 'black_metal', z=0.95)
g.b(1.0, 11.0, 6.0, 6.6, 0.5, 'black_metal', z=-0.95)
g.b(0.8, 3.6, 4.6, 5.2, 0.8, 'black_metal')                  # forearm hook
g.b(3.0, 3.6, 5.2, 6.0, 0.8, 'black_metal')
g.b(11.0, 12.2, 6.0, 10.8, 2.3, 'black_metal')               # stock hinge
g.b(12.0, 24.0, 7.6, 11.4, 2.4, 'black_metal')               # receiver
g.b(13.0, 14.0, 11.4, 12.3, 1.2, 'black_metal')              # rear sight
g.b(13.15, 13.85, 11.9, 12.32, 0.4, 'rubber')
g.b(11.5, 14.3, 2.4, 7.6, 2.1, 'polymer', tilt=-22.5, pivot=(12.9, 7.6))  # pistol grip
g.b(14.3, 18.0, 6.0, 6.5, 0.9, 'black_metal')                # trigger guard
g.b(17.5, 18.1, 6.0, 7.6, 0.9, 'black_metal')
g.b(15.3, 15.8, 6.5, 7.6, 0.45, 'steel')
g.b(16.5, 19.5, 9.6, 10.6, 0.4, 'gunmetal', z=1.2)           # ejection port
g.b(19.0, 20.4, 8.0, 8.8, 0.6, 'steel', z=-1.3)              # action release
g.round(24.0, 46.0, 10.6, 0.95, 'black_metal')               # barrel
g.b(24.0, 40.0, 9.9, 11.7, 1.6, 'black_metal')               # perforated heat shield
g.stripes(24.6, 39.4, 10.3, 11.3, 1.65, 'rubber', 10, gap=0.35)
g.round(24.0, 42.0, 8.85, 1.3, 'black_metal')                # 8 round magazine tube
g.round(42.0, 43.0, 8.85, 1.4, 'gunmetal')                   # tube cap / sling swivel
g.b(25.0, 35.0, 7.2, 10.0, 2.5, 'polymer')                   # big pump forend
g.stripes(25.5, 34.5, 7.1, 7.25, 2.1, 'rubber', 8)
g.b(44.8, 45.8, 11.0, 12.3, 0.4, 'black_metal')              # front blade
g.sight = (13.5, 12.32, 0); g.grip = (12.9, 4.8); g.rail = (18.0, 11.4, 0)
g.muzzle = (46.0, 10.6); g.bore_d = 1.0
g.mag = (42.0, 44.5, 8.2, 1.3, 0, 0, None)
g.support = (30.0, 7.2, 0); g.port = (18.0, 7.6, 0)

g = gun('awm', 1200, 'sniper')
g.b(0.0, 0.6, 4.6, 10.6, 2.1, 'rubber')                      # recoil pad
g.b(0.6, 9.0, 4.6, 10.6, 2.0, 'od_green')                    # thumbhole stock
g.b(2.0, 7.5, 6.0, 8.6, 2.05, 'polymer')                     # stock cut-out
g.b(1.5, 9.0, 10.6, 11.6, 1.8, 'od_green')                   # adjustable cheek piece
g.b(4.0, 4.6, 10.6, 11.6, 1.85, 'black_metal')               # cheek piece post
g.b(5.0, 6.0, 3.0, 4.6, 0.8, 'black_metal')                  # rear monopod
g.b(4.6, 6.4, 2.6, 3.0, 1.2, 'rubber')
g.b(9.0, 15.0, 8.4, 10.6, 1.9, 'od_green')                   # wrist
g.b(4.0, 12.0, 4.6, 5.8, 1.8, 'od_green')
g.b(11.5, 14.0, 4.0, 8.4, 1.9, 'od_green', tilt=-22.5, pivot=(12.75, 8.4))   # thumbhole grip
g.b(15.0, 34.0, 7.6, 10.4, 2.3, 'od_green')                  # aluminium chassis / forend
g.stripes(25.0, 33.0, 8.2, 9.6, 2.35, 'polymer', 4, gap=0.4)
g.b(15.0, 25.0, 10.4, 11.8, 1.7, 'black_metal')              # action
g.b(13.8, 15.0, 10.6, 11.6, 1.2, 'black_metal')              # bolt shroud
g.b(16.5, 17.1, 10.6, 11.2, 1.4, 'black_metal', z=1.4)       # bolt handle
g.b(16.3, 17.3, 9.8, 10.8, 0.9, 'black_metal', z=2.3)        # bolt knob
g.b(19.0, 23.0, 5.2, 7.6, 1.6, 'black_metal', mag=True)      # 5 rd detachable box
g.b(18.8, 23.2, 4.8, 5.3, 1.8, 'black_metal', mag=True)
g.b(15.5, 18.5, 5.8, 6.3, 0.8, 'black_metal')                # trigger guard
g.b(18.0, 18.6, 5.8, 7.6, 0.8, 'black_metal')
g.b(16.4, 16.9, 6.3, 7.6, 0.4, 'steel')
g.round(25.0, 42.0, 10.75, 1.15, 'black_metal')              # fluted heavy barrel
g.stripes(26.0, 40.0, 10.15, 11.35, 1.2, 'gunmetal', 7)
g.b(42.0, 45.5, 9.8, 11.7, 1.7, 'black_metal')               # muzzle brake
g.b(42.6, 43.4, 10.0, 11.5, 1.75, 'rubber')
g.b(44.0, 44.8, 10.0, 11.5, 1.75, 'rubber')
g.b(17.5, 18.5, 11.8, 12.9, 1.4, 'black_metal')              # scope rings
g.b(22.5, 23.5, 11.8, 12.9, 1.4, 'black_metal')
g.round(14.5, 28.0, 13.4, 1.3, 'black_metal')                # scope tube
g.round(26.0, 30.0, 13.4, 2.1, 'black_metal')                # objective bell
g.round(12.5, 15.5, 13.4, 1.8, 'black_metal')                # eyepiece
g.b(19.5, 21.0, 14.0, 15.1, 1.0, 'black_metal')              # turrets
g.b(19.5, 21.0, 12.8, 13.9, 0.9, 'black_metal', z=1.05)
g.b(30.0, 30.08, 12.5, 14.3, 1.8, 'glass')
g.b(12.42, 12.5, 12.6, 14.2, 1.5, 'glass')
g.b(30.0, 37.0, 7.0, 7.5, 0.4, 'black_metal', z=0.6)         # folded bipod
g.b(30.0, 37.0, 7.0, 7.5, 0.4, 'black_metal', z=-0.6)
g.b(29.5, 31.0, 7.0, 7.6, 1.8, 'black_metal')
g.sight = (12.5, 13.4, 0); g.grip = (12.9, 6.2)
g.muzzle = (45.5, 10.75); g.bore_d = 1.1
g.support = (27.0, 7.4, 0); g.port = (20.5, 11.8, 0.9)

g = gun('rpk', 1040, 'lmg')
g.b(0.0, 5.0, 4.0, 9.2, 2.0, 'wood')                         # club-foot buttstock
g.b(4.0, 9.5, 6.3, 10.0, 1.9, 'wood')
g.b(8.5, 10.0, 7.8, 10.6, 1.8, 'wood')
g.b(0.0, 0.4, 4.0, 9.2, 2.1, 'black_metal')                  # butt plate
g.b(9.0, 24.0, 8.0, 11.2, 2.3, 'black_metal')                # receiver
g.round(9.5, 23.5, 11.1, 1.9, 'black_metal')
g.stripes(10.5, 13.0, 10.9, 11.95, 1.95, 'gunmetal', 3)
g.b(24.0, 27.0, 10.9, 12.0, 1.6, 'black_metal')              # rear sight block
g.b(25.0, 26.5, 12.0, 12.6, 1.4, 'black_metal')
g.b(25.3, 26.2, 12.3, 12.62, 0.35, 'rubber')
g.b(24.0, 32.0, 8.2, 10.8, 2.5, 'wood')                      # handguard
g.b(26.5, 32.0, 10.8, 12.0, 1.8, 'wood_dark')
g.round(32.0, 34.2, 11.3, 1.1, 'black_metal')                # gas tube
g.b(34.0, 35.5, 9.0, 12.0, 1.4, 'black_metal')
g.round(32.0, 47.0, 9.9, 1.05, 'black_metal')                # long heavy barrel
g.b(37.0, 44.0, 8.65, 9.15, 0.4, 'black_metal', z=0.6)       # folded bipod
g.b(37.0, 44.0, 8.65, 9.15, 0.4, 'black_metal', z=-0.6)
g.b(36.4, 37.6, 9.0, 10.8, 1.5, 'black_metal')               # bipod clamp
g.b(44.5, 45.8, 10.3, 11.7, 1.0, 'black_metal')              # front sight
g.b(44.6, 45.7, 11.5, 13.0, 0.3, 'black_metal', z=0.5)
g.b(44.6, 45.7, 11.5, 13.0, 0.3, 'black_metal', z=-0.5)
g.b(45.0, 45.3, 11.5, 12.6, 0.25, 'black_metal')
g.round(46.8, 48.2, 9.9, 1.15, 'black_metal')                # slant muzzle nut
g.b(21.4, 22.6, 10.0, 10.6, 0.8, 'steel', z=1.55)            # charging handle
g.b(12.0, 19.5, 9.6, 10.2, 0.3, 'black_metal', z=1.25)       # selector
g.b(14.0, 19.5, 5.8, 6.3, 0.9, 'black_metal')                # trigger guard
g.b(19.0, 19.6, 5.8, 8.0, 0.9, 'black_metal')
g.b(15.5, 16.2, 6.4, 8.0, 0.5, 'steel')
g.b(10.5, 13.5, 1.0, 8.0, 2.1, 'wood_dark', tilt=-22.5, pivot=(12.0, 8.0))   # pistol grip
g.b(20.6, 23.2, 6.6, 8.2, 1.6, 'bakelite', mag=True)         # drum neck
g.b(19.1, 25.1, 0.4, 6.4, 2.6, 'bakelite', mag=True)         # 75 rd drum (octagon)
g.b(19.64, 24.56, 0.94, 5.86, 2.58, 'bakelite', tilt=45, pivot=(22.1, 3.4), mag=True)
g.b(20.8, 23.4, 2.1, 4.7, 3.0, 'black_metal', mag=True)      # winding key
g.b(22.6, 23.1, 7.9, 8.2, 1.7, 'black_metal')                # mag catch
g.sight = (25.75, 12.6, 0); g.grip = (12.0, 4.5); g.rail = (16.0, 11.6, 0)
g.muzzle = (48.2, 9.9); g.under = (30.0, 8.2); g.bore_d = 1.1
g.support = (29.0, 8.0, 0)


# ================================================================== LAUNCHERS
g = gun('mp5sd', 780, 'smg')
# MP5SD: the MP5 receiver with a fat integral suppressor in place of handguard and barrel
g.b(9.0, 27.0, 8.5, 11.5, 2.4, 'black_metal')                # receiver
g.round(22.0, 30.0, 11.0, 1.3, 'black_metal')                # cocking tube, running along the top of the can
g.b(23.8, 24.8, 10.6, 11.2, 0.6, 'black_metal', z=-1.4)      # cocking handle
g.round(24.0, 39.0, 9.7, 2.6, 'black_metal')                 # integral suppressor
g.b(24.5, 31.0, 8.0, 11.3, 2.95, 'polymer')                  # slim handguard around the rear of the can
g.stripes(25.0, 30.5, 7.95, 8.05, 2.5, 'rubber', 6)
g.b(38.9, 39.0, 8.7, 10.7, 1.6, 'gunmetal')                  # end cap
g.b(36.4, 37.2, 10.9, 12.8, 0.3, 'black_metal', z=0.65)      # front sight hood on the can
g.b(36.4, 37.2, 10.9, 12.8, 0.3, 'black_metal', z=-0.65)
g.b(36.4, 37.2, 12.6, 12.9, 1.6, 'black_metal')
g.b(36.6, 37.0, 10.9, 12.0, 0.3, 'black_metal')              # front post
g.b(9.8, 11.4, 11.5, 11.95, 1.5, 'black_metal')              # rear drum sight
g.b(9.8, 11.4, 11.95, 12.5, 0.35, 'black_metal', z=0.58)
g.b(9.8, 11.4, 11.95, 12.5, 0.35, 'black_metal', z=-0.58)
g.b(12.0, 20.0, 6.6, 8.5, 2.0, 'polymer')                    # trigger housing
g.b(12.2, 15.2, 1.6, 6.6, 2.2, 'polymer', tilt=-22.5, pivot=(13.7, 6.6))  # grip
g.b(15.0, 19.5, 5.2, 5.7, 1.0, 'polymer')
g.b(19.2, 19.8, 5.2, 6.6, 1.0, 'polymer')
g.b(16.2, 16.8, 5.8, 6.7, 0.5, 'black_metal')
g.b(12.5, 13.5, 8.0, 9.0, 2.5, 'black_metal')                # selector
g.b(19.8, 22.6, 7.2, 8.5, 2.0, 'black_metal')                # mag well
sd_mag = g.chain(21.2, 7.4, 2.0, 1.5, [(4.6, 0), (2.2, 22.5)], 'black_metal', mag=True)
g.b(17.0, 20.0, 10.6, 11.25, 0.6, 'steel', z=0.95)           # ejection port
g.b(6.0, 9.2, 8.6, 10.8, 1.8, 'polymer')                     # fixed stock
g.b(0.0, 6.5, 5.0, 11.0, 2.0, 'polymer')
g.b(0.0, 0.6, 5.0, 11.0, 2.1, 'rubber')
g.b(2.0, 5.5, 6.2, 9.0, 2.05, 'rubber')
g.sight = (10.6, 12.0, 0); g.grip = (13.7, 4.0); g.rail = (14.5, 11.5, 0)
g.muzzle = (39.0, 9.7); g.under = (28.0, 8.0); g.bore_d = 1.0
g.mag = sd_mag
g.support = (28.0, 7.8, 0)

g = gun('m110', 1029, 'sniper')
# M110: AR-10 pattern marksman rifle, free-floated rail, 20 round box, long scope in rings
g.b(0.0, 7.0, 6.2, 11.4, 2.1, 'polymer')                     # fixed stock
g.b(0.0, 0.5, 6.2, 11.4, 2.2, 'rubber')
g.b(1.5, 6.0, 11.4, 12.1, 1.7, 'polymer')                    # cheek riser
g.b(1.0, 5.5, 5.6, 6.6, 1.6, 'polymer')
g.round(5.0, 11.0, 9.9, 1.5, 'black_metal')                  # buffer tube
g.b(10.0, 25.0, 9.4, 11.9, 2.4, 'black_metal')               # upper receiver
g.b(10.0, 38.0, 11.9, 12.4, 1.6, 'black_metal')              # continuous top rail
g.stripes(10.3, 37.7, 12.3, 12.42, 1.65, 'rubber', 30)
g.b(11.0, 23.0, 7.4, 9.4, 2.3, 'black_metal')                # lower receiver
g.b(17.0, 21.5, 5.4, 7.4, 2.2, 'black_metal')                # mag well
g.b(12.0, 14.8, 1.8, 7.4, 2.0, 'polymer', tilt=-22.5, pivot=(13.4, 7.4))  # grip
g.b(14.5, 18.0, 6.0, 6.4, 0.8, 'black_metal')                # guard
g.b(15.3, 15.8, 6.4, 7.4, 0.4, 'steel')
g.b(9.5, 11.0, 11.3, 11.9, 1.6, 'black_metal')               # charging handle
g.b(25.0, 38.0, 8.4, 11.9, 2.6, 'black_metal')               # free-float handguard
g.stripes(25.5, 37.5, 8.5, 11.7, 2.66, 'gunmetal', 9)
g.b(25.0, 38.0, 8.0, 8.4, 1.6, 'black_metal')                # bottom rail
g.round(38.0, 48.5, 10.0, 0.95, 'black_metal')               # heavy barrel
g.round(48.5, 51.0, 10.0, 1.25, 'black_metal')               # flash hider / suppressor mount
g.stripes(48.8, 50.8, 9.3, 10.7, 1.3, 'rubber', 3)
m110_mag = g.chain(19.25, 5.5, 3.6, 1.8, [(4.6, 0)], 'black_metal', mag=True)   # straight 20 round box
g.b(15.0, 19.5, 9.9, 10.7, 0.4, 'gunmetal', z=1.25)          # ejection port cover
g.b(19.0, 20.0, 10.3, 10.9, 0.6, 'black_metal', z=1.4)       # forward assist
g.b(14.5, 15.7, 12.4, 13.6, 1.5, 'black_metal')              # scope rings
g.b(21.0, 22.2, 12.4, 13.6, 1.5, 'black_metal')
g.round(13.0, 26.0, 14.0, 1.25, 'black_metal')               # scope tube
g.round(24.0, 29.0, 14.0, 2.0, 'black_metal')                # objective bell
g.round(11.0, 14.5, 14.0, 1.7, 'black_metal')                # eyepiece
g.b(17.4, 18.8, 14.6, 15.7, 1.0, 'black_metal')              # elevation turret
g.b(17.4, 18.8, 13.5, 14.5, 0.9, 'black_metal', z=1.05)      # windage turret
g.b(29.0, 29.08, 13.1, 14.9, 1.7, 'glass')
g.b(10.92, 11.0, 13.3, 14.7, 1.4, 'glass')
g.sight = (11.0, 14.0, 0); g.grip = (13.4, 4.6)
g.muzzle = (51.0, 10.0); g.under = (32.0, 8.0); g.bore_d = 1.1
g.mag = m110_mag
g.support = (31.0, 7.8, 0)

g = gun('p8', 194, 'pistol')
# HK P8 (USP): polymer frame with the rail moulded in, a slab-sided slide with the long hood over the barrel
g.b(0.4, 16.2, 8.6, 11.1, 2.15, 'black_metal')               # slide
g.stripes(0.8, 3.4, 8.9, 10.8, 2.22, 'gunmetal', 5)           # rear serrations
g.b(7.4, 10.4, 10.6, 11.15, 1.1, 'steel', z=0.3)             # barrel hood in the ejection port
g.b(16.2, 16.3, 9.3, 10.1, 0.8, 'rubber')                    # muzzle bore
g.b(15.2, 15.8, 11.1, 11.5, 0.45, 'black_metal')             # front sight
g.b(15.35, 15.65, 11.2, 11.52, 0.47, 'white')
g.b(0.9, 2.0, 11.1, 11.65, 0.5, 'black_metal', z=0.55)       # rear sight
g.b(0.9, 2.0, 11.1, 11.65, 0.5, 'black_metal', z=-0.55)
g.b(9.0, 15.6, 7.5, 8.6, 2.05, 'polymer')                    # dust cover with the moulded rail
g.stripes(10.2, 15.2, 7.35, 7.52, 1.75, 'rubber', 3)
g.b(0.8, 9.0, 7.4, 8.6, 2.25, 'polymer')                     # frame
g.b(6.1, 10.2, 5.5, 6.0, 1.0, 'polymer')                     # large trigger guard
g.b(9.7, 10.4, 5.5, 7.5, 1.0, 'polymer')
g.b(7.5, 8.1, 6.1, 7.4, 0.5, 'polymer')                      # trigger
g.b(1.0, 5.4, 0.5, 7.5, 2.55, 'polymer', tilt=-22.5, pivot=(3.4, 7.5))   # grip
g.stripes(1.4, 5.0, 1.5, 6.5, 2.6, 'rubber', 4, gap=0.6)     # stippling bands
g.b(1.1, 5.3, 0.1, 0.6, 2.35, 'black_metal', tilt=-22.5, pivot=(3.4, 7.5), mag=True)   # mag base
g.b(1.5, 4.9, 0.6, 7.3, 1.95, 'black_metal', tilt=-22.5, pivot=(3.4, 7.5), only=True)
g.b(-0.5, 0.6, 9.4, 10.6, 0.7, 'black_metal', tilt=-22.5, pivot=(0.0, 9.4))   # hammer
g.b(4.0, 6.5, 8.3, 8.8, 2.35, 'black_metal')                 # decocking lever / safety
g.b(8.2, 9.4, 8.2, 8.7, 2.3, 'black_metal')                  # slide stop
g.sight = (1.45, 11.4, 0); g.grip = (3.3, 4.4)
g.muzzle = (16.3, 9.7); g.bore_d = 0.8
g.mag = (1.1, 5.3, 0.1, 2.35, 0, -22.5, (3.4, 7.5))
g.support = (4.5, 3.5, -2.2)
g.rail = (6.5, 11.1, 0)

g = gun('g95', 914, 'rifle')
# HK G95A1 (HK416 A7): AR layout with a short-stroke piston, long slotted rail, RAL 8000 furniture
g.b(0.0, 6.5, 6.4, 11.3, 2.0, 'tan')                         # adjustable stock
g.b(0.0, 0.5, 6.4, 11.3, 2.1, 'rubber')
g.b(0.8, 5.5, 5.8, 6.8, 1.6, 'tan')
g.b(1.0, 5.6, 11.3, 11.8, 1.5, 'tan')                        # cheek piece
g.round(4.0, 11.0, 9.9, 1.45, 'black_metal')                 # buffer tube
g.b(10.0, 24.0, 9.5, 11.8, 2.2, 'black_metal')               # upper receiver
g.b(10.0, 40.0, 11.8, 12.3, 1.6, 'black_metal')              # continuous top rail
g.stripes(10.3, 39.7, 12.2, 12.32, 1.65, 'rubber', 30)
g.b(11.0, 22.0, 7.6, 9.5, 2.1, 'tan')                        # lower receiver (coated)
g.b(17.0, 21.0, 5.5, 7.6, 2.0, 'tan')                        # flared mag well
g.b(12.0, 14.8, 2.0, 7.6, 2.0, 'tan', tilt=-22.5, pivot=(13.4, 7.6))   # grip
g.b(14.5, 18.0, 6.2, 6.6, 0.8, 'black_metal')                # guard
g.b(15.3, 15.8, 6.6, 7.6, 0.4, 'steel')
g.b(9.5, 11.0, 11.2, 11.8, 1.6, 'black_metal')               # charging handle
g.b(24.0, 40.0, 8.4, 11.8, 2.5, 'black_metal')               # HKey rail
g.stripes(24.6, 39.4, 8.5, 11.6, 2.56, 'gunmetal', 8)
g.b(24.0, 40.0, 8.0, 8.4, 1.6, 'black_metal')                # bottom rail
g.round(40.0, 46.5, 10.0, 0.95, 'black_metal')               # barrel
g.round(46.5, 49.0, 10.0, 1.2, 'black_metal')                # flash hider
g.stripes(46.8, 48.8, 9.4, 10.6, 1.25, 'rubber', 3)
g.b(10.6, 12.0, 12.3, 13.6, 1.2, 'black_metal')              # folding rear sight
g.b(10.9, 11.7, 13.0, 13.35, 0.3, 'rubber')
g.b(38.6, 39.8, 12.3, 13.6, 1.2, 'black_metal')              # folding front sight
g.b(39.0, 39.4, 13.4, 14.0, 0.3, 'black_metal')
g95_mag = g.chain(19.0, 5.6, 3.4, 1.6, [(5.6, 0), (1.2, 22.5)], 'tan', mag=True)   # slightly curved magazine
g.b(17.4, 20.6, 5.5, 7.4, 1.5, 'tan', only=True)
g.b(15.0, 19.0, 10.0, 10.8, 0.4, 'gunmetal', z=1.15)         # ejection port cover
g.b(18.5, 19.5, 10.4, 11.0, 0.6, 'black_metal', z=1.3)       # forward assist
g.b(2.0, 38.0, 8.3, 8.45, 0.3, 'od_green', z=1.3)            # sling
g.sight = (11.3, 13.2, 0); g.grip = (13.4, 4.8); g.rail = (17.0, 12.3, 0)
g.muzzle = (49.0, 10.0); g.under = (31.0, 8.0); g.bore_d = 1.1
g.mag = g95_mag
g.support = (30.0, 7.8, 0)

g = gun('g28', 1082, 'sniper')
# HK G28: the HK417 made into a marksman rifle - long rail, heavy barrel, scope in a one-piece mount, RAL 8000
g.b(0.0, 7.0, 6.0, 11.4, 2.1, 'tan')                         # adjustable stock
g.b(0.0, 0.5, 6.0, 11.4, 2.2, 'rubber')
g.b(1.0, 6.0, 11.4, 12.2, 1.7, 'tan')                        # cheek riser
g.b(0.8, 5.0, 5.4, 6.4, 1.6, 'tan')                          # monopod knob
g.round(5.0, 11.0, 9.9, 1.5, 'black_metal')                  # buffer tube
g.b(10.0, 25.0, 9.4, 11.9, 2.5, 'black_metal')               # upper receiver
g.b(10.0, 42.0, 11.9, 12.4, 1.6, 'black_metal')              # top rail
g.stripes(10.3, 41.7, 12.3, 12.42, 1.65, 'rubber', 32)
g.b(11.0, 23.0, 7.4, 9.4, 2.3, 'tan')                        # lower receiver
g.b(17.0, 21.5, 5.4, 7.4, 2.2, 'tan')                        # mag well
g.b(12.0, 14.8, 1.8, 7.4, 2.0, 'tan', tilt=-22.5, pivot=(13.4, 7.4))  # grip
g.b(14.5, 18.0, 6.0, 6.4, 0.8, 'black_metal')
g.b(15.3, 15.8, 6.4, 7.4, 0.4, 'steel')
g.b(9.5, 11.0, 11.3, 11.9, 1.6, 'black_metal')               # charging handle
g.b(25.0, 42.0, 8.2, 11.9, 2.7, 'black_metal')               # long rail handguard
g.stripes(25.6, 41.4, 8.3, 11.7, 2.76, 'gunmetal', 10)
g.b(25.0, 42.0, 7.8, 8.2, 1.6, 'black_metal')
g.round(42.0, 52.0, 10.0, 1.05, 'black_metal')               # heavy barrel
g.round(52.0, 55.0, 10.0, 1.35, 'black_metal')               # muzzle brake
g.stripes(52.3, 54.7, 9.3, 10.7, 1.4, 'rubber', 3)
g28_mag = g.chain(19.25, 5.5, 3.6, 1.9, [(4.4, 0)], 'tan', mag=True)   # 20 round box
g.b(15.0, 19.5, 9.9, 10.7, 0.4, 'gunmetal', z=1.35)          # ejection port
g.b(13.5, 23.0, 12.4, 13.3, 1.6, 'black_metal')              # one-piece scope mount
g.round(12.0, 27.0, 14.3, 1.3, 'black_metal')                # scope tube
g.round(25.0, 30.5, 14.3, 2.1, 'black_metal')                # objective bell
g.round(10.0, 13.5, 14.3, 1.8, 'black_metal')                # eyepiece
g.b(17.6, 19.0, 14.9, 16.1, 1.0, 'black_metal')              # turrets
g.b(17.6, 19.0, 13.7, 14.8, 0.9, 'black_metal', z=1.1)
g.b(30.5, 30.58, 13.3, 15.3, 1.8, 'glass')
g.b(9.92, 10.0, 13.6, 15.0, 1.4, 'glass')
g.b(36.0, 42.0, 6.6, 7.8, 0.35, 'black_metal', z=0.7)        # folded bipod legs
g.b(36.0, 42.0, 6.6, 7.8, 0.35, 'black_metal', z=-0.7)
g.sight = (10.0, 14.3, 0); g.grip = (13.4, 4.6)
g.muzzle = (55.0, 10.0); g.under = (33.0, 7.8); g.bore_d = 1.1
g.mag = g28_mag
g.support = (32.0, 7.6, 0)

g = gun('mg5', 1220, 'lmg')
# HK MG5 (HK121): belt-fed 7.62x51, polymer stock, rail on the feed cover, carry handle over the barrel, bipod
g.b(0.0, 9.0, 5.8, 11.0, 2.1, 'polymer')                     # stock
g.b(0.0, 0.6, 5.8, 11.0, 2.2, 'rubber')
g.b(1.5, 7.0, 11.0, 11.6, 1.7, 'polymer')                    # cheek rest
g.b(2.0, 7.5, 5.2, 5.8, 1.4, 'polymer')
g.b(9.0, 27.0, 7.4, 11.6, 2.6, 'black_metal')                # receiver
g.b(13.0, 25.0, 11.6, 12.7, 2.4, 'black_metal')              # feed cover
g.b(13.5, 25.0, 12.7, 13.2, 1.6, 'black_metal')              # rail on the cover
g.stripes(13.8, 24.8, 13.1, 13.22, 1.65, 'rubber', 10)
g.b(12.5, 15.3, 2.0, 7.4, 2.1, 'polymer', tilt=-22.5, pivot=(13.9, 7.4))  # grip
g.b(15.0, 18.4, 5.6, 6.1, 0.9, 'black_metal')
g.b(15.8, 16.3, 6.1, 7.4, 0.4, 'steel')
g.b(17.0, 23.0, 1.2, 7.4, 3.0, 'od_green', z=-0.4, mag=True)  # belt box (pouch)
g.b(17.5, 22.5, 0.9, 1.3, 2.8, 'od_green', z=-0.4, mag=True)
g.b(20.0, 22.0, 7.4, 10.6, 0.6, 'brass', z=-1.6, mag=True)   # belt going in
g.b(27.0, 34.0, 7.6, 10.8, 2.4, 'polymer')                   # handguard
g.stripes(27.4, 33.6, 7.7, 10.6, 2.46, 'black_metal', 5)
g.round(27.0, 40.0, 8.2, 1.0, 'black_metal')                 # gas cylinder
g.round(27.0, 50.0, 9.6, 1.05, 'black_metal')                # quick-change barrel
g.b(30.0, 30.6, 10.1, 12.2, 0.45, 'black_metal')             # carry handle
g.b(34.4, 35.0, 10.1, 12.2, 0.45, 'black_metal')
g.b(29.6, 35.4, 12.2, 12.8, 0.6, 'black_metal')
g.b(46.2, 47.2, 10.1, 12.6, 0.6, 'black_metal')              # front sight
g.b(46.55, 46.85, 12.6, 13.3, 0.25, 'black_metal')
g.b(23.2, 24.4, 13.2, 14.2, 1.2, 'black_metal')              # rear sight
g.b(23.4, 24.2, 13.7, 14.0, 1.25, 'rubber')
g.round(50.0, 52.5, 9.6, 1.25, 'black_metal')                # flash hider
g.stripes(50.3, 52.2, 8.9, 10.3, 1.3, 'rubber', 3)
g.b(38.0, 48.0, 7.2, 7.7, 0.35, 'black_metal', z=0.65)       # folded bipod
g.b(38.0, 48.0, 7.2, 7.7, 0.35, 'black_metal', z=-0.65)
g.b(3.0, 44.0, 7.0, 7.15, 0.3, 'od_green', z=1.4)            # sling
g.sight = (23.8, 14.0, 0); g.grip = (13.9, 5.0); g.rail = (19.0, 13.2, 0)
g.muzzle = (52.5, 9.6); g.bore_d = 1.2
g.support = (30.5, 7.4, 0)

g = gun('rpg7', 1300, 'launcher')
g.round(0.0, 3.6, 10.0, 3.2, 'black_metal')                  # flared venturi
g.round(3.6, 5.4, 10.0, 2.5, 'black_metal')
g.round(0.0, 0.25, 10.0, 2.7, 'rubber')                      # nozzle opening
g.round(5.4, 38.0, 10.0, 1.8, 'black_metal')                 # launch tube
g.round(12.5, 21.5, 10.0, 2.5, 'wood')                       # wooden heat guards
g.round(25.5, 30.5, 10.0, 2.5, 'wood')
g.stripes(13.0, 21.0, 8.72, 11.28, 2.52, 'wood_dark', 6, gap=0.25)
g.round(21.5, 22.0, 10.0, 2.6, 'black_metal')                # guard clamps
g.round(25.0, 25.5, 10.0, 2.6, 'black_metal')
g.b(22.4, 24.8, 3.6, 8.9, 1.6, 'bakelite', tilt=-22.5, pivot=(23.6, 8.9))   # pistol grip
g.b(22.0, 26.6, 8.3, 9.0, 1.4, 'black_metal')                # trigger housing
g.b(24.6, 27.4, 6.6, 7.0, 0.8, 'black_metal')                # trigger guard
g.b(27.0, 27.4, 6.6, 8.4, 0.8, 'black_metal')
g.b(25.2, 25.7, 7.0, 8.3, 0.45, 'steel')                     # trigger
g.b(31.0, 33.0, 4.4, 8.9, 1.5, 'bakelite', tilt=0)    # front grip
g.b(23.0, 23.8, 10.85, 11.9, 0.6, 'black_metal')             # folding iron sights
g.b(35.4, 35.9, 10.85, 12.1, 0.35, 'black_metal')
g.b(19.4, 25.0, 10.9, 11.5, 0.8, 'black_metal', z=-1.0)      # optic bracket (left side)
g.round(17.8, 25.6, 12.6, 1.25, 'black_metal', z=-1.55)      # PGO-7 optic
g.round(16.8, 17.8, 12.6, 1.45, 'rubber', z=-1.55)           # eye cup
g.round(25.6, 26.6, 12.6, 1.5, 'black_metal', z=-1.55)       # objective
g.b(26.55, 26.65, 12.0, 13.2, 1.2, 'glass', z=-1.55)
g.round(37.5, 38.3, 10.0, 2.05, 'steel')                     # muzzle ring
g.b(8.0, 9.0, 8.4, 8.8, 0.3, 'od_green', z=0.95)             # sling
g.b(8.0, 36.0, 8.6, 8.75, 0.25, 'od_green', z=1.05)
# PG-7V rocket in the muzzle (the "magazine": it goes in from the front)
g.round(38.3, 41.4, 10.0, 1.35, 'od_green', mag=True)        # motor tube / neck
g.round(41.4, 42.4, 10.0, 2.6, 'od_green', mag=True)         # ogive, widest
g.round(42.4, 45.4, 10.0, 3.4, 'od_green', mag=True)
g.round(45.4, 47.6, 10.0, 2.7, 'od_green', mag=True)
g.round(47.6, 49.4, 10.0, 1.8, 'od_green', mag=True)
g.round(49.4, 51.0, 10.0, 0.9, 'steel', mag=True)            # piezo fuze
g.round(42.6, 43.0, 10.0, 3.45, 'black_metal', mag=True)     # marking band
g.sight = (17.0, 12.6, -1.55); g.grip = (23.6, 6.4)
g.muzzle = (38.3, 10.0); g.bore_d = 1.8
g.support = (32.0, 6.8, 0); g.mag_dir = (1.0, 0.0)

g = gun('m72_law', 880, 'launcher')
g.round(0.0, 33.0, 10.0, 2.2, 'od_green')                    # inner tube (extended)
g.round(0.0, 17.5, 10.0, 2.55, 'od_green')                   # outer tube
g.round(0.0, 0.8, 10.0, 2.7, 'black_metal')                  # rear cover ring
g.round(32.3, 33.2, 10.0, 2.4, 'black_metal')                # front ring
g.round(17.3, 17.8, 10.0, 2.7, 'black_metal')                # telescoping joint
g.round(27.0, 28.2, 10.0, 2.25, 'brass')                     # yellow HEAT band
g.b(9.0, 15.0, 11.2, 12.2, 1.1, 'black_metal')               # trigger housing on top
g.b(12.6, 13.8, 12.2, 12.75, 0.75, 'rubber')                 # trigger bar
g.b(6.8, 7.6, 11.2, 13.4, 0.8, 'black_metal')                # pop-up rear sight
g.b(6.8, 7.6, 13.0, 13.4, 1.4, 'black_metal')
g.b(24.0, 24.4, 11.1, 13.9, 0.25, 'black_metal', z=0.7)      # front sight frame
g.b(24.0, 24.4, 11.1, 13.9, 0.25, 'black_metal', z=-0.7)
g.b(24.0, 24.4, 13.7, 13.95, 1.6, 'black_metal')
g.b(24.05, 24.35, 12.4, 12.6, 1.2, 'glass')                  # reticle glass
g.b(2.0, 31.0, 8.55, 8.7, 0.3, 'od_green', z=1.25)           # sling
g.sight = (7.2, 13.1, 0); g.grip = (12.0, 8.8)
g.muzzle = (33.2, 10.0); g.bore_d = 2.0
g.support = (21.0, 8.8, 0)

g = gun('m320', 600, 'launcher')
g.b(0.0, 7.8, 6.2, 10.4, 1.5, 'polymer')                     # collapsible stock
g.b(2.0, 6.5, 7.2, 9.4, 1.55, 'rubber')
g.b(0.0, 0.6, 5.6, 10.8, 1.8, 'rubber')                      # butt pad
g.b(7.0, 12.0, 8.6, 9.4, 0.9, 'black_metal')                 # stock tube
g.b(11.0, 17.0, 7.8, 11.8, 2.5, 'polymer')                   # receiver
g.b(12.0, 14.6, 2.6, 8.0, 1.9, 'polymer', tilt=-22.5, pivot=(13.3, 8.0))   # grip
g.b(14.2, 17.6, 6.0, 6.5, 1.0, 'polymer')                    # trigger guard
g.b(17.2, 17.7, 6.0, 7.8, 1.0, 'polymer')
g.b(15.3, 15.8, 6.5, 7.6, 0.45, 'steel')                     # trigger
g.b(12.4, 16.0, 11.8, 12.4, 1.4, 'black_metal')              # rail
g.b(13.0, 13.8, 12.4, 13.5, 1.0, 'black_metal')              # rear sight
g.b(13.1, 13.7, 13.0, 13.3, 1.05, 'rubber')
g.b(16.8, 18.2, 9.0, 10.0, 1.1, 'steel', z=1.3)              # barrel latch
g.round(17.0, 29.0, 10.6, 2.6, 'black_metal', mag=True)      # 40 mm barrel (swings out to load)
g.round(28.4, 29.2, 10.6, 2.75, 'gunmetal', mag=True)
g.b(26.8, 27.3, 11.9, 13.75, 0.3, 'black_metal', mag=True)   # front sight post
g.b(19.0, 26.0, 8.9, 9.5, 1.0, 'black_metal', mag=True)      # barrel guide
g.b(18.2, 20.2, 11.8, 14.4, 0.25, 'black_metal', z=-1.45)    # folded leaf sight (left)
g.sight = (13.4, 13.7, 0); g.grip = (13.3, 4.6)
g.muzzle = (29.2, 10.6); g.bore_d = 2.3
g.support = (23.0, 8.8, 0); g.port = (17.2, 10.6, 0); g.hinge = (17.0, 9.2)

g = gun('m32', 780, 'launcher')
g.b(0.0, 9.0, 6.6, 10.6, 1.6, 'polymer')                      # collapsible stock
g.b(0.0, 0.7, 5.8, 11.2, 1.9, 'rubber')                       # butt pad
g.b(1.5, 7.5, 9.6, 10.2, 1.65, 'black_metal')                 # cheek rest edge
g.b(8.5, 13.0, 8.4, 9.4, 1.0, 'black_metal')                  # stock tube
g.b(12.5, 16.6, 7.2, 13.6, 2.6, 'black_metal')                # rear frame (hammer housing)
g.b(13.0, 15.6, 2.4, 7.8, 1.9, 'polymer', tilt=-22.5, pivot=(14.3, 7.8))   # pistol grip
g.b(15.2, 18.6, 5.8, 6.3, 1.0, 'black_metal')                 # trigger guard
g.b(18.1, 18.6, 5.8, 7.4, 1.0, 'black_metal')
g.b(16.2, 16.7, 6.3, 7.3, 0.45, 'steel')                      # trigger
g.round(16.6, 25.4, 10.2, 6.8, 'black_metal')                 # six-shot cylinder
g.round(18.0, 24.0, 10.2, 7.0, 'gunmetal')                    # cylinder flutes band
g.round(25.35, 25.65, 12.350, 1.7, 'rubber', z=0.000)
g.round(25.35, 25.65, 11.275, 1.7, 'rubber', z=-1.862)
g.round(25.35, 25.65, 9.125, 1.7, 'rubber', z=-1.862)
g.round(25.35, 25.65, 8.050, 1.7, 'rubber', z=-0.000)
g.round(25.35, 25.65, 9.125, 1.7, 'rubber', z=1.862)
g.round(25.35, 25.65, 11.275, 1.7, 'rubber', z=1.862)
g.b(16.6, 26.4, 6.4, 7.0, 1.5, 'black_metal')                 # lower arbor strap
g.b(25.4, 26.6, 6.6, 14.0, 2.6, 'black_metal')                # front frame plate
g.b(14.0, 27.0, 13.6, 14.2, 1.6, 'black_metal')               # top strap
g.b(14.5, 26.5, 14.2, 14.7, 1.3, 'black_metal')               # rail
g.stripes(15.0, 26.0, 14.7, 15.0, 1.3, 'gunmetal', 8)
g.round(26.6, 38.0, 12.35, 3.0, 'black_metal')                # rifled 40 mm barrel
g.round(37.2, 38.2, 12.35, 3.2, 'gunmetal')                   # muzzle ring
g.b(38.15, 38.25, 11.4, 13.3, 1.9, 'rubber')                  # bore
g.b(27.0, 34.0, 10.2, 10.85, 1.6, 'black_metal')              # under rail
g.b(29.0, 31.2, 4.6, 10.2, 1.5, 'polymer')                    # vertical fore grip
g.b(17.0, 21.0, 14.7, 15.0, 1.7, 'black_metal')               # reflex sight: base
g.b(17.0, 21.0, 15.0, 17.0, 0.25, 'black_metal', z=0.75)      # open frame, sides and hood
g.b(17.0, 21.0, 15.0, 17.0, 0.25, 'black_metal', z=-0.75)
g.b(17.0, 21.0, 16.75, 17.0, 1.7, 'black_metal')
g.b(20.6, 20.7, 15.0, 16.75, 1.25, 'glass')                   # tinted window
g.b(20.55, 20.75, 15.85, 15.95, 0.1, 'red')                   # dot
g.b(19.0, 20.2, 14.0, 14.6, 0.5, 'steel', z=1.35)             # cylinder release / crank
g.b(2.0, 36.0, 8.4, 8.55, 0.3, 'od_green', z=1.4)             # sling
g.sight = (17.2, 15.9, 0); g.grip = (14.3, 4.6)
g.muzzle = (38.2, 12.35); g.bore_d = 2.6
g.support = (30.1, 6.0, 0); g.port = (21.0, 10.2, 0)

g = gun('pzf3', 1200, 'launcher')
# Panzerfaust 3: the reusable firing and sighting unit with its grips clamped on a disposable launch tube, the
# fat 110 mm warhead (with its extended standoff probe) sticking out in front
g.round(0.0, 30.0, 10.0, 2.9, 'od_green')                    # launch tube
g.round(0.0, 0.6, 10.0, 3.1, 'black_metal')                  # rear cap ring
g.round(0.0, 0.15, 10.0, 2.5, 'rubber')
g.round(14.8, 15.4, 10.0, 3.05, 'black_metal')               # clamp bands
g.round(25.4, 26.0, 10.0, 3.05, 'black_metal')
g.b(14.0, 25.0, 11.4, 12.4, 2.0, 'od_green')                 # firing unit on top of the tube
g.b(15.0, 24.0, 12.4, 13.0, 1.6, 'od_green')
g.b(15.5, 21.0, 13.0, 15.0, 1.3, 'black_metal', z=-1.5)      # sight housing (left)
g.round(14.5, 15.5, 14.0, 1.2, 'rubber', z=-1.5)             # eye cup
g.b(21.0, 21.08, 13.3, 14.8, 1.1, 'glass', z=-1.5)
g.b(16.2, 19.0, 4.2, 8.6, 1.6, 'polymer', tilt=-22.5, pivot=(17.6, 8.6))   # trigger grip
g.b(15.6, 21.0, 8.6, 9.2, 1.4, 'od_green')                   # grip bracket
g.b(19.0, 21.6, 6.6, 7.0, 0.8, 'od_green')                   # trigger guard
g.b(21.2, 21.6, 6.6, 8.6, 0.8, 'od_green')
g.b(19.6, 20.1, 7.0, 8.4, 0.45, 'steel')                     # trigger
g.b(24.0, 26.4, 4.4, 8.6, 1.5, 'polymer')                    # front grip
g.b(22.0, 27.0, 8.4, 8.8, 1.3, 'od_green')
g.b(5.0, 12.0, 6.6, 8.6, 1.0, 'od_green')                    # folding shoulder support
g.b(5.0, 5.6, 6.0, 8.6, 1.6, 'rubber')
g.b(2.0, 28.0, 8.45, 8.6, 0.3, 'od_green', z=1.6)            # sling
# the round: warhead in front of the tube (the "magazine": a fresh tube comes with a fresh warhead)
g.round(30.0, 32.0, 10.0, 2.4, 'tan', mag=True)              # tail boom
g.round(32.0, 33.2, 10.0, 3.6, 'tan', mag=True)
g.round(33.2, 38.6, 10.0, 4.4, 'tan', mag=True)              # 110 mm warhead body
g.round(38.6, 40.2, 10.0, 3.4, 'tan', mag=True)              # ogive
g.round(40.2, 41.2, 10.0, 2.2, 'tan', mag=True)
g.round(41.2, 46.4, 10.0, 0.9, 'steel', mag=True)            # extended standoff probe
g.round(46.2, 46.8, 10.0, 1.2, 'black_metal', mag=True)      # probe tip
g.round(35.0, 35.5, 10.0, 4.5, 'black_metal', mag=True)      # marking band
g.sight = (14.6, 14.0, -1.5); g.grip = (17.6, 6.4)
g.muzzle = (30.0, 10.0); g.bore_d = 2.2
g.support = (25.2, 6.6, 0); g.mag_dir = (1.0, 0.0)

# ------------------------------------------------------------------ attachment geometry (gun-space, relative)
SUPPRESSOR_LEN = 6.0


def att_red_dot(g):
    x, y, z = g.rail
    P = []
    P.append(Part(x - 1.6, x + 1.6, y, y + 0.5, 1.3, 'black_metal', z))          # mount
    P.append(Part(x - 1.4, x + 1.4, y + 0.5, y + 1.0, 1.5, 'black_metal', z))
    P.append(Part(x - 1.3, x - 0.9, y + 1.0, y + 2.4, 1.5, 'black_metal', z))      # rear frame
    P.append(Part(x + 0.9, x + 1.3, y + 1.0, y + 2.5, 1.5, 'black_metal', z))      # front frame
    P.append(Part(x - 1.3, x + 1.3, y + 2.3, y + 2.6, 1.5, 'black_metal', z))      # hood
    P.append(Part(x + 0.95, x + 1.0, y + 1.1, y + 2.3, 1.2, 'glass', z))           # lens
    P.append(Part(x - 0.2, x + 0.4, y + 2.6, y + 2.9, 0.6, 'black_metal', z))      # turret
    return P, (x - 1.3, y + 1.7, z)


def att_acog(g):
    x, y, z = g.rail
    P = []
    P.append(Part(x - 2.4, x + 2.4, y, y + 0.6, 1.2, 'black_metal', z))
    P.append(Part(x - 3.4, x + 2.6, y + 0.6, y + 2.2, 1.5, 'black_metal', z))      # body
    P.append(Part(x + 2.6, x + 3.6, y + 0.4, y + 2.4, 1.9, 'black_metal', z))      # objective
    P.append(Part(x - 4.2, x - 3.4, y + 0.5, y + 2.3, 1.7, 'black_metal', z))      # eyepiece
    P.append(Part(x - 1.0, x + 0.8, y + 2.2, y + 2.6, 0.8, 'red', z))              # fiber optic
    P.append(Part(x + 3.6, x + 3.66, y + 0.6, y + 2.2, 1.5, 'glass', z))
    P.append(Part(x - 4.26, x - 4.2, y + 0.7, y + 2.1, 1.3, 'glass', z))
    return P, (x - 4.2, y + 1.4, z)


def att_suppressor(g):
    x, y = g.muzzle
    d = max(1.4, g.bore_d + 0.6)
    P = [Part(x, x + SUPPRESSOR_LEN, y - d / 2, y + d / 2, d, 'black_metal'),
         Part(x + 0.01, x + SUPPRESSOR_LEN - 0.01, y - d * 0.41, y + d * 0.41, d * 0.82, 'black_metal', roll=True),
         Part(x + SUPPRESSOR_LEN - 0.1, x + SUPPRESSOR_LEN + 0.02, y - 0.3, y + 0.3, 0.6, 'rubber'),
         Part(x - 0.2, x + 0.6, y - d / 2 - 0.05, y + d / 2 + 0.05, d + 0.1, 'gunmetal')]
    return P, None


def att_grip(g):
    x, y = g.under
    P = [Part(x - 1.4, x + 1.4, y - 0.5, y, 1.3, 'black_metal'),
         Part(x - 0.8, x + 0.8, y - 4.6, y - 0.5, 1.5, 'polymer'),
         Part(x - 0.9, x + 0.9, y - 4.9, y - 4.5, 1.6, 'polymer')]
    for i in range(3):
        P.append(Part(x + 0.75, x + 0.9, y - 1.4 - i * 1.1, y - 0.9 - i * 1.1, 1.3, 'rubber'))
    return P, None


def att_ext_mag(g):
    x0, x1, yb, w, z, tilt, pivot = g.mag
    ext = 3.5 if g.cls not in ('shotgun',) else 0
    if g.cls == 'shotgun':
        # extended tube in front of the magazine cap
        end = g.muzzle[0] - 0.6
        P = [Part(x0 - 0.5, end - 1.2, yb - 0.02, yb + w + 0.02, w + 0.04, 'black_metal'),
             Part(x0 - 0.49, end - 1.21, yb + 0.1, yb + w - 0.1, w * 0.82, 'black_metal', roll=True),
             Part(end - 1.2, end, yb - 0.06, yb + w + 0.06, w + 0.12, 'gunmetal'),
             Part(end - 3.0, end - 2.2, yb - 0.1, g.muzzle[1] + 0.6, 0.5, 'black_metal')]
        return P, None
    P = [Part(x0 - 0.05, x1 + 0.05, yb - ext, yb + 0.4, w + 0.1, 'black_metal', z, tilt, pivot),
         Part(x0 - 0.1, x1 + 0.1, yb - ext - 0.4, yb - ext, w + 0.2, 'gunmetal', z, tilt, pivot)]
    return P, None

def profile_at(g, x, ylo=-99, yhi=99):
    """(y_min, y_max, half width) of the unrotated parts that span x within a height band."""
    ps = [p for p in g.parts if not p.tilt and not p.only and p.x0 <= x <= p.x1 and p.y1 >= ylo and p.y0 <= yhi]
    if not ps:
        return None
    return min(p.y0 for p in ps), max(p.y1 for p in ps), max(p.w / 2 + abs(p.z) for p in ps)


def side_mount(g):
    """Where a light/laser sits: under the slide on pistols, on the right side of the handguard on long guns."""
    mx, my = g.muzzle
    if g.cls == 'pistol':
        x = mx - 3.2
        prof = profile_at(g, x, my - 4, my + 1)
        return 'under', x, prof[0], 0.0
    x = (g.under[0] + 1.5) if g.under else mx - 9.0
    prof = profile_at(g, x, my - 2.5, my + 2.5) or (my - 1, my + 1, 1.0)
    return 'side', x, my, prof[2]


def light_body(g, front_mat='glass', length=3.4, d=1.1, laser=False):
    kind, x, y, zh = side_mount(g)
    P = []
    if kind == 'under':
        yc = y - d / 2 - 0.25
        P.append(Part(x - 0.6, x + 0.6, yc + d / 2, y + 0.05, 0.8, 'black_metal'))          # rail clamp
        z = 0.0
    else:
        yc = y
        z = zh + d / 2 + 0.2
        P.append(Part(x - 0.7, x + 0.7, yc - 0.4, yc + 0.4, 0.5, 'black_metal', zh + 0.2))  # side clamp
    if laser:
        P.append(Part(x - length / 2, x + length / 2, yc - d / 2, yc + d / 2, d, 'tan', z))
        P.append(Part(x + length / 2, x + length / 2 + 0.08, yc + 0.05, yc + 0.35, 0.3, 'red', z))
        P.append(Part(x + length / 2, x + length / 2 + 0.08, yc - 0.35, yc - 0.05, 0.3, 'glass', z))
        P.append(Part(x - 0.5, x + 0.3, yc + d / 2, yc + d / 2 + 0.2, 0.5, 'black_metal', z))   # switch
    else:
        P.append(Part(x - length / 2, x + length / 2 - 0.6, yc - d * 0.4, yc + d * 0.4, d * 0.8, 'black_metal', z))
        P.append(Part(x + length / 2 - 0.6, x + length / 2, yc - d / 2, yc + d / 2, d, 'black_metal', z))  # head
        P.append(Part(x + length / 2 - 0.59, x + length / 2 - 0.01, yc - d * 0.41, yc + d * 0.41, d * 0.82, 'black_metal', z, roll=True))
        P.append(Part(x + length / 2, x + length / 2 + 0.06, yc - d * 0.38, yc + d * 0.38, d * 0.76, front_mat, z))
        P.append(Part(x - length / 2 - 0.2, x - length / 2, yc - 0.2, yc + 0.2, 0.4, 'rubber', z))  # tail switch
    return P


def att_flashlight(g):
    return light_body(g), None


def att_laser(g):
    return light_body(g, length=2.4, d=1.0, laser=True), None


def att_bipod(g):
    mx, my = g.muzzle
    x = (g.under[0] + 2.5) if g.under else mx - 10.0
    prof = profile_at(g, x, my - 3, my + 1.5) or (my - 0.8, my + 0.8, 0.8)
    y = prof[0]
    P = [Part(x - 0.8, x + 0.8, y - 0.6, y + 0.05, 1.2, 'black_metal'),    # clamp/hinge
         Part(x - 0.4, x + 0.4, y - 0.9, y - 0.5, 1.6, 'gunmetal')]
    for zz in (-0.55, 0.55):  # legs folded forward along the barrel
        P.append(Part(x, x + 6.5, y - 0.9, y - 0.55, 0.35, 'black_metal', zz))
        P.append(Part(x + 6.3, x + 6.9, y - 1.0, y - 0.45, 0.45, 'rubber', zz))   # feet
    return P, None


def att_variable_scope(g):
    x, y, z = g.rail
    P = []
    for rx in (x - 1.8, x + 1.8):  # rings
        P.append(Part(rx - 0.45, rx + 0.45, y, y + 2.2, 1.3, 'black_metal', z))
    P.append(Part(x - 3.6, x + 3.0, y + 1.0, y + 2.4, 1.4, 'black_metal', z))                  # main tube
    P.append(Part(x - 3.59, x + 2.99, y + 1.1, y + 2.3, 1.15, 'black_metal', z, roll=True))
    P.append(Part(x + 3.0, x + 5.0, y + 0.7, y + 2.7, 2.0, 'black_metal', z))                  # objective bell
    P.append(Part(x + 3.01, x + 4.99, y + 0.85, y + 2.55, 1.65, 'black_metal', z, roll=True))
    P.append(Part(x - 5.4, x - 3.6, y + 0.85, y + 2.55, 1.7, 'black_metal', z))                # eyepiece
    P.append(Part(x - 5.1, x - 4.6, y + 0.8, y + 2.6, 1.8, 'rubber', z))                       # zoom ring
    P.append(Part(x - 0.5, x + 0.5, y + 2.4, y + 3.0, 0.9, 'black_metal', z))                  # elevation turret
    P.append(Part(x - 0.5, x + 0.5, y + 1.3, y + 2.1, 2.1, 'black_metal', z))                  # windage turret
    P.append(Part(x + 5.0, x + 5.06, y + 0.95, y + 2.45, 1.5, 'glass', z))
    P.append(Part(x - 5.46, x - 5.4, y + 1.0, y + 2.4, 1.4, 'glass', z))
    return P, (x - 5.4, y + 1.7, z)


ATTACH = {'red_dot': ('OPTIC', att_red_dot), 'acog': ('OPTIC', att_acog), 'suppressor': ('MUZZLE', att_suppressor),
          'grip': ('UNDERBARREL', att_grip), 'extended_mag': ('MAGAZINE', att_ext_mag),
          'variable_scope': ('OPTIC', att_variable_scope), 'bipod': ('UNDERBARREL', att_bipod),
          'flashlight': ('SIDE', att_flashlight), 'laser': ('SIDE', att_laser)}
# which classes may take an attachment (besides having the slot)
ATT_CLASSES = {'acog': ('smg', 'rifle', 'sniper', 'lmg'), 'variable_scope': ('rifle', 'lmg'),
               'grip': ('pistol', 'smg', 'rifle', 'shotgun'), 'bipod': ('rifle', 'sniper', 'lmg')}
GUN_SLOTS = {
    'glock_17': ['OPTIC', 'MUZZLE', 'MAGAZINE', 'SIDE'], 'm1911': ['OPTIC', 'MUZZLE', 'MAGAZINE', 'SIDE'],
    'desert_eagle': ['OPTIC', 'MAGAZINE'], 'mp5': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'],
    'uzi': ['OPTIC', 'MUZZLE', 'MAGAZINE'], 'p90': ['OPTIC', 'MUZZLE', 'SIDE'],
    'ak47': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'], 'm4a1': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'],
    'aug': ['MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'], 'remington_870': ['OPTIC', 'MAGAZINE', 'SIDE'],
    'benelli_m4': ['OPTIC', 'MAGAZINE', 'SIDE'], 'svd': ['MUZZLE', 'MAGAZINE', 'UNDERBARREL'], 'm24': ['MUZZLE', 'UNDERBARREL'],
    'barrett_m82': ['UNDERBARREL'], 'sw_686': [], 'double_barrel': [], 'mosin_nagant': ['MUZZLE'], 'm249': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'SIDE'], 'pkm': ['OPTIC', 'UNDERBARREL'],
    'rpg7': [], 'm72_law': [], 'm320': [], 'm32': [], 'pzf3': [],
    'p8': ['OPTIC', 'MUZZLE', 'MAGAZINE', 'SIDE'], 'g95': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'],
    'g28': ['MUZZLE', 'UNDERBARREL'], 'mg5': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'SIDE'],
    'mp7': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'], 'ak74': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'],
    'g36': ['MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'], 'scar_h': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'MAGAZINE', 'SIDE'],
    'spas_12': ['OPTIC', 'MAGAZINE', 'SIDE'], 'awm': ['MUZZLE', 'UNDERBARREL'],
    'mp5sd': ['OPTIC', 'UNDERBARREL', 'MAGAZINE', 'SIDE'], 'm110': ['MUZZLE', 'UNDERBARREL'], 'rpk': ['OPTIC', 'MUZZLE', 'UNDERBARREL', 'SIDE'],
}
NO_ACOG = ('pistol', 'shotgun')

# ------------------------------------------------------------------ math helpers


def rot_matrix(rx, ry, rz):
    """Matches Minecraft's ItemTransform: Quaternionf.rotationXYZ -> v' = Rx * Ry * Rz * v"""
    def Rx(a):
        c, s = math.cos(a), math.sin(a); return [[1, 0, 0], [0, c, -s], [0, s, c]]

    def Ry(a):
        c, s = math.cos(a), math.sin(a); return [[c, 0, s], [0, 1, 0], [-s, 0, c]]

    def Rz(a):
        c, s = math.cos(a), math.sin(a); return [[c, -s, 0], [s, c, 0], [0, 0, 1]]

    def mul(A, B):
        return [[sum(A[i][k] * B[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    return mul(mul(Rx(math.radians(rx)), Ry(math.radians(ry))), Rz(math.radians(rz)))


def apply(M, v):
    return [sum(M[i][k] * v[k] for k in range(3)) for i in range(3)]


def display_translation(rot, scale, model_point, target):
    """translation (in 1/16 block) so that model_point lands at target (blocks) for this display context."""
    M = rot_matrix(*rot)
    local = [scale * (c / 16.0 - 0.5) for c in model_point]
    r = apply(M, local)
    t = [(target[i] - r[i]) * 16.0 for i in range(3)]
    return [round(max(-80, min(80, c)), 4) for c in t]

# ------------------------------------------------------------------ conversion to model JSON

MODEL_REAR = 31.6     # model z of the butt
SIGHT_Y = 11.0        # model y the sight line is placed at (before clamping)


class Frame:
    """Gun-space -> model-space mapping for one gun."""
    def __init__(self, g):
        self.xmin = min(0.0, min(p.x0 for p in g.parts))
        L = max(p.x1 for p in g.parts) - self.xmin
        room = 47.4 - (SUPPRESSOR_LEN + 0.3 if 'MUZZLE' in GUN_SLOTS[g.id] else 0)
        self.k = min(1.0, room / L)
        self.L = L * self.k
        ys = [p.y0 for p in g.parts] + [p.y1 for p in g.parts]
        lo, hi = min(ys) * self.k, max(ys) * self.k
        self.yoff = -lo - 4.0 if lo < -4 else 0.0
        if hi + self.yoff > 30:
            self.yoff = 30 - hi

    def point(self, x, y, z):
        return (8.0 + z * self.k, y * self.k + self.yoff, MODEL_REAR - (x - self.xmin) * self.k)


def element(p, fr):
    q = p.scaled(fr.k)
    x0m, x1m = 8.0 + q.z - q.w / 2, 8.0 + q.z + q.w / 2
    y0m, y1m = q.y0 + fr.yoff, q.y1 + fr.yoff
    xm = fr.xmin * fr.k
    z0m, z1m = MODEL_REAR - (q.x1 - xm), MODEL_REAR - (q.x0 - xm)
    el = {'from': [round(x0m, 4), round(y0m, 4), round(z0m, 4)],
          'to': [round(x1m, 4), round(y1m, 4), round(z1m, 4)]}
    uv = mat_uv(p.mat)
    el['faces'] = {f: {'uv': uv, 'texture': '#0'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}
    el['_mat'] = p.mat
    if p.tilt:
        px, py = q.pivot
        el['rotation'] = {'angle': p.tilt, 'axis': 'x', 'origin': [8.0 + q.z, round(py + fr.yoff, 4), round(MODEL_REAR - (px - xm), 4)]}
    elif p.roll:
        yc = (y0m + y1m) / 2
        el['rotation'] = {'angle': 45, 'axis': 'z', 'origin': [8.0 + q.z, round(yc, 4), round((z0m + z1m) / 2, 4)]}
    for i in range(3):
        for key in ('from', 'to'):
            v = el[key][i]
            if v < -16 or v > 32:
                raise SystemExit(f'{p} out of bounds: {el}')
    return el


CLASS_BOOST = {'pistol': 1.45, 'smg': 1.12, 'rifle': 1.0, 'shotgun': 1.0, 'sniper': 0.95, 'lmg': 0.95, 'launcher': 0.95}
FP_HIP_TARGET = (0.0, 0.0, 0.0)       # sight point is placed at the hand origin; hand pos handles the rest
GUI_ROT = [0, -90, 0]
TP_ROT = [0, 0, 0]
MODEL_INFO = {}


def displays(g, fr):
    mm_per_unit = g.real_mm / fr.L
    s_fp = 16.0 * mm_per_unit / 1000.0 * CLASS_BOOST[g.cls]
    sight = fr.point(*g.sight)
    grip = fr.point(g.grip[0], g.grip[1], 0)
    fp_t = display_translation([0, 0, 0], s_fp, sight, FP_HIP_TARGET)
    tp_s = s_fp * 1.1
    tp_t = display_translation(TP_ROT, tp_s, grip, (0.0, 0.0, 0.06))
    # GUI: fit length, centre bbox
    xs = []
    for p in g.parts:
        q = p.scaled(fr.k)
        xs.append((q.x0, q.x1, q.y0 + fr.yoff, q.y1 + fr.yoff))
    x0 = min(a[0] for a in xs); x1 = max(a[1] for a in xs)
    y0 = min(a[2] for a in xs); y1 = max(a[3] for a in xs)
    span = max(x1 - x0, (y1 - y0) * 1.3)
    s_gui = 15.0 / span
    centre = (8.0, (y0 + y1) / 2, MODEL_REAR - ((x0 + x1) / 2 - fr.xmin * fr.k))
    gui_t = display_translation(GUI_ROT, s_gui, centre, (0, 0, 0))
    ground_s = s_gui * 0.5
    ground_t = display_translation([0, 0, 0], ground_s, centre, (0, 0.1, 0))
    fixed_t = display_translation([0, -90, 0], s_gui * 1.05, centre, (0, 0, 0))
    MODEL_INFO[g.id] = {'s_fp': s_fp, 'mm': mm_per_unit}
    return {
        'firstperson_righthand': {'rotation': [0, 0, 0], 'translation': fp_t, 'scale': [s_fp] * 3},
        'firstperson_lefthand': {'rotation': [0, 0, 0], 'translation': fp_t, 'scale': [s_fp] * 3},
        'thirdperson_righthand': {'rotation': TP_ROT, 'translation': tp_t, 'scale': [tp_s] * 3},
        'thirdperson_lefthand': {'rotation': TP_ROT, 'translation': tp_t, 'scale': [tp_s] * 3},
        'gui': {'rotation': GUI_ROT, 'translation': gui_t, 'scale': [s_gui] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': ground_t, 'scale': [ground_s] * 3},
        'fixed': {'rotation': [0, -90, 0], 'translation': fixed_t, 'scale': [s_gui * 1.05] * 3},
        'head': {'rotation': [0, -90, 0], 'translation': [0, 4, 0], 'scale': [s_gui] * 3},
    }


def write_json(rel, obj):
    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, separators=(',', ':'))


def build_guns():
    import texture_baker
    java_rows = []
    rig_rows = []
    for g in GUNS:
        fr = Frame(g)
        tex = f'modernarms:item/gun/{g.id}'
        textures = {'0': tex, 'particle': tex}
        gun_els = [element(p, fr) for p in g.parts if not p.only]
        only_els = [element(p, fr) for p in g.parts if p.only]
        shown = [p for p in g.parts if not p.only]
        body_els = [el for p, el in zip(shown, gun_els) if not p.mag]
        mag_els = [el for p, el in zip(shown, gun_els) if p.mag] + only_els
        disp = displays(g, fr)
        info = MODEL_INFO[g.id]
        s = info['s_fp']
        sight = fr.point(*g.sight)
        optic = {}
        att_models = {}
        for att, (slot, fn) in ATTACH.items():
            if slot not in GUN_SLOTS[g.id]:
                continue
            if att in ATT_CLASSES and g.cls not in ATT_CLASSES[att]:
                continue
            parts, sp = fn(g)
            att_models[att] = [element(p, fr) for p in parts]
            if sp is not None:
                ps = fr.point(*sp)
                # offset (in blocks, first-person space) of the optic's eye point relative to the iron sight
                optic[att] = tuple((ps[i] - sight[i]) * s / 16.0 for i in range(3))
        out = os.path.join(RES, 'textures', 'item', 'gun', g.id + '.png')
        os.makedirs(os.path.dirname(out), exist_ok=True)
        tw, th = texture_baker.bake(g.id, [gun_els, only_els] + list(att_models.values()), out, info['mm'])
        write_json(f'models/item/{g.id}.json', {'credit': 'Modern Arms model generator', 'texture_size': [tw, th],
                                               'textures': textures, 'elements': gun_els, 'display': disp})
        for att, els in att_models.items():
            write_json(f'models/item/attachment/{g.id}_{att}.json',
                       {'textures': textures, 'texture_size': [tw, th], 'elements': els})
        # body without magazine + magazine alone, for the first person reload animation
        for suffix, els in (('body', body_els), ('mag', mag_els)):
            write_json(f'models/item/gunpart/{g.id}_{suffix}.json', {'texture_size': [tw, th], 'textures': textures,
                                                                    'elements': els, 'display': disp})
        rig_rows.append(rig_row(g, fr, s, sight, [p for p in g.parts if p.mag]))
        rd = optic.get('red_dot', (0, 0, 0)); ac = optic.get('acog', (0, 0, 0)); vs = optic.get('variable_scope', (0, 0, 0))
        java_rows.append(f'        put("{g.id}", new Info({s:.5f}f, {rd[1]:.5f}f, {rd[2]:.5f}f, {ac[1]:.5f}f, {ac[2]:.5f}f, {vs[1]:.5f}f, {vs[2]:.5f}f));')
    java = '''package de.modernarms.client;

import java.util.HashMap;
import java.util.Map;

/** GENERATED by tools/gen_models.py - optic eye-point offsets for aiming down sights. */
public final class GunModelInfo {
    public record Info(float scale, float redDotY, float redDotZ, float acogY, float acogZ, float varY, float varZ) {}

    private static final Map<String, Info> MAP = new HashMap<>();

    private static void put(String id, Info info) {
        MAP.put(id, info);
    }

    static {
%s
    }

    public static Info get(String id) {
        return MAP.getOrDefault(id, new Info(0.3f, 0, 0, 0, 0, 0, 0));
    }

    private GunModelInfo() {}
}
''' % '\n'.join(java_rows)
    with open(JAVA, 'w') as f:
        f.write(java)
    with open(RIG_JAVA, 'w') as f:
        f.write(RIG_TEMPLATE % '\n'.join(rig_rows))


def part_corners(p):
    """Gun-space (x, y) corners of a part, with its tilt applied."""
    pts = [(p.x0, p.y0), (p.x1, p.y0), (p.x0, p.y1), (p.x1, p.y1)]
    if not p.tilt:
        return pts
    t = math.radians(p.tilt)
    px, py = p.pivot
    out = []
    for x, y in pts:
        dx, dy = x - px, y - py
        out.append((px + dx * math.cos(t) - dy * math.sin(t), py + dx * math.sin(t) + dy * math.cos(t)))
    return out


def rig_row(g, fr, s, sight, mags):
    """First person hand-space points (blocks, relative to the hand origin = sight point) for the arm renderer."""
    def hp(x, y, z):
        m = fr.point(x, y, z)
        return tuple((m[i] - sight[i]) * s / 16.0 for i in range(3))

    def follow(x, y):
        """A hold point given on an unrotated (tilted) grip moves with that grip's rotation."""
        for p in g.parts:
            if p.tilt and not p.mag and p.x0 <= x <= p.x1 and p.y0 <= y <= p.y1:
                t = math.radians(p.tilt)
                px, py = p.pivot
                dx, dy = x - px, y - py
                return px + dx * math.cos(t) - dy * math.sin(t), py + dx * math.sin(t) + dy * math.cos(t)
        return x, y

    grip = hp(*follow(g.grip[0], g.grip[1]), 0)
    sup = g.support or (g.under[0], g.under[1], 0) if (g.support or g.under) else (g.grip[0] + 8, g.grip[1] + 2, 0)
    sup = (*follow(sup[0], sup[1]), sup[2])
    support = hp(*sup)
    vgrip = hp(g.under[0], g.under[1] - 3.2, 0) if g.under else support
    has_mag = bool(mags)
    if has_mag:
        if g.mag_dir:
            dx, dy = g.mag_dir
        else:
            t = math.radians(mags[0].tilt)
            dx, dy = math.sin(t), -math.cos(t)
        n = math.hypot(dx, dy); dx, dy = dx / n, dy / n
        pts = [c for p in mags for c in part_corners(p)]
        cx = sum(x for x, _ in pts) / len(pts); cy = sum(y for _, y in pts) / len(pts)
        proj = [(x - cx) * dx + (y - cy) * dy for x, y in pts]
        length = max(proj) - min(proj)
        bx, by = cx + dx * max(proj) * 0.85, cy + dy * max(proj) * 0.85
        mz = sum(p.z for p in mags) / len(mags)
        bottom = hp(bx, by, mz)
        o = hp(0, 0, 0); d1 = hp(dx, dy, 0)
        mdir = tuple(d1[i] - o[i] for i in range(3))
        dn = math.sqrt(sum(c * c for c in mdir)); mdir = tuple(c / dn for c in mdir)
        mlen = length * fr.k * s / 16.0
    else:
        bottom, mdir, mlen = support, (0.0, -1.0, 0.0), 0.0
    port = hp(*g.port) if g.port else support
    # left side of the receiver, above the trigger: charging handle / slide
    charge = hp(g.grip[0] + (sup[0] - g.grip[0]) * 0.35, g.sight[1] - 1.5, -1.6)
    hinge = hp(g.hinge[0], g.hinge[1], 0) if g.hinge else (0.0, 0.0, 0.0)
    vals = list(grip) + list(support) + list(vgrip) + list(bottom) + list(mdir) + [mlen] + list(port) + list(charge) + list(hinge)
    return '        put("%s", %s, %s, new float[]{%s});' % (g.id, 'true' if has_mag else 'false', 'true' if g.hinge else 'false',
                                                           ', '.join('%.5ff' % v for v in vals))


RIG_TEMPLATE = '''package de.modernarms.client;

import java.util.HashMap;
import java.util.Map;

/** GENERATED by tools/gen_models.py - first person hand / magazine points (hand space, blocks). */
public final class GunRigInfo {
    public record Rig(boolean hasMag, float[] grip, float[] support, float[] vgrip, float[] magBottom, float[] magDir,
                      float magLength, float[] port, float[] charge, boolean breaks, float[] hinge) {}

    private static final Map<String, Rig> MAP = new HashMap<>();

    private static float[] v(float[] a, int i) {
        return new float[]{a[i], a[i + 1], a[i + 2]};
    }

    private static void put(String id, boolean mag, boolean breaks, float[] a) {
        MAP.put(id, new Rig(mag, v(a, 0), v(a, 3), v(a, 6), v(a, 9), v(a, 12), a[15], v(a, 16), v(a, 19), breaks, v(a, 22)));
    }

    static {
%s
    }

    public static Rig get(String id) {
        return MAP.get(id);
    }

    private GunRigInfo() {}
}
'''


# ------------------------------------------------------------------ small item models (ammo, attachments, parts)

def small_model(name, parts, length_hint=None, flat_gui=False, hand=1.0):
    """Simple centred 3D model for inventory items, built in a 16x16x16 space (x = length)."""
    els = []
    for p in parts:
        x0m, x1m = 8 + p.z - p.w / 2, 8 + p.z + p.w / 2
        el = {'from': [round(x0m, 3), round(p.y0, 3), round(16 - p.x1, 3)],
              'to': [round(x1m, 3), round(p.y1, 3), round(16 - p.x0, 3)]}
        uv = mat_uv(p.mat)
        el['faces'] = {f: {'uv': uv, 'texture': '#0'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}
        if p.tilt:
            px, py = p.pivot
            el['rotation'] = {'angle': p.tilt, 'axis': 'x', 'origin': [8 + p.z, py, 16 - px]}
        elif p.roll:
            el['rotation'] = {'angle': 45, 'axis': 'z', 'origin': [8 + p.z, (p.y0 + p.y1) / 2, 16 - (p.x0 + p.x1) / 2]}
        els.append(el)
    xs = [(p.x0, p.x1, p.y0, p.y1) for p in parts]
    x0 = min(a[0] for a in xs); x1 = max(a[1] for a in xs)
    y0 = min(a[2] for a in xs); y1 = max(a[3] for a in xs)
    zs = [(p.z - p.w / 2, p.z + p.w / 2) for p in parts]
    z0 = min(a[0] for a in zs); z1 = max(a[1] for a in zs)
    span = max(x1 - x0, y1 - y0, (z1 - z0) * 0.7)
    s_gui = min(1.6, 14.0 / span)
    centre = (8 + (z0 + z1) / 2, (y0 + y1) / 2, 16 - (x0 + x1) / 2)
    gui_rot = [25, -135, 0] if not flat_gui else [0, -90, 0]
    disp = {
        'gui': {'rotation': gui_rot, 'translation': display_translation(gui_rot, s_gui, centre, (0, 0, 0)), 'scale': [s_gui] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': display_translation([0, 0, 0], s_gui * 0.45, centre, (0, 0.1, 0)), 'scale': [s_gui * 0.45] * 3},
        'fixed': {'rotation': [0, -90, 0], 'translation': display_translation([0, -90, 0], s_gui, centre, (0, 0, 0)), 'scale': [s_gui] * 3},
        'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': display_translation([75, 45, 0], s_gui * 0.4 * hand, centre, (0, 0.15, 0.05)), 'scale': [s_gui * 0.4 * hand] * 3},
        'thirdperson_lefthand': {'rotation': [75, 45, 0], 'translation': display_translation([75, 45, 0], s_gui * 0.4 * hand, centre, (0, 0.15, 0.05)), 'scale': [s_gui * 0.4 * hand] * 3},
        'firstperson_righthand': {'rotation': [0, -45, 0], 'translation': display_translation([0, -45, 0], s_gui * 0.45 * hand, centre, (0, 0.1, 0)), 'scale': [s_gui * 0.45 * hand] * 3},
        'firstperson_lefthand': {'rotation': [0, -45, 0], 'translation': display_translation([0, -45, 0], s_gui * 0.45 * hand, centre, (0, 0.1, 0)), 'scale': [s_gui * 0.45 * hand] * 3},
    }
    write_json(f'models/item/{name}.json', {'texture_size': [64, 64],
               'textures': {'0': 'modernarms:item/gun_materials', 'particle': 'modernarms:item/gun_materials'},
               'elements': els, 'display': disp})


def cartridge(x, z, case_len, case_d, bullet_len, bullet_d, case_mat='brass', tip=None, neck=True):
    P = []
    y = 4.0
    P.append(Part(x, x + case_len, y - case_d / 2, y + case_d / 2, case_d, case_mat, z))
    P.append(Part(x + 0.01, x + case_len - 0.01, y - case_d * 0.41, y + case_d * 0.41, case_d * 0.82, case_mat, z, roll=True))
    P.append(Part(x - 0.15, x + 0.2, y - case_d / 2 - 0.05, y + case_d / 2 + 0.05, case_d + 0.1, case_mat, z))  # rim
    if neck:
        P.append(Part(x + case_len, x + case_len + bullet_len * 0.25, y - bullet_d / 2 - 0.1, y + bullet_d / 2 + 0.1, bullet_d + 0.2, case_mat, z))
    P.append(Part(x + case_len, x + case_len + bullet_len * 0.7, y - bullet_d / 2, y + bullet_d / 2, bullet_d, 'copper', z))
    P.append(Part(x + case_len + bullet_len * 0.7, x + case_len + bullet_len, y - bullet_d * 0.3, y + bullet_d * 0.3, bullet_d * 0.6,
                  tip or 'copper', z))
    return P


AMMO = {
    # name: (case_len, case_d, bullet_len, bullet_d, case_mat, tip, count)
    'ammo_9mm': (1.9, 1.0, 1.0, 0.9, 'brass', None, 4),
    'ammo_45acp': (2.2, 1.2, 1.1, 1.15, 'brass', None, 4),
    'ammo_357': (3.0, 1.05, 1.0, 0.95, 'chrome', None, 4),
    'ammo_50ae': (3.2, 1.4, 1.5, 1.3, 'chrome', None, 3),
    'ammo_57x28': (2.8, 0.8, 1.8, 0.6, 'brass', 'polymer', 4),
    'ammo_556': (4.5, 0.95, 2.4, 0.6, 'brass', 'od_green', 4),
    'ammo_762x39': (3.9, 1.15, 2.6, 0.8, 'od_green', None, 3),
    'ammo_762x54r': (5.4, 1.2, 3.2, 0.85, 'brass', None, 3),
    'ammo_762x51': (5.1, 1.2, 3.1, 0.85, 'brass', None, 3),
    'ammo_46x30': (2.3, 0.75, 1.6, 0.5, 'brass', 'steel', 4),
    'ammo_545x39': (3.9, 1.0, 2.5, 0.6, 'od_green', None, 4),
    'ammo_338lm': (6.9, 1.5, 4.0, 0.9, 'brass', None, 2),
    'ammo_50bmg': (9.9, 2.0, 5.8, 1.3, 'brass', 'red', 2),
}


def build_small():
    for name, (cl, cd, bl, bd, cm, tip, n) in AMMO.items():
        parts = []
        total = cl + bl
        for i in range(n):
            z = (i - (n - 1) / 2) * (cd + 0.35)
            parts += cartridge(8 - total / 2 + (i % 2) * 0.4, z, cl, cd, bl, bd, cm, tip)
        small_model(name, parts)
    # 12 gauge shells
    parts = []
    for i in range(3):
        z = (i - 1) * 2.4
        parts.append(Part(3.5, 10.5, 3.0, 5.0, 2.0, 'red', z))
        parts.append(Part(3.6, 10.4, 3.18, 4.82, 1.64, 'red', z, roll=True))
        parts.append(Part(3.0, 5.0, 2.9, 5.1, 2.2, 'brass', z))
        parts.append(Part(2.8, 3.1, 2.85, 5.15, 2.3, 'brass', z))
        parts.append(Part(10.4, 10.55, 3.4, 4.6, 1.2, 'rubber', z))
    small_model('ammo_12g', parts)
    # 12 gauge slugs: green hull, lead slug visible at the open crimp
    parts = []
    for i in range(3):
        z = (i - 1) * 2.4
        parts.append(Part(3.5, 10.5, 3.0, 5.0, 2.0, 'od_green', z))
        parts.append(Part(3.6, 10.4, 3.18, 4.82, 1.64, 'od_green', z, roll=True))
        parts.append(Part(3.0, 5.0, 2.9, 5.1, 2.2, 'brass', z))
        parts.append(Part(2.8, 3.1, 2.85, 5.15, 2.3, 'brass', z))
        parts.append(Part(10.4, 11.2, 3.3, 4.7, 1.4, 'steel', z))
    small_model('ammo_12g_slug', parts)
    # AP (black tip) and tracer (red tip) variants of the rifle calibers, 5.7 AP gets a black tip too
    for name, (cl, cd, bl, bd, cm, tip, n) in AMMO.items():
        for kind, tipmat in (('ap', 'black_metal'), ('tracer', 'red')):
            if kind == 'ap' and name not in ('ammo_556', 'ammo_762x39', 'ammo_762x54r', 'ammo_762x51', 'ammo_50bmg', 'ammo_57x28',
                                             'ammo_46x30', 'ammo_545x39', 'ammo_338lm'):
                continue
            if kind == 'tracer' and name not in ('ammo_556', 'ammo_762x39', 'ammo_762x54r', 'ammo_762x51', 'ammo_50bmg',
                                                 'ammo_545x39', 'ammo_338lm'):
                continue
            parts = []
            total = cl + bl
            for i in range(n):
                z = (i - (n - 1) / 2) * (cd + 0.35)
                parts += cartridge(8 - total / 2 + (i % 2) * 0.4, z, cl, cd, bl, bd, cm, tipmat)
            small_model(f'{name}_{kind}', parts)

    # attachments as standalone items
    class Dummy:
        pass
    d = Dummy(); d.rail = (8.0, 2.0, 0); d.muzzle = (5.0, 5.0); d.under = (8.0, 10.0); d.bore_d = 1.0
    d.mag = (6.5, 9.5, 2.0, 1.6, 0, 0, None); d.cls = 'rifle'
    small_model('red_dot', att_red_dot(d)[0])
    small_model('acog', att_acog(d)[0])
    d.muzzle = (4.0, 5.0)
    small_model('suppressor', att_suppressor(d)[0])
    small_model('grip', att_grip(d)[0])
    d.mag = (6.5, 9.5, 6.0, 1.6, 0, 0, None)
    small_model('extended_mag', [Part(6.5, 9.5, 2.0, 11.0, 1.6, 'black_metal'), Part(6.4, 9.6, 1.6, 2.0, 1.8, 'gunmetal'),
                                 Part(6.7, 9.3, 10.6, 11.2, 1.3, 'brass')])

    small_model('variable_scope', att_variable_scope(type('D', (), {'rail': (8.0, 2.0, 0)})())[0])
    small_model('bipod', [Part(6, 10, 7.0, 8.0, 1.6, 'black_metal'), Part(7.2, 8.8, 6.2, 7.0, 2.0, 'gunmetal'),
                          Part(7.5, 8.0, 0.5, 6.4, 0.4, 'black_metal', -0.9, tilt=-22.5, pivot=(7.75, 6.4)),
                          Part(7.5, 8.0, 0.5, 6.4, 0.4, 'black_metal', 0.9, tilt=22.5, pivot=(7.75, 6.4)),
                          Part(7.0, 8.4, 0.0, 0.7, 0.6, 'rubber', -2.2), Part(7.0, 8.4, 0.0, 0.7, 0.6, 'rubber', 2.2)])
    small_model('flashlight', [Part(3, 11, 4.2, 5.8, 1.6, 'black_metal'), Part(3.01, 10.99, 4.33, 5.67, 1.3, 'black_metal', roll=True),
                               Part(11, 13, 3.8, 6.2, 2.4, 'black_metal'), Part(11.01, 12.99, 4.0, 6.0, 2.0, 'black_metal', roll=True),
                               Part(13, 13.1, 4.1, 5.9, 1.8, 'white'), Part(2.4, 3, 4.6, 5.4, 0.8, 'rubber'),
                               Part(6, 8, 5.8, 6.4, 1.0, 'black_metal')])
    small_model('laser', [Part(4, 11, 3.5, 6.5, 2.4, 'tan'), Part(11, 11.1, 5.2, 6.0, 0.8, 'red'),
                          Part(11, 11.1, 4.0, 4.8, 0.8, 'glass'), Part(6, 8, 6.5, 7.0, 1.2, 'black_metal'),
                          Part(5, 10, 3.0, 3.5, 1.6, 'black_metal')])

    # grenades (upright, x = width)
    small_model('frag_grenade', [Part(5.0, 11.0, 3.5, 9.5, 5.0, 'od_green'), Part(5.6, 10.4, 2.9, 10.1, 4.0, 'od_green'),
                                 Part(4.4, 11.6, 4.1, 8.9, 4.0, 'od_green'), Part(5.6, 10.4, 4.1, 8.9, 6.2, 'od_green'),
                                 Part(5.4, 10.6, 6.2, 6.6, 5.4, 'black_metal'),
                                 Part(7.0, 9.0, 10.0, 11.8, 2.0, 'gunmetal'), Part(6.6, 9.4, 11.8, 12.3, 2.2, 'gunmetal'),
                                 Part(9.0, 10.4, 11.5, 12.2, 1.4, 'steel'), Part(10.4, 11.0, 5.5, 12.2, 1.4, 'steel'),
                                 Part(4.6, 6.6, 10.6, 12.6, 0.3, 'steel', z=1.3), Part(6.6, 7.0, 11.3, 11.7, 0.3, 'steel', z=1.0)], hand=0.45)
    small_model('flashbang', [Part(6.0, 10.0, 1.5, 11.5, 3.0, 'gunmetal'), Part(6.5, 9.5, 1.5, 11.5, 4.0, 'gunmetal')]
                + [Part(5.95, 10.05, y, y + 0.7, 3.1, 'black_metal') for y in (3.0, 5.6, 8.2)]
                + [Part(6.45, 9.55, y, y + 0.7, 4.1, 'black_metal') for y in (3.0, 5.6, 8.2)]
                + [Part(7.0, 9.0, 11.5, 13.0, 1.8, 'steel'), Part(9.0, 10.6, 12.4, 13.0, 1.2, 'steel'),
                   Part(10.0, 10.6, 6.0, 12.4, 1.2, 'steel'), Part(4.8, 6.8, 12.0, 14.0, 0.3, 'steel', z=1.0),
                   Part(6.8, 7.2, 12.8, 13.2, 0.3, 'steel', z=0.8)], hand=0.45)
    # smoke grenade: an olive canister with a white band and a white top, spoon down the side
    small_model('smoke_grenade', [Part(5.6, 10.4, 1.0, 12.0, 4.4, 'od_green'), Part(5.9, 10.1, 1.0, 12.0, 4.8, 'od_green'),
                                  Part(5.55, 10.45, 9.0, 10.2, 4.5, 'white'), Part(5.85, 10.15, 9.0, 10.2, 4.9, 'white'),
                                  Part(6.0, 10.0, 12.0, 12.6, 4.0, 'white'),
                                  Part(7.0, 9.0, 12.6, 13.6, 1.8, 'steel'), Part(9.0, 10.6, 13.0, 13.6, 1.2, 'steel'),
                                  Part(10.2, 10.8, 5.0, 13.6, 1.2, 'steel'), Part(4.8, 6.8, 12.8, 14.8, 0.3, 'steel', z=1.0)], hand=0.45)

    # illumination grenade: a white tube with a red band; incendiary: a red canister with a black band
    small_model('illum_grenade', [Part(5.8, 10.2, 1.0, 12.0, 4.0, 'white'), Part(6.1, 9.9, 1.0, 12.0, 4.4, 'white'),
                                  Part(5.75, 10.25, 8.6, 9.8, 4.1, 'red'), Part(6.05, 9.95, 8.6, 9.8, 4.5, 'red'),
                                  Part(6.2, 9.8, 12.0, 12.6, 3.6, 'gunmetal'),
                                  Part(7.0, 9.0, 12.6, 13.6, 1.8, 'steel'), Part(9.0, 10.6, 13.0, 13.6, 1.2, 'steel'),
                                  Part(10.0, 10.6, 5.0, 13.6, 1.2, 'steel'), Part(4.8, 6.8, 12.8, 14.8, 0.3, 'steel', z=1.0)], hand=0.45)
    small_model('incendiary_grenade', [Part(5.6, 10.4, 1.0, 12.0, 4.4, 'red'), Part(5.9, 10.1, 1.0, 12.0, 4.8, 'red'),
                                       Part(5.55, 10.45, 3.0, 4.0, 4.5, 'black_metal'), Part(5.85, 10.15, 3.0, 4.0, 4.9, 'black_metal'),
                                       Part(6.0, 10.0, 12.0, 12.6, 4.0, 'gunmetal'),
                                       Part(7.0, 9.0, 12.6, 13.6, 1.8, 'steel'), Part(9.0, 10.6, 13.0, 13.6, 1.2, 'steel'),
                                       Part(10.2, 10.8, 5.0, 13.6, 1.2, 'steel'), Part(4.8, 6.8, 12.8, 14.8, 0.3, 'steel', z=1.0)], hand=0.45)

    # parts
    small_model('short_barrel', [Part(4, 12, 4.4, 5.6, 1.2, 'black_metal'), Part(4.01, 11.99, 4.5, 5.5, 0.98, 'black_metal', roll=True),
                                 Part(3, 4.5, 4.0, 6.0, 2.0, 'gunmetal')])
    small_model('barrel', [Part(1, 15, 4.4, 5.6, 1.2, 'black_metal'), Part(1.01, 14.99, 4.5, 5.5, 0.98, 'black_metal', roll=True),
                           Part(0.5, 2.5, 4.0, 6.0, 2.0, 'gunmetal'), Part(14, 15.5, 4.2, 5.8, 1.6, 'black_metal')])
    small_model('long_barrel', [Part(0, 16, 4.5, 5.5, 1.0, 'black_metal'), Part(0.01, 15.99, 4.59, 5.41, 0.82, 'black_metal', roll=True),
                                Part(0, 2, 4.0, 6.0, 2.0, 'gunmetal'), Part(9, 10, 5.5, 7.0, 0.6, 'black_metal')])
    small_model('heavy_barrel', [Part(0, 14, 4.0, 6.0, 2.0, 'black_metal'), Part(0.01, 13.99, 4.18, 5.82, 1.64, 'black_metal', roll=True),
                                 Part(13, 16, 3.5, 6.5, 3.0, 'black_metal'), Part(14, 15, 3.6, 6.4, 3.1, 'rubber')])
    small_model('trigger_group', [Part(3, 12, 6, 8, 2, 'gunmetal'), Part(5, 9, 3.5, 4, 0.8, 'black_metal'),
                                  Part(8.6, 9.1, 3.5, 6, 0.8, 'black_metal'), Part(6.2, 6.8, 4.2, 6, 0.5, 'steel'),
                                  Part(9.5, 10.5, 8, 9, 0.6, 'steel')])
    small_model('receiver', [Part(2, 14, 4, 8, 2.4, 'black_metal'), Part(2, 14, 8, 8.5, 1.6, 'black_metal'),
                             Part(8, 11, 6, 7, 0.5, 'steel', 1.2), Part(4, 7, 2, 4, 2.0, 'gunmetal')])
    small_model('gas_system', [Part(1, 15, 5, 6.2, 1.2, 'black_metal'), Part(1.01, 14.99, 5.1, 6.1, 1.0, 'black_metal', roll=True),
                               Part(12, 14, 3, 7, 1.6, 'black_metal'), Part(1, 5, 4.6, 6.6, 1.8, 'steel')])
    small_model('wooden_stock', [Part(0, 7, 2, 9, 2.2, 'wood'), Part(6, 15, 4.5, 9.5, 1.9, 'wood'), Part(0, 0.6, 2, 9, 2.3, 'rubber')])
    # rockets (lying, x = length)
    small_model('rocket_pg7', [Part(0.5, 5.0, 3.4, 4.6, 1.2, 'od_green'), Part(0.5, 5.0, 3.5, 4.5, 1.0, 'od_green', roll=True),
                               Part(0.2, 0.7, 2.6, 5.4, 0.25, 'steel', z=0.0), Part(0.2, 0.7, 3.85, 4.15, 2.8, 'steel'),
                               Part(5.0, 6.5, 3.0, 5.0, 2.0, 'od_green'), Part(6.5, 10.5, 2.3, 5.7, 3.4, 'od_green'),
                               Part(6.5, 10.5, 2.6, 5.4, 2.8, 'od_green', roll=True),
                               Part(10.5, 13.0, 2.8, 5.2, 2.4, 'od_green'), Part(13.0, 14.6, 3.3, 4.7, 1.4, 'od_green'),
                               Part(14.6, 15.8, 3.7, 4.3, 0.6, 'steel'), Part(7.0, 7.5, 2.25, 5.75, 3.45, 'black_metal')])
    small_model('rocket_pzf3', [Part(0.0, 9.0, 2.6, 5.4, 2.8, 'od_green'), Part(0.01, 8.99, 2.8, 5.2, 2.4, 'od_green', roll=True),
                                Part(0.0, 0.5, 2.5, 5.5, 2.9, 'black_metal'), Part(9.0, 10.0, 2.7, 5.3, 2.6, 'tan'),
                                Part(10.0, 13.0, 2.2, 5.8, 3.6, 'tan'), Part(10.0, 13.0, 2.5, 5.5, 3.0, 'tan', roll=True),
                                Part(13.0, 14.0, 2.9, 5.1, 2.2, 'tan'), Part(14.0, 15.8, 3.75, 4.25, 0.5, 'steel'),
                                Part(11.0, 11.4, 2.15, 5.85, 3.65, 'black_metal')])
    small_model('rocket_66mm', [Part(1.0, 9.0, 3.5, 4.5, 1.0, 'gunmetal'), Part(0.6, 1.4, 2.6, 5.4, 0.2, 'steel'),
                                Part(0.6, 1.4, 3.9, 4.1, 2.8, 'steel'), Part(9.0, 13.0, 2.8, 5.2, 2.4, 'od_green'),
                                Part(9.0, 13.0, 3.0, 5.0, 2.0, 'od_green', roll=True), Part(13.0, 14.6, 3.3, 4.7, 1.4, 'od_green'),
                                Part(14.6, 15.4, 3.75, 4.25, 0.5, 'steel'), Part(10.0, 10.6, 2.75, 5.25, 2.45, 'brass')])
    small_model('polymer_stock', [Part(0, 7, 2, 9, 2.2, 'polymer'), Part(5, 9, 3, 8, 2.0, 'polymer'), Part(8, 16, 5.6, 7.2, 1.4, 'black_metal'),
                                  Part(0, 0.6, 2, 9, 2.3, 'rubber'), Part(1.5, 5.5, 3.5, 6.5, 2.25, 'rubber')])


def build_misc_textures():
    # scope overlay: transparent circle with mil-dot reticle
    S = 256
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    px = img.load()
    c = S / 2 - 0.5
    for y in range(S):
        for x in range(S):
            d = math.hypot(x - c, y - c) / (S / 2)
            if d > 0.98:
                px[x, y] = (0, 0, 0, 255)
            elif d > 0.86:
                a = int(255 * min(1, (d - 0.86) / 0.12) ** 0.6)
                px[x, y] = (0, 0, 0, a)
    for i in range(S):
        dist = abs(i - c) / (S / 2)
        thick = 1 if dist < 0.35 else 3
        for t in range(-(thick // 2), thick // 2 + 1):
            if dist < 0.98:
                if px[i, int(c) + t][3] < 200:
                    px[i, int(c) + t] = (0, 0, 0, 230)
                if px[int(c) + t, i][3] < 200:
                    px[int(c) + t, i] = (0, 0, 0, 230)
    for k in range(-4, 5):
        if k == 0:
            continue
        for off in (-1, 0, 1):
            for off2 in (-1, 0, 1):
                xx = int(c + k * 18) + off
                yy = int(c) + off2
                px[xx, yy] = (0, 0, 0, 255)
                px[yy, xx] = (0, 0, 0, 255)
    # red centre dot
    for y in range(-1, 2):
        for x in range(-1, 2):
            px[int(c) + x, int(c) + y] = (230, 20, 20, 255)
    p = os.path.join(RES, 'textures', 'misc', 'scope.png')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)
    # red dot reticle
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 1.6:
                img.putpixel((x, y), (255, 40, 40, 255))
            elif d < 2.6:
                img.putpixel((x, y), (255, 40, 40, 90))
    img.save(os.path.join(RES, 'textures', 'misc', 'red_dot.png'))


def build_bullet_holes():
    """32x32 decals: dark hole, ring of crushed material, cracks (stone), splinters (wood), bright rim (metal)."""
    for kind in ('stone', 'wood', 'metal'):
        rnd = random.Random(kind)
        img = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
        cracks = []
        if kind != 'metal':
            for _ in range(6 if kind == 'stone' else 4):
                a = rnd.uniform(0, math.tau)
                if kind == 'wood':  # wood splits along the grain
                    a = rnd.choice([0, math.pi]) + rnd.uniform(-0.25, 0.25)
                cracks.append((a, rnd.uniform(9, 15)))
        for y in range(32):
            for x in range(32):
                dx, dy = x - 15.5, y - 15.5
                r = math.hypot(dx, dy)
                ang = math.atan2(dy, dx)
                col = None
                if r < 3.2:
                    col = (12, 10, 9, 255)                       # the hole itself
                elif r < 4.6:
                    col = (40, 36, 32, 235) if kind != 'metal' else (150, 150, 150, 235)  # crushed rim / bright metal lip
                elif r < 7.5:
                    a = int(150 * (1 - (r - 4.6) / 2.9))
                    tone = 70 if kind != 'metal' else 55
                    col = (tone, tone - 4, tone - 8, max(0, a - rnd.randint(0, 50)))  # scorch / scuff ring
                for ca, cl in cracks:
                    d = abs(math.atan2(math.sin(ang - ca), math.cos(ang - ca)))
                    if 3.5 < r < cl and d * r < 0.7 + (0.4 if kind == 'wood' else 0):
                        col = (30, 26, 22, 220)
                if col:
                    img.putpixel((x, y), col)
        img.save(os.path.join(RES, 'textures', 'misc', f'bullet_hole_{kind}.png'))


if __name__ == '__main__':
    build_bullet_holes()
    make_material_texture()
    build_guns()
    build_small()
    build_misc_textures()
    print('models generated:', len(GUNS), 'guns')
