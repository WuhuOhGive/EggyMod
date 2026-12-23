"""SRG member/class -> Mojmap name.
    python srg2moj.py <Mojmap simple class or SRG dotted class> [srgMember ...]
With no members prints every mapped field/method of the class as `f|m <srg> = <mojmap>`."""
import re, os, sys, json
ROOT = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(ROOT, "srg2moj.json")
MC = "D:/HMCL/.minecraft"
PRO = os.path.join(MC, "libraries/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-mappings.txt")
MERGED = os.path.join(MC, "libraries/de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412/mcp_config-1.20.1-20230612.114412-mappings-merged.txt")

def build():
    head = re.compile(r"^(\S+) -> (\S+):$")
    fbody = re.compile(r"^\s+(\S+) (\S+) -> (\S+)$")
    body = re.compile(r"^\s+\d+:\d+:(\S+) (\S+?)\((.*?)\)(?: -> (\S+))?$")
    moj2obf = {}
    # obfname -> mojname per mojclass
    f_moj = {}
    m_moj = {}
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
                obf = m.group(4) or m.group(2)
                m_moj.setdefault((cur, obf), set()).add(m.group(2))
        else:
            m = fbody.match(line)
            if m:
                f_moj.setdefault((cur, m.group(3)), set()).add(m.group(2))
    obf2moj = {v: k for k, v in moj2obf.items()}
    cls_srg = {}
    f_srg = {}
    m_srg = {}
    cur = None
    for raw in open(MERGED, encoding="utf-8"):
        line = raw.rstrip("\n")
        if not line.strip() or line.startswith("tsrg2"): continue
        if not line.startswith("\t"):
            p = line.split()
            if len(p) >= 2:
                cur = p[0]; cls_srg[p[1].replace("/", ".")] = p[0]
            continue
        p = line.lstrip("\t").split()
        if len(p) == 2:
            f_srg[(cur, p[0])] = p[1]
        elif len(p) >= 3:
            m_srg[(cur, p[0])] = p[2]
    out = {"classes": {}, "fields": {}, "methods": {}}
    for mojc, obf in moj2obf.items():
        seen = set()
        for (obfname), srg in [(k[1], v) for k, v in f_srg.items() if k[0] == obf]:
            names = f_moj.get((mojc, obfname))
            if names:
                for n in names: out["fields"].setdefault(mojc, {})[srg] = n
        for (obfname), srg in [(k[1], v) for k, v in m_srg.items() if k[0] == obf]:
            names = m_moj.get((mojc, obfname))
            if names:
                for n in names: out["methods"].setdefault(mojc, {}).setdefault(srg, n)
    json.dump(out, open(CACHE, "w", encoding="utf-8"))
    return out

if os.path.exists(CACHE):
    DATA = json.load(open(CACHE, encoding="utf-8"))
else:
    DATA = build()

def find(name):
    for c in DATA["fields"]:
        if c == name or c.split(".")[-1] == name or c.replace("$", ".").split(".")[-1] == name:
            return c
    for c in DATA["methods"]:
        if c == name or c.split(".")[-1] == name or c.replace("$", ".").split(".")[-1] == name:
            return c
    return None

if __name__ == "__main__":
    c = find(sys.argv[1])
    if not c:
        print("no class", sys.argv[1]); sys.exit()
    flds = DATA["fields"].get(c, {}); mths = DATA["methods"].get(c, {})
    if len(sys.argv) > 2:
        for s in sys.argv[2:]:
            print(" ", s, "f:", flds.get(s, "-"), "m:", mths.get(s, "-"))
    else:
        print(c)
        for s, n in sorted(flds.items()): print("  f", s, "=", n)
        for s, n in sorted(mths.items()): print("  m", s, "=", n)
