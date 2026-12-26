"""Bake the selected GLB animations into MMD VMD clips for the converted su00 PMX.

Every GLB clip is 30 fps dense linear, so frame n = time n/30 s.  For each frame the
baked VMD reproduces the exact world-space deformation of the glTF skeleton:

    Q_i(t)  = S3 * rot(G_i(t)) * S3          (flip Z -> MMD left-handed space)
    p_i(t)  = (x, y, -z) * scale
    W_i(t)  = Q_i(t) * Q_bind_i^T            (world delta rotation vs bind pose)
    local R_i = W_parent^T * W_i             (using the PMX parent map)
    local T_i = W_parent^T * (p_i - p_parent) - (p_i0 - p_parent0)

Scale channels cannot be represented in a VMD and are ignored (only forearm stretch
inside throw/skill clips and hair squash in egg_roll use them).

Usage: python glb2vmd.py [clip ...]
"""
import json
import math
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from glb2pmx import (Glb, GLB, OUT, TARGET_HEIGHT, build_bone_table, mat_mul3, mat_mul,
                     mat_transpose3, mat_vec3, quat_normalize, mat3_to_quat, mat_identity)

ANIM_OUT = os.path.join(OUT, 'anims')
FPS = 30

# output clip name -> (glTF animation, mirror left/right)
CLIPS = [
    ('idle1', 'idle1', False),
    ('run1', 'run1', False),
    ('egg_roll', 'egg_roll', False),
    ('run_fast', 'run_fast', False),
    ('jump1_2', 'jump1_2', False),
    ('walk', 'walk', False),
    ('melee_attack', 'melee_attack', False),
    ('melee_attack_left', 'melee_attack', True),
    ('moba_die', 'moba_die', False),
    ('sit_idle', 'sit_idle', False),
    ('glide_loop', 'glide_loop', False),
    ('moba_idle', 'moba_idle', False),
    ('moba_walk', 'moba_walk', False),
    ('moba_skill1', 'moba_skill1', False),
    ('moba_skill2', 'moba_skill2', False),
    ('moba_jump1_2', 'moba_jump1_2', False),
    ('moba_attack1', 'moba_attack1', False),
    ('moba_skill3', 'moba_skill3', False),
]

INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])

S3 = [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, -1.0]]
SX = [[-1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]]


def mirror_name(n):
    if n.startswith('biped l '):
        return 'biped r ' + n[len('biped l '):]
    if n.startswith('biped r '):
        return 'biped l ' + n[len('biped r '):]
    if n.startswith('biped l_'):
        return 'biped r_' + n[len('biped l_'):]
    if n.startswith('biped r_'):
        return 'biped l_' + n[len('biped r_'):]
    return n


def rot3_of(m):
    """Orthonormal rotation part of an affine 4x4 (drops the per-axis scale)."""
    cols = []
    for c in range(3):
        v = [m[0][c], m[1][c], m[2][c]]
        L = math.sqrt(sum(x * x for x in v)) or 1.0
        cols.append([x / L for x in v])
    return [[cols[c][r] for c in range(3)] for r in range(3)]


def conj_s3(r):
    return [[S3[i][0] * 0 + (S3[i][i] * r[i][j] * S3[j][j]) for j in range(3)] for i in range(3)]


def conj_sx(r):
    return [[(SX[i][i] * r[i][j] * SX[j][j]) for j in range(3)] for i in range(3)]


def bake_clip(glb, bones, scale, anim_name, mirror=False):
    frames = glb.anim_frames(anim_name)
    nb = len(bones)
    name_to_idx = {b['gltf']: b['joint'] for b in bones}
    mirror_src = []
    for b in bones:
        mn = mirror_name(b['gltf'])
        mirror_src.append(name_to_idx.get(mn, b['joint']))

    # bind pose (MMD space)
    q_bind = []
    p_bind = []
    for b in bones:
        g = glb.bind_global(b['node'])
        q_bind.append(conj_s3(rot3_of(g)))
        p_bind.append((g[0][3] * scale, g[1][3] * scale, -g[2][3] * scale))

    tracks = {i: [] for i in range(nb)}
    for f in range(frames + 1):
        G = glb.anim_global(anim_name, f)
        Q = []
        P = []
        for b in bones:
            g = G[b['node']]
            Q.append(conj_s3(rot3_of(g)))
            P.append((g[0][3] * scale, g[1][3] * scale, -g[2][3] * scale))
        if mirror:
            # Mirror the source bone's WORLD delta (W -> S*W*S, S = diag(-1,1,1)) and world
            # position (x -> -x) onto the target bone.  W must be formed and conjugating the
            # source's own delta - conjugating Q while still multiplying by a q_bind that is not
            # mirror-symmetric leaves S*q_bind*S*q_bind^T on every bone whose glTF bind rotation
            # is non-trivial (センター and 下半身 came out rotated 180°, flipping the whole model).
            W = [None] * nb
            P2 = [None] * nb
            for i in range(nb):
                s = mirror_src[i]
                ws = mat_mul3(Q[s], mat_transpose3(q_bind[s]))
                W[i] = conj_sx(ws)
                p = P[s]
                P2[i] = (-p[0], p[1], p[2])
            P = P2
        else:
            W = [mat_mul3(Q[i], mat_transpose3(q_bind[i])) for i in range(nb)]
        for i in range(nb):
            par = bones[i]['parent']
            if par < 0:
                R = W[i]
                pos = (P[i][0] - p_bind[i][0], P[i][1] - p_bind[i][1], P[i][2] - p_bind[i][2])
            else:
                Wpt = mat_transpose3(W[par])
                R = mat_mul3(Wpt, W[i])
                dp = (P[i][0] - P[par][0], P[i][1] - P[par][1], P[i][2] - P[par][2])
                dl = (p_bind[i][0] - p_bind[par][0], p_bind[i][1] - p_bind[par][1],
                      p_bind[i][2] - p_bind[par][2])
                rot_dp = mat_vec3(Wpt, dp)
                pos = (rot_dp[0] - dl[0], rot_dp[1] - dl[1], rot_dp[2] - dl[2])
            q = mat3_to_quat(R)
            if tracks[i]:
                prev = tracks[i][-1][2]
                if sum(prev[k] * q[k] for k in range(4)) < 0.0:
                    q = tuple(-c for c in q)
            tracks[i].append((f, pos, q))
    # drop completely static bones (missing VMD track = PMX bind pose)
    out = {}
    for i in range(nb):
        t = tracks[i]
        static = True
        for _f, pos, q in t:
            if (abs(pos[0]) > 1e-4 or abs(pos[1]) > 1e-4 or abs(pos[2]) > 1e-4
                    or abs(q[0]) > 1e-4 or abs(q[1]) > 1e-4 or abs(q[2]) > 1e-4
                    or abs(abs(q[3]) - 1.0) > 1e-4):
                static = False
                break
        if not static:
            out[i] = t
    return frames, out


def write_vmd(path, bones, tracks):
    keys = []
    for i in sorted(tracks):
        nb = bones[i]['name'].encode('shift-jis')
        assert len(nb) <= 15, bones[i]['name']
        name = nb + b'\x00' * (15 - len(nb))
        for f, pos, q in tracks[i]:
            keys.append(name + struct.pack('<I', f) + struct.pack('<3f', *pos)
                        + struct.pack('<4f', *q) + INTERP)
    out = bytearray()
    out += b'Vocaloid Motion Data 0002' + b'\x00' * 5
    mn = b'BomberSu'
    out += mn + b'\x00' * (20 - len(mn))
    out += struct.pack('<I', len(keys))
    for k in keys:
        out += k
    out += b'\x00' * 20
    with open(path, 'wb') as f:
        f.write(out)
    return len(out)


def main():
    os.makedirs(ANIM_OUT, exist_ok=True)
    glb = Glb(GLB)
    mesh = glb.json['meshes'][0]
    prims = mesh['primitives']
    pa = glb.acc[prims[0]['attributes']['POSITION']]
    scale = TARGET_HEIGHT / (pa['max'][1] - pa['min'][1])
    bones = build_bone_table(glb)

    wanted = sys.argv[1:]
    summary = {}
    for name, anim, mirror in CLIPS:
        if wanted and name not in wanted:
            continue
        frames, tracks = bake_clip(glb, bones, scale, anim, mirror)
        size = write_vmd(os.path.join(ANIM_OUT, name + '.vmd'), bones, tracks)
        summary[name] = dict(anim=anim, mirror=mirror, frames=frames,
                             seconds=round(frames / FPS, 4), bones=len(tracks), bytes=size)
        print('%-20s <- %-14s%s frames=%3d (%.3fs) bones=%2d  %6d bytes' %
              (name, anim, ' mirrored' if mirror else '        ', frames,
               frames / FPS, len(tracks), size))
    if not wanted:
        with open(os.path.join(ANIM_OUT, 'clips.json'), 'w', encoding='utf-8') as f:
            json.dump(summary, f, indent=1)


if __name__ == '__main__':
    main()
