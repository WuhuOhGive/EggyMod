package com.su.eggymod.mixin;

import com.su.eggymod.DxheiCombat;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 蛋小黑 技能2 隐身: while the player is invisible every mob's Sensing cache reports that it
 * cannot see them ({@code Sensing.hasLineOfSight(Entity)}), so {@code TargetPredicate} and every
 * {@code TargetGoal} fail to acquire or keep the player as a target. The integrated server runs
 * in the client JVM on Forge too, so this single client-side mixin covers mob AI;
 * {@link DxheiCombat} additionally clears any target a mob already held.
 */
@Mixin(targets = "net.minecraft.world.entity.ai.sensing.Sensing")
public abstract class MobVisibilityCacheMixin {

    @Inject(method = "m_148306_(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"),
            cancellable = true)
    private void eggymod$dxheiHidden(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (DxheiCombat.isHiddenEntity(entity)) {
            cir.setReturnValue(false);
        }
    }
}
