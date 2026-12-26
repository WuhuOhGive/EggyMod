package com.su.eggymod.mixin;

import com.su.eggymod.HudBridge;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clicking the top-right 三横杠 button opens the 属性界面 (only while no screen is open). */
@Mixin(targets = "net.minecraft.client.MouseHandler")
public abstract class MouseHandlerMixin {

    @Inject(method = "m_91530_(JIII)V", at = @At("HEAD"))
    private void eggymod$hudClick(long window, int button, int action, int mods, CallbackInfo ci) {
        HudBridge.onMousePress((MouseHandler) (Object) this, button, action);
    }
}
