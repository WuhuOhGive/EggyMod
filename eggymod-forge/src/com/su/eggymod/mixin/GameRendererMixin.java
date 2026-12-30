package com.su.eggymod.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.su.eggymod.DxlanEgg;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 蛋小蓝 (dxlan) glides instead of walking, so the vanilla view bobbing (camera sway while
 * moving) is skipped while dxlan is active.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    /** {@code GameRenderer.bobView(PoseStack, float)} - walking camera bobbing / sway. */
    @Inject(method = "m_109138_(Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
            at = @At("HEAD"), cancellable = true)
    private void eggymod$noDxlanViewBob(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (DxlanEgg.active()) {
            ci.cancel();
        }
    }
}
