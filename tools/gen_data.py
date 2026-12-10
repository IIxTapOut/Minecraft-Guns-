#!/usr/bin/env python3
"""Generates recipes, lang files, damage types, tags and sounds.json for Modern Arms."""
import json, os

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources')
MOD = 'modernarms'

def write(path, obj):
    full = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, 'w', encoding='utf-8') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write('\n')

GUNS = ['glock_17', 'm1911', 'desert_eagle', 'mp5', 'uzi', 'p90', 'ak47', 'm4a1', 'aug',
        'remington_870', 'benelli_m4', 'svd', 'm24', 'barrett_m82', 'm249', 'pkm',
        'sw_686', 'double_barrel', 'mosin_nagant', 'rpg7', 'm72_law', 'm320',
        'mp7', 'ak74', 'g36', 'scar_h', 'spas_12', 'awm', 'rpk', 'm32', 'mp5sd', 'm110',
        'p8', 'g95', 'g28', 'mg5', 'pzf3']

# ------------------------------------------------------------------ recipes
def shaped(name, pattern, keys, result, count=1, group=None):
    # a blueprint in the grid: the recipe is guarded by it instead (learned once, unlocked for good)
    bp = None
    for k, v in list(keys.items()):
        if v.startswith(f'{MOD}:blueprint_'):
            bp = v[len(f'{MOD}:blueprint_'):]
            pattern = [row.replace(k, ' ') for row in pattern]
            keys = {kk: vv for kk, vv in keys.items() if kk != k}
    if bp:
        pattern = [row for row in pattern if row.strip()]
        lo = min(len(r) - len(r.lstrip()) for r in pattern)
        hi = max(len(r.rstrip()) for r in pattern)
        pattern = [r[lo:hi].ljust(hi - lo) for r in pattern]
    key = {}
    for k, v in keys.items():
        key[k] = {'tag': v[1:]} if v.startswith('#') else {'item': v}
    r = {'type': f'{MOD}:blueprint_shaped' if bp else 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': pattern, 'key': key,
         'result': {'id': result, 'count': count}}
    if bp: r['blueprint'] = bp
    if group: r['group'] = group
    write(f'data/{MOD}/recipe/{name}.json', r)

def shapeless(name, ingredients, result, count=1, group=None):
    ing = [{'tag': i[1:]} if i.startswith('#') else {'item': i} for i in ingredients]
    r = {'type': 'minecraft:crafting_shapeless', 'category': 'equipment', 'ingredients': ing,
         'result': {'id': result, 'count': count}}
    if group: r['group'] = group
    write(f'data/{MOD}/recipe/{name}.json', r)

M = lambda n: f'{MOD}:{n}'
I = 'minecraft:iron_ingot'; N = 'minecraft:iron_nugget'; X = 'minecraft:iron_block'
C = 'minecraft:copper_ingot'; G = 'minecraft:gunpowder'; F = 'minecraft:flint'

# parts
shaped('short_barrel', ['IIN'], {'I': I, 'N': N}, M('short_barrel'), group='gun_parts')
shaped('barrel', ['III'], {'I': I}, M('barrel'), group='gun_parts')
shaped('long_barrel', ['BBI'], {'B': M('barrel'), 'I': I}, M('long_barrel'), group='gun_parts')
shaped('heavy_barrel', ['XLX', ' D '], {'X': X, 'L': M('long_barrel'), 'D': 'minecraft:diamond'}, M('heavy_barrel'), group='gun_parts')
shaped('trigger_group', [' T ', 'IRI'], {'T': 'minecraft:tripwire_hook', 'I': I, 'R': 'minecraft:redstone'}, M('trigger_group'), group='gun_parts')
shaped('receiver', ['III', 'ITI'], {'I': I, 'T': M('trigger_group')}, M('receiver'), group='gun_parts')
shaped('gas_system', ['IPI', ' R '], {'I': I, 'P': 'minecraft:piston', 'R': 'minecraft:redstone'}, M('gas_system'), group='gun_parts')
shaped('wooden_stock', ['PPS', '  P'], {'P': '#minecraft:planks', 'S': 'minecraft:stick'}, M('wooden_stock'), group='gun_parts')
shaped('polymer_stock', ['IDI', '  I'], {'I': I, 'D': 'minecraft:black_dye'}, M('polymer_stock'), group='gun_parts')

R = M('receiver'); SB = M('short_barrel'); B = M('barrel'); LB = M('long_barrel'); HB = M('heavy_barrel')
GS = M('gas_system'); WS = M('wooden_stock'); PS = M('polymer_stock')
D = 'minecraft:black_dye'; SG = 'minecraft:spyglass'
gun_recipes = {
    'glock_17':      (['RS', 'D '], {'R': R, 'S': SB, 'D': D}),
    'm1911':         (['RS', 'I '], {'R': R, 'S': SB, 'I': I}),
    'desert_eagle':  (['RB', 'X '], {'R': R, 'B': B, 'X': X}),
    'mp5':           (['PRS', ' I '], {'P': PS, 'R': R, 'S': SB, 'I': I}),
    'uzi':           (['IRS', ' I '], {'I': I, 'R': R, 'S': SB}),
    'p90':           (['PRS', 'DID'], {'P': PS, 'R': R, 'S': SB, 'D': D, 'I': I}),
    'ak47':          (['WRB', ' IG'], {'W': WS, 'R': R, 'B': B, 'I': I, 'G': GS}),
    'm4a1':          (['PRB', ' IG'], {'P': PS, 'R': R, 'B': B, 'I': I, 'G': GS}),
    'aug':           (['PRB', 'SIG'], {'P': PS, 'R': R, 'B': B, 'S': SG, 'I': I, 'G': GS}),
    'remington_870': (['WRL', ' P '], {'W': WS, 'R': R, 'L': LB, 'P': '#minecraft:planks'}),
    'benelli_m4':    (['PRL', ' G '], {'P': PS, 'R': R, 'L': LB, 'G': GS}),
    'svd':           (['WRL', 'SIG'], {'W': WS, 'R': R, 'L': LB, 'S': SG, 'I': I, 'G': GS}),
    'm24':           (['WRL', 'SD '], {'W': WS, 'R': R, 'L': LB, 'S': SG, 'D': 'minecraft:diamond'}),
    'barrett_m82':   (['PRH', 'SGN'], {'P': PS, 'R': R, 'H': HB, 'S': SG, 'G': GS, 'N': 'minecraft:netherite_ingot'}),
    'm249':          (['PRB', 'IGX'], {'P': PS, 'R': R, 'B': LB, 'I': I, 'G': GS, 'X': X}),
    'pkm':           (['WRL', 'IGX'], {'W': WS, 'R': R, 'L': LB, 'I': I, 'G': GS, 'X': X}),
    # early survival guns: no receiver (no redstone-heavy parts) and no blueprint
    'sw_686':        (['IIS', 'PT '], {'I': I, 'S': SB, 'P': '#minecraft:planks', 'T': M('trigger_group')}),
    'double_barrel': (['WTB', '  B'], {'W': WS, 'T': M('trigger_group'), 'B': B}),
    'mosin_nagant':  (['WTL', 'I  '], {'W': WS, 'T': M('trigger_group'), 'L': LB, 'I': I}),
    # launchers: the RPG has a reusable tube and optic, the M72 is a throwaway tube around a 66 mm rocket
    'rpg7':          (['WLS', ' TI'], {'W': WS, 'L': LB, 'S': SG, 'T': M('trigger_group'), 'I': I}),
    'm72_law':       (['IRI', ' H '], {'I': I, 'R': M('rocket_66mm'), 'H': 'minecraft:tripwire_hook'}),
    'm320':          (['IBT', ' P '], {'I': I, 'B': SB, 'T': M('trigger_group'), 'P': PS}),
    'm32':           (['PRB', 'ITI'], {'P': PS, 'R': 'minecraft:clock', 'B': SB, 'I': I, 'T': M('trigger_group')}),
    # stage 2
    'mp7':           (['PRS', ' D '], {'P': PS, 'R': R, 'S': SB, 'D': D}),
    'ak74':          (['PRB', ' IG'], {'P': PS, 'R': R, 'B': B, 'I': I, 'G': GS}),
    'g36':           (['PRB', 'SDG'], {'P': PS, 'R': R, 'B': B, 'S': SG, 'D': D, 'G': GS}),
    'scar_h':        (['PRL', 'IGI'], {'P': PS, 'R': R, 'L': LB, 'I': I, 'G': GS}),
    'spas_12':       (['IRL', ' GP'], {'I': I, 'R': R, 'L': LB, 'G': GS, 'P': PS}),
    'awm':           (['PRH', 'SDI'], {'P': PS, 'R': R, 'H': HB, 'S': SG, 'D': 'minecraft:diamond', 'I': I}),
    'rpk':           (['WRL', 'IGI'], {'W': WS, 'R': R, 'L': LB, 'I': I, 'G': GS}),
    # stage 3: the MP5SD needs a suppressor for its barrel, the M110 a scope on top of the 7.62 rifle parts
    'mp5sd':         (['PRS', ' U '], {'P': PS, 'R': R, 'S': SB, 'U': M('suppressor')}),
    'm110':          (['PRL', 'SGI'], {'P': PS, 'R': R, 'L': LB, 'S': SG, 'G': GS, 'I': I}),
    # Bundeswehr: P8 like a pistol, G95 and G28 on the AR pattern, the MG5 belt-fed, the Panzerfaust's sight unit
    'p8':            (['IIS', ' TP'], {'I': I, 'S': SB, 'T': M('trigger_group'), 'P': PS}),
    'g95':           (['PRB', 'GDG'], {'P': PS, 'R': R, 'B': B, 'G': GS, 'D': D}),
    'g28':           (['PRL', 'SGD'], {'P': PS, 'R': R, 'L': LB, 'S': SG, 'G': GS, 'D': D}),
    'mg5':           (['PRH', 'IGX'], {'P': PS, 'R': R, 'H': HB, 'I': I, 'G': GS, 'X': X}),
    'pzf3':          (['SGI', 'PT '], {'S': SG, 'G': 'minecraft:glass_pane', 'I': I, 'P': PS, 'T': M('trigger_group')}),
}
# blueprints (kept when crafting) gate everything but the simple pistols and the pump shotgun
BLUEPRINTS = {'smg': ['mp5', 'uzi', 'p90', 'mp7', 'mp5sd', 'benelli_m4', 'spas_12'], 'rifle': ['ak47', 'm4a1', 'aug', 'ak74', 'g36', 'g95', 'scar_h'],
              'marksman': ['svd', 'm24', 'm110', 'g28', 'barrett_m82', 'awm'], 'lmg': ['m249', 'pkm', 'rpk', 'mg5', 'hmg_tripod'],
              'launcher': ['rpg7', 'm72_law', 'pzf3', 'm320', 'm32', 'mortar'], 'armor': ['tank', 'ifv', 'rocket_truck', 'attack_helicopter']}
GUN_BLUEPRINT = {g: b for b, gs in BLUEPRINTS.items() for g in gs}
for gun, (pat, keys) in gun_recipes.items():
    if gun in GUN_BLUEPRINT:
        assert len(pat) < 3 and len(pat[0]) == 3, gun
        pat = pat + [' Z ']
        keys = dict(keys, Z=M('blueprint_' + GUN_BLUEPRINT[gun]))
    shaped(gun, pat, keys, M(gun), group='guns')
for b in BLUEPRINTS:
    # copy: the original is handed back, so this yields one extra blueprint
    shapeless(f'blueprint_{b}_copy', [M('blueprint_' + b), 'minecraft:paper', 'minecraft:paper', 'minecraft:paper', 'minecraft:blue_dye'],
              M('blueprint_' + b), 1, group='blueprints')

# ammo: copper case + gunpowder charge + iron projectile
ammo = {
    'ammo_9mm':     ([C, G, N], 48),
    'ammo_45acp':   ([C, G, N, N], 40),
    'ammo_357':     ([C, G, N, N], 32),
    'ammo_50ae':    ([C, C, G, N, N], 24),
    'ammo_57x28':   ([C, G, N, F], 60),
    'ammo_556':     ([C, G, G, N], 48),
    'ammo_762x39':  ([C, G, G, N, N], 40),
    'ammo_762x54r': ([C, C, G, G, N, N], 32),
    'ammo_762x51':  ([C, C, G, G, N, N, N], 40),
    'ammo_12g':     (['minecraft:paper', C, G, N, N, N], 24),
    'ammo_50bmg':   ([C, C, C, G, G, G, I], 32),
    'ammo_46x30':   ([C, G, N, F], 60),
    'ammo_545x39':  ([C, G, G, N], 48),
    'ammo_338lm':   ([C, C, G, G, G, N, N, N], 20),
}
for name, (ing, count) in ammo.items():
    shapeless(name, ing, M(name), count, group='ammo')
# variants: AP = hardened steel core (iron + flint), tracer = glowstone pyrotechnic charge in the base
AP_CALS = ['ammo_556', 'ammo_762x39', 'ammo_762x54r', 'ammo_762x51', 'ammo_50bmg', 'ammo_57x28', 'ammo_46x30', 'ammo_545x39', 'ammo_338lm']
TRACER_CALS = ['ammo_556', 'ammo_762x39', 'ammo_762x54r', 'ammo_762x51', 'ammo_50bmg', 'ammo_545x39', 'ammo_338lm']
for name in AP_CALS:
    shapeless(f'{name}_ap', [M(name)] * 8 + [I], M(f'{name}_ap'), 8, group='ammo_ap')
for name in TRACER_CALS:
    shapeless(f'{name}_tracer', [M(name)] * 8 + ['minecraft:glowstone_dust'], M(f'{name}_tracer'), 8, group='ammo_tracer')
shapeless('ammo_12g_slug', ['minecraft:paper', C, G, I], M('ammo_12g_slug'), 12, group='ammo')

# attachments
shaped('red_dot', [' G ', 'IRI'], {'G': 'minecraft:glass_pane', 'I': I, 'R': 'minecraft:redstone'}, M('red_dot'))
shaped('acog', [' S ', 'IRI'], {'S': SG, 'I': I, 'R': 'minecraft:redstone'}, M('acog'))
shaped('suppressor', ['IWI', 'IWI'], {'I': I, 'W': '#minecraft:wool'}, M('suppressor'))
shaped('grip', ['II', ' L'], {'I': I, 'L': 'minecraft:leather'}, M('grip'))
shaped('extended_mag', ['ITI', 'III'], {'I': I, 'T': 'minecraft:tripwire_hook'}, M('extended_mag'))
shaped('variable_scope', ['ASA', 'IRI'], {'A': 'minecraft:amethyst_shard', 'S': SG, 'I': I, 'R': 'minecraft:redstone'}, M('variable_scope'))
shaped('bipod', ['III', 'S S'], {'I': I, 'S': 'minecraft:stick'}, M('bipod'))
shaped('flashlight', ['IGP'], {'I': I, 'G': 'minecraft:glowstone_dust', 'P': 'minecraft:glass_pane'}, M('flashlight'))
shaped('frag_grenade', [' N ', 'IGI', 'IGI'], {'N': N, 'I': I, 'G': G}, M('frag_grenade'), 4)
shaped('flashbang', [' N ', 'IGI', 'ILI'], {'N': N, 'I': I, 'G': G, 'L': 'minecraft:glowstone_dust'}, M('flashbang'), 2)
shaped('smoke_grenade', [' N ', 'ICI', 'IGI'], {'N': N, 'I': I, 'G': G, 'C': 'minecraft:charcoal'}, M('smoke_grenade'), 2)
shaped('illum_grenade', [' N ', 'ILI', 'IGI'], {'N': N, 'I': I, 'G': G, 'L': 'minecraft:glowstone'}, M('illum_grenade'), 2)
shaped('incendiary_grenade', [' N ', 'IBI', 'IGI'], {'N': N, 'I': I, 'G': G, 'B': 'minecraft:blaze_powder'}, M('incendiary_grenade'), 2)
shaped('gunsmith_table', ['III', 'PTP', 'P P'], {'I': I, 'T': 'minecraft:crafting_table', 'P': '#minecraft:planks'}, M('gunsmith_table'))
shaped('ballistic_helmet', ['III', 'ILI'], {'I': I, 'L': 'minecraft:leather'}, M('ballistic_helmet'))
shapeless('ballistic_plate', [I, I, I, 'minecraft:brick'], M('ballistic_plate'))
shaped('plate_carrier', ['L L', 'PWP', 'LPL'], {'L': 'minecraft:leather', 'P': M('ballistic_plate'), 'W': '#minecraft:wool'}, M('plate_carrier'))
shapeless('bandage', ['#minecraft:wool', 'minecraft:string'], M('bandage'), 3)
shapeless('medkit', [M('bandage')] * 3 + ['minecraft:glistering_melon_slice', 'minecraft:honey_bottle', 'minecraft:leather'], M('medkit'))
shaped('barbed_wire', ['N N', ' I ', 'N N'], {'N': N, 'I': I}, M('barbed_wire'), 3)
shaped('claymore', [' T ', 'IGI'], {'T': 'minecraft:tripwire_hook', 'G': M('frag_grenade'), 'I': I}, M('claymore'))
shapeless('sandbags', ['#minecraft:wool'] + ['#c:sands'] * 4, M('sandbags'), 4)
shaped('laser', ['IRA'], {'I': I, 'R': 'minecraft:redstone', 'A': 'minecraft:amethyst_shard'}, M('laser'))
write(f'data/{MOD}/recipe/attach_attachment.json', {'type': f'{MOD}:attachment', 'category': 'equipment'})

# ------------------------------------------------------------------ mercenaries & structure loot
write(f'data/{MOD}/neoforge/biome_modifier/mercenary_spawns.json', {
    'type': 'neoforge:add_spawns', 'biomes': '#minecraft:is_overworld',
    'spawners': {'type': f'{MOD}:mercenary', 'weight': 4, 'minCount': 1, 'maxCount': 3}})


def item_entry(name, weight, lo=1, hi=1):
    e = {'type': 'minecraft:item', 'name': name, 'weight': weight}
    if hi > 1:
        e['functions'] = [{'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': lo, 'max': hi}}]
    return e


PART_IDS = ['short_barrel', 'barrel', 'long_barrel', 'heavy_barrel', 'trigger_group', 'receiver', 'gas_system',
            'wooden_stock', 'polymer_stock']
common_ammo = ['ammo_9mm', 'ammo_45acp', 'ammo_357', 'ammo_556', 'ammo_762x39', 'ammo_12g']
small = ([item_entry(M(p), 5) for p in PART_IDS]
         + [item_entry(M(a), 4, 4, 14) for a in common_ammo]
         + [item_entry(M('frag_grenade'), 2, 1, 2), item_entry(M('flashbang'), 1), item_entry(M('smoke_grenade'), 1)]
         + [item_entry(M(a), 1) for a in ('red_dot', 'grip', 'suppressor', 'flashlight')]
         + [item_entry(M(g), 1) for g in ('sw_686', 'double_barrel')]
         + [item_entry(M('blueprint_smg'), 1), item_entry(M('blueprint_rifle'), 1)]
         + [item_entry(M('bandage'), 3, 1, 3)]
         + [{'type': 'minecraft:empty', 'weight': 14}])
large = ([item_entry(M(p), 4) for p in PART_IDS]
         + [item_entry(M(a), 3, 8, 24) for a in common_ammo + ['ammo_762x51', 'ammo_762x54r', 'ammo_57x28', 'ammo_545x39', 'ammo_46x30']]
         + [item_entry(M('ammo_338lm'), 1, 4, 10)]
         + [item_entry(M(a), 1, 4, 12) for a in ('ammo_556_ap', 'ammo_762x39_tracer', 'ammo_12g_slug')]
         + [item_entry(M('frag_grenade'), 3, 1, 3), item_entry(M('flashbang'), 2, 1, 2), item_entry(M('smoke_grenade'), 2, 1, 2)]
         + [item_entry(M(a), 2) for a in ('red_dot', 'acog', 'grip', 'suppressor', 'extended_mag', 'laser', 'flashlight', 'bipod')]
         + [item_entry(M(g), 1) for g in ('glock_17', 'm1911', 'mp5', 'uzi', 'ak47', 'remington_870', 'sw_686', 'double_barrel', 'mosin_nagant',
                                          'ak74', 'mp7', 'spas_12')]
         + [item_entry(M('blueprint_' + b), 2 if b in ('smg', 'rifle') else 1) for b in BLUEPRINTS]
         + [item_entry(M('medkit'), 2), item_entry(M('ballistic_helmet'), 1), item_entry(M('plate_carrier'), 1)]
         + [item_entry(M('m72_law'), 1), item_entry(M('rocket_pg7'), 1, 1, 2), item_entry(M('grenade_40mm'), 2, 2, 6),
            item_entry(M('mortar_shell'), 1, 2, 4)]
         + [item_entry(M(g), 1) for g in ('binoculars', 'night_vision_goggles', 'ghillie_suit', 'ammo_pouches')]
         + [{'type': 'minecraft:empty', 'weight': 6}])
write(f'data/{MOD}/loot_table/chests/arms_cache_small.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': small}]})
write(f'data/{MOD}/loot_table/chests/arms_cache_large.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 2, 'max': 4}, 'entries': large}]})
SMALL_CHESTS = ['simple_dungeon', 'abandoned_mineshaft', 'shipwreck_supply', 'village/village_weaponsmith',
                'desert_pyramid', 'jungle_temple', 'buried_treasure', 'ruined_portal']
LARGE_CHESTS = ['pillager_outpost', 'woodland_mansion', 'stronghold_corridor', 'ancient_city', 'bastion_other',
                'end_city_treasure']
for name, chests in (('arms_cache_small', SMALL_CHESTS), ('arms_cache_large', LARGE_CHESTS)):
    write(f'data/{MOD}/loot_modifiers/{name}.json', {
        'type': 'neoforge:add_table',
        'conditions': [{'condition': 'minecraft:any_of', 'terms': [
            {'condition': 'neoforge:loot_table_id', 'loot_table_id': f'minecraft:chests/{c}'} for c in chests]}],
        'table': f'{MOD}:chests/{name}'})
write('data/neoforge/loot_modifiers/global_loot_modifiers.json', {
    'replace': False, 'entries': [f'{MOD}:arms_cache_small', f'{MOD}:arms_cache_large']})

# ------------------------------------------------------------------ damage types & tags
write(f'data/{MOD}/damage_type/bullet.json', {'message_id': f'{MOD}.bullet', 'exhaustion': 0.1, 'scaling': 'never'})
write(f'data/{MOD}/damage_type/shrapnel.json', {'message_id': f'{MOD}.shrapnel', 'exhaustion': 0.1, 'scaling': 'never'})
write(f'data/{MOD}/damage_type/headshot.json', {'message_id': f'{MOD}.headshot', 'exhaustion': 0.1, 'scaling': 'never'})
write(f'data/{MOD}/damage_type/backblast.json', {'message_id': f'{MOD}.backblast', 'exhaustion': 0.1, 'scaling': 'never', 'effects': 'burning'})
write(f'data/{MOD}/damage_type/bleeding.json', {'message_id': f'{MOD}.bleeding', 'exhaustion': 0.0, 'scaling': 'never'})
write('data/minecraft/tags/damage_type/bypasses_armor.json', {'values': [f'{MOD}:bleeding']})
write('data/minecraft/tags/damage_type/no_impact.json', {'values': [f'{MOD}:bleeding']})
dt = [f'{MOD}:bullet', f'{MOD}:headshot', f'{MOD}:shrapnel']
write('data/minecraft/tags/damage_type/bypasses_cooldown.json', {'values': dt})
write('data/minecraft/tags/damage_type/no_knockback.json', {'values': dt + [f'{MOD}:bleeding', f'{MOD}:barbed_wire']})
write('data/minecraft/tags/damage_type/is_player_attack.json', {'values': []})
os.remove(os.path.join(ROOT, 'data/minecraft/tags/damage_type/is_player_attack.json'))

# ------------------------------------------------------------------ sounds.json
sounds = {}
def snd(name, files, subtitle):
    sounds[name] = {'subtitle': f'subtitles.{MOD}.{subtitle}',
                    'sounds': [{'name': f'{MOD}:{f}', 'attenuation_distance': 16} for f in files]}
for g in GUNS:
    # the M32 shares the M320's files, the MP5SD only ever sounds suppressed
    src_ = {'m32': 'm320', 'mp5sd': 'suppressed_pistol', 'pzf3': 'rpg7'}.get(g, g)
    snd(f'{g}_shot', [f'shot/{src_}_{i}' for i in range(1, 4)], 'shot')
# the M32 fires the same 40 mm 'bloop' as the M320, a touch deeper from the longer barrel
for s_ in sounds['m32_shot']['sounds']: s_['pitch'] = 0.92
snd('suppressed_pistol', [f'shot/suppressed_pistol_{i}' for i in range(1, 4)], 'suppressed')
snd('suppressed_rifle', [f'shot/suppressed_rifle_{i}' for i in range(1, 4)], 'suppressed')
for c in ('pistol', 'rifle', 'heavy'):
    snd(f'distant_{c}', [f'shot/distant_{c}_{i}' for i in range(1, 4)], 'distant_shot')
snd('slide_release', ['mech/slide_release'], 'reload')
snd('grenade_explosion', [f'grenade/explosion_{i}' for i in range(1, 4)], 'explosion')
snd('flashbang', ['grenade/flashbang'], 'flashbang')
snd('grenade_pin', ['grenade/pin'], 'grenade_pin')
snd('flash_ring', ['grenade/ring'], 'flash_ring')
snd('grenade_bounce', ['grenade/bounce_1', 'grenade/bounce_2'], 'grenade_bounce')
sounds['plane'] = {'subtitle': f'subtitles.{MOD}.plane', 'sounds': [{'name': f'{MOD}:event/plane', 'attenuation_distance': 64, 'stream': True}]}
for n, sub in [('mag_out', 'reload'), ('mag_in', 'reload'), ('charge', 'reload'), ('bolt', 'bolt'),
               ('pump', 'pump'), ('shell_insert', 'reload'), ('belt', 'reload'), ('dry_fire', 'dry_fire'),
               ('break_open', 'reload'), ('break_close', 'reload'),
               ('fire_mode', 'fire_mode'), ('attach', 'attach')]:
    snd(n, [f'mech/{n}'], sub)
snd('hit_marker', ['ui/hit_marker'], 'hit')
snd('headshot', ['ui/headshot'], 'headshot')
snd('impact', [f'impact/impact_{i}' for i in range(1, 4)], 'impact')
snd('flyby', ['impact/flyby'], 'flyby')
write(f'assets/{MOD}/sounds.json', sounds)

# ------------------------------------------------------------------ language
names_de = {
    'glock_17': 'Glock 17', 'm1911': 'Colt M1911', 'desert_eagle': 'Desert Eagle .50',
    'mp5': 'HK MP5', 'uzi': 'UZI', 'p90': 'FN P90', 'ak47': 'AK-47', 'm4a1': 'M4A1', 'aug': 'Steyr AUG',
    'remington_870': 'Remington 870', 'benelli_m4': 'Benelli M4', 'svd': 'SVD Dragunov',
    'm24': 'M24 SWS', 'barrett_m82': 'Barrett M82A1', 'm249': 'FN M249', 'pkm': 'PKM',
    'sw_686': 'S&W Model 686', 'mosin_nagant': 'Mosin-Nagant M91/30',
    'rpg7': 'RPG-7', 'm72_law': 'M72 LAW', 'm320': 'HK M320', 'm32': 'Milkor M32A1 MGL',
    'mp7': 'HK MP7A1', 'ak74': 'AK-74M', 'g36': 'HK G36', 'scar_h': 'FN SCAR-H', 'spas_12': 'Franchi SPAS-12',
    'awm': 'Accuracy International AWM', 'rpk': 'RPK', 'mp5sd': 'HK MP5SD6', 'm110': 'Knight\'s M110 SASS',
    'p8': 'HK P8', 'g95': 'HK G95A1 (HK416)', 'g28': 'HK G28', 'mg5': 'HK MG5', 'pzf3': 'Panzerfaust 3',
}
ammo_names = {
    'ammo_9mm': '9×19mm', 'ammo_45acp': '.45 ACP', 'ammo_357': '.357 Magnum', 'ammo_50ae': '.50 AE', 'ammo_57x28': '5,7×28mm',
    'ammo_556': '5,56×45mm NATO', 'ammo_762x39': '7,62×39mm', 'ammo_762x54r': '7,62×54mmR',
    'ammo_762x51': '7,62×51mm NATO', 'ammo_12g': '12 Gauge', 'ammo_50bmg': '.50 BMG',
    'ammo_46x30': '4,6×30mm', 'ammo_545x39': '5,45×39mm', 'ammo_338lm': '.338 Lapua Magnum',
}
ammo_names_en = {k: v.replace(',', '.') for k, v in ammo_names.items()}

def lang(de):
    L = {}
    L['itemGroup.modernarms'] = 'Modern Arms'
    for g, n in names_de.items(): L[f'item.{MOD}.{g}'] = n
    L[f'item.{MOD}.double_barrel'] = 'Doppelflinte' if de else 'Double-Barrel Shotgun'
    for a, n in (ammo_names if de else ammo_names_en).items():
        L[f'item.{MOD}.{a}'] = (f'{n} Patronen' if de else f'{n} Rounds') if a != 'ammo_12g' else ('12 Gauge Schrotpatronen' if de else '12 Gauge Shells')
        if a in AP_CALS:
            L[f'item.{MOD}.{a}_ap'] = f'{n} Panzerbrechend (AP)' if de else f'{n} Armor-Piercing Rounds'
        if a in TRACER_CALS:
            L[f'item.{MOD}.{a}_tracer'] = f'{n} Leuchtspur' if de else f'{n} Tracer Rounds'
    L[f'item.{MOD}.ammo_12g_slug'] = '12 Gauge Flintenlaufgeschosse' if de else '12 Gauge Slugs'
    t = (lambda d, e: d) if de else (lambda d, e: e)
    parts = {'short_barrel': ('Kurzer Lauf', 'Short Barrel'), 'barrel': ('Lauf', 'Barrel'),
             'long_barrel': ('Langer Lauf', 'Long Barrel'), 'heavy_barrel': ('Schwerer Lauf', 'Heavy Barrel'),
             'trigger_group': ('Abzugsgruppe', 'Trigger Group'), 'receiver': ('Waffengehäuse', 'Receiver'),
             'gas_system': ('Gasdrucklader-System', 'Gas System'), 'wooden_stock': ('Holzschaft', 'Wooden Stock'),
             'polymer_stock': ('Polymerschaft', 'Polymer Stock')}
    for k, (d, e) in parts.items(): L[f'item.{MOD}.{k}'] = t(d, e)
    atts = {'red_dot': ('Rotpunktvisier', 'Red Dot Sight'), 'acog': ('ACOG-Zielfernrohr 4×', 'ACOG Scope 4×'),
            'suppressor': ('Schalldämpfer', 'Suppressor'), 'grip': ('Vordergriff', 'Vertical Grip'),
            'extended_mag': ('Erweitertes Magazin', 'Extended Magazine'),
            'variable_scope': ('Variables Zielfernrohr 2–8×', 'Variable Scope 2–8×'), 'bipod': ('Zweibein', 'Bipod'),
            'flashlight': ('Waffenlicht', 'Weapon Light'), 'laser': ('Laser-Zielmodul', 'Laser Sight')}
    for k, (d, e) in atts.items(): L[f'item.{MOD}.{k}'] = t(d, e)
    eff = {
        'red_dot': ('Zielen: -30% Streuung, leichter Zoom, schnelleres Anlegen', 'ADS: -30% spread, slight zoom, faster aiming'),
        'acog': ('4-fach Zoom mit Absehen, -50% Streuung beim Zielen, langsameres Anlegen', '4× zoom with reticle, -50% ADS spread, slower aiming'),
        'suppressor': ('Viel leiser, kein Mündungsfeuer, für Wärter unhörbar, -15% Rückstoß, -10% Schaden', 'Much quieter, no muzzle flash, inaudible to wardens, -15% recoil, -10% damage'),
        'grip': ('-30% Rückstoß, -20% Streuung aus der Hüfte', '-30% recoil, -20% hip-fire spread'),
        'extended_mag': ('+50% Magazinkapazität (Schrotflinten +2), +15% Nachladezeit', '+50% magazine capacity (shotguns +2), +15% reload time'),
        'variable_scope': ('2–8× Zoom per Mausrad beim Zielen, -60% Streuung beim Zielen, langsames Anlegen (Sturmgewehre, LMGs)',
                           '2–8× zoom via mouse wheel while aiming, -60% ADS spread, slow aiming (rifles, LMGs)'),
        'bipod': ('Geduckt und stillstehend: -60% Rückstoß, -50% Streuung; etwas langsameres Anlegen',
                  'Crouched and standing still: -60% recoil, -50% spread; slightly slower aiming'),
        'flashlight': ('Beleuchtet, worauf du zielst (L: an/aus) – auch gegen Monster-Spawns in Höhlen',
                       'Lights up what you aim at (L: on/off) – also stops mob spawns in caves'),
        'laser': ('-40% Streuung aus der Hüfte, sichtbarer Laserpunkt', '-40% hip-fire spread, visible laser dot'),
    }
    for k, (d, e) in eff.items(): L[f'tooltip.{MOD}.attachment.{k}'] = t(d, e)
    slots = {'optic': ('Optik', 'Optic'), 'muzzle': ('Mündung', 'Muzzle'), 'underbarrel': ('Unterlauf', 'Underbarrel'), 'magazine': ('Magazin', 'Magazine'),
             'side': ('Seitenschiene', 'Side rail')}
    for k, (d, e) in slots.items(): L[f'tooltip.{MOD}.slot.{k}'] = t(d, e)
    classes = {'pistol': ('Pistole', 'Pistol'), 'smg': ('Maschinenpistole', 'Submachine Gun'), 'rifle': ('Sturmgewehr', 'Assault Rifle'),
               'shotgun': ('Schrotflinte', 'Shotgun'), 'sniper': ('Präzisionsgewehr', 'Sniper Rifle'), 'lmg': ('Leichtes Maschinengewehr', 'Light Machine Gun'),
               'launcher': ('Werfer', 'Launcher')}
    for k, (d, e) in classes.items(): L[f'tooltip.{MOD}.class.{k}'] = t(d, e)
    stats = {'caliber': ('Kaliber', 'Caliber'), 'ammo': ('Munition', 'Ammo'), 'damage': ('Schaden', 'Damage'),
             'rpm': ('Schuss/min', 'Rounds/min'), 'velocity': ('Mündungsgeschw.', 'Muzzle velocity'),
             'range': ('Effektive Reichweite', 'Effective range'), 'armor_pen': ('Rüstungsdurchschlag', 'Armor penetration'),
             'modes': ('Feuermodi', 'Fire modes')}
    for k, (d, e) in stats.items(): L[f'tooltip.{MOD}.stat.{k}'] = t(d, e)
    L[f'tooltip.{MOD}.caliber'] = t('Kaliber: %s', 'Caliber: %s')
    L[f'tooltip.{MOD}.installed'] = t('Aufsätze:', 'Attachments:')
    L[f'tooltip.{MOD}.slots'] = t('Aufsatzplätze', 'Attachment slots')
    L[f'tooltip.{MOD}.none'] = t('keine', 'none')
    L[f'tooltip.{MOD}.shift'] = t('[Shift] für Details', '[Shift] for details')
    L[f'tooltip.{MOD}.controls'] = t('LMB Schießen · RMB Zielen · R Nachladen · V Feuermodus · B Munitionsart · L Licht · G Aufsätze abnehmen · K Arme',
                                     'LMB fire · RMB aim · R reload · V fire mode · B ammo type · L light · G remove attachments · K arms')
    L[f'tooltip.{MOD}.attach_hint'] = t('An der Waffenwerkbank anbringen (oder mit der Waffe ins Handwerksraster legen)', 'Fit it at a Gunsmith Table (or combine with a gun in a crafting grid)')
    for k, (d, e) in {'semi': ('Einzelfeuer', 'Semi-auto'), 'burst': ('Feuerstoß (3)', 'Burst (3)'), 'auto': ('Dauerfeuer', 'Full-auto')}.items():
        L[f'firemode.{MOD}.{k}'] = t(d, e)
    L[f'message.{MOD}.fire_mode'] = t('Feuermodus: %s', 'Fire mode: %s')
    L[f'message.{MOD}.no_ammo'] = t('Keine Munition: %s', 'No ammo: %s')
    L[f'message.{MOD}.ammo_kind'] = t('Munition: %s', 'Ammo: %s')
    L[f'message.{MOD}.no_other_ammo'] = t('Keine andere Munitionsart dabei', 'No other ammo type in inventory')
    L[f'key.{MOD}.ammo_type'] = t('Munitionsart wechseln', 'Switch ammo type')
    L[f'key.{MOD}.flashlight'] = t('Waffenlicht an/aus', 'Weapon light on/off')
    L[f'key.{MOD}.arms_mode'] = t('Arme beim Zielen ein-/ausblenden', 'Arms while aiming on/off')
    L[f'message.{MOD}.arms_mode.always'] = t('Arme: immer sichtbar', 'Arms: always visible')
    L[f'message.{MOD}.arms_mode.hide_when_aiming'] = t('Arme: beim Zielen nur die Waffe', 'Arms: weapon only while aiming')
    kinds = {
        'ball': ('Standard', 'Ball', 'Vollmantel, Allrounder', 'Full metal jacket, all-rounder'),
        'ap': ('AP', 'AP', '+30% Rüstungsdurchschlag, bis +35% Schaden gegen gepanzerte Ziele, nutzt Rüstung doppelt ab, durchschlägt 1 Holz-/weichen Block, -10% Schaden gegen Ungepanzerte',
               '+30% armor penetration, up to +35% damage against armored targets, wears armor twice as fast, pierces 1 wooden/soft block, -10% damage against unarmored targets'),
        'tracer': ('Leuchtspur', 'Tracer', 'Sichtbare Flugbahn, kann Ziele und Brennbares entzünden, -5% Schaden',
                   'Visible trajectory, can set targets and flammable blocks alight, -5% damage'),
        'slug': ('Slug', 'Slug', 'Ein schweres Geschoss statt Schrot: präzise bis ~45 m, +20% Rüstungsdurchschlag',
                 'One heavy projectile instead of pellets: accurate to ~45 m, +20% armor penetration'),
    }
    for k, (dn, en, dd, ed) in kinds.items():
        L[f'ammo_kind.{MOD}.{k}'] = t(dn, en)
        L[f'tooltip.{MOD}.ammo_kind.{k}'] = t(dd, ed)
    L[f'tooltip.{MOD}.stat.ammo_kind'] = t('Geladen', 'Loaded')
    L[f'entity.{MOD}.mercenary'] = t('Söldner', 'Mercenary')
    L[f'item.{MOD}.mercenary_spawn_egg'] = t('Söldner-Spawn-Ei', 'Mercenary Spawn Egg')
    L[f'item.{MOD}.frag_grenade'] = t('Splittergranate', 'Frag Grenade')
    L[f'entity.minecraft.villager.{MOD}.gunsmith'] = t('Büchsenmacher', 'Gunsmith')
    for b, (dn, en) in {'smg': ('Maschinenpistolen & Selbstladeflinten', 'Submachine Guns & Semi-Auto Shotguns'),
                        'rifle': ('Sturmgewehre', 'Assault Rifles'), 'marksman': ('Präzisionsgewehre', 'Precision Rifles'),
                        'lmg': ('Maschinengewehre', 'Machine Guns'),
                        'launcher': ('Panzerabwehr & Granatwerfer', 'Anti-Tank & Grenade Launchers'),
                        'armor': ('Panzerfahrzeuge', 'Armoured Vehicles')}.items():
        L[f'item.{MOD}.blueprint_{b}'] = t('Bauplan: ' + dn, 'Blueprint: ' + en)
    L[f'item.{MOD}.rocket_pg7'] = t('PG-7V Rakete (RPG-7)', 'PG-7V Rocket (RPG-7)')
    L[f'item.{MOD}.rocket_pzf3'] = t('Panzerfaust-3-Patrone (Rohr mit 110-mm-Gefechtskopf)', 'Panzerfaust 3 round (tube with 110 mm warhead)')
    L[f'item.{MOD}.rocket_66mm'] = t('66-mm-Rakete (M72)', '66 mm Rocket (M72)')
    L[f'tooltip.{MOD}.warhead.pg7'] = t('Hohlladung: durchschlägt Panzer, Explosion + Splitter. Treibsatz zündet nach wenigen Metern',
                                       'Shaped charge: defeats tank armour, blast + fragments. Rocket motor ignites after a few metres')
    L[f'tooltip.{MOD}.warhead.r66'] = t('Hohlladung: durchschlägt leichte Panzerung und Panzerflanken, Explosion',
                                       'Shaped charge: defeats light armour and tank flanks, blast')
    L[f'tooltip.{MOD}.warhead.g40'] = t('40-mm-Sprenggranate im Bogenschuss, Explosion + Splitter', '40 mm HE grenade in a high arc, blast + fragments')
    L[f'tooltip.{MOD}.backblast'] = t('Rückstrahl! Niemand hinter dir, keine Wand im Rücken', 'Backblast! Nobody behind you, no wall at your back')
    L[f'tooltip.{MOD}.disposable'] = t('Einwegrohr: einmal feuern, dann weggeworfen', 'Disposable tube: fire once, then it is thrown away')
    L[f'message.{MOD}.backblast'] = t('Der Rückstrahl prallt von der Wand hinter dir ab!', 'The backblast bounces off the wall behind you!')
    L[f'tooltip.{MOD}.blueprint.for'] = t('Nötig zum Bau von:', 'Needed to build:')
    L[f'tooltip.{MOD}.blueprint.kept'] = t('Einmal im Inventar (oder Rechtsklick): dauerhaft freigeschaltet. Kopie: + 3 Papier + blauer Farbstoff',
                                           'Once in your bag (or right-click): unlocked for good. Copy: + 3 paper + blue dye')
    L[f'tooltip.{MOD}.blueprint.known'] = t('✔ Freigeschaltet', '✔ Unlocked')
    L[f'tooltip.{MOD}.blueprint.unknown'] = t('Noch nicht freigeschaltet', 'Not unlocked yet')
    L[f'tooltip.{MOD}.needs_blueprint'] = t('Braucht Bauplan: %s', 'Needs blueprint: %s')
    L[f'message.{MOD}.blueprint.learned'] = t('Bauplan freigeschaltet: %s – die Waffen darauf kannst du jetzt dauerhaft bauen',
                                              'Blueprint unlocked: %s – you can now build its weapons for good')
    L[f'message.{MOD}.blueprint.already'] = t('Diesen Bauplan kennst du schon', 'You already know this blueprint')
    L[f'message.{MOD}.workshop.needs_blueprint'] = t('Dafür fehlt dir der %s', 'You need the %s for that')
    L[f'item.{MOD}.flashbang'] = t('Blendgranate', 'Flashbang')
    L[f'entity.{MOD}.grenade'] = t('Granate', 'Grenade')
    L[f'tooltip.{MOD}.grenade.frag'] = t('Explosion + Splitter: tödlich bis ~3 m, gefährlich bis ~8 m. Deckung schützt vor Splittern. Zünder: 4 s',
                                         'Blast + fragments: lethal to ~3 m, dangerous to ~8 m. Cover stops fragments. Fuse: 4 s')
    L[f'tooltip.{MOD}.grenade.flash'] = t('Blendet und betäubt alle, die hinsehen – weggucken hilft. Monster verlieren ihr Ziel. Zünder: 2 s',
                                          'Blinds and stuns everyone looking at it – looking away helps. Mobs lose their target. Fuse: 2 s')
    L[f'item.{MOD}.smoke_grenade'] = t('Rauchgranate', 'Smoke Grenade')
    L[f'tooltip.{MOD}.grenade.smoke'] = t('Qualmt 15 s lang eine dichte Wand: niemand sieht hindurch, Söldner verlieren ihr Ziel. Zünder: 2 s',
                                          'Pours out a thick wall for 15 s: nobody sees through it, mercenaries lose their target. Fuse: 2 s')
    L[f'item.{MOD}.illum_grenade'] = t('Leuchtgranate', 'Illumination Grenade')
    L[f'tooltip.{MOD}.grenade.illum'] = t('Brennt 30 s lang grell am Boden und erhellt die Umgebung weit (bis ~20 Blöcke). Zünder: 1 s',
                                          'Burns brightly on the ground for 30 s and lights up the area (out to ~20 blocks). Fuse: 1 s')
    L[f'item.{MOD}.incendiary_grenade'] = t('Brandgranate', 'Incendiary Grenade')
    L[f'tooltip.{MOD}.grenade.incendiary'] = t('Brennende Masse, 10 s lang: setzt alles in ~3 Blöcken in Brand. Bei vollem Geländeschaden fängt auch die Umgebung Feuer. Zünder: 2 s',
                                               'Burning filler for 10 s: sets everything within ~3 blocks alight. With full terrain damage the surroundings catch fire too. Fuse: 2 s')
    L[f'tooltip.{MOD}.grenade.use'] = t('Rechtsklick halten: Stift ziehen (Zünder läuft!) · Loslassen: werfen, länger halten = weiter · Schleichen: rollen',
                                        'Hold right-click: pull the pin (fuse is running!) · Release: throw, hold longer = farther · Sneak: underhand roll')
    L[f'death.attack.{MOD}.backblast'] = t('%1$s stand im Rückstrahl von %2$s', "%1$s stood in %2$s's backblast")
    L[f'death.attack.{MOD}.backblast.player'] = t('%1$s stand im Rückstrahl von %2$s', "%1$s stood in %2$s's backblast")
    L[f'death.attack.{MOD}.shrapnel'] = t('%1$s wurde von der Granate von %2$s zerfetzt', "%1$s was shredded by %2$s's grenade")
    L[f'death.attack.{MOD}.shrapnel.item'] = t('%1$s wurde von der Granate von %2$s zerfetzt', "%1$s was shredded by %2$s's grenade")
    L[f'block.{MOD}.gunsmith_table'] = t('Waffenwerkbank', 'Gunsmith Table')
    L[f'block.{MOD}.sandbags'] = t('Sandsäcke', 'Sandbags')
    L[f'block.{MOD}.supply_crate'] = t('Versorgungskiste', 'Supply Crate')
    L[f'container.{MOD}.supply_crate'] = t('Versorgungskiste', 'Supply Crate')
    L[f'entity.{MOD}.supply_drop'] = t('Versorgungsabwurf', 'Supply Drop')
    L[f'item.{MOD}.signal_flare'] = t('Signalfackel', 'Signal Flare')
    L[f'tooltip.{MOD}.signal_flare'] = t('Unter freiem Himmel abfeuern: fordert einen Versorgungsabwurf 20 Blöcke voraus an', 'Fire under open sky to call in a supply drop 20 blocks ahead')
    L[f'message.{MOD}.flare_sky'] = t('Die Signalfackel braucht freien Himmel', 'The flare needs open sky')
    L[f'event.{MOD}.supply_drop'] = t('Versorgungsabwurf! Rotes Rauchsignal bei %s / %s (%s Blöcke %s)', 'Supply drop! Red smoke at %s / %s (%s blocks %s)')
    L[f'subtitles.{MOD}.plane'] = t('Transportflugzeug', 'Transport plane')
    for d, de_, en in (('n', 'nördlich', 'north'), ('ne', 'nordöstlich', 'north-east'), ('e', 'östlich', 'east'), ('se', 'südöstlich', 'south-east'),
                       ('s', 'südlich', 'south'), ('sw', 'südwestlich', 'south-west'), ('w', 'westlich', 'west'), ('nw', 'nordwestlich', 'north-west')):
        L[f'direction.{MOD}.{d}'] = t(de_, en)
    L[f'event.{MOD}.raid'] = t('Söldnerüberfall', 'Mercenary Raid')
    L[f'event.{MOD}.raid.start'] = t('Söldner greifen das Dorf an!', 'Mercenaries are attacking the village!')
    L[f'event.{MOD}.raid.victory'] = t('Der Überfall wurde abgewehrt. Die Dorfbewohner danken dir.', 'The raid has been repelled. The villagers thank you.')
    L[f'block.{MOD}.barbed_wire'] = t('Stacheldraht', 'Barbed Wire')
    L[f'block.{MOD}.claymore'] = t('Claymore-Mine', 'Claymore Mine')
    L[f'death.attack.{MOD}.barbed_wire'] = t('%1$s hat sich im Stacheldraht verfangen', '%1$s got tangled in barbed wire')
    L[f'death.attack.{MOD}.barbed_wire.player'] = t('%1$s hat sich auf der Flucht vor %2$s im Stacheldraht verfangen', '%1$s got tangled in barbed wire whilst fleeing %2$s')
    L[f'item.{MOD}.ballistic_helmet'] = t('Ballistischer Helm', 'Ballistic Helmet')
    L[f'item.{MOD}.plate_carrier'] = t('Plattenträger', 'Plate Carrier')
    L[f'item.{MOD}.ballistic_plate'] = t('Schutzplatte', 'Ballistic Plate')
    L[f'item.{MOD}.bandage'] = t('Verband', 'Bandage')
    L[f'item.{MOD}.medkit'] = t('Sanitätskasten', 'Medkit')
    L[f'tooltip.{MOD}.ballistic.helmet'] = t('Hält 50 % des Schadens von Kopftreffern ab', 'Stops 50% of headshot damage')
    L[f'tooltip.{MOD}.ballistic.carrier'] = t('Hält 40 % des Schadens von Körpertreffern und 25 % von Splittern ab', 'Stops 40% of body hit and 25% of shrapnel damage')
    L[f'tooltip.{MOD}.ballistic.ap'] = t('Panzerbrechende Munition kommt doppelt so oft durch', 'Armour piercing rounds get through twice as often')
    L[f'tooltip.{MOD}.bandage'] = t('Stoppt Blutungen, heilt %s Herzen (%s s)', 'Stops bleeding, heals %s hearts (%ss)')
    L[f'tooltip.{MOD}.medkit'] = t('Stoppt Blutungen und Gift, heilt %s Herzen + Regeneration (%s s)', 'Stops bleeding and poison, heals %s hearts + regeneration (%ss)')
    L[f'effect.{MOD}.bleeding'] = t('Blutung', 'Bleeding')
    L[f'death.attack.{MOD}.bleeding'] = t('%1$s ist verblutet', '%1$s bled out')
    L[f'death.attack.{MOD}.bleeding.player'] = t('%1$s ist im Kampf gegen %2$s verblutet', '%1$s bled out whilst fighting %2$s')
    L[f'container.{MOD}.gunsmith_table'] = t('Waffenwerkbank', 'Gunsmith Table')
    L[f'gui.{MOD}.gunsmith.help'] = t('Lege eine Waffe in den großen Platz. Ziehe Aufsätze in die Plätze drumherum, um sie anzubringen, oder nimm sie heraus. Hier siehst du dann, wie sich die Werte ändern.',
                                      'Put a gun into the big slot. Drag attachments into the slots around it to fit them, or take them out. The effect on the weapon stats is shown here.')
    L[f'gui.{MOD}.gunsmith.insert_gun'] = t('Zuerst eine Waffe einlegen', 'Insert a gun first')
    L[f'gui.{MOD}.gunsmith.unavailable'] = t('Diese Waffe hat dafür keinen Platz', 'This gun has no mount for it')
    L[f'gui.{MOD}.gunsmith.fits'] = t('Passend: %s', 'Fits: %s')
    L[f'gui.{MOD}.gunsmith.shell'] = t('Patr.', 'shell')
    L[f'gui.{MOD}.gunsmith.quiet'] = t('leise', 'quiet')
    L[f'gui.{MOD}.gunsmith.loud'] = t('laut', 'loud')
    gstats = {'damage': ('Schaden', 'Damage'), 'rpm': ('Kadenz', 'Fire rate'), 'magazine': ('Magazin', 'Magazine'),
              'recoil': ('Rückstoß', 'Recoil'), 'hip_spread': ('Streuung Hüfte', 'Hip spread'), 'ads_spread': ('Streuung Visier', 'ADS spread'),
              'zoom': ('Vergrößerung', 'Zoom'), 'aim_time': ('Anschlagzeit', 'Aim time'), 'reload': ('Nachladen', 'Reload'),
              'volume': ('Lautstärke', 'Loudness')}
    for k, (d, e) in gstats.items(): L[f'gui.{MOD}.gunsmith.stat.{k}'] = t(d, e)
    L[f'hud.{MOD}.reloading'] = t('Nachladen…', 'Reloading…')
    L['key.categories.modernarms'] = 'Modern Arms'
    L[f'key.{MOD}.reload'] = t('Nachladen', 'Reload')
    L[f'key.{MOD}.fire_mode'] = t('Feuermodus wechseln', 'Switch fire mode')
    L[f'key.{MOD}.strip_attachments'] = t('Aufsätze abnehmen', 'Remove attachments')
    L[f'entity.{MOD}.bullet'] = t('Projektil', 'Bullet')
    L[f'death.attack.{MOD}.bullet'] = t('%1$s wurde von %2$s erschossen', '%1$s was shot by %2$s')
    L[f'death.attack.{MOD}.bullet.item'] = t('%1$s wurde von %2$s mit %3$s erschossen', '%1$s was shot by %2$s using %3$s')
    L[f'death.attack.{MOD}.headshot'] = t('%1$s wurde von %2$s per Kopfschuss getötet', '%1$s was headshot by %2$s')
    L[f'death.attack.{MOD}.headshot.item'] = t('%1$s wurde von %2$s mit %3$s per Kopfschuss getötet', '%1$s was headshot by %2$s using %3$s')
    subs = {'shot': ('Schuss', 'Gunshot'), 'suppressed': ('Gedämpfter Schuss', 'Suppressed shot'),
            'reload': ('Waffe wird nachgeladen', 'Gun reloads'), 'bolt': ('Verschluss wird repetiert', 'Bolt cycles'),
            'pump': ('Pumpaktion', 'Shotgun pumps'), 'dry_fire': ('Leeres Klicken', 'Dry fire click'),
            'fire_mode': ('Feuermodus gewechselt', 'Fire mode switched'), 'attach': ('Aufsatz', 'Attachment'),
            'hit': ('Treffer', 'Hit'), 'headshot': ('Kopftreffer', 'Headshot'), 'impact': ('Einschlag', 'Bullet impact'),
            'flyby': ('Kugel fliegt vorbei', 'Bullet whizzes'), 'distant_shot': ('Entfernter Schuss', 'Distant gunshot'),
            'explosion': ('Granate explodiert', 'Grenade explodes'), 'flashbang': ('Blendgranate detoniert', 'Flashbang detonates'),
            'grenade_pin': ('Sicherungsstift gezogen', 'Grenade pin pulled'),
            'flash_ring': ('Ohrenklingeln', 'Ears ringing'), 'grenade_bounce': ('Granate prallt auf', 'Grenade bounces')}
    for k, (d, e) in subs.items(): L[f'subtitles.{MOD}.{k}'] = t(d, e)
    return L

write(f'assets/{MOD}/lang/de_de.json', lang(True))
write(f'assets/{MOD}/lang/en_us.json', lang(False))
print('data generated')

# ------------------------------------------------------------------ sandbags block
write(f'data/{MOD}/loot_table/blocks/sandbags.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('sandbags')}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
write('data/minecraft/tags/block/mineable/shovel.json', {'replace': False, 'values': [M('sandbags')]})
write('data/minecraft/tags/block/mineable/pickaxe.json', {'replace': False, 'values': [M('barbed_wire'), M('claymore'), M('refinery')]})
for b in ('barbed_wire', 'claymore', 'refinery'):
    write(f'data/{MOD}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{
        'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M(b)}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
write(f'data/{MOD}/damage_type/barbed_wire.json', {'message_id': f'{MOD}.barbed_wire', 'exhaustion': 0.1, 'scaling': 'never'})

# ------------------------------------------------------------------ military structure loot (see gen_structures.py)
supplies = [item_entry('minecraft:bread', 5, 2, 5), item_entry('minecraft:cooked_beef', 3, 2, 4),
            item_entry('minecraft:baked_potato', 3, 2, 6), item_entry('minecraft:iron_ingot', 3, 1, 4),
            item_entry('minecraft:iron_nugget', 3, 3, 9), item_entry('minecraft:gunpowder', 4, 2, 6),
            item_entry('minecraft:copper_ingot', 3, 2, 6), item_entry('minecraft:paper', 2, 2, 5),
            item_entry('minecraft:torch', 3, 4, 12), item_entry('minecraft:leather', 2, 1, 3),
            item_entry('minecraft:string', 2, 2, 5), item_entry(M('sandbags'), 2, 4, 12),
            item_entry(M('bandage'), 4, 1, 3), item_entry(M('medkit'), 1), item_entry(M('ballistic_plate'), 1, 1, 2),
            item_entry(M('barbed_wire'), 2, 3, 8), item_entry(M('claymore'), 1)]
ammo_mix = [item_entry(M(a), 3, 8, 32) for a in common_ammo + ['ammo_762x51', 'ammo_762x54r', 'ammo_57x28']] \
    + [item_entry(M(a), 1, 6, 16) for a in ('ammo_556_ap', 'ammo_762x39_ap', 'ammo_556_tracer', 'ammo_12g_slug')] \
    + [item_entry(M('frag_grenade'), 1, 1, 3)]
cache_ref = lambda n, w=1: {'type': 'minecraft:loot_table', 'value': f'{MOD}:chests/{n}', 'weight': w}
for name, cache, sup_rolls in (('military_camp', 'arms_cache_small', (2, 4)), ('checkpoint', 'arms_cache_small', (1, 3)),
                               ('bunker', 'arms_cache_large', (2, 4))):
    write(f'data/{MOD}/loot_table/chests/{name}.json', {'type': 'minecraft:chest', 'pools': [
        {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': [cache_ref(cache)]},
        {'rolls': {'type': 'minecraft:uniform', 'min': sup_rolls[0], 'max': sup_rolls[1]}, 'entries': supplies}]})
write(f'data/{MOD}/loot_table/chests/military_base.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': [cache_ref('arms_cache_large')]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': [cache_ref('arms_cache_small')]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 3, 'max': 5}, 'entries': supplies}]})
# the spoils handed out at the command post once the base falls (once per tier)
write(f'data/{MOD}/loot_table/chests/military_base_command.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': 1, 'entries': [cache_ref('arms_cache_large')]},
    {'rolls': 1, 'entries': [item_entry('minecraft:emerald', 1, 4, 10)]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 0, 'max': 1},
     'entries': [item_entry(M('blueprint_' + b), 1) for b in BLUEPRINTS]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': [cache_ref('bunker_ammo')]}]})
write(f'data/{MOD}/loot_table/chests/bunker_ammo.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 2, 'max': 4}, 'entries': ammo_mix}]})

# ------------------------------------------------------------------ item / damage tags + advancements
write(f'data/{MOD}/tags/item/guns.json', {'values': [M(g) for g in GUNS]})
write(f'data/{MOD}/tags/item/blueprints.json', {'values': [M('blueprint_' + b) for b in BLUEPRINTS]})
write(f'data/{MOD}/tags/damage_type/is_headshot.json', {'values': [M('headshot')]})
write(f'data/{MOD}/tags/damage_type/is_gunfire.json', {'values': [M('bullet'), M('headshot')]})

ADV = []  # (id, parent, icon, frame, criteria, requirements or None, xp, de title, en title, de desc, en desc, hidden)


def has(*items):
    return {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': i} for i in items]}}


def kill(entity=None, blow=None):
    c = {}
    if entity: c['entity'] = entity
    if blow: c['killing_blow'] = blow
    return {'trigger': 'minecraft:player_killed_entity', 'conditions': c}


def visit(structure):
    return {'trigger': 'minecraft:location', 'conditions': {'player': {'location': {'structures': structure}}}}


gunfire = {'tags': [{'id': f'{MOD}:is_gunfire', 'expected': True}]}
ADV += [
    ('root', None, 'gunsmith_table', 'task', {'iron': has('minecraft:iron_ingot')}, None, 0,
     'Modern Arms', 'Modern Arms', 'Waffen, Ausrüstung und Söldner', 'Guns, gear and mercenaries', False),
    ('gunsmith_table', 'root', 'gunsmith_table', 'task', {'t': has(M('gunsmith_table'))}, None, 0,
     'Eigene Werkstatt', 'Open for Business', 'Baue eine Waffenwerkbank', 'Craft a gunsmith table', False),
    ('first_gun', 'gunsmith_table', 'glock_17', 'task', {'g': has(f'#{MOD}:guns')}, None, 0,
     'Bewaffnet', 'Armed', 'Besorge dir eine Schusswaffe', 'Get your hands on a gun', False),
    ('blueprint', 'first_gun', 'blueprint_rifle', 'task', {'b': has(f'#{MOD}:blueprints')}, None, 0,
     'Geheime Pläne', 'Classified', 'Finde oder kaufe einen Bauplan', 'Find or buy a blueprint', False),
    ('assault_rifle', 'blueprint', 'm4a1', 'task', {g: has(M(g)) for g in ('ak47', 'm4a1', 'aug', 'ak74', 'g36', 'g95', 'scar_h')},
     [['ak47', 'm4a1', 'aug', 'ak74', 'g36', 'g95', 'scar_h']], 0,
     'Sturmgewehr', 'Assault Rifle', 'Besorge ein Sturmgewehr (AK, M4A1, AUG, G36 oder SCAR)', 'Obtain an assault rifle (AK, M4A1, AUG, G36 or SCAR)', False),
    ('heavy_hitter', 'assault_rifle', 'barrett_m82', 'challenge', {'b': has(M('barrett_m82'))}, None, 100,
     'Anti-Material', 'Anti-Materiel', 'Besorge eine Barrett M82', 'Obtain a Barrett M82', False),
    ('first_kill', 'first_gun', 'ammo_9mm', 'task', {'k': kill(blow=gunfire)}, None, 0,
     'Treffer', 'Target Down', 'Erledige etwas mit einer Schusswaffe', 'Kill something with a gun', False),
    ('headshot', 'first_kill', 'm24', 'task', {'k': kill(blow={'tags': [{'id': f'{MOD}:is_headshot', 'expected': True}]})}, None, 0,
     'Kopfschuss', 'Headshot', 'Erledige ein Ziel mit einem Kopfschuss', 'Kill a target with a headshot', False),
    ('long_shot', 'headshot', 'variable_scope', 'challenge', {'k': kill(entity={'distance': {'horizontal': {'min': 150}}}, blow=gunfire)}, None, 150,
     'Scharfschütze', 'Marksman', 'Erledige ein Ziel aus über 150 Blöcken Entfernung', 'Kill a target from more than 150 blocks away', False),
    ('mercenary', 'first_kill', 'ak47', 'task', {'k': kill(entity={'type': M('mercenary')})}, None, 0,
     'Söldnerjäger', 'Soldier of Fortune', 'Besiege einen Söldner', 'Defeat a mercenary', False),
    ('outpost', 'mercenary', 'sandbags', 'task', {n: visit('#' + M('mercenary_camps') if n == 'mercenary_camp' else M(n)) for n in ('mercenary_camp', 'checkpoint', 'bunker')},
     [['mercenary_camp', 'checkpoint', 'bunker']], 0,
     'Feindgebiet', 'Hostile Territory', 'Betrete ein Söldnerlager, einen Checkpoint oder einen Bunker',
     'Enter a mercenary camp, checkpoint or bunker', False),
    ('all_outposts', 'outpost', 'gray_concrete', 'challenge', {n: visit('#' + M('mercenary_camps') if n == 'mercenary_camp' else M(n)) for n in ('mercenary_camp', 'checkpoint', 'bunker')}, None, 100,
     'Aufklärer', 'Reconnaissance', 'Betrete ein Söldnerlager, einen Checkpoint und einen Bunker',
     'Enter a mercenary camp, a checkpoint and a bunker', False),
    ('base_captured', 'outpost', 'base_command', 'challenge', {'captured': {'trigger': 'minecraft:impossible'}}, None, 150,
     'Stützpunkt eingenommen', 'Base Taken', 'Schalte die ganze Besatzung eines Söldnerstützpunkts aus',
     'Take out the whole garrison of a mercenary base', False),
    ('flag_raised', 'outpost', 'flag', 'goal', {'raised': {'trigger': 'minecraft:impossible'}}, None, 30,
     'Flagge zeigen', 'Show the Flag', 'Erobere einen Flaggenpunkt', 'Take a flag point', False),
    ('protected', 'gunsmith_table', 'plate_carrier', 'task', {'h': has(M('ballistic_helmet')), 'c': has(M('plate_carrier'))}, None, 0,
     'Schutzklasse IV', 'Level IV', 'Besitze einen ballistischen Helm und einen Plattenträger', 'Own a ballistic helmet and a plate carrier', False),
    ('medic', 'protected', 'medkit', 'task', {b: {'trigger': 'minecraft:consume_item', 'conditions': {'item': {'items': M(b)}}}
                                              for b in ('bandage', 'medkit')}, [['bandage', 'medkit']], 0,
     'Sanitäter!', 'Medic!', 'Versorge eine Wunde mit Verband oder Sanitätskasten', 'Treat a wound with a bandage or medkit', False),
    ('gunsmith_trade', 'first_gun', 'emerald', 'task', {'t': {'trigger': 'minecraft:villager_trade', 'conditions': {
        'villager': {'nbt': '{VillagerData:{profession:"modernarms:gunsmith"}}'}}}}, None, 0,
     'Waffenhändler', 'Arms Dealer', 'Handle mit einem Büchsenmacher', 'Trade with a gunsmith', False),
]

ICON_NS = {'iron_ingot', 'emerald', 'gray_concrete'}  # (base_command is ours)
for (aid, parent, icon, frame, crit, req, xp, tde, ten, dde, den, hidden) in ADV:
    display = {'icon': {'id': ('minecraft:' if icon in ICON_NS else f'{MOD}:') + icon},
               'title': {'translate': f'advancements.{MOD}.{aid}.title'},
               'description': {'translate': f'advancements.{MOD}.{aid}.description'},
               'frame': frame, 'show_toast': parent is not None, 'announce_to_chat': parent is not None, 'hidden': hidden}
    if parent is None:
        display['background'] = 'minecraft:textures/block/gray_concrete_powder.png'
    adv = {'display': display, 'criteria': crit}
    if parent: adv['parent'] = f'{MOD}:{parent}'
    if req: adv['requirements'] = req
    if xp: adv['rewards'] = {'experience': xp}
    write(f'data/{MOD}/advancement/{aid}.json', adv)

for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for (aid, parent, icon, frame, crit, req, xp, tde, ten, dde, den, hidden) in ADV:
        L[f'advancements.{MOD}.{aid}.title'] = tde if code == 'de_de' else ten
        L[f'advancements.{MOD}.{aid}.description'] = dde if code == 'de_de' else den
    write(f'assets/{MOD}/lang/{code}.json', L)

# ------------------------------------------------------------------ supply drops
write(f'data/{MOD}/loot_table/blocks/supply_crate.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('supply_crate')}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
write('data/minecraft/tags/block/mineable/axe.json', {'replace': False, 'values': [M('gunsmith_table'), M('supply_crate'), M('barracks')]})
drop_gear = [item_entry(M('medkit'), 4, 1, 2), item_entry(M('bandage'), 5, 2, 5), item_entry(M('ballistic_helmet'), 2),
             item_entry(M('plate_carrier'), 2), item_entry(M('claymore'), 3, 1, 2), item_entry(M('frag_grenade'), 4, 2, 4),
             item_entry(M('flashbang'), 2, 1, 3), item_entry(M('barbed_wire'), 2, 4, 8), item_entry(M('signal_flare'), 1),
             item_entry('minecraft:golden_apple', 2), item_entry('minecraft:cooked_beef', 4, 4, 8),
             item_entry('minecraft:diamond', 1, 1, 2)]
write(f'data/{MOD}/loot_table/chests/supply_drop.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 2, 'max': 3}, 'entries': [cache_ref('arms_cache_large')]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': [cache_ref('bunker_ammo')]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 3, 'max': 5}, 'entries': drop_gear}]})

# ------------------------------------------------------------------ vehicles
EN = 'minecraft:'
shaped('engine', ['IPI', 'RFR', 'IBI'], {'I': I, 'P': 'minecraft:piston', 'R': 'minecraft:redstone', 'F': 'minecraft:furnace',
                                         'B': 'minecraft:iron_block'}, M('engine'), group='vehicle_parts')
shaped('wheel', ['KKK', 'KIK', 'KKK'], {'K': 'minecraft:dried_kelp', 'I': I}, M('wheel'), group='vehicle_parts')
shaped('armor_plate', ['ICI', 'IXI', 'ICI'], {'I': I, 'C': '#minecraft:coals', 'X': X}, M('armor_plate'), 2, group='vehicle_parts')
shaped('toolkit', [' NI', ' SN', 'S  '], {'N': N, 'I': I, 'S': 'minecraft:stick'}, M('toolkit'))
shaped('jerry_can', ['NI', 'IB'], {'N': N, 'I': I, 'B': 'minecraft:bucket'}, M('jerry_can'))
shaped('paint_kit', ['GBK', ' U ', ' W '], {'G': 'minecraft:green_dye', 'B': 'minecraft:brown_dye', 'K': 'minecraft:black_dye',
                                            'U': 'minecraft:bucket', 'W': 'minecraft:white_dye'}, M('paint_kit'))
shaped('refinery', ['IBI', 'ICI', 'SFS'], {'I': I, 'B': 'minecraft:bucket', 'C': 'minecraft:cauldron', 'F': 'minecraft:furnace',
                                          'S': 'minecraft:bricks'}, M('refinery'))
shaped('jeep', ['WIW', 'XEX', 'WIW'], {'W': M('wheel'), 'I': I, 'X': X, 'E': M('engine')}, M('jeep'))
shapeless('grenade_40mm', [C, 'minecraft:tnt', I], M('grenade_40mm'), 16)
shaped('rocket_pg7', [' T ', 'CGC', ' I '], {'T': 'minecraft:tnt', 'C': C, 'G': G, 'I': I}, M('rocket_pg7'), 4, group='ammo')
shaped('rocket_pzf3', ['TCT', 'IGI', ' I '], {'T': 'minecraft:tnt', 'C': C, 'G': G, 'I': I}, M('rocket_pzf3'), 2, group='ammo')
shapeless('rocket_66mm', ['minecraft:tnt', C, G, I], M('rocket_66mm'), 4, group='ammo')
P = M('armor_plate')
shaped('jeep_armor_kit', ['PBP', 'P P'], {'P': P, 'B': 'minecraft:iron_bars'}, M('jeep_armor_kit'), group='vehicle_upgrades')
shaped('grenade_launcher_mount', ['HRG', ' I '], {'H': HB, 'R': R, 'G': GS, 'I': X}, M('grenade_launcher_mount'), group='vehicle_upgrades')
shaped('searchlight', ['ILI', ' R '], {'I': I, 'L': 'minecraft:redstone_lamp', 'R': 'minecraft:lever'}, M('searchlight'), group='vehicle_upgrades')
shaped('fuel_rack', ['CIC'], {'C': M('jerry_can'), 'I': I}, M('fuel_rack'), group='vehicle_upgrades')
shaped('bullbar', ['B B', 'III'], {'B': 'minecraft:iron_bars', 'I': I}, M('bullbar'), group='vehicle_upgrades')
# armour: tank and infantry fighting vehicle (need the armour blueprint, which is kept)
shaped('track_segment', ['IBI', 'III'], {'I': I, 'B': 'minecraft:iron_bars'}, M('track_segment'), group='vehicle_parts')
shaped('cannon_barrel', ['HXX'], {'H': HB, 'X': X}, M('cannon_barrel'), group='vehicle_parts')
ZA = M('blueprint_armor')
shaped('tank', ['PCP', 'TET', 'PZP'], {'P': P, 'C': M('cannon_barrel'), 'T': M('track_segment'), 'E': M('engine'), 'Z': ZA}, M('tank'))
shaped('ifv', ['PHP', 'TET', 'PZP'], {'P': P, 'H': HB, 'T': M('track_segment'), 'E': M('engine'), 'Z': ZA}, M('ifv'))
shapeless('tank_shell_ap', [C, G, G, I, I, I], M('tank_shell_ap'), 6)
shapeless('tank_shell_he', [C, 'minecraft:tnt', 'minecraft:tnt', I], M('tank_shell_he'), 6)
shapeless('autocannon_25mm', [C, G, 'minecraft:tnt', N], M('autocannon_25mm'), 48)
shaped('atgm_missile', [' T ', 'CRC', 'IGI'], {'T': 'minecraft:tnt', 'C': C, 'R': 'minecraft:redstone', 'I': I, 'G': G}, M('atgm_missile'), 2)
shapeless('smoke_canister', [I, G, '#minecraft:coals', 'minecraft:paper'], M('smoke_canister'), 2)
shaped('era_kit', ['PTP', 'TPT'], {'P': P, 'T': 'minecraft:tnt'}, M('era_kit'), group='vehicle_upgrades')
shaped('rws_mount', ['HRS', ' X '], {'H': HB, 'R': R, 'S': 'minecraft:spyglass', 'X': X}, M('rws_mount'), group='vehicle_upgrades')
shaped('smoke_launcher', ['ISI', 'I I'], {'I': I, 'S': M('smoke_canister')}, M('smoke_launcher'), group='vehicle_upgrades')
shaped('camo_net', ['SLS', 'LSL', 'SLS'], {'S': 'minecraft:string', 'L': '#minecraft:leaves'}, M('camo_net'), group='vehicle_upgrades')
shaped('power_pack', ['PRP', 'IEI'], {'P': 'minecraft:piston', 'R': 'minecraft:redstone_block', 'I': I, 'E': M('engine')}, M('power_pack'), group='vehicle_upgrades')
shaped('slat_armor', ['BBB', 'BPB'], {'B': 'minecraft:iron_bars', 'P': P}, M('slat_armor'), group='vehicle_upgrades')
# rocket artillery truck (armour blueprint as well)
shaped('rocket_truck', ['DDD', 'XEX', 'WZW'], {'D': 'minecraft:dispenser', 'X': X, 'E': M('engine'), 'W': M('wheel'), 'Z': ZA}, M('rocket_truck'))
shaped('artillery_rocket', ['ITI', 'CGC'], {'I': I, 'T': 'minecraft:tnt', 'C': C, 'G': G}, M('artillery_rocket'), 12)
shaped('cab_armor_kit', ['PGP', 'P P'], {'P': P, 'G': 'minecraft:iron_bars'}, M('cab_armor_kit'), group='vehicle_upgrades')
shaped('fire_control', ['SRS', 'ICI'], {'S': 'minecraft:spyglass', 'R': 'minecraft:redstone_block', 'I': I, 'C': 'minecraft:comparator'}, M('fire_control'), group='vehicle_upgrades')
shaped('loading_crane', ['III', ' PI', ' XI'], {'I': I, 'P': 'minecraft:piston', 'X': X}, M('loading_crane'), group='vehicle_upgrades')
# attack helicopter (armour blueprint as well)
shaped('rotor_blade', ['  I', ' I ', 'I  '], {'I': I}, M('rotor_blade'), group='vehicle_parts')
shaped('attack_helicopter', ['BBB', 'GEG', 'PZP'], {'B': M('rotor_blade'), 'G': 'minecraft:glass_pane', 'E': M('engine'), 'P': P, 'Z': ZA},
       M('attack_helicopter'))
shapeless('autocannon_30mm', [C, G, 'minecraft:tnt', N], M('autocannon_30mm'), 48)
shaped('rocket_70mm', ['T', 'C', 'G'], {'T': 'minecraft:tnt', 'C': C, 'G': G}, M('rocket_70mm'), 12)
shapeless('decoy_flare', ['minecraft:gunpowder', 'minecraft:glowstone_dust', 'minecraft:paper', N], M('decoy_flare'), 8)
shaped('cockpit_armor', ['PGP', ' P '], {'P': P, 'G': 'minecraft:glass_pane'}, M('cockpit_armor'), group='vehicle_upgrades')
shaped('missile_rails', ['III', 'D D'], {'I': I, 'D': 'minecraft:dispenser'}, M('missile_rails'), group='vehicle_upgrades')
shaped('mast_sight', ['SGS', ' R ', ' I '], {'S': 'minecraft:spyglass', 'G': 'minecraft:golden_carrot', 'R': 'minecraft:redstone_block', 'I': I},
       M('mast_sight'), group='vehicle_upgrades')
# emplacements: heavy MG on a tripod (LMG blueprint) and the 81 mm mortar (launcher blueprint)
shaped('hmg_tripod', ['RHH', 'IZI', 'I I'], {'R': R, 'H': HB, 'I': I, 'Z': M('blueprint_lmg')}, M('hmg_tripod'))
shaped('mortar', ['IHI', ' H ', 'SZS'], {'I': I, 'H': HB, 'S': 'minecraft:heavy_weighted_pressure_plate', 'Z': M('blueprint_launcher')},
       M('mortar'))
shaped('mortar_shell', [' T ', 'CGC', ' N '], {'T': 'minecraft:tnt', 'C': C, 'G': G, 'N': N}, M('mortar_shell'), 8, group='ammo')
shaped('mortar_smoke', [' K ', 'CGC', ' N '], {'K': M('smoke_canister'), 'C': C, 'G': G, 'N': N}, M('mortar_smoke'), 8, group='ammo')
shaped('mortar_flare', ['SLS', 'CGC', ' N '], {'S': 'minecraft:string', 'L': 'minecraft:glowstone_dust', 'C': C, 'G': G, 'N': N},
       M('mortar_flare'), 8, group='ammo')
shaped('flare_dispenser', ['IFI', 'IRI'], {'I': I, 'F': M('decoy_flare'), 'R': 'minecraft:repeater'}, M('flare_dispenser'), group='vehicle_upgrades')
shaped('sponson_tanks', ['CIC'], {'C': M('jerry_can'), 'I': X}, M('sponson_tanks'), group='vehicle_upgrades')
shaped('atgm_launcher', ['IDI', 'CRC'], {'I': I, 'D': 'minecraft:dispenser', 'C': C, 'R': 'minecraft:comparator'}, M('atgm_launcher'), group='vehicle_upgrades')

write(f'data/{MOD}/tags/item/biomass.json', {'values': [
    '#minecraft:saplings', '#minecraft:leaves', 'minecraft:wheat', 'minecraft:wheat_seeds', 'minecraft:beetroot_seeds',
    'minecraft:pumpkin_seeds', 'minecraft:melon_seeds', 'minecraft:torchflower_seeds', 'minecraft:sugar_cane', 'minecraft:kelp',
    'minecraft:dried_kelp', 'minecraft:potato', 'minecraft:poisonous_potato', 'minecraft:carrot', 'minecraft:beetroot',
    'minecraft:sweet_berries', 'minecraft:glow_berries', 'minecraft:melon_slice', 'minecraft:cactus', 'minecraft:bamboo',
    'minecraft:short_grass', 'minecraft:tall_grass', 'minecraft:fern', 'minecraft:large_fern', 'minecraft:vine',
    'minecraft:lily_pad', 'minecraft:seagrass', 'minecraft:rotten_flesh', 'minecraft:apple', 'minecraft:cocoa_beans',
    'minecraft:nether_wart', 'minecraft:moss_block', '#c:seeds']})
write(f'data/{MOD}/tags/item/biomass_dense.json', {'values': [
    'minecraft:hay_block', 'minecraft:dried_kelp_block', 'minecraft:pumpkin', 'minecraft:melon', 'minecraft:carved_pumpkin']})
write(f'data/{MOD}/damage_type/run_over.json', {'message_id': f'{MOD}.run_over', 'exhaustion': 0.1, 'scaling': 'never'})

with open(os.path.join(ROOT, f'assets/{MOD}/sounds.json'), encoding='utf-8') as f:
    sounds = json.load(f)
snd('vehicle_hmg', [f'vehicle/hmg_{i}' for i in range(1, 4)], 'vehicle_hmg')
for s_ in sounds['vehicle_hmg']['sounds']: s_['attenuation_distance'] = 64
snd('vehicle_gl', ['vehicle/gl_1', 'vehicle/gl_2'], 'vehicle_gl')
sounds['engine_jeep'] = {'subtitle': f'subtitles.{MOD}.engine', 'sounds': [{'name': f'{MOD}:vehicle/engine_jeep', 'attenuation_distance': 32}]}
sounds['engine_start'] = {'subtitle': f'subtitles.{MOD}.engine_start', 'sounds': [{'name': f'{MOD}:vehicle/engine_start', 'attenuation_distance': 24}]}
sounds['refuel'] = {'subtitle': f'subtitles.{MOD}.refuel', 'sounds': ['minecraft:item/bucket/empty1', 'minecraft:item/bucket/empty2']}
snd('armor_ricochet', ['vehicle/ricochet_1', 'vehicle/ricochet_2'], 'ricochet')
sounds['engine_tank'] = {'subtitle': f'subtitles.{MOD}.engine', 'sounds': [{'name': f'{MOD}:vehicle/engine_tank', 'attenuation_distance': 48}]}
snd('tank_cannon', ['vehicle/cannon_1', 'vehicle/cannon_2'], 'tank_cannon')
for s_ in sounds['tank_cannon']['sounds']: s_['attenuation_distance'] = 160
snd('autocannon', ['vehicle/autocannon_1', 'vehicle/autocannon_2', 'vehicle/autocannon_3'], 'autocannon')
for s_ in sounds['autocannon']['sounds']: s_['attenuation_distance'] = 96
snd('atgm_launch', ['vehicle/atgm_launch'], 'atgm_launch')
for s_ in sounds['atgm_launch']['sounds']: s_['attenuation_distance'] = 64
snd('smoke_launch', ['vehicle/smoke_launch'], 'smoke_launch')
snd('rocket_salvo', [f'vehicle/rocket_salvo_{i}' for i in range(1, 4)], 'rocket_salvo')
for s_ in sounds['rocket_salvo']['sounds']: s_['attenuation_distance'] = 128
snd('chain_gun', [f'vehicle/chain_gun_{i}' for i in range(1, 4)], 'chain_gun')
for s_ in sounds['chain_gun']['sounds']: s_['attenuation_distance'] = 96
snd('heli_rocket', [f'vehicle/heli_rocket_{i}' for i in range(1, 4)], 'heli_rocket')
for s_ in sounds['heli_rocket']['sounds']: s_['attenuation_distance'] = 96
snd('flares', ['vehicle/flares'], 'flares')
for s_ in sounds['flares']['sounds']: s_['attenuation_distance'] = 48
snd('mortar_fire', [f'vehicle/mortar_fire_{i}' for i in range(1, 4)], 'mortar_fire')
for s_ in sounds['mortar_fire']['sounds']: s_['attenuation_distance'] = 96
snd('mortar_whistle', [f'vehicle/mortar_whistle_{i}' for i in range(1, 3)], 'mortar_whistle')
for s_ in sounds['mortar_whistle']['sounds']: s_['attenuation_distance'] = 64
sounds['heli_rotor'] = {'subtitle': f'subtitles.{MOD}.heli_rotor', 'sounds': [{'name': f'{MOD}:vehicle/heli_rotor', 'attenuation_distance': 128}]}
sounds['uh60_rotor'] = {'subtitle': f'subtitles.{MOD}.uh60_rotor', 'sounds': [{'name': f'{MOD}:vehicle/uh60_rotor', 'attenuation_distance': 144}]}
sounds['heli_start'] = {'subtitle': f'subtitles.{MOD}.heli_start', 'sounds': [{'name': f'{MOD}:vehicle/heli_start', 'attenuation_distance': 64}]}
sounds['engine_jet'] = {'subtitle': f'subtitles.{MOD}.engine_jet', 'sounds': [{'name': f'{MOD}:vehicle/engine_jet', 'attenuation_distance': 160}]}
sounds['fpv_buzz'] = {'subtitle': f'subtitles.{MOD}.fpv_buzz', 'sounds': [{'name': f'{MOD}:vehicle/fpv_buzz', 'attenuation_distance': 32}]}
snd('gau8', [f'vehicle/gau8_{i}' for i in range(1, 4)], 'gau8')
for s_ in sounds['gau8']['sounds']: s_['attenuation_distance'] = 160
# the fixed defences of the base
snd('rws_mg', [f'vehicle/rws_mg_{i}' for i in range(1, 4)], 'rws_mg')
for s_ in sounds['rws_mg']['sounds']: s_['attenuation_distance'] = 128
snd('cram', [f'vehicle/cram_{i}' for i in range(1, 4)], 'cram')
for s_ in sounds['cram']['sounds']: s_['attenuation_distance'] = 160
snd('sam_launch', [f'vehicle/sam_launch_{i}' for i in range(1, 3)], 'sam_launch')
for s_ in sounds['sam_launch']['sounds']: s_['attenuation_distance'] = 160
snd('at_launch', ['vehicle/at_launch'], 'at_launch')
for s_ in sounds['at_launch']['sounds']: s_['attenuation_distance'] = 96
snd('shell_impact', ['vehicle/shell_impact_1', 'vehicle/shell_impact_2'], 'shell_impact')
for s_ in sounds['shell_impact']['sounds']: s_['attenuation_distance'] = 64
write(f'assets/{MOD}/sounds.json', sounds)

VEH = {
    'item.modernarms.jeep': ('Geländewagen', 'Utility Truck'),
    'entity.modernarms.jeep': ('Geländewagen', 'Utility Truck'),
    'entity.modernarms.shell': ('Granate', 'Shell'),
    'item.modernarms.engine': ('Dieselmotor', 'Diesel Engine'),
    'item.modernarms.wheel': ('Geländereifen', 'Off-Road Wheel'),
    'item.modernarms.toolkit': ('Werkzeugkasten', 'Toolkit'),
    'item.modernarms.jerry_can': ('Kanister', 'Jerry Can'),
    'item.modernarms.paint_kit': ('Lackiersatz', 'Paint Kit'),
    'tooltip.modernarms.paint_kit': ('Schleichen + Rechtsklick: Muster wählen · Fahrzeug rechtsklicken: lackieren', 'Sneak + use: pick the scheme · right-click a vehicle: paint it'),
    'message.modernarms.paint_kit.scheme': ('Lackiersatz: %s', 'Paint kit: %s'),
    'message.modernarms.paint_kit.cannot': ('Dieses Fahrzeug lässt sich nicht umlackieren', 'This vehicle cannot be repainted'),
    'message.modernarms.paint_kit.same': ('Schon in diesem Muster lackiert', 'Already painted in this scheme'),
    'message.modernarms.vehicle.painted': ('Neu lackiert: %s', 'Repainted: %s'),
    'camo.modernarms.standard': ('Werkslack', 'Factory'),
    'camo.modernarms.nato': ('NATO-Flecktarn', 'NATO three-tone'),
    'camo.modernarms.woodland': ('Waldtarn', 'Woodland'),
    'camo.modernarms.desert': ('Wüstentarn', 'Desert'),
    'camo.modernarms.winter': ('Wintertarn', 'Winter'),
    'camo.modernarms.urban': ('Stadttarn (digital)', 'Urban digital'),
    'screen.modernarms.workshop.paint_pick': ('Anstrich: %s', 'Scheme: %s'),
    'screen.modernarms.workshop.paint': ('Lackieren (%s× %s)', 'Paint (%s× %s)'),
    'screen.modernarms.workshop.paint_free': ('Lackieren', 'Paint'),
    'item.modernarms.armor_plate': ('Panzerstahlplatte', 'Armour Plate'),
    'item.modernarms.grenade_40mm': ('40-mm-Granate', '40 mm Grenade'),
    'block.modernarms.refinery': ('Diesel-Destille', 'Diesel Still'),
    'item.modernarms.jeep_armor_kit': ('Panzerungssatz (Geländewagen)', 'Armour Kit (Utility Truck)'),
    'item.modernarms.grenade_launcher_mount': ('Granatmaschinenwerfer Mk 19', 'Mk 19 Grenade Launcher Mount'),
    'item.modernarms.searchlight': ('Suchscheinwerfer', 'Searchlight'),
    'item.modernarms.fuel_rack': ('Kanisterhalterung', 'Jerry Can Rack'),
    'item.modernarms.bullbar': ('Rammschutz', 'Bull Bar'),
    'vehicle_weapon.modernarms.hmg': ('.50 BMG sMG', '.50 cal HMG'),
    'vehicle_weapon.modernarms.gl40': ('Mk 19 40 mm', 'Mk 19 40 mm'),
    'tooltip.modernarms.jerry_can': ('Diesel: %s / %s L', 'Diesel: %s / %s L'),
    'tooltip.modernarms.jerry_can.hint': ('An der Diesel-Destille füllen, Fahrzeug damit rechtsklicken', 'Fill at a diesel still, right-click a vehicle to refuel'),
    'tooltip.modernarms.vehicle.state': ('Zustand %s %% · Diesel %s L', 'Condition %s%% · Diesel %s L'),
    'tooltip.modernarms.vehicle.hint': ('Auf den Boden setzen; Schleichen + leere Hand hebt es wieder auf', 'Place on the ground; sneak with an empty hand to pick it up again'),
    'tooltip.modernarms.upgrade.for': ('Für: %s', 'For: %s'),
    'tooltip.modernarms.upgrade.jeep_armor_kit': ('Türplatten + MG-Schild: +40 Lebenspunkte, hält Gewehrfeuer ab, −30 % Explosionsschaden, schützt die Besatzung, etwas langsamer',
                                                 'Door plates + gun shield: +40 hit points, stops rifle fire, −30% blast damage, shields the crew, a bit slower'),
    'tooltip.modernarms.upgrade.grenade_launcher_mount': ('Ersetzt das sMG: Sprenggranaten im Bogen (Munition: 40-mm-Granaten)', 'Replaces the HMG: arcing explosive rounds (ammo: 40 mm grenades)'),
    'tooltip.modernarms.upgrade.searchlight': ('Licht nach vorn, an/aus mit der Taschenlampen-Taste', 'Lights the way ahead, toggle with the flashlight key'),
    'tooltip.modernarms.upgrade.fuel_rack': ('+40 L Tankinhalt (Geländewagen), +60 L bei allen anderen', '+40 L fuel capacity (jeep), +60 L on everything else'),
    'tooltip.modernarms.upgrade.bullbar': ('Stärkeres Rammen, kein Aufprallschaden, bricht durch Laub', 'Harder rams, no crash damage, breaks through leaves'),
    'message.modernarms.vehicle.weapon': ('Waffe: %s', 'Weapon: %s'),
    'message.modernarms.vehicle.can_empty': ('Der Kanister ist leer', 'The jerry can is empty'),
    'message.modernarms.vehicle.tank_full': ('Der Tank ist voll', 'The tank is full'),
    'message.modernarms.vehicle.refuelled': ('%s L getankt (%s / %s L)', 'Added %s L (%s / %s L)'),
    'message.modernarms.vehicle.ammo_full': ('Munitionskasten ist voll', 'Ammo box is full'),
    'message.modernarms.vehicle.loaded': ('%s Schuss für %s geladen (%s / %s)', 'Loaded %s rounds for the %s (%s / %s)'),
    'message.modernarms.vehicle.intact': ('Das Fahrzeug ist unbeschädigt', 'The vehicle is undamaged'),
    'message.modernarms.vehicle.repaired': ('Repariert: %s %%', 'Repaired: %s%%'),
    'message.modernarms.vehicle.too_damaged': ('Zu beschädigt zum Aufheben - erst reparieren', 'Too damaged to pick up - repair it first'),
    'message.modernarms.vehicle.no_space': ('Hier ist nicht genug Platz', 'There is not enough room here'),
    'message.modernarms.vehicle.upgrade_wrong': ('Passt nicht an dieses Fahrzeug', 'Does not fit this vehicle'),
    'message.modernarms.vehicle.upgrade_present': ('Schon eingebaut', 'Already installed'),
    'message.modernarms.vehicle.upgrade_installed': ('Eingebaut: %s', 'Installed: %s'),
    'message.modernarms.vehicle.upgrade_removed': ('Ausgebaut: %s', 'Removed: %s'),
    'message.modernarms.vehicle.no_upgrades': ('Keine Umbauten zum Ausbauen', 'No modifications to remove'),
    'message.modernarms.refinery.fuel_full': ('Die Feuerung ist voll', 'The firebox is full'),
    'message.modernarms.refinery.biomass_full': ('Der Kessel ist voll', 'The still is full'),
    'message.modernarms.refinery.can_full': ('Der Kanister ist voll', 'The jerry can is full'),
    'message.modernarms.refinery.empty': ('Noch kein Diesel in der Destille', 'No diesel in the still yet'),
    'message.modernarms.refinery.filled': ('%s L abgefüllt (%s / %s L)', 'Filled %s L (%s / %s L)'),
    'message.modernarms.refinery.status': ('Diesel %s/%s L · Biomasse %s/%s · %s', 'Diesel %s/%s L · Biomass %s/%s · %s'),
    'message.modernarms.refinery.hot': ('beheizt', 'heated'),
    'message.modernarms.refinery.cold': ('kalt - Kohle nachlegen oder auf Feuer stellen', 'cold - add coal or set it over a fire'),
    'hud.modernarms.vehicle.hull': ('Rumpf %s', 'Hull %s'),
    'tooltip.modernarms.vehicle.stats': ('%s Lebenspunkte · Panzerung: %s', '%s hit points · Armour: %s'),
    'armor_class.modernarms.none': ('keine', 'none'),
    'armor_class.modernarms.light': ('leicht – hält Gewehrfeuer', 'light – stops rifle fire'),
    'armor_class.modernarms.medium': ('mittel – hält Gewehre und MGs', 'medium – stops rifles and MGs'),
    'armor_class.modernarms.heavy': ('schwer – nur Kanonen und Raketen', 'heavy – only cannon and missiles'),
    'message.modernarms.vehicle.no_effect': ('Das richtet gegen Fahrzeuge nichts aus', 'That does nothing against a vehicle'),
    'hud.modernarms.vehicle.fuel': ('Diesel %s L', 'Fuel %s L'),
    'hud.modernarms.vehicle.no_fuel': ('Kein Diesel - mit einem vollen Kanister rechtsklicken', 'Out of fuel - right-click with a full jerry can'),
    'hud.modernarms.vehicle.no_ammo': ('Keine Munition - Fahrzeug mit %s rechtsklicken', 'No ammo - right-click the vehicle with %s'),
    'death.attack.modernarms.run_over': ('%1$s wurde überfahren', '%1$s was run over'),
    'death.attack.modernarms.run_over.player': ('%1$s wurde von %2$s überfahren', '%1$s was run over by %2$s'),
    'subtitles.modernarms.vehicle_hmg': ('Schweres MG feuert', 'Heavy MG fires'),
    'subtitles.modernarms.vehicle_gl': ('Granatwerfer feuert', 'Grenade launcher fires'),
    'subtitles.modernarms.engine': ('Motor läuft', 'Engine runs'),
    'subtitles.modernarms.engine_start': ('Motor springt an', 'Engine starts'),
    'subtitles.modernarms.refuel': ('Fahrzeug wird betankt', 'Vehicle refuels'),
    'subtitles.modernarms.ricochet': ('Querschläger an Panzerung', 'Ricochet off armour'),
    'key.modernarms.flashlight': ('Taschenlampe / Scheinwerfer', 'Flashlight / searchlight'),
    'key.modernarms.fire_mode': ('Feuermodus / Fahrzeugwaffe wechseln', 'Fire mode / vehicle weapon'),
    'key.modernarms.reload': ('Nachladen / Nebelwurf (Fahrzeug)', 'Reload / smoke (vehicle)'),
    'item.modernarms.tank': ('Kampfpanzer', 'Main Battle Tank'),
    'entity.modernarms.tank': ('Kampfpanzer', 'Main Battle Tank'),
    'item.modernarms.ifv': ('Schützenpanzer', 'Infantry Fighting Vehicle'),
    'entity.modernarms.ifv': ('Schützenpanzer', 'Infantry Fighting Vehicle'),
    'entity.modernarms.smoke_screen': ('Nebelwand', 'Smoke Screen'),
    'item.modernarms.track_segment': ('Kettenstrang', 'Track Segment'),
    'item.modernarms.cannon_barrel': ('Kanonenrohr', 'Cannon Barrel'),
    'item.modernarms.tank_shell_ap': ('120-mm-Pfeilgeschoss (AP)', '120 mm Sabot Round (AP)'),
    'item.modernarms.tank_shell_he': ('120-mm-Sprenggranate (HE)', '120 mm High-Explosive Round (HE)'),
    'item.modernarms.autocannon_25mm': ('25-mm-Patrone', '25 mm Cannon Round'),
    'item.modernarms.atgm_missile': ('Panzerabwehrlenkrakete', 'Anti-Tank Guided Missile'),
    'item.modernarms.smoke_canister': ('Nebelwurfkörper', 'Smoke Canister'),
    'item.modernarms.era_kit': ('Reaktivpanzerung', 'Reactive Armour Kit'),
    'item.modernarms.rws_mount': ('Waffenstation .50 BMG', '.50 cal Remote Weapon Station'),
    'item.modernarms.smoke_launcher': ('Nebelmittelwurfanlage', 'Smoke Grenade Dischargers'),
    'item.modernarms.camo_net': ('Tarnnetz', 'Camouflage Net'),
    'item.modernarms.power_pack': ('Leistungsgesteigertes Triebwerk', 'Uprated Power Pack'),
    'item.modernarms.slat_armor': ('Gitterpanzerung', 'Slat Armour'),
    'item.modernarms.atgm_launcher': ('Lenkflugkörper-Starter', 'ATGM Launcher'),
    'vehicle_weapon.modernarms.cannon_ap': ('120 mm Pfeil (AP)', '120 mm Sabot (AP)'),
    'vehicle_weapon.modernarms.cannon_he': ('120 mm Spreng (HE)', '120 mm HE'),
    'vehicle_weapon.modernarms.coax': ('7,62 mm Koax-MG', '7.62 mm Coax MG'),
    'vehicle_weapon.modernarms.autocannon': ('25 mm Maschinenkanone', '25 mm Autocannon'),
    'vehicle_weapon.modernarms.atgm': ('Lenkrakete', 'Guided Missile'),
    'tooltip.modernarms.upgrade.era_kit': ('Zusatzpanzerung an Ketten, Bug und Turm: +60–80 Lebenspunkte, Panzergranaten und Raketen richten nur etwa halb so viel Schaden an, −20–25 % Explosionsschaden, etwas langsamer',
                                          'Add-on armour on skirts, glacis and turret: +60-80 hit points, tank rounds and missiles do about half damage, −20-25% blast damage, slightly slower'),
    'tooltip.modernarms.upgrade.rws_mount': ('Fernbedienbares .50-MG auf dem Turmdach als zusätzliche Waffe (Munition: .50 BMG)',
                                            'Remote .50 cal on the turret roof as an extra weapon (ammo: .50 BMG)'),
    'tooltip.modernarms.upgrade.smoke_launcher': ('Nebelwand vor dem Turm mit der Nachlade-Taste (R). Mobs verlieren die Sicht. Nachfüllen mit Nebelwurfkörpern',
                                                 'Smoke screen in front of the turret with the reload key (R). Mobs lose sight. Refill with smoke canisters'),
    'tooltip.modernarms.upgrade.camo_net': ('Steht das Fahrzeug still (oder kriecht), wird die Besatzung viel später entdeckt',
                                           'While the vehicle stands still (or crawls), the crew is spotted much later'),
    'tooltip.modernarms.upgrade.power_pack': ('+20 % Höchstgeschwindigkeit, spritzigere Beschleunigung, aber 35 % mehr Verbrauch',
                                             '+20% top speed, quicker acceleration, but 35% more fuel'),
    'tooltip.modernarms.upgrade.slat_armor': ('Gitterkäfig um den Rumpf: +40 Lebenspunkte, Raketen und Lenkflugkörper zünden zu früh und richten kaum Schaden an, −20 % Explosionsschaden',
                                             'Cage around the hull: +40 hit points, rockets and missiles go off early and do little damage, −20% blast damage'),
    'tooltip.modernarms.upgrade.atgm_launcher': ('Zwei Lenkraketen am Turm, folgen deinem Zielpunkt (Munition: Panzerabwehrlenkraketen)',
                                                'Twin guided missiles on the turret, they follow your aim (ammo: anti-tank guided missiles)'),
    'message.modernarms.vehicle.no_smoke': ('Keine Nebelwurfkörper geladen', 'No smoke canisters loaded'),
    'message.modernarms.vehicle.smoke_loaded': ('Nebelwurfanlage: %s / %s Salven', 'Smoke dischargers: %s / %s salvos'),
    'hud.modernarms.vehicle.loading': ('Lädt...', 'Loading...'),
    'hud.modernarms.vehicle.smoke': ('Nebel: %s', 'Smoke: %s'),
    'hud.modernarms.vehicle.hidden': ('Getarnt', 'Camouflaged'),
    'subtitles.modernarms.tank_cannon': ('Panzerkanone feuert', 'Tank cannon fires'),
    'subtitles.modernarms.autocannon': ('Maschinenkanone feuert', 'Autocannon fires'),
    'subtitles.modernarms.atgm_launch': ('Lenkrakete startet', 'Missile launches'),
    'subtitles.modernarms.smoke_launch': ('Nebelwurfanlage feuert', 'Smoke dischargers fire'),
    'subtitles.modernarms.shell_impact': ('Geschoss schlägt ein', 'Round impacts'),
    'item.modernarms.rocket_truck': ('Raketenwerfer', 'Rocket Launcher Truck'),
    'entity.modernarms.rocket_truck': ('Raketenwerfer', 'Rocket Launcher Truck'),
    'item.modernarms.artillery_rocket': ('Artillerierakete', 'Artillery Rocket'),
    'item.modernarms.cab_armor_kit': ('Panzerkabine', 'Armoured Cab Kit'),
    'item.modernarms.fire_control': ('Feuerleitrechner', 'Fire Control Computer'),
    'item.modernarms.loading_crane': ('Ladekran', 'Loading Crane'),
    'vehicle_weapon.modernarms.rockets': ('Raketen (12 Rohre)', 'Rockets (12 tubes)'),
    'tooltip.modernarms.upgrade.cab_armor_kit': ('Platten an Türen und Dach, Gitter vor den Scheiben: +50–60 Lebenspunkte, hält Gewehrfeuer ab, −20–25 % Explosionsschaden, etwas langsamer',
                                                'Plates on doors and roof, grilles over the windows: +50-60 hit points, stops rifle fire, −20-25% blast damage, slightly slower'),
    'tooltip.modernarms.upgrade.fire_control': ('Laser-Entfernungsmesser und Rechner: halbe Streuung, genaue Entfernung und Flugzeit der Raketen',
                                               'Laser rangefinder and computer: half the dispersion, exact range and rocket flight time'),
    'tooltip.modernarms.upgrade.loading_crane': ('Kran auf der Ladefläche: das Werferpaket wird doppelt so schnell nachgeladen',
                                                'Crane on the deck: the rocket pod reloads twice as fast'),
    'hud.modernarms.artillery.no_target': ('Kein Ziel - schau auf den Boden', 'No target - look at the ground'),
    'hud.modernarms.artillery.range': ('Ziel ca. %s m', 'Target approx. %s m'),
    'hud.modernarms.artillery.range_fcs': ('Ziel %s m · Flugzeit %s s', 'Target %s m · flight time %s s'),
    'hud.modernarms.artillery.out_of_range': ('Außer Reichweite: %s m (max. %s m)', 'Out of range: %s m (max %s m)'),
    'hud.modernarms.artillery.too_close': ('Zu nah: %s m', 'Too close: %s m'),
    'hud.modernarms.artillery.pod': ('Rohre geladen: %s / %s', 'Tubes loaded: %s / %s'),
    'hud.modernarms.vehicle.pod_loading': ('Werfer wird nachgeladen...', 'Reloading the pod...'),
    'subtitles.modernarms.rocket_salvo': ('Rakete startet', 'Rocket launches'),
    'item.modernarms.attack_helicopter': ('Kampfhubschrauber', 'Attack Helicopter'),
    'entity.modernarms.attack_helicopter': ('Kampfhubschrauber', 'Attack Helicopter'),
    'item.modernarms.rotor_blade': ('Rotorblatt', 'Rotor Blade'),
    'item.modernarms.autocannon_30mm': ('30-mm-Patrone', '30 mm Cannon Round'),
    'item.modernarms.rocket_70mm': ('70-mm-Rakete', '70 mm Rocket'),
    'item.modernarms.decoy_flare': ('Täuschkörper', 'Decoy Flare'),
    'item.modernarms.cockpit_armor': ('Cockpitpanzerung', 'Cockpit Armour'),
    'item.modernarms.missile_rails': ('Lenkflugkörper-Starter (Hubschrauber)', 'Helicopter Missile Rails'),
    'item.modernarms.mast_sight': ('Wärmebildkamera', 'Thermal Sight'),
    'item.modernarms.flare_dispenser': ('Täuschkörperwerfer', 'Flare Dispenser'),
    'item.modernarms.sponson_tanks': ('Zusatztanks', 'Auxiliary Fuel Tanks'),
    'vehicle_weapon.modernarms.chain_gun': ('30 mm Bordkanone', '30 mm Chain Gun'),
    'vehicle_weapon.modernarms.heli_rockets': ('70 mm Raketen', '70 mm Rockets'),
    'tooltip.modernarms.upgrade.cockpit_armor': ('Platten um Cockpit, Triebwerke und Bauch: +30–60 Lebenspunkte, hält auch schweres MG-Feuer ab, −15–20 % Explosionsschaden, etwas langsamer',
                                                'Plates around the cockpit, engines and belly: +30-60 hit points, stops heavy machine gun fire too, −15-20% blast damage, slightly slower'),
    'tooltip.modernarms.upgrade.missile_rails': ('Vier Lenkraketen an den äußeren Stationen, sie fliegen zu deinem Zielpunkt (Munition: Panzerabwehrlenkraketen)',
                                                'Four guided missiles on the outer stations, they fly to your aim point (ammo: anti-tank guided missiles)'),
    'tooltip.modernarms.upgrade.mast_sight': ('Wärmebildkamera über dem Rotor oder unter dem Bug: Nachtsicht für den Piloten, Lebewesen im Blickfeld leuchten auf',
                                             'Thermal camera above the rotor or under the nose: night vision for the pilot, living things in view light up'),
    'tooltip.modernarms.upgrade.flare_dispenser': ('Täuschkörper mit der Nachlade-Taste (R): Lenkraketen in der Nähe verlieren das Ziel. Nachfüllen mit Täuschkörpern',
                                                  'Flares with the reload key (R): guided missiles nearby lose their lock. Refill with decoy flares'),
    'tooltip.modernarms.upgrade.sponson_tanks': ('Zusatztanks seitlich am Rumpf: +120 Liter (Kampfhubschrauber), sonst +50 % Tankinhalt', 'Fuel cells along the fuselage: +120 litres (attack helicopter), +50% fuel capacity on the others'),
    'message.modernarms.vehicle.no_flares': ('Keine Täuschkörper geladen', 'No flares loaded'),
    'message.modernarms.vehicle.flares_loaded': ('Täuschkörperwerfer: %s / %s Salven', 'Flare dispensers: %s / %s salvos'),
    'message.modernarms.vehicle.land_first': ('Erst landen!', 'Land first!'),
    'hud.modernarms.vehicle.flares': ('Täuschkörper: %s', 'Flares: %s'),
    'hud.modernarms.vehicle.altitude': ('Höhe %s m', 'Alt. %s m'),
    'hud.modernarms.vehicle.rotor_spool': ('Rotor läuft hoch: %s %%', 'Rotor spinning up: %s%%'),
    'hud.modernarms.vehicle.heli_controls': ('Leertaste: steigen · Sprinten: sinken · W/S: vor/zurück · A/D: drehen',
                                            'Space: climb · Sprint: descend · W/S: forward/back · A/D: turn'),
    'subtitles.modernarms.heli_rotor': ('Hubschrauber', 'Helicopter'),
    'subtitles.modernarms.uh60_rotor': ('Transporthubschrauber', 'Transport helicopter'),
    'subtitles.modernarms.heli_start': ('Turbine startet', 'Turbine starts'),
    'subtitles.modernarms.chain_gun': ('Bordkanone feuert', 'Chain gun fires'),
    'subtitles.modernarms.heli_rocket': ('Rakete zischt los', 'Rocket fires'),
    'subtitles.modernarms.flares': ('Täuschkörper', 'Flares'),
    'item.modernarms.hmg_tripod': ('Schweres MG (Dreibein)', 'Heavy MG (Tripod)'),
    'entity.modernarms.hmg_tripod': ('Schweres MG', 'Heavy MG'),
    'item.modernarms.mortar': ('81-mm-Mörser', '81 mm Mortar'),
    'item.modernarms.defense_mg': ('Waffenstation (Basis)', 'Weapon Station (Base)'),
    'entity.modernarms.defense_mg': ('Waffenstation', 'Weapon Station'),
    'item.modernarms.defense_cram': ('Nahbereichsabwehr (Basis)', 'Close-in Defence Gun (Base)'),
    'entity.modernarms.defense_cram': ('Nahbereichsabwehr', 'Close-in Defence Gun'),
    'item.modernarms.defense_sam': ('Flugabwehr-Raketenwerfer (Basis)', 'Air Defence Launcher (Base)'),
    'entity.modernarms.defense_sam': ('Flugabwehr-Raketenwerfer', 'Air Defence Launcher'),
    'item.modernarms.defense_at': ('Panzerabwehrstellung (Basis)', 'Anti-tank Post (Base)'),
    'entity.modernarms.defense_at': ('Panzerabwehrstellung', 'Anti-tank Post'),
    'tooltip.modernarms.emplacement.defense_mg': ('Wird am Lagetisch gebaut. Schießt bei Alarm selbst, sonst auf Monster vor der Basis; Munition aus dem Munitionslager',
                                                  'Built at the situation table. Fires by itself on alarm, otherwise at monsters before the base; ammunition from the ammo store'),
    'tooltip.modernarms.emplacement.defense_cram': ('Wird am Lagetisch gebaut. Schießt Mörsergranaten und Raketen ab',
                                                    'Built at the situation table. Shoots down mortar bombs and rockets'),
    'tooltip.modernarms.emplacement.defense_sam': ('Wird am Lagetisch gebaut. Nur gegen Hubschrauber',
                                                   'Built at the situation table. Only against helicopters'),
    'tooltip.modernarms.emplacement.defense_at': ('Wird am Lagetisch gebaut. Lenkflugkörper gegen Fahrzeuge',
                                                  'Built at the situation table. Guided missiles against vehicles'),
    'entity.modernarms.mortar': ('Mörser', 'Mortar'),
    'item.modernarms.mortar_shell': ('Mörsergranate', 'Mortar Bomb'),
    'vehicle_weapon.modernarms.mortar': ('81 mm Mörser', '81 mm Mortar'),
    'tooltip.modernarms.emplacement.hmg_tripod': ('.50 BMG, schwenkt mit deinem Blick. Munition per Rechtsklick nachfüllen',
                                                 '.50 BMG, swings with your view. Right-click with ammo to load'),
    'tooltip.modernarms.emplacement.mortar': ('Schau auf den Zielpunkt (15–110 Blöcke): das Rohr richtet sich selbst. Munition: Mörsergranaten',
                                             'Look at the target (15–110 blocks): the tube lays itself. Ammo: mortar bombs'),
    'tooltip.modernarms.emplacement.state': ('Zustand %s %%', 'Condition %s%%'),
    'subtitles.modernarms.mortar_fire': ('Mörser feuert', 'Mortar fires'),
    'subtitles.modernarms.mortar_whistle': ('Granate pfeift heran', 'Shell whistles in'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in VEH.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- gear
shaped('night_vision_goggles', ['NIN', 'TGT'], {'N': 'minecraft:iron_nugget', 'I': 'minecraft:iron_ingot', 'T': 'minecraft:tinted_glass',
                                                'G': 'minecraft:glowstone_dust'}, M('night_vision_goggles'), group='gear')
shaped('binoculars', ['SNS'], {'S': 'minecraft:spyglass', 'N': 'minecraft:iron_nugget'}, M('binoculars'), group='gear')
shaped('ghillie_suit', ['SLS', 'L L', 'L L'], {'S': 'minecraft:string', 'L': '#minecraft:leaves'}, M('ghillie_suit'), group='gear')
shaped('backpack', ['SLS', 'LCL', 'LLL'], {'S': 'minecraft:string', 'L': 'minecraft:leather', 'C': 'minecraft:chest'}, M('backpack'), group='gear')
shaped('ammo_pouches', ['L L', 'LSL'], {'L': 'minecraft:leather', 'S': 'minecraft:string'}, M('ammo_pouches'), group='gear')
write(f'data/{MOD}/recipe/gear_mount.json', {'type': M('gear_mount'), 'category': 'equipment'})
GEAR = {
    'item.modernarms.night_vision_goggles': ('Nachtsichtgerät', 'Night Vision Goggles'),
    'item.modernarms.binoculars': ('Fernglas', 'Binoculars'),
    'item.modernarms.ghillie_suit': ('Ghillie-Anzug', 'Ghillie Suit'),
    'item.modernarms.backpack': ('Rucksack', 'Backpack'),
    'item.modernarms.ammo_pouches': ('Magazintaschen', 'Magazine Pouches'),
    'key.modernarms.nvg': ('Nachtsichtgerät auf/ab', 'Night vision up/down'),
    'tooltip.modernarms.nvg': ('Auf dem Kopf tragen, mit N herunterklappen: Nachtsicht', 'Wear on your head, flip down with N: night vision'),
    'tooltip.modernarms.nvg.mount': ('Mit einem Gefechtshelm in die Werkbank legen, um es auf den Helm zu montieren',
                                     'Combine with a combat helmet in a crafting grid to mount it on the helmet'),
    'tooltip.modernarms.binoculars': ('6-fach Zoom mit Entfernungsmesser. Linksklick beim Durchschauen markiert das Ziel',
                                      '6x zoom with rangefinder. Left-click while looking through marks the target'),
    'tooltip.modernarms.ghillie': ('Als Hose tragen: Gegner bemerken dich erst viel später (ducken, stillhalten, im Grünen noch besser)',
                                   'Wear as leggings: enemies notice you much later (crouching, keeping still and greenery help)'),
    'tooltip.modernarms.ghillie.shot': ('Wer schießt, verrät sich für 5 Sekunden', 'Firing gives you away for 5 seconds'),
    'tooltip.modernarms.pouches': ('Mit einem Plattenträger in die Werkbank legen: 20 % schneller nachladen',
                                   'Combine with a plate carrier in a crafting grid: reload 20% faster'),
    'tooltip.modernarms.backpack': ('%s / %s Plätze belegt. Rechtsklick öffnet ihn; im Inventar sitzt er auf deinem Rücken',
                                    '%s / %s slots used. Right-click to open; in your inventory it rides on your back'),
    'message.modernarms.nvg.none': ('Kein Nachtsichtgerät aufgesetzt', 'No night vision goggles worn'),
    'message.modernarms.nvg.on': ('Nachtsicht an', 'Night vision on'),
    'message.modernarms.nvg.off': ('Nachtsicht aus', 'Night vision off'),
    'message.modernarms.mark.target': ('Markiert: %s (%s m)', 'Marked: %s (%s m)'),
    'message.modernarms.mark.point': ('Punkt markiert (%s m)', 'Point marked (%s m)'),
    'message.modernarms.mark.nothing': ('Kein Ziel in Reichweite', 'Nothing in range'),
    'hud.modernarms.binoculars.hint': ('Linksklick: Ziel markieren', 'Left-click: mark target'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in GEAR.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- terrain damage
# blocks no round can damage (add your own bunker blocks with a datapack)
write(f'data/{MOD}/tags/block/bulletproof.json', {'values': [
    'minecraft:obsidian', 'minecraft:crying_obsidian', 'minecraft:reinforced_deepslate', 'minecraft:netherite_block',
    'minecraft:ancient_debris', 'minecraft:respawn_anchor', 'minecraft:enchanting_table', 'minecraft:end_portal_frame',
    'minecraft:bedrock', 'minecraft:barrier']})

# ---------------------------------------------------------------- vehicle crews and abilities
CREW = {
    'key.modernarms.vehicle_ability': ('Fahrzeug-Fähigkeit', 'Vehicle ability'),
    'hud.modernarms.map.title': ('Kartenansicht – Feuerleitung', 'Map view – fire control'),
    'hud.modernarms.map.controls': ('Maus/WASD: Ziel verschieben · Mausrad: Höhe · Linksklick: Feuer · %s: zurück',
                                    'Mouse/WASD: move target · Wheel: height · Left-click: fire · %s: back'),
    'message.modernarms.vehicle.no_ability': ('Dieses Fahrzeug hat keine Sonderfähigkeit', 'This vehicle has no special ability'),
    'hud.modernarms.artyview.title': ('Artilleriesicht – %s', 'Artillery view – %s'),
    'hud.modernarms.artyview.controls': ('Maus/WASD: Ziel · Mausrad: Zoom · Linksklick: Feuer · %s: Munition/Modus · %s: Direktsicht',
                                         'Mouse/WASD: target · Wheel: zoom · Left-click: fire · %s: ammo/mode · %s: direct view'),
    'hud.modernarms.artyview.laying': ('Richtet …', 'Laying …'),
    'hud.modernarms.artyview.on_target': ('Ziel erfasst – Feuer frei', 'On target – fire'),
    'hud.modernarms.artyview.blocked': ('Flugbahn blockiert – Steilfeuer oder anderer Standort', 'Trajectory blocked – high angle or move'),
    'hud.modernarms.artyview.scatter': ('Streuung ±%s × ±%s m', 'Scatter ±%s × ±%s m'),
    'hud.modernarms.artyview.hint': ('%s: Artilleriesicht', '%s: artillery view'),
    'hud.modernarms.artyview.blind': ('Zielgebiet außer Sichtweite – Gitter auf Zielhöhe', 'Target area beyond view distance – grid at target height'),
    'item.modernarms.mortar_smoke': ('Mörser-Nebelgranate', 'Mortar Smoke Bomb'),
    'item.modernarms.mortar_flare': ('Mörser-Leuchtgranate', 'Mortar Illumination Bomb'),
    'vehicle_weapon.modernarms.mortar_smoke': ('81 mm Nebel', '81 mm Smoke'),
    'vehicle_weapon.modernarms.mortar_flare': ('81 mm Leucht', '81 mm Illumination'),
    'entity.modernarms.illumination_flare': ('Leuchtkörper', 'Illumination Flare'),
    'message.modernarms.vehicle.tow.on': ('%s angehängt', '%s hitched up'),
    'message.modernarms.vehicle.tow.off': ('%s abgehängt', '%s unhitched'),
    'message.modernarms.vehicle.tow.none': ('Hinter dem Wagen steht nichts zum Anhängen (leeres MG oder Mörser)',
                                            'Nothing to hitch behind the vehicle (an empty HMG or mortar)'),
    'message.modernarms.vehicle.thermal.on': ('Wärmebildgerät an', 'Thermal sight on'),
    'message.modernarms.vehicle.thermal.off': ('Wärmebildgerät aus', 'Thermal sight off'),
    'message.modernarms.vehicle.dismount': ('%s abgesessen – Heckklappe offen', '%s dismounted – ramp down'),
    'message.modernarms.vehicle.dismount.none': ('Hinten sitzt niemand', 'Nobody in the back'),
    'hud.modernarms.vehicle.thermal': ('WÄRMEBILD', 'THERMAL'),
    'hud.modernarms.vehicle.towing': ('Im Schlepp: %s', 'Towing: %s'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in CREW.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- soldiers
SOLDIERS = {
    'block.modernarms.barracks': ('Kaserne', 'Barracks'),
    'item.modernarms.radio': ('Funkgerät', 'Field Radio'),
    'entity.modernarms.soldier': ('Soldat', 'Soldier'),
    'soldier_role.modernarms.rifleman': ('Schütze', 'Rifleman'),
    'soldier_role.modernarms.machine_gunner': ('MG-Schütze', 'Machine Gunner'),
    'soldier_role.modernarms.marksman': ('Scharfschütze', 'Marksman'),
    'soldier_role.modernarms.medic': ('Sanitäter', 'Medic'),
    'soldier_role.modernarms.rifleman.desc': ('Sturmgewehr mit Optik, Helm und Schutzweste. Der Allrounder.',
                                              'Assault rifle with an optic, helmet and plate carrier. The all-rounder.'),
    'soldier_role.modernarms.machine_gunner.desc': ('M249 mit Zweibein: lange Feuerstöße, die Gegner niederhalten. Am besten gepanzert.',
                                                    'M249 on a bipod: long bursts that pin enemies down. The best armour.'),
    'soldier_role.modernarms.marksman.desc': ('Repetierer mit Zielfernrohr, Tarnanzug. Trifft auf große Entfernung.',
                                              'Bolt-action rifle with a scope, ghillie suit. Hits from far away.'),
    'soldier_role.modernarms.medic.desc': ('Maschinenpistole. Verbindet verwundete Soldaten und dich, stoppt Blutungen.',
                                           'Submachine gun. Patches up wounded soldiers and you, stops bleeding.'),
    'screen.modernarms.barracks': ('Kaserne – Soldaten anwerben', 'Barracks – recruit soldiers'),
    'screen.modernarms.barracks.hire': ('Anwerben: %s ◆', 'Hire: %s ◆'),
    'screen.modernarms.barracks.emeralds': ('Smaragde: %s', 'Emeralds: %s'),
    'screen.modernarms.barracks.help': ('Befehle gibst du mit dem Funkgerät. Rechtsklick auf einen Soldaten: folgen/halten.',
                                        'Give orders with the field radio. Right-click a soldier: follow/hold.'),
    'message.modernarms.soldier.recruited': ('%s angeworben – meldet sich an der Tür', '%s recruited – reporting at the door'),
    'message.modernarms.soldier.limit': ('Du befehligst schon %s Soldaten', 'You already command %s soldiers'),
    'message.modernarms.soldier.too_poor': ('Dafür brauchst du %s Smaragde', 'You need %s emeralds for that'),
    'message.modernarms.soldier.hold': ('%s hält die Stellung', '%s holds this position'),
    'message.modernarms.soldier.follow': ('%s folgt dir', '%s follows you'),
    'message.modernarms.soldier.swap': ('%s nimmt %s', '%s takes the %s'),
    'message.modernarms.soldier.fallen': ('%s (%s) ist gefallen', '%s (%s) was killed in action'),
    'message.modernarms.soldier.no_seat': ('%s: kein Platz mehr im Fahrzeug', '%s: no seat left in the vehicle'),
    'radio.modernarms.order.follow': ('Mir folgen', 'Follow me'),
    'radio.modernarms.order.hold': ('Stellung halten', 'Hold position'),
    'radio.modernarms.order.advance': ('Vorrücken (Blickpunkt)', 'Advance (where I look)'),
    'radio.modernarms.order.attack': ('Ziel angreifen', 'Attack target'),
    'radio.modernarms.order.mount': ('Aufsitzen', 'Mount up'),
    'radio.modernarms.order.dismount': ('Absitzen', 'Dismount'),
    'message.modernarms.radio.mode': ('Funk: %s', 'Radio: %s'),
    'message.modernarms.radio.sent': ('Befehl „%s“ an %s Soldaten', 'Order "%s" to %s soldiers'),
    'message.modernarms.radio.nobody': ('Kein Soldat in Funkreichweite', 'No soldier within radio range'),
    'message.modernarms.radio.no_point': ('Kein Punkt im Blick', 'Not looking at anything'),
    'message.modernarms.radio.no_target': ('Kein Ziel im Visier', 'No target in sight'),
    'message.modernarms.radio.no_vehicle': ('Kein Fahrzeug im Blick', 'Not looking at a vehicle'),
    'tooltip.modernarms.radio.order': ('Befehl: %s', 'Order: %s'),
    'tooltip.modernarms.radio.help': ('Schleichen + Rechtsklick: Befehl wählen · Rechtsklick: senden',
                                      'Sneak + right-click: pick order · Right-click: send'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in SOLDIERS.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)
shaped('barracks', ['WWW', 'IBI', 'PDP'], {'W': 'minecraft:green_wool', 'I': I, 'B': 'minecraft:bell', 'P': '#minecraft:planks',
                                           'D': '#minecraft:wooden_doors'}, M('barracks'))
shaped('radio', ['  L', 'IRI', 'ICI'], {'L': 'minecraft:lightning_rod', 'I': I, 'R': 'minecraft:redstone', 'C': C}, M('radio'))
write(f'data/{MOD}/loot_table/blocks/barracks.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('barracks')}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})


# ------------------------------------------------------------------ more ground vehicles (part 1)
shaped('mrap', ['PGP', 'WEW', 'PZP'], {'P': P, 'G': 'minecraft:glass_pane', 'W': M('wheel'), 'E': M('engine'), 'Z': ZA}, M('mrap'))
shaped('fennek', ['PSP', 'WEW', ' Z '], {'P': P, 'S': 'minecraft:spyglass', 'W': M('wheel'), 'E': M('engine'), 'Z': ZA}, M('fennek'))
shaped('stryker_mgs', ['PCP', 'WEW', 'WZW'], {'P': P, 'C': M('cannon_barrel'), 'W': M('wheel'), 'E': M('engine'), 'Z': ZA}, M('stryker_mgs'))
shaped('gepard', ['HOH', 'TET', 'PZP'], {'H': HB, 'O': 'minecraft:observer', 'T': M('track_segment'), 'E': M('engine'), 'P': P, 'Z': ZA},
       M('gepard'))
shaped('wiesel', ['PHP', 'TET', ' Z '], {'P': P, 'H': HB, 'T': M('track_segment'), 'E': M('engine'), 'Z': ZA}, M('wiesel'))
shaped('leopard2', ['PCP', 'TET', 'XZX'], {'P': P, 'C': M('cannon_barrel'), 'T': M('track_segment'), 'E': M('engine'), 'X': X, 'Z': ZA},
       M('leopard2'))
shaped('puma', ['PHP', 'TET', 'XZX'], {'P': P, 'H': HB, 'T': M('track_segment'), 'E': M('engine'), 'X': X, 'Z': ZA}, M('puma'))
shapeless('autocannon_35mm', [C, G, 'minecraft:tnt', N, 'minecraft:redstone'], M('autocannon_35mm'), 48)
VEHICLES2 = {
    'item.modernarms.mrap': ('MRAP', 'MRAP'),
    'entity.modernarms.mrap': ('MRAP', 'MRAP'),
    'item.modernarms.fennek': ('Spähwagen Fennek', 'Fennek Scout Car'),
    'entity.modernarms.fennek': ('Spähwagen Fennek', 'Fennek Scout Car'),
    'item.modernarms.stryker_mgs': ('Radpanzer Stryker MGS', 'Stryker MGS'),
    'entity.modernarms.stryker_mgs': ('Radpanzer Stryker MGS', 'Stryker MGS'),
    'item.modernarms.gepard': ('Flakpanzer Gepard', 'Gepard Anti-Aircraft Gun'),
    'entity.modernarms.gepard': ('Flakpanzer Gepard', 'Gepard Anti-Aircraft Gun'),
    'item.modernarms.wiesel': ('Waffenträger Wiesel 1', 'Wiesel 1 Weapons Carrier'),
    'entity.modernarms.wiesel': ('Waffenträger Wiesel 1', 'Wiesel 1 Weapons Carrier'),
    'item.modernarms.leopard2': ('Kampfpanzer Leopard 2A7', 'Leopard 2A7 Main Battle Tank'),
    'entity.modernarms.leopard2': ('Kampfpanzer Leopard 2A7', 'Leopard 2A7 Main Battle Tank'),
    'item.modernarms.puma': ('Schützenpanzer Puma', 'Puma Infantry Fighting Vehicle'),
    'entity.modernarms.puma': ('Schützenpanzer Puma', 'Puma Infantry Fighting Vehicle'),
    'vehicle_weapon.modernarms.mk30': ('30 mm Maschinenkanone', '30 mm Autocannon'),
    'item.modernarms.autocannon_35mm': ('35-mm-Flakpatrone', '35 mm Flak Round'),
    'vehicle_weapon.modernarms.flak': ('35 mm Zwillingsflak', 'Twin 35 mm AA Guns'),
    'vehicle_weapon.modernarms.cram': ('25 mm Abwehrkanone', '25 mm Defence Gun'),
    'vehicle_weapon.modernarms.sam': ('Flugabwehrraketen', 'Air Defence Missiles'),
    'message.modernarms.vehicle.recon.on': ('Sensormast ausgefahren – anhalten zum Aufklären', 'Sensor mast up – stop to scout'),
    'message.modernarms.vehicle.recon.off': ('Sensormast eingefahren', 'Sensor mast down'),
    'message.modernarms.vehicle.radar.on': ('Suchradar an', 'Search radar on'),
    'message.modernarms.vehicle.radar.off': ('Suchradar aus', 'Search radar off'),
    'hud.modernarms.vehicle.recon': ('Aufklärung: %s Ziele', 'Recon: %s contacts'),
    'hud.modernarms.vehicle.recon.moving': ('Aufklärung: nur im Stand', 'Recon: only when stopped'),
    'hud.modernarms.vehicle.radar': ('Radar: %s Luftziele', 'Radar: %s air contacts'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in VEHICLES2.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ------------------------------------------------------------------ more ground vehicles (part 2)
shaped('pzh2000', ['CCP', 'TET', 'PZP'], {'C': M('cannon_barrel'), 'P': P, 'T': M('track_segment'), 'E': M('engine'), 'Z': ZA}, M('pzh2000'))
shaped('m270', ['DDP', 'TET', 'PZP'], {'D': 'minecraft:dispenser', 'P': P, 'T': M('track_segment'), 'E': M('engine'), 'Z': ZA}, M('m270'))
shaped('aav', ['PHP', 'TET', 'BZB'], {'P': P, 'H': HB, 'T': M('track_segment'), 'E': M('engine'), 'B': '#minecraft:boats', 'Z': ZA}, M('aav'))
shaped('artillery_shell_155', [' T ', 'CTC', 'IGI'], {'T': 'minecraft:tnt', 'C': C, 'I': I, 'G': G}, M('artillery_shell_155'), 6, group='ammo')
VEHICLES3 = {
    'item.modernarms.pzh2000': ('Panzerhaubitze 2000', 'PzH 2000 Howitzer'),
    'entity.modernarms.pzh2000': ('Panzerhaubitze 2000', 'PzH 2000 Howitzer'),
    'item.modernarms.m270': ('Raketenwerfer M270', 'M270 Rocket Launcher'),
    'entity.modernarms.m270': ('Raketenwerfer M270', 'M270 Rocket Launcher'),
    'item.modernarms.aav': ('Amphibienpanzer', 'Amphibious Assault Vehicle'),
    'entity.modernarms.aav': ('Amphibienpanzer', 'Amphibious Assault Vehicle'),
    'item.modernarms.artillery_shell_155': ('155-mm-Granate', '155 mm Shell'),
    'vehicle_weapon.modernarms.howitzer': ('155 mm Flachfeuer', '155 mm Low Angle'),
    'vehicle_weapon.modernarms.howitzer_high': ('155 mm Steilfeuer', '155 mm High Angle'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in VEHICLES3.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ------------------------------------------------------------------ small boats
shaped('patrol_boat', [' H ', 'BEB', 'IXI'], {'H': HB, 'B': '#minecraft:boats', 'E': M('engine'), 'I': I, 'X': X}, M('patrol_boat'))
shaped('landing_craft', ['PHP', 'BEB', 'XXX'], {'P': P, 'H': HB, 'B': '#minecraft:boats', 'E': M('engine'), 'X': X}, M('landing_craft'))
shaped('boat_armor_kit', ['PBP', ' P '], {'P': P, 'B': 'minecraft:iron_bars'}, M('boat_armor_kit'), group='vehicle_upgrades')
BOATS = {
    'item.modernarms.patrol_boat': ('Patrouillenboot', 'Patrol Boat'),
    'entity.modernarms.patrol_boat': ('Patrouillenboot', 'Patrol Boat'),
    'item.modernarms.landing_craft': ('Landungsboot', 'Landing Craft'),
    'entity.modernarms.landing_craft': ('Landungsboot', 'Landing Craft'),
    'item.modernarms.boat_armor_kit': ('Bootspanzerung', 'Boat Armour Kit'),
    'tooltip.modernarms.upgrade.boat_armor_kit': ('Schilde an Waffe und Steuerstand: mehr Lebenspunkte, hält Gewehrfeuer ab, −15 % Explosionsschaden, etwas langsamer',
                                                  'Shields on the gun and the helm: more hit points, stops rifle fire, −15 % blast damage, a bit slower'),
    'message.modernarms.vehicle.dismount.ramp': ('%s abgesessen – Bugrampe unten', '%s dismounted – bow ramp down'),
    'message.modernarms.vehicle.beached': ('Auf Grund gelaufen – rückwärts freifahren', 'Run aground – back off astern'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in BOATS.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ------------------------------------------------------------------ predator drone
shaped('predator', ['WSW', 'IEI', ' C '], {'W': 'minecraft:phantom_membrane', 'S': 'minecraft:spyglass', 'I': I, 'E': M('engine'),
                                          'C': 'minecraft:comparator'}, M('predator'))
shaped('drone_terminal', ['GGG', 'RCR', 'IXI'], {'G': 'minecraft:glass_pane', 'R': 'minecraft:redstone', 'C': 'minecraft:comparator',
                                                 'I': I, 'X': X}, M('drone_terminal'))
shapeless('hellfire_missile', ['minecraft:tnt', 'minecraft:tnt', I, I, C, 'minecraft:redstone', 'minecraft:glass_pane'],
          M('hellfire_missile'), 4)
write(f'data/{MOD}/loot_table/blocks/drone_terminal.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('drone_terminal')}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
write('data/minecraft/tags/block/mineable/pickaxe.json', {'replace': False, 'values': [M('barbed_wire'), M('claymore'), M('refinery'),
                                                                                      M('drone_terminal'), M('reloading_press'),
                                                                                      M('flag'), M('flag_pole'), M('at_mine')]})
DRONE = {
    'item.modernarms.predator': ('Drohne MQ-1 Predator', 'MQ-1 Predator Drone'),
    'entity.modernarms.predator': ('Drohne MQ-1 Predator', 'MQ-1 Predator Drone'),
    'block.modernarms.drone_terminal': ('Drohnen-Bodenstation', 'Drone Ground Station'),
    'item.modernarms.hellfire_missile': ('Hellfire-Rakete', 'Hellfire Missile'),
    'vehicle_weapon.modernarms.hellfire': ('Hellfire (lasergelenkt)', 'Hellfire (laser-guided)'),
    'message.modernarms.drone.connected': ('Verbindung zur Drohne steht', 'Drone link up'),
    'message.modernarms.drone.paired': ('Drohne mit dieser Bodenstation gekoppelt', 'Drone paired with this ground station'),
    'message.modernarms.drone.none': ('Keine Drohne in %s Blöcken Umkreis', 'No drone within %s blocks'),
    'message.modernarms.drone.busy': ('%s fliegt die Drohne gerade', '%s is flying the drone'),
    'message.modernarms.drone.exit': ('Steuerung abgegeben – die Drohne kreist weiter', 'Controls released – the drone keeps circling'),
    'message.modernarms.drone.lost': ('Verbindung zur Drohne verloren', 'Drone link lost'),
    'message.modernarms.drone.terminal': ('Bodenstation zerstört – Verbindung weg', 'Ground station destroyed – link lost'),
    'message.modernarms.drone.left': ('Bodenstation verlassen – Verbindung getrennt', 'Left the ground station – link cut'),
    'message.modernarms.drone.hurt': ('Angegriffen! Verbindung getrennt', 'Under attack! Link cut'),
    'message.modernarms.drone.range': ('Außer Funkreichweite – die Drohne fliegt zurück', 'Out of radio range – the drone flies back'),
    'message.modernarms.drone.orbit.on': ('Autopilot: Kreisen', 'Autopilot: orbit'),
    'message.modernarms.drone.orbit.off': ('Autopilot aus', 'Autopilot off'),
    'hud.modernarms.drone.alt': ('HÖHE %s m', 'ALT %s m'),
    'hud.modernarms.drone.speed': ('GESCHW %s km/h', 'SPD %s km/h'),
    'hud.modernarms.drone.heading': ('KURS %s°', 'HDG %s°'),
    'hud.modernarms.drone.throttle': ('SCHUB %s %%', 'THR %s %%'),
    'hud.modernarms.drone.fuel': ('KRAFTSTOFF %s L', 'FUEL %s L'),
    'hud.modernarms.drone.link': ('FUNK %s m', 'LINK %s m'),
    'hud.modernarms.drone.hull': ('ZELLE %s %%', 'AIRFRAME %s %%'),
    'hud.modernarms.drone.orbit': ('KREISEN', 'ORBIT'),
    'hud.modernarms.drone.thermal': ('WÄRMEBILD', 'THERMAL'),
    'hud.modernarms.drone.zoom': ('ZOOM 4×', 'ZOOM 4×'),
    'hud.modernarms.drone.target': ('ZIEL %s m', 'TARGET %s m'),
    'hud.modernarms.drone.no_target': ('KEIN ZIEL', 'NO TARGET'),
    'hud.modernarms.drone.stall': ('ÜBERZOGEN – SCHUB GEBEN', 'STALL – THROTTLE UP'),
    'hud.modernarms.drone.range': ('AUSSER REICHWEITE – KEHRT UM', 'OUT OF RANGE – TURNING BACK'),
    'hud.modernarms.drone.takeoff': ('W hält Schub: über 50 % rollt sie los und hebt ab', 'Hold W for throttle: above 50 % it rolls and lifts off'),
    'hud.modernarms.drone.help': ('W/S Schub · A/D Kurve · Leertaste/Strg Höhe · H Kreisen · J Wärmebild · Rechtsklick Zoom · Schleichen Trennen',
                                  'W/S throttle · A/D turn · Space/Ctrl altitude · H orbit · J thermal · right click zoom · sneak to exit'),
}
# ------------------------------------------------------------------ jets
shaped('jet_engine', ['IXI', 'BEB', 'IXI'], {'I': I, 'X': X, 'B': 'minecraft:blaze_rod', 'E': M('engine')}, M('jet_engine'),
       group='vehicle_parts')
shaped('a10', ['PGP', 'JHJ', 'PZP'], {'P': P, 'G': 'minecraft:glass_pane', 'J': M('jet_engine'), 'H': HB, 'Z': ZA}, M('a10'))
shaped('f35', ['IGI', 'JCJ', 'XZX'], {'I': I, 'G': 'minecraft:glass_pane', 'J': M('jet_engine'), 'C': 'minecraft:comparator',
                                      'X': X, 'Z': ZA}, M('f35'))
shaped('eurofighter', ['ZGI', 'JCJ', 'IXI'], {'I': I, 'G': 'minecraft:glass_pane', 'J': M('jet_engine'),
                                              'C': 'minecraft:comparator', 'X': X, 'Z': ZA}, M('eurofighter'))
shaped('b21', ['XGX', 'JZJ', 'PJP'], {'X': X, 'G': 'minecraft:glass_pane', 'J': M('jet_engine'), 'Z': ZA, 'P': P}, M('b21'))
# AC-130: four engines, the howitzer barrel and an armour plate for the gun deck
shaped('ac130', ['JGJ', 'HZP', 'JXJ'], {'J': M('jet_engine'), 'G': 'minecraft:glass_pane', 'H': M('heavy_barrel'), 'Z': ZA,
                                       'P': P, 'X': X}, M('ac130'))
shapeless('autocannon_40mm', [C, C, 'minecraft:tnt', N, 'minecraft:gunpowder'], M('autocannon_40mm'), 16)
shapeless('howitzer_shell_105', [C, 'minecraft:tnt', 'minecraft:tnt', I, I], M('howitzer_shell_105'), 6)
shapeless('aam_missile', ['minecraft:tnt', I, I, C, 'minecraft:redstone', 'minecraft:blaze_powder'], M('aam_missile'), 4)
shapeless('aircraft_bomb', ['minecraft:tnt', 'minecraft:tnt', 'minecraft:tnt', I, I, N], M('aircraft_bomb'), 4)
JETS = {
    'item.modernarms.a10': ('Erdkampfflugzeug A-10', 'A-10 Attack Jet'),
    'entity.modernarms.a10': ('Erdkampfflugzeug A-10', 'A-10 Attack Jet'),
    'item.modernarms.f35': ('Kampfjet F-35', 'F-35 Fighter Jet'),
    'entity.modernarms.f35': ('Kampfjet F-35', 'F-35 Fighter Jet'),
    'item.modernarms.eurofighter': ('Eurofighter Typhoon', 'Eurofighter Typhoon'),
    'entity.modernarms.eurofighter': ('Eurofighter Typhoon', 'Eurofighter Typhoon'),
    'item.modernarms.b21': ('Bomber B-21 Raider', 'B-21 Raider Bomber'),
    'entity.modernarms.b21': ('Bomber B-21 Raider', 'B-21 Raider Bomber'),
    'vehicle_weapon.modernarms.bomb_bay': ('Bombenschacht', 'Bomb Bay'),
    'item.modernarms.ac130': ('Gunship AC-130', 'AC-130 Gunship'),
    'entity.modernarms.ac130': ('Gunship AC-130', 'AC-130 Gunship'),
    'vehicle_weapon.modernarms.gunship_gatling': ('25-mm-Gatling', '25 mm Gatling'),
    'vehicle_weapon.modernarms.bofors': ('40-mm-Kanone', '40 mm Cannon'),
    'vehicle_weapon.modernarms.howitzer_105': ('105-mm-Haubitze', '105 mm Howitzer'),
    'item.modernarms.autocannon_40mm': ('40-mm-Kanonenpatrone', '40 mm Cannon Round'),
    'item.modernarms.howitzer_shell_105': ('105-mm-Granate', '105 mm Shell'),
    'hud.modernarms.gunship.left': ('Geschütze nur nach links ◄', 'Guns fire to the left only ◄'),
    'item.modernarms.jet_engine': ('Strahltriebwerk', 'Jet Engine'),
    'item.modernarms.aam_missile': ('Luft-Luft-Rakete', 'Air-to-Air Missile'),
    'item.modernarms.aircraft_bomb': ('Fliegerbombe (500 lb)', 'Aircraft Bomb (500 lb)'),
    'vehicle_weapon.modernarms.gau8': ('GAU-8 30 mm', 'GAU-8 30 mm'),
    'vehicle_weapon.modernarms.jet_gun': ('Bordkanone 25 mm', 'Cannon 25 mm'),
    'vehicle_weapon.modernarms.aam': ('Luft-Luft-Raketen (Infrarot)', 'Air-to-air missiles (heat-seeking)'),
    'vehicle_weapon.modernarms.bomb': ('Bomben', 'Bombs'),
    'subtitles.modernarms.engine_jet': ('Strahltriebwerk dröhnt', 'Jet engine roars'),
    'subtitles.modernarms.gau8': ('GAU-8 feuert', 'GAU-8 fires'),
    'subtitles.modernarms.rws_mg': ('MG-Stellung feuert', 'MG post fires'),
    'subtitles.modernarms.cram': ('Nahbereichsabwehr feuert', 'Close-in defence fires'),
    'subtitles.modernarms.sam_launch': ('Flugabwehrrakete startet', 'Air defence missile launches'),
    'subtitles.modernarms.at_launch': ('Panzerabwehrrakete startet', 'Anti-tank missile launches'),
    'message.modernarms.jet.afterburner.on': ('Nachbrenner an (bei Vollschub)', 'Afterburner on (at full throttle)'),
    'message.modernarms.jet.afterburner.off': ('Nachbrenner aus', 'Afterburner off'),
    'message.modernarms.jet.eject': ('Schleudersitz! Der Fallschirm öffnet sich', 'Ejected! The parachute opens'),
    'message.modernarms.jet.fox2': ('Rakete los – Ziel erfasst', 'Fox two – target locked'),
    'message.modernarms.jet.no_lock': ('Rakete los – ohne Zielerfassung', 'Missile away – no lock'),
    'hud.modernarms.jet.speed': ('%s km/h', '%s km/h'),
    'hud.modernarms.jet.throttle': ('Schub %s %%', 'Throttle %s %%'),
    'hud.modernarms.jet.afterburner': ('NACHBRENNER', 'AFTERBURNER'),
    'hud.modernarms.jet.stall': ('ÜBERZOGEN', 'STALL'),
    'hud.modernarms.jet.pull_up': ('HOCHZIEHEN!', 'PULL UP!'),
    'hud.modernarms.jet.lock': ('ERFASST', 'LOCK'),
    'hud.modernarms.jet.gear': ('Fahrwerk ausgefahren', 'Gear down'),
    'hud.modernarms.jet.takeoff': ('W: Schub geben – ab %s km/h hebt er ab (Leertaste zieht hoch)',
                                   'W: throttle up – it lifts off at %s km/h (space pulls up)'),
    'hud.modernarms.jet.help': ('Maus lenkt (Alt: frei umsehen) · W/S Schub · A/D Kurve · Leertaste/Strg steigen/sinken · Schleichen: Schleudersitz',
                                'Mouse steers (Alt: free look) · W/S throttle · A/D bank · Space/Ctrl climb/dive · sneak: eject'),
    'key.modernarms.free_look': ('Freie Sicht (Jet)', 'Free look (jet)'),
    'hud.modernarms.vehicle.fuel_air': ('Treibstoff %s L', 'Fuel %s L'),
}
DRONE.update(JETS)
CREW = {
    'key.modernarms.crew_order': ('Fahrer: Ziel vorgeben (halten: Platz tauschen)', 'Driver: send to target (hold: swap seats)'),
    'hud.modernarms.crew.driver': ('Fahrer: %s · %s: Ziel anweisen · halten: tauschen', 'Driver: %s · %s: send to target · hold: swap'),
    'hud.modernarms.crew.hand_over': ('%s halten: Steuer an Soldaten abgeben', 'Hold %s: hand the wheel to a soldier'),
    'message.modernarms.vehicle.full': ('Kein Platz mehr frei', 'No seat left'),
    'message.modernarms.crew.aboard': ('Als Schütze zugestiegen – dein Soldat fährt (G: Ziel anweisen)',
                                       'Aboard as gunner – your soldier drives (G: send to target)'),
    'message.modernarms.crew.drive_to': ('Fahrer: Verstanden, fahre hin (%s m)', 'Driver: Roger, moving out (%s m)'),
    'message.modernarms.crew.fly_to': ('Pilot: Verstanden, fliege hin (%s m)', 'Pilot: Roger, on our way (%s m)'),
    'message.modernarms.crew.halt': ('Fahrer: Halte an', 'Driver: Stopping'),
    'message.modernarms.crew.land': ('Pilot: Gehe runter, lande hier', 'Pilot: Setting down here'),
    'message.modernarms.crew.circle': ('Pilot: Kreise über diesem Punkt', 'Pilot: Circling this spot'),
    'message.modernarms.crew.no_driver': ('Kein eigener Soldat am Steuer', 'None of your soldiers is at the wheel'),
    'message.modernarms.crew.you_drive': ('Du fährst selbst – G halten, um das Steuer abzugeben', 'You are driving – hold G to hand over the wheel'),
    'message.modernarms.crew.nobody_to_drive': ('Kein eigener Soldat an Bord, der übernehmen kann', 'None of your soldiers aboard to take over'),
    'message.modernarms.crew.handed_over': ('%s übernimmt das Steuer', '%s takes the wheel'),
    'message.modernarms.crew.took_over': ('Du übernimmst das Steuer von %s', 'You take the wheel from %s'),
}
DRONE.update(CREW)
BASE = {
    'block.modernarms.base_command': ('Gefechtsstand-Funkgerät', 'Command Post Radio'),
    'event.modernarms.base': ('Söldnerstützpunkt – Verteidiger: %s', 'Mercenary base – defenders: %s'),
    'message.modernarms.base.reinforcements': ('Funkspruch abgefangen: Verstärkung trifft am Tor ein!', 'Radio intercept: reinforcements arriving at the gate!'),
    'message.modernarms.base.captured': ('Stützpunkt eingenommen! Die Beute liegt am Funkgerät, die Fahrzeuge gehören dir.',
                                         'Base taken! The spoils are at the radio, the vehicles are yours.'),
    'message.modernarms.base.status': ('Noch %s Verteidiger (Stufe %s)', '%s defenders left (tier %s)'),
    'message.modernarms.base.status_quiet': ('Funkstille.', 'Radio silence.'),
    'message.modernarms.base.status_captured': ('Dieser Stützpunkt ist eingenommen.', 'This base has been taken.'),
    'message.modernarms.vehicle.enemy_crew': ('Feindliche Besatzung an Bord – erst ausschalten!', 'Enemy crew aboard – take them out first!'),
    'message.modernarms.vehicle.captured': ('Erbeutet: %s', 'Captured: %s'),
}
DRONE.update(BASE)
# ------------------------------------------------------------------ flag points
shaped('flag', [' IW', ' IW', 'SSS'], {'I': I, 'W': 'minecraft:blue_wool', 'S': 'minecraft:smooth_stone_slab'}, M('flag'))
write(f'data/{MOD}/loot_table/blocks/flag.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('flag')}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
FLAG = {
    'block.modernarms.flag': ('Flaggenmast', 'Flag Pole'),
    'block.modernarms.flag_pole': ('Flaggenmast', 'Flag Pole'),
    'event.modernarms.flag': ('Flaggenpunkt: %s', 'Flag point: %s'),
    'event.modernarms.flag.neutral': ('neutral', 'neutral'),
    'event.modernarms.flag.held': ('gehalten', 'held'),
    'event.modernarms.flag.enemy': ('in Feindeshand', 'held by the enemy'),
    'event.modernarms.flag.rising': ('wird eingenommen', 'being taken'),
    'event.modernarms.flag.falling': ('geht verloren', 'being lost'),
    'event.modernarms.flag.contested': ('umkämpft', 'contested'),
    'message.modernarms.flag.taken': ('Flagge gehisst! Rechtsklick auf den Mast: hier wieder einsteigen.',
                                      'Flag raised! Right-click the pole to respawn here.'),
    'message.modernarms.flag.falling': ('Der Feind holt deine Flagge ein!', 'The enemy is hauling down your flag!'),
    'message.modernarms.flag.lost': ('Flaggenpunkt verloren!', 'Flag point lost!'),
    'message.modernarms.flag.attack': ('Gegenangriff! Söldner rücken auf deinen Flaggenpunkt vor.',
                                       'Counter-attack! Mercenaries are advancing on your flag point.'),
    'message.modernarms.flag.respawn': ('Wiedereinstieg am Flaggenpunkt gesetzt', 'Respawn point set at the flag'),
}
DRONE.update(FLAG)
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in DRONE.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ------------------------------------------------------------------ reloading: brass and the press
shaped('reloading_press', ['ILI', ' P ', 'SSS'], {'I': I, 'L': 'minecraft:lever', 'P': 'minecraft:piston',
                                                 'S': 'minecraft:smooth_stone_slab'}, M('reloading_press'))
write(f'data/{MOD}/loot_table/blocks/reloading_press.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('reloading_press')}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
RELOAD = {
    'block.modernarms.reloading_press': ('Wiederladepresse', 'Reloading Press'),
    'message.modernarms.press.hint': ('Leere Hülsen in die Hand nehmen und auf die Presse klicken',
                                      'Hold empty cases and click the press'),
    'message.modernarms.press.missing': ('Es fehlt etwas: gebraucht werden %s× Schwarzpulver und %s× Eisennugget',
                                         'Missing materials: needs %s× gunpowder and %s× iron nugget'),
    'message.modernarms.press.done': ('%s Patronen %s gepresst', '%s rounds of %s pressed'),
}
for a, n in ammo_names.items():
    cid = 'casing_' + a[len('ammo_'):]
    if a == 'ammo_12g':
        RELOAD[f'item.{MOD}.{cid}'] = ('Leere Schrothülsen 12 Gauge', 'Empty 12 Gauge Hulls')
    else:
        RELOAD[f'item.{MOD}.{cid}'] = (f'Leere Hülsen {n}', f'Empty {ammo_names_en[a]} Cases')
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in RELOAD.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- military map
shapeless('military_map', ['minecraft:map', 'minecraft:compass', 'minecraft:leather', 'minecraft:black_dye'], M('military_map'))
MAP = {
    'item.modernarms.military_map': ('Militärkarte', 'Military Map'),
    'tooltip.modernarms.military_map': ('Rechtsklick oder M: Lagekarte. Zeigt Gelände, wo du (oder deine Drohne) warst, eigene Truppen, '
                                        'markierte Feinde, Flaggen und Stützpunkte. Rechtsklick auf der Karte setzt ein Ziel',
                                        'Right-click or M: situation map. Shows the land wherever you (or your drone) have been, your troops, '
                                        'marked enemies, flags and bases. Right-click on the map sets a target'),
    'key.modernarms.map': ('Militärkarte öffnen', 'Open military map'),
    'screen.modernarms.military_map': ('Militärkarte', 'Military Map'),
    'screen.modernarms.military_map.cursor': ('X %s  Z %s   ·   %s m   ·   Peilung %s°', 'X %s  Z %s   ·   %s m   ·   bearing %s°'),
    'screen.modernarms.military_map.you': ('Deine Position: X %s  Z %s', 'Your position: X %s  Z %s'),
    'screen.modernarms.military_map.help': ('Ziehen: verschieben · Mausrad: Zoom · Rechtsklick: Ziel setzen/löschen · Leertaste: zu dir',
                                            'Drag: pan · Wheel: zoom · Right-click: set/clear target · Space: back to you'),
    'screen.modernarms.military_map.at': ('X %s  Z %s · %s m', 'X %s  Z %s · %s m'),
    'map.modernarms.soldier': ('Eigener Soldat', 'Your soldier'),
    'map.modernarms.vehicle': ('Eigenes Fahrzeug', 'Your vehicle'),
    'map.modernarms.teammate': ('Teamkamerad', 'Team mate'),
    'map.modernarms.drone': ('Deine Drohne', 'Your drone'),
    'map.modernarms.enemy': ('Markierter Feind', 'Marked enemy'),
    'map.modernarms.enemy_vehicle': ('Feindfahrzeug', 'Enemy vehicle'),
    'map.modernarms.flag_neutral': ('Flaggenpunkt (neutral)', 'Flag point (neutral)'),
    'map.modernarms.flag_players': ('Flaggenpunkt (eigener)', 'Flag point (yours)'),
    'map.modernarms.flag_mercenaries': ('Flaggenpunkt (Söldner)', 'Flag point (mercenaries)'),
    'map.modernarms.base': ('Söldnerstützpunkt', 'Mercenary base'),
    'map.modernarms.base_taken': ('Eingenommener Stützpunkt', 'Captured base'),
    'map.modernarms.target': ('Ziel', 'Target'),
    'hud.modernarms.map.target': ('Ziel %s m · %s°', 'Target %s m · %s°'),
    'message.modernarms.map.none': ('Keine Militärkarte dabei', 'No military map on you'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in MAP.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- long-range missile truck
shaped('missile_truck', ['DXD', 'WEW', 'WZW'], {'D': 'minecraft:dispenser', 'X': X, 'E': M('engine'), 'W': M('wheel'), 'Z': ZA}, M('missile_truck'))
shaped('tactical_missile', ['ITI', 'TRT', 'CGC'], {'I': I, 'T': 'minecraft:tnt', 'R': 'minecraft:redstone', 'C': C, 'G': G},
       M('tactical_missile'), 2, group='ammo')
MISSILE = {
    'item.modernarms.missile_truck': ('Schwerer Raketenwerfer (8x8)', 'Heavy Missile Launcher (8x8)'),
    'entity.modernarms.missile_truck': ('Schwerer Raketenwerfer (8x8)', 'Heavy Missile Launcher (8x8)'),
    'item.modernarms.tactical_missile': ('Taktische Rakete', 'Tactical Missile'),
    'vehicle_weapon.modernarms.tactical_missile': ('Taktische Raketen', 'Tactical Missiles'),
    'hud.modernarms.missile.no_target': ('Kein Ziel - auf der Militärkarte (M) ein Ziel setzen', 'No target - set one on the military map (M)'),
    'hud.modernarms.missile.too_close': ('Zu nah: %s m (min. %s m)', 'Too close: %s m (min %s m)'),
    'hud.modernarms.missile.target': ('Ziel %s m · Streukreis ±%s m · Flugzeit %s s', 'Target %s m · scatter ±%s m · flight time %s s'),
    'hud.modernarms.missile.stop': ('Anhalten, um den Startbehälter aufzurichten', 'Stop to raise the launch container'),
    'hud.modernarms.missile.raising': ('Startbehälter richtet sich auf: %s %%', 'Raising launch container: %s %%'),
    'hud.modernarms.missile.ready': ('Startbereit - Feuer frei', 'Ready to launch - fire'),
    'message.modernarms.missile.no_target': ('Kein gültiges Ziel für die Rakete', 'No valid target for the missile'),
    'message.modernarms.missile.not_raised': ('Startbehälter ist nicht aufgerichtet - anhalten und warten', 'Launch container not raised - stop and wait'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in MISSILE.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- AH-6 Little Bird
shaped('little_bird', ['BBB', 'GEG', 'I I'], {'B': M('rotor_blade'), 'G': 'minecraft:glass_pane', 'E': M('engine'), 'I': X}, M('little_bird'))
LITTLE = {
    'item.modernarms.little_bird': ('Leichter Hubschrauber AH-6', 'AH-6 Light Helicopter'),
    'entity.modernarms.little_bird': ('Leichter Hubschrauber AH-6', 'AH-6 Light Helicopter'),
    'vehicle_weapon.modernarms.minigun': ('Miniguns 7,62 mm', '7.62 mm Miniguns'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in LITTLE.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- FPV reconnaissance drone
shaped('fpv_drone', ['N N', 'GCR', 'N N'], {'N': N, 'G': 'minecraft:glass_pane', 'C': 'minecraft:comparator',
                                           'R': 'minecraft:redstone_block'}, M('fpv_drone'))
shaped('fpv_controller', ['N N', 'IGI', 'RCR'], {'N': N, 'I': I, 'G': 'minecraft:glass_pane', 'R': 'minecraft:redstone',
                                                'C': 'minecraft:comparator'}, M('fpv_controller'))
FPV = {
    'item.modernarms.fpv_drone': ('FPV-Aufklärungsdrohne', 'FPV Recon Drone'),
    'subtitles.modernarms.fpv_buzz': ('Drohne surrt', 'Drone buzzes'),
    'entity.modernarms.fpv_drone': ('FPV-Aufklärungsdrohne', 'FPV Recon Drone'),
    'item.modernarms.fpv_controller': ('FPV-Fernsteuerung', 'FPV Controller'),
    'tooltip.modernarms.fpv_controller': ('Rechtsklick: deine FPV-Drohne fliegen (eine neue in bis zu 16 Blöcken wird gekoppelt). '
                                          'Reichweite 450 Blöcke', 'Right-click: fly your FPV drone (a new one within 16 blocks is paired). '
                                          'Range 450 blocks'),
    'vehicle_weapon.modernarms.marker': ('Zielmarkierer', 'Target marker'),
    'vehicle_weapon.modernarms.scan': ('Gebiet aufklären', 'Area scan'),
    'hud.modernarms.fpv.battery': ('AKKU %s %%', 'BATTERY %s %%'),
    'hud.modernarms.fpv.empty': ('AKKU LEER', 'BATTERY EMPTY'),
    'hud.modernarms.fpv.low': ('AKKU SCHWACH', 'BATTERY LOW'),
    'hud.modernarms.fpv.takeoff': ('Leertaste: abheben', 'Space: take off'),
    'hud.modernarms.fpv.help': ('Maus Richtung · W/S vor/zurück · A/D seitwärts · Leertaste/Strg Höhe · Linksklick markieren/scannen · '
                                'V Modus · J Wärmebild · Rechtsklick Zoom · Schleichen beenden',
                                'Mouse heading · W/S fwd/back · A/D sideways · Space/Ctrl altitude · left click mark/scan · '
                                'V mode · J thermal · right click zoom · sneak to exit'),
    'message.modernarms.drone.controller': ('Fernsteuerung weggesteckt – Verbindung getrennt, die Drohne landet',
                                            'Controller put away – link cut, the drone lands'),
    'message.modernarms.drone.fpv_range': ('Außer Funkreichweite – die Drohne landet, wo sie ist',
                                           'Out of radio range – the drone lands where it is'),
    'message.modernarms.fpv.none': ('Keine FPV-Drohne in %s Blöcken – stell eine in deine Nähe', 'No FPV drone within %s blocks – put one down near you'),
    'message.modernarms.fpv.dismount': ('Erst absteigen', 'Get off first'),
    'message.modernarms.fpv.empty': ('Akku leer – mit Redstone aufladen', 'Battery flat – charge it with redstone'),
    'message.modernarms.fpv.battery': ('Die Drohne fliegt mit Akku: mit Redstone aufladen', 'The drone runs on a battery: charge it with redstone'),
    'message.modernarms.fpv.charged': ('Akku ist voll', 'Battery is full'),
    'message.modernarms.fpv.charging': ('Akku geladen: %s %%', 'Battery charged: %s %%'),
    'message.modernarms.fpv.map_target': ('Kartenziel gesetzt: X %s  Z %s', 'Map target set: X %s  Z %s'),
    'message.modernarms.fpv.scan_nothing': ('Kein Boden im Blick', 'No ground in view'),
    'message.modernarms.fpv.scan': ('Aufklärung (%5$s m): %1$s Söldner, %2$s Fahrzeuge, %3$s Stellungen, %4$s Monster – 30 s markiert',
                                    'Recon (%5$s m): %1$s mercenaries, %2$s vehicles, %3$s emplacements, %4$s monsters – marked for 30 s'),
    'message.modernarms.fpv.scan_base': ('Söldnerstützpunkt %s m vom Punkt: %s', 'Mercenary base %s m from the point: %s'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in FPV.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- V-22 Osprey tilt-rotor
shaped('v22', ['BEB', 'GXG', 'IEI'], {'B': M('rotor_blade'), 'E': M('engine'), 'G': 'minecraft:glass_pane', 'X': X, 'I': I}, M('v22'))
OSPREY = {
    'item.modernarms.v22': ('Kipprotor-Flugzeug V-22 Osprey', 'V-22 Osprey Tilt-Rotor'),
    'entity.modernarms.v22': ('Kipprotor-Flugzeug V-22 Osprey', 'V-22 Osprey Tilt-Rotor'),
    'message.modernarms.tilt.too_low': ('Erst auf %s m Höhe steigen – sonst schlagen die Rotoren auf', 'Climb to %s m first – or the rotors hit the ground'),
    'message.modernarms.tilt.plane': ('Gondeln schwenken nach vorn – Flugzeugmodus', 'Nacelles swinging forward – aeroplane mode'),
    'message.modernarms.tilt.heli': ('Gondeln schwenken hoch – Hubschraubermodus', 'Nacelles swinging up – helicopter mode'),
    'message.modernarms.tilt.strike': ('Rotoren am Boden! Schwerer Schaden', 'Rotors struck the ground! Heavy damage'),
    'hud.modernarms.tilt.mode_heli': ('HUBSCHRAUBER', 'HELICOPTER'),
    'hud.modernarms.tilt.mode_moving': ('GONDELN %s°', 'NACELLES %s°'),
    'hud.modernarms.tilt.mode_plane': ('FLUGZEUG · Schub %s %%', 'AEROPLANE · throttle %s %%'),
    'hud.modernarms.tilt.plane_help': ('W/S Schub · A/D Kurve · Leertaste/Strg steigen/sinken · H Gondeln hoch',
                                       'W/S throttle · A/D turn · Space/Ctrl climb/dive · H nacelles up'),
    'hud.modernarms.tilt.heli_help': ('H: Gondeln nach vorn (Flugzeugmodus)', 'H: nacelles forward (aeroplane mode)'),
    'hud.modernarms.tilt.stall': ('STRÖMUNGSABRISS – Schub geben', 'STALL – more throttle'),
    'hud.modernarms.tilt.low': ('ROTOREN – ZU NIEDRIG!', 'ROTORS – TOO LOW!'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in OSPREY.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- UH-60 transport helicopter
shaped('transport_helicopter', ['BBB', 'EXE', 'GIG'], {'B': M('rotor_blade'), 'E': M('engine'), 'X': X, 'G': 'minecraft:glass_pane', 'I': I},
       M('transport_helicopter'))
TRANSPORT = {
    'item.modernarms.transport_helicopter': ('Transporthubschrauber UH-60', 'UH-60 Transport Helicopter'),
    'entity.modernarms.transport_helicopter': ('Transporthubschrauber UH-60', 'UH-60 Transport Helicopter'),
    'vehicle_weapon.modernarms.door_gun': ('Tür-MGs 7,62 mm', '7.62 mm Door Guns'),
    'message.modernarms.vehicle.dismount.doors': ('%s durch die Seitentüren abgesessen', '%s dismounted through the side doors'),
    'message.modernarms.vehicle.dismount.jump': ('%1$s abgesprungen – Fallschirme auf! (%2$s ohne Fallschirm bleiben an Bord)',
                                                 '%1$s jumped – chutes open! (%2$s without a parachute stay aboard)'),
    'message.modernarms.vehicle.dismount.rope': ('%s seilen sich ab', '%s fast-roping down'),
    'message.modernarms.vehicle.rope_too_fast': ('Zu schnell zum Abseilen – erst in den Schwebeflug',
                                                 'Too fast to fast-rope – come to a hover first'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in TRANSPORT.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- settings screen (Mods -> Modern Arms -> Config)
C = f'{MOD}.configuration'
CONFIG_LANG = {
    f'{C}.title': ('Modern Arms – Einstellungen', 'Modern Arms – Settings'),
    f'{C}.section.modernarms.common.toml': ('Spiel-Einstellungen', 'Game settings'),
    f'{C}.section.modernarms.common.toml.title': ('Modern Arms – Spiel', 'Modern Arms – Game'),
    f'{C}.section.modernarms.client.toml': ('Anzeige', 'Display'),
    f'{C}.section.modernarms.client.toml.title': ('Modern Arms – Anzeige', 'Modern Arms – Display'),
}
# key: (German label, English label, German explanation); the English explanation is the comment in the file
for key, de, en, tip in [
    ('damageMultiplier', 'Schadensfaktor', 'Damage multiplier', 'Faktor für den Schaden aller Kugeln (1,0 = normal).'),
    ('headshots', 'Kopftreffer', 'Headshots', 'Treffer am Kopf richten mehr Schaden an.'),
    ('bulletsBreakGlass', 'Kugeln zerbrechen Glas', 'Bullets break glass', 'Kugeln zerschlagen Glasblöcke und -scheiben.'),
    ('creativeInfiniteAmmo', 'Kreativ: unendlich Munition', 'Creative: infinite ammo', 'Im Kreativmodus ohne Munition nachladen.'),
    ('infiniteAmmo', 'Unendlich Munition', 'Infinite ammo',
     'Niemand braucht Munition: Waffen laden nach, Fahrzeugwaffen, Nebel und Täuschkörper feuern ohne Verbrauch – '
     'auch im Überlebensmodus. Nachladen muss man trotzdem.'),
    ('vehicleFuel', 'Spritverbrauch', 'Fuel consumption', 'Fahrzeuge verbrauchen Sprit und müssen betankt werden. Aus: alle Tanks bleiben voll.'),
    ('terrainDamage', 'Geländeschaden', 'Terrain damage',
     'Was Geschosse und Explosionen mit Blöcken machen: OFF = nichts, LIGHT = nur Glas, Laub und Pflanzen, '
     'FULL = Krater und Löcher je nach Geschoss. Truhen und Blöcke mit Inhalt bleiben immer heil.'),
    ('mercenaryDamageMultiplier', 'Schaden der Gegner', 'Enemy damage', 'Schadensfaktor für die Waffen der Söldner und der Großmächte – auch ihrer Fahrzeuge und Geschütze (Standard 0,6).'),
    ('mercenarySpawns', 'Söldner spawnen', 'Mercenaries spawn', 'Bewaffnete Söldner tauchen in der Oberwelt auf.'),
    ('gunshotNoise', 'Schüsse locken Monster an', 'Gunshots attract mobs',
     'Schüsse und Explosionen locken feindliche Mobs an (Schalldämpfer verringern die Reichweite stark).'),
    ('noiseRangeMultiplier', 'Hörweite von Schüssen', 'Gunshot hearing range',
     'Faktor, wie weit Mobs Schüsse hören (Pistole 32, Gewehr 48, Scharfschützengewehr 64, .50 BMG 80 Blöcke).'),
    ('bleeding', 'Blutungen', 'Bleeding', 'Spieler können durch Kugeln und Splitter bluten (Verband oder Verbandskasten hilft).'),
    ('mercenaryRaids', 'Söldner-Überfälle', 'Mercenary raids', 'Söldnertrupps überfallen ab und zu das Dorf, in dem du dich aufhältst.'),
    ('raidChance', 'Überfall-Wahrscheinlichkeit', 'Raid chance',
     'Chance je 30 Sekunden im Dorf, dass ein Überfall beginnt (höchstens einer alle 3 Tage).'),
    ('baseAttacks', 'Angriffe auf die Basis', 'Attacks on the base',
     'Söldner greifen ab und zu deinen Stützpunkt an – nur, während du dort bist.'),
    ('baseAttackDays', 'Tage zwischen Angriffen', 'Days between attacks',
     'Durchschnittliche Spieltage zwischen zwei Angriffen auf die Basis (der erste frühestens einen Tag nach der Gründung).'),
    ('baseAttackStrength', 'Stärke der Angriffe', 'Strength of the attacks',
     'LIGHT = wenige Söldner, Fahrzeuge erst bei großer Basis; NORMAL; HEAVY = mehr Söldner, früher Fahrzeuge; EXTREME = viel von beidem. Sie wachsen weiter mit der Basis.'),
    ('noMonstersInBase', 'Keine Monster in der Basis', 'No monsters in the base',
     'Auf dem Gelände des Stützpunkts (mit einem Streifen rundherum) erscheinen keine Monster von selbst.'),
    ('baseDiesel', 'Basis braucht Diesel', 'Base needs diesel',
     'Die Generatoren verbrauchen nachts Diesel aus dem Tanklager, die Tankstellen füllen Fahrzeuge daraus. Nachschub: Raffinerie und Kanister. Aus = alles ohne Diesel.'),
    ('baseAmmo', 'Basis zählt Munition', 'Base counts ammunition',
     'Das Munitionslager hat einen Vorrat: Aufmunitionieren nimmt daraus, die Munitionsfabrik macht Nachschub. Aus = Aufmunitionieren kostenlos.'),
    ('baseRepair', 'Pioniere reparieren die Basis', 'Engineers mend the base',
     'Pioniere im Stützpunkt bauen wieder auf, was Explosionen und Beschuss zerstört haben – mit Material aus dem Depot.'),
    ('defenseMonsters', 'Verteidigung schießt auf Monster', 'Defences shoot monsters',
     'Die festen Stellungen der Basis bekämpfen auch ohne Alarm Monster, die der Basis zu nahe kommen (bis 24 Blöcke vor dem Gelände). Benannte Monster bleiben verschont.'),
    ('outposts', 'Außenposten', 'Outposts', 'Wie viele Außenposten (mit dem Außenposten-Planer, abseits der Basis) es geben darf; 0 = keine.'),
    ('outpostSupply', 'Nachschub der Außenposten', 'Outpost supply runs', 'Außenposten schicken alle 5 Minuten Diesel und Munition zur Basis.'),
    ('difficultyPreset', 'Schwierigkeit (Voreinstellung)', 'Difficulty preset',
     'RELAXED (entspannt), NORMAL oder HARD (hart) setzt Söldnerschaden, Dorfüberfälle, Angriffe auf die Basis, neue Lager, Versorgungsabwürfe, Soldaten, Baukosten und Auftragslohn auf passende Werte. CUSTOM lässt alles, wie du es einstellst.'),
    ('radioCalls', 'Funksprüche', 'Radio calls', 'Meldungen von Basis, Außenposten und Aufträgen kommen als Funkspruch mit kurzem Funkton.'),
    ('newCamps', 'Neue Söldnerlager', 'New mercenary camps', 'Söldner errichten langsam neue Lager draußen im Land, abseits von Basis und Außenposten (sie greifen von dort nicht an).'),
    ('newCampDays', 'Tage zwischen neuen Lagern', 'Days between new camps', 'Wie viele Spieltage im Schnitt zwischen zwei neuen Söldnerlagern liegen.'),
    ('recon', 'Aufklärung', 'Reconnaissance',
     'Die Basis klärt 500 Blöcke rund um sich auf, jeder Außenposten 250: das Gelände kommt auf die Karte, Feindstellungen darin werden entdeckt.'),
    ('outpostDefense', 'Verteidigung der Außenposten', 'Outpost defence', 'Außenposten haben zwei MG-Stellungen und zwei eigene Wachen.'),
    ('mapDiscovery', 'Feindstellungen entdecken', 'Discover enemy sites',
     'Lager, Checkpoints, Bunker und Stützpunkte kommen erst auf die Karte, wenn jemand (oder seine Drohne) in die Nähe kam.'),
    ('supplyDrops', 'Versorgungsabwürfe', 'Supply drops', 'Alle paar Tage wird eine Versorgungskiste in deiner Nähe abgeworfen.'),
    ('supplyDropDays', 'Tage zwischen Abwürfen', 'Days between drops', 'Durchschnittliche Spieltage zwischen zwei Abwürfen.'),
    ('soldierLimit', 'Soldaten pro Spieler', 'Soldiers per player', 'Wie viele angeworbene Soldaten du gleichzeitig befehligen kannst.'),
    ('soldierDamageMultiplier', 'Soldaten-Schaden', 'Soldier damage', 'Schadensfaktor für Waffen deiner Soldaten (Standard 1,0).'),
    ('woundedSoldiers', 'Verwundete Soldaten', 'Wounded soldiers',
     'Schwer getroffene Soldaten gehen verwundet zu Boden, bis ein Kamerad sie aus der Schusslinie zieht und verbindet.'),
    ('flanking', 'Flankieren', 'Flanking', 'Soldaten und Söldner gehen seitlich um Gegner herum, die sich hinter Deckung halten.'),
    ('villageAllies', 'Verbündete Dörfer', 'Allied villages',
     'Ein Dorf, dessen Überfall abgewehrt wurde, wird Verbündeter: Miliz, günstigere Preise, Meldungen über Söldner, sein Wissen auf der Karte.'),
    ('commanders', 'Söldner-Kommandeure', 'Mercenary commanders',
     'Ab und zu zieht ein Söldner-Kommandeur mit Leibwache durchs Land – ein lohnendes Ziel, nur ungefähr auf der Karte.'),
    ('commanderDays', 'Tage zwischen Kommandeuren', 'Days between commanders', 'Wie viele Spieltage im Schnitt zwischen zwei Kommandeuren liegen.'),
    ('guide', 'Einsteiger-Leitfaden', "Beginner's guide", 'Zehn kurze Ziele mit kleinen Belohnungen, oben links eingeblendet (im Dienstbuch ausblendbar).'),
    ('weather', 'Wetter und Nacht', 'Weather and night',
     'Sandstürme (Regen über Wüste und Tafelberge) treiben Drohnen ab und beschädigen sie; nachts zünden Söldnerlager Lagerfeuer an und die Wachen gehen weitere Runden.'),
    ('atmosphere', 'Wetter-Darstellung', 'Weather effects',
     'Morgennebel, Sandsturm-Dunst mit Staub und Wind, Taschenlampen der Söldner bei Nacht.'),
    ('baseLife', 'Leben in der Basis', 'Life in the base',
     'Soldaten, die in der Basis stehen, haben einen Tagesablauf: Wecken, Antreten, Dienst am Schießstand und im Fahrzeugpark, Essen, Schlafen, Wachwechsel – mit Durchsagen.'),
    ('baseRadio', 'Lautsprecher-Musik', 'Loudspeaker music', 'Die Lautsprecher an den Lichtmasten spielen Musik (Rechtsklick schaltet einen Lautsprecher an und aus).'),
    ('caches', 'Versteckte Waffenlager', 'Hidden weapons caches', 'Söldner haben manchmal einen Zettel dabei, der zu einer vergrabenen Kiste führt.'),
    ('worldEvents', 'Ereignisse unterwegs', 'Events out in the land', 'Flugzeugabsturz, verlassener Jeep, Notsignal – mit Funkspruch und Kartenmarke.'),
    ('worldEventMinutes', 'Minuten zwischen Ereignissen', 'Minutes between events', 'Wie viele Spielminuten im Schnitt zwischen zwei Ereignissen liegen.'),
    ('wrecks', 'Wracks am Meeresgrund', 'Wrecks on the sea bed', 'Hubschrauber, Patrouillenboote und Container mit Beute – zum Tauchen.'),
    ('wildlife', 'Tiere und Vögel', 'Animals and birds', 'Tiere fliehen vor Schüssen, Vögel fliegen aus den Bäumen auf.'),
    ('tracks', 'Spuren', 'Tracks', 'Fußabdrücke und Reifenspuren auf weichem Boden (Sand, Schnee, Schlamm, Erde).'),
    ('acoustics', 'Akustik', 'Acoustics', 'Echo von Schüssen und Explosionen an Hügeln und Gebäuden, Hall in Hallen und Bunkern, dumpfe Schüsse hinter Wänden.'),
    ('nations', 'Nationen', 'Nations', 'Die drei Großmächte (Westallianz, Ostblock, Volksrepublik): große Basen, die wachsen, eigene Fahrzeuge, Diplomatie, Handel, Kriege untereinander und mit dir, Hauptquartiere als Endgegner.'),
    ('nationDistance', 'Entfernung der Nationen', 'Distance of the nations', 'Wie weit die Basen der Nationen vom Weltspawn entfernt stehen (Blöcke).'),
    ('nationGrowthDays', 'Tage pro Ausbaustufe', 'Days per building stage', 'Tage zwischen zwei Ausbaustufen einer Nationenbasis (acht Stufen).'),
    ('nationAttacks', 'Angriffe im Krieg', 'Attacks in a war', 'Eine Nation im Krieg mit dir schickt ab und zu einen kleinen Trupp gegen deine Basis oder dich (zerstört keine Blöcke).'),
    ('nationAttackDays', 'Tage zwischen Angriffen', 'Days between attacks', 'Mindestens so viele Tage liegen zwischen zwei Angriffen derselben Nation.'),
    ('nationAttackSize', 'Stärke eines Angriffs', 'Size of an attack', 'So viele Soldaten hat ein Trupp (dazu manchmal ein Geländewagen).'),
    ('nationRecoveryDays', 'Tage bis zum Wiederaufbau', 'Days until rebuilt', 'So lange bleibt eine Nationenbasis leer, nachdem du ihren Kommandoposten eingenommen hast.'),
    ('nationAllyHelp', 'Hilfe von Verbündeten', 'Help from allies', 'Greift dich eine Nation an, schicken deine Verbündeten einen Trupp zur Hilfe.'),
    ('nationBattles', 'Gefechte der Mächte', 'Battles of the powers', 'Verfeindete Mächte greifen einander an, wenn ein Spieler in der Nähe ist – von weiter weg hört man es.'),
    ('dealer', 'Waffenhändler', 'Arms dealer', 'Ein fahrender Waffenhändler kommt ab und zu ans Haupttor der Basis – mit Ware, die man nicht bauen kann.'),
    ('dealerDays', 'Tage zwischen Besuchen', 'Days between visits', 'Ungefähr so viele Tage liegen zwischen zwei Besuchen des Waffenhändlers.'),
    ('buildCostMultiplier', 'Baukosten', 'Building costs',
     'Faktor für die Kosten der Gebäude im Stützpunkt, der Außenposten und der Fahrzeugwerkstatt (0 = kostenlos, Standard 1,0).'),
    ('fuelUseMultiplier', 'Spritverbrauch (Faktor)', 'Fuel use', 'Faktor, wie viel Sprit Fahrzeuge verbrauchen (0 = keiner, Standard 1,0).'),
    ('missionRewardMultiplier', 'Lohn für Aufträge', 'Mission pay', 'Faktor für die Smaragde, die Aufträge einbringen (Standard 1,0).'),
    ('tradePriceMultiplier', 'Handelspreise', 'Trade prices', 'Faktor für die Preise des Waffenhändlers und der Quartiermeister der Nationen (Standard 1,0).'),
    ('armsMode', 'Arme in der Ego-Ansicht', 'First person arms',
     'ALWAYS = beide Arme halten immer die Waffe, HIDE_WHEN_AIMING = beim Zielen nur die Waffe (im Spiel mit K umschalten).'),
]:
    CONFIG_LANG[f'{C}.{key}'] = (de, en)
    CONFIG_LANG[f'{C}.{key}.tooltip'] = (tip, None)
for key, de, en in [
    ('baseAttackStrength.light', 'Leicht', 'Light'), ('baseAttackStrength.normal', 'Normal', 'Normal'),
    ('baseAttackStrength.heavy', 'Stark', 'Heavy'), ('baseAttackStrength.extreme', 'Extrem', 'Extreme'),
    ('terrainDamage.off', 'Aus', 'Off'), ('terrainDamage.light', 'Leicht', 'Light'), ('terrainDamage.full', 'Voll', 'Full'),
    ('armsMode.always', 'Immer', 'Always'), ('armsMode.hide_when_aiming', 'Beim Zielen ausblenden', 'Hide when aiming'),
]:
    CONFIG_LANG[f'{C}.{key}'] = (de, en)
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in CONFIG_LANG.items():
        if code == 'de_de':
            L[k] = de
        elif en is not None:
            L[k] = en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- difficulty and settings menu (pause menu, mods list)
SETTINGS_LANG = {
    'screen.modernarms.settings': ('Schwierigkeit & Spielregeln', 'Difficulty & game rules'),
    'screen.modernarms.settings.open': ('Modern Arms: Schwierigkeit', 'Modern Arms: Difficulty'),
    'screen.modernarms.settings.open.tip': ('Schaden, Gegner, Basis, Ressourcen, Nationen und Welt einstellen',
                                            'Set damage, enemies, base, resources, nations and the world'),
    'screen.modernarms.settings.difficulty': ('Schwierigkeit:', 'Difficulty:'),
    'screen.modernarms.settings.preset.relaxed': ('Entspannt', 'Relaxed'),
    'screen.modernarms.settings.preset.normal': ('Normal', 'Normal'),
    'screen.modernarms.settings.preset.hard': ('Schwer', 'Hard'),
    'screen.modernarms.settings.preset.custom': ('Eigene', 'Own'),
    'screen.modernarms.settings.preset.relaxed.tip': (
        'Gegner treffen schwächer (×0,4), seltener Angriffe und Überfälle, mehr Soldaten, mehr Abwürfe, keine Blutungen, '
        'Bauen 25 % billiger, Aufträge zahlen 25 % mehr.',
        'Enemies hit softer (×0.4), fewer attacks and raids, more soldiers, more airdrops, no bleeding, '
        'building 25 % cheaper, missions pay 25 % more.'),
    'screen.modernarms.settings.preset.normal.tip': ('Die Standardwerte der Mod.', "The mod's default values."),
    'screen.modernarms.settings.preset.hard.tip': (
        'Gegner treffen härter (×0,9), häufiger und stärkere Angriffe, weniger Soldaten, seltener Abwürfe, '
        'Bauen 25 % teurer, Aufträge zahlen 20 % weniger.',
        'Enemies hit harder (×0.9), more frequent and heavier attacks, fewer soldiers, rarer airdrops, '
        'building 25 % dearer, missions pay 20 % less.'),
    'screen.modernarms.settings.preset.custom.tip': ('Alle Werte so, wie du sie unten einstellst.', 'Every value as you set it below.'),
    'screen.modernarms.settings.tab.combat': ('Kampf', 'Combat'),
    'screen.modernarms.settings.tab.enemies': ('Gegner', 'Enemies'),
    'screen.modernarms.settings.tab.base': ('Basis', 'Base'),
    'screen.modernarms.settings.tab.resources': ('Ressourcen', 'Resources'),
    'screen.modernarms.settings.tab.nations': ('Nationen', 'Nations'),
    'screen.modernarms.settings.tab.world': ('Welt', 'World'),
    'screen.modernarms.settings.defaults': ('Seite: Standard', 'Page: defaults'),
    'screen.modernarms.settings.defaults.tip': ('Setzt alle Werte dieser Seite auf den Standard zurück.', 'Puts every value on this page back to its default.'),
    'screen.modernarms.settings.more': ('Anzeige …', 'Display …'),
    'screen.modernarms.settings.more.tip': ('Alle Einstellungen der Mod als Liste, auch die der Anzeige (Arme, Wetter, Akustik).',
                                            "All the mod's settings as a list, including display (arms, weather, acoustics)."),
    'screen.modernarms.settings.save': ('Speichern', 'Save'),
    'screen.modernarms.settings.reset_one': ('Standard: %s', 'Default: %s'),
    'screen.modernarms.settings.from_preset': ('Wird von der Schwierigkeit gesetzt.', 'Set by the difficulty.'),
    'screen.modernarms.settings.loading': ('Einstellungen werden vom Server geholt …', 'Fetching the settings from the server …'),
    'screen.modernarms.settings.read_only': ('Nur Operatoren können die Einstellungen ändern.', 'Only operators can change the settings.'),
    'screen.modernarms.settings.hint_preset': ('Gold: setzt die Schwierigkeit – änderst du es, wird sie „Eigene“.',
                                               'Gold: set by the difficulty – change it and the difficulty becomes "Own".'),
    'screen.modernarms.settings.hint_custom': ('Eigene Schwierigkeit: alle Werte so, wie du sie einstellst.',
                                               'Own difficulty: every value as you set it.'),
    'screen.modernarms.settings.days': ('%s Tage', '%s days'),
    'screen.modernarms.settings.minutes': ('%s Min.', '%s min'),
    'screen.modernarms.settings.blocks': ('%s Blöcke', '%s blocks'),
    'screen.modernarms.settings.men': ('%s Mann', '%s men'),
    'message.modernarms.settings.saved': ('Einstellungen gespeichert (%s geändert).', 'Settings saved (%s changed).'),
    'message.modernarms.settings.no_permission': ('Nur Operatoren können die Einstellungen ändern.', 'Only operators can change the settings.'),
    'key.modernarms.settings': ('Schwierigkeit & Spielregeln', 'Difficulty & game rules'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in SETTINGS_LANG.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- soldier AI: wounded, rescue, flanking
SOLDIER_AI = {
    'message.modernarms.soldier.wounded': ('%s ist verwundet!', '%s is down!'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in SOLDIER_AI.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- soldier roles: anti-tank, engineer, radio operator
sounds['radio_call'] = {'subtitle': f'subtitles.{MOD}.radio_call', 'sounds': [{'name': f'{MOD}:soldier/radio_call', 'attenuation_distance': 24}]}
sounds['radio_short'] = {'subtitle': f'subtitles.{MOD}.radio_call', 'sounds': [{'name': f'{MOD}:soldier/radio_short', 'attenuation_distance': 16}]}
sounds['radio_alert'] = {'subtitle': f'subtitles.{MOD}.radio_alert', 'sounds': [{'name': f'{MOD}:soldier/radio_alert', 'attenuation_distance': 16}]}
# the base radio (gen_base_radio.py): the chime of an announcement, the music of the loudspeakers, birds flying up
sounds['pa_chime'] = {'subtitle': f'subtitles.{MOD}.pa_chime', 'sounds': [{'name': f'{MOD}:fob/pa_chime', 'attenuation_distance': 64}]}
for i in (1, 2, 3):
    sounds[f'base_music_{i}'] = {'subtitle': f'subtitles.{MOD}.base_music',
                                 'sounds': [{'name': f'{MOD}:fob/base_music_{i}', 'stream': True, 'attenuation_distance': 48}]}
sounds['birds'] = {'subtitle': f'subtitles.{MOD}.birds', 'sounds': [{'name': f'{MOD}:ambient/birds{i}', 'attenuation_distance': 32}
                                                                     for i in (1, 2, 3)]}
write(f'assets/{MOD}/sounds.json', sounds)
ROLES2 = {
    'soldier_role.modernarms.anti_tank': ('Panzerabwehr', 'Anti-Tank'),
    'soldier_role.modernarms.engineer': ('Pionier', 'Engineer'),
    'soldier_role.modernarms.radio': ('Funker', 'Radio Operator'),
    'soldier_role.modernarms.anti_tank.desc': ('RPG-7 und Karabiner. Raketen gegen besetzte Feindfahrzeuge.',
                                               'RPG-7 and carbine. Rockets for crewed enemy vehicles.'),
    'soldier_role.modernarms.engineer.desc': ('Flinte. Repariert beschädigte Fahrzeuge und Geschütze in der Nähe.',
                                              'Shotgun. Repairs damaged vehicles and guns nearby.'),
    'soldier_role.modernarms.radio.desc': ('Sturmgewehr und Funkgerät: fordert Mörserfeuer auf ferne Gegner an.',
                                           'Rifle and radio: calls mortar fire down on enemies further off.'),
    'message.modernarms.soldier.radio_strike': ('%s: Feuerauftrag Mörser, %s m – Einschlag in Kürze', '%s: fire mission, mortars, %s m – rounds on the way'),
    'subtitles.modernarms.radio_call': ('Funkspruch', 'Radio call'),
    'subtitles.modernarms.radio_alert': ('Dringender Funkspruch', 'Urgent radio call'),
    'subtitles.modernarms.siren': ('Alarmsirene heult', 'Alarm siren wails'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in ROLES2.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- field manual (chapter titles and text)
shapeless('field_manual', ['minecraft:book', 'minecraft:iron_nugget', 'minecraft:green_dye'], M('field_manual'))
# pictures in the field manual: chapter -> (after paragraph n, picture); see gen_manual_images.py
MANUAL_IMAGES = {
    'workshop': [(1, 'gunsmith_3d'), (4, 'attach_wheel')],
    'grenades': [(1, 'grenades_illum_fire')],
    'gear': [(2, 'map_outposts')],
    'vehicles': [(1, 'leopard_puma'), (5, 'workshop_config')],
    'bases': [(1, 'base_heli')],
    'fob': [(1, 'fob_def_mg'), (6, 'outpost_air'), (10, 'missions'), (14, 'silo_liftoff')],
    'nations': [(1, 'nation_west'), (3, 'diplomacy'), (5, 'nation_soldiers'), (7, 'nation_vehicles_east'), (8, 'nation_motor_pool'), (10, 'nation_siege'), (12, 'nation_trade')],
    'tips': [(11, 'settings_relaxed')],
    'field': [(2, 'depth_record'), (4, 'depth_commander'), (7, 'depth_night'), (9, 'field_meal'), (11, 'field_crash'), (12, 'field_wreck'), (14, 'ruin_radar'), (15, 'dealer'), (16, 'base_deco')],
}


def with_pictures(chapter, text):
    paras = text.split('\n')
    for at, pic in sorted(MANUAL_IMAGES.get(chapter, []), reverse=True):
        paras.insert(min(at, len(paras)), '[img:%s]' % pic)
    return '\n'.join(paras)


MANUAL = {
    'manual.modernarms.ch.nations': ('Nationen', 'Nations'),
    'manual.modernarms.ch.nations.text': (
        'Neben den Söldnern gibt es drei Großmächte: die Westallianz, den Ostblock und die Volksrepublik. Jede hat eine große Basis, '
        'etwa 1500 Blöcke vom Weltspawn entfernt, jede in einer anderen Richtung, das Tor zum Spawn hin.\n'
        'Die Basen werden nach demselben Plan gebaut wie deine eigene, nur in den Farben der Nation: Zaun und Hauptquartier, '
        'dann Kaserne, Fahrzeughalle und MG-Stellungen, Hubschrauberlandeplätze, Lazarett, Depot, Mauern, Panzerabwehr, '
        'zum Schluss Luftabwehr. Alle paar Tage (nationGrowthDays) kommt eine Stufe dazu, acht gibt es. Mit jeder Stufe wächst auch die Besatzung.\n'
        'Diplomatie läuft über den Funktisch: Rechtsklick öffnet die Verbindung zu allen drei Mächten. Dort siehst du, wie jede zu dir steht '
        '(Krieg – neutral – verbündet), wo ihre Basis liegt, wie weit sie ausgebaut ist und mit wem sie im Krieg ist.\n'
        'Ein Geschenk (16 Smaragde) stimmt eine Nation freundlicher. Mag sie dich genug, kannst du ihr ein Bündnis anbieten (32 Smaragde). '
        'Ein Krieg endet mit einem Friedensangebot (40 Smaragde), wenn sie dich nicht zu sehr hasst. Du kannst ein Bündnis kündigen oder den Krieg erklären.\n'
        'Wer einen Soldaten einer Nation erschießt, mit der er nicht im Krieg ist, macht sie wütend. Ihre Feinde freut das. '
        'Mit der Zeit kühlen Gefühle wieder ab. Ist eine Nation mit deinem Verbündeten im Krieg, mag sie dich jeden Tag ein wenig weniger.\n'
        'Soldaten der Nationen tragen eigene Uniformen und Waffen: die Westallianz M4, SCAR, M249 und M110, der Ostblock AK, PKM und SVD, '
        'die Volksrepublik AUG, RPK und P90. Sie bleiben bei ihrer Basis, bekämpfen überall Söldner und Soldaten verfeindeter Nationen. '
        'Dich und deine Soldaten greifen sie nur im Krieg an – oder wenn du zuerst schießt.\n'
        'Die Mächte streiten auch untereinander: Alle paar Tage brechen Kriege aus oder enden, der Funk meldet es.\n'
        'Jede Macht hat eigene Fahrzeuge: einen Geländewagen, einen leichten und einen schweren Panzer, einen leichten und einen '
        'schweren Hubschrauber. Der Ostblock fährt T-90, BMP-3 und Tigr und fliegt die Mi-24, die Volksrepublik fährt Typ 99, ZTD und '
        'Mengshi und fliegt die Z-10. Die Westallianz nimmt dieselben Modelle wie du, in Wüstentarnung.\n'
        'Sobald die Fahrzeughalle steht, stellt eine Basis ihre Fahrzeuge auf, mit Besatzung: Ein Geländewagen fährt Streife um die Basis, '
        'Panzer warten auf ihren Stellplätzen, Hubschrauber auf den Landeplätzen und steigen ab und zu zu einem Rundflug auf. '
        'Verlorene Fahrzeuge werden nach einer Weile ersetzt.\n'
        'Ein besetztes Fahrzeug einer Macht nimmt keinen Fremden auf. Ein leeres kannst du übernehmen – im Krieg ist das Beute, '
        'im Frieden Diebstahl, und das nimmt die Nation übel.\n'
        'Im Krieg schickt eine Macht ab und zu einen kleinen Trupp gegen deine Basis oder gegen dich, wenn du unter freiem Himmel bist. '
        'Der Funk warnt, aus welcher Richtung er kommt. Die Männer werfen keine Granaten und zerstören nichts. Wer übrig bleibt, zieht nach ein paar Minuten ab. '
        'Wie oft und wie stark, stellst du mit nationAttackDays und nationAttackSize ein; nationAttacks schaltet es ab.\n'
        'Bist du in der Nähe einer Basis, deren Macht im Krieg ist, greift ihr Feind sie ab und zu an. Von weiter weg hörst du das Gefecht. '
        'Jeden Tag meldet ein Frontbericht, wer Boden gewinnt – der Verlierer baut langsamer.\n'
        'Deine Verbündeten schicken dir dann einen Trupp zur Hilfe.\n'
        'Die Basen haben eigene Geschütze, aber weniger und schwächere als deine. Markierst du mit Fernglas oder Drohne einen Punkt '
        'in einer Basis, meldet der Funk ihre Stärke, und sie steht auf der Karte.\n'
        'Jede Basis ist ein Endgegner: Im Krieg siehst du in ihr oben den Balken ihres Hauptquartiers. Stell dich an den '
        'Kommandoposten, den Funktisch mitten im Hauptquartier. Ist kein Soldat der Nation in der Nähe, leert sich der Balken in einer '
        'halben Minute. Dann kapituliert die Nation: Die Besatzung gibt auf, die Fahrzeuge bleiben als Beute stehen, am Posten steht eine '
        'Truhe mit Tribut, und es herrscht Frieden. Nach ein paar Tagen zieht die Nation wieder ein.\n'
        'Ein Verbündeter gibt dir am Funktisch auch Aufträge: einen der Einsätze vom Lagetisch in seinem Namen, besser bezahlt und gut für die Beziehung.\n'
        'Mit einem Verbündeten kannst du am Funktisch handeln: Sein Quartiermeister verkauft dir seine Fahrzeuge (gegen Smaragdblöcke) '
        'und Waffen, Helme, Plattenträger und Munition (gegen Smaragde). Je besser ihr steht, desto billiger.',
        'Besides the mercenaries there are three great powers: the Western Alliance, the Eastern Bloc and the People\'s Republic. Each keeps a big base '
        'about 1500 blocks from the world spawn, each in another direction, its gate towards the spawn.\n'
        'The bases are built after the same plan as your own, in the nation\'s colours: fence and headquarters, then barracks, motor pool '
        'and MG posts, helipads, field hospital, depot, walls, anti-tank, at last air defence. Every few days (nationGrowthDays) a stage is added, '
        'eight in all, and the garrison grows with it.\n'
        'Diplomacy goes over the radio desk: right-click opens the line to all three powers. You see how each stands with you '
        '(war - neutral - allied), where its base lies, how far it has grown and whom it is at war with.\n'
        'A gift (16 emeralds) warms a nation. Once it likes you enough, you can offer an alliance (32 emeralds). A war ends with an offer of '
        'peace (40 emeralds), unless they hate you too much. You can end an alliance or declare war.\n'
        'Shooting a soldier of a nation you are not at war with angers it; its enemies like that. In time feelings cool. A nation at war '
        'with your ally likes you a little less each day.\n'
        'Their soldiers wear their own uniforms and guns: the Western Alliance M4, SCAR, M249 and M110, the Eastern Bloc AK, PKM and SVD, '
        'the People\'s Republic AUG, RPK and P90. They keep to their base and fight mercenaries and soldiers of hostile nations anywhere; '
        'you and your soldiers only in a war - or when you shoot first.\n'
        'The powers quarrel among themselves too: every few days wars break out or end, and the radio says so.\n'
        'Each power has its own vehicles: a 4x4, a light and a heavy tank, a light and a heavy helicopter. The Eastern Bloc drives T-90, '
        'BMP-3 and Tigr and flies the Mi-24, the People\'s Republic drives Type 99, ZTD and Mengshi and flies the Z-10. The Western '
        'Alliance uses the same designs as you, in desert paint.\n'
        'Once its motor pool stands, a base puts its vehicles out, crewed: a 4x4 patrols round the base, tanks wait on their lots, '
        'helicopters on the pads and now and then take off for a round. Lost vehicles are replaced after a while.\n'
        'A crewed vehicle of a power takes no stranger aboard. An empty one you can take - in a war it is booty, at peace it is theft, '
        'and the nation resents it.\n'
        'In a war a power now and then sends a small squad against your base, or against you when you are out in the open. '
        'The radio warns from which side it comes. Its men throw no grenades and break nothing; what is left of it withdraws after a few minutes. '
        'How often and how strong is set with nationAttackDays and nationAttackSize; nationAttacks turns it off.\n'
        'Near the base of a power at war, its enemy attacks it now and then. From farther off you hear the fighting. '
        'Every day a front report says who gains ground - the loser builds more slowly.\n'
        'Your allies then send a squad to help you.\n'
        'The bases have guns of their own, but fewer and weaker ones than yours. Mark a point in a base with binoculars or a drone and '
        'the radio reports its strength; it goes on the map.\n'
        'Every base is an end boss: in a war you see the bar of its headquarters at the top while inside. Stand by the command post, '
        'the radio desk in the middle of the headquarters. With none of its soldiers near, the bar runs down in half a minute. Then the '
        'nation surrenders: the garrison gives up, the vehicles stay as booty, a chest of tribute stands by the post, and there is peace. '
        'After a few days the nation moves back in.\n'
        'An ally also gives you missions at the radio desk: one of the situation table\'s operations in its name, better paid and good for the relation.\n'
        'With an ally you can trade at the radio desk: its quartermaster sells you its vehicles (for emerald blocks) and guns, helmets, '
        'plate carriers and ammunition (for emeralds). The better you stand, the lower the prices.'),
    'item.modernarms.field_manual': ('Feldhandbuch', 'Field Manual'),
    'tooltip.modernarms.field_manual': ('Rechtsklick: aufschlagen', 'Right-click to open'),
    'screen.modernarms.manual': ('Feldhandbuch', 'Field Manual'),
    'screen.modernarms.manual.page': ('Seite %s / %s', 'Page %s / %s'),
    'message.modernarms.manual.given': ('Du hast ein Feldhandbuch bekommen – Rechtsklick zum Lesen.', 'You received a field manual – right-click to read it.'),
    'manual.modernarms.ch.intro': ('Einführung', 'Introduction'),
    'manual.modernarms.ch.intro.text': (
        'Willkommen, Soldat.\n'
        'Dieses Handbuch fasst zusammen, was Modern Arms bietet: Waffen bauen und umbauen, Ausrüstung, eigene Soldaten, '
        'Fahrzeuge, Flugzeuge und Drohnen – und die Söldner, die dir das Leben schwer machen.\n'
        'Links wählst du ein Kapitel, blättern geht mit den Pfeilen, den Pfeiltasten oder dem Mausrad.\n'
        'Alle Tasten lassen sich unter Optionen → Steuerung → Modern Arms ändern.',
        'Welcome, soldier.\n'
        'This manual sums up what Modern Arms has to offer: building and customising guns, gear, your own soldiers, '
        'vehicles, aircraft and drones – and the mercenaries who will make your life hard.\n'
        'Pick a chapter on the left; turn pages with the arrows, the arrow keys or the mouse wheel.\n'
        'All keys can be changed under Options → Controls → Modern Arms.'),
    'manual.modernarms.ch.controls': ('Steuerung', 'Controls'),
    'manual.modernarms.ch.controls.text': (
        '• Linksklick: schießen (halten = Dauerfeuer)\n• Rechtsklick halten: zielen\n• R: nachladen\n• V: Feuermodus\n'
        '• B: Munitionsart\n• J: Waffenlicht (im Fahrzeug Scheinwerfer/Wärmebild)\n• G: Aufsätze abnehmen\n'
        '• K: Arm-Ansicht\n• N: Nachtsichtgerät\n• M: Militärkarte\n• H: Fahrzeug-Fähigkeit\n'
        '• Z: hinlegen / aufstehen (Springen steht auch auf)\n• Alt + A/D: nach links/rechts lehnen\n'
        '• F5 im Fahrzeug: Cockpit ↔ Verfolgerkamera\n• Alt halten: im Jet frei umsehen\n'
        '• Mausrad beim Zielen: Zoom des variablen Zielfernrohrs',
        '• Left click: fire (hold for full auto)\n• Hold right click: aim\n• R: reload\n• V: fire mode\n'
        '• B: ammo type\n• J: weapon light (in a vehicle: headlights/thermal)\n• G: strip attachments\n'
        '• K: arms view\n• N: night vision\n• M: military map\n• H: vehicle ability\n'
        '• Z: go prone / get up (jumping gets up too)\n• Alt + A/D: lean left/right\n'
        '• F5 in a vehicle: cockpit ↔ chase camera\n• Hold Alt: free look in a jet\n'
        '• Mouse wheel while aiming: variable scope zoom'),
    'manual.modernarms.ch.weapons': ('Waffen', 'Weapons'),
    'manual.modernarms.ch.weapons.text': (
        'Über 30 Waffen vom Revolver bis zur Barrett. Gebaut werden sie aus Teilen: Läufe, Gehäuse, Abzugsgruppe, '
        'Schaft und bei Automaten ein Gasdrucklader-System.\n'
        'Stärkere Waffen brauchen einen Bauplan (MP, Sturmgewehr, Präzision, MG, Werfer, Panzerfahrzeuge). Hattest du ihn '
        'einmal im Inventar (oder Rechtsklick), ist er dauerhaft freigeschaltet – auch nach dem Tod. Das Papier selbst '
        'kannst du weitergeben oder kopieren. Baupläne findest du in Kisten von Militärstrukturen, beim Büchsenmacher und bei Söldnern.\n'
        'Jede Kugel fliegt mit Geschossabfall – weite Schüsse musst du vorhalten. Kopftreffer zählen 1,5-fach, beim '
        'Scharfschützengewehr doppelt. Zielen, Hocken und Stillstehen machen dich genauer, Laufen und Springen ungenauer.\n'
        'Die MP5SD hat einen eingebauten Schalldämpfer: immer leise, aber kein Mündungsaufsatz möglich. Das M110 ist ein '
        'halbautomatisches Präzisionsgewehr mit 20 Schuss und festem 6×-Zielfernrohr.\n'
        'Bundeswehr: Pistole P8, Sturmgewehr G95A1 (HK416), Präzisionsgewehr G28 mit 7×-Optik, Maschinengewehr MG5 '
        '(Gurt, 120 Schuss) und die Panzerfaust 3 – das Zielgerät bleibt, jede Patrone bringt ein neues Rohr mit dem '
        '110-mm-Tandemgefechtskopf mit, der jede Panzerung durchschlägt.',
        'Over 30 guns from the revolver to the Barrett. They are built from parts: barrels, receiver, trigger group, '
        'stock and, for automatics, a gas system.\n'
        'Stronger guns need a blueprint (SMG, assault rifle, precision, MG, launcher, armoured vehicles). Once it has '
        'been in your bag (or right-clicked) it is unlocked for good, even after death; pass the paper on or copy it. Find blueprints in chests of military structures, at the gunsmith and on mercenaries.\n'
        'Every bullet drops over distance – lead long shots. Headshots count 1.5×, twice with a sniper rifle. '
        'Aiming, crouching and standing still make you more accurate; running and jumping less.\n'
        'The MP5SD has a built-in suppressor: always quiet, but it takes no muzzle attachment. The M110 is a '
        'semi-automatic precision rifle with 20 rounds and a fixed 6× scope.\n'
        'Bundeswehr: the P8 pistol, the G95A1 rifle (HK416), the G28 marksman rifle with a 7× scope, the MG5 machine gun '
        '(belt, 120 rounds) and the Panzerfaust 3 – the sight unit is kept, each round brings a new tube with the 110 mm '
        'tandem warhead that beats any armour.'),
    'manual.modernarms.ch.workshop': ('Werkbank & Aufsätze', 'Workbench & Attachments'),
    'manual.modernarms.ch.workshop.text': (
        'Die Waffenwerkbank (Eisen, Bretter, Werkbank) zeigt live, wie ein Aufsatz Schaden, Rückstoß, Streuung, Zoom '
        'und Nachladezeit ändert – grün besser, rot schlechter.\n'
        'Plätze: Optik, Mündung, Unterlauf, Magazin, Seite.\n'
        '• Rotpunkt, ACOG 4×, variables Zielfernrohr 2–8×\n• Schalldämpfer: leise, kein Mündungsfeuer\n'
        '• Vordergriff, Zweibein (geduckt und still: kaum Rückstoß)\n• Erweitertes Magazin\n'
        '• Waffenlicht, Laser-Zielmodul\n'
        'Die Waffe dreht sich groß in der Mitte, Linien zeigen, wo jeder Aufsatz sitzt. Zeigst du auf einen Aufsatz, '
        'sitzt er schon zur Probe auf der Waffe und die Werte zeigen, was er bringt.\n'
        'G kurz tippen nimmt alle Aufsätze ab. G halten öffnet das Schnellmenü: auf einen Aufsatz zeigen, loslassen – '
        'die Hände bauen ihn in gut einer Sekunde an (oder ab), so lange schießt die Waffe nicht.',
        'The gun workbench (iron, planks, crafting table) shows live how an attachment changes damage, recoil, spread, '
        'zoom and reload time – green is better, red worse.\n'
        'Slots: optic, muzzle, underbarrel, magazine, side.\n'
        '• Red dot, ACOG 4×, variable scope 2–8×\n• Suppressor: quiet, no muzzle flash\n'
        '• Foregrip, bipod (crouched and still: hardly any recoil)\n• Extended magazine\n'
        '• Weapon light, laser module\n'
        'The gun turns large in the middle, lines show where each attachment sits. Point at an attachment and it is '
        'tried on the gun at once, with the stats showing what it does.\n'
        'A tap on G strips all attachments. Holding G opens the quick menu: point at an attachment, let go – the hands '
        'fit it (or take it off) in a little over a second, during which the gun does not fire.'),
    'manual.modernarms.ch.ammo': ('Munition', 'Ammunition'),
    'manual.modernarms.ch.ammo.text': (
        'Patronen entstehen formlos aus Kupfer (Hülse), Schwarzpulver und Eisennuggets – pro Herstellung reichlich.\n'
        'Mit B wechselst du die Munitionsart:\n• AP: durchschlägt Rüstung besser\n• Leuchtspur: sichtbare Flugbahn, kann entzünden\n'
        '• Slug: ein schweres Geschoss für die Flinte\n'
        'Leere Hülsen sammeln und an der Wiederladepresse neu befüllen spart Kupfer.\n'
        'Fahrzeuge lädst du, indem du mit der Munition in der Hand auf sie rechtsklickst.',
        'Cartridges are shapeless recipes of copper (case), gunpowder and iron nuggets – plenty per craft.\n'
        'B switches the ammo type:\n• AP: better armour penetration\n• Tracer: visible path, can set things alight\n'
        '• Slug: one heavy projectile for shotguns\n'
        'Collect spent cases and refill them at the reloading press to save copper.\n'
        'Load vehicles by right-clicking them with the ammunition in hand.'),
    'manual.modernarms.ch.grenades': ('Granaten & Werfer', 'Grenades & Launchers'),
    'manual.modernarms.ch.grenades.text': (
        'Rechtsklick halten zieht den Stift – der Zünder läuft ab dann. Länger halten wirft weiter, geduckt wird gerollt.\n'
        '• Splittergranate: Explosion und Splitter, Deckung schützt\n• Blendgranate: blendet und betäubt\n'
        '• Rauchgranate: 15 s dichter Rauch, durch den niemand sieht – auch die Söldner nicht\n'
        '• Leuchtgranate: 30 s grelles Licht am Boden, erhellt die Nacht weit\n• Brandgranate: 10 s Feuer, alles in 3 Blöcken brennt\n'
        'Gegen Fahrzeuge helfen Gewehre kaum. Dafür gibt es RPG-7, M72 LAW, M320 und M32.\n'
        'Achtung Rückstrahl: Hinter RPG und LAW wird jeder bis 6,5 Blöcke verletzt – und eine Wand direkt hinter dir '
        'wirft den Strahl auf dich zurück.',
        'Holding right click pulls the pin – the fuse runs from then on. Hold longer to throw further; crouch to roll it.\n'
        '• Frag grenade: blast and fragments, cover protects\n• Flashbang: blinds and stuns\n'
        '• Smoke grenade: 15 s of thick smoke nobody sees through – mercenaries included\n'
        '• Illumination grenade: 30 s of bright light on the ground, lights up the night\n• Incendiary: 10 s of fire, everything within 3 blocks burns\n'
        'Rifles barely scratch vehicles. That is what the RPG-7, M72 LAW, M320 and M32 are for.\n'
        'Mind the backblast: anyone up to 6.5 blocks behind an RPG or LAW gets hurt – and a wall right behind you '
        'throws it back at you.'),
    'manual.modernarms.ch.gear': ('Ausrüstung', 'Gear'),
    'manual.modernarms.ch.gear.text': (
        '• Ballistischer Helm: hält die Hälfte von Kopftreffern ab\n• Plattenträger: schützt den Körper, etwas langsamer\n'
        '• Nachtsichtgerät (N)\n• Fernglas: 6× Zoom, Entfernungsmesser, Linksklick markiert Ziele\n'
        '• Ghillie-Anzug: Mobs bemerken dich viel später\n• Magazintaschen: schneller nachladen\n'
        '• Rucksack: 27 Plätze\n• Militärkarte (M): Gelände, Lage, Ziele – entdeckte Söldnerlager, Checkpoints und Bunker, '
        'deine Basis und Außenposten; Rechtsklick auf einen Ort führt dich hin\n'
        '• Sandsäcke, Stacheldraht und Claymores für die Verteidigung\n'
        '• Panzermine: nur Fahrzeuge lösen sie aus, Fußgänger nicht – dein eigenes Fahrzeug fährt sicher darüber\n'
        '• C4: Rechtsklick klebt die Ladung an einen Block oder ein Fahrzeug, der Funkzünder sprengt alle deine Ladungen in 256 Blöcken. '
        'Linksklick nimmt sie wieder ab\n'
        '• Fallschirm: irgendwo im Inventar dabei öffnet ihn die Leertaste im freien Fall. Er bremst auf etwa 5 m/s, '
        'du gleitest in Blickrichtung (zurück oder Schleichen bremst). Mit Fallschirm darfst du aus einem fliegenden '
        'Hubschrauber springen\n'
        '• Munitionskiste: Rechtsklick füllt Munition für jede Waffe auf, Soldaten daneben holen sich Granaten und Raketen. '
        'Schwarzpulver füllt nach',
        '• Ballistic helmet: stops half of a headshot\n• Plate carrier: protects the body, a little slower\n'
        '• Night vision goggles (N)\n• Binoculars: 6× zoom, rangefinder, left click marks targets\n'
        '• Ghillie suit: mobs notice you much later\n• Magazine pouches: faster reloads\n'
        '• Backpack: 27 slots\n• Military map (M): terrain, situation, targets – mercenary camps, checkpoints and bunkers you found, '
        'your base and outposts; right-click a place to be led there\n'
        '• Sandbags, barbed wire and claymores for defence\n'
        '• Anti-tank mine: only vehicles set it off, not people on foot – your own vehicle drives over it safely\n'
        '• C4: right-click sticks the charge to a block or a vehicle, the radio detonator fires all your charges within 256 blocks. '
        'Left click takes one off again\n'
        '• Parachute: carried anywhere in your inventory, the jump key opens it in free fall. It brakes to about 5 m/s, '
        'you glide where you look (back or sneak slows you). With a parachute you may jump out of a flying helicopter\n'
        '• Ammunition crate: right-click tops up rounds for every gun, soldiers next to it take grenades and rockets. '
        'Gunpowder refills it'),
    'manual.modernarms.ch.medical': ('Sanität', 'Medical'),
    'manual.modernarms.ch.medical.text': (
        'Kugeln und Splitter können Blutungen verursachen: ein halbes Herz alle 2 Sekunden, Rüstung hilft nicht.\n'
        '• Verband (1,5 s): stoppt die Blutung, heilt 2 Herzen\n'
        '• Sanitätskasten (4 s): stoppt Blutung und Gift, heilt 6 Herzen und gibt Regeneration\n'
        'Ein Plattenträger senkt die Gefahr zu bluten stark. Sanitäter unter deinen Soldaten verbinden dich von selbst.',
        'Bullets and fragments can cause bleeding: half a heart every 2 seconds, armour does not help.\n'
        '• Bandage (1.5 s): stops bleeding, heals 2 hearts\n'
        '• Medical kit (4 s): stops bleeding and poison, heals 6 hearts and gives regeneration\n'
        'A plate carrier greatly lowers the risk of bleeding. Medics among your soldiers patch you up on their own.'),
    'manual.modernarms.ch.soldiers': ('Soldaten', 'Soldiers'),
    'manual.modernarms.ch.soldiers.text': (
        'In der Kaserne wirbst du Soldaten für Smaragde an:\n'
        '• Schütze – der Allrounder\n• MG-Schütze – hält Gegner nieder\n• Scharfschütze – trifft auf große Entfernung\n'
        '• Sanitäter – verbindet Verwundete\n• Panzerabwehr – RPG gegen besetzte Feindfahrzeuge\n'
        '• Pionier – repariert Fahrzeuge und Geschütze\n• Funker – fordert Mörserfeuer auf ferne Gegner an\n'
        'Mit dem Funkgerät befiehlst du: folgen, halten, vorrücken, angreifen, aufsitzen, absitzen. '
        'Rechtsklick auf einen Soldaten wechselt zwischen folgen und halten. Soldaten fahren und fliegen auch Fahrzeuge '
        'und bedienen deren Waffen.\n'
        'Schwer getroffene Soldaten gehen verwundet zu Boden: ein Kamerad zieht sie aus der Schusslinie und verbindet sie. '
        'Hält sich ein Gegner hinter Deckung, geht einer seitlich herum, die anderen bleiben vorn.',
        'Recruit soldiers for emeralds at the barracks:\n'
        '• Rifleman – the all-rounder\n• Machine gunner – pins enemies down\n• Marksman – hits from far away\n'
        '• Medic – patches up the wounded\n• Anti-tank – RPG for crewed enemy vehicles\n'
        '• Engineer – repairs vehicles and guns\n• Radio operator – calls mortar fire on distant enemies\n'
        'Give orders with the field radio: follow, hold, advance, attack, mount up, dismount. '
        'Right-click a soldier to switch between follow and hold. Soldiers drive and fly vehicles too and man their guns.\n'
        'Badly hit soldiers go down wounded: a comrade drags them out of the line of fire and patches them up. '
        'When an enemy holds out behind cover, one of them works round the flank while the others hold the front.'),
    'manual.modernarms.ch.vehicles': ('Fahrzeuge', 'Vehicles'),
    'manual.modernarms.ch.vehicles.text': (
        'Vom Geländewagen über MRAP, Schützen- und Kampfpanzer bis zu Booten. Rechtsklick steigt ein, WASD fährt, die '
        'Maus richtet den Turm, Linksklick schießt, V wechselt die Waffe, R wirft Nebel.\n'
        'Fahrzeuge brauchen Diesel aus der Diesel-Destille, abgefüllt im Kanister. Repariert wird mit dem Werkzeugkasten oder vom Pionier.\n'
        'Umbauten (Panzerung, Nebelwerfer, Tarnnetz …) setzt du per Rechtsklick ein – sie sind am Modell zu sehen.\n'
        'Bundeswehr: Leopard 2A7 (schwerer als der Kampfpanzer, lange Kanone) und Schützenpanzer Puma (6 Soldaten, 30 mm, schwer gepanzert) – beide aus der ausgebauten Fahrzeughalle.\n'
        'Tarnanstrich: am Fahrzeug-Terminal (4 Farbstoffe) oder mit dem Lackiersatz – NATO, Wald, Wüste, Winter oder Stadt digital. Reine Optik.\n'
        'Am Fahrzeug-Terminal dreht sich das Fahrzeug beim Bauen in 3D neben der Liste. Beim Aufrüsten fliegt die Kamera zum Fahrzeug '
        'auf seinem Platz: Ein Bausatz unter dem Mauszeiger leuchtet als Geist am Fahrzeug, Balken zeigen Hülle, Panzerung, '
        'Splitterschutz, Tempo und Tank vorher und nachher.\n'
        'Geduckt und Rechtsklick mit leerer Hand hebt ein leeres, kaum beschädigtes Fahrzeug wieder auf.\n'
        'Der Versorgungs-LKW ist eine fahrende Munitionskiste: anhalten, H öffnet die Ladung – alles in 8 Blöcken wird mit Munition, '
        'Granaten, Raketen, Diesel und Nebel versorgt. Schwarzpulver oder ganze Munitionskisten füllen ihn wieder auf.',
        'From the jeep through MRAP, infantry fighting vehicle and main battle tank to boats. Right-click to get in, WASD '
        'drives, the mouse lays the turret, left click fires, V switches weapons, R fires smoke.\n'
        'Vehicles run on diesel from the diesel still, carried in a jerry can. Repair them with the toolkit or an engineer.\n'
        'Upgrades (armour, smoke launchers, camo net …) go on with a right click – and show on the model.\n'
        'Bundeswehr: Leopard 2A7 (tougher than the generic tank, long gun) and the Puma IFV (6 soldiers, 30 mm, heavy armour) – both from the extended vehicle hall.\n'
        'Camo paint: at the vehicle terminal (4 dyes) or with the paint kit – NATO, woodland, desert, winter or urban digital. Looks only.\n'
        'At the vehicle terminal the vehicle turns in 3D beside the build list. For upgrades the camera flies out to the vehicle '
        'on its bay: a kit under the pointer glows on it as a ghost, and bars show hull, armour, blast guard, speed and tank before and after.\n'
        'Crouch and right-click with an empty hand to pick up an empty, barely damaged vehicle.\n'
        'The supply truck is an ammunition crate on wheels: stop, press H to open the load – everything within 8 blocks gets rounds, '
        'grenades, rockets, diesel and smoke. Gunpowder or whole ammunition crates refill it.'),
    'manual.modernarms.ch.aircraft': ('Luftfahrzeuge', 'Aircraft'),
    'manual.modernarms.ch.aircraft.text': (
        'Hubschrauber: Leertaste steigen, Strg sinken, W/S neigen, A/D drehen. Die Rotoren brauchen ein paar Sekunden.\n'
        'Jets: W/S stellen den Schub, das Flugzeug folgt deinem Blick. Unter der Mindestgeschwindigkeit reißt die '
        'Strömung ab. Nachbrenner mit H, Täuschkörper mit R.\n'
        'V-22 Osprey: startet wie ein Hubschrauber; ab 8 m Höhe schwenkt H die Gondeln nach vorn – dann fliegt sie wie '
        'ein Flugzeug. Vor der Landung die Gondeln wieder hoch!\n'
        'Am Boden setzt H bei Transportern die Truppen über die Rampe ab.\n'
        'UH-60: der Türschütze bedient das MG der Tür, zu der er schaut. H setzt die acht Soldaten durch die '
        'Seitentüren ab. Im Schwebeflug bis 24 Blöcke über Grund seilen sich alle ab (auch ohne Fallschirm), '
        'höher oben springen sie mit Fallschirm.',
        'Helicopters: Space climbs, Ctrl sinks, W/S pitch, A/D turn. The rotors take a few seconds to spin up.\n'
        'Jets: W/S set the throttle, the aircraft follows your view. Below its minimum speed it stalls. '
        'Afterburner on H, flares on R.\n'
        'V-22 Osprey: takes off like a helicopter; from 8 m up, H swings the nacelles forward – then it flies like an '
        'aeroplane. Swing them back up before landing!\n'
        'On the ground, H on a transport unloads the troops over the ramp.\n'
        'UH-60: the door gunner works the gun in whichever door he looks to. H puts the eight troops out through the '
        'side doors. Hovering up to 24 blocks above the ground they fast-rope down (no parachute needed), '
        'higher up they jump with parachutes.'),
    'manual.modernarms.ch.drones': ('Drohnen', 'Drones'),
    'manual.modernarms.ch.drones.text': (
        'Predator: von der Bodenstation aus gesteuert, mit Kamera, Wärmebild und Zoom. Ihre Flüge füllen auch die Militärkarte.\n'
        'FPV-Aufklärungsdrohne: abstellen, die Fernsteuerung in die Hand nehmen und rechtsklicken. Sie ist unbewaffnet: '
        'Linksklick markiert das Ziel auf der Karte, der Gebietsscan zeigt Söldner und Fahrzeuge in Sicht. '
        'Der Akku wird mit Redstone geladen; zu weit weg reißt die Verbindung ab.',
        'Predator: flown from the ground station, with camera, thermal and zoom. Its flights fill in the military map too.\n'
        'FPV recon drone: set it down, take the controller in hand and right-click. It is unarmed: left click marks the '
        'target on the map, the area scan reveals mercenaries and vehicles in sight. '
        'Charge the battery with redstone; too far away and the link drops.'),
    'manual.modernarms.ch.artillery': ('Artillerie', 'Artillery'),
    'manual.modernarms.ch.artillery.text': (
        'Mörser, Raketenwerfer, Panzerhaubitze und M270 schießen indirekt. H wechselt zwischen Artilleriesicht und Direktsicht.\n'
        'In der Artilleriesicht zeigst du auf den Boden: Der Kreis zeigt die Streuung, die Linie die Flugbahn. '
        'Grün heißt gerichtet.\n'
        'Ziele kannst du auch auf der Militärkarte setzen – sitzt du als Richtschütze, übernimmt die Feuerleitung sie sofort.',
        'Mortar, rocket launcher, self-propelled howitzer and M270 fire indirectly. H switches between artillery and direct view.\n'
        'In artillery view, point at the ground: the circle shows the spread, the line the trajectory. '
        'Green means laid on.\n'
        'You can set targets on the military map too – sitting as the gunner, fire control takes them over at once.'),
    'manual.modernarms.ch.enemies': ('Söldner', 'Mercenaries'),
    'manual.modernarms.ch.enemies.text': (
        'Söldner sind bewaffnet und gehen in Trupps vor: Schützen, Scharfschützen (das Zielfernrohr blitzt vor dem Schuss), '
        'schwere MG-Schützen, Sanitäter und Offiziere, die ihr Ziel an alle in der Nähe funken.\n'
        'Sie suchen Deckung, werfen Granaten und überfallen Dörfer. Schüsse locken sie und Monster an – ein Schalldämpfer hilft.\n'
        'Unter Beschuss ducken sie sich, rennen in Deckung und schießen auf den, der auf sie schießt.\n'
        'Gefallene Söldner lassen Munition, Waffenteile und manchmal Baupläne fallen.\n'
        'Hast du eine Basis, breiten sie sich langsam aus: alle paar Tage ein neues Lager 450–1100 Blöcke entfernt, '
        'gemeldet per Funk und auf der Karte. Von dort greifen sie nicht an.',
        'Mercenaries are armed and move in squads: riflemen, snipers (their scope glints before they fire), heavy gunners, '
        'medics and officers who radio their target to everyone nearby.\n'
        'They take cover, throw grenades and raid villages. Gunfire draws them and monsters in – a suppressor helps.\n'
        'Under fire they keep low, dash for cover and turn on whoever is shooting at them.\n'
        'Fallen mercenaries drop ammunition, gun parts and sometimes blueprints.\n'
        'Once you have a base they spread slowly: every few days a new camp 450-1100 blocks away, reported over the '
        'radio and on the map. They do not attack from there.'),
    'manual.modernarms.ch.bases': ('Stützpunkte', 'Bases'),
    'manual.modernarms.ch.bases.text': (
        'Lager, Checkpoints, Bunker und – selten – ummauerte Söldnerstützpunkte mit MGs, Mörser, Fahrzeugen und Patrouillen.\n'
        'Je weiter vom Weltspawn, desto stärker: ab 2000 Blöcken mit Kampfpanzer und Hubschrauber.\n'
        'Fällt der letzte Verteidiger, ist der Stützpunkt eingenommen: Beute am Funkgerät, und die Fahrzeuge gehören dir.\n'
        'Tipp: Aufklären mit Drohne oder Fernglas, dann Artillerie, Panzerabwehr und Funker einsetzen.',
        'Camps, checkpoints, bunkers and – rarely – walled mercenary bases with MGs, a mortar, vehicles and patrols.\n'
        'The further from world spawn, the stronger: beyond 2000 blocks with a tank and a helicopter.\n'
        'When the last defender falls, the base is taken: loot at the radio, and the vehicles are yours.\n'
        'Tip: scout with a drone or binoculars, then bring artillery, anti-tank soldiers and a radio operator.'),
    'manual.modernarms.ch.fob': ('Eigene Basis', 'Your Base'),
    'manual.modernarms.ch.fob.text': (
        'Mit dem Stützpunkt-Planer gründest du eine Basis nach festem Plan: dort hinstellen, wo das Haupttor hin soll, '
        'zur Basis schauen, Rechtsklick (vermessen), nochmal Rechtsklick (gründen).\n'
        'Am Lagetisch im Gefechtsstand baust du alles Weitere – bezahlt aus dem Inventar, es steht sofort. '
        '„Erneuern“ baut ein Gebäude für die halben Kosten neu auf (repariert, bringt es auf den neuesten Stand). '
        '„Ansehen“ zeigt es vorher als Hologramm an seinem Platz – die Kamera fliegt hin und kreist darüber.\n'
        'Außenposten (Außenposten-Planer, ab 300 Blöcken Abstand): zwei Fahrzeughallen (Reparatur, Diesel, Munition), Hubschrauberlandeplatz, '
        'Unterkunft (+2 Soldaten, Sanitätsecke) – jeder schickt alle 5 Minuten 150 l Diesel und 60 Munition zur Basis. Auf der Karte; verloren, wenn sein Funkgerät zerstört ist.\n'
        'Verteidigung der Außenposten: zwei MGs (60 Blöcke Reichweite, immer gegen Söldner) und zwei eigene Wachen. Das Funk-Menü stellt ein, '
        'was der Posten schickt (ausgewogen, Treibstoff, Munition), und ob du nach dem Tod dort wieder einsteigst.\n'
        'Aufklärung: die Basis 500 Blöcke rundum, jeder Außenposten 250 – Gelände und Feindstellungen kommen auf die Karte.\n'
        'Fahrzeughalle, Tankstelle, Munitionslager und Flugfeld reparieren, tanken und munitionieren stehende Fahrzeuge.\n'
        'Die Tore sind Schiebetore: Rechtsklick aufs Tor, es fährt in den Pfosten und wieder heraus. '
        'Die Schranke schwenkt hoch und runter.\n'
        '„Wachen aufstellen“ schickt Soldaten auf Türme und in die Torwache. Alle paar Tage greifen Söldner an, '
        'solange du da bist – an- und abschalten und die Stärke wählen kannst du am Lagetisch. '
        'In der Basis erscheinen keine Monster. Angriffe kommen aus allen Richtungen, oft mit Mörsertrupp, '
        'Scharfschützen oder in der Zange. Ist ein Angriff abgewehrt, steht eine Beutekiste (roter Rauch) dort, wo die '
        'Angreifer gefallen sind; ihre Gewehre bleiben oft liegen, und herrenlose Fahrzeuge kannst du übernehmen.\n'
        '„ALARM“ am Lagetisch: Sirene, Rundumleuchten, alle Soldaten auf Gefechtsstation.\n'
        'Der Lagetisch hat Reiter: Bauen, Lage (Lageplan der Basis und ihr Zustand), Wache, Aufträge und Lager. '
        'Gebaut wird aus dem Inventar und aus dem Nachschublager.\n'
        '„Aufträge“ am Lagetisch: jeden Tag vier Angebote – Söldnertrupp ausheben, Absturzstelle sichern, Piloten '
        'befreien, Konvoi eskortieren (zwei LKW fahren, solange du dabei bist; Hinterhalt nach der Hälfte), Nachschub '
        'abwerfen (drei Pakete aus einem Luftfahrzeug, ab 15 Blöcken Höhe, zu einem eingeschlossenen Spähtrupp) und '
        'Dorf verteidigen (vor den Söldnern da sein, 2–3 Wellen). Einer zur Zeit, 2 Tage Zeit, Ziel auf der Karte, '
        'Lohn in Smaragden (oft mit Bauplan).\n'
        'Pioniere setzen zerstörte Blöcke wieder ein – mit Material aus dem Nachschublager.\n'
        'Generatoren und Tankstellen brauchen Diesel aus dem Tanklager; die Raffinerie im Ostbereich macht Nachschub '
        '(Biomasse in die Beschickungskisten = mehr). Der Schießstand zählt Ringe und Streukreis.\n'
        'Munition: Das Munitionslager hat einen Vorrat (Lagetisch). Aufmunitionieren von Fahrzeugen nimmt daraus, '
        'und es füllt die Munitionskisten im Lager von selbst nach. Die Munitionsfabrik im Ostbereich macht alle '
        '10 Sekunden Nachschub: je 1 Schwarzpulver + 1 Metall (Eisen-/Kupferbarren, Rohmetall, leere Hülsen) = 6 Punkte, bis 4 Sätze, '
        'etwas Diesel dazu. Die Rohstoffe kommen in die Kisten an der Westwand; fertige Munition wird selbst eingelagert.\n'
        'Feste Verteidigung (Bau-Menü): MG-Stellungen (vorn/hinten, an den Flanken, am Flugfeld), Panzerabwehr, '
        'Nahbereichsabwehr (schießt Mörsergranaten und Raketen ab) und Flugabwehr-Raketen (Hubschrauber). Bei Alarm schießen '
        'sie selbst auf Söldner und ihre Fahrzeuge, sonst auf Monster bis 24 Blöcke vor der Basis – nie, wenn jemand von uns '
        'im Weg ist; durch den Maschendrahtzaun schießen sie hindurch. Munition aus dem Lager, Diesel nur bei einem Ziel. '
        'Du kannst dich selbst hineinsetzen. Zerstörte Stellungen bauen die Pioniere nach dem Kampf wieder auf.\n'
        'Raketensilo (Ostbereich): Marschflugkörper bauen, am Startpult unten im Leitstand mit der Rakete in der Hand '
        'Rechtsklick = laden. Rechtsklick ohne Rakete öffnet die Karte: Ziel per Rechtsklick (200–8000 Blöcke), '
        'Startfreigabe, STARTEN. Der Deckel fährt auf, die Rakete steigt aus dem Schacht, fliegt tief übers Land '
        'und stürzt auf das Ziel – die größte Explosion im Arsenal. Ein Start kostet 20 l Diesel.',
        'Found a base on a fixed plan with the base planner: stand where the main gate goes, look towards the base, '
        'right-click (survey), right-click again (found).\n'
        'Everything else is built at the situation table in the command post – paid from your inventory, up at once. '
        '“Renew” puts a building up anew for half the cost (repairs it, brings it up to date). '
        '“Preview” shows it first as a hologram where it will stand – the camera flies there and circles it.\n'
        'Outposts (outpost planner, 300+ blocks out): two vehicle halls (repair, fuel, ammunition), a helicopter pad, a barracks '
        '(+2 soldiers, aid corner) – every 5 minutes each sends 150 l of diesel and 60 ammunition to the base. On the map; lost if its radio is broken.\n'
        'Outpost defence: two MGs (reach 60 blocks, always against mercenaries) and two guards of its own. The radio menu sets what the '
        'post sends (balanced, fuel, ammunition) and whether you come back in there after dying.\n'
        'Reconnaissance: the base 500 blocks round it, each outpost 250 – the land and the enemy sites go onto the map.\n'
        'The motor pool, fuel point, ammunition point and airfield repair, refuel and re-arm vehicles standing there.\n'
        'The gates are sliding gates: right-click the gate and it glides into the post and out again. '
        'The drop arm swings up and down.\n'
        '“Post guards” sends soldiers to the towers and the gate booth. Every few days mercenaries attack while you '
        'are there – switch it on or off and pick the strength at the table. No monsters spawn inside the base. '
        'Attacks come from every side, often with a mortar team, snipers or as a pincer. Once an attack is beaten, a '
        'spoils crate (red smoke) stands where the attackers fell; their rifles often lie about, and abandoned vehicles '
        'are yours to take.\n'
        '“ALARM” at the table: siren, warning lights, every soldier to his battle station.\n'
        'The table has tabs: Build, Situation (a plan of the base and how it stands), Guard, Missions and Depot. '
        'Building takes from your inventory and from the depot.\n'
        '“Missions” at the table: four offers a day – raid a mercenary squad, secure a crash site, free a downed pilot, '
        'escort a convoy (two trucks drive while you are with them; an ambush past halfway), airdrop supplies (three '
        'packages from an aircraft, from 15 blocks up, to a cut-off patrol) and defend a village (be there before the '
        'mercenaries, 2-3 waves). One at a time, 2 days to do it, the target on the map, paid in emeralds (often with a blueprint).\n'
        'Engineers put blown-out blocks back – with material from the depot.\n'
        'Generators and fuel points need diesel from the tank farm; the refinery in the east annex makes more '
        '(biomass in the feed chests = more). The range counts rings and the group.\n'
        'Ammunition: the ammo store keeps a stock (see the table). Re-arming vehicles takes from it, and it tops up the '
        'ammunition crates in the store by itself. The ammunition factory in the east annex makes more every 10 '
        'seconds: 1 gunpowder + 1 metal (iron/copper ingots, raw metal, fired casings) = 6 points, up to 4 sets, with a little diesel. '
        'The raw materials go into the chests on the west wall; what is made is stored away by itself.\n'
        'Fixed defences (build menu): MG posts (front/back, on the flanks, at the airfield), anti-tank posts, close-in '
        'defence (shoots down mortar bombs and rockets) and air defence missiles (helicopters). On alarm they fire by '
        'themselves at mercenaries and their vehicles, otherwise at monsters up to 24 blocks before the base – never with '
        'one of ours in the way; they shoot through the chain-link fence. Ammunition from the store, diesel only while '
        'they have a target. You can sit down at one and take over. Destroyed posts are put up again by the engineers.\n'
        'Missile silo (east annex): build cruise missiles; at the launch console down in the control room, right-click '
        'with a missile in hand to load it. Right-click without one opens the map: right-click the target (200-8000 '
        'blocks), arm, LAUNCH. The door slides open, the missile climbs out of the shaft, flies low over the land and '
        'dives onto the target – the biggest blast in the arsenal. A launch takes 20 l of diesel.'),
    'manual.modernarms.ch.field': ('Im Feld', 'In the Field'),
    'manual.modernarms.ch.field.text': (
        'Leitfaden: Neue Spieler sehen oben links zehn kurze Ziele – Waffenbautisch, erste Waffe, Basis, Soldat, Fahrzeug, Auftrag, '
        'Außenposten. Jedes Ziel bringt eine kleine Belohnung per Funk. Ausblenden geht im Dienstbuch.\n'
        'Dienstbuch (Taste U): zählt Söldner, Kopftreffer, den weitesten Treffer, Aufträge, geräumte Lager, eroberte Stützpunkte, '
        'verteidigte Dörfer, abgewehrte Angriffe und die Strecke zu Fuß, gefahren und geflogen. Dafür gibt es 15 Auszeichnungen als Ordensspangen.\n'
        'Verbündete Dörfer: Wird ein Überfall auf ein Dorf abgewehrt, steht es zu euch. Drei Mann Miliz bewachen es (Verluste werden nach zwei Tagen ersetzt), '
        'die Dorfbewohner handeln günstiger, das Dorf meldet per Funk Söldner in seiner Nähe, und was es über die Gegend weiß (300 Blöcke), kommt auf die Karte.\n'
        'Kommandeure: Alle paar Tage zieht ein Söldner-Kommandeur mit vier Leibwächtern drei Tage lang durchs Land. Die Karte zeigt nur einen '
        'roten Kreis (150 Blöcke), alle fünf Minuten neu; erst aus der Nähe ist er genau zu sehen. Er hält viel aus. Fällt er: Smaragde, ein Bauplan, '
        'Granaten – und seine Unterlagen decken die Feindstellungen im Umkreis von 900 Blöcken auf.\n'
        'Aufklärungsauftrag: Drei Punkte, je 120–200 Blöcke auseinander, jeder von zwei, drei Söldnern bewacht. Einen Punkt mit dem Fernglas oder der '
        'Drohnenkamera markieren (bis 24 Blöcke daneben) oder mit der Drohne darüberfliegen. Jeder Punkt deckt die Stellungen ringsum auf.\n'
        'Wetter: An manchen Morgen liegt Nebel bis kurz nach Sonnenaufgang. Regen über Wüste und Tafelbergen ist ein Sandsturm – kaum Sicht, '
        'Drohnen werden abgetrieben und beschädigt.\n'
        'Nacht: Söldnerlager zünden Lagerfeuer an, die Wachen gehen weitere Runden und tragen Taschenlampen – man sieht sie von weitem, sie dich aber auch.\n'
        'Leben in der Basis: Soldaten, die du in der Basis stehen lässt (nicht auf Wache), haben einen Tagesablauf – um sechs Wecken, Antreten am Flaggenmast '
        'der Unterkunft, vormittags und nachmittags Dienst am Schießstand, an den Werkbänken des Fahrzeugparks oder im Aufenthaltsraum, mittags Essen, ab zehn '
        'Uhr abends Schlafen in den Stockbetten. Um sechs Uhr morgens und abends ist Wachwechsel: ein freier Soldat übernimmt jeden Posten. Ein Alarm beendet '
        'alles sofort. Wer sitzt oder schläft, heilt langsam.\n'
        'Lautsprecher: Steht die Stromversorgung, kommt an jeden zweiten Lichtmast ein Lautsprecher. Durchsagen (Wecken, Essen, Zapfenstreich, Wachwechsel) '
        'kommen mit Gong und Chatzeile; dazwischen läuft Musik (Rechtsklick schaltet einen Lautsprecher ab, Lautstärke: Regler „Musikblöcke“).\n'
        'Waffenlager: Ab und zu trägt ein Söldner einen Zettel. Rechtsklick liest ihn – Richtung, Entfernung, Landschaft – und trägt ein Suchgebiet auf der '
        'Karte ein. Unter dem Steinhaufen neben grober Erde liegt eine Kiste mit einer seltenen Waffe, Aufsatz, Smaragden, oft einem Bauplan.\n'
        'Ereignisse: Unterwegs meldet der Funk ab und zu einen Flugzeugabsturz (Rauchsäule, Kiste mit rotem Rauch, Plünderer), einen verlassenen Jeep oder ein '
        'Notsignal (ein abgeschnittener Soldat – Söldner in der Nähe ausschalten, dann schließt er sich dir an). Gelbe Marke auf der Karte; nach einem Tag ist es vorbei.\n'
        'Tauchen: Tauchmaske (klare Sicht), Sauerstoffflasche (sechs Minuten Luft, füllt sich an der Oberfläche) und Flossen (schnell im Wasser, langsam an Land). '
        'Auf dem Meeresgrund liegen Wracks – Hubschrauber, Patrouillenboote, Container – mit einer Kiste voller Beute.\n'
        'Spuren: Fußabdrücke in Sand, Schnee und Schlamm, Reifen- und Kettenspuren auf weichem Boden. Bei Schüssen fliehen Tiere und Vögel fliegen auf.\n'
        'Verlassene Anlagen: Selten stößt man auf eine verfallene Radarstation (Wiesen, Hügel, Taiga), eine Raketenstellung (Wüste, Steppe) oder einen '
        'U-Boot-Bunker (Küste). Oben streifen Plünderer herum, unten ist es dunkel – erst das Notstromaggregat (Rechtsklick) schaltet die Lampen wieder ein. '
        'In einem Büro liegt die Schlüsselkarte; sie öffnet die Tresortür (Rechtsklick mit der Karte). Im Tresor: seltene Waffen, Baupläne, Gold, Diamanten '
        'und Geheimakten – eine Akte deckt beim Lesen alle Stellungen und Anlagen im Umkreis von 1000 Blöcken auf. Die Karte zeigt Anlagen als grauen Turm, '
        'erkundete mit Haken.\n'
        'Waffenhändler: Alle paar Tage steht ein Händler im Anzug mit seinem Laster vor dem Haupttor der Basis (Durchsage, Funkspruch). Er verkauft gegen '
        'Smaragde, was man nicht bauen kann – fertige seltene Waffen, Zielfernrohre, Schalldämpfer, Triebwerke, Baupläne, C4, Schlüsselkarten, Akten, manchmal '
        'ein ganzes Fahrzeug gegen Smaragdblöcke. Jeder Besuch bringt andere Ware; nach einem Tag fährt er wieder.\n'
        'Einrichtung: Tarnnetz, Funkantenne, Feldbett, Klappstuhl (Rechtsklick: hinsetzen), Kartentisch (Rechtsklick: Militärkarte), Funktisch, Spind und '
        'Munitionskisten (Lager mit 27 Plätzen), Hinweisschilder (Rechtsklick wechselt das Bild) und Ölfässer (Rechtsklick wechselt die Farbe).\n'
        'Akustik: Schüsse und Explosionen hallen von Hängen und Gebäuden zurück – aus deren Richtung und mit Verzögerung; im Tal mehrfach, '
        'auf offenem Land kaum. In Hallen und Bunkern dröhnt es, hinter Wänden klingt es dumpf. Gewehrkugeln knallen scharf vorbei, langsame zischen.',
        "Guide: new players see ten short goals in the top left – gunsmith table, first gun, base, soldier, vehicle, mission, outpost. "
        "Each goal brings a small reward by radio. Hide it in the service record.\n"
        "Service record (key U): counts mercenaries, headshots, your longest kill, missions, cleared camps, bases taken, villages defended, "
        "attacks beaten off and the distance on foot, driven and flown. There are 15 decorations to earn as ribbons.\n"
        "Allied villages: beat off an attack on a village and it stands by you. Three militiamen guard it (losses are replaced after two days), "
        "the villagers trade cheaper, the village radios in mercenaries near it, and what it knows of the land round it (300 blocks) goes onto the map.\n"
        "Commanders: every few days a mercenary commander with four bodyguards moves through the land for three days. The map shows only a "
        "red circle (150 blocks), renewed every five minutes; only close up is he marked exactly. He takes a lot. When he falls: emeralds, a blueprint, "
        "grenades – and his papers give away the enemy sites within 900 blocks.\n"
        "Reconnaissance mission: three points, 120–200 blocks apart, each guarded by two or three mercenaries. Mark a point with binoculars or the "
        "drone camera (up to 24 blocks off) or fly the drone over it. Each point gives away the sites round it.\n"
        "Weather: some mornings there is fog until a while after sunrise. Rain over deserts and badlands is a sandstorm – hardly any sight, "
        "drones are blown off course and damaged.\n"
        "Night: mercenary camps light campfires, the guards walk wider rounds and carry flashlights – you see them from far off, but they see you too.\n"
        "Life in the base: soldiers left standing in the base (not on guard) keep a day – reveille at six, falling in at the barracks flag pole, duty at the "
        "range, the motor pool workbenches or in the day room in the morning and afternoon, lunch at noon, sleep in the bunks from ten at night. At six in "
        "the morning and evening the watch changes: a free soldier takes over each post. An alarm ends it all at once. Those sitting or sleeping heal slowly.\n"
        "Loudspeakers: once the power supply stands, every other floodlight mast gets a loudspeaker. Announcements (reveille, lunch, lights out, change of "
        "the watch) come with a chime and a chat line; in between music plays (right-click switches a speaker off; volume: the 'Jukebox/Note Blocks' slider).\n"
        "Weapons caches: now and then a mercenary carries a note. Right-click reads it – direction, distance, landscape – and marks a search area on the "
        "map. Under the cairn beside coarse dirt lies a box with a rare gun, an attachment, emeralds, often a blueprint.\n"
        "Events: out in the land the radio now and then reports a plane crash (smoke column, a crate with red smoke, scavengers), an abandoned jeep or a "
        "distress call (a cut-off soldier – take out the mercenaries near him, then he joins you). Yellow mark on the map; after a day it is over.\n"
        "Diving: diving mask (clear view), oxygen tank (six minutes of air, refills at the surface) and fins (fast in water, slow on land). On the sea bed "
        "lie wrecks – helicopters, patrol boats, containers – with a box full of loot.\n"
        "Tracks: footprints in sand, snow and mud, tyre and track marks on soft ground. At shots animals flee and birds fly up.\n"
        "Abandoned installations: now and then you come upon a decayed radar station (meadows, hills, taiga), a missile site (desert, savanna) or a "
        "submarine pen (coast). Scavengers roam above, below it is dark – only the emergency generator (right-click) brings the lamps back on. "
        "An office holds the keycard; it opens the vault door (right-click with the card). In the vault: rare guns, blueprints, gold, diamonds and "
        "secret files – reading one gives away every site and installation within 1000 blocks. The map shows installations as a grey tower, explored "
        "ones with a tick.\n"
        "Arms dealer: every few days a dealer in a suit parks his truck outside the main gate of the base (announcement, radio call). For emeralds he "
        "sells what cannot be built – finished rare guns, scopes, suppressors, jet engines, blueprints, C4, keycards, files, sometimes a whole vehicle "
        "for emerald blocks. Each visit brings other wares; after a day he drives off.\n"
        "Furniture: camo net, radio antenna, field cot, folding chair (right-click: sit), map table (right-click: military map), radio desk, locker and "
        "ammo boxes (storage with 27 slots), pictogram signs (right-click changes the picture) and oil drums (right-click changes the colour).\n"
        "Acoustics: shots and explosions echo back off slopes and buildings - from their direction and late; several times in a valley, "
        "hardly at all on open land. In halls and bunkers it booms, behind walls it sounds dull. Rifle rounds crack past, slow ones whiz."),
    'manual.modernarms.ch.flags': ('Flaggenpunkte', 'Flag Points'),
    'manual.modernarms.ch.flags.text': (
        'Stell einen Flaggenmast auf. Wer allein im Umkreis von 8 Blöcken steht, hisst seine Flagge – mehr Leute geht schneller, '
        'stehen beide Seiten dort, ist der Punkt umkämpft.\n'
        'Ein gehaltener Punkt dient nach Rechtsklick als Wiedereinstieg nach dem Tod.\n'
        'Aber Vorsicht: Söldner kommen in Wellen, um ihn zurückzuholen.',
        'Put up a flagpole. Whoever stands alone within 8 blocks raises their flag – more people go faster; '
        'with both sides there the point is contested.\n'
        'Right-click a point you hold to respawn there after death.\n'
        'But beware: mercenaries come back in waves to retake it.'),
    'manual.modernarms.ch.tips': ('Tipps', 'Tips'),
    'manual.modernarms.ch.tips.text': (
        '• Hocken und kurze Feuerstöße schlagen Dauerfeuer aus der Hüfte – liegend trifft man am besten.\n'
        '• Unter Beschuss (dunkler Bildrand) streut die Waffe: hinlegen oder Deckung suchen.\n'
        '• Über offenes Gelände? Erst eine Rauchgranate – durch den Rauch sieht dich keiner.\n'
        '• Um Ecken lehnen statt hinaustreten: nur Kopf und Waffe zeigen sich.\n'
        '• Ein Helm rettet Leben – Scharfschützen zielen auf den Kopf.\n'
        '• Verbände immer dabei haben.\n'
        '• Leer im Feindfahrzeug? Rein damit – du erbeutest es.\n'
        '• Ein Pionier hinter den Panzern hält sie im Gefecht.\n'
        '• Den Funker mit Abstand zum Ziel aufstellen: Er ruft nie Feuer auf die eigenen Leute.\n'
        '• Nachts: Nachtsicht an, Waffenlicht aus.\n'
        '• Zu schwer oder zu leicht? Esc → „Modern Arms: Schwierigkeit“: oben Entspannt, Normal oder Schwer, darunter sechs Seiten '
        'mit allen Regeln – Schaden, Gegner, Basis, Ressourcen (Baukosten, Lohn, Preise, Sprit), Nationen, Welt. Goldene Werte setzt '
        'die Schwierigkeit. Speichern gilt sofort; auf einem Server darf das nur ein Operator.',
        '• Crouching and short bursts beat spraying from the hip – lying flat is best of all.\n'
        '• Under fire (dark screen edges) your aim shakes: go prone or find cover.\n'
        '• Crossing open ground? Throw smoke first – nobody sees you through it.\n'
        '• Lean round corners instead of stepping out: only your head and gun show.\n'
        '• A helmet saves lives – snipers go for the head.\n'
        '• Always carry bandages.\n'
        '• Enemy vehicle empty? Get in – you capture it.\n'
        '• An engineer behind the tanks keeps them in the fight.\n'
        '• Keep the radio operator well away from the target: he never calls fire on his own side.\n'
        '• At night: night vision on, weapon light off.\n'
        '• Too hard or too easy? Esc → "Modern Arms: Difficulty": Relaxed, Normal or Hard at the top, below it six pages with '
        'every rule – damage, enemies, base, resources (building costs, pay, prices, fuel), nations, world. Gold values are set by '
        'the difficulty. Saving takes effect at once; on a server only an operator may do it.'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in MANUAL.items():
        L[k] = de if code == 'de_de' else en
        if k.startswith('manual.modernarms.ch.') and k.endswith('.text'):
            L[k] = with_pictures(k[len('manual.modernarms.ch.'):-len('.text')], L[k])
    write(f'assets/{MOD}/lang/{code}.json', L)


# ---------------------------------------------------------------- infantry: prone, lean, suppression
INFANTRY = {
    'key.modernarms.prone': ('Hinlegen / aufstehen', 'Go prone / get up'),
    'key.modernarms.lean': ('Lehnen (mit links/rechts)', 'Lean (with left/right)'),
    'effect.modernarms.suppressed': ('Niedergehalten', 'Suppressed'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in INFANTRY.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- logistics: ammunition crate
shaped('ammo_crate', ['PIP', 'GSG', 'PPP'], {'P': '#minecraft:planks', 'I': I, 'G': G, 'S': M('frag_grenade')}, M('ammo_crate'))
write('data/minecraft/tags/block/mineable/axe.json', {'replace': False, 'values': [M('gunsmith_table'), M('supply_crate'), M('barracks'), M('ammo_crate')]})
LOGISTICS = {
    'block.modernarms.ammo_crate': ('Munitionskiste', 'Ammunition Crate'),
    'tooltip.modernarms.ammo_crate.stock': ('Vorrat: %s / %s', 'Stock: %s / %s'),
    'tooltip.modernarms.ammo_crate.use': ('Rechtsklick: Munition für jede Waffe dabei + eine Granate · Schwarzpulver füllt nach · '
                                          'Soldaten daneben holen sich Granaten und Raketen',
                                          'Right-click: rounds for every gun you carry + a grenade · Gunpowder refills it · '
                                          'Soldiers next to it take grenades and rockets'),
    'message.modernarms.ammo_crate.taken': ('Aufmunitioniert – Vorrat %s / %s', 'Resupplied – stock %s / %s'),
    'message.modernarms.ammo_crate.full': ('Du hast genug dabei (Vorrat %s)', 'You carry enough already (stock %s)'),
    'message.modernarms.ammo_crate.empty': ('Die Kiste ist leer – Schwarzpulver füllt sie wieder', 'The crate is empty – gunpowder refills it'),
    'message.modernarms.ammo_crate.stocked': ('Vorrat %s / %s', 'Stock %s / %s'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in LOGISTICS.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- logistics: supply truck
shaped('supply_truck', ['CAC', 'XEX', 'WZW'], {'C': 'minecraft:chest', 'A': M('ammo_crate'), 'X': X, 'E': M('engine'), 'W': M('wheel'), 'Z': ZA},
       M('supply_truck'))
SUPPLY = {
    'item.modernarms.supply_truck': ('Versorgungs-LKW', 'Supply Truck'),
    'entity.modernarms.supply_truck': ('Versorgungs-LKW', 'Supply Truck'),
    'message.modernarms.supply.stop': ('Erst anhalten – die Ladung öffnet nur im Stand', 'Stop first – the load only opens standing still'),
    'message.modernarms.supply.open': ('Ladung offen – Vorrat %s / %s', 'Load open – stock %s / %s'),
    'message.modernarms.supply.closed': ('Ladung verschlossen – Vorrat %s / %s', 'Load closed – stock %s / %s'),
    'message.modernarms.supply.taken': ('Vom Versorgungs-LKW aufmunitioniert – Vorrat %s / %s', 'Resupplied from the supply truck – stock %s / %s'),
    'message.modernarms.supply.stocked': ('Versorgungs-LKW: Vorrat %s / %s', 'Supply truck: stock %s / %s'),
    'hud.modernarms.supply.open': ('Versorgung OFFEN  %s / %s', 'Supplies OPEN  %s / %s'),
    'hud.modernarms.supply.closed': ('Versorgung zu  %s / %s  (H öffnet im Stand)', 'Supplies closed  %s / %s  (H opens when stopped)'),
    'tooltip.modernarms.supply_truck': ('Fahrende Munitionskiste: H öffnet die Ladung im Stand – Spieler, Soldaten und Fahrzeuge in 8 Blöcken '
                                        'bekommen Munition, Granaten, Raketen, Diesel und Nebel. Schwarzpulver oder Munitionskisten füllen nach.',
                                        'An ammunition crate on wheels: H opens the load when stopped – players, soldiers and vehicles within 8 blocks '
                                        'get rounds, grenades, rockets, diesel and smoke. Gunpowder or ammunition crates refill it.'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in SUPPLY.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- explosives: C4, detonator, anti-tank mine
shaped('c4', ['STS', 'GRG'], {'S': 'minecraft:slime_ball', 'T': 'minecraft:tnt', 'G': 'minecraft:gunpowder', 'R': 'minecraft:redstone'},
       M('c4'), 2)
shaped('detonator', [' L ', 'IRI', 'IBI'], {'L': 'minecraft:lightning_rod', 'I': I, 'R': 'minecraft:redstone', 'B': 'minecraft:stone_button'},
       M('detonator'))
shaped('at_mine', ['IPI', 'TTT', 'III'], {'I': I, 'P': 'minecraft:heavy_weighted_pressure_plate', 'T': 'minecraft:tnt'}, M('at_mine'))
write(f'data/{MOD}/loot_table/blocks/at_mine.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('at_mine')}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
EXPLOSIVES = {
    'item.modernarms.c4': ('C4-Sprengladung', 'C4 Charge'),
    'entity.modernarms.c4': ('C4-Ladung', 'C4 Charge'),
    'item.modernarms.detonator': ('Funkzünder', 'Radio Detonator'),
    'block.modernarms.at_mine': ('Panzermine', 'Anti-Tank Mine'),
    'tooltip.modernarms.c4': ('Rechtsklick: an Block oder Fahrzeug kleben · Funkzünder löst aus · Linksklick nimmt sie ab',
                              'Right-click: stick to a block or vehicle · the radio detonator sets it off · left click takes it off'),
    'tooltip.modernarms.detonator': ('Rechtsklick: zündet alle deine C4-Ladungen in %s Blöcken',
                                     'Right-click: fires all your C4 charges within %s blocks'),
    'message.modernarms.c4.placed': ('Ladung angebracht – der Funkzünder löst sie aus', 'Charge placed – the radio detonator sets it off'),
    'message.modernarms.c4.aim': ('Ziel auf die Wanne des Fahrzeugs', 'Aim at the vehicle\'s hull'),
    'message.modernarms.detonator.none': ('Keine eigene Ladung in Reichweite', 'None of your charges in range'),
    'message.modernarms.detonator.fired': ('%s Ladung(en) gezündet', '%s charge(s) fired'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in EXPLOSIVES.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- parachute
shaped('parachute', ['WWW', 'SLS'], {'W': '#minecraft:wool', 'S': 'minecraft:string', 'L': 'minecraft:leather'}, M('parachute'))
CHUTE = {
    'item.modernarms.parachute': ('Fallschirm', 'Parachute'),
    'tooltip.modernarms.parachute': ('Im Inventar: Leertaste im freien Fall öffnet ihn · gleitet in Blickrichtung · erlaubt den Sprung aus dem Hubschrauber',
                                     'In your inventory: the jump key opens it in free fall · glides where you look · lets you jump out of a helicopter'),
    'message.modernarms.parachute.jump': ('Abgesprungen – Leertaste öffnet den Fallschirm', 'Out you go – the jump key opens your parachute'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in CHUTE.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- base building (Stützpunkt)
shaped('fob_planner', ['PMP', 'PIP', 'PCP'], {'P': 'minecraft:paper', 'M': 'minecraft:map', 'I': I, 'C': 'minecraft:compass'}, M('fob_planner'))
shaped('chain_link_fence', ['NIN', 'NIN'], {'N': N, 'I': I}, M('chain_link_fence'), 12)
shaped('chain_link_fence_top', ['WWW', 'CCC'], {'W': M('barbed_wire'), 'C': M('chain_link_fence')}, M('chain_link_fence_top'), 3)
shaped('hesco_barrier', ['NFN', 'SSS', 'NFN'], {'N': N, 'F': '#minecraft:wool', 'S': '#c:sands'}, M('hesco_barrier'), 4)
shaped('corrugated_metal', ['II', 'II'], {'I': I}, M('corrugated_metal'), 8)
shapeless('olive_metal', [M('corrugated_metal')] * 4 + ['minecraft:green_dye'], M('olive_metal'), 4)
for b in ('corrugated_metal', 'olive_metal'):
    shaped(b + '_slab', ['MMM'], {'M': M(b)}, M(b + '_slab'), 6)
    shaped(b + '_stairs', ['M  ', 'MM ', 'MMM'], {'M': M(b)}, M(b + '_stairs'), 4)
shapeless('asphalt', ['minecraft:gravel', 'minecraft:gravel', 'minecraft:gravel', '#minecraft:coals'], M('asphalt'), 3)
shapeless('asphalt_line', [M('asphalt'), 'minecraft:white_dye'], M('asphalt_line'))
shapeless('concrete_plate', ['minecraft:smooth_stone', 'minecraft:smooth_stone', 'minecraft:gravel', 'minecraft:gravel'],
          M('concrete_plate'), 4)
shaped('paving_stones', ['SS', 'SS'], {'S': 'minecraft:stone_bricks'}, M('paving_stones'), 4)
shaped('plywood', ['SS', 'SS'], {'S': '#minecraft:wooden_slabs'}, M('plywood'), 2)
shaped('situation_board', ['PPP', 'PMP'], {'P': 'minecraft:paper', 'M': M('plywood')}, M('situation_board'))
shaped('fob_command', ['PMP', 'S S'], {'P': 'minecraft:paper', 'M': 'minecraft:map', 'S': '#minecraft:wooden_slabs'}, M('fob_command'))
shaped('t_wall_base', ['C', 'C', 'S'], {'C': 'minecraft:smooth_stone', 'S': 'minecraft:stone_slab'}, M('t_wall_base'), 2)
shaped('t_wall', ['C', 'C'], {'C': 'minecraft:smooth_stone'}, M('t_wall'), 2)
shaped('boom_barrier', ['RER', ' I '], {'R': 'minecraft:red_dye', 'E': 'minecraft:end_rod', 'I': I}, M('boom_barrier'))
shaped('floodlight', ['IGI', ' I '], {'I': I, 'G': 'minecraft:glowstone'}, M('floodlight'))
shaped('generator', ['OFO', 'OPO', 'III'], {'O': M('olive_metal'), 'F': 'minecraft:furnace', 'P': 'minecraft:piston', 'I': I},
       M('generator'))
shaped('sliding_gate', ['OPO', 'FRF', 'OIO'], {'O': M('olive_metal'), 'P': 'minecraft:piston', 'F': M('chain_link_fence'),
                                               'R': 'minecraft:redstone', 'I': I}, M('sliding_gate'))
shaped('gate_housing', ['OFO', 'O O', 'OIO'], {'O': M('olive_metal'), 'F': M('chain_link_fence'), 'I': I}, M('gate_housing'))
shaped('fuel_pump', ['RGR', 'RBR', 'III'], {'R': 'minecraft:red_dye', 'G': 'minecraft:glass_pane', 'B': 'minecraft:bucket',
                                         'I': I}, M('fuel_pump'))
shaped('range_target', ['PWP', 'WBW', 'PWP'], {'P': 'minecraft:paper', 'W': 'minecraft:white_wool', 'B': 'minecraft:black_dye'},
       M('range_target'), 2)
shaped('pipe', ['I', 'I', 'I'], {'I': I}, M('pipe'), 6)
shaped('warning_light', [' G ', 'ODO'], {'G': 'minecraft:glowstone_dust', 'O': 'minecraft:orange_stained_glass',
                                         'D': 'minecraft:redstone'}, M('warning_light'))
shaped('siren', ['III', 'NRN', ' I '], {'I': I, 'N': 'minecraft:note_block', 'R': 'minecraft:redstone'}, M('siren'))
shaped('loudspeaker', [' II', 'NRI', ' II'], {'I': I, 'N': 'minecraft:note_block', 'R': 'minecraft:redstone'}, M('loudspeaker'))
shaped('diving_mask', ['LLL', 'GIG', ' K '], {'L': 'minecraft:leather', 'G': 'minecraft:glass_pane', 'I': I, 'K': 'minecraft:dried_kelp'},
       M('diving_mask'), group='gear')
shaped('oxygen_tank', [' N ', 'IBI', 'IGI'], {'N': 'minecraft:iron_nugget', 'I': I, 'B': 'minecraft:bucket', 'G': 'minecraft:gold_ingot'},
       M('oxygen_tank'), group='gear')
shaped('swim_fins', ['K K', 'L L', 'D D'], {'K': 'minecraft:dried_kelp', 'L': 'minecraft:leather', 'D': 'minecraft:yellow_dye'},
       M('swim_fins'), group='gear')
shaped('chain_link_gate', ['IFI', 'IFI'], {'I': I, 'F': M('chain_link_fence')}, M('chain_link_gate'), 2)
shaped('vehicle_terminal', ['IGI', 'IRI', 'OOO'], {'I': I, 'G': 'minecraft:glass_pane', 'R': 'minecraft:redstone',
                                                   'O': M('olive_metal')}, M('vehicle_terminal'))
shaped('outpost_radio', ['IGI', 'IRI', 'OOO'], {'I': I, 'G': 'minecraft:glass_pane', 'R': 'minecraft:lightning_rod',
                                                'O': M('olive_metal')}, M('outpost_radio'))
shaped('outpost_planner', ['PMP', 'PBP', 'PCP'], {'P': 'minecraft:paper', 'M': 'minecraft:map', 'B': 'minecraft:iron_block',
                                                  'C': 'minecraft:compass'}, M('outpost_planner'))
FOB_SIMPLE = ['chain_link_fence', 'chain_link_fence_top', 'hesco_barrier', 'corrugated_metal', 'corrugated_metal_stairs',
              'olive_metal', 'olive_metal_stairs', 'asphalt', 'asphalt_line', 'plywood', 'situation_board', 'fob_command',
              't_wall', 't_wall_base', 'chain_link_gate', 'vehicle_terminal', 'concrete_plate', 'paving_stones', 'boom_barrier',
              'floodlight', 'generator', 'sliding_gate', 'gate_housing', 'fuel_pump', 'range_target', 'pipe', 'warning_light',
              'siren', 'outpost_radio', 'loudspeaker']
for b in FOB_SIMPLE:
    write(f'data/{MOD}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{
        'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M(b)}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
for b in ('corrugated_metal_slab', 'olive_metal_slab'):
    write(f'data/{MOD}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{
        'type': 'minecraft:item', 'name': M(b), 'functions': [{'function': 'minecraft:set_count', 'add': False, 'count': 2,
        'conditions': [{'condition': 'minecraft:block_state_property', 'block': M(b), 'properties': {'type': 'double'}}]},
        {'function': 'minecraft:explosion_decay'}]}]}]})


def merge_tag(path, values):
    full = os.path.join(ROOT, path)
    cur = []
    if os.path.exists(full):
        with open(full, encoding='utf-8') as f:
            cur = json.load(f).get('values', [])
    write(path, {'replace': False, 'values': cur + [v for v in values if v not in cur]})


merge_tag('data/minecraft/tags/block/mineable/pickaxe.json', [M(b) for b in (
    'chain_link_fence', 'chain_link_fence_top', 'corrugated_metal', 'corrugated_metal_slab', 'corrugated_metal_stairs',
    'olive_metal', 'olive_metal_slab', 'olive_metal_stairs', 'asphalt', 'asphalt_line', 't_wall', 't_wall_base',
    'chain_link_gate', 'vehicle_terminal', 'concrete_plate', 'paving_stones', 'boom_barrier', 'floodlight', 'generator',
    'sliding_gate', 'gate_housing', 'gate_leaf', 'boom_arm', 'fuel_pump', 'pipe', 'warning_light', 'siren', 'outpost_radio', 'loudspeaker')])
merge_tag('data/minecraft/tags/block/mineable/shovel.json', [M('hesco_barrier')])
merge_tag('data/minecraft/tags/block/mineable/axe.json', [M('plywood'), M('situation_board'), M('fob_command'), M('range_target')])
merge_tag('data/minecraft/tags/block/slabs.json', [M('corrugated_metal_slab'), M('olive_metal_slab')])
merge_tag('data/minecraft/tags/block/stairs.json', [M('corrugated_metal_stairs'), M('olive_metal_stairs')])
merge_tag('data/minecraft/tags/item/slabs.json', [M('corrugated_metal_slab'), M('olive_metal_slab')])
merge_tag('data/minecraft/tags/item/stairs.json', [M('corrugated_metal_stairs'), M('olive_metal_stairs')])
FOB = {
    'item.modernarms.fob_planner': ('Stützpunkt-Planer', 'Base Planner'),
    'tooltip.modernarms.fob_planner': ('Dort stehen, wo das Haupttor hin soll, in die Basis schauen und Rechtsklick: vermisst das '
                                       'Gelände und zeigt die Umrisse. Nochmals Rechtsklick an derselben Stelle gründet den Stützpunkt. '
                                       'Schleichen + Rechtsklick bricht ab.',
                                       'Stand where the main gate is to go, look into the base and right-click: surveys the ground and '
                                       'shows the outline. Right-click again on the same spot to found the base. Sneak + right-click cancels.'),
    'block.modernarms.chain_link_fence': ('Maschendrahtzaun', 'Chain-Link Fence'),
    'block.modernarms.chain_link_fence_top': ('Maschendrahtzaun mit Stacheldraht', 'Chain-Link Fence with Barbed Wire'),
    'block.modernarms.hesco_barrier': ('HESCO-Barriere', 'HESCO Barrier'),
    'block.modernarms.corrugated_metal': ('Wellblech', 'Corrugated Metal'),
    'block.modernarms.corrugated_metal_slab': ('Wellblechstufe', 'Corrugated Metal Slab'),
    'block.modernarms.corrugated_metal_stairs': ('Wellblechtreppe', 'Corrugated Metal Stairs'),
    'block.modernarms.olive_metal': ('Olivgrünes Wellblech', 'Olive Corrugated Metal'),
    'block.modernarms.olive_metal_slab': ('Olivgrüne Wellblechstufe', 'Olive Corrugated Metal Slab'),
    'block.modernarms.olive_metal_stairs': ('Olivgrüne Wellblechtreppe', 'Olive Corrugated Metal Stairs'),
    'block.modernarms.asphalt': ('Asphalt', 'Asphalt'),
    'block.modernarms.asphalt_line': ('Asphalt mit Markierung', 'Asphalt with Marking'),
    'block.modernarms.plywood': ('Sperrholz', 'Plywood'),
    'block.modernarms.situation_board': ('Lagekarte', 'Situation Map'),
    'block.modernarms.fob_command': ('Lagetisch', 'Situation Table'),
    'message.modernarms.fob.overworld': ('Einen Stützpunkt kannst du nur in der Oberwelt gründen', 'A base can only be founded in the Overworld'),
    'message.modernarms.fob.cancelled': ('Planung abgebrochen', 'Planning cancelled'),
    'message.modernarms.fob.exists': ('Es gibt schon einen Stützpunkt (bei %s, %s)', 'There is a base already (at %s, %s)'),
    'message.modernarms.fob.busy': ('Der Stützpunkt bei %s, %s wird gerade gebaut', 'The base at %s, %s is being built'),
    'message.modernarms.fob.surveying': ('Gelände wird vermessen …', 'Surveying the ground …'),
    'message.modernarms.fob.expired': ('Vermessung verfallen – Planer erneut benutzen', 'Survey expired – use the planner again'),
    'message.modernarms.fob.report': ('Vermessung: Basishöhe Y=%s · %s Blöcke abtragen, %s auffüllen · größter Höhenunterschied %s · Wasser %s %%. '
                                      'Grün: Zaunlinie, gelb: Flugfeld (später), weiß: Übergang ins Gelände.',
                                      'Survey: base level Y=%s · %s blocks to cut, %s to fill · largest height change %s · water %s %%. '
                                      'Green: fence line, yellow: airfield (later), white: blended into the terrain.'),
    'message.modernarms.fob.confirm': ('Nochmals Rechtsklick an derselben Stelle (gleiche Blickrichtung): Stützpunkt gründen. '
                                       'Woanders hinstellen oder drehen: neu vermessen. Schleichen + Rechtsklick: abbrechen.',
                                       'Right-click again on the same spot (same direction): found the base. Move or turn to survey '
                                       'somewhere else. Sneak + right-click: cancel.'),
    'message.modernarms.fob.water': ('Zu viel Wasser im Baugebiet (%s %%) – such dir trockeneres Gelände',
                                     'Too much water on the site (%s %%) – find drier ground'),
    'message.modernarms.fob.founding': ('Stützpunkt wird gegründet: Pioniere planieren das Gelände, danach entstehen Zaun, Tor und Gefechtsstand',
                                        'Founding the base: engineers level the ground, then the fence, the gate and the command post go up'),
    'message.modernarms.fob.progress_level': ('Stützpunkt: Gelände wird planiert … %s %%', 'Base: levelling the ground … %s %%'),
    'message.modernarms.fob.progress_build': ('Stützpunkt: Aufbau … %s %%', 'Base: building … %s %%'),
    'message.modernarms.fob.founded': ('Stützpunkt gegründet! Der Lagetisch im Gefechtsstand zeigt den Stand.',
                                       'Base founded! The situation table in the command post shows its state.'),
    'message.modernarms.fob.none': ('Noch kein Stützpunkt – gründe einen mit dem Stützpunkt-Planer', 'No base yet – found one with the base planner'),
    'block.modernarms.t_wall': ('T-Wall (Betonschutzwand)', 'T-Wall (Concrete Blast Wall)'),
    'block.modernarms.t_wall_base': ('T-Wall mit Fuß', 'T-Wall Base'),
    'message.modernarms.fob.built': ('%s gebaut!', '%s built!'),
    'message.modernarms.fob.too_poor': ('Dafür fehlt dir Material', 'You are short of materials for that'),
    'screen.modernarms.fob': ('Lagetisch – Bauplanung', 'Situation Table – Construction'),
    'screen.modernarms.fob.none': ('Noch kein Stützpunkt gegründet', 'No base founded yet'),
    'screen.modernarms.fob.busy': ('Pioniere sind noch bei der Arbeit …', 'The engineers are still at work …'),
    'screen.modernarms.fob.state': ('Stützpunkt auf Y=%s · bezahlt wird aus Inventar und Nachschublager',
                                    'Base at Y=%s · paid from your inventory and the depot'),
    'screen.modernarms.fob.build': ('Bauen', 'Build'),
    'screen.modernarms.fob.built': ('Steht', 'Built'),
    'screen.modernarms.fob.renew': ('Erneuern', 'Renew'),
    'screen.modernarms.fob.renew.tip': ('Baut das Gebäude neu auf: repariert Schäden und bringt es auf den neuesten Plan. Kostet die Hälfte, Kisteninhalt bleibt erhalten.',
                                        'Puts the building up anew: repairs damage and brings it to the latest plan. Costs half; what is in the chests is kept.'),
    'screen.modernarms.fob.locked': ('Gesperrt', 'Locked'),
    'screen.modernarms.fob.planned': ('In Planung', 'Planned'),
    'screen.modernarms.fob.cost': ('%s: %s von %s', '%s: %s of %s'),
    'screen.modernarms.fob.help': ('Gebaut wird auf dem Bauplatz des Masterplans – sofort, sobald bezahlt',
                                   'Built on its plot of the master plan – at once, as soon as it is paid'),
    'fob.modernarms.building.motor_pool': ('Fahrzeughalle', 'Motor Pool'),
    'fob.modernarms.building.motor_pool.desc': ('3 Hallen, Fahrzeug-Terminal: leichte Fahrzeuge bauen, aufrüsten',
                                                '3 bays, vehicle terminal: build light vehicles, fit upgrades'),
    'fob.modernarms.building.barracks': ('Unterkunft', 'Barracks'),
    'fob.modernarms.building.barracks.desc': ('Rekrutierung, Schlafsaal, Aufenthaltsraum – +4 Soldaten',
                                              'Recruiting office, sleeping bay, day room – +4 soldiers'),
    'fob.modernarms.building.depot': ('Nachschublager', 'Supply Depot'),
    'fob.modernarms.building.depot.desc': ('Lagerhalle mit Regalen, Tankstelle mit Zapfsäulen, Container',
                                           'Warehouse with racks, fuel point with pumps, containers'),
    'fob.modernarms.building.medical': ('Sanitätsstation', 'Aid Station'),
    'fob.modernarms.building.medical.desc': ('Krankenstation mit Betten, Weg zu den Landeplätzen (MEDEVAC)',
                                             'Ward with beds, a path to the helipads (MEDEVAC)'),
    'fob.modernarms.building.helipads_2': ('Wartungsstand Hubschrauber', 'Helicopter Maintenance Stand'),
    'fob.modernarms.building.helipads_2.desc': ('Werkzeugcontainer, Arbeitsgerüst und Bodenstromgerät an beiden Landeplätzen – sie reparieren die Hubschrauber jetzt auch',
                                                'Tool containers, work stands and a ground power unit at both pads – they now repair the helicopters too'),
    'fob.modernarms.building.helipads': ('Hubschrauberlandeplätze', 'Helipads'),
    'fob.modernarms.building.helipads.desc': ('Zwei Landeplätze, Flugbetrieb-Hütte mit Terminal: Hubschrauber bauen',
                                              'Two pads, operations hut with a terminal: build helicopters'),
    'fob.modernarms.building.ammo': ('Munitionslager', 'Ammunition Point'),
    'fob.modernarms.building.ammo.desc': ('Zwei Betonbunker voller Munitionskisten hinter HESCO-Wällen und T-Walls',
                                          'Two concrete bunkers full of ammunition crates behind HESCO walls and T-walls'),
    'fob.modernarms.building.airfield': ('Flugfeld', 'Airfield'),
    'fob.modernarms.building.airfield.desc': ('Wird planiert: Startbahn 175 × 15, 4 Hangars, Vorfeld, Tower – Flugzeuge bauen',
                                              'Levelled first: runway 175 × 15, 4 shelters, stands, tower – build aircraft'),
    'block.modernarms.chain_link_gate': ('Maschendrahttor', 'Chain-Link Gate'),
    'block.modernarms.boom_barrier': ('Schranke', 'Drop-Arm Barrier'),
    'block.modernarms.floodlight': ('Flutlicht', 'Floodlight'),
    'block.modernarms.generator': ('Stromaggregat', 'Generator Set'),
    'block.modernarms.concrete_plate': ('Betonplatte', 'Concrete Road Plate'),
    'block.modernarms.paving_stones': ('Pflastersteine', 'Paving Stones'),
    'fob.modernarms.building.airfield_2': ('Flugfeld Stufe 2', 'Airfield Level 2'),
    'fob.modernarms.building.airfield_2.desc': ('Gespiegelt hinter der Bahn: 4 Hangars, 2 Abstellflächen, Rollweg',
                                                'Mirrored beyond the runway: 4 shelters, 2 stands, a taxiway'),
    'screen.modernarms.workshop.air2': ('Flugfeld Stufe 2 · Flugzeuge und V-22', 'Airfield level 2 · aeroplanes and the V-22'),
    'block.modernarms.vehicle_terminal': ('Fahrzeug-Terminal', 'Vehicle Terminal'),
    'fob.modernarms.building.motor_pool_2': ('Fahrzeughalle Stufe 2', 'Motor Pool Level 2'),
    'fob.modernarms.building.motor_pool_2.desc': ('5 Hallen, Brückenkran – baut auch Panzer und schwere Fahrzeuge',
                                                  '5 bays, overhead crane – builds tanks and heavy vehicles too'),
    'fob.modernarms.building.barracks_2': ('Unterkunft Stufe 2', 'Barracks Level 2'),
    'fob.modernarms.building.barracks_2.desc': ('Drittes Stockwerk mit Schlafsaal – noch einmal +4 Soldaten',
                                                'Third storey with a sleeping bay – another +4 soldiers'),
    'screen.modernarms.workshop': ('Fahrzeug-Terminal', 'Vehicle Terminal'),
    'screen.modernarms.workshop.motor1': ('Fahrzeughalle Stufe 1 · leichte Fahrzeuge', 'Motor pool level 1 · light vehicles'),
    'screen.modernarms.workshop.motor2': ('Fahrzeughalle Stufe 2 · alle Bodenfahrzeuge', 'Motor pool level 2 · all ground vehicles'),
    'screen.modernarms.workshop.heli1': ('Hubschrauberlandeplätze · Hubschrauber', 'Helipads · helicopters'),
    'screen.modernarms.workshop.air1': ('Flugfeld · Flugzeuge und V-22', 'Airfield · aeroplanes and the V-22'),
    'screen.modernarms.workshop.spot0': ('Abstellplatz %s', 'Lot %s'),
    'screen.modernarms.workshop.spot1': ('Halle %s', 'Bay %s'),
    'screen.modernarms.workshop.spot2': ('Landeplatz %s', 'Pad %s'),
    'screen.modernarms.workshop.spot3': ('Hangar %s', 'Shelter %s'),
    'screen.modernarms.workshop.spot4': ('Vorfeld %s', 'Stand %s'),
    'screen.modernarms.workshop.spot5': ('Fahrzeugpark %s', 'Vehicle park %s'),
    'screen.modernarms.workshop.crate': ('Verladen', 'Load up'),
    'message.modernarms.fob.service.repair': ('Reparatur … Zustand %s %%, Tank %s %%', 'Repairing … hull %s %%, tank %s %%'),
    'message.modernarms.fob.service.fuel': ('Tanken … Zustand %s %%, Tank %s %%', 'Refuelling … hull %s %%, tank %s %%'),
    'message.modernarms.fob.service.arm': ('Aufmunitionieren … Zustand %s %%, Tank %s %%', 'Re-arming … hull %s %%, tank %s %%'),
    'message.modernarms.fob.service.repair_fuel': ('Reparatur + Tanken … Zustand %s %%, Tank %s %%', 'Repairing + refuelling … hull %s %%, tank %s %%'),
    'message.modernarms.fob.service.repair_arm': ('Reparatur + Aufmunitionieren … Zustand %s %%, Tank %s %%', 'Repairing + re-arming … hull %s %%, tank %s %%'),
    'message.modernarms.fob.service.fuel_arm': ('Tanken + Aufmunitionieren … Zustand %s %%, Tank %s %%', 'Refuelling + re-arming … hull %s %%, tank %s %%'),
    'message.modernarms.fob.service.repair_fuel_arm': ('Reparatur + Tanken + Aufmunitionieren … Zustand %s %%, Tank %s %%', 'Repairing + refuelling + re-arming … hull %s %%, tank %s %%'),
    'screen.modernarms.fob.guards': ('Wachen: %s von %s Posten besetzt', 'Guards: %s of %s posts manned'),
    'screen.modernarms.fob.guards.send': ('Wachen aufstellen', 'Post guards'),
    'screen.modernarms.fob.guards.recall': ('Abziehen', 'Stand down'),
    'message.modernarms.fob.guard.guards': ('%s Soldaten auf Wache geschickt', '%s soldiers sent to guard posts'),
    'message.modernarms.fob.guard.recall': ('%s Wachen abgezogen – sie folgen dir wieder', '%s guards stood down - they follow you again'),
    'message.modernarms.fob.guard.shut': ('Torwache: Feind am Tor – Haupttor geschlossen', 'Gate guard: enemy at the gate - main gate shut'),
    'message.modernarms.fob.guard.open': ('Torwache: Lage ruhig – Haupttor wieder offen', 'Gate guard: all quiet - main gate open again'),
    'event.modernarms.base_attack': ('Angriff auf die Basis', 'Attack on the base'),
    'event.modernarms.base_attack.pincer': ('Zangenangriff! Eine zweite Gruppe kommt von %s.', 'Pincer attack! A second group is coming from the %s.'),
    'event.modernarms.base_attack.mortar': ('Mörserfeuer! Ein Mörsertrupp hat sich im %s eingegraben – schalte ihn aus.',
                                            'Mortar fire! A mortar team has dug in to the %s – take it out.'),
    'event.modernarms.base_attack.snipers': ('Achtung, Scharfschützen auf den Höhen im %s!', 'Watch out, snipers on the high ground to the %s!'),
    'event.modernarms.base_attack.heli': ('Feindlicher Kampfhubschrauber im Anflug! Flugabwehr besetzen!', 'Enemy attack helicopter inbound! Man the air defence!'),
    'event.modernarms.base_attack.start': ('Funk: Feindkräfte im Anmarsch aus %s – %s Mann zu Fuß, %s Fahrzeuge!',
                                           'Radio: enemy forces approaching from the %s - %s on foot, %s vehicles!'),
    'event.modernarms.base_attack.victory': ('Der Angriff auf die Basis wurde abgewehrt.', 'The attack on the base has been beaten off.'),
    'event.modernarms.base_attack.loot': ('Die Angreifer haben Beute zurückgelassen: Kiste bei %s / %s / %s (roter Rauch).',
                                          'The attackers left spoils behind: a crate at %s / %s / %s (red smoke).'),
    'fob.modernarms.dir.north': ('Norden', 'north'),
    'fob.modernarms.dir.east': ('Osten', 'east'),
    'fob.modernarms.dir.south': ('Süden', 'south'),
    'fob.modernarms.dir.west': ('Westen', 'west'),
    'message.modernarms.fob.service.heal': ('Sanitätsstation: Du wirst versorgt', 'Aid station: you are being treated'),
    'message.modernarms.workshop.crated': ('%s ist verladen und liegt im Inventar – auf Wasser setzen (Rechtsklick)',
                                           '%s is loaded up and in your inventory – put it on water (right-click)'),
    'fob.modernarms.building.power': ('Stromversorgung', 'Power Supply'),
    'fob.modernarms.building.power.desc': ('Generatorhof hinter der Sanität, Flutlichtmasten an Toren, Kreuzungen, Park, Landeplätzen, Vorfeld',
                                           'Generator yard behind the aid station, floodlight masts at gates, crossroads, park, helipads, apron'),
    'fob.modernarms.building.retrofit': ('Basis nachrüsten', 'Retrofit the Base'),
    'fob.modernarms.building.retrofit.desc': ('Für ältere Basen: Betonwege, Torflügel am Haupttor, funktionierende Schranke',
                                              'For older bases: concrete roads, main gate leaves, a working drop arm'),
    'fob.modernarms.building.retrofit_2': ('Basis nachrüsten: Tore', 'Retrofit the Base: Gates'),
    'fob.modernarms.building.retrofit_2.desc': ('Für ältere Basen: Schiebetore vorn und hinten, Schranke, die hoch- und runterschwenkt',
                                                'For older bases: sliding gates front and back, a drop arm that swings up and down'),
    'block.modernarms.sliding_gate': ('Schiebetor-Antrieb', 'Sliding Gate Drive'),
    'block.modernarms.gate_housing': ('Schiebetor-Gehäuse', 'Sliding Gate Housing'),
    'block.modernarms.gate_leaf': ('Schiebetor', 'Sliding Gate'),
    'block.modernarms.boom_arm': ('Schlagbaum', 'Barrier Arm'),
    'block.modernarms.fuel_pump': ('Zapfsäule', 'Diesel Pump'),
    'block.modernarms.range_target': ('Ringscheibe', 'Ring Target'),
    'block.modernarms.pipe': ('Stahlrohr', 'Steel Pipe'),
    'block.modernarms.warning_light': ('Rundumleuchte', 'Rotating Warning Light'),
    'block.modernarms.siren': ('Alarmsirene', 'Alarm Siren'),
    'fob.modernarms.building.retrofit_3': ('Basis nachrüsten: Alarm', 'Retrofit the Base: Alarm'),
    'fob.modernarms.building.retrofit_3.desc': ('Für ältere Basen: Sirene, Rundumleuchten an den Toren, Zapfsäulen, Asphalt vors Munitionslager',
                                                'For older bases: siren, warning lights on the gates, diesel pumps, asphalt into the ammo store'),
    'fob.modernarms.building.range': ('Schießstand', 'Shooting Range'),
    'fob.modernarms.building.range.desc': ('Wird planiert (Ostbereich): 5 Bahnen mit Ringscheiben auf 10, 25, 50, 75 und 100 m, Trefferanzeige',
                                           'Levelled first (east annex): 5 lanes with ring targets at 10, 25, 50, 75 and 100 m, hit display'),
    'fob.modernarms.building.refinery': ('Raffinerie', 'Refinery'),
    'fob.modernarms.building.refinery.desc': ('Wird planiert (Ostbereich): Ölpumpen, Kolonnen, Tanklager, Fackel, Verladestation – macht Diesel für Basis und Fahrzeuge',
                                              'Levelled first (east annex): oil wells, columns, tank farm, flare, loading rack – makes diesel for the base and vehicles'),
    'fob.modernarms.building.factory': ('Munitionsfabrik', 'Ammunition Factory'),
    'fob.modernarms.building.factory.desc': ('Ostbereich: macht über Zeit Munition aus Schwarzpulver + Metall, lagert sie selbst im Munitionslager ein',
                                             'East annex: makes ammunition over time out of gunpowder + metal and stores it in the ammo store itself'),
    'fob.modernarms.building.defense_mg': ('MG-Stellungen', 'MG Posts'),
    'fob.modernarms.building.defense_mg.desc': ('4 Waffenstationen mit schwerem MG auf erhöhten Feuerplattformen vorn und hinten – bei Alarm gegen Söldner und leichte Fahrzeuge, sonst gegen Monster vor der Basis',
                                                '4 remote weapon stations with a heavy MG on raised firing platforms front and back – on alarm against mercenaries and light vehicles, otherwise against monsters before the base'),
    'fob.modernarms.building.defense_flank': ('MG-Stellungen an den Flanken', 'Flank MG Posts'),
    'fob.modernarms.building.defense_flank.desc': ('4 weitere Waffenstationen am West- und Ostzaun – decken Fahrzeugpark und Ostbereich',
                                                   '4 more weapon stations on the west and east fence – cover the vehicle park and the east annex'),
    'fob.modernarms.building.defense_airfield': ('MG-Stellungen am Flugfeld', 'Airfield MG Posts'),
    'fob.modernarms.building.defense_airfield.desc': ('2 Waffenstationen beiderseits der Startbahn (nach dem Flugfeld)',
                                                      '2 weapon stations either side of the runway (after the airfield)'),
    'fob.modernarms.building.defense_cram': ('Nahbereichsabwehr', 'Close-in Defence'),
    'fob.modernarms.building.defense_cram.desc': ('2 Abwehrkanonen mit Radar (braucht Strom): schießen anfliegende Mörsergranaten und Raketen ab, dazu fliegende Monster',
                                                  '2 radar-guided defence guns (needs power): shoot incoming mortar bombs and rockets out of the air, and flying monsters'),
    'fob.modernarms.building.defense_sam': ('Flugabwehr-Raketenbatterie', 'Air Defence Battery'),
    'fob.modernarms.building.defense_sam.desc': ('2 Raketenwerfer an der Rückseite (braucht Strom): nur gegen feindliche Hubschrauber, langsames Nachladen',
                                                 '2 missile launchers at the back (needs power): only against enemy helicopters, slow to reload'),
    'fob.modernarms.building.defense_at': ('Panzerabwehrstellungen', 'Anti-tank Posts'),
    'fob.modernarms.building.defense_at.desc': ('2 Lenkflugkörper-Stellungen auf erhöhten Feuerplattformen an den Seiten: gegen feindliche Fahrzeuge',
                                                '2 guided-missile posts on raised firing platforms on the flanks: against enemy vehicles'),
    'message.modernarms.defense.fixed': ('Fest verbaut – gehört zur Basis', 'Built in – part of the base'),
    'message.modernarms.defense.rebuilt': ('Die Pioniere haben eine Stellung wieder aufgebaut: %s', 'The engineers have put a post up again: %s'),
    'screen.modernarms.fob.defense': ('Verteidigung: %s von %s Stellungen einsatzbereit', 'Defences: %s of %s posts ready'),
    'message.modernarms.fob.ammo.empty': ('Munitionslager leer – Munitionsfabrik bauen und mit Schwarzpulver + Metall beschicken',
                                          'Ammo store empty – build the ammunition factory and feed it gunpowder + metal'),
    'screen.modernarms.fob.ammo': ('Munition: %s / %s (+%s in Kisten)', 'Ammo: %s / %s (+%s in crates)'),
    'screen.modernarms.fob.ammo.off': ('Munition: frei (Einstellungen)', 'Ammo: free (settings)'),
    'screen.modernarms.fob.factory.none': (' · Nachschub von daheim', ' · supplies from home'),
    'screen.modernarms.fob.factory.running': (' · Fabrik läuft', ' · factory running'),
    'screen.modernarms.fob.factory.no_powder': (' · Fabrik: Schwarzpulver fehlt', ' · factory: no gunpowder'),
    'screen.modernarms.fob.factory.no_metal': (' · Fabrik: Metall fehlt', ' · factory: no metal'),
    'screen.modernarms.fob.factory.no_diesel': (' · Fabrik: kein Diesel', ' · factory: no diesel'),
    'screen.modernarms.fob.factory.full': (' · Lager voll', ' · store full'),
    'message.modernarms.fob.fuel.empty': ('Tanklager leer – Raffinerie bauen oder Kanister einfüllen', 'Tank farm empty – build the refinery or pour in jerry cans'),
    'message.modernarms.fob.fuel.filled': ('Kanister: +%s L (%s/%s L) · Tanklager: %s L', 'Jerry can: +%s L (%s/%s L) · tank farm: %s L'),
    'message.modernarms.fob.fuel.can_empty': ('Der Kanister ist leer', 'The jerry can is empty'),
    'message.modernarms.fob.fuel.full': ('Das Tanklager ist voll', 'The tank farm is full'),
    'message.modernarms.fob.fuel.poured': ('%s L ins Tanklager gefüllt · jetzt %s / %s L', '%s L poured into the tank farm · now %s / %s L'),
    'message.modernarms.fob.fuel.no_base': ('Keine Basis – kein Tanklager', 'No base – no tank farm'),
    'message.modernarms.fob.fuel.off': ('Diesel ist in den Einstellungen ausgeschaltet – alles läuft ohne', 'Diesel is off in the settings – everything runs without'),
    'message.modernarms.fob.fuel.status': ('Tanklager: %s / %s L Diesel (Kanister: Rechtsklick füllen, Schleichen + Rechtsklick einfüllen)',
                                           'Tank farm: %s / %s L diesel (jerry can: right-click to fill, sneak + right-click to pour in)'),
    'message.modernarms.fob.fuel.status_refinery': ('Tanklager: %s / %s L Diesel · Raffinerie läuft (Biomasse in die Beschickungskisten = mehr)',
                                                    'Tank farm: %s / %s L diesel · refinery running (biomass in the feed chests = more)'),
    'message.modernarms.fob.fuel.dry': ('Stromversorgung: Diesel alle – die Generatoren stehen, das Flutlicht bleibt aus!',
                                        'Power supply: out of diesel – the generators stop, the floodlights stay off!'),
    'message.modernarms.fob.repair.done': ('Pioniere: Schäden behoben (%s Blöcke wieder aufgebaut).',
                                           'Engineers: damage mended (%s blocks put back).'),
    'message.modernarms.fob.repair.short': ('Pioniere: Im Depot fehlt Material – %s (oder Ersatz: Bruchstein, Bretter, Glas).',
                                            'Engineers: the depot is short of material – %s (or stock: cobblestone, planks, glass).'),
    'message.modernarms.fob.repair.no_depot': ('Pioniere: Ohne Depot kein Material für die Reparatur (%s).',
                                               'Engineers: no depot, no material for repairs (%s).'),
    'screen.modernarms.fob.damage': ('Schäden: %s Blöcke · Pioniere: %s', 'Damage: %s blocks · engineers: %s'),
    'screen.modernarms.fob.diesel': ('Diesel: %s / %s L', 'Diesel: %s / %s L'),
    'screen.modernarms.fob.diesel.refinery': ('Diesel: %s / %s L · Raffinerie läuft', 'Diesel: %s / %s L · refinery running'),
    'screen.modernarms.fob.diesel.off': ('Diesel: aus (Einstellungen)', 'Diesel: off (settings)'),
    'screen.modernarms.fob.missions': ('Aufträge', 'Missions'),
    'screen.modernarms.fob.missions.busy': ('Auftrag ▶', 'Mission ▶'),
    'screen.modernarms.missions': ('Aufträge', 'Missions'),
    'screen.modernarms.missions.title': ('AUFTRÄGE · erledigt: %s', 'MISSIONS · completed: %s'),
    'screen.modernarms.missions.accept': ('Annehmen', 'Accept'),
    'screen.modernarms.missions.abandon': ('Abbrechen', 'Abandon'),
    'screen.modernarms.missions.back': ('Zurück', 'Back'),
    'screen.modernarms.missions.none': ('Keine Aufträge – morgen gibt es neue.', 'No missions – there will be new ones tomorrow.'),
    'screen.modernarms.missions.after': ('Neue Angebote gibt es, sobald dieser Auftrag erledigt ist.', 'New offers come once this mission is over.'),
    'screen.modernarms.fob.tab.build': ('Bauen', 'Build'),
    'screen.modernarms.fob.tab.situation': ('Lage', 'Situation'),
    'screen.modernarms.fob.tab.guard': ('Wache', 'Guard'),
    'screen.modernarms.fob.tab.missions': ('Aufträge', 'Missions'),
    'screen.modernarms.fob.tab.depot': ('Lager', 'Depot'),
    'screen.modernarms.fob.title.build': ('Lagetisch – Bauplanung', 'Situation Table – Construction'),
    'screen.modernarms.fob.title.situation': ('Lagetisch – Lageplan', 'Situation Table – Situation'),
    'screen.modernarms.fob.title.guard': ('Lagetisch – Wache und Alarm', 'Situation Table – Guard and Alarm'),
    'screen.modernarms.fob.title.missions': ('Lagetisch – Aufträge', 'Situation Table – Missions'),
    'screen.modernarms.fob.title.depot': ('Lagetisch – Nachschublager', 'Situation Table – Depot'),
    'screen.modernarms.fob.legend.built': ('gebaut', 'built'),
    'screen.modernarms.fob.legend.buildable': ('baubar', 'can be built'),
    'screen.modernarms.fob.legend.planned': ('geplant', 'planned'),
    'screen.modernarms.fob.legend.guard': ('Wache', 'guard'),
    'screen.modernarms.fob.legend.post': ('Stellung', 'post'),
    'screen.modernarms.fob.legend.you': ('du', 'you'),
    'screen.modernarms.fob.alarm.state_on': ('ALARM – alle auf Gefechtsstation', 'ALARM – everyone at battle stations'),
    'screen.modernarms.fob.alarm.state_off': ('Kein Alarm', 'No alarm'),
    'screen.modernarms.fob.guard.help1': ('Wachen: deine Soldaten besetzen die Posten der Basis (Türme, Tor, Kampfstände).', "Guards: your soldiers man the base's posts (towers, gate, fighting positions)."),
    'screen.modernarms.fob.guard.help2': ('Angriffe kommen nur, während du in der Basis bist; die Stärke wächst mit der Basis.', 'Attacks only come while you are in the base; their strength grows with it.'),
    'screen.modernarms.fob.guard.help3': ('Alarm: Sirene, Rundumleuchten, alle Soldaten auf ihre Gefechtsstationen.', 'Alarm: siren, beacons, all soldiers to their battle stations.'),
    'screen.modernarms.fob.depot.none': ('Noch kein Nachschublager gebaut – gebaut wird nur aus dem Inventar.', 'No depot built yet – building takes from your inventory only.'),
    'screen.modernarms.fob.depot.help': ('Was hier liegt, nimmt das Bauen mit, wenn es dir im Inventar fehlt.', 'Building takes what you do not carry from here.'),
    'screen.modernarms.fob.depot.empty': ('Die Kisten und Fässer des Lagers sind leer.', "The depot's chests and barrels are empty."),
    'screen.modernarms.fob.depot.item': ('%s: %s im Lager', '%s: %s in the depot'),
    'message.modernarms.fob.from_depot': ('%s Teile aus dem Nachschublager genommen.', 'Took %s items from the depot.'),
    'screen.modernarms.missions.active': ('Laufender Auftrag: %s', 'Mission under way: %s'),
    'screen.modernarms.missions.where': ('%s Blöcke %s · X %s / Z %s', '%s blocks %s · X %s / Z %s'),
    'screen.modernarms.missions.enemy': ('Feind: ~%s Söldner', 'Enemy: ~%s mercenaries'),
    'screen.modernarms.missions.pay': ('Lohn: %s Smaragde', 'Pay: %s emeralds'),
    'screen.modernarms.missions.pay_bp': ('Lohn: %s Smaragde + Bauplan', 'Pay: %s emeralds + blueprint'),
    'screen.modernarms.missions.days': ('Zeit: noch %s Tage', 'Time left: %s days'),
    'screen.modernarms.missions.phase.approach': ('Zum Zielgebiet vorrücken (auf der Karte markiert).', 'Move to the target area (marked on the map).'),
    'screen.modernarms.missions.phase.fight': ('Feindkontakt – noch %s Gegner.', 'Contact – %s enemies left.'),
    'screen.modernarms.missions.phase.crate': ('Gebiet frei – zur Kiste am Wrack gehen.', 'Area clear – go to the crate at the wreck.'),
    'screen.modernarms.missions.phase.free': ('Gebiet frei – zum Piloten gehen und ihn befreien.', 'Area clear – go to the pilot and free them.'),
    'screen.modernarms.missions.phase.escort': ('Den Piloten lebend in die Basis bringen.', 'Bring the pilot back into the base alive.'),
    'screen.modernarms.dir.n': ('N', 'N'), 'screen.modernarms.dir.ne': ('NO', 'NE'), 'screen.modernarms.dir.e': ('O', 'E'),
    'screen.modernarms.dir.se': ('SO', 'SE'), 'screen.modernarms.dir.s': ('S', 'S'), 'screen.modernarms.dir.sw': ('SW', 'SW'),
    'screen.modernarms.dir.w': ('W', 'W'), 'screen.modernarms.dir.nw': ('NW', 'NW'),
    'mission.modernarms.camp': ('Söldnertrupp ausheben', 'Raid a mercenary squad'),
    'mission.modernarms.camp.desc': ('Ein Söldnertrupp hat sich draußen eingenistet. Ausschalten.', 'A mercenary squad has dug in out there. Take it out.'),
    'mission.modernarms.crash': ('Absturzstelle sichern', 'Secure the crash site'),
    'mission.modernarms.crash.desc': ('Versorgungshubschrauber abgestürzt – Söldner plündern das Wrack.', 'A supply helicopter went down – mercenaries loot the wreck.'),
    'mission.modernarms.rescue': ('Piloten bergen', 'Rescue the pilot'),
    'mission.modernarms.rescue.desc': ('Abgeschossener Pilot in Söldnerhand – befreien, zurückbringen.', 'A downed pilot held by mercenaries – free them, bring them back.'),
    'entity.modernarms.pilot': ('Pilot', 'Pilot'),
    'message.modernarms.mission.accepted': ('Auftrag angenommen: %s – Zielgebiet X %s / Z %s (auf der Karte markiert).', 'Mission accepted: %s – target area X %s / Z %s (marked on the map).'),
    'message.modernarms.mission.done': ('Auftrag erfüllt: %s – %s Smaragde erhalten.', 'Mission complete: %s – %s emeralds received.'),
    'message.modernarms.mission.freed': ('Pilot befreit! Er folgt dir – bring ihn in die Basis.', 'Pilot freed! They follow you – bring them to the base.'),
    'message.modernarms.mission.pilot_lost': ('Der Pilot ist gefallen. Auftrag gescheitert.', 'The pilot is dead. Mission failed.'),
    'message.modernarms.mission.timeout': ('Die Zeit ist abgelaufen. Auftrag gescheitert.', 'Time is up. Mission failed.'),
    'message.modernarms.mission.abandoned': ('Auftrag abgebrochen.', 'Mission abandoned.'),
    'screen.modernarms.fob.alarm.on': ('ALARM auslösen', 'Sound the ALARM'),
    'screen.modernarms.fob.alarm.off': ('Entwarnung', 'All clear'),
    'screen.modernarms.fob.alarm.tip': ('Sirene, Rundumleuchten und alle Soldaten der Basis auf ihre Gefechtsstationen (Türme, Torwache, Kampfstände). Bei einem Angriff geht der Alarm von selbst los und endet danach.',
                                        'Siren, warning lights and every soldier of the base to the battle stations (towers, gates, fighting positions). An attack sounds it by itself and it ends afterwards.'),
    'message.modernarms.fob.alarm.on': ('ALARM! Alle Mann auf Gefechtsstation!', 'ALARM! All hands to battle stations!'),
    'message.modernarms.fob.alarm.off': ('Entwarnung – die Soldaten kehren zurück.', 'All clear – the soldiers return.'),
    'message.modernarms.fob.guard.shut_back': ('Wache hinteres Tor: Feind in Sicht – Tor bleibt zu', 'Back gate guard: enemy in sight – the gate stays shut'),
    'message.modernarms.range.hit': ('Treffer: %s · %s m · Schuss %s/%s · %s Ringe', 'Hit: %s · %s m · shot %s/%s · %s rings'),
    'message.modernarms.range.series': ('Serie: %s von %s Ringen · Streukreis %s cm · %s s · %s m', 'Series: %s of %s rings · group %s cm · %s s · %s m'),
    'screen.modernarms.fob.attacks.on': ('Angriffe: An', 'Attacks: On'),
    'screen.modernarms.fob.attacks.off': ('Angriffe: Aus', 'Attacks: Off'),
    'screen.modernarms.fob.attacks.tip': ('Ob Söldner ab und zu deine Basis angreifen – nur, während du dort bist (sonst wartet der Angriff, bis du kommst). Gilt für die ganze Welt, wie in den Einstellungen.',
                                          'Whether mercenaries now and then attack your base (only while you are there). For the whole world, as in the settings.'),
    'screen.modernarms.fob.intensity': ('Stärke: %s', 'Strength: %s'),
    'screen.modernarms.fob.intensity.tip': ('Wie stark die Angriffe sind: mehr Söldner und früher Fahrzeuge. Sie wachsen weiter mit der Basis.',
                                            'How strong the attacks are: more mercenaries and vehicles sooner. They still grow with the base.'),
    'screen.modernarms.fob.attacks.none': ('Keine Angriffe', 'No attacks'),
    'screen.modernarms.fob.attacks.soon': ('Angriff: ab morgen', 'Attack: from tomorrow'),
    'screen.modernarms.fob.attacks.next': ('Angriff in ~%s Tagen', 'Attack in ~%s days'),
    'message.modernarms.fob.attacks.on': ('Angriffe auf die Basis: an, Stärke %s', 'Attacks on the base: on, strength %s'),
    'message.modernarms.fob.attacks.off': ('Angriffe auf die Basis: aus (Stärke %s)', 'Attacks on the base: off (strength %s)'),
    'fob.modernarms.intensity.light': ('Leicht', 'Light'),
    'fob.modernarms.intensity.normal': ('Normal', 'Normal'),
    'fob.modernarms.intensity.heavy': ('Stark', 'Heavy'),
    'fob.modernarms.intensity.extreme': ('Extrem', 'Extreme'),
    'message.modernarms.gate.opening': ('Tor öffnet …', 'Gate opening …'),
    'message.modernarms.gate.closing': ('Tor schließt …', 'Gate closing …'),
    'message.modernarms.barrier.length': ('Schlagbaum: %s Blöcke lang', 'Barrier arm: %s blocks long'),
    'fob.modernarms.building.vehicle_park': ('Fahrzeugpark', 'Vehicle Park'),
    'fob.modernarms.building.vehicle_park.desc': ('Wird planiert: Anbau neben der Fahrzeughalle, 12 überdachte Stellplätze',
                                                  'Levelled first: annex beside the motor pool, 12 roofed stalls'),
    'screen.modernarms.workshop.too_big': ('Zu groß', 'Too big'),
    'message.modernarms.workshop.too_big': ('Dafür ist hier kein Platz groß genug', 'No place here is big enough for that'),
    'message.modernarms.fob.levelling': ('%s: Pioniere vermessen und planieren das Gelände, danach wird gebaut. Der Kern bleibt, wie er ist.',
                                         '%s: engineers survey and level the ground, then it is built. The camp stays as it is.'),
    'screen.modernarms.workshop.tab_build': ('Bauen', 'Build'),
    'screen.modernarms.workshop.tab_upgrade': ('Aufrüsten', 'Upgrade'),
    'screen.modernarms.workshop.build': ('Bauen', 'Build'),
    'screen.modernarms.workshop.needs_hall2': ('Halle Stufe 2', 'Needs level 2'),
    'screen.modernarms.workshop.fit': ('Einbauen', 'Fit'),
    'screen.modernarms.workshop.fitted': ('Eingebaut', 'Fitted'),
    'screen.modernarms.workshop.kit_in_bag': ('Bausatz im Inventar – wird verwendet', 'Kit in your inventory – will be used'),
    'screen.modernarms.workshop.empty': ('Kein Fahrzeug auf den Stellplätzen hier – stell eins ab',
                                         'No vehicle on the places here – park one'),
    'screen.modernarms.workshop.vehicle': ('%s: %s  (%s/%s)', '%s: %s  (%s/%s)'),
    'screen.modernarms.workshop.help_build': ('Gleiche Teile wie im Rezept – steht sofort auf dem ersten freien Platz, in den es passt',
                                              'Same parts as the recipe – stands at once on the first free place it fits'),
    'screen.modernarms.workshop.help_upgrade': ('Fahrzeug auf einen Stellplatz hier stellen – verbraucht Bausatz oder Teile',
                                                'Park a vehicle on a place here – uses the kit or its parts'),
    'message.modernarms.workshop.no_hall': ('Dieses Terminal gehört zu keinem gebauten Gebäude des Stützpunkts',
                                            'This terminal belongs to no building of the base'),
    'message.modernarms.workshop.needs_level': ('Dafür braucht es die Fahrzeughalle Stufe 2', 'That needs the motor pool level 2'),
    'message.modernarms.workshop.full': ('Alle passenden Stellplätze belegt – fahr erst ein Fahrzeug weg',
                                         'Every place it fits is taken – move a vehicle away first'),
    'message.modernarms.workshop.built': ('%s steht bereit: %s', '%s is ready: %s'),
    'message.modernarms.fob.status': ('Stützpunkt auf Höhe Y=%s · fertige Bauabschnitte: %s · Kaserne, Fahrzeughalle und Flugfeld folgen',
                                      'Base at Y=%s · finished stages: %s · barracks, motor pool and airfield to follow'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in FOB.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- missile silo (cruise missile)
shaped('cruise_missile', ['PCP', 'TTT', 'TJT'], {'P': M('armor_plate'), 'C': 'minecraft:comparator', 'T': 'minecraft:tnt',
                                                 'J': M('jet_engine')}, M('cruise_missile'), group='ammo')
write(f'assets/{MOD}/models/item/cruise_missile.json', {'parent': 'minecraft:item/generated',
                                                       'textures': {'layer0': f'{MOD}:item/cruise_missile'}})
shaped('launch_console', ['IGI', 'RCR', 'OOO'], {'I': I, 'G': 'minecraft:glass_pane', 'R': 'minecraft:redstone',
                                                 'C': 'minecraft:comparator', 'O': M('olive_metal')}, M('launch_console'))
write(f'data/{MOD}/loot_table/blocks/launch_console.json', {'type': 'minecraft:block', 'pools': [{
    'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M('launch_console')}],
    'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
merge_tag('data/minecraft/tags/block/mineable/pickaxe.json', [M('launch_console'), M('silo_hatch'), M('silo_pad')])
merge_tag(f'data/{MOD}/tags/block/bulletproof.json', [M('silo_lid'), M('silo_hatch'), M('silo_pad')])
with open(os.path.join(ROOT, f'assets/{MOD}/sounds.json'), encoding='utf-8') as f:
    sounds = json.load(f)
for name, files, sub, dist in (('silo_launch', ['silo/launch'], 'silo_launch', 384), ('silo_klaxon', ['silo/klaxon'], 'silo_klaxon', 128),
                               ('silo_hatch', ['silo/hatch'], 'silo_hatch', 48), ('cruise_engine', ['silo/engine'], 'cruise_engine', 128),
                               ('cruise_impact', ['silo/impact'], 'cruise_impact', 400), ('cruise_far', ['silo/far'], 'cruise_far', 64)):
    sounds[name] = {'subtitle': f'subtitles.{MOD}.{sub}',
                    'sounds': [{'name': f'{MOD}:{f_}', 'attenuation_distance': dist} for f_ in files]}
    if dist > 300:
        sounds[name]['sounds'][0]['stream'] = True
write(f'assets/{MOD}/sounds.json', sounds)
SILO = {
    'item.modernarms.cruise_missile': ('Marschflugkörper', 'Cruise Missile'),
    'entity.modernarms.cruise_missile': ('Marschflugkörper', 'Cruise Missile'),
    'tooltip.modernarms.cruise_missile': ('Für das Raketensilo: in die Hand nehmen, Rechtsklick auf das Startpult',
                                          'For the missile silo: hold it and right-click the launch console'),
    'tooltip.modernarms.cruise_missile.range': ('Reichweite %s–%s Blöcke · sehr große Sprengladung', 'Range %s–%s blocks · very large warhead'),
    'block.modernarms.launch_console': ('Startpult', 'Launch Console'),
    'block.modernarms.silo_lid': ('Silodeckel', 'Silo Door'),
    'block.modernarms.silo_hatch': ('Silodeckel-Antrieb', 'Silo Door Drive'),
    'block.modernarms.silo_pad': ('Startgestell', 'Launch Stand'),
    'fob.modernarms.building.silo': ('Raketensilo', 'Missile Silo'),
    'fob.modernarms.building.silo.desc': ('Ostbereich: unterirdisches Silo für einen Marschflugkörper (bis 8000 Blöcke), Startpult mit Karte, eigene MG-Stellung',
                                          'East annex: underground silo for one cruise missile (up to 8000 blocks), launch console with map, its own MG post'),
    'screen.modernarms.silo': ('Feuerleitstand – Raketensilo', 'Fire Control – Missile Silo'),
    'screen.modernarms.silo.panel': ('MARSCHFLUGKÖRPER', 'CRUISE MISSILE'),
    'screen.modernarms.silo.nosilo': ('Kein Raketensilo in der Nähe dieses Pults', 'No missile silo near this console'),
    'screen.modernarms.silo.missile': ('Rakete:', 'Missile:'),
    'screen.modernarms.silo.missile.yes': ('geladen', 'loaded'),
    'screen.modernarms.silo.missile.no': ('keine', 'none'),
    'screen.modernarms.silo.door': ('Deckel:', 'Door:'),
    'screen.modernarms.silo.door.0': ('geschlossen', 'shut'),
    'screen.modernarms.silo.door.1': ('fährt …', 'moving …'),
    'screen.modernarms.silo.door.2': ('offen', 'open'),
    'screen.modernarms.silo.state': ('Stand:', 'State:'),
    'screen.modernarms.silo.phase.idle': ('bereit', 'ready'),
    'screen.modernarms.silo.phase.opening': ('Startsequenz', 'launch sequence'),
    'screen.modernarms.silo.phase.ignition': ('Zündung', 'ignition'),
    'screen.modernarms.silo.phase.away': ('gestartet', 'away'),
    'screen.modernarms.silo.pick': ('Rechtsklick auf die Karte setzt das Ziel', 'Right-click the map to set the target'),
    'screen.modernarms.silo.target': ('Ziel:', 'Target:'),
    'screen.modernarms.silo.distance': ('Entfernung:', 'Distance:'),
    'screen.modernarms.silo.time': ('Flugzeit:', 'Flight time:'),
    'screen.modernarms.silo.close': ('Zu nah – Mindestentfernung unterschritten', 'Too close – inside the least range'),
    'screen.modernarms.silo.far': ('Außer Reichweite', 'Out of range'),
    'screen.modernarms.silo.range': ('Reichweite %s–%s m', 'Range %s–%s m'),
    'screen.modernarms.silo.diesel': ('Start: %s l Diesel', 'Launch: %s l diesel'),
    'screen.modernarms.silo.take': ('Kartenziel übernehmen', 'Use map target'),
    'screen.modernarms.silo.arm': ('Startfreigabe', 'Arm'),
    'screen.modernarms.silo.launch': ('STARTEN', 'LAUNCH'),
    'screen.modernarms.silo.abort': ('Start abbrechen', 'Abort launch'),
    'screen.modernarms.silo.armed': ('SCHARF – %s s', 'ARMED – %s s'),
    'message.modernarms.silo.none': ('Kein Raketensilo in der Nähe', 'No missile silo nearby'),
    'message.modernarms.silo.full': ('Es steht schon eine Rakete im Silo', 'There is a missile in the silo already'),
    'message.modernarms.silo.loaded': ('Marschflugkörper geladen – das Silo ist startbereit', 'Cruise missile loaded – the silo is ready'),
    'message.modernarms.silo.busy': ('Das Silo startet gerade', 'The silo is launching'),
    'message.modernarms.silo.empty': ('Keine Rakete im Silo', 'No missile in the silo'),
    'message.modernarms.silo.close': ('Ziel zu nah (mindestens 200 Blöcke)', 'Target too close (at least 200 blocks)'),
    'message.modernarms.silo.far': ('Ziel außer Reichweite (höchstens 8000 Blöcke)', 'Target out of range (8000 blocks at most)'),
    'message.modernarms.silo.door': ('Der Silodeckel ist beschädigt – Silo am Lagetisch erneuern', 'The silo door is damaged – renew the silo at the table'),
    'message.modernarms.silo.diesel': ('Zu wenig Diesel für den Start (20 l)', 'Not enough diesel for the launch (20 l)'),
    'message.modernarms.silo.sequence': ('Startsequenz läuft – Deckel öffnet, Ziel %s / %s', 'Launch sequence running – door opening, target %s / %s'),
    'message.modernarms.silo.launched': ('Marschflugkörper gestartet: Ziel %s / %s, %s m, Einschlag in etwa %s s',
                                         'Cruise missile away: target %s / %s, %s m, impact in about %s s'),
    'message.modernarms.silo.aborted': ('Start abgebrochen – der Deckel schließt', 'Launch aborted – the door is closing'),
    'message.modernarms.silo.impact': ('Einschlag bestätigt bei %s / %s (%s m von dir)', 'Impact confirmed at %s / %s (%s m from you)'),
    'subtitles.modernarms.silo_launch': ('Rakete startet aus dem Silo', 'Missile launches from the silo'),
    'subtitles.modernarms.silo_klaxon': ('Startwarnung', 'Launch warning horn'),
    'subtitles.modernarms.silo_hatch': ('Silodeckel fährt', 'Silo door moves'),
    'subtitles.modernarms.cruise_engine': ('Marschflugkörper fliegt vorbei', 'Cruise missile flies past'),
    'subtitles.modernarms.cruise_impact': ('Gewaltige Explosion', 'Huge explosion'),
    'subtitles.modernarms.cruise_far': ('Ferne Explosion', 'Distant explosion'),
}
# ---------------------------------------------------------------- outposts and the map's enemy sites
OUTPOSTS = {
    'item.modernarms.outpost_planner': ('Außenposten-Planer', 'Outpost Planner'),
    'tooltip.modernarms.outpost_planner': ('Dort stehen, wo die Zufahrt hin soll, hineinschauen, Rechtsklick: vermessen; nochmal: bauen. '
                                           'Mindestens 300 Blöcke von der Basis, 200 von anderen Außenposten. Schleichen + Rechtsklick: abbrechen',
                                           'Stand where the entrance is to go, look in, right-click: survey; again: build. At least 300 blocks '
                                           'from the base, 200 from other outposts. Sneak + right-click: cancel'),
    'block.modernarms.outpost_radio': ('Funkgerät (Außenposten)', 'Outpost Radio'),
    'outpost.modernarms.name.n': ('Außenposten Nord%s', 'Outpost North%s'),
    'outpost.modernarms.name.ne': ('Außenposten Nordost%s', 'Outpost North-East%s'),
    'outpost.modernarms.name.e': ('Außenposten Ost%s', 'Outpost East%s'),
    'outpost.modernarms.name.se': ('Außenposten Südost%s', 'Outpost South-East%s'),
    'outpost.modernarms.name.s': ('Außenposten Süd%s', 'Outpost South%s'),
    'outpost.modernarms.name.sw': ('Außenposten Südwest%s', 'Outpost South-West%s'),
    'outpost.modernarms.name.w': ('Außenposten West%s', 'Outpost West%s'),
    'outpost.modernarms.name.nw': ('Außenposten Nordwest%s', 'Outpost North-West%s'),
    'outpost.modernarms.state.levelling': ('wird planiert', 'being levelled'),
    'outpost.modernarms.state.building': ('wird gebaut', 'being built'),
    'outpost.modernarms.state.working': ('in Betrieb', 'working'),
    'outpost.modernarms.state.lost': ('verloren – Funkgerät zerstört', 'lost – radio destroyed'),
    'message.modernarms.outpost.overworld': ('Außenposten gehen nur in der Oberwelt', 'Outposts only go in the Overworld'),
    'message.modernarms.outpost.no_base': ('Zuerst einen Stützpunkt gründen – Außenposten versorgen ihn', 'Found a base first – outposts supply it'),
    'message.modernarms.outpost.max': ('Schon %s Außenposten – mehr gehen nicht (Einstellungen)', 'Already %s outposts – no more (settings)'),
    'message.modernarms.outpost.busy': ('%s wird noch gebaut – einer nach dem anderen', '%s is still being built – one at a time'),
    'message.modernarms.outpost.near_base': ('Zu nah an der Basis: %s Blöcke, mindestens %s', 'Too close to the base: %s blocks, at least %s'),
    'message.modernarms.outpost.far': ('Zu weit von der Basis: %s Blöcke, höchstens %s', 'Too far from the base: %s blocks, at most %s'),
    'message.modernarms.outpost.near_other': ('Zu nah an %s: %s Blöcke, mindestens %s', 'Too close to %s: %s blocks, at least %s'),
    'message.modernarms.outpost.water': ('Zu viel Wasser auf dem Gelände (%s %%)', 'Too much water on the site (%s%%)'),
    'message.modernarms.outpost.cancelled': ('Vermessung verworfen', 'Survey discarded'),
    'message.modernarms.outpost.surveyed': ('Vermessen: Höhe Y=%s · Höhenunterschied %s · Wasser %s %%. Kosten: %s. Nochmal Rechtsklick an derselben Stelle: bauen',
                                            'Surveyed: height Y=%s · difference %s · water %s%%. Cost: %s. Right-click again on the same spot to build'),
    'message.modernarms.outpost.cost_missing': ('Es fehlt noch: %s', 'Still missing: %s'),
    'message.modernarms.outpost.founding': ('%s wird errichtet: Gelände planieren, dann aufbauen', '%s is going up: levelling, then building'),
    'message.modernarms.outpost.levelling': ('%s: planieren %s %%', '%s: levelling %s%%'),
    'message.modernarms.outpost.building': ('%s: aufbauen %s %%', '%s: building %s%%'),
    'message.modernarms.outpost.built': ('%s steht! Er schickt ab jetzt Diesel und Munition zur Basis.', '%s is up! From now on it sends diesel and ammunition to the base.'),
    'message.modernarms.outpost.lost': ('%s ist verloren – das Funkgerät wurde zerstört', '%s is lost – its radio was destroyed'),
    'message.modernarms.outpost.back': ('%s ist wieder in Betrieb', '%s is working again'),
    'message.modernarms.outpost.delivery': ('Nachschub von %s Außenposten eingetroffen: +%s l Diesel, +%s Munition',
                                            'Supplies from %s outpost(s) arrived: +%s l diesel, +%s ammunition'),
    'message.modernarms.outpost.radio_alone': ('Kein Außenposten an diesem Funkgerät', 'This radio belongs to no outpost'),
    'message.modernarms.outpost.post_rebuilt': ('%s: die zerstörte MG-Stellung steht wieder', '%s: the destroyed MG post is up again'),
    'message.modernarms.outpost.guard_replaced': ('%s: Ersatz für die Wache ist eingetroffen', '%s: a replacement guard has arrived'),
    'message.modernarms.outpost.guard_fallen': ('%s: eine Wache ist gefallen – Ersatz in %s Minuten', '%s: a guard has fallen – a replacement in %s minutes'),
    'message.modernarms.outpost.focus': ('%s schickt jetzt: %s – %s l Diesel und %s Munition je Fahrt',
                                         '%s now sends: %s – %s l diesel and %s ammunition per run'),
    'message.modernarms.outpost.respawn_on': ('Nach dem Tod steigst du bei %s wieder ein', 'After dying you come back in at %s'),
    'message.modernarms.outpost.respawn_off': ('Wiedereinstieg bei %s abgeschaltet', 'No more coming back in at %s'),
    'message.modernarms.outpost.respawned': ('Wiedereinstieg: %s', 'Back in at %s'),
    'message.modernarms.outpost.respawn_gone': ('Dein Außenposten für den Wiedereinstieg arbeitet nicht mehr – normaler Wiedereinstieg',
                                                'Your outpost for coming back in no longer works – normal respawn'),
    'message.modernarms.recon.done': ('Aufklärung um %s abgeschlossen (%s Blöcke): %s Feindstellungen neu auf der Karte',
                                      'Reconnaissance round %s done (%s blocks): %s enemy sites newly on the map'),
    'outpost.modernarms.focus.balanced': ('Ausgewogen', 'Balanced'),
    'outpost.modernarms.focus.fuel': ('Treibstoff', 'Fuel'),
    'outpost.modernarms.focus.ammo': ('Munition', 'Ammunition'),
    'map.modernarms.base_spotted': ('Söldnerstützpunkt (aufgeklärt)', 'Mercenary base (reconnoitred)'),
    'screen.modernarms.radio': ('Funkstelle', 'Radio post'),
    'screen.modernarms.radio.situation': ('LAGE', 'SITUATION'),
    'screen.modernarms.radio.guards': ('Wachen', 'Guards'),
    'screen.modernarms.radio.replace': ('Ersatz in %s', 'Replacement in %s'),
    'screen.modernarms.radio.posts': ('MG-Stellungen', 'MG posts'),
    'screen.modernarms.radio.range': ('Reichweite %s Blöcke', 'Reach %s blocks'),
    'screen.modernarms.radio.defense_off': ('Verteidigung ausgeschaltet', 'Defence switched off'),
    'screen.modernarms.radio.recon': ('Aufklärung', 'Reconnaissance'),
    'screen.modernarms.radio.recon_area': ('%s Blöcke rund um den Posten', '%s blocks round the post'),
    'screen.modernarms.radio.medic': ('Sanitätsecke in der Unterkunft', 'Aid corner in the barracks'),
    'screen.modernarms.radio.supply': ('NACHSCHUB ZUR BASIS', 'SUPPLIES TO THE BASE'),
    'screen.modernarms.radio.supply_off': ('Nachschubfahrten ausgeschaltet', 'Supply runs switched off'),
    'screen.modernarms.radio.silent': ('Keine Fahrten – der Posten ist verloren', 'No runs – the post is lost'),
    'screen.modernarms.radio.next': ('Nächste Fahrt', 'Next run'),
    'screen.modernarms.radio.per_run': ('Je Fahrt:', 'Each run:'),
    'screen.modernarms.radio.litres': ('%s l', '%s l'),
    'screen.modernarms.radio.points': ('%s Mun.', '%s amm.'),
    'screen.modernarms.radio.sofar': ('Bisher %s Fahrten:', 'So far %s runs:'),
    'screen.modernarms.radio.sofar2': ('%s l Diesel · %s Munition', '%s l diesel · %s ammunition'),
    'screen.modernarms.radio.focus': ('AUSRICHTUNG', 'FOCUS'),
    'screen.modernarms.radio.focus.hint': ('Was der Posten bei jeder Fahrt schickt', 'What the post sends each run'),
    'screen.modernarms.radio.card': ('%s l · %s Mun.', '%s l · %s amm.'),
    'screen.modernarms.radio.respawn': ('Wiedereinstieg hier: %s', 'Come back in here: %s'),
    'screen.modernarms.radio.respawn.tip': ('Nach dem Tod hier in der Unterkunft wieder einsteigen statt am Bett oder Spawnpunkt – solange der Posten arbeitet',
                                            'After dying, come back in here in the barracks instead of at your bed or spawn – while the post works'),
    'screen.modernarms.radio.on': ('an', 'on'),
    'screen.modernarms.radio.off': ('aus', 'off'),
    'screen.modernarms.radio.close': ('Schließen', 'Close'),
    'message.modernarms.radio.prefix': ('[Funk]', '[Radio]'),
    'message.modernarms.outpost.not_yours': ('Nur wer den Außenposten gegründet hat (oder ein Operator) stellt ein, was er schickt.', 'Only whoever founded the outpost (or an operator) sets what it sends.'),
    'mission.modernarms.convoy': ('Konvoi eskortieren', 'Escort a convoy'),
    'mission.modernarms.convoy.desc': ('Zwei Versorgungs-LKW sicher ans Ziel bringen – Hinterhalt erwartet.', 'Get two supply trucks there safely – expect an ambush.'),
    'mission.modernarms.airdrop': ('Nachschub abwerfen', 'Airdrop supplies'),
    'mission.modernarms.airdrop.desc': ('Ein Spähtrupp ist eingeschlossen – Pakete aus der Luft abwerfen.', 'A patrol is cut off – drop it supplies from the air.'),
    'mission.modernarms.village': ('Dorf verteidigen', 'Defend a village'),
    'mission.modernarms.village.desc': ('Söldner rücken auf ein Dorf vor – vor ihnen da sein, Wellen abwehren.', 'Mercenaries move on a village – get there first, beat off the waves.'),
    'mission.modernarms.place.village': ('Dorf', 'village'),
    'screen.modernarms.missions.phase.convoy_start': ('Zum Konvoi vor dem Haupttor – er fährt, solange du dabei bist (%3$s m).', 'Go to the convoy outside the main gate – it drives while you escort it (%3$s m).'),
    'screen.modernarms.missions.phase.convoy': ('Konvoi unterwegs: %2$s LKW, noch %3$s m – in der Nähe bleiben (64 m).', 'Convoy on the way: %2$s trucks, %3$s m to go – stay close (64 m).'),
    'screen.modernarms.missions.phase.drop_fly': ('Mit einem Luftfahrzeug zum Spähtrupp fliegen, die 3 Abwurfpakete dabei.', 'Fly to the patrol in an aircraft, with the 3 airdrop packages.'),
    'screen.modernarms.missions.phase.drop': ('Pakete angekommen: %2$s von 2 · übrig: %3$s · Söldner: %1$s', 'Packages in: %2$s of 2 · left: %3$s · mercenaries: %1$s'),
    'screen.modernarms.missions.phase.village_wait': ('Söldner erreichen das Dorf in %2$s – vorher da sein.', 'Mercenaries reach the village in %2$s – be there first.'),
    'screen.modernarms.missions.phase.village': ('Angriff auf das Dorf – Welle %3$s, noch %1$s Söldner.', 'Attack on the village – wave %3$s, %1$s mercenaries left.'),
    'message.modernarms.mission.ambush': ('Hinterhalt! Söldner am Straßenrand – Konvoi decken!', 'Ambush! Mercenaries by the road – cover the convoy!'),
    'message.modernarms.mission.convoy_lost': ('Alle LKW des Konvois sind zerstört. Auftrag gescheitert.', 'All trucks of the convoy are destroyed. Mission failed.'),
    'message.modernarms.mission.patrol_lost': ('Der Spähtrupp ist gefallen. Auftrag gescheitert.', 'The patrol is dead. Mission failed.'),
    'message.modernarms.mission.drop_missed': ('Zu wenig Pakete beim Spähtrupp angekommen. Auftrag gescheitert.', 'Too few packages reached the patrol. Mission failed.'),
    'message.modernarms.mission.package_in': ('Paket beim Spähtrupp angekommen (%s von %s).', 'Package reached the patrol (%s of %s).'),
    'message.modernarms.mission.village_soon': ('Söldner am Dorf in %s Sekunden!', 'Mercenaries at the village in %s seconds!'),
    'message.modernarms.mission.village_lost': ('Niemand war im Dorf, als die Söldner kamen. Auftrag gescheitert.', 'Nobody was in the village when the mercenaries came. Mission failed.'),
    'message.modernarms.mission.village_fell': ('Von %2$s Dorfbewohnern leben nur noch %1$s. Auftrag gescheitert.', 'Only %1$s of %2$s villagers are left. Mission failed.'),
    'message.modernarms.mission.wave': ('Welle %s von %s – Söldner %s des Dorfes!', 'Wave %s of %s – mercenaries %s of the village!'),
    'item.modernarms.supply_bundle': ('Abwurfpaket', 'Airdrop Package'),
    'tooltip.modernarms.supply_bundle': ('Aus einem Luftfahrzeug (mindestens %s Blöcke über Grund) mit Rechtsklick abwerfen.', 'Right-click to drop it from an aircraft (at least %s blocks above the ground).'),
    'message.modernarms.bundle.aircraft': ('Nur aus einem Hubschrauber oder Flugzeug abwerfen.', 'Only from a helicopter or aeroplane.'),
    'message.modernarms.bundle.low': ('Zu tief – mindestens %s Blöcke über Grund.', 'Too low – at least %s blocks above the ground.'),
    'message.modernarms.camps.new': ('Funkaufklärung: Söldner errichten ein neues Lager – etwa %s m %s der Basis.', 'Signals intelligence: mercenaries are setting up a new camp – about %s m %s of the base.'),
    'screen.modernarms.fob.outposts': ('Außenposten: %s von %s in Betrieb · nächster Nachschub in %s:%s', 'Outposts: %s of %s working · next supply run in %s:%s'),
    'map.modernarms.camp': ('Söldnerlager', 'Mercenary camp'),
    'map.modernarms.camp_cleared': ('Söldnerlager (geräumt)', 'Mercenary camp (cleared)'),
    'map.modernarms.checkpoint': ('Checkpoint', 'Checkpoint'),
    'map.modernarms.checkpoint_cleared': ('Checkpoint (geräumt)', 'Checkpoint (cleared)'),
    'map.modernarms.bunker': ('Bunker', 'Bunker'),
    'map.modernarms.bunker_cleared': ('Bunker (geräumt)', 'Bunker (cleared)'),
    'map.modernarms.hq': ('Eigene Basis', 'Your base'),
    'map.modernarms.outpost': ('Außenposten', 'Outpost'),
    'map.modernarms.outpost_building': ('Außenposten (im Bau)', 'Outpost (being built)'),
    'map.modernarms.outpost_lost': ('Außenposten (verloren)', 'Outpost (lost)'),
    'map.modernarms.mission': ('Auftrag', 'Mission'),
    'message.modernarms.map.found': ('Entdeckt: %s – auf der Karte eingetragen', 'Found: %s – marked on the map'),
    'message.modernarms.map.cleared': ('%s – niemand mehr da', '%s – nobody left'),
    'message.modernarms.map.held': ('%s – wieder besetzt', '%s – held again'),
    'screen.modernarms.military_map.places': ('Eigene Stützpunkte', 'Your posts'),
    'screen.modernarms.military_map.go': ('Rechtsklick: hinführen lassen', 'Right-click: lead me there'),
    'screen.modernarms.military_map.help': ('Ziehen: verschieben · Mausrad: Zoom · Rechtsklick: Ziel setzen/löschen (auf einem Ort: dorthin) · Leertaste: zu dir',
                                            'Drag: pan · wheel: zoom · right-click: set/clear target (on a place: go there) · space: back to you'),
}

# ---------------------------------------------------------------- depth: guide, service record, allies, commanders, weather, recon mission
GUIDE_STEPS = [
    ('workbench', 'Einen Waffenbautisch bauen', 'Build a gunsmith table',
     'Aus Eisen, Holz und einer Werkbank – an ihm entstehen Waffen und Aufsätze.', 'From iron, wood and a crafting table – guns and attachments are made at it.'),
    ('first_gun', 'Die erste Waffe herstellen', 'Make your first gun',
     'Am Waffenbautisch: Teile aus Eisen, dann die Waffe. Munition gibt es als Belohnung.', 'At the gunsmith table: parts from iron, then the gun. Ammunition comes as the reward.'),
    ('mercenary', 'Einen Söldner ausschalten', 'Take out a mercenary',
     'Söldner streifen bewaffnet durchs Land und halten Lager und Checkpoints.', 'Armed mercenaries roam the land and hold camps and checkpoints.'),
    ('base', 'Eine Basis gründen', 'Found a base',
     'Den Basis-Kommandoposten auf freiem, ebenem Gelände setzen.', 'Place the base command post on open, level ground.'),
    ('soldier', 'Einen Soldaten anwerben', 'Recruit a soldier',
     'In der Basis (Unterkunft) mit Smaragden.', 'At the base (barracks), with emeralds.'),
    ('building', 'Ein Gebäude der Basis errichten', 'Put up a base building',
     'Am Kommandotisch: Bauen-Reiter, Gebäude wählen, Material aus dem Depot.', 'At the command table: Build tab, pick a building, material from the depot.'),
    ('map', 'Eine Militärkarte besorgen', 'Get a military map',
     'Herstellen oder am Kommandotisch – zeigt Stellungen, Aufträge, Ziele.', 'Craft one or take it at the command table – shows sites, missions, targets.'),
    ('vehicle', 'Mit einem Fahrzeug fahren', 'Drive a vehicle',
     'Bausatz in der Fahrzeugwerkstatt bauen und einsteigen.', 'Build a kit in the vehicle workshop and get in.'),
    ('mission', 'Einen Auftrag erledigen', 'Complete a mission',
     'Am Kommandotisch unter Aufträge einen annehmen.', 'Take one on at the command table under Missions.'),
    ('outpost', 'Einen Außenposten gründen', 'Found an outpost',
     'Mit dem Außenposten-Planer abseits der Basis.', 'With the outpost planner, away from the base.'),
]
STATS = [
    ('kills', 'Söldner ausgeschaltet', 'Mercenaries taken out'), ('monsters', 'Monster erlegt', 'Monsters killed'),
    ('headshots', 'Kopftreffer', 'Headshots'), ('longest', 'Weitester Treffer', 'Longest kill'),
    ('missions', 'Aufträge erledigt', 'Missions done'), ('camps', 'Lager geräumt', 'Camps cleared'),
    ('bases', 'Stützpunkte erobert', 'Bases taken'), ('villages', 'Dörfer verteidigt', 'Villages defended'),
    ('attacks', 'Angriffe abgewehrt', 'Attacks beaten off'), ('commanders', 'Kommandeure ausgeschaltet', 'Commanders taken out'),
    ('recon', 'Punkte aufgeklärt', 'Points reconnoitred'), ('foot', 'Zu Fuß', 'On foot'),
    ('road', 'Gefahren', 'Driven'), ('air', 'Geflogen', 'Flown'),
]
MEDALS = [
    ('basic_training', 'Grundausbildung', 'Basic training', 'Den Einsteiger-Leitfaden abschließen', "Finish the beginner's guide"),
    ('first_mission', 'Erster Einsatz', 'First deployment', 'Einen Auftrag erledigen', 'Complete a mission'),
    ('mission_veteran', 'Einsatzveteran', 'Mission veteran', '10 Aufträge erledigen', 'Complete 10 missions'),
    ('convoy', 'Konvoi-Spange', 'Convoy clasp', '3 Konvois sicher ans Ziel bringen', 'Bring 3 convoys through'),
    ('camp_breaker', 'Lagerbrecher', 'Camp breaker', '5 Söldnerlager räumen', 'Clear 5 mercenary camps'),
    ('base_taker', 'Stürmer', 'Stormer', 'Einen Söldnerstützpunkt erobern', 'Take a mercenary base'),
    ('village_guardian', 'Dorfschützer', 'Village guardian', '3 Dörfer verteidigen', 'Defend 3 villages'),
    ('defender', 'Verteidigungsabzeichen', 'Defence badge', '5 Angriffe auf die Basis abwehren', 'Beat off 5 attacks on the base'),
    ('hunter', 'Jäger', 'Hunter', 'Einen Söldner-Kommandeur ausschalten', 'Take out a mercenary commander'),
    ('scout', 'Späher', 'Scout', '9 Punkte aufklären', 'Reconnoitre 9 points'),
    ('sharpshooter', 'Scharfschützenschnur', 'Marksman cord', '25 Kopftreffer', '25 headshots'),
    ('long_range', 'Weitschuss', 'Long shot', 'Einen Treffer auf 300 Blöcke', 'A kill at 300 blocks'),
    ('merc_hunter', 'Söldnerjäger', 'Mercenary hunter', '100 Söldner ausschalten', 'Take out 100 mercenaries'),
    ('driver', 'Kraftfahrerabzeichen', 'Driver badge', '10 km fahren', 'Drive 10 km'),
    ('pilot', 'Flugzeugführerabzeichen', 'Pilot badge', '20 km fliegen', 'Fly 20 km'),
]
DEPTH = {
    'key.modernarms.record': ('Dienstbuch', 'Service record'),
    'hud.modernarms.guide': ('Leitfaden %s/%s', 'Guide %s/%s'),
    'message.modernarms.guide.done': ('Leitfaden %s/%s geschafft: %s – Belohnung im Gepäck.', 'Guide %s/%s done: %s – reward in your bag.'),
    'message.modernarms.record.medal': ('Auszeichnung verliehen: %s – siehe Dienstbuch (U).', 'Decoration awarded: %s – see your service record (U).'),
    'screen.modernarms.record': ('Dienstbuch', 'Service record'),
    'screen.modernarms.record.medals': ('Auszeichnungen %s/%s', 'Decorations %s/%s'),
    'screen.modernarms.record.earned': ('Verliehen (%s/%s)', 'Awarded (%s/%s)'),
    'screen.modernarms.record.progress': ('Bisher %s von %s', 'So far %s of %s'),
    'screen.modernarms.record.guide': ('Leitfaden %s/%s: %s', 'Guide %s/%s: %s'),
    'screen.modernarms.record.guide_done': ('Leitfaden abgeschlossen', 'Guide finished'),
    'screen.modernarms.record.guide_off': ('Leitfaden in den Einstellungen abgeschaltet', 'Guide switched off in the settings'),
    'screen.modernarms.record.guide_show': ('Leitfaden zeigen', 'Show guide'),
    'screen.modernarms.record.guide_hide': ('Leitfaden ausblenden', 'Hide guide'),
    'entity.modernarms.militia': ('Miliz', 'Militia'),
    'map.modernarms.village_ally': ('Verbündetes Dorf', 'Allied village'),
    'message.modernarms.ally.new': ('Das Dorf steht jetzt zu euch: Miliz, bessere Preise, Meldungen über Söldner. Was es weiß, ist auf der Karte (%s Feindstellungen).',
                                    'The village now stands by you: militia, better prices, reports of mercenaries. What it knows is on the map (%s enemy sites).'),
    'message.modernarms.ally.mercs': ('Verbündetes Dorf meldet %s Söldner, etwa %s m %s des Dorfes.', 'Allied village reports %s mercenaries, about %s m %s of the village.'),
    'entity.modernarms.commander': ('Kommandeur %s', 'Commander %s'),
    'map.modernarms.hvt_area': ('Kommandeur (ungefähr)', 'Commander (roughly)'),
    'map.modernarms.hvt': ('Kommandeur', 'Commander'),
    'message.modernarms.commander.new': ('Funkaufklärung: Söldner-Kommandeur %s mit Leibwache unterwegs, etwa %s m %s der Basis – Bereich auf der Karte.',
                                         'Signals intelligence: mercenary commander %s on the move with a bodyguard, about %s m %s of the base – area on the map.'),
    'message.modernarms.commander.left': ('Kommandeur %s hat das Gebiet verlassen.', 'Commander %s has left the area.'),
    'message.modernarms.commander.down': ('Kommandeur %s ausgeschaltet! Seine Unterlagen verraten %s Feindstellungen – auf der Karte.',
                                          'Commander %s taken out! His papers give away %s enemy sites – on the map.'),
    'mission.modernarms.recon': ('Aufklärung', 'Reconnaissance'),
    'mission.modernarms.recon.desc': ('Drei Punkte mit Fernglas oder Drohne aufklären – bewacht.', 'Reconnoitre three points with binoculars or a drone – guarded.'),
    'screen.modernarms.missions.phase.recon': ('Aufgeklärt: %2$s von %3$s Punkten – mit Fernglas/Drohne markieren oder mit der Drohne überfliegen.',
                                               'Reconnoitred: %2$s of %3$s points – mark them with binoculars/drone or fly the drone over.'),
    'message.modernarms.mission.recon_mark': ('Punkt aufgeklärt (%s von %s) – %s Feindstellungen in der Umgebung auf der Karte.',
                                              'Point reconnoitred (%s of %s) – %s enemy sites round it on the map.'),
    'message.modernarms.weather.drone_storm': ('Sandsturm! Die Drohne wird abgetrieben und beschädigt.', 'Sandstorm! The drone is blown off course and damaged.'),
}

FIELD2 = {
    'block.modernarms.loudspeaker': ('Lautsprecher', 'Loudspeaker'),
    'message.modernarms.loudspeaker.on': ('Lautsprecher an', 'Loudspeaker on'),
    'message.modernarms.loudspeaker.off': ('Lautsprecher aus', 'Loudspeaker off'),
    'message.modernarms.pa.prefix': ('[Lautsprecher]', '[Loudspeaker]'),
    'message.modernarms.pa.reveille': ('Guten Morgen! Wecken – in zwanzig Minuten Antreten am Flaggenmast.', 'Good morning! Reveille – fall in at the flag pole in twenty minutes.'),
    'message.modernarms.pa.muster': ('Antreten zum Morgenappell am Flaggenmast der Unterkunft!', 'Fall in for morning roll call at the barracks flag pole!'),
    'message.modernarms.pa.duty': ('Dienstbeginn: Schießstand, Fahrzeugpark, Unterkunft – nach Einteilung.', 'Duty begins: range, motor pool, barracks – as detailed.'),
    'message.modernarms.pa.meal': ('Mittagessen im Aufenthaltsraum der Unterkunft.', 'Lunch in the barracks day room.'),
    'message.modernarms.pa.off': ('Dienstschluss. Wer frei hat: Aufenthaltsraum.', 'End of duty. Off duty: day room.'),
    'message.modernarms.pa.taps': ('Zapfenstreich – Nachtruhe in der Unterkunft.', 'Lights out – everyone to their bunks.'),
    'message.modernarms.pa.watch': ('Wachwechsel: %s Posten abgelöst.', 'Change of the watch: %s posts relieved.'),
    'subtitles.modernarms.pa_chime': ('Durchsage-Gong', 'Announcement chime'),
    'subtitles.modernarms.base_music': ('Musik aus dem Lautsprecher', 'Music from the loudspeaker'),
    'subtitles.modernarms.birds': ('Vögel fliegen auf', 'Birds fly up'),
    'entity.modernarms.seat': ('Sitz', 'Seat'),
    'item.modernarms.cache_note': ('Zerknitterter Zettel', 'Crumpled Note'),
    'tooltip.modernarms.cache_note': ('Rechtsklick: lesen – führt zu einem vergrabenen Waffenlager', 'Right-click: read – leads to a buried weapons cache'),
    'message.modernarms.cache.hint': ('„Kiste vergraben unter dem Steinhaufen, ca. %s m %s von hier, %s.“ (gefunden bei %s / %s)',
                                      '"Box buried under the cairn, about %s m %s of here, %s." (found at %s / %s)'),
    'message.modernarms.cache.unreadable': ('Der Zettel ist unleserlich.', 'The note cannot be read.'),
    'message.modernarms.cache.emptied': ('Dieses Versteck ist schon ausgeräumt.', 'This cache has been emptied already.'),
    'message.modernarms.cache.on_map': ('Suchgebiet auf der Militärkarte eingetragen.', 'Search area marked on the military map.'),
    'message.modernarms.cache.found': ('Waffenlager gefunden!', 'Weapons cache found!'),
    'map.modernarms.cache_area': ('Versteck (Suchgebiet)', 'Cache (search area)'),
    'map.modernarms.event': ('Ereignis', 'Event'),
    'map.modernarms.wreck': ('Wrack', 'Wreck'),
    'event.modernarms.crash': ('Flugzeugabsturz', 'Plane crash'),
    'event.modernarms.jeep': ('Verlassenes Fahrzeug', 'Abandoned vehicle'),
    'event.modernarms.distress': ('Notsignal', 'Distress call'),
    'message.modernarms.event.crash': ('Kleinflugzeug abgestürzt, etwa %s m %s von dir – Rauchsäule. Fracht an Bord, Plünderer sind unterwegs.',
                                       'Light aircraft down about %s m %s of you – smoke column. Cargo on board, scavengers on the way.'),
    'message.modernarms.event.jeep': ('Aufklärung: verlassener Jeep etwa %s m %s von dir, halb voll getankt.',
                                      'Recon: abandoned jeep about %s m %s of you, half a tank left.'),
    'message.modernarms.event.distress': ('Notsignal! Abgeschnittener Soldat etwa %s m %s von dir, Söldner suchen ihn.',
                                          'Distress call! Cut-off soldier about %s m %s of you, mercenaries searching for him.'),
    'message.modernarms.event.distress_enemies': ('Erst die Söldner in der Nähe ausschalten!', 'Take out the mercenaries nearby first!'),
    'message.modernarms.event.distress_saved': ('%s gerettet – er schließt sich dir an.', '%s rescued – he joins you.'),
    'message.modernarms.event.distress_lost': ('Funkkontakt zum abgeschnittenen Soldaten verloren.', 'Radio contact with the cut-off soldier lost.'),
    'entity.modernarms.stranded': ('Abgeschnittener Soldat', 'Cut-off Soldier'),
    'item.modernarms.diving_mask': ('Tauchmaske', 'Diving Mask'),
    'item.modernarms.oxygen_tank': ('Sauerstoffflasche', 'Oxygen Tank'),
    'item.modernarms.swim_fins': ('Schwimmflossen', 'Swim Fins'),
    'tooltip.modernarms.diving_mask': ('Klare Sicht unter Wasser', 'Clear view under water'),
    'tooltip.modernarms.swim_fins': ('Schnell schwimmen – an Land langsamer', 'Swim fast – slower on land'),
    'tooltip.modernarms.oxygen_tank': ('Luft: %s:%s Minuten', 'Air: %s:%s minutes'),
    'tooltip.modernarms.oxygen_tank.use': ('Auf dem Rücken tragen (Brustplatz); füllt sich an der Oberfläche', 'Worn on the back (chest slot); refills at the surface'),
    'message.modernarms.diving.low': ('Sauerstoff: noch 30 Sekunden!', 'Oxygen: 30 seconds left!'),
    'message.modernarms.diving.empty': ('Sauerstoffflasche leer!', 'Oxygen tank empty!'),
    'wreck.modernarms.helicopter': ('Hubschrauberwrack', 'Helicopter wreck'),
    'wreck.modernarms.boat': ('Patrouillenbootwrack', 'Patrol boat wreck'),
    'wreck.modernarms.containers': ('Versunkene Container', 'Sunken containers'),
    'message.modernarms.wreck.found': ('Wrack entdeckt: %s – auf der Karte eingetragen.', 'Wreck found: %s – marked on the map.'),
    'record.modernarms.stat.caches': ('Waffenlager gefunden', 'Caches found'),
    'record.modernarms.stat.wrecks': ('Wracks geplündert', 'Wrecks looted'),
    'record.modernarms.stat.events': ('Ereignisse erledigt', 'Events handled'),
}
for sid, de, en, hde, hen in GUIDE_STEPS:
    DEPTH[f'guide.modernarms.{sid}'] = (de, en)
    DEPTH[f'guide.modernarms.{sid}.hint'] = (hde, hen)
for sid, de, en in STATS:
    DEPTH[f'record.modernarms.stat.{sid}'] = (de, en)
for mid, de, en, dde, den in MEDALS:
    DEPTH[f'record.modernarms.medal.{mid}'] = (de, en)
    DEPTH[f'record.modernarms.medal.{mid}.desc'] = (dde, den)

# ---------------------------------------------------------------- menus: 3D views, configurator, gunsmith, quick menu
SHOWROOM = {
    'screen.modernarms.workshop.drag': ('Ziehen: drehen', 'Drag to turn'),
    'screen.modernarms.workshop.n_hull': ('Hülle %s · Panzerung %s', 'Hull %s · armour %s'),
    'screen.modernarms.workshop.n_speed': ('Bis %s km/h · Tank %s l', 'Up to %s km/h · tank %s l'),
    'screen.modernarms.workshop.n_seats': ('Plätze: %s', 'Seats: %s'),
    'screen.modernarms.workshop.n_guns': ('Waffen: %s', 'Weapons: %s'),
    'screen.modernarms.workshop.kit_short': ('Bausatz dabei', 'Kit in your bag'),
    'screen.modernarms.workshop.help_config': ('Ziehen: drehen · Mausrad: Abstand · Bausatz zeigen: Vorschau',
                                               'Drag: turn · wheel: distance · point at a kit: preview'),
    'screen.modernarms.workshop.armor_none': ('keine', 'none'),
    'screen.modernarms.workshop.armor_light': ('leicht', 'light'),
    'screen.modernarms.workshop.armor_medium': ('mittel', 'medium'),
    'screen.modernarms.workshop.armor_heavy': ('schwer', 'heavy'),
    'screen.modernarms.workshop.now': ('So ist es ausgerüstet%s', 'As fitted now%s'),
    'screen.modernarms.workshop.with': ('Mit %s', 'With %s'),
    'screen.modernarms.workshop.bar_hull': ('Hülle', 'Hull'),
    'screen.modernarms.workshop.bar_armor': ('Panzerung', 'Armour'),
    'screen.modernarms.workshop.bar_blast': ('Splitterschutz', 'Blast guard'),
    'screen.modernarms.workshop.bar_speed': ('Tempo', 'Speed'),
    'screen.modernarms.workshop.bar_fuel': ('Tank', 'Tank'),
    'screen.modernarms.fob.preview': ('Ansehen', 'Preview'),
    'screen.modernarms.fob.preview.tip': ('Zeigt das Gebäude als Hologramm an seinem Platz – die Kamera fliegt hin',
                                          'Shows the building as a hologram where it will stand – the camera flies there'),
    'screen.modernarms.preview': ('Vorschau', 'Preview'),
    'screen.modernarms.preview.build': ('Bauen', 'Build'),
    'screen.modernarms.preview.back': ('Zurück', 'Back'),
    'screen.modernarms.preview.help': ('%s Blöcke fehlen noch · Ziehen: drehen · Mausrad: zoomen',
                                       '%s blocks still to place · drag to turn · wheel to zoom'),
    'message.modernarms.preview.complete': ('%s steht schon vollständig', '%s is already complete'),
    'gui.modernarms.gunsmith.with': ('Mit %s', 'With %s'),
    'screen.modernarms.wheel': ('Aufsätze', 'Attachments'),
    'screen.modernarms.wheel.none': ('Keine passenden Aufsätze dabei', 'No attachments for this gun on you'),
    'screen.modernarms.wheel.help': ('Zeigen und G loslassen (oder klicken) · Rechtsklick: abbrechen',
                                     'Point and let go of G (or click) · right-click: cancel'),
    'screen.modernarms.wheel.fit': ('%s anbauen', 'Fit %s'),
    'screen.modernarms.wheel.remove': ('%s abnehmen', 'Take off %s'),
    'screen.modernarms.wheel.strip': ('Alle Aufsätze abnehmen', 'Take off all attachments'),
    'key.modernarms.strip_attachments': ('Aufsätze: tippen = alle ab, halten = Schnellmenü', 'Attachments: tap = all off, hold = quick menu'),
}

for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in SILO.items():
        L[k] = de if code == 'de_de' else en
    for k, (de, en) in SHOWROOM.items():
        L[k] = de if code == 'de_de' else en
    for k, (de, en) in OUTPOSTS.items():
        L[k] = de if code == 'de_de' else en
    for k, (de, en) in DEPTH.items():
        L[k] = de if code == 'de_de' else en
    for k, (de, en) in FIELD2.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- abandoned installations, the arms dealer, furniture for the base
RUIN_GUNS = ['awm', 'barrett_m82', 'm110', 'g28', 'scar_h', 'm249', 'pkm', 'aug', 'svd', 'm24']
write(f'data/{MOD}/loot_table/chests/ruin_supplies.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 2, 'max': 4}, 'entries': [
        item_entry(M(a), 4, 6, 18) for a in ('ammo_556', 'ammo_762x51', 'ammo_762x39', 'ammo_9mm', 'ammo_12g')] + [
        item_entry(M('bandage'), 4, 1, 4), item_entry(M('medkit'), 2), item_entry(M('frag_grenade'), 2, 1, 3),
        item_entry(M('smoke_grenade'), 2, 1, 2), item_entry(M('jerry_can'), 2), item_entry('minecraft:emerald', 3, 1, 4),
        item_entry('minecraft:iron_ingot', 3, 2, 6), item_entry('minecraft:redstone', 2, 2, 8), item_entry(M('engine'), 1),
        item_entry(M('armor_plate'), 1)] + [item_entry(M(p), 2) for p in PART_IDS]}]})
write(f'data/{MOD}/loot_table/chests/ruin_office.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': 1, 'entries': [item_entry(M('keycard'), 1)]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 3}, 'entries': [
        item_entry('minecraft:emerald', 4, 2, 6), item_entry('minecraft:paper', 3, 2, 6), item_entry('minecraft:map', 2),
        item_entry(M('binoculars'), 1), item_entry(M('cache_note'), 2), item_entry(M('radio'), 1),
        item_entry('minecraft:gold_ingot', 2, 1, 3)] + [item_entry(M('blueprint_' + b), 1) for b in BLUEPRINTS]}]})
write(f'data/{MOD}/loot_table/chests/ruin_vault.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': 1, 'entries': [item_entry(M('intel_file'), 1)], 'conditions': [{'condition': 'minecraft:random_chance', 'chance': 0.6}]},
    {'rolls': 1, 'entries': [item_entry(M(g), 1) for g in RUIN_GUNS],
     'conditions': [{'condition': 'minecraft:random_chance', 'chance': 0.7}]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 3, 'max': 5}, 'entries': [
        item_entry('minecraft:gold_ingot', 4, 3, 9), item_entry('minecraft:diamond', 3, 1, 3), item_entry('minecraft:emerald', 5, 4, 12),
        item_entry(M('night_vision_goggles'), 1), item_entry(M('ghillie_suit'), 1), item_entry(M('plate_carrier'), 1),
        item_entry(M('c4'), 2, 1, 3), item_entry(M('atgm_missile'), 1, 1, 2), item_entry(M('jet_engine'), 1),
        item_entry(M('ammo_338lm'), 2, 6, 16), item_entry(M('ammo_50bmg'), 2, 5, 12)]
        + [item_entry(M(a), 2) for a in ('variable_scope', 'suppressor', 'acog', 'extended_mag')]
        + [item_entry(M('blueprint_' + b), 2) for b in BLUEPRINTS]}]})

DECO_BLOCKS = ['camo_netting', 'antenna', 'field_cot', 'folding_chair', 'map_table', 'radio_desk', 'pictogram_sign', 'oil_drum',
               'locker', 'ammo_boxes', 'facility_lamp', 'emergency_generator']
for b in DECO_BLOCKS:
    write(f'data/{MOD}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{
        'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': M(b)}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
merge_tag('data/minecraft/tags/block/mineable/pickaxe.json', [M(b) for b in (
    'antenna', 'radio_desk', 'pictogram_sign', 'oil_drum', 'locker', 'facility_lamp', 'emergency_generator')])
merge_tag('data/minecraft/tags/block/mineable/axe.json', [M(b) for b in ('field_cot', 'folding_chair', 'map_table', 'ammo_boxes', 'camo_netting')])

SP = 'minecraft:spruce_planks'; ST = 'minecraft:stick'
shaped('camo_netting', ['SGS', 'BSB'], {'S': 'minecraft:string', 'G': 'minecraft:green_wool', 'B': 'minecraft:brown_wool'}, M('camo_netting'), 4, group='deco')
shaped('antenna', [' N ', ' I ', 'IRI'], {'N': N, 'I': I, 'R': 'minecraft:redstone'}, M('antenna'), group='deco')
shaped('field_cot', ['WWW', 'S S'], {'W': 'minecraft:green_wool', 'S': ST}, M('field_cot'), group='deco')
shaped('folding_chair', ['N  ', 'WWW', 'N N'], {'N': N, 'W': 'minecraft:green_wool'}, M('folding_chair'), 2, group='deco')
shaped('map_table', ['PMP', 'S S'], {'P': 'minecraft:spruce_slab', 'M': 'minecraft:map', 'S': ST}, M('map_table'), group='deco')
shaped('radio_desk', [' R ', 'PPP', 'S S'], {'R': M('radio'), 'P': 'minecraft:spruce_slab', 'S': ST}, M('radio_desk'), group='deco')
shaped('pictogram_sign', ['NDN', ' S '], {'N': N, 'D': 'minecraft:white_dye', 'S': ST}, M('pictogram_sign'), 2, group='deco')
shaped('oil_drum', ['IGI', 'I I', 'III'], {'I': I, 'G': 'minecraft:green_dye'}, M('oil_drum'), group='deco')
shaped('locker', ['III', 'ICI', 'III'], {'I': I, 'C': 'minecraft:chest'}, M('locker'), group='deco')
shaped('ammo_boxes', ['PNP', 'PCP'], {'P': SP, 'N': N, 'C': 'minecraft:chest'}, M('ammo_boxes'), group='deco')
shaped('facility_lamp', ['NIN', 'NGN'], {'N': N, 'I': I, 'G': 'minecraft:glowstone'}, M('facility_lamp'), 2, group='deco')
shaped('emergency_generator', ['III', 'IFI', 'IRI'], {'I': I, 'F': 'minecraft:furnace', 'R': 'minecraft:redstone_block'}, M('emergency_generator'))

RUINS = {
    'block.modernarms.camo_netting': ('Tarnnetz-Dach', 'Camo Netting'),
    'block.modernarms.antenna': ('Funkantenne', 'Radio Antenna'),
    'block.modernarms.field_cot': ('Feldbett', 'Field Cot'),
    'block.modernarms.folding_chair': ('Klappstuhl', 'Folding Chair'),
    'block.modernarms.map_table': ('Kartentisch', 'Map Table'),
    'block.modernarms.radio_desk': ('Funktisch', 'Radio Desk'),
    'block.modernarms.pictogram_sign': ('Hinweisschild', 'Pictogram Sign'),
    'block.modernarms.oil_drum': ('Ölfass', 'Oil Drum'),
    'block.modernarms.locker': ('Spind', 'Locker'),
    'block.modernarms.ammo_boxes': ('Munitionskisten', 'Ammo Boxes'),
    'block.modernarms.vault_door': ('Tresortür', 'Vault Door'),
    'block.modernarms.facility_lamp': ('Deckenlampe', 'Facility Lamp'),
    'block.modernarms.emergency_generator': ('Notstromaggregat', 'Emergency Generator'),
    'item.modernarms.keycard': ('Schlüsselkarte', 'Keycard'),
    'item.modernarms.intel_file': ('Geheimakte', 'Secret File'),
    'tooltip.modernarms.intel_file': ('Rechtsklick: lesen – deckt Feindstellungen und Anlagen im Umkreis von 1000 Blöcken auf',
                                      'Right-click: read – gives away enemy sites and installations within 1000 blocks'),
    'deco.modernarms.sign.0': ('Munition', 'Ammunition'),
    'deco.modernarms.sign.1': ('Treibstoff', 'Fuel'),
    'deco.modernarms.sign.2': ('Erste Hilfe', 'First Aid'),
    'deco.modernarms.sign.3': ('Gefahr', 'Danger'),
    'deco.modernarms.sign.4': ('Rauchen verboten', 'No Smoking'),
    'deco.modernarms.sign.5': ('Hubschrauberlandeplatz', 'Helipad'),
    'deco.modernarms.sign.6': ('Sammelplatz', 'Assembly Point'),
    'deco.modernarms.sign.7': ('Parkplatz', 'Parking'),
    'deco.modernarms.drum.0': ('Oliv', 'Olive'),
    'deco.modernarms.drum.1': ('Rot', 'Red'),
    'deco.modernarms.drum.2': ('Blau', 'Blue'),
    'message.modernarms.vault.locked': ('Verschlossen. Die Tür braucht eine Schlüsselkarte.', 'Locked. The door needs a keycard.'),
    'message.modernarms.vault.opened': ('Tresor offen! Die Anlage ist erkundet.', 'Vault open! The installation is explored.'),
    'message.modernarms.generator.started': ('Das Aggregat springt an – %s Lampen gehen an.', 'The generator starts – %s lamps come on.'),
    'message.modernarms.generator.running': ('Das Aggregat läuft schon.', 'The generator is already running.'),
    'message.modernarms.intel_file.read': ('Geheimakte gelesen: %s Stellungen und Anlagen auf der Karte eingetragen.',
                                           'Secret file read: %s sites and installations marked on the map.'),
    'map.modernarms.ruin': ('Verlassene Anlage', 'Abandoned installation'),
    'map.modernarms.ruin_explored': ('Anlage erkundet', 'Installation explored'),
    'record.modernarms.stat.ruins': ('Anlagen erkundet', 'Installations explored'),
    'entity.modernarms.arms_dealer': ('Waffenhändler', 'Arms Dealer'),
    'message.modernarms.dealer.arrived': ('Der Waffenhändler ist am Haupttor der Basis – nur heute.', 'The arms dealer is at the main gate of the base – today only.'),
    'message.modernarms.pa.dealer': ('Der Waffenhändler steht mit seinem Laster vor dem Haupttor. Er bleibt bis morgen.',
                                     'The arms dealer is parked outside the main gate. He stays until tomorrow.'),
    'message.modernarms.pa.dealer_gone': ('Der Waffenhändler ist abgefahren.', 'The arms dealer has driven off.'),
    'structure.modernarms.ruin_radar': ('Verlassene Radarstation', 'Abandoned Radar Station'),
    'structure.modernarms.ruin_missile': ('Verlassene Raketenstellung', 'Abandoned Missile Site'),
    'structure.modernarms.ruin_sub_pen': ('Verlassener U-Boot-Bunker', 'Abandoned Submarine Pen'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in RUINS.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- acoustics (gen_acoustics.py)
with open(os.path.join(ROOT, f'assets/{MOD}/sounds.json'), encoding='utf-8') as f:
    sounds = json.load(f)
sounds['bullet_crack'] = {'subtitle': f'subtitles.{MOD}.bullet_crack', 'sounds': [{'name': f'{MOD}:acoustic/crack_{i}'} for i in range(1, 4)]}
sounds['shot_echo'] = {'sounds': [{'name': f'{MOD}:acoustic/echo_{i}', 'attenuation_distance': 300} for i in range(1, 4)]}
sounds['shot_room'] = {'sounds': [{'name': f'{MOD}:acoustic/room_{i}', 'attenuation_distance': 24} for i in range(1, 3)]}
sounds['shot_muffled'] = {'subtitle': f'subtitles.{MOD}.shot_muffled', 'sounds': [{'name': f'{MOD}:acoustic/muffled_{i}'} for i in range(1, 4)]}
write(f'assets/{MOD}/sounds.json', sounds)
ACOUSTICS = {
    'subtitles.modernarms.bullet_crack': ('Geschoss knallt vorbei', 'Bullet cracks past'),
    'subtitles.modernarms.shot_muffled': ('Schuss hinter der Wand', 'Shot behind a wall'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in ACOUSTICS.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- more advancements (record/Achievements.java awards the "done" ones)
def done():
    return {'done': {'trigger': 'minecraft:impossible'}}


def dealer_trade(items=None):
    c = {'villager': {'type': M('arms_dealer')}}
    if items: c['item'] = {'items': items}
    return {'trigger': 'minecraft:villager_trade', 'conditions': c}


RUIN_IDS = ['ruin_radar', 'ruin_missile', 'ruin_sub_pen']
ADV2 = [
    ('fob_founded', 'gunsmith_table', 'fob_planner', 'goal', done(), None, 50,
     'Eigene Basis', 'Home Base', 'Gründe einen Stützpunkt mit dem Stützpunkt-Planer', 'Found a base with the base planner', False),
    ('recruit', 'fob_founded', 'barracks', 'task', done(), None, 0,
     'Antreten!', 'Fall In!', 'Wirb in der Kaserne einen Soldaten an', 'Recruit a soldier at the barracks', False),
    ('first_mission', 'fob_founded', 'military_map', 'task', done(), None, 0,
     'Auftrag ausgeführt', 'Mission Accomplished', 'Erfülle einen Auftrag vom Lagetisch', 'Complete a mission from the situation table', False),
    ('mission_veteran', 'first_mission', 'military_map', 'challenge', done(), None, 100,
     'Alter Hase', 'Old Hand', 'Erfülle zehn Aufträge', 'Complete ten missions', False),
    ('recon', 'first_mission', 'binoculars', 'task', done(), None, 0,
     'Augen und Ohren', 'Eyes and Ears', 'Kläre drei Punkte eines Aufklärungsauftrags auf', 'Reconnoitre three points of a reconnaissance mission', False),
    ('attack_repelled', 'fob_founded', 'siren', 'goal', done(), None, 50,
     'Stellung gehalten', 'Holding the Line', 'Wehre einen Angriff auf deine Basis ab', 'Beat off an attack on your base', False),
    ('outpost_built', 'fob_founded', 'outpost_planner', 'task', done(), None, 0,
     'Vorgeschoben', 'Pushing Forward', 'Errichte einen Außenposten', 'Set up an outpost', False),
    ('cruise_launch', 'fob_founded', 'cruise_missile', 'challenge', done(), None, 150,
     'Langer Arm', 'Long Reach', 'Starte einen Marschflugkörper aus dem Raketensilo', 'Launch a cruise missile from the silo', False),
    ('commander', 'mercenary', 'military_map', 'challenge', done(), None, 100,
     'Kopfgeld', 'Bounty', 'Schalte einen Söldner-Kommandeur aus', 'Take out a mercenary commander', False),
    ('village_ally', 'mercenary', 'emerald', 'task', done(), None, 0,
     'Freund und Helfer', 'Good Neighbours', 'Wehre einen Überfall auf ein Dorf ab – es steht dann zu dir', 'Beat off a raid on a village - it stands by you then', False),
    ('nation_defeated', 'mercenary', 'radio_desk', 'challenge', done(), None, 200,
     'Kapitulation', 'Surrender', 'Nimm den Kommandoposten einer Großmacht ein', 'Take the command post of a great power', False),
    ('cache_found', 'mercenary', 'cache_note', 'task', done(), None, 0,
     'Schatzsucher', 'Treasure Hunter', 'Finde ein vergrabenes Waffenlager', 'Find a buried weapons cache', False),
    ('events', 'mercenary', 'signal_flare', 'task', done(), None, 0,
     'Immer zur Stelle', 'First on Scene', 'Erledige drei Ereignisse unterwegs (Absturz, Jeep, Notsignal)', 'Handle three events out in the land (crash, jeep, distress call)', False),
    ('frogman', 'root', 'diving_mask', 'task', {'m': has(M('diving_mask')), 'o': has(M('oxygen_tank')), 'f': has(M('swim_fins'))}, None, 0,
     'Froschmann', 'Frogman', 'Besitze Tauchmaske, Sauerstoffflasche und Flossen', 'Own a diving mask, an oxygen tank and fins', False),
    ('wreck_looted', 'frogman', 'oxygen_tank', 'task', done(), None, 0,
     'Tiefseebergung', 'Deep Salvage', 'Plündere ein Wrack am Meeresgrund', 'Loot a wreck on the sea bed', False),
    ('ruin_found', 'root', 'facility_lamp', 'task', {n: visit(M(n)) for n in RUIN_IDS}, [RUIN_IDS], 0,
     'Vergessene Anlage', 'Forgotten Installation', 'Betritt eine verlassene Militäranlage', 'Enter an abandoned military installation', False),
    ('vault_opened', 'ruin_found', 'keycard', 'goal', done(), None, 50,
     'Tresorknacker', 'Safecracker', 'Öffne eine Tresortür mit der Schlüsselkarte', 'Open a vault door with the keycard', False),
    ('intel_read', 'vault_opened', 'intel_file', 'task', done(), None, 0,
     'Streng geheim', 'Top Secret', 'Lies eine Geheimakte', 'Read a secret file', False),
    ('all_ruins', 'ruin_found', 'emergency_generator', 'challenge', {n: visit(M(n)) for n in RUIN_IDS}, None, 150,
     'Kalter Krieg', 'Cold War', 'Betritt eine Radarstation, eine Raketenstellung und einen U-Boot-Bunker',
     'Enter a radar station, a missile site and a submarine pen', False),
    ('dealer_trade', 'gunsmith_trade', 'emerald', 'task', {'t': dealer_trade()}, None, 0,
     'Unter der Hand', 'Under the Counter', 'Kaufe etwas beim fahrenden Waffenhändler', 'Buy something from the travelling arms dealer', False),
    ('dealer_vehicle', 'dealer_trade', 'little_bird', 'challenge', {'t': dealer_trade([M(v) for v in ('little_bird', 'fennek', 'wiesel', 'mrap', 'patrol_boat')])}, None, 100,
     'Aus zweiter Hand', 'Pre-owned', 'Kaufe dem Waffenhändler ein ganzes Fahrzeug ab', 'Buy a whole vehicle from the arms dealer', False),
]
for (aid, parent, icon, frame, crit, req, xp, tde, ten, dde, den, hidden) in ADV2:
    display = {'icon': {'id': ('minecraft:' if icon in ICON_NS else f'{MOD}:') + icon},
               'title': {'translate': f'advancements.{MOD}.{aid}.title'},
               'description': {'translate': f'advancements.{MOD}.{aid}.description'},
               'frame': frame, 'show_toast': True, 'announce_to_chat': True, 'hidden': hidden}
    adv = {'display': display, 'criteria': crit, 'parent': f'{MOD}:{parent}'}
    if req: adv['requirements'] = req
    if xp: adv['rewards'] = {'experience': xp}
    write(f'data/{MOD}/advancement/{aid}.json', adv)
VIEWERS = {
    'jei.modernarms.gunsmith': ('Waffenwerkbank: Aufsätze', 'Gunsmith Table: Attachments'),
    'emi.category.modernarms.gunsmith': ('Waffenwerkbank: Aufsätze', 'Gunsmith Table: Attachments'),
    'jei.modernarms.reloading_press': ('Wiederladepresse', 'Reloading Press'),
    'emi.category.modernarms.reloading_press': ('Wiederladepresse', 'Reloading Press'),
    'jei.modernarms.refinery': ('Raffinerie', 'Refinery'),
    'emi.category.modernarms.refinery': ('Raffinerie', 'Refinery'),
    'jei.modernarms.refinery.litres': ('= %s l Diesel', '= %s l diesel'),
    'jei.modernarms.refinery.heat': ('Hitze: Feuer oder Brennstoff', 'Heat: a fire or fuel'),
    'tag.item.modernarms.biomass': ('Biomasse', 'Biomass'),
    'tag.item.modernarms.biomass_dense': ('Biomasse (dicht)', 'Dense Biomass'),
    'tag.item.modernarms.blueprints': ('Baupläne', 'Blueprints'),
    'tag.item.modernarms.guns': ('Schusswaffen', 'Guns'),
    'jei.modernarms.slot.optic': ('Optik', 'Optic'),
    'jei.modernarms.slot.muzzle': ('Mündung', 'Muzzle'),
    'jei.modernarms.slot.underbarrel': ('Unterlauf', 'Underbarrel'),
    'jei.modernarms.slot.magazine': ('Magazin', 'Magazine'),
    'jei.modernarms.slot.side': ('Seitenschiene', 'Side rail'),
    'jei.modernarms.blueprint_needed': ('Bauplan muss gelernt sein (Rechtsklick auf den Bauplan)', 'The blueprint must be learned (right-click it)'),
    'jei.modernarms.info.keycard': ('Liegt in einem Büro der verlassenen Militäranlagen (oder beim Waffenhändler). Öffnet mit Rechtsklick eine Tresortür; die Karte ist danach weg.',
                                    'Lies in an office of the abandoned military installations (or with the arms dealer). Right-click a vault door to open it; the card is used up.'),
    'jei.modernarms.info.intel_file': ('Aus den Tresoren der Anlagen (oder vom Waffenhändler). Rechtsklick: lesen – alle Feindstellungen und Anlagen im Umkreis von 1000 Blöcken kommen auf die Karte.',
                                       'From the vaults of the installations (or the arms dealer). Right-click to read - every enemy site and installation within 1000 blocks goes onto the map.'),
    'jei.modernarms.info.ruins': ('In den verlassenen Anlagen: das Notstromaggregat (Rechtsklick) schaltet alle Deckenlampen im Umkreis von 48 Blöcken ein. Beides lässt sich auch bauen.',
                                  'In the abandoned installations: the emergency generator (right-click) switches on every facility lamp within 48 blocks. Both can be crafted too.'),
    'jei.modernarms.info.cache_note': ('Tragen manche Söldner bei sich. Rechtsklick: lesen – ein Suchgebiet kommt auf die Karte; unter dem Steinhaufen liegt eine Kiste mit seltener Beute.',
                                       'Some mercenaries carry one. Right-click to read - a search area goes onto the map; under the cairn lies a box of rare loot.'),
    'jei.modernarms.info.blueprint': ('Rechtsklick lernt den Bauplan für immer – danach lassen sich die Waffen und Teile, die er zeigt, bauen. Zu finden in Kisten, bei Kommandeuren, Händlern und als Lohn für Aufträge.',
                                      'Right-click learns the blueprint for good - after that the guns and parts it shows can be crafted. Found in chests, on commanders, with traders and as mission pay.'),
    'jei.modernarms.info.vehicle': ('Fahrzeuge baut die Fahrzeughalle deiner Basis (am Fahrzeug-Terminal) aus den gezeigten Teilen – die Rezepte sind die Kosten. Manche bringt auch der Waffenhändler.',
                                    'Vehicles are built by the vehicle hall of your base (at the vehicle terminal) from the parts shown - the recipes are the cost. The arms dealer sometimes brings some.'),
    'jei.modernarms.info.casing': ('Leere Hülsen fliegen beim Schießen heraus. An der Wiederladepresse werden daraus mit Schwarzpulver und Eisennuggets neue Patronen.',
                                   'Empty cases fly out as you shoot. At the reloading press they become fresh rounds with gunpowder and iron nuggets.'),
    'jei.modernarms.info.planner': ('Der Stützpunkt-Planer gründet deine Basis nach festem Plan (dort hinstellen, wo das Haupttor hin soll, Rechtsklick, Rechtsklick). Der Außenposten-Planer setzt ab 300 Blöcken Abstand einen Außenposten.',
                                    'The base planner founds your base after a fixed plan (stand where the main gate should go, right-click, right-click). The outpost planner sets an outpost from 300 blocks away.'),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for (aid, parent, icon, frame, crit, req, xp, tde, ten, dde, den, hidden) in ADV2:
        L[f'advancements.{MOD}.{aid}.title'] = tde if code == 'de_de' else ten
        L[f'advancements.{MOD}.{aid}.description'] = dde if code == 'de_de' else den
    for k, (de, en) in VIEWERS.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)

# ---------------------------------------------------------------- the nations (nation/*.java)
NATIONS_LANG = {
    'nation.modernarms.west': ('Westallianz', 'Western Alliance'),
    'nation.modernarms.east': ('Ostblock', 'Eastern Bloc'),
    'nation.modernarms.peoples': ('Volksrepublik', "People's Republic"),
    'entity.modernarms.nation_soldier': ('Soldat', 'Soldier'),
    'entity.modernarms.nation_soldier.west': ('Soldat der Westallianz', 'Western Alliance Soldier'),
    'entity.modernarms.nation_soldier.east': ('Soldat des Ostblocks', 'Eastern Bloc Soldier'),
    'entity.modernarms.nation_soldier.peoples': ('Soldat der Volksrepublik', "People's Republic Soldier"),
    'map.modernarms.nation_base': ('Basis einer Großmacht', 'Base of a great power'),
    'map.modernarms.nation_base_west': ('Basis der Westallianz', 'Western Alliance Base'),
    'map.modernarms.nation_base_east': ('Basis des Ostblocks', 'Eastern Bloc Base'),
    'map.modernarms.nation_base_peoples': ('Basis der Volksrepublik', "People's Republic Base"),
    'message.modernarms.nation.standing.war': ('Krieg! %s betrachtet uns als Feind.', 'War! %s regards us as the enemy.'),
    'message.modernarms.nation.standing.neutral': ('%s steht uns jetzt neutral gegenüber.', '%s is now neutral towards us.'),
    'message.modernarms.nation.standing.ally': ('Bündnis! %s steht an unserer Seite.', 'Alliance! %s stands at our side.'),
    'message.modernarms.nation.war': ('Funk: Krieg zwischen %s und %s!', 'Radio: war between %s and %s!'),
    'message.modernarms.nation.peace': ('Funk: Waffenstillstand zwischen %s und %s.', 'Radio: ceasefire between %s and %s.'),
    'message.modernarms.nation.grows': ('Aufklärung: %s baut ihre Basis weiter aus.', 'Recon: %s is building up its base.'),
    'message.modernarms.nation.found': ('Basis gesichtet: %s – auf der Karte eingetragen.', 'Base sighted: %s – marked on the map.'),
    'message.modernarms.nation.theft': ('%s nimmt dir den Diebstahl ihres Fahrzeugs übel.', '%s resents the theft of their vehicle.'),
    'message.modernarms.nation.outrage': ('%s ist empört: Du hast einen ihrer Soldaten getötet.', '%s is outraged: you killed one of their soldiers.'),
    'message.modernarms.diplomacy.gift': ('%s nimmt das Geschenk dankend an.', '%s gratefully accepts the gift.'),
    'message.modernarms.diplomacy.gift_no': ('Kein Geschenk möglich (im Krieg oder zu wenig Smaragde).', 'No gift possible (at war or not enough emeralds).'),
    'message.modernarms.diplomacy.peace_refused': ('%s lehnt ab – sie hassen uns zu sehr.', '%s refuses – they hate us too much.'),
    'message.modernarms.diplomacy.alliance_refused': ('%s lehnt ab – sie trauen uns noch nicht.', '%s refuses – they do not trust us yet.'),
    'message.modernarms.diplomacy.no_emeralds': ('Nicht genug Smaragde.', 'Not enough emeralds.'),
    'screen.modernarms.diplomacy': ('Diplomatie', 'Diplomacy'),
    'screen.modernarms.diplomacy.emeralds': ('Smaragde: %s', 'Emeralds: %s'),
    'screen.modernarms.diplomacy.standing.war': ('Krieg', 'War'),
    'screen.modernarms.diplomacy.standing.neutral': ('Neutral', 'Neutral'),
    'screen.modernarms.diplomacy.standing.ally': ('Verbündet', 'Allied'),
    'screen.modernarms.diplomacy.base_known': ('Basis: Stufe %s/%s · %s Blöcke %s', 'Base: stage %s/%s · %s blocks %s'),
    'screen.modernarms.diplomacy.base_rumour': ('Basis: Stufe %s/%s · etwa %s Blöcke %s (noch nicht gesichtet)',
                                                'Base: stage %s/%s · about %s blocks %s (not yet sighted)'),
    'screen.modernarms.diplomacy.base_none': ('Basis: unbekannt', 'Base: unknown'),
    'screen.modernarms.diplomacy.at_peace': ('Mit niemandem im Krieg', 'At war with nobody'),
    'screen.modernarms.diplomacy.at_war': ('Im Krieg mit: %s', 'At war with: %s'),
    'screen.modernarms.diplomacy.gift': ('Geschenk (%s Smaragde)', 'Gift (%s emeralds)'),
    'screen.modernarms.diplomacy.alliance': ('Bündnis (%s Smaragde)', 'Alliance (%s emeralds)'),
    'screen.modernarms.diplomacy.peace': ('Frieden (%s Smaragde)', 'Peace (%s emeralds)'),
    'screen.modernarms.diplomacy.end_alliance': ('Bündnis kündigen', 'End alliance'),
    'screen.modernarms.diplomacy.war': ('Krieg erklären', 'Declare war'),
    'screen.modernarms.diplomacy.war_sure': ('Wirklich Krieg?', 'Really war?'),
    'screen.modernarms.diplomacy.trade': ('Handel', 'Trade'),
    'screen.modernarms.trade': ('Quartiermeister – %s', 'Quartermaster – %s'),
    'message.modernarms.trade.refused': ('%s handelt nur mit Verbündeten.', '%s trades with allies only.'),
    'message.modernarms.nation.attack_base': ('Achtung: Ein Trupp (%s) rückt von %s auf die Basis vor!', 'Alert: a squad (%s) is moving on the base from the %s!'),
    'message.modernarms.nation.attack': ('Achtung: Ein Trupp (%s) rückt von %s auf dich vor!', 'Alert: a squad (%s) is closing in on you from the %s!'),
    'message.modernarms.nation.attack_beaten': ('Angriff abgewehrt – der Trupp (%s) ist aufgerieben.', 'Attack beaten off – the squad (%s) is wiped out.'),
    'message.modernarms.nation.battle': ('Gefecht an der Basis (%2$s): %1$s greift an!', 'Fighting at the base (%2$s): %1$s attacks!'),
    'message.modernarms.nation.battle_beaten': ('Angriff abgewehrt: %2$s hält die Basis gegen %1$s.', 'Attack beaten off: %2$s holds its base against %1$s.'),
    'message.modernarms.nation.front': ('Frontbericht: %s gewinnt Boden gegen %s.', 'Front report: %s gains ground against %s.'),
    'bossbar.modernarms.nation': ('Hauptquartier – %s', 'Headquarters – %s'),
    'bossbar.modernarms.nation.taking': ('Hauptquartier – %s (wird eingenommen)', 'Headquarters – %s (being taken)'),
    'bossbar.modernarms.nation.contested': ('Hauptquartier – %s (umkämpft)', 'Headquarters – %s (contested)'),
    'message.modernarms.nation.taking': ('Du nimmst den Kommandoposten (%s) ein – halte ihn, bis der Balken leer ist!', 'You are taking the command post (%s) – hold it until the bar is empty!'),
    'message.modernarms.nation.defeated': ('Kapitulation: %s gibt die Basis auf und bittet um Frieden. Die Besatzung hat die Waffen gestreckt, der Tribut liegt am Kommandoposten.', 'Surrender: %s gives up its base and asks for peace. The garrison has laid down its arms; the tribute is at the command post.'),
    'message.modernarms.nation.reoccupied': ('%s hat seine Basis wieder besetzt und baut sie neu auf.', '%s has moved back into its base and is building it up again.'),
    'message.modernarms.nation.relief': ('Verstärkung: %s schickt einen Trupp zu deiner Unterstützung.', 'Reinforcements: %s is sending a squad to help you.'),
    'item.modernarms.west_light_heli': ('Leichter Hubschrauber AH-6 (Westallianz)', 'AH-6 Light Helicopter (Western Alliance)'),
    'entity.modernarms.west_light_heli': ('Leichter Hubschrauber AH-6 (Westallianz)', 'AH-6 Light Helicopter (Western Alliance)'),
    'item.modernarms.west_heli': ('Kampfhubschrauber (Westallianz)', 'Attack Helicopter (Western Alliance)'),
    'entity.modernarms.west_heli': ('Kampfhubschrauber (Westallianz)', 'Attack Helicopter (Western Alliance)'),
    'message.modernarms.nation.recon': ('Aufklärung (%s): Ausbaustufe %s von %s, etwa %s Soldaten, %s Fahrzeuge (%s Panzer, %s Hubschrauber), %s Geschütze. Auf der Karte vermerkt.', 'Reconnaissance (%s): stage %s of %s, about %s soldiers, %s vehicles (%s tanks, %s helicopters), %s guns. Noted on the map.'),
    'map.modernarms.intel.none': ('Nicht aufgeklärt – mit Fernglas oder Drohne einen Punkt darin markieren', 'Not scouted – mark a point in it with binoculars or a drone'),
    'map.modernarms.intel.today': ('Aufgeklärt heute', 'Scouted today'),
    'map.modernarms.intel.days': ('Aufgeklärt vor %s Tagen', 'Scouted %s days ago'),
    'map.modernarms.intel.stage': ('Ausbaustufe %s von %s · etwa %s Soldaten', 'Stage %s of %s · about %s soldiers'),
    'map.modernarms.intel.vehicles': ('%s Fahrzeuge (%s Panzer, %s Hubschrauber) · %s Geschütze', '%s vehicles (%s tanks, %s helicopters) · %s guns'),
    'screen.modernarms.diplomacy.mission': ('Auftrag (%s Smaragde)', 'Mission (%s emeralds)'),
    'screen.modernarms.diplomacy.mission_tip': ('%s – zahlt %s Smaragde und verbessert die Beziehung. Ziel und Weg stehen danach auf der Karte.', '%s – pays %s emeralds and improves the relation. Target and way are then on the map.'),
    'screen.modernarms.diplomacy.mission_active': ('Läuft: %s', 'Under way: %s'),
    'screen.modernarms.diplomacy.mission_none': ('Heute kein Auftrag', 'No mission today'),
    'message.modernarms.mission.patron': ('Auftrag im Namen von %s angenommen.', 'Mission taken on for %s.'),
    'message.modernarms.mission.patron_done': ('%s dankt dir für den Auftrag – die Beziehung ist besser geworden.', '%s thanks you for the mission – the relation has improved.'),
    'screen.modernarms.missions.patron': ('für %s', 'for %s'),
    # the great powers' vehicles
    'item.modernarms.east_tank': ('Kampfpanzer T-90 (Ostblock)', 'T-90 Main Battle Tank (Eastern Bloc)'),
    'entity.modernarms.east_tank': ('Kampfpanzer T-90 (Ostblock)', 'T-90 Main Battle Tank (Eastern Bloc)'),
    'item.modernarms.peoples_tank': ('Kampfpanzer Typ 99 (Volksrepublik)', "Type 99 Main Battle Tank (People's Republic)"),
    'entity.modernarms.peoples_tank': ('Kampfpanzer Typ 99 (Volksrepublik)', "Type 99 Main Battle Tank (People's Republic)"),
    'item.modernarms.east_ifv': ('Schützenpanzer BMP-3 (Ostblock)', 'BMP-3 Fighting Vehicle (Eastern Bloc)'),
    'entity.modernarms.east_ifv': ('Schützenpanzer BMP-3 (Ostblock)', 'BMP-3 Fighting Vehicle (Eastern Bloc)'),
    'item.modernarms.peoples_ifv': ('Leichter Panzer ZTD (Volksrepublik)', "ZTD Light Tank (People's Republic)"),
    'entity.modernarms.peoples_ifv': ('Leichter Panzer ZTD (Volksrepublik)', "ZTD Light Tank (People's Republic)"),
    'item.modernarms.east_jeep': ('Panzerwagen Tigr (Ostblock)', 'Tigr Armoured Car (Eastern Bloc)'),
    'entity.modernarms.east_jeep': ('Panzerwagen Tigr (Ostblock)', 'Tigr Armoured Car (Eastern Bloc)'),
    'item.modernarms.peoples_jeep': ('Geländewagen Mengshi (Volksrepublik)', "Mengshi 4x4 (People's Republic)"),
    'entity.modernarms.peoples_jeep': ('Geländewagen Mengshi (Volksrepublik)', "Mengshi 4x4 (People's Republic)"),
    'item.modernarms.east_light_heli': ('Leichter Hubschrauber (Ostblock)', 'Light Helicopter (Eastern Bloc)'),
    'entity.modernarms.east_light_heli': ('Leichter Hubschrauber (Ostblock)', 'Light Helicopter (Eastern Bloc)'),
    'item.modernarms.peoples_light_heli': ('Leichter Hubschrauber Z-11 (Volksrepublik)', "Z-11 Light Helicopter (People's Republic)"),
    'entity.modernarms.peoples_light_heli': ('Leichter Hubschrauber Z-11 (Volksrepublik)', "Z-11 Light Helicopter (People's Republic)"),
    'item.modernarms.east_heli': ('Kampfhubschrauber Mi-24 (Ostblock)', 'Mi-24 Gunship (Eastern Bloc)'),
    'entity.modernarms.east_heli': ('Kampfhubschrauber Mi-24 (Ostblock)', 'Mi-24 Gunship (Eastern Bloc)'),
    'item.modernarms.peoples_heli': ('Kampfhubschrauber Z-10 (Volksrepublik)', "Z-10 Attack Helicopter (People's Republic)"),
    'entity.modernarms.peoples_heli': ('Kampfhubschrauber Z-10 (Volksrepublik)', "Z-10 Attack Helicopter (People's Republic)"),
}
for code in ('de_de', 'en_us'):
    path = os.path.join(ROOT, f'assets/{MOD}/lang/{code}.json')
    with open(path, encoding='utf-8') as f:
        L = json.load(f)
    for k, (de, en) in NATIONS_LANG.items():
        L[k] = de if code == 'de_de' else en
    write(f'assets/{MOD}/lang/{code}.json', L)
