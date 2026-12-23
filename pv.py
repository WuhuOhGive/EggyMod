import struct
from PIL import Image, ImageDraw, ImageFont

PMX = r'D:/WorkSpace/MCmods/out/su/su_final.pmx'
d = open(PMX,'rb').read(); o = 8
gc = d[o]; o += 1
g = list(d[o:o+gc]); o += gc
def txt():
    global o
    n = struct.unpack_from('<i', d, o)[0]; o += 4
    s = d[o:o+n].decode('utf-8'); o += n; return s
for _ in range(4): txt()
vs, bis = g[2], g[5]
nv = struct.unpack_from('<i', d, o)[0]; o += 4
P, VB = [], []
for _ in range(nv):
    P.append(struct.unpack_from('<3f', d, o)); o += 12
    o += 12 + 8 + 1
    VB.append(struct.unpack_from('<b', d, o)[0]); o += bis + 4
nf = struct.unpack_from('<i', d, o)[0]; o += 4
fmt = '<%d%s' % (nf, {1:'b',2:'h',4:'i'}[vs])
IDX = struct.unpack_from(fmt, d, o)
F = [(IDX[i], IDX[i+1], IDX[i+2]) for i in range(0, nf, 3)]

COL = {0:(255,90,90), 1:(90,140,255), 2:(120,220,120), 5:(255,220,80), 6:(230,120,255), 7:(255,150,60)}

def draw(path, axis, W=560, H=520, ppm=21.0, flip_h=False):
    # axis 'front': camera at -Z, screen x = x
    img = Image.new('RGB', (W,H), (34,36,42)); px = img.load()
    zb = [[-1e9]*W for _ in range(H)]
    def proj(p):
        sx = W*0.5 + (p[0] if not flip_h else -p[0])*ppm
        sy = H*0.96 - p[1]*ppm
        return sx, sy, (-p[2] if axis=='front' else p[0])
    for f in F:
        tri = [proj(P[i]) for i in f]
        (ax,ay,az),(bx,by,bz),(cx,cy,cz) = tri
        minx=max(0,int(min(ax,bx,cx))); maxx=min(W-1,int(max(ax,bx,cx))+1)
        miny=max(0,int(min(ay,by,cy))); maxy=min(H-1,int(max(ay,by,cy))+1)
        if minx>maxx or miny>maxy: continue
        e1=(bx-ax,by-ay); e2=(cx-ax,cy-ay)
        area=e1[0]*e2[1]-e1[1]*e2[0]
        if abs(area)<1e-9: continue
        inv=1.0/area
        col = COL.get(VB[f[0]], (150,150,150))
        for y in range(miny,maxy+1):
            for x in range(minx,maxx+1):
                px_=x+0.5-ax; py_=y+0.5-ay
                w1=(px_*e2[1]-py_*e2[0])*inv
                w2=(e1[0]*py_-e1[1]*px_)*inv
                w0=1.0-w1-w2
                if w0<0 or w1<0 or w2<0: continue
                z=w0*az+w1*bz+w2*cz
                if z<=zb[y][x]: continue
                zb[y][x]=z; px[x,y]=col
    img.save(path)
    return img
