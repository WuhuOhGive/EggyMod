"""Build the 爆破师苏语音 (Su Voice) client mod into a single drop-in jar.

Usage:  python build.py [--deploy]

Output: dist/suvoice-1.0.0.jar
"""

import glob
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(ROOT, "build")
STUB_OUT = os.path.join(BUILD, "stub")
CLASS_OUT = os.path.join(BUILD, "classes")
DIST = os.path.join(ROOT, "dist")
JAR_NAME = "suvoice-1.0.0.jar"

SOURCES = sorted(glob.glob(os.path.join(ROOT, "stub", "**", "*.java"), recursive=True))
MOD_SOURCES = sorted(glob.glob(os.path.join(ROOT, "src", "com", "su", "suvoice", "*.java")))

# The takes, in the order the pools read them. Renaming a source file here is enough to swap
# a take; the jar name inside assets/suvoice/sounds/ is what the code asks for.
AUDIO = {
    # 苏跳跃 - jump trigger
    "normal0.wav": r"D:/abc08/Videos/苏跳跃1a.WAV",
    "normal1.wav": r"D:/abc08/Videos/苏跳跃2a.WAV",
    "normal2.wav": r"D:/abc08/Videos/苏跳跃3a.WAV",
    "rare0.wav": r"D:/abc08/Videos/苏跳跃1.WAV",
    "rare1.wav": r"D:/abc08/Videos/苏跳跃2.WAV",
    # 苏滚动 - sprint (roll) start
    "roll_normal0.wav": r"D:/abc08/Videos/苏滚动/苏滚动1a.WAV",
    "roll_normal1.wav": r"D:/abc08/Videos/苏滚动/苏滚动2a.WAV",
    "roll_rare0.wav": r"D:/abc08/Videos/苏滚动/苏滚动1.WAV",
    # 苏受伤 - health drop
    "hurt0.wav": r"D:/abc08/Videos/苏受伤/苏受伤1.WAV",
    "hurt1.wav": r"D:/abc08/Videos/苏受伤/苏受伤2.WAV",
    "hurt2.wav": r"D:/abc08/Videos/苏受伤/苏受伤3.WAV",
    # 苏撞击 - rolling into a living thing
    "hit0.wav": r"D:/abc08/Videos/苏撞击/苏撞击1.WAV",
    "hit1.wav": r"D:/abc08/Videos/苏撞击/苏撞击2.WAV",
    "hit2.wav": r"D:/abc08/Videos/苏撞击/苏撞击3.WAV",
}

RES = os.path.join(ROOT, "res")

GAME_DIRS = [
    r"D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/mods",
]

# JDK 17 is what the game runs on; a newer javac with --release 17 also produces usable classes.
JDK_CANDIDATES = [
    os.environ.get("JAVA_HOME", ""),
    r"C:/Users/abc08/.jdks/jdk-17.0.21.1+2",
]


def javac():
    for home in JDK_CANDIDATES:
        if not home:
            continue
        for name in ("javac.exe", "javac"):
            path = os.path.join(home, "bin", name)
            if os.path.isfile(path):
                return path
    return "javac"


def run(cmd):
    print("$", " ".join(cmd))
    subprocess.run(cmd, check=True, cwd=ROOT)


def main():
    for path in (BUILD, DIST):
        if os.path.isdir(path):
            shutil.rmtree(path)
    os.makedirs(STUB_OUT)
    os.makedirs(CLASS_OUT)
    os.makedirs(DIST)

    compiler = javac()
    run([compiler, "--release", "17", "-encoding", "UTF-8", "-d", STUB_OUT] + SOURCES)
    run([compiler, "--release", "17", "-encoding", "UTF-8",
         "-cp", STUB_OUT, "-d", CLASS_OUT] + MOD_SOURCES)

    for name in os.listdir(RES):
        src = os.path.join(RES, name)
        dst = os.path.join(CLASS_OUT, name)
        if os.path.isdir(src):
            shutil.copytree(src, dst)
        else:
            shutil.copy2(src, dst)

    audio_dir = os.path.join(CLASS_OUT, "assets", "suvoice", "sounds")
    os.makedirs(audio_dir, exist_ok=True)
    for name, source in AUDIO.items():
        if not os.path.isfile(source):
            raise SystemExit("missing audio source: " + source)
        shutil.copy2(source, os.path.join(audio_dir, name))

    jar_path = os.path.join(DIST, JAR_NAME)
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as jar:
        jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n")
        for root, _dirs, files in os.walk(CLASS_OUT):
            for name in sorted(files):
                full = os.path.join(root, name)
                rel = os.path.relpath(full, CLASS_OUT).replace("\\", "/")
                jar.write(full, rel)

    size = os.path.getsize(jar_path) / 1048576.0
    print("\nwrote %s (%.2f MB)" % (jar_path, size))

    with zipfile.ZipFile(jar_path) as jar:
        names = jar.namelist()
    print("entries: %d" % len(names))
    for entry in names:
        if not entry.startswith("assets/") or entry.endswith(".json") or entry.endswith(".png"):
            print("   ", entry)
    with zipfile.ZipFile(jar_path) as jar:
        total = 0
        for entry in names:
            if entry.endswith(".wav"):
                info = jar.getinfo(entry)
                total += info.file_size
                print("   ", entry, "%.0f KB" % (info.file_size / 1024))
    print("audio total: %.0f KB raw" % (total / 1024))

    if "--deploy" in sys.argv:
        for mods in GAME_DIRS:
            if not os.path.isdir(mods):
                continue
            target = os.path.join(mods, JAR_NAME)
            shutil.copy2(jar_path, target)
            print("deployed ->", target)


if __name__ == "__main__":
    main()
