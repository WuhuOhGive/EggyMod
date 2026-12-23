"""Render every expression-wheel preset by shifting face UVs by the shift the engine
actually reports (see nat/T7.java).  11 presets across 3 rows."""
import os, sys
sys.path.insert(0, r'D:/WorkSpace/MCmods')
from PIL import Image, ImageDraw
from mmdlib import PMX, render

OUT = r'D:/WorkSpace/MCmods/out/su'
pmx = PMX(os.path.join(OUT, 'su_emo.pmx'))
tex = Image.open(os.path.join(OUT, 'su_tex.png')).convert('RGB')
BASE_UV = list(pmx.uv)
FACE = [i for i, (u, v) in enumerate(pmx.uv) if v >= 0.75 and u < 0.25]


class FaceOnly:
    """front slab of the head only: the face points at -Z"""
    def __init__(self, pmx, maxz=-2.0, miny=9.5):
        self.faces = [f for f in pmx.faces
                      if all(pmx.pos[i][2] <= maxz and pmx.pos[i][1] >= miny for i in f)]
        self.__dict__['_src'] = pmx

    def __getattr__(self, k):
        return getattr(self._src, k)


SLAB = FaceOnly(pmx)
print('faces kept:', len(SLAB.faces))
Y_OFF = 10.0


def shot(shift, W=300, H=210, ppm=29.0, yaw=180):
    uv = list(BASE_UV)
    for i in FACE:
        u, v = uv[i]
        uv[i] = (u + shift, v)
    pmx.uv = uv
    pmx.bone_world([(0.0, 0.0, 0.0, 1.0)] * len(pmx.bones), [(0.0, 0.0, 0.0)] * len(pmx.bones))
    verts = [(x, y - Y_OFF, z) for x, y, z in pmx.skinned()]
    im = render(SLAB, verts, tex, W=W, H=H, yaw_deg=yaw, ppm=ppm,
                bg=(250, 250, 252), cull=-1, opaque=True, vflip=False)
    pmx.uv = list(BASE_UV)
    return im


# measured by nat/T7.java: preset -> final UV shift
LABELS = [
    ('smile', 0.00), ('blink', 0.25), ('grin', 0.50), ('cry', 0.75),
    ('laugh', 0.50), ('angry', 0.50), ('surprised', 0.50), ('sad', 0.25),
    ('wink_left', 0.25), ('wink_right', 0.25), ('mouth_open', 0.25),
]

if __name__ == '__main__':
    imgs = []
    for tag, sh in LABELS:
        im = shot(sh)
        ImageDraw.Draw(im).text((6, 6), '%s  +%.2f' % (tag, sh), fill=(0, 0, 0))
        imgs.append(im)
    W, H = imgs[0].size
    cols, rows = 4, 3
    sheet = Image.new('RGB', (W * cols, H * rows), (255, 255, 255))
    for k, im in enumerate(imgs):
        sheet.paste(im, ((k % cols) * W, (k // cols) * H))
    sheet.save(os.path.join(OUT, 'expr_check.png'))
    print('wrote expr_check.png', sheet.size)
