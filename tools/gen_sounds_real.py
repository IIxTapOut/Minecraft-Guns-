"""Builds the gun sounds from the real CC0 recordings in tools/sounds_src (see CREDITS.md there).

Run tools/fetch_sounds.py first. Overwrites the synthesized shot/, mech/ and impact/ files that have a real
recording; UI sounds, the belt rattle and the fire-mode switch stay synthesized (tools/gen_sounds.py).
Everything is written mono, because Minecraft only positions mono sounds in 3D.
"""
import os
import subprocess
import tempfile

import numpy as np
from scipy import signal

HERE = os.path.dirname(__file__)
SRC = os.path.join(HERE, 'sounds_src')
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'sounds')
SR = 44100
_cache = {}


def load(key):
    if key not in _cache:
        raw = subprocess.run(['ffmpeg', '-v', 'quiet', '-i', os.path.join(SRC, key + '.ogg'), '-ac', '1',
                              '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
        x = np.frombuffer(raw, np.float32).astype(np.float64)
        _cache[key] = x - np.mean(x)
    return _cache[key]


def seg(key, start, length):
    x = load(key)
    a = max(0, int(start * SR))
    return x[a:a + int(length * SR)].copy()


def onsets(key, rel=0.3, gap=0.05):
    """Times where the envelope jumps above rel * max (transients of single shots)."""
    x = load(key)
    w = int(0.002 * SR)
    e = np.sqrt(np.convolve(x * x, np.ones(w) / w, 'same'))
    thr = rel * e.max()
    out = []
    i = w
    while i < len(e):
        if e[i] > thr and e[i - w] < thr * 0.7:
            out.append(max(0.0, i / SR - 0.004))
            i += int(gap * SR)
        else:
            i += 1
    return out


def loudest_shots(key, n, rel=0.3, gap=0.05):
    """The n onsets with the strongest first 40 ms, i.e. the shots and not the clicks between them."""
    x = load(key)
    on = onsets(key, rel, gap)
    pw = [(np.sqrt(np.mean(x[int(o * SR):int((o + 0.04) * SR)] ** 2)), o) for o in on]
    return sorted(o for _, o in sorted(pw, reverse=True)[:n])


def trim_start(x, rel=0.08):
    """Cut leading silence so the transient starts after 2 ms."""
    i = np.argmax(np.abs(x) > rel * np.abs(x).max())
    return x[max(0, i - int(0.002 * SR)):]


def fade(x, fin=0.001, fout=0.08):
    x = x.copy()
    a, b = int(fin * SR), min(len(x), int(fout * SR))
    if a: x[:a] *= np.linspace(0, 1, a)
    if b: x[-b:] *= np.linspace(1, 0, b) ** 2
    return x


def filt(x, kind, fc, order=2):
    sos = signal.butter(order, fc, kind, fs=SR, output='sos')
    return signal.sosfilt(sos, x)


def shelf(x, fc, gain_db, kind='low'):
    """Simple shelf via mixing a filtered copy."""
    g = 10 ** (gain_db / 20) - 1
    part = filt(x, 'lowpass' if kind == 'low' else 'highpass', fc)
    return x + g * part


def pitch(x, ratio):
    """Resample: ratio > 1 = higher and shorter (smaller gun / shorter barrel)."""
    if abs(ratio - 1) < 1e-4:
        return x
    n = int(len(x) / ratio)
    return signal.resample_poly(x, n, len(x)) if len(x) < 400000 else np.interp(
        np.arange(n) * ratio, np.arange(len(x)), x)


def tail(x, rt, mix, lp=3500, seed=1):
    """Adds an outdoor-ish reflection tail (exponentially decaying filtered noise IR)."""
    rng = np.random.default_rng(seed)
    n = int(rt * 1.5 * SR)
    t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t * 6.9 / rt)
    ir = filt(ir, 'lowpass', lp)
    ir[: int(0.012 * SR)] *= np.linspace(0, 1, int(0.012 * SR))
    ir /= np.sqrt(np.sum(ir ** 2))
    wet = signal.fftconvolve(x, ir)[: len(x) + n]
    out = np.zeros(len(wet))
    out[: len(x)] += x
    return out + mix * wet * (np.abs(x).max() / (np.abs(wet).max() + 1e-9))


def mix(*parts):
    n = max(len(p) for p, _ in parts)
    out = np.zeros(n)
    for p, g in parts:
        out[: len(p)] += g * p / (np.abs(p).max() + 1e-9)
    return out


def master(x, peak=0.9, drive=1.4, hp=35, length=None, decay=None, hold=0.03):
    if length:
        x = x[: int(length * SR)]
    if decay:
        # transient shaper: phone recorders pump the tail up (AGC); real shots die away fast, and a short
        # tail keeps fast automatic fire from turning into mush
        t = np.arange(len(x)) / SR
        x = x * np.where(t < hold, 1.0, np.exp(-(t - hold) / decay))
    x = filt(x, 'highpass', hp)
    x = x / (np.abs(x).max() + 1e-9)
    x = np.tanh(drive * x) / np.tanh(drive)  # gentle limiter, keeps the crack loud
    return fade(x * peak, fout=min(0.15, len(x) / SR * 0.3))


def save(name, x):
    path = os.path.join(OUT, name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as tmp:
        from scipy.io import wavfile
        wavfile.write(tmp.name, SR, (np.clip(x, -1, 1) * 32767).astype(np.int16))
    subprocess.run(['ffmpeg', '-v', 'quiet', '-y', '-i', tmp.name, '-ac', '1', '-c:a', 'libvorbis', '-q:a', '5',
                    path], check=True)
    os.unlink(tmp.name)


def shot(key, start, length):
    return trim_start(seg(key, start, length + 0.05))


# ------------------------------------------------------------------ per gun
def guns():
    v = [0.985, 1.0, 1.015]  # tiny pitch spread between the 3 variants
    G = {}

    glock = shot('glock', 0, 1.1)
    G['glock_17'] = [master(pitch(glock, r), length=1.0, decay=0.22) for r in v]

    m1911 = loudest_shots('m1911', 3, gap=0.4)
    G['m1911'] = [master(shelf(pitch(shot('m1911', o, 1.0), 0.97), 200, 3), length=1.0, decay=0.25) for o in m1911]

    de1 = shot('deagle2', 0, 1.4)
    de2 = shot('deagle', 1.0, 1.6)
    G['desert_eagle'] = [master(shelf(de1, 180, 4), length=1.3), master(de2, length=1.3),
                         master(shelf(pitch(de1, 0.97), 180, 4), length=1.3)]

    burst = [shot('rifle_burst', o, 0.095) for o in (0.0, 0.1, 0.2)]
    # SMGs: 9mm pistol body (same cartridge) + short rifle transient, tighter tail for the fast cyclic rate
    G['mp5'] = [master(tail(mix((pitch(glock, 1.04 * r)[: int(0.5 * SR)], 1.0), (burst[i], 0.35)), 0.35, 0.3),
                       length=0.6, decay=0.12) for i, r in enumerate(v)]
    G['uzi'] = [master(shelf(tail(mix((pitch(glock, 0.95 * r)[: int(0.45 * SR)], 1.0), (burst[i], 0.25)), 0.3, 0.3),
                             400, 3), length=0.55, decay=0.12) for i, r in enumerate(v)]
    G['p90'] = [master(tail(filt(pitch(b, 1.12), 'highpass', 150), 0.45, 0.55, lp=5000, seed=i), length=0.6, decay=0.12)
                for i, b in enumerate(burst)]

    G['ak47'] = [master(shot('ak47_a', 0, 1.6), length=1.4, decay=0.22), master(shot('ak47_b', 0, 1.6), length=1.4, decay=0.22),
                 master(pitch(shot('ak47_a', 0, 1.6), 0.98), length=1.4, decay=0.22)]

    m4 = shot('m4a1', 0, 1.6)
    G['m4a1'] = [master(pitch(m4, r), length=1.3, decay=0.18) for r in v]
    G['aug'] = [master(shelf(mix((pitch(m4, 1.035 * r), 1.0), (burst[i], 0.3)), 2500, 2, 'high'), length=1.2, decay=0.17)
                for i, r in enumerate(v)]

    G['remington_870'] = [master(shelf(shot('shotgun_dod', o, 1.0), 150, 3), length=1.0, decay=0.3)
                          for o in loudest_shots('shotgun_dod', 3, gap=0.5)]
    G['benelli_m4'] = [master(shot('shotgun_uts', o, 1.1), length=0.9, decay=0.18)
                       for o in loudest_shots('shotgun_uts', 3, gap=0.5)]

    sn = loudest_shots('sniper', 3, gap=0.5)
    G['svd'] = [master(pitch(shot('sniper', o, 1.5), 1.03), length=1.5, decay=0.45) for o in sn]
    G['m24'] = [master(tail(shot('rifle_65', 0.5, 1.8), 0.9, 0.25), length=1.8),
                master(shot('sniper_esr', 0, 1.5), length=1.5),
                master(pitch(shot('sniper', sn[0], 1.6), 0.97), length=1.6)]

    cal50 = shot('cal50', 0, 0.11)
    G['barrett_m82'] = [master(shelf(tail(mix((pitch(shot('sniper', o, 1.8), 0.84), 1.0),
                                              (filt(pitch(cal50, 0.9), 'lowpass', 900), 0.6)), 1.4, 0.3, lp=1500),
                                     120, 5), length=2.0, drive=1.8, decay=0.6) for o in sn]

    mg = loudest_shots('mg_burst', 6, rel=0.35, gap=0.07)
    G['m249'] = [master(tail(shot('mg_burst', o, 0.11), 0.6, 0.5, seed=i), length=0.8, decay=0.16)
                 for i, o in enumerate(mg[1:4])]
    af = loudest_shots('auto_fire', 3, gap=0.15)
    G['pkm'] = [master(shelf(tail(pitch(shot('auto_fire', o, 0.24), 0.94), 0.7, 0.45, seed=i), 150, 3), length=0.9, decay=0.18)
                for i, o in enumerate(af)]

    for gid, xs in G.items():
        for i, x in enumerate(xs, 1):
            save(f'shot/{gid}_{i}', x)
    return G


def early_guns():
    """The early survival guns, derived from the same recordings (only these files are written)."""
    v = [0.985, 1.0, 1.015]
    G = {}
    de1 = shot('deagle2', 0, 1.4)
    m1911 = loudest_shots('m1911', 3, gap=0.4)
    # .357 Magnum revolver: sharp, loud crack with a ringing tail (cylinder gap blast)
    G['sw_686'] = [master(tail(mix((shelf(pitch(de1, 1.1 * r), 250, 2), 1.0),
                                   (pitch(shot('m1911', m1911[i], 0.6), 1.05), 0.45)), 0.6, 0.3, lp=4200, seed=20 + i),
                          length=1.3, decay=0.3) for i, r in enumerate(v)]
    # side-by-side 12 gauge: longer barrels, deeper and rounder boom than the pump
    G['double_barrel'] = [master(shelf(tail(pitch(shot('shotgun_dod', o, 1.0), 0.93), 0.9, 0.3, lp=2500, seed=30 + i),
                                       120, 4), length=1.3, drive=1.6, decay=0.35)
                          for i, o in enumerate(loudest_shots('shotgun_dod', 3, gap=0.5))]
    # Mosin: full power 7.62x54R from a long barrel, a heavy crack and a rolling echo
    sn = loudest_shots('sniper', 3, gap=0.5)
    G['mosin_nagant'] = [master(shelf(tail(pitch(shot('sniper', o, 1.6), 0.95), 1.1, 0.3, lp=3000, seed=40 + i),
                                      150, 3), length=1.8, decay=0.5) for i, o in enumerate(sn)]
    for gid, xs in G.items():
        for i, x in enumerate(xs, 1):
            save(f'shot/{gid}_{i}', x)
    # break action: heavy unlatching clack when the barrels drop, solid snap when they lock up again
    save('mech/break_open', master(pitch(seg('bolt', 0.36, 0.34), 0.82), peak=0.75, drive=1.0))
    save('mech/break_close', master(mix((pitch(seg('slide_rel', 0.06, 0.22), 0.78), 1.0),
                                        (pitch(seg('bolt', 0.82, 0.25), 0.9), 0.5)), peak=0.8, drive=1.1))


def stage2():
    """Second wave of guns, derived from the same recordings (only these files are written)."""
    v = [0.985, 1.0, 1.015]
    G = {}
    burst = [shot('rifle_burst', o, 0.095) for o in (0.0, 0.1, 0.2)]
    # MP7: tiny high pressure 4.6 mm, a sharp snap with little body
    G['mp7'] = [master(tail(filt(pitch(b, 1.05 * v[i]), 'highpass', 220), 0.4, 0.5, lp=5500, seed=50 + i), length=0.55, decay=0.11)
                for i, b in enumerate(burst)]
    # AK-74: the AK action, but the big brake makes it sharper and louder to the sides
    ak = [shot('ak47_a', 0, 1.6), shot('ak47_b', 0, 1.6), pitch(shot('ak47_a', 0, 1.6), 0.98)]
    G['ak74'] = [master(shelf(pitch(x, 1.05), 2500, 3, 'high'), length=1.3, decay=0.2) for x in ak]
    # RPK: same family, longer barrel: a little deeper and rounder
    G['rpk'] = [master(shelf(tail(pitch(x, 0.95), 0.6, 0.35, seed=60 + i), 160, 2), length=1.3, decay=0.2) for i, x in enumerate(ak)]
    m4 = shot('m4a1', 0, 1.6)
    G['g36'] = [master(tail(pitch(m4, 0.97 * r), 0.5, 0.3, lp=4500, seed=70 + i), length=1.3, decay=0.18) for i, r in enumerate(v)]
    # SCAR-H: full power 7.62x51 from a short barrel: heavy, with a lot of blast
    sn = loudest_shots('sniper', 3, gap=0.5)
    G['scar_h'] = [master(shelf(mix((pitch(m4, 0.86 * v[i]), 0.8), (pitch(shot('sniper', o, 1.2), 1.08), 0.6)), 150, 3),
                          length=1.4, drive=1.4, decay=0.25) for i, o in enumerate(sn)]
    # AWM: .338 Lapua, between the M24 and the Barrett, long rolling tail
    G['awm'] = [master(shelf(tail(pitch(shot('sniper', o, 1.8), 0.9), 1.3, 0.3, lp=2500, seed=80 + i), 130, 4),
                       length=2.0, drive=1.5, decay=0.55) for i, o in enumerate(sn)]
    G['spas_12'] = [master(shelf(pitch(shot('shotgun_dod', o, 1.0), 0.96), 140, 4), length=1.1, drive=1.3, decay=0.3)
                    for o in loudest_shots('shotgun_dod', 3, gap=0.5)]
    for gid, xs in G.items():
        for i, x in enumerate(xs, 1):
            save(f'shot/{gid}_{i}', x)


def stage4():
    """Bundeswehr guns: P8, G95, G28, MG5 (the Panzerfaust 3 uses the RPG's launch)."""
    v = [0.985, 1.0, 1.015]
    G = {}
    glock = shot('glock', 0, 1.1)
    # P8: a 9 mm like the Glock, the heavier slide makes it a touch lower and rounder
    G['p8'] = [master(shelf(pitch(glock, 0.95 * r), 180, 2), length=1.0, decay=0.22) for r in v]
    m4 = shot('m4a1', 0, 1.6)
    # G95: 5.56 from a 14.5 inch barrel: the M4's crack with a fuller low end and a longer tail
    G['g95'] = [master(shelf(tail(pitch(m4, 0.95 * r), 0.6, 0.3, lp=5000, seed=110 + i), 160, 2), length=1.3, decay=0.2)
                for i, r in enumerate(v)]
    # G28: 7.62x51 marksman: the M110's mix, a little deeper and with more boom
    sn = loudest_shots('sniper', 3, gap=0.5)
    G['g28'] = [master(shelf(tail(mix((pitch(m4, 0.82 * v[i]), 0.6), (pitch(shot('sniper', o, 1.5), 0.99), 0.85)), 0.95, 0.3,
                                  lp=3000, seed=120 + i), 140, 4), length=1.7, drive=1.35, decay=0.42) for i, o in enumerate(sn)]
    # MG5: belt-fed 7.62x51: heavier than the M249, cleaner than the PKM
    af = loudest_shots('auto_fire', 3, gap=0.15)
    G['mg5'] = [master(shelf(tail(pitch(shot('auto_fire', o, 0.24), 0.9), 0.75, 0.45, seed=130 + i), 140, 3), length=0.95, decay=0.2)
                for i, o in enumerate(af)]
    for gid, xs in G.items():
        for i, x in enumerate(xs, 1):
            save(f'shot/{gid}_{i}', x)


def stage3():
    """Third wave: the M110 marksman rifle (the MP5SD always uses the suppressed pistol sound)."""
    v = [0.985, 1.0, 1.015]
    m4 = shot('m4a1', 0, 1.6)
    sn = loudest_shots('sniper', 3, gap=0.5)
    # M110: 7.62x51 from a 20 inch barrel: the SCAR-H's weight, less blast, a longer crack and tail
    xs = [master(shelf(tail(mix((pitch(m4, 0.84 * v[i]), 0.6), (pitch(shot('sniper', o, 1.5), 1.02), 0.8)), 0.9, 0.3,
                                lp=3200, seed=90 + i), 140, 3), length=1.6, drive=1.3, decay=0.4) for i, o in enumerate(sn)]
    for i, x in enumerate(xs, 1):
        save(f'shot/m110_{i}', x)


def suppressed():
    for i, o in enumerate(loudest_shots('p226_supp', 3, gap=0.3), 1):
        save(f'shot/suppressed_pistol_{i}', master(shot('p226_supp', o, 0.5), peak=0.8, length=0.5))
    for i, o in enumerate(loudest_shots('supp_sniper', 3, gap=0.5), 1):
        save(f'shot/suppressed_rifle_{i}', master(shot('supp_sniper', o, 0.6), peak=0.8, length=0.6))


def distant(G):
    """What a shot sounds like 60-250 blocks away: high frequencies are gone, the attack is smeared and
    the terrain throws back a few echoes."""
    groups = {'pistol': G['glock_17'], 'rifle': G['m4a1'], 'heavy': G['barrett_m82']}
    lps = {'pistol': 1100, 'rifle': 900, 'heavy': 600}
    for name, xs in groups.items():
        for i, x in enumerate(xs, 1):
            y = filt(x, 'lowpass', lps[name], order=4)
            smear = np.hanning(int(0.025 * SR))
            y = np.convolve(y, smear / smear.sum())
            out = np.zeros(len(y) + int(2.2 * SR))
            out[: len(y)] += y
            rng = np.random.default_rng(i)
            for d, g in [(0.22, 0.45), (0.55, 0.3), (1.05, 0.18), (1.6, 0.1)]:
                d += rng.uniform(-0.05, 0.05)
                out[int(d * SR): int(d * SR) + len(y)] += g * filt(y, 'lowpass', 600)
            out = tail(out, 1.6, 0.35, lp=700, seed=10 + i)
            save(f'shot/distant_{name}_{i}', master(out, peak=0.85, drive=1.2, length=3.0))


def mech():
    rr = 'rifle_reload'
    save('mech/mag_out', master(seg(rr, 0.03, 0.45), peak=0.7, drive=1.0))
    save('mech/mag_in', master(seg(rr, 1.36, 0.3), peak=0.75, drive=1.0))
    save('mech/charge', master(seg(rr, 1.62, 0.25), peak=0.75, drive=1.0))
    save('mech/bolt', master(seg('bolt', 0.3, 1.25), peak=0.75, drive=1.0))
    on = onsets('r870_pump', 0.35, 0.12)
    save('mech/pump', master(seg('r870_pump', on[0] - 0.03, 0.6), peak=0.8, drive=1.0))
    save('mech/shell_insert', master(seg('cal50_round', 0.0, 0.2), peak=0.7, drive=1.0))
    save('mech/dry_fire', master(seg('dry_click', 0.08, 0.1), peak=0.7, drive=1.0, hp=200))
    save('mech/slide_release', master(seg('slide_rel', 0.06, 0.22), peak=0.75, drive=1.0))


def impacts_and_grenades():
    for i, o in enumerate(loudest_shots('impacts', 3, gap=0.4), 1):
        save(f'impact/impact_{i}', master(seg('impacts', o, 0.35), peak=0.7, drive=1.0))
    ex = trim_start(load('explosion'), 0.2)
    for i, r in enumerate([1.0, 0.94, 1.06], 1):
        save(f'grenade/explosion_{i}', master(shelf(pitch(ex, r), 150, 4), peak=0.95, drive=1.8, length=3.5))
    fb = trim_start(load('flashbang'), 0.3)
    save('grenade/flashbang', master(fb, peak=0.95, drive=2.0, length=3.0))
    pin = onsets('grenade_pin', 0.4, 0.3)
    save('grenade/pin', master(seg('grenade_pin', pin[0] - 0.02, 0.35), peak=0.7, drive=1.0))


def engine_loop(f0, secs, seed, rough=0.35):
    """Seamless diesel loop: one combustion knock per firing interval (f0 Hz) through a resonant exhaust."""
    rng = np.random.default_rng(seed)
    period = int(round(SR / f0))
    pulses = int(round(secs * f0))
    n = period * pulses
    x = np.zeros(n + period * 4)
    t = np.arange(period * 3) / SR
    for i in range(pulses + 4):
        amp = 1.0 + rough * rng.standard_normal() * 0.5
        burst = rng.standard_normal(len(t)) * np.exp(-t * 90) * 0.6 + np.sin(2 * np.pi * f0 * 2 * t) * np.exp(-t * 40)
        a = i * period + int(rng.integers(0, period // 12))
        x[a:a + len(t)] += amp * burst[: len(x) - a]
    body = filt(x, 'lowpass', 420, 4)
    exhaust = filt(filt(x, 'bandpass', [f0 * 5, f0 * 9], 2), 'lowpass', 900)
    hiss = filt(rng.standard_normal(len(x)), 'bandpass', [1800, 4200], 2) * 0.03
    y = mix((body, 1.0), (exhaust, 0.45), (hiss, 0.25))
    # crossfade the overhang into the start so the loop has no seam
    f = period * 4
    out = y[:n].copy()
    w = np.linspace(0, 1, f)
    out[:f] = out[:f] * w + y[n:n + f] * (1 - w)
    out = filt(out, 'highpass', 30)
    return 0.8 * out / np.abs(out).max()


def vehicles():
    on = loudest_shots('cal50', 3)
    for i, o in enumerate(on, 1):
        x = shelf(seg('cal50', o - 0.002, 0.6), 120, 5)
        save(f'vehicle/hmg_{i}', master(x, peak=0.95, drive=1.7, decay=0.09, hold=0.025))
    # Mk 19: a hollow low "thunk" - the .50 recording pitched far down and dulled, plus the bolt slam
    for i, r in enumerate([0.42, 0.46], 1):
        thump = filt(pitch(seg('cal50', on[0] - 0.002, 0.5), r), 'lowpass', 900)
        slam = seg('bolt', 0.3, 0.2)
        save(f'vehicle/gl_{i}', master(mix((thump, 1.0), (slam, 0.35)), peak=0.9, drive=1.3, decay=0.12, hold=0.02))
    loop = engine_loop(30, 2.0, 3)
    from scipy.io import wavfile  # noqa: F401 - imported by save
    save_loop('vehicle/engine_jeep', loop)
    # starter: whirring crank that catches and revs once
    rng = np.random.default_rng(9)
    crank_t = np.arange(int(0.9 * SR)) / SR
    crank = np.sin(2 * np.pi * 7 * crank_t) ** 8 * rng.standard_normal(len(crank_t)) * 0.4
    crank = filt(crank, 'bandpass', [180, 1200]) + 0.15 * np.sin(2 * np.pi * (380 + 40 * np.sin(2 * np.pi * 7 * crank_t)) * crank_t)
    run = engine_loop(30, 1.2, 4, rough=0.6)
    env = np.minimum(1, np.arange(len(run)) / (0.15 * SR)) * (1 + 0.6 * np.exp(-np.arange(len(run)) / (0.3 * SR)))
    start = np.concatenate([crank * 0.6, run * env])
    save('vehicle/engine_start', master(start, peak=0.8, drive=1.2, hp=40))
    # ricochet off armour plate
    for i, (f1, f2) in enumerate([(3400, 1700), (2600, 1500)], 1):
        t = np.arange(int(0.45 * SR)) / SR
        f = f2 + (f1 - f2) * np.exp(-t * 9)
        ping = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 9)
        click = rng.standard_normal(len(t)) * np.exp(-t * 300)
        save(f'vehicle/ricochet_{i}', master(mix((ping, 0.7), (click, 1.0)), peak=0.75, drive=1.1, hp=300))


def armour():
    """Tank cannon, autocannon, missile launch, smoke dischargers, shell impacts and the tracked engine loop."""
    rng = np.random.default_rng(21)
    on = loudest_shots('cal50', 3)
    ex = trim_start(load('explosion'), 0.2)
    he = trim_start(load('he_blast'), 0.2)
    # 120 mm: a deep pressure wave (explosion pitched down), the muzzle crack on top, a long rolling echo
    for i, r in enumerate([0.62, 0.68], 1):
        boom = shelf(pitch(ex, r), 120, 8)
        crack = shelf(seg('cal50', on[i - 1] - 0.002, 0.4), 2000, 3)
        x = mix((boom, 1.0), (crack, 0.45), (pitch(he, 0.8), 0.4))
        save(f'vehicle/cannon_{i}', master(tail(x, 2.2, 0.5, lp=1200, seed=i), peak=0.98, drive=2.2, length=4.0))
    # 25 mm: thumping "dum" - a short low blast with a sharp crack
    for i, r in enumerate([1.05, 1.0, 0.95], 1):
        thump = filt(pitch(he, 1.25 * r), 'lowpass', 1400)
        crack = seg('cal50', on[(i - 1) % 3] - 0.002, 0.35)
        x = mix((thump[: int(0.6 * SR)], 1.0), (pitch(crack, 0.8 * r), 0.7))
        save(f'vehicle/autocannon_{i}', master(x, peak=0.95, drive=1.8, decay=0.14, hold=0.03))
    # missile: ejection pop, then the motor lights with a roaring hiss that fades into the distance
    t = np.arange(int(2.2 * SR)) / SR
    pop = filt(pitch(seg('cal50', on[0] - 0.002, 0.3), 0.5), 'lowpass', 900)
    roar = filt(rng.standard_normal(len(t)), 'bandpass', [400, 5000], 2)
    roar *= np.clip((t - 0.12) / 0.06, 0, 1) * np.exp(-np.clip(t - 0.3, 0, None) * 1.6)
    crackle = filt(rng.standard_normal(len(t)) * (rng.random(len(t)) < 0.004), 'lowpass', 3000)
    save('vehicle/atgm_launch', master(mix((pop, 1.0), (roar, 0.8), (crackle * np.exp(-t * 2), 0.3)), peak=0.9, drive=1.5, hp=60))
    # smoke dischargers: six quick hollow pops
    pops = np.zeros(int(1.2 * SR))
    gl = filt(pitch(seg('cal50', on[1] - 0.002, 0.3), 0.6), 'lowpass', 1500)
    for k in range(6):
        a = int((0.02 + k * 0.07 + rng.uniform(0, 0.02)) * SR)
        g = gl[: len(pops) - a] * (0.8 + 0.2 * rng.random())
        pops[a:a + len(g)] += g
    save('vehicle/smoke_launch', master(pops, peak=0.85, drive=1.3, hp=80))
    # shell striking armour / ground: hard crack and metallic ring
    for i, (f1, r) in enumerate([(820, 1.4), (640, 1.25)], 1):
        tt = np.arange(int(1.0 * SR)) / SR
        ring = (np.sin(2 * np.pi * f1 * tt) + 0.6 * np.sin(2 * np.pi * f1 * 2.76 * tt)) * np.exp(-tt * 6)
        hit = pitch(he, r)[: len(tt)]
        save(f'vehicle/shell_impact_{i}', master(mix((hit, 1.0), (ring, 0.35)), peak=0.92, drive=1.8, hp=50))
    # tracked engine: deep V8/V12 diesel plus the clatter of the track links, built seamless
    loop = engine_loop(17, 2.4, 11, rough=0.25)
    n = len(loop)
    clank = np.zeros(n)
    click = filt(rng.standard_normal(int(0.03 * SR)), 'bandpass', [900, 3500]) * np.exp(-np.arange(int(0.03 * SR)) / SR * 160)
    step = n / 26.0  # 26 link impacts per loop
    for k in range(26):
        a = int(k * step + rng.uniform(-0.01, 0.01) * SR) % n
        g = click * (0.6 + 0.4 * rng.random())
        idx = (a + np.arange(len(g))) % n  # wrap around: the loop stays seamless
        clank[idx] += g
    whine = np.sin(2 * np.pi * np.cumsum(np.full(n, 610.0)) / SR) * 0.05
    out = loop / np.abs(loop).max() + 0.35 * clank / np.abs(clank).max() + whine
    save_loop('vehicle/engine_tank', 0.8 * out / np.abs(out).max())


def launchers():
    """RPG-7, M72 LAW and M320: launch bang with the rocket motor's roar, and the hollow 40 mm 'bloop'."""
    rng = np.random.default_rng(33)
    on = loudest_shots('cal50', 3)
    he = trim_start(load('he_blast'), 0.2)
    for i, r in enumerate([1.0, 0.96, 1.04], 1):
        t = np.arange(int(2.6 * SR)) / SR
        # booster: a hard, flat bang (the gas escapes at both ends of the tube)
        bang = mix((shelf(pitch(he, 1.15 * r), 150, 5)[: len(t)], 1.0), (seg('cal50', on[i - 1] - 0.002, 0.3), 0.5))
        # sustainer: lights after ~0.15 s, a tearing roar that fades as the rocket flies off
        roar = filt(rng.standard_normal(len(t)), 'bandpass', [300, 6000], 2)
        roar *= np.clip((t - 0.14) / 0.04, 0, 1) * np.exp(-np.clip(t - 0.2, 0, None) * 2.2)
        crackle = filt(rng.standard_normal(len(t)) * (rng.random(len(t)) < 0.006), 'lowpass', 4000) * np.exp(-t * 2.5)
        x = mix((bang, 1.0), (roar, 0.55), (crackle, 0.3))
        save(f'shot/rpg7_{i}', master(tail(x, 1.6, 0.35, lp=1800, seed=i), peak=0.97, drive=2.0, hp=45, length=2.6))
        # M72: sharper, shorter bang, the motor burns out inside the tube - just a whoosh after it
        whoosh = filt(rng.standard_normal(len(t)), 'bandpass', [600, 5000], 2) * np.exp(-t * 5)
        x = mix((pitch(he, 1.3 * r)[: len(t)], 1.0), (seg('cal50', on[(i) % 3] - 0.002, 0.3), 0.7), (whoosh, 0.35))
        save(f'shot/m72_law_{i}', master(tail(x, 1.4, 0.35, lp=2000, seed=i + 3), peak=0.97, drive=2.0, hp=50, length=2.2))
        # M320: low-velocity 'bloop' - a soft, hollow thump with a short metallic tick
        tt = np.arange(int(0.6 * SR)) / SR
        f = 95 * r + 60 * np.exp(-tt * 40)
        body = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 14)
        puff = filt(rng.standard_normal(len(tt)), 'lowpass', 900) * np.exp(-tt * 30)
        tick = filt(rng.standard_normal(len(tt)), 'highpass', 3000) * np.exp(-tt * 400)
        save(f'shot/m320_{i}', master(mix((body, 1.0), (puff, 0.6), (tick, 0.25)), peak=0.85, drive=1.4, hp=40))


def artillery():
    """Salvo rocket launcher: each rocket leaves the tube with a tearing roar that climbs away."""
    rng = np.random.default_rng(57)
    he = trim_start(load('he_blast'), 0.2)
    for i, r in enumerate([1.0, 0.94, 1.06], 1):
        t = np.arange(int(3.0 * SR)) / SR
        # ignition: a dull thump, the motor at full thrust at once (no booster/sustainer split)
        thump = filt(pitch(he, 0.75 * r), 'lowpass', 700)[: len(t)]
        roar = filt(rng.standard_normal(len(t)), 'bandpass', [180, 4500], 2)
        # the roar swells for a moment, then recedes as the rocket climbs (and drops in pitch: Doppler)
        env = np.clip(t / 0.05, 0, 1) * np.exp(-np.clip(t - 0.35, 0, None) * 1.3)
        roar = roar * env
        low = filt(rng.standard_normal(len(t)), 'lowpass', 220) * env * 1.6
        crackle = filt(rng.standard_normal(len(t)) * (rng.random(len(t)) < 0.01), 'bandpass', [800, 5000]) * env
        x = mix((thump, 0.8), (roar, 1.0), (low, 0.6), (crackle, 0.35))
        save(f'vehicle/rocket_salvo_{i}', master(tail(x, 1.8, 0.3, lp=1500, seed=i + 7), peak=0.95, drive=1.7, hp=40, length=3.0))


def helicopter():
    """Attack helicopter: rotor loop (blade slap over turbine whine), turbine start, 30 mm chain gun, 70 mm rockets
    and the decoy flare dispensers."""
    rng = np.random.default_rng(71)
    he = trim_start(load('he_blast'), 0.2)
    on = loudest_shots('cal50', 3)
    # rotor: 11 blade passes a second, each a low thump with a slap of air on top; built periodic so it loops
    secs, rate = 2.0, 11
    n = int(secs * SR)
    period = n / (secs * rate)
    loop = np.zeros(n)
    tt = np.arange(int(0.09 * SR)) / SR
    for k in range(int(secs * rate)):
        thump = np.sin(2 * np.pi * (70 + 30 * np.exp(-tt * 60)) * tt) * np.exp(-tt * 38)
        slap = filt(rng.standard_normal(len(tt)), 'bandpass', [250, 1600]) * np.exp(-tt * 70)
        g = (1.0 + 0.08 * rng.standard_normal()) * thump + (0.55 + 0.1 * rng.random()) * slap
        a = int(k * period + rng.uniform(-0.002, 0.002) * SR)
        idx = (a + np.arange(len(g))) % n
        loop[idx] += g
    # broadband rotor wash and the turbines (two slightly detuned whines), all periodic over the loop
    wash = rng.standard_normal(n)
    wash = np.real(np.fft.ifft(np.fft.fft(wash) * (np.abs(np.fft.fftfreq(n, 1 / SR)) < 700)))
    t = np.arange(n) / SR
    whine = (np.sin(2 * np.pi * 1850 * t) + 0.6 * np.sin(2 * np.pi * 1862 * t) + 0.3 * np.sin(2 * np.pi * 3700 * t))
    out = loop / np.abs(loop).max() + 0.35 * wash / np.abs(wash).max() + 0.045 * whine
    save_loop('vehicle/heli_rotor', 0.8 * out / np.abs(out).max())
    # start: turbine light-off, the whine climbs, the blade slap comes in slowly and speeds up
    secs = 5.0
    n = int(secs * SR)
    t = np.arange(n) / SR
    spool = np.clip(t / 4.5, 0, 1)
    fw = 300 + 1550 * spool ** 0.7
    whine = np.sin(2 * np.pi * np.cumsum(fw) / SR) * (0.3 + 0.7 * spool)
    fr = 1.5 + 9.5 * spool
    phase = np.cumsum(fr) / SR
    beats = np.zeros(n)
    tt = np.arange(int(0.12 * SR)) / SR
    k = 1
    while True:
        idx = np.searchsorted(phase, k)
        if idx >= n:
            break
        g = (np.sin(2 * np.pi * 65 * tt) * np.exp(-tt * 30) + 0.5 * filt(rng.standard_normal(len(tt)), 'bandpass', [250, 1400])
             * np.exp(-tt * 60)) * spool[idx]
        e = min(n, idx + len(g))
        beats[idx:e] += g[: e - idx]
        k += 1
    ign = filt(rng.standard_normal(n), 'lowpass', 400) * np.exp(-np.clip(t - 0.3, 0, None) * 3) * (t > 0.3)
    x = mix((beats, 1.0), (whine, 0.12), (ign, 0.25))
    save('vehicle/heli_start', master(x, peak=0.85, drive=1.2, hp=35))
    # 30 mm chain gun: a sharp, hard "dunk" - higher and shorter than the 25 mm
    for i, r in enumerate([1.0, 1.05, 0.95], 1):
        thump = filt(pitch(he, 1.6 * r), 'lowpass', 2200)
        crack = seg('cal50', on[(i - 1) % 3] - 0.002, 0.3)
        x = mix((thump[: int(0.4 * SR)], 1.0), (pitch(crack, 0.9 * r), 0.8))
        save(f'vehicle/chain_gun_{i}', master(x, peak=0.95, drive=1.9, decay=0.1, hold=0.025))
    # 70 mm rocket: a crack and a short tearing whoosh that pulls away fast
    for i, r in enumerate([1.0, 1.08, 0.93], 1):
        t = np.arange(int(1.4 * SR)) / SR
        whoosh = filt(rng.standard_normal(len(t)), 'bandpass', [500, 7000], 2)
        whoosh *= np.clip(t / 0.02, 0, 1) * np.exp(-t * 3.2)
        pop = filt(pitch(he, 1.4 * r), 'lowpass', 1500)[: len(t)]
        x = mix((pop, 0.7), (whoosh, 1.0))
        save(f'vehicle/heli_rocket_{i}', master(tail(x, 1.0, 0.25, lp=2500, seed=i + 40), peak=0.92, drive=1.6, hp=60, length=1.6))
    # flares: a ripple of small pops, each followed by a hissing burn
    t = np.arange(int(1.8 * SR)) / SR
    x = np.zeros(len(t))
    for k in range(8):
        a = int((0.03 + k * 0.09 + rng.uniform(0, 0.03)) * SR)
        tt = t[: len(t) - a]
        p = filt(rng.standard_normal(len(tt)), 'bandpass', [400, 2500]) * np.exp(-tt * 120)
        hiss = filt(rng.standard_normal(len(tt)), 'bandpass', [2500, 9000]) * np.exp(-tt * 4) * 0.25
        x[a:] += (p + hiss) * (0.7 + 0.3 * rng.random())
    save('vehicle/flares', master(x, peak=0.8, drive=1.3, hp=120))


def emplacements():
    """81 mm mortar: the hollow "thoonk" of a bomb leaving the tube, and the falling whistle of the bomb coming down."""
    rng = np.random.default_rng(83)
    he = trim_start(load('he_blast'), 0.2)
    for i, r in enumerate([1.0, 0.95, 1.05], 1):
        t = np.arange(int(1.6 * SR)) / SR
        # the charge: a short, low blast swallowed by the tube
        boom = filt(pitch(he, 0.9 * r), 'lowpass', 900)[: len(t)]
        # the tube rings like a pipe (a few hollow modes, quick decay)
        ring = sum(a * np.sin(2 * np.pi * f * r * t) for f, a in [(155, 1.0), (412, 0.5), (780, 0.25)])
        ring = ring * np.exp(-t * 14)
        # the blast of air out of the muzzle
        puff = filt(rng.standard_normal(len(t)), 'bandpass', [200, 2500]) * np.exp(-t * 22)
        x = mix((boom, 0.9), (ring, 0.45), (puff, 0.5))
        save(f'vehicle/mortar_fire_{i}', master(tail(x, 1.2, 0.25, lp=1800, seed=i + 60), peak=0.92, drive=1.5, hp=45,
                                               length=1.8))
    # incoming: a whistle sliding down in pitch over ~2.5 s, getting louder as the bomb falls
    for i, r in enumerate([1.0, 0.92], 1):
        secs = 2.6
        t = np.arange(int(secs * SR)) / SR
        f = (1900 - 700 * (t / secs) ** 1.3) * r
        ph = 2 * np.pi * np.cumsum(f) / SR
        tone = np.sin(ph) + 0.3 * np.sin(2 * ph + 0.4)
        air = filt(rng.standard_normal(len(t)), 'bandpass', [900, 4000]) * 0.35
        wobble = 1 + 0.08 * np.sin(2 * np.pi * 7 * t)
        env = (0.15 + 0.85 * (t / secs) ** 2) * np.clip((secs - t) / 0.05, 0, 1)
        x = (tone * wobble + air) * env
        save(f'vehicle/mortar_whistle_{i}', master(x, peak=0.7, drive=1.1, hp=300))


def jets():
    """Jet engine loop (turbine whine over the roar of the exhaust) and the GAU-8's buzz: a burst of rounds so close
    together that they blur into one tearing note, played once per tick while the trigger is held."""
    rng = np.random.default_rng(97)
    secs = 3.0
    n = int(secs * SR)
    t = np.arange(n) / SR

    def periodic_noise(lo, hi):
        x = rng.standard_normal(n)
        f = np.abs(np.fft.fftfreq(n, 1 / SR))
        return np.real(np.fft.ifft(np.fft.fft(x) * ((f > lo) & (f < hi))))

    roar = periodic_noise(40, 900)
    hiss = periodic_noise(1500, 7000)
    rumble = periodic_noise(20, 120)
    # whole numbers of cycles over the loop so it has no seam
    def tone(f):
        return np.sin(2 * np.pi * round(f * secs) / secs * t)
    whine = tone(2650) + 0.5 * tone(2671) + 0.25 * tone(5300) + 0.4 * tone(860)
    out = (roar / np.abs(roar).max() + 0.35 * hiss / np.abs(hiss).max() + 0.6 * rumble / np.abs(rumble).max()
           + 0.07 * whine)
    save_loop('vehicle/engine_jet', 0.8 * out / np.abs(out).max())
    he = trim_start(load('he_blast'), 0.2)
    for i, r in enumerate([1.0, 1.04, 0.96], 1):
        L = int(0.16 * SR)
        x = np.zeros(L + int(0.4 * SR))
        click = filt(pitch(he, 2.2 * r), 'lowpass', 1800)[: int(0.03 * SR)]
        click = click * np.exp(-np.arange(len(click)) / SR * 90)
        rate = 65 * r  # 3900 rounds a minute
        k = 0
        while k / rate < 0.15:
            a = int(k / rate * SR)
            x[a:a + len(click)] += click * (0.85 + 0.3 * rng.random())
            k += 1
        body = filt(x, 'lowpass', 900, 2)
        x = mix((x, 0.7), (body, 1.0))
        save(f'vehicle/gau8_{i}', master(tail(x, 0.6, 0.2, lp=1500, seed=i + 90), peak=0.95, drive=1.8, hp=40, length=0.5))


def transport_helicopter():
    """UH-60 rotor loop: four big, heavy blades turning slower than the attack helicopter's, so a deeper, slower
    "wop" with a long low thump and less slap, a broad rumble of rotor wash and two turbines whining lower."""
    rng = np.random.default_rng(97)
    secs, rate = 2.0, 8.5
    n = int(secs * SR)
    nb = int(round(secs * rate))
    period = n / nb
    loop = np.zeros(n)
    tt = np.arange(int(0.14 * SR)) / SR
    for k in range(nb):
        # each blade pass: a deep thump that sags in pitch, a soft swish of air behind it
        thump = np.sin(2 * np.pi * (48 + 26 * np.exp(-tt * 45)) * tt) * np.exp(-tt * 26)
        body = np.sin(2 * np.pi * 96 * tt) * np.exp(-tt * 40) * 0.35
        slap = filt(rng.standard_normal(len(tt)), 'bandpass', [180, 900]) * np.exp(-tt * 55)
        g = (1.0 + 0.06 * rng.standard_normal()) * (thump + body) + (0.32 + 0.08 * rng.random()) * slap
        a = int(k * period + rng.uniform(-0.002, 0.002) * SR)
        idx = (a + np.arange(len(g))) % n
        loop[idx] += g
    # the rotor wash: low broadband rumble, periodic over the loop
    wash = rng.standard_normal(n)
    f = np.abs(np.fft.fftfreq(n, 1 / SR))
    wash = np.real(np.fft.ifft(np.fft.fft(wash) * (f < 450) * (f > 25)))
    t = np.arange(n) / SR
    # twin turbines, lower and a touch apart, with the gearbox hum underneath
    whine = (np.sin(2 * np.pi * 1450 * t) + 0.7 * np.sin(2 * np.pi * 1458.5 * t) + 0.25 * np.sin(2 * np.pi * 2900 * t))
    hum = np.sin(2 * np.pi * 210 * t) * 0.5 + np.sin(2 * np.pi * 420 * t) * 0.2
    out = loop / np.abs(loop).max() + 0.42 * wash / np.abs(wash).max() + 0.035 * whine + 0.05 * hum
    save_loop('vehicle/uh60_rotor', 0.82 * out / np.abs(out).max())


def defences():
    """The fixed defences of the base: the .50 cal of the remote weapon station with the clack of its solenoid and
    feed, the close-in defence gun's tearing buzz (75 rounds a second, the drive motor whining under it), the air
    defence missile's heavy launch (ejection thump, ignition, a long roar that fades as it climbs away) and the
    anti-tank missile's soft launch (a pop that throws it out, a short pause, then the motor lights)."""
    rng = np.random.default_rng(131)
    on = loudest_shots('cal50', 3)
    he = trim_start(load('he_blast'), 0.2)
    for i, o in enumerate(on, 1):
        shot = shelf(seg('cal50', o - 0.002, 0.6), 160, 4)
        t = np.arange(int(0.6 * SR)) / SR
        clack = filt(rng.standard_normal(len(t)), 'bandpass', [1800, 5200]) * np.exp(-t * 160)
        ping = np.sin(2 * np.pi * 2750 * t) * np.exp(-t * 90) * 0.5
        feed = np.zeros(len(t))
        a = int(0.045 * SR)
        feed[a:] = (filt(rng.standard_normal(len(t) - a), 'bandpass', [900, 3000]) * np.exp(-t[:len(t) - a] * 120))
        x = mix((shot, 1.0), (clack + ping, 0.18), (feed, 0.12))
        save(f'vehicle/rws_mg_{i}', master(tail(x, 0.9, 0.22, lp=2200, seed=i + 130), peak=0.95, drive=1.7, decay=0.1,
                                          hold=0.025, length=0.9))
    for i, r in enumerate([1.0, 1.03, 0.97], 1):
        L = 0.3
        x = np.zeros(int((L + 0.45) * SR))
        click = filt(pitch(he, 2.7 * r), 'lowpass', 2600)[: int(0.025 * SR)]
        click = click * np.exp(-np.arange(len(click)) / SR * 110)
        crack = pitch(seg('cal50', on[(i - 1) % 3] - 0.002, 0.05), 1.5)[: int(0.02 * SR)]
        rate = 75 * r
        k = 0
        while k / rate < L:
            a = int((k / rate + rng.uniform(-0.0006, 0.0006)) * SR)
            a = max(0, a)
            x[a:a + len(click)] += click * (0.85 + 0.3 * rng.random())
            x[a:a + len(crack)] += 0.35 * crack / (np.abs(crack).max() + 1e-9) * np.abs(click).max()
            k += 1
        body = filt(x, 'lowpass', 1100, 2)
        t = np.arange(len(x)) / SR
        whine = (np.sin(2 * np.pi * 1180 * r * t) + 0.4 * np.sin(2 * np.pi * 2360 * r * t)) * np.clip((L + 0.05 - t) / 0.05, 0, 1)
        y = mix((x, 0.75), (body, 1.0), (whine, 0.06))
        save(f'vehicle/cram_{i}', master(tail(y, 0.7, 0.25, lp=1700, seed=i + 140), peak=0.95, drive=1.9, hp=50, length=0.75))
    for i, r in enumerate([1.0, 0.94], 1):
        secs = 3.6
        t = np.arange(int(secs * SR)) / SR
        thump = filt(pitch(he, 0.7 * r), 'lowpass', 700)[: len(t)]
        thump = np.pad(thump, (0, len(t) - len(thump)))
        ign = np.zeros(len(t))
        c = pitch(seg('cal50', on[0] - 0.002, 0.3), 0.7)
        a = int(0.09 * SR)
        ign[a:a + len(c)] = c[: len(t) - a]
        roar = rng.standard_normal(len(t))
        env = np.clip((t - 0.09) / 0.04, 0, 1) * np.exp(-np.clip(t - 0.35, 0, None) * 1.1)
        # it climbs away: the top end goes first
        near = filt(roar, 'bandpass', [180, 6500], 2)
        far = filt(roar, 'bandpass', [120, 1400], 2)
        mixw = np.clip((t - 0.3) / 2.2, 0, 1)
        roar = (near * (1 - mixw) + far * mixw * 1.4) * env
        crackle = filt(rng.standard_normal(len(t)) * (rng.random(len(t)) < 0.006), 'lowpass', 3500) * env
        x = mix((thump, 0.8), (ign, 0.7), (roar, 1.0), (crackle, 0.35))
        save(f'vehicle/sam_launch_{i}', master(tail(x, 1.8, 0.3, lp=1500, seed=i + 150), peak=0.95, drive=1.6, hp=40, length=secs))
    secs = 2.4
    t = np.arange(int(secs * SR)) / SR
    pop = filt(pitch(seg('cal50', on[1] - 0.002, 0.3), 0.55), 'lowpass', 1100)
    pop = np.pad(pop, (0, len(t) - len(pop)))[: len(t)]
    hiss = filt(rng.standard_normal(len(t)), 'bandpass', [500, 7500], 2)
    start = 0.2
    hiss *= np.clip((t - start) / 0.015, 0, 1) * np.exp(-np.clip(t - start - 0.15, 0, None) * 1.5)
    bang = np.zeros(len(t))
    b = filt(pitch(he, 1.3), 'lowpass', 2500)[: int(0.25 * SR)]
    bang[int(start * SR):int(start * SR) + len(b)] = b
    x = mix((pop, 0.9), (bang, 0.6), (hiss, 0.9))
    save('vehicle/at_launch', master(tail(x, 1.4, 0.25, lp=2000, seed=160), peak=0.92, drive=1.5, hp=50, length=secs))


def silo():
    """The missile silo: the launch (the booster lighting deep in the shaft with a thump, a roar that crackles and
    swells and then fades as it climbs away), the warning horn of the launch sequence, the grinding drive of the
    heavy door, the turbofan of the missile going over, the warhead (a huge blast with a long rolling tail) and the
    same heard from far off (only the deep thud and the rumble)."""
    rng = np.random.default_rng(171)
    he = trim_start(load('he_blast'), 0.2)
    ex = trim_start(load('explosion'), 0.2)
    # launch: 8 s
    secs = 8.0
    t = np.arange(int(secs * SR)) / SR
    thump = filt(pitch(he, 0.45), 'lowpass', 500)[: len(t)]
    thump = np.pad(thump, (0, len(t) - len(thump)))
    noise = rng.standard_normal(len(t))
    env = np.clip(t / 0.25, 0, 1) * np.exp(-np.clip(t - 2.2, 0, None) * 0.55)
    low = filt(noise, 'bandpass', [40, 420], 2)
    mid = filt(noise, 'bandpass', [300, 3200], 2)
    far = np.clip((t - 1.5) / 4.0, 0, 1)
    roar = (low * 1.4 + mid * (1 - 0.8 * far)) * env
    crackle = filt(rng.standard_normal(len(t)) * (rng.random(len(t)) < 0.012), 'lowpass', 4000) * env * (1 - 0.6 * far)
    rumble = filt(rng.standard_normal(len(t)), 'lowpass', 90, 2) * np.clip(t / 0.4, 0, 1) * np.exp(-t * 0.25)
    x = mix((thump, 0.9), (roar, 1.0), (crackle, 0.45), (rumble, 0.8))
    save('silo/launch', master(tail(x, 3.0, 0.35, lp=1200, seed=172), peak=0.97, drive=1.8, hp=25, length=secs))
    # warning horn: two tones, a little rough, 1.6 s
    secs = 1.6
    t = np.arange(int(secs * SR)) / SR
    f = np.where((t % 0.8) < 0.4, 440.0, 554.0)
    ph = 2 * np.pi * np.cumsum(f) / SR
    horn = np.sign(np.sin(ph)) * 0.6 + np.sin(2 * ph) * 0.3 + np.sin(3 * ph) * 0.15
    horn = filt(horn, 'lowpass', 2600) * np.clip(t / 0.02, 0, 1) * np.clip((secs - t) / 0.05, 0, 1)
    save('silo/klaxon', master(tail(horn, 1.2, 0.3, lp=2500, seed=173), peak=0.8, drive=1.3, hp=120, length=secs))
    # the door drive: a heavy motor and gearbox, the slab scraping on its rails, 1 s (played over and over)
    secs = 1.0
    t = np.arange(int(secs * SR)) / SR
    motor = sum(np.sin(2 * np.pi * h * 48 * t) / h for h in range(1, 7))
    gear = filt(rng.standard_normal(len(t)), 'bandpass', [180, 900], 2) * (0.6 + 0.4 * np.sin(2 * np.pi * 7 * t))
    scrape = filt(rng.standard_normal(len(t)), 'bandpass', [1500, 4200], 2) * (rng.random(len(t)) < 0.3)
    x = mix((motor, 0.8), (gear, 0.7), (scrape, 0.12))
    save('silo/hatch', master(x * np.clip(t / 0.05, 0, 1) * np.clip((secs - t) / 0.1, 0, 1), peak=0.8, drive=1.3, hp=30, length=secs))
    # the turbofan going over: a whine and a hiss, 2 s
    secs = 2.0
    t = np.arange(int(secs * SR)) / SR
    whine = np.sin(2 * np.pi * 2100 * t + 0.4 * np.sin(2 * np.pi * 3 * t)) * 0.25 + np.sin(2 * np.pi * 4200 * t) * 0.08
    hiss = filt(rng.standard_normal(len(t)), 'bandpass', [400, 5000], 2)
    hum = filt(rng.standard_normal(len(t)), 'lowpass', 160, 2)
    env = np.sin(np.pi * np.clip(t / secs, 0, 1)) ** 0.7
    x = mix((whine, 0.5), (hiss, 1.0), (hum, 0.6)) * env
    save('silo/engine', master(x, peak=0.75, drive=1.2, hp=60, length=secs))
    # the warhead: 6 s
    secs = 6.0
    t = np.arange(int(secs * SR)) / SR
    a = filt(pitch(ex, 0.55), 'lowpass', 2500)[: len(t)]
    b = filt(pitch(he, 0.4), 'lowpass', 800)[: len(t)]
    a, b = np.pad(a, (0, len(t) - len(a))), np.pad(b, (0, len(t) - len(b)))
    roll = filt(rng.standard_normal(len(t)), 'lowpass', 120, 2) * np.clip(t / 0.15, 0, 1) * np.exp(-t * 0.55)
    debris = filt(rng.standard_normal(len(t)) * (rng.random(len(t)) < 0.004), 'bandpass', [800, 5000]) \
        * np.clip((t - 0.6) / 0.3, 0, 1) * np.exp(-np.clip(t - 1, 0, None) * 0.8)
    x = mix((a, 1.0), (b, 1.0), (roll, 0.9), (debris, 0.2))
    save('silo/impact', master(tail(x, 3.5, 0.4, lp=900, seed=174), peak=0.98, drive=2.0, hp=20, length=secs))
    # far off: the thud and the rumble only, the rest swallowed by the distance
    far = filt(x, 'lowpass', 220, 2)
    far = np.concatenate([np.zeros(int(0.05 * SR)), far])[: len(t)]
    save('silo/far', master(tail(far, 4.0, 0.5, lp=300, seed=175), peak=0.95, drive=1.6, hp=20, length=secs))


def save_loop(name, x):
    """Like save() but without the fades that would put a click into a looping sound."""
    path = os.path.join(OUT, name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as tmp:
        from scipy.io import wavfile
        wavfile.write(tmp.name, SR, (np.clip(x, -1, 1) * 32767).astype(np.int16))
    subprocess.run(['ffmpeg', '-v', 'quiet', '-y', '-i', tmp.name, '-ac', '1', '-c:a', 'libvorbis', '-q:a', '5',
                    path], check=True)
    os.unlink(tmp.name)


def main():
    import sys
    if sys.argv[1:] == ['early']:
        early_guns()
        return
    if sys.argv[1:] == ['vehicles']:
        vehicles()
        return
    if sys.argv[1:] == ['armour']:
        armour()
        return
    if sys.argv[1:] == ['launchers']:
        launchers()
        return
    if sys.argv[1:] == ['artillery']:
        artillery()
        return
    if sys.argv[1:] == ['stage2']:
        stage2()
        return
    if sys.argv[1:] == ['stage4']:
        stage4()
        return
    if sys.argv[1:] == ['stage3']:
        stage3()
        return
    if sys.argv[1:] == ['emplacements']:
        emplacements()
        return
    if sys.argv[1:] == ['jets']:
        jets()
        return
    if sys.argv[1:] == ['helicopter']:
        helicopter()
        return
    if sys.argv[1:] == ['defences']:
        defences()
        return
    if sys.argv[1:] == ['silo']:
        silo()
        return
    if sys.argv[1:] == ['transportheli']:
        transport_helicopter()
        return
    G = guns()
    early_guns()
    stage2()
    stage3()
    suppressed()
    distant(G)
    mech()
    impacts_and_grenades()
    vehicles()
    armour()
    launchers()
    print('real sounds generated')


if __name__ == '__main__':
    main()
