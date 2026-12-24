package com.su.eggymod.mixin;

import com.su.eggymod.DxheiCombat;
import net.minecraft.class_1297;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 蛋小黑 技能2 隐身: while the player is invisible every mob's visibility cache reports that it
 * cannot see them ({@code MobVisibilityCache.canSee(Entity)}), so {@code TargetPredicate} and
 * every {@code TrackTargetGoal} fail to acquire or keep the player as a target. The integrated
 * server runs in the client JVM on Fabric, so this single client-side mixin covers mob AI too;
 * {@link DxheiCombat} additionally clears any target a mob already held.
 */
@Mixin(targets = "net.minecraft.class_1413")
public abstract class MobVisibilityCacheMixin {

    @Inject(method = "method_6369", at = @At("HEAD"), cancellable = true)
    private void eggymod$dxheiHidden(class_1297 entity, CallbackInfoReturnable<Boolean> cir) {
        if (DxheiCombat.isHiddenEntity(entity)) {
            cir.setReturnValue(false);
        }
    }
}
