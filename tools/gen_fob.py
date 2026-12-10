#!/usr/bin/env python3
"""Forward operating base (Stützpunkt): new building blocks (textures, models, blockstates) and the base itself.

The base follows one master plan in plan coordinates: x across (0..190), z from the main gate inwards (0..165),
y = 0 is the first layer above the levelled ground (the ground surface itself is y = -1). Each piece is a sparse
list of blocks in plan coordinates; the game turns the plan to face the way the player looked when founding it,
levels the ground and lays the pieces block by block, bottom layer first.

Real FOBs are the model: a chain-link fence with a barbed-wire outrigger and concertina rolls in front of it,
HESCO barriers and sandbagged fighting positions, timber guard towers with corrugated roofs, an entry control
point with a chicane and a drop arm, plywood "SEA huts" with low-pitched metal roofs.
"""
import gzip, json, math, os, random, sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gen_items as gi  # noqa: E402

DATA = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'modernarms', 'fob')
MOD = 'modernarms'
M = lambda n: f'{MOD}:{n}'

# ------------------------------------------------------------------ master plan
W, D = 288, 200                       # whole plan, both sides of the airfield and the east annex included
CORE = (25, 0, 165, 84)               # x0, z0, x1, z1 (end exclusive): the part levelled when the base is founded
AIRFIELD = (0, 84, 190, 165)          # reserved, levelled when the airfield is built
AIRFIELD2 = (0, 165, 190, 200)        # beyond the runway, levelled when the airfield is extended
PARK = (0, 0, 25, 84)                 # vehicle park west of the camp, beside the motor pool: levelled when built
EAST = (165, 0, 288, 84)              # east annex beyond the helipads: shooting range and refinery, levelled when the first is built
GATE_X = 95                           # centre of the main gate / main road
BLEND = 25                            # blocks over which the levelled ground runs out into the terrain
# perimeter lines (core): concertina at the edge, the fence, a patrol road inside
FENCE = {'x0': 29, 'x1': 160, 'z0': 4, 'z1': 79}
PLOTS = {
    # name: (x0, z0, x1, z1) inclusive. Laid out like a US base camp: the motor pool next to the gate so vehicles
    # leave without crossing the camp, the TOC in the middle, the living area off the main road, the ammunition
    # point alone in the far corner, the helicopter landing zone at the back next to the aid station (MEDEVAC) and
    # the flight line; the road runs on to the airfield through a back gate once that is built.
    'motor_pool': (38, 15, 88, 31),       # Fahrzeughalle + Fahrzeugpark (Panzer passen rein), Waschplatz
    'barracks': (102, 15, 152, 31),       # Unterkunft: B-Huts, Rekrutierung, Kantine, Duschen
    'depot': (64, 40, 88, 70),            # Nachschublager + Tankstelle
    'ammo': (38, 46, 59, 70),             # Munitionslager hinter Erdwall, abseits
    'hq': (101, 40, 125, 58),             # Gefechtsstand in der Mitte
    'medical': (101, 61, 125, 70),        # Sanitätsstation neben den Landeplätzen
    'helipads': (130, 40, 152, 70),       # zwei Hubschrauberlandeplätze
}
# airfield (built later): hangars facing the runway, apron, parallel taxiway, the runway across the back
# vehicle lot of the motor pool: between the cross road and the ammunition point, two stalls 12 long
LOT = (38, 38, 63, 45)
LOT_STALLS = ((39, 50), (52, 62))
AIRFIELD_PLAN = {
    # four hardened aircraft shelters (concrete arches, 16 wide and 16 deep inside: every jet fits), two stands
    # for the big aircraft (AC-130, B-21, V-22) either side, the apron lane in front, the taxiway, the runway
    'hangars': [(x, 87, x + 17, 103) for x in (44, 63, 110, 129)],
    'stands': [(4, 88, 41, 116), (148, 88, 185, 116)],      # 38 x 29: the AC-130 spans 36 and is 27 long
    'tower': (100, 87, 107, 95),
    'apron': (42, 104, 147, 116),
    'taxiway': (4, 117, 185, 123),
    'runway': (8, 134, 182, 148),         # 175 x 15; the longest take-off roll is about 26 blocks
    'fence': (2, 85, 187, 160),
    'back_gate': (90, 79, 100, 79),
}
# helicopter landing zone: two pads 15 x 15 (the UH-60 rotor is 15.6 across), the operations hut beside them
HELIPADS = [(135, 40, 149, 54), (135, 56, 149, 70)]
# vehicle park: one row of twelve roofed stalls 12 x 5 (the missile truck is 10.8 long, the widest vehicle 3.4),
# noses towards the lane, the lane joins the cross road through a gate in the camp's west fence
PARK_STALLS = [(4, z, 15, z + 4) for z in range(6, 77, 6)]
PARK_LANE = (16, 23)
PARK_GATE = (33, 37)


# ------------------------------------------------------------------ sparse piece
class Piece:
    CONNECTS = ('fence', 'iron_bars', 'pane', '_wall', 'chain_link')

    def __init__(self, name, seed=1):
        self.name = name
        self.blocks = {}
        self.nbt = {}
        self.rnd = random.Random(seed)

    def set(self, x, y, z, name, props=None, nbt=None):
        assert 0 <= x < W and 0 <= z < D and -24 <= y < 60, (self.name, x, y, z, name)
        if ':' not in name:
            name = 'minecraft:' + name
        self.blocks[(x, y, z)] = (name, dict(props or {}))
        if nbt:
            self.nbt[(x, y, z)] = nbt
        else:
            self.nbt.pop((x, y, z), None)

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def fill(self, x0, y0, z0, x1, y1, z1, name, props=None):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, self.pick(name) if isinstance(name, list) else name, props)

    def pick(self, weighted):
        r = self.rnd.uniform(0, sum(w for _, w in weighted))
        for n, w in weighted:
            r -= w
            if r <= 0:
                return n
        return weighted[-1][0]

    @staticmethod
    def solid(n):
        if n is None or n.endswith(':air'):
            return False
        soft = ('slab', 'stairs', 'door', 'trapdoor', 'lantern', 'chain', 'ladder', 'barbed_wire', 'carpet', 'sign',
                'rod', 'bed', 'button', 'torch', 'banner', 'pane', 'bars', 'fence', 'wall', 'chain_link', 'lever',
                'flower_pot', 'barrel', 'end_rod', 'campfire', 'fob_command', 'pressure_plate', 'situation_board')
        return not any(k in n for k in soft)

    def connect(self):
        dirs = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
        for (x, y, z), (name, props) in list(self.blocks.items()):
            if not (name.endswith('_wall') or any(k in name for k in ('fence', 'iron_bars', 'pane', 'chain_link'))) \
                    or name.endswith('_gate') or name.startswith(M('t_wall')):
                continue
            links = {}
            for d, (dx, dz) in dirs.items():
                n = self.get(x + dx, y, z + dz)
                if n is None:
                    ok = False
                elif name.endswith('_fence'):
                    ok = (n.endswith('_fence') or 'fence_gate' in n) or self.solid(n)
                else:
                    ok = any(k in n for k in ('iron_bars', 'pane', 'chain_link')) or \
                         (n.endswith('_wall') and not n.startswith(M('t_wall'))) or self.solid(n)
                links[d] = ok
            if name.endswith('_wall'):
                for d, ok in links.items():
                    props[d] = 'low' if ok else 'none'
                straight = (links['north'] and links['south'] and not links['east'] and not links['west']) or \
                           (links['east'] and links['west'] and not links['north'] and not links['south'])
                props['up'] = 'false' if straight and not self.get(x, y + 1, z) else 'true'
            else:
                for d, ok in links.items():
                    props[d] = 'true' if ok else 'false'

    def save(self):
        self.connect()
        palette, index, flat, nbts = [], {}, [], {}
        for (x, y, z), (name, props) in sorted(self.blocks.items(), key=lambda kv: (kv[0][1], kv[0][2], kv[0][0])):
            s = name + ('[' + ','.join(f'{k}={v}' for k, v in sorted(props.items())) + ']' if props else '')
            if s not in index:
                index[s] = len(palette)
                palette.append(s)
            if (x, y, z) in self.nbt:
                nbts[str(len(flat) // 4)] = self.nbt[(x, y, z)]
            flat += [x, y, z, index[s]]
        os.makedirs(DATA, exist_ok=True)
        # a fixed time stamp in the gzip header: a piece that did not change gives the same file
        raw = json.dumps({'palette': palette, 'blocks': flat, 'nbt': nbts}, separators=(',', ':')).encode('utf-8')
        with open(os.path.join(DATA, self.name + '.json.gz'), 'wb') as f:
            f.write(gzip.compress(raw, mtime=0))
        return len(flat) // 4


def value_noise(x, z, seed):
    def h(i, j):
        v = (i * 374761393 + j * 668265263 + seed * 982451653) & 0xffffffff
        v = ((v ^ (v >> 13)) * 1274126177) & 0xffffffff
        return ((v ^ (v >> 16)) & 0xffff) / 65535.0
    ix, iz = math.floor(x), math.floor(z)
    ux, uz = x - ix, z - iz
    ux, uz = ux * ux * (3 - 2 * ux), uz * uz * (3 - 2 * uz)
    a, b, c, d = h(ix, iz), h(ix + 1, iz), h(ix, iz + 1), h(ix + 1, iz + 1)
    return (a + (b - a) * ux) * (1 - uz) + (c + (d - c) * ux) * uz


# ------------------------------------------------------------------ building blocks shared by the pieces
SANDBAGS = M('sandbags')
WIRE = M('barbed_wire')
HESCO = M('hesco_barrier')
CHAIN = M('chain_link_fence')
CHAIN_TOP = M('chain_link_fence_top')
TIN = M('corrugated_metal')
TIN_SLAB = M('corrugated_metal_slab')
TIN_STAIRS = M('corrugated_metal_stairs')
OLIVE = M('olive_metal')
OLIVE_SLAB = M('olive_metal_slab')
OLIVE_STAIRS = M('olive_metal_stairs')
ASPHALT = M('asphalt')
PLY = M('plywood')
POST = 'stripped_spruce_log'
GRAVEL = [('gravel', 5), ('coarse_dirt', 2), ('dirt_path', 1)]
PLATE = M('concrete_plate')            # precast concrete plates: cross road, patrol track, yards
PAVE = M('paving_stones')              # paving stones: footpaths, road edges
CONC = 'light_gray_concrete'           # walls of the permanent buildings
CONC_D = 'gray_concrete'               # plinth, bands, roof decks
FLOOR = 'polished_andesite'            # concrete floors inside
COPING = 'smooth_stone_slab'
ROOF = 'smooth_stone'                  # roof decks: a light concrete slab, also the ceiling inside
TWALL = M('t_wall')                    # Bremer/T-wall blast wall panel, FACING = the thin direction
TWALL_BASE = M('t_wall_base')


def sign_nbt(lines, color='black'):
    msgs = ['{"text":"%s"}' % l for l in (lines + ['', '', '', ''])[:4]]
    return ('{front_text:{messages:[%s],color:"%s",has_glowing_text:0b},back_text:{messages:[\'""\',\'""\',\'""\',\'""\'],'
            'color:"black",has_glowing_text:0b},is_waxed:1b}') % (','.join("'%s'" % m for m in msgs), color)


def guard_tower(p, x0, z0, ladder_side='south'):
    """Concrete guard tower on a 5x5 footprint, like the precast towers on US bases: a hollow shaft with a doorway
    towards the base and a ladder inside, a platform 5 up, a breast-high parapet, an open firing band all round
    between corner posts, a lintel band and a flat roof slab with an overhang; a lamp hangs over the platform."""
    x1, z1 = x0 + 4, z0 + 4
    cx, cz = x0 + 2, z0 + 2
    door = {'south': (cx, z1), 'north': (cx, z0), 'east': (x1, cz), 'west': (x0, cz)}[ladder_side]
    # the ladder hangs on the wall opposite the door, inside the shaft
    lad = {'south': (cx, z0 + 1, 'south'), 'north': (cx, z1 - 1, 'north'),
           'east': (x0 + 1, cz, 'east'), 'west': (x1 - 1, cz, 'west')}[ladder_side]
    for y in range(0, 5):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                p.set(x, y, z, (CONC_D if y == 0 else CONC) if edge else 'air')
    p.set(door[0], 0, door[1], 'air')
    p.set(door[0], 1, door[1], 'air')
    for y in range(0, 7):
        p.set(lad[0], y, lad[1], 'ladder', {'facing': lad[2]})
    # platform with the ladder hatch
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, z) != (lad[0], lad[1]):
                p.set(x, 5, z, CONC_D)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            corner = x in (x0, x1) and z in (z0, z1)
            if edge:
                p.set(x, 6, z, CONC)
                p.set(x, 7, z, CONC if corner else 'air')
                p.set(x, 8, z, CONC)
            else:
                for y in (6, 7, 8):
                    if (x, z) != (lad[0], lad[1]) or y > 6:
                        p.set(x, y, z, 'air')
    # roof slab with an overhang, a lamp under it
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            p.set(x, 9, z, COPING, {'type': 'bottom'})
    p.set(cx, 8, cz, 'lantern', {'hanging': 'true'})
    return p


def fighting_position(p, x0, z0, x1, z1, out):
    """Sandbagged fighting position on the rectangle x0..x1, z0..z1: walls two bags high open to the inside, the
    outer wall with a firing slit between its corners, overhead cover of planks with a row of bags on top, held up
    by two posts at the open side. out: the side facing the enemy (north/south/east/west)."""
    inner = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[out]
    def side(x, z):
        return {'north': z == z0, 'south': z == z1, 'west': x == x0, 'east': x == x1}
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            s = side(x, z)
            if s[inner] and not (s[out]):
                corner = sum(s.values()) > 1
                if corner:
                    p.set(x, 0, z, SANDBAGS)
                    p.set(x, 1, z, POST, {'axis': 'y'})
                    p.set(x, 2, z, POST, {'axis': 'y'})
                p.set(x, 3, z, 'spruce_slab', {'type': 'bottom'})
                continue
            if any(s.values()):
                corner = sum(s.values()) > 1
                p.set(x, 0, z, SANDBAGS)
                p.set(x, 1, z, SANDBAGS if (corner or not s[out]) else 'air')
                p.set(x, 2, z, SANDBAGS)
                p.set(x, 3, z, SANDBAGS if s[out] else 'spruce_slab', None if s[out] else {'type': 'bottom'})
            else:
                p.set(x, 3, z, 'spruce_slab', {'type': 'bottom'})


# ------------------------------------------------------------------ pieces
def core_ground():
    """Roads: the asphalt main road from the gate to the flight line with paved edges, the cross road of concrete
    plates between the rows of plots with paved kerbs, the concrete patrol track inside the fence; the plot corners
    marked with stakes."""
    p = Piece('core_ground', 3)
    x0, z0, x1, z1 = CORE
    road_end = FENCE['z1'] - 6                            # T-junction with the back patrol track, inside the wire
    for z in range(z0, road_end + 1):
        for x in range(GATE_X - 3, GATE_X + 4):
            p.set(x, -1, z, ASPHALT)
        for x in (GATE_X - 4, GATE_X + 4):
            p.set(x, -1, z, PAVE)
    # through the back gate and on to the edge of the levelled ground (later the road to the airfield)
    for z in range(road_end + 1, z1):
        for x in range(GATE_X - 3, GATE_X + 4):
            p.set(x, -1, z, ASPHALT)
        for x in (GATE_X - 4, GATE_X + 4):
            p.set(x, -1, z, PAVE)
    # centre line, dashed
    for z in range(z0 + 1, road_end - 6, 4):
        p.set(GATE_X, -1, z, M('asphalt_line'))
        p.set(GATE_X, -1, z + 1, M('asphalt_line'))
    for z in range(32, 39):
        for x in range(35, 156):
            if abs(x - GATE_X) > 4:
                p.set(x, -1, z, PAVE if z in (32, 38) else PLATE)
    f = FENCE
    for z in range(f['z0'] + 6, f['z1'] - 5):          # patrol track along the sides and the back
        for x in (f['x0'] + 6, f['x0'] + 7, f['x1'] - 7, f['x1'] - 6):
            p.set(x, -1, z, PLATE)
    for x in range(f['x0'] + 6, f['x1'] - 5):
        for z in (f['z1'] - 7, f['z1'] - 6):
            if abs(x - GATE_X) > 4:
                p.set(x, -1, z, PLATE)
    # lamp posts along the main road
    for z in range(16, 72, 14):
        for x in (GATE_X - 5, GATE_X + 5):
            for y in range(0, 5):
                p.set(x, y, z, 'iron_bars')
            p.set(x, 5, z, 'lantern')
    # plot corners: survey stakes
    for (a, b, c, d) in PLOTS.values():
        for x, z in ((a, b), (c, b), (a, d), (c, d)):
            p.set(x, 0, z, 'oak_fence')
    return p


def core_perimeter():
    """Concertina, the chain-link fence with its barbed-wire outrigger, HESCO along the front, guard towers at the
    corners, half way along the sides and either side of the gate, sandbagged fighting positions between them."""
    p = Piece('core_perimeter', 4)
    f = FENCE
    xa, xb, za, zb = f['x0'], f['x1'], f['z0'], f['z1']
    gate = range(GATE_X - 5, GATE_X + 6)
    # concertina: two rolls in front of the fence (three blocks out and two)
    for x in range(xa - 3, xb + 4):
        for z in (za - 3, za - 2):
            if x not in range(GATE_X - 6, GATE_X + 7):
                p.set(x, 0, z, WIRE)
        for z in (zb + 2, zb + 3):
            if x not in range(GATE_X - 6, GATE_X + 7):
                p.set(x, 0, z, WIRE)
    for z in range(za - 3, zb + 4):
        for x in (xa - 3, xa - 2, xb + 2, xb + 3):
            p.set(x, 0, z, WIRE)
    # the fence: two courses of mesh, the top course with the barbed-wire outrigger
    def fence_at(x, z):
        p.set(x, 0, z, CHAIN)
        p.set(x, 1, z, CHAIN)
        p.set(x, 2, z, CHAIN_TOP)
    for x in range(xa, xb + 1):
        if x not in gate:
            fence_at(x, za)
            fence_at(x, zb)
    for z in range(za, zb + 1):
        fence_at(xa, z)
        fence_at(xb, z)
    # the main gate (standing open) and the back gate to the airfield (shut): sliding gates two high that run out of
    # the housing in the east post across the road to the west post, and back into it
    for z, open_ in ((za, 'true'), (zb, 'false')):
        sliding_gate(p, GATE_X + 6, z, 'west', open_, posts=(GATE_X - 6,))
        for x in gate:
            for y in (0, 1):
                p.set(x, y, z, 'air')
    sign_wall(p, GATE_X - 6, 1, zb - 1, 'north', ['HINTERES TOR', '', 'zum Flugfeld'])
    # HESCO wall along the front, two cells high, just inside the fence
    for x in range(xa + 1, xb):
        if abs(x - GATE_X) > 10:
            p.set(x, 0, za + 2, HESCO)
            p.set(x, 1, za + 2, HESCO)
    # guard towers
    for (x, z), side in core_towers():
        guard_tower(p, x, z, side)
    # fighting positions between the towers, just behind the fence
    for z in (22, 60):
        fighting_position(p, xa + 1, z - 2, xa + 3, z + 2, 'west')
        fighting_position(p, xb - 3, z - 2, xb - 1, z + 2, 'east')
    for x in (60, 130):
        fighting_position(p, x - 2, zb - 3, x + 2, zb - 1, 'south')
    return p


def sliding_gate(p, x, z, facing, open_, posts=(), along='x'):
    """The posts of a sliding gate: the drive with a housing on it (gate two high) and concrete above with a lamp at
    (x, z), the gate running out of it towards facing; plain concrete posts with a lamp at the other ends."""
    p.set(x, 0, z, M('sliding_gate'), {'facing': facing, 'open': open_, 'powered': 'false'})
    p.set(x, 1, z, M('gate_housing'), {'facing': facing})
    p.set(x, 2, z, 'smooth_stone')
    p.set(x, 3, z, M('warning_light'), {'lit': 'false'})       # turns while the base is on alarm
    for o in posts:
        px, pz = (o, z) if along == 'x' else (x, o)
        for y in range(0, 3):
            p.set(px, y, pz, 'smooth_stone')
        p.set(px, 3, pz, 'lantern')


def core_towers():
    """The guard towers of the camp fence: (x0, z0) of the 5x5 footprint and the side of the door."""
    xa, za, xb, zb = FENCE['x0'], FENCE['z0'], FENCE['x1'], FENCE['z1']
    return [((xa + 1, za + 1), 'south'), ((xb - 5, za + 1), 'south'), ((xa + 1, zb - 5), 'north'),
            ((xb - 5, zb - 5), 'north'), ((xa + 1, 40), 'east'), ((xb - 5, 40), 'west'),
            ((GATE_X - 11, za + 1), 'south'), ((GATE_X + 7, za + 1), 'south')]


ECP_BOOTH = (GATE_X + 5, FENCE['z0'] + 6)   # x0, z0 of the guard booth at the entry control point


def core_ecp():
    """Entry control point inside the main gate: a chicane of concrete barriers, the guard booth with a sandbagged
    front, the drop arm, STOP signs, lights."""
    p = Piece('core_ecp', 5)
    za = FENCE['z0']
    # chicane: barrier rows from alternate sides narrow the road to five blocks
    for x in range(GATE_X - 3, GATE_X - 1):
        p.set(x, 0, za + 3, 'andesite_wall')
    for x in range(GATE_X + 2, GATE_X + 4):
        p.set(x, 0, za + 6, 'andesite_wall')
    # guard booth: a small concrete hut with windows all round, sandbags in front, a flat roof
    bx0, bz0 = ECP_BOOTH
    concrete_building(p, bx0, bz0, bx0 + 3, bz0 + 3, 3)
    for z in (bz0 + 1, bz0 + 2):
        p.set(bx0, 1, z, 'glass_pane')
        p.set(bx0 + 3, 1, z, 'glass_pane')
    p.set(bx0 + 1, 1, bz0, 'glass_pane')
    p.set(bx0 + 2, 1, bz0, 'glass_pane')
    steel_door(p, bx0 + 2, bz0 + 3, 'south')
    p.set(bx0 + 1, 0, bz0 + 1, 'spruce_stairs', {'facing': 'east'})
    p.set(bx0 + 1, 2, bz0 + 2, 'lantern', {'hanging': 'true'})
    for z in range(bz0 - 1, bz0 + 5):
        p.set(bx0 - 1, 0, z, SANDBAGS)
    p.set(bx0 - 1, 1, bz0 - 1, SANDBAGS)
    p.set(bx0 - 1, 1, bz0 + 4, SANDBAGS)
    # drop arm across the road at the booth, hinge post on the booth side, rest post opposite
    zb = bz0 + 1
    # (raised: right-click the striped post to lower it across the road; lowered it stops vehicles)
    p.set(GATE_X + 4, 0, zb, 'polished_andesite')
    p.set(GATE_X + 4, 1, zb, M('boom_barrier'), {'facing': 'west', 'open': 'true'})
    p.set(GATE_X - 4, 0, zb, 'stone_brick_wall')
    p.set(GATE_X - 4, 1, zb, 'air')
    # signs at the gate
    for x, txt in ((GATE_X - 5, ['HALT', 'STOP']), (GATE_X + 5, ['Ausweis', 'zeigen'])):
        p.set(x, 0, za - 1, 'spruce_sign', {'rotation': '8'}, sign_nbt(txt, 'red'))
    # lamps on poles either side of the gate
    for x in (GATE_X - 5, GATE_X + 5):
        for y in range(0, 4):
            p.set(x, y, za + 1, 'iron_bars')
        p.set(x, 4, za + 1, 'lantern')
    return p


def sea_hut(p, x0, z0, x1, z1, door, windows=(), floor_y=0, wall_h=4, mat=PLY, roof=TIN_SLAB, roof_full=TIN):
    """Plywood "SEA hut" on a concrete pad: walls wall_h high from floor_y, a low-pitched corrugated roof with the
    ridge along x, overhanging the walls by one; door = (x, z, facing); windows = [(x, y, z)]."""
    p.fill(x0 - 1, floor_y - 1, z0 - 1, x1 + 1, floor_y - 1, z1 + 1, 'smooth_stone')
    for y in range(floor_y, floor_y + wall_h):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                corner = x in (x0, x1) and z in (z0, z1)
                p.set(x, y, z, (POST if corner else mat) if edge else 'air', {'axis': 'y'} if edge and corner else None)
    p.fill(x0 + 1, floor_y - 1, z0 + 1, x1 - 1, floor_y - 1, z1 - 1, 'spruce_planks')
    for (x, y, z) in windows:
        p.set(x, y, z, 'glass_pane')
    dx, dz, facing = door
    p.set(dx, floor_y, dz, 'spruce_door', {'half': 'lower', 'facing': facing, 'hinge': 'left'})
    p.set(dx, floor_y + 1, dz, 'spruce_door', {'half': 'upper', 'facing': facing, 'hinge': 'left'})
    # roof: half a block of rise every two blocks in from the eaves - the shallow pitch of a real B-hut
    top = floor_y + wall_h
    zs = list(range(z0 - 1, z1 + 2))
    n = len(zs)
    for i, z in enumerate(zs):
        k = min(i, n - 1 - i) // 2                # half steps in from the nearer eave
        y = top + k // 2
        typ = 'bottom' if k % 2 == 0 else 'top'
        for x in range(x0 - 1, x1 + 2):
            p.set(x, y, z, roof, {'type': typ})
        # gable ends: plywood up to the roof; under a top slab the half block left open is closed with a full
        # block of roofing over the gable wall, like the flashing along the verge of a real hut
        if z0 <= z <= z1:
            for yy in range(top, y):
                p.set(x0, yy, z, mat)
                p.set(x1, yy, z, mat)
            if typ == 'top':
                p.set(x0, y, z, roof_full)
                p.set(x1, y, z, roof_full)
        # clear the attic inside, up to the roof
        if z0 < z < z1:
            for yy in range(top, y):
                for x in range(x0 + 1, x1):
                    p.set(x, yy, z, 'air')
    return top


def hesco_ring(p, x0, z0, x1, z1, gaps=(), h=2):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                continue
            if any(g(x, z) for g in gaps):
                continue
            for y in range(h):
                p.set(x, y, z, HESCO)


def antenna_mast(p, x, z, h):
    for y in range(0, h):
        p.set(x, y, z, 'iron_bars')
    p.set(x, h, z, 'lightning_rod', {'facing': 'up'})
    p.set(x, 0, z, 'polished_andesite')


def concrete_building(p, x0, z0, x1, z1, h, windows=(), roof_lights=(), plinth=True):
    """Flat-roofed concrete building on x0..x1, z0..z1: a darker plinth course, walls h high, a roof deck at y=h
    with a slab coping round the edge, a concrete floor inside. windows = [(x, y, z)] glass panes set into the
    walls; roof_lights = [(x, z)] ceiling lights set into the deck. Returns the y of the roof deck."""
    p.fill(x0 - 1, -1, z0 - 1, x1 + 1, -1, z1 + 1, 'smooth_stone')
    for y in range(0, h):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                if edge:
                    p.set(x, y, z, CONC_D if (y == 0 and plinth) or y == h - 1 else CONC)
                else:
                    p.set(x, y, z, 'air')
    p.fill(x0 + 1, -1, z0 + 1, x1 - 1, -1, z1 - 1, FLOOR)
    p.fill(x0, h, z0, x1, h, z1, ROOF)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                p.set(x, h + 1, z, COPING, {'type': 'bottom'})
    for (x, y, z) in windows:
        p.set(x, y, z, 'glass_pane')
    for (x, z) in roof_lights:
        p.set(x, h, z, 'sea_lantern')
    return h


def steel_door(p, x, z, facing, y=0, inside=None):
    """Iron door with a button outside and a pressure plate inside (it closes behind you). facing = the way out."""
    inward = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}[facing]
    p.set(x, y, z, 'iron_door', {'half': 'lower', 'facing': inward, 'hinge': 'left'})
    p.set(x, y + 1, z, 'iron_door', {'half': 'upper', 'facing': inward, 'hinge': 'left'})
    dx, dz = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}[facing]
    side = {'north': (1, 0), 'south': (-1, 0), 'east': (0, 1), 'west': (0, -1)}[facing]
    # button on the wall beside the door, outside
    p.set(x + side[0] + dx, y + 1, z + side[1] + dz, 'stone_button', {'face': 'wall', 'facing': facing})
    p.set(x - dx, y, z - dz, 'stone_pressure_plate')


def t_wall_row(p, x0, z0, x1, z1, h=3):
    """A row of T-walls (Bremer walls) from x0,z0 to x1,z1 (straight along x or z), h blocks high."""
    along_x = z0 == z1
    facing = 'south' if along_x else 'east'
    for i in range((x1 - x0 if along_x else z1 - z0) + 1):
        x, z = (x0 + i, z0) if along_x else (x0, z0 + i)
        p.set(x, 0, z, TWALL_BASE, {'facing': facing})
        for y in range(1, h):
            p.set(x, y, z, TWALL, {'facing': facing})


def roof_unit(p, x, y, z):
    """Air conditioner on a roof: a grey box with a fan grille on top."""
    p.set(x, y, z, 'smooth_stone')
    p.set(x + 1, y, z, 'smooth_stone')
    p.set(x, y + 1, z, 'iron_trapdoor', {'facing': 'north', 'half': 'bottom'})
    p.set(x + 1, y + 1, z, 'iron_trapdoor', {'facing': 'north', 'half': 'bottom'})


def sign_wall(p, x, y, z, facing, lines, color='black'):
    p.set(x, y, z, 'spruce_wall_sign', {'facing': facing}, sign_nbt(lines, color))


def hq(level=1):
    """Gefechtsstand (tactical operations centre): a flat-roofed concrete building inside a HESCO enclosure, a T-wall
    blast wall in front of the steel door, the situation table in the middle, desks with screens along the walls,
    the drone terminal, a generator with fuel drums, antenna masts, air conditioners on the roof, a flag pole."""
    p = Piece('hq_%d' % level, 7)
    X0, Z0, X1, Z1 = PLOTS['hq']
    # yard: concrete plates inside the HESCO, a paved path to the road
    for x in range(X0 + 1, X1):
        for z in range(Z0 + 1, Z1):
            p.set(x, -1, z, PLATE)
    for x in range(X0 - 1, X0 + 3):
        for z in range(Z0 + 8, Z0 + 12):
            p.set(x, -1, z, PAVE)
    hesco_ring(p, X0 + 1, Z0 + 1, X1 - 1, Z1 - 1, gaps=(lambda x, z: x == X0 + 1 and Z0 + 8 <= z <= Z0 + 11,))
    # the building: 16 x 11, door in the west wall facing the road
    hx0, hz0, hx1, hz1 = X0 + 5, Z0 + 4, X0 + 20, Z0 + 14
    cx, cz = (hx0 + hx1) // 2, (hz0 + hz1) // 2
    win = [(x, y, z) for x in (hx0 + 3, hx0 + 7, hx0 + 11) for z in (hz0, hz1) for y in (1, 2)]
    top = concrete_building(p, hx0, hz0, hx1, hz1, 4, win, [(hx0 + 4, cz), (cx, cz), (hx1 - 4, cz)])
    steel_door(p, hx0, hz0 + 6, 'west')
    # blast wall: T-walls in front of the door, open at both ends
    t_wall_row(p, hx0 - 3, hz0 + 3, hx0 - 3, hz0 + 9)
    for x, z in ((hx0 + 5, hz0 + 2), (hx1 - 5, hz1 - 2)):
        roof_unit(p, x, top + 1, z)
    # inside: the situation table in the middle, desks with screens along the long walls, the drone terminal
    p.set(cx, 0, cz, M('fob_command'))
    p.set(cx + 1, 0, cz, 'spruce_slab', {'type': 'top'})
    p.set(cx - 1, 0, cz, 'spruce_slab', {'type': 'top'})
    for x in range(hx0 + 2, hx1 - 1):
        if x in (cx - 1, cx, cx + 1):
            continue
        for z, face, chair in ((hz0 + 1, 'north', hz0 + 2), (hz1 - 1, 'south', hz1 - 2)):
            p.set(x, 0, z, 'spruce_slab', {'type': 'top'})
            if x % 2 == 0:
                p.set(x, 1, z, 'black_stained_glass_pane')
                p.set(x, 0, chair, 'spruce_stairs', {'facing': 'south' if face == 'north' else 'north'})
    p.set(hx1 - 1, 0, hz0 + 1, M('drone_terminal'), {'facing': 'west'})
    # map boards on the gable end wall
    for z in range(cz - 2, cz + 3):
        for y in (1, 2):
            p.set(hx1 - 1, y, z, M('situation_board'), {'facing': 'west'})
    # chests for maps and paperwork, a bunk for the duty officer
    p.set(hx0 + 1, 0, hz1 - 1, 'chest', {'facing': 'east'})
    p.set(hx0 + 1, 0, hz0 + 1, 'barrel', {'facing': 'up'})
    # generator set with fuel drums on the east side, cables to the hut
    gx, gz = hx1 + 2, hz0 + 2
    p.set(gx, 0, gz, 'green_terracotta')
    p.set(gx, 0, gz + 1, 'green_terracotta')
    p.set(gx, 1, gz, 'iron_trapdoor', {'facing': 'east', 'half': 'bottom'})
    p.set(gx, 1, gz + 1, 'iron_trapdoor', {'facing': 'east', 'half': 'bottom'})
    p.set(gx, 1, gz + 2, 'lightning_rod', {'facing': 'up'})
    for z in (gz + 4, gz + 5):
        p.set(gx, 0, z, 'barrel', {'facing': 'up'})
    p.set(gx + 1, 0, gz + 5, 'barrel', {'facing': 'up'})
    # antenna masts: a tall one in the yard corner, a whip on the roof
    p.set(hx1 - 2, top + 1, hz0 + 2, M('siren'), {'facing': 'north'})      # the alarm siren
    antenna_mast(p, X1 - 3, Z1 - 3, 12)
    antenna_mast(p, X1 - 3, Z0 + 3, 9)
    p.set(hx0 + 2, top + 1, hz0 + 3, 'lightning_rod', {'facing': 'up'})
    # flag pole at the entrance
    for y in range(0, 9):
        p.set(X0 + 3, y, Z0 + 7, 'iron_bars')
    p.set(X0 + 3, 9, Z0 + 7, 'lightning_rod', {'facing': 'up'})
    p.set(X0 + 4, 8, Z0 + 7, 'green_wall_banner', {'facing': 'east'})
    # sign
    p.set(X0 + 2, 0, Z0 + 12, 'spruce_sign', {'rotation': '4'}, sign_nbt(['GEFECHTS-', 'STAND', '', 'TOC']))
    return p


def motor_pool(level=1):
    """Fahrzeughalle (motor pool): a concrete maintenance hall with three drive-through bays big enough for a tank or
    the missile truck (9 wide, 12 deep, 7 high inside, doors 7 x 4.5 with the roller shutters rolled up), hazard
    stripes on the door jambs, an inspection pit, workbenches and a chain hoist; an office, a wash rack and a
    marked parking pad beside it, an asphalt apron in front."""
    p = Piece('motor_pool_%d' % level, 11)
    X0, Z0, X1, Z1 = PLOTS['motor_pool']
    # clear the plot (survey stakes) and lay the ground
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            p.set(x, 0, z, 'air')
            p.set(x, -1, z, PLATE)
    nb = 3 if level == 1 else 5                             # level 2: five bays over the whole plot
    hx0, hz0, hx1, hz1 = X0, Z0, X0 + 10 * nb, Z0 + 13      # hall, doors in the south wall (towards the cross road)
    H = 7
    bays = [(hx0 + 1 + 10 * i, hx0 + 9 + 10 * i) for i in range(nb)]
    lights = [(x, z) for (a, b) in bays for x in (a + 2, b - 2) for z in (hz0 + 3, hz0 + 8)]
    win = [(x, 5, z) for x in range(hx0 + 2, hx1 - 1, 3) for z in (hz0,)] + \
          [(x, 5, z) for z in range(hz0 + 2, hz1 - 1, 3) for x in (hx0, hx1)]
    top = concrete_building(p, hx0, hz0, hx1, hz1, H, win, lights)
    for i, (a, b) in enumerate(bays):
        d0, d1 = a + 1, b - 1                                # door opening, 7 wide
        for x in range(d0, d1 + 1):
            for y in range(0, 4):
                p.set(x, y, hz1, 'air')
            p.set(x, 4, hz1, OLIVE_SLAB, {'type': 'top'})      # the bottom of the rolled-up shutter
            p.set(x, 5, hz1 - 1, OLIVE)                        # the shutter drum inside, over the opening
            p.set(x, -1, hz1, FLOOR)
        for x in (d0 - 1, d1 + 1):                             # hazard stripes on the jambs
            for y in range(0, 4):
                p.set(x, y, hz1, 'yellow_concrete' if y % 2 == 0 else 'black_concrete')
        sign_wall(p, (d0 + d1) // 2, 5, hz1 + 1, 'south', ['', 'HALLE %d' % (i + 1)], 'white')
        # yellow lines on the floor between the bays
        if i < nb - 1:
            for z in range(hz0 + 1, hz1):
                p.set(b + 1, -1, z, 'yellow_concrete')
    # inspection pit in the middle bay: one wide, eight long, two deep, steps down at the back
    a, b = bays[1]
    px0, px1, pz0, pz1 = a + 4, a + 4, hz0 + 3, hz0 + 10    # one wide: the wheels straddle it
    for x in range(px0 - 1, px1 + 2):
        for z in range(pz0 - 1, pz1 + 2):
            for y in (-1, -2, -3):
                inside = px0 <= x <= px1 and pz0 <= z <= pz1
                if inside:
                    p.set(x, y, z, FLOOR if y == -3 else 'air')
                else:
                    p.set(x, y, z, 'stone_bricks' if y > -3 else FLOOR)
    p.set(px0, -2, pz0, 'stone_brick_stairs', {'facing': 'south'})
    p.set(px1, -2, pz0, 'stone_brick_stairs', {'facing': 'south'})
    p.set(px0 - 1, -2, pz0 + 4, 'sea_lantern')
    p.set(px1 + 1, -2, pz0 + 4, 'sea_lantern')
    for x in (px0, px1):                                     # a yellow edge round the pit
        p.set(x, -1, pz0 - 1, 'yellow_concrete')
        p.set(x, -1, pz1 + 1, 'yellow_concrete')
    # workbenches along the back wall
    bench = ['crafting_table', 'smithing_table', 'anvil', 'grindstone', 'barrel', 'chest', 'blast_furnace',
             'stonecutter', 'crafting_table', 'barrel', 'chest', 'anvil']
    xs = [x for x in range(hx0 + 2, hx1 - 1) if not any(a + 3 <= x <= a + 5 for (a, _) in bays[1:2])]
    for x, blk in zip(xs[::2], bench):
        props = {'facing': 'south'} if blk in ('anvil', 'chest', 'blast_furnace', 'stonecutter') else None
        if blk == 'barrel':
            props = {'facing': 'up'}
        if blk == 'grindstone':
            props = {'face': 'floor', 'facing': 'south'}
        p.set(x, 0, hz0 + 1, blk, props)
    p.set(hx0 + 1, 0, hz0 + 1, M('gunsmith_table'), {'facing': 'south'})
    # chain hoists over bays one and three
    for (a, b) in (bays[0], bays[2]):
        x = (a + b) // 2
        for y in range(4, H):
            p.set(x, y, hz0 + 6, 'chain', {'axis': 'y'})
        p.set(x, 3, hz0 + 6, 'lightning_rod', {'facing': 'down'})
    # the vehicle terminal at the back wall: build vehicles and fit upgrades in the bays
    p.set(hx0 + 2, 0, hz0 + 1, M('vehicle_terminal'), {'facing': 'south'})
    sign_wall(p, hx0 + 2, 2, hz0 + 1, 'south', ['FAHRZEUG-', 'TERMINAL'])
    if level >= 2:
        # overhead crane over the two new bays: runway beams along the side walls, a yellow bridge, a hoist
        for x in range(bays[3][0], hx1):
            for z in (hz0 + 1, hz1 - 2):
                p.set(x, 6, z, 'iron_block')
        cx = (bays[3][1] + bays[4][0]) // 2
        for z in range(hz0 + 1, hz1 - 1):
            p.set(cx, 6, z, 'yellow_concrete')
            p.set(cx + 1, 6, z, 'yellow_concrete')
        p.set(cx, 5, hz0 + 6, 'iron_block')
        for y in (4, 5):
            p.set(cx + 1, y, hz0 + 6, 'chain', {'axis': 'y'})
        p.set(cx + 1, 3, hz0 + 6, 'lightning_rod', {'facing': 'down'})
        sign_wall(p, (hx0 + hx1) // 2, 6, hz1 + 1, 'south', ['INSTANDSETZUNG'], 'white')
    # apron in front of the doors, down to the cross road
    for x in range(hx0 - 1, hx1 + 2):
        for z in range(hz1 + 1, Z1 + 2):
            p.set(x, -1, z, ASPHALT)
    if level == 1:
        # office annex east of the hall
        ox0, oz0, ox1, oz1 = hx1 + 2, Z0, hx1 + 10, Z0 + 7
        owin = [(x, y, oz1) for x in (ox0 + 2, ox1 - 2) for y in (1, 2)] + [(ox1, y, oz0 + 3) for y in (1, 2)]
        otop = concrete_building(p, ox0, oz0, ox1, oz1, 4, owin, [(ox0 + 4, oz0 + 3)])
        steel_door(p, ox0 + 4, oz1, 'south')
        p.set(ox0 + 1, 0, oz0 + 1, 'spruce_slab', {'type': 'top'})
        p.set(ox0 + 2, 0, oz0 + 1, 'spruce_slab', {'type': 'top'})
        p.set(ox0 + 1, 1, oz0 + 1, 'black_stained_glass_pane')
        p.set(ox0 + 1, 0, oz0 + 2, 'spruce_stairs', {'facing': 'north'})
        p.set(ox1 - 1, 0, oz0 + 1, 'chest', {'facing': 'west'})
        p.set(ox1 - 1, 0, oz0 + 2, 'barrel', {'facing': 'up'})
        for y in (1, 2):
            p.set(ox0 + 4, y, oz0 + 1, M('situation_board'), {'facing': 'south'})
        roof_unit(p, ox0 + 3, otop + 1, oz0 + 3)
        sign_wall(p, ox0 + 2, 2, oz1 + 1, 'south', ['FAHRZEUG-', 'HALLE', '', 'MOTOR POOL'])
        # wash rack: a concrete pad with a kerb, a drain grate and a water trough
        wx0, wz0, wx1, wz1 = ox1 + 2, Z0, X1, Z0 + 7
        for x in range(wx0, wx1 + 1):
            for z in range(wz0, wz1 + 1):
                edge = x in (wx0, wx1) or z in (wz0, wz1)
                p.set(x, -1, z, FLOOR)
                if edge and z != wz1:
                    p.set(x, 0, z, COPING, {'type': 'bottom'})
        p.set((wx0 + wx1) // 2, -1, (wz0 + wz1) // 2, 'iron_trapdoor', {'facing': 'north', 'half': 'top'})
        p.set(wx1 - 1, 0, wz0 + 1, 'water_cauldron', {'level': '3'})
        sign_wall(p, wx0 + 1, 1, wz0, 'south', ['WASCHPLATZ'])
        # parking pad with stalls
        for x in range(ox0, X1 + 1):
            for z in range(Z0 + 9, Z1 + 1):
                p.set(x, -1, z, ASPHALT)
        for x in range(ox0 + 1, X1 + 1, 5):
            for z in range(Z0 + 10, Z0 + 16):
                p.set(x, -1, z, 'yellow_concrete')
    # the vehicle lot along the cross road (between the hall and the ammunition point): two long stalls for whatever
    # the terminal builds when every bay is taken
    lx0, lz0, lx1, lz1 = LOT
    for x in range(lx0, lx1 + 1):
        for z in range(lz0, lz1 + 1):
            p.set(x, -1, z, ASPHALT)
    for (a, b) in LOT_STALLS:
        for z in range(lz0 + 1, lz1 + 1):
            p.set(a - 1, -1, z, 'yellow_concrete')
            p.set(b + 1, -1, z, 'yellow_concrete')
    p.set(lx0, 0, lz1, 'smooth_stone')
    p.set(lx0, 1, lz1, 'smooth_stone')
    sign_wall(p, lx0, 1, lz1 - 1, 'north', ['ABSTELLPLATZ', 'Fahrzeuge'])
    # lamps at the apron corners
    for x in (hx0 - 1, X1):
        for y in range(0, 5):
            p.set(x, y, Z1, 'iron_bars')
        p.set(x, 5, Z1, 'lantern')
    return p


def barracks(level=1):
    """Unterkunft (barracks): a concrete block of level + 1 storeys with the recruiting office (the barracks desk where soldiers
    are hired), a day room and the stairs on the ground floor, the sleeping bay with bunks and lockers upstairs;
    a canopy over the entrance, a flag, a duck-and-cover bunker of concrete and sandbags beside it."""
    p = Piece('barracks_%d' % level, 13)
    X0, Z0, X1, Z1 = PLOTS['barracks']
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            p.set(x, 0, z, 'air')
            p.set(x, -1, z, 'grass_block')
    bx0, bz0, bx1, bz1 = X0 + 4, Z0 + 2, X0 + 39, Z0 + 12       # 36 x 11
    F = 4                                                         # ground y 0..3, deck 4, next storey 5..8, ...
    storeys = level + 1                                           # level 2 adds a third storey
    decks = [5 * k + 4 for k in range(storeys - 1)]               # floor slabs between the storeys
    ex = (bx0 + bx1) // 2                                         # entrance
    win = []
    for x in range(bx0 + 2, bx1 - 1, 3):
        if abs(x - ex) <= 1:
            continue
        for z in (bz0, bz1):
            for k in range(storeys):
                win += [(x, 5 * k + 1, z), (x, 5 * k + 2, z)]
    for z in (bz0 + 3, bz1 - 3):
        for x in (bx0, bx1):
            for k in range(storeys):
                win += [(x, 5 * k + 1, z), (x, 5 * k + 2, z)]
    lights = [(x, z) for x in range(bx0 + 3, bx1 - 1, 6) for z in (bz0 + 3, bz1 - 3)]
    top = concrete_building(p, bx0, bz0, bx1, bz1, 5 * storeys - 1, win, lights)
    # the floors between the storeys, lamps under them, and a band on the facade at each
    for d in decks:
        for x in range(bx0 + 1, bx1):
            for z in range(bz0 + 1, bz1):
                p.set(x, d, z, FLOOR)
        for (x, z) in lights:
            p.set(x, d - 1, z, 'lantern', {'hanging': 'true'})
        for x in range(bx0, bx1 + 1):
            for z in (bz0, bz1):
                p.set(x, d, z, CONC_D)
        for z in range(bz0, bz1 + 1):
            for x in (bx0, bx1):
                p.set(x, d, z, CONC_D)
    # entrance: double steel door in the south facade, a canopy, steps
    steel_door(p, ex, bz1, 'south')
    p.set(ex + 1, 0, bz1, 'iron_door', {'half': 'lower', 'facing': 'north', 'hinge': 'right'})
    p.set(ex + 1, 1, bz1, 'iron_door', {'half': 'upper', 'facing': 'north', 'hinge': 'right'})
    p.set(ex + 1, 0, bz1 - 1, 'stone_pressure_plate')
    for x in range(ex - 2, ex + 4):
        for z in range(bz1 + 1, bz1 + 4):
            p.set(x, 3, z, COPING, {'type': 'bottom'})
            p.set(x, -1, z, FLOOR)
    for x in (ex - 2, ex + 3):
        for y in range(0, 3):
            p.set(x, y, bz1 + 3, 'iron_bars')
    for x in range(ex - 1, ex + 3):
        for z in range(bz1 + 4, Z1 + 2):
            p.set(x, -1, z, PAVE)
    sign_wall(p, ex - 1, 2, bz1 + 1, 'south', ['UNTERKUNFT', '', 'KASERNE'])
    # ground floor: partition walls
    wa, wb = bx0 + 11, bx1 - 11                                   # office | stair hall | day room
    for x in (wa, wb):
        for z in range(bz0 + 1, bz1):
            for y in range(0, F):
                p.set(x, y, z, CONC)
        for y in (0, 1):
            p.set(x, y, bz1 - 3, 'air')                           # doorways near the front
    # recruiting office (west): the barracks desk, a counter, chairs, flags, a notice board
    ox = bx0 + 5
    p.set(ox, 0, bz0 + 4, M('barracks'), {'facing': 'south'})
    for x in (ox - 2, ox - 1, ox + 1, ox + 2):
        p.set(x, 0, bz0 + 4, 'spruce_slab', {'type': 'top'})
    p.set(ox - 1, 0, bz0 + 3, 'spruce_stairs', {'facing': 'south'})
    p.set(ox + 1, 0, bz0 + 3, 'spruce_stairs', {'facing': 'south'})
    for x in (ox - 2, ox + 2):
        p.set(x, 0, bz0 + 6, 'spruce_stairs', {'facing': 'north'})
    for y in (1, 2):
        for x in (ox - 1, ox, ox + 1):
            p.set(x, y, bz0 + 1, M('situation_board'), {'facing': 'south'})
    p.set(bx0 + 1, 2, bz0 + 2, 'green_wall_banner', {'facing': 'east'})
    p.set(bx0 + 1, 2, bz1 - 2, 'green_wall_banner', {'facing': 'east'})
    p.set(bx0 + 1, 0, bz1 - 1, 'chest', {'facing': 'east'})
    p.set(bx0 + 1, 0, bz0 + 1, 'barrel', {'facing': 'up'})
    sign_wall(p, wa + 1, 2, bz1 - 3, 'east', ['REKRUTIERUNG'])
    # day room (east): tables and benches, a jukebox, lockers
    for tx in (wb + 3, wb + 7):
        for tz in (bz0 + 3, bz0 + 6):
            p.set(tx, 0, tz, 'spruce_slab', {'type': 'top'})
            p.set(tx + 1, 0, tz, 'spruce_slab', {'type': 'top'})
            p.set(tx, 0, tz - 1, 'spruce_stairs', {'facing': 'south'})
            p.set(tx + 1, 0, tz + 1, 'spruce_stairs', {'facing': 'north'})
    p.set(bx1 - 1, 0, bz0 + 1, 'jukebox')
    for z in range(bz0 + 3, bz1 - 1):
        p.set(bx1 - 1, 0, z, 'barrel', {'facing': 'west'})
    # stairs in the hall: one straight flight per storey along the back wall, each further east
    sx = wa + 3
    for k, d in enumerate(decks):
        x0 = sx + 6 * k
        for i in range(F + 1):
            p.set(x0 + i, d - F + i, bz0 + 1, 'stone_brick_stairs', {'facing': 'east'})
            for y in range(d - F, d - F + i):
                p.set(x0 + i, y, bz0 + 1, CONC)
            if i < F:
                p.set(x0 + i, d, bz0 + 1, 'air')                  # the hole in the slab over the flight
        for i in range(F):                                        # railing round the hole upstairs
            p.set(x0 + i, d + 1, bz0 + 2, 'iron_bars')
        p.set(x0 - 1, d + 1, bz0 + 1, 'iron_bars')
    # upstairs: sleeping bays - bunks along both long walls, a locker beside each
    for d in decks:
        y = d + 1
        for x in range(bx0 + 2, bx1 - 1, 3):
            if sx - 1 <= x <= sx + 6 * len(decks) + 1:
                continue
            p.set(x, y, bz0 + 1, 'green_bed', {'facing': 'north', 'part': 'head'})
            p.set(x, y, bz0 + 2, 'green_bed', {'facing': 'north', 'part': 'foot'})
            p.set(x + 1, y, bz0 + 1, 'barrel', {'facing': 'south'})
            p.set(x, y, bz1 - 1, 'green_bed', {'facing': 'south', 'part': 'head'})
            p.set(x, y, bz1 - 2, 'green_bed', {'facing': 'south', 'part': 'foot'})
            p.set(x + 1, y, bz1 - 1, 'barrel', {'facing': 'north'})
    # roof: air conditioners, an antenna
    for x in (bx0 + 6, bx0 + 18, bx1 - 6):
        roof_unit(p, x, top + 1, bz0 + 3)
    p.set(bx1 - 2, top + 1, bz1 - 2, 'lightning_rod', {'facing': 'up'})
    # flag pole at the entrance
    for y in range(0, 9):
        p.set(ex - 4, y, bz1 + 3, 'iron_bars')
    p.set(ex - 4, 9, bz1 + 3, 'lightning_rod', {'facing': 'up'})
    p.set(ex - 3, 8, bz1 + 3, 'green_wall_banner', {'facing': 'east'})
    # duck-and-cover bunker east of the block: a concrete tunnel open at both ends, sandbags on top
    kx0, kz0 = bx1 + 3, bz0 + 3
    for x in range(kx0, kx0 + 6):
        for z in (kz0, kz0 + 3):
            p.set(x, 0, z, CONC)
            p.set(x, 1, z, CONC)
        for z in range(kz0, kz0 + 4):
            p.set(x, 2, z, CONC_D)
            p.set(x, 3, z, SANDBAGS)
        for z in (kz0 + 1, kz0 + 2):
            p.set(x, -1, z, FLOOR)
    # benches and a smoking area by the bunker
    p.set(kx0 + 1, 0, kz0 + 6, 'spruce_stairs', {'facing': 'north'})
    p.set(kx0 + 2, 0, kz0 + 6, 'spruce_stairs', {'facing': 'north'})
    p.set(kx0 + 4, 0, kz0 + 6, 'cauldron')
    return p


# ------------------------------------------------------------------ textures and models of the new blocks
def tex(seed):
    return random.Random(seed)


def chain_link(top=False):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    r = tex(31 + top)
    y0 = 7 if top else 0
    for y in range(y0, 16):
        for x in range(16):
            if (x + y) % 4 == 0 or (x - y) % 4 == 0:
                c = 150 + r.randint(-14, 12)
                px[x, y] = (c, c + 4, c + 6, 255)
    if top:
        # top rail and the barbed-wire strands on the outrigger above it
        for x in range(16):
            px[x, 7] = (120, 124, 126, 255)
            px[x, 6] = (168, 172, 174, 255)
        for y in (1, 4):
            for x in range(16):
                px[x, y] = (110, 108, 104, 255)
            for x in range(1, 16, 4):
                px[x, y - 1] = px[x + 1, y + 1] = (96, 94, 90, 255)
        for y in range(0, 7):
            px[0, y] = px[15, y] = (128, 130, 130, 255)     # outrigger arms
    return img


def hesco_side():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(41)
    for y in range(16):
        for x in range(16):
            j = r.randint(-7, 7)
            bulge = -10 if y in (0, 15) else (-4 if y in (1, 14) else 0)
            px[x, y] = (196 + j + bulge, 178 + j + bulge, 136 + j + bulge, 255)
    for i in range(16):
        for k in (0, 5, 10, 15):
            px[k, i] = (124, 126, 124, 255)
            px[i, k] = (124, 126, 124, 255)
    for a in (0, 5, 10, 15):
        for b in (0, 5, 10, 15):
            px[a, b] = (164, 166, 164, 255)
    return img


def hesco_top():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(42)
    for y in range(16):
        for x in range(16):
            j = r.randint(-10, 10)
            c = (168 + j, 146 + j, 104 + j)
            if r.random() < 0.08:
                c = (120 + j, 112 + j, 100 + j)
            px[x, y] = c + (255,)
    for i in range(16):
        for k in (0, 15):
            px[i, k] = px[k, i] = (196, 178, 136, 255)
    for i in range(16):
        for k in (1, 14):
            if px[i, k][0] < 190:
                px[i, k] = (184, 168, 128, 255)
    for a in (0, 5, 10, 15):
        px[a, 0] = px[a, 15] = px[0, a] = px[15, a] = (150, 152, 150, 255)
    return img


def corrugated(base, seed):
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(seed)
    shade = (1.18, 1.05, 0.82, 0.96)
    streaks = [r.randint(0, 15) for _ in range(3)]
    for y in range(16):
        for x in range(16):
            s = shade[x % 4] * r.uniform(0.97, 1.03)
            c = [min(255, int(v * s)) for v in base]
            if x in streaks and y > 6 and r.random() < 0.6:
                c = [int(c[0] * 0.9 + 14), int(c[1] * 0.86 + 4), int(c[2] * 0.8)]
            px[x, y] = tuple(c) + (255,)
    for x in range(16):
        px[x, 15] = tuple(int(v * 0.8) for v in px[x, 15][:3]) + (255,)    # sheet overlap
    return img


def asphalt(line=False):
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(51)
    for y in range(16):
        for x in range(16):
            j = r.randint(-6, 6)
            c = (60 + j, 60 + j, 62 + j)
            if r.random() < 0.07:
                c = (96 + j, 94 + j, 92 + j)
            if line and 6 <= x <= 9:
                c = (204 + j, 196 + j, 150 + j)
            px[x, y] = c + (255,)
    return img


def concrete_plate():
    """Precast concrete road plate: a light, fine-grained slab with a faint joint along two edges, so a road of
    them reads as a row of plates."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(61)
    for y in range(16):
        for x in range(16):
            j = r.randint(-5, 5)
            c = (168 + j, 166 + j, 160 + j)
            q = r.random()
            if q < 0.06:
                c = (148 + j, 146 + j, 141 + j)
            elif q < 0.09:
                c = (186 + j, 184 + j, 178 + j)
            if x == 15 or y == 15:
                c = (132 + j, 130 + j, 126 + j)
            elif x == 0 or y == 0:
                c = (178 + j, 176 + j, 170 + j)
            px[x, y] = c + (255,)
    return img


def paving_stones():
    """Grey paving stones in a running bond, a dark sand joint between them, each stone a touch different."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(62)
    tones = {}
    for y in range(16):
        row = y // 4
        for x in range(16):
            off = 4 if row % 2 else 0
            sx = ((x + off) % 16) // 8
            key = (row, sx)
            if key not in tones:
                tones[key] = r.randint(-12, 10)
            t = tones[key]
            j = r.randint(-4, 4)
            gap = y % 4 == 3 or (x + off) % 8 == 7
            c = (96 + j, 94 + j, 90 + j) if gap else (150 + t + j, 149 + t + j, 145 + t + j)
            if not gap and ((x + off) % 8 == 0 or y % 4 == 0):
                c = tuple(min(255, v + 10) for v in c)
            px[x, y] = c + (255,)
    return img


def boom_barrier_tex():
    r = tex(77)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for x in range(16):
        for y in range(16):
            red = ((x + y) // 4) % 2 == 0
            c = (190, 35, 30) if red else (235, 232, 225)
            j = r.randint(-8, 8)
            px[x, y] = (c[0] + j, max(0, c[1] + j), max(0, c[2] + j), 255)
            if x in (0, 15) or y in (0, 15):
                px[x, y] = (90, 90, 92, 255)
    return img


def plywood():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(61)
    phase = [r.uniform(0, 6.28) for _ in range(3)]
    for y in range(16):
        for x in range(16):
            g = math.sin(y * 1.3 + math.sin(x * 0.35 + phase[0]) * 1.8 + phase[1])
            j = r.randint(-4, 4)
            k = 14 * g
            px[x, y] = (int(186 + k + j), int(154 + k * 0.9 + j), int(106 + k * 0.7 + j), 255)
    for y in range(16):
        px[0, y] = (128, 100, 66, 255)
    for x in range(16):
        px[x, 0] = (140, 112, 74, 255)
    for y in (3, 8, 13):
        px[1, y] = (90, 84, 78, 255)
    return img


def situation_board():
    """A map board: a topographic sheet under acetate with grid lines and unit symbols."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(71)
    for y in range(16):
        for x in range(16):
            v = math.sin(x * 0.7 + y * 0.3) + math.cos(y * 0.6 - x * 0.2)
            c = (206, 204, 178) if v < 0.3 else (176, 196, 150) if v < 1.1 else (150, 176, 130)
            px[x, y] = tuple(min(255, ch + r.randint(-4, 4)) for ch in c) + (255,)
    for i in range(16):
        for k in (4, 10):
            px[i, k] = (140, 150, 170, 255)
            px[k, i] = (140, 150, 170, 255)
    for x, y in ((3, 2), (7, 7), (12, 12)):
        for dx in (0, 1):
            for dy in (0, 1):
                px[x + dx, y + dy] = (40, 80, 200, 255)
    for x, y in ((12, 3), (13, 6)):
        px[x, y] = px[x + 1, y] = px[x, y + 1] = px[x + 1, y + 1] = (200, 40, 40, 255)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (70, 62, 52, 255)
    return img


def command_top():
    img = situation_board()
    px = img.load()
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (60, 64, 44, 255)
    return img


def command_side():
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(72)
    for y in range(16):
        for x in range(16):
            j = r.randint(-4, 4)
            px[x, y] = (70 + j, 76 + j, 50 + j, 255)
    return img


def planner_icon():
    """Clipboard with a blueprint of the base."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(2, 16):
        for x in range(2, 14):
            px[x, y] = (110, 80, 50, 255)
    for y in range(3, 15):
        for x in range(3, 13):
            px[x, y] = (40, 90, 170, 255)
    for x in range(4, 12):
        px[x, 5] = px[x, 12] = (210, 230, 250, 255)
    for y in range(5, 13):
        px[4, y] = px[11, y] = (210, 230, 250, 255)
    for x in range(6, 10):
        px[x, 8] = (210, 230, 250, 255)
    px[7, 9] = px[8, 9] = (210, 230, 250, 255)
    for x in range(5, 11):
        px[x, 1] = (160, 160, 160, 255)
    for x in range(6, 10):
        px[x, 2] = (130, 130, 130, 255)
    return img


def bundle_icon():
    """Supply package for the airdrop: a white canopy, four lines, an olive crate with a strap."""
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px = img.load()
    canopy = [(5, 10, 1), (3, 12, 2), (2, 13, 3), (2, 13, 4)]
    for x0, x1, y in canopy:
        for x in range(x0, x1 + 1):
            px[x, y] = (238, 238, 232, 255) if y < 4 else (200, 200, 195, 255)
    for x in (4, 7, 8, 11):
        px[x, 4] = (170, 60, 50, 255)
    for y in range(5, 9):
        px[3 + (y - 5) // 2, y] = px[12 - (y - 5) // 2, y] = (120, 110, 90, 255)
    for y in range(9, 15):
        for x in range(4, 12):
            px[x, y] = (78, 90, 46, 255)
    for x in range(4, 12):
        px[x, 9] = (98, 112, 58, 255)
        px[x, 14] = (52, 60, 30, 255)
    for y in range(9, 15):
        px[7, y] = px[8, y] = (40, 40, 36, 255)
    px[7, 11] = px[8, 11] = (210, 180, 70, 255)
    return img


def terminal_front():
    """Workshop console: a dark bezel round a green screen with a tank outline, a keyboard ledge below."""
    img = Image.new('RGBA', (16, 16), (52, 58, 44, 255))
    px = img.load()
    for y in range(2, 10):
        for x in range(2, 14):
            px[x, y] = (18, 40, 22, 255)
    g = (90, 220, 110, 255)
    for x in range(4, 12):                    # hull
        px[x, 7] = g
    for x in (3, 12):
        px[x, 6] = g
    for x in range(6, 10):                    # turret and gun
        px[x, 5] = g
    for x in range(10, 13):
        px[x, 4] = g
    for x in range(4, 12, 2):                 # road wheels
        px[x, 8] = (60, 160, 80, 255)
    for x in range(2, 14):                    # keyboard
        px[x, 12] = (30, 30, 30, 255)
        px[x, 13] = (70, 70, 70, 255) if x % 2 else (40, 40, 40, 255)
    return img


def radio_front():
    """Field radio set: an olive case with a dial, a row of knobs, a small green display and a handset hook."""
    img = Image.new('RGBA', (16, 16), (70, 78, 52, 255))
    px = img.load()
    for x in range(16):
        px[x, 0] = px[x, 15] = (48, 54, 36, 255)
    for y in range(16):
        px[0, y] = px[15, y] = (48, 54, 36, 255)
    for y in range(3, 7):                     # display
        for x in range(2, 8):
            px[x, y] = (40, 120, 60, 255) if y in (4, 5) and x % 2 == 0 else (24, 70, 36, 255)
    for (cx, cy) in ((11, 5), ):              # tuning dial
        for y in range(cy - 2, cy + 3):
            for x in range(cx - 2, cx + 3):
                if (x - cx) ** 2 + (y - cy) ** 2 <= 5:
                    px[x, y] = (28, 28, 26, 255)
        px[cx, cy - 1] = (210, 200, 160, 255)
    for x in range(3, 14, 3):                 # knobs
        px[x, 10] = (24, 24, 22, 255)
        px[x, 11] = (60, 60, 56, 255)
    for x in range(2, 14):                    # speaker grille
        if x % 2:
            px[x, 13] = (36, 40, 28, 255)
    return img


def floodlight_tex(on):
    """Floodlight face: a grid of LED cells behind glass in a dark bezel; lit they glow white-yellow."""
    img = Image.new('RGBA', (16, 16), (48, 50, 52, 255))
    px = img.load()
    r = tex(140 + on)
    for y in range(2, 14):
        for x in range(2, 14):
            cell = (x - 2) % 3 != 2 and (y - 2) % 3 != 2
            if on:
                c = (255, 250, 215) if cell else (230, 222, 170)
            else:
                c = (150, 158, 162) if cell else (96, 100, 104)
            j = r.randint(-6, 6)
            px[x, y] = (min(255, c[0] + j), min(255, c[1] + j), min(255, c[2] + j), 255)
    return img


def generator_front(on):
    """Diesel generator set: an olive enclosure with louvres, a control panel with gauges and a running lamp."""
    img = Image.new('RGBA', (16, 16), (84, 92, 58, 255))
    px = img.load()
    r = tex(150)
    for y in range(16):
        for x in range(16):
            j = r.randint(-5, 5)
            px[x, y] = (84 + j, 92 + j, 58 + j, 255)
    for y in range(2, 14, 2):                       # louvres
        for x in range(1, 8):
            px[x, y] = (40, 44, 30, 255)
    for y in range(3, 11):                          # panel
        for x in range(9, 15):
            px[x, y] = (30, 32, 30, 255)
    for x, y in ((10, 5), (13, 5)):                 # gauges
        px[x, y] = (230, 230, 220, 255)
        px[x + 1, y] = (200, 60, 50, 255)
    px[11, 8] = (80, 255, 90, 255) if on else (40, 70, 40, 255)
    px[12, 8] = (80, 255, 90, 255) if on else (40, 70, 40, 255)
    for x in range(1, 15):                          # skid at the bottom
        px[x, 15] = (40, 40, 40, 255)
    return img


def fuel_pump_front():
    """Diesel pump: red housing, a lit display with the litres, a yellow DIESEL band, the nozzle holster."""
    img = Image.new('RGBA', (16, 16), (160, 30, 28, 255))
    px = img.load()
    r = tex(171)
    for y in range(16):
        for x in range(16):
            j = r.randint(-6, 6)
            px[x, y] = (160 + j, 30 + j // 2, 28 + j // 2, 255)
    for y in range(2, 6):                           # display
        for x in range(3, 13):
            px[x, y] = (20, 30, 24, 255)
    for x in range(4, 12, 2):
        px[x, 3] = (90, 240, 120, 255)
        px[x, 4] = (90, 240, 120, 255)
    for y in range(7, 9):                           # DIESEL band
        for x in range(2, 14):
            px[x, y] = (235, 190, 40, 255)
    for x in range(3, 13, 2):
        px[x, 8] = (40, 30, 10, 255)
    for y in range(10, 14):                         # holster with the nozzle
        for x in range(5, 11):
            px[x, y] = (40, 40, 40, 255)
    for y in range(10, 13):
        px[7, y] = (25, 25, 25, 255)
        px[8, y] = (25, 25, 25, 255)
    for x in range(16):                             # plinth
        px[x, 15] = (70, 70, 70, 255)
    return img


def range_target_face():
    """Ring target, 64 px: a white board with ten rings, the black aiming mark (rings 4 to 10) with white lines, a
    white ten in the middle."""
    n = 64
    img = Image.new('RGBA', (n, n), (236, 232, 220, 255))
    px = img.load()
    c = (n - 1) / 2.0
    for y in range(n):
        for x in range(n):
            d = math.hypot(x - c, y - c)
            ring = 10 - int(d / 3.2)                # 3.2 px per ring
            if d > 32:
                px[x, y] = (196, 170, 120, 255)     # the plywood round the paper
                continue
            black = ring >= 4
            edge = abs(d / 3.2 - round(d / 3.2)) < 0.17 and d > 1
            if black:
                px[x, y] = (236, 232, 220, 255) if edge else (24, 24, 24, 255)
            else:
                px[x, y] = (24, 24, 24, 255) if edge else (236, 232, 220, 255)
            if ring >= 10:
                px[x, y] = (236, 232, 220, 255) if d > 1.6 else (24, 24, 24, 255)
    return img


def pipe_tex():
    """Steel pipe: light grey, a darker seam, painted bands near the flanges."""
    img = Image.new('RGBA', (16, 16), (170, 172, 168, 255))
    px = img.load()
    r = tex(173)
    for y in range(16):
        for x in range(16):
            j = r.randint(-5, 5)
            shade = 182 - abs(x - 7) * 6
            px[x, y] = (shade + j, shade + 2 + j, shade - 2 + j, 255)
    for y in (0, 1, 14, 15):
        for x in range(16):
            px[x, y] = (110, 112, 110, 255)
    return img


def warning_light_tex(on, frame=0, frames=8):
    """Amber dome of a rotating warning light: dull when off; on, a bright band of the reflector sweeps round."""
    img = Image.new('RGBA', (16, 16), (150, 90, 20, 255))
    px = img.load()
    for y in range(16):
        for x in range(16):
            base = (170, 100, 20) if not on else (200, 120, 25)
            if on:
                d = (x - frame * 16 / frames) % 16
                glow = max(0.0, 1 - min(d, 16 - d) / 3.5)
                base = tuple(min(255, int(c + glow * (255 - c))) for c in (230, 140, 30))
            shade = -18 if y < 2 else 0
            px[x, y] = (max(0, base[0] + shade), max(0, base[1] + shade), max(0, base[2] + shade), 255)
    return img


def siren_front():
    """Horn of the motor siren: a dark grille of rings in a grey rim."""
    img = Image.new('RGBA', (16, 16), (120, 122, 120, 255))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 6.5:
                px[x, y] = (40, 40, 42, 255) if int(d) % 2 == 0 else (90, 92, 90, 255)
    return img


def speaker_front():
    """Mouth of a horn loudspeaker: olive rim, the bell shading darker to the driver in the middle."""
    img = Image.new('RGBA', (16, 16), (96, 104, 70, 255))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 7:
                v = int(60 + d * 9)
                px[x, y] = (v, v + 4, v - 8, 255)
            if d < 2:
                px[x, y] = (30, 30, 32, 255)
    return img


def gate_slot(drive):
    """Front of a sliding gate housing: olive steel with the dark slot the gate slides into, hazard stripes at the
    edge of the slot; the drive also has a warning lamp and a key switch."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(161 if drive else 162)
    for y in range(16):
        for x in range(16):
            j = r.randint(-5, 5)
            px[x, y] = (84 + j, 92 + j, 58 + j, 255)
    for y in range(16):
        for x in (6, 9):
            px[x, y] = (230, 190, 40, 255) if (y // 2) % 2 == 0 else (30, 30, 30, 255)
        for x in (7, 8):
            px[x, y] = (18, 18, 18, 255)
    if drive:
        for x in (1, 2, 3):
            for y in (2, 3, 4):
                px[x, y] = (40, 40, 40, 255)
        px[2, 3] = (255, 150, 30, 255)
        for x in (12, 13):
            for y in (9, 10, 11):
                px[x, y] = (70, 70, 72, 255)
        px[12, 10] = (180, 180, 180, 255)
    for x in range(16):
        px[x, 15] = (40, 40, 40, 255)
    return img


def boom_arm_tex():
    """The arm of a drop-arm barrier: red and white bands along it, half a block each."""
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    r = tex(171)
    for y in range(16):
        for x in range(16):
            c = (200, 30, 28) if x < 8 else (240, 238, 232)
            j = r.randint(-6, 6)
            px[x, y] = (max(0, min(255, c[0] + j)), max(0, min(255, c[1] + j)), max(0, min(255, c[2] + j)), 255)
    return img


def t_wall_tex():
    """Precast concrete: light grey with a fine grain, darker form-tie dots, rain streaks, a joint at the edges."""
    r = tex(91)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = 168 + r.randint(-7, 7)
            px[x, y] = (v, v - 2, v - 6, 255)
    for x in (3, 9, 13):                                # rain streaks
        for y in range(r.randint(0, 4), 16):
            c = px[x, y]
            px[x, y] = (c[0] - 12, c[1] - 12, c[2] - 10, 255)
    for (x, y) in ((4, 4), (11, 4), (4, 11), (11, 11)):  # form ties
        px[x, y] = (120, 118, 112, 255)
    for y in range(16):                                 # joint to the next panel
        px[0, y] = (130, 128, 122, 255)
        px[15, y] = (190, 188, 182, 255)
    return img


def block_cube(name, all_tex=None, side=None, top=None, render=None):
    if side:
        model = {'parent': 'minecraft:block/cube_column', 'textures': {'side': side, 'end': top}}
    else:
        model = {'parent': 'minecraft:block/cube_all', 'textures': {'all': all_tex}}
    if render:
        model['render_type'] = render
    gi.wjson(f'models/block/{name}.json', model)
    gi.wjson(f'blockstates/{name}.json', {'variants': {'': {'model': f'{MOD}:block/{name}'}}})
    gi.wjson(f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}'})


def slab_stairs(base, tex_name):
    t = f'{MOD}:block/{tex_name}'
    for kind, parent in (('slab', 'slab'), ('slab_top', 'slab_top')):
        gi.wjson(f'models/block/{base}_{kind}.json', {'parent': f'minecraft:block/{parent}',
                                                      'textures': {'bottom': t, 'top': t, 'side': t}})
    for kind in ('stairs', 'inner_stairs', 'outer_stairs'):
        gi.wjson(f'models/block/{base}_{kind}.json', {'parent': f'minecraft:block/{kind}',
                                                      'textures': {'bottom': t, 'top': t, 'side': t}})
    gi.wjson(f'blockstates/{base}_slab.json', {'variants': {
        'type=bottom': {'model': f'{MOD}:block/{base}_slab'},
        'type=top': {'model': f'{MOD}:block/{base}_slab_top'},
        'type=double': {'model': f'{MOD}:block/{base}'}}})
    gi.wjson(f'models/item/{base}_slab.json', {'parent': f'{MOD}:block/{base}_slab'})
    gi.wjson(f'models/item/{base}_stairs.json', {'parent': f'{MOD}:block/{base}_stairs'})
    v = {}
    rot = {'east': 0, 'south': 90, 'west': 180, 'north': 270}
    for facing, y in rot.items():
        for half in ('bottom', 'top'):
            for shape in ('straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right'):
                model = f'{MOD}:block/{base}_' + ('stairs' if shape == 'straight' else
                                                  'inner_stairs' if shape.startswith('inner') else 'outer_stairs')
                yy = y
                if shape in ('inner_left', 'outer_left'):
                    yy = (y + 270) % 360
                e = {'model': model}
                if half == 'top':
                    e['x'] = 180
                    if shape in ('inner_left', 'outer_left'):
                        yy = (yy + 90) % 360
                    elif shape in ('inner_right', 'outer_right'):
                        yy = (yy + 90) % 360
                if yy:
                    e['y'] = yy
                if half == 'top' or yy:
                    e['uvlock'] = True
                v[f'facing={facing},half={half},shape={shape}'] = e
    gi.wjson(f'blockstates/{base}_stairs.json', {'variants': v})


def pane_block(name, tex_name):
    t = f'{MOD}:block/{tex_name}'
    parts = ('post_ends', 'post', 'cap', 'cap_alt', 'side', 'side_alt')
    for part in parts:
        gi.wjson(f'models/block/{name}_{part}.json', {
            'parent': f'minecraft:block/iron_bars_{part}', 'render_type': 'minecraft:cutout_mipped',
            'textures': {'particle': t, 'bars': t, 'edge': t}})
    m = lambda part: f'{MOD}:block/{name}_{part}'
    gi.wjson(f'blockstates/{name}.json', {'multipart': [
        {'apply': {'model': m('post_ends')}},
        {'when': {'north': 'false', 'west': 'false', 'south': 'false', 'east': 'false'}, 'apply': {'model': m('post')}},
        {'when': {'north': 'true', 'west': 'false', 'south': 'false', 'east': 'false'}, 'apply': {'model': m('cap')}},
        {'when': {'north': 'false', 'west': 'false', 'south': 'false', 'east': 'true'}, 'apply': {'model': m('cap'), 'y': 90}},
        {'when': {'north': 'false', 'west': 'false', 'south': 'true', 'east': 'false'}, 'apply': {'model': m('cap_alt')}},
        {'when': {'north': 'false', 'west': 'true', 'south': 'false', 'east': 'false'}, 'apply': {'model': m('cap_alt'), 'y': 90}},
        {'when': {'north': 'true'}, 'apply': {'model': m('side')}},
        {'when': {'east': 'true'}, 'apply': {'model': m('side'), 'y': 90}},
        {'when': {'south': 'true'}, 'apply': {'model': m('side_alt')}},
        {'when': {'west': 'true'}, 'apply': {'model': m('side_alt'), 'y': 90}}]})
    gi.wjson(f'models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': t}})


# ------------------------------------------------------------------ missile silo: textures
def silo_lid_tex(edge=False):
    """Top of the silo door: heavy precast concrete in a steel frame, bolt heads along the seams; the meeting edge of
    the two halves carries yellow and black warning stripes."""
    r = tex(171 + edge)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = 128 + r.randint(-9, 9)
            px[x, y] = (v, v, v - 3, 255)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (70, 72, 70, 255)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px[x, y] = (54, 56, 56, 255)
        px[x + 1, y] = (150, 152, 150, 255)
    if edge:
        for y in range(16):
            for x in range(10, 16):
                px[x, y] = (226, 178, 30, 255) if ((x + y) // 3) % 2 == 0 else (30, 30, 28, 255)
    return img


def silo_lid_side():
    r = tex(173)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = 94 + r.randint(-6, 6)
            px[x, y] = (v, v + 2, v, 255)
    for x in range(16):
        px[x, 2] = (60, 62, 60, 255)
        px[x, 13] = (60, 62, 60, 255)
    for x in range(1, 16, 4):
        px[x, 7] = (46, 46, 44, 255)
    return img


def silo_pad_top():
    """Launch stand: a dark steel ring with the clamp blocks round the missile's foot and a yellow danger ring."""
    r = tex(175)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            v = 52 + r.randint(-5, 5)
            c = (v, v + 2, v + 2, 255)
            if 6.2 < d < 7.6:
                c = (214, 170, 30, 255) if (int(math.degrees(math.atan2(y - 7.5, x - 7.5)) // 30) % 2 == 0) else (28, 28, 26, 255)
            elif d < 3.2:
                c = (30, 30, 30, 255)
            elif abs(x - 7.5) < 1 or abs(y - 7.5) < 1:
                c = (88, 90, 90, 255)
            px[x, y] = c
    return img


def silo_pad_side():
    r = tex(176)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = 70 + r.randint(-6, 6)
            px[x, y] = (v, v + 2, v + 2, 255)
            if y < 3:
                px[x, y] = (214, 170, 30, 255) if ((x + y) // 2) % 2 == 0 else (28, 28, 26, 255)
    for y in (6, 11):
        for x in range(16):
            px[x, y] = (40, 40, 40, 255)
    return img


def silo_hatch_top():
    """Drive of the silo door, flush in the apron: a steel cover over the hydraulic motor, a vent grille, the rail."""
    r = tex(177)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            v = 82 + r.randint(-6, 6)
            px[x, y] = (v + 6, v + 12, v - 10, 255)
    for i in range(16):
        px[i, 0] = px[i, 15] = px[0, i] = px[15, i] = (40, 44, 34, 255)
    for y in range(4, 12, 2):
        for x in range(3, 13):
            px[x, y] = (30, 32, 28, 255)
    for x in range(3, 13):
        px[x, 13] = (214, 170, 30, 255) if x % 2 else (28, 28, 26, 255)
    return img


def console_front():
    """Launch console: a large map screen with the course line and the target cross, the status lamps, the key
    switch and the red launch button under its flip cover."""
    img = Image.new('RGBA', (16, 16), (52, 58, 44, 255))
    px = img.load()
    for y in range(1, 9):
        for x in range(1, 15):
            px[x, y] = (16, 34, 30, 255)
    for x, y in ((3, 7), (4, 6), (5, 6), (6, 5), (7, 5), (8, 4), (9, 4), (10, 3)):
        px[x, y] = (90, 220, 120, 255)
    for x, y in ((12, 2), (11, 3), (13, 3), (12, 4), (12, 3)):
        px[x, y] = (230, 60, 40, 255)
    for x in range(1, 15):
        px[x, 9] = (30, 30, 30, 255)
    px[2, 11], px[4, 11], px[6, 11] = (60, 200, 80, 255), (230, 180, 40, 255), (200, 40, 30, 255)
    px[9, 12], px[9, 11] = (180, 180, 180, 255), (120, 120, 120, 255)         # key switch
    for x in range(11, 15):
        for y in range(11, 15):
            px[x, y] = (190, 30, 24, 255)
    px[12, 12] = (240, 90, 80, 255)
    for x in range(1, 15):
        px[x, 15] = (40, 40, 40, 255)
    return img


def console_top():
    img = Image.new('RGBA', (16, 16), (60, 66, 52, 255))
    px = img.load()
    for x in range(2, 14, 3):
        for y in range(3, 13, 3):
            px[x, y] = (30, 30, 30, 255)
            px[x + 1, y] = (200, 40, 30, 255) if (x + y) % 2 else (60, 180, 80, 255)
    return img


def silo_blocks():
    """The missile silo's own blocks: the door (not drawn itself - the drive draws it, sliding), its drive in the
    apron, the launch stand at the foot of the shaft and the launch console."""
    gi.save_block_tex('silo_lid', silo_lid_tex())
    gi.save_block_tex('silo_lid_edge', silo_lid_tex(True))
    gi.save_block_tex('silo_lid_side', silo_lid_side())
    for name, top in (('silo_lid', 'silo_lid'), ('silo_lid_edge', 'silo_lid_edge')):
        gi.wjson(f'models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
            'top': f'{MOD}:block/{top}', 'bottom': f'{MOD}:block/silo_lid_side', 'side': f'{MOD}:block/silo_lid_side'}})
    gi.wjson('blockstates/silo_lid.json', {'variants': {
        'edge=false': {'model': f'{MOD}:block/silo_lid'}, 'edge=true': {'model': f'{MOD}:block/silo_lid_edge'}}})
    gi.save_block_tex('silo_pad_top', silo_pad_top())
    gi.save_block_tex('silo_pad_side', silo_pad_side())
    gi.wjson('models/block/silo_pad.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': f'{MOD}:block/silo_pad_top', 'bottom': f'{MOD}:block/silo_pad_side', 'side': f'{MOD}:block/silo_pad_side'}})
    gi.wjson('blockstates/silo_pad.json', {'variants': {
        f'facing={f}': {'model': f'{MOD}:block/silo_pad'} for f in ('north', 'east', 'south', 'west')}})
    gi.save_block_tex('silo_hatch_top', silo_hatch_top())
    gi.wjson('models/block/silo_hatch.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'top': f'{MOD}:block/silo_hatch_top', 'bottom': f'{MOD}:block/olive_metal', 'side': f'{MOD}:block/olive_metal'}})
    gi.wjson('blockstates/silo_hatch.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/silo_hatch', 'y': y} if y else {'model': f'{MOD}:block/silo_hatch'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.save_block_tex('launch_console_front', console_front())
    gi.save_block_tex('launch_console_top', console_top())
    gi.wjson('models/block/launch_console.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': f'{MOD}:block/launch_console_front', 'side': f'{MOD}:block/olive_metal',
        'top': f'{MOD}:block/launch_console_top'}})
    gi.wjson('blockstates/launch_console.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/launch_console', 'y': y} if y else {'model': f'{MOD}:block/launch_console'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/launch_console.json', {'parent': f'{MOD}:block/launch_console'})


def blocks():
    silo_blocks()
    gi.save_block_tex('chain_link_fence', chain_link())
    gi.save_block_tex('chain_link_fence_top', chain_link(True))
    pane_block('chain_link_fence', 'chain_link_fence')
    pane_block('chain_link_fence_top', 'chain_link_fence_top')
    gi.save_block_tex('hesco_barrier_side', hesco_side())
    gi.save_block_tex('hesco_barrier_top', hesco_top())
    block_cube('hesco_barrier', side=f'{MOD}:block/hesco_barrier_side', top=f'{MOD}:block/hesco_barrier_top')
    for name, base, seed in (('corrugated_metal', (150, 154, 156), 81), ('olive_metal', (88, 96, 62), 82)):
        gi.save_block_tex(name, corrugated(base, seed))
        block_cube(name, all_tex=f'{MOD}:block/{name}')
        slab_stairs(name, name)
    gi.save_block_tex('asphalt', asphalt())
    gi.save_block_tex('asphalt_line', asphalt(True))
    block_cube('asphalt', all_tex=f'{MOD}:block/asphalt')
    block_cube('asphalt_line', all_tex=f'{MOD}:block/asphalt_line')
    gi.save_block_tex('concrete_plate', concrete_plate())
    gi.save_block_tex('paving_stones', paving_stones())
    block_cube('concrete_plate', all_tex=f'{MOD}:block/concrete_plate')
    block_cube('paving_stones', all_tex=f'{MOD}:block/paving_stones')
    gi.save_block_tex('plywood', plywood())
    block_cube('plywood', all_tex=f'{MOD}:block/plywood')
    # situation board: a thin plate on the wall, facing out
    gi.save_block_tex('situation_board', situation_board())
    sb = f'{MOD}:block/situation_board'
    gi.wjson('models/block/situation_board.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': sb, 'map': sb, 'back': f'{MOD}:block/plywood'},
        'elements': [{'from': [0, 0, 15], 'to': [16, 16, 16], 'faces': {
            'north': {'texture': '#map'}, 'south': {'texture': '#back'}, 'east': {'texture': '#back', 'uv': [0, 0, 1, 16]},
            'west': {'texture': '#back', 'uv': [15, 0, 16, 16]}, 'up': {'texture': '#back', 'uv': [0, 15, 16, 16]},
            'down': {'texture': '#back', 'uv': [0, 0, 16, 1]}}}]})
    gi.wjson('blockstates/situation_board.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/situation_board', 'y': y} if y else {'model': f'{MOD}:block/situation_board'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/situation_board.json', {'parent': f'{MOD}:block/situation_board'})
    # the situation table (Lagetisch): the command block of the base
    gi.save_block_tex('fob_command_top', command_top())
    gi.save_block_tex('fob_command_side', command_side())
    top, side = f'{MOD}:block/fob_command_top', f'{MOD}:block/fob_command_side'
    legs = [{'from': [x, 0, z], 'to': [x + 2, 12, z + 2], 'faces': {d: {'texture': '#side'} for d in
             ('north', 'south', 'east', 'west', 'down')}} for x in (1, 13) for z in (1, 13)]
    gi.wjson('models/block/fob_command.json', {
        'parent': 'minecraft:block/block', 'textures': {'particle': side, 'top': top, 'side': side},
        'elements': [{'from': [0, 12, 0], 'to': [16, 15, 16], 'faces': {
            'up': {'texture': '#top'}, 'down': {'texture': '#side'}, 'north': {'texture': '#side'},
            'south': {'texture': '#side'}, 'east': {'texture': '#side'}, 'west': {'texture': '#side'}}},
            {'from': [2, 15, 3], 'to': [5, 16, 5], 'faces': {d: {'texture': '#side'} for d in
                                                             ('up', 'north', 'south', 'east', 'west')}}] + legs})
    gi.wjson('blockstates/fob_command.json', {'variants': {'': {'model': f'{MOD}:block/fob_command'}}})
    gi.wjson('models/item/fob_command.json', {'parent': f'{MOD}:block/fob_command'})
    # T-wall: a thin precast panel (the thin side is FACING), the base block adds the foot of the "T"
    gi.save_block_tex('t_wall', t_wall_tex())
    tw = f'{MOD}:block/t_wall'
    panel = {'from': [0, 0, 5], 'to': [16, 16, 11], 'faces': {
        'north': {'texture': '#t'}, 'south': {'texture': '#t'}, 'east': {'texture': '#t', 'uv': [5, 0, 11, 16]},
        'west': {'texture': '#t', 'uv': [5, 0, 11, 16]}, 'up': {'texture': '#t', 'uv': [0, 5, 16, 11]},
        'down': {'texture': '#t', 'uv': [0, 5, 16, 11]}}}
    foot = {'from': [0, 0, 1], 'to': [16, 4, 15], 'faces': {
        'north': {'texture': '#t', 'uv': [0, 12, 16, 16]}, 'south': {'texture': '#t', 'uv': [0, 12, 16, 16]},
        'east': {'texture': '#t', 'uv': [1, 12, 15, 16]}, 'west': {'texture': '#t', 'uv': [1, 12, 15, 16]},
        'up': {'texture': '#t', 'uv': [0, 1, 16, 15]}, 'down': {'texture': '#t', 'uv': [0, 1, 16, 15]}}}
    for name, els in (('t_wall', [panel]), ('t_wall_base', [panel, foot])):
        gi.wjson(f'models/block/{name}.json', {'parent': 'minecraft:block/block',
                                               'textures': {'particle': tw, 't': tw}, 'elements': els})
        gi.wjson(f'blockstates/{name}.json', {'variants': {
            f'facing={f}': ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
            for f, y in (('north', 0), ('east', 90), ('south', 0), ('west', 90))}})
        gi.wjson(f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}'})
    # chain-link gate leaf: a steel tube frame round a mesh panel; open = swung through 90 degrees
    cl, fr = f'{MOD}:block/chain_link_fence', 'minecraft:block/iron_block'
    box = lambda a, b, t: {'from': a, 'to': b, 'faces': {d: {'texture': t} for d in
                                                         ('north', 'south', 'east', 'west', 'up', 'down')}}
    gi.wjson('models/block/chain_link_gate.json', {
        'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
        'textures': {'particle': fr, 'mesh': cl, 'frame': fr},
        'elements': [box([0, 0, 7], [1, 16, 9], '#frame'), box([15, 0, 7], [16, 16, 9], '#frame'),
                     box([1, 0, 7], [15, 1, 9], '#frame'), box([1, 15, 7], [15, 16, 9], '#frame'),
                     box([1, 7, 7.5], [15, 8, 8.5], '#frame'),
                     {'from': [1, 1, 8], 'to': [15, 15, 8], 'faces': {
                         'north': {'texture': '#mesh', 'uv': [1, 1, 15, 15]},
                         'south': {'texture': '#mesh', 'uv': [1, 1, 15, 15]}}}]})
    v = {}
    for f, y in (('north', 0), ('south', 0), ('east', 90), ('west', 90)):
        for op in ('false', 'true'):
            for iw in ('false', 'true'):
                yy = (y + (90 if op == 'true' else 0)) % 360
                e = {'model': f'{MOD}:block/chain_link_gate'}
                if yy:
                    e['y'] = yy
                v[f'facing={f},in_wall={iw},open={op}'] = e
    gi.wjson('blockstates/chain_link_gate.json', {'variants': v})
    gi.wjson('models/item/chain_link_gate.json', {'parent': f'{MOD}:block/chain_link_gate'})
    # sliding gate: the drive and the housings stacked on it (the slot faces the way the gate runs out); the gate
    # itself is drawn panel by panel from the model of the leaf (a mesh panel in a tube frame, the leading panel
    # with its upright and reflectors), which faces north here: the panel along z, the leading edge at z = 0
    for name, drive in (('sliding_gate', True), ('gate_housing', False)):
        gi.save_block_tex(name + '_front', gate_slot(drive))
        gi.wjson(f'models/block/{name}.json', {'parent': 'minecraft:block/orientable', 'textures': {
            'front': f'{MOD}:block/{name}_front', 'side': f'{MOD}:block/olive_metal', 'top': f'{MOD}:block/olive_metal'}})
        rot = (('north', 0), ('east', 90), ('south', 180), ('west', 270))
        if drive:
            vv = {f'facing={f},open={o},powered={pw}': ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'})
                  for f, y in rot for o in ('false', 'true') for pw in ('false', 'true')}
        else:
            vv = {f'facing={f}': ({'model': f'{MOD}:block/{name}', 'y': y} if y else {'model': f'{MOD}:block/{name}'}) for f, y in rot}
        gi.wjson(f'blockstates/{name}.json', {'variants': vv})
        gi.wjson(f'models/item/{name}.json', {'parent': f'{MOD}:block/{name}'})
    mesh = {'from': [8, 1.5, 0], 'to': [8, 14.5, 16], 'faces': {
        'east': {'texture': '#mesh', 'uv': [0, 1.5, 16, 14.5]}, 'west': {'texture': '#mesh', 'uv': [0, 1.5, 16, 14.5]}}}
    leaf = [box([7, 0, 0], [9, 1.5, 16], '#frame'), box([7, 14.5, 0], [9, 16, 16], '#frame'),
            box([7.4, 7.4, 0], [8.6, 8.6, 16], '#frame'), box([7.4, 1.5, 7.4], [8.6, 14.5, 8.6], '#frame'), mesh]
    end = leaf + [box([6.5, 0, 0], [9.5, 16, 2], '#frame'), box([6.4, 9, 0.5], [9.6, 11, 1.5], '#red')]
    for name, els in (('gate_leaf', leaf), ('gate_leaf_end', end)):
        gi.wjson(f'models/block/{name}.json', {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
                                               'textures': {'particle': fr, 'mesh': cl, 'frame': fr, 'red': 'minecraft:block/red_concrete'},
                                               'elements': els})
    gi.wjson('blockstates/gate_leaf.json', {'variants': {
        f'end={e},facing={f}': ({'model': f'{MOD}:block/gate_leaf' + ('_end' if e == 'true' else ''), 'y': y} if y else
                                {'model': f'{MOD}:block/gate_leaf' + ('_end' if e == 'true' else '')})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for e in ('false', 'true')}})
    # drop arm: one segment of the striped arm along x (the post's renderer turns it and draws it out)
    gi.save_block_tex('boom_arm', boom_arm_tex())
    gi.wjson('models/block/boom_arm.json', {'parent': 'minecraft:block/block',
                                           'textures': {'particle': f'{MOD}:block/boom_arm', 'a': f'{MOD}:block/boom_arm'},
                                           'elements': [box([0, 6.5, 6.5], [16, 9.5, 9.5], '#a')]})
    gi.wjson('blockstates/boom_arm.json', {'variants': {f'facing={f}': {'model': f'{MOD}:block/boom_arm'}
                                                        for f in ('north', 'east', 'south', 'west')}})
    # drop-arm barrier post: red and white diagonal stripes on steel
    gi.save_block_tex('boom_barrier', boom_barrier_tex())
    gi.wjson('models/block/boom_barrier.json', {'parent': 'minecraft:block/cube_all',
                                               'textures': {'all': f'{MOD}:block/boom_barrier'}})
    gi.wjson('blockstates/boom_barrier.json', {'variants': {
        f'facing={f},open={o}': {'model': f'{MOD}:block/boom_barrier'}
        for f in ('north', 'east', 'south', 'west') for o in ('false', 'true')}})
    gi.wjson('models/item/boom_barrier.json', {'parent': f'{MOD}:block/boom_barrier'})
    # floodlight: a lamp head on a bracket that sits on top of a mast; lit or dark
    box6 = lambda a, b, t, front=None: {'from': a, 'to': b, 'faces': {d: {'texture': front if (front and d == 'north') else t}
                                                                    for d in ('north', 'south', 'east', 'west', 'up', 'down')}}
    for on in (False, True):
        name = 'floodlight_on' if on else 'floodlight'
        gi.save_block_tex(name, floodlight_tex(on))
        gi.wjson(f'models/block/{name}.json', {
            'parent': 'minecraft:block/block',
            'textures': {'particle': 'minecraft:block/iron_block', 'h': 'minecraft:block/gray_concrete',
                         'f': f'{MOD}:block/{name}', 'm': 'minecraft:block/iron_block'},
            'elements': [box6([7, 0, 7], [9, 4, 9], '#m'),                       # stem
                         box6([2, 4, 6], [14, 6, 10], '#m'),                      # bracket
                         box6([1, 6, 3], [15, 15, 11], '#h', '#f'),               # head, the lamp face to the front
                         box6([0, 14, 2], [16, 16, 12], '#h')]})                  # visor
    gi.wjson('blockstates/floodlight.json', {'variants': {
        f'facing={f},lit={l}': ({'model': f'{MOD}:block/floodlight' + ('_on' if l == 'true' else ''), 'y': y} if y else
                                {'model': f'{MOD}:block/floodlight' + ('_on' if l == 'true' else '')})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for l in ('false', 'true')}})
    gi.wjson('models/item/floodlight.json', {'parent': f'{MOD}:block/floodlight_on'})
    # diesel generator set: front panel with gauges, olive sides; the running lamp shows when it runs
    for on in (False, True):
        name = 'generator_on' if on else 'generator'
        gi.save_block_tex(name + '_front', generator_front(on))
        gi.wjson(f'models/block/{name}.json', {'parent': 'minecraft:block/orientable', 'textures': {
            'front': f'{MOD}:block/{name}_front', 'side': f'{MOD}:block/olive_metal', 'top': f'{MOD}:block/olive_metal'}})
    gi.wjson('blockstates/generator.json', {'variants': {
        f'facing={f},lit={l}': ({'model': f'{MOD}:block/generator' + ('_on' if l == 'true' else ''), 'y': y} if y else
                                {'model': f'{MOD}:block/generator' + ('_on' if l == 'true' else '')})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for l in ('false', 'true')}})
    gi.wjson('models/item/generator.json', {'parent': f'{MOD}:block/generator_on'})
    # diesel pump of the tank farm: a red column on a plinth with the hose
    gi.save_block_tex('fuel_pump_front', fuel_pump_front())
    gi.wjson('models/block/fuel_pump.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': f'{MOD}:block/fuel_pump_front', 'f': f'{MOD}:block/fuel_pump_front',
                     'r': 'minecraft:block/red_concrete', 'g': 'minecraft:block/gray_concrete',
                     'b': 'minecraft:block/black_concrete'},
        'elements': [box6([2, 0, 2], [14, 2, 14], '#g'),                                  # plinth
                     box6([4, 2, 4], [12, 15, 12], '#r', '#f'),                           # column, the display front
                     box6([3, 15, 3], [13, 16, 13], '#g'),                                # cap
                     box6([12, 4, 7], [13, 12, 9], '#b'),                                 # hose down the side
                     box6([12, 3, 6], [14, 4, 10], '#b')]})
    gi.wjson('blockstates/fuel_pump.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/fuel_pump', 'y': y} if y else {'model': f'{MOD}:block/fuel_pump'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/fuel_pump.json', {'parent': f'{MOD}:block/fuel_pump'})
    # ring target: the board, faces front and back, plywood edges
    gi.save_block_tex('range_target', range_target_face())
    gi.wjson('models/block/range_target.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': f'{MOD}:block/range_target', 't': f'{MOD}:block/range_target',
                     'w': f'{MOD}:block/plywood'},
        'elements': [{'from': [0, 0, 7], 'to': [16, 16, 9], 'faces': {
            'north': {'texture': '#t'}, 'south': {'texture': '#t'},
            'east': {'texture': '#w', 'uv': [0, 0, 2, 16]}, 'west': {'texture': '#w', 'uv': [0, 0, 2, 16]},
            'up': {'texture': '#w', 'uv': [0, 0, 16, 2]}, 'down': {'texture': '#w', 'uv': [0, 0, 16, 2]}}}]})
    gi.wjson('blockstates/range_target.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/range_target', 'y': y} if y else {'model': f'{MOD}:block/range_target'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/range_target.json', {'parent': f'{MOD}:block/range_target'})
    # steel pipe along its axis, flanges at both ends
    gi.save_block_tex('pipe', pipe_tex())
    gi.wjson('models/block/pipe.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': f'{MOD}:block/pipe', 'p': f'{MOD}:block/pipe', 'e': 'minecraft:block/iron_block'},
        'elements': [box6([5, 0, 5], [11, 16, 11], '#p'),
                     box6([4, 0, 4], [12, 1, 12], '#e'), box6([4, 15, 4], [12, 16, 12], '#e')]})
    gi.wjson('blockstates/pipe.json', {'variants': {
        'axis=y': {'model': f'{MOD}:block/pipe'}, 'axis=z': {'model': f'{MOD}:block/pipe', 'x': 90},
        'axis=x': {'model': f'{MOD}:block/pipe', 'x': 90, 'y': 90}}})
    gi.wjson('models/item/pipe.json', {'parent': f'{MOD}:block/pipe'})
    # rotating warning light on the gate posts: a grey base, the amber dome; the beam sweeps round while lit
    gi.save_block_tex('warning_light', warning_light_tex(False))
    strip = Image.new('RGBA', (16, 16 * 8))
    for k in range(8):
        strip.paste(warning_light_tex(True, k), (0, 16 * k))
    gi.save_block_tex('warning_light_on', strip)
    with open(os.path.join(gi.RES, 'textures', 'block', 'warning_light_on.png.mcmeta'), 'w') as f:
        json.dump({'animation': {'frametime': 2}}, f)
    for on in (False, True):
        name = 'warning_light' + ('_on' if on else '')
        gi.wjson(f'models/block/{name}.json', {
            'parent': 'minecraft:block/block',
            'textures': {'particle': f'{MOD}:block/{name}', 'd': f'{MOD}:block/{name}', 'b': 'minecraft:block/gray_concrete'},
            'elements': [box6([4, 0, 4], [12, 2, 12], '#b'), box6([5, 2, 5], [11, 8, 11], '#d'),
                         box6([6, 8, 6], [10, 9, 10], '#d')]})
    gi.wjson('blockstates/warning_light.json', {'variants': {
        'lit=false': {'model': f'{MOD}:block/warning_light'}, 'lit=true': {'model': f'{MOD}:block/warning_light_on'}}})
    gi.wjson('models/item/warning_light.json', {'parent': f'{MOD}:block/warning_light_on'})
    # motor siren: a drum on a bracket, the horn to the front
    gi.save_block_tex('siren_front', siren_front())
    gi.wjson('models/block/siren.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'minecraft:block/iron_block', 'f': f'{MOD}:block/siren_front',
                     'm': 'minecraft:block/light_gray_concrete', 'b': 'minecraft:block/gray_concrete'},
        'elements': [box6([6, 0, 6], [10, 3, 10], '#b'), box6([3, 3, 3], [13, 11, 13], '#m', '#f'),
                     box6([4, 11, 4], [12, 12, 12], '#b')]})
    gi.wjson('blockstates/siren.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/siren', 'y': y} if y else {'model': f'{MOD}:block/siren'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/siren.json', {'parent': f'{MOD}:block/siren'})
    # loudspeaker: a horn on a bracket, the mouth to the front (on and off look the same)
    gi.save_block_tex('loudspeaker_front', speaker_front())
    gi.wjson('models/block/loudspeaker.json', {
        'parent': 'minecraft:block/block',
        'textures': {'particle': 'minecraft:block/green_concrete', 'f': f'{MOD}:block/loudspeaker_front',
                     'm': 'minecraft:block/green_concrete', 'b': 'minecraft:block/gray_concrete'},
        'elements': [box6([7, 0, 7], [9, 16, 9], '#b'), box6([6, 6, 9], [10, 10, 13], '#m'),
                     box6([5, 5, 5], [11, 11, 9], '#m'), box6([3, 3, 2], [13, 13, 5], '#m', '#f')]})
    gi.wjson('blockstates/loudspeaker.json', {'variants': {
        f'facing={f},on={o}': ({'model': f'{MOD}:block/loudspeaker', 'y': y} if y else {'model': f'{MOD}:block/loudspeaker'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for o in ('false', 'true')}})
    gi.wjson('models/item/loudspeaker.json', {'parent': f'{MOD}:block/loudspeaker'})
    # vehicle terminal: an olive console with a screen on the front
    gi.save_block_tex('outpost_radio_front', radio_front())
    gi.wjson('models/block/outpost_radio.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': f'{MOD}:block/outpost_radio_front', 'side': f'{MOD}:block/olive_metal', 'top': f'{MOD}:block/olive_metal'}})
    gi.wjson('blockstates/outpost_radio.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/outpost_radio', 'y': y} if y else {'model': f'{MOD}:block/outpost_radio'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/outpost_radio.json', {'parent': f'{MOD}:block/outpost_radio'})
    gi.save_block_tex('vehicle_terminal_front', terminal_front())
    gi.wjson('models/block/vehicle_terminal.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': f'{MOD}:block/vehicle_terminal_front', 'side': f'{MOD}:block/olive_metal',
        'top': f'{MOD}:block/olive_metal'}})
    gi.wjson('blockstates/vehicle_terminal.json', {'variants': {
        f'facing={f}': ({'model': f'{MOD}:block/vehicle_terminal', 'y': y} if y else {'model': f'{MOD}:block/vehicle_terminal'})
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    gi.wjson('models/item/vehicle_terminal.json', {'parent': f'{MOD}:block/vehicle_terminal'})
    # the planner
    gi.save_tex('fob_planner', planner_icon())
    gi.wjson('models/item/fob_planner.json', {'parent': 'minecraft:item/generated',
                                              'textures': {'layer0': f'{MOD}:item/fob_planner'}})
    # the outpost planner: the same clipboard with a green sheet and a small square post on it
    img = planner_icon()
    px = img.load()
    for y in range(3, 15):
        for x in range(3, 13):
            px[x, y] = (60, 110, 55, 255)
    for x in range(5, 11):
        px[x, 6] = px[x, 11] = (225, 235, 210, 255)
    for y in range(6, 12):
        px[5, y] = px[10, y] = (225, 235, 210, 255)
    px[7, 8] = px[8, 8] = px[7, 9] = px[8, 9] = (225, 235, 210, 255)
    gi.save_tex('outpost_planner', img)
    gi.wjson('models/item/outpost_planner.json', {'parent': 'minecraft:item/generated',
                                                  'textures': {'layer0': f'{MOD}:item/outpost_planner'}})
    # the airdrop package: an olive crate under a white canopy on its lines
    gi.save_tex('supply_bundle', bundle_icon())
    gi.wjson('models/item/supply_bundle.json', {'parent': 'minecraft:item/generated',
                                                'textures': {'layer0': f'{MOD}:item/supply_bundle'}})


# buildings offered on the situation table: what they need first and what they cost (built at once when paid)
def helipad_marking(p, x0, z0, x1, z1):
    """A landing pad: a concrete square with a white touchdown ring and a white H, flush lights at the corners and
    half way along the edges."""
    cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
    r = (x1 - x0) / 2
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            d = ((x - cx) ** 2 + (z - cz) ** 2) ** 0.5
            edge = x in (x0, x1) or z in (z0, z1)
            blk = CONC_D if edge else CONC
            if r - 2.2 <= d <= r - 1.2:
                blk = 'yellow_concrete'
            p.set(x, -1, z, blk)
    # the H: two uprights and the bar, 5 x 7
    ix, iz = int(cx), int(cz)
    for dz in range(-3, 4):
        p.set(ix - 2, -1, iz + dz, 'white_concrete')
        p.set(ix + 2, -1, iz + dz, 'white_concrete')
    for dx in (-1, 0, 1):
        p.set(ix + dx, -1, iz, 'white_concrete')
    for x, z in ((x0, z0), (x1, z0), (x0, z1), (x1, z1), (ix, z0), (ix, z1), (x0, iz), (x1, iz)):
        p.set(x, -1, z, 'sea_lantern')


def windsock(p, x, z, out=(-1, 0), h=5):
    """A pole with an orange and white sock hanging out from the top."""
    for y in range(0, h):
        p.set(x, y, z, 'iron_bars')
    p.set(x, 0, z, 'polished_andesite')
    for i, blk in enumerate(('orange_wool', 'white_wool', 'orange_wool')):
        p.set(x + out[0] * (i + 1), h - 1 - (1 if i == 2 else 0), z + out[1] * (i + 1), blk)


def helipads(level=1):
    """Hubschrauberlandeplätze: two pads with markings and flush lights, a concrete operations hut with the
    vehicle terminal for the helicopters, a windsock, a fuel point with drums and a fire point."""
    p = Piece('helipads_%d' % level, 21)
    X0, Z0, X1, Z1 = PLOTS['helipads']
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            walk = x == X0 + 4 or z == 55
            p.set(x, -1, z, PAVE if walk else 'grass_block')
            for y in range(0, 6):
                p.set(x, y, z, 'air')
    for (a, b, c, d) in HELIPADS:
        helipad_marking(p, a, b, c, d)
    # operations hut between the pads and the road, door towards the pads
    hx0, hz0, hx1, hz1 = X0, 51, X0 + 3, 59
    concrete_building(p, hx0, hz0, hx1, hz1, 3, [(hx0, 1, z) for z in (53, 57)] + [(hx1, 1, 53), (hx1, 1, 57)],
                      [(hx0 + 1, 55), (hx0 + 2, 55)])
    steel_door(p, hx1, 55, 'east')
    p.set(hx0 + 1, 0, 55, M('vehicle_terminal'), {'facing': 'east'})
    p.set(hx0 + 1, 0, 53, 'spruce_stairs', {'facing': 'east'})
    p.set(hx0 + 2, 0, hz0 + 1, 'barrel', {'facing': 'up'})
    p.set(hx0 + 1, 0, hz1 - 1, 'chest', {'facing': 'east'})
    sign_wall(p, hx1 + 1, 2, 54, 'east', ['FLUGBETRIEB', 'Hubschrauber', '', 'Terminal innen'])
    antenna_mast(p, hx0 + 1, hz0 - 2, 6)
    windsock(p, X0 + 1, Z0 + 2, (0, 1))
    # fuel point and fire point along the far side
    for z in range(Z0 + 2, Z0 + 9, 2):
        p.set(X1 - 1, 0, z, OLIVE)
        p.set(X1 - 1, 1, z, 'iron_trapdoor', {'facing': 'north', 'half': 'bottom'})
    p.set(X1 - 1, 0, Z1 - 3, 'red_concrete')
    p.set(X1 - 1, 1, Z1 - 3, 'cauldron')
    sign_wall(p, X1 - 2, 1, Z0 + 2, 'west', ['TREIBSTOFF', 'JP-8'])
    # lights on posts at the plot corners
    for x, z in ((X0, Z0), (X0, Z1), (X1, Z0), (X1, Z1)):
        for y in range(0, 4):
            p.set(x, y, z, 'iron_bars')
        p.set(x, 4, z, 'lantern')
    return p


def helipads_service():
    """Wartungsstand at the helipads (level 2): in the strip east of the pads (between the fuel point, the fire point
    and the corner lights of level 1), beside each pad a tool container with a work bench, doors towards the pad, and a
    scaffold work stand to get at the rotor head; at the second pad a yellow ground power unit and a floodlight. The
    pads then repair the helicopters standing on them as well."""
    p = Piece('helipads_2', 22)
    X0, Z0, X1, Z1 = PLOTS['helipads']

    def container(z0, z1, doors):
        for z in range(z0, z1 + 1):
            for x in (X1 - 2, X1 - 1, X1):
                p.set(x, -1, z, PAVE)
                for y in range(0, 3):
                    p.set(x, y, z, OLIVE)
        for z in range(z0 + 1, z1):
            for x in (X1 - 1,):
                for y in (0, 1):
                    p.set(x, y, z, 'air')
        for k, z in enumerate(doors):
            for y in (0, 1):
                p.set(X1 - 2, y, z, 'iron_door', {'facing': 'west', 'half': 'lower' if y == 0 else 'upper',
                                                   'hinge': 'left' if k == 0 else 'right'})
        p.set(X1 - 1, 0, z0 + 1, 'smithing_table')
        p.set(X1 - 1, 0, z1 - 1, 'anvil', {'facing': 'north'})
        p.set(X1 - 1, 3, (z0 + z1) // 2, 'lantern')

    def scaffold(z):
        for y in range(0, 3):
            p.set(X1 - 2, y, z, 'scaffolding', {'bottom': 'false', 'distance': '0', 'waterlogged': 'false'})

    # first pad (the fuel point takes the strip's northern half)
    container(50, 53, (51, 52))
    scaffold(49)
    # second pad (the fire point near its far end)
    container(57, 60, (58, 59))
    scaffold(62)
    scaffold(63)
    p.set(X1 - 1, 0, 64, 'yellow_concrete')
    p.set(X1 - 1, 1, 64, 'lever', {'face': 'floor', 'facing': 'west', 'powered': 'false'})
    p.set(X1, 0, 64, 'yellow_concrete')
    p.set(X1, 1, 64, 'iron_trapdoor', {'facing': 'west', 'half': 'bottom'})
    for y in range(0, 5):
        p.set(X1, y, 62, 'iron_bars')
    p.set(X1, 5, 62, 'sea_lantern')
    return p


def hangar(p, x0, z0, x1, z1, number):
    """Hardened aircraft shelter: a concrete arch over x0..x1 (open at the front, z1, towards the apron), a closed
    back wall with a personnel door and an exhaust vent, lights along the crown, a yellow lead-in line."""
    cx = (x0 + x1) / 2
    R, Ri = (x1 - x0 + 1) / 2 + 0.5, (x1 - x0 + 1) / 2 - 0.5
    for x in range(x0, x1 + 1):
        dx = abs(x + 0.5 - (cx + 0.5))
        yo = int((R * R - dx * dx) ** 0.5) if dx < R else 0
        yi = int((Ri * Ri - dx * dx) ** 0.5) if dx < Ri else -1
        for z in range(z0, z1 + 1):
            for y in range(0, yo + 1):
                shell = y >= max(yi, 0) or yi < 0
                back = z == z0
                if shell or back:
                    p.set(x, y, z, CONC_D if (z in (z0, z1) and shell) or y == 0 and shell else CONC)
                else:
                    p.set(x, y, z, 'air')
            # floor
            p.set(x, -1, z, FLOOR if yi >= 0 else CONC_D)
    # apron in front of the door, lead-in line, lights at the crown
    mid = int(cx)
    for z in range(z0 + 2, z1 + 1):
        p.set(mid, -1, z, 'yellow_concrete')
    for z in range(z0 + 2, z1, 4):
        p.set(mid, int(Ri), z, 'sea_lantern')
    # back wall: steel door, vent, workbench, tool chests, a fire extinguisher (red block)
    steel_door(p, mid + 3, z0, 'north')
    for x in (mid - 3, mid - 2):
        for y in (3, 4):
            p.set(x, y, z0, 'iron_bars')
    p.set(x0 + 2, 0, z0 + 1, 'smithing_table')
    p.set(x0 + 3, 0, z0 + 1, 'chest', {'facing': 'south'})
    p.set(x1 - 2, 0, z0 + 1, 'barrel', {'facing': 'up'})
    p.set(x1 - 2, 0, z0 + 2, 'barrel', {'facing': 'up'})
    p.set(x0 + 2, 0, z0 + 3, 'red_concrete')
    sign_wall(p, mid, int(Ri) + 1, z1 + 1, 'south', ['HANGAR %d' % number])   # on the arch over the opening


def control_tower(p, x0, z0, x1, z1):
    """Control tower: a concrete shaft with the vehicle terminal for the aircraft at the bottom, a ladder up to
    the glazed cab with consoles on top, an antenna and a beacon on the roof."""
    H = 9
    concrete_building(p, x0, z0, x1, z1, H, [(x0, 1, z) for z in range(z0 + 2, z1 - 1, 2)] +
                      [(x, 5, z) for x in (x0, x1) for z in range(z0 + 2, z1 - 1, 3)], [(x0 + 2, z0 + 2)])
    steel_door(p, x0, (z0 + z1) // 2, 'west')
    p.set(x0 + 1, 0, (z0 + z1) // 2 + 2, M('vehicle_terminal'), {'facing': 'east'})
    sign_wall(p, x0 - 1, 2, (z0 + z1) // 2 + 1, 'west', ['TOWER', 'Flugbetrieb', '', 'Terminal innen'])
    # ladder up the inside of the back wall, a hatch into the cab
    lx, lz = x1 - 1, z0 + 1
    for y in range(0, H + 1):
        p.set(lx, y, lz, 'ladder', {'facing': 'west'})
    # cab: glass all round between concrete corner posts, consoles, a roof with antenna and beacon
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            corner = x in (x0, x1) and z in (z0, z1)
            for y in range(H + 1, H + 4):
                p.set(x, y, z, (CONC if corner else 'glass_pane') if edge else 'air')
            p.set(x, H + 4, z, ROOF)
            if edge:
                p.set(x, H + 5, z, COPING, {'type': 'bottom'})
    p.set(lx, H, lz, 'iron_trapdoor', {'facing': 'south', 'half': 'top', 'open': 'true'})
    for x in range(x0 + 1, x1):
        if x != lx:
            p.set(x, H + 1, z1 - 1, 'smooth_stone_slab', {'type': 'top'})
    p.set(x0 + 2, H + 1, z0 + 2, 'spruce_stairs', {'facing': 'south'})
    p.set(x0 + 4, H + 1, z0 + 2, 'spruce_stairs', {'facing': 'south'})
    p.set(x0 + 3, H + 3, (z0 + z1) // 2, 'lantern', {'hanging': 'true'})
    for y in range(H + 5, H + 9):
        p.set(x1 - 1, y, z1 - 1, 'iron_bars')
    p.set(x1 - 1, H + 9, z1 - 1, 'lightning_rod', {'facing': 'up'})
    p.set(x0 + 1, H + 5, z0 + 1, 'sea_lantern')                # beacon


MIRROR_Z = AIRFIELD_PLAN['runway'][1] + AIRFIELD_PLAN['runway'][3]      # z -> MIRROR_Z - z: the far side of the runway
FLIP = {'north': 'south', 'south': 'north'}


def mirrored(src, dst):
    """Copies every block of src into dst mirrored across the runway's centre line (north and south swap)."""
    for (x, y, z), (name, props) in src.blocks.items():
        pr = dict(props)
        if pr.get('facing') in FLIP:
            pr['facing'] = FLIP[pr['facing']]
        if 'hinge' in pr:
            pr['hinge'] = 'right' if pr['hinge'] == 'left' else 'left'
        dst.set(x, y, MIRROR_Z - z, name, pr, src.nbt.get((x, y, z)))


def flight_line(p, first_hangar=1):
    """One side of the runway: the taxiway with its links to both runway ends, the apron lane, the two stands for
    the big aircraft and the four shelters."""
    a = AIRFIELD_PLAN
    rx0, rz0, rx1, rz1 = a['runway']
    tx0, tz0, tx1, tz1 = a['taxiway']
    for x in range(tx0, tx1 + 1):
        for z in range(tz0, tz1 + 1):
            p.set(x, -1, z, ASPHALT)
        p.set(x, -1, (tz0 + tz1) // 2, 'yellow_concrete')
    for xa_ in (rx0, rx1 - 6):
        for x in range(xa_, xa_ + 7):
            for z in range(tz1 + 1, rz0):
                p.set(x, -1, z, ASPHALT)
        for z in range(tz1 + 1, rz0):
            p.set(xa_ + 3, -1, z, 'yellow_concrete')
    for x in range(tx0, tx1 + 1, 6):
        p.set(x, -1, tz1, 'light_blue_concrete')
    ax0, az0, ax1, az1 = a['apron']
    for x in range(ax0, ax1 + 1):
        for z in range(az0, az1 + 1):
            p.set(x, -1, z, CONC)
    for (sx0, sz0, sx1, sz1) in a['stands']:
        for x in range(sx0, sx1 + 1):
            for z in range(sz0, sz1 + 1):
                edge = x in (sx0, sx1) or z == sz0
                p.set(x, -1, z, 'yellow_concrete' if edge else CONC)
        mid = (sx0 + sx1) // 2
        for z in range(sz0 + 2, sz1 + 1):
            p.set(mid, -1, z, 'yellow_concrete')
        for x in range(mid - 3, mid + 4):
            p.set(x, -1, sz0 + 3, 'white_concrete')          # stop bar for the nose wheel
    for i, (x0, z0, x1, z1) in enumerate(a['hangars']):
        hangar(p, x0, z0, x1, z1, first_hangar + i)


def airfield(level=1):
    """Flugfeld: runway, taxiway, apron lane and two stands for the big aircraft, four concrete shelters, the
    control tower, the road from the back gate, a fence of its own joined to the camp, guard towers at the far
    corners, edge lights. Level 2 mirrors the flight line onto the far side of the runway (four more shelters,
    two more stands, a second taxiway) and moves the back fence out behind it."""
    p = Piece('airfield_%d' % level, 31)
    a = AIRFIELD_PLAN
    fx0, fz0, fx1, fz1 = a['fence']
    if level >= 2:
        fz1 = MIRROR_Z - fz0
        # the old back fence and its two towers come down
        old = a['fence'][3]
        for x in range(fx0, fx1 + 1):
            for y in range(0, 3):
                p.set(x, y, old, 'air')
        for tx in (fx0, fx1 - 6):
            for x in range(tx, tx + 7):
                for z in range(old - 6, old + 1):
                    for y in range(0, 10):
                        p.set(x, y, z, 'air')
    # road from the back gate of the camp down to the apron
    for z in range(CORE[3], a['apron'][1]):
        for x in range(GATE_X - 3, GATE_X + 4):
            p.set(x, -1, z, ASPHALT)
        for x in (GATE_X - 4, GATE_X + 4):
            p.set(x, -1, z, PAVE)
    # runway: asphalt, threshold bars at both ends, a dashed centre line, edge lights
    rx0, rz0, rx1, rz1 = a['runway']
    zc = (rz0 + rz1) // 2
    for x in range(rx0, rx1 + 1):
        for z in range(rz0, rz1 + 1):
            p.set(x, -1, z, ASPHALT)
    for x0 in (rx0 + 2, rx1 - 7):
        for z in range(rz0 + 1, rz1, 2):
            for x in range(x0, x0 + 6):
                p.set(x, -1, z, 'white_concrete')
    for x in range(rx0 + 12, rx1 - 12, 8):
        for k in range(4):
            p.set(x + k, -1, zc, 'white_concrete')
    for x in range(rx0, rx1 + 1, 8):
        p.set(x, -1, rz0, 'sea_lantern')
        p.set(x, -1, rz1, 'sea_lantern')
    for z in range(rz0, rz1 + 1, 2):
        p.set(rx0, -1, z, 'lime_concrete')
        p.set(rx1, -1, z, 'red_concrete')
    flight_line(p)
    if level >= 2:
        far = Piece('far_side')
        flight_line(far, len(a['hangars']) + 1)
        mirrored(far, p)
    control_tower(p, *a['tower'])
    windsock(p, a['tower'][2] + 2, a['tower'][1], (1, 0), 7)
    # the fence: chain-link with barbed wire round the airfield, open to the camp at the road; short links join it
    # to the camp's wire either side so the strip between the two is closed too
    def fence_at(x, z):
        p.set(x, 0, z, CHAIN)
        p.set(x, 1, z, CHAIN)
        p.set(x, 2, z, CHAIN_TOP)
    for x in range(fx0, fx1 + 1):
        if abs(x - GATE_X) > 4:
            fence_at(x, fz0)
        fence_at(x, fz1)
    for z in range(fz0, fz1 + 1):
        fence_at(fx0, z)
        fence_at(fx1, z)
    for z in range(FENCE['z1'] + 1, fz0):
        fence_at(FENCE['x0'] - 4, z)
        fence_at(FENCE['x1'] + 4, z)
    for x in (GATE_X - 5, GATE_X + 5):
        for y in range(0, 3):
            p.set(x, y, fz0, 'smooth_stone')
        p.set(x, 3, fz0, 'lantern')
    guard_tower(p, fx0 + 1, fz1 - 5, 'north')
    guard_tower(p, fx1 - 5, fz1 - 5, 'north')
    # the rest of the field inside the fence: a level grass strip, as round a real runway
    for x in range(fx0 + 1, fx1):
        for z in range(fz0 + 1, fz1):
            if (x, -1, z) not in p.blocks:
                p.set(x, -1, z, 'grass_block')
    sign_wall(p, GATE_X - 5, 1, fz0 - 1, 'north', ['FLUGFELD', '', 'Rollverkehr', 'hat Vorrang'])
    return p

def vehicle_park(level=1):
    """Fahrzeugpark: an annex west of the camp beside the motor pool with a fence and wire of its own. A row of
    twelve stalls under a carport roof of olive corrugated metal, an asphalt lane in front of them, the dispatch hut
    (Fahrbereitschaft) with a vehicle terminal, a fuel point, lamps; a double gate in the camp's west fence where the
    cross road comes out. The wire between the camp and the annex is taken up."""
    p = Piece('vehicle_park_%d' % level, 41)
    xa, za, zb = FENCE['x0'], FENCE['z0'], FENCE['z1']
    # the camp's west wire between the two fences comes up
    for x in (xa - 3, xa - 2):
        for z in range(za - 1, zb + 2):
            p.set(x, 0, z, 'air')
    # ground: grass, cleared
    for x in range(3, xa):
        for z in range(za + 1, zb):
            p.set(x, -1, z, 'grass_block')
            for y in range(0, 7):
                p.set(x, y, z, 'air')
    # stalls on concrete plates, yellow lines between them, the lane in asphalt with a dashed edge
    sx0, sx1 = PARK_STALLS[0][0], PARK_STALLS[0][2]
    for x in range(sx0, sx1 + 1):
        for z in range(PARK_STALLS[0][1] - 1, PARK_STALLS[-1][3] + 2):
            p.set(x, -1, z, PLATE)
    for (x0, z0, x1, z1) in PARK_STALLS:
        for x in range(x0, x1 + 1):
            p.set(x, -1, z0 - 1, 'yellow_concrete')
            p.set(x, -1, z1 + 1, 'yellow_concrete')
    lx0, lx1 = PARK_LANE
    for x in range(lx0, lx1 + 1):
        for z in range(za + 1, zb):
            p.set(x, -1, z, ASPHALT)
    for z in range(za + 2, zb - 1, 3):
        p.set(lx0, -1, z, M('asphalt_line'))
    for z in range(za + 1, zb):
        p.set(lx1 + 1, -1, z, PAVE)
    # carport: posts on the stall lines front and back, a roof deck of olive corrugated metal at y = 5
    rz0, rz1 = PARK_STALLS[0][1] - 1, PARK_STALLS[-1][3] + 1
    for (x0, z0, x1, z1) in PARK_STALLS + [(sx0, PARK_STALLS[-1][3] + 2, sx1, 0)]:
        for x in (sx0, sx1):
            for y in range(0, 5):
                p.set(x, y, z0 - 1, 'iron_bars')
    for x in range(sx0 - 1, sx1 + 2):
        for z in range(rz0, rz1 + 1):
            p.set(x, 5, z, OLIVE_SLAB, {'type': 'bottom'})
    for z in range(rz0, rz1 + 1):                          # closed at the back: a wall of the same metal
        for y in range(0, 6):
            p.set(sx0 - 1, y, z, OLIVE)
    for z in range(rz0 + 3, rz1, 6):
        p.set(sx0 + 6, 5, z, 'sea_lantern')
    for i, (x0, z0, x1, z1) in enumerate(PARK_STALLS):
        sign_wall(p, sx0, 3, (z0 + z1) // 2, 'east', ['', 'PLATZ %d' % (i + 1)])
    # the gate in the camp fence and the way through to the cross road
    g0, g1 = PARK_GATE
    for x in range(lx1 + 1, xa + 6):
        for z in range(g0 - 1, g1 + 2):
            p.set(x, -1, z, PAVE if z in (g0 - 1, g1 + 1) else PLATE)
            if x != xa:
                for y in range(0, 3):
                    p.set(x, y, z, 'air')
    # the gate in the camp fence: a sliding gate out of the south post, standing open
    sliding_gate(p, xa, g1 + 1, 'north', 'true', posts=(g0 - 1,), along='z')
    for z in range(g0, g1 + 1):
        for y in (0, 1, 2):
            p.set(xa, y, z, 'air')
    sign_wall(p, xa - 1, 2, g0 - 1, 'west', ['FAHRZEUGPARK', '', 'Schritt fahren'])
    # dispatch hut (Fahrbereitschaft) across the lane from the first stalls, the terminal inside
    hx0, hz0, hx1, hz1 = lx1 + 2, 9, xa - 1, 15
    concrete_building(p, hx0, hz0, hx1, hz1, 3, [(hx0, 1, 10), (hx0, 1, 14), (hx1, 1, 12)], [(hx0 + 1, 12)])
    steel_door(p, hx0, 12, 'west')
    p.set(hx0 + 1, 0, 11, M('vehicle_terminal'), {'facing': 'west'})
    p.set(hx0 + 2, 0, 14, 'chest', {'facing': 'west'})
    p.set(hx0 + 2, 0, 10, 'barrel', {'facing': 'up'})
    sign_wall(p, hx0 - 1, 2, 10, 'west', ['FAHRBEREITSCHAFT', '', 'Terminal innen'])
    # fuel point: drums along the east side at the back
    for z in range(58, 70, 2):
        p.set(xa - 3, 0, z, OLIVE)
        p.set(xa - 3, 1, z, 'iron_trapdoor', {'facing': 'west', 'half': 'bottom'})
    p.set(xa - 3, 0, 72, 'red_concrete')
    p.set(xa - 3, 1, 72, 'cauldron')
    sign_wall(p, xa - 4, 0, 58, 'west', ['TREIBSTOFF', 'Diesel'])
    # lamps along the lane
    for z in (22, 46, 60, 74):
        for y in range(0, 5):
            p.set(lx1 + 1, y, z, 'iron_bars')
        p.set(lx1 + 1, 5, z, 'lantern')
    # the annex's own perimeter: fence round the west, front and back, wire outside it
    def fence_at(x, z):
        p.set(x, 0, z, CHAIN)
        p.set(x, 1, z, CHAIN)
        p.set(x, 2, z, CHAIN_TOP)
    for z in range(za, CORE[3] + 1):                        # on to where the airfield fence will start
        fence_at(2, z)
    for x in range(2, xa):
        fence_at(x, za)
        fence_at(x, zb)
    for z in range(za - 3, CORE[3] + 2):
        p.set(0, 0, z, WIRE)
    for x in range(0, xa - 3):
        for z in (za - 3, za - 2, zb + 2, zb + 3):
            if x > 2 or z < za:
                p.set(x, 0, z, WIRE)
    return p


def depot(level=1):
    """Nachschublager: a concrete warehouse with the door to the cross road, racks of barrels and chests, pallets of
    supply crates; a fuel point beside the main road with two diesel tanks and pumps under a canopy; two shipping
    containers in the yard."""
    p = Piece('depot_%d' % level, 51)
    X0, Z0, X1, Z1 = PLOTS['depot']
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            p.set(x, -1, z, PLATE)
            for y in range(0, 8):
                p.set(x, y, z, 'air')
    # warehouse
    wx0, wz0, wx1, wz1 = X0 + 2, Z0 + 2, X0 + 16, Z0 + 14
    concrete_building(p, wx0, wz0, wx1, wz1, 6, [(x, 4, z) for x in (wx0 + 3, wx0 + 7, wx0 + 11) for z in (wz1,)]
                      + [(wx0, 4, z) for z in (wz0 + 4, wz0 + 8)] + [(wx1, 4, z) for z in (wz0 + 4, wz0 + 8)],
                      [(x, z) for x in (wx0 + 4, wx1 - 4) for z in (wz0 + 4, wz1 - 4)])
    door = range(wx0 + 5, wx0 + 10)
    for x in door:
        for y in range(0, 4):
            p.set(x, y, wz0, 'air')
        p.set(x, 4, wz0, OLIVE)
    for x in (door[0] - 1, door[-1] + 1):
        for y in range(0, 4):
            p.set(x, y, wz0, 'yellow_concrete' if y % 2 == 0 else 'black_concrete')
    for x in door:
        p.set(x, -1, wz0, PLATE)
    # racks along the side walls, pallets of crates in the middle
    for z in range(wz0 + 2, wz1 - 1):
        p.set(wx0 + 1, 0, z, 'barrel', {'facing': 'east'})
        p.set(wx0 + 1, 1, z, 'barrel', {'facing': 'east'})
        p.set(wx0 + 1, 2, z, 'spruce_slab', {'type': 'bottom'})
        p.set(wx1 - 1, 0, z, 'chest' if z % 2 == 0 else 'barrel', {'facing': 'west', 'type': 'single'} if z % 2 == 0 else {'facing': 'west'})
        p.set(wx1 - 1, 1, z, 'barrel', {'facing': 'west'})
    for x in range(wx0 + 5, wx0 + 10, 2):
        for z in range(wz0 + 6, wz1 - 2, 3):
            p.set(x, 0, z, M('supply_crate'))
            if (x + z) % 2 == 0:
                p.set(x, 1, z, M('supply_crate'))
    sign_wall(p, wx0 + 4, 3, wz0 - 1, 'north', ['NACHSCHUB', 'LAGER'])
    # fuel point by the main road: two diesel tanks, pumps under a canopy, a lane marked out
    tx0 = X1 - 2
    for (za, zb) in ((Z0 + 3, Z0 + 10), (Z0 + 13, Z0 + 20)):
        for z in range(za, zb + 1):
            for x in range(tx0, tx0 + 3):
                for y in range(0, 3):
                    corner = x in (tx0, tx0 + 2) and y in (0, 2)
                    p.set(x, y, z, 'air' if corner and z not in (za, zb) else (CONC if z in (za, zb) else OLIVE))
            p.set(tx0 + 1, -1, z, 'smooth_stone')
        p.set(tx0 + 1, 3, za + 2, 'iron_bars')
        sign_wall(p, tx0 - 1, 1, (za + zb) // 2, 'west', ['DIESEL', '', 'brennbar'], 'red')
    cx0, cz0, cx1, cz1 = X1 - 7, Z0 + 22, X1 - 2, Z1 - 1
    for x in range(cx0 - 1, cx1 + 1):
        for z in range(cz0, cz1 + 1):
            p.set(x, 5, z, OLIVE_SLAB, {'type': 'bottom'})
    for x, z in ((cx0 - 1, cz0), (cx1, cz0), (cx0 - 1, cz1), (cx1, cz1)):
        for y in range(0, 5):
            p.set(x, y, z, 'iron_bars')
    for z in (cz0 + 2, cz0 + 5):
        p.set(cx1 - 1, 0, z, M('refinery'), {'facing': 'west', 'level': '0', 'lit': 'false'})
        p.set(cx1 - 1, 0, z + 1, 'smooth_stone_slab', {'type': 'bottom'})
    for z in range(cz0, cz1 + 1):
        p.set(cx0 - 2, -1, z, 'yellow_concrete')
    p.set(cx1, 0, cz0 + 4, 'red_concrete')
    p.set(cx1, 1, cz0 + 4, 'cauldron')
    sign_wall(p, cx0 - 1, 3, cz0 - 1, 'north', ['TANKSTELLE', 'Diesel'])
    p.set(cx1 - 1, 0, cz0 + 1, M('fuel_pump'), {'facing': 'west'})            # jerry cans from the tank farm
    # shipping containers in the yard
    for (z0, col) in ((Z0 + 18, 'green_terracotta'), (Z0 + 23, 'brown_terracotta')):
        for x in range(X0 + 2, X0 + 10):
            for z in range(z0, z0 + 3):
                for y in range(0, 3):
                    p.set(x, y, z, 'iron_block' if x == X0 + 9 else col)
    # lamps
    for x, z in ((X0, Z1), (X1 - 8, Z0), (X0, Z0 + 16)):
        for y in range(0, 5):
            p.set(x, y, z, 'iron_bars')
        p.set(x, 5, z, 'lantern')
    return p


def ammo(level=1):
    """Munitionslager: a ring of HESCO baskets round the plot open to the vehicle lot, two flat concrete bunkers with
    ammunition crates inside, kept apart by a blast wall of T-walls, a rearming pad in front, warning signs and a
    fire point. Everything on concrete plates - nothing of earth."""
    p = Piece('ammo_%d' % level, 61)
    X0, Z0, X1, Z1 = PLOTS['ammo']
    gate = range(X0 + 9, X0 + 13)
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            p.set(x, -1, z, PLATE)
            for y in range(0, 7):
                p.set(x, y, z, 'air')
    # the drive in: the asphalt of the vehicle lot runs on through the gap up to the rearming pad
    for x in gate:
        for z in range(Z0 - 1, Z0 + 8):
            p.set(x, -1, z, ASPHALT)
    # the HESCO ring, two baskets high, the gap of the gate towards the lot
    hesco_ring(p, X0, Z0, X1, Z1, gaps=(lambda x, z: x in gate and z == Z0,), h=2)
    # bunkers: flat concrete with a double roof deck, steel doors to the pad
    bunkers = [(X0 + 3, X0 + 9), (X0 + 12, X0 + 18)]
    bz0, bz1 = Z0 + 10, Z1 - 3
    for bx0, bx1 in bunkers:
        top = concrete_building(p, bx0, bz0, bx1, bz1, 4, [], [((bx0 + bx1) // 2, (bz0 + bz1) // 2)])
        # a second deck of concrete on the roof against what falls on it
        for x in range(bx0 + 1, bx1):
            for z in range(bz0 + 1, bz1):
                p.set(x, top + 1, z, CONC_D)
        dx = (bx0 + bx1) // 2
        steel_door(p, dx, bz0, 'north')
        # a hazard band over the door
        for x in range(dx - 1, dx + 2):
            p.set(x, 3, bz0, 'yellow_concrete')
        for z in range(bz0 + 2, bz1, 2):
            p.set(bx0 + 1, 0, z, M('ammo_crate'), {'facing': 'east'})
            p.set(bx1 - 1, 0, z, M('ammo_crate'), {'facing': 'west'})
        p.set(bx0 + 1, 0, bz1 - 1, M('supply_crate'))
        sign_wall(p, dx + 1, 2, bz0 - 1, 'north', ['MUNITION', '', 'Rauchen', 'verboten'], 'red')
    # the blast wall between the bunkers (a fire in one does not reach the other), and behind them
    for x in (bunkers[0][1] + 1, bunkers[1][0] - 1):
        t_wall_row(p, x, bz0 - 1, x, bz1 + 1, h=4)
    t_wall_row(p, bunkers[0][0], bz1 + 2, bunkers[1][1], bz1 + 2, h=3)
    # rearming pad, marked
    for x in range(X0 + 3, X1 - 2):
        p.set(x, -1, Z0 + 8, 'yellow_concrete')
    sign_wall(p, gate[0] - 1, 1, Z0 + 2, 'east', ['AUFMUNITIO-', 'NIEREN', 'hier halten'])
    p.set(X1 - 3, 0, Z0 + 3, 'red_concrete')
    p.set(X1 - 3, 1, Z0 + 3, 'cauldron')
    for x, z in ((X0 + 2, Z0 + 2), (X1 - 2, Z0 + 2)):
        for y in range(0, 4):
            p.set(x, y, z, 'iron_bars')
        p.set(x, 4, z, 'lantern')
    return p


def medical(level=1):
    """Sanitätsstation: a concrete aid station with a red cross on the roof, a ward of beds, a treatment corner,
    doors to the main road and towards the helipads (MEDEVAC) with paved paths."""
    p = Piece('medical_%d' % level, 71)
    X0, Z0, X1, Z1 = PLOTS['medical']
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            p.set(x, -1, z, 'grass_block')
            for y in range(0, 7):
                p.set(x, y, z, 'air')
    hx0, hz0, hx1, hz1 = X0 + 2, Z0 + 1, X1 - 4, Z1 - 1
    mz = (hz0 + hz1) // 2
    top = concrete_building(p, hx0, hz0, hx1, hz1, 4, [(x, 1, z) for x in range(hx0 + 3, hx1 - 2, 3) for z in (hz0, hz1)],
                            [(x, mz) for x in range(hx0 + 3, hx1, 4)])
    steel_door(p, hx0, mz, 'west')
    steel_door(p, hx1, mz, 'east')
    # red cross on a white field on the roof
    cx = (hx0 + hx1) // 2
    for x in range(cx - 4, cx + 5):
        for z in range(hz0, hz1 + 1):
            p.set(x, top, z, 'white_concrete')
    for k in range(-3, 4):
        if hz0 < mz + k < hz1 + 1:
            p.set(cx, top, mz + k, 'red_concrete')
            p.set(cx + 1, top, mz + k, 'red_concrete')
        p.set(cx + k, top, mz, 'red_concrete')
        p.set(cx + k, top, mz + 1, 'red_concrete')
    # the ward: beds along both long walls
    for x in range(hx0 + 2, hx1 - 5, 2):
        p.set(x, 0, hz0 + 1, 'white_bed', {'facing': 'north', 'part': 'head'})
        p.set(x, 0, hz0 + 2, 'white_bed', {'facing': 'north', 'part': 'foot'})
        p.set(x, 0, hz1 - 1, 'white_bed', {'facing': 'south', 'part': 'head'})
        p.set(x, 0, hz1 - 2, 'white_bed', {'facing': 'south', 'part': 'foot'})
    # treatment corner: counter, cabinets, a brewing stand, water
    for z in range(hz0 + 1, hz1):
        if z in (mz, mz + 1):
            continue
        p.set(hx1 - 2, 0, z, 'white_concrete')
    p.set(hx1 - 2, 1, hz0 + 1, 'brewing_stand')
    p.set(hx1 - 1, 0, hz0 + 1, 'chest', {'facing': 'west', 'type': 'single'})
    p.set(hx1 - 1, 0, hz1 - 1, 'cauldron')
    p.set(hx1 - 1, 0, hz1 - 2, 'barrel', {'facing': 'up'})
    # paths: to the main road and over to the helipads
    for x in range(X0 - 2, hx0):
        for z in (mz, mz + 1):
            p.set(x, -1, z, PAVE)
    for x in range(hx1 + 1, X1 + 5):
        for z in (mz, mz + 1):
            p.set(x, -1, z, PAVE)
    sign_wall(p, hx0 - 1, 2, mz - 1, 'west', ['SANITÄT', '', 'MEDEVAC'], 'red')
    p.set(hx0 - 1, 2, mz + 2, 'white_wall_banner', {'facing': 'west'})
    return p


def retrofit(level=1):
    """Nachrüstung for a base founded with an older version: the roads re-laid in concrete plates and paving, the
    working drop arm at the gate post (the old arm of end rods comes away), the main gate's leaves."""
    p = Piece('retrofit_%d' % level, 81)
    for (x, y, z), b in core_ground().blocks.items():
        if y == -1:
            p.blocks[(x, y, z)] = b
    za = FENCE['z0']
    zb = za + 7
    for x in range(GATE_X - 4, GATE_X + 4):
        p.set(x, 1, zb, 'air')
    for (x, y, z), b in core_ecp().blocks.items():
        if (x == GATE_X + 4 and z == zb) or b[0] == M('boom_barrier'):
            p.blocks[(x, y, z)] = b
    for (x, y, z), b in core_perimeter().blocks.items():
        if b[0] == M('chain_link_gate') and z == za:
            p.blocks[(x, y, z)] = b
    return p


def retrofit2(level=2):
    """Nachrüstung 2 for a base founded with an older version: sliding gates in place of the chain-link gates at the
    front and the back, the drop arm that swings (the old arm of end rods comes away)."""
    p = Piece('retrofit_%d' % level, 82)
    za, zb = FENCE['z0'], FENCE['z1']
    for z, open_ in ((za, 'true'), (zb, 'false')):
        for x in range(GATE_X - 5, GATE_X + 6):
            for y in (0, 1):
                p.set(x, y, z, 'air')
        sliding_gate(p, GATE_X + 6, z, 'west', open_)
    bz = ECP_BOOTH[1] + 1
    for x in range(GATE_X - 4, GATE_X + 4):
        p.set(x, 1, bz, 'air')
    for y in range(2, 10):
        p.set(GATE_X + 4, y, bz, 'air')
    for (x, y, z), b in core_ecp().blocks.items():
        if b[0] == M('boom_barrier'):
            p.blocks[(x, y, z)] = b
    p.set(GATE_X - 4, 0, bz, 'stone_brick_wall')
    return p


def retrofit3(part=''):
    """Nachrüstung 3 for a base founded with an older version, in parts that apply only where their building stands:
    the rotating lights on the gates and the siren on the command post; the asphalt drive into the ammunition store;
    the diesel pumps at the fuel point and in the generator yard; the light on the gate of the vehicle park."""
    p = Piece('retrofit_3' + ('_' + part if part else ''), 83)
    if part == '':
        for z in (FENCE['z0'], FENCE['z1']):
            p.set(GATE_X + 6, 3, z, M('warning_light'), {'lit': 'false'})
        for (x, y, z), b in hq().blocks.items():
            if b[0] == M('siren'):
                p.blocks[(x, y, z)] = b
    elif part == 'ammo':
        src = ammo()
        X0, Z0 = PLOTS['ammo'][:2]
        for x in range(X0 + 9, X0 + 13):
            for z in range(Z0 - 1, Z0 + 8):
                p.blocks[(x, -1, z)] = src.blocks[(x, -1, z)]
    elif part in ('depot', 'power'):
        for k, b in (depot() if part == 'depot' else power()).blocks.items():
            if b[0] == M('fuel_pump'):
                p.blocks[k] = b
    elif part == 'park':
        p.set(FENCE['x0'], 3, PARK_GATE[1] + 1, M('warning_light'), {'lit': 'false'})
    return p


POWER_YARD = (104, 74, 117, 77)         # generator yard behind the aid station, between the back track and the fence
GENERATORS = [(106, 0, 75), (109, 0, 75)]
# floodlight masts (plan x, z, the way the lamp points, the stage whose ground they stand on); put up at run time
# (FobLights) once the power supply stands - and for later stages as soon as those are built
MASTS = [(90, 12, 'east', 'found'), (100, 14, 'west', 'found'),            # inside the main gate
         (89, 39, 'east', 'found'), (101, 39, 'west', 'found'),            # the crossroads
         (37, 39, 'east', 'found'), (126, 39, 'west', 'found'),            # the ends of the cross road, the vehicle lot
         (88, 75, 'east', 'found'), (102, 75, 'west', 'found'),            # the back gate
         (111, 77, 'north', 'power_1'),                                    # the generator yard
         (25, 20, 'west', 'vehicle_park_1'), (25, 40, 'west', 'vehicle_park_1'), (25, 66, 'west', 'vehicle_park_1'),
         (151, 47, 'west', 'helipads_1'), (151, 63, 'west', 'helipads_1'),
         (62, 103, 'south', 'airfield_1'), (84, 103, 'south', 'airfield_1'), (106, 103, 'south', 'airfield_1'),
         (128, 103, 'south', 'airfield_1')]
MASTS += [(x, MIRROR_Z - z, 'north', 'airfield_2') for (x, z, f, st) in MASTS if st == 'airfield_1']
MASTS += [(174, 39, 'east', 'refinery_1'), (217, 48, 'south', 'refinery_1'), (166, 32, 'north', 'range_1'),
          (186, 56, 'west', 'factory_1')]


def power(level=1):
    """Stromversorgung: a fenced generator yard behind the aid station - two diesel generator sets with their
    exhausts, a fuel tank, a warning sign. The floodlight masts round the base are put up with it (FobLights)."""
    p = Piece('power_%d' % level, 91)
    x0, z0, x1, z1 = POWER_YARD
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            p.set(x, -1, z, PLATE)
            for y in range(0, 4):
                p.set(x, y, z, 'air')
    for z in range(z0, z1 + 1):
        for x in (x0 - 1, x1 + 1):
            p.set(x, 0, z, CHAIN)
            p.set(x, 1, z, CHAIN)
    for (x, y, z) in GENERATORS:
        p.set(x, 0, z, M('generator'), {'facing': 'north', 'lit': 'false'})
        p.set(x + 1, 0, z, M('olive_metal'))
        p.set(x, 0, z + 1, M('olive_metal'))
        p.set(x + 1, 0, z + 1, M('olive_metal'))
        p.set(x + 1, 1, z + 1, 'iron_bars')                 # exhaust stack
        p.set(x + 1, 2, z + 1, 'iron_bars')
        p.set(x, 1, z, M('olive_metal_slab'))
        p.set(x + 1, 1, z, M('olive_metal_slab'))
        p.set(x, 1, z + 1, M('olive_metal_slab'))
    for x in range(113, 116):                                  # fuel tank on its saddle
        for z in (75, 76):
            p.set(x, 0, z, 'polished_andesite')
            p.set(x, 1, z, M('olive_metal'))
    p.set(x0, 0, z0, 'spruce_sign', {'rotation': '8'}, sign_nbt(['STROM', 'Aggregate', '', 'Lebensgefahr!'], 'red'))
    p.set(116, 0, 77, M('fuel_pump'), {'facing': 'north'})                    # diesel in and out of the tank farm
    return p

# ------------------------------------------------------------------ east annex: shooting range and refinery
EAST_GATE = (33, 37)                   # the cross road runs out through the camp's east fence here
# battle stations on alarm (FobAlarm), after the guard posts: inside the fighting positions on the sides and at the back,
# a line behind the main gate either side of the chicane
STATIONS = [[FENCE['x0'] + 2, 0, z] for z in (22, 60)] + [[FENCE['x1'] - 2, 0, z] for z in (22, 60)] + \
           [[x, 0, FENCE['z1'] - 2] for x in (60, 130)] + \
           [[GATE_X + dx, 0, FENCE['z0'] + 10] for dx in (-9, -6, 9, 12)]
EAST_FENCE_X = 283
RANGE_LINE = 167                       # x where the shooters stand (at the benches); targets at this + distance
RANGE_LANES = [(10, 10), (14, 25), (18, 50), (22, 75), (26, 100)]     # (z of the lane, distance)
RANGE_BERM = 274
RACK_Z = (44, 46)                      # the refinery's main pipe rack along x
LOADING = (175, 39, 187, 47)           # the loading rack: vehicles fill up here
FEEDS = [(164, 0, 51), (166, 0, 51), (168, 0, 51)]
FLARE = (268, 74)
FLARE_H = 28
TANKS = [(227, 56), (243, 56), (227, 70), (243, 70)]
TANK_R, TANK_H = 5.4, 9
FACTORY = (162, 54, 186, 77)           # the ammunition factory, west of the road through the refinery
FACTORY_FEEDS = [(165, 0, 62), (165, 0, 65), (165, 0, 68)]
FACTORY_STACK = (166, 15, 59)


def east_common(p):
    """What the range and the refinery share (laid by whichever comes first): the camp's east wire taken up, a gate in
    the camp's east fence where the cross road comes out, the road on into the annex, the annex's own fence and wire."""
    xb, za, zb = FENCE['x1'], FENCE['z0'], FENCE['z1']
    for x in (xb + 2, xb + 3):
        for z in range(za - 1, zb + 2):
            p.set(x, 0, z, 'air')
    g0, g1 = EAST_GATE
    for x in range(156, 213):
        for z in range(g0 - 1, g1 + 2):
            p.set(x, -1, z, PAVE if z in (g0 - 1, g1 + 1) else PLATE)
            if x != xb:
                for y in range(0, 4):
                    p.set(x, y, z, 'air')
    sliding_gate(p, xb, g1 + 1, 'north', 'true', posts=(g0 - 1,), along='z')
    for z in range(g0, g1 + 1):
        for y in (0, 1, 2):
            p.set(xb, y, z, 'air')
    sign_wall(p, xb + 1, 2, g0 - 1, 'east', ['OSTBEREICH', 'Schießstand', 'Raffinerie'])
    def fence_at(x, z):
        p.set(x, 0, z, CHAIN)
        p.set(x, 1, z, CHAIN)
        p.set(x, 2, z, CHAIN_TOP)
    for z in range(za, zb + 1):
        fence_at(EAST_FENCE_X, z)
    for x in range(xb + 1, EAST_FENCE_X):
        fence_at(x, za)
        fence_at(x, zb)
    for z in range(za - 3, zb + 4):
        p.set(EAST_FENCE_X + 3, 0, z, WIRE)
    for x in range(xb + 4, EAST_FENCE_X + 3):
        for z in (za - 3, za - 2, zb + 2, zb + 3):
            p.set(x, 0, z, WIRE)


def range_(level=1):
    """Schießstand: five lanes from a roofed firing point eastwards, targets at 10 (pistol), 25, 50, 75 and 100 blocks,
    distance boards, side walls and a backstop of HESCO baskets, a red flag while the range is open, an ammunition
    crate at the firing point."""
    p = Piece('range_%d' % level, 101)
    za = FENCE['z0']
    for x in range(FENCE['x1'] + 1, EAST_FENCE_X):
        for z in range(za + 1, 32):
            p.set(x, -1, z, 'grass_block')
            for y in range(0, 7):
                p.set(x, y, z, 'air')
    east_common(p)
    # the way from the road to the firing point
    for x in range(162, 166):
        for z in range(30, 32):
            p.set(x, -1, z, PAVE)
    # firing point: concrete floor, a roof on posts, closed at the back, benches at the line
    fx0, fx1, fz0, fz1 = 162, RANGE_LINE + 2, 7, 29
    for x in range(fx0, fx1 + 1):
        for z in range(fz0, fz1 + 1):
            p.set(x, -1, z, PLATE)
    for z in range(fz0, fz1 + 1):
        p.set(RANGE_LINE + 2, -1, z, 'yellow_concrete')                  # the firing line
        for y in range(0, 3):
            p.set(fx0, y, z, CONC if y else CONC_D)
    for z in range(fz0, fz1 + 1, 4):
        for x in (fx0, fx1):
            for y in range(0, 4):
                p.set(x, y, z, 'smooth_stone')
    for x in range(fx0, fx1 + 2):
        for z in range(fz0, fz1 + 1):
            p.set(x, 4, z, OLIVE_SLAB, {'type': 'bottom'})
    for z in range(fz0 + 2, fz1, 6):
        p.set(fx0 + 3, 3, z, 'lantern', {'hanging': 'true'})
    for i, (zl, dist) in enumerate(RANGE_LANES):
        for z in (zl - 1, zl, zl + 1):
            p.set(RANGE_LINE + 1, 0, z, 'spruce_slab', {'type': 'top'})     # the bench to rest on
        sign_wall(p, fx0 + 1, 2, zl, 'east', ['BAHN %d' % (i + 1), '%d m' % dist])
        # the target on its frame, sandbags in front of the foot
        tx = RANGE_LINE + dist
        p.set(tx, 0, zl, 'spruce_fence')
        p.set(tx, 1, zl, M('range_target'), {'facing': 'west'})
        p.set(tx - 1, 0, zl, SANDBAGS)
        # lane boards along the edges every 25 blocks
        for d in range(25, dist + 1, 25):
            if d < dist:
                p.set(RANGE_LINE + d, 0, zl, 'spruce_fence')
    for d in (25, 50, 75, 100):
        p.set(RANGE_LINE + d, 0, 6, 'spruce_fence')
        p.set(RANGE_LINE + d, 1, 6, 'spruce_sign', {'rotation': '12'}, sign_nbt(['', '%d m' % d]))
    p.set(fx0 + 2, 0, fz1 - 1, M('ammo_crate'), {'facing': 'east'})
    p.set(fx0 + 2, 0, fz0 + 1, 'chest', {'facing': 'east'})
    sign_wall(p, fx0 + 1, 2, fz1 - 2, 'east', ['SCHIESSSTAND', 'Nur auf Kommando', 'Waffe nach vorn!'], 'red')
    # side walls and the backstop: HESCO baskets
    for x in range(fx1 + 2, RANGE_BERM):
        for y in range(0, 2):
            p.set(x, y, 5, HESCO)
            p.set(x, y, 31, HESCO)
    for x in (RANGE_BERM, RANGE_BERM + 1, RANGE_BERM + 2):
        for z in range(5, 32):
            for y in range(0, 6 if x < RANGE_BERM + 2 else 4):
                p.set(x, y, z, HESCO)
    # the red flag: the range is open
    for y in range(0, 6):
        p.set(163, y, 31, 'spruce_fence')
    p.set(163, 6, 31, 'red_wool')
    p.set(164, 6, 31, 'red_wool')
    p.set(164, 5, 31, 'red_wool')
    return p


def cylinder(p, cx, cz, r, y0, y1, wall, cap=None, hollow=True):
    """An upright cylinder of radius r round (cx + .5, cz + .5) from y0 to y1, a cap on top (None: open)."""
    n = int(math.ceil(r))
    for x in range(cx - n, cx + n + 1):
        for z in range(cz - n, cz + n + 1):
            d = math.hypot(x - cx, z - cz)
            if d > r:
                continue
            for y in range(y0, y1 + 1):
                if not hollow or d > r - 1.2 or y == y1:
                    p.set(x, y, z, cap if (y == y1 and cap) else wall)


def platform_ring(p, cx, cz, r_in, r_out, y):
    """A grating round a column at y with a railing at its edge."""
    n = int(math.ceil(r_out))
    for x in range(cx - n, cx + n + 1):
        for z in range(cz - n, cz + n + 1):
            d = math.hypot(x - cx, z - cz)
            if r_in < d <= r_out:
                if p.get(x, y, z) in (None, 'minecraft:air'):
                    p.set(x, y, z, 'iron_trapdoor', {'half': 'top', 'facing': 'north', 'open': 'false'})
                if d > r_out - 1 and p.get(x, y + 1, z) in (None, 'minecraft:air'):
                    p.set(x, y + 1, z, 'iron_bars')


def column(p, cx, cz, r, h, ladder_z):
    """A distillation column: a grey steel shell, insulation bands, gratings with railings every six blocks, a ladder
    up the north side, a cap with a vent."""
    cylinder(p, cx, cz, r, 0, h, 'light_gray_concrete', 'smooth_stone', hollow=False)
    for y in range(4, h, 6):
        cylinder(p, cx, cz, r, y, y, 'iron_block', hollow=False)
    for y in range(6, h, 6):
        platform_ring(p, cx, cz, r, r + 1.3, y)
    for y in range(0, h + 1):
        p.set(cx, y, ladder_z, 'ladder', {'facing': 'north'})
    p.set(cx, h + 1, cz, M('pipe'), {'axis': 'y'})
    p.set(cx, h + 2, cz, M('pipe'), {'axis': 'y'})


def pumpjack(p, x0, z):
    """An oil well with its pumpjack along x: the skid, the samson post, the walking beam with the horse head over the
    wellhead at the east end, the crank with its red counterweights at the west end."""
    for x in range(x0, x0 + 10):
        p.set(x, 0, z, 'smooth_stone_slab', {'type': 'bottom'})
    for y in range(0, 4):                                        # samson post (an A-frame seen from the side)
        p.set(x0 + 5, y, z - 1, 'iron_bars')
        p.set(x0 + 5, y, z + 1, 'iron_bars')
    p.set(x0 + 5, 4, z, 'iron_block')
    for x in range(x0 + 2, x0 + 9):                              # walking beam
        p.set(x, 5, z, 'black_concrete')
    p.set(x0 + 9, 5, z, 'black_concrete')                       # horse head
    p.set(x0 + 9, 4, z, 'black_concrete')
    p.set(x0 + 9, 3, z, 'black_concrete')
    for y in range(1, 3):                                        # polished rod down to the wellhead
        p.set(x0 + 9, y, z, 'chain')
    p.set(x0 + 9, 0, z, M('pipe'), {'axis': 'y'})
    p.set(x0 + 1, 1, z, 'gray_concrete')                        # gearbox and crank
    p.set(x0 + 2, 1, z, 'gray_concrete')
    p.set(x0 + 2, 2, z, 'iron_bars')
    p.set(x0 + 2, 3, z, 'iron_bars')
    p.set(x0 + 2, 4, z, 'iron_bars')
    p.set(x0 + 1, 2, z - 1, 'red_concrete')                    # counterweights either side
    p.set(x0 + 1, 2, z + 1, 'red_concrete')
    p.set(x0 + 1, 1, z - 1, 'red_concrete')
    p.set(x0 + 1, 1, z + 1, 'red_concrete')


def refinery(level=1):
    """Raffinerie: a small refinery as it really looks - the loading rack where tankers and vehicles fill up, the
    control room with the feed chests for biomass, the main pipe rack, the process unit with two distillation columns,
    a stripper, the fired heater with its chimney and the heat exchangers, the tank farm of four storage tanks inside a
    bund wall, two oil wells with pumpjacks, the flare stack in the far corner; a guard tower over it all."""
    p = Piece('refinery_%d' % level, 111)
    zb = FENCE['z1']
    for x in range(FENCE['x1'] + 1, EAST_FENCE_X):
        for z in range(39, zb):
            p.set(x, -1, z, 'grass_block')
            for y in range(0, 8):
                p.set(x, y, z, 'air')
    east_common(p)
    # the plant stands on concrete plates, the road through it on asphalt
    for x in range(161, 262):
        for z in range(39, zb):
            p.set(x, -1, z, PLATE)
    for x in range(188, 192):
        for z in range(39, zb - 1):
            p.set(x, -1, z, ASPHALT)
    # loading rack: a roof over two lanes, pumps between them, the pipes overhead
    lx0, lz0, lx1, lz1 = LOADING
    for x in range(lx0, lx1 + 1):
        for z in range(lz0, lz1 + 1):
            p.set(x, -1, z, ASPHALT)
            p.set(x, 6, z, OLIVE_SLAB, {'type': 'bottom'})
    for x in range(lx0, lx1 + 1):
        p.set(x, -1, lz1 + 1, 'yellow_concrete')
    for x, z in ((lx0, lz0), (lx1, lz0), (lx0, lz1), (lx1, lz1), ((lx0 + lx1) // 2, lz0), ((lx0 + lx1) // 2, lz1)):
        for y in range(0, 6):
            p.set(x, y, z, 'iron_bars')
    for x in range(lx0, lx1 + 1):
        p.set(x, 5, (lz0 + lz1) // 2, M('pipe'), {'axis': 'x'})
    for x in (lx0 + 3, lx0 + 6, lx0 + 9):
        p.set(x, 0, (lz0 + lz1) // 2, M('fuel_pump'), {'facing': 'south'})
        p.set(x, 0, (lz0 + lz1) // 2 - 1, M('fuel_pump'), {'facing': 'north'})
    sign_wall(p, lx0 + 1, 4, lz0, 'north', ['VERLADESTATION', 'Diesel', 'Motor aus!'], 'red')
    p.set(lx1 + 1, 0, lz0, 'red_concrete')
    p.set(lx1 + 1, 1, lz0, 'cauldron')
    # control room with the feed chests behind it
    cx0, cz0, cx1, cz1 = 162, 40, 172, 48
    concrete_building(p, cx0, cz0, cx1, cz1, 4, [(x, 1, cz0) for x in (cx0 + 2, cx0 + 8)] +
                      [(cx1, 1, z) for z in (cz0 + 3, cz0 + 5)], [(cx0 + 5, cz0 + 4)])
    steel_door(p, cx0 + 5, cz0, 'north')
    for x in range(cx0 + 2, cx1 - 1):
        p.set(x, 0, cz1 - 1, 'smooth_stone_slab', {'type': 'top'})               # the desk
        p.set(x, 1, cz1 - 1, 'black_stained_glass_pane')                          # screens
    p.set(cx0 + 1, 0, cz1 - 1, M('fuel_pump'), {'facing': 'north'})
    sign_wall(p, cx0 + 3, 3, cz0 - 1, 'north', ['RAFFINERIE', 'Leitstand'])
    for x in range(162, 171):
        for z in (50, 51, 52):
            p.set(x, -1, z, CONC_D)
    for (x, y, z) in FEEDS:
        p.set(x, y, z, 'chest', {'facing': 'north', 'type': 'single'})
        p.set(x, 1, z + 1, 'hopper', {'facing': 'down'})
    sign_wall(p, 170, 1, 51, 'east', ['BESCHICKUNG', 'Biomasse', 'in die Kisten'])
    # main pipe rack along x: pillars, a cross beam, three pipes on top, lamps
    rz0, rz1 = RACK_Z
    for x in range(192, 262):
        if (x - 192) % 6 == 0:
            for z in (rz0, rz1):
                for y in range(0, 4):
                    p.set(x, y, z, 'polished_andesite')
            for z in range(rz0, rz1 + 1):
                p.set(x, 4, z, 'smooth_stone_slab', {'type': 'bottom'})
            if (x - 192) % 18 == 0:
                p.set(x + 3, 3, rz0 + 1, 'lantern', {'hanging': 'true'})
        for z in range(rz0, rz1 + 1):
            p.set(x, 5, z, M('pipe'), {'axis': 'x'})
    # process unit: two columns, a stripper, the fired heater, exchangers, pipes down from the rack
    column(p, 196, 56, 2.4, 26, 53)
    column(p, 205, 56, 3.0, 18, 52)
    column(p, 200, 66, 1.4, 15, 64)
    hx0, hz0, hx1, hz1 = 206, 63, 213, 70
    for x in range(hx0, hx1 + 1):
        for z in range(hz0, hz1 + 1):
            for y in range(0, 6):
                edge = x in (hx0, hx1) or z in (hz0, hz1)
                p.set(x, y, z, ('bricks' if y < 5 else 'gray_concrete') if edge else 'air')
            p.set(x, 6, z, 'gray_concrete')
    for z in (hz0 + 2, hz0 + 5):
        p.set(hx0, 1, z, 'blast_furnace', {'facing': 'west', 'lit': 'true'})
    for x in (hx1 - 2, hx1 - 1):
        for z in (hz1 - 2, hz1 - 1):
            for y in range(7, 25):
                p.set(x, y, z, 'bricks' if y < 23 else 'gray_concrete')
    for zz in (72, 75):
        for x in range(193, 201):
            p.set(x, 0, zz, 'polished_andesite' if x in (194, 199) else 'air')
            p.set(x, 1, zz, 'iron_block')
        p.set(201, 1, zz, M('pipe'), {'axis': 'x'})
    for x in (198, 205):
        for z in range(rz1 + 1, 56 - 3):
            if p.get(x, 5, z) in (None, 'minecraft:air'):
                p.set(x, 5, z, M('pipe'), {'axis': 'z'})
    # tank farm: four storage tanks inside a bund wall, a pipe to each from the rack
    for x in range(219, 252):
        for z in range(49, 78):
            if x in (219, 251) or z in (49, 77):
                p.set(x, 0, z, CONC_D)
    for i, (tx, tz) in enumerate(TANKS):
        cylinder(p, tx, tz, TANK_R, 0, TANK_H, 'white_concrete', 'smooth_stone')
        cylinder(p, tx, tz, TANK_R - 1.5, TANK_H + 1, TANK_H + 1, 'smooth_stone_slab', hollow=False)
        for y in (2, 6):
            cylinder(p, tx, tz, TANK_R, y, y, 'light_gray_concrete')
        for y in range(0, TANK_H + 1):
            p.set(tx, y, tz - int(TANK_R) - 1, 'ladder', {'facing': 'north'})
        name = 'DIESEL' if i < 2 else 'ROHÖL'
        sign_wall(p, tx + 2, 4, tz - int(TANK_R) - 1, 'north', ['TANK %d' % (i + 1), name, 'brennbar'], 'red')
    for tx in (227, 243):
        for z in range(rz1 + 1, 49):
            p.set(tx + 3, 5, z, M('pipe'), {'axis': 'z'})
        for y in range(1, 5):
            p.set(tx + 3, y, 48, M('pipe'), {'axis': 'y'})
    # oil wells east of the tanks, a pipe to the tank farm
    pumpjack(p, 256, 54)
    pumpjack(p, 256, 64)
    for x in range(252, 256):
        p.set(x, 0, 59, M('pipe'), {'axis': 'x'})
    # flare stack in the far corner, well away from the tanks
    fx, fz = FLARE
    for x in range(fx - 1, fx + 2):
        for z in range(fz - 1, fz + 2):
            p.set(x, 0, z, 'polished_andesite')
    for y in range(1, FLARE_H - 1):
        p.set(fx, y, fz, M('pipe'), {'axis': 'y'})
    p.set(fx, FLARE_H - 1, fz, 'iron_block')
    p.set(fx, FLARE_H, fz, 'campfire', {'lit': 'true', 'facing': 'north', 'signal_fire': 'false'})
    for y in (8, 16):                                            # guy wires
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p.set(fx + dx, y, fz + dz, 'iron_bars')
    # warning signs, a hydrant, the guard tower in the corner
    sign_wall(p, 218, 1, 50, 'west', ['Explosions-', 'gefahr', 'Rauchen', 'verboten'], 'red')
    p.set(217, 0, 62, 'red_concrete')
    p.set(217, 1, 62, 'lightning_rod', {'facing': 'up'})
    guard_tower(p, 277, 73, 'north')
    # the factory's plot is the factory's: whichever stands first, the other does not touch it
    fx0, fz0, fx1, fz1 = FACTORY
    for k in [k for k in p.blocks if fx0 <= k[0] <= fx1 and fz0 <= k[2] <= fz1]:
        del p.blocks[k]
        p.nbt.pop(k, None)
    return p


# ------------------------------------------------------------------ missile silo (east annex, south-east corner)
SILO_C = (274, 47)                     # centre of the shaft (the launch stand stands on it)
SILO_R = 3                             # the shaft is 7 x 7 inside: 271..277, 44..50
SILO_PAD_Y = -15                       # the launch stand; the floor of the shaft one below
SILO_DRIVE = (274, -1, 42)             # the door's drive, flush in the apron; the door lies 1..9 south of it
SILO_ROOM = (271, 52, 277, 59)         # launch control room inside (x0, z0, x1, z1), floor at y = -11
SILO_AREA = (266, 37, 283, 61)         # what the silo takes of the refinery's yard (x0, z0, x1, z1)


def silo():
    """Raketensilo: an underground shaft for one ground-launched cruise missile. On the surface only the apron shows:
    the heavy two-part door on its rails over the shaft (it slides apart for a launch), its drive, the hazard collar,
    warning lights and the small entry hut. Down the ladder lies the launch control room with the console and a
    blast window into the shaft, where the missile stands on its launch stand, lit, among the service ledges."""
    p = Piece('silo_1', 181)
    cx, cz = SILO_C
    x0, x1, z0, z1 = cx - SILO_R, cx + SILO_R, cz - SILO_R, cz + SILO_R
    # the apron, the rails the door halves run on, the hazard collar round the opening
    for x in range(SILO_AREA[0], SILO_AREA[2]):
        for z in range(SILO_AREA[1] + 1, 57):
            p.set(x, -1, z, PLATE)
    for z in (z0 - 1, z1 + 1):
        for x in range(cx - 8, cx + 9):
            p.set(x, -1, z, 'iron_block')
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            if x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1):
                p.set(x, -1, z, 'yellow_concrete' if (x + z) % 2 == 0 else 'black_concrete')
    # the shaft: walls of concrete down to the floor, lit, the opening clear
    for y in range(-17, -1):
        for x in range(x0 - 1, x1 + 2):
            for z in range(z0 - 1, z1 + 2):
                wall = x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1)
                if y in (-17, -16) and not wall:
                    p.set(x, y, z, 'gray_concrete')
                elif wall:
                    stripe = y == -14 and ((x + z) % 2 == 0)
                    p.set(x, y, z, 'yellow_concrete' if stripe else 'black_concrete' if y == -14 else 'gray_concrete')
                else:
                    p.set(x, y, z, 'air')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            p.set(x, -1, z, 'air')
    for (x, z) in ((x0 - 1, cz), (x1 + 1, cz), (cx - 2, z0 - 1), (cx + 2, z0 - 1)):
        for y in (-13, -7, -3):
            p.set(x, y, z, 'sea_lantern')
    for (x, z) in ((x0 - 1, z0 + 1), (x0 - 1, z1 - 1), (x1 + 1, z0 + 1), (x1 + 1, z1 - 1)):
        for y in (-11, -5):
            p.set(x, y, z, 'sea_lantern')
    # the umbilical down the north wall, and service ledges along east and west
    for y in range(-14, -3):
        p.set(cx, y, z0 - 1, 'black_concrete')
    for z in range(z0, z1 + 1):
        for x in (x0, x1):
            p.set(x, -9, z, 'smooth_stone_slab', {'type': 'top'})
            p.set(x, -8, z, 'iron_bars' if z in (z0, z1) else 'air')
    p.set(cx + 1, -14, cz + 1, 'air')
    p.set(cx, SILO_PAD_Y, cz, M('silo_pad'), {'facing': 'south'})
    # the door's drive at the north end of the rails
    p.set(SILO_DRIVE[0], SILO_DRIVE[1], SILO_DRIVE[2], M('silo_hatch'), {'facing': 'south'})
    # warning lights on posts at two corners of the apron
    for (x, z) in ((268, 39), (281, 55)):
        p.set(x, 0, z, 'gray_concrete')
        p.set(x, 1, z, M('warning_light'), {'lit': 'false'})
    # the launch control room: floor, walls, ceiling, the blast window into the shaft
    rx0, rz0, rx1, rz1 = SILO_ROOM
    for y in range(-11, -5):
        for x in range(rx0 - 1, rx1 + 2):
            for z in range(rz0 - 1, rz1 + 2):
                edge = x in (rx0 - 1, rx1 + 1) or z in (rz0 - 1, rz1 + 1)
                if z == rz0 - 1 and not (y in (-11, -6)):
                    continue                          # the shaft's own wall
                p.set(x, y, z, FLOOR if y == -11 else ROOF if y == -6 else CONC_D if edge else 'air')
    for x in range(cx - 2, cx + 3):
        for y in (-10, -9, -8):
            p.set(x, y, z0 - 1 + 2 * SILO_R + 2, 'glass')
    for (x, z) in ((rx0 + 1, rz0 + 2), (rx1 - 1, rz0 + 2), (cx, rz1 - 2)):
        p.set(x, -6, z, 'sea_lantern')
    p.set(cx, -10, rz0 + 1, M('launch_console'), {'facing': 'south'})
    for x in (cx - 2, cx + 2):
        p.set(x, -10, rz0 + 1, M('vehicle_terminal'), {'facing': 'south'})
        p.set(x, -10, rz0 + 3, 'spruce_stairs', {'facing': 'south'})
    p.set(cx, -10, rz0 + 3, 'spruce_stairs', {'facing': 'south'})
    for z in range(rz0 + 2, rz1):
        p.set(rx0, -9, z, M('situation_board'), {'facing': 'east'})
    p.set(rx1, -10, rz1 - 3, 'iron_block')
    p.set(rx1, -9, rz1 - 3, M('warning_light'), {'lit': 'false'})
    p.set(rx1, -10, rz1 - 4, 'barrel', {'facing': 'up'})
    p.set(rx0, -10, rz1, 'barrel', {'facing': 'up'})
    p.set(rx0 + 2, -7, rz1 + 1, 'oak_wall_sign', {'facing': 'north'}, sign_nbt(['STARTFREIGABE', 'nur mit', 'Befehl', '']))
    # the way up: a ladder in a concrete chimney to the entry hut
    lx, lz = cx + 2, rz1
    for y in range(-10, 1):
        p.set(lx, y, lz, 'ladder', {'facing': 'north'})
    for y in range(-5, 0):
        for (x, z) in ((lx - 1, lz), (lx + 1, lz), (lx, lz - 1), (lx, lz + 1)):
            p.set(x, y, z, CONC_D)
    p.set(lx, -6, lz + 1, CONC_D)
    # the entry hut over the ladder: concrete, flat roof, an antenna
    hx0, hz0, hx1, hz1 = lx - 2, lz - 3, lx + 2, lz + 1
    for y in range(0, 4):
        for x in range(hx0, hx1 + 1):
            for z in range(hz0, hz1 + 1):
                edge = x in (hx0, hx1) or z in (hz0, hz1)
                p.set(x, y, z, (CONC_D if y == 0 else CONC) if edge and y < 3 else ROOF if y == 3 else 'air')
    for x in range(hx0, hx1 + 1):
        for z in range(hz0, hz1 + 1):
            p.set(x, -1, z, PLATE if (x, z) != (lx, lz) else 'air')
    p.set(lx, -1, lz, 'ladder', {'facing': 'north'})
    p.set(hx0, 0, hz0 + 2, 'air')
    p.set(hx0, 1, hz0 + 2, 'air')
    p.set(hx0 - 1, 1, hz0 + 1, 'oak_wall_sign', {'facing': 'west'}, sign_nbt(['RAKETEN-', 'SILO', '', 'Zutritt verboten!'], 'red'))
    p.set(lx - 1, 2, hz0 + 1, 'lantern', {'hanging': 'true'})
    for y in range(4, 8):
        p.set(hx1 - 1, y, hz0 + 1, 'iron_bars')
    p.set(hx1 - 1, 8, hz0 + 1, 'lightning_rod')
    # the silo's own MG post on the east fence
    defense('silo_1', p)
    return p


def strip_silo_area(piece):
    """Takes out of a piece whatever lies on the silo's ground (the refinery's yard reaches over it)."""
    x0, z0, x1, z1 = SILO_AREA
    for k in [k for k in piece.blocks if x0 <= k[0] <= x1 and z0 <= k[2] <= z1]:
        del piece.blocks[k]
        piece.nbt.pop(k, None)
    return piece


def factory(level=1):
    """Munitionsfabrik: a concrete hall beside the road through the refinery - the raw material intake (chests with
    hoppers over them) along the west wall, two production lines (smelter, cutter, press, primer station, packing)
    ending in ammunition crates, a shelf of crates by the big door for what is finished, a brick chimney, a loading
    apron on asphalt to the road."""
    p = Piece('factory_%d' % level, 121)
    X0, Z0, X1, Z1 = FACTORY
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            p.set(x, -1, z, PLATE)
            for y in range(0, 10):
                p.set(x, y, z, 'air')
    east_common(p)
    hx0, hz0, hx1, hz1 = X0 + 2, Z0 + 3, X1 - 6, Z1 - 2
    h = concrete_building(p, hx0, hz0, hx1, hz1, 6,
                          [(hx0, 3, z) for z in range(hz0 + 3, hz1 - 1, 3) if z not in (62, 65, 68)] +
                          [(x, 3, z) for x in range(hx0 + 3, hx1 - 1, 3) for z in (hz0, hz1)],
                          [(x, z) for x in (hx0 + 4, hx1 - 4) for z in range(hz0 + 3, hz1 - 1, 4)])
    # the big door to the road, hazard posts either side, the apron in front
    door = range(64, 69)
    for z in door:
        for y in range(0, 4):
            p.set(hx1, y, z, 'air')
        p.set(hx1, 4, z, OLIVE)
        p.set(hx1, -1, z, ASPHALT)
    for z in (door[0] - 1, door[-1] + 1):
        for y in range(0, 4):
            p.set(hx1, y, z, 'yellow_concrete' if y % 2 == 0 else 'black_concrete')
    for x in range(hx1 + 1, X1 + 1):
        for z in range(door[0] - 2, door[-1] + 3):
            p.set(x, -1, z, ASPHALT)
    for z in range(door[0] - 2, door[-1] + 3):
        p.set(hx1 + 1, -1, z, 'yellow_concrete')
    sign_wall(p, hx1 + 1, 4, door[0] - 2, 'east', ['MUNITIONS-', 'FABRIK'])
    sign_wall(p, hx1 + 1, 2, door[-1] + 2, 'east', ['Rauchen', 'verboten'], 'red')
    # raw material intake along the west wall: chests, a hopper over each, the sign
    for (x, y, z) in FACTORY_FEEDS:
        p.set(x, y, z, 'chest', {'facing': 'east', 'type': 'single'})
        p.set(x, 1, z, 'hopper', {'facing': 'down'})
        for y in range(2, 6):
            p.set(x, y, z, M('pipe'), {'axis': 'y'})
    for z in range(FACTORY_FEEDS[0][2] - 1, FACTORY_FEEDS[-1][2] + 2):
        p.set(hx0 + 2, -1, z, 'yellow_concrete')
    sign_wall(p, hx0 + 1, 3, 64, 'east', ['ROHSTOFFE', 'Schwarzpulver', 'Eisen / Kupfer'])
    sign_wall(p, hx0 + 1, 3, 67, 'east', ['', 'je 1 Pulver +', '1 Metall', '= 1 Kiste'])
    # two production lines running south: smelter, conveyor, cutter, press, primers, packing, finished crates
    line = [('blast_furnace', {'facing': 'east', 'lit': 'true'}), 'conv', ('stonecutter', {'facing': 'east'}), 'conv',
            ('piston', {'facing': 'up', 'extended': 'false'}), 'conv', ('smithing_table', {}), 'conv',
            ('grindstone', {'face': 'floor', 'facing': 'east'}), 'conv', ('barrel', {'facing': 'up', 'open': 'false'}),
            ('crate', None), ('crate', None)]
    for lx in (170, 175):
        for i, step in enumerate(line):
            z = hz0 + 2 + i
            if step == 'conv':
                p.set(lx, 0, z, 'smooth_stone_slab', {'type': 'top'})
                p.set(lx, 1, z, 'rail', {'shape': 'north_south'})
            elif step[0] == 'crate':
                p.set(lx, 0, z, M('ammo_crate'), {'facing': 'east'})
            else:
                p.set(lx, 0, z, step[0], step[1])
                if step[0] == 'piston':
                    p.set(lx, 1, z, 'anvil', {'facing': 'east'})
        for z in range(hz0 + 2, hz0 + 2 + len(line)):
            p.set(lx + 1, -1, z, 'yellow_concrete')
        for z in (hz0 + 3, hz0 + 9):
            p.set(lx, 5, z, 'lantern', {'hanging': 'true'})
    # finished goods: a shelf of ammunition crates by the door, a forklift pallet
    for z in (hz0 + 2, hz0 + 3, hz0 + 4):
        p.set(hx1 - 1, 0, z, M('ammo_crate'), {'facing': 'west'})
        p.set(hx1 - 1, 1, z, 'spruce_slab', {'type': 'bottom'})
    for z in (hz1 - 2, hz1 - 3):
        p.set(hx1 - 1, 0, z, M('supply_crate'))
    # the chimney in the north-west corner, through the roof
    sx, sy, sz = FACTORY_STACK
    for x in (sx, sx + 1):
        for z in (sz, sz + 1):
            for y in range(0, sy):
                p.set(x, y, z, 'bricks' if y < sy - 2 else 'gray_concrete')
    p.set(sx + 2, 0, sz, 'blast_furnace', {'facing': 'east', 'lit': 'true'})
    # lamps on the plot
    for x, z in ((X0, Z0), (X0, Z1), (X1, Z1)):
        for y in range(0, 5):
            p.set(x, y, z, 'iron_bars')
        p.set(x, 5, z, 'lantern')
    return p


# fixed defences along the fence (FobDefense): id, building, kind, pad centre (x, z) and the side it faces (dx, dz).
# Each stands on a concrete pad behind a low ring of sandbags open towards the inside.
DEFENSES = [
    ('mg1', 'defense_mg_1', 'defense_mg', (55, 10), (0, -1)), ('mg2', 'defense_mg_1', 'defense_mg', (135, 10), (0, -1)),
    ('mg3', 'defense_mg_1', 'defense_mg', (78, 76), (0, 1)), ('mg4', 'defense_mg_1', 'defense_mg', (123, 76), (0, 1)),
    ('cram1', 'defense_cram_1', 'defense_cram', (32, 52), (-1, 0)), ('cram2', 'defense_cram_1', 'defense_cram', (157, 52), (1, 0)),
    ('sam1', 'defense_sam_1', 'defense_sam', (45, 76), (0, 1)), ('sam2', 'defense_sam_1', 'defense_sam', (145, 76), (0, 1)),
    ('at1', 'defense_at_1', 'defense_at', (32, 29), (-1, 0)), ('at2', 'defense_at_1', 'defense_at', (157, 29), (1, 0)),
    # second stage: the flanks of the camp, watching over the vehicle park and the ground before the east annex
    ('mg5', 'defense_flank_1', 'defense_mg', (32, 15), (-1, 0)), ('mg6', 'defense_flank_1', 'defense_mg', (32, 67), (-1, 0)),
    ('mg7', 'defense_flank_1', 'defense_mg', (157, 15), (1, 0)), ('mg8', 'defense_flank_1', 'defense_mg', (157, 67), (1, 0)),
    # the airfield: either side of the runway, inside its own fence
    ('mg9', 'defense_airfield_1', 'defense_mg', (5, 128), (-1, 0)), ('mg10', 'defense_airfield_1', 'defense_mg', (184, 128), (1, 0)),
    # the missile silo's own post on the east fence of the annex
    ('mg11', 'silo_1', 'defense_mg', (280, 34), (1, 0)),
]


RAISED = {'defense_mg': 3, 'defense_at': 3}
"""Posts that shoot at the ground stand on a firing platform this high, so they fire over the HESCO and the fence."""
FACING = {(0, -1): 'north', (0, 1): 'south', (1, 0): 'east', (-1, 0): 'west'}


def defense(stage, p=None):
    """The pads of one kind of defence post: a 3x3 concrete plate, cleared above, and a ring of sandbags one high
    round it, open on the side towards the camp (the gunner's way in). Posts that shoot at the ground (MG, anti-tank)
    stand on a firing platform of HESCO baskets three high with a ladder up on the inner side, so they shoot over the
    wall and the fence. The posts themselves are put up by the game. With p, the pads go into that piece."""
    p = p or Piece(stage, 7)
    for (_, st, t, (cx, cz), (ox, oz)) in DEFENSES:
        if st != stage:
            continue
        defense_pad(p, cx, cz, ox, oz, RAISED.get(t, 0))
    return p


def defense_pad(p, cx, cz, ox, oz, h):
    """One pad of a defence post at cx, cz, facing out (ox, oz), raised h blocks (see defense())."""
    for x in range(cx - 2, cx + 3):
        for z in range(cz - 2, cz + 3):
            for y in range(0, h + 4):
                p.set(x, y, z, 'air')
            ring = abs(x - cx) == 2 or abs(z - cz) == 2
            for y in range(-1, h - 1):
                p.set(x, y, z, HESCO if ring else CONC_D)
            if not ring:
                p.set(x, h - 1, z, CONC_D)
                continue
            p.set(x, h - 1, z, M('concrete_plate'))
            # the inner side stays open
            inner = (x - cx) * ox + (z - cz) * oz == -2
            if not inner:
                p.set(x, h, z, SANDBAGS)
    if h:
        # the ladder up, on the face towards the camp
        lx, lz = cx - 3 * ox, cz - 3 * oz
        for y in range(0, h):
            p.set(lx, y, lz, 'ladder', {'facing': FACING[(-ox, -oz)]})
        p.set(lx, h, lz, 'air')
        p.set(lx, h + 1, lz, 'air')


BUILDINGS = [
    {'id': 'motor_pool_1', 'name': 'motor_pool', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 256, 'minecraft:iron_ingot': 48, 'minecraft:glass': 16, 'minecraft:redstone': 8}},
    {'id': 'barracks_1', 'name': 'barracks', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 192, 'minecraft:iron_ingot': 16, 'minecraft:glass': 32,
              'minecraft:green_wool': 12, 'minecraft:oak_planks': 32}},
    {'id': 'motor_pool_2', 'name': 'motor_pool_2', 'requires': ['motor_pool_1'],
     'cost': {'minecraft:cobblestone': 320, 'minecraft:iron_ingot': 64, 'minecraft:iron_block': 4,
              'minecraft:glass': 16, 'minecraft:redstone': 16, 'minecraft:yellow_dye': 4}},
    {'id': 'barracks_2', 'name': 'barracks_2', 'requires': ['barracks_1'],
     'cost': {'minecraft:cobblestone': 192, 'minecraft:iron_ingot': 16, 'minecraft:glass': 24,
              'minecraft:green_wool': 12, 'minecraft:oak_planks': 32, 'minecraft:emerald': 8}},
    # the vehicle park beside the motor pool: ground west of the camp, levelled first
    {'id': 'vehicle_park_1', 'name': 'vehicle_park', 'requires': ['motor_pool_1'], 'level': 'park',
     'cost': {'minecraft:cobblestone': 256, 'minecraft:gravel': 64, 'minecraft:iron_ingot': 48,
              'minecraft:yellow_dye': 8, 'minecraft:coal': 16}},
    # planned: shown in the menu, not buildable yet
    {'id': 'depot_1', 'name': 'depot', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 224, 'minecraft:iron_ingot': 40, 'minecraft:chest': 6, 'minecraft:barrel': 8,
              'minecraft:glass': 8}},
    {'id': 'medical_1', 'name': 'medical', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 128, 'minecraft:white_wool': 12, 'minecraft:red_dye': 8, 'minecraft:glass': 12,
              'minecraft:glistering_melon_slice': 2}},
    {'id': 'ammo_1', 'name': 'ammo', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 192, 'minecraft:sand': 64, 'minecraft:iron_ingot': 24, 'minecraft:gunpowder': 16}},
    # power supply: a generator yard; floodlight masts at the gates, crossroads, park, helipads and flight line
    {'id': 'power_1', 'name': 'power', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 96, 'minecraft:iron_ingot': 40, 'minecraft:redstone': 16,
              'minecraft:glowstone': 16, 'minecraft:coal': 32, 'minecraft:piston': 2}},
    # the east annex beyond the helipads, levelled by whichever of the two comes first
    {'id': 'range_1', 'name': 'range', 'requires': ['found'], 'level': 'east',
     'cost': {'minecraft:cobblestone': 160, 'minecraft:sand': 96, 'minecraft:oak_planks': 48, 'minecraft:iron_ingot': 16,
              'minecraft:white_wool': 8, 'minecraft:red_dye': 4}},
    {'id': 'refinery_1', 'name': 'refinery', 'requires': ['found'], 'level': 'east',
     'cost': {'minecraft:cobblestone': 192, 'minecraft:iron_ingot': 32, 'minecraft:iron_block': 2,
              'minecraft:copper_ingot': 16, 'minecraft:bricks': 24, 'minecraft:white_dye': 8, 'minecraft:bucket': 2,
              'minecraft:redstone': 8}},
    # the ammunition factory beside the refinery: makes supplies out of gunpowder and metal over time
    {'id': 'factory_1', 'name': 'factory', 'requires': ['ammo_1'], 'level': 'east',
     'cost': {'minecraft:cobblestone': 160, 'minecraft:iron_ingot': 24, 'minecraft:copper_ingot': 12,
              'minecraft:bricks': 16, 'minecraft:piston': 2, 'minecraft:redstone': 8, 'minecraft:glass': 8}},
    # fixed defences along the fence: worked by their own fire control while the base is on alarm
    {'id': 'defense_mg_1', 'name': 'defense_mg', 'requires': ['found'],
     'cost': {'minecraft:iron_ingot': 24, 'minecraft:cobblestone': 48, 'minecraft:redstone': 8, 'minecraft:sand': 16}},
    {'id': 'defense_flank_1', 'name': 'defense_flank', 'requires': ['defense_mg_1'],
     'cost': {'minecraft:iron_ingot': 24, 'minecraft:cobblestone': 48, 'minecraft:redstone': 8, 'minecraft:sand': 16}},
    {'id': 'defense_airfield_1', 'name': 'defense_airfield', 'requires': ['defense_mg_1', 'airfield_1'],
     'cost': {'minecraft:iron_ingot': 16, 'minecraft:cobblestone': 32, 'minecraft:redstone': 4, 'minecraft:sand': 12}},
    {'id': 'defense_at_1', 'name': 'defense_at', 'requires': ['found'],
     'cost': {'minecraft:iron_ingot': 24, 'minecraft:cobblestone': 32, 'minecraft:redstone': 8, 'minecraft:tnt': 2}},
    {'id': 'defense_cram_1', 'name': 'defense_cram', 'requires': ['power_1'],
     'cost': {'minecraft:iron_ingot': 32, 'minecraft:cobblestone': 48, 'minecraft:redstone': 16, 'minecraft:quartz': 8,
              'minecraft:white_dye': 4}},
    {'id': 'defense_sam_1', 'name': 'defense_sam', 'requires': ['power_1'],
     'cost': {'minecraft:iron_ingot': 32, 'minecraft:cobblestone': 48, 'minecraft:redstone': 16, 'minecraft:gunpowder': 16,
              'minecraft:spyglass': 1}},
    # the missile silo in the east annex: one cruise missile, launched from the console underground
    {'id': 'silo_1', 'name': 'silo', 'requires': ['power_1', 'ammo_1'], 'level': 'east',
     'cost': {'minecraft:cobblestone': 512, 'minecraft:iron_ingot': 96, 'minecraft:iron_block': 8,
              'minecraft:redstone': 32, 'minecraft:obsidian': 16, 'minecraft:glass': 8, 'minecraft:comparator': 4}},
    # for a base founded with an older version: the new roads, gate leaves and drop arm (new bases have them)
    {'id': 'retrofit_1', 'name': 'retrofit', 'requires': ['found'],
     'cost': {'minecraft:iron_ingot': 8, 'minecraft:red_dye': 2, 'minecraft:stone_bricks': 32}},
    # the same for the sliding gates and the swinging drop arm
    {'id': 'retrofit_2', 'name': 'retrofit_2', 'requires': ['found'],
     'cost': {'minecraft:iron_ingot': 16, 'minecraft:redstone': 4, 'minecraft:piston': 2}},
    # alarm lights and siren, the drive into the ammunition store, diesel pumps
    {'id': 'retrofit_3', 'name': 'retrofit_3', 'requires': ['found'],
     'cost': {'minecraft:iron_ingot': 8, 'minecraft:redstone': 4, 'minecraft:glowstone_dust': 4}},
]
BUILDINGS[4:4] = [
    {'id': 'helipads_1', 'name': 'helipads', 'requires': ['found'],
     'cost': {'minecraft:cobblestone': 160, 'minecraft:iron_ingot': 16, 'minecraft:white_dye': 8,
              'minecraft:yellow_dye': 8, 'minecraft:glowstone_dust': 16, 'minecraft:glass': 8}},
    # level 2: a maintenance stand beside each pad - the pads repair the helicopters too
    {'id': 'helipads_2', 'name': 'helipads_2', 'requires': ['helipads_1'],
     'cost': {'minecraft:iron_ingot': 32, 'minecraft:iron_block': 2, 'minecraft:scaffolding': 12, 'minecraft:anvil': 2,
              'minecraft:yellow_dye': 4, 'minecraft:redstone': 8}},
    # the airfield is levelled first (it takes a while), then laid
    {'id': 'airfield_1', 'name': 'airfield', 'requires': ['found'], 'level': 'airfield',
     'cost': {'minecraft:cobblestone': 768, 'minecraft:iron_ingot': 96, 'minecraft:coal': 64, 'minecraft:glass': 48,
              'minecraft:glowstone_dust': 32, 'minecraft:redstone': 16, 'minecraft:white_dye': 16}},
    # level 2: the flight line mirrored beyond the runway (more ground to level)
    {'id': 'airfield_2', 'name': 'airfield_2', 'requires': ['airfield_1'], 'level': 'airfield2',
     'cost': {'minecraft:cobblestone': 640, 'minecraft:iron_ingot': 80, 'minecraft:coal': 48, 'minecraft:glass': 16,
              'minecraft:glowstone_dust': 16, 'minecraft:yellow_dye': 16}},
]


def plan():
    pieces = {
        'found': ['core_ground', 'core_perimeter', 'core_ecp', 'hq_1'],
        'motor_pool_1': ['motor_pool_1'],
        'barracks_1': ['barracks_1'],
        'motor_pool_2': ['motor_pool_2'],
        'barracks_2': ['barracks_2'],
        'helipads_1': ['helipads_1'],
        'helipads_2': ['helipads_2'],
        'airfield_1': ['airfield_1'],
        'airfield_2': ['airfield_2'],
        'vehicle_park_1': ['vehicle_park_1'],
        'depot_1': ['depot_1'], 'ammo_1': ['ammo_1'], 'medical_1': ['medical_1'],
        'retrofit_1': ['retrofit_1'], 'retrofit_2': ['retrofit_2'],
        'retrofit_3': ['retrofit_3', 'retrofit_3_ammo@ammo_1', 'retrofit_3_depot@depot_1', 'retrofit_3_power@power_1',
                       'retrofit_3_park@vehicle_park_1'],
        'power_1': ['power_1'],
        'range_1': ['range_1'], 'refinery_1': ['refinery_1'], 'factory_1': ['factory_1'],
        'defense_mg_1': ['defense_mg_1'], 'defense_at_1': ['defense_at_1'], 'defense_cram_1': ['defense_cram_1'],
        'defense_sam_1': ['defense_sam_1'], 'defense_flank_1': ['defense_flank_1'], 'defense_airfield_1': ['defense_airfield_1'],
        'silo_1': ['silo_1'],
    }
    # where the vehicle terminal puts what it builds (plan coordinates): x0, z0, x1, z1 (inclusive), the way the nose
    # points (dx, dz), the most height that fits (tenths of a block, 0 = open sky) and the kind (1 hall bay, 0 outside).
    # The bays of the hall first (doors 4 high), then the lot along the cross road.
    X0, Z0 = PLOTS['motor_pool'][:2]
    lot = [[a, LOT[1] + 1, b, LOT[3], 1, 0, 0, 0] for (a, b) in LOT_STALLS]
    spots = {f'motor_pool_{lv}': [[X0 + 1 + 10 * i, Z0 + 1, X0 + 9 + 10 * i, Z0 + 12, 0, 1, 39, 1] for i in range(n)] + lot
             for lv, n in ((1, 3), (2, 5))}
    # kinds: 0 lot, 1 hall bay, 2 landing pad, 3 aircraft shelter, 4 stand for the big aircraft, 5 vehicle park
    spots['vehicle_park_1'] = [[x0, z0, x1, z1, 1, 0, 48, 5] for (x0, z0, x1, z1) in PARK_STALLS]
    spots['helipads_1'] = [[a, b, c, d, 0, 1, 0, 2] for (a, b, c, d) in HELIPADS]
    af = AIRFIELD_PLAN
    spots['airfield_1'] = [[x0 + 1, z0 + 1, x1 - 1, z1, 0, 1, 40, 3] for (x0, z0, x1, z1) in af['hangars']] + \
                          [[x0 + 1, z0 + 1, x1 - 1, z1, 0, 1, 0, 4] for (x0, z0, x1, z1) in af['stands']]
    # level 2: the same again beyond the runway, noses pointing back towards it; near side first
    mz = MIRROR_Z
    spots['airfield_2'] = spots['airfield_1'] + [[s[0], mz - s[3], s[2], mz - s[1], 0, -1, s[6], s[7]]
                                                for s in spots['airfield_1']]
    # which terminal serves what: the one standing in the area of a facility builds its kind of vehicle there
    facilities = {
        'motor': {'stages': ['motor_pool_1', 'motor_pool_2'], 'kind': 'ground',
                  'area': [PLOTS['motor_pool'][0], PLOTS['motor_pool'][1], LOT[2], LOT[3],
                           PARK[0], PARK[1], FENCE['x0'] - 1, PARK[3] - 1],
                  'extras': ['vehicle_park_1']},
        'heli': {'stages': ['helipads_1'], 'kind': 'rotor', 'area': list(PLOTS['helipads'])},
        'air': {'stages': ['airfield_1', 'airfield_2'], 'kind': 'fixed',
                'area': [AIRFIELD[0], AIRFIELD[1], AIRFIELD2[2] - 1, AIRFIELD2[3] - 1]},
    }
    # what the places do for what stands in them (FobServices): repair in the bays of the hall, fuel at the fuel
    # points, arms at the ammunition point; the helipads and the airfield do all of it for the aircraft (a FARP);
    # the aid station heals
    bays = lambda i0, i1: [v for i in range(i0, i1) for v in (X0 + 1 + 10 * i, Z0 + 1, X0 + 9 + 10 * i, Z0 + 12)]
    flat = lambda rects: [v for r in rects for v in r]
    dX0, dZ0, dX1, dZ1 = PLOTS['depot']
    aX0, aZ0, aX1, aZ1 = PLOTS['ammo']
    mX0, mZ0, mX1, mZ1 = PLOTS['medical']
    services = [
        {'stage': 'motor_pool_1', 'does': ['repair'], 'area': bays(0, 3)},
        {'stage': 'motor_pool_2', 'does': ['repair'], 'area': bays(3, 5)},
        {'stage': 'depot_1', 'does': ['fuel'], 'area': [dX1 - 9, dZ0 + 22, dX1 - 1, dZ1 - 1]},
        {'stage': 'vehicle_park_1', 'does': ['fuel'], 'area': [PARK_LANE[0], 57, FENCE['x0'] - 1, 70]},
        {'stage': 'ammo_1', 'does': ['arm'], 'area': [aX0 + 2, aZ0 + 2, aX1 - 2, aZ0 + 9]},
        {'stage': 'helipads_1', 'does': ['fuel', 'arm'], 'area': flat(HELIPADS)},
        {'stage': 'helipads_2', 'does': ['repair'], 'area': flat(HELIPADS)},
        {'stage': 'airfield_1', 'does': ['repair', 'fuel', 'arm'], 'area': flat(s[:4] for s in spots['airfield_1'])},
        {'stage': 'airfield_2', 'does': ['repair', 'fuel', 'arm'],
         'area': flat(s[:4] for s in spots['airfield_2'][len(spots['airfield_1']):])},
        {'stage': 'medical_1', 'does': ['heal'], 'area': [mX0 + 2, mZ0 + 1, mX1 - 4, mZ1 - 1]},
        {'stage': 'refinery_1', 'does': ['fuel'], 'area': list(LOADING)},
    ]
    # guard posts (FobGuards): where a soldier on guard stands - in the booth at the entry control point, then on the
    # platforms of the towers (y 6: on the platform slab at 5); a post counts only while its tower stands
    bx0, bz0 = ECP_BOOTH
    posts = [{'id': 'ecp', 'stage': 'found', 'kind': 'ecp', 'pos': [bx0 + 2, 0, bz0 + 1]}]
    # on the platform against the outer wall (the one with the ladder hatch, beside it): from there a guard sees
    # over the parapet down to the ground in front, not only far out
    stand = {'south': (3, 1), 'north': (3, 3), 'east': (1, 3), 'west': (3, 3)}
    for i, ((x, z), side) in enumerate(core_towers()):
        dx, dz = stand[side]
        posts.append({'id': f'tower{i + 1}', 'stage': 'found', 'kind': 'tower', 'pos': [x + dx, 6, z + dz]})
    fx0, fz0, fx1, fz1 = af['fence']
    for lv, zt in ((1, fz1 - 5), (2, MIRROR_Z - fz0 - 5)):
        for k, xt in enumerate((fx0 + 1, fx1 - 5)):
            dx, dz = stand['north']
            posts.append({'id': f'airfield{lv}_{k + 1}', 'stage': f'airfield_{lv}', 'kind': 'tower',
                          'pos': [xt + dx, 6, zt + dz]})
    # the guard at the back gate (FobGuards works it), beside the drive inside the fence
    posts.append({'id': 'back', 'stage': 'found', 'kind': 'gate', 'pos': [GATE_X + 7, 0, FENCE['z1'] - 2]})
    dx, dz = stand['north']
    posts.append({'id': 'east1', 'stage': 'refinery_1', 'kind': 'tower', 'pos': [277 + dx, 6, 73 + dz]})
    # the entry control point: the post of the drop arm, the drive of the main gate, what the guard watches
    ecp = {'barrier': [GATE_X + 4, 1, bz0 + 1], 'gate': [GATE_X + 6, 0, FENCE['z0']], 'watch': 32}
    # life in the base (FobLife): where soldiers off duty sleep, sit, work, practise and fall in - read from the pieces
    life = {'beds': [], 'seats': [], 'work': [], 'range': [], 'muster': [], 'doors': []}
    FACE = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
    for lv in (1, 2):
        b = barracks(lv)
        st = 'barracks_%d' % lv
        for (x, y, z), (name, props) in sorted(b.blocks.items()):
            if name.endswith('green_bed') and (props or {}).get('part') == 'head':
                life['beds'].append({'stage': st, 'pos': [x, y, z]})
        if lv == 1:
            # the steel doors soldiers cannot open themselves (FobLife opens them while they come and go)
            for (x, y, z), (name, props) in sorted(b.blocks.items()):
                if name.endswith('iron_door') and (props or {}).get('half') == 'lower':
                    life['doors'].append({'stage': st, 'pos': [x, y, z]})
            X0, Z0 = PLOTS['barracks'][:2]
            bx0, bz0, bx1, bz1 = X0 + 4, Z0 + 2, X0 + 39, Z0 + 12
            wb = bx1 - 11
            ex = (bx0 + bx1) // 2
            for (x, y, z), (name, props) in sorted(b.blocks.items()):
                if name.endswith('spruce_stairs') and y == 0 and x > wb:
                    dx, dz = FACE[props['facing']]
                    # one sits with the back to the high side of the step: looking the other way
                    life['seats'].append({'stage': st, 'pos': [x, y, z], 'look': [x - dx, y, z - dz]})
            # falling in at the flag pole by the entrance: three ranks west of it, facing the flag
            for x in (ex - 8, ex - 10, ex - 12):
                for z in range(bz1 + 1, bz1 + 5):
                    life['muster'].append({'stage': st, 'pos': [x, 0, z], 'look': [ex - 4, 1, z]})
    for lv in (1, 2):
        m = motor_pool(lv)
        for (x, y, z), (name, props) in sorted(m.blocks.items()):
            if y == 0 and name.split(':')[-1] in ('crafting_table', 'smithing_table', 'anvil', 'grindstone', 'blast_furnace',
                                                  'stonecutter') and (x, 0, z + 1) not in m.blocks:
                life['work'].append({'stage': 'motor_pool_%d' % lv, 'pos': [x, 0, z + 1], 'look': [x, 0, z]})
            elif y == 0 and name.split(':')[-1] in ('crafting_table', 'smithing_table', 'anvil', 'grindstone', 'blast_furnace',
                                                    'stonecutter') and m.blocks.get((x, 0, z + 1), ('air',))[0].endswith('air'):
                life['work'].append({'stage': 'motor_pool_%d' % lv, 'pos': [x, 0, z + 1], 'look': [x, 0, z]})
    for zl, dist in RANGE_LANES:
        life['range'].append({'stage': 'range_1', 'pos': [RANGE_LINE, 0, zl], 'look': [RANGE_LINE + dist, 1, zl]})
    out = {'size': [W, D], 'blend': BLEND, 'gate': [GATE_X, 0], 'facilities': facilities,
           'zones': {'core': list(CORE), 'airfield': list(AIRFIELD), 'airfield2': list(AIRFIELD2),
                     'park': list(PARK), 'east': list(EAST)},
           'plots': {k: list(v) for k, v in PLOTS.items()}, 'stages': pieces,
           'airfield_plan': AIRFIELD_PLAN, 'buildings': BUILDINGS, 'spots': spots,
           # stages a base founded now has from the start (they bring older bases up to date)
           'with_found': ['retrofit_1', 'retrofit_2', 'retrofit_3'], 'services': services,
           'posts': posts, 'ecp': ecp, 'life': life,
           'back_gate': [GATE_X + 6, 0, FENCE['z1']],
           'alarm': {'siren': [x for (x, y, z), b in hq().blocks.items() if b[0] == M('siren') for x in (x, y, z)],
                     'lights': [[GATE_X + 6, 3, FENCE['z0']], [GATE_X + 6, 3, FENCE['z1']],
                                [FENCE['x0'], 3, PARK_GATE[1] + 1], [FENCE['x1'], 3, EAST_GATE[1] + 1]],
                     'stations': STATIONS},
           'fuel': {'stage': 'refinery_1', 'feeds': [list(f) for f in FEEDS], 'flares': [[FLARE[0], FLARE_H, FLARE[1]]]},
           'defenses': [{'id': i, 'stage': st, 'type': t, 'pos': [x, RAISED.get(t, 0), z], 'out': [ox, oz]}
                        for (i, st, t, (x, z), (ox, oz)) in DEFENSES],
           'factory': {'stage': 'factory_1', 'feeds': [list(f) for f in FACTORY_FEEDS], 'stack': list(FACTORY_STACK)},
           'power': {'stage': 'power_1', 'generators': [list(g) for g in GENERATORS],
                     'masts': [{'id': f'mast{i + 1}', 'stage': st, 'pos': [x, z], 'facing': f}
                               for i, (x, z, f, st) in enumerate(MASTS)]}}
    os.makedirs(DATA, exist_ok=True)
    with open(os.path.join(DATA, 'plan.json'), 'w') as f:
        json.dump(out, f, indent=1)


# ---------------------------------------------------------------- outposts
# An outpost (Außenposten) stands on its own, away from the base: its own plan, OW x OD, founded with the outpost
# planner where its gate is to go (the player stands at (OUTPOST_GATE_X, -3) and looks in, along +z). Must match
# de.modernarms.fob.Outposts.
OW, OD = 64, 56
OUTPOST_GATE_X = 32
OUTPOST_HALLS = [(4, 11, 19, 23), (4, 27, 19, 39)]        # x0, z0, x1, z1 of each hall (walls included)
OUTPOST_PAD = (42, 8, 56, 22)                              # the helicopter pad
OUTPOST_BARRACKS = (40, 31, 58, 44)
OUTPOST_RADIO = (56, 0, 42)                                # the radio in the barracks' signals corner
OUTPOST_GATE_MG = (40, 5)                                  # the MG pad beside the entrance (raised 3, facing out)
OUTPOST_TOWER = (56, 48)                                   # the watchtower; its MG stands on the platform (y 6)
OUTPOST_TOWER_MG = (57.75, 6, 49.75)                       # plan point of the tower MG (clear of the ladder hatch)
OUTPOST_GUARDS = [(27, 0, 4), (52, 0, 50)]                 # where the two guards stand: by the hut, by the tower
OUTPOST_MEDIC = (53, 32, 55, 33)                           # the aid corner in the barracks
OUTPOST_SPAWN = (42, 0, 37)                                # where one comes back in after dying, inside the door


def outpost():
    """Außenposten: a small fortified post of its own - a HESCO ring with a guarded entrance and a watchtower, two
    concrete vehicle halls (a tank fits; repairs, fuel and ammunition for what stands in them), a helicopter pad with
    windsock and fuel drums (fuel and ammunition for the helicopter), a barracks with bunks, lockers, a mess table
    and the signals corner with the outpost radio, a supply yard with diesel drums and ammunition crates (what goes
    to the base), a flag in the middle, lamps on posts."""
    p = Piece('outpost_1', 41)
    # ground: grass inside, a gravel yard, the road from the gate up the middle
    for x in range(0, OW):
        for z in range(0, OD):
            p.set(x, -1, z, p.pick([('grass_block', 6), ('coarse_dirt', 1)]))
            for y in range(0, 8):
                p.set(x, y, z, 'air')
    for x in range(OUTPOST_GATE_X - 2, OUTPOST_GATE_X + 3):
        for z in range(0, 47):
            p.set(x, -1, z, ASPHALT)
    for x in range(20, 40):                                # aprons of the halls and of the pad
        for z in range(10, 41):
            p.set(x, -1, z, ASPHALT if x < OUTPOST_GATE_X - 2 else PLATE)
    for x in range(4, 20):
        for z in range(43, 53):
            p.set(x, -1, z, p.pick(GRAVEL))
    # the ring: HESCO two high, the entrance in the middle of the front, a wire line in front of it
    gx = OUTPOST_GATE_X
    hesco_ring(p, 1, 1, OW - 2, OD - 2, gaps=[lambda x, z: z == 1 and gx - 3 <= x <= gx + 3])
    for x in range(1, OW - 1):
        if not (gx - 4 <= x <= gx + 4):
            p.set(x, 0, 0, WIRE)
    # entrance: concrete posts with lamps and signs, a guard hut beside the drive, sandbags
    for x in (gx - 4, gx + 4):
        for y in range(0, 3):
            p.set(x, y, 1, 'smooth_stone')
        p.set(x, 3, 1, 'lantern')
    sign_wall(p, gx - 4, 1, 0, 'north', ['AUSSENPOSTEN', '', 'Zufahrt'], 'white')
    sea_hut(p, gx - 10, 3, gx - 6, 7, (gx - 6, 5, 'east'), windows=[(gx - 8, 1, 3), (gx - 6, 1, 4)])
    # the MG post beside the entrance: a raised pad like the base's, looking out over the wire
    gmx, gmz = OUTPOST_GATE_MG
    defense_pad(p, gmx, gmz, 0, -1, RAISED['defense_mg'])
    # a watchtower in the back corner, looking over the ring; its top open all round for the MG on it
    tx, tz = OUTPOST_TOWER
    guard_tower(p, tx, tz, 'west')
    for x in range(tx, tx + 5):
        for z in range(tz, tz + 5):
            if (x in (tx, tx + 4)) != (z in (tz, tz + 4)):
                p.set(x, 8, z, 'air')
    p.set(tx + 2, 8, tz + 2, 'air')                        # no lamp in the way of the gun
    # the vehicle halls: doors towards the road, high enough for a tank, lights, a bench and a toolbox
    for i, (x0, z0, x1, z1) in enumerate(OUTPOST_HALLS):
        H = 7
        win = [(x0, 5, z) for z in range(z0 + 2, z1 - 1, 3)]
        lights = [(x, z) for x in (x0 + 4, x1 - 4) for z in (z0 + 3, z1 - 3)]
        concrete_building(p, x0, z0, x1, z1, H, win, lights)
        d0, d1 = z0 + 2, z1 - 2                            # the door: the whole front bar a jamb each side
        for z in range(d0, d1 + 1):
            for y in range(0, 5):
                p.set(x1, y, z, 'air')
            p.set(x1, 5, z, OLIVE_SLAB, {'type': 'top'})
            p.set(x1 - 1, 6, z, OLIVE)
            p.set(x1, -1, z, FLOOR)
        for z in (d0 - 1, d1 + 1):
            for y in range(0, 5):
                p.set(x1, y, z, 'yellow_concrete' if y % 2 == 0 else 'black_concrete')
        sign_wall(p, x1 + 1, 6, (z0 + z1) // 2, 'east', ['', 'HALLE %d' % (i + 1)], 'white')
        p.set(x0 + 1, 0, z0 + 1, 'smithing_table')
        p.set(x0 + 1, 0, z1 - 1, 'chest', {'facing': 'east'})
        p.set(x0 + 1, 0, z0 + 2, 'barrel', {'facing': 'up'})
        for y in range(4, H):
            p.set(x0 + 6, y, (z0 + z1) // 2, 'chain', {'axis': 'y'})
        p.set(x0 + 6, 3, (z0 + z1) // 2, 'lightning_rod', {'facing': 'down'})
    # the helicopter pad, its windsock and fuel drums
    a, b, c, d = OUTPOST_PAD
    helipad_marking(p, a, b, c, d)
    windsock(p, c + 3, b + 1, (0, 1))
    for z in range(b + 4, d, 2):
        p.set(c + 3, 0, z, OLIVE)
        p.set(c + 3, 1, z, 'iron_trapdoor', {'facing': 'north', 'half': 'bottom'})
    sign_wall(p, c + 2, 1, b + 4, 'west', ['TREIBSTOFF', 'JP-8'])
    # the barracks: bunks along the back wall, lockers, a mess table; the signals corner with the radio
    x0, z0, x1, z1 = OUTPOST_BARRACKS
    win = [(x, 2, z0) for x in range(x0 + 3, x1 - 1, 4)] + [(x, 2, z1) for x in range(x0 + 3, x1 - 1, 4)]
    top = concrete_building(p, x0, z0, x1, z1, 4, win, [(x, (z0 + z1) // 2) for x in range(x0 + 3, x1, 5)])
    steel_door(p, x0, (z0 + z1) // 2, 'west')
    for x in range(x0 + 2, x1 - 5, 2):                     # bunks: beds two by two along the back wall
        p.set(x, 0, z1 - 1, 'green_bed', {'facing': 'south', 'part': 'head'})
        p.set(x, 0, z1 - 2, 'green_bed', {'facing': 'south', 'part': 'foot'})
        p.set(x + 1, 0, z1 - 1, 'barrel', {'facing': 'up'})
    for x in range(x0 + 3, x0 + 9):                        # the mess table
        p.set(x, 0, z0 + 3, 'spruce_slab', {'type': 'top'})
    for x in range(x0 + 3, x0 + 9, 2):
        p.set(x, 0, z0 + 2, 'spruce_stairs', {'facing': 'south'})
        p.set(x, 0, z0 + 4, 'spruce_stairs', {'facing': 'north'})
    rx, ry, rz = OUTPOST_RADIO
    p.set(rx, ry, rz, M('outpost_radio'), {'facing': 'west'})
    p.set(rx, 0, rz - 1, 'spruce_slab', {'type': 'top'})
    p.set(rx, 0, rz - 2, 'spruce_slab', {'type': 'top'})
    for y in (1, 2):
        p.set(x1 - 1, y, z0 + 1, M('situation_board'), {'facing': 'west'})
    p.set(rx - 1, 0, rz - 1, 'spruce_stairs', {'facing': 'east'})
    # the aid corner: a cot, a medicine cabinet, a red cross on the wall
    ma, mb, mc, md = OUTPOST_MEDIC
    p.set(ma + 1, 0, mb, 'white_bed', {'facing': 'north', 'part': 'head'})
    p.set(ma + 1, 0, mb + 1, 'white_bed', {'facing': 'north', 'part': 'foot'})
    p.set(ma, 0, mb, 'brewing_stand')
    p.set(mc, 0, mb, 'white_shulker_box', {'facing': 'up'})
    p.set(ma + 1, 2, mb - 1, 'red_concrete')
    p.set(ma, 2, mb - 1, 'red_concrete')
    p.set(mc, 2, mb - 1, 'red_concrete')
    p.set(ma + 1, 1, mb - 1, 'red_concrete')
    p.set(ma + 1, 3, mb - 1, 'red_concrete')
    sign_wall(p, x0 - 1, 2, (z0 + z1) // 2 + 2, 'west', ['UNTERKUNFT', '', 'Funkstelle'], 'black')
    mx, mz = x0 + 1, z0 + 1                                 # the aerial: up from the corner by the door, through the roof
    for y in range(0, top + 7):
        p.set(mx, y, mz, 'iron_bars')
    p.set(mx, top + 7, mz, 'lightning_rod', {'facing': 'up'})
    roof_unit(p, x0 + 4, top + 1, z0 + 4)
    # the supply yard: diesel drums and ammunition crates under a tarp roof, ready to go to the base
    for x in range(5, 19, 2):
        for z in (45, 47):
            p.set(x, 0, z, OLIVE)
            p.set(x, 1, z, 'iron_trapdoor', {'facing': 'north', 'half': 'bottom'})
    for x in range(5, 19, 3):
        p.set(x, 0, 50, 'barrel', {'facing': 'up'})
        p.set(x + 1, 0, 50, 'chest', {'facing': 'north'})
    for x in range(4, 20):
        p.set(x, 3, 44, TIN_SLAB, {'type': 'bottom'})
        p.set(x, 3, 51, TIN_SLAB, {'type': 'bottom'})
    for x in (4, 19):
        for z in (44, 51):
            for y in range(0, 3):
                p.set(x, y, z, POST, {'axis': 'y'})
    sign_wall(p, 12, 2, 43, 'north', ['NACHSCHUB', 'Diesel / Munition', '', 'zur Basis'])
    # the flag in the middle, lamps along the road
    fx, fz = gx + 5, 26
    p.set(fx, -1, fz, 'polished_andesite')
    for y in range(0, 7):
        p.set(fx, y, fz, 'iron_bars')
    p.set(fx, 6, fz + 1, 'blue_wool')
    p.set(fx, 5, fz + 1, 'blue_wool')
    p.set(fx, 6, fz + 2, 'white_wool')
    p.set(fx, 5, fz + 2, 'blue_wool')
    for z in (10, 24, 40):
        for x in (gx - 3, gx + 3):
            for y in range(0, 4):
                p.set(x, y, z, 'iron_bars')
            p.set(x, 4, z, 'lantern')
    return p


if __name__ == '__main__':
    blocks()
    for piece in (core_ground(), core_perimeter(), core_ecp(), hq(), motor_pool(), barracks(), motor_pool(2), barracks(2),
                  helipads(), helipads_service(), airfield(), airfield(2), vehicle_park(), depot(), ammo(), medical(),
                  retrofit(), retrofit2(), power(), range_(), strip_silo_area(refinery()), factory(), retrofit3(), retrofit3('ammo'),
                  retrofit3('depot'), retrofit3('power'), retrofit3('park'),
                  defense('defense_mg_1'), defense('defense_at_1'), defense('defense_cram_1'), defense('defense_sam_1'),
                  defense('defense_flank_1'), defense('defense_airfield_1'), silo(), outpost()):
        print(piece.name, piece.save(), 'blocks')
    plan()
