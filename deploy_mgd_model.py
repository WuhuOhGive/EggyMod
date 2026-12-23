"""Deploy the converted 魔鬼蛋 (devil egg) model into the Fabric instance as a new MmdSkin model folder.

Target: D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/mgd
  mgd.pmx, mgd_tex.png, mgd_weapon_tex.png, anims/*.vmd, animations.json

MmdSkin lists every folder under 3d-skin/EntityPlayer in its model selector, so 魔鬼蛋 is picked
there like su00/su01/su02. The `sprint` entry deliberately points at a file whose name contains
"roll" so SprintStyle auto-detection (which scans folders in name order) keeps saying "roll".
"""
import io
import json
import os
import shutil
import sys

SRC = r'D:/WorkSpace/MCmods/out/mgd'
ANIMS = os.path.join(SRC, 'anims')
GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
MODEL = 'mgd'

MAPPING = {
    'idle': 'moba_mgd_idle.vmd',
    'walk': 'moba_mgd_walk.vmd',
    'sprint': 'moba_mgd_roll.vmd',
    'air': 'moba_mgd_jump1_2.vmd',
    'sneak': 'moba_mgd_idle.vmd',
    'sleep': 'moba_mgd_idle.vmd',
    'swingRight': 'moba_mgd_attack1.vmd',
    'swingLeft': 'moba_mgd_attack1.vmd',
    'die': 'moba_mgd_die.vmd',
    'ride': 'moba_mgd_idle.vmd',
    'onHorse': 'moba_mgd_idle.vmd',
    'elytraFly': 'moba_mgd_idle.vmd',
    'crawl': 'moba_mgd_idle.vmd',
    'lieDown': 'moba_mgd_idle.vmd',
}


def main():
    dst = os.path.join(GAME, MODEL)
    if os.path.isdir(dst):
        shutil.rmtree(dst)
    os.makedirs(os.path.join(dst, 'anims'))
    for name in ('mgd.pmx', 'mgd_tex.png', 'mgd_weapon_tex.png'):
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
        dst, os.path.getsize(os.path.join(dst, 'mgd.pmx')), len(clips), total, ', '.join(clips)))


if __name__ == '__main__':
    main()
