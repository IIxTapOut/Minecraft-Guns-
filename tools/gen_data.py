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
        'remington_870', 'benelli_m4', 'svd', 'm24', 'barrett_m82', 'm249', 'pkm']

# ------------------------------------------------------------------ recipes
def shaped(name, pattern, keys, result, count=1, group=None):
    key = {}
    for k, v in keys.items():
        key[k] = {'tag': v[1:]} if v.startswith('#') else {'item': v}
    r = {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': pattern, 'key': key,
         'result': {'id': result, 'count': count}}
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
}
for gun, (pat, keys) in gun_recipes.items():
    shaped(gun, pat, keys, M(gun), group='guns')

# ammo: copper case + gunpowder charge + iron projectile
ammo = {
    'ammo_9mm':     ([C, G, N], 24),
    'ammo_45acp':   ([C, G, N, N], 20),
    'ammo_50ae':    ([C, C, G, N, N], 12),
    'ammo_57x28':   ([C, G, N, F], 30),
    'ammo_556':     ([C, G, G, N], 24),
    'ammo_762x39':  ([C, G, G, N, N], 20),
    'ammo_762x54r': ([C, C, G, G, N, N], 16),
    'ammo_762x51':  ([C, C, G, G, N, N, N], 16),
    'ammo_12g':     (['minecraft:paper', C, G, N, N, N], 12),
    'ammo_50bmg':   ([C, C, C, G, G, G, I], 8),
}
for name, (ing, count) in ammo.items():
    shapeless(name, ing, M(name), count, group='ammo')
# variants: AP = hardened steel core (iron + flint), tracer = glowstone pyrotechnic charge in the base
AP_CALS = ['ammo_556', 'ammo_762x39', 'ammo_762x54r', 'ammo_762x51', 'ammo_50bmg', 'ammo_57x28']
TRACER_CALS = ['ammo_556', 'ammo_762x39', 'ammo_762x54r', 'ammo_762x51', 'ammo_50bmg']
for name in AP_CALS:
    shapeless(f'{name}_ap', [M(name)] * 8 + [I], M(f'{name}_ap'), 8, group='ammo_ap')
for name in TRACER_CALS:
    shapeless(f'{name}_tracer', [M(name)] * 8 + ['minecraft:glowstone_dust'], M(f'{name}_tracer'), 8, group='ammo_tracer')
shapeless('ammo_12g_slug', ['minecraft:paper', C, G, I], M('ammo_12g_slug'), 6, group='ammo')

# attachments
shaped('red_dot', [' G ', 'IRI'], {'G': 'minecraft:glass_pane', 'I': I, 'R': 'minecraft:redstone'}, M('red_dot'))
shaped('acog', [' S ', 'IRI'], {'S': SG, 'I': I, 'R': 'minecraft:redstone'}, M('acog'))
shaped('suppressor', ['IWI', 'IWI'], {'I': I, 'W': '#minecraft:wool'}, M('suppressor'))
shaped('grip', ['II', ' L'], {'I': I, 'L': 'minecraft:leather'}, M('grip'))
shaped('extended_mag', ['ITI', 'III'], {'I': I, 'T': 'minecraft:tripwire_hook'}, M('extended_mag'))
write(f'data/{MOD}/recipe/attach_attachment.json', {'type': f'{MOD}:attachment', 'category': 'equipment'})

# ------------------------------------------------------------------ damage types & tags
write(f'data/{MOD}/damage_type/bullet.json', {'message_id': f'{MOD}.bullet', 'exhaustion': 0.1, 'scaling': 'never'})
write(f'data/{MOD}/damage_type/headshot.json', {'message_id': f'{MOD}.headshot', 'exhaustion': 0.1, 'scaling': 'never'})
dt = [f'{MOD}:bullet', f'{MOD}:headshot']
write('data/minecraft/tags/damage_type/bypasses_cooldown.json', {'values': dt})
write('data/minecraft/tags/damage_type/no_knockback.json', {'values': dt})
write('data/minecraft/tags/damage_type/is_player_attack.json', {'values': []})
os.remove(os.path.join(ROOT, 'data/minecraft/tags/damage_type/is_player_attack.json'))

# ------------------------------------------------------------------ sounds.json
sounds = {}
def snd(name, files, subtitle):
    sounds[name] = {'subtitle': f'subtitles.{MOD}.{subtitle}',
                    'sounds': [{'name': f'{MOD}:{f}', 'attenuation_distance': 16} for f in files]}
for g in GUNS:
    snd(f'{g}_shot', [f'shot/{g}_{i}' for i in range(1, 4)], 'shot')
snd('suppressed_pistol', [f'shot/suppressed_pistol_{i}' for i in range(1, 4)], 'suppressed')
snd('suppressed_rifle', [f'shot/suppressed_rifle_{i}' for i in range(1, 4)], 'suppressed')
for c in ('pistol', 'rifle', 'heavy'):
    snd(f'distant_{c}', [f'shot/distant_{c}_{i}' for i in range(1, 4)], 'distant_shot')
snd('slide_release', ['mech/slide_release'], 'reload')
snd('grenade_explosion', [f'grenade/explosion_{i}' for i in range(1, 4)], 'explosion')
snd('flashbang', ['grenade/flashbang'], 'flashbang')
snd('grenade_pin', ['grenade/pin'], 'grenade_pin')
for n, sub in [('mag_out', 'reload'), ('mag_in', 'reload'), ('charge', 'reload'), ('bolt', 'bolt'),
               ('pump', 'pump'), ('shell_insert', 'reload'), ('belt', 'reload'), ('dry_fire', 'dry_fire'),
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
}
ammo_names = {
    'ammo_9mm': '9×19mm', 'ammo_45acp': '.45 ACP', 'ammo_50ae': '.50 AE', 'ammo_57x28': '5,7×28mm',
    'ammo_556': '5,56×45mm NATO', 'ammo_762x39': '7,62×39mm', 'ammo_762x54r': '7,62×54mmR',
    'ammo_762x51': '7,62×51mm NATO', 'ammo_12g': '12 Gauge', 'ammo_50bmg': '.50 BMG',
}
ammo_names_en = {k: v.replace(',', '.') for k, v in ammo_names.items()}

def lang(de):
    L = {}
    L['itemGroup.modernarms'] = 'Modern Arms'
    for g, n in names_de.items(): L[f'item.{MOD}.{g}'] = n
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
            'extended_mag': ('Erweitertes Magazin', 'Extended Magazine')}
    for k, (d, e) in atts.items(): L[f'item.{MOD}.{k}'] = t(d, e)
    eff = {
        'red_dot': ('Zielen: -30% Streuung, leichter Zoom, schnelleres Anlegen', 'ADS: -30% spread, slight zoom, faster aiming'),
        'acog': ('4-fach Zoom mit Absehen, -50% Streuung beim Zielen, langsameres Anlegen', '4× zoom with reticle, -50% ADS spread, slower aiming'),
        'suppressor': ('Viel leiser, kein Mündungsfeuer, für Wärter unhörbar, -15% Rückstoß, -10% Schaden', 'Much quieter, no muzzle flash, inaudible to wardens, -15% recoil, -10% damage'),
        'grip': ('-30% Rückstoß, -20% Streuung aus der Hüfte', '-30% recoil, -20% hip-fire spread'),
        'extended_mag': ('+50% Magazinkapazität (Schrotflinten +2), +15% Nachladezeit', '+50% magazine capacity (shotguns +2), +15% reload time'),
    }
    for k, (d, e) in eff.items(): L[f'tooltip.{MOD}.attachment.{k}'] = t(d, e)
    slots = {'optic': ('Optik', 'Optic'), 'muzzle': ('Mündung', 'Muzzle'), 'underbarrel': ('Unterlauf', 'Underbarrel'), 'magazine': ('Magazin', 'Magazine')}
    for k, (d, e) in slots.items(): L[f'tooltip.{MOD}.slot.{k}'] = t(d, e)
    classes = {'pistol': ('Pistole', 'Pistol'), 'smg': ('Maschinenpistole', 'Submachine Gun'), 'rifle': ('Sturmgewehr', 'Assault Rifle'),
               'shotgun': ('Schrotflinte', 'Shotgun'), 'sniper': ('Präzisionsgewehr', 'Sniper Rifle'), 'lmg': ('Leichtes Maschinengewehr', 'Light Machine Gun')}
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
    L[f'tooltip.{MOD}.controls'] = t('LMB Schießen · RMB Zielen · R Nachladen · V Feuermodus · B Munitionsart · G Aufsätze abnehmen',
                                     'LMB fire · RMB aim · R reload · V fire mode · B ammo type · G remove attachments')
    L[f'tooltip.{MOD}.attach_hint'] = t('Mit einer Waffe in die Werkbank legen, um ihn anzubringen', 'Combine with a gun in a crafting grid to attach')
    for k, (d, e) in {'semi': ('Einzelfeuer', 'Semi-auto'), 'burst': ('Feuerstoß (3)', 'Burst (3)'), 'auto': ('Dauerfeuer', 'Full-auto')}.items():
        L[f'firemode.{MOD}.{k}'] = t(d, e)
    L[f'message.{MOD}.fire_mode'] = t('Feuermodus: %s', 'Fire mode: %s')
    L[f'message.{MOD}.no_ammo'] = t('Keine Munition: %s', 'No ammo: %s')
    L[f'message.{MOD}.ammo_kind'] = t('Munition: %s', 'Ammo: %s')
    L[f'message.{MOD}.no_other_ammo'] = t('Keine andere Munitionsart dabei', 'No other ammo type in inventory')
    L[f'key.{MOD}.ammo_type'] = t('Munitionsart wechseln', 'Switch ammo type')
    kinds = {
        'ball': ('Standard', 'Ball', 'Vollmantel, Allrounder', 'Full metal jacket, all-rounder'),
        'ap': ('AP', 'AP', '+30% Rüstungsdurchschlag, durchschlägt 1 Holz-/weichen Block, -10% Schaden',
               '+30% armor penetration, pierces 1 wooden/soft block, -10% damage'),
        'tracer': ('Leuchtspur', 'Tracer', 'Sichtbare Flugbahn, kann Ziele und Brennbares entzünden, -5% Schaden',
                   'Visible trajectory, can set targets and flammable blocks alight, -5% damage'),
        'slug': ('Slug', 'Slug', 'Ein schweres Geschoss statt Schrot: präzise bis ~45 m, +20% Rüstungsdurchschlag',
                 'One heavy projectile instead of pellets: accurate to ~45 m, +20% armor penetration'),
    }
    for k, (dn, en, dd, ed) in kinds.items():
        L[f'ammo_kind.{MOD}.{k}'] = t(dn, en)
        L[f'tooltip.{MOD}.ammo_kind.{k}'] = t(dd, ed)
    L[f'tooltip.{MOD}.stat.ammo_kind'] = t('Geladen', 'Loaded')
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
            'grenade_pin': ('Sicherungsstift gezogen', 'Grenade pin pulled')}
    for k, (d, e) in subs.items(): L[f'subtitles.{MOD}.{k}'] = t(d, e)
    return L

write(f'assets/{MOD}/lang/de_de.json', lang(True))
write(f'assets/{MOD}/lang/en_us.json', lang(False))
print('data generated')
