package com.su.eggymod.mixin;

import com.su.eggymod.CardRefs;
import com.su.eggymod.CardState;
import com.su.eggymod.DamagePopups;
import com.su.eggymod.DevilEgg;
import com.su.eggymod.GameRefs;
import com.su.eggymod.NormalAttack;
import net.minecraft.class_1268;
import net.minecraft.class_1282;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Central combat hook for 魔鬼蛋 dash damage reduction and the 蛋仔 card effects:
 *
 * <ul>
 *   <li>{@code damage} - outgoing physical attack / crit / 一击脱离 / 蓄力重击 /
 *       光子速击弩, incoming 反弹 / 心平气和 / 怒火中烧, hit debuffs and 夺魂之镰 heal;</li>
 *   <li>{@code heal} - 冰冰冰 40% healing reduction;</li>
 *   <li>{@code getMaxHealth} - 最大生命 bonuses;</li>
 *   <li>{@code jump} - 铁锚羁绊 2 s cooldown and 弹簧猫 +100% jump height.</li>
 * </ul>
 *
 * <p>The damage hook re-dispatches once through {@link GameRefs#hurtEntity} with the modified
 * amount so the actual dealt health delta can drive reflect and kill tracking; a thread-local guard
 * prevents re-entry.</p>
 */
@Mixin(targets = "net.minecraft.class_1309")
public abstract class LivingEntityMixin {

    @Unique
    private static final ThreadLocal<Boolean> EGGYMOD$REDISPATCH = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Inject(method = "method_5643", at = @At("HEAD"), cancellable = true)
    private void eggymod$cardDamage(class_1282 source, float amount,
                                    CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(EGGYMOD$REDISPATCH.get())) {
            return;
        }
        long now = System.currentTimeMillis();
        float before = CardRefs.healthOf(this);
        float modified = CardState.modifyOutgoing(this, source, amount, now);
        modified = DevilEgg.scaleIncomingDamage(this, modified);
        boolean applied = false;
        EGGYMOD$REDISPATCH.set(Boolean.TRUE);
        try {
            applied = GameRefs.hurtEntity(this, source, modified);
        } catch (Throwable ignored) {
        } finally {
            EGGYMOD$REDISPATCH.set(Boolean.FALSE);
        }
        float dealt = Math.max(0.0F, before - CardRefs.healthOf(this));
        boolean crit = CardState.afterDamage(this, source, applied, dealt, now);
        if (applied && dealt > 0.01F) {
            try {
                Object attacker = CardRefs.playerSourceOf(source);
                if (attacker != null) {
                    DamagePopups.record(CardRefs.uuidOf(attacker), this, dealt, crit);
                    CardState.onOwnerDealtDamage(attacker, this);
                }
            } catch (Throwable ignored) {
            }
        }
        cir.setReturnValue(applied);
    }

    /** 普攻扫击窗口: every bare-hand swing by a 蛋仔 character opens the live attack sector. */
    @Inject(method = "method_6104", at = @At("HEAD"))
    private void eggymod$normalAttackSwing(class_1268 hand, CallbackInfo ci) {
        NormalAttack.onSwing(this);
    }

    @ModifyVariable(method = "method_6025", at = @At("HEAD"), argsOnly = true, index = 1)
    private float eggymod$cardHeal(float amount) {
        return CardState.scaleHealing(this, amount, System.currentTimeMillis());
    }

    @Inject(method = "method_6063", at = @At("RETURN"), cancellable = true)
    private void eggymod$cardMaxHealth(CallbackInfoReturnable<Float> cir) {
        float bonus = CardState.maxHealthBonus(this, cir.getReturnValueF(),
                System.currentTimeMillis());
        if (bonus != 0.0F) {
            cir.setReturnValue(cir.getReturnValueF() + bonus);
        }
    }

    @Inject(method = "method_6043", at = @At("HEAD"), cancellable = true)
    private void eggymod$cardJumpCooldown(CallbackInfo ci) {
        long now = System.currentTimeMillis();
        if (!CardState.canJump(this, now)) {
            ci.cancel();
        } else {
            CardState.noteJump(this, now);
        }
    }

    @Inject(method = "method_6043", at = @At("RETURN"))
    private void eggymod$cardJumpBoost(CallbackInfo ci) {
        CardState.boostJump(this, System.currentTimeMillis());
    }
}
