package com.su.eggymod.mixin;

import com.su.eggymod.DxheiEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 蛋小黑 技能2 隐身: turns the dxhei player's MmdSkin model semi-transparent while invisible.
 * Every material alpha of every MmdSkin model flows through
 * {@code BaseModelInstance.getEffectiveMaterialAlpha(int, float)}; when the instance belongs to
 * the {@code dxhei} model folder and the local player is invisible, the effective alpha is scaled
 * to 45% so the model renders translucent while all other models stay untouched.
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
        cir.setReturnValue(cir.getReturnValueF() * 0.45F);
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
