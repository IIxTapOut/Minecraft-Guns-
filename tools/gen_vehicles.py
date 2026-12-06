#!/usr/bin/env python3
"""
Modern Arms vehicle generator.

Vehicles are described in "design space": blocks, x = right, y = up, z = forward, origin on the ground in the middle
of the vehicle. A vehicle is a tree of parts (hull, wheels, turret, gun, upgrade groups); every part has a pivot and
an optional rotation and holds boxes with a material. The script writes

  * a Java class with one LayerDefinition per vehicle (ModelPart boxes, 1 unit = 1/32 block),
  * one painted texture per vehicle (box UV layout, paint with camouflage, dust, mud, panel seams, rivets, tyre tread),
  * an isometric preview and a 32x32 inventory icon rendered from the same geometry.

Design space is left-handed (x = right of a driver looking along +z); Minecraft is right-handed. ModelPart space is
(x, -y, z) of the design, and the renderer draws it with scale(-1/32, -1/32, 1/32), so the vehicle's local frame
is (-x, y, z): design "right" ends up on the right in game. Part rotations in model space: (-rx, +ry, -rz).
"""
import math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')
JAVA = os.path.join(HERE, '..', 'src', 'main', 'java', 'de', 'modernarms', 'client', 'model', 'VehicleModels.java')
U = 32  # model units per block

# ------------------------------------------------------------------ geometry


class Box:
    def __init__(self, x0, x1, y0, y1, z0, z1, mat):
        self.x0, self.x1 = sorted((x0, x1)); self.y0, self.y1 = sorted((y0, y1)); self.z0, self.z1 = sorted((z0, z1))
        self.mat = mat


class Part:
    def __init__(self, name, pivot=(0, 0, 0), rot=(0, 0, 0)):
        self.name, self.pivot, self.rot = name, tuple(pivot), tuple(rot)
        self.boxes, self.children = [], []

    def b(self, x0, x1, y0, y1, z0, z1, mat):
        self.boxes.append(Box(x0, x1, y0, y1, z0, z1, mat))
        return self

    def sym(self, x0, x1, y0, y1, z0, z1, mat):
        """Box and its mirror image on the other side (x0, x1 > 0 on the right)."""
        self.b(x0, x1, y0, y1, z0, z1, mat)
        self.b(-x1, -x0, y0, y1, z0, z1, mat)
        return self

    def child(self, name, pivot=None, rot=(0, 0, 0)):
        c = Part(name, self.pivot if pivot is None else pivot, rot)
        self.children.append(c)
        return c

    def cyl_x(self, name, cx, cy, cz, r, w, mat, n=4, mat_side=None):
        """Cylinder along x (wheels, drums): n rectangles rotated around the axle -> regular 2n-gon."""
        holder = self.child(name, (cx, cy, cz))
        half = r * math.tan(math.pi / (2 * n))
        for k in range(n):
            p = holder.child(f'{name}_s{k}', (cx, cy, cz), (k * 180.0 / n, 0, 0))
            p.b(cx - w / 2, cx + w / 2, cy - r, cy + r, cz - half, cz + half, mat)
        return holder

    def cyl_z(self, name, cx, cy, cz, r, length, mat, n=4):
        """Cylinder along z (gun barrels, lamps)."""
        holder = self.child(name, (cx, cy, cz))
        half = r * math.tan(math.pi / (2 * n))
        for k in range(n):
            p = holder.child(f'{name}_s{k}', (cx, cy, cz), (0, 0, k * 180.0 / n))
            p.b(cx - half, cx + half, cy - r, cy + r, cz - length / 2, cz + length / 2, mat)
        return holder

    def beam(self, name, x0, x1, a, b, t, mat):
        """Plate between two (z, y) points, thickness t (glacis plates, track runs around sprockets)."""
        (za, ya), (zb, yb) = a, b
        zm, ym = (za + zb) / 2, (ya + yb) / 2
        length = math.hypot(zb - za, yb - ya)
        rx = -math.degrees(math.atan2(yb - ya, zb - za))
        c = self.child(name, (0, ym, zm), (rx, 0, 0))
        c.b(x0, x1, ym - t / 2, ym + t / 2, zm - length / 2, zm + length / 2, mat)
        return c

    def star(self, name, cx, cy, cz, r, t, w, mat, n=4):
        """n thin bars through the axle: sprocket teeth / spokes (2n tips)."""
        holder = self.child(name, (cx, cy, cz))
        for k in range(n):
            p = holder.child(f'{name}_s{k}', (cx, cy, cz), (k * 180.0 / n + 90.0 / n, 0, 0))
            p.b(cx - w / 2, cx + w / 2, cy - r, cy + r, cz - t / 2, cz + t / 2, mat)
        return holder

    def yplate(self, name, a, b, y0, y1, t, mat):
        """Vertical plate along the (x, z) line a -> b, t thick towards +local x (negative t: the other way)."""
        (xa, za), (xb, zb) = a, b
        xm, zm = (xa + xb) / 2, (za + zb) / 2
        length = math.hypot(xb - xa, zb - za)
        ry = math.degrees(math.atan2(xb - xa, zb - za))
        c = self.child(name, (xm, (y0 + y1) / 2, zm), (0, ry, 0))
        c.b(xm + min(0, t), xm + max(0, t), y0, y1, zm - length / 2, zm + length / 2, mat)
        return c

    def strut(self, name, a, b, t, mat):
        """Square bar of thickness t from point a to point b (any direction: tripod and bipod legs)."""
        a, b = np.array(a, float), np.array(b, float)
        d = b - a
        m = (a + b) / 2
        length = float(np.linalg.norm(d))
        rx = -math.degrees(math.atan2(d[1], math.hypot(d[0], d[2])))
        ry = math.degrees(math.atan2(d[0], d[2]))
        c = self.child(name, tuple(m), (rx, ry, 0))
        c.b(m[0] - t / 2, m[0] + t / 2, m[1] - t / 2, m[1] + t / 2, m[2] - length / 2, m[2] + length / 2, mat)
        return c

    def walk(self):
        yield self
        for c in self.children:
            yield from c.walk()


# ------------------------------------------------------------------ materials

PAL = {
    'olive': (88, 96, 60), 'nato_green': (78, 90, 56), 'nato_brown': (92, 74, 50), 'nato_black': (36, 37, 33),
    'tan': (170, 150, 108), 'heli': (66, 72, 54), 'navy': (106, 112, 116), 'drone': (158, 162, 166),
    'ghost_light': (128, 134, 138), 'ghost_dark': (96, 102, 108), 'stealth': (84, 89, 94), 'ghost': (118, 124, 128),
}
# aircraft paint: no mud, no dust
AIR = ('drone', 'ghost', 'stealth')
MAT = {
    'dark': (52, 54, 52), 'steel': (112, 114, 112), 'rubber': (30, 30, 30), 'track': (58, 55, 50), 'glass': (62, 86, 98),
    'light': (236, 228, 190), 'redlight': (170, 30, 24), 'canvas': (150, 132, 96), 'seat': (66, 70, 48),
    'net': (80, 88, 58), 'can': (78, 86, 54), 'black': (22, 22, 22), 'brass': (178, 140, 64), 'wood': (122, 86, 52),
    'mud': (92, 76, 56), 'deck': (70, 74, 76), 'nato_bomb': (84, 92, 60), 'flame': (255, 170, 70), 'green': (40, 150, 64), 'amber': (220, 140, 40), 'chrome': (180, 184, 186), 'tip': (196, 168, 52),
    'mfd': (14, 22, 16), 'panel': (44, 46, 46), 'cockpit': (74, 78, 78),
}


def vnoise(x, y, z, seed):
    """Cheap smooth 3D value noise on numpy arrays."""
    def h(ix, iy, iz):
        v = (ix * 73856093) ^ (iy * 19349663) ^ (iz * 83492791) ^ (seed * 2654435761)
        v = (v ^ (v >> 13)) * 1274126177
        return ((v ^ (v >> 16)) & 0xffff) / 65535.0
    xi, yi, zi = np.floor(x).astype(np.int64), np.floor(y).astype(np.int64), np.floor(z).astype(np.int64)
    xf, yf, zf = x - xi, y - yi, z - zi
    u, v, w = xf * xf * (3 - 2 * xf), yf * yf * (3 - 2 * yf), zf * zf * (3 - 2 * zf)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                wt = (u if dx else 1 - u) * (v if dy else 1 - v) * (w if dz else 1 - w)
                out = out + wt * h(xi + dx, yi + dy, zi + dz)
    return out


def fbm(x, y, z, seed, oct=3):
    a, s, tot = 1.0, 1.0, 0.0
    for o in range(oct):
        tot = tot + a * vnoise(x * s, y * s, z * s, seed + o * 31)
        a *= 0.5; s *= 2.0
    return tot / (2 - 2 ** (1 - oct))


class Painter:
    def __init__(self, vid, scheme):
        self.vid, self.scheme = vid, scheme
        self.seed = sum(ord(c) for c in vid)

    def paint_color(self, X, Y, Z):
        if self.scheme == 'nato':
            n = fbm(X * 0.55, Y * 0.55, Z * 0.55, self.seed, 3)
            m = fbm(X * 0.55 + 40, Y * 0.55, Z * 0.55 + 17, self.seed + 7, 3)
            col = np.empty(X.shape + (3,))
            col[:] = PAL['nato_green']
            col[n > 0.56] = PAL['nato_brown']
            col[(m > 0.62) & (n <= 0.56)] = PAL['nato_black']
            return col
        if self.scheme == 'ghost':
            # A-10 "compass ghost": two greys in large soft-edged patches
            n = fbm(X * 0.35, Y * 0.35, Z * 0.35, self.seed, 3)
            col = np.empty(X.shape + (3,))
            col[:] = PAL['ghost_light']
            col[n > 0.52] = PAL['ghost_dark']
            return col
        if self.scheme == 'stealth':
            # radar-absorbent coating: dark grey with slightly lighter, patchy repair panels
            n = fbm(X * 1.6, Y * 1.6, Z * 1.6, self.seed, 2)
            col = np.empty(X.shape + (3,))
            col[:] = PAL['stealth']
            col[n > 0.6] = np.array(PAL['stealth']) + 9
            return col
        base = PAL[self.scheme]
        col = np.empty(X.shape + (3,))
        col[:] = base
        return col

    def face(self, mat, kind, X, Y, Z, w, h, box, rng):
        """Colour (h, w, 4) of one face; X/Y/Z are the design-space positions of its texels."""
        alpha = np.full((h, w), 255.0)
        grain = rng.normal(0, 1, (h, w))
        if mat in ('paint', 'armor'):
            col = self.paint_color(X, Y, Z)
            col += (grain * 3.0)[..., None]
            col += ((fbm(X * 2, Y * 2, Z * 2, self.seed + 3, 2) - 0.5) * 14)[..., None]  # blotchy fading
            if kind == 'top' and self.scheme not in AIR:
                dust = np.clip(fbm(X * 1.3, Y, Z * 1.3, self.seed + 11, 3) - 0.35, 0, 1) * 0.55
                col = col * (1 - dust[..., None]) + np.array(PAL['tan']) * dust[..., None]
            if kind == 'side' and self.scheme == 'navy':
                # boats: red anti-fouling paint below the waterline, a band of green slime and streaks above it
                wl = getattr(self, 'waterline', 0.45)
                below = Y < wl
                col[below] = np.array((118, 42, 34)) + (grain[below] * 3)[..., None]
                slime = np.clip(1 - np.abs(Y - wl - 0.04) / 0.07, 0, 1) * 0.6
                col = col * (1 - slime[..., None]) + np.array((70, 84, 52)) * slime[..., None]
                streak = np.clip(fbm(X * 9 + Z * 9, Y * 0.6, Z * 9, self.seed + 23, 2) - 0.55, 0, 1) * 0.5
                col = col * (1 - streak[..., None]) + np.array((96, 80, 62)) * streak[..., None]
                col += np.linspace(5, -6, h)[:, None, None]
            elif kind == 'side' and self.scheme not in AIR:
                # mud splashed up from the ground, thinning out with height
                low = np.clip((1.05 - Y) / 0.8, 0, 1)
                spl = fbm(X * 3 + Z * 3, Y * 4, Z * 2, self.seed + 5, 3)
                mud = np.clip(low * 1.2 - (1 - spl) * 0.8, 0, 0.85)
                col = col * (1 - mud[..., None]) + np.array(MAT['mud']) * mud[..., None]
                col += np.linspace(5, -6, h)[:, None, None]   # light from above
            # panel seams on big faces
            if w >= 40 and h >= 20:
                for i in range(1, w // 40 + 1):
                    x = i * w // (w // 40 + 1)
                    col[:, x] *= 0.78
            if mat == 'armor' and w >= 8 and h >= 8:
                for x in range(3, w - 2, 7):
                    for y in (2, h - 3):
                        col[y, x] = col[y, x] * 0.6 + 70
            edge = np.zeros((h, w), bool)
            edge[0, :] = edge[-1, :] = True; edge[:, 0] = edge[:, -1] = True
            wear = edge & (rng.random((h, w)) < 0.35)
            col[wear] = col[wear] * 0.8 + np.array((120, 118, 104)) * 0.2
            col[edge & ~wear] *= 0.84
        elif mat in ('tire', 'rubber'):
            col = np.empty((h, w, 3)); col[:] = MAT['rubber']
            col += (grain * 4)[..., None]
            if mat == 'tire' and kind in ('top', 'bottom'):
                # tread blocks across the width
                yy = np.arange(h)[:, None] + np.zeros((1, w))
                xx = np.arange(w)[None, :] + np.zeros((h, 1))
                pat = ((yy + (xx > w / 2) * 3) % 6) < 3
                col[pat] *= 0.55
                col[~pat] += 14
            elif mat == 'tire':
                col += 6
                ring = np.zeros((h, w), bool)
            if kind == 'side' or kind == 'top':
                mud = np.clip(fbm(X * 4, Y * 4, Z * 4, self.seed + 9, 2) - 0.45, 0, 1) * 1.2
                col = col * (1 - mud[..., None]) + np.array(MAT['mud']) * mud[..., None]
        elif mat == 'track':
            col = np.empty((h, w, 3)); col[:] = MAT['track']
            col += (grain * 5)[..., None]
            yy = np.arange(h)[:, None] + np.zeros((1, w))
            col[(yy % 4) == 0] *= 0.55          # gaps between links
            col[(yy % 4) == 2] += 18            # grousers catch the light
            rust = np.clip(fbm(X * 5, Y * 5, Z * 5, self.seed + 13, 2) - 0.5, 0, 1) * 1.4
            col = col * (1 - rust[..., None]) + np.array((110, 70, 42)) * rust[..., None]
        elif mat == 'glass':
            col = np.empty((h, w, 3)); col[:] = MAT['glass']
            xx = np.arange(w)[None, :] + np.zeros((h, 1)); yy = np.arange(h)[:, None] + np.zeros((1, w))
            streak = np.abs((xx - yy * 0.8) - w * 0.35) < max(1.5, w * 0.06)
            col[streak] += 55
            col += np.linspace(20, -10, h)[:, None, None]
            dirt = np.clip(fbm(X * 3, Y * 3, Z * 3, self.seed + 17, 2) - 0.55, 0, 1)
            col = col * (1 - dirt[..., None]) + np.array(PAL['tan']) * dirt[..., None]
        elif mat in ('light', 'amber'):
            col = np.empty((h, w, 3)); col[:] = MAT[mat]
            yy, xx = np.mgrid[0:h, 0:w]
            r = np.hypot((xx - w / 2 + 0.5) / max(1, w / 2), (yy - h / 2 + 0.5) / max(1, h / 2))
            col = col * (1.08 - 0.35 * np.clip(r, 0, 1))[..., None]
            col[r > 0.92] = MAT['dark']
        elif mat in ('canvas', 'seat'):
            col = np.empty((h, w, 3)); col[:] = MAT[mat]
            yy, xx = np.mgrid[0:h, 0:w]
            col[(xx + yy) % 2 == 0] -= 6
            col += (grain * 3)[..., None]
            if w > 6 and h > 6:
                col[[0, -1], :] *= 0.75; col[:, [0, -1]] *= 0.75   # seams
        elif mat == 'net':
            col = np.empty((h, w, 3)); col[:] = MAT['net']
            n = fbm(X * 4, Y * 4, Z * 4, self.seed + 21, 3)
            col[n > 0.55] = PAL['nato_brown']
            col[n < 0.38] = (58, 66, 40)
            yy, xx = np.mgrid[0:h, 0:w]
            holes = ((xx % 4 == 0) | (yy % 4 == 0)) & (rng.random((h, w)) < 0.75)
            holes |= rng.random((h, w)) < 0.12
            alpha[holes] = 0
            col += (grain * 6)[..., None]
        elif mat == 'mfd':
            # a multi-function display: dark glass, green symbols, a bezel with buttons
            col = np.empty((h, w, 3)); col[:] = MAT['mfd']
            yy, xx = np.mgrid[0:h, 0:w]
            # a moving-map look: dark green terrain blotches, a lit horizon line and a few bright symbols
            terr = fbm(X * 9, Y * 9, Z * 9, self.seed + 31, 2)
            col[terr > 0.5] = (26, 58, 32)
            col[rng.random((h, w)) < 0.1] = (90, 220, 110)
            if h > 4:
                col[h // 2, 1:w - 1] = (110, 240, 130)
                col[1, 1:max(2, w // 3)] = (110, 240, 130)        # a line of text at the top
            col[[0, -1], :] = (36, 38, 38); col[:, [0, -1]] = (36, 38, 38)
            if w > 5:
                col[-1, 1:w - 1:2] = (110, 112, 108)       # bezel keys
        elif mat == 'panel':
            # switch panels: dark grey with rows of switches and the odd lit annunciator
            col = np.empty((h, w, 3)); col[:] = MAT['panel']
            col += (grain * 3)[..., None]
            yy, xx = np.mgrid[0:h, 0:w]
            keys = (xx % 3 == 1) & (yy % 3 == 1) & (rng.random((h, w)) < 0.4)
            col[keys] = (74, 76, 74)
            lit = (xx % 3 == 1) & (yy % 3 == 1) & (rng.random((h, w)) < 0.06)
            col[lit] = (60, 190, 80)
            warn = (xx % 3 == 1) & (yy % 3 == 1) & (rng.random((h, w)) < 0.03)
            col[warn] = (220, 150, 40)
        elif mat == 'can':
            col = np.empty((h, w, 3)); col[:] = MAT['can']
            col += (grain * 3)[..., None]
            if kind == 'side' and w >= 6 and h >= 8:
                yy, xx = np.mgrid[0:h, 0:w]
                d1 = np.abs((xx / (w - 1)) - (yy / (h - 1))) < 0.09
                d2 = np.abs((xx / (w - 1)) - (1 - yy / (h - 1))) < 0.09
                col[d1 | d2] += 16
            col[[0, -1], :] *= 0.8
        else:
            col = np.empty((h, w, 3)); col[:] = MAT[mat]
            col += (grain * 4)[..., None]
            if mat in ('dark', 'steel', 'chrome') and w > 3 and h > 3:
                col[[0, -1], :] *= 0.82; col[:, [0, -1]] *= 0.82
                if kind == 'top':
                    col += 6
        out = np.concatenate([np.clip(col, 0, 255), alpha[..., None]], axis=2)
        return out


# ------------------------------------------------------------------ export: Java + texture


def to_units(v):
    return int(round(v * U))


def box_dims(bx):
    return (max(1, to_units(bx.x1) - to_units(bx.x0)), max(1, to_units(bx.y1) - to_units(bx.y0)),
            max(1, to_units(bx.z1) - to_units(bx.z0)))


class Packer:
    def __init__(self, width):
        self.w, self.x, self.y, self.row = width, 0, 0, 0

    def place(self, w, h):
        if self.x + w > self.w:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        p = (self.x, self.y)
        self.x += w
        self.row = max(self.row, h)
        return p


def bake(vid, root, painter):
    boxes = [(p, bx) for p in root.walk() for bx in p.boxes]
    regions = []
    for p, bx in boxes:
        w, h, d = box_dims(bx)
        regions.append((2 * d + 2 * w, d + h, p, bx))
    order = sorted(range(len(regions)), key=lambda i: (-regions[i][1], -regions[i][0]))
    area = sum(r[0] * r[1] for r in regions)
    width = 64
    while width * width < area * 1.15 or width < max(r[0] for r in regions):
        width *= 2
    pk = Packer(width)
    uv = {}
    for i in order:
        rw, rh, p, bx = regions[i]
        uv[id(bx)] = pk.place(rw, rh)
    height = 64
    while height < pk.y + pk.row:
        height *= 2
    img = np.zeros((height, width, 4))
    rng = np.random.default_rng(painter.seed)
    for p, bx in boxes:
        u, v = uv[id(bx)]
        w, h, d = box_dims(bx)
        # design-space extents of this box (for noise and the mud gradient)
        x0, x1, y0, y1, z0, z1 = bx.x0, bx.x1, bx.y0, bx.y1, bx.z0, bx.z1
        def grid(a0, a1, n):
            return a0 + (np.arange(n) + 0.5) / n * (a1 - a0)
        gx, gy, gz = grid(x0, x1, w), grid(y1, y0, h), grid(z0, z1, d)
        faces = [
            ('top', u + d, v, w, d, lambda: np.meshgrid(gx[::-1], 0, gz)),
            ('bottom', u + d + w, v, w, d, None),
            ('side', u, v + d, d, h, 'x0'), ('side', u + d, v + d, w, h, 'z0'),
            ('side', u + d + w, v + d, d, h, 'x1'), ('side', u + 2 * d + w, v + d, w, h, 'z1'),
        ]
        for kind, fu, fv, fw, fh, axis in faces:
            if kind in ('top', 'bottom'):
                X = np.tile(gx[::-1][None, :], (fh, 1)); Z = np.tile(gz[:, None], (1, fw))
                Y = np.full((fh, fw), y1 if kind == 'top' else y0)
            elif axis in ('x0', 'x1'):
                Z = np.tile(gz[None, :], (fh, 1)); Y = np.tile(gy[:, None], (1, fw))
                X = np.full((fh, fw), x0 if axis == 'x0' else x1)
            else:
                X = np.tile(gx[None, :], (fh, 1)); Y = np.tile(gy[:, None], (1, fw))
                Z = np.full((fh, fw), z0 if axis == 'z0' else z1)
            img[fv:fv + fh, fu:fu + fw] = painter.face(bx.mat, kind, X, Y, Z, fw, fh, bx, rng)
    out = os.path.join(RES, 'textures', 'entity', 'vehicle', vid + '.png')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    Image.fromarray(img.astype(np.uint8), 'RGBA').save(out, optimize=True)
    return uv, width, height


def java_part(p, parent, uv, lines, var_of, counter):
    v = f'p{counter[0]}'; counter[0] += 1
    var_of[p.name] = v
    cubes = 'CubeListBuilder.create()'
    for bx in p.boxes:
        w, h, d = box_dims(bx)
        u0, v0 = uv[id(bx)]
        mx = to_units(bx.x0) - to_units(p.pivot[0])
        my = -(to_units(bx.y1) - to_units(p.pivot[1]))
        mz = to_units(bx.z0) - to_units(p.pivot[2])
        cubes += f'.texOffs({u0}, {v0}).addBox({mx}f, {my}f, {mz}f, {w}f, {h}f, {d}f)'
    if parent is None:
        ox = oy = oz = 0
    else:
        ox = to_units(p.pivot[0]) - to_units(parent.pivot[0])
        oy = -(to_units(p.pivot[1]) - to_units(parent.pivot[1]))
        oz = to_units(p.pivot[2]) - to_units(parent.pivot[2])
    rx, ry, rz = (math.radians(a) for a in p.rot)
    pose = f'PartPose.offsetAndRotation({ox}f, {oy}f, {oz}f, {-rx:.5f}f, {ry:.5f}f, {-rz:.5f}f)'
    pv = 'root' if parent is None else var_of[parent.name]
    lines.append(f'        PartDefinition {v} = {pv}.addOrReplaceChild("{p.name}", {cubes}, {pose});')
    for c in p.children:
        java_part(c, p, uv, lines, var_of, counter)


def part_paths(root):
    out = []

    def rec(p, path):
        for c in p.children:
            if c.name.endswith(tuple(f'_s{k}' for k in range(12))):
                continue
            q = path + [c.name]
            out.append('/'.join(q))
            rec(c, q)
    rec(root, [])
    return out


def write_java(vehicles):
    methods = []
    paths = []
    for vid, root, uv, tw, th in vehicles:
        paths.append(f'        PATHS.put("{vid}", new String[]{{' + ', '.join(f'"{x}"' for x in part_paths(root)) + '});')
        lines = []
        java_part(root, None, uv, lines, {}, [0])
        methods.append(f'''    public static LayerDefinition {vid}() {{
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
{chr(10).join(lines)}
        return LayerDefinition.create(mesh, {tw}, {th});
    }}
''')
    java = f'''package de.modernarms.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** GENERATED by tools/gen_vehicles.py - vehicle meshes (1 unit = 1/32 block, model = design (x, -y, z)). */
@SuppressWarnings("unused")
public final class VehicleModels {{
    private VehicleModels() {{}}

    /** Mesh per vehicle id. */
    public static final java.util.Map<String, java.util.function.Supplier<LayerDefinition>> LAYERS = new java.util.HashMap<>();
    /** Slash-separated paths (below the mesh root) of every named part, for the renderer's animation lookup. */
    public static final java.util.Map<String, String[]> PATHS = new java.util.HashMap<>();

    static {{
{chr(10).join(f'        LAYERS.put("{v[0]}", VehicleModels::{v[0]});' for v in vehicles)}
{chr(10).join(paths)}
    }}

{chr(10).join(methods)}}}
'''
    with open(JAVA, 'w') as f:
        f.write(java)


# ------------------------------------------------------------------ preview (flat shaded isometric)


def rotm(rx, ry, rz):
    rx, ry, rz = (math.radians(a) for a in (rx, ry, rz))
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def world_quads(root, show):
    quads = []

    def rec(p, M, t):
        if p.name.startswith(('upg_', 'alt_')) and p.name not in show:
            return
        R = rotm(*p.rot)
        piv = np.array(p.pivot)
        # world = M @ (R @ (x - piv) + piv - ppiv) + t   (pivots are absolute design coords of the unrotated frame)
        M2 = M @ R
        t2 = M @ (piv - R @ piv) + t
        for bx in p.boxes:
            cs = np.array([[x, y, z] for x in (bx.x0, bx.x1) for y in (bx.y0, bx.y1) for z in (bx.z0, bx.z1)])
            w = (M2 @ cs.T).T + t2
            for idx, n in (((0, 1, 3, 2), (-1, 0, 0)), ((4, 6, 7, 5), (1, 0, 0)), ((0, 4, 5, 1), (0, -1, 0)),
                           ((2, 3, 7, 6), (0, 1, 0)), ((0, 2, 6, 4), (0, 0, -1)), ((1, 5, 7, 3), (0, 0, 1))):
                quads.append((w[list(idx)], M2 @ np.array(n), bx.mat))
        for c in p.children:
            rec(c, M2, t2)
    rec(root, np.eye(3), np.zeros(3))
    return quads


def mat_rgb(m, painter):
    if m in ('paint', 'armor'):
        return np.array(PAL['nato_green'] if painter.scheme == 'nato' else PAL[painter.scheme], float)
    if m == 'tire':
        return np.array(MAT['rubber'], float)
    return np.array(MAT.get(m, (128, 128, 128)), float)


def render_iso(root, painter, show, size=640, yaw=-35, pitch=28, scale=None):
    quads = world_quads(root, show)
    V = rotm(pitch, 0, 0) @ rotm(0, yaw, 0)
    light = np.array([0.4, 0.8, 0.45]); light /= np.linalg.norm(light)
    proj = []
    for q, n, m in quads:
        vq = (V @ q.T).T
        vn = V @ n
        if vn[2] <= 0:   # facing away (the viewer sits on +z after the rotation)
            continue
        shade = 0.55 + 0.45 * max(0.0, float(np.dot(n, light)))
        proj.append((vq[:, 2].mean(), vq, mat_rgb(m, painter) * shade))
    allp = np.concatenate([p[1] for p in proj])
    lo, hi = allp[:, :2].min(0), allp[:, :2].max(0)
    s = scale or (size * 0.9 / max(hi - lo))
    img = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    c = (lo + hi) / 2
    for _, vq, col in sorted(proj, key=lambda p: p[0]):
        pts = [(size / 2 + (x - c[0]) * s, size / 2 - (y - c[1]) * s) for x, y, _ in vq]
        dr.polygon(pts, fill=tuple(int(min(255, v)) for v in col) + (255,))
    return img


def icon(vid, root, painter):
    big = render_iso(root, painter, {'alt_mg'}, size=256)
    bb = big.getbbox()
    big = big.crop(bb)
    side = max(big.size)
    sq = Image.new('RGBA', (side, side), (0, 0, 0, 0))
    sq.paste(big, ((side - big.size[0]) // 2, (side - big.size[1]) // 2))
    small = sq.resize((30, 30), Image.LANCZOS)
    out = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    out.paste(small, (1, 1))
    a = np.array(out)
    a[..., 3] = np.where(a[..., 3] > 110, 255, 0)
    path = os.path.join(RES, 'textures', 'item', vid + '.png')
    Image.fromarray(a).save(path)


# ================================================================== vehicles


def jeep():
    """Light utility vehicle: 4x4, open top, roll bar with a pintle-mounted heavy MG."""
    root = Part('root')
    body = root.child('body')
    # chassis and frame
    body.sym(0.5, 0.72, 0.38, 0.58, -2.15, 2.15, 'dark')
    body.b(-0.72, 0.72, 0.4, 0.5, 1.2, 1.7, 'dark')              # front axle beam
    body.b(-0.72, 0.72, 0.4, 0.5, -1.7, -1.2, 'dark')
    # tub: floor, sides, firewall, tailgate
    body.b(-0.98, 0.98, 0.58, 0.72, -1.9, 0.95, 'paint')
    body.sym(0.92, 1.06, 0.58, 1.16, -1.9, 0.95, 'paint')
    body.b(-0.98, 0.98, 0.72, 1.16, -1.92, -1.8, 'paint')         # tailgate
    body.b(-0.98, 0.98, 0.72, 1.3, 0.85, 0.95, 'paint')           # firewall
    body.sym(0.98, 1.08, 0.5, 0.6, -0.95, 0.9, 'dark')            # rocker / step
    # bonnet and wings
    body.b(-0.98, 0.98, 0.7, 1.2, 0.95, 2.2, 'paint')
    body.b(-0.6, 0.6, 1.2, 1.25, 1.05, 2.05, 'paint')             # bonnet bulge
    body.sym(0.98, 1.12, 0.88, 1.06, 0.92, 2.0, 'paint')          # front wheel flares
    body.sym(1.06, 1.12, 0.88, 1.06, -1.95, -0.95, 'paint')       # rear wheel flares
    body.sym(0.6, 0.92, 0.72, 1.0, -1.85, -1.05, 'paint')         # rear wheel housings (bench base)
    # front: grille, lights, bumper
    body.b(-0.72, 0.72, 0.62, 1.14, 2.2, 2.24, 'dark')
    for i in range(7):
        x = -0.6 + i * 0.2
        body.b(x - 0.03, x + 0.03, 0.66, 1.1, 2.24, 2.26, 'black')
    body.sym(0.76, 0.94, 0.94, 1.1, 2.2, 2.26, 'light')
    body.sym(0.78, 0.92, 0.82, 0.88, 2.2, 2.25, 'amber')
    body.b(-1.1, 1.1, 0.46, 0.64, 2.2, 2.36, 'dark')
    body.sym(0.55, 0.65, 0.4, 0.5, 2.3, 2.44, 'dark')             # tow hooks
    # windscreen
    body.sym(0.9, 0.98, 1.2, 1.78, 0.9, 0.98, 'paint')
    body.b(-0.98, 0.98, 1.72, 1.8, 0.9, 0.98, 'paint')
    body.b(-0.98, 0.98, 1.2, 1.26, 0.9, 0.98, 'paint')
    body.b(-0.04, 0.04, 1.26, 1.72, 0.91, 0.97, 'paint')
    body.b(-0.9, -0.04, 1.26, 1.72, 0.92, 0.95, 'glass')
    body.b(0.04, 0.9, 1.26, 1.72, 0.92, 0.95, 'glass')
    # cockpit
    body.b(-0.92, 0.92, 1.0, 1.22, 0.7, 0.85, 'dark')             # dashboard
    body.b(-0.5, -0.42, 1.02, 1.3, 0.56, 0.7, 'dark')             # steering column
    body.b(-0.64, -0.28, 1.3, 1.36, 0.5, 0.56, 'black')           # steering wheel rim
    body.b(-0.64, -0.28, 1.6, 1.66, 0.5, 0.56, 'black')
    body.b(-0.64, -0.58, 1.36, 1.6, 0.5, 0.56, 'black')
    body.b(-0.34, -0.28, 1.36, 1.6, 0.5, 0.56, 'black')
    body.sym(0.25, 0.75, 0.72, 0.9, -0.35, 0.2, 'seat')           # front seats
    body.sym(0.25, 0.75, 0.9, 1.45, -0.42, -0.3, 'seat')
    body.sym(0.62, 0.9, 1.0, 1.1, -1.8, -1.1, 'seat')             # rear bench cushions
    body.b(-0.12, 0.12, 0.72, 1.0, -0.3, 0.6, 'dark')             # transmission tunnel / radio
    body.b(-0.2, 0.2, 1.0, 1.18, -0.2, 0.3, 'seat')
    # rear: lights, bumper, antenna
    body.sym(0.8, 0.96, 0.98, 1.08, -1.95, -1.92, 'redlight')
    body.b(-1.06, 1.06, 0.5, 0.64, -2.06, -1.92, 'dark')
    body.b(0.88, 0.92, 1.16, 2.7, -1.86, -1.82, 'dark')
    # roll bar with pintle
    body.sym(0.88, 0.96, 1.16, 1.92, -0.98, -0.9, 'dark')
    body.b(-0.96, 0.96, 1.84, 1.92, -0.98, -0.9, 'dark')
    body.sym(0.88, 0.96, 1.16, 1.24, -1.85, -0.98, 'dark')
    body.b(-0.06, 0.06, 1.16, 1.84, -0.98, -0.9, 'dark')          # centre post
    # wheels: tyre (12-gon tread) + hub
    for name, x, z in (('wheel_fl', -0.9, 1.45), ('wheel_fr', 0.9, 1.45), ('wheel_rl', -0.9, -1.45), ('wheel_rr', 0.9, -1.45)):
        wh = root.child(name, (x, 0.45, z))
        wh.cyl_x(name + '_tyre', x, 0.45, z, 0.45, 0.34, 'tire', n=6)
        s = 1 if x > 0 else -1
        wh.cyl_x(name + '_hub', x + s * 0.03, 0.45, z, 0.22, 0.32, 'paint', n=4)
        wh.cyl_x(name + '_cap', x + s * 0.05, 0.45, z, 0.08, 0.32, 'dark', n=2)
    # turret: ring on top of the post; the gun cradle pitches
    tur = root.child('turret', (0, 1.92, -0.94))
    tur.b(-0.12, 0.12, 1.92, 2.02, -1.06, -0.82, 'dark')
    tur.b(-0.04, 0.04, 2.02, 2.2, -0.98, -0.9, 'dark')
    gun = tur.child('gun', (0, 2.2, -0.94))
    mg = gun.child('alt_mg')
    mg.b(-0.1, 0.1, 2.12, 2.36, -1.32, -0.62, 'dark')             # receiver
    mg.b(-0.08, 0.08, 2.36, 2.4, -1.2, -0.7, 'dark')              # feed cover
    mg.b(-0.12, -0.1, 2.16, 2.32, -1.1, -0.8, 'steel')            # charging handle
    mg.b(0.1, 0.3, 2.06, 2.3, -1.1, -0.85, 'can')                 # ammo can
    mg.b(-0.12, 0.12, 2.18, 2.3, -1.44, -1.32, 'dark')            # spade grips
    mg.sym(0.06, 0.1, 2.12, 2.36, -1.52, -1.44, 'black')
    mg.cyl_z('mg_jacket', 0, 2.24, -0.42, 0.07, 0.4, 'dark', n=4)
    mg.cyl_z('mg_barrel', 0, 2.24, 0.0, 0.035, 1.24, 'dark', n=2)
    mg.b(-0.05, 0.05, 2.21, 2.27, 0.62, 0.7, 'black')             # flash hider
    # grenade launcher alternative
    gl = gun.child('alt_gl')
    gl.b(-0.14, 0.14, 2.1, 2.38, -1.3, -0.5, 'dark')
    gl.b(-0.16, 0.16, 2.1, 2.3, -1.4, -1.3, 'dark')
    gl.sym(0.06, 0.1, 2.12, 2.34, -1.5, -1.4, 'black')
    gl.b(0.14, 0.42, 2.02, 2.32, -1.1, -0.78, 'can')
    gl.cyl_z('gl_barrel', 0, 2.24, -0.15, 0.08, 0.7, 'dark', n=4)
    gl.b(-0.1, 0.1, 2.14, 2.34, 0.15, 0.22, 'dark')
    # upgrades
    armor = root.child('upg_armor')
    armor.sym(1.06, 1.1, 0.62, 1.28, -0.88, 0.86, 'armor')        # door armour
    armor.b(-0.98, 0.98, 1.2, 1.24, 1.1, 2.15, 'armor')           # bonnet plate
    shield = gun.child('upg_shield')
    shield.b(-0.42, 0.42, 2.02, 2.62, -0.58, -0.52, 'armor')      # gun shield moves with the gun
    shield.sym(0.42, 0.46, 2.02, 2.56, -0.9, -0.52, 'armor')
    shield.b(-0.06, 0.06, 2.2, 2.3, -0.6, -0.5, 'black')
    lamp = root.child('upg_light')
    lamp.b(0.62, 0.68, 1.8, 1.9, 0.9, 0.98, 'dark')
    lamp.cyl_z('lamp_body', 0.65, 1.98, 0.96, 0.1, 0.2, 'dark', n=4)
    lamp.b(0.57, 0.73, 1.9, 2.06, 1.06, 1.08, 'light')
    cans = root.child('upg_fuel')
    for x in (-0.62, -0.2, 0.22, 0.64):
        cans.b(x - 0.18, x + 0.18, 0.66, 1.18, -2.18, -1.94, 'can')
        cans.b(x - 0.08, x + 0.08, 1.18, 1.24, -2.1, -2.02, 'dark')
    cans.b(-0.86, 0.86, 0.86, 0.9, -2.2, -2.16, 'dark')           # strap
    bar = root.child('upg_bullbar')
    bar.sym(0.6, 0.68, 0.5, 1.25, 2.36, 2.44, 'dark')
    bar.b(-0.68, 0.68, 1.18, 1.25, 2.36, 2.44, 'dark')
    bar.b(-0.68, 0.68, 0.86, 0.92, 2.38, 2.44, 'dark')
    bar.sym(0.6, 0.68, 0.5, 0.6, 2.24, 2.44, 'dark')
    return root, Painter('jeep', 'olive')


TREAD_PITCH = 0.1875   # blocks between track cleats (the renderer slides the cleats by distance mod pitch)


def running_gear(root, body, x0, x1, wheels, wr, wy, drive, idler, rear_drive):
    """Tracks for both sides: road wheels, drive sprocket, idler, the track belt and sliding cleats.

    wheels: z of the road wheels; drive / idler: (z, y, r). Part names wheel_l*/wheel_r* spin with their side's track,
    tread_l/tread_r slide along with it.
    """
    xm, w = (x0 + x1) / 2, x1 - x0
    zs, ys, rs = drive
    zi, yi, ri = idler
    zb0, zb1 = min(wheels) - wr * 0.6, max(wheels) + wr * 0.6   # bottom run
    zf, zr = (zs, zi) if not rear_drive else (zi, zs)
    yf, rf = (ys, rs) if not rear_drive else (yi, ri)
    yr, rr = (yi, ri) if not rear_drive else (ys, rs)
    ztop = max(rf, rr)
    for side, sgn in (('l', -1), ('r', 1)):
        X0, X1 = sorted((sgn * x0, sgn * x1))
        # belt: bottom run, front and rear runs around sprocket/idler, top run
        body.b(X0, X1, 0.0, 0.08, zb0, zb1, 'track')
        body.beam(f'belt_{side}_f1', X0, X1, (zb1, 0.04), (zf + rf, yf), 0.08, 'track')
        body.beam(f'belt_{side}_f2', X0, X1, (zf + rf, yf), (zf, yf + rf), 0.08, 'track')
        body.beam(f'belt_{side}_r1', X0, X1, (zb0, 0.04), (zr - rr, yr), 0.08, 'track')
        body.beam(f'belt_{side}_r2', X0, X1, (zr - rr, yr), (zr, yr + rr), 0.08, 'track')
        ytop = max(yf + rf, yr + rr)
        body.b(X0, X1, ytop - 0.08, ytop, zr, zf, 'track')
        # cleats on the bottom run (slide backwards when driving forwards)
        tr = root.child(f'tread_{side}', (0, 0, 0))
        z = zb0 + TREAD_PITCH * 0.5
        while z < zb1 - TREAD_PITCH * 0.5:
            tr.b(X0 - 0.03, X1 + 0.03, -0.0, 0.05, z - 0.04, z + 0.04, 'dark')
            z += TREAD_PITCH
        # road wheels: dual rubber-tyred discs with a hub
        for i, zw in enumerate(wheels):
            wh = root.child(f'wheel_{side}{i}', (sgn * xm, wy, zw))
            for k, f in enumerate((0.22, 0.78)):
                xx = sgn * (x0 + w * f)
                wh.cyl_x(f'wheel_{side}{i}_t{k}', xx, wy, zw, wr, w * 0.34, 'rubber', n=6)
                wh.cyl_x(f'wheel_{side}{i}_d{k}', xx + sgn * 0.01, wy, zw, wr * 0.78, w * 0.34, 'paint', n=4)
            wh.cyl_x(f'wheel_{side}{i}_hub', sgn * (x1 - 0.02), wy, zw, wr * 0.3, 0.06, 'dark', n=2)
            wh.star(f'wheel_{side}{i}_sp', sgn * (x1 - 0.03), wy, zw, wr * 0.7, 0.05, 0.04, 'dark', n=3)
        # drive sprocket (teeth) and idler
        sp = root.child(f'wheel_{side}_spr', (sgn * xm, ys, zs))
        sp.cyl_x(f'wheel_{side}_spr_c', sgn * xm, ys, zs, rs * 0.82, w * 0.8, 'dark', n=6)
        sp.star(f'wheel_{side}_spr_t', sgn * xm, ys, zs, rs, 0.07, w * 0.9, 'dark', n=6)
        sp.cyl_x(f'wheel_{side}_spr_h', sgn * (x1 - 0.02), ys, zs, rs * 0.35, 0.06, 'steel', n=3)
        idl = root.child(f'wheel_{side}_idl', (sgn * xm, yi, zi))
        idl.cyl_x(f'wheel_{side}_idl_c', sgn * xm, yi, zi, ri, w * 0.8, 'paint', n=6)
        idl.cyl_x(f'wheel_{side}_idl_h', sgn * (x1 - 0.02), yi, zi, ri * 0.35, 0.06, 'dark', n=3)


def smoke_dischargers(part, x, y, z, sgn, name):
    """Four launcher tubes on a bracket, angled up and out."""
    g = part.child(name, (x, y, z), (-28, sgn * 25, 0))
    g.b(x - 0.18, x + 0.18, y - 0.06, y + 0.02, z - 0.2, z + 0.06, 'dark')
    for i in range(4):
        xx = x - 0.135 + i * 0.09
        g.b(xx - 0.04, xx + 0.04, y + 0.02, y + 0.1, z - 0.18, z + 0.14, 'dark')
        g.b(xx - 0.03, xx + 0.03, y + 0.03, y + 0.09, z + 0.14, z + 0.15, 'black')
    return g


def camo_net(part, name, x0, x1, y, z0, z1, seed, drape=0.35):
    """Camouflage net draped over a deck: overlapping ragged sheets that hang down the sides."""
    rng = random.Random(seed)
    g = part.child(name)
    z = z0
    while z < z1:
        dz = rng.uniform(0.45, 0.8)
        lift = rng.uniform(0.02, 0.12)
        g.b(x0 - 0.05, x1 + 0.05, y + lift, y + lift + 0.04, z, min(z1, z + dz), 'net')
        for sx in (x0 - 0.05, x1 + 0.01):
            hang = drape * rng.uniform(0.5, 1.1)
            g.b(sx, sx + 0.04, y + lift - hang, y + lift + 0.04, z + 0.05, min(z1, z + dz) - 0.05, 'net')
        if rng.random() < 0.6:   # bunched-up fold
            fx = rng.uniform(x0 + 0.2, x1 - 0.5)
            g.b(fx, fx + rng.uniform(0.3, 0.6), y + lift, y + lift + 0.14, z + 0.1, z + dz * 0.7, 'net')
        z += dz * 0.85
    return g


def tank():
    """Main battle tank: tracked, welded turret with wedge armour, 120 mm smoothbore, coax MG."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.06, 1.6, [-2.25, -1.45, -0.65, 0.15, 0.95, 1.75], 0.3, 0.32,
                 drive=(-2.95, 0.66, 0.3), idler=(2.75, 0.62, 0.27), rear_drive=True)
    # lower hull between the tracks, sponsons over them
    body.b(-1.06, 1.06, 0.28, 1.06, -3.05, 2.55, 'paint')
    body.b(-1.68, 1.68, 1.04, 1.34, -3.2, 2.3, 'armor')
    # glacis: upper plate up to the turret ring, lower plate down to the belly
    body.beam('glacis_u', -1.08, 1.08, (2.3, 1.3), (3.3, 1.04), 0.1, 'armor')
    body.beam('glacis_l', -1.06, 1.06, (3.28, 1.06), (2.55, 0.3), 0.1, 'armor')
    body.b(-1.06, 1.06, 0.3, 1.06, 2.5, 2.9, 'paint')
    body.sym(1.08, 1.66, 1.0, 1.08, 2.3, 3.25, 'paint')           # front mudguards
    body.sym(1.08, 1.66, 1.0, 1.08, -3.35, -3.2, 'paint')
    # side skirts with an armoured front section
    body.sym(1.66, 1.73, 0.46, 1.08, -3.0, 2.05, 'armor')
    body.sym(1.66, 1.76, 0.4, 1.08, 2.05, 2.95, 'armor')
    for z in (-2.2, -1.2, -0.2, 0.8, 1.8):
        body.sym(1.73, 1.75, 0.5, 1.04, z - 0.02, z + 0.02, 'dark')  # skirt seams
    # front details: headlight guards, driver hatch and periscopes, spare track links, tow hooks
    body.sym(1.2, 1.5, 1.08, 1.3, 2.3, 2.42, 'dark')
    body.sym(1.26, 1.44, 1.12, 1.26, 2.42, 2.44, 'light')
    body.b(-0.35, 0.35, 1.3, 1.38, 1.75, 2.2, 'paint')
    body.b(-0.3, 0.3, 1.38, 1.46, 1.9, 1.98, 'dark')
    body.b(-0.26, 0.26, 1.4, 1.44, 1.98, 2.0, 'glass')
    for i in range(3):
        x = -0.65 + i * 0.65
        body.beam(f'spare_link{i}', x - 0.28, x + 0.28, (2.95, 1.15), (3.15, 1.09), 0.06, 'track')
    body.sym(0.5, 0.64, 0.26, 0.42, 2.85, 3.05, 'dark')
    # engine deck: raised grilles, access panels, exhausts, rear plate
    body.b(-1.2, 1.2, 1.34, 1.42, -3.15, -1.7, 'paint')
    for i in range(7):
        z = -3.0 + i * 0.19
        body.b(-1.0, -0.15, 1.42, 1.44, z, z + 0.1, 'black')
        body.b(0.15, 1.0, 1.42, 1.44, z, z + 0.1, 'black')
    body.b(-0.08, 0.08, 1.42, 1.48, -3.1, -1.75, 'dark')
    body.b(-1.2, 1.2, 0.7, 1.3, -3.25, -3.2, 'dark')                # rear grille
    for i in range(5):
        y = 0.78 + i * 0.1
        body.b(-1.1, 1.1, y, y + 0.04, -3.27, -3.25, 'black')
    body.sym(1.25, 1.55, 1.1, 1.24, -3.26, -3.2, 'redlight')
    body.sym(0.5, 0.66, 0.4, 0.56, -3.25, -3.05, 'dark')
    body.b(1.3, 1.62, 1.34, 1.52, -3.05, -2.5, 'can')               # stowage box on the right sponson
    body.b(-1.62, -1.3, 1.34, 1.5, -2.95, -2.15, 'dark')            # tool box
    body.b(-1.66, -1.6, 1.1, 1.14, -2.0, 1.6, 'dark')               # tow cable along the left side
    body.sym(1.5, 1.56, 1.34, 1.36, -1.6, 1.9, 'dark')             # hand rails
    # turret: wedge front, flat sides, bustle with a stowage basket
    tc = (0, 1.34, -0.3)
    tur = root.child('turret', tc)
    tur.b(-1.15, 1.15, 1.34, 2.04, -1.75, 0.95, 'armor')
    tur.b(-1.12, 1.12, 2.04, 2.08, -1.7, 0.9, 'paint')              # roof plate
    tur.yplate('cheek_l', (-1.15, 0.95), (-0.42, 1.9), 1.34, 2.04, 0.7, 'armor')
    tur.yplate('cheek_r', (1.15, 0.95), (0.42, 1.9), 1.34, 2.04, -0.7, 'armor')
    tur.b(-0.45, 0.45, 1.36, 1.5, 0.9, 1.9, 'armor')                # chin under the mantlet
    tur.b(-1.0, 1.0, 1.42, 1.98, -2.6, -1.75, 'armor')               # bustle
    tur.b(-1.02, 1.02, 1.98, 2.0, -2.55, -1.75, 'paint')
    for x in (-0.95, -0.32, 0.32, 0.95):                             # basket rails
        tur.b(x - 0.03, x + 0.03, 1.5, 1.92, -3.0, -2.6, 'dark')
    tur.b(-1.0, 1.0, 1.86, 1.92, -3.02, -2.96, 'dark')
    tur.b(-1.0, 1.0, 1.5, 1.56, -3.02, -2.96, 'dark')
    tur.b(-0.9, 0.2, 1.56, 1.86, -2.95, -2.62, 'canvas')             # rolled tarp and kit in the basket
    tur.b(0.3, 0.88, 1.56, 1.8, -2.92, -2.65, 'can')
    # roof: commander cupola with periscopes, loader hatch, gunner sight, antennas
    tur.b(0.27, 0.83, 2.08, 2.22, -1.03, -0.47, 'paint')
    tur.b(0.32, 0.78, 2.22, 2.3, -0.98, -0.52, 'dark')
    for k in range(4):
        z = -0.98 + k * 0.15
        tur.b(0.25, 0.27, 2.12, 2.18, z, z + 0.08, 'glass')
        tur.b(0.83, 0.85, 2.12, 2.18, z, z + 0.08, 'glass')
    tur.b(0.32, 0.78, 2.12, 2.18, -0.47, -0.45, 'glass')
    tur.b(-0.85, -0.3, 2.08, 2.13, -1.1, -0.55, 'paint')             # loader hatch
    tur.b(-0.8, -0.35, 2.13, 2.15, -1.0, -0.95, 'dark')
    tur.b(0.4, 0.8, 2.04, 2.3, 0.15, 0.6, 'paint')                   # gunner primary sight
    tur.b(0.44, 0.76, 2.1, 2.26, 0.6, 0.62, 'glass')
    tur.b(0.44, 0.76, 2.26, 2.32, 0.2, 0.66, 'dark')
    tur.b(-0.95, -0.9, 2.0, 3.1, -2.5, -2.45, 'dark')
    tur.b(0.9, 0.95, 2.0, 2.9, -2.5, -2.45, 'dark')
    tur.b(-0.98, -0.88, 2.0, 2.06, -2.53, -2.42, 'dark')
    tur.b(0.88, 0.98, 2.0, 2.06, -2.53, -2.42, 'dark')
    tur.sym(1.15, 1.2, 1.5, 1.9, -1.2, 0.2, 'dark')                  # side stowage rails
    tur.b(1.2, 1.42, 1.5, 1.82, -1.1, -0.4, 'can')                   # ammo box on the right side
    tur.b(-1.38, -1.2, 1.52, 1.86, -1.4, -0.3, 'canvas')            # bedroll on the left side
    # main gun: mantlet, barrel with thermal sleeve and bore evacuator; the barrel recoils into the turret
    gp = (0, 1.72, 1.55)
    gun = tur.child('gun', gp)
    gun.b(-0.38, 0.38, 1.46, 1.98, 1.35, 2.0, 'armor')
    gun.b(-0.3, 0.3, 1.5, 1.94, 2.0, 2.06, 'dark')
    gun.b(0.22, 0.32, 1.58, 1.68, 2.0, 2.1, 'black')                 # coax port
    rec = gun.child('recoil', gp)
    rec.cyl_z('barrel', 0, 1.72, 3.5, 0.085, 3.0, 'dark', n=4)
    rec.cyl_z('sleeve1', 0, 1.72, 2.5, 0.11, 0.8, 'paint', n=4)
    rec.cyl_z('evacuator', 0, 1.72, 3.2, 0.14, 0.45, 'paint', n=4)
    rec.cyl_z('sleeve2', 0, 1.72, 3.95, 0.105, 0.9, 'paint', n=4)
    rec.b(-0.05, 0.05, 1.82, 1.88, 4.86, 4.98, 'dark')               # muzzle reference sensor
    rec.cyl_z('muzzle', 0, 1.72, 4.97, 0.1, 0.06, 'black', n=4)
    # ---- upgrades
    era = root.child('upg_era')
    for z in (-2.7, -2.15, -1.6, -1.05, -0.5, 0.05, 0.6, 1.15, 1.7, 2.25):
        era.sym(1.75, 1.85, 0.6, 1.0, z, z + 0.5, 'armor')
    for x in (-0.8, -0.27, 0.27, 0.8):
        era.beam(f'era_g{int(x * 100)}', x - 0.25, x + 0.25, (2.5, 1.32), (3.2, 1.12), 0.22, 'armor')
    era_t = tur.child('upg_era_t')
    era_t.yplate('era_cl', (-1.25, 0.9), (-0.55, 1.8), 1.42, 1.98, -0.12, 'armor')
    era_t.yplate('era_cr', (1.25, 0.9), (0.55, 1.8), 1.42, 1.98, 0.12, 'armor')
    for z in (-1.5, -0.95, -0.4):
        era_t.sym(1.15, 1.25, 1.42, 1.96, z, z + 0.5, 'armor')
    rws = tur.child('upg_rws')
    rws.b(-0.7, -0.3, 2.08, 2.2, -0.45, -0.05, 'dark')               # base on the loader's side
    rws.b(-0.56, -0.44, 2.2, 2.4, -0.3, -0.2, 'dark')
    rp = rws.child('pitch_rws', (-0.5, 2.48, -0.25))
    rp.b(-0.72, -0.28, 2.38, 2.6, -0.55, 0.05, 'paint')             # cradle
    rp.b(-0.72, -0.56, 2.38, 2.62, 0.05, 0.25, 'dark')               # sensor head
    rp.b(-0.7, -0.58, 2.44, 2.56, 0.25, 0.27, 'glass')
    rp.b(-0.28, -0.08, 2.36, 2.56, -0.5, -0.15, 'can')               # ammo box
    rp.cyl_z('rws_barrel', -0.44, 2.5, 0.55, 0.035, 1.1, 'dark', n=2)
    rp.cyl_z('rws_jacket', -0.44, 2.5, 0.15, 0.06, 0.3, 'dark', n=4)
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, -1.1, 1.98, 0.5, -1, 'smk_l')
    smoke_dischargers(smoke, 1.1, 1.98, 0.5, 1, 'smk_r')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.6, 1.6, 1.44, -3.2, -1.6, 5, drape=0.3)
    camo_net(camo, 'camo_front', -1.6, 1.6, 1.34, 1.4, 2.3, 6, drape=0.25)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -1.2, 1.2, 2.08, -2.6, 0.6, 7, drape=0.45)
    eng = root.child('upg_engine')
    eng.sym(0.95, 1.45, 1.42, 1.82, -2.95, -2.2, 'paint')            # extra air filter housings
    eng.sym(1.0, 1.4, 1.82, 1.86, -2.9, -2.25, 'black')
    eng.sym(1.05, 1.35, 1.52, 1.56, -2.21, -2.19, 'black')
    eng.cyl_z('exh_l', -0.7, 1.05, -3.42, 0.1, 0.35, 'dark', n=4)    # big exhaust outlets
    eng.cyl_z('exh_r', 0.7, 1.05, -3.42, 0.1, 0.35, 'dark', n=4)
    eng.b(-1.0, 1.0, 0.9, 1.2, -3.32, -3.26, 'steel')
    return root, Painter('tank', 'nato')


def ifv():
    """Infantry fighting vehicle: tracked, front engine, rear troop door, two-man turret with a 25 mm autocannon."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 0.98, 1.44, [-2.05, -1.3, -0.55, 0.2, 0.95, 1.7], 0.27, 0.29,
                 drive=(2.5, 0.6, 0.27), idler=(-2.6, 0.52, 0.25), rear_drive=False)
    body.b(-0.98, 0.98, 0.26, 1.0, -2.85, 2.2, 'paint')
    body.b(-1.52, 1.52, 0.98, 1.56, -2.95, 1.75, 'armor')
    body.beam('glacis_u', -1.52, 1.52, (1.75, 1.54), (2.95, 0.98), 0.1, 'armor')
    body.beam('glacis_l', -0.98, 0.98, (2.95, 1.0), (2.45, 0.28), 0.1, 'armor')
    body.b(-0.98, 0.98, 0.3, 1.0, 2.2, 2.65, 'paint')
    body.sym(0.98, 1.52, 0.98, 1.04, 1.75, 3.0, 'paint')             # front mudguards
    # side skirts
    body.sym(1.52, 1.58, 0.48, 1.0, -2.85, 2.6, 'armor')
    for z in (-1.9, -0.9, 0.1, 1.1, 2.0):
        body.sym(1.58, 1.6, 0.52, 0.96, z - 0.02, z + 0.02, 'dark')
    # engine grilles on the front right, driver hatch front left
    for i in range(5):
        z = 1.0 + i * 0.15
        body.b(0.2, 1.3, 1.56, 1.58, z, z + 0.08, 'black')
    body.b(-1.2, -0.5, 1.56, 1.62, 0.9, 1.5, 'paint')
    body.b(-1.15, -0.55, 1.62, 1.66, 1.45, 1.5, 'glass')
    body.sym(1.1, 1.4, 1.2, 1.38, 2.25, 2.3, 'dark')                 # headlight guards on the glacis
    body.sym(1.16, 1.34, 1.24, 1.34, 2.3, 2.32, 'light')
    body.beam('trim_vane', -1.3, 1.3, (2.2, 1.28), (2.6, 1.06), 0.04, 'paint')  # folded trim vane
    body.sym(0.5, 0.62, 0.26, 0.4, 2.6, 2.8, 'dark')
    # roof hatches over the troop compartment, rear door with vision block, stowage
    body.b(-0.9, -0.1, 1.56, 1.6, -2.6, -1.3, 'paint')
    body.b(0.1, 0.9, 1.56, 1.6, -2.6, -1.3, 'paint')
    body.b(-0.9, 0.9, 1.6, 1.62, -1.98, -1.92, 'dark')
    body.b(-0.62, 0.62, 0.34, 1.45, -3.0, -2.95, 'paint')            # troop door
    body.b(-0.58, 0.58, 0.38, 1.41, -3.02, -3.0, 'armor')
    body.b(-0.12, 0.12, 1.05, 1.25, -3.04, -3.02, 'glass')
    body.b(0.3, 0.4, 0.8, 0.9, -3.05, -3.02, 'dark')                 # door handle
    body.sym(1.0, 1.45, 1.0, 1.5, -3.1, -2.95, 'can')                # stowage boxes either side of the door
    body.sym(1.1, 1.35, 1.2, 1.3, -3.11, -3.1, 'redlight')
    body.sym(0.4, 0.55, 0.3, 0.45, -3.05, -2.85, 'dark')
    body.sym(1.45, 1.5, 1.56, 1.62, -2.6, 1.5, 'dark')               # roof edge rails
    body.b(-1.5, -1.38, 1.56, 1.72, -1.2, -0.4, 'canvas')            # bedroll
    body.b(1.32, 1.5, 1.56, 1.78, -2.9, -2.4, 'can')                 # water cans
    # turret: two-man, sloped front, panoramic sight mast
    tc = (0, 1.56, 0.0)
    tur = root.child('turret', tc)
    tur.b(-0.88, 0.88, 1.56, 2.08, -1.0, 0.55, 'armor')
    tur.b(-0.84, 0.84, 2.08, 2.12, -0.95, 0.5, 'paint')
    tur.beam('tur_front', -0.88, 0.88, (0.55, 2.08), (1.0, 1.62), 0.12, 'armor')
    tur.b(-0.88, 0.88, 1.56, 1.66, 0.55, 1.0, 'armor')
    tur.yplate('tur_cl', (-0.88, -1.0), (-0.7, -1.3), 1.6, 2.04, 0.3, 'armor')
    tur.b(-0.8, 0.8, 1.62, 2.02, -1.35, -1.0, 'armor')               # small bustle
    tur.b(-0.75, -0.25, 2.12, 2.16, -0.8, -0.3, 'paint')             # commander hatch
    tur.b(0.25, 0.7, 2.12, 2.16, -0.6, -0.15, 'paint')               # gunner hatch
    tur.b(0.4, 0.7, 2.08, 2.3, 0.15, 0.45, 'paint')                  # gunner sight
    tur.b(0.43, 0.67, 2.14, 2.26, 0.45, 0.47, 'glass')
    tur.b(-0.5, -0.4, 2.12, 2.5, -0.55, -0.45, 'dark')               # commander panoramic sight
    tur.b(-0.6, -0.3, 2.5, 2.72, -0.65, -0.35, 'paint')
    tur.b(-0.56, -0.34, 2.55, 2.67, -0.35, -0.33, 'glass')
    tur.b(0.75, 0.79, 2.1, 3.0, -1.3, -1.26, 'dark')                 # antenna
    tur.sym(0.88, 0.92, 1.7, 1.95, -0.9, 0.3, 'dark')                # side rails
    # autocannon with muzzle brake; coax beside it
    gp = (0, 1.86, 0.9)
    gun = tur.child('gun', gp)
    gun.b(-0.24, 0.24, 1.7, 2.02, 0.75, 1.15, 'armor')
    gun.b(0.24, 0.36, 1.76, 1.88, 0.9, 1.15, 'dark')                 # coax
    gun.b(0.27, 0.33, 1.79, 1.85, 1.15, 1.3, 'black')
    rec = gun.child('recoil', gp)
    rec.cyl_z('ac_barrel', 0, 1.86, 2.25, 0.05, 2.2, 'dark', n=4)
    rec.cyl_z('ac_jacket', 0, 1.86, 1.35, 0.08, 0.4, 'dark', n=4)
    rec.b(-0.08, 0.08, 1.78, 1.94, 3.25, 3.42, 'dark')               # muzzle brake
    rec.b(-0.09, 0.09, 1.82, 1.9, 3.28, 3.39, 'black')
    # ---- upgrades
    slat = root.child('upg_slat')
    for sgn, nm in ((-1, 'l'), (1, 'r')):
        xo = sgn * 1.68
        for i, y in enumerate((0.62, 0.86, 1.1, 1.34, 1.56)):
            slat.b(min(xo, xo + sgn * 0.04), max(xo, xo + sgn * 0.04), y, y + 0.04, -2.8, 1.7, 'dark')
        for z in (-2.8, -1.9, -1.0, -0.1, 0.8, 1.66):
            slat.b(min(xo, xo + sgn * 0.06), max(xo, xo + sgn * 0.06), 0.58, 1.62, z, z + 0.06, 'dark')
            slat.b(min(sgn * 1.52, xo), max(sgn * 1.52, xo), 1.2, 1.25, z, z + 0.05, 'dark')   # brackets
    for i, y in enumerate((0.95, 1.2, 1.45)):
        slat.b(-1.45, 1.45, y, y + 0.04, -3.32, -3.28, 'dark')       # rear cage, clear of the door
    for x in (-1.45, -0.68, 0.68, 1.45):
        slat.b(x - 0.03, x + 0.03, 0.9, 1.52, -3.34, -3.26, 'dark')
        slat.b(x - 0.03, x + 0.03, 1.46, 1.52, -3.3, -2.95, 'dark')
    atgm = tur.child('upg_atgm')
    atgm.b(-0.98, -0.88, 1.7, 1.86, -0.5, -0.2, 'dark')              # mounting arm
    ap = atgm.child('pitch_atgm', (-1.1, 1.92, -0.2))
    ap.b(-1.32, -0.9, 1.74, 2.12, -0.75, 0.55, 'paint')              # twin launcher box
    ap.b(-1.3, -0.92, 1.92, 1.94, -0.75, 0.55, 'dark')
    ap.b(-1.28, -1.13, 1.77, 1.91, 0.55, 0.57, 'dark')
    ap.b(-1.09, -0.94, 1.77, 1.91, 0.55, 0.57, 'dark')
    ap.b(-1.28, -1.13, 1.95, 2.09, 0.55, 0.57, 'dark')
    ap.b(-1.09, -0.94, 1.95, 2.09, 0.55, 0.57, 'dark')
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, -0.72, 2.12, 0.35, -1, 'smk_l')
    smoke_dischargers(smoke, 0.72, 2.12, 0.1, 1, 'smk_r')
    lamp = tur.child('upg_light')
    lamp.b(0.52, 0.6, 2.3, 2.42, 0.25, 0.35, 'dark')
    lamp.cyl_z('lamp_body', 0.56, 2.5, 0.35, 0.1, 0.22, 'dark', n=4)
    lamp.b(0.48, 0.64, 2.42, 2.58, 0.46, 0.48, 'light')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.5, 1.5, 1.62, -2.95, -1.1, 8, drape=0.35)
    camo_net(camo, 'camo_front', -1.5, 1.5, 1.58, 0.95, 1.75, 9, drape=0.3)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -0.9, 0.9, 2.16, -1.3, 0.5, 10, drape=0.35)
    return root, Painter('ifv', 'olive')


def split_long(root, max_len):
    """Cut boxes that are long along z into pieces: the box UV layout wastes a d x d square per box, which for a
    frame rail or a launch tube is most of its texture area."""
    for p in root.walk():
        out = []
        for bx in p.boxes:
            n = int(math.ceil((bx.z1 - bx.z0) / max_len - 1e-6))
            if n <= 1:
                out.append(bx)
                continue
            step = (bx.z1 - bx.z0) / n
            for k in range(n):
                out.append(Box(bx.x0, bx.x1, bx.y0, bx.y1, bx.z0 + k * step, bx.z0 + (k + 1) * step, bx.mat))
        p.boxes = out


def rocket_truck():
    """6x6 cab-over truck with a 12-tube artillery rocket pod on a turntable behind the cab."""
    root = Part('root')
    body = root.child('body')
    # frame and rear deck
    body.sym(0.42, 0.6, 0.75, 1.0, -3.7, 3.5, 'dark')
    for z in (-3.3, -1.95, -0.6, 0.8, 2.1, 3.3):
        body.b(-0.6, 0.6, 0.8, 0.95, z, z + 0.12, 'dark')            # cross members
    body.b(-1.2, 1.2, 1.15, 1.3, -3.75, 1.85, 'paint')               # deck
    body.sym(1.18, 1.22, 1.0, 1.3, -3.75, 1.85, 'paint')             # deck edge
    body.sym(0.75, 1.24, 1.12, 1.15, -3.25, -0.65, 'dark')           # rear mudguards
    # cab (cab-over-engine)
    body.b(-1.2, 1.2, 1.15, 2.15, 2.0, 3.72, 'paint')
    body.b(-1.2, 1.2, 2.15, 2.65, 2.0, 3.62, 'paint')
    body.b(-1.22, 1.22, 2.65, 2.76, 1.98, 3.74, 'paint')             # roof
    body.b(0.25, 0.8, 2.76, 2.8, 2.45, 2.95, 'dark')                 # roof hatch
    body.b(-1.08, -0.04, 2.2, 2.6, 3.62, 3.68, 'glass')              # split windscreen
    body.b(0.04, 1.08, 2.2, 2.6, 3.62, 3.68, 'glass')
    body.b(-1.2, 1.2, 2.6, 2.65, 3.62, 3.7, 'paint')
    body.sym(1.2, 1.23, 2.2, 2.58, 2.95, 3.5, 'glass')               # door windows
    body.sym(1.2, 1.23, 2.2, 2.58, 2.3, 2.7, 'glass')
    body.sym(1.2, 1.24, 1.2, 2.62, 2.85, 2.9, 'dark')                # door seams
    body.sym(1.2, 1.24, 1.75, 1.8, 3.1, 3.4, 'dark')                 # door handles
    body.sym(1.22, 1.3, 2.2, 2.25, 3.42, 3.46, 'dark')               # mirror arms
    body.sym(1.28, 1.34, 1.95, 2.45, 3.4, 3.47, 'dark')
    body.sym(0.95, 1.22, 0.86, 0.92, 2.95, 3.45, 'dark')             # step
    # front: grille, lights, bumper, winch
    body.b(-0.7, 0.7, 1.25, 1.95, 3.72, 3.75, 'dark')
    for i in range(6):
        y = 1.32 + i * 0.11
        body.b(-0.66, 0.66, y, y + 0.05, 3.75, 3.77, 'black')
    body.sym(0.82, 1.08, 1.3, 1.5, 3.72, 3.77, 'light')
    body.sym(0.86, 1.04, 1.55, 1.61, 3.72, 3.76, 'amber')
    body.b(-1.25, 1.25, 0.78, 1.02, 3.6, 3.92, 'dark')
    body.b(-0.4, 0.4, 0.82, 1.0, 3.92, 4.02, 'steel')                # winch drum
    body.sym(0.55, 0.68, 0.84, 0.96, 3.92, 4.06, 'dark')             # tow hooks
    # behind the cab: exhaust stack, air intake, spare wheel
    body.b(1.0, 1.12, 1.3, 3.0, 1.84, 1.96, 'dark')
    body.b(0.98, 1.14, 3.0, 3.06, 1.82, 1.98, 'black')
    body.b(-1.16, -0.94, 1.3, 2.9, 1.8, 1.98, 'dark')
    body.b(-1.2, -0.9, 2.9, 3.05, 1.76, 2.02, 'dark')
    # side lockers and fuel tank between the axles
    body.b(0.86, 1.22, 0.55, 1.12, -0.6, 1.75, 'paint')
    body.b(1.22, 1.24, 0.65, 1.05, -0.5, 0.55, 'dark')
    body.b(1.22, 1.24, 0.65, 1.05, 0.65, 1.65, 'dark')
    body.cyl_z('fueltank', -1.0, 0.85, 0.55, 0.28, 2.2, 'dark', n=4)
    # rear: bumper, lights, raised stabiliser jacks
    body.b(-1.2, 1.2, 0.8, 1.0, -3.84, -3.7, 'dark')
    body.sym(0.82, 1.05, 0.92, 1.04, -3.86, -3.82, 'redlight')
    body.sym(1.05, 1.18, 0.45, 1.15, -3.6, -3.42, 'dark')
    body.sym(1.0, 1.23, 0.4, 0.46, -3.65, -3.37, 'steel')
    # wheels: 6x6, the front pair steers
    for name, x, z in (('wheel_fl', -1.0, 2.6), ('wheel_fr', 1.0, 2.6), ('wheel_ml', -1.0, -1.35), ('wheel_mr', 1.0, -1.35),
                       ('wheel_rl', -1.0, -2.55), ('wheel_rr', 1.0, -2.55)):
        wh = root.child(name, (x, 0.55, z))
        wh.cyl_x(name + '_tyre', x, 0.55, z, 0.55, 0.42, 'tire', n=6)
        sg = 1 if x > 0 else -1
        wh.cyl_x(name + '_hub', x + sg * 0.03, 0.55, z, 0.28, 0.4, 'paint', n=4)
        wh.cyl_x(name + '_cap', x + sg * 0.05, 0.55, z, 0.1, 0.4, 'dark', n=2)
    # turntable with the launcher cradle; the pod elevates around its rear trunnions
    tur = root.child('turret', (0, 1.5, -1.2))
    tur.b(-0.8, 0.8, 1.3, 1.45, -2.0, -0.4, 'dark')
    tur.b(-0.7, 0.7, 1.45, 1.55, -1.9, -0.5, 'paint')
    tur.sym(0.66, 0.78, 1.55, 2.12, -3.06, -2.74, 'paint')           # trunnion yokes
    tur.beam('yoke_l', -0.78, -0.66, (-1.0, 1.52), (-2.9, 1.95), 0.12, 'paint')
    tur.beam('yoke_r', 0.66, 0.78, (-1.0, 1.52), (-2.9, 1.95), 0.12, 'paint')
    tur.b(-0.5, -0.1, 1.55, 1.95, -1.6, -1.1, 'paint')               # traverse drive / sight box
    tur.b(-0.46, -0.14, 1.62, 1.8, -1.1, -1.08, 'glass')
    gun = tur.child('gun', (0, 2.0, -2.9))
    gun.b(-0.62, 0.62, 1.5, 1.57, -3.05, 0.6, 'paint')               # bottom plate
    gun.sym(0.58, 0.64, 1.55, 2.45, -3.05, 0.6, 'paint')             # side plates
    for z in (-2.9, -1.6, -0.3, 0.45):
        gun.b(-0.64, 0.64, 2.44, 2.5, z, z + 0.12, 'dark')           # straps
    gun.sym(0.64, 0.7, 1.95, 2.05, -2.95, -2.85, 'steel')            # trunnion pins
    for i in range(12):
        x, y = ((i % 4) - 1.5) * 0.28, 2.0 + ((i // 4) - 1) * 0.28
        gun.cyl_z(f'tube{i}', x, y, -1.22, 0.125, 3.76, 'paint', n=2)
        gun.b(x - 0.09, x + 0.09, y - 0.09, y + 0.09, 0.66, 0.67, 'black')
        gun.b(x - 0.09, x + 0.09, y - 0.09, y + 0.09, -3.11, -3.1, 'black')
        r = gun.child(f'rkt_{i}')
        r.b(x - 0.07, x + 0.07, y - 0.07, y + 0.07, 0.55, 0.72, 'steel')
        r.b(x - 0.035, x + 0.035, y - 0.035, y + 0.035, 0.72, 0.76, 'steel')
    # ---- upgrades
    arm = root.child('upg_armor')
    arm.sym(1.23, 1.28, 1.2, 2.12, 2.05, 3.6, 'armor')              # door plates
    arm.b(-1.22, 1.22, 2.76, 2.82, 2.0, 3.72, 'armor')               # roof plate
    arm.b(-1.24, 1.24, 1.15, 1.22, 3.72, 3.8, 'armor')
    for i in range(5):
        y = 2.24 + i * 0.08
        arm.b(-1.1, 1.1, y, y + 0.025, 3.69, 3.72, 'dark')           # window grille
    for x in (-0.75, -0.35, 0.35, 0.75):
        arm.b(x - 0.015, x + 0.015, 2.2, 2.6, 3.69, 3.72, 'dark')
    arm.sym(1.23, 1.26, 2.24, 2.56, 2.3, 3.5, 'dark')
    fcs = tur.child('upg_fcs')
    fcs.b(0.82, 0.94, 1.45, 2.45, -1.0, -0.88, 'dark')               # mast
    fcs.b(0.72, 1.06, 2.45, 2.7, -1.2, -0.7, 'dark')                 # laser rangefinder head
    fcs.b(0.76, 0.88, 2.5, 2.64, -0.7, -0.68, 'glass')
    fcs.b(0.92, 1.02, 2.52, 2.62, -0.7, -0.68, 'redlight')
    fcs.b(0.84, 0.88, 2.7, 3.3, -1.0, -0.96, 'black')                # antenna
    crane = root.child('upg_crane')
    crane.b(0.82, 1.08, 1.3, 1.45, -3.7, -3.4, 'dark')
    crane.b(0.88, 1.02, 1.45, 3.0, -3.62, -3.48, 'paint')            # post
    crane.beam('crane_boom', 0.89, 1.01, (-3.55, 2.95), (-1.7, 3.15), 0.13, 'paint')
    crane.b(0.93, 0.97, 2.45, 3.12, -1.78, -1.74, 'black')           # cable
    crane.b(0.9, 1.0, 2.36, 2.46, -1.82, -1.7, 'dark')               # hook
    crane.beam('crane_ram', 0.9, 1.0, (-3.5, 1.9), (-2.7, 3.0), 0.08, 'steel')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_cab', -1.25, 1.25, 2.78, 2.0, 3.7, 12, drape=0.3)
    camo_t = gun.child('upg_camo_t')
    camo_net(camo_t, 'camo_pod', -0.66, 0.66, 2.5, -3.0, 0.5, 13, drape=0.35)
    cans = root.child('upg_fuel')
    for z in (-0.45, 0.0, 0.45, 0.9, 1.35):
        cans.b(-1.4, -1.12, 0.5, 1.02, z, z + 0.36, 'can')
        cans.b(-1.32, -1.2, 1.02, 1.08, z + 0.1, z + 0.26, 'dark')
    cans.b(-1.42, -1.38, 0.74, 0.78, -0.5, 1.75, 'dark')
    split_long(root, 1.3)
    return root, Painter('rocket_truck', 'olive')


def helicopter():
    """Two-seat attack helicopter after the AH-64 Apache: a deep, slab-sided fuselage whose flat canopy panes sit flush
    with its sides (gunner low in front, pilot raised behind, the roof line running on into the transmission hump),
    the big sensor turret on the nose, avionics bays along the lower sides, engine nacelles beside the mast, stub wings
    with rocket pods, the chain gun under the cockpit, a deep tail boom with the stabilator low at the tail and a
    four-blade scissor tail rotor on the left of the fin."""
    root = Part('root')
    body = root.child('body')
    can = root.child('canopy')    # the glass is its own part: hidden from the inside

    def sec(z0, z1, hw, y0, y1, ch, mat='paint', xc=0.0, part=None):
        """Section with chamfered edges (an octagon in cross-section)."""
        p = part or body
        p.b(xc - hw, xc + hw, y0 + ch, y1 - ch, z0, z1, mat)
        p.b(xc - hw + ch, xc + hw - ch, y0, y1, z0, z1, mat)

    # ---- nose: the big sight turret low in front, the night-vision turret on top of it
    sec(3.32, 3.72, 0.28, 1.2, 1.86, 0.1, 'dark')                     # sight turret (TADS)
    body.b(-0.2, -0.04, 1.42, 1.66, 3.72, 3.74, 'glass')
    body.b(0.04, 0.2, 1.42, 1.66, 3.72, 3.74, 'glass')
    body.b(-0.08, 0.08, 1.26, 1.36, 3.72, 3.74, 'black')
    body.sym(0.28, 0.3, 1.32, 1.74, 3.4, 3.64, 'dark')                # side cheeks of the turret
    sec(3.2, 3.52, 0.14, 1.86, 2.1, 0.05, 'dark')                     # night-vision turret (PNVS)
    body.b(-0.08, 0.08, 1.92, 2.04, 3.52, 3.54, 'glass')
    sec(3.04, 3.32, 0.24, 1.12, 1.98, 0.08)                           # nose behind the turret
    sec(2.62, 3.04, 0.31, 0.96, 2.0, 0.1)                             # cowl in front of the gunner
    # ---- forward fuselage: tall, narrow and flat-sided; the canopy sills sit low on its sides
    # the two cockpit tubs are hollow: floor, side walls, bulkheads; the crew sits inside
    sec(1.52, 2.62, 0.34, 0.86, 1.0, 0.1)                             # gunner station: floor
    body.sym(0.31, 0.34, 0.96, 1.86, 1.52, 2.62, 'paint')
    body.sym(0.29, 0.31, 1.0, 1.84, 1.56, 2.6, 'cockpit')
    sec(0.32, 1.52, 0.36, 0.82, 1.0, 0.11)                            # pilot station: floor
    body.sym(0.33, 0.36, 0.93, 1.9, 0.32, 1.52, 'paint')
    body.sym(0.31, 0.33, 1.0, 1.88, 0.36, 1.5, 'cockpit')
    body.b(-0.33, 0.33, 1.0, 1.86, 1.5, 1.56, 'cockpit')              # bulkhead between the seats
    body.b(-0.24, 0.24, 0.78, 0.84, -1.2, 2.5, 'dark')                # belly keel
    # avionics bays along the lower sides, rounded off at the front
    sec(-0.45, 0.32, 0.44, 0.86, 1.74, 0.1)
    body.sym(0.34, 0.44, 0.96, 1.64, 0.32, 2.1, 'paint')
    body.sym(0.34, 0.4, 0.86, 1.74, 0.32, 2.1, 'paint')
    body.sym(0.34, 0.38, 0.94, 1.66, 2.1, 2.26, 'paint')
    body.sym(0.44, 0.45, 1.0, 1.62, 0.9, 0.94, 'dark')                # panel seams
    body.sym(0.44, 0.45, 1.0, 1.62, -0.1, -0.06, 'dark')
    body.sym(0.4, 0.45, 1.3, 1.36, 1.4, 1.9, 'dark')                  # cooling louvres
    body.sym(0.4, 0.45, 1.42, 1.48, 1.4, 1.9, 'dark')
    # ---- canopy: flat panes flush with the fuselage sides, leaning in a little towards the roof
    # gunner: sloping windscreen above the cowl, side panes, a low roof
    can.beam('ws_g', -0.27, 0.27, (2.64, 1.98), (2.4, 2.46), 0.04, 'glass')
    can.b(-0.34, 0.34, 1.86, 2.2, 1.56, 2.62, 'glass')
    can.b(-0.3, 0.3, 2.2, 2.44, 1.56, 2.42, 'glass')
    can.b(-0.27, 0.27, 2.44, 2.48, 1.56, 2.42, 'paint')               # roof (out of the pilot's sight line)
    # blast shield between the seats, the pilot's windscreen rising behind the gunner's roof
    body.b(-0.31, 0.31, 1.86, 2.04, 1.5, 1.56, 'paint')
    # ---- inside. Gunner: the sight console with its hood and hand grips in the middle, a display either side
    body.b(-0.29, 0.29, 1.0, 1.02, 1.56, 2.6, 'dark')                  # floor mat
    body.b(-0.13, 0.13, 1.0, 1.82, 2.4, 2.58, 'dark')                 # sight console
    body.b(-0.11, 0.11, 1.82, 1.9, 2.34, 2.58, 'black')               # hood over the eyepiece
    body.b(-0.07, 0.07, 1.74, 1.82, 2.38, 2.4, 'glass')
    body.sym(0.13, 0.18, 1.66, 1.76, 2.34, 2.42, 'black')             # hand grips
    body.sym(0.13, 0.29, 1.48, 1.84, 2.5, 2.58, 'panel')
    body.sym(0.15, 0.27, 1.64, 1.82, 2.49, 2.5, 'mfd')
    body.b(-0.29, 0.29, 1.84, 1.88, 2.42, 2.62, 'dark')               # glare shield
    body.sym(0.17, 0.29, 1.38, 1.46, 1.72, 2.4, 'panel')              # side consoles
    body.b(-0.17, 0.17, 1.02, 1.12, 1.82, 2.12, 'dark')               # seat
    body.b(-0.17, 0.17, 1.12, 1.2, 1.9, 2.2, 'seat')
    body.b(-0.17, 0.17, 1.2, 2.0, 1.84, 1.91, 'seat')
    body.b(-0.12, 0.12, 2.0, 2.22, 1.85, 1.9, 'seat')
    body.sym(0.14, 0.17, 1.2, 1.4, 1.91, 2.15, 'dark')               # seat sides
    # pilot: instrument panel with two large displays under a glare shield, stick, collective, side consoles
    body.b(-0.31, 0.31, 1.0, 1.02, 0.36, 1.5, 'dark')                 # floor mat
    body.b(-0.31, 0.31, 1.4, 1.76, 1.4, 1.5, 'panel')                 # lower panel
    body.beam('ipanel', -0.31, 0.31, (1.48, 2.06), (1.3, 1.76), 0.05, 'panel')   # upper panel, leaning back
    for sg, nm in ((-1, 'l'), (1, 'r')):
        a, b = sorted((sg * 0.04, sg * 0.29))
        body.beam(f'mfd_{nm}', a, b, (1.439, 2.04), (1.309, 1.823), 0.05, 'mfd')
    body.b(-0.04, 0.04, 1.52, 1.7, 1.39, 1.4, 'mfd')
    body.b(-0.31, 0.31, 2.06, 2.1, 1.46, 1.52, 'dark')                # glare shield
    body.b(-0.08, 0.08, 1.0, 1.55, 1.42, 1.5, 'dark')                 # pedestal under the panel
    body.sym(0.1, 0.18, 1.0, 1.08, 1.3, 1.42, 'steel')                # pedals
    body.b(-0.02, 0.02, 1.0, 1.58, 1.18, 1.22, 'steel')               # cyclic stick
    body.b(-0.035, 0.035, 1.58, 1.72, 1.17, 1.23, 'black')
    body.beam('collective', 0.22, 0.26, (0.82, 1.4), (1.18, 1.54), 0.04, 'steel')
    body.b(0.21, 0.27, 1.52, 1.6, 1.14, 1.24, 'black')
    body.sym(0.19, 0.31, 1.46, 1.56, 0.74, 1.36, 'panel')             # side consoles
    body.b(-0.15, 0.15, 1.0, 1.32, 0.8, 1.05, 'dark')                 # seat
    body.b(-0.18, 0.18, 1.32, 1.42, 0.77, 1.1, 'seat')
    body.b(-0.18, 0.18, 1.42, 2.25, 0.7, 0.77, 'seat')
    body.b(-0.13, 0.13, 2.25, 2.45, 0.7, 0.76, 'seat')
    body.sym(0.15, 0.18, 1.42, 1.62, 0.77, 1.02, 'dark')
    can.b(-0.31, 0.31, 2.04, 2.46, 1.5, 1.56, 'glass')
    can.beam('ws_p', -0.28, 0.28, (1.5, 2.46), (1.28, 2.7), 0.04, 'glass')
    can.b(-0.36, 0.36, 1.9, 2.3, 0.36, 1.5, 'glass')
    can.b(-0.31, 0.31, 2.3, 2.46, 0.36, 1.5, 'glass')
    can.b(-0.31, 0.31, 2.46, 2.68, 0.36, 1.3, 'glass')
    body.b(-0.26, 0.26, 2.68, 2.72, 0.4, 1.3, 'paint')               # roof
    # frames in the body colour, standing a little proud of the glass
    body.sym(0.34, 0.36, 1.86, 2.2, 2.04, 2.1, 'paint')               # gunner's door post
    body.sym(0.3, 0.32, 2.2, 2.44, 2.04, 2.1, 'paint')
    body.sym(0.36, 0.38, 1.9, 2.3, 0.9, 0.96, 'paint')                # pilot's door post
    body.sym(0.31, 0.33, 2.3, 2.68, 0.9, 0.96, 'paint')
    body.sym(0.34, 0.37, 2.18, 2.22, 1.56, 2.62, 'paint')             # rails where the panes lean in
    body.sym(0.36, 0.38, 2.28, 2.32, 0.36, 1.5, 'paint')
    body.sym(0.33, 0.37, 1.84, 1.9, 1.52, 2.64, 'dark')               # sills
    body.sym(0.35, 0.39, 1.88, 1.94, 0.32, 1.52, 'dark')
    body.b(-0.02, 0.02, 2.72, 2.86, 1.1, 1.28, 'dark')                # wire cutters
    can.b(-0.02, 0.02, 2.48, 2.58, 2.2, 2.36, 'dark')
    body.b(-0.02, 0.02, 0.66, 0.78, 2.4, 2.56, 'dark')
    # ---- behind the canopy the roof line runs on into the transmission hump and the mast fairing
    sec(-0.45, 0.32, 0.37, 0.8, 2.72, 0.12)
    sec(-1.35, -0.45, 0.36, 0.82, 2.62, 0.12)
    sec(-1.15, 0.12, 0.26, 2.6, 2.84, 0.08)                           # mast fairing
    body.b(-0.12, 0.12, 2.84, 3.04, -0.45, -0.21, 'dark')             # mast
    sec(-1.95, -1.35, 0.34, 0.88, 2.4, 0.11)                          # rear fuselage, tapering down to the boom
    sec(-2.55, -1.95, 0.3, 0.98, 2.16, 0.1)
    body.b(-0.11, 0.11, 2.4, 2.6, -1.75, -1.5, 'dark')                # IR jammer
    body.b(-0.07, 0.07, 2.6, 2.66, -1.7, -1.55, 'glass')
    # ---- engine nacelles beside the transmission: round intakes in front, exhausts turned outwards at the back
    for sg in (-1, 1):
        xc = sg * 0.62
        sec(-2.4, -0.42, 0.26, 1.58, 2.38, 0.1, xc=xc)
        sec(-0.42, -0.36, 0.23, 1.62, 2.34, 0.09, 'dark', xc=xc)     # intake lip
        body.b(xc - 0.15, xc + 0.15, 1.76, 2.2, -0.36, -0.34, 'black')
        body.b(xc - 0.05, xc + 0.05, 1.93, 2.03, -0.36, -0.3, 'steel')  # starter hub
        body.b(xc - 0.24, xc + 0.24, 2.38, 2.41, -2.2, -0.6, 'dark')  # cowling seam
        body.b(xc - 0.27, xc + 0.27, 1.86, 1.9, -1.5, -1.46, 'dark')
        ex0, ex1 = sorted((sg * 0.6, sg * 0.98))
        body.b(ex0, ex1, 1.66, 2.12, -2.85, -2.36, 'dark')            # exhaust suppressor
        eo0, eo1 = sorted((sg * 0.66, sg * 0.94))
        body.b(eo0, eo1, 1.72, 2.06, -2.87, -2.85, 'black')         # outlet facing aft
    # ---- stub wings: thin, two pylons each, wingtip stations
    body.sym(0.36, 1.85, 1.44, 1.52, -0.42, 0.22, 'paint')
    body.sym(0.36, 1.85, 1.46, 1.5, 0.22, 0.3, 'paint')              # rounded leading edge
    body.sym(1.8, 1.9, 1.38, 1.58, -0.46, 0.3, 'dark')
    body.sym(0.95, 1.03, 1.3, 1.44, -0.3, 0.12, 'dark')               # inner pylons
    body.sym(1.5, 1.58, 1.3, 1.44, -0.3, 0.12, 'dark')                # outer pylons
    # rocket pods on the inner pylons (19 tubes behind a perforated face)
    for sg in (-1, 1):
        x = sg * 0.99
        body.cyl_z(f'pod_{"l" if sg < 0 else "r"}', x, 1.08, -0.1, 0.2, 1.4, 'paint', n=4)
        body.b(x - 0.14, x + 0.14, 0.94, 1.22, 0.6, 0.62, 'black')
        for dx in (-0.075, 0.0, 0.075):
            for dy in (-0.075, 0.0, 0.075):
                body.b(x + dx - 0.022, x + dx + 0.022, 1.08 + dy - 0.022, 1.08 + dy + 0.022, 0.62, 0.63, 'steel')
        body.b(x - 0.15, x + 0.15, 0.93, 1.23, -0.82, -0.8, 'dark')
    # ---- deep tail boom, tall swept fin, stabilator low at the tail
    sec(-3.3, -2.55, 0.26, 1.06, 2.04, 0.09)
    sec(-4.1, -3.3, 0.21, 1.12, 2.0, 0.08)
    sec(-4.8, -4.1, 0.17, 1.16, 1.97, 0.06)
    body.b(-0.03, 0.03, 2.04, 2.08, -3.3, -2.55, 'dark')              # drive shaft cover
    body.b(-0.03, 0.03, 2.0, 2.04, -4.3, -3.3, 'dark')
    body.b(-0.06, 0.06, 0.96, 2.4, -5.0, -4.3, 'paint')                # fin, swept back in steps
    body.b(-0.06, 0.06, 2.4, 2.75, -5.12, -4.5, 'paint')
    body.b(-0.06, 0.06, 2.75, 3.05, -5.26, -4.72, 'paint')
    body.b(-0.07, 0.07, 3.05, 3.1, -5.28, -4.82, 'dark')
    body.b(0.06, 0.18, 2.64, 2.86, -5.12, -4.92, 'dark')              # tail rotor gearbox
    body.b(-0.95, 0.95, 0.98, 1.04, -5.02, -4.5, 'paint')             # stabilator
    body.b(-0.95, 0.95, 1.0, 1.03, -4.5, -4.44, 'dark')
    body.sym(0.26, 0.28, 1.2, 1.9, -3.2, -2.7, 'dark')                # access panels
    body.b(-0.05, 0.05, 2.04, 2.4, -3.0, -2.94, 'black')              # antenna
    # ---- landing gear: trailing-arm main legs under the avionics bays, tail wheel under the fin
    for sg, nm in ((-1, 'gear_l'), (1, 'gear_r')):
        x = sg * 0.8
        body.b(min(x, sg * 0.42), max(x, sg * 0.42), 0.88, 0.96, 0.92, 1.08, 'dark')   # cross strut
        body.b(x - 0.045, x + 0.045, 0.5, 0.96, 0.94, 1.06, 'steel')                  # shock strut
        body.beam(f'arm_{nm}', x - 0.04, x + 0.04, (1.0, 0.5), (0.5, 0.28), 0.07, 'dark')  # trailing arm
        body.cyl_x(nm, x + sg * 0.06, 0.27, 0.5, 0.27, 0.14, 'tire', n=4)
    body.b(-0.04, 0.04, 0.26, 0.98, -4.66, -4.56, 'steel')
    body.cyl_x('gear_t', 0, 0.14, -4.61, 0.14, 0.1, 'tire', n=3)
    # chain gun in its turret under the cockpit
    tur = root.child('turret', (0, 0.7, 1.45))
    tur.b(-0.2, 0.2, 0.56, 0.8, 1.25, 1.65, 'dark')
    tur.b(-0.15, 0.15, 0.8, 0.84, 1.3, 1.6, 'steel')
    gun = tur.child('gun', (0, 0.62, 1.45))
    gun.b(-0.12, 0.12, 0.52, 0.72, 1.3, 1.85, 'dark')
    gun.b(-0.06, 0.06, 0.55, 0.69, 1.85, 2.1, 'dark')
    gun.cyl_z('barrel', 0, 0.62, 2.42, 0.045, 0.68, 'dark', n=2)
    gun.b(-0.06, 0.06, 0.56, 0.68, 2.72, 2.82, 'black')               # muzzle
    gun.b(0.12, 0.2, 0.54, 0.66, 1.4, 1.7, 'dark')                    # feed chute
    # main rotor: hub, four blades (two through-going spars), yellow tips; spins about the mast
    rot = root.child('rotor_main', (0, 3.1, -0.33))
    rot.b(-0.2, 0.2, 3.02, 3.2, -0.53, -0.13, 'dark')
    rot.b(-0.08, 0.08, 3.2, 3.3, -0.41, -0.25, 'steel')
    for k in range(2):
        bl = rot.child(f'blade_{k}', (0, 3.1, -0.33), (0, k * 90.0, 0))
        for sg in (-1, 1):
            a, b = sorted((sg * 0.2, sg * 2.2)); bl.b(a, b, 3.08, 3.13, -0.46, -0.2, 'dark')
            a, b = sorted((sg * 2.2, sg * 4.05)); bl.b(a, b, 3.08, 3.13, -0.46, -0.2, 'dark')
            a, b = sorted((sg * 4.05, sg * 4.3)); bl.b(a, b, 3.08, 3.13, -0.46, -0.2, 'tip')
    # tail rotor on the left of the fin: two blade pairs set like scissors, spins about the x axis
    tr = root.child('rotor_tail', (0.24, 2.75, -5.02))
    tr.b(0.2, 0.28, 2.69, 2.81, -5.08, -4.96, 'steel')
    for k, ang in enumerate((0.0, 55.0)):
        bl = tr.child(f'tblade_{k}', (0.24, 2.75, -5.02), (ang, 0, 0))
        bl.b(0.22, 0.26, 2.12, 3.38, -5.07, -4.97, 'dark')
        bl.b(0.22, 0.26, 3.28, 3.38, -5.07, -4.97, 'tip')
        bl.b(0.22, 0.26, 2.12, 2.22, -5.07, -4.97, 'tip')
    # ---- upgrades
    arm = root.child('upg_armor')
    arm.sym(0.44, 0.48, 0.94, 1.66, -0.3, 2.05, 'armor')              # plates over the avionics bays
    arm.sym(0.88, 0.92, 1.68, 2.28, -2.2, -0.6, 'armor')              # nacelle plates
    arm.b(-0.3, 0.3, 0.73, 0.78, 1.75, 2.6, 'armor')                  # belly plates either side of the gun
    arm.b(-0.3, 0.3, 0.73, 0.78, -0.9, 1.15, 'armor')
    atgm = root.child('upg_atgm')
    for sg in (-1, 1):
        x = sg * 1.7
        atgm.b(x - 0.2, x + 0.2, 1.22, 1.3, -0.6, 0.5, 'dark')       # launcher rail
        for dx in (-0.1, 0.1):
            for y in (1.04, 1.2):
                atgm.cyl_z(f'msl_{sg}_{dx}_{y}', x + dx, y - 0.02, -0.05, 0.075, 1.1, 'can', n=2)
                atgm.b(x + dx - 0.05, x + dx + 0.05, y - 0.07, y + 0.03, 0.5, 0.56, 'black')
        atgm.b(x - 0.2, x + 0.2, 0.92, 0.96, -0.6, 0.5, 'dark')
    flir = root.child('upg_flir')                                     # mast-mounted radar dome
    flir.b(-0.07, 0.07, 3.3, 3.44, -0.4, -0.26, 'steel')
    flir.b(-0.46, 0.46, 3.5, 3.72, -0.79, 0.13, 'dark')
    flir.b(-0.38, 0.38, 3.44, 3.8, -0.71, 0.05, 'dark')
    flir.b(-0.26, 0.26, 3.8, 3.85, -0.59, -0.07, 'dark')
    flir.b(-0.47, 0.47, 3.58, 3.62, -0.8, 0.14, 'black')
    fl = root.child('upg_flares')
    for sg in (-1, 1):
        x0, x1 = sorted((sg * 0.25, sg * 0.35))
        fl.b(x0, x1, 1.3, 1.7, -3.15, -2.65, 'dark')
        for z in (-3.05, -2.9, -2.75):
            for y in (1.38, 1.54):
                fl.b(x0 - 0.01 if sg < 0 else x1, x0 if sg < 0 else x1 + 0.01, y, y + 0.1, z, z + 0.1, 'black')
    tanks = root.child('upg_fuel')
    for sg in (-1, 1):
        x = sg * 0.56
        tanks.cyl_z(f'sponson_{"l" if sg < 0 else "r"}', x, 1.1, -1.4, 0.19, 1.4, 'paint', n=4)
        tanks.b(x - 0.12, x + 0.12, 0.99, 1.21, -0.72, -0.66, 'dark')
        tanks.b(x - 0.06, x + 0.06, 1.28, 1.34, -1.6, -1.45, 'dark')   # filler cap
    return root, Painter('attack_helicopter', 'heli')


def hmg_tripod():
    """Browning .50 cal on a low three-legged mount, ammunition box on the left of the cradle."""
    root = Part('root')
    body = root.child('body')
    head = (0, 0.56, 0)
    body.b(-0.07, 0.07, 0.44, 0.62, -0.07, 0.07, 'dark')               # tripod head
    body.strut('leg_fl', (-0.05, 0.48, 0.04), (-0.5, 0.03, 0.5), 0.06, 'paint')
    body.strut('leg_fr', (0.05, 0.48, 0.04), (0.5, 0.03, 0.5), 0.06, 'paint')
    body.strut('leg_r', (0, 0.5, -0.05), (0, 0.03, -0.98), 0.07, 'paint')
    body.sym(0.44, 0.58, 0, 0.04, 0.44, 0.58, 'dark')                  # feet
    body.b(-0.08, 0.08, 0, 0.04, -1.04, -0.9, 'dark')
    body.strut('brace', (-0.3, 0.25, 0.28), (0.3, 0.25, 0.28), 0.04, 'dark')
    # traversing bar between the front legs and the rear leg (the gunner's T&E sits on it)
    body.strut('tbar', (0, 0.35, -0.4), (0, 0.26, -0.6), 0.05, 'steel')
    tur = root.child('turret', (0, 0.62, 0))
    tur.b(-0.05, 0.05, 0.62, 0.84, -0.06, 0.06, 'dark')                # pintle
    tur.sym(0.06, 0.11, 0.76, 0.96, -0.16, 0.12, 'paint')              # cradle cheeks
    tur.b(-0.03, 0.03, 0.33, 0.82, -0.48, -0.42, 'steel')              # elevating screw
    gun = tur.child('gun', (0, 0.92, -0.05))
    gun.b(-0.1, 0.1, 0.82, 1.03, -0.56, 0.24, 'dark')                  # receiver
    gun.b(-0.085, 0.085, 1.03, 1.07, -0.5, 0.18, 'dark')               # top cover
    gun.b(-0.09, 0.09, 0.8, 0.84, -0.56, -0.2, 'black')
    gun.b(-0.1, 0.1, 0.84, 1.0, -0.6, -0.56, 'dark')                   # back plate
    gun.sym(0.07, 0.12, 0.86, 0.98, -0.76, -0.6, 'black')              # spade grips
    gun.b(-0.04, 0.04, 0.88, 0.96, -0.66, -0.6, 'steel')               # butterfly trigger
    gun.b(-0.12, -0.1, 0.94, 0.98, -0.12, 0.02, 'black')               # charging handle
    gun.b(-0.02, 0.02, 1.07, 1.16, -0.46, -0.42, 'black')              # rear sight leaf
    gun.cyl_z('jacket', 0, 0.93, 0.42, 0.075, 0.36, 'dark', n=4)       # perforated barrel support
    for z in (0.3, 0.4, 0.5):
        gun.b(-0.077, 0.077, 0.89, 0.97, z, z + 0.04, 'black')
    gun.b(-0.015, 0.015, 1.0, 1.08, 0.52, 0.55, 'black')               # front sight
    gun.cyl_z('barrel', 0, 0.93, 0.98, 0.036, 1.12, 'dark', n=2)
    gun.b(-0.02, 0.02, 0.97, 1.1, 0.62, 0.66, 'steel')                 # carrying handle
    gun.b(-0.02, 0.02, 1.08, 1.11, 0.62, 0.74, 'steel')
    gun.cyl_z('flash', 0, 0.93, 1.53, 0.052, 0.08, 'black', n=2)
    # ammo can on the tray, belt running into the feed tray
    gun.b(-0.4, -0.16, 0.7, 0.96, -0.24, 0.12, 'can')
    gun.b(-0.38, -0.18, 0.96, 0.99, -0.2, 0.08, 'dark')
    gun.b(-0.16, -0.1, 0.84, 0.88, -0.14, 0.02, 'dark')
    gun.b(-0.17, -0.1, 0.95, 1.0, -0.1, -0.0, 'brass')
    return root, Painter('hmg_tripod', 'olive')


#: elevation the mortar's bipod is modelled at (the renderer stretches its legs for the others)
MORTAR_BIPOD_ELEVATION = 60.0


def mortar():
    """81 mm mortar: round baseplate, the tube pivots in its socket, bipod with elevating screw and sight."""
    root = Part('root')
    body = root.child('body')
    bz = -0.25
    half = 0.42 * math.tan(math.pi / 8)
    for k in range(4):                                                  # round baseplate (octagon)
        pl = body.child(f'plate{k}', (0, 0.03, bz), (0, k * 45.0, 0))
        pl.b(-half, half, 0.001 * k, 0.06 - 0.001 * k, bz - 0.42, bz + 0.42, 'paint')
    for a in (0, 90):
        rib = body.child(f'rib{a}', (0, 0.06, bz), (0, a, 0))
        rib.b(-0.36, 0.36, 0.06, 0.09, bz - 0.02, bz + 0.02, 'dark')
    body.sym(0.38, 0.46, 0.03, 0.06, bz - 0.06, bz + 0.06, 'dark')     # carrying handles
    tur = root.child('turret', (0, 0.1, bz))
    tur.b(-0.08, 0.08, 0.06, 0.16, bz - 0.08, bz + 0.08, 'dark')        # socket
    gun = tur.child('gun', (0, 0.16, bz), (-MORTAR_BIPOD_ELEVATION, 0, 0))
    gun.cyl_z('tube', 0, 0.16, bz + 0.64, 0.06, 1.2, 'paint', n=4)
    gun.cyl_z('breech', 0, 0.16, bz + 0.05, 0.07, 0.14, 'dark', n=4)
    gun.b(-0.03, 0.03, 0.1, 0.22, bz - 0.06, bz + 0.0, 'steel')         # ball foot
    gun.cyl_z('blast', 0, 0.16, bz + 1.21, 0.075, 0.08, 'dark', n=4)    # muzzle ring
    gun.b(-0.075, 0.075, 0.085, 0.235, bz + 0.5, bz + 0.56, 'dark')     # firing table band
    # bipod: hangs from the collar and stays upright whatever the tube's elevation
    c = 0.8
    e = math.radians(MORTAR_BIPOD_ELEVATION)
    h0 = 0.16 + c * math.sin(e)
    cz = bz + c
    bip = gun.child('bipod', (0, 0.16, cz), (MORTAR_BIPOD_ELEVATION, 0, 0))
    bip.b(-0.09, 0.09, 0.1, 0.22, cz - 0.07, cz + 0.07, 'dark')          # collar
    bip.b(-0.03, 0.03, 0.16 - h0 * 0.55, 0.12, cz - 0.03, cz + 0.03, 'steel')  # elevating screw
    bip.b(-0.06, 0.06, 0.16 - h0 * 0.62, 0.16 - h0 * 0.55, cz - 0.05, cz + 0.05, 'dark')
    bip.strut('bleg_l', (-0.05, 0.16 - h0 * 0.55, cz), (-0.36, 0.16 - h0 + 0.02, cz + 0.12), 0.05, 'paint')
    bip.strut('bleg_r', (0.05, 0.16 - h0 * 0.55, cz), (0.36, 0.16 - h0 + 0.02, cz + 0.12), 0.05, 'paint')
    bip.strut('bchain', (-0.24, 0.16 - h0 * 0.82, cz + 0.08), (0.24, 0.16 - h0 * 0.82, cz + 0.08), 0.02, 'black')
    bip.sym(0.32, 0.42, 0.16 - h0, 0.16 - h0 + 0.03, cz + 0.06, cz + 0.18, 'dark')   # feet
    bip.b(0.1, 0.16, 0.16, 0.3, cz - 0.04, cz + 0.04, 'dark')            # sight mount
    bip.b(0.12, 0.2, 0.3, 0.38, cz - 0.08, cz + 0.06, 'dark')            # sight
    bip.b(0.14, 0.18, 0.32, 0.36, cz + 0.06, cz + 0.07, 'glass')
    return root, Painter('mortar', 'olive')


def road_wheel(root, name, x, y, z, r, w, hub='paint'):
    """Wheel of a wheeled armoured vehicle: chunky 12-gon tyre, painted rim, dark hub. Spins as one part."""
    wh = root.child(name, (x, y, z))
    wh.cyl_x(name + '_tyre', x, y, z, r, w, 'tire', n=6)
    s = 1 if x > 0 else -1
    wh.cyl_x(name + '_rim', x + s * 0.03, y, z, r * 0.52, w * 0.94, hub, n=4)
    wh.cyl_x(name + '_hub', x + s * 0.05, y, z, r * 0.2, w * 0.94, 'dark', n=2)
    return wh


def mrap():
    """MRAP: V-shaped belly, armoured box hull with small thick windows, bonnet up front, roof remote weapon station."""
    root = Part('root')
    body = root.child('body')
    # V-hull belly in steps, frame, axles
    body.b(-0.32, 0.32, 0.5, 0.7, -2.5, 2.4, 'dark')
    body.b(-0.55, 0.55, 0.7, 0.9, -2.55, 1.5, 'armor')
    body.b(-0.78, 0.78, 0.9, 1.12, -2.6, 1.5, 'armor')
    body.b(-0.85, 0.85, 0.48, 0.6, 1.62, 1.88, 'dark')
    body.b(-0.85, 0.85, 0.48, 0.6, -1.88, -1.62, 'dark')
    # crew box
    body.b(-1.15, 1.15, 1.12, 2.45, -2.65, 1.45, 'armor')
    body.b(-1.12, 1.12, 2.45, 2.52, -2.6, 1.4, 'armor')               # roof
    body.beam('cab_front', -1.15, 1.15, (1.45, 2.45), (1.78, 1.72), 0.1, 'armor')
    body.beam('screen_l', -1.0, -0.06, (1.51, 2.4), (1.8, 1.8), 0.05, 'glass')
    body.beam('screen_r', 0.06, 1.0, (1.51, 2.4), (1.8, 1.8), 0.05, 'glass')
    # bonnet, grille, lights, bumper
    body.b(-1.02, 1.02, 0.95, 1.76, 1.45, 2.78, 'armor')
    body.b(-0.62, 0.62, 1.76, 1.8, 1.7, 2.6, 'armor')                 # bonnet bulge
    body.b(-0.78, 0.78, 1.0, 1.6, 2.78, 2.82, 'dark')
    for i in range(6):
        x = -0.6 + i * 0.24
        body.b(x - 0.04, x + 0.04, 1.06, 1.54, 2.82, 2.84, 'black')
    body.sym(0.8, 1.0, 1.4, 1.6, 2.78, 2.83, 'light')
    body.sym(0.82, 0.98, 1.24, 1.34, 2.78, 2.82, 'amber')
    body.b(-1.2, 1.2, 0.72, 0.95, 2.72, 2.98, 'dark')
    body.sym(0.5, 0.64, 0.6, 0.72, 2.9, 3.06, 'dark')                 # tow eyes
    # wheel arches, side step, doors with thick windows, stowage between the axles
    body.sym(1.0, 1.25, 1.12, 1.24, 1.08, 2.42, 'armor')
    body.sym(1.0, 1.25, 1.12, 1.24, -2.42, -1.08, 'armor')
    body.sym(1.15, 1.32, 1.0, 1.06, 0.2, 1.3, 'dark')
    body.sym(1.15, 1.18, 1.2, 1.8, 0.3, 1.38, 'armor')
    body.sym(1.15, 1.17, 1.86, 2.28, 0.42, 1.3, 'glass')
    body.sym(1.18, 1.22, 1.6, 1.66, 0.4, 0.6, 'dark')                 # door handles
    body.sym(1.15, 1.17, 1.9, 2.25, -1.4, -0.6, 'glass')
    body.sym(1.15, 1.38, 1.18, 1.62, -0.95, 0.1, 'can')               # side lockers
    body.sym(1.38, 1.4, 1.3, 1.5, -0.6, -0.3, 'dark')
    body.sym(1.2, 1.42, 1.95, 2.22, 1.38, 1.44, 'dark')               # mirrors
    body.sym(1.15, 1.42, 2.05, 2.09, 1.33, 1.38, 'dark')
    # rear door, lights, bumper, antennas, exhaust stack
    body.b(-0.62, 0.62, 1.15, 2.32, -2.68, -2.65, 'armor')
    body.b(-0.24, 0.24, 1.85, 2.15, -2.7, -2.68, 'glass')
    body.b(0.36, 0.46, 1.6, 1.66, -2.71, -2.68, 'dark')
    body.sym(0.82, 1.05, 1.3, 1.46, -2.68, -2.66, 'redlight')
    body.b(-1.15, 1.15, 0.75, 0.98, -2.82, -2.6, 'dark')
    body.b(-0.98, -0.94, 2.52, 3.9, -2.4, -2.36, 'dark')
    body.b(0.94, 0.98, 2.52, 3.5, -2.4, -2.36, 'dark')
    body.b(1.04, 1.16, 1.6, 2.46, 1.44, 1.56, 'dark')
    body.b(-0.75, -0.15, 2.52, 2.56, -1.9, -1.2, 'armor')             # roof hatch
    # wheels
    for name, x, z in (('wheel_fl', -1.0, 1.75), ('wheel_fr', 1.0, 1.75), ('wheel_rl', -1.0, -1.75), ('wheel_rr', 1.0, -1.75)):
        road_wheel(root, name, x, 0.55, z, 0.55, 0.42)
    # remote weapon station: heavy MG, grenade launcher beside it, sensor head on the left
    tur = root.child('turret', (0, 2.52, -0.2))
    tur.b(-0.34, 0.34, 2.52, 2.66, -0.55, 0.15, 'dark')
    tur.sym(0.5, 0.58, 2.66, 3.12, -0.38, -0.02, 'paint')
    tur.b(-0.58, 0.58, 2.66, 2.74, -0.4, 0.0, 'paint')
    gun = tur.child('gun', (0, 2.98, -0.2))
    gun.b(-0.12, 0.12, 2.86, 3.1, -0.68, 0.0, 'dark')
    gun.b(-0.1, 0.1, 3.1, 3.14, -0.55, -0.1, 'dark')
    gun.cyl_z('mg_jacket', 0, 2.98, 0.2, 0.065, 0.4, 'dark', n=4)
    gun.cyl_z('mg_barrel', 0, 2.98, 0.75, 0.035, 1.0, 'dark', n=2)
    gun.b(-0.05, 0.05, 2.95, 3.01, 1.18, 1.26, 'black')
    gun.b(0.2, 0.44, 2.86, 3.1, -0.62, 0.1, 'dark')
    gun.cyl_z('gl_barrel', 0.32, 2.98, 0.45, 0.07, 0.7, 'dark', n=4)
    gun.b(0.24, 0.4, 2.9, 3.06, 0.78, 0.82, 'black')
    gun.b(-0.48, -0.2, 2.88, 3.12, -0.4, 0.06, 'paint')
    gun.b(-0.45, -0.23, 2.92, 3.08, 0.06, 0.08, 'glass')
    gun.b(-0.12, 0.12, 2.84, 2.96, -0.95, -0.68, 'can')
    # ---- upgrades
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, -0.92, 2.52, 1.15, -1, 'smk_l')
    smoke_dischargers(smoke, 0.92, 2.52, 0.85, 1, 'smk_r')
    lamp = root.child('upg_light')
    lamp.b(0.7, 0.8, 2.52, 2.76, 1.3, 1.4, 'dark')
    lamp.cyl_z('lamp_body', 0.75, 2.85, 1.42, 0.1, 0.22, 'dark', n=4)
    lamp.b(0.67, 0.83, 2.77, 2.93, 1.53, 1.55, 'light')
    return root, Painter('mrap', 'tan')


def fennek():
    """Fennek: low four-wheeled scout car, sloped nose, remote grenade launcher, telescopic sensor mast."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.66, 0.66, 0.36, 0.98, -2.35, 2.2, 'armor')              # lower hull between the wheels
    body.b(-1.02, 1.02, 0.98, 1.6, -2.4, 0.9, 'armor')                # upper hull
    body.b(-1.02, 1.02, 0.98, 1.2, 0.9, 2.2, 'armor')
    body.beam('glacis', -1.02, 1.02, (0.9, 1.6), (2.4, 1.18), 0.1, 'armor')
    body.beam('nose', -0.9, 0.9, (2.42, 1.2), (2.55, 0.62), 0.1, 'armor')
    body.beam('ws_l', -0.85, -0.05, (0.95, 1.66), (1.4, 1.53), 0.04, 'glass')
    body.beam('ws_r', 0.05, 0.85, (0.95, 1.66), (1.4, 1.53), 0.04, 'glass')
    body.sym(1.02, 1.04, 1.24, 1.48, -0.3, 0.75, 'glass')
    body.sym(1.02, 1.05, 1.0, 1.2, -0.4, 0.85, 'armor')               # door bottoms
    body.sym(1.04, 1.07, 1.12, 1.16, -0.25, -0.05, 'dark')
    body.sym(0.66, 1.1, 0.92, 1.0, 0.9, 2.2, 'armor')                 # wheel arches
    body.sym(0.66, 1.1, 0.92, 1.0, -2.2, -0.9, 'armor')
    body.sym(0.62, 0.86, 1.02, 1.12, 2.3, 2.36, 'light')
    body.sym(0.62, 0.86, 0.92, 0.98, 2.3, 2.35, 'amber')
    body.b(-0.9, 0.9, 0.5, 0.66, 2.3, 2.5, 'dark')
    body.b(-0.9, 0.9, 1.0, 1.5, -2.42, -2.4, 'dark')                  # engine grille at the back
    for i in range(5):
        y = 1.05 + i * 0.09
        body.b(-0.85, 0.85, y, y + 0.04, -2.44, -2.42, 'black')
    body.sym(0.75, 0.95, 1.2, 1.32, -2.43, -2.4, 'redlight')
    body.b(-0.9, 0.9, 0.48, 0.62, -2.5, -2.3, 'dark')
    body.b(0.85, 0.95, 0.62, 0.78, -2.55, -2.4, 'dark')               # exhaust
    body.b(-1.0, -0.4, 1.6, 1.64, -2.2, -1.3, 'armor')                # roof hatches
    body.b(0.4, 1.0, 1.6, 1.64, -0.2, 0.6, 'armor')
    body.b(-1.0, -0.96, 1.6, 2.7, -2.2, -2.16, 'dark')                # antenna
    body.sym(1.02, 1.26, 1.05, 1.5, -2.1, -1.3, 'can')                # side boxes over the rear wheels
    body.b(-1.24, -1.02, 1.2, 1.55, -1.25, -0.5, 'canvas')
    for name, x, z in (('wheel_fl', -0.9, 1.55), ('wheel_fr', 0.9, 1.55), ('wheel_rl', -0.9, -1.55), ('wheel_rr', 0.9, -1.55)):
        road_wheel(root, name, x, 0.48, z, 0.48, 0.38)
    # sensor mast: folded along the roof, or standing up with the sensor head on top
    down = root.child('sensor_down')
    down.b(-0.08, 0.08, 1.6, 1.74, -2.3, -0.75, 'dark')
    down.b(-0.24, 0.24, 1.6, 1.86, -0.75, -0.4, 'paint')
    down.b(-0.18, 0.18, 1.66, 1.8, -0.4, -0.38, 'glass')
    up = root.child('sensor_up')
    up.b(-0.12, 0.12, 1.6, 1.8, -1.12, -0.88, 'dark')
    up.b(-0.07, 0.07, 1.8, 3.6, -1.07, -0.93, 'dark')
    up.b(-0.05, 0.05, 2.6, 2.7, -1.09, -0.91, 'steel')
    up.b(-0.3, 0.3, 3.6, 3.92, -1.15, -0.8, 'paint')
    up.b(-0.22, 0.22, 3.66, 3.86, -0.8, -0.78, 'glass')
    up.b(-0.34, 0.34, 3.92, 3.98, -1.12, -0.84, 'dark')
    up.b(0.3, 0.38, 3.7, 3.82, -1.05, -0.9, 'redlight')
    # remote weapon mount on the cab roof: 40 mm grenade launcher, heavy MG beside it
    tur = root.child('turret', (0, 1.6, 0.1))
    tur.b(-0.3, 0.3, 1.6, 1.72, -0.2, 0.4, 'dark')
    tur.sym(0.46, 0.52, 1.72, 2.08, -0.05, 0.25, 'paint')
    gun = tur.child('gun', (0, 1.95, 0.1))
    gun.b(-0.14, 0.14, 1.82, 2.08, -0.45, 0.3, 'dark')
    gun.cyl_z('gl_barrel', 0, 1.95, 0.75, 0.075, 0.9, 'dark', n=4)
    gun.b(-0.1, 0.1, 1.85, 2.05, 1.2, 1.3, 'dark')
    gun.b(0.18, 0.4, 1.86, 2.06, -0.4, 0.3, 'dark')
    gun.cyl_z('mg_barrel', 0.28, 1.95, 0.95, 0.035, 1.1, 'dark', n=2)
    gun.cyl_z('mg_jacket', 0.28, 1.95, 0.42, 0.06, 0.3, 'dark', n=4)
    gun.b(-0.42, -0.16, 1.85, 2.08, -0.25, 0.12, 'paint')
    gun.b(-0.39, -0.19, 1.89, 2.04, 0.12, 0.14, 'glass')
    # ---- upgrades
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_roof', -1.02, 1.02, 1.64, -2.4, -1.25, 14, drape=0.35)
    camo_net(camo, 'camo_nose', -1.02, 1.02, 1.22, 1.5, 2.3, 15, drape=0.25)
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, -0.8, 1.6, 0.8, -1, 'smk_l')
    smoke_dischargers(smoke, 0.8, 1.6, 0.55, 1, 'smk_r')
    return root, Painter('fennek', 'nato')


def stryker_mgs():
    """Stryker MGS: 8x8 hull with sloped nose, low unmanned turret with a 105 mm gun and autoloader bustle."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.85, 0.85, 0.42, 1.15, -3.3, 2.9, 'armor')               # lower hull between the wheels
    body.b(-1.36, 1.36, 1.15, 2.0, -3.45, 2.6, 'armor')
    body.b(-1.3, 1.3, 2.0, 2.08, -3.35, 2.5, 'armor')
    body.beam('glacis', -1.36, 1.36, (2.6, 2.0), (3.5, 1.32), 0.1, 'armor')
    body.beam('nose', -1.0, 1.0, (3.5, 1.32), (3.1, 0.5), 0.1, 'armor')
    body.b(-1.36, 1.36, 1.15, 1.35, 2.6, 3.45, 'armor')
    for z in (1.15, 2.1, -0.4, -1.9):
        body.sym(0.85, 1.36, 1.05, 1.15, z - 0.75, z + 0.75, 'armor')   # wheel wells
    # driver's hatch and periscopes front left, engine grilles front right
    body.b(-1.0, -0.3, 2.08, 2.14, 1.5, 2.3, 'armor')
    for k in range(3):
        body.b(-0.95 + k * 0.22, -0.8 + k * 0.22, 2.08, 2.16, 2.3, 2.34, 'glass')
    for i in range(5):
        z = 1.2 + i * 0.22
        body.b(0.2, 1.2, 2.08, 2.1, z, z + 0.12, 'black')
    body.sym(1.0, 1.3, 1.5, 1.66, 3.0, 3.06, 'light')
    body.sym(0.4, 0.55, 0.6, 0.76, 3.3, 3.45, 'dark')
    # sides: stowage, hand rails; rear ramp with door
    body.sym(1.36, 1.4, 1.3, 1.9, -3.2, 2.3, 'armor')
    for z in (-2.7, -1.4, -0.1, 1.2):
        body.sym(1.4, 1.42, 1.35, 1.85, z - 0.02, z + 0.02, 'dark')
    body.sym(1.3, 1.36, 2.08, 2.12, -3.2, 2.3, 'dark')
    body.b(1.42, 1.62, 1.3, 1.8, -0.9, 0.4, 'can')
    body.b(-1.62, -1.42, 1.32, 1.7, -1.0, 0.6, 'canvas')
    body.b(-1.1, 1.1, 0.5, 1.95, -3.48, -3.45, 'armor')
    body.b(-0.45, 0.45, 0.7, 1.75, -3.5, -3.48, 'armor')
    body.b(-0.12, 0.12, 1.4, 1.6, -3.52, -3.5, 'glass')
    body.sym(1.0, 1.25, 1.6, 1.75, -3.5, -3.46, 'redlight')
    body.b(1.15, 1.25, 1.6, 2.6, 2.15, 2.25, 'dark')                  # exhaust
    body.b(-1.2, -1.16, 2.08, 3.3, -3.2, -3.16, 'dark')
    body.b(1.16, 1.2, 2.08, 3.0, -3.2, -3.16, 'dark')
    # eight wheels, the front two axles steer
    for i, z in enumerate((2.7, 1.55, -0.95, -2.45)):
        tag = 'f' if i < 2 else 'r'
        road_wheel(root, f'wheel_{tag}{i}l', -1.1, 0.52, z, 0.52, 0.42)
        road_wheel(root, f'wheel_{tag}{i}r', 1.1, 0.52, z, 0.52, 0.42)
    # turret: low and wide, sloped front, autoloader bustle, commander sight
    tur = root.child('turret', (0, 2.08, -0.3))
    tur.b(-0.78, 0.78, 2.08, 2.62, -1.5, 0.45, 'armor')
    tur.beam('tur_front', -0.78, 0.78, (0.45, 2.62), (0.95, 2.18), 0.1, 'armor')
    tur.b(-0.78, 0.78, 2.08, 2.2, 0.45, 0.95, 'armor')
    tur.b(-0.62, 0.62, 2.12, 2.56, -2.45, -1.5, 'armor')              # autoloader bustle
    tur.b(-0.58, 0.58, 2.56, 2.6, -2.4, -1.55, 'paint')
    tur.b(-0.7, -0.3, 2.62, 2.92, -0.8, -0.4, 'paint')                # commander's sight
    tur.b(-0.66, -0.34, 2.68, 2.86, -0.4, -0.38, 'glass')
    tur.b(0.35, 0.65, 2.62, 2.8, -0.1, 0.25, 'paint')                 # gunner's sight
    tur.b(0.39, 0.61, 2.66, 2.76, 0.25, 0.27, 'glass')
    tur.sym(0.78, 0.82, 2.25, 2.5, -1.3, 0.3, 'dark')
    gp = (0, 2.42, 0.6)
    gun = tur.child('gun', gp)
    gun.b(-0.3, 0.3, 2.24, 2.6, 0.45, 0.98, 'armor')
    gun.b(0.26, 0.38, 2.3, 2.42, 0.6, 1.02, 'dark')                   # coax
    rec = gun.child('recoil', gp)
    rec.cyl_z('barrel', 0, 2.42, 2.45, 0.07, 3.0, 'dark', n=4)
    rec.cyl_z('evacuator', 0, 2.42, 2.3, 0.11, 0.4, 'paint', n=4)
    rec.cyl_z('sleeve', 0, 2.42, 1.4, 0.1, 0.8, 'paint', n=4)
    rec.b(-0.13, 0.13, 2.32, 2.52, 3.75, 4.02, 'dark')                # muzzle brake
    rec.b(-0.14, 0.14, 2.37, 2.47, 3.8, 3.97, 'black')
    # ---- upgrades
    slat = root.child('upg_slat')
    for sgn in (-1, 1):
        xo = sgn * 1.62
        for y in (1.25, 1.5, 1.75, 1.98):
            slat.b(min(xo, xo + sgn * 0.04), max(xo, xo + sgn * 0.04), y, y + 0.04, -3.3, 2.5, 'dark')
        for z in (-3.3, -2.2, -1.1, 0.0, 1.1, 2.46):
            slat.b(min(xo, xo + sgn * 0.06), max(xo, xo + sgn * 0.06), 1.2, 2.04, z, z + 0.06, 'dark')
            slat.b(min(sgn * 1.4, xo), max(sgn * 1.4, xo), 1.6, 1.65, z, z + 0.05, 'dark')
    for y in (1.0, 1.3, 1.6, 1.9):
        slat.b(-1.4, 1.4, y, y + 0.04, -3.78, -3.74, 'dark')
    for x in (-1.4, -0.6, 0.6, 1.4):
        slat.b(x - 0.03, x + 0.03, 0.9, 1.96, -3.8, -3.72, 'dark')
        slat.b(x - 0.03, x + 0.03, 1.9, 1.96, -3.76, -3.45, 'dark')
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, -0.72, 2.62, 0.2, -1, 'smk_l')
    smoke_dischargers(smoke, 0.72, 2.62, -0.2, 1, 'smk_r')
    return root, Painter('stryker_mgs', 'olive')


def gepard():
    """Gepard: tracked anti-aircraft tank, big turret with a 35 mm cannon either side, search radar on the back."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.0, 1.52, [-2.3, -1.5, -0.7, 0.1, 0.9, 1.7], 0.3, 0.32,
                 drive=(-2.95, 0.64, 0.28), idler=(2.7, 0.6, 0.26), rear_drive=True)
    body.b(-1.0, 1.0, 0.28, 1.0, -3.1, 2.5, 'paint')
    body.b(-1.6, 1.6, 0.98, 1.42, -3.25, 2.2, 'armor')
    body.beam('glacis_u', -1.6, 1.6, (2.2, 1.42), (3.2, 1.0), 0.1, 'armor')
    body.beam('glacis_l', -1.0, 1.0, (3.2, 1.0), (2.6, 0.3), 0.1, 'armor')
    body.b(-1.0, 1.0, 0.3, 1.0, 2.5, 2.9, 'paint')
    body.sym(1.0, 1.6, 0.95, 1.02, 2.2, 3.15, 'paint')
    body.sym(1.6, 1.66, 0.5, 1.0, -3.0, 2.0, 'armor')
    for z in (-2.0, -1.0, 0.0, 1.0):
        body.sym(1.66, 1.68, 0.54, 0.96, z - 0.02, z + 0.02, 'dark')
    body.b(-1.05, -0.45, 1.42, 1.48, 1.3, 1.9, 'armor')               # driver hatch
    body.b(-1.0, -0.5, 1.48, 1.52, 1.85, 1.9, 'glass')
    body.sym(1.2, 1.5, 1.05, 1.25, 2.6, 2.7, 'dark')
    body.sym(1.24, 1.46, 1.09, 1.21, 2.7, 2.72, 'light')
    body.b(-1.3, 1.3, 1.42, 1.48, -3.2, -1.9, 'paint')                # engine deck
    for i in range(6):
        z = -3.1 + i * 0.2
        body.b(-1.1, -0.15, 1.48, 1.5, z, z + 0.1, 'black')
        body.b(0.15, 1.1, 1.48, 1.5, z, z + 0.1, 'black')
    body.b(-1.25, 1.25, 0.7, 1.35, -3.3, -3.25, 'dark')
    body.sym(1.25, 1.55, 1.15, 1.3, -3.3, -3.25, 'redlight')
    body.sym(0.6, 0.8, 1.05, 1.25, -3.45, -3.25, 'dark')              # exhausts
    body.b(1.3, 1.58, 1.42, 1.62, -3.0, -2.2, 'can')
    # turret: tall box, sloped front, cannon housings either side, tracking radar on the front
    tur = root.child('turret', (0, 1.42, -0.5))
    tur.b(-1.0, 1.0, 1.42, 2.62, -2.0, 0.6, 'armor')
    tur.beam('tur_front', -1.0, 1.0, (0.6, 2.62), (1.1, 1.9), 0.1, 'armor')
    tur.b(-1.0, 1.0, 1.42, 1.9, 0.6, 1.1, 'armor')
    tur.b(-0.96, 0.96, 2.62, 2.68, -1.95, 0.55, 'paint')
    tur.b(-0.8, -0.3, 2.68, 2.74, -1.0, -0.45, 'paint')               # hatches
    tur.b(0.3, 0.8, 2.68, 2.74, -1.0, -0.45, 'paint')
    tur.b(-0.65, -0.35, 2.74, 2.96, -0.35, -0.05, 'paint')            # sights
    tur.b(-0.62, -0.38, 2.78, 2.92, -0.05, -0.03, 'glass')
    tur.b(-0.12, 0.12, 2.68, 2.9, 0.3, 0.5, 'dark')                   # tracking radar
    tur.cyl_z('track_radar', 0, 3.1, 0.55, 0.3, 0.14, 'dark', n=4)
    tur.cyl_z('track_radar_f', 0, 3.1, 0.63, 0.24, 0.04, 'steel', n=4)
    tur.b(-0.95, -0.9, 2.62, 3.5, -1.9, -1.85, 'dark')                # antenna
    tur.sym(1.0, 1.04, 1.7, 2.2, -1.8, 0.4, 'dark')
    # search radar on its mast at the back, spins while the radar runs
    rad = tur.child('radar', (0, 2.68, -1.55))
    rad.b(-0.1, 0.1, 2.68, 3.2, -1.65, -1.45, 'dark')
    rad.b(-0.95, 0.95, 3.2, 3.52, -1.6, -1.5, 'dark')
    rad.b(-0.9, 0.9, 3.24, 3.48, -1.5, -1.48, 'steel')
    rad.b(-0.2, 0.2, 3.1, 3.2, -1.7, -1.4, 'dark')
    # the guns pitch together with their housings
    gp = (0, 2.35, -0.25)
    gun = tur.child('gun', gp)
    for side, sx in (('l', -1.28), ('r', 1.28)):
        lo, hi = sorted((sx * 0.8, sx * 1.18))
        gun.b(lo, hi, 2.05, 2.65, -1.1, 0.5, 'armor')
        gun.b(lo + 0.03, hi - 0.03, 2.14, 2.56, 0.5, 0.75, 'dark')
        gun.cyl_z(f'flak_{side}', sx, 2.35, 1.8, 0.055, 2.3, 'dark', n=4)
        gun.cyl_z(f'flak_{side}_j', sx, 2.35, 0.95, 0.09, 0.4, 'dark', n=4)
        gun.b(sx - 0.1, sx + 0.1, 2.25, 2.45, 2.8, 2.98, 'dark')        # muzzle brake
        gun.b(sx - 0.12, sx + 0.12, 2.28, 2.42, 2.66, 2.72, 'steel')   # muzzle velocity sensor
    gun.sym(1.0, 1.04, 2.2, 2.5, -0.7, 0.2, 'dark')
    # ---- upgrades
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, -0.78, 2.68, 0.35, -1, 'smk_l')
    smoke_dischargers(smoke, 0.78, 2.68, 0.35, 1, 'smk_r')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.6, 1.6, 1.5, -3.25, -1.9, 16, drape=0.3)
    camo_net(camo, 'camo_front', -1.6, 1.6, 1.42, 1.3, 2.2, 17, drape=0.25)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -1.0, 1.0, 2.68, -2.0, 0.2, 18, drape=0.4)
    return root, Painter('gepard', 'nato')


def pzh2000():
    """PzH 2000: long tracked hull with the engine up front, big turret at the back, 155 mm gun with muzzle brake."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.08, 1.62, [-2.85, -2.0, -1.15, -0.3, 0.55, 1.4, 2.25], 0.3, 0.32,
                 drive=(3.2, 0.66, 0.28), idler=(-3.4, 0.6, 0.26), rear_drive=False)
    body.b(-1.08, 1.08, 0.28, 1.05, -3.55, 3.0, 'paint')
    body.b(-1.7, 1.7, 1.03, 1.48, -3.7, 2.6, 'armor')
    body.beam('glacis_u', -1.7, 1.7, (2.6, 1.48), (3.55, 1.05), 0.1, 'armor')
    body.beam('glacis_l', -1.08, 1.08, (3.55, 1.06), (2.9, 0.3), 0.1, 'armor')
    body.sym(1.08, 1.7, 1.0, 1.06, 2.6, 3.5, 'paint')
    body.sym(1.7, 1.76, 0.5, 1.06, -3.5, 2.5, 'armor')                 # skirts
    for z in (-2.6, -1.6, -0.6, 0.4, 1.4):
        body.sym(1.76, 1.78, 0.54, 1.02, z - 0.02, z + 0.02, 'dark')
    body.b(-1.3, -0.7, 1.48, 1.54, 1.6, 2.3, 'armor')                 # driver hatch, periscopes
    for k in range(3):
        body.b(-1.28 + k * 0.2, -1.14 + k * 0.2, 1.48, 1.56, 2.3, 2.34, 'glass')
    for i in range(6):                                                 # engine grilles front right
        z = 1.1 + i * 0.22
        body.b(0.2, 1.5, 1.48, 1.5, z, z + 0.12, 'black')
    body.b(1.38, 1.52, 1.48, 1.6, 2.5, 2.7, 'dark')
    body.b(-0.18, 0.18, 1.48, 2.2, 3.0, 3.12, 'dark')                 # travel lock
    body.b(-0.3, 0.3, 2.1, 2.22, 2.96, 3.16, 'dark')
    body.sym(1.25, 1.55, 1.15, 1.35, 3.0, 3.06, 'light')
    body.b(-0.55, 0.55, 0.55, 1.4, -3.72, -3.7, 'armor')               # ammunition door
    body.b(0.3, 0.42, 0.95, 1.0, -3.74, -3.72, 'dark')
    body.sym(1.25, 1.6, 1.2, 1.36, -3.72, -3.7, 'redlight')
    body.sym(1.3, 1.66, 1.48, 1.7, 0.2, 1.0, 'can')
    # turret: long box, wedge front, commander cupola, stowage
    tur = root.child('turret', (0, 1.48, -1.1))
    tur.b(-1.55, 1.55, 1.48, 2.85, -3.5, 0.9, 'armor')
    tur.b(-1.5, 1.5, 2.85, 2.92, -3.45, 0.85, 'paint')
    tur.beam('tur_front', -1.55, 1.55, (0.9, 2.85), (1.55, 2.25), 0.1, 'armor')
    tur.b(-1.55, 1.55, 1.48, 2.25, 0.9, 1.55, 'armor')
    tur.b(0.55, 1.15, 2.92, 3.12, -1.6, -1.0, 'paint')                 # commander cupola
    tur.b(0.6, 1.1, 3.12, 3.18, -1.55, -1.05, 'dark')
    for k in range(4):
        tur.b(0.53, 0.55, 2.96, 3.06, -1.55 + k * 0.14, -1.47 + k * 0.14, 'glass')
    tur.b(-1.15, -0.55, 2.92, 2.98, -1.8, -1.2, 'paint')               # loader hatch
    tur.b(-1.0, -0.65, 2.92, 3.25, 0.2, 0.55, 'paint')                 # gunner's sight
    tur.b(-0.96, -0.69, 2.98, 3.18, 0.55, 0.57, 'glass')
    tur.sym(1.55, 1.6, 1.7, 2.6, -3.3, 0.6, 'dark')                    # side rails
    tur.b(1.6, 1.85, 1.7, 2.3, -2.8, -1.2, 'can')
    tur.b(-1.85, -1.6, 1.72, 2.2, -2.9, -1.0, 'canvas')
    tur.b(1.3, 1.34, 2.92, 4.0, -3.3, -3.26, 'dark')                   # antennas
    tur.b(-1.34, -1.3, 2.92, 3.7, -3.3, -3.26, 'dark')
    # 155 mm gun: mantlet, long barrel with fume extractor and a big muzzle brake
    gp = (0, 2.3, 0.5)
    gun = tur.child('gun', gp)
    gun.b(-0.48, 0.48, 1.95, 2.65, 1.2, 1.78, 'armor')
    rec = gun.child('recoil', gp)
    rec.cyl_z('barrel', 0, 2.3, 3.75, 0.095, 4.1, 'dark', n=4)
    rec.cyl_z('sleeve', 0, 2.3, 2.3, 0.13, 1.0, 'paint', n=4)
    rec.cyl_z('evacuator', 0, 2.3, 3.6, 0.15, 0.55, 'paint', n=4)
    rec.b(-0.22, 0.22, 2.12, 2.48, 5.42, 5.8, 'dark')                  # muzzle brake
    rec.b(-0.23, 0.23, 2.2, 2.4, 5.5, 5.72, 'black')
    # ---- upgrades
    fcs = tur.child('upg_fcs')
    fcs.b(-1.45, -1.3, 2.92, 3.4, -0.5, -0.35, 'dark')
    fcs.b(-1.6, -1.15, 3.4, 3.62, -0.62, -0.2, 'dark')
    fcs.b(-1.55, -1.2, 3.45, 3.58, -0.2, -0.18, 'glass')
    fcs.b(-1.25, -1.17, 3.46, 3.56, -0.2, -0.18, 'redlight')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.7, 1.7, 1.52, 0.9, 2.6, 19, drape=0.3)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -1.55, 1.55, 2.92, -3.5, 0.6, 20, drape=0.5)
    return root, Painter('pzh2000', 'nato')


def m270():
    """M270: tracked chassis with an armoured three-man cab up front and a launcher box with two six-rocket pods."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.0, 1.5, [-2.4, -1.55, -0.7, 0.15, 1.0, 1.85], 0.28, 0.3,
                 drive=(2.65, 0.62, 0.27), idler=(-3.1, 0.55, 0.25), rear_drive=False)
    body.b(-1.0, 1.0, 0.28, 1.0, -3.3, 2.8, 'paint')
    body.b(-1.5, 1.5, 0.98, 1.45, -3.4, 0.9, 'armor')
    body.sym(1.5, 1.55, 0.48, 1.0, -3.2, 2.5, 'armor')
    # cab: sloped front with three armoured windows, side windows, roof hatches
    body.b(-1.5, 1.5, 0.98, 2.55, 0.9, 2.6, 'armor')
    body.beam('cab_front', -1.5, 1.5, (2.6, 2.55), (3.2, 1.3), 0.1, 'armor')
    body.b(-1.5, 1.5, 0.98, 1.3, 2.6, 3.2, 'armor')
    for x0, x1 in ((-1.3, -0.48), (-0.4, 0.4), (0.48, 1.3)):
        body.beam(f'win{int(x0 * 10)}', x0, x1, (2.714, 2.451), (2.954, 1.951), 0.04, 'glass')
    body.sym(1.5, 1.52, 1.85, 2.3, 1.35, 2.35, 'glass')
    body.b(-1.45, 1.45, 2.55, 2.62, 0.95, 2.55, 'paint')
    body.b(-1.1, -0.5, 2.62, 2.68, 1.3, 1.9, 'armor')
    body.b(0.5, 1.1, 2.62, 2.68, 1.3, 1.9, 'armor')
    body.sym(1.1, 1.4, 1.5, 1.66, 3.05, 3.12, 'light')
    body.b(-1.0, 1.0, 0.4, 0.6, 3.1, 3.3, 'dark')
    body.b(1.15, 1.27, 1.6, 2.2, 1.55, 1.67, 'dark')                   # exhaust
    body.b(-1.35, -1.31, 2.62, 3.6, 1.0, 1.04, 'dark')                 # antenna
    body.sym(1.25, 1.5, 1.1, 1.25, -3.42, -3.4, 'redlight')
    body.b(-1.4, 1.4, 1.45, 1.5, -3.35, 0.85, 'dark')                  # deck
    # turntable and launcher box: two pods, six rockets each, raised from the rear hinge
    tur = root.child('turret', (0, 1.5, -1.3))
    tur.b(-1.2, 1.2, 1.5, 1.6, -3.2, 0.6, 'dark')
    tur.sym(0.95, 1.1, 1.6, 2.15, -3.25, -2.95, 'paint')               # hinge brackets
    tur.beam('lift_l', -1.08, -0.98, (-1.2, 1.6), (-2.6, 2.0), 0.12, 'steel')
    tur.beam('lift_r', 0.98, 1.08, (-1.2, 1.6), (-2.6, 2.0), 0.12, 'steel')
    gun = tur.child('gun', (0, 2.05, -3.1))
    gun.b(-1.0, 1.0, 1.6, 1.66, -3.2, 0.7, 'armor')                    # box floor, sides, roof
    gun.sym(0.94, 1.0, 1.66, 2.5, -3.2, 0.7, 'armor')
    gun.b(-1.0, 1.0, 2.5, 2.56, -3.2, 0.7, 'armor')
    gun.b(-0.06, 0.06, 1.66, 2.5, -3.2, 0.7, 'paint')                  # between the pods
    gun.b(-1.0, 1.0, 1.66, 2.5, -3.22, -3.2, 'paint')
    for z in (-2.4, -1.2, 0.0):
        gun.b(-1.02, 1.02, 2.56, 2.6, z, z + 0.14, 'dark')
    gun.sym(1.0, 1.06, 2.0, 2.1, -3.15, -3.05, 'steel')
    for i in range(12):
        col = i % 4
        x = (col - 1.5) * 0.28 + (-0.16 if col < 2 else 0.16)
        y = 2.05 + ((i // 4) - 1) * 0.28
        gun.b(x - 0.12, x + 0.12, y - 0.12, y + 0.12, 0.66, 0.7, 'paint')   # tube face
        gun.b(x - 0.09, x + 0.09, y - 0.09, y + 0.09, 0.7, 0.71, 'black')
        r = gun.child(f'rkt_{i}')
        r.b(x - 0.07, x + 0.07, y - 0.07, y + 0.07, 0.6, 0.76, 'steel')
        r.b(x - 0.035, x + 0.035, y - 0.035, y + 0.035, 0.76, 0.8, 'steel')
    # ---- upgrades
    fcs = root.child('upg_fcs')
    fcs.b(0.95, 1.1, 2.62, 3.0, 1.0, 1.15, 'dark')
    fcs.b(0.82, 1.24, 3.0, 3.22, 0.9, 1.3, 'dark')
    fcs.b(0.86, 1.2, 3.05, 3.18, 1.3, 1.32, 'glass')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_cab', -1.5, 1.5, 2.62, 0.9, 2.6, 21, drape=0.35)
    camo_t = gun.child('upg_camo_t')
    camo_net(camo_t, 'camo_box', -1.0, 1.0, 2.6, -3.2, 0.4, 22, drape=0.4)
    crane = tur.child('upg_crane')
    crane.b(1.1, 1.3, 1.6, 1.75, -0.2, 0.2, 'dark')
    crane.b(1.14, 1.26, 1.75, 3.2, -0.06, 0.06, 'paint')
    crane.beam('crane_boom', 1.14, 1.26, (0.0, 3.15), (-2.4, 3.3), 0.12, 'paint')
    crane.b(1.18, 1.22, 2.7, 3.25, -2.36, -2.32, 'black')
    crane.b(1.14, 1.26, 2.6, 2.7, -2.4, -2.28, 'dark')
    return root, Painter('m270', 'olive')


def aav():
    """Amphibious assault vehicle: tall boat-shaped hull on tracks, sloped bow with a trim vane, weapon turret front right."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.05, 1.55, [-2.5, -1.6, -0.7, 0.2, 1.1, 2.0], 0.28, 0.3,
                 drive=(2.75, 0.62, 0.27), idler=(-3.2, 0.55, 0.25), rear_drive=False)
    body.b(-1.05, 1.05, 0.3, 1.0, -3.7, 2.9, 'paint')
    body.b(-1.58, 1.58, 0.98, 2.5, -3.75, 2.3, 'armor')
    body.b(-1.56, 1.56, 2.5, 2.56, -3.7, 2.25, 'paint')
    # boat bow: stepped fill under a long sloping plate, a trim vane folded against it
    body.b(-1.56, 1.56, 0.98, 2.45, 2.3, 2.7, 'armor')
    body.b(-1.56, 1.56, 0.7, 1.7, 2.7, 3.3, 'armor')
    body.b(-1.4, 1.4, 0.5, 1.15, 3.3, 3.7, 'armor')
    body.beam('bow', -1.58, 1.58, (2.7, 2.52), (3.85, 1.12), 0.1, 'armor')
    body.beam('bow_low', -1.4, 1.4, (3.85, 1.14), (3.35, 0.42), 0.1, 'armor')
    body.beam('trim_vane', -1.45, 1.45, (2.95, 2.3), (3.7, 1.38), 0.05, 'paint')
    body.sym(1.2, 1.45, 1.6, 1.8, 3.2, 3.26, 'light')
    # driver's cupola with vision blocks, commander behind him
    body.b(-1.25, -0.55, 2.56, 2.82, 1.7, 2.3, 'armor')
    for k in range(4):
        body.b(-1.2 + k * 0.17, -1.08 + k * 0.17, 2.6, 2.74, 2.3, 2.32, 'glass')
    body.b(-1.2, -0.6, 2.82, 2.86, 1.75, 2.25, 'dark')
    body.b(-1.2, -0.6, 2.56, 2.78, 0.9, 1.5, 'armor')
    body.b(-1.15, -0.65, 2.78, 2.82, 0.95, 1.45, 'dark')
    # deck: troop hatches, grilles, rub rails, side bolts, rear ramp, water jets
    body.b(-1.3, -0.1, 2.56, 2.6, -3.3, -0.6, 'paint')
    body.b(0.1, 1.3, 2.56, 2.6, -3.3, -0.6, 'paint')
    for i in range(5):
        z = 0.3 + i * 0.16
        body.b(0.3, 1.45, 2.56, 2.58, z - 0.6, z - 0.52, 'black')
    body.sym(1.58, 1.64, 1.9, 1.98, -3.6, 2.3, 'dark')
    body.sym(1.58, 1.64, 1.2, 1.26, -3.6, 2.3, 'dark')
    for z in (-3.0, -2.0, -1.0, 0.0, 1.0, 2.0):
        body.sym(1.58, 1.6, 1.3, 1.85, z - 0.03, z + 0.03, 'dark')
    body.b(-1.25, 1.25, 0.45, 2.35, -3.78, -3.75, 'armor')
    body.b(-0.5, 0.5, 0.6, 2.0, -3.8, -3.78, 'armor')
    body.b(-0.12, 0.12, 1.55, 1.75, -3.82, -3.8, 'glass')
    body.sym(0.85, 1.4, 0.45, 0.95, -3.92, -3.75, 'dark')              # water jets
    body.sym(1.3, 1.5, 1.4, 1.55, -3.78, -3.76, 'redlight')
    body.b(1.35, 1.5, 2.3, 2.75, 0.92, 1.08, 'dark')                   # exhaust
    body.b(-1.45, -1.41, 2.56, 3.7, -3.4, -3.36, 'dark')               # antennas
    body.b(1.41, 1.45, 2.56, 3.4, -3.4, -3.36, 'dark')
    body.b(-1.56, -1.2, 2.56, 2.8, -0.4, 0.4, 'can')
    # up-gun weapon station: turret front right, 40 mm grenade launcher and .50 side by side
    tur = root.child('turret', (0.75, 2.55, 1.7))
    tur.b(0.22, 1.28, 2.56, 3.2, 1.2, 2.25, 'armor')
    tur.b(0.26, 1.24, 3.2, 3.24, 1.25, 2.2, 'paint')
    tur.b(0.32, 0.7, 3.24, 3.32, 1.3, 1.7, 'paint')
    tur.b(0.9, 1.15, 3.2, 3.45, 1.4, 1.7, 'paint')
    tur.b(0.94, 1.11, 3.25, 3.4, 1.7, 1.72, 'glass')
    gun = tur.child('gun', (0.55, 2.95, 1.9))
    gun.b(0.35, 1.15, 2.78, 3.1, 2.1, 2.4, 'armor')
    gun.cyl_z('gl_barrel', 0.55, 2.95, 2.75, 0.075, 0.75, 'dark', n=4)
    gun.b(0.47, 0.63, 2.87, 3.03, 3.1, 3.16, 'black')
    gun.cyl_z('mg_barrel', 0.97, 2.95, 2.95, 0.035, 1.0, 'dark', n=2)
    gun.cyl_z('mg_jacket', 0.97, 2.95, 2.55, 0.06, 0.3, 'dark', n=4)
    # ---- upgrades
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, 0.35, 3.2, 2.05, -1, 'smk_l')
    smoke_dischargers(smoke, 1.15, 3.2, 2.05, 1, 'smk_r')
    lamp = root.child('upg_light')
    lamp.b(-1.15, -1.05, 2.56, 2.5 + 0.0, 2.4, 2.5, 'dark')
    lamp.b(-1.15, -1.05, 2.5, 2.52, 2.4, 2.5, 'dark')
    lamp.cyl_z('lamp_body', -1.1, 2.6, 2.5, 0.1, 0.22, 'dark', n=4)
    lamp.b(-1.18, -1.02, 2.52, 2.68, 2.61, 2.63, 'light')
    return root, Painter('aav', 'nato')


def patrol_boat():
    """Fast patrol boat: deep-V hull with a raked bow, T-top console amidships, twin mount (.50 + Mk 19) on the
    foredeck, two outboards on the transom."""
    root = Part('root')
    body = root.child('body')
    # hull: keel, chines and sides, solid up to the deck (0.75) so no water shows inside
    body.b(-0.45, 0.45, 0.0, 0.2, -3.1, 2.2, 'paint')
    body.b(-0.85, 0.85, 0.12, 0.42, -3.15, 2.0, 'paint')
    body.b(-1.15, 1.15, 0.35, 0.75, -3.2, 1.9, 'paint')
    body.sym(1.05, 1.17, 0.75, 1.22, -3.2, 1.9, 'paint')          # topsides / gunwale
    body.b(-1.05, 1.05, 0.72, 0.76, -3.15, 1.9, 'deck')
    # raked bow: narrowing steps under angled side plates, foredeck high enough for the gun
    for z0, z1, hw, y0, y1 in ((1.9, 2.35, 1.0, 0.2, 1.25), (2.35, 2.75, 0.75, 0.3, 1.27), (2.75, 3.05, 0.48, 0.42, 1.29),
                               (3.05, 3.25, 0.22, 0.55, 1.3)):
        body.b(-hw, hw, y0, y1, z0, z1, 'paint')
    body.yplate('bow_l', (-1.16, 1.9), (-0.12, 3.3), 0.4, 1.3, 0.08, 'paint')
    body.yplate('bow_r', (1.16, 1.9), (0.12, 3.3), 0.4, 1.3, -0.08, 'paint')
    body.b(-1.05, 1.05, 1.2, 1.25, 1.55, 1.9, 'deck')
    body.b(-1.05, 1.05, 0.75, 1.2, 1.55, 1.6, 'paint')               # front bulkhead of the cockpit
    body.sym(1.17, 1.24, 0.82, 0.98, -3.15, 1.95, 'rubber')          # fender strake
    body.beam('fender_bow', -0.2, 0.2, (3.2, 1.3), (3.32, 0.6), 0.08, 'rubber')
    body.sym(0.4, 0.5, 1.3, 1.36, 2.7, 2.9, 'dark')                  # cleats
    body.sym(1.0, 1.1, 1.22, 1.6, -3.0, -2.95, 'steel')              # grab rails
    body.sym(1.0, 1.1, 1.22, 1.6, -1.0, -0.95, 'steel')
    body.sym(1.0, 1.1, 1.58, 1.62, -3.0, -0.95, 'steel')
    body.sym(1.1, 1.18, 1.0, 1.06, 1.2, 1.5, 'light')                # nav lights
    body.b(1.14, 1.2, 1.0, 1.08, 1.2, 1.45, 'green')
    body.b(-1.2, -1.14, 1.0, 1.08, 1.2, 1.45, 'redlight')
    # console with windscreen, T-top on four posts, radome and whip antenna
    body.b(-0.55, 0.55, 0.75, 1.45, 0.45, 0.95, 'paint')
    body.beam('screen', -0.55, 0.55, (0.45, 1.45), (0.25, 1.78), 0.04, 'glass')
    body.b(-0.3, 0.3, 1.45, 1.5, 0.6, 0.85, 'dark')                  # instruments
    body.b(-0.12, 0.12, 1.3, 1.55, 0.38, 0.42, 'black')              # wheel
    body.b(-0.3, 0.3, 0.75, 1.05, -0.3, 0.15, 'seat')                # helm seat
    body.b(-0.3, 0.3, 1.05, 1.5, -0.32, -0.25, 'seat')
    for x in (-0.82, 0.78):
        for z in (-0.55, 0.9):
            body.b(x, x + 0.05, 0.76, 2.15, z, z + 0.05, 'steel')
    body.b(-0.9, 0.9, 2.15, 2.22, -0.65, 1.0, 'paint')
    body.b(-0.2, 0.2, 2.22, 2.42, -0.35, 0.05, 'light')               # radome
    body.b(0.55, 0.58, 2.22, 3.3, -0.5, -0.47, 'dark')
    # rear: bench for two, ammo boxes, transom with two outboards
    body.b(-0.95, 0.95, 0.75, 0.95, -1.9, -1.25, 'seat')
    body.b(-0.95, 0.95, 0.95, 1.35, -1.95, -1.88, 'seat')
    body.sym(0.6, 0.95, 0.76, 1.0, -0.9, -0.55, 'can')
    body.b(-1.05, 1.05, 0.35, 1.0, -3.25, -3.2, 'paint')
    for x in (-0.5, 0.5):
        body.b(x - 0.2, x + 0.2, 0.75, 1.35, -3.62, -3.25, 'black')   # cowling
        body.b(x - 0.17, x + 0.17, 1.35, 1.42, -3.58, -3.3, 'dark')
        body.b(x - 0.07, x + 0.07, 0.05, 0.75, -3.5, -3.35, 'dark')   # leg
        body.b(x - 0.12, x + 0.12, 0.0, 0.12, -3.6, -3.3, 'dark')     # skeg + prop
    # bow mount: pedestal, cradle, .50 cal left and Mk 19 right on one elevating cradle
    tur = root.child('turret', (0, 1.25, 2.1))
    tur.cyl_z('pedestal', 0, 1.25, 2.1, 0.09, 0.2, 'dark', n=4)
    tur.b(-0.08, 0.08, 1.25, 1.6, 2.02, 2.18, 'dark')
    tur.b(-0.34, 0.36, 1.58, 1.64, 1.95, 2.25, 'dark')
    gun = tur.child('gun', (-0.16, 1.72, 2.1))
    gun.b(-0.27, -0.05, 1.63, 1.82, 1.7, 2.3, 'dark')
    gun.cyl_z('mg_barrel', -0.16, 1.72, 3.0, 0.035, 1.3, 'dark', n=2)
    gun.cyl_z('mg_jacket', -0.16, 1.72, 2.5, 0.06, 0.4, 'dark', n=4)
    gun.b(-0.2, -0.12, 1.66, 1.78, 1.55, 1.7, 'black')                # spade grips
    gun.b(0.06, 0.3, 1.6, 1.84, 1.7, 2.4, 'dark')
    gun.cyl_z('gl_barrel', 0.18, 1.72, 2.7, 0.075, 0.7, 'dark', n=4)
    gun.b(0.12, 0.24, 1.84, 1.9, 1.8, 2.3, 'black')                   # feed tray
    gun.b(0.3, 0.42, 1.55, 1.75, 1.85, 2.15, 'can')                   # grenade can
    gun.b(-0.42, -0.27, 1.56, 1.74, 1.9, 2.2, 'can')                  # ammo can
    # ---- upgrades
    arm = root.child('upg_armor')
    arm.b(-0.58, 0.58, 0.76, 1.6, 0.96, 1.0, 'armor')                 # console plate
    arm.sym(0.58, 0.62, 0.76, 1.6, 0.3, 1.0, 'armor')
    arm.sym(1.17, 1.21, 1.22, 1.5, 1.0, 1.9, 'armor')                 # bow bulwarks
    tshield = tur.child('upg_armor_t')
    tshield.b(-0.6, 0.6, 1.42, 1.65, 2.32, 2.36, 'armor')
    tshield.b(-0.6, -0.3, 1.65, 2.05, 2.32, 2.36, 'armor')
    tshield.b(0.4, 0.6, 1.65, 2.05, 2.32, 2.36, 'armor')
    tshield.sym(0.6, 0.64, 1.42, 1.95, 1.95, 2.36, 'armor')
    lamp = root.child('upg_light')
    lamp.b(-0.06, 0.06, 2.22, 2.28, 0.6, 0.72, 'dark')
    lamp.cyl_z('lamp_body', 0, 2.34, 0.72, 0.1, 0.28, 'dark', n=4)
    lamp.b(-0.08, 0.08, 2.26, 2.42, 0.86, 0.88, 'light')
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, 0.75, 2.22, 0.8, 1, 'smk_r')
    smoke_dischargers(smoke, -0.75, 2.22, 0.8, -1, 'smk_l')
    pt = Painter('patrol_boat', 'navy')
    pt.waterline = 0.45
    return root, pt


def landing_craft():
    """Landing craft: a steel box with a bow ramp, open well deck for the troops, raised stern with the coxswain's
    armoured helm on the right and a .50 cal tub on the left."""
    root = Part('root')
    body = root.child('body')
    # bottom solid up to the well deck (0.55), slab sides, a short bevel under the bow
    body.b(-1.45, 1.45, 0.0, 0.55, -3.6, 3.3, 'paint')
    body.b(-1.45, 1.45, 0.15, 0.55, 3.3, 3.5, 'paint')
    body.sym(1.35, 1.5, 0.0, 2.0, -3.6, 3.35, 'armor')
    body.b(-1.35, 1.35, 0.55, 0.58, -2.05, 3.3, 'deck')
    for z in (-1.4, -0.4, 0.6, 1.6, 2.6):                             # side frames inside the well
        body.sym(1.25, 1.35, 0.58, 1.95, z, z + 0.1, 'paint')
    body.sym(1.5, 1.58, 0.5, 0.65, -3.5, 3.3, 'rubber')               # rub rails
    body.sym(1.5, 1.58, 1.5, 1.62, -3.5, 3.3, 'rubber')
    body.sym(1.25, 1.35, 1.95, 2.0, -2.0, 3.3, 'steel')               # cap rail
    body.sym(1.35, 1.5, 2.0, 2.1, 2.8, 3.05, 'dark')                  # ramp winch posts
    body.sym(1.38, 1.47, 2.1, 2.35, 2.88, 2.97, 'dark')
    # stern: engine deck, transom, exhaust stacks, the coxswain's helm right and the gun tub left
    body.b(-1.35, 1.35, 0.55, 1.3, -3.6, -2.05, 'paint')
    body.b(-1.35, 1.35, 1.3, 1.33, -3.6, -2.05, 'deck')
    body.b(-1.5, 1.5, 0.3, 2.0, -3.68, -3.6, 'paint')
    body.sym(1.0, 1.2, 1.33, 2.45, -3.45, -3.25, 'dark')
    body.sym(1.0, 1.2, 2.45, 2.5, -3.45, -3.25, 'black')
    # helm: armoured box with vision slits
    body.b(0.2, 0.24, 1.33, 2.25, -3.2, -2.05, 'armor')
    body.b(0.2, 1.35, 1.33, 2.25, -2.09, -2.05, 'armor')
    body.b(0.3, 1.25, 2.0, 2.06, -2.1, -2.08, 'black')
    body.b(0.45, 0.9, 1.33, 1.85, -2.35, -2.09, 'dark')               # wheel stand
    body.b(0.6, 0.76, 1.6, 1.9, -2.4, -2.36, 'black')
    # gun tub
    body.b(-1.35, -0.2, 1.33, 1.95, -2.09, -2.05, 'armor')
    body.b(-0.24, -0.2, 1.33, 1.95, -3.2, -2.05, 'armor')
    # the well: rubber mat strips, bollards, an inner rear bulkhead with a door
    for x in (-0.9, -0.3, 0.3, 0.9):
        body.b(x - 0.2, x + 0.2, 0.58, 0.6, -1.9, 3.1, 'rubber')
    body.b(-0.4, 0.4, 0.55, 1.3, -2.08, -2.04, 'dark')
    body.sym(1.0, 1.2, 1.33, 1.5, -3.55, -3.45, 'dark')
    # bow ramp: hinged at its foot, stands up as the front wall, folds down onto the beach
    ramp = root.child('ramp', (0, 0.55, 3.38))
    ramp.b(-1.35, 1.35, 0.55, 2.05, 3.32, 3.45, 'armor')
    for x in (-1.0, -0.35, 0.35, 1.0):
        ramp.b(x - 0.06, x + 0.06, 0.6, 2.0, 3.24, 3.32, 'paint')     # stiffeners on the inside
    ramp.b(-1.35, 1.35, 1.9, 2.05, 3.45, 3.52, 'paint')
    ramp.b(-1.3, 1.3, 0.6, 0.66, 3.45, 3.5, 'dark')
    # .50 cal on a pintle in the gun tub
    tur = root.child('turret', (-0.68, 1.95, -2.35))
    tur.cyl_z('pintle', -0.68, 1.6, -2.35, 0.06, 0.12, 'dark', n=4)
    tur.b(-0.73, -0.63, 1.33, 2.25, -2.4, -2.3, 'dark')
    tur.b(-0.82, -0.54, 2.2, 2.27, -2.45, -2.25, 'dark')
    gun = tur.child('gun', (-0.68, 2.35, -2.35))
    gun.b(-0.79, -0.57, 2.26, 2.45, -2.75, -2.1, 'dark')
    gun.cyl_z('mg_barrel', -0.68, 2.35, -1.4, 0.035, 1.3, 'dark', n=2)
    gun.cyl_z('mg_jacket', -0.68, 2.35, -1.9, 0.06, 0.4, 'dark', n=4)
    gun.b(-0.72, -0.64, 2.29, 2.41, -2.9, -2.75, 'black')
    gun.b(-0.94, -0.79, 2.2, 2.38, -2.6, -2.3, 'can')
    # ---- upgrades
    arm = root.child('upg_armor')
    arm.b(0.2, 1.35, 2.25, 2.29, -3.2, -2.05, 'armor')                # helm roof
    arm.b(0.2, 1.35, 2.25, 2.55, -2.09, -2.05, 'armor')
    tsh = tur.child('upg_armor_t')
    tsh.b(-1.08, -0.28, 2.05, 2.6, -2.12, -2.08, 'armor')
    tsh.b(-1.08, -0.92, 2.6, 2.75, -2.12, -2.08, 'armor')
    tsh.b(-0.44, -0.28, 2.6, 2.75, -2.12, -2.08, 'armor')
    lamp = root.child('upg_light')
    lamp.b(0.62, 0.74, 2.25, 2.45, -2.45, -2.35, 'dark')
    lamp.cyl_z('lamp_body', 0.68, 2.55, -2.35, 0.1, 0.28, 'dark', n=4)
    lamp.b(0.6, 0.76, 2.47, 2.63, -2.21, -2.19, 'light')
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, 1.2, 2.25, -2.3, 1, 'smk_r')
    smoke_dischargers(smoke, 0.35, 2.25, -2.3, -1, 'smk_l')
    pt = Painter('landing_craft', 'navy')
    pt.waterline = 0.5
    return root, pt


def predator():
    """MALE drone: slim fuselage with the satcom bulge over the nose, long straight wings, inverted V-tail with a
    ventral fin, pusher propeller, sensor ball under the nose, a Hellfire on each wing."""
    root = Part('root')
    body = root.child('body')
    # fuselage: rear cone, main body, the bulbous nose
    body.b(-0.27, 0.27, 0.58, 1.12, -1.6, 1.5, 'paint')
    body.b(-0.22, 0.22, 0.62, 1.06, -2.1, -1.6, 'paint')
    body.b(-0.15, 0.15, 0.7, 0.98, -2.4, -2.1, 'paint')
    body.b(-0.25, 0.25, 0.6, 1.22, 1.5, 2.1, 'paint')
    body.b(-0.22, 0.22, 0.64, 1.2, 2.1, 2.45, 'paint')
    body.b(-0.16, 0.16, 0.7, 1.1, 2.45, 2.65, 'paint')
    body.b(-0.08, 0.08, 0.78, 0.98, 2.65, 2.72, 'paint')
    body.b(-0.2, 0.2, 1.12, 1.18, -0.5, 1.5, 'paint')                 # spine
    body.b(-0.12, 0.12, 1.12, 1.2, -1.4, -0.9, 'dark')                # intake
    body.b(-0.03, 0.03, 1.2, 1.5, 0.6, 0.75, 'dark')                  # antennas
    body.b(-0.03, 0.03, 1.18, 1.35, -1.2, -1.1, 'dark')
    body.b(-0.04, 0.04, 0.82, 0.88, 2.72, 3.05, 'dark')               # pitot probe
    body.sym(0.27, 0.29, 0.75, 0.82, 1.7, 1.9, 'glass')               # nose camera windows
    # wings: long and straight, flaps and ailerons as dark lines, nav lights at the tips
    for side in (-1, 1):
        x0, x1 = (0.27, 4.9) if side > 0 else (-4.9, -0.27)
        body.b(x0, x1, 0.94, 1.0, -0.2, 0.42, 'paint')
        body.b(x0, x1, 0.93, 0.95, -0.24, -0.2, 'dark')
    body.b(4.9, 4.95, 0.93, 1.01, -0.15, 0.35, 'green')
    body.b(-4.95, -4.9, 0.93, 1.01, -0.15, 0.35, 'redlight')
    # inverted V-tail and the ventral fin
    for side in (-1, 1):
        fin = body.child('tail_' + ('r' if side > 0 else 'l'), (side * 0.15, 0.84, -2.15), (0, 0, side * -40))
        x0 = side * 0.15
        fin.b(min(x0, x0 + side * 1.25), max(x0, x0 + side * 1.25), 0.82, 0.86, -2.4, -1.95, 'paint')
    body.b(-0.03, 0.03, 0.3, 0.7, -2.3, -1.9, 'paint')
    body.b(-0.05, 0.05, 0.3, 0.36, -2.3, -2.0, 'dark')
    # pusher propeller behind the tail cone
    prop = root.child('prop', (0, 0.84, -2.5))
    prop.b(-0.07, 0.07, 0.77, 0.91, -2.58, -2.42, 'dark')
    prop.b(-0.05, 0.05, 0.1, 1.58, -2.52, -2.48, 'black')
    prop.b(-0.74, 0.74, 0.79, 0.89, -2.52, -2.48, 'black')
    # landing gear: steerable nose wheel, two main legs
    body.b(-0.03, 0.03, 0.2, 0.62, 2.05, 2.11, 'steel')
    road_wheel(root, 'wheel_f', 0, 0.14, 2.08, 0.14, 0.08)
    for side in (-1, 1):
        body.strut('gear_' + ('r' if side > 0 else 'l'), (side * 0.2, 0.6, -0.05), (side * 0.62, 0.16, -0.05), 0.05, 'steel')
        road_wheel(root, 'wheel_r' + ('r' if side > 0 else 'l'), side * 0.66, 0.14, -0.05, 0.14, 0.08)
    # sensor ball under the nose (turns and tilts with the operator's view)
    tur = root.child('turret', (0, 0.62, 1.55))
    tur.b(-0.06, 0.06, 0.55, 0.62, 1.49, 1.61, 'dark')
    gun = tur.child('gun', (0, 0.42, 1.55))
    gun.b(-0.16, 0.16, 0.28, 0.56, 1.42, 1.68, 'paint')
    gun.b(-0.13, 0.13, 0.31, 0.53, 1.39, 1.71, 'paint')
    gun.b(-0.1, 0.02, 0.36, 0.48, 1.71, 1.72, 'glass')
    gun.b(0.04, 0.1, 0.4, 0.46, 1.71, 1.72, 'redlight')
    # Hellfires on their pylons: msl_0 is the right one (the left one goes first)
    for i, side in enumerate((1, -1)):
        x = side * 1.55
        body.b(x - 0.03, x + 0.03, 0.62, 0.94, 0.0, 0.4, 'dark')
        m = root.child('msl_%d' % i)
        m.cyl_z('msl_%d_body' % i, x, 0.52, 0.2, 0.06, 0.95, 'can', n=4)
        m.b(x - 0.05, x + 0.05, 0.47, 0.57, 0.67, 0.72, 'dark')
        m.b(x - 0.14, x + 0.14, 0.51, 0.53, -0.22, -0.12, 'dark')
        m.b(x - 0.01, x + 0.01, 0.38, 0.66, -0.22, -0.12, 'dark')
    return root, Painter('predator', 'drone')


def jet_gear(root, body, name, x, z, r, top, strut='steel'):
    """Landing gear leg with its wheel: retracts in flight (the 'gear_' and 'wheel_' parts are hidden up there)."""
    g = root.child('gear_' + name)
    g.b(x - 0.04, x + 0.04, r, top, z - 0.04, z + 0.04, strut)
    g.b(x - 0.1, x + 0.1, r * 1.8, r * 1.8 + 0.06, z - 0.1, z + 0.1, 'dark')
    road_wheel(root, 'wheel_' + name, x, r, z, r, 0.12 if r > 0.22 else 0.09)


def a10():
    """A-10: long straight fuselage, bubble canopy far forward, the GAU-8 muzzle under the nose, thick straight low
    wings with the main gear pods, two engines high on the rear fuselage, twin fins on the tailplane tips. Rocket pods
    and bombs on the wing pylons."""
    root = Part('root')
    body = root.child('body')
    # fuselage, nose and tail cone
    body.b(-0.38, 0.38, 0.75, 1.55, -3.2, 3.3, 'paint')
    body.b(-0.33, 0.33, 0.8, 1.48, 3.3, 3.85, 'paint')
    body.b(-0.25, 0.25, 0.85, 1.35, 3.85, 4.2, 'paint')
    body.b(-0.3, 0.3, 0.85, 1.45, -3.9, -3.2, 'paint')
    body.b(-0.2, 0.2, 0.95, 1.4, -4.3, -3.9, 'paint')
    body.b(-0.36, 0.36, 1.55, 1.62, -1.8, 2.0, 'paint')              # spine
    body.b(-0.39, 0.39, 1.2, 1.24, 2.0, 3.2, 'dark')                  # armoured tub seam
    body.b(-0.4, 0.4, 0.9, 1.0, 3.2, 3.3, 'dark')
    # GAU-8: the seven barrels peek out under the nose
    body.cyl_z('gau8', 0, 0.86, 4.35, 0.12, 0.5, 'dark', n=4)
    body.cyl_z('gau8_bore', 0, 0.86, 4.61, 0.05, 0.04, 'black', n=2)
    # bubble canopy (its own part: hidden from the inside) and the windscreen frame
    can = root.child('canopy')
    can.b(-0.3, 0.3, 1.55, 2.0, 1.9, 3.0, 'glass')
    can.b(-0.22, 0.22, 2.0, 2.12, 2.0, 2.8, 'glass')
    body.b(-0.31, 0.31, 1.55, 2.02, 2.98, 3.06, 'dark')
    body.b(-0.31, 0.31, 1.55, 1.75, 1.85, 1.92, 'dark')
    # wings: straight, thick at the root, the tips droop
    for side in (-1, 1):
        def sx(a, b):
            return (a, b) if side > 0 else (-b, -a)
        body.b(*sx(0.38, 2.2), 0.82, 1.02, -0.7, 1.0, 'paint')
        body.b(*sx(2.2, 4.4), 0.86, 1.0, -0.55, 0.8, 'paint')
        body.b(*sx(4.4, 4.75), 0.8, 0.95, -0.45, 0.7, 'paint')
        body.b(*sx(0.38, 4.4), 0.83, 0.86, -0.78, -0.7, 'dark')      # flaps
        # main gear pods under the wing
        body.b(*sx(1.05, 1.45), 0.5, 0.84, -0.1, 1.45, 'paint')
        # engine pylon and nacelle
        body.b(*sx(0.38, 0.72), 1.45, 1.78, -2.4, -1.4, 'paint')
    body.b(4.75, 4.8, 0.82, 0.95, -0.3, 0.55, 'green')
    body.b(-4.8, -4.75, 0.82, 0.95, -0.3, 0.55, 'redlight')
    for side in (-1, 1):
        x = side * 0.98
        body.cyl_z('nacelle_' + ('r' if side > 0 else 'l'), x, 1.85, -1.85, 0.42, 1.9, 'paint', n=4)
        body.cyl_z('intake_' + ('r' if side > 0 else 'l'), x, 1.85, -0.88, 0.36, 0.04, 'dark', n=4)
        body.cyl_z('nozzle_' + ('r' if side > 0 else 'l'), x, 1.85, -2.85, 0.3, 0.2, 'dark', n=4)
    # tailplane with the twin fins at its tips
    body.b(-1.85, 1.85, 1.38, 1.46, -4.1, -3.35, 'paint')
    for side in (-1, 1):
        x = side * 1.85
        body.b(x - 0.05, x + 0.05, 0.95, 2.45, -4.15, -3.45, 'paint')
        body.b(x - 0.05, x + 0.05, 1.6, 2.35, -3.45, -3.3, 'paint')
    # landing gear: nose leg offset to the right, mains half out of their pods
    jet_gear(root, body, 'f', 0.18, 3.0, 0.2, 0.8)
    jet_gear(root, body, 'rr', 1.25, 0.75, 0.28, 0.6)
    jet_gear(root, body, 'rl', -1.25, 0.75, 0.28, 0.6)
    # pylons: rocket pods outboard, bombs in between (bomb_0..3 as many as are loaded)
    for side in (-1, 1):
        x = side * 2.6
        body.b(x - 0.04, x + 0.04, 0.7, 0.84, 0.3, 1.1, 'dark')
        body.cyl_z('pod_' + ('r' if side > 0 else 'l'), x, 0.55, 0.5, 0.19, 1.2, 'can', n=4)
        body.cyl_z('pod_face_' + ('r' if side > 0 else 'l'), x, 0.55, 1.11, 0.15, 0.02, 'black', n=4)
    for i, x in enumerate((1.9, -1.9, 3.4, -3.4)):
        body.b(x - 0.04, x + 0.04, 0.7, 0.86, 0.0, 0.7, 'dark')
        bm = root.child('bomb_%d' % i)
        bm.cyl_z('bomb_%d_body' % i, x, 0.52, 0.3, 0.15, 1.05, 'nato_bomb', n=4)
        bm.b(x - 0.06, x + 0.06, 0.46, 0.58, 0.83, 0.95, 'nato_bomb')
        bm.b(x - 0.2, x + 0.2, 0.51, 0.53, -0.38, -0.2, 'dark')
        bm.b(x - 0.01, x + 0.01, 0.32, 0.72, -0.38, -0.2, 'dark')
        bm.b(x - 0.155, x + 0.155, 0.37, 0.67, 0.62, 0.66, 'tip')
    return root, Painter('a10', 'ghost')


def f35():
    """F-35: wide blended fuselage with the side intakes, long canopy, trapezoid wings and tailplanes, twin canted
    fins, one big engine nozzle. Weapons stay in the internal bays (stealth); the afterburner flame shows at the
    nozzle."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.75, 0.75, 0.75, 1.42, -2.7, 1.9, 'paint')
    body.b(-0.55, 0.55, 0.8, 1.45, 1.9, 2.9, 'paint')
    body.b(-0.4, 0.4, 0.86, 1.38, 2.9, 3.4, 'paint')
    body.b(-0.27, 0.27, 0.92, 1.3, 3.4, 3.8, 'paint')
    body.b(-0.14, 0.14, 1.0, 1.2, 3.8, 4.1, 'paint')
    body.b(-0.6, 0.6, 0.8, 1.35, -3.2, -2.7, 'paint')
    body.b(-0.5, 0.5, 1.42, 1.5, -2.0, 1.2, 'paint')                 # spine
    body.b(-0.76, 0.76, 0.74, 0.78, -1.8, 0.8, 'dark')               # bay doors
    body.b(-0.01, 0.01, 0.72, 0.78, -1.8, 0.8, 'dark')
    # intakes either side behind the canopy
    for side in (-1, 1):
        def sx(a, b):
            return (a, b) if side > 0 else (-b, -a)
        body.b(*sx(0.75, 0.98), 0.86, 1.32, 0.3, 1.7, 'paint')
        body.b(*sx(0.76, 0.96), 0.9, 1.28, 1.7, 1.74, 'black')
        # wings: trapezoid in steps, swept leading edge, straight trailing edge
        for k, (a, b, z0, z1) in enumerate(((0.75, 1.3, -2.2, 0.9), (1.3, 1.85, -2.1, 0.3), (1.85, 2.4, -2.0, -0.3), (2.4, 2.85, -1.9, -0.9))):
            body.b(*sx(a, b), 1.0, 1.08, z0, z1, 'paint')
        # tailplanes
        for a, b, z0, z1 in ((0.6, 1.2, -3.9, -2.75), (1.2, 1.75, -3.85, -3.15), (1.75, 2.05, -3.8, -3.45)):
            body.b(*sx(a, b), 1.02, 1.07, z0, z1, 'paint')
        # canted fins
        fin = body.child('fin_' + ('r' if side > 0 else 'l'), (side * 0.6, 1.45, -3.0), (0, 0, side * -25))
        x = side * 0.6
        fin.b(x - 0.04, x + 0.04, 1.45, 2.05, -3.55, -2.45, 'paint')
        fin.b(x - 0.04, x + 0.04, 2.05, 2.4, -3.6, -2.95, 'paint')
    body.b(2.85, 2.88, 1.0, 1.08, -1.7, -1.0, 'green')
    body.b(-2.88, -2.85, 1.0, 1.08, -1.7, -1.0, 'redlight')
    # gun fairing over the left intake
    body.b(-0.72, -0.5, 1.42, 1.52, 1.6, 2.6, 'paint')
    body.b(-0.65, -0.57, 1.44, 1.5, 2.6, 2.64, 'black')
    # canopy, one piece, and its frame
    can = root.child('canopy')
    can.b(-0.3, 0.3, 1.45, 1.76, 1.3, 2.9, 'glass')
    can.b(-0.2, 0.2, 1.76, 1.84, 1.5, 2.5, 'glass')
    body.b(-0.31, 0.31, 1.45, 1.58, 2.9, 3.0, 'dark')
    # engine: nozzle and the afterburner flame inside it
    body.cyl_z('nozzle', 0, 1.08, -3.45, 0.38, 0.5, 'dark', n=6)
    body.cyl_z('nozzle_in', 0, 1.08, -3.71, 0.3, 0.02, 'black', n=4)
    ab = root.child('burner')
    ab.cyl_z('burner_core', 0, 1.08, -4.0, 0.26, 0.6, 'flame', n=4)
    ab.cyl_z('burner_tip', 0, 1.08, -4.55, 0.16, 0.5, 'flame', n=4)
    # landing gear
    jet_gear(root, body, 'f', 0, 2.7, 0.17, 0.8)
    jet_gear(root, body, 'rr', 0.95, -0.9, 0.22, 0.8)
    jet_gear(root, body, 'rl', -0.95, -0.9, 0.22, 0.8)
    return root, Painter('f35', 'stealth')


VEHICLES = {'jeep': jeep, 'tank': tank, 'ifv': ifv, 'rocket_truck': rocket_truck,
            'attack_helicopter': helicopter, 'hmg_tripod': hmg_tripod, 'mortar': mortar,
            'mrap': mrap, 'fennek': fennek, 'stryker_mgs': stryker_mgs, 'gepard': gepard,
            'pzh2000': pzh2000, 'm270': m270, 'aav': aav, 'patrol_boat': patrol_boat, 'landing_craft': landing_craft,
            'predator': predator, 'a10': a10, 'f35': f35}

if __name__ == '__main__':
    built = []
    ids = sys.argv[1:] or list(VEHICLES)
    for vid in VEHICLES:
        root, painter = VEHICLES[vid]()
        uv, tw, th = bake(vid, root, painter)
        built.append((vid, root, uv, tw, th))
        icon(vid, root, painter)
        prev = os.path.join(HERE, '..', 'build', 'vehicle_preview')
        os.makedirs(prev, exist_ok=True)
        upg = {p.name for p in root.walk() if p.name.startswith('upg_')}
        a = render_iso(root, painter, {'alt_mg'})
        b = render_iso(root, painter, upg | {'alt_mg'}, yaw=145)
        sheet = Image.new('RGBA', (1280, 640), (200, 210, 220, 255))
        sheet.alpha_composite(a, (0, 0)); sheet.alpha_composite(b, (640, 0))
        sheet.save(os.path.join(prev, vid + '.png'))
        print(vid, 'texture', tw, 'x', th, 'parts', sum(1 for _ in root.walk()))
    write_java(built)
