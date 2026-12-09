#!/usr/bin/env python3
"""Abandoned military installations (worldgen): a radar station, a missile site, a submarine pen.

Each one is decayed (cracked and mossy concrete, holes, vines, cobwebs, rubble, rust), dark inside (its lamps dead
until the emergency generator is started), with scavengers about on the surface and vermin in the deep. An office
holds the keycard; behind the steel vault door lie the best things and secret files."""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_structures as gs  # noqa: E402
from gen_structures import Template, MOD, wjson  # noqa: E402

LAMP = f'{MOD}:facility_lamp'
VAULT = f'{MOD}:vault_door'
GEN = f'{MOD}:emergency_generator'
CONCRETE = [('light_gray_concrete', 10), ('stone', 3), ('andesite', 2), ('cracked_stone_bricks', 1), ('stone_bricks', 1)]
DARK_CONCRETE = [('gray_concrete', 6), ('cyan_terracotta', 1), ('cracked_deepslate_bricks', 2), ('deepslate_tiles', 2)]
FLOOR = [('smooth_stone', 6), ('polished_andesite', 3), ('cracked_stone_bricks', 1.5), ('gravel', 0.5)]
RUST = [('exposed_cut_copper', 4), ('brown_terracotta', 2), ('weathered_cut_copper', 1), ('iron_block', 1)]
RUBBLE = ['cobblestone', 'gravel', 'andesite', 'tuff']


def loot(n):
    return f'{MOD}:chests/{n}'


# ------------------------------------------------------------------ helpers

def shell(t, x0, y0, z0, x1, y1, z1, wall=CONCRETE, floor=FLOOR, ceil=CONCRETE):
    """A closed room: walls, floor and ceiling, air inside."""
    t.fill(x0, y0, z0, x1, y1, z1, wall)
    t.fill(x0 + 1, y0, z0 + 1, x1 - 1, y0, z1 - 1, floor)
    t.fill(x0 + 1, y1, z0 + 1, x1 - 1, y1, z1 - 1, ceil)
    t.fill(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, 'air')


def lamp(t, x, y, z):
    """A dead lamp under the ceiling at y + 1."""
    t.set(x, y, z, LAMP, {'lit': 'false'})


def door_gap(t, x, y, z, h=2):
    for k in range(h):
        t.set(x, y + k, z, 'air')


def decay(t, x0, y0, z0, x1, y1, z1, hole=0.05, moss=0.12, crack=0.1, keep_floor=True):
    """Age: concrete cracks and grows moss, here and there a block is gone."""
    rnd = t.rnd
    for (x, y, z), (name, props, nbt) in list(t.blocks.items()):
        if not (x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1) or nbt:
            continue
        n = name.split(':')[1]
        if n in ('gray_concrete', 'light_gray_concrete', 'andesite', 'smooth_stone', 'polished_andesite', 'tuff', 'stone_bricks'):
            r = rnd.random()
            if r < hole and not (keep_floor and y == y0):
                t.set(x, y, z, 'air')
            elif r < hole + moss:
                t.set(x, y, z, rnd.choice(['mossy_cobblestone', 'mossy_stone_bricks', 'moss_block']) if y >= y0 else name)
            elif r < hole + moss + crack:
                t.set(x, y, z, rnd.choice(['cracked_stone_bricks', 'stone', 'andesite']))


def rubble(t, x0, y, z0, x1, z1, n):
    """Piles of rubble and broken slabs on a floor (only where it is air)."""
    rnd = t.rnd
    for _ in range(n):
        x, z = rnd.randint(x0, x1), rnd.randint(z0, z1)
        if t.get(x, y, z) not in (None, 'minecraft:air'):
            continue
        c = rnd.random()
        if c < 0.35:
            t.set(x, y, z, rnd.choice(['andesite_slab', 'cobblestone_slab', 'stone_brick_slab', 'tuff_slab']), {'type': 'bottom'})
        elif c < 0.55:
            t.set(x, y, z, rnd.choice(RUBBLE))
        elif c < 0.75:
            t.set(x, y, z, 'cobweb')
        else:
            t.set(x, y, z, rnd.choice(['iron_bars', 'chain']), {'axis': 'x'} if c > 0.9 else None)


def webs(t, x0, y0, z0, x1, y1, z1, n):
    """Cobwebs in the upper corners and along the ceiling."""
    rnd = t.rnd
    for _ in range(n):
        x, y, z = rnd.randint(x0, x1), rnd.randint(y0, y1), rnd.randint(z0, z1)
        if t.get(x, y, z) == 'minecraft:air':
            t.set(x, y, z, 'cobweb')


def vines(t, x0, y0, x1, y1, z, face, chance=0.35):
    """Vines hanging down a wall face (the wall at z, the vines on its outside: face north or south)."""
    for x in range(x0, x1 + 1):
        if t.rnd.random() > chance:
            continue
        for y in range(y1, y0 - 1, -1):
            if t.get(x, y, z) not in (None, 'minecraft:air'):
                break
            t.set(x, y, z, 'vine', {face: 'true'})
            if t.rnd.random() < 0.18:
                break


def spawner(t, x, y, z, mob):
    t.set(x, y, z, 'spawner', None, {'id': 'minecraft:mob_spawner', 'SpawnData': {'entity': {'id': mob}},
                                    'SpawnPotentials': [{'weight': 1, 'data': {'entity': {'id': mob}}}]})


def vault(t, x0, y0, z0, x1, y1, z1, door_x, door_z, door_axis):
    """The vault: walls of reinforced deepslate, a 3x3 steel door, three chests, files, gold."""
    t.fill(x0, y0, z0, x1, y1, z1, 'reinforced_deepslate')
    t.fill(x0 + 1, y0 + 1, z0 + 1, x1 - 1, y1 - 1, z1 - 1, 'air')
    t.fill(x0 + 1, y0, z0 + 1, x1 - 1, y0, z1 - 1, 'polished_deepslate')
    for k in (-1, 0, 1):
        for y in (y0 + 1, y0 + 2, y0 + 3):
            if door_axis == 'x':
                t.set(door_x + k, y, door_z, VAULT)
            else:
                t.set(door_x, y, door_z + k, VAULT)
    # inside: three chests along the back wall, gold, a lamp (lights with the generator)
    cx = (x0 + x1) // 2
    cz = (z0 + z1) // 2
    inner = [(cx - 1, z1 - 1), (cx, z1 - 1), (cx + 1, z1 - 1)] if door_axis == 'x' and door_z == z0 else \
            [(cx - 1, z0 + 1), (cx, z0 + 1), (cx + 1, z0 + 1)] if door_axis == 'x' else \
            [(x1 - 1, cz - 1), (x1 - 1, cz), (x1 - 1, cz + 1)] if door_x == x0 else [(x0 + 1, cz - 1), (x0 + 1, cz), (x0 + 1, cz + 1)]
    face = {('x', True): 'north', ('x', False): 'south', ('z', True): 'west', ('z', False): 'east'}[
        (door_axis, door_z == z0 if door_axis == 'x' else door_x == x0)]
    for (x, z) in inner:
        t.container(x, y0 + 1, z, 'chest', loot('ruin_vault'), {'facing': face})
    t.set(inner[0][0], y0 + 2, inner[0][1], 'gold_block')
    t.set(inner[2][0], y0 + 2, inner[2][1], 'gold_block')
    lamp(t, cx, y1 - 1, cz)


def office(t, x, y, z, facing='south'):
    """A desk with the chest that holds the keycard, a chair, papers."""
    t.container(x, y, z, 'chest', loot('ruin_office'), {'facing': facing})
    t.set(x + 1, y, z, 'spruce_slab', {'type': 'top'})
    t.set(x + 2, y, z, 'spruce_slab', {'type': 'top'})
    t.set(x + 1, y + 1, z, 'lectern', {'facing': facing})
    t.set(x + 2, y, z + (1 if facing == 'south' else -1), f'{MOD}:folding_chair', {'facing': {'south': 'north', 'north': 'south'}[facing]})


def supplies(t, x, y, z, n=2):
    for k in range(n):
        t.container(x + k, y, z, 'barrel', loot('ruin_supplies'), {'facing': 'up'})


# ------------------------------------------------------------------ the radar station

def radar():
    W, H, D, G = 44, 38, 44, 10
    t = Template(W, H, D, seed=61)
    rnd = t.rnd
    # --- underground: corridor from the stair shaft to the generator room, the archive, the vault, a nest
    shell(t, 6, 0, 26, 38, 5, 32, DARK_CONCRETE)                      # main corridor, east-west
    shell(t, 6, 0, 33, 16, 5, 42, DARK_CONCRETE)                      # generator room
    shell(t, 17, 0, 33, 27, 5, 42, DARK_CONCRETE)                     # archive
    vault(t, 28, 0, 33, 38, 5, 42, 33, 33, 'x')                       # vault, its door on the corridor side
    shell(t, 6, 0, 14, 18, 5, 25, DARK_CONCRETE)                      # the nest (flooded, webs)
    for x in (11, 22):
        door_gap(t, x, 1, 32, 3)
        door_gap(t, x, 1, 33, 3)
    door_gap(t, 12, 1, 26, 2)
    t.fill(10, 0, 15, 17, 0, 24, 'water')
    t.fill(7, 1, 15, 17, 1, 24, 'air')
    webs(t, 7, 2, 15, 17, 4, 24, 30)
    spawner(t, 15, 1, 18, 'minecraft:cave_spider')
    # generator room: the generator, diesel drums, a workbench
    t.set(9, 1, 39, GEN, {'facing': 'north', 'lit': 'false'})
    for (x, z) in ((7, 41), (8, 41), (7, 40)):
        t.set(x, 1, z, f'{MOD}:oil_drum', {'facing': 'north', 'variant': str(rnd.randint(0, 2))})
    supplies(t, 13, 1, 41, 2)
    t.set(15, 1, 41, f'{MOD}:ammo_boxes', {'facing': 'north'})
    # archive: shelves of files (bookshelves and barrels), an office desk
    for x in range(18, 27, 2):
        for y in (1, 2, 3):
            t.set(x, y, 38, 'chiseled_bookshelf' if rnd.random() < 0.3 else 'bookshelf')
    office(t, 19, 1, 34, 'south')
    supplies(t, 24, 1, 41, 2)
    webs(t, 18, 3, 34, 26, 4, 41, 10)
    for x in range(8, 38, 5):
        lamp(t, x, 4, 29)
    lamp(t, 11, 4, 37)
    lamp(t, 22, 4, 37)
    rubble(t, 7, 1, 27, 37, 31, 22)
    # stair shaft up into the control building (x 34..38, z 26..32 rising to the surface)
    t.fill(34, 0, 26, 38, G, 32, DARK_CONCRETE)
    t.fill(35, 1, 28, 37, G + 1, 31, 'air')
    for y in range(1, G + 1):
        t.set(36, y, 28, 'ladder', {'facing': 'south'})
    door_gap(t, 34, 1, 29, 2)
    t.fill(35, 0, 28, 37, 0, 31, FLOOR)
    t.fill(32, 1, 32, 34, 3, 32, 'air')                               # the way from the corridor to the vault door
    # --- ground: cracked apron, the control building, the radome, the lattice tower, the fence
    t.fill(0, G - 1, 0, W - 1, G - 1, D - 1, [('stone', 4), ('dirt', 3), ('gravel', 1)])
    for x in range(2, W - 2):                                         # the apron: concrete panels, grass in the joints
        for z in range(2, D - 2):
            joint = x % 5 == 0 or z % 5 == 0
            r = rnd.random()
            t.set(x, G, z, ('grass_block' if r < 0.25 else 'gray_concrete') if joint else
                  'cracked_stone_bricks' if r < 0.05 else 'smooth_stone' if r < 0.2 else 'light_gray_concrete')
    # control building over the shaft: two storeys
    shell(t, 22, G, 24, 40, G + 5, 36)
    shell(t, 22, G + 5, 24, 40, G + 10, 36)
    t.fill(23, G + 5, 25, 39, G + 5, 35, FLOOR)
    t.fill(35, G, 28, 37, G + 5, 31, 'air')                            # shaft up to the first floor
    t.fill(35, G + 1, 27, 37, G + 10, 27, CONCRETE)                    # the shaft's back wall, carries the ladder
    for y in range(G + 1, G + 6):
        t.set(36, y, 28, 'ladder', {'facing': 'south'})
    for x in range(24, 40, 3):                                          # windows, many smashed
        for y in (G + 2, G + 7):
            t.set(x, y, 24, 'air' if rnd.random() < 0.6 else 'gray_stained_glass_pane')
            t.set(x, y, 36, 'air' if rnd.random() < 0.6 else 'gray_stained_glass_pane')
    door_gap(t, 30, G + 1, 24, 2)
    # operations room: consoles along the wall, dead screens
    for x in range(24, 34):
        t.set(x, G + 1, 35, 'polished_blackstone_slab', {'type': 'top'})
        t.set(x, G + 2, 35, 'black_stained_glass' if x % 2 else 'tinted_glass')
        if rnd.random() < 0.4:
            t.set(x, G + 2, 34, 'lever', {'face': 'floor', 'facing': 'north'})
    t.set(26, G + 1, 30, f'{MOD}:map_table', {'facing': 'south'})
    t.set(27, G + 1, 30, f'{MOD}:map_table', {'facing': 'south'})
    t.set(25, G + 1, 31, f'{MOD}:folding_chair', {'facing': 'east'})
    t.set(32, G + 1, 26, f'{MOD}:radio_desk', {'facing': 'south'})
    supplies(t, 38, G + 1, 25, 1)
    lamp(t, 28, G + 4, 30)
    lamp(t, 33, G + 4, 30)
    # upper floor: the commander's office (the keycard is in its chest), lockers, cots
    office(t, 24, G + 6, 26, 'south')
    for x in (34, 35, 36):
        t.set(x, G + 6, 35, f'{MOD}:locker', {'facing': 'north'})
    for x in (30, 32):
        t.set(x, G + 6, 33, f'{MOD}:field_cot', {'facing': 'south'})
        t.set(x, G + 6, 34, f'{MOD}:field_cot', {'facing': 'south'})
    t.fill(35, G + 5, 28, 37, G + 5, 31, 'air')
    for y in range(G + 6, G + 10):
        t.set(36, y, 28, 'ladder', {'facing': 'south'})
    t.fill(35, G + 10, 28, 37, G + 10, 31, 'air')                       # hatch onto the roof
    t.set(36, G + 10, 28, 'ladder', {'facing': 'south'})
    lamp(t, 30, G + 9, 30)
    webs(t, 23, G + 7, 25, 39, G + 9, 35, 12)
    rubble(t, 23, G + 1, 25, 39, 35, 10)
    decay(t, 22, G, 24, 40, G + 10, 36, hole=0.06, moss=0.12, crack=0.12)
    # part of the roof fell in
    for x in range(27, 32):
        for z in range(31, 36):
            if rnd.random() < 0.7:
                t.set(x, G + 10, z, 'air')
                if rnd.random() < 0.5:
                    t.set(x, G + 6, z, rnd.choice(RUBBLE))
    # a dish on the roof, half torn off
    for x in range(26, 34):
        t.set(x, G + 11, 26 + abs(x - 30) // 2, 'smooth_quartz_slab', {'type': 'bottom'})
    t.fill(29, G + 11, 30, 29, G + 13, 30, 'iron_bars')
    # the radome: a dome of white panels on a ring wall, holes torn into it, the antenna inside
    cx, cz, r = 12, 13, 9
    for x in range(cx - r - 1, cx + r + 2):
        for z in range(cz - r - 1, cz + r + 2):
            d2 = (x - cx) ** 2 + (z - cz) ** 2
            if d2 <= r * r:
                t.set(x, G, z, rnd.choice(['smooth_stone', 'polished_andesite', 'gray_concrete']))
            if (r - 0.5) ** 2 <= d2 <= (r + 0.6) ** 2:
                for y in (G + 1, G + 2):
                    t.set(x, y, z, 'light_gray_concrete' if rnd.random() > 0.08 else 'air')
    for y in range(0, r + 1):
        rr = math.sqrt(max(0, r * r - y * y))
        for x in range(cx - r - 1, cx + r + 2):
            for z in range(cz - r - 1, cz + r + 2):
                d = math.hypot(x - cx, z - cz)
                if rr - 0.7 <= d <= rr + 0.5 and rnd.random() > 0.12:
                    panel = 'white_concrete' if (x + z + y) % 5 else 'white_terracotta'
                    t.set(x, G + 3 + y, z, panel if rnd.random() > 0.06 else 'light_gray_concrete')
    # a big tear on the south-east side
    for y in range(G + 3, G + 10):
        for x in range(cx + 2, cx + 8):
            for z in range(cz + 2, cz + 8):
                if t.rnd.random() < 0.85 and math.hypot(x - (cx + 5), z - (cz + 5)) + abs(y - (G + 6)) * 0.6 < 4:
                    t.set(x, y, z, 'air')
    door_gap(t, cx, G + 1, cz + r, 2)
    # inside: the antenna on its pedestal, catwalk ring
    t.fill(cx - 1, G + 1, cz - 1, cx + 1, G + 3, cz + 1, RUST)
    t.fill(cx, G + 4, cz, cx, G + 7, cz, 'iron_bars')
    for x in range(cx - 4, cx + 5):
        for y in range(G + 6, G + 9):
            if abs(x - cx) + abs(y - (G + 7)) * 2 <= 5:
                t.set(x, y, cz - 1, 'smooth_quartz' if t.rnd.random() > 0.1 else 'air')
    t.mob(cx + 3, G + 1, cz - 2, f'{MOD}:mercenary', 90)
    supplies(t, cx - 6, G + 1, cz, 1)
    webs(t, cx - 6, G + 5, cz - 6, cx + 6, G + 10, cz + 6, 18)
    # the lattice tower: four rusty legs, bracing, a platform with a dish, an aircraft warning lamp
    tx, tz = 33, 9
    top = H - 8
    for y in range(G + 1, top):
        for (lx, lz) in ((tx - 2, tz - 2), (tx + 2, tz - 2), (tx - 2, tz + 2), (tx + 2, tz + 2)):
            t.set(lx, y, lz, 'iron_bars' if (y + lx) % 5 else 'chain', {'axis': 'y'} if (y + lx) % 5 == 0 else None)
        if (y - G) % 4 == 0:
            for k in range(-2, 3):
                t.set(tx + k, y, tz - 2, 'iron_bars')
                t.set(tx + k, y, tz + 2, 'iron_bars')
                t.set(tx - 2, y, tz + k, 'iron_bars')
                t.set(tx + 2, y, tz + k, 'iron_bars')
    for y in range(G + 1, top):
        t.set(tx, y, tz - 1, 'ladder', {'facing': 'south'})
        t.set(tx, y, tz - 2, 'iron_block' if y % 3 == 0 else 'iron_bars')
    t.fill(tx - 3, top, tz - 3, tx + 3, top, tz + 3, RUST)
    t.set(tx, top, tz - 1, 'air')
    for x in range(tx - 3, tx + 4):
        t.set(x, top + 1, tz - 3, 'iron_bars')
        t.set(x, top + 1, tz + 3, 'iron_bars')
    for k in range(-4, 5):                                             # the dish, tilted
        for j in range(-3, 4):
            if k * k + j * j <= 16:
                t.set(tx + k, top + 3 + (j + 3) // 2, tz + j - 1 + (0 if abs(k) < 3 else 1),
                      'smooth_quartz_slab' if rnd.random() > 0.15 else 'air', {'type': 'bottom'})
    t.fill(tx, top + 1, tz, tx, top + 4, tz, 'iron_bars')
    t.set(tx + 3, top + 1, tz + 3, 'redstone_lamp')
    supplies(t, tx - 1, top + 1, tz + 1, 1)
    t.mob(tx + 1, top + 1, tz, f'{MOD}:mercenary', 180)
    # fence round it all, rusted and fallen in places; a gate; a burnt-out truck
    for i in range(1, W - 1):
        for (x, z) in ((i, 1), (i, D - 2)):
            if rnd.random() < 0.75:
                t.set(x, G + 1, z, 'iron_bars')
                if rnd.random() < 0.6:
                    t.set(x, G + 2, z, 'iron_bars')
        for (x, z) in ((1, i), (W - 2, i)):
            if rnd.random() < 0.75:
                t.set(x, G + 1, z, 'iron_bars')
                if rnd.random() < 0.6:
                    t.set(x, G + 2, z, 'iron_bars')
    for x in range(19, 25):
        t.set(x, G + 1, D - 2, 'air')
        t.set(x, G + 2, D - 2, 'air')
    t.set(18, G + 1, D - 2, 'stone_bricks')
    t.set(25, G + 1, D - 2, 'stone_bricks')
    for z in range(36, 40):                                            # truck wreck
        for x in (8, 9, 10):
            t.set(x, G + 1, z, 'black_concrete' if z < 38 else 'green_terracotta')
    t.set(9, G + 2, 36, 'black_stained_glass')
    t.set(8, G + 2, 37, 'green_terracotta')
    t.set(10, G + 2, 37, 'green_terracotta')
    t.set(9, G + 2, 38, 'campfire', {'lit': 'false'})
    t.mob(14, G + 1, 38, f'{MOD}:mercenary', 0)
    t.mob(30, G + 1, 20, f'{MOD}:mercenary', 270)
    rubble(t, 3, G + 1, 3, W - 4, D - 4, 40)
    decay(t, 0, 0, 0, W - 1, G - 1, D - 1, hole=0.0, moss=0.05, crack=0.1)
    # earth over the underground part (the beard keeps the rest)
    t.fill(6, G - 1, 14, 38, G - 1, 42, [('stone', 3), ('dirt', 2)])
    t.fill(35, G - 1, 28, 37, G - 1, 31, 'air')
    return t, G


# ------------------------------------------------------------------ the missile site

def missile():
    W, H, D, G = 42, 44, 42, 26
    t = Template(W, H, D, seed=72)
    rnd = t.rnd
    sx, sz = 14, 14                                                    # silo shaft centre
    # --- the silo: a round shaft 26 deep, the old missile still in it, catwalks and a ladder
    for y in range(0, G + 1):
        for x in range(sx - 6, sx + 7):
            for z in range(sz - 6, sz + 7):
                d = math.hypot(x - sx, z - sz)
                if d <= 6.4:
                    t.set(x, y, z, 'air' if d < 5.2 else t.pick(DARK_CONCRETE) if y < G else 'gray_concrete')
    t.fill(sx - 5, 0, sz - 5, sx + 5, 0, sz + 5, 'polished_deepslate')
    # the missile: white body with rings, black and red nose, fins
    TOP = G + 3                                                        # the nose stands out of the open shaft
    for y in range(1, TOP):
        for x in range(sx - 1, sx + 2):
            for z in range(sz - 1, sz + 2):
                if abs(x - sx) + abs(z - sz) <= 1 or y < TOP - 4:
                    band = y % 6 == 0 or y in (TOP - 6, TOP - 5)
                    t.set(x, y, z, 'black_concrete' if y == TOP - 5 else 'light_gray_concrete' if band else 'white_concrete')
    for y in range(TOP, TOP + 3):
        t.set(sx, y, sz, 'red_concrete' if y == TOP + 2 else 'white_concrete' if y == TOP else 'black_concrete')
    t.set(sx, TOP + 3, sz, 'lightning_rod')
    for (dx, dz) in ((2, 0), (-2, 0), (0, 2), (0, -2)):
        for y in (1, 2, 3):
            t.set(sx + dx, y, sz + dz, 'iron_block')
    # catwalk rings with gaps; a ladder down the side
    for y in (8, 16):
        for x in range(sx - 5, sx + 6):
            for z in range(sz - 5, sz + 6):
                d = math.hypot(x - sx, z - sz)
                if 3.2 < d < 5.2 and rnd.random() > 0.15:
                    t.set(x, y, z, 'smooth_stone_slab' if rnd.random() > 0.35 else 'exposed_cut_copper_slab', {'type': 'top'})
        lamp(t, sx - 4, y + 3, sz)
        lamp(t, sx + 4, y + 3, sz)
    for y in range(1, G + 1):
        t.set(sx, y, sz - 5, 'ladder', {'facing': 'south'})
    webs(t, sx - 5, 2, sz - 5, sx + 5, G - 2, sz + 5, 26)
    # --- the tunnel from the silo bottom to the control bunker, the generator room, the vault
    shell(t, sx + 5, 0, sz - 2, 32, 5, sz + 2, DARK_CONCRETE)
    door_gap(t, sx + 5, 1, sz, 3)
    door_gap(t, sx + 5, 1, sz - 1, 3)
    door_gap(t, sx + 5, 1, sz + 1, 3)
    for x in range(sx + 7, 32, 4):
        lamp(t, x, 4, sz)
    t.fill(sx + 6, 1, sz - 1, 31, 1, sz + 1, 'air')
    for x in range(sx + 6, 32):                                        # a rail into the depth
        t.set(x, 1, sz, 'rail', {'shape': 'east_west'})
    shell(t, 26, 0, sz + 3, 40, 6, 31, DARK_CONCRETE)                  # control room, south
    door_gap(t, 29, 1, sz + 2, 2)
    door_gap(t, 29, 1, sz + 3, 2)
    for x in range(27, 40):
        t.set(x, 1, 30, 'polished_blackstone_slab', {'type': 'top'})
        t.set(x, 2, 30, 'black_stained_glass' if x % 3 else 'red_stained_glass')
    t.set(33, 1, 24, f'{MOD}:map_table', {'facing': 'south'})
    t.set(34, 1, 24, f'{MOD}:map_table', {'facing': 'south'})
    t.set(36, 1, 21, f'{MOD}:radio_desk', {'facing': 'south'})
    office(t, 27, 1, 19, 'south')
    t.set(38, 1, 20, f'{MOD}:locker', {'facing': 'west'})
    t.set(38, 1, 21, f'{MOD}:locker', {'facing': 'west'})
    lamp(t, 30, 5, 24)
    lamp(t, 36, 5, 24)
    # the big red launch button behind glass
    t.set(39, 2, 28, 'red_concrete')
    t.set(38, 2, 28, 'glass_pane')
    shell(t, 26, 0, 2, 40, 6, sz - 3, DARK_CONCRETE)                   # generator room, north
    door_gap(t, 30, 1, sz - 2, 2)
    door_gap(t, 30, 1, sz - 3, 2)
    t.set(28, 1, 4, GEN, {'facing': 'south', 'lit': 'false'})
    for (x, z) in ((27, 3), (28, 3), (29, 3), (27, 5)):
        t.set(x, 1, z, f'{MOD}:oil_drum', {'facing': 'south', 'variant': str(rnd.randint(0, 2))})
    supplies(t, 33, 1, 3, 3)
    t.set(37, 1, 3, f'{MOD}:ammo_boxes', {'facing': 'south'})
    lamp(t, 30, 5, 7)
    spawner(t, 38, 1, 8, 'minecraft:spider')
    webs(t, 27, 3, 3, 39, 5, sz - 4, 16)
    # the vault south of the tunnel, a short passage to its door
    vault(t, sx + 5, 0, sz + 4, 25, 5, sz + 14, sx + 8, sz + 4, 'x')
    t.fill(sx + 7, 1, sz + 2, sx + 9, 3, sz + 3, 'air')
    t.fill(sx + 7, 0, sz + 2, sx + 9, 0, sz + 3, 'polished_deepslate')
    rubble(t, sx + 6, 1, sz - 1, 31, sz + 1, 6)
    rubble(t, 27, 1, sz + 4, 39, 29, 10)
    # stairs from the bunker up to the surface: a stair shaft at the east end
    t.fill(33, 0, 7, 37, G, 11, DARK_CONCRETE)
    t.fill(34, 1, 8, 36, G + 1, 10, 'air')
    for y in range(1, G + 1):
        t.set(35, y, 8, 'ladder', {'facing': 'south'})
    door_gap(t, 33, 1, 9, 2)
    t.fill(34, 0, 8, 36, 0, 10, FLOOR)
    # --- surface: the launch pad round the open silo, a fallen missile, the service tower, the bunker head, a fence
    PAD = [('gray_concrete', 12), ('light_gray_concrete', 2), ('cracked_stone_bricks', 0.6), ('gravel', 0.3), ('andesite', 0.6)]
    t.fill(0, G - 1, 0, W - 1, G - 1, D - 1, [('stone', 4), ('dirt', 3)])
    t.fill(0, G, 0, W - 1, G, D - 1, [('grass_block', 5), ('coarse_dirt', 2), ('gravel', 1)])
    for x in range(3, W - 3):                                         # concrete panels with dark joints
        for z in range(3, D - 3):
            joint = x % 6 == 0 or z % 6 == 0
            r = rnd.random()
            t.set(x, G, z, 'gray_concrete' if joint else 'cracked_stone_bricks' if r < 0.04 else 'smooth_stone' if r < 0.14 else 'light_gray_concrete')
    for x in range(3, W - 3):                                         # grass and moss creeping in from the edges
        for z in range(3, D - 3):
            edge = min(x - 3, z - 3, W - 4 - x, D - 4 - z)
            if rnd.random() < 0.5 / (1 + edge):
                t.set(x, G, z, rnd.choice(['moss_block', 'grass_block', 'coarse_dirt']))
    # painted lines: a yellow ring round the silo and a road to the bunker head
    for x in range(sx - 9, sx + 10):
        for z in range(sz - 9, sz + 10):
            d = math.hypot(x - sx, z - sz)
            if 7.6 <= d < 8.5 and rnd.random() < 0.85:
                t.set(x, G, z, 'yellow_terracotta')
            elif d < 6.4:                                                   # the rim and the open shaft (the missile stands in it)
                for y in (G - 1, G):
                    if d >= 5.2:
                        t.set(x, y, z, 'polished_deepslate')
                    else:
                        t.set(x, y, z, 'white_concrete' if abs(x - sx) + abs(z - sz) <= 1 else 'air')
            elif d < 7.6 and rnd.random() < 0.3:
                t.set(x, G, z, rnd.choice(['black_concrete', 'blackstone', 'coal_block']))  # scorched by the last launch
    for x in range(sx + 9, 33):
        t.set(x, G, sz - 1, 'yellow_terracotta' if x % 3 else 'gray_concrete')
        t.set(x, G, sz + 1, 'yellow_terracotta' if x % 3 else 'gray_concrete')
    # the hatch: one great leaf thrown off and lying askew beside the shaft, the other standing up, bent
    for x in range(sx - 13, sx - 6):
        for z in range(sz - 5, sz + 4):
            if abs((x - (sx - 9.5)) * 0.9 + (z - sz) * 0.4) < 3.6 and abs(z - sz + (x - sx + 9) * 0.3) < 4.6:
                t.set(x, G + 1, z, 'heavy_weighted_pressure_plate' if rnd.random() < 0.15 else 'iron_block')
    for z in range(sz - 4, sz + 5):
        h = 4 if abs(z - sz) < 3 else 3
        for y in range(G + 1, G + 1 + h):
            t.set(sx + 6, y, z, 'iron_block' if rnd.random() > 0.08 else 'exposed_cut_copper')
        t.set(sx + 7, G + 1 + h, z, 'iron_block' if abs(z - sz) < 4 else 'air')
    for z in (sz - 5, sz + 5):
        t.set(sx + 6, G + 1, z, 'chain', {'axis': 'y'})
    # the fallen missile: lying across the east pad, broken in two
    my = G + 1
    for x in range(22, 39):
        if 30 <= x <= 31:
            continue                                                    # the break
        for (dy, dz) in ((0, 0), (1, 0), (0, 1), (1, 1)):
            t.set(x, my + dy, 30 + dz, 'black_concrete' if x == 26 else 'white_concrete' if x % 5 else 'light_gray_concrete')
    for dy in (0, 1):
        t.set(39, my + dy, 30, 'red_concrete')
        t.set(39, my + dy, 31, 'red_concrete')
    t.set(40, my, 30, 'black_concrete')
    t.set(40, my, 31, 'black_concrete')
    for (dy, dz) in ((2, 0), (-1, 0), (0, 2), (0, -1)):
        if my + dy > G:
            t.set(22, my + dy, 30 + max(0, min(1, dz)) + (1 if dz == 2 else -1 if dz == -1 else 0), 'iron_block')
    for x in range(29, 33):
        t.set(x, my, 29, rnd.choice(RUBBLE))
        t.set(x, my, 32, 'iron_bars')
    t.set(30, my, 30, 'campfire', {'lit': 'true'})                     # still smouldering
    t.set(31, my, 31, 'campfire', {'lit': 'false'})
    # the service tower: a 3x3 rusty lattice beside the shaft, platforms, an arm over the missile with a hook
    gx, gz = sx - 9, sz + 8
    top = G + 16
    for y in range(G + 1, top + 1):
        for (lx, lz) in ((gx - 1, gz - 1), (gx + 1, gz - 1), (gx - 1, gz + 1), (gx + 1, gz + 1)):
            t.set(lx, y, lz, t.pick(RUST) if (y - G) % 4 == 0 else 'iron_bars')
        t.set(gx, y, gz, t.pick(RUST))
        t.set(gx, y, gz - 1, 'ladder', {'facing': 'north'})
        if (y - G) % 5 == 0:
            for k in (-1, 0, 1):
                for j in (-1, 0, 1):
                    if not (k == 0 and j == -1):
                        t.set(gx + k, y, gz + j, t.pick(RUST))
    t.fill(gx - 2, top, gz - 2, gx + 2, top, gz + 2, RUST)
    t.set(gx, top, gz - 1, 'air')
    for x in range(gx + 2, sx):                                        # the arm
        t.set(x, top, gz - 1, t.pick(RUST))
        t.set(x, top + 1, gz - 1, 'iron_bars')
    for y in range(G + 7, top):
        t.set(sx - 1, y, gz - 1, 'chain', {'axis': 'y'})
    t.set(sx - 1, G + 6, gz - 1, 'iron_trapdoor', {'half': 'top', 'facing': 'north'})
    t.set(gx, top + 1, gz, 'redstone_lamp')
    supplies(t, gx + 1, top + 1, gz + 1, 1)
    t.mob(gx - 1, top + 1, gz, f'{MOD}:mercenary', 90)
    # the bunker head over the stairs: a squat concrete block with a steel door, sandbags before it
    shell(t, 32, G, 6, 38, G + 4, 12)
    t.fill(34, G, 8, 36, G, 10, 'air')
    t.set(35, G, 8, 'ladder', {'facing': 'south'})
    door_gap(t, 35, G + 1, 12, 2)
    t.set(35, G + 1, 12, 'iron_door', {'half': 'lower', 'facing': 'north', 'open': 'true'})
    t.set(35, G + 2, 12, 'iron_door', {'half': 'upper', 'facing': 'north', 'open': 'true'})
    lamp(t, 35, G + 3, 10)
    for x in (33, 34, 36, 37):
        t.set(x, G + 1, 14, gs.SANDBAGS)
    t.fill(32, G + 5, 6, 38, G + 5, 12, [('moss_carpet', 2), ('air', 3)])
    t.mob(35, G + 1, 15, f'{MOD}:mercenary', 0)
    # a watchtower at the south-east corner: four legs, a platform with a railing, a roof
    wx, wz = 37, 37
    for y in range(G + 1, G + 8):
        for (lx, lz) in ((wx - 1, wz - 1), (wx + 1, wz - 1), (wx - 1, wz + 1), (wx + 1, wz + 1)):
            t.set(lx, y, lz, 'stripped_dark_oak_log')
    for y in range(G + 1, G + 10):
        t.set(wx - 1, y, wz - 2, 'ladder', {'facing': 'north'})
    t.fill(wx - 2, G + 8, wz - 2, wx + 2, G + 8, wz + 2, 'dark_oak_planks')
    t.set(wx - 1, G + 8, wz - 2, 'ladder', {'facing': 'north'})
    for k in range(-2, 3):
        for (x, z) in ((wx + k, wz - 2), (wx + k, wz + 2), (wx - 2, wz + k), (wx + 2, wz + k)):
            if (x, z) != (wx - 1, wz - 2):
                t.set(x, G + 9, z, 'dark_oak_fence')
    for (x, z) in ((wx - 2, wz - 2), (wx + 2, wz - 2), (wx - 2, wz + 2), (wx + 2, wz + 2)):
        t.set(x, G + 10, z, 'dark_oak_fence')
    t.fill(wx - 2, G + 11, wz - 2, wx + 2, G + 11, wz + 2, gs.TIN_SLAB if hasattr(gs, 'TIN_SLAB') else 'dark_oak_slab', {'type': 'bottom'})
    t.mob(wx, G + 9, wz, f'{MOD}:mercenary', 225)
    # blast walls and sandbags, an overturned jeep
    for z in range(5, 27):
        if rnd.random() < 0.85:
            t.set(4, G + 1, z, 'gray_concrete')
            t.set(4, G + 2, z, 'gray_concrete' if rnd.random() < 0.7 else 'air')
            if rnd.random() < 0.3:
                t.set(5, G + 1, z, 'andesite_slab', {'type': 'bottom'})
    for x in range(20, 27):
        t.set(x, G + 1, 4, gs.SANDBAGS)
    for (x, z) in ((10, 32), (11, 32), (10, 33), (11, 33), (12, 32), (12, 33), (10, 34), (11, 34), (12, 34)):
        t.set(x, G + 1, z, 'green_terracotta')
    t.set(11, G + 2, 33, 'green_terracotta')
    for (x, z) in ((9, 32), (9, 34), (13, 32), (13, 34)):
        t.set(x, G + 1, z, 'black_concrete')
    t.mob(16, G + 1, 30, f'{MOD}:mercenary', 90)
    t.mob(27, G + 1, 20, f'{MOD}:mercenary', 270)
    # the fence: chain posts and bars, torn down in places
    for i in range(1, W - 1):
        for (x, z) in ((i, 1), (i, D - 2), (1, i), (W - 2, i)):
            if rnd.random() < 0.7:
                post = i % 4 == 0
                t.set(x, G + 1, z, 'stone_brick_wall' if post else 'iron_bars')
                if rnd.random() < 0.65 or post:
                    t.set(x, G + 2, z, 'iron_bars')
    for x in range(30, 35):
        for y in (G + 1, G + 2):
            t.set(x, y, D - 2, 'air')
    rubble(t, 3, G + 1, 3, W - 4, D - 4, 30)
    decay(t, 0, G + 1, 0, W - 1, H - 1, D - 1, hole=0.03, moss=0.08, crack=0.1)
    decay(t, 0, 0, 0, W - 1, G - 1, D - 1, hole=0.0, moss=0.05, crack=0.1)
    return t, G


# ------------------------------------------------------------------ the submarine pen

def sub_pen():
    W, H, D, G = 48, 24, 56, 7
    t = Template(W, H, D, seed=83)
    rnd = t.rnd
    # the great hall: thick walls, a heavy roof, two docks of water, a submarine in one
    x0, z0, x1, z1 = 2, 4, 45, 39
    t.fill(x0, 0, z0, x1, G + 14, z1, CONCRETE)
    t.fill(x0 + 2, 1, z0 + 2, x1 - 2, G + 12, z1 - 2, 'air')
    t.fill(x0 + 2, 0, z0 + 2, x1 - 2, 0, z1 - 2, FLOOR)
    # docks: water 5 deep, along z, quays between
    for (dx0, dx1) in ((6, 17), (24, 35)):
        t.fill(dx0, 0, z0 + 2, dx1, 0, z1 - 4, 'gravel')
        t.fill(dx0, 1, z0 + 2, dx1, G - 1, z1 - 4, 'water')
        t.fill(dx0 - 1, 1, z1 - 3, dx1 + 1, G - 1, z1 - 3, CONCRETE)    # the dock's end wall
        for z in range(z0 + 2, z1 - 3):
            t.set(dx0 - 1, G - 1, z, 'polished_andesite')
            t.set(dx1 + 1, G - 1, z, 'polished_andesite')
    # quay level (the floor of the hall at G-1 .. G)
    for (qx0, qx1) in ((x0 + 2, 5), (18, 23), (36, x1 - 2)):
        t.fill(qx0, 1, z0 + 2, qx1, G - 1, z1 - 2, CONCRETE)
        t.fill(qx0, G - 1, z0 + 2, qx1, G - 1, z1 - 2, FLOOR)
    t.fill(x0 + 2, 1, z1 - 3, x1 - 2, G - 1, z1 - 2, CONCRETE)
    t.fill(x0 + 2, G - 1, z1 - 3, x1 - 2, G - 1, z1 - 2, FLOOR)
    # sea gates on the north wall: rusted shutters, one hanging open (water stays in)
    for (dx0, dx1) in ((6, 17), (24, 35)):
        for x in range(dx0, dx1 + 1):
            for y in range(G, G + 9):
                t.set(x, y, z0, t.pick(RUST) if (y + x) % 7 else 'iron_bars')
            for y in range(1, G):
                t.set(x, y, z0, 'gray_concrete')
                t.set(x, y, z0 + 1, 'gray_concrete')
    for x in range(26, 32):
        for y in range(G + 4, G + 9):
            t.set(x, y, z0, 'air')
    # the submarine in the west dock: a long black hull, the conning tower, a periscope
    sx0, sx1 = 8, 15
    for z in range(z0 + 6, z1 - 6):
        half = 3 if z0 + 9 <= z <= z1 - 9 else 2
        for x in range(11 - half, 12 + half):
            for y in range(G - 3, G + 1):
                if abs(x - 11.5) + abs(y - (G - 1.5)) * 0.8 < half + 0.5:
                    t.set(x, y, z, 'black_concrete' if y < G else 'gray_concrete' if rnd.random() > 0.15 else 'cyan_terracotta')
    for z in range(17, 24):
        for x in (10, 11, 12, 13):
            for y in (G + 1, G + 2, G + 3):
                if x in (10, 13) or z in (17, 23) or y == G + 3:
                    t.set(x, y, z, 'black_concrete' if rnd.random() > 0.1 else 'cyan_terracotta')
                else:
                    t.set(x, y, z, 'air')
    t.set(11, G + 4, 19, 'iron_bars')
    t.set(11, G + 5, 19, 'iron_bars')
    t.set(12, G + 4, 21, 'lightning_rod')
    t.set(11, G + 3, 20, 'iron_trapdoor', {'half': 'top', 'facing': 'north', 'open': 'true'})
    t.set(12, G + 1, 20, 'ladder', {'facing': 'west'})
    t.set(12, G + 2, 20, 'ladder', {'facing': 'west'})
    # inside the sub: a hatch down to a cramped compartment with a chest
    t.fill(10, G - 2, 18, 13, G - 1, 26, 'air')
    t.set(11, G, 20, 'air')
    t.set(12, G, 20, 'ladder', {'facing': 'west'})
    t.set(12, G - 1, 20, 'ladder', {'facing': 'west'})
    t.container(11, G - 2, 25, 'chest', loot('ruin_supplies'), {'facing': 'north'})
    t.set(10, G - 2, 22, f'{MOD}:field_cot', {'facing': 'south'})
    # the east dock: a sunken boat, a crane over it
    for z in range(16, 30):
        for x in range(27, 33):
            if x in (27, 32) or z in (16, 29):
                t.set(x, 2, z, 'dark_oak_planks' if rnd.random() > 0.2 else 'water')
            elif rnd.random() < 0.3:
                t.set(x, 1, z, 'dark_oak_slab', {'type': 'bottom', 'waterlogged': 'true'})
    # overhead crane: a gantry beam across the hall
    for x in range(x0 + 3, x1 - 2):
        t.set(x, G + 10, 22, t.pick(RUST))
        t.set(x, G + 10, 24, t.pick(RUST))
    t.fill(29, G + 9, 22, 30, G + 9, 24, 'iron_block')
    for y in range(G + 3, G + 9):
        t.set(29, y, 23, 'chain', {'axis': 'y'})
    t.set(29, G + 2, 23, 'anvil', {'facing': 'north'})
    # galleries along the walls: offices and stores up at G+6, stairs
    gy = G + 6
    t.fill(x0 + 2, gy, z0 + 2, x0 + 5, gy, z1 - 2, 'waxed_weathered_cut_copper_slab', {'type': 'top'})
    t.fill(x1 - 5, gy, z0 + 2, x1 - 2, gy, z1 - 2, 'waxed_weathered_cut_copper_slab', {'type': 'top'})
    for z in range(z0 + 2, z1 - 1, 2):
        t.set(x0 + 5, gy + 1, z, 'iron_bars')
        t.set(x1 - 5, gy + 1, z, 'iron_bars')
    for i in range(6):                                                  # stairs up to the galleries
        t.set(x0 + 3, G + i, z1 - 4 - i, 'stone_brick_stairs', {'facing': 'north'})
        t.set(x1 - 3, G + i, z1 - 4 - i, 'stone_brick_stairs', {'facing': 'north'})
    # west gallery office (keycard), east gallery stores
    office(t, x0 + 2, gy + 1, z0 + 6, 'south')
    for z in range(z0 + 10, z0 + 14):
        t.set(x0 + 2, gy + 1, z, f'{MOD}:locker', {'facing': 'east'})
    supplies(t, x1 - 3, gy + 1, z0 + 4, 1)
    t.set(x1 - 3, gy + 1, z0 + 6, f'{MOD}:ammo_boxes', {'facing': 'west'})
    t.set(x1 - 3, gy + 1, z0 + 8, f'{MOD}:ammo_boxes', {'facing': 'west'})
    # quay furniture: crates, drums, a workshop, torpedoes on racks
    for z in range(z0 + 6, z1 - 6, 4):
        t.set(20, G, z, f'{MOD}:oil_drum', {'facing': 'east', 'variant': str(rnd.randint(0, 2))})
        if rnd.random() < 0.5:
            t.set(21, G, z, f'{MOD}:ammo_boxes', {'facing': 'east'})
    for z in (14, 18, 22, 26):                                         # torpedoes: long grey rolls
        for x in range(37, 43):
            t.set(x, G, z, 'gray_concrete' if x < 42 else 'red_concrete')
    supplies(t, 38, G, 31, 2)
    t.set(19, G, 33, f'{MOD}:radio_desk', {'facing': 'west'})
    t.set(22, G, 33, 'anvil', {'facing': 'north'})
    t.set(22, G, 34, 'smithing_table')
    # generator room and vault below the south quay: down a stairwell
    shell(t, 37, 0, z1 - 10, x1 - 2, G - 1, z1 - 2, DARK_CONCRETE)     # generator room under the east quay
    t.fill(38, G - 1, z1 - 9, 39, G - 1, z1 - 8, 'air')
    for y in range(1, G):
        t.set(38, y, z1 - 9, 'ladder', {'facing': 'south'})
    t.set(41, 1, z1 - 4, GEN, {'facing': 'north', 'lit': 'false'})
    t.set(39, 1, z1 - 3, f'{MOD}:oil_drum', {'facing': 'north', 'variant': '1'})
    t.set(40, 1, z1 - 3, f'{MOD}:oil_drum', {'facing': 'north', 'variant': '0'})
    lamp(t, 40, G - 3, z1 - 6)
    spawner(t, 42, 1, z1 - 8, 'minecraft:cave_spider')
    webs(t, 38, 2, z1 - 9, x1 - 3, G - 2, z1 - 3, 12)
    # the annex under the land side: a corridor, the vault, a flooded store; a shaft up beside the entrance
    shell(t, 4, 0, 40, 41, 5, 44, DARK_CONCRETE)
    vault(t, 8, 0, 45, 18, 5, 54, 13, 45, 'x')
    t.fill(12, 1, 44, 14, 3, 44, 'air')
    shell(t, 26, 0, 45, 40, 5, 54, DARK_CONCRETE)
    door_gap(t, 33, 1, 44, 2)
    door_gap(t, 33, 1, 45, 2)
    t.fill(28, 0, 47, 38, 0, 53, 'water')
    t.fill(27, 1, 46, 39, 1, 53, 'air')
    supplies(t, 36, 1, 52, 2)
    spawner(t, 29, 1, 51, 'minecraft:spider')
    webs(t, 27, 2, 46, 39, 4, 53, 18)
    for x in range(8, 40, 6):
        lamp(t, x, 4, 42)
    lamp(t, 33, 4, 49)
    rubble(t, 5, 1, 41, 40, 43, 14)
    t.fill(21, 1, 41, 22, G, 42, 'air')
    for y in range(1, G):
        t.set(21, y, 43, 'ladder', {'facing': 'north'})
    t.fill(20, G - 1, 40, 23, G - 1, 43, 'polished_andesite')
    t.fill(21, G - 1, 41, 22, G - 1, 43, 'air')
    t.set(20, G, 40, 'iron_bars')
    t.set(23, G, 40, 'iron_bars')
    # the hall's lights (dead), cobwebs high up, rubble, a hole in the roof with vines and light falling in
    for x in range(8, 42, 8):
        for z in range(10, 36, 8):
            lamp(t, x, G + 11, z)
    webs(t, x0 + 2, G + 8, z0 + 2, x1 - 2, G + 11, z1 - 2, 40)
    for x in range(18, 25):
        for z in range(14, 22):
            if math.hypot(x - 21, z - 18) < 3.4:
                t.set(x, G + 13, z, 'air')
                t.set(x, G + 14, z, 'air')
    for x in range(19, 24):
        t.set(x, G, 18, rnd.choice(RUBBLE))
    rubble(t, 18, G, z0 + 3, 23, z1 - 3, 14)
    rubble(t, x1 - 9, G, z0 + 3, x1 - 3, z1 - 4, 8)
    # outside: pilasters down the walls, a cornice, the burster ribs on the roof, lintels over the sea gates
    for y in range(1, G + 15):
        for x in range(x0, x1 + 1, 6):
            for z in (z0, z1):
                if t.get(x, y, z) not in (None, 'minecraft:air', 'minecraft:water') and 'copper' not in (t.get(x, y, z) or '') \
                        and 'iron' not in (t.get(x, y, z) or ''):
                    t.set(x, y, z, 'light_gray_concrete')
        for z in range(z0, z1 + 1, 6):
            for x in (x0, x1):
                if t.get(x, y, z) not in (None, 'minecraft:air'):
                    t.set(x, y, z, 'light_gray_concrete')
    for x in range(x0, x1 + 1):
        for z in (z0 - 1,):
            t.set(x, G + 13, z, 'polished_andesite')
            t.set(x, G + 14, z, 'polished_andesite')
    for (dx0, dx1) in ((6, 17), (24, 35)):
        for x in range(dx0 - 1, dx1 + 2):
            t.set(x, G + 9, z0, 'polished_andesite')
            t.set(x, G + 10, z0, 'polished_andesite')
        t.fill(dx0, 0, 0, dx1, 0, z0 - 1, 'gravel')
        t.fill(dx0, 1, 0, dx1, G - 1, z0 - 1, 'water')                  # the channel out to sea
        for x in range(dx0, dx1 + 1):
            t.set(x, 1, z0, 'water')
            t.set(x, 1, z0 + 1, 'water')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if t.get(x, G + 14, z) in (None, 'minecraft:air'):
                continue
            if (x - x0) % 3 == 0:
                if rnd.random() > 0.06:
                    t.set(x, G + 15, z, 'light_gray_concrete' if rnd.random() > 0.15 else 'mossy_stone_bricks')
            elif rnd.random() < 0.25:
                t.set(x, G + 15, z, rnd.choice(['moss_carpet', 'moss_carpet', 'moss_block']))
    # the land entrance: a framed opening, a warning sign, bars half across it
    for y in range(G, G + 4):
        for x in (22, 23, 24):
            t.set(x, y, z1, 'air')
            t.set(x, y, z1 - 1, 'air')
    for y in range(G, G + 5):
        t.set(21, y, z1, 'polished_andesite')
        t.set(25, y, z1, 'polished_andesite')
    for x in range(21, 26):
        t.set(x, G + 4, z1, 'polished_andesite')
    t.set(22, G + 3, z1, 'iron_bars')
    t.set(23, G + 3, z1, 'iron_bars')
    t.set(20, G, z1 + 1, f'{MOD}:pictogram_sign', {'facing': 'south', 'variant': '3'})
    t.set(26, G, z1 + 1, f'{MOD}:oil_drum', {'facing': 'south', 'variant': '1'})
    t.fill(0, G - 1, z1 + 1, W - 1, G - 1, D - 1, [('stone', 3), ('dirt', 2), ('gravel', 1)])
    t.fill(20, G - 1, z1 + 1, 26, G - 1, D - 1, [('gravel', 2), ('cracked_stone_bricks', 1)])
    t.fill(21, G - 1, 41, 22, G - 1, 43, 'air')
    t.mob(24, G, D - 2, f'{MOD}:mercenary', 0)
    t.mob(20, G, 30, f'{MOD}:mercenary', 90)
    t.mob(x1 - 4, gy + 1, 20, f'{MOD}:mercenary', 270)
    vines(t, x0, G, x1, G + 13, z1 + 1, 'north')
    decay(t, x0, 0, z0, x1, H - 1, z1, hole=0.025, moss=0.12, crack=0.12)
    return t, G


# ------------------------------------------------------------------ worldgen

BIOMES = {
    'ruin_radar': ['plains', 'sunflower_plains', 'meadow', 'windswept_hills', 'savanna', 'snowy_plains', 'taiga', 'forest'],
    'ruin_missile': ['desert', 'badlands', 'plains', 'savanna', 'snowy_plains', 'savanna_plateau'],
    'ruin_sub_pen': ['beach', 'stony_shore', 'snowy_beach'],
}


def worldgen(names_g):
    for name, g in names_g:
        element = {'location': f'{MOD}:{name}', 'processors': 'minecraft:empty', 'projection': 'rigid',
                   'element_type': f'{MOD}:sunken_pool_element', 'ground_level_delta': g + 1}
        wjson(f'worldgen/template_pool/{name}/start.json', {'fallback': 'minecraft:empty', 'elements': [{'weight': 1, 'element': element}]})
        wjson(f'worldgen/structure/{name}.json', {
            'type': 'minecraft:jigsaw', 'biomes': f'#{MOD}:has_structure/{name}', 'step': 'surface_structures',
            'terrain_adaptation': 'beard_thin', 'start_pool': f'{MOD}:{name}/start', 'size': 1,
            'start_height': {'absolute': -g}, 'project_start_to_heightmap': 'WORLD_SURFACE_WG',
            'max_distance_from_center': 80, 'use_expansion_hack': False, 'spawn_overrides': {}})
        wjson(f'tags/worldgen/biome/has_structure/{name}.json', {'values': [f'minecraft:{b}' for b in BIOMES[name]]})
    # one placement for all three: rare (about one in 1100 x 1100 blocks), away from villages
    wjson('worldgen/structure_set/ruins.json', {
        'structures': [{'structure': f'{MOD}:{n}', 'weight': 1} for n, _ in names_g],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 64, 'separation': 26, 'salt': 771349,
                      'exclusion_zone': {'other_set': 'minecraft:villages', 'chunk_count': 6}}})
    wjson('tags/worldgen/structure/ruins.json', {'values': [f'{MOD}:{n}' for n, _ in names_g]})


if __name__ == '__main__':
    done = []
    for name, fn in (('ruin_radar', radar), ('ruin_missile', missile), ('ruin_sub_pen', sub_pen)):
        t, g = fn()
        n = t.save(name)
        print(f'{name}: {t.w}x{t.h}x{t.d}, ground {g}, {n} blocks, {len(t.entities)} mercenaries')
        done.append((name, g))
    worldgen(done)
