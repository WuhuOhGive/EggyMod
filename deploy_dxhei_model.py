"""Deploy the converted 蛋小黑 (devil black) model into the Fabric instance as a new MmdSkin model folder.

Target: D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/dxhei
  dxhei.pmx, dxhei_tex.png, dxhei_weapon_tex.png, anims/*.vmd, animations.json

`sprint` points at moba_dxhei_roll.vmd (a copy of walk) so SprintStyle's folder scan
("dxhei" sorts before "mgd") still detects roll mode.
"""
import io
import json
import os
import shutil

SRC = r'D:/WorkSpace/MCmods/out/dxhei'
ANIMS = os.path.join(SRC, 'anims')
GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
MODEL = 'dxhei'

MAPPING = {
    'idle': 'moba_dxhei_idle.vmd',
    'walk': 'moba_dxhei_walk.vmd',
    'sprint': 'moba_dxhei_roll.vmd',
    'air': 'moba_dxhei_jump1_2.vmd',
    'sneak': 'moba_dxhei_idle.vmd',
    'sleep': 'moba_dxhei_idle.vmd',
    'swingRight': 'moba_dxhei_attack1.vmd',
    'swingLeft': 'moba_dxhei_attack1.vmd',
    'die': 'moba_dxhei_die.vmd',
    'ride': 'moba_dxhei_idle.vmd',
    'onHorse': 'moba_dxhei_idle.vmd',
    'elytraFly': 'moba_dxhei_idle.vmd',
    'crawl': 'moba_dxhei_idle.vmd',
    'lieDown': 'moba_dxhei_idle.vmd',
}


def main():
    dst = os.path.join(GAME, MODEL)
    if os.path.isdir(dst):
        shutil.rmtree(dst)
    os.makedirs(os.path.join(dst, 'anims'))
    for name in ('dxhei.pmx', 'dxhei_tex.png', 'dxhei_weapon_tex.png'):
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
        dst, os.path.getsize(os.path.join(dst, 'dxhei.pmx')), len(clips), total, ', '.join(clips)))


if __name__ == '__main__':
    main()
