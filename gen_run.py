"""Generate the *running* sprint clip (out/su/run.vmd).

The deployed sprint.vmd is the tumbling roll.  This script rebuilds the old
two-legged sprint gait with exactly the same parameters that gen_gait.py used,
but writes it to run.vmd so both clips can live side by side in
<model>/anims/ and be picked from the mod's 动画映射 screen.

14 frames / 1 step = 0.47 s per step, stride +-3.00, lift 2.55, hip 5 deg.
"""
import os
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
import gen_gait as g


def main():
    g.MODEL = g.PMX(g.PMX_PATH)          # ground_lock() needs the skinned bounds
    src = os.path.join(g.OUT, 'sprint_noleg.bak')
    head, frames, tail, added = g.build(src, 20, 14, 1, 3.00, 2.55, 5.0, 1)
    dst = os.path.join(g.OUT, 'run.vmd')
    g.write_vmd(dst, head, frames, tail)
    print('wrote %s  %df (%.2fs/step)  %d keys' % (os.path.basename(dst), 14,
                                                   14 / 30.0, len(frames)))


if __name__ == '__main__':
    main()
