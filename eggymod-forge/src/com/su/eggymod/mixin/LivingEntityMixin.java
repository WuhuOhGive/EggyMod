package com.su.eggymod.mixin;

import com.su.eggymod.DevilEgg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 魔鬼蛋 dash damage reduction: during 技能1 冲刺 (the 467 ms dash) the devil egg player takes
 * only half damage. {@code LivingEntity.damage(DamageSource, float)} is where every hit lands;
 * slot 2 is the float amount (0 = this, 1 = source, 2 = amount). Every other entity and every
 * other moment passes through untouched (see {@link DevilEgg#scaleIncomingDamage}).
 *
 * <p>Targeted by intermediary name so the mod compiles without the game on the classpath.</p>
 */
@Mixin(targets = "net.minecraft.world.entity.LivingEntity")
public abstract class LivingEntityMixin {

    @ModifyVariable(method = "m_6469_", at = @At("HEAD"), argsOnly = true, index = 2)
    private float eggymod$devilDashDamage(float amount) {
        return DevilEgg.scaleIncomingDamage((Object) this, amount);
    }
}
