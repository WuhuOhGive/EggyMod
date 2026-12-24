"""Bake the t2 model's right / left arm into a tiny first-person hand mesh.

Run from D:/WorkSpace/MCmods:  python gen_fp_arm.py
Reads out/t2/su00.pmx, writes eggymod/res/assets/eggymod/fp_arm.bin and copies
the three skin textures to eggymod/res/assets/eggymod/textures/entity/fp_su0X.png.

The mesh is baked in the local frame the vanilla first-person arm is rendered in
(ModelPart pixels / 16: right arm box x[-0.5,-0.25], y[0,0.75], z[-0.125,0.125]).
FirstPersonArmMixin draws it at the HEAD of PlayerEntityRenderer.renderRightArm /
renderLeftArm, so all of vanilla's equip / swing transforms still apply.
"""
import os, shutil, struct, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mmdlib import PMX

ROOT = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(ROOT, 'out', 't2')
RES = os.path.join(ROOT, 'eggymod', 'res', 'assets', 'eggymod')

# Uniform MMD-unit -> block scale. The model's hand is a stubby puffy glove; 0.11
# makes it read about the size of the vanilla arm on screen.
SCALE = 0.11
# Centre of the vanilla right/left arm box (x), local y=0 is the top (shoulder),
# +y runs down the arm towards the hand.
ARM_X = 0.375

BONES = {
    'R': ('右肩', '右腕', '右ひじ', '右手首', 'r upperarm_01', 'r forearm_01',
          'r finger0', 'r finger1', 'r_weapon'),
    'L': ('左肩', '左腕', '左ひじ', '左手首', 'l upperarm_01', 'l forearm_01',
          'l finger0', 'l finger1', 'l_weapon'),
}


def build_arm(pmx, index, side):
    bone_ids = {index[n] for n in BONES[side]}
    w = [sum(ww for b, ww in pmx.bw[i] if b in bone_ids) for i in range(len(pmx.pos))]
    tris = [f for f in pmx.faces if sum(w[i] for i in f) / 3.0 > 0.5]
    verts = sorted({i for f in tris for i in f})
    remap = {v: k for k, v in enumerate(verts)}
    xs = [pmx.pos[i][0] for i in verts]
    ys = [pmx.pos[i][1] for i in verts]
    zs = [pmx.pos[i][2] for i in verts]
    xc = (min(xs) + max(xs)) * 0.5
    zc = (min(zs) + max(zs)) * 0.5
    ytop = max(ys)
    cx = -ARM_X if side == 'R' else ARM_X
    n = len(verts)
    pos = []; nor = []; uv = []
    for i in verts:
        x, y, z = pmx.pos[i]
        nx, ny, nz = pmx.nor[i]
        pos.extend(((x - xc) * SCALE + cx, (ytop - y) * SCALE, (z - zc) * SCALE))
        # y is reflected; normals follow and are renormalised
        l = (nx * nx + ny * ny + nz * nz) ** 0.5 or 1.0
        nor.extend((nx / l, -ny / l, nz / l))
        uv.extend(pmx.uv[i])
    # the y-reflect flips winding, swap b/c so the faces stay outward
    idx = []
    for a, b, c in tris:
        idx.extend((remap[a], remap[c], remap[b]))
    return n, len(tris), pos, nor, uv, idx


def main():
    pmx = PMX(os.path.join(SRC, 'su00.pmx'))
    index = {b['name']: i for i, b in enumerate(pmx.bones)}
    arms = [build_arm(pmx, index, 'R'), build_arm(pmx, index, 'L')]

    tex_dir = os.path.join(RES, 'textures', 'entity')
    os.makedirs(tex_dir, exist_ok=True)
    for model in ('su00', 'su01', 'su02'):
        src = os.path.join(SRC, model + '_tex.png')
        shutil.copyfile(src, os.path.join(tex_dir, 'fp_' + model + '.png'))

    out = os.path.join(RES, 'fp_arm.bin')
    with open(out, 'wb') as f:
        f.write(b'FPA1')
        for (n, nt, pos, nor, uv, idx) in arms:
            f.write(struct.pack('<ii', n, nt))
            f.write(struct.pack('<%df' % len(pos), *pos))
            f.write(struct.pack('<%df' % len(nor), *nor))
            f.write(struct.pack('<%df' % len(uv), *uv))
            f.write(struct.pack('<%di' % len(idx), *idx))
    print('wrote', out, os.path.getsize(out), 'bytes')
    for side, (n, nt, *_rest) in zip('RL', arms):
        print(' ', side, 'verts', n, 'tris', nt)


if __name__ == '__main__':
    main()
