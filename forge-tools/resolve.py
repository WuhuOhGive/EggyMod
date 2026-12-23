"""mojmap name -> SRG name lookup for 1.20.1 Forge jars.

    python resolve.py net.minecraft.client.gui.screens.Screen addRenderableWidget
    python resolve.py Screen m_7856_            # reverse lookup works too
"""
import json, os, re, sys

MC = "D:/HMCL/.minecraft"
MCFG = os.path.join(MC, "libraries/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412")
PRO = os.path.join(MCFG, "mcp_config-1.20.1-20230612.114412-mappings.txt")
MERGED = os.path.join(MCFG, "mcp_config-1.20.1-20230612.114412-mappings-merged.txt")


def parse_merged():
    cls, meth, fld = {}, {}, {}
    cur = None
    for raw in open(MERGED, encoding="utf-8"):
        line = raw.rstrip("\r\n")
        if not line.strip() or line.startswith("tsrg2"):
            continue
        if not line.startswith("\t"):
            parts = line.split()
            cur, cls[parts[0]] = parts[0], parts[1]
            continue
        p = line.rstrip("\n").lstrip("\t").split()
        if len(p) == 2:
            fld[(cur, p[0])] = p[1]
        elif len(p) >= 3:
            meth[(cur, p[0], p[1])] = p[2]
    return cls, meth, fld


def parse_pro():
    """mojmap class -> obf class, and (obf class, mojmap name) -> [(mojmap desc, obf name)]"""
    cmap, mmap, fmap = {}, {}, {}
    cur_m = cur_o = None
    head = re.compile(r"^(\S+) -> (\S+):$")
    body = re.compile(r"^\s+\S+:\S+:(\S+(?:<.*?>)?\S*) (\S+?)\((.*?)\)(?: -> (\S+))?$")
    fbody = re.compile(r"^\s+\S+:\S+:(\S+) (\S+) -> (\S+)$")
    for raw in open(PRO, encoding="utf-8"):
        line = raw.rstrip("\r\n")
        m = head.match(line)
        if m:
            cur_m, cur_o = m.group(1), m.group(2)
            cmap[cur_m] = cur_o
            continue
        if cur_m is None:
            continue
        m = fbody.match(line)
        if m and "(" not in line:
            fmap[(cur_o, m.group(3))] = m.group(2)      # obf name -> mojmap name
            continue
        m = body.match(line)
        if m:
            ret, name, args, obf = m.group(1), m.group(2), m.group(3), m.group(4) or m.group(2)
            mmap[(cur_o, obf)] = (name, f"({args}){ret}")
    return cmap, mmap, fmap


def to_obf_desc(desc, cmap):
    def conv(m):
        t = m.group(1)
        return "L" + cmap.get(t.replace("/", "."), t).replace(".", "/") + ";"
    return re.sub(r"L([\w/$]+);", conv, desc)


CLS, METH, FLD = parse_merged()
CMAP, MMAP, FMAP = parse_pro()


def report(owner, name):
    obf_owner = CMAP.get(owner)
    if not obf_owner:
        print("unknown class", owner)
        return
    print(f"{owner}  ->  {CLS.get(obf_owner, '?')}   (obf {obf_owner})")
    hits = 0
    for (o, obf), (mname, mdesc) in MMAP.items():
        if o != obf_owner or mname != name:
            continue
        odesc = to_obf_desc(mdesc, CMAP)
        srg = METH.get((obf_owner, obf, odesc))
        print(f"   {mdesc:60s} obf {obf:6s} -> {srg}")
        hits += 1
    for (o, obf), mname in FMAP.items():
        if o == obf_owner and mname == name:
            print(f"   field {mname:12s} obf {obf:6s} -> {FLD.get((obf_owner, obf))}")
            hits += 1
    if not hits:
        print("   (no member named " + name + ")")


if __name__ == "__main__":
    if len(sys.argv) == 2:
        owner = sys.argv[1]
        print(f"{owner} -> {CLS.get(CMAP.get(owner, ''), '?')}")
    else:
        report(sys.argv[1], sys.argv[2])
