package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import com.su.eggymod.SuMobaHeld;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * First-person held item rendering:
 * <ul>
 *   <li>魔鬼蛋 / 蛋小黑 modes show no held item at all: every first-person item draw goes through
 *       {@code ItemInHandRenderer.renderArmWithItem}, so canceling it (for both hands) leaves
 *       the screen clean - the first-person arm is already hidden by {@link HideFirstPersonArmMixin};</li>
 *   <li>MOBA 爆破师 mode shows the internal display bomb in the main hand and nothing in the
 *       off-hand, although the real inventory holds no bomb.</li>
 * </ul>
 */
@Mixin(targets = "net.minecraft.client.renderer.ItemInHandRenderer")
public abstract class DevilHeldItemMixin {

    @Inject(method = "m_109371_", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideDevilHeldItem(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active() || DxlanEgg.active()) {
            ci.cancel();
        }
    }

    @ModifyArgs(method = "m_109314_",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;m_109371_(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void eggymod$suMobaHandItem(Args args) {
        if (!SuMobaEgg.active()) {
            return;
        }
        InteractionHand hand = args.get(3);
        if (hand == InteractionHand.MAIN_HAND) {
            args.set(5, SuMobaHeld.heldStack());
        } else {
            args.set(5, ItemStack.f_41583_);
        }
    }
}
