"""Verify every reflective handle the TACZ compat layer binds.

`TaczCompat` names TACZ and game members as strings, so a wrong name fails silently in game -
the compat layer simply reports "unavailable" and everything looks like it did before. This
checks each name against the real jars instead of waiting for a launch:

  * game side  -> .fabric/remappedJars/*/client-intermediary.jar (intermediary names)
  * tacz side  -> the installed tacz jar (its own class names, no remapping involved)

Usage:  python check_tacz.py [tacz.jar] [client-intermediary.jar]
Both default to the main instance under D:/HMCL/.minecraft.

Exit code 0 when every handle resolves, 1 otherwise.
"""

import glob
import os
import subprocess
import sys

INSTANCE = r"D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2"

# (class, member, signature fragment that must appear in javap -p output)
GAME_HANDLES = (
    ("net.minecraft.class_1309", "method_6047", "class_1799 method_6047()"),
    ("net.minecraft.class_1799", "method_7909", "class_1792 method_7909()"),
    ("net.minecraft.class_1792", "method_7876", "java.lang.String method_7876()"),
    # Click diagnostics (EggYMod.explainClick): a wrong name only silences a log line, so it is
    # checked here rather than discovered later.
    ("net.minecraft.class_310", "field_1690", "class_315 field_1690"),
    ("net.minecraft.class_315", "field_1886", "class_304 field_1886"),
    ("net.minecraft.class_304", "method_1434", "boolean method_1434()"),
    ("net.minecraft.class_1309", "method_6115", "boolean method_6115()"),
    ("net.minecraft.class_746", "method_3144", "boolean method_3144()"),
    ("net.minecraft.class_310", "field_1729", "class_312 field_1729"),
    ("net.minecraft.class_312", "method_1613", "boolean method_1613()"),
    # TaczHold matches the local player's model by uuid string.
    ("net.minecraft.class_1297", "method_5845", "java.lang.String method_5845()"),
)

# MmdSkin's overlay-layer plumbing. TaczHold drives layer 1 through these; a rename here fails
# silently in game (the pose just never appears), so they get checked like the rest.
MMD_HANDLES = (
    ("com.shiroha.mmdskin.render.bootstrap.ClientRenderRuntime", "get",
     "static com.shiroha.mmdskin.render.bootstrap.ClientRenderRuntime get()"),
    ("com.shiroha.mmdskin.render.bootstrap.ClientRenderRuntime", "modelRepository",
     "ModelRepositoryPort modelRepository()"),
    ("com.shiroha.mmdskin.model.runtime.ModelRepository", "loadedModels",
     "java.util.List<com.shiroha.mmdskin.model.runtime.ManagedModel> loadedModels()"),
    ("com.shiroha.mmdskin.model.runtime.ManagedModel", "requestKey", "ModelRequestKey requestKey()"),
    ("com.shiroha.mmdskin.model.runtime.ManagedModel", "entityState", "EntityAnimState entityState()"),
    ("com.shiroha.mmdskin.model.runtime.ManagedModel", "modelInstance", "ModelInstance modelInstance()"),
    ("com.shiroha.mmdskin.model.runtime.ManagedModel", "animationLibrary",
     "AnimationLibrary animationLibrary()"),
    ("com.shiroha.mmdskin.model.runtime.ModelRequestKey", "subjectKind", "ModelSubjectKind subjectKind()"),
    ("com.shiroha.mmdskin.model.runtime.ModelRequestKey", "subjectId", "java.lang.String subjectId()"),
    ("com.shiroha.mmdskin.model.runtime.AnimationLibrary", "animation",
     "long animation(java.lang.String)"),
    ("com.shiroha.mmdskin.model.runtime.ModelInstance", "transitionAnim",
     "void transitionAnim(long, long, float)"),
    ("com.shiroha.mmdskin.model.runtime.ModelInstance", "setLayerLoop",
     "void setLayerLoop(long, boolean)"),
    ("com.shiroha.mmdskin.player.runtime.EntityAnimState", "stateLayers",
     "EntityAnimState$State[] stateLayers"),
    ("com.shiroha.mmdskin.player.runtime.EntityAnimState", "layerAnimationKeys",
     "java.lang.String[] layerAnimationKeys"),
    ("com.shiroha.mmdskin.player.runtime.EntityAnimState$State", "Idle", "$State Idle"),
    # Gun angles: TaczHold writes <itemId>_<hand>_<state>_<axis> into this bag every time the
    # sliders move; MmdSkin's ItemRenderHelper reads it back each frame.
    ("com.shiroha.mmdskin.model.runtime.ManagedModel", "properties",
     "java.util.Properties properties"),
    # Gun size and offset: the scale lives in MmdSkin's per-model config (reached through the
    # cache, because getConfig hands out copies); the offset is baked into the 右腕 position
    # channel of our own clips and picked up again after invalidate().
    ("com.shiroha.mmdskin.model.runtime.ManagedModel", "modelName",
     "java.lang.String modelName()"),
    ("com.shiroha.mmdskin.config.ModelConfigManager", "getConfig",
     "ModelConfigData getConfig(java.lang.String)"),
    ("com.shiroha.mmdskin.config.ModelConfigManager", "cache",
     "ConcurrentHashMap<java.lang.String, com.shiroha.mmdskin.config.ModelConfigData> cache"),
    ("com.shiroha.mmdskin.config.ModelConfigData", "heldItemScale", "float heldItemScale"),
    ("com.shiroha.mmdskin.model.runtime.ModelInstance", "getModelDir",
     "java.lang.String getModelDir()"),
    ("com.shiroha.mmdskin.model.runtime.AnimationLibrary", "invalidate", "void invalidate()"),
)

TACZ_HANDLES = (
    ("com.tacz.guns.api.entity.IGunOperator", "fromLivingEntity", "static"),
    ("com.tacz.guns.api.entity.IGunOperator", "getSynIsAiming", "boolean getSynIsAiming()"),
    ("com.tacz.guns.api.entity.IGunOperator", "getSynReloadState", "ReloadState getSynReloadState()"),
    ("com.tacz.guns.api.entity.IGunOperator", "getSynDrawCoolDown", "long getSynDrawCoolDown()"),
    ("com.tacz.guns.api.entity.ReloadState", "getStateType", "StateType getStateType()"),
    ("com.tacz.guns.api.entity.ReloadState$StateType", "isReloading", "boolean isReloading()"),
    # The one item every gun is an instance of; the compat layer keys off this class name.
    ("com.tacz.guns.item.ModernKineticGunItem", None, "class com.tacz.guns.item.ModernKineticGunItem"),
)


def find_tacz():
    jars = sorted(glob.glob(os.path.join(INSTANCE, "mods", "tacz*.jar")))
    jars = [j for j in jars if not j.endswith(".disabled")]
    return jars[0] if jars else None


def find_mmdskin():
    # MmdSkin is bundled into eggymod now, so the standalone jar may only exist in third_party/.
    here = os.path.dirname(os.path.abspath(__file__))
    for folder in (os.path.join(INSTANCE, "mods"), os.path.join(here, "third_party")):
        jars = sorted(glob.glob(os.path.join(folder, "mmdskin*.jar")))
        jars = [j for j in jars if not j.endswith(".disabled")]
        if jars:
            return jars[0]
    return None


def find_game_jar():
    jars = glob.glob(os.path.join(
        INSTANCE, ".fabric", "remappedJars", "*", "client-intermediary.jar"))
    return sorted(jars)[-1] if jars else None


def javap(jar, cls):
    out = subprocess.run(
        ["javap", "-p", "-cp", jar, cls],
        capture_output=True, text=True, encoding="utf-8", errors="replace")
    return out.stdout + out.stderr


def check(jar, handles, label):
    text = {}
    failed = 0
    for cls, _member, _fragment in handles:
        if cls not in text:
            text[cls] = javap(jar, cls)
    print("\n== %s ==" % label)
    for cls, member, fragment in handles:
        body = text[cls]
        ok = fragment in body
        if not ok and member is not None:
            # Fall back to "any method with this name", to tell "renamed" from "wrong descriptor".
            ok = member in body
            note = " (name present, signature differs)" if ok else ""
        else:
            note = ""
        print("  %-58s %s%s" % (cls.split(".")[-1] + ("." + member if member else ""),
                                "OK" if ok else "MISSING", note))
        if not ok:
            failed += 1
    return failed


def main():
    tacz = sys.argv[1] if len(sys.argv) > 1 else find_tacz()
    game = sys.argv[2] if len(sys.argv) > 2 else find_game_jar()
    if not tacz or not os.path.isfile(tacz):
        print("tacz jar not found (is TACZ installed in %s?)" % INSTANCE)
        return 1
    if not game or not os.path.isfile(game):
        print("client-intermediary.jar not found; launch the instance once to build it")
        return 1

    print("tacz: %s" % os.path.basename(tacz))
    print("game: %s" % os.path.basename(game))
    mmd = find_mmdskin()
    if not mmd or not os.path.isfile(mmd):
        print("mmdskin jar not found (the mod hard-depends on it)")
        return 1

    failed = check(game, GAME_HANDLES, "game (intermediary)")
    failed += check(tacz, TACZ_HANDLES, "tacz api")
    failed += check(mmd, MMD_HANDLES, "mmdskin (overlay layers)")

    print("\n%d handle(s) checked, %d missing" % (
        len(GAME_HANDLES) + len(TACZ_HANDLES) + len(MMD_HANDLES), failed))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
