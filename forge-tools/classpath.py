"""Classpath for compiling a 1.20.1 Forge mod against the real runtime jars."""
import glob, json, os

MC = "D:/HMCL/.minecraft"
VER = os.path.join(MC, "versions/1.20.1-Forge2-2/1.20.1-Forge2-2.json")
SRG = glob.glob(os.path.join(MC, "libraries/net/minecraft/client/1.20.1-*/client-1.20.1-*-srg.jar"))[0]


def jars():
    meta = json.load(open(VER, encoding="utf-8"))
    out = []
    for lib in meta["libraries"]:
        art = lib.get("downloads", {}).get("artifact") or {}
        p = os.path.join(MC, "libraries", art.get("path", ""))
        if art.get("path") and os.path.exists(p):
            out.append(os.path.abspath(p))
    out += [os.path.abspath(p) for p in glob.glob(os.path.join(MC, "libraries/net/minecraftforge/**/*.jar"), recursive=True)
            if "installertools" not in p and "jarsplitter" not in p and "ForgeAutoRenaming" not in p
            and "mergetool" not in p and "binarypatcher" not in p and "srgutils" not in p]
    out.insert(0, os.path.abspath(SRG))     # SRG first: it is the compile target
    return out


if __name__ == "__main__":
    cp = os.pathsep.join(jars())
    print("jars", len(jars()), "chars", len(cp))
    open("D:/WorkSpace/MCmods/forge-tools/cp.txt", "w", encoding="utf-8").write(cp)
    print(SRG)
    print([p for p in jars() if "forge-1.20.1" in p])
