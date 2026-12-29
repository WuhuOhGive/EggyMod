"""Deploy the converted 蛋小蓝 (dxlan) model into the Fabric instance as a new MmdSkin model folder.

Target: D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/dxlan
  dxlan.pmx, dxlan_tex.png, dxlan_pad_tex.png, anims/*.vmd, animations.json

蛋小蓝 floats (no walk/sprint distinction for the rig), never sprints/sneaks, so the
sprint / sneak / swim slots all fall back to the floating idle clip.
"""
import io
import json
import os
import shutil

SRC = r'D:/WorkSpace/MCmods/out/dxlan'
ANIMS = os.path.join(SRC, 'anims')
GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
MODEL = 'dxlan'

MAPPING = {
    'idle': 'moba_dxlan_idle.vmd',
    'walk': 'moba_dxlan_walk.vmd',
    'sprint': 'moba_dxlan_idle.vmd',
    'air': 'moba_dxlan_jump1_2.vmd',
    'sneak': 'moba_dxlan_idle.vmd',
    'sleep': 'moba_dxlan_idle.vmd',
    'swingRight': 'moba_dxlan_attack1.vmd',
    'swingLeft': 'moba_dxlan_attack1.vmd',
    'die': 'moba_dxlan_die.vmd',
    'ride': 'moba_dxlan_idle.vmd',
    'onHorse': 'moba_dxlan_idle.vmd',
    'elytraFly': 'moba_dxlan_idle.vmd',
    'crawl': 'moba_dxlan_idle.vmd',
    'lieDown': 'moba_dxlan_idle.vmd',
}


def main():
    dst = os.path.join(GAME, MODEL)
    if os.path.isdir(dst):
        shutil.rmtree(dst)
    os.makedirs(os.path.join(dst, 'anims'))
    for name in ('dxlan.pmx', 'dxlan_tex.png', 'dxlan_pad_tex.png'):
        shutil.copy2(os.path.join(SRC, name), os.path.join(dst, name))
    clips = sorted(f for f in os.listdir(ANIMS) if f.lower().endswith('.vmd'))
    for clip in clips:
        shutil.copy2(os.path.join(ANIMS, clip), os.path.join(dst, 'anims', clip))
    for clip in set(MAPPING.values()):
        if clip not in clips:
            raise SystemExit('missing clip ' + clip)
    with io.open(os.path.join(dst, 'animations.json'), 'w', encoding='utf-8', newline='\n') as fh:
        json.dump(MAPPING, fh, ensure_ascii=False, indent=2)
        fh.write('\n')
    total = sum(os.path.getsize(os.path.join(dst, 'anims', c)) for c in clips)
    print('deployed %s: pmx %d bytes, %d clips (%d bytes): %s' % (
        dst, os.path.getsize(os.path.join(dst, 'dxlan.pmx')), len(clips), total, ', '.join(clips)))


if __name__ == '__main__':
    main()
