package com.su.eggymod.mixin;

import com.su.eggymod.DxlanEgg;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 蛋小蓝 (dxlan) floats while moving, so the local player plays no vanilla footstep sounds while
 * the dxlan state machine is active.
 */
@Mixin(Player.class)
public abstract class PlayerStepMixin {

    /** {@code Player.playStepSound(BlockPos, BlockState)} - vanilla block step sounds. */
    @Inject(method = "m_7355_(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("HEAD"), cancellable = true)
    private void eggymod$silenceDxlanSteps(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (DxlanEgg.active() && DxlanEgg.isLocalPlayer(this)) {
            ci.cancel();
        }
    }
}
