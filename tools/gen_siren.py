#!/usr/bin/env python3
"""Base alarm siren: a mechanical wail rising and falling (as base sirens sound), the rotor's buzz in the harmonics,
a little echo off the buildings. Four seconds, played over and over while the alarm is on. Uses gen_sounds' helpers."""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sounds as g  # noqa: E402

SR = g.SR


def siren():
    L = 4.0
    n = int(L * SR)
    t = np.arange(n) / SR
    # pitch: up over 1.6 s, holds, down over 2 s
    up = np.clip(t / 1.6, 0, 1)
    down = np.clip((t - 2.0) / 2.0, 0, 1)
    f = 260 + 440 * (np.sin(up * np.pi / 2) ** 1.5) * (1 - down ** 1.3)
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = np.sin(ph) + 0.45 * np.sin(2 * ph) + 0.25 * np.sin(3 * ph) + 0.12 * np.sin(5 * ph)
    x *= 1 + 0.08 * np.sin(2 * np.pi * 31 * t)                  # rotor chop
    x = np.tanh(x * 1.6)
    x = g.lp(x, 3200)
    out = g.silence(L)
    g.place(out, x * 0.7, 0.0)
    g.place(out, g.lp(x, 1500) * 0.22, 0.11)                     # echo
    fade = np.minimum(1, np.minimum(t / 0.05, (L - t) / 0.08))
    out[:n] *= fade
    return g.finish(out, peak=0.85, drive=1.1)


if __name__ == '__main__':
    g.save('fob/siren', siren())
    print('siren generated')
