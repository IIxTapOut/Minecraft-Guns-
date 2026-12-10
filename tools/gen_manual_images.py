#!/usr/bin/env python3
"""Pictures for the field manual: screenshots from docs/img, cropped to 16:9 and scaled to 256 x 144, into
textures/gui/manual. Which picture goes where in the text is set in gen_data.py (MANUAL_IMAGES)."""
import os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, '..', 'docs', 'img')
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'modernarms', 'textures', 'gui', 'manual')

PICTURES = ['gunsmith_3d', 'attach_wheel', 'grenades_illum_fire', 'map_outposts', 'leopard_puma', 'workshop_config',
            'base_heli', 'fob_def_mg', 'outpost_air', 'missions', 'silo_liftoff', 'depth_record', 'depth_commander', 'depth_night', 'field_meal', 'field_crash', 'field_wreck', 'ruin_radar', 'dealer', 'base_deco', 'nation_west', 'diplomacy', 'nation_soldiers', 'nation_vehicles_east', 'nation_motor_pool', 'nation_siege', 'nation_trade', 'settings_relaxed']


def main():
    os.makedirs(OUT, exist_ok=True)
    for name in PICTURES:
        im = Image.open(os.path.join(SRC, name + '.png')).convert('RGB')
        w, h = im.size
        if w / h > 16 / 9:
            nw = int(h * 16 / 9)
            im = im.crop(((w - nw) // 2, 0, (w - nw) // 2 + nw, h))
        else:
            nh = int(w * 9 / 16)
            im = im.crop((0, (h - nh) // 2, w, (h - nh) // 2 + nh))
        im.resize((256, 144), Image.LANCZOS).save(os.path.join(OUT, name + '.png'), optimize=True)
    print('manual pictures:', len(PICTURES))


if __name__ == '__main__':
    main()
