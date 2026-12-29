"""Bake the moba_dxlan_* GLB clips into VMDs for the dxlan PMX (see glb2pmx_dxlan.py).

Frames are 30 fps dense linear in the GLB, the same convention glb2vmd_mgd.py bakes.
Output: out/dxlan/anims/<clip>.vmd
"""
import os
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
import glb2pmx_dxlan
from glb2pmx import Glb
from glb2vmd import bake_clip, write_vmd, FPS

ANIM_OUT = os.path.join(glb2pmx_dxlan.OUT, 'anims')

CLIPS = [
    'moba_dxlan_idle',       # 待机（漂浮）
    'moba_dxlan_walk',       # 移动（漂浮）
    'moba_dxlan_jump1_2',    # 跳跃 / 滞空
    'moba_dxlan_attack1',    # 普攻 智能平板
    'moba_dxlan_skill1',     # 技能1 引力炸弹
    'moba_dxlan_skill2',     # 技能2 高能激光
    'moba_dxlan_skill3',     # 技能3 头脑风暴
    'moba_dxlan_die',        # 死亡
]


def main():
    os.makedirs(ANIM_OUT, exist_ok=True)
    glb = Glb(glb2pmx_dxlan.GLB)
    prims = glb.json['meshes'][0]['primitives']
    pa = glb.acc[prims[0]['attributes']['POSITION']]
    scale = glb2pmx_dxlan.TARGET_HEIGHT / (pa['max'][1] - pa['min'][1])
    bones = glb2pmx_dxlan.build_bones(glb)
    for clip in CLIPS:
        frames, tracks = bake_clip(glb, bones, scale, clip, False)
        size = write_vmd(os.path.join(ANIM_OUT, clip + '.vmd'), bones, tracks)
        print('%-20s frames=%3d (%.3fs) bones=%3d  %6d bytes' %
              (clip, frames, frames / FPS, len(tracks), size))


if __name__ == '__main__':
    main()
