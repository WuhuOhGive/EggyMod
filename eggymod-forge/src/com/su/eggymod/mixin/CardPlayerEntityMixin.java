package com.su.eggymod.mixin;

import com.su.eggymod.CardState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 攻击速度 cards (光子速击弩 +30%, 蓄力重击 -50%, 绝招爆发 +100%, 智械涡轮 stacks). */
@Mixin(targets = "net.minecraft.world.entity.player.Player")
public abstract class CardPlayerEntityMixin {

    @Inject(method = "m_36333_", at = @At("RETURN"), cancellable = true)
    private void eggymod$cardAttackSpeed(CallbackInfoReturnable<Float> cir) {
        float mul = CardState.statsOf(this, System.currentTimeMillis()).attackSpeedMul;
        if (Math.abs(mul - 1.0F) > 0.001F) {
            cir.setReturnValue(cir.getReturnValueF() / mul);
        }
    }
}
