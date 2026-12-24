package com.su.eggymod.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the vanilla first-person arm (the blocky arm drawn for an empty hand / held map).
 * Only the arm drawing in PlayerEntityRenderer.renderRightArm / renderLeftArm is canceled,
 * so first-person still shows held items and the map normally, just without any hand.
 */
@Mixin(targets = "net.minecraft.client.renderer.entity.player.PlayerRenderer")
public abstract class HideFirstPersonArmMixin {

    @Inject(method = "m_117770_", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideRightArm(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "m_117813_", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideLeftArm(CallbackInfo ci) {
        ci.cancel();
    }
}
