"""Generate vanilla SoundManager-compatible Ogg assets for all EggyMod WAV sounds.

Every WAV packed in the mod is decoded to the exact same 16-bit little-endian PCM that
SoundData.decode() produces on the client, hashed (md5 of "rate|channels|" + pcm), and
encoded as an Ogg Vorbis resource under assets/eggymod/sounds/<id>.ogg (plus a soft-limited
2x "loud" render <id>_loud.ogg used when a volume slider goes above 100%).

assets/eggymod/sounds.json registers every id so Minecraft's SoundManager loads them through
the exact same pipeline as vanilla sounds (no javax.sound, no custom OpenAL sources/buffers).
"""
import hashlib
import io
import json
import math
import os
import zipfile

import numpy as np
import soundfile as sf

ROOT = os.path.dirname(os.path.abspath(__file__))
JAR = os.path.join(ROOT, "eggymod", "dist", "eggymod-2.3.9.jar")
RES_DIRS = [
    os.path.join(ROOT, "eggymod", "res"),
    os.path.join(ROOT, "eggymod-forge", "res"),
]
BOOST = 2.0
KNEE = 0.7


def limit(x):
    mag = np.abs(x)
    over = (mag - KNEE) / (1.0 - KNEE)
    shaped = KNEE + (1.0 - KNEE) * np.tanh(over)
    return np.where(mag <= KNEE, x, np.sign(x) * shaped)


def sound_id(rate, channels, pcm):
    key = ("%d|%d|" % (rate, channels)).encode("ascii") + pcm
    return "a" + hashlib.md5(key).hexdigest()[:16]


def encode_ogg(pcm, rate, channels):
    buf = io.BytesIO()
    data = pcm.astype(np.float32).reshape(-1, channels) / 32768.0
    sf.write(buf, data, rate, format="OGG", subtype="VORBIS")
    return buf.getvalue()


def main():
    z = zipfile.ZipFile(JAR)
    wavs = sorted(n for n in z.namelist() if n.endswith(".wav"))
    out = {}
    for name in wavs:
        x, rate = sf.read(io.BytesIO(z.read(name)), dtype="float32", always_2d=True)
        channels = x.shape[1]
        if channels > 2:
            raise RuntimeError("unsupported channel count in %s: %d" % (name, channels))
        pcm = np.round(x * 32768.0).clip(-32768, 32767).astype("<i2")
        sid = sound_id(rate, channels, pcm.tobytes())
        loud = np.round(limit(pcm.astype(np.float64) / 32768.0 * BOOST) * 32767.0)
        loud = loud.clip(-32768, 32767).astype("<i2")
        out[sid] = (encode_ogg(pcm, rate, channels),
                    encode_ogg(loud, rate, channels),
                    name)
    print("wavs:", len(wavs), "unique sounds:", len(out))

    sounds_json = {}
    for sid, (base, loud, name) in sorted(out.items()):
        sounds_json[sid] = {"sounds": ["eggymod:" + sid]}
        sounds_json[sid + "_loud"] = {"sounds": ["eggymod:" + sid + "_loud"]}

    total = 0
    for res in RES_DIRS:
        dst = os.path.join(res, "assets", "eggymod", "sounds")
        os.makedirs(dst, exist_ok=True)
        # clean stale generated oggs
        for fn in os.listdir(dst):
            if fn.startswith("a") and fn.endswith(".ogg"):
                os.remove(os.path.join(dst, fn))
        for sid, (base, loud, name) in sorted(out.items()):
            for suffix, data in (("", base), ("_loud", loud)):
                path = os.path.join(dst, sid + suffix + ".ogg")
                with open(path, "wb") as f:
                    f.write(data)
                total += len(data)
        with open(os.path.join(res, "assets", "eggymod", "sounds.json"), "w", encoding="utf-8") as f:
            json.dump(sounds_json, f, ensure_ascii=False, indent=2)
            f.write("\n")
    print("ogg entries:", len(out) * 2, "written bytes per res:", total)


if __name__ == "__main__":
    main()
