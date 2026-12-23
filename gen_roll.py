"""Sprint as a roll: tuck the arms and legs away, then tumble the whole body.

Why 上半身 + 下半身 carry the spin instead of the root センター
-------------------------------------------------------------
Rotating a bone happens about that bone's own rest position, and 上半身 / 下半身 share
the exact same rest position, so giving both the same quaternion is an unambiguous rigid
rotation of everything about that point -- no dependence on how the engine pivots the
root.  Every vertex is weighted to one of the children, so nothing is left behind
(センター itself owns 0 vertices).

The spin is then re-centred onto the body's visual centre with a root translation
(t = D - R·D, D = C - P), and the lowest vertex is dropped onto y=0 every frame so the
egg never floats or sinks.  Because the body is not a perfect sphere, that ground lock
also produces the natural rise/fall of a rolling egg for free.
"""
import math
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/su'
SRC = os.path.join(OUT, 'sprint_noleg.bak')      # header / tail donor only
DST = os.path.join(OUT, 'sprint.vmd')

CYCLE = 30          # frames the clip lasts (30f = 1.00 s)
TURNS = 2           # full revolutions per clip -> 2 rev/s, double the first version
TUCK_ARM_X = 6.5    # pull each arm this far towards the centre line
TUCK_LEG_Y = 5.8    # lift each leg up into the body

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])

MODEL = None
IDX = {}


def read_vmd(path):
    d = open(path, 'rb').read()
    assert d[:30].startswith(b'Vocaloid Motion Data'), 'not a VMD: ' + path
    n = struct.unpack_from('<I', d, 50)[0]
    o = 54 + 111 * n
    return d[:50], d[o:]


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


def pose(theta, z_ref=0.0, lock=True):
    """theta in radians (negative = rolling forward, i.e. towards -Z).

    The root offset is chosen so that the body's z centroid never moves (a treadmill
    spin: the egg turns in place and the game supplies the forward travel) and the
    lowest vertex sits exactly on y=0.  Rotation about X never touches x.
    """
    n = len(MODEL.bones)
    rot = [(0.0, 0.0, 0.0, 1.0)] * n
    pos = [(0.0, 0.0, 0.0)] * n
    s, c = math.sin(theta * 0.5), math.cos(theta * 0.5)
    q = (s, 0.0, 0.0, c)
    rot[IDX['上半身']] = q
    rot[IDX['下半身']] = q
    pos[IDX['左腕']] = (-TUCK_ARM_X, 0.0, 0.0)
    pos[IDX['右腕']] = (TUCK_ARM_X, 0.0, 0.0)
    pos[IDX['左足']] = (0.0, TUCK_LEG_Y, 0.0)
    pos[IDX['右足']] = (0.0, TUCK_LEG_Y, 0.0)

    MODEL.bone_world(rot, pos)
    v = MODEL.skinned()
    if lock:
        min_y = min(p[1] for p in v)
        zmean = sum(p[2] for p in v) / len(v)
        pos[IDX['センター']] = (0.0, -min_y, z_ref - zmean)
        MODEL.bone_world(rot, pos)
        v = MODEL.skinned()
    return rot, pos, v


def build():
    global MODEL
    MODEL = PMX(os.path.join(OUT, 'su00.pmx'))
    for i, b in enumerate(MODEL.bones):
        IDX[b['name']] = i

    # rest pose with the limbs tucked away -- its z centroid is what the spin holds still
    _, _, v = pose(0.0, lock=False)
    z_ref = sum(p[2] for p in v) / len(v)
    print('tucked bbox y %.2f..%.2f  z %.2f..%.2f  ->  z centroid held at %.2f'
          % (min(p[1] for p in v), max(p[1] for p in v),
             min(p[2] for p in v), max(p[2] for p in v), z_ref))

    head, tail = read_vmd(SRC)
    frames = []
    track = ('センター', '上半身', '下半身', '左腕', '右腕', '左足', '右足')
    for f in range(CYCLE + 1):
        th = -2.0 * math.pi * TURNS * f / CYCLE
        rot, pos, v = pose(th, z_ref)
        if f in (0, CYCLE // 4, CYCLE // 2, 3 * CYCLE // 4):
            print('  f%-2d theta %+7.1f deg  miny %.3f  ymax %6.2f  zmean %5.2f  z %.2f..%.2f'
                  % (f, math.degrees(th), min(p[1] for p in v),
                     max(p[1] for p in v), sum(p[2] for p in v) / len(v),
                     min(p[2] for p in v), max(p[2] for p in v)))
        for name in track:
            bi = IDX[name]
            frames.append((name, f, pos[bi], rot[bi]))

    order = {n: k for k, n in enumerate(track)}
    frames.sort(key=lambda fr: (order[fr[0]], fr[1]))
    write_vmd(DST, head, frames, tail)
    print('wrote %s  %df (%.2fs/clip)  %d rev/s  %d keys'
          % (os.path.basename(DST), CYCLE, CYCLE / 30.0, TURNS, len(frames)))


if __name__ == '__main__':
    build()
