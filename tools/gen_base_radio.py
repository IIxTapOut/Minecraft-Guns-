#!/usr/bin/env python3
"""Sounds of the base radio: the chime before an announcement, three music tracks for the loudspeakers (a march,
a rock tune, an evening tune with guitar and harmonica - all made up here, note by note), and birds flapping up
from the trees at a shot. Everything goes through a horn-speaker band filter. Uses gen_sounds' helpers."""
import os
import subprocess
import sys
import tempfile

import numpy as np
from scipy.io import wavfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_sounds as g  # noqa: E402

SR = g.SR


def hz(midi):
    return 440.0 * 2 ** ((midi - 69) / 12)


def adsr(n, a=0.01, d=0.08, s=0.6, r=0.08):
    e = np.ones(n) * s
    na, nd, nr = int(a * SR), int(d * SR), int(r * SR)
    na = min(na, n)
    e[:na] = np.linspace(0, 1, na)
    nd = min(nd, n - na)
    e[na:na + nd] = np.linspace(1, s, nd)
    nr = min(nr, n)
    e[n - nr:] *= np.linspace(1, 0, nr)
    return e


def brass(f, sec, amp=0.3, vib=5.0):
    n = int(sec * SR)
    t = np.arange(n) / SR
    ph = 2 * np.pi * np.cumsum(f * (1 + 0.006 * np.sin(2 * np.pi * vib * t) * np.clip(t / 0.25, 0, 1))) / SR
    x = sum(np.sin(k * ph) / k ** 0.9 for k in range(1, 9))
    x = g.lp(x, min(5000, f * 6))
    return x * adsr(n, 0.03, 0.1, 0.75, 0.06) * amp


def square(f, sec, amp=0.2, vib=0.0):
    n = int(sec * SR)
    t = np.arange(n) / SR
    ph = 2 * np.pi * np.cumsum(f * (1 + vib * np.sin(2 * np.pi * 5.5 * t))) / SR
    return np.tanh(3 * np.sin(ph)) * adsr(n, 0.02, 0.05, 0.8, 0.05) * amp


def pluck(f, sec, amp=0.4, bright=0.5, seed=0):
    """Karplus-Strong string, worked a period at a time."""
    n = int(sec * SR)
    p = max(2, int(SR / f))
    rng = np.random.default_rng(seed)
    y = np.zeros(n + 2 * p)
    y[:p] = rng.uniform(-1, 1, p)
    if bright < 1:
        y[:p] = g.lp(y[:p], 1500 + 6000 * bright)
    decay = 0.995
    for k in range(1, (n + p) // p + 1):
        prev = y[(k - 1) * p:k * p]
        before = y[(k - 1) * p - 1] if k > 1 else 0.0
        shifted = np.concatenate(([before], prev[:-1]))
        y[k * p:(k + 1) * p] = decay * 0.5 * (prev + shifted)
    return y[:n] * amp * np.linspace(1, 0.2, n)


def kick(amp=0.9):
    n = int(0.25 * SR)
    t = np.arange(n) / SR
    f = 50 + 90 * np.exp(-t * 30)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 14) * amp


def snare(rng, amp=0.5, tau=12):
    n = int(0.2 * SR)
    t = np.arange(n) / SR
    return (g.bp(rng.standard_normal(n), 1500, 7000) * 0.8 + np.sin(2 * np.pi * 190 * t) * 0.5) * np.exp(-t * tau) * amp


def hat(rng, amp=0.15, tau=60):
    n = int(0.06 * SR)
    t = np.arange(n) / SR
    return g.hp(rng.standard_normal(n), 7000) * np.exp(-t * tau) * amp


def speaker(x):
    """A horn loudspeaker on a pole: no deep bass, no shine, a little grit."""
    x = g.bp(x, 180, 5200, order=2)
    return np.tanh(x * 1.4) / 1.4


def save_q(name, x, q=3):
    path = os.path.join(g.OUT, name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as tmp:
        wavfile.write(tmp.name, SR, (np.clip(x, -1, 1) * 32767).astype(np.int16))
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp.name, '-ac', '1', '-ar', '32000', '-c:a', 'libvorbis',
                        '-q:a', str(q), path], check=True)
    os.unlink(tmp.name)


def master(x, fade=1.5):
    x = speaker(x)
    n = len(x)
    f = int(fade * SR)
    x[:int(0.05 * SR)] *= np.linspace(0, 1, int(0.05 * SR))
    x[n - f:] *= np.linspace(1, 0, f)
    return x / (np.max(np.abs(x)) + 1e-9) * 0.85


# ------------------------------------------------------------------ the chime

def chime():
    """Ding-dong-ding of a public address system: three soft bell tones, rising and falling."""
    out = g.silence(2.2)
    for i, m in enumerate((79, 76, 72)):
        n = int(1.4 * SR)
        t = np.arange(n) / SR
        f = hz(m)
        x = (np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * 2.01 * f * t) + 0.12 * np.sin(2 * np.pi * 3.02 * f * t))
        g.place(out, x * np.exp(-t * 2.6) * 0.5, 0.05 + i * 0.42)
    return g.finish(speaker(out), peak=0.8, drive=1.0)


# ------------------------------------------------------------------ track 1: a march

def march():
    bpm = 116
    beat = 60 / bpm
    rng = np.random.default_rng(11)
    # Bb major: a tune of four phrases (A A B A), in (midi, beats)
    A = [(70, 1), (74, 0.5), (77, 0.5), (82, 1.5), (81, 0.5), (79, 1), (77, 1), (74, 2),
         (75, 1), (79, 0.5), (82, 0.5), (84, 1.5), (82, 0.5), (81, 1), (79, 1), (77, 2),
         (70, 1), (74, 0.5), (77, 0.5), (82, 1.5), (81, 0.5), (79, 1), (82, 1), (84, 1), (86, 1),
         (84, 1), (81, 1), (77, 1), (79, 1), (82, 4)]
    B = [(77, 1.5), (79, 0.5), (81, 1), (77, 1), (75, 1.5), (77, 0.5), (79, 1), (75, 1),
         (74, 1.5), (75, 0.5), (77, 1), (74, 1), (72, 2), (77, 2),
         (77, 1.5), (79, 0.5), (81, 1), (82, 1), (84, 1.5), (82, 0.5), (81, 1), (79, 1),
         (77, 1), (79, 1), (81, 1), (72, 1), (77, 4)]
    tune = A + B + A
    chords = [70, 70, 75, 70, 70, 65, 70, 70, 65, 65, 72, 65, 70, 75, 65, 70]   # one per two bars (4 beats)
    total = sum(b for _, b in tune)
    L = total * beat + 2
    out = g.silence(L)
    at = 0.0
    for m, b in tune:
        g.place(out, brass(hz(m), b * beat * 0.92, 0.32), at)
        g.place(out, brass(hz(m - 12), b * beat * 0.92, 0.12, vib=4.2), at + 0.005)
        at += b * beat
    # tuba: root and fifth on the beats; snare on the off-beats with a roll now and then; bass drum on one
    nbeats = int(total)
    for i in range(nbeats):
        root = chords[(i // 4) % len(chords)] - 24
        bass = root if i % 2 == 0 else root + 7
        g.place(out, brass(hz(bass), beat * 0.6, 0.28, vib=0), i * beat)
        if i % 2 == 0:
            g.place(out, kick(0.7), i * beat)
        else:
            g.place(out, snare(rng, 0.35), i * beat)
            g.place(out, snare(rng, 0.18), (i + 0.5) * beat)
        if i % 16 == 15:
            for k in range(8):
                g.place(out, snare(rng, 0.12 + 0.03 * k, 25), (i + k / 8) * beat)
        g.place(out, hat(rng, 0.08), (i + 0.5) * beat)
    return master(out)


# ------------------------------------------------------------------ track 2: rock

def rock():
    bpm = 104
    beat = 60 / bpm
    rng = np.random.default_rng(22)
    # E minor pentatonic riff over E - G - A - E, then a lead
    riff = [(52, 0.5), (52, 0.5), (55, 0.5), (57, 0.5), (52, 0.5), (59, 0.5), (57, 0.5), (55, 0.5)]
    prog = [40, 40, 43, 45, 40, 40, 47, 45]                   # bass roots, two bars each
    bars = 24
    L = bars * 4 * beat + 2
    out = g.silence(L)
    for bar in range(bars):
        root = prog[(bar // 2) % len(prog)]
        shift = root - 40
        at = bar * 4 * beat
        for (m, b) in riff:
            g.place(out, np.tanh(square(hz(m + shift), b * beat * 0.85, 0.5) * 4) * 0.16, at)
            g.place(out, square(hz(m + shift - 12), b * beat * 0.85, 0.1), at)
            at += b * beat
        for k in range(4):
            t0 = (bar * 4 + k) * beat
            g.place(out, brass(hz(root - 12), beat * 0.45, 0.25, vib=0), t0)
            if k % 2 == 0:
                g.place(out, kick(0.8), t0)
            else:
                g.place(out, snare(rng, 0.5), t0)
            g.place(out, hat(rng, 0.12), t0)
            g.place(out, hat(rng, 0.07), t0 + beat / 2)
        if bar % 8 == 7:
            g.place(out, g.hp(rng.standard_normal(int(1.2 * SR)), 5000) * np.exp(-np.arange(int(1.2 * SR)) / SR * 3) * 0.2,
                    (bar + 1) * 4 * beat)
    # a lead over the second half
    scale = [64, 67, 69, 71, 74, 76, 79]
    at = 12 * 4 * beat
    end = bars * 4 * beat - 2 * beat
    i = 3
    while at < end:
        d = rng.choice([0.5, 0.5, 1, 1, 1.5, 2])
        i = int(np.clip(i + rng.integers(-2, 3), 0, len(scale) - 1))
        g.place(out, np.tanh(square(hz(scale[i]), d * beat * 0.9, 0.5, vib=0.006) * 3) * 0.14, at)
        at += d * beat
    return master(out)


# ------------------------------------------------------------------ track 3: evening tune

def evening():
    bpm = 84
    beat = 60 / bpm
    rng = np.random.default_rng(33)
    # G - C - D - G, picked guitar (3/4), harmonica over it
    prog = [(55, [55, 59, 62]), (48, [55, 60, 64]), (50, [54, 57, 62]), (55, [55, 59, 62]),
            (52, [55, 59, 64]), (48, [55, 60, 64]), (50, [54, 57, 62]), (55, [55, 59, 62])]
    bars = 32
    L = bars * 3 * beat + 3
    out = g.silence(L)
    for bar in range(bars):
        root, ch = prog[bar % len(prog)]
        t0 = bar * 3 * beat
        g.place(out, pluck(hz(root - 12), 1.6, 0.5, 0.3, seed=bar), t0)
        for k, note in enumerate([ch[0], ch[1], ch[2], ch[1], ch[2], ch[1]]):
            g.place(out, pluck(hz(note), 1.0, 0.22, 0.6, seed=bar * 7 + k), t0 + k * beat / 2)
    # harmonica: a slow tune on the major pentatonic, phrases with rests
    scale = [67, 69, 71, 74, 76, 79, 81]
    at = 4 * 3 * beat
    end = (bars - 2) * 3 * beat
    i = 2
    while at < end:
        phrase = rng.integers(3, 7)
        for _ in range(phrase):
            d = rng.choice([1, 1, 1.5, 2, 3])
            i = int(np.clip(i + rng.integers(-2, 3), 0, len(scale) - 1))
            x = square(hz(scale[i]), d * beat * 0.95, 0.5, vib=0.008)
            x = g.bp(x, 600, 3500) * 0.5
            g.place(out, x, at)
            at += d * beat
        at += rng.choice([3, 3, 6]) * beat
    return master(out, fade=3.0)


# ------------------------------------------------------------------ birds

def birds(seed):
    """A flock flaps up: many quick wing beats (filtered noise bursts) spreading out, a few chirps."""
    rng = np.random.default_rng(seed)
    out = g.silence(2.0)
    for b in range(9):
        start = rng.uniform(0, 0.35)
        rate = rng.uniform(11, 16)
        n = int(rng.uniform(8, 18))
        amp = rng.uniform(0.25, 0.5)
        for k in range(n):
            m = int(0.045 * SR)
            t = np.arange(m) / SR
            burst = g.bp(rng.standard_normal(m), 400, 3000) * np.sin(np.pi * t / 0.045) ** 2
            g.place(out, burst * amp * (1 - k / n * 0.7), start + k / rate)
    for c in range(4):
        m = int(0.12 * SR)
        t = np.arange(m) / SR
        f = rng.uniform(2800, 4200) * (1 + 0.3 * np.sin(2 * np.pi * 18 * t))
        g.place(out, np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * t / 0.12) * 0.2, rng.uniform(0.1, 1.2))
    return g.finish(out, peak=0.7, drive=1.0)


if __name__ == '__main__':
    g.save('fob/pa_chime', chime())
    save_q('fob/base_music_1', march())
    save_q('fob/base_music_2', rock())
    save_q('fob/base_music_3', evening())
    for i in range(3):
        g.save('ambient/birds%d' % (i + 1), birds(i + 5))
    print('base radio sounds generated')
