# Modern Arms – moderne Schusswaffen für Minecraft 1.21.1 (NeoForge)

26 realistische Schusswaffen und 3 Werfer nach echten Vorbildern, 13 echte Kaliber, Projektilballistik,
Rückstoß, Feuermodi, Aufsätze mit echtem Nutzen und vollständig über Vanilla-Rezepte craftbar.
Dazu kommen echte Waffensounds mit Fern-Echo, Ego-Arme mit sichtbarem Magazinwechsel, Spezialmunition,
eine Waffenwerkbank, Granaten, bewaffnete Söldner, Militärstrukturen (Söldnerlager, Checkpoints,
Bunker), Baupläne, ein Büchsenmacher-Dorfbewohner, Schutzausrüstung, Sanität, ein eigener
Fortschrittsbaum, per Datapack anpassbare Waffenwerte sowie craftbare Fahrzeuge (Geländewagen,
Kampfpanzer, Schützenpanzer, Raketenwerfer, Kampfhubschrauber) mit Treibstoff, Munition und sichtbaren Umbauten,
dazu stationäre Waffen (schweres MG auf Dreibein, 81-mm-Mörser) und eine eigene Basis bis hin zum Raketensilo mit
Marschflugkörper. Ausgelegt dafür, sich nahtlos in ein normales Vanilla-Survival einzufügen.

Ideen und geplante Verbesserungen: [docs/IDEEN.md](docs/IDEEN.md)

## Installation
1. Minecraft **1.21.1** mit **NeoForge 21.1.x** installieren.
2. `modernarms-1.0.0.jar` (fertig gebaut in `dist/`) in den `mods`-Ordner legen.

Selbst bauen: `./gradlew build` (Java 21). Das Jar liegt danach in `build/libs/`.

## Steuerung
| Taste | Aktion |
|---|---|
| Linksklick | Schießen (halten = Dauerfeuer bei Automatikwaffen) |
| Rechtsklick (halten) | Zielen über Kimme/Korn bzw. Optik (Zoom, weniger Streuung) |
| **R** | Nachladen |
| **V** | Feuermodus wechseln (Einzel / 3er-Feuerstoß / Dauerfeuer) |
| **B** | Munitionsart wechseln (Standard / AP / Leuchtspur / Slug) |
| **J** | Waffenlicht an/aus (im Fahrzeug: Scheinwerfer bzw. Wärmebild) |
| **G** | Alle Aufsätze abnehmen (im Fahrzeug: Befehl an den Soldaten am Steuer, halten = Platz tauschen) |
| **K** | Arm-Ansicht wechseln: Arme immer sichtbar / beim Zielen nur die Waffe |
| Mausrad (beim Zielen) | Vergrößerung des variablen Zielfernrohrs 2–8× |
| Rechtsklick halten (Granate) | Granate „kochen“, Loslassen wirft; geduckt = rollen |
| **N** | Nachtsichtgerät herunter-/hochklappen |
| **H** | Fahrzeug-Fähigkeit (Artilleriesicht ↔ Direktsicht, Drohnen-Autopilot, Nachbrenner …) |
| **Alt** (halten) | Im Jet frei umsehen; zu Fuß mit **A/D**: nach links/rechts lehnen |
| **Z** | Hinlegen / aufstehen (Springen steht auch auf) |
| **F5** (im Fahrzeug) | Cockpit-/Ego-Sicht ↔ Verfolgerkamera; die Wahl wird gemerkt |
| Linksklick (durchs Fernglas) | Ziel markieren |
| **M** | Militärkarte öffnen (wenn eine im Inventar ist) |
| **U** | Dienstbuch (Statistik, Auszeichnungen, Leitfaden) |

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
| **Frühe Waffen** (ohne Bauplan) | | | | | | |
| S&W Model 686 | Revolver | .357 Magnum | 8,5 | 180 | 6 (einzeln laden) | 440 |
| Doppelflinte | Schrotflinte | 12 Gauge | 9 × 2,6 | 2 Schüsse kurz nacheinander | 2 (Kipplauf) | 410 |
| Mosin-Nagant M91/30 | Repetierer | 7,62×54R | 13 | 35 | 5 (Ladestreifen) | 865 |
| **Stufe 2** | | | | | | |
| HK MP7A1 | MP / PDW | 4,6×30 mm | 4,2 | 950 | 40 | 735 |
| AK-74M | Sturmgewehr | 5,45×39 mm | 6,2 | 650 | 30 | 900 |
| HK G36 | Sturmgewehr | 5,56×45 mm | 6 | 750 | 30 | 920 |
| FN SCAR-H | Kampfgewehr | 7,62×51 mm | 9 | 600 | 20 | 790 |
| Franchi SPAS-12 | Schrotflinte | 12 Gauge | 9 × 2,5 | 60 (Pump) | 8 | 400 |
| AI AWM | Scharfschützengewehr | .338 Lapua Magnum | 21 | 40 (Repetierer) | 5 | 936 |
| RPK | LMG | 7,62×39 mm | 7 | 600 | 75 (Trommel) | 745 |
| **Stufe 3** | | | | | | |
| HK MP5SD6 | MP, integrierter Schalldämpfer | 9×19 mm | 4,1 | 700 | 30 | 285 |
| Knight's M110 SASS | Präzisionsgewehr (halbautomatisch) | 7,62×51 mm | 11 | 180 | 20 | 780 |
| **Bundeswehr** | | | | | | |
| HK P8 | Pistole | 9×19 mm | 5 | 420 (halbaut.) | 15 | 360 |
| HK G95A1 (HK416) | Sturmgewehr | 5,56×45 mm | 6,2 | 800 | 30 | 890 |
| HK G28 | Präzisionsgewehr (halbautomatisch) | 7,62×51 mm | 11,5 | 170 | 20 | 790 |
| HK MG5 | MG | 7,62×51 mm | 8 | 720 | 120 (Gurt) | 820 |

Die Stufe-2-Waffen haben jeweils eine eigene Nische:
* **MP7**: kleines, schnelles 4,6-mm-Geschoss mit 50 % Rüstungsdurchschlag, kaum Rückstoß, 40-Schuss-Magazin im Griff.
* **AK-74**: die AK in 5,45 mm; die große Mündungsbremse macht sie deutlich ruhiger als die AK-47, dafür etwas weniger Schaden.
* **G36**: eingebaute 3×-Optik im Tragegriff, Feuerstoß-Modus, durchsichtiges Magazin.
* **SCAR-H**: 7,62 × 51 mm im Sturmgewehr-Format, trifft fast wie ein DMR, tritt aber kräftig; nur 20 Schuss.
* **SPAS-12**: die schwerste Pumpflinte, 8 Patronen im Röhrenmagazin, 9 Schrotkugeln pro Schuss.
* **AWM**: .338 Lapua zwischen M24 und Barrett, 180 m effektive Reichweite, 10×-Zielfernrohr, 70 % Durchschlag.
* **RPK**: lange, schwere AK mit 75-Schuss-Trommel; schießt die verbreitete 7,62×39 und lädt wie ein Gewehr, also schneller als Gurt-MGs.

Stufe 3:
* **MP5SD**: der Schalldämpfer ist fest eingebaut – jeder Schuss ist leise (Hörweite 6 Blöcke statt 32, kein Mündungsfeuer),
  ohne dass ein Aufsatz-Platz verloren geht; dafür kein Mündungsaufsatz und ein langsames Unterschallgeschoss (285 m/s).
  Wird mit einem Schalldämpfer als Bauteil gebaut (MP-Bauplan).
* **M110**: halbautomatisches 7,62×51-Präzisionsgewehr mit 20-Schuss-Magazin und festem 6×-Zielfernrohr –
  schneller in der Schussfolge als die Repetierer, etwas weniger Schaden als die SWD pro Treffer (Präzisions-Bauplan).

Bundeswehr (die Soldaten tragen sie auch: Schützen das G95, MG-Schützen das MG5, Scharfschützen das G28):
* **P8**: die Dienstpistole, etwas schwächer als die Glock, 15 Schuss, ohne Bauplan
  (`Eisen Eisen kurzer Lauf` / ` Abzug Polymerschaft`).
* **G95A1**: das neue Sturmgewehr (HK416 mit sandfarbener Ausstattung) – alle fünf Aufsatzplätze, ruhig und
  zuverlässig, etwas mehr Schaden als das M4 (Gewehr-Bauplan; `Polymerschaft Gehäuse Lauf` / `Gas Farbstoff Gas`).
* **G28**: Präzisionsgewehr der Bundeswehr, festes Zielfernrohr 7×, 20 Schuss, etwas mehr Schaden als das M110
  (Präzisions-Bauplan; `Polymerschaft Gehäuse langer Lauf` / `Fernrohr Gas Farbstoff`).
* **MG5**: Nachfolger des MG3 – 7,62×51 aus 120er-Gurt, schwerer als M249 und PKM, trifft dafür härter
  (LMG-Bauplan; `Polymerschaft Gehäuse schwerer Lauf` / `Eisen Gas Eisenblock`).
* **Panzerfaust 3** – siehe Panzerabwehr.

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
* Einschusslöcher an Blöcken und Funken/Splitter je nach Material.

### Infanterie: Hinlegen, Lehnen, Niederhalten
* **Hinlegen (Z):** Du liegst flach (nur 0,6 Blöcke hoch, ein kleines Ziel) und kriechst langsam. Die Streuung
  sinkt auf gut die Hälfte (MGs auf ein Drittel), der Rückstoß um 40 %, ein **Zweibein** greift auch im Liegen.
  Springen, Wasser, ein Sturz oder ein Fahrzeug bringen dich wieder auf die Beine.
* **Lehnen (Alt + A/D):** Kopf und Waffe schieben sich einen halben Block zur Seite, das Bild kippt mit. So schaust
  und schießt du um eine Ecke, während die Deckung den Körper schützt. Durch Wände lehnt man sich nicht – der
  Kopf hält vorher an. Andere Spieler sehen dich lehnen.
* **Niedergehalten:** Kugeln, die dicht vorbeipfeifen (bis 2 Blöcke, MG-Garben 2,5), halten nieder – auch wenn sie
  nicht treffen. Jeder Beinahetreffer unter 1,5 m steigert den Effekt (bis Stufe 4): langsamere Schritte und
  **30 % mehr Streuung je Stufe**. Das gilt für dich genauso wie für Söldner und Soldaten – Sperrfeuer lohnt sich.
  Am Bildschirm rücken die Ränder dunkel zusammen und das Bild zittert. Wer liegt, steckt fast alles weg;
  Verbündete halten sich nicht gegenseitig nieder.
* **Die KI reagiert auf Beschuss:** Söldner und Soldaten, die niedergehalten werden, gehen in die Hocke (kleineres
  Ziel, etwas ruhigere Hand), feuern nur noch kurze Stöße mit längeren Pausen und rennen bei stärkerem Beschuss in
  die nächste Deckung. Wer auf sie schießt, wird zu ihrem Ziel – auch hinter einer Mauer, solange sie nicht gerade
  einen sichtbaren Gegner bekämpfen. Kreativ-Spieler und Verbündete lassen sie in Ruhe.
* **Treffer im Gefecht:** Wer angeschossen wird und schon etwas abbekommen hat (unter 70 % Leben), springt
  erst aus der Schusslinie in die nächste Deckung und kämpft dann weiter.
* **Flankieren:** Geht ein Gegner hinter Deckung in Stellung, während mindestens zwei auf ihn angesetzt sind,
  arbeitet sich **einer** seitlich um ihn herum zu einer Stelle mit freier Sicht. Die anderen bleiben vorn in
  Stellung, gehen in die Hocke und warten, bis der Gegner sich zeigt, statt alle zugleich hinzurennen.
  Das machen Söldner genauso – Vorsicht, wenn mehrere dich hinter einer Mauer festnageln.

### Ego-Ansicht und Nachladen
* Beide Arme halten die Waffe (mit deinem eigenen Skin): Schusshand am Griff, Stützhand am
  Handschutz bzw. am Vordergriff.
* **Nachladeanimation**: Die Waffe wird zur Seite gekippt, das Magazin rutscht heraus, die Stützhand
  holt ein neues und setzt es ein. Nach einem leeren Magazin wird zusätzlich durchgeladen.
* Schrotflinten und das M24 werden Patrone für Patrone über die Ladeöffnung gefüllt.
* Zwei Ansichten, umschaltbar mit **K** (wird gespeichert): *beim Zielen nur die Waffe* (Standard,
  wie in den meisten Shootern – die Arme gleiten beim Anlegen aus dem Bild) oder *Arme immer sichtbar*.
* Waffen nutzen sich nicht ab. Die Zahl unten rechts im Inventarplatz zeigt die Patronen im Magazin.

### Sounds
* Echte Aufnahmen von Schüssen, Nachladen, Verschlüssen und Explosionen (CC0/Public Domain, siehe unten).
* **Explosionen** mit eigenen Partikeln: Blitz, rollender Feuerball (bei großen Ladungen eine Feuersäule),
  glühende Splitter, aufgeworfene Erde aus dem Boden darunter, eine Staubwalze und eine dunkle Rauchsäule,
  die noch ein paar Sekunden weiter aufsteigt. Je größer die Ladung, desto größer alles.
* **Triebwerke:** Jets ziehen einen feinen Abgasschleier hinter sich her, mit Nachbrenner leuchten die Düsen
  und eine Flamme schlägt heraus. Ab **Höhe 150** ziehen schnelle Jets weiße **Kondensstreifen**, die lange am
  Himmel stehen bleiben und langsam breiter werden; in engen Kurven reißt **Dampf von den Flügelspitzen**.
* **Doppler-Effekt:** Motoren, Rotoren und Triebwerke anderer Fahrzeuge klingen höher, während sie auf dich
  zukommen, und tiefer, sobald sie vorbei sind (mit echter Schallgeschwindigkeit gerechnet).
* **Brandspuren:** Explosionen schwärzen den Boden um den Einschlag, je nach Ladung bis gut 4 Blöcke weit. Die
  Spuren bleiben drei Minuten und verblassen dann (auch wenn Geländeschaden ausgeschaltet ist).
* **Positionslichter:** Flugzeuge und Hubschrauber mit laufendem Triebwerk tragen links rot, rechts grün, hinten
  weiß, dazu ein rot blinkendes Leuchtfeuer und weiße Blitzer an den Flügelspitzen. Bei Tag sind sie nur schwach.
* **Cockpitlicht:** Aus der Ego-Sicht in einem laufenden Fahrzeug bleiben Cockpit und Instrumente nachts
  schwach beleuchtet.
* Jede Waffe hat einen Nah- und einen Fern-Sound: Weiter weg hört man ein dumpfes Echo aus der
  Richtung des Schützen – Pistolen bis ca. 140, Gewehre 240 und die .50 BMG bis 320 Blöcke.
* Schalldämpfer klingen wirklich gedämpft, vorbeifliegende Kugeln zischen.

## Spezialmunition
Mit **B** wechselst du zwischen den Munitionsarten, die du dabei hast.

| Art | Wirkung | Rezept |
|---|---|---|
| Standard (Vollmantel) | Allrounder | siehe Munitionstabelle |
| AP (panzerbrechend) | +30 % Rüstungsdurchschlag, bis +35 % Schaden gegen gepanzerte Ziele (je nach Rüstungswert, volle Diamant-/Netheritrüstung = +35 %), nutzt Rüstung doppelt so schnell ab, durchschlägt 1 Holz-/weichen Block, −10 % Schaden gegen Ungepanzerte | 8 Patronen + Eisenbarren → 8 |
| Leuchtspur | Sichtbare Flugbahn, kann Ziele und Brennbares entzünden, −5 % Schaden | 8 Patronen + Glowstonestaub → 8 |
| 12 Gauge Slug | Ein schweres Geschoss statt Schrot, präzise bis ca. 45 m, +20 % Rüstungsdurchschlag | Papier, Kupfer, Schwarzpulver, Eisenbarren → 12 |

## Munition (shapeless, Werkbank)
Hülse = Kupferbarren, Treibladung = Schwarzpulver, Geschoss = Eisennugget.

| Munition | Zutaten | Menge |
|---|---|---|
| 9×19 mm | Kupfer, Schwarzpulver, Nugget | 48 |
| .45 ACP | Kupfer, Schwarzpulver, 2 Nuggets | 40 |
| .50 AE | 2 Kupfer, Schwarzpulver, 2 Nuggets | 24 |
| 5,7×28 mm | Kupfer, Schwarzpulver, Nugget, Feuerstein | 60 |
| 5,56×45 mm | Kupfer, 2 Schwarzpulver, Nugget | 48 |
| 7,62×39 mm | Kupfer, 2 Schwarzpulver, 2 Nuggets | 40 |
| 7,62×54R | 2 Kupfer, 2 Schwarzpulver, 2 Nuggets | 32 |
| 7,62×51 mm | 2 Kupfer, 2 Schwarzpulver, 3 Nuggets | 40 |
| 12 Gauge | Papier, Kupfer, Schwarzpulver, 3 Nuggets | 24 |
| .50 BMG | 3 Kupfer, 3 Schwarzpulver, Eisenbarren | 32 |
| 4,6×30 mm | Kupfer, Schwarzpulver, Nugget, Feuerstein | 60 |
| 5,45×39 mm | Kupfer, 2 Schwarzpulver, Nugget | 48 |
| .338 Lapua Magnum | 2 Kupfer, 3 Schwarzpulver, 3 Nuggets | 20 |

## Wiederladen: Hülsen und Wiederladepresse
Jeder Schuss wirft seine **leere Hülse** aus (Schrotflinten: die Schrothülse, Repetierer beim Durchladen).
Etwa drei von vier Hülsen landen als Gegenstand neben dir – bei Dauerfeuer wachsen sie zu **einem Haufen**
statt hunderte Einzelteile zu erzeugen. Auch Soldaten und Söldner hinterlassen nach einem Gefecht Messing am
Boden. Raketen und Granaten haben keine Hülse; im Kreativmodus fallen keine Hülsen.

Die **Wiederladepresse** (Eisenbarren – Hebel – Eisenbarren / Kolben / 3 glatte Steinstufen) macht aus Hülsen
neue Patronen desselben Kalibers: Hülsen in die Hand nehmen und auf die Presse rechtsklicken. Pro Hebelzug
wird eine Charge gepresst (so viele Patronen wie das Werkbank-Rezept liefert); Schwarzpulver und Eisennuggets
kommen aus dem Inventar – **das Kupfer sparst du**, denn das steckt schon in der Hülse. Eine angebrochene
Charge braucht anteilig Material (aufgerundet). Beispiel: 48 Hülsen 9×19 mm + 1 Schwarzpulver + 1 Nugget
→ 48 Patronen.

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

## Baupläne
Pistolen, Schrotflinte (Remington) und das Grundzubehör sind frei craftbar. Stärkere Waffen brauchen
einen **Bauplan**, und der wird **dauerhaft freigeschaltet**: Sobald er einmal im Inventar war (oder per
Rechtsklick gelesen wurde), kennst du ihn für immer, auch nach dem Tod und nach dem Neueinloggen. Danach
baust du die Waffen ohne das Papier im Rezept. Der Tooltip zeigt „✔ Freigeschaltet“. Das Papier selbst bleibt
dir und kann an Mitspieler weitergegeben oder kopiert werden. Jeder Spieler muss den Bauplan selbst
einmal gehabt haben. Im Kreativmodus ist alles frei. Werkbänke ohne Spieler (Crafter) bauen keine Waffen, die
einen Bauplan brauchen. Das gilt auch für das Fahrzeug-Terminal: Wer den Panzer-Bauplan nicht kennt, kann dort
keinen Panzer bauen.

| Bauplan | Waffen |
|---|---|
| MP | MP5, Uzi, P90, MP7, MP5SD, Benelli M4, SPAS-12 |
| Sturmgewehr | AK-47, M4A1, AUG, AK-74, G36, SCAR-H |
| Präzision | SWD, M24, M110, Barrett M82, AWM |
| MG | M249, PKM, RPK, schweres MG (Dreibein) |
| Werfer | RPG-7, M72 LAW, M320, 81-mm-Mörser |
| Panzerfahrzeuge | Kampfpanzer, Schützenpanzer, Raketenwerfer, Kampfhubschrauber |

Baupläne findet man in Waffenkisten und Militärstrukturen, kauft sie beim Büchsenmacher oder
(selten) beim fahrenden Händler, und Söldner lassen sie mit 5 % fallen. Kopieren: Bauplan +
3 Papier + blauer Farbstoff ergibt eine zweite Kopie.

## Büchsenmacher (Dorfbewohner)
Ein Dorfbewohner mit einer **Waffenwerkbank** als Arbeitsplatz wird zum Büchsenmacher. Er kauft
Schwarzpulver und Kupfer und verkauft je nach Stufe Munition, Verbände, Waffenteile, Aufsätze,
Granaten, Sanitätskästen, Schutzausrüstung, AP-Munition und Baupläne.

## Waffenwerkbank
Rezept: `I I I` / `B W B` / `B _ B` (Eisen, Bretter, Werkbank in der Mitte).
Rechtsklick öffnet die Werkbank: Waffe in den gelben Platz legen, dann Aufsätze in die
Plätze Optik, Mündung, Unterlauf, Magazin und Seitenschiene legen oder herausnehmen.
* Die Waffe steht **groß in der Mitte** und schwenkt leicht hin und her (mit der Maus ziehen dreht sie). Dünne
  Linien führen von jedem Platz zu der Stelle an der Waffe, wo der Aufsatz sitzt.
* Zeigst du auf einen Platz oder auf einen Aufsatz im Inventar, **zoomt** die Ansicht auf diese Stelle, der Aufsatz
  sitzt **zur Probe** schon auf der Waffe, und rechts siehst du, **was er ändern würde**, bevor du ihn einbaust:
  Wert und Balken grün = besser, rot = schlechter. Sonst vergleichen die Werte die Waffe mit und ohne Aufsätze.
* Plätze, die die Waffe nicht hat, sind gesperrt.

  ![Waffenwerkbank](docs/img/gunsmith_3d.png) ![Vordergriff zur Probe](docs/img/gunsmith_try.png)

Aufsätze lassen sich weiterhin auch ins Handwerksraster legen (**Waffe + Aufsatz**).

**Schnellmenü (G halten):** Mit einer Waffe in der Hand öffnet langes Drücken auf **G** einen Ring mit allem, was
gerade geht: passende Aufsätze aus dem Inventar anbauen (ersetzt, was auf dem Platz sitzt – der alte kommt ins
Inventar), angebaute abnehmen, alle abnehmen. Darauf zeigen und **G loslassen** (oder klicken). Dann sieht man die
Hände: Die Waffe dreht sich etwas zur Seite, die freie Hand holt den Aufsatz von unten, setzt ihn an und schiebt ihn
auf (gut eine Sekunde, abnehmen etwas kürzer). So lange schießt und zielt die Waffe nicht; Waffe wechseln bricht ab.
**G kurz tippen** nimmt wie bisher alle Aufsätze auf einmal ab.

  ![Schnellmenü](docs/img/attach_wheel.png) ![Anbauen](docs/img/attach_hands.png)

## Aufsätze
Pro Platz ist nur ein Aufsatz möglich, die Waffe muss den Platz unterstützen (Tooltip mit Shift).
Alle Aufsätze werden am Waffenmodell angezeigt.

| Aufsatz | Platz | Wirkung | Rezept |
|---|---|---|---|
| Rotpunktvisier | Optik | Leichter Zoom, −30 % Streuung beim Zielen, schnelleres Anlegen | Glasscheibe / Eisen Redstone Eisen |
| ACOG 4× | Optik | 4-fach Zoom mit Absehen, −50 % Streuung, langsameres Anlegen (nicht auf Pistolen/Schrot) | Fernrohr / Eisen Redstone Eisen |
| Variables Zielfernrohr 2–8× | Optik | Zoom per Mausrad, −60 % Streuung beim Zielen, langsames Anlegen (Sturmgewehre, LMGs) | Amethyst Glas Amethyst / Eisen Redstone Eisen |
| Schalldämpfer | Mündung | Viel leiser, kein Mündungsfeuer, für Wärter unhörbar, −15 % Rückstoß, −10 % Schaden | `I W I` ×2 (Eisen, Wolle) |
| Vordergriff | Unterlauf | −30 % Rückstoß, −20 % Hüftstreuung | `I I` / Leder |
| Zweibein | Unterlauf | Geduckt und stillstehend: −60 % Rückstoß, −50 % Streuung | `I I I` / `Stock _ Stock` |
| Erweitertes Magazin | Magazin | +50 % Kapazität (Schrotflinte +2), +15 % Nachladezeit | `I Haken I` / `I I I` |
| Waffenlicht | Seite | Beleuchtet wirklich, worauf du zielst (**J**), verhindert dort Monster-Spawns | Eisen Glowstone Glasscheibe |
| Laser-Zielmodul | Seite | −40 % Streuung aus der Hüfte, sichtbarer Laserpunkt (auch für andere Spieler) | Eisen Redstone Amethyst |

## Granaten
| Granate | Wirkung | Rezept |
|---|---|---|
| Splittergranate | Explosion + 40 Splitter, Deckung schützt; Zünder 4 s | `_ N _` / `I S I` / `I S I` → 4 (Nugget, Eisen, Schwarzpulver) |
| Blendgranate | Blendet Spieler, die hinsehen (weißer Bildschirm + Pfeifen), betäubt Monster; Zünder 2 s | `_ N _` / `I S I` / `I G I` → 2 (G = Glowstonestaub) |
| Rauchgranate | Der Kanister zischt 15 s lang und baut eine dichte Rauchwand auf, die langsam mit dem Wind treibt. Niemand sieht hindurch: Söldner verlieren ein Ziel dahinter und können keins durch den Rauch anvisieren. Kein Schaden; Zünder 2 s | `_ N _` / `I K I` / `I S I` → 2 (K = Holzkohle) |
| Leuchtgranate | Brennt 30 s lang grell am Boden und erhellt die Umgebung bis etwa 20 Blöcke weit – ideal bei Nachtangriffen auf die Basis; Zünder 1 s | `_ N _` / `I L I` / `I S I` → 2 (L = Glowstone-Block) |
| Brandgranate | Brennende Masse, 10 s lang: alles in etwa 3 Blöcken fängt Feuer. Bei Geländeschaden „voll“ entzündet sie auch den Boden ringsum (normales Feuer, das sich ausbreiten kann – Vorsicht bei Holz!); Wasser löscht sie; Zünder 2 s | `_ N _` / `I B I` / `I S I` → 2 (B = Lohenstaub) |

Rechtsklick halten zieht den Stift, der Zünder läuft ab dann („kochen“) – zu lange halten ist keine gute Idee.
Je länger du hältst, desto weiter fliegt sie; geduckt wird sie gerollt. Granaten prallen von Wänden ab.
Auch Söldner und Soldaten tragen eine Rauchgranate: Wer im offenen Gelände festgenagelt ist und keine Deckung
findet, wirft Rauch zwischen sich und den Schützen. Die Nebelwerfer der Fahrzeuge erzeugen denselben dichten Rauch.

![Leuchtgranate bei Nacht, Brandgranate](docs/img/grenades_illum_fire.png)

## Panzerabwehr und Werfer
Gegen Fahrzeuge helfen Gewehre kaum (ab Panzerklasse „leicht“ prallen Kugeln ab). Dafür gibt es Werfer
(Bauplan „Werfer“, Büchsenmacher Stufe 4):

| Waffe | Munition | Wirkung | Rezept |
|---|---|---|---|
| **RPG-7** | PG-7V Rakete (Stapel 8) | Hohlladung 85 mm, Raketenmotor beschleunigt nach dem Abschuss, PGO-7-Optik 2,7×, 4 s Nachladen | Holzschaft, langer Lauf, Visier / Abzug, Eisen |
| **M72 LAW** | kommt geladen | 66-mm-Hohlladung, Einwegrohr: nach dem Schuss weggeworfen | Eisen, 66-mm-Rakete, Eisen / Haken |
| **HK M320** | 40-mm-Granate (Stapel 32) | Granatwerfer im Bogen, Splitter-Sprengladung gegen Gruppen, kein Rückstrahl | Eisen, kurzer Lauf, Abzug / Polymerschaft |
| **Panzerfaust 3** | 110-mm-Gefechtskopf (Stapel 8; `TNT Kupfer TNT` / `Eisen Schwarzpulver Eisen` / ` Eisen ` → 2) | Die Panzerabwehrwaffe der Bundeswehr: ungelenkt, schwerer als die PG-7V (schlägt tiefer durch und reißt einen größeren Krater), flache Flugbahn bis gut 300 m, Optik 3×, 5 s Nachladen (Gefechtskopf aufstecken), Rückstrahl wie beim RPG | Fernrohr, Glasscheibe, Eisen / Polymerschaft, Abzug |
| **M32A1 MGL** | 40-mm-Granate | Trommelwerfer mit 6 Schuss: so schnell wie du abdrückst, Reflexvisier 1,4×, Trommel wird Granate für Granate nachgeladen | Polymerschaft, Uhr, kurzer Lauf / Eisen, Abzug, Eisen |

* **Rückstrahl:** RPG, Panzerfaust und LAW blasen hinten einen Feuerstrahl heraus. Wer bis 6,5 Blöcke hinter dir steht,
  wird verletzt und weggeschleudert. Steht eine Wand direkt hinter dir, prallt der Strahl zurück und trifft dich selbst.
* Raketen treffen Fahrzeuge mit voller Panzerabwehr-Wirkung. Ein Kampfpanzer hält mehrere RPG-Treffer aus,
  Geländewagen und Schützenpanzer deutlich weniger. **Gitter- und Reaktivpanzerung** schwächen Raketen ab.
* Munition: PG-7V = TNT, 2 Kupfer, Schwarzpulver, Eisen (→ 4). 66-mm-Rakete = TNT + Kupfer + Schwarzpulver + Eisen (→ 4).
  40-mm-Granate = Kupfer + TNT + Eisen (→ 16). Raketen findet man auch in Bunkern, der Büchsenmacher verkauft 66-mm-Raketen.

## Schutzausrüstung und Sanität
| Gegenstand | Rezept | Wirkung |
|---|---|---|
| Ballistischer Helm | `III` / `I Leder I` | Rüstung 2, hält **50 %** des Schadens von Kopftreffern ab |
| Schutzplatte | 3 Eisen + Ziegel (formlos) | Zutat |
| Plattenträger | `L _ L` / `Platte Wolle Platte` / `L Platte L` | Rüstung 6, hält **40 %** von Körpertreffern und 25 % von Splittern ab, 5 % langsamer |
| Verband | Wolle + Faden → 3 | 1,5 s anlegen: stoppt Blutung, heilt 2 Herzen |
| Sanitätskasten | 3 Verbände + glitzernde Melone + Honigflasche + Leder | 4 s: stoppt Blutung und Gift, heilt 6 Herzen + Regeneration |

An dir selbst wirken Helm und Plattenträger stärker als an Gegnern: ein Drittel mehr (Helm 67 %, Plattenträger 54 %),
und AP-Munition nimmt davon nur ein Viertel weg statt der Hälfte.

AP-Munition kommt doppelt so oft durch die Schutzausrüstung, jeder abgefangene Treffer kostet
zusätzlich Haltbarkeit. Spieler, die von Kugeln oder Splittern getroffen werden, können **bluten**
(½ Herz alle 2 Sekunden, ignoriert Rüstung), bis ein Verband angelegt wird oder der Effekt ausläuft.
Ein Plattenträger senkt die Gefahr stark. Verbände und Sanitätskästen werden nur benutzt, wenn man
verletzt ist.

## Ausrüstung
| Gegenstand | Rezept | Wirkung |
|---|---|---|
| Nachtsichtgerät | `Nugget Eisen Nugget` / `Getöntes Glas Glühstaub Getöntes Glas` | Auf dem Kopf tragen oder mit dem Gefechtshelm in die Werkbank legen (wird montiert). **N** klappt es herunter: grünes Restlichtbild mit Körnung, helles Licht überstrahlt |
| Fernglas | `Fernrohr Nugget Fernrohr` | 6× Zoom, Laser-Entfernungsmesser bis 320 Blöcke, **Linksklick markiert** das Ziel (leuchtet 30 s) |
| Ghillie-Anzug | `Faden Laub Faden` / `Laub _ Laub` / `Laub _ Laub` | Als Hose: Mobs bemerken dich nur halb so weit; ducken, stillhalten und Gras/Laub machen es noch besser. Ein Schuss verrät dich für 5 s |
| Magazintaschen | `L _ L` / `L Faden L` (Leder) | Mit dem Plattenträger in die Werkbank: **20 % schneller nachladen** |
| Rucksack | `Faden Leder Faden` / `Leder Truhe Leder` / `Leder ×3` | 27 Plätze, Rechtsklick öffnet ihn; solange er im Inventar ist, sitzt er sichtbar auf dem Rücken. Keine Rucksäcke oder Shulkerkisten hinein |
| Fallschirm | `Wolle Wolle Wolle` / `Faden Leder Faden` | Irgendwo im Inventar: im freien Fall öffnet ihn die **Leertaste** (oder Rechtsklick mit ihm in der Hand). Er bremst auf etwa **5 m/s**, du gleitest in Blickrichtung (**W** schneller, **S** oder Schleichen langsamer). Er schließt sich bei der Landung, im Wasser oder beim Einsteigen und nutzt sich dabei ab (16 Sprünge). Mit Fallschirm darfst du aus einem **fliegenden Hubschrauber** springen. Mit Elytren auf dem Rücken öffnet die Leertaste die Elytren, nicht den Schirm |

Nachtsichtgerät, Taschen, Ghillie und Rucksack werden am Spieler (und an Söldnern) dargestellt; das
hochgeklappte Nachtsichtgerät sitzt oben auf dem Helm. Ein Nachtsicht-Trank wird beim Hochklappen
nicht entfernt.

## Militärkarte
**Rezept:** Karte + Kompass + Leder + schwarzer Farbstoff (formlos). Rechtsklick oder **M** öffnet die Lagekarte.

* **Gelände** erscheint überall, wo du warst, und auch dort, wo deine **Drohne** geflogen ist: Aufklärungsflüge
  füllen die Karte. Gezeichnet wird in gedeckten Kartenfarben mit **Höhenlinien alle 8 Blöcke**, Wasser wird mit
  der Tiefe dunkler. Die Karte bleibt pro Welt und Dimension gespeichert.
* **Raster** mit Koordinaten (50 bis 1000 m je nach Zoom), Maßstab, Nordpfeil. Unten stehen Position, Entfernung
  und **Peilung** unter dem Mauszeiger.
* **Lage:** du (Pfeil), deine **Soldaten** und die Fahrzeuge, in denen sie oder du sitzen, deine Drohne,
  Teamkameraden, **markierte Feinde** (Fernglas, Funkgerät, Sensormast, Wärmebild) und entdeckte Feindfahrzeuge,
  dazu alle bekannten **Flaggenpunkte** (Farbe = Besitzer) und **Söldnerstützpunkte** (rot = besetzt, blau = eingenommen).
  Mit der Maus darüberfahren zeigt Name, Koordinaten und Entfernung.
* **Entdeckte Feindstellungen:** Söldnerlager, Checkpoints, Bunker und Söldnerstützpunkte kommen auf die Karte, sobald
  du (oder deine Drohne) ihnen auf etwa 90 Blöcke nahe kommst – mit einer Meldung, wenn du die Karte dabeihast. Kommst du
  näher heran und ist dort kein Söldner mehr, wird die Stellung als **geräumt** markiert (grau, durchgestrichen);
  tauchen wieder welche auf, wird sie wieder rot.
* **Aufklärung:** Deine **Basis** klärt das Gelände **500 Blöcke** rund um sich auf, jeder **Außenposten** in Betrieb
  **250 Blöcke**. Das Gelände kommt auf die Karte, bevor jemand dort war – etwas gröber gezeichnet (alle 4 Blöcke ein
  Messpunkt: Höhe mit Höhenlinien, Wasser, Wald, Wüste, Schnee, Fels …); sobald du selbst dort bist, ersetzt die
  genaue Karte die grobe. Danach werden die **Feindstellungen** im Gebiet gesucht – Söldnerlager, Checkpoints, Bunker
  und Söldnerstützpunkte – und eingetragen, auch wenn noch niemand in der Nähe war. Am Ende meldet der Chat z. B.
  *„Aufklärung um Außenposten Nord abgeschlossen (250 Blöcke): 2 Feindstellungen neu auf der Karte“*. Die Vermessung
  liest den Weltgenerator auf einem eigenen Hintergrund-Thread, ohne die Welt zu erzeugen, und bremst das Spiel nicht;
  bei der Basis dauert das je nach Rechner ein paar Minuten, ein Außenposten geht schneller. Fortschritt steht im
  Funk-Menü. Was aufgeklärt ist, bleibt im Spielstand und wird jedem Spieler geschickt. Abschaltbar („Aufklärung“).

  ![Aufgeklärtes Gebiet um Basis und Außenposten](docs/img/map_recon.png)
* **Eigene Stützpunkte:** deine **Basis** (blaues Quadrat mit Stern) und deine **Außenposten** (blau, im Bau grau,
  verloren durchgestrichen) stehen immer auf der Karte, egal wie weit weg, und oben links in einer Liste mit Entfernung.
  Ein Klick auf einen Eintrag fährt die Karte dorthin und setzt ihn als Ziel.
* **Ziel setzen:** Rechtsklick auf die Karte (nochmal auf das Ziel = löschen). Ein Rechtsklick **auf einen Ort**
  (Basis, Außenposten, Lager, Flaggenpunkt …) setzt das Ziel genau darauf, mit Namen. Solange du die Karte dabei hast,
  zeigt eine Leiste oben im Bild Richtung, Entfernung und Peilung zum Ziel – mit dem Namen, z. B.
  „Außenposten Nord · Ziel 381 m · 000°“ – so führt dich die Karte hin.

  ![Karte mit Basis, Außenposten und Lager](docs/img/map_outposts.png) ![Der Weg zum Außenposten](docs/img/map_way.png) Sitzt du als Richtschütze in einem
  **Artilleriefahrzeug**, wird das Ziel sofort an die Feuerleitung übergeben (bis 400 Blöcke, beim schweren
  Raketenwerfer bis 2000 Blöcke).
* Bedienung: Ziehen verschiebt, Mausrad zoomt (1/8 bis 8 Pixel pro Block), Leertaste springt zu dir zurück.

## Feldhandbuch
Jeder Spieler bekommt beim **ersten Betreten einer Welt** ein **Feldhandbuch** ins Inventar (nur einmal, auch
nach dem Tod nicht erneut). Nachbauen: Buch + Eisenklumpen + grüner Farbstoff (formlos). Rechtsklick öffnet ein
olivgrünes Buch mit zwei Seiten pro Aufschlag und **19 Kapiteln** als Reiter links: Einstieg, Steuerung, Waffen,
Werkbank, Munition, Granaten, Ausrüstung, Sanität, Soldaten, Fahrzeuge, Luftfahrzeuge, Drohnen, Artillerie,
Feinde, Stützpunkte, Eigene Basis, Im Feld, Flaggenpunkte und Tipps. **Bilder** zeigen, wie es aussieht: Waffenwerkbank,
Aufsatz-Schnellmenü, Granaten, Militärkarte, Panzer, Fahrzeug-Konfigurator, Söldnerstützpunkt, die festen
Stellungen, Außenposten, Aufträge, das Raketensilo, Dienstbuch, Kommandeur und ein Lager bei Nacht. Blättern mit den Pfeilen, dem Mausrad oder den Pfeiltasten;
das Buch merkt sich die zuletzt offene Seite. Alle Texte gibt es auf Deutsch und Englisch.

![Feldhandbuch mit Bildern](docs/img/manual_pictures.png)

## Söldner und Beute
* **Söldner** spawnen selten unter freiem Himmel in der Oberwelt, bei Tag und Nacht (Gruppen von 1–3).
  Sie tragen zufällig Pistole, MP, Sturmgewehr oder Schrotflinte (manchmal mit Aufsatz),
  halten Abstand, weichen seitlich aus, schießen in Feuerstößen, laden nach und werfen Granaten.
* Manche tragen einen ballistischen Helm oder einen Plattenträger.
* Beute: Munition, Waffenteile, gelegentlich Aufsätze, Granaten und Baupläne.
* **Lärm:** Schüsse und Explosionen locken feindliche Monster im Umkreis an (Pistole 32, Gewehr 48,
  Scharfschützengewehr 64, .50 BMG 80 Blöcke). Mit Schalldämpfer hört man dich nur noch auf wenige Blöcke.

## Soldaten
Eigene Truppen statt Söldner: In der **Kaserne** wirbst du Soldaten für Smaragde an.

| Rolle | Kosten | Ausrüstung | Stärke |
|---|---|---|---|
| Schütze | 8 ◆ | M4A1/G36/AUG/SCAR-H mit ACOG oder Rotpunkt, Helm, Weste | Allrounder |
| MG-Schütze | 14 ◆ | M249 mit Zweibein, schwer gepanzert | lange Feuerstöße, hält Gegner nieder (verlangsamt, schwächt, streut ihre Schüsse) |
| Scharfschütze | 14 ◆ | M24 oder M110, Tarnanzug | trifft auf große Entfernung |
| Sanitäter | 10 ◆ | MP5/MP7/MP5SD mit Rotpunkt | heilt verwundete Soldaten und dich, stoppt Blutungen |
| Panzerabwehr | 16 ◆ | M4/AK-74 mit Rotpunkt, **RPG-7** mit 3 Raketen, Schutzweste | schießt Raketen auf **besetzte Feindfahrzeuge** (8–70 Blöcke) und große Monster; nie, wenn eigene Leute in der Nähe des Ziels sind. Außerhalb von Gefechten kommt alle 30 s eine Rakete nach |
| Pionier | 12 ◆ | Flinte (SPAS-12, M870 oder M4 Super 90) | **repariert** beschädigte eigene (oder herrenlose) Fahrzeuge und Geschütze bis 20 Blöcke weit, 10 % alle 1,5 s – auch unter Feuer |
| Funker | 15 ◆ | M4/G36 mit Optik, Funkgerät | fordert **Mörserfeuer** an: Ist sein Ziel 24–120 Blöcke weit weg und in Sicht, kommen wenige Sekunden später 4 Granaten herunter. Nie mit eigenen Leuten näher als 12 Blöcke am Ziel; danach 60 s Pause |

* **Kaserne** (Rezept: `grüne Wolle ×3 / Eisen, Glocke, Eisen / Bretter, Holztür, Bretter`): Rechtsklick öffnet
  das Anwerbe-Menü, der Soldat meldet sich vor der Tür. Im Kreativmodus kostenlos.
* **Funkgerät** (Rezept: `Blitzableiter / Eisen, Redstone, Eisen / Eisen, Kupfer, Eisen`): Schleichen + Rechtsklick
  wählt den Befehl, Rechtsklick sendet ihn an alle Soldaten im Umkreis von 128 Blöcken:
  *Mir folgen*, *Stellung halten*, *Vorrücken* (zum Blickpunkt), *Ziel angreifen* (anvisiertes Wesen),
  *Aufsitzen* (anvisiertes Fahrzeug), *Absitzen*.
* **Rechtsklick auf einen eigenen Soldaten:** mit leerer Hand folgen/halten umschalten, mit einer Waffe in der
  Hand tauscht er seine Waffe gegen deine.
* Soldaten greifen Monster und alles an, was dich oder sie angreift, laden nach, gehen beim Nachladen in
  Deckung und werfen Granaten. Beim Halten bleiben sie in der Nähe ihres Postens. Sie treffen weder dich noch
  einander (Querschläger und Splitter ausgenommen) und heilen sich außerhalb des Gefechts langsam.
* **Verwundete:** Fällt ein Soldat im Gefecht unter 30 % seiner Lebenspunkte, geht er **verwundet zu Boden**
  (liegt flach, kleineres Ziel, kann weder kämpfen noch laufen; du bekommst einen Hinweis). Der nächste Kamerad
  in bis zu 24 Blöcken (gern auch der Sanitäter) rennt hin, **zieht ihn
  rückwärts aus der Schusslinie** (weg von dem, der ihn getroffen hat, wenn möglich hinter Deckung), kniet sich
  hin und verbindet ihn: Blutung gestillt, zurück auf die Hälfte seiner Lebenspunkte (der **Sanitäter** bringt
  ihn auf 80 %). Dann steht er auf und macht weiter. Kommt niemand, verbindet er sich nach 20 ruhigen Sekunden
  selbst.
* **Fahrzeuge:** aufgesessene Soldaten bedienen Waffenstationen (Geschütz, MG, Bordkanone) und schießen aus
  offenen Sitzen. Steigst du in ein Fahrzeug, in dem nur Soldaten sitzen, übernimmst du mit Rechtsklick das
  Steuer und sie verteilen sich auf die übrigen Plätze.
* **Soldaten am Steuer:** wer auf dem ersten Platz sitzt, fährt bzw. fliegt – Jeep, Panzer, Boot, Hubschrauber
  und Flugzeuge. Mit **Schleichen + Rechtsklick** steigst du als Schütze dazu und überlässt ihm das Fahren.
  * **G antippen** schickt das Fahrzeug dorthin, wo du hinschaust (Markierung am Zielpunkt). Blickst du in den
    Himmel, hält es an: Hubschrauber landen, Flugzeuge kreisen über der Stelle.
  * **G halten** tauscht den Platz mit dem Soldaten am Steuer – oder gibt das Steuer an einen deiner Soldaten ab.
  * Auch die Funkbefehle gelten: *Stellung halten* stoppt, *Vorrücken* fährt zum Blickpunkt, *Mir folgen* fährt
    hinter dir her (sitzt du selbst mit drin, wartet der Fahrer auf deine Befehle). Luftfahrzeuge am Boden
    starten nur auf ausdrücklichen Befehl; aus fliegenden Luftfahrzeugen springt niemand ab.
  * Bodenfahrzeuge fahren um Mauern, Abgründe und Wasser herum (Amphibienfahrzeuge schwimmen, Boote bleiben im
    Wasser), setzen zurück, wenn sie feststecken, und warten, statt eigene Leute zu überfahren.
  * Hubschrauber halten rund 20 Blöcke Abstand zum Gelände und zu Hügeln voraus, Flugzeuge starten geradeaus und
    kreisen dann links herum hoch über dem Ziel (die AC-130 mit der Bordkanone zur Kreismitte). Landen musst du
    Flugzeuge selbst – Platz tauschen und los.
* Fällt ein Soldat, bekommst du eine Nachricht. Höchstens 8 Soldaten pro Spieler (`soldierLimit`).

## Stützpunkt (eigene Basis)
Eine eigene Militärbasis nach dem Vorbild echter Feldlager (FOB). Sie folgt einem festen **Masterplan**: Alles liegt
auf einer Höhe, Straßen und Zaun passen zusammen, und spätere Gebäude bekommen feste Bauplätze.

* **Stützpunkt-Planer** (Rezept: `Papier, Karte, Papier / Papier, Eisen, Papier / Papier, Kompass, Papier`):
  Dort hinstellen, wo das **Haupttor** hin soll, in Richtung Basis schauen und Rechtsklick. Das Gelände wird
  vermessen, Umrisse zeigen die Zaunlinie (grün), die Fläche für das spätere Flugfeld (gelb) und den Rand, an dem
  das Gelände angeglichen wird (weiß). Im Chat steht die Basishöhe, wie viel abgetragen und aufgefüllt wird und der
  Wasseranteil. **Nochmals Rechtsklick** an derselben Stelle in dieselbe Richtung gründet den Stützpunkt,
  Schleichen + Rechtsklick bricht ab. Zu nasses Gelände (über 15 % Wasser) wird abgelehnt. Ein Stützpunkt pro Welt.
* **Planieren:** Der Kernbereich (140 × 84 Blöcke) wird auf die mittlere Geländehöhe gebracht. Nach außen läuft
  die Fläche über **25 Blöcke** weich ins Gelände aus – Hügel werden abgetragen, Senken aufgefüllt, mit leicht
  welligem Übergang, Gras auf flachen und Fels auf steilen Stücken, Sand in der Wüste. Bäume auf der Fläche werden
  ganz gefällt, Höhlen direkt darunter verfüllt. Das läuft sichtbar Stück für Stück (gut eine halbe Minute) und
  wird mit der Welt gespeichert. **Achtung:** Was auf der Fläche steht, auch Eigenbauten, wird abgetragen.
* **Aufbau beim Gründen:**
  * **Umzäunung:** zwei Reihen Stacheldrahtrollen vor einem Maschendrahtzaun mit Stacheldraht-Ausleger oben,
    vorne zusätzlich eine Wand aus HESCO-Barrieren, Patrouillenweg innen.
  * **Wachtürme** aus Beton an allen Ecken, an den Seiten und beiderseits des Tors: hohler Schaft mit Leiter innen,
    Plattform in 5 m Höhe mit Brüstung und umlaufendem Sichtschlitz, Flachdach. Dazwischen **Kampfstände** aus
    Sandsäcken mit Schießscharte und Deckung.
  * **Torwache (ECP):** Betonsperren als Schikane, Wachhäuschen aus Beton mit Sandsäcken, Schilder, Lampen und eine
    **Schranke**, die oben steht. Ein Rechtsklick auf den rot-weißen Pfosten (oder den Schlagbaum) **schwenkt den
    rot-weiß gestreiften Schlagbaum** wie eine echte Schranke langsam herunter bis auf den Auflagepfosten gegenüber
    (dann kommt kein Fahrzeug durch), ein zweiter schwenkt ihn wieder hoch.
  * **Straßen:** Asphalt-Hauptstraße mit Mittellinie vom Tor bis zum hinteren Tor (Richtung Flugfeld),
    Querstraße aus **Betonplatten** mit gepflasterten Bordsteinen, Gehwege aus **Pflastersteinen**, Laternen,
    Streifenweg innen aus Betonplatten.
  * **Gefechtsstand (TOC)** in der Mitte der Basis: Betonbau mit Flachdach und Klimageräten in einem HESCO-Ring,
    Stahltür (Knopf außen, Trittplatte innen) hinter einer Reihe T-Walls. Innen der **Lagetisch**, Arbeitsplätze mit
    Bildschirmen, Lagekarten an der Wand und das **Drohnen-Terminal**. Draußen Stromaggregat mit Treibstofffässern,
    Antennenmasten und Flaggenmast.
* **Lagetisch** (Rechtsklick) – mit **Reitern** oben:
  * **Bauen:** alle Gebäude des Masterplans mit Beschreibung und Materialkosten – was du dabeihast **oder im
    Nachschublager liegt** grün, was fehlt rot. Bezahlt wird zuerst aus dem Inventar, der Rest aus den Kisten und
    Fässern des **Nachschublagers** (der Chat sagt, wie viel von dort kam; im Kreativmodus kostenlos). Das Gebäude
    steht **sofort** auf seinem Bauplatz. Gebaute Gebäude sind markiert.
  * **Lage:** ein **Lageplan** der Basis – gebaute Gebäude grün, baubare gelb, geplante grau, dazu die Wachen (blau),
    die festen Stellungen (grün, zerstört rot), du selbst (blinkend) und das Haupttor; mit der Maus über einem
    Gebäude steht sein Name. Daneben, wie die Basis steht: Diesel, Munition und Fabrik, Verteidigung, Außenposten
    und Nachschub, Wachen, Schäden und Pioniere, Alarm.
  * **Wache:** Wachen aufstellen und abziehen, Angriffe an/aus und ihre Stärke, Alarm und Entwarnung, wann der nächste
    Angriff kommt.
  * **Aufträge:** die Auftragsseite (siehe unten).
  * **Lager:** was im Nachschublager liegt, als Raster mit Anzahl – das nimmt das Bauen mit, wenn es dir fehlt.

  ![Lagetisch: Bauen](docs/img/table_build.png) ![Lagetisch: Lageplan](docs/img/table_situation.png)
  ![Lagetisch: Wache](docs/img/table_guard.png) ![Lagetisch: Nachschublager](docs/img/table_depot.png)
  * **Ansehen:** zeigt ein Gebäude, bevor du es baust. Die Kamera fliegt hoch über den Bauplatz und kreist darüber,
    das Gebäude steht dort als leuchtendes, durchsichtiges **Hologramm** – nur was noch fehlt (bei einem stehenden
    Gebäude also die zerstörten Teile). Ziehen dreht, Mausrad zoomt, „Bauen“ baut es gleich von dort aus.

    ![Vorschau der Unterkunft als Hologramm](docs/img/build_preview.png)
  * **Erneuern:** Ein stehendes Gebäude lässt sich für die **halben Kosten** neu aufbauen – das repariert Schäden
    (z. B. nach einem Angriff) und bringt es nach einem Mod-Update auf den neuesten Plan (so bekommt etwa ein altes
    Munitionslager den neuen Look). Was in Kisten und Fässern liegt, bleibt erhalten. Geht nur für die oberste
    Ausbaustufe eines Gebäudes (Fahrzeughalle 1 nicht, wenn Stufe 2 steht) und nicht für die Nachrüstungen.
  * **Fahrzeughalle** (256 Bruchstein, 48 Eisen, 16 Glas, 8 Redstone): Betonhalle mit drei Durchfahrten
    (9 × 12 × 7 innen, Tore 7 breit – Panzer, PzH 2000 und der lange Raketen-LKW passen rein), hochgerollte Rolltore,
    Warnstreifen, Prüfgrube, Werkbänke (Werkbank, Amboss, Schmiedetisch, Schleifstein, Waffenwerkbank, Kisten),
    Kettenzüge. Daneben Büro, Waschplatz und markierte Stellplätze, davor Asphalt bis zur Querstraße.
  * **Unterkunft** (192 Bruchstein, 16 Eisen, 32 Glas, 12 grüne Wolle, 32 Eichenbretter): zweistöckiger Betonbau.
    Unten das **Rekrutierungsbüro** mit dem Kasernen-Tisch (Soldaten anwerben wie gewohnt), Aufenthaltsraum und
    Treppenhaus, oben der Schlafsaal mit Betten und Spinden. Vordach, Fahnenmast und ein Schutzbunker aus Beton
    und Sandsäcken nebenan.
  * **Ausbaustufen** – jede sieht anders aus und bringt etwas. Beim Ausbau wird das Gebäude neu errichtet;
    was in Kisten und Fässern lag, kommt in die Kisten des neuen Gebäudes (was nicht passt, liegt danach am Platz
    der ersten Kiste auf dem Boden und verschwindet nicht):
    * **Fahrzeughalle Stufe 2** (320 Bruchstein, 64 Eisen, 4 Eisenblöcke, 16 Glas, 16 Redstone, 4 gelber Farbstoff):
      fünf statt drei Hallen über den ganzen Bauplatz, ein **Brückenkran** auf Laufschienen unter dem Dach.
      Erst damit baut das Fahrzeug-Terminal auch Kettenfahrzeuge und schwere Fahrzeuge (Panzer, Schützenpanzer,
      PzH 2000, Gepard, M270, Stryker, Raketen-LKW …).
    * **Unterkunft Stufe 1/2:** Jede Stufe erlaubt **4 Soldaten mehr** (Grundwert aus der Config, Standard 8 → 12 → 16).
      Stufe 2 (wie Stufe 1 plus 8 Smaragde) setzt ein drittes Stockwerk mit einem weiteren Schlafsaal drauf.
  * **Hubschrauberlandeplätze** (160 Bruchstein, 16 Eisen, je 8 weißer und gelber Farbstoff, 16 Glowstonestaub,
    8 Glas): zwei Landeplätze 15 × 15 mit H, Aufsetzring und eingelassener Befeuerung, eine Flugbetriebs-Hütte aus
    Beton mit Terminal, Windsack, Funkmast, Tankstelle mit Fässern und Löschposten.
  * **Wartungsstand Hubschrauber** (32 Eisen, 2 Eisenblöcke, 12 Gerüste, 2 Ambosse, 4 gelber Farbstoff, 8 Redstone;
    braucht die Landeplätze): an jedem Landeplatz ein Werkzeugcontainer mit Werkbank und Amboss, ein Arbeitsgerüst
    für den Rotorkopf, dazu ein Bodenstromgerät und ein Flutlicht. Ab dann **reparieren** die Landeplätze die
    Hubschrauber auch. Eine ganze Halle passt neben den Landeplätzen nicht in den Plan, daher ein Stand.
    ![Wartungsstand an den Landeplätzen](docs/img/heli_stand.png)
  * **Flugfeld** (768 Bruchstein, 96 Eisen, 64 Kohle, 48 Glas, 32 Glowstonestaub, 16 Redstone, 16 weißer Farbstoff):
    Das Gelände hinter der Basis wird erst **vermessen und planiert** (wie beim Gründen, gut eine halbe Minute;
    die Basis selbst bleibt dabei unangetastet), dann entsteht alles auf einmal: **Start- und Landebahn 175 × 15**
    mit Schwellenmarkierung, Mittellinie und Randbefeuerung, Rollweg mit Zufahrten zu beiden Bahnenden, **vier
    Beton-Hangars** (Bogendach wie echte Flugzeugschutzbauten, innen 16 × 16), **zwei große Abstellflächen**
    (38 × 29) für AC-130, B-21 und V-22, Vorfeld, **Tower** mit Glaskanzel, Leiter und Terminal, Windsack, eigener
    Zaun mit Wachtürmen, der an den Zaun der Basis anschließt, und die Straße vom hinteren Tor.
  * **Nachschublager** (224 Bruchstein, 40 Eisen, 6 Kisten, 8 Fässer, 8 Glas): Lagerhalle mit Rolltor zur
    Querstraße, Regalen aus Fässern und Kisten und Paletten mit Versorgungskisten; an der Hauptstraße eine
    **Tankstelle** mit zwei Dieseltanks und zwei Zapfsäulen (Raffinerien, füllen Kanister) unter einem Dach;
    zwei Schiffscontainer im Hof.
  * **Munitionslager** (192 Bruchstein, 64 Sand, 24 Eisen, 16 Schwarzpulver): ein Ring aus **HESCO-Barrieren**
    rundherum, offen zum Abstellplatz, der ganze Platz aus Betonplatten. Zwei flache **Betonbunker** mit doppelter
    Decke, Stahltür, Warnstreifen und **Munitionskisten** (voll, zum Nachladen wie gewohnt), zwischen und hinter den
    Bunkern **T-Walls** als Splitterschutz; davor ein markierter Platz zum Aufmunitionieren, Warnschilder und
    Löschposten.
  * **Sanitätsstation** (128 Bruchstein, 12 weiße Wolle, 8 roter Farbstoff, 12 Glas, 2 glitzernde Melonen):
    Krankenstation mit rotem Kreuz auf dem Dach, Betten an beiden Wänden, Behandlungsecke mit Braustand,
    Türen zur Hauptstraße und zu den Landeplätzen (MEDEVAC) mit Pflasterweg.
  * **Basis nachrüsten** (8 Eisen, 2 roter Farbstoff, 32 Steinziegel): für eine Basis, die mit einer älteren
    Version gegründet wurde – legt die Straßen neu in Betonplatten und Pflaster und tauscht die alte Schranke aus
    Endstäben gegen die funktionierende. Neu gegründete Basen haben das schon.
  * **Basis nachrüsten: Tore** (16 Eisen, 4 Redstone, 2 Kolben): ebenfalls für ältere Basen – ersetzt die
    Maschendraht-Torflügel vorne und hinten durch **Schiebetore** und die Schranke durch die schwenkende. Das Tor
    zum Fahrzeugpark bekommt man mit **Erneuern** des Fahrzeugparks.
  * **Fahrzeugpark** (256 Bruchstein, 64 Kies, 48 Eisen, 8 gelber Farbstoff, 16 Kohle; nach der Fahrzeughalle):
    ein Anbau **westlich neben dem Lager**, direkt bei der Fahrzeughalle. Das Gelände wird erst planiert, dann
    entsteht ein eigenes umzäuntes Gelände mit Stacheldraht und **12 überdachten Stellplätzen** (12 × 5, Carport
    aus olivem Wellblech, nummeriert). Vor den Plätzen liegt eine Fahrgasse aus Asphalt, dazu die **Fahrbereitschaft**
    (Hütte mit Fahrzeug-Terminal), eine Tankstelle mit Fässern und Laternen. Die Querstraße führt durch ein
    **Doppeltor** im Lagerzaun hinein; der Stacheldraht zwischen Lager und Park wird dafür abgebaut. Das Terminal der
    Fahrzeughalle füllt danach auch die Plätze im Park (erst die Hallen, dann der Abstellplatz, dann der Park).
  * **Flugfeld Stufe 2** (640 Bruchstein, 80 Eisen, 48 Kohle, 16 Glas, 16 Glowstonestaub, 16 gelber Farbstoff):
    Das Gelände jenseits der Bahn wird planiert, dann entsteht dort die **gespiegelte Flugzeile**: noch einmal
    **vier Hangars** (Hangar 5–8), **zwei große Abstellflächen**, Vorfeld und ein zweiter Rollweg mit Zufahrten zur
    Bahn. Der Zaun wird nach hinten versetzt. Damit hat das Flugfeld Platz für 8 Jets und 4 große Maschinen.
  * **Fahrzeug-Terminals** (Rechtsklick) – was ein Terminal baut, hängt davon ab, wo es steht:
    * in der **Fahrzeughalle** oder der Fahrbereitschaft im **Fahrzeugpark**: Bodenfahrzeuge (schwere erst mit
      Fahrzeughalle Stufe 2),
    * in der Hütte an den **Landeplätzen**: Hubschrauber (Kampfhubschrauber, Little Bird, UH-60),
    * im **Tower**: Flugzeuge (A-10, F-35, Eurofighter, B-21, AC-130, Predator) und die V-22.

    Reiter **Bauen**: dieselben Teile wie im Rezept, das Fahrzeug steht sofort auf dem **ersten freien Platz, auf den
    es passt** – gerechnet wird mit der echten Größe samt Rotor und Spannweite. Bodenfahrzeuge kommen in eine Halle
    (Nase zum Tor), sonst auf den **Abstellplatz** an der Querstraße und dann in den **Fahrzeugpark**. Hubschrauber kommen auf die Landeplätze. Jets
    und die Predator kommen in die Hangars (Nase zum Vorfeld). AC-130, B-21 und V-22 passen in keinen Hangar und
    kommen auf die großen Abstellflächen. Ist kein passender Platz frei, wird nichts gebaut und nichts bezahlt.
    **Boote** (Patrouillenboot, Landungsboot) baut das Terminal der Fahrzeughalle auch – sie werden **verladen** und
    landen im Inventar, damit die Basis nicht am Wasser liegen muss. Rechtsklick auf Wasser setzt sie ab.
    Neben der Liste dreht sich das Fahrzeug unter dem Mauszeiger (oder das angeklickte) **in 3D**, mit Hülle,
    Panzerung, Tempo, Tank, Plätzen und Waffen; mit der Maus ziehen dreht es.

    Reiter **Aufrüsten** – der **Konfigurator**: Die Kamera fliegt zum Fahrzeug auf seinem Platz und kreist darum
    (ziehen dreht, Mausrad ändert den Abstand), links stehen die Bausätze, die passen. Zeigst du auf einen, leuchtet er
    als **Geist** am Fahrzeug, und rechts zeigen Balken, was er ändert: Hülle, Panzerung, Splitterschutz, Tempo und
    Tank (grün besser, rot schlechter), darunter, was er sonst kann. Eingebaut wird der Bausatz aus dem Inventar oder,
    falls keiner dabei ist, direkt dessen Teile. Mit `<` `>` geht es zum nächsten Fahrzeug, die Kamera gleitet hinüber.

    ![Terminal mit 3D-Vorschau](docs/img/workshop_3d.png) ![Konfigurator: Reaktivpanzerung als Geist](docs/img/workshop_config.png)
* **Versorgung in der Basis** – ein Fahrzeug, das **stillsteht** (Motor darf laufen), wird an diesen Plätzen alle
  2 Sekunden versorgt; wer drinsitzt, sieht in der Statuszeile, was gerade passiert, mit Hülle und Tank in Prozent:
  * **Fahrzeughalle** (Hallenplätze): **Reparieren** (5 % pro Takt),
  * **Tankstelle** am Nachschublager und **Tankfässer** im Fahrzeugpark: **Tanken** (10 % pro Takt),
  * markierter Platz im **Munitionslager**: **Aufmunitionieren** (15 % pro Takt, auch Nebel- und Täuschkörper),
  * **Landeplätze**: Tanken und Aufmunitionieren (wie ein vorgeschobener Versorgungspunkt), mit dem
    **Wartungsstand** auch Reparieren,
  * **Flugfeld** (Hangars und Abstellflächen): Reparieren, Tanken und Aufmunitionieren,
  * **Sanitätsstation**: wer drinnen steht oder liegt – du und deine Soldaten – bekommt Regeneration.

* **Wachen** – am Lagetisch schickt **„Wachen aufstellen“** deine freien Soldaten in der Nähe auf die Posten:
  zuerst in die **Torwache**, dann auf die Plattformen der **8 Wachtürme** der Basis (und der Türme am Flugfeld,
  sobald es steht). Wer die Leiter nicht hinaufkommt, klettert eben hoch. Eine Wache bleibt auf ihrem Posten und
  schießt von dort, statt dem Feind nachzulaufen. **„Abziehen“** holt alle Wachen zurück, sie folgen dir dann wieder;
  ein Funkbefehl an einen einzelnen Soldaten zieht auch nur ihn ab. Das Menü zeigt, wie viele Posten besetzt sind.
  * Die **Torwache** bedient die **Schranke**: hoch für dich, deine Soldaten und Fahrzeuge mit ihnen an Bord, wieder
    runter, wenn ihr durch seid. Kommen Feinde (Monster, Söldner, feindliche Fahrzeuge) auf 32 Blöcke ans Haupttor,
    **schließt sie das Tor** und meldet es; für ein eigenes Fahrzeug macht sie kurz auf. Ist es 30 Sekunden ruhig,
    öffnet sie es wieder. Nachts bleibt das Tor so meist zu.
* **Angriffe auf die Basis** – alle paar Tage (Standard: im Schnitt 3, frühestens einen Tag nach der Gründung) greifen
  Söldner die Basis an, aber **nur, während du dort bist**. Per Funk kommt die Meldung, aus welcher Richtung und mit
  wie vielen Leuten und Fahrzeugen. Ein Trupp zu Fuß marschiert aufs Haupttor zu; je weiter die Basis ausgebaut ist,
  desto größer der Trupp, und dazu kommen Fahrzeuge, die vor dem Tor kreisen und kämpfen: ab 4 Gebäuden ein Jeep,
  ab 8 ein MRAP (ab „Normal“), ab 11 ein Schützenpanzer bzw. auf „Schwer“ ein Kampfpanzer. Eine Leiste oben zählt die
  Angreifer; sind alle erledigt, ist der Angriff abgewehrt.
  * **Einstellen:** direkt am **Lagetisch** mit den Knöpfen **„Angriffe: An/Aus“** und **„Stärke“** (Leicht, Normal,
    Stark, Extrem; das Menü zeigt auch, in wie vielen Tagen etwa der nächste Angriff kommt) – oder in den
    Einstellungen („Angriffe auf die Basis“, „Stärke der Angriffe“, „Tage zwischen Angriffen“). **Leicht:** gut halb so
    viele Söldner, Fahrzeuge erst bei einer großen Basis; **Stark:** anderthalbmal so viele, Fahrzeuge früher, ab 14
    Gebäuden ein zweiter Jeep; **Extrem:** doppelt so viele (bis 24), Kampfpanzer auch auf „Normal“, dazu ein zweiter
    Jeep und MRAP. Ändern dürfen das der Besitzer der Einzelspielerwelt und Operatoren.
  * **Jeder Angriff ist anders:** Die Söldner kommen meist von vorn aufs Haupttor, oft aber auch von **Westen, Osten
    oder von hinten** (Süden). Ab „Stark“ teilt sich ein großer Trupp gern zum **Zangenangriff** – eine zweite Gruppe
    kommt von der anderen Seite. Bei einer größeren Basis graben sich ein **Mörsertrupp** (Mörser und zwei Mann
    Bedeckung) gut 50 Blöcke draußen ein und beschießt die Basis, bis du ihn ausschaltest, und **Scharfschützen** legen
    sich auf die Höhen. Nachts schießt der Mörser **Leuchtgranaten**. Auf „Extrem“ kommt bei einer großen Basis ein
    **Kampfhubschrauber** dazu. Die Funkmeldung sagt jeweils, was anrückt.
  * **Beute:** Gefallene Angreifer lassen eine Extra-Handvoll Patronen und oft (40 %) ihr **Gewehr** fallen. Ist der
    Angriff abgewehrt, steht dort, wo die meisten gefallen sind, eine **Beutekiste** mit rotem Rauch – drin: Munition
    der Kaliber, die sie dabeihatten, Splitter- und Rauchgranaten, Waffenteile, Verbände, der **Sold** (Smaragde, mehr
    je größer der Angriff) und manchmal ein **Bauplan**. Der Chat nennt die Koordinaten. **Fahrzeuge**, deren Besatzung
    gefallen ist, kannst du einfach übernehmen (einsteigen – sie gehören dann dir).
* **Alarm** – am Lagetisch **„ALARM auslösen“**: Die **Sirene** auf dem Gefechtsstand heult, die **Rundumleuchten**
  an den Toren drehen sich, und **alle Soldaten der Basis** rennen auf ihre **Gefechtsstationen** – Wachtürme,
  Torwache, Kampfstände. **„Entwarnung“** schickt sie zurück, wo sie vorher waren. Bei einem Angriff geht der Alarm
  von selbst los und endet, wenn er abgewehrt ist. Ältere Basen bekommen Sirene und Leuchten mit
  **„Basis nachrüsten: Alarm“** (dabei kommt auch der Asphalt vors Munitionslager).
* **Aufträge** – am Lagetisch Reiter **„Aufträge“**: Jeden Tag gibt es **vier Angebote** aus sieben Arten, meist
  150–350 Blöcke draußen in irgendeiner Richtung (nie auf dem Meer). Einer läuft zur Zeit, du hast **2 Tage**; das
  Ziel steht als goldene Raute auf der **Karte**. Der Feind wird erst hingesetzt, wenn jemand bis auf ~100 Blöcke
  herankommt.
  * **Söldnertrupp ausheben** – 5–7 Söldner haben sich eingenistet; alle ausschalten.
  * **Absturzstelle sichern** – ein Versorgungshubschrauber ist abgestürzt (Wrackteile, Feuer, Kiste mit rotem Rauch);
    die Plünderer vertreiben und zur Kiste gehen. Die Kiste darfst du behalten.
  * **Piloten bergen** – Söldner halten einen abgeschossenen Piloten fest. Sind die Wachen erledigt, geh zu ihm: Er
    bekommt eine Pistole, folgt dir und muss **lebend in die Basis**. Danach bleibt er in deinem Trupp. Fällt er, ist
    der Auftrag gescheitert.
  * **Konvoi eskortieren** – zwei **Versorgungs-LKW** (je ein Fahrer und ein MG-Schütze, Soldaten des Auftrags, nicht
    deine) fahren vom Haupttor zu einem **Dorf** oder einem deiner **Außenposten** (200–900 Blöcke). Sie fahren nur,
    solange jemand **in ihrer Nähe** ist (64 Blöcke) – sonst warten sie. Kurz nach der Hälfte liegen **Söldner im
    Hinterhalt** am Straßenrand. Mindestens **ein LKW** muss ankommen; fällt ein Fahrer, kannst du den LKW selbst
    hinfahren.
  * **Nachschub abwerfen** – ein **Spähtrupp** (4 Soldaten hinter Sandsäcken) ist 350–700 Blöcke draußen
    eingeschlossen, Söldner rücken an. Du bekommst **3 Abwurfpakete**: aus einem **Hubschrauber oder Flugzeug**
    (mindestens 15 Blöcke über Grund) mit Rechtsklick abwerfen, sie schweben am Fallschirm hinunter. **Zwei** müssen
    beim Spähtrupp landen (30 Blöcke), jedes heilt ihn. Fällt der Spähtrupp, ist der Auftrag gescheitert.
  * **Dorf verteidigen** – ein **Dorf** meldet anrückende Söldner, mit **Ankunftszeit** (mindestens 3 Minuten, mehr
    für weite Wege; kurz vorher kommt ein Countdown). Sei rechtzeitig dort: Die Söldner kommen in **2 Wellen**
    (3 auf „Schwer“), jede aus einer anderen Richtung und einen Mann stärker; die nächste kommt, wenn von der letzten
    nur noch einer steht. Ist niemand im Dorf, wenn sie kommen, oder lebt am Ende weniger als die Hälfte der
    Dorfbewohner, ist der Auftrag gescheitert. Dörfer werden so gesucht wie beim Locate-Befehl, ohne das Land zu
    erzeugen. Ein gehaltenes Dorf wird zum [Verbündeten](#im-feld-leitfaden-dienstbuch-verbündete-kommandeure-wetter).
  * **Aufklärung** – **drei Punkte** 250–500 Blöcke draußen, je 120–200 Blöcke auseinander, jeder von 2–3 Söldnern
    bewacht (sie erscheinen, wenn jemand auf 160 Blöcke herankommt). Einen Punkt aufklären: mit dem **Fernglas**, der
    **Drohnenkamera** oder vom MG eines Fahrzeugs aus **markieren** (höchstens 24 Blöcke daneben) – oder mit der Drohne
    **darüberfliegen** (40 Blöcke). Jeder Punkt meldet sich per Funk und deckt die Feindstellungen 200 Blöcke um ihn
    auf. Alle drei: geschafft. Die Karte zeigt nur die Punkte, die noch fehlen.
  * **Lohn:** Smaragde (mehr für größere Trupps und weitere Wege), dazu je nach Auftrag Granaten, Eisen, Verbände, ein
    Fallschirm, Brot oder Nebelgranaten und oft ein **Bauplan**. Abbrechen geht jederzeit; danach gibt es neue Angebote. Übrig
    gebliebene LKW, Fahrer und Spähtrupps ziehen ab, sobald niemand mehr hinsieht.

  ![Aufträge am Lagetisch](docs/img/missions_new.png) ![Der Konvoi am Haupttor](docs/img/convoy_start.png)
  ![Der Konvoi unterwegs – Hinterhalt](docs/img/convoy_ambush.png) ![Abwurfpaket am Fallschirm](docs/img/airdrop_drop.png)
  ![Der Spähtrupp im Gefecht](docs/img/airdrop_patrol.png)
  ![Erste Welle am Dorf](docs/img/village_wave.png)
* **Pioniere reparieren die Basis** – was Explosionen, Panzergranaten und Beschuss aus der Basis reißen (Mauern,
  Dächer, Straßen, Glas, Zäune), merkt sich die Basis. Soldaten mit der Rolle **Pionier** gehen hin und **setzen es
  Block für Block wieder ein**, von unten nach oben – während des Alarms nicht, danach sofort. Das Material nehmen sie
  aus den Kisten und Fässern im **Nachschublager**: am liebsten genau den Block, sonst Ersatz (Bruchstein für Stein
  und Beton, Bretter für Holz, Glas, Erde/Kies/Sand, Wolle). Fehlt etwas, melden sie es. Der Lagetisch zeigt, wie
  viele Blöcke kaputt sind und wie viele Pioniere arbeiten. Abschaltbar („Pioniere reparieren die Basis“).
* **Diesel** – die Basis hat ein **Tanklager** (Start 600 l, fasst 1500 l). Die **Stromaggregate** verbrauchen nachts
  Diesel, und die **Tankstellen** (Zapfsäulen am Nachschublager, Tankfässer) füllen Fahrzeuge daraus. Ist es leer,
  stehen die Generatoren, das Flutlicht bleibt aus und an den Tankstellen gibt es nichts. Mit dem **Kanister** an
  einer Zapfsäule: Rechtsklick füllt ihn aus dem Tanklager, Schleichen + Rechtsklick gießt ihn hinein. Der Lagetisch
  zeigt den Stand. Ohne Raffinerie kommt laufend etwas Diesel von daheim nach (18 l pro Minute, bis 600 l). Wer das nicht will: Einstellung „Basis braucht Diesel“ aus.
* **Raffinerie** (Bau-Menü; im **Ostbereich** neben dem Lager, wird erst planiert): sieht aus wie eine echte kleine
  Raffinerie – zwei **Ölpumpen** (Pferdekopfpumpen), Rohrbrücke, Prozessanlage mit zwei **Destillationskolonnen**,
  Stripper, Röhrenofen mit Schornstein und Wärmetauschern, **Tanklager** mit vier Tanks in einer Auffangwanne,
  **Fackel** in der Ecke, **Verladestation** mit Zapfsäulen, Leitwarte und eigener Wachturm. Sie erweitert das
  Tanklager um 6000 l und fördert laufend Rohöl (90 l pro Minute). **Biomasse** (Pflanzen, Setzlinge, Laub, Ernte,
  verrottetes Fleisch …) in den **Beschickungskisten** der Leitwarte macht schnell mehr Diesel (1,5 l pro Einheit). An der Verladestation werden
  Fahrzeuge betankt.
* **Munitionsfabrik** (Bau-Menü, braucht das Munitionslager; im Ostbereich neben der Raffinerie): Betonhalle mit
  Schornstein, **Rohstoffannahme** (drei Kisten mit Trichtern an der Westwand), zwei **Fertigungsstraßen**
  (Schmelzofen, Förderband, Schneider, Presse, Zündhütchen, Verpackung), Regal mit fertigen Munitionskisten,
  großes Tor zur Straße. Sie arbeitet **über Zeit** wie die Raffinerie: alle 10 Sekunden macht sie bis zu
  **4 Sätze**, jeder aus **1 Schwarzpulver + 1 Metall** (Eisen-/Kupferbarren, Blöcke zählen 9, Rohmetall ½, leere Hülsen ½)
  und gut für **6 Versorgungspunkte** – bis zu 144 Punkte pro Minute; ein Satz braucht nur 0,6 l Diesel. Was fertig ist, wird **von selbst
  eingelagert**: erst in den Vorrat des Munitionslagers (400, mit Fabrik 1200 Punkte), von dort werden die
  **Munitionskisten** im Lager und in der Fabrik automatisch nachgefüllt. **Aufmunitionieren** von Fahrzeugen an
  Munitionspunkt, Hubschrauberlandeplatz und Flugfeld nimmt aus dem Vorrat (Preise siehe **Ladungspunkte** unten). Ohne
  Fabrik kommt etwas Nachschub von daheim, bis 200 Punkte (12 pro Minute). Der Lagetisch zeigt Vorrat, Kisteninhalt und was
  der Fabrik fehlt (Pulver, Metall, Diesel, Lager voll). Einstellung „Basis zählt Munition“ aus = Aufmunitionieren
  kostenlos.

  **Ladungspunkte** – was eine volle Ladung einer Fahrzeugwaffe kostet (gilt für den Basisvorrat, die Munitionskiste
  und den Versorgungs-LKW; ein Punkt bringt den entsprechenden Bruchteil):

  | Punkte | Waffen |
  |---|---|
  | 3 | MGs: schweres MG, Koax, Minigun, Türschütze |
  | 4 | 40-mm-Granatwerfer, Mörser (alle Sorten), Hellfire |
  | 6 | Maschinenkanonen (25/30/35 mm, GAU-8, C-RAM), Panzerabwehrlenkraketen, Luft-Luft- und Flugabwehrraketen |
  | 8 | Kanone (AP/HE), 70-mm-Raketen, Bofors 40 mm, 105-mm-Haubitze, Bomben (Jet) |
  | 12 | Raketenartillerie, 155-mm-Haubitze |
  | 16 | Bombenschacht (B-21), taktische Raketen |

  ![Munitionsfabrik](docs/img/fob_factory.png) ![Fertigungsstraßen](docs/img/fob_factory_inside.png)
  ![Munition am Lagetisch](docs/img/fob_factory_table.png)
* **Feste Verteidigung** (Bau-Menü, sechs Gebäude; Stellungen auf eigenen Plätzen am Zaun): Wenn der **Alarm** läuft,
  kämpfen die Stellungen von selbst gegen Söldner und ihre Fahrzeuge. **Auch ohne Alarm halten sie die Monster fern:**
  Was feindlich ist und bis auf **24 Blöcke** an das Gelände der Basis herankommt, wird beschossen – das MG nimmt alles,
  die Nahbereichsabwehr fliegende Monster (Phantome, Ghasts, Lohen), die Panzerabwehr große (Verwüster, Wärter), die
  Flugabwehr Ghasts und den Wither. Benannte Monster und Endermen, die niemand gereizt hat, bleiben verschont. Gefeuert
  wird nur mit freier Schusslinie und nie, solange einer von uns (Spieler, Soldat, Dorfbewohner, Golem) im Weg steht.
  Geländeschaden richten sie keinen an, und **durch den Maschendrahtzaun** schießen sie hindurch, ohne ihn zu
  zerlegen (das gilt für alle Kugeln und Geschosse: Maschendraht und Stacheldraht halten nichts auf). Jede Stellung kann
  auch ein Spieler selbst besetzen. Abschaltbar in den Einstellungen („Verteidigung schießt auf Monster“).
  * **MG-Stellungen** (4× vorn und hinten, schweres MG, Reichweite 100): auf einer **Feuerplattform** aus HESCO mit
    Leiter. Die Waffe sitzt auf einem hohen Sockel über den Sandsäcken und kann **45° nach unten** schwenken – sie trifft
    bis etwa **2 Blöcke vor dem Zaun**. Gegen Infanterie, ungepanzerte Fahrzeuge und Monster. Kosten: 24 Eisen,
    48 Bruchstein, 8 Redstone, 16 Sand.
  * **MG-Stellungen an den Flanken** (4× am West- und Ostzaun, nach den MG-Stellungen): decken den Fahrzeugpark und das
    Vorfeld des Ostbereichs. Kosten wie oben.
  * **MG-Stellungen am Flugfeld** (2× beiderseits der Startbahn, nach dem Flugfeld): 16 Eisen, 32 Bruchstein,
    4 Redstone, 12 Sand.
  * **Panzerabwehrstellungen** (2×, Lenkflugkörper, Reichweite 130): ebenfalls erhöht, 40° Rohrsenkung; gegen Fahrzeuge
    am Boden, gelandete Hubschrauber und große Monster. Kosten: 24 Eisen, 32 Bruchstein, 8 Redstone, 2 TNT.
  * **Nahbereichsabwehr** (2×, Schnellfeuerkanone, Reichweite 96, braucht die Stromversorgung): schießt anfliegende
    **Mörsergranaten, Granaten, Raketen und Bomben** der Söldner in der Luft ab; die Geschosse zerlegen sich selbst.
    Fliegende Monster zerfetzt sie mit Annäherungszünder. Kosten: 32 Eisen, 48 Bruchstein, 16 Redstone, 8 Quarz,
    4 weiße Farbe.
  * **Flugabwehr-Raketenbatterie** (2×, Reichweite 180, braucht die Stromversorgung): gegen **Hubschrauber der
    Söldner** in der Luft. Kosten: 32 Eisen, 48 Bruchstein, 16 Redstone, 16 Schwarzpulver, 1 Fernrohr.

  Die Stellungen nehmen ihre Munition aus dem **Munitionsvorrat** der Basis (MG 3, die anderen 6 Punkte je volle Ladung)
  und verbrauchen im Einsatz etwas **Diesel** (0,05 l/s) – nur, solange sie ein Ziel haben. Pioniere flicken sie nach
  dem Gefecht; eine zerstörte Stellung wird nach einer Minute Ruhe neu aufgebaut (ohne Pioniere nach drei). Sie sind fest
  verbaut und lassen sich nicht einpacken. Der Lagetisch zeigt, wie viele stehen.

  **Wie viel sie abdecken** – durchgerechnet über den echten Bauplan mit Sichtlinie durch alle Gebäude
  (`cd tools && python3 fob_coverage.py`): Mit allen MG-Stellungen erreichen sie einen Mann am Boden auf **76 %** des
  Streifens 20 Blöcke vor dem Zaun, **59 %** des Lagers (der Rest liegt hinter Gebäuden), **79 %** des Fahrzeugparks und
  **93 %** des Flugfelds. Die Luftabwehr reicht über die ganze Basis.

  ![Reichweite der festen Verteidigung](docs/fob_coverage.png)

  ![MG-Stellung hält Monster vom Zaun fern](docs/img/fob_def_monsters.png)

  ![MG-Stellung](docs/img/fob_def_mg.png) ![Panzerabwehrstellung](docs/img/fob_def_at.png)
  ![Nahbereichsabwehr](docs/img/fob_def_cram.png) ![Flugabwehr-Raketenbatterie](docs/img/fob_def_sam.png)
* **Raketensilo** (Bau-Menü, nach Stromversorgung und Munitionslager; im Ostbereich in der Ecke hinter der Raffinerie,
  wird erst planiert; 512 Bruchstein, 96 Eisen, 8 Eisenblöcke, 32 Redstone, 16 Obsidian, 8 Glas, 4 Komparatoren): ein
  **unterirdisches Silo für einen Marschflugkörper**. Oben sieht man nur das Vorfeld – den schweren, zweiteiligen
  **Silodeckel** auf Schienen über dem Schacht, den gelb-schwarzen Kragen, zwei Warnleuchten und das kleine
  Einstiegshaus. Eine Leiter führt hinunter in den **Leitstand** mit dem **Startpult** und einem Panzerglasfenster in
  den 15 Blöcke tiefen Schacht: Dort steht die Rakete beleuchtet auf ihrem Startgestell. Eine eigene MG-Stellung am
  Ostzaun schützt die Anlage.
  * **Marschflugkörper** (`Panzerplatte Komparator Panzerplatte` / `TNT TNT TNT` / `TNT Strahltriebwerk TNT`):
    teuer, und das Silo fasst genau einen. Mit der Rakete in der Hand **Rechtsklick aufs Startpult** lädt sie.
  * **Startpult** (Rechtsklick): die Militärkarte, auf das Silo zentriert, mit **Mindest- und Höchstreichweite** als
    Ringe. **Rechtsklick auf die Karte** setzt das Ziel (oder „Kartenziel übernehmen“ – das Ziel deiner Militärkarte,
    etwa von der Drohne markiert); daneben stehen Entfernung, Flugzeit und der Zustand von Rakete und Deckel.
    **Startfreigabe** schaltet für 5 Sekunden scharf, dann **STARTEN**. Reichweite **200 bis 8000 Blöcke**; jeder Start
    kostet 20 l Diesel aus dem Tanklager. Bis der Deckel offen ist, lässt sich der Start abbrechen.
  * **Der Start:** Die Warnleuchten drehen sich, ein Horn heult, und der Deckel fährt in 5 Sekunden auseinander. Dann
    zündet der Booster – Feuer und Rauch füllen den Schacht und quellen oben heraus –, und die Rakete steigt mit lautem
    Donnern (bis 380 Blöcke weit zu hören) senkrecht aus dem Silo, eine dicke Rauchsäule hinter sich. Gut 30 Blöcke
    über dem Startgestell kippt sie zum Ziel, wirft den ausgebrannten Booster ab, klappt die Flügel aus und fliegt mit ihrem
    Strahltriebwerk weiter, **tief über dem Land** (mindestens 45 Blöcke über Grund, gut 290 km/h). Der Deckel schließt sich
    danach von selbst.
  * **Lange Strecken:** Ist sie außer Sicht aller Spieler, fliegt sie den Mittelteil ungesehen (zweieinhalbmal so schnell, ohne
    unterwegs Gelände zu laden) und taucht **320 Blöcke vor dem Ziel** wieder auf – wer dort wartet, sieht und hört sie
    anfliegen. Kurz vor dem Ziel zieht sie hoch und stürzt sich steil darauf. Flugzeit etwa 14 s auf 1000 Blöcke,
    knapp 50 s auf 8000.
  * **Der Einschlag** – die mit Abstand größte Explosion im Arsenal: Sprengkraft 18 (die taktische Rakete hat 7), ein
    Krater von **15 Blöcken Radius**, **Fahrzeuge bis 32 Blöcke weit** werden an der Panzerung vorbei getroffen (ein
    Kampfpanzer im Umkreis von gut 13 Blöcken hat keine Chance, auf 24 Blöcke verliert er noch ein Viertel), 128
    Splitter und brennende Trümmer rundherum. Ein Feuerball, eine **Druckwelle** aus Staub, die über 100 Blöcke weit
    über den Boden rast, und ein **Rauchpilz**, über 100 Blöcke hoch, der gut eine Minute über der Stelle steht. Bis
    gut 500 Blöcke hört man die Explosion selbst, bis 3000 Blöcke weit den dumpfen Donner. Wer gestartet hat, bekommt die Einschlagsmeldung mit Koordinaten.

  ![Vorfeld mit Silodeckel](docs/img/silo_apron.png) ![Blick aus dem Leitstand in den Schacht](docs/img/silo_window.png)
  ![Startpult mit Karte](docs/img/silo_console.png) ![Der Deckel ist offen](docs/img/silo_open.png)
  ![Start](docs/img/silo_liftoff.png) ![Steigflug](docs/img/silo_climb.png)
  ![Im Marschflug, Flügel ausgeklappt](docs/img/silo_cruise.png) ![Einschlag: Feuerball und Druckwelle](docs/img/silo_impact.png)
  ![Rauchpilz](docs/img/silo_mushroom.png) ![Der Krater](docs/img/silo_crater.png)

* **Schießstand** (Bau-Menü; ebenfalls im Ostbereich): fünf Bahnen von einem überdachten Schützenstand aus,
  **Ringscheiben** auf 10, 25, 50, 75 und 100 m, Entfernungstafeln, Seitenwände und ein Kugelfang aus HESCO, rote
  Flagge, Munitionskiste am Stand. Jeder Treffer auf einer Scheibe wird angezeigt – **Ring, Entfernung, Schuss x/5,
  Summe** –, nach fünf Schuss kommt die **Auswertung der Serie**: Ringe von 50, **Streukreis** in cm und die Zeit.
  Die Ringscheibe gibt es auch einzeln als Block.

  ![Raffinerie](docs/img/fob_refinery.png) ![Schießstand](docs/img/fob_range.png)
  ![Alarm am Haupttor](docs/img/fob_alarm.png) ![Von Pionieren repariert](docs/img/fob_repaired.png)
* **Keine Monster in der Basis:** Auf dem Gelände des Stützpunkts – Lager, Fahrzeugpark und Flugfeld, mit einem
  Streifen von 12 Blöcken rundherum – erscheinen **keine Monster von selbst** (auch nicht in dunklen Hallen oder
  nachts). Angreifer bei einem Angriff auf die Basis, Spawner und Spawn-Eier sind nicht betroffen. Abschaltbar in den
  Einstellungen („Keine Monster in der Basis“).
* **Stromversorgung** (96 Bruchstein, 40 Eisen, 16 Redstone, 16 Glowstone, 32 Kohle, 2 Kolben): ein Generatorhof
  hinter der Sanitätsstation mit zwei **Stromaggregaten**, Tank und Warnschild. Damit gehen **Flutlichtmasten** hoch:
  an Haupttor und hinterem Tor, an den Kreuzungen und am Abstellplatz, im Fahrzeugpark, an den Landeplätzen und am
  Vorfeld (beide Seiten der Bahn). Masten für Park, Landeplätze und Flugfeld kommen dazu, sobald das jeweilige Gebäude
  steht. **Nachts** und bei Gewitter laufen die Aggregate (Abgas, Brummen) und die Flutlichter leuchten den Boden aus,
  Werden beide Aggregate zerstört, ist die Basis dunkel. Flutlicht und Aggregat gibt es
  auch als Block zum selbst Bauen (Flutlicht: `IGI`/` I ` mit Eisen und Glowstone).
* **Tore** – alle als **Schiebetore**: Das Tor ist ein Maschendraht-Feld in einem Stahlrohrrahmen, zwei Blöcke hoch.
  Ein Rechtsklick auf das Tor oder den olivgrünen **Antrieb** im Torpfosten (oder ein Redstone-Impuls) lässt es
  **in einem Stück zur Seite fahren**: Beim Öffnen gleitet es in den Pfosten und verschwindet darin, beim Schließen
  fährt es wieder heraus, bis es am Pfosten gegenüber anliegt (ein 11 breites Tor braucht gut 4 Sekunden). Steht
  jemand oder ein Fahrzeug im Weg, hält es an und fährt weiter, sobald der Weg frei ist. Offen ist die ganze
  Durchfahrt frei, auch für Panzer.
  * **Haupttor** vorne an der Torwache (11 breit, steht offen; nachts zumachen hält Söldner draußen),
  * **hinteres Tor** zum Flugfeld (11 breit, geschlossen) – die Hauptstraße läuft durch bis zum Vorfeld,
  * **Tor zum Fahrzeugpark** am Ende der Querstraße (5 breit, steht offen).

  Das Flugfeld ist mit eigenem Zaun an das Lager angeschlossen und nur durchs hintere Tor zu erreichen; zur Straße hin
  hat es eine offene Durchfahrt.

  ![Schiebetor fährt zu](docs/img/fob_gate_closing.png) ![Schranke schwenkt herunter](docs/img/fob_arm_swinging.png)
  ![Munitionslager](docs/img/fob_ammo.png)
* **Neue Baublöcke** (auch einzeln craftbar): Maschendrahtzaun (mit und ohne Stacheldraht), HESCO-Barriere,
  **T-Wall** (Betonschutzwand wie an US-Basen, mit und ohne Fuß; dünn, steht quer zur Blickrichtung), Wellblech und
  olivgrünes Wellblech (mit Stufen und Treppen), Asphalt (mit Markierung), Sperrholz, Lagekarte, Lagetisch,
  **Maschendrahttor** (2 Eisen + 2 Maschendrahtzaun-Spalten → 2; Flügel, die zusammen aufschwingen),
  **Schiebetor-Antrieb** (`OKO`/`ZRZ`/`OEO`: olives Wellblech, Kolben, Maschendrahtzaun, Redstone, Eisen) und
  **Schiebetor-Gehäuse** (`OZO`/`O O`/`OEO`): Den Antrieb in den Torpfosten setzen, **aus der Durchfahrt heraus auf
  den Pfosten schauend** – das Tor fährt dann zu dir hin über die Öffnung bis zum nächsten festen Block (höchstens
  16). Jedes Gehäuse, das du auf den Antrieb stapelst, macht das Tor einen Block höher (bis 4). **Schranke** (2 roter
  Farbstoff + Endstab + Eisen): Der Schlagbaum zeigt nach rechts vom Setzenden und reicht bis kurz vor den nächsten
  Block oder bis auf einen Auflagepfosten (Mauer oder Zaun darunter); **Schleichen + Rechtsklick** ändert die Länge
  (3–9). **Fahrzeug-Terminal**, **Betonplatte**
  (2 Glatter Stein + 2 Kies → 4) und **Pflastersteine** (4 Steinziegel im Quadrat → 4).
* **Masterplan** ([Lageplan](docs/fob_masterplan.png)), angelehnt an echte US-Feldlager: Fahrzeughalle direkt am
  Tor (Fahrzeuge fahren raus, ohne durchs Lager zu müssen), Unterkunft mit Kantine abseits, Gefechtsstand in der
  Mitte, Munitionslager allein in der hinteren Ecke hinter HESCO-Wällen, Hubschrauberlandeplätze hinten neben der
  Sanitätsstation (MEDEVAC). Das **Flugfeld** liegt quer hinter der Basis: Hangars und Abstellflächen zur Bahn hin,
  davor Vorfeld und Rollweg, dahinter die **Start- und Landebahn von 175 × 15 Blöcken** (die längste Startstrecke
  im Mod sind etwa 26 Blöcke).
  Der Lageplan wird mit `cd tools && python3 draw_fob_plan.py` aus denselben Koordinaten gezeichnet wie die Basis.

## Außenposten
Kleine befestigte Posten **außerhalb der Basis**, die Diesel und Munition zur Basis schicken. ([Plan](docs/outpost_plan.png),
gezeichnet mit `cd tools && python3 draw_outpost_plan.py` aus denselben Koordinaten wie der Bau)

* **Bauen:** mit dem **Außenposten-Planer** (Rezept: `P M P` / `P B P` / `P C P` – Papier, Karte, Eisenblock, Kompass).
  Dort hinstellen, wo die Zufahrt hin soll, hineinschauen, **Rechtsklick**: Das Gelände wird vermessen, Grenzen und
  Zufahrt erscheinen als Partikel, der Chat nennt Höhe, Höhenunterschied, Wasseranteil und Kosten. **Nochmal Rechtsklick**
  an derselben Stelle: bezahlt wird aus dem Inventar (384 Bruchstein, 64 Eisen, 96 Bretter, 16 Glas, 8 Redstone, der
  Planer wird verbraucht), dann planieren Pioniere das Gelände (64 × 56 Blöcke mit sanftem Übergang ringsum) und der
  Posten entsteht – in etwa einer halben Minute. Schleichen + Rechtsklick verwirft die Vermessung.
* **Regeln:** Es braucht eine gegründete Basis. Ein Außenposten steht mindestens **300 Blöcke** von der Basis und
  **200** von anderen Außenposten, höchstens 4000 von der Basis; es gibt bis zu **4** (Einstellungen) und es wird
  einer nach dem anderen gebaut. Benannt wird er nach der Himmelsrichtung von der Basis aus: *Außenposten Nord*,
  *Außenposten Südost 2* …
* **Was drin ist:** HESCO-Wall mit Stacheldraht davor, Zufahrt mit Wachhäuschen, eine MG-Stellung, ein Wachturm mit MG,
  * **zwei Fahrzeughallen** (je 14 × 11 Blöcke innen, 5 hoch, ein Kampfpanzer passt hinein): stillstehende Fahrzeuge
    werden dort **repariert, betankt und aufmunitioniert**,
  * ein **Hubschrauberlandeplatz** mit Windsack und Treibstofffässern: dasselbe für Hubschrauber,
  * eine **Unterkunft** mit Etagenbetten, Spinden, Tisch, einer **Sanitätsecke** und der **Funkstelle**: Jeder
    Außenposten in Betrieb erlaubt **2 Soldaten mehr**. Wer verletzt in der Unterkunft ist (Spieler und Soldaten),
    wird geheilt – langsamer als in der Sanität der Basis (Regeneration I statt II),
  * ein **Nachschubhof** mit Dieselfässern und Munitionskisten unter einem Wellblechdach, Fahnenmast, Lampen.
* **Nachschub:** Alle **5 Minuten** schickt jeder Außenposten in Betrieb **150 l Diesel** und **60 Munition** zur Basis
  (so viel sie aufnehmen kann). Zum Vergleich: Die Ölpumpen der Raffinerie fördern 450 l in 5 Minuten, die
  Munitionsfabrik schafft bis zu 720. Vier Außenposten bringen also ungefähr so viel wie eine Raffinerie mehr. Wer in
  der Basis ist, bekommt die Meldung *„Nachschub von 2 Außenposten eingetroffen: +300 l Diesel, +120 Munition“*;
  der Lagetisch zeigt, wie viele Posten arbeiten und wann die nächste Fahrt kommt.
  Ist Diesel oder Munition in den Einstellungen ausgeschaltet, entfällt der Teil.
* **Verteidigung** (bewusst deutlich schwächer als die der Basis):
  * **zwei MG-Stellungen** – eine auf einem erhöhten HESCO-Podest neben der Zufahrt, eine oben auf dem Wachturm. Es
    sind dieselben fernbedienten .50-cal-Stationen wie in der Basis, aber mit **60 statt 100 Blöcken** Reichweite. Da es
    am Außenposten keinen Alarm gibt, schießen sie **immer** auf Söldner und ihre leichten Fahrzeuge in Reichweite und
    auf Monster, die dem Posten nahe kommen (bis 24 Blöcke vor dem Wall). Munition und Strom (Diesel) kommen aus den
    Vorräten der Basis. Man kann sich auch selbst dransetzen,
  * **zwei Wachen** – eigene Soldaten des Postens (am Wachhäuschen und hinten beim Turm). Sie zählen **nicht** zu
    deinen Soldaten, gehören aber zu deiner Seite und lassen sich nicht wegkommandieren,
  * **keine** Panzerabwehr, Flugabwehr oder Nahbereichsabwehr, kein Alarm, keine Tore,
  * eine zerstörte MG-Stellung steht nach **5 Minuten** wieder, für eine gefallene Wache kommt nach **3 Minuten** Ersatz
    aus der Unterkunft (Meldung an den Erbauer). Das passiert nur, solange der Posten geladen ist (jemand in der Nähe)
    und arbeitet; ist er verloren, schweigen die MGs. Abschaltbar in den Einstellungen („Verteidigung der Außenposten“).
* **Funkstelle:** Rechtsklick auf das **Funkgerät** öffnet ein eigenes Menü im Stil eines Feldfunkgeräts:
  * **Lage:** Wachen und MG-Stellungen (mit Ersatz-Countdown), Reichweite, Fortschritt der Aufklärung, Sanitätsecke,
  * **Nachschub zur Basis:** Countdown und Balken bis zur nächsten Fahrt, was je Fahrt geschickt wird, was bisher kam,
  * **Ausrichtung:** drei Karten zum Anklicken – was der Posten bei jeder Fahrt schickt:

    | Ausrichtung | Diesel je Fahrt | Munition je Fahrt |
    |---|---|---|
    | Ausgewogen (Standard) | 150 l | 60 |
    | Treibstoff | 250 l | 20 |
    | Munition | 50 l | 100 |

  * **Wiedereinstieg hier:** an = nach dem Tod steigst du in der Unterkunft dieses Postens wieder ein, statt am Bett
    oder Spawnpunkt (solange der Posten arbeitet; sonst normal, mit Meldung). Bleibt über den Tod hinaus gespeichert.
* **Aufklärung:** Jeder Außenposten klärt **250 Blöcke** rund um sich auf, die Basis **500 Blöcke** – siehe
  [Militärkarte](#militärkarte).
* **Verlust:** Wird das Funkgerät zerstört, ist der Außenposten **verloren** (Meldung an alle): kein Nachschub, keine
  Versorgung, keine Soldatenplätze. Ein neues Funkgerät (Rezept wie das Fahrzeug-Terminal, mit Blitzableiter statt
  Redstone) an derselben Stelle nimmt ihn wieder in Betrieb.
* Auf der **Militärkarte** steht jeder Außenposten mit Namen; ein Klick in der Liste oder ein Rechtsklick auf ihn
  setzt das Ziel und die Leiste oben führt dich hin.

  ![Außenposten von oben](docs/img/outpost_air.png) ![Kampfpanzer in der Halle](docs/img/outpost_hall.png)
  ![Hubschrauber auf dem Landeplatz](docs/img/outpost_pad.png) ![Zufahrt mit MG-Stellung und Wache](docs/img/outpost_gate.png)
  ![MG auf dem Wachturm](docs/img/outpost_tower.png) ![Wache am Wachturm](docs/img/outpost_guard.png)
  ![Sanitätsecke in der Unterkunft](docs/img/outpost_medic.png)
  ![Das Funk-Menü](docs/img/outpost_radio.png)

## Im Feld: Leitfaden, Dienstbuch, Verbündete, Kommandeure, Wetter
* **Einsteiger-Leitfaden:** Oben links stehen **zehn kurze Ziele** nacheinander – Waffenbautisch, erste Waffe, ein
  Söldner, Basis gründen, Soldat anwerben, ein Gebäude, Militärkarte, ein Fahrzeug, ein Auftrag, ein Außenposten. Jedes
  bringt eine kleine **Belohnung** (Eisen, Munition, Verbände, Smaragde, Baumaterial, ein Fernglas …) per Funkspruch.
  Ausblenden im Dienstbuch, abschalten in den Einstellungen (`guide`). Wer alle zehn hat, bekommt die Spange
  *Grundausbildung*.
* **Dienstbuch** (Taste **U**): links die Statistik – Söldner, Monster, Kopftreffer, weitester Treffer, Aufträge,
  geräumte Lager, eroberte Stützpunkte, verteidigte Dörfer, abgewehrte Angriffe, Kommandeure, aufgeklärte Punkte und die
  Strecke zu Fuß, gefahren und geflogen. Rechts **15 Auszeichnungen** als Ordensspangen (Maus darüber: wofür, wie weit
  du bist): *Erster Einsatz*, *Einsatzveteran* (10 Aufträge), *Konvoi-Spange*, *Lagerbrecher* (5 Lager), *Stürmer*,
  *Dorfschützer*, *Verteidigungsabzeichen*, *Jäger* (ein Kommandeur), *Späher*, *Scharfschützenschnur* (25 Kopftreffer),
  *Weitschuss* (300 Blöcke), *Söldnerjäger* (100), *Kraftfahrer-* (10 km) und *Flugzeugführerabzeichen* (20 km). Jede
  neue kommt mit Funkspruch und Ton. Das Dienstbuch bleibt über den Tod hinaus erhalten.
* **Verbündete Dörfer:** Wird ein Überfall auf ein Dorf abgewehrt (Überfall oder Auftrag), steht es zu euch:
  * **Miliz:** drei Mann mit Gewehr bewachen das Dorf (deine Seite, nicht in deinem Trupp); Verluste werden nach
    **zwei Tagen** einzeln ersetzt,
  * **Preise:** Die Dorfbewohner – auch der Büchsenmacher – handeln mit euch günstiger,
  * **Meldungen:** Söldner im Umkreis von 96 Blöcken meldet das Dorf per Funk (Anzahl, Entfernung, Richtung),
  * **Wissen:** Was das Dorf über die Gegend weiß (300 Blöcke), kommt auf die Karte; das Dorf selbst steht dort als
    grünes Haus.
* **Kommandeure (lohnende Ziele):** Alle paar Tage (`commanderDays`, Standard 4, mit der Schwierigkeit 6 / 4 / 3) zieht
  ein **Söldner-Kommandeur** mit **vier Leibwächtern** (MG-Schütze, Scharfschütze, zwei Schützen) drei Tage lang durchs
  Land, 500–1200 Blöcke von der Basis, von Ort zu Ort – auch zu bekannten Lagern. Ein Funkspruch kündigt ihn an. Die
  **Karte** zeigt nur einen **roten Kreis** (150 Blöcke), alle fünf Minuten neu; wer auf 64 Blöcke heran ist, sieht ihn
  genau. Er hält dreimal so viel aus wie ein Offizier. Fällt er: **24 Smaragde, ein Bauplan, Granaten** – und seine
  **Unterlagen** decken die Feindstellungen im Umkreis von **900 Blöcken** auf. Ist niemand in der Nähe, zieht er nur
  als Punkt auf der Karte weiter; nach drei Tagen verschwindet er.
* **Wetter:** An manchen Morgen liegt **Nebel** (vom Morgengrauen bis kurz nach Sonnenaufgang, nicht bei Regen und nicht
  über trockenem Land). **Regen über Wüste und Tafelbergen ist ein Sandsturm:** sandfarbener Dunst mit 20 Blöcken Sicht,
  wehender Staub, Wind. **Drohnen** im Sandsturm werden vom Wind abgetrieben und nehmen jede Sekunde Schaden.
* **Nacht:** Söldnerlager zünden **Lagerfeuer** an (es bleibt stehen), die Wachen gehen **weitere Runden** um ihr Lager
  (bis 34 Blöcke statt 22) und tragen **Taschenlampen** – ein heller Lichtkegel, wohin sie schauen. Man sieht sie von
  weitem kommen.
* Abschaltbar: `villageAllies`, `commanders`, `guide`, `weather` (Sandsturm und Nacht im Spiel) und clientseitig
  `atmosphere` (Nebel, Sandsturm-Optik, Taschenlampen).

  ![Leitfaden und verbündetes Dorf mit Miliz](docs/img/depth_ally.png) ![Das Dienstbuch](docs/img/depth_record.png)
  ![Ein Kommandeur mit Leibwache](docs/img/depth_commander.png) ![Karte: verbündetes Dorf, Kommandeur-Kreis, Aufklärungspunkt](docs/img/depth_map.png)
  ![Söldnerlager bei Nacht](docs/img/depth_night.png) ![Morgennebel](docs/img/depth_fog.png)
  ![Sandsturm](docs/img/depth_sandstorm.png)

## Unterwegs und in der Basis: Waffenlager, Ereignisse, Tauchen, Basisleben, Spuren
* **Versteckte Waffenlager:** Ein Söldner, den ein Spieler ausschaltet, hat ab und zu (8 %) einen **zerknitterten
  Zettel** dabei. Rechtsklick liest ihn: *„Kiste vergraben unter dem Steinhaufen, ca. 250 m nordöstlich von hier,
  Savanne“* – dazu die Stelle, an der er gefunden wurde. Gelesen, steht ein **Suchgebiet** (40 Blöcke) auf der Karte.
  Wer hinkommt, findet einen Steinhaufen neben grober Erde; darunter liegt eine Kiste mit einer **seltenen Waffe**
  (Gewehr, Scharfschützen- oder Maschinengewehr, voll, mit Munition), einem Aufsatz, Smaragden, oft einem Bauplan und
  Granaten. Den Zettel kann man weitergeben.
* **Ereignisse unterwegs** (im Schnitt alle 25 Spielminuten, `worldEventMinutes`, nie in der Basis): Der Funk meldet,
  150–300 Blöcke vom Spieler entfernt, eines von dreien – gelbe Marke mit Ausrufezeichen auf der Karte:
  * **Flugzeugabsturz:** Wrack aus Rumpf, Flügel und Leitwerk, ein brennender Motor mit hoher **Rauchsäule**, eine
    Kiste mit rotem Rauch (seltene Waffe, Verbände, Smaragde, Fallschirm). Oft sind schon Plünderer unterwegs.
  * **Verlassener Jeep:** zur Hälfte getankt, etwas mitgenommen – wer einsteigt, hat ihn.
  * **Notsignal:** Ein abgeschnittener Soldat liegt in Deckung, drei Söldner suchen ihn. Wer zu ihm kommt (und die
    Söldner in 16 Blöcken ausgeschaltet hat), **gewinnt ihn für seinen Trupp**.
  Wer einen Tag lang nicht hingeht, verpasst es. Jedes erledigte Ereignis zählt im Dienstbuch.
* **Tauchen:** **Tauchmaske** (klare Sicht unter Wasser), **Sauerstoffflasche** (auf dem Rücken: sechs Minuten Luft,
  Anzeige als Balken, füllt sich an der Oberfläche in etwa einer Minute wieder) und **Schwimmflossen** (viel schneller
  im Wasser, an Land langsamer).
  * **Wracks:** Wer auf dem Meer unterwegs ist, findet mit etwas Glück ein Wrack auf dem Grund – einen **abgestürzten
    Hubschrauber**, ein **Patrouillenboot** oder **versunkene Container** – mit einer Kiste voller Beute (Waffen, Gold,
    Smaragde, manchmal eine Sauerstoffflasche). Nie zwei im Umkreis von 400 Blöcken; gefunden, steht es als Anker auf
    der Karte.
* **Leben in der Basis:** Soldaten, die du in der Basis stehen lässt (nicht auf Wache, nicht verwundet), haben einen
  **Tagesablauf**:

  | Uhrzeit | Was |
  |---|---|
  | 6:00 | Wecken |
  | 6:20–7:10 | Antreten in drei Reihen am Flaggenmast der Unterkunft |
  | Vormittag, Nachmittag | Dienst nach Einteilung: an den Bahnen des **Schießstands** (Übungsschüsse auf die Scheiben, ohne Munition), an den **Werkbänken des Fahrzeugparks** oder im **Aufenthaltsraum** – täglich wechselnd |
  | 11:30–13:00 | Mittagessen im Aufenthaltsraum (sie setzen sich an die Tische) |
  | 17:00–22:00 | Dienstschluss: Aufenthaltsraum |
  | ab 22:00 | Nachtruhe in den Stockbetten |

  Um **6 und 18 Uhr ist Wachwechsel**: Für jeden Wachposten übernimmt ein freier Soldat desselben Kommandeurs, die
  alte Wache hat frei. Wer sitzt oder schläft, heilt langsam. Die Stahltüren der Unterkunft öffnen sich, solange
  Soldaten hinein- oder hinausgehen. Ein **Alarm** oder ein Gefecht beendet alles sofort. Wo kein Bett, Platz oder
  Werkbank frei ist, wartet der Soldat an seinem Platz.
* **Lautsprecher:** Steht die Stromversorgung, kommt an **jeden zweiten Lichtmast** ein Lautsprecher (unter die
  Lampe). **Durchsagen** – Wecken, Antreten, Dienstbeginn, Mittagessen, Dienstschluss, Zapfenstreich, Wachwechsel –
  kommen mit einem **Gong** vom nächsten Lautsprecher und als Zeile im Chat für alle in der Basis. Dazwischen spielen die
  Lautsprecher **Musik** (drei Stücke: ein Marsch, ein Rockstück, ein Abendlied mit Gitarre und Mundharmonika;
  Lautstärke über den Regler „Musikblöcke“). Rechtsklick schaltet einen Lautsprecher an und aus; man kann auch eigene
  bauen.
* **Spuren:** **Fußabdrücke** von Spielern, Soldaten und Söldnern in Sand, Schnee und Schlamm, **Reifen- und
  Kettenspuren** von Fahrzeugen auf weichem Boden und Erde; sie verblassen nach ein bis zwei Minuten. Bei **Schüssen**
  laufen Tiere in der Nähe davon, und aus den Baumkronen ringsum **fliegen Vögel auf** (mit Flügelschlagen).
* Abschaltbar: `caches`, `worldEvents` / `worldEventMinutes`, `wrecks`, `baseLife`, `baseRadio`, `wildlife` und
  clientseitig `tracks`.

  ![Antreten am Flaggenmast](docs/img/field_muster.png) ![Mittagessen im Aufenthaltsraum](docs/img/field_meal.png)
  ![Übungsschießen](docs/img/field_range.png) ![Lautsprecher mit Durchsage](docs/img/field_speaker.png)
  ![Flugzeugabsturz](docs/img/field_crash.png) ![Waffenlager mit Zettel](docs/img/field_cache.png)
  ![Spuren im Sand](docs/img/field_tracks.png) ![Vögel fliegen auf](docs/img/field_birds.png)
  ![Wrack unter Wasser](docs/img/field_wreck.png) ![Karte: Suchgebiet, Ereignis, Wrack](docs/img/field_map.png)

## Nationen (Großmächte)
Neben den Söldnern gibt es drei **Großmächte** – die **Westallianz**, den **Ostblock** und die **Volksrepublik**. Keine ist
von vornherein „die Bösen“: Jede kann Freund oder Feind werden, und sie streiten auch untereinander.

* **Eine große Basis pro Nation:** etwa `nationDistance` (Standard 1500) Blöcke vom Weltspawn, jede in einer anderen
  Richtung, auf dem flachsten trockenen Gelände in der Nähe, das Tor zum Spawn hin. Gebaut wird **nach demselben Plan wie
  deine eigene Basis** (Kern und Fahrzeugpark), nur in den Farben der Nation:
  * Westallianz: helle Betonbauten, sandfarbene Hesco-Wälle
  * Ostblock: Plattenbauten aus Stein mit grünen Bändern, Eisengitter
  * Volksrepublik: weißer Beton mit roten Akzenten
  Funktionsblöcke deiner Basis (Lagetisch, Terminals, Zapfsäulen, Tore, Sirenen …) sind dort nur Attrappen.
* **Sie wachsen:** Alle `nationGrowthDays` (Standard 2) Tage kommt eine Stufe dazu, acht gibt es:
  1. Zaun und Hauptquartier
  2. Kaserne
  3. Fahrzeughalle und MG-Stellungen
  4. Hubschrauberlandeplätze und Lazarett
  5. Depot, Munitionslager und Strom
  6. Mauern und Panzerabwehr
  7. zweite Kaserne und große Fahrzeughalle
  8. Fahrzeugpark, Luftabwehr und Flankenschutz
  Gebaut wird nach der Uhr, auch wenn niemand hinsieht. Die Blöcke entstehen aber erst, wenn ein Spieler auf etwa 300 Blöcke
  herankommt. Dann wird das Gelände eingeebnet und alles bisher Gebaute in ein, zwei Minuten aufgeholt. Ferne Basen kosten
  also nichts.
* **Besatzung:** Mit jeder Stufe kommen Soldaten dazu (4 bis 18). Sie tragen eigene **Uniformen** und eigene **Waffen**:
  * Westallianz: Multicam, M4, SCAR, G36, M249, M110
  * Ostblock: grünes Digitalmuster, AK-74, AK-47, PKM, SVD
  * Volksrepublik: blaugrünes Digitalmuster, AUG, RPK, P90
  Sie bleiben bei ihrer Basis. Söldner bekämpfen sie überall, Soldaten verfeindeter Nationen ebenso. **Dich und deine
  Soldaten** greifen sie **nur im Krieg** an – oder wenn du zuerst schießt.
* **Beziehung:** Jede Nation steht zwischen −100 und 100 zu euch Spielern: bis −50 **Krieg**, ab 50 **Bündnis**,
  dazwischen **neutral**. Im Krieg zählen ihre Soldaten als Feinde für deine Soldaten, Basisgeschütze und Claymores
  und für die Karte. Wer einen Soldaten tötet, mit dessen Nation er nicht im Krieg ist, verärgert sie stark (−20). Ihre
  Feinde freut das (+3). Mit der Zeit kühlen die Gefühle ab. Ist eine Nation mit deinem Verbündeten im Krieg, mag sie
  dich jeden Tag ein wenig weniger.
* **Diplomatie am Funktisch:** Rechtsklick öffnet die Verbindung zu allen drei Mächten. Zu sehen sind Flagge, Beziehung
  (Balken), Lage und Ausbaustufe der Basis und mit wem die Nation im Krieg ist. Möglich sind:
  * **Geschenk** (16 Smaragde, +12)
  * **Bündnis** anbieten (32 Smaragde, ab 30)
  * **Frieden** anbieten (40 Smaragde, nicht wenn sie dich zu sehr hassen)
  * Bündnis **kündigen**
  * **Krieg erklären** (wird zweimal gefragt)
* **Kriege untereinander:** Alle paar Tage brechen Kriege zwischen den Mächten aus oder enden. Der Funk meldet es.
* **Karte:** Eine Basis erscheint auf der Militärkarte, sobald du sie gesichtet hast. Die Basis eines Verbündeten
  zeigt die Karte von Anfang an.
* **Eigene Fahrzeuge:** Jede Macht hat einen Geländewagen, einen leichten und einen schweren Panzer, einen leichten und
  einen schweren Hubschrauber:
  * Ostblock (Dreifarb-Tarnung): Panzerwagen **Tigr**, Schützenpanzer **BMP-3** (100-mm-Kanone und 30-mm-Maschinenkanone
    nebeneinander), Kampfpanzer **T-90** (runder Turm mit Reaktivpanzer-Stirn, Blender, Fässer und Baumstamm am Heck),
    leichter Hubschrauber mit geschlossener Kabine, Kampfhubschrauber **Mi-24** (zwei Kanzeln, Fünfblattrotor)
  * Volksrepublik (Digitaltarnung): Geländewagen **Mengshi**, leichter Panzer **ZTD**, Kampfpanzer **Typ 99**
    (pfeilförmiger Turm, Laserblender), leichter Hubschrauber **Z-11**, Kampfhubschrauber **Z-10**
  * Westallianz: dieselben Modelle wie du (Jeep, Schützenpanzer, Kampfpanzer, AH-6, Kampfhubschrauber), alle in
    Wüstentarnung (die beiden Hubschrauber als eigene, sandfarbene Ausführung)
  Die Fahrzeuge der beiden fahren und kämpfen wie die Modelle, auf denen sie aufbauen, haben aber keine Umbausätze und
  lassen sich nicht bauen oder umlackieren.
* **Fahrzeuge in der Basis:** Ab der Fahrzeughalle stellt eine Basis ihre Fahrzeuge auf, jedes mit Besatzung (Fahrer und
  Schütze): Stufe 3 ein Geländewagen, der um die Basis **Streife** fährt, Stufe 4 der leichte Hubschrauber, Stufe 5 der
  leichte Panzer, Stufe 6 der schwere Panzer, Stufe 7 der schwere Hubschrauber, Stufe 8 noch je ein Geländewagen, leichter
  und schwerer Panzer. Panzer warten auf ihren Plätzen und rücken aus, wenn Feinde nahe kommen. Hubschrauber steigen ab und
  zu zu einem **Rundflug** um die Basis auf. Ein verlorenes Fahrzeug wird nach etwa fünf Minuten ersetzt.
* **Fremde Fahrzeuge:** Ein besetztes Fahrzeug einer Macht nimmt keinen Fremden auf. Ein leeres kannst du übernehmen – im
  Krieg ist es Beute, im Frieden **Diebstahl** (−15). Feindlich (für deine Soldaten und Geschütze) sind ihre Fahrzeuge nur
  im Krieg; auftanken, reparieren oder versorgen lassen sie sich bei dir nicht.
* **Angriffe im Krieg** (gemütlich gehalten): Eine Macht im Krieg mit euch schickt höchstens alle `nationAttackDays`
  (Standard 3) Tage einen **kleinen Trupp** – `nationAttackSize` (Standard 4) Soldaten, manchmal mit Geländewagen.
  Der erste kommt frühestens einen Tag nach Kriegsbeginn. Ziel ist deine Basis, wenn jemand dort ist, sonst ein Spieler
  unter freiem Himmel (nie im Kreativmodus). Der Funk sagt vorher, aus welcher Richtung er anrückt. Die Männer haben
  **keine Granaten** und zerstören **keine Blöcke** (auch kein Glas). Wer nach ein paar Minuten noch übrig ist, zieht ab.
  Abschaltbar mit `nationAttacks`.
* **Gefechte der Mächte untereinander:** Bist du in der Nähe (etwa 260 Blöcke) der Basis einer Macht im Krieg, greift
  ihr Feind sie alle paar Minuten mit einem Trupp an – von der Seite seiner eigenen Basis her. Die Besatzung wehrt sich,
  der Funk meldet Angriff und Ausgang. Von weiter weg (bis etwa 700 Blöcke) **hört** man das Gefecht: Schüsse und
  Einschläge aus der Richtung der Basis. Jeden Tag kommt ein **Frontbericht** – wer Boden verliert, baut seine Basis einen
  halben Tag langsamer aus (die größere Basis hat die besseren Karten). Ab Ausbaustufe 6 rollt beim Angreifer ein
  **Panzer** mit (leicht oder schwer), ab Stufe 7 manchmal auch ein **Kampfhubschrauber**, der über dem Ziel kreist.
  Abschaltbar mit `nationBattles`.
* **Geschütze der Basen:** Eine Nationenbasis besetzt ihre Geschützstände wie deine Basis, aber **schwächer**:
  * nur die Hälfte der Maschinengewehre (4 statt 8), **eine** Flugabwehr- und **eine** Panzerabwehrstellung, keine C-RAM
  * kürzere Reichweite (etwa zwei Drittel), sie suchen sich langsamer ein Ziel und feuern in Feuerstößen mit Pausen
  * Sie schießen auf Söldner, auf Feinde der Nation und im Krieg auf dich, deine Soldaten und deine besetzten Fahrzeuge
    (ein leer abgestellter Jeep bleibt verschont). Mit dem Hubschrauber einfach aufs Hauptquartier zu fliegen, kostet
    jetzt also etwas.
  * Ein zerstörtes Geschütz kommt nach etwa fünf Minuten wieder. Fällt die Basis, schweigen sie.
* **Aufklärung:** Markiere mit dem **Fernglas** oder der Kamera einer **Drohne** einen Punkt in einer Nationenbasis. Der
  Funk meldet ihre Stärke: Ausbaustufe, etwa wie viele Soldaten, Fahrzeuge (davon Panzer und Hubschrauber) und
  Geschütze. Auf der Militärkarte steht das beim Zeichen der Basis, mit dem Alter der Meldung. Ein neuer Blick bringt es
  auf den neuesten Stand.
* **Hilfe von Verbündeten:** Schickt eine Macht einen Trupp gegen dich, kommt von jedem Verbündeten nach etwa einer halben
  Minute ein eigener Trupp (drei Mann) zur Hilfe – aus Richtung seiner Basis, angekündigt über Funk. Er kämpft gegen die
  Angreifer, auch wenn die beiden Mächte untereinander nicht im Krieg sind. Abschaltbar mit `nationAllyHelp`.
* **Endgegner – das Hauptquartier einnehmen:** Bist du im Krieg mit einer Macht und betrittst ihre Basis, erscheint oben
  ein Balken wie bei einem Bossgegner: das **Hauptquartier** der Nation.
  * Im Hauptquartier steht der **Kommandoposten** (der Funktisch in der Mitte). Stell dich daneben (bis 6 Blöcke). Ist
    kein Soldat der Nation in der Nähe (14 Blöcke), leert sich der Balken in einer halben Minute. Ist einer da, steht er
    still („umkämpft“). Gehst du weg, füllt er sich langsam wieder.
  * Ist der Balken leer, **kapituliert** die Nation: Die Besatzung streckt die Waffen, die Fahrzeuge bleiben stehen und
    gehören niemandem mehr (Beute), am Kommandoposten steht eine **Truhe mit dem Tribut** (4 Smaragdblöcke, 24 Smaragde,
    drei Waffen der Nation, Munitionskisten, Helm und Plattenträger).
  * Die Nation bittet um **Frieden** (Beziehung neutral) und schickt keine Trupps mehr. Die Basis bleibt
    `nationRecoveryDays` (Standard 3) Tage leer, dann zieht die Nation wieder ein, und Besatzung und Fahrzeuge kommen
    nach und nach zurück. Gewachsen wird erst danach weiter.
  * Dafür gibt es den Fortschritt **Kapitulation**.
* **Aufträge von Verbündeten:** Am Funktisch hat jeder Verbündete einen Knopf **Auftrag**. Er übernimmt einen der
  heutigen Einsätze vom Lagetisch – einen Söldnertrupp ausheben, einen Konvoi begleiten oder ein Dorf verteidigen – im
  Namen der Nation. Ein solcher Auftrag zahlt die Hälfte mehr. Erledigt bringt er **+10 Beziehung**, verpatzt kostet er 4.
  Am Lagetisch steht dabei, für wen er ist. Du brauchst dafür eine eigene Basis.
* **Handel mit Verbündeten:** Am Funktisch hat jeder Verbündete einen Knopf **Handel**. Sein Quartiermeister verkauft:
  * die fünf eigenen Fahrzeuge der Nation, gegen Smaragdblöcke (Geländewagen 3, leichter Hubschrauber 5, leichter Panzer
    6, Kampfpanzer und Kampfhubschrauber je 9)
  * je ein Sturmgewehr, Maschinengewehr und Scharfschützengewehr der Nation, Helm, Plattenträger und Munitionskisten,
    gegen Smaragde
  Die Preise gelten bei Beziehung 50, je besser ihr steht, desto billiger (bei 100 ein Viertel weniger). Ein gekauftes
  Fahrzeug gehört dir wie jedes andere.
* Abschaltbar: `nations`; Entfernung `nationDistance`, Tempo `nationGrowthDays`, dazu `nationAttacks`,
  `nationAttackDays`, `nationAttackSize`, `nationAllyHelp`, `nationRecoveryDays`, `nationBattles`.

  ![Basis der Westallianz](docs/img/nation_west.png) ![Basis des Ostblocks](docs/img/nation_east.png)
  ![Basis der Volksrepublik](docs/img/nation_peoples.png) ![Tor der Westallianz](docs/img/nation_west_gate.png)
  ![Tor des Ostblocks](docs/img/nation_east_gate.png) ![Tor der Volksrepublik](docs/img/nation_peoples_gate.png)
  ![Diplomatie am Funktisch](docs/img/diplomacy.png) ![Basis auf der Karte](docs/img/nation_map.png)
  ![Fahrzeuge des Ostblocks](docs/img/nation_vehicles_east.png) ![Hubschrauber des Ostblocks](docs/img/nation_helis_east.png)
  ![Fahrzeuge der Volksrepublik](docs/img/nation_vehicles_peoples.png) ![Hubschrauber der Volksrepublik](docs/img/nation_helis_peoples.png)
  ![Fahrzeuge der Westallianz](docs/img/nation_vehicles_west.png) ![Fahrzeughalle des Ostblocks](docs/img/nation_motor_pool.png)
  ![Landeplätze des Ostblocks](docs/img/nation_helipads.png) ![Die Westallianz greift den Ostblock an](docs/img/nation_battle.png)
  ![Handel mit einem Verbündeten](docs/img/nation_trade.png) ![Ein Trupp im Anmarsch](docs/img/nation_attack.png)
  ![Verstärkung vom Verbündeten](docs/img/nation_relief.png) ![Das Hauptquartier wird eingenommen](docs/img/nation_siege.png)
  ![Kapitulation](docs/img/nation_defeated.png) ![Hubschrauber der Westallianz](docs/img/nation_helis_west.png)
  ![Aufklärung einer Basis](docs/img/nation_recon.png)

## Verlassene Anlagen, Waffenhändler, Einrichtung
* **Verlassene Militäranlagen** sind selten über die Welt verteilt (etwa eine pro 1000 × 1000 Blöcke, nie neben einem
  Dorf) – drei Arten, alle verfallen: rissiger und bemooster Beton, eingestürzte Decken, Ranken, Spinnweben, Schutt,
  verrostetes Metall. Oben streifen **Plünderer** (Söldner) herum, unten nisten Spinnen.
  * **Radarstation** (Wiese, Ebene, Hügel, Taiga, Savanne, Schnee): zerfetzte weiße Radarkuppel mit Antenne,
    Gittermast mit schiefer Schüssel, zweistöckiges Betriebsgebäude (Leitstand, Büro des Kommandanten), Zaun mit
    Lücken, ausgebranntes Fahrzeug. Darunter: Gang, Generatorraum, Archiv, ein überfluteter Raum – und der Tresor.
  * **Raketenstellung** (Wüste, Tafelberge, Savanne, Ebene, Schnee): aufgerissener Silodeckel über einem 26 Blöcke
    tiefen Schacht mit Laufstegen und der alten Rakete darin, eine umgestürzte, zerbrochene Rakete, Startgerüst,
    Brandspuren, Sprengschutzmauern, Bunkerkopf. Unten: Tunnel mit Gleis, Leitstand mit Startknopf, Generatorraum,
    Tresor.
  * **U-Boot-Bunker** (Küste): riesige Betonhalle mit zwei Becken – in einem ein verrostetes U-Boot (begehbar, mit
    Kiste), im anderen ein gesunkenes Boot –, Laufkran, Torpedos, Galerien mit Büro und Lager, rostige Seetore, ein
    Loch im Dach. Unter dem Landteil: Gang, Tresor, gefluteter Lagerraum.
* **Unten ist es dunkel.** Die Deckenlampen sind tot, bis man das **Notstromaggregat** startet (Rechtsklick) – dann
  gehen alle Lampen der Anlage an (48 Blöcke).
* **Schlüsselkarte und Tresor:** In einem Büro liegt die **Schlüsselkarte**. Sie öffnet die **Tresortür** (3 × 3
  Stahl, unzerstörbar; Rechtsklick mit der Karte, die Karte ist danach weg). Im Tresor: drei Kisten mit **seltenen
  Waffen** (AWM, Barrett, M110, G28, SCAR-H, M249, PKM …), Bauplänen, Gold, Diamanten, Smaragden, Nachtsicht,
  Ghillie, C4 – und **Geheimakten**. Eine Akte deckt beim Lesen alle Feindstellungen und Anlagen im Umkreis von
  **1000 Blöcken** auf der Karte auf.
* Auf der **Karte** erscheint eine Anlage als grauer Turm, sobald man in der Nähe war; ist ihr Tresor offen, mit
  grünem Haken. Erkundete Anlagen zählen im Dienstbuch.
* **Fahrender Waffenhändler:** Alle paar Tage (`dealerDays`, Standard 4) fährt ein Händler im Anzug mit seinem
  Laster vor das **Haupttor** der Basis – Durchsage über die Lautsprecher, Funkspruch an alle draußen. Er bleibt einen
  Tag und verkauft gegen Smaragde, was man **nicht bauen** kann: fertige seltene Waffen (Scharfschützengewehre,
  MGs, Sturmgewehre), Zielfernrohr, Schalldämpfer, ACOG, Motoren, Panzerplatten, Rotorblätter, Strahltriebwerke,
  Baupläne, C4, Nachtsicht, Ghillie, Sauerstoffflaschen, Lenkflugkörper, Schlüsselkarten und Geheimakten – und
  manchmal ein **ganzes Fahrzeug** (Little Bird, Fennek, Wiesel, MRAP, Patrouillenboot) gegen Smaragdblöcke. Jeder
  Besuch bringt **andere Ware** (6–8 Angebote). Er ist unverwundbar; sein Laster hat keinen Sprit.
* **Einrichtung für die Basis** (alle herstellbar): **Tarnnetz-Dach** (über Pfosten gespannt), **Funkantenne**,
  **Feldbett**, **Klappstuhl** (Rechtsklick: hinsetzen), **Kartentisch** (Rechtsklick öffnet die Militärkarte – auch
  ohne Karte in der Tasche), **Funktisch** (Funkgeräusche), **Spind** und **Munitionskisten** (je 27 Plätze),
  **Hinweisschilder** (Rechtsklick wechselt: Munition, Treibstoff, Erste Hilfe, Gefahr, Rauchen verboten,
  Hubschrauberlandeplatz, Sammelplatz, Parkplatz) und **Ölfässer** (oliv, rot, blau). Dazu Deckenlampe und
  Notstromaggregat aus den Anlagen.
* Abschaltbar: `dealer` / `dealerDays`.

  ![Radarstation](docs/img/ruin_radar.png) ![Gittermast und Kuppel](docs/img/ruin_radar_tower.png)
  ![Notstromaggregat](docs/img/ruin_generator.png) ![Tresortür](docs/img/ruin_vault.png)
  ![Offener Tresor](docs/img/ruin_vault_open.png) ![Raketenstellung](docs/img/ruin_missile.png)
  ![Im Raketenschacht](docs/img/ruin_silo.png) ![U-Boot-Bunker innen](docs/img/ruin_sub_pen.png)
  ![U-Boot-Bunker an der Küste](docs/img/ruin_sub_pen_out.png)
  ![Waffenhändler am Tor](docs/img/dealer.png) ![Angebot des Händlers](docs/img/dealer_trade.png)
  ![Gefechtszelt](docs/img/base_deco.png)

## Militärstrukturen
Sie entstehen in offenen Biomen (Ebenen, Savanne, Wüste, Schneeebenen, Wiesen, Taiga …) und
halten Abstand zu Dörfern.

* **Neue Söldnerlager:** Sobald du eine Basis hast, breiten sich die Söldner langsam aus: Alle paar Spieltage
  (im Schnitt **3**, Einstellung „Tage zwischen neuen Lagern“) errichten sie ein **neues Lager** 450–1100 Blöcke von
  der Basis entfernt – nicht auf dem Wasser, mindestens 300 Blöcke von deinen Außenposten und 250 von anderen
  bekannten Stellungen. Die **Funkaufklärung** meldet es sofort (*„Söldner errichten ein neues Lager – etwa 700 m
  nordöstlich der Basis“*) und trägt es auf der Karte ein. Gebaut wird es, sobald sein Gelände geladen ist und
  niemand näher als 64 Blöcke steht (auf zu unebenem oder nassem Boden rückt es ein Stück weiter). Es ist ein
  richtiges Söldnerlager mit 4–6 Söldnern, wird auf der Karte wie jedes andere entdeckt und als geräumt markiert.
  Von dort **greifen sie nicht an** – sie halten nur ihr Gebiet. Es stehen höchstens **4** neue Lager, die noch
  nicht geräumt sind. Abschaltbar („Neue Söldnerlager“).

  ![Ein neues Söldnerlager](docs/img/newcamp.png)

* **Söldnerlager:** Zelte mit Feldbetten, Waffenwerkbank, Lagerfeuer, Wachturm und Sandsackring,
  4 Söldner, solange das Lager steht kommen Verstärkungen nach (wie beim Plünderer-Außenposten).
* **Passend zur Landschaft:** Lager und Stützpunkte sehen je nach Biom anders aus – in **Wüste und Tafelland**
  sandfarben (Sandstein, Birkenholz, helle Zeltplanen, Sandboden), im **Schnee** weiß getarnt (weiße Zelte,
  Schneeboden, dunkles Holz), sonst grün und erdfarben.
* **Checkpoint:** Straßensperre mit Schranke, Wachhaus und Sandsack-Stellungen, 4 Söldner.
* **Bunker:** getarnter Betonbunker mit Schießscharten und Panzertür (Knopf drücken). Darunter eine
  Waffenkammer mit Werkbank, Kisten und Munitionsfässern sowie ein Mannschaftsraum mit
  Etagenbetten, 4 Söldner. Die reichste Beute.
* **Söldnerstützpunkt** (selten, offene Ebenen, Savanne, Wüste, Tundra): ein ummauertes Gelände mit Sandsackwall,
  Stacheldraht, Tor mit Schranke und Wachhaus, zwei Wachtürmen mit Scharfschützen, Gefechtsstand mit Dachstellung
  und Funkmast, Zelten, Munitions- und Treibstofflager. Es gibt ihn in **drei Bauformen** (je ein Drittel):
  * **Standard** mit zwei Mannschaftszelten,
  * **mit Hubschrauberlandeplatz** (H, Windsack, Fässer) statt der Zelte – ab Stufe 2 steht dort ein **Little Bird**
    mit Pilot und Schütze, der beim Aufwachen sofort startet und über dem Lager kreist,
  * **mit Fahrzeugunterstand** unter einem Tarndach statt des Munitionslagers – ab Stufe 2 steht darin ein
    **Fennek**, auf Stufe 3 ein **Wiesel**.

  ![Stützpunkt mit Landeplatz](docs/img/base_heli.png) ![Wüstenstützpunkt mit Unterstand](docs/img/base_desert.png)
  ![Stützpunkt im Schnee](docs/img/base_snow.png) ![Little Bird startet](docs/img/base_heli_up.png) Die Besatzung bedient selbst **zwei schwere MGs, einen
  Mörser** (er schießt sich mit jeder Granate näher ein, aber nie in die eigenen Leute) und den Turm geparkter
  Fahrzeuge.
  * **Stärke nach Entfernung vom Weltspawn:** Stufe 1 (unter 800 Blöcken) mit Jeep, Stufe 2 (bis 2000) mit
    zusätzlichem **MRAP oder Fennek** und mehr Söldnern, Stufe 3 (weiter draußen) dazu ein **Wiesel** und
    Scharfschützen. Die Söldner haben **nur leichte Fahrzeuge** – keine Kampfpanzer, keine Kampfhubschrauber, keine
    Jets. Eine
    Leiste oben zeigt die verbleibenden Verteidiger.
  * Gerät der Kampf gegen sie, funkt der Gefechtsstand **Verstärkung** herbei, die am Tor eintrifft (so viele Wellen
    wie die Stufe).
  * Fällt der letzte Verteidiger, ist der Stützpunkt **eingenommen**: Beute am Funkgerät (je Stufe mehr), Erfahrung,
    der Fortschritt *Stützpunkt eingenommen* – und die Fahrzeuge gehören dir. Das Funkgerät lässt sich erst danach
    abbauen; Rechtsklick zeigt die Lage.
  * **Jeep-Patrouille:** Sobald der Stützpunkt aufwacht, fährt ein Jeep mit Fahrer und MG-Schütze seine Runde um das
    Lager. Sieht die Besatzung jemanden, fährt sie bis auf MG-Reichweite heran, hält und schießt.
  * **Fahrzeuge rücken aus:** Söldner, die sich in Jeep, MRAP, Fennek oder Wiesel setzen, fahren
    damit dem Gegner entgegen, wenn er sich hinter Deckung hält, und nach dem Gefecht zurück auf ihren Platz. Weiter als
    80 Blöcke verfolgen sie niemanden. In Fahrzeugen sehen Söldner weiter (80 statt 40 Blöcke).
  * **Hubschrauber:** Ein Stützpunkt der Stufe 3 schickt mit der ersten Verstärkung einen leichten Hubschrauber
    (**Little Bird**) mit Pilot und Bordschütze. Er greift an, schwebt seitlich versetzt über dem Ziel und kreist sonst über dem Lager.
  * Hier lohnen sich Artillerie, Drohne, Kampfhubschrauber und AC-130.
* **Feindliche Fahrzeuge:** In ein Söldnerfahrzeug, an dessen Waffe noch jemand sitzt, kommst du nicht hinein –
  erst die Besatzung ausschalten. Ein leeres steigst du einfach ein und **erbeutest** es.
* Die Wachen bleiben dauerhaft (verschwinden nicht), Kisten haben eigene Loot-Tabellen.
* **Sandsäcke** (Wolle + 4 Sand → 4): mit der Schaufel schnell abbaubar, aber so explosionsfest wie Stein.
* **Waffenkisten** in Strukturen: Verliese, Minen, Schiffswracks, Waffenschmiede, Tempel,
  vergrabene Schätze, Portalruinen (klein) sowie Plünderer-Außenposten, Waldanwesen, Festungen,
  antike Städte, Bastionen und Endstädte (groß) enthalten Munition, Waffenteile, Aufsätze und Granaten.

## Sprengmittel
* **Claymore-Mine** (Stolperdrahthaken, Eisen, Splittergranate): zeigt in Blickrichtung, scharf nach 3 Sekunden.
  Feinde, Söldner und fremde Spieler in einem 60°-Kegel bis 5 Blöcke lösen sie aus, sie wirft ihre Splitter nach
  vorn. Dich selbst und Spieler im Kreativmodus ignoriert sie.
* **Panzermine** (Eisen, schwere Druckplatte, 3 TNT): eine flache Scheibe auf dem Boden, scharf nach 3 Sekunden.
  **Nur Fahrzeuge** lösen sie aus, Fußgänger laufen gefahrlos darüber (Flugzeuge in der Luft, Boote, Drohnen und
  Geschützstellungen auch nicht). Ein Fahrzeug, das **du selbst** fährst, rollt sicher darüber.
  * Die Explosion trifft den Unterboden: **220 Schaden, an der Panzerung vorbei** – ein Kampfpanzer überlebt eine
    Mine knapp, alles Leichtere nicht. Der MRAP mit seinem V-Boden nimmt nur die Hälfte.
  * Dazu ein Krater; andere Explosionen in der Nähe zünden die Mine mit. Mit der Spitzhacke wieder aufheben.
* **C4-Sprengladung** (Schleimball, TNT, Schwarzpulver, Redstone → 2): **Rechtsklick** klebt die Ladung an eine
  Blockseite oder an ein Fahrzeug (dort, wo du auf die Wanne zielst, auch bei Feindfahrzeugen mit Besatzung).
  Am Fahrzeug fährt sie mit. Ein **Linksklick** nimmt sie wieder ab.
  * **Funkzünder** (Blitzableiter als Antenne, Eisen, Redstone, Knopf): Rechtsklick zündet **alle deine Ladungen
    in 256 Blöcken**, Ladungen anderer Spieler bleiben liegen.
  * Wirkung: 150 Schaden am Fahrzeug, an dem sie klebt, **an der Panzerung vorbei** (drei Ladungen für einen
    Kampfpanzer), eine kräftige Explosion und ein Krater, der Stein und Ziegel durchschlägt (Mauern sprengen; der
    Geländeschaden-Modus gilt wie für alle Explosionen).
  * Eine andere Explosion daneben zündet die Ladung mit. Verschwindet der Block oder das Fahrzeug darunter,
    fällt sie als Gegenstand herunter.

## Nachschub
* **Munitionskiste** (Bretter, Eisen, Schwarzpulver und eine Splittergranate): eine olivgrüne Kiste mit 24 Punkten
  Vorrat. **Rechtsklick** gibt dir für jede Waffe, die du dabeihast, zwei Magazine der geladenen Munitionsart und
  eine Splittergranate, falls du keine mehr hast (je 1 Punkt). Wer schon drei Magazine oder mehr dabeihat, bekommt
  für diese Waffe nichts. **Schwarzpulver** füllt die Kiste um 2 Punkte auf.
* **Soldaten** in bis zu 6 Blöcken Umkreis holen sich selbst, was ihnen fehlt: eine Granate, der Panzerabwehrschütze
  seine drei Raketen. Stell eine Kiste an den Sammelpunkt deines Trupps.
* Mit der Axt abgebaut **behält die Kiste ihren Vorrat** (steht im Tooltip). Im Kreativmodus verschwindet sie.
* Der **Versorgungs-LKW** (siehe Fahrzeuge) bringt 80 Punkte an die Front und versorgt auch Fahrzeuge mit
  Munition, Diesel und Nebel.

## Eroberungsmodus: Flaggenpunkte

* **Flaggenmast** (Werkbank: zwei Eisenbarren und zwei blaue Wolle übereinander, darunter drei glatte Steinstufen).
  Beim Aufstellen braucht er fünf Blöcke Platz nach oben. Die Flagge weht zu deiner rechten Hand hin.
* **Einnehmen:** Wer allein im Umkreis von 8 Blöcken steht, hisst seine Flagge: du und deine Soldaten die blaue,
  Söldner die rote. Eine fremde Flagge muss erst ganz herunter. Je mehr Leute dabeistehen, desto schneller geht es
  (bis zu drei zählen). Einer allein braucht etwa 12 Sekunden vom Fuß bis zur Spitze. Stehen beide Seiten am Mast,
  ist er **umkämpft**, und nichts bewegt sich. Bleibt niemand dort, kehrt die Flagge langsam dorthin zurück, wo ihr
  Halter sie gelassen hat.
* Eine Leiste oben zeigt, wie es um den Punkt steht (blau, rot, gelb für umkämpft), solange du in der Nähe bist.
* Ein **gehaltener Punkt** dient als Wiedereinstieg: Rechtsklick auf den Mast, und nach dem Tod geht es dort weiter.
  Das Einnehmen bringt Erfahrung und den Fortschritt *Flagge zeigen*.
* **Gegenangriffe:** Solange du in der Nähe eines eigenen Punkts bist (bis 96 Blöcke), rücken alle 5 bis 10 Minuten
  Söldnertrupps von 3 bis 6 Mann aus 40 bis 55 Blöcken Entfernung an und versuchen, die Flagge einzuholen. Mit jeder
  Welle wird der Trupp größer, ab der zweiten führt ihn ein Offizier. Im friedlichen Modus kommt niemand.
* Auf dem Exerzierplatz jedes **Söldnerstützpunkts** weht die rote Flagge. Erst die Besatzung ausschalten, dann
  die Flagge einholen und die eigene hissen – danach kommen sie zurück, um sie wiederzuholen.

## Fahrzeuge
Alle Fahrzeuge werden gecraftet, brauchen **Diesel** und **Munition** und lassen sich mit sichtbaren
Umbausätzen erweitern. Sie fahren über Blockstufen (bis 1 Block) und neigen sich mit dem Gelände.

| Fahrzeug | Plätze | Waffen | Lebenspunkte | Panzerung | Explosionsschaden | Tank |
|---|---|---|---|---|---|---|
| **Geländewagen** | 4 | .50 BMG (alternativ 40-mm-Granatwerfer) | 80 (120 mit Panzerungssatz) | keine (Bausatz: leicht) | 100 % (70 %) | 60 l |
| **Schützenpanzer** | 6 (Fahrer, Richtschütze, 4 im Kampfraum), alle geschützt | 25-mm-Maschinenkanone, koaxiales MG | 260 (300 mit Gitter) | mittel | 40 % (32 %) | 150 l |
| **Kampfpanzer** | Kommandant/Fahrer und Richtschütze im Turm + 2 außen auf dem Heck | 120-mm-Kanone (AP oder HE), koaxiales MG 7,62 mm | 400 (480 mit ERA) | schwer | 25 % (19 %) | 200 l |
| **Raketenwerfer** (6×6-LKW) | 2, geschützt in der Kabine | Werfer mit 12 Rohren für Artillerieraketen | 180 (240 mit Panzerkabine) | keine (Bausatz: leicht) | 90 % (68 %) | 180 l |
| **Kampfhubschrauber** | 2 im Tandem-Cockpit, geschützt | 30-mm-Bordkanone im Kinnturm, 70-mm-Raketen (optional Lenkraketen) | 160 (220 mit Cockpitpanzerung) | leicht (Bausatz: mittel) | 90 % (72 %) | 240 l |
| **Leichter Hubschrauber AH-6** | 6 (2 Piloten, 4 außen auf den Bänken), offen | 2 Miniguns 7,62 mm und 70-mm-Raketen | 90 | keine | 100 % | 150 l |
| **Kipprotor-Flugzeug V-22 Osprey** | 11 (2 Piloten, Schütze an der Heckrampe, 8 in der Kabine), geschützt | .50 BMG an der Heckrampe (nach hinten) | 260 | leicht | 85 % | 420 l |
| **Transporthubschrauber UH-60** | 11 (2 Piloten, Türschütze, 8 in der Kabine), Piloten geschützt | 2 Tür-MGs 7,62 mm (links und rechts) | 220 | leicht | 90 % | 360 l |
| **MRAP** | 6 (Fahrer, Schütze an der Waffenstation, 4 hinten), alle geschützt | Waffenstation: .50 BMG und 40-mm-Granatwerfer | 170 | leicht | 40 % | 120 l |
| **Spähwagen Fennek** | 3, geschützt | Waffenstation: 40-mm-Granatwerfer und .50 BMG | 110 | leicht | 60 % | 90 l |
| **Waffenträger Wiesel 1** (Kette) | 2 (Fahrer, Schütze), geschützt | 20-mm-Maschinenkanone im offenen Turm | 120 | leicht | 65 % | 80 l |
| **Kampfpanzer Leopard 2A7** | Kommandant/Fahrer und Richtschütze im Turm + 2 außen auf dem Heck | 120-mm-Kanone L/55 (AP oder HE), koaxiales MG 7,62 mm | 460 | schwer | 20 % | 230 l |
| **Schützenpanzer Puma** | 8 (Fahrer, Richtschütze, 6 im Kampfraum), alle geschützt | 30-mm-Maschinenkanone, koaxiales MG (optional Lenkraketen) | 320 | schwer | 35 % | 170 l |
| **Radpanzer Stryker MGS** (8×8) | 3, geschützt | 105-mm-Kanone (AP oder HE), koaxiales MG | 220 (260 mit Gitter) | mittel | 50 % (40 %) | 170 l |
| **Flakpanzer Gepard** | 3, geschützt | 35-mm-Zwillingsflak mit Annäherungszünder | 260 | mittel | 40 % | 180 l |
| **Panzerhaubitze 2000** | 5 (Fahrer, Richtschütze, 3 im Turm), geschützt | 155-mm-Haubitze, Flach- oder Steilfeuer | 300 | mittel | 40 % | 220 l |
| **Raketenwerfer M270** (Kette) | 3 in der Panzerkabine | 2 Werferkästen mit je 6 Artillerieraketen | 240 | leicht | 60 % | 200 l |
| **Schwerer Raketenwerfer** (8×8-LKW) | 2, geschützt in der Kabine | Startbehälter mit 4 taktischen Raketen, bis 2000 Blöcke | 220 | keine | 90 % | 260 l |
| **Versorgungs-LKW** | 2 (Fahrer in der Kabine, Schütze am Dachring) | .50 BMG auf dem Kabinendach | 170 | keine | 90 % | 200 l |
| **Amphibienpanzer** | 8 (Fahrer, Schütze im Turm, 6 hinten), geschützt | 40-mm-Granatwerfer und .50 BMG im Turm | 230 | leicht | 55 % | 200 l |
| **Patrouillenboot** | 4 (Steuermann, Schütze am Bug, 2 hinten), offen | Doppellafette: .50 BMG und 40-mm-Granatwerfer | 110 (140 mit Bootspanzerung) | keine (Bausatz: leicht) | 100 % (85 %) | 120 l |
| **Landungsboot** | 8 (Steuermann, MG-Schütze am Heck, 6 Soldaten), offen | .50 BMG am Heck | 160 (200 mit Bootspanzerung) | leicht | 80 % (68 %) | 150 l |
| **Drohne MQ-1 Predator** | keiner – ferngesteuert von der Bodenstation | 2 Hellfire-Lenkraketen | 60 | keine | 100 % | 80 l |
| **FPV-Aufklärungsdrohne** | keiner – Handsender | unbewaffnet: Zielmarkierer und Gebietsscan | 6 | keine | 100 % | Akku (3–5 min) |
| **Erdkampfflugzeug A-10** | 1 (Pilot, gepanzerte Wanne) | GAU-8 30 mm, 70-mm-Raketen, Bomben | 240 | mittel | 70 % | 300 l |
| **Kampfjet F-35** | 1 (Pilot) | Bordkanone 25 mm, Luft-Luft-Raketen, Bomben | 160 | leicht | 90 % | 260 l |
| **Eurofighter Typhoon** | 1 (Pilot) | Bordkanone, Luft-Luft-Raketen, Bomben | 150 | leicht | 90 % | 280 l |
| **Bomber B-21 Raider** | 2 (Pilot, Bombenschütze) | Bombenschacht (16 Bomben) | 320 | mittel | 80 % | 520 l |
| **Gunship AC-130** | 2 (Pilot, Richtschütze) | 25-mm-Gatling, 40-mm-Kanone, 105-mm-Haubitze (alle nach links) | 380 | leicht | 80 % | 600 l |

**Steuerung im Fahrzeug:** Rechtsklick zum Einsteigen, WASD fahren, Maus richtet den Turm aus,
Linksklick schießt, Rechtsklick halten zoomt. **V** wechselt die Waffe bzw. Munitionsart
(AP ↔ HE kostet eine Nachladezeit; während das MG feuert, lädt die Kanone weiter), **R** feuert die Nebelwurfanlage ab, **J** schaltet den Suchscheinwerfer.
Geduckt + Rechtsklick mit leerer Hand hebt ein leeres Fahrzeug wieder auf.

**Kamera:** Jedes Fahrzeug lässt sich in der **Ego-Sicht** oder mit der **Verfolgerkamera** steuern; **F5** wechselt
zwischen beiden (die Sicht von vorn wird übersprungen). Die Wahl wird getrennt für Luft- und Bodenfahrzeuge gemerkt,
auch über Neustarts (`config/modernarms-camera.properties`); beim Aussteigen kehrt die vorherige Ansicht zurück.
Was „Ego-Sicht“ heißt, hängt von deiner Aufgabe im Fahrzeug ab – wie in den großen Militär-Shootern:

| Wer | Ego-Sicht |
|---|---|
| Fahrer ohne Turm, Mitfahrer, Piloten | vom Sitz: Fahrerhaus, Cockpit mit Instrumenten (Jets mit HUD), aus der Luke |
| Wer den Turm bedient: Kampf- und Schützenpanzer, Stryker, Gepard, Panzerhaubitze, Amphibienpanzer | **Richtschützen-Optik**: rundes Sichtfeld am Geschütz, Zielwinkel mit Strichplatte und Entfernungsmarken, 3,4× – Rechtsklick zoomt auf 8,7× |
| Waffenstation (MRAP, Fennek), Bugturm des Kampfhubschraubers, Sensorkugel der AC-130 (Schützensitz) | **TV-Kamera**: Eckmarken, Fadenkreuz, Azimut/Elevation, Zoom WFOV/NFOV |
| Raketenwerfer, M270 | **Werferkamera** über der Batterie, entlang der Werferrichtung, mit Feuerleitung (Entfernung, Ziel erfasst) |

Die Optik hängt am Turm: Die Maus gibt die Richtung vor, Turm und Kanone folgen mit ihrer echten
Richtgeschwindigkeit, eine orange Raute zeigt, wohin sie gerade schwenken. Unten zeigt ein kleines Symbol, wie die
Wanne zum Turm steht. Beim Zoomen wird die Maus entsprechend feiner.
Welche Sicht ein Fahrzeug bekommt, ergibt sich aus seinem Aufbau (`VehicleType.deriveSight`), nicht aus einer Liste – ein
neues Fahrzeug bekommt sie also automatisch: Schütze sitzt im oder am Turm → Richtschützen-Optik; Schütze sitzt in
der Wanne, deutlich unter dem Turmring → TV-Kamera der Waffenstation; Luftfahrzeug mit eigenem Schützensitz →
Sensorkamera; Artillerieraketen auf dem Turm → Werferkamera. Keine eigene Sicht bekommen Stellungen, Drohnen,
Schützen im Freien (MG auf Jeep oder Boot) und Flugzeuge ohne Schützen (der Pilot bleibt im Cockpit). Auch die
Kameraposition wird aus Turm und Kanone abgeleitet; `sightAt(...)` verschiebt sie nur, wo ein Fahrzeug es braucht. Stationäre Waffen behalten die Ansicht, mit der
du einsteigst.

**Besatzung:** Jedes bewaffnete Fahrzeug hat einen **Richtschützen-Sitz** (Geländewagen: am MG hinten,
Panzer/Schützenpanzer: im Turm, Raketenwerfer: Beifahrer, Hubschrauber: vorderer Sitz). Wer dort sitzt,
richtet den Turm mit der Maus, schießt mit Linksklick und wechselt mit **V** die Waffe; der Fahrer fährt nur
noch. Im Hubschrauber behält der Pilot die Raketen entlang der Flugrichtung, der Schütze hat Bordkanone und
Lenkraketen. Ist der Schützensitz leer, macht der Fahrer alles allein.

**Artilleriesicht:** Alle Steilfeuerwaffen – Raketenwerfer (Lkw und M270), Panzerhaubitze 2000 und Mörser –
schießen vor allem im Bogen auf weite Entfernung und haben dafür eine eigene Hauptsicht, ähnlich wie die Artillerie in
World of Tanks. Wer am Werfer, an der Haubitze (Richtschützensitz) oder am Mörser Platz nimmt, sieht sofort steil von
oben auf das Zielgebiet, die Ansicht in Schussrichtung gedreht:

* **Maus oder WASD** schieben den Zielpunkt (Fadenkreuz in der Mitte), das **Mausrad** zoomt, **Linksklick** feuert,
  **V** wechselt Munition bzw. Modus (bei der Haubitze Flach-/Steilfeuer).
* Am Boden liegt eine **Streuellipse**: Sie zeigt, wo die Geschosse mit dem Rohr **so wie es gerade liegt**
  einschlagen würden, und rutscht beim Richten aufs Ziel – orange „Richtet …“, grün „Ziel erfasst – Feuer frei“.
  Ihre Größe ist die echte Streuung der Waffe auf diese Entfernung (quer und längs, oben rechts in Metern; der
  Feuerleitrechner halbiert sie).
* Die **Flugbahn** wird gestrichelt eingezeichnet. Läuft sie in einen Hügel oder eine Mauer, meldet die Sicht
  **„Flugbahn blockiert“** in Rot – dann Steilfeuer nehmen oder den Standort wechseln.
* Liegt das Zielgebiet hinter der Sichtweite (dort schickt Minecraft kein Gelände), zeigt ein **Gitter auf
  Zielhöhe**, wohin man schießt; die Feuerleitung rechnet trotzdem genau.
* Ein blauer Pfahl markiert den eigenen Werfer.

**H** wechselt zur **Direktsicht** (Werferkamera bzw. Richtschützen-Optik), um direkt auf etwas vor dem Fahrzeug zu
schießen, und wieder zurück. Wer allein fährt und schießt, öffnet die Artilleriesicht mit **H**, wenn er steht. Ob eine
Waffe diese Sicht bekommt, hängt nur davon ab, ob sie Steilfeuer schießt – neue Artillerie bekommt sie automatisch.
Reichweite: 400 Blöcke.

Die anderen Fahrzeuge haben eigene Fähigkeiten auf **H**:

| Fahrzeug | Fähigkeit |
|---|---|
| **Geländewagen** (Fahrer) | **Schleppen**: ein leeres MG-Dreibein oder einen Mörser, der hinter dem Wagen steht, ankuppeln und mitziehen (läuft wie ein Anhänger hinterher, der Wagen fährt dann 30 % langsamer). Nochmal **H** kuppelt ab. Solange es hängt, kann niemand daran Platz nehmen. |
| **Kampfpanzer** / **Leopard 2A7** (Richtschütze) | **Wärmebildgerät** an/aus: graues Bild mit Nachtsicht, Lebewesen im Visier (bis 128 Blöcke) leuchten weiß auf. |
| **Schützenpanzer** (Fahrer oder Schütze) | **Absitzen**: alle hinten im Kampfraum steigen über die Heckklappe aus und stehen in zwei Reihen hinter dem Fahrzeug. |
| **Kampfhubschrauber** (Schütze) | **Ziel markieren** wie mit dem Fernglas (bis 320 Blöcke): das Ziel leuchtet 30 s, der Punkt wird gemerkt. |
| **V-22 Osprey** (Pilot) | In der Luft: **Gondeln schwenken** (Hubschrauber ↔ Flugzeug). Am Boden: **Heckrampe** auf, die Kabine sitzt ab. |
| **UH-60** (Pilot oder Schütze) | **Absitzen** durch die Seitentüren. Am Boden stellen sich alle links und rechts neben die Kabine. Im **Schwebeflug bis 24 Blöcke** über Grund **seilen** sich alle an zwei Seilen ab; höher oben **springen** die Soldaten mit Fallschirm ab, Spieler ohne Fallschirm bleiben an Bord. |
| **MRAP** / **Amphibienpanzer** / **Puma** | **Absitzen** wie beim Schützenpanzer (über die Hecktür bzw. -rampe). |
| **Landungsboot** | **Rampe runter**: die Bugrampe klappt auf den Strand, die Soldaten stürmen nach vorn hinaus. Nach 5 s geht sie wieder hoch. |
| **Raketenwerfer**, **Panzerhaubitze 2000**, **M270**, **Mörser** | Wechsel zwischen **Artilleriesicht** und **Direktsicht** (siehe oben). |
| **Stryker MGS** (Richtschütze) | **Wärmebildgerät** wie im Kampfpanzer. |
| **Spähwagen Fennek** | **Sensormast** aus-/einfahren. Steht der Wagen, leuchten alle feindlichen Monster auf, die die Kamera oben am Mast bis 160 Blöcke weit sieht (nicht durch Wände). Das HUD zählt die Ziele. Beim Fahren pausiert die Aufklärung. |
| **Flakpanzer Gepard** | **Suchradar** an/aus: die Antenne dreht sich, alles, was fliegt (Hubschrauber in der Luft, Phantome, Ghasts, Lohen, Plagegeister, Spieler mit Elytren) leuchtet bis 192 Blöcke auf, auch hinter Hindernissen. Das HUD zählt die Luftziele. |
| **Schweres MG** (passiv) | **Niederhalten**: was die .50 knapp verfehlt (bis 2,5 Blöcke neben der Flugbahn), wird kurz verlangsamt und geschwächt; Söldner schießen dann deutlich ungenauer. |

**Versorgung**
* **Diesel:** in der **Raffinerie** aus Biomasse (Pflanzen, Setzlinge, Laub, Ernte, verrottetes Fleisch …)
  gebrannt; sie braucht Brennstoff oder Lagerfeuer, Feuer, Lava bzw. Magmablock darunter und lässt sich per Trichter befüllen.
  Mit dem **Kanister** (20 l) abfüllen und per Rechtsklick ins Fahrzeug kippen.
* **Munition:** Munitionsitem in die Hand nehmen und das Fahrzeug rechtsklicken
  (Panzergranaten AP/HE, 155-mm-Granaten, 25-mm-Gurt, 30-mm-Patronen, 35-mm-Flakpatronen, 70-mm-Raketen, Panzerabwehrlenkrakete, Artillerieraketen,
  .50 BMG, 7,62×51, 40-mm-Granaten).
  Pro Herstellung gibt es reichlich: Panzergranaten AP/HE je 6, 25-/30-/35-mm-Patronen je 48, 40-mm-Kanonenpatronen 16,
  70-mm-Raketen 12, Artillerieraketen 12, 155-/105-mm-Granaten je 6, Panzerabwehrlenkraketen 2, Hellfire 4, taktische Raketen 2,
  Luft-Luft-Raketen 4, Fliegerbomben 4, Mörsergranaten 8, Täuschkörper 8 – lieber etwas zu viel als stundenlanges Sammeln.
* **Reparatur:** Rechtsklick mit dem **Werkzeugkasten** (+20 %); geduckt entfernt er den zuletzt eingebauten Umbau.

**Tarnanstriche** (nur Optik, kein Einfluss aufs Spiel): Alle Landfahrzeuge lassen sich umlackieren – **NATO-Flecktarn**,
**Waldtarn**, **Wüstentarn**, **Wintertarn** und **Stadttarn (digital)**, oder zurück zum **Werkslack**. Staub, Schlamm,
Abrieb und Nieten bleiben dabei erhalten, nur der Lack darunter wechselt.
* Am **Fahrzeug-Terminal** im Reiter *Upgrades*: Muster wählen, „Lackieren“ – kostet 4 Farbstoffe
  (NATO grün, Wald braun, Wüste gelb, Winter weiß, Stadt grau; Werkslack kostenlos).
* Im Feld mit dem **Lackiersatz** (grüner, brauner, schwarzer, weißer Farbstoff + Eimer): geduckt Rechtsklick wählt
  das Muster, Rechtsklick aufs Fahrzeug lackiert es (6 Anstriche pro Satz).
* **Söldner** tarnen ihre Fahrzeuge passend zur Gegend: Wüste, Tafelberge und Savanne sandfarben, Schnee weiß,
  Wald und Dschungel im Waldtarn. Ein erobertes Fahrzeug behält seinen Anstrich.

![Tarnanstriche](docs/img/camo.png)

**Panzerung:** Entscheidend ist der Durchschlag des Geschosses gegen die Panzerungsklasse:
* **keine:** Kugeln wirken normal.
* **leicht** (Geländewagen mit Panzerungssatz, Kampfhubschrauber, MRAP, Fennek, M270, Amphibienpanzer, Landungsboot, Patrouillenboot mit Panzerung): hält Gewehrfeuer, AP-Munition und .50 BMG gehen durch.
* **mittel** (Schützenpanzer, Stryker, Gepard, Panzerhaubitze, Hubschrauber mit Cockpitpanzerung): hält Gewehre und MGs; .50 BMG kratzt nur, mit AP-Munition kommt sie durch.
* **schwer** (Kampfpanzer): keine Handwaffe richtet etwas aus, nur Kanonen, Lenkraketen und Sprengstoff.

AP-Granaten und Lenkraketen durchschlagen alles, HE-Granaten und 25 mm schaffen den Kampfpanzer kaum,
zerlegen dafür leichte Ziele und Infanterie. Kleine Sprenggeschosse (25/30/35 mm) richten an Kampfpanzern und dem
Puma nur noch ein knappes Drittel aus: Ein Leopard 2 hält rund 200 Treffer der 30-mm-Kanone eines Kampfhubschraubers
aus (die panzerbrechende GAU-8 der A-10 wirkt weiter voll). Wie viel jedes Fahrzeug aushält, steht in
`docs/FAHRZEUGTEST.md`. **Schwerter, Äxte, Krallen, Pfeile, Dreizacke und Schneebälle
richten an keinem Fahrzeug Schaden an.** Insassen unter Panzerschutz sind gegen Beschuss geschützt.
Lebenspunkte und Panzerung stehen im Tooltip des Fahrzeugs, die Lebenspunkte auch im Fahrzeug-HUD.

**Waffen im Detail**
* **AP-Granate:** flache Flugbahn, sehr hoher Durchschlag, zerschlägt weiche Blöcke.
* **HE-Granate:** große Sprengwirkung und Splitter gegen Infanterie und Gebäude.
* **25-mm-Maschinenkanone:** schnelle Feuerstöße mit kleinen Sprenggeschossen.
* **Panzerabwehrlenkrakete** (Schützenpanzer mit Werfer): folgt deinem Fadenkreuz bis ins Ziel.
* **Nebelwurfbecher:** 3 Salven, jede legt eine Nebelwand vor den Turm. Monster und Söldner verlieren
  durch den Nebel das Ziel. Nachladen mit Nebelkanistern.

**Radfahrzeuge und Flak**
* **MRAP:** minengeschützter Lkw mit V-Rumpf: Explosionen richten nur 40 % aus, Gewehrfeuer prallt ab.
  Die Waffenstation auf dem Dach bedient der Schütze von innen. **V** wechselt zwischen .50 und Granatwerfer.
  Bau: `Panzerplatte Glasscheibe Panzerplatte` / `Rad Motor Rad` / `Panzerplatte Bauplan Panzerplatte`.
* **Spähwagen Fennek:** klein, schnell (knapp 50 km/h) und sparsam, mit Sensormast (siehe Fähigkeiten).
  Bau: `Panzerplatte Fernrohr Panzerplatte` / `Rad Motor Rad` / ` Bauplan `.
* **Waffenträger Wiesel 1:** der kleinste Kettenpanzer der Bundeswehr – passt in jede Halle (auch Stufe 1),
  ist flink, wendig und sparsam, aber nur leicht gepanzert. Die Maschinenkanone sitzt erhöht über dem Heck.
  Bau: `Panzerplatte schwerer Lauf Panzerplatte` / `Kette Motor Kette` / ` Bauplan `.
  ![Wiesel 1 neben dem Fennek](docs/img/wiesel.png)
* **Kampfpanzer Leopard 2A7:** der deutsche Kampfpanzer. Mehr Lebenspunkte und dickere Panzerung als der
  Kampfpanzer (keilförmige Zusatzpanzerung vorn am Turm, schwere Seitenschürzen), nur 20 % Explosionsschaden, und dank
  1500-PS-Triebwerk etwas schneller. Die lange L/55-Kanone verschießt dieselben AP- und HE-Granaten. Nachrüstbar:
  Waffenstation FLW 200 mit .50 BMG, Nebelwurfanlage, Tarnnetz. Braucht die ausgebaute Fahrzeughalle (Stufe 2).
  Bau: `Panzerplatte Kanonenrohr Panzerplatte` / `Kette Motor Kette` / `Eisenblock Bauplan Eisenblock`.
* **Schützenpanzer Puma:** bringt 6 Soldaten unter schwerer Panzerung nach vorn – kein Gewehr und kein MG kommt durch.
  Der unbemannte Turm (der Richtschütze sitzt in der Wanne und zielt über die Kamera) trägt eine 30-mm-Maschinenkanone (dieselben 30-mm-Patronen wie die Bordkanone des
  Hubschraubers), links am Turm lässt sich der Doppelstarter für Lenkraketen anbauen. **Absitzen** wie beim
  Schützenpanzer. Nachrüstbar: Lenkraketenwerfer, Nebelwurfanlage, Tarnnetz. Stufe 2.
  Bau: `Panzerplatte schwerer Lauf Panzerplatte` / `Kette Motor Kette` / `Eisenblock Bauplan Eisenblock`.

  ![Leopard 2A7 und Puma](docs/img/leopard_puma.png)
  ![Mit Waffenstation, Lenkraketen und Wüstentarn](docs/img/leopard_puma_desert.png)
* **Stryker MGS:** 8×8-Radpanzer, die vorderen zwei Achsen lenken. Er verschießt dieselben AP- und HE-Granaten
  wie der Kampfpanzer, ist auf der Straße deutlich schneller, aber nur mittel gepanzert.
  Bau: `Panzerplatte Kanonenrohr Panzerplatte` / `Rad Motor Rad` / `Rad Bauplan Rad`.
* **Flakpanzer Gepard:** zwei 35-mm-Kanonen rechts und links am Turm feuern abwechselnd (550 Schuss/min,
  bis 85° Rohrerhöhung). Die Granaten haben einen **Annäherungszünder**: Sie zerplatzen, sobald sie 2,5 Blöcke
  an etwas Fliegendem vorbeikommen, und sonst nach etwa 350 Blöcken Flug. Am Boden schlagen sie wie kleine
  Sprenggranaten ein. Bau: `schweres Rohr Beobachter schweres Rohr` / `Kette Motor Kette` /
  `Panzerplatte Bauplan Panzerplatte`. Munition: **35-mm-Flakpatrone** (Kupfer, Schwarzpulver, TNT,
  Eisennugget, Redstone → 10).
* Alle vier brauchen den Bauplan **Panzerfahrzeuge**, der beim Bauen erhalten bleibt.

**Panzerhaubitze, M270 und Amphibienpanzer**
* **Panzerhaubitze 2000:** Die 155-mm-Haubitze richtet sich wie der Raketenwerfer selbst auf den Punkt im
  Fadenkreuz oder in der Artilleriesicht. **V** wechselt zwischen **Flachfeuer** (0–32°, bis etwa **320 Blöcke**,
  kurze Flugzeit) und **Steilfeuer** (45–75°, etwa 120–300 Blöcke): Die Granate fällt dann fast senkrecht
  hinter Hügel und Mauern, ist aber doppelt so lange unterwegs. Beide Modi verschießen dieselben Granaten,
  eine alle 5 s. Die Granate hat einen deutlich größeren Sprengradius als die 120-mm-Panzergranate (gut 9 statt 7 Blöcke) und pfeift im Anflug.
  Bau: `Kanonenrohr Kanonenrohr Panzerplatte` / `Kette Motor Kette` / `Panzerplatte Bauplan Panzerplatte`.
  Munition: **155-mm-Granate** (TNT / Kupfer TNT Kupfer / Eisen Schwarzpulver Eisen → 6).
* **Raketenwerfer M270:** dieselben Artillerieraketen wie der Lkw-Werfer, aber auf Ketten, mit
  Panzerkabine und zwei Werferkästen zu je 6 Raketen. Bau: `Werfer Werfer Panzerplatte` / `Kette Motor Kette` /
  `Panzerplatte Bauplan Panzerplatte`.
* **Schwerer Raketenwerfer (8×8):** ein langer Vierachser mit einem Startbehälter für **4 taktische Raketen**
  (konventionelle Sprengköpfe). Er feuert auf einen Punkt, den du auf der **Militärkarte** setzt (Rechtsklick,
  **150 bis 2000 Blöcke**). Ein Ziel, das schon auf deiner Karte steht, übernimmt die Feuerleitung, sobald du
  einsteigst. Zum Schuss muss der Lkw **stehen**: Dann richtet sich der Behälter hinten in gut 5 Sekunden
  **senkrecht auf**. Wer losfährt, legt ihn wieder ab, und vorher startet nichts. Die Rakete steigt mit einer
  dicken Rauchsäule senkrecht in die Wolken und fliegt dann **ungelenkt** eine feste Bahn. Am Ziel stürzt sie
  steil aus Richtung des Werfers herab und heult in den letzten Sekunden.
  * Flugzeit: etwa 9 s auf 150 Blöcke, 20 s auf 2000 Blöcke.
  * **Streukreis:** ±(6 + 1,2 % der Entfernung), also ±30 Blöcke auf 2000. Der Feuerleitrechner halbiert ihn.
  * Wirkung: nach dem Marschflugkörper die größte Explosion im Arsenal (14 Blöcke Radius), mit einem tiefen Krater. Ein Volltreffer
    schlägt auch durch schwere Panzerung, zwei zerstören einen Kampfpanzer.
  * Das Gebiet um den Einschlag wird kurz vorher geladen, die Rakete trifft also auch dort, wo gerade niemand ist.
  * Das HUD zeigt Entfernung, Streukreis, Flugzeit und den Zustand des Behälters (anhalten / richtet sich auf / startbereit).
  * Alle 6 s ein Start.
  * Bau: `Werfer Eisenblock Werfer` / `Rad Motor Rad` / `Rad Bauplan Rad`.
  * Munition: **Taktische Rakete** (Eisen TNT Eisen / TNT Redstone TNT / Kupfer Schwarzpulver Kupfer → 2).
* **Versorgungs-LKW:** eine **Munitionskiste auf Rädern** mit **80 Punkten** Vorrat (Kisten, Raketenrohre
  und Kanister auf der Ladefläche, ein .50 BMG am Dachring). **Anhalten und H** öffnet die Ladung (in Fahrt
  geht das nicht, wer losfährt, schließt sie wieder). Offen verteilt er alle 2 Sekunden an alles in **8 Blöcken**
  um sich herum:
  * **Spieler** bekommen wie an der Munitionskiste Magazine für jede Waffe und eine Splittergranate.
  * **Soldaten** holen sich ihre Granate, der Panzerabwehrschütze seine Raketen.
  * **Fahrzeuge** (eigene und Verbündete, keine Söldnerfahrzeuge und keine Drohnen) bekommen pro Runde bis zu
    2 Punkte: je einen Teil der Ladung jeder Waffe, die nicht voll ist (siehe Ladungspunkte), ein Viertel Diesel und eine Nebelsalve
    (oder Täuschkörper). Ein Tank unter halb voll wird **zuerst** betankt. Seinen eigenen Diesel zapft der LKW
    nicht an, sein MG lädt er aber nach.
  * Das HUD zeigt, ob die Ladung offen ist, und den Vorrat.
  * Nachfüllen: Rechtsklick mit **Schwarzpulver** (+2) oder einer ganzen **Munitionskiste** (ihr Vorrat geht in
    den LKW über).
  * Bau: `Truhe Munitionskiste Truhe` / `Eisenblock Motor Eisenblock` / `Rad Bauplan Rad`.
* **Amphibienpanzer:** fährt einfach ins Wasser und **schwimmt** (gut 12 km/h, langsamer rückwärts). Der
  Rumpf liegt zur Hälfte über Wasser, am Bug schäumt die Bugwelle. Ans Ufer klettert er über eine
  Blockstufe wieder hinaus. Andere Fahrzeuge gehen in tiefem Wasser unter, und der Motor säuft ab.
  Bau: `Panzerplatte schweres Rohr Panzerplatte` / `Kette Motor Kette` / `Boot Bauplan Boot`.

**Boote**
* **Ins Wasser setzen:** Mit dem Boot (oder Amphibienpanzer) in der Hand auf eine Wasserfläche zielen und
  rechtsklicken: das Boot schwimmt auf der Oberfläche statt auf dem Grund zu landen.
* **Patrouillenboot:** schnell (gut **40 km/h**), hebt bei voller Fahrt den Bug, legt sich in die Kurven,
  Gischt am Bug und Kielwasser am Heck. Am Bug eine Doppellafette mit .50 BMG und 40-mm-Granatwerfer (**V**
  wechselt), zwei Plätze hinten auf der Bank. Ohne Wasser unter dem Rumpf rührt es sich kaum: festgefahrene
  Boote **rückwärts** freifahren. Bau: `– schweres Rohr –` / `Boot Motor Boot` / `Eisen Eisenblock Eisen`.
* **Landungsboot:** ein Stahlkasten für **6 Soldaten** (oder Spieler) mit Steuerstand und .50 BMG am Heck.
  Mit dem Bug voran auf den Strand fahren (es gleitet auf, ohne Schaden zu nehmen), dann **H**: die
  **Bugrampe** klappt herunter und die Truppe steigt vorne aus. Bau: `Panzerplatte schweres Rohr Panzerplatte` /
  `Boot Motor Boot` / `Eisenblock Eisenblock Eisenblock`.
* Beide brauchen keinen Bauplan. Wer vom Boot ins tiefe Wasser absitzt, landet im Wasser.

**Größen:** Alle Fahrzeuge sind ungefähr im selben Maßstab gebaut (gut 0,85–0,9 der echten Maße; ein Block ≈ 1 m),
gemessen am Geländewagen (4,6 Blöcke lang), Schützenpanzer (6,5) und Kampfpanzer (8,3). Der Kampfhubschrauber ist
gut 14 Blöcke lang (Rotor 13), A-10, F-35 und Eurofighter sind etwa 14 lang (Spannweite 9–15), die B-21 hat
33 Blöcke Spannweite und die AC-130 ist 27 Blöcke lang mit 36 Blöcken Spannweite. Die Cockpits bleiben dabei in
Menschengröße, damit die Sicht aus dem Sitz stimmt. Große Maschinen brauchen entsprechend Platz zum Landen und
Rollen; ihre Trefferzone deckt Rumpf und Mittelteil ab, nicht die ganze Spannweite.

**Kampfjets** (A-10, F-35, Eurofighter), **Bomber** (B-21) **und Gunship** (AC-130)
* **Starten:** Auf einer geraden Fläche (Startbahn, gut 30–60 Blöcke lang; B-21 und AC-130 brauchen auch die Breite für ihre Flügel) mit **W** den Schubhebel nach vorn
  schieben – er bleibt stehen, wo du ihn lässt, **S** nimmt Schub weg. Ab der Abhebegeschwindigkeit (HUD) hebt
  der Jet ab, **Leertaste** zieht ihn etwas früher hoch. Das Fahrwerk fährt in der Luft ein.
* **Fliegen mit der Maus:** Der Jet dreht und steigt dorthin, wohin du schaust. **A/D** fliegen Kurven,
  **Leertaste/Strg** steigen und sinken auch per Taste. **Alt** halten: frei umsehen, ohne dass der Jet folgt.
  Zu langsam überzieht er und sackt durch („ÜBERZOGEN“), im Sturzflug warnt das HUD rechtzeitig („HOCHZIEHEN!“).
* **Landen:** Schub zurücknehmen, flach anschweben und aufsetzen, **S** bremst am Boden. Wer irgendwo
  hineinfliegt, zerlegt den Jet.
* **Cockpit:** In der Ego-Ansicht sitzt du im Cockpit: Instrumentenbrett mit Displays, Blendschutz, HUD-Rahmen,
  Steuerknüppel, Schubhebel und Seitenkonsolen; die Haube ist von innen frei.
* **Schleudersitz:** In der Luft **Schleichen** – du wirst herauskatapultiert, der Fallschirm des Sitzes öffnet sich
  nach einem Moment von selbst (gleiten wie mit dem Fallschirm-Gegenstand).
  Der verlassene Jet nimmt das Gas weg und stürzt ab.
* **F-35:** schnell (bis ~140 km/h, mit **Nachbrenner** – Taste **H**, nur bei Vollschub, frisst Treibstoff –
  gut 170 km/h). Bordkanone 25 mm entlang der Nase, **Luft-Luft-Raketen** mit Infrarot-Suchkopf: Das HUD zeigt
  den Suchkreis und rahmt ein erfasstes Ziel ein („ERFASST“) – Hubschrauber, andere Jets, Phantome, Ghasts,
  Spieler mit Elytren. Täuschkörper des Gegners lenken sie ab. Raketen und Bomben hängen sichtbar an Außenstationen unter Flügeln und Rumpf.
* **A-10:** langsamer, aber zäh. Die **GAU-8** feuert 30-mm-Panzerbrandgeschosse in einem Strom (auch gegen
  Schützenpanzer), dazu 70-mm-Raketenbehälter und **Bomben**. Die Bomben hängen sichtbar unter den Flügeln.
* **Eurofighter Typhoon:** Deltaflügel mit Canards vorn, der wendigste und schnellste Jet (~145 km/h, mit
  Nachbrenner gut 175 km/h, dreht am engsten). Bordkanone, Luft-Luft-Raketen sichtbar unter den Flügeln, Bomben.
* **B-21 Raider:** Nurflügel-Bomber, langsam und träge (~100 km/h), dafür viel Treibstoff und 480 Lebenspunkte.
  Einzige Waffe ist der **Bombenschacht** mit 16 Bomben, die in schneller Folge als Teppich fallen. Allein
  wirft der Pilot selbst; steigt ein Zweiter ein, übernimmt er als Bombenschütze den Schacht und bekommt
  das Bombenvisier ins HUD. Braucht eine lange Startbahn.
* **AC-130 Gunship:** viermotoriges Propellerflugzeug, langsam (~80 km/h), mit drei Geschützen, die aus der
  **linken Seite** ragen: 25-mm-Gatling (Dauerfeuer), 40-mm-Kanone (schwere Sprenggranaten, gut gegen leichte
  Fahrzeuge) und 105-mm-Haubitze (alle paar Sekunden ein großer Einschlag). Sie schießen dorthin, wohin der Schütze
  schaut – aber nur nach links; schaust du woandershin, meldet das HUD „Geschütze nur nach links“.
  **H** schaltet den **Autopiloten** ein: Das Gunship zieht einen Linkskreis von gut 80 Blöcken Durchmesser und hält
  die Höhe, das Ziel in der Kreismitte bleibt im linken Fenster. Allein fliegst du und schießt selbst (großes
  Seitenfenster links im Cockpit); zu zweit sitzt der Richtschütze im Geschützdeck an der offenen Seitenluke.
  Der Autopilot fliegt weiter, auch wenn niemand mehr am Steuer sitzt.
  Munition: **40-mm-Kanonenpatrone** (2 Kupfer, TNT, Eisennugget, Schwarzpulver → 16), **105-mm-Granate**
  (Kupfer, 2 TNT, 2 Eisen → 6), die Gatling nutzt die 25-mm-Patronen.
* **Bomben:** fallen mit der Geschwindigkeit des Jets. Der gelbe Kreis im HUD zeigt laufend, wo eine jetzt
  ausgeklinkte Bombe einschlagen würde; liegt der Punkt unter dem Bildrand, zeigt ein Pfeil nach unten –
  Nase leicht senken (Sturzangriff). Riesige Explosion.
* **Täuschkörper** (**R**) haben Jets immer an Bord (wie beim Hubschrauber nachladbar).
* Munition: **Luft-Luft-Rakete** (TNT, 2 Eisen, Kupfer, Redstone, Lohenstaub → 4), **Fliegerbombe** (3 TNT,
  2 Eisen, Eisennugget → 4), GAU-8 und F-35 nutzen die 30- bzw. 25-mm-Patronen der anderen Fahrzeuge.
* Bau: **Strahltriebwerk** `Eisen Eisenblock Eisen` / `Lohenrute Motor Lohenrute` / `Eisen Eisenblock Eisen`.
  A-10: `Panzerplatte Glasscheibe Panzerplatte` / `Triebwerk schweres Rohr Triebwerk` / `Panzerplatte Bauplan Panzerplatte`,
  F-35: `Eisen Glasscheibe Eisen` / `Triebwerk Komparator Triebwerk` / `Eisenblock Bauplan Eisenblock`,
  Eurofighter: `Bauplan Glasscheibe Eisen` / `Triebwerk Komparator Triebwerk` / `Eisen Eisenblock Eisen`,
  B-21: `Eisenblock Glasscheibe Eisenblock` / `Triebwerk Bauplan Triebwerk` / `Panzerplatte Triebwerk Panzerplatte`,
  AC-130: `Triebwerk Glasscheibe Triebwerk` / `Schwerer Lauf Bauplan Panzerplatte` / `Triebwerk Eisenblock Triebwerk`
  (Bauplan **Panzerfahrzeuge**).

**Drohne MQ-1 Predator** (ferngesteuert)
* **Bodenstation:** Die Drohne wird nicht bestiegen, sondern von einer **Drohnen-Bodenstation** (Block) aus
  geflogen. Drohne in höchstens 24 Blöcken Umkreis abstellen, dann die Bodenstation rechtsklicken: beide sind
  gekoppelt und die Kamera springt in den Sensorball unter dem Bug. Dein Körper bleibt am Terminal stehen.
* **Verbindung trennt sich,** wenn du **Schleichen** drückst, dich mehr als ein paar Blöcke von der Station
  entfernst, getroffen wirst, die Station abgebaut wird oder die Drohne weiter als **1600 Blöcke** weg ist.
  Ab 1500 Blöcken kehrt sie von selbst um. Ohne Verbindung **kreist** sie weiter, bis du wieder übernimmst.
* **Große Reichweite:** Solange du fliegst, folgen die geladene Welt und alles, was du siehst und hörst, der
  Drohne: Gelände, Gegner und Explosionen werden um sie herum geladen und angezeigt, auch weit jenseits deiner
  Sichtweite. Dein Körper bleibt sicher am Terminal stehen; nach dem Trennen springt die Sicht zurück.
  Das Gelände in Flugrichtung wird etwa 3 Sekunden im Voraus geladen. Rund um die Drohne wird nur so weit
  simuliert, wie es auch bei einem Spieler an dieser Stelle der Fall wäre. Der Rest der Sicht wird nur geladen
  und angezeigt, damit der Server weniger zu tun hat.
* **Fliegen:** **W/S** stellen den Schubhebel (er bleibt stehen, wo du ihn loslässt), über 50 % rollt sie los
  und hebt bei gut 30 km/h ab. **A/D** Kurven, **Leertaste** steigen, **Strg** sinken, nichts = Höhe halten.
  Zu langsam überzieht sie und sackt durch. **H** schaltet den **Autopiloten** (weite Kreise über dem Gebiet),
  **J** das **Wärmebild** (Lebewesen im Blickfeld leuchten), **Rechtsklick** halten zoomt 4×.
* **Hellfire:** Linksklick feuert von den Flügelstationen (2 an Bord). Die Rakete fliegt **dorthin, wohin
  die Kamera schaut**, solange du das Ziel im Fadenkreuz hältst (schwerer panzerbrechender Sprengkopf).
* HUD: Höhe, Tempo, Kurs, Schub, Kraftstoff, Funkentfernung, Zustand der Zelle, Zielentfernung.
* Munition: **Hellfire-Rakete** (2 TNT, 2 Eisen, Kupfer, Redstone, Glasscheibe → 4).
* Bau: Drohne `Phantomhaut Fernrohr Phantomhaut` / `Eisen Motor Eisen` / `– Komparator –`,
  Bodenstation `Glasscheibe ×3` / `Redstone Komparator Redstone` / `Eisen Eisenblock Eisen`.

**FPV-Aufklärungsdrohne** (Quadrocopter, unbewaffnet)
* **Handsender:** Drohne abstellen, die **FPV-Fernsteuerung** in die Hand nehmen und rechtsklicken: Die
  nächste freie Drohne in 16 Blöcken wird mit dir gekoppelt, die Sicht springt in ihre Kamera. Später findet der
  Sender „deine“ Drohne überall in Funkreichweite. Keine Bodenstation nötig – dafür stehst du still im Gelände.
* **Verbindung trennt sich** bei **Schleichen**, wenn du getroffen wirst, den Sender weglegst oder die Drohne
  weiter als **500 Blöcke** weg ist (ab 450 warnt das HUD). Ohne Verbindung **landet** sie dort, wo sie ist.
* **Fliegen:** Die Motoren laufen in einer halben Sekunde hoch. **Leertaste** steigen, **Strg** sinken, nichts =
  Höhe halten. Die Drohne **dreht sich in Blickrichtung** (Maus), **W/S** vor/zurück (bis ~115 km/h), **A/D**
  seitwärts. **J** Wärmebild, **Rechtsklick** halten zoomt.
* **Zielmarkierer** (Linksklick): markiert, was die Kamera anschaut (bis 320 Blöcke) – Gegner leuchten 30 s und
  erscheinen auf der Militärkarte. Der Punkt wird außerdem dein **Kartenziel**: Artillerie und der schwere
  Raketenwerfer können ihn direkt übernehmen.
* **Gebiet aufklären** (**V** wechselt, dann Linksklick, alle 3 s): alle Söldner, Monster, feindlichen Fahrzeuge
  und Stellungen in **32 Blöcken** um den angeschauten Punkt, die die Drohne **sehen kann**, leuchten 30 s (auch auf
  der Karte). Du bekommst eine Meldung mit der Anzahl; liegt ein **Söldnerstützpunkt** in der Nähe, meldet sie
  auch dessen Besatzung und Stufe. Getarnte, stehende Fahrzeuge (Tarnnetz) bleiben unentdeckt.
* **Akku:** reicht für 3–5 Minuten (mehr im Schwebeflug, weniger mit Vollgas). Neue Drohnen sind voll geladen;
  **Redstone** rechtsklicken lädt 25 % pro Staub. Aufheben: Schleichen + Rechtsklick mit leerer Hand.
* Sehr leicht und leise, aber zerbrechlich: **6 Lebenspunkte**, ein Treffer holt sie herunter.
* Bau: Drohne `Eisennugget – Eisennugget` / `Glasscheibe Komparator Redstoneblock` / `Eisennugget – Eisennugget`,
  Fernsteuerung `Eisennugget – Eisennugget` / `Eisen Glasscheibe Eisen` / `Redstone Komparator Redstone`.

**Kampfhubschrauber** (eigenes Design, angelehnt an Apache und Tiger)
* **Fliegen:** Nach dem Einsteigen läuft der Rotor etwa 4,5 s hoch (Anzeige im HUD), erst dann hebt er ab.
  **Leertaste** steigen, **Sprinten** (Strg) sinken, nichts gedrückt = Höhe halten. **W/S** neigen nach vorn
  bzw. hinten (bis ~110 km/h vorwärts, langsam rückwärts), **A/D** drehen. In Kurven legt er sich in die
  Schräglage, beim Beschleunigen senkt sich die Nase. Das HUD zeigt Tempo und Höhe über Grund.
* **Landen:** Mit Sinkflug aufsetzen, eine harte Landung beschädigt ihn. Ohne Sprit (oder Pilot) dreht der
  Rotor im **Autorotationsflug** weiter und bremst den Fall. Kurz vor dem Boden Leertaste ziehen fängt ihn weich ab.
  **Aussteigen geht erst am Boden** („Erst landen!“) – außer du hast einen **Fallschirm** dabei: Dann springst du
  ab und öffnest ihn mit der Leertaste. Soldaten und Söldner, die in der Luft aussteigen, öffnen ihren Schirm selbst.
* **Rotor:** Laub wird vom Hauptrotor zerhäckselt, feste Blöcke beschädigen ihn. Im Tiefflug wirbelt der
  Abwind Staub bzw. Gischt auf.
* **Bordkanone 30 mm:** im Kinnturm, folgt der Maus bis 110° zur Seite und 60° nach unten, kleine
  Sprenggeschosse (10 Schuss/s, 300 an Bord).
* **70-mm-Raketen:** aus den Behältern links und rechts im Wechsel, **fest nach vorn** (nur kleiner
  Spielraum). Ist die Raketenwaffe gewählt, dreht die Nase im Flug selbst in Blickrichtung. Der Kreis im HUD
  zeigt, wohin die Raketen fliegen. 38 an Bord.
* Geschosse und Raketen übernehmen die Fluggeschwindigkeit des Hubschraubers.
* Munition: **30-mm-Patrone** (Kupfer, Schwarzpulver, TNT, Eisennugget → 48), **70-mm-Rakete**
  (TNT / Kupfer / Schwarzpulver senkrecht → 12), **Täuschkörper** (Schwarzpulver, Glowstone, Papier, Eisennugget → 8).
* Bau: `Rotorblatt ×3` / `Glasscheibe Motor Glasscheibe` / `Panzerplatte Bauplan Panzerplatte` (Bauplan
  **Panzerfahrzeuge**). Rotorblatt = 3 Eisenbarren diagonal.

**Leichter Hubschrauber AH-6** (angelehnt an den Little Bird)
* Klein, schnell und wendig: fliegt wie der Kampfhubschrauber (Leertaste/Strg steigen und sinken, W/S neigen,
  A/D drehen), läuft aber schneller hoch, beschleunigt flotter und kommt auf ~125 km/h. Dafür hält er wenig aus
  (90 Lebenspunkte, keine Panzerung) – Gewehrfeuer trifft die Besatzung durch die offenen Türen.
* **Plätze:** 2 Piloten vorn, 4 Mitfahrer auf den **Außenbänken** links und rechts – ideal, um einen Trupp
  Soldaten schnell abzusetzen. Mitfahrer können von den Bänken aus mit ihren eigenen Waffen schießen.
* **Waffen (Pilot):** Linksklick feuert, die Waffentaste wechselt.
  * **Miniguns 7,62 mm** links und rechts am Waffenträger, fest nach vorn, sehr hohe Feuerrate (1500 Schuss an Bord).
  * **70-mm-Raketen** aus den äußeren Behältern im Wechsel (wie beim Kampfhubschrauber).
* Munition: **7,62×51-Patronen** für die Miniguns, 70-mm-Raketen.
* Bau: `Rotorblatt ×3` / `Glasscheibe Motor Glasscheibe` / `Eisenblock – Eisenblock` (kein Bauplan nötig).
* Umbau: **Täuschkörperwerfer** am Heckausleger (**R**, wie beim Kampfhubschrauber).

**Kipprotor-Flugzeug V-22 Osprey** (Hubschrauber und Flugzeug in einem)
* **Hubschraubermodus** (Gondeln senkrecht): startet und landet senkrecht, schwebt und fliegt wie ein
  Hubschrauber (Leertaste/Strg steigen und sinken, W/S neigen, A/D drehen), bis ~100 km/h. Die großen Rotoren
  brauchen ein paar Sekunden zum Hochlaufen.
* **Flugzeugmodus:** In der Luft (ab **8 m** über Grund) schwenkt **H** die Triebwerksgondeln in 3 s nach vorn.
  Dann fliegt die Osprey auf ihren Flügeln wie ein Flugzeug: W/S stellen den **Schub**, sie folgt dem Blick,
  bis ~150 km/h. Wird sie zu langsam, reißt die Strömung ab. **H** schwenkt die Gondeln wieder hoch –
  vor der Landung nicht vergessen: **Gondeln vorn und Räder am Boden** zerschlagen die Rotorblätter (schwerer Schaden,
  die Gondeln gehen von selbst hoch). Das HUD zeigt Modus, Gondelwinkel und Warnungen.
* **Plätze:** 2 Piloten im Cockpit, ein **MG-Schütze an der Heckrampe** (schießt nach hinten, schaut über das MG),
  8 Soldaten auf den Bänken der Kabine.
* **Absetzen:** Am Boden öffnet **H** die **Heckrampe** – alle in der Kabine laufen hinten hinaus, Piloten und
  Schütze bleiben an Bord.
* Munition: **.50 BMG**. Bau: `Rotorblatt Motor Rotorblatt` / `Glasscheibe Eisenblock Glasscheibe` /
  `Eisenbarren Motor Eisenbarren`.

**Transporthubschrauber UH-60** (angelehnt an den Black Hawk)
* Fliegt wie der Kampfhubschrauber (Leertaste/Strg steigen und sinken, W/S neigen, A/D drehen), bis ~105 km/h.
  Die großen Schiebetüren der Kabine stehen offen.
* **Plätze:** 2 Piloten im geschützten Cockpit, ein **Türschütze** hinter dem Cockpit, 8 Soldaten auf den
  Sitzen der Kabine. Neben einem Soldaten als Pilot steigst du mit **Schleichen + Rechtsklick** (leere Hand)
  direkt als Schütze ein. Fliegst du selbst, setzt sich der erste Soldat, der zusteigt, an die Tür-MGs (vor den
  Copilotensitz) und schießt selbstständig auf eure Gegner – mal aus der linken, mal aus der rechten Tür.
* **Tür-MGs:** In jedem Schützenfenster hängt ein **M240 (7,62 mm)** an einer Lafette. Der Schütze schaut einfach
  zur Seite: nach rechts schießt das rechte MG, nach links das linke (der Schütze wechselt mit). Jedes MG schwenkt
  von schräg vorn bis schräg hinten, quer über die Nase oder das Heck geht es nicht. Kein Visier – gezielt wird
  über das MG, Leuchtspur hilft.
* **Absetzen (H):** Am Boden steigt die Kabine durch beide Seitentüren aus und steht links und rechts neben dem
  Hubschrauber.
  * **Abseilen:** Im **Schwebeflug** bis **24 Blöcke** über Grund fallen links und rechts zwei Seile bis zum Boden,
    und die Kabine rutscht daran hinunter – immer einer pro Seil, der nächste folgt kurz danach. Unten kommen alle
    unverletzt an, auch Spieler, einen Fallschirm braucht es nicht. Ist der Hubschrauber dafür zu schnell, kommt
    ein Hinweis: erst schweben. Ideal für Dächer, Wälder und enge Stellen, wo man nicht landen kann.
  * **Fallschirmsprung:** Höher oben springen alle mit Fallschirm (Soldaten haben immer einen) aus der Tür und
    öffnen ihn nach kurzem Fall; Spieler ohne **Fallschirm** im Inventar bleiben sitzen.
* Munition: **7,62×51-Patronen** (800 an Bord). Bau: `Rotorblatt ×3` / `Motor Eisenblock Motor` /
  `Glasscheibe Eisenbarren Glasscheibe`.
* Umbau: **Täuschkörperwerfer** am Heck.
* Umbau: **Täuschkörperwerfer** an den Fahrwerksverkleidungen (**R**, wie beim Kampfhubschrauber).

**Raketenwerfer (Artillerie)**
* Schau mit dem Fadenkreuz auf den Boden, wo die Raketen einschlagen sollen: Der Werfer schwenkt selbst
  dorthin und **errechnet die Rohrerhöhung** für die Entfernung (Reichweite etwa **250 Blöcke**). Der Kreis
  wird grün, sobald der Werfer gerichtet ist. Das HUD zeigt die Entfernung oder „außer Reichweite“ / „zu nah“.
* Linksklick halten: die Raketen verlassen nacheinander die **12 Rohre** (eine alle 3 Ticks) und streuen
  über das Zielgebiet. Jede Rakete hat einen großen Sprengkopf mit Splittern.
* Ist das Paket leer, lädt die Besatzung **12 s** nach (mit Ladekran 6 s). Ein teilweise leeres Paket
  wird nach einer kurzen Feuerpause aufgefüllt. Die Raketen in den Rohren sieht man am Modell.
* Nach vorn über die Kabine braucht der Werfer mindestens 9° Erhöhung, die kürzeste Entfernung ist dort
  größer. Zur Seite oder nach hinten geht es fast bis vor die Füße.
* Raketen halten die Chunks auf ihrer Flugbahn kurz aktiv und schlagen deshalb auch jenseits der
  Simulationsdistanz ein.
* Munition: **Artillerierakete** = Eisen, TNT, Eisen / Kupfer, Schwarzpulver, Kupfer → 12 (36 Raketen an Bord).
* Bau: `Werfer Werfer Werfer` / `Eisenblock Motor Eisenblock` / `Rad Bauplan Rad` (Werfer = Werfer-Block aus Vanilla,
  Bauplan **Panzerfahrzeuge**).

**Umbauten** (Bausatz in die Hand nehmen, Fahrzeug rechtsklicken; jeder ist am Modell sichtbar)
| Fahrzeug | Umbau | Wirkung |
|---|---|---|
| Geländewagen | Panzerungssatz | Türplatten, Scheibenrahmen, MG-Schild: +40 Lebenspunkte, Panzerung leicht (hält Gewehrfeuer), −30 % Explosionsschaden, schützt die Besatzung, etwas langsamer |
| Geländewagen | Granatwerfer-Lafette | Mk-19-Granatwerfer statt .50 |
| Geländewagen | Suchscheinwerfer | leuchtet die Straße aus |
| Geländewagen | Kanisterhalter | +40 l Reichweite |
| Geländewagen | Rammbügel | stärkeres Rammen, kein Unfallschaden, räumt Laub weg |
| Kampfpanzer | Reaktivpanzerung | Kacheln an Schürzen, Bug und Turm: +80 Lebenspunkte, Granaten und Raketen verlieren fast die Hälfte ihrer Wirkung, −25 % Explosionsschaden |
| Kampfpanzer | Waffenstation | fernbedientes .50-MG auf dem Turmdach als zusätzliche Waffe |
| Kampfpanzer / Schützenpanzer | Nebelwurfanlage | Nebelwände auf Knopfdruck (R) |
| Kampfpanzer / Schützenpanzer | Tarnnetz | stehend oder langsam fahrend wirst du viel später entdeckt (nach einem Schuss 5 s lang nicht) |
| Kampfpanzer | Kraftpaket | schneller und spritziger, aber durstiger |
| Schützenpanzer | Gitterpanzerung | +40 Lebenspunkte, lässt Raketen vor der Wanne zünden (nur noch 35 % Schaden), −20 % Explosionsschaden |
| Schützenpanzer | Lenkraketenwerfer | Doppelstarter am Turm, feuert Panzerabwehrlenkraketen |
| Schützenpanzer | Suchscheinwerfer | am Turm, folgt der Kanone |
| Raketenwerfer | Panzerkabine | Platten an Türen und Dach, Gitter vor den Scheiben: +60 Lebenspunkte, hält Gewehrfeuer, −25 % Explosionsschaden |
| Raketenwerfer | Feuerleitrechner | Laser-Entfernungsmesser: halbe Streuung, genaue Entfernung und Flugzeit im HUD |
| Raketenwerfer | Ladekran | Werfer doppelt so schnell nachgeladen |
| Raketenwerfer | Tarnnetz | über Kabine und Werfer |
| Raketenwerfer | Kanisterhalter | +60 l |
| Kampfhubschrauber | Cockpitpanzerung | Platten an Cockpits, Triebwerken und Bauch: +60 Lebenspunkte, Panzerung mittel (hält auch .50 BMG fast ganz ab), −20 % Explosionsschaden, etwas langsamer |
| Kampfhubschrauber | Lenkflugkörper-Starter | 4 Panzerabwehrlenkraketen an den äußeren Stationen, fliegen zum Fadenkreuz |
| Kampfhubschrauber | Wärmebildkamera | Kugel über dem Rotor: Nachtsicht für den Piloten, Lebewesen in Blickrichtung (bis ~100 Blöcke) leuchten auf |
| Kampfhubschrauber | Täuschkörperwerfer | **R** stößt Täuschkörper aus: Lenkraketen in bis zu 48 Blöcken verlieren ihr Ziel. 6 Salven, Nachladen mit Täuschkörpern |
| Kampfhubschrauber | Zusatztanks | +120 l |
| AH-6 | Täuschkörperwerfer | am Heckausleger, wie beim Kampfhubschrauber |
| V-22 Osprey | Täuschkörperwerfer | an den Fahrwerksverkleidungen, wie beim Kampfhubschrauber |
| UH-60 | Täuschkörperwerfer | am Heck, wie beim Kampfhubschrauber |
| MRAP / Fennek / Stryker / Gepard | Nebelwurfanlage | wie beim Kampfpanzer |
| MRAP | Suchscheinwerfer | auf dem Dach |
| Wiesel | Nebelwurfanlage / Tarnnetz | wie beim Kampfpanzer |
| Leopard 2A7 | Waffenstation FLW 200 | .50 BMG auf dem Turmdach (Ladeschützenseite), als zusätzliche Waffe |
| Leopard 2A7 | Nebelwurfanlage / Tarnnetz | wie beim Kampfpanzer |
| Puma | Lenkraketenwerfer | Doppelstarter links am Turm, wie beim Schützenpanzer |
| Puma | Nebelwurfanlage / Tarnnetz | wie beim Kampfpanzer |
| Fennek / Gepard | Tarnnetz | wie beim Kampfpanzer |
| Stryker MGS | Gitterpanzerung | +40 Lebenspunkte, Raketen zünden am Gitter, −20 % Explosionsschaden |
| Panzerhaubitze / M270 | Feuerleitrechner | halbe Streuung |
| Panzerhaubitze / M270 | Tarnnetz | über Wanne und Turm bzw. Werferkasten |
| M270 | Ladekran | Werferkästen doppelt so schnell nachgeladen |
| Schwerer Raketenwerfer | Feuerleitrechner | Navigationsgerät und Datenfunk auf dem Kabinendach: halber Streukreis |
| Schwerer Raketenwerfer | Tarnnetz | über Kabine und Startbehälter |
| Amphibienpanzer | Nebelwurfanlage, Suchscheinwerfer | wie bei den anderen |
| Patrouillenboot / Landungsboot | **Bootspanzerung** (Panzerplatte Eisengitter Panzerplatte / – Panzerplatte –) | Schilde an Waffe und Steuerstand: +30 bzw. +40 Lebenspunkte, leicht gepanzert, −15 % Explosionsschaden, 8 % langsamer |
| Patrouillenboot / Landungsboot | Suchscheinwerfer, Nebelwurfanlage | auf dem T-Top bzw. dem Steuerstand |

**Nachgerüstet:** Alle neueren Fahrzeuge haben jetzt wie die ersten fünf **4–5 Umbauten**. Die gemeinsamen Bausätze
wirken überall gleich (Kanisterhalter +60 l, Kraftpaket +20 % Tempo und +35 % Verbrauch, Zusatztanks +50 % Tank,
Rammbügel, Gitter- und Zusatzpanzerung, Panzerkabine, Cockpitpanzerung, Wärmebildkamera, Suchscheinwerfer):

| Fahrzeug | neu dazu |
|---|---|
| Leopard 2A7 | Zusatzpanzerung an den hinteren Schürzen (Reaktivpanzerungs-Bausatz, +60 LP), Kraftpaket |
| Puma | Gitterpanzerung, Suchscheinwerfer am Turm |
| M270 | Panzerkabine (Seitenplatten, Gitter vor den Schrägscheiben), Nebelwurfanlage |
| Schwerer Raketenwerfer | Panzerkabine, Kanisterhalter, Nebelwurfanlage auf dem Kabinendach |
| Versorgungs-LKW | Panzerkabine, Kanister an der Bordwand, Tarnnetz über der Ladung, Suchscheinwerfer, Rammbügel |
| MRAP | Gitterpanzerung, Kanister auf dem Dach, Rammbügel |
| Fennek | Kanister an den Seiten, Rammbügel |
| Stryker MGS | Tarnnetz, Suchscheinwerfer am Turm, Kanister am Heck |
| Gepard / Wiesel / Panzerhaubitze | Kraftpaket und Kanister (Panzerhaubitze: Kraftpaket und Nebelwurfanlage) |
| Amphibienpanzer | Gitterpanzerung, Tarnnetz |
| Patrouillenboot / Landungsboot | Kanister an Deck |
| AH-6 / UH-60 / V-22 | Cockpitpanzerung, Zusatztanks (beim UH-60 an Stummelflügeln), Wärmebildkamera unter dem Bug |

Jets, Drohnen, schweres MG und Mörser bleiben ohne Bausätze (Jets haben Täuschkörper eingebaut).

![Nachgerüstete Umbauten](docs/img/upgrades_later.png)

**Bau:** Motor, Räder, Panzerplatten, Kettenglieder und Kanonenrohr sind Zwischenteile.
Kampf- und Schützenpanzer brauchen den Bauplan **Panzerfahrzeuge** (beim Büchsenmacher auf Meisterstufe,
bleibt beim Craften erhalten). Wird ein Fahrzeug zerstört, bleiben Teile als Schrott zurück.

## Geländeschaden
Was ein Geschoss mit Blöcken macht, hängt von seiner Art ab (Standard: an, `terrainDamage = FULL`):

| Geschoss | Wirkung |
|---|---|
| Gewehr- und Pistolenkugeln | Glas, Eis, Glowstone; im Laub reißen sie ab und zu Blätter ab |
| 25/30-mm-Sprenggeschoss | kleine Delle in weichem Boden (Erde, Sand, Wolle) |
| 40-mm-Granate, Handgranate | kleine Mulde, Holz an der Einschlagstelle |
| RPG-7, M72, Panzerabwehrlenkrakete | Hohlladung: schmales Loch, 1–2 Blöcke tief durch Stein/Ziegel, tiefer durch Erde und Holz |
| 120 mm Wuchtgeschoss (AP) | schlägt glatt durch bis zu 4 weiche Blöcke (Holz, Erde) und fliegt weiter; Stein stoppt es |
| 120 mm HE, 70-mm-Rakete, Mörser, Artillerierakete | Krater: groß in Erde, kaum etwas in Fels; der Rand wird zu grober Erde |
| 155-mm-Granate, Fliegerbombe | noch größerer Krater |
| Taktische Rakete | ein tiefer Krater |
| Marschflugkörper (Raketensilo) | der größte Krater von allen, 15 Blöcke Radius |

Ein fester Block zwischen Explosion und Ziel schirmt ab (Deckung hinter einer Steinmauer schützt den
Boden dahinter). Nie beschädigt werden Blöcke mit Inhalt (Truhen, Öfen ...), Flüssigkeiten, unzerstörbare
Blöcke und alles im Block-Tag `modernarms:bulletproof` (Obsidian, Weinender Obsidian, verstärkter
Tiefenschiefer, Netheritblock ... per Datapack erweiterbar). Feuern Mobs (Söldner) und ist `mobGriefing`
aus, bleibt es bei leichtem Schaden. Zerstörte Blöcke droppen nur selten etwas.

## Akustik
* **Echo:** Ein Schuss oder eine Explosion im Freien hallt von Hügeln, Felswänden und großen Gebäuden zurück. Jedes
  Echo kommt **aus der Richtung** des Hangs, von dem es abprallt, und **so viel später**, wie der Umweg beim Schall
  (343 m/s) dauert. In einem Tal rollen mehrere Echos nach, auf flachem, offenem Land kaum eines. Hohe Wände werfen
  mehr zurück als kleine Hügel; auch ferne Schüsse hallen so nach.
* **Hall in Räumen:** In Hallen, Bunkern, Höhlen und Gebäuden (Dach und Wände ringsum) dröhnt ein Schuss – in kleinen
  Räumen kurz und hart, in großen Hallen tief und lang.
* **Durch Wände:** Steht eine Wand zwischen dir und dem Schützen, hörst du den Schuss dumpf (Untertitel „Schuss
  hinter der Wand“).
* **Vorbeifliegende Kugeln:** Gewehrkugeln sind schneller als der Schall und **knallen** scharf, wenn sie bis zu fünf
  Blöcke an dir vorbeifliegen; langsamere (Pistolen, schallgedämpfte Unterschallmunition) **zischen** nur, und das
  erst ganz nah.
* Alles wird auf deinem Rechner aus den Blöcken rings um den Schall berechnet, nichts geht übers Netz. Abschaltbar
  (clientseitig): `acoustics`.

## Rezept-Anzeige (JEI und EMI)
Ist **JEI** oder **EMI** installiert (beides optional), zeigen sie neben den normalen Rezepten:
* **Waffenwerkbank: Aufsätze** – für jede Waffe, was an Optik, Mündung, Unterlauf, Magazin und Seitenschiene passt.
* **Wiederladepresse** – Hülsen, Schwarzpulver und Eisennuggets ergeben einen Satz Patronen, je Kaliber.
* **Raffinerie** – Biomasse und dichte Biomasse zu Diesel (mit Hitze).
* **Baupläne** – bei jedem Rezept, das einen Bauplan braucht, steht der Bauplan daneben; schaut man sich bei einem
  Bauplan die Verwendungen an, sieht man alles, was er freischaltet.
* **Beschreibungen** für Dinge, die man nicht baut: Schlüsselkarte, Geheimakte, Notstromaggregat, Zettel zum
  Waffenlager, Baupläne, Fahrzeuge (Bau in der Fahrzeughalle), Hülsen, Stützpunkt- und Außenposten-Planer.

  ![JEI: Aufsätze an der Waffenwerkbank](docs/img/jei_gunsmith.png) ![JEI: Wiederladepresse](docs/img/jei_press.png)
  ![JEI: Raffinerie](docs/img/jei_refinery.png) ![JEI: Rezept mit Bauplan](docs/img/jei_blueprint.png)
  ![JEI: Beschreibung der Schlüsselkarte](docs/img/jei_info.png) ![EMI: Aufsätze](docs/img/emi_gunsmith.png)

## Kompatibilität mit Performance-Mods

Getestet mit NeoForge 21.1.268 für Minecraft 1.21.1 (alle automatischen Tests plus die Bildszenen):

| Mod | Ergebnis |
|---|---|
| Sodium 0.8.14 | läuft, alles wird gerendert |
| Iris 1.8.14 (mit Sodium) | läuft |
| Embeddium 1.0.15 | läuft |
| Lithium 0.15.4 | läuft |
| FerriteCore 7.0.3 | läuft |
| ModernFix 5.28 | läuft |
| EntityCulling 1.12.2 | läuft, Fahrzeuge und Flugzeuge verschwinden nicht zu früh |
| ImmediatelyFast 1.6.15 | läuft |
| BadOptimizations 3.0.1 | läuft |
| Noisium 2.3.0 | läuft |
| C2ME 0.4.0 (alpha) | läuft (Server) |
| Clumps | läuft |

Sodium, Embeddium und Rubidium übernehmen das Chunk-Rendering selbst. Bei ihnen schaltet Modern Arms seinen eigenen
Rendering-Eingriff ab, der die Sicht auf die Gegend um eine weit entfernte Drohne ausrichtet. Diese Mods richten sich
ohnehin nach der Kamera. Früher stürzte das Spiel mit Sodium direkt beim Start ab.

Die Leistung wurde mit einem großen Gefecht gemessen (20 Söldner gegen 20 Soldaten zwischen acht Fahrzeugen, Szene
`battle`):

- Der Server brauchte im Schnitt etwa 9 ms pro Tick. Das liegt weit unter der Grenze von 50 ms, mit und ohne Mods.
- Die Mods bringen dort keinen messbaren Unterschied.
- Wie viel FPS Sodium bringt, ließ sich hier nicht messen: Die Testumgebung hat keine Grafikkarte und rendert in Software.
  Auf echter Hardware gibt es keinen Grund, warum es weniger bringen sollte als sonst.

Bei diesen Messungen fiel ein Fehler auf, der Einzelspieler mit Drohne stark ausbremste: Server und Client
gerieten sich in die Quere, und der Server schickte dem Client das ganze Gelände um die Drohne fast jeden Tick neu,
etwa 100 Chunks pro Tick. Der Client baute es deshalb ständig neu auf. Jetzt kommt jeder Chunk nur noch einmal an,
im Messflug etwa 32-mal weniger Daten, und das Gelände ist bis zum Rand der Sicht vollständig.

Ein Profil des großen Gefechts zeigte außerdem, dass etwa 12 % der Server-Zeit in den Schusslärm flossen: Jeder Schuss
ließ jeden untätigen Gegner in Hörweite sofort einen neuen Weg berechnen. Jetzt sucht jeder Gegner höchstens zweimal
pro Sekunde einen Weg, und Schüsse, die fast vom selben Ort kommen, verlängern nur die Suche. Die Gegner reagieren
genauso. Im Messgefecht fiel die Server-Zeit von etwa 8–9 auf etwa 6 ms pro Tick.

Empfehlung: Sodium (oder Embeddium), Lithium, FerriteCore, ModernFix und EntityCulling können bedenkenlos mitlaufen.

## Mehrspieler
* Es gibt **eine Basis pro Welt**, die allen gehört: Jeder darf am Lagetisch bauen (bezahlt selbst bzw. aus dem
  gemeinsamen Nachschublager), Wachen aufstellen und Aufträge annehmen. Den Lohn eines Auftrags bekommt, wer ihn
  angenommen hat; helfen dürfen alle.
* **Angriffe** an/aus und ihre Stärke stellt nur ein **Operator** (oder der Besitzer einer Einzelspielerwelt) ein.
* **Außenposten:** Was ein Außenposten schickt, stellt nur ein, **wer ihn gegründet hat** (oder ein Operator); den
  Wiedereinstieg kann jeder für sich wählen. Meldungen des Postens (Wachen, Stellungen) gehen an seinen Gründer.
* **Soldaten** hören nur auf ihren Kommandeur; die Wachen der Außenposten, die Soldaten der Aufträge und die Miliz der
  verbündeten Dörfer auf niemanden.
* **Dienstbuch und Leitfaden** führt jeder Spieler für sich. Ein Kommandeur zählt für den, der ihn ausschaltet (oder
  alle in 64 Blöcken); die Miliz eines Dorfes gehört dem, der es gehalten hat, die besseren Preise gelten für alle.
  Die festen Stellungen schießen nie auf Spieler.

## Konfiguration

### Menü „Schwierigkeit & Spielregeln“
Im **Spielmenü (Esc)** gibt es unter den normalen Knöpfen **„Modern Arms: Schwierigkeit“** – dasselbe Menü öffnet
**Mods → Modern Arms → Konfiguration** im Hauptmenü und, wenn du sie in der Steuerung belegst, die Taste
„Schwierigkeit & Spielregeln“ (ab Werk ohne Taste).

![Knopf im Spielmenü](docs/img/settings_pause.png) ![Seite Kampf](docs/img/settings_combat.png)

* **Oben die Schwierigkeit:** *Entspannt*, *Normal*, *Schwer* oder *Eigene*. Ein Klick setzt alle Werte, die zur
  Schwierigkeit gehören, sofort im Menü – sie stehen in **Gold**. Änderst du einen goldenen Wert von Hand, springt die
  Schwierigkeit auf *Eigene*.
* **Sechs Seiten** mit allen Spielregeln der Mod, je ein Schieberegler (Faktoren, Prozent, Tage, Minuten, Blöcke)
  oder Schalter:
  * **Kampf:** dein Schaden, Schaden der Gegner, Schaden deiner Soldaten, Kopftreffer, Blutungen, Geländeschaden, Glas,
    Lärm und Hörweite, Flankieren
  * **Gegner:** Söldner, Dorfüberfälle und ihre Wahrscheinlichkeit, Angriffe auf die Basis (Abstand, Stärke), neue
    Lager, Kommandeure, Feindstellungen entdecken
  * **Basis:** Soldaten pro Spieler, Verwundete, keine Monster, Verteidigung gegen Monster, Pioniere, Außenposten,
    Aufklärung, Tagesablauf, Lautsprecher
  * **Ressourcen:** **Baukosten** (Basis, Außenposten, Fahrzeugwerkstatt; 0 = kostenlos), **Lohn für Aufträge**,
    **Handelspreise** (Waffenhändler, Quartiermeister), **Spritverbrauch** als Faktor, Sprit an/aus, unendlich
    Munition, Diesel und Munition der Basis, Nachschub, Versorgungsabwürfe, Waffenlager, Waffenhändler
  * **Nationen:** an/aus, Angriffe im Krieg (Abstand, Stärke), Hilfe von Verbündeten, Gefechte untereinander,
    Wiederaufbau, Wachstum, Entfernung
  * **Welt:** verbündete Dörfer, Ereignisse, Wetter, Wracks, Tiere, Leitfaden, Funksprüche
* Neben jedem Wert setzt **↺** ihn auf den Standard zurück, **„Seite: Standard“** die ganze Seite; geänderte, noch
  nicht gespeicherte Werte haben einen Punkt davor. Beim Darüberfahren erklärt ein Hinweis jeden Wert.
* **„Anzeige …“** öffnet die vollständige Liste, auch mit den Einstellungen nur für deinen Bildschirm (Arme,
  Wetter-Darstellung, Akustik).
* **Speichern** schreibt alles in die Datei und gilt sofort. In einer Welt kommen die Werte vom Server: ändern darf sie
  nur ein **Operator** oder der Besitzer der Einzelspielerwelt – alle anderen sehen sie nur.

![Seite Gegner](docs/img/settings_enemies.png) ![Entspannt gewählt, Seite Ressourcen](docs/img/settings_relaxed.png)

### Die Datei
Alles im Menü steht auch in der Datei `config/modernarms-common.toml`:
* `damageMultiplier`: globaler Schadensfaktor (Standard 1.0)
* `headshots`: Kopftreffer an/aus
* `bulletsBreakGlass`: Kugeln zerbrechen Glas
* `creativeInfiniteAmmo`: im Kreativmodus ohne Munition nachladen
* `terrainDamage`: Geländeschaden `FULL` (Standard), `LIGHT` (nur Glas, Laub, Pflanzen) oder `OFF`
* `mercenaryDamageMultiplier`: Schadensfaktor für die Waffen der Gegner (Söldner und Großmächte), auch ihrer Fahrzeuge und
  Geschütze (Standard 0.6)
* `mercenarySpawns`: Söldner spawnen natürlich (Standard an)
* `gunshotNoise`: Schüsse locken Monster an (Standard an), `noiseRangeMultiplier`: Reichweite dafür
* `bleeding`: Treffer können Spieler bluten lassen (Standard an)
* `soldierLimit`: Soldaten pro Spieler (Standard 8), `soldierDamageMultiplier`: Schadensfaktor ihrer Waffen (Standard 1.0)
* `infiniteAmmo`: unendlich Munition auch im Überlebensmodus (Standard aus)
* `vehicleFuel`: Fahrzeuge verbrauchen Treibstoff (Standard an; aus = Tank bleibt immer voll)
* `woundedSoldiers`: schwer getroffene Soldaten gehen verwundet zu Boden und werden geborgen (Standard an; aus = sie fallen sofort)
* `flanking`: Soldaten und Söldner umgehen Gegner in Deckung seitlich (Standard an)
* `mercenaryRaids` / `raidChance`: Söldnerüberfälle auf Dörfer und ihre Wahrscheinlichkeit
* `supplyDrops` / `supplyDropDays`: Versorgungsabwürfe und Tage dazwischen
* `baseAttacks` / `baseAttackDays` / `baseAttackStrength`: Angriffe auf die eigene Basis, Tage dazwischen (Standard 3)
  und Stärke `LIGHT`, `NORMAL` (Standard), `HEAVY`, `EXTREME` – auch am Lagetisch umschaltbar
* `noMonstersInBase`: keine Monster-Spawns auf dem Gelände der Basis (Standard an)
* `defenseMonsters`: die festen Stellungen schießen auch ohne Alarm auf Monster vor der Basis (Standard an)
* `outposts`: wie viele Außenposten es geben darf (Standard 4, 0 = keine), `outpostSupply`: ihre Nachschubfahrten (Standard an),
  `outpostDefense`: ihre MG-Stellungen und Wachen (Standard an)
* `difficultyPreset`: **Schwierigkeit** – `RELAXED` (entspannt), `NORMAL` oder `HARD` (hart) setzt die mit
  [preset] markierten Werte passend: Söldnerschaden (0,4 / 0,6 / 0,9), Dorfüberfälle (2 / 4 / 8 %), Tage zwischen
  Angriffen auf die Basis (5 / 3 / 2) und ihre Stärke (leicht / normal / schwer), Tage zwischen neuen Lagern
  (5 / 3 / 2), Tage zwischen Versorgungsabwürfen (1 / 2 / 3), Soldaten (12 / 8 / 6), Soldatenschaden
  (1,2 / 1,0 / 0,8), Tage zwischen Kommandeuren (6 / 4 / 3), Bluten (aus / an / an), Baukosten (0,75 / 1,0 / 1,25)
  und Lohn für Aufträge (1,25 / 1,0 / 0,8). `CUSTOM` (Standard) lässt alles, wie du es einzeln einstellst.
  Wählbar auch oben im Menü „Schwierigkeit & Spielregeln“.
* `buildCostMultiplier`: Faktor für die Baukosten von Basis, Außenposten und Fahrzeugwerkstatt (Standard 1.0, 0 = kostenlos)
* `missionRewardMultiplier`: Faktor für den Lohn der Aufträge (Standard 1.0)
* `tradePriceMultiplier`: Faktor für die Preise des Waffenhändlers und der Quartiermeister der Nationen (Standard 1.0)
* `fuelUseMultiplier`: Faktor für den Spritverbrauch der Fahrzeuge (Standard 1.0, 0 = kein Verbrauch)
* `radioCalls`: Meldungen von Basis, Außenposten und Aufträgen als **Funkspruch** – mit „[Funk]“ davor und einem
  kurzen Funkton (dringend mit drei Pieptönen bei Angriffen und Verlusten) nur für dich (Standard an)
* `newCamps` / `newCampDays`: neue Söldnerlager und wie viele Tage im Schnitt dazwischen liegen (Standard an, 3)
* `recon`: Aufklärung – 500 Blöcke um die Basis, 250 um jeden Außenposten auf die Karte, Feindstellungen darin (Standard an)
* `mapDiscovery`: Lager, Checkpoints, Bunker und Stützpunkte kommen erst auf die Karte, wenn man in die Nähe kam (Standard an;
  aus = Stützpunkte erscheinen, sobald ihr Gelände geladen ist, der Rest gar nicht)
* `villageAllies`: verteidigte Dörfer werden Verbündete – Miliz, Preise, Meldungen, Karte (Standard an)
* `commanders` / `commanderDays`: Söldner-Kommandeure und wie viele Tage im Schnitt dazwischen liegen (Standard an, 4)
* `guide`: der Einsteiger-Leitfaden oben links (Standard an)
* `weather`: Sandstürme behindern Drohnen, nachts Lagerfeuer und weitere Runden der Söldner (Standard an)
* `caches`: Zettel führen zu vergrabenen Waffenlagern (Standard an)
* `worldEvents` / `worldEventMinutes`: Ereignisse unterwegs und wie viele Minuten im Schnitt dazwischen liegen (Standard an, 25)
* `wrecks`: Wracks mit Beute auf dem Meeresgrund (Standard an)
* `nations` / `nationDistance` / `nationGrowthDays`: die drei Großmächte, wie weit ihre Basen vom Spawn stehen, Tage pro Ausbaustufe (Standard an, 1500, 2)
* `dealer` / `dealerDays`: der fahrende Waffenhändler am Haupttor und wie viele Tage etwa zwischen zwei Besuchen liegen (Standard an, 4)
* `baseLife`: Tagesablauf der Soldaten in der Basis mit Durchsagen und Wachwechsel (Standard an)
* `baseRadio`: Lautsprecher an den Lichtmasten mit Musik (Standard an)
* `wildlife`: Tiere fliehen vor Schüssen, Vögel fliegen auf (Standard an)

Die Militärstrukturen lassen sich per Datapack abschalten (eigene `worldgen/structure_set/*.json` mit
leerer Biomliste in `tags/worldgen/biome/has_structure/*.json`).

`config/modernarms-client.toml`:
* `armsMode`: `HIDE_WHEN_AIMING` (beim Zielen nur die Waffe, Standard) oder `ALWAYS` (Arme immer sichtbar)
* `atmosphere`: Morgennebel, Sandsturm-Optik und die Taschenlampen der Söldner (Standard an)
* `tracks`: Fußabdrücke und Reifenspuren (Standard an)
* `acoustics`: Echo, Hall in Räumen, dumpfe Schüsse hinter Wänden (Standard an)

## Fortschritte
Ein eigener Tab „Modern Arms“ mit 37 Fortschritten:
* **Waffen:** Waffenwerkbank → erste Waffe → Bauplan → Sturmgewehr → Barrett; erster Abschuss → Kopfschuss →
  Schuss über 150 Blöcke; Schutzausrüstung → Sanitäter; Handel mit dem Büchsenmacher → beim **Waffenhändler** gekauft →
  ein **ganzes Fahrzeug** vom Händler.
* **Basis:** **Stützpunkt gegründet** → Soldat angeworben, **Außenposten** errichtet, **Angriff abgewehrt**,
  **Marschflugkörper gestartet**, erster Auftrag → zehn Aufträge, drei Aufklärungspunkte.
* **Im Feld:** Söldner besiegt → Militärstruktur betreten → alle drei gefunden, Stützpunkt eingenommen, Flaggenpunkt;
  **Kommandeur** ausgeschaltet, **verbündetes Dorf**, **Waffenlager** gefunden, drei **Ereignisse** erledigt.
* **Anlagen und Meer:** **verlassene Anlage** betreten → **Tresor** geöffnet → **Geheimakte** gelesen, alle drei
  Anlagentypen; **Froschmann** (Maske, Flasche, Flossen) → **Wrack** geplündert.

  ![Fortschritte als Meldung](docs/img/advancement_toasts.png)

## Waffenwerte per Datapack
Alle Werte jeder Waffe liegen als JSON in `data/modernarms/modernarms_guns/<waffe>.json`
(z. B. `m4a1.json`). Ein Datapack kann sie überschreiben, auch nur einzelne Felder:

```json
// data/modernarms/modernarms_guns/m4a1.json in deinem Datapack
{ "damage": 7.0, "rpm": 750, "magazine": 30 }
```

Felder: `damage`, `rpm`, `magazine`, `fire_modes`, `muzzle_velocity`, `recoil_vertical`,
`recoil_horizontal`, `hip_spread`, `ads_spread`, `reload_ticks`, `empty_reload_extra_ticks`,
`effective_range`, `pellets`, `headshot_multiplier`, `armor_penetration`, `ads_zoom`, `aim_ticks`,
`attachment_slots`, `sound_volume`, `knockback`. Werte werden auf sinnvolle Bereiche begrenzt,
`/reload` wendet Änderungen sofort an und die Werte werden an alle Spieler übertragen.

## Assets neu erzeugen
Modelle, Texturen, Sounds, Rezepte und Sprachdateien werden per Skript erzeugt (Python 3 mit
Pillow, numpy, scipy, ffmpeg). Reihenfolge:
```
python3 tools/gen_models.py        # 3D-Waffenmodelle, Aufsätze, Texturen, ADS- und Arm-Daten
python3 tools/gen_sounds.py        # Grund-Sounds (synthetisch, z. B. Granate, UI)
python3 tools/fetch_sounds.py      # lädt die CC0-Originalaufnahmen nach tools/sounds_src/
python3 tools/gen_sounds_real.py   # schneidet/mischt daraus die echten Waffensounds + Fern-Sounds
python3 tools/gen_gunsmith.py      # Waffenwerkbank: Block, Texturen, GUI
python3 tools/gen_mercenary.py     # Söldner-Skin
python3 tools/gen_items.py         # Baupläne, Sandsäcke, Schutzausrüstung, Sanität, Büchsenmacher-Kleidung
python3 tools/gen_reloading.py     # Hülsen-Symbole, Wiederladepresse (Block, Texturen)
python3 tools/gen_structures.py    # Söldnerlager, Checkpoint, Bunker (NBT + Worldgen-JSON)
python3 tools/gen_radio_sound.py   # Funksprüche (lang, kurz, dringend)
python3 tools/gen_manual_images.py # Bilder des Feldhandbuchs aus docs/img
python3 tools/gen_data.py          # Rezepte, Sprachdateien, Loot, Spawns, Fortschritte, sounds.json
```
Die Modelle sind normale Vanilla-JSON-Modelle und lassen sich in Blockbench öffnen und weiter verfeinern.

## Sound-Credits
Alle Originalaufnahmen stammen von freesound.org und sind CC0 bzw. Public Domain
(Aufnahmen von US-Regierungsvideos). Die vollständige Liste mit Autoren und Links steht in
[`tools/sounds_src/CREDITS.md`](tools/sounds_src/CREDITS.md). Danke an areniporgen, cheesepuff,
AugustSandberg, mahecic, qubodup, barryshamir, straget, klangfabrik, jackthemurray, TotallyPhilip,
Zott820, vabadus, craigsmith, modusmogulus und loganzsound.

## Stationäre Waffen
Werden wie Fahrzeuge auf den Boden gesetzt (Rechtsklick auf einen Block) und mit Schleichen + leerer Hand
samt Munition wieder eingepackt. Kein Motor, kein Treibstoff. Du setzt dich mit Rechtsklick dahinter, die
Waffe schwenkt mit deinem Blick und **du rutschst mit**: der Schütze bleibt immer hinter dem Rohr. Die Kamera
bleibt in der Ego-Ansicht (über Kimme und Korn).

| Waffe | Leben | Munition | Eigenschaften |
|---|---|---|---|
| **Schweres MG (Dreibein)** | 50 | .50 BMG (400 Schuss geladen) | Browning .50 auf niedrigem Dreibein, schwenkt 12°/Tick, +30° / −15° Höhenrichtung, Leuchtspur jede 4. Patrone |
| **81-mm-Mörser** | 40 | Spreng-, Nebel- und Leuchtgranaten (je 16) | Steilfeuer zwischen 45° und 85°, Reichweite etwa **15–110 Blöcke**, eine Granate alle 3 s |

**Mörser**
* Schau auf den Punkt, wo die Granate einschlagen soll: das Rohr dreht sich dorthin und **stellt die Erhöhung
  selbst ein** (je näher das Ziel, desto steiler). Das HUD zeigt Entfernung und Flugzeit, „zu nah“ unter
  ~15 Blöcken und „außer Reichweite“ über ~110. Der Kreis wird grün, sobald das Rohr gerichtet ist.
* Ein Linksklick = eine Granate; die Besatzung braucht 3 s bis zur nächsten. Die Granate fliegt etwa 3–5 s und
  **pfeift im Anflug** am Einschlagsort (gut zu hören für alle, die dort stehen). Splitterwirkung wie eine
  große Handgranate.
* Das Zweibein bleibt aufrecht stehen und verlängert die Beine mit der Rohrerhöhung.
* **V** wechselt die Granate (gleiche Flugbahn, gleiche Feuerleitung):
  * **Nebel**: eine breite Nebelwand aus fünf Wolken am Einschlagsort, Monster verlieren dahinter ihr Ziel.
  * **Leucht**: zerlegt sich etwa 30 Blöcke über dem Boden, der Leuchtkörper sinkt am Fallschirm langsam herab
    (rund 30 s) und erhellt einen Kreis von gut 40 Blöcken Durchmesser.
* Munition: **Mörsergranate** = TNT / Kupfer, Schwarzpulver, Kupfer / Eisennugget → 8. Liegt auch in großen
  Waffenkisten.
* **Nebelgranate** = Nebelwurfkörper / Kupfer, Schwarzpulver, Kupfer / Eisennugget → 8.
* **Leuchtgranate** = Faden, Glowstonestaub, Faden / Kupfer, Schwarzpulver, Kupfer / Eisennugget → 8.

**Bau**
* Schweres MG: `Verschluss Schwerer Lauf Schwerer Lauf` / `Eisen Bauplan Eisen` / `Eisen _ Eisen` (Bauplan **MG**).
* Mörser: `Eisen Schwerer Lauf Eisen` / `_ Schwerer Lauf _` / `Wägeplatte Bauplan Wägeplatte`
  (schwere Wägeplatte, Bauplan **Werfer**).

## Automatische Tests (Entwicklung)
* `./gradlew runGameTestServer -Preport=true` – zusätzlich der **Fahrzeugtest**: wie viele Treffer jeder Waffe der Gegner jedes eigene Fahrzeug aushält (Tabelle in `docs/FAHRZEUGTEST.md`)
* `./gradlew runGameTestServer` – 265 Spieltests (Schaden, Rüstung, AP, Kopftreffer, Aufsätze, Werkbank,
  Granaten, Söldner, Soldaten, Lärm, Baupläne, Büchsenmacher, Strukturen, Schutzausrüstung, Blutung,
  Fortschritte, Datapack-Werte …).
* `./gradlew runClientTest` startet eine Testwelt und macht Screenshots aller Waffen (Hüfte, Zielen,
  Third-Person, Aufsätze, Nachladeanimation, Werkbank, Granaten, Söldner, Inventar) und führt einen
  Schusstest durch. `-Parms=true` testet nur Arme/Nachladen, `-Pscene=structures` erzeugt eine
  normale Welt und fotografiert die generierten Militärstrukturen (`-Pscene=base` nur den Söldnerstützpunkt, als Stufe 3 geweckt, mit besetzten Waffen, Patrouille, Hubschrauber und Einnahme), `-Pscene=flag` den Flaggenmast, `-Pscene=dronefar` einen Drohnenflug über 1000 Blöcke, `-Pscene=milmap` die Militärkarte, `-Pscene=gear` die Schutzausrüstung,
  `-Pscene=emplacements` MG-Dreibein und Mörser (inkl. Feuerauftrag), `-Pscene=mapview` Artilleriesicht als Fahrer, `-Pscene=artyview` Artilleriesicht mit Streuellipse, blockierter Flugbahn und Steilfeuer, Direktsicht, Mörser, `-Pscene=drivers` Fahrersicht mit Richtschütze an Bord,
  `-Pscene=abilities` Schleppen, Wärmebild und Leuchtgranate bei Nacht,
  `-Pscene=fob` gründet einen Stützpunkt mit dem Planer (Vorschau, Planieren, Aufbau) und fotografiert ihn (`fob-<x>,<z>` an anderer Stelle), `-Pscene=soldiers` Kaserne, Anwerbe-Menü, Gefecht und Soldat am Jeep-MG,
  `-Pscene=stage3` MP5SD (neben der MP5) und M110 in Hand, Visier und beim Nachladen, `-Pscene=crouch` geduckte Söldner unter Beschuss, `-Pscene=smoke` Rauchgranate verdeckt einen Söldner, `-Pscene=crate` Munitionskisten, `-Pscene=supplytruck` Versorgungs-LKW mit offener Ladung, `-Pscene=parachute` Absprung mit Fallschirm und Söldner, die aus einem Hubschrauber springen, `-Pscene=explosives` Panzerminen, C4 an Mauer und Panzer, Funkzünder und eine Mine unter dem Panzer, `-Pscene=infantry` hinter Deckung, um die Ecke lehnen, liegen und niedergehalten werden, `-Pscene=soldierai` ein verwundeter Soldat wird vom Sanitäter aus der Schusslinie gezogen und verbunden, `-Pscene=gallery` jedes Fahrzeug aus sechs Blickwinkeln (vorn, Seite, hinten, frontal, oben, vom Fahrersitz; `-Pscene=gallery-TANK,JEEP` nur die genannten, `HELICOPTER+` mit allen Upgrades; Flugzeuge mit Pilot), `-Pscene=config` das Einstellungsmenü,
  `-Pscene=atmosphere` Kondensstreifen und Flügelspitzendampf, Positionslichter und Cockpit bei Nacht, Brandspuren,
  `-Pscene=manual` das Feldhandbuch (im Inventar nach dem ersten Betreten, fünf Kapitel),
  `-Pscene=roles` Panzerabwehr, Pionier und Funker: RPG gegen einen Feind-Jeep, Reparatur und Mörserfeuer,
  `-Pscene=crew` ein Soldat fährt den Jeep und fliegt den Hubschrauber, du als Schütze mit G-Befehlen und Platztausch,
  `-Pscene=groundvehicles` MRAP, Fennek, Stryker und Gepard mit Umbauten, Radar und Flak,
  `-Pscene=groundvehicles2` Panzerhaubitze, M270 und der Amphibienpanzer auf einem See,
  `-Pscene=osprey` die V-22: Rampe mit absitzenden Soldaten, Steigflug, Gondeln schwenken, Flugzeugmodus und Cockpit,
  `-Pscene=littlebird` der AH-6 mit Soldaten auf den Bänken, Minigun- und Raketenfeuer und Cockpit,
  `-Pscene=transportheli` der UH-60: du als Türschütze links und rechts, Feuer, Blick nach vorn, ein zweiter, der seine Soldaten abseilt, und ein dritter, der sie am Fallschirm absetzt,
  `-Pscene=missile` der schwere Raketenwerfer: Behälter aufrichten, Start und Einschlag 300 Blöcke weiter,
  `-Pscene=boats` Patrouillenboot in voller Fahrt und Landungsboot mit Bugrampe am Strand,
  `-Pscene=fpv` die FPV-Drohne: Startplatz, Flug, Markieren, Gebietsscan über einem Söldnerposten, Wärmebild,
  `-Pscene=drone` Bodenstation, Drohnenkamera mit HUD, Zoom, Wärmebild und Hellfire-Angriff,
  `-Pscene=jets` Startbahn, F-35 im Flug mit Nachbrenner und Raketenabschuss, A-10 mit Bombenvisier und GAU-8,
  `-Pscene=jets2` Eurofighter und B-21 (am Boden, im Flug, Bombenteppich), `-Pscene=explosions` Explosionen
  von 40-mm-Granate bis Fliegerbombe, `-Pscene=gunship` AC-130 am Boden, Cockpit, Autopilot-Kreis und Feuer
  auf eine Panzerkolonne, `-Pscene=povs` die Ego-Sicht aus Schützenpanzer, MRAP, LKW, M270, AAV, Jeep, A-10,
  AC-130, Kampfhubschrauber, F-35, Eurofighter und B-21 (Luftfahrzeuge auch mit Blick nach unten) sowie den F5-Wechsel,
  `-Pscene=cockpits` die Cockpitverglasung von B-21 und AC-130 aus der Nähe,
  `-Pscene=sizes` alle Luftfahrzeuge neben Jeep, Schützenpanzer und Kampfpanzer (von der Seite und von oben), `-Pscene=reload` Wiederladepresse, Hülsenhaufen und Pressen,
  `-Pscene=sights` die Ego-Sicht jedes Fahrzeugs mit eigener Turmsicht (inkl. Zoom und Turmschwenk),
  `-Pscene=defense` die festen Stellungen im Gefecht, `-Pscene=silo` das Raketensilo: Vorfeld, Leitstand, Startpult,
  der Start mit offenem Deckel, der Flug und der Einschlag 450 Blöcke weiter, `-Pscene=showroom` das Fahrzeug-Terminal
  mit 3D-Vorschau und Konfigurator, ein Gebäude als Hologramm, die Waffenwerkbank und das Aufsatz-Schnellmenü, `-Pscene=outposts` zwei
  Außenposten (von oben, Zufahrt mit MG, Wachturm, Halle, Landeplatz, Sanitätsecke, Funk-Menü), eine Nachschubfahrt, die Karte mit Basis, Außenposten und Lager und den Weg dorthin, `-Pscene=polish` den Lagetisch mit allen Reitern,
  die neuen Aufträge (Konvoi am Tor, unterwegs, Hinterhalt; Abwurf aus dem Hubschrauber; die erste Welle am Dorf),
  ein neues Söldnerlager und das Feldhandbuch mit Bildern, `-Pscene=depth` Leitfaden und verbündetes Dorf mit Miliz,
  das Dienstbuch, einen Kommandeur mit Leibwache, die Karte mit Kommandeur-Kreis und Aufklärungspunkt, ein Söldnerlager
  bei Nacht, Morgennebel und einen Sandsturm, `-Pscene=field` den Tagesablauf in der Basis (Antreten, Essen, Schießstand,
  Stockbetten), einen Lautsprecher mit Durchsage, einen Flugzeugabsturz, ein Waffenlager, Spuren im Sand, auffliegende
  Vögel, ein Wrack unter Wasser und die Karte, `-Pscene=ruins` die drei verlassenen Anlagen (außen, Aggregat,
  Tresor, Silo), den Waffenhändler mit seinem Angebot und eingerichtetes Gefechtszelt, `-Pscene=viewers -Pjei=true` (oder
  `-Pemi=true`) die Seiten in JEI bzw. EMI und die Fortschritte, `-Pscene=nations` die drei Nationenbasen
  (aus der Luft und am Tor), Fahrzeughalle und Landeplätze des Ostblocks, Diplomatie, Handel, die Karte und die
  Einnahme des Hauptquartiers, `-Pscene=nationfight` einen Trupp, der auf dich anrückt, die Hilfe des Verbündeten
  und ein Gefecht zweier Mächte,
  `-Pscene=nationvehicles` die Fahrzeuge der drei Mächte, `-Pscene=helistand` den Wartungsstand an den Landeplätzen.
