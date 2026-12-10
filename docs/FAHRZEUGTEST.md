# Fahrzeugtest: Treffer bis zur Zerstörung

Gemessen mit `./gradlew runGameTestServer -Preport=true` (devtest `SurvivalReport`), Tabelle mit `tools/survival_table.py`.
Jedes eigene Fahrzeug steht leer und ohne Umbausätze auf freiem Feld; jede Waffe feuert echte Geschosse aus wenigen Blöcken Entfernung auf die Mitte, bis es zerstört ist.
Zahl = Treffer, in Klammern die Zeit bei Dauerfeuer einer Waffe, wenn **jeder** Schuss trifft (Infanterie mit dem Rhythmus der KI: Feuerstöße und Pausen). Alle Waffen der Gegner – Gewehre, Fahrzeuge, Geschütze – mit ihrem Schadensfaktor 0,6; RPG und Flak gibt es nur auf deiner Seite (voller Schaden).
Im echten Gefecht dauert es deutlich länger (Fehlschüsse, Bewegung, Deckung, Täuschkörper gegen Lenkraketen). „–“ = keine Wirkung (oder mehr als 400 Treffer).

| Fahrzeug | LP | Panzerung | Gewehr | MG | SVD | .50 | Koax | GMW | 25 mm | 30 mm | Hydra | Mörser | 120 HE | 120 AP | ATGM | RPG | SAM |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| jeep | 80 | 0.00 | 36 (11 s) | 30 (5.8 s) | 19 (9.5 s) | 18 (2.0 s) | 25 (2.1 s) | 2 (1.1 s) | 3 (0.9 s) | 3 (0.3 s) | 2 (0.4 s) | 1 (3.0 s) | 1 (5.0 s) | 2 (10 s) | 1 (5.0 s) | 1 (5.0 s) | 1 (4.5 s) |
| tank | 400 | 1.20 | – | – | – | – | – | 62 (34 s) | 287 (87 s) | 248 (25 s) | 27 (5.4 s) | 34 (103 s) | 13 (65 s) | 7 (35 s) | 5 (25 s) | 4 (20 s) | 26 (118 s) |
| ifv | 260 | 0.90 | – | – | – | – | – | 26 (14 s) | 21 (6.4 s) | 18 (1.8 s) | 6 (1.2 s) | 14 (42 s) | 9 (45 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 11 (50 s) |
| rocket_truck | 180 | 0.00 | 81 (25 s) | 67 (13 s) | 42 (21 s) | 39 (4.2 s) | 56 (4.8 s) | 7 (3.9 s) | 10 (3.0 s) | 9 (0.9 s) | 4 (0.8 s) | 3 (9.1 s) | 2 (10 s) | 3 (15 s) | 2 (10 s) | 2 (10 s) | 3 (14 s) |
| missile_truck | 220 | 0.00 | 99 (31 s) | 82 (16 s) | 51 (26 s) | 48 (5.2 s) | 68 (5.8 s) | 10 (5.6 s) | 13 (3.9 s) | 12 (1.2 s) | 5 (1.0 s) | 4 (12 s) | 4 (20 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 4 (18 s) |
| supply_truck | 170 | 0.00 | 77 (24 s) | 63 (12 s) | 40 (20 s) | 37 (4.0 s) | 53 (4.5 s) | 7 (3.9 s) | 10 (3.0 s) | 9 (0.9 s) | 4 (0.8 s) | 3 (9.1 s) | 2 (10 s) | 3 (15 s) | 2 (10 s) | 2 (10 s) | 3 (14 s) |
| attack_helicopter | 160 | 0.60 | – | – | – | 83 (9.0 s) | – | 11 (6.1 s) | 10 (3.0 s) | 9 (0.9 s) | 4 (0.8 s) | 7 (21 s) | 3 (15 s) | 3 (15 s) | 2 (10 s) | 2 (10 s) | 4 (18 s) |
| little_bird | 90 | 0.00 | 41 (13 s) | 34 (6.5 s) | 21 (10 s) | 20 (2.2 s) | 28 (2.4 s) | 3 (1.7 s) | 5 (1.5 s) | 5 (0.5 s) | 2 (0.4 s) | 2 (6.1 s) | 2 (10 s) | 2 (10 s) | 1 (5.0 s) | 1 (5.0 s) | 2 (9.1 s) |
| transport_helicopter | 220 | 0.30 | 237 (74 s) | 196 (38 s) | 123 (62 s) | 113 (12 s) | 163 (14 s) | 13 (7.2 s) | 14 (4.2 s) | 12 (1.2 s) | 5 (1.0 s) | 6 (18 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 5 (23 s) |
| mrap | 170 | 0.70 | – | – | – | 88 (9.6 s) | – | 18 (10 s) | 14 (4.2 s) | 12 (1.2 s) | 4 (0.8 s) | 10 (30 s) | 6 (30 s) | 3 (15 s) | 2 (10 s) | 2 (10 s) | 4 (18 s) |
| fennek | 110 | 0.55 | – | – | – | 57 (6.2 s) | – | 9 (5.0 s) | 8 (2.4 s) | 7 (0.7 s) | 3 (0.6 s) | 4 (12 s) | 2 (10 s) | 2 (10 s) | 2 (10 s) | 1 (5.0 s) | 2 (9.1 s) |
| stryker_mgs | 220 | 0.85 | – | – | – | 113 (12 s) | – | 21 (12 s) | 17 (5.2 s) | 15 (1.5 s) | 5 (1.0 s) | 11 (33 s) | 7 (35 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 9 (41 s) |
| gepard | 260 | 0.85 | – | – | – | 134 (15 s) | – | 29 (16 s) | 21 (6.4 s) | 19 (1.9 s) | 6 (1.2 s) | 16 (48 s) | 10 (50 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 12 (55 s) |
| wiesel | 120 | 0.45 | – | 107 (21 s) | 67 (34 s) | 62 (6.7 s) | 89 (7.6 s) | 7 (3.9 s) | 7 (2.1 s) | 6 (0.6 s) | 3 (0.6 s) | 3 (9.1 s) | 2 (10 s) | 2 (10 s) | 2 (10 s) | 1 (5.0 s) | 2 (9.1 s) |
| leopard2 | 460 | 1.30 | – | – | – | – | – | 91 (51 s) | 397 (120 s) | 341 (34 s) | 37 (7.4 s) | 49 (148 s) | 17 (85 s) | 7 (35 s) | 5 (25 s) | 4 (20 s) | 36 (164 s) |
| puma | 320 | 1.00 | – | – | – | – | – | 35 (19 s) | 170 (52 s) | 147 (15 s) | 16 (3.2 s) | 20 (61 s) | 10 (50 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 16 (73 s) |
| pzh2000 | 300 | 0.85 | – | – | – | 154 (17 s) | – | 34 (19 s) | 25 (7.6 s) | 22 (2.2 s) | 8 (1.6 s) | 18 (55 s) | 11 (55 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 14 (64 s) |
| m270 | 240 | 0.55 | – | – | – | 124 (13 s) | – | 19 (11 s) | 17 (5.2 s) | 15 (1.5 s) | 5 (1.0 s) | 10 (30 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 5 (23 s) |
| aav | 230 | 0.60 | – | – | – | 118 (13 s) | – | 20 (11 s) | 18 (5.5 s) | 15 (1.5 s) | 5 (1.0 s) | 11 (33 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 5 (23 s) |
| patrol_boat | 110 | 0.00 | 50 (16 s) | 41 (7.9 s) | 26 (13 s) | 24 (2.6 s) | 34 (2.9 s) | 4 (2.2 s) | 6 (1.8 s) | 5 (0.5 s) | 2 (0.4 s) | 2 (6.1 s) | 1 (5.0 s) | 2 (10 s) | 1 (5.0 s) | 1 (5.0 s) | 2 (9.1 s) |
| landing_craft | 160 | 0.50 | – | 143 (28 s) | 89 (44 s) | 83 (9.0 s) | 119 (10 s) | 10 (5.6 s) | 10 (3.0 s) | 9 (0.9 s) | 4 (0.8 s) | 4 (12 s) | 3 (15 s) | 3 (15 s) | 2 (10 s) | 2 (10 s) | 3 (14 s) |
| v22 | 260 | 0.40 | – | 232 (45 s) | 145 (72 s) | 134 (15 s) | 193 (16 s) | 18 (10 s) | 17 (5.2 s) | 15 (1.5 s) | 6 (1.2 s) | 7 (21 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 5 (23 s) |
| a10 | 360 | 0.80 | – | – | – | 185 (20 s) | – | 32 (18 s) | 25 (7.6 s) | 22 (2.2 s) | 8 (1.6 s) | 18 (55 s) | 12 (60 s) | 6 (30 s) | 4 (20 s) | 3 (15 s) | 8 (36 s) |
| f35 | 240 | 0.40 | – | 214 (41 s) | 134 (67 s) | 124 (13 s) | 178 (15 s) | 16 (8.9 s) | 15 (4.5 s) | 13 (1.3 s) | 5 (1.0 s) | 6 (18 s) | 5 (25 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 5 (23 s) |
| eurofighter | 225 | 0.35 | 242 (76 s) | 200 (38 s) | 125 (62 s) | 116 (13 s) | 167 (14 s) | 15 (8.3 s) | 14 (4.2 s) | 13 (1.3 s) | 5 (1.0 s) | 6 (18 s) | 4 (20 s) | 4 (20 s) | 3 (15 s) | 2 (10 s) | 5 (23 s) |
| b21 | 480 | 0.60 | – | – | – | 247 (27 s) | – | 37 (21 s) | 31 (9.4 s) | 28 (2.8 s) | 11 (2.2 s) | 18 (55 s) | 9 (45 s) | 8 (40 s) | 5 (25 s) | 4 (20 s) | 10 (45 s) |
| ac130 | 570 | 0.40 | – | – | 317 (158 s) | 293 (32 s) | – | 42 (23 s) | 37 (11 s) | 33 (3.3 s) | 13 (2.6 s) | 17 (52 s) | 12 (60 s) | 9 (45 s) | 6 (30 s) | 4 (20 s) | 12 (55 s) |

Feuerraten (Schuss/s): Gewehr 3,2 · MG 5,2 · SVD 2,0 · .50 9,2 · Koax 11,7 · GMW 1,8 · 25 mm 3,3 · 30 mm 10 · Hydra 5 · Mörser 0,33 · 120 HE 0,2 · 120 AP 0,2 · ATGM 0,2 · RPG 0,2 · SAM 0,22

## Infanterie: Körpertreffer bis zum Fall (20 Blöcke, keine Kopftreffer)

**Deine Waffen** gegen Söldner-Schützen (24 LP), Söldner-MG mit Plattenträger und Helm (36 LP) und Soldaten der Großmächte (Plattenträger und Helm):

| Waffe | Söldner-Schütze | Söldner-MG (Platten) | Nationensoldat |
|---|---|---|---|
| glock_17 | 5 | 18 | 14 |
| mp7 | 6 | 18 | 13 |
| p90 | 6 | 17 | 13 |
| m4a1 | 5 | 14 | 10 |
| ak74 | 4 | 13 | 10 |
| g36 | 5 | 14 | 15 |
| scar_h | 3 | 8 | 6 |
| m249 | 5 | 15 | 11 |
| remington_870 | 2 | 6 | 5 |
| m110 | 3 | 7 | 5 |
| svd | 3 | 6 | 5 |
| awm | 2 | 4 | 3 |
| barrett_m82 | 1 | 3 | 2 |

**Waffen der Gegner** (Schadensfaktor 0,6) gegen dich (20 LP):

| Waffe | ohne Schutz | mit Helm und Plattenträger |
|---|---|---|
| glock_17 | 11 | 19 |
| mp5 | 12 | 21 |
| ak74 | 11 | 17 |
| m4a1 | 11 | 18 |
| pkm | 10 | 15 |
| svd | 8 | 12 |
