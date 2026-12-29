package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import net.minecraft.class_310;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In MOBA mode (魔鬼蛋 / 蛋小黑 / MOBA 爆破师) left / right click do nothing to the world: the
 * character state machines read the mouse buttons themselves, so vanilla attack, block breaking
 * and item use stay out of the way:
 *
 * <ul>
 *   <li>{@code doAttack} / {@code handleBlockBreaking} - no left-click attacks, no mining;</li>
 *   <li>{@code doItemUse} - no right-click interaction, no eating, no placing blocks.</li>
 * </ul>
 *
 * <p>Intermediary names only - the eggymod jar is built without Loom, so the annotations carry the
 * runtime (intermediary) method names directly and no refmap is involved.</p>
 */
@Mixin(class_310.class)
public abstract class MinecraftClientMixin {

    private static boolean eggymod$moba() {
        return DevilEgg.active() || DxheiEgg.active() || SuMobaEgg.active() || DxlanEgg.active();
    }

    /** {@code handleBlockBreaking(boolean)} - continuous block breaking from the attack key. */
    @Inject(method = "method_1590(Z)V", at = @At("HEAD"), cancellable = true)
    private void eggymod$noBlockBreaking(boolean breakBlock, CallbackInfo ci) {
        if (eggymod$moba()) {
            ci.cancel();
        }
    }

    /** {@code doAttack()} - attack key press: starts mining / attacks an entity. */
    @Inject(method = "method_1536()Z", at = @At("HEAD"), cancellable = true)
    private void eggymod$noAttack(CallbackInfoReturnable<Boolean> cir) {
        if (eggymod$moba()) {
            cir.setReturnValue(false);
            cir.cancel();
        }
    }

    /** {@code doItemUse()} - right click: use item, interact with block / entity, place blocks. */
    @Inject(method = "method_1583()V", at = @At("HEAD"), cancellable = true)
    private void eggymod$noItemUse(CallbackInfo ci) {
        if (eggymod$moba()) {
            ci.cancel();
        }
    }
}
