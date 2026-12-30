package com.su.eggymod.mixin;

import com.su.eggymod.DxlanEgg;
import net.minecraft.class_1657;
import net.minecraft.class_2338;
import net.minecraft.class_2680;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 蛋小蓝 (dxlan) floats while moving, so the local player plays no vanilla footstep sounds while
 * the dxlan state machine is active.
 */
@Mixin(class_1657.class)
public abstract class PlayerStepMixin {

    /** {@code PlayerEntity.playStepSound(BlockPos, BlockState)} - vanilla block step sounds. */
    @Inject(method = "method_5712(Lnet/minecraft/class_2338;Lnet/minecraft/class_2680;)V",
            at = @At("HEAD"), cancellable = true)
    private void eggymod$silenceDxlanSteps(class_2338 pos, class_2680 state, CallbackInfo ci) {
        if (DxlanEgg.active() && DxlanEgg.isLocalPlayer(this)) {
            ci.cancel();
        }
    }
}
