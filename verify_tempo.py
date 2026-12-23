"""Check that the feet keep the same tempo as the arms.

Method: for a track sampled once per frame we project it onto a sine/cosine pair at the
expected step period.  A large amplitude means the track really moves at that tempo; the
angle tells us the phase.  If the feet ran at half speed the foot amplitude at the step
period would collapse while the arm amplitude stayed high -- that was the bug.
"""
import struct, math, os

OUT = r'D:/WorkSpace/MCmods/out/su'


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


def track(frames, name, what):
    rows = sorted([(f, pos, q) for n, f, pos, q in frames if n == name], key=lambda r: r[0])
    if not rows:
        return None
    if what == 'pitch':
        return [(f, math.degrees(2.0 * math.atan2(q[0], q[3]))) for f, pos, q in rows]
    if what == 'y':
        return [(f, pos[1]) for f, pos, q in rows]
    return [(f, pos[2]) for f, pos, q in rows]


def series(keys, n):
    out = []
    for f in range(n + 1):
        if f <= keys[0][0]:
            out.append(keys[0][1]); continue
        if f >= keys[-1][0]:
            out.append(keys[-1][1]); continue
        for i in range(len(keys) - 1):
            f0, v0 = keys[i]
            f1, v1 = keys[i + 1]
            if f0 <= f <= f1:
                t = 0.0 if f1 == f0 else (f - f0) / float(f1 - f0)
                out.append(v0 + (v1 - v0) * t)
                break
    return out


def phasor(v, period):
    """amplitude + phase of the component that repeats every `period` frames"""
    n = len(v) - 1                      # last sample duplicates the first
    s = c = 0.0
    for i in range(n):
        a = 2.0 * math.pi * i / period
        s += v[i] * math.sin(a)
        c += v[i] * math.cos(a)
    return math.hypot(s, c) * 2.0 / n, math.degrees(math.atan2(s, c))


def report(vmd, n, steps):
    frames = read_vmd(vmd)
    period = n / float(steps)
    print('== %-11s %2d frames = %.2fs, %d step(s)/loop -> %.2fs per step'
          % (os.path.basename(vmd), n, n / 30.0, steps, period / 30.0))
    rows = []
    for arm, foot in (('左腕', '左足'), ('右腕', '右足')):
        a = track(frames, arm, 'pitch')
        z = track(frames, foot, 'z')
        lft = track(frames, foot, 'y')
        if a is None or z is None:
            print('   %s / %s: track missing' % (arm, foot)); continue
        av, zv, yv = series(a, n), series(z, n), series(lft, n)
        aa, ap = phasor(av, period)
        za, zp = phasor(zv, period)
        ya, yp = phasor(yv, period)
        lag = ((zp - ap + period / 2.0) % period) - period / 2.0
        rows.append((arm, foot, aa, za, lag, ya))
        print('   %-4s pitch %5.1f deg   |   %-4s z %5.2f u  lift %5.2f u   phase lag %+5.1f f'
              % (arm, aa, foot, za, ya, lag))
        print('        -> foot moves at step tempo with %.0f%% of the arm amplitude'
              % (100.0 * za / aa if aa else 0.0))
    if len(rows) == 2:
        (_, _, aa0, za0, _, _), (_, _, aa1, za1, _, _) = rows
        print('   left/right arm amplitude ratio %.2f (should be ~1.00)' % (aa1 / aa0))
        print('   left/right foot amplitude ratio %.2f (should be ~1.00)' % (za1 / za0))
    print()


if __name__ == '__main__':
    report(os.path.join(OUT, 'walk.vmd'), 32, 2)
    report(os.path.join(OUT, 'sprint.vmd'), 14, 1)
