"""Give the hip bone (下半身) a walk/sprint motion so the legs move with the feet.

The model has no thigh geometry: 下半身 holds the little 541-vertex "shorts" ring,
and 左足/右足 hold the two boots as their children. Adding a Y-axis hip twist makes
that ring (and the boots hanging under it) swing with the stride, instead of the
boots sliding under a frozen body.

Pure Y-axis rotation: it never changes vertex height, so the boots cannot sink into
the ground. Amplitude is small on purpose (the boots are only 6 units apart).
"""
import struct, math, shutil, os

GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/su00'
OUT = r'D:/WorkSpace/MCmods/out/su'

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])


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


def quat_y(deg):
    h = math.radians(deg) * 0.5
    return (0.0, math.sin(h), 0.0, math.cos(h))


def add_hip(path, cycle, amp_deg, peak, segs):
    head, frames, tail = read_vmd(path)
    frames = [fr for fr in frames if fr[0] != '下半身']
    step = cycle // segs
    for k in range(segs + 1):
        t = k * step
        deg = amp_deg * math.cos(2.0 * math.pi * (t - peak) / cycle)
        frames.append(('下半身', t, (0.0, 0.0, 0.0), quat_y(deg)))
    order = {}
    for i, fr in enumerate(frames):
        order.setdefault(fr[0], len(order))
    frames.sort(key=lambda fr: (order[fr[0]], fr[1]))
    write_vmd(path, head, frames, tail)
    return len(frames)


def main():
    for name, cycle, amp, peak, segs in (('walk.vmd', 40, 5.0, 15, 8),
                                         ('sprint.vmd', 20, 8.0, 0, 10)):
        p = os.path.join(GAME, name)
        bak = os.path.join(OUT, name.replace('.vmd', '_noleg.bak'))
        if not os.path.exists(bak):
            shutil.copyfile(p, bak)
        n = add_hip(p, cycle, amp, peak, segs)
        print('%-11s hip twist %+0.1fdeg peak@f%d  -> %d keys' % (name, amp, peak, n))


if __name__ == '__main__':
    main()
