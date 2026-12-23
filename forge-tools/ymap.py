"""Yarn named -> intermediary -> SRG lookup. python ymap.py c|m|f name..."""
import sys, json, glob, os
TINY = glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/1.20.1/net.fabricmc.yarn*/mappings.tiny"))[0]
MAP = json.load(open(os.path.join(os.path.dirname(__file__), "map.json")))
C, M, F = MAP["classes"], MAP["methods"], MAP["fields"]
cls = {}; meth = {}; fld = {}
cur_im = None
for line in open(TINY, encoding="utf-8"):
    parts = line.rstrip("\n").split("\t")
    if parts[0] == "c":
        _, obf, im, named = parts[:4]
        cur_im = im; cls[named] = im
    elif parts[0] == "" and parts[1] == "m":
        _, _, desc, obf, im, named = parts[:6]
        meth.setdefault(named, []).append((cur_im, im, desc))
    elif parts[0] == "" and parts[1] == "f":
        _, _, desc, obf, im, named = parts[:6]
        fld.setdefault(named, []).append((cur_im, im, desc))
def lookup(name, kind):
    if kind == "c":
        im = cls.get(name)
        print(name, "im=", im, "srg=", C.get(im))
    elif kind == "m":
        for (im_cls, im, desc) in meth.get(name, []):
            print(name, "in", im_cls, "im=", im, "srg=", M.get(im), "desc=", desc)
    else:
        for (im_cls, im, desc) in fld.get(name, []):
            print(name, "in", im_cls, "im=", im, "srg=", F.get(im), "desc=", desc)
if __name__ == "__main__":
    kind = sys.argv[1]
    for n in sys.argv[2:]:
        lookup(n, kind)
