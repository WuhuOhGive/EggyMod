package com.su.eggymod.mixin;

import com.su.eggymod.HudBridge;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the extra HUD overlay (三横杠 属性 button + damage numbers) after the vanilla HUD. */
@Mixin(targets = "net.minecraft.client.gui.Gui")
public abstract class GuiMixin {

    @Inject(method = "m_280421_(Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("RETURN"))
    private void eggymod$hudOverlay(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        HudBridge.drawHud(graphics, partialTick);
    }
}
