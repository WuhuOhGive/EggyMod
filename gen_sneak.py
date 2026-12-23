"""Build sneak.vmd -- the walk cycle played slower, for crouch-walking.

Why this works at all
---------------------
MmdSkin sets layer 2 to State.Sneak whenever `isSneaking() && !isCrawling()`
(AnimationStateManager.updateLayer2Animation), and layer 2 is a plain overlay: bones that
have no key in sneak.vmd keep whatever layer 0 (Walk) produced.  The stock sneak.vmd only
carries センター + 上半身, which is exactly why crouch-walking currently inherits the
full-speed walk swing.  Handing sneak.vmd the arm/leg tracks as well -- time stretched --
overrides them with a slower version, while everything else still comes from Walk.

Only bones that actually exist on this model are written; the walk file's ひじ / 足IK /
finger tracks would be dead weight.
"""
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX, load_vmd, sample

OUT = r'D:/WorkSpace/MCmods/out/su'
SRC = os.path.join(OUT, 'walk.vmd')
DST = os.path.join(OUT, 'sneak.vmd')

OLD = 32        # walk.vmd cycle length
NEW = 44        # 44/30 = 1.467 s per two steps -> 0.73 s per step, 0.727x the walk speed

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])


def read_vmd(path):
    """Split a VMD into (50-byte header, everything after the bone section)."""
    d = open(path, 'rb').read()
    assert d[:30].startswith(b'Vocaloid Motion Data'), 'not a VMD: ' + path
    n = struct.unpack_from('<I', d, 50)[0]
    o = 54 + 111 * n
    return d[:50], d[o:]


def main():
    head, tail = read_vmd(SRC)

    pmx = PMX(os.path.join(OUT, 'su00.pmx'))
    bones = {b['name'] for b in pmx.bones}
    tracks = load_vmd(SRC)
    keep = [k for k in tracks if k in bones]
    skipped = [k for k in tracks if k not in bones]
    print('keeping %d tracks: %s' % (len(keep), ', '.join(sorted(keep))))
    print('skipping %d tracks not on the model: %s'
          % (len(skipped), ', '.join(sorted(skipped)[:6]) + (' ...' if len(skipped) > 6 else '')))

    frames = []
    for f in range(NEW + 1):
        src = f * OLD / float(NEW)
        for name in keep:
            p, q = sample(tracks[name], src)
            frames.append((name, f, p, q))

    order = {n: i for i, n in enumerate(sorted(keep))}
    frames.sort(key=lambda fr: (order[fr[0]], fr[1]))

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
    open(DST, 'wb').write(bytes(out))

    print('wrote %s  %df (%.2fs / two steps)  %.3fx walk speed  %d keys'
          % (os.path.basename(DST), NEW, NEW / 30.0, OLD / float(NEW), len(frames)))


if __name__ == '__main__':
    main()
