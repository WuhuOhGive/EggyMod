package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import com.su.eggymod.DxheiEgg;
import com.su.eggymod.DxlanEgg;
import com.su.eggymod.SuMobaEgg;
import com.su.eggymod.SuMobaHeld;
import net.minecraft.class_1268;
import net.minecraft.class_1799;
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
 *       {@code HeldItemRenderer.renderFirstPersonItem}, so canceling it (for both hands) leaves
 *       the screen clean - the first-person arm is already hidden by {@link HideFirstPersonArmMixin};</li>
 *   <li>MOBA 爆破师 mode shows the internal display bomb in the main hand and nothing in the
 *       off-hand, although the real inventory holds no bomb.</li>
 * </ul>
 */
@Mixin(targets = "net.minecraft.class_759")
public abstract class DevilHeldItemMixin {

    @Inject(method = "method_3228", at = @At("HEAD"), cancellable = true)
    private void eggymod$hideDevilHeldItem(CallbackInfo ci) {
        if (DevilEgg.active() || DxheiEgg.active() || DxlanEgg.active()) {
            ci.cancel();
        }
    }

    @ModifyArgs(method = "method_22976",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/class_759;method_3228(Lnet/minecraft/class_742;FFLnet/minecraft/class_1268;FLnet/minecraft/class_1799;FLnet/minecraft/class_4587;Lnet/minecraft/class_4597;I)V"))
    private void eggymod$suMobaHandItem(Args args) {
        if (!SuMobaEgg.active()) {
            return;
        }
        class_1268 hand = args.get(3);
        if (hand == class_1268.field_5808) {
            class_1799 bomb = SuMobaHeld.heldStack();
            if (bomb != null) {
                args.set(5, bomb);
            }
        } else {
            args.set(5, SuMobaHeld.empty());
        }
    }
}
