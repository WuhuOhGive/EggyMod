"""Refresh eggymod/bundled_models from the models deployed in the Fabric instance.

The mod jar ships mgd / su00 / su01 / su02 inside it (see eggymod/build.py bundle_models and
eggymod/src/com/su/eggymod/BundledModels.java). After re-running deploy_mgd_model.py or
deploy_t2_model.py, run this so the next `python build.py` packs the updated files:

    python sync_bundled_models.py

Copies <instance>/3d-skin/EntityPlayer/<model> -> eggymod/bundled_models/<model> for every
model in MODELS (the marker file the game writes is never copied back).
"""
import os
import shutil

GAME = r'D:/HMCL/.minecraft/versions/1.20.1-Fabric2-2/3d-skin/EntityPlayer'
DEST = r'D:/WorkSpace/MCmods/eggymod/bundled_models'
MODELS = ('mgd', 'dxhei', 'dxlan', 'su00', 'su01', 'su02', 'su00moba', 'su01moba', 'su02moba')
SKIP = {'.eggymod_bundled', '.eggmod_bundled'}


def main():
    os.makedirs(DEST, exist_ok=True)
    for model in MODELS:
        src = os.path.join(GAME, model)
        if not os.path.isdir(src):
            raise SystemExit('missing deployed model: ' + src)
        if not any(n.lower().endswith(('.pmx', '.pmd')) for n in os.listdir(src)):
            raise SystemExit('no .pmx in deployed model: ' + src)
        dst = os.path.join(DEST, model)
        if os.path.isdir(dst):
            shutil.rmtree(dst)
        shutil.copytree(src, dst, ignore=shutil.ignore_patterns(*SKIP))
        count = 0
        size = 0
        for base, _dirs, files in os.walk(dst):
            for name in files:
                count += 1
                size += os.path.getsize(os.path.join(base, name))
        print('%s: %d files, %.2f MB' % (model, count, size / 1048576.0))


if __name__ == '__main__':
    main()
