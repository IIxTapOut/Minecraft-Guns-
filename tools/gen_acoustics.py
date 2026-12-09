#!/usr/bin/env python3
"""Sounds for the acoustics (gen_sounds.py helpers): the snap of a supersonic round passing close, the echo of a
shot off a hill or a wall, the boom of a room round a shot, a shot heard through a wall."""
import numpy as np
import gen_sounds as g
from gen_sounds import SR, lp, hp, bp, env, place, finish, save


def crack(seed):
    """A sharp N-wave (the bow shock of the round), a split second of hiss behind it, a little ring of the air."""
    rng = np.random.default_rng(seed)
    n = int(0.22 * SR)
    out = np.zeros(n)
    m = int(rng.uniform(0.0008, 0.0014) * SR)
    nw = np.concatenate([np.linspace(1, -1, m), np.zeros(64)])
    place(out, hp(nw, 600) * 1.6, 0.004)
    hiss = hp(rng.standard_normal(n), 2500) * env(n, 0.0005, 0.018) * 0.45
    place(out, hiss, 0.005)
    t = np.arange(int(0.08 * SR)) / SR
    ring = np.sin(2 * np.pi * rng.uniform(2800, 3600) * t) * np.exp(-t / 0.01) * 0.15
    place(out, ring, 0.006)
    return finish(out, peak=0.85, drive=1.3)


def echo(seed):
    """The shot coming back off a slope: no sharp edge any more, a soft swell, low, smeared by many small reflections."""
    rng = np.random.default_rng(seed)
    n = int(1.6 * SR)
    out = np.zeros(n)
    for k in range(7):
        burst = rng.standard_normal(n) * env(n, 0.012 + k * 0.004, 0.09 + k * 0.03)
        place(out, lp(burst, 900 - k * 70) * (1.0 - k * 0.11), k * rng.uniform(0.025, 0.06))
    t = np.arange(n) / SR
    body = np.sin(2 * np.pi * np.cumsum(55 * (1 + 0.4 * np.exp(-t / 0.05))) / SR) * env(n, 0.01, 0.12) * 0.5
    place(out, body, 0.0)
    tail = lp(rng.standard_normal(n), 500) * env(n, 0.1, 0.45) * 0.35
    place(out, tail, 0.08)
    return finish(lp(out, 1400), peak=0.8, drive=1.2)


def room(seed):
    """The boom of a room round a shot: a dense, low reverb tail (the dry shot plays on top of it)."""
    rng = np.random.default_rng(seed)
    n = int(1.1 * SR)
    out = np.zeros(n)
    dense = rng.standard_normal(n) * env(n, 0.004, 0.22)
    place(out, lp(dense, 2200) * 0.8 + lp(dense, 400) * 0.9, 0.008)
    for k, d in enumerate([0.011, 0.019, 0.027, 0.041, 0.057]):        # early reflections off near walls
        e = rng.standard_normal(int(0.03 * SR)) * env(int(0.03 * SR), 0.0004, 0.006)
        place(out, lp(e, 3000) * (0.7 - k * 0.1), d)
    t = np.arange(n) / SR
    boom = np.sin(2 * np.pi * np.cumsum(70 * (1 + 0.3 * np.exp(-t / 0.04))) / SR) * env(n, 0.003, 0.16) * 0.7
    place(out, boom, 0.004)
    return finish(out, peak=0.8, drive=1.4)


def muffled(seed):
    """A shot through a wall: the crack and hiss gone, a dull thud, a little low rumble behind it."""
    x = g.gunshot(seed, 0.035, 1800, 1.1, 70, 0.7, 0.0, 0.0, 0.9, 0.3)
    return finish(lp(lp(x, 420, 2), 600, 2), peak=0.85, drive=1.6)


def main():
    for v in range(1, 4):
        save(f'acoustic/crack_{v}', crack(300 + v))
        save(f'acoustic/echo_{v}', echo(310 + v))
        save(f'acoustic/muffled_{v}', muffled(330 + v))
    for v in range(1, 3):
        save(f'acoustic/room_{v}', room(320 + v))
    print('acoustic sounds generated')


if __name__ == '__main__':
    main()
