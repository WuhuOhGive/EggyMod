package com.su.eggymod.mixin;

import com.su.eggymod.DxheiEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 蛋小黑 技能2 隐身: hides the dxhei player's MmdSkin model entirely while invisible.
 * Every material alpha of every MmdSkin model flows through
 * {@code BaseModelInstance.getEffectiveMaterialAlpha(int, float)}; when the instance belongs to
 * the {@code dxhei} model folder and the local player is invisible, the effective alpha becomes 0
 * so every sub-mesh of the model is skipped (the model simply vanishes) while all other models
 * stay untouched.
 */
@Mixin(targets = "com.shiroha.mmdskin.render.backend.BaseModelInstance")
public abstract class DxheiInvisibleModelMixin {

    @Shadow
    protected String modelDir;

    @Inject(method = "getEffectiveMaterialAlpha", at = @At("RETURN"), cancellable = true)
    private void eggymod$dxheiInvisibleAlpha(int index, float alpha, CallbackInfoReturnable<Float> cir) {
        if (!DxheiEgg.invisible() || !isDxheiDir(modelDir)) {
            return;
        }
        cir.setReturnValue(0.0F);
    }

    private static boolean isDxheiDir(String dir) {
        if (dir == null || dir.isEmpty()) {
            return false;
        }
        String norm = dir.replace('\\', '/');
        while (norm.endsWith("/")) {
            norm = norm.substring(0, norm.length() - 1);
        }
        int slash = norm.lastIndexOf('/');
        String last = slash >= 0 ? norm.substring(slash + 1) : norm;
        return DxheiEgg.MODEL_FOLDER.equals(last);
    }
}
