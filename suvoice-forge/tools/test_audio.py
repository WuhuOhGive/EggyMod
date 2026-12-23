"""Run the audio self-check against the built classes.

Usage: python tools/test_audio.py
"""

import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CLASSES = os.path.join(ROOT, "build", "classes")
TOOLS = os.path.join(ROOT, "tools")
OUT = os.path.join(ROOT, "build", "test")

JDK_CANDIDATES = [
    os.environ.get("JAVA_HOME", ""),
    r"C:/Users/abc08/.jdks/jdk-17.0.21.1+2",
]


def tool(name):
    for home in JDK_CANDIDATES:
        if not home:
            continue
        for candidate in (name + ".exe", name):
            path = os.path.join(home, "bin", candidate)
            if os.path.isfile(path):
                return path
    return name


def main():
    if not os.path.isdir(CLASSES):
        sys.exit("build first: python build.py")
    os.makedirs(OUT, exist_ok=True)
    main_cp = os.pathsep.join([CLASSES, TOOLS])
    subprocess.run([tool("javac"), "--release", "17", "-encoding", "UTF-8",
                    "-cp", main_cp, "-d", OUT,
                    os.path.join(TOOLS, "AudioTest.java")], check=True, cwd=ROOT)
    result = subprocess.run([tool("java"), "-cp", os.pathsep.join([CLASSES, OUT]), "AudioTest"], cwd=ROOT)
    sys.exit(result.returncode)


if __name__ == "__main__":
    main()
