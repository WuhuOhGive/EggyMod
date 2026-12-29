package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Input filtering for the MOBA modes, right after {@code Input.tick} has sampled the keys:
 *
 * <ul>
 *   <li>sneaking is cleared for every MOBA character (crouching is forbidden);</li>
 *   <li>while a movement-locking skill runs (魔鬼蛋 skills, 蛋小黑 skills) every movement
 *       input - forward/sideways, the four pressing flags and jump - is zeroed, which freezes
 *       the player in place / lets the skill drive the velocity itself.</li>
 * </ul>
 */
@Mixin(net.minecraft.client.player.KeyboardInput.class)
public abstract class KeyboardInputMixin {

    @Inject(method = "m_214106_(ZF)V", at = @At("RETURN"))
    private void eggymod$filterInput(boolean slowDown, float factor, CallbackInfo ci) {
        Input input = (Input) (Object) this;
        boolean moba = DevilEgg.active() || DxheiEgg.active() || SuMobaEgg.active() || DxlanEgg.active();
        if (moba) {
            input.f_108573_ = false;
        }
        if ((DevilEgg.active() && DevilEgg.locked())
                || (DxheiEgg.active() && DxheiEgg.locked())
                || (DxlanEgg.active() && DxlanEgg.locked())) {
            input.f_108567_ = 0.0F;
            input.f_108566_ = 0.0F;
            input.f_108568_ = false;
            input.f_108569_ = false;
            input.f_108570_ = false;
            input.f_108571_ = false;
            input.f_108572_ = false;
        }
    }
}
