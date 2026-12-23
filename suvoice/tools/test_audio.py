"""Decode and overlap checks against the real wav files.

Usage: python tools/test_audio.py
"""

import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STUB = os.path.join(ROOT, "build", "stub")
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
    classpath = os.pathsep.join([STUB, CLASSES, TOOLS])
    subprocess.run([tool("javac"), "--release", "17", "-encoding", "UTF-8",
                    "-cp", classpath, "-d", OUT,
                    os.path.join(TOOLS, "AudioTest.java")], check=True, cwd=ROOT)
    # build/classes doubles as the resource root: build.py copies the wav files there.
    run_cp = os.pathsep.join([STUB, CLASSES, OUT])
    result = subprocess.run([tool("java"), "-cp", run_cp, "AudioTest"], cwd=ROOT)
    sys.exit(result.returncode)


if __name__ == "__main__":
    main()
