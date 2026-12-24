package com.su.eggymod.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Turns every one of MmdSkin's layer cross-fades into an instant cut.
 *
 * <p>MmdSkin 1.0.5 asks the native engine for a 0.25 s cross-fade on every animation change
 * ({@code AnimationStateManager} on layers 0/1/2, its helper and the maid bridge alike). While
 * the fade runs the native engine blends the bone tracks of two clips, and since the clips in
 * this pack do not share the same bone sets, the blended mesh visibly squashes for a moment.
 * Forcing the fade argument to zero at the one place it enters the engine
 * ({@code BaseModelInstance.transitionAnim}) removes all of those transitions at once.</p>
 *
 * <p>Targeted by name so the mod keeps compiling without MmdSkin on the classpath; the mod
 * already hard-depends on MmdSkin at runtime.</p>
 */
@Mixin(targets = "com.shiroha.mmdskin.render.backend.BaseModelInstance")
public abstract class MmdTransitionMixin {

    /**
     * {@code transitionAnim(long anim, long layer, float time)} forwards {@code time} straight to
     * the native {@code TransitionLayerTo}; slot 5 is that float (0 = this, 1-2 = anim, 3-4 = layer).
     */
    @ModifyVariable(method = "transitionAnim(JJF)V", at = @At("HEAD"), argsOnly = true, index = 5)
    private float eggymod$noFade(float time) {
        return 0.0f;
    }
}
