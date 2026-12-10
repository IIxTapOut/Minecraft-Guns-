#!/usr/bin/env python3
"""The vehicles of the great powers (see nation/Nation.java): for the Eastern Bloc and the People's Republic each a
light and a heavy helicopter, a light and a heavy tank and a 4x4. Each is built on one of the mod's own designs so
that its seats, turret, gun, rotors and wheels sit where the game expects them (the VehicleType of the original is
copied), then reshaped to the look of that nation: a T-90-style tank with its domed turret, brow armour, dazzlers,
fuel drums and unditching log; a Type-99-style tank with its arrowhead turret and laser dazzler; a BMP-3-style
carrier with the 100 mm and 30 mm guns side by side; a Tigr-style armoured 4x4; a Mengshi-style 4x4; a Hind-style
gunship with its two bubble canopies and five-blade rotor; a Z-10-style gunship with faceted glass... Paint: the
Eastern Bloc in three-tone, the People's Republic in digital. (The Western Alliance drives the mod's own designs in
desert paint.)

Run through gen_vehicles.py, which bakes them with the rest."""
import gen_vehicles as gv
from gen_vehicles import Painter, smoke_dischargers


# ------------------------------------------------------------------ helpers

def strip(root, prefix='upg_'):
    """No upgrade kits on a nation's vehicle (they belong to the player's workshop)."""
    for p in list(root.walk()):
        p.children = [c for c in p.children if not c.name.startswith(prefix)]
    return root


def find(root, name):
    for p in root.walk():
        if p.name == name:
            return p
    raise KeyError(name)


def drop(part, pred):
    """Removes this part's own boxes for which pred(box) holds."""
    part.boxes = [b for b in part.boxes if not pred(b)]


def drop_children(part, names):
    part.children = [c for c in part.children if c.name not in names]


def shift(part, dy):
    """Moves a part and everything under it up by dy."""
    for p in part.walk():
        p.pivot = (p.pivot[0], p.pivot[1] + dy, p.pivot[2])
        for b in p.boxes:
            b.y0 += dy
            b.y1 += dy


def unscaled(builder):
    """Calls a builder that ends in scale_vehicle, but hands back the unscaled root and how to scale it after."""
    orig = gv.scale_vehicle
    got = {}

    def capture(root, k, tex=1):
        got['k'], got['tex'] = k, tex
        return root
    gv.scale_vehicle = capture
    try:
        root, painter = builder()
    finally:
        gv.scale_vehicle = orig
    return root, lambda r: orig(r, got['k'], tex=got['tex'])


# ------------------------------------------------------------------ heavy tanks

def east_tank():
    """T-90-style: a low, rounded cast turret wearing brow armour plates over the front, the two dazzler boxes beside
    the gun, a cupola with the heavy MG, a long gun with thermal sleeve; ERA in a chevron on the glacis, rubber skirt
    flaps, two fuel drums on the rear plate and the unditching log across the engine deck."""
    root, _ = gv.tank()
    strip(root)
    body = find(root, 'body')
    tur = find(root, 'turret')
    gun = find(tur, 'gun')
    rec = find(gun, 'recoil')
    tur.boxes = []
    tur.children = [c for c in tur.children if c.name == 'gun']
    # the dome: steps getting narrower towards the roof, rounded at the front
    tur.b(-1.22, 1.22, 1.34, 1.6, -1.55, 0.85, 'armor')
    tur.b(-1.12, 1.12, 1.6, 1.8, -1.45, 0.75, 'armor')
    tur.b(-0.95, 0.95, 1.8, 1.94, -1.3, 0.5, 'armor')
    tur.b(-0.7, 0.7, 1.94, 2.0, -1.1, 0.2, 'armor')
    tur.b(-1.0, 1.0, 1.34, 1.55, 0.85, 1.15, 'armor')
    # brow armour (the explosive bricks in their boxes): two plates angled out over the front of the dome
    tur.yplate('brow_l', (-1.28, 0.55), (-0.4, 1.45), 1.45, 1.92, 0.22, 'armor')
    tur.yplate('brow_r', (1.28, 0.55), (0.4, 1.45), 1.45, 1.92, -0.22, 'armor')
    for k in range(4):
        z = -0.9 + k * 0.32
        tur.b(-0.85, -0.2, 1.94, 2.02, z, z + 0.26, 'armor')          # bricks on the roof
        tur.b(0.2, 0.85, 1.94, 2.02, z, z + 0.26, 'armor')
    # the dazzlers either side of the gun: dark boxes with red lenses
    tur.sym(0.45, 0.8, 1.56, 1.84, 1.05, 1.4, 'dark')
    tur.sym(0.5, 0.75, 1.6, 1.8, 1.4, 1.42, 'redlight')
    # bustle with a stowage box, the cupola and its heavy MG, sights, antennas
    tur.b(-1.0, 1.0, 1.38, 1.8, -2.3, -1.55, 'armor')
    tur.b(-0.9, 0.9, 1.45, 1.75, -2.55, -2.3, 'can')
    tur.b(0.3, 0.85, 2.0, 2.16, -0.95, -0.4, 'paint')
    tur.b(0.38, 0.77, 2.16, 2.22, -0.87, -0.48, 'dark')
    tur.b(0.48, 0.66, 2.22, 2.42, -0.55, -0.25, 'dark')               # MG on the cupola
    tur.cyl_z('kord', 0.57, 2.34, 0.25, 0.035, 1.0, 'dark', n=2)
    tur.b(-0.75, -0.35, 2.0, 2.2, 0.0, 0.35, 'paint')                 # gunner's sight
    tur.b(-0.7, -0.4, 2.04, 2.16, 0.35, 0.37, 'glass')
    tur.b(-0.95, -0.9, 1.8, 3.0, -2.0, -1.95, 'dark')
    tur.b(0.9, 0.95, 1.8, 2.8, -2.0, -1.95, 'dark')
    smoke_dischargers(tur, -1.15, 1.6, -0.3, -1, 'smk_l')
    smoke_dischargers(tur, 1.15, 1.6, -0.3, 1, 'smk_r')
    # the gun: a narrow mantlet, the long barrel with its sleeve and evacuator, no muzzle sensor
    gun.boxes = []
    gun.children = [c for c in gun.children if c.name == 'recoil']
    gun.b(-0.3, 0.3, 1.52, 1.92, 1.3, 1.95, 'armor')
    gun.b(0.24, 0.34, 1.6, 1.7, 1.95, 2.05, 'black')
    rec.boxes = []
    rec.children = []
    rec.cyl_z('barrel', 0, 1.72, 3.65, 0.08, 3.3, 'dark', n=4)
    rec.cyl_z('sleeve1', 0, 1.72, 2.55, 0.105, 0.9, 'paint', n=4)
    rec.cyl_z('evacuator', 0, 1.72, 3.35, 0.135, 0.4, 'paint', n=4)
    rec.cyl_z('sleeve2', 0, 1.72, 4.2, 0.1, 1.0, 'paint', n=4)
    rec.cyl_z('muzzle', 0, 1.72, 5.28, 0.095, 0.06, 'black', n=4)
    # the hull: ERA chevron on the glacis, rubber skirt flaps, drums on the back, the log
    for i, x in enumerate((-0.85, -0.42, 0.0, 0.42, 0.85)):
        body.beam(f'era_{i}', x - 0.2, x + 0.2, (2.45 + abs(x) * 0.25, 1.36), (3.15, 1.13), 0.16, 'armor')
    for z in (-2.6, -1.6, -0.6, 0.4, 1.4):
        body.sym(1.74, 1.78, 0.3, 0.5, z, z + 0.85, 'rubber')
    body.cyl_x('drum_l', -0.55, 1.12, -3.5, 0.24, 0.85, 'can')
    body.cyl_x('drum_r', 0.55, 1.12, -3.5, 0.24, 0.85, 'can')
    body.cyl_x('log', 0.0, 1.62, -2.95, 0.13, 2.8, 'wood')
    return root, Painter('east_tank', 'east')


def peoples_tank():
    """Type-99-style: a tall, flat-sided welded turret with an arrowhead of spaced armour on its front, a long
    bustle, the laser dazzler on the roof, smoke dischargers in rows; flat ERA tiles on the glacis, panelled skirts."""
    root, _ = gv.tank()
    strip(root)
    body = find(root, 'body')
    tur = find(root, 'turret')
    gun = find(tur, 'gun')
    rec = find(gun, 'recoil')
    tur.boxes = []
    tur.children = [c for c in tur.children if c.name == 'gun']
    tur.b(-1.12, 1.12, 1.34, 2.06, -2.75, 0.75, 'armor')              # turret and long bustle in one block
    tur.b(-1.08, 1.08, 2.06, 2.1, -2.7, 0.7, 'paint')
    tur.yplate('arrow_l', (-1.2, 0.6), (-0.36, 2.05), 1.34, 2.06, 0.28, 'armor')
    tur.yplate('arrow_r', (1.2, 0.6), (0.36, 2.05), 1.34, 2.06, -0.28, 'armor')
    tur.b(-0.4, 0.4, 1.36, 1.5, 0.75, 1.75, 'armor')
    tur.b(0.55, 1.0, 2.1, 2.42, -0.55, 0.05, 'dark')                  # laser dazzler
    tur.b(0.6, 0.95, 2.15, 2.37, 0.05, 0.08, 'glass')
    tur.cyl_z('pano', -0.6, 2.32, -0.4, 0.14, 0.3, 'dark', n=4)       # commander's sight on a post
    tur.b(-0.64, -0.56, 2.1, 2.2, -0.45, -0.35, 'dark')
    tur.b(0.35, 0.65, 2.1, 2.22, -1.3, -0.8, 'paint')                 # hatches
    tur.b(-0.65, -0.35, 2.1, 2.22, -1.4, -0.9, 'paint')
    tur.b(-0.4, 0.4, 2.1, 2.3, -0.2, 0.15, 'dark')                    # MG mount
    tur.cyl_z('mg', 0.0, 2.24, 0.45, 0.035, 0.8, 'dark', n=2)
    for z in (-2.4, -2.0, -1.6):
        tur.sym(1.12, 1.18, 1.5, 1.95, z, z + 0.32, 'can')            # stowage boxes on the bustle
    smoke_dischargers(tur, -1.12, 1.98, -0.7, -1, 'smk_l')
    smoke_dischargers(tur, 1.12, 1.98, -0.7, 1, 'smk_r')
    smoke_dischargers(tur, -1.12, 1.98, -1.1, -1, 'smk_l2')
    smoke_dischargers(tur, 1.12, 1.98, -1.1, 1, 'smk_r2')
    tur.b(0.85, 0.9, 2.1, 3.1, -2.6, -2.55, 'dark')
    gun.boxes = []
    gun.children = [c for c in gun.children if c.name == 'recoil']
    gun.b(-0.34, 0.34, 1.48, 1.96, 1.3, 1.95, 'armor')
    gun.b(0.24, 0.34, 1.6, 1.7, 1.95, 2.05, 'black')
    rec.boxes = []
    rec.children = []
    rec.cyl_z('barrel', 0, 1.72, 3.7, 0.085, 3.4, 'dark', n=4)
    rec.cyl_z('sleeve1', 0, 1.72, 2.6, 0.11, 1.0, 'paint', n=4)
    rec.cyl_z('evacuator', 0, 1.72, 3.45, 0.14, 0.45, 'paint', n=4)
    rec.cyl_z('sleeve2', 0, 1.72, 4.3, 0.105, 1.0, 'paint', n=4)
    rec.cyl_z('muzzle', 0, 1.72, 5.37, 0.1, 0.06, 'black', n=4)
    for i in range(4):
        for j in range(2):
            x = -0.84 + i * 0.56
            body.beam(f'tile_{i}{j}', x - 0.26, x + 0.26, (2.35 + j * 0.45, 1.34 - j * 0.12), (2.75 + j * 0.45, 1.24 - j * 0.12), 0.12, 'armor')
    for z in (-2.9, -1.95, -1.0, -0.05, 0.9, 1.85):
        body.sym(1.76, 1.8, 0.48, 1.06, z, z + 0.88, 'armor')         # skirt panels
    return root, Painter('peoples_tank', 'peoples')


# ------------------------------------------------------------------ light tanks (on the IFV)

def east_ifv():
    """BMP-3-style: a low wide turret carrying a short 100 mm gun with the 30 mm cannon beside it; the trim vane
    folded on the glacis, rubber skirt flaps."""
    root, _ = gv.ifv()
    strip(root)
    body = find(root, 'body')
    tur = find(root, 'turret')
    gun = find(tur, 'gun')
    rec = find(gun, 'recoil')
    tur.boxes = []
    tur.children = [c for c in tur.children if c.name == 'gun']
    tur.b(-1.0, 1.0, 1.56, 1.9, -1.1, 0.55, 'armor')
    tur.b(-0.85, 0.85, 1.9, 2.0, -0.95, 0.35, 'armor')
    tur.beam('tur_front', -1.0, 1.0, (0.55, 1.9), (1.0, 1.6), 0.1, 'armor')
    tur.b(-1.0, 1.0, 1.56, 1.62, 0.55, 1.0, 'armor')
    tur.b(-0.7, -0.3, 2.0, 2.12, -0.7, -0.3, 'paint')                  # hatches
    tur.b(0.3, 0.7, 2.0, 2.12, -0.7, -0.3, 'paint')
    tur.b(-0.65, -0.35, 2.0, 2.25, 0.1, 0.35, 'dark')                  # sight
    tur.b(-0.62, -0.38, 2.04, 2.2, 0.35, 0.37, 'glass')
    tur.b(0.8, 0.84, 2.0, 2.9, -0.95, -0.91, 'dark')
    smoke_dischargers(tur, -0.95, 1.85, 0.1, -1, 'smk_l')
    smoke_dischargers(tur, 0.95, 1.85, 0.1, 1, 'smk_r')
    gun.boxes = []
    gun.children = [c for c in gun.children if c.name == 'recoil']
    gun.b(-0.32, 0.42, 1.68, 2.04, 0.75, 1.2, 'armor')
    rec.boxes = []
    rec.children = []
    rec.cyl_z('gun100', -0.02, 1.86, 1.95, 0.11, 1.5, 'dark', n=4)     # the short 100 mm
    rec.cyl_z('gun100_m', -0.02, 1.86, 2.72, 0.13, 0.08, 'dark', n=4)
    rec.cyl_z('ac_barrel', 0.3, 1.84, 2.3, 0.04, 2.3, 'dark', n=4)     # the 30 mm beside it
    rec.b(0.25, 0.35, 1.79, 1.89, 3.4, 3.5, 'black')
    body.beam('trim_vane', -1.1, 1.1, (2.05, 1.58), (2.55, 1.4), 0.06, 'armor')
    for z in (-2.4, -1.4, -0.4, 0.6):
        body.sym(1.5, 1.54, 0.3, 0.55, z, z + 0.85, 'rubber')
    return root, Painter('east_ifv', 'east')


def peoples_ifv():
    """ZTD-05-style: a faceted turret coming to a point in front, a long cannon with a big muzzle brake, a tall bow
    plate in front (it swims), armour panels along the sides."""
    root, _ = gv.ifv()
    strip(root)
    body = find(root, 'body')
    tur = find(root, 'turret')
    gun = find(tur, 'gun')
    rec = find(gun, 'recoil')
    tur.boxes = []
    tur.children = [c for c in tur.children if c.name == 'gun']
    tur.b(-0.86, 0.86, 1.56, 2.08, -1.4, 0.4, 'armor')
    tur.b(-0.82, 0.82, 2.08, 2.12, -1.35, 0.35, 'paint')
    tur.yplate('facet_l', (-0.95, 0.35), (-0.3, 1.1), 1.56, 2.06, 0.2, 'armor')
    tur.yplate('facet_r', (0.95, 0.35), (0.3, 1.1), 1.56, 2.06, -0.2, 'armor')
    tur.b(0.35, 0.75, 2.12, 2.4, -0.5, -0.1, 'dark')                   # commander's sight, raised
    tur.b(0.4, 0.7, 2.16, 2.36, -0.1, -0.08, 'glass')
    tur.b(-0.7, -0.3, 2.12, 2.18, -1.0, -0.5, 'paint')
    tur.sym(0.86, 0.92, 1.65, 2.0, -1.3, 0.1, 'can')                   # side boxes
    tur.b(-0.8, -0.76, 2.1, 3.0, -1.3, -1.26, 'dark')
    gun.boxes = []
    gun.children = [c for c in gun.children if c.name == 'recoil']
    gun.b(-0.26, 0.26, 1.7, 2.02, 0.75, 1.2, 'armor')
    rec.boxes = []
    rec.children = []
    rec.cyl_z('ac_barrel', 0, 1.86, 2.4, 0.06, 2.6, 'dark', n=4)
    rec.b(-0.11, 0.11, 1.76, 1.96, 3.6, 3.85, 'dark')                  # big muzzle brake
    rec.b(-0.12, 0.12, 1.8, 1.92, 3.65, 3.8, 'black')
    body.beam('bow_plate', -1.2, 1.2, (2.1, 1.66), (2.75, 1.0), 0.08, 'armor')
    body.sym(1.48, 1.56, 0.75, 1.5, -2.6, 1.8, 'armor')
    for z in (-2.0, -0.8, 0.4):
        body.sym(1.56, 1.58, 0.8, 1.45, z, z + 0.04, 'dark')
    return root, Painter('peoples_ifv', 'peoples')


# ------------------------------------------------------------------ 4x4s (on the jeep)

JEEP_RAISE = 0.18


def east_jeep():
    """Tigr-style: a tall armoured box on the 4x4 chassis, small windows, a high square bonnet, the roof hatch with
    its MG (raised a little over the original's)."""
    root, _ = gv.jeep()
    strip(root)
    body = find(root, 'body')
    drop_children(root, {'canopy'})
    drop(body, lambda b: b.y1 > 1.27 and b.z0 > -2.0)                  # windscreen frame, roll bar, mirrors, antenna
    shift(find(root, 'turret'), JEEP_RAISE)
    t = 0.07
    body.sym(1.0, 1.0 + t, 0.62, 2.05, -1.95, 0.95, 'armor')           # sides
    body.b(-1.07, 1.07, 2.05, 2.1, -1.95, 1.0, 'armor')                # roof
    body.b(-1.07, 1.07, 0.62, 2.05, -2.0, -1.95, 'armor')              # back
    body.b(-1.07, 1.07, 1.22, 2.05, 0.95, 1.02, 'armor')               # front wall under the screens
    body.b(-0.98, 0.98, 1.2, 1.42, 1.0, 2.2, 'paint')                  # the high bonnet
    body.b(-0.9, 0.9, 1.42, 1.46, 1.1, 2.1, 'paint')
    body.b(-0.98, 0.98, 0.62, 1.42, 2.2, 2.28, 'dark')                 # big grille
    for i in range(8):
        x = -0.84 + i * 0.24
        body.b(x - 0.03, x + 0.03, 0.66, 1.38, 2.28, 2.3, 'black')
    can = root.child('canopy')
    can.b(-0.95, -0.05, 1.5, 1.92, 1.0, 1.03, 'glass')                 # two small screens
    can.b(0.05, 0.95, 1.5, 1.92, 1.0, 1.03, 'glass')
    for z in (0.05, -1.05):
        can.sym(1.07, 1.08, 1.5, 1.85, z - 0.35, z + 0.35, 'glass')    # side windows
    body.sym(1.07, 1.09, 0.75, 1.42, -0.7, 0.85, 'dark')               # door seams
    body.b(-0.3, 0.3, 2.1, 2.14, -1.25, -0.6, 'dark')                  # hatch ring under the MG
    body.sym(1.0, 1.15, 1.5, 1.95, 0.9, 1.0, 'dark')                   # mirror arms
    body.b(-1.0, -0.94, 2.1, 3.0, -1.85, -1.8, 'dark')                 # antenna
    body.b(0.3, 0.9, 1.1, 1.85, -2.06, -2.0, 'can')                    # spare can on the back
    return root, Painter('east_jeep', 'east')


def peoples_jeep():
    """Mengshi-style: wide and flat, a four-door cab with a broad flat bonnet and box fenders, a snorkel up the
    right windscreen pillar, an open bed behind; the MG on a ring in the cab roof."""
    root, _ = gv.jeep()
    strip(root)
    body = find(root, 'body')
    drop_children(root, {'canopy'})
    drop(body, lambda b: b.y1 > 1.27 and b.z0 > -2.0)
    shift(find(root, 'turret'), JEEP_RAISE)
    body.sym(1.04, 1.12, 0.62, 1.98, -1.2, 0.95, 'paint')              # cab sides
    body.b(-1.12, 1.12, 1.98, 2.06, -1.25, 1.0, 'paint')               # cab roof
    body.b(-1.12, 1.12, 1.2, 1.98, -1.25, -1.18, 'paint')              # cab back wall
    body.b(-1.12, 1.12, 1.18, 1.3, 0.95, 1.02, 'paint')
    body.sym(1.04, 1.12, 1.3, 1.98, 0.95, 1.02, 'paint')               # A-pillars
    body.b(-1.08, 1.08, 1.16, 1.3, 1.0, 2.25, 'paint')                 # broad flat bonnet
    body.sym(1.0, 1.2, 0.88, 1.2, 0.95, 2.2, 'paint')                  # box fenders
    body.sym(1.0, 1.2, 0.88, 1.2, -2.0, -1.0, 'paint')
    body.b(-0.9, 0.9, 0.6, 1.18, 2.25, 2.3, 'chrome')                  # the wide grille
    for i in range(10):
        x = -0.8 + i * 0.178
        body.b(x - 0.02, x + 0.02, 0.64, 1.14, 2.3, 2.32, 'black')
    body.cyl_z('snorkel', 1.16, 1.75, 1.0, 0.07, 0.12, 'dark', n=2)
    body.b(1.12, 1.2, 1.25, 2.1, 0.9, 1.0, 'dark')
    body.b(1.1, 1.22, 2.1, 2.22, 0.85, 1.05, 'dark')
    body.sym(0.98, 1.06, 0.72, 1.3, -1.95, -1.2, 'paint')              # bed sides
    can = root.child('canopy')
    can.b(-1.0, -0.04, 1.32, 1.94, 0.97, 1.0, 'glass')
    can.b(0.04, 1.0, 1.32, 1.94, 0.97, 1.0, 'glass')
    for z in (0.3, -0.6):
        can.sym(1.12, 1.13, 1.38, 1.88, z - 0.36, z + 0.36, 'glass')
    body.sym(1.12, 1.14, 0.7, 1.32, -0.15, -0.11, 'dark')
    body.b(-0.3, 0.3, 2.06, 2.1, -1.2, -0.68, 'dark')                  # roof ring
    return root, Painter('peoples_jeep', 'peoples')


# ------------------------------------------------------------------ light helicopters (on the Little Bird)

def east_light_heli():
    """A small closed utility helicopter: doors in the cabin, a longer pointed nose, a conventional tail with the
    stabiliser half way down the boom (no T-tail), a box of twin exhausts on the roof."""
    root, scale = unscaled(gv.little_bird)
    strip(root)
    body = find(root, 'body')
    can = find(root, 'canopy')
    drop(body, lambda b: b.z0 < -4.4 and b.y0 >= 2.19)                   # the T-tail's stabiliser and end plates
    body.b(-0.55, 0.55, 1.6, 1.66, -3.2, -2.9, 'paint')                 # stabiliser on the boom
    body.b(-0.9, 0.9, 1.6, 1.65, -3.15, -2.95, 'paint')
    can.sym(0.68, 0.72, 1.0, 1.82, -0.3, 1.4, 'glass')                  # cabin doors (glazed)
    body.sym(0.68, 0.74, 0.62, 1.0, -0.36, 1.42, 'paint')
    body.sym(0.68, 0.74, 1.82, 1.95, -0.36, 1.42, 'paint')
    body.b(-0.3, 0.3, 0.66, 0.84, 2.1, 2.32, 'paint')                   # pointed nose
    body.b(-0.18, 0.18, 0.7, 0.8, 2.32, 2.42, 'paint')
    body.b(-0.36, 0.36, 2.06, 2.22, -1.5, -0.95, 'paint')               # engine box
    body.sym(0.14, 0.28, 1.9, 2.06, -1.62, -1.5, 'black')               # twin exhausts
    return scale(root), Painter('east_light_heli', 'east')


def peoples_light_heli():
    """A rounded light helicopter: a deep glazed bubble of a cabin, closed doors, a fin rising high over the tail
    rotor and a stabiliser with end plates on the boom."""
    root, scale = unscaled(gv.little_bird)
    strip(root)
    body = find(root, 'body')
    can = find(root, 'canopy')
    drop(body, lambda b: b.z0 < -4.4 and b.y0 >= 2.19)
    can.sym(0.68, 0.72, 0.7, 1.85, -0.3, 1.4, 'glass')                  # big glazed doors
    body.sym(0.68, 0.74, 0.55, 0.7, -0.36, 1.42, 'paint')
    can.b(-0.58, 0.58, 0.62, 1.0, 1.86, 1.98, 'glass')                  # deep chin glazing
    can.b(-0.46, 0.46, 0.7, 1.7, 1.98, 2.06, 'glass')
    body.b(-0.04, 0.04, 1.74, 2.7, -4.8, -4.4, 'paint')                 # tall fin
    body.b(-0.75, 0.75, 1.6, 1.65, -3.6, -3.35, 'paint')                # stabiliser with end plates
    body.sym(0.72, 0.76, 1.5, 1.82, -3.65, -3.3, 'paint')
    body.b(-0.5, 0.5, 2.06, 2.2, -1.2, 0.6, 'paint')                    # cowling
    body.b(-0.4, 0.4, 2.2, 2.42, -1.1, -0.1, 'paint')                   # high engine hump
    body.b(-0.3, 0.3, 2.42, 2.48, -0.95, -0.25, 'dark')
    body.cyl_z('nose_ball', 0, 0.5, 1.9, 0.13, 0.22, 'dark', n=4)       # sensor ball under the nose
    return scale(root), Painter('peoples_light_heli', 'peoples')


# ------------------------------------------------------------------ heavy helicopters (on the attack helicopter)

def east_heli():
    """Hind-style gunship: two separate bubble canopies stepped one behind the other, a deep cabin behind them,
    stub wings with a drooping tip and four pylons a side, and a five-blade rotor."""
    root, scale = unscaled(gv.helicopter)
    strip(root)
    body = find(root, 'body')
    can = find(root, 'canopy')
    # the two bubbles: front (gunner, low) and rear (pilot, higher)
    for (z0, z1, y0, y1) in ((1.6, 2.75, 1.86, 2.18), (0.35, 1.5, 1.92, 2.34)):
        can.b(-0.34, 0.34, y0, y1, z0, z1, 'glass')
        can.b(-0.26, 0.26, y1, y1 + 0.08, z0 + 0.1, z1 - 0.1, 'glass')
        body.b(-0.36, 0.36, y0 - 0.04, y0, z0, z1, 'dark')               # frame
    # the deep cabin behind the cockpit
    body.b(-0.52, 0.52, 0.8, 1.9, -1.4, 0.32, 'paint')
    body.sym(0.52, 0.54, 1.25, 1.6, -1.1, -0.15, 'glass')               # cabin windows
    # stub wings with drooping tips and pylons
    for sg in (-1, 1):
        lo, hi = sorted((sg * 0.5, sg * 2.0))
        body.b(lo, hi, 1.45, 1.55, -0.9, -0.2, 'paint')
        tx0, tx1 = sorted((sg * 2.0, sg * 2.25))
        body.b(tx0, tx1, 1.2, 1.5, -0.9, -0.2, 'paint')
        for k, x in enumerate((0.85, 1.25, 1.65)):
            x *= sg
            body.b(x - 0.04, x + 0.04, 1.3, 1.45, -0.7, -0.4, 'dark')
            body.cyl_z(f'pod_{"l" if sg < 0 else "r"}{k}', x, 1.15, -0.4, 0.15, 1.1, 'paint', n=4)
    # five blades instead of four
    rot = find(root, 'rotor_main')
    blades = [c for c in rot.children if c.name.startswith('blade_')]
    proto = blades[0]
    rot.children = [c for c in rot.children if not c.name.startswith('blade_')]
    for k in range(5):
        bl = rot.child(f'blade_{k}', proto.pivot, (0, k * 72.0, 0))
        for b in proto.boxes:
            if b.x0 >= 0:                                                # one side of the full-span original only
                bl.b(b.x0, b.x1, b.y0, b.y1, b.z0, b.z1, b.mat)
    return scale(root), Painter('east_heli', 'east')


def peoples_heli():
    """Z-10-style gunship: slimmer, with a long faceted nose, flat dark-tinted canopy panes stepped in tandem, a
    small sensor ball instead of the big nose turret, stub wings with two pylons a side."""
    root, scale = unscaled(gv.helicopter)
    strip(root)
    body = find(root, 'body')
    can = find(root, 'canopy')
    drop(body, lambda b: b.z0 >= 3.3 and b.y1 <= 2.12 and b.mat in ('dark', 'glass', 'black'))   # the big nose turret
    body.b(-0.22, 0.22, 1.1, 1.75, 3.3, 3.9, 'paint')                   # long pointed nose
    body.b(-0.14, 0.14, 1.2, 1.6, 3.9, 4.2, 'paint')
    body.cyl_z('ball', 0, 1.0, 3.55, 0.16, 0.3, 'dark', n=4)           # sensor ball under the nose
    for (z0, z1, y0, y1) in ((1.55, 2.6, 1.84, 2.08), (0.35, 1.5, 1.9, 2.2)):
        can.b(-0.3, 0.3, y0, y1, z0, z1, 'glass')
        body.b(-0.32, 0.32, y1, y1 + 0.04, z0, z1, 'dark')
    for sg in (-1, 1):
        lo, hi = sorted((sg * 0.45, sg * 1.7))
        body.b(lo, hi, 1.5, 1.58, -0.8, -0.15, 'paint')
        for k, x in enumerate((0.95, 1.45)):
            x *= sg
            body.b(x - 0.04, x + 0.04, 1.35, 1.5, -0.65, -0.35, 'dark')
            body.cyl_z(f'pod_{"l" if sg < 0 else "r"}{k}', x, 1.2, -0.35, 0.14, 1.0, 'paint', n=4)
    return scale(root), Painter('peoples_heli', 'peoples')


# ------------------------------------------------------------------ the Western Alliance's helicopters

def west_light_heli():
    """The mod's light helicopter in the Western Alliance's desert paint (its ground vehicles take the desert camo
    of the mod's own paint shop; helicopters have none)."""
    root, painter = gv.little_bird()
    strip(root)
    return root, Painter('west_light_heli', 'tan')


def west_heli():
    """The mod's attack helicopter in desert paint."""
    root, painter = gv.helicopter()
    strip(root)
    return root, Painter('west_heli', 'tan')


VEHICLES = {
    'west_light_heli': west_light_heli, 'west_heli': west_heli,
    'east_tank': east_tank, 'peoples_tank': peoples_tank, 'east_ifv': east_ifv, 'peoples_ifv': peoples_ifv,
    'east_jeep': east_jeep, 'peoples_jeep': peoples_jeep, 'east_light_heli': east_light_heli,
    'peoples_light_heli': peoples_light_heli, 'east_heli': east_heli, 'peoples_heli': peoples_heli,
}

if __name__ == '__main__':
    # previews only (python3 nation_vehicles.py): the real bake runs in gen_vehicles.py
    import os
    from PIL import Image
    out = os.path.join(os.path.dirname(__file__), '..', 'build', 'vehicle_preview')
    os.makedirs(out, exist_ok=True)
    for vid, fn in VEHICLES.items():
        root, painter = fn()
        a = gv.render_iso(root, painter, {'alt_mg'})
        b = gv.render_iso(root, painter, {'alt_mg'}, yaw=145)
        sheet = Image.new('RGBA', (1280, 640), (200, 210, 220, 255))
        sheet.alpha_composite(a, (0, 0))
        sheet.alpha_composite(b, (640, 0))
        sheet.save(os.path.join(out, vid + '.png'))
        print(vid, sum(len(p.boxes) for p in root.walk()), 'boxes')
