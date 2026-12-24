package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 魔鬼蛋 mode shows no held item in first person: every first-person item draw goes through
 * {@code HeldItemRenderer.renderFirstPersonItem}, so canceling it (for both hands) leaves the
 * screen clean - the first-person arm is already hidden by {@link HideFirstPersonArmMixin}.
 */
@Mixin(targets = "net.minecraft.client.renderer.ItemInHandRenderer")
public abstract class DevilHeldItemMixin {

    @Inject(method = "m_109371_", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideDevilHeldItem(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active()) {
            ci.cancel();
        }
    }
}
