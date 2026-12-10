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
# Aircraft are built at player-fit proportions and then brought up to the size of the ground vehicles (which are
# some 85-100 % of the real thing: jeep, tank, IFV): k times, about their origin; cockpits stay at human scale.
# (The same factors are in VehicleType: .scale(...))
LITTLE_BIRD_K = 1.4
V22_K = 2.8
HELI_K, PREDATOR_K, A10_K, F35_K, EF_K, B21_K, AC130_K = 1.5, 1.3, 1.6, 1.55, 1.5, 3.6, 3.0

# ------------------------------------------------------------------ geometry


class Box:
    def __init__(self, x0, x1, y0, y1, z0, z1, mat):
        self.x0, self.x1 = sorted((x0, x1)); self.y0, self.y1 = sorted((y0, y1)); self.z0, self.z1 = sorted((z0, z1))
        self.mat = mat


class Part:
    def __init__(self, name, pivot=(0, 0, 0), rot=(0, 0, 0)):
        self.name, self.pivot, self.rot = name, tuple(pivot), tuple(rot)
        self.boxes, self.children = [], []
        # crew-scale part: when the vehicle is scaled up, it keeps its size and only moves with this point
        self.anchor = None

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

    def wedge(self, x0, x1, a, b, floor, mat, n=8, above=False):
        """Fills the space under a sloped plate from a to b ((z, y) points) down to floor (with above: behind a lower
        glacis, from the plate up to floor) with n steps that stay just inside the plate, so the sides of a sloped
        front are closed instead of open to the hollow hull."""
        (za, ya), (zb, yb) = a, b
        for i in range(n):
            z0, z1 = za + (zb - za) * i / n, za + (zb - za) * (i + 1) / n
            y0, y1 = ya + (yb - ya) * i / n, ya + (yb - ya) * (i + 1) / n
            lo, hi = (max(y0, y1), floor) if above else (floor, min(y0, y1))
            if hi > lo + 0.01:
                self.b(x0, x1, lo, hi, min(z0, z1), max(z0, z1), mat)
        return self

    def wall(self, axis, at, t, u0, u1, v0, v1, holes, mat, glass='glass', glass_part=None):
        """Flat wall with rectangular window holes (a glass pane in each). axis 'x': a side wall at x=at, u=z, v=y;
        'z': a front/back wall at z=at, u=x, v=y; 'y': a roof/floor at y=at, u=x, v=z. The wall runs from at to
        at+t (t may be negative)."""
        us = sorted({u0, u1, *(h[0] for h in holes), *(h[1] for h in holes)})
        vs = sorted({v0, v1, *(h[2] for h in holes), *(h[3] for h in holes)})
        a0, a1 = sorted((at, at + t))

        def put(ua, ub, va, vb, m, lo=a0, hi=a1, part=self):
            if axis == 'x': part.b(lo, hi, va, vb, ua, ub, m)
            elif axis == 'z': part.b(ua, ub, va, vb, lo, hi, m)
            else: part.b(ua, ub, lo, hi, va, vb, m)
        for i in range(len(vs) - 1):
            run = None
            for j in range(len(us) - 1):
                uc, vc = (us[j] + us[j + 1]) / 2, (vs[i] + vs[i + 1]) / 2
                solid = u0 <= uc <= u1 and v0 <= vc <= v1 and not any(h[0] < uc < h[1] and h[2] < vc < h[3] for h in holes)
                if solid:
                    run = (run[0] if run else us[j], us[j + 1])
                if (not solid or j == len(us) - 2) and run:
                    put(run[0], run[1], vs[i], vs[i + 1], mat)
                    run = None
        if glass:
            mid = (a0 + a1) / 2
            for h in holes:
                if len(h) < 5 or h[4]:   # a fifth element False: an opening without a pane
                    put(h[0], h[1], h[2], h[3], glass, mid - 0.01, mid + 0.01, glass_part or self)
        return self

    def shell(self, x0, x1, y0, y1, z0, z1, t, mat, holes=None, open_faces=(), glass_part=None):
        """Hollow box (a cab you can sit in): walls t thick inside the outline, windows cut per face.
        holes: {'front'|'back'|'left'|'right'|'top': [(u0, u1, v0, v1), ...]} in the face's (u, v) as in wall().
        glass_part: where the panes go - the 'canopy' part, which riders don't see in first person."""
        holes = holes or {}
        g = glass_part
        if 'floor' not in open_faces: self.wall('y', y0, t, x0, x1, z0, z1, holes.get('floor', []), mat, glass_part=g)
        if 'top' not in open_faces: self.wall('y', y1, -t, x0, x1, z0, z1, holes.get('top', []), mat, glass_part=g)
        if 'front' not in open_faces: self.wall('z', z1, -t, x0, x1, y0 + t, y1 - t, holes.get('front', []), mat, glass_part=g)
        if 'back' not in open_faces: self.wall('z', z0, t, x0, x1, y0 + t, y1 - t, holes.get('back', []), mat, glass_part=g)
        if 'right' not in open_faces: self.wall('x', x1, -t, z0 + t, z1 - t, y0 + t, y1 - t, holes.get('right', []), mat, glass_part=g)
        if 'left' not in open_faces: self.wall('x', x0, t, z0 + t, z1 - t, y0 + t, y1 - t, holes.get('left', []), mat, glass_part=g)
        return self

    def star(self, name, cx, cy, cz, r, t, w, mat, n=4):
        """n thin bars through the axle: sprocket teeth / spokes (2n tips)."""
        holder = self.child(name, (cx, cy, cz))
        for k in range(n):
            p = holder.child(f'{name}_s{k}', (cx, cy, cz), (k * 180.0 / n + 90.0 / n, 0, 0))
            p.b(cx - w / 2, cx + w / 2, cy - r, cy + r, cz - t / 2, cz + t / 2, mat)
        return holder

    def oct(self, x0, x1, y0, y1, z0, z1, ch, mat):
        """Box along z with its four long edges chamfered (an octagon in cross-section)."""
        self.b(x0, x1, y0 + ch, y1 - ch, z0, z1, mat)
        self.b(x0 + ch, x1 - ch, y0, y1, z0, z1, mat)

    def wing(self, name, root_x, tip_x, le, te, y0, y1, mat, steps=8, edge=0.28):
        """Flat wing between root_x and tip_x (either side of the centre line): chordwise strips follow the leading
        edge le(x) and trailing edge te(x) (z as a function of |x|), and a slanted strip along the leading edge
        hides the steps, so the edge reads as one straight swept line."""
        sg = 1 if tip_x > root_x else -1
        a0, a1 = abs(root_x), abs(tip_x)
        for k in range(steps):
            xa = a0 + (a1 - a0) * k / steps
            xb = a0 + (a1 - a0) * (k + 1) / steps
            z0 = max(te(xa), te(xb))
            z1 = min(le(xa), le(xb))
            lo, hi = sorted((sg * xa, sg * xb))
            self.b(lo, hi, y0, y1, z0, z1, mat)
        # leading edge strip, a little proud of the wing
        pa, pb = (sg * a0, le(a0)), (sg * a1, le(a1))
        pad = (y1 - y0) * 0.15
        self.yplate(name + '_le', pa, pb, y0 - pad, y1 + pad, edge * sg, mat)

    def fin(self, name, x, t, y0, y1, le, te, mat, steps=6, edge=0.3):
        """Vertical fin of thickness t at x from y0 to y1: bands follow le(y) and te(y) (z as functions of y), a
        slanted strip along the leading edge hides the steps."""
        for k in range(steps):
            ya = y0 + (y1 - y0) * k / steps
            yb = y0 + (y1 - y0) * (k + 1) / steps
            self.b(x - t / 2, x + t / 2, ya, yb, te((ya + yb) / 2), min(le(ya), le(yb)), mat)
        za, zb = le(y0), le(y1)
        # the beam is centred on its line: shift it back by half its width so it covers the steps, not the air
        n = math.hypot(zb - za, y1 - y0)
        dz, dy = (y1 - y0) / n * edge / 2, -(zb - za) / n * edge / 2
        if dz > 0:
            dz, dy = -dz, -dy
        self.beam(name + '_le', x - t / 2 - 0.005, x + t / 2 + 0.005, (za + dz, y0 + dy), (zb + dz, y1 + dy), edge, mat)

    def glazed(self, glass_part, name, x0, x1, a, b, t, panes, mat, frame='dark', ft=0.012, fw=0.025):
        """Slanted plate like beam() from (z, y) a to b with window panes let into it. panes: (x0, x1, f0, f1), f the
        fraction of the way from a to b. The panes go into glass_part (the canopy, hidden from the seat), the plate has
        real holes there so the crew sees out, and a dark frame stands proud around each pane."""
        (za, ya), (zb, yb) = a, b
        zm, ym = (za + zb) / 2, (ya + yb) / 2
        length = math.hypot(zb - za, yb - ya)
        rx = -math.degrees(math.atan2(yb - ya, zb - za))
        c = self.child(name, (0, ym, zm), (rx, 0, 0))
        g = glass_part.child(name + '_glass', (0, ym, zm), (rx, 0, 0))
        z0 = zm - length / 2
        holes = [(p[0], p[1], z0 + p[2] * length, z0 + p[3] * length) for p in panes]
        c.wall('y', ym - t / 2, t, x0, x1, z0, z0 + length, holes, mat, glass_part=g)
        top = ym + t / 2
        for u0, u1, v0, v1 in holes:
            c.b(u0 - fw, u1 + fw, top, top + ft, v0 - fw, v0, frame)
            c.b(u0 - fw, u1 + fw, top, top + ft, v1, v1 + fw, frame)
            c.b(u0 - fw, u0, top, top + ft, v0, v1, frame)
            c.b(u1, u1 + fw, top, top + ft, v0, v1, frame)
        return c

    def facet(self, glass_part, name, a, b, h, t, panes, mat, out, frame='dark', ft=0.012, fw=0.025):
        """Flat plate hinged on the line a -> b (3D points) and reaching across towards point h, perpendicular to the
        hinge: the angled side of a windscreen, bending it down to the cabin wall. panes: (f0, f1, g0, g1), f the
        fraction across from the hinge, g along it from a. out: a direction the plate's outer face should turn to.
        Glass goes into glass_part, the plate has real holes there, a dark frame stands proud round each pane."""
        a, b, h, out = (np.array(p, float) for p in (a, b, h, out))
        length = float(np.linalg.norm(b - a))
        v = (b - a) / length
        c = (h - a) - np.dot(h - a, v) * v
        w = float(np.linalg.norm(c))
        u = c / w
        p0, flip = a, False
        if np.dot(np.cross(v, u), out) < 0:
            p0, u, flip = a + c, -u, True
        n = np.cross(v, u)
        M = np.column_stack((u, n, v))
        ry = -math.asin(max(-1.0, min(1.0, M[2, 0])))
        rx = math.atan2(M[2, 1], M[2, 2])
        rz = math.atan2(M[1, 0], M[0, 0])
        pc = p0 + u * w / 2 + v * length / 2
        rot = (math.degrees(rx), math.degrees(ry), math.degrees(rz))
        part = self.child(name, tuple(pc), rot)
        g = glass_part.child(name + '_glass', tuple(pc), rot)
        x0, z0 = pc[0] - w / 2, pc[2] - length / 2
        holes = []
        for f0, f1, g0, g1 in panes:
            if flip:
                f0, f1 = 1 - f1, 1 - f0
            holes.append((x0 + f0 * w, x0 + f1 * w, z0 + g0 * length, z0 + g1 * length))
        part.wall('y', pc[1] - t / 2, t, x0, x0 + w, z0, z0 + length, holes, mat, glass_part=g)
        top = pc[1] + t / 2
        for u0, u1, v0, v1 in holes:
            part.b(u0 - fw, u1 + fw, top, top + ft, v0 - fw, v0, frame)
            part.b(u0 - fw, u1 + fw, top, top + ft, v1, v1 + fw, frame)
            part.b(u0 - fw, u0, top, top + ft, v0, v1, frame)
            part.b(u1, u1 + fw, top, top + ft, v0, v1, frame)
        return part

    def side_window(self, glass_part, x, out, z0, z1, y0, y1, frame='dark', ft=0.012, fw=0.025):
        """Window pane on a flat side at x, the outside towards out (+1/-1): glass flush with a frame round it."""
        a, b = sorted((x, x + out * 0.006))
        glass_part.b(a, b, y0, y1, z0, z1, 'glass')
        a, b = sorted((x, x + out * ft))
        self.b(a, b, y0 - fw, y0, z0 - fw, z1 + fw, frame)
        self.b(a, b, y1, y1 + fw, z0 - fw, z1 + fw, frame)
        self.b(a, b, y0, y1, z0 - fw, z0, frame)
        self.b(a, b, y0, y1, z1, z1 + fw, frame)
        return self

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


def bubble(part, rail, zb, zf, height, width, slices=16, layers=5, mat='bglass'):
    """Rounded canopy built from thin slices: along z from zb (back) to zf (front) each slice is an ellipse in
    cross-section, stepped into layers. height(t) and width(t) give its height above the rail and half width,
    t running 0 at the back to 1 at the front."""
    dz = (zf - zb) / slices
    for i in range(slices):
        t = (i + 0.5) / slices
        h, w = height(t), width(t)
        if h <= 0.005 or w <= 0.005:
            continue
        z0, z1 = zb + i * dz, zb + (i + 1) * dz
        n = max(2, min(layers, int(round(h / 0.06))))
        for k in range(n):
            y0, y1 = rail + h * k / n, rail + h * (k + 1) / n
            hw = w * math.sqrt(max(0.0, 1 - ((k + 0.5) / n) ** 2))
            if hw > 0.004:
                part.b(-hw, hw, y0, y1, z0, z1, mat)


def bubble_frame(part, rail, z, dz, h, w, t=0.025, layers=5, mat='dark'):
    """A canopy bow: the outline of the bubble's cross-section at z (a ring of thin boxes), slightly proud of it."""
    n = max(2, min(layers, int(round(h / 0.06))))
    h, w = h + 0.01, w + 0.01
    for k in range(n):
        y0, y1 = rail + h * k / n, rail + h * (k + 1) / n
        hw = w * math.sqrt(max(0.0, 1 - ((k + 0.5) / n) ** 2))
        hw_up = w * math.sqrt(max(0.0, 1 - ((k + 1.5) / n) ** 2)) if k + 1 < n else 0.0
        part.sym(max(hw_up, hw - t), hw, y0, y1, z - dz / 2, z + dz / 2, mat)
    hw = w * math.sqrt(max(0.0, 1 - ((n - 0.5) / n) ** 2))
    part.b(-hw, hw, rail + h - t, rail + h, z - dz / 2, z + dz / 2, mat)


def windscreen(glass, frame, rail, z0, z1, h0, w_top, w_bot, slices=8, layers=5, t=0.022):
    """Faceted windscreen in front of a bubble (the A-10's armoured one): a flat centre pane sloping from height h0
    above the rail at z0 down to the rail at z1, angled side panes either side of it, a frame post along each joint
    and a sill. Built from slices like the bubble, so its glass shades the same."""
    dz = (z1 - z0) / slices
    for i in range(slices):
        h = h0 * (1 - (i + 0.5) / slices)
        if h <= 0.01:
            continue
        n = max(2, min(layers, int(round(h / 0.06))))
        for k in range(n):
            hw = w_bot + (w_top - w_bot) * (k + 0.5) / n
            glass.b(-hw, hw, rail + h * k / n, rail + h * (k + 1) / n, z0 + i * dz, z0 + (i + 1) * dz, 'bglass')
    for sg in (-1, 1):
        x = sg * w_top
        frame.beam('ws_post_%s' % ('r' if sg > 0 else 'l'), x - t / 2, x + t / 2, (z0, rail + h0 + 0.01),
                   (z1, rail + 0.01), t, 'dark')
    frame.b(-w_bot - 0.01, w_bot + 0.01, rail - 0.01, rail + 0.025, z0, z1, 'dark')


def teardrop(peak, back, front=0.0):
    """Side line of a bubble: 1 at t = peak, falling as a quarter ellipse to back at t = 0 and to front at t = 1."""
    def f(t):
        if t <= peak:
            u = (peak - t) / peak
            return back + (1 - back) * math.sqrt(max(0.0, 1 - u * u))
        u = (t - peak) / (1 - peak)
        return front + (1 - front) * math.sqrt(max(0.0, 1 - u * u))
    return f


def disc(part, cx, y0, y1, cz, r, mat):
    """Round slab about a vertical axis (radar domes, hatches): three boxes make a 16-sided outline."""
    k = 0.41
    part.b(cx - r, cx + r, y0, y1, cz - r * k, cz + r * k, mat)
    part.b(cx - r * k, cx + r * k, y0, y1, cz - r, cz + r, mat)
    part.b(cx - r * 0.71, cx + r * 0.71, y0, y1, cz - r * 0.71, cz + r * 0.71, mat)


def crew_part(parent, name, anchor):
    """A part at human scale (seats, sticks, panels, consoles): scale_vehicle moves it with its anchor instead of
    enlarging it, so the cockpit still fits a player when the airframe around it grows."""
    c = parent.child(name, anchor)
    c.anchor = tuple(anchor)
    return c


def scale_vehicle(root, k, tex=1):
    """Enlarges a vehicle k times about its origin (airframes built at player-fit proportions, brought up to the
    size of the ground vehicles). Crew parts only move: by (k - 1) times their anchor, so whatever sat at the
    anchor ends up where the anchor goes. tex: the texture keeps tex times fewer texels per block (big airframes
    would otherwise need a texture too large to load)."""
    def rec(p, off):
        if off is None and p.anchor is not None:
            off = tuple((k - 1) * a for a in p.anchor)
        if off is None:
            p.pivot = tuple(c * k for c in p.pivot)
            for bx in p.boxes:
                bx.x0, bx.x1, bx.y0, bx.y1, bx.z0, bx.z1 = (c * k for c in (bx.x0, bx.x1, bx.y0, bx.y1, bx.z0, bx.z1))
        else:
            p.pivot = tuple(c + o for c, o in zip(p.pivot, off))
            for bx in p.boxes:
                bx.x0 += off[0]; bx.x1 += off[0]; bx.y0 += off[1]; bx.y1 += off[1]; bx.z0 += off[2]; bx.z1 += off[2]
        for c in p.children:
            rec(c, off)
    rec(root, None)
    root.tex = tex
    return root


# ------------------------------------------------------------------ materials

PAL = {
    'olive': (88, 96, 60), 'nato_green': (78, 90, 56), 'nato_brown': (92, 74, 50), 'nato_black': (36, 37, 33),
    'tan': (170, 150, 108), 'heli': (66, 72, 54), 'navy': (106, 112, 116), 'drone': (158, 162, 166),
    'ghost_light': (128, 134, 138), 'ghost_dark': (96, 102, 108), 'stealth': (84, 89, 94), 'ghost': (118, 124, 128),
    'grey': (118, 122, 118),
    'east_green': (82, 96, 58), 'east_sand': (150, 136, 94), 'east_black': (40, 41, 35),
    'peoples_green': (86, 102, 80), 'peoples_dark': (50, 64, 56), 'peoples_light': (128, 136, 110), 'peoples_blue': (78, 94, 100),
}
# aircraft paint: no mud, no dust
AIR = ('drone', 'ghost', 'stealth')
MAT = {
    'dark': (52, 54, 52), 'steel': (112, 114, 112), 'rubber': (30, 30, 30), 'track': (58, 55, 50), 'glass': (62, 86, 98), 'bglass': (62, 86, 98),
    'light': (236, 228, 190), 'redlight': (170, 30, 24), 'canvas': (150, 132, 96), 'seat': (66, 70, 48),
    'net': (80, 88, 58), 'can': (78, 86, 54), 'black': (22, 22, 22), 'brass': (178, 140, 64), 'wood': (122, 86, 52),
    'mud': (92, 76, 56), 'deck': (70, 74, 76), 'nato_bomb': (84, 92, 60), 'flame': (255, 170, 70), 'green': (40, 150, 64), 'amber': (220, 140, 40), 'chrome': (180, 184, 186), 'tip': (196, 168, 52),
    'mfd': (14, 22, 16), 'panel': (44, 46, 46), 'cockpit': (74, 78, 78), 'orange': (222, 96, 30), 'white': (214, 214, 208),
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

    def camo_fields(self, X, Y, Z):
        """The three noise fields camouflage is drawn from, as bytes (0-255): two of the size of the NATO patches and one
        with bigger blobs. The game repaints a vehicle in another pattern from these (see the camo map in bake)."""
        n = fbm(X * 0.55, Y * 0.55, Z * 0.55, self.seed, 3)
        m = fbm(X * 0.55 + 40, Y * 0.55, Z * 0.55 + 17, self.seed + 7, 3)
        k = fbm(X * 0.3 + 11, Y * 0.3, Z * 0.3 - 5, self.seed + 19, 3)
        q = lambda f: np.clip(np.round(f * 255), 0, 255)
        return q(n), q(m), q(k)

    def paint_color(self, X, Y, Z):
        if self.scheme == 'nato':
            n, m, _ = self.camo_fields(X, Y, Z)
            col = np.empty(X.shape + (3,))
            col[:] = PAL['nato_green']
            col[n > 142] = PAL['nato_brown']
            col[(m > 158) & (n <= 142)] = PAL['nato_black']
            return col
        if self.scheme == 'east':
            # Eastern Bloc: three-tone - green ground with big sand and black patches
            n, m, _ = self.camo_fields(X, Y, Z)
            col = np.empty(X.shape + (3,))
            col[:] = PAL['east_green']
            col[n > 150] = PAL['east_sand']
            col[(m > 166) & (n <= 150)] = PAL['east_black']
            return col
        if self.scheme == 'peoples':
            # People's Republic: digital - the pattern sampled on a coarse grid, so its patches are made of squares
            q = lambda a: np.floor(a * 3.0) / 3.0
            n, m, _ = self.camo_fields(q(X), q(Y), q(Z))
            col = np.empty(X.shape + (3,))
            col[:] = PAL['peoples_green']
            col[n > 140] = PAL['peoples_dark']
            col[(m > 160) & (n <= 140)] = PAL['peoples_light']
            col[(n > 175)] = PAL['peoples_blue']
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
        """Colour (h, w, 4) of one face; X/Y/Z are the design-space positions of its texels. A painted face also leaves
        its camo map texels in self.camo (the noise fields and how much of the paint shows through)."""
        self.camo = None
        alpha = np.full((h, w), 255.0)
        grain = rng.normal(0, 1, (h, w))
        if mat in ('paint', 'armor'):
            col = self.paint_color(X, Y, Z)
            A = np.ones((h, w))
            col += (grain * 3.0)[..., None]
            col += ((fbm(X * 2, Y * 2, Z * 2, self.seed + 3, 2) - 0.5) * 14)[..., None]  # blotchy fading
            if kind == 'top' and self.scheme not in AIR:
                dust = np.clip(fbm(X * 1.3, Y, Z * 1.3, self.seed + 11, 3) - 0.35, 0, 1) * 0.55
                col = col * (1 - dust[..., None]) + np.array(PAL['tan']) * dust[..., None]
                A *= 1 - dust
            if kind == 'side' and self.scheme == 'navy':
                # boats: red anti-fouling paint below the waterline, a band of green slime and streaks above it
                wl = getattr(self, 'waterline', 0.45)
                below = Y < wl
                col[below] = np.array((118, 42, 34)) + (grain[below] * 3)[..., None]
                A[below] = 0
                slime = np.clip(1 - np.abs(Y - wl - 0.04) / 0.07, 0, 1) * 0.6
                col = col * (1 - slime[..., None]) + np.array((70, 84, 52)) * slime[..., None]
                A *= 1 - slime
                streak = np.clip(fbm(X * 9 + Z * 9, Y * 0.6, Z * 9, self.seed + 23, 2) - 0.55, 0, 1) * 0.5
                col = col * (1 - streak[..., None]) + np.array((96, 80, 62)) * streak[..., None]
                A *= 1 - streak
                col += np.linspace(5, -6, h)[:, None, None]
            elif kind == 'side' and self.scheme not in AIR:
                # mud splashed up from the ground, thinning out with height
                low = np.clip((1.05 - Y) / 0.8, 0, 1)
                spl = fbm(X * 3 + Z * 3, Y * 4, Z * 2, self.seed + 5, 3)
                mud = np.clip(low * 1.2 - (1 - spl) * 0.8, 0, 0.85)
                col = col * (1 - mud[..., None]) + np.array(MAT['mud']) * mud[..., None]
                A *= 1 - mud
                col += np.linspace(5, -6, h)[:, None, None]   # light from above
            # panel seams on big faces
            if w >= 40 and h >= 20:
                for i in range(1, w // 40 + 1):
                    x = i * w // (w // 40 + 1)
                    col[:, x] *= 0.78
                    A[:, x] *= 0.78
            if mat == 'armor' and w >= 8 and h >= 8:
                for x in range(3, w - 2, 7):
                    for y in (2, h - 3):
                        col[y, x] = col[y, x] * 0.6 + 70
                        A[y, x] *= 0.6
            edge = np.zeros((h, w), bool)
            edge[0, :] = edge[-1, :] = True; edge[:, 0] = edge[:, -1] = True
            wear = edge & (rng.random((h, w)) < 0.35)
            col[wear] = col[wear] * 0.8 + np.array((120, 118, 104)) * 0.2
            col[edge & ~wear] *= 0.84
            A[wear] *= 0.8
            A[edge & ~wear] *= 0.84
            n, m, k = self.camo_fields(X, Y, Z)
            self.camo = np.stack([n, m, k, np.where(A > 0, np.maximum(1, np.round(A * 255)), 0)], -1)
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
        elif mat == 'bglass':
            # glass of a rounded canopy built from many small boxes: shaded in design space, not per face, so the
            # slices blend into one smooth bubble (a soft sky reflection on top, a bright streak across it)
            col = np.empty((h, w, 3)); col[:] = MAT['glass']
            col += (np.clip((Y - 1.4) / 0.6, 0, 1) * 26)[..., None]
            streak = np.abs(((Z - X * 0.6) % 0.9) - 0.45) < 0.06
            col[streak] += 38
            if kind == 'top':
                col += 10
            col += (grain * 1.5)[..., None]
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


# vehicles that can be repainted (land vehicles in a field paint; no aircraft, boats or crew-served weapons)
NO_CAMO = ('hmg_tripod', 'mortar', 'fpv_drone', 'defense_mg', 'defense_cram', 'defense_sam', 'defense_at', 'west_light_heli', 'west_heli')
CAMO = {}   # vid -> the paint it comes in, filled by bake


def camo_scheme(vid, painter):
    """The paint a vehicle comes in, if it can be repainted."""
    return painter.scheme if painter.scheme in ('nato', 'olive', 'tan') and vid not in NO_CAMO else None


def bake(vid, root, painter):
    """Packs every box's UV region and paints it. With a texture scale t (scale_vehicle) the regions are laid out
    in a t times larger "virtual" texture (one texel per model unit, as the boxes expect) and painted at 1/t of
    that size; the model reads the texture with texScale t."""
    t = getattr(root, 'tex', 1)
    boxes = [(p, bx) for p in root.walk() for bx in p.boxes]
    regions = []
    for p, bx in boxes:
        w, h, d = box_dims(bx)
        rw, rh = 2 * d + 2 * w, d + h
        # (whole real texels per region, so neighbouring boxes never share one)
        regions.append((-(-rw // t) * t, -(-rh // t) * t, p, bx))
    order = sorted(range(len(regions)), key=lambda i: (-regions[i][1], -regions[i][0]))
    area = sum(r[0] * r[1] for r in regions)
    width = 64 * t
    while width * width < area * 1.15 or width < max(r[0] for r in regions):
        width *= 2
    pk = Packer(width)
    uv = {}
    for i in order:
        rw, rh, p, bx = regions[i]
        uv[id(bx)] = pk.place(rw, rh)
    height = 64 * t
    while height < pk.y + pk.row:
        height *= 2
    img = np.zeros((height // t, width // t, 4))
    camo = np.zeros_like(img)
    rng = np.random.default_rng(painter.seed)
    for p, bx in boxes:
        u, v = uv[id(bx)]
        w, h, d = box_dims(bx)
        # design-space extents of this box (for noise and the mud gradient)
        x0, x1, y0, y1, z0, z1 = bx.x0, bx.x1, bx.y0, bx.y1, bx.z0, bx.z1
        def grid(a0, a1, n):
            return a0 + (np.arange(n) + 0.5) / n * (a1 - a0)
        faces = [
            ('top', u + d, v, w, d, None),
            ('bottom', u + d + w, v, w, d, None),
            ('side', u, v + d, d, h, 'x0'), ('side', u + d, v + d, w, h, 'z0'),
            ('side', u + d + w, v + d, d, h, 'x1'), ('side', u + 2 * d + w, v + d, w, h, 'z1'),
        ]
        for kind, fu, fv, fw, fh, axis in faces:
            # the face in real texels: from the texel its start falls in to the one its end falls in
            ru0, rv0 = fu // t, fv // t
            rfw, rfh = max(1, -(-(fu + fw) // t) - ru0), max(1, -(-(fv + fh) // t) - rv0)
            if kind in ('top', 'bottom'):
                gx, gz = grid(x0, x1, rfw), grid(z0, z1, rfh)
                X = np.tile(gx[::-1][None, :], (rfh, 1)); Z = np.tile(gz[:, None], (1, rfw))
                Y = np.full((rfh, rfw), y1 if kind == 'top' else y0)
            elif axis in ('x0', 'x1'):
                gz, gy = grid(z0, z1, rfw), grid(y1, y0, rfh)
                Z = np.tile(gz[None, :], (rfh, 1)); Y = np.tile(gy[:, None], (1, rfw))
                X = np.full((rfh, rfw), x0 if axis == 'x0' else x1)
            else:
                gx, gy = grid(x0, x1, rfw), grid(y1, y0, rfh)
                X = np.tile(gx[None, :], (rfh, 1)); Y = np.tile(gy[:, None], (1, rfw))
                Z = np.full((rfh, rfw), z0 if axis == 'z0' else z1)
            img[rv0:rv0 + rfh, ru0:ru0 + rfw] = painter.face(bx.mat, kind, X, Y, Z, rfw, rfh, bx, rng)
            if painter.camo is not None:
                camo[rv0:rv0 + rfh, ru0:ru0 + rfw] = painter.camo
    out = os.path.join(RES, 'textures', 'entity', 'vehicle', vid + '.png')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    Image.fromarray(img.astype(np.uint8), 'RGBA').save(out, optimize=True)
    cm = os.path.join(RES, 'textures', 'entity', 'vehicle', 'camo', vid + '.png')
    if camo_scheme(vid, painter):
        CAMO[vid] = camo_scheme(vid, painter)
        # the camo map: noise fields in RGB, in alpha how much of the paint shows (0 = not paint); the game repaints
        # the vehicle from it in another pattern (de.modernarms.client.vehicle.CamoTextures)
        os.makedirs(os.path.dirname(cm), exist_ok=True)
        Image.fromarray(camo.astype(np.uint8), 'RGBA').save(cm, optimize=True)
    elif os.path.exists(cm):
        os.remove(cm)
    return uv, width // t, height // t


def java_part(p, parent, uv, lines, var_of, counter, tex=1):
    v = f'p{counter[0]}'; counter[0] += 1
    var_of[p.name] = v
    cubes = 'CubeListBuilder.create()'
    for bx in p.boxes:
        w, h, d = box_dims(bx)
        u0, v0 = uv[id(bx)]
        mx = to_units(bx.x0) - to_units(p.pivot[0])
        my = -(to_units(bx.y1) - to_units(p.pivot[1]))
        mz = to_units(bx.z0) - to_units(p.pivot[2])
        if tex == 1:
            cubes += f'.texOffs({u0}, {v0}).addBox({mx}f, {my}f, {mz}f, {w}f, {h}f, {d}f)'
        else:
            cubes += f'.texOffs({u0}, {v0}).addBox({mx}f, {my}f, {mz}f, {w}f, {h}f, {d}f, CubeDeformation.NONE, {tex}f, {tex}f)'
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
        java_part(c, p, uv, lines, var_of, counter, tex)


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
        java_part(root, None, uv, lines, {}, [0], getattr(root, 'tex', 1))
        methods.append(f'''    public static LayerDefinition {vid}() {{
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
{chr(10).join(lines)}
        return LayerDefinition.create(mesh, {tw}, {th});
    }}
''')
    java = f'''package de.modernarms.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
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
    /** The paint each vehicle that can be repainted comes in (nato, olive, tan); see CamoTextures. */
    public static final java.util.Map<String, String> PAINT = new java.util.HashMap<>();

    static {{
{chr(10).join(f'        PAINT.put("{k}", "{v}");' for k, v in sorted(CAMO.items()))}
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
        return np.array(PAL['nato_green'] if painter.scheme == 'nato' else PAL['east_green'] if painter.scheme == 'east'
                        else PAL['peoples_green'] if painter.scheme == 'peoples' else PAL[painter.scheme], float)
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
    body.sym(0.98, 1.16, 1.5, 1.54, 0.92, 0.96, 'dark')           # mirror arms off the windscreen frame
    body.sym(1.12, 1.2, 1.4, 1.62, 0.9, 0.97, 'black')
    can = root.child('canopy')   # windscreen panes: not in the driver's way in first person
    can.b(-0.9, -0.04, 1.26, 1.72, 0.92, 0.95, 'glass')
    can.b(0.04, 0.9, 1.26, 1.72, 0.92, 0.95, 'glass')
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


def era_sides(part, x, y0, y1, z0, z1, t=0.1, step=0.5):
    """Rows of add-on armour blocks hung on both sides at |x| (outwards)."""
    z = z0
    while z + step * 0.8 <= z1 + 1e-6:
        part.sym(x, x + t, y0, y1, z, min(z1, z + step - 0.05), 'armor')
        part.sym(x + t, x + t + 0.01, y0 + 0.08, y0 + 0.12, z + 0.05, min(z1, z + step - 0.05) - 0.05, 'dark')
        z += step


def air_filters(part, name, x0, x1, y, z0, z1, exh=None):
    """Uprated power pack: extra air filter housings either side of the deck, bigger exhaust outlets."""
    part.sym(x0, x1, y, y + 0.34, z0, z1, 'paint')
    part.sym(x0 + 0.05, x1 - 0.05, y + 0.34, y + 0.38, z0 + 0.05, z1 - 0.05, 'black')
    part.sym(x0 + 0.08, x1 - 0.08, y + 0.08, y + 0.12, z1, z1 + 0.02, 'black')
    if exh:
        ex, ey, ez = exh
        part.cyl_z(name + '_exl', -ex, ey, ez, 0.09, 0.3, 'dark', n=4)
        part.cyl_z(name + '_exr', ex, ey, ez, 0.09, 0.3, 'dark', n=4)


def jerrycans(part, x, y, z, n, along='x', face=-1):
    """A rack of n jerry cans: a row along x against a face at z (face: which way they stand out), or along z
    against a side at x."""
    for i in range(n):
        if along == 'x':
            cx = x + i * 0.42
            z0, z1 = sorted((z, z + face * 0.24))
            part.b(cx - 0.18, cx + 0.18, y, y + 0.52, z0, z1, 'can')
            part.b(cx - 0.08, cx + 0.08, y + 0.52, y + 0.58, z0 + 0.06, z1 - 0.06, 'dark')
        else:
            cz = z + i * 0.42
            x0, x1 = sorted((x, x + face * 0.24))
            part.b(x0, x1, y, y + 0.52, cz - 0.18, cz + 0.18, 'can')
            part.b(x0 + 0.06, x1 - 0.06, y + 0.52, y + 0.58, cz - 0.08, cz + 0.08, 'dark')
    if along == 'x':
        z0, z1 = sorted((z + face * 0.22, z + face * 0.26))
        part.b(x - 0.22, x + (n - 1) * 0.42 + 0.22, y + 0.2, y + 0.24, z0, z1, 'dark')
    else:
        x0, x1 = sorted((x + face * 0.22, x + face * 0.26))
        part.b(x0, x1, y + 0.2, y + 0.24, z - 0.22, z + (n - 1) * 0.42 + 0.22, 'dark')


def searchlight(part, name, x, y, z):
    """Searchlight on a short post, its lens facing forward at z (the light comes from just in front)."""
    part.b(x - 0.04, x + 0.04, y - 0.2, y - 0.08, z - 0.2, z - 0.12, 'dark')
    part.cyl_z(name, x, y, z - 0.12, 0.1, 0.2, 'dark', n=4)
    part.b(x - 0.08, x + 0.08, y - 0.08, y + 0.08, z - 0.02, z, 'light')


def slat_sides(part, xo, xi, y0, y1, z0, z1, bars=5, posts=6):
    """Slat cage on both sides at |x| = xo, held off the hull (at xi) by brackets."""
    for sgn in (-1, 1):
        a, b = sorted((sgn * xo, sgn * (xo + 0.04)))
        for i in range(bars):
            y = y0 + (y1 - y0 - 0.04) * i / (bars - 1)
            part.b(a, b, y, y + 0.04, z0, z1, 'dark')
        for i in range(posts):
            z = z0 + (z1 - z0 - 0.06) * i / (posts - 1)
            part.b(a, b, y0 - 0.04, y1 + 0.02, z, z + 0.06, 'dark')
            c, d = sorted((sgn * xi, sgn * xo))
            part.b(c, d, (y0 + y1) / 2, (y0 + y1) / 2 + 0.05, z, z + 0.05, 'dark')


def bullbar(part, hw, y0, y1, z):
    """Push bar across the front at z, hw half-width."""
    part.sym(hw - 0.08, hw, y0, y1, z, z + 0.08, 'dark')
    part.b(-hw, hw, y1 - 0.07, y1, z, z + 0.08, 'dark')
    part.b(-hw, hw, (y0 + y1) / 2 - 0.03, (y0 + y1) / 2 + 0.03, z + 0.02, z + 0.08, 'dark')
    part.sym(hw * 0.35, hw * 0.35 + 0.07, y0, y1, z, z + 0.08, 'dark')
    part.sym(hw - 0.08, hw, y0, y0 + 0.08, z - 0.14, z, 'dark')


def cab_armor(part, hw, y0, y1, z0, z1, glass_y0=None, glass_y1=None, front_z=None):
    """Armoured cab: plates on both doors and the roof edge, a grille over the windscreen."""
    part.sym(hw, hw + 0.04, y0, y1, z0, z1, 'armor')
    part.sym(hw + 0.04, hw + 0.05, y0 + 0.1, y0 + 0.14, z0 + 0.1, z1 - 0.1, 'dark')
    if front_z is not None and glass_y0 is not None:
        for i in range(5):
            y = glass_y0 + (glass_y1 - glass_y0) * i / 4
            part.b(-hw + 0.05, hw - 0.05, y - 0.02, y + 0.02, front_z, front_z + 0.04, 'dark')
        part.sym(0.0, 0.04, glass_y0, glass_y1, front_z, front_z + 0.04, 'dark')


def side_tanks(part, name, x, y, z, r, length):
    """Fuel tanks along both sides (helicopter sponson cells, drop tanks)."""
    for sg in (-1, 1):
        nm = name + ('_l' if sg < 0 else '_r')
        part.cyl_z(nm, sg * x, y, z, r, length, 'paint', n=4)
        part.b(sg * x - 0.05, sg * x + 0.05, y + r - 0.02, y + r + 0.04, z - 0.15, z - 0.05, 'dark')
        part.b(sg * x - r * 0.5, sg * x + r * 0.5, y - 0.02, y + 0.02, z - length / 2 - 0.02, z - length / 2 + 0.02, 'dark')


def sight_ball(part, name, x, y, z, r=0.16):
    """Thermal camera ball under the nose."""
    part.b(x - 0.04, x + 0.04, y + r * 0.6, y + r + 0.1, z - 0.04, z + 0.04, 'dark')
    disc(part, x, y - r * 0.7, y - r * 0.3, z, r * 0.7, 'paint')
    disc(part, x, y - r * 0.3, y + r * 0.3, z, r, 'paint')
    disc(part, x, y + r * 0.3, y + r * 0.7, z, r * 0.7, 'paint')
    part.b(x - r * 0.45, x + r * 0.45, y - r * 0.25, y + r * 0.25, z + r - 0.02, z + r + 0.01, 'glass')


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
    body.wedge(-1.06, 1.06, (2.3, 1.3), (3.3, 1.04), 1.04, 'armor')         # closed sides under the glacis
    body.wedge(-1.04, 1.04, (2.55, 0.3), (3.28, 1.06), 1.06, 'paint', above=True)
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
    tur.b(0.4, 0.8, 2.04, 2.17, 0.4, 0.85, 'paint')                  # gunner primary sight (low, so the commander sees over it)
    tur.b(0.44, 0.76, 2.07, 2.15, 0.85, 0.87, 'glass')
    tur.b(0.44, 0.76, 2.17, 2.21, 0.38, 0.87, 'dark')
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
    body.wedge(-1.5, 1.5, (1.75, 1.54), (2.95, 0.98), 0.98, 'armor', n=10)
    body.wedge(-0.96, 0.96, (2.45, 0.28), (2.95, 1.0), 1.0, 'paint', above=True)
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


def leopard2():
    """Leopard 2A7: long hull with seven road wheels, thick front skirts, arrowhead wedge armour on the turret front,
    commander's panoramic sight on its post, 120 mm L/55 gun."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.1, 1.64, [-2.55, -1.8, -1.05, -0.3, 0.45, 1.2, 1.95], 0.3, 0.32,
                 drive=(-3.25, 0.66, 0.3), idler=(2.85, 0.62, 0.27), rear_drive=True)
    body.b(-1.1, 1.1, 0.28, 1.08, -3.35, 2.6, 'paint')
    body.b(-1.72, 1.72, 1.06, 1.38, -3.5, 2.5, 'armor')
    # long, shallow upper glacis; steep lower plate
    body.beam('glacis_u', -1.12, 1.12, (2.5, 1.36), (3.45, 1.08), 0.1, 'armor')
    body.beam('glacis_l', -1.1, 1.1, (3.43, 1.1), (2.65, 0.3), 0.1, 'armor')
    body.wedge(-1.1, 1.1, (2.5, 1.36), (3.45, 1.08), 1.06, 'armor')
    body.wedge(-1.08, 1.08, (2.65, 0.3), (3.43, 1.1), 1.08, 'paint', above=True)
    body.b(-1.1, 1.1, 0.3, 1.08, 2.6, 3.0, 'paint')
    body.sym(1.12, 1.72, 1.04, 1.1, 2.5, 3.35, 'paint')               # front mudguards
    body.sym(1.12, 1.72, 1.04, 1.1, -3.62, -3.5, 'paint')
    # skirts: heavy armoured front section with a toothed lower edge, light rubber-edged rear section
    body.sym(1.72, 1.86, 0.44, 1.12, 0.55, 2.95, 'armor')
    for k in range(6):
        z = 0.62 + k * 0.38
        body.sym(1.73, 1.85, 0.36, 0.44, z, z + 0.24, 'armor')
    for z in (1.35, 2.15):
        body.sym(1.86, 1.87, 0.48, 1.08, z - 0.02, z + 0.02, 'dark')
    body.sym(1.72, 1.78, 0.5, 1.1, -3.4, 0.55, 'armor')
    body.sym(1.72, 1.79, 0.42, 0.5, -3.4, 0.55, 'rubber')
    for z in (-2.45, -1.45, -0.45):
        body.sym(1.78, 1.79, 0.52, 1.06, z - 0.02, z + 0.02, 'dark')
    # front: driver hatch on the right with periscopes, headlight clusters, tow eyes
    body.b(0.15, 0.8, 1.38, 1.44, 1.85, 2.4, 'paint')
    body.b(0.2, 0.75, 1.38, 1.46, 2.38, 2.44, 'dark')
    for k in range(3):
        x = 0.22 + k * 0.19
        body.b(x, x + 0.14, 1.4, 1.46, 2.44, 2.46, 'glass')
    body.sym(1.25, 1.6, 1.1, 1.3, 2.45, 2.6, 'dark')
    body.sym(1.3, 1.42, 1.14, 1.26, 2.6, 2.62, 'light')
    body.sym(1.46, 1.56, 1.14, 1.26, 2.6, 2.62, 'redlight')
    body.sym(0.55, 0.7, 0.3, 0.46, 2.95, 3.12, 'dark')
    # engine deck: two large grille fields, centre walkway, rear grille and the auxiliary power unit on the left
    body.b(-1.3, 1.3, 1.38, 1.46, -3.45, -1.75, 'paint')
    for i in range(8):
        z = -3.32 + i * 0.19
        body.b(-1.12, -0.18, 1.46, 1.48, z, z + 0.1, 'black')
        body.b(0.18, 1.12, 1.46, 1.48, z, z + 0.1, 'black')
    body.b(-0.1, 0.1, 1.46, 1.5, -3.4, -1.8, 'dark')
    body.b(-1.25, 1.25, 0.65, 1.34, -3.55, -3.5, 'dark')
    for i in range(6):
        y = 0.72 + i * 0.1
        body.b(-1.15, 1.15, y, y + 0.04, -3.57, -3.55, 'black')
    body.sym(1.3, 1.6, 1.12, 1.26, -3.56, -3.5, 'redlight')
    body.sym(0.5, 0.66, 0.4, 0.56, -3.55, -3.35, 'dark')
    body.b(-1.66, -1.3, 1.38, 1.58, -3.4, -2.6, 'dark')              # APU box
    body.b(-1.6, -1.36, 1.58, 1.6, -3.3, -2.7, 'black')
    body.b(1.3, 1.66, 1.38, 1.56, -3.4, -2.75, 'can')
    body.b(-1.7, -1.64, 1.14, 1.18, -2.3, 1.8, 'dark')                # tow cable
    body.sym(1.52, 1.58, 1.38, 1.4, -1.7, 2.1, 'dark')
    # turret: flat vertical sides, long full-width bustle, stowage boxes on the sides
    tc = (0, 1.38, -0.35)
    tur = root.child('turret', tc)
    tur.b(-1.2, 1.2, 1.38, 2.08, -2.95, 0.95, 'armor')
    tur.b(-1.16, 1.16, 2.08, 2.12, -2.9, 0.9, 'paint')
    tur.sym(1.2, 1.44, 1.44, 1.98, -2.75, -0.95, 'paint')           # side stowage boxes
    tur.sym(1.44, 1.45, 1.5, 1.92, -2.7, -1.0, 'dark')
    for z in (-2.15, -1.55):
        tur.sym(1.44, 1.46, 1.46, 1.96, z - 0.02, z + 0.02, 'dark')
    tur.b(-1.0, 1.0, 1.5, 2.0, -3.0, -2.95, 'dark')                   # rear stowage rack
    tur.b(-0.95, 0.95, 1.56, 1.9, -3.05, -3.0, 'canvas')
    # arrowhead wedge modules either side of the mantlet: they lean back and point forward
    for sgn, nm in ((-1, 'l'), (1, 'r')):
        n = 8
        for i in range(n):
            f0, f1 = i / n, (i + 1) / n
            z0, z1 = 0.95 + 1.25 * f0, 0.95 + 1.25 * f1
            xo = 1.2 - 0.72 * f1
            top = 2.08 - 0.42 * f1
            x0, x1 = sorted((sgn * 0.46, sgn * xo))
            tur.b(x0, x1, 1.42, top, z0, z1, 'armor')
        tur.yplate(f'wedge_{nm}', (sgn * 1.2, 0.95), (sgn * 0.48, 2.2), 1.42, 1.66, -sgn * 0.06, 'armor')
    tur.b(-0.46, 0.46, 1.4, 1.52, 0.95, 1.95, 'armor')               # chin under the mantlet
    # roof: gunner's sight box on the right, commander's panoramic sight on its post behind, hatches
    tur.b(0.42, 0.9, 2.08, 2.3, 0.25, 0.9, 'armor')
    tur.b(0.48, 0.84, 2.12, 2.26, 0.9, 0.92, 'glass')
    tur.b(0.46, 0.86, 2.3, 2.33, 0.3, 0.85, 'dark')
    tur.b(0.5, 0.7, 2.12, 2.55, -0.55, -0.35, 'dark')                # PERI post
    tur.b(0.4, 0.8, 2.55, 2.85, -0.65, -0.25, 'paint')               # PERI head
    tur.b(0.45, 0.75, 2.6, 2.78, -0.25, -0.23, 'glass')
    tur.b(0.42, 0.78, 2.85, 2.88, -0.6, -0.3, 'dark')
    tur.b(0.3, 0.9, 2.12, 2.2, -1.5, -0.9, 'paint')                  # commander hatch
    tur.b(0.36, 0.84, 2.2, 2.22, -1.45, -0.95, 'dark')
    tur.b(-0.9, -0.3, 2.12, 2.18, -1.3, -0.7, 'paint')               # loader hatch
    tur.b(-0.85, -0.35, 2.18, 2.2, -1.2, -1.15, 'dark')
    tur.b(-0.2, 0.2, 2.12, 2.2, -2.6, -2.2, 'dark')                  # crosswind sensor base
    tur.b(-0.03, 0.03, 2.2, 2.55, -2.43, -2.37, 'dark')
    tur.b(-1.0, -0.94, 2.12, 3.15, -2.75, -2.69, 'dark')             # antennas
    tur.b(0.94, 1.0, 2.12, 2.95, -2.75, -2.69, 'dark')
    tur.b(-0.95, -0.5, 2.12, 2.3, -2.85, -2.2, 'can')                # air conditioner on the bustle
    tur.b(-0.9, -0.55, 2.3, 2.32, -2.8, -2.25, 'black')
    # mantlet and the long L/55 gun with thermal sleeve, evacuator and muzzle sensor
    gp = (0, 1.74, 1.7)
    gun = tur.child('gun', gp)
    gun.b(-0.42, 0.42, 1.48, 2.02, 1.5, 2.15, 'armor')
    gun.b(-0.32, 0.32, 1.52, 1.98, 2.15, 2.22, 'dark')
    gun.b(-0.36, -0.26, 1.6, 1.7, 2.15, 2.25, 'black')                # coax port (left)
    rec = gun.child('recoil', gp)
    rec.cyl_z('barrel', 0, 1.74, 3.9, 0.085, 3.4, 'dark', n=4)
    rec.cyl_z('sleeve1', 0, 1.74, 2.75, 0.115, 1.0, 'paint', n=4)
    rec.cyl_z('evacuator', 0, 1.74, 3.6, 0.14, 0.5, 'paint', n=4)
    rec.cyl_z('sleeve2', 0, 1.74, 4.5, 0.105, 1.2, 'paint', n=4)
    rec.b(-0.05, 0.05, 1.84, 1.9, 5.4, 5.54, 'dark')
    rec.cyl_z('muzzle', 0, 1.74, 5.57, 0.1, 0.06, 'black', n=4)
    # ---- upgrades: FLW 200 remote weapon station, smoke dischargers on the turret sides, camo net
    rws = tur.child('upg_rws')
    rws.b(-0.85, -0.35, 2.12, 2.24, -0.6, -0.1, 'dark')
    rws.b(-0.66, -0.54, 2.24, 2.42, -0.4, -0.3, 'dark')
    rp = rws.child('pitch_rws', (-0.6, 2.5, -0.35))
    rp.b(-0.82, -0.38, 2.4, 2.62, -0.65, -0.05, 'paint')
    rp.b(-0.82, -0.66, 2.4, 2.64, -0.05, 0.15, 'dark')
    rp.b(-0.8, -0.68, 2.46, 2.58, 0.15, 0.17, 'glass')
    rp.b(-0.38, -0.18, 2.38, 2.58, -0.6, -0.25, 'can')
    rp.cyl_z('rws_barrel', -0.54, 2.52, 0.45, 0.035, 1.1, 'dark', n=2)
    rp.cyl_z('rws_jacket', -0.54, 2.52, 0.05, 0.06, 0.3, 'dark', n=4)
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, -1.28, 2.02, -0.75, -1, 'smk_l')
    smoke_dischargers(smoke, 1.28, 2.02, -0.75, 1, 'smk_r')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.65, 1.65, 1.48, -3.5, -1.8, 21, drape=0.3)
    camo_net(camo, 'camo_front', -1.65, 1.65, 1.38, 1.5, 2.5, 22, drape=0.25)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -1.25, 1.25, 2.12, -2.9, 0.6, 23, drape=0.45)
    era = root.child('upg_era')                                      # add-on armour packs on the rear skirts
    era_sides(era, 1.79, 0.52, 1.08, -3.35, 0.5, t=0.12, step=0.55)
    eng = root.child('upg_engine')
    air_filters(eng, 'pp', 1.32, 1.7, 1.38, -3.3, -2.5, exh=(0.7, 1.0, -3.68))
    return root, Painter('leopard2', 'nato')


def puma():
    """Schützenpanzer Puma: wide, flat-sided hull with heavy side armour modules down over the tracks, front engine,
    rear ramp, low unmanned turret with a 30 mm cannon and the twin missile launcher on its left side."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 1.0, 1.48, [-2.2, -1.4, -0.6, 0.2, 1.0, 1.8], 0.28, 0.3,
                 drive=(2.6, 0.62, 0.28), idler=(-2.75, 0.55, 0.26), rear_drive=False)
    body.b(-1.0, 1.0, 0.28, 1.05, -3.0, 2.35, 'paint')
    body.b(-1.56, 1.56, 1.02, 1.82, -3.05, 1.9, 'armor')
    # sharp nose: long sloped upper plate and a short lower plate
    body.beam('glacis_u', -1.56, 1.56, (1.9, 1.8), (3.1, 1.1), 0.1, 'armor')
    body.beam('glacis_l', -1.0, 1.0, (3.08, 1.12), (2.55, 0.3), 0.1, 'armor')
    body.wedge(-1.54, 1.54, (1.9, 1.8), (3.1, 1.1), 1.02, 'armor', n=10)
    body.wedge(-0.98, 0.98, (2.55, 0.3), (3.08, 1.12), 1.1, 'paint', above=True)
    body.b(-1.0, 1.0, 0.3, 1.05, 2.35, 2.75, 'paint')
    body.sym(1.0, 1.56, 1.0, 1.06, 1.9, 3.05, 'paint')
    # side armour modules: flat slabs from the roof edge down over the upper track run, bolted in sections
    body.sym(1.56, 1.72, 0.46, 1.8, -3.0, 2.3, 'armor')
    body.beam('side_nose_l', -1.72, -1.56, (2.3, 1.8), (2.75, 1.0), 0.12, 'armor')
    body.beam('side_nose_r', 1.56, 1.72, (2.3, 1.8), (2.75, 1.0), 0.12, 'armor')
    body.wedge(-1.72, -1.56, (2.3, 1.8), (2.75, 1.0), 0.46, 'armor')
    body.wedge(1.56, 1.72, (2.3, 1.8), (2.75, 1.0), 0.46, 'armor')
    for z in (-2.0, -0.9, 0.2, 1.3):
        body.sym(1.72, 1.74, 0.5, 1.76, z - 0.02, z + 0.02, 'dark')
    for z in (-2.55, -1.45, -0.35, 0.75, 1.85):
        for y in (0.65, 1.6):
            body.sym(1.72, 1.75, y, y + 0.06, z - 0.03, z + 0.03, 'dark')   # bolt heads
    body.sym(1.72, 1.78, 1.25, 1.3, -2.9, 2.2, 'dark')               # grab rail
    # roof: engine grilles front right, driver hatch front left with periscopes, troop hatches at the back
    for i in range(6):
        z = 0.8 + i * 0.16
        body.b(0.25, 1.35, 1.82, 1.84, z, z + 0.08, 'black')
    body.b(-1.3, -0.55, 1.82, 1.88, 1.0, 1.7, 'paint')
    for k in range(3):
        x = -1.25 + k * 0.24
        body.b(x, x + 0.18, 1.84, 1.9, 1.7, 1.72, 'glass')
    body.b(-0.9, -0.1, 1.82, 1.86, -2.75, -1.6, 'paint')
    body.b(0.1, 0.9, 1.82, 1.86, -2.75, -1.6, 'paint')
    body.sym(1.38, 1.52, 1.82, 1.98, -2.9, 1.5, 'dark')              # roof edge stowage rails
    body.b(1.0, 1.5, 1.82, 2.0, -2.95, -2.3, 'can')
    body.b(-1.5, -1.1, 1.82, 1.98, -0.9, 0.2, 'canvas')
    # front lights, tow eyes
    body.sym(1.15, 1.45, 1.4, 1.55, 2.62, 2.7, 'dark')
    body.sym(1.2, 1.32, 1.43, 1.52, 2.7, 2.72, 'light')
    body.sym(0.5, 0.64, 0.3, 0.45, 2.75, 2.92, 'dark')
    # rear: big ramp with a door in it, lights, stowage
    body.b(-1.0, 1.0, 0.32, 1.72, -3.1, -3.05, 'paint')
    body.b(-0.94, 0.94, 0.36, 1.68, -3.12, -3.1, 'armor')
    body.b(-0.35, 0.35, 0.5, 1.55, -3.13, -3.12, 'dark')
    body.b(-0.1, 0.1, 1.2, 1.35, -3.14, -3.13, 'glass')
    body.sym(1.05, 1.5, 1.2, 1.7, -3.15, -3.05, 'can')
    body.sym(1.1, 1.35, 1.0, 1.1, -3.12, -3.1, 'redlight')
    # turret: low, flat, unmanned; gunner and commander sights on the roof
    tc = (0, 1.82, 0.1)
    tur = root.child('turret', tc)
    tur.b(-0.95, 0.95, 1.82, 2.2, -1.05, 0.55, 'armor')
    tur.b(-0.92, 0.92, 2.2, 2.23, -1.0, 0.5, 'paint')
    tur.beam('tur_front', -0.95, 0.95, (0.55, 2.2), (0.95, 1.86), 0.1, 'armor')
    tur.wedge(-0.93, 0.93, (0.55, 2.2), (0.95, 1.86), 1.82, 'armor', n=6)
    tur.b(-0.85, 0.85, 1.86, 2.16, -1.3, -1.05, 'armor')
    tur.b(0.45, 0.8, 2.23, 2.45, 0.05, 0.4, 'paint')                 # gunner sight
    tur.b(0.48, 0.77, 2.27, 2.41, 0.4, 0.42, 'glass')
    tur.b(-0.15, 0.05, 2.23, 2.55, -0.85, -0.65, 'dark')             # commander sight post
    tur.b(-0.3, 0.2, 2.55, 2.78, -0.95, -0.55, 'paint')
    tur.b(-0.25, 0.15, 2.6, 2.74, -0.55, -0.53, 'glass')
    tur.b(0.8, 0.85, 2.2, 3.0, -1.25, -1.2, 'dark')
    # 30 mm cannon in its armoured cradle, coax to the right
    gp = (0, 2.0, 0.85)
    gun = tur.child('gun', gp)
    gun.b(-0.22, 0.22, 1.86, 2.14, 0.7, 1.25, 'armor')
    gun.b(0.22, 0.34, 1.92, 2.04, 0.9, 1.25, 'dark')
    gun.b(0.25, 0.31, 1.95, 2.01, 1.25, 1.35, 'black')
    rec = gun.child('recoil', gp)
    rec.cyl_z('ac_barrel', 0, 2.0, 2.4, 0.055, 2.3, 'dark', n=4)
    rec.cyl_z('ac_jacket', 0, 2.0, 1.45, 0.085, 0.45, 'dark', n=4)
    rec.b(-0.08, 0.08, 1.92, 2.08, 3.5, 3.62, 'dark')
    rec.b(-0.09, 0.09, 1.96, 2.04, 3.53, 3.6, 'black')
    # ---- upgrades: twin missile launcher, smoke dischargers, camo net
    atgm = tur.child('upg_atgm')
    atgm.b(-1.05, -0.95, 1.9, 2.05, -0.6, -0.3, 'dark')
    ap = atgm.child('pitch_atgm', (-1.18, 2.05, -0.3))
    ap.b(-1.4, -0.96, 1.86, 2.26, -0.9, 0.45, 'paint')
    ap.b(-1.38, -0.98, 2.05, 2.07, -0.9, 0.45, 'dark')
    for x in (-1.36, -1.17):
        for y in (1.89, 2.09):
            ap.b(x, x + 0.15, y, y + 0.14, 0.45, 0.47, 'dark')
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, 0.88, 2.23, -0.4, 1, 'smk_r')
    smoke_dischargers(smoke, -0.75, 2.23, -1.0, -1, 'smk_l')
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.6, 1.6, 1.88, -3.05, -1.25, 31, drape=0.4)
    camo_net(camo, 'camo_front', -1.6, 1.6, 1.84, 0.9, 1.9, 32, drape=0.35)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -1.0, 1.0, 2.23, -1.3, 0.5, 33, drape=0.3)
    slat = root.child('upg_slat')
    slat_sides(slat, 1.86, 1.78, 0.55, 1.72, -2.9, 2.2)
    lamp = tur.child('upg_light')
    searchlight(lamp, 'lamp_body', 0.72, 2.45, 0.52)
    return root, Painter('puma', 'nato')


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
    body.sym(0.42, 0.6, 0.75, 1.15, -3.7, 3.62, 'dark')
    body.b(-0.82, 0.82, 0.48, 0.62, 2.52, 2.68, 'dark')               # front axle
    body.sym(0.42, 0.6, 0.62, 0.75, 2.2, 3.0, 'dark')                 # its leaf springs under the frame
    for z in (-3.3, -1.95, -0.6, 0.8, 2.1, 3.3):
        body.b(-0.6, 0.6, 0.8, 0.95, z, z + 0.12, 'dark')            # cross members
    body.b(-1.2, 1.2, 1.15, 1.3, -3.75, 1.85, 'paint')               # deck
    body.sym(1.18, 1.22, 1.0, 1.3, -3.75, 1.85, 'paint')             # deck edge
    body.sym(0.75, 1.24, 1.12, 1.15, -3.25, -0.65, 'dark')           # rear mudguards
    # cab (cab-over-engine)
    # (hollow, with the split windscreen and the door windows cut in: you sit inside)
    door_win = [(2.95, 3.5, 2.2, 2.58), (2.3, 2.7, 2.2, 2.58)]
    body.shell(-1.2, 1.2, 1.15, 2.65, 2.0, 3.72, 0.06, 'paint',
               {'front': [(-1.08, -0.04, 2.2, 2.6), (0.04, 1.08, 2.2, 2.6)], 'right': door_win, 'left': door_win},
               glass_part=root.child('canopy'))
    body.b(-1.22, 1.22, 2.65, 2.76, 1.98, 3.74, 'paint')             # roof
    body.b(0.25, 0.8, 2.76, 2.8, 2.45, 2.95, 'dark')                 # roof hatch
    # inside: dashboard, steering wheel, seat backs
    body.b(-1.14, 1.14, 1.85, 2.16, 3.42, 3.66, 'dark')
    body.b(-0.72, -0.38, 1.98, 2.24, 3.3, 3.34, 'black')
    body.b(-0.6, -0.5, 1.95, 2.05, 3.34, 3.42, 'black')
    for x in (-0.55, 0.55):
        body.b(x - 0.26, x + 0.26, 1.35, 2.25, 2.4, 2.5, 'dark')
        body.b(x - 0.26, x + 0.26, 1.2, 1.35, 2.4, 2.9, 'seat')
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


def supply_truck():
    """6x6 cargo truck carrying ammunition and fuel for the vehicles around it: the cab of the rocket truck with a
    ring-mounted MG over the co-driver's hatch, and a drop-side bed loaded with ammo boxes, jerry cans and a tarp."""
    root = Part('root')
    body = root.child('body')
    # frame
    body.sym(0.42, 0.6, 0.75, 1.15, -3.7, 3.62, 'dark')
    body.b(-0.82, 0.82, 0.48, 0.62, 2.52, 2.68, 'dark')               # front axle
    body.sym(0.42, 0.6, 0.62, 0.75, 2.2, 3.0, 'dark')                 # its leaf springs under the frame
    for z in (-3.3, -1.95, -0.6, 0.8, 2.1, 3.3):
        body.b(-0.6, 0.6, 0.8, 0.95, z, z + 0.12, 'dark')
    body.sym(0.75, 1.24, 1.12, 1.15, -3.25, -0.65, 'dark')           # rear mudguards
    # cab (hollow, windows cut in); a hatch in the roof on the co-driver's side for the gunner
    door_win = [(2.95, 3.5, 2.2, 2.58), (2.3, 2.7, 2.2, 2.58)]
    body.shell(-1.2, 1.2, 1.15, 2.65, 2.0, 3.72, 0.06, 'paint',
               {'front': [(-1.08, -0.04, 2.2, 2.6), (0.04, 1.08, 2.2, 2.6)], 'right': door_win, 'left': door_win},
               glass_part=root.child('canopy'))
    body.b(-1.22, 0.15, 2.65, 2.76, 1.98, 3.74, 'paint')             # roof, left of the hatch
    body.b(0.15, 1.22, 2.65, 2.76, 3.2, 3.74, 'paint')               # in front of it
    body.b(0.15, 1.22, 2.65, 2.76, 1.98, 2.2, 'paint')               # behind it
    body.b(0.85, 1.22, 2.65, 2.76, 2.2, 3.2, 'paint')                # beside it
    body.b(0.15, 0.85, 2.76, 2.8, 3.18, 3.22, 'dark')                # hatch rim
    body.b(0.15, 0.85, 2.76, 2.8, 2.18, 2.22, 'dark')
    body.b(0.15, 0.85, 2.76, 3.0, 1.96, 2.04, 'paint')               # hatch lid, folded back
    # inside: dashboard, steering wheel, seat backs
    body.b(-1.14, 1.14, 1.85, 2.16, 3.42, 3.66, 'dark')
    body.b(-0.72, -0.38, 1.98, 2.24, 3.3, 3.34, 'black')
    body.b(-0.6, -0.5, 1.95, 2.05, 3.34, 3.42, 'black')
    body.b(-0.81, -0.29, 1.35, 2.25, 2.4, 2.5, 'dark')
    body.b(0.24, 0.76, 1.35, 1.8, 2.4, 2.5, 'dark')                  # (the gunner stands on the co-driver's seat)
    body.b(-0.81, -0.29, 1.2, 1.35, 2.4, 2.9, 'seat')
    body.b(0.24, 0.76, 1.2, 1.35, 2.4, 2.9, 'seat')
    body.sym(1.2, 1.24, 1.2, 2.62, 2.85, 2.9, 'dark')                # door seams
    body.sym(1.2, 1.24, 1.75, 1.8, 3.1, 3.4, 'dark')                 # handles
    body.sym(1.22, 1.3, 2.2, 2.25, 3.42, 3.46, 'dark')               # mirrors
    body.sym(1.28, 1.34, 1.95, 2.45, 3.4, 3.47, 'dark')
    body.sym(0.95, 1.22, 0.86, 0.92, 2.95, 3.45, 'dark')             # step
    # front: grille, lights, bumper
    body.b(-0.7, 0.7, 1.25, 1.95, 3.72, 3.75, 'dark')
    for i in range(6):
        y = 1.32 + i * 0.11
        body.b(-0.66, 0.66, y, y + 0.05, 3.75, 3.77, 'black')
    body.sym(0.82, 1.08, 1.3, 1.5, 3.72, 3.77, 'light')
    body.sym(0.86, 1.04, 1.55, 1.61, 3.72, 3.76, 'amber')
    body.b(-1.25, 1.25, 0.78, 1.02, 3.6, 3.92, 'dark')
    body.sym(0.55, 0.68, 0.84, 0.96, 3.92, 4.06, 'dark')
    # exhaust stack behind the cab
    body.b(1.0, 1.12, 1.3, 3.0, 1.84, 1.96, 'dark')
    body.b(0.98, 1.14, 3.0, 3.06, 1.82, 1.98, 'black')
    # fuel tank and tool box between the axles
    body.cyl_z('fueltank', -1.0, 0.85, 0.55, 0.28, 2.2, 'dark', n=4)
    body.b(0.86, 1.22, 0.55, 1.12, -0.6, 1.75, 'paint')
    for z in (-0.4, 1.45):
        body.b(0.6, 0.86, 0.95, 1.05, z, z + 0.1, 'dark')            # brackets to the frame
    body.b(1.22, 1.24, 0.65, 1.05, -0.5, 1.65, 'dark')
    # cargo bed: floor, drop sides with stakes, headboard, tailgate
    body.b(-1.2, 1.2, 1.15, 1.3, -3.75, 1.85, 'paint')
    body.sym(1.14, 1.22, 1.3, 1.85, -3.75, 1.85, 'paint')
    for z in (-3.6, -2.2, -0.8, 0.6, 1.7):
        body.sym(1.2, 1.25, 1.15, 1.9, z, z + 0.1, 'dark')
    body.b(-1.2, 1.2, 1.3, 2.3, 1.82, 1.9, 'paint')                  # headboard
    body.b(-1.2, 1.2, 1.3, 1.85, -3.78, -3.7, 'paint')               # tailgate
    body.sym(0.82, 1.05, 0.92, 1.04, -3.86, -3.82, 'redlight')
    body.b(-1.2, 1.2, 0.8, 1.0, -3.84, -3.7, 'dark')
    # load: ammunition boxes in stacks, wooden crates on top, strapped down
    for z0 in (0.3, -0.7):
        for x0 in (-1.05, -0.35, 0.35):
            body.b(x0, x0 + 0.66, 1.3, 1.82, z0, z0 + 0.9, 'can')
            body.b(x0 + 0.02, x0 + 0.64, 1.82, 1.86, z0 + 0.04, z0 + 0.86, 'dark')     # lid
            body.b(x0 + 0.27, x0 + 0.39, 1.5, 1.62, z0 - 0.01, z0, 'steel')          # latch
        body.b(-1.06, 1.02, 1.3, 1.88, z0 + 0.4, z0 + 0.48, 'black')                  # strap
    for x0 in (-1.05, -0.3):
        body.b(x0, x0 + 0.7, 1.86, 2.36, 0.32, 1.18, 'wood')
        body.b(x0 - 0.01, x0 + 0.71, 2.0, 2.06, 0.31, 1.19, 'dark')                 # bands
        body.b(x0 - 0.01, x0 + 0.71, 2.18, 2.24, 0.31, 1.19, 'dark')
    # jerry cans and drums at the back
    for i in range(6):
        x = -1.05 + i * 0.36
        body.b(x, x + 0.3, 1.3, 1.82, -1.7, -1.32, 'can')
        body.b(x + 0.08, x + 0.22, 1.82, 1.88, -1.6, -1.42, 'dark')
    for x in (-0.7, 0.0, 0.7):
        body.b(x - 0.3, x + 0.3, 1.3, 2.05, -3.0, -2.4, 'dark')          # fuel drums (octagonal from above)
        body.b(x - 0.22, x + 0.22, 1.3, 2.05, -3.08, -2.32, 'dark')
        body.b(x - 0.32, x + 0.32, 1.6, 1.66, -3.02, -2.38, 'black')      # rolling hoops
        body.b(x - 0.06, x + 0.06, 2.05, 2.08, -2.76, -2.64, 'steel')     # bung
    # tarp rolled up behind the headboard, and its bows
    body.b(-1.2, 1.2, 2.3, 2.52, 1.55, 1.82, 'canvas')
    for z in (-3.55, -1.95, -0.25):
        body.sym(1.14, 1.2, 1.85, 2.6, z, z + 0.06, 'dark')
        body.b(-1.2, 1.2, 2.6, 2.66, z, z + 0.06, 'dark')
    # wheels: 6x6, the front pair steers
    for name, x, z in (('wheel_fl', -1.0, 2.6), ('wheel_fr', 1.0, 2.6), ('wheel_ml', -1.0, -1.35), ('wheel_mr', 1.0, -1.35),
                       ('wheel_rl', -1.0, -2.55), ('wheel_rr', 1.0, -2.55)):
        wh = root.child(name, (x, 0.55, z))
        wh.cyl_x(name + '_tyre', x, 0.55, z, 0.55, 0.42, 'tire', n=6)
        sg = 1 if x > 0 else -1
        wh.cyl_x(name + '_hub', x + sg * 0.03, 0.55, z, 0.28, 0.4, 'paint', n=4)
        wh.cyl_x(name + '_cap', x + sg * 0.05, 0.55, z, 0.1, 0.4, 'dark', n=2)
    # ring mount over the hatch; the MG cradle pitches
    tur = root.child('turret', (0.5, 2.8, 2.7))
    tur.b(0.12, 0.88, 2.76, 2.88, 2.32, 3.08, 'dark')                # ring, on the roof
    tur.b(0.22, 0.78, 2.88, 2.9, 2.42, 2.98, 'black')
    tur.b(0.46, 0.54, 2.88, 3.15, 2.62, 2.78, 'dark')                # pintle
    gun = tur.child('gun', (0.5, 3.15, 2.7))
    mg = gun.child('alt_mg')
    mg.b(0.4, 0.6, 3.07, 3.31, 2.32, 3.02, 'dark')                   # receiver
    mg.b(0.42, 0.58, 3.31, 3.35, 2.44, 2.94, 'dark')
    mg.b(0.38, 0.4, 3.11, 3.27, 2.54, 2.84, 'steel')
    mg.b(0.6, 0.8, 3.01, 3.25, 2.54, 2.79, 'can')                    # ammo can
    mg.b(0.38, 0.62, 3.13, 3.25, 2.2, 2.32, 'dark')                  # spade grips
    mg.cyl_z('mg_jacket', 0.5, 3.19, 3.22, 0.07, 0.4, 'dark', n=4)
    mg.cyl_z('mg_barrel', 0.5, 3.19, 3.64, 0.035, 1.24, 'dark', n=2)
    mg.b(0.45, 0.55, 3.16, 3.22, 4.26, 4.34, 'black')
    # ---- upgrades: armoured cab, jerry cans on the tailgate, camo net over the load, roof searchlight, push bar
    arm = root.child('upg_armor')
    cab_armor(arm, 1.2, 1.22, 2.14, 2.05, 3.66, glass_y0=2.2, glass_y1=2.6, front_z=3.72)
    cans = root.child('upg_fuel')
    jerrycans(cans, -0.84, 1.3, -3.78, 5, 'x', -1)
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_bed', -1.2, 1.2, 2.1, -3.6, 1.5, 31, drape=0.5)
    camo_net(camo, 'camo_cab', -1.2, -0.05, 2.78, 2.1, 3.6, 32, drape=0.3)
    lamp = root.child('upg_light')
    searchlight(lamp, 'lamp_body', -0.85, 2.98, 3.6)
    bar = root.child('upg_bullbar')
    bullbar(bar, 1.1, 0.9, 1.95, 3.94)
    split_long(root, 1.3)
    return root, Painter('supply_truck', 'olive')


def missile_truck():
    """8x8 heavy launcher truck: a wide cab-over cab, four axles and a long launch container with four missile cells
    that lies flat on the deck for driving and is raised upright around its rear hinge to fire."""
    root = Part('root')
    body = root.child('body')
    # frame and deck
    body.sym(0.45, 0.66, 0.78, 1.3, -5.3, 2.0, 'dark')
    body.sym(0.45, 0.66, 0.78, 1.2, 2.0, 5.1, 'dark')
    for z in (-5.0, -3.1, -1.2, 0.7, 2.4, 4.0):
        body.b(-0.66, 0.66, 0.82, 0.98, z, z + 0.14, 'dark')          # cross members
    body.b(-1.3, 1.3, 1.3, 1.45, -5.35, 1.95, 'paint')                # deck
    body.sym(1.28, 1.34, 1.08, 1.45, -5.35, 1.95, 'paint')            # deck edge
    for z in (-3.1, 3.4):
        body.sym(0.78, 1.38, 1.3, 1.34, z - 1.45, z + 0.05, 'dark')   # mudguards over the axle pairs
    body.sym(0.78, 1.38, 1.3, 1.34, -3.15 + 0.0, -2.0, 'dark')
    # cab: wide, flat-fronted, sitting over the front axles
    door_win = [(4.35, 4.95, 2.25, 2.66), (3.65, 4.2, 2.25, 2.66)]
    body.shell(-1.38, 1.38, 1.2, 2.75, 3.35, 5.25, 0.06, 'paint',
               {'front': [(-1.24, -0.06, 2.22, 2.68), (0.06, 1.24, 2.22, 2.68)], 'right': door_win, 'left': door_win},
               glass_part=root.child('canopy'))
    body.b(-1.4, 1.4, 2.75, 2.86, 3.33, 5.27, 'paint')                # roof
    body.b(-1.2, 1.2, 2.86, 2.95, 3.6, 4.9, 'paint')                  # roof hump
    body.b(-0.9, -0.4, 2.95, 3.0, 4.0, 4.5, 'dark')                   # hatch
    # inside: dashboard, wheel, seat backs
    body.b(-1.3, 1.3, 1.9, 2.2, 4.95, 5.19, 'dark')
    body.b(-0.78, -0.42, 2.02, 2.28, 4.82, 4.86, 'black')
    body.b(-0.65, -0.55, 1.98, 2.08, 4.86, 4.94, 'black')
    for x in (-0.6, 0.6):
        body.b(x - 0.28, x + 0.28, 1.42, 2.3, 3.75, 3.85, 'dark')
        body.b(x - 0.28, x + 0.28, 1.26, 1.42, 3.75, 4.25, 'seat')
    body.sym(1.38, 1.42, 1.25, 2.72, 4.25, 4.3, 'dark')               # door seams
    body.sym(1.38, 1.42, 1.8, 1.85, 4.5, 4.8, 'dark')                 # handles
    body.sym(1.4, 1.5, 2.25, 2.3, 4.95, 5.0, 'dark')                  # mirror arms
    body.sym(1.48, 1.55, 1.95, 2.5, 4.94, 5.02, 'dark')
    body.sym(1.0, 1.38, 0.86, 0.92, 4.4, 4.95, 'dark')                # steps
    # front: grille, lights, bumper
    body.b(-0.8, 0.8, 1.3, 2.0, 5.25, 5.28, 'dark')
    for i in range(6):
        y = 1.36 + i * 0.11
        body.b(-0.76, 0.76, y, y + 0.05, 5.28, 5.3, 'black')
    body.sym(0.95, 1.25, 1.32, 1.52, 5.25, 5.3, 'light')
    body.sym(0.98, 1.2, 1.57, 1.63, 5.25, 5.29, 'amber')
    body.b(-1.4, 1.4, 0.78, 1.04, 5.1, 5.45, 'dark')
    body.sym(0.6, 0.74, 0.82, 0.98, 5.45, 5.58, 'dark')               # tow hooks
    # equipment and engine compartment between cab and deck, exhaust stack, air intakes
    body.b(-1.3, 1.3, 1.1, 2.55, 2.0, 3.3, 'paint')
    for z in (2.2, 2.55, 2.9):
        body.sym(1.3, 1.32, 1.5, 2.3, z, z + 0.25, 'dark')            # louvres
    body.b(1.05, 1.19, 2.55, 3.0, 2.3, 2.44, 'dark')
    body.b(1.03, 1.21, 3.0, 3.06, 2.28, 2.46, 'black')
    body.b(-1.2, -0.85, 2.55, 2.75, 2.2, 2.9, 'dark')                 # intake box
    # side lockers between the axle pairs
    body.sym(0.9, 1.32, 0.6, 1.25, -1.6, 1.7, 'paint')
    for z in (-1.4, -0.3, 0.8):
        body.sym(1.32, 1.34, 0.7, 1.15, z, z + 0.9, 'dark')
    # rear: bumper, lights, stabiliser jacks either side of the hinge
    body.b(-1.3, 1.3, 0.8, 1.02, -5.45, -5.3, 'dark')
    body.sym(0.9, 1.15, 0.92, 1.04, -5.47, -5.43, 'redlight')
    body.sym(1.0, 1.24, 0.55, 1.3, -5.2, -4.9, 'dark')
    body.sym(0.94, 1.3, 0.47, 0.55, -5.28, -4.82, 'steel')
    body.sym(1.0, 1.24, 0.55, 1.3, 1.5, 1.8, 'dark')
    body.sym(0.94, 1.3, 0.47, 0.55, 1.42, 1.88, 'steel')
    # front cradle the container rests on when lowered
    body.sym(0.7, 0.95, 1.45, 1.95, 1.55, 1.85, 'dark')
    # wheels: 8x8, the two front axles steer
    for name, x, z in (('wheel_fl', -1.12, 4.05), ('wheel_fr', 1.12, 4.05), ('wheel_f2l', -1.12, 2.75), ('wheel_f2r', 1.12, 2.75),
                       ('wheel_ml', -1.12, -2.4), ('wheel_mr', 1.12, -2.4), ('wheel_rl', -1.12, -3.75), ('wheel_rr', 1.12, -3.75)):
        wh = root.child(name, (x, 0.62, z))
        wh.cyl_x(name + '_tyre', x, 0.62, z, 0.62, 0.46, 'tire', n=6)
        sg = 1 if x > 0 else -1
        wh.cyl_x(name + '_hub', x + sg * 0.03, 0.62, z, 0.32, 0.44, 'paint', n=4)
        wh.cyl_x(name + '_cap', x + sg * 0.05, 0.62, z, 0.11, 0.44, 'dark', n=2)
    # hinge block at the back of the deck: the container swings up around it (it does not traverse)
    tur = root.child('turret', (0, 1.5, -4.6))
    tur.b(-1.1, 1.1, 1.45, 1.62, -5.3, -4.3, 'dark')
    tur.sym(0.9, 1.1, 1.62, 2.3, -5.15, -4.65, 'paint')               # hinge brackets
    tur.sym(1.1, 1.18, 1.95, 2.15, -5.0, -4.8, 'steel')               # hinge pins
    gun = tur.child('gun', (0, 2.05, -4.9))
    # launch container: four cells, end caps, stiffening ribs and rails
    gun.b(-1.12, 1.12, 1.62, 1.7, -5.2, 2.0, 'paint')                 # floor
    gun.b(-1.12, 1.12, 2.9, 2.98, -5.2, 2.0, 'paint')                 # lid
    gun.sym(1.04, 1.12, 1.7, 2.9, -5.2, 2.0, 'paint')                 # side walls
    for z in (-4.6, -3.1, -1.6, -0.1, 1.3):
        gun.sym(1.12, 1.17, 1.6, 3.0, z, z + 0.14, 'dark')            # ribs
        gun.b(-1.17, 1.17, 2.98, 3.03, z, z + 0.14, 'dark')
    gun.sym(1.17, 1.22, 2.2, 2.3, -4.8, 1.8, 'steel')                 # lifting rails
    gun.b(-1.08, 1.08, 1.66, 2.96, -5.3, -5.2, 'dark')                # rear (exhaust) cover
    gun.b(-1.1, 1.1, 1.64, 2.98, 2.0, 2.06, 'dark')                   # front cover frame
    for i in range(4):
        x, y = (-0.52 if i % 2 == 0 else 0.52), (2.0 if i < 2 else 2.6)
        gun.b(x - 0.42, x + 0.42, y - 0.24, y + 0.26, 2.06, 2.08, 'black')   # cell openings
        r = gun.child(f'rkt_{i}')
        r.b(x - 0.2, x + 0.2, y - 0.2, y + 0.2, 1.9, 2.12, 'steel')          # missile nose in its cell
        r.b(x - 0.1, x + 0.1, y - 0.1, y + 0.1, 2.12, 2.22, 'steel')
    gun.beam('ram', -0.16, 0.16, (-4.3, 1.62), (-3.2, 1.62), 0.16, 'steel')   # erector ram under the floor
    # ---- upgrades
    fcs = root.child('upg_fcs')
    fcs.b(0.8, 0.95, 2.95, 3.6, 3.75, 3.9, 'dark')                    # mast on the cab roof
    fcs.b(0.68, 1.08, 3.6, 3.85, 3.6, 4.05, 'dark')                   # navigation and data link head
    fcs.b(0.72, 1.04, 3.65, 3.8, 4.05, 4.07, 'glass')
    fcs.b(-1.0, -0.96, 2.95, 3.9, 3.7, 3.74, 'black')                 # whip antenna
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_cab', -1.4, 1.4, 2.97, 3.4, 5.2, 21, drape=0.32)
    camo_t = gun.child('upg_camo_t')
    camo_net(camo_t, 'camo_box', -1.15, 1.15, 3.03, -5.1, 1.9, 22, drape=0.4)
    split_long(root, 1.3)
    arm = root.child('upg_armor')
    cab_armor(arm, 1.38, 1.3, 2.16, 3.4, 5.2, glass_y0=2.24, glass_y1=2.66, front_z=5.25)
    cans = root.child('upg_fuel')
    jerrycans(cans, -1.3, 1.6, 2.15, 3, 'z', -1)
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, -1.15, 2.92, 5.05, -1, 'smk_l')
    smoke_dischargers(smoke, 1.15, 2.92, 5.05, 1, 'smk_r')
    return root, Painter('missile_truck', 'olive')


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
    # (crew parts: they keep their size when the airframe is scaled up, anchored at the canopy sills)
    cg = crew_part(body, 'crew_g', (0, 1.86, 2.05))
    cg.b(-0.29 * HELI_K, 0.29 * HELI_K, 1.0, 1.02, 1.56, 2.6, 'dark')       # floor mat
    cg.b(-0.13, 0.13, 1.0, 1.82, 2.4, 2.58, 'dark')                 # sight console
    cg.b(-0.11, 0.11, 1.82, 1.9, 2.34, 2.58, 'black')               # hood over the eyepiece
    cg.b(-0.07, 0.07, 1.74, 1.82, 2.38, 2.4, 'glass')
    cg.sym(0.13, 0.18, 1.66, 1.76, 2.34, 2.42, 'black')             # hand grips
    cg.sym(0.13, 0.29, 1.48, 1.84, 2.5, 2.58, 'panel')
    cg.sym(0.15, 0.27, 1.64, 1.82, 2.49, 2.5, 'mfd')
    cg.b(-0.29, 0.29, 1.84, 1.88, 2.42, 2.62, 'dark')               # glare shield
    cg.sym(0.17, 0.29, 1.38, 1.46, 1.72, 2.4, 'panel')              # side consoles
    cg.b(-0.17, 0.17, 1.02, 1.12, 1.82, 2.12, 'dark')               # seat
    cg.b(-0.17, 0.17, 1.12, 1.2, 1.9, 2.2, 'seat')
    cg.b(-0.17, 0.17, 1.2, 2.0, 1.84, 1.91, 'seat')
    cg.b(-0.12, 0.12, 2.0, 2.22, 1.85, 1.9, 'seat')
    cg.sym(0.14, 0.17, 1.2, 1.4, 1.91, 2.15, 'dark')               # seat sides
    # pilot: instrument panel with two large displays under a glare shield, stick, collective, side consoles
    cp = crew_part(body, 'crew_p', (0, 1.9, 0.9))
    cp.b(-0.31 * HELI_K, 0.31 * HELI_K, 1.0, 1.02, 0.36, 1.5, 'dark')      # floor mat
    cp.b(-0.31, 0.31, 1.4, 1.76, 1.4, 1.5, 'panel')                 # lower panel
    cp.beam('ipanel', -0.31, 0.31, (1.48, 2.06), (1.3, 1.76), 0.05, 'panel')   # upper panel, leaning back
    for sg, nm in ((-1, 'l'), (1, 'r')):
        a, b = sorted((sg * 0.04, sg * 0.29))
        cp.beam(f'mfd_{nm}', a, b, (1.439, 2.04), (1.309, 1.823), 0.05, 'mfd')
    cp.b(-0.04, 0.04, 1.52, 1.7, 1.39, 1.4, 'mfd')
    cp.b(-0.31, 0.31, 2.06, 2.1, 1.46, 1.52, 'dark')                # glare shield
    cp.b(-0.08, 0.08, 1.0, 1.55, 1.42, 1.5, 'dark')                 # pedestal under the panel
    cp.sym(0.1, 0.18, 1.0, 1.08, 1.3, 1.42, 'steel')                # pedals
    cp.b(-0.02, 0.02, 1.0, 1.58, 1.18, 1.22, 'steel')               # cyclic stick
    cp.b(-0.035, 0.035, 1.58, 1.72, 1.17, 1.23, 'black')
    cp.beam('collective', 0.22, 0.26, (0.82, 1.4), (1.18, 1.54), 0.04, 'steel')
    cp.b(0.21, 0.27, 1.52, 1.6, 1.14, 1.24, 'black')
    cp.sym(0.19, 0.31, 1.46, 1.56, 0.74, 1.36, 'panel')             # side consoles
    cp.b(-0.15, 0.15, 1.0, 1.32, 0.8, 1.05, 'dark')                 # seat
    cp.b(-0.18, 0.18, 1.32, 1.42, 0.77, 1.1, 'seat')
    cp.b(-0.18, 0.18, 1.42, 2.25, 0.7, 0.77, 'seat')
    cp.b(-0.13, 0.13, 2.25, 2.45, 0.7, 0.76, 'seat')
    cp.sym(0.15, 0.18, 1.42, 1.62, 0.77, 1.02, 'dark')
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
    body.sym(0.95, 1.03, 1.26, 1.44, -0.3, 0.12, 'dark')              # inner pylons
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
    body.b(0.06, 0.21, 2.64, 2.86, -5.12, -4.92, 'dark')              # tail rotor gearbox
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
    flir.b(-0.07, 0.07, 3.3, 3.46, -0.4, -0.26, 'steel')
    # the round "cheese" dome on the mast: a flat drum, rounded at its rims, a seam round its middle
    for y0, y1, r in ((3.44, 3.5, 0.3), (3.5, 3.56, 0.4), (3.56, 3.66, 0.44), (3.66, 3.72, 0.4), (3.72, 3.77, 0.3), (3.77, 3.8, 0.17)):
        disc(flir, 0, y0, y1, -0.33, r, 'paint')
    disc(flir, 0, 3.6, 3.62, -0.33, 0.445, 'dark')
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
    return scale_vehicle(root, HELI_K), Painter('attack_helicopter', 'heli')


def little_bird():
    """Light attack/transport helicopter after the AH-6: a small egg-shaped cabin with two pilots side by side and
    no doors, outboard benches over the skids for four more, a slim tail boom with a T-tail, a five-blade rotor, and
    on the weapon bar either side a six-barrel minigun and a seven-tube rocket pod."""
    root = Part('root')
    body = root.child('body')
    can = root.child('canopy')
    # ---- cabin: floor, rear bulkhead, roof, door frames (doors off), nose
    body.b(-0.72, 0.72, 0.55, 0.62, -0.45, 1.62, 'paint')            # floor
    body.b(-0.7, 0.7, 0.62, 1.95, -0.48, -0.36, 'paint')              # rear bulkhead
    body.b(-0.68, 0.68, 1.95, 2.06, -0.48, 1.25, 'paint')             # roof
    body.sym(0.66, 0.74, 0.55, 0.78, -0.48, 1.62, 'paint')            # sills
    body.sym(0.67, 0.73, 0.62, 2.0, 1.42, 1.48, 'paint')              # front door posts
    body.sym(0.64, 0.74, 0.62, 2.0, -0.48, -0.36, 'paint')            # rear door posts
    body.sym(0.62, 0.7, 1.85, 1.98, -0.4, 1.45, 'paint')              # roof rails
    # nose: rounded in steps, the chin under the windscreen
    body.b(-0.62, 0.62, 0.58, 0.98, 1.5, 1.86, 'paint')
    body.b(-0.5, 0.5, 0.62, 0.92, 1.86, 2.02, 'paint')
    body.b(-0.36, 0.36, 0.68, 0.86, 2.02, 2.1, 'paint')
    body.b(-0.02, 0.02, 0.98, 1.96, 1.84, 1.9, 'dark')                # windscreen centre post
    # windscreen and roof panes (glass: hidden from inside)
    can.b(-0.6, -0.04, 0.98, 1.78, 1.84, 1.88, 'glass')
    can.b(0.04, 0.6, 0.98, 1.78, 1.84, 1.88, 'glass')
    can.b(-0.62, 0.62, 1.78, 1.92, 1.6, 1.84, 'glass')
    can.b(-0.62, 0.62, 1.92, 2.0, 1.25, 1.6, 'glass')
    can.sym(0.6, 0.64, 0.98, 1.78, 1.5, 1.84, 'glass')                # side panes of the nose
    can.sym(0.6, 0.64, 0.62, 0.96, 1.5, 1.84, 'glass')                # chin windows
    # the bubble: the middle of the windscreen bulges forward, the chin glass curves under
    can.b(-0.5, 0.5, 1.08, 1.66, 1.88, 1.95, 'glass')
    can.b(-0.36, 0.36, 1.18, 1.56, 1.95, 1.99, 'glass')
    can.b(-0.56, 0.56, 1.72, 1.84, 1.84, 1.9, 'glass')
    # inside: instrument panel, sticks, two seats
    body.b(-0.6, 0.6, 1.0, 1.18, 1.48, 1.78, 'dark')
    body.b(-0.56, 0.56, 1.18, 1.22, 1.5, 1.6, 'black')
    for x in (-0.35, 0.35):
        body.b(x - 0.02, x + 0.02, 0.62, 1.0, 1.25, 1.29, 'black')    # cyclic
        body.b(x - 0.24, x + 0.24, 0.62, 0.76, 0.7, 1.15, 'cockpit')  # seat pan
        body.b(x - 0.24, x + 0.24, 0.76, 1.45, 0.58, 0.7, 'cockpit')  # seat back
    # ---- engine bay and transmission fairing, tapering into the boom
    body.b(-0.56, 0.56, 0.72, 1.92, -1.15, -0.48, 'paint')
    # the egg closes in steps towards the boom, its belly sweeping up
    body.b(-0.48, 0.48, 0.8, 1.88, -1.3, -1.15, 'paint')
    body.b(-0.38, 0.38, 0.92, 1.82, -1.45, -1.3, 'paint')
    body.b(-0.26, 0.26, 1.1, 1.76, -1.6, -1.45, 'paint')
    # rounded belly and roof shoulders
    body.b(-0.6, 0.6, 0.48, 0.55, -0.3, 1.5, 'paint')
    body.b(-0.46, 0.46, 0.62, 0.72, -1.1, -0.48, 'paint')
    body.b(-0.56, 0.56, 2.06, 2.11, -0.45, 1.18, 'paint')
    body.b(-0.44, 0.44, 2.06, 2.3, -0.95, 0.75, 'paint')              # fairing on the roof
    body.b(-0.3, 0.3, 2.3, 2.36, -0.7, 0.6, 'paint')
    body.sym(0.44, 0.46, 2.1, 2.25, -0.6, -0.2, 'dark')               # intake grilles
    body.b(-0.08, 0.08, 2.36, 2.48, 0.27, 0.43, 'steel')              # mast
    body.b(-0.12, 0.12, 1.42, 1.64, -1.67, -1.6, 'black')             # exhaust
    # ---- tail boom and T-tail
    body.b(-0.16, 0.16, 1.38, 1.7, -2.9, -1.45, 'paint')
    body.b(-0.13, 0.13, 1.44, 1.72, -4.4, -2.9, 'paint')
    body.b(-0.11, 0.11, 1.48, 1.74, -4.75, -4.4, 'paint')
    body.b(-0.04, 0.04, 1.74, 2.42, -4.78, -4.42, 'paint')             # upper fin
    body.b(-0.04, 0.04, 2.3, 2.42, -4.95, -4.6, 'paint')
    body.b(-0.04, 0.04, 1.05, 1.48, -4.72, -4.48, 'paint')             # lower fin with its skid
    body.b(-0.03, 0.03, 1.0, 1.05, -4.95, -4.45, 'dark')
    body.b(-0.74, 0.74, 2.4, 2.46, -4.85, -4.55, 'paint')              # stabiliser on top of the fin
    body.sym(0.7, 0.76, 2.2, 2.62, -4.9, -4.55, 'paint')               # end plates
    body.b(-0.16, -0.1, 1.68, 1.82, -4.62, -4.48, 'dark')              # tail rotor gearbox
    # ---- skids: two crosstubes, the runners turned up in front
    for z in (1.05, -0.55):
        body.b(-0.95, 0.95, 0.42, 0.5, z - 0.05, z + 0.05, 'dark')
        body.sym(0.86, 0.94, 0.06, 0.46, z - 0.05, z + 0.05, 'dark')
    body.sym(0.84, 0.96, 0.0, 0.08, -1.1, 1.9, 'dark')
    body.sym(0.84, 0.96, 0.08, 0.2, 1.9, 2.05, 'dark')
    # ---- outboard benches for four
    body.sym(0.74, 1.32, 0.82, 0.88, -0.75, 1.15, 'dark')
    body.sym(1.26, 1.32, 0.88, 0.95, -0.75, 1.15, 'dark')              # lip
    for z in (-0.6, 0.95):
        body.sym(1.18, 1.24, 0.5, 0.82, z - 0.04, z + 0.04, 'dark')    # brackets down to the crosstube
    body.sym(0.95, 1.3, 0.46, 0.52, -0.64, 1.1, 'dark')
    # ---- weapon bar: minigun inboard, rocket pod outboard
    body.sym(0.74, 2.15, 0.58, 0.66, 0.15, 0.32, 'dark')
    for sg in (-1, 1):
        x = sg * 1.58
        body.b(x - 0.11, x + 0.11, 0.38, 0.6, -0.15, 0.6, 'dark')     # minigun housing and motor
        body.cyl_z(f'mg_{"l" if sg < 0 else "r"}', x, 0.48, 0.95, 0.075, 0.7, 'dark', n=3)
        body.b(x - 0.08, x + 0.08, 0.4, 0.56, 1.28, 1.31, 'black')
        body.b(x - 0.04 + sg * 0.12, x + 0.04 + sg * 0.12, 0.4, 0.56, -0.15, 0.2, 'dark')   # feed chute
        x = sg * 2.0
        body.cyl_z(f'pod_{"l" if sg < 0 else "r"}', x, 0.5, 0.35, 0.21, 1.4, 'paint', n=4)
        body.b(x - 0.15, x + 0.15, 0.35, 0.65, 1.05, 1.06, 'black')
        body.b(x - 0.15, x + 0.15, 0.35, 0.65, -0.36, -0.35, 'black')
    # main rotor: hub and five blades
    rot = root.child('rotor_main', (0, 2.52, 0.35))
    rot.b(-0.16, 0.16, 2.48, 2.6, 0.19, 0.51, 'dark')
    rot.b(-0.06, 0.06, 2.6, 2.68, 0.29, 0.41, 'steel')
    for k in range(5):
        bl = rot.child(f'blade_{k}', (0, 2.52, 0.35), (0, k * 72.0, 0))
        bl.b(0.15, 1.9, 2.52, 2.56, 0.25, 0.45, 'dark')
        bl.b(1.9, 3.45, 2.52, 2.56, 0.25, 0.45, 'dark')
        bl.b(3.45, 3.6, 2.52, 2.56, 0.25, 0.45, 'tip')
    # tail rotor on the left of the boom, spinning about the x axis
    tr = root.child('rotor_tail', (-0.2, 1.75, -4.55))
    tr.b(-0.24, -0.16, 1.71, 1.79, -4.59, -4.51, 'steel')
    for k, ang in enumerate((0.0, 90.0)):
        bl = tr.child(f'tblade_{k}', (-0.2, 1.75, -4.55), (ang, 0, 0))
        bl.b(-0.22, -0.18, 1.2, 2.3, -4.6, -4.5, 'dark')
        bl.b(-0.22, -0.18, 2.2, 2.3, -4.6, -4.5, 'tip')
        bl.b(-0.22, -0.18, 1.2, 1.3, -4.6, -4.5, 'tip')
    # ---- upgrades
    fl = root.child('upg_flares')
    for sg in (-1, 1):
        x0, x1 = sorted((sg * 0.16, sg * 0.26))
        fl.b(x0, x1, 1.4, 1.72, -2.4, -2.0, 'dark')
        for z in (-2.32, -2.17):
            for y in (1.46, 1.6):
                fl.b(x0 - 0.01 if sg < 0 else x1, x0 if sg < 0 else x1 + 0.01, y, y + 0.08, z, z + 0.1, 'black')
    arm = root.child('upg_armor')                                    # plates under the doors and the belly
    arm.sym(0.74, 0.78, 0.5, 0.98, 0.6, 1.45, 'armor')
    arm.b(-0.58, 0.58, 0.43, 0.48, -0.25, 1.45, 'armor')
    tanks = root.child('upg_fuel')
    side_tanks(tanks, 'aux', 0.7, 1.05, -0.8, 0.14, 0.7)
    flir = root.child('upg_flir')
    sight_ball(flir, 'flir', 0.0, 0.44, 1.75, r=0.13)
    return scale_vehicle(root, LITTLE_BIRD_K), Painter('little_bird', 'nato_black')


def transport_helicopter():
    """Medium transport helicopter after the UH-60 Black Hawk: a long, low cabin with big sliding doors (open, slid
    back along the rear fuselage), the two-seat cockpit ahead of it with its large side windows, the gunner's windows
    behind the cockpit doors with an M240 on a pintle in each, twin engines either side of the transmission on the
    roof, a four-blade main rotor, the tail boom with its canted tail rotor on the right of the pylon, the stabilator
    low across the tail, main wheels under the cockpit and a tail wheel."""
    root = Part('root')
    body = root.child('body')
    can = root.child('canopy')
    W, FL, RF = 0.78, 0.55, 1.95                                      # half width, floor, roof
    # ---- floor, belly and roof of cabin and cockpit
    body.b(-W, W, 0.42, FL, -1.2, 2.9, 'paint')                      # belly
    body.b(-W + 0.03, W - 0.03, FL - 0.01, FL, -1.15, 2.85, 'dark')  # floor plates
    body.b(-W, W, RF - 0.06, RF, -1.2, 2.45, 'paint')                # roof
    body.b(-W + 0.03, W - 0.03, RF - 0.08, RF - 0.06, -1.15, 1.8, 'cockpit')  # headliner
    body.b(-W, W, FL, RF, -1.24, -1.18, 'paint')                     # rear cabin bulkhead
    body.b(-W + 0.03, W - 0.03, FL, RF - 0.06, -1.18, -1.16, 'cockpit')
    # ---- side walls: the cockpit door with its big window, the gunner's window behind it (open: the gun sticks
    # out), the cabin door opening, a short wall aft of it
    for sg in (-1, 1):
        x = sg * W
        t = -sg * 0.04
        body.wall('x', x, t, 1.12, 2.45, FL, RF - 0.06, [(1.84, 2.4, 1.0, 1.8), (1.16, 1.76, 0.84, 1.84, False)], 'paint',
                  glass_part=can)
        body.wall('x', x, t, -1.2, -0.68, FL, RF - 0.06, [(-1.02, -0.8, 1.2, 1.6)], 'paint', glass_part=can)
        body.b(min(x, x + sg * 0.03), max(x, x + sg * 0.03), FL - 0.03, FL + 0.03, -0.68, 1.12, 'dark')   # door sill
        body.b(min(x, x + sg * 0.03), max(x, x + sg * 0.03), RF - 0.12, RF - 0.06, -0.68, 1.12, 'dark')   # door rail
        # the sliding door, open: parked outside the rear fuselage
        x0, x1 = sorted((x + sg * 0.03, x + sg * 0.07))
        body.b(x0, x1, FL + 0.02, RF - 0.1, -2.42, -0.66, 'paint')
        can.b(min(x1, x1 + sg * 0.005), max(x1, x1 + sg * 0.005), 1.05, 1.55, -1.2, -0.8, 'glass')
        can.b(min(x1, x1 + sg * 0.005), max(x1, x1 + sg * 0.005), 1.05, 1.55, -2.1, -1.7, 'glass')
        # pintle for the door gun: an arm out of the gunner's window frame
        body.b(min(x, x + sg * 0.06), max(x, x + sg * 0.06), 0.86, 0.92, 1.4, 1.5, 'dark')
        body.b(sg * 0.8 - 0.025, sg * 0.8 + 0.025, 0.9, 1.06, 1.42, 1.48, 'steel')
    # ---- fast-rope bars over the cabin doors, each with its rope (a short stub: the game stretches it down to
    # the ground while the ropes are out, VehicleEntity.ROPE_X/ROPE_TOP/ROPE_Z)
    RX, RT, RZ = 1.08, 1.85, 0.22
    for sg, nm in ((1, 'r'), (-1, 'l')):
        x0, x1 = sorted((sg * (W - 0.02), sg * (RX + 0.05)))
        body.b(x0, x1, RT - 0.02, RT + 0.04, RZ - 0.04, RZ + 0.04, 'steel')
        rp = root.child(f'rope_{nm}', (sg * RX, RT, RZ))
        rp.b(sg * RX - 0.025, sg * RX + 0.025, RT - 0.1, RT, RZ - 0.025, RZ + 0.025, 'black')
    # ---- cockpit: windscreen, chin windows, nose, the panel, two seats
    can.beam('windscreen', -W + 0.05, W - 0.05, (2.45, RF - 0.06), (3.05, 1.06), 0.03, 'glass')
    body.beam('centre_post', -0.025, 0.025, (2.44, RF - 0.05), (3.04, 1.05), 0.05, 'dark')   # centre post along the screen
    # nose sides: the posts follow the slope of the windscreen, a small side window in the triangle below them
    for sg, nm in ((1, 'r'), (-1, 'l')):
        x0, x1 = sorted((sg * (W - 0.06), sg * W))
        body.beam(f'post_{nm}', x0, x1, (2.42, RF - 0.06), (3.05, 1.02), 0.06, 'paint')
        g0, g1 = sorted((sg * (W - 0.045), sg * (W - 0.025)))
        for k in range(5):
            za, zb = 2.45 + k * 0.11, 2.45 + (k + 1) * 0.11
            top = RF - 0.06 - (zb - 2.45) * (RF - 0.06 - 1.06) / 0.6 - 0.02
            if top > 1.1: can.b(g0, g1, 1.06, top, za, zb, 'glass')
    body.sym(W - 0.06, W, FL, 1.06, 2.4, 2.9, 'paint')                # nose side panel below the window
    body.b(-W, W, 0.42, 1.06, 2.9, 3.05, 'paint')                    # nose
    body.b(-W + 0.08, W - 0.08, 0.46, 1.0, 3.05, 3.3, 'paint')
    body.b(-W + 0.2, W - 0.2, 0.52, 0.9, 3.3, 3.45, 'paint')
    body.b(-0.1, 0.1, 0.62, 0.8, 3.45, 3.5, 'dark')                  # nose cap
    can.sym(0.3, W - 0.1, 0.5, 0.78, 3.02, 3.04, 'glass')            # chin windows
    body.b(-W + 0.05, W - 0.05, 1.0, 1.08, 2.72, 3.0, 'dark')        # glare shield
    body.b(-W + 0.05, W - 0.05, 0.6, 1.0, 2.8, 2.88, 'panel')        # instrument panel
    for x in (-0.34, 0.34):
        body.b(x - 0.16, x + 0.16, 0.74, 0.96, 2.79, 2.8, 'mfd')
        body.b(x - 0.02, x + 0.02, FL, 0.98, 2.5, 2.54, 'black')    # cyclic
        body.b(x - 0.2, x + 0.2, FL, 0.66, 2.15, 2.5, 'seat')       # seat
        body.b(x - 0.2, x + 0.2, 0.66, 1.1, 2.08, 2.15, 'seat')
        body.b(x - 0.2, x + 0.2, FL, 1.14, 2.04, 2.08, 'dark')      # armoured seat shell
    body.b(-0.1, 0.1, FL, 0.9, 2.2, 2.8, 'panel')                    # centre console
    # ---- cabin inside: the gunner's seat by the right window, eight troop seats in four rows
    body.b(0.1, 0.4, FL, 0.64, 1.3, 1.6, 'canvas')
    for z in (0.8, 0.25, -0.3, -0.85):
        for x in (-0.36, 0.36):
            body.b(x - 0.15, x + 0.15, 0.6, 0.65, z - 0.12, z + 0.16, 'canvas')     # canvas seat
            body.b(x - 0.15, x + 0.15, 0.6, 1.2, z - 0.18, z - 0.12, 'canvas')      # back
            body.b(x - 0.13, x - 0.11, FL, 0.6, z - 0.1, z - 0.08, 'steel')         # legs
            body.b(x + 0.11, x + 0.13, FL, 0.6, z - 0.1, z - 0.08, 'steel')
            body.b(x - 0.15, x + 0.15, 1.2, 1.24, z - 0.18, z - 0.12, 'steel')       # tube along the top
    # ---- upper deck: transmission fairing, the two engines either side with intakes in front, exhausts aft
    body.b(-0.5, 0.5, RF, 2.29, -1.25, 1.35, 'paint')
    body.b(-0.4, 0.4, 2.29, 2.41, -0.9, 1.05, 'paint')
    body.b(-0.4, 0.4, RF, 2.15, 1.35, 1.75, 'paint')                 # fairing over the cockpit
    body.b(-0.09, 0.09, 2.41, 2.61, 0.26, 0.44, 'steel')              # mast
    for sg in (-1, 1):
        xc = sg * 0.66
        body.b(xc - 0.17, xc + 0.17, RF + 0.04, 2.31, -1.5, 0.5, 'paint')       # engine nacelle
        body.b(xc - 0.13, xc + 0.13, RF + 0.08, 2.27, 0.5, 0.58, 'dark')        # intake
        body.b(xc - 0.09, xc + 0.09, 2.05, 2.17, 0.56, 0.6, 'black')
        x0, x1 = sorted((xc, xc + sg * 0.24))
        body.b(x0, x1, 2.03, 2.25, -1.85, -1.5, 'dark')               # exhaust turned outwards
        body.b(min(x1, x1 + sg * 0.02), max(x1, x1 + sg * 0.02), 2.07, 2.21, -1.8, -1.55, 'black')
    # ---- rear fuselage tapering up into the boom, the boom, the tail pylon, stabilator and tail wheel
    body.b(-0.7, 0.7, 0.62, RF, -1.9, -1.24, 'paint')
    body.b(-0.56, 0.56, 0.82, 1.86, -2.5, -1.9, 'paint')
    body.b(-0.4, 0.4, 1.06, 1.76, -3.0, -2.5, 'paint')
    body.b(-0.26, 0.26, 1.22, 1.7, -4.2, -3.0, 'paint')
    body.b(-0.2, 0.2, 1.28, 1.68, -5.5, -4.2, 'paint')
    body.b(-0.04, 0.04, 1.68, 1.76, -5.5, -2.5, 'dark')               # drive shaft cover
    body.b(-0.1, 0.1, 1.28, 2.3, -5.95, -5.5, 'paint')                # pylon, leaning back in steps
    body.b(-0.1, 0.1, 2.3, 2.75, -6.15, -5.7, 'paint')
    body.b(-0.08, 0.08, 2.75, 2.9, -6.25, -5.9, 'paint')
    body.b(0.1, 0.2, 2.2, 2.42, -6.05, -5.8, 'dark')                  # tail rotor gearbox (right side)
    body.b(-0.95, 0.95, 1.32, 1.38, -6.1, -5.6, 'paint')              # stabilator
    body.b(-0.04, 0.04, 0.26, 1.3, -5.1, -5.0, 'steel')               # tail wheel leg
    body.cyl_x('gear_t', 0, 0.14, -5.05, 0.14, 0.1, 'tire', n=3)
    # ---- main wheels under the cockpit on their struts
    for sg, nm in ((-1, 'gear_l'), (1, 'gear_r')):
        x = sg * 0.92
        body.b(min(x, sg * 0.6), max(x, sg * 0.6), 0.4, 0.48, 2.1, 2.2, 'dark')    # drag beam
        body.b(x - 0.04, x + 0.04, 0.2, 0.48, 2.12, 2.18, 'steel')
        body.cyl_x(nm, x + sg * 0.05, 0.2, 2.15, 0.2, 0.12, 'tire', n=4)
    # ---- door guns: M240 on its pintle, built facing forward; the renderer swings the one in use
    for sg, nm in ((1, 'door_gun_r'), (-1, 'door_gun_l')):
        x = sg * 0.8
        g = root.child(nm, (x, 1.12, 1.45))
        g.b(x - 0.035, x + 0.035, 1.07, 1.17, 1.28, 1.62, 'dark')   # receiver
        g.b(x - 0.03, x + 0.03, 1.08, 1.16, 1.18, 1.28, 'dark')
        g.b(x - 0.06, x + 0.06, 1.06, 1.14, 1.12, 1.16, 'black')     # spade grips
        g.b(x - 0.02, x + 0.02, 1.12, 1.2, 1.5, 1.56, 'black')       # front sight
        g.cyl_z(f'{nm}_bbl', x, 1.12, 1.81, 0.022, 0.4, 'dark', n=2)
        g.b(x - 0.03, x + 0.03, 1.09, 1.15, 1.98, 2.02, 'black')     # flash hider
        g.b(min(x, x - sg * 0.12), max(x, x - sg * 0.12), 0.98, 1.1, 1.36, 1.5, 'can')   # ammo can on the inboard side
        g.b(x - 0.015, x + 0.015, 1.06, 1.08, 1.5, 1.6, 'black')     # bipod folded under
    # ---- main rotor: hub and four blades
    rot = root.child('rotor_main', (0, 2.67, 0.35))
    rot.b(-0.16, 0.16, 2.61, 2.73, 0.19, 0.51, 'dark')
    rot.b(-0.06, 0.06, 2.73, 2.81, 0.29, 0.41, 'steel')
    for k in range(4):
        bl = rot.child(f'blade_{k}', (0, 2.67, 0.35), (0, k * 90.0, 0))
        bl.b(0.15, 2.6, 2.65, 2.69, 0.24, 0.46, 'dark')
        bl.b(2.6, 5.0, 2.65, 2.69, 0.24, 0.46, 'dark')
        bl.b(5.0, 5.2, 2.65, 2.69, 0.24, 0.46, 'tip')
    # tail rotor on the right of the pylon, spinning about the x axis
    tr = root.child('rotor_tail', (0.24, 2.3, -5.92))
    tr.b(0.2, 0.28, 2.25, 2.35, -5.97, -5.87, 'steel')
    for k, ang in enumerate((0.0, 90.0)):
        bl = tr.child(f'tblade_{k}', (0.24, 2.3, -5.92), (ang, 0, 0))
        bl.b(0.22, 0.26, 1.55, 3.05, -5.97, -5.87, 'dark')
        bl.b(0.22, 0.26, 2.95, 3.05, -5.97, -5.87, 'tip')
        bl.b(0.22, 0.26, 1.55, 1.65, -5.97, -5.87, 'tip')
    # ---- upgrades
    fl = root.child('upg_flares')
    for sg in (-1, 1):
        x0, x1 = sorted((sg * 0.26, sg * 0.36))
        fl.b(x0, x1, 1.26, 1.58, -3.6, -3.2, 'dark')
        for z in (-3.52, -3.37):
            for y in (1.32, 1.46):
                fl.b(x0 - 0.01 if sg < 0 else x1, x0 if sg < 0 else x1 + 0.01, y, y + 0.08, z, z + 0.1, 'black')
    arm = root.child('upg_armor')                                    # cockpit door plates, belly plates
    arm.sym(W, W + 0.04, FL + 0.02, 1.1, 1.8, 2.42, 'armor')
    arm.b(-W + 0.1, W - 0.1, 0.37, 0.42, 1.2, 2.9, 'armor')
    tanks = root.child('upg_fuel')                                   # external tanks on stub pylons
    tanks.sym(W, 1.12, 1.9, 1.96, 0.05, 0.45, 'paint')
    tanks.sym(1.08, 1.14, 1.72, 1.92, 0.15, 0.35, 'dark')
    side_tanks(tanks, 'ext', 1.12, 1.52, 0.25, 0.19, 1.2)
    flir = root.child('upg_flir')
    sight_ball(flir, 'flir', 0.0, 0.26, 3.1, r=0.15)
    return scale_vehicle(root, HELI_K), Painter('transport_helicopter', 'heli')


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


def defense_base(body, half, top, ped, ped_top):
    """Steel skid of a base defence post bolted to its pad, and the pedestal the turntable sits on: lifting eyes at
    the corners, gussets round the foot of the pedestal, an access panel and a cable conduit down its side."""
    body.b(-half, half, 0, top, -half, half, 'steel')
    body.sym(half - 0.14, half, top, top + 0.06, -half, half, 'dark')           # edge rails
    for z in (-half + 0.12, half - 0.12):
        body.sym(half - 0.3, half - 0.2, top, top + 0.05, z - 0.05, z + 0.05, 'black')   # bolts
        body.sym(half - 0.08, half - 0.02, top + 0.06, top + 0.16, z - 0.03, z + 0.03, 'dark')   # lifting eyes
    body.b(-ped, ped, top, ped_top, -ped, ped, 'paint')
    body.b(-ped - 0.06, ped + 0.06, ped_top - 0.1, ped_top, -ped - 0.06, ped + 0.06, 'dark')  # collar
    body.b(-ped - 0.05, ped + 0.05, top, top + 0.08, -ped - 0.05, ped + 0.05, 'dark')       # foot flange
    for k, (sx, sz) in enumerate(((1, 0), (-1, 0), (0, 1), (0, -1))):
        # triangular gussets: two stepped plates on each face
        x0, z0 = sx * ped, sz * ped
        w = 0.025
        if sx:
            body.b(min(x0, x0 + sx * 0.12), max(x0, x0 + sx * 0.12), top, top + 0.16, -w, w, 'paint')
            body.b(min(x0, x0 + sx * 0.06), max(x0, x0 + sx * 0.06), top + 0.16, top + 0.28, -w, w, 'paint')
        else:
            body.b(-w, w, top, top + 0.16, min(z0, z0 + sz * 0.12), max(z0, z0 + sz * 0.12), 'paint')
            body.b(-w, w, top + 0.16, top + 0.28, min(z0, z0 + sz * 0.06), max(z0, z0 + sz * 0.06), 'paint')
    mid = (top + ped_top) / 2
    body.b(-ped * 0.6, ped * 0.6, mid - 0.14, mid + 0.14, ped, ped + 0.015, 'dark')           # access panel
    body.b(-0.03, 0.03, mid - 0.03, mid + 0.03, ped + 0.015, ped + 0.04, 'steel')            # its latch
    body.b(-ped - 0.05, -ped, top + 0.08, ped_top - 0.12, -0.05, 0.05, 'black')              # cable conduit


DEFENSE_LIFT = 0.8
"""How much higher the gun of the posts that shoot at the ground sits than it used to: it has to clear the sandbags
round its platform when it points down at someone right below the wall."""


def lift(part, dy):
    """Moves a part and everything on it up by dy (pivots too, so it still turns about the same points)."""
    for p in part.walk():
        p.pivot = (p.pivot[0], p.pivot[1] + dy, p.pivot[2])
        for b in p.boxes:
            b.y0 += dy
            b.y1 += dy


def defense_mg():
    """Remote weapon station of the base: a .50 cal in an armoured cradle on a steel pedestal, a sensor head with
    day camera, thermal camera and laser rangefinder beside it, the ammunition box with its feed chute on the other
    side, smoke dischargers on the turntable, a whip antenna and a junction box; a step behind for a gunner."""
    root = Part('root')
    body = root.child('body')
    L = DEFENSE_LIFT
    # the tall pedestal lifts the gun clear of the sandbags, so it can point down over the wall
    defense_base(body, 0.6, 0.18, 0.22, 1.1 + L)
    for y in (0.55, 0.55 + L):
        body.b(-0.235, 0.235, y, y + 0.05, -0.235, 0.235, 'dark')     # stiffening bands
    body.b(0.22, 0.4, 0.4, 0.75, -0.15, 0.15, 'dark')                 # junction box
    body.b(0.4, 0.41, 0.45, 0.7, -0.1, 0.1, 'steel')                  # its lid
    body.b(0.27, 0.35, 0.18, 0.4, -0.05, 0.05, 'black')               # cable
    # the gunner's platform behind the pedestal, with its ladder steps and a hand rail
    body.b(-0.4, 0.4, 0.62, 0.72, -1.3, -0.8, 'steel')
    for z in (-1.22, -1.12, -1.02, -0.92):
        body.b(-0.38, 0.38, 0.72, 0.735, z - 0.02, z + 0.02, 'dark')  # tread bars
    for x in (-0.36, 0.36):
        body.b(x - 0.03, x + 0.03, 0, 0.62, -1.28, -1.22, 'steel')    # legs
        body.b(x - 0.03, x + 0.03, 0, 0.62, -0.86, -0.8, 'steel')
        body.b(x - 0.02, x + 0.02, 0.72, 1.55, -1.28, -1.24, 'dark')  # rail posts
    body.b(-0.38, 0.38, 1.52, 1.56, -1.29, -1.23, 'dark')             # hand rail
    for y in (0.16, 0.32, 0.48):
        body.b(-0.3, 0.3, y, y + 0.03, -1.32, -1.28, 'dark')          # steps up
    body.b(-0.5, -0.42, 0.18, 0.3, 0.4, 0.48, 'dark')                 # antenna foot
    body.b(-0.475, -0.445, 0.3, 1.9 + L, 0.425, 0.455, 'black')       # whip antenna
    tur = root.child('turret', (0, 1.15, 0))
    tur.b(-0.32, 0.32, 1.1, 1.22, -0.32, 0.32, 'dark')                # turntable
    for k in range(8):
        a = k * math.pi / 4
        x, z = 0.28 * math.sin(a), 0.28 * math.cos(a)
        tur.b(x - 0.025, x + 0.025, 1.22, 1.24, z - 0.025, z + 0.025, 'black')   # ring bolts
    tur.sym(0.17, 0.24, 1.22, 1.8, -0.2, 0.22, 'paint')               # cradle cheeks
    tur.sym(0.24, 0.27, 1.28, 1.76, -0.24, 0.26, 'paint')             # armour plates on the cheeks
    for y in (1.36, 1.68):
        for z in (-0.16, 0.18):
            tur.sym(0.27, 0.285, y - 0.02, y + 0.02, z - 0.02, z + 0.02, 'dark')   # their bolts
    tur.cyl_x('elev_motor', 0.2, 1.38, -0.22, 0.07, 0.12, 'dark', n=3)   # elevation drive
    # sensor head on its own arm: day camera, thermal camera, laser rangefinder, sun shade
    tur.b(-0.26, -0.22, 1.24, 1.5, -0.08, 0.08, 'paint')              # arm
    tur.b(-0.54, -0.24, 1.42, 1.78, -0.16, 0.24, 'paint')             # housing
    tur.b(-0.56, -0.54, 1.46, 1.74, -0.12, 0.2, 'dark')               # side cover
    tur.cyl_z('cam_day', -0.32, 1.67, 0.27, 0.05, 0.06, 'black', n=3)
    tur.b(-0.345, -0.295, 1.645, 1.695, 0.3, 0.305, 'glass')
    tur.cyl_z('cam_ir', -0.45, 1.6, 0.28, 0.075, 0.08, 'black', n=3)
    tur.b(-0.49, -0.41, 1.56, 1.64, 0.32, 0.325, 'glass')
    tur.b(-0.37, -0.29, 1.46, 1.52, 0.24, 0.28, 'dark')               # laser rangefinder
    tur.b(-0.35, -0.31, 1.475, 1.505, 0.28, 0.285, 'redlight')
    tur.b(-0.56, -0.22, 1.78, 1.8, -0.12, 0.34, 'dark')               # sun shade
    tur.b(-0.44, -0.36, 1.8, 1.86, -0.06, 0.02, 'amber')              # warning lamp
    # smoke dischargers: four tubes either side at the back of the turntable, angled up and out
    for s in (1, -1):
        sm = tur.child(f'smoke_{"r" if s > 0 else "l"}', (s * 0.3, 1.3, -0.26), (-25, s * 20, 0))
        sm.b(s * 0.3 - 0.11, s * 0.3 + 0.11, 1.22, 1.3, -0.32, -0.2, 'dark')      # bracket
        for i, (dx, dy) in enumerate(((-0.055, 0.04), (0.055, 0.04), (-0.055, 0.13), (0.055, 0.13))):
            sm.b(s * 0.3 + dx - 0.04, s * 0.3 + dx + 0.04, 1.26 + dy, 1.34 + dy, -0.3, -0.14, 'paint')
            sm.b(s * 0.3 + dx - 0.03, s * 0.3 + dx + 0.03, 1.27 + dy, 1.33 + dy, -0.14, -0.135, 'black')
    gun = tur.child('gun', (0, 1.62, 0.0))
    gun.b(-0.1, 0.1, 1.52, 1.72, -0.5, 0.22, 'dark')                  # receiver
    gun.b(-0.105, 0.105, 1.56, 1.68, -0.36, -0.1, 'steel')            # side plates
    gun.b(-0.085, 0.085, 1.72, 1.76, -0.45, 0.16, 'dark')             # top cover
    gun.b(-0.09, 0.09, 1.755, 1.775, -0.44, -0.4, 'black')            # cover latch
    gun.b(-0.1, 0.1, 1.54, 1.7, -0.56, -0.5, 'dark')                  # back plate
    gun.cyl_z('buffer', 0, 1.62, -0.62, 0.05, 0.12, 'dark', n=3)      # buffer tube
    gun.b(-0.15, -0.1, 1.6, 1.64, -0.3, -0.18, 'steel')               # charging handle
    gun.b(-0.13, -0.1, 1.58, 1.66, -0.33, -0.3, 'black')
    gun.b(0.1, 0.13, 1.5, 1.6, -0.2, 0.1, 'dark')                     # spent link chute
    gun.b(0.1, 0.16, 1.38, 1.5, -0.12, 0.04, 'dark')
    # ammunition box with lid and latches, the belt running up a curved chute into the feed tray
    gun.b(0.25, 0.48, 1.42, 1.7, -0.3, 0.1, 'can')
    gun.b(0.24, 0.49, 1.7, 1.73, -0.31, 0.11, 'can')                  # lid
    gun.b(0.33, 0.4, 1.72, 1.75, -0.26, -0.18, 'dark')                # handle
    gun.b(0.48, 0.49, 1.58, 1.66, -0.2, -0.12, 'dark')                # latch
    gun.b(0.18, 0.26, 1.66, 1.76, -0.14, 0.0, 'dark')                 # feed chute
    gun.b(0.1, 0.19, 1.63, 1.7, -0.13, -0.01, 'brass')                # belt
    for z in (-0.12, -0.08, -0.04):
        gun.b(0.1, 0.19, 1.7, 1.71, z - 0.01, z + 0.01, 'brass')
    # barrel: perforated jacket, carrying handle, the barrel, the flash hider
    gun.cyl_z('jacket', 0, 1.62, 0.42, 0.075, 0.36, 'dark', n=4)
    for z in (0.29, 0.37, 0.45, 0.53):
        gun.b(-0.078, 0.078, 1.6, 1.64, z - 0.02, z + 0.02, 'black')  # cooling holes
    gun.b(-0.02, 0.02, 1.69, 1.79, 0.3, 0.34, 'steel')                # handle posts
    gun.b(-0.02, 0.02, 1.69, 1.79, 0.48, 0.52, 'steel')
    gun.b(-0.025, 0.025, 1.79, 1.82, 0.28, 0.54, 'steel')             # handle grip
    gun.cyl_z('barrel', 0, 1.62, 1.0, 0.036, 1.12, 'dark', n=2)
    gun.cyl_z('flash', 0, 1.62, 1.56, 0.052, 0.08, 'black', n=2)
    gun.cyl_z('flash_tip', 0, 1.62, 1.61, 0.042, 0.03, 'dark', n=2)
    lift(tur, L)
    return root, Painter('defense_mg', 'olive')


def defense_cram():
    """Close-in defence gun of the base: a six-barrel 20 mm rotary cannon on a turntable, the tall white radome above
    it with the search antenna turning on top and the tracking radar in its face, an infrared camera at the side, the
    magazine drum and feed chute behind; an electronics cabinet with louvres, a power unit with cooling fins and
    cable runs on the skid."""
    root = Part('root')
    body = root.child('body')
    defense_base(body, 1.0, 0.22, 0.42, 1.15)
    body.b(0.45, 0.88, 0.28, 0.98, -0.7, -0.15, 'dark')               # electronics cabinet
    body.b(0.88, 0.9, 0.4, 0.86, -0.62, -0.23, 'steel')               # its door
    body.b(0.9, 0.92, 0.6, 0.66, -0.3, -0.26, 'black')                # handle
    for y in (0.46, 0.56, 0.66, 0.76):
        body.b(0.6, 0.8, y - 0.02, y + 0.02, -0.71, -0.7, 'black')    # louvres
    body.b(0.5, 0.84, 0.98, 1.02, -0.68, -0.18, 'steel')              # rain cap
    body.b(-0.88, -0.5, 0.28, 0.6, 0.3, 0.75, 'dark')                 # power unit
    for z in (0.36, 0.44, 0.52, 0.6, 0.68):
        body.b(-0.9, -0.88, 0.32, 0.56, z - 0.015, z + 0.015, 'steel')   # cooling fins
    body.b(-0.8, -0.72, 0.6, 0.72, 0.62, 0.7, 'black')                # exhaust stub
    body.b(-0.5, -0.42, 0.22, 0.28, 0.35, 0.45, 'black')              # cable to the pedestal
    body.b(0.42, 0.5, 0.22, 0.28, -0.5, -0.4, 'black')
    tur = root.child('turret', (0, 1.2, 0))
    tur.b(-0.56, 0.56, 1.12, 1.26, -0.56, 0.56, 'dark')               # turntable
    tur.b(-0.5, 0.5, 1.26, 1.32, -0.5, 0.5, 'paint')                  # deck
    tur.sym(0.38, 0.5, 1.26, 2.05, -0.38, 0.38, 'paint')              # yoke
    tur.sym(0.5, 0.52, 1.4, 1.9, -0.3, 0.3, 'dark')                   # yoke covers
    tur.cyl_x('trav_motor', -0.3, 1.42, -0.42, 0.08, 0.14, 'dark', n=3)   # training drive
    tur.cyl_x('elev_box', 0.56, 1.75, 0.1, 0.12, 0.08, 'dark', n=3)   # elevation gearbox
    gun = tur.child('gun', (0, 1.75, 0.1))
    gun.cyl_x('trunnion', 0, 1.75, 0.1, 0.1, 1.08, 'dark')
    gun.b(-0.36, 0.36, 1.45, 2.0, -0.55, 0.38, 'paint')               # gun mount
    gun.b(-0.37, 0.37, 1.55, 1.6, -0.5, 0.33, 'dark')                 # seam
    # magazine drum behind the gun, its feed and return chutes
    gun.cyl_z('drum', 0, 1.48, -0.78, 0.26, 0.52, 'paint', n=4)
    gun.cyl_z('drum_back', 0, 1.48, -1.05, 0.2, 0.04, 'dark', n=4)
    gun.cyl_z('drum_front', 0, 1.48, -0.51, 0.2, 0.04, 'dark', n=4)
    gun.b(0.2, 0.3, 1.5, 1.66, -0.55, -0.2, 'dark')                   # feed chute
    gun.b(-0.3, -0.2, 1.5, 1.66, -0.55, -0.2, 'dark')                 # return chute
    # breech housing and the barrel cluster: six barrels round a centre spindle, a mid clamp, the muzzle clamp
    gun.b(-0.2, 0.2, 1.52, 1.92, 0.38, 0.6, 'dark')
    gun.cyl_z('spindle', 0, 1.72, 1.05, 0.03, 1.2, 'black', n=2)
    for k in range(6):
        a = k * math.pi / 3
        gun.cyl_z(f'bbl{k}', 0.085 * math.cos(a), 1.72 + 0.085 * math.sin(a), 1.05, 0.026, 1.25, 'dark', n=2)
    gun.cyl_z('clamp_mid', 0, 1.72, 1.08, 0.13, 0.06, 'black', n=4)
    gun.cyl_z('clamp_front', 0, 1.72, 1.6, 0.13, 0.08, 'dark', n=4)
    gun.cyl_z('clamp_rear', 0, 1.72, 0.66, 0.14, 0.08, 'black', n=4)
    # the radome: a tall white cylinder with a rounded top, the tracking radar in a flat face at its front
    dome = gun.child('dome', (0, 2.45, -0.08), (90, 0, 0))
    dome.cyl_z('radome', 0, 2.45, -0.08, 0.42, 0.9, 'white', n=6)
    dome.cyl_z('radome_cap', 0, 2.45, -0.08 + 0.5, 0.32, 0.12, 'white', n=6)
    dome.cyl_z('radome_cap2', 0, 2.45, -0.08 - 0.5, 0.32, 0.12, 'white', n=6)
    dome.cyl_z('radome_band', 0, 2.45, -0.08 - 0.42, 0.43, 0.03, 'dark', n=6)
    gun.b(-0.24, 0.24, 2.1, 2.5, 0.3, 0.36, 'white')                  # tracking radar fairing
    gun.b(-0.2, 0.2, 2.14, 2.46, 0.36, 0.37, 'steel')
    gun.b(-0.12, 0.12, 2.0, 2.06, 0.28, 0.4, 'dark')                  # mount under the radome
    gun.b(0.4, 0.56, 2.08, 2.3, -0.1, 0.18, 'dark')                   # infrared camera
    gun.b(0.44, 0.52, 2.15, 2.23, 0.18, 0.19, 'glass')
    gun.b(0.36, 0.4, 2.14, 2.24, -0.02, 0.1, 'dark')                  # its bracket
    # the search antenna on top turns while the post is on watch
    rad = gun.child('radar', (0, 2.99, -0.08))
    rad.b(-0.06, 0.06, 2.99, 3.05, -0.14, -0.02, 'dark')              # pivot
    rad.b(-0.3, 0.3, 3.05, 3.17, -0.11, -0.05, 'white')               # antenna
    rad.b(-0.28, 0.28, 3.07, 3.15, -0.05, -0.04, 'dark')
    return root, Painter('defense_cram', 'grey')


def defense_sam():
    """Anti-aircraft missile battery of the base: two pods of four missiles either side of a sensor head with its
    day camera, infrared seeker window and laser rangefinder, a small surveillance radar turning on a mast above it,
    stiffening bands and lifting eyes on the pods; a control cabinet, a generator and cable runs on the skid."""
    root = Part('root')
    body = root.child('body')
    defense_base(body, 0.9, 0.22, 0.4, 1.05)
    body.b(-0.8, -0.45, 0.28, 0.8, -0.75, -0.3, 'dark')               # control box
    body.b(-0.82, -0.8, 0.36, 0.72, -0.7, -0.35, 'steel')             # its door
    for y in (0.42, 0.5, 0.58):
        body.b(-0.75, -0.5, y - 0.015, y + 0.015, -0.76, -0.75, 'black')   # louvres
    body.b(0.45, 0.82, 0.22, 0.55, 0.35, 0.8, 'paint')                # generator
    for z in (0.42, 0.52, 0.62, 0.72):
        body.b(0.82, 0.84, 0.28, 0.5, z - 0.015, z + 0.015, 'steel')
    body.b(0.55, 0.62, 0.55, 0.68, 0.7, 0.77, 'black')                # exhaust
    body.b(0.4, 0.46, 0.22, 0.27, 0.0, 0.4, 'black')                  # cable
    tur = root.child('turret', (0, 1.1, 0))
    tur.b(-0.52, 0.52, 1.02, 1.14, -0.52, 0.52, 'dark')               # turntable
    tur.sym(0.3, 0.42, 1.14, 1.75, -0.25, 0.25, 'paint')              # arms
    tur.sym(0.27, 0.3, 1.2, 1.6, -0.18, 0.18, 'dark')                 # arm stiffeners
    tur.cyl_x('elev_motor', -0.48, 1.42, -0.1, 0.08, 0.12, 'dark', n=3)
    tur.b(-0.4, 0.4, 1.14, 1.2, -0.48, -0.4, 'black')                 # cable loop at the back
    gun = tur.child('gun', (0, 1.55, 0.0))
    gun.cyl_x('trunnion', 0, 1.55, 0, 0.08, 1.0, 'dark')
    gun.b(-0.27, 0.27, 1.34, 1.82, -0.35, 0.42, 'paint')              # sensor head
    gun.b(-0.18, 0.18, 1.6, 1.76, 0.42, 0.44, 'glass')                # infrared seeker window
    gun.b(-0.2, 0.2, 1.58, 1.78, 0.42, 0.425, 'dark')
    gun.cyl_z('cam', -0.12, 1.46, 0.45, 0.05, 0.06, 'black', n=3)     # day camera
    gun.b(-0.145, -0.095, 1.435, 1.485, 0.48, 0.485, 'glass')
    gun.b(0.06, 0.16, 1.42, 1.5, 0.42, 0.46, 'dark')                  # laser rangefinder
    gun.b(0.09, 0.13, 1.445, 1.475, 0.46, 0.465, 'redlight')
    gun.b(-0.29, 0.29, 1.82, 1.85, -0.37, 0.46, 'dark')               # roof of the head
    gun.b(-0.04, 0.04, 1.85, 2.05, -0.1, -0.02, 'dark')               # radar mast
    rad = gun.child('radar', (0, 2.05, -0.06))
    rad.b(-0.05, 0.05, 2.05, 2.09, -0.11, -0.01, 'dark')
    rad.b(-0.24, 0.24, 2.09, 2.21, -0.04, 0.0, 'paint')               # antenna face
    rad.b(-0.22, 0.22, 2.1, 2.2, 0.0, 0.01, 'dark')
    gun.sym(0.45, 1.0, 1.25, 1.85, -0.85, 0.85, 'paint')              # missile pods
    gun.sym(0.44, 1.01, 1.23, 1.27, -0.87, 0.87, 'dark')              # pod frames
    gun.sym(0.44, 1.01, 1.83, 1.87, -0.87, 0.87, 'dark')
    for z in (-0.45, 0.0, 0.45):
        gun.sym(0.44, 1.01, 1.24, 1.86, z - 0.03, z + 0.03, 'dark')   # stiffening bands
    gun.sym(0.55, 0.61, 1.87, 1.93, -0.5, -0.4, 'dark')               # lifting eyes
    gun.sym(0.84, 0.9, 1.87, 1.93, 0.4, 0.5, 'dark')
    gun.sym(1.0, 1.02, 1.45, 1.65, -0.2, 0.2, 'black')                # umbilical boxes
    gun.sym(0.45, 1.0, 1.24, 1.25, 0.7, 0.75, 'white')                # stencil band
    gun.sym(0.42, 0.45, 1.45, 1.65, -0.15, 0.15, 'dark')              # pod mounts on the head
    for cx in (0.585, 0.865):
        for cy in (1.4, 1.7):
            gun.sym(cx - 0.1, cx + 0.1, cy - 0.1, cy + 0.1, 0.85, 0.87, 'black')   # tube covers
            gun.sym(cx - 0.06, cx + 0.06, cy - 0.06, cy + 0.06, 0.87, 0.88, 'white')
            gun.sym(cx - 0.08, cx + 0.08, cy - 0.08, cy + 0.08, -0.88, -0.87, 'black')   # rear blow-out discs
    gun.sym(0.45, 1.0, 1.25, 1.85, -0.88, -0.85, 'dark')              # rear covers
    return root, Painter('defense_sam', 'olive')


def defense_at():
    """Anti-tank missile post of the base: the launcher on a short pedestal with three braced legs behind a steel
    shield with a sight slit and side wings, the sight and thermal unit with its lens hood under the launch tube,
    the coolant bottle, grips at the back; spare missiles in their cases beside it."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.6, 0.6, 0, 0.15, -0.6, 0.6, 'steel')
    body.sym(0.48, 0.6, 0.15, 0.19, -0.6, 0.6, 'dark')               # edge rails
    L = DEFENSE_LIFT
    # a tall pedestal: the launcher looks over the sandbags and can point down below the wall
    body.b(-0.16, 0.16, 0.15, 0.72 + L, -0.16, 0.16, 'paint')        # pedestal
    body.b(-0.2, 0.2, 0.15, 0.22, -0.2, 0.2, 'dark')                 # foot flange
    body.b(-0.19, 0.19, 0.64 + L, 0.72 + L, -0.19, 0.19, 'dark')     # collar
    body.b(-0.18, 0.18, 0.7, 0.75, -0.18, 0.18, 'dark')              # band where the legs meet it
    body.b(-0.22, 0.22, 0.42, 0.52, -0.6, -0.36, 'steel')            # the gunner's step
    for k, (x, z) in enumerate(((-0.5, 0.45), (0.5, 0.45), (0, -0.55))):
        body.strut(f'leg{k}', (x * 0.3, 0.72, z * 0.3), (x, 0.15, z), 0.06, 'paint')
        body.b(x - 0.07, x + 0.07, 0.15, 0.18, z - 0.07, z + 0.07, 'dark')   # foot pads
    for k, z in enumerate((-0.48, -0.3)):
        body.b(-0.52, -0.12, 0.15, 0.32, z - 0.08, z + 0.08, 'can')  # spare missile cases
        body.b(-0.52, -0.12, 0.32, 0.34, z - 0.06, z + 0.06, 'dark')
        body.b(-0.36, -0.28, 0.34, 0.37, z - 0.02, z + 0.02, 'black')   # handles
        body.b(-0.53, -0.52, 0.2, 0.28, z - 0.03, z + 0.03, 'dark')     # latches
    body.b(0.2, 0.42, 0.15, 0.36, -0.45, -0.25, 'dark')              # battery box
    body.b(0.16, 0.2, 0.2, 0.24, -0.38, -0.3, 'black')               # its cable
    tur = root.child('turret', (0, 0.75, 0))
    tur.b(-0.19, 0.19, 0.7, 0.86, -0.19, 0.19, 'dark')               # head
    tur.b(-0.58, 0.58, 0.5, 1.38, 0.42, 0.47, 'paint')               # shield
    tur.sym(0.2, 0.58, 1.38, 1.42, 0.38, 0.47, 'dark')               # rolled top edge
    tur.b(-0.12, 0.12, 0.98, 1.06, 0.47, 0.48, 'black')              # sight slit
    tur.b(-0.14, 0.14, 1.06, 1.08, 0.47, 0.5, 'dark')                # slit hood
    for x in (-0.5, -0.2, 0.2, 0.5):
        for y in (0.58, 1.3):
            tur.b(x - 0.02, x + 0.02, y - 0.02, y + 0.02, 0.47, 0.485, 'dark')   # bolts
    for s in (1, -1):
        wing = tur.child(f'wing_{"r" if s > 0 else "l"}', (s * 0.58, 0.9, 0.44), (0, s * 30, 0))
        wing.b(s * 0.58 - (0.0 if s > 0 else 0.3), s * 0.58 + (0.3 if s > 0 else 0.0), 0.55, 1.3, 0.42, 0.46, 'paint')
    tur.b(-0.04, 0.04, 0.5, 0.86, 0.38, 0.42, 'dark')                # shield brace
    tur.sym(0.06, 0.1, 0.86, 1.0, -0.1, 0.1, 'dark')                 # cradle
    gun = tur.child('gun', (0, 1.05, 0.0))
    gun.b(-0.13, 0.13, 0.9, 1.08, -0.35, 0.28, 'dark')               # sight and thermal unit
    gun.b(-0.14, 0.14, 0.92, 1.06, -0.2, 0.0, 'paint')               # its housing band
    gun.cyl_z('lens', 0, 0.99, 0.32, 0.075, 0.08, 'black', n=3)      # lens hood
    gun.b(-0.06, 0.06, 0.93, 1.05, 0.36, 0.365, 'glass')
    gun.b(-0.06, 0.06, 0.92, 1.06, -0.4, -0.35, 'black')             # eyepiece
    gun.cyl_z('coolant', 0.18, 0.95, -0.15, 0.045, 0.3, 'steel', n=2)   # coolant bottle
    gun.sym(0.1, 0.14, 0.84, 0.94, -0.33, -0.28, 'black')            # grips
    gun.cyl_z('tube', 0, 1.2, 0.15, 0.1, 1.4, 'paint', n=4)          # launch tube
    for z in (-0.3, 0.15, 0.6):
        gun.cyl_z(f'tube_ring{int(z * 100)}', 0, 1.2, z, 0.108, 0.05, 'dark', n=4)
    gun.cyl_z('tube_front', 0, 1.2, 0.86, 0.11, 0.04, 'dark', n=4)
    gun.b(-0.07, 0.07, 1.13, 1.27, 0.88, 0.885, 'black')             # the bore
    gun.cyl_z('tube_back', 0, 1.2, -0.58, 0.125, 0.08, 'dark', n=4)  # rear flare
    gun.b(-0.03, 0.03, 1.31, 1.36, -0.05, 0.25, 'steel')             # carrying handle
    gun.b(-0.02, 0.02, 1.29, 1.31, -0.04, -0.01, 'steel')
    gun.b(-0.02, 0.02, 1.29, 1.31, 0.21, 0.24, 'steel')
    gun.b(-0.04, 0.04, 1.06, 1.11, -0.2, 0.1, 'dark')                # tube clamp to the sight
    lift(tur, L)
    return root, Painter('defense_at', 'olive')


def cruise_missile():
    """Ground-launched cruise missile of the base's silo, as it stands in the shaft and flies: a long grey body with
    an ogive nose and the dark seeker window, the turbofan's flush intake under the belly, the wings folded into the
    back until they swing out after the boost, four folding tail fins, and the solid booster behind it with its own
    fins and nozzle - thrown off once it has burnt out. Along +z (the nose); the axis lies at y = 0."""
    root = Part('root')
    body = root.child('body')
    R = 0.34
    # fuselage: the main tube and the nose in steps that taper to the seeker
    body.cyl_z('tube', 0, 0, 0.4, R, 5.6, 'paint', n=6)
    for i, (z, r, ln) in enumerate(((3.35, 0.32, 0.3), (3.62, 0.29, 0.25), (3.85, 0.25, 0.22), (4.05, 0.2, 0.2),
                                    (4.22, 0.14, 0.16), (4.34, 0.08, 0.1))):
        body.cyl_z(f'nose{i}', 0, 0, z, r, ln, 'white' if i < 3 else 'dark', n=6)
    body.b(-0.12, 0.12, 0.18, 0.3, 3.75, 4.0, 'glass')                     # seeker window (terrain camera)
    body.b(-0.2, 0.2, -0.34, -0.27, 3.0, 3.2, 'black')                     # radar altimeter antennas
    # stencils and panel lines
    for z in (-2.0, -0.6, 0.9, 2.3):
        for sx in (1, -1):
            body.b(*sorted((sx * 0.335, sx * 0.345)), -0.2, 0.2, z - 0.02, z + 0.02, 'dark')   # section joints
    body.b(-0.36, -0.345, -0.05, 0.05, 1.2, 2.6, 'black')                  # access panel lines
    body.b(0.345, 0.36, -0.05, 0.05, 1.2, 2.6, 'black')
    body.b(-0.08, 0.08, R - 0.01, R + 0.01, -1.5, 1.8, 'dark')             # wing well along the back
    body.b(-0.3, -0.26, 0.12, 0.22, 2.6, 2.75, 'orange')                   # lifting point markings
    body.b(0.26, 0.3, 0.12, 0.22, 2.6, 2.75, 'orange')
    body.b(-0.18, 0.18, 0.31, 0.35, 2.85, 2.95, 'tip')                     # yellow band: live warhead
    # turbofan: the flush intake under the belly, the tail cone and the exhaust
    body.b(-0.16, 0.16, -0.46, -0.3, -1.6, -0.6, 'paint')
    body.b(-0.12, 0.12, -0.44, -0.36, -0.62, -0.55, 'black')
    body.cyl_z('tail', 0, 0, -2.55, 0.26, 0.3, 'paint', n=6)
    body.cyl_z('nozzle', 0, 0, -2.78, 0.16, 0.16, 'dark', n=6)
    # tail fins: four, in an X
    for k in range(4):
        f = body.child(f'fin{k}', (0, 0, -2.3), (0, 0, 45 + 90 * k))
        f.b(-0.025, 0.025, R - 0.02, R + 0.42, -2.55, -2.05, 'paint')
        f.b(-0.03, 0.03, R + 0.38, R + 0.42, -2.6, -2.25, 'dark')
    # wings: folded into the back for the shaft, swung out for the flight (the renderer turns them)
    for s, n in ((1, 'wing_r'), (-1, 'wing_l')):
        w = root.child(n, (0, 0.33, 0.6))
        x0, x1 = sorted((s * 0.04, s * 1.75))
        w.b(x0, x1, 0.32, 0.36, 0.35, 0.85, 'paint')
        w.b(*sorted((s * 1.55, s * 1.75)), 0.31, 0.37, 0.3, 0.85, 'dark')   # tip
    # the solid booster: its own tube, fins, nozzle and the ring that joins it to the missile
    bo = root.child('booster')
    bo.cyl_z('bst_ring', 0, 0, -2.95, R + 0.03, 0.12, 'dark', n=6)
    bo.cyl_z('bst_tube', 0, 0, -3.75, R + 0.02, 1.5, 'black', n=6)
    bo.cyl_z('bst_nozzle', 0, 0, -4.62, 0.22, 0.25, 'steel', n=6)
    bo.cyl_z('bst_bell', 0, 0, -4.8, 0.27, 0.12, 'dark', n=6)
    for k in range(4):
        f = bo.child(f'bst_fin{k}', (0, 0, -4.2), (0, 0, 90 * k))
        f.b(-0.03, 0.03, R, R + 0.32, -4.45, -3.95, 'black')
    # the exhaust flame behind the booster (shown while it burns) and the turbofan's glow
    fl = root.child('flame')
    fl.cyl_z('flame_core', 0, 0, -5.4, 0.2, 1.0, 'flame', n=4)
    fl.cyl_z('flame_tip', 0, 0, -6.2, 0.12, 0.7, 'amber', n=4)
    return root, Painter('cruise_missile', 'drone')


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
    # (hollow: the crew sits inside and looks out of the windows)
    side_win = [(0.42, 1.3, 1.86, 2.28), (-1.4, -0.6, 1.9, 2.25)]
    can = root.child('canopy')   # the windows: seen from inside they would only be in the way
    body.shell(-1.15, 1.15, 1.12, 2.45, -2.65, 1.45, 0.06, 'armor',
               {'right': side_win, 'left': side_win, 'front': [(-1.05, 1.05, 1.78, 2.39, False)],
                'back': [(-0.24, 0.24, 1.85, 2.15, False)]}, glass_part=can)
    body.b(-1.12, 1.12, 2.45, 2.52, -2.6, 1.4, 'armor')               # roof
    # windscreen frame: top and bottom rails, the posts at the sides and in the middle
    body.beam('cab_front_t', -1.15, 1.15, (1.45, 2.45), (1.49, 2.36), 0.1, 'armor')
    body.beam('cab_front_b', -1.15, 1.15, (1.74, 1.81), (1.78, 1.72), 0.1, 'armor')
    for x0, x1 in ((-1.15, -1.0), (-0.06, 0.06), (1.0, 1.15)):
        body.beam(f'cab_post{int(x0 * 10)}', x0, x1, (1.45, 2.45), (1.78, 1.72), 0.1, 'armor')
    # inside: dashboard, steering wheel, the backs of the front seats
    body.b(-1.08, 1.08, 1.6, 1.92, 1.2, 1.4, 'dark')
    body.b(-0.68, -0.32, 1.84, 2.1, 1.12, 1.16, 'black')
    body.b(-0.54, -0.46, 1.8, 1.9, 1.16, 1.22, 'black')
    for x in (-0.5, 0.5):
        body.b(x - 0.26, x + 0.26, 1.2, 2.05, 0.5, 0.6, 'dark')
    can.beam('screen_l', -1.0, -0.06, (1.51, 2.4), (1.8, 1.8), 0.05, 'glass')
    can.beam('screen_r', 0.06, 1.0, (1.51, 2.4), (1.8, 1.8), 0.05, 'glass')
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
    for z in (0.25, 1.19):
        body.sym(1.15, 1.21, 1.06, 1.35, z, z + 0.06, 'dark')          # step brackets
    body.sym(1.15, 1.18, 1.2, 1.8, 0.3, 1.38, 'armor')
    body.sym(1.18, 1.22, 1.6, 1.66, 0.4, 0.6, 'dark')                 # door handles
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
    gun.b(-0.5, 0.5, 2.9, 2.98, -0.45, -0.25, 'dark')                 # cradle joining the guns and the sight
    tur.b(-0.08, 0.08, 2.74, 2.9, -0.4, -0.15, 'dark')                # trunnion post
    # ---- upgrades
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, -0.92, 2.52, 1.15, -1, 'smk_l')
    smoke_dischargers(smoke, 0.92, 2.52, 0.85, 1, 'smk_r')
    lamp = root.child('upg_light')
    lamp.b(0.7, 0.8, 2.52, 2.76, 1.3, 1.4, 'dark')
    lamp.cyl_z('lamp_body', 0.75, 2.85, 1.42, 0.1, 0.22, 'dark', n=4)
    lamp.b(0.67, 0.83, 2.77, 2.93, 1.53, 1.55, 'light')
    slat = root.child('upg_slat')
    slat_sides(slat, 1.46, 1.38, 1.2, 2.3, -2.55, 0.2, bars=5, posts=5)
    cans = root.child('upg_fuel')
    jerrycans(cans, 0.1, 2.52, -2.62, 3, 'x', 1)
    bar = root.child('upg_bullbar')
    bullbar(bar, 1.05, 0.98, 1.75, 2.98)
    return root, Painter('mrap', 'tan')


def fennek():
    """Fennek: low four-wheeled scout car, sloped nose, remote grenade launcher, telescopic sensor mast."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.66, 0.66, 0.36, 0.98, -2.35, 2.2, 'armor')              # lower hull between the wheels
    body.b(-1.02, 1.02, 0.98, 1.6, -2.4, 0.9, 'armor')                # upper hull
    body.b(-1.02, 1.02, 0.98, 1.2, 0.9, 2.2, 'armor')
    body.beam('glacis', -1.02, 1.02, (0.9, 1.6), (2.4, 1.18), 0.1, 'armor')
    body.wedge(-1.0, 1.0, (0.9, 1.6), (2.4, 1.18), 1.2, 'armor', n=10)  # closed sides under the glacis
    body.beam('nose', -0.9, 0.9, (2.42, 1.2), (2.55, 0.62), 0.1, 'armor')
    body.b(-0.9, 0.9, 0.62, 1.2, 2.2, 2.44, 'armor')                  # behind the nose plate
    can = root.child('canopy')
    can.beam('ws_l', -0.85, -0.05, (0.95, 1.66), (1.4, 1.53), 0.04, 'glass')
    can.beam('ws_r', 0.05, 0.85, (0.95, 1.66), (1.4, 1.53), 0.04, 'glass')
    can.sym(1.02, 1.04, 1.24, 1.48, -0.3, 0.75, 'glass')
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
    tur.b(-0.52, 0.52, 1.72, 1.78, -0.05, 0.25, 'paint')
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
    cans = root.child('upg_fuel')
    jerrycans(cans, -1.26, 1.0, -1.95, 2, 'z', -1)
    jerrycans(cans, 1.26, 1.0, -1.95, 2, 'z', 1)
    bar = root.child('upg_bullbar')
    bullbar(bar, 0.95, 0.55, 1.2, 2.56)
    return root, Painter('fennek', 'nato')


def wiesel():
    """Wiesel 1: tiny tracked weapons carrier - low boxy hull, engine front right, driver front left, 20 mm cannon
    on a raised open mount over the rear."""
    root = Part('root')
    body = root.child('body')
    running_gear(root, body, 0.6, 0.9, [-0.78, -0.12, 0.54], 0.21, 0.23,
                 drive=(1.32, 0.47, 0.2), idler=(-1.42, 0.38, 0.19), rear_drive=False)
    body.b(-0.6, 0.6, 0.2, 0.74, -1.62, 1.3, 'paint')                 # lower hull between the tracks
    body.b(-0.92, 0.92, 0.72, 1.12, -1.78, 0.95, 'armor')             # upper hull over the tracks
    body.beam('glacis', -0.92, 0.92, (0.95, 1.12), (1.62, 0.74), 0.08, 'armor')
    body.wedge(-0.9, 0.9, (0.95, 1.12), (1.62, 0.74), 0.72, 'armor', n=6)  # closed sides under the glacis
    body.beam('nose', -0.6, 0.6, (1.62, 0.76), (1.5, 0.26), 0.08, 'armor')
    body.b(-0.6, 0.6, 0.26, 0.74, 1.3, 1.52, 'paint')                 # behind the nose plate
    body.sym(0.6, 0.92, 0.72, 0.77, 0.95, 1.78, 'paint')              # front mudguards
    body.b(-0.92, 0.92, 0.72, 1.12, -1.8, -1.78, 'armor')             # rear plate
    # driver's hatch with periscopes front left, engine deck with grilles front right
    body.b(-0.75, -0.15, 1.12, 1.17, 0.25, 0.85, 'paint')
    for i in range(3):
        x = -0.68 + i * 0.18
        body.b(x, x + 0.12, 1.12, 1.2, 0.85, 0.9, 'glass')
    for i in range(5):
        z = 0.2 + i * 0.14
        body.b(0.12, 0.82, 1.12, 1.14, z, z + 0.07, 'black')
    body.b(0.7, 0.82, 0.8, 1.0, 0.95, 1.05, 'dark')                   # exhaust pot
    body.sym(0.55, 0.78, 0.86, 0.98, 1.4, 1.44, 'light')              # headlights on the glacis
    body.sym(0.6, 0.74, 0.8, 0.86, 1.43, 1.46, 'amber')
    body.sym(0.62, 0.82, 0.95, 1.05, -1.82, -1.8, 'redlight')
    body.b(-0.9, -0.86, 1.12, 2.3, -1.6, -1.56, 'dark')               # antenna
    body.sym(0.92, 1.0, 0.85, 1.1, -1.5, -0.4, 'can')                 # stowage bins on the sides
    body.b(-0.5, 0.5, 1.12, 1.26, -1.75, -1.3, 'canvas')              # tarp and kit on the rear deck
    body.b(0.45, 0.75, 1.12, 1.32, -1.75, -1.45, 'can')               # jerry can
    body.sym(0.35, 0.55, 0.22, 0.32, 1.45, 1.6, 'dark')               # towing eyes
    # gun mount: a ring on the roof, a pedestal and the cannon on top, open to the sky
    tc = (0, 1.15, -0.55)
    tur = root.child('turret', tc)
    tur.b(-0.42, 0.42, 1.12, 1.2, -0.95, -0.15, 'paint')              # ring
    tur.b(-0.18, 0.18, 1.2, 1.5, -0.7, -0.35, 'armor')                # pedestal
    tur.b(-0.4, -0.18, 1.2, 1.56, -0.75, -0.2, 'armor')               # gunner's shield, left
    tur.b(-0.42, -0.38, 1.56, 1.7, -0.6, -0.35, 'glass')              # sight
    gp = (0, 1.62, -0.35)
    gun = tur.child('gun', gp)
    gun.b(-0.13, 0.13, 1.5, 1.76, -0.85, 0.05, 'armor')               # cannon cradle and receiver
    gun.b(0.13, 0.38, 1.48, 1.72, -0.75, -0.2, 'dark')                # ammunition box
    gun.b(-0.08, 0.08, 1.76, 1.82, -0.7, -0.1, 'dark')
    rec = gun.child('recoil', gp)
    rec.cyl_z('ac_barrel', 0, 1.63, 1.05, 0.035, 2.0, 'dark', n=4)
    rec.cyl_z('ac_jacket', 0, 1.63, 0.22, 0.06, 0.35, 'dark', n=4)
    rec.b(-0.06, 0.06, 1.57, 1.69, 2.0, 2.12, 'dark')                 # muzzle brake
    rec.b(-0.07, 0.07, 1.6, 1.66, 2.02, 2.1, 'black')
    # ---- upgrades
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -0.92, 0.92, 1.26, -1.78, -1.0, 11, drape=0.3)
    camo_net(camo, 'camo_front', -0.92, 0.92, 1.14, 0.3, 0.95, 12, drape=0.25)
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, -0.8, 1.12, 0.1, -1, 'smk_l')
    smoke_dischargers(smoke, 0.8, 1.12, -0.1, 1, 'smk_r')
    eng = root.child('upg_engine')
    eng.b(0.2, 0.84, 1.12, 1.36, -0.05, 0.22, 'paint')                # filter box on the engine deck
    eng.b(0.25, 0.79, 1.36, 1.39, 0.0, 0.17, 'black')
    eng.cyl_z('pp_ex', 0.76, 0.9, 1.15, 0.08, 0.25, 'dark', n=4)
    cans = root.child('upg_fuel')
    jerrycans(cans, -0.6, 0.62, -1.8, 3, 'x', -1)
    return root, Painter('wiesel', 'nato')


def stryker_mgs():
    """Stryker MGS: 8x8 hull with sloped nose, low unmanned turret with a 105 mm gun and autoloader bustle."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.85, 0.85, 0.42, 1.15, -3.3, 2.9, 'armor')               # lower hull between the wheels
    body.b(-1.36, 1.36, 1.15, 2.0, -3.45, 2.6, 'armor')
    body.b(-1.3, 1.3, 2.0, 2.08, -3.35, 2.5, 'armor')
    body.beam('glacis', -1.36, 1.36, (2.6, 2.0), (3.5, 1.32), 0.1, 'armor')
    body.beam('nose', -1.0, 1.0, (3.5, 1.32), (3.1, 0.5), 0.1, 'armor')
    body.wedge(-1.34, 1.34, (2.6, 2.0), (3.5, 1.32), 1.35, 'armor')
    body.wedge(-0.98, 0.98, (3.1, 0.5), (3.5, 1.32), 1.16, 'armor', above=True)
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
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_front', -1.3, 1.3, 2.1, 1.05, 2.55, 41, drape=0.35)
    camo_t = tur.child('upg_camo_t')
    camo_net(camo_t, 'camo_turret', -0.8, 0.8, 2.62, -2.4, 0.3, 42, drape=0.3)
    lamp = tur.child('upg_light')
    searchlight(lamp, 'lamp_body', -0.6, 2.84, 0.3)
    cans = root.child('upg_fuel')
    jerrycans(cans, 0.55, 2.08, -3.3, 2, 'x', 1)
    jerrycans(cans, -0.97, 2.08, -3.3, 2, 'x', 1)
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
    body.wedge(-1.58, 1.58, (2.2, 1.42), (3.2, 1.0), 0.98, 'armor')
    body.wedge(-0.98, 0.98, (2.6, 0.3), (3.2, 1.0), 1.0, 'paint', above=True)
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
    eng = root.child('upg_engine')                                   # filter boxes on the rear plate, big outlets
    eng.sym(0.95, 1.45, 0.9, 1.36, -3.62, -3.28, 'paint')
    eng.sym(1.0, 1.4, 1.36, 1.4, -3.57, -3.33, 'black')
    eng.sym(1.02, 1.38, 1.0, 1.04, -3.64, -3.62, 'black')
    eng.cyl_z('pp_exl', -0.7, 1.15, -3.52, 0.11, 0.3, 'dark', n=4)
    eng.cyl_z('pp_exr', 0.7, 1.15, -3.52, 0.11, 0.3, 'dark', n=4)
    cans = root.child('upg_fuel')
    jerrycans(cans, -1.62, 0.9, -2.9, 3, 'z', -1)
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
    body.wedge(-1.68, 1.68, (2.6, 1.48), (3.55, 1.05), 1.03, 'armor')
    body.wedge(-1.06, 1.06, (2.9, 0.3), (3.55, 1.06), 1.05, 'paint', above=True)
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
    smoke = tur.child('upg_smoke')
    smoke_dischargers(smoke, -1.66, 2.5, 0.3, -1, 'smk_l')
    smoke_dischargers(smoke, 1.66, 2.5, 0.3, 1, 'smk_r')
    eng = root.child('upg_engine')
    air_filters(eng, 'pp', 1.3, 1.66, 1.48, 1.95, 2.45)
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
    # (hollow: the crew of three looks out through the sloped front windows)
    side_win = [(1.35, 2.35, 1.85, 2.3)]
    can = root.child('canopy')
    body.shell(-1.5, 1.5, 0.98, 2.55, 0.9, 2.6, 0.07, 'armor', {'right': side_win, 'left': side_win}, open_faces=('front',),
               glass_part=can)
    A, B = (2.6, 2.55), (3.2, 1.3)
    at = lambda t: (A[0] + (B[0] - A[0]) * t, A[1] + (B[1] - A[1]) * t)
    body.beam('cab_front_t', -1.5, 1.5, A, at(0.1), 0.1, 'armor')
    body.beam('cab_front_b', -1.5, 1.5, at(0.5), B, 0.1, 'armor')
    for x0, x1 in ((-1.5, -1.3), (-0.48, -0.4), (0.4, 0.48), (1.3, 1.5)):
        body.beam(f'cab_post{int(x0 * 10)}', x0, x1, A, B, 0.1, 'armor')
    for k in range(6):                                                   # cheeks beside the slope
        z = 2.6 + k * 0.1
        body.sym(1.43, 1.5, 1.3, 2.55 - (z + 0.05 - 2.6) / 0.6 * 1.25, z, z + 0.1, 'armor')
    body.b(-1.5, 1.5, 0.98, 1.3, 2.6, 3.2, 'armor')
    for x0, x1 in ((-1.3, -0.48), (-0.4, 0.4), (0.48, 1.3)):
        can.beam(f'win{int(x0 * 10)}', x0, x1, (2.714, 2.451), (2.954, 1.951), 0.04, 'glass')
    body.b(-1.43, 1.43, 1.3, 1.75, 2.6, 2.95, 'dark')                     # dashboard
    body.b(-0.78, -0.42, 1.75, 2.0, 2.5, 2.54, 'black')                  # steering wheel
    body.b(-1.45, 1.45, 2.55, 2.62, 0.95, 2.55, 'paint')
    body.b(-1.1, -0.5, 2.62, 2.68, 1.3, 1.9, 'armor')
    body.b(0.5, 1.1, 2.62, 2.68, 1.3, 1.9, 'armor')
    body.sym(1.1, 1.4, 1.5, 1.66, 3.05, 3.12, 'light')
    body.beam('lower_glacis', -1.0, 1.0, (2.76, 0.3), (3.22, 1.0), 0.1, 'armor')
    body.wedge(-0.98, 0.98, (2.76, 0.3), (3.22, 1.0), 0.98, 'armor', n=6, above=True)
    body.b(-1.0, 1.0, 0.4, 0.6, 3.0, 3.3, 'dark')
    body.b(1.5, 1.62, 1.6, 2.4, 1.55, 1.67, 'dark')                    # exhaust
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
    arm = root.child('upg_armor')
    cab_armor(arm, 1.55, 1.05, 1.8, 1.0, 2.55)
    for k, t in enumerate((0.3, 0.5, 0.7, 0.88)):                    # grille over the sloped windows
        z, y = 2.6 + 0.6 * t, 2.55 - 1.25 * t
        arm.b(-1.42, 1.42, y - 0.02, y + 0.02, z + 0.07, z + 0.11, 'dark')
    arm.sym(0.0, 0.04, 1.5, 2.45, 2.75, 3.05, 'dark')
    smoke = root.child('upg_smoke')
    smoke_dischargers(smoke, -1.7, 1.95, 2.5, -1, 'smk_l')
    smoke_dischargers(smoke, 1.7, 1.95, 2.5, 1, 'smk_r')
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
    body.wedge(-1.56, 1.56, (2.7, 2.52), (3.3, 1.79), 1.7, 'armor', n=6)
    body.wedge(-1.4, 1.4, (3.3, 1.79), (3.85, 1.12), 1.15, 'armor', n=6)
    body.wedge(-1.38, 1.38, (3.35, 0.42), (3.85, 1.14), 1.15, 'armor', n=6, above=True)
    body.beam('trim_vane', -1.45, 1.45, (2.95, 2.3), (3.7, 1.38), 0.05, 'paint')
    body.sym(1.2, 1.45, 1.6, 1.8, 3.2, 3.26, 'light')
    # driver's cupola with vision blocks, commander behind him
    body.shell(-1.25, -0.55, 2.5, 2.82, 1.7, 2.3, 0.06, 'armor', open_faces=('top', 'floor'))
    for k in range(4):
        body.b(-1.2 + k * 0.17, -1.08 + k * 0.17, 2.6, 2.74, 2.3, 2.32, 'glass')
    body.b(-1.2, -0.6, 2.76, 3.36, 1.64, 1.7, 'dark')                 # hatch lid, open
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
    lamp.b(-1.15, -1.05, 2.42, 2.52, 2.4, 2.5, 'dark')
    lamp.b(-1.15, -1.05, 2.5, 2.52, 2.4, 2.5, 'dark')
    lamp.cyl_z('lamp_body', -1.1, 2.6, 2.5, 0.1, 0.22, 'dark', n=4)
    lamp.b(-1.18, -1.02, 2.52, 2.68, 2.61, 2.63, 'light')
    slat = root.child('upg_slat')
    slat_sides(slat, 1.66, 1.58, 1.1, 2.4, -3.5, 2.1, bars=5, posts=7)
    camo = root.child('upg_camo')
    camo_net(camo, 'camo_deck', -1.56, 1.56, 2.6, -3.6, -0.7, 51, drape=0.4)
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
    root.child('canopy').beam('screen', -0.55, 0.55, (0.45, 1.45), (0.25, 1.78), 0.04, 'glass')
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
    cans = root.child('upg_fuel')
    jerrycans(cans, 0.8, 0.75, -2.6, 3, 'z', 1)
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
    # old tyres hung over the side as fenders, on ropes from the cap rail
    for k, z in enumerate((-2.85, -1.15, 0.55, 2.25)):
        for sg in (-1, 1):
            sd = 'r' if sg > 0 else 'l'
            body.cyl_x(f'fender_{sd}{k}', sg * 1.65, 1.08, z, 0.25, 0.14, 'tire', n=4)
            body.b(*sorted((sg * 1.6, sg * 1.63)), 1.32, 2.04, z - 0.02, z + 0.02, 'canvas')
            body.b(*sorted((sg * 1.35, sg * 1.63)), 2.0, 2.04, z - 0.02, z + 0.02, 'canvas')
    # mooring cleats on the cap rail, bow and amidships
    for z in (-1.9, 0.0, 3.0):
        body.sym(1.29, 1.47, 2.0, 2.05, z - 0.14, z + 0.14, 'dark')
        body.sym(1.33, 1.43, 2.05, 2.12, z - 0.2, z + 0.2, 'dark')
    # stern mast behind the helm: masthead light, the side lights on a crossbar, a whip antenna
    body.b(1.12, 1.18, 1.33, 3.3, -3.18, -3.12, 'dark')
    body.b(0.86, 1.44, 3.0, 3.05, -3.17, -3.13, 'dark')
    body.b(1.1, 1.2, 3.3, 3.4, -3.2, -3.1, 'light')
    body.b(1.4, 1.46, 2.94, 3.06, -3.18, -3.12, 'green')
    body.b(0.84, 0.9, 2.94, 3.06, -3.18, -3.12, 'redlight')
    body.b(1.34, 1.36, 3.05, 3.95, -3.16, -3.14, 'black')
    body.b(1.06, 1.24, 3.08, 3.16, -3.2, -3.1, 'dark')                # horn
    # life ring on the transom
    for (x0, x1, y0, y1) in ((-0.3, 0.3, 1.62, 1.72), (-0.3, 0.3, 1.08, 1.18), (-0.3, -0.2, 1.18, 1.62), (0.2, 0.3, 1.18, 1.62)):
        body.b(x0, x1, y0, y1, -3.74, -3.68, 'orange')
    for (x0, x1) in ((-0.3, -0.2), (0.2, 0.3)):
        body.b(x0, x1, 1.36, 1.44, -3.75, -3.74, 'white')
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
    cans = root.child('upg_fuel')
    jerrycans(cans, 1.25, 0.55, -1.2, 4, 'z', -1)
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
    body.b(-0.03, 0.03, 1.18, 1.5, 0.6, 0.75, 'dark')                 # antennas
    body.b(-0.03, 0.03, 1.18, 1.35, -1.2, -1.1, 'dark')
    body.b(-0.04, 0.04, 0.82, 0.88, 2.72, 3.05, 'dark')               # pitot probe
    body.sym(0.25, 0.27, 0.75, 0.82, 1.7, 1.9, 'glass')               # nose camera windows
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
    prop.b(-0.07, 0.07, 0.77, 0.91, -2.58, -2.4, 'dark')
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
        body.b(x - 0.03, x + 0.03, 0.56, 0.94, 0.0, 0.4, 'dark')
        m = root.child('msl_%d' % i)
        m.cyl_z('msl_%d_body' % i, x, 0.52, 0.2, 0.06, 0.95, 'can', n=4)
        m.b(x - 0.05, x + 0.05, 0.47, 0.57, 0.67, 0.72, 'dark')
        m.b(x - 0.14, x + 0.14, 0.51, 0.53, -0.22, -0.12, 'dark')
        m.b(x - 0.01, x + 0.01, 0.38, 0.66, -0.22, -0.12, 'dark')
    return scale_vehicle(root, PREDATOR_K), Painter('predator', 'drone')


def fpv_drone():
    """Small FPV quadcopter: a carbon X frame with the battery strapped on top, four motors with two-blade props,
    the camera tilted up in the nose cage, an antenna at the back and short landing legs."""
    root = Part('root')
    body = root.child('body')
    body.b(-0.1, 0.1, 0.09, 0.12, -0.16, 0.16, 'black')               # bottom plate
    body.b(-0.08, 0.08, 0.17, 0.19, -0.13, 0.13, 'black')             # top plate
    for x in (-0.07, 0.07):
        for z in (-0.11, 0.11):
            body.b(x - 0.008, x + 0.008, 0.12, 0.17, z - 0.008, z + 0.008, 'steel')   # standoffs
    body.b(-0.05, 0.05, 0.12, 0.165, -0.09, 0.07, 'dark')             # flight controller stack
    body.b(-0.055, 0.055, 0.19, 0.26, -0.1, 0.08, 'paint')            # battery
    body.b(-0.058, 0.058, 0.205, 0.215, -0.04, -0.02, 'black')        # strap
    body.b(-0.02, 0.02, 0.26, 0.27, -0.06, 0.02, 'amber')             # battery label
    # camera in its cage at the nose, tilted up for fast forward flight
    cam = body.child('camera', (0, 0.145, 0.15), (-20, 0, 0))
    cam.b(-0.035, 0.035, 0.11, 0.18, 0.12, 0.18, 'dark')
    cam.b(-0.022, 0.022, 0.123, 0.167, 0.18, 0.2, 'black')
    cam.b(-0.014, 0.014, 0.131, 0.159, 0.2, 0.203, 'glass')
    body.sym(0.04, 0.05, 0.11, 0.19, 0.14, 0.18, 'black')             # cage sides
    # antenna and status lights
    body.strut('antenna', (0, 0.2, -0.12), (0, 0.33, -0.2), 0.012, 'black')
    body.b(-0.012, 0.012, 0.33, 0.345, -0.212, -0.188, 'redlight')
    body.b(-0.03, 0.03, 0.1, 0.11, -0.17, -0.16, 'green')
    # arms out to the motors, motors and props (lift_0..3 turn with the rotor)
    for i, (sx, sz) in enumerate(((1, 1), (-1, 1), (-1, -1), (1, -1))):
        mx, mz = sx * 0.29, sz * 0.27
        body.strut('arm_%d' % i, (sx * 0.06, 0.105, sz * 0.08), (mx, 0.105, mz), 0.035, 'black')
        body.b(mx - 0.035, mx + 0.035, 0.12, 0.17, mz - 0.035, mz + 0.035, 'dark')
        body.b(mx - 0.028, mx + 0.028, 0.17, 0.18, mz - 0.028, mz + 0.028, 'steel')
        body.strut('leg_%d' % i, (mx - sx * 0.03, 0.09, mz - sz * 0.03), (mx - sx * 0.03, 0.0, mz - sz * 0.03), 0.02, 'black')
        lift = root.child('lift_%d' % i, (mx, 0.19, mz))
        lift.b(mx - 0.012, mx + 0.012, 0.18, 0.2, mz - 0.012, mz + 0.012, 'steel')
        blade = 'amber' if i < 2 else 'dark'                           # bright props at the front for orientation
        lift.b(mx - 0.17, mx + 0.17, 0.188, 0.196, mz - 0.022, mz + 0.022, blade)
    return root, Painter('fpv_drone', 'olive')


def v22():
    """V-22 Osprey: a boxy fuselage with a hollow cabin (troop benches along the walls) and the flight deck in the
    nose, sponsons for the main gear, a high wing on top with an engine nacelle at each tip that swings from straight
    up (helicopter) to forward (aeroplane), three-blade proprotors, the twin-fin tail over an upswept rear fuselage
    and the cargo ramp under it with a ramp gun."""
    root = Part('root')
    body = root.child('body')
    can = root.child('canopy')
    X, Y0, Y1, Z0, Z1 = 0.5, 0.42, 1.32, -1.55, 1.75
    # cabin shell: belly, floor, walls, roof with chamfered upper edges
    body.b(-X + 0.08, X - 0.08, Y0, Y0 + 0.05, Z0, Z1, 'paint')
    body.b(-X + 0.04, X - 0.04, Y0 + 0.05, Y0 + 0.07, Z0, Z1, 'cockpit')
    body.b(-X + 0.1, X - 0.1, Y1 - 0.05, Y1, Z0, 2.0, 'paint')
    body.b(-X + 0.04, X - 0.04, Y1 - 0.07, Y1 - 0.05, Z0, Z1, 'cockpit')
    for sg in (-1, 1):
        a, b = sorted((sg * X, sg * (X - 0.04)))
        body.b(a, b, Y0 + 0.08, Y1 - 0.1, Z0, Z1, 'paint')
        a, b = sorted((sg * (X - 0.1), sg * (X - 0.02)))
        body.b(a, b, Y1 - 0.1, Y1 - 0.03, Z0, 2.0, 'paint')                 # upper chamfer
        body.b(a, b, Y0 + 0.02, Y0 + 0.08, Z0, Z1, 'paint')                 # lower chamfer
        a, b = sorted((sg * (X - 0.04), sg * (X - 0.06)))
        body.b(a, b, Y0 + 0.08, Y1 - 0.1, Z0, Z1, 'cockpit')                # lining
        # cabin windows (small, dark) and the crew door on the right, forward
        for z in (1.2, 0.5, -0.2, -0.9):
            a, b = sorted((sg * X, sg * (X + 0.005)))
            body.b(a, b, 0.95, 1.07, z, z + 0.14, 'glass')
        # sponsons with the main gear and fuel
        a, b = sorted((sg * 0.48, sg * 0.8))
        body.oct(a, b, 0.36, 0.82, -0.75, 0.75, 0.1, 'paint')
        a, b = sorted((sg * 0.6, sg * 0.8))
        body.b(a, b, 0.6, 0.66, 0.75, 0.95, 'paint')
    body.b(0.5, 0.505, 0.5, 1.15, 1.35, 1.65, 'dark')                       # crew door outline
    # troop benches along both walls, the backs against the lining
    for sg in (-1, 1):
        a, b = sorted((sg * 0.3, sg * 0.44))
        body.b(a, b, 0.5, 0.53, -1.0, 1.25, 'seat')
        a, b = sorted((sg * 0.43, sg * 0.46))
        body.b(a, b, 0.53, 0.78, -1.0, 1.25, 'seat')
        for z in (-0.95, 0.15, 1.2):
            body.b(a, b, 0.47, 0.5, z, z + 0.04, 'steel')
    # bulkhead to the flight deck with its doorway
    for sg in (-1, 1):
        a, b = sorted((sg * 0.16, sg * (X - 0.04)))
        body.b(a, b, Y0 + 0.07, Y1 - 0.07, 1.72, 1.75, 'cockpit')
    body.b(-0.16, 0.16, 1.05, Y1 - 0.07, 1.72, 1.75, 'cockpit')
    # flight deck: sides, floor, nose, windscreen sloping down to the nose
    for sg in (-1, 1):
        a, b = sorted((sg * X, sg * (X - 0.04)))
        body.b(a, b, Y0 + 0.08, 0.83, Z1, 2.35, 'paint')
        a, b = sorted((sg * (X - 0.02), sg * (X - 0.08)))
        body.b(a, b, Y0 + 0.02, Y0 + 0.08, Z1, 2.35, 'paint')
        body.side_window(can, sg * X, sg, 1.8, 2.15, 0.86, 1.22)
        a, b = sorted((sg * X, sg * (X - 0.04)))
        body.b(a, b, 0.83, 0.86, Z1, 2.35, 'paint')
        body.b(a, b, 1.22, Y1 - 0.1, Z1, 2.0, 'paint')
        body.b(a, b, 0.86, 1.22, 2.15, 2.35, 'paint')
        body.b(a, b, 0.86, 1.22, Z1, 1.8, 'paint')
    body.b(-X + 0.08, X - 0.08, Y0, Y0 + 0.05, Z1, 2.35, 'paint')
    body.b(-X + 0.04, X - 0.04, Y0 + 0.05, Y0 + 0.07, Z1, 2.35, 'cockpit')
    panes = [(-0.44, -0.03, 0.08, 0.9), (0.03, 0.44, 0.08, 0.9)]
    body.glazed(can, 'windscreen', -X + 0.02, X - 0.02, (2.0, Y1 - 0.02), (2.46, 0.86), 0.04, panes, 'paint')
    body.b(-X + 0.02, X - 0.02, Y0 + 0.02, 0.86, 2.38, 2.48, 'paint')
    body.oct(-0.4, 0.4, 0.48, 0.84, 2.45, 2.65, 0.1, 'paint')
    body.oct(-0.26, 0.26, 0.56, 0.84, 2.65, 2.78, 0.08, 'paint')                 # radome
    body.b(-0.02, 0.02, 0.7, 0.74, 2.78, 3.05, 'dark')                          # refuelling probe
    body.b(0.3, 0.34, 0.86, 0.9, 2.3, 2.95, 'dark')
    # flight deck inside: two seats, the panel with its displays, centre console
    for sx in (-0.24, 0.24):
        body.b(sx - 0.12, sx + 0.12, 0.47, 0.58, 1.9, 2.08, 'dark')
        body.b(sx - 0.12, sx + 0.12, 0.47, 0.88, 1.86, 1.9, 'dark')
        body.b(sx - 0.02, sx + 0.02, 0.47, 0.7, 2.2, 2.23, 'dark')
    body.beam('ipanel', -0.46, 0.46, (2.36, 0.8), (2.28, 0.64), 0.04, 'panel')
    for k, (a, b) in enumerate(((-0.42, -0.26), (-0.2, -0.04), (0.04, 0.2), (0.26, 0.42))):
        body.beam('mfd_%d' % k, a, b, (2.33, 0.78), (2.27, 0.67), 0.015, 'mfd')
    body.b(-0.06, 0.06, 0.47, 0.66, 1.95, 2.3, 'panel')
    # upswept rear fuselage over the ramp opening, closing in to the tail cone
    for k in range(6):
        z1 = Z0 - k * 0.16
        z0 = z1 - 0.16
        f = (k + 1) / 6
        yb = Y0 + 0.6 * f
        w = X - 0.12 * f
        for sg in (-1, 1):
            a, b = sorted((sg * w, sg * (w - 0.04)))
            body.b(a, b, yb, Y1 - 0.1, z0, z1, 'paint')
            a, b = sorted((sg * (w - 0.1), sg * (w - 0.02)))
            body.b(a, b, Y1 - 0.1, Y1 - 0.03, z0, z1, 'paint')
        body.b(-w + 0.1, w - 0.1, Y1 - 0.05, Y1, z0, z1, 'paint')
    body.oct(-0.3, 0.3, 1.0, 1.32, -2.51, -2.9, 0.08, 'paint')                 # tail cone
    body.oct(-0.18, 0.18, 1.08, 1.28, -2.9, -3.05, 0.05, 'paint')
    # cargo ramp: hinged at the cabin floor, it closes the opening up to the tail
    ramp = root.child('ramp', (0, Y0 + 0.05, Z0))
    ramp.beam('ramp_plate', -X + 0.08, X - 0.08, (Z0, Y0 + 0.03), (Z0 - 0.96, Y0 + 0.6), 0.05, 'paint')
    ramp.beam('ramp_lining', -X + 0.12, X - 0.12, (Z0 - 0.02, Y0 + 0.07), (Z0 - 0.9, Y0 + 0.6), 0.02, 'cockpit')
    # high wing on top of the cabin, slightly swept forward, flaperons along the trailing edge
    le = lambda x: 0.5 + 0.02 * x
    te = lambda x: -0.1 + 0.02 * x
    for sg in (-1, 1):
        sd = 'r' if sg > 0 else 'l'
        body.wing('wing_' + sd, sg * 0.1, sg * 2.18, le, te, Y1, Y1 + 0.08, 'paint', steps=6, edge=0.08)
        lo, hi = sorted((sg * 0.5, sg * 2.1))
        body.b(lo, hi, Y1 + 0.005, Y1 + 0.075, -0.16, -0.08, 'dark')
    body.oct(-0.35, 0.35, Y1, Y1 + 0.14, -0.3, 0.7, 0.05, 'paint')               # wing centre fairing
    body.b(-0.04, 0.04, Y1 + 0.14, Y1 + 0.3, 0.1, 0.4, 'dark')                  # antennas
    # nacelles at the wing tips: pivot on the wing, pointing up; they swing forward about x
    k = 0
    for sg in (1, -1):
        sd = 'r' if sg > 0 else 'l'
        x = sg * 2.3
        nac = root.child('nacelle_' + sd, (x, Y1 + 0.04, 0.2))
        nac.oct(x - 0.17, x + 0.17, Y1 - 0.22, Y1 + 0.62, 0.02, 0.38, 0.05, 'paint')
        nac.oct(x - 0.13, x + 0.13, Y1 + 0.62, Y1 + 0.78, 0.06, 0.34, 0.04, 'paint')
        nac.b(x - 0.09, x + 0.09, Y1 + 0.78, Y1 + 0.84, 0.11, 0.29, 'dark')      # spinner base
        nac.b(x - 0.08, x + 0.08, Y1 - 0.3, Y1 - 0.22, 0.08, 0.32, 'dark')       # exhaust
        nac.b(x - 0.18, x + 0.18, Y1 + 0.2, Y1 + 0.24, 0.0, 0.4, 'dark')         # intake grille
        hub = (x, Y1 + 0.86, 0.2)
        lift = nac.child('lift_%d' % k, hub)
        lift.b(x - 0.07, x + 0.07, Y1 + 0.84, Y1 + 0.98, 0.13, 0.27, 'paint')
        for j in range(3):
            bl = lift.child('blade_%d_%d' % (k, j), hub, (0, j * 120 + (0 if sg > 0 else 60), 0))
            bl.b(x + 0.06, x + 1.95, Y1 + 0.89, Y1 + 0.92, 0.15, 0.27, 'dark')
            bl.b(x + 1.75, x + 1.95, Y1 + 0.888, Y1 + 0.922, 0.149, 0.271, 'tip')
        k += 1
    body.b(2.14, 2.18, Y1 + 0.02, Y1 + 0.07, 0.3, 0.42, 'green')
    body.b(-2.18, -2.14, Y1 + 0.02, Y1 + 0.07, 0.3, 0.42, 'redlight')
    # tail: stabiliser across the tail cone, twin fins at its ends
    for sg in (-1, 1):
        body.wing('stab_' + ('r' if sg > 0 else 'l'), sg * 0.1, sg * 0.92, lambda x: -2.45 - 0.04 * x, lambda x: -2.85,
                  1.22, 1.28, 'paint', steps=3, edge=0.06)
        x = sg * 0.92
        a, b = sorted((x - 0.03, x + 0.03))
        body.fin('fin_' + ('r' if sg > 0 else 'l'), x, 0.06, 0.95, 1.85, lambda y: -2.42 - (y - 0.95) * 0.25,
                 lambda y: -2.88 - (y - 0.95) * 0.05, 'paint', steps=5, edge=0.1)
    # landing gear: nose leg and the mains under the sponsons
    jet_gear(root, body, 'f', 0, 2.3, 0.11, 0.45)
    for sg in (-1, 1):
        jet_gear(root, body, 'r' + ('r' if sg > 0 else 'l'), sg * 0.64, 0.0, 0.13, 0.4)
    # ramp gun: a pintle at the hinge of the ramp, the gun turning with the gunner's view (out of the back)
    tur = root.child('turret', (0, 0.62, -1.75))
    tur.b(-0.025, 0.025, Y0 + 0.07, 0.72, -1.78, -1.72, 'dark')
    gun = tur.child('gun', (0, 0.78, -1.75))
    gun.b(-0.04, 0.04, 0.74, 0.82, -1.85, -1.68, 'dark')
    gun.b(-0.012, 0.012, 0.77, 0.795, -1.68, -1.36, 'dark')
    gun.b(-0.03, 0.0, 0.7, 0.74, -1.8, -1.74, 'can')
    # flare dispensers on the sponsons (upgrade)
    for sg in (-1, 1):
        u = root.child('upg_flares_' + ('r' if sg > 0 else 'l'))
        a, b = sorted((sg * 0.78, sg * 0.84))
        u.b(a, b, 0.55, 0.7, -0.6, -0.3, 'dark')
    arm = root.child('upg_armor')
    arm.sym(X, X + 0.02, 0.5, 0.86, 0.8, 1.32, 'armor')
    arm.b(-X + 0.12, X - 0.12, 0.39, 0.42, -1.2, 1.7, 'armor')
    tanks = root.child('upg_fuel')
    side_tanks(tanks, 'aux', 0.88, 0.62, 0.3, 0.09, 0.8)
    flir = root.child('upg_flir')
    sight_ball(flir, 'flir', 0.0, 0.4, 2.35, r=0.09)
    return scale_vehicle(root, V22_K, tex=2), Painter('v22', 'ghost')


def hollow_section(body, z0, z1, w, y0, rail, ch, hw, floor, mat='paint'):
    """Fuselage section around an open cockpit: the belly up to the floor and the sills either side up to the canopy
    rail, so that the pilot looks down into the tub instead of onto the fuselage's top."""
    body.oct(-w, w, y0, floor + 0.01, z0, z1, min(ch, (floor - y0) / 2.5), mat)
    for sg in (-1, 1):
        a, b = sorted((sg * hw, sg * w))
        body.b(a, b, floor, rail - ch, z0, z1, mat)
        a, b = sorted((sg * hw, sg * (w - ch)))
        body.b(a, b, rail - ch, rail, z0, z1, mat)


def jet_cockpit(body, cz, eye, hw, floor, d=0.6, hud=True, stick_x=0.0, seats=(0.0,), anchor_y=None):
    """Cockpit tub of a jet, seen by its pilot: floor and side walls, side consoles, the tilted instrument panel with
    its displays, the glare shield (and the head-up display's frame on fighters), stick, throttle and seats.
    cz: seat z, eye: the pilot's eye height, hw: half width of the tub, d: distance from the eye to the panel.
    The tub is a crew part (human scale) anchored at (0, anchor_y, cz): anchor_y is the canopy rail, so a scaled-up
    airframe keeps the rail where the pilot's eye expects it. hw is given at the scaled size (the airframe's)."""
    body = crew_part(body, 'crew_%d' % len(body.children), (0, floor if anchor_y is None else anchor_y, cz))
    body.b(-hw, hw, floor, floor + 0.03, cz - 0.55, cz + d + 0.25, 'cockpit')
    for sg in (-1, 1):
        a, b = sorted((sg * (hw - 0.03), sg * hw))
        body.b(a, b, floor, max(eye - 0.42, floor + 0.15), cz - 0.55, cz + d + 0.25, 'cockpit')
        a, b = sorted((sg * (hw - 0.2), sg * (hw - 0.03)))
        con = max(eye - 0.6, floor + 0.08)
        body.b(a, b, floor, con, cz - 0.4, cz + d - 0.15, 'cockpit')
        body.b(a, b, con, con + 0.02, cz - 0.4, cz + d - 0.15, 'panel')
    # instrument panel leaning back towards the pilot, three displays on it, the glare shield over the top
    pb = max(eye - 0.66, floor + 0.06)
    body.beam('ipanel', -hw + 0.03, hw - 0.03, (cz + d + 0.04, eye - 0.29), (cz + d - 0.08, pb), 0.05, 'panel')
    for k, (a, b) in enumerate(((-hw + 0.06, -0.1), (-0.08, 0.08), (0.1, hw - 0.06))):
        # (in front of the panel's face, towards the pilot)
        body.beam('mfd_%d' % k, a, b, (cz + d - 0.03, eye - 0.32), (cz + d - 0.09, max(eye - 0.54, pb + 0.05)), 0.02, 'mfd')
    body.b(-hw + 0.02, hw - 0.02, eye - 0.32, eye - 0.27, cz + d - 0.04, cz + d + 0.22, 'dark')
    if hud:
        for sg in (-1, 1):
            body.b(sg * 0.1 - 0.008, sg * 0.1 + 0.008, eye - 0.27, eye - 0.12, cz + d + 0.02, cz + d + 0.04, 'dark')
        body.b(-0.1, 0.1, eye - 0.135, eye - 0.12, cz + d + 0.02, cz + d + 0.04, 'dark')
    for sx in seats:
        # seat pan, back and headrest; stick between the knees (or on the right console), throttle on the left
        body.b(sx - 0.19, sx + 0.19, floor, max(eye - 0.82, floor + 0.05), cz - 0.3, cz + 0.12, 'dark')
        body.b(sx - 0.19, sx + 0.19, floor, eye - 0.1, cz - 0.42, cz - 0.3, 'dark')
        body.b(sx - 0.13, sx + 0.13, eye - 0.1, eye + 0.06, cz - 0.44, cz - 0.32, 'dark')
        x = sx + stick_x
        body.b(x - 0.025, x + 0.025, floor if stick_x == 0 else con, max(eye - 0.5, floor + 0.2), cz + 0.28, cz + 0.33, 'dark')
        body.b(sx - 0.29, sx - 0.24, con, max(eye - 0.5, con + 0.1), cz - 0.02, cz + 0.06, 'dark')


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
    # fuselage: octagonal sections tapering to the nose and the tail cone
    body.oct(-0.38, 0.38, 0.75, 1.55, -3.2, 1.75, 0.13, 'paint')
    hollow_section(body, 1.75, 3.15, 0.38, 0.75, 1.55, 0.13, 0.3, 1.0)
    body.oct(-0.38, 0.38, 0.75, 1.55, 3.15, 3.2, 0.13, 'paint')
    jet_cockpit(body, 2.3, 1.94, 0.3 * A10_K, 1.0, anchor_y=1.55)
    body.oct(-0.35, 0.35, 0.78, 1.52, 3.2, 3.6, 0.13, 'paint')
    body.oct(-0.3, 0.3, 0.82, 1.45, 3.6, 3.9, 0.12, 'paint')
    body.oct(-0.24, 0.24, 0.85, 1.36, 3.9, 4.12, 0.1, 'paint')
    body.oct(-0.17, 0.17, 0.89, 1.26, 4.12, 4.26, 0.07, 'paint')
    body.oct(-0.33, 0.33, 0.83, 1.5, -3.6, -3.2, 0.12, 'paint')
    body.oct(-0.26, 0.26, 0.9, 1.46, -4.0, -3.6, 0.1, 'paint')
    body.oct(-0.17, 0.17, 0.98, 1.42, -4.35, -4.0, 0.07, 'paint')
    body.oct(-0.3, 0.3, 1.5, 1.64, -1.9, 1.62, 0.06, 'paint')        # spine
    body.beam('spine_fwd', -0.28, 0.28, (1.62, 1.62), (1.7, 1.55), 0.06, 'paint')
    body.beam('spine_aft', -0.26, 0.26, (-1.9, 1.62), (-2.9, 1.48), 0.08, 'paint')
    body.b(-0.385, 0.385, 1.2, 1.23, 2.0, 3.1, 'dark')                # armoured tub seam
    body.b(-0.36, 0.36, 0.9, 0.98, 3.18, 3.22, 'dark')
    # GAU-8: the seven barrels peek out under the nose, a little left of the centre line
    body.oct(-0.15, 0.15, 0.74, 0.98, 3.7, 4.3, 0.06, 'paint')
    body.cyl_z('gau8', 0, 0.86, 4.4, 0.11, 0.3, 'dark', n=6)
    body.cyl_z('gau8_bore', 0, 0.86, 4.56, 0.06, 0.04, 'black', n=3)
    # bubble canopy (its own part: hidden from the inside), sloped windscreen and the frame
    can = root.child('canopy')
    hs, ws = teardrop(0.55, 0.45, 0.82), teardrop(0.5, 0.8, 0.85)
    bubble(can, 1.55, 1.7, 2.86, lambda t: 0.56 * hs(t), lambda t: 0.31 * ws(t), slices=14)
    bubble_frame(body, 1.55, 2.86, 0.04, 0.56 * hs(1.0), 0.31 * ws(1.0))
    # the flat bullet-proof windscreen: a centre pane and two angled side panes in a heavy frame
    windscreen(can, body, 1.55, 2.86, 3.17, 0.56 * hs(1.0) - 0.02, 0.12, 0.27)
    body.b(-0.31, 0.31, 1.5, 1.6, 1.68, 1.75, 'dark')
    # wings: straight, thick at the root, tapering out to rounded tips
    le = lambda x: 1.0 - (x - 0.38) * 0.07
    te = lambda x: -0.72 + (x - 0.38) * 0.06
    for side in (-1, 1):
        sd = 'r' if side > 0 else 'l'
        def sx(a, b):
            return (a, b) if side > 0 else (-b, -a)
        body.wing('wing_in_' + sd, side * 0.38, side * 2.2, le, te, 0.82, 1.02, 'paint', steps=4, edge=0.1)
        body.wing('wing_out_' + sd, side * 2.2, side * 4.6, le, te, 0.86, 0.99, 'paint', steps=6, edge=0.1)
        body.b(*sx(4.6, 4.78), 0.88, 0.97, te(4.6) + 0.08, le(4.6) - 0.06, 'paint')
        # flaps and ailerons along the trailing edge
        for k in range(7):
            xa, xb = 0.5 + k * 0.58, 0.5 + (k + 1) * 0.58 - 0.03
            body.b(*sx(xa, xb), 0.99, 1.005, te((xa + xb) / 2) + 0.04, te((xa + xb) / 2) + 0.22, 'dark')
        # main gear pods under the wing
        px = side * 1.25
        body.oct(px - 0.2, px + 0.2, 0.52, 0.84, -0.1, 1.4, 0.07, 'paint')
        body.oct(px - 0.14, px + 0.14, 0.58, 0.82, 1.4, 1.6, 0.05, 'paint')
        # engine pylon and nacelle: intake lip, fan face, the round body and the exhaust
        body.b(*sx(0.2, 0.72), 1.4, 1.72, -2.4, -1.3, 'paint')
        x = side * 0.98
        body.cyl_z('nacelle_' + sd, x, 1.85, -1.85, 0.42, 1.8, 'paint', n=6)
        body.cyl_z('lip_' + sd, x, 1.85, -0.92, 0.44, 0.1, 'paint', n=6)
        body.cyl_z('intake_' + sd, x, 1.85, -0.86, 0.36, 0.04, 'dark', n=6)
        body.cyl_z('spinner_' + sd, x, 1.85, -0.84, 0.1, 0.04, 'black', n=3)
        body.cyl_z('aft_' + sd, x, 1.85, -2.85, 0.36, 0.2, 'paint', n=6)
        body.cyl_z('nozzle_' + sd, x, 1.85, -3.0, 0.3, 0.14, 'dark', n=6)
        body.cyl_z('nozzle_in_' + sd, x, 1.85, -3.06, 0.22, 0.04, 'black', n=4)
    body.b(4.72, 4.8, 0.86, 0.95, -0.25, 0.5, 'green')
    body.b(-4.8, -4.72, 0.86, 0.95, -0.25, 0.5, 'redlight')
    # tailplane with the twin fins at its tips: tall, rounded, with the rudder hinge
    for side in (-1, 1):
        sd = 'r' if side > 0 else 'l'
        body.wing('tailplane_' + sd, side * 0.15, side * 1.85, lambda x: -3.32 - x * 0.03, lambda x: -4.1 + x * 0.02,
                  1.38, 1.46, 'paint', steps=3, edge=0.06)
        x = side * 1.85
        for k in range(6):
            ya, yb = 0.95 + k * 0.25, 0.95 + (k + 1) * 0.25
            u = ((ya + yb) / 2 - 1.75) / 0.75
            body.b(x - 0.05, x + 0.05, ya, yb, -4.18 + 0.12 * u * u, -3.42 - 0.16 * u * u, 'paint')
        body.b(x - 0.06, x + 0.06, 1.05, 2.35, -3.86, -3.84, 'dark')
    # landing gear: nose leg offset to the right, mains half out of their pods
    jet_gear(root, body, 'f', 0.18, 3.0, 0.2, 0.8)
    jet_gear(root, body, 'rr', 1.25, 0.75, 0.28, 0.6)
    jet_gear(root, body, 'rl', -1.25, 0.75, 0.28, 0.6)
    # pylons: rocket pods outboard, bombs in between (bomb_0..3 as many as are loaded)
    for side in (-1, 1):
        x = side * 2.6
        sd = 'r' if side > 0 else 'l'
        body.b(x - 0.04, x + 0.04, 0.7, 0.86, 0.3, 1.1, 'dark')
        body.cyl_z('pod_' + sd, x, 0.55, 0.5, 0.19, 1.2, 'can', n=6)
        body.cyl_z('pod_nose_' + sd, x, 0.55, 1.14, 0.16, 0.08, 'can', n=6)
        body.cyl_z('pod_face_' + sd, x, 0.55, 1.19, 0.12, 0.02, 'black', n=4)
    for i, x in enumerate((1.9, -1.9, 3.4, -3.4)):
        body.b(x - 0.04, x + 0.04, 0.66, 0.87, 0.0, 0.7, 'dark')
        bm = root.child('bomb_%d' % i)
        bm.cyl_z('bomb_%d_body' % i, x, 0.52, 0.3, 0.15, 1.05, 'nato_bomb', n=6)
        bm.cyl_z('bomb_%d_nose' % i, x, 0.52, 0.89, 0.1, 0.12, 'nato_bomb', n=4)
        bm.b(x - 0.2, x + 0.2, 0.51, 0.53, -0.38, -0.2, 'dark')
        bm.b(x - 0.01, x + 0.01, 0.32, 0.72, -0.38, -0.2, 'dark')
        bm.b(x - 0.155, x + 0.155, 0.37, 0.67, 0.62, 0.66, 'tip')
    return scale_vehicle(root, A10_K), Painter('a10', 'ghost')


def f35():
    """F-35: wide blended fuselage with the side intakes, long canopy, trapezoid wings and tailplanes, twin canted
    fins, one big engine nozzle. Missiles and bombs on external pylons; the afterburner flame shows at the nozzle."""
    root = Part('root')
    body = root.child('body')
    # wide flat body with chamfered chines, the nose tapering in steps to a pointed radome
    body.oct(-0.75, 0.75, 0.75, 1.42, -2.7, 1.35, 0.16, 'paint')
    hollow_section(body, 1.35, 1.9, 0.75, 0.75, 1.42, 0.16, 0.36, 0.95)
    hollow_section(body, 1.9, 2.5, 0.6, 0.78, 1.45, 0.15, 0.36, 0.95)
    hollow_section(body, 2.5, 2.75, 0.48, 0.82, 1.42, 0.14, 0.36, 0.95)
    body.oct(-0.48, 0.48, 0.82, 1.42, 2.75, 3.0, 0.14, 'paint')
    jet_cockpit(body, 1.9, 1.84, 0.36 * F35_K, 0.95, stick_x=0.24 + 0.36 * (F35_K - 1), anchor_y=1.45)
    body.oct(-0.36, 0.36, 0.88, 1.36, 3.0, 3.45, 0.12, 'paint')
    body.oct(-0.25, 0.25, 0.94, 1.28, 3.45, 3.85, 0.09, 'paint')
    body.oct(-0.14, 0.14, 1.0, 1.2, 3.85, 4.15, 0.06, 'paint')
    body.oct(-0.06, 0.06, 1.05, 1.15, 4.15, 4.3, 0.03, 'paint')
    body.oct(-0.62, 0.62, 0.8, 1.36, -3.25, -2.7, 0.14, 'paint')
    body.oct(-0.48, 0.48, 1.42, 1.52, -2.1, 1.25, 0.04, 'paint')     # spine
    body.b(-0.29, 0.29, 1.42, 1.58, 1.2, 1.26, 'dark')               # canopy rear frame
    # the canopy runs out into a dorsal hump that sinks into the spine
    body.beam('hump', -0.27, 0.27, (1.21, 1.6), (-0.2, 1.49), 0.12, 'paint')
    body.beam('hump_s', -0.38, 0.38, (1.21, 1.53), (-0.2, 1.47), 0.1, 'paint')
    body.beam('spine_aft', -0.46, 0.46, (-2.1, 1.49), (-2.9, 1.36), 0.08, 'paint')
    body.b(-0.7, 0.7, 0.74, 0.77, -1.8, 0.8, 'dark')                 # bay doors
    body.b(-0.01, 0.01, 0.73, 0.77, -1.8, 0.8, 'dark')
    # intakes either side behind the canopy, slanted lips
    for side in (-1, 1):
        sd = 'r' if side > 0 else 'l'
        def sx(a, b):
            return (a, b) if side > 0 else (-b, -a)
        body.oct(*sx(0.62, 1.0), 0.84, 1.34, 0.2, 1.6, 0.08, 'paint')
        body.b(*sx(0.68, 0.96), 0.9, 1.28, 1.6, 1.64, 'black')
        body.yplate('lip_' + sd, (side * 0.62, 1.95), (side * 1.0, 1.6), 0.84, 1.34, -0.05 * side, 'paint')
        # wings: swept leading edge, nearly straight trailing edge
        body.wing('wing_' + sd, side * 0.75, side * 2.85, lambda x: 0.9 - (x - 0.75) * 0.857,
                  lambda x: -2.2 + (x - 0.75) * 0.143, 1.0, 1.08, 'paint', steps=8, edge=0.25)
        lo, hi = sorted((side * 0.8, side * 2.6))
        body.b(lo, hi, 1.075, 1.085, -2.18, -2.0, 'dark')               # flaperons
        # tail booms either side of the nozzle: they carry the tailplanes and the fins
        body.oct(*sx(0.38, 0.84), 0.9, 1.3, -3.8, -3.2, 0.08, 'paint')
        body.oct(*sx(0.44, 0.8), 0.94, 1.26, -3.95, -3.8, 0.06, 'paint')
        # tailplanes (all-moving), pivoting on the booms
        body.wing('tail_' + sd, side * 0.78, side * 2.05, lambda x: -2.95 - (x - 0.78) * 0.5,
                  lambda x: -4.05 + (x - 0.78) * 0.08, 1.06, 1.11, 'paint', steps=5, edge=0.18)
        # canted fins standing on the booms' upper edge
        fin = body.child('fin_' + sd, (side * 0.62, 1.27, -3.0), (0, 0, side * -25))
        fin.fin('fin_' + sd + '_s', side * 0.62, 0.08, 1.27, 2.25, lambda y: -2.35 - (y - 1.27) * 0.6,
                lambda y: -3.6 - (y - 1.27) * 0.05, 'paint', steps=5, edge=0.18)
    body.b(2.83, 2.87, 1.0, 1.08, -1.7, -1.0, 'green')
    body.b(-2.87, -2.83, 1.0, 1.08, -1.7, -1.0, 'redlight')
    # gun fairing over the left intake
    body.oct(-0.74, -0.48, 1.38, 1.52, 1.5, 2.6, 0.04, 'paint')
    body.b(-0.65, -0.57, 1.42, 1.48, 2.6, 2.64, 'black')
    # canopy, one piece, and its frame
    can = root.child('canopy')
    # (low and long, no bow frame: it rises about half the fuselage's depth above the rail, its highest point over
    # the pilot's head, sloping long to the nose and running out behind into the dorsal hump)
    hs, ws = teardrop(0.45, 0.42), teardrop(0.4, 0.8, 0.35)
    bubble(can, 1.42, 1.2, 2.98, lambda t: 0.4 * hs(t), lambda t: 0.3 * ws(t), slices=18)
    # engine: nozzle and the afterburner flame inside it
    body.cyl_z('nozzle', 0, 1.08, -3.45, 0.38, 0.5, 'dark', n=8)
    body.cyl_z('nozzle_in', 0, 1.08, -3.71, 0.3, 0.02, 'black', n=6)
    ab = root.child('burner')
    ab.cyl_z('burner_core', 0, 1.08, -4.0, 0.26, 0.6, 'flame', n=4)
    ab.cyl_z('burner_tip', 0, 1.08, -4.55, 0.16, 0.5, 'flame', n=4)
    # stores on external pylons (the heavy-load fit): a missile under each outer wing, a bomb under each inner wing
    # and one either side under the belly (bomb_0..3, as many as are loaded)
    for sg in (-1, 1):
        nm = 'r' if sg > 0 else 'l'
        x = sg * 2.05
        body.b(x - 0.03, x + 0.03, 0.86, 1.0, -1.4, -0.5, 'dark')
        body.cyl_z('aam_' + nm, x, 0.8, -0.9, 0.06, 1.3, 'steel', n=2)
        body.b(x - 0.15, x + 0.15, 0.79, 0.81, -1.5, -1.3, 'dark')
        body.b(x - 0.01, x + 0.01, 0.65, 0.95, -1.5, -1.3, 'dark')
        body.b(sg * 1.35 - 0.03, sg * 1.35 + 0.03, 0.86, 1.0, -1.3, -0.4, 'dark')
    for i, (x, z) in enumerate(((1.35, -0.85), (-1.35, -0.85), (0.45, -0.4), (-0.45, -0.4))):
        bm = root.child('bomb_%d' % i)
        y = 0.72 if abs(x) > 1 else 0.59
        bm.cyl_z('bomb_%d_body' % i, x, y, z, 0.12, 0.9, 'nato_bomb', n=4)
        bm.b(x - 0.16, x + 0.16, y - 0.01, y + 0.01, z - 0.45, z - 0.3, 'dark')
        bm.b(x - 0.01, x + 0.01, y - 0.16, y + 0.16, z - 0.45, z - 0.3, 'dark')
        bm.b(x - 0.125, x + 0.125, y - 0.125, y + 0.125, z + 0.42, z + 0.46, 'tip')
        bm.b(x - 0.02, x + 0.02, y + 0.12, (0.86 if abs(x) > 1 else 0.75), z - 0.2, z + 0.2, 'dark')
    # landing gear
    jet_gear(root, body, 'f', 0, 2.7, 0.17, 0.86)
    jet_gear(root, body, 'rr', 0.95, -0.9, 0.22, 1.02)
    jet_gear(root, body, 'rl', -0.95, -0.9, 0.22, 1.02)
    return scale_vehicle(root, F35_K), Painter('f35', 'stealth')


def eurofighter():
    """Eurofighter Typhoon: a slim fuselage with the bubble canopy well forward, the wide chin intake under it,
    small canards beside the cockpit, a big cranked delta wing, one tall fin and two engines side by side. Missiles
    under the wings, bombs on the inner pylons, the cannon in the right wing root."""
    root = Part('root')
    body = root.child('body')
    # fuselage: nose cone tapering in chamfered steps, the cockpit, the long body to the twin nozzles
    body.oct(-0.08, 0.08, 1.12, 1.26, 4.2, 4.45, 0.04, 'dark')       # radome tip and pitot
    body.b(-0.01, 0.01, 1.18, 1.2, 4.45, 4.75, 'steel')
    body.oct(-0.18, 0.18, 1.02, 1.36, 3.85, 4.2, 0.07, 'paint')
    body.oct(-0.27, 0.27, 0.95, 1.44, 3.4, 3.85, 0.09, 'paint')
    body.oct(-0.34, 0.34, 0.9, 1.5, 3.0, 3.4, 0.11, 'paint')
    hollow_section(body, 2.8, 3.0, 0.34, 0.9, 1.5, 0.11, 0.3, 0.95)
    hollow_section(body, 1.6, 2.8, 0.38, 0.86, 1.54, 0.12, 0.3, 0.95)  # cockpit section
    body.oct(-0.38, 0.38, 0.86, 1.54, 1.5, 1.6, 0.12, 'paint')
    jet_cockpit(body, 2.15, 1.8, 0.3 * EF_K, 0.95, stick_x=0.0, anchor_y=1.54)
    body.oct(-0.46, 0.46, 0.84, 1.5, -2.9, 1.5, 0.13, 'paint')       # centre and rear fuselage
    body.oct(-0.4, 0.4, 1.4, 1.62, -2.6, 1.2, 0.1, 'paint')          # spine behind the canopy
    body.oct(-0.5, 0.5, 0.86, 1.4, -3.5, -2.9, 0.12, 'paint')         # engine bay
    # chin intake: wide and shallow under the cockpit, the "smile" open to the front
    body.oct(-0.5, 0.5, 0.5, 0.92, -0.6, 1.7, 0.1, 'paint')
    body.b(-0.44, 0.44, 0.56, 0.86, 1.7, 1.74, 'black')
    body.b(-0.47, 0.47, 0.88, 0.92, 1.7, 1.8, 'paint')              # upper lip, a little forward
    body.b(-0.02, 0.02, 0.56, 0.86, 1.6, 1.74, 'dark')               # splitter
    # bubble canopy (hidden from the inside) and its frame
    can = root.child('canopy')
    # (a low bubble, highest over the pilot's head, the windscreen in front of the arch sloping down to the nose)
    hs, ws = teardrop(0.45, 0.35), teardrop(0.42, 0.78, 0.3)
    H, W, ZB, ZF = 0.38, 0.31, 1.52, 3.1
    bubble(can, 1.5, ZB, ZF, lambda t: H * hs(t), lambda t: W * ws(t), slices=18)
    ta = 0.72                                                          # the windscreen arch
    bubble_frame(body, 1.5, ZB + (ZF - ZB) * ta, 0.04, H * hs(ta), W * ws(ta))
    body.b(-0.31, 0.31, 1.5, 1.66, 1.52, 1.6, 'dark')
    # canards beside the cockpit, slightly below the canopy rail
    for sg in (-1, 1):
        body.wing('canard_' + ('r' if sg > 0 else 'l'), sg * 0.36, sg * 1.2,
                  lambda x: 2.9 - (x - 0.36) * 0.75, lambda x: 2.15, 1.3, 1.35, 'paint', steps=4, edge=0.14)
    # cranked delta wing, mid-low on the fuselage; the tips carry the defensive pods
    for sg in (-1, 1):
        nm = 'r' if sg > 0 else 'l'
        body.wing('wing_' + nm, sg * 0.45, sg * 2.85,
                  lambda x: 0.9 - (x - 0.45) * 1.32, lambda x: -2.85 + (x - 0.45) * 0.05, 1.0, 1.08, 'paint', steps=9, edge=0.3)
        x = sg * 2.88
        body.oct(x - 0.06, x + 0.06, 0.98, 1.12, -2.85, -1.9, 0.03, 'dark')     # wingtip pod
        lo, hi = sorted((sg * 0.45, sg * 2.6))
        body.b(lo, hi, 1.0, 1.06, -2.95, -2.85, 'dark')                          # flaperons
        # pylons: bomb inboard, missile outboard (underwing)
        for px in (1.3, 2.15):
            body.b(sg * px - 0.03, sg * px + 0.03, 0.88, 1.0, -1.6, -0.6, 'dark')
    # one tall swept fin on the spine
    body.fin('fin', 0, 0.08, 1.58, 2.85, lambda y: -1.85 - (y - 1.58) * 0.9, lambda y: -3.55 - (y - 1.58) * 0.18,
             'paint', steps=6, edge=0.22)
    body.b(-0.05, 0.05, 2.85, 2.9, -3.8, -3.0, 'dark')
    # twin nozzles and their afterburner flames
    ab = root.child('burner')
    for sg in (-1, 1):
        x = sg * 0.25
        nm = 'r' if sg > 0 else 'l'
        body.cyl_z('nozzle_' + nm, x, 1.12, -3.7, 0.24, 0.42, 'dark', n=6)
        body.cyl_z('nozzle_in_' + nm, x, 1.12, -3.92, 0.18, 0.02, 'black', n=4)
        ab.cyl_z('burner_' + nm, x, 1.12, -4.15, 0.16, 0.5, 'flame', n=4)
        ab.cyl_z('burner_tip_' + nm, x, 1.12, -4.6, 0.1, 0.45, 'flame', n=4)
    body.b(0.46, 0.5, 1.1, 1.22, 1.2, 1.5, 'black')                  # cannon port, right wing root
    body.b(2.92, 2.95, 1.0, 1.1, -2.6, -2.2, 'green')
    body.b(-2.95, -2.92, 1.0, 1.1, -2.6, -2.2, 'redlight')
    # stores: missiles outboard (always shown), bombs inboard (bomb_0..3 as many as are loaded)
    for sg in (-1, 1):
        x = sg * 2.15
        nm = 'r' if sg > 0 else 'l'
        body.cyl_z('aam_' + nm, x, 0.8, -1.0, 0.06, 1.3, 'steel', n=2)
        body.b(x - 0.16, x + 0.16, 0.79, 0.81, -1.6, -1.4, 'dark')
        body.b(x - 0.01, x + 0.01, 0.64, 0.96, -1.6, -1.4, 'dark')
    for i, (x, z) in enumerate(((1.3, -1.0), (-1.3, -1.0), (0.42, -0.4), (-0.42, -0.4))):
        bm = root.child('bomb_%d' % i)
        y = 0.72 if abs(x) > 1 else 0.375
        bm.cyl_z('bomb_%d_body' % i, x, y, z, 0.12, 0.9, 'nato_bomb', n=4)
        bm.b(x - 0.16, x + 0.16, y - 0.01, y + 0.01, z - 0.45, z - 0.3, 'dark')
        bm.b(x - 0.01, x + 0.01, y - 0.16, y + 0.16, z - 0.45, z - 0.3, 'dark')
        bm.b(x - 0.125, x + 0.125, y - 0.125, y + 0.125, z + 0.42, z + 0.46, 'tip')
    # landing gear: nose leg under the intake, mains folding into the fuselage sides
    jet_gear(root, body, 'f', 0, 1.45, 0.16, 0.52)
    jet_gear(root, body, 'rr', 0.95, -1.1, 0.22, 1.02)
    jet_gear(root, body, 'rl', -0.95, -1.1, 0.22, 1.02)
    return scale_vehicle(root, EF_K), Painter('eurofighter', 'ghost')


def b21():
    """B-21 Raider: a flying wing - swept leading edges meeting at the nose, a trailing edge in a shallow W, a low
    hump over the cockpit with small windscreens, flush engine intakes on top of the wing and the exhausts set into
    the upper surface ahead of the trailing edge. Bombs ride in the internal bay; its doors show underneath."""
    root = Part('root')
    body = root.child('body')
    le = lambda x: 2.4 - 0.76 * x
    def te(x):
        # centre tail pointing back, the inner edge running forward to a notch, the outer edge back to the tips
        return -2.25 + 0.55 * x if x < 2.2 else -1.04 - 0.26 * (x - 2.2)
    # thin outer wing over the whole span, then thicker layers towards the centre (a lens-shaped section)
    for sg in (-1, 1):
        nm = 'r' if sg > 0 else 'l'
        body.wing('wing_' + nm, sg * 0.0, sg * 4.5, le, te, 0.9, 1.0, 'paint', steps=14, edge=0.32)
        body.wing('mid_' + nm, sg * 0.0, sg * 2.6, lambda x: le(x) - 0.25, lambda x: te(x) + 0.2, 0.84, 1.08, 'paint',
                  steps=8, edge=0.3)
        body.wing('core_' + nm, sg * 0.0, sg * 1.35, lambda x: le(x) - 0.45, lambda x: te(x) + 0.35, 0.78, 1.16, 'paint',
                  steps=5, edge=0.3)
        # trailing edges: slanted strips over the steps, in two runs each side
        body.yplate('te_in_' + nm, (0, te(0)), (sg * 2.2, te(2.2)), 0.89, 1.01, -0.3 * sg, 'paint')
        body.yplate('te_out_' + nm, (sg * 2.2, te(2.2)), (sg * 4.5, te(4.5)), 0.89, 1.01, -0.3 * sg, 'paint')
        # engine humps either side of the cockpit, intakes flush on top, exhaust troughs behind
        x = sg * 1.0
        body.oct(x - 0.32, x + 0.32, 1.0, 1.3, -1.2, 0.5, 0.1, 'paint')
        body.b(x - 0.26, x + 0.26, 1.16, 1.26, 0.5, 0.56, 'black')            # intake slot
        body.b(x - 0.22, x + 0.22, 1.12, 1.2, 0.56, 0.9, 'paint')             # inlet ramp
        body.b(x - 0.3, x + 0.3, 1.02, 1.08, -1.65, -1.2, 'dark')             # exhaust trough
        body.b(x - 0.26, x + 0.26, 1.06, 1.1, -1.5, -1.25, 'black')
    # the cockpit hump: rises from the nose, low windscreens in front, falls away behind
    # two seats side by side: floor just over the wing's centre section, walls up to the rail, a low roof over them
    jet_cockpit(body, 1.25, 1.5, 0.48 * B21_K, 1.17, d=0.4, hud=False, seats=(-0.8, 0.8), anchor_y=1.44)
    can = root.child('canopy')
    slit = (1.1, 1.5, 1.3, 1.42)
    for sg in (-1, 1):
        # side walls with a long low slit window each (outer skin with the pane, the wall behind cut out too)
        body.wall('x', sg * 0.66, -sg * 0.03, 0.6, 1.62, 1.0, 1.44, [slit], 'paint', glass_part=can)
        body.wall('x', sg * 0.63, -sg * 0.15, 0.6, 1.62, 1.0, 1.44, [slit + (False,)], 'paint')
        z0, z1, y0, y1 = slit
        a, b = sorted((sg * 0.66, sg * 0.672))
        for box in ((y0 - 0.025, y0, z0 - 0.025, z1 + 0.025), (y1, y1 + 0.025, z0 - 0.025, z1 + 0.025),
                    (y0, y1, z0 - 0.025, z0), (y0, y1, z1, z1 + 0.025)):
            body.b(a, b, box[0], box[1], box[2], box[3], 'dark')
        a, b = sorted((sg * 0.48, sg * 0.58))
        body.b(a, b, 1.44, 1.6, 0.6, 1.5, 'paint')
        a, b = sorted((sg * 0.66, sg * 0.8))
        body.b(a, b, 1.0, 1.3, 0.3, 1.5, 'paint')                             # fairing into the wing
    body.b(-0.48, 0.48, 1.6, 1.63, 0.62, 1.6, 'cockpit')                       # roof lining
    body.oct(-0.6, 0.6, 1.62, 1.7, 0.6, 1.5, 0.05, 'paint')                    # roof
    body.b(-0.4, 0.4, 1.62, 1.7, 1.5, 1.62, 'paint')
    body.beam('hump_aft', -0.58, 0.58, (0.62, 1.64), (-1.1, 1.12), 0.12, 'paint')
    body.beam('hump_aft2', -0.75, 0.75, (0.5, 1.4), (-0.9, 1.08), 0.14, 'paint')
    # nose under the windscreens, sloping down to the wing's point: in pieces that narrow with the leading edges
    for k in range(4):
        za, zb = 2.04 + 0.08 * k, 2.04 + 0.08 * (k + 1)
        hw = max(0.06, (2.4 - zb) / 0.76)
        body.beam('chin_%d' % k, -hw, hw, (za, 1.31 - 0.3 * (za - 2.04) / 0.32), (zb, 1.31 - 0.3 * (zb - 2.04) / 0.32), 0.04, 'paint')
    # windscreen: one smallish pane in front of each pilot in the middle, and either side an angled facet bending it
    # down onto the cockpit wall, with a narrower corner pane in it
    ws_a, ws_b = (1.62, 1.66), (2.08, 1.28)
    panes = []
    for sg in (-1, 1):
        a, b = sorted((sg * 0.1, sg * 0.36))
        panes.append((a, b, 0.3, 0.72))
    body.glazed(can, 'windscreen', -0.4, 0.4, ws_a, ws_b, 0.04, panes, 'paint')
    for sg in (-1, 1):
        nm = 'r' if sg > 0 else 'l'
        body.facet(can, 'ws_side_' + nm, (sg * 0.4, ws_a[1], ws_a[0]), (sg * 0.4, ws_b[1], ws_b[0]), (sg * 0.66, 1.44, 1.62),
                   0.04, [(0.2, 0.8, 0.36, 0.68)], 'paint', (sg, 1, 1))
        # under the facet's outer edge, down to the wing
        for k in range(3):
            za, zb = 1.6 + 0.12 * k, 1.6 + 0.12 * (k + 1)
            top = 1.44 - 0.38 / 0.46 * (za + 0.06 - 1.62) - 0.02
            a, b = sorted((sg * 0.6, sg * 0.66))
            body.b(a, b, 1.0, max(top, 1.05), za, zb, 'paint')
    body.b(-0.66, 0.66, 1.0, 1.14, 1.6, 1.9, 'paint')
    body.b(-0.4, 0.4, 1.62, 1.68, 1.58, 1.64, 'dark')                          # windscreen arch
    # underside: bay doors and their seams
    body.b(-0.36, 0.36, 0.76, 0.78, -1.3, 0.9, 'dark')
    body.b(-0.01, 0.01, 0.74, 0.78, -1.3, 0.9, 'black')
    # navigation lights on the tips
    body.b(4.45, 4.55, 0.92, 0.98, te(4.5) + 0.05, te(4.5) + 0.25, 'green')
    body.b(-4.55, -4.45, 0.92, 0.98, te(4.5) + 0.05, te(4.5) + 0.25, 'redlight')
    # landing gear: twin nose wheels, mains under the engine humps
    jet_gear(root, body, 'f', 0, 1.5, 0.17, 0.78)
    jet_gear(root, body, 'rr', 1.05, -0.4, 0.22, 0.85)
    jet_gear(root, body, 'rl', -1.05, -0.4, 0.22, 0.85)
    return scale_vehicle(root, B21_K, tex=2), Painter('b21', 'ghost')


def ac130():
    """AC-130 gunship: a four-engined transport with a high straight wing, the tall tail over an upswept rear
    fuselage, sponsons for the main gear, the cockpit glazing in the blunt nose. Three guns stick out of the left
    side - the 25 mm Gatling forward, the 40 mm cannon under the wing, the 105 mm howitzer behind it - and a sensor
    ball sits under the nose. Inside: the flight deck up front, and the gun deck with an open port to the left."""
    root = Part('root')
    body = root.child('body')
    can = root.child('canopy')
    # fuselage: a long rounded box, the nose tapering to the radome, the tail sweeping up to the fin
    body.oct(-0.62, 0.62, 0.55, 1.95, -2.0, 3.0, 0.22, 'paint')
    # flight deck section: the pilots' eyes must sit inside both of its boxes, or the edge of one would cut across
    # their view; its upper edges meet the angled sides of the windscreen
    body.b(-0.58, 0.58, 0.7, 1.78, 3.0, 3.5, 'paint')
    body.b(-0.38, 0.38, 0.6, 1.92, 3.0, 3.5, 'paint')
    body.b(-0.48, 0.48, 0.6, 0.7, 3.0, 3.5, 'paint')
    # under the windscreen, as wide as the cabin so the windscreen's sides come down onto it
    body.b(-0.58, 0.58, 0.76, 1.4, 3.5, 3.95, 'paint')
    body.b(-0.42, 0.42, 0.66, 1.5, 3.5, 3.95, 'paint')
    body.oct(-0.38, 0.38, 0.74, 1.42, 3.95, 4.25, 0.15, 'paint')
    body.oct(-0.24, 0.24, 0.84, 1.3, 4.25, 4.45, 0.09, 'paint')
    # skin over the steps of the nose: falling from the windscreen to the radome, the cheeks closing in
    for k in range(4):
        # in four pieces, each as wide as the nose where it ends, so no corner sticks out past the cheeks
        f0, f1 = k / 4, (k + 1) / 4
        hw = 0.58 - 0.33 * f1
        body.beam('nose_top_%d' % k, -hw, hw, (3.9 + 0.56 * f0, 1.49 - 0.29 * f0), (3.9 + 0.56 * f1, 1.49 - 0.29 * f1), 0.05, 'paint')
    for sg in (-1, 1):
        body.yplate('nose_side_' + ('r' if sg > 0 else 'l'), (sg * 0.58, 3.9), (sg * 0.25, 4.46), 0.76, 1.46, -sg * 0.05, 'paint')
    for k, (z0, z1, y0, w) in enumerate(((-2.6, -2.0, 0.72, 0.6), (-3.2, -2.6, 0.95, 0.52), (-3.8, -3.2, 1.22, 0.42),
                                          (-4.3, -3.8, 1.5, 0.3), (-4.62, -4.3, 1.66, 0.18))):
        body.oct(-w, w, y0, 1.95, z0, z1, min(0.2, w * 0.4), 'paint')
    body.beam('ramp', -0.5, 0.5, (-2.05, 0.6), (-3.9, 1.3), 0.03, 'dark')          # cargo ramp seam
    # flight deck glazing: the sloped windscreen, side windows and the "eyebrow" windows over them
    # windscreen: the nose roof slopes down to the radome, four panes across its middle (two in front of each pilot)
    # and two small eyebrow windows above them; either side it bends down onto the cabin wall at an angle, with a
    # corner pane in each angled side. Every pane sits in a dark frame.
    ws_a, ws_b = (3.5, 1.93), (3.94, 1.47)
    panes = []
    for sg in (-1, 1):
        for u0, u1, f0, f1 in ((0.025, 0.18, 0.38, 0.8), (0.21, 0.35, 0.38, 0.8), (0.06, 0.2, 0.1, 0.26)):
            a, b = sorted((sg * u0, sg * u1))
            panes.append((a, b, f0, f1))
    body.glazed(can, 'windscreen', -0.38, 0.38, ws_a, ws_b, 0.04, panes, 'paint')
    for sg in (-1, 1):
        nm = 'r' if sg > 0 else 'l'
        body.facet(can, 'ws_side_' + nm, (sg * 0.38, ws_a[1], ws_a[0]), (sg * 0.38, ws_b[1], ws_b[0]), (sg * 0.58, 1.78, 3.5),
                   0.04, [(0.18, 0.82, 0.4, 0.78)], 'paint', (sg, 1, 1))
        # under the angled side's outer edge, down to the nose
        for k in range(3):
            za, zb = 3.5 + 0.12 * k, 3.5 + 0.12 * (k + 1)
            top = 1.78 - 0.46 / 0.44 * (za + 0.06 - 3.5) - 0.02
            a, b = sorted((sg * 0.52, sg * 0.58))
            body.b(a, b, 1.4, max(top, 1.41), za, zb, 'paint')
    # side windows: two a side at eye height, on the left a third one lower down - the pilot sights the guns
    # through it while circling
    side = [(3.05, 3.24, 1.54, 1.74), (3.28, 3.46, 1.54, 1.74)]
    for sg in (-1, 1):
        for z0, z1, y0, y1 in side + ([(3.05, 3.46, 1.12, 1.42)] if sg < 0 else []):
            body.side_window(can, sg * 0.58, sg, z0, z1, y0, y1)
    # the flight deck inside: bulkhead behind, lining with the window gaps, two seats and the panel
    body.b(-0.56, 0.56, 0.72, 1.9, 2.36, 2.4, 'cockpit')
    for sg in (-1, 1):
        holes = side + ([(3.05, 3.46, 1.12, 1.42)] if sg < 0 else [])
        body.wall('x', sg * 0.56, -sg * 0.04, 2.4, 3.5, 0.75, 1.82, [(h[0], h[1], h[2], h[3], False) for h in holes], 'cockpit')
        a, b = sorted((sg * 0.52, sg * 0.56))
        body.b(a, b, 1.82, 1.9, 2.4, 3.5, 'cockpit')
    body.b(-0.56, 0.56, 1.86, 1.9, 2.4, 3.46, 'cockpit')
    jet_cockpit(body, 3.1, 1.7, 0.52 * AC130_K, 0.75, d=0.36, hud=False, seats=(-0.28, 0.28), anchor_y=1.7)
    # gun deck: floor, lining, and the open gun port on the left
    body.b(-0.56, 0.56, 0.72, 0.75, -2.0, 2.36, 'cockpit')
    body.b(0.52, 0.56, 0.75, 1.9, -2.0, 2.36, 'cockpit')
    body.b(-0.56, 0.56, 1.86, 1.9, -2.0, 2.36, 'cockpit')
    body.b(-0.56, -0.52, 0.75, 0.95, -2.0, 2.36, 'cockpit')
    body.b(-0.56, -0.52, 1.8, 1.86, -2.0, 2.36, 'cockpit')
    body.b(-0.56, -0.52, 0.95, 1.8, -2.0, -1.7, 'cockpit')
    body.b(-0.56, -0.52, 0.95, 1.8, 1.9, 2.36, 'cockpit')
    body.b(-0.56, 0.56, 0.72, 1.9, -2.04, -2.0, 'cockpit')
    can.b(-0.63, -0.62, 0.95, 1.8, -1.7, 1.9, 'black')                             # the port seen from outside
    # the guns: breeches on the deck, barrels out through the port
    for z, y, r, out, nm in ((1.4, 1.05, 0.07, 1.05, 'gau12'), (0.1, 1.08, 0.06, 1.35, 'bofors'), (-1.15, 1.12, 0.1, 1.55, 'howitzer')):
        body.b(-0.5, -0.05, y - r * 2.2, y + r * 2.2, z - r * 2.5, z + r * 2.5, 'steel')
        body.b(-0.35, -0.2, 0.75, y - r * 2.2, z - r * 1.5, z + r * 1.5, 'dark')
        body.cyl_x(nm + '_barrel', -(0.5 + out) / 2, y, z, r, out - 0.5, 'dark', n=4)
        body.cyl_x(nm + '_muzzle', -out - 0.04, y, z, r * 1.35, 0.1, 'dark', n=4)
    body.cyl_x('gau12_b2', -0.78, 1.05 + 0.07, 1.4, 0.035, 0.55, 'dark', n=2)
    # high straight wing: four engines with their propellers, the outer tanks, lights on the tips
    le = lambda x: 0.95 - 0.06 * x
    te = lambda x: -0.38 + 0.05 * x
    for sg in (-1, 1):
        sd = 'r' if sg > 0 else 'l'
        # (a long, slender wing: the span is a third more than the fuselage is long)
        body.wing('wing_' + sd, sg * 0.4, sg * 5.8, le, te, 1.95, 2.12, 'paint', steps=9, edge=0.1)
        body.b(*sorted((sg * 5.8, sg * 5.95)), 1.97, 2.1, te(5.8) + 0.06, le(5.8) - 0.04, 'paint')
        lo, hi = sorted((sg * 0.7, sg * 5.5))
        body.b(lo, hi, 2.11, 2.125, -0.36, -0.12, 'dark')                          # flaps
        for k, x in enumerate((1.55, 3.0)):
            x *= sg
            body.oct(x - 0.17, x + 0.17, 1.6, 2.1, -0.75, 1.2, 0.07, 'paint')
            body.oct(x - 0.12, x + 0.12, 1.66, 2.02, -1.05, -0.75, 0.05, 'paint')
            body.b(x - 0.09, x + 0.09, 1.56, 1.66, 0.85, 1.2, 'dark')              # chin intake
            body.cyl_z('spinner_%s%d' % (sd, k), x, 1.88, 1.3, 0.11, 0.2, 'paint', n=4)
            pr = root.child('prop_%d' % (k * 2 + (0 if sg > 0 else 1)), (x, 1.88, 1.42))
            pr.b(x - 0.045, x + 0.045, 1.88 - 0.78, 1.88 + 0.78, 1.4, 1.44, 'black')
            pr.b(x - 0.78, x + 0.78, 1.88 - 0.045, 1.88 + 0.045, 1.4, 1.44, 'black')
        x = sg * 2.3
        body.cyl_z('tank_' + sd, x, 1.72, 0.25, 0.13, 1.7, 'paint', n=4)
        body.b(x - 0.02, x + 0.02, 1.82, 1.96, -0.1, 0.5, 'dark')
    body.b(5.93, 5.97, 1.98, 2.08, 0.05, 0.45, 'green')
    body.b(-5.97, -5.93, 1.98, 2.08, 0.05, 0.45, 'redlight')
    # tail: the tall fin with its dorsal fillet, tailplane at its foot
    body.fin('fin', 0, 0.12, 1.95, 3.9, lambda y: -3.0 - (y - 1.95) * 0.5, lambda y: -4.6 - (y - 1.95) * 0.04,
             'paint', steps=7, edge=0.22)
    body.beam('fillet', -0.05, 0.05, (-1.8, 1.97), (-3.1, 2.25), 0.1, 'paint')
    for sg in (-1, 1):
        body.wing('stab_' + ('r' if sg > 0 else 'l'), sg * 0.15, sg * 2.2, lambda x: -3.72 - 0.08 * x,
                  lambda x: -4.6 + 0.06 * x, 1.96, 2.04, 'paint', steps=4, edge=0.1)
    # sponsons for the main gear along the lower sides, the gear itself, the nose leg
    for sg in (-1, 1):
        a, b = sorted((sg * 0.5, sg * 0.86))
        body.oct(a, b, 0.45, 1.1, -1.3, 0.9, 0.1, 'paint')
        jet_gear(root, body, 'r' + ('r' if sg > 0 else 'l'), sg * 0.7, -0.2, 0.25, 0.5)
    jet_gear(root, body, 'f', 0, 3.4, 0.2, 0.62)
    # sensor ball under the nose, turning with the gunner's view
    tur = root.child('turret', (-0.3, 0.6, 3.25))
    tur.b(-0.34, -0.26, 0.56, 0.62, 3.21, 3.29, 'dark')
    gun = tur.child('gun', (-0.3, 0.46, 3.25))
    gun.cyl_x('ball', -0.3, 0.46, 3.25, 0.12, 0.22, 'dark', n=4)
    gun.b(-0.36, -0.24, 0.41, 0.51, 3.36, 3.38, 'glass')
    return scale_vehicle(root, AC130_K, tex=2), Painter('ac130', 'ghost')


VEHICLES = {'jeep': jeep, 'tank': tank, 'ifv': ifv, 'rocket_truck': rocket_truck, 'missile_truck': missile_truck,
            'supply_truck': supply_truck,
            'attack_helicopter': helicopter, 'little_bird': little_bird, 'transport_helicopter': transport_helicopter, 'hmg_tripod': hmg_tripod, 'mortar': mortar,
            'mrap': mrap, 'fennek': fennek, 'stryker_mgs': stryker_mgs, 'gepard': gepard, 'wiesel': wiesel, 'leopard2': leopard2, 'puma': puma,
            'pzh2000': pzh2000, 'm270': m270, 'aav': aav, 'patrol_boat': patrol_boat, 'landing_craft': landing_craft,
            'predator': predator, 'fpv_drone': fpv_drone, 'v22': v22, 'a10': a10, 'f35': f35,
            'eurofighter': eurofighter, 'b21': b21, 'ac130': ac130,
            'defense_mg': defense_mg, 'defense_cram': defense_cram, 'defense_sam': defense_sam, 'defense_at': defense_at,
            'cruise_missile': cruise_missile}

if __name__ == '__main__':
    import nation_vehicles
    VEHICLES.update(nation_vehicles.VEHICLES)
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
