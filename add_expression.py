"""Write UV morphs into the model so MmdSkin's built-in expression wheel works.

The wheel ships 11 presets; a preset only becomes clickable when *every* core alias
resolves to a morph on the model.  Worse, presets apply several morphs at once with
different weights, and UV morphs ADD UP.  So a morph's shift must be solved backwards
from the weight product so that the weighted sum lands exactly on a panel boundary.

Texture layout: 4 faces, 256 px each, at the bottom (v >= 0.75).
    panel 1 = smile   panel 2 = closed eyes   panel 3 = toothy grin   panel 4 = crying
Face vertices occupy u 0.0044..0.2456, so the largest safe total shift is 0.7544.

Weight table (read out of BuiltinExpressionRegistry):
    smile       core 0.85 * smile
    blink       core 1.00 * blink
    wink_left   core 1.00 * wink
    wink_right  core 1.00 * winkright
    mouth_open  core 0.75 * mouthopen
    grin        core 0.90 * grin      + opt 0.35 * mouthopen
    laugh       core 0.95 * laugh     + opt 0.45 * mouthopen
    surprised   core 0.95 * surprised + opt 0.80 * mouthopen
    angry       core 0.85 * angry
    sad         core 0.85 * sad
    cry         core 0.95 * sad       + opt 0.55 * tears + opt 0.30 * blink
(``cry`` has no own morph: its core alias list starts with the "sad" family, so it
always binds to the sad morph.  A separate "cry" morph would additionally be caught by
cry's own optional token group and double-shift the face.)
"""
import struct, os, sys
sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX

OUT = r'D:/WorkSpace/MCmods/out/su'
SRC = os.path.join(OUT, 'su_bdef2.pmx')

PANEL = 0.25
# (name, english, panel, raw shift)  raw shift is pre-weight, chosen so that every
# preset's weighted sum equals exactly 0 / 0.25 / 0.50 / 0.75 panel widths.
MORPHS = (
    ('smile',     'smile',      3, 0.0000),   # 0.85 * 0        = 0.000 -> panel 1
    # MUST be blinkboth, not blink.  GpuSkinningModelInstance calls
    # SetAutoBlinkEnabled(handle, true) unconditionally, and the native blink
    # timer searches for まばたき / blink / 眨眼 / wink / winkright -- but NOT
    # blinkboth (verified: 40 s of UpdateModel leaves every weight at 0).
    # A morph named "blink" would be hijacked every few seconds: the weight
    # jumps to ~1.0, then resets to 0, dragging the whole face UV by a quarter
    # panel and leaving it stuck between two expressions.
    ('blinkboth', 'blink both', 1, 0.2500),   # 1.00 * 0.25     = 0.250 -> panel 2
    ('sad',       'sad',        4, 0.2941),   # 0.85 * 0.2941   = 0.250 -> panel 2
    ('mouthopen', 'mouth open', 2, 0.3333),   # 0.75 * 0.3333   = 0.250 -> panel 2
    ('grin',      'grin',       2, 0.4259),   # .9*.4259+.35*.3333 = 0.500 -> panel 3
    ('laugh',     'laugh',      2, 0.3684),   # .95*.3684+.45*.3333 = 0.500 -> panel 3
    ('angry',     'angry',      2, 0.5882),   # 0.85 * 0.5882   = 0.500 -> panel 3
    ('surprised', 'surprised',  2, 0.2456),   # .95*.2456+.8*.3333 = 0.500 -> panel 3
    # cry has no "blink" companion any more (blinkboth is not in cry's optional
    # token group), so tears alone must make up the missing 0.075 panel:
    #   0.95*0.2941 + 0.55*x = 0.75  ->  x = 0.85565
    ('tears',     'tears',      4, 0.85565),
)

# Engine quirk: MmdSkin's native layer uses saba's enum, which is shifted by one
# against the PMX spec (0=Group 1=Position 2=Bone 3=UV ...).  UV must be written
# as kind 3, otherwise LoadModelPMX silently fails.
KIND_UV = 3


def txt(s, utf8):
    b = s.encode('utf-8' if utf8 else 'utf-16-le')
    return struct.pack('<i', len(b)) + b


def build(dst):
    pmx = PMX(SRC)
    d = bytearray(open(SRC, 'rb').read())
    utf8 = pmx.globals[0] == 1
    ifmt = {1: '<B', 2: '<H', 4: '<I'}[pmx.globals[2]]
    o = pmx.morph_start
    face = [i for i, (u, v) in enumerate(pmx.uv) if v >= 0.75 and u < 0.25]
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
    open(dst, 'wb').write(bytes(out))
    print('built %s  (%d morphs, %d face verts, %d bytes)' % (dst, len(MORPHS), len(face), len(out)))


if __name__ == '__main__':
    build(os.path.join(OUT, 'su_emo.pmx'))
