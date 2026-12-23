"""Bake the moba_mgd_* GLB clips into VMDs for the mgd PMX (see glb2pmx_mgd.py).

Frames are 30 fps dense linear in the GLB, the same convention glb2vmd.py bakes for t2.
Output: out/mgd/anims/<clip>.vmd ; also copies walk -> moba_mgd_roll.vmd for the sprint slot.
"""
import os
import shutil
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
import glb2pmx_mgd
from glb2pmx import Glb
from glb2vmd import bake_clip, write_vmd, FPS

ANIM_OUT = os.path.join(glb2pmx_mgd.OUT, 'anims')

CLIPS = [
    'moba_mgd_idle',
    'moba_mgd_walk',
    'moba_mgd_jump1_2',
    'moba_mgd_attack1',
    'moba_mgd_skill1',
    'moba_mgd_skill2',
    'moba_mgd_skill3',
    'moba_mgd_die',
]


def main():
    os.makedirs(ANIM_OUT, exist_ok=True)
    glb = Glb(glb2pmx_mgd.GLB)
    prims = glb.json['meshes'][0]['primitives']
    pa = glb.acc[prims[0]['attributes']['POSITION']]
    scale = glb2pmx_mgd.TARGET_HEIGHT / (pa['max'][1] - pa['min'][1])
    bones = glb2pmx_mgd.build_bones(glb)
    for clip in CLIPS:
        frames, tracks = bake_clip(glb, bones, scale, clip, False)
        size = write_vmd(os.path.join(ANIM_OUT, clip + '.vmd'), bones, tracks)
        print('%-20s frames=%3d (%.3fs) bones=%3d  %6d bytes' %
              (clip, frames, frames / FPS, len(tracks), size))
    # sprint slot: same motion as walk, file name keeps SprintStyle's "roll" auto-detect
    shutil.copyfile(os.path.join(ANIM_OUT, 'moba_mgd_walk.vmd'),
                    os.path.join(ANIM_OUT, 'moba_mgd_roll.vmd'))
    print('copied moba_mgd_walk.vmd -> moba_mgd_roll.vmd')


if __name__ == '__main__':
    main()
