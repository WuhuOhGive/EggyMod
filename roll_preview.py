"""Render the roll as a filmstrip (side + front) so the tuck and the ground contact are
checkable by eye."""
import math
import os
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from PIL import Image, ImageDraw
from mmdlib import PMX, load_vmd, sample, render

OUT = r'D:/WorkSpace/MCmods/out/su'
pmx = PMX(os.path.join(OUT, 'su00.pmx'))
tex = Image.open(os.path.join(OUT, 'su00_tex.png')).convert('RGB')
name_of = {b['name']: i for i, b in enumerate(pmx.bones)}
tracks = load_vmd(os.path.join(OUT, 'sprint.vmd'))


def pose(f):
    rot = [(0.0, 0.0, 0.0, 1.0)] * len(pmx.bones)
    pp = [(0.0, 0.0, 0.0)] * len(pmx.bones)
    for nm, t in tracks.items():
        bi = name_of.get(nm)
        if bi is None:
            continue
        p, q = sample(t, f)
        pp[bi] = p
        rot[bi] = q
    pmx.bone_world(rot, pp)
    return pmx.skinned()


def strip(frames, yaw, out, W=250, H=390, ppm=14.0):
    imgs = []
    for f in frames:
        v = pose(f)
        im = render(pmx, v, tex, W=W, H=H, yaw_deg=yaw, ppm=ppm,
                    bg=(250, 250, 252), cull=-1, opaque=True, vflip=False)
        d = ImageDraw.Draw(im)
        d.line([(0, H * 0.94), (W, H * 0.94)], fill=(255, 60, 60), width=1)
        d.text((4, 4), 'f%d' % f, fill=(20, 20, 20))
        imgs.append(im)
    sh = Image.new('RGB', (W * len(imgs), H), (255, 255, 255))
    for i, im in enumerate(imgs):
        sh.paste(im, (i * W, 0))
    sh.save(out)
    print('wrote', out, sh.size)


if __name__ == '__main__':
    fr = [0, 4, 8, 12, 16, 20, 24, 28]
    strip(fr, 90, os.path.join(OUT, 'roll_side.png'))
    strip(fr, 180, os.path.join(OUT, 'roll_front.png'))
