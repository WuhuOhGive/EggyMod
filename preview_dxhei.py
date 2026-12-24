"""Preview renders for the converted mgd (devil egg) model: multi-material texture + VMD pose."""
import math
import os
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from PIL import Image, ImageDraw
from mmdlib import PMX, load_vmd, sample

OUT = r'D:/WorkSpace/MCmods/out/dxhei'


def render_multi(pmx, verts, textures, W=420, H=560, yaw_deg=0.0, ppm=22.0,
                 bg=(250, 250, 252), cull=-1, patch_y=0.0):
    img = Image.new('RGB', (W, H), bg)
    px = img.load()
    zb = [[-1e9] * W for _ in range(H)]
    cy = math.cos(math.radians(yaw_deg)); sy = math.sin(math.radians(yaw_deg))

    def proj(v):
        x = v[0] * cy + v[2] * sy
        z = -v[0] * sy + v[2] * cy
        return W * 0.5 + x * ppm, H * 0.94 - (v[1] - patch_y) * ppm, z

    pv = [proj(v) for v in verts]
    mi = 0
    face_end = 0
    for fi, f in enumerate(pmx.faces):
        while fi >= face_end:
            # PMX material face count is an index count (3 per triangle)
            face_end += pmx.materials[mi]['faces'] // 3
            mi += 1
        mat = pmx.materials[mi - 1]
        tex = textures[mat['tex']]
        tw, th = tex.size
        tp = tex.load()
        a, b, c = pv[f[0]], pv[f[1]], pv[f[2]]
        minx = max(0, int(min(a[0], b[0], c[0]))); maxx = min(W - 1, int(max(a[0], b[0], c[0])) + 1)
        miny = max(0, int(min(a[1], b[1], c[1]))); maxy = min(H - 1, int(max(a[1], b[1], c[1])) + 1)
        if minx > maxx or miny > maxy:
            continue
        e1 = (b[0] - a[0], b[1] - a[1]); e2 = (c[0] - a[0], c[1] - a[1])
        area = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(area) < 1e-9:
            continue
        if cull and (area * cull) < 0:
            continue
        inv = 1.0 / area
        uv0, uv1, uv2 = pmx.uv[f[0]], pmx.uv[f[1]], pmx.uv[f[2]]
        for y in range(miny, maxy + 1):
            for x in range(minx, maxx + 1):
                dx = x + 0.5 - a[0]; dy = y + 0.5 - a[1]
                w1 = (dx * e2[1] - dy * e2[0]) * inv
                w2 = (e1[0] * dy - e1[1] * dx) * inv
                w0 = 1.0 - w1 - w2
                if w0 < -0.001 or w1 < -0.001 or w2 < -0.001:
                    continue
                z = w0 * a[2] + w1 * b[2] + w2 * c[2]
                if z <= zb[y][x]:
                    continue
                u = w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]
                v = w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]
                tx = int((u % 1.0) * (tw - 1)); ty = int((v % 1.0) * (th - 1))
                col = tp[tx, ty]
                if col[3] < 100:
                    continue
                zb[y][x] = z
                px[x, y] = (col[0], col[1], col[2])
    return img


def main():
    pmx = PMX(os.path.join(OUT, 'dxhei.pmx'))
    textures = [Image.open(os.path.join(OUT, n)).convert('RGBA') for n in ('dxhei_tex.png', 'dxhei_weapon_tex.png')]
    name_of = {b['name']: i for i, b in enumerate(pmx.bones)}

    def pose(vmd, frame):
        rot = [(0.0, 0.0, 0.0, 1.0)] * len(pmx.bones)
        pp = [(0.0, 0.0, 0.0)] * len(pmx.bones)
        if vmd:
            for nm, t in vmd.items():
                bi = name_of.get(nm)
                if bi is None:
                    continue
                p, q = sample(t, frame)
                pp[bi] = p
                rot[bi] = q
        pmx.bone_world(rot, pp)
        return pmx.skinned()

    shots = [('idle', 'moba_dxhei_idle', 0), ('walk', 'moba_dxhei_walk', 8),
             ('attack1', 'moba_dxhei_attack1', 8), ('skill1', 'moba_dxhei_skill1', 4),
             ('skill2', 'moba_dxhei_skill2', 14), ('skill3', 'moba_ssdxhei_skill3', 18)]
    cache = {}
    for yaw in (0, 180):
        row = []
        for label, clip, frame in shots:
            if clip not in cache:
                cache[clip] = load_vmd(os.path.join(OUT, 'anims', clip + '.vmd'))
            v = pose(cache[clip], frame)
            im = render_multi(pmx, v, textures, yaw_deg=yaw)
            ImageDraw.Draw(im).text((6, 6), '%s f%d yaw%d' % (label, frame, yaw), fill=(20, 20, 20))
            row.append(im)
        sh = Image.new('RGB', (sum(im.width for im in row), row[0].height), (255, 255, 255))
        x = 0
        for im in row:
            sh.paste(im, (x, 0)); x += im.width
        sh.save(os.path.join(OUT, 'preview_yaw%d.png' % yaw))
        print('wrote preview_yaw%d.png' % yaw)
        if yaw == 180:
            # mmdlib is a plain right-handed viewer; MmdSkin maps PMX x straight to world x and
            # negates z, so the in-game front view is the horizontal mirror of this render.
            sh.transpose(Image.FLIP_LEFT_RIGHT).save(os.path.join(OUT, 'preview_ingame.png'))
            print('wrote preview_ingame.png (what the player sees in game)')


if __name__ == '__main__':
    main()
