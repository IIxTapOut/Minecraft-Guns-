"""Download the CC0 Freesound source recordings (HQ previews) listed in SOURCES into tools/sounds_src/."""
import os, re, time, urllib.request, urllib.parse
SRC = os.path.join(os.path.dirname(__file__), 'sounds_src')
# key: (user, sound id, what it is)
SOURCES = {
    'glock':       ('areniporgen', 828786, 'Glock 19X, 9x19mm, outdoors close'),
    'm1911':       ('cheesepuff', 112073, 'Kimber 1911 .45 ACP'),
    'deagle':      ('AugustSandberg', 231243, 'Desert Eagle .50 AE, shooting range'),
    'deagle2':     ('areniporgen', 712310, 'Desert Eagle .50 AE, outdoors close'),
    'p226_supp':   ('areniporgen', 828790, 'SIG P226 suppressed, 9x19mm'),
    'ak47_a':      ('mahecic', 812210, 'AK-47, staircase'),
    'ak47_b':      ('mahecic', 812211, 'AK-47, staircase'),
    'm4a1':        ('areniporgen', 737569, 'Colt M4A1 SOCOM, 5.56 NATO, outdoors close'),
    'rifle_burst': ('qubodup', 482120, 'Rifle burst, US military video (public domain)'),
    'mg_burst':    ('qubodup', 482122, 'Machine gun burst, US military video (public domain)'),
    'auto_fire':   ('qubodup', 238916, 'Automatic weapon fire, US Government video (public domain)'),
    'lmg':         ('barryshamir', 834247, 'Light machine gun burst, Zoom H5'),
    'cal50':       ('qubodup', 239138, '.50 cal MG, US Government video (public domain)'),
    'sniper':      ('qubodup', 182790, 'Sniper rifle shots, US Government video (public domain)'),
    'sniper_esr':  ('qubodup', 855607, 'M2010 ESR sniper shot in field (public domain)'),
    'rifle_65':    ('straget', 410552, 'Rifle 6.5x55 in forest, 15 m'),
    'supp_sniper': ('qubodup', 182815, 'Suppressed sniper rifle, US Government video (public domain)'),
    'shotgun_dod': ('qubodup', 184418, 'Shotgun on training range, US Government video (public domain)'),
    'shotgun_uts': ('klangfabrik', 232954, 'UTS-15 shotgun slugs with pump action'),
    'ar15_handle': ('jackthemurray', 393732, 'AR15/M4 handling, magazine'),
    'glock_handle':('jackthemurray', 393734, 'Glock 19 slide/handling'),
    'r870_pump':   ('TotallyPhilip', 755495, 'Remington 870 pump racking'),
    'bolt':        ('Zott820', 370345, 'Mosin Nagant bolt cycle'),
    'rifle_reload':('qubodup', 815879, 'Assault rifle reload'),
    'dry_click':   ('vabadus', 151068, 'Beretta M9 hammer click'),
    'slide_rel':   ('vabadus', 151070, 'Desert Eagle slide release'),
    'flyby':       ('qubodup', 855248, 'Real bullet flyby from range (public domain)'),
    'impacts':     ('craigsmith', 675944, '.50 Browning bullet impacts'),
    'he_blast':    ('vabadus', 151076, 'M406 HE grenade explodes in gravel'),
    'flashbang':   ('modusmogulus', 752628, 'Flashbang, open field'),
    'grenade_pin': ('loganzsound', 876008, 'Dummy grenade pin handling'),
    'explosion':   ('qubodup', 182432, 'Explosive, US DoD video (public domain)'),
    'cal50_round': ('qubodup', 855580, '.50 BMG round pushed into magazine (public domain)'),
}
def main():
    os.makedirs(SRC, exist_ok=True)
    for key, (user, sid, _) in SOURCES.items():
        out = os.path.join(SRC, key + '.ogg')
        if os.path.exists(out): continue
        time.sleep(3)
        page = urllib.request.urlopen('https://freesound.org/people/' + urllib.parse.quote(user) + f'/sounds/{sid}/', timeout=30).read().decode('utf8', 'replace')
        assert 'Creative Commons 0' in page, key
        m = re.search(r'https://cdn\.freesound\.org/previews/[^"]+-lq\.ogg', page)
        url = m.group(0).replace('-lq.', '-hq.')
        open(out, 'wb').write(urllib.request.urlopen(url, timeout=60).read())
        print('ok', key)
    with open(os.path.join(SRC, 'CREDITS.md'), 'w') as f:
        f.write('# Sound sources\n\nAll recordings are CC0 / public domain, from freesound.org. Credits are given voluntarily.\n\n')
        for key, (user, sid, what) in SOURCES.items():
            f.write(f'- `{key}`: {what} by **{user}**, https://freesound.org/s/{sid}/\n')
if __name__ == '__main__':
    main()
