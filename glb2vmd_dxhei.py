"""Bake the moba_dxhei_* GLB clips into VMDs for the dxhei PMX (see glb2pmx_dxhei.py).

Frames are 30 fps dense linear in the GLB, the same convention glb2vmd_mgd.py bakes.
Output: out/dxhei/anims/<clip>.vmd ; also copies walk -> moba_dxhei_roll.vmd so SprintStyle's
auto detection (first model folder with a "sprint" mapping, filename must contain "roll")
keeps saying roll for every installed model.
"""
import os
import shutil
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
import glb2pmx_dxhei
from glb2pmx import Glb
from glb2vmd import bake_clip, write_vmd, FPS

ANIM_OUT = os.path.join(glb2pmx_dxhei.OUT, 'anims')

CLIPS = [
    'moba_dxhei_idle',       # 待机
    'moba_dxhei_walk',       # 走路
    'moba_dxhei_jump1_2',    # 跳跃 / 滞空
    'moba_dxhei_attack1',    # 挥动咸鱼棒
    'moba_dxhei_skill1',     # 投掷咸鱼
    'moba_dxhei_skill2',     # 隐身强化攻击（用户确认用蛋小黑自带 skill2）
    'moba_ssdxhei_skill3',   # 扔出惊吓箱
    'moba_dxhei_die',        # 死亡
]


def main():
    os.makedirs(ANIM_OUT, exist_ok=True)
    glb = Glb(glb2pmx_dxhei.GLB)
    prims = glb.json['meshes'][0]['primitives']
    pa = glb.acc[prims[0]['attributes']['POSITION']]
    scale = glb2pmx_dxhei.TARGET_HEIGHT / (pa['max'][1] - pa['min'][1])
    bones = glb2pmx_dxhei.build_bones(glb)
    for clip in CLIPS:
        frames, tracks = bake_clip(glb, bones, scale, clip, False)
        size = write_vmd(os.path.join(ANIM_OUT, clip + '.vmd'), bones, tracks)
        print('%-20s frames=%3d (%.3fs) bones=%3d  %6d bytes' %
              (clip, frames, frames / FPS, len(tracks), size))
    # sprint slot: same motion as walk, file name keeps SprintStyle's "roll" auto-detect
    shutil.copyfile(os.path.join(ANIM_OUT, 'moba_dxhei_walk.vmd'),
                    os.path.join(ANIM_OUT, 'moba_dxhei_roll.vmd'))
    print('copied moba_dxhei_walk.vmd -> moba_dxhei_roll.vmd')


if __name__ == '__main__':
    main()
