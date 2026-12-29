package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In MOBA mode (魔鬼蛋 / 蛋小黑 / MOBA 爆破师) key presses are swallowed before the game sees
 * them: inventory ({@code E}), drop ({@code Q}), swap-off-hand ({@code F}), sneak and all nine
 * hotbar number keys are ignored, which locks the hotbar and keeps the inventory closed.
 *
 * <p>Injected at RETURN rather than HEAD on purpose: {@code wasPressed()} consumes the queued
 * press by decrementing {@code timesPressed}. Hiding the press at HEAD would leave it queued, and
 * the action would fire by itself later on the tick the key stops being blocked.</p>
 */
@Mixin(net.minecraft.client.KeyMapping.class)
public abstract class KeyBindingMixin {

    @Inject(method = "m_90859_()Z", at = @At("RETURN"), cancellable = true)
    private void eggymod$filterKey(CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())
                && (DevilEgg.blocksKey(this) || DxheiEgg.blocksKey(this) || SuMobaEgg.blocksKey(this) || DxlanEgg.blocksKey(this))) {
            cir.setReturnValue(false);
        }
    }
}
