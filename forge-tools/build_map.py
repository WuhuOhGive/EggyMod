"""intermediary (Fabric) -> SRG (Forge 1.20.1) name map.

Chain: yarn mappings.tiny gives intermediary <- official(obf) per member,
mcp_config's merged tsrg gives obf -> srg. Both are already on disk.
"""
import json, os, re, glob, sys

ROOT = "D:/HMCL/.minecraft"
TINY = glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/1.20.1/net.fabricmc.yarn*/mappings.tiny"))[0]
MERGED = os.path.join(ROOT, "libraries/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412",
                      "mcp_config-1.20.1-20230612.114412-mappings-merged.txt")

# --- obf -> srg from merged tsrg2 ------------------------------------------------
cls = {}      # obf class -> srg class path
meth = {}     # (obf class, obf name, obf desc) -> srg name
fld = {}      # (obf class, obf name) -> srg name
cur = None
for line in open(MERGED, encoding="utf-8"):
    if not line.strip():
        continue
    if not line.startswith("\t"):
        parts = line.rstrip("\n").split()
        if len(parts) >= 2 and not line.startswith("tsrg2"):
            cur = parts[0]
            cls[cur] = parts[1]
        continue
    parts = line.rstrip("\n").strip().split()
    if len(parts) == 2:                     # field: obf srg
        fld[(cur, parts[0])] = parts[1]
    elif len(parts) >= 3:                   # method: obf (desc)ret srg
        m = re.match(r"(\S+)\s+(\(.*)$", " ".join(parts[:2]))
        meth[(cur, parts[0], parts[1])] = parts[2]

print("obf classes", len(cls), "methods", len(meth), "fields", len(fld))

# --- intermediary -> obf -> srg -------------------------------------------------
im_class = {}     # intermediary class -> srg class path
im_method = {}    # intermediary method name (global) -> srg name
im_field = {}
conflicts = {"m": {}, "f": {}}

cur_obf = cur_im = None
for line in open(TINY, encoding="utf-8"):
    if line.startswith("c\t"):
        _, obf, im, named = line.rstrip("\n").split("\t")[:4]
        cur_obf, cur_im = obf, im
        target = cls.get(obf)
        if target:
            im_class[im] = target
    elif line.startswith("\tm\t") or line.startswith("\tf\t"):
        p = line.rstrip("\n").lstrip("\t").split("\t")
        kind, desc, obf, im = p[0].strip(), p[1], p[2], p[3]
        if kind == "m":
            srg = meth.get((cur_obf, obf, desc))
            table, bucket = im_method, "m"
        else:
            srg = fld.get((cur_obf, obf))
            table, bucket = im_field, "f"
        if not srg:
            continue
        old = table.get(im)
        if old and old != srg:
            conflicts[bucket].setdefault(im, {old, srg})
        else:
            table[im] = srg

print("mapped classes", len(im_class), "methods", len(im_method), "fields", len(im_field))
print("conflicting method names", len(conflicts["m"]), "fields", len(conflicts["f"]))
for k in list(conflicts["m"])[:8]:
    print("  conflict m", k, conflicts["m"][k])

out = "D:/WorkSpace/MCmods/forge-tools/map.json"
json.dump({"classes": im_class, "methods": im_method, "fields": im_field,
           "conflicts": {k: {n: sorted(v) for n, v in d.items()} for k, d in conflicts.items()}},
          open(out, "w", encoding="utf-8"), ensure_ascii=False)
print("wrote", out)
for probe in ("net/minecraft/class_1309", "method_6032", "method_5624", "method_37267", "net/minecraft/class_310", "net/minecraft/class_437"):
    print(" ", probe, "->", im_class.get(probe) or im_method.get(probe) or im_field.get(probe))
