"""Mojmap (Forge source names) -> SRG lookup.  python mojmap.py Class member [member...]"""
import re, os, sys
MC = "D:/HMCL/.minecraft"
MCFG = os.path.join(MC, "libraries/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412")
PRO = os.path.join(MCFG, "mcp_config-1.20.1-20230612.114412-mappings.txt")
MERGED = os.path.join(MCFG, "mcp_config-1.20.1-20230612.114412-mappings-merged.txt")

def parse_pro():
    cmap, mmap, fmap = {}, {}, {}
    cur_m = cur_o = None
    head = re.compile(r"^(\S+) -> (\S+):$")
    body = re.compile(r"^\s+\S+:\S+:(\S+) (\S+)\((.*?)\)(?: -> (\S+))?$")
    fbody = re.compile(r"^\s+\S+:\S+:(\S+) (\S+) -> (\S+)$")
    for raw in open(PRO, encoding="utf-8"):
        line = raw.rstrip("\n")
        m = head.match(line)
        if m:
            cur_m, cur_o = m.group(1), m.group(2); cmap[cur_m] = cur_o; continue
        if cur_m is None: continue
        m = fbody.match(line)
        if m and "(" not in line:
            fmap[(cur_o, m.group(3))] = (m.group(2), m.group(1)); continue
        m = body.match(line)
        if m:
            ret, name, args, obf = m.group(1), m.group(2), m.group(3), m.group(4) or m.group(2)
            mmap[(cur_o, obf)] = (name, f"({args}){ret}")
    return cmap, mmap, fmap

def parse_merged():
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
    return cls, meth, fld

CMAP, MMAP, FMAP = parse_pro()
CLS, METH, FLD = parse_merged()
def conv(desc):
    return re.sub(r"L([\w/$]+);", lambda m: "L" + CMAP.get(m.group(1).replace("/", "."), m.group(1).replace(".", "/")) + ";", desc)
def report(owner, member=None):
    obf = CMAP.get(owner)
    print(owner, "-> obf", obf, "srg", CLS.get(obf))
    if not member or not obf: return
    for (o, obfname), (mname, mdesc) in MMAP.items():
        if o != obf or mname != member: continue
        odesc = conv(mdesc)
        print("  m", mdesc, "obf", obfname, "->", METH.get((obf, obfname, odesc)))
    for (o, obfname), (mname, mdesc) in FMAP.items():
        if o != obf or mname != member: continue
        print("  f", mdesc, "obf", obfname, "->", FLD.get((obf, obfname)))
if __name__ == "__main__":
    report(sys.argv[1], sys.argv[2] if len(sys.argv)>2 else None)
    for m in sys.argv[3:]:
        report(sys.argv[1], m)
