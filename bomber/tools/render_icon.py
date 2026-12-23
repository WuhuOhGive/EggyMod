"""Render the baked bomb mesh into a 2D inventory icon (and the mod icon).

Tiny software rasteriser: orthographic projection + z-buffer + bilinear texture
sampling + one directional light. 4x supersampling for clean edges.
"""

import os
import struct

import numpy as np
from PIL import Image

MESH = "D:/WorkSpace/MCmods/bomber/src/main/resources/assets/bomber/models/bomb.mesh"
TEX = "D:/WorkSpace/MCmods/bomber/src/main/resources/assets/bomber/textures/entity/bomb.png"
ICON_DIR = "D:/WorkSpace/MCmods/bomber/src/main/resources/assets/bomber"

SS = 4  # supersampling


def load_mesh(path):
    data = open(path, "rb").read()
    assert data[:4] == b"BM01"
    vc, ic = struct.unpack_from("<II", data, 4)
    verts = np.frombuffer(data, dtype="<f4", count=vc * 8, offset=12).reshape(vc, 8)
    idx = np.frombuffer(data, dtype="<u4", count=ic, offset=12 + vc * 32).reshape(-1, 3)
    return verts, idx


def rotate(verts, yaw_deg, pitch_deg):
    yaw = np.radians(yaw_deg)
    pitch = np.radians(pitch_deg)
    pos = verts[:, :3].copy()
    nrm = verts[:, 5:8].copy()

    def apply(v):
        x = v[:, 0] * np.cos(yaw) + v[:, 2] * np.sin(yaw)
        z = -v[:, 0] * np.sin(yaw) + v[:, 2] * np.cos(yaw)
        y = v[:, 1] * np.cos(pitch) - z * np.sin(pitch)
        z2 = v[:, 1] * np.sin(pitch) + z * np.cos(pitch)
        return np.stack([x, y, z2], axis=1)

    return apply(pos), apply(nrm)


def sample(tex, u, v):
    h, w = tex.shape[:2]
    # glTF/Minecraft UV origin is top-left; pixels are indexed the same way.
    x = np.clip(u * w - 0.5, 0, w - 1)
    y = np.clip(v * h - 0.5, 0, h - 1)
    x0 = np.floor(x).astype(int)
    y0 = np.floor(y).astype(int)
    x1 = np.minimum(x0 + 1, w - 1)
    y1 = np.minimum(y0 + 1, h - 1)
    fx = (x - x0)[..., None]
    fy = (y - y0)[..., None]
    top = tex[y0, x0] * (1 - fx) + tex[y0, x1] * fx
    bot = tex[y1, x0] * (1 - fx) + tex[y1, x1] * fx
    return top * (1 - fy) + bot * fy


def render(yaw, pitch, size, margin=0.06):
    verts, idx = load_mesh(MESH)
    pos, nrm = rotate(verts, yaw, pitch)

    # Screen space: x right, y down, depth = z (positive towards camera).
    sx = pos[:, 0]
    sy = -pos[:, 1]
    extent = max(np.abs(sx).max(), np.abs(sy).max())
    scale = (1.0 - margin * 2) * size / (2 * extent)
    px = (sx * scale + size / 2.0)
    py = (sy * scale + size / 2.0)
    pz = pos[:, 2]

    uv = verts[:, 3:5]
    tex = np.asarray(Image.open(TEX).convert("RGBA"), dtype=np.float32) / 255.0

    color = np.zeros((size, size, 3), dtype=np.float32)
    alpha = np.zeros((size, size), dtype=np.float32)
    depth = np.full((size, size), -1e9, dtype=np.float32)

    light_dir = np.array([-0.35, 0.55, 0.75])
    light_dir /= np.linalg.norm(light_dir)
    ambient = 0.62
    diffuse_gain = 0.55

    for tri in idx:
        i0, i1, i2 = tri
        x0, y0 = px[i0], py[i0]
        x1, y1 = px[i1], py[i1]
        x2, y2 = px[i2], py[i2]
        minx = max(int(np.floor(min(x0, x1, x2))), 0)
        maxx = min(int(np.ceil(max(x0, x1, x2))), size - 1)
        miny = max(int(np.floor(min(y0, y1, y2))), 0)
        maxy = min(int(np.ceil(max(y0, y1, y2))), size - 1)
        if minx > maxx or miny > maxy:
            continue
        area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if abs(area) < 1e-9:
            continue
        ys, xs = np.mgrid[miny:maxy + 1, minx:maxx + 1]
        xs = xs + 0.5
        ys = ys + 0.5
        w0 = ((x1 - xs) * (y2 - ys) - (x2 - xs) * (y1 - ys)) / area
        w1 = ((x2 - xs) * (y0 - ys) - (x0 - xs) * (y2 - ys)) / area
        w2 = 1.0 - w0 - w1
        inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
        if not inside.any():
            continue
        z = w0 * pz[i0] + w1 * pz[i1] + w2 * pz[i2]
        win = z > depth[miny:maxy + 1, minx:maxx + 1]
        mask = inside & win
        if not mask.any():
            continue

        u = w0 * uv[i0, 0] + w1 * uv[i1, 0] + w2 * uv[i2, 0]
        v = w0 * uv[i0, 1] + w1 * uv[i1, 1] + w2 * uv[i2, 1]
        c = sample(tex, u[mask], v[mask])

        # Flat normal per triangle is plenty for a bag of spheres.
        n = nrm[i0] + nrm[i1] + nrm[i2]
        ln = np.linalg.norm(n)
        if ln > 1e-6:
            n = n / ln
        shade = ambient + diffuse_gain * max(0.0, float(np.dot(n, light_dir)))

        yy = ys[mask].astype(int)
        xx = xs[mask].astype(int)
        depth[yy, xx] = z[mask]
        alpha[yy, xx] = c[:, 3]
        color[yy, xx] = c[:, :3] * shade

    img = np.zeros((size, size, 4), dtype=np.float32)
    img[:, :, :3] = color
    img[:, :, 3] = alpha
    img = np.clip(img, 0, 1)
    img[img[:, :, 3] < 0.02, :] = 0
    img[:, :, :3] = np.where(img[:, :, 3:4] > 0, img[:, :, :3] / np.maximum(img[:, :, 3:4], 1e-4), 0)
    return Image.fromarray((img * 255).astype(np.uint8), mode="RGBA")


def downsample(img, factor):
    w, h = img.size
    return img.resize((w // factor, h // factor), Image.LANCZOS)


def main():
    big = render(yaw=28.0, pitch=-22.0, size=64 * SS)
    icon = downsample(big, SS)
    os.makedirs(os.path.join(ICON_DIR, "textures", "item"), exist_ok=True)
    icon_path = os.path.join(ICON_DIR, "textures", "item", "bomb.png")
    icon.save(icon_path)
    print("wrote", icon_path, icon.size)

    # Mod icon: 256px version on a soft dark backdrop.
    mod = downsample(render(yaw=28.0, pitch=-22.0, size=256 * SS), SS)
    canvas = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    from PIL import ImageDraw
    draw = ImageDraw.Draw(canvas)
    for i in range(256):
        t = i / 255.0
        r = int(28 + 20 * t)
        g = int(24 + 16 * t)
        b = int(30 + 22 * t)
        draw.line([(0, i), (256, i)], fill=(r, g, b, 255))
    canvas.alpha_composite(mod)
    canvas.save(os.path.join(ICON_DIR, "icon.png"))
    print("wrote", os.path.join(ICON_DIR, "icon.png"))


if __name__ == "__main__":
    main()
