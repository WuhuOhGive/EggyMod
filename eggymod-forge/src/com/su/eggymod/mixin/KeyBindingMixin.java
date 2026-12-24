package com.su.eggymod.mixin;

import com.su.eggymod.BombItems;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Key presses swallowed before the game sees them:
 *
 * <ul>
 *   <li>bomber bomb in hand: the swap-off-hand key ({@code F}) is ignored, so the bomb can never
 *       be moved to the off-hand and nothing can be swapped into the off-hand;</li>
 *   <li>魔鬼蛋 mode: inventory ({@code E}), drop ({@code Q}), swap-off-hand ({@code F}), sneak
 *       and all nine hotbar number keys are ignored, which locks the hotbar and keeps the
 *       inventory closed.</li>
 * </ul>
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
                && (BombItems.blocksSwapKey(this) || (DevilEgg.blocksKey(this) || DxheiEgg.blocksKey(this)))) {
            cir.setReturnValue(false);
        }
    }
}
