package com.su.eggymod.mixin;

import com.su.eggymod.DxlanEgg;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 蛋小蓝 (dxlan) floats, so extra footstep sounds from the Presence Footsteps mod are dropped
 * while dxlan is active: that mod builds its own sounds and plays them straight through the
 * vanilla SoundManager (namespace {@code presencefootsteps}), bypassing Player.playStepSound.
 */
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {

    private static boolean eggymod$presenceFootsteps(SoundInstance instance) {
        try {
            ResourceLocation id = instance.m_7904_();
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
    @Inject(method = "m_120399_(Lnet/minecraft/client/resources/sounds/SoundInstance;)V",
            at = @At("HEAD"), cancellable = true)
    private void eggymod$muteDxlanSteps(SoundInstance instance, CallbackInfo ci) {
        if (DxlanEgg.active() && eggymod$presenceFootsteps(instance)) {
            ci.cancel();
        }
    }

    /** {@code SoundManager.playDelayed(SoundInstance, int)}. */
    @Inject(method = "m_120369_(Lnet/minecraft/client/resources/sounds/SoundInstance;I)V",
            at = @At("HEAD"), cancellable = true)
    private void eggymod$muteDxlanStepsDelayed(SoundInstance instance, int delay, CallbackInfo ci) {
        if (DxlanEgg.active() && eggymod$presenceFootsteps(instance)) {
            ci.cancel();
        }
    }
}
