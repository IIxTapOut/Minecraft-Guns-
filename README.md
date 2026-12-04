# Modern Arms – moderne Schusswaffen für Minecraft 1.21.1 (NeoForge)

16 realistische Waffen nach echten Vorbildern, 10 echte Kaliber, Projektilballistik,
Rückstoß, Feuermodi, Aufsätze mit echtem Nutzen und vollständig über Vanilla-Rezepte craftbar.

## Installation
1. Minecraft **1.21.1** mit **NeoForge 21.1.x** installieren.
2. `modernarms-1.0.0.jar` (aus `build/libs/`) in den `mods`-Ordner legen.

Selbst bauen: `./gradlew build` (Java 21). Das Jar liegt danach in `build/libs/`.

## Steuerung
| Taste | Aktion |
|---|---|
| Linksklick | Schießen (halten = Dauerfeuer bei Automatikwaffen) |
| Rechtsklick (halten) | Zielen über Kimme/Korn bzw. Optik (Zoom, weniger Streuung) |
| **R** | Nachladen |
| **V** | Feuermodus wechseln (Einzel / 3er-Feuerstoß / Dauerfeuer) |
| **G** | Alle Aufsätze abnehmen |

Alle Tasten lassen sich unter *Optionen → Steuerung → Modern Arms* ändern.

## Waffen
| Waffe | Klasse | Kaliber | Schaden | Schuss/min | Magazin | v₀ (m/s) |
|---|---|---|---|---|---|---|
| Glock 17 | Pistole | 9×19 mm | 5 | 400 (halbaut.) | 17 | 375 |
| Colt M1911 | Pistole | .45 ACP | 6,5 | 300 | 7 | 255 |
| Desert Eagle | Pistole | .50 AE | 11 | 150 | 7 | 470 |
| HK MP5 | MP | 9×19 mm | 4,5 | 800 | 30 | 400 |
| UZI | MP | 9×19 mm | 4 | 600 | 32 | 400 |
| FN P90 | MP | 5,7×28 mm | 4,5 | 900 | 50 | 715 |
| AK-47 | Sturmgewehr | 7,62×39 mm | 7 | 600 | 30 | 715 |
| M4A1 | Sturmgewehr | 5,56×45 mm | 6 | 800 | 30 | 910 |
| Steyr AUG | Sturmgewehr | 5,56×45 mm | 6 | 700 | 30 | 970 |
| Remington 870 | Schrotflinte | 12 Gauge | 8 × 2,5 | 50 (Pump) | 6 | 400 |
| Benelli M4 | Schrotflinte | 12 Gauge | 8 × 2,2 | 200 | 7 | 400 |
| SVD Dragunov | DMR | 7,62×54R | 12 | 150 | 10 | 830 |
| M24 SWS | Scharfschützengewehr | 7,62×51 mm | 16 | 40 (Repetierer) | 5 | 790 |
| Barrett M82A1 | Anti-Material | .50 BMG | 26 | 60 | 10 | 853 |
| FN M249 | LMG | 5,56×45 mm | 5,5 | 800 | 100 | 915 |
| PKM | LMG | 7,62×54R | 7,5 | 650 | 100 | 825 |

Schaden in Lebenspunkten (2 = 1 Herz). Ein voll gespannter Bogen macht ca. 6.

### Ballistik und Treffer
* Jede Kugel ist ein echtes Projektil mit Mündungsgeschwindigkeit, **Geschossabfall**,
  Luftwiderstand und starkem Abbremsen im Wasser. Weite Schüsse muss man vorhalten.
* **Kopftreffer**: ×1,5 (Schrotflinte ×1,25, Scharfschützengewehre ×2)
* **Schadensabfall** jenseits der effektiven Reichweite (bis auf minimal 50 %)
* **Rüstungsdurchschlag** je Kaliber (9 mm 10 % … .50 BMG 85 %)
* Streuung: aus der Hüfte groß, beim Zielen klein. Laufen, Sprinten und Springen
  verschlechtern sie, Hocken verbessert sie (LMG im Hocken stark).
* Kugeln zerschlagen Glas und Eis und lösen Knöpfe, Zielblöcke und Glocken aus.
* Ungedämpfte Schüsse sind für Sculk-Sensoren und Wärter hörbar.
* Trefferanzeige (weiß), Kopftreffer (gelb), Kill (rot).

## Munition (shapeless, Werkbank)
Hülse = Kupferbarren, Treibladung = Schwarzpulver, Geschoss = Eisennugget.

| Munition | Zutaten | Menge |
|---|---|---|
| 9×19 mm | Kupfer, Schwarzpulver, Nugget | 24 |
| .45 ACP | Kupfer, Schwarzpulver, 2 Nuggets | 20 |
| .50 AE | 2 Kupfer, Schwarzpulver, 2 Nuggets | 12 |
| 5,7×28 mm | Kupfer, Schwarzpulver, Nugget, Feuerstein | 30 |
| 5,56×45 mm | Kupfer, 2 Schwarzpulver, Nugget | 24 |
| 7,62×39 mm | Kupfer, 2 Schwarzpulver, 2 Nuggets | 20 |
| 7,62×54R | 2 Kupfer, 2 Schwarzpulver, 2 Nuggets | 16 |
| 7,62×51 mm | 2 Kupfer, 2 Schwarzpulver, 3 Nuggets | 16 |
| 12 Gauge | Papier, Kupfer, Schwarzpulver, 3 Nuggets | 12 |
| .50 BMG | 3 Kupfer, 3 Schwarzpulver, Eisenbarren | 8 |

## Waffenteile
| Teil | Rezept |
|---|---|
| Kurzer Lauf | `I I N` (2 Eisen + Nugget, waagrecht) |
| Lauf | `I I I` (3 Eisen waagrecht) |
| Langer Lauf | `Lauf Lauf Eisen` |
| Schwerer Lauf | `Eisenblock, Langer Lauf, Eisenblock` / darunter Diamant |
| Abzugsgruppe | Haken oben, darunter `Eisen Redstone Eisen` |
| Waffengehäuse | `I I I` / `I Abzugsgruppe I` |
| Gasdrucklader-System | `Eisen Kolben Eisen` / darunter Redstone |
| Holzschaft | `Bretter Bretter Stock` / rechts unten Bretter |
| Polymerschaft | `Eisen schwarzer Farbstoff Eisen` / rechts unten Eisen |

Die Waffen werden aus diesen Teilen zusammengesetzt. Automatikwaffen brauchen
ein Gasdrucklader-System, Scharfschützengewehre ein Fernrohr (Optik) und Diamant
oder Netherit (Barrett). Alle Rezepte stehen im Rezeptbuch (JEI/EMI kompatibel).

## Aufsätze
Aufsätze bringst du an, indem du **Waffe + Aufsatz** zusammen in die Werkbank legst.
Mehrere Aufsätze auf einmal gehen auch. Mit **G** nimmst du sie wieder ab.
Pro Platz ist nur ein Aufsatz möglich, die Waffe muss den Platz unterstützen
(Tooltip mit Shift).

| Aufsatz | Platz | Wirkung | Rezept |
|---|---|---|---|
| Rotpunktvisier | Optik | Leichter Zoom, −30 % Streuung beim Zielen, schnelleres Anlegen | Glasscheibe / Eisen Redstone Eisen |
| ACOG 4× | Optik | 4-fach Zoom mit Absehen, −50 % Streuung, langsameres Anlegen (nicht auf Pistolen/Schrot) | Fernrohr / Eisen Redstone Eisen |
| Schalldämpfer | Mündung | Viel leiser, kein Mündungsfeuer, löst keine Sculk-Vibration aus, −15 % Rückstoß, −10 % Schaden | `I W I` ×2 (Eisen, Wolle) |
| Vordergriff | Unterlauf | −30 % Rückstoß, −20 % Hüftstreuung | `I I` / Leder |
| Erweitertes Magazin | Magazin | +50 % Kapazität (Schrotflinte +2), +15 % Nachladezeit | `I Haken I` / `I I I` |

Aufsätze werden am Waffenmodell angezeigt.

## Konfiguration
`config/modernarms-common.toml`:
* `damageMultiplier`: globaler Schadensfaktor (Standard 1.0)
* `headshots`: Kopftreffer an/aus
* `bulletsBreakGlass`: Kugeln zerbrechen Glas
* `creativeInfiniteAmmo`: im Kreativmodus ohne Munition nachladen

## Assets neu erzeugen
Modelle, Texturen, Sounds, Rezepte und Sprachdateien werden per Skript erzeugt:
```
python3 tools/gen_models.py   # 3D-Waffenmodelle, Aufsätze, Texturen, ADS-Daten
python3 tools/gen_sounds.py   # synthetische Sounds (numpy, scipy, ffmpeg)
python3 tools/gen_data.py     # Rezepte, Sprachdateien, Schadenstypen, sounds.json
```
Die Modelle sind normale Vanilla-JSON-Modelle und lassen sich in Blockbench öffnen und weiter verfeinern.

## Automatischer Test (Entwicklung)
`./gradlew runClientTest` startet eine Testwelt, macht Screenshots aller Waffen
(Hüfte, Zielen, Third-Person, Aufsätze, Inventar) und führt einen Schusstest gegen Zombies durch.
