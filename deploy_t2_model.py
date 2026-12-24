"""Deploy the converted t2 model + baked animations into the three MmdSkin player model folders.

Backs up the old pmx / top-level vmd / anims into eggymod/out/t2_model_backup/<model>/ first.

    python deploy_t2_model.py [--no-backup]
"""
import io
import json
import os
import shutil
import sys

SRC = r'D:/WorkSpace/MCmods/out/t2'
ANIMS = os.path.join(SRC, 'anims')
GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
BACKUP = r'D:/WorkSpace/MCmods/eggymod/out/t2_model_backup'
MODELS = ('su00', 'su01', 'su02')

# MmdSkin slot (State.propertyName) -> clip file inside anims/
MAPPING = {
    'idle': 'idle1.vmd',
    'walk': 'run1.vmd',
    'sprint': 'egg_roll.vmd',        # contains "roll" -> SprintStyle auto detects rolling
    'air': 'jump1_2.vmd',            # MmdSkin 1.0.5 has no air state; kept for the mapping's sake
    'sneak': 'walk.vmd',
    'sleep': 'sleep.vmd',            # lying on the back in bed (built by gen_sleep.py)
    'swingRight': 'melee_attack.vmd',
    'swingLeft': 'melee_attack_left.vmd',
    'die': 'moba_die.vmd',
    'ride': 'sit_idle.vmd',
    'onHorse': 'sit_idle.vmd',
    'elytraFly': 'glide_loop.vmd',
    'crawl': 'egg_roll.vmd',
    'lieDown': 'glide_loop.vmd',
}

# Files that belong to the new model and stay in anims/
KEEP_ANIMS = {'tacz_hold.vmd', 'tacz_aim.vmd'}


def backup_dir(model):
    return os.path.join(BACKUP, model)


def main():
    do_backup = '--no-backup' not in sys.argv
    clips = sorted(f for f in os.listdir(ANIMS) if f.lower().endswith('.vmd'))
    for clip in MAPPING.values():
        if clip not in clips:
            raise SystemExit('missing clip %s in %s' % (clip, ANIMS))

    for model in MODELS:
        dst = os.path.join(GAME, model)
        if not os.path.isdir(dst):
            print('skip %s: %s missing' % (model, dst))
            continue
        bdir = backup_dir(model)
        if do_backup:
            os.makedirs(bdir, exist_ok=True)
            for name in os.listdir(dst):
                full = os.path.join(dst, name)
                if os.path.isfile(full) and name.lower().endswith(('.pmx', '.vmd', '.json', '.png')):
                    if name == 'animations.json':
                        shutil.copy2(full, os.path.join(bdir, 'animations.json.old'))
                    else:
                        shutil.copy2(full, os.path.join(bdir, name))
            anims_dst = os.path.join(dst, 'anims')
            if os.path.isdir(anims_dst):
                os.makedirs(os.path.join(bdir, 'anims'), exist_ok=True)
                for name in os.listdir(anims_dst):
                    full = os.path.join(anims_dst, name)
                    if os.path.isfile(full):
                        shutil.copy2(full, os.path.join(bdir, 'anims', name))

        # old flat vmd files (old skeleton) would shadow MmdSkin's default_anim - drop them
        for name in sorted(os.listdir(dst)):
            full = os.path.join(dst, name)
            if os.path.isfile(full) and name.lower().endswith('.vmd'):
                os.remove(full)

        # model + texture
        shutil.copy2(os.path.join(SRC, model + '.pmx'), os.path.join(dst, model + '.pmx'))
        shutil.copy2(os.path.join(SRC, model + '_tex.png'), os.path.join(dst, model + '_tex.png'))

        anims_dst = os.path.join(dst, 'anims')
        os.makedirs(anims_dst, exist_ok=True)
        for name in sorted(os.listdir(anims_dst)):
            if name.lower().endswith('.vmd') and name not in KEEP_ANIMS:
                os.remove(os.path.join(anims_dst, name))
        for clip in clips:
            shutil.copy2(os.path.join(ANIMS, clip), os.path.join(anims_dst, clip))

        with io.open(os.path.join(dst, 'animations.json'), 'w', encoding='utf-8', newline='\n') as fh:
            json.dump(MAPPING, fh, ensure_ascii=False, indent=2)
            fh.write('\n')

        have = sorted(f for f in os.listdir(anims_dst) if f.lower().endswith('.vmd'))
        print('%s: pmx %d bytes, %d anims: %s' % (
            model, os.path.getsize(os.path.join(dst, model + '.pmx')), len(have), ', '.join(have)))


if __name__ == '__main__':
    main()
