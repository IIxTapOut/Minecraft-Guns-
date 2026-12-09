#!/usr/bin/env python3
"""The arms dealer's skin (64x64, zombie/humanoid box-UV layout): a dark suit over an open white shirt, a gold
chain, sunglasses, slicked-back black hair and a stubble, brown leather shoes."""
import os
import random
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'textures', 'entity', 'arms_dealer.png')
img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
rnd = random.Random(5)

SKIN, STUB, HAIR = (178, 132, 100), (146, 108, 84), (26, 24, 24)
SUIT, SUIT_D, SUIT_L = (44, 46, 54), (32, 34, 40), (60, 62, 72)
SHIRT, GOLD, GLASS, FRAME = (226, 224, 216), (214, 176, 64), (20, 22, 28), (120, 110, 90)
SHOE, SHOE_D, BELT = (96, 58, 34), (70, 42, 24), (30, 24, 20)


def jit(c, a=4):
    return tuple(max(0, min(255, v + rnd.randint(-a, a))) for v in c[:3]) + (255,)


def box(u, v, w, h, d, paint):
    faces = {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h),
             'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + d + w + d, v + d, w, h)}
    for face, (x0, y0, fw, fh) in faces.items():
        for fy in range(fh):
            for fx in range(fw):
                c = paint(face, fx, fy, fw, fh)
                if c is not None:
                    img.putpixel((x0 + fx, y0 + fy), jit(c))


def head(face, x, y, w, h):
    if face == 'top':
        return HAIR
    if face == 'bottom':
        return SKIN
    if face == 'back':
        return HAIR if y <= 5 else SKIN
    if face in ('left', 'right'):
        if y <= 2 or (y <= 4 and ((face == 'left' and x <= 3) or (face == 'right' and x >= 4))):
            return HAIR
        if y == 3 and ((face == 'right' and x >= 6) or (face == 'left' and x <= 1)):
            return FRAME
        return STUB if y >= 6 else SKIN
    # front: hair line, sunglasses, a thin moustache, stubble
    if y <= 1:
        return HAIR
    if y == 3:
        if x in (1, 2, 5, 6):
            return GLASS
        if x in (0, 3, 4, 7):
            return FRAME
    if y == 4 and x in (1, 2, 5, 6):
        return GLASS
    if y == 5 and 3 <= x <= 4:
        return (156, 112, 86)
    if y == 6 and 2 <= x <= 5:
        return (120, 80, 64) if x in (3, 4) else STUB
    if y == 7:
        return STUB
    return SKIN


def hat(face, x, y, w, h):
    return None


def body(face, x, y, w, h):
    if face in ('top', 'bottom'):
        return SUIT
    if y == 10 and face != 'top':
        return BELT if not (face == 'front' and x in (3, 4)) else GOLD
    if face == 'front':
        # open collar: a V of white shirt, a gold chain across it, lapels
        if y <= 4 and abs(x - 3.5) <= 2.6 - y * 0.5:
            if y == 2 and 2 <= x <= 5:
                return GOLD
            return SHIRT
        if y <= 6 and x in (2, 5):
            return SUIT_L
        if x in (3, 4) and y in (6, 8):
            return (14, 14, 16)  # buttons
        if y == 5 and x == 6:
            return (200, 40, 40)  # a red pocket square
        return SUIT
    return SUIT_D if face == 'back' and x in (0, 7) else SUIT


def arm(face, x, y, w, h):
    if face == 'bottom' or (face != 'top' and y >= h - 2):
        return SKIN
    if face != 'top' and y == h - 3:
        return SHIRT
    if face == 'front' and y == h - 4 and x == 1:
        return GOLD  # a watch
    return SUIT if face != 'back' else SUIT_D


def leg(face, x, y, w, h):
    if face == 'bottom' or (face != 'top' and y >= h - 2):
        return SHOE if y != h - 1 else SHOE_D
    if face == 'front' and x == 1 and y < h - 2:
        return SUIT_L  # crease
    return SUIT


def main():
    box(0, 0, 8, 8, 8, head)
    box(16, 16, 8, 12, 4, body)
    box(40, 16, 4, 12, 4, arm)
    box(0, 16, 4, 12, 4, leg)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    img.save(OUT)
    print('arms dealer skin generated')


if __name__ == '__main__':
    main()
