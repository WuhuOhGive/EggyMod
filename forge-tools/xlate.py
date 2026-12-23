"""Rewrite Fabric-intermediary Java sources into Forge-SRG sources.

    python xlate.py <src-dir> <dst-dir>

Class names become fully-qualified Mojang paths (imports are left behind and cleaned up by
hand), method_xxx becomes m_xxx_, field_xxx becomes f_xxx_. Anything the map cannot resolve is
listed so it can be handled by hand.
"""
import json, os, re, shutil, sys

MAP = json.load(open(os.path.join(os.path.dirname(__file__), "map.json"), encoding="utf-8"))
CLASS = MAP["classes"]
METHOD = MAP["methods"]
FIELD = MAP["fields"]
CONFLICT = MAP["conflicts"]

TOKEN = re.compile(r"(?<![\w$])(class_\d+(?:\$[\w$]+)?|method_\d+|field_\d+)(?![\w$])")
unresolved = {}
conflicted = {}


DOTTED = re.compile(r"net\.minecraft\.(class_\d+(?:\$[\w$]+)?)")
QUOTED = re.compile(r"\"(method_\d+|field_\d+)\"")


def convert(text):
    def dotted(m):
        token = m.group(1)
        hit = CLASS.get(token) or CLASS.get("net/minecraft/" + token)
        if not hit:
            unresolved[token] = unresolved.get(token, 0) + 1
            return m.group(0)
        return hit.replace("/", ".")

    def quoted(m):
        token = m.group(1)
        table = METHOD if token.startswith("method_") else FIELD
        hit = table.get(token)
        if not hit:
            unresolved[token] = unresolved.get(token, 0) + 1
            return m.group(0)
        return '"' + hit + '"'

    text = DOTTED.sub(dotted, text)
    text = QUOTED.sub(quoted, text)

    def sub(m):
        token = m.group(1)
        if token.startswith("class_"):
            hit = CLASS.get(token) or CLASS.get("net/minecraft/" + token)
            if hit:
                return hit.replace("/", ".")
            unresolved[token] = unresolved.get(token, 0) + 1
            return token
        table = METHOD if token.startswith("method_") else FIELD
        hit = table.get(token)
        if hit and ("m" if token.startswith("method_") else "f") in ("m", "f"):
            if token in CONFLICT.get("m" if token.startswith("method_") else "f", {}):
                conflicted[token] = CONFLICT["m" if token.startswith("method_") else "f"][token]
            return hit
        unresolved[token] = unresolved.get(token, 0) + 1
        return token
    return TOKEN.sub(sub, text).replace('net.minecraft.net.minecraft.', 'net.minecraft.')


def main(src, dst):
    if os.path.exists(dst):
        shutil.rmtree(dst)
    for dirpath, dirnames, filenames in os.walk(src):
        for name in filenames:
            if not name.endswith(".java"):
                continue
            path = os.path.join(dirpath, name)
            rel = os.path.relpath(path, src)
            out = os.path.join(dst, rel)
            os.makedirs(os.path.dirname(out), exist_ok=True)
            with open(path, encoding="utf-8") as f:
                body = f.read()
            with open(out, "w", encoding="utf-8") as f:
                f.write(convert(body))
            print("translated", rel)
    if unresolved:
        print("\nUNRESOLVED")
        for k, v in sorted(unresolved.items()):
            print("  ", k, v)
    if conflicted:
        print("\nCONFLICTED")
        for k, v in sorted(conflicted.items()):
            print("  ", k, v)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
