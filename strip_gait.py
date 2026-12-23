"""Render a strip of side views so leg / boot continuity can be eyeballed."""
import os, sys
sys.path.insert(0, r'D:/WorkSpace/MCmods')
from PIL import Image, ImageDraw
from mmdlib import PMX, load_vmd, sample, render

OUT = r'D:/WorkSpace/MCmods/out/su'
pmx = PMX(os.path.join(OUT, 'su_bdef2.pmx'))
tex = Image.open(os.path.join(OUT, 'su_tex.png')).convert('RGB')
name_of = {b['name']: i for i, b in enumerate(pmx.bones)}
boot_l = [i for i, w in enumerate(pmx.bw) if w[0][0] == 8]
boot_r = [i for i, w in enumerate(pmx.bw) if w[0][0] == 9]


def pose(tracks, f):
    rot = [(0.0, 0.0, 0.0, 1.0)] * len(pmx.bones)
    ppos = [(0.0, 0.0, 0.0)] * len(pmx.bones)
    for nm, tr in tracks.items():
        bi = name_of.get(nm)
        if bi is None:
            continue
        pv, qv = sample(tr, f)
        ppos[bi] = pv
        rot[bi] = qv
    pmx.bone_world(rot, ppos)
    return pmx.skinned()


class Lower:
    """Proxy that only exposes the triangles below a height so the strip shows legs."""
    def __init__(self, pmx, maxy=8.6):
        self.faces = [f for f in pmx.faces
                      if max(pmx.pos[i][1] for i in f) <= maxy]
        self.__dict__['_src'] = pmx

    def __getattr__(self, k):
        return getattr(self._src, k)


LOW = Lower(pmx)


def strip(vmd, n, step, out, yaw=90, W=230, H=300, ppm=33.0):
    tracks = load_vmd(vmd)
    frames = list(range(0, n, step))
    imgs = []
    for f in frames:
        v = pose(tracks, f)
        im = render(LOW, v, tex, W=W, H=H, yaw_deg=yaw, ppm=ppm,
                    bg=(248, 248, 250), cull=-1, opaque=True, vflip=False)
        d = ImageDraw.Draw(im)
        gy = int(H * 0.94)
        d.line([(0, gy), (W, gy)], fill=(255, 60, 60), width=1)
        d.text((4, 4), 'f%d' % f, fill=(20, 20, 20))
        imgs.append(im)
    sh = Image.new('RGB', (W * len(imgs), H), (255, 255, 255))
    for i, im in enumerate(imgs):
        sh.paste(im, (i * W, 0))
    sh.save(out)
    print('wrote', out, sh.size)


if __name__ == '__main__':
    strip(os.path.join(OUT, 'walk.vmd'), 32, 2, os.path.join(OUT, 'strip_walk.png'))
    strip(os.path.join(OUT, 'sprint.vmd'), 14, 1, os.path.join(OUT, 'strip_sprint.png'))
