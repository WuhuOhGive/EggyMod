"""Minimal PMX / VMD reader + software skinning + textured rasterizer."""
import struct, math
from PIL import Image

class PMX:
    def __init__(self, path):
        d = open(path, 'rb').read()
        assert d[:4] == b'PMX ', d[:4]
        o = 8
        gc = d[o]; o += 1
        g = list(d[o:o + gc]); o += gc
        self.globals = g
        def txt():
            nonlocal o
            n = struct.unpack_from('<i', d, o)[0]; o += 4
            s = d[o:o + n].decode('utf-8', 'replace'); o += n
            return s
        self.names = [txt() for _ in range(4)]
        vs, bis, wis = g[2], g[5], g[6]
        idx_char = {1: 'B', 2: 'H', 4: 'I'}[vs]
        idx_size = {1: 1, 2: 2, 4: 4}[vs]
        bone_fmt = {1: '<b', 2: '<h', 4: '<i'}[bis]
        bone_size = {1: 1, 2: 2, 4: 4}[bis]

        nv = struct.unpack_from('<i', d, o)[0]; o += 4
        self.pos = []; self.nor = []; self.uv = []; self.bw = []
        for _ in range(nv):
            p = struct.unpack_from('<3f', d, o); o += 12
            n = struct.unpack_from('<3f', d, o); o += 12
            uv = struct.unpack_from('<2f', d, o); o += 8
            o += g[1] * 16
            wb = d[o]; o += 1
            ws = []
            if wb == 0:
                ws.append((struct.unpack_from(bone_fmt, d, o)[0], 1.0)); o += bone_size
            elif wb == 1:
                b0 = struct.unpack_from(bone_fmt, d, o)[0]; o += bone_size
                b1 = struct.unpack_from(bone_fmt, d, o)[0]; o += bone_size
                w1 = struct.unpack_from('<f', d, o)[0]; o += 4
                # PMX 2.0: the float is bone1's weight; bone2 gets the remainder
                ws += [(b0, w1), (b1, 1.0 - w1)]
            elif wb == 2:  # BDEF4: 4 bone indices + 4 weights (type byte is not the count)
                bs = [struct.unpack_from(bone_fmt, d, o + k * bone_size)[0] for k in range(4)]
                o += 4 * bone_size
                ws = [(bs[k], struct.unpack_from('<f', d, o + k * 4)[0]) for k in range(4)]
                o += 16
                ws = [(b, w) for (b, w) in ws if w > 0.0]
            elif wb == 3:  # SDEF: 2 bones + weight + C + R0 + R1
                b0 = struct.unpack_from(bone_fmt, d, o)[0]; o += bone_size
                b1 = struct.unpack_from(bone_fmt, d, o)[0]; o += bone_size
                w1 = struct.unpack_from('<f', d, o)[0]; o += 4
                o += 36
                ws = [(b0, w1), (b1, 1.0 - w1)]
            else:
                for _ in range(wb):
                    ws.append((struct.unpack_from(bone_fmt, d, o)[0], 0.0)); o += bone_size
                for k in range(wb):
                    ws[k] = (ws[k][0], struct.unpack_from('<f', d, o)[0]); o += 4
            self.pos.append(p); self.nor.append(n); self.uv.append(uv); self.bw.append(ws)
            o += 4  # edge scale

        nf = struct.unpack_from('<i', d, o)[0]; o += 4
        idx = struct.unpack_from('<%d%s' % (nf, idx_char), d, o)
        o += nf * idx_size
        self.faces = [(idx[i], idx[i + 1], idx[i + 2]) for i in range(0, nf, 3)]

        nt = struct.unpack_from('<i', d, o)[0]; o += 4
        self.textures = [txt() for _ in range(nt)]

        nm = struct.unpack_from('<i', d, o)[0]; o += 4
        self.materials = []
        tfmt = {1: '<b', 2: '<h'}[g[3]]
        for _ in range(nm):
            name = txt(); en = txt()
            diffuse = struct.unpack_from('<4f', d, o); o += 16
            spec = struct.unpack_from('<4f', d, o); o += 16
            amb = struct.unpack_from('<3f', d, o); o += 12
            flag = d[o]; o += 1
            edge = struct.unpack_from('<5f', d, o); o += 20
            ti = struct.unpack_from(tfmt, d, o)[0]; o += g[3]
            si = struct.unpack_from(tfmt, d, o)[0]; o += g[3]
            smode = d[o]; o += 1
            toon_shared = d[o]; o += 1
            toon_idx = d[o]; o += 1
            memo = txt()
            fc = struct.unpack_from('<i', d, o)[0]; o += 4
            self.materials.append(dict(name=name, tex=ti, faces=fc, diffuse=diffuse, flag=flag))

        self.bone_count_off = o       # byte offset of the bone-count field
        nb = struct.unpack_from('<i', d, o)[0]; o += 4
        self.bones = []
        for _ in range(nb):
            name = txt(); en = txt()
            p = struct.unpack_from('<3f', d, o); o += 12
            parent = struct.unpack_from(bone_fmt, d, o)[0]; o += bone_size
            layer = struct.unpack_from('<i', d, o)[0]; o += 4
            bflags = struct.unpack_from('<H', d, o)[0]; o += 2
            tail = struct.unpack_from('<3f', d, o); o += 12
            b = dict(name=name, pos=p, parent=parent, layer=layer, flags=bflags, tail=tail)
            if bflags & 0x0001:  # tail is bone index
                pass
            if bflags & 0x0100:  # inherit rotation
                o += bone_size + 4
            if bflags & 0x0200:  # fixed axis
                o += 12
            if bflags & 0x0400:  # local axis
                o += 24
            if bflags & 0x0800:  # external parent
                o += 4
            if bflags & 0x2000:  # IK
                ikt = struct.unpack_from(bone_fmt, d, o)[0]; o += bone_size
                o += 4 + 4
                links = struct.unpack_from('<i', d, o)[0]; o += 4
                for _ in range(links):
                    o += bone_size
                    has_lim = d[o]; o += 1
                    if has_lim:
                        o += 24
            self.bones.append(b)
        self.bone_index = {b['name']: i for i, b in enumerate(self.bones)}
        self.morph_start = o          # byte offset of the morph count field

        # face -> material
        self.face_mat = [0] * len(self.faces)
        k = 0
        for mi, m in enumerate(self.materials):
            for _ in range(m['faces']):
                if k < len(self.face_mat):
                    self.face_mat[k] = mi
                k += 1

    def bone_world(self, pose_rot, pose_pos):
        """pose_rot[i] = (x,y,z,w) quaternion, pose_pos[i] = (x,y,z) offset."""
        world = [None] * len(self.bones)
        def calc(i):
            if world[i] is not None:
                return world[i]
            b = self.bones[i]
            pi = b['parent']
            if pi < 0 or pi >= len(self.bones):
                par = (0, 0, 0)
                pm = ((1,0,0,0),(0,1,0,0),(0,0,1,0),(0,0,0,1))
            else:
                par = self.bones[pi]['pos']
                pm = calc(pi)
            local = mat_mul(trans_mat(pose_pos[i]), rot_mat(pose_rot[i]))
            local = mat_mul(trans_mat(tuple(b['pos'][k] - par[k] for k in range(3))), local)
            world[i] = mat_mul(pm, local)
            return world[i]
        for i in range(len(self.bones)):
            calc(i)
        self._world = world
        self._skin = [mat_mul(world[i], trans_mat(tuple(-c for c in self.bones[i]['pos']))) for i in range(len(self.bones))]
        return self._skin

    def skinned(self):
        out = []
        for i, p in enumerate(self.pos):
            ws = self.bw[i]
            if len(ws) == 1:
                m = self._skin[ws[0][0]]
                out.append((m[0][0]*p[0]+m[0][1]*p[1]+m[0][2]*p[2]+m[0][3],
                            m[1][0]*p[0]+m[1][1]*p[1]+m[1][2]*p[2]+m[1][3],
                            m[2][0]*p[0]+m[2][1]*p[1]+m[2][2]*p[2]+m[2][3]))
            else:
                acc = [0.0, 0.0, 0.0]
                tot = 0.0
                for bi, w in ws:
                    if w <= 0: continue
                    m = self._skin[bi]
                    acc[0] += w*(m[0][0]*p[0]+m[0][1]*p[1]+m[0][2]*p[2]+m[0][3])
                    acc[1] += w*(m[1][0]*p[0]+m[1][1]*p[1]+m[1][2]*p[2]+m[1][3])
                    acc[2] += w*(m[2][0]*p[0]+m[2][1]*p[1]+m[2][2]*p[2]+m[2][3])
                    tot += w
                out.append(tuple(c/tot for c in acc))
        return out


def mat_mul(a, b):
    return tuple(tuple(sum(a[r][k]*b[k][c] for k in range(4)) for c in range(4)) for r in range(4))

def trans_mat(t):
    return ((1,0,0,t[0]),(0,1,0,t[1]),(0,0,1,t[2]),(0,0,0,1))

def rot_mat(q, lh=False):
    x,y,z,w = q
    n = math.sqrt(x*x+y*y+z*z+w*w) or 1.0
    x,y,z,w = x/n,y/n,z/n,w/n
    m = ((1-2*(y*y+z*z), 2*(x*y-z*w), 2*(x*z+y*w), 0),
         (2*(x*y+z*w), 1-2*(x*x+z*z), 2*(y*z-x*w), 0),
         (2*(x*z-y*w), 2*(y*z+x*w), 1-2*(x*x+y*y), 0),
         (0,0,0,1))
    if lh:  # MMD is left-handed: use the transposed rotation
        m = tuple(tuple(m[c][r] for c in range(4)) for r in range(4))
    return m

def q_axis(axis, deg):
    a = math.radians(deg) * 0.5
    s = math.sin(a)
    return (axis[0]*s, axis[1]*s, axis[2]*s, math.cos(a))


def load_vmd(path):
    d = open(path, 'rb').read()
    n = struct.unpack_from('<I', d, 50)[0]
    o = 54
    tracks = {}
    for _ in range(n):
        name = d[o:o+15].split(b'\x00')[0].decode('shift-jis', 'replace')
        f = struct.unpack_from('<I', d, o+15)[0]
        pos = struct.unpack_from('<3f', d, o+19)
        q = struct.unpack_from('<4f', d, o+31)
        o += 111
        tracks.setdefault(name, []).append((f, pos, q))
    for k in tracks:
        tracks[k].sort(key=lambda x: x[0])
    return tracks


def sample(track, frame):
    """Linear sample of a bone track at frame."""
    if not track:
        return (0,0,0), (0,0,0,1)
    if frame <= track[0][0]:
        return track[0][1], track[0][2]
    if frame >= track[-1][0]:
        return track[-1][1], track[-1][2]
    for i in range(len(track)-1):
        f0, p0, q0 = track[i]
        f1, p1, q1 = track[i+1]
        if f0 <= frame <= f1:
            t = 0.0 if f1 == f0 else (frame-f0)/(f1-f0)
            p = tuple(p0[k]+(p1[k]-p0[k])*t for k in range(3))
            q = q_nlerp(q0, q1, t)
            return p, q
    return track[-1][1], track[-1][2]

def q_nlerp(a, b, t):
    dot = sum(a[i]*b[i] for i in range(4))
    if dot < 0:
        b = tuple(-c for c in b)
    q = tuple(a[i]+(b[i]-a[i])*t for i in range(4))
    n = math.sqrt(sum(c*c for c in q)) or 1.0
    return tuple(c/n for c in q)


def render(pmx, verts, tex, W=520, H=560, yaw_deg=0.0, ppm=20.0, bg=(30,32,38), cull=0, opaque=False, vcolor=None, vflip=False):
    img = Image.new('RGB', (W, H), bg)
    px = img.load()
    zb = [[-1e9]*W for _ in range(H)]
    tw, th = tex.size
    tp = tex.load()
    cy = math.cos(math.radians(yaw_deg)); sy = math.sin(math.radians(yaw_deg))
    def proj(v):
        # rotate about Y then orthographic from -Z
        x = v[0]*cy + v[2]*sy
        z = -v[0]*sy + v[2]*cy
        return W*0.5 + x*ppm, H*0.94 - v[1]*ppm, z
    pv = [proj(v) for v in verts]
    for fi, f in enumerate(pmx.faces):
        a, b, c = pv[f[0]], pv[f[1]], pv[f[2]]
        minx = max(0, int(min(a[0], b[0], c[0]))); maxx = min(W-1, int(max(a[0], b[0], c[0]))+1)
        miny = max(0, int(min(a[1], b[1], c[1]))); maxy = min(H-1, int(max(a[1], b[1], c[1]))+1)
        if minx > maxx or miny > maxy:
            continue
        e1 = (b[0]-a[0], b[1]-a[1]); e2 = (c[0]-a[0], c[1]-a[1])
        area = e1[0]*e2[1]-e1[1]*e2[0]
        if abs(area) < 1e-9:
            continue
        if cull and (area*cull) < 0:
            continue
        inv = 1.0/area
        uv0, uv1, uv2 = pmx.uv[f[0]], pmx.uv[f[1]], pmx.uv[f[2]]
        for y in range(miny, maxy+1):
            for x in range(minx, maxx+1):
                dx = x+0.5-a[0]; dy = y+0.5-a[1]
                w1 = (dx*e2[1]-dy*e2[0])*inv
                w2 = (e1[0]*dy-e1[1]*dx)*inv
                w0 = 1.0-w1-w2
                if w0 < -0.001 or w1 < -0.001 or w2 < -0.001:
                    continue
                z = w0*a[2]+w1*b[2]+w2*c[2]
                if z <= zb[y][x]:
                    continue
                u = w0*uv0[0]+w1*uv1[0]+w2*uv2[0]
                v = w0*uv0[1]+w1*uv1[1]+w2*uv2[1]
                if vcolor is not None:
                    col = vcolor[f[0]]
                else:
                    tx = int((u % 1.0)*(tw-1)); ty = int((((1.0-v) if vflip else v) % 1.0)*(th-1))
                    col = tp[tx, ty]
                if (not opaque) and col[3] < 100:
                    continue
                zb[y][x] = z
                px[x, y] = (col[0], col[1], col[2])
    return img
