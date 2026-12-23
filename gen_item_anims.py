"""Rebuild the item/swing clips so the arm starts (and, for one-shot actions, ends)
at the idle pose.

Why: when a layer-1 clip is entered or left, the *mesh* blends over 0.25 s but
`GetRightHandMat` snaps straight to the target pose.  The held item is drawn from
that matrix, so the item sits up to a whole arm-length away from the visible hand
for a quarter of a second -- the "item leaves the hand when I use it" bug.
Measured with the native engine on stock clips: 12.10 units at t=0, back to 0.99
only after the 0.25 s blend finished.

Fix, data only: anchor the clip on the *idle* arm pose instead of the bind pose.
The clip then begins exactly where layer 0 already has the arm, so the blend has
nothing to disagree about.  One-shot actions also return to the idle pose at the
end, which makes the exit blend seamless too.

  anchored to bind pose : 4.05 units residual (idle arm is 4.45 away from bind)
  anchored to idle pose : 0 divergence, only the constant 0.99 surface offset

Swings need one extra rule: the arm has to stand still for longer than the
0.25 s blend before it starts moving.  Moving during the blend is what peels the
item off, and a stock swing opens at the top of the arc (122 deg) rather than at
idle.  build_swing() therefore rebuilds the arc from idle with a 6-frame hold
(0.2 s) in front, raising to the stock peak, swinging through and settling back.
Native check, idle -> layer1 -> idle: 0.99 / 0.99 / 0.99 (was 12.10 / 12.82),
while the hand still travels 12.4 units mid-swing.

    python gen_item_anims.py            # build into out/su/items
    python gen_item_anims.py deploy     # build + copy into all three skins
"""
import math
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import load_vmd, sample

SRC = r'C:/Users/abc08/AppData/Local/Temp/mmdx/assets/mmdskin/default_anim'
OUT = r'D:/WorkSpace/MCmods/out/su'
GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
SKINS = ('su00', 'su01', 'su02')

# one-shot actions: start at idle, play, come back to idle
TRANSIENT = (
    'Drink.vmd',
)
# these clips are generated from scratch (see build_swing): idle for the first
# 0.2 s, then raise, swing through, and settle back to idle.
SWING = (
    ('swingRight.vmd', '右腕'),
    ('swingLeft.vmd', '左腕'),
    ('itemActive_minecraft.iron_sword_Right_swinging.vmd', '右腕'),
)
# frames: idle hold, raise, swing, settle.  The hold must outlast the 0.25 s
# layer blend (30 fps -> 7.5 frames), otherwise the arm starts moving while the
# mesh is still catching up and the item peels off the hand again.
SWING_TIMING = (6, 5, 4, 9)
# poses the game holds while the key is down: start at idle, then stay put
HELD = (
    'itemActive_minecraft.bow_Left_using.vmd',
    'itemActive_minecraft.shield_Right_using.vmd',
    'itemActive_minecraft.shield_Left_using.vmd',
)

# 1 s+ "use" clips can afford to wait the blend out, so they stay glued exactly.
USE_HOLD, USE_RAMP = 9, 11
MIN_LEN = USE_HOLD + USE_RAMP + 4

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])

IDENT = ((0.0, 0.0, 0.0), (0.0, 0.0, 0.0, 1.0))


def smooth(t):
    return t * t * (3.0 - 2.0 * t)


def q_nlerp(a, b, s):
    if s <= 0.0:
        return a
    if s >= 1.0:
        return b
    if sum(x * y for x, y in zip(a, b)) < 0.0:
        b = tuple(-c for c in b)
    r = tuple(x + (y - x) * s for x, y in zip(a, b))
    n = math.sqrt(sum(c * c for c in r)) or 1.0
    return tuple(c / n for c in r)


def envelope(f, n, both_ends, hold, ramp):
    if f <= hold:
        return 0.0
    if f < hold + ramp:
        return smooth((f - hold) / float(ramp))
    if both_ends:
        left = n - f
        if left <= 0:
            return 0.0
        if left < ramp:
            return smooth(left / float(ramp))
    return 1.0


def read_vmd(path):
    d = open(path, 'rb').read()
    assert d[:30].startswith(b'Vocaloid Motion Data'), path
    n = struct.unpack_from('<I', d, 50)[0]
    o = 54
    frames = []
    for _ in range(n):
        name = d[o:o + 15]
        f = struct.unpack_from('<I', d, o + 15)[0]
        pos = struct.unpack_from('<3f', d, o + 19)
        q = struct.unpack_from('<4f', d, o + 31)
        frames.append((name.rstrip(b'\x00').decode('shift-jis'), f, pos, q))
        o += 111
    return d[:50], frames, d[o:]


def write_vmd(path, head, frames, tail):
    out = bytearray(head)
    out += struct.pack('<I', len(frames))
    for name, f, pos, q in frames:
        nb = name.encode('shift-jis')[:15]
        out += nb + b'\x00' * (15 - len(nb))
        out += struct.pack('<I', f)
        out += struct.pack('<3f', *pos)
        out += struct.pack('<4f', *q)
        out += INTERP
    out += tail
    open(path, 'wb').write(bytes(out))


def anchor_of(idle):
    """Bone -> (pos, quat) as the character stands in idle."""
    return {name: (sample(tr, 0)[0], sample(tr, 0)[1]) for name, tr in idle.items()}


def build(name, idle_anchor, both_ends, hold, ramp):
    head, frames, tail = read_vmd(os.path.join(SRC, name))
    n = max(f for _, f, _, _ in frames)

    # very short held poses (a 5-frame shield guard) get stretched so the ramp fits
    if n + 1 < MIN_LEN:
        scale = MIN_LEN / float(n + 1)
        by_bone = {}
        for nm, f, pos, q in frames:
            by_bone.setdefault(nm, []).append((f, pos, q))
        stretched = []
        for i in range(MIN_LEN):
            src_f = min(float(n), i / scale)
            for nm, keys in by_bone.items():
                keys.sort(key=lambda k: k[0])
                pos, q = interp(keys, src_f)
                stretched.append((nm, i, pos, q))
        frames, n = stretched, MIN_LEN - 1

    out = []
    for nm, f, pos, q in frames:
        ap, aq = idle_anchor.get(nm, IDENT)
        s = envelope(f, n, both_ends, hold, ramp)
        p = tuple(ap[k] + (pos[k] - ap[k]) * s for k in range(3))
        out.append((nm, f, p, q_nlerp(aq, q, s)))
    return head, out, tail, n


def build_swing(name, idle_anchor, bone):
    """Idle -> raise -> swing through -> idle, one key per frame.

    The stock clips open at the top of the swing (122 deg) instead of at the idle
    pose, which is what makes the item jump a whole arm away the moment the layer
    is entered.  Rebuilding the arc from idle keeps the hand matrix and the mesh
    in agreement at both ends; the front hold covers the 0.25 s layer blend so the
    arm is still standing still while the blend finishes.
    """
    head, frames, tail = read_vmd(os.path.join(SRC, name))
    keys = {}
    for nm, f, pos, q in frames:
        if nm == bone and f >= 0:
            keys[f] = (pos, q)
    if not keys:
        return None
    order = sorted(keys)
    up = keys[order[0]]                       # arm raised, start of the stock clip
    down = keys[order[1] if len(order) > 1 else order[0]]   # swung through
    ap, aq = idle_anchor.get(bone, IDENT)

    hold, lift, swing, settle = SWING_TIMING
    total = hold + lift + swing + settle
    out = []
    for i in range(total + 1):
        if i <= hold:
            p, q = ap, aq
        elif i <= hold + lift:
            s = smooth((i - hold) / float(lift))
            p = tuple(ap[k] + (up[0][k] - ap[k]) * s for k in range(3))
            q = q_nlerp(aq, up[1], s)
        elif i <= hold + lift + swing:
            s = smooth((i - hold - lift) / float(swing))
            p = tuple(up[0][k] + (down[0][k] - up[0][k]) * s for k in range(3))
            q = q_nlerp(up[1], down[1], s)
        else:
            s = smooth((i - hold - lift - swing) / float(settle))
            p = tuple(down[0][k] + (ap[k] - down[0][k]) * s for k in range(3))
            q = q_nlerp(down[1], aq, s)
        out.append((bone, i, p, q))
    return head, out, tail, total


def interp(keys, f):
    if f <= keys[0][0]:
        return keys[0][1], keys[0][2]
    if f >= keys[-1][0]:
        return keys[-1][1], keys[-1][2]
    for i in range(len(keys) - 1):
        f0, p0, q0 = keys[i]
        f1, p1, q1 = keys[i + 1]
        if f0 <= f <= f1:
            t = 0.0 if f1 == f0 else (f - f0) / (f1 - f0)
            return (tuple(p0[k] + (p1[k] - p0[k]) * t for k in range(3)),
                    q_nlerp(q0, q1, t))
    return keys[-1][1], keys[-1][2]


def main():
    idle = load_vmd(os.path.join(SRC, 'idle.vmd'))
    idle_anchor = anchor_of(idle)
    dst = os.path.join(OUT, 'items')
    if not os.path.isdir(dst):
        os.makedirs(dst)
    built = []
    for name, bone in SWING:
        src = os.path.join(SRC, name)
        if not os.path.exists(src):
            print('skip %s (no default)' % name)
            continue
        made = build_swing(name, idle_anchor, bone)
        if made is None:
            print('skip %s (no %s track)' % (name, bone))
            continue
        head, frames, tail, n = made
        write_vmd(os.path.join(dst, name), head, frames, tail)
        built.append(name)
        print('%-48s %4df  swing on %s  %s' % (name, n, bone, SWING_TIMING))

    for name in TRANSIENT + HELD:
        src = os.path.join(SRC, name)
        if not os.path.exists(src):
            print('skip %s (no default)' % name)
            continue
        both = name in TRANSIENT
        hold, ramp = USE_HOLD, USE_RAMP
        head, frames, tail, n = build(name, idle_anchor, both, hold, ramp)
        write_vmd(os.path.join(dst, name), head, frames, tail)
        built.append(name)
        print('%-48s %4df  %s  hold %d ramp %d' % (name, n, 'in+out' if both else 'in only', hold, ramp))

    if 'deploy' in sys.argv:
        for skin in SKINS:
            for name in built:
                with open(os.path.join(dst, name), 'rb') as fh:
                    data = fh.read()
                with open(os.path.join(GAME, skin, name), 'wb') as fh:
                    fh.write(data)
            print('deployed %d files -> %s' % (len(built), skin))


if __name__ == '__main__':
    main()
