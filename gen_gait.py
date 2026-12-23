"""Rebuild the FK foot tracks for walk + sprint with amplitudes the trouser can follow.

The trouser legs are blended (BDEF2) between 下半身 and the matching boot: y<=4.55 rides
the boot 1:1, y>=5.05 stays on the hip. That band is only 0.5 units tall, so any foot
travel bigger than ~1.5 units visibly shears the blend. The old amplitudes (+-1.9 walk,
+-3.0 sprint) were 2-3x that, which is why legs and boots looked out of sync.

Stride is now matched to what the blend can absorb, and the hip twist is kept tiny so it
does not add a second, out-of-phase motion on top.
"""
import struct, math, os, sys
sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/su'
GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/su00'
PMX_PATH = os.path.join(OUT, 'su_bdef2.pmx')

# name, source(backup with old foot tracks), old cycle, new cycle, steps per cycle, stride, lift, hip deg
#
# TEMPO (the thing that was wrong): the stock walk clip is 40f long and in that window the
# arms swing TWICE, the body bobs FOUR times and each foot completes TWO steps (left foot
# z: 0 -> +1.9 @f5 -> -0.95 @f10 -> -1.9 @f15 -> 0 @f20).  One step is therefore 20f of the
# 40f.  When the clip is retimed to 32f a single step is 16f -- but the old generator used
# the whole 32f as one step, so the legs ran at exactly half the arm tempo.  That is the
# "feet are too slow, match the hands" complaint.  steps_per_cycle fixes the phase source.
JOBS = (
    ('walk.vmd',   'walk_noleg.bak',   40, 32, 2, 1.90, 1.35, 3.0),
    ('sprint.vmd', 'sprint_noleg.bak', 20, 14, 1, 3.00, 2.55, 5.0),
)

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])


def read_vmd(path):
    d = open(path, 'rb').read()
    assert d[:30].startswith(b'Vocaloid Motion Data'), 'not a VMD: ' + path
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


def quat_y(deg):
    h = math.radians(deg) * 0.5
    return (0.0, math.sin(h), 0.0, math.cos(h))


def _lerp(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def _nlerp(q0, q1, t):
    if sum(a * b for a, b in zip(q0, q1)) < 0:          # shortest arc
        q1 = tuple(-x for x in q1)
    r = _lerp(q0, q1, t)
    n = math.sqrt(sum(x * x for x in r)) or 1.0
    return tuple(x / n for x in r)


def _sample(keys, f):
    if f <= keys[0][0]:
        return keys[0][1], keys[0][2]
    if f >= keys[-1][0]:
        return keys[-1][1], keys[-1][2]
    for i in range(len(keys) - 1):
        f0, p0, q0 = keys[i]
        f1, p1, q1 = keys[i + 1]
        if f0 <= f <= f1:
            t = 0.0 if f1 == f0 else (f - f0) / (f1 - f0)
            return _lerp(p0, p1, t), _nlerp(q0, q1, t)
    return keys[-1][1], keys[-1][2]


def retime(frames, old_c, new_c, step):
    """Resample every track onto the new (shorter) cycle so the whole body keeps
    one tempo: the stock clip is 40f = 1.33 s per stride, which reads as slow
    motion next to Minecraft's walk speed."""
    tracks, order = {}, []
    for name, f, pos, q in frames:
        if name not in tracks:
            tracks[name] = []
            order.append(name)
        tracks[name].append((f, pos, q))
    out = []
    for name in order:
        keys = sorted(tracks[name], key=lambda k: k[0])
        for nf in range(0, new_c + 1, step):
            pos, q = _sample(keys, nf * old_c / new_c)
            out.append((name, nf, pos, q))
    return out


def ground_lock(frames, side, bone_idx, verts, rounds=2):
    """The body bobs (センター dips / leans), and the boots are its children, so a raw
    FK offset makes the planted foot sink into the ground and pop back up. Here we
    measure the boot's lowest vertex each key and push the offset back up, so the
    stance foot always sits exactly on its target height."""
    tracks = {}
    for name, f, pos, q in frames:
        tracks.setdefault(name, []).append((f, pos, q))
    for tr in tracks.values():
        tr.sort(key=lambda k: k[0])
    name_of = {b['name']: i for i, b in enumerate(MODEL.bones)}

    keys = tracks[side]
    targets = {f: pos[1] for f, pos, q in keys}   # the lift we asked for, kept fixed
    for _ in range(rounds):
        for k, (f, pos, q) in enumerate(keys):
            rot = [(0.0, 0.0, 0.0, 1.0)] * len(MODEL.bones)
            ppos = [(0.0, 0.0, 0.0)] * len(MODEL.bones)
            for nm, tr in tracks.items():
                bi = name_of.get(nm)
                if bi is None:
                    continue
                pv, qv = _sample(tr, f)
                ppos[bi] = pv
                rot[bi] = qv
            MODEL.bone_world(rot, ppos)
            m = MODEL._skin[bone_idx]
            miny = min(m[1][0] * MODEL.pos[i][0] + m[1][1] * MODEL.pos[i][1]
                       + m[1][2] * MODEL.pos[i][2] + m[1][3] for i in verts)
            keys[k] = (f, (pos[0], pos[1] + (targets[f] - miny), pos[2]), q)
    out = []
    for name, f, pos, q in frames:
        if name == side:
            for f2, p2, q2 in keys:
                if f2 == f:
                    out.append((name, f2, p2, q2)); break
        else:
            out.append((name, f, pos, q))
    return out


def build(src, old_c, new_c, steps, A, H, hip_deg, step):
    head, frames, tail = read_vmd(src)
    frames = [fr for fr in frames if fr[0] not in ('左足', '右足', '下半身')]
    frames = retime(frames, old_c, new_c, step)
    cycle = new_c
    span = cycle / float(steps)          # frames per single step -- the arm swing period

    def foot(phase):
        p_ = phase % 1.0
        if p_ < 0.5:                                 # stance: slide front -> back, planted
            u = p_ / 0.5
            lift, z = 0.0, -A + 2 * A * u
        else:                                        # swing: back -> front, lifted
            u = (p_ - 0.5) / 0.5
            lift, z = H * math.sin(math.pi * u), A - 2 * A * u
        return lift, z

    added = 0
    for name, off in (('左足', 0.0), ('右足', 0.5)):
        for f in range(0, cycle + 1, step):
            lift, z = foot(f / span + off)
            frames.append((name, f, (0.0, lift, z), (0.0, 0.0, 0.0, 1.0)))
            added += 1
    for f in range(0, cycle + 1, step):
        deg = hip_deg * math.cos(2.0 * math.pi * f / span)
        frames.append(('下半身', f, (0.0, 0.0, 0.0), quat_y(deg)))
        added += 1

    # keep the planted boot on the floor instead of letting the body bob carry it
    for side, bi in (('左足', 8), ('右足', 9)):
        verts = [i for i, w in enumerate(MODEL.bw) if w[0][0] == bi]
        frames = ground_lock(frames, side, bi, verts)

    order = {}
    for i, fr in enumerate(frames):
        order.setdefault(fr[0], len(order))
    frames.sort(key=lambda fr: (order[fr[0]], fr[1]))
    return head, frames, tail, added


def main():
    global MODEL
    MODEL = PMX(PMX_PATH)
    for dst, src, old_c, new_c, steps, A, H, hip in JOBS:
        step = 1
        head, frames, tail, added = build(os.path.join(OUT, src), old_c, new_c, steps, A, H, hip, step)
        data = (head, frames, tail)
        write_vmd(os.path.join(OUT, dst), *data)
        print('%-11s %df->%df (%.2fs) %d step/loop -> %.2fs per step | stride +-%0.2f lift %0.2f hip %0.0fdeg  +%d keys'
              % (dst, old_c, new_c, new_c / 30.0, steps, new_c / 30.0 / steps, A, H, hip, added))


if __name__ == '__main__':
    main()
