package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 魔鬼蛋 mode shows no held item on the third-person MmdSkin model either: MmdSkin draws both
 * hands' items through {@code ItemRenderHelper.renderItems}, so canceling that call hides the
 * main-hand and off-hand item while the model (and its golden gauntlet) renders as usual.
 */
@Mixin(targets = "com.shiroha.mmdskin.player.render.ItemRenderHelper")
public abstract class DevilModelItemMixin {

    @Inject(method = "renderItems", at = @At("HEAD"), cancellable = true)
    private static void eggymod$hideDevilModelItems(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active()) {
            ci.cancel();
        }
    }
}
