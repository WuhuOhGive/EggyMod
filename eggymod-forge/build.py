"""Build the merged Forge 1.20.1 build of 蛋仔模组 2.4.7 (eggymod + suvoice + bomber) into one jar.

Usage:  python build.py [--deploy]

Output: dist/eggymod-forge-2.4.7.jar

Two compile passes:
  1. bomber sources (src-moj/, written with Mojmap member names) are compiled against Mojmap
     copies of the Minecraft/Forge jars kept in ../forge-tools/remap, then remapped to SRG by
     ForgeAutoRenamingTool using ../forge-tools/moj2srg.tsrg2.
  2. eggymod (src/) and suvoice-forge sources, written directly against SRG names, are compiled
     against the SRG Minecraft jar plus the remapped bomber classes.
Resources of all three parts live under res/ and are packed with three mixin configs listed in
the jar manifest (MixinConfigs: eggymod, bomber, bundled MMD Skin).

MMD Skin 1.0.5 (Forge, MIT) and Cloth Config 11.1.165 (Forge, LGPL-3.0) are merged straight into
this jar (third_party/), and the four player models (mgd/su00-02) are packed as
assets/eggymod/models - so one jar is enough, no separate dependencies.
"""

import glob
import hashlib
import json
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
WORKSPACE = os.path.dirname(ROOT)
FORGE_TOOLS = os.path.join(WORKSPACE, "forge-tools")
REMAP = os.path.join(FORGE_TOOLS, "remap")
BUILD = os.path.join(ROOT, "build")
DIST = os.path.join(ROOT, "dist")
JAR_NAME = "eggymod-forge-2.4.7.jar"
LEGACY_JARS = ["eggymod-forge-1.0.0.jar", "suvoice-forge-1.0.0.jar"]

THIRD_PARTY = os.path.join(ROOT, "third_party")
MMDSKIN_JAR = os.path.join(THIRD_PARTY, "mmdskin-forge-1.0.5-1.20.1-universal.jar")
CLOTH_CONFIG_JAR = os.path.join(THIRD_PARTY, "cloth-config-11.1.165-forge.jar")
# The models (mgd / su00 / su01 / su02) are shared with the Fabric build's input folder.
BUNDLED_MODELS_DIR = os.path.join(WORKSPACE, "eggymod", "bundled_models")
BUNDLED_MODELS = ("mgd", "dxhei", "dxlan", "su00", "su01", "su02", "su00moba", "su01moba", "su02moba")
BUNDLED_MODELS_RES = "assets/eggymod/models"

OLD_EGGYMOD_BACKUP = os.path.join(ROOT, "out", "removed_eggymod")
EMBEDDED_BACKUP = os.path.join(ROOT, "out", "removed_mmdskin")
CLOTH_BACKUP = os.path.join(ROOT, "out", "removed_clothconfig")

MOJ_SOURCES = sorted(glob.glob(os.path.join(ROOT, "src-moj", "**", "*.java"), recursive=True))
SRG_SOURCES = (sorted(glob.glob(os.path.join(ROOT, "src", "**", "*.java"), recursive=True))
               + sorted(glob.glob(os.path.join(WORKSPACE, "suvoice-forge", "src", "**", "*.java"), recursive=True)))
RES = os.path.join(ROOT, "res")

GAME_DIRS = [
    r"D:/HMCL/.minecraft/versions/1.20.1-Forge2-2/mods",
]

JDK_CANDIDATES = [
    os.environ.get("JAVA_HOME", ""),
    r"C:/Users/abc08/.jdks/jdk-17.0.21.1+2",
]

MC_DIR = r"D:/HMCL/.minecraft"


def jdk_tool(name):
    for home in JDK_CANDIDATES:
        if not home:
            continue
        for exe in (name + ".exe", name):
            path = os.path.join(home, "bin", exe)
            if os.path.isfile(path):
                return path
    return name


def javac():
    return jdk_tool("javac")


def java():
    return jdk_tool("java")


def base_libraries():
    """Jars the Forge instance loads, from its version json (no srg jar)."""
    meta = json.load(open(os.path.join(MC_DIR, "versions/1.20.1-Forge2-2/1.20.1-Forge2-2.json"),
                          encoding="utf-8"))
    parts = []
    for lib in meta["libraries"]:
        art = lib.get("downloads", {}).get("artifact") or {}
        path = os.path.join(MC_DIR, "libraries", art.get("path", ""))
        if art.get("path") and os.path.exists(path):
            parts.append(path)
    parts.append(os.path.join(MC_DIR, "libraries/org/spongepowered/mixin/0.8.5/mixin-0.8.5.jar"))
    parts.append(os.path.join(MC_DIR, "libraries/com/google/code/findbugs/jsr305/3.0.2/jsr305-3.0.2.jar"))
    skip = ("installertools", "jarsplitter", "ForgeAutoRenamingTool", "mergetool", "binarypatcher", "srgutils")
    parts += [p for p in glob.glob(os.path.join(MC_DIR, "libraries/net/minecraftforge/**/*.jar"), recursive=True)
              if not any(s in p for s in skip)]
    return parts


def classpath_srg(extra=()):
    """SRG Minecraft jar first, then exactly the jars the Forge instance loads."""
    mc = MC_DIR
    srg = glob.glob(os.path.join(mc, "libraries/net/minecraft/client/1.20.1-*/client-1.20.1-*-srg.jar"))
    if not srg:
        sys.exit("no SRG Minecraft jar - launch the Forge instance once so the installer unpacks it")
    parts = [srg[0]] + base_libraries() + list(extra)
    return os.pathsep.join(os.path.abspath(p) for p in parts)


def classpath_moj():
    """Mojmap copies of the Forge-patched client, universal and vanilla jars first."""
    need = ["forge-client-moj.jar", "forge-universal-moj.jar", "mc-moj.jar"]
    for name in need:
        if not os.path.exists(os.path.join(REMAP, name)):
            sys.exit("missing " + os.path.join(REMAP, name)
                     + " - run forge-tools/make_srg_map.py and remap the three jars with FART first")
    lead = [os.path.join(REMAP, n) for n in need]
    orig_forge = os.path.abspath(os.path.join(MC_DIR, "libraries/net/minecraftforge/forge/1.20.1-47.4.29"))
    rest = [p for p in base_libraries() if not os.path.abspath(p).startswith(orig_forge + os.sep)]
    parts = lead + rest
    return os.pathsep.join(os.path.abspath(p) for p in parts)


def wipe(path):
    if not os.path.isdir(path):
        return
    try:
        shutil.rmtree(path)
        return
    except Exception:
        pass
    for dirpath, _, filenames in os.walk(path, topdown=False):
        for name in filenames:
            try:
                os.remove(os.path.join(dirpath, name))
            except OSError:
                pass
        try:
            os.rmdir(dirpath)
        except OSError:
            pass


def run(cmd, quiet=False):
    print("$", " ".join(str(c) for c in cmd[:3]), "..." if len(cmd) > 3 else "")
    r = subprocess.run([str(c) for c in cmd], cwd=ROOT, capture_output=True, text=True,
                       encoding="utf-8", errors="replace")
    if r.returncode != 0:
        if r.stdout:
            print(r.stdout[-4000:])
        if r.stderr:
            print(r.stderr[-4000:])
        sys.exit("command failed: " + " ".join(str(c) for c in cmd[:2]))
    return r


def zip_dir(src_dir, jar_path, manifest=None):
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        if manifest is not None:
            z.writestr("META-INF/MANIFEST.MF", manifest)
        for dirpath, _, filenames in os.walk(src_dir):
            for name in sorted(filenames):
                path = os.path.join(dirpath, name)
                z.write(path, os.path.relpath(path, src_dir).replace("\\", "/"))


def main():
    for path in (BUILD, DIST):
        wipe(path)
    os.makedirs(BUILD, exist_ok=True)
    os.makedirs(DIST, exist_ok=True)

    # ---- stage 1: bomber (Mojmap source) -> Mojmap classes --------------------------------
    moj_classes = os.path.join(BUILD, "moj-classes")
    os.makedirs(moj_classes, exist_ok=True)
    run([javac(), "-encoding", "UTF-8", "--release", "17", "-proc:none",
         "-cp", classpath_moj(), "-d", moj_classes] + MOJ_SOURCES)
    bomber_moj_jar = os.path.join(BUILD, "bomber-moj.jar")
    zip_dir(moj_classes, bomber_moj_jar)

    # ---- stage 2: remap bomber classes Mojmap -> SRG --------------------------------------
    bomber_srg_jar = os.path.join(BUILD, "bomber-srg.jar")
    fart = os.path.join(MC_DIR, "libraries/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/"
                                 "ForgeAutoRenamingTool-0.1.22-all.jar")
    map_file = os.path.join(FORGE_TOOLS, "moj2srg.tsrg2")
    run([java(), "-jar", fart, "--input", bomber_moj_jar, "--map", map_file,
         "--output", bomber_srg_jar,
         "--lib", os.path.join(REMAP, "mc-moj.jar"),
         "--lib", os.path.join(REMAP, "forge-client-moj.jar"),
         "--lib", os.path.join(REMAP, "forge-universal-moj.jar")], quiet=True)
    print("remapped bomber classes to SRG")

    # ---- stage 3: eggymod + suvoice (SRG source) + bomber SRG classes ----------------------
    classes = os.path.join(BUILD, "classes")
    os.makedirs(classes, exist_ok=True)
    run([javac(), "-encoding", "UTF-8", "--release", "17", "-proc:none",
         "-cp", classpath_srg([bomber_srg_jar]), "-d", classes] + SRG_SOURCES)
    with zipfile.ZipFile(bomber_srg_jar) as z:
        for info in z.infolist():
            if info.filename.endswith(".class") and not info.is_dir():
                target = os.path.join(classes, info.filename)
                os.makedirs(os.path.dirname(target), exist_ok=True)
                with z.open(info) as src, open(target, "wb") as dst:
                    shutil.copyfileobj(src, dst)

    # ---- bundled MMD Skin + Cloth Config + models -----------------------------------------
    merge_mmdskin(classes)
    merge_cloth_config(classes)
    model_files, model_bytes, model_stamp = bundle_models(classes)

    # ---- resources ------------------------------------------------------------------------
    for dirpath, _, filenames in os.walk(RES):
        for name in filenames:
            src = os.path.join(dirpath, name)
            dst = os.path.join(classes, os.path.relpath(src, RES))
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy2(src, dst)

    jar = os.path.join(DIST, JAR_NAME)
    manifest = ("Manifest-Version: 1.0\r\n"
                "MixinConfigs: eggymod.mixins.json,bomber.mixins.json,mmdskin-forge.mixins.json\r\n"
                "\r\n")
    zip_dir(classes, jar, manifest=manifest)
    print("wrote", jar, round(os.path.getsize(jar) / 1048576.0, 2), "MB")
    with zipfile.ZipFile(jar) as z:
        names = z.namelist()
    print("entries: %d (MMD Skin classes %d, Cloth Config classes %d, bundled models %d files %.2f MB, stamp %s)"
          % (len(names),
             sum(1 for n in names if n.startswith("com/shiroha/") and n.endswith(".class")),
             sum(1 for n in names if n.startswith("me/") and n.endswith(".class")),
             model_files, model_bytes / 1048576.0, model_stamp))

    if "--deploy" in sys.argv:
        for mods in GAME_DIRS:
            if not os.path.isdir(mods):
                print("skip missing", mods)
                continue
            os.makedirs(OLD_EGGYMOD_BACKUP, exist_ok=True)
            for legacy in LEGACY_JARS:
                old = os.path.join(mods, legacy)
                if os.path.exists(old):
                    shutil.move(old, os.path.join(OLD_EGGYMOD_BACKUP, legacy))
                    print("removed old", old)
            for name in sorted(os.listdir(mods)):
                low = name.lower()
                src = os.path.join(mods, name)
                if not low.endswith(".jar"):
                    continue
                if (low.startswith("eggymod-forge-") or low.startswith("eggmod-forge-")) and name != JAR_NAME:
                    os.makedirs(OLD_EGGYMOD_BACKUP, exist_ok=True)
                    dest = os.path.join(OLD_EGGYMOD_BACKUP, name)
                    if os.path.exists(dest):
                        os.remove(dest)
                    shutil.move(src, dest)
                    print("removed previous eggymod-forge release ->", src)
                elif low.startswith("mmdskin"):
                    # MMD Skin is merged into this jar now; a separate copy would duplicate classes.
                    os.makedirs(EMBEDDED_BACKUP, exist_ok=True)
                    dest = os.path.join(EMBEDDED_BACKUP, name)
                    if os.path.exists(dest):
                        os.remove(dest)
                    shutil.move(src, dest)
                    print("removed standalone MmdSkin (now bundled) ->", src)
                elif low.startswith("cloth-config"):
                    # Cloth Config classes are merged too; keep a single copy only.
                    os.makedirs(CLOTH_BACKUP, exist_ok=True)
                    dest = os.path.join(CLOTH_BACKUP, name)
                    if os.path.exists(dest):
                        os.remove(dest)
                    shutil.move(src, dest)
                    print("removed standalone Cloth Config (now bundled) ->", src)
            target = os.path.join(mods, JAR_NAME)
            shutil.copy2(jar, target)
            print("deployed", target)


def merge_mmdskin(classes):
    """Merges MMD Skin 1.0.5 (Forge) classes, assets, mixins and every platform's native engine.

    The two @Mod entry classes are dropped: this jar's mods.toml only declares "eggymod", so
    EggyModForge invokes the same setup hooks reflectively (see BundledMmdSkin).
    """
    if not os.path.isfile(MMDSKIN_JAR):
        raise SystemExit("missing bundled MMD Skin jar: " + MMDSKIN_JAR)
    drop = {
        "com/shiroha/mmdskin/forge/MmdSkinForge.class",
        "com/shiroha/mmdskin/forge/MmdSkinForgeClient.class",
    }
    keep_files = {"mmdskin-forge.mixins.json", "mmdskin-forge-refmap.json"}
    merged = 0
    skipped = 0
    with zipfile.ZipFile(MMDSKIN_JAR) as src:
        for info in src.infolist():
            name = info.filename
            if info.is_dir():
                continue
            wanted = (name.startswith("com/shiroha/")
                      or name.startswith("assets/mmdskin/")
                      or name.startswith("natives/")
                      or name in keep_files)
            if (not wanted or name in drop
                    or name.startswith("com/shiroha/mmdskin/forge/MmdSkinForge$")):
                skipped += 1
                continue
            dest = os.path.join(classes, *name.split("/"))
            if os.path.exists(dest):
                raise SystemExit("bundled MMD Skin entry collides with existing file: " + name)
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            with open(dest, "wb") as out:
                out.write(src.read(name))
            merged += 1
    print("bundled MMD Skin: %d files merged, %d skipped" % (merged, skipped))


def strip_class_annotations(data):
    """Returns a class file with its class-level RuntimeVisible/InvisibleAnnotations removed."""
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise SystemExit("not a class file")

    def u2(pos):
        return (data[pos] << 8) | data[pos + 1]

    def u4(pos):
        return (data[pos] << 24) | (data[pos + 1] << 16) | (data[pos + 2] << 8) | data[pos + 3]

    pos = 8
    cp_count = u2(pos)
    pos += 2
    utf8 = {}
    i = 1
    while i < cp_count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            ln = u2(pos)
            utf8[i] = data[pos + 2:pos + 2 + ln].decode("utf-8", "replace")
            pos += 2 + ln
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise SystemExit("unexpected constant pool tag %d" % tag)
        i += 1
    pos += 6  # access_flags, this_class, super_class
    pos += 2 + 2 * u2(pos)  # interfaces

    def skip_members(pos):
        count = u2(pos)
        pos += 2
        for _ in range(count):
            pos += 6  # access_flags, name_index, descriptor_index
            ac = u2(pos)
            pos += 2
            for _ in range(ac):
                pos += 6 + u4(pos + 2)
        return pos

    pos = skip_members(pos)  # fields
    pos = skip_members(pos)  # methods
    attr_count = u2(pos)
    attr_start = pos
    pos += 2
    kept = []
    for _ in range(attr_count):
        name_idx = u2(pos)
        ln = u4(pos + 2)
        body = data[pos + 6:pos + 6 + ln]
        pos += 6 + ln
        if utf8.get(name_idx) in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
            continue
        kept.append((name_idx, body))
    out = bytearray(data[:attr_start])
    out += (len(kept)).to_bytes(2, "big")
    for name_idx, body in kept:
        out += name_idx.to_bytes(2, "big")
        out += len(body).to_bytes(4, "big")
        out += body
    return bytes(out)


def merge_cloth_config(classes):
    """Merges Cloth Config 11.1.165 (Forge) classes, assets, licence and access transformer.

    Its mods.toml is not packed (no second mod id) and ClothConfigForge's class-level
    @Mod("cloth_config") annotation is stripped: Forge's annotation scanner would otherwise
    register a BROKEN cloth_config mod (classes found without mods.toml metadata) and abort
    mod loading. The access transformer stays at its standard location so Forge applies it
    for the merged classes as before.
    """
    if not os.path.isfile(CLOTH_CONFIG_JAR):
        raise SystemExit("missing bundled Cloth Config jar: " + CLOTH_CONFIG_JAR)
    exact = {"LICENSE.md", "META-INF/accesstransformer.cfg"}
    merged = 0
    skipped = 0
    with zipfile.ZipFile(CLOTH_CONFIG_JAR) as src:
        for info in src.infolist():
            name = info.filename
            if info.is_dir():
                continue
            wanted = (name.startswith("me/")
                      or name.startswith("architectury_inject_")
                      or name.startswith("assets/cloth-config2/")
                      or name in exact)
            if not wanted:
                skipped += 1
                continue
            dest = os.path.join(classes, *name.split("/"))
            if os.path.exists(dest):
                raise SystemExit("bundled Cloth Config entry collides with existing file: " + name)
            blob = src.read(name)
            if name == "me/shedaniel/clothconfig/ClothConfigForge.class":
                blob = strip_class_annotations(blob)
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            with open(dest, "wb") as out:
                out.write(blob)
            merged += 1
    print("bundled Cloth Config: %d files merged, %d skipped" % (merged, skipped))


def bundle_models(classes):
    """Packs ../eggymod/bundled_models/<name>/ into assets/eggymod/models/ + index.txt.

    The stamp is a content hash over every packed path and file; BundledModels only re-extracts
    a model folder when the stamp differs (same format as the Fabric build).
    """
    dest_root = os.path.join(classes, *BUNDLED_MODELS_RES.split("/"))
    if os.path.isdir(dest_root):
        shutil.rmtree(dest_root)
    os.makedirs(dest_root)
    entries = []
    digest = hashlib.sha1()
    total = 0
    for model in BUNDLED_MODELS:
        src = os.path.join(BUNDLED_MODELS_DIR, model)
        if not os.path.isdir(src):
            raise SystemExit("missing bundled model folder: " + src)
        files = []
        for base, _dirs, names in os.walk(src):
            for name in names:
                full = os.path.join(base, name)
                rel = os.path.relpath(full, src).replace("\\", "/")
                if rel in (".eggymod_bundled", ".eggmod_bundled"):
                    continue
                files.append((rel, full))
        files.sort()
        if not files:
            raise SystemExit("bundled model folder is empty: " + src)
        if not any(rel.lower().endswith((".pmx", ".pmd")) for rel, _full in files):
            raise SystemExit("bundled model folder has no model file: " + src)
        for rel, full in files:
            dest = os.path.join(dest_root, model, *rel.split("/"))
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            shutil.copy2(full, dest)
            entries.append(model + "/" + rel)
            with open(full, "rb") as fh:
                data = fh.read()
            digest.update(("%s/%s\n" % (model, rel)).encode("utf-8"))
            digest.update(hashlib.sha1(data).digest())
            total += len(data)
    stamp = digest.hexdigest()[:16]
    with open(os.path.join(dest_root, "index.txt"), "w", encoding="utf-8", newline="\n") as fh:
        fh.write("#eggymod-bundled-models 1 %s\n" % stamp)
        for entry in entries:
            fh.write(entry + "\n")
    print("bundled models: %d files, %.2f MB, stamp %s" % (len(entries), total / 1048576.0, stamp))
    return len(entries), total, stamp


if __name__ == "__main__":
    main()
