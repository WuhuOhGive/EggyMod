package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import com.su.eggymod.SuMobaHeld;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person MmdSkin model held items:
 * <ul>
 *   <li>魔鬼蛋 / 蛋小黑 modes show no held item on the model either: MmdSkin draws both hands'
 *       items through {@code ItemRenderHelper.renderItems}, so canceling that call hides the
 *       main-hand and off-hand item while the model renders as usual;</li>
 *   <li>MOBA 爆破师 mode keeps rendering one item - the internal display bomb in the main hand.</li>
 * </ul>
 */
@Mixin(targets = "com.shiroha.mmdskin.player.render.ItemRenderHelper")
public abstract class DevilModelItemMixin {

    @Inject(method = "renderItems", at = @At("HEAD"), cancellable = true)
    private static void eggymod$hideDevilModelItems(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active() || DxlanEgg.active()) {
            ci.cancel();
        }
    }

    @Redirect(method = "renderHandItem",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/AbstractClientPlayer;m_21120_(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack eggymod$suMobaModelHand(AbstractClientPlayer player, InteractionHand hand) {
        if (SuMobaEgg.active()) {
            return hand == InteractionHand.MAIN_HAND ? SuMobaHeld.heldStack() : ItemStack.f_41583_;
        }
        return player.m_21120_(hand);
    }
}
