"""Build sneak_idle.vmd: the sneak walk clip frozen on one neutral frame.

Used by eggymod: while the player is sneaking but standing still, layer 2 holds this
single-keyframe clip instead of looping walk.vmd.  Frame 9 of walk.vmd is the most
upright, centred pose of the cycle (both feet planted, body sway/bob near zero).

Usage: python gen_sneak_idle.py [frame]
"""
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import load_vmd, sample

ANIMS = r'D:/WorkSpace/MCmods/out/t2/anims'
SRC = os.path.join(ANIMS, 'walk.vmd')
DST = os.path.join(ANIMS, 'sneak_idle.vmd')
PAUSE_FRAME = 9

# same 64-byte interpolation block glb2vmd.py uses
INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107, 107,
                107, 107, 107, 107, 107, 107])


def raw_keys(path):
    d = open(path, 'rb').read()
    n = struct.unpack_from('<I', d, 50)[0]
    o = 54
    out = {}
    for _ in range(n):
        name = d[o:o + 15]
        f = struct.unpack_from('<I', d, o + 15)[0]
        pos = struct.unpack_from('<3f', d, o + 19)
        q = struct.unpack_from('<4f', d, o + 31)
        interp = d[o + 47:o + 111]
        o += 111
        out.setdefault(name, {})[f] = (pos, q, interp)
    return out


def main():
    frame = int(sys.argv[1]) if len(sys.argv) > 1 else PAUSE_FRAME
    keys = raw_keys(SRC)
    tracks = load_vmd(SRC)
    out = bytearray()
    out += b'Vocaloid Motion Data 0002' + b'\x00' * 5
    mn = b'BomberSu'
    out += mn + b'\x00' * (20 - len(mn))
    out += struct.pack('<I', len(keys))
    exact = 0
    for name15, framemap in keys.items():
        nm = name15.split(b'\x00')[0].decode('shift-jis', 'replace')
        if frame in framemap:
            pos, q, interp = framemap[frame]
            exact += 1
        else:
            pos, q = sample(tracks[nm], frame)
            interp = INTERP
        # keep the 15-byte zero-padded name exactly as in the source clip
        out += name15 + struct.pack('<I', 0) + struct.pack('<3f', *pos) \
            + struct.pack('<4f', *q) + interp
    out += b'\x00' * 20  # morph / camera / light / self-shadow sections empty
    with open(DST, 'wb') as f:
        f.write(out)
    print('wrote %s  frame=%d  tracks=%d (exact keys %d)  %d bytes' %
          (DST, frame, len(keys), exact, len(out)))


if __name__ == '__main__':
    main()
