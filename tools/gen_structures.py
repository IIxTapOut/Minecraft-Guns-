#!/usr/bin/env python3
"""Military structures (mercenary camp, road checkpoint, bunker) as structure NBT plus their worldgen JSON.

Blocks are placed into a sparse voxel map; positions that are never set become structure void, so the
surrounding terrain stays. Fence/bar/wall connections are computed here because jigsaw pieces are
placed with a known shape (no neighbour updates).
"""
import gzip, json, math, os, random, struct

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'modernarms')
MOD = 'modernarms'
DATA_VERSION = 3955  # 1.21.1


# ------------------------------------------------------------------ minimal typed NBT writer
class Byte(int): pass
class Float(float): pass


def _payload(v):
    if isinstance(v, bool) or isinstance(v, Byte):
        return 1, struct.pack('>b', int(v))
    if isinstance(v, int):
        return 3, struct.pack('>i', v)
    if isinstance(v, Float):
        return 5, struct.pack('>f', v)
    if isinstance(v, float):
        return 6, struct.pack('>d', v)
    if isinstance(v, str):
        b = v.encode('utf-8')
        return 8, struct.pack('>H', len(b)) + b
    if isinstance(v, list):
        items = [_payload(x) for x in v]
        tid = items[0][0] if items else 0
        return 9, bytes([tid]) + struct.pack('>i', len(items)) + b''.join(p for _, p in items)
    if isinstance(v, dict):
        out = b''
        for k, x in v.items():
            t, p = _payload(x)
            kb = k.encode('utf-8')
            out += bytes([t]) + struct.pack('>H', len(kb)) + kb + p
        return 10, out + b'\x00'
    raise TypeError(v)


def write_nbt(path, root):
    _, p = _payload(root)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.open(path, 'wb') as f:
        f.write(b'\x0a\x00\x00' + p)


# ------------------------------------------------------------------ voxel builder
NON_SOLID = ('air', 'ladder', 'lantern', 'torch', 'carpet', 'door', 'trapdoor', 'bed', 'chest', 'campfire',
             'banner', 'end_rod', 'sign', 'button', 'pressure_plate', 'slab', 'stairs', 'vine', 'lightning_rod',
             'grass', 'flower', 'hay', 'fence_gate', 'barrel', 'gunsmith_table', 'composter', 'cauldron')
CONNECTS = ('fence', 'iron_bars', 'pane', '_wall')


def is_solid(name):
    return name is not None and not any(k in name for k in NON_SOLID) and not any(k in name for k in CONNECTS)


class Template:
    def __init__(self, w, h, d, seed):
        self.w, self.h, self.d = w, h, d
        self.blocks = {}
        self.entities = []
        self.rnd = random.Random(seed)

    def set(self, x, y, z, name, props=None, nbt=None):
        assert 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d, (x, y, z, name)
        if ':' not in name: name = 'minecraft:' + name
        self.blocks[(x, y, z)] = (name, dict(props or {}), nbt)

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def fill(self, x0, y0, z0, x1, y1, z1, name, props=None):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, self.pick(name) if isinstance(name, list) else name, props)

    def pick(self, weighted):
        """weighted: list of (name, weight)"""
        r = self.rnd.uniform(0, sum(w for _, w in weighted))
        for n, w in weighted:
            r -= w
            if r <= 0: return n
        return weighted[-1][0]

    def mob(self, x, y, z, entity, yaw=0.0, extra=None):
        nbt = {'id': entity, 'Rotation': [Float(yaw), Float(0.0)], 'PersistenceRequired': Byte(1)}
        nbt.update(extra or {})
        self.entities.append({'pos': [x + 0.5, float(y), z + 0.5], 'blockPos': [x, y, z], 'nbt': nbt})

    def container(self, x, y, z, name, loot, props=None):
        bid = 'minecraft:barrel' if 'barrel' in name else 'minecraft:chest'
        self.set(x, y, z, name, props, {'id': bid, 'LootTable': loot})

    def connect(self):
        dirs = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
        for (x, y, z), (name, props, nbt) in list(self.blocks.items()):
            if not any(k in name for k in CONNECTS): continue
            links = {}
            for d, (dx, dz) in dirs.items():
                n = self.get(x + dx, y, z + dz)
                if n is None: ok = False
                elif 'fence' in name: ok = ('fence' in n and ('nether' in n) == ('nether' in name)) or is_solid(n)
                else: ok = any(k in n for k in ('iron_bars', 'pane', '_wall')) or is_solid(n)
                links[d] = ok
            if name.endswith('_wall'):
                for d, ok in links.items(): props[d] = 'low' if ok else 'none'
                straight = (links['north'] and links['south'] and not links['east'] and not links['west']) or \
                           (links['east'] and links['west'] and not links['north'] and not links['south'])
                props['up'] = 'false' if straight and self.get(x, y + 1, z) is None else 'true'
            else:
                for d, ok in links.items(): props[d] = 'true' if ok else 'false'

    def save(self, name, style=None):
        self.connect()
        palette, index, blocks = [], {}, []
        for (x, y, z), (bname, props, nbt) in sorted(self.blocks.items(), key=lambda kv: (kv[0][1], kv[0][2], kv[0][0])):
            bname = restyle(bname, style)
            key = (bname, tuple(sorted(props.items())))
            if key not in index:
                index[key] = len(palette)
                e = {'Name': bname}
                if props: e['Properties'] = {k: str(v) for k, v in props.items()}
                palette.append(e)
            b = {'pos': [x, y, z], 'state': index[key]}
            if nbt: b['nbt'] = nbt
            blocks.append(b)
        root = {'DataVersion': DATA_VERSION, 'size': [self.w, self.h, self.d], 'palette': palette,
                'blocks': blocks, 'entities': self.entities}
        write_nbt(os.path.join(DATA, 'structure', name + '.nbt'), root)
        return len(blocks)

    def ascii(self, y):
        rows = []
        for z in range(self.d):
            row = ''
            for x in range(self.w):
                n = self.get(x, y, z)
                row += '.' if n is None else ' ' if n.endswith('air') else n.split(':')[1][0].upper()
            rows.append(row)
        return '\n'.join(rows)


# the look of a camp or base by its land: the same layout, other wood, cloth and ground
STYLES = {
    'desert': {'ground': {'gravel': 'sand', 'packed_mud': 'smooth_sandstone', 'dirt_path': 'sandstone', 'mud': 'sand',
                          'coarse_dirt': 'red_sand'},
               'blocks': {'green_terracotta': 'white_terracotta', 'green_bed': 'yellow_bed', 'gray_concrete': 'cut_sandstone',
                          'light_gray_concrete': 'smooth_sandstone', 'andesite': 'sandstone', 'hay_block': 'hay_block',
                          'cyan_terracotta': 'orange_terracotta', 'green_wool': 'smooth_sandstone',
                          'moss_block': 'brown_terracotta'},
               'wood': ('spruce_', 'birch_')},
    'snow': {'ground': {'gravel': 'snow_block', 'packed_mud': 'gravel', 'dirt_path': 'gravel', 'mud': 'snow_block',
                        'coarse_dirt': 'gravel'},
             'blocks': {'green_terracotta': 'white_wool', 'brown_terracotta': 'light_gray_wool', 'green_bed': 'white_bed',
                        'green_wool': 'white_wool', 'moss_block': 'snow_block'},
             'wood': ('spruce_', 'dark_oak_')},
}


def restyle(name, style):
    if not style or not name.startswith('minecraft:'):
        return name
    st, n = STYLES[style], name[len('minecraft:'):]
    if n in st['ground']:
        n = st['ground'][n]
    elif n in st['blocks']:
        n = st['blocks'][n]
    elif st['wood'][0] in n:
        n = n.replace(*st['wood'])
    return 'minecraft:' + n


def loot(n):
    return f'{MOD}:chests/{n}'


SANDBAGS = f'{MOD}:sandbags'
GUNSMITH = f'{MOD}:gunsmith_table'


# ------------------------------------------------------------------ mercenary camp
def camp():
    t = Template(19, 10, 19, seed=1)
    c = 9
    inside = lambda x, z, r=8.6: (x - c) ** 2 + (z - c) ** 2 <= r * r
    for x in range(19):
        for z in range(19):
            if not inside(x, z): continue
            t.set(x, 0, z, t.pick([('dirt_path', 4), ('gravel', 2), ('packed_mud', 2), ('mud', 0.5)]))
            for y in range(1, 7): t.set(x, y, z, 'air')
    # sandbag ring with gaps for the north and south entrances, higher at the fighting positions
    for a in range(0, 360, 4):
        x = round(c + 8.2 * math.cos(math.radians(a)))
        z = round(c + 8.2 * math.sin(math.radians(a)))
        if abs(x - c) <= 1: continue
        t.set(x, 1, z, SANDBAGS)
        if 30 < a % 90 < 60: t.set(x, 2, z, SANDBAGS)

    def tent(x0, z0, z1, closed_back=True):
        cloth = [('green_terracotta', 5), ('brown_terracotta', 1)]
        for z in range(z0, z1 + 1):
            for x, y in ((x0, 1), (x0 + 4, 1), (x0 + 1, 2), (x0 + 3, 2), (x0 + 2, 3)):
                t.set(x, y, z, t.pick(cloth))
        if closed_back:
            t.fill(x0 + 1, 1, z1, x0 + 3, 1, z1, cloth)
            t.set(x0 + 2, 2, z1, t.pick(cloth))
        t.set(x0 + 2, 2, z0 + 3, 'lantern', {'hanging': 'true'})

    # barracks tent (west) with two cots and a footlocker
    tent(2, 4, 10)
    for x in (3, 5):
        t.set(x, 1, 9, 'green_bed', {'part': 'head', 'facing': 'south'})
        t.set(x, 1, 8, 'green_bed', {'part': 'foot', 'facing': 'south'})
    t.container(4, 1, 9, 'chest', loot('military_camp'), {'facing': 'north'})
    # command tent (east): gunsmith bench and supplies
    tent(12, 4, 10)
    t.set(14, 1, 9, GUNSMITH, {'facing': 'north'})
    t.container(13, 1, 9, 'barrel', loot('military_camp'), {'facing': 'up'})
    t.set(15, 1, 9, 'barrel', {'facing': 'up'})
    t.set(15, 1, 5, 'crafting_table')
    # campfire with log benches
    t.set(c, 1, c + 2, 'campfire', {'lit': 'true'})
    for z in (c + 1, c + 2, c + 3):
        t.set(c - 2, 1, z, 'stripped_spruce_log', {'axis': 'z'})
        t.set(c + 2, 1, z, 'stripped_spruce_log', {'axis': 'z'})
    # watch tower (south-east)
    tx, tz = 12, 13
    for dx in (0, 2):
        for dz in (0, 2):
            t.fill(tx + dx, 1, tz + dz, tx + dx, 7, tz + dz, 'spruce_log')
    t.fill(tx + 1, 1, tz, tx + 1, 4, tz, 'spruce_planks')
    t.fill(tx, 5, tz, tx + 2, 5, tz + 2, 'spruce_planks')
    for y in range(1, 6):
        t.set(tx + 1, y, tz - 1, 'ladder', {'facing': 'north'})
    for x, z in ((tx + 1, tz + 2), (tx, tz + 1), (tx + 2, tz + 1)):
        t.set(x, 6, z, 'spruce_fence')
    t.fill(tx, 8, tz, tx + 2, 8, tz + 2, 'spruce_slab')
    for x in range(tx, tx + 3):
        for z in range(tz, tz + 3):
            for y in (7, 9):
                if t.get(x, y, z) is None: t.set(x, y, z, 'air')
            if t.get(x, 6, z) is None: t.set(x, 6, z, 'air')
    t.set(tx + 1, 7, tz + 1, 'lantern', {'hanging': 'true'})
    # supply crates and a flag
    t.container(3, 1, 13, 'barrel', loot('military_camp'), {'facing': 'up'})
    t.set(4, 1, 13, 'barrel', {'facing': 'up'})
    t.set(3, 2, 13, 'barrel', {'facing': 'up'})
    t.set(3, 1, 14, 'spruce_planks')
    t.set(4, 1, 14, 'hay_block')
    t.fill(c, 1, 3, c, 5, 3, 'spruce_fence')
    t.set(c, 6, 3, 'black_banner', {'rotation': '0'})
    for x, z in ((7, 6), (11, 6), (6, 14)):
        t.set(x, 1, z, 'spruce_fence')
        t.set(x, 2, z, 'lantern')
    # garrison
    t.mob(c, 1, c + 5, f'{MOD}:mercenary', 0)
    t.mob(c - 1, 1, 6, f'{MOD}:mercenary', 180)
    t.mob(tx + 1, 6, tz + 1, f'{MOD}:mercenary', 180)
    t.mob(15, 1, 7, f'{MOD}:mercenary', 90)
    return t


# ------------------------------------------------------------------ road checkpoint
def checkpoint():
    t = Template(16, 8, 13, seed=2)
    for x in range(16):
        for z in range(13):
            road = 4 <= x <= 9
            if road or (10 <= x <= 15 and 2 <= z <= 10) or (0 <= x <= 3 and (z <= 3 or z >= 9)):
                t.set(x, 0, z, t.pick([('dirt_path', 5), ('gravel', 2), ('packed_mud', 1)]) if road else
                      t.pick([('gravel', 2), ('packed_mud', 2), ('dirt_path', 1)]))
                for y in range(1, 6): t.set(x, y, z, 'air')
    # boom barrier across the road: hinge post, white pole, rest post
    t.set(3, 1, 6, 'polished_andesite')
    t.set(3, 2, 6, 'stone_brick_wall')
    t.set(3, 3, 6, 'air')
    for x in range(4, 10):
        t.set(x, 2, 6, 'end_rod', {'facing': 'east'})
    t.set(10, 1, 6, 'stone_brick_wall')
    t.set(2, 1, 4, 'spruce_sign', {'rotation': '8'}, {
        'id': 'minecraft:sign', 'is_waxed': Byte(1),
        'front_text': {'messages': ['""', '{"text":"HALT"}', '{"text":"STOP"}', '""'], 'color': 'red', 'has_glowing_text': Byte(0)},
        'back_text': {'messages': ['""', '""', '""', '""'], 'color': 'black', 'has_glowing_text': Byte(0)}})
    # guard hut
    wall = [('light_gray_concrete', 6), ('andesite', 1)]
    x0, x1, z0, z1 = 11, 15, 3, 8
    t.fill(x0, 0, z0, x1, 0, z1, 'polished_andesite')
    for y in (1, 2, 3):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                t.set(x, y, z, t.pick(wall) if edge else 'air')
    for z in (4, 5, 6, 7):
        t.set(x0, 2, z, 'glass_pane')
    t.set(13, 2, z0, 'glass_pane')
    t.set(13, 2, z1, 'glass_pane')
    t.set(x1, 2, 5, 'glass_pane')
    t.set(12, 1, z1, 'spruce_door', {'half': 'lower', 'facing': 'north', 'hinge': 'left'})
    t.set(12, 2, z1, 'spruce_door', {'half': 'upper', 'facing': 'north', 'hinge': 'left'})
    t.fill(x0 - 1, 4, z0 - 1, x1, 4, z1 + 1, 'smooth_stone_slab')
    t.container(14, 1, 4, 'chest', loot('checkpoint'), {'facing': 'west'})
    t.container(14, 1, 7, 'barrel', loot('checkpoint'), {'facing': 'up'})
    t.set(12, 1, 4, 'spruce_stairs', {'facing': 'west'})
    t.set(13, 3, 5, 'lantern', {'hanging': 'true'})
    # sandbag nests at the north end, a firing position at the south end
    for xs, zs in ((range(0, 4), 0), (range(10, 14), 0)):
        for x in xs:
            t.set(x, 1, zs, SANDBAGS)
            t.set(x, 2, zs, SANDBAGS)
    for x, z in ((0, 1), (3, 1), (0, 2), (10, 1), (13, 1)):
        t.set(x, 1, z, SANDBAGS)
    for x in range(0, 4):
        t.set(x, 1, 12, SANDBAGS)
    t.set(0, 1, 11, SANDBAGS)
    t.set(0, 1, 10, SANDBAGS)
    t.set(2, 1, 10, 'barrel', {'facing': 'up'})
    for x, z in ((3, 9), (10, 10)):
        t.set(x, 1, z, 'spruce_fence')
        t.set(x, 2, z, 'lantern')
    t.mob(6, 1, 5, f'{MOD}:mercenary', 0)
    t.mob(1, 1, 1, f'{MOD}:mercenary', 180)
    t.mob(12, 1, 1, f'{MOD}:mercenary', 180)
    t.mob(13, 1, 6, f'{MOD}:mercenary', 270)
    return t


# ------------------------------------------------------------------ bunker: pillbox above a buried two-room basement
BUNKER_GROUND = 5  # template layer that sits at ground level


def bunker():
    t = Template(15, 14, 15, seed=3)
    G = BUNKER_GROUND
    concrete = [('gray_concrete', 10), ('andesite', 1.5), ('cracked_stone_bricks', 0.6)]
    # basement shell 13x13, interior 11x11x3
    t.fill(1, 0, 1, 13, 4, 13, concrete)
    t.fill(2, 0, 2, 12, 0, 12, [('smooth_stone', 6), ('polished_andesite', 2)])
    t.fill(2, 1, 2, 12, 3, 12, 'air')
    # partition between armory (north) and barracks (south)
    t.fill(2, 1, 7, 12, 3, 7, concrete)
    t.fill(7, 1, 7, 7, 2, 7, 'air')
    # armory
    t.set(7, 1, 2, GUNSMITH, {'facing': 'south'})
    t.container(3, 1, 2, 'chest', loot('bunker'), {'facing': 'south'})
    t.container(11, 1, 2, 'chest', loot('bunker'), {'facing': 'south'})
    t.container(12, 1, 4, 'barrel', loot('bunker_ammo'), {'facing': 'up'})
    t.container(12, 1, 5, 'barrel', loot('bunker_ammo'), {'facing': 'up'})
    t.set(12, 2, 4, 'barrel', {'facing': 'up'})
    t.set(9, 1, 2, 'anvil', {'facing': 'east'})
    t.set(5, 1, 2, 'crafting_table')
    t.set(7, 3, 4, 'lantern', {'hanging': 'true'})
    # barracks: bunk beds, table, food
    for x in (2, 12):
        for y in (1, 2):
            t.set(x, y, 9, 'gray_bed', {'part': 'head', 'facing': 'north'})
            t.set(x, y, 10, 'gray_bed', {'part': 'foot', 'facing': 'north'})
            t.set(x, y, 11, 'gray_bed', {'part': 'foot', 'facing': 'south'})
            t.set(x, y, 12, 'gray_bed', {'part': 'head', 'facing': 'south'})
    t.set(7, 1, 10, 'spruce_fence')
    t.set(7, 2, 10, 'spruce_pressure_plate')
    t.set(6, 1, 10, 'spruce_stairs', {'facing': 'east'})
    t.set(8, 1, 10, 'spruce_stairs', {'facing': 'west'})
    t.container(10, 1, 12, 'barrel', loot('military_camp'), {'facing': 'up'})
    t.set(7, 3, 10, 'lantern', {'hanging': 'true'})
    for x, z in ((3, 4), (11, 4), (4, 10), (10, 10)):
        t.set(x, 3, z, 'lantern', {'hanging': 'true'})
    # ladder shaft from the armory up into the pillbox
    t.fill(4, 1, 5, 4, 3, 5, concrete)
    for y in range(1, G + 1):
        t.set(5, y, 5, 'ladder', {'facing': 'east'})
    # pillbox 7x7: floor at ground level, walls with firing slits, camouflaged roof
    t.fill(4, G, 4, 10, G, 10, concrete)
    t.set(5, G, 5, 'ladder', {'facing': 'east'})
    t.fill(4, G + 1, 4, 10, G + 3, 10, concrete)
    t.fill(5, G + 1, 5, 9, G + 3, 9, 'air')
    t.fill(4, G + 4, 4, 10, G + 4, 10, concrete)
    for i in (5, 7, 9):
        t.set(i, G + 2, 4, 'air')
        t.set(4, G + 2, i, 'air')
        t.set(10, G + 2, i, 'air')
    for i in (5, 9):
        t.set(i, G + 2, 10, 'air')
    t.set(7, G + 1, 10, 'iron_door', {'half': 'lower', 'facing': 'north', 'hinge': 'left'})
    t.set(7, G + 2, 10, 'iron_door', {'half': 'upper', 'facing': 'north', 'hinge': 'left'})
    t.set(8, G + 2, 11, 'stone_button', {'face': 'wall', 'facing': 'south'})
    t.set(8, G + 2, 9, 'stone_button', {'face': 'wall', 'facing': 'north'})
    t.set(7, G + 3, 7, 'lantern', {'hanging': 'true'})
    t.container(9, G + 1, 9, 'chest', loot('military_camp'), {'facing': 'west'})
    for x in range(4, 11):
        for z in range(4, 11):
            if t.rnd.random() < 0.85:
                t.set(x, G + 5, z, 'moss_block' if t.rnd.random() < 0.7 else 'grass_block')
                if t.rnd.random() < 0.35: t.set(x, G + 6, z, 'moss_carpet')
    for x in range(4, 11):
        if t.rnd.random() < 0.5 and x not in (7, 8):
            for y in range(G + 3, G + 1, -1):
                t.set(x, y, 11, 'vine', {'north': 'true'})
    # radio antenna
    t.fill(9, G + 5, 5, 9, G + 7, 5, 'iron_bars')
    t.set(9, G + 8, 5, 'lightning_rod')
    # sandbagged approach to the door
    for z in (11, 12):
        t.set(5, G + 1, z, SANDBAGS)
        t.set(9, G + 1, z, SANDBAGS)
    t.set(5, G + 2, 12, SANDBAGS)
    t.set(9, G + 2, 12, SANDBAGS)
    for x in range(5, 10):
        for z in (11, 12, 13):
            for y in (G + 1, G + 2, G + 3):
                if t.get(x, y, z) is None: t.set(x, y, z, 'air')
    # garrison
    t.mob(7, G + 1, 7, f'{MOD}:mercenary', 180)
    t.mob(9, 1, 4, f'{MOD}:mercenary', 90)
    t.mob(6, 1, 11, f'{MOD}:mercenary', 0)
    t.mob(9, 1, 9, f'{MOD}:mercenary', 270)
    return t


# ------------------------------------------------------------------ mercenary base: walled compound with guns and vehicles
BASE_COMMAND = f'{MOD}:base_command'


def base(layout=''):
    """The mercenary base. layout '' the plain one (two barracks tents); 'heli' a helipad for a light helicopter in
    place of the tents (one tent left beside it); 'shed' a vehicle shed under a camouflage roof for a light armoured
    vehicle in place of the ammunition dump."""
    W = 37
    t = Template(W, 12, W, seed=4)
    c = 18
    concrete = [('gray_concrete', 10), ('light_gray_concrete', 2), ('andesite', 1)]

    def vehicle(x, z, vid, yaw, ammo=None, fuel=0.0, xo=0.5, zo=0.5):
        nbt = {'id': f'{MOD}:{vid}', 'Rotation': [Float(yaw), Float(0.0)], 'Faction': 'mercenary', 'Fuel': Float(fuel),
               'Ammo': ammo or {}, 'Turret': Float(yaw)}
        t.entities.append({'pos': [x + xo, 1.0, z + zo], 'blockPos': [x, 1, z], 'nbt': nbt})

    def merc(x, y, z, yaw, role):
        t.mob(x, y, z, f'{MOD}:mercenary', yaw, {'Role': role})

    # ground: a packed yard, cleared up to the roofs
    for x in range(1, W - 1):
        for z in range(1, W - 1):
            t.set(x, 0, z, t.pick([('gravel', 4), ('packed_mud', 3), ('dirt_path', 3), ('coarse_dirt', 1)]))
            for y in range(1, 10): t.set(x, y, z, 'air')
    # perimeter: two sandbags high, a gate in the south wall, barbed wire in front
    gate = range(c - 2, c + 3)
    for i in range(1, W - 1):
        for x, z in ((i, 1), (i, W - 2), (1, i), (W - 2, i)):
            if z == W - 2 and x in gate: continue
            t.set(x, 1, z, SANDBAGS)
            t.set(x, 2, z, SANDBAGS)
            if (x + z) % 6 == 0: t.set(x, 3, z, SANDBAGS)
    for i in range(0, W):
        for x, z in ((i, 0), (i, W - 1), (0, i), (W - 1, i)):
            if z == W - 1 and c - 3 <= x <= c + 3: continue
            if t.rnd.random() < 0.8: t.set(x, 1, z, f'{MOD}:barbed_wire')
    # gate: boom barrier and a guard booth
    t.set(c - 3, 1, W - 2, 'polished_andesite')
    t.set(c - 3, 2, W - 2, 'stone_brick_wall')
    for x in range(c - 2, c + 3):
        t.set(x, 2, W - 2, 'end_rod', {'facing': 'east'})
    t.set(c + 3, 1, W - 2, 'stone_brick_wall')
    for x in range(c + 4, c + 8):
        for z in range(W - 6, W - 2):
            edge = x in (c + 4, c + 7) or z in (W - 6, W - 3)
            for y in (1, 2):
                t.set(x, y, z, t.pick(concrete) if edge else 'air')
            t.set(x, 3, z, 'smooth_stone_slab')
    t.set(c + 4, 2, W - 4, 'glass_pane')
    t.set(c + 5, 2, W - 3, 'glass_pane')
    t.set(c + 4, 1, W - 5, 'air')
    t.set(c + 4, 2, W - 5, 'air')

    def tower(tx, tz):
        for dx in (0, 2):
            for dz in (0, 2):
                t.fill(tx + dx, 1, tz + dz, tx + dx, 7, tz + dz, 'spruce_log')
        t.fill(tx, 5, tz, tx + 2, 5, tz + 2, 'spruce_planks')
        for y in range(1, 6):
            t.set(tx + 1, y, tz + 3, 'ladder', {'facing': 'south'})
        t.set(tx + 1, 5, tz + 3, 'ladder', {'facing': 'south'})
        for x in range(tx, tx + 3):
            for z in range(tz, tz + 3):
                if (x, z) != (tx + 1, tz + 1) and x in (tx, tx + 2) or z == tz:
                    if t.get(x, 6, z) in (None, 'minecraft:air'): t.set(x, 6, z, SANDBAGS)
        t.set(tx + 1, 5, tz + 2, 'spruce_trapdoor', {'half': 'top', 'facing': 'south', 'open': 'false'})
        t.fill(tx, 8, tz, tx + 2, 8, tz + 2, 'spruce_slab')
        t.set(tx + 1, 7, tz + 1, 'lantern', {'hanging': 'true'})

    tower(3, 3)
    tower(W - 6, 3)
    merc(4, 6, 4, 180, 'sniper')
    merc(W - 5, 6, 4, 180, 'sniper')

    # command post: concrete block house with a roof position and a radio mast
    x0, x1, z0, z1 = c - 4, c + 4, 6, 13
    t.fill(x0, 0, z0, x1, 0, z1, 'polished_andesite')
    for y in (1, 2, 3):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                t.set(x, y, z, t.pick(concrete) if edge else 'air')
    t.fill(x0, 4, z0, x1, 4, z1, 'gray_concrete')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                if (x + z) % 2 == 0: t.set(x, 5, z, SANDBAGS)
                else: t.set(x, 5, z, 'air')
            else:
                t.set(x, 5, z, 'air')
    for x in (x0 + 2, x1 - 2):
        t.set(x, 2, z0, 'iron_bars')
        t.set(x, 2, z1, 'iron_bars')
    for z in (z0 + 2, z1 - 2):
        t.set(x0, 2, z, 'iron_bars')
        t.set(x1, 2, z, 'iron_bars')
    t.set(c, 1, z1, 'iron_door', {'half': 'lower', 'facing': 'north', 'hinge': 'left'})
    t.set(c, 2, z1, 'iron_door', {'half': 'upper', 'facing': 'north', 'hinge': 'left'})
    t.set(c + 1, 2, z1 + 1, 'stone_button', {'face': 'wall', 'facing': 'south'})
    t.set(c - 1, 2, z1 - 1, 'stone_button', {'face': 'wall', 'facing': 'north'})
    # inside: the radio on a desk, map table, bunk, the paymaster's chest; a ladder to the roof
    t.set(c, 1, z0 + 1, BASE_COMMAND, {'facing': 'north', 'captured': 'false'},
          dict({'id': BASE_COMMAND, 'ParkX': [10, 14], 'ParkZ': [19, 19], 'ParkYaw': [180, 180], 'GateX': 0, 'GateZ': 24},
               **({'Pad': [11, 10, 90]} if layout == 'heli' else {}),
               **({'Shed': [-11, 22, 90]} if layout == 'shed' else {})))
    t.set(c - 1, 1, z0 + 1, 'cartography_table')
    t.set(c + 1, 1, z0 + 1, 'spruce_stairs', {'facing': 'south'})
    t.container(x1 - 1, 1, z0 + 1, 'chest', loot('military_base'), {'facing': 'south'})
    t.set(x1 - 1, 1, z1 - 2, 'gray_bed', {'part': 'head', 'facing': 'north'})
    t.set(x1 - 1, 1, z1 - 1, 'gray_bed', {'part': 'foot', 'facing': 'north'})
    t.set(x0 + 1, 1, z1 - 1, GUNSMITH, {'facing': 'east'})
    for y in range(1, 5):
        t.set(x0 + 1, y, z0 + 2, 'ladder', {'facing': 'east'})
    t.set(x0 + 1, 4, z0 + 2, 'spruce_trapdoor', {'half': 'top', 'facing': 'east', 'open': 'false'})
    t.set(c, 3, c - 8, 'lantern', {'hanging': 'true'})
    t.set(c, 3, z1 - 2, 'lantern', {'hanging': 'true'})
    t.fill(x1 - 1, 5, z0 + 1, x1 - 1, 8, z0 + 1, 'iron_bars')
    t.set(x1 - 1, 9, z0 + 1, 'lightning_rod')
    t.fill(c - 6, 1, z1 + 1, c - 6, 5, z1 + 1, 'spruce_fence')
    t.set(c - 6, 6, z1 + 1, 'black_banner', {'rotation': '8'})
    merc(c, 1, z0 + 3, 0, 'officer')
    merc(c - 2, 5, z1 - 1, 0, 'heavy')

    # mortar pit (west), sandbag ring round the tube
    mx, mz = 7, 18
    for a in range(0, 360, 20):
        x = round(mx + 2.2 * math.cos(math.radians(a)))
        z = round(mz + 2.2 * math.sin(math.radians(a)))
        t.set(x, 1, z, SANDBAGS)
    t.set(mx + 2, 1, mz, 'air')
    t.container(mx - 1, 1, mz + 1, 'barrel', loot('bunker_ammo'), {'facing': 'up'})
    vehicle(mx, mz, 'mortar', 0, {'mortar_shell': 24})

    # machine gun nests: covering the gate, and the north-east
    def nest(nx, nz, yaw, open_side):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if (dx, dz) == (0, 0): continue
                if (open_side == 'north' and dz == -1) or (open_side == 'south' and dz == 1): continue
                t.set(nx + dx, 1, nz + dz, SANDBAGS)
        vehicle(nx, nz, 'hmg_tripod', yaw, {'ammo_50bmg': 400})

    nest(c - 6, W - 6, 0, 'north')
    nest(W - 8, 9, 180, 'south')
    merc(c - 5, 1, W - 8, 0, 'rifleman')
    merc(W - 10, 1, 11, 180, 'rifleman')

    # barracks tents (centre east)
    def tent(tx0, tz0, tz1):
        cloth = [('green_terracotta', 5), ('brown_terracotta', 1)]
        for z in range(tz0, tz1 + 1):
            for x, y in ((tx0, 1), (tx0 + 4, 1), (tx0 + 1, 2), (tx0 + 3, 2), (tx0 + 2, 3)):
                t.set(x, y, z, t.pick(cloth))
        t.fill(tx0 + 1, 1, tz1, tx0 + 3, 1, tz1, cloth)
        t.set(tx0 + 2, 2, tz1, t.pick(cloth))
        t.set(tx0 + 2, 2, tz0 + 2, 'lantern', {'hanging': 'true'})
        for x in (tx0 + 1, tx0 + 3):
            t.set(x, 1, tz1 - 1, 'green_bed', {'part': 'head', 'facing': 'south'})
            t.set(x, 1, tz1 - 2, 'green_bed', {'part': 'foot', 'facing': 'south'})

    if layout == 'heli':
        # a helipad of concrete with the H, a windsock, fuel drums; one tent left in the corner
        px, pz = 29, 17
        for x in range(px - 4, px + 5):
            for z in range(pz - 4, pz + 5):
                edge = abs(x - px) == 4 or abs(z - pz) == 4
                t.set(x, 0, z, 'yellow_concrete' if edge and (x + z) % 2 == 0 else 'light_gray_concrete')
                for y in range(1, 10): t.set(x, y, z, 'air')
        for z in range(pz - 2, pz + 3):
            t.set(px - 1, 0, z, 'white_concrete')
            t.set(px + 1, 0, z, 'white_concrete')
        t.set(px, 0, pz, 'white_concrete')
        t.fill(W - 3, 1, pz - 5, W - 3, 4, pz - 5, 'spruce_fence')
        t.set(W - 3, 5, pz - 5, 'orange_wool')
        t.set(W - 4, 5, pz - 5, 'white_wool')
        for x in (24, 25):
            t.set(x, 1, 22, 'red_terracotta')
            t.set(x, 2, 22, 'iron_trapdoor', {'half': 'bottom', 'facing': 'north', 'open': 'false'})
    else:
        tent(24, 14, 21)
        tent(30, 14, 21)

    # the mercenaries' flag on the parade ground: take the base, then haul it down and raise your own
    fx, fz = c + 3, 21
    t.set(fx, 1, fz, f'{MOD}:flag', {'facing': 'east'}, {'id': f'{MOD}:flag', 'Owner': 2, 'Progress': Float(-1.0)})
    for i in range(1, 6):
        t.set(fx, 1 + i, fz, f'{MOD}:flag_pole', {'facing': 'east', 'top': 'true' if i == 5 else 'false',
                                                  'cloth': 'mercenaries' if i == 5 else 'none'})
    t.container(23 if layout == 'heli' else 26, 1, 14 if layout == 'heli' else 20, 'chest', loot('military_camp'), {'facing': 'north'})

    # vehicle park (south-east): concrete pad, the jeep, room for heavier vehicles
    for x in range(22, W - 2):
        for z in range(25, W - 2):
            t.set(x, 0, z, t.pick([('gray_concrete', 6), ('light_gray_concrete', 1), ('cyan_terracotta', 0.3)]))
    for z in range(25, W - 2):
        for x in (26, 30):
            if z % 2 == 0: t.set(x, 0, z, 'yellow_concrete')
    vehicle(24, 29, 'jeep', 180, {'ammo_50bmg': 400}, 40.0)
    merc(24, 1, 25, 180, 'rifleman')

    if layout == 'shed':
        # a vehicle shed under a camouflage roof, open to the east; ammunition at the back
        for x in range(3, 12):
            for z in range(26, 34):
                t.set(x, 0, z, 'gray_concrete' if (x + z) % 5 else 'light_gray_concrete')
                for y in range(1, 4): t.set(x, y, z, 'air')
                t.set(x, 4, z, t.pick([('green_wool', 4), ('moss_block', 2), ('brown_terracotta', 1)]))
        for x, z in ((3, 26), (11, 26), (3, 33), (11, 33), (7, 26), (7, 33)):
            t.fill(x, 1, z, x, 3, z, 'spruce_log')
        for z in range(27, 33):
            t.set(3, 1, z, SANDBAGS)
        for z in (28, 31):
            t.container(4, 1, z, 'barrel', loot('bunker_ammo'), {'facing': 'up'})
        t.set(4, 1, 27, 'barrel', {'facing': 'up'})
        t.container(4, 1, 32, 'chest', loot('military_base'), {'facing': 'east'})
        t.set(4, 2, 27, 'lantern')
    else:
        for x in range(4, 11):
            for z in range(26, 33):
                t.set(x, 0, z, 'polished_andesite')
        for x, z in ((4, 26), (5, 26), (4, 27), (4, 28), (6, 26)):
            t.container(x, 1, z, 'barrel', loot('bunker_ammo'), {'facing': 'up'})
        t.set(5, 1, 27, 'barrel', {'facing': 'up'})
        t.set(4, 2, 26, 'barrel', {'facing': 'up'})
        t.container(9, 1, 27, 'chest', loot('military_base'), {'facing': 'west'})
        for x, z in ((8, 30), (9, 30), (8, 31), (10, 31)):
            t.set(x, 1, z, 'spruce_planks')
        t.set(8, 2, 30, 'spruce_planks')
        t.fill(7, 1, 32, 10, 1, 32, 'red_terracotta')  # fuel drums
        for x in range(7, 11):
            t.set(x, 2, 32, 'iron_trapdoor', {'half': 'bottom', 'facing': 'north', 'open': 'false'})
    t.set(c - 9, 1, 24, 'campfire', {'lit': 'true'})
    for x in (c - 11, c - 7):
        t.set(x, 1, 24, 'stripped_spruce_log', {'axis': 'z'})
    # lamp posts
    for x, z in ((c - 3, 16), (c + 3, 16), (c, 30), (12, 22), (22, 23)):
        t.set(x, 1, z, 'spruce_fence')
        t.set(x, 2, z, 'spruce_fence')
        t.set(x, 3, z, 'lantern')
    return t


# ------------------------------------------------------------------ worldgen JSON
def wjson(rel, obj):
    path = os.path.join(DATA, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


BIOMES = {  # open land only: trees would grow through tents and roads (the ground blocks are no tree soil)
    'mercenary_camp': ['plains', 'sunflower_plains', 'savanna', 'savanna_plateau', 'meadow', 'taiga'],
    'mercenary_camp_desert': ['desert', 'badlands'],
    'mercenary_camp_snow': ['snowy_plains', 'snowy_taiga'],
    'checkpoint': ['plains', 'sunflower_plains', 'savanna', 'desert', 'snowy_plains', 'meadow', 'badlands'],
    'mercenary_base': ['plains', 'sunflower_plains', 'savanna', 'meadow'],
    'mercenary_base_desert': ['desert', 'badlands'],
    'mercenary_base_snow': ['snowy_plains'],
    'bunker': ['plains', 'sunflower_plains', 'savanna', 'snowy_plains', 'meadow', 'taiga', 'snowy_taiga', 'forest',
               'windswept_hills', 'windswept_savanna'],
}
# spacing / separation in chunks, salt
PLACEMENT = {'mercenary_base': (56, 24, 448213), 'mercenary_camp': (36, 14, 917331), 'checkpoint': (40, 16, 552019), 'bunker': (52, 20, 330771)}
# the layouts of a base (template name suffixes), each as likely
BASE_LAYOUTS = ['', '_heli', '_shed']


def structure(name, templates, ground_delta=None, offset=0):
    """A structure and its start pool: one of the templates, each as likely."""
    elements = []
    for tname in templates:
        element = {'location': f'{MOD}:{tname}', 'processors': 'minecraft:empty', 'projection': 'rigid'}
        if ground_delta is None:
            element['element_type'] = 'minecraft:single_pool_element'
        else:
            element['element_type'] = f'{MOD}:sunken_pool_element'
            element['ground_level_delta'] = ground_delta
        elements.append({'weight': 1, 'element': element})
    wjson(f'worldgen/template_pool/{name}/start.json', {'fallback': 'minecraft:empty', 'elements': elements})
    s = {'type': 'minecraft:jigsaw', 'biomes': f'#{MOD}:has_structure/{name}', 'step': 'surface_structures',
         'terrain_adaptation': 'beard_thin', 'start_pool': f'{MOD}:{name}/start', 'size': 1,
         'start_height': {'absolute': offset}, 'project_start_to_heightmap': 'WORLD_SURFACE_WG',
         'max_distance_from_center': 80, 'use_expansion_hack': False, 'spawn_overrides': {}}
    if not name.startswith(('bunker', 'mercenary_base')):
        # reinforcements keep turning up while the camp stands (like pillagers at an outpost)
        s['spawn_overrides'] = {'monster': {'bounding_box': 'piece', 'spawns': [
            {'type': f'{MOD}:mercenary', 'weight': 1, 'minCount': 1, 'maxCount': 1}]}}
    wjson(f'worldgen/structure/{name}.json', s)
    wjson(f'tags/worldgen/biome/has_structure/{name}.json', {'values': [f'minecraft:{b}' for b in BIOMES[name]]})


def structure_set(name, structures):
    """Where they go: one placement for the kind; whichever of its structures suits the land there is built."""
    spacing, sep, salt = PLACEMENT[name]
    wjson(f'worldgen/structure_set/{name}.json', {
        'structures': [{'structure': f'{MOD}:{n}', 'weight': 1} for n in structures],
        'placement': {'type': 'minecraft:random_spread', 'spacing': spacing, 'separation': sep, 'salt': salt,
                      'exclusion_zone': {'other_set': 'minecraft:villages', 'chunk_count': 5}}})


def worldgen(name, ground_delta=None, offset=0):
    structure(name, [name], ground_delta, offset)
    structure_set(name, [name])


if __name__ == '__main__':
    for name, fn in (('checkpoint', checkpoint), ('bunker', bunker)):
        t = fn()
        n = t.save(name)
        print(f'{name}: {t.w}x{t.h}x{t.d}, {n} blocks, {len(t.entities)} entities')
    # camps and bases in the look of their land; bases in three layouts
    camps, bases = [], []
    for style in (None, 'desert', 'snow'):
        sfx = '_' + style if style else ''
        t = camp()
        n = t.save('mercenary_camp' + sfx, style)
        print(f'mercenary_camp{sfx}: {n} blocks')
        structure('mercenary_camp' + sfx, ['mercenary_camp' + sfx])
        camps.append('mercenary_camp' + sfx)
        names = []
        for layout in BASE_LAYOUTS:
            t = base(layout[1:])
            n = t.save('mercenary_base' + layout + sfx, style)
            print(f'mercenary_base{layout}{sfx}: {n} blocks, {len(t.entities)} entities')
            names.append('mercenary_base' + layout + sfx)
        structure('mercenary_base' + sfx, names)
        bases.append('mercenary_base' + sfx)
    structure_set('mercenary_camp', camps)
    structure_set('mercenary_base', bases)
    worldgen('checkpoint')
    # ground layer at template y=5: the template starts 5 below the surface and the beard keeps it buried
    worldgen('bunker', ground_delta=BUNKER_GROUND + 1, offset=-BUNKER_GROUND)
    wjson('tags/worldgen/structure/military.json', {'values': [f'{MOD}:{n}' for n in camps + ['checkpoint', 'bunker'] + bases]})
    wjson('tags/worldgen/structure/mercenary_camps.json', {'values': [f'{MOD}:{n}' for n in camps]})
