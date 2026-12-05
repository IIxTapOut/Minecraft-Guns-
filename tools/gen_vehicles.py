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

    def walk(self):
        yield self
        for c in self.children:
            yield from c.walk()


# ------------------------------------------------------------------ materials

PAL = {
    'olive': (88, 96, 60), 'nato_green': (78, 90, 56), 'nato_brown': (92, 74, 50), 'nato_black': (36, 37, 33),
    'tan': (170, 150, 108),
}
MAT = {
    'dark': (52, 54, 52), 'steel': (112, 114, 112), 'rubber': (30, 30, 30), 'track': (58, 55, 50), 'glass': (62, 86, 98),
    'light': (236, 228, 190), 'redlight': (170, 30, 24), 'canvas': (150, 132, 96), 'seat': (66, 70, 48),
    'net': (80, 88, 58), 'can': (78, 86, 54), 'black': (22, 22, 22), 'brass': (178, 140, 64), 'wood': (122, 86, 52),
    'mud': (92, 76, 56), 'amber': (220, 140, 40), 'chrome': (180, 184, 186),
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
            if kind == 'top':
                dust = np.clip(fbm(X * 1.3, Y, Z * 1.3, self.seed + 11, 3) - 0.35, 0, 1) * 0.55
                col = col * (1 - dust[..., None]) + np.array(PAL['tan']) * dust[..., None]
            if kind == 'side':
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


def write_java(vehicles):
    methods = []
    for vid, root, uv, tw, th in vehicles:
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


VEHICLES = {'jeep': jeep}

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
