"""Build the three Su skins (su00 / su01 / su02).

Each skin is a copy of the finished su_emo.pmx whose single texture-table entry is
renamed (length-preserving, so no offsets shift) and paired with its own diffuse png.
Unique texture file names are deliberate: TextureRepository caches GPU textures by
path string, and identical names are easy to get wrong when eyeballing the folders.
"""
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/su'
SRC_PMX = os.path.join(OUT, 'su_emo.pmx')
OLD_TEX = b'su_tex.png'

SKINS = (
    ('su00', 'su00_tex.png', os.path.join(OUT, 'su_tex.png')),
    ('su01', 'su01_tex.png', r'C:/Users/abc08/Desktop/Su-2nd.png'),
    ('su02', 'su02_tex.png', r'C:/Users/abc08/Desktop/Su-3rd.png'),
)


def find_texture_entry(d):
    """Walk the PMX up to the texture table, return (offset, count_of_entries)."""
    gc = d[8]
    g = list(d[9:9 + gc])
    o = 9 + gc
    isz = g[2]                     # vertex index width (2 here)
    bsz = g[5]                     # bone index width used inside vertex weights

    def read_text(o):
        n = struct.unpack_from('<i', d, o)[0]
        return d[o + 4:o + 4 + n], o + 4 + n

    for _ in range(4):             # name_jp / name_en / comment_jp / comment_en
        _, o = read_text(o)

    nv = struct.unpack_from('<i', d, o)[0]
    o += 4
    for _ in range(nv):
        o += 12 + 12 + 8 + g[1] * 16
        wb = d[o]
        o += 1
        if wb == 0:
            o += bsz
        elif wb == 1:
            o += bsz * 2 + 4
        elif wb == 2:
            o += bsz * 4 + 16
        elif wb == 3:
            o += bsz * 2 + 4 + 36
        o += 4                     # edge scale
    nf = struct.unpack_from('<i', d, o)[0]
    o += 4 + isz * nf
    nt = struct.unpack_from('<i', d, o)[0]
    o += 4
    return o, nt


def build():
    d = bytearray(open(SRC_PMX, 'rb').read())
    off, nt = find_texture_entry(d)
    assert nt == 1, 'expected exactly one texture entry, got %d' % nt
    raw_len = struct.unpack_from('<i', d, off)[0]
    cur = bytes(d[off + 4:off + 4 + raw_len])
    assert cur == OLD_TEX, 'unexpected texture entry %r' % cur
    print('texture table: 1 entry at %d -> %s' % (off, cur.decode()))

    for folder, tex_name, tex_path in SKINS:
        enc = tex_name.encode('utf-8')
        # The texture entry is the only one in its section, so growing the string just
        # shifts everything after it. PMX stores no absolute file offsets, only indices,
        # so the tail can be moved freely.
        out = bytes(d[:off]) + struct.pack('<i', len(enc)) + enc + bytes(d[off + 4 + raw_len:])

        pmx_path = os.path.join(OUT, folder + '.pmx')
        open(pmx_path, 'wb').write(bytes(out))

        dst_tex = os.path.join(OUT, tex_name)
        open(dst_tex, 'wb').write(open(tex_path, 'rb').read())

        chk = PMX(pmx_path)
        assert chk.textures == [tex_name], chk.textures
        print('  %-6s pmx %7d bytes  tex %-14s <- %s  (%d verts, %d bones)'
              % (folder, len(out), tex_name, os.path.basename(tex_path),
                 len(chk.pos), len(chk.bones)))


if __name__ == '__main__':
    build()
