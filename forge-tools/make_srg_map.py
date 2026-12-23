"""Build a TSRG2 mapping (Mojmap -> SRG) from the official mappings + mcp_config merged tsrg.
Output: forge-tools/moj2srg.tsrg2, usable by ForgeAutoRenamingTool (--reverse for SRG -> Mojmap)."""
import os, re
MC = "D:/HMCL/.minecraft"
PRO = os.path.join(MC, "libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-mappings.txt")
MERGED = os.path.join(MC, "libraries/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412/mcp_config-1.20.1-20230612.114412-mappings-merged.txt")
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "moj2srg.tsrg2")

head = re.compile(r"^(\S+) -> (\S+):$")
fbody = re.compile(r"^\s+(\S+) (\S+) -> (\S+)$")
body = re.compile(r"^\s+(?:\d+:\d+:)?(\S+) (\S+?)\((.*?)\)(?: -> (\S+))?$")

moj2obf = {}
moj_fields = {}   # mojclass -> list[(mojname, obfname)]
moj_methods = {}  # mojclass -> list[(mojname, mojret, mojargs, obfname)]
cur = None
for raw in open(PRO, encoding="utf-8", errors="replace"):
    line = raw.rstrip("\n")
    m = head.match(line)
    if m:
        cur = m.group(1); moj2obf[cur] = m.group(2); continue
    if cur is None: continue
    if "(" in line:
        m = body.match(line)
        if m:
            ret, name, args, obf = m.group(1), m.group(2), m.group(3), m.group(4) or m.group(2)
            moj_methods.setdefault(cur, []).append((name, ret, args, obf))
    else:
        m = fbody.match(line)
        if m:
            moj_fields.setdefault(cur, []).append((m.group(2), m.group(3)))

merged_cls = {}
merged_fields = {}
merged_methods = {}
cur_obf = None
for raw in open(MERGED, encoding="utf-8"):
    line = raw.rstrip("\n")
    if not line.strip() or line.startswith("tsrg2"): continue
    if not line.startswith("\t"):
        p = line.split()
        if len(p) >= 2:
            cur_obf = p[0]; merged_cls[cur_obf] = p[1]
        continue
    p = line.lstrip("\t").split()
    if len(p) == 2:
        merged_fields[(cur_obf, p[0])] = p[1]
    elif len(p) >= 3:
        merged_methods[(cur_obf, p[0], p[1])] = p[2]

PRIM = {"void": "V", "boolean": "Z", "byte": "B", "short": "S", "char": "C", "int": "I", "long": "J", "float": "F", "double": "D"}

def jtype(t, use_obf):
    t = t.strip()
    if t.endswith("..."): t = t[:-3] + "[]"
    dims = ""
    while t.endswith("[]"):
        dims += "["; t = t[:-4].strip()
    if t in PRIM: return dims + PRIM[t]
    if use_obf:
        return dims + "L" + moj2obf.get(t, t).replace(".", "/") + ";"
    return dims + "L" + t.replace(".", "/") + ";"

out = ["tsrg2 moj srg"]
stats = {"c": 0, "f": 0, "m": 0}
for mojc, obf in moj2obf.items():
    srgc = merged_cls.get(obf)
    if not srgc:
        continue
    flines, mlines = [], []
    for mojname, obfname in moj_fields.get(mojc, []):
        srg = merged_fields.get((obf, obfname))
        if srg and srg != mojname:
            flines.append(f"\t{mojname} {srg}")
    for mojname, ret, args, obfname in moj_methods.get(mojc, []):
        a = "" if not args.strip() else "".join(jtype(x, True) for x in args.split(","))
        obfdesc = "(" + a + ")" + jtype(ret, True)
        srg = merged_methods.get((obf, obfname, obfdesc))
        if not srg or srg == mojname:
            continue
        mojdesc = "(" + ("" if not args.strip() else "".join(jtype(x, False) for x in args.split(","))) + ")" + jtype(ret, False)
        mlines.append(f"\t{mojname} {mojdesc} {srg}")
    if not flines and not mlines:
        continue
    out.append(f"{mojc.replace('.', '/')} {srgc}")
    out.extend(flines); out.extend(mlines)
    stats["c"] += 1; stats["f"] += len(flines); stats["m"] += len(mlines)
with open(OUT, "w", encoding="utf-8") as f:
    f.write("\n".join(out) + "\n")
print("wrote", OUT, stats)
