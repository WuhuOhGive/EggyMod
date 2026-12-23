"""Blend the trouser-leg islands between the hip bone and the matching foot bone.

BDEF1 rebinding made the whole island ride the boot, so the top of the trouser
shot up into the body on the lift phase. BDEF2 lets both ends stay put: the bottom
follows the boot, the top stays on 下半身, the middle stretches.

The vertex section grows, so the file is rebuilt: header + vertex section + every
following section copied byte-for-byte (nothing after it stores absolute offsets).
"""
import struct, shutil, os, sys
from mmdlib import PMX

GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer/su00/su00.pmx'
SRC = r'D:/WorkSpace/MCmods/out/su/su_before_rebind.pmx'     # original BDEF1 file
OUT = r'D:/WorkSpace/MCmods/out/su/su_bdef2.pmx'

Y_FOOT = 4.90   # at/below this height the trouser rides the boot 1:1 (about 80% of
                # its vertices, i.e. everything you can actually see above the boot)
Y_HIP = 5.45    # just above the trouser's top ring: only the last sliver stays with
                # 下半身, so the shear is confined to a band hidden inside the shorts


def trouser_verts(pmx):
    hip = set(i for i, w in enumerate(pmx.bw) if w[0][0] == 1)
    par = {i: i for i in hip}

    def find(a):
        while par[a] != a:
            par[a] = par[par[a]]
            a = par[a]
        return a

    for f in pmx.faces:
        for u, v in ((f[0], f[1]), (f[1], f[2]), (f[0], f[2])):
            if u in hip and v in hip:
                ra, rb = find(u), find(v)
                if ra != rb:
                    par[ra] = rb
    groups = {}
    for i in hip:
        groups.setdefault(find(i), []).append(i)
    out = {}
    for v in groups.values():
        xs = [pmx.pos[i][0] for i in v]
        zs = [pmx.pos[i][2] for i in v]
        xc = sum(xs) / len(xs)
        if abs(xc) < 4.0 and -3.0 < min(zs) and max(zs) < 3.0:
            bone = 8 if xc > 0 else 9
            for i in v:
                out[i] = bone
    return out


def main():
    pmx = PMX(SRC)
    target = trouser_verts(pmx)
    print('trouser verts:', len(target))

    d = open(SRC, 'rb').read()
    gc = d[8]
    g = list(d[9:9 + gc])
    bs = g[5]
    bone_fmt = {1: '<b', 2: '<h', 4: '<i'}[bs]
    o = 9 + gc
    for _ in range(4):
        n = struct.unpack_from('<i', d, o)[0]; o += 4 + n
    vtx_start = o
    nv = struct.unpack_from('<i', d, o)[0]; o += 4

    out = bytearray(d[:o])          # header + globals + names + vertex count
    hdr = bytearray(d[:vtx_start])
    body = bytearray()
    n_bdef2 = 0
    for vi in range(nv):
        p0 = o
        o += 12 + 12 + 8 + g[1] * 16
        wt = d[o]; o += 1
        if wt != 0:
            raise SystemExit('vertex %d not BDEF1' % vi)
        o += bs
        raw = d[p0:o]
        edge = d[o:o + 4]
        o += 4
        if vi not in target:
            body += raw
            body += edge
            continue
        y = pmx.pos[vi][1]
        hip_w = (y - Y_FOOT) / (Y_HIP - Y_FOOT)
        hip_w = 0.0 if hip_w < 0 else (1.0 if hip_w > 1 else hip_w)
        body += raw[:12 + 12 + 8 + g[1] * 16]
        body += bytes([1])                                     # BDEF2
        body += struct.pack(bone_fmt, target[vi])              # bone 1: the boot
        body += struct.pack(bone_fmt, 1)                       # bone 2: 下半身
        body += struct.pack('<f', 1.0 - hip_w)                 # PMX 2.0: float is BONE 1's
                                                               # weight, so the boot gets
                                                               # 1-hip_w (1.0 at the bottom)
        body += edge
        n_bdef2 += 1

    rest = d[o:]
    new = bytearray(hdr) + struct.pack('<i', nv) + body + rest
    print('BDEF2 verts: %d   size %d -> %d' % (n_bdef2, len(d), len(new)))
    open(OUT, 'wb').write(bytes(new))

    # verify readable and weights sane
    chk = PMX(OUT)
    assert len(chk.pos) == nv and len(chk.faces) == len(pmx.faces)
    import collections
    c = collections.Counter()
    for i in target:
        ws = chk.bw[i]
        assert len(ws) == 2, (i, ws)
        c[ws[0][0]] += 1
    print('ok: verts %d faces %d, two-bone verts %d' % (len(chk.pos), len(chk.faces), sum(c.values())))
    print('out ->', OUT)


if __name__ == '__main__':
    main()
