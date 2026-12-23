"""Preview the three Su skins: full-body compare + 4 expressions each, to confirm every
diffuse maps onto the same UV layout (no flip / no swapped panels)."""
import os
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from PIL import Image, ImageDraw
from mmdlib import PMX, render

OUT = r'D:/WorkSpace/MCmods/out/su'
SKINS = ('su00', 'su01', 'su02')
Y_OFF = 10.0


def rest_verts(pmx):
    pmx.bone_world([(0.0, 0.0, 0.0, 1.0)] * len(pmx.bones), [(0.0, 0.0, 0.0)] * len(pmx.bones))
    return pmx.skinned()


def full_body(pmx, tex, yaw, W=330, H=620, ppm=21.0):
    v = rest_verts(pmx)
    return render(pmx, v, tex, W=W, H=H, yaw_deg=yaw, ppm=ppm,
                  bg=(252, 252, 254), cull=-1, opaque=True, vflip=False)


def face_slab(pmx):
    class FaceOnly:
        def __init__(self):
            self.faces = [f for f in pmx.faces
                          if all(pmx.pos[i][2] <= -2.0 and pmx.pos[i][1] >= 9.5 for i in f)]

        def __getattr__(self, k):
            return getattr(pmx, k)

    return FaceOnly()


def face_shot(pmx, tex, shift, slab, base_uv, face_idx, W=280, H=200, ppm=28.0):
    uv = list(base_uv)
    for i in face_idx:
        u, v = uv[i]
        uv[i] = (u + shift, v)
    pmx.uv = uv
    v = [(x, y - Y_OFF, z) for x, y, z in rest_verts(pmx)]
    im = render(slab, v, tex, W=W, H=H, yaw_deg=180, ppm=ppm,
                bg=(250, 250, 252), cull=-1, opaque=True, vflip=False)
    pmx.uv = list(base_uv)
    return im


def main():
    body_imgs, face_rows = [], []
    for name in SKINS:
        pmx = PMX(os.path.join(OUT, name + '.pmx'))
        tex = Image.open(os.path.join(OUT, name + '_tex.png')).convert('RGB')

        im = full_body(pmx, tex, 180)
        ImageDraw.Draw(im).text((6, 6), name, fill=(0, 0, 0))
        body_imgs.append(im)
        # second angle: three-quarter
        im2 = full_body(pmx, tex, 215)
        ImageDraw.Draw(im2).text((6, 6), name + ' 215deg', fill=(0, 0, 0))
        body_imgs.append(im2)

        slab = face_slab(pmx)
        base_uv = list(pmx.uv)
        face_idx = [i for i, (u, v) in enumerate(pmx.uv) if v >= 0.75 and u < 0.25]
        row = []
        for tag, sh in (('smile', 0.0), ('blink', 0.25), ('grin', 0.50), ('cry', 0.75)):
            im3 = face_shot(pmx, tex, sh, slab, base_uv, face_idx)
            ImageDraw.Draw(im3).text((5, 5), '%s %s' % (name, tag), fill=(0, 0, 0))
            row.append(im3)
        face_rows.append(row)
        print('%s  face verts %d  slab faces %d' % (name, len(face_idx), len(slab.faces)))

    W, H = body_imgs[0].size
    sheet = Image.new('RGB', (W * 3, H * 2), (255, 255, 255))
    for k, im in enumerate(body_imgs):
        sheet.paste(im, ((k % 3) * W, (k // 3) * H))
    sheet.save(os.path.join(OUT, 'skins_body.png'))
    print('wrote skins_body.png', sheet.size)

    fw, fh = face_rows[0][0].size
    fs = Image.new('RGB', (fw * 4, fh * 3), (255, 255, 255))
    for r, row in enumerate(face_rows):
        for c, im in enumerate(row):
            fs.paste(im, (c * fw, r * fh))
    fs.save(os.path.join(OUT, 'skins_face.png'))
    print('wrote skins_face.png', fs.size)


if __name__ == '__main__':
    main()
