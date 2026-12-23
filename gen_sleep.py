"""Build sleep.vmd: a lying-on-back sleep pose for the converted su model.

MmdSkin falls back to its built-in default_anim/sleep.vmd for the Sleep state when
animations.json has no "sleep" entry.  That clip only rotates the standard MMD root bone
`全ての親`, which this converted PMX does not have (its root is `センター`), so the model
stayed standing in bed.

This script writes our own sleep.vmd: the relaxed pose of idle1 frame 0, with the root
`センター` carrying the same rigid world transform the default clip gives `全ての親`
(+90 deg about X, body shifted along Z so it is centred on the bed), plus a small Y lift
so the back/hood rests on the mattress instead of sinking through it.

Usage: python gen_sleep.py
"""
import math
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX, load_vmd, sample

OUT = r'D:/WorkSpace/MCmods/out/t2'
ANIMS = os.path.join(OUT, 'anims')
PMX_PATH = os.path.join(OUT, 'su00.pmx')
SRC = os.path.join(ANIMS, 'idle1.vmd')
DST = os.path.join(ANIMS, 'sleep.vmd')

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107])

# Same placement the built-in sleep clip applies to `全ての親` on a standard MMD model.
ROT_X90 = (math.sin(math.pi / 4), 0.0, 0.0, math.cos(math.pi / 4))
T_Z = -15.0
SINK = 0.3  # let the back settle slightly into the mattress


def rot_vec(q, v):
    x, y, z, w = q
    vx, vy, vz = v
    tx = 2.0 * (y * vz - z * vy)
    ty = 2.0 * (z * vx - x * vz)
    tz = 2.0 * (x * vy - y * vx)
    return (vx + w * tx + (y * tz - z * ty),
            vy + w * ty + (z * tx - x * tz),
            vz + w * tz + (x * ty - y * tx))


def skinned_max_z(pmx, tracks, names, override):
    rot = [(0.0, 0.0, 0.0, 1.0)] * len(pmx.bones)
    pos = [(0.0, 0.0, 0.0)] * len(pmx.bones)
    for nm, tr in tracks.items():
        bi = names.get(nm)
        if bi is None:
            continue
        p, q = sample(tr, 0)
        pos[bi], rot[bi] = p, q
    for nm, (p, q) in override.items():
        bi = names[nm]
        pos[bi], rot[bi] = p, q
    pmx.bone_world(rot, pos)
    return max(v[2] for v in pmx.skinned())


def main():
    pmx = PMX(PMX_PATH)
    names = {b['name']: i for i, b in enumerate(pmx.bones)}
    tracks = load_vmd(SRC)
    c = pmx.bones[names['センター']]['pos']

    # Rigid world transform R*v + t applied at the root:
    #   R*(v - c) + c + pos = R*v + t   =>   pos = t + (R - I)*c
    rc = rot_vec(ROT_X90, c)
    d = (rc[0] - c[0], rc[1] - c[1], rc[2] - c[2])
    max_z = skinned_max_z(pmx, tracks, names, {'センター': ((0, 0, 0), (0, 0, 0, 1))})
    t_y = max_z - SINK
    center_pos = (0.0, t_y + d[1], T_Z + d[2])

    keys = []
    for nm in sorted(tracks):
        if nm == 'センター':
            pos, q = center_pos, ROT_X90
        else:
            pos, q = sample(tracks[nm], 0)
        nb = nm.encode('shift-jis')
        name = nb + b'\x00' * (15 - len(nb))
        keys.append(name + struct.pack('<I', 0) + struct.pack('<3f', *pos)
                    + struct.pack('<4f', *q) + INTERP)
    out = bytearray()
    out += b'Vocaloid Motion Data 0002' + b'\x00' * 5
    mn = b'BomberSu'
    out += mn + b'\x00' * (20 - len(mn))
    out += struct.pack('<I', len(keys))
    for key in keys:
        out += key
    out += b'\x00' * 20
    with open(DST, 'wb') as f:
        f.write(out)
    print('wrote %s  tracks=%d  center pos=(%.2f, %.2f, %.2f)  t_y=%.2f  %d bytes' %
          (DST, len(keys), center_pos[0], center_pos[1], center_pos[2], t_y, len(out)))


if __name__ == '__main__':
    main()
