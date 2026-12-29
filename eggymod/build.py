"""Build 蛋仔模组 (EggyMod) - the all-in-one mod - into a single drop-in jar.

Merges three formerly separate pieces into one mod:
  * eggymod   (this project's own source: audio, rolling combat, MmdSkin animation/tacz layers)
  * suvoice  (com.su.suvoice sources copied into src/, wavs packed under assets/suvoice/sounds)
  * bomber   (Loom-built named/remapped jar from ../bomber/build/libs, classes+assets merged in)

Usage:  python build.py [--deploy]

Output: dist/eggymod-2.3.8.jar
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
BUILD = os.path.join(ROOT, "build")
STUB_OUT = os.path.join(BUILD, "stub")
CLASS_OUT = os.path.join(BUILD, "classes")
DIST = os.path.join(ROOT, "dist")
JAR_NAME = "eggymod-2.3.8.jar"
# Older standalone jars that must not stay in mods/ next to the merged mod.
LEGACY_JARS = ["rollsound-1.0.0.jar", "suvoice-1.0.0.jar", "bomber-1.0.0.jar", "eggymod-1.0.0.jar"]

SOURCES = sorted(glob.glob(os.path.join(ROOT, "stub", "**", "*.java"), recursive=True))
MOD_SOURCES = sorted(glob.glob(os.path.join(ROOT, "src", "com", "su", "eggymod", "**", "*.java"), recursive=True))
SU_VOICE_SOURCES = sorted(glob.glob(os.path.join(ROOT, "src", "com", "su", "suvoice", "**", "*.java"), recursive=True))

# The suvoice takes, copied to assets/suvoice/sounds/ (same table as suvoice/build.py).
SU_VOICE_AUDIO = {
    # 苏跳跃 - jump trigger
    "normal0.wav": r"D:/abc08/Videos/苏跳跃/苏跳跃1a.WAV",
    "normal1.wav": r"D:/abc08/Videos/苏跳跃/苏跳跃2a.WAV",
    "normal2.wav": r"D:/abc08/Videos/苏跳跃/苏跳跃3a.WAV",
    "rare0.wav": r"D:/abc08/Videos/苏跳跃/苏跳跃1.WAV",
    "rare1.wav": r"D:/abc08/Videos/苏跳跃/苏跳跃2.WAV",
    # 苏滚动 - sprint (roll) start
    "roll_normal0.wav": r"D:/abc08/Videos/苏滚动/苏滚动1a.WAV",
    "roll_normal1.wav": r"D:/abc08/Videos/苏滚动/苏滚动2a.WAV",
    "roll_rare0.wav": r"D:/abc08/Videos/苏滚动/苏滚动1.WAV",
    # 苏受伤 - health drop
    "hurt0.wav": r"D:/abc08/Videos/苏受伤/苏受伤1.WAV",
    "hurt1.wav": r"D:/abc08/Videos/苏受伤/苏受伤2.WAV",
    "hurt2.wav": r"D:/abc08/Videos/苏受伤/苏受伤3.WAV",
    # 苏撞击 - rolling into a living thing
    "hit0.wav": r"D:/abc08/Videos/苏撞击/苏撞击1.WAV",
    "hit1.wav": r"D:/abc08/Videos/苏撞击/苏撞击2.WAV",
    "hit2.wav": r"D:/abc08/Videos/苏撞击/苏撞击3.WAV",
}

# 魔鬼蛋 (Devil Egg) voices, copied to assets/eggymod/devil/ (dir name = model folder name).
DEVIL_AUDIO_DIR = r"D:/abc08/Videos/待办/魔鬼蛋/魔鬼蛋声音"
DEVIL_AUDIO = {
    "jump%d.wav" % i: DEVIL_AUDIO_DIR + r"/魔鬼蛋跳跃/魔鬼蛋跳跃%d.wav" % (i + 1) for i in range(4)
}
DEVIL_AUDIO.update({
    "hurt%d.wav" % i: DEVIL_AUDIO_DIR + r"/魔鬼蛋受伤/魔鬼蛋受伤%d.wav" % (i + 1) for i in range(6)
})
DEVIL_AUDIO.update({
    "attack%d.wav" % i: DEVIL_AUDIO_DIR + r"/魔鬼蛋右勾拳/语音/魔鬼蛋攻击%d.wav" % (i + 1) for i in range(5)
})
DEVIL_AUDIO.update({
    "attack_fx.wav": DEVIL_AUDIO_DIR + r"/魔鬼蛋右勾拳/音效/攻击.wav",
    "hit_fx.wav": DEVIL_AUDIO_DIR + r"/魔鬼蛋右勾拳/音效/击中.wav",
    "dash.wav": DEVIL_AUDIO_DIR + r"/魔鬼蛋技能1/三头肌冲锋.wav",
    "throw.wav": DEVIL_AUDIO_DIR + r"/魔鬼蛋技能2/过肩摔.wav",
    "cannon.wav": DEVIL_AUDIO_DIR + r"/魔鬼蛋技能3/炮拳.wav",
})

# 蛋小黑 (Dxhei) voices, copied to assets/eggymod/dxhei/ (dir name = model folder name).
DXHEI_AUDIO_DIR = r"D:/abc08/Videos/待办/蛋小黑/蛋小黑声音"
DXHEI_AUDIO = {
    "jump%d.wav" % i: DXHEI_AUDIO_DIR + r"/蛋小黑跳跃/语音(66%%概率)/跳跃%d.wav" % (i + 1)
    for i in range(3)
}
DXHEI_AUDIO.update({
    "hurt%d.wav" % i: DXHEI_AUDIO_DIR + r"/蛋小黑受伤/语音/受伤%d.wav" % (i + 1)
    for i in range(9)
})
DXHEI_AUDIO.update({
    "attack%d.wav" % i: DXHEI_AUDIO_DIR + r"/蛋小黑咸鱼棒/语音(36%%概率)/攻击%d.wav" % (i + 1)
    for i in range(2)
})
DXHEI_AUDIO.update({
    "hit%d.wav" % i: DXHEI_AUDIO_DIR + r"/蛋小黑咸鱼棒/音效/击中%d.wav" % (i + 1)
    for i in range(3)
})
DXHEI_AUDIO.update({
    "swing%d.wav" % i: DXHEI_AUDIO_DIR + r"/蛋小黑咸鱼棒/音效/挥动%d.wav" % (i + 1)
    for i in range(3)
})
DXHEI_AUDIO.update({
    "skill1_voice0.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能1/语音(50%概率)/吃我一击！.wav",
    "skill1_throw.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能1/音效/投掷咸鱼.wav",
    "skill2_voice0.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能2/语音(50%概率)/03_13cc720a_蛋小黑语音.wav",
    "skill2_voice1.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能2/语音(50%概率)/05_15d8b779_蛋小黑语音.wav",
    "skill2_voice2.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能2/语音(50%概率)/08_1bc3b613_蛋小黑语音.wav",
    "skill2_voice3.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能2/语音(50%概率)/10_1cc4aae1_蛋小黑语音.wav",
    "skill2_enhance.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能2/音效/加强咸鱼棒.wav",
    "skill2_invis.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能2/音效/隐身.wav",
    "skill3_throw.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能3/音效/扔出.wav",
    "skill3_hit.wav": DXHEI_AUDIO_DIR + r"/蛋小黑技能3/音效/命中.wav",
})

# 蛋小蓝 (Dxlan) voices, copied to assets/eggymod/dxlan/ (dir name = model folder name).
DXLAN_AUDIO_DIR = r"D:/abc08/Videos/待办/蛋小蓝/蛋小蓝声音"
DXLAN_AUDIO = {}
for _i, _fn in enumerate((
        "02_07f52d48_蛋小蓝蛋仔城语音.wav", "08_0cb29e85_蛋小蓝蛋仔城语音.wav",
        "13_10b2e3ad_蛋小蓝蛋仔城语音.wav", "14_15ce52a2_蛋仔城_蛋小蓝.wav",
        "21_1af2048e_蛋小蓝蛋仔城语音.wav", "22_1b2f0579_蛋小蓝蛋仔城语音.wav",
        "28_2245ff6d_蛋仔城_蛋小蓝.wav", "31_2d7204bb_蛋仔城_蛋小蓝.wav",
        "32_2efa808c_蛋仔城_蛋小蓝.wav", "34_2f9f6053_蛋小蓝蛋仔城语音.wav")):
    DXLAN_AUDIO["jump%d.wav" % _i] = DXLAN_AUDIO_DIR + r"/跳跃/语音/" + _fn
for _i, _fn in enumerate((
        "01_01d21015_蛋小蓝蛋仔城语音.wav", "07_0c37f2b0_蛋小蓝蛋仔城语音.wav",
        "09_0d8f1d89_蛋小蓝蛋仔城语音.wav", "12_0ff43c76_蛋小蓝蛋仔城语音.wav",
        "33_2f80790d_蛋小蓝蛋仔城语音.wav", "35_307f8bfa_蛋小蓝蛋仔城语音.wav",
        "36_32fec4bb_蛋小蓝蛋仔城语音.wav")):
    DXLAN_AUDIO["hurt%d.wav" % _i] = DXLAN_AUDIO_DIR + r"/受伤/语音/" + _fn
for _i, _fn in enumerate((
        "05_0b0ac679_蛋小蓝蛋仔城语音.wav", "06_0b1cc4e6_蛋小蓝蛋仔城语音.wav")):
    DXLAN_AUDIO["kill%d.wav" % _i] = DXLAN_AUDIO_DIR + r"/杀死敌对生物/语音(50%概率)/" + _fn
DXLAN_AUDIO.update({
    "hit0.wav": DXLAN_AUDIO_DIR + r"/伤害生物/音效/击中.wav",
    "attack0.wav": DXLAN_AUDIO_DIR + r"/普攻/音效/数码方块发射.wav",
    "skill1_appear.wav": DXLAN_AUDIO_DIR + r"/技能1/音效/引力炸弹出现.wav",
    "skill1_explode.wav": DXLAN_AUDIO_DIR + r"/技能1/音效/引力炸弹爆炸.wav",
    "skill2_fire.wav": DXLAN_AUDIO_DIR + r"/技能2/音效/高能激光发射.wav",
    "skill3_throw.wav": DXLAN_AUDIO_DIR + r"/技能3/音效/头脑风暴发射.wav",
    "skill3_expand.wav": DXLAN_AUDIO_DIR + r"/技能3/音效/头脑风暴展开.wav",
})

# MMD Skin 1.0.5 (MIT) is bundled into this jar so the mod works without the separate MmdSkin
# mod. Everything owned by MmdSkin is copied as-is (already intermediary-remapped, mixins use
# their own refmap), including its Cloth Config settings screens (ModConfigScreen and the mob
# replacement pickers - Cloth Config itself is nested below); the nested architectury jar is
# unused at runtime; every platform's native engine (Windows / Linux / macOS / Android, so
# mobile launchers such as FCL work too) is kept.
MMDSKIN_JAR = os.path.join(ROOT, "third_party", "mmdskin-fabric-1.0.5-1.20.1-universal.jar")
MMDSKIN_KEEP = (
    "com/shiroha/",
    "assets/mmdskin/",
    "natives/",
    "architectury_inject_",
)
MMDSKIN_FILES = (
    "mmdskin-fabric.mixins.json",
    "mmdskin-maid.mixins.json",
    "mmdskin-fabric-refmap.json",
)

# Cloth Config v11 (LGPL-3.0) is nested inside this jar the standard Fabric way (jar-in-jar:
# META-INF/jars/ + "jars" in fabric.mod.json), not class-merged: Fabric Loader loads it as its
# own mod (id cloth-config, provides cloth-config2) with its own access widener and nested
# basic-math jar intact. Other mods that depend on cloth-config are satisfied by it too.
# Upstream jar kept untouched in third_party/; its LICENSE.md travels inside the nested jar.
CLOTH_CONFIG_JAR = os.path.join(ROOT, "third_party", "cloth-config-11.1.136-fabric.jar")
CLOTH_BACKUP = os.path.join(ROOT, "out", "removed_clothconfig")
# Previous eggymod release jars (e.g. eggymod-2.0.0.jar) left in mods/ after a version bump:
# two eggymod jars in the same mods folder would both load mod id "eggymod".
OLD_EGGYMOD_BACKUP = os.path.join(ROOT, "out", "removed_eggymod")

# Models shipped inside the jar: build.py packs bundled_models/<name>/ into
# assets/eggymod/models/<name>/ plus an index.txt (with a content stamp), and BundledModels.java
# unpacks them to <game>/3d-skin/EntityPlayer/<name> at client init before MMD Skin starts.
# Source of truth are the deployed folders in the game instance (see sync_bundled_models.py).
BUNDLED_MODELS_DIR = os.path.join(ROOT, "bundled_models")
BUNDLED_MODELS = ("mgd", "dxhei", "dxlan", "su00", "su01", "su02", "su00moba", "su01moba", "su02moba")
BUNDLED_MODELS_RES = "assets/eggymod/models"

# Bomber is still compiled by Loom (named mappings); its production jar is already remapped to
# intermediary, so its classes/resources can be merged straight into this mod's jar.
BOMBER_DIR = os.path.join(os.path.dirname(ROOT), "bomber")
BOMBER_JAR = os.path.join(BOMBER_DIR, "build", "libs", "bomber-1.0.0.jar")
# Compile-time only: Fabric Loader provides the mixin runtime and annotations at launch.
# Pin 0.17.3: in sponge-mixin 0.17.4+ @Redirect.at() became At[] and javac then writes
# `at=[@At(...)]` (an ArrayList in ASM). Fabric Loader 0.19.3 ships MixinExtras 0.5.4 whose
# FactoryRedirectWrapperMixinTransformer casts Redirect.at directly to AnnotationNode, so those
# jars crash with ClassCastException while transforming InGameHud. Compiling against 0.17.3
# writes the single `at=@At(...)` form that every Mixin / MixinExtras version accepts.
MIXIN_JAR = (r"D:/HMCL/.minecraft/libraries/net/fabricmc/sponge-mixin/"
             r"0.17.3+mixin.0.8.7/sponge-mixin-0.17.3+mixin.0.8.7.jar")

START_WAV = r"D:/abc08/Videos/滚动开始.WAV"
LOOP_WAV = r"D:/abc08/Videos/滚动中.WAV"
JUMP_WAV = r"D:/abc08/Videos/跳跃.WAV"
HURT_WAVS = [
    r"D:/abc08/Videos/受伤00.WAV",
    r"D:/abc08/Videos/受伤01.WAV",
]

# 选卡界面音效, copied to assets/eggymod/cardsfx/.
CARD_AUDIO_DIR = r"D:/abc08/Videos/待办/moba_card_audio_export"
CARD_AUDIO = {
    "pop.wav": CARD_AUDIO_DIR + r"/01_技能卡弹出_253b9107_技能卡弹出.wav",
    "select.wav": CARD_AUDIO_DIR + r"/02_点击选卡_3d5f692e__点击_技能卡.wav",
}

RES = os.path.join(ROOT, "res")
LEGACY_BACKUP = os.path.join(ROOT, "out", "removed_rollsound")
# Standalone MmdSkin jars that were installed before it got bundled; a leftover copy would
# duplicate every class and mixin ("breaks" in fabric.mod.json refuses to start with it too).
EMBEDDED_BACKUP = os.path.join(ROOT, "out", "removed_mmdskin")

GAME_DIRS = [
    r"D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/mods",
    # 1.20.1-Fabric-test 没有装 mmdskin，而本模组现在硬依赖它，部署过去会直接启动失败。
]


def run(cmd):
    print("$", " ".join(cmd))
    subprocess.run(cmd, check=True, cwd=ROOT)


def main():
    for path in (BUILD, DIST):
        if os.path.isdir(path):
            shutil.rmtree(path)
    os.makedirs(STUB_OUT)
    os.makedirs(CLASS_OUT)
    os.makedirs(DIST)

    run(["javac", "--release", "17", "-encoding", "UTF-8", "-d", STUB_OUT] + SOURCES)
    run([
        "javac", "--release", "17", "-encoding", "UTF-8",
        "-cp", os.pathsep.join([STUB_OUT, MIXIN_JAR]), "-d", CLASS_OUT,
    ] + MOD_SOURCES + SU_VOICE_SOURCES)

    for name in os.listdir(RES):
        src = os.path.join(RES, name)
        dst = os.path.join(CLASS_OUT, name)
        if os.path.isdir(src):
            shutil.copytree(src, dst)
        else:
            shutil.copy2(src, dst)

    audio_dir = os.path.join(CLASS_OUT, "assets", "eggymod")
    os.makedirs(audio_dir, exist_ok=True)
    shutil.copy2(START_WAV, os.path.join(audio_dir, "roll_start.wav"))
    shutil.copy2(LOOP_WAV, os.path.join(audio_dir, "roll_loop.wav"))
    shutil.copy2(JUMP_WAV, os.path.join(audio_dir, "jump.wav"))
    for index, source in enumerate(HURT_WAVS):
        shutil.copy2(source, os.path.join(audio_dir, "hurt%d.wav" % index))

    su_audio_dir = os.path.join(CLASS_OUT, "assets", "suvoice", "sounds")
    os.makedirs(su_audio_dir, exist_ok=True)
    for name, source in SU_VOICE_AUDIO.items():
        if not os.path.isfile(source):
            raise SystemExit("missing audio source: " + source)
        shutil.copy2(source, os.path.join(su_audio_dir, name))

    devil_audio_dir = os.path.join(CLASS_OUT, "assets", "eggymod", "devil")
    os.makedirs(devil_audio_dir, exist_ok=True)
    for name, source in DEVIL_AUDIO.items():
        if not os.path.isfile(source):
            raise SystemExit("missing devil audio source: " + source)
        shutil.copy2(source, os.path.join(devil_audio_dir, name))

    dxhei_audio_dir = os.path.join(CLASS_OUT, "assets", "eggymod", "dxhei")
    os.makedirs(dxhei_audio_dir, exist_ok=True)
    for name, source in DXHEI_AUDIO.items():
        if not os.path.isfile(source):
            raise SystemExit("missing dxhei audio source: " + source)
        shutil.copy2(source, os.path.join(dxhei_audio_dir, name))

    dxlan_audio_dir = os.path.join(CLASS_OUT, "assets", "eggymod", "dxlan")
    os.makedirs(dxlan_audio_dir, exist_ok=True)
    for name, source in DXLAN_AUDIO.items():
        if not os.path.isfile(source):
            raise SystemExit("missing dxlan audio source: " + source)
        shutil.copy2(source, os.path.join(dxlan_audio_dir, name))

    card_audio_dir = os.path.join(CLASS_OUT, "assets", "eggymod", "cardsfx")
    os.makedirs(card_audio_dir, exist_ok=True)
    for name, source in CARD_AUDIO.items():
        if not os.path.isfile(source):
            raise SystemExit("missing card audio source: " + source)
        shutil.copy2(source, os.path.join(card_audio_dir, name))

    if not os.path.isfile(BOMBER_JAR):
        print("bomber jar missing, running bomber/build.bat ...")
        subprocess.run(["cmd", "/c", "build.bat"], check=True, cwd=BOMBER_DIR)
    if not os.path.isfile(BOMBER_JAR):
        raise SystemExit("missing bomber jar: " + BOMBER_JAR)
    with zipfile.ZipFile(BOMBER_JAR) as bomber:
        for name in bomber.namelist():
            if name.endswith("/") or name == "fabric.mod.json" or name.startswith("META-INF/"):
                continue
            dest = os.path.join(CLASS_OUT, name)
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            with open(dest, "wb") as out:
                out.write(bomber.read(name))
    print("merged bomber classes + resources from", BOMBER_JAR)

    merge_mmdskin()
    bundle_cloth_config()
    model_files, model_bytes, model_stamp = bundle_models()

    jar_path = os.path.join(DIST, JAR_NAME)
    with zipfile.ZipFile(jar_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as jar:
        jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n")
        for root, _dirs, files in os.walk(CLASS_OUT):
            for name in sorted(files):
                full = os.path.join(root, name)
                rel = os.path.relpath(full, CLASS_OUT).replace("\\", "/")
                jar.write(full, rel)

    size = os.path.getsize(jar_path) / 1048576.0
    print("\nwrote %s (%.2f MB)" % (jar_path, size))

    with zipfile.ZipFile(jar_path) as jar:
        names = jar.namelist()
    print("entries: %d" % len(names))
    for entry in names:
        if (entry.startswith("com/shiroha/") or entry.startswith("natives/")
                or entry.startswith("architectury_inject_")
                or entry.startswith(BUNDLED_MODELS_RES + "/")):
            continue
        if not entry.startswith("assets/") or entry.endswith(".json") or entry.endswith(".png"):
            print("   ", entry)
    print("   + bundled MMD Skin: %d classes, %d assets, native=%s"
          % (sum(1 for e in names if e.startswith("com/shiroha/") and e.endswith(".class")),
             sum(1 for e in names if e.startswith("assets/mmdskin/")),
             [e for e in names if e.startswith("natives/")]))
    print("   + bundled models: %d files, %.2f MB, stamp %s (%s)"
          % (model_files, model_bytes / 1048576.0, model_stamp, ", ".join(BUNDLED_MODELS)))
    for entry in names:
        if entry.endswith(".wav"):
            print("   ", entry, "%.0f KB" % (zipfile.ZipFile(jar_path).getinfo(entry).file_size / 1024))

    if "--deploy" in sys.argv:
        os.makedirs(LEGACY_BACKUP, exist_ok=True)
        for mods in GAME_DIRS:
            if not os.path.isdir(mods):
                continue
            # The mod was called rollsound before; keeping both jars would load it twice.
            for legacy in LEGACY_JARS:
                old = os.path.join(mods, legacy)
                if os.path.isfile(old):
                    shutil.move(old, os.path.join(LEGACY_BACKUP, legacy))
                    print("removed legacy ->", old)
            for name in sorted(os.listdir(mods)):
                low = name.lower()
                if low.endswith(".jar") and low.startswith("mmdskin"):
                    os.makedirs(EMBEDDED_BACKUP, exist_ok=True)
                    dest = os.path.join(EMBEDDED_BACKUP, name)
                    if os.path.exists(dest):
                        os.remove(dest)
                    shutil.move(os.path.join(mods, name), dest)
                    print("removed standalone MmdSkin (now bundled) ->", os.path.join(mods, name))
            # Cloth Config is nested inside this jar now; a separate copy is redundant and two
            # jars providing mod id cloth-config would compete during dependency resolution.
            for name in sorted(os.listdir(mods)):
                low = name.lower()
                if low.endswith(".jar") and low.startswith("cloth-config"):
                    os.makedirs(CLOTH_BACKUP, exist_ok=True)
                    dest = os.path.join(CLOTH_BACKUP, name)
                    if os.path.exists(dest):
                        os.remove(dest)
                    shutil.move(os.path.join(mods, name), dest)
                    print("removed standalone Cloth Config (now nested) ->", os.path.join(mods, name))
            # Older releases of this very mod: move the previous jar out of mods/ so only the
            # freshly deployed one is loaded.
            for name in sorted(os.listdir(mods)):
                low = name.lower()
                if low.endswith(".jar") and low.startswith(("eggymod-", "eggmod-")) and name != JAR_NAME:
                    os.makedirs(OLD_EGGYMOD_BACKUP, exist_ok=True)
                    dest = os.path.join(OLD_EGGYMOD_BACKUP, name)
                    if os.path.exists(dest):
                        os.remove(dest)
                    shutil.move(os.path.join(mods, name), dest)
                    print("removed previous eggymod release ->", os.path.join(mods, name))
            target = os.path.join(mods, JAR_NAME)
            shutil.copy2(jar_path, target)
            print("deployed ->", target)


def bundle_models():
    """Packs bundled_models/<name>/ into assets/eggymod/models/ and writes index.txt + stamp.

    The stamp is a content hash over every packed path and file, so the game only re-extracts a
    model folder when the bundled model actually changed. Returns (file count, bytes, stamp).
    """
    dest_root = os.path.join(CLASS_OUT, *BUNDLED_MODELS_RES.split("/"))
    # Only clean the bundled model folders themselves so unrelated model JSONs (e.g. models/item/)
    # copied from res/ are preserved.
    os.makedirs(dest_root, exist_ok=True)
    for model in BUNDLED_MODELS:
        sub = os.path.join(dest_root, model)
        if os.path.isdir(sub):
            shutil.rmtree(sub)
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
    print("bundled models: %d files, %.2f MB, stamp %s"
          % (len(entries), total / 1048576.0, stamp))
    return len(entries), total, stamp


def bundle_cloth_config():
    """Nests the Cloth Config mod jar at META-INF/jars/ (Fabric jar-in-jar)."""
    if not os.path.isfile(CLOTH_CONFIG_JAR):
        raise SystemExit("missing Cloth Config jar: " + CLOTH_CONFIG_JAR)
    with zipfile.ZipFile(CLOTH_CONFIG_JAR) as src:
        meta = json.loads(src.read("fabric.mod.json").decode("utf-8"))
    if meta.get("id") != "cloth-config":
        raise SystemExit("unexpected mod id in %s: %r" % (CLOTH_CONFIG_JAR, meta.get("id")))
    nested = "META-INF/jars/" + os.path.basename(CLOTH_CONFIG_JAR)
    dest = os.path.join(CLASS_OUT, *nested.split("/"))
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    shutil.copy2(CLOTH_CONFIG_JAR, dest)
    print("bundled Cloth Config: %s %s -> %s"
          % (meta.get("id"), meta.get("version"), nested))
    return nested


def merge_mmdskin():
    """Copies the bundled MMD Skin payload and the files its mixin configs point at."""
    if not os.path.isfile(MMDSKIN_JAR):
        raise SystemExit("missing bundled MMD Skin jar: " + MMDSKIN_JAR)
    merged = 0
    with zipfile.ZipFile(MMDSKIN_JAR) as src:
        for info in src.infolist():
            name = info.filename
            if info.is_dir():
                continue
            if not (name.startswith(MMDSKIN_KEEP) or name in MMDSKIN_FILES):
                continue
            dest = os.path.join(CLASS_OUT, *name.split("/"))
            if os.path.exists(dest):
                raise SystemExit("bundled MMD Skin entry collides with existing file: " + name)
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            with open(dest, "wb") as out:
                out.write(src.read(name))
            merged += 1
    print("bundled MMD Skin: %d files merged" % merged)


if __name__ == "__main__":
    main()
