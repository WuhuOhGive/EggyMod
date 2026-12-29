"""Bake the 蛋小蓝 (dxlan) props into DXM1 meshes/textures for the bomber renderer (Fabric + Forge).

Props:
  01 数码魔方       static cube                       -> dxlan_cube.mesh
  02 头脑风暴(未展开) static disc                      -> dxlan_storm_ball.mesh
  03 头脑风暴(展开)  Appear / Idle / Exit (0.5 s each) -> dxlan_storm_{appear,idle,exit}.mesh
  04 高能激光       LaserRootAction 0.6 s one-shot    -> dxlan_laser.mesh
  05 引力炸弹       Appear 0.3 / Idle 3.0 loop / Exit 0.3 -> dxlan_grav_{appear,idle,exit}.mesh

All states of one prop share the same normalization (derived from the full-scale idle pose),
so switching mesh files between states does not jump.

DXM2 (DXM1 + per-sub opacity tracks for KHR_animation_pointer fades). Outputs go to both
  bomber/src/main/resources/assets/bomber/{models,textures/entity}
  eggymod-forge/res/assets/bomber/{models,textures/entity}
"""
import io
import json
import math
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from glb2pmx import mat_mul, trs_mat

from PIL import Image
import numpy as np

SRC = r'D:/abc08/Videos/待办/蛋小蓝'
BASES = [
    r'D:/WorkSpace/MCmods/bomber/src/main/resources/assets/bomber',
    r'D:/WorkSpace/MCmods/eggymod-forge/res/assets/bomber',
]
TEX_SIZE = 128

TEX_BOOST_ALPHA = {
    'dxlan_hex_floor.png': 10.0,
    'dxlan_grav_range.png': 3.0,
}


def _str(s):
    b = s.encode('utf-8')
    return struct.pack('<I', len(b)) + b


class RawGlb:
    def __init__(self, path):
        data = open(path, 'rb').read()
        off = 12
        self.j = None
        self.bin = None
        while off < len(data):
            cl, ct = struct.unpack('<I4s', data[off:off + 8])
            pl = data[off + 8:off + 8 + cl]
            if ct == b'JSON':
                self.j = json.loads(pl)
            elif ct == b'BIN\x00':
                self.bin = pl
            off += 8 + cl
        self.nodes = self.j['nodes']
        self.parent = {}
        for i, n in enumerate(self.nodes):
            for c in n.get('children', []):
                self.parent[c] = i
        self._chans = {}

    def channels(self, anim_name):
        if anim_name not in self._chans:
            a = next(x for x in self.j['animations'] if x.get('name') == anim_name)
            ch = {}
            for c in a['channels']:
                tgt = c['target']
                if 'node' not in tgt or 'KHR_animation_pointer' in tgt.get('extensions', {}):
                    continue
                s = a['samplers'][c['sampler']]
                vals = self.read_acc(s['output'])
                ch[(tgt['node'], tgt['path'])] = vals
            self._chans[anim_name] = ch
        return self._chans[anim_name]

    def key_count(self, anim_name):
        a = next(x for x in self.j['animations'] if x.get('name') == anim_name)
        best = 0
        for c in a['channels']:
            s = a['samplers'][c['sampler']]
            best = max(best, self.j['accessors'][s['input']]['count'])
        return best

    def alpha_factor(self, anim, mat_idx):
        """Per-frame opacity multiplier (1.0 = as baked) from KHR_animation_pointer.

        The source GLBs animate material baseColorFactor alpha through
        KHR_animation_pointer; the texture already bakes the static base alpha, so this
        returns the animated alpha divided by that base (fade-out reaches 0).
        """
        if anim is None:
            return None
        mat = self.j['materials'][mat_idx]
        base = (mat.get('pbrMetallicRoughness') or {}).get('baseColorFactor') or [1, 1, 1, 1]
        base_a = float(base[3]) if len(base) > 3 else 1.0
        a = next((x for x in self.j.get('animations', []) if x.get('name') == anim), None)
        if a is None:
            return None
        ptr = '/materials/%d/pbrMetallicRoughness/baseColorFactor' % mat_idx
        for c in a['channels']:
            tgt = c['target']
            p = tgt.get('extensions', {}).get('KHR_animation_pointer', {}).get('pointer')
            if p != ptr:
                continue
            vals = self.read_acc(a['samplers'][c['sampler']]['output'])
            denom = base_a if base_a > 1e-4 else 1.0
            return [max(0.0, min(1.0, float(v[3]) / denom)) for v in vals]
        return None

    def read_acc(self, idx):
        a = self.j['accessors'][idx]
        v = self.j['bufferViews'][a['bufferView']]
        n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
        fmt, sz = {5126: ('f', 4), 5123: ('H', 2), 5125: ('I', 4), 5121: ('B', 1)}[a['componentType']]
        st = v.get('byteOffset', 0) + a.get('byteOffset', 0)
        stride = v.get('byteStride') or n * sz
        return [struct.unpack_from('<' + fmt * n, self.bin, st + i * stride)
                for i in range(a['count'])]

    def local(self, anim, node, frame):
        n = self.nodes[node]
        t = tuple(n.get('translation', (0.0, 0.0, 0.0)))
        q = tuple(n.get('rotation', (0.0, 0.0, 0.0, 1.0)))
        s = tuple(n.get('scale', (1.0, 1.0, 1.0)))
        if anim is not None:
            ch = self.channels(anim)
            if (node, 'translation') in ch:
                vals = ch[(node, 'translation')]
                t = tuple(vals[min(frame, len(vals) - 1)])
            if (node, 'rotation') in ch:
                vals = ch[(node, 'rotation')]
                q = tuple(vals[min(frame, len(vals) - 1)])
            if (node, 'scale') in ch:
                vals = ch[(node, 'scale')]
                s = tuple(vals[min(frame, len(vals) - 1)])
        return trs_mat(t, q, s)

    def globals(self, anim, frame):
        memo = {}

        def calc(i):
            if i not in memo:
                loc = self.local(anim, i, frame)
                p = self.parent.get(i)
                memo[i] = mat_mul(calc(p), loc) if p is not None else loc
            return memo[i]

        for i in range(len(self.nodes)):
            calc(i)
        return memo


def xform(m, p):
    return (m[0][0] * p[0] + m[0][1] * p[1] + m[0][2] * p[2] + m[0][3],
            m[1][0] * p[0] + m[1][1] * p[1] + m[1][2] * p[2] + m[1][3],
            m[2][0] * p[0] + m[2][1] * p[1] + m[2][2] * p[2] + m[2][3])


def save_texture_bytes(png_bytes, name):
    im = Image.open(io.BytesIO(png_bytes)).convert('RGBA')
    if im.width > TEX_SIZE:
        im = im.resize((TEX_SIZE, TEX_SIZE), Image.LANCZOS)
    boost = TEX_BOOST_ALPHA.get(name, 1.0)
    if boost != 1.0:
        arr = np.array(im).astype(np.float32)
        arr[:, :, 3] = np.clip(arr[:, :, 3] * boost, 0, 255)
        im = Image.fromarray(arr.astype(np.uint8), 'RGBA')
    for base in BASES:
        out = os.path.join(base, 'textures/entity', name)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        im.save(out)
    print('texture %-24s %dx%d' % (name, im.width, im.height))


def save_solid_color(color, name):
    rgba = [float(c) for c in color]

    def lin2srgb(c):
        return 12.92 * c if c <= 0.0031308 else 1.055 * (c ** (1.0 / 2.4)) - 0.055

    px = (int(round(lin2srgb(rgba[0]) * 255)), int(round(lin2srgb(rgba[1]) * 255)),
          int(round(lin2srgb(rgba[2]) * 255)), int(round(rgba[3] * 255)))
    im = Image.new('RGBA', (8, 8), px)
    for base in BASES:
        out = os.path.join(base, 'textures/entity', name)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        im.save(out)
    print('texture %-24s solid %s' % (name, px))


def extract_image(g, img_index):
    img = g.j['images'][img_index]
    bv = g.j['bufferViews'][img['bufferView']]
    st = bv.get('byteOffset', 0)
    return g.bin[st:st + bv['byteLength']]


def write_mesh(name, frame_count, subs):
    """DXM2: like DXM1 plus a per-sub alpha-animation flag and per-frame opacity track."""
    out = bytearray()
    out += b'DXM2' + struct.pack('<II', frame_count, len(subs))
    for s in subs:
        out += _str(s['name']) + _str(s['tex'])
        out += struct.pack('<IIBB', len(s['static']), len(s['indices']),
                           1 if s['animated'] else 0,
                           1 if s.get('alpha_frames') else 0)
    for s in subs:
        out += struct.pack('<%dI' % len(s['indices']), *s['indices'])
        for row in s['static']:
            out += struct.pack('<8f', *row)
        if s['animated']:
            for fr in s['frames']:
                out += struct.pack('<%df' % len(fr), *fr)
        if s.get('alpha_frames'):
            out += struct.pack('<%df' % len(s['alpha_frames']), *s['alpha_frames'])
    for base in BASES:
        p = os.path.join(base, 'models', name + '.mesh')
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'wb') as fh:
            fh.write(out)
    print('mesh %-24s %d submeshes, %d frames, %.1f KB' % (
        name, len(subs), frame_count, len(out) / 1024.0))


class PropBaker:
    """Collects submesh geometry for a GLB with a shared normalization."""

    def __init__(self, glb_path, tex_map, ref_anim=None):
        self.g = RawGlb(glb_path)
        self.tex_map = tex_map  # material index -> (texture file name, extractor)
        self.geo = []
        self.bounds = None
        # collect primitives + local static positions
        for node_i, n in enumerate(self.g.nodes):
            if 'mesh' not in n:
                continue
            mesh_i = n['mesh']
            for pi, pr in enumerate(self.g.j['meshes'][mesh_i]['primitives']):
                pos = self.g.read_acc(pr['attributes']['POSITION'])
                nor = self.g.read_acc(pr['attributes']['NORMAL'])
                uv = self.g.read_acc(pr['attributes']['TEXCOORD_0'])
                idx0 = [x[0] for x in self.g.read_acc(pr['indices'])]
                remap = {}
                idx = []
                for v in idx0:
                    if v not in remap:
                        remap[v] = len(remap)
                    idx.append(remap[v])
                used = sorted(remap.keys(), key=lambda v: remap[v])
                self.geo.append(dict(node=node_i, pi=pi, mat=pr['material'], pos=pos, nor=nor,
                                     uv=uv, used=used, idx=idx))
        # reference bounds from ref_anim full-scale pose (or static)
        frames = range(self.g.key_count(ref_anim)) if ref_anim else [None]
        for frame in frames:
            mats = self.g.globals(ref_anim, frame if frame is not None else 0)
            for s in self.geo:
                m = mats[s['node']]
                for vi in s['used']:
                    p = xform(m, s['pos'][vi])
                    if self.bounds is None:
                        self.bounds = [list(p), list(p)]
                    else:
                        for k in range(3):
                            self.bounds[0][k] = min(self.bounds[0][k], p[k])
                            self.bounds[1][k] = max(self.bounds[1][k], p[k])
        xs = [self.bounds[0][0], self.bounds[1][0]]
        ys = [self.bounds[0][1], self.bounds[1][1]]
        zs = [self.bounds[0][2], self.bounds[1][2]]
        self.cx = (xs[0] + xs[1]) / 2.0
        self.cz = (zs[0] + zs[1]) / 2.0
        self.floor = ys[0]
        self.ext = max(xs[1] - xs[0], ys[1] - ys[0], zs[1] - zs[0], 1e-6)
        print('  bounds x %.3f..%.3f y %.3f..%.3f z %.3f..%.3f ext %.3f' % (
            xs[0], xs[1], ys[0], ys[1], zs[0], zs[1], self.ext))

    def norm(self, p):
        return ((p[0] - self.cx) / self.ext, (p[1] - self.floor) / self.ext,
                (p[2] - self.cz) / self.ext)

    def bake(self, mesh_name, anim, frames, static_only=False):
        out_subs = []
        for s in self.geo:
            g = self.g
            mat = g.j['materials'][s['mat']]
            tex_name, tex_kind, tex_ref = self.tex_map[s['mat']]
            if tex_kind == 'image':
                save_texture_bytes(extract_image(g, tex_ref), tex_name)
            else:
                save_solid_color(tex_ref, tex_name)
            static = []
            first_frame = None
            frames_out = []
            animated = False
            nframes = 1 if static_only else frames
            for f in range(nframes):
                mats = g.globals(anim if not static_only else None, f)
                m = mats[s['node']]
                fp = []
                for vi in s['used']:
                    q = self.norm(xform(m, s['pos'][vi]))
                    fp.append(q)
                if f == 0:
                    first_frame = fp
                flat = []
                for q in fp:
                    flat.extend(q)
                frames_out.append(flat)
                if f > 0:
                    for a, b in zip(first_frame, fp):
                        if abs(a[0] - b[0]) > 1e-5 or abs(a[1] - b[1]) > 1e-5 or abs(a[2] - b[2]) > 1e-5:
                            animated = True
                            break
            for k, vi in enumerate(s['used']):
                p = first_frame[k]
                n = s['nor'][vi]
                nl = math.sqrt(sum(c * c for c in n)) or 1.0
                static.append((p[0], p[1], p[2], s['uv'][vi][0], s['uv'][vi][1],
                               n[0] / nl, n[1] / nl, n[2] / nl))
            alpha_frames = None
            if anim is not None and not static_only:
                raw_alpha = g.alpha_factor(anim, s['mat'])
                if raw_alpha:
                    raw_alpha = raw_alpha[:nframes] + [raw_alpha[-1]] * max(0, nframes - len(raw_alpha))
                    if any(abs(a - 1.0) > 1e-3 for a in raw_alpha):
                        alpha_frames = raw_alpha
            out_subs.append(dict(
                name='%s_%d' % (mesh_name, s['mat']), tex='textures/entity/' + tex_name,
                animated=animated and not static_only, indices=s['idx'], static=static,
                frames=frames_out, alpha_frames=alpha_frames))
        write_mesh(mesh_name, 0 if static_only else frames, out_subs)


def mat_texture(g, mat_idx):
    mat = g.j['materials'][mat_idx]
    pbr = mat.get('pbrMetallicRoughness', {})
    if 'baseColorTexture' in pbr:
        ti = pbr['baseColorTexture']['index']
        img_i = g.j['textures'][ti]['source']
        return 'image', img_i
    return 'solid', pbr.get('baseColorFactor', [1, 1, 1, 1])


def main():
    # 01 cube (static)
    cube_path = os.path.join(SRC, '01_数码魔方/数码魔方_主体.glb')
    g = RawGlb(cube_path)
    tex_name = 'dxlan_cube.png'
    kind, ref = mat_texture(g, 0)
    save_texture_bytes(extract_image(g, ref), tex_name)
    pb = PropBaker(cube_path, {0: (tex_name, kind, ref)}, None)
    pb.bake('dxlan_cube', None, 0, static_only=True)

    # 02 storm unexpanded (static)
    ball_path = os.path.join(SRC, '02_头脑风暴_未展开/头脑风暴_未展开_主体.glb')
    g = RawGlb(ball_path)
    tex_name = 'dxlan_storm.png'
    kind, ref = mat_texture(g, 0)
    pb = PropBaker(ball_path, {0: (tex_name, kind, ref)}, None)
    pb.bake('dxlan_storm_ball', None, 0, static_only=True)

    # 03 storm expanded: Appear / Idle / Exit
    hex_path = os.path.join(SRC, '03_头脑风暴_展开/头脑风暴_展开_主体.glb')
    g = RawGlb(hex_path)
    texmap = {}
    for mi, mat in enumerate(g.j['materials']):
        kind, ref = mat_texture(g, mi)
        if mi == 0:
            texmap[mi] = ('dxlan_hex_edge.png', 'solid', [0.62, 1.0, 0.96, 0.92])
        elif mi == 1:
            texmap[mi] = ('dxlan_hex_floor.png', 'image', ref)
        else:
            texmap[mi] = ('dxlan_hex_wall.png', 'image', ref)
    pb = PropBaker(hex_path, texmap, 'Idle')
    for anim in ('Appear', 'Idle', 'Exit'):
        pb.bake('dxlan_storm_' + anim.lower(), anim, g.key_count(anim))

    # 04 laser: one-shot LaserRootAction
    laser_path = os.path.join(SRC, '04_高能激光/高能激光_主体.glb')
    g = RawGlb(laser_path)
    names = ['dxlan_laser_core.png', 'dxlan_laser_flare.png', 'dxlan_laser_glow.png']
    texmap = {}
    for mi in range(len(g.j['materials'])):
        kind, ref = mat_texture(g, mi)
        texmap[mi] = (names[mi], kind, ref)
    pb = PropBaker(laser_path, texmap, 'LaserRootAction')
    pb.bake('dxlan_laser', 'LaserRootAction', g.key_count('LaserRootAction'))

    # 05 gravity bomb: Appear / Idle / Exit
    grav_path = os.path.join(SRC, '05_引力炸弹/引力炸弹_主体.glb')
    g = RawGlb(grav_path)
    gnames = ['dxlan_grav_range.png', 'dxlan_grav_swirl.png', 'dxlan_grav_core.png',
              'dxlan_grav_horizon.png', 'dxlan_grav_flash.png']
    texmap = {}
    for mi in range(len(g.j['materials'])):
        kind, ref = mat_texture(g, mi)
        if kind == 'solid':
            texmap[mi] = (gnames[mi], 'solid', ref)
        else:
            texmap[mi] = (gnames[mi], kind, ref)
    pb = PropBaker(grav_path, texmap, 'Idle')
    for anim in ('Appear', 'Idle', 'Exit'):
        pb.bake('dxlan_grav_' + anim.lower(), anim, g.key_count(anim))


if __name__ == '__main__':
    main()
