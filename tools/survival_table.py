#!/usr/bin/env python3
"""Turns the vehicle survival measurement (run-gametest/survival_report.csv, from
`./gradlew runGameTestServer -Preport=true`) into docs/FAHRZEUGTEST.md. Run: cd tools && python3 survival_table.py"""
import csv, os

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, '..', 'run-gametest', 'survival_report.csv')
INF = os.path.join(HERE, '..', 'run-gametest', 'infantry_report.csv')
OUT = os.path.join(HERE, '..', 'docs', 'FAHRZEUGTEST.md')
# shots a second: vehicle weapons at their rate, infantry with the AI's bursts and pauses, a nation's SAM post with its pauses
RATE = {'rifle_ak74': 3.2, 'mg_pkm': 5.2, 'sniper_svd': 2.0, 'hmg': 9.2, 'coax': 11.7, 'gl40': 1.8, 'autocannon': 3.3,
        'chain_gun': 10, 'hydra': 5, 'mortar': 0.33, 'cannon_he': 0.2, 'cannon_ap': 0.2, 'atgm': 0.2, 'sam': 0.22,
        'flak': 9.2, 'rpg7': 0.2}
NAMES = {'rifle_ak74': 'Gewehr', 'mg_pkm': 'MG', 'sniper_svd': 'SVD', 'hmg': '.50', 'coax': 'Koax', 'gl40': 'GMW',
         'autocannon': '25 mm', 'chain_gun': '30 mm', 'hydra': 'Hydra', 'mortar': 'Mörser', 'cannon_he': '120 HE',
         'cannon_ap': '120 AP', 'atgm': 'ATGM', 'rpg7': 'RPG', 'sam': 'SAM'}
ORDER = list(NAMES)


def cell(r, t):
    if r['result'] == 'immune' or int(r['shots']) >= 400:
        return '–'
    s = int(r['shots'])
    sec = s / RATE[t]
    return f"{s} ({sec:.0f} s)" if sec >= 10 else f"{s} ({sec:.1f} s)"


def main():
    rows = list(csv.DictReader(open(SRC), delimiter=';'))
    d = {}
    for r in rows:
        d.setdefault(r['vehicle'], {})[r['threat']] = r
    out = ['# Fahrzeugtest: Treffer bis zur Zerstörung', '',
           'Gemessen mit `./gradlew runGameTestServer -Preport=true` (devtest `SurvivalReport`), Tabelle mit '
           '`tools/survival_table.py`.',
           'Jedes eigene Fahrzeug steht leer und ohne Umbausätze auf freiem Feld; jede Waffe feuert echte Geschosse aus '
           'wenigen Blöcken Entfernung auf die Mitte, bis es zerstört ist.',
           'Zahl = Treffer, in Klammern die Zeit bei Dauerfeuer einer Waffe, wenn **jeder** Schuss trifft (Infanterie mit '
           'dem Rhythmus der KI: Feuerstöße und Pausen). Alle Waffen der Gegner – Gewehre, Fahrzeuge, Geschütze – mit '
           'ihrem Schadensfaktor 0,6; RPG und Flak gibt es nur auf deiner Seite (voller Schaden).',
           'Im echten Gefecht dauert es deutlich länger (Fehlschüsse, Bewegung, Deckung, Täuschkörper gegen Lenkraketen). '
           '„–“ = keine Wirkung (oder mehr als 400 Treffer).', '',
           '| Fahrzeug | LP | Panzerung | ' + ' | '.join(NAMES[t] for t in ORDER) + ' |',
           '|' + '---|' * (3 + len(ORDER))]
    for v, m in d.items():
        r0 = next(iter(m.values()))
        out.append(f"| {v} | {float(r0['health']):.0f} | {float(r0['armor_class']):.2f} | "
                   + ' | '.join(cell(m[t], t) for t in ORDER) + ' |')
    out += ['', 'Feuerraten (Schuss/s): ' + ' · '.join(f"{NAMES[t]} {str(RATE[t]).replace('.', ',')}" for t in ORDER)]
    if os.path.exists(INF):
        inf = list(csv.DictReader(open(INF), delimiter=';'))
        out += ['', '## Infanterie: Körpertreffer bis zum Fall (20 Blöcke, keine Kopftreffer)', '',
                '**Deine Waffen** gegen Söldner-Schützen (24 LP), Söldner-MG mit Plattenträger und Helm (36 LP) und '
                'Soldaten der Großmächte (Plattenträger und Helm):', '',
                '| Waffe | Söldner-Schütze | Söldner-MG (Platten) | Nationensoldat |', '|---|---|---|---|']
        guns = []
        for r in inf:
            if r['shooter'] == 'player' and r['gun'] not in guns:
                guns.append(r['gun'])
        get = lambda g, t, sh: next((r['shots'] for r in inf if r['gun'] == g and r['target'] == t and r['shooter'] == sh), '?')
        for g in guns:
            out.append(f"| {g} | {get(g, 'merc_rifleman', 'player')} | {get(g, 'merc_mg_plates', 'player')} | {get(g, 'nation_soldier', 'player')} |")
        out += ['', '**Waffen der Gegner** (Schadensfaktor 0,6) gegen dich (20 LP):', '',
                '| Waffe | ohne Schutz | mit Helm und Plattenträger |', '|---|---|---|']
        eg = []
        for r in inf:
            if r['shooter'] == 'enemy' and r['gun'] not in eg:
                eg.append(r['gun'])
        for g in eg:
            out.append(f"| {g} | {get(g, 'player_bare', 'enemy')} | {get(g, 'player_helmet_plates', 'enemy')} |")
    open(OUT, 'w').write('\n'.join(out) + '\n')


if __name__ == '__main__':
    main()
