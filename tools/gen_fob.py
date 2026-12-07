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
W, D = 190, 165                       # whole plan, airfield included
CORE = (25, 0, 165, 84)               # x0, z0, x1, z1 (end exclusive): the part levelled when the base is founded
AIRFIELD = (0, 84, 190, 165)          # reserved, levelled when the airfield is built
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
AIRFIELD_PLAN = {
    'hangars': [(x, 87, x + 17, 103) for x in (20, 42, 64, 116, 138, 160)],   # 16 inside: every jet fits
    'tower': (103, 87, 111, 96),
    'apron': (15, 104, 175, 113),
    'taxiway': (12, 117, 178, 122),
    'runway': (10, 132, 180, 146),        # 171 x 15; the longest take-off roll is about 26 blocks
    'fence': (3, 85, 186, 158),
    'back_gate': (90, 79, 100, 79),
}


# ------------------------------------------------------------------ sparse piece
class Piece:
    CONNECTS = ('fence', 'iron_bars', 'pane', '_wall', 'chain_link')

    def __init__(self, name, seed=1):
        self.name = name
        self.blocks = {}
        self.nbt = {}
        self.rnd = random.Random(seed)

    def set(self, x, y, z, name, props=None, nbt=None):
        assert 0 <= x < W and 0 <= z < D and -12 <= y < 60, (self.name, x, y, z, name)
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
                'flower_pot', 'barrel', 'end_rod', 'campfire', 'fob_command')
        return not any(k in n for k in soft)

    def connect(self):
        dirs = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
        for (x, y, z), (name, props) in list(self.blocks.items()):
            if not (name.endswith('_wall') or any(k in name for k in ('fence', 'iron_bars', 'pane', 'chain_link'))) \
                    or 'fence_gate' in name:
                continue
            links = {}
            for d, (dx, dz) in dirs.items():
                n = self.get(x + dx, y, z + dz)
                if n is None:
                    ok = False
                elif name.endswith('_fence'):
                    ok = (n.endswith('_fence') or 'fence_gate' in n) or self.solid(n)
                else:
                    ok = any(k in n for k in ('iron_bars', 'pane', 'chain_link')) or n.endswith('_wall') or self.solid(n)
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
        with gzip.open(os.path.join(DATA, self.name + '.json.gz'), 'wt', encoding='utf-8') as f:
            json.dump({'palette': palette, 'blocks': flat, 'nbt': nbts}, f, separators=(',', ':'))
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


def sign_nbt(lines, color='black'):
    msgs = ['{"text":"%s"}' % l for l in (lines + ['', '', '', ''])[:4]]
    return ('{front_text:{messages:[%s],color:"%s",has_glowing_text:0b},back_text:{messages:[\'""\',\'""\',\'""\',\'""\'],'
            'color:"black",has_glowing_text:0b},is_waxed:1b}') % (','.join("'%s'" % m for m in msgs), color)


def guard_tower(p, x0, z0, ladder_side='south'):
    """Timber guard tower on a 5x5 footprint: four posts, a platform 5 m up, sandbagged parapet, open firing band,
    corner posts carrying a corrugated roof with an overhang, a ladder up one leg, a searchlight on the rail."""
    x1, z1 = x0 + 4, z0 + 4
    for x in (x0, x1):
        for z in (z0, z1):
            for y in range(0, 9):
                p.set(x, y, z, POST, {'axis': 'y'})
    # cross bracing low on two sides (spruce fences make it look like timber struts)
    for x in range(x0 + 1, x1):
        for z in (z0, z1):
            p.set(x, 2, z, 'spruce_fence')
    for z in range(z0 + 1, z1):
        for x in (x0, x1):
            p.set(x, 2, z, 'spruce_fence')
    # platform and parapet: plywood skirt below, sandbags on the floor's edge
    p.fill(x0, 5, z0, x1, 5, z1, 'spruce_planks')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                if not (x in (x0, x1) and z in (z0, z1)):
                    p.set(x, 6, z, SANDBAGS)
                    p.set(x, 4, z, PLY)
    # ladder on the inner face (towards the base), through a hatch in the floor
    if ladder_side == 'south':
        lx, lz, face = x0 + 2, z1 + 1, 'south'
        hole = (x0 + 2, 5, z1)
    elif ladder_side == 'north':
        lx, lz, face = x0 + 2, z0 - 1, 'north'
        hole = (x0 + 2, 5, z0)
    elif ladder_side == 'east':
        lx, lz, face = x1 + 1, z0 + 2, 'east'
        hole = (x1, 5, z0 + 2)
    else:
        lx, lz, face = x0 - 1, z0 + 2, 'west'
        hole = (x0, 5, z0 + 2)
    # the ladder hangs on a plank stringer just outside the tower
    for y in range(0, 7):
        p.set(lx, y, lz, 'ladder', {'facing': face})
    bx, bz = hole[0], hole[2]
    for y in range(0, 5):
        p.set(bx, y, bz, 'spruce_planks')
    p.set(bx, 6, bz, 'air')
    # roof: a corrugated deck one block wider all round
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            p.set(x, 9, z, TIN_SLAB, {'type': 'bottom'})
    p.set(x0 + 2, 8, z0 + 2, 'lantern', {'hanging': 'true'})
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
    """Roads: the asphalt main road from the gate to the flight line, the gravel cross road between the rows of
    plots, the patrol track inside the fence; the plot corners marked with stakes."""
    p = Piece('core_ground', 3)
    x0, z0, x1, z1 = CORE
    road_end = FENCE['z1'] - 6                            # T-junction with the back patrol track, inside the wire
    for z in range(z0, road_end + 1):
        for x in range(GATE_X - 3, GATE_X + 4):
            p.set(x, -1, z, ASPHALT)
        for x in (GATE_X - 4, GATE_X + 4):
            p.set(x, -1, z, p.pick(GRAVEL[:2]))
    # centre line, dashed
    for z in range(z0 + 1, road_end - 6, 4):
        p.set(GATE_X, -1, z, M('asphalt_line'))
        p.set(GATE_X, -1, z + 1, M('asphalt_line'))
    for z in range(33, 38):
        for x in range(35, 156):
            if abs(x - GATE_X) > 4:
                p.set(x, -1, z, p.pick(GRAVEL))
    f = FENCE
    for z in range(f['z0'] + 6, f['z1'] - 5):          # patrol track along the sides and the back
        for x in (f['x0'] + 6, f['x0'] + 7, f['x1'] - 7, f['x1'] - 6):
            p.set(x, -1, z, p.pick(GRAVEL))
    for x in range(f['x0'] + 6, f['x1'] - 5):
        for z in (f['z1'] - 7, f['z1'] - 6):
            if abs(x - GATE_X) > 4:
                p.set(x, -1, z, p.pick(GRAVEL))
    # worn ground: tracks and bare patches where vehicles turn and men walk
    fx0, fz0, fx1, fz1 = FENCE['x0'] + 1, FENCE['z0'] + 1, FENCE['x1'] - 1, FENCE['z1'] - 1
    for x in range(fx0, fx1 + 1):
        for z in range(fz0, fz1 + 1):
            if (x, -1, z) in p.blocks:
                continue
            n = value_noise(x / 7.0, z / 7.0, 5) * 0.7 + value_noise(x / 2.5, z / 2.5, 6) * 0.3
            near_road = abs(x - GATE_X) <= 7 or 31 <= z <= 39
            if n > (0.58 if near_road else 0.7):
                p.set(x, -1, z, 'coarse_dirt' if n < 0.75 else 'gravel')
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
    # gate posts: concrete, a lamp on top
    for x in (GATE_X - 6, GATE_X + 6):
        for y in range(0, 3):
            p.set(x, y, za, 'smooth_stone')
        p.set(x, 3, za, 'lantern')
    # HESCO wall along the front, two cells high, just inside the fence
    for x in range(xa + 1, xb):
        if abs(x - GATE_X) > 10:
            p.set(x, 0, za + 2, HESCO)
            p.set(x, 1, za + 2, HESCO)
    # guard towers
    towers = [((xa + 1, za + 1), 'south'), ((xb - 5, za + 1), 'south'), ((xa + 1, zb - 5), 'north'),
              ((xb - 5, zb - 5), 'north'), ((xa + 1, 40), 'east'), ((xb - 5, 40), 'west'),
              ((GATE_X - 11, za + 1), 'south'), ((GATE_X + 7, za + 1), 'south')]
    for (x, z), side in towers:
        guard_tower(p, x, z, side)
    # fighting positions between the towers, just behind the fence
    for z in (22, 60):
        fighting_position(p, xa + 1, z - 2, xa + 3, z + 2, 'west')
        fighting_position(p, xb - 3, z - 2, xb - 1, z + 2, 'east')
    for x in (60, 130):
        fighting_position(p, x - 2, zb - 3, x + 2, zb - 1, 'south')
    return p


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
    # guard booth: plywood on a concrete pad, windows all round, sandbags in front, a flat tin roof
    bx0, bz0 = GATE_X + 5, za + 6
    p.fill(bx0, -1, bz0, bx0 + 3, -1, bz0 + 3, 'smooth_stone')
    for y in (0, 1, 2):
        for x in range(bx0, bx0 + 4):
            for z in range(bz0, bz0 + 4):
                edge = x in (bx0, bx0 + 3) or z in (bz0, bz0 + 3)
                p.set(x, y, z, PLY if edge else 'air')
    for z in (bz0 + 1, bz0 + 2):
        p.set(bx0, 1, z, 'glass_pane')
        p.set(bx0 + 3, 1, z, 'glass_pane')
    p.set(bx0 + 1, 1, bz0, 'glass_pane')
    p.set(bx0 + 2, 1, bz0, 'glass_pane')
    p.set(bx0 + 2, 0, bz0 + 3, 'spruce_door', {'half': 'lower', 'facing': 'north', 'hinge': 'left'})
    p.set(bx0 + 2, 1, bz0 + 3, 'spruce_door', {'half': 'upper', 'facing': 'north', 'hinge': 'left'})
    p.fill(bx0 - 1, 3, bz0 - 1, bx0 + 4, 3, bz0 + 4, TIN_SLAB, {'type': 'bottom'})
    p.set(bx0 + 1, 0, bz0 + 1, 'spruce_stairs', {'facing': 'east'})
    p.set(bx0 + 1, 2, bz0 + 2, 'lantern', {'hanging': 'true'})
    for z in range(bz0 - 1, bz0 + 5):
        p.set(bx0 - 1, 0, z, SANDBAGS)
    p.set(bx0 - 1, 1, bz0 - 1, SANDBAGS)
    p.set(bx0 - 1, 1, bz0 + 4, SANDBAGS)
    # drop arm across the road at the booth, hinge post on the booth side, rest post opposite
    zb = bz0 + 1
    p.set(GATE_X + 4, 0, zb, 'polished_andesite')
    p.set(GATE_X + 4, 1, zb, 'stone_brick_wall')
    for x in range(GATE_X - 3, GATE_X + 4):
        p.set(x, 1, zb, 'end_rod', {'facing': 'west'})
    p.set(GATE_X - 4, 0, zb, 'stone_brick_wall')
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


def hq(level=1):
    """Gefechtsstand (tactical operations centre): a long plywood SEA hut inside a HESCO enclosure, the situation
    table in the middle, desks with screens along the walls, the drone terminal, a generator with fuel drums,
    antenna masts, a flag pole at the entrance, a sandbag blast wall in front of the door."""
    p = Piece('hq_%d' % level, 7)
    X0, Z0, X1, Z1 = PLOTS['hq']
    # yard: gravel inside the HESCO, a path to the road
    for x in range(X0 + 1, X1):
        for z in range(Z0 + 1, Z1):
            p.set(x, -1, z, p.pick(GRAVEL))
    for x in range(X0 - 1, X0 + 3):
        for z in range(Z0 + 8, Z0 + 12):
            p.set(x, -1, z, 'dirt_path')
    hesco_ring(p, X0 + 1, Z0 + 1, X1 - 1, Z1 - 1, gaps=(lambda x, z: x == X0 + 1 and Z0 + 8 <= z <= Z0 + 11,))
    # the hut: 16 x 11, door in the west wall facing the road
    hx0, hz0, hx1, hz1 = X0 + 5, Z0 + 4, X0 + 20, Z0 + 14
    win = [(x, 1, hz0) for x in (hx0 + 3, hx0 + 7, hx0 + 11)] + [(x, 1, hz1) for x in (hx0 + 3, hx0 + 7, hx0 + 11)]
    top = sea_hut(p, hx0, hz0, hx1, hz1, (hx0, hz0 + 6, 'west'), win)
    # shutters over the windows (propped open)
    for (x, y, z) in win:
        p.set(x, y + 1, z + (-1 if z == hz0 else 1), 'spruce_trapdoor',
              {'facing': 'north' if z == hz0 else 'south', 'half': 'top', 'open': 'false'})
    # blast wall: sandbags two high in front of the door, open at both ends
    for z in range(hz0 + 4, hz0 + 9):
        p.set(hx0 - 3, 0, z, SANDBAGS)
        p.set(hx0 - 3, 1, z, SANDBAGS)
    # inside: the situation table in the middle, desks with screens along the long walls, the drone terminal
    cx, cz = (hx0 + hx1) // 2, (hz0 + hz1) // 2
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
    # lights hanging from the ridge
    for x in (hx0 + 4, cx, hx1 - 4):
        p.set(x, top, cz, 'chain', {'axis': 'y'})
        p.set(x, top - 1, cz, 'lantern', {'hanging': 'true'})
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
    antenna_mast(p, X1 - 3, Z1 - 3, 12)
    antenna_mast(p, X1 - 3, Z0 + 3, 9)
    p.set(hx0 + 2, top + 2, hz0 + 3, 'lightning_rod', {'facing': 'up'})
    # flag pole at the entrance
    for y in range(0, 9):
        p.set(X0 + 3, y, Z0 + 7, 'iron_bars')
    p.set(X0 + 3, 9, Z0 + 7, 'lightning_rod', {'facing': 'up'})
    p.set(X0 + 4, 8, Z0 + 7, 'green_wall_banner', {'facing': 'east'})
    # sign
    p.set(X0 + 2, 0, Z0 + 12, 'spruce_sign', {'rotation': '4'}, sign_nbt(['GEFECHTS-', 'STAND', '', 'TOC']))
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


def blocks():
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
    # the planner
    gi.save_tex('fob_planner', planner_icon())
    gi.wjson('models/item/fob_planner.json', {'parent': 'minecraft:item/generated',
                                              'textures': {'layer0': f'{MOD}:item/fob_planner'}})


def plan():
    pieces = {
        'found': ['core_ground', 'core_perimeter', 'core_ecp', 'hq_1'],
    }
    out = {'size': [W, D], 'blend': BLEND, 'gate': [GATE_X, 0],
           'zones': {'core': list(CORE), 'airfield': list(AIRFIELD)},
           'plots': {k: list(v) for k, v in PLOTS.items()}, 'stages': pieces,
           'airfield_plan': AIRFIELD_PLAN}
    os.makedirs(DATA, exist_ok=True)
    with open(os.path.join(DATA, 'plan.json'), 'w') as f:
        json.dump(out, f, indent=1)


if __name__ == '__main__':
    blocks()
    for piece in (core_ground(), core_perimeter(), core_ecp(), hq()):
        print(piece.name, piece.save(), 'blocks')
    plan()
