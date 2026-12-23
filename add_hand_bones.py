"""Append 右手首 / 左手首 bone ends to the PMX so the engine can attach held items.

MmdSkin asks the native engine for a hand matrix (GetRightHandMat / GetLeftHandMat) and
places the item with it.  The engine classifies bones by MMD's standard names -- its
alias table maps 右腕/rightUpperArm to the *upper arm*, 右ひじ to the lower arm and
右手首/rightHand/right_wrist to the hand.  This model collapses the whole arm into a
single 右腕 bone, so no hand bone exists and the returned matrix comes back degenerate
(all-zero basis), which is why items do not sit in the hand.

The fix is purely additive: two new bones at the end of the bone list, parented to
右腕/左腕, sitting at the palm (85 % of the shoulder->fingertip axis).  No vertex weights
change, no existing bone index shifts, so the model looks exactly the same -- only the
item anchor appears.
"""
import glob
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/su'
PALM_T = 0.85          # fraction of the arm axis where the palm sits
TAIL_LEN = 1.5         # bone tail length (gives the hand a direction)


def txt(s):
    e = s.encode('utf-8')
    return struct.pack('<i', len(e)) + e


def bone_bytes(name, en, pos, parent, layer, bone_fmt, tail):
    b = bytearray()
    b += txt(name) + txt(en)
    b += struct.pack('<3f', *pos)
    b += struct.pack(bone_fmt, parent)
    b += struct.pack('<i', layer)
    b += struct.pack('<H', 0x0000)      # no tail-bone link, no inherit, no axis, no IK
    b += struct.pack('<3f', *tail)
    return bytes(b)


def palm(pmx, name):
    """Palm position + unit arm direction, measured from the vertices bound to the arm."""
    bi = pmx.bone_index[name]
    bp = pmx.bones[bi]['pos']
    pts = [p for p, w in zip(pmx.pos, pmx.bw) if any(k == bi and wt > 0.5 for k, wt in w)]
    far = max(pts, key=lambda p: (p[0] - bp[0]) ** 2 + (p[1] - bp[1]) ** 2 + (p[2] - bp[2]) ** 2)
    d = [far[i] - bp[i] for i in range(3)]
    L = sum(c * c for c in d) ** 0.5
    u = [c / L for c in d]
    p = [bp[i] + d[i] * PALM_T for i in range(3)]
    return p, u


def patch(path, dst):
    pmx = PMX(path)
    if '右手首' in pmx.bone_index:
        print('%s already has 右手首, skipped' % os.path.basename(path))
        return False

    bis = pmx.globals[5]
    bone_fmt = {1: '<b', 2: '<h', 4: '<i'}[bis]

    d = bytearray(open(path, 'rb').read())
    add = b''
    for side, en in (('右腕', 'RightHand'), ('左腕', 'LeftHand')):
        jp = '右手首' if side == '右腕' else '左手首'
        p, u = palm(pmx, side)
        tail = [u[i] * TAIL_LEN for i in range(3)]
        bi = pmx.bone_index[side]
        add += bone_bytes(jp, en, p, bi, pmx.bones[bi]['layer'], bone_fmt, tail)
        print('  %s parent=%s(%d) pos=(%.2f, %.2f, %.2f)'
              % (jp, side, bi, p[0], p[1], p[2]))

    at = pmx.morph_start
    out = d[:at] + add + d[at:]
    struct.pack_into('<i', out, pmx.bone_count_off, len(pmx.bones) + 2)
    open(dst, 'wb').write(bytes(out))
    print('wrote %s  bones %d -> %d  (+%d bytes)'
          % (os.path.basename(dst), len(pmx.bones), len(pmx.bones) + 2, len(add)))
    return True


if __name__ == '__main__':
    targets = sys.argv[1:] or sorted(glob.glob(os.path.join(OUT, 'su0[0-9].pmx')))
    for t in targets:
        print('==', t)
        dst = t.replace('.pmx', '_hand.pmx')
        patch(t, dst)
