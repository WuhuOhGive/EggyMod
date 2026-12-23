"""Yarn named class/member -> official class + SRG member.

    python y2s.py <yarn/internal class or dotted class> [member...]

Prints the official (Mojmap) class path and, for every member name, all matching methods and
fields with their Yarn descriptor, intermediary id and SRG name (from map.json).
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
TINY = os.path.expanduser(
    "~/.gradle/caches/fabric-loom/1.20.1/net.fabricmc.yarn.1_20_1.1.20.1+build.10-v2/mappings.tiny")
MAP = json.load(open(os.path.join(ROOT, "map.json"), encoding="utf-8"))

classes = {}     # named internal -> (obf, inter)
methods = {}     # named internal -> list[(named, inter, desc)]
fields = {}      # named internal -> list[(named, inter, desc)]

cur = None
with open(TINY, encoding="utf-8") as f:
    for raw in f:
        line = raw.rstrip("\n")
        if not line:
            continue
        if line.startswith("c\t"):
            p = line.split("\t")
            if len(p) >= 4:
                cur = p[3]
                classes[cur] = (p[1], p[2])
                methods.setdefault(cur, [])
                fields.setdefault(cur, [])
        elif cur is None:
            continue
        elif line.startswith("\tm\t"):
            p = line.split("\t")
            if len(p) >= 6:
                methods[cur].append((p[5], p[4], p[2]))
        elif line.startswith("\tf\t"):
            p = line.split("\t")
            if len(p) >= 6:
                fields[cur].append((p[5], p[4], p[2]))


def norm(name):
    name = name.replace(".", "/")
    if name in classes:
        return name
    if name.startswith("net/minecraft/"):
        return name
    return name


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return
    cls = norm(sys.argv[1])
    if cls not in classes:
        # try suffix match by simple name
        hits = [c for c in classes if c.endswith("/" + cls)]
        if len(hits) == 1:
            cls = hits[0]
        else:
            print("NO CLASS", sys.argv[1], "candidates:", hits[:10])
            return
    inter_cls = classes[cls][1]
    official = MAP["classes"].get(inter_cls, inter_cls)
    print(f"{cls} -> {inter_cls} -> {official.replace('/', '.')}")
    for member in sys.argv[2:]:
        found = False
        for named, inter, desc in methods.get(cls, []):
            if named == member:
                found = True
                srg = MAP["methods"].get(inter, "?")
                print(f"  m {desc} {named} -> {inter} -> {srg}")
        for named, inter, desc in fields.get(cls, []):
            if named == member:
                found = True
                srg = MAP["fields"].get(inter, "?")
                print(f"  f {desc} {named} -> {inter} -> {srg}")
        if not found:
            print(f"  (none) {member}")


if __name__ == "__main__":
    main()
