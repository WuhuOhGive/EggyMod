"""蛋仔模组版本号工具（Fabric 为准，Forge 跟随）。

规则：
  * 每次内容更改默认加 0.0.1；个位满十进一（例如 2.1.9 -> 2.2.0）。
  * x.0.0 大版本只能由用户决定（自动进位遇到 minor 满十会停下，要求显式 --set）。
  * Fabric 的版本号写在 eggmod/res/fabric.mod.json，是唯一权威；Forge 必须与之一致。
  * 同时更新两版的 JAR_NAME、mods.toml/fabric.mod.json、README 中的版本号。

用法：
  python bump_version.py --check            # 只校验 Fabric/Forge 版本一致性
  python bump_version.py                    # 按规则自动 +0.0.1（并同步两版）
  python bump_version.py --dry-run          # 预览自动 +0.0.1 会改成什么
  python bump_version.py --set 3.0.0        # 用户指定的大版本（或任意目标版本）
"""

import io
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.abspath(__file__))
FABRIC_JSON = os.path.join(ROOT, "eggmod", "res", "fabric.mod.json")
FABRIC_BUILD = os.path.join(ROOT, "eggmod", "build.py")
FABRIC_README = os.path.join(ROOT, "eggmod", "README.md")
FORGE_TOML = os.path.join(ROOT, "eggmod-forge", "res", "META-INF", "mods.toml")
FORGE_BUILD = os.path.join(ROOT, "eggmod-forge", "build.py")
FORGE_README = os.path.join(ROOT, "eggmod-forge", "README.md")

VERSION_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def read(path):
    return io.open(path, encoding="utf-8").read()


def write(path, text):
    io.open(path, "w", encoding="utf-8", newline="\n").write(text)


def fabric_version():
    data = json.loads(read(FABRIC_JSON))
    return data["version"]


def forge_version():
    m = re.search(r'(?m)^version\s*=\s*"([^"]+)"', read(FORGE_TOML))
    if not m:
        raise SystemExit("无法在 mods.toml 中找到 version")
    return m.group(1)


def next_patch(version):
    """2.1.0 -> 2.1.1；2.1.9 -> 2.2.0；2.9.9 -> 需用户决定大版本。"""
    m = VERSION_RE.match(version)
    if not m:
        raise SystemExit("无法解析版本号: " + version)
    major, minor, patch = (int(x) for x in m.groups())
    patch += 1
    if patch >= 10:
        patch = 0
        minor += 1
    if minor >= 10:
        raise SystemExit(
            "下一版本将进入 %d.0.0 大版本；按约定 x.0.0 由用户决定，"
            "请用 --set 指定目标版本。" % (major + 1))
    return "%d.%d.%d" % (major, minor, patch)


def check():
    errors = []
    fv = fabric_version()
    fgv = forge_version()
    if fv != fgv:
        errors.append("Fabric 版本 %s 与 Forge 版本 %s 不一致（以 Fabric 为准）" % (fv, fgv))

    # build.py 的 JAR_NAME
    for label, path, prefix in (
        ("Fabric build.py", FABRIC_BUILD, "eggmod-"),
        ("Forge build.py", FORGE_BUILD, "eggmod-forge-"),
    ):
        m = re.search(r'JAR_NAME\s*=\s*"([^"]+)"', read(path))
        expected = prefix + fv + ".jar"
        if not m or m.group(1) != expected:
            errors.append("%s JAR_NAME 应为 %s，实际 %s"
                          % (label, expected, m.group(1) if m else "<缺失>"))

    # README 中引用的 jar 名与标题
    fab_readme = read(FABRIC_README)
    if ("eggmod-%s.jar" % fv) not in fab_readme:
        errors.append("eggmod/README.md 未引用 eggmod-%s.jar" % fv)
    forge_readme = read(FORGE_README)
    if ("eggmod-forge-%s.jar" % fv) not in forge_readme:
        errors.append("eggmod-forge/README.md 未引用 eggmod-forge-%s.jar" % fv)
    if ("Egg Mod %s" % fv) not in forge_readme:
        errors.append("eggmod-forge/README.md 标题未写 Egg Mod %s" % fv)

    # mods.toml 描述里的 2.1.0 整合版
    toml = read(FORGE_TOML)
    if ("蛋仔模组 %s 整合版" % fv) not in toml:
        errors.append("mods.toml 描述未写 蛋仔模组 %s 整合版" % fv)

    # build.py 文档里的 Output / 标题
    if ("dist/eggmod-%s.jar" % fv) not in read(FABRIC_BUILD):
        errors.append("eggmod/build.py 文档未写 dist/eggmod-%s.jar" % fv)
    forge_build = read(FORGE_BUILD)
    if ("dist/eggmod-forge-%s.jar" % fv) not in forge_build:
        errors.append("eggmod-forge/build.py 文档未写 dist/eggmod-forge-%s.jar" % fv)
    if ("蛋仔模组 %s " % fv) not in forge_build:
        errors.append("eggmod-forge/build.py 文档标题未写 蛋仔模组 %s" % fv)

    if errors:
        print("版本校验失败：")
        for e in errors:
            print("  -", e)
        return 1
    print("版本一致：Fabric = Forge = %s" % fv)
    return 0


def apply(old, new):
    edits = [
        (FABRIC_JSON, [
            ('"version": "%s"' % old, '"version": "%s"' % new),
        ]),
        (FABRIC_BUILD, [
            ("eggmod-%s.jar" % old, "eggmod-%s.jar" % new),
        ]),
        (FABRIC_README, [
            ("eggmod-%s.jar" % old, "eggmod-%s.jar" % new),
        ]),
        (FORGE_TOML, [
            ('version = "%s"' % old, 'version = "%s"' % new),
            ("蛋仔模组 %s 整合版" % old, "蛋仔模组 %s 整合版" % new),
        ]),
        (FORGE_BUILD, [
            ("eggmod-forge-%s.jar" % old, "eggmod-forge-%s.jar" % new),
            ("蛋仔模组 %s " % old, "蛋仔模组 %s " % new),
        ]),
        (FORGE_README, [
            ("eggmod-forge-%s.jar" % old, "eggmod-forge-%s.jar" % new),
            ("Egg Mod %s" % old, "Egg Mod %s" % new),
        ]),
    ]
    for path, pairs in edits:
        text = read(path)
        for a, b in pairs:
            if a not in text:
                raise SystemExit("未在 %s 中找到: %s" % (os.path.relpath(path, ROOT), a))
            text = text.replace(a, b)
        write(path, text)
        print("updated", os.path.relpath(path, ROOT))
    print("版本号：%s -> %s（Fabric 与 Forge 已同步）" % (old, new))


def main():
    if "--check" in sys.argv:
        raise SystemExit(check())
    current = fabric_version()
    if "--set" in sys.argv:
        idx = sys.argv.index("--set")
        if idx + 1 >= len(sys.argv):
            raise SystemExit("--set 需要版本号参数")
        target = sys.argv[idx + 1]
        if not VERSION_RE.match(target):
            raise SystemExit("版本号格式应为 X.Y.Z: " + target)
        if target == current:
            raise SystemExit("目标版本与当前版本相同")
    else:
        target = next_patch(current)
    if "--dry-run" in sys.argv:
        print("当前 %s -> 目标 %s（dry-run，不写文件）" % (current, target))
        return
    apply(current, target)
    check()


if __name__ == "__main__":
    main()
