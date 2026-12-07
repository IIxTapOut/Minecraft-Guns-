#!/usr/bin/env python3
"""Icon of the field manual: an olive-bound book with a dark spine, cream page edges and a yellow star."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_items as gi  # noqa: E402

ROWS = [
    "................",
    "................",
    "...##########...",
    "..#SOOOOOOOOO#..",
    "..#SOOOOOOOOOP#.",
    "..#SOOOOYOOOOP#.",
    "..#SOOOYYYOOOP#.",
    "..#SOOYYYYYOOP#.",
    "..#SOOOYYYOOOP#.",
    "..#SOOYOOOYOOP#.",
    "..#SOOOOOOOOOP#.",
    "..#SOOLLLLLOOP#.",
    "..#SOOOOOOOOOP#.",
    "..#SPPPPPPPPPP#.",
    "...###########..",
    "................",
]
PAL = {'#': (30, 34, 22), 'S': (46, 52, 32), 'O': gi.OLIVE, 'Y': (222, 190, 70), 'P': (232, 224, 198), 'L': gi.OLIVE_L}

if __name__ == '__main__':
    gi.save_tex('field_manual', gi.icon(ROWS, PAL, seed=9))
    print('field manual icon generated')
