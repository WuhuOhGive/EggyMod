"""Per-frame sanity dump for the rebuilt foot tracks.

Prints, for each frame: the FK offset we wrote, the boot's lowest world y after skinning,
and which bone the trouser vertices actually follow.  A correct walk has
  * stance foot min-y == 0.000 every frame it is down
  * swing foot min-y rising to the requested lift
  * one full cycle per step (16f of the 32f walk loop)
"""
import struct, math, os, sys
sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/su'
MODEL = PMX(os.path.join(OUT, 'su_bdef2.pmx'))
NAME_OF = {b['name']: i for i, b in enumerate(MODEL.bones)}


def read_vmd(path):
    d = open(path, 'rb').read()
    n = struct.unpack_from('<I', d, 50)[0]
    o, fr = 54, []
    for _ in range(n):
        name = d[o:o + 15].rstrip(b'\x00').decode('shift-jis')
        f = struct.unpack_from('<I', d, o + 15)[0]
        pos = struct.unpack_from('<3f', d, o + 19)
        q = struct.unpack_from('<4f', d, o + 31)
        fr.append((name, f, pos, q))
        o += 111
    return fr


def _lerp(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def _nlerp(q0, q1, t):
    if sum(a * b for a, b in zip(q0, q1)) < 0:
        q1 = tuple(-x for x in q1)
    r = _lerp(q0, q1, t)
    n = math.sqrt(sum(x * x for x in r)) or 1.0
    return tuple(x / n for x in r)


def sample(keys, f):
    if f <= keys[0][0]:
        return keys[0][1], keys[0][2]
    if f >= keys[-1][0]:
        return keys[-1][1], keys[-1][2]
    for i in range(len(keys) - 1):
        f0, p0, q0 = keys[i]
        f1, p1, q1 = keys[i + 1]
        if f0 <= f <= f1:
            t = 0.0 if f1 == f0 else (f - f0) / float(f1 - f0)
            return _lerp(p0, p1, t), _nlerp(q0, q1, t)
    return keys[-1][1], keys[-1][2]


def min_y(frames, bone_idx, verts, f):
    tracks = {}
    for name, ff, pos, q in frames:
        tracks.setdefault(name, []).append((ff, pos, q))
    rot = [(0.0, 0.0, 0.0, 1.0)] * len(MODEL.bones)
    ppos = [(0.0, 0.0, 0.0)] * len(MODEL.bones)
    for nm, tr in tracks.items():
        bi = NAME_OF.get(nm)
        if bi is None:
            continue
        tr.sort(key=lambda k: k[0])
        pv, qv = sample(tr, f)
        ppos[bi] = pv
        rot[bi] = qv
    MODEL.bone_world(rot, ppos)
    m = MODEL._skin[bone_idx]
    return min(m[1][0] * MODEL.pos[i][0] + m[1][1] * MODEL.pos[i][1]
               + m[1][2] * MODEL.pos[i][2] + m[1][3] for i in verts)


def dump(vmd, n):
    frames = read_vmd(vmd)
    print('== %s' % os.path.basename(vmd))
    cols = []
    for side, bi in (('左足', 8), ('右足', 9)):
        verts = [i for i, w in enumerate(MODEL.bw) if w[0][0] == bi]
        tr = sorted([(f, pos) for nm, f, pos, q in frames if nm == side], key=lambda r: r[0])
        cols.append((side, bi, verts, tr))
    print('   f |  L: y     z    miny  |  R: y     z    miny')
    for f in range(0, n + 1):
        line = '%3d |' % f
        for side, bi, verts, tr in cols:
            pv, _ = sample([(ff, p, (0, 0, 0, 1)) for ff, p in tr], f)
            my = min_y(frames, bi, verts, f)
            line += ' %6.2f %6.2f %6.2f |' % (pv[1], pv[2], my)
        print(line)


if __name__ == '__main__':
    dump(os.path.join(OUT, 'walk.vmd'), 32)
