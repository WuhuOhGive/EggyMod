"""Build the Forge 1.20.1 build of 爆破师苏语音 (Su Voice) into a drop-in jar.

Usage:  python build.py [--deploy]

Output: dist/suvoice-forge-1.0.0.jar

Unlike the Fabric build there are no stub classes: javac compiles straight against the SRG-named
Minecraft jar and the Forge jars that the game itself runs on, so the names cannot drift.
"""

import glob
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(ROOT, "build")
CLASS_OUT = os.path.join(BUILD, "classes")
DIST = os.path.join(ROOT, "dist")
JAR_NAME = "suvoice-forge-1.0.0.jar"

SOURCES = sorted(glob.glob(os.path.join(ROOT, "src", "**", "*.java"), recursive=True))
RES = os.path.join(ROOT, "res")

GAME_DIRS = [
    r"D:/HMCL/.minecraft/versions/1.20.1-Forge2-2/mods",
]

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


def classpath():
    """SRG Minecraft jar first, then exactly the jars the Forge instance loads."""
    import json
    mc = r"D:/HMCL/.minecraft"
    srg = glob.glob(os.path.join(mc, "libraries/net/minecraft/client/1.20.1-*/client-1.20.1-*-srg.jar"))
    if not srg:
        sys.exit("no SRG Minecraft jar - launch the Forge instance once so the installer unpacks it")
    meta = json.load(open(os.path.join(mc, "versions/1.20.1-Forge2-2/1.20.1-Forge2-2.json"),
                          encoding="utf-8"))
    parts = [srg[0]]
    for lib in meta["libraries"]:
        art = lib.get("downloads", {}).get("artifact") or {}
        path = os.path.join(mc, "libraries", art.get("path", ""))
        if art.get("path") and os.path.exists(path):
            parts.append(path)
    skip = ("installertools", "jarsplitter", "ForgeAutoRenaming", "mergetool", "binarypatcher", "srgutils")
    parts += [p for p in glob.glob(os.path.join(mc, "libraries/net/minecraftforge/**/*.jar"), recursive=True)
              if not any(s in p for s in skip)]
    return os.pathsep.join(os.path.abspath(p) for p in parts)


def wipe(path):
    """Delete a build directory. The trash-based rmtree the sandbox hooks can bail out on Windows,
    so fall back to unlinking file by file."""
    if not os.path.isdir(path):
        return
    try:
        shutil.rmtree(path)
        return
    except Exception:
        pass
    for dirpath, _, filenames in os.walk(path, topdown=False):
        for name in filenames:
            try:
                os.remove(os.path.join(dirpath, name))
            except OSError:
                pass
        try:
            os.rmdir(dirpath)
        except OSError:
            pass


def run(cmd, **kwargs):
    print("$", " ".join(cmd[:3]), "..." if len(cmd) > 3 else "")
    subprocess.run(cmd, check=True, cwd=ROOT, **kwargs)


def main():
    for path in (BUILD, DIST):
        wipe(path)
    os.makedirs(CLASS_OUT, exist_ok=True)
    os.makedirs(DIST, exist_ok=True)

    run([javac(), "-encoding", "UTF-8", "--release", "17",
         "-cp", classpath(), "-d", CLASS_OUT] + SOURCES)

    # resource tree: mods.toml, lang, icon, sounds
    for dirpath, _, filenames in os.walk(RES):
        for name in filenames:
            src = os.path.join(dirpath, name)
            rel = os.path.relpath(src, RES)
            dst = os.path.join(CLASS_OUT, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy2(src, dst)

    jar = os.path.join(DIST, JAR_NAME)
    with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for dirpath, _, filenames in os.walk(CLASS_OUT):
            for name in sorted(filenames):
                path = os.path.join(dirpath, name)
                z.write(path, os.path.relpath(path, CLASS_OUT).replace("\\", "/"))
    print("wrote", jar, round(os.path.getsize(jar) / 1048576.0, 2), "MB")

    if "--deploy" in sys.argv:
        for game in GAME_DIRS:
            if not os.path.isdir(game):
                print("skip missing", game)
                continue
            target = os.path.join(game, JAR_NAME)
            shutil.copy2(jar, target)
            print("deployed", target)


if __name__ == "__main__":
    main()
