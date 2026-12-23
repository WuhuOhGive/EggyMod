"""Write UV morphs into the t2 model (su00/su01/su02) so MmdSkin's expression wheel works.

Same idea as add_expression.py (old su model), adapted to the t2 texture layout:
the four faces sit in the TOP band (v < 0.25), side by side, 256 px each:
    panel 1 (u 0.00..0.25) = smile
    panel 2 (u 0.25..0.50) = closed eyes / wink
    panel 3 (u 0.50..0.75) = toothy grin
    panel 4 (u 0.75..1.00) = crying
The 158 face vertices occupy u 0.0044..0.2456, v 0.0385..0.2428, so a horizontal
UV shift of up to +0.75 keeps every face vertex inside the band (u <= 0.9956).

Weight table and reverse-solved shifts are copied from add_expression.py (verified
against BuiltinExpressionRegistry with nat/T7.java): presets apply several morphs at
once and UV morphs ADD UP, so each morph shift is solved backwards from the weight
product so the weighted sum lands exactly on a panel boundary.

Engine quirk (see add_expression.py): MmdSkin's native morph enum is shifted by one
against the PMX spec - UV must be written as kind 3 or LoadModelPMX returns 0.
"""
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/t2'
SKINS = ('su00', 'su01', 'su02')

# (name, english, panel, raw shift) - identical to add_expression.py
MORPHS = (
    ('smile',     'smile',      3, 0.0000),   # 0.85 * 0        = 0.000 -> panel 1
    # MUST be blinkboth, not blink (auto-blink would hijack a morph named "blink").
    ('blinkboth', 'blink both', 1, 0.2500),   # 1.00 * 0.25     = 0.250 -> panel 2
    ('sad',       'sad',        4, 0.2941),   # 0.85 * 0.2941   = 0.250 -> panel 2
    ('mouthopen', 'mouth open', 2, 0.3333),   # 0.75 * 0.3333   = 0.250 -> panel 2
    ('grin',      'grin',       2, 0.4259),   # .9*.4259+.35*.3333 = 0.500 -> panel 3
    ('laugh',     'laugh',      2, 0.3684),   # .95*.3684+.45*.3333 = 0.500 -> panel 3
    ('angry',     'angry',      2, 0.5882),   # 0.85 * 0.5882   = 0.500 -> panel 3
    ('surprised', 'surprised',  2, 0.2456),   # .95*.2456+.8*.3333 = 0.500 -> panel 3
    ('tears',     'tears',      4, 0.85565),  # .95*.2941 + .55*.85565 = 0.750 -> panel 4
)

KIND_UV = 3  # MmdSkin native enum: 0=Group 1=Position 2=Bone 3=UV


def txt(s, utf8):
    b = s.encode('utf-8' if utf8 else 'utf-16-le')
    return struct.pack('<i', len(b)) + b


def build(skin):
    src = os.path.join(OUT, skin + '.pmx')
    pmx = PMX(src)
    d = bytearray(open(src, 'rb').read())
    existing = struct.unpack_from('<i', d, pmx.morph_start)[0]
    if existing != 0:
        raise SystemExit('%s already has %d morphs; rebuild it with glb2pmx.py first' % (src, existing))
    utf8 = pmx.globals[0] == 1
    ifmt = {1: '<B', 2: '<H', 4: '<I'}[pmx.globals[2]]
    o = pmx.morph_start
    face = [i for i, (u, v) in enumerate(pmx.uv) if v < 0.25 and u < 0.25]
    if not face:
        raise SystemExit('%s: no face vertices in the top-left panel' % src)
    blob = b''
    for name, en, panel, shift in MORPHS:
        body = bytearray()
        body += txt(name, utf8) + txt(en, utf8)
        body += bytes([panel, KIND_UV])
        body += struct.pack('<i', len(face))
        for i in face:
            body += struct.pack(ifmt, i)
            body += struct.pack('<4f', shift, 0.0, 0.0, 0.0)
        blob += body
    out = bytearray(d[:o]) + struct.pack('<i', len(MORPHS)) + blob + bytes(d[o + 4:])
    open(src, 'wb').write(bytes(out))
    print('patched %s  (%d morphs, %d face verts, %d bytes)' % (src, len(MORPHS), len(face), len(out)))


if __name__ == '__main__':
    for skin in SKINS:
        build(skin)
