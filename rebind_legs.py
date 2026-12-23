"""Rebind the two trouser-leg islands from 下半身 to the matching foot bone.

The mesh has no thigh: 下半身 only owns the shorts (two islands above each boot).
The boots (左足/右足) translate with the stride while those islands stayed frozen,
so the boots slid out from under their own trouser leg and a gap appeared.

Since every vertex is BDEF1 (single bone, fixed size), we can rewrite just the
bone-index bytes in place: the file length and every following section stay intact.

Only islands that sit above a boot are touched (|xc| < 4 and z within +-3);
the 210-vertex pouch far out at x=-6.3 and the 11-vertex piece at z=+7 stay on 下半身.
"""
import struct, shutil, os
from mmdlib import PMX

GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/su00/su00.pmx'
BAK = r'D:/WorkSpace/MCmods/out/su/su_before_rebind.pmx'
LEFT, RIGHT = 8, 9


def islands(pmx, bone):
    hip = set(i for i, w in enumerate(pmx.bw) if len(w) == 1 and w[0][0] == bone)
    par = {i: i for i in hip}

    def find(a):
        while par[a] != a:
            par[a] = par[par[a]]
            a = par[a]
        return a

    def uni(a, b):
        ra, rb = find(a), find(b)
        if ra != rb:
            par[ra] = rb

    for f in pmx.faces:
        a, b, c = f
        if a in hip and b in hip: uni(a, b)
        if b in hip and c in hip: uni(b, c)
        if a in hip and c in hip: uni(a, c)
    g = {}
    for i in hip:
        g.setdefault(find(i), []).append(i)
    return list(g.values())


def main():
    pmx = PMX(GAME)
    groups = islands(pmx, 1)
    target = {}          # vertex index -> new bone
    for v in groups:
        xs = [pmx.pos[i][0] for i in v]
        zs = [pmx.pos[i][2] for i in v]
        xc = sum(xs) / len(xs)
        if abs(xc) < 4.0 and -3.0 < min(zs) and max(zs) < 3.0:
            nb = LEFT if xc > 0 else RIGHT
            for i in v:
                target[i] = nb
    print('rebinding %d verts  (left %d / right %d)' % (
        len(target), sum(1 for b in target.values() if b == LEFT),
        sum(1 for b in target.values() if b == RIGHT)))

    d = bytearray(open(GAME, 'rb').read())
    o = 8
    gc = d[o]; o += 1 + gc
    for _ in range(4):
        n = struct.unpack_from('<i', d, o)[0]; o += 4 + n
    g = list(d[9:9 + d[8]])
    bis = g[5]
    bone_fmt = {1: '<b', 2: '<h', 4: '<i'}[bis]
    bone_size = {1: 1, 2: 2, 4: 4}[bis]
    nv = struct.unpack_from('<i', d, o)[0]; o += 4
    changed = 0
    for vi in range(nv):
        o += 12 + 12 + 8 + g[1] * 16
        wt = d[o]; o += 1
        if wt != 0:
            raise SystemExit('vertex %d is not BDEF1 (type %d) - abort' % (vi, wt))
        if vi in target:
            struct.pack_into(bone_fmt, d, o, target[vi])
            changed += 1
        o += bone_size
        o += 4
    print('bytes patched:', changed)
    import sys
    if '--apply' not in sys.argv:
        print('dry run - nothing written (pass --apply)')
        return
    if not os.path.exists(BAK):
        shutil.copyfile(GAME, BAK)
    open(GAME, 'wb').write(bytes(d))
    print('written', GAME)


if __name__ == '__main__':
    main()
