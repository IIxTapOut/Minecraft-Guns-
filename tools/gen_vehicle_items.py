#!/usr/bin/env python3
"""Item icons for vehicles and their kits, and the refinery block (model, blockstates, textures)."""
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

OL, OD, OLL = gi.OLIVE, gi.OLIVE_D, gi.OLIVE_L
ST, SD, SL = (120, 124, 128), (62, 64, 68), (168, 172, 176)
BK, RB = (34, 34, 36), (58, 58, 60)
RED, RD = (168, 40, 30), (112, 26, 20)
BR, YL = (150, 104, 48), (230, 196, 70)

ICONS = {
    'jerry_can': ([
        "................",
        "....##.###......",
        "...#HH#HHH#.....",
        "...#H##HH#S#....",
        "..#OOOOOOOOO#...",
        "..#OLLOOOLLO#...",
        "..#OLOLOLOLO#...",
        "..#OOLOOOLOO#...",
        "..#OOOLOLOOO#...",
        "..#OOLOOOLOO#...",
        "..#OLOLOLOLO#...",
        "..#OLLOOOLLO#...",
        "..#OOOOOOOOO#...",
        "..#DDDDDDDDD#...",
        "...#########....",
        "................"], {'#': OD, 'O': OL, 'L': OLL, 'D': (60, 64, 36), 'H': SD, 'S': ST}),
    'toolkit': ([
        "................",
        "..........##....",
        ".........#SS#...",
        "........#SS.....",
        "........#S#..#..",
        ".......#SS####..",
        "......#SS#SSS#..",
        ".....#SS#.###...",
        "....#SS#........",
        "...RRS#.........",
        "..RRR#..........",
        ".RRRR...........",
        ".RRR............",
        "..R.............",
        "................",
        "................"], {'#': SD, 'S': SL, 'R': RED}),
    'engine': ([
        "................",
        "....#..#..#.....",
        "...#S##S##S#....",
        "..#SSSSSSSSS#...",
        "..#SDSDSDSDS#.##",
        "..#SSSSSSSSS##B#",
        ".##SSSSSSSSS#BB#",
        "#BB#DDDDDDDD#BB#",
        "#BB#SSSSSSSS##B#",
        ".##SSDDSSDDSS###",
        "..#SSSSSSSSSS#..",
        "..#SSSSSSSSSS#..",
        "..#DDDDDDDDDD#..",
        "..############..",
        "...#.......#....",
        "................"], {'#': SD, 'S': ST, 'D': (88, 90, 94), 'B': BK}),
    'wheel': ([
        "................",
        ".....######.....",
        "...##TTTTTT##...",
        "..#TT######TT#..",
        ".#T##OOOOOO##T#.",
        ".#T#OOLLLLOO#T#.",
        "#T#OOLOOOOLOO#T#",
        "#T#OLOO##OOLO#T#",
        "#T#OLOO##OOLO#T#",
        "#T#OOLOOOOLOO#T#",
        ".#T#OOLLLLOO#T#.",
        ".#T##OOOOOO##T#.",
        "..#TT######TT#..",
        "...##TTTTTT##...",
        ".....######.....",
        "................"], {'#': BK, 'T': RB, 'O': OL, 'L': OLL}),
    'armor_plate': ([
        "................",
        "................",
        "..############..",
        "..#SSSSSSSSSS#..",
        "..#SoSSSSSSoS#..",
        "..#SSLLLLLLSS#..",
        "..#SLSSSSSSLS#..",
        "..#SLSSSSSSLS#..",
        "..#SLSSSSSSLS#..",
        "..#SLSSSSSSLS#..",
        "..#SSLLLLLLSS#..",
        "..#SoSSSSSSoS#..",
        "..#SSSSSSSSSS#..",
        "..############..",
        "................",
        "................"], {'#': SD, 'S': (92, 96, 84), 'L': (112, 116, 102), 'o': (52, 54, 50)}),
    'grenade_40mm': ([
        "................",
        "................",
        "................",
        "......##........",
        ".....#YY#.......",
        "....#OOOO#......",
        "....#OOOO#......",
        "....#OOOO#......",
        "....#YYYY#......",
        "....#BBBB#......",
        "....#BBBB#......",
        "....#BBBB#......",
        "....#BBBB#......",
        "....######......",
        "................",
        "................"], {'#': (60, 50, 30), 'Y': YL, 'O': OL, 'B': BR}),
    'jeep_armor_kit': ([
        "................",
        ".#########......",
        ".#SSSSSSS#......",
        ".#SoSSSoS#......",
        ".#SSSSSSS##.....",
        ".#SSSSSSS#S#....",
        ".#SoSSSoS#SS#...",
        ".#########SS#...",
        "...#SSSSSSSS#...",
        "...#SSSSSSSS#...",
        "...#SoSSSSoS#...",
        "...#SSSSSSSS#...",
        "...##########...",
        "......#..#......",
        ".....##..##.....",
        "................"], {'#': (52, 54, 50), 'S': (96, 100, 72), 'o': (40, 40, 38)}),
    'grenade_launcher_mount': ([
        "................",
        "................",
        "................",
        "..........#.....",
        ".........#S#....",
        "..###...#SS#....",
        ".#SSS###SSS#....",
        "##BBBBBBBBBBB###",
        "#BDBBBBBBBBBBBB#",
        "##BBBBBBBBBBB###",
        ".#SSS##SS##S#...",
        "..###.#SS#.#....",
        "......#YY#......",
        "......#YY#......",
        ".......##.......",
        "................"], {'#': SD, 'S': ST, 'B': (64, 66, 60), 'D': BK, 'Y': YL}),
    'searchlight': ([
        "................",
        "................",
        "....######......",
        "...#SSSSSS#.....",
        "..#SWWWWWWS#....",
        "..#SWYYYYWS##...",
        "..#SWYYYYWSSS#..",
        "..#SWYYYYWSSS#..",
        "..#SWYYYYWS##...",
        "..#SWWWWWWS#....",
        "...#SSSSSS#.....",
        "....######......",
        "......#S#.......",
        ".....#SSS#......",
        "....#######.....",
        "................"], {'#': SD, 'S': (78, 82, 58), 'W': (236, 236, 220), 'Y': (255, 244, 170)}),
    'fuel_rack': ([
        "................",
        "##############..",
        "#SSSSSSSSSSSS#..",
        "#S##.##S##.##S..",
        "#S#O#O#S#O#O#S..",
        "#S#OLO#S#OLO#S..",
        "#S#LOL#S#LOL#S..",
        "#S#OLO#S#OLO#S..",
        "#S#LOL#S#LOL#S..",
        "#S#OLO#S#OLO#S..",
        "#S#OOO#S#OOO#S..",
        "#S#####S#####S..",
        "#SSSSSSSSSSSSS..",
        "##############..",
        "................",
        "................"], {'#': SD, 'S': ST, 'O': OL, 'L': OLL}),
    'bullbar': ([
        "................",
        "................",
        "..##........##..",
        ".#SS#......#SS#.",
        ".#S#########S#..",
        ".#SSSSSSSSSSSS#.",
        ".#S#########S#..",
        ".#S#.......#S#..",
        ".#S#########S#..",
        ".#SSSSSSSSSSSS#.",
        ".#S#########S#..",
        ".#SS#......#SS#.",
        "..##........##..",
        "................",
        "................",
        "................"], {'#': BK, 'S': RB}),
    'track_segment': ([
        "................",
        "................",
        "................",
        ".##.##.##.##.##.",
        "#SS#SS#SS#SS#SS#",
        "#DS#DS#DS#DS#DS#",
        "#SS#SS#SS#SS#SS#",
        ".##.##.##.##.##.",
        "..B..B..B..B..B.",
        ".##.##.##.##.##.",
        "#SS#SS#SS#SS#SS#",
        "#DS#DS#DS#DS#DS#",
        "#SS#SS#SS#SS#SS#",
        ".##.##.##.##.##.",
        "................",
        "................"], {'#': BK, 'S': (96, 92, 84), 'D': (70, 66, 60), 'B': SD}),
    'cannon_barrel': ([
        "................",
        "..............##",
        ".............#S#",
        "............#S#.",
        "...........#S#..",
        "..........#S#...",
        ".........#S#....",
        "........#OO#....",
        ".......#OLO#....",
        "......#OLO#.....",
        ".....#OLO#......",
        "....#OOO#.......",
        "...#DDD#........",
        "..#DDD#.........",
        "..###...........",
        "................"], {'#': BK, 'S': SD, 'O': OL, 'L': OLL, 'D': SD}),
    'tank_shell_ap': ([
        "................",
        "...........#....",
        "..........#S#...",
        ".........#SS#...",
        "........#SS#....",
        ".......#YSS#....",
        "......#YYY#.....",
        ".....#YLYY#.....",
        "....#YLYY#......",
        "...#YLYY#.......",
        "..#BBBY#........",
        "..#BBB#.........",
        "..###...........",
        "................",
        "................",
        "................"], {'#': BK, 'S': ST, 'Y': BR, 'L': YL, 'B': (120, 86, 40)}),
    'tank_shell_he': ([
        "................",
        "............#...",
        "...........#S#..",
        "..........#OO#..",
        ".........#OOO#..",
        "........#YOO#...",
        ".......#YYY#....",
        "......#YLYY#....",
        ".....#YLYY#.....",
        "....#YLYY#......",
        "...#BBBY#.......",
        "...#BBB#........",
        "...###..........",
        "................",
        "................",
        "................"], {'#': BK, 'S': SD, 'O': (70, 74, 44), 'Y': BR, 'L': YL, 'B': (120, 86, 40)}),
    'autocannon_25mm': ([
        "................",
        "................",
        "...#.....#......",
        "..#R#...#R#.....",
        "..#O#...#O#.....",
        "..#Y#...#Y#.....",
        "..#Y#...#Y#..#..",
        "..#L#...#L#.#R#.",
        "..#Y#...#Y#.#O#.",
        "..#Y#...#Y#.#Y#.",
        "..#B#...#B#.#Y#.",
        "..###...###.#L#.",
        ".............#Y#",
        ".............#B#",
        ".............###",
        "................"], {'#': BK, 'R': RED, 'O': (70, 74, 44), 'Y': BR, 'L': YL, 'B': (120, 86, 40)}),
    'atgm_missile': ([
        "................",
        "..............#.",
        ".............#S#",
        "............#OS#",
        "...........#OO#.",
        "..........#OLO#.",
        ".....#...#OLO#..",
        "....#O#.#OLO#...",
        ".....#O#OLO#....",
        "......#OLO#.....",
        ".....#OLO#O#....",
        "....#OOO#.#O#...",
        "...#RRO#...#....",
        "..#RR##.........",
        "..##............",
        "................"], {'#': BK, 'S': SD, 'O': OL, 'L': OLL, 'R': (220, 120, 40)}),
    'smoke_canister': ([
        "................",
        "......####......",
        ".....#SSSS#.....",
        ".....######.....",
        ".....#OOOO#.....",
        ".....#OLLO#.....",
        ".....#WWWW#.....",
        ".....#OLLO#.....",
        ".....#OLLO#.....",
        ".....#OLLO#.....",
        ".....#OLLO#.....",
        ".....#OOOO#.....",
        ".....######.....",
        "................",
        "................",
        "................"], {'#': BK, 'S': SD, 'O': OL, 'L': OLL, 'W': (230, 230, 226)}),
    'era_kit': ([
        "................",
        "................",
        ".#####.#####....",
        ".#OOO#.#OOO#....",
        ".#OYO#.#OYO#....",
        ".#OOO#.#OOO#....",
        ".#####.#####....",
        "....#####.#####.",
        "....#OOO#.#OOO#.",
        "....#OYO#.#OYO#.",
        "....#OOO#.#OOO#.",
        "....#####.#####.",
        "................",
        "................",
        "................",
        "................"], {'#': OD, 'O': OL, 'Y': YL}),
    'rws_mount': ([
        "................",
        "................",
        "...#####........",
        "..#GSSS#########",
        "..#SSSS#SSSSSSS#",
        "..#BBSS#########",
        "..#BBSS#........",
        "...#####........",
        "......##........",
        ".....#SS#.......",
        "....######......",
        "...#SSSSSS#.....",
        "...########.....",
        "................",
        "................",
        "................"], {'#': BK, 'S': SD, 'G': (90, 130, 150), 'B': OL}),
    'smoke_launcher': ([
        "................",
        "................",
        "..#.#.#.#.......",
        ".#S#S#S#S#......",
        ".#S#S#S#S#......",
        ".#S#S#S#S#......",
        ".#S#S#S#S#......",
        ".##########.....",
        ".#OOOOOOOO#.....",
        ".##########.....",
        "....#SS#........",
        "....#SS#........",
        "...######.......",
        "................",
        "................",
        "................"], {'#': BK, 'S': SD, 'O': OL}),
    'camo_net': ([
        "................",
        "..#.#.#.#.#.#...",
        ".#O#B#O#O#B#O#..",
        "..#.#.#.#.#.#...",
        ".#B#O#K#O#O#B#..",
        "..#.#.#.#.#.#...",
        ".#O#O#B#O#K#O#..",
        "..#.#.#.#.#.#...",
        ".#K#B#O#O#B#O#..",
        "..#.#.#.#.#.#...",
        ".#O#O#B#K#O#B#..",
        "..#.#.#.#.#.#...",
        "................",
        "................",
        "................",
        "................"], {'#': (52, 58, 34), 'O': (90, 100, 60), 'B': (104, 84, 56), 'K': (44, 46, 40)}),
    'power_pack': ([
        "................",
        "....#..#..#.....",
        "...#S##S##S#.##.",
        "..#SSSSSSSSS#RR#",
        "..#SDSDSDSDS#RR#",
        "..#SSSSSSSSS####",
        ".##SSSSSSSSS#...",
        "#S#SSSSSSSSS#...",
        "#S#SDDDDDDDS#...",
        ".##SSSSSSSSS#...",
        "..#SSSSSSSSS#...",
        "..###########...",
        "...#BB#.#BB#....",
        "...####.####....",
        "................",
        "................"], {'#': SD, 'S': ST, 'D': BK, 'R': RED, 'B': BK}),
    'slat_armor': ([
        "................",
        "................",
        ".#############..",
        ".#...#...#...#..",
        ".#############..",
        ".#...#...#...#..",
        ".#############..",
        ".#...#...#...#..",
        ".#############..",
        ".#...#...#...#..",
        ".#############..",
        ".#...#...#...#..",
        ".#############..",
        "................",
        "................",
        "................"], {'#': SD}),
    'atgm_launcher': ([
        "................",
        "................",
        "..############..",
        "..#OOOOOOOOOO#..",
        "..#OLLLLLLLLO#..",
        "..#O#K#OO#K#O#..",
        "..#OLLLLLLLLO#..",
        "..#O#K#OO#K#O#..",
        "..#OOOOOOOOOO#..",
        "..############..",
        "......#SS#......",
        ".....######.....",
        "................",
        "................",
        "................",
        "................"], {'#': BK, 'O': OL, 'L': OLL, 'K': (20, 20, 20), 'S': SD}),
    'artillery_rocket': ([
        "............##..",
        "...........#SS#.",
        "..........#SLS#.",
        ".........#OLO#..",
        "........#OLO#...",
        ".......#OLO#....",
        "......#OLO#.....",
        ".....#OLO#......",
        "....#OLO#.......",
        "...#OYO#........",
        "..#OOO#.........",
        ".#F#O#..........",
        "#FF##...........",
        "#F#.............",
        ".#..............",
        "................"], {'#': BK, 'S': ST, 'L': OLL, 'O': OL, 'Y': YL, 'F': SD}),
    'mortar_shell': ([
        "..........###...",
        ".........#SSS#..",
        "........#OLLS#..",
        ".......#OOLLL#..",
        "......#OOOLL#...",
        ".....#YOOOL#....",
        ".....#YYOO#.....",
        "....#OYYY#......",
        "...#OOO##.......",
        "..#SS##.........",
        ".#SS#...........",
        "#FSF#...........",
        "#FFF#...........",
        ".###............",
        "................",
        "................"], {'#': BK, 'S': ST, 'L': OLL, 'O': OL, 'Y': YL, 'F': SD}),
    'mortar_smoke': ([
        "..........###...",
        ".........#SSS#..",
        "........#GLLS#..",
        ".......#GGLLL#..",
        "......#GGGLL#...",
        ".....#WGGGL#....",
        ".....#WWGG#.....",
        "....#GWWW#......",
        "...#GGG##.......",
        "..#SS##.........",
        ".#SS#...........",
        "#FSF#...........",
        "#FFF#...........",
        ".###............",
        "................",
        "................"], {'#': BK, 'S': ST, 'L': (196, 198, 190), 'G': (150, 152, 144), 'W': (236, 236, 230), 'F': SD}),
    'mortar_flare': ([
        "..........###...",
        ".........#SSS#..",
        "........#WLLS#..",
        ".......#WWLLL#..",
        "......#WWWLL#...",
        ".....#YWWWL#....",
        ".....#YYWW#.....",
        "....#WYYY#......",
        "...#WWW##.......",
        "..#SS##.........",
        ".#SS#...........",
        "#FSF#...........",
        "#FFF#...........",
        ".###............",
        "................",
        "................"], {'#': BK, 'S': ST, 'L': (248, 246, 236), 'W': (214, 210, 196), 'Y': YL, 'F': SD}),
    'rotor_blade': ([
        "................",
        "..............##",
        ".............#YY",
        "............#SY#",
        "...........#SS#.",
        "..........#SS#..",
        ".........#SS#...",
        "........#SS#....",
        ".......#SS#.....",
        "......#SS#......",
        ".....#SS#.......",
        "....#SS#........",
        "..##SS#.........",
        ".#HHH#..........",
        ".#HH#...........",
        "..##............"], {'#': BK, 'S': (70, 72, 70), 'Y': YL, 'H': ST}),
    'autocannon_30mm': ([
        "................",
        "................",
        "....#......#....",
        "...#K#....#K#...",
        "...#O#....#O#...",
        "...#O#....#O#...",
        "...#Y#....#Y#...",
        "..#LYY#..#LYY#..",
        "..#YYY#..#YYY#..",
        "..#YYY#..#YYY#..",
        "..#YYY#..#YYY#..",
        "..#LYY#..#LYY#..",
        "..#BBB#..#BBB#..",
        "..#####..#####..",
        "................",
        "................"], {'#': BK, 'K': (40, 40, 40), 'O': (70, 74, 44), 'Y': BR, 'L': YL, 'B': (120, 86, 40)}),
    'artillery_shell_155': ([
        ".......##.......",
        "......#RR#......",
        ".....#OOOO#.....",
        ".....#OOOO#.....",
        "....#OOLOOO#....",
        "....#OOLOOO#....",
        "....#OOLOOO#....",
        "....#OOLOOO#....",
        "....#OOLOOO#....",
        "....#YYYYYY#....",
        "....#OOLOOO#....",
        "....#OOLOOO#....",
        "....#BYYYYB#....",
        "....#BBBBBB#....",
        ".....######.....",
        "................"], {'#': BK, 'R': (200, 170, 40), 'O': (78, 88, 54), 'L': (110, 122, 80), 'Y': (200, 170, 40),
                              'B': (150, 110, 50)}),
    'autocannon_35mm': ([
        "................",
        "....#......#....",
        "...#R#....#R#...",
        "...#K#....#K#...",
        "..#OOO#..#OOO#..",
        "..#OOO#..#OOO#..",
        "..#YYY#..#YYY#..",
        "..#LYY#..#LYY#..",
        "..#YYY#..#YYY#..",
        "..#YYY#..#YYY#..",
        "..#YYY#..#YYY#..",
        "..#LYY#..#LYY#..",
        "..#YYY#..#YYY#..",
        "..#BBB#..#BBB#..",
        "..#####..#####..",
        "................"], {'#': BK, 'K': (40, 40, 40), 'R': (170, 40, 30), 'O': (200, 170, 40), 'Y': BR, 'L': YL, 'B': (120, 86, 40)}),
    'rocket_70mm': ([
        "................",
        ".............#..",
        "............#S#.",
        "...........#OS#.",
        "..........#OO#..",
        ".........#OLO#..",
        "........#OLO#...",
        ".......#YLO#....",
        "......#OLO#.....",
        ".....#OLO#......",
        "....#OLO#.......",
        "..##OOO#........",
        ".#FF#O#.........",
        ".#F##F#.........",
        "..#.#F#.........",
        "......#........."], {'#': BK, 'S': SD, 'O': OL, 'L': OLL, 'Y': YL, 'F': SD}),
    'decoy_flare': ([
        "................",
        "......#..#......",
        "....#.#YY#.#....",
        ".....#YWWY#.....",
        "...##YWWWWY##...",
        ".....#YWWY#.....",
        "....#.#YY#.#....",
        "......#RR#......",
        ".....#SSSS#.....",
        ".....#SRRS#.....",
        ".....#SSSS#.....",
        ".....#SRRS#.....",
        ".....#SSSS#.....",
        ".....#SSSS#.....",
        "......####......",
        "................"], {'#': BK, 'Y': YL, 'W': (255, 248, 220), 'R': RED, 'S': (150, 150, 140)}),
    'cockpit_armor': ([
        "................",
        "....########....",
        "...#GGGGGGGG#...",
        "..#GGLGGGGGGG#..",
        "..#GLGGGGGGGG#..",
        "..#GGGGGGGGGG#..",
        "..############..",
        "..#SSSSSSSSSS#..",
        "..#S#SSSSSS#S#..",
        "..#SSSSSSSSSS#..",
        "..#SSSSSSSSSS#..",
        "..#S#SSSSSS#S#..",
        "...#SSSSSSSS#...",
        "....########....",
        "................",
        "................"], {'#': BK, 'G': (62, 86, 98), 'L': (150, 180, 190), 'S': SL}),
    'missile_rails': ([
        "................",
        "................",
        "..############..",
        "..#OOOOOOOOOO#..",
        "..#O#K#OO#K#O#..",
        "..#OOOOOOOOOO#..",
        "..#O#K#OO#K#O#..",
        "..#OOOOOOOOOO#..",
        "..############..",
        "..#SSSSSSSSSS#..",
        "..############..",
        ".......##.......",
        "......#SS#......",
        "......####......",
        "................",
        "................"], {'#': BK, 'O': (150, 140, 96), 'K': (20, 20, 20), 'S': SD}),
    'mast_sight': ([
        "................",
        "....########....",
        "...#DDDDDDDD#...",
        "..#DDDDDDDDDD#..",
        "..#DGGDDDDGGD#..",
        "..#DGLDDDDGLD#..",
        "..#DDDDDDDDDD#..",
        "..#KKKKKKKKKK#..",
        "...#DDDDDDDD#...",
        "....########....",
        "......#SS#......",
        "......#SS#......",
        "......#SS#......",
        ".....######.....",
        "....#SSSSSS#....",
        "....########...."], {'#': BK, 'D': SD, 'G': (62, 86, 98), 'L': (150, 200, 210), 'K': (20, 20, 20), 'S': ST}),
    'flare_dispenser': ([
        "................",
        "................",
        "..############..",
        "..#SSSSSSSSSS#..",
        "..#S#RR#RR#SS#..",
        "..#S#RR#RR#SS#..",
        "..#SSSSSSSSSS#..",
        "..#S#RR#RR#SS#..",
        "..#S#RR#RR#SS#..",
        "..#SSSSSSSSSS#..",
        "..############..",
        "....Y.....Y.....",
        "...YWY...YWY....",
        "....Y.....Y.....",
        "................",
        "................"], {'#': BK, 'S': SD, 'R': RED, 'Y': YL, 'W': (255, 248, 220)}),
    'sponson_tanks': ([
        "................",
        "................",
        "...##########...",
        "..#OOOOOOOOOO#..",
        ".#OLLLLLLLLLLO#.",
        ".#OOOOOOOOOOOO#.",
        ".#ODDDDDDDDDDO#.",
        "..#OOOOOOOOOO#..",
        "...####SS####...",
        "...##########...",
        "..#OOOOOOOOOO#..",
        ".#OLLLLLLLLLLO#.",
        ".#OOOOOOOOOOOO#.",
        ".#ODDDDDDDDDDO#.",
        "..#OOOOOOOOOO#..",
        "...##########..."], {'#': BK, 'O': OL, 'L': OLL, 'D': OD, 'S': ST}),
    'cab_armor_kit': ([
        "................",
        "...##########...",
        "..#SSSSSSSSSS#..",
        "..#S#S#S#S#SS#..",
        "..#SSSSSSSSSS#..",
        "..#S#S#S#S#SS#..",
        "..#SSSSSSSSSS#..",
        "..############..",
        "..#OOOO##OOOO#..",
        "..#OLLO##OLLO#..",
        "..#OLLO##OLLO#..",
        "..#OOOO##OOOO#..",
        "..############..",
        "................",
        "................",
        "................"], {'#': BK, 'S': SD, 'O': OL, 'L': OLL}),
    'boat_armor_kit': ([
        "................",
        "................",
        "...##########...",
        "..#SSSSSSSSSS#..",
        "..#SLLSSSSSSS#..",
        "..#SSSS##SSSS#..",
        "..#SSSS##SSSS#..",
        "..#SSSSSSSSSS#..",
        "..############..",
        "................",
        ".##############.",
        "#GGGGGGGGGGGGGG#",
        ".#GGGGGGGGGGGG#.",
        "..#RRRRRRRRRR#..",
        "...##########...",
        "................"], {'#': BK, 'S': SD, 'L': SL, 'G': (106, 112, 116), 'R': RED}),
    'fire_control': ([
        "................",
        "........#.......",
        "........#.......",
        "....#########...",
        "...#OOOOOOOOO#..",
        "...#OGG#OOR#O#..",
        "...#OGG#OOOOO#..",
        "...#OOOOOOOOO#..",
        "....####S####...",
        "........S.......",
        "....#########...",
        "...#DDDDDDDDD#..",
        "...#DgDgDgDDD#..",
        "...#DDDDDDDDD#..",
        "....#########...",
        "................"], {'#': BK, 'O': OL, 'G': (62, 86, 98), 'R': RED, 'S': SD, 'D': (52, 54, 52), 'g': (90, 220, 90)}),
    'loading_crane': ([
        "................",
        "..###########...",
        "..#OOOOOOOOOO#..",
        "..###########O#.",
        "..#S#......#O#..",
        "..#S#......#O#..",
        "..#S#.......#...",
        "..#S#......###..",
        "..#S#......#S#..",
        "..#S#.......#...",
        "..#S#...........",
        "..#S#...........",
        ".#OOO#..........",
        "#OOOOO#.........",
        "#######.........",
        "................"], {'#': BK, 'O': OL, 'S': SD}),
}


# ------------------------------------------------------------------ refinery block
def noise_fill(img, box, base, j, rnd):
    px = img.load()
    for y in range(box[1], box[3]):
        for x in range(box[0], box[2]):
            px[x, y] = gi.jitter(rnd, base, j)


def brick_tex():
    rnd = random.Random(4)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            row = y // 4
            mortar = y % 4 == 3 or (x + (row % 2) * 4) % 8 == 7
            px[x, y] = gi.jitter(rnd, (112, 108, 100) if mortar else (88, 84, 80), 6)
    return img


def front_tex(lit):
    """Base front with the firebox door: open grate glowing when lit."""
    img = brick_tex()
    px = img.load()
    rnd = random.Random(7)
    for y in range(4, 15):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (4, 14)
            if edge:
                px[x, y] = gi.jitter(rnd, (44, 44, 46), 3)
            elif y < 8:
                px[x, y] = gi.jitter(rnd, (66, 66, 70), 4)          # door top with hinge
            else:
                if lit:
                    heat = (y - 8) / 6
                    col = (255, int(120 + 110 * heat), int(30 + 40 * heat)) if (x + y) % 2 else (230, int(80 + 80 * heat), 20)
                    px[x, y] = gi.jitter(rnd, col, 10)
                else:
                    px[x, y] = gi.jitter(rnd, (28, 26, 26), 4)
                if x in (5, 8, 11):
                    px[x, y] = gi.jitter(rnd, (40, 40, 42), 3)      # grate bars
    px[11, 6] = (150, 150, 150, 255)
    return img


def metal_tex():
    rnd = random.Random(9)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            band = y in (0, 7, 15)
            base = (104, 110, 92) if not band else (78, 82, 70)
            px[x, y] = gi.jitter(rnd, base, 5)
            if band and x % 4 == 1:
                px[x, y] = (60, 62, 56, 255)                        # rivets
    for y in range(9, 15):                                          # rust streaks
        for x in (3, 11):
            if rnd.random() < 0.6:
                px[x, y] = gi.jitter(rnd, (120, 78, 44), 8)
    return img


def pipe_tex():
    rnd = random.Random(11)
    img = Image.new('RGBA', (16, 16))
    noise_fill(img, (0, 0, 16, 16), (150, 104, 60), 8, rnd)        # copper
    px = img.load()
    for y in range(16):
        px[0, y] = gi.jitter(rnd, (110, 74, 40), 4)
        px[15, y] = gi.jitter(rnd, (178, 128, 80), 4)
    return img


def gauge_tex(level):
    """Sight glass: brass frame, glass tube filled with amber diesel to the given level (0-4)."""
    rnd = random.Random(13)
    img = Image.new('RGBA', (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            frame = x < 2 or x > 13 or y < 2 or y > 13
            if frame:
                px[x, y] = gi.jitter(rnd, (160, 128, 60), 6)
            else:
                filled = (13 - y) < level * 3
                px[x, y] = gi.jitter(rnd, (214, 150, 40), 8) if filled else gi.jitter(rnd, (52, 60, 62), 4)
                if x == 4:
                    px[x, y] = (230, 236, 236, 255) if not filled else (250, 200, 110, 255)   # glass glint
    for y in (4, 7, 10):
        px[12, y] = (30, 30, 30, 255)                                # scale ticks
    return img


def box(frm, to, tex, uvs=None, rot=None, faces=('north', 'south', 'east', 'west', 'up', 'down')):
    e = {'from': frm, 'to': to, 'faces': {}}
    for f in faces:
        uv = (uvs or {}).get(f)
        e['faces'][f] = {'texture': tex, **({'uv': uv} if uv else {})}
        if f == 'down':
            e['faces'][f]['cullface'] = 'down'
    if rot:
        e['rotation'] = rot
    return e


def refinery_model(lit, level):
    els = [
        # brick firebox base, front face with the door
        box([1, 0, 1], [15, 5, 15], '#brick', faces=('south', 'east', 'west', 'up', 'down')),
        {'from': [1, 0, 1], 'to': [15, 5, 1.01], 'faces': {'north': {'texture': '#front', 'uv': [1, 9, 15, 14]}}},
        # still: octagonal tank from two boxes
        box([3, 5, 3], [13, 13, 13], '#metal', uvs={'north': [3, 1, 13, 9], 'south': [3, 1, 13, 9], 'east': [3, 1, 13, 9],
                                                   'west': [3, 1, 13, 9], 'up': [3, 3, 13, 13], 'down': [3, 3, 13, 13]}),
        box([4.5, 5, 4.5], [11.5, 13, 11.5], '#metal', rot={'angle': 45, 'axis': 'y', 'origin': [8, 8, 8]},
            uvs={'north': [4, 1, 11, 9], 'south': [4, 1, 11, 9], 'east': [4, 1, 11, 9], 'west': [4, 1, 11, 9]},
            faces=('north', 'south', 'east', 'west')),
        # dome and neck
        box([5, 13, 5], [11, 14.5, 11], '#metal', uvs={'north': [5, 0, 11, 2], 'south': [5, 0, 11, 2], 'east': [5, 0, 11, 2],
                                                       'west': [5, 0, 11, 2], 'up': [5, 5, 11, 11]}),
        box([7.25, 14.5, 7.25], [8.75, 16, 8.75], '#pipe'),
        # swan neck to the condenser at the side, down into the tap
        box([8.75, 14.75, 7.25], [14.75, 16, 8.75], '#pipe'),
        box([13.5, 6, 7.25], [14.75, 14.75, 8.75], '#pipe'),
        box([12.5, 3.5, 6.5], [15.5, 6.5, 9.5], '#metal', uvs={f: [0, 9, 3, 12] for f in ('north', 'south', 'east', 'west', 'up', 'down')}),
        # sight glass on the front of the tank
        {'from': [6.5, 6, 2.6], 'to': [9.5, 12, 3], 'faces': {
            'north': {'texture': '#gauge', 'uv': [2, 2, 14, 14]}, 'east': {'texture': '#gauge', 'uv': [0, 0, 1, 6]},
            'west': {'texture': '#gauge', 'uv': [0, 0, 1, 6]}, 'up': {'texture': '#gauge', 'uv': [0, 0, 3, 1]}}},
        # chimney at the back
        box([10.5, 5, 13], [12.5, 16, 15], '#metal', uvs={f: [0, 0, 2, 11] for f in ('north', 'south', 'east', 'west')}
            | {'up': [14, 14, 16, 16], 'down': [14, 14, 16, 16]}),
    ]
    return {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout',
            'textures': {'brick': 'modernarms:block/refinery_brick', 'front': f'modernarms:block/refinery_front{"_on" if lit else ""}',
                         'metal': 'modernarms:block/refinery_metal', 'pipe': 'modernarms:block/refinery_pipe',
                         'gauge': f'modernarms:block/refinery_gauge_{level}', 'particle': 'modernarms:block/refinery_metal'},
            'elements': els}


def main():
    for name, (rows, pal) in ICONS.items():
        gi.save_tex(name, gi.icon(rows, pal, seed=len(name)))
    for vid in ('jeep', 'tank', 'ifv', 'rocket_truck', 'attack_helicopter', 'hmg_tripod', 'mortar',
                'mrap', 'fennek', 'stryker_mgs', 'gepard', 'pzh2000', 'm270', 'aav', 'patrol_boat', 'landing_craft'):
        gi.wjson(f'models/item/{vid}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'modernarms:item/{vid}'}})
    gi.save_block_tex('refinery_brick', brick_tex())
    gi.save_block_tex('refinery_front', front_tex(False))
    gi.save_block_tex('refinery_front_on', front_tex(True))
    gi.save_block_tex('refinery_metal', metal_tex())
    gi.save_block_tex('refinery_pipe', pipe_tex())
    for lvl in range(5):
        gi.save_block_tex(f'refinery_gauge_{lvl}', gauge_tex(lvl))
    variants = {}
    for lit in (False, True):
        for lvl in range(5):
            name = f'refinery_{"on" if lit else "off"}_{lvl}'
            gi.wjson(f'models/block/{name}.json', refinery_model(lit, lvl))
            for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
                variants[f'facing={d},level={lvl},lit={str(lit).lower()}'] = {'model': f'modernarms:block/{name}', 'y': r}
    gi.wjson('blockstates/refinery.json', {'variants': variants})
    item = refinery_model(False, 2)
    item['display'] = {'gui': {'rotation': [30, 225, 0], 'scale': [0.625, 0.625, 0.625]},
                       'ground': {'translation': [0, 3, 0], 'scale': [0.25, 0.25, 0.25]},
                       'fixed': {'scale': [0.5, 0.5, 0.5]},
                       'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.375, 0.375, 0.375]},
                       'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.4, 0.4, 0.4]}}
    gi.wjson('models/item/refinery.json', item)
    print('vehicle items generated')


if __name__ == '__main__':
    main()
