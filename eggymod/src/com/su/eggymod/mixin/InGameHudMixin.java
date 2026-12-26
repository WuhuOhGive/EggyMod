package com.su.eggymod.mixin;

import com.su.eggymod.HudBridge;
import net.minecraft.class_332;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the extra HUD overlay after the vanilla HUD: the top-right 三横杠 属性 button and the
 * floating damage numbers.
 */
@Mixin(targets = "net.minecraft.class_329")
public abstract class InGameHudMixin {

    @Inject(method = "method_1753", at = @At("RETURN"))
    private void eggymod$hudOverlay(class_332 context, float tickDelta, CallbackInfo ci) {
        HudBridge.drawHud(context, tickDelta);
    }
}
