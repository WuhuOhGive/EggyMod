package com.su.eggymod.mixin;

import com.su.eggymod.HudBridge;
import com.su.eggymod.MobaMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the extra HUD overlay (floating damage numbers) after the vanilla HUD, and
 * hides the hunger bar while the local player is in MOBA mode (the three food-icon blits of
 * {@code renderPlayerStatus}, ordinals 3-5 of {@code GuiGraphics.blit}).
 */
@Mixin(targets = "net.minecraft.client.gui.Gui")
public abstract class GuiMixin {

    @Inject(method = "m_280421_(Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("RETURN"))
    private void eggymod$hudOverlay(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
        HudBridge.drawHud(graphics, partialTick);
    }

    /** MOBA mode: hide the vanilla hotbar (the skill indicator takes its place). */
    @Inject(method = "m_280518_(FLnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideHotbar(float partialTick, GuiGraphics graphics, CallbackInfo ci) {
        if (MobaMode.hideHungerBar()) {
            ci.cancel();
        }
    }

    /** MOBA mode: hide the experience bar that would otherwise hang above the empty hotbar. */
    @Inject(method = "m_280276_(Lnet/minecraft/client/gui/GuiGraphics;I)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideExperienceBar(GuiGraphics graphics, int x, CallbackInfo ci) {
        if (MobaMode.hideHungerBar()) {
            ci.cancel();
        }
    }

    @Redirect(method = "m_280173_(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;m_280218_(Lnet/minecraft/resources/ResourceLocation;IIIIII)V",
                    ordinal = 3))
    private void eggymod$hideFoodBar3(GuiGraphics graphics, ResourceLocation texture,
                                      int x, int y, int u, int v, int width, int height) {
        if (!MobaMode.hideHungerBar()) {
            graphics.m_280218_(texture, x, y, u, v, width, height);
        }
    }

    @Redirect(method = "m_280173_(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;m_280218_(Lnet/minecraft/resources/ResourceLocation;IIIIII)V",
                    ordinal = 4))
    private void eggymod$hideFoodBar4(GuiGraphics graphics, ResourceLocation texture,
                                      int x, int y, int u, int v, int width, int height) {
        if (!MobaMode.hideHungerBar()) {
            graphics.m_280218_(texture, x, y, u, v, width, height);
        }
    }

    @Redirect(method = "m_280173_(Lnet/minecraft/client/gui/GuiGraphics;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;m_280218_(Lnet/minecraft/resources/ResourceLocation;IIIIII)V",
                    ordinal = 5))
    private void eggymod$hideFoodBar5(GuiGraphics graphics, ResourceLocation texture,
                                      int x, int y, int u, int v, int width, int height) {
        if (!MobaMode.hideHungerBar()) {
            graphics.m_280218_(texture, x, y, u, v, width, height);
        }
    }
}
