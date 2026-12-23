"""Verify the reflective handles of the Forge build against the jars the game runs.

Two things get checked, because both fail silently in game:

  * every ``Class.forName("...")`` string in src/ must exist in the SRG Minecraft jar, the Forge
    jars, the instance's own mod jars, or the JDK (``java.lang.reflect`` and friends)
  * every game member the Fabric build verified by name (``GAME_HANDLES`` below, carried over from
    the Fabric check_tacz.py) must exist in the SRG jar under its translated name

Usage:  python tools/check_handles.py
Exit code 0 when everything resolves, 1 otherwise.
"""

import glob
import json
import os
import re
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "src")
MC = "D:/HMCL/.minecraft"
INSTANCE = os.path.join(MC, "versions/1.20.1-Forge2-2")
MAP = json.load(open(os.path.join(ROOT, "..", "forge-tools", "map.json"), encoding="utf-8"))

# (intermediary class, intermediary member) - the same handles the Fabric mod was verified on.
GAME_HANDLES = [
    ("net.minecraft.class_1309", "method_6047"),
    ("net.minecraft.class_1799", "method_7909"),
    ("net.minecraft.class_1792", "method_7876"),
    ("net.minecraft.class_310", "field_1690"),
    ("net.minecraft.class_315", "field_1886"),
    ("net.minecraft.class_304", "method_1434"),
    ("net.minecraft.class_1309", "method_6115"),
    ("net.minecraft.class_746", "method_3144"),
    ("net.minecraft.class_310", "field_1729"),
    ("net.minecraft.class_312", "method_1613"),
    ("net.minecraft.class_1297", "method_5845"),
    ("net.minecraft.class_310", "method_1551"),
    ("net.minecraft.class_310", "field_1724"),
    ("net.minecraft.class_310", "field_1687"),
    ("net.minecraft.class_1297", "method_24828"),
    ("net.minecraft.class_1297", "method_18798"),
    ("net.minecraft.class_746", "method_31549"),
    ("net.minecraft.class_1297", "method_5624"),
    ("net.minecraft.class_243", "method_37267"),
    ("net.minecraft.class_243", "field_1351"),
    ("net.minecraft.class_1656", "field_7479"),
    ("net.minecraft.class_1309", "method_6032"),
    ("net.minecraft.class_1297", "method_23317"),
    ("net.minecraft.class_1297", "method_23318"),
    ("net.minecraft.class_1297", "method_23321"),
    ("net.minecraft.class_1297", "method_5765"),
    ("net.minecraft.class_1937", "method_8335"),
    ("net.minecraft.class_238", None),
    ("net.minecraft.class_310", "field_1755"),
    ("net.minecraft.class_310", "method_22683"),
    ("net.minecraft.class_1041", "method_4490"),
    ("net.minecraft.class_3675", "method_15987"),
    ("net.minecraft.class_1799", "method_7969"),
]


def jars():
    """Everything a mod can link against at runtime."""
    out = []
    srg = glob.glob(os.path.join(MC, "libraries/net/minecraft/client/1.20.1-*/client-1.20.1-*-srg.jar"))
    out += srg
    out += [p for p in glob.glob(os.path.join(MC, "libraries/net/minecraftforge/**/*.jar"), recursive=True)]
    out += glob.glob(os.path.join(MC, "libraries/com/**/*.jar"), recursive=True)
    out += glob.glob(os.path.join(MC, "libraries/org/**/*.jar"), recursive=True)
    out += glob.glob(os.path.join(MC, "libraries/io/**/*.jar"), recursive=True)
    out += glob.glob(os.path.join(INSTANCE, "mods", "*.jar"))
    js = os.path.join(MC, "libraries/net/minecraft/client/1.20.1-20230612.114412")
    return sorted(set(os.path.abspath(p) for p in out if os.path.isfile(p)))


def javap(jar, cls):
    java_home = r"C:/Users/abc08/.jdks/jdk-17.0.21.1+2/bin/javap.exe"
    tool = java_home if os.path.isfile(java_home) else "javap"
    out = subprocess.run([tool, "-p", "-cp", jar, cls],
                         capture_output=True, text=True, encoding="utf-8", errors="replace")
    return out.stdout + out.stderr


def parents_of(jar, cls):
    """Superclass and interfaces named in the javap header, for inherited members."""
    body = javap(jar, cls)
    head = ""
    for line in body.splitlines()[:6]:
        if " class " in " " + line or " interface " in " " + line:
            head = line
            break
    found = []
    for kw in ("extends ", "implements "):
        pos = 0
        while kw in head[pos:]:
            pos = head.index(kw, pos) + len(kw)
            end = pos
            while end < len(head) and (head[end].isalnum() or head[end] in "._$"):
                end += 1
            name = head[pos:end]
            if name and name not in ("java.lang.Object",):
                found.append(name)
    return found


def has_member(jar, cls, name, seen=None):
    """True when the member is declared on the class or on anything it inherits from."""
    seen = seen or set()
    if cls in seen:
        return False
    seen.add(cls)
    body = javap(jar, cls)
    if re.search(r"\b%s\b" % re.escape(name), body):
        return True
    return any(has_member(jar, parent, name, seen) for parent in parents_of(jar, cls))


def find_class(jar_list, cls):
    path = cls.replace(".", "/") + ".class"
    for jar in jar_list:
        try:
            with zipfile.ZipFile(jar) as z:
                if path in z.namelist():
                    return jar
        except Exception:
            continue
    return None


def scan_sources():
    names = set()
    pattern = re.compile(r'Class\.forName\("([\w.$]+)"\)')
    for dirpath, _, files in os.walk(SRC):
        for name in files:
            if name.endswith(".java"):
                text = open(os.path.join(dirpath, name), encoding="utf-8").read()
                names.update(pattern.findall(text))
    return sorted(names)


def main():
    jar_list = jars()
    if not any("srg" in j for j in jar_list):
        sys.exit("no SRG Minecraft jar - launch the Forge instance once")

    failed = 0
    print("== Class.forName strings (%d) ==" % len(scan_sources()))
    for name in scan_sources():
        if name.startswith(("java.", "javax.", "com.su.")):
            continue
        jar = find_class(jar_list, name) if "." in name else None
        if jar is None and name.startswith("com.tacz."):
            print("  %-62s SKIP (TACZ not installed - soft dependency)" % name)
            continue
        ok = jar is not None
        print("  %-62s %s" % (name, "OK" if ok else "MISSING"))
        failed += 0 if ok else 1

    srg = [j for j in jar_list if "srg" in j][0]
    print("\n== game handles, translated (%d) ==" % len(GAME_HANDLES))
    cache = {}
    for cls, member in GAME_HANDLES:
        srg_cls = MAP["classes"].get(cls.replace(".", "/"))
        if not srg_cls:
            print("  %-62s NO CLASS MAP" % cls)
            failed += 1
            continue
        dotted = srg_cls.replace("/", ".")
        if member is None:
            print("  %-62s %s" % (dotted, "OK (class)" if find_class([srg], dotted) else "MISSING"))
            continue
        table = MAP["methods"] if member.startswith("method_") else MAP["fields"]
        srg_member = table.get(member)
        if dotted not in cache:
            cache[dotted] = javap(srg, dotted)
        ok = bool(srg_member) and has_member(srg, dotted, srg_member)
        print("  %-62s %s%s" % (dotted + "." + str(srg_member), "OK" if ok else "MISSING",
                                "" if srg_member else " (no name map)"))
        failed += 0 if ok else 1

    print("\nfailures: %d" % failed)
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
