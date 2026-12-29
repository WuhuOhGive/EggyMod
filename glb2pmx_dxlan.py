"""Convert 蛋小蓝+浮空平板_组合.glb (蛋小蓝 / Lanlan) into a MmdSkin PMX model.

The GLB has 124 joints (standard biped + skirt/taikongren chains + pad_bone001/pad_root for
the floating pad), one skinned mesh made of two primitives (body uses image moba_dxlan_d,
floating pad uses moba_dxlan_weapon1_d), and 14 dense-linear 30 fps clips.

  * glTF (+Z forward, right-handed) -> MMD (-Z forward, left-handed) by mirroring Z
  * scaled so the mesh bbox top sits TARGET_HEIGHT MMD units above the ground
  * standard biped joints renamed to standard MMD names; the rest keep short <=15 byte names
  * two PMX materials, each pointing at its own texture
  * faces are swapped (a, c, b) because mirroring Z reverses winding
  * head-lock: whole 頭 subtree baked onto 上半身2, same as dxhei/mgd

Output: out/dxlan/dxlan.pmx, dxlan_tex.png, dxlan_pad_tex.png, model_meta.json
"""
import json
import math
import os
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from glb2pmx import (Glb, NAME_MAP, write_pmx)

GLB = r'D:/abc08/Videos/待办/蛋小蓝/蛋小蓝+浮空平板_组合.glb'
OUT = r'D:/WorkSpace/MCmods/out/dxlan'
TARGET_HEIGHT = 20.0
MODEL = 'dxlan'
TEX_FILES = ('dxlan_tex.png', 'dxlan_pad_tex.png')


def bone_name(g):
    if g in NAME_MAP:
        return NAME_MAP[g]
    if g.startswith('taikongren_'):
        return 'tkr_' + g[len('taikongren_'):]
    if g.startswith('biped_skirt_'):
        return 'skirt_' + g[len('biped_skirt_'):]
    if g.startswith('biped_'):
        return g[len('biped_'):]
    if g.startswith('biped '):
        return g[len('biped '):]
    return g.replace(' ', '_')


def build_bones(glb):
    joints = glb.joints
    bones = []
    for ji, node_i in enumerate(joints):
        gname = glb.nodes[node_i].get('name')
        bones.append(dict(gltf=gname, node=node_i, joint=ji, name=bone_name(gname)))
    used = {}
    for b in bones:
        nm = b['name']
        if len(nm.encode('shift-jis')) > 15:
            raise SystemExit('bone name too long for VMD: ' + nm + ' from ' + b['gltf'])
        if nm in used:
            raise SystemExit('duplicate bone name ' + nm + ' from ' + b['gltf'])
        b['name'] = nm
        used[nm] = b
    for b in bones:
        gp = glb.parent.get(b['node'])
        if gp is None or gp not in glb.joint_of_node:
            b['parent'] = -1
        else:
            b['parent'] = glb.joint_of_node[gp]
    # standard-MMD reparent: spine & pelvis directly under the center bone
    if '上半身' in used and 'センター' in used:
        used['上半身']['parent'] = used['センター']['joint']
    if '下半身' in used and 'センター' in used:
        used['下半身']['parent'] = used['センター']['joint']
    return bones


def main():
    os.makedirs(OUT, exist_ok=True)
    glb = Glb(GLB)
    mesh = glb.json['meshes'][0]
    prims = mesh['primitives']

    pa = glb.acc[prims[0]['attributes']['POSITION']]
    ymin, ymax = pa['min'][1], pa['max'][1]
    scale = TARGET_HEIGHT / (ymax - ymin)
    print('mesh bbox y %.4f..%.4f  scale %.5f units/m' % (ymin, ymax, scale))

    def to_mmd(p):
        return (p[0] * scale, p[1] * scale, -p[2] * scale)

    bones = build_bones(glb)
    for b in bones:
        g = glb.bind_global(b['node'])
        b['pos'] = to_mmd((g[0][3], g[1][3], g[2][3]))
    children = {i: [] for i in range(len(bones))}
    for b in bones:
        if b['parent'] >= 0:
            children[b['parent']].append(b['joint'])
    for b in bones:
        p = b['pos']
        tgt = None
        for c in children[b['joint']]:
            q = bones[c]['pos']
            if math.dist(p, q) > 1e-4:
                tgt = q
                break
        if tgt is None:
            b['tail'] = (0.0, 0.5, 0.0)
        else:
            d = (tgt[0] - p[0], tgt[1] - p[1], tgt[2] - p[2])
            L = math.sqrt(sum(c * c for c in d)) or 1.0
            b['tail'] = tuple(c / L for c in d)
        b['en'] = b['gltf'].replace('biped_', '').replace('biped ', '')

    # textures: materials -> images
    tex_files = []
    tex_map = {}
    for mi, mat in enumerate(glb.json['materials']):
        ti = mat['pbrMetallicRoughness']['baseColorTexture']['index']
        img_i = glb.json['textures'][ti]['source']
        img = glb.json['images'][img_i]
        bv = glb.json['bufferViews'][img['bufferView']]
        start = glb.bin_off + bv.get('byteOffset', 0)
        data = glb.raw[start:start + bv['byteLength']]
        fname = TEX_FILES[mi] if mi < len(TEX_FILES) else ('dxlan_extra%d.png' % mi)
        with open(os.path.join(OUT, fname), 'wb') as fh:
            fh.write(data)
        tex_map[mi] = len(tex_files)
        tex_files.append(fname)
        print('texture %d <- %s (%d bytes) -> %s' % (mi, img.get('name'), len(data), fname))

    # head lock: whole 頭 subtree baked onto 上半身2 (biped spine1), same as dxhei/mgd
    head_node = [i for i, n in enumerate(glb.nodes) if n.get('name') == 'biped head'][0]
    torso_node = [i for i, n in enumerate(glb.nodes) if n.get('name') == 'biped spine1'][0]
    torso_joint = glb.joint_of_node[torso_node]

    def in_head(ji):
        node = glb.joints[ji]
        while node is not None:
            if node == head_node:
                return True
            node = glb.parent.get(node)
        return False

    head_remap = {ji: torso_joint for ji in range(len(glb.joints)) if in_head(ji)}
    print('head lock: %d joints remapped to 上半身2' % len(head_remap))

    verts = []
    tris = []
    materials = []
    offset = 0
    for pi, pr in enumerate(prims):
        pos = glb.read_acc(pr['attributes']['POSITION'])
        nor = glb.read_acc(pr['attributes']['NORMAL'])
        uv = glb.read_acc(pr['attributes']['TEXCOORD_0'])
        joints = glb.read_acc(pr['attributes']['JOINTS_0'])
        weights = glb.read_acc(pr['attributes']['WEIGHTS_0'])
        for i in range(len(pos)):
            p = to_mmd(pos[i])
            n = (nor[i][0], nor[i][1], -nor[i][2])
            nl = math.sqrt(sum(c * c for c in n)) or 1.0
            n = (n[0] / nl, n[1] / nl, n[2] / nl)
            u, v = uv[i]
            merged = {}
            for ji, w in zip(joints[i], weights[i]):
                if w > 1e-6:
                    tgt = head_remap.get(int(ji), int(ji))
                    merged[tgt] = merged.get(tgt, 0.0) + float(w)
            ws = sorted(merged.items(), key=lambda kv: -kv[1])[:4]
            if not ws:
                ws = [(0, 1.0)]
            tot = sum(w for _, w in ws) or 1.0
            ws = [(b, w / tot) for b, w in ws]
            verts.append(dict(pos=p, nor=n, uv=(u, v), w=ws))
        idx = [x[0] for x in glb.read_acc(pr['indices'])]
        ntris = len(idx) // 3
        for t in range(ntris):
            a, b, c = idx[t * 3:t * 3 + 3]
            tris.append((offset + a, offset + c, offset + b))
        materials.append(dict(name='material_%d' % pi, en='material_%d' % pi,
                              tex=tex_map[pr['material']], faces=ntris * 3))
        offset += len(pos)
        print('prim %d: %d verts, %d tris, material %d' % (pi, len(pos), ntris, pr['material']))

    pmx_path = os.path.join(OUT, MODEL + '.pmx')
    n = write_pmx(pmx_path, '蛋小蓝', 'Lanlan',
                  'Eggy Party - Lanlan (moba_dxlan)', '',
                  verts, tris, tex_files, materials, bones, tex_files[0])
    meta = dict(glb=GLB, scale=scale, target_height=TARGET_HEIGHT,
                bones=[dict(name=b['name'], gltf=b['gltf'], parent=b['parent'],
                            pos=[round(c, 5) for c in b['pos']]) for b in bones],
                textures=tex_files)
    with open(os.path.join(OUT, 'model_meta.json'), 'w', encoding='utf-8') as fh:
        json.dump(meta, fh, ensure_ascii=False, indent=1)
    print('wrote %s  %d bytes  (%d verts, %d tris, %d bones, %d materials)' %
          (pmx_path, n, len(verts), len(tris), len(bones), len(materials)))


if __name__ == '__main__':
    main()
