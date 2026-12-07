"""Infantry stances: the suppression effect icon and the darkened screen edges shown while pinned down.

Run from anywhere: writes into src/main/resources/assets/modernarms/textures/{mob_effect,misc}."""
import math
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'textures')


def effect_icon():
    """A helmet ducking under three streaks of passing rounds."""
    img = Image.new('RGBA', (18, 18), (0, 0, 0, 0))
    px = img.load()
    olive, dark, light = (104, 110, 62, 255), (62, 66, 36, 255), (140, 146, 86, 255)
    for y in range(18):
        for x in range(18):
            # helmet dome: upper half of an ellipse sitting on the bottom
            dx, dy = (x - 8.5) / 7.0, (y - 15.5) / 6.0
            if dx * dx + dy * dy <= 1 and y <= 15:
                px[x, y] = light if (x - 6) ** 2 + (y - 11) ** 2 < 3 else olive
            if y == 15 and 1 <= x <= 16:
                px[x, y] = dark
    streak = (235, 205, 120, 255)
    for i, (y, x0, x1) in enumerate(((3, 2, 13), (6, 5, 16), (8, 1, 9))):
        for x in range(x0, x1 + 1):
            fade = (x - x0) / max(1, x1 - x0)
            px[x, y] = (streak[0], streak[1], streak[2], int(70 + 185 * fade))
    path = os.path.join(RES, 'mob_effect', 'suppressed.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def vignette(size=256):
    """Black edges closing in, clear in the middle, a little ragged."""
    yy, xx = np.mgrid[0:size, 0:size]
    nx, ny = (xx + 0.5) / size * 2 - 1, (yy + 0.5) / size * 2 - 1
    r = np.sqrt((nx * 0.95) ** 2 + (ny * 1.1) ** 2)
    rng = np.random.default_rng(91)
    ang = np.arctan2(ny, nx)
    wobble = sum(rng.random() * 0.04 * np.cos(k * ang + rng.random() * 6.28) for k in range(3, 9))
    a = np.clip((r - 0.55 + wobble) / 0.75, 0, 1) ** 1.6
    img = np.dstack([np.full((size, size), 8), np.full((size, size), 6), np.full((size, size), 4), a * 235]).astype(np.uint8)
    Image.fromarray(img, 'RGBA').save(os.path.join(RES, 'misc', 'suppression.png'))


if __name__ == '__main__':
    effect_icon()
    vignette()
    print('infantry textures generated')
