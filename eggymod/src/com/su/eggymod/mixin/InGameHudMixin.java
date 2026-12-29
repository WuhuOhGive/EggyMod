package com.su.eggymod.mixin;

import com.su.eggymod.HudBridge;
import com.su.eggymod.MobaMode;
import net.minecraft.class_2960;
import net.minecraft.class_332;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the extra HUD overlay after the vanilla HUD: the floating damage numbers. Also hides the hunger bar while the local player is in MOBA mode
 * (the three food-icon blits of {@code renderStatusBars}, ordinals 3-5 of {@code drawTexture}).
 */
@Mixin(targets = "net.minecraft.class_329")
public abstract class InGameHudMixin {

    @Inject(method = "method_1753", at = @At("RETURN"))
    private void eggymod$hudOverlay(class_332 context, float tickDelta, CallbackInfo ci) {
        HudBridge.drawHud(context, tickDelta);
    }

    /** MOBA mode: hide the vanilla hotbar (the skill indicator takes its place). */
    @Inject(method = "method_1759(FLnet/minecraft/class_332;)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideHotbar(float tickDelta, class_332 context, CallbackInfo ci) {
        if (MobaMode.hideHungerBar()) {
            ci.cancel();
        }
    }

    /** MOBA mode: hide the experience bar that would otherwise hang above the empty hotbar. */
    @Inject(method = "method_1754(Lnet/minecraft/class_332;I)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideExperienceBar(class_332 context, int startX, CallbackInfo ci) {
        if (MobaMode.hideHungerBar()) {
            ci.cancel();
        }
    }

    @Redirect(method = "method_1760(Lnet/minecraft/class_332;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/class_332;method_25302(Lnet/minecraft/class_2960;IIIIII)V",
                    ordinal = 3))
    private void eggymod$hideFoodBar3(class_332 context, class_2960 texture,
                                      int x, int y, int u, int v, int width, int height) {
        if (!MobaMode.hideHungerBar()) {
            context.method_25302(texture, x, y, u, v, width, height);
        }
    }

    @Redirect(method = "method_1760(Lnet/minecraft/class_332;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/class_332;method_25302(Lnet/minecraft/class_2960;IIIIII)V",
                    ordinal = 4))
    private void eggymod$hideFoodBar4(class_332 context, class_2960 texture,
                                      int x, int y, int u, int v, int width, int height) {
        if (!MobaMode.hideHungerBar()) {
            context.method_25302(texture, x, y, u, v, width, height);
        }
    }

    @Redirect(method = "method_1760(Lnet/minecraft/class_332;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/class_332;method_25302(Lnet/minecraft/class_2960;IIIIII)V",
                    ordinal = 5))
    private void eggymod$hideFoodBar5(class_332 context, class_2960 texture,
                                      int x, int y, int u, int v, int width, int height) {
        if (!MobaMode.hideHungerBar()) {
            context.method_25302(texture, x, y, u, v, width, height);
        }
    }
}
