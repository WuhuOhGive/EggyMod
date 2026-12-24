package com.su.eggymod.mixin;

import com.su.eggymod.BombItems;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Left / right click do nothing to the world while a bomber bomb is held or while 魔鬼蛋 mode is
 * active. In devil mode the clicks are read directly by {@link DevilEgg} instead (tap = 右勾拳,
 * hold = 炮拳, right button = 过肩摔), so vanilla attack, item use and block breaking stay out of
 * the way:
 *
 * <ul>
 *   <li>{@code doAttack} / {@code handleBlockBreaking} - no left-click attacks, no mining;</li>
 *   <li>{@code doItemUse} - no right-click block/entity interaction, no eating, no placing
 *       blocks and no item use of any kind.</li>
 * </ul>
 *
 * <p>Intermediary names only - the eggymod jar is built without Loom, so the annotations carry the
 * runtime (intermediary) method names directly and no refmap is involved.</p>
 */
@Mixin(net.minecraft.client.Minecraft.class)
public abstract class MinecraftClientMixin {

    /** {@code handleBlockBreaking(boolean)} - continuous block breaking from the attack key. */
    @Inject(method = "m_91386_(Z)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$noBlockBreaking(boolean breakBlock, CallbackInfo ci) {
        if (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active()) {
            ci.cancel();
        }
    }

    /** {@code doAttack()} - attack key press: starts mining / attacks an entity. */
    @Inject(method = "m_202354_()Z", at = @At("HEAD"), cancellable = true)
    private void eggymod$noAttack(CallbackInfoReturnable<Boolean> cir) {
        if (BombItems.holdingNow() || DevilEgg.active() || DxheiEgg.active()) {
            cir.setReturnValue(false);
            cir.cancel();
        }
    }

    /** {@code doItemUse()} - right click: use item, interact with block / entity, place blocks. */
    @Inject(method = "m_91277_()V", at = @At("HEAD"), cancellable = true)
    private void eggymod$noItemUse(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active()) {
            ci.cancel();
        }
    }
}
