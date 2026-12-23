"""Big side-on close-up of the legs, one column per frame."""
import os, sys
sys.path.insert(0, r'D:/WorkSpace/MCmods')
from PIL import Image, ImageDraw
from mmdlib import PMX, load_vmd, sample, render

OUT = r'D:/WorkSpace/MCmods/out/su'
pmx = PMX(os.path.join(OUT, 'su_bdef2.pmx'))
tex = Image.open(os.path.join(OUT, 'su_tex.png')).convert('RGB')
name_of = {b['name']: i for i, b in enumerate(pmx.bones)}


class Legs:
    """Only the triangles that live in the leg band."""
    def __init__(self, pmx, maxy=7.2):
        self.faces = [f for f in pmx.faces if max(pmx.pos[i][1] for i in f) <= maxy]
        self.__dict__['_src'] = pmx

    def __getattr__(self, k):
        return getattr(self._src, k)


LEGS = Legs(pmx)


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


def run(tag, vmd, n, step, yaw=90, W=300, H=420, ppm=54.0):
    tracks = load_vmd(vmd)
    frames = list(range(0, n, step))
    imgs = []
    for f in frames:
        v = pose(tracks, f)
        im = render(LEGS, v, tex, W=W, H=H, yaw_deg=yaw, ppm=ppm,
                    bg=(252, 252, 254), cull=-1, opaque=True, vflip=False)
        d = ImageDraw.Draw(im)
        gy = int(H * 0.94)
        d.line([(0, gy), (W, gy)], fill=(230, 40, 40), width=2)
        d.line([(W // 2, 0), (W // 2, H)], fill=(200, 200, 210), width=1)
        d.text((5, 5), 'f%d' % f, fill=(0, 0, 0))
        imgs.append(im)
    cols = 8
    rows = (len(imgs) + cols - 1) // cols
    sh = Image.new('RGB', (W * min(cols, len(imgs)), H * rows), (255, 255, 255))
    for i, im in enumerate(imgs):
        sh.paste(im, ((i % cols) * W, (i // cols) * H))
    sh.save(os.path.join(OUT, tag))
    print('wrote', tag, sh.size)


if __name__ == '__main__':
    run('legs_walk.png', os.path.join(OUT, 'walk.vmd'), 32, 2)
    run('legs_sprint.png', os.path.join(OUT, 'sprint.vmd'), 14, 1)
