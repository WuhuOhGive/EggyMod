package com.su.eggymod.mixin;

import com.su.eggymod.DxlanEgg;
import net.minecraft.class_4587;
import net.minecraft.class_757;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 蛋小蓝 (dxlan) glides instead of walking, so the vanilla view bobbing (camera sway while
 * moving) is skipped while dxlan is active.
 */
@Mixin(class_757.class)
public abstract class GameRendererMixin {

    /** {@code GameRenderer.bobView(MatrixStack, float)} - walking camera bobbing / sway. */
    @Inject(method = "method_3186(Lnet/minecraft/class_4587;F)V",
            at = @At("HEAD"), cancellable = true)
    private void eggymod$noDxlanViewBob(class_4587 matrices, float tickDelta, CallbackInfo ci) {
        if (DxlanEgg.active()) {
            ci.cancel();
        }
    }
}
