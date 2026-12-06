#!/usr/bin/env python3
"""
Gear worn on the body: night vision goggles (up/down, with a head strap when worn without a helmet), magazine
pouches on the plate carrier, the backpack and the ghillie suit. Writes

  * GearModels.java: one LayerDefinition with the boxes (head / body part space, 1/16 block, y down, -z = front),
  * textures/entity/gear.png (box UV layout, painted per material),
  * textures/entity/ghillie.png (64x32 humanoid armour layout, shaggy with holes) and a transparent armour layer,
  * item icons and the binoculars / night vision screen overlays.
"""
import math, os, random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

import gen_items as gi

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')
JAVA = os.path.join(HERE, '..', 'src', 'main', 'java', 'de', 'modernarms', 'client', 'model', 'GearModels.java')

MAT = {
    'nvg': (46, 50, 46), 'nvg_dark': (26, 28, 26), 'lens': (40, 92, 64), 'mount': (70, 72, 70), 'strap': (58, 56, 46),
    'pouch': (118, 108, 74), 'pouch_flap': (100, 92, 62), 'pack': (90, 96, 60), 'pack_dark': (70, 76, 48),
    'bedroll': (146, 132, 94), 'buckle': (30, 30, 30),
}

# part -> (pivot, [(x0, y0, z0, w, h, d, material)])
PARTS = {
    # goggles hinge on a mount at the brow of the helmet; the renderer swings them up out of the face
    'nvg': ((0, -8, -5.5), [
        (-1, -9.5, -6.2, 2, 2, 1.2, 'mount'),
        (-0.6, -7.6, -6.6, 1.2, 2.2, 1, 'mount'),
        (-3.6, -6, -7.6, 7.2, 2.4, 2.4, 'nvg'),
        (-3.5, -6.2, -9.8, 3, 3, 2.2, 'nvg'),
        (0.5, -6.2, -9.8, 3, 3, 2.2, 'nvg'),
        (-3.2, -5.9, -10.0, 2.4, 2.4, 0.2, 'lens'),
        (0.8, -5.9, -10.0, 2.4, 2.4, 0.2, 'lens'),
        (-4.2, -5.6, -7.2, 0.6, 1.4, 1.4, 'nvg_dark'),
    ]),
    # head harness for the goggles without a helmet
    'strap': ((0, 0, 0), [
        (-4.3, -7, -4.3, 8.6, 1, 0.3, 'strap'),
        (-4.3, -7, 4.0, 8.6, 1, 0.3, 'strap'),
        (-4.3, -7, -4.0, 0.3, 1, 8, 'strap'),
        (4.0, -7, -4.0, 0.3, 1, 8, 'strap'),
        (-0.5, -8.3, -4.0, 1, 0.3, 8, 'strap'),
        (-1.2, -9.0, -5.0, 2.4, 2.4, 1, 'mount'),
    ]),
    'pouches': ((0, 0, 0), [
        (-3.8, 5, -4.4, 2.2, 3.6, 1.4, 'pouch'),
        (-1.1, 5, -4.4, 2.2, 3.6, 1.4, 'pouch'),
        (1.6, 5, -4.4, 2.2, 3.6, 1.4, 'pouch'),
        (-3.9, 4.6, -4.6, 2.4, 1.0, 1.6, 'pouch_flap'),
        (-1.2, 4.6, -4.6, 2.4, 1.0, 1.6, 'pouch_flap'),
        (1.5, 4.6, -4.6, 2.4, 1.0, 1.6, 'pouch_flap'),
        (-3.6, 1.0, -4.0, 2.4, 2.4, 1.0, 'pouch'),     # radio / admin pouch
        (-4.8, 8.0, -2.4, 1.0, 3.0, 2.6, 'pouch'),      # side pouch
    ]),
    'backpack': ((0, 0, 0), [
        (-4, 0.8, 3.0, 8, 9.6, 4, 'pack'),
        (-4.2, 0.2, 2.8, 8.4, 3.2, 4.4, 'pack_dark'),    # lid
        (-5.2, 5, 3.6, 1.2, 4.4, 2.8, 'pack_dark'),      # side pockets
        (4.0, 5, 3.6, 1.2, 4.4, 2.8, 'pack_dark'),
        (-3, 4.5, 7.0, 6, 4, 0.8, 'pack_dark'),          # front pocket
        (-1.0, 2.8, 7.0, 2, 1, 0.9, 'buckle'),
        (-4.6, 10.4, 3.4, 9.2, 2.4, 2.8, 'bedroll'),     # sleeping mat
        (-3.2, -0.4, -2.6, 1.2, 1.2, 5.6, 'strap'),      # shoulder straps
        (2.0, -0.4, -2.6, 1.2, 1.2, 5.6, 'strap'),
        (-3.2, 0.8, -2.7, 1.2, 8, 0.3, 'strap'),
        (2.0, 0.8, -2.7, 1.2, 8, 0.3, 'strap'),
    ]),
}


def uv_size(w, h, d):
    W, H, D = (max(1, math.ceil(v)) for v in (w, h, d))
    return 2 * D + 2 * W, D + H, (W, H, D)


def bake():
    size = 128
    img = np.zeros((size, size, 4))
    rng = np.random.default_rng(11)
    x = y = row = 0
    uvs = {}
    for name, (_, boxes) in PARTS.items():
        for i, b in enumerate(boxes):
            rw, rh, (W, H, D) = uv_size(*b[3:6])
            if x + rw > size:
                x, y, row = 0, y + row, 0
            uvs[(name, i)] = (x, y)
            col = np.array(MAT[b[6]], float)
            reg = np.zeros((rh, rw, 3)) + col
            reg += rng.normal(0, 3.5, (rh, rw))[..., None]
            if b[6] in ('pouch', 'pouch_flap', 'pack', 'pack_dark', 'strap', 'bedroll'):
                yy, xx = np.mgrid[0:rh, 0:rw]
                reg[(xx + yy) % 2 == 0] -= 5                # webbing / cordura weave
            if b[6] == 'lens':
                yy, xx = np.mgrid[0:rh, 0:rw]
                reg[(xx + yy) % 3 == 0] += 25
            # darker edges per face
            for fx, fy, fw, fh in ((D, 0, W, D), (D + W, 0, W, D), (0, D, D, H), (D, D, W, H), (D + W, D, D, H),
                                   (2 * D + W, D, W, H)):
                if fw > 2 and fh > 2:
                    reg[fy, fx:fx + fw] *= 0.82
                    reg[fy + fh - 1, fx:fx + fw] *= 0.82
                    reg[fy:fy + fh, fx] *= 0.82
                    reg[fy:fy + fh, fx + fw - 1] *= 0.82
            img[y:y + rh, x:x + rw, :3] = np.clip(reg, 0, 255)
            img[y:y + rh, x:x + rw, 3] = 255
            x += rw
            row = max(row, rh)
    Image.fromarray(img.astype(np.uint8)).save(os.path.join(RES, 'textures', 'entity', 'gear.png'))
    return uvs


def write_java(uvs):
    lines = []
    for name, (pivot, boxes) in PARTS.items():
        cubes = 'CubeListBuilder.create()'
        for i, b in enumerate(boxes):
            u, v = uvs[(name, i)]
            x0, y0, z0, w, h, d = b[:6]
            # boxes are given in head/body space; the part's pivot is subtracted
            cubes += (f'.texOffs({u}, {v}).addBox({x0 - pivot[0]:.2f}f, {y0 - pivot[1]:.2f}f, {z0 - pivot[2]:.2f}f, '
                      f'{w:.2f}f, {h:.2f}f, {d:.2f}f)')
        lines.append(f'        root.addOrReplaceChild("{name}", {cubes}, PartPose.offset({pivot[0]}f, {pivot[1]}f, {pivot[2]}f));')
    src = '''package de.modernarms.client.model;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Generated by tools/gen_gear.py - do not edit. Parts: nvg, strap (head space), pouches, backpack (body space). */
public final class GearModels {
    private GearModels() {}

    public static LayerDefinition gear() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
''' + '\n'.join(lines) + '''
        return LayerDefinition.create(mesh, 128, 128);
    }
}
'''
    with open(JAVA, 'w') as f:
        f.write(src)


def ghillie():
    """64x32 humanoid armour layout: burlap strips in greens and browns, ragged with holes."""
    rng = random.Random(5)
    w, h = 64, 32
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    px = img.load()
    cols = [(74, 84, 46), (88, 96, 54), (104, 98, 62), (66, 72, 40), (120, 108, 70), (84, 70, 48), (58, 66, 38)]
    for x in range(w):
        # vertical strands: each column keeps a colour for a few pixels and drops out here and there
        c = rng.choice(cols)
        for y in range(h):
            if rng.random() < 0.3:
                c = rng.choice(cols)
            if rng.random() < 0.16:
                continue
            j = rng.randint(-8, 8)
            px[x, y] = (max(0, min(255, c[0] + j)), max(0, min(255, c[1] + j)), max(0, min(255, c[2] + j)), 255)
    img.save(os.path.join(RES, 'textures', 'entity', 'ghillie.png'))
    # the vanilla armour layer of the suit itself stays invisible (the suit is drawn by the gear layer)
    arm = os.path.join(RES, 'textures', 'models', 'armor')
    for n in (1, 2):
        Image.new('RGBA', (64, 32), (0, 0, 0, 0)).save(os.path.join(arm, f'ghillie_layer_{n}.png'))


def overlays():
    gui = os.path.join(RES, 'textures', 'gui')
    os.makedirs(gui, exist_ok=True)
    # binoculars: two overlapping round fields of view on black, soft edge
    W, H = 512, 256
    m = Image.new('L', (W, H), 0)
    d = ImageDraw.Draw(m)
    r = 118
    for cx in (W / 2 - 84, W / 2 + 84):
        d.ellipse((cx - r, H / 2 - r, cx + r, H / 2 + r), fill=255)
    m = m.filter(ImageFilter.GaussianBlur(3))
    out = Image.new('RGBA', (W, H), (0, 0, 0, 255))
    a = np.array(out)
    a[..., 3] = 255 - np.array(m)
    Image.fromarray(a).save(os.path.join(gui, 'binoculars_mask.png'))
    # night vision: dark rim around a wide oval (two tubes side by side)
    W, H = 256, 256
    yy, xx = np.mgrid[0:H, 0:W]
    dl = np.hypot((xx - W * 0.36) / (W * 0.40), (yy - H / 2) / (H * 0.47))
    dr = np.hypot((xx - W * 0.64) / (W * 0.40), (yy - H / 2) / (H * 0.47))
    dist = np.minimum(dl, dr)
    alpha = np.clip((dist - 0.78) / 0.25, 0, 1) * 255
    a = np.zeros((H, W, 4), np.uint8)
    a[..., 3] = alpha.astype(np.uint8)
    Image.fromarray(a).save(os.path.join(gui, 'nvg_mask.png'))


BK, OL, OLL, DG, GR, LG, ST = (24, 24, 24), (88, 96, 58), (116, 124, 78), (44, 48, 44), (40, 120, 80), (70, 170, 110), (96, 98, 96)
BR, TN, LT = (92, 74, 50), (150, 132, 94), (140, 104, 66)
ICONS = {
    'night_vision_goggles': ([
        "................",
        "................",
        "......####......",
        "......#SS#......",
        ".......##.......",
        "..############..",
        ".#DDDDDDDDDDDD#.",
        ".#DDDDD##DDDDD#.",
        "#DDDD#.##.#DDDD#",
        "#DGGD#....#DGGD#",
        "#GLGG#....#GLGG#",
        "#GGGD#....#GGGD#",
        "#DDDD#....#DDDD#",
        ".####......####.",
        "................",
        "................"], {'#': BK, 'D': DG, 'G': GR, 'L': LG, 'S': ST}),
    'binoculars': ([
        "................",
        "................",
        "..####....####..",
        ".#SSSS#..#SSSS#.",
        ".#DDDD####DDDD#.",
        ".#DOOD#SS#DOOD#.",
        ".#DOOD####DOOD#.",
        ".#DOOD#..#DOOD#.",
        ".#DOOD#..#DOOD#.",
        ".#DOOD#..#DOOD#.",
        ".#DDDD#..#DDDD#.",
        ".#SSSS#..#SSSS#.",
        "..####....####..",
        "................",
        "................",
        "................"], {'#': BK, 'D': DG, 'O': OL, 'S': ST}),
    'ghillie_suit': ([
        "................",
        "...O.L.B.O.L....",
        "..OLBOLOBLOBO...",
        ".BOLOBLOLOBLOB..",
        ".OLB.OBLOB.LOL..",
        "..LO.BLOBO.OB...",
        "..OB.OLBLO.LO...",
        "...L.BOLOB.O....",
        "....OLB.LOB.....",
        "....BLO.OBL.....",
        "....OL..LOB.....",
        "....LOB..BO.....",
        "....OB...OL.....",
        "...BLO...LOB....",
        "...O.L...B.O....",
        "................"], {'O': OL, 'L': OLL, 'B': BR}),
    'backpack': ([
        "................",
        ".....######.....",
        "....#DDDDDD#....",
        "...#OOOOOOOO#...",
        "..#OOOOOOOOOO#..",
        "..#DDDDDDDDDD#..",
        ".##OOOOKKOOOO##.",
        ".#D#OOOOOOOO#D#.",
        ".#D#ODDDDDDO#D#.",
        ".#D#ODOOOODO#D#.",
        ".#D#ODDDDDDO#D#.",
        "..##OOOOOOOO##..",
        "..#TTTTTTTTTT#..",
        "..#TTTTTTTTTT#..",
        "...##########...",
        "................"], {'#': BK, 'D': (70, 76, 48), 'O': OL, 'K': BK, 'T': TN}),
    'ammo_pouches': ([
        "................",
        "................",
        "................",
        ".####.####.####.",
        "#FFFF#FFFF#FFFF#",
        "#PPPP#PPPP#PPPP#",
        "#PKKP#PKKP#PKKP#",
        "#PPPP#PPPP#PPPP#",
        "#PPPP#PPPP#PPPP#",
        "#PPPP#PPPP#PPPP#",
        "#PPPP#PPPP#PPPP#",
        "################",
        "#SSSSSSSSSSSSSS#",
        "################",
        "................",
        "................"], {'#': BK, 'F': (100, 92, 62), 'P': (118, 108, 74), 'K': BK, 'S': (58, 56, 46)}),
}


def main():
    uvs = bake()
    write_java(uvs)
    ghillie()
    overlays()
    for name, (rows, pal) in ICONS.items():
        gi.save_tex(name, gi.icon(rows, pal, seed=len(name)))
    print('gear generated')


if __name__ == '__main__':
    main()

# plain white, tinted by the shader colour for full-screen filters (night vision)
Image.new('RGBA', (16, 16), (255, 255, 255, 255)).save(os.path.join(RES, 'textures', 'gui', 'white.png'))
