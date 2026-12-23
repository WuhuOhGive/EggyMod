"""Mojmap owner/member -> SRG.  python moj2srg.py Owner member [member...]"""
import re, os, sys
MC = "D:/HMCL/.minecraft"
PRO = os.path.join(MC, "libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-mappings.txt")
MERGED = os.path.join(MC, "libraries/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412/mcp_config-1.20.1-20230612.114412-mappings-merged.txt")
cmap, mmap, fmap = {}, {}, {}
cur_m = cur_o = None
head = re.compile(r"^(\S+) -> (\S+):$")
fbody = re.compile(r"^\s+(\S+) (\S+) -> (\S+)$")
body = re.compile(r"^\s+\d+:\d+:(\S+) (\S+?)\((.*?)\)(?: -> (\S+))?$")
for raw in open(PRO, encoding="utf-8", errors="replace"):
    line = raw.rstrip("\n")
    m = head.match(line)
    if m:
        cur_m, cur_o = m.group(1), m.group(2); cmap[cur_m] = cur_o; continue
    if cur_m is None: continue
    m = fbody.match(line)
    if m and "(" not in line:
        fmap.setdefault((cur_m, m.group(2)), []).append((m.group(1), m.group(3))); continue
    m = body.match(line)
    if m:
        ret, name, args, obf = m.group(1), m.group(2), m.group(3), m.group(4) or m.group(2)
        mmap.setdefault((cur_m, name), []).append((f"({args}){ret}", obf))
cls, meth, fld = {}, {}, {}
cur = None
for raw in open(MERGED, encoding="utf-8"):
    line = raw.rstrip("\n")
    if not line.strip() or line.startswith("tsrg2"): continue
    if not line.startswith("\t"):
        p = line.split()
        if len(p) >= 2: cur = p[0]; cls[p[0]] = p[1]
        continue
    p = line.lstrip("\t").split()
    if len(p) == 2: fld[(cur, p[0])] = p[1]
    elif len(p) >= 3: meth[(cur, p[0], p[1])] = p[2]
PRIM = {"void": "V", "boolean": "Z", "byte": "B", "short": "S", "char": "C", "int": "I", "long": "J", "float": "F", "double": "D"}
def jtype(t):
    t = t.strip()
    if t.endswith("..."):
        t = t[:-3] + "[]"
    dims = ""
    while t.endswith("[]"):
        dims += "["; t = t[:-4].strip()
    if t in PRIM:
        return dims + PRIM[t]
    obf = cmap.get(t, t)
    return dims + "L" + obf.replace(".", "/") + ";"
def conv(args, ret):
    a = "" if not args.strip() else "".join(jtype(x) for x in args.split(","))
    return "(" + a + ")" + jtype(ret)
def report(owner, member=None):
    obf = cmap.get(owner)
    print(owner, "->", obf, "/", cls.get(obf))
    if not member or not obf: return
    for (mdesc, obfname) in mmap.get((owner, member), []):
        mm = re.match(r"\((.*)\)(.+)", mdesc)
        odesc = conv(mm.group(1), mm.group(2)) if mm else mdesc
        print("   m", mdesc, "->", meth.get((obf, obfname.replace(".", "/"), odesc)))
    for mdesc, obfname in fmap.get((owner, member), []):
        print("   f", mdesc, "->", fld.get((obf, obfname.replace(".", "/"))))
if __name__ == "__main__":
    owner = sys.argv[1]
    for n in (sys.argv[2:] or [None]):
        report(owner, n)
