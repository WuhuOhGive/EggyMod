"""Walk a PMX file section by section and print where each one starts.

Anything unexpected here (a section landing mid-data, counts that make no sense) means the
file is malformed; if everything lines up then the engine simply wants a different morph
record layout than the spec I assumed.
"""
import struct, sys


def walk(path):
    d = open(path, 'rb').read()
    o = 0
    print('== %s  (%d bytes)' % (path, len(d)))
    print('  magic %r version %.1f' % (d[:4], struct.unpack_from('<f', d, 4)[0]))
    o = 8
    gc = d[o]; o += 1
    g = list(d[o:o + gc]); o += gc
    print('  header globals %s   (enc=%d addUV=%d vtxIdx=%d tex=%d mat=%d bone=%d morph=%d rigid=%d)'
          % (g, g[0], g[1], g[2], g[3], g[4], g[5], g[6], g[7]))
    utf8 = g[0] == 1
    isz = {1: 1, 2: 2, 4: 4}[g[2]]
    ifmt = {1: '<B', 2: '<H', 4: '<I'}[g[2]]

    def txt():
        nonlocal o
        n = struct.unpack_from('<i', d, o)[0]; o += 4
        s = d[o:o + n].decode('utf-8' if utf8 else 'utf-16-le', 'replace'); o += n
        return s

    info = [txt() for _ in range(4)]
    print('  info %s' % info[:2])

    nv = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  vertices      @%-7d n=%d' % (o - 4, nv))
    for _ in range(nv):
        o += 12 + 12 + 8 + g[1] * 16
        wb = d[o]; o += 1
        o += isz if wb == 0 else (isz * 2 + 4 if wb == 1 else isz * wb + 4 * wb)
        o += 4

    nf = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  faces         @%-7d n=%d' % (o - 4, nf))
    o += nf * isz

    nt = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  textures      @%-7d n=%d' % (o - 4, nt))
    for _ in range(nt):
        txt()

    nm = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  materials     @%-7d n=%d' % (o - 4, nm))
    tfmt_sz = {1: 1, 2: 2}[g[3]]
    for _ in range(nm):
        txt(); txt()
        o += 16 + 16 + 12 + 1 + 20 + tfmt_sz + tfmt_sz + 1 + 1 + 1
        txt()
        o += 4

    nb = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  bones         @%-7d n=%d' % (o - 4, nb))
    bsz = {1: 1, 2: 2, 4: 4}[g[5]]
    bfmt = {1: '<b', 2: '<h', 4: '<i'}[g[5]]
    for _ in range(nb):
        txt(); txt()
        o += 12
        o += bsz
        o += 4
        fl = struct.unpack_from('<H', d, o)[0]; o += 2
        o += 12
        if fl & 0x0001: o += bsz
        if fl & 0x0100: o += bsz + 4
        if fl & 0x0200: o += 12
        if fl & 0x0400: o += 24
        if fl & 0x0800: o += 4
        if fl & 0x2000:
            o += bsz + 4 + 4
            links = struct.unpack_from('<i', d, o)[0]; o += 4
            for _ in range(links):
                o += bsz
                lim = d[o]; o += 1
                if lim: o += 24

    print('  -> bones end at %d' % o)
    nmorph = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  morphs        @%-7d n=%d' % (o - 4, nmorph))

    def skip_uv(cnt):
        nonlocal o
        o += cnt * (isz + 16)

    for k in range(nmorph):
        st = o
        name = txt(); en = txt()
        panel = d[o]; kind = d[o + 1]; o += 2
        cnt = struct.unpack_from('<i', d, o)[0]; o += 4
        print('     [%d] @%-7d %-8s panel=%d kind=%d n=%d' % (k, st, name, panel, kind, cnt))
        if kind == 0:
            o += cnt * (isz + 12)
        elif 2 <= kind <= 6:
            skip_uv(cnt)
        elif kind == 1:
            o += cnt * (isz + 12 + 16)
        else:
            print('     !! unexpected kind'); return
    print('  morphs end at %d' % o)

    nd = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  display       @%-7d n=%d' % (o - 4, nd))
    for _ in range(nd):
        txt(); txt()
        o += 1
        c = struct.unpack_from('<i', d, o)[0]; o += 4 + c * isz
    nr = struct.unpack_from('<i', d, o)[0]; o += 4
    print('  rigidbodies   @%-7d n=%d' % (o - 4, nr))
    print('  tail remaining %d bytes' % (len(d) - o))


if __name__ == '__main__':
    for p in sys.argv[1:]:
        walk(p)
        print()
