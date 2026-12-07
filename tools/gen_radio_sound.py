#!/usr/bin/env python3
"""Field radio call of the radio operator: key-up chirp, a burst of squelch and garbled, band-limited 'voice'
(noise shaped by a syllable rhythm, like a distant transmission), and the roger beep. Uses gen_sounds' helpers."""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sounds as g  # noqa: E402

SR = g.SR


def tone(f, sec, amp):
    t = np.arange(int(sec * SR)) / SR
    return np.sin(2 * np.pi * f * t) * amp * np.minimum(1, (len(t) - np.arange(len(t))) / (0.004 * SR))


def radio_call(seed):
    rng = np.random.default_rng(seed)
    L = 1.9
    out = g.silence(L)
    g.place(out, tone(1850, 0.07, 0.35), 0.0)                        # key-up chirp
    squelch = g.bp(rng.standard_normal(int(0.12 * SR)), 900, 3800) * 0.5
    g.place(out, squelch, 0.07)
    # 'voice': noise through a voice band, chopped into syllables with a wobbling formant
    n = int(1.3 * SR)
    t = np.arange(n) / SR
    syll = np.zeros(n)
    at = 0.0
    while at < 1.25:
        d = rng.uniform(0.08, 0.2)
        i, j = int(at * SR), int(min(1.3, at + d) * SR)
        syll[i:j] = np.sin(np.linspace(0, np.pi, j - i)) * rng.uniform(0.5, 1.0)
        at += d + rng.uniform(0.02, 0.09)
    carrier = rng.standard_normal(n) + 0.6 * np.sign(np.sin(2 * np.pi * (140 + 30 * np.sin(2 * np.pi * 3 * t)) * t))
    voice = g.bp(carrier, 350, 2600, order=3) * syll
    voice = np.tanh(voice * 3.0) * 0.55
    voice += g.bp(rng.standard_normal(n), 2000, 5000) * 0.05           # hiss under it
    g.place(out, voice, 0.2)
    g.place(out, g.bp(rng.standard_normal(int(0.09 * SR)), 900, 3800) * 0.45, 1.55)  # squelch tail
    g.place(out, tone(1250, 0.09, 0.3), 1.66)                          # roger beep
    return g.finish(out, peak=0.8, drive=1.3)


if __name__ == '__main__':
    g.save('soldier/radio_call', radio_call(11))
    print('radio sound generated')
