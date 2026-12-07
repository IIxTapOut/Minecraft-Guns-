#!/usr/bin/env python3
"""Finds pieces of a vehicle model that touch nothing else (floating tailplanes, fins standing above the hull...).
Every box is taken as its world-space bounding box; boxes that overlap or touch (within TOL) are joined; every
group apart from the biggest is listed with the parts it is made of. Usage: check_floating.py [vehicle ...]"""
import sys
import numpy as np
import gen_vehicles as gv

TOL = 0.02
# things meant to stand apart: the afterburner flame behind the nozzle
SKIP = ('burner',)


def boxes(root):
    out = []

    def rec(p, M, t, path):
        if p.name in SKIP:
            return
        R = gv.rotm(*p.rot)
        piv = np.array(p.pivot)
        M2 = M @ R
        t2 = M @ (piv - R @ piv) + t
        for bx in p.boxes:
            cs = np.array([[x, y, z] for x in (bx.x0, bx.x1) for y in (bx.y0, bx.y1) for z in (bx.z0, bx.z1)])
            w = (M2 @ cs.T).T + t2
            out.append((w.min(0), w.max(0), path + '/' + p.name + ':' + bx.mat))
        for c in p.children:
            rec(c, M2, t2, path + '/' + p.name if p.name not in ('root',) else '')
    rec(root, np.eye(3), np.zeros(3), '')
    return out


def groups(bs):
    n = len(bs)
    lo = np.array([b[0] for b in bs]); hi = np.array([b[1] for b in bs])
    parent = list(range(n))

    def find(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i
    for i in range(n):
        touch = np.all((lo <= hi[i] + TOL) & (hi >= lo[i] - TOL), axis=1)
        for j in np.nonzero(touch)[0]:
            a, b = find(i), find(j)
            if a != b:
                parent[a] = b
    comp = {}
    for i in range(n):
        comp.setdefault(find(i), []).append(i)
    return sorted(comp.values(), key=len, reverse=True)


if __name__ == '__main__':
    ids = sys.argv[1:] or list(gv.VEHICLES)
    for vid in ids:
        root, _ = gv.VEHICLES[vid]()
        bs = boxes(root)
        gs = groups(bs)
        if len(gs) == 1:
            print(f'{vid}: one piece ({len(bs)} boxes)')
            continue
        print(f'{vid}: {len(gs) - 1} loose group(s)')
        main = gs[0]
        mlo = np.array([bs[i][0] for i in main]); mhi = np.array([bs[i][1] for i in main])
        for g in gs[1:]:
            names = sorted({bs[i][2].split('/')[-1] if '_s' in bs[i][2] else bs[i][2] for i in g})
            lo = np.min([bs[i][0] for i in g], 0); hi = np.max([bs[i][1] for i in g], 0)
            # the gap to the main body: the smallest box-to-box distance
            gap = min(float(np.linalg.norm(np.maximum(0, np.maximum(mlo - bs[i][1], bs[i][0] - mhi)), axis=1).min()) for i in g)
            print(f'   gap {gap:5.3f}  {len(g):3d} boxes  {np.round(lo, 2)} .. {np.round(hi, 2)}  {", ".join(names[:5])}')
