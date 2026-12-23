"""Copy the built bomber jar into the modded game instance.

Usage:  python deploy.py [--game DIR]

Gradle does the compiling (see build.bat / ./gradlew build), this just drops the
result where the game can find it and backs up the previous copy.
"""

import os
import shutil
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
JAR = os.path.join(ROOT, "build", "libs", "bomber-1.0.0.jar")
GAME_DIRS = [
    r"D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/mods",
]
BACKUP = os.path.join(ROOT, "out", "previous")


def main():
    if not os.path.isfile(JAR):
        sys.exit("missing %s - run the build first" % JAR)

    dirs = GAME_DIRS
    if "--game" in sys.argv:
        dirs = [sys.argv[sys.argv.index("--game") + 1]]

    for mods in dirs:
        if not os.path.isdir(mods):
            print("skip (no such dir):", mods)
            continue
        target = os.path.join(mods, os.path.basename(JAR))
        if os.path.isfile(target):
            os.makedirs(BACKUP, exist_ok=True)
            shutil.copy2(target, os.path.join(BACKUP, os.path.basename(JAR)))
        shutil.copy2(JAR, target)
        print("deployed ->", target, "%.1f KB" % (os.path.getsize(target) / 1024.0))


if __name__ == "__main__":
    main()
