"""Switch the sprint clip between the roll and the running gait.

Both clips live in <model>/anims/ and the mod picks one through
<model>/animations.json -> {"sprint": "<file>.vmd"}.

    python set_sprint_style.py            # show current state
    python set_sprint_style.py roll       # all three skins -> anims/roll.vmd
    python set_sprint_style.py run        # all three skins -> anims/run.vmd
    python set_sprint_style.py run su01   # only that skin

Do this with the game closed.  The mod caches animations.json per session, so a
file edited while it runs is ignored (and the in-game 动画映射 保存 button would
write the stale value back).  In game, use 模型设置 -> 动画 -> 疾跑 instead: it
applies immediately, no restart.
"""
import io
import json
import os
import sys

GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
STYLES = {'roll': 'roll.vmd', 'run': 'run.vmd'}
DEFAULT_MODELS = ('su00', 'su01', 'su02')


def read(model):
    path = os.path.join(GAME, model, 'animations.json')
    try:
        with io.open(path, encoding='utf-8') as fh:
            return path, json.load(fh)
    except (IOError, ValueError):
        return path, {}


def show(models):
    print('%-6s %-14s %s' % ('model', 'sprint ->', 'available in anims/'))
    for m in models:
        _, mapping = read(m)
        have = []
        adir = os.path.join(GAME, m, 'anims')
        if os.path.isdir(adir):
            have = sorted(f for f in os.listdir(adir) if f.lower().endswith('.vmd'))
        print('%-6s %-14s %s' % (m, mapping.get('sprint', '(fallback sprint.vmd)'),
                                 ', '.join(have) or '(empty)'))


def set_style(style, models):
    target = STYLES[style]
    for m in models:
        adir = os.path.join(GAME, m, 'anims')
        if not os.path.isfile(os.path.join(adir, target)):
            print('skip %s: %s missing' % (m, os.path.join(adir, target)))
            continue
        path, mapping = read(m)
        mapping['sprint'] = target
        with io.open(path, 'w', encoding='utf-8', newline='\n') as fh:
            json.dump(mapping, fh, ensure_ascii=False, indent=2)
            fh.write('\n')
        print('%-6s sprint -> %s' % (m, target))


def main():
    args = [a for a in sys.argv[1:] if a]
    models = tuple(a for a in args if a in DEFAULT_MODELS) or DEFAULT_MODELS
    style = next((a for a in args if a in STYLES), None)

    if style is None:
        show(models)
        print('\nusage: python set_sprint_style.py [roll|run] [%s]' % '|'.join(DEFAULT_MODELS))
        return
    set_style(style, models)
    print('\nlaunch the client for it to take effect (or use 模型设置 -> 动画 in game).')


if __name__ == '__main__':
    main()
