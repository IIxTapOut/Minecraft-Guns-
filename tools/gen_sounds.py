#!/usr/bin/env python3
"""
Procedural sound synthesis for Modern Arms (no third-party samples -> no licensing issues).
Each gunshot is built from physically motivated layers:
  * supersonic crack (N-wave) for rifle calibres
  * muzzle blast: broadband noise burst, low-passed by calibre/barrel
  * low-frequency body "thump" (pressure wave)
  * mechanical action transient (bolt carrier cycling)
  * outdoor reflection tail
Requires numpy, scipy and ffmpeg (libvorbis). Writes mono OGG files.
"""
import os, subprocess, tempfile, zlib
import numpy as np
from scipy.signal import butter, sosfilt
from scipy.io import wavfile

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'sounds')


def lp(x, fc, order=2):
    return sosfilt(butter(order, min(fc, SR / 2 - 100) / (SR / 2), 'low', output='sos'), x)


def hp(x, fc, order=2):
    return sosfilt(butter(order, fc / (SR / 2), 'high', output='sos'), x)


def bp(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo / (SR / 2), min(hi, SR / 2 - 100) / (SR / 2)], 'band', output='sos'), x)


def env(n, attack, tau):
    t = np.arange(n) / SR
    e = np.exp(-t / tau)
    a = int(attack * SR)
    if a > 0:
        e[:a] *= np.linspace(0, 1, a)
    return e


def silence(sec):
    return np.zeros(int(sec * SR))


def place(buf, sig, at):
    i = int(at * SR)
    end = min(len(buf), i + len(sig))
    buf[i:end] += sig[:end - i]


def click(rng, f=3500, tau=0.004, amp=1.0, noise=0.6, length=0.06):
    n = int(length * SR)
    t = np.arange(n) / SR
    s = np.zeros(n)
    for k, ff in enumerate([f, f * 1.47, f * 2.31]):
        s += np.sin(2 * np.pi * ff * t + rng.uniform(0, 6)) * np.exp(-t / (tau / (1 + k * 0.6))) / (1 + k)
    nz = hp(rng.standard_normal(n), 1500) * env(n, 0.0002, tau * 0.5) * noise
    return (s + nz) * amp


def finish(x, peak=0.89, drive=1.6):
    x = np.tanh(x * drive) / np.tanh(drive)
    x = x - np.mean(x)
    m = np.max(np.abs(x)) or 1
    x = x / m * peak
    fade = int(0.01 * SR)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x


def save(name, x):
    path = os.path.join(OUT, name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as tmp:
        wavfile.write(tmp.name, SR, (np.clip(x, -1, 1) * 32767).astype(np.int16))
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp.name, '-ac', '1', '-c:a', 'libvorbis', '-q:a', '5', path], check=True)
    os.unlink(tmp.name)


def gunshot(seed, tau, cutoff, thump, thump_f, tail, crack=0.0, mech=0.0, length=None, brightness=1.0):
    rng = np.random.default_rng(seed)
    L = length or (0.25 + tail)
    n = int(L * SR)
    out = np.zeros(n)
    t = np.arange(n) / SR
    # supersonic crack: very short N-wave, bright
    if crack > 0:
        m = int(0.0012 * SR)
        nw = np.linspace(1, -1, m) * crack
        nw = hp(np.concatenate([nw, np.zeros(200)]), 800)
        place(out, nw * 1.2, 0.0)
    # muzzle blast
    blast = rng.standard_normal(n) * env(n, 0.0006, tau)
    blast = lp(blast, cutoff * rng.uniform(0.92, 1.08), 2) * 1.0 + hp(blast, 3000) * 0.25 * brightness
    place(out, blast * 1.6, 0.0008)
    # body thump (pressure wave, pitch dropping)
    f = thump_f * (1 + 0.8 * np.exp(-t / 0.02))
    ph = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(ph) * env(n, 0.001, 0.035 + thump * 0.03) * thump
    place(out, body * 1.3, 0.0)
    # mechanical action
    if mech > 0:
        place(out, click(rng, rng.uniform(2200, 3200), 0.006, mech * 0.35), 0.035 + rng.uniform(0, 0.01))
        place(out, click(rng, rng.uniform(1600, 2400), 0.008, mech * 0.3), 0.07 + rng.uniform(0, 0.01))
    # outdoor reflections / reverb tail
    tl = rng.standard_normal(n) * env(n, 0.03, tail * 0.35)
    tl = lp(tl, cutoff * 0.35, 2) * 0.22
    for k, d in enumerate([0.09, 0.17, 0.29]):
        place(out, tl[: n - int(d * SR)] * (0.8 - k * 0.2), d * rng.uniform(0.85, 1.15))
    return finish(out, drive=1.8)


GUNS = {
    #               tau    cutoff thump  f    tail crack mech  len
    'glock_17':      (0.018, 6500, 0.55, 120, 0.45, 0.0, 0.5, None, 1.0),
    'm1911':         (0.022, 4800, 0.75, 95, 0.5, 0.0, 0.5, None, 0.9),
    'desert_eagle':  (0.035, 3800, 1.05, 72, 0.9, 0.3, 0.6, None, 1.0),
    'mp5':           (0.016, 6000, 0.45, 115, 0.35, 0.0, 0.7, 0.55, 0.9),
    'uzi':           (0.017, 5200, 0.5, 105, 0.35, 0.0, 0.8, 0.55, 0.8),
    'p90':           (0.015, 7500, 0.4, 130, 0.35, 0.5, 0.6, 0.5, 1.2),
    'ak47':          (0.03, 4200, 0.85, 80, 0.75, 0.8, 0.6, 0.85, 1.0),
    'm4a1':          (0.024, 5600, 0.7, 92, 0.65, 0.9, 0.5, 0.8, 1.2),
    'aug':           (0.024, 5400, 0.7, 90, 0.65, 0.9, 0.5, 0.8, 1.1),
    'remington_870': (0.06, 2600, 1.25, 60, 1.0, 0.0, 0.0, None, 0.8),
    'benelli_m4':    (0.05, 2900, 1.15, 64, 0.9, 0.0, 0.4, None, 0.8),
    'svd':           (0.04, 3600, 1.0, 72, 1.2, 1.0, 0.4, None, 1.1),
    'm24':           (0.05, 3300, 1.1, 66, 1.4, 1.0, 0.0, None, 1.1),
    'barrett_m82':   (0.085, 1900, 1.7, 45, 2.0, 1.0, 0.5, None, 0.8),
    'm249':          (0.026, 5200, 0.75, 88, 0.6, 0.9, 0.6, 0.7, 1.1),
    'pkm':           (0.032, 4000, 0.9, 76, 0.7, 1.0, 0.7, 0.75, 1.0),
}


def suppressed(seed, rifle):
    rng = np.random.default_rng(seed)
    n = int(0.45 * SR)
    out = np.zeros(n)
    if rifle:
        m = int(0.0010 * SR)
        place(out, hp(np.concatenate([np.linspace(1, -1, m) * 0.5, np.zeros(200)]), 1200), 0.0)
    puff = lp(rng.standard_normal(n), 1300) * env(n, 0.002, 0.018)
    place(out, puff * 1.2, 0.001)
    place(out, click(rng, 2600, 0.006, 0.6), 0.02)
    place(out, click(rng, 1900, 0.008, 0.5), 0.055)
    return finish(out, peak=0.7, drive=1.2)


def metal_slide(rng, length, f0=900, f1=2200, amp=0.4):
    n = int(length * SR)
    s = bp(rng.standard_normal(n), f0, f1) * np.hanning(n) * amp
    return s


def mech_sounds():
    rng = np.random.default_rng(7)
    def mk(parts, length):
        out = silence(length)
        for sig, at in parts:
            place(out, sig, at)
        return finish(out, peak=0.8, drive=1.3)
    save('mech/mag_out', mk([(click(rng, 2600, 0.006, 0.9), 0.0), (metal_slide(rng, 0.18, 700, 2500, 0.5), 0.02),
                             (click(rng, 1400, 0.01, 0.5), 0.2)], 0.45))
    save('mech/mag_in', mk([(metal_slide(rng, 0.12, 800, 2400, 0.4), 0.0), (click(rng, 2100, 0.008, 1.0), 0.12),
                            (click(rng, 3200, 0.004, 0.8), 0.135)], 0.4))
    save('mech/charge', mk([(click(rng, 1800, 0.008, 0.8), 0.0), (metal_slide(rng, 0.09, 1000, 3000, 0.5), 0.01),
                            (click(rng, 2400, 0.007, 1.0), 0.14), (click(rng, 3000, 0.005, 0.7), 0.16)], 0.4))
    save('mech/bolt', mk([(click(rng, 1500, 0.01, 0.8), 0.0), (metal_slide(rng, 0.12, 900, 2600, 0.5), 0.06),
                          (click(rng, 2200, 0.006, 0.8), 0.2), (metal_slide(rng, 0.1, 900, 2600, 0.45), 0.3),
                          (click(rng, 2800, 0.006, 1.0), 0.42), (click(rng, 1700, 0.008, 0.7), 0.5)], 0.7))
    save('mech/pump', mk([(metal_slide(rng, 0.1, 500, 2000, 0.7), 0.0), (click(rng, 1300, 0.012, 1.0), 0.1),
                          (metal_slide(rng, 0.09, 500, 2000, 0.7), 0.17), (click(rng, 1900, 0.01, 1.0), 0.27)], 0.45))
    save('mech/shell_insert', mk([(metal_slide(rng, 0.06, 600, 1800, 0.4), 0.0), (click(rng, 1500, 0.01, 0.8), 0.06)], 0.22))
    belt = [(click(rng, rng.uniform(1500, 3500), 0.004, rng.uniform(0.3, 0.6)), 0.02 * i + rng.uniform(0, 0.01)) for i in range(14)]
    save('mech/belt', mk(belt + [(click(rng, 1600, 0.012, 1.0), 0.35)], 0.6))
    save('mech/dry_fire', mk([(click(rng, 3200, 0.003, 1.0, noise=0.9), 0.0)], 0.12))
    save('mech/fire_mode', mk([(click(rng, 4200, 0.002, 0.7), 0.0), (click(rng, 3600, 0.002, 0.4), 0.04)], 0.12))
    save('mech/attach', mk([(metal_slide(rng, 0.08, 1200, 4000, 0.4), 0.0), (click(rng, 2800, 0.005, 0.9), 0.09),
                            (click(rng, 3800, 0.003, 0.6), 0.13)], 0.3))


def ui_and_impacts():
    rng = np.random.default_rng(99)
    n = int(0.08 * SR)
    t = np.arange(n) / SR
    tick = np.sin(2 * np.pi * 2900 * t) * np.exp(-t / 0.012) + hp(rng.standard_normal(n), 4000) * np.exp(-t / 0.002) * 0.5
    save('ui/hit_marker', finish(tick, peak=0.6, drive=1.0))
    n = int(0.35 * SR)
    t = np.arange(n) / SR
    ping = (np.sin(2 * np.pi * 1850 * t) + 0.5 * np.sin(2 * np.pi * 3720 * t) + 0.25 * np.sin(2 * np.pi * 5530 * t)) * np.exp(-t / 0.07)
    save('ui/headshot', finish(ping, peak=0.65, drive=1.0))
    for i in range(1, 4):
        n = int(0.35 * SR)
        x = np.zeros(n)
        nz = bp(rng.standard_normal(n), 300, 5000) * env(n, 0.0005, 0.012)
        place(x, nz * 1.2, 0)
        place(x, lp(rng.standard_normal(n), 900) * env(n, 0.001, 0.04) * 0.6, 0)
        if i == 3:  # ricochet whine
            m = int(0.25 * SR)
            tt = np.arange(m) / SR
            f = 3200 - 1800 * tt / 0.25
            place(x, np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt / 0.08) * 0.35, 0.01)
        save(f'impact/impact_{i}', finish(x, peak=0.75, drive=1.4))
    n = int(0.4 * SR)
    t = np.arange(n) / SR
    w = bp(rng.standard_normal(n), 600, 4000) * np.exp(-((t - 0.15) / 0.05) ** 2)
    save('impact/flyby', finish(w, peak=0.6))


def grenade_extras():
    # tinnitus after a flashbang: high whine with slow beating, fading out over ~4 s
    n = int(4.2 * SR)
    t = np.arange(n) / SR
    tone = np.sin(2 * np.pi * 3950 * t) + 0.6 * np.sin(2 * np.pi * 3957 * t) + 0.15 * np.sin(2 * np.pi * 7900 * t)
    e = np.minimum(1, t / 0.05) * np.exp(-t / 1.6)
    save('grenade/ring', finish(tone * e, peak=0.5, drive=1.0))
    # grenade bouncing on the ground: dull metallic clink
    rng = np.random.default_rng(5)
    for i in range(1, 3):
        n = int(0.18 * SR)
        t = np.arange(n) / SR
        f = 1650 + 300 * i
        x = (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 2.7 * t)) * np.exp(-t / 0.03)
        x += bp(rng.standard_normal(n), 200, 2500) * np.exp(-t / 0.008) * 1.5
        save(f'grenade/bounce_{i}', finish(x, peak=0.55, drive=1.3))


def plane():
    """Distant transport plane passing overhead: propeller drone with doppler shift and distance filtering."""
    rng = np.random.default_rng(77)
    dur = 10.0
    n = int(dur * SR)
    t = np.arange(n) / SR
    v, c, alt = 70.0, 343.0, 160.0                 # speed m/s, sound speed, altitude
    x = (t - dur * 0.45) * v                       # closest approach a bit before the middle
    r = np.sqrt(x ** 2 + alt ** 2)
    radial = x / r * v                             # >0 receding
    f0 = 92.0 * c / (c + radial)
    phase = 2 * np.pi * np.cumsum(f0) / SR
    tone = sum(np.sin(k * phase + rng.uniform(0, 6)) / k ** 0.9 for k in range(1, 14))
    tone *= 1 + 0.25 * np.sin(2 * np.pi * 4.5 * t)     # beating of the two engines
    rumble = lp(rng.standard_normal(n), 260) * 2.5
    sig = tone * 0.8 + rumble
    loud = (alt / r) ** 1.4
    near = lp(sig, 2200) * loud
    far = lp(sig, 500) * loud
    mix = np.clip((alt / r) ** 2, 0, 1)
    out = near * mix + far * (1 - mix)
    out *= np.minimum(1, t / 1.5) * np.minimum(1, (dur - t) / 2.0)
    save('event/plane', finish(out, peak=0.8, drive=1.2))


def main():
    for gid, (tau, cut, th, tf, tail, crack, mech, length, bright) in GUNS.items():
        for v in range(1, 4):
            x = gunshot(zlib.crc32(f"{gid}{v}".encode()) & 0xFFFF, tau, cut, th, tf, tail, crack, mech, length, bright)
            save(f'shot/{gid}_{v}', x)
    for v in range(1, 3):
        save(f'shot/suppressed_pistol_{v}', suppressed(100 + v, False))
        save(f'shot/suppressed_rifle_{v}', suppressed(200 + v, True))
    save('shot/distant_1', lp(gunshot(5, 0.05, 1200, 0.6, 60, 1.5), 900))
    mech_sounds()
    ui_and_impacts()
    grenade_extras()
    plane()
    print('sounds generated')


if __name__ == '__main__':
    import sys
    if len(sys.argv) > 1 and sys.argv[1] == 'grenade':
        grenade_extras()
    elif len(sys.argv) > 1 and sys.argv[1] == 'plane':
        plane()
    else:
        main()
