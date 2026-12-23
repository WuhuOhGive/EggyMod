"""Yarn owner+member -> SRG.  python ymap2.py ClassYarn member [member...]"""
import sys, json, glob, os
TINY = glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/1.20.1/net.fabricmc.yarn*/mappings.tiny"))[0]
MAP = json.load(open(os.path.join(os.path.dirname(__file__), "map.json")))
C, M, F = MAP["classes"], MAP["methods"], MAP["fields"]
cls = {}; members = {}
cur_im = cur_named = None
for line in open(TINY, encoding="utf-8"):
    parts = line.rstrip("\n").split("\t")
    if parts[0] == "c":
        _, obf, im, named = parts[:4]
        cur_im = im; cur_named = named; cls[named] = im
    elif parts[0] == "" and parts[1] in ("m", "f"):
        kind = parts[1]
        _, _, desc, obf, im, named = parts[:6]
        members.setdefault((cur_named, named), []).append((kind, im, desc))
def lookup(owner, name):
    im_owner = cls.get(owner)
    if not im_owner:
        print("unknown yarn class", owner); return
    hits = members.get((owner, name))
    if not hits:
        print(owner, name, "NO YARN MEMBER"); return
    print(owner, name, "owner_srg=", C.get(im_owner))
    for kind, im, desc in hits:
        srg = M.get(im) if kind == "m" else F.get(im)
        print("   ", kind, im, srg, desc)
if __name__ == "__main__":
    owner = sys.argv[1]
    for n in sys.argv[2:]:
        lookup(owner, n)
