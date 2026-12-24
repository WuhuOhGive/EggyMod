"""Convert the Eggy Party 'Bomber Su' GLB into a MmdSkin-compatible PMX model.

The GLB (t2_bpss_loading_merged.glb) is a glTF 2.0 skinned character: 80 joints,
one mesh (two primitives sharing one diffuse texture), 35 animations at 30 fps.

What this script does
  * reads nodes / skin (inverse bind matrices) / mesh / images
  * converts glTF (right-handed, +Z forward) to MMD (left-handed, -Z forward) by
    mirroring Z and scaling the character to 20 MMD units tall
  * renames the main biped joints to standard MMD bone names so MmdSkin's bundled
    default animations (Drink, bow, shield, ...) animate the new skeleton too
  * reparents 上半身 (spine) to センター like a standard MMD rig (spine sits under
    pelvis in the GLB; the animation conversion in glb2vmd.py uses the PMX parent
    map, so the baked VMDs still reproduce the original motion exactly)
  * writes su00.pmx / su01.pmx / su02.pmx (same mesh; each references its own
    su0X_tex.png: su00 = t2_bpss_d.png, su01 = t2_bpss_d02.png, su02 = t2_bpss_d03.png)

Usage:  python glb2pmx.py
        python add_expression_t2.py   # writes the 9 expression UV morphs (glb2pmx writes 0 morphs)
        python deploy_t2_model.py
"""
import json
import math
import os
import shutil
import struct
import sys

GLB = r'D:/abc08/Downloads/t2_bpss_loading_merged.glb'
OUT = r'D:/WorkSpace/MCmods/out/t2'
TARGET_HEIGHT = 20.0  # MMD units (old su00 model was 21.25 tall)

# ------------------------------------------------------------------ glTF math


def mat_identity():
    return [[1.0, 0.0, 0.0, 0.0],
            [0.0, 1.0, 0.0, 0.0],
            [0.0, 0.0, 1.0, 0.0],
            [0.0, 0.0, 0.0, 1.0]]


def mat_mul(a, b):
    return [[sum(a[r][k] * b[k][c] for k in range(4)) for c in range(4)] for r in range(4)]


def mat_mul3(a, b):
    return [[sum(a[r][k] * b[k][c] for k in range(3)) for c in range(3)] for r in range(3)]


def mat_vec3(m, v):
    return [sum(m[r][k] * v[k] for k in range(3)) for r in range(3)]


def mat_transpose3(m):
    return [[m[c][r] for c in range(3)] for r in range(3)]


def quat_normalize(q):
    n = math.sqrt(sum(c * c for c in q)) or 1.0
    return tuple(c / n for c in q)


def quat_mul(a, b):
    ax, ay, az, aw = a
    bx, by, bz, bw = b
    return (aw * bx + ax * bw + ay * bz - az * by,
            aw * by - ax * bz + ay * bw + az * bx,
            aw * bz + ax * by - ay * bx + az * bw,
            aw * bw - ax * bx - ay * by - az * bz)


def quat_slerp(a, b, t):
    dot = sum(a[i] * b[i] for i in range(4))
    if dot < 0.0:
        b = tuple(-c for c in b)
        dot = -dot
    if dot > 0.9995:
        q = tuple(a[i] + (b[i] - a[i]) * t for i in range(4))
        return quat_normalize(q)
    theta = math.acos(max(-1.0, min(1.0, dot)))
    s = math.sin(theta)
    wa = math.sin((1.0 - t) * theta) / s
    wb = math.sin(t * theta) / s
    return quat_normalize(tuple(a[i] * wa + b[i] * wb for i in range(4)))


def quat_to_mat3(q):
    x, y, z, w = quat_normalize(q)
    return [[1.0 - 2.0 * (y * y + z * z), 2.0 * (x * y - z * w), 2.0 * (x * z + y * w)],
            [2.0 * (x * y + z * w), 1.0 - 2.0 * (x * x + z * z), 2.0 * (y * z - x * w)],
            [2.0 * (x * z - y * w), 2.0 * (y * z + x * w), 1.0 - 2.0 * (x * x + y * y)]]


def mat3_to_quat(m):
    """Rotation matrix (row-major 3x3) -> (x, y, z, w)."""
    tr = m[0][0] + m[1][1] + m[2][2]
    if tr > 0.0:
        s = math.sqrt(tr + 1.0) * 2.0
        w = 0.25 * s
        x = (m[2][1] - m[1][2]) / s
        y = (m[0][2] - m[2][0]) / s
        z = (m[1][0] - m[0][1]) / s
    elif m[0][0] > m[1][1] and m[0][0] > m[2][2]:
        s = math.sqrt(1.0 + m[0][0] - m[1][1] - m[2][2]) * 2.0
        w = (m[2][1] - m[1][2]) / s
        x = 0.25 * s
        y = (m[0][1] + m[1][0]) / s
        z = (m[0][2] + m[2][0]) / s
    elif m[1][1] > m[2][2]:
        s = math.sqrt(1.0 + m[1][1] - m[0][0] - m[2][2]) * 2.0
        w = (m[0][2] - m[2][0]) / s
        x = (m[0][1] + m[1][0]) / s
        y = 0.25 * s
        z = (m[1][2] + m[2][1]) / s
    else:
        s = math.sqrt(1.0 + m[2][2] - m[0][0] - m[1][1]) * 2.0
        w = (m[1][0] - m[0][1]) / s
        x = (m[0][2] + m[2][0]) / s
        y = (m[1][2] + m[2][1]) / s
        z = 0.25 * s
    return quat_normalize((x, y, z, w))


def trs_mat(t, q, s):
    r = quat_to_mat3(q)
    return [[r[0][0] * s[0], r[0][1] * s[1], r[0][2] * s[2], t[0]],
            [r[1][0] * s[0], r[1][1] * s[1], r[1][2] * s[2], t[1]],
            [r[2][0] * s[0], r[2][1] * s[1], r[2][2] * s[2], t[2]],
            [0.0, 0.0, 0.0, 1.0]]


def mat_inverse_rigid(m):
    """Inverse of a 4x4 affine matrix."""
    a = [[m[r][c] for c in range(3)] for r in range(3)]
    inv = mat_inverse3(a)
    t = [m[0][3], m[1][3], m[2][3]]
    it = [-sum(inv[r][k] * t[k] for k in range(3)) for r in range(3)]
    return [[inv[0][0], inv[0][1], inv[0][2], it[0]],
            [inv[1][0], inv[1][1], inv[1][2], it[1]],
            [inv[2][0], inv[2][1], inv[2][2], it[2]],
            [0.0, 0.0, 0.0, 1.0]]


def mat_inverse3(m):
    a, b, c = m[0]
    d, e, f = m[1]
    g, h, i = m[2]
    det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
    inv = 1.0 / det
    return [[(e * i - f * h) * inv, (c * h - b * i) * inv, (b * f - c * e) * inv],
            [(f * g - d * i) * inv, (a * i - c * g) * inv, (c * d - a * f) * inv],
            [(d * h - e * g) * inv, (b * g - a * h) * inv, (a * e - b * d) * inv]]


# ------------------------------------------------------------------ GLB reader

class Glb:
    def __init__(self, path):
        self.path = path
        d = open(path, 'rb').read()
        self.raw = d
        clen, _ = struct.unpack('<I4s', d[12:20])
        self.json = json.loads(d[20:20 + clen])
        self.bin_off = 20 + clen + 8
        j = self.json
        self.nodes = j['nodes']
        self.acc = j['accessors']
        self.bvs = j['bufferViews']
        self.parent = {}
        for i, n in enumerate(self.nodes):
            for c in n.get('children', []):
                self.parent[c] = i
        self.skin = j['skins'][0]
        self.joints = list(self.skin['joints'])          # joint order = JOINTS_0 index
        self.joint_of_node = {n: i for i, n in enumerate(self.joints)}
        ibm = self.read_acc(self.skin['inverseBindMatrices'])
        self.ibm = []
        for m in ibm:
            # glTF matrices are column-major
            self.ibm.append([[m[c * 4 + r] for c in range(4)] for r in range(4)])
        self.anims = {a.get('name'): a for a in j.get('animations', [])}
        self._bind_local = {}
        self._bind_global = {}
        self._anim_samples = {}

    def read_acc(self, idx):
        a = self.acc[idx]
        bv = self.bvs[a['bufferView']]
        start = self.bin_off + bv.get('byteOffset', 0) + a.get('byteOffset', 0)
        ncomp = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}[a['type']]
        fmt = {5126: 'f', 5123: 'H', 5121: 'B', 5125: 'I'}[a['componentType']]
        sz = struct.calcsize(fmt)
        stride = bv.get('byteStride', ncomp * sz)
        if stride == ncomp * sz:
            flat = struct.unpack_from('<' + fmt * (a['count'] * ncomp), self.raw, start)
            return [flat[i * ncomp:(i + 1) * ncomp] for i in range(a['count'])]
        return [struct.unpack_from('<' + fmt * ncomp, self.raw, start + i * stride)
                for i in range(a['count'])]

    def node_default(self, i):
        n = self.nodes[i]
        return (tuple(n.get('translation', (0.0, 0.0, 0.0))),
                tuple(n.get('rotation', (0.0, 0.0, 0.0, 1.0))),
                tuple(n.get('scale', (1.0, 1.0, 1.0))))

    def bind_local(self, i):
        if i not in self._bind_local:
            t, q, s = self.node_default(i)
            self._bind_local[i] = trs_mat(t, q, s)
        return self._bind_local[i]

    def bind_global(self, i):
        if i not in self._bind_global:
            p = self.parent.get(i)
            self._bind_global[i] = (mat_mul(self.bind_global(p), self.bind_local(i))
                                    if p is not None else self.bind_local(i))
        return self._bind_global[i]

    # ---- animation sampling
    def _anim_channels(self, name):
        if name not in self._anim_samples:
            a = self.anims[name]
            chans = {}
            for ch in a['channels']:
                s = a['samplers'][ch['sampler']]
                times = [t[0] for t in self.read_acc(s['input'])]
                values = self.read_acc(s['output'])
                chans[(ch['target']['node'], ch['target']['path'])] = (times, values)
            self._anim_samples[name] = chans
        return self._anim_samples[name]

    def anim_frames(self, name):
        chans = self._anim_channels(name)
        times = None
        for (node, path), (ts, _vals) in chans.items():
            if times is None or len(ts) > len(times):
                times = ts
        return len(times) - 1  # frames 0..N

    def sample_local(self, name, node_index, frame):
        t, q, s = self.node_default(node_index)
        chans = self._anim_channels(name)
        for path, idx in (('translation', 0), ('rotation', 1), ('scale', 2)):
            entry = chans.get((node_index, path))
            if entry is None:
                continue
            times, values = entry
            if frame >= len(times) - 0.5:
                v = values[-1]
            else:
                f0 = int(math.floor(frame))
                frac = frame - f0
                if f0 + 1 >= len(times):
                    v = values[-1]
                else:
                    a = values[f0]
                    b = values[f0 + 1]
                    if path == 'rotation':
                        v = quat_slerp(a, b, frac)
                    else:
                        v = tuple(a[k] + (b[k] - a[k]) * frac for k in range(len(a)))
            if path == 'translation':
                t = v
            elif path == 'rotation':
                q = quat_normalize(v)
            else:
                s = v
        return trs_mat(t, q, s)

    def anim_global(self, name, frame, use_anim=True):
        """Global matrices for every node at a (fractional) frame."""
        memo = {}

        def calc(i):
            if i in memo:
                return memo[i]
            local = self.sample_local(name, i, frame) if use_anim else self.bind_local(i)
            p = self.parent.get(i)
            m = mat_mul(calc(p), local) if p is not None else local
            memo[i] = m
            return m
        for i in range(len(self.nodes)):
            calc(i)
        return memo


# ------------------------------------------------------------------ name map

# glTF joint name -> PMX bone name (must stay <= 15 Shift-JIS bytes for VMD)
NAME_MAP = {
    'biped': 'センター',
    'biped pelvis': '下半身',
    'biped spine': '上半身',
    'biped spine1': '上半身2',
    'biped head': '頭',
    'biped l clavicle': '左肩',
    'biped r clavicle': '右肩',
    'biped l upperarm': '左腕',
    'biped r upperarm': '右腕',
    'biped l forearm': '左ひじ',
    'biped r forearm': '右ひじ',
    'biped l hand': '左手首',
    'biped r hand': '右手首',
    'biped l thigh': '左足',
    'biped r thigh': '右足',
    'biped l calf': '左ひざ',
    'biped r calf': '右ひざ',
    'biped l foot': '左足首',
    'biped r foot': '右足首',
    'biped l toe0': '左つま先',
    'biped r toe0': '右つま先',
}


def bone_name(gltf_name):
    if gltf_name in NAME_MAP:
        return NAME_MAP[gltf_name]
    for prefix in ('biped_', 'biped '):
        if gltf_name.startswith(prefix):
            s = gltf_name[len(prefix):]
            b = s.encode('shift-jis')
            if len(b) <= 15:
                return s
    s = gltf_name.replace(' ', '_')
    if len(s.encode('shift-jis')) > 15:
        s = s[:15]
    return s


def build_bone_table(glb):
    """Returns list of dicts (index = PMX bone index) in skeleton order."""
    name_to_joint = {n.get('name'): i for i, n in enumerate(glb.nodes) if i in glb.joint_of_node}
    joints = glb.joints
    # PMX order: follow glTF joint order
    bones = []
    for ji, node_i in enumerate(joints):
        gname = glb.nodes[node_i].get('name')
        bones.append(dict(gltf=gname, node=node_i, joint=ji, name=bone_name(gname)))
    used = {}
    for b in bones:
        nm = b['name']
        if nm in used:
            raise SystemExit('duplicate bone name ' + nm)
        used[nm] = b
        if len(nm.encode('shift-jis')) > 15:
            raise SystemExit('bone name too long for VMD: ' + nm)
    # parents (by PMX index)
    for b in bones:
        gp = glb.parent.get(b['node'])
        if gp is None or gp not in glb.joint_of_node:
            b['parent'] = -1
        else:
            b['parent'] = glb.joint_of_node[gp]
    # standard-MMD reparent: spine directly under the center bone
    spine = used['上半身']
    spine['parent'] = used['センター']['joint']
    pelvis = used['下半身']
    pelvis['parent'] = used['センター']['joint']
    return bones


# ------------------------------------------------------------------ PMX writer


def _txt(s):
    b = s.encode('utf-8')
    return struct.pack('<i', len(b)) + b


def write_pmx(path, model_jp, model_en, comment_jp, comment_en,
              verts, tris, textures, materials, bones, tex_name):
    """verts: list of dict(pos, nor, uv, w=[(bone_idx, weight), ...]); tris grouped by material order;
    materials: list of dict(name, tex, faces(#index count), diffuse, spec, amb, flag);
    bones: list of dict(name, en, pos, parent, tail, flags)."""
    out = bytearray()
    out += b'PMX '
    out += struct.pack('<f', 2.0)
    # utf8, 0 add-uv, vert idx, tex idx, mat idx, bone idx, morph idx, rigid idx
    v_wide = len(verts) > 65535
    b_wide = len(bones) > 127
    globals_ = [1, 0, 4 if v_wide else 2, 1, 1, 2 if b_wide else 1, 1, 1]
    b_fmt = '<h' if b_wide else '<b'
    out += bytes([len(globals_)]) + bytes(globals_)
    out += _txt(model_jp) + _txt(model_en) + _txt(comment_jp) + _txt(comment_en)

    out += struct.pack('<i', len(verts))
    for v in verts:
        out += struct.pack('<3f', *v['pos'])
        out += struct.pack('<3f', *v['nor'])
        out += struct.pack('<2f', *v['uv'])
        ws = [(b, w) for (b, w) in v['w'] if w > 1e-6]
        if not ws:
            ws = [(0, 1.0)]
        tot = sum(w for _, w in ws)
        ws = ws[:4]
        while len(ws) < 4:
            ws.append((0, 0.0))
        if len(ws) == 1 and abs(tot - 1.0) < 1e-6:
            # single bone: BDEF1 saves a little space and avoids tie issues
            out += bytes([0]) + struct.pack(b_fmt, ws[0][0])
        else:
            out += bytes([2])  # BDEF4
            for b, _w in ws:
                out += struct.pack(b_fmt, b)
            for _b, w in ws:
                out += struct.pack('<f', w / tot)
        out += struct.pack('<f', 1.0)  # edge scale

    out += struct.pack('<i', len(tris) * 3)
    t_fmt = '<3I' if v_wide else '<3H'
    for a, b, c in tris:
        out += struct.pack(t_fmt, a, b, c)

    out += struct.pack('<i', len(textures))
    for t in textures:
        out += _txt(t)

    out += struct.pack('<i', len(materials))
    for m in materials:
        out += _txt(m['name']) + _txt(m.get('en', m['name']))
        d = m.get('diffuse', (1.0, 1.0, 1.0, 1.0))
        out += struct.pack('<4f', *d)
        sp = m.get('spec', (0.08, 0.08, 0.08))
        out += struct.pack('<3f', *sp) + struct.pack('<f', m.get('spec_pow', 4.0))
        am = m.get('amb', (0.5, 0.5, 0.5))
        out += struct.pack('<3f', *am)
        out += bytes([m.get('flag', 31)])
        edge = m.get('edge', (0.0, 0.0, 0.0, 1.0))
        out += struct.pack('<4f', *edge) + struct.pack('<f', m.get('edge_size', 1.0))
        out += struct.pack('<b', m.get('tex', 0))
        out += struct.pack('<b', m.get('sphere', -1))
        out += bytes([m.get('sphere_mode', 0)])
        out += bytes([0]) + struct.pack('<b', -1)  # toon: not shared, index -1
        out += _txt(m.get('memo', ''))
        out += struct.pack('<i', m['faces'])

    out += struct.pack('<i', len(bones))
    for b in bones:
        out += _txt(b['name']) + _txt(b.get('en', b['name']))
        out += struct.pack('<3f', *b['pos'])
        out += struct.pack(b_fmt, b['parent'])
        out += struct.pack('<i', 0)                 # layer
        out += struct.pack('<H', b.get('flags', 0x1e))
        out += struct.pack('<3f', *b.get('tail', (0.0, 0.5, 0.0)))

    out += struct.pack('<i', 0)  # morphs
    out += struct.pack('<i', 0)  # display frames
    out += struct.pack('<i', 0)  # rigid bodies
    out += struct.pack('<i', 0)  # joints

    with open(path, 'wb') as f:
        f.write(out)
    return len(out)


# ------------------------------------------------------------------ builder

def convert():
    os.makedirs(OUT, exist_ok=True)
    glb = Glb(GLB)
    mesh = glb.json['meshes'][0]
    prims = mesh['primitives']

    # scale so that the mesh bbox top is TARGET_HEIGHT units above the ground
    pos_acc = glb.acc[prims[0]['attributes']['POSITION']]
    ymin, ymax = pos_acc['min'][1], pos_acc['max'][1]
    scale = TARGET_HEIGHT / (ymax - ymin)
    print('mesh bbox y %.4f..%.4f  scale %.5f units/m' % (ymin, ymax, scale))

    S3 = [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, -1.0]]

    def to_mmd(p):
        return (p[0] * scale, p[1] * scale, -p[2] * scale)

    bones = build_bone_table(glb)
    bone_by_gltf = {b['gltf']: b for b in bones}

    # ---- bone positions from bind global matrices (MMD space)
    for b in bones:
        g = glb.bind_global(b['node'])
        b['pos'] = to_mmd((g[0][3], g[1][3], g[2][3]))
    # tail vectors: point at the first child (1 unit long), fallback up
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

    # ---- vertices: merge per primitive usage (verts are shared; build one PMX vertex per glTF vertex)
    joints0 = glb.read_acc(prims[0]['attributes']['JOINTS_0'])
    weights0 = glb.read_acc(prims[0]['attributes']['WEIGHTS_0'])
    pos0 = glb.read_acc(prims[0]['attributes']['POSITION'])
    nor0 = glb.read_acc(prims[0]['attributes']['NORMAL'])
    uv0 = glb.read_acc(prims[0]['attributes']['TEXCOORD_0'])
    for pr in prims[1:]:
        assert pr['attributes'] == prims[0]['attributes'], 'primitives must share vertex buffers'

    # ---- head lock: the whole 頭 subtree (head_01/head_02/hair/cap bones) is baked onto
    # 上半身2, so the giant head stays rigid with the torso.  Without this MmdSkin's look-at
    # (SetHeadAngle -> 頭) and the 頭 tracks in every VMD swivel the head around.
    HEAD_NODE = [i for i, n in enumerate(glb.nodes) if n.get('name') == 'biped head'][0]
    TORSO_JOINT = glb.joint_of_node[[i for i, n in enumerate(glb.nodes)
                                     if n.get('name') == 'biped spine1'][0]]

    def in_head_subtree(ji):
        node = glb.joints[ji]
        while node is not None:
            if node == HEAD_NODE:
                return True
            node = glb.parent.get(node)
        return False

    head_remap = {ji: TORSO_JOINT for ji in range(len(glb.joints)) if in_head_subtree(ji)}
    head_verts = 0

    verts = []
    for i in range(len(pos0)):
        p = to_mmd(pos0[i])
        n = (nor0[i][0], nor0[i][1], -nor0[i][2])
        nl = math.sqrt(sum(c * c for c in n)) or 1.0
        n = (n[0] / nl, n[1] / nl, n[2] / nl)
        u, v = uv0[i]
        merged = {}
        touched = False
        for ji, w in zip(joints0[i], weights0[i]):
            if w > 1e-6:
                tgt = head_remap.get(int(ji), int(ji))
                if tgt != int(ji):
                    touched = True
                merged[tgt] = merged.get(tgt, 0.0) + float(w)
        if touched:
            head_verts += 1
        ws = sorted(merged.items(), key=lambda kv: -kv[1])
        if not ws:
            ws = [(0, 1.0)]
        # if more than 4 influences (not here) keep top 4
        if len(ws) > 4:
            ws = ws[:4]
        # MmdSkin samples PMX UVs with v=0 at the top of the texture, the same as glTF:
        # keep v as-is (writing 1-v gives the scrambled atlas seen in game).
        verts.append(dict(pos=p, nor=n, uv=(u, v), w=ws))
    print('head lock: %d verts with weights moved to 上半身2 (joint %d)' % (head_verts, TORSO_JOINT))

    # ---- faces grouped by primitive/material
    tris = []
    materials = []
    for pi, pr in enumerate(prims):
        idx = [x[0] for x in glb.read_acc(pr['indices'])]
        ntris = len(idx) // 3
        for t in range(ntris):
            a, b, c = idx[t * 3:t * 3 + 3]
            # glTF is CCW front-facing; mirroring Z reverses the winding, so swap b/c to keep
            # the PMX face orientation agreeing with the (outward) vertex normals.  Without
            # this every face counts as back-facing in MmdSkin and the model renders dark.
            tris.append((a, c, b))
        materials.append(dict(name='material_%d' % pi, en='material_%d' % pi,
                              tex=0, faces=ntris * 3))

    # ---- write the three skins (one diffuse per skin: su00 default, su01 d02, su02 d03)
    skin_textures = {'su00': 't2_bpss_d.png', 'su01': 't2_bpss_d02.png', 'su02': 't2_bpss_d03.png'}
    sizes = []
    for skin in ('su00', 'su01', 'su02'):
        texture_src = os.path.join(OUT, skin_textures[skin])
        if not os.path.exists(texture_src):
            raise SystemExit('missing ' + texture_src + ' (extract from GLB first)')
        tex_name = skin + '_tex.png'
        shutil.copyfile(texture_src, os.path.join(OUT, tex_name))
        pmx_path = os.path.join(OUT, skin + '.pmx')
        n = write_pmx(pmx_path, '爆破师苏', 'Bomber Su',
                      'Eggy Party - Bomber Su (t2_bpss_loading)', '',
                      verts, tris, [tex_name], materials, bones, tex_name)
        sizes.append((skin, n))
    meta = dict(glb=GLB, scale=scale, target_height=TARGET_HEIGHT,
                bones=[dict(name=b['name'], gltf=b['gltf'], parent=b['parent'],
                            pos=[round(c, 5) for c in b['pos']]) for b in bones],
                textures=['su00_tex.png', 'su01_tex.png', 'su02_tex.png'])
    with open(os.path.join(OUT, 'model_meta.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    for skin, n in sizes:
        print('wrote %s.pmx  %d bytes  (%d verts, %d tris, %d bones)' %
              (skin, n, len(verts), len(tris), len(bones)))


if __name__ == '__main__':
    convert()
