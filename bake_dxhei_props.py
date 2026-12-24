"""Bake the two 蛋小黑 props (thrown salted fish + jack-in-the-box) into runtime meshes/textures.

Outputs DXM1 multi-submesh meshes (one optional vertex-animation track per submesh) and
downscaled 128px diffuse textures to both the Fabric bomber resources and the Forge res tree:

  assets/bomber/models/xianyu.mesh          assets/bomber/textures/entity/xianyu.png
  assets/bomber/models/jingxiahezi.mesh     assets/bomber/textures/entity/jingxiahezi_{0,1,2}.png

DXM1 layout (little endian):
    char[4]  "DXM1"
    u32      frameCount (0 = static)
    u32      subCount
    per submesh header:
        str name (u32 len + utf8)
        str tex  (u32 len + utf8, path under the bomber namespace)
        u32 vcount, u32 icount, u8 animated
    per submesh payload:
        u32 indices[icount]
        8 floats per vertex: x, y, z, u, v, nx, ny, nz   (static / frame 0)
        if animated: frameCount * vcount * 3 floats (x, y, z per frame)
"""
import json
import math
import os
import struct
import sys
import shutil

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from glb2pmx import Glb, mat_vec3

from PIL import Image

SRC = r'D:/abc08/Videos/待办/蛋小黑'
FISH_GLB = os.path.join(SRC, '咸鱼_1技能投掷.glb')
BOX_GLB = os.path.join(SRC, '惊吓箱_蛋小黑大招.glb')

BASES = [
    r'D:/WorkSpace/MCmods/bomber/src/main/resources/assets/bomber',
    r'D:/WorkSpace/MCmods/eggymod-forge/res/assets/bomber',
]
TEX_SIZE = 128


def _str(s):
    b = s.encode('utf-8')
    return struct.pack('<I', len(b)) + b


def read_glb_raw(path):
    data = open(path, 'rb').read()
    magic, ver, length = struct.unpack('<III', data[:12])
    assert magic == 0x46546C67
    off = 12
    gltf = bn = None
    while off < length:
        cl, ct = struct.unpack('<II', data[off:off + 8])
        pl = data[off + 8:off + 8 + cl]
        if ct == 0x4E4F534A:
            gltf = json.loads(pl)
        elif ct == 0x004E4942:
            bn = pl
        off += 8 + cl
    return gltf, bn


def raw_acc(g, bn, index):
    a = g['accessors'][index]
    v = g['bufferViews'][a['bufferView']]
    n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}[a['type']]
    fmt = {5126: ('f', 4), 5123: ('H', 2), 5125: ('I', 4), 5121: ('B', 1)}[a['componentType']]
    st = v.get('byteOffset', 0) + a.get('byteOffset', 0)
    stride = v.get('byteStride') or n * fmt[1]
    return [struct.unpack_from('<' + fmt[0] * n, bn, st + i * stride) for i in range(a['count'])]


def extract_texture(g, bn, image_index, base_off=0):
    img = g['images'][image_index]
    bv = g['bufferViews'][img['bufferView']]
    st = base_off + bv.get('byteOffset', 0)
    return bn[st:st + bv['byteLength']]


def save_texture(png_bytes, rel_path):
    import io
    im = Image.open(io.BytesIO(png_bytes)).convert('RGBA')
    if im.width > TEX_SIZE:
        im = im.resize((TEX_SIZE, TEX_SIZE), Image.LANCZOS)
    for base in BASES:
        out = os.path.join(base, rel_path)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        im.save(out)
    print('texture %s (%dx%d)' % (rel_path, im.width, im.height))


def write_mesh(rel_path, frame_count, subs):
    """subs: list of dict(name, tex, animated, indices, static=[(x,y,z,u,v,nx,ny,nz)], frames=[ [xyz...] ])"""
    out = bytearray()
    out += b'DXM1' + struct.pack('<II', frame_count, len(subs))
    for s in subs:
        out += _str(s['name']) + _str(s['tex'])
        out += struct.pack('<IIB', len(s['static']), len(s['indices']), 1 if s['animated'] else 0)
    for s in subs:
        out += struct.pack('<%dI' % len(s['indices']), *s['indices'])
        for row in s['static']:
            out += struct.pack('<8f', *row)
        if s['animated']:
            for fr in s['frames']:
                out += struct.pack('<%df' % len(fr), *fr)
    for base in BASES:
        p = os.path.join(base, rel_path)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'wb') as fh:
            fh.write(out)
    print('mesh %s: %d submeshes, %d frames, %.1f KB' % (
        rel_path, len(subs), frame_count, len(out) / 1024.0))


def bake_fish():
    g, bn = read_glb_raw(FISH_GLB)
    pr = g['meshes'][0]['primitives'][0]
    pos = raw_acc(g, bn, pr['attributes']['POSITION'])
    nor = raw_acc(g, bn, pr['attributes']['NORMAL'])
    uv = raw_acc(g, bn, pr['attributes']['TEXCOORD_0'])
    idx = [i[0] for i in raw_acc(g, bn, pr['indices'])]
    xs = [p[0] for p in pos]; ys = [p[1] for p in pos]; zs = [p[2] for p in pos]
    cx = (min(xs) + max(xs)) / 2.0
    cy = (min(ys) + max(ys)) / 2.0
    cz = (min(zs) + max(zs)) / 2.0
    ext = max(max(xs) - min(xs), max(ys) - min(ys), max(zs) - min(zs), 1e-6)
    # fish faces along -Z (glTF forward is +Z in these exports is unknown); travel direction
    # is handled in the renderer's yaw, the geometry is only centred and scaled to 1 unit long.
    static = []
    for i in range(len(pos)):
        p = pos[i]
        n = nor[i]
        nl = math.sqrt(sum(c * c for c in n)) or 1.0
        static.append((
            (p[0] - cx) / ext, (p[1] - cy) / ext, (p[2] - cz) / ext,
            uv[i][0], uv[i][1],
            n[0] / nl, n[1] / nl, n[2] / nl,
        ))
    mat = g['materials'][pr['material']]
    tex_i = g['textures'][mat['pbrMetallicRoughness']['baseColorTexture']['index']]['source']
    save_texture(extract_texture(g, bn, tex_i), 'textures/entity/xianyu.png')
    write_mesh('models/xianyu.mesh', 0, [dict(
        name='xianyu', tex='textures/entity/xianyu.png', animated=False,
        indices=idx, static=static)])


def _mul4(a, b):
    return [[sum(a[r][k] * b[k][c] for k in range(4)) for c in range(4)] for r in range(4)]


def bake_box():
    glb = Glb(BOX_GLB)
    mesh = glb.json['meshes'][0]
    prims = mesh['primitives']
    anim = 'appear'
    frames = glb.anim_frames(anim) + 1
    print('box appear frames:', frames)

    # per-joint skinning matrix G(joint) * inverseBind(joint) per frame
    skin_mats = []
    for f in range(frames):
        G = glb.anim_global(anim, f)
        mats = []
        for ji, node_i in enumerate(glb.joints):
            m = _mul4(G[node_i], glb.ibm[ji])
            mats.append(m)
        skin_mats.append(mats)

    subs = []
    bounds = None
    for pi, pr in enumerate(prims):
        pos = glb.read_acc(pr['attributes']['POSITION'])
        nor = glb.read_acc(pr['attributes']['NORMAL'])
        uv = glb.read_acc(pr['attributes']['TEXCOORD_0'])
        joints = glb.read_acc(pr['attributes']['JOINTS_0'])
        weights = glb.read_acc(pr['attributes']['WEIGHTS_0'])
        idx0 = [x[0] for x in glb.read_acc(pr['indices'])]
        # compact to referenced vertices
        remap = {}
        idx = []
        for v in idx0:
            if v not in remap:
                remap[v] = len(remap)
            idx.append(remap[v])
        used = sorted(remap.keys(), key=lambda v: remap[v])

        frame_pos = []
        for f in range(frames):
            sm = skin_mats[f]
            fp = []
            for vi in used:
                p = pos[vi]
                acc = [0.0, 0.0, 0.0]
                for ji, w in zip(joints[vi], weights[vi]):
                    if w <= 1e-6:
                        continue
                    m = sm[int(ji)]
                    acc[0] += w * (m[0][0] * p[0] + m[0][1] * p[1] + m[0][2] * p[2] + m[0][3])
                    acc[1] += w * (m[1][0] * p[0] + m[1][1] * p[1] + m[1][2] * p[2] + m[1][3])
                    acc[2] += w * (m[2][0] * p[0] + m[2][1] * p[1] + m[2][2] * p[2] + m[2][3])
                fp.append(tuple(acc))
            frame_pos.append(fp)
        for fp in frame_pos:
            for p in fp:
                if bounds is None:
                    bounds = [list(p), list(p)]
                else:
                    for k in range(3):
                        bounds[0][k] = min(bounds[0][k], p[k])
                        bounds[1][k] = max(bounds[1][k], p[k])
        subs.append(dict(prim=pr, used=used, idx=idx, frame_pos=frame_pos,
                         nor=nor, uv=uv, pi=pi))
        print('prim %d: %d/%d verts, %d tris' % (pi, len(used), len(pos), len(idx) // 3))

    xs = [bounds[0][0], bounds[1][0]]
    ys = [bounds[0][1], bounds[1][1]]
    zs = [bounds[0][2], bounds[1][2]]
    cx = (xs[0] + xs[1]) / 2.0
    cz = (zs[0] + zs[1]) / 2.0
    ext = max(xs[1] - xs[0], ys[1] - ys[0], zs[1] - zs[0], 1e-6)
    floor = ys[0]
    print('box bbox x %.2f..%.2f y %.2f..%.2f z %.2f..%.2f scale 1/%.3f' % (
        xs[0], xs[1], ys[0], ys[1], zs[0], zs[1], ext))

    def norm(p):
        return ((p[0] - cx) / ext, (p[1] - floor) / ext, (p[2] - cz) / ext)

    out_subs = []
    for s in subs:
        pr = s['prim']
        mat = glb.json['materials'][pr['material']]
        tex_i = glb.json['textures'][mat['pbrMetallicRoughness']['baseColorTexture']['index']]['source']
        tname = 'textures/entity/jingxiahezi_%d.png' % s['pi']
        save_texture(extract_texture(glb.json, glb.raw, tex_i, glb.bin_off), tname)
        static = []
        f0 = s['frame_pos'][0]
        for k, vi in enumerate(s['used']):
            p = norm(f0[k])
            n = (s['nor'][vi][0], s['nor'][vi][1], s['nor'][vi][2])
            nl = math.sqrt(sum(c * c for c in n)) or 1.0
            static.append((p[0], p[1], p[2], s['uv'][vi][0], s['uv'][vi][1],
                           n[0] / nl, n[1] / nl, n[2] / nl))
        animated = False
        frames_out = []
        for f in range(frames):
            fp = s['frame_pos'][f]
            flat = []
            for k in range(len(s['used'])):
                q = norm(fp[k])
                flat.extend(q)
            frames_out.append(flat)
            if not animated and f > 0:
                for k in range(len(s['used'])):
                    a = f0[k]
                    b = fp[k]
                    if abs(a[0] - b[0]) > 1e-4 or abs(a[1] - b[1]) > 1e-4 or abs(a[2] - b[2]) > 1e-4:
                        animated = True
                        break
        out_subs.append(dict(name='jingxiahezi_%d' % s['pi'], tex=tname,
                             animated=animated, indices=s['idx'], static=static,
                             frames=frames_out))
    write_mesh('models/jingxiahezi.mesh', frames, out_subs)


def main():
    bake_fish()
    bake_box()


if __name__ == '__main__':
    main()
