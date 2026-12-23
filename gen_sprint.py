"""Add FK leg tracks (左足/右足) to the sprint VMD so the feet actually step.

The stock sprint.vmd only drives legs through IK bones (左足ＩＫ / 左つま先ＩＫ...),
and this chibi model has no IK bones at all -> feet stay frozen.
We write plain FK displacement tracks on 左足 / 右足 (single-bone rigid weights).
Convention copied from walk.vmd: planted phase slides -Z(front) -> +Z(back),
swing phase goes back -> front with a sine lift, left foot 10 frames out of phase.
"""
import struct, math, shutil, os

SRC = r'E:/HMCL/.minecraft/versions/1.20.1-Fabric-test/3d-skin/EntityPlayer/Su/sprint.vmd'
DST = SRC
BACKUP = r'D:/WorkSpace/MCmods/out/su/sprint_v1_ikonly.vmd'

CYCLE = 20          # frames for one full stride (file loops at 20)
A = 3.0             # stride half-length in MMD units
H = 2.8             # foot lift height
K = 0.25            # pitch compensation: body leans ~15deg, keeps the planted boot level
INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])


def foot_pos(phase):
    """phase in [0,1): 0 = contact at front. Returns (y, z) offset."""
    p = phase % 1.0
    if p < 0.5:                       # stance: slide front -> back, on the ground
        u = p / 0.5
        y, z = 0.0, -A + 2 * A * u
    else:                             # swing: back -> front, lifted
        u = (p - 0.5) / 0.5
        y, z = H * math.sin(math.pi * u), A - 2 * A * u
    return y - K * z, z


def read_vmd(path):
    d = open(path, 'rb').read()
    assert d[:30].startswith(b'Vocaloid Motion Data'), 'not a VMD'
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


def main():
    head, frames, tail = read_vmd(SRC)
    print('read %d keys, tail %d bytes' % (len(frames), len(tail)))

    # drop old FK leg tracks if re-running, keep everything else
    frames = [fr for fr in frames if fr[0] not in ('左足', '右足')]

    added = 0
    for name, offset in (('左足', 0.0), ('右足', 0.5)):
        for f in range(CYCLE + 1):
            y, z = foot_pos(f / CYCLE + offset)
            frames.append((name, f, (0.0, y, z), (0.0, 0.0, 0.0, 1.0)))
            added += 1

    # keep a stable order: bone name, then frame
    order = {}
    for i, fr in enumerate(frames):
        order.setdefault(fr[0], len(order))
    frames.sort(key=lambda fr: (order[fr[0]], fr[1]))

    if not os.path.exists(BACKUP):
        shutil.copyfile(SRC, BACKUP)
    write_vmd(DST, head, frames, tail)
    print('wrote %s  (+%d leg keys, total %d)' % (DST, added, len(frames)))


if __name__ == '__main__':
    main()
