"""Sprites for the explosion and engine particles: an animated fireball, smoke billows, a spark.

Run from anywhere: writes into src/main/resources/assets/modernarms/{textures/particle,particles}."""
import json
import math
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms')
TEX = os.path.join(RES, 'textures', 'particle')
DEF = os.path.join(RES, 'particles')
N = 32


def noise(seed, size=N, octaves=4):
    """Value noise in 0..1, tileable enough for a blob."""
    rng = np.random.default_rng(seed)
    out = np.zeros((size, size))
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        cells = 3 * 2 ** o
        g = rng.random((cells + 1, cells + 1))
        img = Image.fromarray((g * 255).astype(np.uint8)).resize((size, size), Image.BICUBIC)
        out += np.asarray(img) / 255.0 * amp
        tot += amp
        amp *= 0.5
    return out / tot


def blob(seed, rough=0.45, size=N):
    """Soft round cloud: 1 inside, fading out at a ragged edge."""
    yy, xx = np.mgrid[0:size, 0:size]
    r = np.hypot(xx - size / 2 + 0.5, yy - size / 2 + 0.5) / (size / 2)
    n = noise(seed, size)
    edge = 1.0 - r + (n - 0.5) * rough
    return np.clip(edge * 2.2, 0, 1), n, r


def save(name, rgb, alpha):
    a = np.clip(alpha, 0, 1)
    img = np.dstack([np.clip(rgb, 0, 255), a * 255]).astype(np.uint8)
    Image.fromarray(img, 'RGBA').save(os.path.join(TEX, name + '.png'))


def fireball():
    """8 frames: white-hot core, orange fire, dark red, then sooty smoke."""
    names = []
    for f in range(8):
        t = f / 7
        a, n, r = blob(100 + f, 0.5 + 0.3 * t)
        heat = np.clip((1 - r * (0.9 + t)) * (1.4 - t) + (n - 0.5) * 0.6, 0, 1)
        hot = np.array((255, 246, 210)); fire = np.array((255, 150, 40)); red = np.array((170, 46, 16))
        soot = np.array((58, 52, 48))
        h = heat[..., None]
        rgb = np.where(h > 0.66, hot * 1.0, np.where(h > 0.33, fire, red)).astype(float)
        rgb = rgb * (0.75 + 0.25 * n[..., None])
        smoke = np.clip(t * 1.3 - heat * 0.8, 0, 1)[..., None]
        rgb = rgb * (1 - smoke) + soot * smoke
        save(f'fireball_{f}', rgb, a * (0.95 - 0.25 * t))
        names.append(f'modernarms:fireball_{f}')
    return names


def smoke():
    """4 grey billows, tinted per particle (dark smoke, dust)."""
    names = []
    for k in range(4):
        a, n, r = blob(200 + k, 0.6)
        shade = 150 + 105 * np.clip(n * 1.4 - 0.2 - r * 0.3, 0, 1)
        rgb = np.dstack([shade] * 3)
        save(f'smoke_{k}', rgb, np.clip(a * 1.35, 0, 1) * (0.72 + 0.28 * n))
        names.append(f'modernarms:smoke_{k}')
    return names


def spark():
    yy, xx = np.mgrid[0:8, 0:8]
    r = np.hypot(xx - 3.5, yy - 3.5) / 4
    a = np.clip(1.2 - r * 1.3, 0, 1) ** 1.5
    rgb = np.dstack([np.full((8, 8), 255.0), 230 - r * 80, 160 - r * 120])
    Image.fromarray(np.dstack([np.clip(rgb, 0, 255), a * 255]).astype(np.uint8), 'RGBA').save(os.path.join(TEX, 'spark.png'))
    return ['modernarms:spark']


def main():
    os.makedirs(TEX, exist_ok=True)
    os.makedirs(DEF, exist_ok=True)
    fire, sm, sp = fireball(), smoke(), spark()
    defs = {'fireball': fire, 'afterburner': fire[:4], 'smoke': sm, 'dust': sm, 'exhaust': sm, 'spark': sp}
    for k, v in defs.items():
        with open(os.path.join(DEF, k + '.json'), 'w') as fh:
            json.dump({'textures': v}, fh, indent=2)
    print('particles:', ', '.join(defs))


if __name__ == '__main__':
    main()
