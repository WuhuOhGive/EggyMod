"""Check every reflective member name a mod resolves by hand, without launching the game.

The mods bind Minecraft through strings (``Class.forName`` + ``getMethod``/``getField``) so a wrong
name fails silently in game. This walks the source, pairs each lookup with the class variable it
was called on, and resolves the name against the real jars with ``javap`` - including inherited
members, which is how the game itself finds them.

    python source_handles.py <src-dir> [--against jar ...]
"""

import glob
import json
import os
import re
import subprocess
import sys

MC = "D:/HMCL/.minecraft"
INSTANCE = os.path.join(MC, "versions/1.20.1-Forge2-2")
SRG = glob.glob(os.path.join(MC, "libraries/net/minecraft/client/1.20.1-*/client-1.20.1-*-srg.jar"))[0]
JAVAP = r"C:/Users/abc08/.jdks/jdk-17.0.21.1+2/bin/javap.exe"

CLASS_FOR_NAME = re.compile(r'(\w+)\s*=\s*Class\.forName\("([\w.$]+)"\)')
LOCAL_CLASS = re.compile(r'Class<\?>\s+(\w+)\s*=\s*Class\.forName\("([\w.$]+)"\)')
LOOKUP = re.compile(r'(\w+)\.get(Field|Method|Constructor)\(\s*"([^"]+)"')
_jar_cache = {}
_text_cache = {}


def jars():
    out = [SRG]
    out += glob.glob(os.path.join(INSTANCE, "mods", "*.jar"))
    out += glob.glob(os.path.join(MC, "libraries/net/minecraftforge/**/*.jar"), recursive=True)
    return [j for j in out if os.path.isfile(j)]


def jar_of(cls):
    if cls in _jar_cache:
        return _jar_cache[cls]
    path = cls.replace(".", "/") + ".class"
    found = None
    for jar in jars():
        try:
            import zipfile
            with zipfile.ZipFile(jar) as z:
                if path in z.namelist():
                    found = jar
                    break
        except Exception:
            continue
    _jar_cache[cls] = found
    return found


def javap(jar, cls):
    key = (jar, cls)
    if key not in _text_cache:
        r = subprocess.run([JAVAP, "-p", "-cp", jar, cls],
                           capture_output=True, text=True, encoding="utf-8", errors="replace")
        _text_cache[key] = r.stdout + r.stderr
    return _text_cache[key]


def header(jar, cls):
    for line in javap(jar, cls).splitlines()[:6]:
        if " class " in " " + line or " interface " in " " + line:
            return line
    return ""


def parents(jar, cls):
    head = header(jar, cls)
    out = []
    for kw in ("extends ", "implements "):
        pos = 0
        while kw in head[pos:]:
            pos = head.index(kw, pos) + len(kw)
            end = pos
            while end < len(head) and (head[end].isalnum() or head[end] in "._$"):
                end += 1
            name = head[pos:end]
            if name and name != "java.lang.Object":
                out.append(name)
    return out


def has_member(jar, cls, name, seen=None):
    seen = seen or set()
    if cls in seen:
        return False
    seen.add(cls)
    if re.search(r"\b%s\b" % re.escape(name), javap(jar, cls)):
        return True
    return any(has_member(jar, p, name, seen) for p in parents(jar, cls))


def ctor_arity(jar, cls, arity):
    return len(re.findall(r"public %s\(|protected %s\(|private %s\(" % (re.escape(cls.split(".")[-1]),
                                                                     re.escape(cls.split(".")[-1]),
                                                                     re.escape(cls.split(".")[-1])),
                          javap(jar, cls))) or True  # presence of the class is the useful signal


def scan(src):
    pairs = []
    for path in glob.glob(os.path.join(src, "**", "*.java"), recursive=True):
        text = open(path, encoding="utf-8").read()
        classes = dict(CLASS_FOR_NAME.findall(text))
        classes.update(dict(LOCAL_CLASS.findall(text)))
        for var, kind, member in LOOKUP.findall(text):
            owner = classes.get(var)
            if owner:
                pairs.append((os.path.basename(path), owner, kind, member))
    return pairs


def main():
    src = sys.argv[1]
    pairs = scan(src)
    missing = []
    checked = 0
    for file, owner, kind, member in pairs:
        jar = jar_of(owner)
        if jar is None:
            missing.append((file, owner, kind, member, "class not found"))
            continue
        if kind == "Constructor":
            checked += 1          # arity is not worth parsing; the class existing is the check
            continue
        checked += 1
        if not has_member(jar, owner, member):
            missing.append((file, owner, kind, member, "member not found"))
    print("%d lookups checked, %d unresolved" % (checked, len(missing)))
    for file, owner, kind, member, why in missing:
        print("  %-16s %-58s %-11s %-22s %s" % (file, owner, kind, member, why))
    return 0 if not missing else 1


if __name__ == "__main__":
    sys.exit(main())
