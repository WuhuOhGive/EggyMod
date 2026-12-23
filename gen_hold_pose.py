"""Build the gun-hold pose layers for the MMD model.

Two clips, both written next to the model so MmdSkin's AnimationLibrary finds
them by name (`<modelDir>/anims/<name>.vmd`):

    tacz_hold   arm forward, gun carried at chest height
    tacz_aim    arm raised, gun lined up with the eye

MmdSkin only ever plays an `itemActive_<item>_<hand>_<using|swinging>` layer on
its own, and TACZ never sets `isUsingItem()`, so the mod drives layer 1 itself.
The clips therefore carry exactly one bone, 右腕 - the layering rule is "bones
that appear in the clip override the layer below", the same way MmdSkin's own
swingRight.vmd only rotates 右腕.

The arm is a single bone with no elbow, so the hand can only travel on a sphere
around 右腕; each target is projected onto that sphere before solving.
"""
import math
import os
import struct
import sys

sys.path.insert(0, r'D:/WorkSpace/MCmods')
from mmdlib import PMX, q_axis

GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
MODELS = ('su00', 'su01', 'su02')

# 8 bytes of bezier control points per keyframe: the 64-byte interpolation block
# MMD expects. 20/107 is "linear in, linear out" - a static pose has no curve.
INTERP = bytes([20, 20, 99, 15, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107,
                20, 20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0,
                20, 20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0,
                20, 20, 20, 20, 20, 107, 107, 107, 107, 107, 107, 107, 107, 0, 0, 0])

VMD_HEAD = (b'Vocaloid Motion Data 0002\x00\x00\x00\x00\x00'
            + 'tacz hold'.encode('shift-jis').ljust(20, b'\x00'))
VMD_TAIL = struct.pack('<I', 0) * 6          # morph / camera / light / shadow / ik / reserved


def sub(a, b):
    return tuple(a[i] - b[i] for i in range(3))


def norm(a):
    l = math.sqrt(sum(x * x for x in a))
    return tuple(x / l for x in a)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def qmul(a, b):
    x1, y1, z1, w1 = a
    x2, y2, z2, w2 = b
    return (w1 * x2 + x1 * w2 + y1 * z2 - z1 * y2,
            w1 * y2 - x1 * z2 + y1 * w2 + z1 * x2,
            w1 * z2 + x1 * y2 - y1 * x2 + z1 * w2,
            w1 * w2 - x1 * x2 - y1 * y2 - z1 * z2)


def align(v, target_dir, twist=0.0):
    """Quaternion taking v onto target_dir, plus an optional roll about it."""
    a, b = norm(v), norm(target_dir)
    deg = math.degrees(math.acos(max(-1.0, min(1.0, dot(a, b)))))
    if deg < 1e-6:
        q = (0.0, 0.0, 0.0, 1.0)
    else:
        axis = cross(a, b)
        if dot(axis, axis) < 1e-12:                     # exactly opposite
            axis = (0.0, 0.0, 1.0) if abs(a[2]) < 0.9 else (1.0, 0.0, 0.0)
        q = q_axis(norm(axis), deg)
    if abs(twist) > 1e-6:
        q = qmul(q_axis(b, twist), q)
    return q


def write_vmd(path, bone_name, quats):
    """quats: list of (frame, quaternion). Position stays at rest."""
    out = bytearray(VMD_HEAD)
    out += struct.pack('<I', len(quats))
    for frame, q in quats:
        nb = bone_name.encode('shift-jis')[:15]
        out += nb + b'\x00' * (15 - len(nb))
        out += struct.pack('<I', frame)
        out += struct.pack('<3f', 0.0, 0.0, 0.0)
        out += struct.pack('<4f', *q)
        out += INTERP
    out += VMD_TAIL
    with open(path, 'wb') as f:
        f.write(bytes(out))


def solve(pmx, target):
    """Rotate 右腕 so the wrist bone lands on the sphere point closest to target."""
    i_wrist = pmx.bone_index['右腕']
    i_hand = pmx.bone_index['右手首']
    wrist = pmx.bones[i_wrist]['pos']
    rest = sub(pmx.bones[i_hand]['pos'], wrist)
    reach = math.sqrt(dot(rest, rest))
    u = norm(sub(target, wrist))
    return align(rest, u), tuple(wrist[k] + u[k] * reach for k in range(3))


# Hand targets in model space (-z is forward). Both stay inside the arm's reach,
# so the projection above only nudges them onto the sphere.
POSES = {
    # carried: forearm forward and a little out, chest height
    'tacz_hold': (-6.2, 8.6, -5.2),
    # aiming: higher, closer to the centre line, as if sighting down the barrel
    'tacz_aim': (-3.4, 10.4, -5.9),
}


def main():
    apply = '--dry-run' not in sys.argv
    for model in MODELS:
        model_dir = os.path.join(GAME, model)
        pmx_path = os.path.join(model_dir, model + '.pmx')
        if not os.path.exists(pmx_path):
            print('skip %s (no pmx at %s)' % (model, pmx_path))
            continue
        pmx = PMX(pmx_path)
        out_dir = os.path.join(model_dir, 'anims')
        for name, target in POSES.items():
            q, hand = solve(pmx, target)
            # Two identical keys: a static pose that still loops cleanly.
            frames = [(0, q), (40, q)]
            path = os.path.join(out_dir, name + '.vmd')
            print('%-10s 手=(%.2f, %.2f, %.2f)  q=(%.3f, %.3f, %.3f, %.3f)'
                  % ((name,) + hand + q))
            if apply:
                os.makedirs(out_dir, exist_ok=True)
                write_vmd(path, '右腕', frames)
                print('           -> %s (%d bytes)' % (path, os.path.getsize(path)))


if __name__ == '__main__':
    main()
