package com.su.eggymod.mixin;

import com.su.eggymod.DxlanEgg;
import net.minecraft.class_1113;
import net.minecraft.class_2960;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 蛋小蓝 (dxlan) floats, so extra footstep sounds from the Presence Footsteps mod are dropped
 * while dxlan is active: that mod builds its own sounds and plays them straight through the
 * vanilla SoundManager (namespace {@code presencefootsteps}), bypassing Player.playStepSound.
 */
@Mixin(targets = "net.minecraft.class_1144")
public abstract class SoundManagerMixin {

    private static boolean eggymod$presenceFootsteps(class_1113 instance) {
        try {
            class_2960 id = instance.method_4775();
            if (id == null) {
                return false;
            }
            String s = id.toString();
            return s.startsWith("presencefootsteps:") || s.startsWith("presencefootstepsmono:");
        } catch (Throwable t) {
            return false;
        }
    }

    /** {@code SoundManager.play(SoundInstance)}. */
    @Inject(method = "method_4873(Lnet/minecraft/class_1113;)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$muteDxlanSteps(class_1113 instance, CallbackInfo ci) {
        if (DxlanEgg.active() && eggymod$presenceFootsteps(instance)) {
            ci.cancel();
        }
    }

    /** {@code SoundManager.play(SoundInstance, int delay)}. */
    @Inject(method = "method_4872(Lnet/minecraft/class_1113;I)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$muteDxlanStepsDelayed(class_1113 instance, int delay, CallbackInfo ci) {
        if (DxlanEgg.active() && eggymod$presenceFootsteps(instance)) {
            ci.cancel();
        }
    }
}
