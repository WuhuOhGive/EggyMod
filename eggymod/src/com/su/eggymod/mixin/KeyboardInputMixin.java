package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import net.minecraft.class_743;
import net.minecraft.class_744;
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
 *
 * <p>Because {@code ClientPlayerEntity.isSneaking()} is just a getter for the sneaking field,
 * clearing it here makes the player stand for every consumer.</p>
 */
@Mixin(class_743.class)
public abstract class KeyboardInputMixin {

    @Inject(method = "method_3129(ZF)V", at = @At("RETURN"))
    private void eggymod$filterInput(boolean slowDown, float factor, CallbackInfo ci) {
        class_744 input = (class_744) (Object) this;
        boolean moba = DevilEgg.active() || DxheiEgg.active() || SuMobaEgg.active() || DxlanEgg.active();
        if (moba) {
            input.field_3903 = false;
        }
        if ((DevilEgg.active() && DevilEgg.locked())
                || (DxheiEgg.active() && DxheiEgg.locked())
                || (DxlanEgg.active() && DxlanEgg.locked())) {
            input.field_3905 = 0.0F;
            input.field_3907 = 0.0F;
            input.field_3910 = false;
            input.field_3909 = false;
            input.field_3908 = false;
            input.field_3906 = false;
            input.field_3904 = false;
        }
    }
}
