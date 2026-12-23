"""Convert C:/Users/abc08/Desktop/Su/Bomb/Bomb.glb into bomber's runtime mesh + texture.

The glb holds one mesh (484 verts, 736 tris) with a 512px diffuse and a normal map.
Minecraft has no glTF loader, so we bake the geometry into a tiny binary the mod
reads from its own assets, applying the node rotation and centring the model.

Mesh format (little endian):
    0  char[4]  magic "BM01"
    4  u32      vertexCount
    8  u32      indexCount
   12  vertices vertexCount * 8 floats: x, y, z, u, v, nx, ny, nz
    .. indices  indexCount * u32
"""

import json
import os
import shutil
import struct

GLB = "C:/Users/abc08/Desktop/Su/Bomb/Bomb.glb"
OUT_DIR = "D:/WorkSpace/MCmods/bomber/src/main/resources/assets/bomber"
MESH_OUT = os.path.join(OUT_DIR, "models", "bomb.mesh")
TEX_OUT = os.path.join(OUT_DIR, "textures", "entity", "bomb.png")
TEX_SIZE = 128


def read_glb(path):
    data = open(path, "rb").read()
    magic, version, length = struct.unpack("<III", data[:12])
    assert magic == 0x46546C67 and version == 2, "not a glb2"
    offset = 12
    gltf = bin_chunk = None
    while offset < length:
        chunk_len, chunk_type = struct.unpack("<II", data[offset:offset + 8])
        payload = data[offset + 8:offset + 8 + chunk_len]
        if chunk_type == 0x4E4F534A:
            gltf = json.loads(payload)
        elif chunk_type == 0x004E4942:
            bin_chunk = payload
        offset += 8 + chunk_len
    return gltf, bin_chunk


def accessor(gltf, bin_chunk, index):
    acc = gltf["accessors"][index]
    view = gltf["bufferViews"][acc["bufferView"]]
    count = acc["count"]
    ncomp = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[acc["type"]]
    fmt = {5126: ("f", 4), 5123: ("H", 2), 5125: ("I", 4), 5121: ("B", 1)}[acc["componentType"]]
    start = view.get("byteOffset", 0) + acc.get("byteOffset", 0)
    stride = view.get("byteStride") or ncomp * fmt[1]
    out = []
    for i in range(count):
        base = start + i * stride
        out.append(struct.unpack_from("<" + fmt[0] * ncomp, bin_chunk, base))
    return out


def quat_matrix(q):
    x, y, z, w = q
    return [
        [1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
        [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
        [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)],
    ]


def main():
    gltf, bin_chunk = read_glb(GLB)
    prim = gltf["meshes"][0]["primitives"][0]
    pos = accessor(gltf, bin_chunk, prim["attributes"]["POSITION"])
    nrm = accessor(gltf, bin_chunk, prim["attributes"]["NORMAL"])
    uv = accessor(gltf, bin_chunk, prim["attributes"]["TEXCOORD_0"])
    idx = [i[0] for i in accessor(gltf, bin_chunk, prim["indices"])]

    rot = gltf["nodes"][0].get("rotation", [0, 0, 0, 1])
    m = quat_matrix(rot)

    def apply(v):
        return (
            m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2],
            m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
            m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2],
        )

    verts = [apply(p) for p in pos]
    norms = [apply(n) for n in nrm]

    ys = [v[1] for v in verts]
    xs = [v[0] for v in verts]
    zs = [v[2] for v in verts]
    lo, hi = min(ys), max(ys)
    height = hi - lo
    cx = (min(xs) + max(xs)) / 2.0
    cz = (min(zs) + max(zs)) / 2.0
    print("bounds  x %.3f..%.3f  y %.3f..%.3f  z %.3f..%.3f"
          % (min(xs), max(xs), lo, hi, min(zs), max(zs)))
    print("height %.4f  width %.4f  depth %.4f" % (height, max(xs) - min(xs), max(zs) - min(zs)))
    us = [t[0] for t in uv]
    vs = [t[1] for t in uv]
    print("uv u %.3f..%.3f  v %.3f..%.3f" % (min(us), max(us), min(vs), max(vs)))

    os.makedirs(os.path.dirname(MESH_OUT), exist_ok=True)
    os.makedirs(os.path.dirname(TEX_OUT), exist_ok=True)

    with open(MESH_OUT, "wb") as f:
        f.write(b"BM01")
        f.write(struct.pack("<II", len(verts), len(idx)))
        for i, (x, y, z) in enumerate(verts):
            nx, ny, nz = norms[i]
            u, v = uv[i]
            f.write(struct.pack("<8f",
                                (x - cx) / height,
                                (y - (lo + height / 2.0)) / height,
                                (z - cz) / height,
                                u, v, nx, ny, nz))
        f.write(struct.pack("<%dI" % len(idx), *idx))

    size = os.path.getsize(MESH_OUT)
    print("wrote %s  %d verts %d tris  %.1f KB" % (MESH_OUT, len(verts), len(idx) // 3, size / 1024.0))

    # The glb's diffuse is 512 px but the thrown bomb is only 40-120 px tall on a 1080p
    # screen, and vanilla entity layers sample textures with nearest filtering and NO mipmaps.
    # Every pixel then picked 1 of ~16 texels and the bomb looked like confetti / "碎成洞和
    # 拉伸三角面". Baking a 128 px copy keeps it sharp up close without aliasing into noise.
    from PIL import Image
    src_tex = "C:/Users/abc08/Desktop/Su/Bomb/diffuse_bomb.png"
    with Image.open(src_tex) as im:
        im = im.convert("RGBA")
        if im.width > TEX_SIZE:
            im = im.resize((TEX_SIZE, TEX_SIZE), Image.LANCZOS)
        im.save(TEX_OUT)
        print("wrote %s  %dx%d (from 512)" % (TEX_OUT, im.width, im.height))


if __name__ == "__main__":
    main()
